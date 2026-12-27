package com.mayhem.client.fx;

import static com.mayhem.client.fx.FxScene.TAU;
import static com.mayhem.client.fx.SkillFxWater.easeOut;
import static com.mayhem.client.fx.SkillFxWater.hash;

import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.world.phys.Vec3;

/** 어둠과 공허: 검보랏빛 틈, 연기, 넋 */
final class FxShadow {
	private static final int VIOLET = 0xA85CFF;

	private FxShadow() {
	}

	static void add(Map<String, Consumer<FxScene>> book) {
		book.put("void_gate", FxShadow::gate);
		book.put("shadow_puff", x -> puff(x, 0x2B2438));
		book.put("smoke_bomb", FxShadow::bomb);
		book.put("void_burst", FxShadow::burst);
		book.put("phase_shift", FxShadow::phase);
		book.put("soul", FxShadow::soul);
		book.put("ink_burst", FxShadow::ink);
		book.put("arrival", FxShadow::arrival);
	}

	/** 순간이동의 틈: 세로로 벌어졌다 닫힌다 */
	private static void gate(FxScene x) {
		float open = (float) Math.sin(Math.PI * Math.clamp(x.life * 1.1F, 0F, 1F));
		x.paint("rift", p -> p.tint(0xC9A2FF).sprite(0, 1.3, 0, x.r * 0.75F * open, x.r * (0.55F + 0.35F * open), 0, Math.min(1, open * 1.6F) * x.own(0.3F)));
		x.paint("sigil_arcane", p -> p.tint(VIOLET).floor(0, 0.07, 0, x.r * 1.2F, x.r * 1.2F * easeOut(x.time / 4), -x.time * 0.12F, open));
		x.paint("wisp", p -> {
			p.tint(0xC79BFF);
			for (int i = 0; i < 14; i++) {
				float age = Math.clamp((x.time - 4 * hash(i, 1)) / 10, 0F, 1F);
				double a = hash(i, 2) * TAU + age * 3;
				double far = x.r * (1.5 * (1 - age) + 0.1);
				double y = 0.2 + 1.7 * hash(i, 3);
				p.streak(Math.cos(a) * far, y + (1.05 - y) * age, Math.sin(a) * far, -Math.cos(a) - Math.sin(a), 0, -Math.sin(a) + Math.cos(a), 0.11F, 2.4F, (float) Math.sin(age * Math.PI));
			}
		});
	}

	/** 그 자리에서 터지는 짙은 연기 */
	private static void puff(FxScene x, int color) {
		x.paint("smoke", p -> p.tint(color).cloud(20, i -> {
			float age = Math.clamp(x.time / (x.s.lifetime * (0.6F + 0.4F * hash(i, 1))), 0F, 1F);
			double a = hash(i, 2) * TAU;
			double far = x.r * (0.15 + 0.85 * easeOut(age)) * hash(i, 3);
			return new FxPen.Puff(Math.cos(a) * far, 0.2 + 1.6 * hash(i, 4) + 0.4 * age, Math.sin(a) * far, x.r * (0.32F + 0.35F * age), i + age, 0.92F * (1 - age * age) * x.own(0.25F));
		}));
		x.paint("wisp", p -> {
			p.tint(VIOLET);
			for (int i = 0; i < 9; i++) {
				float age = Math.clamp(x.time / 12, 0F, 1F);
				double a = i / 9.0 * TAU + 0.5 * hash(i, 5);
				double far = x.r * (0.3 + 1.1 * easeOut(age));
				p.streak(Math.cos(a) * far, 0.4 + 1.2 * hash(i, 6), Math.sin(a) * far, Math.cos(a), 0.2, Math.sin(a), 0.09F, 2.6F, 1 - age);
			}
		});
	}

	/** 연막탄: 판정 범위를 채우는 구름이 낮게 깔린다 */
	private static void bomb(FxScene x) {
		float out = x.r * easeOut(x.time / 9);
		float fade = x.fade(2, 22);
		int count = 74;
		x.paint("smoke", p -> p.tint(0x8C909B).cloud(count, i -> {
			double part = Math.sqrt((i + 0.5) / count);
			double a = i * 2.39996 + x.time * 0.008;
			float size = 1.15F + 0.7F * hash(i, 1);
			return new FxPen.Puff(Math.cos(a) * out * 0.93 * part, 0.5 + 1.5 * hash(i, 2) * (1.15 - part) + 0.15 * Math.sin(x.time * 0.05 + i), Math.sin(a) * out * 0.93 * part, size * (0.4F + 0.6F * easeOut(x.time / 9)), i + x.time * 0.012F, 0.72F * fade * x.own(0.28F) * x.above(12, 0.5F));
		}));
		x.dust(0x6E7280, 26, x.r, 22, 0.9F, 0.8F * x.own(0.35F));
	}

	/** 공허 폭발: 한 점으로 오므라들었다가 터진다 */
	private static void burst(FxScene x) {
		float pull = Math.clamp(x.time / 3, 0F, 1F);
		float out = x.r * easeOut((x.time - 2) / 6);
		float gone = Math.clamp((x.s.lifetime - x.time) / 8, 0F, 1F);
		x.paint("veil", p -> p.tint(0x7A2BE0).dome(0, 0.9, 0, x.time < 3 ? x.r * (1 - 0.8F * pull) : out, 0.85F, 3, x.time * 0.05F, 0, 1, 0.10F * gone, 0.95F * gone));
		x.paint("scorch", p -> p.tint(0x9B6BFF).floor(0, 0.05, 0, x.r, out, x.s.seed, 0.9F * gone));
		x.paint("pressure", p -> p.tint(0xC58BFF).ring(out * 0.6F, out, 0.1F, 3, 0, gone));
		puff(x, 0x3A2358);
		x.sparks("spark", 0xD2A4FF, 26, 4, 0.9, 0.34, 0.2, 0, 0.055F, 4.5F, 12);
	}

