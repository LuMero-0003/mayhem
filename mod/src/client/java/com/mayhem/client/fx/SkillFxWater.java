package com.mayhem.client.fx;

import com.mayhem.Mayhem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Arrays;
import java.util.Comparator;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 하이드로맨서 스킬(combat/Hydromancer): 폭풍우·소용돌이·물 폭탄·물대포. 크기 = 맞는 범위.
 * 밝은 바닥에서도 보이게 알파 혼합으로, 카메라를 향한 면만 그린다. 텍스처: {@code mod/tools/gen_fx_textures_i.py}.
 */
final class SkillFxWater {
	private static final Identifier RAIN = tex("rain_sheet");
	private static final Identifier POOL = tex("water_pool");
	private static final Identifier PUFF = tex("water_puff");
	private static final Identifier VORTEX = tex("water_vortex");
	private static final Identifier THREAD = tex("water_thread");
	private static final Identifier FOAM = tex("water_foam");
	private static final Identifier STREAM = tex("water_stream");
	private static final Identifier DROP = tex("water_drop");
	private static final Identifier ORB = tex("water_ball");
	private static final Identifier RIPPLE = tex("water_ripple");
	private static final Identifier SPLAT = tex("water_splat");
	private static final float TAU = (float) (Math.PI * 2);
	private static final float[] WHITE = {1, 1, 1};
	private static final float[] MIST = {0.86F, 0.95F, 1};
	/** 구름 높이 */
	static final float SKY = 7;
	/** 폭풍우의 낙뢰 간격(Hydromancer.BOLT_PERIOD): 그때 구름 속이 밝아진다 */
	private static final int BOLT = com.mayhem.combat.Hydromancer.BOLT_PERIOD;
	private static final float RIM = 0.88F;
	private static final float GRAVITY = 0.032F;

	/** 면 위의 한 점: x, y, z, u, v, 투명도 */
	@FunctionalInterface
	private interface Shape {
		float[] at(float u, float t);
	}

	/** 카메라 자리와 화면의 오른쪽·위(이펙트 기준) */
	private record View(Vec3 eye, Vector3f right, Vector3f up) {
	}

	private record Puff(float x, float y, float z, float size, float turn, float alpha) {
	}

	private SkillFxWater() {
	}

	private static Identifier tex(String name) {
		return Mayhem.id("textures/fx/" + name + ".png");
	}

	private static RenderType blend(Identifier texture) {
		return RenderTypes.entityTranslucentEmissive(texture);
	}

	static void submit(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		View view = new View(camera.pos.subtract(s.x, s.y, s.z), camera.orientation.transform(new Vector3f(1, 0, 0)), camera.orientation.transform(new Vector3f(0, 1, 0)));
		switch (s.kind) {
			case "rainstorm" -> rainstorm(s, poseStack, collector, view);
			case "whirlpool" -> whirlpool(s, poseStack, collector, view);
			case "water_orb" -> orb(s, poseStack, collector, view);
			case "water_burst" -> burst(s, poseStack, collector, view);
			default -> jet(s, poseStack, collector, view);
		}
	}

	// ---- 폭풍우 ----

