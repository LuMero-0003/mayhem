package com.mayhem.client.fx;

import static com.mayhem.client.fx.FxScene.TAU;
import static com.mayhem.client.fx.SkillFxWater.easeOut;
import static com.mayhem.client.fx.SkillFxWater.hash;

import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.world.phys.Vec3;

/** 막아 내는 것: 육각 막, 방패, 금속판, 거울 */
final class FxGuard {
	private static final int BLUE = 0x4FB4FF;
	private static final int GOLD = 0xFFC93E;
	private static final int STEEL = 0xC9D3DE;

	private FxGuard() {
	}

	static void add(Map<String, Consumer<FxScene>> book) {
		book.put("emergency_barrier", x -> snap(x, BLUE));
		book.put("aid_shield", x -> snap(x, GOLD));
		book.put("shield_charge", FxGuard::charge);
		book.put("guardian_dome", FxGuard::dome);
		book.put("shield_beacon", FxGuard::beacon);
		book.put("karma", FxGuard::karma);
		book.put("iron_will", FxGuard::iron);
		book.put("blade_ward", FxGuard::ward);
		book.put("reflect_veil", FxGuard::veil);
		book.put("guard_spark", x -> spark(x, GOLD));
		book.put("parry", x -> spark(x, 0xFFFFFF));
		book.put("plate_break", FxGuard::plate);
		book.put("guard_orbs", FxGuard::orbs);
		book.put("guard_chain", FxGuard::chain);
		book.put("last_stand", FxGuard::last);
	}

	private static void shields(FxScene x, int color, int count, float far, float size, float alpha) {
		x.paint("shield", p -> {
			for (int i = 0; i < count; i++) {
				double a = i * TAU / count + x.time * 0.12;
				p.tint(color).sprite(Math.cos(a) * far, 1.05, Math.sin(a) * far, size, size, 0, alpha);
			}
		});
	}

	/** 순식간에 맞물려 닫히는 보호막 */
	private static void snap(FxScene x, int color) {
		float close = easeOut(x.time / 5);
		float fade = x.fade(1, 10);
		float flash = Math.clamp(1 - (x.time - 4) / 6, 0F, 1F) * Math.clamp(x.time / 4, 0F, 1F);
		x.paint("shell", p -> p.tint(color).dome(0, 0.95, 0, x.r * (1.7F - 0.7F * close), 1.08F, 2, x.time * 0.02F, 0, 1, (0.25F + 0.45F * flash) * fade * x.own(0.3F), 1.1F * fade * x.own(0.4F)));
		shields(x, color, 3, x.r * (1.9F - 0.75F * close), 0.34F, fade * x.own(0.6F));
		x.pool(color, x.r * 1.3F, x.r * 1.3F, 0.8F * fade);
		if (x.time < 10) {
			float in = x.r * (2.4F - 1.2F * close);
			x.paint("pressure", p -> p.tint(color).ring(in + 0.7F, in, 0.09F, 3, 0, 1 - x.time / 10));
		}
		x.sparks("glint", 0xE8F6FF, 12, 6, 1, 0.10, 0.08, 0, 0.13F, 1, 14);
	}

	/** 보호막 발생기가 한 칸 채워질 때: 아래에서 위로 훑는 빛 */
	private static void charge(FxScene x) {
		float y = 2 * x.life;
		float gone = (float) Math.sin(x.life * Math.PI);
		x.paint("rune_band", p -> p.tint(BLUE).wall(x.r * 0.8F, y, x.r * 0.8F, y + 0.35F, 1, x.time * 0.03F, gone * x.own(0.5F)));
		x.paint("shell", p -> p.tint(BLUE).dome(0, 0.95, 0, x.r, 1.08F, 2, 0, 0, 1, 0, 0.8F * gone * x.own(0.3F)));
	}

