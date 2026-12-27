package com.mayhem.client.fx;

import static com.mayhem.client.fx.FxScene.TAU;
import static com.mayhem.client.fx.SkillFxWater.easeOut;
import static com.mayhem.client.fx.SkillFxWater.hash;

import com.mayhem.skill.MoreSkills;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.world.phys.Vec3;

/** 불: 덩이진 불꽃이 피어올라 연기로 꺼진다. 용의 숨결만 보랏빛 */
final class FxFire {
	private static final double BREATH = Math.tan(Math.toRadians(30));

	private FxFire() {
	}

	static void add(Map<String, Consumer<FxScene>> book) {
		book.put("dragon_breath", FxFire::breath);
		book.put("meteor", FxFire::meteor);
	}

	/** 입에서 뿜어져 나가며 부푸는 보랏빛 불꽃 덩이 */
	private static void breath(FxScene x) {
		if (!x.s.hasMouth) {
			return;
		}
		SkillFxSpear.Basis b = SkillFxSpear.Basis.of(x.s.look);
		Vec3 axis = x.s.look.normalize();
		float flight = 13;
		int count = 130;
		float seen = x.own(0.6F);
		x.paint("flame_violet", p -> p.cloud(count, i -> {
			float clock = x.time / flight + (float) i / count;
			float age = clock % 1;
			float born = x.time - age * flight;
			boolean alive = born >= 0 && born <= x.s.lifetime - flight * 0.5F;
			int id = i + (int) clock * count;
			double open = BREATH * 0.93 * Math.sqrt(hash(id, 1));
			double a = hash(id, 2) * TAU;
			double far = (x.s.ownView ? 1.5 : 0.35) + Math.pow(age, 0.72) * (x.r - 0.6);
			Vec3 at = x.s.mouth.add(axis.scale(far)).add(b.right().scale(Math.cos(a) * open * far)).add(b.up().scale(Math.sin(a) * open * far + age * age * 0.5));
			float size = (0.24F + 1.30F * age) * (0.75F + 0.5F * hash(id, 3));
			return new FxPen.Puff(at.x, at.y, at.z, size, (float) a + x.time * 0.05F, alive ? 0.92F * seen * Math.min(1, age * 9) * Math.clamp((1 - age) * 2.2F, 0F, 1F) : 0);
		}));
		float on = Math.min(1, x.time / 3) * Math.clamp((x.s.lifetime - 5 - x.time) / 4, 0F, 1F);
		x.shine("beam", p -> {
			Vec3 from = x.s.mouth.add(axis.scale(x.s.ownView ? 1.6 : 0.1));
			Vec3[] line = FxPen.line(from, from.add(axis.scale(x.r * 0.55)), 10);
			p.tint(0xD070FF).ribbon(line, t -> 0.12F + 0.9F * t, 2, -x.time * 0.35F, t -> 0.75F * on * (1 - t) * seen);
			p.tint(0xFFFFFF).ribbon(line, t -> 0.06F + 0.35F * t, 2, -x.time * 0.45F, t -> 0.8F * on * (1 - t) * seen);
		});
		x.paint("spark", p -> {
			for (int i = 0; i < 46; i++) {
				float age = (x.time / 11 + hash(i, 5)) % 1;
				if (x.time - age * 11 < 0 || x.time - age * 11 > x.s.lifetime - 8) {
					continue;
				}
				double open = BREATH * hash(i, 6);
				double a = hash(i, 7) * TAU;
				Vec3 v = axis.add(b.right().scale(Math.cos(a) * open)).add(b.up().scale(Math.sin(a) * open));
				Vec3 at = x.s.mouth.add(v.scale(1 + age * x.r));
				p.tint(i % 3 == 0 ? 0xFFFFFF : 0xF0A0FF).streak(at.x, at.y + age * 0.4, at.z, v.x, v.y, v.z, 0.05F, 3.5F, (1 - age) * seen);
			}
		});
	}