	private static void rainstorm(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, View view) {
		float fade = Math.clamp((s.lifetime - s.time) / 8, 0F, 1F);
		float gather = easeOut(s.time / 9);
		float fall = Math.clamp((s.time - 3) / 5, 0F, 1F) * fade;
		float r = s.radius;
		collector.submitCustomGeometry(poseStack, blend(POOL), (p, b) -> grid(p, b, view.eye, 64, 5, WHITE, (u, t) -> {
			float a = u * TAU;
			float x = (float) Math.cos(a) * t * r;
			float z = (float) Math.sin(a) * t * r;
			return new float[] {x, 0.05F, z, x * 0.16F + s.time * 0.004F, z * 0.16F + s.time * 0.003F, 0.55F * fall * Math.clamp((1 - t) * 6, 0F, 1F)};
		}));
		collector.submitCustomGeometry(poseStack, blend(FOAM), (p, b) -> grid(p, b, view.eye, 96, 1, WHITE,
				(u, t) -> round(u, r - 0.55F + 0.55F * t, 0.07F, u * 8, t * 0.95F, 0.95F * fall)));
		collector.submitCustomGeometry(poseStack, blend(RIPPLE), (p, b) -> {
			for (int i = 0; i < 46; i++) {
				float clock = s.time / 9 + hash(i, 1);
				int turn = (int) clock;
				float age = clock - turn;
				float far = (float) Math.sqrt(hash(i, turn * 3 + 2)) * r * 0.93F;
				float a = hash(i, turn * 3 + 3) * TAU;
				decal(p, b, view.eye, (float) Math.cos(a) * far, 0.08F, (float) Math.sin(a) * far, 0.12F + 0.55F * age, 0, (1 - age) * 0.9F * fall);
			}
		});
		collector.submitCustomGeometry(poseStack, blend(DROP), (p, b) -> {
			// 빗방울이 튀어 오른다
			for (int i = 0; i < 46; i++) {
				float clock = s.time / 9 + hash(i, 1);
				int turn = (int) clock;
				float t = (clock - turn) * 9;
				float far = (float) Math.sqrt(hash(i, turn * 3 + 2)) * r * 0.93F;
				float a = hash(i, turn * 3 + 3) * TAU;
				for (int k = 0; k < 2; k++) {
					float dir = hash(i * 2 + k, turn + 7) * TAU;
					float vx = (float) Math.cos(dir) * 0.045F;
					float vz = (float) Math.sin(dir) * 0.045F;
					float vy = 0.13F + 0.06F * hash(i * 2 + k, turn + 9);
					float y = 0.08F + vy * t - GRAVITY * 0.7F * t * t;
					if (y > 0.05F) {
						drop(p, b, view, (float) Math.cos(a) * far + vx * t, y, (float) Math.sin(a) * far + vz * t, vx, vy - GRAVITY * 1.4F * t, vz, 0.055F, 1.3F, fall);
					}
				}
			}
		});
		collector.submitCustomGeometry(poseStack, blend(RAIN), (p, b) -> {
			for (int i = 0; i < 4; i++) {
				float at = r * (0.97F - i * 0.25F);
				float shift = i * 0.37F;
				float flow = s.time * (0.13F + i * 0.012F) + i * 0.4F;
				float alpha = (0.85F - i * 0.08F) * fall;
				grid(p, b, view.eye, 40, 2, WHITE, (u, t) -> round(u, at * (1 + 0.05F * t), SKY * t, u * 4 + shift, flow + t * 1.1F, alpha * Math.clamp((1.02F - t) * 5, 0F, 1F)));
			}
		});
		collector.submitCustomGeometry(poseStack, blend(PUFF), (p, b) -> {
			Puff[] fog = new Puff[16];
			for (int i = 0; i < fog.length; i++) {
				float a = (i + hash(i, 21)) / fog.length * TAU + s.time * 0.008F;
				float far = r * (0.55F + 0.42F * hash(i, 22));
				fog[i] = new Puff((float) Math.cos(a) * far, 0.35F + 0.25F * hash(i, 23), (float) Math.sin(a) * far, 0.9F + 0.6F * hash(i, 24), hash(i, 25) * TAU + s.time * 0.01F, 0.2F * fall);
			}
			puffs(p, b, view, fog, MIST);
			// 낙뢰가 치는 순간 구름 속이 밝아졌다 어두워진다
			float since = s.time % BOLT;
			float glow = s.time < 3 ? 0 : (float) Math.exp(-since / 3.5F);
			Puff[] cloud = new Puff[54];
			for (int i = 0; i < cloud.length; i++) {
				float a = hash(i, 11) * TAU + s.time * 0.006F * (1 + hash(i, 12));
				float part = (float) Math.sqrt((i + 0.5F) / cloud.length);
				float far = r * (1.02F * part + (1 - gather) * 0.9F);
				cloud[i] = new Puff((float) Math.cos(a) * far, SKY + 0.2F + (1 - part * part) * 1.5F * hash(i, 13) + 0.12F * (float) Math.sin(s.time * 0.07F + i), (float) Math.sin(a) * far,
						(1.25F + 0.9F * hash(i, 14)) * (0.5F + 0.5F * gather), hash(i, 15) * 0.9F - 0.45F, 0.93F * gather * fade);
			}
			puffs(p, b, view, cloud, new float[] {0.40F + 0.5F * glow, 0.45F + 0.47F * glow, 0.56F + 0.44F * glow});
		});
	}

