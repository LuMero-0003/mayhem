package com.mayhem.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mayhem.client.raid.HunterView;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 달리며 뛰면 보는 쪽으로 밀린다. 토벌자 탑뷰에서는 가는 쪽으로. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityJumpTopViewMixin {
	@WrapOperation(method = "jumpFromGround", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getYRot()F"))
	private float mayhem$heading(LivingEntity self, Operation<Float> original) {
		return self instanceof LocalPlayer player && HunterView.on() ? HunterView.heading(player) : original.call(self);
	}
}
