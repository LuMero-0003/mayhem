package com.mayhem.client.fx;

import static com.mayhem.client.fx.FxScene.TAU;
import static com.mayhem.client.fx.SkillFxWater.easeOut;
import static com.mayhem.client.fx.SkillFxWater.hash;

import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.world.phys.Vec3;

/** 신성: 금빛 문양과 빛기둥, 깃털 */
final class FxHoly {
	static final int GOLD = 0xFFC93E;
	static final int PALE = 0xFFF3C8;
	/** 종의 옆모습: 위에서 아래로 반지름 */
	private static final float[] BELL = {0.02F, 0.26F, 0.38F, 0.42F, 0.45F, 0.48F, 0.53F, 0.62F, 0.80F, 0.86F};

	private FxHoly() {
	}

	static void add(Map<String, Consumer<FxScene>> book) {
		book.put("divine", FxHoly::divine);
		book.put("heal_bell", FxHoly::bell);
	}

	/** 발밑의 문양, 위로 사라지는 빛기둥 */
	static void circle(FxScene x, String sigil, int color, float r, float high, float alpha) {
		float grow = easeOut(x.time / 5);
		x.paint(sigil, p -> p.tint(color).floor(0, 0.07, 0, r, r * grow, x.time * 0.03F, alpha));
		if (high > 0) {
			x.paint("shaft", p -> p.tint(color).wall(r * 0.95F, 0.05F, r, high * grow, Math.max(1, Math.round(r)), x.time * 0.004F, 0.85F * alpha));
		}
	}

	/** 흩날리며 떨어지는 깃털 */
	static void feathers(FxScene x, int count, float from, float to, float high, float alpha) {
		x.paint("feather", p -> {
			p.tint(PALE);
			for (int i = 0; i < count; i++) {
				float age = Math.clamp((x.time - 3 * hash(i, 1)) / (x.s.lifetime - 3), 0F, 1F);
				double a = hash(i, 2) * TAU + 0.6 * age;
				double far = from + (to - from) * easeOut(age * 1.4F) * (0.5 + 0.5 * hash(i, 3));
				double y = high * (0.7 + 0.3 * hash(i, 4)) - age * high * 0.6;
				float size = 0.10F + 0.07F * hash(i, 5);
				p.sprite(Math.cos(a) * far, y, Math.sin(a) * far, size, size * 2, (float) (Math.sin(x.time * 0.25 + i) * 0.8 + i), alpha * Math.min(1, Math.min(age * 6, (1 - age) * 3)));
			}
		});
	}

	/** 신성의 의지: 육각 보호막과 내려온 빛 */
	private static void divine(FxScene x) {
		float fade = x.fade(2, 6);
		float r = x.r * (0.6F + 0.4F * easeOut(x.time / 4));
		circle(x, "sigil_holy", GOLD, x.r * 1.45F, 2.6F, fade);
		float seen = fade * x.own(0.35F);
		x.paint("shell", p -> p.tint(GOLD).dome(0, 0.95, 0, r, 1.06F, 2, x.time * 0.03F, 0, 1, 0.40F * seen, 1.1F * seen));
		x.paint("veil", p -> p.tint(0xFFB52E).dome(0, 0.95, 0, r * 1.02F, 1.06F, 2, -x.time * 0.04F, 0, 1, 0.20F * seen, 0.5F * seen));
		feathers(x, 12, 0.5F, x.r * 1.5F, 2.4F, fade);
		x.sparks("glint", PALE, 14, 7, 0.9, 0.09, 0.05, 0, 0.13F, 1, 14);
	}

	/** 머리 위에서 흔들리는 금종과, 울릴 때마다 판정 끝까지 번지는 빛의 물결 */
	private static void bell(FxScene x) {
		float fade = x.fade(3, 7);
		circle(x, "sigil_holy", GOLD, x.r * 0.42F, 0, fade);
		x.paint("shaft", p -> {
			for (int k = 0; k < 3; k++) {
				float age = (x.time - k * 4) / 11;
				if (age <= 0 || age > 1.3F) {
					continue;
				}
				float far = x.r * easeOut(age);
				float alpha = Math.clamp((1.3F - age) * 2, 0F, 1F) * (1 - 0.22F * k);
				p.tint(k == 1 ? PALE : GOLD).wall(far * 0.985F, 0.03F, far, 1.15F, Math.round(x.r), 0.2F * k, alpha);
				p.ring(far, Math.max(0, far - 1.6F), 0.08F, Math.round(x.r), 0.4F * k, alpha * 0.8F);
			}
		});
		float swing = 0.42F * (float) Math.sin(x.time * 0.62F) * Math.clamp(1.2F - x.life, 0F, 1F);
		float size = 0.95F * easeOut(x.time / 4);
		float c = (float) Math.cos(swing);
		float n = (float) Math.sin(swing);
		x.paint("metal", p -> p.tint(0xFFC23A).grid(28, 18, (u, t) -> {
			float q = t * (BELL.length - 1);
			int at = Math.min(BELL.length - 2, (int) q);
			float wide = (BELL[at] + (BELL[at + 1] - BELL[at]) * (q - at)) * size;
			float down = -1.25F * t * size;
			float px = (float) Math.cos(u * TAU) * wide;
			return new float[] {px * c - down * n, 4.1F + px * n + down * c, (float) Math.sin(u * TAU) * wide, u * 2, t, 0.96F * fade};
		}));
		x.shine("halo", p -> p.tint(0xFFB030).sprite(0, 3.4, 0, 2.2F, 2.2F, 0, 0.55F * fade));
		x.paint("plus", p -> {
			for (int i = 0; i < 40; i++) {
				float age = Math.clamp((x.time - 8 * hash(i, 11)) / 14, 0F, 1F);
				double a = hash(i, 12) * TAU;
				double far = x.r * 0.94 * Math.sqrt(hash(i, 13));
				float size2 = 0.10F + 0.09F * hash(i, 14);
				p.tint(i % 3 == 0 ? 0xFFF0B0 : 0x6BE36A).sprite(Math.cos(a) * far, 0.3 + 1.7 * age, Math.sin(a) * far, size2, size2, 0, (float) Math.sin(age * Math.PI));
			}
		});
	}
}