	// ---- 소용돌이 ----

	/** 깔때기 수면의 높이. part = 가운데 0 ~ 둘레 1 */
	private static float bowl(float part, float angle, float time, float grow) {
		float wave = 0.07F * (float) Math.sin(angle * 5 + time * 0.55F) * part;
		return 0.08F + grow * (part < RIM ? 0.95F * (float) Math.pow(part / RIM, 2.3) + wave : (0.95F + wave) * (1 - (float) Math.pow((part - RIM) / (1 - RIM), 1.6)));
	}

	private static void whirlpool(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, View view) {
		float fade = Math.clamp((s.lifetime - s.time) / 8, 0F, 1F);
		float grow = easeOut(s.time / 7) * (0.3F + 0.7F * fade);
		float wide = s.radius * easeOut(s.time / 6);
		// 끌려가는 쪽으로 돈다(Hydromancer.whirl)
		float spin = -s.time * 0.21F;
		collector.submitCustomGeometry(poseStack, blend(VORTEX), (p, b) -> grid(p, b, view.eye, 96, 14, WHITE, (u, t) -> surface(u, t, wide, 0, spin, s.time, grow, 0.96F * fade)));
		collector.submitCustomGeometry(poseStack, blend(THREAD), (p, b) -> {
			grid(p, b, view.eye, 96, 10, WHITE, (u, t) -> surface(u, t * 0.95F, wide, 0.05F, spin * 1.7F, s.time, grow, fade));
			grid(p, b, view.eye, 96, 10, WHITE, (u, t) -> surface(u, t * 0.8F, wide, 0.16F, spin * 2.4F + 1, s.time, grow, 0.7F * fade));
		});
		collector.submitCustomGeometry(poseStack, blend(FOAM), (p, b) -> {
			// 둘레에서 바깥으로 말려 넘어가는 물마루
			grid(p, b, view.eye, 96, 5, WHITE, (u, t) -> {
				float a = u * TAU;
				float lift = bowl(RIM, a, s.time, grow) + 0.42F * grow * (float) Math.sin(t * 2.4F) * (0.7F + 0.3F * (float) Math.sin(a * 7 + s.time * 0.4F));
				return round(u, wide * (RIM - 0.10F + 0.2F * t), lift, u * 8 + s.time * 0.06F, t * 0.97F, fade);
			});
		});
		collector.submitCustomGeometry(poseStack, blend(STREAM), (p, b) -> {
			spout(p, b, view.eye, s.time, 0.62F, grow, 0.72F * fade);
			spout(p, b, view.eye, s.time, 0.36F, grow, 0.95F * fade);
		});
		collector.submitCustomGeometry(poseStack, blend(DROP), (p, b) -> {
			for (int i = 0; i < 70; i++) {
				float age = (s.time / (22 + 10 * hash(i, 31)) + hash(i, 32)) % 1;
				float part = (float) Math.pow(1 - age, 0.8) * 0.93F + 0.05F;
				float a = hash(i, 33) * TAU - s.time * 0.1F - age * age * 7;
				float up = (float) Math.pow(age, 5) * 3 + 0.15F + 0.45F * hash(i, 34) * (float) Math.sin(age * Math.PI);
				float x = (float) Math.cos(a);
				float z = (float) Math.sin(a);
				drop(p, b, view, x * part * wide, bowl(part, a, s.time, grow) + up, z * part * wide, z - x * 0.4F, 0.15F + age * age * 1.4F, -x - z * 0.4F, 0.07F + 0.05F * hash(i, 35), 2.1F, Math.min(1, Math.min(age, 1 - age) * 8) * fade);
			}
		});
		collector.submitCustomGeometry(poseStack, blend(PUFF), (p, b) -> {
			Puff[] fog = new Puff[22];
			for (int i = 0; i < fog.length; i++) {
				float a = (i + hash(i, 41)) / fog.length * TAU - s.time * 0.09F;
				float far = i < 16 ? wide * 0.93F : 0.5F + 0.3F * hash(i, 42);
				float y = i < 16 ? 0.9F * grow : (2.9F + 0.5F * hash(i, 43)) * grow;
				fog[i] = new Puff((float) Math.cos(a) * far, y, (float) Math.sin(a) * far, 0.5F + 0.3F * hash(i, 44), a, (i < 16 ? 0.26F : 0.4F) * fade);
			}
			puffs(p, b, view, fog, MIST);
		});
	}

