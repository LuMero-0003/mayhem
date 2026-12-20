package com.mayhem.mixin;

import com.mayhem.augment.ModAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 하데스의 퀴네에(2026-12-21): 모든 투사체가 이 플레이어를 맞히지 않고 통과한다(양쪽 사이드, 속성 동기화). */
@Mixin(Projectile.class)
public abstract class ProjectileVeilMixin {
	@Inject(method = "canHitEntity", at = @At("HEAD"), cancellable = true)
	private void mayhem$veil(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (entity instanceof LivingEntity living && living.getAttributes().hasAttribute(ModAttributes.HADES_VEIL)
				&& living.getAttributeValue(ModAttributes.HADES_VEIL) > 0) {
			cir.setReturnValue(false);
		}
	}
}