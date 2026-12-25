package com.mayhem.network;

import com.mayhem.Mayhem;
import com.mayhem.raid.RaidCutscenes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * S2C 보스전 컷씬 시작. 카메라 움직임은 클라이언트가 보스의 자리와 방향을 기준으로 정한다.
 *
 * @param at   보스 발밑
 * @param yaw  보스가 보는 방향
 * @param boss 보스 정의
 * @param name 보스가 된 플레이어의 이름
 */
public record RaidCutscenePayload(RaidCutscenes.Kind kind, Vec3 at, float yaw, Identifier boss, String name)
		implements CustomPacketPayload {
	public static final Type<RaidCutscenePayload> TYPE = new Type<>(Mayhem.id("raid_cutscene"));
	public static final StreamCodec<ByteBuf, RaidCutscenePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.idMapper(i -> RaidCutscenes.Kind.values()[Math.floorMod(i, RaidCutscenes.Kind.values().length)], Enum::ordinal),
			RaidCutscenePayload::kind,
			Vec3.STREAM_CODEC, RaidCutscenePayload::at,
			ByteBufCodecs.FLOAT, RaidCutscenePayload::yaw,
			Identifier.STREAM_CODEC, RaidCutscenePayload::boss,
			ByteBufCodecs.stringUtf8(64), RaidCutscenePayload::name,
			RaidCutscenePayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
