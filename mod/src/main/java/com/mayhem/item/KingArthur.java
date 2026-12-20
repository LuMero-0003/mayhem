package com.mayhem.item;

import com.mayhem.augment.ModAttributes;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

/**
 * 히든 시너지 아서왕(2026-12-20, 엑스칼리버 + 왕관의 무게): 시너지가 켜져 있는 동안 인벤토리의 엑스칼리버에
 * 날카로움 V·휩쓸기 III·발화 II를 붙이고, 꺼지면 뗀다. 엑스칼리버는 귀속이라 다른 방법으로 인챈트되지 않는다.
 */
public final class KingArthur {
	private static final Map<ResourceKey<Enchantment>, Integer> ENCHANTS = Map.of(
			Enchantments.SHARPNESS, 5, Enchantments.SWEEPING_EDGE, 3, Enchantments.FIRE_ASPECT, 2);

	private KingArthur() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 == 0) {
				server.getPlayerList().getPlayers().forEach(KingArthur::update);
			}
		});
	}

	static void update(ServerPlayer player) {
		boolean on = ModAttributes.value(player, ModAttributes.KING_ARTHUR) > 0;
		var inventory = player.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			ItemStack stack = inventory.getItem(i);
			if (stack.is(ModItems.EXCALIBUR)) {
				apply(player, stack, on);
			}
		}
	}

	/** @return 바뀌었으면 true */
	public static boolean apply(ServerPlayer player, ItemStack stack, boolean on) {
		var registry = player.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		boolean changed = false;
		for (var entry : ENCHANTS.entrySet()) {
			Holder<Enchantment> holder = registry.getOrThrow(entry.getKey());
			int want = on ? entry.getValue() : 0;
			if (EnchantmentHelper.getItemEnchantmentLevel(holder, stack) != want) {
				EnchantmentHelper.updateEnchantments(stack, mutable -> mutable.set(holder, want));
				changed = true;
			}
		}
		return changed;
	}
}
