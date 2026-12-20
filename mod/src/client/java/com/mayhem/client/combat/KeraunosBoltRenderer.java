package com.mayhem.client.combat;

import com.mayhem.Mayhem;
import com.mayhem.combat.KeraunosBolt;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 케라우노스로 던진 번개(2026-12-21): 진행 방향 뒤로 늘어진 지그재그 번개 띠(카메라를 향함, 텍스처 3장을 2 tick마다 바꿔 깜빡임)
 * + 머리의 둥근 빛. 가산 혼합.
 */
public class KeraunosBoltRenderer extends EntityRenderer<KeraunosBolt, KeraunosBoltRenderer.State> {
	private static final Identifier[] BOLTS = { Mayhem.id("textures/fx/keraunos_bolt_0.png"),
			Mayhem.id("textures/fx/keraunos_bolt_1.png"), Mayhem.id("textures/fx/keraunos_bolt_2.png") };
	private static final Identifier GLOW = Mayhem.id("textures/fx/fx_glow.png");
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final float LENGTH = 2.6F;
	private static final float WIDTH = 0.7F;

	public static class State extends EntityRenderState {
		Vec3 dir = new Vec3(0, 0, 1);
		float time;
		int seed;
	}

	public KeraunosBoltRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(KeraunosBolt entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		Vec3 motion = entity.getDeltaMovement();
		if (motion.lengthSqr() > 1.0E-4) {
			state.dir = motion.normalize();
		} else {
			float yaw = (float) Math.toRadians(entity.getYRot(partialTick));
			float pitch = (float) Math.toRadians(entity.getXRot(partialTick));
			state.dir = new Vec3(Math.sin(yaw) * Math.cos(pitch), Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
		}
		state.time = entity.tickCount + partialTick;
		state.seed = entity.getId();
	}

	@Override
	protected AABB getBoundingBoxForCulling(KeraunosBolt entity, float partialTick) {
		return super.getBoundingBoxForCulling(entity, partialTick).inflate(LENGTH);
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		Vec3 toCamera = camera.pos.subtract(state.x, state.y, state.z);
		Vec3 side = state.dir.cross(toCamera);
		if (side.lengthSqr() < 1.0E-6) {
			side = state.dir.cross(new Vec3(0, 1, 0));
		}
		Vec3 half = side.normalize().scale(WIDTH / 2);
		Vec3 head = state.dir.scale(0.35);
		Vec3 tail = state.dir.scale(-LENGTH);
		Vec3 normal = toCamera.lengthSqr() > 1.0E-6 ? toCamera.normalize() : new Vec3(0, 1, 0);
		Identifier texture = BOLTS[Math.floorMod((int) (state.time / 2F) + state.seed, BOLTS.length)];
		collector.submitCustomGeometry(poseStack, RenderTypes.energySwirl(texture, 0F, 0F), (pose, buffer) -> {
			// u = 0 꼬리 → 1 머리, 꼬리 쪽은 어둡게
			vertex(pose, buffer, tail.subtract(half), 0, 1, 0.35F, normal);
			vertex(pose, buffer, head.subtract(half), 1, 1, 1F, normal);
			vertex(pose, buffer, head.add(half), 1, 0, 1F, normal);
			vertex(pose, buffer, tail.add(half), 0, 0, 0.35F, normal);
			vertex(pose, buffer, tail.add(half), 0, 0, 0.35F, normal.scale(-1));
			vertex(pose, buffer, head.add(half), 1, 0, 1F, normal.scale(-1));
			vertex(pose, buffer, head.subtract(half), 1, 1, 1F, normal.scale(-1));
			vertex(pose, buffer, tail.subtract(half), 0, 1, 0.35F, normal.scale(-1));
		});
		poseStack.pushPose();
		poseStack.translate(head.x, head.y, head.z);
		poseStack.rotate(camera.orientation);
		float size = 0.22F + 0.03F * (float) Math.sin(state.time * 2.3F);
		collector.submitCustomGeometry(poseStack, RenderTypes.energySwirl(GLOW, 0F, 0F), (pose, buffer) -> {
			Vec3 n = new Vec3(0, 0, 1);
			vertex(pose, buffer, new Vec3(-size, -size, 0), 0, 1, 0.6F, n);
			vertex(pose, buffer, new Vec3(size, -size, 0), 1, 1, 0.6F, n);
			vertex(pose, buffer, new Vec3(size, size, 0), 1, 0, 0.6F, n);
			vertex(pose, buffer, new Vec3(-size, size, 0), 0, 0, 0.6F, n);
			Vec3 back = n.scale(-1);
			vertex(pose, buffer, new Vec3(-size, size, 0), 0, 0, 0.6F, back);
			vertex(pose, buffer, new Vec3(size, size, 0), 1, 0, 0.6F, back);
			vertex(pose, buffer, new Vec3(size, -size, 0), 1, 1, 0.6F, back);
			vertex(pose, buffer, new Vec3(-size, -size, 0), 0, 1, 0.6F, back);
		});
		poseStack.popPose();
		super.submit(state, poseStack, collector, camera);
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Vec3 p, float u, float v, float brightness, Vec3 n) {
		int a = Math.clamp(Math.round(brightness * 255F), 0, 255);
		buffer.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(a, a, a, a).setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
	}
}