package com.mayhem.network;

import com.mayhem.Mayhem;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * S2C: 이번 판의 보스 플레이어를 정하는 룰렛.
 *
 * @param names 돌릴 참가자 이름
 * @param boss  결과
 * @param spin  무작위면 true. 관리자가 정해 둔 보스면 돌리지 않고 바로 보인다
 */
public record RaidRollPayload(List<String> names, String boss, boolean spin) implements CustomPacketPayload {
	public static final Type<RaidRollPayload> TYPE = new Type<>(Mayhem.id("raid_roll"));
	public static final StreamCodec<ByteBuf, RaidRollPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.<ByteBuf, String, List<String>>collection(ArrayList::new, ByteBufCodecs.stringUtf8(64), 256), RaidRollPayload::names,
			ByteBufCodecs.stringUtf8(64), RaidRollPayload::boss,
			ByteBufCodecs.BOOL, RaidRollPayload::spin,
			RaidRollPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
