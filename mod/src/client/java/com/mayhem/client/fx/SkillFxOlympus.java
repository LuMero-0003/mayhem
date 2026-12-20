package com.mayhem.client.fx;

import com.mayhem.Mayhem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * 올림포스 이펙트(2026-12-21, 텍스처는 Codex 생성, 가산 혼합):
 * <ul>
 * <li>{@code keraunos_strike}: 하얀 번쩍임 → 2 tick 뒤 퍼지는 번개 고리(판정 반경) → 땅에 빛나는 균열이 식으며 사라짐.</li>
 * <li>{@code frost_breath}: 케르베로스 한기 원뿔(판정 6칸, 시전자를 따라감). 서리 텍스처가 길이 방향으로 흐른다.</li>
 * <li>{@code cerberus_bite}: 대상 앞에서 위아래 이빨 자국이 닫힌다(카메라를 향함).</li>
 * </ul>
 */
final class SkillFxOlympus {
	private static final Identifier RING = tex("keraunos_ring");
	private static final Identifier SCORCH = tex("keraunos_scorch");
	private static final Identifier GLOW = tex("fx_glow");
	private static final Identifier FROST = tex("frost_breath");
	private static final Identifier FANGS = tex("cerberus_fangs");
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final float TAU = (float) (Math.PI * 2);
	/** 한기 원뿔 반각(서버 Cerberus.BREATH_ANGLE 35°) */
	private static final float FROST_TAN = (float) Math.tan(Math.toRadians(35));
	/** 텍스처 고리 바깥 반경 비율(이미지 크기의 0.47) */
	private static final float RING_EDGE = 0.47F;

	private SkillFxOlympus() {
	}

	private static Identifier tex(String name) {
		return Mayhem.id("textures/fx/" + name + ".png");
	}

	private static RenderType additive(Identifier texture) {
		return RenderTypes.energySwirl(texture, 0F, 0F);
	}

	static boolean submit(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		switch (s.kind) {
			case "keraunos_strike" -> strike(s, poseStack, collector, camera);
			case "frost_breath" -> {
				if (s.hasMouth) {
					collector.submitCustomGeometry(poseStack, additive(FROST), (pose, buffer) -> frost(s, pose, buffer));
				}
			}
			case "cerberus_bite" -> bite(s, poseStack, collector, camera);
			default -> {
				return false;
			}
		}
		return true;
	}

	// ---------------------------------------------------------------- 케라우노스 낙뢰

	private static void strike(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		float t = s.time;
		float scorch = t < 2F ? t / 2F : (float) Math.pow(Math.max(0F, 1F - (t - 2F) / (s.lifetime - 2F)), 1.6);
		if (scorch > 0.01F) {
			float r = s.radius * 0.85F;
			collector.submitCustomGeometry(poseStack, additive(SCORCH), (pose, buffer) -> flat(pose, buffer, r, 0.03F, scorch * 0.9F));
		}
		float rt = t - 2F;
		if (rt >= 0F && rt < 12F) {
			float grow = easeOut(rt / 6F);
			float r = (0.3F + (s.radius - 0.3F) * grow) / (RING_EDGE * 2F);
			float b = rt < 6F ? 1F : 1F - (rt - 6F) / 6F;
			collector.submitCustomGeometry(poseStack, additive(RING), (pose, buffer) -> flat(pose, buffer, r, 0.06F, b * 0.85F));
		}
		if (t < 5F) {
			float b = t < 1F ? 1F : 1F - (t - 1F) / 4F;
			float size = 1.6F - 0.25F * t;
			poseStack.pushPose();
			poseStack.translate(0, 0.8, 0);
			poseStack.rotate(camera.orientation);
			collector.submitCustomGeometry(poseStack, additive(GLOW), (pose, buffer) -> facing(pose, buffer, -size, -size, size, size, 0, 0, 1, 1, b));
			poseStack.popPose();
		}
	}

	// ---------------------------------------------------------------- 케르베로스 한기

