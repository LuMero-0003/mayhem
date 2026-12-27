package com.mayhem.client.mixin;

import com.mayhem.client.raid.Cutaway;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 토벌자 탑뷰에서 나를 가리는 기둥은 청크를 그릴 때 빈칸으로 읽힌다 */
@Mixin(RenderSectionRegion.class)
public abstract class RenderSectionRegionCutawayMixin {
	@Inject(method = "getBlockState", at = @At("HEAD"), cancellable = true)
	private void mayhem$cutaway(BlockPos pos, CallbackInfoReturnable<BlockState> cir) {
		if (Cutaway.hides(pos)) {
			cir.setReturnValue(Blocks.AIR.defaultBlockState());
		}
	}
}