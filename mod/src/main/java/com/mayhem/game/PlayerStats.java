package com.mayhem.game;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 한 판 동안의 플레이어 통계(결과 화면용). GameState `stats`에 플레이어 UUID별로 저장, 시작 시 초기화.
 * 피해 통계·어시스트·탈락 시각은 2026-12-20 추가(예전 저장값은 기본값으로 읽는다).
 *
 * @param assists        배틀로얄 어시스트(처치 전 10초 안에 피해를 준 다른 플레이어)
 * @param damageDealt    다른 플레이어에게 입힌 실제 피해(체력+흡수 감소량)
 * @param damageTaken    실제로 받은 피해(방어력·인챈트 등 적용 뒤)
 * @param damageReduced  방어력·방패 등으로 줄인 피해(처음 피해 − 실제 피해)
 * @param eliminatedAt   배틀로얄 탈락 시각(진행 tick, 탈락하지 않았으면 -1). 순위 정렬용
 * @param dealtLog       입힌 피해의 출처별 합계(키 = "분류|id", {@link GameResults#logKey}). 결과 화면 피해 로그용
 * @param support        다른 플레이어에게 준 회복과 흡수 체력({@link com.mayhem.combat.Support})
 */
public record PlayerStats(String name, int mobKills, int playerKills, int deaths, int assists, float damageDealt,
		float damageTaken, float damageReduced, long eliminatedAt, java.util.Map<String, Float> dealtLog, float support) {
	public static final Codec<PlayerStats> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.fieldOf("name").forGetter(PlayerStats::name),
			Codec.INT.optionalFieldOf("mob_kills", 0).forGetter(PlayerStats::mobKills),
			Codec.INT.optionalFieldOf("player_kills", 0).forGetter(PlayerStats::playerKills),
			Codec.INT.optionalFieldOf("deaths", 0).forGetter(PlayerStats::deaths),
			Codec.INT.optionalFieldOf("assists", 0).forGetter(PlayerStats::assists),
			Codec.FLOAT.optionalFieldOf("damage_dealt", 0F).forGetter(PlayerStats::damageDealt),
			Codec.FLOAT.optionalFieldOf("damage_taken", 0F).forGetter(PlayerStats::damageTaken),
			Codec.FLOAT.optionalFieldOf("damage_reduced", 0F).forGetter(PlayerStats::damageReduced),
			Codec.LONG.optionalFieldOf("eliminated_at", -1L).forGetter(PlayerStats::eliminatedAt),
			Codec.unboundedMap(Codec.STRING, Codec.FLOAT).optionalFieldOf("dealt_log", java.util.Map.of())
					.forGetter(PlayerStats::dealtLog),
			Codec.FLOAT.optionalFieldOf("support", 0F).forGetter(PlayerStats::support)
	).apply(instance, PlayerStats::new));

	public static PlayerStats empty(String name) {
		return new PlayerStats(name, 0, 0, 0, 0, 0F, 0F, 0F, -1L, java.util.Map.of(), 0F);
	}

	public PlayerStats addMobKill() {
		return new PlayerStats(name, mobKills + 1, playerKills, deaths, assists, damageDealt, damageTaken, damageReduced,
				eliminatedAt, dealtLog, support);
	}

	public PlayerStats addPlayerKill() {
		return new PlayerStats(name, mobKills, playerKills + 1, deaths, assists, damageDealt, damageTaken, damageReduced,
				eliminatedAt, dealtLog, support);
	}

	public PlayerStats addDeath() {
		return new PlayerStats(name, mobKills, playerKills, deaths + 1, assists, damageDealt, damageTaken, damageReduced,
				eliminatedAt, dealtLog, support);
	}

	public PlayerStats addAssist() {
		return new PlayerStats(name, mobKills, playerKills, deaths, assists + 1, damageDealt, damageTaken, damageReduced,
				eliminatedAt, dealtLog, support);
	}

	public PlayerStats addDealt(float amount, String key) {
		java.util.Map<String, Float> log = new java.util.HashMap<>(dealtLog);
		log.merge(key, amount, Float::sum);
		return new PlayerStats(name, mobKills, playerKills, deaths, assists, damageDealt + amount, damageTaken,
				damageReduced, eliminatedAt, log, support);
	}

	public PlayerStats addTaken(float taken, float reduced) {
		return new PlayerStats(name, mobKills, playerKills, deaths, assists, damageDealt, damageTaken + taken,
				damageReduced + reduced, eliminatedAt, dealtLog, support);
	}

	public PlayerStats addSupport(float amount) {
		return new PlayerStats(name, mobKills, playerKills, deaths, assists, damageDealt, damageTaken, damageReduced,
				eliminatedAt, dealtLog, support + amount);
	}

	public PlayerStats eliminated(long tick) {
		return new PlayerStats(name, mobKills, playerKills, deaths, assists, damageDealt, damageTaken, damageReduced, tick, dealtLog, support);
	}
}
