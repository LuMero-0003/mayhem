package com.mayhem.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mayhem.raid.Arena;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** 폭발은 보스전 전투맵 블록을 건너뛴다(블록 아이템이 떨어지지 않게 목록에서 뺀다). */
@Mixin(ServerExplosion.class)
public abstract class ArenaExplosionMixin {
	@Shadow
	@Final
	private ServerLevel level;

	@ModifyReturnValue(method = "calculateExplodedPositions", at = @At("RETURN"))
	private List<BlockPos> mayhem$keepArena(List<BlockPos> positions) {
		return positions.stream().anyMatch(pos -> Arena.isProtected(level, pos))
				? new java.util.ArrayList<>(positions.stream().filter(pos -> !Arena.isProtected(level, pos)).toList()) : positions;
	}
}
