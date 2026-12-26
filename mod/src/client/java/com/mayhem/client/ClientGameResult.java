package com.mayhem.client;

import com.mayhem.client.screen.GameResultScreen;
import com.mayhem.network.GameResultPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.player.LocalPlayer;

/**
 * 결과 패킷을 받으면 결과 화면을 연다. 사망 화면이 떠 있으면(마지막 사망으로 끝난 배틀로얄) 부활 뒤에 연다.
 * 즉시 리스폰에서는 결과가 사망보다 먼저 도착해 열린 화면을 부활 로딩 화면이 덮으므로, 그때는 다시 연다.
 */
public final class ClientGameResult {
	private static final int RESPAWN_TICKS = 40;
	private static GameResultPayload pending;
	/** 방금 연 결과와 그때의 플레이어(부활하면 새 객체로 바뀐다). RESPAWN_TICKS가 지나거나 사용자가 닫으면 비운다 */
	private static GameResultPayload opened;
	private static LocalPlayer openedFor;
	private static int openedTicks;

	private ClientGameResult() {
	}

	public static void receive(Minecraft minecraft, GameResultPayload payload) {
		com.mayhem.client.raid.RaidMusic.result(payload);
		pending = payload;
		tick(minecraft);
	}

	public static void tick(Minecraft minecraft) {
		if (opened != null) {
			if (minecraft.player != openedFor) {
				pending = opened;
				opened = null;
			} else if (!(minecraft.gui.screen() instanceof GameResultScreen) || ++openedTicks > RESPAWN_TICKS) {
				opened = null;
			}
		}
		if (pending == null || com.mayhem.client.raid.Cutscenes.busy() || minecraft.player == null || minecraft.gui.screen() instanceof DeathScreen
				|| minecraft.gui.screen() instanceof LevelLoadingScreen
				|| !minecraft.player.isAlive()) {
			return;
		}
		GameResultPayload payload = pending;
		pending = null;
		opened = payload;
		openedFor = minecraft.player;
		openedTicks = 0;
		minecraft.gui.setScreen(GameResultScreen.of(payload, null));
	}

	public static void reset() {
		pending = null;
		opened = null;
		openedFor = null;
	}
}
