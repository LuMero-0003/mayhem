package com.mayhem.raid;

import com.mayhem.Mayhem;
import com.mayhem.ServerMemory;
import com.mayhem.augment.AugmentService;
import com.mayhem.combat.SpectatorHold;
import com.mayhem.game.BrArena;
import com.mayhem.game.ClearService;
import com.mayhem.game.GamePhase;
import com.mayhem.game.GameResults;
import com.mayhem.game.GameState;
import com.mayhem.network.RaidRollPayload;
import com.mayhem.game.PlayerReset;
import com.mayhem.raid.boss.EndCrystals;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 보스전(1 vs ALL) 한 판의 진행: 보스 고르기 → 전투맵 놓기 → 봉인 → 결전 → 붕괴 → 결과 → 원래 월드.
 * 시간은 모두 tick마다 {@link #tick}에서 센다. 승패는 그 tick의 사망이 모두 처리된 뒤 한 번만 정한다(동시 사망 = 토벌대 승리).
 */
public final class BossRaid {
	public static final int CHOICES = 3;
	/** 보스가 나간 뒤 기다리는 시간 */
	public static final int BOSS_ABSENT_TICKS = 20 * 60;
	/** 결과가 나온 뒤 원래 월드로 돌아가기까지 */
	private static final int RETURN_TICKS = 20 * 10;
	/** 붕괴가 끝났을 때 남는 바닥 반지름 */
	private static final double COLLAPSE_RADIUS = 11;
	/** 붕괴는 가장자리 배리어 바깥에서 시작한다 */
	private static final double COLLAPSE_FROM = 7;
	private static final float FALL_DAMAGE = 6F;
	private static final int LEVITATE_TICKS = 40;
	/** 결전 동안 보급이 다시 채워지는 간격(페이즈가 바뀔 때와 따로) */
	private static final int RESUPPLY_TICKS = 20 * 60 * 5;
	private static final int FULL_FOOD = 20;
	private static final String SPECTATING = "mayhem_raid_spectator";

	private static final Set<UUID> READY = ServerMemory.set();
	/** 이 판의 시작 보상과 기본템을 받은 토벌자. 서버가 꺼지면 판이 무효라 저장하지 않는다 */
	private static final Set<UUID> STARTED = ServerMemory.set();
	/** 접속이 끊긴 참가자 → 끊겨 있던 tick */
	private static final Map<UUID, Integer> ABSENT = ServerMemory.map();
	private static final Map<UUID, Integer> DEAD = ServerMemory.map();
	private static final List<Identifier> OFFERED = ServerMemory.list();

	private record Fallen(Vec3 at, float yRot, float xRot) {
	}

	/** 부활을 기다리는 동안 머물 자리: 죽은 곳과 보던 방향 */
	private static final Map<UUID, Fallen> FALLEN = ServerMemory.map();
	/** 봉인 사슬(클라이언트 SealChains, 7.6칸) 안에는 들어갈 수 없다 */
	private static final double SEAL_RADIUS = 8.5;
	private static final int REPEL_TICKS = 4;
	/** 이만큼 밀어도 나가지 못하면 진지로 */
	private static final int REPEL_LIMIT = 40;
	private static final Map<UUID, Integer> REPELLED = ServerMemory.map();
	private static boolean bossDead;
	/** 시작 컷씬을 보여 주었다(봉인될 때 보스가 나가 있으면 돌아왔을 때) */
	private static boolean introduced;
	/** 결과가 나온 뒤 원래 월드로 돌아가기까지 남은 tick. 0이면 없음 */
	private static int returning;

	private BossRaid() {
	}

	public static void register() {
		BossRegistry.register();
		RaidJobs.register();
		RaidSupport.register();
		BossBody.init();
		RespawnGuard.register();
		Telegraphs.register();
		BreathPatches.register();
		BossInput.register();
		BossSkills.init();
		RaidNetworking.register();
		RaidCutscenes.register();
		ServerMemory.onStop(BossRaid::forget);
		ServerTickEvents.END_SERVER_TICK.register(BossRaid::tick);
		ServerLifecycleEvents.SERVER_STARTED.register(BossRaid::recover);
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer player) {
				onDeath(player);
			}
		});
		// 보스는 죽는 대신 그 자리에서 무너진 채 남는다
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> !(entity instanceof ServerPlayer player)
				|| !fall(player, source));
		// 싸움이 시작되기 전과 컷씬 동안, 결과가 나온 뒤에는 참가자가 다치지 않는다(/kill 제외)
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !(entity instanceof ServerPlayer player)
				|| source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !preparing(player) && !watching(player));
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !RespawnGuard.active(entity));
		ServerPlayerEvents.AFTER_RESPAWN.register(Mayhem.AFTER_COPY, (oldPlayer, newPlayer, alive) -> {
			if (!alive) {
				onRespawn(newPlayer);
			}
		});
		// 새 게임 초기화(Mayhem의 접속 처리)가 끝난 뒤에: 먼저 주면 시작 보상이 지워진다
		ServerPlayerEvents.JOIN.addPhaseOrdering(net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE, Mayhem.AFTER_COPY);
		ServerPlayerEvents.JOIN.register(Mayhem.AFTER_COPY, BossRaid::onJoin);
		net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) ->
				player instanceof ServerPlayer user && !user.isSecondaryUseActive() && refusesStation(user, level.getBlockState(hit.getBlockPos()).getBlock())
						? net.minecraft.world.InteractionResult.FAIL : net.minecraft.world.InteractionResult.PASS);
	}

	private static void forget() {
		READY.clear();
		STARTED.clear();
		ABSENT.clear();
		DEAD.clear();
		FALLEN.clear();
		REPELLED.clear();
		OFFERED.clear();
		bossDead = false;
		introduced = false;
		returning = 0;
		RaidCutscenes.skip();
		Telegraphs.cancelAll();
		BreathPatches.clear();
		BossBody.forget();
		BossGuard.forget();
		BossInput.forget();
		BossSkills.forget();
		RaidJobs.forget();
		RaidSupport.forget();
		RaidRefill.forget();
		roll = null;
		jobsDone = 0;
	}

	public static boolean running(MinecraftServer server) {
		return RaidState.get(server).phase() != RaidPhase.NONE;
	}

	private static boolean preparing(ServerPlayer player) {
		RaidState raid = RaidState.get(player.level().getServer());
		return raid.phase() != RaidPhase.NONE && !raid.phase().fighting() && raid.participant(player.getUUID());
	}

	private static boolean watching(ServerPlayer player) {
		return (RaidCutscenes.running() || returning > 0) && player.level() == Arena.level(player.level().getServer())
				&& (BossGuard.isBoss(player) || RaidState.get(player.level().getServer()).participant(player.getUUID()));
	}

	/** 이번 판의 보스가 쓰러졌다 */
	static boolean bossDown() {
		return bossDead;
	}

	/** 보스가 마지막 피해를 받았다: 처치·사망은 그대로 기록하되 몸은 체력 1로 남겨 무너지는 모습을 보여 준다. @return 죽음을 막았으면 true */
	private static boolean fall(ServerPlayer boss, net.minecraft.world.damagesource.DamageSource source) {
		MinecraftServer server = boss.level().getServer();
		if (!BossGuard.isBoss(boss) || returning == 0
				&& (!RaidTeams.fighting(server) || GameState.get(server).phase() != GamePhase.RUNNING)) {
			return false;
		}
		boss.setHealth(1);
		if (!bossDead && returning == 0) {
			server.getPlayerList().broadcastSystemMessage(boss.getCombatTracker().getDeathMessage(), false);
			if (source.getEntity() != null) {
				net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.invoker()
						.afterKilledOtherEntity(boss.level(), source.getEntity(), boss, source);
			}
			// onDeath가 bossDead를 켠다
			ServerLivingEntityEvents.AFTER_DEATH.invoker().afterDeath(boss, source);
		}
		return true;
	}

	/** 시작할 수 없는 이유. 시작할 수 있으면 비어 있다. */
	public static Optional<Component> problem(MinecraftServer server, List<ServerPlayer> players) {
		if (players.size() < 2) {
			return Optional.of(Component.translatable("mayhem.raid.need_players"));
		}
		if (Arena.level(server) == null || BossRegistry.ids(server).isEmpty()) {
			return Optional.of(Component.translatable("mayhem.raid.no_arena"));
		}
		return Optional.empty();
	}

	/** 게임 시작 직후(플레이어 초기화 뒤). chosenBoss가 없거나 참가자가 아니면 무작위. @return 시작하지 못했으면 false */
	public static boolean start(MinecraftServer server, List<ServerPlayer> players, @Nullable UUID chosenBoss) {
		if (problem(server, players).isPresent()) {
			return false;
		}
		RaidState raid = RaidState.get(server);
		clearMap(server);
		server.getPlayerList().getPlayers().forEach(BossBody::remove);
		forget();
		Map<UUID, String> names = new LinkedHashMap<>();
		players.forEach(p -> names.put(p.getUUID(), p.getPlainTextName()));
		boolean chosen = chosenBoss != null && names.containsKey(chosenBoss);
		UUID boss = chosen ? chosenBoss : players.get(server.overworld().getRandom().nextInt(players.size())).getUUID();
		raid.begin(boss, names);
		List<Identifier> bosses = new ArrayList<>(BossRegistry.ids(server));
		Util.shuffle(bosses, server.overworld().getRandom());
		OFFERED.addAll(bosses.subList(0, Math.min(CHOICES, bosses.size())));
		for (ServerPlayer player : players) {
			player.setGameMode(GameType.SURVIVAL);
		}
		Mayhem.LOGGER.info("Boss raid started: boss {}, {} hunters", names.get(boss), names.size() - 1);
		roll = new RaidRollPayload(names.values().stream().limit(256).toList(), names.get(boss), !chosen);
		for (ServerPlayer player : players) {
			if (ServerPlayNetworking.canSend(player, RaidRollPayload.TYPE)) {
				ServerPlayNetworking.send(player, roll);
			}
		}
		return true;
	}

	/** 보스 플레이어를 정하는 연출: 도는 시간과 결과를 보여 주는 시간(tick). 클라이언트 BossRollOverlay와 맞춘다 */
	public static final int ROLL_SPIN_TICKS = 70;
	public static final int ROLL_SHOW_TICKS = 50;
	private static @Nullable RaidRollPayload roll;
	/** 모두 고른 뒤 토벌대 카드를 보여 주는 시간 */
	private static final int JOBS_DONE_TICKS = 60;
	private static int jobsDone;

	/** 지금 보이는 룰렛. 끝났으면 null */
	public static @Nullable RaidRollPayload roll() {
		return roll;
	}

	/** 룰렛이 끝났다: 보스를 알리고 보스에게 고르게 한다 */
	static void endRoll(MinecraftServer server) {
		RaidState raid = RaidState.get(server);
		if (raid.phase() == RaidPhase.ROLL) {
			roll = null;
			raid.setPhase(RaidPhase.PICK);
			announce(server, Component.translatable("mayhem.raid.boss_is", raid.bossId().map(raid::name).orElse("")), null);
		}
	}

	/** 직업을 다 골랐거나 시간이 다 됐다: 전장으로 */
	static void endJobs(MinecraftServer server) {
		if (RaidState.get(server).phase() == RaidPhase.JOBS) {
			build(server);
		}
	}

	/** 직업을 고르는 중인 접속자가 없고 토벌대가 서로의 카드를 볼 시간이 지났는지 */
	private static boolean jobsSettled(MinecraftServer server) {
		if (RaidTeams.hunters(server).stream().anyMatch(RaidJobs::choosing)) {
			jobsDone = 0;
			return false;
		}
		return ++jobsDone >= JOBS_DONE_TICKS;
	}

	/** 전장으로 떠나기까지 남은 tick */
	static int jobTicksLeft(MinecraftServer server) {
		int choosing = RaidTeams.hunters(server).stream().mapToInt(RaidJobs::ticksLeft).max().orElse(0);
		return choosing > 0 ? choosing : JOBS_DONE_TICKS - jobsDone;
	}

	/** 보스에게 제시한 보스 증강 */
	public static List<Identifier> offered() {
		return List.copyOf(OFFERED);
	}

	/** 보스 플레이어가 제시된 것 중 하나를 고른다. */
	public static boolean pickBoss(ServerPlayer player, Identifier id) {
		MinecraftServer server = player.level().getServer();
		RaidState raid = RaidState.get(server);
		if (raid.phase() != RaidPhase.PICK || !RaidTeams.isBoss(server, player.getUUID()) || !OFFERED.contains(id)) {
			return false;
		}
		decide(server, id);
		return true;
	}

	/** 보스가 정해졌다: 토벌대가 직업을 고른 뒤 전장으로 */
	private static void decide(MinecraftServer server, Identifier id) {
		RaidState raid = RaidState.get(server);
		raid.setBoss(id);
		if (!RaidJobs.enabled(server)) {
			build(server);
			return;
		}
		raid.setPhase(RaidPhase.JOBS);
		RaidTeams.hunters(server).forEach(RaidJobs::invite);
	}

	private static void build(MinecraftServer server) {
		RaidState raid = RaidState.get(server);
		Identifier id = raid.boss().orElseThrow();
		raid.setPhase(RaidPhase.BUILD);
		raid.setMapPlaced(true);
		int game = GameState.get(server).gameId();
		int slot = raid.slot();
		Arena.place(server, BossRegistry.get(server, id).orElseThrow().arena(), slot, ok -> {
			// 놓는 동안 판이 취소됐으면(대기실 복귀) 아무것도 하지 않는다. 맵은 그때 지우기로 예약돼 있다
			if (GameState.get(server).gameId() != game || raid.phase() != RaidPhase.BUILD || raid.slot() != slot) {
				return;
			}
			if (ok) {
				seal(server);
			} else {
				abort(server, Component.translatable("mayhem.raid.no_arena"));
			}
		});
	}

	private static void seal(MinecraftServer server) {
		RaidState raid = RaidState.get(server);
		raid.setPhase(RaidPhase.SEAL);
		embody(server);
		EndCrystals.plant(server);
		RaidTeams.boss(server).ifPresent(BossRaid::toCentre);
		List<ServerPlayer> hunters = RaidTeams.hunters(server);
		for (int i = 0; i < hunters.size(); i++) {
			ServerPlayer hunter = hunters.get(i);
			toCamp(hunter, i);
			grantStart(hunter);
		}
		announce(server, Component.translatable("mayhem.raid.sealed", raid.settings().sealSeconds()), null);
		RaidTeams.boss(server).ifPresent(BossRaid::introduce);
	}

	private static void introduce(ServerPlayer boss) {
		if (!introduced) {
			introduced = true;
			RaidCutscenes.play(boss, RaidCutscenes.Kind.INTRO);
		}
	}

	/** 지금 게임에서 나올 수 있는 증강인지: 보스전이면 보스전에서 뺀 것과 이 보스에게 쓸모없는 것을 거른다 */
	public static boolean allows(MinecraftServer server, Identifier id, com.mayhem.augment.AugmentDefinition augment) {
		return !GameState.get(server).bossRaid()
				|| augment.bossRaid() && definition(server).map(def -> !def.immunity().excludedAugments().contains(id)).orElse(true);
	}

	/** 고른 직업의 증강·장비와 선택권·조각. 아직 고르지 못한 사람(나가 있던 사람)은 직업 카드부터. 돌아온 사람은 돌아왔을 때 받는다(판마다 한 번) */
	private static void grantStart(ServerPlayer hunter) {
		MinecraftServer server = hunter.level().getServer();
		if (!STARTED.add(hunter.getUUID())) {
			return;
		}
		if (RaidJobs.enabled(server)) {
			if (RaidJobs.id(hunter).isPresent()) {
				RaidJobs.begin(hunter);
			} else {
				RaidJobs.invite(hunter);
			}
			return;
		}
		grantTokens(hunter);
		List<ItemStack> kit = RaidState.get(server).kit();
		BrArena.giveKit(hunter, kit.isEmpty() ? defaultKit() : kit);
	}

	/** 시작 선택권과 조각 */
	static void grantTokens(ServerPlayer hunter) {
		RaidSettings settings = RaidState.get(hunter.level().getServer()).settings();
		AugmentService.grantTokens(hunter, settings.startTokens());
		AugmentService.addFragments(hunter, settings.startFragments());
	}

	/** 직업이 없을 때(데이터팩이 직업을 모두 뺐을 때)의 기본 구성(임시): 철 장비, 활, 방패, 짓는 블록, 음식 */
	static List<ItemStack> defaultKit() {
		return List.of(new ItemStack(Items.IRON_HELMET), new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.IRON_LEGGINGS),
				new ItemStack(Items.IRON_BOOTS), new ItemStack(Items.IRON_SWORD), new ItemStack(Items.IRON_AXE),
				new ItemStack(Items.BOW), new ItemStack(Items.SHIELD), new ItemStack(Items.ARROW, 32),
				new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.OAK_PLANKS, 64),
				new ItemStack(Items.COOKED_BEEF, 16));
	}

	/** 토벌자가 준비를 마쳤다(다시 누르면 취소). 접속 중인 토벌대 전원이 준비하면 봉인이 풀린다. */
	public static void ready(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		RaidState raid = RaidState.get(server);
		if (raid.phase() == RaidPhase.SEAL && raid.hunter(player.getUUID()) && !RaidJobs.choosing(player) && !READY.remove(player.getUUID())) {
			READY.add(player.getUUID());
		}
	}

	public static boolean isReady(UUID player) {
		return READY.contains(player);
	}

	public static int readyCount() {
		return READY.size();
	}

	/** 봉인 해제. 인원 보정은 이 순간의 토벌자 수로 정한다. */
	static void onUnseal(MinecraftServer server) {
		RaidJobs.settle(server);
		RaidState raid = RaidState.get(server);
		raid.setPhase(RaidPhase.FIGHT);
		// 고른 증강으로 최대 체력이 늘었어도 가득 찬 체력으로 시작한다
		RaidTeams.hunters(server).stream().filter(ServerPlayer::isAlive).forEach(hunter -> hunter.setHealth(hunter.getMaxHealth()));
		embody(server);
		RaidTeams.boss(server).ifPresent(BossRaid::freeSpace);
		announce(server, Component.translatable("mayhem.raid.unsealed"), null);
		RaidTeams.boss(server).ifPresent(boss -> BossBody.perform(boss, BossAction.UNSEAL, RaidCutscenes.Kind.UNSEAL));
	}

	/** 지금 토벌자 수와 이 보스, 설정에 맞춘 보정 */
	static RaidScaling.Row scaling(MinecraftServer server) {
		RaidSettings settings = RaidState.get(server).settings();
		RaidScaling.Row table = RaidScaling.row(RaidTeams.hunterCount(server));
		float health = table.health() * definition(server).map(def -> def.body().health()).orElse(1F);
		return table.withHealth(health * settings.healthPercent() / 100F * RaidScaling.timeScale(settings.fightSeconds()));
	}

	/** 보스의 몸을 지금 토벌자 수에 맞춰 입힌다 */
	private static void embody(MinecraftServer server) {
		RaidScaling.Row row = scaling(server);
		RaidTeams.boss(server).ifPresentOrElse(boss -> definition(server).ifPresent(def -> BossBody.apply(boss, def, row)),
				() -> BossBody.reserve(row));
	}

	/** 이번 판의 보스 */
	public static Optional<BossDefinition> definition(MinecraftServer server) {
		return RaidState.get(server).boss().flatMap(id -> BossRegistry.get(server, id));
	}

	/** 봉인된 보스를 블록으로 가둬 놓았으면 걷어낸다 */
	private static void freeSpace(ServerPlayer boss) {
		BlockPos at = boss.blockPosition();
		for (BlockPos pos : BlockPos.betweenClosed(at.offset(-4, 0, -4), at.offset(4, 9, 4))) {
			if (!Arena.isProtected(boss.level(), pos) && !boss.level().getBlockState(pos).isAir()) {
				boss.level().destroyBlock(pos.immutable(), true, boss);
			}
		}
	}

	/** END_SERVER_TICK마다. 테스트는 직접 부른다. */
	public static void tick(MinecraftServer server) {
		BossGuard.tick();
		RaidCutscenes.tick();
		RespawnGuard.tick(RaidState.get(server).phase().fighting());
		if (returning > 0 && --returning == 0) {
			sendHome(server);
			clearMap(server);
		}
		RaidState raid = RaidState.get(server);
		if (raid.phase() == RaidPhase.NONE) {
			return;
		}
		if (!GameState.get(server).bossRaid() || GameState.get(server).phase() != GamePhase.RUNNING) {
			onReset(server);
			return;
		}
		long ticks = raid.tickPhase();
		RaidSettings settings = raid.settings();
		tickAbsent(server, raid);
		switch (raid.phase()) {
			case ROLL -> {
				if (ticks >= ROLL_SHOW_TICKS + (roll != null && roll.spin() ? ROLL_SPIN_TICKS : 0)) {
					endRoll(server);
				}
			}
			case JOBS -> {
				RaidJobs.tick(server);
				if (jobsSettled(server)) {
					endJobs(server);
				}
			}
			case PICK -> {
				if (ticks >= settings.pickSeconds() * 20L) {
					Identifier id = Util.getRandom(OFFERED, server.overworld().getRandom());
					announce(server, Component.translatable("mayhem.raid.pick.timeout", Component.translatable("boss." + id.getNamespace() + "." + id.getPath())), null);
					decide(server, id);
				}
			}
			case SEAL -> {
				holdBoss(server);
				if (ticks % REPEL_TICKS == 0) {
					repel(server);
				}
				List<ServerPlayer> hunters = RaidTeams.hunters(server);
				// 준비하는 동안에는 배고프지 않다
				for (ServerPlayer hunter : hunters) {
					hunter.getFoodData().setFoodLevel(FULL_FOOD);
					hunter.getFoodData().setSaturation(Math.max(hunter.getFoodData().getSaturationLevel(), 5));
				}
				if (ticks >= settings.sealSeconds() * 20L
						|| !hunters.isEmpty() && hunters.stream().allMatch(h -> READY.contains(h.getUUID()))) {
					onUnseal(server);
				}
			}
			case FIGHT -> {
				if (ticks >= settings.fightSeconds() * 20L) {
					raid.setPhase(RaidPhase.COLLAPSE);
					announce(server, Component.translatable("mayhem.raid.collapse"), Component.translatable("mayhem.raid.collapse.title"));
				} else if (ticks % RESUPPLY_TICKS == 0) {
					Arena.restock(raid.slot());
					announce(server, Component.translatable("mayhem.raid.resupply"), null);
				}
			}
			case COLLAPSE -> collapse(server, raid, ticks);
			default -> {
			}
		}
		if (raid.phase().inArena()) {
			RaidJobs.tick(server);
			RaidSupport.tick(server);
			RaidRefill.tick(server);
			keepInside(server, raid);
			// 나갔다 돌아온 보스(접속 처리가 모두 끝난 뒤)
			RaidTeams.boss(server).ifPresent(boss -> {
				definition(server).ifPresent(def -> BossBody.restore(boss, def));
				if (raid.phase() == RaidPhase.SEAL) {
					introduce(boss);
				}
			});
			BossBody.tick(server);
		}
		if (raid.phase().fighting()) {
			levitate(server, ticks);
			Telegraphs.tick();
			BreathPatches.tick();
			BossSkills.tick();
			EndCrystals.tick(server);
			com.mayhem.raid.boss.EnderDragon.tick(server);
			BossInput.tick(server);
			tickDead(server, raid);
			decide(server, raid);
		}
	}

	/** 맵 기믹: 일정 시간마다 토벌대가 1초 동안 떠오른다 */
	private static void levitate(MinecraftServer server, long ticks) {
		int every = arena(server).map(ArenaDefinition::levitateSeconds).orElse(0) * 20;
		if (every == 0 || ticks == 0 || ticks % every != 0) {
			return;
		}
		for (ServerPlayer hunter : RaidTeams.hunters(server)) {
			if (hunter.level() == Arena.level(server) && hunter.isAlive() && !hunter.isSpectator()) {
				hunter.addEffect(new MobEffectInstance(MobEffects.LEVITATION, LEVITATE_TICKS, 1));
			}
		}
	}

	/** 봉인된 보스를 묶은 사슬 안의 토벌자를 밀어낸다. 갇혀서 나가지 못하면 진지로 돌려보낸다 */
	private static void repel(MinecraftServer server) {
		Vec3 centre = centre(server);
		for (ServerPlayer hunter : RaidTeams.hunters(server)) {
			boolean inside = centre != null && hunter.level() == Arena.level(server) && !hunter.isSpectator() && !hunter.isDeadOrDying()
					&& Math.hypot(hunter.getX() - centre.x, hunter.getZ() - centre.z) < SEAL_RADIUS;
			if (!inside) {
				REPELLED.remove(hunter.getUUID());
			} else if (REPELLED.merge(hunter.getUUID(), REPEL_TICKS, Integer::sum) > REPEL_LIMIT) {
				REPELLED.remove(hunter.getUUID());
				hunter.stopRiding();
				toOwnPlace(hunter);
			} else {
				hunter.stopRiding();
				BossGuard.fling(hunter, centre, 0.9, 0.3);
				hunter.level().sendParticles(net.minecraft.core.particles.ParticleTypes.WAX_ON, hunter.getX(), hunter.getY() + 1, hunter.getZ(),
						12, 0.4, 0.6, 0.4, 2);
			}
		}
	}

	private static void holdBoss(MinecraftServer server) {
		RaidTeams.boss(server).ifPresent(boss -> {
			Vec3 centre = centre(server);
			if (centre != null && (boss.level() != Arena.level(server) || boss.position().distanceToSqr(centre) > 0.25)) {
				toCentre(boss);
			}
		});
	}

	/** 접속 끊김: 보스는 60초 뒤 토벌대 승리, 토벌자는 배틀로얄과 같은 시간(0이면 탈락 없음, 모두 60초 동안 없으면 보스 승리) 뒤 탈락 */
	private static void tickAbsent(MinecraftServer server, RaidState raid) {
		int limit = GameState.get(server).battleRoyaleSettings().options().disconnectSeconds() * 20;
		List<UUID> everyone = new ArrayList<>(raid.lives().keySet());
		raid.bossId().ifPresent(everyone::add);
		for (UUID id : everyone) {
			if (server.getPlayerList().getPlayer(id) != null) {
				ABSENT.remove(id);
				continue;
			}
			int gone = ABSENT.merge(id, 1, Integer::sum);
			if (RaidTeams.isBoss(server, id)) {
				if (gone >= BOSS_ABSENT_TICKS) {
					finish(server, true);
					return;
				}
			} else if (limit > 0 && gone >= limit && raid.lives(id) > 0) {
				raid.setLives(id, 0);
				GameResults.markEliminated(server, id, raid.name(id));
				announce(server, Component.translatable("mayhem.raid.left_eliminated", raid.name(id)), null);
			}
		}
		// 접속 끊김 탈락을 꺼 두어도 토벌대가 모두 보스와 같은 시간 동안 나가 있으면 끝낸다
		if (RaidTeams.hunterCount(server) == 0 && !raid.phase().fighting() || limit <= 0 && raid.lives().entrySet().stream()
				.allMatch(e -> e.getValue() <= 0 || ABSENT.getOrDefault(e.getKey(), 0) >= BOSS_ABSENT_TICKS)) {
			finish(server, false);
		}
	}

	/** 사망 화면에 오래 머무는 사람은 부활시킨다 */
	private static void tickDead(MinecraftServer server, RaidState raid) {
		for (ServerPlayer hunter : RaidTeams.hunters(server)) {
			if (!hunter.isDeadOrDying()) {
				DEAD.remove(hunter.getUUID());
			} else if (DEAD.merge(hunter.getUUID(), 1, Integer::sum) >= com.mayhem.game.BrRespawn.FORCE_RESPAWN_TICKS) {
				DEAD.remove(hunter.getUUID());
				PlayerReset.respawnIfDead(hunter);
			}
		}
	}

	private static void decide(MinecraftServer server, RaidState raid) {
		if (bossDead) {
			finish(server, true);
		} else if (RaidTeams.hunterCount(server) == 0) {
			finish(server, false);
		}
	}

	/** 바깥 고리부터 바닥을 지운다. 다 줄어든 뒤에는 토벌대에게 1초마다 2씩 늘어나는 피해 */
	private static void collapse(MinecraftServer server, RaidState raid, long ticks) {
		if (ticks % 20 != 0) {
			return;
		}
		int total = raid.settings().collapseSeconds();
		int second = (int) (ticks / 20);
		if (second <= total) {
			Arena.collapse(raid.slot(), radiusAt(server, second - 1, total), radiusAt(server, second, total));
			return;
		}
		ServerLevel level = Arena.level(server);
		for (ServerPlayer hunter : RaidTeams.hunters(server)) {
			if (hunter.level() == level && hunter.gameMode() != GameType.SPECTATOR) {
				hunter.hurtServer(level, level.damageSources().outOfBorder(), 2F * (second - total));
			}
		}
	}

	private static double radiusAt(MinecraftServer server, int second, int total) {
		return Mth.lerp(second / (double) total, edge(server) + COLLAPSE_FROM, COLLAPSE_RADIUS);
	}

	/** 지금 서 있을 수 있는 반지름 */
	private static double radius(MinecraftServer server, RaidState raid) {
		if (raid.phase() != RaidPhase.COLLAPSE) {
			return edge(server);
		}
		int total = raid.settings().collapseSeconds();
		return Math.min(edge(server), radiusAt(server, (int) Math.min(total, raid.phaseTicks() / 20), total));
	}

	/** 토벌대가 지금 서 있을 수 있는 반지름(붕괴하면 줄어든다) */
	public static double ground(MinecraftServer server) {
		return radius(server, RaidState.get(server));
	}

	/** 맵 밖으로 나가거나 떨어진 참가자를 가장 가까운 안쪽 바닥으로 되돌린다. 떨어졌으면 피해. 공허가 열린 맵에서는 싸우는 동안 떨어진 토벌자가 죽는다 */
	private static void keepInside(MinecraftServer server, RaidState raid) {
		ServerLevel level = Arena.level(server);
		Vec3 centre = centre(server);
		if (level == null || centre == null) {
			return;
		}
		List<ServerPlayer> players = new ArrayList<>(RaidTeams.hunters(server));
		RaidTeams.boss(server).ifPresent(players::add);
		double radius = radius(server, raid);
		ArenaDefinition def = arena(server).orElseThrow();
		for (ServerPlayer player : players) {
			if (player.level() != level || player.gameMode() == GameType.SPECTATOR || player.isDeadOrDying() || BossFlight.flying(player)) {
				continue;
			}
			double dx = player.getX() - centre.x;
			double dz = player.getZ() - centre.z;
			double distance = Math.hypot(dx, dz);
			boolean fell = player.getY() < Arena.origin(raid.slot()).getY();
			boolean hunter = raid.phase().fighting() && raid.hunter(player.getUUID());
			if (!fell && distance <= (def.open() && (hunter || BossBody.airborne(player)) ? def.outer() : edge(server))) {
				if (def.open() && hunter && player.onGround() && player.getY() >= centre.y + Telegraph.ABOVE) {
					offPillar(player, raid, def);
				}
				continue;
			}
			if (fell && def.open() && hunter && !RaidCutscenes.running()) {
				player.hurtServer(level, level.damageSources().fellOutOfWorld(), Float.MAX_VALUE);
				// 죽음을 막는 증강은 저마다 자리를 정한다. 그대로 살아 있으면 안쪽으로
				if (player.isDeadOrDying() || player.gameMode() == GameType.SPECTATOR || player.getY() >= Arena.origin(raid.slot()).getY()) {
					continue;
				}
			}
			teleport(player, level, inward(level, centre, player.position(), radius));
			if (fell && hunter && !def.open()) {
				player.hurtServer(level, level.damageSources().fall(), FALL_DAMAGE);
			}
		}
	}

	/** at과 같은 쪽의, radius보다 조금 안쪽 바닥 */
	private static Vec3 inward(ServerLevel level, Vec3 centre, Vec3 at, double radius) {
		double dx = at.x - centre.x;
		double dz = at.z - centre.z;
		double distance = Math.hypot(dx, dz);
		double back = Math.min(distance, Math.max(3, radius - 4)) / Math.max(0.01, distance);
		return Arena.ground(level, BlockPos.containing(centre.x + dx * back, centre.y, centre.z + dz * back));
	}

	/** 보스 공격이 닿지 않는 기둥 꼭대기에는 서 있을 수 없다 */
	private static void offPillar(ServerPlayer player, RaidState raid, ArenaDefinition def) {
		def.pillars().stream().map(at -> Vec3.atBottomCenterOf(Arena.origin(raid.slot()).offset(at)))
				.min(java.util.Comparator.comparingDouble(at -> at.subtract(player.position()).horizontalDistanceSqr()))
				.ifPresent(at -> BossGuard.fling(player, at, 0.6, 0.25));
	}

	static void onDeath(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		RaidState raid = RaidState.get(server);
		UUID id = player.getUUID();
		if (!raid.phase().fighting() || GameState.get(server).phase() != GamePhase.RUNNING) {
			return;
		}
		if (RaidTeams.isBoss(server, id)) {
			bossDead = true;
			Telegraphs.cancel(player);
			return;
		}
		int left = raid.lives(id) - 1;
		if (left < 0) {
			return;
		}
		raid.setLives(id, left);
		BossInput.hasten(BossBody.killRefund());
		FALLEN.put(id, new Fallen(watchFrom(server, raid, player), player.getYRot(), player.getXRot()));
		if (left > 0) {
			player.sendSystemMessage(Component.translatable("mayhem.br.lives_left", left));
			return;
		}
		GameResults.markEliminated(server, id, player.getPlainTextName());
		announce(server, Component.translatable("mayhem.raid.eliminated", player.getPlainTextName(), RaidTeams.hunterCount(server)), null);
	}

	/** 부활을 기다리며 머물 자리: 죽은 곳, 공허로 떨어졌으면 가까운 섬 위 */
	private static Vec3 watchFrom(MinecraftServer server, RaidState raid, ServerPlayer player) {
		Vec3 centre = centre(server);
		return centre == null || player.getY() >= centre.y - Telegraph.BELOW ? player.position()
				: inward(Arena.level(server), centre, player.position(), radius(server, raid));
	}

	/** 목숨이 남은 토벌자가 부활 대기를 거치는 중인지: 부활 보너스는 대기가 끝난 뒤 준다 */
	public static boolean delaysRespawn(ServerPlayer player) {
		RaidState raid = RaidState.get(player.level().getServer());
		return raid.phase().fighting() && raid.hunter(player.getUUID());
	}

	/** 사망해도 인벤토리를 잃지 않는 참가자인지 */
	public static boolean keepsInventory(ServerPlayer player) {
		return participating(player);
	}

	/** 진행 중인 판의 보스이거나 토벌자인지(장비가 닳지 않음) */
	public static boolean participating(ServerPlayer player) {
		RaidState raid = RaidState.get(player.level().getServer());
		return raid.phase() != RaidPhase.NONE && raid.participant(player.getUUID());
	}

	/** 보스전에서는 제작대·모루·마법부여대·대장장이 작업대·숫돌을 쓸 수 없다 */
	private static boolean refusesStation(ServerPlayer player, net.minecraft.world.level.block.Block block) {
		return (block instanceof net.minecraft.world.level.block.CraftingTableBlock || block instanceof net.minecraft.world.level.block.AnvilBlock
				|| block instanceof net.minecraft.world.level.block.EnchantingTableBlock
				|| block instanceof net.minecraft.world.level.block.GrindstoneBlock) && refusesWorkshop(player);
	}

	/** 참가자면 알리고 true */
	public static boolean refusesWorkshop(ServerPlayer player) {
		if (!participating(player)) {
			return false;
		}
		player.sendSystemMessage(Component.translatable("mayhem.raid.no_workshop"), true);
		return true;
	}

	private static void onRespawn(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		RaidState raid = RaidState.get(server);
		if (!raid.participant(player.getUUID())) {
			return;
		}
		if (raid.phase() == RaidPhase.SEAL) {
			toOwnPlace(player);
		} else if (raid.phase().fighting()) {
			if (raid.lives(player.getUUID()) <= 0) {
				spectate(player);
			} else if (raid.settings().respawnSeconds() <= 0) {
				comeBack(player);
			} else {
				Fallen fallen = FALLEN.remove(player.getUUID());
				if (fallen == null) {
					toCamp(player, farthestCamp(server));
				} else {
					player.setYRot(fallen.yRot());
					player.setXRot(fallen.xRot());
					teleport(player, Arena.level(server), fallen.at());
				}
				SpectatorHold.start(player, player.position(), RaidSupport.respawnTicks(player, raid.settings().respawnSeconds() * 20), BossRaid::comeBack);
			}
		}
	}

	private static void comeBack(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		if (!RaidState.get(server).phase().fighting() || player.hasDisconnected()) {
			return;
		}
		RespawnGuard.start(player, toCamp(player, farthestCamp(server)));
		com.mayhem.augment.SimplePassives.revived(player);
		RaidSupport.cameBack(player);
	}

	/** 보스에게서 가장 먼 진지 번호 */
	private static int farthestCamp(MinecraftServer server) {
		ArenaDefinition def = arena(server).orElseThrow();
		BlockPos origin = Arena.origin(RaidState.get(server).slot());
		Vec3 boss = RaidTeams.boss(server).map(ServerPlayer::position).orElse(Vec3.atCenterOf(origin.offset(def.boss())));
		int best = 0;
		for (int i = 1; i < def.camps().size(); i++) {
			if (origin.offset(def.camps().get(i)).distToCenterSqr(boss) > origin.offset(def.camps().get(best)).distToCenterSqr(boss)) {
				best = i;
			}
		}
		return best;
	}

	/** 지금 맵에서 돌아다닐 수 있는 반지름. 넘어가면 안쪽으로 되돌린다 */
	public static double edge(MinecraftServer server) {
		return arena(server).map(ArenaDefinition::radius).orElse(0);
	}

	/** 떠 있는 보스가 나갈 수 있는 반지름. 공허가 열리지 않은 맵은 {@link #edge}와 같다 */
	public static double outer(MinecraftServer server) {
		return arena(server).map(def -> def.open() ? def.outer() : def.radius()).orElse(0);
	}

	private static Optional<ArenaDefinition> arena(MinecraftServer server) {
		return definition(server)
				.flatMap(boss -> ArenaDefinition.get(server, boss.arena()));
	}

	/** 맵 가운데(보스 자리). 맵이 없으면 null */
	public static @Nullable Vec3 centre(MinecraftServer server) {
		return arena(server).map(def -> Vec3.atBottomCenterOf(Arena.origin(RaidState.get(server).slot()).offset(def.boss()))).orElse(null);
	}

	private static void toCentre(ServerPlayer boss) {
		Vec3 centre = centre(boss.level().getServer());
		if (centre != null) {
			teleport(boss, Arena.level(boss.level().getServer()), centre);
		}
	}

	/** index번째 진지의 빈자리로, 보스 쪽을 보게. 붕괴로 진지가 사라졌으면 남은 바닥으로. @return 소환 구역의 가운데 */
	private static Vec3 toCamp(ServerPlayer player, int index) {
		MinecraftServer server = player.level().getServer();
		RaidState raid = RaidState.get(server);
		ArenaDefinition def = arena(server).orElseThrow();
		ServerLevel level = Arena.level(server);
		Vec3 centre = centre(server);
		Vec3 camp = Vec3.atBottomCenterOf(Arena.origin(raid.slot()).offset(def.camps().get(index % def.camps().size())));
		double angle = (index / def.camps().size() * 2 + 1) * Math.PI / 4;
		Vec3 spot = camp.add(Math.cos(angle) * 2, 0, Math.sin(angle) * 2);
		double limit = radius(server, raid) - 4;
		Vec3 out = spot.subtract(centre).multiply(1, 0, 1);
		if (out.length() > limit) {
			spot = centre.add(out.normalize().scale(Math.max(3, limit)));
			camp = spot;
		}
		Vec3 ground = Arena.ground(level, BlockPos.containing(spot));
		teleport(player, level, ground);
		player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, centre.add(0, 2, 0));
		return new Vec3(camp.x, ground.y, camp.z);
	}

	private static void toOwnPlace(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		if (RaidTeams.isBoss(server, player.getUUID())) {
			toCentre(player);
		} else {
			toCamp(player, new ArrayList<>(new java.util.TreeMap<>(RaidState.get(server).lives()).keySet()).indexOf(player.getUUID()));
		}
	}

	static void teleport(ServerPlayer player, ServerLevel level, Vec3 to) {
		player.stopRiding();
		float yRot = player.getYRot();
		float xRot = player.getXRot();
		player.teleportTo(level, to.x, to.y, to.z, Set.of(), yRot, xRot, true);
		// 부활 이벤트 때는 연결이 아직 옛 플레이어를 가리켜 위 호출이 이 플레이어의 좌표를 바꾸지 않는다
		player.snapTo(to.x, to.y, to.z, yRot, xRot);
		player.setDeltaMovement(Vec3.ZERO);
		player.resetFallDistance();
		// 밟던 블록의 좌표를 지운다: 남으면 바닐라가 다음 tick에 새 차원의 같은 자리(먼 곳)를 만들며 서버가 0.5초쯤 멈춘다
		player.setOnGround(false);
	}

	/** 탈락자·늦게 들어온 사람: 맵 위에서 관전 */
	private static void spectate(ServerPlayer player) {
		if (player.gameMode.getGameModeForPlayer() != GameType.SPECTATOR) {
			player.addTag(SPECTATING);
		}
		player.setGameMode(GameType.SPECTATOR);
		MinecraftServer server = player.level().getServer();
		Vec3 centre = centre(server);
		if (centre != null && RaidState.get(server).phase().inArena()) {
			teleport(player, Arena.level(server), centre.add(0, 14, 0));
		}
	}

	private static void onJoin(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		RaidState raid = RaidState.get(server);
		RaidJobs.show(player);
		if (raid.phase() == RaidPhase.NONE) {
			// 판이 끝난 뒤 들어왔는데 전투맵에 남아 있다
			if (returning == 0) {
				sendHome(player);
			}
			return;
		}
		if (!raid.participant(player.getUUID())) {
			spectate(player);
		} else if (raid.hunter(player.getUUID()) && raid.lives(player.getUUID()) <= 0) {
			spectate(player);
		} else if (raid.phase() == RaidPhase.JOBS) {
			if (raid.hunter(player.getUUID()) && RaidJobs.enabled(server) && RaidJobs.id(player).isEmpty()) {
				RaidJobs.invite(player);
			}
		} else if (raid.phase().inArena()) {
			if (player.level() != Arena.level(server)) {
				// 이동 전에 나갔다가 돌아왔다
				toOwnPlace(player);
			}
			if (raid.hunter(player.getUUID())) {
				grantStart(player);
			}
		}
	}

	/** 승패 확정: 결과를 보여 주고 잠시 뒤 원래 월드로 돌아간다. */
	public static void finish(MinecraftServer server, boolean huntersWin) {
		RaidState raid = RaidState.get(server);
		GameState state = GameState.get(server);
		List<UUID> winners = huntersWin ? List.copyOf(raid.lives().keySet()) : raid.bossId().stream().toList();
		winners.stream().map(raid::name).forEach(state::addWinner);
		String boss = raid.bossId().map(raid::name).orElse("?");
		Mayhem.LOGGER.info("Boss raid result: {}", RaidLog.line(server, huntersWin));
		raid.setPhase(RaidPhase.NONE);
		Telegraphs.cancelAll();
		BreathPatches.clear();
		EndCrystals.forget();
		RaidTeams.boss(server).ifPresent(com.mayhem.raid.boss.EnderDragon::land);
		returning = RETURN_TICKS;
		// 결과 화면은 컷씬이 끝난 뒤에 열리므로(클라이언트) 그만큼 더 머문다. 결과보다 먼저 보낸다
		RaidTeams.boss(server).filter(player -> BossGuard.isBoss(player) && !player.isDeadOrDying()).ifPresent(player -> {
			RaidCutscenes.Kind kind = huntersWin ? RaidCutscenes.Kind.HUNTERS_WIN : RaidCutscenes.Kind.BOSS_WIN;
			returning += kind.ticks;
			BossBody.perform(player, huntersWin ? BossAction.DEATH : BossAction.TRIUMPH, kind);
		});
		ClearService.finish(server, Component.translatable(huntersWin ? "mayhem.raid.hunters_win" : "mayhem.raid.boss_wins", boss));
	}

	/** 판을 무효로 하고 대기실로 */
	public static void abort(MinecraftServer server, Component reason) {
		Mayhem.LOGGER.warn("Boss raid aborted: {}", reason.getString());
		server.getPlayerList().broadcastSystemMessage(Component.translatable("mayhem.raid.aborted", reason), false);
		GameState.get(server).reset();
		onReset(server);
	}

	/** 대기실 복귀(MayhemCommand.resetGame 포함): 전원 원래 월드로, 맵 삭제 */
	public static void onReset(MinecraftServer server) {
		RaidState raid = RaidState.get(server);
		sendHome(server);
		raid.clearRun();
		clearMap(server);
		forget();
	}

	/** 서버를 켰을 때 진행 중이던 판이 있으면 무효로 하고, 남은 맵을 치운다. */
	public static void recover(MinecraftServer server) {
		RaidState raid = RaidState.get(server);
		if (raid.phase() != RaidPhase.NONE) {
			abort(server, Component.translatable("mayhem.raid.restarted"));
		} else if (raid.mapPlaced()) {
			clearMap(server);
		}
	}

	private static void clearMap(MinecraftServer server) {
		RaidState raid = RaidState.get(server);
		if (raid.mapPlaced()) {
			Arena.clear(server, raid.slot());
			raid.setMapPlaced(false);
		}
	}

	private static void sendHome(MinecraftServer server) {
		List<ServerPlayer> players = List.copyOf(server.getPlayerList().getPlayers());
		players.forEach(BossRaid::sendHome);
		List<ServerPlayer> workers = players.stream().filter(player -> RaidJobs.id(player).isPresent()).toList();
		RaidState.get(server).clearJobs();
		players.forEach(RaidJobs::show);
		workers.forEach(AugmentService::applyEffects);
	}

	/** 이 판 때문에 전투맵에 있거나 관전 중인 사람만 되돌린다 */
	private static void sendHome(ServerPlayer player) {
		boolean fallen = bossDead && BossGuard.isBoss(player);
		BossBody.remove(player);
		com.mayhem.item.JobChestplates.takeOff(player);
		if (fallen && !player.isDeadOrDying()) {
			player.setHealth(player.getMaxHealth());
		}
		MinecraftServer server = player.level().getServer();
		RaidState raid = RaidState.get(server);
		boolean spectating = player.removeTag(SPECTATING);
		boolean inside = Arena.level(server) != null && player.level() == Arena.level(server)
				&& (Arena.testLevel == null || raid.participant(player.getUUID()) || spectating);
		if (!inside && !spectating) {
			return;
		}
		if (raid.participant(player.getUUID())) {
			SpectatorHold.cancel(player);
		}
		if (spectating && player.gameMode.getGameModeForPlayer() == GameType.SPECTATOR) {
			player.setGameMode(GameType.SURVIVAL);
		}
		if (inside && !player.isDeadOrDying()) {
			ServerLevel overworld = server.overworld();
			teleport(player, overworld, Arena.ground(overworld, overworld.getRespawnData().pos()));
		}
	}

	/** 채팅 + 화면 가운데 제목(title이 있으면). 음악과 겹치므로 효과음은 내지 않는다 */
	public static void announce(MinecraftServer server, Component text, @Nullable Component title) {
		server.getPlayerList().broadcastSystemMessage(text, false);
		if (title == null) {
			return;
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(10, 50, 15));
			player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(title));
		}
	}
}
