package com.mayhem.raid;

import com.mayhem.ServerMemory;
import com.mayhem.augment.AugmentRegistry;
import com.mayhem.augment.AugmentService;
import com.mayhem.augment.ItemGrants;
import com.mayhem.augment.effect.AugmentEffect;
import com.mayhem.augment.effect.GrantItemEffect;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 보스전에서 제작 대신 보충하는 증강템(덫·지뢰, {@link GrantItemEffect#raidSupply}). 상한만큼 가지고 있으면 시간이 흐르지 않는다. */
final class RaidRefill {
	private static final int STEP = 20;
	/** "플레이어|증강" → 보충까지 센 tick */
	private static final Map<String, Integer> WAITED = ServerMemory.map();
	private static int clock;

	private RaidRefill() {
	}

	static void forget() {
		WAITED.clear();
		clock = 0;
	}

	static void tick(MinecraftServer server) {
		if (++clock % STEP != 0) {
			return;
		}
		for (ServerPlayer hunter : RaidTeams.hunters(server)) {
			for (Identifier id : AugmentService.data(hunter).owned().keySet()) {
				AugmentRegistry.get(server, id).ifPresent(def -> {
					for (AugmentEffect effect : def.effects()) {
						if (effect instanceof GrantItemEffect grant) {
							grant.raidSupply().ifPresent(supply -> refill(hunter, hunter.getUUID() + "|" + id, grant, supply));
						}
					}
				});
			}
		}
	}

	private static void refill(ServerPlayer hunter, String key, GrantItemEffect grant, GrantItemEffect.Supply supply) {
		Item item = BuiltInRegistries.ITEM.getOptional(grant.item()).orElse(null);
		int room = item == null ? 0 : supply.max() - hunter.getInventory().countItem(item);
		if (room <= 0) {
			WAITED.remove(key);
			return;
		}
		if (WAITED.merge(key, STEP, Integer::sum) < supply.every()) {
			return;
		}
		WAITED.remove(key);
		ItemStack stack = new ItemStack(item, Math.min(room, supply.add()));
		stack.applyComponents(grant.components());
		ItemGrants.give(hunter, stack);
	}
}
