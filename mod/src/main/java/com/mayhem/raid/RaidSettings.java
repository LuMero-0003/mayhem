package com.mayhem.raid;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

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

	/** 원시 값으로 보낸다. 범위는 받는 쪽이 {@link #isValid}로 검사한다. */
	public static final StreamCodec<ByteBuf, RaidSettings> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, RaidSettings::pickSeconds,
			ByteBufCodecs.VAR_INT, RaidSettings::sealSeconds,
			ByteBufCodecs.VAR_INT, RaidSettings::fightSeconds,
			ByteBufCodecs.VAR_INT, RaidSettings::collapseSeconds,
			ByteBufCodecs.VAR_INT, RaidSettings::lives,
			ByteBufCodecs.VAR_INT, RaidSettings::respawnSeconds,
			ByteBufCodecs.VAR_INT, RaidSettings::startTokens,
			ByteBufCodecs.VAR_INT, RaidSettings::startFragments,
			ByteBufCodecs.VAR_INT, RaidSettings::healthPercent,
			ByteBufCodecs.VAR_INT, RaidSettings::damagePercent,
			RaidSettings::new);
}
