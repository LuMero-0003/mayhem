package com.mayhem.raid.boss;

import com.mayhem.Mayhem;
import com.mayhem.ServerMemory;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * 엔더 드래곤의 소리(2026-12-27 사용자 결정): 전용 음원 없이 바닐라 음원 여러 개를 겹친다. 한 소리의 겹은
 * {@code raid.ender_dragon.<이름>_<1부터>}이고, 음원·크기·음높이는 sounds.json에 있다. {@code scene_}은 클라이언트가 컷씬에서 낸다.
 */
public final class DragonSounds {
	public static final Identifier BOSS = Mayhem.id("ender_dragon");
	/** 들리는 거리 = 16칸 × 음량: 보스의 탑뷰 카메라에도 들리게. sounds.json의 volume은 이 값으로 나눈 것이다 */
	private static final float LOUD = 5;
	/** 이름 → 겹마다 늦게 시작하는 tick */
	private static final Map<String, int[]> MIXES = Map.ofEntries(
			Map.entry("claw", new int[] {0, 0}),
			Map.entry("inhale", new int[] {0, 0, 2}),
			Map.entry("inhale_2", new int[] {0, 0, 0, 0}),
			Map.entry("breath", new int[] {0, 0, 0}),
			Map.entry("breath_2", new int[] {0, 0, 0, 0}),
			Map.entry("breath_on", new int[] {0, 0}),
			Map.entry("tail_ready", new int[] {0}),
			Map.entry("tail", new int[] {0, 5}),
			Map.entry("rush_ready", new int[] {0, 0}),
			Map.entry("rush", new int[] {0, 0}),
			Map.entry("rush_hit", new int[] {0, 0}),
			Map.entry("wingbeat_ready", new int[] {0, 0}),
			Map.entry("wingbeat", new int[] {0, 0, 0}),
			Map.entry("reflect", new int[] {0}),
			Map.entry("crystal_cast", new int[] {0, 0}),
			Map.entry("crystal_land", new int[] {0, 0, 0}),
			Map.entry("crystal_hit", new int[] {0}),
			Map.entry("crystal_break", new int[] {0, 0, 0}),
			Map.entry("crystal_beam", new int[] {0}),
			Map.entry("topple", new int[] {0, 10, 10}),
			Map.entry("takeoff", new int[] {0, 0, 0, 0}),
			Map.entry("flyby", new int[] {0, 0, 0, 0}),
			Map.entry("dive", new int[] {0, 0}),
			Map.entry("dive_hit", new int[] {0, 0, 0}),
			Map.entry("land", new int[] {0, 0}),
			Map.entry("scene_intro", new int[] {0, 4, 26, 48, 80}),
			Map.entry("scene_unseal", new int[] {0, 8, 16, 16, 16, 26, 32, 34}),
			Map.entry("scene_shift_2", new int[] {26, 26, 11, 0, 57, 56, 37}),
			Map.entry("scene_boss_defeat", new int[] {6, 10, 44, 44, 52, 86}),
			Map.entry("scene_boss_win", new int[] {10, 12, 40}));

	private static final List<Late> LATE = ServerMemory.list();

	private static final class Late {
		private final ServerLevel level;
		private final Vec3 at;
		private final Identifier id;
		private int left;

		private Late(ServerLevel level, Vec3 at, Identifier id, int left) {
			this.level = level;
			this.at = at;
			this.id = id;
			this.left = left;
		}
	}

	private DragonSounds() {
	}

	public static Set<String> names() {
		return MIXES.keySet();
	}

	/** 겹마다 늦게 시작하는 tick. 그런 소리가 없으면 비어 있다 */
	public static int[] delays(String name) {
		return MIXES.getOrDefault(name, new int[0]).clone();
	}

	/** layer는 0부터 */
	public static Identifier event(String name, int layer) {
		return Mayhem.id("raid.ender_dragon." + name + "_" + (layer + 1));
	}

	static void play(ServerLevel level, Vec3 at, String name) {
		int[] delays = MIXES.get(name);
		for (int i = 0; i < delays.length; i++) {
			if (delays[i] == 0) {
				sound(level, at, event(name, i));
			} else {
				LATE.add(new Late(level, at, event(name, i), delays[i]));
			}
		}
	}

	private static void sound(ServerLevel level, Vec3 at, Identifier id) {
		level.playSound(null, at.x, at.y, at.z, SoundEvent.createVariableRangeEvent(id), SoundSource.PLAYERS, LOUD, 1F);
	}

	static void forget() {
		LATE.clear();
	}

	/** 보스전 tick마다 */
	static void tick() {
		LATE.removeIf(late -> {
			if (--late.left > 0) {
				return false;
			}
			sound(late.level, late.at, late.id);
			return true;
		});
	}
}
