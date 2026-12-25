package com.mayhem.mixin;

import com.mayhem.raid.Arena;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 보스전 전투맵의 설치 높이 제한은 양동이로 붓는 액체에도 적용한다(물기둥으로 높은 곳에 오르지 못하게). */
@Mixin(BucketItem.class)
public abstract class ArenaBucketMixin {
	@Inject(method = "emptyContents", at = @At("HEAD"), cancellable = true)
	private void mayhem$buildLimit(@Nullable LivingEntity user, Level level, BlockPos pos, @Nullable BlockHitResult hit,
			CallbackInfoReturnable<Boolean> cir) {
		if (!Arena.canPlace(level, pos)) {
			cir.setReturnValue(false);
		}
	}
}
