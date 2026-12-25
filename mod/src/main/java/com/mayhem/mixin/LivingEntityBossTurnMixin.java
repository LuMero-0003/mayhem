package com.mayhem.mixin;

import com.mayhem.raid.BossGuard;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 보스전의 보스: 몸이 걷는 방향이 아니라 보는 방향을 따라 돈다. 바닐라는 가만히 있으면 몸이 보는 방향과 50도까지 어긋난 채 남고
 * 그 각도가 서버와 화면마다 달라, 화면의 핵·등과 서버의 부위 판정({@link com.mayhem.raid.BossParts})이 어긋났다.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityBossTurnMixin {
	@ModifyVariable(method = "tickHeadTurn", at = @At("HEAD"), argsOnly = true)
	private float mayhem$faceForward(float target) {
		LivingEntity self = (LivingEntity) (Object) this;
		return BossGuard.isBoss(self) ? self.getYRot() : target;
	}
}
