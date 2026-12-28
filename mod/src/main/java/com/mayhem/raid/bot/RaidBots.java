package com.mayhem.raid.bot;

import com.mayhem.ServerMemory;
import com.mayhem.raid.RaidPhase;
import com.mayhem.raid.RaidState;
import com.mayhem.raid.RaidTeams;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

/** 접속해 있는 봇들(개발용): {@code /mayhem bot}과 자동 대전이 같이 쓴다. */
public final class RaidBots {
	private static final class Fighter {
		private final BotBody body;
		private final HunterBrain hunter;
		private final BossBrain boss;

		private Fighter(BotBody body) {
			this.body = body;
			this.hunter = new HunterBrain(body, SUPPLY);
			this.boss = new BossBrain(body);
		}
	}

	private static final BotSupply SUPPLY = new BotSupply();
	private static final List<Fighter> FIGHTERS = ServerMemory.list();
	/** 새 서버의 실력. 봇이 서 있어야 하는 테스트는 OFF로 바꿔 둔다 */
	private static BotLevel usual = BotLevel.NORMAL;
	private static BotLevel hunters = usual;
	private static BotLevel boss = usual;

	static {
		ServerMemory.onStop(() -> level(usual));
	}

	private RaidBots() {
	}

	public static void usual(BotLevel level) {
		usual = level;
		level(level);
	}

	public static void level(BotLevel level) {
		hunters = level;
		boss = level;
	}

	public static void levels(BotLevel hunterLevel, BotLevel bossLevel) {
		hunters = hunterLevel;
		boss = bossLevel;
	}

	public static BotLevel level() {
		return hunters;
	}

	public static BotBody add(String name, ServerLevel level) {
		BotBody body = new BotBody(name);
		body.join(level);
		FIGHTERS.add(new Fighter(body));
		return body;
	}

	public static @Nullable BotBody find(String name) {
		return FIGHTERS.stream().map(fighter -> fighter.body).filter(body -> body.name().equals(name)).findFirst().orElse(null);
	}

	/** 있던 봇을 내보낸다. 없으면 false */
	public static boolean remove(String name) {
		BotBody body = find(name);
		if (body == null) {
			return false;
		}
		if (body.online()) {
			body.leave("bot removed");
		}
		FIGHTERS.removeIf(fighter -> fighter.body == body);
		return true;
	}

	public static List<BotBody> all() {
		return FIGHTERS.stream().map(fighter -> fighter.body).toList();
	}

	public static void tick(MinecraftServer server) {
		if (FIGHTERS.isEmpty()) {
			return;
		}
		RaidPhase phase = RaidState.get(server).phase();
		if (phase == RaidPhase.NONE) {
			SUPPLY.clear();
		}
		for (Fighter fighter : new ArrayList<>(FIGHTERS)) {
			boolean isBoss = RaidTeams.isBoss(server, fighter.body.id());
			BotLevel level = isBoss ? boss : hunters;
			fighter.body.tick(level != BotLevel.OFF);
			if (!fighter.body.online() || level == BotLevel.OFF) {
				continue;
			}
			if (!isBoss) {
				fighter.hunter.tick(server, phase, level);
			} else if (phase.fighting()) {
				fighter.boss.tick(server, level);
			}
		}
	}
}
