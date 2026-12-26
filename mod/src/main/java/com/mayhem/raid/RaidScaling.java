package com.mayhem.raid;

import java.util.List;

/** 토벌자 수에 따른 보스 보정표. 공식 대신 표로 두어 인원수마다 따로 고친다(수치 임시).
 * 체력은 제한시간 15분에서 증강이 평이해도 8~10분대에 끝나도록 정했다(2026-12-26, {@link RaidBalance} 보정 뒤 화력, 때리는 시간 45%로 가정).
 * 탱커·서포터가 섞여도 벽이 되지 않게 추가 인원은 첫 사람의 80%만 더하고, 받는 피해는 인원수로 줄이지 않는다. */
public final class RaidScaling {
	/** health 최대 체력, cooldownCut 액티브 쿨다운 감소 */
	public record Row(float health, float cooldownCut) {
	}

	private static final List<Row> ROWS = List.of(
			new Row(3500, 0F),
			new Row(6300, 0.05F),
			new Row(9100, 0.10F),
			new Row(11900, 0.15F),
			new Row(14700, 0.20F),
			new Row(17500, 0.24F),
			new Row(20300, 0.28F),
			new Row(23100, 0.32F));
	/** 표를 넘는 인원: 1명마다 체력 추가, 나머지는 고정 */
	private static final float EXTRA_HEALTH = 2800;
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
		return new Row(last.health() + EXTRA_HEALTH * (hunters - ROWS.size()), MAX_COOLDOWN_CUT);
	}
}
