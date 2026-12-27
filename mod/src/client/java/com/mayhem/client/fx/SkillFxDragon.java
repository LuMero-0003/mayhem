package com.mayhem.client.fx;

import com.mayhem.Mayhem;
import com.mayhem.fx.SkillFx;
import com.mayhem.raid.BossFlight;
import com.mayhem.raid.BossParts;
import com.mayhem.raid.Telegraph;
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
	private static final Identifier SHEET = tex("void_sheet");
	private static final Identifier SCORCH = tex("void_scorch");
	private static final Identifier GLOW = tex("fx_glow");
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
	private static final float TAIL_ANGLE = com.mayhem.raid.boss.EnderDragon.TAIL_ANGLE;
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
					// 이펙트 자리가 입 바로 밑이므로 머리가 둘이면 가까운 쪽
					mouth = BossParts.mouths(boss).stream().map(m -> m.subtract(at))
							.min(Comparator.comparingDouble(Vec3::horizontalDistanceSqr)).orElse(null);
				}
				if (mouth == null) {
					mouth = new Vec3(0, 3, 0);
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
		Vec3 mouth = fx.position().add(0, 1.5, 0);
		for (int i = 0; i < RAYS; i++) {
			Vec3 way = Vec3.directionFromRotation(0, yaw + fx.getXRot() * (i / (RAYS - 1F) - 0.5F));
			Vec3 from = mouth.add(way.scale(Telegraph.HEAD_ROOM));
			Vec3 to = mouth.add(way.scale(fx.radius()));
			HitResult hit = fx.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
			out[i] = (float) hit.getLocation().distanceTo(mouth);
		}
		return out;
	}

	static void submit(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		if (s.dragon == null) {
			return;
		}
		switch (s.kind) {
			case DragonFx.CLAW -> claw(s, poseStack, collector, camera, 120, 2.5F, 1.8F);
			case DragonFx.TAIL -> {
				claw(s, poseStack, collector, camera, TAIL_ANGLE, 7, 2.6F);
				debris(s, poseStack, collector, 24, "end_stone", 0.35, 0.6, 0.25, 1);
			}
			case DragonFx.BREATH -> breath(s, poseStack, collector, camera);
			case DragonFx.GUST -> gust(s, poseStack, collector, camera);
			case DragonFx.RUSH -> rush(s, poseStack, collector, camera);
			case DragonFx.IMPACT -> impact(s, poseStack, collector, camera);
			case DragonFx.SHATTER -> shatter(s, poseStack, collector, camera);
			case DragonFx.STORM -> storm(s, poseStack, collector);
			case DragonFx.LANE -> lane(s, poseStack, collector, camera);
			default -> {
			}
		}
	}

	// ---- 할퀴기 ----

	/** 나란한 칼날 셋이 부채꼴(각도 angle)을 sweep tick에 걸쳐 가르고, 바닥에는 갈라진 상처가 남아 식는다. gap = 칼날 사이 */
	private static void claw(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera,
			float angle, float sweep, float gap) {
		float side = Math.signum(s.dragon.extra());
		float late = sweep - 2.5F;
		float[] radii = {s.radius - gap / 2, s.radius - gap * 1.5F, s.radius - gap * 2.5F};
		float cool = Math.clamp((s.lifetime - s.time) / 9, 0F, 1F);
		for (Identifier layer : new Identifier[] {SCORCH, SLASH}) {
			boolean burnt = layer == SCORCH;
			collector.submitCustomGeometry(poseStack, blend(layer), (pose, buffer) -> {
				for (int k = 0; k < 3; k++) {
					float r = radii[k];
					float head = Math.clamp((s.time - k * 0.4F) / sweep, 0F, 1F);
					double y = burnt ? 0.05 : 0.08;
					surface(pose, buffer, 30, 1, (x, v) -> {
						double half = (burnt ? 1.15 : 0.6 * (0.4 + 0.6 * cool)) * Math.sin(Math.PI * Math.clamp(x * 0.96 + 0.02, 0, 1));
						return new P(way(s, side, angle, head * x).scale(r + (v - 0.5) * 2 * half).add(0, y, 0), x, v, burnt ? 0.8F * cool : cool);
					});
				}
			});
		}
		float fade = Math.clamp((9 + late - s.time) / 4, 0F, 1F);
		if (fade > 0) {
			collector.submitCustomGeometry(poseStack, blend(SLASH), (pose, buffer) -> {
				for (int k = 0; k < 3; k++) {
					float r = radii[k];
					float head = Math.clamp((s.time - k * 0.4F) / sweep, 0F, 1F);
					float tail = Math.clamp((s.time - 4 - late) / 5, 0F, 1F) * 0.8F;
					float lift = (s.radius - r) * 0.4F;
					// 위에서도 땅에서도 넓게 보이게 비스듬한 날
					surface(pose, buffer, 30, 1, (x, v) -> {
						float f = tail + (head - tail) * x;
						Vec3 out = way(s, side, angle, f);
						return new P(out.scale(r + (v - 0.5) * 1.9).add(0, 1.1 + 3.2 * (1 - f) * (1 - f) + lift + (0.5 - v) * 1.7, 0), x, v, fade);
					});
				}
			});
			collector.submitCustomGeometry(poseStack, glow(), (pose, buffer) -> {
				float head = Math.clamp(s.time / sweep, 0F, 1F);
				for (float r : radii) {
					flash(pose, buffer, camera, way(s, side, angle, head).scale(r).add(0, 1.2 + 2.8 * (1 - head), 0), 2.2F * fade, VIOLET, 0.7F * fade);
				}
			});
		}
		List<Puff> roots = new ArrayList<>();
		RandomSource random = RandomSource.create(s.seed * 77L);
		for (int i = 0; i < 21; i++) {
			float f = random.nextFloat();
			float age = (s.time - f * sweep - 0.5F) / (9 + random.nextFloat() * 5);
			roots.add(new Puff(way(s, side, angle, f).scale(radii[i % 3]), 1.3F + random.nextFloat(), age, random.nextFloat(), 1));
		}
		mist(s, poseStack, collector, camera, roots);
	}

	private static Vec3 way(SkillFxRenderer.State s, float side, float angle, float f) {
		return Vec3.directionFromRotation(0, s.dragon.yaw() + side * angle * (f - 0.5F));
	}

	// ---- 불길 ----

	/** 입에서 쏟아진 숨결 구름이 바닥에 부딪혀 부채꼴 끝까지 깔리고, 바닐라 용의 숨결처럼 피어오르다 흩어진다 */
	private static void breath(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		Scene d = s.dragon;
		int emit = s.lifetime - DragonFx.LINGER;
		float grow = SkillFxRaid.easeOut(s.time / 5);
		// 뿜기가 끝나면 입 쪽부터 꺼진다
		float gone = Math.clamp((s.time - emit) / DragonFx.LINGER, 0F, 1F);
		float lift = (s.seed & 3) * 0.02F;
		collector.submitCustomGeometry(poseStack, blend(SCORCH), (pose, buffer) -> surface(pose, buffer, 26, 6, (x, y) -> {
			double r = Mth.lerp(y, 0.4, reach(d, x) * grow);
			return new P(fan(d, x, r).add(0, 0.05 + lift, 0), x * 3, (float) r / 4, 0.5F * (1 - gone * gone) * edge(x) * Math.min(1, (1 - y) * 8 + 0.25F));
		}));
		collector.submitCustomGeometry(poseStack, blend(SHEET), (pose, buffer) -> surface(pose, buffer, 26, 10, (x, y) -> {
			double r = Mth.lerp(y, 0.5, reach(d, x) * grow);
			return new P(fan(d, x, r).add(0, 0.1 + lift, 0), x * d.extra() / 28, (float) r / 4 - s.time * 0.05F,
					edge(x) * Math.clamp((y - gone * 1.25F) * 5 + 1, 0F, 1F));
		}));
		List<Puff> roots = new ArrayList<>();
		RandomSource random = RandomSource.create(s.seed * 77L);
		for (int i = 0; i < 70; i++) {
			float x = 0.05F + 0.9F * (i * 0.618F % 1);
			float far = i % 3 == 0 ? 0.92F : 0.2F + 0.72F * Mth.sqrt(random.nextFloat());
			float born = far * 4 + random.nextFloat() * emit * 0.8F;
			float life = 7 + random.nextFloat() * 7;
			float size = (1.7F + 1.9F * random.nextFloat()) * (0.55F + 0.45F * far);
			roots.add(new Puff(fan(d, x, far * reach(d, x)), size, (s.time - born) / life, random.nextFloat(), 1));
		}
		mist(s, poseStack, collector, camera, roots);
		if (s.time < emit + 2) {
			Vec3 to = Vec3.directionFromRotation(0, d.yaw()).scale(Math.min(s.radius * 0.5, reach(d, 0.5F) - 0.5)).add(0, 0.3, 0);
			jet(s, poseStack, collector, camera, d.mouth(), to, 0.55F, 2.1F, Math.min(1, s.time / 1.5F) * Math.clamp((emit + 2 - s.time) / 2, 0F, 1F));
		}
	}

	/** 부채꼴 안의 자리. x = 왼쪽 끝 0 ~ 오른쪽 끝 1 */
	private static Vec3 fan(Scene d, float x, double r) {
		return Vec3.directionFromRotation(0, d.yaw() + d.extra() * (x - 0.5F)).scale(r);
	}

	private static float reach(Scene d, float x) {
		return d.reach()[Math.clamp(Math.round(x * (RAYS - 1)), 0, RAYS - 1)];
	}

	private static float edge(float x) {
		return Math.min(1, Math.min(x, 1 - x) * 14 + 0.15F);
	}

	/** 하늘에서 쏟아지는 불기둥과, 띠를 덮고 타오르다 꺼지는 불바다 */
	private static void lane(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		Scene d = s.dragon;
		float width = d.extra() / DragonFx.WIDTH_SCALE;
		float pace = s.radius * 2 / (s.lifetime - DragonFx.LINGER);
		trail(s, poseStack, collector, camera, -s.radius, s.radius, d.front() + POUR, pace, width, 0.3F, 4.2F);
		if (d.front() < s.radius) {
			Vec3 forward = d.forward();
			Vec3 mouth = forward.scale(d.front() + MOUTH_AHEAD - 4).add(0, 9 + MOUTH_UP - 4, 0);
			Vec3 ground = forward.scale(d.front() + POUR).add(0, 0.3, 0);
			jet(s, poseStack, collector, camera, mouth, ground, 0.8F, width * 0.5F, 1);
		}
	}

	/** 곧은 띠를 따라 번지는 불. from~to = 띠의 시작과 끝, front = 불이 닿은 곳, thick = 칸마다의 불꽃 수 */
	private static void trail(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera, float from, float to, double front,
			float pace, float width, float thick, float tall) {
		Vec3 forward = s.dragon.forward();
		Vec3 aside = s.dragon.aside();
		float end = (float) Math.min(to, front);
		float start = (float) Math.max(from, front - pace * 15);
		if (end - start > 0.2F) {
			int n = Math.clamp(Math.round(end - start), 2, 90);
			float lift = (s.seed & 3) * 0.02F;
			collector.submitCustomGeometry(poseStack, blend(SCORCH), (pose, buffer) -> surface(pose, buffer, n, 4, (x, y) -> {
				float along = Mth.lerp(x, start, end);
				float age = (float) (front - along) / pace / 15;
				return new P(forward.scale(along).add(aside.scale((y - 0.5) * width)).add(0, 0.05 + lift, 0), along / 4, y * 2,
						0.5F * Math.clamp((1 - age) * 3, 0F, 1F) * edge(y));
			}));
			collector.submitCustomGeometry(poseStack, blend(SHEET), (pose, buffer) -> surface(pose, buffer, n, 8, (x, y) -> {
				float along = Mth.lerp(x, start, end);
				float age = (float) (front - along) / pace / 13;
				return new P(forward.scale(along).add(aside.scale((y - 0.5) * width)).add(0, 0.1 + lift, 0), y * width / 4, along / 4,
						Math.clamp((1 - age) * 2.5F, 0F, 1F) * edge(y));
			}));
		}
		List<Puff> roots = new ArrayList<>();
		RandomSource random = RandomSource.create(s.seed * 77L);
		int count = Math.round((to - from) * width * thick);
		for (int i = 0; i < count; i++) {
			float along = from + (to - from) * random.nextFloat();
			// 양옆이 짙어 닿는 범위가 읽힌다
			double across = (i % 3 == 0 ? random.nextFloat() - 0.5 : (i % 3 == 1 ? 0.5 : -0.5) * (0.72 + 0.2 * random.nextFloat())) * width;
			float life = 9 + random.nextFloat() * 6;
			float size = tall * (0.5F + 0.5F * random.nextFloat());
			roots.add(new Puff(forward.scale(along).add(aside.scale(across)), size, (float) (front - along) / pace / life, random.nextFloat(), 1));
		}
		mist(s, poseStack, collector, camera, roots);
	}

	/** 입에서 쏟아지는 숨결: 갈수록 굵어지는 입자 줄기 */
	private static void jet(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera, Vec3 from, Vec3 to, float thin, float wide,
			float power) {
		if (power <= 0) {
			return;
		}
		Vec3 axis = to.subtract(from);
		Vec3 x = axis.cross(UP).normalize();
		Vec3 y = x.cross(axis).normalize();
		collector.submitCustomGeometry(poseStack, glow(), (pose, buffer) -> {
			flash(pose, buffer, camera, from, 1.6F + 0.2F * Mth.sin(s.time * 3), VIOLET, 0.6F * power);
		});
		List<Puff> puffs = new ArrayList<>();
		RandomSource random = RandomSource.create(s.seed * 41L);
		int count = Math.round(50 + wide * 14);
		for (int i = 0; i < count; i++) {
			float f = (random.nextFloat() + s.time * (0.1F + 0.08F * random.nextFloat())) % 1;
			double angle = random.nextFloat() * TAU;
			double r = Mth.lerp(f, thin * 0.5F, wide) * Math.sqrt(random.nextFloat());
			puffs.add(new Puff(from.add(axis.scale(f)).add(x.scale(Math.cos(angle) * r)).add(y.scale(Math.sin(angle) * r)),
					Math.min(1.1F, 0.25F + 0.3F * f * wide) * (0.6F + 0.4F * random.nextFloat()), 0.65F * f, 0, power));
		}
		puffs(s, poseStack, collector, camera, puffs);
	}

	/** 바닥에서 피어올라 흩어지는 숨결. at = 밑동, size = 퍼지는 높이, turn = 모양을 고르는 값 */
	private static void mist(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera, List<Puff> roots) {
		List<Puff> puffs = new ArrayList<>();
		for (Puff root : roots) {
			if (root.age() <= 0 || root.age() >= 1) {
				continue;
			}
			for (int k = 0; k < 3; k++) {
				float pick = (root.turn() * 17 + k * 0.618F) % 1;
				Vec3 at = root.at().add(around(TAU * pick).scale(root.size() * 0.24 * k)).add(0, root.size() * (0.1 + 0.16 * k * pick + 0.3 * root.age()), 0);
				puffs.add(new Puff(at, 0.22F + root.size() * (0.08F + 0.06F * pick), root.age(), 0, root.alpha()));
			}
		}
		puffs(s, poseStack, collector, camera, puffs);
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

	/** 날개가 밀어낸 바람벽: 서로 엇갈려 도는 바람 칼날, 먼지, 날아가는 돌조각 */
	private static void gust(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		float open = SkillFxRaid.easeOut(s.time / 8);
		float fade = Math.clamp((17 - s.time) / 8, 0F, 1F);
		SkillFxRaid.dust(s, poseStack, collector, 0, s.radius, 4.5F);
		debris(s, poseStack, collector, 40, "end_stone", 0.35, 0.8, 0.3, 1);
		if (fade <= 0) {
			return;
		}
		collector.submitCustomGeometry(poseStack, blend(RING), (pose, buffer) -> {
			for (int i = 0; i < 3; i++) {
				float t = s.time - i * 2.5F;
				if (t > 0) {
					ring(pose, buffer, s.radius * SkillFxRaid.easeOut(t / 8), 0.12F + i * 0.45F, 4.5F - i, fade * (1 - i * 0.2F));
				}
			}
		});
		collector.submitCustomGeometry(poseStack, blend(SLASH), (pose, buffer) -> {
			for (int i = 0; i < 30; i++) {
				boolean outer = i % 2 == 0;
				float r = s.radius * open * (outer ? 0.96F : 0.5F + 0.3F * (i * 7 % 11) / 11F);
				float from = TAU * i * 0.618F + s.time * (outer ? 0.16F : 0.22F);
				arc(pose, buffer, r, from, outer ? 1.7F : 1.3F, 0.6 + (i * 5 % 11) * 0.42, outer ? 0.4 : 0.28, fade);
			}
		});
		if (s.time < 6) {
			collector.submitCustomGeometry(poseStack, glow(), (pose, buffer) -> flash(pose, buffer, camera, new Vec3(0, 2, 0), s.radius * 0.8F * open + 2, VIOLET, 0.6F * (1 - s.time / 6)));
		}
	}

	/** 사방으로 튀었다가 떨어지는 바닥 조각. half = 가장 큰 조각의 절반 */
	private static void debris(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, int count, String block, double half, double speed, double lift,
			double from) {
		float shrink = Math.clamp((s.lifetime - s.time) / 6, 0F, 1F);
		collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(Identifier.withDefaultNamespace("textures/block/" + block + ".png")), (pose, buffer) -> {
			RandomSource random = RandomSource.create(s.seed * 31L);
			for (int i = 0; i < count; i++) {
				double angle = TAU * (i + random.nextFloat()) / count;
				double out = speed * (0.35 + 0.65 * random.nextFloat());
				double rise = lift * (0.5 + random.nextFloat());
				float size = (float) (half * (0.35 + 0.65 * random.nextFloat()));
				Vector3f axis = new Vector3f(random.nextFloat() - 0.5F, random.nextFloat() - 0.5F, random.nextFloat() - 0.5F).normalize();
				double t = Math.min(s.time, (rise + Math.sqrt(rise * rise + 0.12 * from)) / 0.06);
				Vec3 at = around(angle).scale(1 + out * t).add(0, from + rise * t - 0.03 * t * t, 0);
				SkillFxRaid.cube(pose, buffer, at, new Quaternionf().rotateAxis((float) (0.35 * t), axis), size * shrink, FULL_BRIGHT);
			}
		});
	}

	/** 내리꽂힌 자리: 번쩍임, 땅을 뚫고 솟는 수정 가시, 갈라진 바닥, 충격 고리 */
	private static void impact(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		float cool = Math.clamp((s.lifetime - s.time) / 12, 0F, 1F);
		float open = s.radius * SkillFxRaid.easeOut(s.time / 4);
		collector.submitCustomGeometry(poseStack, blend(SCORCH), (pose, buffer) -> disc(pose, buffer, open, 0.04, 0.85F * cool));
		collector.submitCustomGeometry(poseStack, blend(CRACK), (pose, buffer) -> quad(pose, buffer, new Vec3(-open, 0.07, -open), new Vec3(-open, 0.07, open),
				new Vec3(open, 0.07, open), new Vec3(open, 0.07, -open), 0, 1, 0, 1, cool));
		spikes(s, poseStack, collector, cool);
		SkillFxRaid.dust(s, poseStack, collector, 0, s.radius, 3.5F);
		debris(s, poseStack, collector, 26, "end_stone", 0.3, 0.3, 0.45, 0.3);
		collector.submitCustomGeometry(poseStack, blend(RING), (pose, buffer) -> {
			for (int i = 0; i < 2; i++) {
				float t = s.time - i * 3;
				float ring = Math.min(1, 1 - (t - 5) / 7);
				if (t > 0 && ring > 0) {
					ring(pose, buffer, s.radius * SkillFxRaid.easeOut(t / 5), 0.14F + i * 0.5F, s.radius * 0.5F, ring);
				}
			}
		});
		if (s.dragon.extra() > 0 && s.time < 12) {
			float thin = 1 - s.time / 12;
			float flow = -s.time * 0.25F;
			collector.submitCustomGeometry(poseStack, blend(BEAM), (pose, buffer) -> {
				for (int i = 0; i < 4; i++) {
					Vec3 side = around(Math.PI * i / 4 + s.time * 0.08).scale(2.6 * thin);
					quad(pose, buffer, side.scale(-1), side.scale(-1).add(0, 40, 0), side.add(0, 40, 0), side, flow, flow + 5, 0, 1, Math.min(1, thin * 2));
				}
			});
		}
		if (s.time < 7) {
			float power = 1 - s.time / 7;
			// 넓은 급강하에도 화면을 덮지 않게
			float size = Math.min(s.radius, 7);
			collector.submitCustomGeometry(poseStack, glow(), (pose, buffer) -> {
				flash(pose, buffer, camera, new Vec3(0, 1.5, 0), size * 1.5F * (0.6F + 0.4F * power), VIOLET, power);
				flash(pose, buffer, camera, new Vec3(0, 1.5, 0), size * 0.8F * power, WHITE, power);
			});
		}
		List<Puff> roots = new ArrayList<>();
		RandomSource random = RandomSource.create(s.seed * 77L);
		for (int i = 0; i < 24; i++) {
			float r = s.radius * (0.3F + 0.62F * random.nextFloat());
			roots.add(new Puff(around(TAU * (i + random.nextFloat()) / 24).scale(r), s.radius * (0.3F + 0.35F * random.nextFloat()),
					(s.time - r / s.radius * 3) / (9 + random.nextFloat() * 8), random.nextFloat(), 1));
		}
		mist(s, poseStack, collector, camera, roots);
	}

	/** 바깥으로 기울어 솟았다가 가라앉는 수정 가시. 범위 안에만 선다 */
	private static void spikes(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, float cool) {
		collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(Identifier.withDefaultNamespace("textures/block/quartz_block_top.png")), (pose, buffer) -> {
			RandomSource random = RandomSource.create(s.seed * 53L);
			for (int i = 0; i < 15; i++) {
				boolean inner = i % 3 == 0;
				double r = s.radius * (inner ? 0.25 : 0.5 + 0.22 * random.nextFloat());
				Vec3 out = around(TAU * (i + 0.6 * random.nextFloat()) / 15);
				double tall = s.radius * (inner ? 0.75 : 0.35 + 0.25 * random.nextFloat());
				double up = Math.clamp((s.time - r * 0.35) / 2, 0, 1) * Math.min(1, cool * 1.6);
				if (up <= 0) {
					continue;
				}
				double half = tall * 0.17;
				Vec3 side = new Vec3(-out.z, 0, out.x);
				Vec3 foot = out.scale(r);
				Vec3 tip = foot.add(out.scale(tall * 0.35 * up)).add(0, tall * up, 0);
				Vec3[] base = {foot.add(out.scale(half)), foot.add(side.scale(half)), foot.subtract(out.scale(half)), foot.subtract(side.scale(half))};
				for (int k = 0; k < 4; k++) {
					// 면마다 밝기를 달리해 각이 선다
					float shade = new float[] {0.75F, 1F, 0.9F, 0.6F}[k];
					Vec3 a = base[k];
					Vec3 b = base[(k + 1) % 4];
					if (!facing(pose, a, b, tip, tip)) {
						a = b;
						b = base[k];
					}
					SkillFxRaid.vertex(pose, buffer, a, 0, 1, CRYSTAL, shade, 1, FULL_BRIGHT, UP);
					SkillFxRaid.vertex(pose, buffer, b, 1, 1, CRYSTAL, shade, 1, FULL_BRIGHT, UP);
					SkillFxRaid.vertex(pose, buffer, tip, 0.5F, 0, PLAIN, 1, 1, FULL_BRIGHT, UP);
					SkillFxRaid.vertex(pose, buffer, tip, 0.5F, 0, PLAIN, 1, 1, FULL_BRIGHT, UP);
				}
			}
		});
	}

	/** 수정이 깨진다: 흰 번쩍임, 사방으로 뻗는 빛살, 튀는 수정 조각 */
	private static void shatter(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		debris(s, poseStack, collector, 46, "amethyst_block", 0.32, 0.42, 0.42, 1.4);
		float ring = Math.min(1, 1 - (s.time - 3) / 7);
		if (ring > 0) {
			collector.submitCustomGeometry(poseStack, blend(RING), (pose, buffer) -> ring(pose, buffer, s.radius * SkillFxRaid.easeOut(s.time / 6), 0.3F, 2.6F, ring));
		}
		float burst = 1 - s.time / 9;
		if (burst > 0) {
			Vec3 centre = new Vec3(0, 1.4, 0);
			collector.submitCustomGeometry(poseStack, blend(SLASH), (pose, buffer) -> {
				RandomSource random = RandomSource.create(s.seed * 19L);
				for (int i = 0; i < 16; i++) {
					double angle = TAU * (i + 0.5 * random.nextFloat()) / 16;
					double pitch = -0.2 + 1.2 * random.nextFloat();
					Vec3 way = around(angle).scale(Math.cos(pitch)).add(0, Math.sin(pitch), 0);
					double far = s.radius * (0.7 + 0.5 * random.nextFloat()) * SkillFxRaid.easeOut(s.time / 4);
					Vec3 from = centre.add(way.scale(far * (1 - burst)));
					Vec3 to = centre.add(way.scale(far));
					Vec3 wide = way.cross(camera.pos.subtract(s.x, s.y, s.z).subtract(centre)).normalize().scale(0.45 * burst);
					quad(pose, buffer, from.subtract(wide), to.subtract(wide), to.add(wide), from.add(wide), 0, 1, 0, 1, Math.min(1, burst * 2));
				}
			});
			collector.submitCustomGeometry(poseStack, glow(), (pose, buffer) -> {
				flash(pose, buffer, camera, centre, 4.5F * burst + 1, VIOLET, burst);
				flash(pose, buffer, camera, centre, 2.6F * burst, WHITE, burst);
			});
		}
		List<Puff> puffs = new ArrayList<>();
		RandomSource random = RandomSource.create(s.seed * 77L);
		for (int i = 0; i < 14; i++) {
			float age = s.time / (8 + random.nextFloat() * 5);
			double angle = TAU * (i + random.nextFloat()) / 14;
			float r = (0.8F + 1.4F * random.nextFloat()) * SkillFxRaid.easeOut(age * 1.5F);
			if (age < 1) {
				puffs.add(new Puff(around(angle).scale(r).add(0, 1.2 + age * 1.6, 0), 0.6F + 0.7F * SkillFxRaid.easeOut(age * 2), age, 0, Math.min(1, (1 - age) * 3)));
			}
		}
		puffs(s, poseStack, collector, camera, puffs);
	}

	// ---- 엔더 돌격 ----

	/** 머리 앞에 맺힌 충격파가 몸을 감싸고, 지나간 자리는 불타는 길이 된다 */
	private static void rush(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		Scene d = s.dragon;
		Vec3 forward = d.forward();
		Vec3 aside = d.aside();
		int run = s.lifetime - DragonFx.LINGER;
		float pace = s.radius / run;
		// 몸이 멈춘 뒤에는 시간으로 센다
		double front = Math.max(d.front(), s.time > run ? pace * s.time : 0);
		trail(s, poseStack, collector, camera, 0, s.radius, front, pace, RUSH_WIDTH, 0.5F, 3.6F);
		float fade = Math.min(1, s.time / 2) * Math.clamp((run + 3 - s.time) / 4, 0F, 1F);
		if (fade <= 0) {
			return;
		}
		Vec3 body = forward.scale(d.front()).add(0, 3.4, 0);
		collector.submitCustomGeometry(poseStack, blend(SHEET), (pose, buffer) -> surface(pose, buffer, 28, 10, (u, v) -> {
			double angle = TAU * u;
			// 앞이 뭉툭한 원뿔: 뒤로 갈수록 벌어지며 흩어진다
			double r = (0.6 + 5.2 * Math.sqrt(v)) * (1 + 0.08 * Math.sin(angle * 5 + s.time * 1.7 + v * 8));
			Vec3 at = body.add(forward.scale(11.5 - 19 * v)).add(aside.scale(Math.cos(angle) * r)).add(0, Math.sin(angle) * r * 0.8, 0);
			return new P(new Vec3(at.x, Math.max(0.12, at.y), at.z), u * 4, v * 3 - s.time * 0.4F, fade * (0.8F - 0.75F * v));
		}));
		collector.submitCustomGeometry(poseStack, blend(SLASH), (pose, buffer) -> {
			for (int i = 0; i < 12; i++) {
				double angle = Math.PI * (i + 0.5) / 12 + 0.12 * Math.sin(s.time * 0.9 + i * 2);
				double r = 4.8 + 0.5 * Math.sin(s.time * 1.3 + i * 1.7);
				Vec3 off = aside.scale(Math.cos(angle) * r).add(0, Math.sin(angle) * r * 0.9 - 2.4, 0);
				Vec3 tip = body.add(forward.scale(9)).add(off.scale(0.4));
				Vec3 tail = body.subtract(forward.scale(8 + i * 5 % 7)).add(off.scale(1.15));
				Vec3 wide = aside.scale(-Math.sin(angle) * 0.6).add(0, Math.cos(angle) * 0.6, 0);
				quad(pose, buffer, tail.subtract(wide), tip.subtract(wide), tip.add(wide), tail.add(wide), 0, 1, 0, 1, fade);
			}
		});
		collector.submitCustomGeometry(poseStack, glow(), (pose, buffer) -> {
			flash(pose, buffer, camera, body.add(forward.scale(11)), 5, VIOLET, 0.9F * fade);
			flash(pose, buffer, camera, body.add(forward.scale(11)), 2.2F, WHITE, fade);
		});
	}

	// ---- 폭풍 ----

	/** 서버가 블록을 지우는 고리와 같은 자리에서 퍼지는 먼지 벽과 그 안의 보랏빛 불벽. 섬 밖에는 그리지 않는다 */
	private static void storm(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector) {
		Scene d = s.dragon;
		float r = s.radius * Math.min(1, s.time / s.lifetime);
		float height = 9 * SkillFxRaid.easeOut(s.time / 5);
		int n = 144;
		Vec3 base = new Vec3(0, d.centre().y, 0);
		for (Identifier layer : new Identifier[] {RING, SHEET, DUST}) {
			collector.submitCustomGeometry(poseStack, blend(layer), (pose, buffer) -> {
				for (int i = 0; i < n; i++) {
					Vec3 a = around(TAU * i / n);
					Vec3 b = around(TAU * (i + 1) / n);
					if (a.scale(r).subtract(d.centre()).horizontalDistance() > d.extra()) {
						continue;
					}
					float u0 = i / 12F;
					float u1 = (i + 1) / 12F;
					if (layer == RING) {
						double in = Math.max(0, r - 12);
						quad(pose, buffer, a.scale(in).add(base).add(0, 0.12, 0), b.scale(in).add(base).add(0, 0.12, 0), b.scale(r).add(base).add(0, 0.12, 0),
								a.scale(r).add(base).add(0, 0.12, 0), u0, u1, 1, 0, 1);
						continue;
					}
					boolean dust = layer == DUST;
					double foot = dust ? r : Math.max(0, r - 1.6);
					double top = foot + (dust ? 2.5 : -1);
					Vec3 high = base.add(0, height * (dust ? 1 : 0.6), 0);
					if (dust) {
						quad(pose, buffer, a.scale(foot).add(base), b.scale(foot).add(base), b.scale(top).add(high), a.scale(top).add(high), u0, u1, 1, 0, 0.95F);
						continue;
					}
					float flow = s.time * 0.12F;
					// 불벽의 위쪽은 들쭉날쭉하게 사라진다
					Vec3 ra = base.add(0, height * (0.55 + 0.2 * Math.sin(i * 1.3) + 0.12 * Math.sin(i * 0.4 + s.time)), 0);
					int next = (i + 1) % n;
					Vec3 rb = base.add(0, height * (0.55 + 0.2 * Math.sin(next * 1.3) + 0.12 * Math.sin(next * 0.4 + s.time)), 0);
					cell(pose, buffer, new P(a.scale(foot).add(base), u0 * 2, flow + 0.8F, 1), new P(b.scale(foot).add(base), u1 * 2, flow + 0.8F, 1),
							new P(b.scale(top).add(rb), u1 * 2, flow, 0), new P(a.scale(top).add(ra), u0 * 2, flow, 0));
				}
			});
		}
	}

	// ---- 면 ----

	/** 면 위의 한 점 */
	private record P(Vec3 at, float u, float v, float alpha) {
	}

	private interface Surface {
		P at(float x, float y);
	}

	/** 0~1 × 0~1을 nx × ny칸으로 나눈 굽은 면. 칸마다 카메라를 향한 쪽만 그린다 */
	private static void surface(PoseStack.Pose pose, VertexConsumer buffer, int nx, int ny, Surface shape) {
		P[] before = null;
		for (int j = 0; j <= ny; j++) {
			P[] row = new P[nx + 1];
			for (int i = 0; i <= nx; i++) {
				row[i] = shape.at(i / (float) nx, j / (float) ny);
			}
			for (int i = 0; before != null && i < nx; i++) {
				cell(pose, buffer, before[i], before[i + 1], row[i + 1], row[i]);
			}
			before = row;
		}
	}

	private static void cell(PoseStack.Pose pose, VertexConsumer buffer, P a, P b, P c, P d) {
		if (a.alpha() + b.alpha() + c.alpha() + d.alpha() < 0.02F) {
			return;
		}
		boolean facing = facing(pose, a.at(), b.at(), c.at(), d.at());
		for (P p : facing ? new P[] {a, b, c, d} : new P[] {b, a, d, c}) {
			SkillFxRaid.vertex(pose, buffer, p.at(), p.u(), p.v(), PLAIN, 1, Math.clamp(p.alpha(), 0F, 1F), FULL_BRIGHT, UP);
		}
	}

	private static void disc(PoseStack.Pose pose, VertexConsumer buffer, float radius, double y, float alpha) {
		surface(pose, buffer, 48, 3, (x, f) -> {
			Vec3 at = around(TAU * x).scale(radius * f);
			return new P(at.add(0, y, 0), (float) at.x / 4, (float) at.z / 4, alpha * Math.min(1, (1 - f) * 5));
		});
	}

	private static final float[] VIOLET = {0.72F, 0.22F, 1F};
	private static final float[] CRYSTAL = {0.82F, 0.36F, 1F};
	private static final float[] WHITE = {1F, 0.9F, 1F};
	/** 돌격이 닿는 폭 */
	private static final float RUSH_WIDTH = com.mayhem.raid.boss.EnderDragon.RUSH_WIDTH;

	private static RenderType glow() {
		return RenderTypes.energySwirl(GLOW, 0, 0);
	}

	/** 카메라를 향한 번쩍임(가산 혼합) */
	private static void flash(PoseStack.Pose pose, VertexConsumer buffer, CameraRenderState camera, Vec3 at, float size, float[] tint, float power) {
		if (power <= 0 || size <= 0) {
			return;
		}
		Vec3 x = new Vec3(camera.orientation.transform(new Vector3f(size, 0, 0)));
		Vec3 y = new Vec3(camera.orientation.transform(new Vector3f(0, size, 0)));
		SkillFxRaid.vertex(pose, buffer, at.subtract(x).subtract(y), 0, 1, tint, power, 1, FULL_BRIGHT, UP);
		SkillFxRaid.vertex(pose, buffer, at.add(x).subtract(y), 1, 1, tint, power, 1, FULL_BRIGHT, UP);
		SkillFxRaid.vertex(pose, buffer, at.add(x).add(y), 1, 0, tint, power, 1, FULL_BRIGHT, UP);
		SkillFxRaid.vertex(pose, buffer, at.subtract(x).add(y), 0, 0, tint, power, 1, FULL_BRIGHT, UP);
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
		int n = 22;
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
		if (facing(pose, a, b, c, d)) {
			front(pose, buffer, a, b, c, d, u0, u1, v0, v1, alpha);
		} else {
			front(pose, buffer, b, a, d, c, u1, u0, v0, v1, alpha);
		}
	}

	private static boolean facing(PoseStack.Pose pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
		Vector3f at = pose.pose().transformPosition(new Vector3f((float) a.x, (float) a.y, (float) a.z));
		Vec3 normal = c.subtract(a).cross(d.subtract(b));
		return normal.x * at.x + normal.y * at.y + normal.z * at.z <= 0;
	}

	private static void front(PoseStack.Pose pose, VertexConsumer buffer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u0, float u1, float v0, float v1, float alpha) {
		SkillFxRaid.vertex(pose, buffer, a, u0, v0, PLAIN, 1, alpha, FULL_BRIGHT, UP);
		SkillFxRaid.vertex(pose, buffer, b, u1, v0, PLAIN, 1, alpha, FULL_BRIGHT, UP);
		SkillFxRaid.vertex(pose, buffer, c, u1, v1, PLAIN, 1, alpha, FULL_BRIGHT, UP);
		SkillFxRaid.vertex(pose, buffer, d, u0, v1, PLAIN, 1, alpha, FULL_BRIGHT, UP);
	}
}
