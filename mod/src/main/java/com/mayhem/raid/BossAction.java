package com.mayhem.raid;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * 보스가 지금 하는 동작(모두에게 동기화, 모델 애니메이션용).
 *
 * @param name  동작 이름
 * @param ticks 타격까지(예고 시간). 기절은 기절 시간
 * @param rest  타격 뒤에도 제자리에 멈춰 있는 시간. 음수면 타격보다 그만큼 먼저 풀린다(던진 바위)
 * @param start 시작한 때(gameTime)
 * @param walk  그동안의 이동 속도 비율(0 = 제자리). 몸은 어느 쪽이든 돌리지 못한다
 */
public record BossAction(String name, int ticks, int rest, long start, float walk) {
	public static final String SEALED = "sealed";
	public static final String ROAR = "roar";
	public static final String STUN = "stun";
	/** 페이즈가 바뀌는 동안(무적) */
	public static final String SHIFT = "phase";
	/** 봉인이 풀려 일어선다 */
	public static final String UNSEAL = "unseal";
	/** 쓰러져 무너진다(끝까지 그대로) */
	public static final String DEATH = "death";
	/** 토벌대를 전멸시켰다 */
	public static final String TRIUMPH = "triumph";
	/** 블록을 통과해 돌격한다. 예고는 따로 */
	public static final String RUSH = "dragon_rushing";
	/** 여러 tick 이어지는 동작이 끝나면 이름 뒤에 붙는다(자세를 부드럽게 되돌린다) */
	public static final String END = "_end";

	public static final StreamCodec<ByteBuf, BossAction> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(32), BossAction::name,
			ByteBufCodecs.VAR_INT, BossAction::ticks,
			ByteBufCodecs.VAR_INT, BossAction::rest,
			ByteBufCodecs.VAR_LONG, BossAction::start,
			ByteBufCodecs.FLOAT, BossAction::walk,
			BossAction::new);

	/** 봉인 중이거나 공격(기절)이 끝나지 않아 몸을 돌리지 못한다. walk가 0이면 움직이지도 못한다 */
	public boolean holdsFacing(long now) {
		return name.equals(SEALED) || !name.equals(ROAR) && now - start < ticks + rest;
	}
}
