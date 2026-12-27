package com.mayhem.raid.boss;

import com.mayhem.raid.BossAction;
import com.mayhem.raid.BossRig;
import com.mayhem.raid.BossTrail;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * 엔더 드래곤의 뼈대와 자세. 1페이즈에는 네 발로 걷고 브레스를 뿜을 때만 떠오른다. 2페이즈에는 목이 좌우로 갈라져 머리가 둘이고
 * 언제나 낮게 떠서 난다. 몸이 돌면 머리가 먼저 가고 꼬리가 늦게 따라온다({@link BossTrail}).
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
	static final float NECK_SPREAD = 35 * Mth.DEG_TO_RAD;
	/** 내리치는 데 걸리는 tick */
	private static final float SWING = 3;
	private static final float RECOVER = 8;
	/** 낮게 날 때 몸이 뜬 높이와, 숨을 모으며 뛰어오르는 높이(픽셀, 8 = 1칸). 날갯짓의 빠르기(라디안/tick) */
	private static final float HOVER = 14;
	private static final float LEAP = 12;
	private static final float BEAT = 0.36F;
	/** 브레스를 뿜고 다시 내려앉는 시간 */
	private static final float LANDING = 14;
	/** 이 빠르기(칸/tick)에서 가장 많이 기운다 */
	private static final float FAST = 0.3F;
	/** 꼬리가 감겼다가 휘둘러지는 시간(타격 직전) */
	private static final float WHIP = 6;
	/** 몸을 돌린 만큼 꼬리를 되돌리는 정도(마디마다)와 그 한계(도) */
	private static final float[] CURL = {0.4F, 0.25F, 0.15F, 0.1F, 0.1F};
	private static final float CURL_MOST = 110;
	/** 두 머리가 벌어진 목을 되돌려 앞을 보는 정도 */
	private static final float LOOK_AHEAD = 0.45F;
	/** 브레스를 뿜는 동안 두 목이 벌어진 각도와, 머리가 가운데로 돌아간 각도 */
	private static final float BREATH_SPREAD = 32 * Mth.DEG_TO_RAD;
	static final float BREATH_CROSS = 14 * Mth.DEG_TO_RAD;
	/** 머리가 갈라지는 장면: 선이 그어지고, 갈라지고, 새 살이 돋고, 다 자란 때(tick) */
	static final int SEAM_AT = 11;
	public static final int SPLIT_AT = 26;
	static final int GROW_AT = 36;
	public static final int GROWN_AT = 54;
	/** 갈라져 옆으로 기운 각도 */
	private static final float TILT = 0.5F;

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
	private final Joint[] tail = new Joint[BossTrail.SEGMENTS];
	private final Joint leftArm = joint(body, "leg_front_left", 9, -12, -12, 0, 0, 0);
	private final Joint rightArm = joint(body, "leg_front_right", -9, -12, -12, 0, 0, 0);
	private final Joint leftLeg = joint(body, "leg_back_left", 10, -12, 16, 0, 0, 0);
	private final Joint rightLeg = joint(body, "leg_back_right", -10, -12, 16, 0, 0, 0);
	private final Joint leftForearm = joint(leftArm, "shin_front_left", 15, 5, -17, 0, 0, 0);
	private final Joint rightForearm = joint(rightArm, "shin_front_right", -15, 5, -17, 0, 0, 0);
	private final Joint leftShin = joint(leftLeg, "shin_back_left", 15, 5, 14, 0, 0, 0);
	private final Joint rightShin = joint(rightLeg, "shin_back_right", -15, 5, 14, 0, 0, 0);
	/** 갈라지는 장면에만 보이는 것: 빛나는 선, 목·머리·턱의 반쪽과 거기서 돋는 새 살 */
	private final Joint seamHead = joint(head, "seam_head", 0, -24, -78, 0, 0, 0);
	private final Joint seamJaw = joint(jaw, "seam_jaw", 0, -16, -77, 0, 0, 0);
	private final Joint seamNeck = joint(neck, "seam_neck", 0, -26, -49, 0, 0, 0);
	private final Joint[] halfLeft = half("l");
	private final Joint[] halfRight = half("r");
	private final Joint[] freshLeft = fresh(halfLeft, "l");
	private final Joint[] freshRight = fresh(halfRight, "r");
	private final Joint[] hidden = {seamHead, seamJaw, seamNeck, halfLeft[0], halfRight[0], freshLeft[0], freshLeft[1], freshLeft[2],
			freshRight[0], freshRight[1], freshRight[2]};

	// 자세를 계산하는 동안 모으는 값: 뜬 높이, 다리를 접은 정도, 목을 숙인 각도, 날개를 편 정도와 올린 각도, 날개 끝, 할퀴는 앞발
	private float rise;
	private float tuck;
	private float dive;
	private float open;
	private float lift;
	private float tip;
	private float freeLeft;
	private float freeRight;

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
		float[] bend = {-20, -4, 6, 9, 6};
		int[] thick = {13, 12, 11, 10, 9};
		for (int i = 0; i < tail.length; i++) {
			tail[i] = joint(i == 0 ? body : tail[i - 1], i == 0 ? "tail" : i == tail.length - 1 ? "tail_tip" : "tail" + (i + 1), 0, -20, 22 + 15 * i, bend[i], 0, 0);
			box(Part.TAIL, tail[i], ALWAYS, -thick[i] / 2.0, -20 - thick[i] / 2.0, 22 + 15 * i, thick[i], thick[i], 16);
		}
		box(Part.TAIL, tail[tail.length - 1], ALWAYS, -8, -28, 90, 16, 16, 15);
		box(Part.LEG, leftArm, ALWAYS, 7, -18, -24, 14, 28, 20);
		box(Part.LEG, rightArm, ALWAYS, -21, -18, -24, 14, 28, 20);
		box(Part.LEG, leftForearm, ALWAYS, 9, 5, -34, 14, 19, 21);
		box(Part.LEG, rightForearm, ALWAYS, -23, 5, -34, 14, 19, 21);
		box(Part.LEG, leftLeg, ALWAYS, 7, -18, 6, 14, 28, 18);
		box(Part.LEG, rightLeg, ALWAYS, -21, -18, 6, 14, 28, 18);
		box(Part.LEG, leftShin, ALWAYS, 9, 5, 5, 14, 19, 20);
		box(Part.LEG, rightShin, ALWAYS, -23, 5, 5, 14, 19, 20);
	}

	private Joint[] half(String side) {
		Joint root = joint(body, "half_" + side, 0, -26, -18, NECK, 0, 0);
		Joint top = joint(root, "half_" + side + "_head", 0, -26, -48, -NECK, 0, 0);
		return new Joint[] {root, top, joint(top, "half_" + side + "_jaw", 0, -18, -48, 0, 0, 0)};
	}

	private Joint[] fresh(Joint[] half, String side) {
		String[] names = {"", "_head", "_jaw"};
		Joint[] out = new Joint[half.length];
		for (int i = 0; i < half.length; i++) {
			Vec3 at = half[i].pivot();
			out[i] = joint(half[i], "fresh_" + side + names[i], (float) at.x, (float) at.y, (float) at.z, 0, 0, 0);
		}
		return out;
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
	public int look(int stage, BossAction action, float actionAge) {
		return stage > 0 && action != null && action.name().equals(BossAction.SHIFT) && actionAge < SPLIT_AT ? stage - 1 : stage;
	}

	@Override
	public String phaseFx() {
		return "boss_phase_void";
	}

	@Override
	public float flapTicks(int stage) {
		return stage > 0 ? Mth.TWO_PI / BEAT : 0;
	}

	@Override
	protected void animate(Pose pose) {
		float age = pose.age();
		BossAction action = pose.action();
		float t = pose.actionAge();
		rise = tuck = dive = open = lift = tip = 0;
		freeLeft = freeRight = 0;
		for (Joint joint : hidden) {
			joint.shown = false;
		}
		boolean shifting = action != null && action.name().equals(BossAction.SHIFT);
		if (pose.stage() > 0) {
			// 갈라진 직후에는 목이 하늘을 향한 채 옆으로만 벌어져 있다
			part(shifting ? smooth((t - GROWN_AT) / 10) : 1);
		}
		idle(age);
		if (pose.deathTime() > 0) {
			lie(smooth(pose.deathTime() / 18F));
			finish();
			return;
		}
		float air = airborne(pose.stage(), action, t);
		follow(pose.trail(), air);
		walk(pose.walkPos() * stride(), Math.min(1F, pose.walkSpeed()) * (1 - air));
		hover(air, age);
		if (action != null) {
			act(action, t, age, pose.stage());
		}
		if (pose.tail() != null) {
			// 다른 공격을 하는 중이면 몸과 목은 그 공격의 것이다
			whip(pose.tail(), action == null || t > action.ticks() + RECOVER);
		}
		finish();
	}

	/** 두 목이 좌우로 벌어지고 머리는 앞을 본다 */
	private void part(float k) {
		neck.yRot -= NECK_SPREAD * k;
		neck2.yRot += NECK_SPREAD * k;
		head.yRot += NECK_SPREAD * LOOK_AHEAD * k;
		head2.yRot -= NECK_SPREAD * LOOK_AHEAD * k;
	}

	/** 떠 있는 정도 0~1. 2페이즈에는 언제나 떠 있고, 1페이즈에는 브레스를 뿜는 동안만 */
	private static float airborne(int stage, BossAction action, float t) {
		float always = stage > 0 ? 1 : 0;
		if (action == null) {
			return always;
		}
		float hit = action.ticks();
		return switch (action.name()) {
			case BossAction.SEALED, BossAction.UNSEAL -> 0;
			case BossAction.DEATH -> always * (1 - smooth(t / 14));
			case BossAction.STUN -> always * (1 - smooth(t / 7) * (1 - smooth((t - hit + 10) / 10)));
			case BossAction.SHIFT -> always * smooth((t - GROWN_AT) / 14);
			case INHALE -> Math.max(always, smooth(t / (hit * 0.5F)));
			case EnderDragon.BREATH -> 1;
			case EnderDragon.BREATH + BossAction.END -> Math.max(always, 1 - smooth((t - 1) / LANDING));
			default -> always;
		};
	}

	/** 숨 쉬고 꼬리를 흔든다 */
	private void idle(float age) {
		neck.xRot += 0.04F * Mth.sin(age * 0.06F);
		neck2.xRot += 0.04F * Mth.sin(age * 0.06F + 1.4F);
		head.xRot -= 0.03F * Mth.sin(age * 0.06F - 0.7F);
		head2.xRot -= 0.03F * Mth.sin(age * 0.06F + 0.7F);
		head.yRot += 0.05F * Mth.sin(age * 0.031F);
		head2.yRot += 0.05F * Mth.sin(age * 0.027F + 2);
		jaw.xRot += 0.03F + 0.03F * Mth.sin(age * 0.06F + 0.5F);
		jaw2.xRot += 0.03F + 0.03F * Mth.sin(age * 0.06F + 1.9F);
		for (int i = 0; i < tail.length; i++) {
			tail[i].yRot += (0.05F + 0.025F * i) * Mth.sin(age * 0.055F - i * 0.75F);
			tail[i].xRot += 0.025F * Mth.sin(age * 0.041F - i * 0.6F);
		}
	}

	/** 도는 쪽으로 머리가 먼저 가고 꼬리가 늦게 따라온다. 떠 있으면 움직이는 쪽으로 기운다 */
	private void follow(BossTrail.Sample trail, float air) {
		float lead = Math.clamp(trail.turn() * 1.7F, -24F, 24F) * Mth.DEG_TO_RAD;
		neck.yRot += lead * 0.55F;
		neck2.yRot += lead * 0.55F;
		head.yRot += lead * 0.5F;
		head2.yRot += lead * 0.5F;
		body.zRot -= lead * (0.12F + 0.4F * air);
		for (int i = 0; i < tail.length; i++) {
			tail[i].yRot -= trail.lag()[i] * Mth.DEG_TO_RAD;
		}
		float ahead = Math.clamp(trail.forward() / FAST, -1F, 1F);
		float side = Math.clamp(trail.side() / FAST, -1F, 1F);
		float pitch = 0.17F * air * ahead;
		body.xRot += pitch;
		neck.xRot -= pitch * 0.8F;
		neck2.xRot -= pitch * 0.8F;
		body.zRot += 0.17F * air * side;
		for (Joint joint : tail) {
			// 꼬리는 가던 쪽의 반대로 흘러간다
			joint.yRot -= (0.03F + 0.05F * air) * side;
			joint.xRot += 0.03F * air * ahead;
		}
	}

	/** 네 발로 걷는다. 몸은 디딜 때마다 내려앉고 목과 꼬리가 박자를 받는다 */
	private void walk(float phase, float speed) {
		float swing = Mth.cos(phase) * speed;
		leftArm.xRot += 0.5F * swing;
		rightLeg.xRot += 0.5F * swing;
		rightArm.xRot -= 0.5F * swing;
		leftLeg.xRot -= 0.5F * swing;
		// 앞으로 내미는 다리의 무릎을 굽힌다
		leftForearm.xRot += 0.35F * Math.max(0, -swing);
		rightShin.xRot += 0.35F * Math.max(0, -swing);
		rightForearm.xRot += 0.35F * Math.max(0, swing);
		leftShin.xRot += 0.35F * Math.max(0, swing);
		float sway = Mth.sin(phase) * speed;
		float bob = Mth.cos(phase * 2) * speed;
		body.y += 0.9F * bob;
		body.yRot += 0.05F * sway;
		body.zRot += 0.035F * swing;
		neck.yRot -= 0.1F * sway;
		neck2.yRot -= 0.1F * sway;
		head.yRot += 0.06F * sway;
		head2.yRot += 0.06F * sway;
		float nod = Mth.cos(phase * 2 - 0.9F) * speed;
		neck.xRot += 0.06F * nod;
		neck2.xRot += 0.06F * nod;
		head.xRot -= 0.05F * nod;
		head2.xRot -= 0.05F * nod;
		for (int i = 0; i < tail.length; i++) {
			tail[i].yRot += 0.11F * speed * Mth.sin(phase - 0.6F - i * 0.7F);
			tail[i].xRot += 0.035F * speed * Mth.cos(phase * 2 - 0.8F - i * 0.7F);
		}
		leftWing.zRot += 0.03F * bob;
		rightWing.zRot -= 0.03F * bob;
	}

	/** 낮게 떠서 날개를 친다. 날개 끝과 꼬리는 늦게 따라온다 */
	private void hover(float k, float age) {
		if (k <= 0) {
			return;
		}
		float beat = age * BEAT;
		rise = HOVER * k;
		tuck = 0.75F * k;
		dive = 0.5F * k;
		open = 0.85F * k;
		lift = k * (0.34F * Mth.sin(beat) - 0.14F);
		tip = k * 0.38F * Mth.sin(beat - 1.1F);
		// 내려치는 동안 몸이 떠오른다
		body.y += 1.6F * k * Mth.cos(beat);
		body.xRot += 0.025F * k * Mth.sin(beat);
		float sway = Mth.cos(beat - 0.6F);
		neck.xRot += 0.05F * k * sway;
		neck2.xRot += 0.05F * k * Mth.cos(beat - 0.9F);
		head.xRot -= 0.05F * k * sway;
		head2.xRot -= 0.05F * k * Mth.cos(beat - 0.9F);
		for (int i = 0; i < tail.length; i++) {
			tail[i].xRot += k * ((i == 0 ? 0.1F : 0) + 0.055F * Mth.cos(beat - 0.8F - i * 0.65F));
		}
		leftShin.xRot += 0.08F * k * Mth.cos(beat - 1.2F);
		rightShin.xRot += 0.08F * k * Mth.cos(beat - 1.6F);
		leftForearm.xRot += 0.08F * k * Mth.cos(beat - 1);
		rightForearm.xRot += 0.08F * k * Mth.cos(beat - 1.4F);
	}

	/** 모아 둔 값으로 높이·다리·목·날개를 놓는다 */
	private void finish() {
		body.y -= rise;
		leftArm.xRot += 1.1F * tuck * (1 - freeLeft);
		rightArm.xRot += 1.1F * tuck * (1 - freeRight);
		leftForearm.xRot += 0.5F * tuck * (1 - freeLeft);
		rightForearm.xRot += 0.5F * tuck * (1 - freeRight);
		leftLeg.xRot += 1.2F * tuck;
		rightLeg.xRot += 1.2F * tuck;
		leftShin.xRot += 0.4F * tuck;
		rightShin.xRot += 0.4F * tuck;
		neck.xRot += dive;
		neck2.xRot += dive;
		head.xRot -= dive;
		head2.xRot -= dive;
		open(leftWing, 1, FOLD, SPREAD, open);
		open(rightWing, -1, FOLD, SPREAD, open);
		open(leftTip, 1, TIP_FOLD, TIP_SPREAD, open);
		open(rightTip, -1, TIP_FOLD, TIP_SPREAD, open);
		leftWing.zRot += lift;
		rightWing.zRot -= lift;
		leftTip.zRot += tip;
		rightTip.zRot -= tip;
	}

	private void act(BossAction action, float t, float age, int stage) {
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
			case BossAction.SHIFT -> split(t, hit, age, stage);
			case BossAction.STUN -> lie(smooth(t / 5) * (1 - smooth((t - hit + 10) / 10)));
			case CLAW_LEFT -> claw(leftArm, 1, windup(t, hit), strike(t, hit));
			case CLAW_RIGHT -> claw(rightArm, -1, windup(t, hit), strike(t, hit));
			case EnderDragon.WINGBEAT -> {
				float up = windup(t, hit);
				float down = strike(t, hit);
				spread(smooth(t / 8) * (1 - smooth((t - hit - 6) / RECOVER)), -0.9F * up + 0.5F * down);
				body.y -= 5 * up;
				body.xRot += -0.12F * up + 0.1F * down;
				neck.xRot += -0.2F * up + 0.25F * down;
				neck2.xRot += -0.2F * up + 0.25F * down;
				for (int i = 0; i < tail.length; i++) {
					tail[i].xRot += -0.08F * windup(t - i, hit) + 0.12F * strike(t - i, hit);
				}
			}
			case EnderDragon.RUSH -> {
				float ready = smooth(t / hit);
				spread(ready, -0.15F);
				// 몸을 웅크려 뒤로 당긴다
				body.y += 4 * ready;
				body.z += 5 * ready;
				neck.xRot -= 0.3F * ready;
				neck2.xRot -= 0.3F * ready;
				for (Joint joint : tail) {
					joint.xRot += 0.08F * ready;
				}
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
				float down = 1 - smooth((t - hit + 3) / 3);
				glide(down, age);
				body.xRot += 0.5F * down;
			}
			case INHALE -> {
				float in = smooth(t / hit);
				// 크게 한 번 떠올랐다가 낮게 내려온다
				rise += LEAP * Mth.sin(Mth.PI * Math.clamp(t / hit, 0F, 1F));
				body.xRot -= 0.2F * Mth.sin(Mth.PI * Math.clamp(t / hit, 0F, 1F));
				aim(-0.4F * in, 0.3F * in, in);
				jaws(0.25F * in);
			}
			case EnderDragon.BREATH -> {
				float out = smooth(t / 4);
				float shake = 0.05F * Mth.sin(age * 1.9F);
				body.xRot -= 0.05F * out + 0.015F * Mth.sin(age * 1.3F);
				aim(Mth.lerp(out, -0.4F, 0.08F), Mth.lerp(out, 0.3F, 0.12F) + 0.03F * Mth.sin(age * 1.5F), 1);
				head.yRot += shake;
				head2.yRot -= shake;
				jaws(0.25F + 0.3F * smooth(t / 3));
			}
			case EnderDragon.BREATH + BossAction.END -> {
				float left = 1 - smooth(t / LANDING);
				aim(0.08F * left, 0.12F * left, left);
				jaws(0.55F * (1 - smooth(t / RECOVER)));
			}
			default -> {
			}
		}
	}

	/** 앞발을 들었다가 안쪽으로 할퀸다. side = 왼발 1, 오른발 -1 */
	private void claw(Joint arm, int side, float up, float down) {
		if (side > 0) {
			freeLeft = Math.max(up, down);
		} else {
			freeRight = Math.max(up, down);
		}
		(side > 0 ? leftForearm : rightForearm).xRot += 0.7F * up;
		arm.xRot -= 1.1F * up + 0.7F * down;
		arm.zRot += side * (-0.5F * up + 0.6F * down);
		float twist = side * (0.16F * up - 0.22F * down);
		body.yRot += twist;
		body.zRot += side * (-0.06F * up + 0.08F * down);
		neck.yRot -= twist;
		neck2.yRot -= twist;
		neck.xRot += -0.1F * up + 0.14F * down;
		neck2.xRot += -0.1F * up + 0.14F * down;
		for (Joint joint : tail) {
			joint.yRot += twist * 0.45F;
		}
	}

	/** 꼬리를 한쪽으로 감았다가 예고한 쪽을 휩쓴다. 끝마디일수록 늦게 따라온다. whole = 몸과 목도 함께 비튼다 */
	private void whip(Tail swipe, boolean whole) {
		float t = swipe.age();
		float hit = swipe.ticks();
		int side = swipe.side();
		float curl = Math.clamp(swipe.yaw(), -CURL_MOST, CURL_MOST) * Mth.DEG_TO_RAD * smooth(t / 4) * (1 - smooth((t - hit - 3) / 8));
		for (int i = 0; i < tail.length; i++) {
			float late = t - i * 0.7F;
			float coil = smooth(late / (hit - WHIP)) * (1 - 2 * smooth((late - hit + WHIP) / (WHIP + 2))) * (1 - smooth((late - hit - 3) / 8));
			tail[i].yRot += side * (0.3F + 0.03F * i) * coil + CURL[i] * curl;
			// 바닥을 쓸 만큼 낮춘다
			tail[i].xRot -= (i < 2 ? 0.1F : -0.05F) * smooth(t / hit) * (1 - smooth((t - hit - 3) / 8));
		}
		if (!whole) {
			return;
		}
		float turn = smooth(t / (hit - WHIP)) * (1 - 2 * smooth((t - hit + WHIP) / WHIP)) * (1 - smooth((t - hit - 3) / 8));
		body.yRot += side * 0.13F * turn;
		body.zRot += side * 0.05F * turn;
		neck.yRot -= side * 0.2F * turn;
		neck2.yRot -= side * 0.2F * turn;
	}

	/** 브레스를 겨눈다. 목이 둘이면 가운데로 모아 앞쪽 가운데를 비스듬히 본다 */
	private void aim(float bend, float look, float k) {
		neck.xRot += bend;
		neck2.xRot += bend;
		head.xRot += look;
		head2.xRot += look;
		if (neck.yRot < neck2.yRot - 0.5F) {
			float in = (NECK_SPREAD - BREATH_SPREAD) * k;
			neck.yRot += in;
			neck2.yRot -= in;
			float cross = (BREATH_SPREAD + BREATH_CROSS - NECK_SPREAD * LOOK_AHEAD) * k;
			head.yRot += cross;
			head2.yRot -= cross;
		}
	}

	/** 머리를 하늘로 쳐들면 빛나는 선이 그어지고, 그대로 양옆으로 갈라져 반쪽마다 새 살이 돋는다 */
	private void split(float t, float hit, float age, int stage) {
		float up = smooth(t / 14) * (1 - smooth((t - GROWN_AT) / 12));
		float crouch = Mth.sin(Mth.PI * Math.clamp(t / 7, 0F, 1F));
		float shake = 0.03F * smooth((t - SEAM_AT) / 6) * (1 - smooth((t - GROWN_AT) / 4));
		float bend = -1.3F * up + 0.15F * crouch;
		for (Joint each : new Joint[] {neck, neck2, halfLeft[0], halfRight[0]}) {
			each.xRot += bend;
			each.zRot += shake * Mth.sin(age * 2.3F);
		}
		body.y += 2.5F * crouch;
		body.xRot -= 0.1F * up;
		if (t < SPLIT_AT) {
			// 선은 코끝에서 목 뿌리로 내려간다
			float glow = 1 + 0.25F * Mth.sin(age * 1.4F) + 1.5F * smooth((t - SPLIT_AT + 5) / 5);
			line(seamHead, (t - SEAM_AT) / 6, glow);
			line(seamJaw, (t - SEAM_AT) / 6, glow);
			line(seamNeck, (t - SEAM_AT - 5) / 6, glow);
			jaws(0.3F * smooth((t - SEAM_AT) / 8));
			return;
		}
		boolean grown = t >= GROWN_AT;
		neck.shown = neck2.shown = grown;
		if (!grown) {
			float peel = smooth((t - SPLIT_AT) / 7) * (1 - smooth((t - GROWN_AT + 12) / 11));
			tear(halfLeft, freshLeft, 1, t, peel, age);
			tear(halfRight, freshRight, -1, t, peel, age);
		} else {
			float left = 1 - smooth((t - GROWN_AT) / 10);
			neck.zRot += TILT * left;
			neck2.zRot -= TILT * left;
			roar(smooth((t - GROWN_AT - 3) / 5) * (1 - smooth((t - hit + 5) / 5)), age);
		}
	}

	private static void line(Joint seam, float k, float glow) {
		seam.shown = k > 0;
		seam.zScale = Math.max(0.01F, smooth(k));
		seam.xScale = glow;
	}

	/** 반쪽 하나: 끝에서부터 벌어지고, 잘린 면에서 목 → 머리 → 턱 순으로 자란다 */
	private void tear(Joint[] half, Joint[] fresh, int side, float t, float peel, float age) {
		half[0].zRot += side * TILT * smooth((t - SPLIT_AT - 2) / 12);
		half[1].zRot += side * 0.4F * peel;
		half[2].xRot += 0.35F * peel;
		for (int i = 0; i < half.length; i++) {
			float grow = smooth((t - GROW_AT - i * 3) / 11);
			half[i].shown = true;
			fresh[i].shown = grow > 0;
			// 부풀었다 가라앉으며 자란다
			fresh[i].xScale = Math.max(0.01F, grow * (1 + 0.12F * Mth.sin(age * 1.3F + i) * (1 - grow) + 0.1F * Mth.sin(Mth.PI * grow)));
		}
	}

	/** 입을 벌린다 */
	private void jaws(float open) {
		jaw.xRot += open;
		jaw2.xRot += open;
	}

	/** 날개를 활짝 펴고 몸을 띄워 앞으로 미끄러진다 */
	private void glide(float k, float age) {
		spread(k, -0.1F + 0.12F * Mth.sin(age * 0.6F));
		tip += 0.14F * k * Mth.sin(age * 0.6F - 1);
		rise = Math.max(rise, 6 * k);
		tuck = Math.max(tuck, k);
		dive = Mth.lerp(k, dive, 0.15F);
		for (int i = 0; i < tail.length; i++) {
			// 꼬리는 뒤로 곧게 흐르며 물결친다
			tail[i].xRot += k * ((i == 0 ? 0.2F : -0.02F) + 0.05F * Mth.sin(age * 0.6F - i * 0.8F));
		}
	}

	/** 엎드려 머리를 바닥에 늘어뜨린다 */
	private void lie(float k) {
		body.y += 16 * k;
		body.zRot += 0.06F * k;
		neck.xRot += 0.2F * k;
		neck2.xRot += 0.2F * k;
		head.xRot -= 0.2F * k;
		head2.xRot -= 0.2F * k;
		// 꼬리도 바닥을 뚫지 않게 편다
		tail[0].xRot += 0.2F * k;
		tail[1].xRot += 0.1F * k;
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
		for (int i = 0; i < tail.length; i++) {
			tail[i].xRot += 0.05F * k;
			tail[i].yRot += 0.06F * k * Mth.sin(age * 0.5F - i * 0.7F);
		}
		spread(k, -0.35F + 0.05F * Mth.sin(age * 0.9F));
	}

	/** 날개를 편다. to = 다 폈을 때 수평에서 올라간 각도(음수가 위) */
	private void spread(float k, float to) {
		open = Math.max(open, k);
		lift = Mth.lerp(k, lift, to);
		tip *= 1 - k;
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

	static float smooth(float x) {
		float k = Math.clamp(x, 0F, 1F);
		return k * k * (3 - 2 * k);
	}
}
