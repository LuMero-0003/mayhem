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
import com.mayhem.network.BossInputPayload;
import com.mayhem.network.BossSkillPayload;
import com.mayhem.raid.Arena;
import com.mayhem.raid.ArenaDefinition;
import com.mayhem.raid.BossBody;
import com.mayhem.raid.BossGuard;
import com.mayhem.raid.BossInput;
import com.mayhem.raid.BossRaid;
import com.mayhem.raid.BossSkill;
import com.mayhem.raid.BossSkills;
import com.mayhem.raid.RaidPhase;
import com.mayhem.raid.RaidScaling;
import com.mayhem.raid.RaidScaling.Row;
import com.mayhem.raid.RaidSettings;
import com.mayhem.raid.RaidState;
import com.mayhem.raid.RaidTeams;
import com.mayhem.raid.Telegraph;
import com.mayhem.raid.Telegraphs;
import com.mayhem.raid.boss.SiegeGiant;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;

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

	/** 배틀로얄 풀 321개 중 야생 요소·전제가 있거나 보스전에서 쓸모없는 106개를 뺀 215개 */
	@GameTest
	public void raidPoolHas222Augments(GameTestHelper helper) {
		List<AugmentDefinition> br = AugmentRegistry.lookup(helper.getLevel().getServer()).listElements()
				.filter(h -> h.key().identifier().getNamespace().equals("mayhem") && !h.key().identifier().equals(AugmentService.NO_AUGMENT))
				.map(h -> h.value()).filter(d -> d.mode().allows(true)).toList();
		long raid = br.stream().filter(AugmentDefinition::bossRaid).count();
		check(helper, br.size() == 328 && raid == 222, "battle royale " + br.size() + ", raid " + raid);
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
				.withSeen(java.util.Set.of(com.mayhem.Mayhem.id("ore_god"), com.mayhem.Mayhem.id("long_reach"), com.mayhem.Mayhem.id("sturdy_heart"))));
		check(helper, AugmentService.graveyardPool(player).equals(List.of(com.mayhem.Mayhem.id("sturdy_heart"))),
				"graveyard " + AugmentService.graveyardPool(player));
		lobby(server);
		helper.succeed();
	}

	private static boolean checkAllowed(GameTestHelper helper, MinecraftServer server, Identifier id) {
		AugmentDefinition def = AugmentRegistry.get(server, id).orElseThrow();
		check(helper, def.bossRaid() && def.mode().allows(true), id + " must not appear in a raid");
		return def.mode() == AugmentDefinition.Mode.BATTLE_ROYALE;
	}

	/** 파성거인에게만 쓸모없는 증강은 이 보스와 싸울 때만 빠진다. 다른 보스전에는 나온다 */
	@GameTest
	public void giantLeavesOutAugmentsUselessAgainstIt(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		MinecraftServer server = helper.getLevel().getServer();
		List<Identifier> out = com.mayhem.raid.BossRegistry.get(server, GIANT).orElseThrow().immunity().excludedAugments();
		for (String name : List.of("reflect_veil", "poison_flask", "lethal_wound", "armor_shred", "cleave")) {
			check(helper, out.contains(com.mayhem.Mayhem.id(name)), name + " is listed");
		}
		for (Identifier id : out) {
			check(helper, AugmentRegistry.get(server, id).orElseThrow().bossRaid(), id + " stays in the raid pool for other bosses");
		}
		check(helper, players.getFirst().getArmorValue() == 5, "armor " + players.getFirst().getArmorValue());
		ServerPlayer hunter = players.get(1);
		java.util.Set<Identifier> seen = new java.util.HashSet<>(out);
		seen.add(com.mayhem.Mayhem.id("sturdy_heart"));
		hunter.setAttached(ModAttachments.PLAYER_AUGMENTS, AugmentService.data(hunter).withSeen(seen));
		check(helper, AugmentService.graveyardPool(hunter).equals(List.of(com.mayhem.Mayhem.id("sturdy_heart"))),
				"graveyard " + AugmentService.graveyardPool(hunter));
		for (AugmentTier tier : List.of(AugmentTier.IRON, AugmentTier.GOLD, AugmentTier.DIAMOND)) {
			hunter.setAttached(ModAttachments.PLAYER_AUGMENTS, PlayerAugmentData.EMPTY);
			for (Identifier id : AugmentService.grantRandom(hunter, Optional.of(tier), 40)) {
				check(helper, !out.contains(id), id + " drawn against the giant");
			}
		}
		endRaid(helper);
		helper.succeed();
	}

	/** 숨겨진 조건을 채워도 보스전에서 뺀 증강은 열리지 않는다 */
	@GameTest
	public void excludedEmeraldNeverUnlocks(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		GameState state = raid(server);
		ServerPlayer player = player(helper);
		state.start();
		com.mayhem.augment.EmeraldUnlocks.tick(player);
		player.awardStat(com.mayhem.augment.UnlockStats.FALL_TO_ONE, 1);
		com.mayhem.augment.EmeraldUnlocks.tick(player);
		check(helper, com.mayhem.augment.EmeraldUnlocks.progress(player).unlocked().isEmpty(), "nothing unlocked");
		lobby(server);
		helper.succeed();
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
		return placeArena(helper, CANYON, slot);
	}

	static boolean[] placeArena(GameTestHelper helper, Identifier arena, int slot) {
		boolean[] result = new boolean[2];
		Arena.testLevel = helper.getLevel();
		// 앞선 실행이 도중에 실패했으면 다시 쓰는 테스트 월드에 남은 블록이 맵으로 보호된다
		Arena.clear(helper.getLevel().getServer(), slot);
		Arena.place(helper.getLevel().getServer(), arena, slot, ok -> {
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

	/** 놓는 도중에 지우면(대기실 복귀) 블록도 보호도 남지 않는다 */
	@GameTest(maxTicks = 400)
	public void clearedWhilePlacingLeavesNothing(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		ArenaDefinition def = ArenaDefinition.get(server, CANYON).orElseThrow();
		boolean[] placed = placeCanyon(helper, 105);
		BlockPos ground = Arena.origin(105).offset(def.boss()).below();
		Arena.clear(server, 105);
		Arena.finishJobs();
		check(helper, helper.getLevel().getBlockState(ground).isAir(), "blocks are gone");
		check(helper, !Arena.isProtected(helper.getLevel(), ground), "nothing is protected");
		check(helper, !placed[0], "a cancelled map is not reported");
		helper.succeed();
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
			check(helper, def.buildHeight() - def.floor() == 8, "towers up to 8 above the floor");
			// 얇은 장식도 부술 수 없지만, 그 자리에 놓은 블록은 부술 수 있다
			BlockPos decor = null;
			for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(95, 20, 95))) {
				var state = level.getBlockState(pos);
				if (!state.isAir() && !Arena.isProtected(level, pos)) {
					decor = pos.immutable();
					break;
				}
			}
			check(helper, decor != null, "the canyon has thin decoration");
			player.gameMode.destroyBlock(decor);
			check(helper, !level.getBlockState(decor).isAir(), "player cannot break decoration");
			level.setBlock(decor, Blocks.STONE.defaultBlockState(), 3);
			player.gameMode.destroyBlock(decor);
			check(helper, level.getBlockState(decor).isAir(), "a block placed there can be broken");
			// 스킬로 세우는 블록도 높이 제한을 지킨다
			BlockPos limit = corner.offset(48, def.buildHeight(), 48);
			player.snapTo(limit.getX() + 0.5, limit.getY(), limit.getZ() + 0.5, 0, 0);
			com.mayhem.build.Builder.instantFort(new com.mayhem.skill.Skill.Context(player, 1, null, 0));
			com.mayhem.build.Builder.portableCover(new com.mayhem.skill.Skill.Context(player, 1, null, 0));
			player.setShiftKeyDown(true);
			player.getAttribute(com.mayhem.augment.ModAttributes.PILLAR).setBaseValue(1);
			var stones = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE, 8);
			level.setBlock(limit, Blocks.STONE.defaultBlockState(), 3);
			com.mayhem.build.Builder.afterPlace(new net.minecraft.world.item.context.BlockPlaceContext(player,
					net.minecraft.world.InteractionHand.MAIN_HAND, stones, new net.minecraft.world.phys.BlockHitResult(
							Vec3.atBottomCenterOf(limit), net.minecraft.core.Direction.UP, limit.below(), false)), stones);
			int atLimit = 0;
			for (BlockPos pos : BlockPos.betweenClosed(limit.offset(-5, 0, -5), limit.offset(5, 5, 5))) {
				boolean built = !level.getBlockState(pos).isAir() && !Arena.isProtected(level, pos);
				atLimit += built && pos.getY() == limit.getY() ? 1 : 0;
				check(helper, !built || pos.getY() <= limit.getY(), "built above the limit at " + pos.subtract(corner));
			}
			check(helper, atLimit > 3, "still builds up to the limit, " + atLimit);
			level.setBlock(limit, Blocks.AIR.defaultBlockState(), 3);
			var bucket = (net.minecraft.world.item.BucketItem) net.minecraft.world.item.Items.WATER_BUCKET;
			check(helper, !bucket.emptyContents(player, level, limit.above(), null) && level.getBlockState(limit.above()).isAir(),
					"no water above the limit");
			check(helper, bucket.emptyContents(player, level, limit, null), "water at the limit");
			level.setBlock(limit, Blocks.AIR.defaultBlockState(), 3);
			// 보이지 않는 벽과 천장: 가장자리와 하늘로 나갈 수 없다
			for (int i = 0; i < 360; i++) {
				double angle = Math.toRadians(i);
				int x = (int) Math.round(48 + Math.cos(angle) * 46);
				int z = (int) Math.round(48 + Math.sin(angle) * 46);
				for (int y = 0; y < def.size().getY(); y++) {
					BlockPos wall = corner.offset(x, y, z);
					check(helper, !level.getBlockState(wall).getCollisionShape(level, wall).isEmpty() && Arena.isProtected(level, wall),
							"gap in the wall at " + x + " " + y + " " + z);
				}
			}
			for (int x = 4; x < 92; x++) {
				for (int z = 4; z < 92; z++) {
					BlockPos roof = corner.offset(x, def.size().getY() - 1, z);
					check(helper, Math.hypot(x - 48, z - 48) > 46 || !level.getBlockState(roof).getCollisionShape(level, roof).isEmpty(),
							"gap in the ceiling at " + x + " " + z);
				}
			}
			check(helper, Math.abs(Arena.ground(level, corner.offset(48, 10, 48)).y - (corner.getY() + def.boss().getY())) < 0.01,
					"the ground is not the ceiling");
			check(helper, Arena.canPlace(level, helper.absolutePos(BlockPos.ZERO)), "other places are not affected");
			Arena.clear(server, 108, () -> { });
		}).thenSucceed();
	}

	/** 보스-진지 거리, 지붕 없음, 걸어서 이어지는 길 */
	@GameTest(maxTicks = 400)
	public void canyonLayoutIsValid(GameTestHelper helper) {
		layoutIsValid(helper, CANYON, 109);
	}

	static void layoutIsValid(GameTestHelper helper, Identifier arena, int slot) {
		MinecraftServer server = helper.getLevel().getServer();
		var level = helper.getLevel();
		ArenaDefinition def = ArenaDefinition.get(server, arena).orElseThrow();
		boolean[] placed = placeArena(helper, arena, slot);
		BlockPos origin = Arena.origin(slot);
		helper.startSequence().thenWaitUntil(() -> check(helper, placed[0], "placing")).thenExecute(() -> {
			// 보스 공격이 닿지 않는 높이에는 설 곳이 없다
			for (BlockPos pos : BlockPos.betweenClosed(origin.offset(0, def.floor() + (int) Telegraph.ABOVE, 0),
					origin.offset(def.size()).offset(-1, -2, -1))) {
				double away = Math.hypot(pos.getX() - origin.getX() - def.boss().getX(), pos.getZ() - origin.getZ() - def.boss().getZ());
				boolean stand = away < def.radius() && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
						&& level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty();
				check(helper, !stand, "out of reach at " + pos.subtract(origin));
			}
			for (BlockPos camp : def.camps()) {
				double distance = Math.sqrt(camp.distSqr(def.boss()));
				check(helper, distance >= 28, "camp " + camp + " is " + distance + " away");
			}
			int size = def.size().getX();
			int[][] top = new int[size][size];
			for (int x = 0; x < size; x++) {
				for (int z = 0; z < size; z++) {
					int y = def.size().getY() - 1;
					while (y >= 0 && (level.getBlockState(origin.offset(x, y, z)).is(Blocks.BARRIER) || level.getBlockState(origin.offset(x, y, z)).getCollisionShape(level, origin.offset(x, y, z)).isEmpty())) {
						y--;
					}
					top[x][z] = y;
					// 바닥에서 처음 만나는 빈칸 위로 다시 막히면 지붕이다
					if (Math.hypot(x - def.boss().getX(), z - def.boss().getZ()) < def.radius() - 11 && y >= 0) {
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
			Arena.clear(server, slot, () -> { });
		}).thenSucceed();
	}

	/** 봉인 5초·결전 10초·붕괴 5초로 줄인 판 */
	private static final RaidSettings FAST = new RaidSettings(3, 5, 10, 5, 2, 0, 7, 5, 100, 100);

	/** 보스 1명(첫 번째)과 토벌대로 시작한다. */
	static List<ServerPlayer> startRaid(GameTestHelper helper, int hunters) {
		List<ServerPlayer> players = rollRaid(helper, hunters, true);
		com.mayhem.raid.RaidTestAccess.skipRoll(helper.getLevel().getServer());
		check(helper, RaidState.get(helper.getLevel().getServer()).phase() == RaidPhase.PICK, "then the boss picks");
		return players;
	}

	/** 보스를 정하는 룰렛부터. chosen이면 첫 사람이 정해진 보스, 아니면 무작위 */
	private static List<ServerPlayer> rollRaid(GameTestHelper helper, int hunters, boolean chosen) {
		MinecraftServer server = helper.getLevel().getServer();
		Arena.testLevel = helper.getLevel();
		com.mayhem.raid.RaidTestAccess.jobs(false);
		GameState state = raid(server);
		RaidState.get(server).setSettings(FAST);
		List<ServerPlayer> players = new java.util.ArrayList<>();
		for (int i = 0; i <= hunters; i++) {
			players.add(player(helper));
		}
		state.start();
		players.forEach(AugmentService::resetIfNewGame);
		check(helper, BossRaid.start(server, players, chosen ? players.getFirst().getUUID() : null), "raid starts");
		return players;
	}

	/** 고르고 맵이 놓여 봉인 단계가 될 때까지 */
	static List<ServerPlayer> sealRaid(GameTestHelper helper, int hunters) {
		return sealRaid(helper, hunters, GIANT);
	}

	static List<ServerPlayer> sealRaid(GameTestHelper helper, int hunters, Identifier boss) {
		MinecraftServer server = helper.getLevel().getServer();
		List<ServerPlayer> players = startRaid(helper, hunters);
		check(helper, BossRaid.pickBoss(players.getFirst(), boss), "boss picks");
		Arena.finishJobs();
		check(helper, RaidState.get(server).phase() == RaidPhase.SEAL, "sealed, got " + RaidState.get(server).phase());
		return players;
	}

	static List<ServerPlayer> fightRaid(GameTestHelper helper, int hunters) {
		return fightRaid(helper, hunters, GIANT);
	}

	static List<ServerPlayer> fightRaid(GameTestHelper helper, int hunters, Identifier boss) {
		List<ServerPlayer> players = sealRaid(helper, hunters, boss);
		players.stream().skip(1).forEach(BossRaid::ready);
		// 체력은 표준 제한시간(15분)의 것으로, 진행은 시험용 짧은 시간으로
		RaidState state = RaidState.get(helper.getLevel().getServer());
		RaidSettings fast = state.settings();
		state.setSettings(new RaidSettings(fast.pickSeconds(), fast.sealSeconds(), 900, fast.collapseSeconds(), fast.lives(),
				fast.respawnSeconds(), fast.startTokens(), fast.startFragments(), fast.healthPercent(), fast.damagePercent()));
		tickRaid(helper, 1);
		state.setSettings(fast);
		check(helper, RaidState.get(helper.getLevel().getServer()).phase() == RaidPhase.FIGHT, "fighting");
		// 컷씬은 따로 확인한다
		com.mayhem.raid.RaidTestAccess.skipCutscene(players.getFirst());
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

	/** 룰렛: 결과가 나오기 전에는 누가 보스인지 어디에도 보이지 않는다. 정해 둔 보스면 돌리지 않고 바로 */
	@GameTest
	public void rouletteDecidesTheBoss(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		RaidState raid = RaidState.get(server);
		for (boolean chosen : new boolean[] {false, true}) {
			List<ServerPlayer> players = rollRaid(helper, 2, chosen);
			var roll = BossRaid.roll();
			check(helper, raid.phase() == RaidPhase.ROLL && roll != null && roll.spin() != chosen, "rolling " + roll);
			check(helper, roll.names().stream().sorted().toList().equals(names(players)) && roll.boss().equals(raid.name(raid.bossId().orElseThrow())),
					"everyone is on the wheel " + roll);
			check(helper, !chosen || roll.boss().equals(players.getFirst().getPlainTextName()), "the chosen boss");
			ServerPlayer boss = RaidTeams.boss(server).orElseThrow();
			for (ServerPlayer player : players) {
				var view = com.mayhem.raid.RaidNetworking.view(player);
				check(helper, view.boss().player().isEmpty() && view.me().role() == com.mayhem.network.RaidStatePayload.Role.WATCHER
						&& com.mayhem.game.PartyStatus.view(server, player).members().isEmpty(), "still a secret " + view);
			}
			check(helper, !BossRaid.pickBoss(boss, GIANT), "too early to pick");
			tickRaid(helper, (chosen ? 0 : BossRaid.ROLL_SPIN_TICKS) + BossRaid.ROLL_SHOW_TICKS - 1);
			check(helper, raid.phase() == RaidPhase.ROLL, "until the name was shown");
			tickRaid(helper, 1);
			var view = com.mayhem.raid.RaidNetworking.view(boss);
			check(helper, raid.phase() == RaidPhase.PICK && BossRaid.roll() == null && view.boss().player().equals(boss.getPlainTextName())
					&& !view.me().offered().isEmpty(), "then the boss picks " + view);
			endRaid(helper);
		}
		helper.succeed();
	}

	/** 개발용 /mayhem bot boss: 보스가 된 테스트 봇은 정해 둔 보스를 고른다 */
	@GameTest
	public void botsPickTheBossSetForThem(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		var source = server.createCommandSourceStack();
		RaidState raid = RaidState.get(server);
		for (String boss : new String[] {"siege_giant", "ender_dragon", "siege_giant"}) {
			ServerPlayer hunter = rollRaid(helper, 1, true).get(1);
			server.getCommands().performPrefixedCommand(source, "mayhem bot add RaidBot");
			server.getCommands().performPrefixedCommand(source, "mayhem bot boss nobody");
			server.getCommands().performPrefixedCommand(source, "mayhem bot boss " + boss);
			ServerPlayer bot = server.getPlayerList().getPlayerByName("RaidBot");
			check(helper, BossRaid.start(server, List.of(bot, hunter), bot.getUUID()), "started");
			com.mayhem.command.TestBots.pickBoss(server);
			check(helper, raid.boss().isEmpty(), "not before the choice");
			tickRaid(helper, BossRaid.ROLL_SHOW_TICKS);
			com.mayhem.command.TestBots.pickBoss(server);
			check(helper, raid.boss().equals(java.util.Optional.of(com.mayhem.Mayhem.id(boss))), "the bot picks " + boss + ", " + raid.boss());
			endRaid(helper);
			server.getCommands().performPrefixedCommand(source, "mayhem bot remove RaidBot");
		}
		server.getCommands().performPrefixedCommand(source, "mayhem bot boss random");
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

	/** 마지막 일격: 보스는 사라지지 않고 그 자리에서 무너진 채 남고, 처치와 사망은 기록된다. 원래 월드로 돌아갈 때 온전한 몸이 된다 */
	@GameTest
	public void slainBossFallsInPlace(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = players.getFirst();
		vulnerable(boss);
		Vec3 at = boss.position();
		boss.kill(boss.level());
		check(helper, !boss.isDeadOrDying() && boss.hasAttached(BossBody.BOSS), "the body stays");
		tickRaid(helper, 1);
		check(helper, GameState.get(server).phase() == com.mayhem.game.GamePhase.ENDED && boss.getAttachedOrElse(BossBody.STAGE, 0) == 0,
				"ended at once without phase shifts");
		check(helper, action(boss).startsWith("death"), "falls, got " + action(boss));
		check(helper, GameState.get(server).stats().get(boss.getUUID().toString()).deaths() == 1, "one death counted");
		check(helper, !ServerLivingEntityEvents.ALLOW_DAMAGE.invoker().allowDamage(boss, boss.damageSources().magic(), 5), "nothing hurts it now");
		tickRaid(helper, 200);
		check(helper, boss.hasAttached(BossBody.BOSS) && boss.position().closerThan(at, 0.5), "still there while the scene and the result show");
		tickRaid(helper, 200);
		check(helper, !boss.hasAttached(BossBody.BOSS) && boss.getHealth() == boss.getMaxHealth(), "a whole player again");
		endRaid(helper);
		helper.succeed();
	}

	/** 봉인이 풀리는 컷씬 동안: 누구도 다치지 않고 보스는 움직이거나 공격하지 못한다 */
	@GameTest
	public void unsealSceneProtectsEveryone(GameTestHelper helper) {
		List<ServerPlayer> players = sealRaid(helper, 1);
		ServerPlayer boss = players.getFirst();
		BossRaid.ready(players.get(1));
		tickRaid(helper, 1);
		check(helper, RaidState.get(helper.getLevel().getServer()).phase() == RaidPhase.FIGHT, "fighting");
		for (int ticks : new int[] {0, 72}) {
			tickRaid(helper, ticks);
			press(boss, 1, 0, 8);
			check(helper, !Telegraphs.casting(boss) && rooted(boss), "the boss waits, after " + ticks);
			for (ServerPlayer player : players) {
				check(helper, !ServerLivingEntityEvents.ALLOW_DAMAGE.invoker().allowDamage(player, player.damageSources().magic(), 5),
						"unhurt after " + ticks);
			}
		}
		tickRaid(helper, 3);
		press(boss, 1, 0, 8);
		check(helper, Telegraphs.casting(boss), "then the fight begins");
		check(helper, ServerLivingEntityEvents.ALLOW_DAMAGE.invoker().allowDamage(players.get(1), boss.damageSources().magic(), 5), "and hurts");
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void lastLifeLostWinsForBoss(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		List<ServerPlayer> players = fightRaid(helper, 2);
		GameState state = GameState.get(server);
		for (int i = 0; i < 5; i++) {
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
		for (int i = 0; i < 3; i++) {
			die(players.get(1));
			tickRaid(helper, 1);
		}
		check(helper, RaidState.get(server).lives(players.get(1).getUUID()) == 1, "on the last life");
		die(players.get(1));
		die(players.getFirst());
		tickRaid(helper, 1);
		check(helper, GameState.get(server).winners().equals(names(players.subList(1, 2))), "winners " + GameState.get(server).winners());
		endRaid(helper);
		helper.succeed();
	}

	/** 봉인이 시작될 때 나가 있던 토벌자도 돌아오면 시작 보상과 기본템을 한 번 받는다 */
	@GameTest
	public void hunterAwayAtSealGetsStart(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		List<ServerPlayer> players = startRaid(helper, 2);
		ServerPlayer away = players.get(2);
		var left = new net.minecraft.network.DisconnectionDetails(net.minecraft.network.chat.Component.literal("test"));
		away.connection.onDisconnect(left);
		check(helper, BossRaid.pickBoss(players.getFirst(), GIANT), "boss picks");
		Arena.finishJobs();
		int tokens = AugmentService.data(players.get(1)).tokens();
		for (int i = 0; i < 2; i++) {
			away = rejoin(helper, away);
			var data = AugmentService.data(away);
			// 이 테스트의 재접속은 저장 데이터를 읽지 않는다: 두 번째에 아무것도 없으면 다시 주지 않은 것
			check(helper, data.tokens() == (i == 0 ? tokens : 0) && data.fragments() == (i == 0 ? 5 : 0),
					"join " + i + " tokens " + data.tokens() + " fragments " + data.fragments());
			check(helper, away.getInventory().countItem(net.minecraft.world.item.Items.BOW) == 1 - i, "kit once, join " + i);
			away.connection.onDisconnect(left);
		}
		endRaid(helper);
		helper.succeed();
	}

	/** 예고는 맞는 높이의 모든 바닥에 그려진다: 8칸 탑 위와 탑 아래 처마 밑까지 */
	@GameTest
	public void telegraphFindsEverySurface(GameTestHelper helper) {
		BlockPos base = helper.absolutePos(new BlockPos(3, 1, 3));
		// 판정이 아래 5칸까지 닿으므로 밑의 빈 곳을 메운다
		for (int y = -7; y < 0; y++) {
			helper.getLevel().setBlock(base.above(y), Blocks.STONE.defaultBlockState(), 3);
			helper.getLevel().setBlock(base.east().above(y), Blocks.STONE.defaultBlockState(), 3);
		}
		for (int y = 0; y < 12; y++) {
			helper.getLevel().setBlock(base.above(y), (y < 8 ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 3);
			helper.getLevel().setBlock(base.east().above(y), (y == 0 || y == 6 ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 3);
		}
		Telegraph circle = new Telegraph(Telegraph.Shape.CIRCLE, Vec3.atBottomCenterOf(base.above()), 0, 5, 0, 10, Telegraph.Kind.DAMAGE);
		var tower = circle.surfaces(helper.getLevel(), base.getX(), base.getZ());
		check(helper, tower.equals(List.of(base.above(7))), "tower " + tower);
		var eaves = circle.surfaces(helper.getLevel(), base.getX() + 1, base.getZ());
		check(helper, eaves.equals(List.of(base.east().above(6), base.east())), "eaves " + eaves);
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

	private static void leave(ServerPlayer player) {
		player.connection.onDisconnect(new net.minecraft.network.DisconnectionDetails(net.minecraft.network.chat.Component.literal("test")));
	}

	/** 접속 끊김 탈락을 껐어도 토벌대가 모두 60초 넘게 나가 있으면 보스 승리. 한 명이라도 있으면 계속 */
	@GameTest
	public void allHuntersLeavingEndsRaid(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		lobby(server);
		GameState state = GameState.get(server);
		var before = state.battleRoyaleSettings();
		state.setBattleRoyaleSettings(before.withOptions(new com.mayhem.game.BrOptions(10, false, false, false, 0, 0, 1, 0, true)));
		List<ServerPlayer> players = sealRaid(helper, 2);
		RaidState.get(server).setSettings(RaidSettings.DEFAULT);
		leave(players.get(1));
		tickRaid(helper, 1300);
		check(helper, state.phase() == com.mayhem.game.GamePhase.RUNNING, "one hunter is still here");
		leave(players.get(2));
		tickRaid(helper, 1100);
		check(helper, state.phase() == com.mayhem.game.GamePhase.RUNNING, "waits for the hunters");
		tickRaid(helper, 200);
		check(helper, state.phase() == com.mayhem.game.GamePhase.ENDED
				&& state.winners().equals(names(players.subList(0, 1))), "the boss wins, winners " + state.winners());
		endRaid(helper);
		state.setBattleRoyaleSettings(before);
		helper.succeed();
	}

	/** 봉인이 시작될 때 나가 있던 보스: 돌아오면 봉인 자세와 시작 컷씬. 다시 나갔다 와도 자세는 있고 컷씬은 한 번 */
	@GameTest
	public void bossAwayAtSealIsSealedOnReturn(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		List<ServerPlayer> players = startRaid(helper, 1);
		ServerPlayer boss = players.getFirst();
		check(helper, BossRaid.pickBoss(boss, GIANT), "boss picks");
		leave(boss);
		Arena.finishJobs();
		check(helper, RaidState.get(server).phase() == RaidPhase.SEAL && com.mayhem.raid.RaidTestAccess.cutscene() == null, "sealed without a boss");
		for (int i = 0; i < 2; i++) {
			boss = rejoin(helper, boss);
			tickRaid(helper, 1);
			check(helper, action(boss).startsWith("sealed"), "sealed on return " + i + ", got " + action(boss));
			check(helper, (com.mayhem.raid.RaidTestAccess.cutscene() == com.mayhem.raid.RaidCutscenes.Kind.INTRO) == (i == 0), "intro once, return " + i);
			com.mayhem.raid.RaidTestAccess.skipCutscene(boss);
			leave(boss);
		}
		endRaid(helper);
		helper.succeed();
	}

	/** 판 기록 한 줄: 이긴 쪽, 인원, 결전 시간, 보스의 남은 체력, 토벌자마다 직업·피해·남은 목숨 */
	@GameTest
	public void logsTheRaidInOneLine(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		List<ServerPlayer> players = fightRaid(helper, 2);
		tickRaid(helper, 100);
		ServerPlayer boss = players.getFirst();
		boss.setHealth(boss.getMaxHealth() / 2);
		tickRaid(helper, 1);
		com.mayhem.raid.RaidTestAccess.skipCutscene(boss);
		GameState.get(server).updateStats(players.get(1).getUUID(), "Digger", s -> s.addDealt(1234, "w|minecraft:bow").addDeath());
		String line = com.mayhem.raid.RaidTestAccess.logLine(server, false);
		String health = Math.round(boss.getMaxHealth() / 2) + "/" + Math.round(boss.getMaxHealth());
		check(helper, line.startsWith("winner=boss boss=mayhem:siege_giant hunters=2 end=fight fight=5s phase=2 health=" + health), "line " + line);
		check(helper, line.contains("job=none lives=3 damage=1234 deaths=1 support=0"), "hunter in line " + line);
		// 붕괴에 들어가면 결전 시간에 이어서 센다
		tickRaid(helper, 100 + 40);
		line = com.mayhem.raid.RaidTestAccess.logLine(server, true);
		check(helper, line.startsWith("winner=hunters") && line.contains("end=collapse fight=1"), "collapse line " + line);
		endRaid(helper);
		helper.succeed();
	}

	static ServerPlayer rejoin(GameTestHelper helper, ServerPlayer old) {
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
		players.forEach(p -> p.mainSupportingBlockPos = java.util.Optional.of(p.blockPosition().below()));
		BossRaid.recover(server);
		check(helper, RaidState.get(server).phase() == RaidPhase.NONE, "raid is void");
		check(helper, GameState.get(server).phase() == com.mayhem.game.GamePhase.LOBBY, "back in the lobby");
		Arena.finishJobs();
		check(helper, helper.getLevel().getBlockState(Arena.origin(slot).offset(48, 9, 48)).isAir(), "map removed");
		for (ServerPlayer p : players) {
			check(helper, p.level() == server.overworld() && !p.blockPosition().closerThan(Arena.origin(slot).offset(48, 9, 48), 100),
					"sent home");
			// 밟던 블록의 좌표가 남으면 다음 tick에 원래 월드의 그 자리(먼 곳)를 만들며 서버가 0.5초쯤 멈춘다
			check(helper, p.mainSupportingBlockPos.isEmpty(), "forgets the arena floor, " + p.mainSupportingBlockPos);
		}
		endRaid(helper);
		helper.succeed();
	}

	// ---- 보스의 몸 ----

	static void vulnerable(ServerPlayer player) {
		player.getAbilities().invulnerable = false;
		player.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
	}

	/** 결전 중인 보스를 체력 3100으로. 부위·출처별 배율을 그대로 볼 수 있게 방어력은 0으로 맞춘다 */
	static ServerPlayer plainBoss(GameTestHelper helper, List<ServerPlayer> players) {
		ServerPlayer boss = players.getFirst();
		vulnerable(boss);
		BossBody.apply(boss, com.mayhem.raid.BossRegistry.get(helper.getLevel().getServer(), GIANT).orElseThrow(), new Row(3100, 0));
		var armor = boss.getAttribute(Attributes.ARMOR);
		armor.setBaseValue(armor.getBaseValue() - boss.getAttributeValue(Attributes.ARMOR));
		return boss;
	}

	private static boolean hit(ServerPlayer boss, ServerPlayer hunter, float amount) {
		return boss.hurtServer(boss.level(), hunter.damageSources().indirectMagic(hunter, hunter), amount);
	}

	@GameTest
	public void scalingTable(GameTestHelper helper) {
		check(helper, RaidScaling.row(1).equals(new Row(3000, 0F)), "1");
		check(helper, RaidScaling.row(4).equals(new Row(11900, 0.15F, 1, 40)), "4");
		check(helper, RaidScaling.row(8).equals(new Row(23100, 0.32F, 3, 60)), "8");
		check(helper, RaidScaling.row(10).equals(new Row(28700, 0.35F, 3, 60)), "10 = 23100 + 2 x 2800");
		helper.succeed();
	}

	@GameTest
	public void bossBodyAppliesAndRemoves(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 4);
		ServerPlayer boss = players.getFirst();
		check(helper, boss.getMaxHealth() == 11900F && boss.getHealth() == 11900F, "health " + boss.getHealth() + "/" + boss.getMaxHealth());
		check(helper, Math.abs(boss.getScale() - 6.4F) < 0.001F, "scale " + boss.getScale());
		check(helper, boss.getInventory().isEmpty(), "no items");
		check(helper, GIANT.equals(boss.getAttached(BossBody.BOSS)) && !BossGuard.isBoss(players.get(1)), "marked");
		BossBody.remove(boss);
		check(helper, boss.getMaxHealth() == 20F && boss.getHealth() == 20F && boss.getScale() == 1F, "back to normal");
		endRaid(helper);
		helper.succeed();
	}

	/** 66%·33%에서 한 번씩만 강해지고 그때마다 토벌대가 선택권을 받는다 */
	@GameTest
	public void stageDoesNotGoBack(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 4);
		ServerPlayer boss = players.getFirst();
		int tokens = AugmentService.data(players.get(1)).tokens();
		check(helper, BossBody.stage(boss) == 0, "starts at 0");
		boss.setHealth(7140);
		tickRaid(helper, 1);
		check(helper, BossBody.stage(boss) == 1, "60% is stage 1");
		boss.setHealth(9520);
		tickRaid(helper, 1);
		check(helper, BossBody.stage(boss) == 1, "healing does not go back");
		boss.setHealth(3570);
		tickRaid(helper, 2);
		check(helper, BossBody.stage(boss) == 2, "30% is stage 2");
		check(helper, AugmentService.data(players.get(1)).tokens() == tokens + 2, "one token per stage");
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void nextGameIsClean(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 2);
		ServerPlayer boss = players.getFirst();
		endRaid(helper);
		check(helper, boss.getMaxHealth() == 20F && boss.getScale() == 1F && !BossGuard.isBoss(boss), "normal player again");
		helper.succeed();
	}

	/** 나갔다 돌아온 보스는 몸과 남은 체력이 그대로 */
	@GameTest
	public void bossKeepsHealthAfterRejoin(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 4);
		ServerPlayer boss = players.getFirst();
		boss.setHealth(6000);
		tickRaid(helper, 1);
		boss.connection.onDisconnect(new net.minecraft.network.DisconnectionDetails(net.minecraft.network.chat.Component.literal("test")));
		tickRaid(helper, 5);
		ServerPlayer again = rejoin(helper, boss);
		tickRaid(helper, 1);
		check(helper, again.getMaxHealth() == 11900F && again.getHealth() == 6000F, "health " + again.getHealth() + "/" + again.getMaxHealth());
		check(helper, BossBody.stage(again) == 1, "stage stays");
		endRaid(helper);
		helper.succeed();
	}

	// ---- 보스 보호 ----

	@GameTest
	public void eachAttackerHasOwnInvulnerability(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 8);
		ServerPlayer boss = plainBoss(helper, players);
		players.stream().skip(1).forEach(hunter -> hit(boss, hunter, 10));
		check(helper, boss.getHealth() == 3020F, "8 hunters x 10, health " + boss.getHealth());
		hit(boss, players.get(1), 10);
		check(helper, boss.getHealth() == 3020F, "the same hunter again is ignored, health " + boss.getHealth());
		tickRaid(helper, 21);
		hit(boss, players.get(1), 10);
		check(helper, boss.getHealth() == 3010F, "and lands later, health " + boss.getHealth());
		endRaid(helper);
		helper.succeed();
	}

	/** 인원이 늘어도 한 사람의 피해는 줄지 않는다 */
	@GameTest
	public void hunterCountKeepsDamage(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 2);
		ServerPlayer boss = players.getFirst();
		vulnerable(boss);
		hit(boss, players.get(1), 100);
		check(helper, Math.abs(boss.getHealth() - 6200F) < 0.01F, "6300 - 100, health " + boss.getHealth());
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void controlIsReducedThenImmune(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = plainBoss(helper, players);
		var slowness = net.minecraft.world.effect.MobEffects.SLOWNESS;
		java.util.function.IntSupplier slow = () -> {
			boss.removeEffect(slowness);
			boss.addEffect(new net.minecraft.world.effect.MobEffectInstance(slowness, 100, 4), players.get(1));
			return boss.hasEffect(slowness) ? boss.getEffect(slowness).getDuration() : 0;
		};
		check(helper, slow.getAsInt() == 30, "100 -> 30");
		check(helper, boss.getEffect(slowness).getAmplifier() == 1, "V -> II, got " + boss.getEffect(slowness).getAmplifier());
		tickRaid(helper, 130);
		check(helper, slow.getAsInt() == 0, "immune 100 ticks after it ended");
		tickRaid(helper, 61);
		check(helper, slow.getAsInt() == 30, "again after 161 ticks");
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void stunIgnoresResistance(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = plainBoss(helper, players);
		BossGuard.stun(boss, 60);
		tickRaid(helper, 59);
		check(helper, BossGuard.stunned(boss) && boss.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0, "stunned and rooted");
		tickRaid(helper, 1);
		check(helper, !BossGuard.stunned(boss) && boss.getAttributeValue(Attributes.MOVEMENT_SPEED) > 0, "over after 60 ticks");
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void bossIsNotKnockedBack(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = plainBoss(helper, players);
		ServerPlayer hunter = players.get(1);
		boss.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
		boss.push(1, 1, 1);
		check(helper, boss.getDeltaMovement().equals(net.minecraft.world.phys.Vec3.ZERO), "pushed " + boss.getDeltaMovement());
		// 해일·지진처럼 속도를 직접 넣는 스킬
		boss.setDeltaMovement(new net.minecraft.world.phys.Vec3(1.4, 0.6, 0));
		check(helper, boss.getDeltaMovement().equals(net.minecraft.world.phys.Vec3.ZERO), "swept away " + boss.getDeltaMovement());
		BossGuard.move(() -> boss.setDeltaMovement(new net.minecraft.world.phys.Vec3(1, 0, 0)));
		check(helper, boss.getDeltaMovement().x == 1, "its own skills still move it");
		boss.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
		check(helper, boss.getDeltaMovement().equals(net.minecraft.world.phys.Vec3.ZERO), "and it can be stopped");
		hunter.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
		hunter.push(1, 1, 1);
		check(helper, hunter.getDeltaMovement().x == 1, "hunters still are");
		var packet = new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(boss);
		check(helper, BossGuard.blocksMotion(boss, packet) && !BossGuard.blocksMotion(hunter, packet), "pull packets are dropped");
		BossGuard.move(() -> check(helper, !BossGuard.blocksMotion(boss, packet), "except from the boss's own skills"));
		endRaid(helper);
		helper.succeed();
	}

	private static boolean rooted(ServerPlayer boss) {
		return boss.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0 && boss.getAttributeValue(Attributes.JUMP_STRENGTH) == 0;
	}

	/** 봉인 중에는 걷지도 뛰지도 돌아보지도 못한다 */
	@GameTest
	public void sealedBossCannotMove(GameTestHelper helper) {
		List<ServerPlayer> players = sealRaid(helper, 1);
		ServerPlayer boss = players.getFirst();
		check(helper, rooted(boss), "rooted at once");
		tickRaid(helper, 20);
		check(helper, rooted(boss) && boss.getAttached(BossBody.ACTION).holdsFacing(boss.level().getGameTime() + 1000), "rooted and facing one way");
		BossRaid.ready(players.get(1));
		tickRaid(helper, 76);
		check(helper, !rooted(boss), "free after the seal");
		endRaid(helper);
		helper.succeed();
	}

	/** 공격은 예고부터 휘두르기가 끝날 때까지 제자리. 끝나면 다음 공격 전에 걸을 틈이 있다. */
	@GameTest
	public void attacksRootTheBoss(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		aimAt(boss, 0, 5, true);
		tickRaid(helper, 1);
		aimAt(boss, 0, 5, false);
		check(helper, rooted(boss), "rooted at once");
		tickRaid(helper, 21);
		check(helper, !Telegraphs.casting(boss) && rooted(boss), "still following through");
		tickRaid(helper, 6);
		check(helper, !rooted(boss), "free before the next punch");
		press(boss, 1, 0, 8);
		tickRaid(helper, 20);
		check(helper, rooted(boss), "rooted while the ground rises");
		tickRaid(helper, 10);
		check(helper, !rooted(boss), "free again");
		press(boss, 2, 0, 8);
		tickRaid(helper, 20);
		check(helper, rooted(boss), "rooted while throwing");
		tickRaid(helper, 10);
		check(helper, !rooted(boss), "free after the throw");
		endRaid(helper);
		helper.succeed();
	}

	/** 파성거인: 독·물 감옥·익사 면역, 물 기술의 피해는 받는다 */
	@GameTest
	public void giantIgnoresPoisonBleedingAndDrowning(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = plainBoss(helper, players);
		ServerPlayer hunter = players.get(1);
		boss.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 100), hunter);
		check(helper, !com.mayhem.combat.WaterPrison.apply(boss, 100, 2, hunter), "no water prison");
		boss.addEffect(new net.minecraft.world.effect.MobEffectInstance(com.mayhem.combat.Bleed.BLEEDING, 100), hunter);
		check(helper, boss.getActiveEffects().isEmpty(), "no poison or bleeding, got " + boss.getActiveEffects());
		boss.hurtServer(boss.level(), boss.damageSources().drown(), 10);
		check(helper, boss.getHealth() == 3100F, "no drowning, health " + boss.getHealth());
		com.mayhem.combat.AugmentDamage.deal(hunter, boss, boss.damageSources().drown(), 10, false);
		check(helper, boss.getHealth() < 3100F, "a tidal wave still hurts");
		hunter.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 100));
		check(helper, hunter.hasEffect(net.minecraft.world.effect.MobEffects.POISON), "hunters are not immune");
		endRaid(helper);
		helper.succeed();
	}

	/** 약점: 얼어붙음·냉기 스킬 피해 2배 */
	@GameTest
	public void giantIsWeakToCold(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = plainBoss(helper, players);
		ServerPlayer hunter = players.get(1);
		boss.hurtServer(boss.level(), boss.damageSources().freeze(), 10);
		check(helper, boss.getHealth() == 3040F, "freezing 10 -> x3 debuff x2 cold, health " + boss.getHealth());
		for (String cold : List.of("blizzard", "frost_zone")) {
			boss.setHealth(3100F);
			com.mayhem.combat.AugmentDamage.dealOverTimeAs(cold, hunter, boss, hunter.damageSources().indirectMagic(hunter, hunter), 10);
			check(helper, boss.getHealth() == 3080F, cold + " 10 -> 20, health " + boss.getHealth());
		}
		boss.setHealth(3100F);
		com.mayhem.combat.AugmentDamage.dealOverTimeAs("meteor", hunter, boss, hunter.damageSources().indirectMagic(hunter, hunter), 10);
		check(helper, boss.getHealth() == 3090F, "others stay, health " + boss.getHealth());
		endRaid(helper);
		helper.succeed();
	}

	/** 남쪽(+z)을 보고 가만히 선 거인. 모델 1픽셀 = 0.125칸 */
	private static ServerPlayer standingGiant(GameTestHelper helper, List<ServerPlayer> players, int stage) {
		ServerPlayer boss = plainBoss(helper, players);
		boss.removeAttached(BossBody.ACTION);
		boss.setAttached(BossBody.STAGE, stage);
		boss.setYRot(0);
		boss.setYHeadRot(0);
		boss.setYBodyRot(0);
		return boss;
	}

	/** 전투맵에서는 손에 든 것과 관계없이 그 블록에 맞는 철 도구로 캔다. 맵 블록은 캐지지 않는다 */
	@GameTest(maxTicks = 400)
	public void arenaMiningUsesIronTools(GameTestHelper helper) {
		var level = helper.getLevel();
		ArenaDefinition def = ArenaDefinition.get(level.getServer(), CANYON).orElseThrow();
		boolean[] placed = placeCanyon(helper, 111);
		BlockPos boss = Arena.origin(111).offset(def.boss());
		helper.startSequence().thenWaitUntil(() -> check(helper, placed[0], "placing")).thenExecute(() -> {
			ServerPlayer player = player(helper);
			player.setOnGround(true);
			var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
			var stone = Blocks.COBBLESTONE.defaultBlockState();
			float bare = stone.getDestroyProgress(player, level, boss);
			check(helper, Math.abs(bare - 1F / 2 / 100) < 1.0E-5F && !player.hasCorrectToolForDrops(stone), "outside the arena as usual, " + bare);
			player.setPos(Vec3.atBottomCenterOf(boss));
			record Case(net.minecraft.world.level.block.Block block, net.minecraft.world.item.Item tool) {
			}
			for (Case c : List.of(new Case(Blocks.COBBLESTONE, net.minecraft.world.item.Items.IRON_PICKAXE),
					new Case(Blocks.OAK_PLANKS, net.minecraft.world.item.Items.IRON_AXE),
					new Case(Blocks.DIRT, net.minecraft.world.item.Items.IRON_SHOVEL),
					new Case(Blocks.HAY_BLOCK, net.minecraft.world.item.Items.IRON_HOE),
					new Case(Blocks.OAK_LEAVES, net.minecraft.world.item.Items.SHEARS),
					new Case(Blocks.COBWEB, net.minecraft.world.item.Items.IRON_SWORD))) {
				var state = c.block().defaultBlockState();
				level.setBlock(boss, state, 3);
				float speed = new net.minecraft.world.item.ItemStack(c.tool()).getDestroySpeed(state);
				float expected = speed / state.getDestroySpeed(level, boss) / 30;
				for (var held : List.of(net.minecraft.world.item.Items.AIR, net.minecraft.world.item.Items.IRON_SWORD,
						net.minecraft.world.item.Items.STICK)) {
					player.setItemInHand(hand, new net.minecraft.world.item.ItemStack(held));
					float progress = state.getDestroyProgress(player, level, boss);
					check(helper, speed > 1 && Math.abs(progress - expected) < 1.0E-5F, c.block() + " with " + held + ": " + progress + ", not " + expected);
					check(helper, player.hasCorrectToolForDrops(state), c.block() + " drops with " + held);
				}
			}
			check(helper, !player.hasCorrectToolForDrops(Blocks.OBSIDIAN.defaultBlockState()), "iron does not mine obsidian");
			player.setItemInHand(hand, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE));
			level.setBlock(boss, stone, 3);
			check(helper, Math.abs(stone.getDestroyProgress(player, level, boss) - 8F / 2 / 30) < 1.0E-5F, "a better tool keeps its speed");
			player.setItemInHand(hand, net.minecraft.world.item.ItemStack.EMPTY);
			player.gameMode.destroyBlock(boss);
			check(helper, level.getBlockState(boss).isAir(), "broken");
			BlockPos ground = boss.below();
			check(helper, level.getBlockState(ground).getDestroyProgress(player, level, ground) == 0, "the map does not even crack");
			player.gameMode.destroyBlock(ground);
			check(helper, !level.getBlockState(ground).isAir(), "the map stays");
			player.discard();
			Arena.clear(level.getServer(), 111);
		}).thenSucceed();
	}

	private static net.minecraft.world.item.ItemStack staff(String name) {
		return new net.minecraft.world.item.ItemStack(
				net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(com.mayhem.Mayhem.id(name)));
	}

	/** ticks 동안 모았다가 놓는다. 나간 것이 없으면 null */
	private static net.minecraft.world.entity.projectile.Projectile cast(ServerPlayer hunter, String name, int ticks) {
		var staff = staff(name);
		hunter.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, staff);
		staff.releaseUsing(hunter.level(), hunter, staff.getUseDuration(hunter) - ticks);
		return hunter.level().getEntitiesOfClass(net.minecraft.world.entity.projectile.Projectile.class,
				hunter.getBoundingBox().inflate(4), p -> p.getOwner() == hunter && p.isAlive()).stream().findFirst().orElse(null);
	}

	/** 마법 미사일: 떨어지지 않고 곧게 20칸까지. 거의 모으지 않으면 나가지 않는다 */
	@GameTest
	public void staffMissileFliesStraightForTwentyBlocks(GameTestHelper helper) {
		ServerPlayer hunter = player(helper);
		hunter.setPos(hunter.getX() + 0.5, 300, hunter.getZ() + 0.5);
		hunter.setXRot(0);
		hunter.setYRot(0);
		for (String name : List.of("elemental_staff", "chrono_staff")) {
			check(helper, cast(hunter, name, 1) == null, name + " needs a charge");
			var missile = cast(hunter, name, 20);
			check(helper, missile != null, name + " shoots");
			Vec3 from = missile.position();
			Vec3 last = from;
			for (int i = 0; i < 60 && missile.isAlive(); i++) {
				missile.tick();
				last = missile.position();
				check(helper, Math.abs(last.y - from.y) < 1.0E-3, "no gravity, at " + last);
			}
			check(helper, !missile.isAlive() && Math.abs(last.distanceTo(from) - 20) < 0.01, name + " went " + last.distanceTo(from));
		}
		check(helper, staff("elemental_staff").has(com.mayhem.item.ModItems.BOUND) && !staff("elemental_staff").isDamageableItem(), "bound, never breaks");
		hunter.discard();
		helper.succeed();
	}

	/** 피해 8: 스킬 피해 증가를 받고, 보스에게는 맞은 부위 배율만(투사체 감소 없음). 덜 모으면 약하다. 활 증강은 붙지 않는다 */
	@GameTest
	public void staffMissileHurtsTheBossByPart(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer hunter = players.get(1);
		ServerPlayer boss = standingGiant(helper, players, 0);
		String[] logged = new String[1];
		com.mayhem.combat.DamageCredit.CREDITED.register(credit -> {
			if (credit.attacker() == hunter) {
				logged[0] = com.mayhem.game.GameResults.logKey(credit);
			}
		});
		record Case(String name, Vec3 from, Vec3 at, int charge, double bonus, double lost) {
		}
		Vec3 front = new Vec3(0, 7, 12);
		for (Case c : List.of(
				new Case("chest", front, new Vec3(0, 7, 0), 20, 0, 8),
				new Case("back", new Vec3(0, 7, -12), new Vec3(0, 7, 0), 20, 0, 10.4),
				new Case("skill damage", front, new Vec3(0, 7, 0), 20, 0.1, 8.8),
				new Case("half charge", front, new Vec3(0, 7, 0), 10, 0, 3.33))) {
			aim(hunter, boss, c.from(), c.at());
			hunter.getAttribute(com.mayhem.augment.ModAttributes.AUGMENT_DAMAGE).setBaseValue(c.bonus());
			hunter.getAttribute(com.mayhem.combat.Archery.SPLIT).setBaseValue(1);
			tickRaid(helper, 20);
			boss.setHealth(3100F);
			var missile = cast(hunter, "elemental_staff", c.charge());
			check(helper, missile != null, "shot");
			check(helper, com.mayhem.combat.MagicMissileTestAccess.strike((com.mayhem.combat.MagicMissile) missile, boss), c.name() + " reaches the boss");
			float lost = 3100F - boss.getHealth();
			check(helper, Math.abs(lost - c.lost()) < 0.02, c.name() + " lost " + lost + ", not " + c.lost());
			check(helper, hunter.level().getEntitiesOfClass(net.minecraft.world.entity.projectile.Projectile.class,
					hunter.getBoundingBox().inflate(4), p -> p.getOwner() == hunter && p.isAlive()).isEmpty(), "one missile only");
		}
		// 피해 로그에는 무기로 남는다
		check(helper, "w|mayhem:elemental_staff".equals(logged[0]), "logged as " + logged[0]);
		endRaid(helper);
		helper.succeed();
	}

	/** 시간의 메아리: 지팡이 적중이 1초 뒤 60%로 한 번만 되풀이된다 */
	@GameTest
	public void staffHitsEchoForTheChronomancer(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer hunter = players.get(1);
		ServerPlayer boss = standingGiant(helper, players, 0);
		var server = helper.getLevel().getServer();
		hunter.getAttribute(com.mayhem.augment.ModAttributes.TIME_ECHO).setBaseValue(0.6);
		aim(hunter, boss, new Vec3(0, 7, 12), new Vec3(0, 7, 0));
		boss.setHealth(3100F);
		var missile = cast(hunter, "chrono_staff", 20);
		check(helper, com.mayhem.combat.MagicMissileTestAccess.strike((com.mayhem.combat.MagicMissile) missile, boss), "reaches the boss");
		check(helper, Math.abs(3092F - boss.getHealth()) < 0.02, "the hit itself, health " + boss.getHealth());
		com.mayhem.combat.MagicMissileTestAccess.echo(server, 19);
		check(helper, Math.abs(3092F - boss.getHealth()) < 0.02, "not yet, health " + boss.getHealth());
		com.mayhem.combat.MagicMissileTestAccess.echo(server, 20);
		check(helper, Math.abs(3087.2F - boss.getHealth()) < 0.02, "60% more, health " + boss.getHealth());
		com.mayhem.combat.MagicMissileTestAccess.echo(server, 100);
		check(helper, Math.abs(3087.2F - boss.getHealth()) < 0.02, "only once, health " + boss.getHealth());
		endRaid(helper);
		helper.succeed();
	}

	/** at = 보스 발밑 기준. 눈이 from에 오도록 서서 at을 본다 */
	private static void aim(ServerPlayer hunter, ServerPlayer boss, Vec3 from, Vec3 at) {
		Vec3 eye = boss.position().add(from);
		hunter.setPos(eye.x, eye.y - hunter.getEyeHeight(), eye.z);
		hunter.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, boss.position().add(at));
		hunter.getAttribute(com.mayhem.augment.ModAttributes.CRIT_CHANCE).setBaseValue(0);
		hunter.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
				new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK));
	}

	/** 10의 피해로 잃은 체력 */
	private static float lost(GameTestHelper helper, ServerPlayer boss, net.minecraft.world.damagesource.DamageSource source) {
		tickRaid(helper, 20);
		boss.setHealth(3100F);
		boss.hurtServer(boss.level(), source, 10);
		return Math.round((3100F - boss.getHealth()) * 100) / 100F;
	}

	/** 근접은 조준한 부위: 머리 1.2, 등 1.3, 다리 0.8, 팔 0.6, 몸통 앞 1, 드러난 핵 1.5 */
	@GameTest
	public void meleeDependsOnThePart(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer hunter = players.get(1);
		record Case(String name, int stage, Vec3 from, Vec3 at, float lost) {
		}
		Vec3 front = new Vec3(0, 6, 8);
		Vec3 behind = new Vec3(0, 6, -8);
		for (Case c : List.of(
				new Case("head", 0, new Vec3(0, 9, 8), new Vec3(0, 9.2, 1.9), 12F),
				new Case("chest", 0, front, new Vec3(0, 6.2, 1), 10F),
				new Case("core", 2, front, new Vec3(0, 6.2, 1), 15F),
				new Case("back", 0, behind, new Vec3(0, 7, 0), 13F),
				new Case("rump from the ground", 0, new Vec3(0, 1.62, -3), new Vec3(0, 3.8, -0.8), 13F),
				new Case("side", 0, new Vec3(-8, 7.6, 0.2), new Vec3(0, 7.6, 0.2), 6F),
				new Case("leg", 0, new Vec3(1.5, 1.62, 5), new Vec3(1.6, 1.62, 0), 8F),
				new Case("arm", 0, new Vec3(3.4, 4.5, 6), new Vec3(3.4, 4.5, 0), 6F),
				new Case("sky", 0, front, new Vec3(0, 40, 9), 10F))) {
			ServerPlayer boss = standingGiant(helper, players, c.stage());
			tickRaid(helper, 1);
			boss.removeAttached(BossBody.ACTION);
			boss.setAttached(BossBody.STAGE, c.stage());
			aim(hunter, boss, c.from(), c.at());
			float lost = lost(helper, boss, hunter.damageSources().playerAttack(hunter));
			check(helper, lost == c.lost(), c.name() + ": 10 -> " + c.lost() + ", got " + lost);
		}
		endRaid(helper);
		helper.succeed();
	}

	/** 보스전 전용 보정: 소환수·맨손·출혈은 줄고 액티브 스킬은 3배. 다른 피해는 그대로 */
	@GameTest
	public void raidBalanceScalesDamageBySource(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = standingGiant(helper, players, 0);
		ServerPlayer hunter = players.get(1);
		aim(hunter, boss, new Vec3(0, 6, 8), new Vec3(0, 6.2, 1));
		check(helper, lost(helper, boss, hunter.damageSources().playerAttack(hunter)) == 10F, "a weapon as it is");
		hunter.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
		float fist = lost(helper, boss, hunter.damageSources().playerAttack(hunter));
		check(helper, fist == 8F, "bare hands, got " + fist);

		var wolf = net.minecraft.world.entity.EntityTypes.WOLF.create(boss.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		wolf.setPos(boss.position().add(3, 0, 0));
		float wild = lost(helper, boss, boss.damageSources().mobAttack(wolf));
		wolf.tame(hunter);
		float pet = lost(helper, boss, boss.damageSources().mobAttack(wolf));
		check(helper, wild == 10F && pet == 3.5F, "wild wolf " + wild + ", tamed wolf " + pet);

		var magic = hunter.damageSources().indirectMagic(hunter, hunter);
		float before = augment(boss, hunter, magic, "shockwave");
		AugmentService.giveAugment(hunter, com.mayhem.Mayhem.id("shockwave"), 1);
		float active = augment(boss, hunter, magic, "shockwave");
		float passive = augment(boss, hunter, magic, "static_charge");
		float twin = augment(boss, hunter, hunter.damageSources().playerAttack(hunter), "twin_fists");
		float cerberus = augment(boss, hunter, boss.damageSources().mobAttack(wolf), "hades");
		check(helper, before == 10F && active == 30F && passive == 10F, "not owned " + before + ", active " + active + ", passive " + passive);
		float slam = augment(boss, hunter, magic, "body_slam");
		check(helper, slam == 15F, "body slam is not a full active, got " + slam);
		check(helper, twin == 8F && cerberus == 3.5F, "off hand fist " + twin + ", cerberus " + cerberus);

		boss.setHealth(3100F);
		com.mayhem.combat.Bleed.BLEEDING.value().applyEffectTick(boss.level(), boss, 0);
		check(helper, boss.getHealth() == 3098F, "half a bleed tick, health " + boss.getHealth());
		endRaid(helper);
		helper.succeed();
	}

	private static float augment(ServerPlayer boss, ServerPlayer hunter, net.minecraft.world.damagesource.DamageSource source, String label) {
		boss.setHealth(3100F);
		com.mayhem.combat.AugmentDamage.dealAs(label, hunter, boss, source, 10, false);
		return Math.round((3100F - boss.getHealth()) * 100) / 100F;
	}

	/** 같이 쏜 추가 화살은 무적 시간에 막히지 않는 대신 10%. 순서와 관계없다 */
	@GameTest
	public void extraArrowsAllCount(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = standingGiant(helper, players, 0);
		ServerPlayer hunter = players.get(1);
		aim(hunter, boss, new Vec3(0, 6, 8), new Vec3(0, 6.2, 1));
		var arrows = new java.util.ArrayList<net.minecraft.world.entity.projectile.arrow.Arrow>();
		for (int i = 0; i < 3; i++) {
			var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(boss.level(), hunter,
					new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
			arrow.setPos(boss.position().add(0, 7, 1.95));
			arrow.setDeltaMovement(0, 0, -2);
			if (i != 1) {
				arrow.addTag("mayhem_extra_arrow");
			}
			arrows.add(arrow);
		}
		tickRaid(helper, 20);
		boss.setHealth(3100F);
		arrows.forEach(arrow -> boss.hurtServer(boss.level(), hunter.damageSources().arrow(arrow, hunter), 10));
		check(helper, Math.abs(3100F - boss.getHealth() - 6F) < 0.01F, "(10 + 2 x 1) / 2 in the chest, lost " + (3100F - boss.getHealth()));
		endRaid(helper);
		helper.succeed();
	}

	/** 다중 발사·분열로 생긴 화살에만 표시가 붙는다 */
	@GameTest
	public void volleyMarksTheExtraArrows(GameTestHelper helper) {
		ServerPlayer hunter = fightRaid(helper, 1).get(1);
		hunter.getAttribute(com.mayhem.combat.Archery.SPLIT).setBaseValue(1);
		var bow = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOW);
		var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(hunter.level(), hunter,
				new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), bow);
		arrow.setPos(hunter.getEyePosition().add(0, 3, 0));
		arrow.setDeltaMovement(0, 0, 2);
		com.mayhem.combat.Archery.onShot(hunter, arrow);
		var extra = hunter.level().getEntitiesOfClass(net.minecraft.world.entity.projectile.arrow.Arrow.class, hunter.getBoundingBox().inflate(8));
		check(helper, extra.size() == 1 && extra.getFirst().entityTags().contains("mayhem_extra_arrow")
				&& !arrow.entityTags().contains("mayhem_extra_arrow"), "one marked copy, got " + extra);
		extra.forEach(net.minecraft.world.entity.Entity::discard);
		endRaid(helper);
		helper.succeed();
	}

	/** 엘프의 활은 보스전에서만 힘 II */
	@GameTest
	public void elfBowIsWeakerInTheRaid(GameTestHelper helper) {
		ServerPlayer hunter = fightRaid(helper, 1).get(1);
		var id = com.mayhem.Mayhem.id("elf_bow");
		AugmentService.giveAugment(hunter, id, 1);
		check(helper, power(hunter) == 2, "power in the raid " + power(hunter));
		endRaid(helper);
		ServerPlayer other = player(helper);
		AugmentService.resetIfNewGame(other);
		AugmentService.giveAugment(other, id, 1);
		check(helper, power(other) == 5, "power elsewhere " + power(other));
		helper.succeed();
	}

	private static int power(ServerPlayer player) {
		var power = player.level().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
				.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.POWER);
		for (var stack : player.getInventory()) {
			if (stack.is(com.mayhem.item.ModItems.ELF_BOW)) {
				return stack.getEnchantments().getLevel(power);
			}
		}
		return -1;
	}

	/** 체력표는 제한시간 15분 기준, 제한시간에 비례한다 */
	@GameTest
	public void healthFollowsTheTimeLimit(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		// 설정으로 만들 수 있는 가장 큰 체력(16명, 1시간, 200%)도 한도에 걸리지 않는다
		float largest = RaidScaling.row(16).health() * RaidScaling.timeScale(3600) * 2;
		check(helper, Attributes.MAX_HEALTH.value().sanitizeValue(largest) == largest, "largest health " + largest);
		for (int seconds : new int[] {900, 450, 1800}) {
			List<ServerPlayer> players = sealRaid(helper, 2);
			RaidState.get(server).setSettings(new RaidSettings(3, 5, seconds, 5, 2, 0, 7, 5, 100, 100));
			players.stream().skip(1).forEach(BossRaid::ready);
			tickRaid(helper, 1);
			float expected = RaidScaling.row(2).health() * seconds / 900F;
			check(helper, players.getFirst().getMaxHealth() == expected,
					seconds + " s: expected " + expected + ", got " + players.getFirst().getMaxHealth());
			endRaid(helper);
		}
		helper.succeed();
	}

	/** 화살은 맞은 부위의 배율에 더해 약점(등·드러난 핵)이 아니면 절반. 부위를 못 찾아도 절반이고, 범위 스킬은 그대로 */
	@GameTest
	public void arrowsHurtOnlyTheWeakPoints(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer hunter = players.get(1);
		record Case(String name, int stage, Vec3 at, Vec3 way, float lost) {
		}
		Vec3 north = new Vec3(0, 0, -2);
		for (Case c : List.of(
				new Case("back", 0, new Vec3(0, 7, -1.95), new Vec3(0, 0, 2), 13F),
				new Case("core", 2, new Vec3(0, 6.2, 1.95), north, 15F),
				new Case("covered core", 0, new Vec3(0, 6.2, 1.95), north, 5F),
				new Case("chest", 0, new Vec3(0, 7, 1.95), north, 5F),
				new Case("head", 0, new Vec3(0, 9.2, 3), north, 6F),
				new Case("leg", 0, new Vec3(1.6, 1.62, 3), north, 4F),
				new Case("arm", 0, new Vec3(3.4, 4.5, 3), north, 3F),
				new Case("no part", 0, new Vec3(0, 30, 0), new Vec3(0, 2, 0), 5F))) {
			ServerPlayer boss = standingGiant(helper, players, c.stage());
			tickRaid(helper, 1);
			boss.removeAttached(BossBody.ACTION);
			boss.setAttached(BossBody.STAGE, c.stage());
			aim(hunter, boss, new Vec3(0, 6, 8), new Vec3(0, 7, 0));
			var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(boss.level(), hunter,
					new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
			arrow.setPos(boss.position().add(c.at()));
			arrow.setDeltaMovement(c.way());
			float lost = lost(helper, boss, hunter.damageSources().arrow(arrow, hunter));
			check(helper, lost == c.lost(), "arrow, " + c.name() + ": 10 -> " + c.lost() + ", got " + lost);
		}
		ServerPlayer boss = standingGiant(helper, players, 0);
		float magic = lost(helper, boss, hunter.damageSources().indirectMagic(hunter, hunter));
		check(helper, magic == 10F, "magic, got " + magic);
		endRaid(helper);
		helper.succeed();
	}

	/** 팔은 플레이어 히트박스 밖에 있어도 화살에 맞는다. 몸 옆 빈 곳은 지나간다 */
	@GameTest
	public void arrowsHitTheArms(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = standingGiant(helper, players, 0);
		ServerPlayer hunter = players.get(1);
		var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(boss.level(), hunter,
				new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
		for (double x : new double[] {3.4, 7}) {
			Vec3 from = boss.position().add(x, 4.5, 6);
			Vec3 to = from.add(0, 0, -12);
			arrow.setPos(from);
			var hit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(boss.level(), arrow, from, to,
					new net.minecraft.world.phys.AABB(from, to).inflate(1), e -> e == boss);
			check(helper, (hit != null) == (x < 5), "arrow at x " + x + ": " + hit);
		}
		endRaid(helper);
		helper.succeed();
	}

	/** 앞으로 뻗은 공성추는 몸에서 멀어도 때릴 수 있다(서버의 사거리 검사) */
	@GameTest
	public void reachCountsFromTheArm(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = standingGiant(helper, players, 0);
		ServerPlayer hunter = players.get(1);
		hunter.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
		aim(hunter, boss, new Vec3(-2, 5, 10.5), new Vec3(-2, 5, 0));
		boss.setHealth(3100F);
		hunter.connection.handleAttack(new net.minecraft.network.protocol.game.ServerboundAttackPacket(boss.getId()));
		check(helper, boss.getHealth() == 3100F, "too far from a standing giant");
		boss.setAttached(BossBody.ACTION, new com.mayhem.raid.BossAction("giant_charge", 18, 100, boss.level().getGameTime() - 20, 0));
		hunter.connection.handleAttack(new net.minecraft.network.protocol.game.ServerboundAttackPacket(boss.getId()));
		check(helper, boss.getHealth() < 3100F, "the ram is in reach");
		endRaid(helper);
		helper.succeed();
	}

	/** 물살과 낚싯줄은 보스 자신의 화면에서 움직이므로 따로 막는다 */
	@GameTest
	public void waterAndHooksDoNotMoveTheBoss(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = plainBoss(helper, players);
		ServerPlayer hunter = players.get(1);
		check(helper, !boss.isPushedByFluid() && hunter.isPushedByFluid(), "currents");
		var hook = new net.minecraft.world.entity.projectile.FishingHook(hunter, hunter.level(), 0, 0);
		for (ServerPlayer player : List.of(boss, hunter)) {
			player.setDeltaMovement(Vec3.ZERO);
			hook.setPos(player.position().add(3, 0, 0));
			((com.mayhem.mixin.FishingHookPullAccessor) hook).mayhem$pullEntity(player);
			check(helper, player.getDeltaMovement().equals(Vec3.ZERO) == (player == boss), "hook moved " + player.getDeltaMovement());
		}
		hook.discard();
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void ratioDamageIsCapped(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = plainBoss(helper, players);
		var bleeding = com.mayhem.combat.Bleed.BLEEDING.value();
		bleeding.applyEffectTick(boss.level(), boss, 0);
		check(helper, boss.getHealth() < 3100F && boss.getHealth() >= 3069F, "one bleed tick, health " + boss.getHealth());
		BossBody.apply(boss, com.mayhem.raid.BossRegistry.get(helper.getLevel().getServer(), GIANT).orElseThrow(), new Row(200, 0));
		bleeding.applyEffectTick(boss.level(), boss, 0);
		check(helper, boss.getHealth() < 200F && boss.getHealth() >= 198F, "1% of 200, health " + boss.getHealth());
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void sealedBossTakesNothing(GameTestHelper helper) {
		List<ServerPlayer> players = sealRaid(helper, 1);
		ServerPlayer boss = plainBoss(helper, players);
		hit(boss, players.get(1), 10);
		boss.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 100), players.get(1));
		check(helper, boss.getHealth() == 3100F && boss.getActiveEffects().isEmpty(), "health " + boss.getHealth());
		endRaid(helper);
		helper.succeed();
	}

	/** 시간 감속은 40% 둔화, 시간정지는 1초 기절로 바뀌고 20초 동안 다시 걸리지 않는다. 덫도 군중 제어다. */
	@GameTest
	public void timeZonesAndTrapsAreControl(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = plainBoss(helper, players);
		double speed = boss.getAttributeValue(Attributes.MOVEMENT_SPEED);
		BossGuard.inTimeZone(boss, false);
		tickRaid(helper, 1);
		check(helper, Math.abs(boss.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed * 0.6) < 1e-6, "40% slower");
		tickRaid(helper, 2);
		check(helper, boss.getAttributeValue(Attributes.MOVEMENT_SPEED) == speed, "back outside the zone");
		BossGuard.inTimeZone(boss, true);
		tickRaid(helper, 19);
		check(helper, BossGuard.stunned(boss), "one second");
		BossGuard.inTimeZone(boss, true);
		tickRaid(helper, 1);
		check(helper, !BossGuard.stunned(boss), "a lasting zone does not keep the boss stunned");
		tickRaid(helper, 399);
		BossGuard.inTimeZone(boss, true);
		check(helper, !BossGuard.stunned(boss), "several hunters cannot chain it");
		tickRaid(helper, 1);
		BossGuard.inTimeZone(boss, true);
		check(helper, BossGuard.stunned(boss), "again after 20 seconds");
		tickRaid(helper, 21);
		var trap = com.mayhem.Mayhem.id("trap");
		com.mayhem.combat.TimedModifiers.apply(boss, Attributes.MOVEMENT_SPEED, trap, -1,
				net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, 60);
		check(helper, Math.abs(boss.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed * 0.7) < 1e-6, "a trap only slows");
		boss.getAttribute(Attributes.MOVEMENT_SPEED).removeModifier(trap);
		endRaid(helper);
		helper.succeed();
	}

	// ---- 예고 ----

	private static Telegraph shape(Telegraph.Shape shape, float yaw, float length, float width) {
		return new Telegraph(shape, Vec3.ZERO, yaw, length, width, 10, Telegraph.Kind.DAMAGE);
	}

	@GameTest
	public void telegraphShapes(GameTestHelper helper) {
		Telegraph circle = shape(Telegraph.Shape.CIRCLE, 0, 4, 0);
		check(helper, circle.contains(new Vec3(0, 0, 3.9)) && !circle.contains(new Vec3(0, 0, 4.1)), "circle");
		check(helper, circle.contains(new Vec3(0, 12, 0)) && !circle.contains(new Vec3(0, 13, 0)) && circle.contains(new Vec3(0, -5, 0)) && !circle.contains(new Vec3(0, -6, 0)),
				"a tall column");
		Telegraph ring = shape(Telegraph.Shape.RING, 0, 6, 3);
		check(helper, !ring.contains(new Vec3(2, 0, 0)) && ring.contains(new Vec3(5, 0, 0)), "ring");
		Telegraph cone = shape(Telegraph.Shape.CONE, 0, 5, 90);
		check(helper, cone.contains(new Vec3(1, 0, 3)) && !cone.contains(new Vec3(3, 0, 1)) && !cone.contains(new Vec3(0, 0, -2)), "cone");
		Telegraph line = shape(Telegraph.Shape.LINE, -90, 16, 3);
		check(helper, line.contains(new Vec3(15, 0, 1.4)) && !line.contains(new Vec3(-1, 0, 0)) && !line.contains(new Vec3(15, 0, 1.6)),
				"line to +x");
		helper.succeed();
	}

	/**
	 * 보스 앞 3칸에 표적을 세우고 원형 4칸 예고(9 tick, 피해 6)를 띄운다. calls = onHit이 불린 수.
	 * mock 플레이어는 크리에이티브로 보여 대상에서 빠지므로 표적은 몹이다.
	 */
	static LivingEntity castAt(ServerPlayer boss, int[] calls) {
		LivingEntity target = dummy(boss, 3, 0);
		Telegraphs.cast(boss, new Telegraph(Telegraph.Shape.CIRCLE, boss.position(), 0, 4, 0, 9, Telegraph.Kind.DAMAGE), hit -> {
			calls[0]++;
			hit.forEach(e -> e.hurtServer(boss.level(), boss.damageSources().indirectMagic(boss, boss), 6));
		});
		return target;
	}

	/** 보스에서 (x, z)만큼 떨어진 곳의 움직이지 않는 몹. 맵을 지울 때 같이 사라진다. */
	private static LivingEntity dummy(ServerPlayer boss, double x, double z) {
		var husk = net.minecraft.world.entity.EntityTypes.HUSK.create(boss.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		husk.setNoAi(true);
		husk.snapTo(boss.getX() + x, boss.getY(), boss.getZ() + z, 0, 0);
		boss.level().addFreshEntity(husk);
		return husk;
	}

	@GameTest
	public void hitsOnlyWhenFull(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		int[] calls = new int[1];
		LivingEntity target = castAt(players.getFirst(), calls);
		float health = target.getHealth();
		tickRaid(helper, 8);
		check(helper, calls[0] == 0 && target.getHealth() == health && Telegraphs.casting(players.getFirst()), "nothing at 8 ticks");
		tickRaid(helper, 2);
		check(helper, calls[0] == 1 && target.getHealth() < health, "hit when full, health " + target.getHealth());
		check(helper, !Telegraphs.casting(players.getFirst()), "done");
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void leavingAvoidsTheHit(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		int[] calls = new int[1];
		LivingEntity target = castAt(players.getFirst(), calls);
		float health = target.getHealth();
		tickRaid(helper, 5);
		target.snapTo(players.getFirst().getX() + 4.2, target.getY(), players.getFirst().getZ(), 0, 0);
		tickRaid(helper, 5);
		check(helper, calls[0] == 1 && target.getHealth() == health, "missed");
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void deathOrStunCancels(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = players.getFirst();
		int[] calls = new int[1];
		castAt(boss, calls);
		tickRaid(helper, 3);
		BossGuard.stun(boss, 5);
		check(helper, !Telegraphs.casting(boss), "a stun cancels");
		tickRaid(helper, 10);
		castAt(boss, calls);
		die(boss);
		check(helper, !Telegraphs.casting(boss), "death cancels");
		tickRaid(helper, 10);
		check(helper, calls[0] == 0, "no hit after either");
		endRaid(helper);
		helper.succeed();
	}

	/** 예고는 띄운 자리에 고정되고, 그동안 보스는 움직이지 못한다 */
	@GameTest
	public void aimIsLocked(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = players.getFirst();
		double speed = boss.getAttributeValue(Attributes.MOVEMENT_SPEED);
		int[] calls = new int[1];
		LivingEntity target = castAt(players.getFirst(), calls);
		float health = target.getHealth();
		boss.snapTo(boss.getX() - 6, boss.getY(), boss.getZ(), 90, 0);
		tickRaid(helper, 1);
		check(helper, boss.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0 && boss.getAttributeValue(Attributes.JUMP_STRENGTH) == 0,
				"rooted while casting");
		tickRaid(helper, 9);
		check(helper, target.getHealth() < health, "still hits where it was shown");
		tickRaid(helper, 1);
		check(helper, boss.getAttributeValue(Attributes.MOVEMENT_SPEED) == speed, "full speed again");
		endRaid(helper);
		helper.succeed();
	}

	// ---- 보스 입력 ----

	/** 보스가 (dx, dz)쪽을 조준한다 */
	static void aimAt(ServerPlayer boss, double dx, double dz, boolean attacking) {
		BossInput.input(boss, new BossInputPayload(boss.getX() + dx, boss.getY(), boss.getZ() + dz, attacking));
	}

	static void press(ServerPlayer boss, int slot, double dx, double dz) {
		BossInput.skill(boss, new BossSkillPayload(slot, boss.getX() + dx, boss.getY(), boss.getZ() + dz));
	}

	/** 스킬 id의 동작을 횟수만 세는 것으로 잠시 바꾼다 */
	private static void counting(String id, java.util.function.Consumer<int[]> body) {
		int[] casts = new int[1];
		BossSkill before = BossSkills.register(id, (boss, aim, stage) -> {
			casts[0]++;
			return true;
		});
		try {
			body.accept(casts);
		} finally {
			BossSkills.register(id, before);
		}
	}

	@GameTest
	public void badInputIsIgnored(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = players.getFirst();
		aimAt(boss, 4, 0, false);
		Vec3 aim = BossInput.aim(boss, 10);
		counting("giant_fist", basics -> counting("giant_charge", casts -> {
			for (double bad : new double[] {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
				BossInput.input(boss, new BossInputPayload(bad, 0, 0, true));
				BossInput.input(boss, new BossInputPayload(0, bad, 0, true));
				BossInput.skill(boss, new BossSkillPayload(0, 0, 0, bad));
			}
			press(players.get(1), 0, 1, 0);
			aimAt(players.get(1), 1, 0, true);
			press(boss, 4, 1, 0);
			press(boss, -1, 1, 0);
			tickRaid(helper, 5);
			check(helper, casts[0] == 0 && basics[0] == 0, "nothing cast, got " + casts[0] + " and " + basics[0]);
		}));
		check(helper, BossInput.aim(boss, 10).equals(aim), "aim unchanged");
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void farAimIsClamped(GameTestHelper helper) {
		ServerPlayer boss = fightRaid(helper, 1).getFirst();
		aimAt(boss, 600, 800, false);
		Vec3 aim = BossInput.aim(boss, 10).subtract(boss.position());
		check(helper, Math.abs(aim.x - 6) < 1e-4 && Math.abs(aim.z - 8) < 1e-4 && aim.y == 0, "10 blocks the same way, got " + aim);
		aimAt(boss, 3, 0, false);
		check(helper, Math.abs(BossInput.aim(boss, 10).x - boss.getX() - 3) < 1e-6, "near aim stays");
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void cooldownIsServerSide(GameTestHelper helper) {
		ServerPlayer boss = fightRaid(helper, 1).getFirst();
		counting("giant_charge", casts -> {
			press(boss, 0, 5, 0);
			press(boss, 0, 5, 0);
			check(helper, casts[0] == 1, "once, got " + casts[0]);
			int cooldown = BossBody.cooldown(320);
			check(helper, BossInput.cooldown(0) == cooldown, "full cooldown, got " + BossInput.cooldown(0));
			tickRaid(helper, 3);
			check(helper, BossInput.cooldown(0) == cooldown - 3, "counts down");
			BossInput.again(boss, "giant_charge", 40);
			check(helper, BossInput.cooldown(0) == 0, "ready in the window");
			press(boss, 0, 5, 0);
			check(helper, casts[0] == 2 && BossInput.cooldown(0) == cooldown, "again once, then the full cooldown");
			BossInput.again(boss, "giant_charge", 40);
			tickRaid(helper, 40);
			press(boss, 0, 5, 0);
			check(helper, casts[0] == 2 && BossInput.cooldown(0) == cooldown - 40, "an unused window gives nothing back");
		});
		BossGuard.stun(boss, 40);
		counting("giant_upheaval", casts -> {
			press(boss, 1, 5, 0);
			check(helper, casts[0] == 0 && BossInput.cooldown(1) == 0, "not while stunned");
		});
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void bossCannotUseVanillaActions(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = players.getFirst();
		ServerPlayer hunter = players.get(1);
		for (ServerPlayer player : List.of(boss, hunter)) {
			var level = player.level();
			var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
			var up = net.minecraft.core.Direction.UP;
			var pos = player.blockPosition();
			boolean allowed = player == hunter;
			var none = net.minecraft.world.InteractionResult.PASS;
			check(helper, allowed == (net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.invoker()
					.interact(player, level, hand, allowed ? boss : hunter, null) == none), "attack " + allowed);
			check(helper, allowed == (net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.invoker().interact(player, level, hand) == none),
					"use item " + allowed);
			if (!allowed) {
				check(helper, net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.invoker().interact(player, level, hand, pos, up)
						!= none, "mine");
				check(helper, net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(player, level, hand,
						new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(pos), up, pos, false)) != none, "place");
			}
		}
		var drop = new net.minecraft.world.entity.item.ItemEntity(boss.level(), boss.getX(), boss.getY(), boss.getZ(),
				new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_CHESTPLATE));
		drop.playerTouch(boss);
		check(helper, boss.getInventory().isEmpty(), "the boss picks nothing up");
		drop.playerTouch(hunter);
		check(helper, hunter.getInventory().contains(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_CHESTPLATE)),
				"a hunter does");
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void heldAttackRespectsInterval(GameTestHelper helper) {
		ServerPlayer boss = fightRaid(helper, 1).getFirst();
		counting("giant_fist", casts -> {
			// 페이즈마다 33, 30, 26 tick에 한 번
			int[] expected = {6, 6, 7};
			float[] health = {1, 0.6F, 0.3F};
			for (int stage = 0; stage < 3; stage++) {
				boss.setHealth(boss.getMaxHealth() * health[stage]);
				tickRaid(helper, 81);
				casts[0] = 0;
				for (int i = 0; i < 180; i++) {
					aimAt(boss, 4, 0, true);
					tickRaid(helper, 1);
				}
				check(helper, casts[0] == expected[stage], "phase " + (stage + 1) + ": " + expected[stage] + " in 180 ticks, got " + casts[0]);
				aimAt(boss, 4, 0, false);
				tickRaid(helper, 50);
				check(helper, casts[0] == expected[stage], "released");
			}
		});
		endRaid(helper);
		helper.succeed();
	}

	// ---- 파성거인 ----

	/** 피해량을 그대로 볼 수 있는 표적(방어력 0, 체력 200, 밀리지 않음) */
	static LivingEntity target(ServerPlayer boss, double x, double z) {
		LivingEntity target = dummy(boss, x, z);
		target.getAttribute(Attributes.ARMOR).setBaseValue(0);
		target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
		target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
		target.setHealth(200);
		return target;
	}

	/** ticks 동안 표적이 잃은 체력 */
	static float[] lost(GameTestHelper helper, int ticks, LivingEntity... targets) {
		float[] lost = new float[targets.length];
		for (int i = 0; i < targets.length; i++) {
			lost[i] = targets[i].getHealth();
		}
		tickRaid(helper, ticks);
		for (int i = 0; i < targets.length; i++) {
			lost[i] -= targets[i].getHealth();
		}
		return lost;
	}

	private static ServerPlayer giant(GameTestHelper helper) {
		return plainBoss(helper, fightRaid(helper, 1));
	}

	/** 토벌대가 놓은 것처럼 판자를 세운다: 보스에서 x·z 범위, 발밑에서 y 범위 */
	static List<BlockPos> planks(ServerPlayer boss, int x1, int x2, int y1, int y2, int z1, int z2) {
		List<BlockPos> placed = new java.util.ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(boss.blockPosition().offset(x1, y1, z1), boss.blockPosition().offset(x2, y2, z2))) {
			if (boss.level().getBlockState(pos).isAir()) {
				boss.level().setBlockAndUpdate(pos, Blocks.OAK_PLANKS.defaultBlockState());
				placed.add(pos.immutable());
			}
		}
		return placed;
	}

	private static java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> around(ServerPlayer boss, int radius) {
		var blocks = new java.util.HashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
		BlockPos at = boss.blockPosition();
		for (BlockPos pos : BlockPos.betweenClosed(at.offset(-radius, -4, -radius), at.offset(radius, 12, radius))) {
			blocks.put(pos.immutable(), boss.level().getBlockState(pos));
		}
		return blocks;
	}

	@GameTest
	public void fistThirdHitIsSlam(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		LivingEntity front = target(boss, 3, 0);
		LivingEntity back = target(boss, -3, 0);
		float[][] expected = {{9, 0}, {9, 0}, {13, 13}, {9, 0}};
		for (float[] swing : expected) {
			aimAt(boss, 4, 0, true);
			float[] lost = lost(helper, 16, front, back);
			check(helper, lost[0] == 0 && lost[1] == 0, "a telegraph comes first");
			lost = lost(helper, 28, front, back);
			check(helper, java.util.Arrays.equals(lost, swing), "expected " + java.util.Arrays.toString(swing) + ", got "
					+ java.util.Arrays.toString(lost));
			if (swing[1] > 0) {
				// 내려찍은 뒤에는 간격이 세 배(99 tick)
				for (int ticks : new int[] {19, 18, 18}) {
					aimAt(boss, 4, 0, true);
					check(helper, lost(helper, ticks, front)[0] == 0, "a long pause");
				}
				aimAt(boss, 4, 0, true);
				check(helper, BossInput.basicCooldown() == 1, "three times as long, left " + BossInput.basicCooldown());
				tickRaid(helper, 1);
				aimAt(boss, 4, 0, false);
				tickRaid(helper, 60);
				front.setHealth(200);
			}
		}
		endRaid(helper);
		helper.succeed();
	}

	/** 페이즈가 바뀌면: 디버프·기절 해제, 쿨다운 초기화, 4초 무적(행동 불가), 저항을 무시하고 주변을 날린다(피해 없음) */
	@GameTest
	public void phaseShiftBlowsHuntersAway(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = plainBoss(helper, players);
		ServerPlayer hunter = players.get(1);
		// 밀치기 저항 100%
		LivingEntity near = target(boss, 5, 0);
		LivingEntity far = target(boss, 25, 0);
		press(boss, 1, 0, 8);
		check(helper, BossInput.cooldown(1) > 0, "on cooldown");
		boss.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WEAKNESS, 400), hunter);
		boss.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOWNESS, 400, 4), hunter);
		boss.igniteForSeconds(10);
		BossGuard.stun(boss, 100);
		boss.setHealth(1900);
		float health = near.getHealth();
		tickRaid(helper, 1);
		check(helper, boss.getActiveEffects().isEmpty() && !boss.isOnFire() && !BossGuard.stunned(boss), "debuffs gone, " + boss.getActiveEffects());
		for (int slot = 0; slot < 3; slot++) {
			check(helper, BossInput.cooldown(slot) == 0, "slot " + slot + " ready again");
		}
		Vec3 motion = near.getDeltaMovement();
		check(helper, motion.x > 3.5 && motion.y > 1.4 && near.getHealth() == health, "blown away unhurt, " + motion);
		check(helper, far.getDeltaMovement().equals(Vec3.ZERO), "too far away");
		for (int tick : new int[] {0, 79}) {
			tickRaid(helper, tick);
			hit(boss, hunter, 50);
			boss.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WEAKNESS, 400), hunter);
			press(boss, 0, 0, 8);
			aimAt(boss, 0, 5, true);
			check(helper, boss.getHealth() == 1900 && boss.getActiveEffects().isEmpty(), "invulnerable after " + tick);
			check(helper, rooted(boss) && !Telegraphs.casting(boss), "cannot act after " + tick);
		}
		aimAt(boss, 0, 5, false);
		tickRaid(helper, 1);
		hit(boss, hunter, 50);
		press(boss, 1, 0, 8);
		check(helper, boss.getHealth() < 1900 && Telegraphs.casting(boss), "over after 4 seconds");
		endRaid(helper);
		helper.succeed();
	}

	/** 중력장 같은 끌기: 보스는 끌리지 않고 범위 안에서 50% 느려지기만 한다 */
	@GameTest
	public void pullsOnlySlowTheGiant(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = plainBoss(helper, players);
		double speed = boss.getAttributeValue(Attributes.MOVEMENT_SPEED);
		for (ServerPlayer player : players) {
			player.setDeltaMovement(Vec3.ZERO);
			BossGuard.drag(player, new Vec3(1, 0, 0));
			check(helper, player.getDeltaMovement().x == (player == boss ? 0 : 1), "pulled " + player.getDeltaMovement());
		}
		tickRaid(helper, 1);
		check(helper, Math.abs(boss.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed * 0.5) < 1e-6, "half speed");
		tickRaid(helper, 2);
		check(helper, boss.getAttributeValue(Attributes.MOVEMENT_SPEED) == speed, "back outside the pull");
		endRaid(helper);
		helper.succeed();
	}

	/** 봉인 중에는 사슬 안으로 들어갈 수 없다. 저항이 있어도 밀려나고, 그래도 남아 있으면 진지로 돌려보낸다 */
	@GameTest
	public void sealKeepsHuntersOut(GameTestHelper helper) {
		List<ServerPlayer> players = sealRaid(helper, 2);
		ServerPlayer boss = players.getFirst();
		ServerPlayer inside = players.get(1);
		ServerPlayer outside = players.get(2);
		for (ServerPlayer hunter : List.of(inside, outside)) {
			hunter.setPos(boss.getX() + (hunter == inside ? 6 : 10), boss.getY(), boss.getZ());
			hunter.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
			hunter.setDeltaMovement(Vec3.ZERO);
		}
		tickRaid(helper, 4);
		check(helper, inside.getDeltaMovement().x > 0.5, "pushed out, " + inside.getDeltaMovement());
		check(helper, outside.getDeltaMovement().equals(Vec3.ZERO), "free outside the chains");
		tickRaid(helper, 44);
		check(helper, inside.distanceTo(boss) > 12, "sent back to the camp, " + inside.distanceTo(boss));
		endRaid(helper);
		helper.succeed();
	}

	/** 주먹과 내려찍기의 예고 시간 */
	@GameTest
	public void fistsAreSlowEnoughToDodge(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		String[][] expected = {{"giant_fist 17", "giant_slam 23"}, {"giant_fist 14", "giant_slam 19"}, {"giant_fist 11", "giant_slam 14"}};
		float[] health = {1, 0.6F, 0.3F};
		for (int stage = 0; stage < 3; stage++) {
			boss.setHealth(boss.getMaxHealth() * health[stage]);
			tickRaid(helper, 81);
			for (int i = 0; i < 3; i++) {
				aimAt(boss, 4, 0, true);
				tickRaid(helper, 1);
				aimAt(boss, 4, 0, false);
				String wanted = expected[stage][i == 2 ? 1 : 0];
				check(helper, action(boss).equals(wanted), "phase " + (stage + 1) + ": " + wanted + ", got " + action(boss));
				tickRaid(helper, 40);
			}
		}
		endRaid(helper);
		helper.succeed();
	}

	/** 세 번째 내려찍기를 아껴 둘 수 없다: 3초 동안 치지 않으면 처음부터 */
	@GameTest
	public void slamCannotBeSaved(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		for (int wait : new int[] {44, 22 + 61, 44}) {
			aimAt(boss, 4, 0, true);
			tickRaid(helper, 1);
			aimAt(boss, 4, 0, false);
			check(helper, action(boss).equals("giant_fist 17"), "a normal punch, got " + action(boss));
			tickRaid(helper, wait);
		}
		aimAt(boss, 4, 0, true);
		tickRaid(helper, 1);
		aimAt(boss, 4, 0, false);
		check(helper, action(boss).equals("giant_fist 17"), "second after the pause, got " + action(boss));
		tickRaid(helper, 44);
		aimAt(boss, 4, 0, true);
		tickRaid(helper, 1);
		check(helper, action(boss).equals("giant_slam 23"), "third in time, got " + action(boss));
		endRaid(helper);
		helper.succeed();
	}

	/** 2페이즈: 내려찍기에 충격파, 지각 뒤집기 세 갈래, 낙석 셋 */
	@GameTest
	public void secondPhaseIsStronger(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		boss.setHealth(1900);
		tickRaid(helper, 81);
		LivingEntity ring = target(boss, -10, 0);
		float[] lost = new float[1];
		for (int i = 0; i < 3; i++) {
			aimAt(boss, 4, 0, true);
			check(helper, lost[0] == 0, "only the slam");
			lost = lost(helper, 37, ring);
		}
		aimAt(boss, 4, 0, false);
		check(helper, lost[0] == 4, "slam ring, lost " + lost[0]);
		tickRaid(helper, 22);
		ring.discard();
		double side = Math.toRadians(35);
		LivingEntity lane = target(boss, 12 * Math.cos(side), 12 * Math.sin(side));
		LivingEntity gap = target(boss, 13 * Math.cos(side / 2), 13 * Math.sin(side / 2));
		press(boss, 1, 10, 0);
		lost = lost(helper, 30, lane, gap);
		check(helper, lost[0] == 10 && lost[1] == 0, "three lanes " + java.util.Arrays.toString(lost));
		tickRaid(helper, 130);
		lane.discard();
		gap.discard();
		LivingEntity left = target(boss, 14, 10);
		LivingEntity back = target(boss, 4, 0);
		press(boss, 2, 14, 0);
		lost = lost(helper, 45, left, back);
		check(helper, lost[0] == 16 && lost[1] == 0, "three boulders " + java.util.Arrays.toString(lost));
		endRaid(helper);
		helper.succeed();
	}

	/** 3페이즈: 돌진이 끝난 자리를 내려찍고, 지각 뒤집기 앞 다섯 갈래와 뒤 한 갈래, 낙석 다섯과 토벌자마다 하나 */
	@GameTest
	public void thirdPhaseIsStronger(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		Vec3 home = boss.position();
		boss.setHealth(900);
		tickRaid(helper, 81);
		LivingEntity landing = target(boss, 25, 8);
		press(boss, 0, 10, 0);
		float[] lost = lost(helper, 55, landing);
		check(helper, lost[0] == 8, "landing slam, lost " + lost[0]);
		landing.discard();
		boss.setPos(home);
		tickRaid(helper, 40);
		double side = Math.toRadians(70);
		LivingEntity lane = target(boss, 12 * Math.cos(side), 12 * Math.sin(side));
		LivingEntity behind = target(boss, -19, 0);
		press(boss, 1, 10, 0);
		lost = lost(helper, 30, lane, behind);
		check(helper, lost[0] == 10 && lost[1] == 10, "five lanes and one behind, lost " + java.util.Arrays.toString(lost));
		tickRaid(helper, 130);
		lane.discard();
		behind.discard();
		ServerPlayer hunter = RaidTeams.hunters(boss.level().getServer()).getFirst();
		hunter.setPos(boss.getX() - 16, boss.getY(), boss.getZ());
		LivingEntity beside = target(boss, -14, 0);
		LivingEntity beyond = target(boss, 24, 0);
		press(boss, 2, 14, 0);
		lost = lost(helper, 55, beyond, beside);
		check(helper, lost[0] == 16 && lost[1] == 0, "five boulders, lost " + java.util.Arrays.toString(lost));
		lost = lost(helper, 5, beside);
		check(helper, lost[0] == 16, "then one on each hunter, lost " + lost[0]);
		endRaid(helper);
		helper.succeed();
	}

	/** 33% 아래: 주먹이 11칸까지 닿고, 주먹마다 10~12칸 고리에 4. 등 뒤 10칸 안은 피할 자리 */
	@GameTest
	public void lastStageFistMakesShockwave(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		boss.setHealth(900);
		tickRaid(helper, 81);
		LivingEntity near = target(boss, 2, 0);
		LivingEntity both = target(boss, 10.6, 0);
		LivingEntity ring = target(boss, 11.5, 0);
		LivingEntity back = target(boss, -11, 0);
		LivingEntity safe = target(boss, -9.5, 0);
		aimAt(boss, 4, 0, true);
		float[] lost = lost(helper, 20, near, both, ring, back, safe);
		check(helper, lost[0] == 9 && lost[1] == 13 && lost[2] == 4 && lost[3] == 4 && lost[4] == 0, java.util.Arrays.toString(lost));
		endRaid(helper);
		helper.succeed();
	}

	/** 돌진 예고는 페이즈마다 1.65 / 1.2 / 0.95초 */
	@GameTest
	public void chargeGivesTimeToDodge(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		Vec3 home = boss.position();
		float[] health = {1, 0.6F, 0.3F};
		int[] ticks = {33, 24, 19};
		for (int stage = 0; stage < 3; stage++) {
			boss.setHealth(boss.getMaxHealth() * health[stage]);
			tickRaid(helper, 81);
			press(boss, 0, 10, 0);
			check(helper, action(boss).equals("giant_charge " + ticks[stage]), "phase " + (stage + 1) + ", got " + action(boss));
			tickRaid(helper, 80);
			boss.setPos(home);
		}
		endRaid(helper);
		helper.succeed();
	}

	/** 주먹은 모든 페이즈에서 92도 */
	@GameTest
	public void fistIsNarrowInEveryPhase(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		LivingEntity inside = target(boss, 6, 5);
		LivingEntity outside = target(boss, 5, -6);
		for (float health : new float[] {1, 0.6F, 0.3F}) {
			boss.setHealth(boss.getMaxHealth() * health);
			tickRaid(helper, 81);
			aimAt(boss, 4, 0, true);
			float[] lost = lost(helper, 20, inside, outside);
			aimAt(boss, 4, 0, false);
			check(helper, java.util.Arrays.equals(lost, new float[] {9, 0}), "46 degrees each way at " + health + ", " + java.util.Arrays.toString(lost));
		}
		endRaid(helper);
		helper.succeed();
	}

	/** 불·독·위더는 보스에게 8초까지만 이어지고, 꺼지면 4초 동안 다시 붙지 않는다. 냉기는 군중 제어 면역이 이미 막는다 */
	@GameTest
	public void debuffsDoNotLastForever(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = plainBoss(helper, players);
		java.util.function.BooleanSupplier withering = () -> boss.hasEffect(net.minecraft.world.effect.MobEffects.WITHER);
		Runnable keep = () -> {
			boss.igniteForSeconds(5);
			boss.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WITHER, 100), players.get(1));
		};
		for (int round = 0; round < 2; round++) {
			int lit = 0;
			while (lit < 400) {
				keep.run();
				if (!boss.isOnFire() && !withering.getAsBoolean()) {
					break;
				}
				check(helper, boss.isOnFire() && withering.getAsBoolean(), "both last as long, tick " + lit);
				tickRaid(helper, 1);
				lit++;
			}
			check(helper, lit == 160, "8 seconds, got " + lit);
			int out = 0;
			while (out < 400 && !boss.isOnFire()) {
				tickRaid(helper, 1);
				keep.run();
				out++;
			}
			check(helper, out == 80 && withering.getAsBoolean(), "4 seconds without, got " + out);
		}
		endRaid(helper);
		helper.succeed();
	}

	/** 몸이 큰 만큼 주먹도 넓다: 앞 10칸·92도(3페이즈만 11칸), 내려찍기 8칸 */
	@GameTest
	public void fistReachFitsTheBody(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		LivingEntity far = target(boss, 9.5, 0);
		LivingEntity side = target(boss, 3, 7);
		LivingEntity outside = target(boss, 10.6, 0);
		LivingEntity behind = target(boss, -7.5, 0);
		aimAt(boss, 4, 0, true);
		float[] lost = lost(helper, 20, far, side, outside, behind);
		check(helper, java.util.Arrays.equals(lost, new float[] {9, 0, 0, 0}), "fist " + java.util.Arrays.toString(lost));
		aimAt(boss, 4, 0, true);
		// 두 번째 주먹이 끝나고 내려찍기까지
		for (int i = 0; i < 90; i++) {
			aimAt(boss, 4, 0, true);
			lost = lost(helper, 1, far, side, outside, behind);
			if (lost[1] == 13) {
				break;
			}
		}
		check(helper, lost[1] == 13 && lost[2] == 0 && lost[3] == 13, "slam " + java.util.Arrays.toString(lost));
		aimAt(boss, 4, 0, false);
		boss.setHealth(1900);
		tickRaid(helper, 81);
		aimAt(boss, 4, 0, true);
		lost = lost(helper, 20, far, side, outside, behind);
		check(helper, java.util.Arrays.equals(lost, new float[] {9, 0, 0, 0}), "the same in the second phase " + java.util.Arrays.toString(lost));
		endRaid(helper);
		helper.succeed();
	}

	/** 기본 공격에 맞으면 보스에게서 밀려난다. 밀치기 저항만큼은 버틴다 */
	@GameTest
	public void fistPushesAway(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		LivingEntity loose = target(boss, 5, 0);
		loose.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
		LivingEntity firm = target(boss, 5, 2);
		aimAt(boss, 4, 0, true);
		tickRaid(helper, 19);
		Vec3 pushed = loose.getDeltaMovement();
		check(helper, pushed.x > 0.5 && pushed.x < 0.75 && pushed.y > 0.25 && Math.abs(pushed.z) < 0.1, "pushed away, " + pushed);
		check(helper, firm.getDeltaMovement().horizontalDistance() < 0.1, "resistance holds, " + firm.getDeltaMovement());
		var slow = firm.getEffect(net.minecraft.world.effect.MobEffects.SLOWNESS);
		check(helper, slow != null && slow.getAmplifier() == 0 && slow.getDuration() == 20, "every hit slows for a second, " + slow);
		endRaid(helper);
		helper.succeed();
	}

	/**
	 * 보스는 점프하지 못하고, 대신 점프 스킬로 커서 쪽에 뛰어내린다. 예고가 먼저, 가운데는 피해 전부 + 그 자리에서 3초 기절,
	 * 둘레의 충격파는 절반
	 */
	@GameTest
	public void leapCrashesWhereItLands(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = plainBoss(helper, players);
		ServerPlayer hunter = players.get(1);
		vulnerable(hunter);
		check(helper, boss.getAttributeValue(Attributes.JUMP_STRENGTH) == 0, "bosses do not jump");
		Vec3 from = boss.position();
		LivingEntity here = target(boss, -3, 0);
		LivingEntity centre = target(boss, 10, 3);
		LivingEntity wave = target(boss, 10, 8);
		LivingEntity outside = target(boss, 10, 12.6);
		List<BlockPos> wall = planks(boss, 9, 10, 0, 5, -2, -1);
		press(boss, 3, 10, 0);
		check(helper, action(boss).equals("giant_leap 24") && Telegraphs.casting(boss), "leaps, got " + action(boss));
		float[] lost = lost(helper, 23, here, centre, wave, outside);
		check(helper, java.util.Arrays.equals(lost, new float[4]) && !centre.hasEffect(com.mayhem.combat.Stun.EFFECT),
				"a telegraph comes first " + java.util.Arrays.toString(lost));
		lost = lost(helper, 5, here, centre, wave, outside);
		check(helper, java.util.Arrays.equals(lost, new float[] {0, 14, 7, 0}), "centre and shockwave " + java.util.Arrays.toString(lost));
		check(helper, boss.position().distanceTo(from.add(10, 0, 0)) < 1.1, "landed at the cursor, moved " + boss.position().subtract(from));
		check(helper, wall.stream().allMatch(pos -> boss.level().getBlockState(pos).isAir()), "crushes what was built there");
		check(helper, BossInput.cooldown(3) > 0, "on cooldown");
		var stun = centre.getEffect(com.mayhem.combat.Stun.EFFECT);
		check(helper, stun != null && stun.getDuration() > 50 && stun.getDuration() <= 60, "stunned for 3 seconds, " + stun);
		check(helper, centre.getDeltaMovement().horizontalDistance() < 0.01, "not thrown out, " + centre.getDeltaMovement());
		// 크리에이티브로 고정된 모의 플레이어는 예고에 맞지 않으므로 기절만 직접 건다
		com.mayhem.combat.Stun.apply(hunter, 60, boss);
		check(helper, com.mayhem.skill.DefenseSkills.locked(hunter) && hunter.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0
				&& hunter.getAttributeValue(Attributes.JUMP_STRENGTH) == 0, "cannot act or walk");
		check(helper, !hunter.isPushable(), "the giant's body does not push the stunned away");
		check(helper, !wave.hasEffect(com.mayhem.combat.Stun.EFFECT), "only the centre stuns");
		hunter.removeEffect(com.mayhem.combat.Stun.EFFECT);
		check(helper, !com.mayhem.skill.DefenseSkills.locked(hunter) && hunter.getAttributeValue(Attributes.MOVEMENT_SPEED) > 0 && hunter.isPushable(), "free again");
		endRaid(helper);
		helper.succeed();
	}

	/** 페이즈가 오를 때마다 충격파가 6칸씩 한 겹 더 퍼진다. 따라 나가면 겹마다 맞는다 */
	@GameTest
	public void leapWavesGrowWithThePhase(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		boss.setHealth(900);
		tickRaid(helper, 81);
		LivingEntity thrown = target(boss, 3, 0);
		LivingEntity second = target(boss, 0, 15);
		LivingEntity third = target(boss, -20, 0);
		press(boss, 3, 0, 0);
		float[] lost = lost(helper, 25, thrown, second, third);
		check(helper, java.util.Arrays.equals(lost, new float[] {14, 0, 0}), "the centre first " + java.util.Arrays.toString(lost));
		thrown.setPos(boss.getX() + 15, boss.getY(), boss.getZ());
		lost = lost(helper, 8, thrown, second, third);
		check(helper, java.util.Arrays.equals(lost, new float[] {7, 7, 0}), "then the second wave " + java.util.Arrays.toString(lost));
		thrown.setPos(boss.getX() + 20, boss.getY(), boss.getZ());
		lost = lost(helper, 8, thrown, second, third);
		check(helper, java.util.Arrays.equals(lost, new float[] {7, 0, 7}), "then the third " + java.util.Arrays.toString(lost));
		endRaid(helper);
		helper.succeed();
	}

	/** 도약은 기둥을 부수지 못하고 그 앞에 내린다(기절하지 않음). 멀리 조준해도 14칸까지 */
	@GameTest
	public void leapStopsAtPillars(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		BlockPos origin = Arena.origin(RaidState.get(boss.level().getServer()).slot());
		boss.snapTo(origin.getX() + 48.5, origin.getY() + 12, origin.getZ() + 58.5, 0, 0);
		check(helper, standing(boss, 48, 70), "a pillar in the way");
		press(boss, 3, 0, 13);
		tickRaid(helper, 34);
		check(helper, standing(boss, 48, 70) && !BossGuard.stunned(boss), "the pillar still stands");
		check(helper, boss.getZ() > origin.getZ() + 60 && boss.getZ() < origin.getZ() + 68 && boss.level().noCollision(boss),
				"lands in front of it, " + boss.position().subtract(Vec3.atLowerCornerOf(origin)));
		// 기둥에 붙어 있어도 반대쪽으로는 뛴다
		boss.setHealth(boss.getMaxHealth() * 0.6F);
		tickRaid(helper, 81);
		press(boss, 3, 0, -40);
		double z = boss.getZ();
		tickRaid(helper, 40);
		check(helper, Math.abs(z - boss.getZ() - 14) < 1.1, "away from it, at most 14 blocks, moved " + (z - boss.getZ()));
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void leapCrushesRubble(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		BlockPos origin = Arena.origin(RaidState.get(boss.level().getServer()).slot());
		Vec3 from = Arena.ground(boss.level(), origin.offset(66, 12, 48));
		boss.snapTo(from.x, from.y, from.z, 0, 0);
		check(helper, standing(boss, 77, 58), "a fallen column");
		press(boss, 3, 11, 10);
		tickRaid(helper, 50);
		check(helper, !standing(boss, 77, 58) && standing(boss, 67, 59), "rubble is crushed, landed at " + boss.position().subtract(Vec3.atLowerCornerOf(origin)));
		endRaid(helper);
		helper.succeed();
	}

	/** 도약의 쿨다운은 페이즈마다 60 / 50 / 40초 */
	@GameTest
	public void leapWaitsLessEachPhase(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		float[] health = {1, 0.6F, 0.3F};
		int[] seconds = {60, 50, 40};
		for (int stage = 0; stage < 3; stage++) {
			boss.setHealth(boss.getMaxHealth() * health[stage]);
			tickRaid(helper, 81);
			int shown = com.mayhem.raid.RaidNetworking.view(boss).me().skills().getLast().cooldown();
			press(boss, 3, 0, 0);
			check(helper, BossInput.cooldown(3) == seconds[stage] * 20 && shown == seconds[stage] * 20,
					"phase " + (stage + 1) + ": " + BossInput.cooldown(3) + ", shown " + shown);
		}
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void stunBreaksTheLeap(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		LivingEntity near = target(boss, 3, 0);
		press(boss, 3, 0, 0);
		tickRaid(helper, 12);
		BossGuard.stun(boss, 5);
		float[] lost = lost(helper, 30, near);
		check(helper, lost[0] == 0, "a stun breaks the leap, lost " + lost[0]);
		endRaid(helper);
		helper.succeed();
	}

	/** 지을 수 있는 가장 높은 곳에 서 있어도 맞는다 */
	@GameTest
	public void towersAreInReach(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		ArenaDefinition def = ArenaDefinition.get(boss.level().getServer(), CANYON).orElseThrow();
		LivingEntity top = target(boss, 5, 0);
		top.setNoGravity(true);
		top.setPos(top.getX(), Arena.origin(RaidState.get(boss.level().getServer()).slot()).getY() + def.buildHeight() + 1, top.getZ());
		aimAt(boss, 5, 0, true);
		float[] lost = lost(helper, 20, top);
		check(helper, lost[0] == 9, "hit on top of a tower, lost " + lost[0]);
		endRaid(helper);
		helper.succeed();
	}

	/** 블록 위에 선 거인: 발보다 다섯 칸 아래의 블록과 대상까지 맞고, 그보다 아래는 그대로다 */
	@GameTest
	public void giantReachesBelowItsFeet(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		double floor = boss.getY();
		List<BlockPos> beside = planks(boss, 3, 3, 0, 0, 0, 0);
		LivingEntity target = target(boss, 4, 0);
		target.setNoGravity(true);
		for (int height : new int[] {1, 5, 6}) {
			boolean reached = height <= 5;
			beside.forEach(pos -> boss.level().setBlockAndUpdate(pos, Blocks.OAK_PLANKS.defaultBlockState()));
			boss.setNoGravity(true);
			boss.setPos(boss.getX(), floor + height, boss.getZ());
			aimAt(boss, 5, 0, true);
			float[] lost = lost(helper, 20, target);
			aimAt(boss, 5, 0, false);
			check(helper, lost[0] > 0 == reached, height + " above the target, lost " + lost[0]);
			check(helper, beside.stream().allMatch(pos -> boss.level().getBlockState(pos).isAir() == reached), height + " above the block");
			target.setHealth(target.getMaxHealth());
			tickRaid(helper, 40);
		}
		endRaid(helper);
		helper.succeed();
	}

	/** 관리자 피해 배율 */
	@GameTest
	public void damagePercentScalesSkills(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		RaidSettings d = RaidSettings.DEFAULT;
		RaidState.get(boss.level().getServer()).setSettings(new RaidSettings(d.pickSeconds(), d.sealSeconds(), d.fightSeconds(),
				d.collapseSeconds(), d.lives(), d.respawnSeconds(), d.startTokens(), d.startFragments(), 100, 200));
		LivingEntity front = target(boss, 3, 0);
		aimAt(boss, 4, 0, true);
		float[] lost = lost(helper, 20, front);
		check(helper, lost[0] == 18, "9 x 200%, got " + lost[0]);
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void chargeBreaksOnlyPlacedBlocks(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		var map = around(boss, 24);
		List<BlockPos> inside = planks(boss, 10, 10, 2, 4, -1, 1);
		List<BlockPos> outside = planks(boss, 10, 10, 2, 4, 5, 6);
		check(helper, inside.size() == 9 && !outside.isEmpty(), "planks placed");
		LivingEntity hit = target(boss, 8, 0);
		LivingEntity missed = target(boss, 8, 4.8);
		double x = boss.getX();
		press(boss, 0, 10, 0);
		float[] lost = lost(helper, 33, hit, missed);
		check(helper, lost[0] == 0 && boss.getX() == x, "a telegraph comes first");
		lost = lost(helper, 16, hit, missed);
		check(helper, lost[0] == 12 && lost[1] == 0, "12 once, got " + java.util.Arrays.toString(lost));
		check(helper, Math.abs(boss.getX() - x - 25) < 0.6, "moved 25, got " + (boss.getX() - x));
		check(helper, inside.stream().allMatch(p -> boss.level().getBlockState(p).isAir()), "placed blocks in the way are gone");
		check(helper, outside.stream().allMatch(p -> boss.level().getBlockState(p).is(Blocks.OAK_PLANKS)), "others stay");
		map.forEach((pos, state) -> check(helper, state.isAir() || boss.level().getBlockState(pos) == state, "map block changed at " + pos));
		check(helper, SiegeGiant.broken() == 9, "counted 9, got " + SiegeGiant.broken());
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void chargeIntoPillarStuns(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		BlockPos origin = Arena.origin(RaidState.get(boss.level().getServer()).slot());
		boss.snapTo(origin.getX() + 48.5, origin.getY() + 12, origin.getZ() + 58.5, 0, 0);
		SiegeGiant.broke(boss, 60);
		check(helper, SiegeGiant.armor() == 5, "at most 5 layers, got " + SiegeGiant.armor());
		press(boss, 0, 0, 10);
		tickRaid(helper, 33);
		check(helper, standing(boss, 48, 70), "the pillar stands");
		check(helper, !BossGuard.stunned(boss), "not yet");
		int ticks = 0;
		while (!BossGuard.stunned(boss) && ticks++ < 12) {
			tickRaid(helper, 1);
		}
		check(helper, BossGuard.stunned(boss) && SiegeGiant.armor() == 0, "stunned, armor " + SiegeGiant.armor());
		check(helper, boss.getZ() < origin.getZ() + 68, "stopped at the pillar");
		check(helper, !standing(boss, 48, 70) && standing(boss, 67, 59), "which breaks for good");
		check(helper, boss.level().getBlockState(origin.offset(48, 11, 70)).isSolidRender(), "the floor stays");
		tickRaid(helper, 119);
		check(helper, BossGuard.stunned(boss), "6 seconds");
		tickRaid(helper, 1);
		check(helper, !BossGuard.stunned(boss), "then free");
		endRaid(helper);
		helper.succeed();
	}

	/** 전투맵 안 (x, z)에 바닥보다 높은 맵 블록이 있는지 */
	private static boolean standing(ServerPlayer boss, int x, int z) {
		BlockPos origin = Arena.origin(RaidState.get(boss.level().getServer()).slot());
		return Arena.isProtected(boss.level(), origin.offset(x, 13, z));
	}

	/** 쓰러진 기둥 토막은 돌진을 막지 못하고 부서진다. 바닥은 그대로 */
	@GameTest
	public void chargeSmashesFallenColumns(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		BlockPos origin = Arena.origin(RaidState.get(boss.level().getServer()).slot());
		// 동쪽 토막(77, 58)을 서쪽에서
		Vec3 from = Arena.ground(boss.level(), origin.offset(66, 12, 48));
		boss.snapTo(from.x, from.y, from.z, 0, 0);
		check(helper, standing(boss, 77, 58), "a fallen column");
		press(boss, 0, 11, 10);
		tickRaid(helper, 60);
		check(helper, !standing(boss, 77, 58) && !BossGuard.stunned(boss), "smashed without a stun");
		check(helper, Arena.isProtected(boss.level(), origin.offset(77, 10, 58)), "the ground below stays");
		check(helper, boss.position().distanceTo(from) > 12, "went on, " + boss.position().subtract(from));
		endRaid(helper);
		helper.succeed();
	}

	/** 돌진에 맞으면 끝까지 끌려가며 기절하고, 3페이즈의 내려찍기도 반드시 맞는다 */
	@GameTest
	public void chargeCarriesItsVictims(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		boss.setHealth(900);
		tickRaid(helper, 81);
		LivingEntity target = target(boss, 6, 3);
		double x = boss.getX();
		press(boss, 0, 10, 0);
		float[] lost = lost(helper, 26, target);
		check(helper, lost[0] == 12 && target.hasEffect(com.mayhem.combat.Stun.EFFECT) && target.getX() > x + 9, "dragged along, " + (target.getX() - x));
		lost = lost(helper, 8, target);
		check(helper, lost[0] == 0 && target.getX() > x + 24, "to the end, " + (target.getX() - x));
		lost = lost(helper, 11, target);
		check(helper, lost[0] == 8, "into the landing slam, lost " + lost[0]);
		tickRaid(helper, 1);
		var stun = target.getEffect(com.mayhem.combat.Stun.EFFECT);
		check(helper, stun != null && stun.getDuration() <= 40, "no longer than needed, " + stun);
		endRaid(helper);
		helper.succeed();
	}

	/** 던지고 나면 바위가 떨어지기 전에 다시 걷고 공격할 수 있다 */
	@GameTest
	public void walksWhileBouldersFall(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		boss.setHealth(900);
		tickRaid(helper, 81);
		press(boss, 2, 14, 0);
		tickRaid(helper, 20);
		check(helper, rooted(boss), "throwing");
		tickRaid(helper, 5);
		check(helper, !rooted(boss) && Telegraphs.casting(boss), "free while the rocks fall");
		LivingEntity beyond = target(boss, 24, 0);
		press(boss, 0, 0, 10);
		check(helper, action(boss).startsWith("giant_charge"), "can attack, got " + action(boss));
		check(helper, lost(helper, 20, beyond)[0] == 16, "the rocks still land");
		endRaid(helper);
		helper.succeed();
	}

	/** 페이즈마다 이동 속도 +10% */
	@GameTest
	public void giantGetsFaster(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		tickRaid(helper, 30);
		double speed = boss.getAttributeValue(Attributes.MOVEMENT_SPEED);
		float[] health = {0.6F, 0.3F};
		for (int i = 0; i < 2; i++) {
			boss.setHealth(boss.getMaxHealth() * health[i]);
			tickRaid(helper, 85);
			double now = boss.getAttributeValue(Attributes.MOVEMENT_SPEED);
			check(helper, Math.abs(now / speed - 1.1 - 0.1 * i) < 1e-3, "phase " + (i + 2) + ": x" + now / speed);
		}
		endRaid(helper);
		helper.succeed();
	}

	/** 준비하는 동안 배고프지 않고, 가득 찬 체력으로 싸움을 시작한다 */
	@GameTest
	public void huntersStartFresh(GameTestHelper helper) {
		List<ServerPlayer> players = sealRaid(helper, 1);
		ServerPlayer hunter = players.get(1);
		hunter.setHealth(3);
		hunter.getFoodData().setFoodLevel(9);
		hunter.getFoodData().setSaturation(0);
		tickRaid(helper, 1);
		check(helper, hunter.getFoodData().getFoodLevel() == 20 && hunter.getFoodData().getSaturationLevel() >= 5, "fed while preparing");
		BossRaid.ready(hunter);
		tickRaid(helper, 1);
		check(helper, hunter.getHealth() == hunter.getMaxHealth(), "full health, " + hunter.getHealth());
		hunter.getFoodData().setFoodLevel(9);
		tickRaid(helper, 1);
		check(helper, hunter.getFoodData().getFoodLevel() == 9, "hungry in the fight");
		endRaid(helper);
		helper.succeed();
	}

	/** 전투맵은 언제나 어려움이고, 자연 회복은 35%이다. 허기는 절반만 닳는다 */
	@GameTest
	public void raidsAreHardAndHealSlowly(GameTestHelper helper) {
		var level = helper.getLevel();
		var before = level.getDifficulty();
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer hunter = players.get(1);
		check(helper, level.getDifficulty() == net.minecraft.world.Difficulty.HARD, "hard, got " + level.getDifficulty());
		hunter.setHealth(10);
		hunter.healNaturally(1);
		check(helper, Math.abs(hunter.getHealth() - 10.35F) < 0.001, "35%, " + hunter.getHealth());
		hunter.heal(1);
		check(helper, Math.abs(hunter.getHealth() - 11.35F) < 0.001, "other healing is untouched, " + hunter.getHealth());
		check(helper, com.mayhem.farm.Appetite.scale(hunter, 1) == 0.4F, "less hunger, " + com.mayhem.farm.Appetite.scale(hunter, 1));
		endRaid(helper);
		check(helper, com.mayhem.farm.Appetite.scale(hunter, 1) == 1, "normal hunger outside");
		check(helper, level.getDifficulty() == before, "back to " + before);
		hunter.setHealth(10);
		hunter.healNaturally(1);
		check(helper, hunter.getHealth() == 11, "normal outside, " + hunter.getHealth());
		helper.succeed();
	}

	/** 혈귀의 회복: 보스전에서는 흡혈 10%, 피의 계약 1 */
	@GameTest
	public void lifestealIsWeakerInARaid(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = plainBoss(helper, players);
		ServerPlayer hunter = players.get(1);
		var source = hunter.damageSources().playerAttack(hunter);
		for (boolean raid : new boolean[] {true, false}) {
			for (String skill : new String[] {"lifesteal", "melee_heal"}) {
				hunter.setHealth(5);
				com.mayhem.skill.Skills.get(skill).run(new com.mayhem.skill.Skill.Context(hunter, 1, boss, 10, source, null, null));
				float expected = skill.equals("lifesteal") ? raid ? 1 : 2.5F : raid ? 1 : 2;
				check(helper, Math.abs(hunter.getHealth() - 5 - expected) < 0.01F, skill + " raid " + raid + ": " + (hunter.getHealth() - 5));
			}
			if (raid) {
				endRaid(helper);
			}
		}
		helper.succeed();
	}

	@GameTest
	public void placedWallDoesNotStun(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		planks(boss, 5, 7, 0, 7, -4, 4);
		double x = boss.getX();
		press(boss, 0, 10, 0);
		for (int i = 0; i < 60; i++) {
			tickRaid(helper, 1);
			check(helper, !BossGuard.stunned(boss), "stunned at tick " + i);
		}
		check(helper, Math.abs(boss.getX() - x - 25) < 0.6, "went through, moved " + (boss.getX() - x));
		endRaid(helper);
		helper.succeed();
	}

	/** 66% 아래: 돌진이 끝나고 2초 안에 한 번 더 */
	@GameTest
	public void chargeChainsAfterFirstStage(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		press(boss, 0, 10, 0);
		tickRaid(helper, 59);
		check(helper, BossInput.cooldown(0) > 0, "no chain at full health");
		tickRaid(helper, 240);
		boss.setHealth(1900);
		tickRaid(helper, 81);
		double x = boss.getX();
		press(boss, 0, -10, 0);
		tickRaid(helper, 46);
		check(helper, BossInput.cooldown(0) == 0, "ready again");
		press(boss, 0, -10, 0);
		tickRaid(helper, 46);
		check(helper, x - boss.getX() > 30, "two charges, moved " + (x - boss.getX()));
		check(helper, BossInput.cooldown(0) > 0, "only once more");
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void rockArmorHalvesOneHit(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = plainBoss(helper, players);
		check(helper, planks(boss, 2, 3, 0, 4, 0, 0).size() == 10, "10 planks in front");
		aimAt(boss, 4, 0, true);
		tickRaid(helper, 1);
		aimAt(boss, 4, 0, false);
		tickRaid(helper, 21);
		check(helper, SiegeGiant.armor() == 1, "10 broken = 1 layer, got " + SiegeGiant.armor());
		float health = boss.getHealth();
		hit(boss, players.get(1), 20);
		check(helper, health - boss.getHealth() == 10, "halved, lost " + (health - boss.getHealth()));
		tickRaid(helper, 21);
		hit(boss, players.get(1), 20);
		check(helper, health - boss.getHealth() == 30, "then in full, lost " + (health - boss.getHealth()));
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void upheavalWallsDisappear(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		var before = around(boss, 20);
		LivingEntity hit = target(boss, 8, 0);
		LivingEntity missed = target(boss, 8, 4);
		press(boss, 1, 10, 0);
		float[] lost = lost(helper, 16, hit, missed);
		check(helper, lost[0] == 0, "a telegraph comes first");
		lost = lost(helper, 12, hit, missed);
		check(helper, lost[0] == 10 && lost[1] == 0, java.util.Arrays.toString(lost));
		check(helper, hit.getDeltaMovement().y > 0.5, "launched");
		long walls = around(boss, 20).entrySet().stream().filter(e -> e.getValue() != before.get(e.getKey())).count();
		check(helper, walls >= 40, "walls stand, " + walls + " blocks");
		tickRaid(helper, 125);
		around(boss, 20).forEach((pos, state) -> check(helper, before.get(pos) == state, "not restored at " + pos + ": " + state));
		endRaid(helper);
		helper.succeed();
	}

	/** 토벌자가 많으면 커서에서 먼 토벌자의 발밑에도 바위가 떨어진다(6명 = 2개). 뭉쳐 있으면 한 번만 */
	@GameTest
	public void moreHuntersMoreBoulders(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 6);
		ServerPlayer boss = players.getFirst();
		double[][] spots = {{18, 1}, {-20, 0}, {-21, 1}, {-19, 1}, {-20, 2}, {0, 20}};
		for (int i = 0; i < spots.length; i++) {
			players.get(i + 1).setPos(boss.getX() + spots[i][0], boss.getY(), boss.getZ() + spots[i][1]);
		}
		press(boss, 2, 20, 0);
		List<Vec3> rocks = boss.level().getEntitiesOfClass(com.mayhem.fx.SkillFx.class, boss.getBoundingBox().inflate(60),
				fx -> fx.kind().equals("giant_boulder")).stream().map(fx -> fx.position().subtract(boss.position())).toList();
		check(helper, rocks.size() == 3, "the cursor and two more, got " + rocks);
		check(helper, rocks.stream().anyMatch(at -> Math.hypot(at.x - 20, at.z) < 1), "at the cursor " + rocks);
		check(helper, rocks.stream().filter(at -> Math.hypot(at.x + 20, at.z - 1) < 3).count() == 1, "one for the group " + rocks);
		check(helper, rocks.stream().anyMatch(at -> Math.hypot(at.x, at.z - 20) < 1), "one for the other " + rocks);
		endRaid(helper);
		helper.succeed();
	}

	/** 토벌자를 쓰러뜨리면 스킬 쿨다운이 줄어든다: 4~5명 2초, 6명부터 3초, 그보다 적으면 없음 */
	@GameTest
	public void killsShortenCooldowns(GameTestHelper helper) {
		int[][] expected = {{3, 0}, {4, 40}, {6, 60}};
		for (int[] row : expected) {
			List<ServerPlayer> players = fightRaid(helper, row[0]);
			press(players.getFirst(), 2, 20, 0);
			int before = BossInput.cooldown(2);
			check(helper, before > 100, "on cooldown, " + before);
			die(players.get(1));
			check(helper, before - BossInput.cooldown(2) == row[1], row[0] + " hunters: " + row[1] + " ticks less, got " + (before - BossInput.cooldown(2)));
			endRaid(helper);
		}
		helper.succeed();
	}

	/** 혼자면 목숨 +2, 둘이면 +1 */
	@GameTest
	public void fewHuntersGetMoreLives(GameTestHelper helper) {
		int[] extra = {2, 1, 0, 0};
		for (int hunters = 1; hunters <= 4; hunters++) {
			List<ServerPlayer> players = startRaid(helper, hunters);
			int lives = RaidState.get(helper.getLevel().getServer()).lives(players.get(1).getUUID());
			check(helper, lives == FAST.lives() + extra[hunters - 1], hunters + " hunters: got " + lives);
			endRaid(helper);
		}
		helper.succeed();
	}

	@GameTest
	public void boulderHitsCircle(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		LivingEntity centre = target(boss, 20, 0);
		LivingEntity edge = target(boss, 15.5, 0);
		LivingEntity outside = target(boss, 14.5, 0);
		press(boss, 2, 20, 0);
		float[] lost = lost(helper, 27, centre, edge, outside);
		check(helper, lost[0] == 0, "a telegraph comes first");
		lost = lost(helper, 3, centre, edge, outside);
		check(helper, lost[0] == 16 && lost[1] == 16 && lost[2] == 0, java.util.Arrays.toString(lost));
		endRaid(helper);
		helper.succeed();
	}

	/** 보스 공격의 25%는 방어력을 무시한다. 다른 공격은 그대로 */
	@GameTest
	public void bossHitsPierceArmor(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		LivingEntity target = target(boss, 8, 0);
		target.getAttribute(Attributes.ARMOR).setBaseValue(20);
		target.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(8);
		SiegeGiant.melee(boss, target, "giant_fist", 9);
		float lost = 200 - target.getHealth();
		check(helper, Math.abs(lost - 4.056F) < 0.01F, "2.25 + 6.75 through full diamond, got " + lost);
		target.setHealth(200);
		target.damageCooldownTime = 0;
		target.hurtServer(boss.level(), boss.damageSources().mobAttack(target(boss, 9, 0)), 9);
		lost = 200 - target.getHealth();
		check(helper, Math.abs(lost - 2.61F) < 0.01F, "others are stopped as before, got " + lost);
		endRaid(helper);
		helper.succeed();
	}

	/** 보스가 몸으로 때리는 공격은 근접 공격: 근접 피해 감소와 패링(드는 즉시 막기)이 통한다 */
	@GameTest
	public void bossPunchesAreMelee(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = plainBoss(helper, players);
		ServerPlayer hunter = players.get(1);
		vulnerable(hunter);
		hunter.snapTo(boss.getX() + 3, boss.getY(), boss.getZ(), 90, 0);
		hunter.setYHeadRot(90);
		hunter.getInventory().clearContent();
		hunter.getAttribute(com.mayhem.augment.ModAttributes.MELEE_RESIST).setBaseValue(0.08);
		SiegeGiant.melee(boss, hunter, "giant_fist", 10);
		float lost = hunter.getMaxHealth() - hunter.getHealth();
		check(helper, Math.abs(lost - 9.2F) < 0.01F, "8% less, got " + lost);
		hunter.getAttribute(com.mayhem.augment.ModAttributes.MELEE_RESIST).setBaseValue(0);
		hunter.setHealth(hunter.getMaxHealth());
		hunter.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
				new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHIELD));
		hunter.getAttribute(com.mayhem.augment.ModAttributes.SHIELD_PARRY).setBaseValue(1);
		hunter.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
		SiegeGiant.melee(boss, hunter, "giant_fist", 10);
		lost = hunter.getMaxHealth() - hunter.getHealth();
		check(helper, Math.abs(lost - 5F) < 0.01F, "a parry blocks at once, got " + lost);
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void shieldBlocksFist(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = plainBoss(helper, players);
		ServerPlayer hunter = players.get(1);
		vulnerable(hunter);
		hunter.snapTo(boss.getX() + 3, boss.getY(), boss.getZ(), 90, 0);
		hunter.setYHeadRot(90);
		hunter.getInventory().clearContent();
		hunter.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
				new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHIELD));
		hunter.getAttribute(com.mayhem.augment.ModAttributes.SHIELD_TRAINING).setBaseValue(1);
		hunter.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
		// 절반만 막고, 방패는 5초(방패 수련은 절반) 동안 쓸 수 없다
		SiegeGiant.melee(boss, hunter, "giant_fist", 8);
		float blocked = hunter.getMaxHealth() - hunter.getHealth();
		check(helper, !hunter.isUsingItem(), "the shield drops");
		int disabled = 0;
		while (hunter.getCooldowns().isOnCooldown(hunter.getMainHandItem()) && disabled < 200) {
			hunter.getCooldowns().tick();
			disabled++;
		}
		check(helper, disabled == 50, "disabled for " + disabled + " ticks");
		hunter.setHealth(hunter.getMaxHealth());
		SiegeGiant.melee(boss, hunter, "giant_fist", 8);
		float open = hunter.getMaxHealth() - hunter.getHealth();
		check(helper, open > 0 && Math.abs(blocked * 2 - open) < 0.01F, "blocked " + blocked + ", open " + open);
		// 방패가 무력화되지 않는 증강(수호자)은 그대로 지킨다
		hunter.setHealth(hunter.getMaxHealth());
		hunter.getAttribute(com.mayhem.augment.ModAttributes.SHIELD_UNBREAKABLE).setBaseValue(1);
		hunter.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
		SiegeGiant.melee(boss, hunter, "giant_fist", 8);
		check(helper, !hunter.getCooldowns().isOnCooldown(hunter.getMainHandItem()), "guardians keep the shield");
		check(helper, Math.abs(hunter.getMaxHealth() - hunter.getHealth() - blocked) < 0.01F, "still half");
		endRaid(helper);
		helper.succeed();
	}

	private static net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity supply(GameTestHelper helper, int index) {
		MinecraftServer server = helper.getLevel().getServer();
		BlockPos at = Arena.origin(RaidState.get(server).slot()).offset(ArenaDefinition.get(server, CANYON).orElseThrow().chests().get(index));
		return (net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity) helper.getLevel().getBlockEntity(at);
	}

	private static int count(net.minecraft.world.Container container, java.util.function.Predicate<net.minecraft.world.item.ItemStack> filter) {
		int count = 0;
		for (int i = 0; i < container.getContainerSize(); i++) {
			count += filter.test(container.getItem(i)) ? container.getItem(i).getCount() : 0;
		}
		return count;
	}

	/** 보급품마다 음식이 두 가지 이상, 토벌대 인원 × 3~5개, 블록은 나오면 10개부터 */
	@GameTest
	public void suppliesFeedEveryHunter(GameTestHelper helper) {
		List<ServerPlayer> players = sealRaid(helper, 3);
		for (int i = 0; i < 8; i++) {
			var chest = supply(helper, i);
			chest.unpackLootTable(players.get(1));
			int food = count(chest, s -> s.has(net.minecraft.core.component.DataComponents.FOOD));
			long kinds = java.util.stream.IntStream.range(0, chest.getContainerSize()).mapToObj(chest::getItem)
					.filter(s -> s.has(net.minecraft.core.component.DataComponents.FOOD)).map(net.minecraft.world.item.ItemStack::getItem).distinct().count();
			check(helper, food >= 9 && food <= 15 && kinds >= 2, "food in chest " + i + ": " + food + " of " + kinds + " kinds");
			check(helper, count(chest, s -> s.is(net.minecraft.world.item.Items.BOW) || s.is(net.minecraft.world.item.Items.CROSSBOW)) == 0, "no bows in chest " + i);
			int piles = 0;
			for (int slot = 0; slot < chest.getContainerSize(); slot++) {
				var stack = chest.getItem(slot);
				if (stack.is(net.minecraft.world.item.Items.COBBLESTONE) || stack.is(net.minecraft.world.item.Items.OAK_PLANKS)) {
					piles++;
					check(helper, stack.getCount() >= 10 && stack.getCount() <= 20, "blocks in chest " + i + ": " + stack);
				} else if (stack.is(net.minecraft.world.item.Items.ARROW)) {
					// 64개를 넘으면 나머지가 다른 칸에 남는다
					check(helper, count(chest, s -> s.is(net.minecraft.world.item.Items.ARROW)) >= 12, "arrows in chest " + i + ": " + stack);
				} else if (stack.isDamageableItem() && !stack.is(net.minecraft.world.item.Items.SHIELD)) {
					boolean armor = players.get(1).getEquipmentSlotForItem(stack).isArmor();
					check(helper, stack.isEnchanted() != armor, "only weapons are enchanted in chest " + i + ": " + stack);
				} else if (stack.has(net.minecraft.core.component.DataComponents.POTION_CONTENTS)) {
					check(helper, stack.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS).potion().isPresent(), "potion in chest " + i + ": " + stack);
				}
			}
			check(helper, piles <= 1, piles + " piles of blocks in chest " + i);
			check(helper, count(chest, s -> s.is(net.minecraft.world.item.Items.GOLDEN_APPLE) || s.is(net.minecraft.world.item.Items.ENDER_PEARL)) == 0,
					"no golden apples or pearls in chest " + i);
		}
		endRaid(helper);
		helper.succeed();
	}

	/** 페이즈가 바뀌면 이미 턴 보급품도 새로 채워진다. 장비는 첫 보급에만 있고, 남겨 둔 장비와 열지 않은 첫 보급은 그대로다 */
	@GameTest
	public void suppliesRefillOnEachPhase(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = plainBoss(helper, players);
		for (float health : new float[] {0.6F, 0.3F}) {
			var chest = supply(helper, 0);
			chest.unpackLootTable(players.get(1));
			chest.clearContent();
			chest.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIRT));
			chest.setItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
			tickRaid(helper, 1);
			check(helper, chest.getLootTable() == null, "nothing changes within a phase");
			boss.setHealth(boss.getMaxHealth() * health);
			tickRaid(helper, 1);
			chest = supply(helper, 0);
			check(helper, Arena.REFILL.equals(chest.getLootTable()), "refilled at " + health);
			check(helper, Arena.LOOT.equals(supply(helper, 1).getLootTable()), "an unopened first supply stays");
			chest.unpackLootTable(players.get(1));
			check(helper, count(chest, s -> s.is(net.minecraft.world.item.Items.DIRT)) == 0, "old items are gone");
			check(helper, count(chest, net.minecraft.world.item.ItemStack::isDamageableItem) == 1, "only the gear left behind");
			check(helper, count(chest, s -> s.has(net.minecraft.core.component.DataComponents.FOOD)) >= 1, "new food");
		}
		endRaid(helper);
		helper.succeed();
	}

	/** 결전 동안 5분마다 보급이 채워진다 */
	@GameTest
	public void suppliesRefillEveryFiveMinutes(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		RaidState raid = RaidState.get(helper.getLevel().getServer());
		raid.setSettings(RaidSettings.DEFAULT);
		var chest = supply(helper, 0);
		chest.unpackLootTable(players.get(1));
		tickRaid(helper, (int) (20 * 300 - 1 - raid.phaseTicks()));
		check(helper, raid.phase() == RaidPhase.FIGHT && supply(helper, 0).getLootTable() == null, "not yet at " + raid.phaseTicks());
		tickRaid(helper, 1);
		check(helper, Arena.REFILL.equals(supply(helper, 0).getLootTable()), "after five minutes");
		raid.setSettings(FAST);
		endRaid(helper);
		helper.succeed();
	}

	/** 보스전에서는 장비가 닳지 않는다. 내구도 증강은 방어력으로 바뀐다 */
	@GameTest
	public void gearDoesNotWearInARaid(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer hunter = players.get(1);
		var sword = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD);
		hunter.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, sword);
		sword.hurtAndBreak(5, hunter, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
		check(helper, sword.getDamageValue() == 0, "worn by " + sword.getDamageValue());
		double armor = hunter.getAttributeValue(Attributes.ARMOR);
		AugmentService.giveAugment(hunter, com.mayhem.Mayhem.id("armor_mender"), 1);
		check(helper, hunter.getAttributeValue(Attributes.ARMOR) == armor + 3, "armor " + armor + " -> " + hunter.getAttributeValue(Attributes.ARMOR));
		endRaid(helper);
		AugmentService.applyEffects(hunter);
		check(helper, hunter.getAttribute(Attributes.ARMOR).getModifiers().stream().noneMatch(m -> m.id().getPath().contains("armor_mender")),
				"only in a raid");
		hunter.getAttribute(com.mayhem.gear.Blacksmith.DURABILITY_SAVING).removeModifiers();
		sword.hurtAndBreak(5, hunter, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
		check(helper, sword.getDamageValue() == 5, "wears outside, " + sword.getDamageValue());
		helper.succeed();
	}

	/** 부활을 기다리는 동안 죽은 자리에 관전으로 묶인다 */
	@GameTest
	public void waitsWhereItDied(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		List<ServerPlayer> players = fightRaid(helper, 1);
		RaidSettings f = FAST;
		RaidState.get(server).setSettings(new RaidSettings(f.pickSeconds(), f.sealSeconds(), f.fightSeconds(), f.collapseSeconds(), f.lives(), 10,
				f.startTokens(), f.startFragments(), 100, 100));
		ServerPlayer hunter = players.get(1);
		Vec3 spot = BossRaid.centre(server).add(12, 0, 7);
		hunter.setPos(spot);
		hunter.setYRot(77);
		die(hunter);
		net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.AFTER_RESPAWN.invoker().afterRespawn(hunter, hunter, false);
		check(helper, hunter.gameMode.getGameModeForPlayer() == GameType.SPECTATOR && com.mayhem.combat.SpectatorHold.active(hunter), "held");
		check(helper, hunter.position().closerThan(spot, 0.1) && Math.abs(hunter.getYRot() - 77) < 0.1, "at " + hunter.position() + ", died at " + spot);
		int left = com.mayhem.raid.RaidNetworking.view(hunter).me().respawn();
		check(helper, left == 10, "shows the time left, " + left);
		endRaid(helper);
		helper.succeed();
	}

	/** 부활 대기 없이 바로 돌아온 토벌자 */
	private static ServerPlayer justBack(GameTestHelper helper, List<ServerPlayer> players) {
		RaidSettings f = FAST;
		RaidState.get(helper.getLevel().getServer()).setSettings(new RaidSettings(f.pickSeconds(), f.sealSeconds(), 900, f.collapseSeconds(), 5, 0,
				f.startTokens(), f.startFragments(), 100, 100));
		ServerPlayer hunter = players.get(1);
		vulnerable(hunter);
		die(hunter);
		net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.AFTER_RESPAWN.invoker().afterRespawn(hunter, hunter, false);
		hunter.setHealth(hunter.getMaxHealth());
		hunter.setAbsorptionAmount(0);
		return hunter;
	}

	/** 부활하면 소환 구역 안에서 10초 동안 피해·기절·밀치기를 모두 받지 않는다 */
	@GameTest
	public void safeInTheCampAfterRespawning(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = players.getFirst();
		ServerPlayer hunter = justBack(helper, players);
		float health = hunter.getHealth();
		for (int waited : new int[] {1, 98, 98}) {
			tickRaid(helper, waited);
			check(helper, !com.mayhem.raid.boss.SiegeGiant.melee(boss, hunter, "giant_fist", 9), "a punch lands");
			check(helper, !com.mayhem.raid.FixedDamage.deal(hunter, 2, boss, "dragon_breath"), "breath burns");
			com.mayhem.combat.Guards.loseHealth(hunter, 2, boss);
			hunter.setDeltaMovement(Vec3.ZERO);
			com.mayhem.raid.BossGuard.fling(hunter, boss.position(), 1, 0.5);
			com.mayhem.raid.BossGuard.push(hunter, boss.position(), 1, 0.5);
			check(helper, hunter.getHealth() == health && hunter.getDeltaMovement().lengthSqr() < 1e-6 && hunter.getActiveEffects().stream()
					.noneMatch(e -> e.getEffect().equals(net.minecraft.world.effect.MobEffects.SLOWNESS)), "hurt or thrown, " + hunter.getHealth());
		}
		tickRaid(helper, 4);
		check(helper, com.mayhem.raid.boss.SiegeGiant.melee(boss, hunter, "giant_fist", 9) && hunter.getHealth() < health, "only for 10 seconds");
		endRaid(helper);
		helper.succeed();
	}

	/** 소환 구역에서 나오면 바로 풀리고, 되돌아가도 다시 켜지지 않는다 */
	@GameTest
	public void leavingTheCampEndsTheProtection(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = players.getFirst();
		ServerPlayer hunter = justBack(helper, players);
		Vec3 camp = hunter.position();
		tickRaid(helper, 1);
		Vec3 out = BossRaid.centre(helper.getLevel().getServer()).subtract(camp).multiply(1, 0, 1).normalize();
		hunter.setPos(camp.add(out.scale(2)));
		tickRaid(helper, 1);
		check(helper, !com.mayhem.raid.boss.SiegeGiant.melee(boss, hunter, "giant_fist", 9), "still in the camp");
		hunter.setPos(camp.add(out.scale(10)));
		tickRaid(helper, 1);
		check(helper, com.mayhem.raid.boss.SiegeGiant.melee(boss, hunter, "giant_fist", 4), "out of the camp");
		hunter.setPos(camp);
		tickRaid(helper, 1);
		check(helper, com.mayhem.raid.boss.SiegeGiant.melee(boss, hunter, "giant_fist", 4), "not again");
		endRaid(helper);
		helper.succeed();
	}

	/** 보스를 공격하면 소환 구역 안에서도 바로 풀린다. 남아 있던 독이나 스스로 쏘는 포탑으로는 풀리지 않는다 */
	@GameTest
	public void attackingTheBossEndsTheProtection(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = plainBoss(helper, players);
		ServerPlayer hunter = justBack(helper, players);
		tickRaid(helper, 1);
		boss.setLastHurtByPlayer(hunter, 100);
		check(helper, boss.hurtServer(boss.level(), boss.damageSources().magic(), 2), "poison hurts the boss");
		var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(net.minecraft.world.entity.EntityTypes.ARROW, boss.level());
		arrow.setOwner(hunter);
		arrow.addTag(com.mayhem.raid.RaidBalance.TURRET_ARROW_TAG);
		boss.damageCooldownTime = 0;
		check(helper, boss.hurtServer(boss.level(), boss.damageSources().arrow(arrow, hunter), 5), "the turret hurts the boss");
		check(helper, !com.mayhem.raid.boss.SiegeGiant.melee(boss, hunter, "giant_fist", 4), "still protected");
		boss.damageCooldownTime = 0;
		check(helper, boss.hurtServer(boss.level(), boss.damageSources().playerAttack(hunter), 5), "the hunter strikes");
		check(helper, com.mayhem.raid.boss.SiegeGiant.melee(boss, hunter, "giant_fist", 4), "no longer protected");
		endRaid(helper);
		helper.succeed();
	}

	/** 판이 끝나면 무적도 남지 않는다. /kill은 막지 않는다 */
	@GameTest
	public void protectionEndsWithTheRaid(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer hunter = justBack(helper, players);
		tickRaid(helper, 1);
		check(helper, !hunter.hurtServer(hunter.level(), hunter.damageSources().magic(), 1), "protected");
		check(helper, hunter.hurtServer(hunter.level(), hunter.damageSources().genericKill(), 1), "not from /kill");
		endRaid(helper);
		tickRaid(helper, 1);
		hunter.damageCooldownTime = 0;
		check(helper, hunter.hurtServer(hunter.level(), hunter.damageSources().magic(), 1), "after the raid");
		helper.succeed();
	}

	/** 팀 HUD: 토벌대끼리만 보인다. 부활 대기·탈락·접속 끊김을 구분하고 탈락자는 맨 뒤 */
	@GameTest
	public void partyShowsHunters(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		List<ServerPlayer> players = fightRaid(helper, 4);
		RaidState.get(server).setSettings(new RaidSettings(3, 5, 10, 5, 2, 10, 7, 5, 100, 100));
		ServerPlayer viewer = players.get(1);
		check(helper, com.mayhem.game.PartyStatus.view(server, players.getFirst()).members().isEmpty(), "the boss sees no hunter health");
		check(helper, com.mayhem.game.PartyStatus.view(server, viewer).members().size() == 3, "the other three hunters");
		ServerPlayer waiting = players.get(2);
		die(waiting);
		net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.AFTER_RESPAWN.invoker().afterRespawn(waiting, waiting, false);
		die(players.get(3));
		tickRaid(helper, 1);
		die(players.get(3));
		players.get(4).connection.onDisconnect(new net.minecraft.network.DisconnectionDetails(net.minecraft.network.chat.Component.literal("test")));
		var members = com.mayhem.game.PartyStatus.view(server, viewer).members();
		var statuses = members.stream().map(com.mayhem.network.PartyPayload.Member::status).toList();
		check(helper, members.size() == 3 && statuses.containsAll(List.of(com.mayhem.network.PartyPayload.Status.WAITING,
				com.mayhem.network.PartyPayload.Status.OFFLINE)) && statuses.getLast() == com.mayhem.network.PartyPayload.Status.OUT, "statuses " + members);
		check(helper, members.stream().anyMatch(m -> m.status() == com.mayhem.network.PartyPayload.Status.WAITING && m.respawn() == 10 && m.lives() == 1),
				"respawn time " + members);
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void respawnsWithoutTheDeathScreen(GameTestHelper helper) {
		for (var level : helper.getLevel().getServer().getAllLevels()) {
			check(helper, level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.IMMEDIATE_RESPAWN), "in " + level.dimension());
		}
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

	// ---- 화면·관리자·결과 ----

	private static ServerPlayer admin(GameTestHelper helper) {
		return player(helper);
	}

	private static void admin(ServerPlayer admin, com.mayhem.network.AdminActionPayload.Action action, int value, String target) {
		com.mayhem.network.AdminNetworkingTestAccess.run(admin,
				new com.mayhem.network.AdminActionPayload(action, value, target, Optional.empty(), Optional.empty()));
	}

	@GameTest
	public void settingsOutOfRangeRejected(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		lobby(server);
		RaidState state = RaidState.get(server);
		state.setSettings(RaidSettings.DEFAULT);
		ServerPlayer admin = admin(helper);
		RaidSettings good = new RaidSettings(20, 120, 600, 90, 3, 10, 5, 4, 120, 80);
		for (RaidSettings bad : List.of(new RaidSettings(20, -1, 600, 90, 3, 10, 5, 4, 120, 80),
				new RaidSettings(20, 120, 600, 90, 0, 10, 5, 4, 120, 80))) {
			com.mayhem.network.AdminNetworkingTestAccess.run(admin, com.mayhem.network.AdminActionPayload.raid(bad));
			check(helper, state.settings().equals(RaidSettings.DEFAULT), "rejected " + bad);
		}
		com.mayhem.network.AdminNetworkingTestAccess.run(admin, com.mayhem.network.AdminActionPayload.raid(good));
		check(helper, state.settings().equals(good), "applied, got " + state.settings());
		GameState.get(server).start();
		com.mayhem.network.AdminNetworkingTestAccess.run(admin, com.mayhem.network.AdminActionPayload.raid(RaidSettings.DEFAULT));
		check(helper, state.settings().equals(good), "locked while running");
		state.setSettings(RaidSettings.DEFAULT);
		lobby(server);
		helper.succeed();
	}

	@GameTest
	public void adminSetsUpRaid(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		lobby(server);
		ServerPlayer admin = admin(helper);
		admin(admin, com.mayhem.network.AdminActionPayload.Action.SET_BATTLE_ROYALE, 1, "");
		admin(admin, com.mayhem.network.AdminActionPayload.Action.SET_BOSS_RAID, 1, "");
		check(helper, GameState.get(server).bossRaid() && !GameState.get(server).battleRoyale(), "raid mode on");
		admin(admin, com.mayhem.network.AdminActionPayload.Action.RAID_BOSS, 0, admin.getPlainTextName());
		admin.getInventory().clearContent();
		admin.getInventory().setItem(3, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.APPLE, 5));
		admin(admin, com.mayhem.network.AdminActionPayload.Action.RAID_KIT, 1, "");
		var view = com.mayhem.network.AdminNetworking.raidView(server);
		check(helper, view.on() && view.kitSize() == 1 && view.boss().equals(admin.getPlainTextName()), "view " + view);
		admin(admin, com.mayhem.network.AdminActionPayload.Action.RAID_BOSS, 0, "nobody_here");
		check(helper, RaidState.get(server).chosenBoss().isPresent(), "an unknown name changes nothing");
		admin(admin, com.mayhem.network.AdminActionPayload.Action.RAID_BOSS, 0, "");
		admin(admin, com.mayhem.network.AdminActionPayload.Action.RAID_KIT, 0, "");
		check(helper, RaidState.get(server).chosenBoss().isEmpty() && RaidState.get(server).kit().isEmpty(), "random boss, default kit");
		admin(admin, com.mayhem.network.AdminActionPayload.Action.SET_BOSS_RAID, 0, "");
		check(helper, !GameState.get(server).bossRaid(), "raid mode off");
		lobby(server);
		helper.succeed();
	}

	@GameTest
	public void presetKeepsRaidSettings(GameTestHelper helper) throws java.io.IOException {
		MinecraftServer server = helper.getLevel().getServer();
		GameState state = raid(server);
		RaidState raid = RaidState.get(server);
		com.mayhem.game.Presets.setDirectory(java.nio.file.Files.createTempDirectory("mayhem-raid-presets"));
		try {
			RaidSettings custom = new RaidSettings(20, 120, 600, 90, 3, 10, 5, 4, 120, 80);
			raid.setSettings(custom);
			raid.setKit(List.of(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.APPLE, 5)));
			check(helper, com.mayhem.game.Presets.save(server, "raid") == com.mayhem.game.Presets.Result.OK, "saved");
			state.setBossRaid(false);
			raid.setSettings(RaidSettings.DEFAULT);
			raid.setKit(List.of());
			check(helper, com.mayhem.game.Presets.load(server, "raid") == com.mayhem.game.Presets.Result.OK, "loaded");
			check(helper, state.bossRaid() && !state.battleRoyale(), "mode restored");
			check(helper, raid.settings().equals(custom), "settings restored, got " + raid.settings());
			check(helper, raid.kit().size() == 1 && raid.kit().getFirst().getCount() == 5, "kit restored");
			check(helper, com.mayhem.game.Presets.load(server, "@arena") == com.mayhem.game.Presets.Result.OK
					&& state.battleRoyale() && !state.bossRaid(), "a battle royale preset leaves raid mode");
			check(helper, com.mayhem.game.Presets.load(server, "@classic") == com.mayhem.game.Presets.Result.OK, "classic");
		} finally {
			raid.setSettings(RaidSettings.DEFAULT);
			raid.setKit(List.of());
			com.mayhem.augment.AugmentBans.get(server).set(List.of());
			com.mayhem.game.MatchSettings.get(server).setKit(List.of());
			state.setBattleRoyaleSettings(com.mayhem.game.BattleRoyaleSettings.DEFAULT);
			state.setTierWeights(com.mayhem.augment.TierWeights.DEFAULT);
			state.setXpRules(com.mayhem.augment.XpRules.DEFAULT);
			state.setFragmentRules(com.mayhem.augment.FragmentRules.DEFAULT);
			state.setMonsterRules(com.mayhem.monster.MonsterRules.DEFAULT);
			state.setClearSettings(com.mayhem.game.ClearSettings.DEFAULT);
			com.mayhem.game.Presets.setDirectory(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
					.resolve("mayhem").resolve("presets"));
			lobby(server);
		}
		helper.succeed();
	}

	@GameTest
	public void onlyBossCanPick(GameTestHelper helper) {
		RaidState raid = RaidState.get(helper.getLevel().getServer());
		List<ServerPlayer> players = startRaid(helper, 1);
		var pick = new com.mayhem.network.RaidActionPayload(Optional.of(GIANT));
		com.mayhem.raid.RaidNetworking.action(players.get(1), pick);
		check(helper, raid.phase() == RaidPhase.PICK, "a hunter cannot pick");
		com.mayhem.raid.RaidNetworking.action(players.getFirst(),
				new com.mayhem.network.RaidActionPayload(Optional.of(com.mayhem.Mayhem.id("nothing"))));
		check(helper, raid.phase() == RaidPhase.PICK, "not offered");
		com.mayhem.raid.RaidNetworking.action(players.getFirst(), pick);
		check(helper, raid.phase() != RaidPhase.PICK && raid.boss().equals(Optional.of(GIANT)), "the boss picks");
		Arena.finishJobs();
		com.mayhem.raid.RaidNetworking.action(players.getFirst(), com.mayhem.network.RaidActionPayload.READY);
		check(helper, BossRaid.readyCount() == 0, "the boss has nothing to get ready");
		com.mayhem.raid.RaidNetworking.action(players.get(1), com.mayhem.network.RaidActionPayload.READY);
		check(helper, BossRaid.readyCount() == 1, "the hunter is ready");
		endRaid(helper);
		helper.succeed();
	}

	/** 사람마다 볼 것만 간다 */
	@GameTest
	public void stateIsPerPlayer(GameTestHelper helper) {
		List<ServerPlayer> players = startRaid(helper, 1);
		ServerPlayer boss = players.getFirst();
		ServerPlayer hunter = players.get(1);
		ServerPlayer watcher = player(helper);
		var role = com.mayhem.network.RaidStatePayload.Role.class.getEnumConstants();
		var view = com.mayhem.raid.RaidNetworking.view(boss);
		check(helper, view.phase() == RaidPhase.PICK && view.seconds() == 3 && view.me().role() == role[2]
				&& view.me().offered().contains(GIANT), "boss picks " + view);
		check(helper, com.mayhem.raid.RaidNetworking.view(hunter).me().offered().isEmpty(), "hunters do not see the choices");
		BossRaid.pickBoss(boss, GIANT);
		Arena.finishJobs();
		BossRaid.ready(hunter);
		view = com.mayhem.raid.RaidNetworking.view(hunter);
		check(helper, view.phase() == RaidPhase.SEAL && view.me().ready() && view.ready() == 1 && view.hunters() == 1, "ready " + view);
		tickRaid(helper, 1);
		com.mayhem.raid.RaidTestAccess.skipCutscene(boss);
		press(boss, 0, 0, 10);
		SiegeGiant.broke(boss, 25);
		view = com.mayhem.raid.RaidNetworking.view(boss);
		check(helper, view.phase() == RaidPhase.FIGHT && view.boss().id().equals(Optional.of(GIANT))
				&& view.boss().maxHealth() == boss.getMaxHealth() && view.boss().health() == boss.getHealth() && view.boss().armor() == 2,
				"boss bar " + view);
		check(helper, view.me().skills().size() == 4 && view.me().skills().getLast().id().equals("giant_leap") && view.me().skills().getFirst().id().equals("giant_charge")
				&& view.me().skills().getFirst().remaining() > 0 && view.me().skills().get(1).remaining() == 0, "cooldowns " + view.me());
				check(helper, view.me().basic().filter(basic -> basic.id().equals("giant_fist") && basic.cooldown() == 33).isPresent(), "basic attack " + view.me());
		view = com.mayhem.raid.RaidNetworking.view(hunter);
		check(helper, view.me().role() == role[1] && view.me().lives() == 4 && view.me().skills().isEmpty(), "hunter " + view.me());
		check(helper, com.mayhem.raid.RaidNetworking.view(watcher).me().role() == role[0], "late player watches");
		endRaid(helper);
		check(helper, com.mayhem.raid.RaidNetworking.view(hunter).equals(com.mayhem.network.RaidStatePayload.INACTIVE), "nothing afterwards");
		helper.succeed();
	}

	/** 이긴 쪽 먼저, 토벌대는 보스에게 준 피해 순 */
	@GameTest
	public void resultRanksByBossDamage(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		List<ServerPlayer> players = fightRaid(helper, 3);
		GameState state = GameState.get(server);
		float[] dealt = {500, 10, 90, 40};
		for (int i = 0; i < 4; i++) {
			float amount = dealt[i];
			String name = "raider" + i;
			state.updateStats(players.get(i).getUUID(), name, s -> s.addDealt(amount, "w|minecraft:bow"));
		}
		// 결과의 이름은 접속 중인 이름이라 피해량으로 순서를 본다
		var result = com.mayhem.game.GameResults.build(server, net.minecraft.network.chat.Component.literal("end"));
		check(helper, result.boss().isPresent(), "raid result names the boss");
		List<Float> order = result.players().stream().map(e -> e.combat().damageDealt()).toList();
		check(helper, order.equals(List.of(500F, 90F, 40F, 10F)), "by damage, got " + order);
		endRaid(helper);
		helper.succeed();
	}

	/** 이전 형식으로 저장된 기록은 요약만 보인다 */
	@GameTest
	public void oldHistoryStillLists(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		var current = com.mayhem.game.GameHistory.get(server);
		var ops = server.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
		var old = com.google.gson.JsonParser.parseString("""
				{"next_id": 8, "games": [{"id": 7, "ended_at": 1, "battle_royale": true, "duration": 1200, "headline": "old game",
				"winners": ["a"], "players": 2, "format": 1, "data": [1, 2, 3]}]}""");
		server.getDataStorage().set(com.mayhem.game.GameHistory.TYPE,
				com.mayhem.game.GameHistory.TYPE.codec().parse(ops, old).getOrThrow());
		var list = com.mayhem.game.GameHistory.summaries(server);
		check(helper, list.size() == 1 && list.getFirst().id() == 7 && !list.getFirst().detail() && !list.getFirst().bossRaid(), "summary only " + list);
		check(helper, com.mayhem.game.GameHistory.detail(server, 7) == null, "no detail");
		server.getDataStorage().set(com.mayhem.game.GameHistory.TYPE, current);
		helper.succeed();
	}

	// ---- 모습(동작·단계 동기화) ----

	private static String action(ServerPlayer boss) {
		com.mayhem.raid.BossAction action = boss.getAttached(BossBody.ACTION);
		return action == null ? "none" : action.name() + " " + action.ticks();
	}

	/** 동작은 예고와 함께 시작하고, 타격 시점은 예고가 다 차는 때다 */
	@GameTest
	public void bossActionsFollowTelegraphs(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		check(helper, action(boss).startsWith("roar"), "roars when the seal breaks, got " + action(boss));
		List<String> fists = new java.util.ArrayList<>();
		aimAt(boss, 0, 5, true);
		for (int i = 0; i < 3; i++) {
			tickRaid(helper, 1);
			fists.add(action(boss));
			for (int t = 0; t < 43; t++) {
				aimAt(boss, 0, 5, true);
				tickRaid(helper, 1);
			}
		}
		aimAt(boss, 0, 5, false);
		check(helper, fists.equals(List.of("giant_fist 17", "giant_fist 17", "giant_slam 23")), "fists " + fists);
		tickRaid(helper, 22);
		press(boss, 1, 0, 8);
		check(helper, action(boss).equals("giant_upheaval 16"), "upheaval, got " + action(boss));
		tickRaid(helper, 40);
		press(boss, 2, 0, 8);
		check(helper, action(boss).equals("giant_boulder 28"), "boulder, got " + action(boss));
		tickRaid(helper, 40);
		press(boss, 0, 8, 0);
		check(helper, action(boss).equals("giant_charge 33"), "charge, got " + action(boss));
		tickRaid(helper, 40);
		check(helper, action(boss).equals("giant_charge 33"), "still charging, got " + action(boss));
		tickRaid(helper, 40);
		check(helper, action(boss).equals("giant_charge_end 0"), "charge over, got " + action(boss));
		press(boss, 0, 8, 0);
		BossGuard.stun(boss, 60);
		check(helper, action(boss).equals("stun 60"), "stunned, got " + action(boss));
		endRaid(helper);
		check(helper, !boss.hasAttached(BossBody.ACTION), "nothing left after the raid");
		helper.succeed();
	}

	/** 페이즈가 바뀌면 모두에게 보이고, 하던 공격은 끊긴다. 다시 접속해도 모습이 남는다. */
	@GameTest
	public void bossStageIsVisible(GameTestHelper helper) {
		ServerPlayer boss = giant(helper);
		check(helper, boss.getAttachedOrElse(BossBody.STAGE, 0) == 0, "first phase");
		tickRaid(helper, 30);
		BossBody.endAct(boss, "roar");
		boss.setHealth(boss.getMaxHealth() * 0.6F);
		tickRaid(helper, 1);
		check(helper, boss.getAttachedOrElse(BossBody.STAGE, 0) == 1 && action(boss).equals("phase 80"),
				"second phase with a roar, got " + boss.getAttached(BossBody.STAGE) + " " + action(boss));
		tickRaid(helper, 80);
		press(boss, 1, 0, 8);
		check(helper, Telegraphs.casting(boss), "attacking");
		boss.setHealth(boss.getMaxHealth() * 0.3F);
		tickRaid(helper, 1);
		check(helper, boss.getAttachedOrElse(BossBody.STAGE, 0) == 2 && action(boss).equals("phase 80") && !Telegraphs.casting(boss),
				"third phase cuts the attack, got " + action(boss));
		boss.connection.onDisconnect(new net.minecraft.network.DisconnectionDetails(net.minecraft.network.chat.Component.literal("test")));
		ServerPlayer back = rejoin(helper, boss);
		tickRaid(helper, 1);
		check(helper, back.getAttachedOrElse(BossBody.STAGE, 0) == 2, "still broken after a rejoin, got " + back.getAttached(BossBody.STAGE));
		endRaid(helper);
		check(helper, !back.hasAttached(BossBody.STAGE), "nothing left after the raid");
		helper.succeed();
	}

	@GameTest
	public void sealedBossRests(GameTestHelper helper) {
		List<ServerPlayer> players = startRaid(helper, 1);
		BossRaid.pickBoss(players.getFirst(), GIANT);
		Arena.finishJobs();
		check(helper, action(players.getFirst()).startsWith("sealed"), "sealed, got " + action(players.getFirst()));
		endRaid(helper);
		helper.succeed();
	}
}
