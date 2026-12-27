package com.mayhem.raid;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 보스 몸의 관성(양쪽 사이드가 저마다 센다): 몸이 돌면 꼬리가 마디마다 늦게 따라오고, 움직이는 쪽으로 기운다.
 * 모델과 부위 판정의 자세({@link BossRig.Pose#trail})에 쓴다.
 */
public final class BossTrail {
	/** 플레이어마다 하나({@code PlayerRaidBossMixin}) */
	public interface Holder {
		BossTrail mayhem$trail();
	}

	/** 꼬리 마디 수 */
	public static final int SEGMENTS = 5;
	/** 마디 하나가 앞 마디보다 뒤처질 수 있는 각도(도) */
	private static final float[] LIMIT = {12, 16, 20, 22, 24};
	private static final float FOLLOW = 0.32F;
	/** 순간이동은 움직임으로 보지 않는다(칸/tick) */
	private static final double JUMP = 3;

	/**
	 * @param turn 도는 빠르기(도/tick, 오른쪽이 양수)
	 * @param lag 마디마다 앞 마디에서 뒤처진 각도(도, 오른쪽으로 돌 때 양수)
	 * @param forward 앞으로 가는 빠르기(칸/tick)
	 * @param side 왼쪽으로 가는 빠르기
	 */
	public record Sample(float turn, float[] lag, float forward, float side) {
		public static final Sample STILL = new Sample(0, new float[SEGMENTS], 0, 0);
	}

	private Sample old = Sample.STILL;
	private Sample now = Sample.STILL;
	private boolean started;
	private float lastYaw;
	private Vec3 lastAt = Vec3.ZERO;
	/** 풀어서 센 몸의 방향과 마디마다의 방향 */
	private float yaw;
	private final float[] chain = new float[SEGMENTS];

	public static Sample of(Player player, float partial) {
		return ((Holder) player).mayhem$trail().at(partial);
	}

	public void tick(Player player) {
		if (!started) {
			started = true;
			lastYaw = player.yBodyRot;
			lastAt = player.position();
		}
		float delta = Mth.wrapDegrees(player.yBodyRot - lastYaw);
		Vec3 way = player.position().subtract(lastAt);
		if (way.horizontalDistance() > JUMP) {
			way = Vec3.ZERO;
		}
		lastYaw = player.yBodyRot;
		lastAt = player.position();
		yaw += delta;
		float[] lag = new float[SEGMENTS];
		float before = yaw;
		for (int i = 0; i < SEGMENTS; i++) {
			chain[i] = Math.clamp(chain[i] + (before - chain[i]) * FOLLOW, before - LIMIT[i], before + LIMIT[i]);
			lag[i] = before - chain[i];
			before = chain[i];
		}
		double rad = player.yBodyRot * Mth.DEG_TO_RAD;
		float forward = (float) (-way.x * Math.sin(rad) + way.z * Math.cos(rad));
		float side = (float) (way.x * Math.cos(rad) + way.z * Math.sin(rad));
		old = now;
		now = new Sample(Mth.lerp(0.3F, old.turn, delta), lag, Mth.lerp(0.2F, old.forward, forward), Mth.lerp(0.2F, old.side, side));
	}

	public Sample at(float partial) {
		float[] lag = new float[SEGMENTS];
		for (int i = 0; i < SEGMENTS; i++) {
			lag[i] = Mth.lerp(partial, old.lag[i], now.lag[i]);
		}
		return new Sample(Mth.lerp(partial, old.turn, now.turn), lag, Mth.lerp(partial, old.forward, now.forward), Mth.lerp(partial, old.side, now.side));
	}
}
