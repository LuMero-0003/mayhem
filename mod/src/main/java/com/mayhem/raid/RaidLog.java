package com.mayhem.raid;

import com.mayhem.game.GameState;
import com.mayhem.game.PlayerStats;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;

/** 판이 끝날 때 서버 로그에 남기는 한 줄: 승률·결전 시간·직업별 활약을 모아 보기 위한 것 */
final class RaidLog {
	private RaidLog() {
	}

	/** 판이 아직 끝나지 않았을 때(단계·직업이 남아 있을 때) 부른다 */
	static String line(MinecraftServer server, boolean huntersWin) {
		RaidState raid = RaidState.get(server);
		long seconds = raid.phaseTicks() / 20;
		long fight = switch (raid.phase()) {
			case FIGHT -> seconds;
			case COLLAPSE -> raid.settings().fightSeconds() + seconds;
			default -> 0;
		};
		StringBuilder line = new StringBuilder("winner=").append(huntersWin ? "hunters" : "boss")
				.append(" boss=").append(raid.boss().map(Object::toString).orElse("none"))
				.append(" hunters=").append(raid.lives().size())
				.append(" end=").append(raid.phase().getSerializedName())
				.append(" fight=").append(fight).append('s')
				.append(" phase=").append(BossBody.currentStage() + 1)
				.append(" health=").append(BossBody.healthLine());
		Map<String, PlayerStats> stats = GameState.get(server).stats();
		for (UUID id : raid.lives().keySet()) {
			PlayerStats own = stats.getOrDefault(id.toString(), PlayerStats.empty(raid.name(id)));
			line.append(" | ").append(raid.name(id))
					.append(" job=").append(raid.job(id).map(Object::toString).orElse("none"))
					.append(" lives=").append(raid.lives(id))
					.append(" damage=").append(Math.round(own.damageDealt()))
					.append(" deaths=").append(own.deaths())
					.append(" support=").append(Math.round(own.support()));
		}
		return line.toString();
	}
}
