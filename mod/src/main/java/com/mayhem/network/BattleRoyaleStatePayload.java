package com.mayhem.network;

import com.mayhem.Mayhem;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * S2C: 배틀로얄 HUD 정보(서버 계산). active=false면 숨긴다.
 *
 * @param stage         다음(또는 진행 중) 자기장 단계, 1부터. phases보다 크면 마지막 크기 고정
 * @param secondsToNext 대기 중이면 축소 시작까지, 축소 중이면 축소 끝까지 남은 초
 * @param ended         게임 종료(타이머 대신 종료 표시)
 * @param heightOn      높이 자기장이 켜져 있는지(2026-12-20), 범위는 [heightMin, heightMax]
 */
public record BattleRoyaleStatePayload(boolean active, int lives, int alive, int stage, int phases, boolean shrinking,
		int secondsToNext, int peaceSeconds, int borderSize, boolean ended, boolean heightOn, int heightMin, int heightMax)
		implements CustomPacketPayload {
	public static final Type<BattleRoyaleStatePayload> TYPE = new Type<>(Mayhem.id("battle_royale_state"));
	public static final BattleRoyaleStatePayload INACTIVE = new BattleRoyaleStatePayload(false, 0, 0, 0, 0, false, 0, 0, 0, false,
			false, 0, 0);

	private record Counts(boolean active, int lives, int alive, int stage, int phases) {
	}

	private record Timer(boolean shrinking, int secondsToNext, int peaceSeconds, int borderSize, boolean ended) {
	}

	private record Height(boolean on, int min, int max) {
	}

	private static final StreamCodec<RegistryFriendlyByteBuf, Height> HEIGHT = StreamCodec.composite(
			ByteBufCodecs.BOOL, Height::on,
			ByteBufCodecs.VAR_INT, Height::min,
			ByteBufCodecs.VAR_INT, Height::max,
			Height::new);

	private static final StreamCodec<RegistryFriendlyByteBuf, Counts> COUNTS = StreamCodec.composite(
			ByteBufCodecs.BOOL, Counts::active,
			ByteBufCodecs.VAR_INT, Counts::lives,
			ByteBufCodecs.VAR_INT, Counts::alive,
			ByteBufCodecs.VAR_INT, Counts::stage,
			ByteBufCodecs.VAR_INT, Counts::phases,
			Counts::new);

	private static final StreamCodec<RegistryFriendlyByteBuf, Timer> TIMER = StreamCodec.composite(
			ByteBufCodecs.BOOL, Timer::shrinking,
			ByteBufCodecs.VAR_INT, Timer::secondsToNext,
			ByteBufCodecs.VAR_INT, Timer::peaceSeconds,
			ByteBufCodecs.VAR_INT, Timer::borderSize,
			ByteBufCodecs.BOOL, Timer::ended,
			Timer::new);

	public static final StreamCodec<RegistryFriendlyByteBuf, BattleRoyaleStatePayload> CODEC = StreamCodec.composite(
			COUNTS, p -> new Counts(p.active, p.lives, p.alive, p.stage, p.phases),
			TIMER, p -> new Timer(p.shrinking, p.secondsToNext, p.peaceSeconds, p.borderSize, p.ended),
			HEIGHT, p -> new Height(p.heightOn, p.heightMin, p.heightMax),
			(c, t, h) -> new BattleRoyaleStatePayload(c.active, c.lives, c.alive, c.stage, c.phases, t.shrinking,
					t.secondsToNext, t.peaceSeconds, t.borderSize, t.ended, h.on, h.min, h.max));

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
