package com.mayhem.mixin;

import com.mayhem.raid.BossBody;
import net.minecraft.world.entity.player.Player;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 돌격하는 드래곤은 블록을 통과한다(양쪽 사이드). 서버의 이동 검사도 noPhysics를 보고 넘어간다. */
@Mixin(Player.class)
public abstract class PlayerRaidPhasingMixin {
	@Inject(method = "tick", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Player;noPhysics:Z", opcode = Opcodes.PUTFIELD,
			shift = At.Shift.AFTER, ordinal = 0))
	private void mayhem$passThrough(CallbackInfo ci) {
		Player self = (Player) (Object) this;
		if (BossBody.phasing(self)) {
			self.noPhysics = true;
		}
	}
}
