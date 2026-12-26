package com.mayhem.client.fx;

import com.mayhem.Mayhem;
import com.mayhem.fx.SkillFx;
import com.mayhem.raid.BossFlight;
import com.mayhem.raid.BossParts;
import com.mayhem.raid.boss.DragonFx;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 엔더 드래곤의 공격 이펙트({@link DragonFx}, 2026-12-27). 전장 바닥이 밝아 가산 혼합은 하얗게 날아가므로 모두 알파 혼합으로 그린다.
 * 텍스처는 {@code tools/gen_fx_textures_g.py}. 불길은 태어난 때와 자리가 정해진 덩어리들이라 시간만으로 모습이 정해진다.
 */
final class SkillFxDragon {
	private static final Identifier FLAME = tex("void_flame");
	private static final Identifier SLASH = tex("void_slash");
	private static final Identifier RING = tex("void_ring");
	private static final Identifier CRACK = tex("void_crack");
	private static final Identifier BEAM = tex("void_beam");
	private static final Identifier DUST = tex("dust_wall");
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final float TAU = (float) (Math.PI * 2);
	private static final Vec3 UP = new Vec3(0, 1, 0);
	private static final float[] PLAIN = {1F, 1F, 1F};
	/** 브레스가 벽에 막히는 거리를 재는 갈래 수 */
	private static final int RAYS = 14;
	/** 하늘에서 뿜는 머리: 몸에서 앞으로, 위로 */
	private static final double MOUTH_AHEAD = 8;
	private static final double MOUTH_UP = 5.5;
	/** 하늘에서 뿜은 불길이 입보다 앞서 닿는 거리 */
	private static final double POUR = 6;

	/** 처음 본 때 정해지는 것 */
	private static final class Memory {
		float yaw;
		float ahead;
		float[] reach;
	}

	/**
	 * @param front 달리거나 나는 몸이 시작점(띠는 가운데)에서 나아간 거리. 몸이 없으면 시간으로 센 값
	 * @param mouth 불길이 나오는 곳(이펙트 자리 기준). 없으면 null
	 * @param reach 브레스가 갈래마다 닿는 거리
	 * @param centre 폭풍: 전장의 가운데(이펙트 자리 기준)
	 */
	record Scene(float yaw, float extra, double front, Vec3 mouth, float[] reach, Vec3 centre) {
		Vec3 forward() {
			return Vec3.directionFromRotation(0, yaw);
		}

		Vec3 aside() {
			Vec3 f = forward();
			return new Vec3(-f.z, 0, f.x);
		}
	}

	/** 불덩이 하나. age 0~1 */
	private record Puff(Vec3 at, float size, float age, float turn, float alpha) {
	}

	private static final Map<SkillFx, Memory> MEMORY = new WeakHashMap<>();

	private SkillFxDragon() {
	}

	private static Identifier tex(String name) {
		return Mayhem.id("textures/fx/" + name + ".png");
	}

	private static RenderType blend(Identifier texture) {
		return RenderTypes.entityTranslucentEmissive(texture);
	}

