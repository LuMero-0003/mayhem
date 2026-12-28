package com.mayhem.command;

import com.mayhem.Mayhem;
import com.mayhem.ServerMemory;
import com.mayhem.raid.BossRaid;
import com.mayhem.raid.BossRegistry;
import com.mayhem.raid.RaidPhase;
import com.mayhem.raid.RaidState;
import com.mayhem.raid.RaidTeams;
import com.mayhem.raid.bot.BotBody;
import com.mayhem.raid.bot.BotLevel;
import com.mayhem.raid.bot.RaidBots;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionProviderCheck;
import net.minecraft.server.permissions.Permissions;
import org.jspecify.annotations.Nullable;

/**
 * 개발 환경 전용 테스트 봇(2026-12-20): 서버 안에서 연결을 흉내 낸 오프라인 플레이어(바닐라 GameTest 가짜 플레이어와 같은 방식).
 * 보스전에서는 정한 실력으로 싸우고({@link RaidBots}), 실력이 off면 서 있기만 한다. 죽으면 바로 부활한다. 배포 JAR에서는 명령이 등록되지 않는다.
 */
public final class TestBots {
	private static final PermissionProviderCheck<CommandSourceStack> GAME_MASTER =
			Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER));
	/** fill로 한 번에 넣는 수 */
	private static final int MOST = 15;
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
						.then(Commands.literal("fill")
								.then(Commands.argument("count", IntegerArgument.integer(1, MOST)).executes(TestBots::fill)))
						.then(Commands.literal("level")
								.then(Commands.argument("level", StringArgument.word()).executes(TestBots::level)))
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
		join(source, name);
		source.sendSuccess(() -> Component.literal("테스트 봇 " + name + " 추가"), true);
		return 1;
	}

	private static void join(CommandSourceStack source, String name) {
		BotBody bot = RaidBots.add(name, source.getLevel());
		bot.player().teleportTo(source.getLevel(), source.getPosition().x, source.getPosition().y, source.getPosition().z,
				Set.of(), source.getRotation().y, 0, true);
		Mayhem.LOGGER.info("[TestBots] {} added by {}", name, source.getTextName());
	}

	/** 봇이 count명이 될 때까지 Bot1, Bot2…를 넣는다 */
	private static int fill(CommandContext<CommandSourceStack> ctx) {
		int count = IntegerArgument.getInteger(ctx, "count");
		CommandSourceStack source = ctx.getSource();
		int added = 0;
		for (int i = 1; RaidBots.all().size() < count; i++) {
			if (source.getServer().getPlayerList().getPlayerByName("Bot" + i) == null) {
				join(source, "Bot" + i);
				added++;
			}
		}
		int total = added;
		source.sendSuccess(() -> Component.literal("테스트 봇 " + total + "명 추가, 모두 " + RaidBots.all().size() + "명"), true);
		return added;
	}

	private static int level(CommandContext<CommandSourceStack> ctx) {
		String name = StringArgument.getString(ctx, "level");
		BotLevel level = Arrays.stream(BotLevel.values()).filter(each -> each.name().equalsIgnoreCase(name)).findFirst().orElse(null);
		if (level == null) {
			ctx.getSource().sendFailure(Component.literal("봇 실력: off, rookie, normal, expert"));
			return 0;
		}
		RaidBots.level(level);
		ctx.getSource().sendSuccess(() -> Component.literal("봇 실력: " + level.name().toLowerCase(Locale.ROOT)), true);
		return 1;
	}

	private static int remove(CommandContext<CommandSourceStack> ctx) {
		String name = StringArgument.getString(ctx, "name");
		if (!RaidBots.remove(name)) {
			ctx.getSource().sendFailure(Component.literal(name + "은(는) 테스트 봇이 아님"));
			return 0;
		}
		ctx.getSource().sendSuccess(() -> Component.literal("테스트 봇 " + name + " 제거"), true);
		return 1;
	}

	/** 보스전에서 보스가 된 봇이 정해 둔 보스를 고른다 */
	public static void pickBoss(MinecraftServer server) {
		if (boss != null && RaidState.get(server).phase() == RaidPhase.PICK) {
			RaidTeams.boss(server).filter(player -> RaidBots.find(player.getScoreboardName()) != null).ifPresent(player -> BossRaid.pickBoss(player, boss));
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
		String names = String.join(", ", RaidBots.all().stream().map(BotBody::name).toList());
		String text = names.isEmpty() ? "테스트 봇 없음" : "테스트 봇(" + RaidBots.level().name().toLowerCase(Locale.ROOT) + "): " + names;
		ctx.getSource().sendSuccess(() -> Component.literal(text), false);
		return RaidBots.all().size();
	}

	private static void tick(MinecraftServer server) {
		if (!RaidBots.all().isEmpty()) {
			pickBoss(server);
			RaidBots.tick(server);
		}
	}
}
