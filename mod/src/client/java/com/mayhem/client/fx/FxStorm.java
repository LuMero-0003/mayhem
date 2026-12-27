package com.mayhem.client.fx;

import static com.mayhem.client.fx.FxScene.TAU;
import static com.mayhem.client.fx.SkillFxWater.easeOut;
import static com.mayhem.client.fx.SkillFxWater.hash;

import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.world.phys.Vec3;

/** 번개: 흰 심지의 푸른 번개와 먹구름 */
final class FxStorm {
	private static final int BLUE = 0x4FA8FF;
	private static final int PALE = 0xD8F0FF;

	private FxStorm() {
	}

	static void add(Map<String, Consumer<FxScene>> book) {
		book.put("chain_bolt", FxStorm::chain);
		book.put("lightning_hit", FxStorm::hit);
		book.put("thunder_god", FxStorm::god);
		book.put("storm_cloud", FxStorm::cloud);
		book.put("frenzy", FxStorm::frenzy);
	}

	/** 번개 한 줄기: 두 tick마다 모양이 바뀐다 */
	private static void bolt(FxPen p, Vec3 from, Vec3 to, float width, double sway, int seed, float alpha) {
		Vec3[] way = FxPen.jagged(from, to, Math.clamp((int) (from.distanceTo(to) * 2.5), 4, 16), sway, seed);
		p.tint(BLUE).ribbon(way, t -> width, 1, 0, t -> alpha);
		p.tint(0xFFFFFF).ribbon(way, t -> width * 0.42F, 1, 0, t -> alpha);
	}

	/** 한 대상에서 다음 대상으로 튀는 번개 */
	private static void chain(FxScene x) {
		Vec3 to = x.aim().scale(x.r);
		float gone = Math.clamp((x.s.lifetime - x.time) / 5, 0F, 1F);
		int beat = (int) (x.time / 2);
		x.paint("beam", p -> {
			bolt(p, Vec3.ZERO, to, 0.17F * gone, 0.32, x.s.seed + beat, gone);
			bolt(p, Vec3.ZERO, to, 0.08F * gone, 0.55, x.s.seed + beat + 50, 0.8F * gone);
		});
		x.paint("glint", p -> p.tint(PALE).sprite(to.x, to.y, to.z, 0.75F * gone, 0.75F * gone, x.time, gone));
		x.paint("spark", p -> {
			p.tint(0xA8DCFF);
			for (int i = 0; i < 12; i++) {
				Vec3 v = new Vec3(hash(i, x.s.seed) - 0.5, hash(i, 2) - 0.3, hash(i, 3) - 0.5).scale(0.32);
				p.streak(to.x + v.x * x.time, to.y + v.y * x.time - 0.02 * x.time * x.time, to.z + v.z * x.time, v.x, v.y - 0.04 * x.time, v.z, 0.05F, 3.5F, gone);
			}
		});
	}

	/** 낙뢰가 꽂힌 자리: 바닥을 타고 뻗는 전류 */
	private static void hit(FxScene x) {
		float out = x.r * easeOut(x.time / 4);
		float gone = Math.clamp((x.s.lifetime - x.time) / 6, 0F, 1F);
		x.paint("scorch", p -> p.floor(0, 0.04, 0, x.r * 0.8F, out * 0.8F, x.s.seed, 0.8F * gone));
		x.paint("beam", p -> {
			for (int i = 0; i < 7; i++) {
				double a = (i + 0.7 * hash(i, x.s.seed)) / 7 * TAU;
				double far = out * (0.7 + 0.4 * hash(i, 4));
				bolt(p, new Vec3(0, 0.12, 0), new Vec3(Math.cos(a) * far, 0.10, Math.sin(a) * far), 0.09F * gone, 0.22, x.s.seed + i * 9 + (int) (x.time / 2), gone);
			}
		});
		x.sparks("spark", 0xA8DCFF, 18, 5, 0.3, 0.22, 0.35, 0.05, 0.05F, 4, 11);
		x.dust(0x8A94A6, 8, x.r, x.s.lifetime, 0.4F, 0.5F);
	}

