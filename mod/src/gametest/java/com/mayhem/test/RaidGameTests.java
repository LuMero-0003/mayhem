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
import com.mayhem.raid.Arena;
import com.mayhem.raid.ArenaDefinition;
import com.mayhem.raid.BossRaid;
import com.mayhem.raid.RaidPhase;
import com.mayhem.raid.RaidSettings;
import com.mayhem.raid.RaidState;
import com.mayhem.raid.RaidTeams;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/** 보스전(1 vs ALL): 전용 차원, 모드 분리, 증강 풀, 전투맵, 단계, 보스 규칙. */
public class RaidGameTests {
	private static final Identifier CANYON = com.mayhem.Mayhem.id("canyon");
	private static final Identifier GIANT = com.mayhem.Mayhem.id("siege_giant");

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

	/** 테스트 서버에는 전용 차원이 없어 테스트 월드의 먼 자리에 놓는다 */
	private static boolean[] placeCanyon(GameTestHelper helper, int slot) {
		boolean[] result = new boolean[2];
		Arena.testLevel = helper.getLevel();
		Arena.place(helper.getLevel().getServer(), CANYON, slot, ok -> {
			result[0] = true;
			result[1] = ok;
		});
		return result;
	}

	@GameTest(maxTicks = 400)
	public void arenaPlacesAndClears(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		var level = helper.getLevel();
		ArenaDefinition def = ArenaDefinition.get(server, CANYON).orElseThrow();
		boolean[] placed = placeCanyon(helper, 107);
		boolean[] cleared = new boolean[1];
		BlockPos origin = Arena.origin(107);
		helper.startSequence().thenWaitUntil(() -> check(helper, placed[0], "placing")).thenExecute(() -> {
			check(helper, placed[1], "placed");
			BlockPos boss = origin.offset(def.boss());
			check(helper, level.getBlockState(boss.below()).isSolidRender(), "ground under the boss: " + level.getBlockState(boss.below())
					+ " template " + server.getStructureTemplateManager().get(com.mayhem.Mayhem.id("boss_arena/canyon/1_1")).map(t -> t.getSize()));
			for (int y = 0; y < 12; y++) {
				check(helper, level.getBlockState(boss.above(y)).isAir(), "air above the boss at " + y);
			}
			check(helper, def.camps().size() == 4 && def.chests().size() == 8 && def.pillars().size() == 6, "counts");
			for (BlockPos chest : def.chests()) {
				check(helper, level.getBlockEntity(origin.offset(chest)) instanceof ChestBlockEntity c && c.getLootTable() != null,
						"loot chest at " + chest);
			}
			for (BlockPos camp : def.camps()) {
				check(helper, level.getBlockState(origin.offset(camp).below()).isSolidRender(), "camp ground " + camp);
			}
			for (BlockPos pillar : def.pillars()) {
				check(helper, level.getBlockState(origin.offset(pillar).above(4)).isSolidRender(), "pillar " + pillar);
			}
			level.setBlock(boss.above(3), Blocks.STONE.defaultBlockState(), 3);
			Arena.clear(server, 107, () -> cleared[0] = true);
		}).thenWaitUntil(() -> check(helper, cleared[0], "clearing")).thenExecute(() -> {
			for (BlockPos pos : BlockPos.betweenClosed(origin, origin.offset(def.size()))) {
				check(helper, level.getBlockState(pos).isAir(), "left behind at " + pos);
			}
			check(helper, !Arena.isProtected(level, origin.offset(def.boss()).below()), "protection ends with the map");
		}).thenSucceed();
	}

	/** 없는 맵이면 실패를 알린다 */
	@GameTest(maxTicks = 400)
	public void missingArenaReportsFailure(GameTestHelper helper) {
		boolean[] result = new boolean[2];
		Arena.testLevel = helper.getLevel();
		Arena.place(helper.getLevel().getServer(), com.mayhem.Mayhem.id("nowhere"), 106, ok -> {
			result[0] = true;
			result[1] = ok;
		});
		helper.startSequence().thenWaitUntil(() -> check(helper, result[0], "waiting"))
				.thenExecute(() -> check(helper, !result[1], "must fail")).thenSucceed();
	}

