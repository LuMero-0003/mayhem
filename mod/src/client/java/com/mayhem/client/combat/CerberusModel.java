package com.mayhem.client.combat;

import com.mayhem.Mayhem;
import com.mayhem.pet.Cerberus;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/**
 * 케르베로스(2026-12-21): 바닐라 늑대 비율의 블록 몸 + 갈기 + 머리 셋(왼쪽 불·가운데 서리·오른쪽 물기, 눈 색으로 구분).
 * 텍스처 128×64(textures/entity/cerberus.png, UV 배치 = design/models/cerberus/cerberus_uv_layout.json).
 * 머리는 따로 고개를 흔들고, 스킬을 쓰는 머리는 짧게 움직인다(서버 첨부 Cerberus.ACTION).
 */
public class CerberusModel extends EntityModel<CerberusRenderer.State> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(Mayhem.id("cerberus"), "main");
	/** 옆 머리가 바깥을 보는 각도 */
	private static final float SIDE_TURN = 0.38F;
	private final ModelPart headLeft;
	private final ModelPart headMid;
	private final ModelPart headRight;
	private final ModelPart rightHindLeg;
	private final ModelPart leftHindLeg;
	private final ModelPart rightFrontLeg;
	private final ModelPart leftFrontLeg;
	private final ModelPart tail;

	public CerberusModel(ModelPart root) {
		super(root);
		this.headLeft = root.getChild("head_left");
		this.headMid = root.getChild("head_mid");
		this.headRight = root.getChild("head_right");
		this.rightHindLeg = root.getChild("right_hind_leg");
		this.leftHindLeg = root.getChild("left_hind_leg");
		this.rightFrontLeg = root.getChild("right_front_leg");
		this.leftFrontLeg = root.getChild("left_front_leg");
		this.tail = root.getChild("tail");
	}

	public static LayerDefinition createLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-5F, -4.5F, -8F, 10F, 9F, 16F),
				PartPose.offset(0F, 12.5F, 1F));
		root.addOrReplaceChild("mane", CubeListBuilder.create().texOffs(0, 26).addBox(-7F, -5F, -4F, 14F, 10F, 8F),
				PartPose.offset(0F, 11.5F, -6F));
		head(root, "head_left", 0, 6.5F, 10F, -8F);
		head(root, "head_mid", 14, 0F, 8F, -9F);
		head(root, "head_right", 28, -6.5F, 10F, -8F);
		CubeListBuilder leg = CubeListBuilder.create().texOffs(0, 46).addBox(-1.5F, 0F, -1.5F, 3F, 10F, 3F);
		CubeListBuilder mirrored = CubeListBuilder.create().mirror().texOffs(0, 46).addBox(-1.5F, 0F, -1.5F, 3F, 10F, 3F);
		root.addOrReplaceChild("right_hind_leg", mirrored, PartPose.offset(-3F, 14F, 6F));
		root.addOrReplaceChild("left_hind_leg", leg, PartPose.offset(3F, 14F, 6F));
		root.addOrReplaceChild("right_front_leg", mirrored, PartPose.offset(-3F, 14F, -5F));
		root.addOrReplaceChild("left_front_leg", leg, PartPose.offset(3F, 14F, -5F));
		root.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(14, 46).addBox(-1.5F, 0F, -1.5F, 3F, 12F, 3F),
				PartPose.offsetAndRotation(0F, 9.5F, 8.5F, (float) Math.PI / 5F, 0F, 0F));
		return LayerDefinition.create(mesh, 128, 64);
	}

	/** 목 관절이 원점인 머리(머리 7×7×6 + 주둥이 + 귀 둘). v = 텍스처 줄(0/14/28) */
	private static void head(PartDefinition root, String name, int v, float x, float y, float z) {
		root.addOrReplaceChild(name, CubeListBuilder.create()
				.texOffs(64, v).addBox(-3.5F, -3.5F, -6F, 7F, 7F, 6F)
				.texOffs(92, v).addBox(-2F, 0.5F, -10F, 4F, 3F, 4F)
				.texOffs(110, 0).addBox(-3F, -6.5F, -3F, 2F, 3F, 1F)
				.texOffs(110, 0).addBox(1F, -6.5F, -3F, 2F, 3F, 1F), PartPose.offset(x, y, z));
	}

	@Override
	public void setupAnim(CerberusRenderer.State state) {
		super.setupAnim(state);
		float pos = state.walkAnimationPos;
		float speed = state.walkAnimationSpeed;
		float age = state.ageInTicks;
		this.rightHindLeg.xRot = Mth.cos(pos * 0.6662F) * 1.4F * speed;
		this.leftHindLeg.xRot = Mth.cos(pos * 0.6662F + (float) Math.PI) * 1.4F * speed;
		this.rightFrontLeg.xRot = Mth.cos(pos * 0.6662F + (float) Math.PI) * 1.4F * speed;
		this.leftFrontLeg.xRot = Mth.cos(pos * 0.6662F) * 1.4F * speed;
		this.tail.xRot = state.tailAngle;
		this.tail.yRot = Mth.cos(pos * 0.6662F) * 1.4F * speed + Mth.sin(age * 0.15F) * 0.15F;

		float yaw = state.yRot * Mth.DEG_TO_RAD;
		float pitch = state.xRot * Mth.DEG_TO_RAD;
		// 가운데 머리는 시선 그대로, 옆 머리는 바깥을 보며 반쯤 따라간다. 머리마다 다른 박자로 고개를 흔든다
		look(this.headMid, yaw, pitch, age, 0F);
		look(this.headLeft, -SIDE_TURN + yaw * 0.6F, pitch * 0.6F, age, 2.1F);
		look(this.headRight, SIDE_TURN + yaw * 0.6F, pitch * 0.6F, age, 4.2F);

		float t = state.actAge;
		switch (state.actHead) {
			case Cerberus.HEAD_BITE -> {
				if (t < 8F) {
					float k = Mth.sin((float) Math.PI * t / 8F);
					this.headRight.z -= 3F * k;
					this.headRight.xRot += 0.35F * k;
				}
			}
			case Cerberus.HEAD_FIRE -> {
				if (t < 10F) {
					// 고개를 들었다가 앞으로 내뱉는다
					float k = t < 3F ? -t / 3F : Math.max(0F, 1F - (t - 3F) / 7F) * 0.6F;
					this.headLeft.xRot += 0.5F * k;
					this.headLeft.z -= 1.5F * Math.max(0F, k);
				}
			}
			case Cerberus.HEAD_FROST -> {
				if (t < Cerberus.BREATH_TICKS) {
					this.headMid.xRot -= 0.12F;
					this.headMid.z -= 1F;
					this.headMid.yRot += Mth.sin(t * 1.3F) * 0.04F;
				}
			}
			default -> {
			}
		}
	}

	private static void look(ModelPart head, float yaw, float pitch, float age, float phase) {
		head.yRot = yaw + Mth.sin(age * 0.09F + phase) * 0.08F;
		head.xRot = pitch + Mth.cos(age * 0.11F + phase) * 0.06F;
	}
}