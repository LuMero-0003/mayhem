package com.mayhem.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mayhem.raid.BossBody;
import com.mayhem.raid.BossGuard;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 보스전의 보스는 부딪히거나 밀쳐도 밀리지 않는다(양쪽 사이드). 남이 직접 넣은 속도와, 꺼진 지 얼마 안 된 불도 받지 않는다(서버). */
@Mixin(Entity.class)
public abstract class EntityRaidBossMixin {
	@Inject(method = "push(DDD)V", at = @At("HEAD"), cancellable = true)
	private void mayhem$immovable(double x, double y, double z, CallbackInfo ci) {
		if (BossGuard.immovable((Entity) (Object) this)) {
			ci.cancel();
		}
	}

	@Inject(method = "setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V", at = @At("HEAD"), cancellable = true)
	private void mayhem$notSwept(Vec3 motion, CallbackInfo ci) {
		if (BossGuard.blocksMotion((Entity) (Object) this, motion)) {
			ci.cancel();
		}
	}

	/** 통과하는 동안 바닥으로 가라앉지 않게 */
	@ModifyReturnValue(method = "isNoGravity", at = @At("RETURN"))
	private boolean mayhem$floatsWhilePhasing(boolean none) {
		return none || (Object) this instanceof Player player && BossBody.phasing(player);
	}

	@Inject(method = "setRemainingFireTicks", at = @At("HEAD"), cancellable = true)
	private void mayhem$fireproof(int ticks, CallbackInfo ci) {
		if (ticks > 0 && BossGuard.fireproof((Entity) (Object) this)) {
			ci.cancel();
		}
	}
}