	@GameTest(maxTicks = 400)
	public void arenaBlocksAreProtected(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		var level = helper.getLevel();
		ArenaDefinition def = ArenaDefinition.get(server, CANYON).orElseThrow();
		boolean[] placed = placeCanyon(helper, 108);
		BlockPos boss = Arena.origin(108).offset(def.boss());
		helper.startSequence().thenWaitUntil(() -> check(helper, placed[0], "placing")).thenExecute(() -> {
			ServerPlayer player = player(helper);
			BlockPos ground = boss.below();
			check(helper, Arena.isProtected(level, ground), "map block is protected");
			player.gameMode.destroyBlock(ground);
			check(helper, !level.getBlockState(ground).isAir(), "player cannot break the map");
			level.destroyBlock(ground, true, player);
			level.setBlock(ground, Blocks.AIR.defaultBlockState(), 3);
			check(helper, !level.getBlockState(ground).isAir(), "skills cannot replace the map");
			// 토벌대가 놓은 블록은 부술 수 있다
			check(helper, Arena.canPlace(level, boss), "building on the floor");
			level.setBlock(boss, Blocks.STONE.defaultBlockState(), 3);
			check(helper, !Arena.isProtected(level, boss), "hunter block is not protected");
			level.explode(null, boss.getX() + 0.5, boss.getY() + 1.5, boss.getZ() + 0.5, 4F, Level.ExplosionInteraction.BLOCK);
			check(helper, level.getBlockState(boss).isAir(), "explosion breaks hunter blocks");
			check(helper, !level.getBlockState(ground).isAir(), "explosion leaves the map");
			BlockPos corner = Arena.origin(108);
			check(helper, Arena.canPlace(level, corner.offset(48, def.buildHeight(), 48)), "at the build limit");
			check(helper, !Arena.canPlace(level, corner.offset(48, def.buildHeight() + 1, 48)), "above the build limit");
			check(helper, !Arena.canPlace(level, corner.offset(-1, 14, 48)), "outside the map");
			check(helper, Arena.canPlace(level, helper.absolutePos(BlockPos.ZERO)), "other places are not affected");
			Arena.clear(server, 108, () -> { });
		}).thenSucceed();
	}

