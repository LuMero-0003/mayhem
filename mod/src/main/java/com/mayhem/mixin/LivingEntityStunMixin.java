package com.mayhem.mixin;

import com.mayhem.combat.Stun;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 기절한 동안 겹친 몸에 밀려나지 않는다: 거인의 발밑에 깔려도 그 자리에 남는다. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityStunMixin {
	@ModifyReturnValue(method = "isPushable", at = @At("RETURN"))
	private boolean mayhem$stunnedStays(boolean pushable) {
		return pushable && !((LivingEntity) (Object) this).hasEffect(Stun.EFFECT);
	}
}
