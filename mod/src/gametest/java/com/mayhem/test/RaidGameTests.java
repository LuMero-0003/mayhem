package com.mayhem.test;

import com.mayhem.augment.AugmentDefinition;
import com.mayhem.augment.AugmentRegistry;
import com.mayhem.augment.AugmentService;
import com.mayhem.augment.AugmentTier;
import com.mayhem.augment.ModAttachments;
import com.mayhem.augment.PlayerAugmentData;
import com.mayhem.combat.Targets;
import com.mayhem.game.BrTeams;
import com.mayhem.game.GameState;
import com.mayhem.network.AugmentNetworking;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;

/** 보스전(1 vs ALL): 전용 차원, 모드 분리, 증강 풀, 전투맵, 단계, 보스 규칙. */
public class RaidGameTests {
	/** 바닐라 최대 체력 한도(1024)를 넘는 보스 체력 */
	@GameTest
	public void maxHealthCapRaised(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(3100);
		check(helper, player.getMaxHealth() == 3100F, "above the vanilla cap, got " + player.getMaxHealth());
		helper.succeed();
	}

	@GameTest
	public void raidModeIsSeparate(GameTestHelper helper) {
		GameState state = GameState.get(helper.getLevel().getServer());
		state.reset();
		state.setBattleRoyale(true);
		state.setBossRaid(true);
		check(helper, state.bossRaid() && !state.battleRoyale() && state.duelRules(), "raid replaces battle royale");
		state.setBattleRoyale(true);
		check(helper, !state.bossRaid() && state.battleRoyale() && state.duelRules(), "and back");
		state.setBattleRoyale(false);
		check(helper, !state.duelRules(), "survival has no duel rules");
		helper.succeed();
	}

	/** 토벌대끼리는 서로 맞히지 않고, 증강이 팀원으로 본다 */
	@GameTest
	public void huntersAreAllies(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		GameState state = raid(server);
		ServerPlayer a = player(helper);
		ServerPlayer b = player(helper);
		check(helper, !BrTeams.teammates(a, b), "no teams in the lobby");
		state.start();
		check(helper, BrTeams.teammates(a, b), "hunters are teammates");
		check(helper, !Targets.canHit(a, b), "hunters cannot hit each other");
		lobby(server);
		helper.succeed();
	}

	/** 보스전은 배틀로얄처럼 승패가 나면 플레이가 멈춘다(야생 뒤풀이 없음) */
	@GameTest
	public void raidEndsPlay(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		GameState state = raid(server);
		state.start();
		check(helper, state.isPlaying() && state.allowsSkills(), "running");
		state.end();
		check(helper, !state.isPlaying() && !state.allowsSkills(), "stops after the end");
		lobby(server);
		helper.succeed();
	}

	/** 배틀로얄 풀 321개 중 야생 요소·전제가 없는 67개를 뺀 254개 */
	@GameTest
	public void raidPoolHas254Augments(GameTestHelper helper) {
		List<AugmentDefinition> br = AugmentRegistry.lookup(helper.getLevel().getServer()).listElements()
				.filter(h -> h.key().identifier().getNamespace().equals("mayhem") && !h.key().identifier().equals(AugmentService.NO_AUGMENT))
				.map(h -> h.value()).filter(d -> d.mode().allows(true)).toList();
		long raid = br.stream().filter(AugmentDefinition::bossRaid).count();
		check(helper, br.size() == 321 && raid == 254, "battle royale " + br.size() + ", raid " + raid);
		helper.succeed();
	}

	/** 추첨·무작위 획득·묘지에서 제외 증강이 나오지 않고, 배틀로얄 전용 증강은 나온다 */
	@GameTest
	public void excludedNeverDrawnInRaid(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		GameState state = raid(server);
		ServerPlayer player = player(helper);
		state.start();
		boolean brOnly = false;
		for (AugmentTier tier : List.of(AugmentTier.IRON, AugmentTier.GOLD, AugmentTier.DIAMOND)) {
			for (int i = 0; i < 60; i++) {
				player.setAttached(ModAttachments.PLAYER_AUGMENTS, PlayerAugmentData.EMPTY);
				AugmentService.forceOffer(player, tier);
				for (var slot : AugmentService.data(player).offer().orElseThrow().slots()) {
					brOnly |= checkAllowed(helper, server, slot.augment());
				}
			}
			player.setAttached(ModAttachments.PLAYER_AUGMENTS, PlayerAugmentData.EMPTY);
			for (Identifier id : AugmentService.grantRandom(player, Optional.of(tier), 40)) {
				brOnly |= checkAllowed(helper, server, id);
			}
		}
		check(helper, brOnly, "battle royale augments are shared");
		player.setAttached(ModAttachments.PLAYER_AUGMENTS, PlayerAugmentData.EMPTY);
		player.setAttached(ModAttachments.PLAYER_AUGMENTS, AugmentService.data(player)
				.withSeen(java.util.Set.of(com.mayhem.Mayhem.id("ore_god"), com.mayhem.Mayhem.id("long_reach"))));
		check(helper, AugmentService.graveyardPool(player).equals(List.of(com.mayhem.Mayhem.id("long_reach"))),
				"graveyard " + AugmentService.graveyardPool(player));
		lobby(server);
		helper.succeed();
	}

	private static boolean checkAllowed(GameTestHelper helper, MinecraftServer server, Identifier id) {
		AugmentDefinition def = AugmentRegistry.get(server, id).orElseThrow();
		check(helper, def.bossRaid() && def.mode().allows(true), id + " must not appear in a raid");
		return def.mode() == AugmentDefinition.Mode.BATTLE_ROYALE;
	}

	/** 채울 수 없는 시너지는 보이지 않고, 뺀 단계는 켜지지 않는다 */
	@GameTest
	public void unreachableSynergiesHidden(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		GameState state = raid(server);
		state.start();
		check(helper, AugmentNetworking.raidSynergyVisible(server, "warrior"), "warrior is visible");
		for (String tag : List.of("miner", "merchant", "wanderer", "hunter", "fisher")) {
			check(helper, !AugmentNetworking.raidSynergyVisible(server, tag), tag + " is hidden");
		}
		var warrior = AugmentRegistry.synergies(server).get(net.minecraft.resources.ResourceKey.create(AugmentRegistry.SYNERGY_KEY,
				com.mayhem.Mayhem.id("warrior"))).orElseThrow().value();
		for (int i = 0; i < warrior.levels().size(); i++) {
			var level = warrior.levels().get(i);
			boolean killStep = level.count() == 7 && level.mode() == AugmentDefinition.Mode.BATTLE_ROYALE;
			if (level.mode().allows(true)) {
				check(helper, warrior.isActive(i, 20, state) == !killStep, "warrior step " + level.count());
			}
		}
		lobby(server);
		helper.succeed();
	}

	/** 대기실 + 보스전 모드 */
	static GameState raid(MinecraftServer server) {
		GameState state = GameState.get(server);
		state.reset();
		state.setBossRaid(true);
		return state;
	}

	static void lobby(MinecraftServer server) {
		GameState state = GameState.get(server);
		state.reset();
		state.setBossRaid(false);
	}

	static ServerPlayer player(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		return player;
	}

	static void check(GameTestHelper helper, boolean ok, String message) {
		if (!ok) {
			helper.fail(message);
		}
	}
}