package com.mayhem.raid;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** 보스 스킬 하나(기본 공격 포함). 예고를 띄우고, 다 찼을 때의 일을 맡긴다. */
@FunctionalInterface
public interface BossSkill {
	/**
	 * @param aim   커서가 가리키는 지점(사거리로 줄이기 전)
	 * @param stage 강화 단계 0~2
	 * @return 시전하지 못했으면 false(쿨다운이 돌지 않음)
	 */
	boolean cast(ServerPlayer boss, Vec3 aim, int stage);
}
