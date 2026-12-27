package com.mayhem.client.fx;

import com.mayhem.Mayhem;
import com.mayhem.raid.RespawnGuard;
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
 * 2026-12-13 새 스킬 월드 이펙트(SkillFx kind별). 텍스처 생성기: {@code mod/tools/gen_fx_textures_b.ps1}.
 * <ul>
 * <li>blizzard: 바닥 서리 + 둘레 얼음 고리 + 높이별로 도는 눈 소용돌이 띠 3개</li>
 * <li>frost_zone: 시전자를 따라가는 서리 원판이 0.6초에 반경까지 번지고 둘레 고리가 맥동</li>
 * <li>meteor: 하늘에서 떨어지는 불덩이(+꼬리), 착지 후 불 고리와 균열</li>
 * <li>sonic_blast: 시선 방향으로 퍼져 나가는 음파 고리 4겹(판정 원뿔과 같은 각)</li>
 * <li>heal_bell: 바닥·가슴 높이 금빛 고리가 반경까지 퍼짐</li>
 * <li>divine: 몸을 감싸는 금빛 육각 보호막</li>
 * <li>rewind: 되돌아간 자리에서 안쪽으로 모이는 보라 고리</li>
 * <li>grapple: 손에서 걸린 지점까지 뻗는 밧줄</li>
 * </ul>
 */
final class SkillFxExtra {
	private static final Identifier FROST_RING = tex("frost_ring");
	private static final Identifier RESPAWN_SHELL = tex("respawn_shell");
	private static final Identifier RESPAWN_WALL = tex("respawn_wall");
	private static final Identifier ROPE = tex("grapple_rope");
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final float TAU = (float) (Math.PI * 2);

	private SkillFxExtra() {
	}

	private static Identifier tex(String name) {
		return Mayhem.id("textures/fx/" + name + ".png");
	}

	private static RenderType additive(Identifier texture) {
		return RenderTypes.energySwirl(texture, 0F, 0F);
	}

