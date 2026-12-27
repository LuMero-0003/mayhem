package com.mayhem.client.fx;

import static com.mayhem.client.fx.FxScene.TAU;
import static com.mayhem.client.fx.SkillFxWater.easeOut;
import static com.mayhem.client.fx.SkillFxWater.hash;

import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.world.phys.Vec3;

/** 피: 끈적하게 솟았다 흩뿌려진다 */
final class FxBlood {
	private FxBlood() {
	}

	static void add(Map<String, Consumer<FxScene>> book) {
		book.put("blood_ring", FxBlood::ring);
		book.put("drain", FxBlood::drain);
		book.put("bleed_hit", FxBlood::bleed);
	}

	/** 바닥의 문양에서 핏빛 물결이 판정 끝까지 밀려 나간다 */
	private static void ring(FxScene x) {
		float out = x.r * easeOut(x.time / 9);
		float gone = Math.clamp((x.s.lifetime - x.time) / 6, 0F, 1F);
		x.paint("blood_splat", p -> p.floor(0, 0.05, 0, x.r * 0.95F, out, x.s.seed, 0.95F * gone));
		x.paint("sigil_arcane", p -> p.tint(0xFF5048).floor(0, 0.08, 0, x.r * 0.62F, x.r * 0.62F * easeOut(x.time / 4), x.time * 0.05F, gone));
		x.paint("blood_sheet", p -> {
			for (int k = 0; k < 3; k++) {
				float far = out * (1 - 0.27F * k);
				float high = (1.5F - 0.3F * k) * (float) Math.sin(Math.PI * Math.clamp(0.12F + x.life * 0.95F, 0F, 1F));
				int salt = x.s.seed + k * 31;
				p.grid(72, 5, (u, t) -> FxPen.round(u, far * (0.88F + 0.16F * t * t), high * (0.65F + 0.5F * SkillFxWater.jag(u, 20, salt)) * (t - 0.25F * t * t * t), u * 4, t * 0.98F, gone));
			}
		});
		x.paint("blood_drop", p -> {
			for (int i = 0; i < 70; i++) {
				double a = hash(i, x.s.seed) * TAU;
				double push = x.r * (0.03 + 0.07 * hash(i, 2));
				double up = 0.18 + 0.22 * hash(i, 3);
				double y = 0.2 + up * x.time - 0.024 * x.time * x.time;
				if (y > 0) {
					p.streak(Math.cos(a) * push * x.time, y, Math.sin(a) * push * x.time, Math.cos(a) * push, up - 0.048 * x.time, Math.sin(a) * push, 0.07F + 0.08F * hash(i, 4), 1.9F, gone);
				}
			}
		});
	}

	/** 흡혈: 대상에게서 뽑혀 나와 나에게 흘러드는 피 */
	private static void drain(FxScene x) {
		Vec3 to = x.aim().scale(x.r);
		Vec3 side = to.cross(new Vec3(0, 1, 0)).normalize();
		x.paint("blood_drop", p -> {
			for (int i = 0; i < 16; i++) {
				float age = Math.clamp((x.time - 5 * hash(i, 1)) / (x.s.lifetime - 5F), 0F, 1F);
				double bow = Math.sin(age * Math.PI) * (hash(i, 2) - 0.5) * 1.3;
				Vec3 at = to.scale(age * age * (3 - 2 * age)).add(side.scale(bow)).add(0, Math.sin(age * Math.PI) * 0.5 * hash(i, 3), 0);
				p.streak(at.x, at.y, at.z, to.x, to.y, to.z, 0.08F + 0.05F * hash(i, 4), 2.2F, age <= 0 || age >= 1 ? 0 : 1);
			}
		});
	}

	/** 베여 흩뿌려지는 피 */
	private static void bleed(FxScene x) {
		float gone = 1 - x.life;
		x.paint("blood_splat", p -> p.sprite(0, 0, 0, x.r * easeOut(x.time / 3), x.r * easeOut(x.time / 3), x.s.seed, 0.9F * gone));
		x.sparks("blood_drop", 0xFFFFFF, 14, 4, 0.05, 0.14, 0.16, 0.035, 0.07F, 1.9F, x.s.lifetime);
	}
}
