package com.mayhem.client.combat;

import com.mayhem.Mayhem;
import com.mayhem.combat.MagicMissile;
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

/** 마법 미사일(2026-12-26): 색 있는 빛 구체 + 흰 핵 + 뒤로 늘어진 꼬리. 가산 혼합. 원소술사는 앞이 주황, 꼬리가 하늘색. */
public class MagicMissileRenderer extends EntityRenderer<MagicMissile, MagicMissileRenderer.State> {
	private static final Identifier GLOW = Mayhem.id("textures/fx/fx_glow.png");
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final float TAIL = 1.8F;

	public static class State extends EntityRenderState {
		Vec3 dir = new Vec3(0, 0, 1);
		float time;
		float power;
		boolean chrono;
	}

	public MagicMissileRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(MagicMissile entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		Vec3 motion = entity.getDeltaMovement();
		if (motion.lengthSqr() > 1.0E-6) {
			state.dir = motion.normalize();
		}
		state.time = entity.tickCount + partialTick;
		state.power = entity.power();
		state.chrono = entity.chrono();
	}

	@Override
	protected AABB getBoundingBoxForCulling(MagicMissile entity, float partialTick) {
		return super.getBoundingBoxForCulling(entity, partialTick).inflate(TAIL);
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		float size = (0.16F + 0.14F * state.power) * Math.min(1, state.time / 3) * (1 + 0.08F * (float) Math.sin(state.time * 2.1F));
		int head = MagicMissile.color(state.chrono, 0);
		int tail = MagicMissile.color(state.chrono, 1);
		poseStack.pushPose();
		poseStack.translate(0, 0.15, 0);
		Vec3 toCamera = camera.pos.subtract(state.x, state.y + 0.15, state.z);
		Vec3 side = state.dir.cross(toCamera);
		if (side.lengthSqr() > 1.0E-6) {
			// 쏜 자리보다 뒤로는 늘어지지 않게
			Vec3 back = state.dir.scale(-Math.min(TAIL, state.time * MagicMissile.SPEED));
			Vec3 half = side.normalize().scale(size * 0.7);
			collector.submitCustomGeometry(poseStack, RenderTypes.energySwirl(GLOW, 0F, 0F), (pose, buffer) -> {
				for (int face = 1; face >= -1; face -= 2) {
					Vec3 h = half.scale(face);
					vertex(pose, buffer, back.subtract(h), 0, 1, tail, 1);
					vertex(pose, buffer, h.scale(-1), 0.5F, 1, tail, 1);
					vertex(pose, buffer, h, 0.5F, 0, tail, 1);
					vertex(pose, buffer, back.add(h), 0, 0, tail, 1);
				}
			});
		}
		poseStack.rotate(camera.orientation);
		collector.submitCustomGeometry(poseStack, RenderTypes.energySwirl(GLOW, 0F, 0F), (pose, buffer) -> {
			square(pose, buffer, size, head, 0.8F);
			square(pose, buffer, size * 0.5F, 0xFFFFFF, 0.7F);
		});
		poseStack.popPose();
		super.submit(state, poseStack, collector, camera);
	}

	/** 카메라를 향한 네모(앞뒤 모두 보임) */
	public static void square(PoseStack.Pose pose, VertexConsumer buffer, float r, int color, float bright) {
		front(pose, buffer, r, color, bright);
		front(pose, buffer, r, -1, color, bright);
	}

	/** 앞면만: 알파 혼합에서는 뒤집힌 면이 어둡게 겹친다 */
	public static void front(PoseStack.Pose pose, VertexConsumer buffer, float r, int color, float bright) {
		front(pose, buffer, r, 1, color, bright);
	}

	private static void front(PoseStack.Pose pose, VertexConsumer buffer, float r, int face, int color, float bright) {
		float x = r * face;
		vertex(pose, buffer, new Vec3(-x, -r, 0), 0, 1, color, bright);
		vertex(pose, buffer, new Vec3(x, -r, 0), 1, 1, color, bright);
		vertex(pose, buffer, new Vec3(x, r, 0), 1, 0, color, bright);
		vertex(pose, buffer, new Vec3(-x, r, 0), 0, 0, color, bright);
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Vec3 p, float u, float v, int color, float bright) {
		buffer.addVertex(pose, (float) p.x, (float) p.y, (float) p.z)
				.setColor(channel(color >> 16, bright), channel(color >> 8, bright), channel(color, bright), Math.clamp(Math.round(bright * 255), 0, 255))
				.setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0, 1, 0);
	}

	private static int channel(int value, float bright) {
		return Math.clamp(Math.round((value & 0xFF) * bright), 0, 255);
	}
}
