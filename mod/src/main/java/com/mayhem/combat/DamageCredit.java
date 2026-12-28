package com.mayhem.combat;

import com.mayhem.ServerMemory;
import com.mayhem.network.DamageNumberPayload;
import java.util.Deque;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/**
 * 피해 귀속(2026-12-13): 생명체가 실제로 잃은 체력(흡수 포함)을 "누가 준 피해인지"와 함께 알린다.
 * <ul>
 * <li>플레이어가 직접(근접·투사체) 준 피해, 증강 피해({@link AugmentDamage}), 그리고 공격자 없는 화염·낙뢰 피해도
 * 시전자에게 돌린다: 화염은 바닐라 "마지막으로 때린 플레이어"(처치 판정과 같은 기억), 낙뢰는 번개를 일으킨 플레이어.</li>
 * <li>{@link #DEALT} 이벤트로 알린다(추후 콤보·피해 누적 증강의 기반). 기본 수신자는 피해량 표시 패킷
 * S2C {@code mayhem:damage_number}(때린 본인에게만).</li>
 * <li>치명타: 증강 치명타 배율({@link Crits})과 바닐라 낙하 치명타(×1.5)를 따로 기록해 함께 보낸다.</li>
 * </ul>
 * 서버 스레드 전용.
 */
public final class DamageCredit {
	public enum Kind {
		/** 근접·투사체 */
		NORMAL,
		/** 증강이 직접 준 피해 */
		AUGMENT,
		FIRE,
		LIGHTNING
	}

	/** 귀속된 피해 1건. critMultiplier는 증강 치명타 배율(없으면 1), vanillaCrit은 바닐라 낙하 치명타. */
	public record Hit(ServerPlayer attacker, LivingEntity target, float amount, Kind kind, float critMultiplier,
			boolean vanillaCrit) {
	}

	@FunctionalInterface
	public interface Dealt {
		void onDealt(Hit hit);
	}

	/** 결과 화면 피해 로그의 분류(2026-12-20) */
	public enum Source {
		/** 무기(근접·투사체): key = 무기 아이템 id */
		WEAPON,
		/** 증강이 직접 준 피해: key = 스킬 id·속성 이름 */
		AUGMENT,
		/** 상태 이상·환경(불·빙결·출혈·독·위더·낙뢰 등): key = 효과 이름 */
		EFFECT,
		/** 소환수·길들인 동물: key = 소환수 속성 이름 또는 엔티티 종류 id */
		PET,
		/** 그 밖(폭발물 등): key = 엔티티 종류 id */
		OTHER
	}

	/**
	 * 결과 화면용 귀속 피해 1건({@link #DEALT}보다 넓다: 소환수·길들인 동물의 피해는 주인, 공격자 없는 독·위더·마법 피해는
	 * 바닐라 "마지막으로 때린 플레이어"의 몫). 피해량 표시·콤보 증강은 {@link #DEALT}를 그대로 쓴다.
	 */
	public record Credit(ServerPlayer attacker, LivingEntity target, float amount, Source source, String key) {
	}

	@FunctionalInterface
	public interface Credited {
		void onCredited(Credit credit);
	}

	public static final Event<Credited> CREDITED = EventFactory.createArrayBacked(Credited.class, listeners -> credit -> {
		for (Credited listener : listeners) {
			listener.onCredited(credit);
		}
	});

	public static final Event<Dealt> DEALT = EventFactory.createArrayBacked(Dealt.class, listeners -> hit -> {
		for (Dealt listener : listeners) {
			listener.onDealt(hit);
		}
	});

	private record Before(LivingEntity target, float health, int tick) {
	}

	private record Note(float value, int tick) {
	}

	private record VanillaCrit(Player attacker, Entity target, int tick) {
	}

	private record Bolt(ServerPlayer caster, int tick) {
	}

	/** hurtServer가 중첩될 수 있으므로(반사 피해 등) 스택. 취소로 RETURN이 안 불린 항목은 다음 pop 때 버린다. */
	private static final Deque<Before> BEFORE = ServerMemory.deque();
	private static final Map<LivingEntity, Note> CRIT = new WeakHashMap<>();
	private static final Map<LivingEntity, Bolt> LIGHTNING = new WeakHashMap<>();
	private static @Nullable VanillaCrit vanillaCrit;

