package com.mayhem.raid;

import java.util.List;

/** 토벌자 수에 따른 보스 보정표. 공식 대신 표로 두어 인원수마다 따로 고친다(수치 임시).
 * 체력은 제한시간 15분에서 8~10분 걸리도록 {@link RaidBalance} 보정 뒤 화력을 재서 정했다(2026-12-26, 때리는 시간은 절반 가까이로 가정). */
public final class RaidScaling {
	/** health 최대 체력, reduction 받는 피해 감소, cooldownCut 액티브 쿨다운 감소 */
	public record Row(float health, float reduction, float cooldownCut) {
	}

	private static final List<Row> ROWS = List.of(
			new Row(5000, 0F, 0F),
			new Row(9500, 0.05F, 0.05F),
			new Row(13500, 0.10F, 0.10F),
			new Row(17000, 0.14F, 0.15F),
			new Row(20000, 0.18F, 0.20F),
			new Row(23000, 0.22F, 0.24F),
			new Row(25500, 0.26F, 0.28F),
			new Row(28000, 0.30F, 0.32F));
	/** 표를 넘는 인원: 1명마다 체력 추가, 나머지는 고정 */
	private static final float EXTRA_HEALTH = 3500;
	private static final float MAX_COOLDOWN_CUT = 0.35F;

	/** 체력표의 기준이 되는 결전 제한시간(초) */
	private static final float STANDARD_FIGHT = 900;

	private RaidScaling() {
	}

	/** 제한시간에 비례하는 체력 배율: 15분이면 1 */
	public static float timeScale(int fightSeconds) {
		return fightSeconds / STANDARD_FIGHT;
	}

	public static Row row(int hunters) {
		if (hunters <= ROWS.size()) {
			return ROWS.get(Math.max(1, hunters) - 1);
		}
		Row last = ROWS.getLast();
		return new Row(last.health() + EXTRA_HEALTH * (hunters - ROWS.size()), last.reduction(), MAX_COOLDOWN_CUT);
	}
}
