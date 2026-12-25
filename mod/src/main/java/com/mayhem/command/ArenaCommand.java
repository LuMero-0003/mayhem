package com.mayhem.command;

import com.mayhem.Mayhem;
import com.mayhem.raid.Arena;
import com.mayhem.raid.ArenaDefinition;
import com.mojang.brigadier.context.CommandContext;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * 개발 환경 전용 전투맵 편집: {@code /mayhem arena load <맵>}으로 자리 0에 놓고 이동(보호 없음) → 고치기 →
 * {@code save <맵>}이 {@code <실행 폴더>/arena_export/<맵>/}에 조각 파일을 쓴다(소스의 structure/boss_arena/<맵>/으로 옮긴다).
 */
public final class ArenaCommand {
	private static final int SLOT = 0;

	private ArenaCommand() {
	}

	public static void init() {
		if (!FabricLoader.getInstance().isDevelopmentEnvironment()) {
			return;
		}
		net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) ->
				dispatcher.register(Commands.literal(Mayhem.MOD_ID).then(Commands.literal("arena")
						.requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
						.then(Commands.literal("load").then(Commands.argument("name", StringArgument.word()).executes(ArenaCommand::load)))
						.then(Commands.literal("save").then(Commands.argument("name", StringArgument.word()).executes(ArenaCommand::save)))
						.then(Commands.literal("clear").executes(ctx -> {
							Arena.clear(ctx.getSource().getServer(), SLOT, () -> reply(ctx, "전투맵을 지웠습니다"));
							return 1;
						})))));
	}

	private static void reply(CommandContext<CommandSourceStack> ctx, String text) {
		ctx.getSource().sendSuccess(() -> Component.literal(text), true);
	}

	private static int load(CommandContext<CommandSourceStack> ctx) {
		var server = ctx.getSource().getServer();
		var id = Mayhem.id(StringArgument.getString(ctx, "name"));
		Arena.place(server, id, SLOT, ok -> {
			if (!ok) {
				ctx.getSource().sendFailure(Component.literal("전투맵을 놓지 못했습니다: " + id));
				return;
			}
			Arena.unprotect(SLOT);
			reply(ctx, "전투맵을 놓았습니다: " + id);
			if (ctx.getSource().getPlayer() != null) {
				BlockPos at = Arena.origin(SLOT).offset(ArenaDefinition.get(server, id).orElseThrow().camps().getFirst());
				ctx.getSource().getPlayer().teleportTo(Arena.level(server), at.getX() + 0.5, at.getY() + 1, at.getZ() + 1.5, Set.of(),
						135F, 0F, true);
			}
		});
		return 1;
	}

	private static int save(CommandContext<CommandSourceStack> ctx) {
		var server = ctx.getSource().getServer();
		String name = StringArgument.getString(ctx, "name");
		var def = ArenaDefinition.get(server, Mayhem.id(name));
		ServerLevel level = Arena.level(server);
		if (def.isEmpty() || level == null) {
			ctx.getSource().sendFailure(Component.literal("없는 전투맵: " + name));
			return 0;
		}
		Path folder = FabricLoader.getInstance().getGameDir().resolve("arena_export").resolve(name);
		Vec3i size = def.get().size();
		try {
			Files.createDirectories(folder);
			for (int x = 0; x < size.getX(); x += Arena.PIECE) {
				for (int z = 0; z < size.getZ(); z += Arena.PIECE) {
					Vec3i piece = new Vec3i(Math.min(Arena.PIECE, size.getX() - x), size.getY(), Math.min(Arena.PIECE, size.getZ() - z));
					// 상자는 놓을 때 새로 만들므로 저장하지 않는다
					StructureTemplate template = StructureTemplate.createFromWorld(level, Arena.origin(SLOT).offset(x, 0, z), piece,
							"mayhem", false, List.of(Blocks.AIR, Blocks.CHEST));
					StructureTemplateManager.save(folder.resolve(x / Arena.PIECE + "_" + z / Arena.PIECE + ".nbt"), template, false);
				}
			}
		} catch (IOException e) {
			Mayhem.LOGGER.error("Could not save arena {}", name, e);
			ctx.getSource().sendFailure(Component.literal("저장 실패: " + e.getMessage()));
			return 0;
		}
		reply(ctx, "저장했습니다: " + folder.toAbsolutePath());
		return 1;
	}
}
