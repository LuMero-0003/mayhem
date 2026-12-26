package com.mayhem.client.raid;

import com.mayhem.raid.BossRig;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * 모델이 아직 없는 보스의 임시 모습: 부위 판정 상자를 그대로 그린다. 텍스처는 부위({@link BossRig.Part} 순서)마다 {@link #ROW}줄의 한 가지 색.
 */
public class RigBoxModel extends EntityModel<BossRenderState> {
	private static final int WIDTH = 256;
	private static final int HEIGHT = 1024;
	private static final int ROW = 100;

	private final BossRig rig;
	private final Map<String, ModelPart> joints = new HashMap<>();
	private final Map<BossRig.Box, ModelPart> boxes = new HashMap<>();

	public RigBoxModel(ModelPart root, BossRig rig) {
		super(root);
		this.rig = rig;
		for (BossRig.Joint joint : rig.rest()) {
			ModelPart part = root;
			for (String name : joint.path.split("/")) {
				part = part.getChild(name);
			}
			joints.put(joint.path, part);
		}
		List<BossRig.Box> all = rig.boxes();
		for (int i = 0; i < all.size(); i++) {
			boxes.put(all.get(i), joints.get(all.get(i).joint().path).getChild("box_" + i));
		}
	}

	public static LayerDefinition create(BossRig rig) {
		MeshDefinition mesh = new MeshDefinition();
		Map<String, PartDefinition> parts = new HashMap<>();
		for (BossRig.Joint joint : rig.rest()) {
			int cut = joint.path.lastIndexOf('/');
			PartDefinition parent = cut < 0 ? mesh.getRoot() : parts.get(joint.path.substring(0, cut));
			var at = joint.offset();
			parts.put(joint.path, parent.addOrReplaceChild(joint.path.substring(cut + 1), CubeListBuilder.create(),
					PartPose.offsetAndRotation((float) at.x, (float) at.y, (float) at.z, joint.xRot, joint.yRot, joint.zRot)));
		}
		List<BossRig.Box> all = rig.boxes();
		for (int i = 0; i < all.size(); i++) {
			BossRig.Box box = all.get(i);
			var pivot = box.joint().pivot();
			var size = box.box();
			parts.get(box.joint().path).addOrReplaceChild("box_" + i, CubeListBuilder.create().texOffs(0, box.part().ordinal() * ROW)
					.addBox((float) (size.minX - pivot.x), (float) (size.minY - pivot.y), (float) (size.minZ - pivot.z),
							(float) size.getXsize(), (float) size.getYsize(), (float) size.getZsize()), PartPose.ZERO);
		}
		return LayerDefinition.create(mesh, WIDTH, HEIGHT);
	}

	@Override
	public void setupAnim(BossRenderState state) {
		super.setupAnim(state);
		boxes.forEach((box, part) -> part.visible = (box.stages() >> state.stage & 1) != 0);
		for (BossRig.Joint joint : rig.pose(new BossRig.Pose(state.ageInTicks, state.stage, state.yRot, state.walkAnimationPos,
				state.walkAnimationSpeed, state.deathTime, state.action, state.actionAge))) {
			ModelPart part = joints.get(joint.path);
			var at = joint.offset();
			part.setPos((float) at.x, (float) at.y, (float) at.z);
			part.setRotation(joint.xRot, joint.yRot, joint.zRot);
		}
	}
}
