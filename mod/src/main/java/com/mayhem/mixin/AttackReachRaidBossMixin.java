package com.mayhem.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mayhem.raid.BossGuard;
import com.mayhem.raid.BossParts;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 보스전의 보스: 근접 사거리를 뻗은 팔까지 재서 검사한다. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class AttackReachRaidBossMixin {
	@WrapOperation(method = "handleAttack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;"))
	private AABB mayhem$reach(Entity entity, Operation<AABB> original) {
		return BossGuard.isBoss(entity) ? BossParts.bounds(entity) : original.call(entity);
	}
}
