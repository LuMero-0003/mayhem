package com.mayhem.network;

import com.mayhem.Mayhem;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** C2S 보스 액티브(0~2) 사용과 그 순간의 조준 지점. */
public record BossSkillPayload(int slot, double x, double y, double z) implements CustomPacketPayload {
	public static final Type<BossSkillPayload> TYPE = new Type<>(Mayhem.id("boss_skill"));
	public static final StreamCodec<ByteBuf, BossSkillPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, BossSkillPayload::slot,
			ByteBufCodecs.DOUBLE, BossSkillPayload::x,
			ByteBufCodecs.DOUBLE, BossSkillPayload::y,
			ByteBufCodecs.DOUBLE, BossSkillPayload::z,
			BossSkillPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