	private static float[] surface(float u, float part, float wide, float above, float spin, float time, float grow, float alpha) {
		float a = u * TAU;
		return new float[] {(float) Math.cos(a) * part * wide, bowl(part, a, time, grow) + above, (float) Math.sin(a) * part * wide,
				0.5F + (float) Math.cos(a - spin) * part * 0.5F, 0.5F + (float) Math.sin(a - spin) * part * 0.5F, alpha};
	}

	/** 가운데에서 휘청이며 솟는 용오름: 위로 갈수록 벌어진다 */
	private static void spout(PoseStack.Pose pose, VertexConsumer buffer, Vec3 eye, float time, float width, float grow, float alpha) {
		grid(pose, buffer, eye, 28, 12, WHITE, (u, t) -> {
			float a = u * TAU - time * 0.3F - t * 2.2F;
			float r = width * (0.85F - 0.75F * t + 1.7F * t * t) * (1 + 0.08F * (float) Math.sin(t * 14 - time * 0.9F));
			float lean = 0.32F * t;
			return new float[] {(float) (Math.cos(a) * r + Math.cos(t * 3 - time * 0.23F) * lean), 0.05F + 3.3F * t * grow, (float) (Math.sin(a) * r + Math.sin(t * 3 - time * 0.23F) * lean),
					u * 2, t * 1.1F + time * 0.07F, alpha * Math.clamp((1 - t) * 4, 0F, 1F)};
		});
	}

	// ---- 물 폭탄 ----

	/** 날아가는 물 덩어리: 출렁이는 물 공과 떨어져 나오는 방울 */
	private static void orb(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, View view) {
		if (!s.hasMouth) {
			return;
		}
		float swell = 0.1F * (float) Math.sin(s.time * 1.1F);
		collector.submitCustomGeometry(poseStack, blend(ORB), (p, b) -> sprite(p, b, view, 0, 0.12F, 0, s.radius * (1 + swell), s.radius * (1 - swell), 0, 1, WHITE));
		collector.submitCustomGeometry(poseStack, blend(DROP), (p, b) -> {
			for (int i = 0; i < 9; i++) {
				float a = i * 2.4F + s.time * 0.5F;
				float tilt = hash(i, 51) * 2 - 1;
				float far = s.radius * (1.1F + 0.25F * (float) Math.sin(s.time * 0.8F + i * 2));
				float flat = (float) Math.sqrt(1 - tilt * tilt) * far;
				drop(p, b, view, (float) Math.cos(a) * flat, 0.12F + tilt * far, (float) Math.sin(a) * flat, -(float) Math.sin(a), 0.2F, (float) Math.cos(a), 0.06F, 1.5F, 0.95F);
			}
		});
	}

