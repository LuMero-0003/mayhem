package com.mayhem.test;

import com.mayhem.raid.Arena;
import com.mayhem.raid.RaidDimension;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/** 보스전 클라이언트·실제 월드 검증. GameTest 서버는 모드 차원을 만들지 않아 차원 확인은 여기서 한다. */
public class RaidClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			require(world.getServer().computeOnServer(s -> RaidDimension.level(s) != null), "arena dimension exists");
			require(world.getServer().computeOnServer(s -> RaidDimension.level(s).getBlockState(new BlockPos(0, 64, 0)).isAir()),
					"arena dimension is empty");
			showArena(context, world);
		}
	}

	/** 실제 전용 차원에 전투맵을 놓고 위·진지 높이에서 찍는다(design 확인용 스크린샷) */
	private static void showArena(ClientGameTestContext context, TestSingleplayerContext world) {
		var canyon = com.mayhem.Mayhem.id("canyon");
		boolean[] placed = new boolean[2];
		world.getServer().runOnServer(s -> Arena.place(s, canyon, 1, ok -> {
			placed[0] = true;
			placed[1] = ok;
		}));
		context.waitFor(mc -> placed[0], 400);
		require(placed[1], "canyon placed in the arena dimension");
		context.runOnClient(mc -> mc.options.renderDistance().set(12));
		view(context, world, "raid_arena_top", 48, 100, 48, 0F, 90F);
		view(context, world, "raid_arena_angle", 48, 58, -4, 0F, 48F);
		view(context, world, "raid_arena_camp", 74.5, 14, 74.5, 135F, 2F);
		view(context, world, "raid_arena_stands", 56, 13, 40, 180F, -4F);
		boolean[] cleared = new boolean[1];
		world.getServer().runOnServer(s -> {
			ServerPlayer player = s.getPlayerList().getPlayers().getFirst();
			player.teleportTo(s.overworld(), 0.5, 100, 0.5, Set.of(), 0F, 0F, true);
			Arena.clear(s, 1, () -> cleared[0] = true);
		});
		context.waitFor(mc -> cleared[0], 400);
	}

	private static void view(ClientGameTestContext context, TestSingleplayerContext world, String name, double x, double y, double z,
			float yaw, float pitch) {
		world.getServer().runOnServer(s -> {
			ServerPlayer player = s.getPlayerList().getPlayers().getFirst();
			player.setGameMode(GameType.SPECTATOR);
			BlockPos origin = Arena.origin(1);
			player.teleportTo(Arena.level(s), origin.getX() + x, origin.getY() + y, origin.getZ() + z, Set.of(), yaw, pitch, true);
		});
		context.waitTicks(30);
		world.getConnection().waitForChunksRender(true, TestServerConnection.DEFAULT_CHUNK_LOAD_TIMEOUT);
		context.takeScreenshot(TestScreenshotOptions.of(name));
	}

	static void require(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}