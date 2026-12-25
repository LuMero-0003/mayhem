package com.mayhem.test;

import com.mayhem.raid.RaidDimension;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;

/** 보스전 클라이언트·실제 월드 검증. GameTest 서버는 모드 차원을 만들지 않아 차원 확인은 여기서 한다. */
public class RaidClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			require(world.getServer().computeOnServer(s -> RaidDimension.level(s) != null), "arena dimension exists");
			require(world.getServer().computeOnServer(s -> RaidDimension.level(s).getBlockState(new BlockPos(0, 64, 0)).isAir()),
					"arena dimension is empty");
		}
	}

	static void require(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}