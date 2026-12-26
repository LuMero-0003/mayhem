package com.mayhem.network;

import com.mayhem.Mayhem;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * S2C: 토벌자의 직업 화면(서버 계산, 바뀐 때만). 고르는 중이 아니면 offered가 비어 있다.
 *
 * @param canRedraw 다시 뽑기가 남았는지
 * @param seconds   고를 수 있는 남은 시간
 * @param party     토벌대 전원(나 포함)과 고른 직업
 */
public record RaidJobsPayload(List<Card> offered, boolean canRedraw, int seconds, List<Member> party) implements CustomPacketPayload {
	public static final Type<RaidJobsPayload> TYPE = new Type<>(Mayhem.id("raid_jobs"));
	public static final RaidJobsPayload NONE = new RaidJobsPayload(List.of(), false, 0, List.of());

	/** @param augment 기본 증강과 그 아이콘, kit 직업 기본템 */
	public record Card(Identifier id, Identifier augment, Optional<Identifier> icon, List<String> tags, List<ItemStack> kit) {
		static final StreamCodec<RegistryFriendlyByteBuf, Card> CODEC = StreamCodec.composite(
				Identifier.STREAM_CODEC, Card::id,
				Identifier.STREAM_CODEC, Card::augment,
				ByteBufCodecs.optional(Identifier.STREAM_CODEC), Card::icon,
				ByteBufCodecs.stringUtf8(64).apply(ByteBufCodecs.list(8)), Card::tags,
				ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list(16)), Card::kit,
				Card::new);

		/** ItemStack은 equals가 없어 내용으로 비교한다(바뀐 때만 보내기 위해) */
		@Override
		public boolean equals(Object other) {
			return other instanceof Card card && id.equals(card.id) && kit.size() == card.kit.size();
		}

		@Override
		public int hashCode() {
			return id.hashCode();
		}
	}

	public record Member(String name, Optional<Identifier> job, boolean ready) {
		static final StreamCodec<RegistryFriendlyByteBuf, Member> CODEC = StreamCodec.composite(
				ByteBufCodecs.stringUtf8(64), Member::name,
				ByteBufCodecs.optional(Identifier.STREAM_CODEC), Member::job,
				ByteBufCodecs.BOOL, Member::ready,
				Member::new);
	}

	public static final StreamCodec<RegistryFriendlyByteBuf, RaidJobsPayload> CODEC = StreamCodec.composite(
			Card.CODEC.apply(ByteBufCodecs.list(8)), RaidJobsPayload::offered,
			ByteBufCodecs.BOOL, RaidJobsPayload::canRedraw,
			ByteBufCodecs.VAR_INT, RaidJobsPayload::seconds,
			Member.CODEC.apply(ByteBufCodecs.collection(ArrayList::new, 256)), RaidJobsPayload::party,
			RaidJobsPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
