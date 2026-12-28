package com.mayhem.raid;

import com.mayhem.combat.DamageCredit;
import com.mayhem.game.GameResults;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** 자동 대전에서 보스가 한 일: 페이즈마다 스킬별 사용·적중·피해·처치와 머문 시간. */
final class RaidBossRecord {
	private static final class Use {
		private int casts;
		/** 한 번이라도 맞힌 사용. 여러 번 맞는 공격도 1 */
		private int landed;
		private double damage;
		private int kills;
	}

	/** "스킬@페이즈" */
	private final Map<String, Use> uses = new TreeMap<>();
	/** 스킬마다 마지막 사용을 시작한 페이즈. 맞히면 지운다 */
	private final Map<String, String> pending = new TreeMap<>();
	/** 페이즈는 셋까지 */
	private final int[] ticks = new int[3];
	private long lastAction;
	private long lastTail;
	private float health;
	private double healed;

	void listen() {
		ServerTickEvents.END_SERVER_TICK.register(this::tick);
		DamageCredit.CREDITED.register(credit -> {
			String skill = GameResults.logKey(credit);
			if (credit.target() instanceof ServerPlayer hunter && hunter(hunter) && skill.startsWith("b|")) {
				hit(hunter.level().getServer(), skill.substring(2), credit.amount());
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer hunter && hunter(hunter)) {
				DamageCredit.Credit credit = DamageCredit.describe(hunter, source);
				String by = credit != null && credit.attacker() != hunter ? GameResults.logKey(credit).replaceFirst("^b\\|", "") : source.getMsgId();
				use(by, stage(hunter.level().getServer())).kills++;
			}
		});
	}

	private static boolean hunter(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		return RaidState.get(server).phase().fighting() && !RaidTeams.isBoss(server, player.getUUID());
	}

	private static int stage(MinecraftServer server) {
		return RaidTeams.boss(server).map(BossBody::stage).orElse(0);
	}

	private Use use(String skill, int stage) {
		return uses.computeIfAbsent(skill + "@" + (stage + 1), key -> new Use());
	}

	private void tick(MinecraftServer server) {
		ServerPlayer boss = RaidTeams.boss(server).orElse(null);
		if (boss == null || !RaidState.get(server).phase().fighting()) {
			health = 0;
			return;
		}
		int stage = BossBody.stage(boss);
		ticks[stage]++;
		if (health > 0) {
			healed += Math.max(0, boss.getHealth() - health);
		}
		health = boss.getHealth();
		BossAction action = boss.getAttached(BossBody.ACTION);
		if (action != null && action.start() != lastAction) {
			lastAction = action.start();
			String skill = skill(action.name());
			if (skill != null) {
				cast(skill, stage);
			}
		}
		TailSwipe tail = boss.getAttached(TailSwipe.STATE);
		if (tail != null && tail.start() != lastTail) {
			lastTail = tail.start();
			cast("dragon_tail", stage);
		}
	}

	/** 피해 출처의 이름으로. 한 번의 사용에 이어지는 동작과 공격이 아닌 동작은 null */
	private static String skill(String action) {
		return switch (action) {
			case "giant_slam" -> "giant_fist";
			case "dragon_claw_left", "dragon_claw_right" -> "dragon_claw";
			case "dragon_inhale" -> "dragon_breath";
			case "giant_fist", "giant_charge", "giant_upheaval", "giant_boulder", "giant_leap",
					"dragon_wingbeat", "dragon_rush", "dragon_crystal", "dragon_flight" -> action;
			default -> null;
		};
	}

	private void cast(String skill, int stage) {
		use(skill, stage).casts++;
		pending.put(skill, skill + "@" + (stage + 1));
	}

	private void hit(MinecraftServer server, String skill, float amount) {
		String cast = pending.remove(skill);
		if (cast != null) {
			uses.get(cast).landed++;
		}
		use(skill, stage(server)).damage += amount;
	}

	/** 한 판의 기록 한 줄을 내고 비운다: 스킬@페이즈=사용/적중/피해/처치 */
	String take() {
		StringBuilder line = new StringBuilder("phase seconds");
		for (int i = 0; i < ticks.length; i++) {
			line.append(' ').append(ticks[i] / 20);
			ticks[i] = 0;
		}
		line.append(String.format(Locale.ROOT, " | healed %.0f |", healed));
		uses.forEach((key, use) -> line.append(String.format(Locale.ROOT, " %s=%d/%d/%.0f/%d", key, use.casts, use.landed, use.damage, use.kills)));
		uses.clear();
		pending.clear();
		healed = 0;
		health = 0;
		return line.toString();
	}
}