	private static void burst(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, View view) {
		float life = Math.clamp(s.time / s.lifetime, 0F, 1F);
		float out = s.radius * easeOut(s.time / 7);
		float gone = Math.clamp((1 - life) * 3, 0F, 1F);
		float rise = (float) Math.sin(Math.PI * Math.min(1, 0.12F + life * 1.05F));
		collector.submitCustomGeometry(poseStack, blend(SPLAT), (p, b) -> decal(p, b, view.eye, 0, 0.05F, 0, s.radius * 1.04F * easeOut(s.time / 4), s.seed, 0.9F * Math.min(1, gone * 1.4F)));
		collector.submitCustomGeometry(poseStack, blend(FOAM), (p, b) -> {
			grid(p, b, view.eye, 72, 1, WHITE, (u, t) -> round(u, out - 0.7F * (1 - t) * easeOut(s.time / 7), 0.09F, u * 6, t * 0.96F, gone));
			// 바깥으로 휘며 벌어지는 물 왕관: 끝이 들쭉날쭉하다
			for (int k = 0; k < 2; k++) {
				float low = out * (0.62F - 0.3F * k);
				float high = (1.7F + 0.7F * k) * rise;
				int salt = s.seed + k * 57;
				grid(p, b, view.eye, 72, 6, WHITE, (u, t) -> {
					float spike = 0.62F + 0.38F * jag(u, 18, salt) + 0.18F * jag(u, 36, salt + 5);
					return round(u, low + t * t * out * 0.42F, high * spike * (t - 0.28F * t * t * t), u * 5 + 0.3F, t * 0.96F, gone);
				});
			}
		});
		collector.submitCustomGeometry(poseStack, blend(STREAM), (p, b) -> grid(p, b, view.eye, 28, 8, WHITE, (u, t) -> {
			float r = 0.55F * (float) Math.sqrt(1 - Math.pow(t, 5)) * (1.5F - 1.5F * t + 0.75F * t * t) * (1 + 0.12F * (float) Math.sin(t * 9 - s.time)) + 0.01F;
			return round(u, r, 2.9F * rise * t, u * 2, t * 0.9F + s.time * 0.05F, gone);
		}));
		collector.submitCustomGeometry(poseStack, blend(DROP), (p, b) -> {
			for (int i = 0; i < 64; i++) {
				float a = hash(i, s.seed) * TAU;
				float speed = 0.05F + 0.13F * hash(i, s.seed + 1);
				float vy = 0.24F + 0.24F * hash(i, s.seed + 2);
				float y = 0.2F + vy * s.time - GRAVITY * s.time * s.time;
				if (y > 0) {
					float x = (float) Math.cos(a);
					float z = (float) Math.sin(a);
					drop(p, b, view, x * (0.3F + speed * s.time), y, z * (0.3F + speed * s.time), x * speed, vy - 2 * GRAVITY * s.time, z * speed, 0.11F + 0.12F * hash(i, s.seed + 3), 1.7F, gone);
				}
			}
		});
		collector.submitCustomGeometry(poseStack, blend(PUFF), (p, b) -> {
			Puff[] fog = new Puff[14];
			for (int i = 0; i < fog.length; i++) {
				float a = (i + hash(i, s.seed + 4)) / fog.length * TAU;
				float far = out * (0.35F + 0.5F * hash(i, s.seed + 5));
				fog[i] = new Puff((float) Math.cos(a) * far, 0.4F + life * 1.2F * hash(i, s.seed + 6), (float) Math.sin(a) * far, 0.5F + 0.8F * life, a, 0.5F * (1 - life));
			}
			puffs(p, b, view, fog, MIST);
		});
	}

	// ---- 물대포 ----

