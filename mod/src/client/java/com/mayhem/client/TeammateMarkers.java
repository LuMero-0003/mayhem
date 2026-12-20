package com.mayhem.client;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 배틀로얄 팀전 팀원 표시(2026-12-20): 팀원 머리 위에 팀 색 "▼ 이름"을 벽 너머로도 항상 그린다.
 * 바닐라 이름표는 웅크리면 벽 너머에서 사라지고 투명화면 보이지 않아, 팀원을 잃어버리던 문제(제보)를 막는다.
 * 팀은 바닐라 스코어보드 팀(mayhem_br_*) 동기화로 안다. 32칸 안이면 상태창(StatusWindowClient) 위에 그린다.
 * 그리기는 프레임마다 보간 위치에(LevelExtractorStatusWindowMixin).
 */
public final class TeammateMarkers {
	private static final double NEAR = 32;
	private static List<Player> mates = List.of();

	private TeammateMarkers() {
	}

	public static void tick(Minecraft minecraft) {
		var player = minecraft.player;
		if (player == null || minecraft.level == null) {
			mates = List.of();
			return;
		}
		var team = player.getTeam();
		if (team == null || !team.getName().startsWith(com.mayhem.game.BrTeams.PREFIX)) {
			mates = List.of();
			return;
		}
		List<Player> list = new java.util.ArrayList<>();
		for (Player other : minecraft.level.players()) {
			if (other != player && other.getTeam() == team && other.isAlive() && !other.isSpectator()) {
				list.add(other);
			}
		}
		mates = list;
	}

	/** 지금 표시 중인 팀원인가(테스트용) */
	public static boolean shows(int entityId) {
		return mates.stream().anyMatch(p -> p.getId() == entityId);
	}

	public static void render() {
		Minecraft minecraft = Minecraft.getInstance();
		var viewer = minecraft.player;
		if (mates.isEmpty() || viewer == null || minecraft.level == null) {
			return;
		}
		float partial = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		Vec3 eye = viewer.getEyePosition(partial);
		for (Player mate : mates) {
			if (mate.isRemoved() || mate.level() != minecraft.level) {
				continue;
			}
			Vec3 pos = mate.getPosition(partial);
			double distance = pos.distanceTo(eye);
			// 가까우면 상태창(체력·방어 2~3줄) 위, 멀면 머리 바로 위
			Vec3 at = pos.add(0, mate.getBbHeight() + (distance <= NEAR ? 1.85 : 0.6), 0);
			// 멀어도 읽히도록 거리에 비례해 키운다
			float scale = (float) (0.32 * Math.max(1, distance / 12));
			int color = mate.getTeamColor() != 0xFFFFFF ? 0xFF000000 | mate.getTeamColor() : 0xFF55FF55;
			String label = "\u25BC " + mate.getPlainTextName() + (distance > NEAR ? " (" + Math.round(distance) + "m)" : "");
			Gizmos.billboardText(label, at, TextGizmo.Style.forColorAndCentered(color).withScale(scale)).setAlwaysOnTop();
		}
	}
}
