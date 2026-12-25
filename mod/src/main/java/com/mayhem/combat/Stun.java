package com.mayhem.combat;

import com.mayhem.Mayhem;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * 기절(2026-12-26, 보스 공격): 상태 효과 {@code mayhem:stunned}. 걷기·점프를 막고, 플레이어는 공격·블록·아이템·스킬도 쓸 수 없다
 * ({@code DefenseSkills.locked}). 밀려나던 속도는 그대로 남는다. 보스 자신의 기절은 {@code BossGuard.stun}.
 */
public final class Stun {
	public static final Holder<MobEffect> EFFECT = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, Mayhem.id("stunned"), new StunEffect());

	private Stun() {
	}

	public static void init() {
	}

	public static void apply(LivingEntity target, int ticks, LivingEntity source) {
		target.addEffect(new MobEffectInstance(EFFECT, ticks), source);
	}

	private static final class StunEffect extends MobEffect {
		private StunEffect() {
			super(MobEffectCategory.HARMFUL, 0xFFD54A);
			addAttributeModifier(Attributes.MOVEMENT_SPEED, Mayhem.id("stunned"), -1, Operation.ADD_MULTIPLIED_TOTAL);
			addAttributeModifier(Attributes.JUMP_STRENGTH, Mayhem.id("stunned"), -1, Operation.ADD_MULTIPLIED_TOTAL);
		}
	}
}
