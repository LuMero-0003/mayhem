package com.mayhem.raid;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** 보스전 규칙(대기실에서만 변경). 수치는 임시. healthPercent·damagePercent는 보스 체력·피해 배율(%). */
public record RaidSettings(int pickSeconds, int sealSeconds, int fightSeconds, int collapseSeconds, int lives, int respawnSeconds,
		int startTokens, int startFragments, int healthPercent, int damagePercent) {
	public static final RaidSettings DEFAULT = new RaidSettings(30, 300, 900, 180, 2, 15, 7, 5, 100, 100);

	public static final Codec<RaidSettings> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.intRange(3, 120).optionalFieldOf("pick_seconds", DEFAULT.pickSeconds).forGetter(RaidSettings::pickSeconds),
			Codec.intRange(5, 1800).optionalFieldOf("seal_seconds", DEFAULT.sealSeconds).forGetter(RaidSettings::sealSeconds),
			Codec.intRange(10, 3600).optionalFieldOf("fight_seconds", DEFAULT.fightSeconds).forGetter(RaidSettings::fightSeconds),
			Codec.intRange(5, 900).optionalFieldOf("collapse_seconds", DEFAULT.collapseSeconds).forGetter(RaidSettings::collapseSeconds),
			Codec.intRange(1, 10).optionalFieldOf("lives", DEFAULT.lives).forGetter(RaidSettings::lives),
			Codec.intRange(0, 120).optionalFieldOf("respawn_seconds", DEFAULT.respawnSeconds).forGetter(RaidSettings::respawnSeconds),
			Codec.intRange(0, 30).optionalFieldOf("start_tokens", DEFAULT.startTokens).forGetter(RaidSettings::startTokens),
			Codec.intRange(0, 100).optionalFieldOf("start_fragments", DEFAULT.startFragments).forGetter(RaidSettings::startFragments),
			Codec.intRange(50, 200).optionalFieldOf("health_percent", DEFAULT.healthPercent).forGetter(RaidSettings::healthPercent),
			Codec.intRange(50, 200).optionalFieldOf("damage_percent", DEFAULT.damagePercent).forGetter(RaidSettings::damagePercent)
	).apply(i, RaidSettings::new));

	public boolean isValid() {
		return CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, this).isSuccess();
	}
}
