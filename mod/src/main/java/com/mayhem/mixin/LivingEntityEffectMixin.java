package com.mayhem.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mayhem.alchemy.Alchemy;
import com.mayhem.raid.BossGuard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 연금술사: 물약 효과 지속·강화·자기 해로운 효과 면역({@link Alchemy}). */
@Mixin(LivingEntity.class)
public abstract class LivingEntityEffectMixin {
	/** 보스전의 보스: 군중 제어 감소·면역 */
	@WrapMethod(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z")
	private boolean mayhem$raidBoss(MobEffectInstance effect, Entity source, Operation<Boolean> original) {
		if ((Object) this instanceof ServerPlayer player && BossGuard.isBoss(player)) {
			MobEffectInstance changed = BossGuard.effect(player, effect, source);
			return changed != null && original.call(changed, source);
		}
		return com.mayhem.combat.Support.effect((LivingEntity) (Object) this, effect, source, () -> original.call(effect, source));
	}

	@Inject(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
			at = @At("HEAD"), cancellable = true)
	private void mayhem$selfImmune(MobEffectInstance effect, Entity source, CallbackInfoReturnable<Boolean> cir) {
		if (!Alchemy.allow((LivingEntity) (Object) this, effect) || !com.mayhem.wild.Wild.allow((LivingEntity) (Object) this, effect)
				|| !com.mayhem.combat.Guards.allowEffect((LivingEntity) (Object) this, effect)) {
			cir.setReturnValue(false);
		}
	}

	@ModifyVariable(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
			at = @At("HEAD"), argsOnly = true)
	private MobEffectInstance mayhem$modify(MobEffectInstance effect) {
		return com.mayhem.augment.SimplePassives.antidote((LivingEntity) (Object) this, Alchemy.modify((LivingEntity) (Object) this, effect));
	}
}
