package com.mayhem.client.mixin;

import com.mayhem.client.BattleRoyaleHud;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 배틀로얄 진행 중에는 오른쪽 위 발전과제·레시피 해금 알림을 띄우지 않는다(킬로그를 가림, 2026-12-20). 채팅 알림은 그대로. */
@Mixin(ToastManager.class)
public abstract class ToastManagerBattleRoyaleMixin {
	@Inject(method = "addToast", at = @At("HEAD"), cancellable = true)
	private void mayhem$hideInBattleRoyale(Toast toast, CallbackInfo ci) {
		if ((toast instanceof AdvancementToast || toast instanceof net.minecraft.client.gui.components.toasts.RecipeToast)
				&& BattleRoyaleHud.state().active()) {
			ci.cancel();
		}
	}
}
