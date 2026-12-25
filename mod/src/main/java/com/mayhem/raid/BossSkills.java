package com.mayhem.raid;

import java.util.HashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** 보스 스킬 id({@link BossDefinition}의 basic·actives) → 동작 */
public final class BossSkills {
	private static final Map<String, BossSkill> SKILLS = new HashMap<>();

	private BossSkills() {
	}

	/** 등록하고 그 id의 이전 동작을 돌려준다. null이면 지운다. */
	public static @Nullable BossSkill register(String id, @Nullable BossSkill skill) {
		return skill == null ? SKILLS.remove(id) : SKILLS.put(id, skill);
	}

	public static @Nullable BossSkill get(String id) {
		return SKILLS.get(id);
	}
}
