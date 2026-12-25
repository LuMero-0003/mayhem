package com.mayhem.network;

import com.mayhem.Mayhem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 지난 게임 결과 기록(2026-12-20, H 창 [기록] 탭). 서버 월드 저장 {@code GameHistory}가 원본. */
public final class GameHistoryPayloads {
	private GameHistoryPayloads() {
	}

	/** C2S: 기록 목록(id &lt; 0) 또는 한 판의 상세 결과 요청. */
	public record Request(int id) implements CustomPacketPayload {
		public static final Type<Request> TYPE = new Type<>(Mayhem.id("game_history_request"));
		public static final StreamCodec<FriendlyByteBuf, Request> CODEC =
				ByteBufCodecs.VAR_INT.<FriendlyByteBuf>cast().map(Request::new, Request::id);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * 목록 한 줄.
	 *
	 * @param endedAt  끝난 시각(서버 기준 epoch ms)
	 * @param detail   상세 결과를 열 수 있는지(옛 형식으로 저장된 기록은 요약만)
	 * @param rows     목록 줄에 마우스를 올렸을 때의 순위 요약(결과 화면 순서, 상세를 열 수 없으면 비어 있음)
	 */
	public record Summary(int id, long endedAt, boolean battleRoyale, long durationTicks, Component headline,
			List<String> winners, int players, boolean detail, List<Row> rows, boolean bossRaid) {
		public static final StreamCodec<RegistryFriendlyByteBuf, Summary> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, Summary::id,
				ByteBufCodecs.VAR_LONG, Summary::endedAt,
				ByteBufCodecs.BOOL, Summary::battleRoyale,
				ByteBufCodecs.VAR_LONG, Summary::durationTicks,
				ComponentSerialization.STREAM_CODEC, Summary::headline,
				ByteBufCodecs.stringUtf8(64).<RegistryFriendlyByteBuf>cast().apply(ByteBufCodecs.list(64)), Summary::winners,
				ByteBufCodecs.VAR_INT, Summary::players,
				ByteBufCodecs.BOOL, Summary::detail,
				Row.CODEC.<RegistryFriendlyByteBuf>cast().apply(ByteBufCodecs.list(16)), Summary::rows,
				ByteBufCodecs.BOOL, Summary::bossRaid,
				Summary::new);
	}

	/** 순위 요약 한 줄. level -1 = 퇴장한 플레이어(증강 정보 없음). */
	public record Row(String name, boolean winner, int playerKills, int mobKills, int deaths, int level) {
		public static final StreamCodec<io.netty.buffer.ByteBuf, Row> CODEC = StreamCodec.composite(
				ByteBufCodecs.stringUtf8(64), Row::name,
				ByteBufCodecs.BOOL, Row::winner,
				ByteBufCodecs.VAR_INT, Row::playerKills,
				ByteBufCodecs.VAR_INT, Row::mobKills,
				ByteBufCodecs.VAR_INT, Row::deaths,
				ByteBufCodecs.VAR_INT, Row::level,
				Row::new);

		public static Row of(GameResultPayload.Entry entry) {
			return new Row(entry.name(), entry.winner(), entry.playerKills(), entry.mobKills(), entry.deaths(), entry.level());
		}
	}

	/** S2C: 기록 목록(최근 것부터). */
	public record History(List<Summary> games) implements CustomPacketPayload {
		public static final Type<History> TYPE = new Type<>(Mayhem.id("game_history"));
		public static final StreamCodec<RegistryFriendlyByteBuf, History> CODEC = Summary.CODEC
				.apply(ByteBufCodecs.collection(ArrayList::new, 256)).map(History::new, h -> new ArrayList<>(h.games()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** S2C: 한 판의 상세 결과(결과 화면과 같은 내용). */
	public record Detail(int id, GameResultPayload result) implements CustomPacketPayload {
		public static final Type<Detail> TYPE = new Type<>(Mayhem.id("game_history_detail"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Detail> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, Detail::id,
				GameResultPayload.CODEC, Detail::result,
				Detail::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}
}
