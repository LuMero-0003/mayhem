package com.mayhem.client.mixin;

import com.mayhem.client.raid.Cutscenes;
import com.mayhem.client.raid.TopView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 탑뷰 동안 커서를 잡지 않고, 휠은 단축바 대신 확대·축소로 쓴다. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerTopViewMixin {
	@Inject(method = "grabMouse", at = @At("HEAD"), cancellable = true)
	private void mayhem$free(CallbackInfo ci) {
		if (TopView.boss()) {
			ci.cancel();
		}
	}

	/** 컷씬 동안 시선을 돌리지 않는다 */
	@Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
	private void mayhem$cutscene(double time, CallbackInfo ci) {
		if (Cutscenes.playing()) {
			ci.cancel();
		}
	}

	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void mayhem$zoom(long window, double x, double y, CallbackInfo ci) {
		if (Cutscenes.playing() && Minecraft.getInstance().gui.screen() == null) {
			ci.cancel();
		} else if (TopView.active()) {
			TopView.zoom(y);
			ci.cancel();
		}
	}
}
