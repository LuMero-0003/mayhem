package com.mayhem.raid;

import com.mayhem.Mayhem;
import com.mayhem.combat.DamageCredit;
import com.mayhem.game.GameResults;
import com.mayhem.game.GameState;
import com.mayhem.game.PlayerStats;
import com.mayhem.raid.bot.RaidBots;
import java.util.Comparator;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** 자동 대전의 결과 표: 승률, 싸운 시간, 직업마다의 피해·사망·지원, 무엇에 맞고 죽었는지. */
final class RaidMatches {
	private static final class Job {
		private int rounds;
		private int wins;
		private double damage;
		private double taken;
		private double support;
		private int deaths;
		/** 무엇으로 피해를 줬는지 */
		private final Map<String, Double> dealt = new TreeMap<>();
		private final Map<String, Integer> hits = new TreeMap<>();
	}

	private final Map<String, Job> jobs = new TreeMap<>();
	private final Map<String, Integer> deaths = new TreeMap<>();
	private final Map<String, Double> hurts = new TreeMap<>();
	private int rounds;
	private int wins;
	private int seconds;
	/** 끝났을 때 남은 보스 체력 비율의 합: 승률이 0%나 100%여도 비교할 수 있다 */
	private double left;
	/** 토벌대 봇이 한 일 */
	private final Map<String, Integer> notes = new TreeMap<>();
	/** 끝났을 때 보스의 단계와 남은 체력 */
	private final Map<Integer, Integer> phases = new TreeMap<>();
	/** 이번 판에 죽은 원인 */
	private final java.util.List<String> fell = new java.util.ArrayList<>();

	private final RaidBossRecord boss = new RaidBossRecord();

