package com.mayhem.client.mixin;

import com.mayhem.client.EspClient;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** ESP 대상 엔티티를 발광(벽 너머 테두리)으로 그린다. */
@Mixin(Minecraft.class)
public abstract class MinecraftGlowingMixin {
	@Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
	private void mayhem$esp(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		// 박힌 내 던진 도끼는 나에게만 발광(2026-12-21)
		if (EspClient.glowing(entity) || com.mayhem.client.ScoutClient.glowing(entity)
				|| entity instanceof com.mayhem.combat.ThrownAxe axe && axe.isStuck()
						&& axe.getOwner() == ((Minecraft) (Object) this).player) {
			cir.setReturnValue(true);
		}
	}
}
