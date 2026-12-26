package com.mayhem.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mayhem.combat.Support;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;

/** 남이 걸어 준 재생의 회복량을 준 사람의 것으로 센다({@link Support}) */
@Mixin(targets = "net.minecraft.world.effect.RegenerationMobEffect")
public abstract class RegenerationSupportMixin {
	@WrapMethod(method = "applyEffectTick")
	private boolean mayhem$count(ServerLevel level, LivingEntity entity, int amplifier, Operation<Boolean> original) {
		return Support.give(Support.regenerating(entity), entity, () -> original.call(level, entity, amplifier));
	}
}