package com.mayhem.test;

import com.mayhem.Mayhem;
import com.mayhem.augment.AugmentService;
import com.mayhem.game.GameState;
import com.mayhem.game.PlayerStats;
import com.mayhem.raid.Arena;
import com.mayhem.raid.BossRaid;
import com.mayhem.raid.RaidPhase;
import com.mayhem.raid.RaidSettings;
import com.mayhem.raid.RaidState;
import com.mayhem.raid.RaidTestAccess;
import com.mayhem.raid.boss.SiegeGiant;
import com.mayhem.skill.SkillService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * 보스전 회복·보호막 측정 도구(테스트 묶음에는 들어 있지 않다. 실행은 {@code tools/raid_damage.ps1 -Probe RaidSupportProbe}).
 * 토벌자들이 정해진 빈도로 파성거인의 주먹을 맞는 동안 지원하는 한 명이 스킬을 쉬지 않고 쓴다. 맞는 순서는 조합마다 같다.
 * 죽으면 바로 가득 찬 체력으로 이어 가며 횟수만 센다.
 * 입력 한 줄: "이름;직업(없으면 비움);증강,증강;한 사람이 맞는 간격(초);측정 시간(초);범위 안에 있는 비율(0~1);아군의 증강*가진 사람 수(생략 가능)".
 * cast = 모두 다친 채 첫 액티브를 한 번 썼을 때 가장 약한 아군 한 명이 회복한 양, burst = 싸우는 동안 한 명이 1초 사이 가장 많이 회복한 양.
 */
public class RaidSupportProbe {
	private static final float[] HITS = {9, 9, 13, 12, 10};
	private static final int SETTLE = 40;
	/** 범위 안팎을 다시 정하는 간격 */
	private static final int MOVE = 200;

	private record Build(String name, String job, List<Identifier> augments, double every, int ticks, double near, String allyAugment) {
	}

	private static final class Tally {
		private float last;
		private double taken;
		private double absorbed;
		private double healed;
		private int deaths;
		private boolean near;
		private final double[] recent = new double[20];
		private double burst;
	}

	private final Map<ServerPlayer, Tally> tallies = new HashMap<>();
	private final List<String> out = new ArrayList<>();
	private List<ServerPlayer> players;
	private Vec3 centre;
	private Random hits;
	private Random moves;
	private Build build;
	private int next;
	private int clock;
	private float supportBefore;
	private float cast;
	private boolean hitting;
	/** 정한 타격이 아닌 피해(있으면 측정이 틀렸다) */
	private final Map<String, Double> stray = new java.util.TreeMap<>();

