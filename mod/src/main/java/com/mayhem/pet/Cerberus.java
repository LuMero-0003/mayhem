package com.mayhem.pet;

import com.mayhem.combat.AugmentDamage;
import com.mayhem.combat.Bleed;
import com.mayhem.combat.Frost;
import com.mayhem.combat.Targets;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.phys.Vec3;

/**
 * 하데스의 케르베로스(2026-12-21, {@link Companions.Kind#CERBERUS}): 체력 100·공격력 10·방어력 10·이동 속도 0.5·크기 3.6,
 * 화염 면역, 죽으면 60초 뒤 부활. 앉기(대기)는 모습이 없어 쓰지 않는다(주인이 우클릭해도 바로 일어선다). 공격 대상({@link PetCombat})이 범위 안에 있을 때만 머리마다 스킬을 쓴다(각 쿨다운 20초).
 * <ul>
 * <li>왼쪽 머리: 불덩이({@link #FIREBALL_RANGE}칸 안, 바닐라 작은 화염구).</li>
 * <li>오른쪽 머리: 물기({@link #BITE_RANGE}칸 안) = 공격력만큼 피해 + 출혈 IV 3초.</li>
 * <li>가운데 머리: 한기 3초({@link #BREATH_RANGE}칸·±{@link #BREATH_ANGLE}° 원뿔), 0.25초마다 {@link #BREATH_DAMAGE} 피해 + 빙결 I 2초.</li>
 * </ul>
 * 피해는 주인의 증강 피해(출처 "hades")로 친다. 모델·움직임·스킬 이펙트는 임시(큰 늑대·바닐라 입자).
 */
public final class Cerberus {
	public static final double HEALTH = 100;
	public static final double ATTACK = 10;
	public static final double ARMOR = 10;
	/** 2026-12-21 메모: 이동 속도·크기 2배, 부활 60초({@link Companions.Kind#CERBERUS}), 화염 면역 */
	public static final double SPEED = 0.5;
	public static final double SCALE = 3.6;
	public static final int COOLDOWN = 400;
	public static final double FIREBALL_RANGE = 16;
	public static final double BITE_RANGE = 3.5;
	public static final double BREATH_RANGE = 6;
	public static final double BREATH_ANGLE = 35;
	public static final int BREATH_TICKS = 60;
	public static final int BREATH_INTERVAL = 5;
	public static final float BREATH_DAMAGE = 1.5F;
	public static final int BLEED_TICKS = 60;
	public static final int FREEZE_TICKS = 40;

	private static final class Heads {
		int fireballAt;
		int biteAt;
		int breathAt;
		int breathing;
	}

	private static final Map<Mob, Heads> HEADS = new WeakHashMap<>();

