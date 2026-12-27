package com.mayhem.raid;

import net.minecraft.server.level.ServerPlayer;

/** 테스트에서 컷씬을 건너뛴다. */
public final class RaidTestAccess {
	private RaidTestAccess() {
	}

	/** false면 직업 없이 예전 기본 구성으로 시작한다(직업과 관계없는 테스트) */
	public static void jobs(boolean on) {
		RaidJobs.off = !on;
	}

	/** 보스를 정하는 룰렛을 건너뛴다 */
	public static void skipRoll(net.minecraft.server.MinecraftServer server) {
		BossRaid.endRoll(server);
	}

	/** 고르지 않은 사람을 기다리지 않고 전장으로(그 사람은 봉인 중에 고른다) */
	public static void skipJobs(net.minecraft.server.MinecraftServer server) {
		BossRaid.endJobs(server);
	}

	/** 카드를 새로 내민다 */
	public static void offer(ServerPlayer hunter) {
		RaidJobs.offer(hunter);
	}

	public static void offerOnly(ServerPlayer hunter, net.minecraft.resources.Identifier job) {
		RaidJobs.offerOnly(hunter, job);
	}

	/** 지금 내민 카드 대신 이 직업을 바로 고르게 한다 */
	public static void clearJobs(net.minecraft.server.MinecraftServer server) {
		RaidState.get(server).clearJobs();
	}

	/** 결전 시간을 처음부터 다시 센다 */
	public static void fightAgain(net.minecraft.server.MinecraftServer server) {
		RaidState.get(server).setPhase(RaidPhase.FIGHT);
	}

	public static void unseal(net.minecraft.server.MinecraftServer server) {
		BossRaid.onUnseal(server);
	}

	public static boolean take(ServerPlayer hunter, net.minecraft.resources.Identifier job) {
		RaidJobs.offerOnly(hunter, job);
		return RaidJobs.pick(hunter, job);
	}

	/** 지금 나오는 컷씬. 없으면 null */
	public static RaidCutscenes.Kind cutscene() {
		return RaidCutscenes.playing();
	}

	public static String logLine(net.minecraft.server.MinecraftServer server, boolean huntersWin) {
		return RaidLog.line(server, huntersWin);
	}

	public static void skipCutscene(ServerPlayer boss) {
		RaidCutscenes.skip();
		BossGuard.endShift();
		BossBody.endAct(boss, BossAction.UNSEAL);
	}

	/** 지금 떠 있는 예고 */
	public static java.util.List<Telegraph> telegraphs() {
		return Telegraphs.casts().stream().map(cast -> cast.shape).toList();
	}

	/** 지금 판의 보스 정의만 바꾼다(몸은 그대로) */
	public static void define(BossDefinition def) {
		BossBody.define(def);
	}
}
