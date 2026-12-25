package com.mayhem.network;

import com.mayhem.Mayhem;
import com.mayhem.raid.Telegraph;
import io.netty.buffer.ByteBuf;
import java.util.Optional;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** S2C 보스 공격 예고. telegraph가 없으면 그 id의 예고를 지운다(취소). */
public record TelegraphPayload(int id, Optional<Telegraph> telegraph) implements CustomPacketPayload {
	public static final Type<TelegraphPayload> TYPE = new Type<>(Mayhem.id("telegraph"));
	public static final StreamCodec<ByteBuf, TelegraphPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, TelegraphPayload::id,
			ByteBufCodecs.optional(Telegraph.CODEC), TelegraphPayload::telegraph,
			TelegraphPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