	static Scene scene(SkillFx fx, SkillFxRenderer.State s, Entity owner, float partialTick) {
		Vec3 at = new Vec3(s.x, s.y, s.z);
		BossFlight flight = owner == null ? null : owner.getAttached(BossFlight.STATE);
		BossFlight.Path path = flight == null ? null : flight.path();
		Memory memory = MEMORY.get(fx);
		if (memory == null) {
			memory = new Memory();
			memory.yaw = s.kind.equals(DragonFx.LANE) && path != null ? path.yaw() : fx.getYRot();
			memory.reach = s.kind.equals(DragonFx.BREATH) ? rays(fx, memory.yaw) : null;
			MEMORY.put(fx, memory);
		}
		Vec3 forward = Vec3.directionFromRotation(0, memory.yaw);
		double front = 0;
		Vec3 mouth = null;
		switch (s.kind) {
			case DragonFx.BREATH -> {
				if (owner instanceof AbstractClientPlayer boss) {
					// 머리가 둘이면 이 갈래 쪽 머리
					mouth = BossParts.mouths(boss).stream().map(m -> m.subtract(boss.position()))
							.max(Comparator.comparingDouble(m -> m.multiply(1, 0, 1).normalize().dot(forward))).orElse(null);
				}
				if (mouth == null) {
					mouth = forward.scale(fx.radius() * 0.6).add(0, 3, 0);
				}
			}
			case DragonFx.RUSH -> front = owner == null ? 0 : owner.getPosition(partialTick).subtract(at).dot(forward);
			case DragonFx.LANE -> {
				float pace = fx.radius() * 2 / Math.max(1, fx.lifetime() - DragonFx.LINGER);
				Vec3 body = path != null && owner instanceof AbstractClientPlayer boss ? com.mayhem.client.raid.FlightView.at(boss, partialTick) : null;
				if (body != null) {
					memory.ahead = (float) (body.subtract(at).dot(forward) + fx.radius()) - pace * s.time;
				}
				front = pace * s.time + memory.ahead - fx.radius();
			}
			default -> {
			}
		}
		return new Scene(memory.yaw, fx.getXRot(), front, mouth, memory.reach, flight == null ? Vec3.ZERO : flight.focus().subtract(at));
	}

	/** 서버가 막힘을 보는 높이와 같게 */
	private static float[] rays(SkillFx fx, float yaw) {
		float[] out = new float[RAYS];
		Vec3 from = fx.position().add(0, 1.5, 0);
		for (int i = 0; i < RAYS; i++) {
			Vec3 to = from.add(Vec3.directionFromRotation(0, yaw + fx.getXRot() * (i / (RAYS - 1F) - 0.5F)).scale(fx.radius()));
			HitResult hit = fx.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
			out[i] = (float) hit.getLocation().distanceTo(from);
		}
		return out;
	}

	static void submit(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		if (s.dragon == null) {
			return;
		}
		switch (s.kind) {
			case DragonFx.CLAW -> collector.submitCustomGeometry(poseStack, blend(SLASH), (pose, buffer) -> claw(s, pose, buffer));
			case DragonFx.BREATH -> puffs(s, poseStack, collector, camera, breath(s));
			case DragonFx.GUST -> gust(s, poseStack, collector);
			case DragonFx.RUSH -> rush(s, poseStack, collector, camera);
			case DragonFx.IMPACT -> impact(s, poseStack, collector, camera);
			case DragonFx.SHATTER -> shatter(s, poseStack, collector, camera);
			case DragonFx.STORM -> storm(s, poseStack, collector);
			case DragonFx.LANE -> puffs(s, poseStack, collector, camera, lane(s));
			default -> {
			}
		}
	}

	// ---- 할퀴기 ----

	/** 나란한 발톱 자국 셋이 부채꼴을 가로지르며 내려온다 */
	private static void claw(SkillFxRenderer.State s, PoseStack.Pose pose, VertexConsumer buffer) {
		float side = Math.signum(s.dragon.extra());
		for (int k = 0; k < 3; k++) {
			float t = s.time - k * 0.5F;
			float fade = Math.clamp((s.lifetime - 1 - s.time) / 6, 0F, 1F);
			if (t <= 0 || fade <= 0) {
				continue;
			}
			float head = Math.min(1, t / 2.5F);
			float r = s.radius - 0.8F - k * 1.7F;
			int n = 28;
			for (int i = 0; i < n; i++) {
				float u0 = i / (float) n;
				float u1 = (i + 1) / (float) n;
				Vec3 a = cut(s, side, head * u0, r);
				Vec3 b = cut(s, side, head * u1, r);
				Vec3 out0 = a.multiply(1, 0, 1).normalize();
				Vec3 out1 = b.multiply(1, 0, 1).normalize();
				// 위에서도 땅에서도 보이게 기울인 띠
				quad(pose, buffer, a.subtract(out0).add(0, 0.6, 0), b.subtract(out1).add(0, 0.6, 0), b.add(out1).subtract(0, 0.4, 0),
						a.add(out0).subtract(0, 0.4, 0), u0, u1, 0, 1, fade);
			}
		}
	}

