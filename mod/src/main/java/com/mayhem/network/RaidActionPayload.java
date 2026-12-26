package com.mayhem.network;

import com.mayhem.Mayhem;
import io.netty.buffer.ByteBuf;
import java.util.Optional;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * C2S: 보스 고르기(보스)·직업 고르기(토벌자)는 pick이 있을 때, 없으면 준비 완료 켜기/끄기 또는 직업 카드 다시 뽑기(redraw).
 * 자격과 단계는 서버가 검사한다.
 */
public record RaidActionPayload(Optional<Identifier> pick, boolean redraw) implements CustomPacketPayload {
	public static final RaidActionPayload READY = new RaidActionPayload(Optional.empty());
	public static final RaidActionPayload REDRAW = new RaidActionPayload(Optional.empty(), true);
	public static final Type<RaidActionPayload> TYPE = new Type<>(Mayhem.id("raid_action"));
	public static final StreamCodec<ByteBuf, RaidActionPayload> CODEC =
			StreamCodec.composite(ByteBufCodecs.optional(Identifier.STREAM_CODEC), RaidActionPayload::pick,
					ByteBufCodecs.BOOL, RaidActionPayload::redraw, RaidActionPayload::new);

	public RaidActionPayload(Optional<Identifier> pick) {
		this(pick, false);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
