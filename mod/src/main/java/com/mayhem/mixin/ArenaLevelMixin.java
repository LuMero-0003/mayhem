package com.mayhem.mixin;

import com.mayhem.raid.Arena;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 보스전 전투맵 블록은 스킬·피스톤·불 등 무엇으로도 바뀌지 않는다. destroyBlock은 아이템을 먼저 떨구므로 따로 막는다. */
@Mixin(Level.class)
public abstract class ArenaLevelMixin {
	@Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
			at = @At("HEAD"), cancellable = true)
	private void mayhem$keepArena(BlockPos pos, BlockState state, int flags, int limit, CallbackInfoReturnable<Boolean> cir) {
		if (Arena.isProtected((Level) (Object) this, pos)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;I)Z",
			at = @At("HEAD"), cancellable = true)
	private void mayhem$keepArenaDrops(BlockPos pos, boolean drop, @Nullable Entity breaker, int limit,
			CallbackInfoReturnable<Boolean> cir) {
		if (Arena.isProtected((Level) (Object) this, pos)) {
			cir.setReturnValue(false);
		}
	}
}
