package com.mayhem.client.mixin;

import com.mayhem.game.BrPerks;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 위장(배틀로얄, game/BrPerks): 가만히 있는 위장 플레이어의 이름표·점수를 그리지 않는다. 보스전에서 체력바가 이름을 보여 주는 토벌자도 */
@Mixin(EntityRenderer.class)
public abstract class CamouflageNameMixin {
	@Inject(method = "extractRenderState", at = @At("RETURN"))
	private void mayhem$hideName(Entity entity, EntityRenderState state, float partialTick, CallbackInfo ci) {
		if (Boolean.TRUE.equals(entity.getAttached(BrPerks.CAMOUFLAGED)) || entity instanceof net.minecraft.client.player.AbstractClientPlayer player
				&& com.mayhem.client.raid.HunterBars.visible(net.minecraft.client.Minecraft.getInstance(), player)) {
			state.nameTag = null;
			state.scoreText = null;
		}
	}
}