	private static Vec3 cut(SkillFxRenderer.State s, float side, float f, float r) {
		return Vec3.directionFromRotation(0, s.dragon.yaw() + side * (-60 + 120 * f)).scale(r).add(0, 0.8 + 2.4 * (1 - f) + (s.radius - r) * 0.45, 0);
	}

	// ---- 불길 ----

	/** 입에서 쏟아져 바닥에 부딪히고 부채꼴 끝까지 번진다 */
	private static List<Puff> breath(SkillFxRenderer.State s) {
		Scene d = s.dragon;
		List<Puff> out = new ArrayList<>();
		RandomSource random = RandomSource.create(s.seed * 77L);
		int emit = s.lifetime - 14;
		int count = emit * 9;
		for (int i = 0; i < count; i++) {
			float turn = random.nextFloat();
			float far = 0.35F + 0.65F * Mth.sqrt(random.nextFloat());
			float life = 10 + random.nextFloat() * 4;
			float spin = random.nextFloat() * TAU;
			float age = (s.time - i / (float) count * emit) / life;
			if (age <= 0 || age >= 1) {
				continue;
			}
			float reach = d.reach()[Math.round(turn * (RAYS - 1))];
			float size = 0.5F + 1.3F * SkillFxRaid.easeOut(age * 1.6F);
			Vec3 to = Vec3.directionFromRotation(0, d.yaw() + d.extra() * (turn - 0.5F) * 0.92F).scale(Math.max(1, far * reach - 0.9F)).add(0, 0.8 + age * 1.1, 0);
			float go = Math.min(1, age * 2.6F);
			Vec3 at = d.mouth().lerp(to, go * (2 - go));
			out.add(new Puff(at, size, age, spin + age * 0.8F, 0.8F * Math.min(1, (1 - age) * 3)));
		}
		return out;
	}

	/** 드래곤의 입에서 바닥으로 쏟아지는 줄기와, 띠를 따라 피어올랐다 꺼지는 불 */
	private static List<Puff> lane(SkillFxRenderer.State s) {
		Scene d = s.dragon;
		List<Puff> out = new ArrayList<>();
		RandomSource random = RandomSource.create(s.seed * 77L);
		Vec3 forward = d.forward();
		Vec3 aside = d.aside();
		float width = d.extra() / DragonFx.WIDTH_SCALE;
		float pace = s.radius * 2 / (s.lifetime - DragonFx.LINGER);
		int count = Math.round(s.radius * 2 * width * 0.4F);
		for (int i = 0; i < count; i++) {
			double along = (random.nextFloat() * 2 - 1) * s.radius;
			double across = (random.nextFloat() - 0.5) * (width - 1.6);
			float life = 11 + random.nextFloat() * 5;
			float spin = random.nextFloat() * TAU;
			float age = (float) ((d.front() + POUR - along) / pace) / life;
			if (age <= 0 || age >= 1) {
				continue;
			}
			float size = 1F + 1.4F * SkillFxRaid.easeOut(age * 3);
			out.add(new Puff(forward.scale(along).add(aside.scale(across)).add(0, 0.7 + age * 1.5, 0), size, age, spin + age * 0.7F,
					0.85F * Math.min(1, (1 - age) * 3)));
		}
		if (d.front() < s.radius) {
			Vec3 mouth = forward.scale(d.front() + MOUTH_AHEAD - 4).add(0, 9 + MOUTH_UP - 4, 0);
			Vec3 ground = forward.scale(d.front() + POUR).add(0, 0.8, 0);
			for (int i = 0; i < 16; i++) {
				float f = (i + s.time * 2.4F % 1) / 16;
				float spread = f * width * 0.3F;
				Vec3 off = aside.scale((random.nextFloat() * 2 - 1) * spread).add(forward.scale((random.nextFloat() * 2 - 1) * spread));
				out.add(new Puff(mouth.lerp(ground, f).add(off), 0.6F + 1.5F * f, 0.02F + 0.3F * f, random.nextFloat() * TAU + s.time * 0.3F, 0.9F));
			}
		}
		return out;
	}

