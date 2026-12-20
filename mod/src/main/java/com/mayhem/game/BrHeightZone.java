package com.mayhem.game;

import com.mayhem.ServerMemory;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * 배틀로얄 높이 자기장(2026-12-20): 블록을 쌓고 하늘에서 활만 쏘거나 땅 밑에 숨어 템포를 죽이는 것을 막는다.
 * <ul>
 * <li>기준 = 그 자리의 원래 지형 표면(월드 생성기 높이, 플레이어가 쌓은 블록·나무·건물 무시).</li>
 * <li>범위 = 기준 ± {@link #START_RANGE}에서 자기장이 줄어드는 만큼 ± {@link #END_RANGE}까지 좁아진다(자기장 크기 비례).</li>
 * <li>{@link BrOptions#heightZone()}: 끄기 / 마지막 단계만(마지막 축소가 시작된 뒤, 야생 기본) / 항상(아레나).</li>
 * <li>벗어난 거리만큼 옆 자기장과 같은 피해({@link BrBorder}). 오버월드만.</li>
 * </ul>
 * 수치는 임시.
 */
public final class BrHeightZone {
	public static final int START_RANGE = 64;
	public static final int END_RANGE = 12;
	/** 지형 높이 캐시 칸 크기(블록) */
	private static final int CELL = 4;
	private static final Map<Long, Integer> SURFACE = ServerMemory.map();

	private BrHeightZone() {
	}

	/** 지금 높이 자기장 반폭(칸), 꺼져 있으면 0. */
	public static int range(GameState state, double borderSize) {
		if (!BattleRoyale.isRunning(state)) {
			return 0;
		}
		BattleRoyaleSettings settings = state.battleRoyaleSettings();
		int mode = settings.options().heightZone();
		if (mode == BrOptions.HEIGHT_OFF
				|| mode == BrOptions.HEIGHT_FINAL && state.battleRoyaleRun().shrinksStarted() < settings.phases()) {
			return 0;
		}
		return rangeFor(settings.borderStart(), settings.borderEnd(), borderSize);
	}

	/** 자기장 크기가 시작 → 마지막 크기로 줄어드는 만큼 시작 범위 → 마지막 범위. */
	public static int rangeFor(double start, double end, double size) {
		double t = start <= end ? 1 : Math.clamp((start - size) / (start - end), 0, 1);
		return (int) Math.round(START_RANGE - (START_RANGE - END_RANGE) * t);
	}

	/** 그 자리의 원래 지형 표면 높이(생성기 기준, 물 표면 포함). */
	public static int surface(ServerLevel level, int x, int z) {
		int cx = Math.floorDiv(x, CELL);
		int cz = Math.floorDiv(z, CELL);
		long key = ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
		Integer cached = SURFACE.get(key);
		if (cached != null) {
			return cached;
		}
		if (SURFACE.size() > 200_000) {
			SURFACE.clear();
		}
		var source = level.getChunkSource();
		int y = source.getGenerator().getFirstFreeHeight(cx * CELL + CELL / 2, cz * CELL + CELL / 2,
				Heightmap.Types.WORLD_SURFACE_WG, level, source.randomState());
		SURFACE.put(key, y);
		return y;
	}

	/** 이 플레이어의 높이 범위 [아래, 위], 꺼져 있거나 오버월드가 아니면 null. */
	public static int[] bounds(ServerPlayer player) {
		ServerLevel level = player.level();
		if (level != level.getServer().overworld()) {
			return null;
		}
		int range = range(GameState.get(level.getServer()), level.getWorldBorder().getSize());
		if (range <= 0) {
			return null;
		}
		int base = surface(level, player.getBlockX(), player.getBlockZ());
		return new int[] {base - range, base + range};
	}

	/** 범위를 벗어난 거리(위는 +, 아래는 -, 안이면 0). */
	public static double outside(double y, int[] bounds) {
		if (bounds == null) {
			return 0;
		}
		if (y > bounds[1]) {
			return y - bounds[1];
		}
		return y < bounds[0] ? y - bounds[0] : 0;
	}
}