	/** 수호의 결계: 둘레는 뚜렷하고 안은 맑은 커다란 돔 */
	private static void dome(FxScene x) {
		float fade = x.fade(5, 12);
		float r = x.r * easeOut(x.time / 7);
		x.paint("shell", p -> p.tint(0x6FC4FF).dome(0, 0, 0, r, 1, Math.max(3, Math.round(x.r)), x.time * 0.003F, 0, 0.5F, 0.13F * fade, 0.95F * fade));
		x.paint("shaft", p -> p.tint(GOLD).wall(r, 0.03F, r, 1.2F, Math.round(x.r), -x.time * 0.003F, 0.45F * fade));
		x.pool(0xFFDC82, r, r, 0.45F * fade);
	}

	/** 보호막 발생 장치: 가운데 떠 있는 수정과 주기마다 퍼지는 물결 */
	private static void beacon(FxScene x) {
		float fade = x.fade(6, 12);
		float r = x.r;
		x.pool(BLUE, 1.5F, 1.5F * easeOut(x.time / 6), fade);
		x.paint("shaft", p -> p.tint(BLUE).wall(r, 0.03F, r, 0.8F, Math.round(r), x.time * 0.002F, fade));
		x.paint("pressure", p -> p.tint(0x9AD8FF).ring(r - 0.8F, r, 0.07F, Math.round(r), 0, 0.8F * fade));
		double bob = 1.5 + 0.12 * Math.sin(x.time * 0.12);
		x.paint("ice", p -> {
			p.tint(0x9FE0FF);
			p.crystal(new Vec3(0, bob, 0), new Vec3(0, 1, 0), 0.6F, 0.22F, fade);
			p.crystal(new Vec3(0, bob, 0), new Vec3(0, -1, 0), 0.6F, 0.22F, fade);
		});
		x.paint("shaft", p -> p.tint(BLUE).wall(0.45F, 0.05F, 0.45F, 2.6F, 1, x.time * 0.01F, 0.7F * fade));
		float wave = x.time % 40 / 16;
		if (wave < 1) {
			float out = r * easeOut(wave);
			x.paint("pressure", p -> p.tint(0xBFE8FF).ring(out * 0.75F, out, 0.1F, Math.round(r * 0.6F), 0, (1 - wave) * fade));
		}
	}

	/** 인과응보: 받은 만큼 달아올라 갈라지는 땅 */
	private static void karma(FxScene x) {
		float fade = x.fade(4, 4);
		float heat = x.life;
		int color = 0xFF0000 | (int) (190 - 150 * heat) << 8 | (int) (70 - 40 * heat);
		// 맞을수록 달아오르고, 받은 힘이 안으로 모여든다
		x.embers(color, x.r * 1.5F, x.r * 1.5F * easeOut(x.time / 6), 0.8F * fade, (0.35F + 0.65F * heat) * fade);
		x.paint("pressure", p -> {
			for (int k = 0; k < 2; k++) {
				float age = (x.time / 14 + k * 0.5F) % 1;
				float in = x.r * (2.1F - 1.4F * age);
				p.tint(color).ring(in + 0.6F, in, 0.09F, 3, 0, (float) Math.sin(age * Math.PI) * fade);
			}
		});
		x.paint("shell", p -> p.tint(color).dome(0, 0.95, 0, x.r * (1 + 0.04F * (float) Math.sin(x.time * (0.3 + heat))), 1.06F, 2, x.time * 0.02F, 0, 1, 0.16F * fade * x.own(0.3F), (0.7F + 0.4F * heat) * fade * x.own(0.4F)));
		x.paint("spark", p -> {
			p.tint(color);
			for (int i = 0; i < 26; i++) {
				float age = (x.time / (18 - 8 * heat) + hash(i, 1)) % 1;
				double a = hash(i, 2) * TAU + age * 2;
				double far = x.r * 2.1 * (1 - age) + 0.4;
				p.streak(Math.cos(a) * far, 0.2 + 1.2 * age + 0.6 * hash(i, 3), Math.sin(a) * far, -Math.cos(a), 0.3, -Math.sin(a), 0.05F, 4, (float) Math.sin(age * Math.PI) * fade * x.own(0.6F));
			}
		});
	}

