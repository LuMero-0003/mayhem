package com.mayhem.raid.boss;

import com.mayhem.fx.SkillFx;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** 드래곤 공격의 월드 이펙트({@link SkillFx}). 크기는 실제로 맞는 범위와 같다. 그림은 클라이언트 {@code fx/SkillFxDragon}. */
public final class DragonFx {
	public static final String PREFIX = "ender_";
	/** 부채꼴을 가르는 발톱 자국. extra의 부호 = 왼발(+)·오른발(-) */
	public static final String CLAW = "ender_claw";
	/** 뒤를 휩쓴 꼬리. extra의 부호 = 지나간 쪽 */
	public static final String TAIL = "ender_tail";
	/** 브레스 한 박자. extra = 부채꼴 각도 */
	public static final String BREATH = "ender_breath";
	public static final String GUST = "ender_gust";
	/** 돌격이 지나간 자리. 수명 = 달리는 시간 + {@link #LINGER} */
	public static final String RUSH = "ender_rush";
	/** 위에서 내리꽂힌 자리. extra가 양수면 빛줄기도 */
	public static final String IMPACT = "ender_impact";
	public static final String SHATTER = "ender_shatter";
	/** 놓은 블록을 지우며 퍼지는 폭풍. extra = 전장의 반지름 */
	public static final String STORM = "ender_storm";
	/** 하늘에서 쏟아지는 불길. 자리는 띠의 가운데, 크기는 길이의 절반, extra = 폭 × {@link #WIDTH_SCALE}, 수명 = 지나가는 시간 + {@link #LINGER} */
	public static final String LANE = "ender_lane";
	/** 다 지나간 뒤 남은 불이 꺼질 때까지 */
	public static final int LINGER = 16;
	/** 각도로 보내는 값은 1.4 단위로 잘린다 */
	public static final float WIDTH_SCALE = 8;

	private DragonFx() {
	}

	static void spawn(ServerPlayer boss, String kind, Vec3 at, float radius, int lifetime, float yaw, float extra) {
		SkillFx.spawn(boss.level(), at, kind, radius, lifetime, boss, yaw, extra);
	}
}