	/** 불타는 바위가 떨어져 땅을 깨고, 불기둥이 솟았다 연기로 꺼진다 */
	private static void meteor(FxScene x) {
		Vec3 offset = MoreSkills.METEOR_OFFSET;
		float fall = (float) Math.ceil(offset.length() / MoreSkills.METEOR_SPEED);
		if (x.time < fall) {
			float k = x.time / fall;
			x.paint("sigil_war", p -> p.tint(0xFF5A1E).floor(0, 0.07, 0, x.r, x.r * easeOut(x.time / 5), x.time * 0.05F, 0.35F + 0.6F * k));
			x.shine("halo", p -> p.tint(0xFF6A20).floor(0, 0.06, 0, x.r * 1.2F, x.r * 1.2F, 0, 0.7F * k));
			Vec3 at = offset.scale(1 - k).add(0, 0.6, 0);
			Vec3 back = offset.normalize();
			x.paint("smoke", p -> p.tint(0x4A3B36).cloud(18, i -> {
				Vec3 spot = at.add(back.scale(3.4 + i * 0.42)).add((hash(i, 1) - 0.5) * 1.2, (hash(i, 2) - 0.5) * 1.2, (hash(i, 3) - 0.5) * 1.2);
				return new FxPen.Puff(spot.x, spot.y, spot.z, 0.8F + i * 0.05F, i + x.time * 0.1F, spot.y < 14 ? 0.75F * (1 - i / 18F) : 0);
			}));
			x.paint("flame", p -> p.cloud(34, i -> {
				float along = (hash(i, 4) + x.time * 0.18F) % 1;
				double wide = 0.95 * (1 - along * 0.75);
				double a = hash(i, 5) * TAU;
				Vec3 spot = at.add(back.scale(along * 5.2 - 0.3)).add(Math.cos(a) * wide * 0.8, Math.sin(a) * wide * 0.8, Math.sin(a * 2) * wide * 0.6);
				return new FxPen.Puff(spot.x, spot.y, spot.z, (float) (1.25 * wide + 0.15), i + x.time * 0.2F, 0.95F * (1 - along * along));
			}));
			x.paint("rock", p -> p.tint(0x7A4A34).dome(at.x, at.y, at.z, 0.95F, 0.92F, 2, x.time * 0.3F, 0, 1, 1, 0));
			x.shine("shatter_glow", p -> p.tint(0xFF7A1A).dome(at.x, at.y, at.z, 0.98F, 0.92F, 1, x.time * 0.3F, 0, 1, 1, 0));
			x.shine("halo", p -> p.tint(0xFFA040).sprite(at.x, at.y, at.z, 3, 3, 0, 0.8F));
			return;
		}
		blast(x, x.time - fall, x.s.lifetime - fall);
	}

	/** 땅에서 터지는 불: 지난 tick과 남은 수명 */
	private static void blast(FxScene x, float t, float last) {
		float out = x.r * easeOut(t / 5);
		float gone = Math.clamp((last - t) / 8, 0F, 1F);
		x.paint("scorch", p -> p.floor(0, 0.04, 0, x.r * 1.1F, out * 1.1F, x.s.seed, gone));
		x.paint("shatter", p -> p.floor(0, 0.06, 0, x.r, out, x.s.seed, gone));
		x.shine("shatter_glow", p -> p.tint(0xFF6A18).floor(0, 0.08, 0, x.r, out, x.s.seed, Math.clamp(1 - t / last, 0F, 1F)));
		float ring = Math.clamp(1 - t / 9, 0F, 1F);
		x.paint("pressure", p -> p.tint(0xFFC070).ring(out * 0.55F, out * 1.03F, 0.12F, 4, 0, ring));
		float rise = easeOut(t / 4) * Math.clamp(1 - (t - 5) / 10, 0F, 1F);
		x.paint("flame_sheet", p -> {
			p.wall(out * 0.80F, 0, out * 0.98F, 2.3F * rise, 5, x.time * 0.03F, Math.min(1, rise * 2));
			p.wall(out * 0.42F, 0, out * 0.50F, 3.4F * rise, 3, -x.time * 0.04F, Math.min(1, rise * 2));
		});
		x.paint("smoke", p -> p.tint(0x5A4A44).cloud(26, i -> {
			float age = Math.clamp((t - hash(i, 11) * 5) / (last - 5), 0F, 1F);
			double a = hash(i, 12) * TAU;
			double far = out * 0.75 * hash(i, 13);
			return new FxPen.Puff(Math.cos(a) * far, 0.6 + age * 4.6 * (0.5 + hash(i, 14)), Math.sin(a) * far, 0.9F + 1.3F * age, i + age * 2, age <= 0 ? 0 : 0.8F * (1 - age) * Math.min(1, age * 8));
		}));
		x.paint("flame", p -> p.cloud(26, i -> {
			float age = Math.clamp(t / (6 + 7 * hash(i, 15)), 0F, 1F);
			double a = hash(i, 16) * TAU;
			double far = out * (0.15 + 0.6 * hash(i, 17));
			return new FxPen.Puff(Math.cos(a) * far, 0.4 + age * 2.6 * hash(i, 18), Math.sin(a) * far, (0.8F + 1.2F * age) * (0.7F + 0.6F * hash(i, 19)), i + age, 1 - age * age);
		}));
		x.paint("spark", p -> {
			p.tint(0xFFC24A);
			for (int i = 0; i < 44; i++) {
				double a = hash(i, 21) * TAU;
				double push = 0.10 + 0.28 * hash(i, 22);
				double up = 0.25 + 0.35 * hash(i, 23);
				double y = 0.3 + up * t - 0.022 * t * t;
				if (y > 0) {
					p.streak(Math.cos(a) * push * t, y, Math.sin(a) * push * t, Math.cos(a) * push, up - 0.044 * t, Math.sin(a) * push, 0.08F, 3.5F, gone);
				}
			}
		});
	}
}