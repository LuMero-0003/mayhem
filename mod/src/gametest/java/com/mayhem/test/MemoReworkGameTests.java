package com.mayhem.test;

import com.mayhem.Mayhem;
import com.mayhem.augment.AugmentService;
import com.mayhem.augment.ModAttributes;
import com.mayhem.combat.Archery;
import com.mayhem.combat.Spearman;
import com.mayhem.game.GameState;
import com.mayhem.item.ModItems;
import com.mayhem.skill.SkillService;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 2026-12-20 메모 반영: 바닐라 레벨 지급, 공허술사 쿨다운, 엘프의 활, 창 사거리. */
public class MemoReworkGameTests {
	@GameTest
	public void vanillaLevelsOnPickup(GameTestHelper helper) {
		ServerPlayer player = start(helper);
		int before = player.experienceLevel;
		AugmentService.giveAugment(player, Mayhem.id("enchant_hack"), 1);
		check(helper, player.experienceLevel == before + 5, "enchant hack +5 levels, got " + player.experienceLevel);
		AugmentService.giveAugment(player, Mayhem.id("potion_infusion"), 1);
		check(helper, player.experienceLevel == before + 20, "potion infusion +15 levels, got " + player.experienceLevel);
		helper.succeed();
	}

	@GameTest
	public void teleportCooldownCut(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.getAttribute(ModAttributes.TELEPORT_COOLDOWN_CUT).setBaseValue(0.3);
		check(helper, SkillService.cooldownTicks(player, 400, "teleport") == 280, "teleport -30%");
		check(helper, SkillService.cooldownTicks(player, 400, "shadow_step") == 280, "shadow step -30%");
		check(helper, SkillService.cooldownTicks(player, 400, "dash") == 400, "other skills unchanged");
		helper.succeed();
	}

	@GameTest
	public void elfBowDrawsFaster(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		check(helper, Math.abs(Archery.drawScale(player, new ItemStack(ModItems.ELF_BOW)) - 0.85) < 1.0E-6, "elf bow 0.85");
		check(helper, Archery.drawScale(player, new ItemStack(Items.BOW)) == 1, "normal bow 1");
		check(helper, new ItemStack(ModItems.ELF_BOW).getItem() instanceof net.minecraft.world.item.BowItem, "is a bow");
		helper.succeed();
	}

	@GameTest
	public void spearReachNeedsSpear(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.getAttribute(ModAttributes.SPEAR_REACH).setBaseValue(1);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SPEAR));
		check(helper, Spearman.reachBonus(player) == 1, "spear +1");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
		check(helper, Spearman.reachBonus(player) == 0, "sword none");
		helper.succeed();
	}

	private static ServerPlayer start(GameTestHelper helper) {
		GameState state = GameState.get(helper.getLevel().getServer());
		state.reset();
		if (state.battleRoyale()) {
			state.setBattleRoyale(false);
		}
		state.start();
		return helper.makeMockServerPlayerInLevel();
	}

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}
}
