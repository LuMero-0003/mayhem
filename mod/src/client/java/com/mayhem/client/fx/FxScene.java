package com.mayhem.client.fx;

import static com.mayhem.client.fx.SkillFxWater.easeOut;
import static com.mayhem.client.fx.SkillFxWater.hash;

import com.mayhem.Mayhem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 증강 이펙트 한 장면(2026-12-28). 계열 파일(FxSteel·FxFire·FxFrost …)이 {@link #BOOK}에 종류별 그림을 넣는다.
 * 기준: 모양과 색이 밝은 바닥에서도 읽히게 {@link #paint 알파 혼합}으로 그리고 {@link #shine 가산 혼합}은 강조에만 쓴다.
 * 준비 → 터짐 → 잔상으로 움직이고 크기는 판정 범위와 같다. 텍스처: {@code mod/tools/gen_fx_textures_k.py}.
 */
final class FxScene {
	private static final Map<String, Consumer<FxScene>> BOOK = new HashMap<>();
	static final float TAU = FxPen.TAU;

	static {
		FxSteel.add(BOOK);
		FxFire.add(BOOK);
		FxFrost.add(BOOK);
		FxEarth.add(BOOK);
		FxBlood.add(BOOK);
		FxHoly.add(BOOK);
		FxTime.add(BOOK);
		FxStorm.add(BOOK);
		FxShadow.add(BOOK);
		FxNature.add(BOOK);
		FxGuard.add(BOOK);
	}

	final SkillFxRenderer.State s;
	/** 지난 tick, 수명 가운데 지난 비율, 크기 */
	final float time;
	final float life;
	final float r;
	private final PoseStack poseStack;
	private final SubmitNodeCollector collector;
	final FxPen.View view;

	private FxScene(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		this.s = s;
		time = s.time;
		life = Math.clamp(s.time / s.lifetime, 0F, 1F);
		r = s.radius;
		this.poseStack = poseStack;
		this.collector = collector;
		view = new FxPen.View(camera.pos.subtract(s.x, s.y, s.z), camera.orientation.transform(new Vector3f(1, 0, 0)), camera.orientation.transform(new Vector3f(0, 1, 0)));
	}

	/** @return 이 종류를 그렸으면 true */
	static boolean submit(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		Consumer<FxScene> draw = BOOK.get(s.kind);
		if (draw == null) {
			return false;
		}
		draw.accept(new FxScene(s, poseStack, collector, camera));
		return true;
	}

	static Set<String> kinds() {
		return BOOK.keySet();
	}

	static Identifier tex(String name) {
		return Mayhem.id("textures/fx/" + (name.startsWith("water_") ? name : "fx_" + name) + ".png");
	}

	void paint(String texture, Consumer<FxPen> draw) {
		collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(tex(texture)), (pose, buffer) -> draw.accept(new FxPen(pose, buffer, view, false)));
	}

	void shine(String texture, Consumer<FxPen> draw) {
		collector.submitCustomGeometry(poseStack, RenderTypes.energySwirl(tex(texture), 0F, 0F), (pose, buffer) -> draw.accept(new FxPen(pose, buffer, view, true)));
	}

	// ---- 되풀이해서 쓰는 겹 ----

	/** 튀어 올랐다가 바닥에 떨어져 작아지는 돌덩이. texture = 바닐라 블록 */
	void rocks(String texture, int count, int salt, float from, float out, float up, float size) {
		int light = SkillFxRaid.light(s);
		collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(Identifier.withDefaultNamespace("textures/block/" + texture + ".png")), (pose, buffer) -> {
			for (int i = 0; i < count; i++) {
				int id = i + s.seed * 31;
				double a = (i + hash(id, salt)) / count * TAU;
				float half = size * (0.45F + 0.75F * hash(id, salt + 1));
				double push = out * (0.45 + 0.75 * hash(id, salt + 2));
				double rise = up * (0.5 + 0.7 * hash(id, salt + 3));
				double t = Math.min(time, rise / 0.035);
				float shrink = Math.clamp((s.lifetime - time) / 7, 0F, 1F);
				Vec3 at = new Vec3(Math.cos(a) * (from + push * t), half * 0.8 + rise * t - 0.035 * t * t, Math.sin(a) * (from + push * t));
				Vector3f axis = new Vector3f(hash(id, salt + 4) - 0.5F, hash(id, salt + 5) - 0.5F, 0.3F).normalize();
				SkillFxRaid.cube(pose, buffer, at, new Quaternionf().rotateAxis((float) (0.35 * t + i), axis), half * shrink, light);
			}
		});
	}

	/** 바닥을 따라 밀려 나가는 먼지 고리 */
	void dust(int color, int count, float to, float ticks, float size, float alpha) {
		paint("smoke", p -> p.tint(color).cloud(count, i -> {
			float a = (i + hash(i, s.seed + 91)) / count * TAU;
			float age = Math.clamp(time / ticks, 0F, 1F);
			float far = to * (0.25F + 0.75F * SkillFxWater.easeOut(age)) * (0.86F + 0.2F * hash(i, 92));
			float big = size * (0.5F + 0.7F * age) * (0.7F + 0.6F * hash(i, 93));
			return new FxPen.Puff(Math.cos(a) * far, big * 0.45 + age * 0.5 * hash(i, 94), Math.sin(a) * far, big, a + time * 0.03F, alpha * (1 - age * age) * Math.min(1, time));
		}));
	}

	/** 사방으로 튀는 불똥·방울. gravity = tick마다 줄어드는 속도 */
	void sparks(String texture, int color, int count, int salt, double height, double out, double up, double gravity, float size, float stretch, float ticks) {
		paint(texture, p -> {
			p.tint(color);
			for (int i = 0; i < count; i++) {
				int id = i + s.seed * 17;
				float last = ticks * (0.6F + 0.4F * hash(id, salt));
				if (time >= last) {
					continue;
				}
				double a = hash(id, salt + 1) * TAU;
				double push = out * (0.35 + 0.8 * hash(id, salt + 2));
				double rise = up * (hash(id, salt + 3) * 1.4 - (gravity > 0 ? 0.1 : 0.7));
				double x = Math.cos(a) * push;
				double z = Math.sin(a) * push;
				double y = height + rise * time - gravity / 2 * time * time;
				if (y > 0) {
					p.streak(x * time, y, z * time, x, rise - gravity * time, z, size * (0.6F + 0.7F * hash(id, salt + 4)), stretch, Math.min(1, (last - time) / (last * 0.4F)));
				}
			}
		});
	}

	/** 갈라져 속이 달아오른 땅 */
	void embers(int color, float size, float shown, float dark, float heat) {
		paint("scorch", p -> p.floor(0, 0.04, 0, size * 1.05F, shown * 1.05F, s.seed, dark));
		shine("shatter_glow", p -> p.tint(color).floor(0, 0.06, 0, size, shown, s.seed, heat));
	}

	/** 바닥에 고인 빛: 물 아래처럼 일렁인다 */
	void pool(int color, float size, float shown, float alpha) {
		// 물감이 아니라 빛으로 보이게 흰 쪽으로 옮긴다
		int pale = (color >> 1 & 0x7F7F7F) + 0x7F7F7F;
		paint("light", p -> {
			p.flat().tint(pale).floor(0, 0.06, 0, size, shown, time * 0.012F, 0.6F * alpha);
			p.floor(0, 0.08, 0, size * 0.85F, shown * 0.85F, 2 - time * 0.017F, 0.4F * alpha);
		});
	}

	/** 몸을 감아 오르는 빛줄기들. turn = 감는 방향과 빠르기 */
	void helix(int color, int strands, float far, double from, double to, float width, float turn, float alpha) {
		paint("beam", p -> {
			p.flat().tint(color);
			for (int k = 0; k < strands; k++) {
				Vec3[] way = new Vec3[25];
				for (int i = 0; i < way.length; i++) {
					double t = i / 24.0;
					double a = k * TAU / strands + t * 3.6 * Math.signum(turn) + time * turn;
					way[i] = new Vec3(Math.cos(a) * far, from + (to - from) * t, Math.sin(a) * far);
				}
				p.ribbon(way, t -> width * (float) Math.sin(Math.PI * t), 1, -time * 0.05F, t -> alpha);
			}
		});
	}

	/** 켜질 때 in tick, 꺼질 때 out tick에 걸쳐 */
	float fade(float in, float out) {
		return Math.clamp(Math.min(time / in, (s.lifetime - time) / out), 0F, 1F);
	}

	/** 마법진 그림에서 가운데 그림이 차지하는 비율(그림을 둘로 나눈 자리, tools/gen_fx_textures_k.py circles) */
	private static final float GAP = 0.60F;

	/** Codex가 그린 마법진: 테와 가운데 그림이 서로 반대로 돈다. 텍스처 = name_ring·name_core */
	void emblem(String name, float r, float turn, float alpha) {
		paint(name + "_ring", p -> p.flat().floor(0, 0.07, 0, r, r * easeOut(time / 5), turn, alpha));
		paint(name + "_core", p -> p.flat().floor(0, 0.09, 0, r * GAP, r * GAP * easeOut((time - 2) / 5), -1.6F * turn, alpha));
	}

	/** 둘레에 두른 굵은 글자 띠. 글자가 눌리지 않게 되풀이 수를 높이에 맞춘다 */
	void band(int color, float r, float y, float high, float spin, float alpha) {
		paint("rune_bold", p -> p.flat().tint(color).wall(r, y, r, y + high, Math.max(1, Math.round((float) (Math.PI * 2) * r / (8 * high))), spin, alpha));
	}

	/** 1인칭의 나를 감싸는 막은 시야를 가리지 않게 옅게 */
	float own(float part) {
		// 따라가지 않는 이펙트라도 카메라가 그 안에 서 있으면 시야를 가리지 않게
		Vec3 eye = view.eye();
		return s.ownView || eye.x * eye.x + eye.z * eye.z < 0.8 && eye.y > 0.5 && eye.y < 2.4 ? part : 1;
	}

	/** 위에서 내려다볼 때(보스전 탑뷰) 아래를 가리지 않게 옅어지는 정도 */
	float above(double y, float part) {
		return view.eye().y > y ? part : 1;
	}

	/** 두 자리를 잇는 이펙트의 방향(길이 = r) */
	Vec3 aim() {
		return Vec3.directionFromRotation(s.swing, s.bodyYaw);
	}

	/** 바닥 방향(쏠 때의 몸 방향) */
	Vec3 forward() {
		double yaw = Math.toRadians(s.bodyYaw);
		return new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
	}
}