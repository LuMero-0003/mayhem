package com.mayhem.raid.bot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** 걸어갈 수 있는 길: 한 칸은 뛰어오르고 세 칸까지 뛰어내린다. 공허 위로는 가지 않는다. */
final class BotPath {
	private static final int DROP = 3;
	private static final int MOST = 1500;
	private static final int[][] AROUND = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

	private record Node(BlockPos pos, double cost, double guess) {
	}

	private List<BlockPos> path = List.of();
	private int next;
	private @Nullable BlockPos goal;
	private int foundAt = -1000;

	/** from에서 to로 가려면 지금 걸을 방향. 갈 수 없으면 곧장 */
	Vec3 toward(Level level, Vec3 from, Vec3 to, int now) {
		if (straight(level, from, to)) {
			goal = null;
			return to.subtract(from).multiply(1, 0, 1);
		}
		BlockPos wanted = BlockPos.containing(to);
		if (goal == null || goal.distSqr(wanted) > 4 && now - foundAt > 10 || now - foundAt > 60) {
			goal = wanted;
			foundAt = now;
			path = find(level, BlockPos.containing(from.add(0, 0.1, 0)), wanted);
			next = 0;
		}
		while (next < path.size() && centre(path.get(next)).subtract(from).horizontalDistanceSqr() < 0.6) {
			next++;
		}
		Vec3 at = next < path.size() ? centre(path.get(next)) : to;
		return at.subtract(from).multiply(1, 0, 1);
	}

	private static Vec3 centre(BlockPos pos) {
		return Vec3.atBottomCenterOf(pos);
	}

	/** 곧장 걸어갈 수 있는지 */
	static boolean straight(Level level, Vec3 from, Vec3 to) {
		Vec3 flat = to.subtract(from).multiply(1, 0, 1);
		double length = flat.length();
		BlockPos at = BlockPos.containing(from.add(0, 0.1, 0));
		if (length < 0.5) {
			return true;
		}
		Vec3 way = flat.scale(1 / length);
		for (double gone = 0.5; gone <= length + 0.25; gone += 0.5) {
			Vec3 spot = from.add(way.scale(Math.min(gone, length)));
			int x = net.minecraft.util.Mth.floor(spot.x);
			int z = net.minecraft.util.Mth.floor(spot.z);
			if (x == at.getX() && z == at.getZ()) {
				continue;
			}
			BlockPos step = step(level, at, x, z);
			if (step == null) {
				return false;
			}
			at = step;
		}
		return Math.abs(at.getY() - to.y) < 4;
	}

	/** 발밑 depth칸 안에 땅이 있는지(공허 위가 아닌지) */
	static boolean footing(Level level, Vec3 feet, int depth) {
		BlockPos at = BlockPos.containing(feet);
		for (int i = 0; i <= depth; i++) {
			if (height(level, at.below(i)) > 0) {
				return true;
			}
		}
		return false;
	}

	/** 이 칸(수평) 근처의 설 수 있는 자리. 없으면 null */
	static @Nullable Vec3 stand(Level level, double x, double y, double z) {
		BlockPos near = BlockPos.containing(x, y + 0.1, z);
		for (int dy : new int[] {0, 1, -1, 2, -2, 3, -3, -4}) {
			BlockPos pos = near.above(dy);
			if (standable(level, pos)) {
				return new Vec3(x, pos.getY(), z);
			}
		}
		return null;
	}

	private static @Nullable BlockPos step(Level level, BlockPos from, int x, int z) {
		for (int dy = 1; dy >= -DROP; dy--) {
			BlockPos pos = new BlockPos(x, from.getY() + dy, z);
			if (standable(level, pos) && (dy < 1 || open(level, from.above(2)))) {
				for (int up = pos.getY() + 2; up <= from.getY() + 1; up++) {
					if (!open(level, pos.atY(up))) {
						return null;
					}
				}
				return pos;
			}
		}
		return null;
	}

	private static boolean standable(Level level, BlockPos pos) {
		return open(level, pos) && open(level, pos.above()) && height(level, pos.below()) > 0.5;
	}

	/** 밟고 지나갈 수 있는 낮은 것(반 칸, 융단)은 빈칸으로 본다 */
	private static boolean open(Level level, BlockPos pos) {
		return height(level, pos) <= 0.5;
	}

	private static double height(Level level, BlockPos pos) {
		var shape = level.getBlockState(pos).getCollisionShape(level, pos);
		return shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y);
	}

	private static List<BlockPos> find(Level level, BlockPos from, BlockPos to) {
		PriorityQueue<Node> open = new PriorityQueue<>((a, b) -> Double.compare(a.guess, b.guess));
		Map<BlockPos, Double> best = new HashMap<>();
		Map<BlockPos, BlockPos> back = new HashMap<>();
		open.add(new Node(from, 0, 0));
		best.put(from, 0.0);
		BlockPos nearest = from;
		double left = Double.MAX_VALUE;
		for (int i = 0; i < MOST && !open.isEmpty(); i++) {
			Node node = open.poll();
			if (node.cost > best.get(node.pos)) {
				continue;
			}
			double distance = flat(node.pos, to);
			if (distance < left) {
				left = distance;
				nearest = node.pos;
			}
			if (distance < 1.5) {
				break;
			}
			for (int[] way : AROUND) {
				int x = node.pos.getX() + way[0];
				int z = node.pos.getZ() + way[1];
				BlockPos pos = step(level, node.pos, x, z);
				if (pos == null || way[0] != 0 && way[1] != 0
						&& (step(level, node.pos, x, node.pos.getZ()) == null || step(level, node.pos, node.pos.getX(), z) == null)) {
					continue;
				}
				double cost = node.cost + (way[0] != 0 && way[1] != 0 ? 1.41 : 1) + Math.abs(pos.getY() - node.pos.getY()) * 0.5;
				if (cost < best.getOrDefault(pos, Double.MAX_VALUE)) {
					best.put(pos, cost);
					back.put(pos, node.pos);
					open.add(new Node(pos, cost, cost + flat(pos, to)));
				}
			}
		}
		List<BlockPos> path = new ArrayList<>();
		for (BlockPos at = nearest; at != null && !at.equals(from); at = back.get(at)) {
			path.add(at);
		}
		Collections.reverse(path);
		return path;
	}

	private static double flat(BlockPos a, BlockPos b) {
		return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
	}
}
