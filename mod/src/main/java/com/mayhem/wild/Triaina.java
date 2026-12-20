package com.mayhem.wild;

import com.mayhem.augment.ModAttributes;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/**
 * 트리아이나(2026-12-21, 포세이돈): 포세이돈이 있는 동안 인벤토리의 항해사 삼지창을 트리아이나로 바꾸고, 잃으면 되돌린다.
 * 아이템은 그대로 바닐라 삼지창이라 삼지창 판정(항해사·포세이돈·충성 귀환)을 모두 받고, 컴포넌트만 바꾼다:
 * 근접 피해 10·공격 속도 1.4(바닐라 9·1.1), 던진 피해 9(바닐라 8, {@link #THROW_BONUS}), 이름·희귀도.
 * 치명타 확률 +20%·치명타 피해 +10%는 combat/Crits. 부서지지 않음은 항해사 삼지창이 이미 가진다.
 * 모습: item_model mayhem:triaina(손·GUI), 던진 모습은 첨부 {@link #THROWN}.
 */
public final class Triaina {
	public static final String MARK = "mayhem_triaina";
	public static final double MELEE_DAMAGE = 10;
	public static final double ATTACK_SPEED = 1.4;
	public static final float THROW_BONUS = 1F;

	private Triaina() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 == 0) {
				server.getPlayerList().getPlayers().forEach(Triaina::update);
			}
		});
	}

	public static void update(ServerPlayer player) {
		boolean on = ModAttributes.value(player, ModAttributes.POSEIDON) > 0;
		var inventory = player.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			ItemStack stack = inventory.getItem(i);
			if (Sailor.isSailorTrident(stack) && is(stack) != on) {
				if (on) {
					evolve(stack);
				} else {
					revert(stack);
				}
			}
		}
	}

	/** 던진 트리아이나 표식(클라이언트가 전용 텍스처로 그림) */
	public static final net.fabricmc.fabric.api.attachment.v1.AttachmentType<Boolean> THROWN =
			net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry.<Boolean>builder()
					.syncWith(net.minecraft.network.codec.ByteBufCodecs.BOOL.cast(),
							net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate.all())
					.buildAndRegister(com.mayhem.Mayhem.id("triaina_thrown"));

	public static boolean is(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return data != null && data.copyTag().getBooleanOr(MARK, false);
	}

	public static void evolve(ItemStack stack) {
		stack.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.builder()
				.add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, MELEE_DAMAGE - 1,
						AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
				.add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, ATTACK_SPEED - 4,
						AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
				.build());
		stack.set(DataComponents.ITEM_NAME, Component.translatable("item.mayhem.triaina"));
		stack.set(DataComponents.RARITY, Rarity.EPIC);
		stack.set(DataComponents.ITEM_MODEL, com.mayhem.Mayhem.id("triaina"));
		CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putBoolean(MARK, true));
	}

	public static void revert(ItemStack stack) {
		stack.remove(DataComponents.ATTRIBUTE_MODIFIERS);
		stack.remove(DataComponents.ITEM_NAME);
		stack.remove(DataComponents.RARITY);
		stack.remove(DataComponents.ITEM_MODEL);
		CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.remove(MARK));
	}
}