	/** 보스-진지 거리, 지붕 없음, 걸어서 이어지는 길 */
	@GameTest(maxTicks = 400)
	public void canyonLayoutIsValid(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		var level = helper.getLevel();
		ArenaDefinition def = ArenaDefinition.get(server, CANYON).orElseThrow();
		boolean[] placed = placeCanyon(helper, 109);
		BlockPos origin = Arena.origin(109);
		helper.startSequence().thenWaitUntil(() -> check(helper, placed[0], "placing")).thenExecute(() -> {
			for (BlockPos camp : def.camps()) {
				double distance = Math.sqrt(camp.distSqr(def.boss()));
				check(helper, distance >= 28, "camp " + camp + " is " + distance + " away");
			}
			int size = def.size().getX();
			int[][] top = new int[size][size];
			for (int x = 0; x < size; x++) {
				for (int z = 0; z < size; z++) {
					int y = def.size().getY() - 1;
					while (y >= 0 && level.getBlockState(origin.offset(x, y, z)).getCollisionShape(level, origin.offset(x, y, z)).isEmpty()) {
						y--;
					}
					top[x][z] = y;
					// 바닥에서 처음 만나는 빈칸 위로 다시 막히면 지붕이다
					if (Math.hypot(x - 48, z - 48) < 34 && y >= 0) {
						for (int below = y; below > def.floor() - 3; below--) {
							check(helper, !level.getBlockState(origin.offset(x, below, z)).getCollisionShape(level,
									origin.offset(x, below, z)).isEmpty(), "roof at " + x + "," + y + "," + z);
						}
					}
				}
			}
			check(helper, top[def.boss().getX()][def.boss().getZ()] == def.boss().getY() - 1, "boss stands on the ground");
			boolean[][] seen = new boolean[size][size];
			var queue = new java.util.ArrayDeque<int[]>();
			queue.add(new int[] {def.boss().getX(), def.boss().getZ()});
			seen[def.boss().getX()][def.boss().getZ()] = true;
			while (!queue.isEmpty()) {
				int[] at = queue.poll();
				for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
					int x = at[0] + d[0];
					int z = at[1] + d[1];
					if (x >= 0 && z >= 0 && x < size && z < size && !seen[x][z] && Math.abs(top[x][z] - top[at[0]][at[1]]) <= 1) {
						seen[x][z] = true;
						queue.add(new int[] {x, z});
					}
				}
			}
			for (BlockPos camp : def.camps()) {
				check(helper, seen[camp.getX()][camp.getZ() + 1], "no way to camp " + camp);
			}
			Arena.clear(server, 109, () -> { });
		}).thenSucceed();
	}

	/** 봉인 5초·결전 10초·붕괴 5초로 줄인 판 */
	private static final RaidSettings FAST = new RaidSettings(3, 5, 10, 5, 2, 0, 7, 5, 100, 100);

	/** 보스 1명(첫 번째)과 토벌대로 시작한다. */
	static List<ServerPlayer> startRaid(GameTestHelper helper, int hunters) {
		MinecraftServer server = helper.getLevel().getServer();
		Arena.testLevel = helper.getLevel();
		GameState state = raid(server);
		RaidState.get(server).setSettings(FAST);
		List<ServerPlayer> players = new java.util.ArrayList<>();
		for (int i = 0; i <= hunters; i++) {
			players.add(player(helper));
		}
		state.start();
		check(helper, BossRaid.start(server, players, players.getFirst().getUUID()), "raid starts");
		check(helper, RaidState.get(server).phase() == RaidPhase.PICK, "starts with the boss pick");
		return players;
	}

	/** 고르고 맵이 놓여 봉인 단계가 될 때까지 */
	static List<ServerPlayer> sealRaid(GameTestHelper helper, int hunters) {
		MinecraftServer server = helper.getLevel().getServer();
		List<ServerPlayer> players = startRaid(helper, hunters);
		check(helper, BossRaid.pickBoss(players.getFirst(), GIANT), "boss picks");
		Arena.finishJobs();
		check(helper, RaidState.get(server).phase() == RaidPhase.SEAL, "sealed, got " + RaidState.get(server).phase());
		return players;
	}

	static List<ServerPlayer> fightRaid(GameTestHelper helper, int hunters) {
		List<ServerPlayer> players = sealRaid(helper, hunters);
		players.stream().skip(1).forEach(BossRaid::ready);
		tickRaid(helper, 1);
		check(helper, RaidState.get(helper.getLevel().getServer()).phase() == RaidPhase.FIGHT, "fighting");
		return players;
	}

	static void tickRaid(GameTestHelper helper, int ticks) {
		for (int i = 0; i < ticks; i++) {
			BossRaid.tick(helper.getLevel().getServer());
		}
	}

	static void endRaid(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		com.mayhem.command.MayhemCommand.resetGame(server);
		Arena.finishJobs();
		RaidState.get(server).setSettings(RaidSettings.DEFAULT);
		lobby(server);
	}

	private static void die(ServerPlayer player) {
		ServerLivingEntityEvents.AFTER_DEATH.invoker().afterDeath(player, player.damageSources().fall());
	}

	private static List<String> names(List<ServerPlayer> players) {
		return players.stream().map(ServerPlayer::getPlainTextName).sorted().toList();
	}

	@GameTest
	public void needsTwoPlayers(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		Arena.testLevel = helper.getLevel();
		raid(server).start();
		check(helper, !BossRaid.start(server, List.of(player(helper)), null), "one player is not enough");
		check(helper, RaidState.get(server).phase() == RaidPhase.NONE, "nothing started");
		lobby(server);
		helper.succeed();
	}

	@GameTest
	public void pickTimeoutChoosesBoss(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		List<ServerPlayer> players = startRaid(helper, 1);
		RaidState raid = RaidState.get(server);
		check(helper, !BossRaid.pickBoss(players.get(1), GIANT), "a hunter cannot pick");
		check(helper, !BossRaid.pickBoss(players.getFirst(), com.mayhem.Mayhem.id("nobody")), "unknown boss");
		tickRaid(helper, 59);
		check(helper, raid.phase() == RaidPhase.PICK && raid.boss().isEmpty(), "still choosing");
		tickRaid(helper, 1);
		check(helper, raid.phase() == RaidPhase.BUILD && raid.boss().isPresent(), "timeout picks one");
		endRaid(helper);
		helper.succeed();
	}

	/** 봉인: 토벌대는 진지에 기본템·선택권·조각, 전원 준비면 바로 해제 */
	@GameTest
	public void allReadyEndsSealEarly(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		List<ServerPlayer> players = sealRaid(helper, 2);
		RaidState raid = RaidState.get(server);
		ServerPlayer hunter = players.get(1);
		BlockPos origin = Arena.origin(raid.slot());
		ArenaDefinition def = ArenaDefinition.get(server, CANYON).orElseThrow();
		check(helper, players.getFirst().blockPosition().closerThan(origin.offset(def.boss()), 1.5), "boss in the middle");
		check(helper, def.camps().stream().anyMatch(c -> hunter.blockPosition().closerThan(origin.offset(c), 5)), "hunter at a camp");
		check(helper, AugmentService.data(hunter).tokens() == 7 && AugmentService.data(hunter).fragments() == 5, "tokens and fragments");
		check(helper, AugmentService.data(players.getFirst()).tokens() == 0, "the boss gets no normal augments");
		check(helper, hunter.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(net.minecraft.world.item.Items.IRON_CHESTPLATE),
				"base kit is worn");
		check(helper, !RaidTeams.fighting(server), "no fighting yet");
		BossRaid.ready(players.getFirst());
		BossRaid.ready(hunter);
		tickRaid(helper, 1);
		check(helper, raid.phase() == RaidPhase.SEAL, "waits for the other hunter, not the boss");
		BossRaid.ready(players.get(2));
		tickRaid(helper, 1);
		check(helper, raid.phase() == RaidPhase.FIGHT && RaidTeams.fighting(server), "all hunters ready");
		check(helper, BrTeams.teammates(hunter, players.get(2)) && !BrTeams.teammates(hunter, players.getFirst()), "sides");
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void sealAndFightTimeOut(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		sealRaid(helper, 1);
		RaidState raid = RaidState.get(server);
		tickRaid(helper, 100);
		check(helper, raid.phase() == RaidPhase.FIGHT, "seal timeout, got " + raid.phase());
		tickRaid(helper, 200);
		check(helper, raid.phase() == RaidPhase.COLLAPSE, "fight timeout, got " + raid.phase());
		tickRaid(helper, 100);
		ArenaDefinition def = ArenaDefinition.get(server, CANYON).orElseThrow();
		BlockPos origin = Arena.origin(raid.slot());
		check(helper, helper.getLevel().getBlockState(origin.offset(48, def.floor() - 1, 10)).isAir(), "the rim is gone");
		check(helper, !helper.getLevel().getBlockState(origin.offset(def.boss()).below()).isAir(), "the middle stays");
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void bossDeathWinsForHunters(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		List<ServerPlayer> players = fightRaid(helper, 2);
		die(players.getFirst());
		tickRaid(helper, 1);
		GameState state = GameState.get(server);
		check(helper, state.phase() == com.mayhem.game.GamePhase.ENDED, "ended");
		check(helper, state.winners().stream().sorted().toList().equals(names(players.subList(1, 3))), "winners " + state.winners());
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void lastLifeLostWinsForBoss(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		List<ServerPlayer> players = fightRaid(helper, 2);
		GameState state = GameState.get(server);
		for (int i = 0; i < 3; i++) {
			die(players.get(1 + i % 2));
			tickRaid(helper, 1);
			check(helper, state.phase() == com.mayhem.game.GamePhase.RUNNING, "goes on after death " + (i + 1));
		}
		die(players.get(2));
		tickRaid(helper, 1);
		check(helper, state.phase() == com.mayhem.game.GamePhase.ENDED && state.winners().equals(names(players.subList(0, 1))),
				"boss wins, winners " + state.winners());
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void simultaneousDeathWinsForHunters(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		List<ServerPlayer> players = fightRaid(helper, 1);
		die(players.get(1));
		tickRaid(helper, 1);
		die(players.get(1));
		die(players.getFirst());
		tickRaid(helper, 1);
		check(helper, GameState.get(server).winners().equals(names(players.subList(1, 2))), "winners " + GameState.get(server).winners());
		endRaid(helper);
		helper.succeed();
	}

	/** 보스가 60초 넘게 나가 있으면 토벌대 승리, 그 전에 돌아오면 계속 */
	@GameTest
	public void bossLeavingEndsRaid(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		List<ServerPlayer> players = sealRaid(helper, 1);
		GameState state = GameState.get(server);
		ServerPlayer boss = players.getFirst();
		boss.connection.onDisconnect(new net.minecraft.network.DisconnectionDetails(net.minecraft.network.chat.Component.literal("test")));
		tickRaid(helper, 1000);
		check(helper, state.phase() == com.mayhem.game.GamePhase.RUNNING, "waits for the boss");
		ServerPlayer again = rejoin(helper, boss);
		tickRaid(helper, 1);
		check(helper, RaidTeams.boss(server).orElse(null) == again, "the boss is back");
		again.connection.onDisconnect(new net.minecraft.network.DisconnectionDetails(net.minecraft.network.chat.Component.literal("test")));
		tickRaid(helper, 1150);
		check(helper, state.phase() == com.mayhem.game.GamePhase.RUNNING, "the wait starts over");
		tickRaid(helper, 60);
		check(helper, state.phase() == com.mayhem.game.GamePhase.ENDED
				&& state.winners().equals(names(players.subList(1, 2))), "hunters win, winners " + state.winners());
		endRaid(helper);
		helper.succeed();
	}

	private static ServerPlayer rejoin(GameTestHelper helper, ServerPlayer old) {
		MinecraftServer server = helper.getLevel().getServer();
		var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(old.getGameProfile(), false);
		ServerPlayer player = new ServerPlayer(server, helper.getLevel(), old.getGameProfile(),
				net.minecraft.server.level.ClientInformation.createDefault());
		var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
		new io.netty.channel.embedded.EmbeddedChannel(new io.netty.channel.ChannelHandler[] {connection});
		server.getPlayerList().placeNewPlayer(connection, player, cookie);
		return player;
	}

	/** 판 도중 서버가 꺼졌다 켜지면 무효 */
	@GameTest
	public void savedRaidIsAbortedOnRestart(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		List<ServerPlayer> players = fightRaid(helper, 1);
		int slot = RaidState.get(server).slot();
		BossRaid.recover(server);
		check(helper, RaidState.get(server).phase() == RaidPhase.NONE, "raid is void");
		check(helper, GameState.get(server).phase() == com.mayhem.game.GamePhase.LOBBY, "back in the lobby");
		Arena.finishJobs();
		check(helper, helper.getLevel().getBlockState(Arena.origin(slot).offset(48, 9, 48)).isAir(), "map removed");
		for (ServerPlayer p : players) {
			check(helper, p.level() == server.overworld() && !p.blockPosition().closerThan(Arena.origin(slot).offset(48, 9, 48), 100),
					"sent home");
		}
		endRaid(helper);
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