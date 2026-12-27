package com.mayhem.client.fx;

import static com.mayhem.client.fx.FxScene.TAU;
import static com.mayhem.client.fx.SkillFxWater.easeOut;
import static com.mayhem.client.fx.SkillFxWater.hash;

import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.world.phys.Vec3;

/** 얼음: 번지는 성에, 솟는 결정, 눈발 */
final class FxFrost {
	private FxFrost() {
	}

	static void add(Map<String, Consumer<FxScene>> book) {
		book.put("frost_zone", FxFrost::zone);
		book.put("blizzard", FxFrost::blizzard);
		book.put("ice_shell", FxFrost::shell);
		book.put("ice_break", FxFrost::shatter);
		book.put("freeze_hit", FxFrost::hit);
	}

	/** 둘레를 따라 바깥으로 기운 결정 무리 */
	static void spikes(FxScene x, int count, float far, float tall, float alpha) {
		x.paint("ice", p -> {
			for (int i = 0; i < count; i++) {
				double a = (i + 0.5 * hash(i, 31)) / count * TAU;
				float high = tall * (0.45F + 0.75F * hash(i, 32));
				double at = far * (0.965 + 0.05 * hash(i, 33));
				Vec3 lean = new Vec3(Math.cos(a) * (0.15 + 0.5 * hash(i, 34)), 1, Math.sin(a) * (0.15 + 0.5 * hash(i, 34))).add((hash(i, 35) - 0.5) * 0.4, 0, (hash(i, 36) - 0.5) * 0.4);
				p.crystal(new Vec3(Math.cos(a) * at, -0.08, Math.sin(a) * at), lean, high, high * 0.17F + 0.03F, alpha);
			}
		});
	}

	/** 넓은 지대: 안은 비워 두고 둘레만 얼린다(2026-12-13 요청) */
	private static void zone(FxScene x) {
		float fade = x.fade(4, 20);
		float r = x.r * easeOut(x.time / 12);
		float wide = Math.min(1.9F, x.r * 0.3F);
		x.paint("frost_edge", p -> p.ring(r - wide, r + 0.05F, 0.07F, Math.round(x.r * 0.75F), 0, 0.95F * fade));
		spikes(x, Math.round(x.r * 3.4F), r, 0.75F * easeOut((x.time - 6) / 8), fade);
		x.paint("smoke", p -> p.tint(0xDDF1FC).cloud(Math.round(x.r * 3), i -> {
			double a = (i + hash(i, 41)) / Math.round(x.r * 3) * TAU + x.time * 0.004;
			double far = r - 0.2 - 0.8 * hash(i, 42);
			return new FxPen.Puff(Math.cos(a) * far, 0.25 + 0.15 * Math.sin(x.time * 0.06 + i), Math.sin(a) * far, 0.6F + 0.4F * hash(i, 43), i + x.time * 0.01F, 0.30F * fade);
		}));
		flakes(x, Math.round(x.r * 5), r * 0.7F, r, 2.4F, fade);
	}

	private static void flakes(FxScene x, int count, float from, float to, float high, float alpha) {
		x.paint("flake", p -> {
			p.flat();
			for (int i = 0; i < count; i++) {
				float age = (x.time / (34 + 20 * hash(i, 51)) + hash(i, 52)) % 1;
				double a = hash(i, 53) * TAU + x.time * 0.012;
				double far = from + (to - from) * hash(i, 54);
				float size = 0.05F + 0.07F * hash(i, 55);
				p.sprite(Math.cos(a) * far + 0.2 * Math.sin(x.time * 0.1 + i), high * (1 - age) + 0.05, Math.sin(a) * far, size, size, x.time * 0.06F + i, alpha * Math.min(1, Math.min(age, 1 - age) * 7));
			}
		});
	}

