package com.mayhem.client.fx;

import static com.mayhem.client.fx.FxScene.TAU;
import static com.mayhem.client.fx.SkillFxWater.easeOut;
import static com.mayhem.client.fx.SkillFxWater.hash;

import java.util.Map;
import java.util.function.Consumer;

/** 시간: 청록 시계와 놋쇠 바늘 */
final class FxTime {
	static final int TEAL = 0x49D3F2;
	static final int BRASS = 0xFFD889;

	private FxTime() {
	}

	static void add(Map<String, Consumer<FxScene>> book) {
		book.put("time_stop", FxTime::stop);
		book.put("rewind", FxTime::rewind);
	}

	/** 바닥의 시계: hour·minute = 바늘의 각도 */
	static void clock(FxScene x, float r, float y, float hour, float minute, float alpha) {
		x.paint("sigil_clock", p -> p.tint(TEAL).floor(0, y, 0, r, r * easeOut(x.time / 5), 0, alpha));
		x.paint("spark", p -> {
			for (int k = 0; k < 2; k++) {
				float a = k == 0 ? hour : minute;
				float far = r * (k == 0 ? 0.48F : 0.70F);
				float wide = r * (k == 0 ? 0.060F : 0.042F);
				float c = (float) Math.cos(a);
				float n = (float) Math.sin(a);
				p.tint(BRASS).grid(1, 1, (u, t) -> new float[] {c * far * (1.1F * t - 0.1F) - n * wide * (u * 2 - 1), y + 0.03F, n * far * (1.1F * t - 0.1F) + c * wide * (u * 2 - 1), u, 1 - t, alpha});
			}
		});
	}

	/** 멈춘 시간: 바늘이 떨리며 서고, 얇은 막 안에 조각들이 떠 있다 */
	private static void stop(FxScene x) {
		float fade = x.fade(3, 6);
		float r = x.r * easeOut(x.time / 6);
		float still = 5 * easeOut(x.time / 8) + 0.03F * (float) Math.sin(x.time * 1.7F);
		clock(x, x.r * 0.98F, 0.07F, still * 0.4F, still, fade);
		x.paint("veil", p -> p.tint(0x7FE3F7).dome(0, 0, 0, r, 0.72F, 4, x.time * 0.004F, 0, 0.5F, 0.16F * fade, 0.95F * fade));
		x.paint("rune_band", p -> p.tint(BRASS).wall(r * 1.0F, 0.15F, r * 0.995F, 0.75F, 3, x.time * 0.001F, 0.9F * fade));
		x.paint("spark", p -> {
			for (int i = 0; i < 70; i++) {
				double a = hash(i, 1) * TAU;
				double far = r * Math.sqrt(hash(i, 2)) * 0.93;
				float size = 0.05F + 0.05F * hash(i, 3);
				p.tint(i % 4 == 0 ? BRASS : 0xCFF6FF).sprite(Math.cos(a) * far, 0.3 + 2.8 * hash(i, 4) * (1.1 - far / x.r), Math.sin(a) * far, size, size * 3, hash(i, 5) * TAU, 0.95F * fade);
			}
		});
		float flash = Math.clamp(1 - x.time / 7, 0F, 1F);
		x.paint("pressure", p -> p.tint(0xE6FBFF).ring(r * 0.7F, r, 0.12F, 6, 0, flash));
	}

	/** 되감기: 거꾸로 도는 시계로 빛이 빨려 들어온다 */
	private static void rewind(FxScene x) {
		float fade = x.fade(2, 6);
		clock(x, x.r * 1.25F, 0.07F, -x.time * 0.10F, -x.time * 0.75F, fade);
		x.paint("rune_band", p -> {
			for (int k = 0; k < 3; k++) {
				float age = (x.time / x.s.lifetime * 1.6F + k / 3F) % 1;
				float far = x.r * (1.25F - 0.8F * age);
				float y = 0.2F + 1.7F * age;
				p.tint(k == 1 ? BRASS : TEAL).wall(far, y, far * 0.94F, y + 0.26F, 1, x.time * 0.03F, (float) Math.sin(age * Math.PI) * fade * x.own(0.5F));
			}
		});
		x.paint("spark", p -> {
			for (int i = 0; i < 40; i++) {
				float age = (x.time / 10 + hash(i, 1)) % 1;
				double a = hash(i, 2) * TAU - age * 2.4;
				double far = x.r * 1.6 * (1 - age) + 0.25;
				double y = 0.2 + 1.7 * hash(i, 3);
				p.tint(i % 3 == 0 ? BRASS : 0xBDF1FF).streak(Math.cos(a) * far, y + (1 - y) * age * 0.5, Math.sin(a) * far, -Math.cos(a) + Math.sin(a) * 0.8, 0, -Math.sin(a) - Math.cos(a) * 0.8, 0.05F, 4.5F,
						(float) Math.sin(age * Math.PI) * fade * x.own(0.6F));
			}
		});
	}
}