	private static void puffs(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera, List<Puff> puffs) {
		if (puffs.isEmpty()) {
			return;
		}
		// 먼저 그린 것이 뒤의 것을 가리지 않게 먼 것부터
		Vec3 eye = camera.pos.subtract(s.x, s.y, s.z);
		puffs.sort(Comparator.comparingDouble(puff -> -puff.at().distanceToSqr(eye)));
		Vec3 right = new Vec3(camera.orientation.transform(new Vector3f(1, 0, 0)));
		Vec3 up = new Vec3(camera.orientation.transform(new Vector3f(0, 1, 0)));
		collector.submitCustomGeometry(poseStack, blend(FLAME), (pose, buffer) -> {
			for (Puff puff : puffs) {
				int frame = Math.clamp((int) (puff.age() * 8), 0, 7);
				float u = frame % 4 / 4F;
				float v = frame / 4 / 2F;
				double c = Math.cos(puff.turn()) * puff.size();
				double n = Math.sin(puff.turn()) * puff.size();
				Vec3 x = right.scale(c).add(up.scale(n));
				Vec3 y = up.scale(c).subtract(right.scale(n));
				Vec3 at = puff.at();
				// 불길 속에 서 있어도 앞이 보이게
				float near = Math.clamp((float) (at.distanceTo(eye) - 1.5) / 5, 0.12F, 1F);
				front(pose, buffer, at.subtract(x).subtract(y), at.add(x).subtract(y), at.add(x).add(y), at.subtract(x).add(y), u + 0.002F, u + 0.248F, v + 0.498F,
						v + 0.002F, puff.alpha() * near);
			}
		});
	}

	// ---- 바람과 충격 ----

	private static void gust(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector) {
		SkillFxRaid.dust(s, poseStack, collector, 0, s.radius, 2.6F);
		collector.submitCustomGeometry(poseStack, blend(RING), (pose, buffer) -> {
			for (int i = 0; i < 3; i++) {
				float t = s.time - i * 2.5F;
				float fade = Math.min(1, 1 - (t - 6) / 9);
				if (t > 0 && fade > 0) {
					ring(pose, buffer, s.radius * SkillFxRaid.easeOut(t / 8), 0.12F + i * 0.5F, 2.8F - i * 0.5F, fade * (0.85F - i * 0.2F));
				}
			}
		});
		// 감겨 나가는 바람 줄기
		collector.submitCustomGeometry(poseStack, blend(SLASH), (pose, buffer) -> {
			float fade = 0.7F * Math.min(1, 1 - (s.time - 5) / 9);
			if (fade <= 0) {
				return;
			}
			for (int i = 0; i < 9; i++) {
				float r = s.radius * SkillFxRaid.easeOut(s.time / 9) * (0.55F + 0.4F * (i * 5 % 9) / 9F);
				float from = TAU * i / 9 + s.time * 0.06F;
				double y = 0.8 + (i * 4 % 9) * 0.3;
				arc(pose, buffer, r, from, 0.7F, y, 0.45, fade);
			}
		});
	}

