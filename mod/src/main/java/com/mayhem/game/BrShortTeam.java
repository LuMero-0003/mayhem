package com.mayhem.game;

import com.mayhem.Mayhem;
import com.mayhem.augment.AugmentService;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * 배틀로얄 팀전 인원 부족 보정(2026-12-20): 가장 큰 팀보다 인원이 적은 팀의 팀원은
 * <ul>
 * <li>시작 때 선택권 = 빠진 팀원 몫(시작 선택권 × 부족 인원)의 절반을 남은 팀원이 나눠 가짐(내림, 최소 1).
 * 시작 선택권 = 기본 설정(xp_rules.start_tokens) + 시작 효과(선발대). 예: 시작 7장, 2인 팀 대 1인 팀 → 혼자인 팀원 +3(총 10장).
 * 체력 보정이 같이 있어서 절반만 준다(2026-12-20 결정).</li>
 * <li>판 내내 최대 체력 +{@link #HEALTH_PER_MISSING} × 부족 인원(transient, 1초마다 다시 붙임).</li>
 * </ul>
 * 팀 배정(BattleRoyaleRun.teams)은 판 동안 그대로라 탈락·접속 끊김으로 줄어도 보정은 바뀌지 않는다.
 */
public final class BrShortTeam {
	public static final double HEALTH_PER_MISSING = 0.15;
	private static final Identifier MODIFIER = Mayhem.id("br_short_team");

	private BrShortTeam() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 == 0) {
				server.getPlayerList().getPlayers().forEach(BrShortTeam::applyHealth);
			}
		});
	}

	/** 팀 번호 → 인원 */
	private static Map<Integer, Integer> sizes(BattleRoyaleRun run) {
		Map<Integer, Integer> sizes = new HashMap<>();
		run.teams().values().forEach(team -> sizes.merge(team, 1, Integer::sum));
		return sizes;
	}

	/** 이 플레이어 팀이 가장 큰 팀보다 모자란 인원(개인전·팀 없음 0) */
	public static int missing(BattleRoyaleRun run, String uuid) {
		Integer team = run.teams().get(uuid);
		if (team == null) {
			return 0;
		}
		Map<Integer, Integer> sizes = sizes(run);
		int largest = sizes.values().stream().mapToInt(Integer::intValue).max().orElse(0);
		return Math.max(0, largest - sizes.getOrDefault(team, largest));
	}

	/** 보정 선택권 수 */
	public static int bonusTokens(int startTokens, int missing, int teamSize) {
		if (missing <= 0 || teamSize <= 0 || startTokens <= 0) {
			return 0;
		}
		return Math.max(1, startTokens * missing / (2 * teamSize));
	}

	/** 이 판 시작 선택권 = 기본 설정 + 시작 효과(선발대) */
	public static int startTokens(MinecraftServer server) {
		return GameState.get(server).xpRules().startTokens()
				+ (StartEffects.has(server, StartEffects.Effect.HEAD_START) ? 1 : 0);
	}

	/** 배틀로얄 시작(팀 배정 직후): 선택권 지급·체력 보정·안내 */
	static void onStart(MinecraftServer server, BattleRoyaleRun run, List<ServerPlayer> players) {
		if (!run.teamGame()) {
			return;
		}
		int start = startTokens(server);
		Map<Integer, Integer> sizes = sizes(run);
		for (ServerPlayer player : players) {
			int missing = missing(run, player.getStringUUID());
			if (missing <= 0) {
				continue;
			}
			int size = sizes.getOrDefault(run.teams().get(player.getStringUUID()), 1);
			int tokens = bonusTokens(start, missing, size);
			if (tokens > 0) {
				AugmentService.grantTokens(player, tokens);
			}
			applyHealth(player);
			player.sendSystemMessage(Component.translatable("mayhem.br.short_team", tokens,
					Math.round(missing * HEALTH_PER_MISSING * 100)).withStyle(ChatFormatting.AQUA));
		}
	}

	static void applyHealth(ServerPlayer player) {
		AttributeInstance health = player.getAttribute(Attributes.MAX_HEALTH);
		if (health == null) {
			return;
		}
		GameState state = GameState.get(player.level().getServer());
		int missing = BattleRoyale.isRunning(state) ? missing(state.battleRoyaleRun(), player.getStringUUID()) : 0;
		double amount = missing * HEALTH_PER_MISSING;
		AttributeModifier current = health.getModifier(MODIFIER);
		if (amount <= 0) {
			if (current != null) {
				health.removeModifier(MODIFIER);
				player.setHealth(Math.min(player.getHealth(), player.getMaxHealth()));
			}
			return;
		}
		if (current == null || current.amount() != amount) {
			health.addOrUpdateTransientModifier(new AttributeModifier(MODIFIER, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		}
	}
}