	/** 손앞에서 조준점까지 꼬이며 뻗는 물줄기. 벽이나 바닥에서 멈춰 부서진다 */
	private static void jet(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, View view) {
		if (!s.hasMouth) {
			return;
		}
		Vec3 side = s.look.cross(new Vec3(0, 1, 0));
		side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
		Vec3 above = side.cross(s.look);
		Vec3 eye = s.mouth.subtract(s.look.scale(0.5)).add(0, 0.2, 0);
		Vec3 end = eye.add(s.look.scale(Math.max(1.2, s.reach)));
		Vec3 from = s.ownView ? eye.add(s.look.scale(0.9)).add(side.scale(0.42)).subtract(above.scale(0.42)) : eye.add(s.look.scale(0.6)).add(side.scale(0.3)).add(0, -0.45, 0);
		Vec3 along = end.subtract(from);
		Vec3 dir = along.normalize();
		Vec3 q = side.cross(dir).normalize();
		Vec3 r = dir.cross(q);
		float front = easeOut(s.time / 5);
		float tail = Math.clamp((s.time - (s.lifetime - 5)) / 5, 0F, 1F);
		float thick = s.ownView ? 0.17F : 0.27F;
		boolean landed = front > 0.98F && tail < 0.9F;
		collector.submitCustomGeometry(poseStack, blend(STREAM), (p, b) -> {
			tube(p, b, view.eye, from, along, r, q, tail, front, thick * 1.25F, s.time, 1, 0.55F);
			tube(p, b, view.eye, from, along, r, q, tail, front, thick * 0.75F, s.time, -1, 1);
		});
		collector.submitCustomGeometry(poseStack, blend(DROP), (p, b) -> {
			// 물줄기에서 떨어져 나오는 방울
			for (int i = 0; i < 44; i++) {
				float age = (s.time / 11 + hash(i, 61)) % 1;
				float at = tail + (front - tail) * Math.min(1, hash(i, 62) * 0.7F + age * 0.4F);
				float a = hash(i, 63) * TAU;
				float far = thick * 1.2F + age * 0.45F;
				Vec3 spot = from.add(along.scale(at)).add(r.scale(Math.cos(a) * far)).add(q.scale(Math.sin(a) * far)).add(0, -age * age * 0.5, 0);
				Vec3 v = dir.scale(0.5).add(0, -age * 0.45, 0);
				drop(p, b, view, (float) spot.x, (float) spot.y, (float) spot.z, (float) v.x, (float) v.y, (float) v.z, 0.05F + 0.04F * hash(i, 64), 2, (1 - age) * (at * along.length() < 1.5 && s.ownView ? 0 : 0.95F));
			}
			if (landed) {
				// 부딪힌 곳에서 사방으로 튄다
				for (int i = 0; i < 40; i++) {
					float t = (s.time / 9 + hash(i, 71)) % 1 * 9;
					float a = hash(i, 72) * TAU + s.time * 0.01F;
					float speed = 0.08F + 0.14F * hash(i, 73);
					Vec3 v = r.scale(Math.cos(a) * speed).add(q.scale(Math.sin(a) * speed)).subtract(dir.scale(0.05 + 0.1 * hash(i, 74)));
					Vec3 spot = end.subtract(dir.scale(0.15)).add(v.scale(t)).add(0, -0.014 * t * t, 0);
					drop(p, b, view, (float) spot.x, (float) spot.y, (float) spot.z, (float) v.x, (float) v.y - 0.028F * t, (float) v.z, 0.07F + 0.06F * hash(i, 75), 1.7F, Math.min(1, (9 - t) / 4));
				}
			}
		});
		if (landed) {
			collector.submitCustomGeometry(poseStack, blend(FOAM), (p, b) -> {
				// 부딪혀 뒤로 벌어지는 물 접시
				for (int k = 0; k < 2; k++) {
					int salt = (int) (s.time / 2) * 3 + k;
					float beat = 0.85F + 0.15F * (float) Math.sin(s.time * 1.3F + k * 2);
					float size = (0.95F - 0.35F * k) * beat;
					float back = 0.35F + 0.35F * k;
					grid(p, b, view.eye, 40, 4, WHITE, (u, t) -> {
						float a = u * TAU;
						float far = thick * 0.6F + size * t * (0.7F + 0.3F * jag(u, 14, salt));
						Vec3 spot = end.subtract(dir.scale(0.06 + back * t * t)).add(r.scale(Math.cos(a) * far)).add(q.scale(Math.sin(a) * far));
						return new float[] {(float) spot.x, (float) spot.y, (float) spot.z, u * 3 + s.time * 0.05F, t * 0.96F, 0.9F * (1 - tail)};
					});
				}
			});
		}
		collector.submitCustomGeometry(poseStack, blend(PUFF), (p, b) -> {
			Puff[] fog = new Puff[landed ? 10 : 0];
			for (int i = 0; i < fog.length; i++) {
				float age = (s.time / 12 + hash(i, 81)) % 1;
				float a = hash(i, 82) * TAU;
				Vec3 spot = end.subtract(dir.scale(0.2 + 0.7 * age)).add(r.scale(Math.cos(a) * age * 0.9)).add(q.scale(Math.sin(a) * age * 0.9));
				fog[i] = new Puff((float) spot.x, (float) spot.y, (float) spot.z, 0.3F + 0.6F * age, a, 0.5F * (1 - age) * (1 - tail));
			}
			puffs(p, b, view, fog, MIST);
		});
	}

