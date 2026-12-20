package com.mayhem.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1인칭: 바닐라는 빈 보조 손을 그리지 않아 보조 손 휘두르기(격투가 8단계 양손 연타·백열권)가 보이지 않는다.
 * 보조 손이 비었고 그 손으로 휘두르는 동안에만 맨팔을 그린다(2026-12-21).
 */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class FirstPersonOffhandFistMixin {
	@Shadow
	private void submitPlayerArm(PoseStack poseStack, SubmitNodeCollector collector, int light, float equip, float swing,
			InteractionHand hand, HumanoidArm arm, PlayerRenderState state) {
	}

	@Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
	private void mayhem$offhandFist(PlayerRenderState state, FirstPersonHandsAndItemsRenderState hands, float partialTick, float pitch,
			InteractionHand hand, float swing, ItemStack stack, float equip, PoseStack poseStack, SubmitNodeCollector collector, int light,
			CallbackInfo ci) {
		if (hand != InteractionHand.OFF_HAND || !stack.isEmpty() || swing <= 0F || hands.isScoping || state.avatarRenderState == null
				|| state.avatarRenderState.isInvisible) {
			return;
		}
		poseStack.pushPose();
		submitPlayerArm(poseStack, collector, light, equip, swing, hand, state.avatarRenderState.mainArm.getOpposite(), state);
		poseStack.popPose();
		ci.cancel();
	}
}