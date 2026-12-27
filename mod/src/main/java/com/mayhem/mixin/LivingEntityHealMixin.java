package com.mayhem.mixin;

import com.mayhem.combat.Cleric;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** 성직자 2단계 {@code mayhem:heal_received}: 받는 회복량 증가(서버에서만 의미, 속성은 서버 전용). */
@Mixin(LivingEntity.class)
public abstract class LivingEntityHealMixin {
	@ModifyVariable(method = "heal", at = @At("HEAD"), argsOnly = true)
	private float mayhem$healReceived(float amount) {
		float received = com.mayhem.raid.RaidSupport.limit((LivingEntity) (Object) this, Cleric.received((LivingEntity) (Object) this, amount));
		com.mayhem.combat.Guards.onHeal((LivingEntity) (Object) this, received);
		com.mayhem.raid.RaidSupport.onHeal((LivingEntity) (Object) this, received);
		return received;
	}

	/** 허기로 저절로 회복하는 양: 보스전에서는 크게 줄어든다 */
	@ModifyVariable(method = "healNaturally", at = @At("HEAD"), argsOnly = true)
	private float mayhem$raidNaturalHeal(float amount) {
		return com.mayhem.raid.RaidSupport.naturalHeal((LivingEntity) (Object) this, amount);
	}
}