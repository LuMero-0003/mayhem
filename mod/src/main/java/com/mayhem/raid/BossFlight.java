package com.mayhem.raid;

import com.mayhem.Mayhem;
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
 */
public record BossFlight(Vec3 focus, boolean hidden) {
	private static final StreamCodec<io.netty.buffer.ByteBuf, BossFlight> CODEC = StreamCodec.composite(
			Vec3.STREAM_CODEC, BossFlight::focus, ByteBufCodecs.BOOL, BossFlight::hidden, BossFlight::new);
	public static final AttachmentType<BossFlight> STATE = AttachmentRegistry.<BossFlight>builder()
			.syncWith(CODEC.cast(), AttachmentSyncPredicate.all())
			.buildAndRegister(Mayhem.id("raid_boss_flight"));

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
