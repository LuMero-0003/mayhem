package com.mayhem.client;

import com.mayhem.client.screen.GameResultScreen;
import com.mayhem.network.GameHistoryPayloads;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

/** H 창 [기록] 탭의 목록(서버가 보낸 월드 기록, 2026-12-20). 상세를 받으면 지금 화면 위에 결과 화면을 연다(닫으면 돌아옴). */
public final class ClientGameHistory {
	private static List<GameHistoryPayloads.Summary> games = List.of();
	private static int version;

	private ClientGameHistory() {
	}

	public static List<GameHistoryPayloads.Summary> games() {
		return games;
	}

	/** 목록이 바뀔 때마다 오른다(화면 다시 그리기 판단). */
	public static int version() {
		return version;
	}

	public static void requestList() {
		ClientPlayNetworking.send(new GameHistoryPayloads.Request(-1));
	}

	public static void requestDetail(int id) {
		ClientPlayNetworking.send(new GameHistoryPayloads.Request(id));
	}

	public static void receive(GameHistoryPayloads.History payload) {
		games = List.copyOf(payload.games());
		version++;
	}

	public static void receive(Minecraft minecraft, GameHistoryPayloads.Detail payload) {
		minecraft.gui.setScreen(new GameResultScreen(payload.result(), minecraft.gui.screen()));
	}

	public static void reset() {
		games = List.of();
		version++;
	}
}
