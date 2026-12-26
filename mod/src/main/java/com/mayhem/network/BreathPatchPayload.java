package com.mayhem.network;

import com.mayhem.Mayhem;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** S2C: 바닥에 남은 용의 숨결 장판 하나. floor = 덮인 바닥 블록({@code BlockPos.asLong}), 비었으면 사라졌다 */
public record BreathPatchPayload(int id, List<Long> floor) implements CustomPacketPayload {
	public static final Type<BreathPatchPayload> TYPE = new Type<>(Mayhem.id("breath_patch"));
	public static final StreamCodec<ByteBuf, BreathPatchPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, BreathPatchPayload::id,
			ByteBufCodecs.LONG.apply(ByteBufCodecs.list(1 << 15)), BreathPatchPayload::floor,
			BreathPatchPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
