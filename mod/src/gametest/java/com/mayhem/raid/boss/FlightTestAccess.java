package com.mayhem.raid.boss;

import org.jspecify.annotations.Nullable;

/** 종말의 비행이 날아오는 방향을 정해 둔다. null이면 원래대로 무작위 */
public final class FlightTestAccess {
	private FlightTestAccess() {
	}

	public static void heading(@Nullable Float yaw) {
		FlightOfTheEnd.testHeading = yaw;
	}

	/** 저절로 나가는 꼬리치기를 켜거나 끈다 */
	public static void tail(boolean on) {
		EnderDragon.tailOff = !on;
	}

	/** 기둥의 수정을 없앤다(스킬 수정만 보는 테스트) */
	public static void clearPillars() {
		EndCrystals.pillars().forEach(EndCrystals::vanish);
	}

	/** 한 대만 더 맞으면 깨지게 */
	public static void weaken(DragonCrystal crystal) {
		crystal.setHits(1);
	}
}