	static void submit(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		switch (s.kind) {
			case "aim_ring" -> {
				// 조준 범위(SkillAimClient, 클라이언트 전용): 블리자드 테두리의 가는 선 하나만.
				// 넓은 안쪽 띠를 겹쳐 그리면 움직일 때 두 층이 번갈아 가려져 깨져 보였다(2026-12-13)
				float pulse = 0.85F + 0.15F * (float) Math.sin(s.time * 0.25F);
				collector.submitCustomGeometry(poseStack, additive(FROST_RING),
						(p, b) -> ring(p, b, Math.max(0F, s.radius - 0.35F), s.radius + 0.05F, 0.08F, 0.9F * pulse));
			}
			case RespawnGuard.SHELL -> {
				// 1인칭 본인은 화면 가장자리와 바닥 테두리로 안다
				if (!s.ownView) {
					float fade = fadeInOut(s, 3F, 30F) * (0.85F + 0.15F * (float) Math.sin(s.time * 0.3F));
					collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(RESPAWN_SHELL),
							(p, b) -> sphere(p, b, s.radius, 0.95F, s.time * 0.03F, fade));
				}
			}
			case RespawnGuard.ZONE -> {
				float fade = fadeInOut(s, 6F, 30F);
				collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(RESPAWN_WALL), 
						(p, b) -> cylinder(p, b, s.radius, 0.02F, 2.2F, s.time * 0.01F, fade));
			}
			case "grapple" -> {
				if (s.hasMouth) {
					Vec3 start = s.mouth;
					Vec3 end = start.lerp(Vec3.ZERO, Math.min(1F, s.time / 2F));
					collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ROPE),
							(p, b) -> rope(p, b, start, end, camera.pos.subtract(s.x, s.y, s.z)));
				}
			}
			default -> {
				if (SkillFxCosmic.submit(s, poseStack, collector, camera)
					|| SkillFxSpear.submit(s, poseStack, collector, camera)) {
					return;
				}
				if (s.kind.startsWith("icon:") && s.hasMouth) {
					headIcon(s, poseStack, collector, camera);
				}
			}
		}
	}

	/** kind "icon:<증강 아이콘 이름>": 따라가는 대상 머리 위에 증강 아이콘(textures/item/augment_icon)을 띄운다(전쟁의 북 적용 중 표시). */
	private static void headIcon(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		Identifier texture = Mayhem.id("textures/item/augment_icon/" + s.kind.substring(5) + ".png");
		float bob = (float) Math.sin(s.time * 0.15F) * 0.05F;
		poseStack.pushPose();
		poseStack.translate(0, s.ownerHeight + 0.75F + bob, 0);
		poseStack.rotate(camera.orientation);
		collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(texture), (p, b) -> {
			Vec3 n = new Vec3(0, 0, 1);
			float h = 0.3F;
			solid(p, b, new Vec3(-h, -h, 0), 0, 1, n);
			solid(p, b, new Vec3(h, -h, 0), 1, 1, n);
			solid(p, b, new Vec3(h, h, 0), 1, 0, n);
			solid(p, b, new Vec3(-h, h, 0), 0, 0, n);
		});
		poseStack.popPose();
	}

	// ---------------------------------------------------------------- 메테오

	// ---------------------------------------------------------------- 음파 폭발

	// ---------------------------------------------------------------- 공용 도형

	private static float fadeInOut(SkillFxRenderer.State s, float in, float out) {
		return Math.min(Math.min(1F, s.time / in), Math.max(0F, (s.lifetime - s.time) / out));
	}

	/** 수평 고리(양면). v: 0 안쪽 → 1 바깥. */
	private static void ring(PoseStack.Pose pose, VertexConsumer buffer, float inner, float outer, float y, float bright) {
		if (bright <= 0.01F || outer <= 0.01F) {
			return;
		}
		int segments = 112;
		for (int i = 0; i < segments; i++) {
			float a0 = i * TAU / segments;
			float a1 = (i + 1) * TAU / segments;
			float f0 = i / (float) segments;
			float f1 = (i + 1) / (float) segments;
			float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
			vertex(pose, buffer, c0 * inner, y, s0 * inner, f0, 0, bright, 0, 1, 0);
			vertex(pose, buffer, c1 * inner, y, s1 * inner, f1, 0, bright, 0, 1, 0);
			vertex(pose, buffer, c1 * outer, y, s1 * outer, f1, 1, bright, 0, 1, 0);
			vertex(pose, buffer, c0 * outer, y, s0 * outer, f0, 1, bright, 0, 1, 0);
			vertex(pose, buffer, c0 * outer, y, s0 * outer, f0, 1, bright, 0, -1, 0);
			vertex(pose, buffer, c1 * outer, y, s1 * outer, f1, 1, bright, 0, -1, 0);
			vertex(pose, buffer, c1 * inner, y, s1 * inner, f1, 0, bright, 0, -1, 0);
			vertex(pose, buffer, c0 * inner, y, s0 * inner, f0, 0, bright, 0, -1, 0);
		}
	}

	/** 세로 원통 벽(양면): y0~y1, 텍스처 세로 = 높이(가운데가 밝은 띠 텍스처라 위아래가 흐려진다). */
	private static void cylinder(PoseStack.Pose pose, VertexConsumer buffer, float radius, float y0, float y1, float spin, float bright) {
		if (bright <= 0.01F) {
			return;
		}
		int segments = 96;
		for (int i = 0; i < segments; i++) {
			float a0 = i * TAU / segments + spin;
			float a1 = (i + 1) * TAU / segments + spin;
			float u0 = i / (float) segments;
			float u1 = (i + 1) / (float) segments;
			float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
			vertex(pose, buffer, c0 * radius, y0, s0 * radius, u0, 0, bright, c0, 0, s0);
			vertex(pose, buffer, c1 * radius, y0, s1 * radius, u1, 0, bright, c1, 0, s1);
			vertex(pose, buffer, c1 * radius, y1, s1 * radius, u1, 1, bright, c1, 0, s1);
			vertex(pose, buffer, c0 * radius, y1, s0 * radius, u0, 1, bright, c0, 0, s0);
			vertex(pose, buffer, c0 * radius, y1, s0 * radius, u0, 1, bright, -c0, 0, -s0);
			vertex(pose, buffer, c1 * radius, y1, s1 * radius, u1, 1, bright, -c1, 0, -s1);
			vertex(pose, buffer, c1 * radius, y0, s1 * radius, u1, 0, bright, -c1, 0, -s1);
			vertex(pose, buffer, c0 * radius, y0, s0 * radius, u0, 0, bright, -c0, 0, -s0);
		}
	}

	/** 구(바깥면만): 중심 높이 cy, 둘레 방향 회전 spin. */
	private static void sphere(PoseStack.Pose pose, VertexConsumer buffer, float radius, float cy, float spin, float bright) {
		if (bright <= 0.01F) {
			return;
		}
		int around = 32;
		int rows = 16;
		for (int j = 0; j < rows; j++) {
			float p0 = (float) Math.PI * j / rows;
			float p1 = (float) Math.PI * (j + 1) / rows;
			for (int i = 0; i < around; i++) {
				float a0 = i * TAU / around + spin;
				float a1 = (i + 1) * TAU / around + spin;
				float u0 = i / (float) around;
				float u1 = (i + 1) / (float) around;
				spherePoint(pose, buffer, radius, cy, p0, a0, u0, j / (float) rows, bright);
				spherePoint(pose, buffer, radius, cy, p0, a1, u1, j / (float) rows, bright);
				spherePoint(pose, buffer, radius, cy, p1, a1, u1, (j + 1) / (float) rows, bright);
				spherePoint(pose, buffer, radius, cy, p1, a0, u0, (j + 1) / (float) rows, bright);
			}
		}
	}

	private static void spherePoint(PoseStack.Pose pose, VertexConsumer buffer, float radius, float cy, float polar, float angle,
			float u, float v, float bright) {
		float sin = (float) Math.sin(polar);
		float nx = (float) Math.cos(angle) * sin;
		float ny = (float) Math.cos(polar);
		float nz = (float) Math.sin(angle) * sin;
		vertex(pose, buffer, nx * radius, cy + ny * radius, nz * radius, u, v, bright, nx, ny, nz);
	}

	/** 카메라를 향해 눕힌 밧줄 띠(불투명 컷아웃). */
	private static void rope(PoseStack.Pose pose, VertexConsumer buffer, Vec3 start, Vec3 end, Vec3 camera) {
		Vec3 dir = end.subtract(start);
		double length = dir.length();
		if (length < 0.05) {
			return;
		}
		Vec3 mid = start.add(end).scale(0.5);
		Vec3 side = dir.cross(camera.subtract(mid));
		if (side.lengthSqr() < 1e-6) {
			return;
		}
		side = side.normalize().scale(0.06);
		float v = (float) (length * 2);
		Vec3 n = camera.subtract(mid).normalize();
		solid(pose, buffer, start.subtract(side), 0, 0, n);
		solid(pose, buffer, start.add(side), 1, 0, n);
		solid(pose, buffer, end.add(side), 1, v, n);
		solid(pose, buffer, end.subtract(side), 0, v, n);
		solid(pose, buffer, end.subtract(side), 0, v, n.scale(-1));
		solid(pose, buffer, end.add(side), 1, v, n.scale(-1));
		solid(pose, buffer, start.add(side), 1, 0, n.scale(-1));
		solid(pose, buffer, start.subtract(side), 0, 0, n.scale(-1));
	}

	private static void solid(PoseStack.Pose pose, VertexConsumer buffer, Vec3 p, float u, float v, Vec3 n) {
		buffer.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(255, 255, 255, 255).setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Vec3 p, float u, float v, float bright, Vec3 n) {
		vertex(pose, buffer, (float) p.x, (float) p.y, (float) p.z, u, v, bright, (float) n.x, (float) n.y, (float) n.z);
	}

	/** 가산 혼합: 색·알파 모두 밝기. */
	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float u, float v, float bright,
			float nx, float ny, float nz) {
		int c = (int) (255 * Math.clamp(bright, 0F, 1F));
		buffer.addVertex(pose, x, y, z).setColor(c, c, c, c).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT)
				.setNormal(pose, nx, ny, nz);
	}
}
