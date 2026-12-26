package com.mayhem.raid;

import com.mayhem.ServerMemory;
import com.mayhem.raid.boss.EnderDragon;
import com.mayhem.raid.boss.SiegeGiant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/** 보스 스킬 id({@link BossDefinition}의 basic·actives) → 동작, 그리고 여러 tick에 걸친 스킬의 진행(보스전 tick). */
public final class BossSkills {
	/** 매 tick step을 부른다. true면 끝 */
	private record Job(@Nullable ServerPlayer boss, boolean busy, BooleanSupplier step) {
	}

	private static final Map<String, BossSkill> SKILLS = new HashMap<>();
	private static final List<Job> JOBS = ServerMemory.list();

	private BossSkills() {
	}

	static void init() {
		SiegeGiant.register();
		EnderDragon.register();
	}

	static void forget() {
		JOBS.clear();
		SiegeGiant.forget();
		EnderDragon.forget();
	}

	/** 등록하고 그 id의 이전 동작을 돌려준다. null이면 지운다. */
	public static @Nullable BossSkill register(String id, @Nullable BossSkill skill) {
		return skill == null ? SKILLS.remove(id) : SKILLS.put(id, skill);
	}

	public static @Nullable BossSkill get(String id) {
		return SKILLS.get(id);
	}

	/** step이 true를 돌려줄 때까지 매 tick 부른다. busy면 그동안 다른 공격을 할 수 없고, 보스가 죽거나 나가면 멈춘다. */
	public static void start(ServerPlayer boss, boolean busy, BooleanSupplier step) {
		JOBS.add(new Job(boss, busy, step));
	}

	/** ticks 뒤에 한 번. 보스가 죽거나 나가도 부른다. */
	public static void after(int ticks, Runnable action) {
		int[] left = {ticks};
		JOBS.add(new Job(null, false, () -> {
			if (--left[0] > 0) {
				return false;
			}
			action.run();
			return true;
		}));
	}

	static boolean busy() {
		return JOBS.stream().anyMatch(Job::busy);
	}

	static void tick() {
		// step이 새 일을 더할 수 있으므로 복사본을 돈다
		for (Job job : List.copyOf(JOBS)) {
			boolean gone = job.boss() != null && (job.boss().isDeadOrDying() || job.boss().isRemoved());
			if (gone || job.step().getAsBoolean()) {
				JOBS.remove(job);
			}
		}
	}
}
