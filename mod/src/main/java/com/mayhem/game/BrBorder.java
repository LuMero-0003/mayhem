package com.mayhem.game;

import com.mayhem.ServerMemory;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.border.WorldBorder;

/**
 * 배틀로얄 자기장 규칙(2026-12-14).
 * <ul>
 * <li>자기장 = 열린 월드보더({@link OpenBorder}): 밖에서도 블록 설치·파괴·상호작용이 되고 벽을 지나갈 수 있다.</li>
 * <li>피해: 1초마다 (벗어난 거리 ÷ 5) × 블록당 피해 × 단계 배수. 바닐라 경계 피해·완충 거리는 쓰지 않는다.</li>
 * <li>축소 10초 전 공지, 마지막 축소부터 생존자 발광(설정).</li>
 * <li>연장전(2026-12-20): 마지막 축소가 끝나고 대기 시간 뒤 {@link #OVERTIME_SIZE}칸까지 축소, 다시 대기 시간 뒤 붕괴 =
 * 자기장 0으로 보고 모두 피해, 피해는 {@link #COLLAPSE_STEP_TICKS}마다 {@link #COLLAPSE_DAMAGE}씩 커진다.</li>
 * <li>높이 자기장({@link BrHeightZone}): 벗어난 높이도 같은 식의 피해.</li>
 * </ul>
 */
public final class BrBorder {
	/** 피해 계산의 거리 단위(블록). */
	public static final double DAMAGE_DISTANCE_UNIT = 5;
	public static final int WARNING_TICKS = 200;
	/** 연장전 단계 수: 0.5칸 축소, 붕괴 */
	public static final int OVERTIME_STAGES = 2;
	public static final double OVERTIME_SIZE = 0.5;
	public static final float COLLAPSE_DAMAGE = 2;
	public static final int COLLAPSE_STEP_TICKS = 200;
	private static int warnedShrink = -1;
	private static int warnedGame = -1;
	private static final Map<UUID, Long> GLOW = ServerMemory.map();

	private BrBorder() {
	}

	/** 매 tick: 진행 중 배틀로얄이면 오버월드 경계를 연다. */
	static void tickOpen(MinecraftServer server) {
		GameState state = GameState.get(server);
		OpenBorder.setOpen(server.overworld().getWorldBorder(), state.battleRoyale() && state.phase() != GamePhase.LOBBY);
	}

	/** 지금 단계의 피해 배수(축소가 시작될 때마다 1씩, 최소 1). */
	public static int stageMultiplier(GameState state) {
		return Math.max(1, state.battleRoyaleRun().shrinksStarted());
	}

	/** 경계 밖 거리 d에서의 초당 피해. */
	public static float damageAt(double outside, float damagePerBlock, int multiplier) {
		return outside <= 0 ? 0 : (float) (outside / DAMAGE_DISTANCE_UNIT * damagePerBlock * multiplier);
	}

	/** 붕괴(연장전 마지막) 뒤 모두가 받는 초당 피해: 붕괴 전 0. */
	public static float collapseDamage(GameState state, BattleRoyaleSettings settings) {
		if (state.battleRoyaleRun().shrinksStarted() < settings.phases() + OVERTIME_STAGES) {
			return 0;
		}
		long since = Math.max(0, state.elapsedTicks() - settings.shrinkStartTicks(settings.phases() + 1));
		return COLLAPSE_DAMAGE * (1 + since / COLLAPSE_STEP_TICKS);
	}

	/** 1초마다: 경계 밖 생존자 피해, 축소 예고, 최종 발광. */
	static void tickSecond(MinecraftServer server) {
		GameState state = GameState.get(server);
		if (!BattleRoyale.isRunning(state)) {
			return;
		}
		BattleRoyaleSettings settings = state.battleRoyaleSettings();
		ServerLevel level = server.overworld();
		WorldBorder border = level.getWorldBorder();
		border.setDamagePerBlock(0);
		int multiplier = stageMultiplier(state);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (player.level() != level || player.gameMode() != GameType.SURVIVAL && player.gameMode() != GameType.ADVENTURE
					|| !player.isAlive()) {
				continue;
			}
			int[] bounds = BrHeightZone.bounds(player);
			double vertical = BrHeightZone.outside(player.getY(), bounds);
			if (vertical != 0) {
				player.sendSystemMessage(Component.translatable(vertical > 0 ? "mayhem.br.height_above" : "mayhem.br.height_below")
						.withStyle(net.minecraft.ChatFormatting.RED), true);
			}
			double outside = Math.max(-border.getDistanceToBorder(player), Math.abs(vertical));
			float damage = Math.max(damageAt(outside, settings.damagePerBlock(), multiplier), collapseDamage(state, settings));
			// 자기장 산책자: 자기장 밖 피해 감소
			damage *= (float) (1 - com.mayhem.augment.ModAttributes.value(player, com.mayhem.augment.ModAttributes.BR_BORDER_RESIST));
			if (damage > 0) {
				player.hurtServer(level, level.damageSources().outOfBorder(), damage);
			}
		}
		warnShrink(server, state, settings);
		finalGlow(server, state, settings);
	}

	private static void warnShrink(MinecraftServer server, GameState state, BattleRoyaleSettings settings) {
		if (warnedGame != state.gameId()) {
			warnedGame = state.gameId();
			warnedShrink = -1;
		}
		int next = state.battleRoyaleRun().shrinksStarted();
		if (next >= settings.phases() || warnedShrink >= next) {
			return;
		}
		long left = settings.shrinkStartTicks(next) - state.elapsedTicks();
		if (left > WARNING_TICKS || left <= 0) {
			return;
		}
		warnedShrink = next;
		server.getPlayerList().broadcastSystemMessage(Component.translatable("mayhem.br.shrink_soon",
				(int) ((left + 19) / 20), (int) settings.sizeAfter(next)), false);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.MASTER,
					0.8F, 0.7F);
		}
	}

	private static void finalGlow(MinecraftServer server, GameState state, BattleRoyaleSettings settings) {
		if (!settings.options().finalGlow() || state.battleRoyaleRun().shrinksStarted() < settings.phases()) {
			return;
		}
		BattleRoyaleRun run = state.battleRoyaleRun();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (run.livesOf(player.getStringUUID()) > 0 && player.gameMode() == GameType.SURVIVAL) {
				if (GLOW.put(player.getUUID(), (long) state.gameId()) == null) {
					player.sendSystemMessage(Component.translatable("mayhem.br.final_glow"), true);
				}
				player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, false, false, true));
			}
		}
	}

	static void reset() {
		GLOW.clear();
		warnedShrink = -1;
	}
}
