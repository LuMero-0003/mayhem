package com.mayhem.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** 보스전(1 vs ALL): 전용 차원, 모드 분리, 증강 풀, 전투맵, 단계, 보스 규칙. */
public class RaidGameTests {
	/** 바닐라 최대 체력 한도(1024)를 넘는 보스 체력 */
	@GameTest
	public void maxHealthCapRaised(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(3100);
		check(helper, player.getMaxHealth() == 3100F, "above the vanilla cap, got " + player.getMaxHealth());
		helper.succeed();
	}

	private static void check(GameTestHelper helper, boolean ok, String message) {
		if (!ok) {
			helper.fail(message);
		}
	}
}