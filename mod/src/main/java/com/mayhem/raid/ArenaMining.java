package com.mayhem.raid;

import java.util.List;
import java.util.function.Supplier;
import com.google.common.base.Suppliers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 전투맵의 채굴(2026-12-26): 보스전에서는 도구를 만들 수 없으므로, 손에 무엇을 들었든 그 블록에 맞는 철 도구로 캔 것으로 친다.
 * 손에 든 것이 더 좋으면 그대로. 양쪽 사이드에서 같은 판정({@code PlayerArenaMiningMixin}).
 */
public final class ArenaMining {
	private static final Supplier<List<ItemStack>> TOOLS = Suppliers.memoize(() -> List.of(new ItemStack(Items.IRON_PICKAXE),
			new ItemStack(Items.IRON_AXE), new ItemStack(Items.IRON_SHOVEL), new ItemStack(Items.IRON_HOE), new ItemStack(Items.IRON_SWORD),
			new ItemStack(Items.SHEARS)));

	private ArenaMining() {
	}

	public static float speed(Player player, BlockState state, float held) {
		if (!Arena.inside(player)) {
			return held;
		}
		float best = held;
		for (ItemStack tool : TOOLS.get()) {
			best = Math.max(best, tool.getDestroySpeed(state));
		}
		return best;
	}

	public static boolean correct(Player player, BlockState state, boolean held) {
		return held || Arena.inside(player) && TOOLS.get().stream().anyMatch(tool -> tool.isCorrectToolForDrops(state));
	}
}
