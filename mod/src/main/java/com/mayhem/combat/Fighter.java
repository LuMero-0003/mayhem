package com.mayhem.combat;

import com.mayhem.Mayhem;
import com.mayhem.ServerMemory;
import com.mayhem.augment.ModAttributes;
import com.mayhem.skill.ModSounds;
import com.mayhem.skill.Skill;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 격투가(2026-12-21, 시너지 {@code fighter}): 맨손 = 주 손이 비었을 때(보조 손 무관). 수치는 모두 임시.
 * <ul>
 * <li>맨손 공격력·이동 속도·치명타·사거리·넉백은 데이터(scaled_attribute source {@code unarmed}).</li>
 * <li>{@code fist_dodge} 발놀림: 피해를 입은 뒤 {@link #DODGE_TICKS} 동안 회피 확률.</li>
 * <li>{@code fist_kill_heal} 붕대 감은 손: 맨손 처치 시 회복.</li>
 * <li>{@code fist_combo} 연타: 같은 대상 연속 적중마다 피해 +값(최대 {@link #COMBO_MAX}번, {@link #COMBO_TICKS} 안).</li>
 * <li>{@code counter_punch} 받아치기: 피해를 입고 {@link #COUNTER_TICKS} 안 맨손 공격 = 확정 치명타 + 넉백 2배.</li>
 * <li>{@code uppercut} 어퍼컷: 웅크리고 맨손 공격하면 대상을 띄움(낙하 피해는 시전자 피해, {@link #launcher}).</li>
 * <li>{@code guard_stance} 가드 자세: 맨손으로 웅크리면 앞에서 받는 근접 피해 −값.</li>
 * <li>{@code inner_force} 발경: 충전 맨손 공격이 방어력 값만큼(비율) 무시 + 뒤 대상에게 값 비율 관통 피해, 재사용 3초.</li>
 * <li>{@code iron_body} 철인의 몸: 장비가 빈 칸(양손 + 갑옷 4칸)마다 방어력 +값, 방어 강도 +{@link #IRON_BODY_TOUGHNESS}.</li>
 * <li>{@code finishing_blow} 필살의 일격: 20초마다 다음 충전 맨손 공격 피해 ×값(플레이어 대상은 절반) + 3칸 충격파.</li>
 * <li>{@code fist_rush} 시너지 4: 맨손 적중 시 2초 이동 속도 +값.</li>
 * <li>{@code fist_no_iframes} 시너지 6: 맨손 피해가 무적 시간을 무시(배틀로얄 플레이어 대상은 0.25초 뒤부터).</li>
 * <li>{@code twin_fists} 시너지 8: 두 손이 비었으면 반대 손이 0.2초 뒤 값 비율로 한 번 더 때림(쌍검과 같은 방식).</li>
 * <li>액티브 hundred_fists 백열권: {@link #hundredFists}.</li>
 * </ul>
 */
public final class Fighter {
	public static final int DODGE_TICKS = 20;
	public static final int COUNTER_TICKS = 10;
	public static final int COMBO_TICKS = 60;
	public static final int COMBO_MAX = 5;
	public static final int UPPERCUT_COOLDOWN = 120;
	public static final double UPPERCUT_VELOCITY = 0.95;
	public static final int LAUNCH_TICKS = 100;
	public static final int INNER_FORCE_COOLDOWN = 60;
	public static final double INNER_FORCE_RANGE = 2;
	public static final int FINISHING_COOLDOWN = 400;
	public static final double FINISHING_RADIUS = 3;
	public static final double IRON_BODY_TOUGHNESS = 0.5;
	public static final int RUSH_TICKS = 40;
	public static final int TWIN_DELAY = 4;
	/** 바닐라 피해가 공격력의 이 비율 이상이면 "끝까지 충전한" 공격 */
	public static final float CHARGED = 0.9F;
	/** 배틀로얄 플레이어 대상: 무적 시간(20)이 이만큼 이하로 남았을 때만 무시(= 0.25초 지난 뒤) */
	public static final int BR_COOLDOWN_LEFT = 15;

	public static final String HUNDRED_FX = "hundred_fists";
	public static final int HUNDRED_TICKS = 40;
	public static final int HUNDRED_PERIOD = 2;
	public static final double HUNDRED_RANGE = 3;
	public static final double HUNDRED_HALF_ANGLE = 45;
	public static final float HUNDRED_RATIO = 0.4F;

	private static final Identifier ARMOR_ID = Mayhem.id("iron_body_armor");
	private static final Identifier TOUGHNESS_ID = Mayhem.id("iron_body_toughness");
	private static final Identifier RUSH_ID = Mayhem.id("fist_rush");
	private static final EquipmentSlot[] BODY_SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
			EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	private record Combo(UUID target, int tick, int stacks) {
	}

	private record Launch(ServerPlayer attacker, int tick) {
	}

	/** 이번 적중 뒤(AFTER_DAMAGE)에 할 일 */
	private record Pending(LivingEntity target, int tick, boolean counter, boolean finishing, float innerForce, float twin) {
	}

	private record Echo(ServerPlayer attacker, LivingEntity target, float amount, int at) {
	}

	private record Barrage(ServerPlayer player, int start, float power) {
	}

	private record Uplift(ServerPlayer attacker, LivingEntity target, int at) {
	}

	private static final Map<UUID, Integer> LAST_HURT = ServerMemory.map();
	private static final Map<UUID, Integer> COUNTER_USED = ServerMemory.map();
	private static final Map<UUID, Combo> COMBOS = ServerMemory.map();
	private static final Map<UUID, Integer> UPPERCUT_READY = ServerMemory.map();
	private static final Map<UUID, Integer> INNER_READY = ServerMemory.map();
	private static final Map<UUID, Integer> FINISH_READY = ServerMemory.map();
	private static final Map<UUID, Integer> RUSH_UNTIL = ServerMemory.map();
	private static final Map<UUID, Launch> LAUNCHED = ServerMemory.map();
	private static final Map<UUID, Pending> PENDING = ServerMemory.map();
	private static final Map<UUID, Barrage> BARRAGES = ServerMemory.map();
	private static final List<Echo> ECHOES = ServerMemory.list();
	/** 어퍼컷은 바닐라 넉백(같은 공격 처리 끝)이 띄우는 높이를 덮지 않게 다음 tick에 띄운다 */
	private static final List<Uplift> UPLIFTS = ServerMemory.list();
	/** 발경: 방어력을 무시할 대상(이번 tick의 이 대상 피해만) */
	private static @Nullable LivingEntity piercing;
	private static int piercingTick = -1;

	private Fighter() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(Fighter::tick);
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
			if (entity instanceof ServerPlayer victim && taken > 0) {
				LAST_HURT.put(victim.getUUID(), now(victim));
			}
			if (source.getEntity() instanceof ServerPlayer attacker && attacker != entity) {
				afterHit(attacker, entity, source);
			}
		});
		ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((level, killer, killed, source) -> {
			if (killer instanceof ServerPlayer player && player != killed && unarmed(player) && source.is(DamageTypes.PLAYER_ATTACK)) {
				double heal = ModAttributes.value(player, ModAttributes.FIST_KILL_HEAL);
				if (heal > 0) {
					player.heal((float) heal);
				}
			}
		});
	}

	private static int now(LivingEntity entity) {
		MinecraftServer server = entity.level().getServer();
		return server == null ? 0 : server.getTickCount();
	}

	public static boolean unarmed(Player player) {
		return player.getMainHandItem().isEmpty();
	}

	/** 이 피해가 플레이어의 맨손 근접(증강 피해 제외)인가 */
	private static @Nullable ServerPlayer fistAttacker(LivingEntity target, DamageSource source) {
		if (AugmentDamage.current() == null && source.getEntity() instanceof ServerPlayer attacker && source.getDirectEntity() == attacker
				&& attacker != target && source.is(DamageTypes.PLAYER_ATTACK) && unarmed(attacker)) {
			return attacker;
		}
		return null;
	}

	/** 시너지 6: 맨손 피해가 무적 시간을 무시한다. hurtServer 시작에서(바닐라 무적 판정 전) 부른다. */
	static void bypassCooldown(LivingEntity target, DamageSource source) {
		ServerPlayer attacker = fistAttacker(target, source);
		if (attacker == null || ModAttributes.value(attacker, ModAttributes.FIST_NO_IFRAMES) <= 0 || target.damageCooldownTime <= 0) {
			return;
		}
		if (target instanceof Player && target.damageCooldownTime > BR_COOLDOWN_LEFT
				&& com.mayhem.game.GameState.get(attacker.level().getServer()).duelRules()) {
			return;
		}
		target.damageCooldownTime = 0;
		target.setInvulnerableTime(0);
	}

	/** 발놀림: 피해를 입은 직후 회피 */
	static boolean dodged(LivingEntity target, DamageSource source) {
		if (!(target instanceof ServerPlayer player) || !unarmed(player) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return false;
		}
		double chance = ModAttributes.value(player, ModAttributes.FIST_DODGE);
		Integer hurt = LAST_HURT.get(player.getUUID());
		if (chance <= 0 || hurt == null || now(player) - hurt > DODGE_TICKS || player.getRandom().nextDouble() >= chance) {
			return false;
		}
		player.level().sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 1, player.getZ(), 8, 0.3, 0.5, 0.3, 0.02);
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.SKILL_DODGE, SoundSource.PLAYERS, 0.8F, 1.2F);
		return true;
	}

	/** 받아치기: 이번 맨손 공격이 확정 치명타인가(한 번 피해마다 1번) */
	static boolean counterCrit(ServerPlayer attacker, LivingEntity target, DamageSource source) {
		if (fistAttacker(target, source) != attacker || ModAttributes.value(attacker, ModAttributes.COUNTER_PUNCH) <= 0) {
			return false;
		}
		Integer hurt = LAST_HURT.get(attacker.getUUID());
		int now = now(attacker);
		if (hurt == null || now - hurt > COUNTER_TICKS || hurt.equals(COUNTER_USED.get(attacker.getUUID()))) {
			return false;
		}
		COUNTER_USED.put(attacker.getUUID(), hurt);
		Pending pending = PENDING.get(attacker.getUUID());
		PENDING.put(attacker.getUUID(), pending != null && pending.target() == target && pending.tick() == now
				? new Pending(target, now, true, pending.finishing(), pending.innerForce(), pending.twin())
				: new Pending(target, now, true, false, 0, 0));
		return true;
	}

	/** DamageHooks.modify(치명타 전): 가드 자세(받는 쪽), 연타·필살의 일격·발경·양손 연타(때리는 쪽) */
	static float modify(LivingEntity target, DamageSource source, float amount) {
		amount = guard(target, source, amount);
		ServerPlayer attacker = fistAttacker(target, source);
		if (attacker == null) {
			return amount;
		}
		UUID id = attacker.getUUID();
		int now = now(attacker);
		boolean charged = amount >= attacker.getAttributeValue(Attributes.ATTACK_DAMAGE) * CHARGED - 1.0E-3F;
		float vanilla = amount;
		double combo = ModAttributes.value(attacker, ModAttributes.FIST_COMBO);
		if (combo > 0) {
			Combo last = COMBOS.get(id);
			int stacks = last != null && last.target().equals(target.getUUID()) && now - last.tick() <= COMBO_TICKS ? last.stacks() : 0;
			amount *= 1 + (float) (combo * stacks);
			COMBOS.put(id, new Combo(target.getUUID(), now, Math.min(COMBO_MAX, stacks + 1)));
		}
		boolean finishing = false;
		double finish = ModAttributes.value(attacker, ModAttributes.FINISHING_BLOW);
		if (charged && finish > 0 && FINISH_READY.getOrDefault(id, 0) <= now) {
			FINISH_READY.put(id, now + FINISHING_COOLDOWN);
			amount *= (float) (target instanceof Player ? finish / 2 : finish);
			finishing = true;
		}
		float inner = 0;
		double force = ModAttributes.value(attacker, ModAttributes.INNER_FORCE);
		if (charged && force > 0 && INNER_READY.getOrDefault(id, 0) <= now) {
			INNER_READY.put(id, now + INNER_FORCE_COOLDOWN);
			piercing = target;
			piercingTick = now;
			inner = amount * (float) force;
		}
		float twin = 0;
		double ratio = ModAttributes.value(attacker, ModAttributes.TWIN_FISTS);
		if (ratio > 0 && attacker.getOffhandItem().isEmpty()) {
			twin = vanilla * (float) ratio;
		}
		Pending previous = PENDING.get(id);
		boolean counter = previous != null && previous.target() == target && previous.tick() == now && previous.counter();
		PENDING.put(id, new Pending(target, now, counter, finishing, inner, twin));
		return amount;
	}

	private static float guard(LivingEntity target, DamageSource source, float amount) {
		if (!(target instanceof ServerPlayer player) || !player.isShiftKeyDown() || !unarmed(player)
				|| !(source.getEntity() instanceof LivingEntity attacker) || source.getDirectEntity() != attacker
				|| source.is(DamageTypeTags.IS_EXPLOSION) || source.is(DamageTypeTags.IS_PROJECTILE)) {
			return amount;
		}
		double cut = ModAttributes.value(player, ModAttributes.GUARD_STANCE);
		if (cut <= 0) {
			return amount;
		}
		Vec3 facing = Vec3.directionFromRotation(0, player.getYRot()).multiply(1, 0, 1);
		Vec3 toAttacker = attacker.position().subtract(player.position()).multiply(1, 0, 1);
		if (toAttacker.lengthSqr() > 1.0E-4 && facing.normalize().dot(toAttacker.normalize()) < 0) {
			return amount;
		}
		return amount * (float) Math.max(0, 1 - cut);
	}

	/** 발경: 이 피해에서 대상 방어력에 곱할 값(LivingEntityStealthMixin) */
	public static double armorScale(DamageSource source, LivingEntity target) {
		if (piercing != target || piercingTick != now(target) || !(source.getEntity() instanceof ServerPlayer attacker)) {
			return 1;
		}
		return Math.max(0, 1 - ModAttributes.value(attacker, ModAttributes.INNER_FORCE));
	}

	private static void afterHit(ServerPlayer attacker, LivingEntity target, DamageSource source) {
		if (fistAttacker(target, source) != attacker) {
			return;
		}
		UUID id = attacker.getUUID();
		int now = now(attacker);
		ServerLevel level = attacker.level();
		double rush = ModAttributes.value(attacker, ModAttributes.FIST_RUSH);
		if (rush > 0) {
			RUSH_UNTIL.put(id, now + RUSH_TICKS);
		}
		Pending pending = PENDING.remove(id);
		if (pending != null && (pending.target() != target || pending.tick() != now)) {
			pending = null;
		}
		if (pending != null && pending.counter()) {
			// 넉백 2배: 바닐라 넉백만큼 한 번 더 민다
			Vec3 away = target.position().subtract(attacker.position()).multiply(1, 0, 1);
			if (away.lengthSqr() > 1.0E-4) {
				away = away.normalize().scale(0.5);
				target.push(away.x, 0.1, away.z);
				sync(target);
			}
		}
		if (ModAttributes.value(attacker, ModAttributes.UPPERCUT) > 0 && attacker.isShiftKeyDown()
				&& UPPERCUT_READY.getOrDefault(id, 0) <= now) {
			UPPERCUT_READY.put(id, now + UPPERCUT_COOLDOWN);
			UPLIFTS.add(new Uplift(attacker, target, now + 1));
		}
		if (pending == null) {
			return;
		}
		if (pending.innerForce() > 0) {
			innerForce(attacker, target, pending.innerForce());
		}
		if (pending.finishing()) {
			finishingBlow(attacker, target);
		}
		if (pending.twin() > 0) {
			ECHOES.add(new Echo(attacker, target, pending.twin(), now + TWIN_DELAY));
		}
		level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY(0.6), target.getZ(), 3, 0.2, 0.2, 0.2, 0.05);
	}

	private static void uppercut(ServerPlayer attacker, LivingEntity target, int now) {
		if (!target.isAlive() || target.level() != attacker.level()) {
			return;
		}
		Vec3 motion = target.getDeltaMovement();
		target.setDeltaMovement(motion.x * 0.3, UPPERCUT_VELOCITY, motion.z * 0.3);
		sync(target);
		LAUNCHED.put(target.getUUID(), new Launch(attacker, now));
		ServerLevel level = attacker.level();
		level.sendParticles(ParticleTypes.CLOUD, target.getX(), target.getY(), target.getZ(), 10, 0.3, 0.1, 0.3, 0.05);
		level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY(0.3), target.getZ(), 10, 0.2, 0.6, 0.2, 0.2);
		level.playSound(null, target.getX(), target.getY(), target.getZ(), ModSounds.SKILL_UPPERCUT, SoundSource.PLAYERS, 1F, 1F);
	}

	/** 어퍼컷으로 띄운 대상의 낙하 피해를 줄 플레이어(띄운 뒤 {@link #LAUNCH_TICKS} 안) */
	public static @Nullable ServerPlayer launcher(LivingEntity target) {
		Launch launch = LAUNCHED.get(target.getUUID());
		return launch != null && now(target) - launch.tick() <= LAUNCH_TICKS && !launch.attacker().isRemoved() ? launch.attacker() : null;
	}

	private static void innerForce(ServerPlayer attacker, LivingEntity target, float amount) {
		Vec3 dir = target.position().subtract(attacker.position()).multiply(1, 0, 1);
		if (dir.lengthSqr() < 1.0E-4) {
			dir = attacker.getLookAngle().multiply(1, 0, 1);
		}
		Vec3 forward = dir.normalize();
		ServerLevel level = attacker.level();
		double reach = INNER_FORCE_RANGE + target.getBbWidth() / 2;
		boolean hitAny = false;
		for (LivingEntity other : level.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(reach + 1), e -> {
			if (e == target || !Targets.canHit(attacker, e)) {
				return false;
			}
			Vec3 to = e.position().subtract(target.position()).multiply(1, 0, 1);
			double along = to.dot(forward);
			double side = to.subtract(forward.scale(along)).length();
			return along > 0 && along <= reach + e.getBbWidth() / 2 && side <= 1 + e.getBbWidth() / 2
					&& Math.abs(e.getY() - target.getY()) <= 1.5;
		})) {
			hitAny |= AugmentDamage.dealAs("inner_force", attacker, other, attacker.damageSources().playerAttack(attacker), amount, false);
		}
		for (int i = 1; i <= 5; i++) {
			Vec3 p = target.position().add(forward.scale(INNER_FORCE_RANGE * i / 5)).add(0, target.getBbHeight() * 0.5, 0);
			level.sendParticles(ParticleTypes.SONIC_BOOM, p.x, p.y, p.z, 0, 0, 0, 0, 0);
		}
		level.playSound(null, target.getX(), target.getY(), target.getZ(), ModSounds.SKILL_INNER_FORCE, SoundSource.PLAYERS,
				hitAny ? 1F : 0.7F, 1F);
	}

	private static void finishingBlow(ServerPlayer attacker, LivingEntity target) {
		ServerLevel level = attacker.level();
		float damage = (float) attacker.getAttributeValue(Attributes.ATTACK_DAMAGE);
		for (LivingEntity other : level.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(FINISHING_RADIUS),
				e -> e != target && Targets.canHit(attacker, e) && e.distanceTo(target) <= FINISHING_RADIUS + e.getBbWidth() / 2)) {
			if (AugmentDamage.dealAs("finishing_blow", attacker, other, attacker.damageSources().playerAttack(attacker), damage, false)) {
				Vec3 push = other.position().subtract(target.position()).multiply(1, 0, 1);
				if (push.lengthSqr() > 1.0E-4) {
					push = push.normalize().scale(0.8);
					other.push(push.x, 0.35, push.z);
					sync(other);
				}
			}
		}
		com.mayhem.fx.SkillFx.spawn(level, new Vec3(target.getX(), target.getY(), target.getZ()), "shockwave", (float) FINISHING_RADIUS, 34,
				null);
		level.sendParticles(ParticleTypes.EXPLOSION, target.getX(), target.getY(0.5), target.getZ(), 1, 0, 0, 0, 0);
		level.playSound(null, target.getX(), target.getY(), target.getZ(), ModSounds.SKILL_FINISHING_BLOW, SoundSource.PLAYERS, 1.2F, 1F);
		com.mayhem.skill.Skills.cue(attacker, "shockwave", 14);
	}

	/** 백열권(액티브 hundred_fists): {@link #HUNDRED_TICKS} 동안 앞쪽 부채꼴을 {@link #HUNDRED_PERIOD} tick마다 맨손 공격력 × 비율로 친다. */
	public static boolean hundredFists(Skill.Context c) {
		ServerPlayer player = c.player();
		if (!unarmed(player)) {
			player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("mayhem.skill.need_unarmed"), true);
			return false;
		}
		ServerLevel level = player.level();
		BARRAGES.put(player.getUUID(), new Barrage(player, level.getServer().getTickCount(), c.power()));
		com.mayhem.fx.SkillFx.spawn(level, player.position(), HUNDRED_FX, (float) HUNDRED_RANGE, HUNDRED_TICKS + 2, player);
		com.mayhem.skill.Skills.cue(player, "frenzy", HUNDRED_TICKS);
		barrage(player, c.power(), 0);
		return true;
	}

	private static void barrage(ServerPlayer player, float power, int age) {
		ServerLevel level = player.level();
		float damage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE) * HUNDRED_RATIO * power;
		boolean hitAny = false;
		for (LivingEntity target : Spearman.inCone(player, HUNDRED_RANGE, HUNDRED_HALF_ANGLE)) {
			// 밀리면 다음 주먹 범위를 벗어난다: 밀치지 않는다
			Vec3 before = target.getDeltaMovement();
			if (AugmentDamage.dealAs("hundred_fists", player, target, player.damageSources().playerAttack(player), damage, false)) {
				hitAny = true;
				target.setDeltaMovement(before);
				target.needsSync = true;
				if (age % 6 == 0) {
					level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY(0.6), target.getZ(), 3, 0.25, 0.25, 0.25, 0.1);
				}
			}
		}
		player.swing(age % 4 == 0 ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND,
				net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
		level.playSound(null, player.getX(), player.getY(), player.getZ(), hitAny ? ModSounds.SKILL_FIST_HIT : ModSounds.SKILL_FIST_SWING,
				SoundSource.PLAYERS, 0.7F, 0.9F + level.getRandom().nextFloat() * 0.3F);
	}

	private static void tick(MinecraftServer server) {
		int now = server.getTickCount();
		if (!BARRAGES.isEmpty()) {
			var it = BARRAGES.values().iterator();
			while (it.hasNext()) {
				Barrage barrage = it.next();
				ServerPlayer player = barrage.player();
				int age = now - barrage.start();
				if (player.isRemoved() || !player.isAlive() || player.isSpectator() || !unarmed(player) || age >= HUNDRED_TICKS
						|| !com.mayhem.game.GameState.get(server).allowsSkills()) {
					it.remove();
				} else if (age > 0 && age % HUNDRED_PERIOD == 0) {
					barrage(player, barrage.power(), age);
				}
			}
		}
		if (!ECHOES.isEmpty()) {
			List<Echo> due = new ArrayList<>();
			ECHOES.removeIf(echo -> {
				if (echo.at() <= now) {
					due.add(echo);
					return true;
				}
				return false;
			});
			due.forEach(Fighter::twinStrike);
		}
		if (!UPLIFTS.isEmpty()) {
			List<Uplift> due = new ArrayList<>();
			UPLIFTS.removeIf(u -> {
				if (u.at() <= now) {
					due.add(u);
					return true;
				}
				return false;
			});
			due.forEach(u -> uppercut(u.attacker(), u.target(), now));
		}
		LAUNCHED.values().removeIf(launch -> now - launch.tick() > LAUNCH_TICKS);
		PENDING.values().removeIf(pending -> now - pending.tick() > 1);
		if (now % 5 == 0) {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				ironBody(player);
				rush(player, now);
			}
		}
	}

	/** 시너지 8: 반대 손 추가 타격(쌍검처럼 넉백 없음) */
	private static void twinStrike(Echo echo) {
		ServerPlayer attacker = echo.attacker();
		LivingEntity target = echo.target();
		if (attacker.isRemoved() || !attacker.isAlive() || !target.isAlive() || target.level() != attacker.level()
				|| target.distanceTo(attacker) > DualBlades.MAX_DISTANCE || !unarmed(attacker) || !attacker.getOffhandItem().isEmpty()) {
			return;
		}
		attacker.swing(InteractionHand.OFF_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
		ServerLevel level = attacker.level();
		level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY(0.6), target.getZ(), 5, 0.25, 0.25, 0.25, 0.1);
		level.playSound(null, target.getX(), target.getY(), target.getZ(), ModSounds.SKILL_FIST_HIT, SoundSource.PLAYERS, 0.7F,
				1.2F + attacker.getRandom().nextFloat() * 0.2F);
		Vec3 motion = target.getDeltaMovement();
		AugmentDamage.dealAs("twin_fists", attacker, target, attacker.damageSources().playerAttack(attacker), echo.amount(), true);
		target.setDeltaMovement(motion);
		target.needsSync = true;
	}

	/** 속도 변경을 보낸다(플레이어는 자기 움직임을 클라이언트가 정하므로 패킷을 직접 보낸다) */
	private static void sync(LivingEntity entity) {
		entity.needsSync = true;
		if (entity instanceof ServerPlayer player) {
			player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(player));
		}
	}

	/** 비어 있는 장비 칸 수. 무투가의 고유 흉갑은 입지 않은 것으로 친다 */
	public static int emptySlots(ServerPlayer player) {
		int empty = 0;
		for (EquipmentSlot slot : BODY_SLOTS) {
			net.minecraft.world.item.ItemStack stack = player.getItemBySlot(slot);
			if (stack.isEmpty() || com.mayhem.item.JobChestplates.weightless(stack)) {
				empty++;
			}
		}
		return empty;
	}

	private static void ironBody(ServerPlayer player) {
		double perSlot = ModAttributes.value(player, ModAttributes.IRON_BODY);
		int empty = perSlot > 0 ? emptySlots(player) : 0;
		set(player, Attributes.ARMOR, ARMOR_ID, perSlot * empty, AttributeModifier.Operation.ADD_VALUE);
		set(player, Attributes.ARMOR_TOUGHNESS, TOUGHNESS_ID, perSlot > 0 ? IRON_BODY_TOUGHNESS * empty : 0,
				AttributeModifier.Operation.ADD_VALUE);
	}

	private static void rush(ServerPlayer player, int now) {
		double rush = ModAttributes.value(player, ModAttributes.FIST_RUSH);
		boolean active = rush > 0 && RUSH_UNTIL.getOrDefault(player.getUUID(), 0) > now;
		set(player, Attributes.MOVEMENT_SPEED, RUSH_ID, active ? rush : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	private static void set(ServerPlayer player, Holder<Attribute> attribute, Identifier id, double amount,
			AttributeModifier.Operation operation) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (instance == null) {
			return;
		}
		AttributeModifier current = instance.getModifier(id);
		if (amount == 0) {
			if (current != null) {
				instance.removeModifier(id);
			}
			return;
		}
		if (current == null || current.amount() != amount) {
			instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, operation));
		}
	}
}
