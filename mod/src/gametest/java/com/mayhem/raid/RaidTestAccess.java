package com.mayhem.raid;

import net.minecraft.server.level.ServerPlayer;

/** 테스트에서 컷씬을 건너뛴다. */
public final class RaidTestAccess {
	private RaidTestAccess() {
	}

	public static void skipCutscene(ServerPlayer boss) {
		RaidCutscenes.skip();
		BossGuard.endShift();
		BossBody.endAct(boss, BossAction.UNSEAL);
	}
}