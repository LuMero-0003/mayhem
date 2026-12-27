package com.mayhem.client.fx;

import static com.mayhem.client.fx.FxScene.TAU;
import static com.mayhem.client.fx.SkillFxWater.easeOut;
import static com.mayhem.client.fx.SkillFxWater.hash;

import com.mayhem.skill.MoreSkills;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.world.phys.Vec3;

/** 무기와 충격: 은빛 칼날 자국, 붉은 치명타, 압력파 */
final class FxSteel {
	private static final double SONIC = Math.acos(MoreSkills.SONIC_COS);

	private FxSteel() {
	}

	static void add(Map<String, Consumer<FxScene>> book) {
		book.put("spin_slash", FxSteel::spin);
		book.put("cleave", FxSteel::cleave);
		book.put("sonic_blast", FxSteel::sonic);
		book.put("hundred_fists", FxSteel::fists);
		book.put("spear_flurry", FxSteel::flurry);
		book.put("spear_pierce", FxSteel::pierce);
	}

	/** 휘두른 자국 한 줄: head에서 arc만큼 뒤로 꼬리가 남는다. tilt = 기울기, lean = 기우는 쪽 */
	static void blade(FxPen p, float inner, float outer, float y, float head, float arc, float tilt, float lean, float alpha) {
		p.grid(56, 5, (u, t) -> {
			float a = head + arc * (1 - u);
			float far = inner + (outer - inner) * t;
			return new float[] {(float) Math.cos(a) * far, y + tilt * far * (float) Math.cos(a - lean), (float) Math.sin(a) * far, u, t, alpha};
		});
	}

	private static void spin(FxScene x) {
		float ease = 1 - (1 - x.life) * (1 - x.life);
		float head = -ease * TAU * 1.3F;
		float arc = TAU * Math.min(0.80F, 0.12F + ease * 1.3F);
		float gone = Math.clamp((1 - x.life) / 0.4F, 0F, 1F) * x.own(0.75F);
		float r = x.r;
		x.dust(0xC9BBA4, 18, r, x.s.lifetime, 0.5F, 0.4F);
		x.paint("wind", p -> p.tint(0xE8F0F6).wall(r * 0.72F, 0.25F, r * 1.02F, 1.65F, 2, x.time * 0.12F, 0.45F * gone));
		x.paint("slash", p -> {
			blade(p.tint(0xFFB45A), r * 0.30F, r * 1.04F, 0.92F, head, arc, 0.05F, 1, 0.95F * gone);
			blade(p.tint(0xDDE9F4), r * 0.22F, r * 0.80F, 1.22F, head + 2.4F, arc * 0.72F, -0.07F, 0.4F, 0.8F * gone);
		});
		x.paint("slash_edge", p -> {
			blade(p.tint(0xFFFFFF), r * 0.30F, r * 1.04F, 0.93F, head, arc, 0.05F, 1, gone);
			blade(p, r * 0.22F, r * 0.80F, 1.23F, head + 2.4F, arc * 0.72F, -0.07F, 0.4F, 0.9F * gone);
		});
		// 칼끝에서 스치는 쪽으로 튀는 불똥
		x.paint("spark", p -> {
			p.tint(0xFFD27A);
			for (int i = 0; i < 26; i++) {
				float born = i / 26F * 7;
				float age = x.time - born;
				if (age <= 0 || age > 5) {
					continue;
				}
				float when = Math.min(1, born / x.s.lifetime);
				double a = -(1 - (1 - when) * (1 - when)) * TAU * 1.3;
				double vx = Math.sin(a) * 0.34 + Math.cos(a) * 0.12;
				double vz = -Math.cos(a) * 0.34 + Math.sin(a) * 0.12;
				p.streak(Math.cos(a) * r + vx * age, 0.95 + 0.06 * age * (hash(i, 3) - 0.2), Math.sin(a) * r + vz * age, vx, 0.05, vz, 0.07F, 4, 1 - age / 5);
			}
		});
	}

	/** 대상을 가르고 지나가는 묵직한 가로 베기 */
	private static void cleave(FxScene x) {
		float r = x.r * 1.12F;
		float ease = easeOut(x.time / 5);
		float head = x.s.seed * 1.7F - ease * TAU * 0.86F;
		float gone = Math.clamp((x.s.lifetime - x.time) / 4, 0F, 1F);
		x.paint("slash", p -> blade(p.tint(0xE8472E), 0.1F, r, 0, head, TAU * 0.8F * ease, 0.16F, x.s.seed, gone));
		x.paint("slash_edge", p -> blade(p.tint(0xFFF0DC), 0.1F, r, 0.01F, head, TAU * 0.8F * ease, 0.16F, x.s.seed, gone));
		x.paint("pressure", p -> p.tint(0xFFC9A8).ring(r * 0.55F * ease, r * ease, -0.05F, 3, 0, 0.5F * gone));
		x.sparks("spark", 0xFFB070, 16, 5, 0, 0.36, 0.12, 0.02, 0.06F, 4, 8);
	}