	/** {@code onEachTick}은 쓰지 않는다: maxTicks만큼 콜백을 만들어 매 tick 모두 훑으므로 50배쯤 느리다 */
	@GameTest(maxTicks = 2_000_000)
	public void measure(GameTestHelper helper) throws Exception {
		MinecraftServer server = helper.getLevel().getServer();
		List<Build> builds = Files.readAllLines(Path.of(System.getenv("RAID_BUILDS"))).stream().filter(l -> !l.isBlank()).map(l -> {
			String[] p = l.split(";");
			return new Build(p[0], p[1], p[2].isBlank() ? List.of() : java.util.Arrays.stream(p[2].split(",")).map(s -> Mayhem.id(s.trim())).toList(),
					Double.parseDouble(p[3]), Integer.parseInt(p[4].trim()) * 20, Double.parseDouble(p[5]), p.length > 6 ? p[6] : "");
		}).toList();
		Path result = Path.of(System.getenv("RAID_RESULT"));
		players = new ArrayList<>();
		for (String name : List.of("ProbeBoss", "ProbeHealer", "ProbeAlly1", "ProbeAlly2", "ProbeAlly3", "ProbeAlly4", "ProbeAlly5", "ProbeAlly6")) {
			server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "mayhem bot add " + name);
			ServerPlayer bot = server.getPlayerList().getPlayerByName(name);
			bot.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
			players.add(bot);
		}
		ServerPlayer boss = players.getFirst();
		Arena.testLevel = helper.getLevel();
		GameState state = GameState.get(server);
		state.reset();
		state.setBossRaid(true);
		RaidState.get(server).setSettings(new RaidSettings(3, 5, 3600, 900, 10, 0, 0, 0, 100, 100));
		state.start();
		players.forEach(AugmentService::resetIfNewGame);
		RaidTestAccess.jobs(false);
		RaidGameTests.check(helper, BossRaid.start(server, players, boss.getUUID()), "raid starts");
		RaidTestAccess.skipRoll(server);
		RaidGameTests.check(helper, BossRaid.pickBoss(boss, Mayhem.id("siege_giant")), "boss picks");
		Arena.finishJobs();
		players.stream().skip(1).forEach(BossRaid::ready);
		BossRaid.tick(server);
		RaidGameTests.check(helper, RaidState.get(server).phase() == RaidPhase.FIGHT, "fight");
		RaidTestAccess.skipCutscene(boss);
		centre = boss.position();
		for (int x = -4; x <= 4; x++) {
			for (int z = -4; z <= 4; z++) {
				boss.level().setChunkForced((boss.getBlockX() >> 4) + x, (boss.getBlockZ() >> 4) + z, true);
			}
		}
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
			Tally tally = entity instanceof ServerPlayer player ? tallies.get(player) : null;
			if (tally == null) {
				return true;
			}
			tally.deaths++;
			entity.setAbsorptionAmount(0);
			entity.setHealth(entity.getMaxHealth());
			return false;
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
			if (!hitting && clock > SETTLE && entity instanceof ServerPlayer player && tallies.containsKey(player)) {
				stray.merge(source.getMsgId(), (double) taken, Double::sum);
			}
		});
		boolean[] done = new boolean[1];
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.START_SERVER_TICK.register(s -> {
			if (done[0]) {
				return;
			}
			try {
				if (build == null || clock >= SETTLE + build.ticks()) {
					if (build != null) {
						out.add(report());
						Files.write(result, out);
					}
					if (next >= builds.size()) {
						done[0] = true;
						helper.succeed();
						return;
					}
					prepare(builds.get(next++), server);
				}
				step();
				clock++;
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
		});
	}

	private ServerPlayer healer() {
		return players.get(1);
	}

	private void prepare(Build b, MinecraftServer server) {
		build = b;
		clock = 0;
		// 결전 시간을 처음부터: 넘기면 붕괴 피해가 섞인다
		RaidTestAccess.fightAgain(server);
		hits = new Random(7);
		moves = new Random(11);
		tallies.clear();
		RaidTestAccess.clearJobs(server);
		stray.clear();
		for (ServerPlayer hunter : players.subList(1, players.size())) {
			for (var owned : List.copyOf(AugmentService.data(hunter).owned().entrySet())) {
				AugmentService.removeAugment(hunter, owned.getKey(), owned.getValue());
			}
			AugmentService.applyEffects(hunter);
			hunter.removeAllEffects();
			hunter.getInventory().clearContent();
			// 맞는 쪽의 방어력은 모든 조합에서 같다: 철 한 벌
			var kit = List.of(net.minecraft.world.item.Items.IRON_HELMET, net.minecraft.world.item.Items.IRON_CHESTPLATE,
					net.minecraft.world.item.Items.IRON_LEGGINGS, net.minecraft.world.item.Items.IRON_BOOTS);
			var slots = List.of(net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
					net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET);
			for (int i = 0; i < 4; i++) {
				hunter.setItemSlot(slots.get(i), new net.minecraft.world.item.ItemStack(kit.get(i)));
			}
			tallies.put(hunter, new Tally());
		}
		if (!b.job().isBlank() && !RaidTestAccess.take(healer(), Mayhem.id(b.job()))) {
			throw new IllegalStateException("job " + b.job());
		}
		for (Identifier id : b.augments()) {
			if (AugmentService.giveAugment(healer(), id, 1) != 1) {
				throw new IllegalStateException("augment " + id);
			}
		}
		if (!b.allyAugment().isBlank()) {
			String[] held = b.allyAugment().split("\\*");
			for (int i = 0; i < Integer.parseInt(held[1]); i++) {
				AugmentService.giveAugment(players.get(3 + i), Mayhem.id(held[0]), 1);
			}
		}
		cast = 0;
		SkillService.resetCooldowns(healer());
	}

	/** 모두 다친 채 종을 한 번: 가장 약한 아군이 얼마나 회복하는가 */
	private void castOnce() {
		ServerPlayer weak = players.get(2);
		weak.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);
		players.subList(1, players.size()).forEach(p -> p.setHealth(10));
		SkillService.useActive(healer(), 0);
		cast = weak.getHealth() - 10;
		weak.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(20);
	}

	private void hold(ServerPlayer player, double x, double z) {
		Vec3 stand = new Vec3(centre.x + x, centre.y, centre.z + z);
		while (!player.level().noCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(stand))) {
			stand = stand.add(0, 1, 0);
		}
		if (player.position().multiply(1, 0, 1).distanceTo(stand.multiply(1, 0, 1)) > 0.4) {
			player.teleportTo(stand.x, stand.y, stand.z);
		}
	}

	private void step() {
		boolean measuring = clock >= SETTLE;
		// 시험용 월드에는 몹이 생긴다
		players.getFirst().level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, players.getFirst().getBoundingBox().inflate(48))
				.forEach(net.minecraft.world.entity.Entity::discard);
		hold(players.getFirst(), 0, 0);
		hold(healer(), 0, 9);
		for (int i = 2; i < players.size(); i++) {
			ServerPlayer ally = players.get(i);
			Tally tally = tallies.get(ally);
			if (clock % MOVE == 0) {
				tally.near = moves.nextDouble() < build.near();
			}
			hold(ally, ((i - 2) % 3 - 1) * 2, (tally.near || clock < SETTLE ? 11 : -13) + (i - 2) / 3 * 1.6);
		}
		for (ServerPlayer hunter : players.subList(1, players.size())) {
			Tally tally = tallies.get(hunter);
			// 저절로 천천히 회복하는 만큼만 배부르다
			hunter.getFoodData().setFoodLevel(19);
			hunter.getFoodData().setSaturation(0);
			if (clock <= SETTLE) {
				hunter.setHealth(hunter.getMaxHealth());
				if (clock == SETTLE) {
					hunter.setAbsorptionAmount(0);
				}
			} else {
				tally.recent[clock % 20] = 0;
				count(hunter);
			}
		}
		if (clock == SETTLE / 2 && !build.job().isBlank()) {
			castOnce();
		}
		if (clock == SETTLE) {
			SkillService.resetCooldowns(healer());
			supportBefore = support();
		}
		if (measuring) {
			// 회복 스킬은 다친 아군이 있을 때, 보호막은 되는대로
			boolean hurt = players.subList(1, players.size()).stream().anyMatch(p -> p.getHealth() < p.getMaxHealth() * 0.75F
					&& p.distanceTo(healer()) < 8);
			for (int slot = 0; slot < 4 && hurt; slot++) {
				SkillService.useActive(healer(), slot);
			}
			// 스킬을 쓴 순간의 회복은 때리기 전에 센다
			players.subList(1, players.size()).forEach(this::count);
			for (ServerPlayer hunter : players.subList(1, players.size())) {
				if (hits.nextDouble() < 1 / (build.every() * 20)) {
					hit(hunter, HITS[hits.nextInt(HITS.length)]);
				}
			}
		}
		players.subList(1, players.size()).forEach(hunter -> tallies.get(hunter).last = hunter.getHealth());
	}

	private void count(ServerPlayer hunter) {
		Tally tally = tallies.get(hunter);
		double gained = Math.max(0, hunter.getHealth() - tally.last);
		tally.last = hunter.getHealth();
		if (clock > SETTLE) {
			tally.healed += gained;
			tally.recent[clock % 20] += gained;
			tally.burst = Math.max(tally.burst, java.util.Arrays.stream(tally.recent).sum());
		}
	}

	private void hit(ServerPlayer hunter, float amount) {
		Tally tally = tallies.get(hunter);
		float health = hunter.getHealth();
		float shield = hunter.getAbsorptionAmount();
		int deaths = tally.deaths;
		hitting = true;
		SiegeGiant.melee(players.getFirst(), hunter, "giant_fist", amount);
		hitting = false;
		boolean died = tally.deaths > deaths;
		double absorbed = died ? shield : shield - hunter.getAbsorptionAmount();
		tally.absorbed += absorbed;
		tally.taken += absorbed + (died ? health : health - hunter.getHealth());
	}

	private float support() {
		return GameState.get(healer().level().getServer()).stats().getOrDefault(healer().getUUID().toString(), PlayerStats.empty("")).support();
	}

	private String report() {
		List<Tally> allies = players.subList(2, players.size()).stream().map(tallies::get).toList();
		double minutes = build.ticks() / 1200.0 * allies.size();
		Tally self = tallies.get(healer());
		return String.format(Locale.ROOT, "%s;every=%.0f;taken=%.1f;absorbed=%.1f;healed=%.1f;deaths=%.2f;support=%.1f;selfDeaths=%.2f;cast=%.1f;burst=%.1f;stray=%s", build.name(), build.every(),
				allies.stream().mapToDouble(t -> t.taken).sum() / minutes, allies.stream().mapToDouble(t -> t.absorbed).sum() / minutes,
				allies.stream().mapToDouble(t -> t.healed).sum() / minutes, allies.stream().mapToInt(t -> t.deaths).sum() / minutes,
				(support() - supportBefore) / (build.ticks() / 1200.0), self.deaths / (build.ticks() / 1200.0), cast,
				allies.stream().mapToDouble(t -> t.burst).max().orElse(0), stray);
	}
}
