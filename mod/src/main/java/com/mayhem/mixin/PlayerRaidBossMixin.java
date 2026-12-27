package com.mayhem.mixin;

import com.mayhem.raid.BossGuard;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 보스전의 보스는 물살에 밀리지 않고(플레이어는 자기 클라이언트가 움직이므로 양쪽 사이드), 사람 발소리 대신 모델에 맞춘 발소리만, 사람 비명 대신 보스의 맞는 소리({@link BossGuard#hurt})만 낸다. */
@Mixin(Player.class)
public abstract class PlayerRaidBossMixin implements com.mayhem.raid.BossTrail.Holder {
	@org.spongepowered.asm.mixin.Unique
	private final com.mayhem.raid.BossTrail mayhem$trail = new com.mayhem.raid.BossTrail();

	@Override
	public com.mayhem.raid.BossTrail mayhem$trail() {
		return mayhem$trail;
	}

	@Inject(method = "tick", at = @At("TAIL"))
	private void mayhem$followTrail(CallbackInfo info) {
		if (BossGuard.isBoss((Player) (Object) this)) {
			mayhem$trail.tick((Player) (Object) this);
		}
	}

	@ModifyReturnValue(method = "isPushedByFluid", at = @At("RETURN"))
	private boolean mayhem$standsInCurrents(boolean pushed) {
		return pushed && !BossGuard.isBoss((Player) (Object) this);
	}

	/** null이면 바닐라가 아무 소리도 내지 않는다 */
	@ModifyReturnValue(method = "getHurtSound", at = @At("RETURN"))
	private SoundEvent mayhem$noHumanScream(SoundEvent sound) {
		return BossGuard.isBoss((Player) (Object) this) ? null : sound;
	}

	@Inject(method = "playStepSound", at = @At("HEAD"), cancellable = true)
	private void mayhem$noHumanSteps(BlockPos pos, BlockState state, CallbackInfo info) {
		if (BossGuard.isBoss((Player) (Object) this)) {
			info.cancel();
		}
	}
}