	/** 시선 쪽으로 둥글게 부푼 음파의 앞면 여섯 겹 */
	private static void sonic(FxScene x) {
		if (!x.s.hasMouth) {
			return;
		}
		SkillFxSpear.Basis b = SkillFxSpear.Basis.of(x.s.look);
		Vec3 axis = x.s.look.normalize();
		x.paint("pressure", p -> {
			for (int k = 0; k < 6; k++) {
				float d = 0.7F + (x.time - k * 0.8F) * (x.r - 0.7F) / (x.s.lifetime - 4.5F);
				if (d < (x.s.ownView ? 2.4F : 0.8F) || d > x.r) {
					continue;
				}
				float alpha = (1.25F - 0.8F * d / x.r) * x.own(0.6F);
				float wobble = k * 0.13F + x.time * 0.02F;
				p.tint(k % 2 == 0 ? 0x2BD9D0 : 0xD6FFFA).grid(56, 6, (u, t) -> {
					double open = SONIC * (0.12 + 0.88 * t);
					Vec3 out = b.right().scale(Math.cos(u * TAU)).add(b.up().scale(Math.sin(u * TAU)));
					Vec3 at = x.s.mouth.add(axis.scale(Math.cos(open) * d)).add(out.scale(Math.sin(open) * d));
					return new float[] {(float) at.x, (float) at.y, (float) at.z, u * 2 + wobble, t, alpha};
				});
			}
		});
		x.paint("spark", p -> {
			p.tint(0xBFFFF8);
			for (int i = 0; i < 40; i++) {
				double open = SONIC * Math.sqrt(hash(i, 1));
				double a = hash(i, 2) * TAU;
				double d = (x.time - 3 * hash(i, 3)) * 1.5;
				if (d < 1.5 || d > x.r) {
					continue;
				}
				Vec3 v = axis.scale(Math.cos(open)).add(b.right().scale(Math.cos(a) * Math.sin(open))).add(b.up().scale(Math.sin(a) * Math.sin(open)));
				Vec3 at = x.s.mouth.add(v.scale(d));
				p.streak(at.x, at.y, at.z, v.x, v.y, v.z, 0.06F, 7, (float) (1 - d / x.r) * x.own(0.6F));
			}
		});
	}

	// ---- 이미 있던 그림에 얹는 겹 ----

	/** 백열권: 주먹이 꽂히는 자리마다 터지는 타격 */
	private static void fists(FxScene x) {
		if (!x.s.hasMouth) {
			return;
		}
		SkillFxSpear.Basis b = SkillFxSpear.Basis.of(x.s.look);
		x.paint("glint", p -> {
			for (int i = 0; i < x.s.lifetime; i++) {
				float age = x.time - i;
				if (age < 0 || age > 3.5F) {
					continue;
				}
				Vec3 at = x.s.mouth.add(x.s.look.scale(x.r * (0.72 + 0.3 * hash(i, 1)))).add(b.right().scale((hash(i, 2) - 0.5) * 2.6)).add(b.up().scale((hash(i, 3) - 0.5) * 1.5));
				float size = 0.38F * easeOut(age / 1.5F) * (0.7F + 0.6F * hash(i, 4));
				float alpha = Math.min(1, 3.5F - age) * x.own(0.8F);
				p.tint(0xFFE2A0).sprite(at.x, at.y, at.z, size * 1.2F, size * 1.2F, i, alpha);
			}
		});
	}

	/** 연속 찌르기: 앞으로 쏠리는 바람 줄 */
	private static void flurry(FxScene x) {
		rush(x, 30, 0x9FD8FF, 0.61, x.fade(3, 4));
	}

	/** 마지막 찌르기: 창끝을 감는 바람 원뿔과 꿰뚫은 자리의 섬광 */
	private static void pierce(FxScene x) {
		if (!x.s.hasMouth) {
			return;
		}
		SkillFxSpear.Basis b = SkillFxSpear.Basis.of(x.s.look);
		float front = easeOut(x.time / 3);
		float gone = Math.clamp((x.s.lifetime - x.time) / 6, 0F, 1F);
		x.paint("wind", p -> p.tint(0xD8F0FF).grid(40, 8, (u, t) -> {
			double far = 1.4 + (x.r - 1.4) * front * t;
			double wide = 0.12 + 1.0 * (1 - t) * (0.5 + 0.5 * x.life);
			double a = u * TAU + far * 0.8 - x.time * 0.9;
			Vec3 at = x.s.mouth.add(x.s.look.scale(far)).add(b.right().scale(Math.cos(a) * wide)).add(b.up().scale(Math.sin(a) * wide));
			return new float[] {(float) at.x, (float) at.y, (float) at.z, t * 1.5F - x.time * 0.15F, u * 0.98F, 0.75F * gone * x.own(0.6F)};
		}));
		Vec3 tip = x.s.mouth.add(x.s.look.scale(x.r * front));
		x.paint("glint", p -> p.tint(0xFFFFFF).sprite(tip.x, tip.y, tip.z, 1.1F * gone, 1.1F * gone, 0.4F, gone));
		rush(x, 24, 0xCDEBFF, 0.2, gone);
	}

	private static void rush(FxScene x, int count, int color, double open, float alpha) {
		if (!x.s.hasMouth) {
			return;
		}
		SkillFxSpear.Basis b = SkillFxSpear.Basis.of(x.s.look);
		x.paint("spark", p -> {
			p.tint(color);
			for (int i = 0; i < count; i++) {
				float clock = x.time / 5 + hash(i, 1);
				int turn = (int) clock;
				float age = clock - turn;
				double a = (hash(i, turn + 2) - 0.5) * 2 * open;
				double e = (hash(i, turn + 40) - 0.5) * open * 0.7;
				Vec3 v = x.s.look.add(b.right().scale(a)).add(b.up().scale(e)).normalize();
				Vec3 at = x.s.mouth.add(v.scale(1.2 + age * (x.r - 1.2)));
				p.streak(at.x, at.y, at.z, v.x, v.y, v.z, 0.045F, 8, (float) Math.sin(age * Math.PI) * 0.8F * alpha * x.own(0.6F));
			}
		});
	}
}