package com.mayhem.combat;

import com.mayhem.augment.ModAttributes;
import com.mayhem.skill.Skill;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * 창술사(2026-12-20). 창 증강 대부분은 데이터(held "#minecraft:spears")로 만든다.
 * <ul>
 * <li>{@code spear_reach}(긴 자루): 창을 들고 있으면 창 공격 사거리 +칸(mixin/AttackRangeMixin, 양쪽 사이드).</li>
 * <li>{@code spear_mounted}(기병 돌격): {@link NewDamageMods}.</li>
 * <li>스킬 spear_whirl(연속 찌르기): {@link #spearWhirl}.</li>
 * </ul>
 */
public final class Spearman {
	public static final String FLURRY_FX = "spear_flurry";
	public static final String PIERCE_FX = "spear_pierce";
	public static final int FLURRY_TICKS = 40;
	public static final int FLURRY_PERIOD = 10;
	public static final float FLURRY_DAMAGE = 2;
	public static final float FINAL_DAMAGE = 6;
	public static final double FLURRY_RANGE = 4.5;
	public static final double FLURRY_HALF_ANGLE = 35;
	public static final double FINAL_RANGE = 6;
	public static final double FINAL_HALF_ANGLE = 15;

	/** 창 또는 케라우노스(2026-12-21: 다른 무기 전용 증강을 모두 받음) */
	static boolean isSpear(net.minecraft.world.item.ItemStack stack) {
		return stack.is(ItemTags.SPEARS) || com.mayhem.item.ModItems.isKeraunos(stack);
	}

	private Spearman() {
	}

	/** AttackRangeMixin: 창을 든 플레이어의 사거리 보너스 */
	public static float reachBonus(Entity entity) {
		if (entity instanceof Player player && player.getAttributes().hasAttribute(ModAttributes.SPEAR_REACH)
				&& isSpear(player.getMainHandItem())) {
			return (float) player.getAttributeValue(ModAttributes.SPEAR_REACH);
		}
		return 0;
	}

	/** 연속 찌르기 상태: 남은 tick. */
	private static final java.util.Map<java.util.UUID, Flurry> FLURRIES = com.mayhem.ServerMemory.map();

	private record Flurry(ServerPlayer player, int startTick, float power) {
	}

	public static void register() {
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(Spearman::tick);
	}

	/**
	 * 연속 찌르기(spear_whirl, 2026-12-20 편집기 개편): 창을 들고 전방 부채꼴({@link #FLURRY_RANGE}칸, ±{@link #FLURRY_HALF_ANGLE}°)을
	 * {@link #FLURRY_TICKS} 동안 {@link #FLURRY_PERIOD} tick마다 {@link #FLURRY_DAMAGE} × power로 찌르고, 끝에 좁고 긴 찌르기
	 * ({@link #FINAL_RANGE}칸, ±{@link #FINAL_HALF_ANGLE}°)로 {@link #FINAL_DAMAGE} × power. 방향은 찌를 때마다 시선.
	 */
	public static boolean spearWhirl(Skill.Context c) {
		ServerPlayer player = c.player();
		if (!isSpear(player.getMainHandItem())) {
			player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("mayhem.skill.need_spear"), true);
			return false;
		}
		ServerLevel level = player.level();
		FLURRIES.put(player.getUUID(), new Flurry(player, level.getServer().getTickCount(), c.power()));
		com.mayhem.fx.SkillFx.spawn(level, player.position(), FLURRY_FX, (float) FLURRY_RANGE, FLURRY_TICKS + 2, player);
		jab(player, c.power());
		return true;
	}

	public static boolean channeling(ServerPlayer player) {
		return FLURRIES.containsKey(player.getUUID());
	}

	private static void tick(net.minecraft.server.MinecraftServer server) {
		if (FLURRIES.isEmpty()) {
			return;
		}
		int now = server.getTickCount();
		var it = FLURRIES.entrySet().iterator();
		while (it.hasNext()) {
			var entry = it.next();
			Flurry flurry = entry.getValue();
			ServerPlayer player = flurry.player();
			int age = now - flurry.startTick();
			if (player.isRemoved() || !player.isAlive() || player.isSpectator() || !isSpear(player.getMainHandItem())
					|| !com.mayhem.game.GameState.get(server).allowsSkills()) {
				it.remove();
				continue;
			}
			if (age >= FLURRY_TICKS) {
				it.remove();
				pierce(player, flurry.power());
			} else if (age > 0 && age % FLURRY_PERIOD == 0) {
				jab(player, flurry.power());
			} else if (age % (FLURRY_PERIOD / 2) == 0) {
				// 소리는 피해 사이에도 한 번 더: 쉬지 않고 찌르는 느낌
				jabSound(player);
			}
		}
	}

	private static void jab(ServerPlayer player, float power) {
		ServerLevel level = player.level();
		boolean hitAny = false;
		for (LivingEntity target : inCone(player, FLURRY_RANGE, FLURRY_HALF_ANGLE)) {
			// 연속 찌르기는 밀치지 않는다: 밀리면 다음 찌르기 범위를 벗어난다
			net.minecraft.world.phys.Vec3 before = target.getDeltaMovement();
			if (AugmentDamage.dealAs("spear_whirl", player, target, player.damageSources().playerAttack(player), FLURRY_DAMAGE * power,
					false)) {
				hitAny = true;
				target.setDeltaMovement(before);
				target.needsSync = true;
			}
		}
		coneParticles(player, FLURRY_RANGE, FLURRY_HALF_ANGLE, 10);
		jabSound(player);
		if (hitAny) {
			level.playSound(null, player.getX(), player.getY(), player.getZ(), com.mayhem.skill.ModSounds.SKILL_SPEAR_HIT,
					SoundSource.PLAYERS, 0.8F, 1.1F);
		}
	}

	private static void jabSound(ServerPlayer player) {
		ServerLevel level = player.level();
		level.playSound(null, player.getX(), player.getY(), player.getZ(), com.mayhem.skill.ModSounds.SKILL_SPEAR_JAB, SoundSource.PLAYERS,
				0.9F, 0.95F + level.getRandom().nextFloat() * 0.2F);
	}

	private static void pierce(ServerPlayer player, float power) {
		ServerLevel level = player.level();
		boolean hitAny = false;
		net.minecraft.world.phys.Vec3 look = player.getLookAngle();
		for (LivingEntity target : inCone(player, FINAL_RANGE, FINAL_HALF_ANGLE)) {
			if (AugmentDamage.dealAs("spear_whirl", player, target, player.damageSources().playerAttack(player), FINAL_DAMAGE * power,
					false)) {
				hitAny = true;
				target.push(look.x * 0.6, 0.15, look.z * 0.6);
				target.needsSync = true;
			}
		}
		com.mayhem.fx.SkillFx.spawn(level, player.position(), PIERCE_FX, (float) FINAL_RANGE, 12, player);
		coneParticles(player, FINAL_RANGE, FINAL_HALF_ANGLE, 18);
		com.mayhem.skill.Skills.cue(player, "dash", 8);
		level.playSound(null, player.getX(), player.getY(), player.getZ(), com.mayhem.skill.ModSounds.SKILL_SPEAR_PIERCE,
				SoundSource.PLAYERS, 1.1F, 0.9F);
		if (hitAny) {
			level.playSound(null, player.getX(), player.getY(), player.getZ(), com.mayhem.skill.ModSounds.SKILL_SPEAR_HIT,
					SoundSource.PLAYERS, 1F, 0.8F);
		}
	}

	/** 눈에서 시선 방향 원뿔 안(대상 몸 중심 기준)의 공격 가능한 대상. */
	public static java.util.List<LivingEntity> inCone(ServerPlayer player, double range, double halfAngle) {
		net.minecraft.world.phys.Vec3 eye = player.getEyePosition();
		net.minecraft.world.phys.Vec3 look = player.getLookAngle();
		double cos = Math.cos(Math.toRadians(halfAngle));
		return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(range), e -> {
			if (!Targets.canHit(player, e)) {
				return false;
			}
			if (com.mayhem.raid.BossGuard.isBoss(e)) {
				return Targets.centerWithin(e, eye, range) && Targets.facing(e, eye, look) >= cos;
			}
			net.minecraft.world.phys.Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
			double dist = to.length();
			// 붙어 있는 대상(몸 폭 안)은 각도와 관계없이 맞는다
			return dist <= range + e.getBbWidth() / 2 && (dist < e.getBbWidth() + 0.5 || to.normalize().dot(look) >= cos);
		});
	}

	/** 판정 원뿔과 같은 크기의 입자(끝 원호 + 찌르는 선). */
	private static void coneParticles(ServerPlayer player, double range, double halfAngle, int count) {
		ServerLevel level = player.level();
		net.minecraft.world.phys.Vec3 eye = player.getEyePosition().add(0, -0.3, 0);
		float yaw = player.getYRot();
		for (int i = 0; i < count; i++) {
			double a = -halfAngle + 2 * halfAngle * i / Math.max(1, count - 1);
			net.minecraft.world.phys.Vec3 dir = net.minecraft.world.phys.Vec3.directionFromRotation(player.getXRot(), (float) (yaw + a));
			net.minecraft.world.phys.Vec3 tip = eye.add(dir.scale(range));
			level.sendParticles(ParticleTypes.CRIT, tip.x, tip.y, tip.z, 1, 0.05, 0.05, 0.05, 0.02);
		}
		net.minecraft.world.phys.Vec3 look = player.getLookAngle();
		for (int i = 1; i <= 6; i++) {
			net.minecraft.world.phys.Vec3 p = eye.add(look.scale(range * i / 6));
			level.sendParticles(ParticleTypes.SWEEP_ATTACK, p.x, p.y, p.z, 0, look.x, look.y, look.z, 0);
		}
	}
}
