package com.mayhem.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mayhem.client.raid.HunterView;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** 바닐라는 보는 쪽으로 갈 때만 달린다. 토벌자 탑뷰에서는 커서를 어디에 두든 가는 쪽으로 달린다. */
@Mixin(ClientInput.class)
public abstract class ClientInputTopViewMixin {
	@Shadow
	protected Vec2 moveVector;

	@ModifyReturnValue(method = "hasForwardImpulse", at = @At("RETURN"))
	private boolean mayhem$anyWay(boolean forward) {
		return forward || (Object) this instanceof KeyboardInput && moveVector.lengthSquared() > 1.0E-5F && HunterView.on();
	}
}
