package com.mayhem.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mayhem.raid.ArenaMining;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 전투맵에서는 철 도구로 캐는 판정(ArenaMining). 서버·클라이언트 공용. */
@Mixin(Player.class)
public abstract class PlayerArenaMiningMixin {
	@ModifyExpressionValue(method = "getDestroySpeed", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/item/ItemStack;getDestroySpeed(Lnet/minecraft/world/level/block/state/BlockState;)F"))
	private float mayhem$arenaSpeed(float held, BlockState state) {
		return ArenaMining.speed((Player) (Object) this, state, held);
	}

	@ModifyExpressionValue(method = "hasCorrectToolForDrops", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/item/ItemStack;isCorrectToolForDrops(Lnet/minecraft/world/level/block/state/BlockState;)Z"))
	private boolean mayhem$arenaTool(boolean held, BlockState state) {
		return ArenaMining.correct((Player) (Object) this, state, held);
	}
}