	private static void impact(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		float crack = Math.clamp((s.lifetime - s.time) / 14, 0F, 1F);
		float open = s.radius * SkillFxRaid.easeOut(s.time / 4);
		collector.submitCustomGeometry(poseStack, blend(CRACK), (pose, buffer) -> quad(pose, buffer, new Vec3(-open, 0.05, -open), new Vec3(-open, 0.05, open),
				new Vec3(open, 0.05, open), new Vec3(open, 0.05, -open), 0, 1, 0, 1, crack));
		SkillFxRaid.dust(s, poseStack, collector, 0, s.radius, 2.2F);
		float ring = Math.min(1, 1 - (s.time - 5) / 7);
		if (ring > 0) {
			collector.submitCustomGeometry(poseStack, blend(RING), (pose, buffer) -> ring(pose, buffer, open, 0.14F, 1.6F, ring));
		}
		if (s.dragon.extra() > 0 && s.time < 9) {
			float thin = 1 - s.time / 9;
			double half = 1.5 * thin;
			float flow = -s.time * 0.25F;
			collector.submitCustomGeometry(poseStack, blend(BEAM), (pose, buffer) -> {
				for (Vec3 side : new Vec3[] {new Vec3(half, 0, 0), new Vec3(0, 0, half)}) {
					quad(pose, buffer, side.scale(-1), side.scale(-1).add(0, 30, 0), side.add(0, 30, 0), side, flow, flow + 5, 0, 1, Math.min(1, thin * 2));
				}
			});
		}
		puffs(s, poseStack, collector, camera, burst(s, 14, s.radius * 0.75F, 0.8F, 1.5F));
	}

