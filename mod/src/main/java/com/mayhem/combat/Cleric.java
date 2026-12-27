package com.mayhem.combat;

import com.mayhem.ServerMemory;
import com.mayhem.augment.ModAttributes;
import com.mayhem.game.GameState;
import com.mayhem.pet.TamerBonus;
import com.mayhem.raid.RaidSupport;
import com.mayhem.skill.ModSounds;
import com.mayhem.skill.Skill;
import com.mayhem.skill.Skills;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/**
 * 성직자(2026-12-13). 아군 = 자신, 배틀로얄이 아니면 다른 플레이어, 그리고 그 플레이어들의 소환수·길들인 동물.
 * <ul>
 * <li>{@code mayhem:heal_received}(성직자 2): 받는 모든 회복 × (1 + 값) — mixin/LivingEntityHealMixin</li>
 * <li>{@code mayhem:heal_given}(성직자 2): 내 회복 스킬의 회복량 × (1 + 값) — {@link #heal}</li>
 * <li>{@code mayhem:heal_absorb}(성직자 3): 내가 회복시킨 아군에게 흡수 I(2칸) 30초. 저절로 되는 회복({@link #healPassively})은 주지 않는다</li>
 * <li>{@code mayhem:undead_damage}(퇴마사): 언데드에게 주는 피해 × (1 + 값)</li>
 * <li>{@code mayhem:divine_will}(신성의 의지): 체력이 20% 이하가 되면 1초 무적, 재사용 3분(메모리)</li>
 * <li>{@code mayhem:holy_water}(성수): 내가 던진 물약은 아군을 {@link #HOLY_WATER_HEAL} 회복시키고(물약 1개당 대상마다 1번) 해로운 효과는 걸리지 않는다(alchemy/Alchemy)</li>
 * </ul>
 * 스킬 healing_bell(치유의 종): 8칸 안 아군 6 × power 회복.
 */
public final class Cleric {
	public static final double BELL_RADIUS = 8;
	public static final float BELL_HEAL = 6F;
	public static final float HOLY_WATER_HEAL = 3F;
	public static final int AURA_TICKS = 100;
	public static final float DIVINE_THRESHOLD = 0.2F;
	public static final int DIVINE_TICKS = 20;
	public static final int DIVINE_COOLDOWN = 3600;

	private static final Map<UUID, Integer> SHIELD_UNTIL = ServerMemory.map();
	private static final Map<UUID, Integer> DIVINE_READY = ServerMemory.map();

	private Cleric() {
	}

