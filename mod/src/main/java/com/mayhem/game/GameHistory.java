package com.mayhem.game;

import com.mayhem.Mayhem;
import com.mayhem.network.GameHistoryPayloads;
import com.mayhem.network.GameResultPayload;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.Unpooled;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

/**
 * 게임 결과 기록(2026-12-20, SavedData {@code mayhem:game_history}): 게임이 끝날 때마다 결과 화면 내용을 월드에 쌓는다.
 * 월드에 저장되므로 월드를 초기화하면 같이 사라진다. 최근 {@link #MAX_GAMES}판만 남긴다.
 * 상세 결과는 결과 패킷 형식 그대로 바이트로 저장한다: {@link GameResultPayload}의 형식을 바꾸면 {@link #FORMAT}을 올린다
 * (옛 기록은 요약만 보이고 상세는 열리지 않는다).
 */
public final class GameHistory extends SavedData {
	public static final int MAX_GAMES = 50;
	public static final int FORMAT = 2;
	/** 목록 줄 툴팁에 보이는 순위 줄 수 */
	public static final int SUMMARY_ROWS = 16;

	private record Game(int id, long endedAt, boolean battleRoyale, long durationTicks, Component headline,
			List<String> winners, int players, int format, ByteBuffer data, boolean bossRaid) {
		static final Codec<Game> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(Game::id),
				Codec.LONG.fieldOf("ended_at").forGetter(Game::endedAt),
				Codec.BOOL.fieldOf("battle_royale").forGetter(Game::battleRoyale),
				Codec.LONG.fieldOf("duration").forGetter(Game::durationTicks),
				ComponentSerialization.CODEC.fieldOf("headline").forGetter(Game::headline),
				Codec.STRING.listOf().optionalFieldOf("winners", List.of()).forGetter(Game::winners),
				Codec.INT.fieldOf("players").forGetter(Game::players),
				Codec.INT.fieldOf("format").forGetter(Game::format),
				Codec.BYTE_BUFFER.fieldOf("data").forGetter(Game::data),
				Codec.BOOL.optionalFieldOf("boss_raid", false).forGetter(Game::bossRaid)
		).apply(i, Game::new));

		GameHistoryPayloads.Summary summary(MinecraftServer server) {
			GameResultPayload result = decode(server, this);
			List<GameHistoryPayloads.Row> rows = result == null ? List.of() : result.players().stream()
					.limit(SUMMARY_ROWS).map(GameHistoryPayloads.Row::of).toList();
			return new GameHistoryPayloads.Summary(id, endedAt, battleRoyale, durationTicks, headline, winners, players,
					result != null, rows, bossRaid);
		}
	}

	private static final Codec<GameHistory> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.optionalFieldOf("next_id", 1).forGetter(h -> h.nextId),
			Game.CODEC.listOf().optionalFieldOf("games", List.of()).forGetter(h -> h.games)
	).apply(i, GameHistory::new));

	public static final SavedDataType<GameHistory> TYPE = new SavedDataType<>(Mayhem.id("game_history"), GameHistory::new,
			CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private int nextId;
	private final List<Game> games = new ArrayList<>();

	public GameHistory() {
		this(1, List.of());
	}

	private GameHistory(int nextId, List<Game> games) {
		this.nextId = nextId;
		this.games.addAll(games);
	}

	public static GameHistory get(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	public static void register() {
		PayloadTypeRegistry.serverboundPlay().register(GameHistoryPayloads.Request.TYPE, GameHistoryPayloads.Request.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(GameHistoryPayloads.History.TYPE, GameHistoryPayloads.History.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(GameHistoryPayloads.Detail.TYPE, GameHistoryPayloads.Detail.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(GameHistoryPayloads.Request.TYPE,
				(payload, context) -> handle(context.player(), payload.id()));
	}

	/** 끝난 게임 결과를 기록한다(결과를 보낼 때 한 번). */
	public static void add(MinecraftServer server, GameResultPayload result) {
		GameHistory history = get(server);
		List<String> winners = result.players().stream().filter(GameResultPayload.Entry::winner)
				.map(GameResultPayload.Entry::name).toList();
		history.games.add(new Game(history.nextId++, System.currentTimeMillis(), result.battleRoyale(),
				result.durationTicks(), result.headline(), winners, result.players().size(), FORMAT,
				ByteBuffer.wrap(encode(server, result)), result.boss().isPresent()));
		while (history.games.size() > MAX_GAMES) {
			history.games.removeFirst();
		}
		history.setDirty();
	}

	/** 최근 것부터 요약 목록. */
	public static List<GameHistoryPayloads.Summary> summaries(MinecraftServer server) {
		List<Game> games = get(server).games;
		List<GameHistoryPayloads.Summary> list = new ArrayList<>(games.size());
		for (int i = games.size() - 1; i >= 0; i--) {
			list.add(games.get(i).summary(server));
		}
		return list;
	}

	/** 저장된 상세 결과. 없거나 형식이 다르면 null. */
	public static @Nullable GameResultPayload detail(MinecraftServer server, int id) {
		for (Game game : get(server).games) {
			if (game.id() == id) {
				return decode(server, game);
			}
		}
		return null;
	}

	private static @Nullable GameResultPayload decode(MinecraftServer server, Game game) {
		if (game.format() != FORMAT) {
			return null;
		}
		RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(game.data().duplicate()),
				server.registryAccess());
		try {
			return GameResultPayload.CODEC.decode(buf);
		} catch (RuntimeException e) {
			Mayhem.LOGGER.warn("Game history {} could not be read: {}", game.id(), e.toString());
			return null;
		} finally {
			buf.release();
		}
	}

	private static byte[] encode(MinecraftServer server, GameResultPayload result) {
		RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess());
		try {
			GameResultPayload.CODEC.encode(buf, result);
			byte[] bytes = new byte[buf.readableBytes()];
			buf.readBytes(bytes);
			return bytes;
		} finally {
			buf.release();
		}
	}

	private static void handle(ServerPlayer player, int id) {
		MinecraftServer server = player.level().getServer();
		if (id < 0) {
			ServerPlayNetworking.send(player, new GameHistoryPayloads.History(summaries(server)));
			return;
		}
		GameResultPayload result = detail(server, id);
		if (result == null) {
			Mayhem.LOGGER.debug("Game history {} requested by {} is unavailable", id, player.getPlainTextName());
			player.sendSystemMessage(Component.translatable("mayhem.screen.status.history.unavailable"), true);
			return;
		}
		ServerPlayNetworking.send(player, new GameHistoryPayloads.Detail(id, result));
	}
}
