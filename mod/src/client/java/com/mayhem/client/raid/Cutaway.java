package com.mayhem.client.raid;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 토벌자 탑뷰에서 카메라와 나 사이를 막는 기둥·벽을 화면에서만 걷어 낸다(2026-12-28). 맨 아래 한 칸은 남겨 길이 막힌 곳을 알 수 있다.
 * 블록·충돌·서버는 그대로이고, 청크를 그릴 때 읽는 블록만 빈칸이 된다({@code RenderSectionRegionCutawayMixin}, 다른 스레드에서 읽으므로 집합을 통째로 바꾼다).
 */
public final class Cutaway {
	/** 막는 것이 없어져도 이만큼 더 걷어 둔다(tick): 가장자리에서 깜빡이지 않게 */
	private static final int LINGER = 12;
	/** 한 번에 걷어 내는 범위: 막은 블록에서 옆으로 */
	private static final int REACH = 6;
	private static final int MOST = 4000;
	private static final double STEP = 0.4;

	private static final class Part {
		private final LongSet blocks;
		private final BlockPos low;
		private final BlockPos high;
		private int left = LINGER;

		private Part(LongSet blocks, BlockPos low, BlockPos high) {
			this.blocks = blocks;
			this.low = low;
			this.high = high;
		}
	}

	private static final List<Part> PARTS = new ArrayList<>();
	private static volatile LongSet hidden = LongSets.EMPTY_SET;
	private static @Nullable ClientLevel level;
	private static int floor;

	private Cutaway() {
	}

	/** 지금 화면에서 걷어 낸 블록인가. 청크를 그리는 스레드에서도 부른다 */
	public static boolean hides(BlockPos pos) {
		LongSet now = hidden;
		return !now.isEmpty() && now.contains(pos.asLong());
	}

	/** body의 지점마다 카메라 쪽(away)으로 막는 블록을 찾는다 */
	static void update(ClientLevel now, List<Vec3> body, Vec3 away, double feet) {
		int bottom = (int) Math.floor(feet + 0.01) + 1;
		if (level != now || Math.abs(bottom - floor) > 2) {
			clear();
			level = now;
			floor = bottom;
		}
		boolean changed = false;
		for (Part part : PARTS) {
			part.left--;
		}
		double length = away.length();
		BlockPos last = null;
		for (Vec3 point : body) {
			for (double far = 0; far <= length; far += STEP) {
				BlockPos pos = BlockPos.containing(point.add(away.scale(far / length)));
				if (pos.equals(last) || !blocks(now, pos)) {
					continue;
				}
				last = pos;
				Part part = PARTS.stream().filter(p -> p.blocks.contains(pos.asLong())).findFirst().orElse(null);
				if (part == null) {
					part = grow(now, pos);
					PARTS.add(part);
					dirty(part);
					changed = true;
				}
				part.left = LINGER;
			}
		}
		for (Part part : List.copyOf(PARTS)) {
			if (part.left <= 0) {
				PARTS.remove(part);
				dirty(part);
				changed = true;
			}
		}
		if (changed) {
			publish();
		}
	}

	static void clear() {
		List<Part> parts = List.copyOf(PARTS);
		PARTS.clear();
		hidden = LongSets.EMPTY_SET;
		parts.forEach(Cutaway::dirty);
		level = null;
	}

	private static void publish() {
		LongOpenHashSet all = new LongOpenHashSet();
		PARTS.forEach(part -> all.addAll(part.blocks));
		hidden = all;
	}

	private static boolean blocks(ClientLevel now, BlockPos pos) {
		if (pos.getY() < floor) {
			return false;
		}
		BlockState state = now.getBlockState(pos);
		return !state.isAir() && state.getRenderShape() != RenderShape.INVISIBLE && !state.hasBlockEntity() && !state.getCollisionShape(now, pos).isEmpty();
	}

	/** 막은 블록과 이어진 덩어리(기둥 하나, 넓은 벽이면 그 언저리) */
	private static Part grow(ClientLevel now, BlockPos from) {
		LongOpenHashSet found = new LongOpenHashSet();
		ArrayDeque<BlockPos> next = new ArrayDeque<>();
		next.add(from);
		found.add(from.asLong());
		BlockPos low = from;
		BlockPos high = from;
		while (!next.isEmpty() && found.size() < MOST) {
			BlockPos pos = next.poll();
			low = BlockPos.min(low, pos);
			high = BlockPos.max(high, pos);
			for (Direction direction : Direction.values()) {
				BlockPos beside = pos.relative(direction);
				if (Math.abs(beside.getX() - from.getX()) <= REACH && Math.abs(beside.getZ() - from.getZ()) <= REACH && !hides(beside)
						&& !found.contains(beside.asLong()) && blocks(now, beside)) {
					found.add(beside.asLong());
					next.add(beside);
				}
			}
		}
		return new Part(found, low, high);
	}

	/** 그 덩어리가 걸친 청크 조각을 다시 그리게 한다. 이웃 블록의 가려진 면도 새로 나와야 하므로 한 칸 넓게 */
	private static void dirty(Part part) {
		// 월드를 나간 뒤에는 다시 그릴 화면이 없다(부르면 게임이 멈춘다)
		if (level != null && net.minecraft.client.Minecraft.getInstance().level == level) {
			level.setSectionRangeDirty(section(part.low.getX() - 1), section(part.low.getY() - 1), section(part.low.getZ() - 1),
					section(part.high.getX() + 1), section(part.high.getY() + 1), section(part.high.getZ() + 1));
		}
	}

	private static int section(int block) {
		return SectionPos.blockToSectionCoord(block);
	}
}