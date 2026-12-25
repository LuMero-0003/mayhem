package com.mayhem.network;

import net.minecraft.server.level.ServerPlayer;

/** 테스트에서 패키지 내부 처리 경로(handle)를 직접 호출하기 위한 접근자. */
public final class AdminNetworkingTestAccess {
	private AdminNetworkingTestAccess() {
	}

	public static boolean isAdmin(ServerPlayer player) {
		return AdminNetworking.isAdmin(player);
	}

	/** 권한 확인을 건너뛴다: mock 플레이어는 op로 만들 수 없다 */
	public static void run(ServerPlayer player, AdminActionPayload payload) {
		AdminNetworking.run(player, payload);
	}

	public static void handle(ServerPlayer player, AdminActionPayload payload) {
		AdminNetworking.handle(player, payload);
	}
}
