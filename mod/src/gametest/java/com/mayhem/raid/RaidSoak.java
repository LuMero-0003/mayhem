package com.mayhem.raid;

import com.mayhem.Mayhem;
import com.mayhem.augment.AugmentService;
import com.mayhem.command.MayhemCommand;
import com.mayhem.game.GamePhase;
import com.mayhem.game.GameState;
import com.mayhem.raid.bot.BotBody;
import com.mayhem.raid.bot.BotLevel;
import com.mayhem.raid.bot.RaidBots;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * 보스전 내구 점검 도구({@code gradlew runRaidSoak}, 시스템 속성 {@code mayhem.raidSoak}가 있을 때만): 실제 데디케이티드 서버에서
 * 싸우는 봇(보스 1 + 토벌대 N, {@link RaidBots})으로 여러 판을 이어 돌리고 단계별 tick 시간을 잰다.
 * {@code match=true}면 자동 대전: 기본 설정으로 돌려 승률과 직업별 결과를 표로 낸다({@link RaidMatches}).
 * 실제 네트워크 전송과 모드 패킷(봇은 채널이 없다)의 비용은 들어 있지 않다. 봇의 승률은 사람의 승률이 아니라, 수치를 바꾸기 전과 후를 비교하는 데 쓴다.
 */
public final class RaidSoak implements ModInitializer {
	private static final int HUNTERS = Integer.getInteger("mayhem.raidSoak.hunters", 8);
	private static final int ROUNDS = Integer.getInteger("mayhem.raidSoak.rounds", 3);
	/** 이 판까지는 실제 속도, 그 뒤는 tick sprint */
	private static final boolean QUICK = Boolean.getBoolean("mayhem.raidSoak.quick");
	/** 보스전 기본 설정 그대로, 나가는 사람 없이(전투 흐름을 볼 때) */
	private static final boolean NORMAL = Boolean.getBoolean("mayhem.raidSoak.normal") || Boolean.getBoolean("mayhem.raidSoak.match");
	/** 자동 대전: 기본 설정으로 여러 판을 빠르게 돌려 결과 표를 낸다 */
	private static final boolean MATCH = Boolean.getBoolean("mayhem.raidSoak.match");
	/** 싸울 보스 */
	private static final String BOSS = System.getProperty("mayhem.raidSoak.boss", "siege_giant");
	/** 토벌대에게 줄 직업을 +로 이어 적는다(판마다 차례로, 예: knight+captain). 비우면 뽑힌 카드에서 스스로 고른다 */
	private static final String JOBS = System.getProperty("mayhem.raidSoak.jobs", "");
	private static final int REAL_ROUNDS = Integer.getInteger("mayhem.raidSoak.real", Boolean.getBoolean("mayhem.raidSoak.match") ? 0 : 1);

	/** 단계별 tick 시간(ms) */
	private enum Part { LOBBY, CHOOSE, BUILD, SEAL, FIGHT, COLLAPSE, AFTER }

	private final Map<Part, List<Double>> times = new EnumMap<>(Part.class);
	private final List<BotBody> bots = new ArrayList<>();
	/** 자동 대전의 결과 표. 내구 점검이면 null */
	private final RaidMatches matches = MATCH ? new RaidMatches() : null;
	private int stage;
	private double bossLeft;
	private volatile long started;
	private volatile boolean ticking;
	private int round;
	private int wait = 200;
	private int fightTicks;
	private int sealTicks;
	private int after;
	private boolean playing;
	private final Set<String> done = new HashSet<>();

