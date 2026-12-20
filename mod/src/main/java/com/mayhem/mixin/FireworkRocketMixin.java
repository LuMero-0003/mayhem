package com.mayhem.mixin;

import com.mayhem.combat.Archery;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 쇠뇌수 폭죽 튕김(2026-12-20, 화살과 같은 판정: 서버 판정, 클라이언트 예측). */
@Mixin(FireworkRocketEntity.class)
public abstract class FireworkRocketMixin {
	@Inject(method = "onHitBlock", at = @At("HEAD"), cancellable = true)
	private void mayhem$bounce(BlockHitResult hit, CallbackInfo ci) {
		if (Archery.bounce((FireworkRocketEntity) (Object) this, hit)) {
			ci.cancel();
		}
	}
}
