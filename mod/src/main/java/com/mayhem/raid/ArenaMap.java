package com.mayhem.raid;

import com.mayhem.Mayhem;
import io.netty.buffer.ByteBuf;
import java.util.BitSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * S2C: 전투맵에서 부술 수 없는 칸. 전투맵에 들어갈 때 한 번 보낸다.
 * 모르면 클라이언트가 맵 블록에도 금을 그리고 잠깐 부순 것처럼 보인다.
 *
 * @param solid 맵 블록
 * @param decor 얇은 장식. 그 자리에 놓은 다른 블록은 부술 수 있다
 */
public record ArenaMap(BlockPos origin, BlockPos size, BitSet solid, BitSet decor) implements CustomPacketPayload {
	public static final Type<ArenaMap> TYPE = new Type<>(Mayhem.id("arena_map"));
	private static final StreamCodec<ByteBuf, BitSet> BITS = ByteBufCodecs.byteArray(1 << 20).map(BitSet::valueOf, BitSet::toByteArray);
	public static final StreamCodec<ByteBuf, ArenaMap> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, ArenaMap::origin,
			BlockPos.STREAM_CODEC, ArenaMap::size,
			BITS, ArenaMap::solid,
			BITS, ArenaMap::decor,
			ArenaMap::new);

	/** 칸 번호. 맵 밖이면 -1 */
	static int index(BlockPos origin, Vec3i size, BlockPos pos) {
		int x = pos.getX() - origin.getX();
		int y = pos.getY() - origin.getY();
		int z = pos.getZ() - origin.getZ();
		if (x < 0 || y < 0 || z < 0 || x >= size.getX() || y >= size.getY() || z >= size.getZ()) {
			return -1;
		}
		return (x * size.getZ() + z) * size.getY() + y;
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
