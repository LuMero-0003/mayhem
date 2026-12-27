package com.mayhem.client.fx;

import com.mayhem.Mayhem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 보스전 이펙트(2026-12-26):
 * <ul>
 * <li>{@code boss_phase}: 비취빛 고리 셋이 밀쳐내는 범위까지 퍼지고 겉돌이 사방으로 튄다. 무적인 동안(수명) 보호막이 몸을 감싸다 끝날 때 터진다.</li>
 * <li>{@code boss_phase_void}: 같은 것의 보랏빛. 흑요석과 자수정이 튀고, 머리가 갈라지는 순간 한 번 더 번쩍인다.</li>
 * <li>{@code pillar_break}: 부딪힌 높이에서 번쩍이고, 기둥에서 떨어진 돌덩이가 쏟아져 바닥에 구른다.</li>
 * </ul>
 */
final class SkillFxRaid {
	private static final Identifier RING = Mayhem.id("textures/fx/sonic_ring.png");
	private static final Identifier SHELL = Mayhem.id("textures/fx/divine_shell.png");
	private static final Identifier GLOW = Mayhem.id("textures/fx/fx_glow.png");
	private static final Identifier DUST = Mayhem.id("textures/fx/dust_wall.png");
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final float TAU = (float) (Math.PI * 2);
	private static final Vec3 UP = new Vec3(0, 1, 0);
	private static final float[] JADE = {0.4F, 1F, 0.7F};
	private static final float[] VIOLET = {0.72F, 0.28F, 1F};
	/** 하늘로 쳐든 머리의 높이 */
	private static final float RAISED_HEAD = 10;
	private static final float[] SPARK = {1F, 0.8F, 0.5F};
	private static final float[] PLAIN = {1F, 1F, 1F};
	/** 보호막: 가운데 높이와 반지름(거인의 키 약 12칸) */
	private static final float SHELL_HEIGHT = 6;
	private static final float SHELL_RADIUS = 8;

	private SkillFxRaid() {
	}

	private static Identifier block(String name) {
		return Identifier.withDefaultNamespace("textures/block/" + name + ".png");
	}

	static void submit(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		if (s.kind.startsWith("boss_phase")) {
			phase(s, poseStack, collector, camera);
		} else {
			pillar(s, poseStack, collector, camera);
		}
	}

	private static void phase(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		boolean dragon = s.kind.equals("boss_phase_void");
		float[] tint = dragon ? VIOLET : JADE;
		collector.submitCustomGeometry(poseStack, RenderTypes.energySwirl(RING, 0, 0), (pose, buffer) -> {
			for (int i = 0; i < 3; i++) {
				float t = s.time - i * 4;
				float fade = Math.min(1F, 1 - (t - 6) / 10);
				if (t > 0 && fade > 0) {
					float r = s.radius * easeOut(t / 9) * (1 - i * 0.12F);
					// 구덩이 턱에 묻히지 않게 몸 높이에서 퍼진다
					ring(pose, buffer, r, 2 + i * 3, 3.4F - i * 0.6F, 0.85F * fade, tint);
				}
			}
		});
		dust(s, poseStack, collector, 0, s.radius, 3.2F);
		float end = s.lifetime - 5;
		float grow = easeOut(s.time / 5);
		float burst = Math.max(0, (s.time - end) / 5);
		float bright = (0.42F + 0.08F * (float) Math.sin(s.time * 0.5F)) * grow * (1 - burst) + 0.5F * burst * (1 - burst);
		// 갈라지는 머리를 가리지 않게 일찍 걷힌다
		float shine = dragon ? bright * Math.clamp((14 - s.time) / 6, 0F, 1F) : bright;
		if (shine > 0.01F) {
			collector.submitCustomGeometry(poseStack, RenderTypes.energySwirl(SHELL, 0, 0),
					(pose, buffer) -> shell(pose, buffer, SHELL_RADIUS * (0.4F + 0.6F * grow + 0.5F * burst), s.time * 0.02F, shine, tint));
		}
		glow(s, poseStack, collector, camera, SHELL_HEIGHT, 13, 7, tint, s.time);
		if (dragon) {
			glow(s, poseStack, collector, camera, RAISED_HEAD, 12, 9, tint, s.time - com.mayhem.raid.boss.DragonRig.SPLIT_AT);
			chunks(s, poseStack, collector, "obsidian", 22, 1, SHELL_HEIGHT, 2.5F, 0, 0.55F, 0.35F);
			chunks(s, poseStack, collector, "crying_obsidian", 12, 2, SHELL_HEIGHT, 2.5F, 0, 0.5F, 0.3F);
			chunks(s, poseStack, collector, "amethyst_block", 14, 3, SHELL_HEIGHT, 2.5F, 0, 0.6F, 0.25F);
			return;
		}
		chunks(s, poseStack, collector, "sandstone_top", 26, 1, SHELL_HEIGHT, 2.5F, 0, 0.55F, 0.35F);
		chunks(s, poseStack, collector, "deepslate", 18, 2, SHELL_HEIGHT, 2.5F, 0, 0.5F, 0.3F);
	}

