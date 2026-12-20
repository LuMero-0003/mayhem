package com.mayhem.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mayhem.combat.WaterPrison;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.Fluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 물 감옥(combat/WaterPrison): 물 밖에서도 숨을 쉴 수 없고 산소가 바로 0이 된다. 단계가 높으면 더 빨리 준다. */
@Mixin(LivingEntity.class)
public abstract class WaterPrisonAirMixin {
	@WrapOperation(method = "baseTick", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/LivingEntity;isEyeInFluid(Lnet/minecraft/tags/TagKey;)Z"))
	private boolean mayhem$prisonWater(LivingEntity self, TagKey<Fluid> fluid, Operation<Boolean> original) {
		return original.call(self, fluid) || fluid == FluidTags.WATER && WaterPrison.active(self);
	}

	@WrapOperation(method = "baseTick", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/LivingEntity;decreaseAirSupply(I)I"))
	private int mayhem$prisonAir(LivingEntity self, int air, Operation<Integer> original) {
		// 물 감옥이면 산소를 바로 0으로(그 뒤는 바닐라처럼 줄어 1초마다 익사 피해)
		int left = original.call(self, WaterPrison.active(self) ? Math.min(air, 0) : air);
		return WaterPrison.extraAirLoss(self) ? original.call(self, left) : left;
	}

	/** 물에서 내려야 하는 탈것도 진짜 물에 잠겼을 때만 내린다 */
	@WrapOperation(method = "baseTick", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;dismountsUnderwater()Z"))
	private boolean mayhem$keepRiding(Entity vehicle, Operation<Boolean> original) {
		return original.call(vehicle) && ((LivingEntity) (Object) this).isEyeInFluid(FluidTags.WATER);
	}
}
