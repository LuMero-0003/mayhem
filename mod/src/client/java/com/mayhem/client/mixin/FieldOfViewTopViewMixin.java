package com.mayhem.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mayhem.client.raid.HunterView;
import com.mayhem.raid.BossGuard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 바닐라는 이동 속도로 시야각을 바꾼다. 보스는 공격마다 멈추므로 화면이 당겨지지 않게 고정한다. */
@Mixin(AbstractClientPlayer.class)
public abstract class FieldOfViewTopViewMixin {
	@ModifyReturnValue(method = "getFieldOfViewModifier", at = @At("RETURN"))
	private float mayhem$steady(float modifier) {
		return BossGuard.isBoss((AbstractClientPlayer) (Object) this) || HunterView.on() && (Object) this == Minecraft.getInstance().player ? 1 : modifier;
	}
}
