package com.mayhem.raid;

import java.util.function.IntFunction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * 공격 예고 하나의 모양. 서버 판정과 클라이언트 그림이 같은 {@link #contains}를 쓴다.
 * <ul>
 * <li>원: length = 반지름</li>
 * <li>고리: length = 바깥, width = 안쪽 반지름</li>
 * <li>부채꼴: length = 반지름, width = 전체 각도(도)</li>
 * <li>직선: at에서 yaw 쪽으로 length, width = 폭</li>
 * </ul>
 * ticks 뒤에 들어간다. cover = 블록에 막히는 방식, follow = 따라다니는 엔티티의 id(없으면 -1),
 * offset = 몸에서 시작하는 곳(내민 입)까지. 몸에서 바로 시작하면 0.
 */
public record Telegraph(Shape shape, Vec3 at, float yaw, float length, float width, int ticks, Kind kind, Cover cover, int follow, Vec3 offset) {
	/** 탑뷰에서는 높이를 조준할 수 없으므로 위아래로 긴 기둥으로 판정한다. 놓은 블록을 부수는 높이도 같다 */
	public static final double BELOW = 5;
	public static final double ABOVE = 12;

	/** 막혔는지 보는 높이(발에서). 한 칸을 쌓아서는 막히지 않고 두 칸이면 막힌다 */
	private static final double COVER_HEIGHT = 1.5;
	/** 몸 밖에서 시작하는 공격: 이 높이에서 몸과 시작점 사이가 막혔으면(기둥) 나가지 않는다 */
	private static final double NECK_HEIGHT = 5;
	/** 머리 바로 밑에 놓은 블록은 막지 못한다 */
	public static final double HEAD_ROOM = 1;

	public enum Shape {
		CIRCLE, RING, CONE, LINE;

		private static final IntFunction<Shape> BY_ID = ByIdMap.continuous(Shape::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO);
	}

	/** 빨강 피해 / 보라 특수 효과 / 하늘색 토벌대가 할 일 */
	public enum Kind {
		DAMAGE, SPECIAL, TASK;

		private static final IntFunction<Kind> BY_ID = ByIdMap.continuous(Kind::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO);
	}

	/** 막히지 않음 / 시작한 곳에서 보여야 맞음 */
	public enum Cover {
		NONE, SIGHT;

		private static final IntFunction<Cover> BY_ID = ByIdMap.continuous(Cover::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO);
	}

	public static final StreamCodec<io.netty.buffer.ByteBuf, Telegraph> CODEC = StreamCodec.composite(
			ByteBufCodecs.idMapper(Shape.BY_ID, Shape::ordinal), Telegraph::shape,
			Vec3.STREAM_CODEC, Telegraph::at,
			ByteBufCodecs.FLOAT, Telegraph::yaw,
			ByteBufCodecs.FLOAT, Telegraph::length,
			ByteBufCodecs.FLOAT, Telegraph::width,
			ByteBufCodecs.VAR_INT, Telegraph::ticks,
			ByteBufCodecs.idMapper(Kind.BY_ID, Kind::ordinal), Telegraph::kind,
			ByteBufCodecs.idMapper(Cover.BY_ID, Cover::ordinal), Telegraph::cover,
			ByteBufCodecs.VAR_INT, Telegraph::follow,
			Vec3.STREAM_CODEC, Telegraph::offset,
			Telegraph::new);

	public Telegraph(Shape shape, Vec3 at, float yaw, float length, float width, int ticks, Kind kind) {
		this(shape, at, yaw, length, width, ticks, kind, Cover.NONE, -1, Vec3.ZERO);
	}

	public Telegraph covered(Cover cover) {
		return new Telegraph(shape, at, yaw, length, width, ticks, kind, cover, follow, offset);
	}

	/** 몸에서 offset만큼 떨어진 곳에서 시작한다 */
	public Telegraph from(Vec3 offset) {
		return new Telegraph(shape, at.subtract(this.offset).add(offset), yaw, length, width, ticks, kind, cover, follow, offset);
	}

	/** 다 찰 때까지 entity와 함께 움직인다. 방향은 그대로 */
	public Telegraph following(Entity entity) {
		return new Telegraph(shape, at, yaw, length, width, ticks, kind, cover, entity.getId(), offset);
	}

	/** 몸이 body로 옮겨 갔을 때 */
	public Telegraph at(Vec3 body) {
		return new Telegraph(shape, body.add(offset), yaw, length, width, ticks, kind, cover, follow, offset);
	}

	/** 발이 feet에 있으면 블록에 막히지 않고 닿는지. 범위 안인지는 보지 않는다 */
	public boolean reaches(BlockGetter level, Vec3 feet) {
		Vec3 to = feet.add(0, COVER_HEIGHT, 0);
		return switch (cover) {
			case NONE -> true;
			case SIGHT -> free(level) && open(level, sight(to), to);
		};
	}

	/** 이 칸이 다른 블록에 가려지지 않고 직접 닿는지. 범위 안인지는 보지 않는다 */
	public boolean touches(BlockGetter level, net.minecraft.core.BlockPos pos) {
		Vec3 to = Vec3.atCenterOf(pos);
		var hit = level.clip(new ClipContext(sight(to), to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
		return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(pos);
	}

	/** 몸에서 시작점까지 목을 뻗을 수 있는지 */
	public boolean free(BlockGetter level) {
		return offset.equals(Vec3.ZERO) || open(level, at.subtract(offset).add(0, NECK_HEIGHT, 0), at.add(0, NECK_HEIGHT, 0));
	}

	private Vec3 sight(Vec3 to) {
		Vec3 from = at.add(0, COVER_HEIGHT, 0);
		Vec3 way = to.subtract(from);
		return offset.equals(Vec3.ZERO) ? from : from.add(way.scale(Math.min(1, HEAD_ROOM / Math.max(0.01, way.length()))));
	}

	private static boolean open(BlockGetter level, Vec3 from, Vec3 to) {
		return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()))
				.getType() == HitResult.Type.MISS;
	}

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
	public java.util.List<net.minecraft.core.BlockPos> surfaces(BlockGetter level, int x, int z) {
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
