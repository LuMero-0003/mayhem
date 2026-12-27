package com.mayhem.raid;

import com.mayhem.ServerMemory;
import com.mayhem.fx.SkillFx;
import com.mayhem.network.RaidCutscenePayload;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 보스전 컷씬의 서버 쪽: 전투맵에 있는 모두에게 시작을 알리고, 끝날 때까지 참가자가 다치지 않게 한다. 카메라·입력 잠금은 클라이언트가 한다.
 * 시간은 보스전 tick으로 센다.
 */
public final class RaidCutscenes {
	public enum Kind {
		/** 봉인된 보스를 보여 준다. 봉인 시간은 그대로 흐른다 */
		INTRO(110),
		UNSEAL(74),
		/** 무적 시간과 같다: 음악의 전환음(최대 0.5초 기다린 뒤 3.2초)이 다 들어간다 */
		SHIFT(BossBody.SHIFT_TICKS),
		HUNTERS_WIN(110),
		BOSS_WIN(100);

		public final int ticks;

		Kind(int ticks) {
			this.ticks = ticks;
		}

		public boolean ending() {
			return this == HUNTERS_WIN || this == BOSS_WIN;
		}
	}

	/** 봉인이 풀리는 컷씬에서 사슬이 끊기는 때 */
	public static final int CHAINS_BREAK = 16;
	/** 쓰러지는 보스: 무릎이 닿는 때와 온몸이 무너지는 때(모델 자세와 같다) */
	public static final int KNEEL = 6;
	public static final int COLLAPSE = 44;

	private static @Nullable Kind playing;
	private static int age;
	private static Vec3 at = Vec3.ZERO;
	private static @Nullable ServerLevel level;

	private RaidCutscenes() {
	}

	static void register() {
		PayloadTypeRegistry.clientboundPlay().register(RaidCutscenePayload.TYPE, RaidCutscenePayload.CODEC);
		ServerMemory.onStop(RaidCutscenes::skip);
	}

	static void play(ServerPlayer boss, Kind kind) {
		playing = kind;
		age = 0;
		at = boss.position();
		level = boss.level();
		RaidCutscenePayload payload = new RaidCutscenePayload(kind, at, boss.yBodyRot,
				boss.getAttachedOrElse(BossBody.BOSS, com.mayhem.Mayhem.id("none")), boss.getPlainTextName());
		for (ServerPlayer player : boss.level().getServer().getPlayerList().getPlayers()) {
			if (player.level() == level && ServerPlayNetworking.canSend(player, RaidCutscenePayload.TYPE)) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}

	/** 컷씬 때문에 아무도 다치지 않는 동안인지 */
	public static boolean running() {
		return playing != null;
	}

	static @Nullable Kind playing() {
		return playing;
	}

	static void skip() {
		playing = null;
		level = null;
	}

	static void tick() {
		if (playing == null) {
			return;
		}
		age++;
		if (playing == Kind.HUNTERS_WIN && age == KNEEL) {
			dust(60, 2.5);
		} else if (playing == Kind.HUNTERS_WIN && age == COLLAPSE) {
			dust(200, 4);
			SkillFx.spawn(level, at, "pillar_break", 9, 50, null);
		}
		if (age >= playing.ticks) {
			skip();
		}
	}

	private static void dust(int count, double spread) {
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SMOOTH_SANDSTONE.defaultBlockState()), at.x, at.y + 1, at.z,
				count, spread, 0.6, spread, 0.2);
		level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, at.x, at.y + 0.5, at.z, count / 5, spread, 0.3, spread, 0.02);
	}
}