	private static void frost(SkillFxRenderer.State s, PoseStack.Pose pose, VertexConsumer buffer) {
		float length = s.radius * Math.min(1F, s.time / 4F);
		float tail = s.lifetime - s.time;
		float start = Math.max(0.1F, s.radius * Math.clamp(1F - tail / 6F, 0F, 1F));
		float fade = Math.clamp(tail / 6F, 0F, 1F);
		if (fade <= 0.01F || length - start < 0.05F) {
			return;
		}
		Vec3 axis = s.look.normalize();
		Vec3 helper = Math.abs(axis.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
		Vec3 sideA = axis.cross(helper).normalize();
		Vec3 sideB = sideA.cross(axis).normalize();
		// 바깥 껍질(넓고 옅게) + 안쪽 심지(좁고 밝게). u는 길이 방향(시간에 따라 흐름), v는 둘레(0→1→0으로 이음매 없음)
		cone(pose, buffer, s.mouth, axis, sideA, sideB, start, length, s.radius, s.time * -0.06F, s.time * 0.05F,
				FROST_TAN * 0.95F, 0.12F, 0.28F * fade);
		cone(pose, buffer, s.mouth, axis, sideA, sideB, start, length * 0.8F, s.radius * 0.8F, s.time * -0.09F, -s.time * 0.08F,
				FROST_TAN * 0.5F, 0.06F, 0.3F * fade);
	}

	private static void cone(PoseStack.Pose pose, VertexConsumer buffer, Vec3 origin, Vec3 axis, Vec3 sideA, Vec3 sideB,
			float from, float to, float full, float scroll, float spin, float tan, float minRadius, float brightness) {
		int along = 8;
		int around = 28;
		for (int j = 0; j < along; j++) {
			float d0 = from + (to - from) * j / along;
			float d1 = from + (to - from) * (j + 1) / along;
			float u0 = d0 / full * 1.5F + scroll;
			float u1 = d1 / full * 1.5F + scroll;
			float r0 = Math.max(minRadius, d0 * tan);
			float r1 = Math.max(minRadius, d1 * tan);
			// 끝으로 갈수록 옅게
			float b0 = brightness * (1F - 0.6F * d0 / full);
			float b1 = brightness * (1F - 0.6F * d1 / full);
			for (int i = 0; i < around; i++) {
				float a0 = spin + i / (float) around * TAU;
				float a1 = spin + (i + 1) / (float) around * TAU;
				float v0 = 1F - Math.abs(2F * i / around - 1F);
				float v1 = 1F - Math.abs(2F * (i + 1) / around - 1F);
				Vec3 n0 = sideA.scale(Math.cos(a0)).add(sideB.scale(Math.sin(a0)));
				Vec3 n1 = sideA.scale(Math.cos(a1)).add(sideB.scale(Math.sin(a1)));
				Vec3 p00 = origin.add(axis.scale(d0)).add(n0.scale(r0));
				Vec3 p01 = origin.add(axis.scale(d0)).add(n1.scale(r0));
				Vec3 p11 = origin.add(axis.scale(d1)).add(n1.scale(r1));
				Vec3 p10 = origin.add(axis.scale(d1)).add(n0.scale(r1));
				Vec3 n = n0.add(n1).normalize();
				vertex(pose, buffer, p00, u0, v0, b0, n);
				vertex(pose, buffer, p01, u0, v1, b0, n);
				vertex(pose, buffer, p11, u1, v1, b1, n);
				vertex(pose, buffer, p10, u1, v0, b1, n);
				Vec3 in = n.scale(-1);
				vertex(pose, buffer, p10, u1, v0, b1, in);
				vertex(pose, buffer, p11, u1, v1, b1, in);
				vertex(pose, buffer, p01, u0, v1, b0, in);
				vertex(pose, buffer, p00, u0, v0, b0, in);
			}
		}
	}

	// ---------------------------------------------------------------- 케르베로스 물기

	private static void bite(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		float t = s.time;
		float close = easeOut(Math.min(1F, t / 3F));
		float b = t < 5F ? 1F : Math.max(0F, 1F - (t - 5F) / 4F);
		if (b <= 0.01F) {
			return;
		}
		float w = s.radius * 1.4F;
		float h = w / 2F;
		float gap = w * 0.55F * (1F - close) + 0.02F;
		poseStack.pushPose();
		Vec3 toCamera = camera.pos.subtract(s.x, s.y, s.z);
		double distance = toCamera.length();
		if (distance > 0.01) {
			Vec3 pull = toCamera.scale(Math.min(0.5, distance * 0.4) / distance);
			poseStack.translate(pull.x, pull.y, pull.z);
		}
		poseStack.rotate(camera.orientation);
		collector.submitCustomGeometry(poseStack, additive(FANGS), (pose, buffer) -> {
			// 위턱: 이빨 끝(v 0.5)이 gap에 오도록. 아래턱: 위아래 뒤집기
			facing(pose, buffer, -w / 2, gap - h / 2, w / 2, gap + h / 2, 0, 1, 1, 0, b);
			facing(pose, buffer, -w / 2, -gap - h / 2, w / 2, -gap + h / 2, 0, 0, 1, 1, b);
		});
		poseStack.popPose();
	}

	// ---------------------------------------------------------------- 공용

	private static float easeOut(float x) {
		float k = 1F - Math.clamp(x, 0F, 1F);
		return 1F - k * k * k;
	}

	/** 수평 사각형(반 크기 r, 높이 y), 위·아래 양면 */
	private static void flat(PoseStack.Pose pose, VertexConsumer buffer, float r, float y, float b) {
		Vec3 up = new Vec3(0, 1, 0);
		Vec3 down = new Vec3(0, -1, 0);
		vertex(pose, buffer, new Vec3(-r, y, -r), 0, 0, b, up);
		vertex(pose, buffer, new Vec3(-r, y, r), 0, 1, b, up);
		vertex(pose, buffer, new Vec3(r, y, r), 1, 1, b, up);
		vertex(pose, buffer, new Vec3(r, y, -r), 1, 0, b, up);
		vertex(pose, buffer, new Vec3(r, y, -r), 1, 0, b, down);
		vertex(pose, buffer, new Vec3(r, y, r), 1, 1, b, down);
		vertex(pose, buffer, new Vec3(-r, y, r), 0, 1, b, down);
		vertex(pose, buffer, new Vec3(-r, y, -r), 0, 0, b, down);
	}

	/** XY 평면 사각형(카메라 회전 뒤), 양면. (uBottom, vBottom)은 왼쪽 아래 모서리의 UV, (uTop, vTop)은 오른쪽 위. */
	private static void facing(PoseStack.Pose pose, VertexConsumer buffer, float x0, float y0, float x1, float y1, float uL,
			float vB, float uR, float vT, float b) {
		Vec3 n = new Vec3(0, 0, 1);
		Vec3 back = new Vec3(0, 0, -1);
		vertex(pose, buffer, new Vec3(x0, y0, 0), uL, vB, b, n);
		vertex(pose, buffer, new Vec3(x1, y0, 0), uR, vB, b, n);
		vertex(pose, buffer, new Vec3(x1, y1, 0), uR, vT, b, n);
		vertex(pose, buffer, new Vec3(x0, y1, 0), uL, vT, b, n);
		vertex(pose, buffer, new Vec3(x0, y1, 0), uL, vT, b, back);
		vertex(pose, buffer, new Vec3(x1, y1, 0), uR, vT, b, back);
		vertex(pose, buffer, new Vec3(x1, y0, 0), uR, vB, b, back);
		vertex(pose, buffer, new Vec3(x0, y0, 0), uL, vB, b, back);
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Vec3 p, float u, float v, float brightness, Vec3 n) {
		int a = Math.clamp(Math.round(brightness * 255F), 0, 255);
		buffer.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(a, a, a, a).setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
	}
}