	private static void pillar(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		glow(s, poseStack, collector, camera, 5, 9, 6, SPARK, s.time);
		dust(s, poseStack, collector, 0, s.radius, 2.4F);
		chunks(s, poseStack, collector, "polished_diorite", 24, 1, 5, 2.6F, 0, 0.3F, 0.45F);
		chunks(s, poseStack, collector, "polished_andesite", 24, 2, 5, 2.6F, 0, 0.3F, 0.4F);
	}

	/** 납작한 고리와 그 위로 선 낮은 벽: 땅에서도 위에서도 보인다 */
	private static void ring(PoseStack.Pose pose, VertexConsumer buffer, float r, float y, float width, float b, float[] tint) {
		int n = 96;
		for (int i = 0; i < n; i++) {
			Vec3 a = around(i, n);
			Vec3 c = around(i + 1, n);
			float u0 = i % 8 / 8F;
			float u1 = u0 + 1 / 8F;
			float in = Math.max(0, r - width);
			face(pose, buffer, a.scale(in).add(0, y, 0), c.scale(in).add(0, y, 0), c.scale(r).add(0, y, 0), a.scale(r).add(0, y, 0),
					u0, u1, 0, 1, tint, b);
			face(pose, buffer, a.scale(r).add(0, y + width, 0), c.scale(r).add(0, y + width, 0), c.scale(r).add(0, y, 0), a.scale(r).add(0, y, 0), u0, u1, 0, 1, tint, b * 0.8F);
		}
	}

