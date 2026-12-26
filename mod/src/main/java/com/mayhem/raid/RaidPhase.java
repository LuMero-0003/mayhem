package com.mayhem.raid;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/** 보스전 한 판의 단계: 보스 플레이어 정하기(룰렛) → 보스 고르기 → 토벌대의 직업 고르기 → 전투맵 놓기 → 봉인(준비) → 결전 → 붕괴. */
public enum RaidPhase implements StringRepresentable {
	NONE("none"), ROLL("roll"), PICK("pick"), JOBS("jobs"), BUILD("build"), SEAL("seal"), FIGHT("fight"), COLLAPSE("collapse");

	public static final Codec<RaidPhase> CODEC = StringRepresentable.fromEnum(RaidPhase::values);
	private final String name;

	RaidPhase(String name) {
		this.name = name;
	}

	@Override
	public String getSerializedName() {
		return name;
	}

	/** 토벌대와 보스가 전장에 들어온 뒤인지 */
	public boolean inArena() {
		return this == SEAL || fighting();
	}

	/** 서로 피해를 줄 수 있는 단계 */
	public boolean fighting() {
		return this == FIGHT || this == COLLAPSE;
	}
}