	public static void register() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damageTaken, blocked) -> {
			if (entity instanceof ServerPlayer player && damageTaken > 0) {
				divineWill(player);
			}
		});
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % AURA_TICKS == 0) {
				server.getPlayerList().getPlayers().forEach(Cleric::aura);
			}
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			SHIELD_UNTIL.remove(handler.player.getUUID());
			DIVINE_READY.remove(handler.player.getUUID());
		});
	}

	/** 아군 여부(자신 포함) */
	public static boolean ally(ServerPlayer player, LivingEntity entity) {
		if (entity == player) {
			return true;
		}
		boolean battleRoyale = GameState.get(player.level().getServer()).duelRules();
		// 2026-12-14: 배틀로얄 팀전에서는 팀원과 팀원의 동물도 아군
		if (entity instanceof Player other) {
			return !other.isSpectator() && (!battleRoyale || com.mayhem.game.BrTeams.teammates(player, other));
		}
		UUID owner = TamerBonus.owner(entity);
		if (owner == null) {
			return false;
		}
		if (owner.equals(player.getUUID())) {
			return true;
		}
		return player.level().getServer().getPlayerList().getPlayer(owner) != null
				&& (!battleRoyale || com.mayhem.game.BrTeams.teammates(player.getUUID(), owner, player.level().getServer()));
	}

	public static List<LivingEntity> allies(ServerPlayer player, double radius) {
		return player.level().getEntitiesOfClass(LivingEntity.class, new AABB(player.blockPosition()).inflate(radius),
				e -> e.isAlive() && e.distanceToSqr(player) <= radius * radius && ally(player, e));
	}

	/** 회복 스킬 공통: 주는 회복량 보너스 + 성직자 3단계 흡수. @return 실제로 회복했는지 */
	public static boolean heal(ServerPlayer healer, LivingEntity target, float amount) {
		return heal(healer, target, amount, ModAttributes.value(healer, ModAttributes.HEAL_ABSORB) > 0);
	}

	/** 스킬을 쓰지 않아도 저절로 되풀이되는 회복: 흡수 체력을 주지 않는다(주면 끊임없이 다시 채워진다) */
	public static boolean healPassively(ServerPlayer healer, LivingEntity target, float amount) {
		return heal(healer, target, amount, false);
	}

	private static boolean heal(ServerPlayer healer, LivingEntity target, float amount, boolean shield) {
		if (!target.isAlive() || target.getHealth() >= target.getMaxHealth() && !shield) {
			return false;
		}
		Support.give(healer, target, () -> {
			target.heal(amount * (1 + (float) ModAttributes.value(healer, ModAttributes.HEAL_GIVEN)));
			if (shield) {
				target.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 600, 0), healer);
			}
		});
		if (amount >= 1) {
			com.mayhem.fx.SkillFx.spawn(healer.level(), target.position(), "heal_touch", Math.clamp(target.getBbWidth() * 1.2F, 0.6F, 2F), 16, target);
		} else {
			healer.level().sendParticles(ParticleTypes.HEART, target.getX(), target.getY() + target.getBbHeight() + 0.3, target.getZ(),
					1, 0.3, 0.1, 0.3, 0);
		}
		return true;
	}

	/** 사제 직업({@code mayhem:heal_aura}): {@link #AURA_TICKS}마다 근처 아군(자신 포함) 회복 */
	public static void aura(ServerPlayer player) {
		float amount = (float) ModAttributes.value(player, ModAttributes.HEAL_AURA);
		if (amount > 0 && player.isAlive() && !player.isSpectator()) {
			allies(player, BELL_RADIUS).forEach(ally -> healPassively(player, ally, amount));
		}
	}

	/** mixin/LivingEntityHealMixin: 받는 회복량 */
	public static float received(LivingEntity entity, float amount) {
		double bonus = ModAttributes.value(entity, ModAttributes.HEAL_RECEIVED);
		amount = bonus > 0 ? amount * (1 + (float) bonus) : amount;
		return amount * Bleed.healScale(entity);
	}

	public static float modify(LivingEntity target, DamageSource source, float amount) {
		if (source.getEntity() instanceof ServerPlayer attacker && attacker != target) {
			double bonus = target.is(EntityTypeTags.UNDEAD) ? ModAttributes.value(attacker, ModAttributes.UNDEAD_DAMAGE)
					: target instanceof ServerPlayer victim && com.mayhem.race.Races.undead(victim)
							? ModAttributes.value(attacker, ModAttributes.UNDEAD_RACE_DAMAGE) : 0;
			if (bonus > 0) {
				amount *= 1 + (float) bonus;
			}
		}
		return amount;
	}

	/** 신성의 의지로 무적인가 */
	public static boolean shielded(LivingEntity entity) {
		Integer until = SHIELD_UNTIL.get(entity.getUUID());
		return until != null && entity.level().getServer() != null && entity.level().getServer().getTickCount() < until;
	}

	private static void divineWill(ServerPlayer player) {
		if (ModAttributes.value(player, ModAttributes.DIVINE_WILL) <= 0 || !player.isAlive()
				|| player.getHealth() > player.getMaxHealth() * DIVINE_THRESHOLD) {
			return;
		}
		int now = player.level().getServer().getTickCount();
		if (DIVINE_READY.getOrDefault(player.getUUID(), 0) > now) {
			return;
		}
		DIVINE_READY.put(player.getUUID(), now + DIVINE_COOLDOWN);
		SHIELD_UNTIL.put(player.getUUID(), now + DIVINE_TICKS);
		Skills.sound(player, ModSounds.SKILL_DIVINE, 1.2F);
		Skills.cue(player, "second_wind", 20);
		com.mayhem.fx.SkillFx.spawn(player.level(), player.position(), "divine", 1.15F, 20, player);
		player.sendSystemMessage(Component.translatable("mayhem.cleric.divine_will"), true);
	}

	/**
	 * 성수: 내가 던진 물약이 아군에게 닿을 때마다(효과마다) 불린다. healed(그 물약이 이미 회복시킨 대상)에 없으면 회복시킨다.
	 *
	 * @return 성수가 이 대상에게 적용되면 true(해로운 효과는 막아야 함)
	 */
	public static boolean holyWater(ServerPlayer user, LivingEntity target, java.util.Set<UUID> healed) {
		if (ModAttributes.value(user, ModAttributes.HOLY_WATER) <= 0 || !ally(user, target)) {
			return false;
		}
		if (healed.add(target.getUUID())) {
			heal(user, target, RaidSupport.value(user, HOLY_WATER_HEAL, 4));
		}
		return true;
	}

	/** 치유의 종: 8칸 안 아군을 6 × power 회복 */
	public static boolean healingBell(Skill.Context c) {
		ServerPlayer player = c.player();
		double radius = RaidSupport.radius(player, BELL_RADIUS);
		for (LivingEntity ally : allies(player, radius)) {
			heal(player, ally, BELL_HEAL * c.power());
		}
		// 판정 반경을 그리는 빛 고리
		int points = (int) Math.ceil(radius * 6);
		for (int i = 0; i < points; i++) {
			double angle = Math.PI * 2 * i / points;
			player.level().sendParticles(ParticleTypes.END_ROD, player.getX() + Math.cos(angle) * radius, player.getY() + 0.3,
					player.getZ() + Math.sin(angle) * radius, 1, 0, 0.1, 0, 0.01);
		}
		player.level().sendParticles(ParticleTypes.HAPPY_VILLAGER, player.getX(), player.getY() + 1.2, player.getZ(), 20, 1.5, 0.6,
				1.5, 0);
		Skills.sound(player, ModSounds.SKILL_HEAL_BELL, 1.4F);
		com.mayhem.fx.SkillFx.spawn(player.level(), player.position(), "heal_bell", (float) radius, 24, player);
		Skills.cue(player, "second_wind", 16);
		return true;
	}

	public static void init() {
	}
}
