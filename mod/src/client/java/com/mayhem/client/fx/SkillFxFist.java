package com.mayhem.client.fx;

import com.mayhem.Mayhem;
import com.mayhem.combat.Fighter;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * 백열권(2026-12-21, {@link Fighter#HUNDRED_FX}): 시전자를 따라가며 시선 쪽 부채꼴(판정과 같은 거리·각도) 안으로
 * 픽셀 주먹(피해 로그 주먹 아이콘)이 쉴 새 없이 튀어 나가고, 끝에서 작은 충격 고리가 터진다.
 */
final class SkillFxFist {
	private static final Identifier FIST = Mayhem.id("textures/gui/sprites/icon/fist.png");
	private static final Identifier RING = Mayhem.id("textures/fx/shock_ring.png");
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final float TAU = (float) (Math.PI * 2);
	private static final int FISTS_PER_TICK = 3;
	private static final float FIST_LIFE = 4F;

	private SkillFxFist() {
	}

	/** @return 이 kind를 그렸으면 true */
	static boolean submit(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		if (!Fighter.HUNDRED_FX.equals(s.kind) || !s.hasMouth) {
			return Fighter.HUNDRED_FX.equals(s.kind);
		}
		Vec3 toCamera = camera.pos.subtract(s.x, s.y, s.z);
		collector.submitCustomGeometry(poseStack, RenderTypes.energySwirl(RING, 0F, 0F), (p, b) -> rings(s, p, b));
		collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(FIST), (p, b) -> fists(s, p, b, toCamera));
		return true;
	}

	private static void fists(SkillFxRenderer.State s, PoseStack.Pose pose, VertexConsumer buffer, Vec3 toCamera) {
		Basis basis = Basis.of(s.look);
		float range = (float) Fighter.HUNDRED_RANGE;
		float half = (float) Math.toRadians(Fighter.HUNDRED_HALF_ANGLE);
		float dim = s.ownView ? 0.75F : 1F;
		float start = s.ownView ? 0.9F : 0.3F;
		int last = (int) Math.floor(s.time * FISTS_PER_TICK);
		int first = Math.max(0, (int) Math.floor((s.time - FIST_LIFE) * FISTS_PER_TICK));
		int end = Fighter.HUNDRED_TICKS * FISTS_PER_TICK;
		for (int j = first; j <= Math.min(last, end); j++) {
			float age = (s.time - j / (float) FISTS_PER_TICK) / FIST_LIFE;
			if (age < 0F || age > 1F) {
				continue;
			}
			float yaw = (hash(j * 3 + s.seed) * 2 - 1) * half;
			float pitch = (hash(j * 7 + 11 + s.seed) * 2 - 1) * half * 0.45F;
			float reach = range * (0.55F + 0.45F * hash(j * 13 + 5));
			Vec3 dir = basis.direction(yaw, pitch);
			float extend = easeOut(Math.min(1F, age * 2.2F));
			float size = 0.38F + 0.18F * extend;
			Vec3 head = s.mouth.add(dir.scale(start + (reach - start) * extend));
			Vec3 tail = head.subtract(dir.scale(size));
			float alpha = Math.min(1F, 2.2F * (1F - age)) * dim;
			Vec3 side = head.subtract(tail).cross(toCamera.subtract(head));
			if (side.lengthSqr() < 1e-8 || alpha <= 0.02F) {
				continue;
			}
			Vec3 w = side.normalize().scale(size / 2);
			Vec3 n = head.subtract(tail).cross(w);
			n = n.lengthSqr() < 1e-8 ? new Vec3(0, 1, 0) : n.normalize();
			// 아이콘의 주먹(손가락 마디)이 오른쪽(u 1) = 뻗는 쪽
			vertex(pose, buffer, tail.subtract(w), 0, 1, alpha, n, true);
			vertex(pose, buffer, tail.add(w), 0, 0, alpha, n, true);
			vertex(pose, buffer, head.add(w), 1, 0, alpha, n, true);
			vertex(pose, buffer, head.subtract(w), 1, 1, alpha, n, true);
			Vec3 back = n.scale(-1);
			vertex(pose, buffer, head.subtract(w), 1, 1, alpha, back, true);
			vertex(pose, buffer, head.add(w), 1, 0, alpha, back, true);
			vertex(pose, buffer, tail.add(w), 0, 0, alpha, back, true);
			vertex(pose, buffer, tail.subtract(w), 0, 1, alpha, back, true);
		}
	}

	/** 주먹이 닿는 곳(판정 거리 안)마다 작은 충격 고리. 피해가 들어가는 주기와 같다. */
	private static void rings(SkillFxRenderer.State s, PoseStack.Pose pose, VertexConsumer buffer) {
		Basis basis = Basis.of(s.look);
		float range = (float) Fighter.HUNDRED_RANGE;
		float half = (float) Math.toRadians(Fighter.HUNDRED_HALF_ANGLE);
		float dim = s.ownView ? 0.45F : 0.8F;
		for (int pulse = 0; pulse < Fighter.HUNDRED_TICKS; pulse += Fighter.HUNDRED_PERIOD) {
			float t = (s.time - pulse) / 5F;
			if (t < 0F || t > 1F) {
				continue;
			}
			float yaw = (hash(pulse * 17 + s.seed) * 2 - 1) * half * 0.8F;
			float pitch = (hash(pulse * 29 + 3 + s.seed) * 2 - 1) * half * 0.3F;
			Vec3 dir = basis.direction(yaw, pitch);
			Vec3 center = s.mouth.add(dir.scale(range * (0.6F + 0.35F * hash(pulse * 41 + s.seed))));
			float radius = 0.15F + 0.45F * easeOut(t);
			float bright = 0.7F * dim * (1F - t);
			Basis ring = Basis.of(dir);
			int segments = 24;
			for (int i = 0; i < segments; i++) {
				float a0 = i * TAU / segments;
				float a1 = (i + 1) * TAU / segments;
				float f0 = i / (float) segments;
				float f1 = (i + 1) / (float) segments;
				Vec3 c0 = ring.up.scale(Math.cos(a0)).add(ring.right.scale(Math.sin(a0)));
				Vec3 c1 = ring.up.scale(Math.cos(a1)).add(ring.right.scale(Math.sin(a1)));
				Vec3 i0 = center.add(c0.scale(radius * 0.55F));
				Vec3 i1 = center.add(c1.scale(radius * 0.55F));
				Vec3 o0 = center.add(c0.scale(radius));
				Vec3 o1 = center.add(c1.scale(radius));
				vertex(pose, buffer, i0, f0, 0, bright, dir, false);
				vertex(pose, buffer, i1, f1, 0, bright, dir, false);
				vertex(pose, buffer, o1, f1, 1, bright, dir, false);
				vertex(pose, buffer, o0, f0, 1, bright, dir, false);
				Vec3 back = dir.scale(-1);
				vertex(pose, buffer, o0, f0, 1, bright, back, false);
				vertex(pose, buffer, o1, f1, 1, bright, back, false);
				vertex(pose, buffer, i1, f1, 0, bright, back, false);
				vertex(pose, buffer, i0, f0, 0, bright, back, false);
			}
		}
	}

	private record Basis(Vec3 forward, Vec3 right, Vec3 up) {
		static Basis of(Vec3 look) {
			Vec3 f = look.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : look.normalize();
			Vec3 helper = Math.abs(f.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
			Vec3 r = f.cross(helper).normalize();
			Vec3 u = r.cross(f).normalize();
			return new Basis(f, r, u);
		}

		Vec3 direction(float yaw, float pitch) {
			return forward.scale(Math.cos(yaw) * Math.cos(pitch)).add(right.scale(Math.sin(yaw) * Math.cos(pitch)))
					.add(up.scale(Math.sin(pitch))).normalize();
		}
	}

	private static float easeOut(float x) {
		float k = 1F - Math.clamp(x, 0F, 1F);
		return 1F - k * k * k;
	}

	private static float hash(int n) {
		int x = n * 0x45d9f3b;
		x = (x ^ (x >>> 16)) * 0x45d9f3b;
		x ^= x >>> 16;
		return (x & 0xFFFFFF) / (float) 0x1000000;
	}

	/** solid면 색은 텍스처 그대로·알파 = bright(반투명), 아니면 가산 혼합 밝기. */
	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Vec3 p, float u, float v, float bright, Vec3 n, boolean solid) {
		int c = (int) (255 * Math.clamp(bright, 0F, 1F));
		buffer.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(solid ? 255 : c, solid ? 255 : c, solid ? 255 : c, c)
				.setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT)
				.setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
	}
}
