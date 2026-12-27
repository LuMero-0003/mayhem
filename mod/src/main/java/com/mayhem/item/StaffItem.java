package com.mayhem.item;

import com.mayhem.combat.MagicMissile;
import com.mayhem.fx.SkillFx;
import com.mayhem.skill.ModSounds;
import net.minecraft.server.level.ServerLevel;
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

/** 원소술사·시공술사의 지팡이(2026-12-26): 활처럼 모았다가 놓으면 {@link MagicMissile}을 쏜다. 화살이 필요 없고 부서지지 않는다. */
public class StaffItem extends Item {
	/** 끝까지 모으는 시간. 아이템 모델(items/*_staff.json)의 scale도 이 값에 맞춘다 */
	public static final int CHARGE_TICKS = 20;
	/** 다 모은 동안 지팡이 끝과 발밑에 뜨는 이펙트(뒤에 0 = 원소술사, 1 = 시공술사). 놓으면 사라진다 */
	public static final String READY = "staff_ready";
	private static final float MIN_POWER = 0.1F;

	public StaffItem(Properties properties) {
		super(properties);
	}

	/** 활과 같은 곡선: 모은 정도 0~1 */
	public static float power(int ticks) {
		float t = Math.min(1, ticks / (float) CHARGE_TICKS);
		return (t * t + 2 * t) / 3;
	}

	@Override
	public ItemUseAnimation getUseAnimation(ItemStack stack) {
		return ItemUseAnimation.BOW;
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity entity) {
		return 72000;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		player.startUsingItem(hand);
		if (!level.isClientSide()) {
			level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.SKILL_STAFF_CHARGE, SoundSource.PLAYERS, 0.6F, 1);
		}
		return InteractionResult.CONSUME;
	}

	/** 다 모이면 소리로 알린다 */
	@Override
	public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
		if (!level.isClientSide() && getUseDuration(stack, entity) - remaining == CHARGE_TICKS) {
			level.playSound(null, entity.getX(), entity.getY(), entity.getZ(), ModSounds.SKILL_STAFF_READY, SoundSource.PLAYERS, 0.8F, 1);
			SkillFx.spawn((ServerLevel) level, entity.position(), READY + (stack.is(ModItems.CHRONO_STAFF) ? 1 : 0), 1, getUseDuration(stack, entity), entity);
		}
	}

	@Override
	public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remaining) {
		float power = power(getUseDuration(stack, entity) - remaining);
		if (power < MIN_POWER) {
			return false;
		}
		if (entity instanceof ServerPlayer player) {
			MagicMissile.shoot(player, stack, power);
		}
		return true;
	}
}
