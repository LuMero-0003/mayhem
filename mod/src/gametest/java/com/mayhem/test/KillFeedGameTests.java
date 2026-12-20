package com.mayhem.test;

import com.mayhem.augment.AugmentService;
import com.mayhem.combat.Frost;
import com.mayhem.game.BrKillFeed;
import com.mayhem.game.GameState;
import com.mayhem.network.KillFeedPayload;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** 2026-12-20: 배틀로얄 킬로그 처치자·방법 분류, 빙결 자기 피격 방지. */
public class KillFeedGameTests {
	@GameTest
	public void killFeedClassifiesKillers(GameTestHelper helper) {
		ServerPlayer victim = start(helper);
		ServerPlayer killer = helper.makeMockServerPlayerInLevel();
		var server = helper.getLevel().getServer();
		var sources = victim.damageSources();

		KillFeedPayload fall = BrKillFeed.payload(server, victim, null, sources.fall(), false);
		check(helper, fall.killerType() == KillFeedPayload.SELF && fall.killer().equals(victim.getPlainTextName()), "fall = self");
		check(helper, fall.method().equals("env|minecraft:fall"), "fall method " + fall.method());

		KillFeedPayload command = BrKillFeed.payload(server, victim, null, sources.genericKill(), true);
		check(helper, command.killerType() == KillFeedPayload.COMMAND && command.out(), "kill command");

		KillFeedPayload unknown = BrKillFeed.payload(server, victim, null, sources.generic(), false);
		check(helper, unknown.killerType() == KillFeedPayload.UNKNOWN, "generic = unknown");

		var zombie = helper.spawn(net.minecraft.world.entity.EntityTypes.ZOMBIE, new net.minecraft.core.BlockPos(2, 2, 2));
		KillFeedPayload mob = BrKillFeed.payload(server, victim, null, sources.mobAttack(zombie), false);
		check(helper, mob.killerType() == KillFeedPayload.SELF && mob.method().equals("o|minecraft:zombie"), "mob " + mob.method());

		killer.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
		KillFeedPayload sword = BrKillFeed.payload(server, victim, killer, sources.playerAttack(killer), false);
		check(helper, sword.killerType() == KillFeedPayload.PLAYER && sword.method().equals("w|minecraft:diamond_sword"),
				"sword " + sword.method());
		helper.succeed();
	}

	/** 방패 절단: 검으로 막힌 방패의 최대 내구도 5%를 깎는다(치명타 15%). */
	@GameTest
	public void shieldCutWearsShield(GameTestHelper helper) {
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.getAttribute(com.mayhem.augment.ModAttributes.SHIELD_CUT).setBaseValue(0.05);
		player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(
				net.minecraft.world.item.Items.IRON_SWORD));
		var zombie = helper.spawn(net.minecraft.world.entity.EntityTypes.ZOMBIE,
				new net.minecraft.core.BlockPos(2, 1, 2));
		zombie.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new net.minecraft.world.item.ItemStack(
				net.minecraft.world.item.Items.SHIELD));
		zombie.startUsingItem(net.minecraft.world.InteractionHand.OFF_HAND);
		var shield = zombie.getOffhandItem();
		com.mayhem.combat.Swordsman.shieldCut(zombie, player.damageSources().playerAttack(player));
		int expected = (int) Math.ceil(shield.getMaxDamage() * 0.05);
		check(helper, shield.getDamageValue() == expected, "5% wear " + shield.getDamageValue() + " / " + expected);
		player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(
				net.minecraft.world.item.Items.STICK));
		com.mayhem.combat.Swordsman.shieldCut(zombie, player.damageSources().playerAttack(player));
		check(helper, shield.getDamageValue() == expected, "only blades cut");
		zombie.discard();
		helper.succeed();
	}

	/** 인원 부족 팀 선택권: 빠진 몫의 절반(내림, 최소 1) */
	@GameTest
	public void shortTeamBonusTokens(GameTestHelper helper) {
		check(helper, com.mayhem.game.BrShortTeam.bonusTokens(7, 1, 1) == 3, "7 tokens, solo vs duo = +3 (10 total)");
		check(helper, com.mayhem.game.BrShortTeam.bonusTokens(1, 1, 1) == 1, "minimum 1");
		check(helper, com.mayhem.game.BrShortTeam.bonusTokens(7, 3, 1) == 10, "solo vs 4: +10");
		check(helper, com.mayhem.game.BrShortTeam.bonusTokens(7, 0, 2) == 0, "full team none");
		var run = new com.mayhem.game.BattleRoyaleRun(java.util.Map.of(), java.util.Map.of(), 0, 0, 0, java.util.Optional.empty(),
				java.util.Map.of("a", 0, "b", 0, "c", 1));
		check(helper, com.mayhem.game.BrShortTeam.missing(run, "c") == 1 && com.mayhem.game.BrShortTeam.missing(run, "a") == 0, "missing");
		helper.succeed();
	}

	/** 내 빙결은 나에게 걸리지 않는다(제보 확인) */
	@GameTest
	public void ownFreezeNeverHitsSelf(GameTestHelper helper) {
		ServerPlayer player = start(helper);
		check(helper, !Frost.freeze(player, 40, 0, player), "self freeze refused");
		check(helper, !player.hasEffect(MobEffects.FREEZING), "no freezing effect");
		helper.succeed();
	}

	private static ServerPlayer start(GameTestHelper helper) {
		GameState state = GameState.get(helper.getLevel().getServer());
		state.reset();
		if (state.battleRoyale()) {
			state.setBattleRoyale(false);
		}
		state.start();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.snapTo(helper.absoluteVec(new Vec3(1, 2, 1)));
		AugmentService.resetIfNewGame(player);
		return player;
	}

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}
}
