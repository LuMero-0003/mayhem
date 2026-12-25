package com.mayhem.raid;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * 보스가 지금 하는 동작(모두에게 동기화, 모델 애니메이션용).
 *
 * @param name  동작 이름
 * @param ticks 타격까지(예고 시간). 기절은 기절 시간
 * @param start 시작한 때(gameTime)
 */
public record BossAction(String name, int ticks, long start) {
	public static final String SEALED = "sealed";
	public static final String ROAR = "roar";
	public static final String STUN = "stun";
	/** 여러 tick 이어지는 동작이 끝나면 이름 뒤에 붙는다(자세를 부드럽게 되돌린다) */
	public static final String END = "_end";

	public static final StreamCodec<ByteBuf, BossAction> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(32), BossAction::name,
			ByteBufCodecs.VAR_INT, BossAction::ticks,
			ByteBufCodecs.VAR_LONG, BossAction::start,
			BossAction::new);

	/** 타격(기절은 풀릴 때)까지 몸을 돌리지 않는다 */
	public boolean holdsFacing(long now) {
		return !name.equals(SEALED) && !name.equals(ROAR) && now - start < ticks;
	}
}
