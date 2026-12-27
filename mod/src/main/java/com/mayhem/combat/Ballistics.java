package com.mayhem.combat;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 떨어지는 투사체가 겨눈 지점을 지나가게 하는 각도(토벌자 탑뷰의 자동 보정). 바닐라처럼 매 tick 1%씩 느려지고 중력만큼 떨어진다. */
public final class Ballistics {
	public static final double ARROW = 0.05;
	public static final double THROWN = 0.03;
	public static final double POTION = 0.05;
	private static final double DRAG = 0.99;
	private static final double STEEPEST = 60;

	private Ballistics() {
	}

	/** 수평으로 flat, 위로 up만큼 떨어진 곳을 지나는 낮은 궤도의 시선 각도(도, 위가 음수). 닿지 않으면 가장 가까이 가는 각도. thrown = 화살이 아니라 던지는 물건 */
	public static float pitch(double flat, double up, double speed, double gravity, boolean thrown) {
		double direct = Math.toDegrees(Math.atan2(up, flat));
		if (gravity <= 0 || flat < 0.5) {
			return (float) -direct;
		}
		double best = direct;
		double closest = Double.NEGATIVE_INFINITY;
		for (double angle = direct; angle <= Math.max(direct, STEEPEST); angle += 0.5) {
			double height = height(flat, angle, speed, gravity, thrown);
			if (height >= up) {
				double low = angle - 0.5;
				double high = angle;
				for (int i = 0; i < 8; i++) {
					double middle = (low + high) / 2;
					if (height(flat, middle, speed, gravity, thrown) < up) {
						low = middle;
					} else {
						high = middle;
					}
				}
				return (float) -high;
			}
			if (height > closest) {
				closest = height;
				best = angle;
			}
		}
		return (float) -best;
	}

	/** from에서 쏜 것이 블록에 막히지 않고 to까지 가는가 */
	public static boolean open(Level level, Entity shooter, Vec3 from, Vec3 to, double speed, double gravity, boolean thrown) {
		Vec3 way = to.subtract(from);
		double flat = way.horizontalDistance();
		if (gravity <= 0 || flat < 0.5) {
			return free(level, shooter, from, to);
		}
		double angle = Math.toRadians(-pitch(flat, way.y, speed, gravity, thrown));
		Vec3 ahead = way.multiply(1 / flat, 0, 1 / flat);
		Vec3 motion = ahead.scale(Math.cos(angle) * speed).add(0, Math.sin(angle) * speed, 0);
		Vec3 at = from;
		for (int tick = 0; tick < 100; tick++) {
			if (thrown) {
				motion = motion.add(0, -gravity, 0).scale(DRAG);
			}
			double left = flat - at.subtract(from).horizontalDistance();
			double pace = motion.horizontalDistance();
			Vec3 next = pace >= left ? to : at.add(motion);
			if (!free(level, shooter, at, next)) {
				return false;
			}
			if (pace >= left) {
				return true;
			}
			at = next;
			if (!thrown) {
				motion = motion.scale(DRAG).add(0, -gravity, 0);
			}
		}
		return false;
	}

	private static boolean free(Level level, Entity shooter, Vec3 from, Vec3 to) {
		return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter)).getType() == HitResult.Type.MISS;
	}

	/** 몸(box)에서 쏜 것이 닿는 부분: aim이 막혀 있으면(높은 기둥 위의 수정, 턱 아래의 적) 나를 향한 면을 위에서부터 찾는다. 모두 막혔으면 aim */
	public static Vec3 visible(Level level, Entity shooter, Vec3 from, AABB box, Vec3 aim, double speed, double gravity, boolean thrown) {
		if (open(level, shooter, from, aim, speed, gravity, thrown)) {
			return aim;
		}
		Vec3 middle = box.getCenter();
		Vec3 near = new Vec3(Math.clamp(from.x, box.minX, box.maxX), middle.y, Math.clamp(from.z, box.minZ, box.maxZ));
		Vec3 side = near.subtract(middle).cross(new Vec3(0, 1, 0));
		for (double up : new double[] {0.7, 0.8, 0.9, 0.96, 0.45, 0.2}) {
			for (double across : new double[] {0, 0.6, -0.6}) {
				Vec3 at = middle.lerp(near, 0.9).add(side.scale(across));
				at = new Vec3(Math.clamp(at.x, box.minX + 0.05, box.maxX - 0.05), Mth.lerp(up, box.minY, box.maxY), Math.clamp(at.z, box.minZ + 0.05, box.maxZ - 0.05));
				if (open(level, shooter, from, at, speed, gravity, thrown)) {
					return at;
				}
			}
		}
		return aim;
	}

	/** 그 각도로 쏘면 flat만큼 나아갔을 때의 높이. 거기까지 가지 못하면 아주 낮은 값 */
	private static double height(double flat, double angle, double speed, double gravity, boolean thrown) {
		double vx = Math.cos(Math.toRadians(angle)) * speed;
		double vy = Math.sin(Math.toRadians(angle)) * speed;
		if (thrown) {
			// 던지는 물건은 움직이기 전에 먼저 떨어지고 느려진다
			vx *= DRAG;
			vy = (vy - gravity) * DRAG;
		}
		double x = 0;
		double y = 0;
		for (int tick = 0; tick < 200; tick++) {
			if (x + vx >= flat) {
				return y + vy * (flat - x) / vx;
			}
			x += vx;
			y += vy;
			vx *= DRAG;
			vy = thrown ? (vy - gravity) * DRAG : vy * DRAG - gravity;
		}
		return -1000 + x;
	}
}
