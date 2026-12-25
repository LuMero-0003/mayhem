package com.mayhem.client.mixin;

import com.mayhem.client.raid.TopView;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 보스는 바닐라 공격·채굴·사용을 하지 않는다. 공격 키는 기본 공격으로만 쓴다({@link TopView}). */
@Mixin(value = Minecraft.class, priority = 900)
public abstract class MinecraftTopViewMixin {
	@Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
	private void mayhem$noAttack(CallbackInfoReturnable<Boolean> cir) {
		if (TopView.boss()) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = {"continueAttack", "startUseItem", "pickBlockOrEntity"}, at = @At("HEAD"), cancellable = true)
	private void mayhem$noUse(CallbackInfo ci) {
		if (TopView.boss()) {
			ci.cancel();
		}
	}
}
