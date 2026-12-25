package com.mayhem.client.raid;

import com.mayhem.Mayhem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;

/**
 * 봉인된 보스를 묶는 사슬: 땅에서 당겨진 사슬 여섯, 몸을 감은 사슬 둘, 어깨를 넘는 사슬 둘, 바닥의 봉인진. 봉인이 풀리면 고리가 하나씩 끊겨 튄다.
 * 원점 = 보스 발밑, 칸 단위.
 */
public final class SealChains {
	/** 끊긴 고리가 흩어지는 시간 */
	public static final int BREAK_TICKS = 26;
	private static final Identifier IRON = Identifier.withDefaultNamespace("textures/block/iron_block.png");
	private static final Identifier RING = Mayhem.id("textures/fx/gold_ring.png");
	private static final Identifier WHITE = Mayhem.id("textures/fx/white.png");
	private static final int ANCHORS = 6;
	private static final double ANCHOR_RADIUS = 7.6;
	/** 고리 사이 간격과 고리의 반길이·반폭·굵기 */
	private static final double SPACING = 0.92;
	private static final float HALF_LENGTH = 0.66F;
	private static final float HALF_WIDTH = 0.4F;
	private static final float THICK = 0.13F;
	private static final float TAU = (float) (Math.PI * 2);
	private static final Vec3 UP = new Vec3(0, 1, 0);

	private SealChains() {
	}

