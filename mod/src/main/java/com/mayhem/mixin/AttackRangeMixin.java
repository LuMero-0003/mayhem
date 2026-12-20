package com.mayhem.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mayhem.combat.Spearman;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.component.AttackRange;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 창술사 긴 자루: 창을 든 플레이어의 창 공격 최대 사거리 +칸(클라이언트·서버 같은 계산). */
@Mixin(AttackRange.class)
public abstract class AttackRangeMixin {
	@ModifyReturnValue(method = "effectiveMaxRange", at = @At("RETURN"))
	private float mayhem$spearReach(float range, Entity entity) {
		return range + Spearman.reachBonus(entity);
	}
}
