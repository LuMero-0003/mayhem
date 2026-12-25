package com.mayhem.mixin;

import com.mayhem.raid.BossGuard;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 보스전의 보스는 낚싯줄에 끌리지 않는다. 플레이어는 자기 클라이언트가 스스로 끌리므로 양쪽 사이드에서 막는다. */
@Mixin(FishingHook.class)
public abstract class FishingHookRaidBossMixin {
	@Inject(method = "pullEntity", at = @At("HEAD"), cancellable = true)
	private void mayhem$immovable(Entity entity, CallbackInfo ci) {
		if (BossGuard.immovable(entity)) {
			ci.cancel();
		}
	}
}
