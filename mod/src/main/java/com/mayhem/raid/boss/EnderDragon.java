package com.mayhem.raid.boss;

import com.mayhem.combat.AugmentDamage;
import com.mayhem.raid.BossSkills;
import com.mayhem.raid.RaidState;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/**
 * 엔더 드래곤({@code mayhem:ender_dragon}): 할퀴기와 브레스·날갯짓·엔더 돌격·엔드 수정·종말의 비행. 브레스가 지나간 바닥에는
 * 고정 피해 장판이 남는다. 놓은 블록은 종말의 비행으로 떠오를 때만 부서진다. 수치는 모두 임시.
 */
public final class EnderDragon {
	static final String CLAW = "dragon_claw";
	/** 세 번째 기본 공격. 따로 쓰는 칸은 없고 피해 기록과 이름에만 쓴다 */
	static final String BREATH = "dragon_breath";
	static final String WINGBEAT = "dragon_wingbeat";
	static final String RUSH = "dragon_rush";
	static final String CRYSTAL = "dragon_crystal";
	static final String FLIGHT = "dragon_flight";

	private EnderDragon() {
	}

	public static void register() {
		for (String skill : List.of(CLAW, BREATH, WINGBEAT, RUSH, CRYSTAL, FLIGHT)) {
			BossSkills.register(skill, (boss, aim, stage) -> false);
		}
	}

	public static void forget() {
	}

	static boolean hurt(ServerPlayer boss, LivingEntity target, String skill, float amount, DamageSource source) {
		float scale = RaidState.get(boss.level().getServer()).settings().damagePercent() / 100F;
		return AugmentDamage.dealAs(skill, boss, target, source, amount * scale, false);
	}
}
