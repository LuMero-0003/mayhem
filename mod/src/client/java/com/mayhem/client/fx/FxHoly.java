package com.mayhem.client.fx;

import static com.mayhem.client.fx.FxScene.TAU;
import static com.mayhem.client.fx.SkillFxWater.easeOut;
import static com.mayhem.client.fx.SkillFxWater.hash;

import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.world.phys.Vec3;

/** 신성: 문양과 빛기둥, 깃털 */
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
		book.put("blessing", FxHoly::blessing);
		book.put("mending_mist", FxHoly::mist);
		book.put("second_wind", FxHoly::revive);
		book.put("heal_touch", FxHoly::touch);
	}

	/** 발밑의 문양, 위로 사라지는 빛기둥 */
	static void circle(FxScene x, String sigil, int color, float r, float high, float alpha) {
		float grow = easeOut(x.time / 5);
		x.paint(sigil, p -> p.tint(color).floor(0, 0.07, 0, r, r * grow, x.time * 0.03F, alpha));
		if (high > 0) {
			x.paint("shaft", p -> p.tint(color).wall(r * 0.95F, 0.05F, r, high * grow, Math.max(1, Math.round(r)), x.time * 0.004F, 0.85F * alpha));
		}
	}
	/** 발밑에 고인 빛, 위로 사라지는 빛기둥 */
	static void light(FxScene x, int color, float r, float high, float alpha) {
		float grow = easeOut(x.time / 5);
		x.pool(color, r, r * grow, alpha);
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

	/** 축복: 하늘에서 내려온 빛기둥과 깃털 */
	private static void blessing(FxScene x) {
		float fade = x.fade(3, 9);
		light(x, GOLD, x.r * 0.98F, 0, 0.9F * fade);
		float down = 1 - easeOut(x.time / 8);
		x.paint("shaft", p -> {
			for (int i = 0; i < 9; i++) {
				double a = i * 2.39996;
				double far = i == 0 ? 0 : x.r * (0.35 + 0.5 * hash(i, 1));
				float wide = (i == 0 ? 0.8F : 0.4F) * fade;
				double cx = Math.cos(a) * far;
				double cz = Math.sin(a) * far;
				float low = 6 * down;
				p.tint(i % 2 == 0 ? GOLD : PALE).grid(20, 3, (u, t) -> new float[] {(float) (cx + Math.cos(u * TAU) * wide), low + 6 * t, (float) (cz + Math.sin(u * TAU) * wide), u * 2 + x.time * 0.01F, 0.01F + 0.96F * t, 0.8F * fade});
			}
		});
		feathers(x, 44, 1, x.r, 4.2F, fade);
	}

	/** 치유의 안개: 판정 범위에 낮게 깔린 초록빛 안개 */
	private static void mist(FxScene x) {
		float fade = x.fade(8, 16);
		float r = x.r * easeOut(x.time / 10);
		x.pool(0x8FE89A, x.r, r, 0.7F * fade);
		flowers(x, 46, r, fade);
		x.paint("shaft", p -> p.tint(0x8BE79A).wall(r, 0.03F, r, 0.7F, Math.round(x.r), x.time * 0.002F, 0.8F * fade));
		x.paint("smoke", p -> p.tint(0xC9F5CF).cloud(40, i -> {
			double part = Math.sqrt((i + 0.5) / 40);
			double a = i * 2.39996 + x.time * 0.008;
			return new FxPen.Puff(Math.cos(a) * r * 0.92 * part, 0.3 + 0.35 * hash(i, 1), Math.sin(a) * r * 0.92 * part, 0.9F + 0.5F * hash(i, 2), i + x.time * 0.01F, 0.17F * fade);
		}));
		x.paint("plus", p -> {
			for (int i = 0; i < 26; i++) {
				float age = (x.time / (26 + 12 * hash(i, 3)) + hash(i, 4)) % 1;
				double a = hash(i, 5) * TAU;
				double far = r * 0.92 * Math.sqrt(hash(i, 6));
				float size = 0.09F + 0.07F * hash(i, 7);
				p.tint(i % 3 == 0 ? 0xF4FFE0 : 0x54D66A).sprite(Math.cos(a) * far, 0.2 + 1.8 * age, Math.sin(a) * far, size, size, 0, (float) Math.sin(age * Math.PI) * fade);
			}
		});
	}

	/** 범위 안에 돋아났다 지는 꽃 */
	private static void flowers(FxScene x, int count, float r, float fade) {
		x.paint("flower", p -> {
			for (int i = 0; i < count; i++) {
				double far = x.r * 0.95 * Math.sqrt((i + 0.5) / count);
				double a = i * 2.39996;
				float grow = easeOut((x.time - 2 - 10 * (float) far / x.r) / 8) * Math.clamp((r - (float) far) * 4, 0F, 1F);
				if (grow <= 0) {
					continue;
				}
				float size = (0.26F + 0.14F * hash(i, 21)) * grow;
				p.cell(i & 3, Math.cos(a) * far, size, Math.sin(a) * far, size, 0.12F * (float) Math.sin(x.time * 0.1 + i), fade);
			}
		});
	}

	/** 기사회생: 아래에서 차오르는 금빛과 초록 십자 */
	private static void revive(FxScene x) {
		float fade = x.fade(2, 10);
		light(x, GOLD, x.r * 1.2F, 0, fade);
		x.helix(GOLD, 2, x.r * 0.75F, 0.05, 2.2, 0.16F, 0.22F, fade * x.own(0.45F));
		x.helix(0x7FF08E, 2, x.r * 0.55F, 0.05, 1.9, 0.12F, -0.18F, fade * x.own(0.4F));
		x.sparks("plus", 0x6BE36A, 16, 3, 0.4, 0.07, 0.10, 0, 0.12F, 1, 20);
		x.sparks("glint", PALE, 12, 6, 1, 0.09, 0.08, 0, 0.12F, 1, 16);
	}

	/** 회복이 닿은 순간 */
	private static void touch(FxScene x) {
		x.paint("plus", p -> {
			for (int i = 0; i < 6; i++) {
				float age = Math.clamp((x.time - 4 * hash(i, 1)) / 10, 0F, 1F);
				double a = i / 6.0 * TAU + hash(i, 2);
				p.tint(i % 3 == 0 ? 0xF0FFD8 : 0x58DB6A).sprite(Math.cos(a) * x.r * 0.7, 0.5 + 1.3 * age, Math.sin(a) * x.r * 0.7, 0.12F, 0.12F, 0, (float) Math.sin(age * Math.PI) * x.own(0.6F));
			}
		});
		x.paint("rune_band", p -> p.tint(0x7FE88C).wall(x.r * 0.8F, 1.8F * x.life, x.r * 0.8F, 1.8F * x.life + 0.22F, 1, x.time * 0.02F, (float) Math.sin(x.life * Math.PI) * x.own(0.4F)));
	}
}
