package com.mayhem.raid;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** 보스전의 편: 보스 1명과 나머지 전원(토벌대). */
public final class RaidTeams {
	private RaidTeams() {
	}

	public static boolean isBoss(MinecraftServer server, UUID player) {
		return RaidState.get(server).bossId().filter(player::equals).isPresent();
	}

	/** 둘 다 토벌대인지 */
	public static boolean hunters(MinecraftServer server, UUID a, UUID b) {
		return !isBoss(server, a) && !isBoss(server, b);
	}

	/** 보스와 토벌대가 서로 피해를 줄 수 있는 단계인지 */
	/** 토벌자이거나 토벌자의 소환수·동물인지: 토벌대가 놓은 덫과 지뢰를 건드리지 않는다 */
	public static boolean hunterSide(MinecraftServer server, net.minecraft.world.entity.LivingEntity entity) {
		RaidState raid = RaidState.get(server);
		UUID id = entity instanceof ServerPlayer ? entity.getUUID() : com.mayhem.pet.TamerBonus.owner(entity);
		return raid.phase() != RaidPhase.NONE && id != null && raid.hunter(id);
	}

	public static boolean fighting(MinecraftServer server) {
		return RaidState.get(server).phase().fighting();
	}

	/** 접속 중인 보스 */
	public static Optional<ServerPlayer> boss(MinecraftServer server) {
		return RaidState.get(server).bossId().map(server.getPlayerList()::getPlayer);
	}

	/** 접속 중인 토벌대(탈락 포함) */
	public static List<ServerPlayer> hunters(MinecraftServer server) {
		return RaidState.get(server).lives().keySet().stream().map(server.getPlayerList()::getPlayer).filter(Objects::nonNull).toList();
	}

	/** 목숨이 남은 토벌자 수 */
	public static int hunterCount(MinecraftServer server) {
		return (int) RaidState.get(server).lives().values().stream().filter(left -> left > 0).count();
	}
}
