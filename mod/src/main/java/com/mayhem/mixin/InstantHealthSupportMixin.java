package com.mayhem.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mayhem.combat.Support;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;

/** 던진 즉시 치유 물약의 회복량을 던진 사람의 것으로 센다({@link Support}) */
@Mixin(targets = "net.minecraft.world.effect.HealOrHarmMobEffect")
public abstract class InstantHealthSupportMixin {
	@WrapMethod(method = "applyInstantaneousEffect")
	private void mayhem$count(ServerLevel level, Entity source, Entity owner, LivingEntity entity, int amplifier, double scale,
			Operation<Void> original) {
		Support.give(owner, entity, () -> {
			original.call(level, source, owner, entity, amplifier, scale);
		});
	}
}