package com.mayhem.combat;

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
