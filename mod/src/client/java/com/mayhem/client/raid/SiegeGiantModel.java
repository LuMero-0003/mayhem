package com.mayhem.client.raid;

import com.mayhem.Mayhem;
import com.mayhem.raid.BossAction;
import com.mayhem.raid.BossRig;
import com.mayhem.raid.RaidCutscenes;
import com.mayhem.raid.boss.SiegeGiantRig;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * 파성거인(시안 B)의 모델. 모양은 생성된 {@link SiegeGiantGeometry}, 자세는 부위 판정과 같이 쓰는 {@link SiegeGiantRig}.
 * 여기서는 단계별 부위와 판정에 없는 작은 움직임(문짝·잔해)만.
 */
public class SiegeGiantModel extends EntityModel<BossRenderState> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(Mayhem.id("siege_giant"), "main");

	private record StagePart(ModelPart part, int mask) {
	}

	private final List<StagePart> stageParts = new ArrayList<>();
	private final ModelPart[] debris = new ModelPart[4];
	private final ModelPart root;
	private final ModelPart gate;
	private final SiegeGiantRig rig = new SiegeGiantRig();

	public SiegeGiantModel(ModelPart root) {
		super(root);
		this.root = root;
		SiegeGiantGeometry.STAGES.forEach((path, mask) -> stageParts.add(new StagePart(find(root, path), mask)));
		for (int i = 0; i < debris.length; i++) {
			debris[i] = root.getChild("debris_" + (i + 1));
		}
		gate = find(root, "hips/torso/gate");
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
		for (BossRig.Joint joint : rig.pose(new BossRig.Pose(state.ageInTicks, state.stage, state.yRot, state.walkAnimationPos,
				state.walkAnimationSpeed, state.deathTime, state.action, state.actionAge))) {
			ModelPart part = find(root, joint.path);
			var at = joint.offset();
			part.setPos((float) at.x, (float) at.y, (float) at.z);
			part.setRotation(joint.xRot, joint.yRot, joint.zRot);
		}
		decorate(state.ageInTicks, state.stage, state.acting(BossAction.DEATH) ? state.actionAge - RaidCutscenes.COLLAPSE : 0);
	}

	/** fallen = 무너진 뒤 지난 tick: 떠 있던 잔해도 바닥(y 24)으로 떨어진다 */
	private void decorate(float age, int stage, float fallen) {
		if (stage == 2) {
			gate.zRot += 0.03F * Mth.sin(age * 0.13F);
			for (int i = 0; i < debris.length; i++) {
				debris[i].y += 2.2F * Mth.sin(age * 0.06F + i * 1.7F);
				debris[i].yRot += age * (i % 2 == 0 ? 0.02F : -0.027F);
				debris[i].xRot += 0.2F * Mth.sin(age * 0.05F + i);
				if (fallen > 0) {
					debris[i].y = Math.min(22, debris[i].y + 0.5F * fallen * fallen);
				}
			}
		}
	}

	/** 뼈대의 기본 자세가 생성된 모양과 어긋난 관절(테스트용). 없으면 빈 목록 */
	public List<String> mismatched() {
		super.resetPose();
		List<String> out = new ArrayList<>();
		for (BossRig.Joint joint : new SiegeGiantRig().rest()) {
			ModelPart part = find(root, joint.path);
			var at = joint.offset();
			if (Math.abs(at.x - part.x) + Math.abs(at.y - part.y) + Math.abs(at.z - part.z) + Math.abs(joint.xRot - part.xRot)
					+ Math.abs(joint.yRot - part.yRot) + Math.abs(joint.zRot - part.zRot) > 0.001) {
				out.add(joint.path);
			}
		}
		return out;
	}
}
