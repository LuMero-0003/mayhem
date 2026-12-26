package com.mayhem.mixin;

import com.mayhem.mining.InstantMine;
import com.mayhem.raid.Arena;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 전투맵 블록은 금도 가지 않는다. 즉시 채굴(InstantMine): 대상 블록의 파괴 진행도를 1로 만든다. 서버·클라이언트 공용. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockDestroyProgressMixin {
	@Inject(method = "getDestroyProgress", at = @At("RETURN"), cancellable = true)
	private void mayhem$instantMine(Player player, BlockGetter level, BlockPos pos, CallbackInfoReturnable<Float> cir) {
		if ((Object) this instanceof BlockState state && Arena.unbreakable(player.level(), pos, state)) {
			cir.setReturnValue(0.0F);
		} else if (cir.getReturnValueF() < 1.0F && (Object) this instanceof BlockState block && InstantMine.applies(player, block)) {
			cir.setReturnValue(1.0F);
		}
	}
}