	/** 뇌신: 몸을 휘감고 땅을 기는 전류 */
	private static void god(FxScene x) {
		float fade = x.fade(4, 12);
		float open = easeOut(x.time / 6);
		x.paint("scorch", p -> p.floor(0, 0.04, 0, x.r * 1.1F, x.r * 1.1F * open, x.s.seed, 0.85F * fade));
		x.paint("beam", p -> {
			// 땅을 기는 전류: 줄마다 다른 때에 자리를 바꾼다
			for (int i = 0; i < 11; i++) {
				int turn = (int) ((x.time + i * 1.7F) / 4);
				double a = (i + 0.8 * hash(i, turn)) / 11 * TAU;
				double far = x.r * open * (0.75 + 0.35 * hash(i, turn + 4));
				bolt(p, new Vec3(Math.cos(a) * 0.3, 0.10, Math.sin(a) * 0.3), new Vec3(Math.cos(a) * far, 0.09, Math.sin(a) * far), 0.10F, 0.4, x.s.seed + i * 9 + turn, fade);
			}
		});
		int beat = (int) (x.time / 2);
		x.paint("beam", p -> {
			for (int i = 0; i < 5; i++) {
				double a = hash(i, beat) * TAU;
				double b = a + 1.2 + hash(i, beat + 3) * 1.6;
				double low = 0.1 + 1.3 * hash(i, beat + 5);
				double high = low + 0.4 + 0.5 * hash(i, beat + 6);
				double far = x.r * 0.62;
				bolt(p, new Vec3(Math.cos(a) * far, low, Math.sin(a) * far), new Vec3(Math.cos(b) * far, high, Math.sin(b) * far), 0.07F, 0.24, x.s.seed + beat * 5 + i, fade * x.own(0.35F));
			}
			if (x.time < 7) {
				bolt(p, new Vec3(0, 9, 0), new Vec3(0, 0.1, 0), 0.34F, 0.7, x.s.seed + beat, Math.clamp((7 - x.time) / 4, 0F, 1F));
			}
		});
		x.paint("spark", p -> {
			p.tint(0xBFE6FF);
			for (int i = 0; i < 16; i++) {
				float age = (x.time / 16 + hash(i, 8)) % 1;
				double a = hash(i, 9) * TAU + age;
				p.streak(Math.cos(a) * x.r * 0.8, 0.1 + age * 2.1, Math.sin(a) * x.r * 0.8, 0, 1, 0, 0.045F, 4, (float) Math.sin(age * Math.PI) * fade * x.own(0.5F));
			}
		});
		if (x.time < 14) {
			float out = x.r * 2.4F * easeOut(x.time / 9);
			x.paint("pressure", p -> p.tint(PALE).ring(out * 0.7F, out, 0.1F, 3, 0, 1 - x.time / 14));
		}
	}

	/** 폭풍 소환: 시전자 머리 위를 도는 먹구름, 속에서 번쩍이는 번개 */
	private static void cloud(FxScene x) {
		float fade = x.fade(10, 16);
		int puffs = 64;
		x.paint("smoke", p -> p.tint(0x4C5568).cloud(puffs, i -> {
			double part = Math.sqrt((i + 0.5) / puffs);
			double a = i * 2.39996 + x.time * 0.012 * (1.5 - part);
			float size = 2.0F + 1.1F * hash(i, 1);
			return new FxPen.Puff(Math.cos(a) * x.r * 0.92 * part, 6.4 + 0.9 * (1 - part) + 0.5 * hash(i, 2), Math.sin(a) * x.r * 0.92 * part, size * (0.5F + 0.5F * fade), i + x.time * 0.004F, 0.88F * fade * x.above(7, 0.22F));
		}));
		x.shine("halo", p -> {
			for (int i = 0; i < 4; i++) {
				int beat = (int) (x.time / 5) + i * 13;
				if (hash(beat, 3) < 0.55F) {
					continue;
				}
				double a = hash(beat, 4) * TAU;
				double far = x.r * 0.75 * hash(beat, 5);
				p.tint(0x6A9CFF).sprite(Math.cos(a) * far, 6.3, Math.sin(a) * far, 3.2F, 2.2F, 0, 0.75F * fade * x.above(7, 0.4F) * (1 - x.time / 5 % 1));
			}
		});
		int beat = (int) (x.time / 3);
		x.paint("beam", p -> {
			for (int i = 0; i < 3; i++) {
				if (hash(i, beat + 60) < 0.5F) {
					continue;
				}
				double a = hash(i, beat) * TAU;
				double b = a + 0.5 + hash(i, beat + 7) * 0.7;
				double far = x.r * (0.3 + 0.55 * hash(i, beat + 8));
				bolt(p, new Vec3(Math.cos(a) * far, 5.7, Math.sin(a) * far), new Vec3(Math.cos(b) * far, 5.4, Math.sin(b) * far), 0.13F, 0.6, beat * 7 + i, fade);
			}
		});
	}

	/** 연쇄 처치·질주: 발밑에서 튀어 오르는 노란 전류 */
	private static void frenzy(FxScene x) {
		float out = x.r * 1.5F * easeOut(x.time / 6);
		float gone = 1 - x.life;
		x.paint("wind", p -> p.tint(0xFFE27A).wall(out * 0.8F, 0.05F, out, 0.9F, 2, x.time * 0.08F, 0.8F * gone * x.own(0.6F)));
		int beat = (int) (x.time / 2);
		x.paint("beam", p -> {
			for (int i = 0; i < 6; i++) {
				double a = hash(i, beat) * TAU;
				Vec3[] way = FxPen.jagged(new Vec3(Math.cos(a) * 0.75, 0.05, Math.sin(a) * 0.75), new Vec3(Math.cos(a + 0.8) * 0.6, 1.1 + 0.9 * hash(i, beat + 4), Math.sin(a + 0.8) * 0.6), 6, 0.22, beat * 9 + i);
				p.tint(0xFFC21E).ribbon(way, t -> 0.07F, 1, 0, t -> gone * x.own(0.35F));
				p.tint(0xFFFBE0).ribbon(way, t -> 0.03F, 1, 0, t -> gone * x.own(0.35F));
			}
		});
		x.sparks("spark", 0xFFE684, 20, 6, 0.3, 0.12, 0.3, 0.02, 0.045F, 4, 14);
	}
}