	/** 위상 이동: 몸이 있던 자리의 윤곽이 위로 흩어진다(따라가지 않아 위치를 알리지 않는다) */
	private static void phase(FxScene x) {
		float gone = 1 - x.life;
		x.paint("veil", p -> {
			p.tint(0x9A6BFF).dome(0, 0.95, 0, x.r * (0.55F + 0.5F * x.life), 1.6F, 4, x.time * 0.06F, 0, 1, 0.8F * gone, gone);
			p.tint(0x6FE6FF).dome(0, 0.95 + 0.4 * x.life, 0, x.r * (0.45F + 0.3F * x.life), 1.8F, 4, -x.time * 0.08F, 0, 1, 0.7F * gone, gone);
		});
		x.paint("sigil_arcane", p -> p.tint(0x7FD8FF).floor(0, 0.07, 0, x.r * 1.3F, x.r * 1.3F * easeOut(x.time / 5), x.time * 0.1F, gone));
		x.paint("rune_band", p -> {
			for (int k = 0; k < 4; k++) {
				float y = 0.15F + 0.5F * k + 0.8F * x.life;
				p.tint(k % 2 == 0 ? 0xB48CFF : 0x7FE8FF).wall(x.r * 0.6F, y, x.r * 0.6F, y + 0.22F, 1, x.time * (k % 2 == 0 ? 0.03F : -0.03F), gone * x.own(0.4F));
			}
		});
		x.paint("wisp", p -> {
			p.tint(0xC9B0FF);
			for (int i = 0; i < 18; i++) {
				float age = Math.clamp((x.time - 6 * hash(i, 1)) / 14, 0F, 1F);
				double a = hash(i, 2) * TAU;
				double far = x.r * (0.3 + 0.35 * age);
				p.streak(Math.cos(a) * far, 0.3 + 1.4 * hash(i, 3) + 1.4 * age, Math.sin(a) * far, 0, 1, 0, 0.09F, 2.6F, (float) Math.sin(age * Math.PI));
			}
		});
	}

	/** 영혼 흡수: 푸른 넋이 몸으로 빨려 든다 */
	private static void soul(FxScene x) {
		x.paint("wisp", p -> {
			for (int i = 0; i < 9; i++) {
				float age = Math.clamp((x.time - 4 * hash(i, 1)) / (x.s.lifetime - 4F), 0F, 1F);
				double a = hash(i, 2) * TAU + age * 4;
				double far = x.r * 1.9 * (1 - age) + 0.15;
				double y = 0.3 + 1.8 * hash(i, 3);
				p.tint(i % 2 == 0 ? 0x62E8E0 : 0xD6FFFB).streak(Math.cos(a) * far, y + (1.1 - y) * age, Math.sin(a) * far, -Math.cos(a) - Math.sin(a) * 1.2, 0.1, -Math.sin(a) + Math.cos(a) * 1.2, 0.12F, 2.4F,
						(float) Math.sin(age * Math.PI) * x.own(0.7F));
			}
		});
		x.paint("veil", p -> p.tint(0x4FDCD4).dome(0, 0.95, 0, x.r * 0.75F, 1.4F, 2, x.time * 0.05F, 0, 1, 0, 0.75F * (float) Math.sin(x.life * Math.PI) * x.own(0.4F)));
	}

	/** 먹물 주머니: 판정 범위로 튀는 먹 */
	private static void ink(FxScene x) {
		float out = x.r * easeOut(x.time / 7);
		float gone = Math.clamp((x.s.lifetime - x.time) / 10, 0F, 1F);
		x.paint("blood_splat", p -> p.tint(0x1C1430).floor(0, 0.05, 0, x.r, out, x.s.seed, gone));
		puff(x, 0x14101C);
		x.paint("blood_drop", p -> {
			p.tint(0x20183A);
			for (int i = 0; i < 60; i++) {
				double a = hash(i, 1) * TAU;
				double push = x.r * (0.03 + 0.06 * hash(i, 2));
				double up = 0.2 + 0.25 * hash(i, 3);
				double y = 0.9 + up * x.time - 0.024 * x.time * x.time;
				if (y > 0) {
					p.streak(Math.cos(a) * push * x.time, y, Math.sin(a) * push * x.time, Math.cos(a) * push, up - 0.048 * x.time, Math.sin(a) * push, 0.10F + 0.12F * hash(i, 4), 1.8F, gone);
				}
			}
		});
	}

	/** 무언가 놓이거나 나타난 자리: 밝은 먼지와 반짝임 */
	private static void arrival(FxScene x) {
		x.dust(0xD8CDB8, 14, x.r, x.s.lifetime, 0.45F, 0.8F);
		x.paint("pressure", p -> p.tint(0xFFF0C8).ring(x.r * 0.6F * easeOut(x.time / 6), x.r * 1.1F * easeOut(x.time / 6), 0.08F, 2, 0, 1 - x.life));
		x.sparks("glint", 0xFFE9A8, 12, 3, 0.4, 0.08, 0.12, 0, 0.12F, 1, 14);
	}
}