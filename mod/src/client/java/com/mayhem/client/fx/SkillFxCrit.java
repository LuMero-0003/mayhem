package com.mayhem.client.fx;

import com.mayhem.Mayhem;
import com.mayhem.client.fx.SkillFxRenderer.State;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/** 치명타: 8갈래 별 불꽃 + X자 베기 + 불똥 + 퍼지는 고리(2026-12-28 사용자 결정으로 예전 그림 유지) */
final class SkillFxCrit {
	private static final float TAU = (float) (Math.PI * 2);
	private static final Identifier CRIT_STAR = Mayhem.id("textures/fx/crit_star.png");
	private static final Identifier CRIT_SLASH = Mayhem.id("textures/fx/crit_slash.png");
	private static final Identifier CRIT_RING = Mayhem.id("textures/fx/crit_ring.png");

	private SkillFxCrit() {
	}

	private static RenderType additive(Identifier texture) {
		return RenderTypes.energySwirl(texture, 0F, 0F);
	}

	static void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		// 카메라를 향한 평면(XY)에 그린다. 대상 몸에 묻히지 않게 카메라 쪽으로 조금 당긴다
		poseStack.pushPose();
		Vec3 toCamera = camera.pos.subtract(state.x, state.y, state.z);
		double distance = toCamera.length();
		if (distance > 0.01) {
			Vec3 pull = toCamera.scale(Math.min(0.6, distance * 0.4) / distance);
			poseStack.translate(pull.x, pull.y, pull.z);
		}
		poseStack.rotate(camera.orientation);
		collector.submitCustomGeometry(poseStack, additive(CRIT_RING),
				(pose, buffer) -> critRing(state, pose, buffer));
		collector.submitCustomGeometry(poseStack, additive(CRIT_SLASH),
				(pose, buffer) -> critSlashes(state, pose, buffer));
		collector.submitCustomGeometry(poseStack, additive(CRIT_STAR),
				(pose, buffer) -> critStar(state, pose, buffer));
		poseStack.popPose();
	}

	private static float easeOut(float x) {
		float k = 1F - Math.clamp(x, 0F, 1F);
		return 1F - k * k * k;
	}

	/** 8갈래 별 불꽃: 0.1초 만에 터지고 수명 끝 무렵 꺼진다. 크기 = radius(대상 크기 비례). */
	private static void critStar(State s, PoseStack.Pose pose, VertexConsumer buffer) {
		float brightness = s.time < 1.5F ? 1F : Math.max(0F, 1F - (s.time - 1.5F) / (s.lifetime - 3.5F));
		if (brightness <= 0.01F) {
			return;
		}
		float size = s.radius * (0.35F + 0.75F * easeOut(s.time / 2F));
		float angle = (s.seed % 8) * 0.12F - 0.42F;
		billboard(pose, buffer, 0, 0, angle, size, size, brightness);
	}

	/** X자 베기 두 줄(빠르게 그어진 뒤 흐려짐) + 바깥으로 튀는 불똥 줄기 10개. */
	private static void critSlashes(State s, PoseStack.Pose pose, VertexConsumer buffer) {
		float t = Math.clamp(s.time / s.lifetime, 0F, 1F);
		float slash = s.time < 2F ? 1F : Math.max(0F, 1F - (s.time - 2F) / (s.lifetime - 3F));
		if (slash > 0.01F) {
			float length = s.radius * 1.25F * easeOut(s.time / 1.5F);
			float width = s.radius * 0.2F;
			float tilt = ((s.seed * 37) % 11) * 0.03F;
			billboard(pose, buffer, 0, 0, (float) Math.PI / 4 + tilt, length, width, slash);
			billboard(pose, buffer, 0, 0, -(float) Math.PI / 4 + tilt, length * 0.9F, width * 0.9F, slash * 0.9F);
		}
		float spark = (float) Math.pow(1F - t, 1.2);
		if (spark <= 0.01F) {
			return;
		}
		int sparks = 10;
		float out = s.radius * (0.3F + 1.2F * easeOut(t * 1.4F));
		for (int i = 0; i < sparks; i++) {
			float a = (float) (i * TAU / sparks + Math.floorMod(s.seed * 31 + i * 17, 13) * 0.04F);
			float r = out * (0.75F + 0.25F * Math.floorMod(s.seed + i * 7, 5) / 4F);
			float length = s.radius * 0.28F * (1F - t * 0.6F);
			billboard(pose, buffer, (float) Math.cos(a) * r, (float) Math.sin(a) * r, a, length, s.radius * 0.05F, spark);
		}
	}

	/** 빠르게 퍼지며 옅어지는 가는 고리. */
	private static void critRing(State s, PoseStack.Pose pose, VertexConsumer buffer) {
		float t = Math.clamp(s.time / s.lifetime, 0F, 1F);
		float brightness = (1F - t) * (1F - t) * 0.8F;
		if (brightness <= 0.01F) {
			return;
		}
		float r = s.radius * (0.3F + 0.95F * easeOut(t * 1.3F));
		billboard(pose, buffer, 0, 0, 0, r, r, brightness);
	}

	/** 카메라 평면(XY)의 회전된 사각형. 중심 (cx, cy), 반폭 halfU(u 방향 = angle), 반높이 halfV. */
	private static void billboard(PoseStack.Pose pose, VertexConsumer buffer, float cx, float cy, float angle, float halfU,
			float halfV, float brightness) {
		Vec3 c = new Vec3(cx, cy, 0);
		Vec3 u = new Vec3(Math.cos(angle) * halfU, Math.sin(angle) * halfU, 0);
		Vec3 v = new Vec3(-Math.sin(angle) * halfV, Math.cos(angle) * halfV, 0);
		quad(pose, buffer, c.subtract(u).subtract(v), c.add(u).subtract(v), c.add(u).add(v), c.subtract(u).add(v),
				new Vec3(0, 0, 1), brightness);
	}

	private static void quad(PoseStack.Pose pose, VertexConsumer buffer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 n,
			float brightness) {
		vertex(pose, buffer, a, 0, 0, brightness, n);
		vertex(pose, buffer, b, 1, 0, brightness, n);
		vertex(pose, buffer, c, 1, 1, brightness, n);
		vertex(pose, buffer, d, 0, 1, brightness, n);
		Vec3 back = n.scale(-1);
		vertex(pose, buffer, d, 0, 1, brightness, back);
		vertex(pose, buffer, c, 1, 1, brightness, back);
		vertex(pose, buffer, b, 1, 0, brightness, back);
		vertex(pose, buffer, a, 0, 0, brightness, back);
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Vec3 p, float u, float v, float brightness, Vec3 n) {
		int a = Math.clamp(Math.round(brightness * 255F), 0, 255);
		buffer.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(a, a, a, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(0xF000F0).setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
	}
}
