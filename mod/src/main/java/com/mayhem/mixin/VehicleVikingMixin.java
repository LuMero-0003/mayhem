package com.mayhem.mixin;

import com.mayhem.combat.Viking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 바이킹(2026-12-21): 바이킹이 타고 있는 보트는 피해를 받지 않는다(부서지지 않음). /kill은 막지 않는다. */
@Mixin(VehicleEntity.class)
public abstract class VehicleVikingMixin {
	@Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
	private void mayhem$vikingBoat(ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
		if ((Object) this instanceof AbstractBoat boat && Viking.guards(boat)
				&& !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			cir.setReturnValue(false);
		}
	}
}