	private DamageCredit() {
	}

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(DamageNumberPayload.TYPE, DamageNumberPayload.CODEC);
		DEALT.register(DamageCredit::sendNumber);
		// 공격자 없는 피해(내 낙뢰·불·빙결·물 감옥·증강 충격파 등)로 죽으면 바닐라는 처치 이벤트를 부르지 않는다(2026-12-21).
		// 그 피해의 주인을 처치자로 처치 이벤트를 보내 결과 통계·경험치·조각·처치 트리거·클리어 조건이 모두 센다.
		net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (source.getEntity() == null && entity.level() instanceof ServerLevel level) {
				ServerPlayer killer = attacker(entity, source);
				if (killer != null && killer != entity) {
					net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.invoker()
							.afterKilledOtherEntity(level, killer, entity, source);
				}
			}
		});
	}

	private static int now(LivingEntity entity) {
		return entity.level().getServer() == null ? 0 : entity.level().getServer().getTickCount();
	}

	/** hurtServer 시작(믹스인). */
	public static void begin(LivingEntity target) {
		if (target.level() instanceof ServerLevel) {
			if (BEFORE.size() > 64) {
				BEFORE.clear();
			}
			BEFORE.push(new Before(target, target.getHealth() + target.getAbsorptionAmount(), now(target)));
		}
	}

	/** hurtServer가 끝나면(믹스인) 잃은 체력을 계산해 귀속한다. */
	public static void end(LivingEntity target, DamageSource source) {
		Before before = null;
		while (!BEFORE.isEmpty()) {
			Before top = BEFORE.pop();
			if (top.target() == target) {
				before = top;
				break;
			}
		}
		if (before == null || before.tick() != now(target)) {
			return;
		}
		Note crit = CRIT.remove(target);
		float lost = before.health() - Math.max(0F, target.getHealth()) - target.getAbsorptionAmount();
		if (lost <= 0.001F) {
			return;
		}
		Resolved resolved = resolve(target, source);
		ServerPlayer attacker = resolved.attacker();
		Kind kind = resolved.kind();
		AugmentDamage.Hit augment = resolved.augment();
		Credit credit = classify(attacker, target, source, augment, kind, lost);
		if (credit != null) {
			CREDITED.invoker().onCredited(credit);
		}
		if (attacker == null || attacker == target) {
			return;
		}
		float critMultiplier = crit != null && crit.tick() == now(target) ? crit.value() : 1F;
		VanillaCrit vanilla = vanillaCrit;
		boolean vanillaHit = vanilla != null && vanilla.attacker() == attacker && vanilla.target() == target
				&& vanilla.tick() == now(target) && source.is(DamageTypes.PLAYER_ATTACK) && augment == null;
		DEALT.invoker().onDealt(new Hit(attacker, target, lost, kind, critMultiplier, vanillaHit));
	}

	private record Resolved(@Nullable ServerPlayer attacker, Kind kind, AugmentDamage.@Nullable Hit augment) {
	}

	/**
	 * 이 피해의 출처(공격자·분류·키, 소환수·디버프는 주인/건 사람). 공격자를 알 수 없으면 null.
	 * 킬로그(BrKillFeed)가 사망 순간(피해 처리 중)에 부른다.
	 */
	/**
	 * 이 피해를 준 플레이어(공격자 없는 낙뢰·불·빙결·물 감옥·증강 피해 포함, {@link #resolve}). 없으면 null.
	 * 평화 시간 PVP 판정(ClearService.allowDamage)과 처치 귀속(아래 AFTER_DEATH)이 쓴다.
	 */
	public static @Nullable ServerPlayer attacker(LivingEntity target, DamageSource source) {
		return resolve(target, source).attacker();
	}

	public static @Nullable Credit describe(LivingEntity target, DamageSource source) {
		Resolved resolved = resolve(target, source);
		return classify(resolved.attacker(), target, source, resolved.augment(), resolved.kind(), 0);
	}

	private static Resolved resolve(LivingEntity target, DamageSource source) {
		ServerPlayer attacker = null;
		Kind kind = Kind.NORMAL;
		AugmentDamage.Hit augment = AugmentDamage.current();
		if (augment != null) {
			attacker = augment.attacker();
			kind = source.is(DamageTypeTags.IS_FIRE) ? Kind.FIRE : augment.normalAttack() ? Kind.NORMAL : Kind.AUGMENT;
		} else if (source.getEntity() instanceof ServerPlayer player) {
			attacker = player;
		} else if (source.is(DamageTypes.LIGHTNING_BOLT)) {
			Bolt bolt = LIGHTNING.get(target);
			if (bolt != null && now(target) - bolt.tick() <= 2) {
				attacker = bolt.caster();
				kind = Kind.LIGHTNING;
			}
		} else if (source.is(DamageTypeTags.IS_FIRE) && source.getEntity() == null
				&& target.getLastHurtByPlayer() instanceof ServerPlayer player) {
			attacker = player;
			kind = Kind.FIRE;
		} else if (source.is(DamageTypeTags.IS_FALL) && Fighter.launcher(target) != null) {
			// 어퍼컷으로 띄운 대상의 낙하 피해(처치 포함)
			attacker = Fighter.launcher(target);
			kind = Kind.AUGMENT;
		} else if (source.is(DamageTypeTags.IS_FREEZING) && Frost.freezeOwner(target) != null) {
			// 냉기술사 2: 내가 건 빙결 피해는 내 피해(처치 포함)
			attacker = Frost.freezeOwner(target);
			kind = Kind.AUGMENT;
		} else if (source.is(DamageTypeTags.IS_DROWNING) && WaterPrison.owner(target) != null) {
			// 물 감옥으로 익사시키면 건 플레이어의 피해(처치 포함)
			attacker = WaterPrison.owner(target);
			kind = Kind.AUGMENT;
		}
		return new Resolved(attacker, kind, augment);
	}

	/** 결과 화면 피해 로그: 출처를 분류해 {@link #CREDITED}로 알린다 */
	private static @Nullable Credit classify(@Nullable ServerPlayer attacker, LivingEntity target, DamageSource source,
			AugmentDamage.@Nullable Hit augment, Kind kind, float lost) {
		Source category;
		String key;
		if (attacker != null) {
			// 지팡이의 마법 미사일은 증강이 아니라 무기로 적는다
			if (augment != null && !(source.getDirectEntity() instanceof MagicMissile)) {
				String label = augment.label();
				if (label.startsWith("effect:")) {
					category = Source.EFFECT;
					key = label.substring("effect:".length());
				} else if (source.is(DamageTypeTags.IS_FIRE) && label.isEmpty()) {
					category = Source.EFFECT;
					key = "fire";
				} else {
					category = Source.AUGMENT;
					key = label;
				}
			} else if (kind == Kind.FIRE) {
				category = Source.EFFECT;
				key = "fire";
			} else if (kind == Kind.LIGHTNING) {
				category = Source.EFFECT;
				key = "lightning";
			} else if (kind == Kind.AUGMENT && source.is(DamageTypeTags.IS_FALL)) {
				category = Source.AUGMENT;
				key = "uppercut";
			} else if (source.is(DamageTypeTags.IS_FREEZING)) {
				category = Source.EFFECT;
				key = "freeze";
			} else if (source.is(DamageTypeTags.IS_DROWNING)) {
				category = Source.EFFECT;
				key = "mayhem:water_prison";
			} else {
				Entity direct = source.getDirectEntity();
				if (com.mayhem.engineer.Engineer.mineBlast(source)) {
					// 폭발의 직접 원인이 설치자라 손에 든 아이템으로 적히던 것
					category = Source.AUGMENT;
					key = AugmentDamage.of(com.mayhem.augment.ModAttributes.LANDMINE_RECIPE);
				} else if (direct == attacker) {
					category = Source.WEAPON;
					key = itemKey(attacker.getMainHandItem());
				} else if (direct instanceof net.minecraft.world.entity.projectile.Projectile projectile) {
					category = Source.WEAPON;
					net.minecraft.world.item.ItemStack weapon = projectile.getWeaponItem();
					if ((weapon == null || weapon.isEmpty()) && projectile instanceof net.minecraft.world.entity.projectile.ItemSupplier supplier) {
						weapon = supplier.getItem();
					}
					key = weapon == null || weapon.isEmpty() ? entityKey(projectile) : itemKey(weapon);
				} else if (direct != null) {
					category = Source.OTHER;
					key = entityKey(direct);
				} else {
					category = Source.OTHER;
					key = source.typeHolder().unwrapKey().map(k -> k.identifier().toString()).orElse("other");
				}
			}
		} else if (target.level().getServer() != null && source.getEntity() != null
				&& com.mayhem.pet.TamerBonus.creditedPlayer(target.level().getServer(), source.getEntity()) instanceof ServerPlayer owner) {
			attacker = owner;
			category = Source.PET;
			String companion = com.mayhem.pet.Companions.label(source.getEntity());
			key = companion != null ? companion : entityKey(source.getEntity());
		} else if (source.getEntity() == null && target.getLastHurtByPlayer() instanceof ServerPlayer player
				&& (source.is(DamageTypes.MAGIC) || source.is(DamageTypes.WITHER) || source.is(DamageTypeTags.IS_FREEZING))) {
			attacker = player;
			category = Source.EFFECT;
			key = source.is(DamageTypes.WITHER) ? "minecraft:wither"
					: source.is(DamageTypeTags.IS_FREEZING) ? "freeze"
					: target.hasEffect(net.minecraft.world.effect.MobEffects.POISON) ? "minecraft:poison" : "magic";
		} else {
			return null;
		}
		return attacker != target ? new Credit(attacker, target, lost, category, key) : null;
	}

	private static String itemKey(net.minecraft.world.item.ItemStack stack) {
		return stack.isEmpty() ? "minecraft:air" : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
	}

	private static String entityKey(Entity entity) {
		return net.minecraft.world.entity.EntityType.getKey(entity.getType()).toString();
	}

	/** {@link Crits}가 증강 치명타를 냈을 때. */
	static void noteCrit(LivingEntity target, float multiplier) {
		CRIT.put(target, new Note(multiplier, now(target)));
	}

	/** 지금 계산 중인 피해가 치명타(증강 또는 바닐라 낙하)인가 */
	public static boolean critical(LivingEntity target, DamageSource source) {
		if (!(source.getEntity() instanceof ServerPlayer attacker)) {
			return false;
		}
		Note crit = CRIT.get(target);
		if (crit != null && crit.tick() == now(target)) {
			return true;
		}
		VanillaCrit vanilla = vanillaCrit;
		return vanilla != null && vanilla.attacker() == attacker && vanilla.target() == target && vanilla.tick() == now(target)
				&& source.is(DamageTypes.PLAYER_ATTACK) && AugmentDamage.current() == null;
	}

	/** Player.canCriticalAttack이 참일 때(믹스인): 이번 공격은 바닐라 치명타(×1.5). */
	public static void noteVanillaCrit(Player attacker, Entity target) {
		if (attacker instanceof ServerPlayer && target instanceof LivingEntity living) {
			vanillaCrit = new VanillaCrit(attacker, target, now(living));
		}
	}

	/**
	 * 플레이어가 일으킨 낙뢰가 맞았을 때(믹스인): 낙뢰 피해를 시전자에게 돌리고, 이어지는 불 피해·처치도 시전자 몫이 되도록
	 * 바닐라 "마지막으로 때린 플레이어"를 시전자로 둔다.
	 */
	public static void noteLightning(Entity entity, @Nullable Entity cause) {
		if (entity instanceof LivingEntity living && cause instanceof ServerPlayer caster && living != caster) {
			LIGHTNING.put(living, new Bolt(caster, now(living)));
			living.setLastHurtByPlayer(caster, 100);
		}
	}

	/** 방금(2 tick 안) 이 대상을 맞힌 낙뢰를 일으킨 플레이어(천둥 3 피해 증가용) */
	public static @Nullable ServerPlayer lightningCaster(LivingEntity target) {
		Bolt bolt = LIGHTNING.get(target);
		return bolt != null && now(target) - bolt.tick() <= 2 ? bolt.caster() : null;
	}

	private static void sendNumber(Hit hit) {
		ServerPlayer attacker = hit.attacker();
		com.mayhem.raid.BossParts.Impact impact = com.mayhem.raid.BossParts.last(hit.target());
		if (impact != null && impact.multiplier() > 1) {
			net.minecraft.world.phys.Vec3 weak = impact.hit().at();
			attacker.level().playSound(null, weak.x, weak.y, weak.z, com.mayhem.skill.ModSounds.EVENT_WEAK_HIT,
					net.minecraft.sounds.SoundSource.PLAYERS, 1F, 0.9F + attacker.getRandom().nextFloat() * 0.2F);
		}
		if (!ServerPlayNetworking.canSend(attacker, DamageNumberPayload.TYPE)) {
			return;
		}
		LivingEntity target = hit.target();
		// 큰 보스는 머리 위가 화면 밖이라 맞은 부위에 띄운다
		net.minecraft.world.phys.Vec3 at = impact == null ? target.position().add(0, target.getBbHeight(), 0) : impact.hit().at();
		ServerPlayNetworking.send(attacker, new DamageNumberPayload(target.getId(), (float) at.x, (float) at.y, (float) at.z, hit.amount(),
				(byte) hit.kind().ordinal(), hit.critMultiplier(), hit.vanillaCrit(), impact == null ? 1 : impact.multiplier()));
	}
}