	static void dust(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, float y, float radius, float height) {
		float fade = s.time < 6 ? 1 : 1 - (s.time - 6) / 14;
		if (fade <= 0.01F) {
			return;
		}
		float r = radius * easeOut(s.time / 9);
		float h = height * easeOut(s.time / 6);
		collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(DUST), (pose, buffer) -> {
			int n = 72;
			for (int i = 0; i < n; i++) {
				Vec3 a = around(i, n).scale(r).add(0, y, 0);
				Vec3 c = around(i + 1, n).scale(r).add(0, y, 0);
				Vec3 normal = UP;
				float u0 = i / (float) n;
				float u1 = (i + 1) / (float) n;
				for (boolean back : new boolean[] {false, true}) {
					Vec3 p = back ? c : a;
					Vec3 q = back ? a : c;
					float up = back ? u1 : u0;
					float uq = back ? u0 : u1;
					vertex(pose, buffer, p, up, 1, PLAIN, 1, fade, FULL_BRIGHT, normal);
					vertex(pose, buffer, q, uq, 1, PLAIN, 1, fade, FULL_BRIGHT, normal);
					vertex(pose, buffer, q.add(0, h, 0), uq, 0, PLAIN, 1, fade, FULL_BRIGHT, normal);
					vertex(pose, buffer, p.add(0, h, 0), up, 0, PLAIN, 1, fade, FULL_BRIGHT, normal);
				}
			}
		});
	}

	private static void shell(PoseStack.Pose pose, VertexConsumer buffer, float r, float spin, float b, float[] tint) {
		int lon = 48;
		int lat = 16;
		for (int j = 0; j < lat; j++) {
			for (int i = 0; i < lon; i++) {
				face(pose, buffer, onShell(i, j, lon, lat, r, spin), onShell(i + 1, j, lon, lat, r, spin), onShell(i + 1, j + 1, lon, lat, r, spin),
						onShell(i, j + 1, lon, lat, r, spin), i % 24 / 24F, (i % 24 + 1) / 24F, j / (float) lat, (j + 1) / (float) lat, tint, b);
			}
		}
	}

	private static Vec3 onShell(int i, int j, int lon, int lat, float r, float spin) {
		double pitch = Math.PI * j / lat;
		double yaw = TAU * i / lon + spin;
		return new Vec3(Math.cos(yaw) * Math.sin(pitch) * r, SHELL_HEIGHT + Math.cos(pitch) * r, Math.sin(yaw) * Math.sin(pitch) * r);
	}

	/** 카메라를 향한 번쩍임 */
	private static void glow(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera, float y,
			float size, float ticks, float[] tint, float time) {
		float b = 0.8F * (1 - time / ticks);
		if (time < 0 || b <= 0.01F) {
			return;
		}
		poseStack.pushPose();
		poseStack.translate(0, y, 0);
		poseStack.rotate(camera.orientation);
		float r = size * (0.5F + 0.5F * easeOut(time / 3));
		collector.submitCustomGeometry(poseStack, RenderTypes.energySwirl(GLOW, 0, 0), (pose, buffer) -> {
			// 같은 자리에 양면을 겹치면 절반이 점무늬로 깨진다
			vertex(pose, buffer, new Vec3(-r, -r, 0), 0, 1, tint, b, b, FULL_BRIGHT, UP);
			vertex(pose, buffer, new Vec3(r, -r, 0), 1, 1, tint, b, b, FULL_BRIGHT, UP);
			vertex(pose, buffer, new Vec3(r, r, 0), 1, 0, tint, b, b, FULL_BRIGHT, UP);
			vertex(pose, buffer, new Vec3(-r, r, 0), 0, 0, tint, b, b, FULL_BRIGHT, UP);
		});
		poseStack.popPose();
	}

	/** 사방으로 튀어 바닥(y = floor)에서 멈추고 작아지며 사라지는 돌덩이 */
	private static void chunks(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, String texture, int count, int salt,
			float from, float spread, float floor, float speed, float size) {
		int light = light(s);
		collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(block(texture)), (pose, buffer) -> {
			RandomSource random = RandomSource.create(s.seed * 31L + salt);
			for (int i = 0; i < count; i++) {
				Vec3 out = around(i + random.nextFloat(), count);
				float half = size * (0.5F + random.nextFloat());
				double y = from + (random.nextFloat() * 2 - 1) * 4;
				double rise = 0.15 + random.nextFloat() * 0.45;
				double push = speed * (0.5 + random.nextFloat());
				Vector3f axis = new Vector3f(random.nextFloat() - 0.5F, random.nextFloat() - 0.5F, random.nextFloat() - 0.5F).normalize();
				float turn = 0.2F + random.nextFloat() * 0.3F;
				double drop = y - floor - half;
				// 바닥에 닿는 때: y + rise·t − 0.03·t² = floor + half
				double landed = (rise + Math.sqrt(rise * rise + 0.12 * Math.max(0, drop))) / 0.06;
				double t = Math.min(s.time, landed);
				Vec3 at = out.scale(spread + push * t).add(0, y + rise * t - 0.03 * t * t, 0);
				float shrink = Math.clamp((s.lifetime - s.time) / 8, 0F, 1F);
				cube(pose, buffer, at, new Quaternionf().rotateAxis((float) (turn * t), axis), half * shrink, light);
			}
		});
	}

	/** 이펙트의 원점은 기둥 속일 수 있으므로 둘레에서 가장 밝은 빛을 쓴다 */
	static int light(SkillFxRenderer.State s) {
		Level level = Minecraft.getInstance().level;
		int sky = 0;
		int block = 0;
		for (Direction side : Direction.Plane.HORIZONTAL) {
			BlockPos pos = BlockPos.containing(s.x, s.y + 4, s.z).relative(side, 5);
			sky = Math.max(sky, level.getBrightness(LightLayer.SKY, pos));
			block = Math.max(block, level.getBrightness(LightLayer.BLOCK, pos));
		}
		return LightCoordsUtil.pack(block, sky);
	}

	static void cube(PoseStack.Pose pose, VertexConsumer buffer, Vec3 at, Quaternionf turn, float half, int light) {
		Vec3[] axes = new Vec3[3];
		for (int i = 0; i < 3; i++) {
			axes[i] = new Vec3(turn.transform(new Vector3f(i == 0 ? 1 : 0, i == 1 ? 1 : 0, i == 2 ? 1 : 0)));
		}
		for (int axis = 0; axis < 3; axis++) {
			for (int sign = -1; sign <= 1; sign += 2) {
				Vec3 n = axes[axis].scale(sign);
				Vec3 u = axes[(axis + 1) % 3].scale(half);
				Vec3 v = axes[(axis + 2) % 3].scale(half * sign);
				Vec3 c = at.add(n.scale(half));
				vertex(pose, buffer, c.subtract(u).subtract(v), 0, 0, PLAIN, 1, 1, light, n);
				vertex(pose, buffer, c.add(u).subtract(v), 1, 0, PLAIN, 1, 1, light, n);
				vertex(pose, buffer, c.add(u).add(v), 1, 1, PLAIN, 1, 1, light, n);
				vertex(pose, buffer, c.subtract(u).add(v), 0, 1, PLAIN, 1, 1, light, n);
			}
		}
	}

	private static Vec3 around(float i, int n) {
		return new Vec3(Math.cos(TAU * i / n), 0, Math.sin(TAU * i / n));
	}

	static float easeOut(float x) {
		float k = 1 - Math.clamp(x, 0F, 1F);
		return 1 - k * k * k;
	}

	/** 가산 혼합 양면 사각형: a·b는 v0, c·d는 v1 */
	private static void face(PoseStack.Pose pose, VertexConsumer buffer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u0, float u1, float v0, float v1,
			float[] tint, float bright) {
		vertex(pose, buffer, a, u0, v0, tint, bright, bright, FULL_BRIGHT, UP);
		vertex(pose, buffer, b, u1, v0, tint, bright, bright, FULL_BRIGHT, UP);
		vertex(pose, buffer, c, u1, v1, tint, bright, bright, FULL_BRIGHT, UP);
		vertex(pose, buffer, d, u0, v1, tint, bright, bright, FULL_BRIGHT, UP);
		vertex(pose, buffer, d, u0, v1, tint, bright, bright, FULL_BRIGHT, UP);
		vertex(pose, buffer, c, u1, v1, tint, bright, bright, FULL_BRIGHT, UP);
		vertex(pose, buffer, b, u1, v0, tint, bright, bright, FULL_BRIGHT, UP);
		vertex(pose, buffer, a, u0, v0, tint, bright, bright, FULL_BRIGHT, UP);
	}

	static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Vec3 p, float u, float v, float[] tint, float bright, float alpha,
			int light, Vec3 n) {
		buffer.addVertex(pose, (float) p.x, (float) p.y, (float) p.z)
				.setColor(Math.clamp(tint[0] * bright, 0F, 1F), Math.clamp(tint[1] * bright, 0F, 1F), Math.clamp(tint[2] * bright, 0F, 1F),
						Math.clamp(alpha, 0F, 1F))
				.setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
	}
}