	public static final net.minecraft.resources.ResourceKey<net.minecraft.world.entity.EntityType<?>> KEY =
			net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, com.mayhem.Mayhem.id("cerberus"));
	/** 케르베로스 엔티티: 바닐라 늑대 클래스 그대로(길들임·따라오기·탑승 등), 모습만 전용(클라이언트 CerberusRenderer) */
	public static final net.minecraft.world.entity.EntityType<Wolf> TYPE = net.minecraft.core.Registry.register(
			net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE, KEY,
			net.minecraft.world.entity.EntityType.Builder.<Wolf>of(Wolf::new, net.minecraft.world.entity.MobCategory.CREATURE)
					.sized(0.6F, 0.85F).fireImmune().clientTrackingRange(10).build(KEY));
	/** 머리 동작(클라이언트 애니메이션): 게임 시간 × 4 + 머리(1 왼쪽 불덩이, 2 가운데 한기, 3 오른쪽 물기) */
	public static final net.fabricmc.fabric.api.attachment.v1.AttachmentType<Long> ACTION =
			net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry.<Long>builder()
					.syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG.cast(),
							net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate.all())
					.buildAndRegister(com.mayhem.Mayhem.id("cerberus_action"));
	public static final int HEAD_FIRE = 1;
	public static final int HEAD_FROST = 2;
	public static final int HEAD_BITE = 3;

	private Cerberus() {
	}

	public static void register() {
		net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(TYPE, Wolf.createAttributes());
		ServerTickEvents.END_SERVER_TICK.register(Cerberus::tick);
	}

	static void setup(Wolf wolf) {
		wolf.getAttribute(Attributes.MAX_HEALTH).setBaseValue(HEALTH);
		wolf.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(ATTACK);
		wolf.getAttribute(Attributes.ARMOR).setBaseValue(ARMOR);
		wolf.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(SPEED);
		wolf.getAttribute(Attributes.SCALE).setBaseValue(SCALE);
	}

	private static void tick(MinecraftServer server) {
		int now = server.getTickCount();
		for (ServerPlayer owner : server.getPlayerList().getPlayers()) {
			if (Companions.companion(owner, Companions.Kind.CERBERUS) instanceof Mob mob && mob.isAlive()
					&& mob.level() instanceof ServerLevel level) {
				act(owner, mob, level, now);
			}
		}
	}

	private static void act(ServerPlayer owner, Mob mob, ServerLevel level, int now) {
		// 앉기(대기)는 케르베로스 모델에 자세가 없어 구분되지 않으므로 쓰지 않는다(2026-12-21)
		if (mob instanceof Wolf wolf && (wolf.isOrderedToSit() || wolf.isInSittingPose())) {
			wolf.setOrderedToSit(false);
			wolf.setInSittingPose(false);
		}
		Heads heads = HEADS.computeIfAbsent(mob, m -> new Heads());
		LivingEntity target = mob.getTarget();
		boolean valid = target != null && target.isAlive() && target.level() == level && Targets.canHit(owner, target);
		if (heads.breathing > 0) {
			heads.breathing--;
			breath(owner, mob, level, heads.breathing % BREATH_INTERVAL == 0);
		}
		if (!valid || !com.mayhem.game.GameState.get(level.getServer()).allowsSkills()) {
			return;
		}
		double distance = mob.distanceTo(target);
		if (now >= heads.biteAt && distance <= BITE_RANGE + mob.getBbWidth() / 2) {
			heads.biteAt = now + COOLDOWN;
			bite(owner, mob, level, target);
		} else if (now >= heads.breathAt && distance <= BREATH_RANGE) {
			heads.breathAt = now + COOLDOWN;
			heads.breathing = BREATH_TICKS;
			mob.getLookControl().setLookAt(target);
			act(mob, level, HEAD_FROST);
			com.mayhem.fx.SkillFx.spawn(level, mob.position(), "frost_breath", (float) BREATH_RANGE, BREATH_TICKS, mob);
			level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.PLAYER_HURT_FREEZE, SoundSource.NEUTRAL, 1.2F, 0.6F);
		} else if (now >= heads.fireballAt && distance <= FIREBALL_RANGE && mob.hasLineOfSight(target)) {
			heads.fireballAt = now + COOLDOWN;
			fireball(mob, level, target);
		}
	}

	private static void act(Mob mob, ServerLevel level, int head) {
		mob.setAttached(ACTION, level.getGameTime() * 4 + head);
	}

	private static Vec3 mouth(Mob mob) {
		return mob.getEyePosition().add(mob.getLookAngle().scale(mob.getBbWidth() * 0.6));
	}

	private static void fireball(Mob mob, ServerLevel level, LivingEntity target) {
		Vec3 from = mouth(mob);
		Vec3 dir = target.getBoundingBox().getCenter().subtract(from).normalize();
		act(mob, level, HEAD_FIRE);
		SmallFireball ball = new SmallFireball(level, mob, dir);
		ball.setPos(from.x, from.y, from.z);
		level.addFreshEntity(ball);
		level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.BLAZE_SHOOT, SoundSource.NEUTRAL, 1F, 0.8F);
	}

	private static void bite(ServerPlayer owner, Mob mob, ServerLevel level, LivingEntity target) {
		float damage = (float) mob.getAttributeValue(Attributes.ATTACK_DAMAGE);
		if (AugmentDamage.dealAs("hades", owner, target, level.damageSources().mobAttack(mob), damage, false)) {
			Bleed.apply(target, BLEED_TICKS, 3, owner);
		}
		act(mob, level, HEAD_BITE);
		com.mayhem.fx.SkillFx.spawn(level, target.position().add(0, target.getBbHeight() * 0.55, 0), "cerberus_bite",
				Math.max(0.6F, target.getBbWidth() * 1.2F), 9, null);
		level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.NEUTRAL, 1.2F, 0.6F);
	}

	private static void breath(ServerPlayer owner, Mob mob, ServerLevel level, boolean hit) {
		if (mob.getTarget() != null) {
			mob.getLookControl().setLookAt(mob.getTarget());
		}
		Vec3 from = mouth(mob);
		Vec3 look = mob.getLookAngle();
		for (int i = 0; i < 6; i++) {
			double d = 0.5 + mob.getRandom().nextDouble() * BREATH_RANGE;
			Vec3 at = from.add(look.scale(d));
			double spread = d * Math.tan(Math.toRadians(BREATH_ANGLE)) * 0.6;
			level.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y, at.z, 1, spread, spread * 0.5, spread, 0.02);
		}
		if (!hit) {
			return;
		}
		double cos = Math.cos(Math.toRadians(BREATH_ANGLE));
		// 조련사·소환사 공격력 보너스를 한기에도: 기본 공격력 대비 현재 공격력 비율만큼(2026-12-21)
		float damage = BREATH_DAMAGE * (float) (mob.getAttributeValue(Attributes.ATTACK_DAMAGE) / ATTACK);
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(BREATH_RANGE),
				e -> e != mob && Targets.canHit(owner, e))) {
			Vec3 to = e.getBoundingBox().getCenter().subtract(from);
			if (to.length() > BREATH_RANGE || to.normalize().dot(look) < cos) {
				continue;
			}
			if (AugmentDamage.dealOverTimeAs("hades", owner, e, level.damageSources().freeze(), damage)) {
				Frost.freeze(e, FREEZE_TICKS, 0, owner);
			}
		}
	}
}