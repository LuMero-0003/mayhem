package com.mayhem.client.fx;

import static com.mayhem.client.fx.FxScene.TAU;
import static com.mayhem.client.fx.SkillFxWater.easeOut;
import static com.mayhem.client.fx.SkillFxWater.hash;

import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.world.phys.Vec3;

/** 땅: 깨진 조각, 튀는 돌, 밀려 나가는 먼지 */
final class FxEarth {
	private FxEarth() {
	}

	static void add(Map<String, Consumer<FxScene>> book) {
		book.put("shockwave", x -> slam(x, 0xFF5A14));
		book.put("earthquake", FxEarth::quake);
		book.put("tidal_wave", FxEarth::wave);
		book.put("keraunos_strike", FxEarth::strike);
	}

	/** 내리찍은 자리: 땅이 깨지며 압력파가 판정 끝까지 퍼진다 */
	static void slam(FxScene x, int hot) {
		float r = x.r;
		float out = r * easeOut(x.time / 6);
		float gone = Math.clamp((x.s.lifetime - x.time) / 9, 0F, 1F);
		x.paint("shatter", p -> p.floor(0, 0.05, 0, r, out, x.s.seed, gone));
		x.shine("shatter_glow", p -> p.tint(hot).floor(0, 0.07, 0, r, out, x.s.seed, Math.clamp(1 - x.time / (x.s.lifetime * 0.75F), 0F, 1F)));
		float wave = Math.clamp((12 - x.time) / 5, 0F, 1F);
		x.paint("pressure", p -> {
			p.tint(0xFFF2DE).ring(out * 0.62F, out * 1.02F, 0.12F, Math.max(2, Math.round(r * 0.8F)), 0, wave);
			p.wall(out * 0.94F, 1.1F * wave, out, 0.05F, Math.max(2, Math.round(r * 0.8F)), 0.3F, 0.75F * wave);
		});
		x.dust(0xB9A58C, Math.clamp(Math.round(r * 7), 16, 60), r, 16, 0.55F + r * 0.06F, 0.75F);
		x.rocks("stone", Math.clamp(Math.round(r * 3), 8, 26), 1, r * 0.25F, 0.05F + r * 0.022F, 0.42F, 0.10F + r * 0.012F);
		x.rocks("dirt", Math.clamp(Math.round(r * 3), 8, 26), 2, r * 0.45F, 0.05F + r * 0.018F, 0.34F, 0.08F + r * 0.010F);
		x.shine("halo", p -> p.tint(hot).floor(0, 0.1, 0, r * 0.9F, r * 0.9F, 0, 0.9F * Math.clamp(1 - x.time / 5, 0F, 1F)));
	}

	/** 앞으로 달려 나가며 솟구치는 바위 */
	private static void quake(FxScene x) {
		Vec3 go = x.forward();
		Vec3 side = new Vec3(-go.z, 0, go.x);
		float half = (float) com.mayhem.skill.NatureSkills.QUAKE_HALF_WIDTH;
		float gone = Math.clamp((x.s.lifetime - x.time) / 7, 0F, 1F);
		int parts = Math.round(x.r / 1.6F);
		x.paint("shatter", p -> {
			for (int i = 0; i < parts; i++) {
				Vec3 at = go.scale(0.9 + i * 1.6).add(side.scale((hash(i, 1) - 0.5) * 0.7));
				p.floor(at.x, 0.05 + i * 0.002, at.z, half * 1.25F, half * 1.25F * easeOut((x.time - i * 0.8F) / 4), i * 1.3F, gone);
			}
		});
		x.shine("shatter_glow", p -> {
			for (int i = 0; i < parts; i++) {
				Vec3 at = go.scale(0.9 + i * 1.6).add(side.scale((hash(i, 1) - 0.5) * 0.7));
				float age = x.time - i * 0.8F;
				p.tint(0xFF4A10).floor(at.x, 0.08 + i * 0.002, at.z, half * 1.25F, half * 1.25F * easeOut(age / 4), i * 1.3F, age < 0 ? 0 : Math.clamp(1 - age / 14, 0F, 1F));
			}
		});
		x.paint("rock", p -> {
			p.tint(0xA08A72);
			for (int i = 0; i < parts * 5; i++) {
				float far = 0.7F + (i + hash(i, 2)) / (parts * 5) * (x.r - 0.8F);
				float age = x.time - far * 0.5F;
				if (age <= 0) {
					continue;
				}
				float up = easeOut(age / 3) * Math.clamp((x.s.lifetime - x.time) / 6, 0F, 1F);
				double off = (hash(i, 3) - 0.5) * 2 * half;
				float tall = (1.0F + 0.9F * hash(i, 4)) * (1.15F - 0.45F * (float) Math.abs(off / half));
				Vec3 at = go.scale(far).add(side.scale(off)).add(0, -tall * (1 - up) - 0.1, 0);
				p.crystal(at, new Vec3(0, 1, 0).add(go.scale(0.45 + 0.3 * hash(i, 5))).add(side.scale(off / half * 0.55)), tall, tall * 0.24F + 0.05F, 1);
			}
		});
		x.paint("smoke", p -> p.tint(0xB29C82).cloud(parts * 6, i -> {
			float far = (i + hash(i, 6)) / (parts * 6) * x.r;
			float age = Math.clamp((x.time - far * 0.5F) / 13, 0F, 1F);
			Vec3 at = go.scale(far + 0.5).add(side.scale((hash(i, 7) - 0.5) * 2.4 * half));
			return new FxPen.Puff(at.x, 0.25 + 1.5 * age * hash(i, 8), at.z, 0.45F + 0.9F * age, i + age, age <= 0 ? 0 : 0.7F * (1 - age));
		}));
	}

