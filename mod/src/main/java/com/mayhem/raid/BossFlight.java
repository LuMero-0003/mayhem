package com.mayhem.raid;

import com.mayhem.Mayhem;
import java.util.Optional;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 전장을 떠나 하늘을 나는 보스(모두에게 동기화). 그동안 블록을 통과하고, 페이즈 전환과 추락은 내려올 때까지 미뤄진다.
 *
 * @param focus 보스의 카메라가 대신 보는 곳(전장 가운데)
 * @param hidden 보이지도 맞지도 않는 동안
 * @param path 보이는 동안 나는 길. 화면은 순간이동하는 몸 대신 이 길로 프레임마다 그린다
 */
public record BossFlight(Vec3 focus, boolean hidden, @Nullable Path path) {
	/** from에서 to까지 ticks 동안 곧게 */
	public record Path(Vec3 from, Vec3 to, float yaw, int ticks) {
		private static final StreamCodec<io.netty.buffer.ByteBuf, Path> CODEC = StreamCodec.composite(Vec3.STREAM_CODEC, Path::from,
				Vec3.STREAM_CODEC, Path::to, ByteBufCodecs.FLOAT, Path::yaw, ByteBufCodecs.VAR_INT, Path::ticks, Path::new);

		public Vec3 at(float age) {
			return from.lerp(to, Math.clamp(age / ticks, 0F, 1F));
		}
	}

	private static final StreamCodec<io.netty.buffer.ByteBuf, BossFlight> CODEC = StreamCodec.composite(
			Vec3.STREAM_CODEC, BossFlight::focus, ByteBufCodecs.BOOL, BossFlight::hidden,
			ByteBufCodecs.optional(Path.CODEC), flight -> Optional.ofNullable(flight.path()),
			(focus, hidden, path) -> new BossFlight(focus, hidden, path.orElse(null)));
	public static final AttachmentType<BossFlight> STATE = AttachmentRegistry.<BossFlight>builder()
			.syncWith(CODEC.cast(), AttachmentSyncPredicate.all())
			.buildAndRegister(Mayhem.id("raid_boss_flight"));

	public BossFlight(Vec3 focus, boolean hidden) {
		this(focus, hidden, null);
	}

	public static void init() {
	}

	public static boolean flying(@Nullable Entity entity) {
		return entity != null && entity.hasAttached(STATE);
	}

	public static boolean hidden(@Nullable Entity entity) {
		BossFlight flight = entity == null ? null : entity.getAttached(STATE);
		return flight != null && flight.hidden();
	}
}
