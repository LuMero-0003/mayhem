package com.mayhem.raid.boss;

import com.mayhem.raid.BossAction;
import com.mayhem.raid.BossRig;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * 엔더 드래곤의 뼈대와 자세. 네 발로 걷고 머리를 낮게 내민다. 2페이즈에는 목이 좌우로 갈라져 머리가 둘이다.
 * 공격 동작은 타격 순간이 예고가 다 차는 때({@link BossAction#ticks})와 맞는다.
 */
public final class DragonRig extends BossRig {
	/** 모델 배율 */
	public static final float SIZE = 2;
	/** 동작 이름. 브레스는 {@link EnderDragon#BREATH} */
	static final String CLAW_LEFT = "dragon_claw_left";
	static final String CLAW_RIGHT = "dragon_claw_right";
	static final String INHALE = "dragon_inhale";
	/** 종말의 비행: 지나가는 동안과 내려오는 동안. 솟구치는 것은 {@link EnderDragon#FLIGHT} */
	static final String FLY = "dragon_flight_pass";
	static final String LAND = "dragon_flight_land";
	private static final int ALWAYS = 7;
	private static final int SPLIT = 6;
	/** 왼쪽 날개와 끝마디의 접은 각도와 활짝 편 각도(도, x·y·z). 오른쪽은 y·z가 반대 */
	private static final float[] FOLD = {-69, -43, -26};
	private static final float[] TIP_FOLD = {3, -31, -22};
	private static final float[] SPREAD = {-30, 12, -8};
	private static final float[] TIP_SPREAD = {-6, 0, 12};
	/** 목을 앞으로 숙인 각도(도). 더 들면 머리가 근접 공격에 닿지 않는다 */
	private static final float NECK = 18;
	/** 2페이즈의 두 목이 벌어진 각도 */
	private static final float NECK_SPREAD = 35 * Mth.DEG_TO_RAD;
	/** 내리치는 데 걸리는 tick */
	private static final float SWING = 3;
	private static final float RECOVER = 8;

	private final Joint body = joint(null, "body", 0, -12, 0, 0, 0, 0);
	private final Joint neck = joint(body, "neck", 0, -26, -18, NECK, 0, 0);
	private final Joint head = joint(neck, "head", 0, -26, -48, -NECK, 0, 0);
	private final Joint neck2 = joint(body, "neck2", 0, -26, -18, NECK, 0, 0);
	private final Joint head2 = joint(neck2, "head2", 0, -26, -48, -NECK, 0, 0);
	private final Joint jaw = joint(head, "jaw", 0, -18, -48, 0, 0, 0);
	private final Joint jaw2 = joint(head2, "jaw2", 0, -18, -48, 0, 0, 0);
	private final Joint leftWing = joint(body, "wing_left", 11, -31, -8, FOLD[0], FOLD[1], FOLD[2]);
	private final Joint leftTip = joint(leftWing, "wing_left_tip", 57, -31, -8, TIP_FOLD[0], TIP_FOLD[1], TIP_FOLD[2]);
	private final Joint rightWing = joint(body, "wing_right", -11, -31, -8, FOLD[0], -FOLD[1], -FOLD[2]);
	private final Joint rightTip = joint(rightWing, "wing_right_tip", -57, -31, -8, TIP_FOLD[0], -TIP_FOLD[1], -TIP_FOLD[2]);
	private final Joint tail = joint(body, "tail", 0, -20, 22, -15, 0, 0);
	private final Joint tailTip = joint(tail, "tail_tip", 0, -20, 52, -3, 0, 0);
	private final Joint leftArm = joint(body, "leg_front_left", 9, -12, -12, 0, 0, 0);
	private final Joint rightArm = joint(body, "leg_front_right", -9, -12, -12, 0, 0, 0);
	private final Joint leftLeg = joint(body, "leg_back_left", 10, -12, 16, 0, 0, 0);
	private final Joint rightLeg = joint(body, "leg_back_right", -10, -12, 16, 0, 0, 0);
	private final Joint leftForearm = joint(leftArm, "shin_front_left", 15, 5, -17, 0, 0, 0);
	private final Joint rightForearm = joint(rightArm, "shin_front_right", -15, 5, -17, 0, 0, 0);
	private final Joint leftShin = joint(leftLeg, "shin_back_left", 15, 5, 14, 0, 0, 0);
	private final Joint rightShin = joint(rightLeg, "shin_back_right", -15, 5, 14, 0, 0, 0);

	public DragonRig() {
		box(Part.TORSO, body, ALWAYS, -10, -36, -22, 20, 34, 48);
		box(Part.TORSO, neck, ALWAYS, -7, -35, -48, 14, 18, 30);
		box(Part.HEAD, head, ALWAYS, -9, -32, -77, 18, 14.5, 31);
		box(Part.HEAD, jaw, ALWAYS, -6, -18.5, -77, 12, 5, 31);
		box(Part.TORSO, neck2, SPLIT, -7, -35, -48, 14, 18, 30);
		box(Part.HEAD, head2, SPLIT, -9, -32, -77, 18, 14.5, 31);
		box(Part.HEAD, jaw2, SPLIT, -6, -18.5, -77, 12, 5, 31);
		box(Part.WING, leftWing, ALWAYS, 11, -33, -12, 47, 4, 46);
		box(Part.WING, leftTip, ALWAYS, 57, -33, -11, 36, 4, 51);
		box(Part.WING, rightWing, ALWAYS, -58, -33, -12, 47, 4, 46);
		box(Part.WING, rightTip, ALWAYS, -93, -33, -11, 36, 4, 51);
		box(Part.TAIL, tail, ALWAYS, -6, -27, 23, 12, 14, 30);
		box(Part.TAIL, tailTip, ALWAYS, -8, -28, 52, 16, 16, 21);
		box(Part.LEG, leftArm, ALWAYS, 7, -18, -24, 14, 28, 20);
		box(Part.LEG, rightArm, ALWAYS, -21, -18, -24, 14, 28, 20);
		box(Part.LEG, leftForearm, ALWAYS, 9, 5, -34, 14, 19, 21);
		box(Part.LEG, rightForearm, ALWAYS, -23, 5, -34, 14, 19, 21);
		box(Part.LEG, leftLeg, ALWAYS, 7, -18, 6, 14, 28, 18);
		box(Part.LEG, rightLeg, ALWAYS, -21, -18, 6, 14, 28, 18);
		box(Part.LEG, leftShin, ALWAYS, 9, 5, 5, 14, 19, 20);
		box(Part.LEG, rightShin, ALWAYS, -23, 5, 5, 14, 19, 20);
	}

	@Override
	public float pixel() {
		return SIZE / 16;
	}

	@Override
	public boolean hasBack() {
		return false;
	}

	@Override
	public List<Vec3> mouths(int stage) {
		Vec3 lips = new Vec3(0, -18, -75);
		return stage == 0 ? List.of(posed(head, lips)) : List.of(posed(head, lips), posed(head2, lips));
	}

	@Override
	public List<Block> debris() {
		return List.of(Blocks.OBSIDIAN, Blocks.CRYING_OBSIDIAN);
	}

	@Override
	protected void animate(Pose pose) {
		float age = pose.age();
		float breath = Mth.sin(age * 0.06F);
		neck.xRot += 0.03F * breath;
		neck2.xRot += 0.03F * Mth.sin(age * 0.06F + 1.4F);
		tail.yRot += 0.12F * Mth.sin(age * 0.05F);
		tailTip.yRot += 0.18F * Mth.sin(age * 0.05F - 0.8F);
		if (pose.stage() > 0) {
			neck.yRot -= NECK_SPREAD;
			neck2.yRot += NECK_SPREAD;
		}
		if (pose.deathTime() > 0) {
			lie(smooth(pose.deathTime() / 18F));
			return;
		}
		float swing = Mth.cos(pose.walkPos() * stride()) * Math.min(1F, pose.walkSpeed());
		leftArm.xRot += 0.5F * swing;
		rightLeg.xRot += 0.5F * swing;
		rightArm.xRot -= 0.5F * swing;
		leftLeg.xRot -= 0.5F * swing;
		// 앞으로 내미는 다리의 무릎을 굽힌다
		leftForearm.xRot += 0.35F * Math.max(0, -swing);
		rightShin.xRot += 0.35F * Math.max(0, -swing);
		rightForearm.xRot += 0.35F * Math.max(0, swing);
		leftShin.xRot += 0.35F * Math.max(0, swing);
		body.zRot += 0.02F * swing;
		if (pose.action() != null) {
			act(pose.action(), pose.actionAge(), age);
		}
	}

	private void act(BossAction action, float t, float age) {
		float hit = action.ticks();
		switch (action.name()) {
			case BossAction.SEALED -> lie(1);
			case BossAction.UNSEAL -> {
				float up = smooth((t - 20) / 14);
				lie(1 - up);
				roar(smooth((t - 32) / 6) * (1 - smooth((t - hit + 12) / 10)), age);
			}
			case BossAction.DEATH -> lie(smooth(t / 40));
			case BossAction.TRIUMPH -> roar(smooth((t - 14) / 8) * (1 - smooth((t - hit + 22) / 14)), age);
			case BossAction.ROAR -> roar(smooth(t / 6) * (1 - smooth((t - hit - 14) / RECOVER)), age);
			case BossAction.SHIFT -> roar(smooth(t / 4) * (1 - smooth((t - hit + 9) / 9)), age);
			case BossAction.STUN -> lie(smooth(t / 5) * (1 - smooth((t - hit + 10) / 10)));
			case CLAW_LEFT -> claw(leftArm, 1, windup(t, hit), strike(t, hit));
			case CLAW_RIGHT -> claw(rightArm, -1, windup(t, hit), strike(t, hit));
			case EnderDragon.WINGBEAT -> {
				float open = smooth(t / 8) * (1 - smooth((t - hit - 6) / RECOVER));
				spread(open, -0.9F * windup(t, hit) + 0.5F * strike(t, hit));
				body.y -= 5 * windup(t, hit);
			}
			case EnderDragon.RUSH -> {
				float ready = smooth(t / hit);
				spread(ready, -0.15F);
				body.y += 4 * ready;
				neck.xRot -= 0.3F * ready;
				neck2.xRot -= 0.3F * ready;
			}
			case BossAction.RUSH -> glide(1, age);
			case BossAction.RUSH + BossAction.END -> glide(1 - smooth(t / RECOVER), age);
			case EnderDragon.CRYSTAL -> roar(smooth(t / 8) * (1 - smooth((t - hit) / RECOVER)), age);
			case EnderDragon.FLIGHT -> {
				glide(smooth(t / 5), age);
				body.xRot -= 0.9F * smooth(t / 5);
			}
			case FLY -> {
				glide(1, age);
				jaws(0.5F);
			}
			case LAND -> {
				float open = 1 - smooth((t - hit + 3) / 3);
				glide(open, age);
				body.xRot += 0.5F * open;
			}
			case INHALE -> {
				breath(-0.2F * smooth(t / hit), 0);
				jaws(0.25F * smooth(t / hit));
			}
			case EnderDragon.BREATH -> {
				breath(-0.2F * (1 - smooth(t / 4)) + 0.45F * smooth(t / 4), 0.05F * Mth.sin(age * 1.9F));
				jaws(0.25F + 0.3F * smooth(t / 3));
			}
			case EnderDragon.BREATH + BossAction.END -> {
				breath(0.45F * (1 - smooth(t / RECOVER)), 0);
				jaws(0.55F * (1 - smooth(t / RECOVER)));
			}
			default -> {
			}
		}
	}

	/** 앞발을 들었다가 안쪽으로 할퀸다. side = 왼발 1, 오른발 -1 */
	private void claw(Joint arm, int side, float up, float down) {
		(side > 0 ? leftForearm : rightForearm).xRot += 0.7F * up;
		arm.xRot -= 1.1F * up + 0.7F * down;
		arm.zRot += side * (-0.5F * up + 0.6F * down);
		body.yRot += side * (0.12F * up - 0.16F * down);
		neck.yRot -= side * (0.12F * up - 0.16F * down);
		neck2.yRot -= side * (0.12F * up - 0.16F * down);
	}

	/** lift = 목을 드는 각도(음수가 위), shake = 뿜는 동안의 떨림 */
	private void breath(float lift, float shake) {
		neck.xRot += lift;
		neck2.xRot += lift;
		head.xRot -= lift * 0.6F;
		head2.xRot -= lift * 0.6F;
		head.yRot += shake;
		head2.yRot -= shake;
	}

	/** 입을 벌린다 */
	private void jaws(float open) {
		jaw.xRot += open;
		jaw2.xRot += open;
	}

	/** 날개를 활짝 펴고 몸을 띄워 앞으로 미끄러진다 */
	private void glide(float k, float age) {
		spread(k, -0.1F + 0.06F * Mth.sin(age * 0.8F));
		body.y -= 6 * k;
		neck.xRot += 0.15F * k;
		neck2.xRot += 0.15F * k;
		head.xRot -= 0.15F * k;
		head2.xRot -= 0.15F * k;
		leftArm.xRot += 1.1F * k;
		rightArm.xRot += 1.1F * k;
		leftLeg.xRot += 1.2F * k;
		rightLeg.xRot += 1.2F * k;
		leftForearm.xRot += 0.5F * k;
		rightForearm.xRot += 0.5F * k;
		leftShin.xRot += 0.4F * k;
		rightShin.xRot += 0.4F * k;
	}

	/** 엎드려 머리를 바닥에 늘어뜨린다 */
	private void lie(float k) {
		body.y += 16 * k;
		body.zRot += 0.06F * k;
		neck.xRot += 0.2F * k;
		neck2.xRot += 0.2F * k;
		head.xRot -= 0.2F * k;
		head2.xRot -= 0.2F * k;
		// 몸이 내려간 만큼 다리를 접고 발은 바닥에 붙인다
		leftArm.xRot -= 1.25F * k;
		rightArm.xRot -= 1.25F * k;
		leftForearm.xRot += 1.25F * k;
		rightForearm.xRot += 1.25F * k;
		leftLeg.xRot += 1.6F * k;
		rightLeg.xRot += 1.6F * k;
		leftShin.xRot -= 1.6F * k;
		rightShin.xRot -= 1.6F * k;
	}

	/** 목을 들고 날개를 편다 */
	private void roar(float k, float age) {
		float shake = 0.04F * k * Mth.sin(age * 2.4F);
		neck.xRot -= 0.5F * k;
		neck2.xRot -= 0.5F * k;
		head.xRot += 0.15F * k;
		head2.xRot += 0.15F * k;
		jaws(0.5F * k);
		head.zRot += shake;
		head2.zRot -= shake;
		spread(k, -0.35F);
	}

	/** 날개를 편다. lift = 다 폈을 때 수평에서 올라간 각도(음수가 위) */
	private void spread(float k, float lift) {
		open(leftWing, 1, FOLD, SPREAD, k);
		open(rightWing, -1, FOLD, SPREAD, k);
		open(leftTip, 1, TIP_FOLD, TIP_SPREAD, k);
		open(rightTip, -1, TIP_FOLD, TIP_SPREAD, k);
		leftWing.zRot += lift * k;
		rightWing.zRot -= lift * k;
	}

	private static void open(Joint wing, int side, float[] folded, float[] spread, float k) {
		wing.xRot += (spread[0] - folded[0]) * Mth.DEG_TO_RAD * k;
		wing.yRot += side * (spread[1] - folded[1]) * Mth.DEG_TO_RAD * k;
		wing.zRot += side * (spread[2] - folded[2]) * Mth.DEG_TO_RAD * k;
	}

	/** 타격 직전까지 커졌다가 내리치는 동안 0으로 */
	private static float windup(float t, float hit) {
		return smooth(t / Math.max(1, hit - SWING)) * (1 - smooth((t - hit + SWING) / SWING));
	}

	/** 타격 순간 1, 잠깐 머문 뒤 되돌아온다 */
	private static float strike(float t, float hit) {
		return smooth((t - hit + SWING) / SWING) * (1 - smooth((t - hit - 2) / RECOVER));
	}

	private static float smooth(float x) {
		float k = Math.clamp(x, 0F, 1F);
		return k * k * (3 - 2 * k);
	}
}
