package com.mayhem.client.mixin;

import com.mayhem.client.raid.Cutscenes;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 컷씬 동안 HUD(채팅 포함) 대신 검은 띠와 제목만 그린다. */
@Mixin(Hud.class)
public abstract class HudCutsceneMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void mayhem$cutscene(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		if (Cutscenes.playing()) {
			Cutscenes.draw(graphics);
			ci.cancel();
		}
	}
}
