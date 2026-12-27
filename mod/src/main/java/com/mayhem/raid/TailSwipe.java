package com.mayhem.raid;

import com.mayhem.Mayhem;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/**
 * 꼬리치기. 몸의 동작({@link BossAction})과 따로 움직이므로 그동안 다른 공격을 할 수 있다.
 *
 * @param ticks 타격까지
 * @param start 시작한 때(gameTime)
 * @param yaw   치는 쪽(월드). 몸을 돌려도 꼬리는 이쪽을 친다
 */
public record TailSwipe(int ticks, long start, float yaw) {
	private static final StreamCodec<ByteBuf, TailSwipe> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, TailSwipe::ticks,
			ByteBufCodecs.VAR_LONG, TailSwipe::start,
			ByteBufCodecs.FLOAT, TailSwipe::yaw,
			TailSwipe::new);
	public static final AttachmentType<TailSwipe> STATE = AttachmentRegistry.<TailSwipe>builder()
			.syncWith(CODEC.cast(), AttachmentSyncPredicate.all())
			.buildAndRegister(Mayhem.id("raid_boss_tail"));

	/** 자세가 쓰는 값. 꼬리를 치고 있지 않으면 null */
	public static BossRig.@Nullable Tail of(Player boss, float bodyYaw, float partialTick) {
		TailSwipe swipe = boss.getAttached(STATE);
		return swipe == null ? null : new BossRig.Tail(swipe.side(), swipe.ticks, Math.max(0, boss.level().getGameTime() - swipe.start + partialTick),
				Mth.wrapDegrees(swipe.yaw - 180 - bodyYaw));
	}

	/** 꼬리를 먼저 감는 쪽: 왼쪽 1, 오른쪽 -1. 시작 시각에 따라 바뀐다 */
	public int side() {
		return (start & 1) == 0 ? 1 : -1;
	}
}
