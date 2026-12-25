package com.mayhem.mixin;

import com.mayhem.raid.BossGuard;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 보스전의 보스는 부딪히거나 밀쳐도 밀리지 않는다(양쪽 사이드). */
@Mixin(Entity.class)
public abstract class EntityRaidBossMixin {
	@Inject(method = "push(DDD)V", at = @At("HEAD"), cancellable = true)
	private void mayhem$immovable(double x, double y, double z, CallbackInfo ci) {
		if (BossGuard.immovable((Entity) (Object) this)) {
			ci.cancel();
		}
	}
}
