package com.mayhem.game;

import com.mayhem.Mayhem;
import com.mayhem.augment.AugmentService;
import com.mayhem.augment.PlayerAugmentData;
import com.mayhem.network.AugmentNetworking;
import com.mayhem.network.AugmentRosterPayload;
import com.mayhem.network.GameResultPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Enemy;

/**
 * 결과 통계(처치·사망)를 모으고, 게임이 끝나면(ClearService.finish) 전원에게 결과 화면 패킷을 보낸다. 서버 전용.
 * 통계는 RUNNING 동안만 쌓이고 GameState에 저장된다(시작 시 초기화).
 */
public final class GameResults {
	private GameResults() {
	}

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(GameResultPayload.TYPE, GameResultPayload.CODEC);
		ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((level, killer, killed, source) -> {
			if (killer instanceof ServerPlayer player && player != killed) {
				if (killed instanceof ServerPlayer) {
					record(player, PlayerStats::addPlayerKill);
				} else if (killed instanceof Enemy) {
					record(player, PlayerStats::addMobKill);
				}
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer player) {
				record(player, PlayerStats::addDeath);
			}
		});
		// 플레이어에게 입힌 실제 피해(체력+흡수 감소량, 증강·불·번개 귀속 포함)
		// 2026-12-20: 소환수·길들인 동물·독/위더 같은 지속 피해도 내 피해(CREDITED), 출처별로 로그에 나눠 쌓는다
		com.mayhem.combat.DamageCredit.CREDITED.register(credit -> {
			if (credit.target() instanceof ServerPlayer target && target != credit.attacker()) {
				String key = logKey(credit);
				record(credit.attacker(), s -> s.addDealt(credit.amount(), key));
			}
		});
		// 받은 피해: Fabric이 방어력·인챈트·저항 적용 뒤 값(damageTaken)과 처음 값(baseDamageTaken)을 준다. 방패로 막으면 실제 0
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamageTaken, damageTaken, blocked) -> {
			if (entity instanceof ServerPlayer player && baseDamageTaken > 0F) {
				// 공허에서 살아남으면 피해량이 무한에 가깝다: 잃을 수 있는 체력까지만 센다
				float most = player.getMaxHealth() + player.getMaxAbsorption();
				float taken = Math.clamp(damageTaken, 0F, most);
				record(player, s -> s.addTaken(taken, baseDamageTaken >= Float.MAX_VALUE / 2 ? 0F : Math.max(0F, baseDamageTaken - Math.max(0F, damageTaken))));
			}
		});
	}

	/** 배틀로얄 탈락(목숨 0·접속 끊김 탈락): 순위 정렬용 시각. 접속 중이 아니어도 기록한다. */
	public static void markEliminated(MinecraftServer server, java.util.UUID id, String name) {
		GameState state = GameState.get(server);
		if (state.phase() == GamePhase.RUNNING) {
			long tick = state.elapsedTicks();
			state.updateStats(id, name, s -> s.eliminated(tick));
		}
	}

	/**
	 * 피해 로그 키 "분류|id": w 무기 아이템, a 증강, s 시너지(시너지 단계 효과), b 보스 스킬, e 효과(불·빙결·출혈·독 등), p 소환수를 준 증강,
	 * pe 길들인 동물 종류, o 기타. 증강 출처(스킬 id·속성 이름)는 그 순간 보유한 증강·켜진 시너지 단계에서 찾는다(못 찾으면 a?).
	 */
	public static String logKey(com.mayhem.combat.DamageCredit.Credit credit) {
		return switch (credit.source()) {
			case WEAPON -> "w|" + credit.key();
			case EFFECT -> "e|" + credit.key();
			case OTHER -> "o|" + credit.key();
			case AUGMENT -> {
				String found = findAugment(credit.attacker(), credit.key());
				yield found != null ? found : (com.mayhem.raid.BossSkills.get(credit.key()) != null ? "b|" : "a?|") + credit.key();
			}
			case PET -> {
				String found = credit.key().contains(":") ? null : findAugment(credit.attacker(), credit.key());
				yield found != null ? "p|" + found.substring(found.indexOf('|') + 1) : "pe|" + credit.key();
			}
		};
	}

	/** label(스킬 id·속성 이름)을 쓰는 보유 증강("a|id") 또는 켜진 시너지("s|id") */
	private static @org.jspecify.annotations.Nullable String findAugment(ServerPlayer player, String label) {
		if (label.isEmpty()) {
			return null;
		}
		MinecraftServer server = player.level().getServer();
		PlayerAugmentData data = AugmentService.data(player);
		for (net.minecraft.resources.Identifier id : data.owned().keySet()) {
			var def = com.mayhem.augment.AugmentRegistry.get(server, id);
			if (def.isPresent() && uses(def.get().effects(), label)) {
				return "a|" + id;
			}
		}
		Map<String, Integer> counts = AugmentService.tagCounts(server, data);
		boolean battleRoyale = GameState.get(server).battleRoyale();
		for (var holder : com.mayhem.augment.AugmentRegistry.synergies(server).listElements().toList()) {
			int count = counts.getOrDefault(holder.key().identifier().getPath(), 0);
			var levels = holder.value().levels();
			for (int i = 0; i < levels.size(); i++) {
				if (holder.value().isActive(i, count, battleRoyale) && uses(levels.get(i).effects(), label)) {
					return "s|" + holder.key().identifier();
				}
			}
		}
		return null;
	}

	private static boolean uses(List<com.mayhem.augment.effect.AugmentEffect> effects, String label) {
		for (var effect : effects) {
			String name = switch (effect) {
				case com.mayhem.augment.effect.ActiveEffect active -> active.skill();
				case com.mayhem.augment.effect.TriggerEffect trigger -> trigger.skill();
				case com.mayhem.augment.effect.AttributeEffect attribute -> com.mayhem.combat.AugmentDamage.of(attribute.attribute());
				case com.mayhem.augment.effect.ScaledAttributeEffect scaled -> com.mayhem.combat.AugmentDamage.of(scaled.attribute());
				default -> "";
			};
			if (label.equals(name)) {
				return true;
			}
		}
		return false;
	}

	public static void record(ServerPlayer player, java.util.function.UnaryOperator<PlayerStats> change) {
		GameState state = GameState.get(player.level().getServer());
		if (state.phase() == GamePhase.RUNNING) {
			state.updateStats(player.getUUID(), player.getPlainTextName(), change);
		}
	}

	/** 정렬용: 결과 항목 + 탈락 시각·참가 여부 */
	private record Row(GameResultPayload.Entry entry, long eliminatedAt, boolean participant) {
		/** 배틀로얄 순위: 우승 → 끝까지 살아 있던 참가자 → 늦게 탈락한 순 → 참가하지 않은 사람 */
		int group() {
			return entry.winner() ? 0 : eliminatedAt >= 0 ? 2 : participant ? 1 : 3;
		}
	}

	/**
	 * 결과 묶음: 접속자(통계가 없어도 포함) + 통계만 있는 퇴장자.
	 * 배틀로얄은 순위(우승자 → 늦게 탈락한 순), 그 밖은 승자 → 처치 → 이름 순.
	 */
	public static GameResultPayload build(MinecraftServer server, Component headline) {
		GameState state = GameState.get(server);
		Map<String, PlayerStats> stats = state.stats();
		List<String> winners = state.winners();
		BattleRoyaleRun run = state.battleRoyaleRun();
		List<Row> rows = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			String uuid = player.getUUID().toString();
			seen.add(uuid);
			// 보스전 결과에는 참가자만(늦게 들어와 관전한 사람 제외)
			if (state.bossRaid() && !com.mayhem.raid.RaidState.get(server).participant(player.getUUID())) {
				continue;
			}
			PlayerStats s = stats.getOrDefault(uuid, PlayerStats.empty(player.getPlainTextName()));
			PlayerAugmentData data = AugmentService.data(player);
			AugmentRosterPayload.Entry roster = AugmentNetworking.rosterEntry(server, player);
			List<AugmentRosterPayload.Synergy> active = roster.synergies().stream()
					.filter(AugmentRosterPayload.Synergy::anyActive).toList();
			rows.add(new Row(new GameResultPayload.Entry(player.getPlainTextName(),
					winners.contains(player.getPlainTextName()), s.mobKills(), s.playerKills(), s.deaths(), data.level(),
					roster.owned(), combat(s), active, job(server, player.getUUID())), s.eliminatedAt(), run.participant(uuid)));
		}
		stats.forEach((uuid, s) -> {
			if (!seen.contains(uuid)) {
				rows.add(new Row(new GameResultPayload.Entry(s.name(), winners.contains(s.name()), s.mobKills(),
						s.playerKills(), s.deaths(), -1, List.of(), combat(s), List.of(), job(server, java.util.UUID.fromString(uuid))), s.eliminatedAt(),
						run.participant(uuid)));
			}
		});
		Comparator<Row> order = state.battleRoyale()
				? Comparator.comparingInt(Row::group).thenComparing(Row::eliminatedAt, Comparator.reverseOrder())
						.thenComparing(r -> -r.entry().playerKills())
				: Comparator.comparing((Row r) -> !r.entry().winner())
						.thenComparing(r -> -(r.entry().mobKills() + r.entry().playerKills() * 5));
		if (state.bossRaid()) {
			// 이긴 쪽 먼저, 토벌대는 보스에게 준 피해 순
			order = Comparator.comparing((Row r) -> !r.entry().winner()).thenComparing(r -> -r.entry().combat().damageDealt());
		}
		rows.sort(order.thenComparing(r -> r.entry().name()));
		return new GameResultPayload(headline, state.battleRoyale(), state.elapsedTicks(),
				rows.stream().map(Row::entry).toList(), state.bossRaid() ? raidBoss(server) : java.util.Optional.empty());
	}

	private static java.util.Optional<GameResultPayload.Boss> raidBoss(MinecraftServer server) {
		com.mayhem.raid.RaidState raid = com.mayhem.raid.RaidState.get(server);
		ServerPlayer body = com.mayhem.raid.RaidTeams.boss(server).filter(com.mayhem.raid.BossGuard::isBoss).orElse(null);
		// 쓰러진 보스는 체력 1로 남아 있다
		float health = body == null || body.getHealth() <= 1 ? 0 : body.getHealth() / body.getMaxHealth();
		return raid.bossId().map(id -> new GameResultPayload.Boss(raid.name(id), raid.boss(), health,
				body == null ? 0 : com.mayhem.raid.BossBody.stage(body)));
	}

	/** 보스전에서 고른 직업 */
	private static java.util.Optional<net.minecraft.resources.Identifier> job(MinecraftServer server, java.util.UUID player) {
		return GameState.get(server).bossRaid() ? com.mayhem.raid.RaidState.get(server).job(player) : java.util.Optional.empty();
	}

	private static GameResultPayload.Entry.Combat combat(PlayerStats s) {
		return new GameResultPayload.Entry.Combat(s.assists(), s.damageDealt(), s.damageTaken(), s.damageReduced(), s.dealtLog(), s.support());
	}

	public static void broadcast(MinecraftServer server, Component headline) {
		GameResultPayload payload = build(server, headline);
		Mayhem.LOGGER.info("Game result: {} players, {} ticks", payload.players().size(), payload.durationTicks());
		GameHistory.add(server, payload);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (ServerPlayNetworking.canSend(player, GameResultPayload.TYPE)) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}
}
