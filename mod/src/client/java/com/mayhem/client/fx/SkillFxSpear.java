package com.mayhem.client.fx;

import com.mayhem.Mayhem;
import com.mayhem.combat.Spearman;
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
 * 연속 찌르기(2026-12-20, 텍스처 생성기 {@code mod/tools/gen_fx_textures_f.ps1}).
 * <ul>
 * <li>spear_flurry: 시전자를 따라가며 시선 쪽 부채꼴(판정과 같은 거리·각도) 안으로 빛나는 창끝 궤적이 쉴 새 없이 뻗고,
 * 피해가 들어가는 순간(0.5초마다) 부채꼴 끝에 금빛 물결이 퍼진다.</li>
 * <li>spear_pierce: 마지막 큰 찌르기. 판정 거리까지 굵은 창끝이 한순간에 뻗고(엇갈린 판 3장) 창 둘레로 충격 고리가 밀려 나간다.</li>
 * </ul>
 */
final class SkillFxSpear {
	private static final Identifier JAB = tex("spear_jab");
	private static final Identifier PIERCE = tex("spear_pierce");
	private static final Identifier WAVE = tex("spear_wave");
	private static final Identifier JAB_SOLID = tex("spear_jab_solid");
	private static final Identifier PIERCE_SOLID = tex("spear_pierce_solid");
	private static final Identifier SHOCK_RING = tex("shock_ring");
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final float TAU = (float) (Math.PI * 2);
	/** 초당 새 찌르기 수(tick당). */
	private static final int JABS_PER_TICK = 3;
	private static final float JAB_LIFE = 4F;

	private SkillFxSpear() {
	}

	private static Identifier tex(String name) {
		return Mayhem.id("textures/fx/" + name + ".png");
	}

	private static RenderType additive(Identifier texture) {
		return RenderTypes.energySwirl(texture, 0F, 0F);
	}

