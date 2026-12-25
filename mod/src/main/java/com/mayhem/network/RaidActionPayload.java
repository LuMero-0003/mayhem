package com.mayhem.network;

import com.mayhem.Mayhem;
import io.netty.buffer.ByteBuf;
import java.util.Optional;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C2S: 보스 고르기(pick이 있을 때, 보스만) 또는 준비 완료 켜기/끄기(토벌자만). 자격과 단계는 서버가 검사한다. */
public record RaidActionPayload(Optional<Identifier> pick) implements CustomPacketPayload {
	public static final RaidActionPayload READY = new RaidActionPayload(Optional.empty());
	public static final Type<RaidActionPayload> TYPE = new Type<>(Mayhem.id("raid_action"));
	public static final StreamCodec<ByteBuf, RaidActionPayload> CODEC =
			ByteBufCodecs.optional(Identifier.STREAM_CODEC).map(RaidActionPayload::new, RaidActionPayload::pick);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
