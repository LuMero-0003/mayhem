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
		book.put("dash", FxSteel::dash);
		book.put("war_drum", FxSteel::drum);
		book.put("swift_order", FxSteel::order);
		book.put("body_slam", FxSteel::slam);
		book.put("air_jump", FxSteel::hop);
		book.put("dodge", FxSteel::dodge);
		book.put("uppercut", FxSteel::uppercut);
		book.put("inner_force", FxSteel::force);
		book.put("titan", FxSteel::titan);
		book.put("trap_snap", FxSteel::trap);
		book.put("quake_step", FxSteel::step);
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

	/** 돌진: 떠난 자리의 바람 고리와 앞으로 뻗는 속도선 */
	private static void dash(FxScene x) {
		Vec3 go = x.forward();
		Vec3 side = new Vec3(-go.z, 0, go.x);
		float gone = 1 - x.life;
		for (int layer = 0; layer < 3; layer++) {
			int k = layer;
			x.paint(k == 0 ? "slash" : "wind", p -> p.flat().tint(k == 0 ? 0x9FD4FF : 0xFFFFFF).grid(36, 6, (u, t) -> {
			double far = x.r * t * easeOut(x.time / 5);
			double wide = (0.95 - 0.18 * k) * (1 - 0.6 * t) + 0.5 * x.life;
			double a = u * TAU + far * 0.4;
			Vec3 at = go.scale(far - 0.4).add(side.scale(Math.cos(a) * wide)).add(0, 0.95 + Math.sin(a) * wide, 0);
			return new float[] {(float) at.x, (float) at.y, (float) at.z, u * 2 + x.time * 0.05F + k * 0.4F, 0.02F + 0.96F * t, (k == 0 ? 0.7F : 1) * gone * (1 - 0.5F * t) * x.own(0.4F)};
			}));
		}
		x.paint("pressure", p -> p.tint(0xFFFFFF).grid(40, 2, (u, t) -> {
			double far = (0.5 + 0.5 * t) * 1.7 * easeOut(x.time / 6);
			Vec3 at = side.scale(Math.cos(u * TAU) * far).add(0, 0.95 + Math.sin(u * TAU) * far, 0);
			return new float[] {(float) at.x, (float) at.y, (float) at.z, u * 2, t, gone};
		}));
		x.paint("spark", p -> {
			p.tint(0xDDF1FF);
			for (int i = 0; i < 22; i++) {
				double d = x.r * ((hash(i, 1) + x.life * 0.6) % 1);
				Vec3 at = go.scale(d).add(side.scale((hash(i, 2) - 0.5) * 1.5)).add(0, 0.2 + 1.6 * hash(i, 3), 0);
				p.streak(at.x, at.y, at.z, go.x, 0, go.z, 0.045F, 11, 0.9F * gone);
			}
		});
		x.dust(0xC9C2B4, 10, 1.4F, x.s.lifetime, 0.4F, 0.6F);
	}

	/** 전쟁의 북: 둥둥 울리는 북과, 북소리마다 퍼지는 물결, 음표 */
	private static void drum(FxScene x) {
		beat(x, 0xFF8A3C, 0xFFD27A);
		body(x);
		x.paint("note", p -> {
			for (int i = 0; i < 22; i++) {
				float age = Math.clamp((x.time - 8 * hash(i, 1)) / 15, 0F, 1F);
				double a = hash(i, 2) * TAU;
				double far = 1 + (x.r * 0.6 - 1) * easeOut(age);
				p.tint(i % 2 == 0 ? 0xFFB24A : 0xFF6A3A).cell(i & 3, Math.cos(a) * far, 0.7 + 1.7 * age, Math.sin(a) * far, 0.3F, 0.3F * (float) Math.sin(x.time * 0.4 + i), (float) Math.sin(age * Math.PI));
			}
		});
	}

	/** 머리 위에 뜬 북: 울릴 때마다 부풀고 가죽이 떨린다 */
	private static void body(FxScene x) {
		float hit = Math.clamp(1 - x.time % 4.5F / 4.5F, 0F, 1F) * Math.clamp((15 - x.time) / 2, 0F, 1F);
		float size = 0.62F * easeOut(x.time / 4) * (1 + 0.14F * hit);
		float fade = x.fade(2, 8);
		float low = 2.55F;
		float high = low + 0.95F * size / 0.62F * (1 - 0.12F * hit);
		x.paint("drum_side", p -> p.grid(32, 8, (u, t) -> FxPen.round(u, size * (0.86F + 0.22F * (float) Math.sin(Math.PI * t)), low + (high - low) * t, u * 3, 1 - t, fade)));
		x.paint("drum_head", p -> {
			p.floor(0, high, 0, size * 0.88F, size * 0.88F, 0, fade);
			p.floor(0, low, 0, size * 0.88F, size * 0.88F, 0, fade);
		});
		x.paint("pressure", p -> p.tint(0xFFE2A0).ring(size, size * (1.2F + 1.3F * (1 - hit)), high, 2, 0, hit));
	}

	/** 신속 명령: 바깥으로 달려 나가는 바람 */
	private static void order(FxScene x) {
		beat(x, 0x8FE3FF, 0xE9FBFF);
		x.sparks("spark", 0xBFF0FF, 40, 4, 0.6, 0.7, 0.02, 0, 0.06F, 9, 16);
	}

	/** 아군 범위까지 세 번 이어 퍼지는 물결 */
	private static void beat(FxScene x, int first, int second) {
		for (int k = 0; k < 3; k++) {
			float age = (x.time - k * 4.5F) / 13;
			if (age <= 0 || age >= 1) {
				continue;
			}
			float out = x.r * easeOut(age);
			int color = k == 1 ? second : first;
			float gone = 1 - age;
			x.paint("pressure", p -> {
				p.tint(color).ring(Math.max(0, out - 2.4F), out, 0.1F + age * 0.05F, Math.max(3, Math.round(x.r * 0.5F)), 0, gone);
				p.wall(out * 0.985F, 0.9F, out, 0.05F, Math.max(3, Math.round(x.r * 0.5F)), 0, 0.7F * gone);
			});
		}
	}

	/** 부딪힌 자리: 압력 고리와 먼지 */
	private static void slam(FxScene x) {
		float out = x.r * easeOut(x.time / 5);
		float gone = 1 - x.life;
		x.paint("pressure", p -> p.tint(0xFFE6C0).hoop(0, 0, 0, out * 0.5F, out, 2, gone));
		x.paint("smoke", p -> p.tint(0xCDBFA8).cloud(12, i -> {
			double a = i * 2.39996;
			double up = hash(i, 1) - 0.4;
			return new FxPen.Puff(Math.cos(a) * out * 0.7, up * out * 0.8, Math.sin(a) * out * 0.7, x.r * (0.25F + 0.25F * x.life), i + x.life, 0.75F * gone);
		}));
		x.rocks("dirt", 8, 5, 0.1F, 0.10F, 0.28F, 0.07F);
	}

	/** 공중 점프: 발밑을 박찬 바람 고리 */
	private static void hop(FxScene x) {
		float out = x.r * easeOut(x.time / 6);
		float gone = 1 - x.life;
		x.paint("wind", p -> p.tint(0xF0F8FF).wall(out, -0.05F, out * 0.55F, 0.32F, 1, x.time * 0.08F, 0.95F * gone));
		x.paint("pressure", p -> p.tint(0xFFFFFF).ring(out * 0.55F, out, 0, 2, 0, 0.85F * gone));
	}

	/** 피하며 남긴 바람 */
	private static void dodge(FxScene x) {
		float gone = 1 - x.life;
		x.paint("wind", p -> p.tint(0xE8F4FF).wall(x.r * (0.7F + 0.6F * x.life), 0.2F, x.r * (0.6F + 0.5F * x.life), 1.8F, 1, x.time * 0.12F, 0.85F * gone * x.own(0.5F)));
	}

	/** 올려치기: 아래에서 위로 솟는 궤적과 바람 기둥 */
	private static void uppercut(FxScene x) {
		float up = easeOut(x.time / 6);
		float gone = Math.clamp((x.s.lifetime - x.time) / 7, 0F, 1F);
		x.paint("wind", p -> p.tint(0xFFE9C4).wall(x.r * 0.75F, 0.05F, x.r * 0.4F, 3.4F * up, 1, x.time * 0.12F, 0.9F * gone));
		for (int layer = 0; layer < 2; layer++) {
			boolean edge = layer == 1;
			x.paint(edge ? "slash_edge" : "slash", p -> p.flat().tint(edge ? 0xFFF0D0 : 0xFFA050).grid(30, 4, (u, t) -> {
				double a = u * 4.2 + x.s.seed;
				double far = x.r * (0.5 + 0.55 * t) * (1 - 0.3 * u);
				return new float[] {(float) (Math.cos(a) * far), 0.1F + 2.6F * u * up, (float) (Math.sin(a) * far), u, t, gone};
			}));
		}
		x.dust(0xC2B49C, 10, x.r * 1.3F, x.s.lifetime, 0.4F, 0.7F);
	}

	/** 내공: 몸을 꿰뚫고 나가는 기의 고리 */
	private static void force(FxScene x) {
		Vec3 aim = x.aim();
		SkillFxSpear.Basis b = SkillFxSpear.Basis.of(aim);
		x.paint("pressure", p -> {
			for (int k = 0; k < 4; k++) {
				float age = (x.time - k * 1.2F) / 7;
				if (age <= 0 || age >= 1) {
					continue;
				}
				double d = x.r * easeOut(age);
				float wide = 0.45F + 0.75F * age;
				p.tint(k % 2 == 0 ? 0x49E0C0 : 0xE6FFF6).grid(36, 2, (u, t) -> {
					double far = wide * (0.45 + 0.55 * t);
					Vec3 at = aim.scale(d + 0.15 * t).add(b.right().scale(Math.cos(u * TAU) * far)).add(b.up().scale(Math.sin(u * TAU) * far));
					return new float[] {(float) at.x, (float) at.y, (float) at.z, u, t, 1 - age};
				});
			}
		});
	}

	/** 거인화: 발밑이 갈라지며 솟는 흙먼지 */
	private static void titan(FxScene x) {
		FxEarth.slam(x, 0xFFB23C);
		x.paint("wind", p -> p.tint(0xE9D9B8).wall(x.r * 0.6F, 0.1F, x.r * 0.75F, 4.5F * easeOut(x.time / 8), 2, x.time * 0.05F, 0.8F * Math.clamp(1 - x.time / 18, 0F, 1F) * x.own(0.4F)));
	}

	/** 덫이 닫히는 순간 */
	private static void trap(FxScene x) {
		float shut = easeOut(x.time / 3);
		float fade = x.fade(1, 14);
		x.paint("metal", p -> {
			p.tint(0xD5DAE2);
			for (int i = 0; i < 12; i++) {
				double a = i / 12.0 * TAU;
				Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
				p.crystal(out.scale(x.r), out.scale(1 - 1.6 * shut).add(0, 0.35 + 0.8 * shut, 0), 0.6F, 0.08F, fade);
			}
		});
		x.paint("rune_band", p -> p.tint(0x8A929E).wall(x.r, 0.02F, x.r, 0.14F, 1, 0, fade));
		x.sparks("spark", 0xFFD27A, 14, 5, 0.3, 0.14, 0.2, 0.03, 0.045F, 3.5F, 10);
	}

	/** 바닥을 쓸고 가는 가벼운 충격 */
	private static void step(FxScene x) {
		float out = x.r * easeOut(x.time / 7);
		x.paint("pressure", p -> p.tint(0xF0E2C8).ring(out * 0.65F, out, 0.1F, 3, 0, 1 - x.life));
		x.dust(0xB9A58C, 20, x.r, x.s.lifetime, 0.5F, 0.7F);
	}
}