	/** 물마루가 말려 넘어가는 파도가 밀려간다 */
	private static void wave(FxScene x) {
		Vec3 go = x.forward();
		Vec3 side = new Vec3(-go.z, 0, go.x);
		float half = (float) com.mayhem.skill.NatureSkills.WAVE_HALF_WIDTH + 0.35F;
		float t = Math.clamp(x.time / (x.s.lifetime - 4F), 0F, 1F);
		float far = 1.2F + (x.r - 1.2F) * (1 - (1 - t) * (1 - t));
		float high = 2.9F * easeOut(x.time / 4) * (1 - 0.55F * t * t);
		float fade = x.fade(2, 5);
		x.paint("water_splat", p -> {
			for (int i = 0; i < 6; i++) {
				float d = 0.6F + i * x.r / 6;
				p.floor(go.x * d, 0.05 + i * 0.002, go.z * d, half * 1.15F, half * 1.15F, i * 2, d < far ? 0.75F * fade : 0);
			}
		});
		x.paint("water_stream", p -> p.grid(28, 20, (u, k) -> crest(go, side, half, far, high, u, k, 0, u * 3, k * 1.6F - x.time * 0.16F, 0.95F * fade)));
		x.paint("water_foam", p -> {
			p.grid(28, 20, (u, k) -> crest(go, side, half, far, high, u, k, 0.05F, u * 2 + 0.2F, Math.clamp((k - 0.42F) / 0.58F, 0F, 1F) * 0.97F, k > 0.42F ? fade : 0));
			p.grid(28, 2, (u, k) -> {
				Vec3 at = go.scale(far + 0.9 + 0.9 * k + 0.25 * Math.sin(u * 19 + x.time)).add(side.scale((u - 0.5) * 2 * half));
				return new float[] {(float) at.x, 0.09F, (float) at.z, u * 3, k * 0.96F, fade};
			});
		});
		x.paint("water_drop", p -> {
			for (int i = 0; i < 60; i++) {
				float clock = x.time / 8 + hash(i, 11);
				int turn = (int) clock;
				float age = (clock - turn) * 8;
				double up = 0.10 + 0.20 * hash(i, turn + 12);
				double push = 0.10 + 0.22 * hash(i, turn + 13);
				Vec3 at = go.scale(far + 0.7 + push * age).add(side.scale((hash(i, turn + 14) - 0.5) * 2.2 * half));
				double y = high * 0.92 + up * age - 0.035 * age * age;
				if (y > 0) {
					p.streak(at.x, y, at.z, go.x * push, up - 0.07 * age, go.z * push, 0.09F, 1.8F, fade);
				}
			}
		});
		x.paint("smoke", p -> p.tint(0xE4F4FF).cloud(22, i -> {
			Vec3 at = go.scale(far + 0.5 + 0.7 * hash(i, 21)).add(side.scale((hash(i, 22) - 0.5) * 2.2 * half));
			return new FxPen.Puff(at.x, (i % 2 == 0 ? high : 0.35) + 0.3 * hash(i, 23), at.z, 0.45F + 0.35F * hash(i, 24), i + x.time * 0.1F, 0.55F * fade);
		}));
	}

	/** 파도의 단면: k 0 = 뒤쪽 발치 → 0.62 = 마루 → 1 = 앞으로 말린 끝 */
	private static float[] crest(Vec3 go, Vec3 side, float half, float far, float high, float u, float k, float lift, float tu, float tv, float alpha) {
		double edge = 1 - Math.pow(Math.abs(u * 2 - 1), 5) * 0.55;
		double z;
		double y;
		if (k < 0.62) {
			double q = k / 0.62;
			z = -2.3 + 2.5 * q;
			y = high * q * q * (3 - 2 * q);
		} else {
			double q = (k - 0.62) / 0.38 * 2.7;
			z = 0.2 + Math.sin(q) * high * 0.34;
			y = high - (1 - Math.cos(q)) * high * 0.30;
		}
		Vec3 at = go.scale(far + z + (k > 0.62 ? lift : -lift)).add(side.scale((u - 0.5) * 2 * half));
		return new float[] {(float) at.x, (float) (y * edge) + 0.04F + lift, (float) at.z, tu, tv, alpha};
	}

	/** 케라우노스 낙뢰에 얹는 겹: 깨진 땅과 튀는 돌, 먼지 */
	private static void strike(FxScene x) {
		float t = x.time - 2;
		if (t < 0) {
			return;
		}
		float gone = Math.clamp((x.s.lifetime - x.time) / 10, 0F, 1F);
		x.paint("shatter", p -> p.floor(0, 0.02, 0, x.r, x.r * easeOut(t / 4), x.s.seed, gone));
		x.dust(0x9AA6BC, 22, x.r, 15, 0.6F, 0.6F);
		x.rocks("stone", 14, 3, 0.4F, 0.12F, 0.42F, 0.13F);
		x.sparks("spark", 0xBFE2FF, 30, 4, 0.2, 0.28, 0.4, 0.05, 0.04F, 4.5F, 16);
	}
}