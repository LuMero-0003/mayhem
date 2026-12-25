package com.mayhem.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mayhem.combat.DamageHooks;
import com.mayhem.raid.BossGuard;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 피해 면역·배율({@link DamageHooks}), 방패로 막은 피해 알림(철벽). */
@Mixin(LivingEntity.class)
public abstract class LivingEntityDamageMixin {
	/** 보스전의 보스: 무적 시간을 때린 사람마다 따로 센다 */
	@WrapMethod(method = "hurtServer")
	private boolean mayhem$raidBoss(ServerLevel level, DamageSource source, float amount, Operation<Boolean> original) {
		if ((Object) this instanceof ServerPlayer player && BossGuard.isBoss(player)) {
			return BossGuard.hurt(player, source, () -> original.call(level, source, amount));
		}
		return original.call(level, source, amount);
	}

	@Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
	private void mayhem$immune(ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
		if (DamageHooks.immune((LivingEntity) (Object) this, source, amount)) {
			cir.setReturnValue(false);
			return;
		}
		com.mayhem.combat.DamageCredit.begin((LivingEntity) (Object) this);
	}

	@ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
	private float mayhem$modify(float amount, ServerLevel level, DamageSource source, float original) {
		return DamageHooks.modify((LivingEntity) (Object) this, source, amount);
	}

	/** 피해 귀속·피해량 표시: 실제로 잃은 체력 */
	@Inject(method = "hurtServer", at = @At("RETURN"))
	private void mayhem$credit(ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
		com.mayhem.combat.DamageCredit.end((LivingEntity) (Object) this, source);
	}

	@Inject(method = "applyItemBlocking", at = @At("RETURN"))
	private void mayhem$blocked(ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Optional<Float>> cir) {
		cir.getReturnValue().ifPresent(blocked -> {
			DamageHooks.onBlocked((LivingEntity) (Object) this, blocked);
			com.mayhem.combat.Guards.onBlocked((LivingEntity) (Object) this, source, blocked);
			com.mayhem.augment.SimplePassives.onShieldBlock((LivingEntity) (Object) this, source, blocked);
			com.mayhem.combat.Swordsman.shieldCut((LivingEntity) (Object) this, source);
			BossGuard.onShielded((LivingEntity) (Object) this, source);
		});
	}
}
