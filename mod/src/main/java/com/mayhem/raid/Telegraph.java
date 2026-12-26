package com.mayhem.raid;

import java.util.function.IntFunction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;
import net.minecraft.world.phys.Vec3;

/**
 * 공격 예고 하나의 모양. 서버 판정과 클라이언트 그림이 같은 {@link #contains}를 쓴다.
 * <ul>
 * <li>원: length = 반지름</li>
 * <li>고리: length = 바깥, width = 안쪽 반지름</li>
 * <li>부채꼴: length = 반지름, width = 전체 각도(도)</li>
 * <li>직선: at에서 yaw 쪽으로 length, width = 폭</li>
 * </ul>
 * ticks 뒤에 들어간다.
 */
public record Telegraph(Shape shape, Vec3 at, float yaw, float length, float width, int ticks, Kind kind) {
	/** 탑뷰에서는 높이를 조준할 수 없으므로 위아래로 긴 기둥으로 판정한다. 놓은 블록을 부수는 높이도 같다 */
	public static final double BELOW = 5;
	public static final double ABOVE = 12;

	public enum Shape {
		CIRCLE, RING, CONE, LINE;

		private static final IntFunction<Shape> BY_ID = ByIdMap.continuous(Shape::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO);
	}

	/** 빨강 피해 / 보라 특수 효과 / 하늘색 토벌대가 할 일 */
	public enum Kind {
		DAMAGE, SPECIAL, TASK;

		private static final IntFunction<Kind> BY_ID = ByIdMap.continuous(Kind::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO);
	}

	public static final StreamCodec<io.netty.buffer.ByteBuf, Telegraph> CODEC = StreamCodec.composite(
			ByteBufCodecs.idMapper(Shape.BY_ID, Shape::ordinal), Telegraph::shape,
			Vec3.STREAM_CODEC, Telegraph::at,
			ByteBufCodecs.FLOAT, Telegraph::yaw,
			ByteBufCodecs.FLOAT, Telegraph::length,
			ByteBufCodecs.FLOAT, Telegraph::width,
			ByteBufCodecs.VAR_INT, Telegraph::ticks,
			ByteBufCodecs.idMapper(Kind.BY_ID, Kind::ordinal), Telegraph::kind,
			Telegraph::new);

	public boolean contains(Vec3 point) {
		double dy = point.y - at.y;
		return dy >= -BELOW && dy <= ABOVE && progress(point.x, point.z) >= 0;
	}

	/** 수평 위치가 범위 안이면 0(시작)~1(바깥 테두리), 밖이면 -1. 예고는 이 값 순서로 차오른다. */
	public double progress(double x, double z) {
		double dx = x - at.x;
		double dz = z - at.z;
		double rad = Math.toRadians(yaw);
		// 마인크래프트 yaw 0 = +z
		double fx = -Math.sin(rad);
		double fz = Math.cos(rad);
		double forward = dx * fx + dz * fz;
		double side = dx * fz - dz * fx;
		double distance = Math.hypot(dx, dz);
		return switch (shape) {
			case CIRCLE -> distance <= length ? distance / length : -1;
			case RING -> distance <= length && distance >= width ? (distance - width) / Math.max(0.01, length - width) : -1;
			case CONE -> distance <= length && forward >= distance * Math.cos(Math.toRadians(width / 2)) ? distance / length : -1;
			case LINE -> forward >= 0 && forward <= length && Math.abs(side) <= width / 2 ? forward / length : -1;
		};
	}

	/** 그 자리에서 판정 높이 안에 있는, 위가 비어 있는 단단한 칸 모두(위에서부터). 예고는 이 칸들 위에 그린다. */
	public java.util.List<net.minecraft.core.BlockPos> surfaces(net.minecraft.world.level.BlockGetter level, int x, int z) {
		java.util.List<net.minecraft.core.BlockPos> found = new java.util.ArrayList<>();
		int bottom = net.minecraft.util.Mth.floor(at.y - BELOW) - 1;
		var pos = new net.minecraft.core.BlockPos.MutableBlockPos(x, net.minecraft.util.Mth.floor(at.y + ABOVE), z);
		boolean open = level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
		while (pos.getY() > bottom) {
			pos.move(net.minecraft.core.Direction.DOWN);
			boolean empty = level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
			if (!empty && open && !level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.BARRIER)) {
				found.add(pos.immutable());
			}
			open = empty;
		}
		return found;
	}

	/** 범위를 모두 담는 수평 거리 */
	public double reach() {
		return shape == Shape.LINE ? Math.hypot(length, width / 2) : length;
	}
}
