package com.mayhem.network;

import com.mayhem.Mayhem;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** C2S 보스 조준 지점과 기본 공격 누름(최대 2 tick마다). 서버가 숫자·보스인지·사거리·간격을 검사한다. */
public record BossInputPayload(double x, double y, double z, boolean attacking) implements CustomPacketPayload {
	public static final Type<BossInputPayload> TYPE = new Type<>(Mayhem.id("boss_input"));
	public static final StreamCodec<ByteBuf, BossInputPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.DOUBLE, BossInputPayload::x,
			ByteBufCodecs.DOUBLE, BossInputPayload::y,
			ByteBufCodecs.DOUBLE, BossInputPayload::z,
			ByteBufCodecs.BOOL, BossInputPayload::attacking,
			BossInputPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
