package com.mayhem.client.fx;

import static com.mayhem.client.fx.FxScene.TAU;
import static com.mayhem.client.fx.SkillFxWater.easeOut;
import static com.mayhem.client.fx.SkillFxWater.hash;

import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.world.phys.Vec3;

/** 자연과 독: 덩굴·가시·꿀·독 안개 */
final class FxNature {
	private FxNature() {
	}

	static void add(Map<String, Consumer<FxScene>> book) {
		book.put("vine_snare", FxNature::snare);
		book.put("bramble", FxNature::bramble);
		book.put("thorns_burst", FxNature::thorns);
		book.put("poison_cloud", FxNature::poison);
		book.put("poison_hit", FxNature::sting);
		book.put("honey", FxNature::honey);
		book.put("bait", FxNature::bait);
	}

	/** 땅에서 솟아 안쪽으로 휘는 덩굴 한 줄기 */
	private static void tendril(FxPen p, double a, float far, float tall, double curl, float width, float alpha) {
		Vec3[] way = new Vec3[13];
		for (int i = 0; i < way.length; i++) {
			double t = i / 12.0;
			double turn = a + curl * t * t;
			double at = far * (1 - 0.45 * t * t);
			way[i] = new Vec3(Math.cos(turn) * at, tall * Math.sin(t * 1.9) - 0.05, Math.sin(turn) * at);
		}
		p.strand(way, t -> width * (1 - 0.75F * t), tall * 1.2F, 0, t -> alpha);
	}

	private static void leaves(FxScene x, int count, float far, float alpha) {
		x.paint("leaf", p -> {
			for (int i = 0; i < count; i++) {
				float age = (x.time / (26 + 14 * hash(i, 1)) + hash(i, 2)) % 1;
				double a = hash(i, 3) * TAU + age * 1.4;
				double at = far * Math.sqrt(hash(i, 4));
				float size = 0.09F + 0.06F * hash(i, 5);
				p.sprite(Math.cos(a) * at, 0.1 + 1.6 * age, Math.sin(a) * at, size, size, i + x.time * 0.12F, alpha * (float) Math.sin(age * Math.PI));
			}
		});
	}

	/** 덩굴 올가미: 판정 범위에서 덩굴이 솟아 얽는다 */
	private static void snare(FxScene x) {
		float fade = x.fade(1, 10);
		float grow = easeOut(x.time / 7);
		x.paint("shatter", p -> p.tint(0xB89A6A).floor(0, 0.05, 0, x.r, x.r * grow, x.s.seed, 0.9F * fade));
		x.pool(0x5FBF3A, x.r, x.r * grow, 0.55F * fade);
		x.paint("vine", p -> {
			for (int i = 0; i < 26; i++) {
				boolean rim = i < 16;
				double a = (i + 0.4 * hash(i, 1)) / (rim ? 16 : 10) * TAU;
				float far = x.r * (rim ? 0.97F : 0.55F);
				tendril(p, a, far, (1.0F + 1.1F * hash(i, 2)) * grow, (hash(i, 3) - 0.5) * 2.4, 0.20F, fade);
			}
		});
		leaves(x, 34, x.r, fade);
		x.dust(0x7A6A4A, 24, x.r, 16, 0.5F, 0.6F);
	}

	/** 가시덤불 방벽: 몸을 둘러싸고 자란 가시 */
	private static void bramble(FxScene x) {
		float fade = x.fade(3, 10);
		float grow = easeOut(x.time / 8);
		float pulse = x.time % 20 < 6 ? 1 + 0.12F * (1 - x.time % 20 / 6) : 1;
		x.paint("vine", p -> {
			p.tint(0xC98A78);
			for (int k = 0; k < 3; k++) {
				float far = x.r * (1 - 0.2F * k) * pulse;
				Vec3[] way = new Vec3[49];
				for (int i = 0; i < way.length; i++) {
					double a = i / 48.0 * TAU;
					way[i] = new Vec3(Math.cos(a) * far * (0.96 + 0.05 * Math.sin(a * 7 + k)), (0.3 + 0.25 * Math.sin(a * 5 + k * 2)) * grow, Math.sin(a) * far * (0.96 + 0.05 * Math.sin(a * 7 + k)));
				}
				p.strand(way, t -> 0.11F, x.r * 5F, 0, t -> fade);
			}
		});
		x.paint("metal", p -> {
			// 가시
			p.tint(0xB06A4C);
			for (int i = 0; i < 44; i++) {
				double a = (i + hash(i, 1)) / 44 * TAU;
				double far = x.r * (0.62 + 0.36 * hash(i, 2)) * pulse;
				Vec3 lean = new Vec3(Math.cos(a) * 0.9 + (hash(i, 3) - 0.5), 1, Math.sin(a) * 0.9 + (hash(i, 4) - 0.5));
				float tall = (0.45F + 0.45F * hash(i, 5)) * grow;
				p.crystal(new Vec3(Math.cos(a) * far, 0, Math.sin(a) * far), lean, tall, 0.07F, fade);
			}
		});
		leaves(x, 16, x.r, 0.9F * fade);
	}

