package com.mayhem.raid.boss;

import org.jspecify.annotations.Nullable;

/** 종말의 비행이 날아오는 방향을 정해 둔다. null이면 원래대로 무작위 */
public final class FlightTestAccess {
	private FlightTestAccess() {
	}

	public static void heading(@Nullable Float yaw) {
		FlightOfTheEnd.testHeading = yaw;
	}
}
