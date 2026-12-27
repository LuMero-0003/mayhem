package com.mayhem.client.mixin;

import com.mayhem.client.raid.HunterView;
import com.mayhem.client.raid.TopView;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 26.4는 몸이 아니라 카메라가 블록 속에 있어도 화면을 그 블록으로 덮는다: 탑뷰 카메라는 벽 속에 들어갈 수 있으므로 덮지 않는다 */
@Mixin(LevelExtractor.class)
public abstract class LevelExtractorTopViewMixin {
	@Inject(method = "getViewBlockingState", at = @At("HEAD"), cancellable = true)
	private static void mayhem$clear(LocalPlayer player, Frustum frustum, CallbackInfoReturnable<BlockState> cir) {
		if (TopView.boss() || HunterView.on()) {
			cir.setReturnValue(null);
		}
	}
}