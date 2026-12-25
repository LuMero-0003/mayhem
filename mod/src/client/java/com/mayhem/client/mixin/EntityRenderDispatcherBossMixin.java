package com.mayhem.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mayhem.client.raid.BossRenderState;
import com.mayhem.client.raid.BossRenderer;
import com.mayhem.client.raid.BossRenderers;
import java.util.Map;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 보스가 된 플레이어(첨부 mayhem:raid_boss)는 보스 모델로 그린다. 바닐라는 상태로 렌더러를 다시 찾으므로 두 곳을 모두 바꾼다. */
@Mixin(EntityRenderDispatcher.class)
public class EntityRenderDispatcherBossMixin {
	@WrapOperation(method = "onResourceManagerReload", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/entity/EntityRenderers;createEntityRenderers(Lnet/minecraft/client/renderer/entity/EntityRendererProvider$Context;)Ljava/util/Map;"))
	private Map<?, ?> mayhem$bossRenderers(EntityRendererProvider.Context context, Operation<Map<?, ?>> original) {
		BossRenderers.reload(context);
		return original.call(context);
	}

	@Inject(method = "getRenderer(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/client/renderer/entity/EntityRenderer;", at = @At("HEAD"), cancellable = true)
	private void mayhem$bossOfEntity(Entity entity, CallbackInfoReturnable<EntityRenderer<?, ?>> cir) {
		BossRenderer renderer = BossRenderers.of(entity);
		if (renderer != null) {
			cir.setReturnValue(renderer);
		}
	}

	@Inject(method = "getRenderer(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;)Lnet/minecraft/client/renderer/entity/EntityRenderer;",
			at = @At("HEAD"), cancellable = true)
	private void mayhem$bossOfState(EntityRenderState state, CallbackInfoReturnable<EntityRenderer<?, ?>> cir) {
		if (state instanceof BossRenderState boss) {
			cir.setReturnValue(boss.renderer());
		}
	}
}
