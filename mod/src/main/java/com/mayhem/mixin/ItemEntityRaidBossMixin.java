package com.mayhem.mixin;

import com.mayhem.raid.BossGuard;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 보스전 보스는 아이템을 줍지 않는다(장비를 입거나 토벌대의 물자를 치우지 못하게). */
@Mixin(ItemEntity.class)
public abstract class ItemEntityRaidBossMixin {
	@Inject(method = "playerTouch", at = @At("HEAD"), cancellable = true)
	private void mayhem$raidBoss(Player player, CallbackInfo ci) {
		if (BossGuard.isBoss(player)) {
			ci.cancel();
		}
	}
}
