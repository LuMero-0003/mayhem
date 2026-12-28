package com.mayhem.raid.bot;

import com.mayhem.combat.Ballistics;
import com.mayhem.combat.Shot;
import com.mayhem.raid.BossParts;
import com.mayhem.raid.BossRig;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** 보스의 약점 고르기: 실제로 처음 닿는 부위의 배율이 가장 높은 곳. */
final class BotAim {
	/** 겨눌 곳과 그 배율 */
	record Spot(Vec3 at, float taken) {
	}

	private BotAim() {
	}

	/** eye에서 reach 안에 닿는 곳. arrow = 투사체 감소를 받는지, feet = 근접이면 때리는 사람이 선 자리(등은 선 자리로 정해진다) */
	static @Nullable Spot best(ServerPlayer shooter, ServerPlayer boss, BossParts.Snapshot body, Vec3 eye, double reach, boolean arrow, boolean melee) {
		Spot best = null;
		double nearest = Double.MAX_VALUE;
		for (Vec3 middle : body.middles()) {
			Vec3 way = middle.subtract(eye);
			BossParts.Hit hit = body.clip(eye, middle.add(way.normalize().scale(2)));
			if (hit == null) {
				continue;
			}
			double distance = hit.at().distanceTo(eye);
			double allowed = melee && hit.part() == BossRig.Part.CORE ? reach + BossParts.CORE_REACH : reach;
			if (distance > allowed || !melee && !free(shooter, eye, hit.at())) {
				continue;
			}
			BossRig.Part part = hit.part();
			if (melee && (part == BossRig.Part.TORSO || part == BossRig.Part.BACK)) {
				part = behind(boss, eye) && body.hasBack() ? BossRig.Part.BACK : BossRig.Part.TORSO;
			}
			float taken = BossParts.taken(part, arrow);
			if (best == null || taken > best.taken + 0.01F || taken > best.taken - 0.01F && distance < nearest) {
				best = new Spot(hit.at(), taken);
				nearest = distance;
			}
		}
		return best;
	}

	static boolean behind(ServerPlayer boss, Vec3 from) {
		Vec3 front = Vec3.directionFromRotation(0, boss.yBodyRot);
		Vec3 to = from.subtract(boss.position()).multiply(1, 0, 1);
		return to.lengthSqr() > 0.01 && to.normalize().dot(front) <= -0.5;
	}

	private static boolean free(ServerPlayer player, Vec3 from, Vec3 to) {
		return player.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
	}

	/** shot으로 at을 맞히게 본다. drift = 맞힐 상대가 한 tick에 움직이는 거리, off = 어긋나는 각도(도) */
	static void shoot(BotBody bot, Vec3 at, Shot shot, Vec3 drift, double offYaw, double offPitch) {
		ServerPlayer player = bot.player();
		Vec3 eye = player.getEyePosition();
		double flight = shot.speed() <= 0 ? 0 : at.distanceTo(eye) / shot.speed();
		Vec3 to = at.add(drift.scale(flight)).subtract(eye).add(0, shot.below(), 0);
		float pitch = Ballistics.pitch(to.horizontalDistance(), to.y, shot.speed(), shot.gravity(), shot.thrown()) - shot.lift();
		bot.face((float) (Math.toDegrees(Math.atan2(-to.x, to.z)) + offYaw), (float) (pitch + offPitch));
	}
}
