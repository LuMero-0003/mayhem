package com.mayhem.network;

import com.mayhem.Mayhem;
import io.netty.buffer.ByteBuf;
import java.util.Optional;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * S2C 배틀로얄 킬로그 한 줄(2026-12-20, game/BrKillFeed → 클라이언트 KillFeedHud).
 * killerType: 0 플레이어(killer) / 1 본인 과실(낙사·익사·몬스터 등, 처치자 = 피처치자) / 2 명령어(/kill) / 3 알 수 없음. method = 처치 방법 키(GameResults.logKey 형식, 환경 사망은 "env|피해 종류 id"),
 * icon = 증강이면 그 증강 아이콘, out = 목숨을 모두 잃어 탈락. 색은 팀 색(없으면 0xFFFFFF).
 */
public record KillFeedPayload(int killerType, String killer, int killerColor, String victim, int victimColor, String method,
		Optional<Identifier> icon, boolean out) implements CustomPacketPayload {
	public static final Type<KillFeedPayload> TYPE = new Type<>(Mayhem.id("kill_feed"));
	public static final StreamCodec<ByteBuf, KillFeedPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, KillFeedPayload::killerType,
			ByteBufCodecs.stringUtf8(64), KillFeedPayload::killer,
			ByteBufCodecs.INT, KillFeedPayload::killerColor,
			ByteBufCodecs.stringUtf8(64), KillFeedPayload::victim,
			ByteBufCodecs.INT, KillFeedPayload::victimColor,
			ByteBufCodecs.stringUtf8(256), KillFeedPayload::method,
			ByteBufCodecs.optional(Identifier.STREAM_CODEC), KillFeedPayload::icon,
			ByteBufCodecs.BOOL, KillFeedPayload::out,
			KillFeedPayload::new);

	public static final int PLAYER = 0;
	public static final int SELF = 1;
	public static final int COMMAND = 2;
	public static final int UNKNOWN = 3;

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
