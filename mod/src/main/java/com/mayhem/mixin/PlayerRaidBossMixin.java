package com.mayhem.mixin;

import com.mayhem.raid.BossGuard;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 보스전의 보스는 물살에 밀리지 않는다(플레이어는 자기 클라이언트가 움직이므로 양쪽 사이드). */
@Mixin(Player.class)
public abstract class PlayerRaidBossMixin {
	@ModifyReturnValue(method = "isPushedByFluid", at = @At("RETURN"))
	private boolean mayhem$standsInCurrents(boolean pushed) {
		return pushed && !BossGuard.isBoss((Player) (Object) this);
	}
}
