package com.mayhem.network;

import com.mayhem.Mayhem;
import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * S2C: 보스에게만 보이는 자기 보스의 상세 설명창(서버 정의 파일의 값). 스킬·쿨타임·체력은 {@link RaidStatePayload}에 있다.
 *
 * @param basicTicks  기본 공격 간격(tick)
 * @param cooldownCut 인원 보정으로 줄어든 액티브 쿨타임(%)
 * @param parts       부위별 받는 피해 배율
 * @param cold        냉기 피해 배율
 * @param water       물 피해 배율
 * @param projectiles 투사체가 weak 밖의 부위에 맞을 때의 배율
 * @param phases      다음 페이즈로 바뀌는 체력 비율, 차례대로
 */
public record BossDetailPayload(Optional<Identifier> id, String basic, int basicTicks, int cooldownCut, Map<String, Float> parts, float cold,
		float water, float projectiles, List<String> weak, List<Float> phases) implements CustomPacketPayload {
	public static final Type<BossDetailPayload> TYPE = new Type<>(Mayhem.id("boss_detail"));
	public static final BossDetailPayload NONE = new BossDetailPayload(Optional.empty(), "", 0, 0, Map.of(), 1, 1, 1, List.of(), List.of());
	public static final StreamCodec<ByteBuf, BossDetailPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.optional(Identifier.STREAM_CODEC), BossDetailPayload::id,
			ByteBufCodecs.stringUtf8(64), BossDetailPayload::basic,
			ByteBufCodecs.VAR_INT, BossDetailPayload::basicTicks,
			ByteBufCodecs.VAR_INT, BossDetailPayload::cooldownCut,
			ByteBufCodecs.<ByteBuf, String, Float, Map<String, Float>>map(HashMap::new, ByteBufCodecs.stringUtf8(32), ByteBufCodecs.FLOAT, 32),
			BossDetailPayload::parts,
			ByteBufCodecs.FLOAT, BossDetailPayload::cold,
			ByteBufCodecs.FLOAT, BossDetailPayload::water,
			ByteBufCodecs.FLOAT, BossDetailPayload::projectiles,
			ByteBufCodecs.stringUtf8(32).apply(ByteBufCodecs.list(16)), BossDetailPayload::weak,
			ByteBufCodecs.FLOAT.apply(ByteBufCodecs.list(8)), BossDetailPayload::phases,
			BossDetailPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
