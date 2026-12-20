package com.mayhem.combat;

import com.mayhem.augment.ModAttributes;
import com.mayhem.skill.Skill;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/**
 * 창술사(2026-12-20). 창 증강 대부분은 데이터(held "#minecraft:spears")로 만든다.
 * <ul>
 * <li>{@code spear_reach}(긴 자루): 창을 들고 있으면 창 공격 사거리 +칸(mixin/AttackRangeMixin, 양쪽 사이드).</li>
 * <li>{@code spear_mounted}(기병 돌격): {@link NewDamageMods}.</li>
 * <li>스킬 spear_whirl(회전 창술): 창을 들고 반경 {@link #WHIRL_RADIUS} 안 적 모두에게 공격력 × power.</li>
 * </ul>
 */
public final class Spearman {
	public static final double WHIRL_RADIUS = 4;

	private Spearman() {
	}

	/** AttackRangeMixin: 창을 든 플레이어의 사거리 보너스 */
	public static float reachBonus(Entity entity) {
		if (entity instanceof Player player && player.getAttributes().hasAttribute(ModAttributes.SPEAR_REACH)
				&& player.getMainHandItem().is(ItemTags.SPEARS)) {
			return (float) player.getAttributeValue(ModAttributes.SPEAR_REACH);
		}
		return 0;
	}

	public static boolean spearWhirl(Skill.Context c) {
		ServerPlayer player = c.player();
		if (!player.getMainHandItem().is(ItemTags.SPEARS)) {
			player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("mayhem.skill.need_spear"), true);
			return false;
		}
		ServerLevel level = player.level();
		float damage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE) * c.power();
		boolean hitAny = false;
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(WHIRL_RADIUS, 1, WHIRL_RADIUS),
				e -> Targets.canHit(player, e) && e.distanceToSqr(player) <= WHIRL_RADIUS * WHIRL_RADIUS)) {
			hitAny |= AugmentDamage.deal(player, target, player.damageSources().playerAttack(player), damage, false);
		}
		com.mayhem.fx.SkillFx.spawn(level, player.position(), "spin_slash", (float) WHIRL_RADIUS, 11, player);
		for (int i = 0; i < 24; i++) {
			double angle = Math.PI * 2 * i / 24;
			level.sendParticles(ParticleTypes.CRIT, player.getX() + Math.cos(angle) * WHIRL_RADIUS, player.getY() + 1,
					player.getZ() + Math.sin(angle) * WHIRL_RADIUS, 1, 0.1, 0.1, 0.1, 0.05);
		}
		level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1F,
				0.8F);
		if (hitAny) {
			level.playSound(null, player.getX(), player.getY(), player.getZ(), com.mayhem.skill.ModSounds.SKILL_SPIN_HIT,
					SoundSource.PLAYERS, 1F, 0.85F);
		}
		return true;
	}
}