	/** 맥박치며 꼬인 물줄기 한 겹 */
	private static void tube(PoseStack.Pose pose, VertexConsumer buffer, Vec3 eye, Vec3 from, Vec3 along, Vec3 r, Vec3 q, float tail, float front, float width, float time, int turn, float alpha) {
		float length = (float) along.length();
		grid(pose, buffer, eye, 20, 26, WHITE, (u, t) -> {
			float at = tail + (front - tail) * t;
			float d = at * length;
			float a = u * TAU + turn * (d * 0.9F - time * 0.5F);
			float far = width * (0.55F + 0.6F * at) * (1 + 0.2F * (float) Math.sin(d * 2.1F - time * 1.5F)) * (1 + 0.13F * (float) Math.sin(u * TAU * 3));
			// 두 가닥이 서로 감긴다
			double ox = Math.cos(d * 1.1F - time * 0.7F) * width * 0.25 * turn;
			double oy = Math.sin(d * 1.1F - time * 0.7F) * width * 0.25 * turn;
			Vec3 spot = from.add(along.scale(at)).add(r.scale(Math.cos(a) * far + ox)).add(q.scale(Math.sin(a) * far + oy));
			return new float[] {(float) spot.x, (float) spot.y, (float) spot.z, u, d * 0.28F - time * 0.24F, alpha * Math.clamp(d * 2, 0.35F, 1F)};
		});
	}

	// ---- 그리기 ----

	private static float easeOut(float x) {
		float k = 1 - Math.clamp(x, 0F, 1F);
		return 1 - k * k * k;
	}

	/** 번호마다 정해진 0~1 */
	private static float hash(int i, int salt) {
		int h = i * 0x27d4eb2d + salt * 0x165667b1;
		h = (h ^ h >>> 15) * 0x85ebca6b;
		h = (h ^ h >>> 13) * 0xc2b2ae35;
		return ((h ^ h >>> 16) & 0xffffff) / (float) 0x1000000;
	}

	/** 둘레를 따라 이어지는 들쭉날쭉한 0~1 */
	private static float jag(float u, int teeth, int salt) {
		float at = u * teeth;
		int i = (int) at;
		float k = at - i;
		k = k * k * (3 - 2 * k);
		return hash(i % teeth, salt) * (1 - k) + hash((i + 1) % teeth, salt) * k;
	}

	private static float[] round(float turn, float radius, float y, float u, float v, float alpha) {
		return new float[] {(float) Math.cos(turn * TAU) * radius, y, (float) Math.sin(turn * TAU) * radius, u, v, alpha};
	}

	private static void grid(PoseStack.Pose pose, VertexConsumer buffer, Vec3 eye, int across, int steps, float[] tint, Shape shape) {
		float[][] low = row(shape, across, 0);
		for (int j = 1; j <= steps; j++) {
			float[][] high = row(shape, across, (float) j / steps);
			for (int i = 0; i < across; i++) {
				face(pose, buffer, eye, tint, low[i], low[i + 1], high[i + 1], high[i]);
			}
			low = high;
		}
	}

	private static float[][] row(Shape shape, int across, float t) {
		float[][] points = new float[across + 1][];
		for (int i = 0; i <= across; i++) {
			points[i] = shape.at((float) i / across, t);
		}
		return points;
	}

