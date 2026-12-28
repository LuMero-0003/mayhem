package com.mayhem.raid;

import com.mayhem.augment.AugmentRegistry;
import com.mayhem.augment.AugmentService;
import com.mayhem.augment.effect.ActiveEffect;
import com.mayhem.combat.AugmentDamage;
import com.mayhem.combat.Bleed;
import com.mayhem.combat.Fighter;
import com.mayhem.pet.TamerBonus;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * 보스전 전용 증강 보정(2026-12-26): 보스가 받는 피해를 출처로 나눠 곱한다. 야생·배틀로얄에는 닿지 않는다.
 * 측정 도구는 {@code RaidDamageProbe}. 목표: 근접 100 / 원거리 75 / 소환·조련 80(본인 공격 포함) / 지원 50. 수치 임시.
 */
public final class RaidBalance {
	/** 소환수·길들인 동물 */
	public static final float PET = 0.35F;
	/** 한 발에 같이 나간 추가 화살·폭죽. 대신 무적 시간에 막히지 않는다. 최대 다섯 발이 더해지므로 작다 */
	public static final float EXTRA_ARROW = 0.1F;
	public static final float FIST = 0.8F;
	public static final float BLEED = 0.5F;
	/** 액티브 스킬이 직접 주는 피해 */
	public static final float ACTIVE = 3;
	/** 몸통박치기는 액티브지만 소환수가 때린다(2026-12-28: 3배일 때 소환사 피해의 절반을 넘었다) */
	public static final float BODY_SLAM = 1.5F;
	/**
	 * 걸어 둔 디버프(불·독·위더·익사)가 주는 피해. 대신 무적 시간에 막히지 않는다. 증강이 직접 주는 지속 피해는 해당 없음.
	 * 이어지는 시간은 {@link BossGuard#LASTING}이 막는다
	 */
	public static final float DEBUFF = 2;
	/** 빙결은 군중 제어 면역 때문에 드물게만 걸린다 */
	public static final float FREEZE = 3;
	/** 추가 화살에 붙는 엔티티 태그 */
	public static final String EXTRA_ARROW_TAG = "mayhem_extra_arrow";

	/** 포탑 화살: 주인이 직접 때리는 공격의 무적 시간에 막히지 않는다 */
	public static final String TURRET_ARROW_TAG = "mayhem_turret_arrow";

	/** 맨손 증강 피해의 출처 이름 */
	private static final Set<String> FIST_LABELS = Set.of("twin_fists", "inner_force", "finishing_blow", "hundred_fists");
	/** 소환수가 주지만 피해 출처에 소환수가 남지 않는 것 */
	private static final String CERBERUS = "hades";

	private RaidBalance() {
	}

	static boolean extraArrow(DamageSource source) {
		Entity direct = source.getDirectEntity();
		return direct != null && direct.entityTags().contains(EXTRA_ARROW_TAG);
	}

	static boolean turretArrow(DamageSource source) {
		Entity direct = source.getDirectEntity();
		return direct != null && direct.entityTags().contains(TURRET_ARROW_TAG);
	}

	/** 점화·빙결·위더·독·익사: 준 사람이 피해 출처에 남지 않는 지속 피해 */
	static boolean debuff(DamageSource source) {
		return AugmentDamage.current() == null && !Bleed.ticking() && source.getEntity() == null
				&& (source.is(DamageTypes.ON_FIRE) || source.is(DamageTypes.FREEZE) || source.is(DamageTypes.WITHER)
				|| source.is(DamageTypes.MAGIC) || source.is(DamageTypes.DROWN));
	}

	/** 전투맵은 언제나 어려움이라 바닐라가 플레이어(보스)를 때린 몹의 피해를 1.5배로 한다: 소환수가 세지지 않게 되돌린다 */
	private static final float HARD_MOB = 2F / 3;

	static float scale(DamageSource source) {
		return source.scalesWithDifficulty() ? bySource(source) * HARD_MOB : bySource(source);
	}

	private static float bySource(DamageSource source) {
		if (Bleed.ticking()) {
			return BLEED;
		}
		AugmentDamage.Hit hit = AugmentDamage.current();
		if (hit != null) {
			if (FIST_LABELS.contains(hit.label())) {
				return FIST;
			}
			if ("body_slam".equals(hit.label())) {
				return BODY_SLAM;
			}
			if (active(hit.attacker(), hit.label())) {
				return ACTIVE;
			}
			if (CERBERUS.equals(hit.label())) {
				return PET;
			}
		}
		if (source.getEntity() instanceof LivingEntity attacker && !(attacker instanceof ServerPlayer) && TamerBonus.owner(attacker) != null) {
			return PET;
		}
		if (extraArrow(source)) {
			return EXTRA_ARROW;
		}
		if (debuff(source)) {
			return source.is(DamageTypes.FREEZE) ? FREEZE : DEBUFF;
		}
		boolean fist = (hit == null || hit.normalAttack()) && source.is(DamageTypes.PLAYER_ATTACK)
				&& source.getEntity() instanceof ServerPlayer player && Fighter.unarmed(player);
		return fist ? FIST : 1;
	}

	/** label이 player가 가진 액티브 증강의 스킬인가 */
	private static boolean active(ServerPlayer player, String label) {
		return AugmentService.data(player).owned().keySet().stream()
				.flatMap(id -> AugmentRegistry.get(player.level().getServer(), id).stream())
				.flatMap(def -> def.effects().stream())
				.anyMatch(effect -> effect instanceof ActiveEffect skill && skill.skill().equals(label));
	}
}
