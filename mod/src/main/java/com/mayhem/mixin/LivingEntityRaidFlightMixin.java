package com.mayhem.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mayhem.raid.BossFlight;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 하늘로 사라진 보스는 조준에도 투사체에도 걸리지 않는다(양쪽 사이드). */
@Mixin(LivingEntity.class)
public abstract class LivingEntityRaidFlightMixin {
	@ModifyReturnValue(method = "isPickable", at = @At("RETURN"))
	private boolean mayhem$goneFromSight(boolean pickable) {
		return pickable && !BossFlight.hidden((LivingEntity) (Object) this);
	}
}