	/** 언제나 카메라를 향하는 사각형 */
	private static void face(PoseStack.Pose pose, VertexConsumer buffer, Vec3 eye, float[] tint, float[]... c) {
		if (c[0][5] <= 0.01F && c[1][5] <= 0.01F && c[2][5] <= 0.01F && c[3][5] <= 0.01F) {
			return;
		}
		Vector3f normal = new Vector3f(c[2][0] - c[0][0], c[2][1] - c[0][1], c[2][2] - c[0][2])
				.cross(c[3][0] - c[1][0], c[3][1] - c[1][1], c[3][2] - c[1][2]);
		if (normal.lengthSquared() < 1e-10F) {
			return;
		}
		normal.normalize();
		boolean front = normal.x * (eye.x - c[0][0]) + normal.y * (eye.y - c[0][1]) + normal.z * (eye.z - c[0][2]) >= 0;
		if (!front) {
			normal.negate();
		}
		for (int k = 0; k < 4; k++) {
			float[] v = c[front ? k : 3 - k];
			buffer.addVertex(pose, v[0], v[1], v[2]).setColor(tint[0], tint[1], tint[2], Math.clamp(v[5], 0F, 1F)).setUv(v[3], v[4]).setOverlay(OverlayTexture.NO_OVERLAY)
					.setLight(0xF000F0).setNormal(pose, normal.x, normal.y, normal.z);
		}
	}

	/** 바닥에 놓인 그림 */
	private static void decal(PoseStack.Pose pose, VertexConsumer buffer, Vec3 eye, float x, float y, float z, float size, float turn, float alpha) {
		float c = (float) Math.cos(turn) * size;
		float n = (float) Math.sin(turn) * size;
		face(pose, buffer, eye, WHITE, new float[] {x - c + n, y, z - n - c, 0, 0, alpha}, new float[] {x + c + n, y, z + n - c, 1, 0, alpha},
				new float[] {x + c - n, y, z + n + c, 1, 1, alpha}, new float[] {x - c - n, y, z - n + c, 0, 1, alpha});
	}

	/** 카메라를 향한 그림. turn = 화면에서 시계 반대 방향 */
	private static void sprite(PoseStack.Pose pose, VertexConsumer buffer, View view, float x, float y, float z, float w, float h, float turn, float alpha, float[] tint) {
		float c = (float) Math.cos(turn);
		float n = (float) Math.sin(turn);
		Vector3f a = new Vector3f(view.right).mul(c * w).add(new Vector3f(view.up).mul(n * w));
		Vector3f b = new Vector3f(view.up).mul(c * h).sub(new Vector3f(view.right).mul(n * h));
		face(pose, buffer, view.eye, tint, new float[] {x - a.x - b.x, y - a.y - b.y, z - a.z - b.z, 0, 1, alpha}, new float[] {x + a.x - b.x, y + a.y - b.y, z + a.z - b.z, 1, 1, alpha},
				new float[] {x + a.x + b.x, y + a.y + b.y, z + a.z + b.z, 1, 0, alpha}, new float[] {x - a.x + b.x, y - a.y + b.y, z - a.z + b.z, 0, 0, alpha});
	}

	/** 물방울: 움직이는 쪽의 반대로 꼬리가 늘어난다 */
	private static void drop(PoseStack.Pose pose, VertexConsumer buffer, View view, float x, float y, float z, float vx, float vy, float vz, float size, float stretch, float alpha) {
		float across = -(vx * view.right.x + vy * view.right.y + vz * view.right.z);
		float up = -(vx * view.up.x + vy * view.up.y + vz * view.up.z);
		sprite(pose, buffer, view, x, y, z, size, size * stretch, (float) Math.atan2(-across, up), alpha, WHITE);
	}

	/** 구름 덩이: 먼 것부터. 카메라에 가까우면 옅어진다 */
	private static void puffs(PoseStack.Pose pose, VertexConsumer buffer, View view, Puff[] all, float[] tint) {
		Arrays.sort(all, Comparator.comparingDouble(puff -> -view.eye.distanceToSqr(puff.x, puff.y, puff.z)));
		for (Puff puff : all) {
			float near = Math.clamp((float) (Math.sqrt(view.eye.distanceToSqr(puff.x, puff.y, puff.z)) - 0.8) / 2.5F, 0F, 1F);
			sprite(pose, buffer, view, puff.x, puff.y, puff.z, puff.size, puff.size, puff.turn, puff.alpha * near, tint);
		}
	}
}
