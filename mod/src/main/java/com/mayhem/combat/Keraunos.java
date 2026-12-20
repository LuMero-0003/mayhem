package com.mayhem.combat;

import com.mayhem.Mayhem;
import com.mayhem.item.ModItems;
import com.mayhem.wild.Sailor;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 제우스의 케라우노스(2026-12-21). 무기 자체는 item/KeraunosItem·ModItems.KERAUNOS.
 * <ul>
 * <li>당기는 시간: 삼지창(10 tick, 삼지창 당기기 증강 포함) × (1 − {@link ModItems#KERAUNOS_CHARGE_CUT}).</li>
 * <li>번개 투척({@link KeraunosBolt}): 손의 무기는 그대로라 연속으로 던진다. 피해 9 + 공격력 보너스, 화살 효과를 받는다.</li>
 * <li>닿으면(대상·블록) 낙뢰 + 충격파: 반경 {@link #SHOCK_RADIUS} 증강 피해 {@link #SHOCK_DAMAGE}, 블록 파괴
 * (위력 {@link #SHOCK_BREAK_POWER}, 몹 그리핑 규칙을 따름). 던진 사람은 자기 낙뢰에 맞지 않는다.</li>
 * </ul>
 * 모습: 무기 = Blender 메시(클라이언트 item/KeraunosRenderer), 날아가는 번개 = KeraunosBoltRenderer, 충격파 = SkillFx "keraunos_strike".
 */
public final class Keraunos {
	public static final ResourceKey<EntityType<?>> BOLT_KEY = ResourceKey.create(Registries.ENTITY_TYPE, Mayhem.id("keraunos_bolt"));
	public static final EntityType<KeraunosBolt> BOLT_TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, BOLT_KEY,
			EntityType.Builder.<KeraunosBolt>of(KeraunosBolt::new, MobCategory.MISC).sized(0.5F, 0.5F)
					.clientTrackingRange(4).updateInterval(20).build(BOLT_KEY));
	public static final int BASE_CHARGE_TICKS = 10;
	public static final float THROW_POWER = 2.5F;
	public static final float THROW_BONUS = 1F;
	public static final double SHOCK_RADIUS = 3;
	public static final float SHOCK_DAMAGE = 6;
	public static final float SHOCK_BREAK_POWER = 1.5F;

	/** 케라우노스가 일으킨 낙뢰(던진 사람 면역 판정) */
	private static final Set<LightningBolt> BOLTS = Collections.newSetFromMap(new WeakHashMap<>());

	private static final ExplosionDamageCalculator BLOCKS_ONLY = new ExplosionDamageCalculator() {
		@Override
		public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
			return false;
		}

		@Override
		public float getKnockbackMultiplier(Entity entity) {
			return 0;
		}
	};

	private Keraunos() {
	}

	public static void register() {
	}

	public static int chargeTicks(LivingEntity entity) {
		return Math.max(1, (int) Math.ceil(Sailor.chargeTicks(entity, BASE_CHARGE_TICKS) * (1 - ModItems.KERAUNOS_CHARGE_CUT) - 1.0E-6));
	}

	public static void throwBolt(ServerPlayer player, ItemStack weapon) {
		ServerLevel level = player.level();
		// 궁수 화살 복제도 받는다(2026-12-21): 다중 발사(궁수 6, 다 당긴 뒤에만 던지므로 항상) ±10° 2발, 분열은 각 번개마다 4° 1발 더
		List<Float> angles = new ArrayList<>(List.of(0F));
		if (player.getAttributeValue(Archery.VOLLEY) > 0) {
			angles.add(Archery.VOLLEY_ANGLE);
			angles.add(-Archery.VOLLEY_ANGLE);
		}
		if (player.getAttributeValue(Archery.SPLIT) > 0) {
			for (float angle : List.copyOf(angles)) {
				angles.add(angle + (angle == 0F ? Archery.SPLIT_ANGLE : -Archery.SPLIT_ANGLE));
			}
		}
		for (float angle : angles) {
			KeraunosBolt bolt = new KeraunosBolt(level, player, weapon);
			bolt.shootFromRotation(player, player.getXRot(), player.getYRot() + angle, 0F, THROW_POWER, 1F);
			Sailor.onThrown(player, bolt);
			level.addFreshEntity(bolt);
		}
		level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 1F, 1.3F);
		level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_RIPTIDE_1, SoundSource.PLAYERS, 0.6F, 1.6F);
	}

	/** 낙뢰 + 충격파 */
	static void strike(ServerLevel level, KeraunosBolt bolt, Vec3 at) {
		ServerPlayer owner = bolt.getOwner() instanceof ServerPlayer player ? player : null;
		LightningBolt lightning = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
		if (lightning != null) {
			lightning.snapTo(at.x, at.y, at.z);
			if (owner != null) {
				lightning.setCause(owner);
			}
			BOLTS.add(lightning);
			level.addFreshEntity(lightning);
		}
		if (owner != null) {
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(SHOCK_RADIUS),
					e -> Targets.canHit(owner, e) && e.position().distanceToSqr(at) <= SHOCK_RADIUS * SHOCK_RADIUS)) {
				AugmentDamage.dealAs("keraunos", owner, e, level.damageSources().lightningBolt(), SHOCK_DAMAGE, false);
				Vec3 away = e.position().subtract(at).multiply(1, 0, 1);
				Vec3 dir = away.lengthSqr() < 1.0E-4 ? Vec3.ZERO : away.normalize();
				e.push(dir.x * 0.6, 0.3, dir.z * 0.6);
				e.needsSync = true;
			}
		}
		level.explode(owner, null, BLOCKS_ONLY, at.x, at.y, at.z, SHOCK_BREAK_POWER, false, Level.ExplosionInteraction.MOB);
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y + 0.5, at.z, 40, SHOCK_RADIUS * 0.4, 0.4, SHOCK_RADIUS * 0.4, 0.4);
		// 번쩍임 → 0.1초 뒤 충격파 고리(판정 반경) → 땅에 빛나는 균열이 식으며 사라짐(클라이언트 fx/SkillFxOlympus)
		com.mayhem.fx.SkillFx.spawn(level, groundAt(level, at), "keraunos_strike", (float) SHOCK_RADIUS, STRIKE_FX_TICKS, null);
	}

	public static final int STRIKE_FX_TICKS = 50;

	/** 충격파 이펙트는 맞은 자리 아래 바닥 높이에(최대 3칸 아래까지) */
	private static Vec3 groundAt(ServerLevel level, Vec3 at) {
		net.minecraft.core.BlockPos.MutableBlockPos pos = net.minecraft.core.BlockPos.containing(at).mutable();
		for (int i = 0; i < 4; i++) {
			if (!level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()) {
				return new Vec3(at.x, pos.getY() + 0.02, at.z);
			}
			pos.move(net.minecraft.core.Direction.DOWN);
		}
		return at;
	}

	/** 케라우노스 낙뢰는 던진 사람을 맞히지 않는다(Swordsman.immuneToLightning) */
	public static boolean ownBolt(Entity entity, LightningBolt bolt) {
		return bolt.getCause() == entity && BOLTS.contains(bolt);
	}
}