	/** 강철의 의지: 쇠가 몸을 감싸며 굳는다 */
	private static void iron(FxScene x) {
		float flash = Math.clamp(1 - x.time / 14, 0F, 1F);
		float fade = x.fade(2, 8);
		x.paint("metal", p -> p.tint(STEEL).dome(0, 0.95, 0, x.r * (1.35F - 0.35F * easeOut(x.time / 5)), 1.12F, 2, 0, 0, 1, 0.75F * flash * x.own(0.25F), flash * x.own(0.35F)));
		x.paint("rune_band", p -> {
			p.tint(STEEL).wall(x.r, 0.10F, x.r, 0.42F, 1, x.time * 0.02F, fade * x.own(0.6F));
			p.wall(x.r * 0.9F, 1.45F, x.r * 0.9F, 1.75F, 1, -x.time * 0.02F, 0.8F * fade * x.own(0.3F));
		});
		x.sparks("spark", 0xFFE0A0, 22, 4, 1, 0.24, 0.15, 0.02, 0.05F, 4, 12);
		if (x.time < 10) {
			x.paint("pressure", p -> p.tint(0xE6ECF2).ring(x.r * 0.8F * easeOut(x.time / 6), x.r * 1.9F * easeOut(x.time / 6), 0.08F, 3, 0, 1 - x.time / 10));
		}
	}

	/** 칼날 방어: 앞을 가리는 빠른 칼 회전 */
	private static void ward(FxScene x) {
		if (!x.s.hasMouth) {
			return;
		}
		SkillFxSpear.Basis b = SkillFxSpear.Basis.of(x.s.look);
		Vec3 at = x.s.mouth.add(x.s.look.scale(0.9)).add(0, -0.25, 0);
		float fade = x.fade(3, 5) * x.own(0.4F);
		for (int layer = 0; layer < 2; layer++) {
			boolean edge = layer == 1;
			x.paint(edge ? "slash_edge" : "slash", p -> {
				for (int k = 0; k < 3; k++) {
					double head = x.time * 1.15 + k * TAU / 3;
					float r = x.r * (1 - 0.12F * k);
					p.flat().tint(edge ? 0xFFFFFF : 0xBFE2FF).grid(24, 3, (u, t) -> {
						double a = head - (1 - u) * 2.0;
						double far = r * (0.35 + 0.65 * t);
						Vec3 q = at.add(b.right().scale(Math.cos(a) * far)).add(b.up().scale(Math.sin(a) * far));
						return new float[] {(float) q.x, (float) q.y, (float) q.z, u, t, fade};
					});
				}
			});
		}
	}

	/** 반사 장막: 거울처럼 번득이는 은빛 막 */
	private static void veil(FxScene x) {
		float fade = x.fade(4, 8);
		x.paint("veil", p -> p.tint(0xC8F4FF).dome(0, 0.95, 0, x.r, 1.08F, 3, x.time * 0.05F, 0, 1, 0.16F * fade * x.own(0.3F), fade * x.own(0.5F)));
		x.paint("shell", p -> p.tint(0xE8FBFF).dome(0, 0.95, 0, x.r * 1.03F, 1.08F, 2, -x.time * 0.03F, 0, 1, 0, 0.75F * fade * x.own(0.4F)));
		x.paint("glint", p -> {
			for (int i = 0; i < 5; i++) {
				float age = (x.time / 12 + i / 5F) % 1;
				int turn = (int) (x.time / 12 + i / 5F);
				double a = hash(i, turn) * TAU;
				double y = 0.3 + 1.4 * hash(i, turn + 9);
				float size = 0.38F * (float) Math.sin(age * Math.PI);
				p.sprite(Math.cos(a) * x.r, y, Math.sin(a) * x.r, size, size, 0.3F, fade * x.own(0.5F));
			}
		});
	}

