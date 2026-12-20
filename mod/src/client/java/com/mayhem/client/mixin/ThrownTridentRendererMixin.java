package com.mayhem.client.mixin;

import com.mayhem.client.item.TriainaRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ThrownTridentRenderer;
import net.minecraft.client.renderer.entity.state.ThrownTridentRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 던진 트리아이나(첨부 mayhem:triaina_thrown)는 바닐라 삼지창 대신 트리아이나 메시로 그린다(2026-12-21). */
@Mixin(ThrownTridentRenderer.class)
public abstract class ThrownTridentRendererMixin extends EntityRenderer<ThrownTrident, ThrownTridentRenderState> {
	protected ThrownTridentRendererMixin(EntityRendererProvider.Context context) {
		super(context);
	}

	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/projectile/arrow/ThrownTrident;Lnet/minecraft/client/renderer/entity/state/ThrownTridentRenderState;F)V",
			at = @At("RETURN"))
	private void mayhem$markTriaina(ThrownTrident trident, ThrownTridentRenderState state, float partialTick, CallbackInfo ci) {
		((TriainaRenderer.ThrownState) state).mayhem$setTriaina(trident.getAttachedOrElse(com.mayhem.wild.Triaina.THROWN, false));
	}

	@Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/ThrownTridentRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
			at = @At("HEAD"), cancellable = true)
	private void mayhem$triainaMesh(ThrownTridentRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
		if (((TriainaRenderer.ThrownState) state).mayhem$triaina()
				&& TriainaRenderer.submitThrown(poseStack, collector, state.yRot, state.xRot, state.lightCoords, OverlayTexture.NO_OVERLAY, state.isFoil)) {
			super.submit(state, poseStack, collector, camera);
			ci.cancel();
		}
	}
}