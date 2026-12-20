package com.mayhem.item;

import com.mayhem.combat.Keraunos;
import com.mayhem.skill.ModSounds;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.Level;

/** 케라우노스: 삼지창처럼 당겼다 놓으면 번개를 던진다({@link Keraunos#throwBolt}). 무기는 손에 남는다. */
public class KeraunosItem extends Item {
	/** 충전 소리에서 "준비" 소리가 나는 지점(tick, 피치 1 기준) */
	private static final float CHARGE_SOUND_READY_TICKS = 8F;

	public KeraunosItem(Item.Properties properties) {
		super(properties);
	}

	@Override
	public ItemUseAnimation getUseAnimation(ItemStack stack) {
		return ItemUseAnimation.TRIDENT;
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity entity) {
		return 72000;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		player.startUsingItem(hand);
		if (!level.isClientSide()) {
			// 소리의 "준비" 지점(0.40초)이 실제로 던질 수 있게 되는 순간에 오도록 피치를 맞춘다
			float pitch = Math.clamp(CHARGE_SOUND_READY_TICKS / (float) Keraunos.chargeTicks(player), 0.5F, 2F);
			level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.SKILL_KERAUNOS_CHARGE, SoundSource.PLAYERS, 1F, pitch);
		}
		return InteractionResult.CONSUME;
	}

	@Override
	public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remaining) {
		if (getUseDuration(stack, entity) - remaining < Keraunos.chargeTicks(entity)) {
			return false;
		}
		if (entity instanceof ServerPlayer player) {
			Keraunos.throwBolt(player, stack);
		}
		return true;
	}
}