	void listen() {
		boss.listen();
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer player && fighting(player)) {
				DamageCredit.Credit credit = DamageCredit.describe(player, source);
				String by = credit != null && credit.attacker() != player ? GameResults.logKey(credit) : source.getMsgId();
				deaths.merge(by, 1, Integer::sum);
				fell.add(by.replaceFirst("^b\\|", ""));
			}
		});
		DamageCredit.CREDITED.register(credit -> {
			MinecraftServer server = credit.attacker().level().getServer();
			if (fighting(credit.attacker()) && RaidTeams.isBoss(server, credit.target().getUUID())) {
				RaidState.get(server).job(credit.attacker().getUUID()).ifPresent(job -> jobs.computeIfAbsent(job.getPath(), name -> new Job())
						.hits.merge(GameResults.logKey(credit), 1, Integer::sum));
			}
			if (credit.target() instanceof ServerPlayer player && fighting(player) && credit.attacker() != player) {
				hurts.merge(GameResults.logKey(credit), (double) credit.amount(), Double::sum);
			}
		});
	}

	private static boolean fighting(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		return RaidState.get(server).phase().fighting() && !RaidTeams.isBoss(server, player.getUUID());
	}

	/** 한 판이 끝났다. ticks = 싸운 시간, stage = 보스가 이른 단계 */
	void add(MinecraftServer server, int ticks, int stage, double share) {
		RaidState raid = RaidState.get(server);
		GameState state = GameState.get(server);
		boolean won = raid.lives().keySet().stream().anyMatch(id -> state.winners().contains(raid.name(id)));
		rounds++;
		wins += won ? 1 : 0;
		seconds += ticks / 20;
		left += share;
		phases.merge(stage + 1, 1, Integer::sum);
		Map<String, Integer> now = new TreeMap<>();
		RaidBots.all().forEach(bot -> bot.notes().forEach((what, times) -> now.merge(what, times, Integer::sum)));
		now.forEach((what, times) -> notes.merge(what, times, Integer::sum));
		int near = now.getOrDefault("^in reach", 0);
		int away = now.getOrDefault("^out of reach", 0);
		double moving = Math.max(1, now.entrySet().stream().filter(e -> e.getKey().startsWith("~")).mapToInt(Map.Entry::getValue).sum());
		for (UUID id : raid.lives().keySet()) {
			PlayerStats own = state.stats().getOrDefault(id.toString(), PlayerStats.empty(raid.name(id)));
			Job job = jobs.computeIfAbsent(raid.job(id).map(each -> each.getPath()).orElse("none"), name -> new Job());
			job.rounds++;
			job.wins += won ? 1 : 0;
			job.damage += own.damageDealt();
			job.taken += own.damageTaken();
			job.support += own.support();
			own.dealtLog().forEach((what, amount) -> job.dealt.merge(what, (double) amount, Double::sum));
			job.deaths += own.deaths();
			// 한 판씩: 1대1로 직업을 견줄 때 본다
			say("round %d | %s | %s | %s | boss left %.1f%% phase %d | %d:%02d | damage %.0f taken %.0f support %.0f deaths %d %s | reach %.0f%% dodge %.0f%% down %d", rounds,
					BossRaid.definition(server).map(def -> def.basic().split("_")[0]).orElse("?"), raid.job(id).map(each -> each.getPath()).orElse("none"), won ? "WON" : "lost",
					100 * share, stage + 1, ticks / 1200, ticks / 20 % 60, own.damageDealt(), own.damageTaken(), own.support(), own.deaths(), fell,
					100.0 * near / Math.max(1, near + away), 100 * now.getOrDefault("~dodge", 0) / moving, now.getOrDefault("brought down", 0));
		}
		say("boss %d | %s", rounds, boss.take());
		fell.clear();
	}

	void print(String title) {
		if (rounds == 0) {
			return;
		}
		say("== %s: hunters won %d of %d (%.0f%%), boss health left %.0f%%, fight %d:%02d on average, last boss phase %s", title, wins, rounds,
				100.0 * wins / rounds, 100 * left / rounds,
				seconds / rounds / 60, seconds / rounds % 60, phases);
		say("%-15s %6s %5s %7s %7s %7s %7s", "job", "rounds", "win%", "damage", "taken", "support", "deaths");
		jobs.entrySet().stream().sorted(Comparator.comparingDouble(e -> -e.getValue().damage / e.getValue().rounds)).forEach(e -> {
			Job job = e.getValue();
			say("%-15s %6d %4.0f%% %7.0f %7.0f %7.0f %7.1f", e.getKey(), job.rounds, 100.0 * job.wins / job.rounds, job.damage / job.rounds, job.taken / job.rounds,
					job.support / job.rounds, (double) job.deaths / job.rounds);
		});
		jobs.forEach((name, job) -> {
			StringBuilder line = new StringBuilder("dealt by ").append(name).append(':');
			job.dealt.entrySet().stream().sorted(Map.Entry.<String, Double>comparingByValue().reversed()).limit(8)
					.forEach(e -> line.append(String.format(Locale.ROOT, " %s %.0f%% (%dx)", e.getKey(), 100 * e.getValue() / Math.max(1, job.damage), job.hits.getOrDefault(e.getKey(), 0))));
			say("%s", line);
		});
		double ticks = Math.max(1, notes.entrySet().stream().filter(e -> e.getKey().startsWith("~")).mapToInt(Map.Entry::getValue).sum());
		StringBuilder time = new StringBuilder("time:");
		StringBuilder did = new StringBuilder("did:");
		notes.forEach((what, times) -> {
			if (what.startsWith("~")) {
				time.append(String.format(Locale.ROOT, " %s %.0f%%", what.substring(1), 100 * times / ticks));
			} else if (!what.startsWith("^")) {
				did.append(' ').append(what.replaceFirst("^(item|skill) ", "")).append('=').append(times);
			}
		});
		int near = notes.getOrDefault("^in reach", 0);
		int away = notes.getOrDefault("^out of reach", 0);
		if (near + away > 0) {
			time.append(String.format(Locale.ROOT, " | melee in reach %.0f%%", 100.0 * near / (near + away)));
		}
		say("%s", time);
		say("%s", did);
		int all = Math.max(1, deaths.values().stream().mapToInt(i -> i).sum());
		deaths.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(10)
				.forEach(e -> say("killed by %-24s %3d (%.0f%%)", e.getKey(), e.getValue(), 100.0 * e.getValue() / all));
		double hurt = Math.max(1, hurts.values().stream().mapToDouble(d -> d).sum());
		hurts.entrySet().stream().sorted(Map.Entry.<String, Double>comparingByValue().reversed()).limit(10)
				.forEach(e -> say("hurt by   %-24s %5.0f (%.0f%%)", e.getKey(), e.getValue(), 100.0 * e.getValue() / hurt));
	}

	private static void say(String format, Object... args) {
		Mayhem.LOGGER.info("[match] {}", String.format(Locale.ROOT, format, args));
	}
}
