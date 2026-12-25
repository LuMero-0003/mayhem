package com.mayhem.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mayhem.raid.BossParts;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 보스의 드러난 핵은 5칸 높이라 땅에서 닿지 않는다. 핵을 조준할 때만 근접 사거리를 늘린다. */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerCoreReachMixin {
	@WrapOperation(method = "pick(Lnet/minecraft/world/entity/Entity;DDF)Lnet/minecraft/world/phys/HitResult;",
			at = @At(value = "INVOKE", ordinal = 0,
					target = "Lnet/minecraft/client/player/LocalPlayer;filterHitResult(Lnet/minecraft/world/phys/HitResult;Lnet/minecraft/world/phys/Vec3;D)Lnet/minecraft/world/phys/HitResult;"))
	private static HitResult mayhem$core(HitResult hit, Vec3 eye, double range, Operation<HitResult> original, Entity self, double blocks,
			double entities, float partial) {
		boolean core = hit instanceof EntityHitResult entity && BossParts.aimsAtCore(entity.getEntity(), eye, self.getViewVector(partial));
		return original.call(hit, eye, core ? range + BossParts.CORE_REACH : range);
	}
}