	private static void shatter(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		int light = FULL_BRIGHT;
		float shrink = Math.clamp((s.lifetime - s.time) / 8, 0F, 1F);
		collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(Identifier.withDefaultNamespace("textures/block/amethyst_block.png")), (pose, buffer) -> {
			RandomSource random = RandomSource.create(s.seed * 31L);
			for (int i = 0; i < 34; i++) {
				double angle = TAU * (i + random.nextFloat()) / 34;
				double speed = 0.12 + random.nextFloat() * 0.3;
				double rise = 0.12 + random.nextFloat() * 0.38;
				double y = 0.6 + random.nextFloat() * 1.6;
				float half = 0.09F + random.nextFloat() * 0.16F;
				Vector3f axis = new Vector3f(random.nextFloat() - 0.5F, random.nextFloat() - 0.5F, random.nextFloat() - 0.5F).normalize();
				double landed = (rise + Math.sqrt(rise * rise + 0.12 * Math.max(0, y - half))) / 0.06;
				double t = Math.min(s.time, landed);
				Vec3 at = new Vec3(Math.cos(angle) * speed * t, y + rise * t - 0.03 * t * t, Math.sin(angle) * speed * t);
				SkillFxRaid.cube(pose, buffer, at, new Quaternionf().rotateAxis((float) (0.35 * t), axis), half * shrink, light);
			}
		});
		float ring = Math.min(1, 1 - (s.time - 3) / 7);
		if (ring > 0) {
			collector.submitCustomGeometry(poseStack, blend(RING), (pose, buffer) -> ring(pose, buffer, s.radius * SkillFxRaid.easeOut(s.time / 7), 1.1F, 1.2F, ring));
		}
		puffs(s, poseStack, collector, camera, burst(s, 10, 1.6F, 1.4F, 1.3F));
	}

	/** 가운데에서 한 번에 터져 나가는 불덩이 */
	private static List<Puff> burst(SkillFxRenderer.State s, int count, float spread, float y, float size) {
		List<Puff> out = new ArrayList<>();
		RandomSource random = RandomSource.create(s.seed * 77L);
		for (int i = 0; i < count; i++) {
			double angle = TAU * (i + random.nextFloat()) / count;
			float far = spread * (0.4F + 0.6F * random.nextFloat());
			float age = s.time / (9 + random.nextFloat() * 5);
			float spin = random.nextFloat() * TAU;
			if (age < 1) {
				float r = far * SkillFxRaid.easeOut(age * 1.5F);
				out.add(new Puff(new Vec3(Math.cos(angle) * r, y + age * 1.4, Math.sin(angle) * r), size * (0.5F + 0.6F * SkillFxRaid.easeOut(age * 2)), age, spin,
						0.85F * Math.min(1, (1 - age) * 3)));
			}
		}
		return out;
	}

	// ---- 엔더 돌격 ----

	/** 몸을 감싼 바람 줄기와, 지나간 자리에 남아 꺼지는 불길 */
	private static void rush(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		Scene d = s.dragon;
		Vec3 forward = d.forward();
		Vec3 aside = d.aside();
		int run = s.lifetime - DragonFx.LINGER;
		float pace = s.radius / run;
		// 몸이 멈춘 뒤에는 시간으로 센다
		double front = Math.max(d.front(), s.time > run ? pace * s.time : 0);
		List<Puff> puffs = new ArrayList<>();
		RandomSource random = RandomSource.create(s.seed * 77L);
		int count = Math.round(s.radius * 5);
		for (int i = 0; i < count; i++) {
			double along = random.nextFloat() * s.radius;
			// 양옆이 짙다
			double across = (i % 3 == 0 ? random.nextFloat() - 0.5 : (i % 3 == 1 ? 1 : -1) * (0.55 + 0.4 * random.nextFloat())) * 3.1;
			float life = 9 + random.nextFloat() * 5;
			float spin = random.nextFloat() * TAU;
			float height = random.nextFloat();
			float age = (float) ((front - along) / pace) / life;
			if (age > 0 && age < 1) {
				puffs.add(new Puff(forward.scale(along).add(aside.scale(across)).add(0, 0.7 + height * 1.6 + age, 0), 0.6F + 0.9F * SkillFxRaid.easeOut(age * 3), age,
						spin + age, 0.8F * Math.min(1, (1 - age) * 3)));
			}
		}
		puffs(s, poseStack, collector, camera, puffs);
		float fade = Math.min(1, s.time / 2) * Math.clamp((run + 3 - s.time) / 4, 0F, 1F);
		if (fade <= 0) {
			return;
		}
		collector.submitCustomGeometry(poseStack, blend(SLASH), (pose, buffer) -> {
			Vec3 body = forward.scale(d.front());
			for (int i = 0; i < 8; i++) {
				double angle = Math.PI * (i + 0.5) / 8 + 0.12 * Math.sin(s.time * 0.9 + i * 2);
				double r = 4 + 0.4 * Math.sin(s.time * 1.3 + i * 1.7);
				Vec3 off = aside.scale(Math.cos(angle) * r).add(0, 0.8 + Math.sin(angle) * r * 1.1, 0);
				Vec3 tip = body.add(forward.scale(8)).add(off.scale(0.45));
				Vec3 tail = body.subtract(forward.scale(6 + i * 3 % 4)).add(off.scale(1.15));
				Vec3 wide = aside.scale(-Math.sin(angle) * 0.45).add(0, Math.cos(angle) * 0.45, 0);
				quad(pose, buffer, tail.subtract(wide), tip.subtract(wide), tip.add(wide), tail.add(wide), 0, 1, 0, 1, fade * 0.85F);
			}
		});
	}

	// ---- 폭풍 ----

	/** 서버가 블록을 지우는 고리와 같은 자리에서 퍼지는 먼지 벽. 섬 밖에는 그리지 않는다 */
	private static void storm(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector) {
		Scene d = s.dragon;
		float r = s.radius * Math.min(1, s.time / s.lifetime);
		float height = 5.5F * SkillFxRaid.easeOut(s.time / 5);
		int n = 144;
		for (boolean wall : new boolean[] {true, false}) {
			collector.submitCustomGeometry(poseStack, blend(wall ? DUST : RING), (pose, buffer) -> {
				for (int i = 0; i < n; i++) {
					Vec3 a = around(TAU * i / n);
					Vec3 b = around(TAU * (i + 1) / n);
					if (a.scale(r).subtract(d.centre()).horizontalDistance() > d.extra()) {
						continue;
					}
					float u0 = i % 12 / 12F;
					float u1 = u0 + 1 / 12F;
					Vec3 base = new Vec3(0, d.centre().y, 0);
					if (wall) {
						quad(pose, buffer, a.scale(r).add(base), b.scale(r).add(base), b.scale(r + 1.5).add(base).add(0, height, 0),
								a.scale(r + 1.5).add(base).add(0, height, 0), u0, u1, 1, 0, 0.95F);
					} else {
						double in = Math.max(0, r - 7);
						quad(pose, buffer, a.scale(in).add(base).add(0, 0.12, 0), b.scale(in).add(base).add(0, 0.12, 0), b.scale(r).add(base).add(0, 0.12, 0),
								a.scale(r).add(base).add(0, 0.12, 0), u0, u1, 1, 0, 0.8F);
					}
				}
			});
		}
	}

	// ---- 그리기 ----

	private static Vec3 around(double angle) {
		return new Vec3(Math.cos(angle), 0, Math.sin(angle));
	}

	/** 바닥의 고리: 바깥이 날카롭고 안쪽으로 흐려진다 */
	private static void ring(PoseStack.Pose pose, VertexConsumer buffer, float r, float y, float width, float alpha) {
		int n = 96;
		double in = Math.max(0, r - width);
		for (int i = 0; i < n; i++) {
			Vec3 a = around(TAU * i / n);
			Vec3 b = around(TAU * (i + 1) / n);
			float u0 = i % 24 / 24F;
			quad(pose, buffer, a.scale(in).add(0, y, 0), b.scale(in).add(0, y, 0), b.scale(r).add(0, y, 0), a.scale(r).add(0, y, 0), u0, u0 + 1 / 24F, 1, 0, alpha);
		}
	}

	private static void arc(PoseStack.Pose pose, VertexConsumer buffer, double r, float from, float length, double y, double half, float alpha) {
		int n = 14;
		for (int i = 0; i < n; i++) {
			float u0 = i / (float) n;
			float u1 = (i + 1) / (float) n;
			Vec3 a = around(from + length * u0).scale(r).add(0, y, 0);
			Vec3 b = around(from + length * u1).scale(r).add(0, y, 0);
			Vec3 lean0 = around(from + length * u0).scale(half).add(0, half, 0);
			Vec3 lean1 = around(from + length * u1).scale(half).add(0, half, 0);
			quad(pose, buffer, a.subtract(lean0), b.subtract(lean1), b.add(lean1), a.add(lean0), u0, u1, 0, 1, alpha);
		}
	}

	/**
	 * 양쪽에서 보이는 사각형: a·b는 v0, c·d는 v1. a·d는 u0. 26.4는 뒤집힌 면을 어둡게 칠하므로 카메라를 향한 한 면만 그린다
	 * (pose는 카메라 기준 좌표로 옮긴다).
	 */
	private static void quad(PoseStack.Pose pose, VertexConsumer buffer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u0, float u1, float v0, float v1, float alpha) {
		Vector3f at = pose.pose().transformPosition(new Vector3f((float) a.x, (float) a.y, (float) a.z));
		Vec3 normal = c.subtract(a).cross(d.subtract(b));
		if (normal.x * at.x + normal.y * at.y + normal.z * at.z <= 0) {
			front(pose, buffer, a, b, c, d, u0, u1, v0, v1, alpha);
		} else {
			front(pose, buffer, b, a, d, c, u1, u0, v0, v1, alpha);
		}
	}

	private static void front(PoseStack.Pose pose, VertexConsumer buffer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u0, float u1, float v0, float v1, float alpha) {
		SkillFxRaid.vertex(pose, buffer, a, u0, v0, PLAIN, 1, alpha, FULL_BRIGHT, UP);
		SkillFxRaid.vertex(pose, buffer, b, u1, v0, PLAIN, 1, alpha, FULL_BRIGHT, UP);
		SkillFxRaid.vertex(pose, buffer, c, u1, v1, PLAIN, 1, alpha, FULL_BRIGHT, UP);
		SkillFxRaid.vertex(pose, buffer, d, u0, v1, PLAIN, 1, alpha, FULL_BRIGHT, UP);
	}
}
