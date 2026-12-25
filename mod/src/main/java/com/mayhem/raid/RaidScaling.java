package com.mayhem.raid;

import java.util.List;

/** 토벌자 수에 따른 보스 보정표. 공식 대신 표로 두어 인원수마다 따로 고친다(수치 임시). */
public final class RaidScaling {
	/** health 최대 체력, reduction 받는 피해 감소, cooldownCut 액티브 쿨다운 감소 */
	public record Row(float health, float reduction, float cooldownCut) {
	}

	private static final List<Row> ROWS = List.of(
			new Row(400, 0F, 0F),
			new Row(750, 0.05F, 0.05F),
			new Row(1100, 0.10F, 0.10F),
			new Row(1500, 0.14F, 0.15F),
			new Row(1900, 0.18F, 0.20F),
			new Row(2300, 0.22F, 0.24F),
			new Row(2700, 0.26F, 0.28F),
			new Row(3100, 0.30F, 0.32F));
	/** 표를 넘는 인원: 1명마다 체력 추가, 나머지는 고정 */
	private static final float EXTRA_HEALTH = 400;
	private static final float MAX_COOLDOWN_CUT = 0.35F;

	private RaidScaling() {
	}

	public static Row row(int hunters) {
		if (hunters <= ROWS.size()) {
			return ROWS.get(Math.max(1, hunters) - 1);
		}
		Row last = ROWS.getLast();
		return new Row(last.health() + EXTRA_HEALTH * (hunters - ROWS.size()), last.reduction(), MAX_COOLDOWN_CUT);
	}
}
