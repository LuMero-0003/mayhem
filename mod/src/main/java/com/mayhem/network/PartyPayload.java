package com.mayhem.network;

import com.mayhem.Mayhem;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** S2C 팀 HUD(5 tick마다, 바뀐 경우만): 나를 뺀 팀원의 상태. 팀이 없으면 빈 목록. */
public record PartyPayload(List<Member> members) implements CustomPacketPayload {
	/** WAITING = 부활을 기다리는 중, OUT = 탈락 */
	public enum Status {
		ALIVE,
		WAITING,
		OUT,
		OFFLINE
	}

	public record Member(String name, Status status, float health, float maxHealth, float absorption, int lives, int respawn, int color) {
		public static final StreamCodec<ByteBuf, Member> CODEC = StreamCodec.composite(
				ByteBufCodecs.stringUtf8(64), Member::name,
				ByteBufCodecs.idMapper(i -> Status.values()[Math.floorMod(i, Status.values().length)], Status::ordinal), Member::status,
				ByteBufCodecs.FLOAT, Member::health,
				ByteBufCodecs.FLOAT, Member::maxHealth,
				ByteBufCodecs.FLOAT, Member::absorption,
				ByteBufCodecs.VAR_INT, Member::lives,
				ByteBufCodecs.VAR_INT, Member::respawn,
				ByteBufCodecs.INT, Member::color,
				Member::new);

		public float fraction() {
			return Math.clamp(health / Math.max(1, maxHealth), 0F, 1F);
		}
	}

	public static final Type<PartyPayload> TYPE = new Type<>(Mayhem.id("party"));
	public static final StreamCodec<ByteBuf, PartyPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.<ByteBuf, Member, List<Member>>collection(ArrayList::new, Member.CODEC, 256), PartyPayload::members,
			PartyPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
