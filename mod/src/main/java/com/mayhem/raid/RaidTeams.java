package com.mayhem.raid;

import java.util.UUID;
import net.minecraft.server.MinecraftServer;

/** 보스전의 편: 보스 1명과 나머지 전원(토벌대). */
public final class RaidTeams {
	private RaidTeams() {
	}

	public static boolean isBoss(MinecraftServer server, UUID player) {
		return false;
	}

	/** 둘 다 토벌대인지 */
	public static boolean hunters(MinecraftServer server, UUID a, UUID b) {
		return !isBoss(server, a) && !isBoss(server, b);
	}

	/** 보스와 토벌대가 서로 피해를 줄 수 있는 단계인지 */
	public static boolean fighting(MinecraftServer server) {
		return true;
	}
}
