package com.mayhem.raid;

import com.mayhem.Mayhem;
import com.mayhem.combat.AugmentDamage;
import com.mayhem.raid.BossRig.Part;
import com.mayhem.raid.boss.DragonRig;
import com.mayhem.raid.boss.SiegeGiantRig;
import com.mayhem.skill.SkillService;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 보스의 부위 판정(양쪽 사이드). 근접은 조준선, 투사체는 날아온 길이 처음 닿는 부위로 정하고 배율은 보스 정의의 {@code parts}.
 * 범위 스킬·지속 피해에는 부위가 없다. 플레이어 히트박스 밖의 부위도 조준·투사체에 맞는다({@link #pick}).
 */
public final class BossParts {
	private static final Map<Identifier, Supplier<BossRig>> RIGS = Map.of(Mayhem.id("siege_giant"), SiegeGiantRig::new,
			Mayhem.id("ender_dragon"), DragonRig::new);
	private static final double REACH = 12;
	/** 핵을 조준할 때 늘어나는 근접 사거리(칸) */
	public static final double CORE_REACH = 1.5;
	/** 살짝 빗나간 조준을 받아 주는 폭(칸) */
	private static final double MARGIN = 0.4;

	/** 맞은 부위와 곳(월드 좌표) */
	public record Hit(Part part, Vec3 at) {
	}

	/** 마지막 피해의 부위와 배율(피해량 표시용). 부위가 없는 피해면 null */
	public record Impact(Hit hit, float multiplier) {
	}

	private static @Nullable Impact last;
	/** 잠깐 드러난 부위와 그동안의 배율 */
	private static @Nullable Part exposed;
	private static float exposedTaken;
	private static int exposedUntil;

	private BossParts() {
	}

	/** 한 순간의 자세를 잡은 뼈대와 월드 좌표 변환 */
	private record Posed(BossRig rig, int stage, Vec3 feet, Vec3 left, Vec3 front, double pixel) {
		Vec3 toModel(Vec3 at) {
			Vec3 d = at.subtract(feet);
			return new Vec3(d.dot(left) / pixel, BossRig.FLOOR - d.y / pixel, -d.dot(front) / pixel);
		}

		Vec3 toWorld(Vec3 at) {
			return feet.add(left.scale(at.x * pixel)).add(front.scale(-at.z * pixel)).add(0, (BossRig.FLOOR - at.y) * pixel, 0);
		}

		@Nullable Hit clip(Vec3 from, Vec3 to, double margin) {
			BossRig.Touch touch = rig.clip(toModel(from), toModel(to), stage, margin / pixel);
			return touch == null ? null : new Hit(touch.part(), toWorld(touch.at()));
		}
	}

	/** 이 보스의 새 뼈대. 없으면 null */
	public static @Nullable BossRig rig(Player boss) {
		Identifier id = boss.getAttached(BossBody.BOSS);
		Supplier<BossRig> supplier = id == null ? null : RIGS.get(id);
		return supplier == null ? null : supplier.get();
	}

	private static @Nullable Posed posed(Player boss) {
		BossRig rig = rig(boss);
		if (rig == null) {
			return null;
		}
		int stage = Math.clamp(boss.getAttachedOrElse(BossBody.STAGE, 0), 0, 2);
		BossAction action = boss.getAttached(BossBody.ACTION);
		rig.pose(new BossRig.Pose(boss.tickCount, stage, Mth.wrapDegrees(boss.getYHeadRot() - boss.yBodyRot),
				boss.walkAnimation.position(), boss.walkAnimation.speed(), boss.deathTime, action,
				action == null ? 0 : Math.max(0, boss.level().getGameTime() - action.start()), BossTrail.of(boss, 1), TailSwipe.of(boss, boss.yBodyRot, 0)));
		double yaw = boss.yBodyRot * Mth.DEG_TO_RAD;
		return new Posed(rig, stage, boss.position(), new Vec3(Math.cos(yaw), 0, Math.sin(yaw)),
				new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)), rig.pixel());
	}

	/** 지금 자세를 한 번만 계산해 여러 번 묻는다(봇의 조준) */
	public static final class Snapshot {
		private final Posed posed;

		private Snapshot(Posed posed) {
			this.posed = posed;
		}

		public @Nullable Hit clip(Vec3 from, Vec3 to) {
			return posed.clip(from, to, 0);
		}

		/** 등이 따로 있는 보스인지 */
		public boolean hasBack() {
			return posed.rig().hasBack();
		}

		/** 부위 상자마다 가운데(월드 좌표) */
		public java.util.List<Vec3> middles() {
			return posed.rig().middles(posed.stage()).stream().map(posed::toWorld).toList();
		}
	}

	public static @Nullable Snapshot snapshot(Player boss) {
		Posed posed = posed(boss);
		return posed == null ? null : new Snapshot(posed);
	}

	/** 이 부위에 맞으면 받는 배율. projectile = 화살처럼 감소를 받는 투사체인지 */
	public static float taken(Part part, boolean projectile) {
		BossDefinition def = BossBody.definition();
		if (def == null) {
			return 1;
		}
		float own = part == exposed && BossGuard.now() < exposedUntil ? exposedTaken : def.parts().getOrDefault(part.id(), 1F);
		return projectile && !def.projectiles().weak().contains(part.id()) ? own * def.projectiles().taken() : own;
	}

	/** 보스의 입(머리마다 하나, 월드 좌표). 없으면 빈 목록 */
	public static java.util.List<Vec3> mouths(Player boss) {
		Posed posed = posed(boss);
		return posed == null ? java.util.List.of() : posed.rig().mouths(posed.stage()).stream().map(posed::toWorld).toList();
	}

	/** 선분이 처음 닿는 부위. 없으면 null */
	public static @Nullable Hit clip(Player boss, Vec3 from, Vec3 to, double margin) {
		Posed posed = posed(boss);
		return posed == null ? null : posed.clip(from, to, margin);
	}

	/** 이 눈높이와 방향으로 보면 드러난 핵이 가장 먼저 닿는지 */
	public static boolean aimsAtCore(Entity target, Vec3 eye, Vec3 view) {
		Hit hit = BossGuard.isBoss(target) ? clip((Player) target, eye, eye.add(view.scale(REACH)), 0) : null;
		return hit != null && hit.part() == Part.CORE;
	}

	/** 사거리 검사용: 뻗은 팔까지 포함한 몸 */
	public static AABB bounds(Entity entity) {
		AABB box = entity.getBoundingBox();
		Posed posed = BossGuard.isBoss(entity) ? posed((Player) entity) : null;
		if (posed != null) {
			for (Vec3 corner : posed.rig().corners(posed.stage())) {
				Vec3 at = posed.toWorld(corner);
				box = box.minmax(new AABB(at, at));
			}
		}
		return box;
	}

	/** 히트박스로는 맞지 않았지만 부위에 닿는 보스. 없으면 null */
	public static @Nullable EntityHitResult pick(Level level, Entity self, Vec3 from, Vec3 to, Predicate<Entity> filter, double margin) {
		for (Player player : level.players()) {
			if (player != self && BossGuard.isBoss(player) && filter.test(player)) {
				Hit hit = clip(player, from, to, margin);
				if (hit != null) {
					return new EntityHitResult(player, hit.at());
				}
			}
		}
		return null;
	}

	/** ticks 동안 이 부위는 정의의 배율 대신 multiplier만큼 받는다. 공격이 끊기면 끝난다 */
	public static void expose(Part part, float multiplier, int ticks) {
		exposed = part;
		exposedTaken = multiplier;
		exposedUntil = BossGuard.now() + ticks;
	}

	static void cover() {
		exposed = null;
	}

	/** 이 피해가 맞은 부위의 배율. 약점이 아닌 곳에 맞은 투사체는 더 줄어든다. 부위가 없으면 1 */
	static float multiplier(ServerPlayer boss, DamageSource source) {
		last = null;
		BossDefinition def = BossBody.definition();
		if (def == null) {
			return 1;
		}
		Hit hit = find(boss, source);
		// 지팡이의 마법 미사일은 투사체 감소를 받지 않는다
		boolean resisted = shot(source) && !(source.getDirectEntity() instanceof com.mayhem.combat.MagicMissile) && (hit == null || !def.projectiles().weak().contains(hit.part().id()));
		float projectile = resisted ? def.projectiles().taken() : 1;
		if (hit == null) {
			return projectile;
		}
		float multiplier = taken(hit.part(), resisted);
		last = new Impact(hit, multiplier);
		return multiplier;
	}

	public static @Nullable Impact last(Entity target) {
		return BossGuard.isBoss(target) ? last : null;
	}

	/** 날아와 맞은 투사체(증강 스킬이 직접 주는 피해는 제외) */
	private static boolean shot(DamageSource source) {
		AugmentDamage.Hit augment = AugmentDamage.current();
		return (augment == null || augment.normalAttack()) && source.is(DamageTypeTags.IS_PROJECTILE)
				&& source.getDirectEntity() instanceof Projectile;
	}

	private static @Nullable Hit find(ServerPlayer boss, DamageSource source) {
		AugmentDamage.Hit augment = AugmentDamage.current();
		if (augment != null && !augment.normalAttack()) {
			return null;
		}
		Posed posed = posed(boss);
		if (posed == null) {
			return null;
		}
		if (shot(source) && source.getDirectEntity() instanceof Projectile projectile) {
			Vec3 way = projectile.getDeltaMovement().normalize();
			Vec3 from = projectile.position().subtract(way.scale(2));
			return trace(posed, from, from.add(way.scale(REACH)));
		}
		if (SkillService.isMeleeHit(source) && source.getDirectEntity() instanceof ServerPlayer attacker) {
			Vec3 eye = attacker.getEyePosition();
			Hit hit = trace(posed, eye, eye.add(attacker.getViewVector(1).scale(REACH)));
			if (hit != null && posed.rig().hasBack() && (hit.part() == Part.TORSO || hit.part() == Part.BACK)) {
				// 근접의 앞뒤는 때린 사람이 선 자리로
				Vec3 at = posed.toModel(attacker.position());
				hit = new Hit(BossRig.behind(at.x, at.z) ? Part.BACK : Part.TORSO, hit.at());
			}
			return hit;
		}
		return null;
	}

	private static @Nullable Hit trace(Posed posed, Vec3 from, Vec3 to) {
		Hit hit = posed.clip(from, to, 0);
		return hit == null ? posed.clip(from, to, MARGIN) : hit;
	}
}
