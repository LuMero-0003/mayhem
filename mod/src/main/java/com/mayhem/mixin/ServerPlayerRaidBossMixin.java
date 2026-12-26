package com.mayhem.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mayhem.raid.BossGuard;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;

/** 보스가 스스로 움직이는 동안(걷기·중력)만 속도가 커질 수 있다({@link BossGuard#blocksMotion}). */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerRaidBossMixin {
	@WrapMethod(method = "doTick")
	private void mayhem$ownMotion(Operation<Void> original) {
		if (BossGuard.isBoss((ServerPlayer) (Object) this)) {
			BossGuard.own(original::call);
		} else {
			original.call();
		}
	}
}
