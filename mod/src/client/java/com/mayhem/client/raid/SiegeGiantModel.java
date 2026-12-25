package com.mayhem.client.raid;

import com.mayhem.Mayhem;
import com.mayhem.raid.BossAction;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * 파성거인(시안 B)의 자세. 모양은 생성된 {@link SiegeGiantGeometry}, 여기서는 단계별 부위와 애니메이션만.
 * 공격 동작은 타격 순간이 예고가 다 차는 때({@link BossAction#ticks})와 맞는다. 오른팔 = 공성추.
 */
public class SiegeGiantModel extends EntityModel<BossRenderState> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(Mayhem.id("siege_giant"), "main");
	/** 내리치는 데 걸리는 tick */
	private static final float SWING = 3;
	private static final float RECOVER = 9;

	private record StagePart(ModelPart part, int mask) {
	}

	private final List<StagePart> stageParts = new ArrayList<>();
	private final ModelPart[] debris = new ModelPart[4];
	private final ModelPart hips;
	private final ModelPart torso;
	private final ModelPart head;
	private final ModelPart gate;
	private final ModelPart core;
	private final ModelPart leftArm;
	private final ModelPart leftForearm;
	private final ModelPart rightArm;
	private final ModelPart rightForearm;
	private final ModelPart leftLeg;
	private final ModelPart leftShin;
	private final ModelPart rightLeg;
	private final ModelPart rightShin;

	public SiegeGiantModel(ModelPart root) {
		super(root);
		SiegeGiantGeometry.STAGES.forEach((path, mask) -> stageParts.add(new StagePart(find(root, path), mask)));
		for (int i = 0; i < debris.length; i++) {
			debris[i] = root.getChild("debris_" + (i + 1));
		}
		hips = root.getChild("hips");
		torso = hips.getChild("torso");
		head = torso.getChild("head");
		gate = torso.getChild("gate");
		core = torso.getChild("core");
		leftArm = torso.getChild("left_arm");
		leftForearm = leftArm.getChild("left_forearm");
		rightArm = torso.getChild("right_arm");
		rightForearm = rightArm.getChild("right_forearm");
		leftLeg = root.getChild("left_leg");
		leftShin = leftLeg.getChild("left_shin");
		rightLeg = root.getChild("right_leg");
		rightShin = rightLeg.getChild("right_shin");
	}

	private static ModelPart find(ModelPart root, String path) {
		ModelPart part = root;
		for (String name : path.split("/")) {
			part = part.getChild(name);
		}
		return part;
	}

	@Override
	public void setupAnim(BossRenderState state) {
		super.setupAnim(state);
		for (StagePart part : stageParts) {
			part.part().visible = (part.mask() >> state.stage & 1) != 0;
		}
		float age = state.ageInTicks;
		breathe(age, state.stage);
		if (state.deathTime > 0) {
			collapse(smooth(state.deathTime / 18F));
			return;
		}
		head.yRot += Math.clamp(state.yRot, -35F, 35F) * Mth.DEG_TO_RAD;
		walk(state.walkAnimationPos * 0.3F, Math.min(1F, state.walkAnimationSpeed));
		if (state.action != null) {
			act(state.action, state.actionAge, age);
		}
	}

	private void breathe(float age, int stage) {
		float breath = Mth.sin(age * 0.07F);
		torso.xRot += 0.02F * breath;
		leftArm.zRot -= 0.02F * breath;
		rightArm.zRot += 0.015F * breath;
		float pulse = 1 + 0.05F * Mth.sin(age * 0.24F);
		core.xScale = pulse;
		core.yScale = pulse;
		core.zScale = pulse;
		if (stage == 2) {
			gate.zRot += 0.03F * Mth.sin(age * 0.13F);
			for (int i = 0; i < debris.length; i++) {
				debris[i].y += 2.2F * Mth.sin(age * 0.06F + i * 1.7F);
				debris[i].yRot += age * (i % 2 == 0 ? 0.02F : -0.027F);
				debris[i].xRot += 0.2F * Mth.sin(age * 0.05F + i);
			}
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
			case BossAction.ROAR -> roar(bell(t, hit, 14), age);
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
			case "giant_slam" -> {
				float back = windup(t, hit);
				float slam = strike(t, hit);
				torso.xRot += -0.3F * back + 0.5F * slam;
				rightArm.xRot += -2.5F * back - 0.75F * slam;
				leftArm.xRot += -2.4F * back - 0.8F * slam;
				hips.y += -1.5F * back + 5 * slam;
				bend(0.55F * slam);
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
				// 바위는 떨어지기 GiantBoulder.FLIGHT tick 전에 손을 떠난다
				float release = hit - GiantBoulder.FLIGHT;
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

	private void collapse(float k) {
		kneel(k, 0);
		torso.xRot += 0.6F * k;
		torso.zRot += 0.25F * k;
		hips.y += 9 * k;
		bend(0.5F * k);
	}

	/** 무릎을 굽힌다: 허벅지는 앞, 정강이는 뒤로. 엉덩이가 내려간 만큼 다리도 내려 이어 붙인다 */
	private void bend(float k) {
		for (ModelPart leg : new ModelPart[] {leftLeg, rightLeg}) {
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