	/** 얼어붙은 바닥 위로 눈발이 휘감고, 머리 위에 눈구름이 돈다 */
	private static void blizzard(FxScene x) {
		float fade = x.fade(5, 10);
		float r = x.r;
		x.paint("frost", p -> p.floor(0, 0.06, 0, r * 1.04F, r * 1.04F * easeOut(x.time / 9), x.s.seed, 0.95F * fade));
		x.paint("frost_edge", p -> p.ring(r - 1.1F, r + 0.04F, 0.09F, 3, 0, 0.9F * fade));
		spikes(x, 26, r * easeOut(x.time / 7), 1.25F * easeOut((x.time - 2) / 8), fade);
		x.paint("snow", p -> {
			p.flat();
			for (int k = 0; k < 4; k++) {
				float far = r * (0.98F - 0.21F * k);
				float high = 4.3F - 0.3F * k;
				float turn = -x.time * (0.022F + 0.008F * k) + k * 0.3F;
				float alpha = (0.80F - 0.10F * k) * fade;
				float shift = k * 0.4F - x.time * 0.012F;
				p.tint(k % 2 == 0 ? 0xFFFFFF : 0xD6ECFA).grid(56, 6, (u, t) -> FxPen.round(u, far * (0.94F + 0.10F * t), high * t, u * 3 + turn - t * 0.5F, t * 1.3F + shift,
						alpha * Math.clamp((1 - t) * 3, 0F, 1F) * Math.min(1, 0.35F + t * 4)));
			}
		});
		x.paint("smoke", p -> {
			p.tint(0xEAF6FD).cloud(26, i -> {
				double a = (i + hash(i, 61)) / 26 * TAU - x.time * 0.07;
				double far = r * (0.45 + 0.5 * hash(i, 62));
				return new FxPen.Puff(Math.cos(a) * far, 0.35 + 0.4 * hash(i, 63), Math.sin(a) * far, 0.8F + 0.6F * hash(i, 64), i + x.time * 0.04F, 0.45F * fade);
			});
			p.tint(0xBFD0DE).cloud(30, i -> {
				double part = Math.sqrt((i + 0.5) / 30);
				double a = i * 2.4 - x.time * 0.05;
				return new FxPen.Puff(Math.cos(a) * r * part, 4.4 + 0.5 * hash(i, 66) * (1.4 - part), Math.sin(a) * r * part, (1.0F + 0.5F * hash(i, 67)) * easeOut(x.time / 7), i, 0.85F * fade);
			});
		});
		flakes(x, 60, 0, r, 4, fade);
	}

	/** 얼음 껍질: 몸을 가둔 결정 덩어리 */
	private static void shell(FxScene x) {
		float fade = x.fade(1, 2);
		float grow = easeOut(x.time / 5);
		x.paint("frost", p -> p.floor(0, 0.06, 0, x.r * 1.7F, x.r * 1.7F * grow, x.s.seed, fade));
		x.paint("ice", p -> {
			for (int i = 0; i < 13; i++) {
				double a = i * 2.39996;
				boolean tall = i < 7;
				double far = x.r * (tall ? 0.5 : 0.75);
				Vec3 lean = new Vec3(Math.cos(a) * (tall ? 0.10 : 0.55), 1, Math.sin(a) * (tall ? 0.10 : 0.55));
				float high = (tall ? 2.0F + 0.5F * hash(i, 1) : 0.8F + 0.5F * hash(i, 2)) * grow;
				p.crystal(new Vec3(Math.cos(a) * far, -0.05, Math.sin(a) * far), lean, high, tall ? 0.34F : 0.2F, 0.78F * fade * x.own(0.35F));
			}
		});
		x.paint("smoke", p -> p.tint(0xDDF3FF).cloud(10, i -> {
			double a = i / 10.0 * TAU + x.time * 0.02;
			return new FxPen.Puff(Math.cos(a) * x.r * 1.2, 0.2, Math.sin(a) * x.r * 1.2, 0.5F, i, 0.4F * fade);
		}));
	}

	/** 얼음이 깨지며 판정 범위로 파편이 튄다 */
	private static void shatter(FxScene x) {
		float out = x.r * easeOut(x.time / 6);
		float gone = Math.clamp((x.s.lifetime - x.time) / 8, 0F, 1F);
		x.paint("frost", p -> p.floor(0, 0.05, 0, x.r, out, x.s.seed, gone));
		x.paint("frost_edge", p -> p.ring(Math.max(0, out - 1), out, 0.08F, 3, 0, gone));
		x.paint("ice", p -> {
			for (int i = 0; i < 30; i++) {
				double a = i * 2.39996;
				double push = x.r * (0.05 + 0.07 * hash(i, 1));
				double up = 0.15 + 0.25 * hash(i, 2);
				double y = 0.8 + up * x.time - 0.03 * x.time * x.time;
				if (y > -0.2) {
					Vec3 dir = new Vec3(Math.cos(a + x.time * 0.3), Math.sin(x.time * 0.5 + i), Math.sin(a + x.time * 0.3));
					p.crystal(new Vec3(Math.cos(a) * push * x.time, y, Math.sin(a) * push * x.time), dir, 0.35F + 0.3F * hash(i, 3), 0.09F, gone);
				}
			}
		});
		spikes(x, 20, out, 0.7F * gone, gone);
		x.dust(0xE6F6FF, 22, x.r, x.s.lifetime, 0.6F, 0.8F);
	}

	/** 빙결: 맞은 대상의 발을 붙잡는 얼음 */
	private static void hit(FxScene x) {
		float fade = x.fade(2, 6);
		float grow = easeOut(x.time / 4);
		x.paint("frost", p -> p.floor(0, 0.05, 0, x.r * 1.4F, x.r * 1.4F * grow, x.s.seed, 0.9F * fade));
		spikes(x, 9, x.r * 0.75F, 0.85F * grow, fade);
		x.sparks("flake", 0xFFFFFF, 10, 3, 0.8, 0.06, 0.06, 0, 0.09F, 1, 16);
	}
}