	/** broken = 봉인이 풀린 뒤 지난 tick(묶여 있으면 음수) */
	public static void submit(PoseStack poseStack, SubmitNodeCollector collector, float age, float broken, int light) {
		collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(IRON),
				(pose, buffer) -> chains(pose, buffer, age, broken, THICK, 0.62F, 0.64F, 0.72F, light));
		// 고리를 덮은 금빛: 가산 혼합이라 어둡게 둔다
		float glow = broken < 0 ? 0.2F + 0.08F * (float) Math.sin(age * 0.12F) : 0.5F * Math.max(0, 1 - broken / 10);
		if (glow > 0.01F) {
			collector.submitCustomGeometry(poseStack, RenderTypes.energySwirl(WHITE, 0, 0),
					(pose, buffer) -> chains(pose, buffer, age, broken, THICK + 0.035F, glow, glow * 0.66F, glow * 0.2F, LightCoordsUtil.FULL_BRIGHT));
		}
		collector.submitCustomGeometry(poseStack, RenderTypes.energySwirl(RING, 0, 0), (pose, buffer) -> {
			float spread = broken < 0 ? 0 : broken * 0.35F;
			float bright = broken < 0 ? 0.45F : 0.9F * Math.max(0, 1 - broken / 14);
			ring(pose, buffer, 6.4F + spread, 7.6F + spread, age * 0.006F, bright);
			ring(pose, buffer, 3.9F + spread, 4.6F + spread, -age * 0.009F, bright * 0.8F);
		});
	}

	private static void chains(PoseStack.Pose pose, VertexConsumer buffer, float age, float broken, float thick, float r, float g, float b,
			int light) {
		// 몸통과 두 팔을 함께 감은 사슬
		for (int loop = 0; loop < 2; loop++) {
			int count = 44;
			for (int k = 0; k < count; k++) {
				Vec3 at = wrap(loop, Math.PI * 2 * k / count);
				Vec3 next = wrap(loop, Math.PI * 2 * (k + 1) / count);
				link(pose, buffer, at, next.subtract(at).normalize(), k, 400 + loop * 60 + k, broken, thick, r, g, b, light);
			}
		}
		// 땅에서 감은 사슬까지 팽팽하게: 조금 처지고, 버둥거리는 듯 떨린다
		for (int i = 0; i < ANCHORS; i++) {
			double angle = Math.PI * 2 * (i + 0.5) / ANCHORS;
			Vec3 from = new Vec3(Math.cos(angle) * ANCHOR_RADIUS, -0.4, Math.sin(angle) * ANCHOR_RADIUS);
			Vec3 to = wrap(i % 2, angle);
			int count = (int) (from.distanceTo(to) / SPACING);
			Vec3 along = to.subtract(from).normalize();
			for (int k = 0; k <= count; k++) {
				double t = k / (double) count;
				double sag = Math.sin(Math.PI * t) * (0.06 * Math.sin(age * 0.5 + i * 2) - 0.35);
				link(pose, buffer, from.lerp(to, t).add(0, sag, 0), along, k, i * 31 + k, broken, thick, r, g, b, light);
			}
		}
		// 어깨 위로 넘어가는 사슬 둘(위에서도 보이게)
		for (int arch = 0; arch < 2; arch++) {
			Vec3 before = over(arch, -1);
			double walked = SPACING;
			int k = 0;
			for (int i = 1; i <= 400; i++) {
				Vec3 at = over(arch, i / 200.0 - 1);
				double step = at.distanceTo(before);
				walked += step;
				if (walked >= SPACING) {
					walked -= SPACING;
					link(pose, buffer, at, at.subtract(before).normalize(), k, 600 + arch * 80 + k, broken, thick, r, g, b, light);
					k++;
				}
				before = at;
			}
		}
	}

	private static Vec3 wrap(int loop, double angle) {
		double tilt = loop == 0 ? 0.12 : -0.14;
		double radius = loop == 0 ? 5.1 : 4.7;
		return new Vec3(Math.cos(angle) * radius, (loop == 0 ? 3.6 : 6.3) + Math.cos(angle) * radius * tilt, Math.sin(angle) * radius);
	}

	/** s = -1(땅) → 0(어깨 위) → 1(반대쪽 땅) */
	private static Vec3 over(int arch, double s) {
		double angle = arch == 0 ? 0.45 : Math.PI - 0.45;
		double out = Math.signum(s) * Math.pow(Math.abs(s), 0.8) * ANCHOR_RADIUS;
		return new Vec3(Math.cos(angle) * out, 9.7 - 10.1 * Math.pow(Math.abs(out) / ANCHOR_RADIUS, 3), Math.sin(angle) * out);
	}

	/** 고리 하나 = 막대 넷. 이웃한 고리와 90도 돌아가 있다. */
	private static void link(PoseStack.Pose pose, VertexConsumer buffer, Vec3 at, Vec3 along, int index, int seed, float broken, float thick,
			float r, float g, float b, int light) {
		Vec3 u = along.cross(UP).normalize();
		Vec3 v = u.cross(along);
		if (index % 2 == 1) {
			Vec3 swap = u;
			u = v;
			v = swap.scale(-1);
		}
		float size = 1;
		if (broken >= 0) {
			double spread = random(seed) * TAU;
			Vec3 out = new Vec3(at.x, 0, at.z).normalize();
			Vec3 speed = out.scale(0.12 + 0.3 * random(seed + 7)).add(Math.cos(spread) * 0.1, 0.12 + 0.35 * random(seed + 13), Math.sin(spread) * 0.1);
			at = at.add(speed.scale(broken)).add(0, -0.022 * broken * broken, 0);
			double spin = broken * (0.15 + 0.35 * random(seed + 19));
			Vec3 turned = along.scale(Math.cos(spin)).add(v.scale(Math.sin(spin)));
			v = v.scale(Math.cos(spin)).subtract(along.scale(Math.sin(spin)));
			along = turned;
			size = Math.clamp((BREAK_TICKS - broken) / 8F, 0F, 1F);
			if (size <= 0) {
				return;
			}
		}
		for (int side = -1; side <= 1; side += 2) {
			box(pose, buffer, at.add(u.scale(side * (HALF_WIDTH - THICK) * size)), along.scale(HALF_LENGTH * size), u.scale(thick * size),
					v.scale(thick * size), r, g, b, light);
			box(pose, buffer, at.add(along.scale(side * (HALF_LENGTH - THICK) * size)), along.scale(thick * size), u.scale(HALF_WIDTH * size),
					v.scale(thick * size), r, g, b, light);
		}
	}

	private static double random(int seed) {
		double x = Math.sin(seed * 127.1 + 3.7) * 43758.5453;
		return x - Math.floor(x);
	}

	private static void box(PoseStack.Pose pose, VertexConsumer buffer, Vec3 at, Vec3 x, Vec3 y, Vec3 z, float r, float g, float b, int light) {
		Vec3[] axes = {x, y, z};
		for (int axis = 0; axis < 3; axis++) {
			for (int sign = -1; sign <= 1; sign += 2) {
				Vec3 n = axes[axis].scale(sign);
				Vec3 s = axes[(axis + 1) % 3];
				Vec3 t = axes[(axis + 2) % 3].scale(sign);
				Vec3 normal = n.normalize();
				Vec3 centre = at.add(n);
				float w = (float) s.length();
				float h = (float) t.length();
				vertex(pose, buffer, centre.subtract(s).subtract(t), 0, 0, normal, r, g, b, light);
				vertex(pose, buffer, centre.add(s).subtract(t), w, 0, normal, r, g, b, light);
				vertex(pose, buffer, centre.add(s).add(t), w, h, normal, r, g, b, light);
				vertex(pose, buffer, centre.subtract(s).add(t), 0, h, normal, r, g, b, light);
			}
		}
	}

	/** 바닥 고리(양면). turn = 도는 각도 */
	private static void ring(PoseStack.Pose pose, VertexConsumer buffer, float inner, float outer, float turn, float bright) {
		int segments = 96;
		for (int side = 1; side >= -1 && bright > 0.01F; side -= 2) {
			for (int i = 0; i < segments; i++) {
				float a = i * TAU / segments + turn;
				float c = (i + 1) * TAU / segments + turn;
				float u0 = i / (float) segments * 3;
				float u1 = (i + 1) / (float) segments * 3;
				float[][] quad = {{inner, a, u0, 0}, {inner, c, u1, 0}, {outer, c, u1, 1}, {outer, a, u0, 1}};
				for (int q = 0; q < 4; q++) {
					float[] p = quad[side > 0 ? q : 3 - q];
					vertex(pose, buffer, new Vec3(Math.cos(p[1]) * p[0], 0.12, Math.sin(p[1]) * p[0]), p[2], p[3], UP.scale(side), bright, bright,
							bright, LightCoordsUtil.FULL_BRIGHT);
				}
			}
		}
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Vec3 p, float u, float v, Vec3 n, float r, float g, float b, int light) {
		buffer.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(r, g, b, 1F).setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
	}
}