	@Override
	public void onInitialize() {
		if (!Boolean.getBoolean("mayhem.raidSoak")) {
			// GameTest의 봇은 정한 자리에 서 있어야 한다
			RaidBots.usual(BotLevel.OFF);
			return;
		}
		RaidBots.levels(level("level"), level("bossLevel"));
		if (Boolean.getBoolean("mayhem.raidSoak.trace")) {
			// 봇마다 5초마다 한 줄, 죽을 때는 마지막 2초
			BotBody.trace = true;
			Map<String, java.util.ArrayDeque<String>> last = new java.util.HashMap<>();
			ServerTickEvents.END_SERVER_TICK.register(server -> {
				for (BotBody bot : bots) {
					if (bot.online() && RaidState.get(server).phase().fighting() && !RaidTeams.isBoss(server, bot.id()) && !bot.player().isSpectator()) {
						var lines = last.computeIfAbsent(bot.name(), name -> new java.util.ArrayDeque<>());
						if (fightTicks % 4 == 0) {
							lines.add(bot.state() + " v" + String.format(java.util.Locale.ROOT, "%.2f", bot.velocity().horizontalDistance()));
						}
						if (lines.size() > 12) {
							lines.removeFirst();
						}
						if (fightTicks % 100 == 0) {
							Mayhem.LOGGER.info("[trace] {} {} {}", fightTicks / 20, bot.name(), bot.state());
						}
					}
				}
			});
			net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
				if (entity instanceof ServerPlayer player && last.containsKey(player.getScoreboardName())) {
					last.get(player.getScoreboardName()).forEach(line -> Mayhem.LOGGER.info("[dead] {} {} {}", player.getScoreboardName(), source.getMsgId(), line));
				}
			});
		}
		if (MATCH) {
			matches.listen();
		}
		if (Boolean.getBoolean("mayhem.raidSoak.stacks")) {
			ServerLifecycleEvents.SERVER_STARTED.register(server -> watch());
		}
		ServerTickEvents.START_SERVER_TICK.register(server -> {
			// 봇의 공격·스킬도 서버가 하는 일이라 함께 잰다
			started = System.nanoTime();
			ticking = true;
			drive(server);
		});
		// 봇을 움직이는 것(TestBots)까지 잰 다음에
		var last = Mayhem.id("soak");
		ServerTickEvents.END_SERVER_TICK.addPhaseOrdering(Event.DEFAULT_PHASE, last);
		ServerTickEvents.END_SERVER_TICK.register(last, server -> {
			ticking = false;
			double ms = (System.nanoTime() - started) / 1e6;
			Part part = part(server);
			times.computeIfAbsent(part, p -> new ArrayList<>()).add(ms);
			if (ms > 50) {
				Mayhem.LOGGER.info("[soak] long tick {} ms in {} (raid tick {})", Math.round(ms), part, RaidState.get(server).phaseTicks());
			}
		});
	}

	/** 긴 tick이 어디서 걸리는지: 50 ms를 넘긴 동안 10 ms마다 서버 스레드의 스택을 적는다 */
	private void watch() {
		Thread server = Thread.currentThread();
		Thread watcher = new Thread(() -> {
			while (server.isAlive()) {
				long ms = (System.nanoTime() - started) / 1_000_000;
				if (ticking && ms > 50) {
					StringBuilder out = new StringBuilder("[stack] " + ms + " ms");
					StackTraceElement[] stack = server.getStackTrace();
					for (int i = 0; i < Math.min(28, stack.length); i++) {
						out.append(" < ").append(stack[i].getClassName().replaceAll(".*\\.", "")).append('.').append(stack[i].getMethodName());
					}
					Mayhem.LOGGER.info(out.toString());
				}
				try {
					Thread.sleep(10);
				} catch (InterruptedException e) {
					return;
				}
			}
		}, "raid-soak-watch");
		watcher.setDaemon(true);
		watcher.start();
	}

	/** 봇이 무엇을 들고 싸우러 가는지 */
	private static String kit(BotBody bot) {
		ServerPlayer player = bot.player();
		StringBuilder line = new StringBuilder(bot.name()).append(' ').append(RaidState.get(player.level().getServer()).job(bot.id()).map(id -> id.getPath()).orElse("none")).append(" |");
		AugmentService.data(player).owned().keySet().forEach(id -> line.append(' ').append(id.getPath()));
		line.append(" |");
		for (var slot : net.minecraft.world.entity.EquipmentSlot.VALUES) {
			if (!player.getItemBySlot(slot).isEmpty()) {
				line.append(' ').append(item(player.getItemBySlot(slot)));
			}
		}
		line.append(" |");
		for (int i = 0; i < 36; i++) {
			if (!player.getInventory().getItem(i).isEmpty()) {
				line.append(' ').append(item(player.getInventory().getItem(i)));
			}
		}
		return line.toString();
	}

	private static String item(net.minecraft.world.item.ItemStack stack) {
		return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath() + (stack.getCount() > 1 ? "x" + stack.getCount() : "");
	}

	private static BotLevel level(String property) {
		return BotLevel.valueOf(System.getProperty("mayhem.raidSoak." + property, "normal").toUpperCase(java.util.Locale.ROOT));
	}

	private Part part(MinecraftServer server) {
		return switch (RaidState.get(server).phase()) {
			case ROLL, PICK, JOBS -> Part.CHOOSE;
			case BUILD -> Part.BUILD;
			case SEAL -> Part.SEAL;
			case FIGHT -> Part.FIGHT;
			case COLLAPSE -> Part.COLLAPSE;
			case NONE -> playing ? Part.AFTER : Part.LOBBY;
		};
	}

	/** 판을 이어 가며 봇을 움직인다 */
	private void drive(MinecraftServer server) {
		if (wait > 0) {
			if (--wait == 0 && bots.isEmpty()) {
				for (int i = 0; i <= HUNTERS; i++) {
					bots.add(RaidBots.add("Soak" + i, server.overworld()));
				}
				wait = 100;
			}
			return;
		}
		RaidPhase phase = RaidState.get(server).phase();
		if (!playing) {
			if (round >= ROUNDS) {
				report("all rounds", server);
				if (MATCH) {
					matches.print("all rounds");
				}
				server.halt(false);
				return;
			}
			round++;
			playing = true;
			done.clear();
			fightTicks = 0;
			sealTicks = 0;
			after = 0;
			if (round > REAL_ROUNDS) {
				server.tickRateManager().requestGameToSprint(200_000);
			}
			GameState.get(server).setBossRaid(true);
			RaidState.get(server).setSettings(settings(round));
			require(MayhemCommand.doStartGame(server), "round " + round + " starts");
			Mayhem.LOGGER.info("[soak] round {} started", round);
			return;
		}
		switch (phase) {
			case NONE -> finish(server);
			case PICK -> RaidTeams.boss(server).ifPresent(boss -> BossRaid.pickBoss(boss, Mayhem.id(BOSS)));
			case JOBS -> assign(server);
			case SEAL -> sealTicks++;
			case FIGHT, COLLAPSE -> {
				if (++fightTicks == 1 && MATCH) {
					bots.stream().filter(bot -> !RaidTeams.isBoss(server, bot.id())).forEach(bot -> Mayhem.LOGGER.info("[match] {}", kit(bot)));
				}
				stage = BossBody.currentStage();
				RaidTeams.boss(server).filter(BossGuard::isBoss).ifPresent(boss -> bossLeft = boss.getHealth() <= 1 ? 0 : boss.getHealth() / boss.getMaxHealth());
				leaveAndReturn(server);
			}
			default -> {
			}
		}
	}

	/** 이번 판의 직업 카드만 내민다 */
	private void assign(MinecraftServer server) {
		if (JOBS.isEmpty()) {
			return;
		}
		String[] all = JOBS.split("\\+");
		var job = Mayhem.id(all[(round - 1) % all.length]);
		for (ServerPlayer hunter : RaidTeams.hunters(server)) {
			if (RaidJobs.choosing(hunter) && !RaidJobs.offered(hunter).equals(List.of(job))) {
				RaidJobs.offerOnly(hunter, job);
			} else if (!RaidJobs.choosing(hunter)) {
				// 봇이 바꾸기 전에 골랐다
				RaidState.get(server).setJob(hunter.getUUID(), job);
			}
		}
	}

	/**
	 * 내구 점검에서는 모든 페이즈와 붕괴를 거치도록 보스의 피해를 줄이고 목숨은 많게 한다. 셋째 판마다 보스를 튼튼하게 해 붕괴까지 간다.
	 */
	private static RaidSettings settings(int round) {
		if (NORMAL) {
			return RaidSettings.DEFAULT;
		}
		if (QUICK) {
			return new RaidSettings(30, 300, 10, 5, 1, 0, 7, 5, 200, 100);
		}
		return new RaidSettings(30, 300, 240, 60, 10, 5, 7, 5, round % 3 == 0 ? 200 : 100, 50);
	}

	/** 결과가 나온 뒤: 모두 원래 월드에 서바이벌로 돌아왔는지 보고 다음 판 */
	private void finish(MinecraftServer server) {
		if (++after == 1 && MATCH) {
			matches.add(server, fightTicks, stage, bossLeft);
		}
		if (after < 500) {
			return;
		}
		require(GameState.get(server).phase() == GamePhase.ENDED, "round " + round + " ended");
		for (BotBody bot : bots) {
			require(bot.online(), bot.name() + " is still connected");
			require(bot.player().level() == server.overworld(), bot.name() + " is home, " + bot.player().level().dimension().identifier());
			require(!bot.player().isSpectator() && !BossGuard.isBoss(bot.player()), bot.name() + " plays normally again");
		}
		require(!RaidState.get(server).mapPlaced(), "the map is cleared");
		var arena = Arena.level(server);
		int left = 0;
		for (var entity : arena.getAllEntities()) {
			left++;
		}
		Mayhem.LOGGER.info("[soak] {} entities left in the arena", left);
		report("round " + round, server);
		MayhemCommand.resetGame(server);
		playing = false;
		wait = 100;
	}

	/** 둘째 판: 토벌자가 나갔다 20초 뒤에, 보스가 나갔다 10초 뒤에 돌아온다. 셋째 판: 토벌자 한 명이 돌아오지 않아 탈락 */
	private void leaveAndReturn(MinecraftServer server) {
		if (NORMAL) {
			return;
		}
		BotBody hunter = bots.stream().filter(b -> !RaidTeams.isBoss(server, b.id())).findFirst().orElseThrow();
		BotBody boss = bots.stream().filter(b -> RaidTeams.isBoss(server, b.id())).findFirst().orElseThrow();
		if (round == 2) {
			if (fightTicks >= 600 && done.add("hunter leaves")) {
				hunter.leave("soak");
			} else if (fightTicks >= 1000 && done.add("hunter returns")) {
				hunter.join(server.overworld());
			} else if (fightTicks >= 1400 && done.add("boss leaves")) {
				boss.leave("soak");
			} else if (fightTicks >= 1600 && done.add("boss returns")) {
				boss.join(server.overworld());
			}
		} else if (round == 3 && fightTicks >= 600 && done.add("hunter gone")) {
			hunter.leave("soak");
		} else if (round == 3 && fightTicks >= 2400 && done.add("hunter back late")) {
			hunter.join(server.overworld());
		}
	}

	private static void require(boolean ok, String what) {
		if (ok) {
			Mayhem.LOGGER.info("[soak] ok: {}", what);
		} else {
			Mayhem.LOGGER.error("[soak] FAILED: {}", what);
		}
	}

	private void report(String title, MinecraftServer server) {
		Runtime runtime = Runtime.getRuntime();
		System.gc();
		Mayhem.LOGGER.info("[soak] == {} ==, heap {} MB after gc", title, (runtime.totalMemory() - runtime.freeMemory()) >> 20);
		times.forEach((part, list) -> {
			double[] sorted = list.stream().mapToDouble(d -> d).sorted().toArray();
			Mayhem.LOGGER.info("[soak] {}", String.format(java.util.Locale.ROOT, "%-8s ticks %6d avg %6.2f p95 %6.2f p99 %6.2f max %7.2f over50 %d", part,
					sorted.length, java.util.Arrays.stream(sorted).average().orElse(0), sorted[(int) (sorted.length * 0.95)],
					sorted[(int) (sorted.length * 0.99)], sorted[sorted.length - 1], java.util.Arrays.stream(sorted).filter(d -> d > 50).count()));
		});
		if (!title.startsWith("all")) {
			ALL.add(new EnumMap<>(times));
			times.clear();
		}
	}

	private static final List<Map<Part, List<Double>>> ALL = new ArrayList<>();
}
