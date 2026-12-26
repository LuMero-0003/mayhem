package com.mayhem.network;

import com.mayhem.Mayhem;
import com.mayhem.raid.RaidPhase;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * S2C: 보스전 화면 표시용 상태(서버 계산, 플레이어마다 다름, 바뀐 때만).
 *
 * @param seconds 이 단계의 남은 시간
 * @param hunters 남은 토벌자 수
 * @param ready   준비를 마친 토벌자 수(봉인 중)
 */
public record RaidStatePayload(RaidPhase phase, int seconds, int hunters, int ready, Boss boss, Me me) implements CustomPacketPayload {
	public static final Type<RaidStatePayload> TYPE = new Type<>(Mayhem.id("raid_state"));

	/** armor: 바위 갑옷 겹 수(그런 능력이 없는 보스는 0), marks: 페이즈가 바뀌는 체력 비율 */
	public record Boss(String player, Optional<Identifier> id, float health, float maxHealth, int stage, int armor, List<Float> marks) {
		static final StreamCodec<ByteBuf, Boss> CODEC = StreamCodec.composite(
				ByteBufCodecs.stringUtf8(64), Boss::player,
				ByteBufCodecs.optional(Identifier.STREAM_CODEC), Boss::id,
				ByteBufCodecs.FLOAT, Boss::health,
				ByteBufCodecs.FLOAT, Boss::maxHealth,
				ByteBufCodecs.VAR_INT, Boss::stage,
				ByteBufCodecs.VAR_INT, Boss::armor,
				ByteBufCodecs.FLOAT.apply(ByteBufCodecs.list(8)), Boss::marks,
				Boss::new);
	}

	/** 보스의 액티브 한 칸(tick) */
	public record Skill(String id, int remaining, int cooldown) {
		static final StreamCodec<ByteBuf, Skill> CODEC = StreamCodec.composite(
				ByteBufCodecs.stringUtf8(64), Skill::id,
				ByteBufCodecs.VAR_INT, Skill::remaining,
				ByteBufCodecs.VAR_INT, Skill::cooldown,
				Skill::new);
	}

	public enum Role {
		WATCHER, HUNTER, BOSS
	}

	/** offered는 고르는 중인 보스에게만, basic(기본 공격)과 skills는 보스에게만. respawn = 부활까지 남은 초(기다리는 중이 아니면 0) */
	public record Me(Role role, int lives, int respawn, boolean ready, List<Identifier> offered, Optional<Skill> basic, List<Skill> skills) {
		public static final Me WATCHER = new Me(Role.WATCHER, 0, 0, false, List.of(), Optional.empty(), List.of());
		static final StreamCodec<ByteBuf, Me> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT.map(i -> Role.values()[Math.floorMod(i, Role.values().length)], Role::ordinal), Me::role,
				ByteBufCodecs.VAR_INT, Me::lives,
				ByteBufCodecs.VAR_INT, Me::respawn,
				ByteBufCodecs.BOOL, Me::ready,
				Identifier.STREAM_CODEC.apply(ByteBufCodecs.list(16)), Me::offered,
				ByteBufCodecs.optional(Skill.CODEC), Me::basic,
				Skill.CODEC.apply(ByteBufCodecs.list(8)), Me::skills,
				Me::new);
	}

	public static final RaidStatePayload INACTIVE = new RaidStatePayload(RaidPhase.NONE, 0, 0, 0,
			new Boss("", Optional.empty(), 0, 0, 0, 0, List.of()), Me.WATCHER);

	public static final StreamCodec<ByteBuf, RaidStatePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT.map(i -> RaidPhase.values()[Math.floorMod(i, RaidPhase.values().length)], RaidPhase::ordinal),
			RaidStatePayload::phase,
			ByteBufCodecs.VAR_INT, RaidStatePayload::seconds,
			ByteBufCodecs.VAR_INT, RaidStatePayload::hunters,
			ByteBufCodecs.VAR_INT, RaidStatePayload::ready,
			Boss.CODEC, RaidStatePayload::boss,
			Me.CODEC, RaidStatePayload::me,
			RaidStatePayload::new);

	public boolean active() {
		return phase != RaidPhase.NONE;
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
