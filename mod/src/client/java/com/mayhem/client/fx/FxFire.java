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
		book.put("flame_dash", FxFire::dash);
		book.put("berserk", FxFire::berserk);
		book.put("fire_zone", FxFire::zone);
		book.put("flame_hit", FxFire::hit);
		book.put("phoenix_rise", FxFire::phoenix);
		book.put("mine_blast", FxFire::mine);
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

	/** 메테오 마법진에서 가운데 그림이 차지하는 비율(그림 두 장을 나눈 자리, tools/gen_fx_textures_k.py meteor_circle) */
	private static final float GAP = 0.60F;

	/** 마법진 위로 불타는 바위가 떨어져 땅을 깨고, 불기둥이 솟은 뒤 달아오른 균열이 남는다 */
	private static void meteor(FxScene x) {
		Vec3 offset = MoreSkills.METEOR_OFFSET;
		float fall = (float) Math.ceil(offset.length() / MoreSkills.METEOR_SPEED);
		if (x.time < fall) {
			float k = x.time / fall;
			// 떨어질 자리의 마법진(둘레 = 맞는 범위): 테와 가운데가 서로 반대로, 바위가 가까울수록 빠르게 돈다
			float turn = 0.02F * x.time + 1.1F * k * k;
			float seen = 0.55F + 0.45F * k;
			x.paint("meteor_ring", p -> p.flat().floor(0, 0.07, 0, x.r, x.r * easeOut(x.time / 5), turn, seen));
			x.paint("meteor_core", p -> p.flat().floor(0, 0.09, 0, x.r * GAP, x.r * GAP * easeOut((x.time - 2) / 5), -1.6F * turn, seen));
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
		blast(x, x.time - fall, x.s.lifetime - fall, true);
	}

	/** 땅에서 터지는 불: 지난 tick과 남은 수명. hot = 균열과 맞는 범위의 테두리가 끝까지 달아올라 있다 */
	private static void blast(FxScene x, float t, float last, boolean hot) {
		float out = x.r * easeOut(t / 5);
		float gone = Math.clamp((last - t) / 8, 0F, 1F);
		x.paint("scorch", p -> p.floor(0, 0.04, 0, x.r * 1.1F, out * 1.1F, x.s.seed, gone));
		x.paint("shatter", p -> p.floor(0, 0.06, 0, x.r, out, x.s.seed, gone));
		x.shine("shatter_glow", p -> p.tint(0xFF6A18).floor(0, 0.08, 0, x.r, out, x.s.seed, hot ? gone : Math.clamp(1 - t / last, 0F, 1F)));
		if (hot) {
			x.paint("pressure", p -> p.tint(0xFF6A24).ring(out * 0.82F, out, 0.10F, 4, 0, gone));
		}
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

	/** 화염 돌진: 떠난 자리에서 앞으로 뻗는 불길 */
	private static void dash(FxScene x) {
		Vec3 go = x.forward();
		float front = x.r * easeOut(x.time / 6);
		x.paint("scorch", p -> {
			for (int i = 0; i < 5; i++) {
				float d = 0.4F + i * x.r / 5;
				p.floor(go.x * d, 0.04 + i * 0.002, go.z * d, 0.9F, d < front ? 0.9F : 0, i, 0.8F * x.fade(1, 8));
			}
		});
		Vec3 side = new Vec3(-go.z, 0, go.x);
		float gone = 1 - x.life * x.life;
		x.paint("flame_sheet", p -> {
			for (int k = 0; k < 3; k++) {
				double off = (k - 1) * 0.38;
				float shift = k * 0.37F + x.time * 0.03F;
				float high = 1.6F - 0.3F * Math.abs(k - 1);
				p.flat().grid(16, 3, (u, t) -> {
					Vec3 at = go.scale(u * front - 0.3).add(side.scale(off * (1 - 0.3 * t)));
					float swell = (float) Math.sin(Math.PI * Math.min(1, 0.12 + u * 0.95));
					return new float[] {(float) at.x, high * t * (0.35F + 0.65F * swell) * gone, (float) at.z, u * 2 + shift, 0.01F + 0.96F * t, gone};
				});
			}
		});
		trail(x, "flame", 0xFFFFFF, go, front, 46, 0.55F);
		burstRing(x, 0xFFB060, 1.6F);
	}

	/** 지나간 길에 남는 덩이들: 앞쪽일수록 늦게 피어난다 */
	private static void trail(FxScene x, String texture, int color, Vec3 go, float front, int count, float size) {
		Vec3 side = new Vec3(-go.z, 0, go.x);
		x.paint(texture, p -> p.tint(color).cloud(count, i -> {
			float d = (i + hash(i, 1)) / count * x.r;
			float age = Math.clamp((x.time - d / x.r * 5) / (7 + 5 * hash(i, 2)), 0F, 1F);
			Vec3 at = go.scale(d).add(side.scale((hash(i, 3) - 0.5) * 0.9));
			return new FxPen.Puff(at.x, 0.3 + 0.9 * hash(i, 4) + age * 0.9, at.z, size * (0.4F + 0.7F * age) * (0.7F + 0.6F * hash(i, 5)), i + age, d > front || age <= 0 ? 0 : 1 - age * age);
		}));
	}

	private static void burstRing(FxScene x, int color, float r) {
		float out = r * easeOut(x.time / 6);
		x.paint("pressure", p -> p.tint(color).ring(out * 0.5F, out, 0.1F, 3, 0, Math.clamp(1 - x.time / 9, 0F, 1F)));
	}

	/** 광폭화: 붉은 불기둥이 한 번 솟고 불티가 남는다 */
	private static void berserk(FxScene x) {
		float burst = Math.clamp(1 - (x.time - 6) / 14, 0F, 1F);
		float fade = x.fade(2, 16);
		if (burst > 0) {
			float out = x.r * (0.6F + 0.7F * easeOut(x.time / 7));
			x.paint("flame_sheet", p -> {
				p.tint(0xFF6A5A).wall(out * 0.8F, 0.02F, out, 2.6F * easeOut(x.time / 5), 2, x.time * 0.04F, burst * x.own(0.22F));
				p.tint(0xFFB09A).wall(out * 0.45F, 0.02F, out * 0.5F, 3.2F * easeOut(x.time / 5), 1, -x.time * 0.05F, 0.9F * burst * x.own(0.2F));
			});
			burstRing(x, 0xFF6A50, x.r * 2.6F);
		}
		x.embers(0xFF2C18, x.r * 1.3F, x.r * 1.3F * easeOut(x.time / 5), 0.8F * fade, (0.45F + 0.55F * burst) * fade);
		x.paint("spark", p -> {
			for (int i = 0; i < 18; i++) {
				float age = (x.time / 18 + hash(i, 1)) % 1;
				double a = hash(i, 2) * TAU + age * 1.5;
				p.tint(i % 3 == 0 ? 0xFFC070 : 0xFF4A30).streak(Math.cos(a) * x.r * 0.75, 0.1 + 2 * age, Math.sin(a) * x.r * 0.75, 0, 1, 0, 0.05F, 3.5F, (float) Math.sin(age * Math.PI) * fade * x.own(0.45F));
			}
		});
	}

	/** 불길 지대: 판정 범위 가득 타오른다 */
	private static void zone(FxScene x) {
		float fade = x.fade(4, 12);
		float r = x.r * easeOut(x.time / 7);
		x.paint("scorch", p -> p.floor(0, 0.04, 0, x.r * 1.05F, r * 1.05F, x.s.seed, 0.95F * fade));
		x.shine("shatter_glow", p -> p.tint(0xFF5A14).floor(0, 0.06, 0, x.r, r, x.s.seed, (0.75F + 0.2F * (float) Math.sin(x.time * 0.5)) * fade));
		x.paint("flame_sheet", p -> {
			p.wall(r * 0.93F, 0, r, 1.1F, Math.round(x.r * 1.5F), x.time * 0.012F, 0.95F * fade);
			p.wall(r * 0.55F, 0, r * 0.6F, 0.8F, Math.round(x.r), -x.time * 0.016F, 0.85F * fade);
		});
		x.paint("flame", p -> p.cloud(26, i -> {
			float age = (x.time / 15 + hash(i, 1)) % 1;
			double a = hash(i, 2) * TAU;
			double far = r * 0.9 * Math.sqrt(hash(i, 3));
			return new FxPen.Puff(Math.cos(a) * far, 0.15 + age * 1.1, Math.sin(a) * far, 0.45F * (1.2F - age), i + age, fade * (1 - age * age));
		}));
	}

	/** 작은 불꽃이 확 붙는 순간 */
	private static void hit(FxScene x) {
		x.paint("flame", p -> p.cloud(9, i -> {
			float age = Math.clamp(x.time / (6 + 4 * hash(i, 1)), 0F, 1F);
			double a = hash(i, 2) * TAU;
			double far = x.r * (0.2 + 0.7 * easeOut(age)) * hash(i, 3);
			return new FxPen.Puff(Math.cos(a) * far, (hash(i, 4) - 0.5) * x.r + age * 0.5, Math.sin(a) * far, x.r * 0.6F * (0.5F + 0.6F * age), i + age, 1 - age * age);
		}));
		x.sparks("spark", 0xFFC24A, 8, 6, 0.1, 0.10, 0.14, 0.01, 0.04F, 3.5F, 10);
	}

	/** 날개깃 길이: 위에서 셋째가 가장 길고 아래로 갈수록 짧다 */
	private static final float[] LONG = {1.7F, 2.2F, 2.4F, 2.3F, 2.1F, 1.85F, 1.6F, 1.35F, 1.1F, 0.9F, 0.7F};

	/** 불사조: 불기둥에서 날개가 펼쳐진다 */
	private static void phoenix(FxScene x) {
		float rise = easeOut(x.time / 9);
		float gone = Math.clamp((x.s.lifetime - x.time) / 12, 0F, 1F);
		float seen = gone * x.own(0.3F);
		x.paint("flame_sheet", p -> {
			p.wall(x.r * 0.7F, 0, x.r * 0.95F, 3.4F * rise, 2, x.time * 0.04F, seen);
			p.wall(x.r * 0.35F, 0, x.r * 0.4F, 4.2F * rise, 1, -x.time * 0.05F, seen);
		});
		Vec3 side = new Vec3(x.view.right()).multiply(1, 0, 1).normalize();
		x.paint("feather", p -> {
			for (int w = -1; w <= 1; w += 2) {
				for (int i = 0; i < 11; i++) {
					double open = 0.35 + (0.35 + 0.125 * i) * easeOut((x.time - 2) / 8);
					Vec3 dir = side.scale(w * Math.sin(open)).add(0, Math.cos(open), 0);
					Vec3 at = new Vec3(0, 1.2, 0).add(dir.scale(0.45 + LONG[i] * 0.5));
					p.tint(i % 2 == 0 ? 0xFFB038 : 0xFF6A1E).streak(at.x, at.y, at.z, -dir.x, -dir.y, -dir.z, 0.27F, LONG[i] * 1.9F, seen);
				}
			}
		});
		x.sparks("spark", 0xFFC24A, 40, 6, 0.8, 0.2, 0.4, 0.015, 0.06F, 4, 24);
		burstRing(x, 0xFFB050, x.r * 2.4F);
	}

	/** 지뢰·폭발: 운석의 착지와 같은 불 */
	private static void mine(FxScene x) {
		blast(x, x.time, x.s.lifetime, false);
	}
}
