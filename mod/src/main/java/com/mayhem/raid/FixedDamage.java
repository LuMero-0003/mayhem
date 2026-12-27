package com.mayhem.raid;

import com.mayhem.combat.AugmentDamage;
import com.mayhem.combat.DamageCredit;
import com.mayhem.combat.Guards;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

/** 고정 피해: 방어력·저항·인챈트·피해 배율을 보지 않고 그대로 깎는다(흡수 체력 먼저). */
public final class FixedDamage {
	private FixedDamage() {
	}

	/** label = 결과 화면에 적을 출처(스킬 id). @return 피해가 들어갔는지 */
	public static boolean deal(LivingEntity target, float amount, ServerPlayer source, String label) {
		if (amount <= 0 || !target.isAlive() || target.isInvulnerable() || immune(target) || RespawnGuard.active(target) || BossGuard.shifting(target) || RaidCutscenes.running()) {
			return false;
		}
		float before = target.getHealth() + target.getAbsorptionAmount();
		// 죽을 양이면 피해 이벤트가 기록까지 하므로 여기서는 살아남을 때만 기록한다
		boolean lethal = before <= amount;
		AugmentDamage.credit(source, label, () -> lose(target, amount, source));
		float lost = before - target.getHealth() - target.getAbsorptionAmount();
		if (!lethal && lost > 0) {
			DamageCredit.CREDITED.invoker().onCredited(new DamageCredit.Credit(source, target, lost, DamageCredit.Source.AUGMENT, label));
		}
		return lethal || lost > 0;
	}

	/** 저항 V는 피해를 아예 받지 않는 상태다 */
	private static boolean immune(LivingEntity target) {
		MobEffectInstance resistance = target.getEffect(MobEffects.RESISTANCE);
		return resistance != null && resistance.getAmplifier() >= 4;
	}

	private static void lose(LivingEntity target, float amount, ServerPlayer source) {
		if (target instanceof ServerPlayer player) {
			Guards.loseHealth(player, amount, source);
			return;
		}
		float absorbed = Math.min(target.getAbsorptionAmount(), amount);
		float rest = amount - absorbed;
		if (rest < target.getHealth()) {
			target.setAbsorptionAmount(target.getAbsorptionAmount() - absorbed);
			target.setHealth(target.getHealth() - rest);
			return;
		}
		target.damageCooldownTime = 0;
		target.setInvulnerableTime(0);
		target.hurtServer(source.level(), source.damageSources().indirectMagic(source, source), 10000F);
	}
}
