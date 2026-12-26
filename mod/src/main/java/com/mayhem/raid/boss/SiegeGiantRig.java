package com.mayhem.raid.boss;

import com.mayhem.raid.BossAction;
import com.mayhem.raid.BossRig;
import com.mayhem.raid.RaidCutscenes;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * 파성거인의 뼈대와 자세. 모양은 클라이언트의 생성된 SiegeGiantGeometry이고 관절의 기본 위치·각도는 {@code tools/gen_siege_giant.py}의
 * part()와 같아야 한다(클라이언트 GameTest가 비교). 공격 동작은 타격 순간이 예고가 다 차는 때({@link BossAction#ticks})와 맞는다.
 * 오른팔 = 공성추.
 */
public final class SiegeGiantRig extends BossRig {
	/** 모델 배율 */
	public static final float SIZE = 2;
	/** 도약하기 전 몸을 움츠리는 tick */
	public static final int LEAP_CROUCH = 14;
	/** 바위가 날아가는 tick */
	public static final int BOULDER_FLIGHT = 12;
	/** 내리치는 데 걸리는 tick */
	private static final float SWING = 3;
	private static final float RECOVER = 9;
	private static final int ALWAYS = 7;

	private final Joint hips = joint(null, "hips", 0, -8, 0, 0, 0, 0);
	private final Joint torso = joint(hips, "torso", 0, -13, 0, 5, 0, 0);
	private final Joint head = joint(torso, "head", 0, -43, -10, -5, 0, 0);
	private final Joint leftArm = joint(torso, "left_arm", 20, -43, 0, -9, 0, -12);
	private final Joint leftForearm = joint(leftArm, "left_forearm", 25, -24, 0, -8, 0, 2);
	private final Joint rightArm = joint(torso, "right_arm", -20, -45, 0, -22, 0, 14);
	private final Joint rightForearm = joint(rightArm, "right_forearm", -27, -22, 0, 0, 0, 0);
	private final Joint leftLeg = joint(null, "left_leg", 12, -6, 0, 0, 0, -10);
	private final Joint leftShin = joint(leftLeg, "left_shin", 12, 6, 0, 0, 0, 10);
	private final Joint rightLeg = joint(null, "right_leg", -12, -6, 0, 0, 0, 10);
	private final Joint rightShin = joint(rightLeg, "right_shin", -12, 6, 0, 0, 0, -10);

	public SiegeGiantRig() {
		box(Part.HEAD, head, ALWAYS, -6, -56, -18, 12, 15, 15);
		// 마지막 단계에 문이 뜯겨 핵이 드러난다
		box(Part.CORE, torso, 4, -9, -34, -19, 18, 18, 11);
		box(Part.TORSO, torso, ALWAYS, -16, -55, -2, 32, 32, 15);
		box(Part.TORSO, torso, ALWAYS, -14, -25, 0, 28, 14, 11);
		box(Part.TORSO, torso, ALWAYS, -12, -43, -12, 24, 33, 14);
		box(Part.TORSO, torso, ALWAYS, 5, -54, -13, 14, 22, 18);
		box(Part.TORSO, torso, ALWAYS, -19, -57, -13, 14, 22, 18);
		box(Part.TORSO, torso, 3, -13, -42, -17, 26, 32, 5);
		box(Part.TORSO, hips, ALWAYS, -11, -11, -10, 22, 9, 17);
		box(Part.ARM, leftArm, ALWAYS, 15, -48, -10, 20, 24, 20);
		box(Part.ARM, leftArm, 1, 17, -68, -8, 16, 20, 16);
		box(Part.ARM, leftArm, 6, 18, -56, -8, 15, 8, 16);
		box(Part.ARM, leftForearm, ALWAYS, 18, -27, -9, 15, 27, 18);
		box(Part.ARM, rightArm, ALWAYS, -39, -64, -12, 23, 18, 25);
		box(Part.ARM, rightArm, ALWAYS, -37, -48, -10, 20, 27, 20);
		box(Part.ARM, rightForearm, ALWAYS, -37, -22, -10, 20, 34, 20);
		box(Part.ARM, rightForearm, ALWAYS, -38, 10, -12, 22, 15, 23);
		box(Part.LEG, leftLeg, ALWAYS, 4, -9, -10, 16, 18, 20);
		box(Part.LEG, leftShin, ALWAYS, 4, 7, -12, 16, 17, 22);
		box(Part.LEG, rightLeg, ALWAYS, -20, -9, -10, 16, 18, 20);
		box(Part.LEG, rightShin, ALWAYS, -20, 7, -12, 16, 17, 22);
	}

	@Override
	public float pixel() {
		return SIZE / 16;
	}

	@Override
	public List<Block> debris() {
		return List.of(Blocks.SMOOTH_SANDSTONE, Blocks.DEEPSLATE);
	}

	@Override
	protected void animate(Pose pose) {
		float age = pose.age();
		float breath = Mth.sin(age * 0.07F);
		torso.xRot += 0.02F * breath;
		leftArm.zRot -= 0.02F * breath;
		rightArm.zRot += 0.015F * breath;
		if (pose.deathTime() > 0) {
			collapse(smooth(pose.deathTime() / 18F));
			return;
		}
		head.yRot += Math.clamp(pose.headYaw(), -35F, 35F) * Mth.DEG_TO_RAD;
		walk(pose.walkPos() * stride(), Math.min(1F, pose.walkSpeed()));
		if (pose.action() != null) {
			act(pose.action(), pose.actionAge(), age);
		}
	}

	private void walk(float pos, float speed) {
		float swing = Mth.cos(pos) * speed;
		float lift = Mth.sin(pos) * speed;
		rightLeg.xRot += 0.6F * swing;
		leftLeg.xRot -= 0.6F * swing;
		rightShin.xRot += 0.6F * Math.max(0, -lift);
		leftShin.xRot += 0.6F * Math.max(0, lift);
		// 무거운 걸음: 디딜 때마다 가라앉고 좌우로 흔들린다
		hips.y += 1.6F * Math.abs(swing);
		hips.zRot += 0.05F * lift;
		torso.xRot += 0.06F * speed;
		torso.yRot += 0.07F * swing;
		leftArm.xRot += 0.35F * swing;
		rightArm.xRot -= 0.12F * swing;
	}

	private void act(BossAction action, float t, float age) {
		float hit = action.ticks();
		switch (action.name()) {
			case BossAction.SEALED -> kneel(1, age);
			case BossAction.UNSEAL -> {
				kneel(1 - smooth((t - RaidCutscenes.CHAINS_BREAK - 2) / 14), age);
				roar(smooth((t - 32) / 6) * (1 - smooth((t - hit + 12) / 10)), age);
			}
			case BossAction.DEATH -> fall(t);
			case BossAction.TRIUMPH -> {
				float k = smooth((t - 14) / 8) * (1 - smooth((t - hit + 22) / 14));
				roar(k, age);
				rightArm.xRot -= 2.1F * k;
			}
			case BossAction.ROAR -> roar(bell(t, hit, 14), age);
			case BossAction.SHIFT -> roar(smooth(t / 4) * (1 - smooth((t - hit + 9) / 9)), age);
			case BossAction.STUN -> stunned(smooth(t / 4) * (1 - smooth((t - hit + 6) / 6)), age);
			case "giant_fist" -> {
				float back = windup(t, hit);
				float punch = strike(t, hit);
				torso.yRot += -0.35F * back + 0.5F * punch;
				torso.xRot += -0.05F * back + 0.2F * punch;
				leftArm.xRot += 0.7F * back - 1.45F * punch;
				leftArm.zRot += -0.25F * back + 0.15F * punch;
				leftForearm.xRot += -0.9F * back - 0.1F * punch;
				hips.y += 2 * punch;
			}
			case "giant_slam" -> slam(t, hit);
			case "giant_landing" -> {
				charging(1 - smooth(t / 5), false, age);
				slam(t, hit);
			}
			case "giant_leap" -> {
				// 웅크렸다가 두 팔을 치켜들고 솟구쳐, 떨어지며 내려찍는다
				float crouch = smooth(t / 7) * (1 - smooth((t - LEAP_CROUCH + 1) / 2));
				float air = smooth((t - LEAP_CROUCH + 1) / 3) * (1 - smooth((t - hit + SWING) / SWING));
				float land = strike(t, hit);
				torso.xRot += 0.5F * crouch - 0.25F * air + 0.5F * land;
				rightArm.xRot += 0.6F * crouch - 2.5F * air - 0.75F * land;
				leftArm.xRot += 0.6F * crouch - 2.4F * air - 0.8F * land;
				rightLeg.xRot -= 0.5F * air;
				rightShin.xRot += 0.9F * air;
				leftLeg.xRot += 0.2F * air;
				leftShin.xRot += 0.5F * air;
				hips.y += 7 * crouch + 5 * land;
				bend(0.9F * crouch + 0.6F * land);
			}
			case "giant_upheaval" -> {
				float back = windup(t, hit);
				// 땅이 솟는 동안 박아 둔다
				float plunge = smooth((t - hit + SWING) / SWING) * (1 - smooth((t - hit - 8) / RECOVER));
				torso.xRot += -0.25F * back + 0.55F * plunge;
				torso.yRot += 0.2F * back;
				rightArm.xRot += -2.3F * back - 0.55F * plunge;
				leftArm.xRot += 0.4F * back + 0.3F * plunge;
				hips.y += 4.5F * plunge;
				bend(0.5F * plunge);
			}
			case "giant_boulder" -> {
				// 바위는 떨어지기 BOULDER_FLIGHT tick 전에 손을 떠난다
				float release = hit - BOULDER_FLIGHT;
				float lift = smooth(t / 9) * (1 - smooth((t - release) / 3));
				float thrown = smooth((t - release) / 3) * (1 - smooth((t - release - 6) / RECOVER));
				torso.xRot += -0.22F * lift + 0.4F * thrown;
				rightArm.xRot += -2.75F * lift - 1.1F * thrown;
				leftArm.xRot += -2.75F * lift - 1.1F * thrown;
				head.xRot -= 0.25F * lift;
				hips.y += 2 * thrown;
			}
			case "giant_charge" -> {
				float ready = smooth(t / Math.max(1, hit - 4));
				charging(ready, t >= hit, age);
			}
			case "giant_charge" + BossAction.END -> charging(1 - smooth(t / 7), false, age);
			default -> {
			}
		}
	}

	private void slam(float t, float hit) {
		float back = windup(t, hit);
		float slam = strike(t, hit);
		torso.xRot += -0.3F * back + 0.5F * slam;
		rightArm.xRot += -2.5F * back - 0.75F * slam;
		leftArm.xRot += -2.4F * back - 0.8F * slam;
		hips.y += -1.5F * back + 5 * slam;
		bend(0.55F * slam);
	}

	private void charging(float k, boolean running, float age) {
		torso.xRot += 0.5F * k;
		torso.yRot -= 0.25F * k;
		head.xRot -= 0.35F * k;
		rightArm.xRot -= 1.75F * k;
		rightForearm.xRot += 0.1F * k;
		leftArm.xRot += 0.75F * k;
		hips.y += 3 * k;
		if (running) {
			float step = Mth.cos(age * 1.1F);
			rightLeg.xRot += 0.75F * step;
			leftLeg.xRot -= 0.75F * step;
			hips.y += 1.5F * Math.abs(step);
		} else {
			// 발을 구른다
			rightLeg.xRot += k * (0.35F + 0.15F * Mth.sin(age * 0.9F));
			leftLeg.xRot -= 0.35F * k;
		}
	}

	private void roar(float k, float age) {
		float shake = k * 0.03F * Mth.sin(age * 2.6F);
		torso.xRot -= 0.32F * k;
		torso.zRot += shake;
		head.xRot -= 0.35F * k;
		head.yRot += shake * 2;
		leftArm.zRot -= 0.9F * k;
		leftArm.xRot -= 0.35F * k;
		rightArm.zRot += 0.55F * k;
		rightArm.xRot -= 0.35F * k;
	}

	private void stunned(float k, float age) {
		float sway = Mth.sin(age * 0.18F);
		torso.xRot += 0.42F * k;
		torso.zRot += 0.09F * k * sway;
		head.xRot += 0.4F * k;
		head.zRot += 0.25F * k * sway;
		leftArm.xRot -= 0.35F * k;
		rightArm.xRot -= 0.35F * k;
		hips.y += 4 * k;
		bend(0.45F * k);
	}

	/** 봉인: 웅크린 폐허처럼 */
	private void kneel(float k, float age) {
		torso.xRot += 0.5F * k;
		head.xRot += 0.45F * k;
		leftArm.xRot -= 0.75F * k;
		rightArm.xRot -= 0.5F * k;
		hips.y += 7 * k;
		bend(0.65F * k);
	}

	/** 무릎을 꿇고 버티다가 한꺼번에 무너진다 */
	private void fall(float t) {
		float knees = smooth(t / RaidCutscenes.KNEEL);
		float down = smooth((t - RaidCutscenes.COLLAPSE + 9) / 9);
		kneel(knees, 0);
		torso.zRot += 0.05F * knees * (1 - down) * Mth.sin(t * 0.35F);
		torso.xRot += 0.6F * down;
		torso.zRot += 0.25F * down;
		hips.y += 9 * down;
		bend(0.5F * down);
	}

	private void collapse(float k) {
		kneel(k, 0);
		torso.xRot += 0.6F * k;
		torso.zRot += 0.25F * k;
		hips.y += 9 * k;
		bend(0.5F * k);
	}

	/** 무릎을 굽힌다: 허벅지는 앞, 정강이는 뒤로. 엉덩이가 내려간 만큼 다리도 내려 이어 붙인다 */
	private void bend(float k) {
		for (Joint leg : new Joint[] {leftLeg, rightLeg}) {
			leg.xRot -= k;
			// 허벅지·정강이 길이 약 15씩: 굽혀서 들린 만큼 내려 발을 바닥에 둔다
			leg.y += 15 * (2 - Mth.cos(k) - Mth.cos(0.5F * k));
		}
		leftShin.xRot += 1.5F * k;
		rightShin.xRot += 1.5F * k;
	}

	/** 타격 직전까지 커졌다가 내리치는 동안 0으로 */
	private static float windup(float t, float hit) {
		return smooth(t / Math.max(1, hit - SWING)) * (1 - smooth((t - hit + SWING) / SWING));
	}

	/** 타격 순간 1, 잠깐 머문 뒤 되돌아온다 */
	private static float strike(float t, float hit) {
		return smooth((t - hit + SWING) / SWING) * (1 - smooth((t - hit - 2) / RECOVER));
	}

	private static float bell(float t, float rise, float hold) {
		return smooth(t / Math.max(1, rise * 0.6F)) * (1 - smooth((t - rise - hold) / RECOVER));
	}

	private static float smooth(float x) {
		float k = Math.clamp(x, 0F, 1F);
		return k * k * (3 - 2 * k);
	}
}
