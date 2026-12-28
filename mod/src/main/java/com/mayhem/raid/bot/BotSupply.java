package com.mayhem.raid.bot;

import com.mayhem.raid.Arena;
import com.mayhem.raid.ArenaDefinition;
import com.mayhem.raid.BossRaid;
import com.mayhem.raid.RaidPhase;
import com.mayhem.raid.RaidState;
import com.mayhem.raid.BossBody;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** 봇들이 상자를 나눠 맡는다. 보급이 다시 채워지면(5분마다, 페이즈가 바뀔 때) 다시 열어 볼 수 있다. */
public final class BotSupply {
	/** 다시 채우는 간격({@code BossRaid}의 보급과 같다) */
	private static final int REFILL = 6000;

	private final Set<BlockPos> opened = new HashSet<>();
	private final Map<UUID, BlockPos> claims = new HashMap<>();
	private long round = -1;

	/** 이 봇이 갈 상자. 남은 것이 없으면 null */
	@Nullable BlockPos claim(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		RaidState raid = RaidState.get(server);
		long now = raid.phase() == RaidPhase.SEAL ? 0 : 1 + BossBody.currentStage() * 100L + raid.phaseTicks() / REFILL;
		if (now != round) {
			// 결전이 시작될 때는 채워지지 않는다
			if (now != 1) {
				opened.clear();
			}
			claims.clear();
			round = now;
		}
		BlockPos mine = claims.get(player.getUUID());
		if (mine != null && !opened.contains(mine)) {
			return mine;
		}
		List<BlockPos> chests = BossRaid.definition(server).flatMap(def -> ArenaDefinition.get(server, def.arena())).map(ArenaDefinition::chests).orElse(List.of());
		BlockPos next = chests.stream().map(at -> Arena.origin(raid.slot()).offset(at))
				.filter(at -> !opened.contains(at) && !claims.containsValue(at) && player.level().getBlockEntity(at) != null)
				.min(Comparator.comparingDouble(at -> Vec3.atCenterOf(at).distanceToSqr(player.position()))).orElse(null);
		if (next == null) {
			claims.remove(player.getUUID());
		} else {
			claims.put(player.getUUID(), next);
		}
		return next;
	}

	void opened(BlockPos chest) {
		opened.add(chest);
	}

	void clear() {
		opened.clear();
		claims.clear();
		round = -1;
	}
}
