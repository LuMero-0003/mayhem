package com.mayhem.combat;

import com.mayhem.Mayhem;
import com.mayhem.augment.ModAttributes;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

/**
 * 도끼 투척 {@code mayhem:axe_throw}(추가 피해 배율): 도끼를 들고 웅크린 채 우클릭(허공)하면 손의 도끼를 던진다.
 * 피해 = 던질 때 공격력(도끼 포함) × (1 + 배율), 내구도 1, 속도 {@link #SPEED}(2026-12-21 +30%). 박힌 도끼는 던진 사람만
 * 주울 수 있고 사라지지 않는다. 배틀로얄에서는 박힌 지 {@link #BR_RELEASE_TICKS} 뒤 누구나 주울 수 있다({@link ThrownAxe}).
 */
public final class AxeThrow {
	public static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Mayhem.id("thrown_axe"));
	public static final EntityType<ThrownAxe> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY,
			EntityType.Builder.<ThrownAxe>of(ThrownAxe::new, MobCategory.MISC).sized(1.0F, 1.0F)
					.clientTrackingRange(4).updateInterval(10).build(KEY));
	public static final int BR_RELEASE_TICKS = 160;
	public static final float SPEED = 1.95F;

	private AxeThrow() {
	}

	public static void register() {
		UseItemCallback.EVENT.register((player, level, hand) -> {
			ItemStack stack = player.getItemInHand(hand);
			if (!player.isShiftKeyDown() || !stack.is(ItemTags.AXES) || ModAttributes.value(player, ModAttributes.AXE_THROW) <= 0) {
				return InteractionResult.PASS;
			}
			if (player instanceof ServerPlayer serverPlayer) {
				// 바이킹: 보조 손 도끼가 던질 차례를 기다리는 동안에는 보조 손으로 바로 던지지 않는다. 우클릭을 누르고 있으면
				// 바닐라가 4 tick마다 사용을 반복하고, 주 손이 비어 있어 보조 손 사용으로 넘어가 거의 동시에 던져졌다(2026-12-21)
				if (hand == net.minecraft.world.InteractionHand.OFF_HAND && waiting(serverPlayer)) {
					return InteractionResult.FAIL;
				}
				throwAxe(serverPlayer, hand);
			}
			return InteractionResult.SUCCESS;
		});
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(AxeThrow::throwFollowUps);
	}

	public static void throwAxe(ServerPlayer player, net.minecraft.world.InteractionHand hand) {
		throwAxe(player, hand, 0F);
		// 바이킹(2026-12-21): 주 손 도끼를 던지면 조금 뒤 보조 손 도끼도 던진다
		if (hand == net.minecraft.world.InteractionHand.MAIN_HAND && Viking.offhandAxe(player)) {
			FOLLOW_UPS.add(new FollowUp(player, player.level().getServer().getTickCount() + Viking.THROW_DELAY));
		}
	}

	private record FollowUp(ServerPlayer player, int at) {
	}

	/** 바이킹의 보조 손 도끼 투척 예약 */
	private static final java.util.List<FollowUp> FOLLOW_UPS = com.mayhem.ServerMemory.list();

	/** 보조 손 도끼 투척이 예약되어 있나 */
	public static boolean waiting(ServerPlayer player) {
		return FOLLOW_UPS.stream().anyMatch(f -> f.player() == player);
	}

	private static void throwFollowUps(net.minecraft.server.MinecraftServer server) {
		int now = server.getTickCount();
		FOLLOW_UPS.removeIf(f -> {
			if (f.at() > now) {
				return false;
			}
			ServerPlayer player = f.player();
			if (!player.isRemoved() && player.isAlive() && !player.isSpectator() && Viking.offhandAxe(player)) {
				player.swing(net.minecraft.world.InteractionHand.OFF_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
				throwAxe(player, net.minecraft.world.InteractionHand.OFF_HAND, 0F);
			}
			return true;
		});
	}

	private static void throwAxe(ServerPlayer player, net.minecraft.world.InteractionHand hand, float yawOffset) {
		ItemStack held = player.getItemInHand(hand);
		if (!held.is(ItemTags.AXES)) {
			return;
		}
		float damage = (float) (attack(player, hand)
				* (1 + ModAttributes.value(player, ModAttributes.AXE_THROW)));
		ItemStack axe = held.copy();
		player.setItemInHand(hand, ItemStack.EMPTY);
		axe.hurtAndBreak(1, player.level(), player, item -> {
		});
		if (axe.isEmpty()) {
			return;
		}
		ThrownAxe thrown = new ThrownAxe(player.level(), player, axe, damage);
		thrown.setReturnHand(hand);
		thrown.shootFromRotation(player, player.getXRot(), player.getYRot() + yawOffset, 0F, SPEED, 1F);
		player.level().addFreshEntity(thrown);
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_THROW,
				SoundSource.PLAYERS, 1F, 1.2F);
	}

	/** 던지는 손의 도끼로 친 공격력: 속성은 주 손 무기 기준이라, 보조 손 도끼면 주 손 몫을 빼고 도끼 몫을 더한다 */
	private static double attack(ServerPlayer player, net.minecraft.world.InteractionHand hand) {
		double value = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
		if (hand == net.minecraft.world.InteractionHand.MAIN_HAND) {
			return value;
		}
		ItemStack main = player.getMainHandItem();
		ItemStack off = player.getOffhandItem();
		return value - DualBlades.itemDamage(main) - com.mayhem.augment.ScaledEffects.heldBonus(player, Attributes.ATTACK_DAMAGE, main)
				+ DualBlades.itemDamage(off) + com.mayhem.augment.ScaledEffects.heldBonus(player, Attributes.ATTACK_DAMAGE, off);
	}

	public static void init() {
	}
}
