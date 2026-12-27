package com.mayhem.command;

import com.mayhem.Mayhem;
import com.mayhem.ServerMemory;
import com.mayhem.raid.BossRaid;
import com.mayhem.raid.BossRegistry;
import com.mayhem.raid.RaidPhase;
import com.mayhem.raid.RaidState;
import com.mayhem.raid.RaidTeams;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import io.netty.channel.ChannelHandler;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionProviderCheck;
import net.minecraft.server.permissions.Permissions;
import org.jspecify.annotations.Nullable;

/**
 * 개발 환경 전용 테스트 봇(2026-12-20): 서버 안에서 연결을 흉내 낸 오프라인 플레이어(바닐라 GameTest 가짜 플레이어와 같은 방식).
 * 움직이지 않고 서 있기만 하며, 죽으면 바로 부활한다. 배포 JAR에서는 명령이 등록되지 않는다.
 */
public final class TestBots {
	private static final PermissionProviderCheck<CommandSourceStack> GAME_MASTER =
			Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER));
	private static final Set<UUID> BOTS = ServerMemory.set();
	/** 보스가 된 봇이 고를 보스. null이면 무작위 */
	private static @Nullable Identifier boss;

	static {
		ServerMemory.onStop(() -> boss = null);
	}

	private TestBots() {
	}

	public static void init() {
		if (!FabricLoader.getInstance().isDevelopmentEnvironment()) return;
		net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register(
				(dispatcher, registryAccess, environment) -> register(dispatcher));
		ServerTickEvents.END_SERVER_TICK.register(TestBots::tick);
	}

	private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal(Mayhem.MOD_ID)
				.then(Commands.literal("bot")
						.requires(GAME_MASTER)
						.then(Commands.literal("add")
								.then(Commands.argument("name", StringArgument.word()).executes(TestBots::add)))
						.then(Commands.literal("remove")
								.then(Commands.argument("name", StringArgument.word()).executes(TestBots::remove)))
						.then(Commands.literal("boss")
								.then(Commands.argument("boss", StringArgument.word()).executes(TestBots::boss)))
						.then(Commands.literal("list").executes(TestBots::list))));
	}

	private static int add(CommandContext<CommandSourceStack> ctx) {
		String name = StringArgument.getString(ctx, "name");
		CommandSourceStack source = ctx.getSource();
		MinecraftServer server = source.getServer();
		if (!name.matches("[A-Za-z0-9_]{3,16}")) {
			source.sendFailure(Component.literal("봇 이름은 영문·숫자·_ 3~16자"));
			return 0;
		}
		if (server.getPlayerList().getPlayerByName(name) != null) {
			source.sendFailure(Component.literal(name + "은(는) 이미 접속 중"));
			return 0;
		}
		GameProfile profile = UUIDUtil.createOfflineProfile(name);
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
		ServerPlayer bot = new ServerPlayer(server, source.getLevel(), profile, ClientInformation.createDefault());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(new ChannelHandler[] {connection});
		server.getPlayerList().placeNewPlayer(connection, bot, cookie);
		BOTS.add(bot.getUUID());
		bot.teleportTo(source.getLevel(), source.getPosition().x, source.getPosition().y, source.getPosition().z,
				Set.of(), source.getRotation().y, 0, true);
		Mayhem.LOGGER.info("[TestBots] {} added by {}", name, source.getTextName());
		source.sendSuccess(() -> Component.literal("테스트 봇 " + name + " 추가"), true);
		return 1;
	}

	private static int remove(CommandContext<CommandSourceStack> ctx) {
		String name = StringArgument.getString(ctx, "name");
		ServerPlayer bot = ctx.getSource().getServer().getPlayerList().getPlayerByName(name);
		if (bot == null || !BOTS.remove(bot.getUUID())) {
			ctx.getSource().sendFailure(Component.literal(name + "은(는) 테스트 봇이 아님"));
			return 0;
		}
		bot.connection.onDisconnect(new DisconnectionDetails(Component.literal("테스트 봇 제거")));
		ctx.getSource().sendSuccess(() -> Component.literal("테스트 봇 " + name + " 제거"), true);
		return 1;
	}

	/** 보스전에서 보스가 된 봇이 정해 둔 보스를 고른다 */
	public static void pickBoss(MinecraftServer server) {
		if (boss != null && RaidState.get(server).phase() == RaidPhase.PICK) {
			RaidTeams.boss(server).filter(player -> BOTS.contains(player.getUUID())).ifPresent(player -> BossRaid.pickBoss(player, boss));
		}
	}

	/** 봇이 보스가 되면 고를 보스를 정해 둔다(random = 시간이 다 되면 무작위). 다시 바꿀 때까지 이어진다 */
	private static int boss(CommandContext<CommandSourceStack> ctx) {
		String name = StringArgument.getString(ctx, "boss");
		MinecraftServer server = ctx.getSource().getServer();
		if (!name.equals("random") && BossRegistry.ids(server).stream().noneMatch(id -> id.equals(Identifier.tryBuild(Mayhem.MOD_ID, name)))) {
			ctx.getSource().sendFailure(Component.literal("없는 보스: " + name + " (random, " + String.join(", ", BossRegistry.ids(server).stream().map(Identifier::getPath).toList()) + ")"));
			return 0;
		}
		boss = name.equals("random") ? null : Mayhem.id(name);
		ctx.getSource().sendSuccess(() -> Component.literal("봇이 고를 보스: " + name), true);
		return 1;
	}

	private static int list(CommandContext<CommandSourceStack> ctx) {
		StringBuilder names = new StringBuilder();
		for (UUID id : BOTS) {
			ServerPlayer bot = ctx.getSource().getServer().getPlayerList().getPlayer(id);
			if (bot != null) names.append(names.isEmpty() ? "" : ", ").append(bot.getScoreboardName());
		}
		String text = names.isEmpty() ? "테스트 봇 없음" : "테스트 봇: " + names;
		ctx.getSource().sendSuccess(() -> Component.literal(text), false);
		return BOTS.size();
	}

	/** 실제 클라이언트가 이동 패킷마다 부르는 tick을 대신 부르고, 죽으면 클라이언트처럼 부활을 요청한다. */
	private static void tick(MinecraftServer server) {
		if (BOTS.isEmpty()) return;
		BOTS.removeIf(id -> server.getPlayerList().getPlayer(id) == null);
		pickBoss(server);
		for (UUID id : BOTS) {
			ServerPlayer bot = server.getPlayerList().getPlayer(id);
			if (bot == null) continue;
			if (bot.isDeadOrDying()) {
				bot.connection.handleClientCommand(
						new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
				continue;
			}
			if (server.getTickCount() % 10 == 0) bot.level().getChunkSource().move(bot);
			// 클라이언트의 차원 이동 완료 응답을 대신한다. 없으면 다른 차원에서 계속 무적이다
			if (bot.isChangingDimension()) bot.hasChangedDimension();
			bot.doTick();
		}
	}
}