	/** @return 이 kind를 그렸으면 true */
	static boolean submit(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		switch (s.kind) {
			case Spearman.FLURRY_FX -> {
				if (s.hasMouth) {
					Vec3 toCamera = camera.pos.subtract(s.x, s.y, s.z);
					collector.submitCustomGeometry(poseStack, additive(JAB), (p, b) -> jabs(s, p, b, toCamera, false));
					collector.submitCustomGeometry(poseStack, RenderTypes.eyes(JAB_SOLID),
							(p, b) -> jabs(s, p, b, toCamera, true));
					collector.submitCustomGeometry(poseStack, additive(WAVE), (p, b) -> waves(s, p, b));
				}
			}
			case Spearman.PIERCE_FX -> {
				if (s.hasMouth) {
					Vec3 toCamera = camera.pos.subtract(s.x, s.y, s.z);
					collector.submitCustomGeometry(poseStack, additive(PIERCE), (p, b) -> pierce(s, p, b, toCamera, false));
					collector.submitCustomGeometry(poseStack, RenderTypes.eyes(PIERCE_SOLID),
							(p, b) -> pierce(s, p, b, toCamera, true));
					collector.submitCustomGeometry(poseStack, additive(SHOCK_RING), (p, b) -> pierceRings(s, p, b));
				}
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	// ---------------------------------------------------------------- 연속 찌르기

	/** solid = 선명한 심지(반투명 혼합, 불투명에 가깝게), 아니면 둘레 빛(가산 혼합). */
	private static void jabs(SkillFxRenderer.State s, PoseStack.Pose pose, VertexConsumer buffer, Vec3 toCamera, boolean solid) {
		Basis basis = Basis.of(s.look);
		float range = (float) Spearman.FLURRY_RANGE;
		float half = (float) Math.toRadians(Spearman.FLURRY_HALF_ANGLE);
		float dim = s.ownView ? 0.7F : 1F;
		float start = s.ownView ? 1.0F : 0.4F;
		int last = (int) Math.floor(s.time * JABS_PER_TICK);
		int first = Math.max(0, (int) Math.floor((s.time - JAB_LIFE) * JABS_PER_TICK));
		int endJab = Spearman.FLURRY_TICKS * JABS_PER_TICK;
		for (int j = first; j <= Math.min(last, endJab); j++) {
			float born = j / (float) JABS_PER_TICK;
			float age = (s.time - born) / JAB_LIFE;
			if (age < 0F || age > 1F) {
				continue;
			}
			// 부채꼴 안 무작위 방향(옆으로 넓게, 위아래로 조금)과 길이
			float yaw = (hash(j * 3 + s.seed) * 2 - 1) * half;
			float pitch = (hash(j * 7 + 11 + s.seed) * 2 - 1) * half * 0.35F;
			float reach = range * (0.7F + 0.3F * hash(j * 13 + 5));
			Vec3 dir = basis.direction(yaw, pitch);
			float extend = easeOut(Math.min(1F, age * 1.8F));
			Vec3 head = s.mouth.add(dir.scale(start + (reach - start) * extend));
			Vec3 tail = head.subtract(dir.scale(1.4F + 0.6F * extend));
			if (solid) {
				float alpha = Math.min(1F, 1.6F * (1F - age)) * dim;
				ribbon(pose, buffer, tail, head, 0.08F + 0.03F * (1F - age), toCamera, alpha, true);
			} else {
				float bright = 0.9F * dim * (1F - age);
				ribbon(pose, buffer, tail, head, 0.2F + 0.06F * (1F - age), toCamera, bright, false);
			}
		}
	}

	/** 피해가 들어가는 순간마다 부채꼴 끝(판정 거리)에 금빛 물결. */
	private static void waves(SkillFxRenderer.State s, PoseStack.Pose pose, VertexConsumer buffer) {
		Basis basis = Basis.of(s.look);
		float range = (float) Spearman.FLURRY_RANGE;
		float half = (float) Math.toRadians(Spearman.FLURRY_HALF_ANGLE);
		float dim = s.ownView ? 0.5F : 1F;
		for (int pulse = 0; pulse < Spearman.FLURRY_TICKS; pulse += Spearman.FLURRY_PERIOD) {
			float t = (s.time - pulse) / 6F;
			if (t < 0F || t > 1F) {
				continue;
			}
			float r = range * (0.55F + 0.45F * easeOut(t));
			float bright = 0.85F * dim * (1F - t);
			int segments = 32;
			for (int i = 0; i < segments; i++) {
				float f0 = i / (float) segments;
				float f1 = (i + 1) / (float) segments;
				float a0 = -half + 2 * half * f0;
				float a1 = -half + 2 * half * f1;
				Vec3 d0 = basis.direction(a0, 0);
				Vec3 d1 = basis.direction(a1, 0);
				Vec3 in0 = s.mouth.add(d0.scale(r - 0.7F));
				Vec3 in1 = s.mouth.add(d1.scale(r - 0.7F));
				Vec3 out0 = s.mouth.add(d0.scale(r));
				Vec3 out1 = s.mouth.add(d1.scale(r));
				quad(pose, buffer, in0, in1, out1, out0, f0, f1, bright, basis.up);
			}
		}
	}

	// ---------------------------------------------------------------- 마지막 찌르기

	private static void pierce(SkillFxRenderer.State s, PoseStack.Pose pose, VertexConsumer buffer, Vec3 toCamera, boolean solid) {
		Basis basis = Basis.of(s.look);
		float range = (float) Spearman.FINAL_RANGE;
		float extend = easeOut(Math.min(1F, s.time / 2.5F));
		float fade = Math.clamp((s.lifetime - s.time) / 7F, 0F, 1F);
		float dim = s.ownView ? 0.5F : 1F;
		Vec3 tail = s.mouth.add(s.look.normalize().scale(s.ownView ? 1.0 : 0.3));
		Vec3 head = tail.add(s.look.normalize().scale((range - 0.3F) * extend));
		float width = 0.42F * (0.6F + 0.4F * fade);
		if (solid) {
			// 선명한 창날 심지
			float alpha = Math.min(1F, 1.5F * fade) * (s.ownView ? 0.75F : 1F);
			ribbon(pose, buffer, tail, head, width * 0.55F, toCamera, alpha, true);
			flat(pose, buffer, tail, head, basis.up, width * 0.45F, alpha * 0.8F, true);
			return;
		}
		float bright = 1F * dim * fade;
		// 카메라를 향한 판 + 엇갈린 판 2장(어느 방향에서 봐도 두께가 있게)
		ribbon(pose, buffer, tail, head, width * 1.4F, toCamera, bright, false);
		flat(pose, buffer, tail, head, basis.up, width, bright * 0.7F, false);
		flat(pose, buffer, tail, head, basis.right, width, bright * 0.7F, false);
	}

	private static void pierceRings(SkillFxRenderer.State s, PoseStack.Pose pose, VertexConsumer buffer) {
		Basis basis = Basis.of(s.look);
		float dim = s.ownView ? 0.5F : 1F;
		for (int k = 0; k < 3; k++) {
			float t = (s.time - k * 1.5F) / 8F;
			if (t < 0F || t > 1F) {
				continue;
			}
			float d = 1.2F + (float) (Spearman.FINAL_RANGE - 1.2F) * easeOut(t);
			float radius = 0.35F + 0.9F * t;
			float bright = 0.8F * dim * (1F - t);
			Vec3 center = s.mouth.add(basis.forward.scale(d));
			int segments = 48;
			for (int i = 0; i < segments; i++) {
				float a0 = i * TAU / segments;
				float a1 = (i + 1) * TAU / segments;
				float f0 = i / (float) segments;
				float f1 = (i + 1) / (float) segments;
				Vec3 c0 = basis.up.scale(Math.cos(a0)).add(basis.right.scale(Math.sin(a0)));
				Vec3 c1 = basis.up.scale(Math.cos(a1)).add(basis.right.scale(Math.sin(a1)));
				Vec3 i0 = center.add(c0.scale(radius * 0.55F));
				Vec3 i1 = center.add(c1.scale(radius * 0.55F));
				Vec3 o0 = center.add(c0.scale(radius));
				Vec3 o1 = center.add(c1.scale(radius));
				quad(pose, buffer, i0, i1, o1, o0, f0, f1, bright, basis.forward);
			}
		}
	}

	// ---------------------------------------------------------------- 도형

	/** 시선 기준 좌표축. */
	private record Basis(Vec3 forward, Vec3 right, Vec3 up) {
		static Basis of(Vec3 look) {
			Vec3 f = look.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : look.normalize();
			Vec3 helper = Math.abs(f.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
			Vec3 r = f.cross(helper).normalize();
			Vec3 u = r.cross(f).normalize();
			return new Basis(f, r, u);
		}

		/** 앞 방향에서 옆으로 yaw, 위로 pitch(라디안)만큼 돌린 방향. */
		Vec3 direction(float yaw, float pitch) {
			return forward.scale(Math.cos(yaw) * Math.cos(pitch)).add(right.scale(Math.sin(yaw) * Math.cos(pitch)))
					.add(up.scale(Math.sin(pitch))).normalize();
		}
	}

	/** tail → head 띠(텍스처 가로 0 = 꼬리, 1 = 창끝), 카메라를 향한다. 양면. */
	private static void ribbon(PoseStack.Pose pose, VertexConsumer buffer, Vec3 tail, Vec3 head, float width, Vec3 toCamera,
			float bright, boolean solid) {
		if (bright <= 0.01F) {
			return;
		}
		Vec3 axis = head.subtract(tail);
		Vec3 side = axis.cross(toCamera.subtract(head));
		if (side.lengthSqr() < 1e-8) {
			return;
		}
		flat(pose, buffer, tail, head, side.normalize(), width, bright, solid);
	}

	/** tail → head 띠, 폭 방향 side. 양면. */
	/** solid면 색은 텍스처 그대로·알파 = bright(반투명 혼합), 아니면 가산 혼합. */
	private static void flat(PoseStack.Pose pose, VertexConsumer buffer, Vec3 tail, Vec3 head, Vec3 side, float width, float bright,
			boolean solid) {
		if (bright <= 0.01F) {
			return;
		}
		Vec3 w = side.scale(width / 2);
		Vec3 n = head.subtract(tail).cross(side);
		n = n.lengthSqr() < 1e-8 ? new Vec3(0, 1, 0) : n.normalize();
		Vec3 back = n.scale(-1);
		vertex(pose, buffer, tail.subtract(w), 0, 0, bright, n, solid);
		vertex(pose, buffer, tail.add(w), 0, 1, bright, n, solid);
		vertex(pose, buffer, head.add(w), 1, 1, bright, n, solid);
		vertex(pose, buffer, head.subtract(w), 1, 0, bright, n, solid);
		vertex(pose, buffer, head.subtract(w), 1, 0, bright, back, solid);
		vertex(pose, buffer, head.add(w), 1, 1, bright, back, solid);
		vertex(pose, buffer, tail.add(w), 0, 1, bright, back, solid);
		vertex(pose, buffer, tail.subtract(w), 0, 0, bright, back, solid);
	}

	/** 사각형 양면: in0·in1이 안쪽(v 0), out이 바깥(v 1). */
	private static void quad(PoseStack.Pose pose, VertexConsumer buffer, Vec3 in0, Vec3 in1, Vec3 out1, Vec3 out0, float f0, float f1,
			float bright, Vec3 n) {
		vertex(pose, buffer, in0, f0, 0, bright, n);
		vertex(pose, buffer, in1, f1, 0, bright, n);
		vertex(pose, buffer, out1, f1, 1, bright, n);
		vertex(pose, buffer, out0, f0, 1, bright, n);
		Vec3 back = n.scale(-1);
		vertex(pose, buffer, out0, f0, 1, bright, back);
		vertex(pose, buffer, out1, f1, 1, bright, back);
		vertex(pose, buffer, in1, f1, 0, bright, back);
		vertex(pose, buffer, in0, f0, 0, bright, back);
	}

	private static float easeOut(float x) {
		float k = 1F - Math.clamp(x, 0F, 1F);
		return 1F - k * k * k;
	}

	/** 0~1 결정적 난수. */
	private static float hash(int n) {
		int x = n * 0x45d9f3b;
		x = (x ^ (x >>> 16)) * 0x45d9f3b;
		x ^= x >>> 16;
		return (x & 0xFFFFFF) / (float) 0x1000000;
	}

	/** 가산 혼합: 색·알파 모두 밝기. */
	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Vec3 p, float u, float v, float bright, Vec3 n) {
		vertex(pose, buffer, p, u, v, bright, n, false);
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Vec3 p, float u, float v, float bright, Vec3 n, boolean solid) {
		int c = (int) (255 * Math.clamp(bright, 0F, 1F));
		buffer.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(solid ? 255 : c, solid ? 255 : c, solid ? 255 : c, c).setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
	}
}
