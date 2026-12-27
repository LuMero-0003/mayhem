package com.mayhem.client.raid;

import com.mayhem.raid.BossRig;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;

/** 보스 모델. 모양은 생성된 Geometry, 자세는 부위 판정과 같이 쓰는 {@link BossRig}. 단계에 따라 보이는 부위를 바꾼다. */
public class RigModel extends EntityModel<BossRenderState> {
	private record StagePart(ModelPart part, int mask) {
	}

	private final List<StagePart> stageParts = new ArrayList<>();
	private final ModelPart root;
	private final BossRig rig;
	/** 보이는지가 단계에 달린 부위 */
	private final java.util.Set<ModelPart> staged = new java.util.HashSet<>();

	/** stages = 단계에 따라 보이는 부위의 경로 → 단계 비트 */
	public RigModel(ModelPart root, BossRig rig, Map<String, Integer> stages) {
		super(root);
		this.root = root;
		this.rig = rig;
		stages.forEach((path, mask) -> stageParts.add(new StagePart(find(path), mask)));
		stageParts.forEach(part -> staged.add(part.part()));
	}

	protected final ModelPart find(String path) {
		ModelPart part = root;
		for (String name : path.split("/")) {
			part = part.getChild(name);
		}
		return part;
	}

	int look(BossRenderState state) {
		return rig.look(state.stage, state.action, state.actionAge);
	}

	@Override
	public void setupAnim(BossRenderState state) {
		super.setupAnim(state);
		for (StagePart part : stageParts) {
			part.part().visible = (part.mask() >> state.stage & 1) != 0;
		}
		for (BossRig.Joint joint : rig.pose(new BossRig.Pose(state.ageInTicks, state.stage, state.yRot, state.walkAnimationPos,
				state.walkAnimationSpeed, state.deathTime, state.action, state.actionAge, state.trail, state.tail))) {
			ModelPart part = find(joint.path);
			var at = joint.offset();
			part.setPos((float) at.x, (float) at.y, (float) at.z);
			part.setRotation(joint.xRot, joint.yRot, joint.zRot);
			part.xScale = joint.xScale;
			part.zScale = joint.zScale;
			if (!joint.shown) {
				part.visible = false;
			} else if (!staged.contains(part)) {
				part.visible = true;
			}
		}
	}

	/** 뼈대의 기본 자세가 생성된 모양과 어긋난 관절(테스트용). 없으면 빈 목록 */
	public List<String> mismatched() {
		super.resetPose();
		List<String> out = new ArrayList<>();
		for (BossRig.Joint joint : rig.rest()) {
			ModelPart part = find(joint.path);
			var at = joint.offset();
			if (Math.abs(at.x - part.x) + Math.abs(at.y - part.y) + Math.abs(at.z - part.z) + Math.abs(joint.xRot - part.xRot)
					+ Math.abs(joint.yRot - part.yRot) + Math.abs(joint.zRot - part.zRot) > 0.001) {
				out.add(joint.path);
			}
		}
		return out;
	}
}