	/** 막아 낸 자리의 불꽃 */
	private static void spark(FxScene x, int color) {
		float out = x.r * easeOut(x.time / 5);
		float gone = 1 - x.life;
		x.paint("pressure", p -> p.tint(color).hoop(0, 0, 0, out * 0.55F, out, 2, gone));
		x.paint("glint", p -> p.tint(0xFFF6D8).sprite(0, 0, 0, x.r * 0.9F * gone, x.r * 0.9F * gone, x.s.seed, gone));
		x.paint("spark", p -> {
			p.tint(0xFFD27A);
			for (int i = 0; i < 14; i++) {
				Vec3 v = new Vec3(hash(i, x.s.seed) - 0.5, hash(i, 2) - 0.35, hash(i, 3) - 0.5).normalize().scale(x.r * (0.10 + 0.14 * hash(i, 4)));
				p.streak(v.x * x.time, v.y * x.time - 0.012 * x.time * x.time, v.z * x.time, v.x, v.y, v.z, 0.045F, 4, gone);
			}
		});
	}

	/** 깨져 나가는 장갑판 */
	private static void plate(FxScene x) {
		spark(x, STEEL);
		float gone = 1 - x.life;
		x.paint("metal", p -> {
			p.tint(STEEL);
			for (int i = 0; i < 9; i++) {
				Vec3 v = new Vec3(hash(i, x.s.seed) - 0.5, 0.25 * hash(i, 2), hash(i, 3) - 0.5).normalize().scale(0.14);
				p.sprite(v.x * x.time, v.y * x.time + 0.1 * x.time - 0.018 * x.time * x.time, v.z * x.time, 0.11F, 0.15F, i + x.time * 0.5F, gone);
			}
		});
	}

	/** 수호 구슬: 크기 = 남은 수, 처음 각도 = yRot */
	private static void orbs(FxScene x) {
		int count = Math.round(x.r);
		for (int layer = 0; layer < 2; layer++) {
			boolean core = layer == 1;
			Consumer<FxPen> draw = p -> {
				for (int i = 0; i < count; i++) {
					double a = Math.toRadians(x.s.bodyYaw) + x.time * 0.12 + i * TAU / count;
					double y = 1.1 + 0.08 * Math.sin(a * 2);
					float size = core ? 0.17F : 0.42F;
					p.tint(core ? 0xFFE9A0 : 0xFFB62E).sprite(Math.cos(a) * 1.1, y, Math.sin(a) * 1.1, size, size, 0, x.own(0.7F) * (core ? 1 : 0.8F));
				}
			};
			if (core) {
				x.paint("bubble", draw);
			} else {
				x.shine("halo", draw);
			}
		}
	}

	/** 수호의 사슬: 두 사람을 잇는 금빛 사슬 */
	private static void chain(FxScene x) {
		Vec3 to = x.aim().scale(x.r);
		Vec3[] way = FxPen.line(Vec3.ZERO, to, 16);
		for (int i = 0; i < way.length; i++) {
			way[i] = way[i].add(0, -0.35 * Math.sin(i / 16.0 * Math.PI) * x.life, 0);
		}
		float gone = Math.clamp((x.s.lifetime - x.time) / 5, 0F, 1F);
		x.paint("beam", p -> p.tint(GOLD).ribbon(way, t -> 0.22F, 2, -x.time * 0.2F, t -> 0.7F * gone));
		x.paint("chain", p -> p.tint(0xFFE08A).strand(way, t -> 0.13F, x.r * 1.6F, x.time * 0.1F, t -> gone));
	}

	/** 최후의 저항: 꺼지지 않는 붉은 투기 */
	private static void last(FxScene x) {
		float fade = x.fade(2, 10);
		x.paint("flame_sheet", p -> p.tint(0xFFB0A0).wall(x.r * 0.75F, 0.02F, x.r * 0.95F, 1.9F + 0.2F * (float) Math.sin(x.time * 0.6), 2, x.time * 0.03F, 0.85F * fade * x.own(0.25F)));
		x.embers(0xFF3A1C, x.r * 1.5F, x.r * 1.5F * easeOut(x.time / 4), 0.85F * fade, (0.8F + 0.2F * (float) Math.sin(x.time * 0.7)) * fade);
		shields(x, 0xFF6A4A, 2, x.r * 1.1F, 0.32F, fade * x.own(0.5F));
		x.sparks("spark", 0xFF8A5A, 30, 7, 0.3, 0.14, 0.28, 0.01, 0.05F, 4, 26);
	}
}