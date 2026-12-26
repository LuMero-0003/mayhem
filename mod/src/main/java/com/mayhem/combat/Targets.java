package com.mayhem.combat;

import com.mayhem.game.ClearService;
import com.mayhem.pet.TamerBonus;
import com.mayhem.raid.BossFlight;
import com.mayhem.raid.BossGuard;
import com.mayhem.raid.RaidTeams;
import com.mayhem.raid.boss.DragonCrystal;
import java.util.Comparator;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 증강 효과·액티브 스킬의 대상 판정(2026-12-13 결정): 모든 생명체를 맞힐 수 있다.
 * 제외: 자신, 관전자, 갑옷 거치대, 크리에이티브 플레이어, PVP가 꺼진 상황의 다른 플레이어,
 * 자신의 소환수·길들인 동물, PVP가 꺼진 상황의 다른 플레이어(아군)의 소환수·길들인 동물.
 * 대상을 하나 고르는 스킬(폭풍 소환·꿀벌·킬 오라)은 {@link #PRIORITY}: 적 플레이어 → 적대 몹 → 평화 몹 → 중립 몹.
 */
public final class Targets {
	private Targets() {
	}

	public static boolean canHit(ServerPlayer attacker, LivingEntity e) {
		if (e == attacker || !e.isAlive() || e.isSpectator() || e instanceof ArmorStand) {
			return false;
		}
		if (BossFlight.hidden(e) || e instanceof DragonCrystal && BossGuard.isBoss(attacker)) {
			return false;
		}
		boolean pvp = ClearService.pvpNow(attacker.level().getServer());
		if (e instanceof Player other) {
			return !other.isCreative() && pvp && !com.mayhem.game.BrTeams.teammates(attacker, other);
		}
		UUID owner = TamerBonus.owner(e);
		if (owner != null && (owner.equals(attacker.getUUID()) || !pvp
				|| com.mayhem.game.BrTeams.teammates(attacker.getUUID(), owner, attacker.level().getServer()))) {
			return false;
		}
		return true;
	}

	/**
	 * e가 from에서 radius 안에 있는가. 보통은 발 위치로 재고, 거대한 보스는 몸에서 가장 가까운 곳으로 잰다
	 * (파성거인은 폭 3.8칸·키 11.5칸이라 발 가운데로 재면 바로 앞에서도 빗나간다).
	 */
	public static boolean within(LivingEntity e, Vec3 from, double radius) {
		return (BossGuard.isBoss(e) ? e.getBoundingBox().distanceToSqr(from) : e.position().distanceToSqr(from)) <= radius * radius;
	}

	/** {@link #within}과 같지만 보통 대상은 몸 중심으로 잰다 */
	public static boolean centerWithin(LivingEntity e, Vec3 from, double radius) {
		return (BossGuard.isBoss(e) ? e.getBoundingBox().distanceToSqr(from) : e.getBoundingBox().getCenter().distanceToSqr(from))
				<= radius * radius;
	}

	/** 눈에서 e 쪽을 보는 방향과 시선의 각도 차 코사인. 거대한 보스는 시선에 가장 가까운 몸의 지점으로 잰다 */
	public static double facing(LivingEntity e, Vec3 eye, Vec3 look) {
		Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
		if (BossGuard.isBoss(e)) {
			AABB box = e.getBoundingBox();
			Vec3 ahead = eye.add(look.scale(Math.sqrt(box.distanceToSqr(eye))));
			to = new Vec3(Math.clamp(ahead.x, box.minX, box.maxX), Math.clamp(ahead.y, box.minY, box.maxY),
					Math.clamp(ahead.z, box.minZ, box.maxZ)).subtract(eye);
			if (to.lengthSqr() < 1.0E-6) {
				return 1;
			}
		}
		return to.normalize().dot(look);
	}

	/** at까지의 시선이 거대한 보스의 몸에 먼저 닿으면 보스의 발밑. 아니면 at 그대로 */
	public static Vec3 overBoss(ServerPlayer player, Vec3 at) {
		Vec3 eye = player.getEyePosition();
		return RaidTeams.boss(player.level().getServer())
				.filter(boss -> boss != player && boss.level() == player.level() && BossGuard.isBoss(boss))
				.filter(boss -> boss.getBoundingBox().contains(eye) || boss.getBoundingBox().clip(eye, at).isPresent())
				.map(boss -> boss.position()).orElse(at);
	}

	/** 0 적 플레이어, 1 적대 몹, 2 평화 몹, 3 중립 몹 */
	public static int rank(LivingEntity e) {
		if (e instanceof Player) {
			return 0;
		}
		if (e instanceof Enemy) {
			return 1;
		}
		return e instanceof NeutralMob ? 3 : 2;
	}

	public static final Comparator<LivingEntity> PRIORITY = Comparator.comparingInt(Targets::rank);
}