	/** 고슴도치: 몸에서 사방으로 튀어나갔다 사라지는 가시 */
	private static void thorns(FxScene x) {
		float out = easeOut(x.time / 4);
		float gone = Math.clamp((x.s.lifetime - x.time) / 4, 0F, 1F);
		x.paint("metal", p -> {
			p.tint(0xD9C7A4);
			for (int i = 0; i < 34; i++) {
				double a = i * 2.39996;
				double up = -0.25 + 0.95 * hash(i, 1);
				Vec3 dir = new Vec3(Math.cos(a), up, Math.sin(a)).normalize();
				p.crystal(new Vec3(0, 1, 0).add(dir.scale(0.4 + (x.r - 1.0) * out)), dir, 0.75F, 0.05F, gone * x.own(0.7F));
			}
		});
		x.paint("pressure", p -> p.tint(0xE9DCC0).ring(x.r * 0.6F * out, x.r * out, 0.5F, 3, 0, 0.7F * gone));
	}

	/** 독 안개 */
	private static void poison(FxScene x) {
		float fade = x.fade(3, 14);
		float out = x.r * easeOut(x.time / 7);
		x.paint("smoke", p -> p.tint(0x6FBF2E).cloud(34, i -> {
			double part = Math.sqrt((i + 0.5) / 34);
			double a = i * 2.39996 + x.time * 0.015;
			return new FxPen.Puff(Math.cos(a) * out * part, 0.35 + 0.8 * hash(i, 1), Math.sin(a) * out * part, 0.7F + 0.5F * hash(i, 2), i + x.time * 0.015F, 0.55F * fade);
		}));
		bubbles(x, 26, out, fade);
		x.paint("skull", p -> {
			for (int i = 0; i < 3; i++) {
				float age = (x.time / 26 + i / 3F) % 1;
				double a = i * 2.1;
				p.tint(0xC6FF7A).sprite(Math.cos(a) * out * 0.4, 0.7 + 1.3 * age, Math.sin(a) * out * 0.4, 0.28F, 0.28F, 0.2F * (float) Math.sin(x.time * 0.2 + i), (float) Math.sin(age * Math.PI) * fade);
			}
		});
	}

	private static void bubbles(FxScene x, int count, float far, float alpha) {
		x.paint("bubble", p -> {
			p.tint(0x9BE84A);
			for (int i = 0; i < count; i++) {
				float age = (x.time / (14 + 10 * hash(i, 11)) + hash(i, 12)) % 1;
				double a = hash(i, 13) * TAU;
				double at = far * Math.sqrt(hash(i, 14));
				float size = (0.05F + 0.09F * hash(i, 15)) * (0.5F + age);
				p.sprite(Math.cos(a) * at, 0.1 + 1.5 * age, Math.sin(a) * at, size, size, 0, alpha * Math.min(1, (1 - age) * 5));
			}
		});
	}

	/** 독 칼날이 스민 자리 */
	private static void sting(FxScene x) {
		float gone = 1 - x.life;
		x.paint("skull", p -> p.tint(0xB4F25C).sprite(0, 0.55 + 0.5 * easeOut(x.life), 0, 0.34F * easeOut(x.time / 3), 0.34F * easeOut(x.time / 3), 0, gone));
		x.sparks("bubble", 0x9BE84A, 12, 3, 0.2, 0.12, 0.16, 0.03, 0.07F, 1.8F, 11);
	}

	/** 꿀벌 군주: 벌집 무늬 막과 꿀 방울 */
	private static void honey(FxScene x) {
		float gone = 1 - x.life;
		x.paint("shell", p -> p.tint(0xFFB21E).dome(0, 0.95, 0, x.r * (0.6F + 0.5F * easeOut(x.time / 6)), 1.05F, 2, x.time * 0.03F, 0, 1, 0.35F * gone * x.own(0.3F), gone * x.own(0.4F)));
		x.sparks("bubble", 0xFFC23A, 24, 3, 1.2, 0.12, 0.16, 0.02, 0.11F, 1.4F, 18);
		x.paint("pressure", p -> p.tint(0xFFD45C).ring(x.r * 0.8F * easeOut(x.time / 6), x.r * 1.5F * easeOut(x.time / 6), 0.08F, 3, 0, gone));
	}

	/** 미끼: 고기 위로 피어오르는 냄새 */
	private static void bait(FxScene x) {
		float fade = x.fade(5, 10);
		x.paint("smoke", p -> p.tint(0xFFC9A0).cloud(12, i -> {
			float age = (x.time / 34 + i / 12F) % 1;
			double a = age * 5 + i;
			return new FxPen.Puff(Math.cos(a) * 0.22 * (1 + age), 0.25 + 1.5 * age, Math.sin(a) * 0.22 * (1 + age), 0.16F + 0.20F * age, i + age, 0.6F * fade * (float) Math.sin(age * Math.PI));
		}));
		x.paint("rune_band", p -> {
			float age = x.time / 30 % 1;
			p.tint(0xFFB070).wall(x.r * (0.6F + 2.4F * age), 0.05F, x.r * (0.6F + 2.4F * age), 0.18F, 2, 0, fade * (1 - age));
		});
	}
}