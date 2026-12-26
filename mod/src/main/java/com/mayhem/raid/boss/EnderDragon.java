package com.mayhem.raid.boss;

import com.mayhem.combat.AugmentDamage;
import com.mayhem.raid.BossBody;
import com.mayhem.raid.BossGuard;
import com.mayhem.raid.BossInput;
import com.mayhem.raid.BossParts;
import com.mayhem.raid.BossRig;
import com.mayhem.raid.BossSkills;
import com.mayhem.raid.BreathPatches;
import com.mayhem.raid.RaidState;
import com.mayhem.raid.RaidTeams;
import com.mayhem.raid.Telegraph;
import com.mayhem.raid.Telegraphs;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 엔더 드래곤({@code mayhem:ender_dragon}): 할퀴기와 브레스·날갯짓·엔더 돌격·엔드 수정·종말의 비행. 브레스가 지나간 바닥에는
 * 고정 피해 장판이 남는다. 놓은 블록은 종말의 비행으로 떠오를 때만 부서진다. 수치는 모두 임시.
 */
public final class EnderDragon {
	static final String CLAW = "dragon_claw";
	/** 세 번째 기본 공격. 따로 쓰는 칸은 없고 피해 기록과 이름에만 쓴다 */
	public static final String BREATH = "dragon_breath";
	static final String WINGBEAT = "dragon_wingbeat";
	static final String RUSH = "dragon_rush";
	static final String CRYSTAL = "dragon_crystal";
	static final String FLIGHT = "dragon_flight";

	/** 할퀴기: 걸으며 앞쪽 부채꼴 */
	private static final float CLAW_REACH = 8;
	private static final float CLAW_ANGLE = 120;
	private static final float CLAW_DAMAGE = 8;
	/** 예고(tick), 페이즈마다 */
	private static final int[] CLAW_TICKS = {14, 10};
	/** 이만큼 치지 않으면 첫 할퀴기부터 다시 */
	private static final int COMBO_TICKS = 60;

	/** 브레스: 숨을 머금는 동안(예고) 제자리, 뿜는 동안 절반 속도 */
	private static final int[] INHALE_TICKS = {20, 12};
	private static final float[] BREATH_REACH = {9, 11};
	private static final float[] BREATH_ANGLE = {70, 45};
	/** 2페이즈의 두 갈래가 가운데에서 벌어진 각도 */
	private static final float BREATH_SPREAD = 37.5F;
	private static final float BREATH_DAMAGE = 4;
	private static final int BREATH_HITS = 3;
	/** 한 번 닿고 다음에 닿을 때까지 */
	private static final int BREATH_BEAT = 10;
	/** 브레스가 끝난 뒤 다음 공격까지 */
	private static final int BREATH_PAUSE = 60;
	/** 숨을 머금은 머리가 받는 배율 */
	private static final float INHALING_HEAD = 2;
	private static final float WALK = 0.5F;

	/** 들리는 거리 = 16칸 × 음량: 보스의 탑뷰 카메라에도 들리게 */
	private static final float LOUD = 5;

	private static int swings;
	private static int lastSwing;

	private EnderDragon() {
	}

	public static void register() {
		BossSkills.register(CLAW, EnderDragon::claw);
		for (String skill : List.of(BREATH, WINGBEAT, RUSH, CRYSTAL, FLIGHT)) {
			BossSkills.register(skill, (boss, aim, stage) -> false);
		}
	}

	public static void forget() {
		swings = 0;
		lastSwing = 0;
	}

	// ---- 할퀴기와 브레스 ----

	private static boolean claw(ServerPlayer boss, Vec3 aim, int stage) {
		if (BossInput.now() - lastSwing > COMBO_TICKS) {
			swings = 0;
		}
		lastSwing = BossInput.now();
		int swing = swings++ % 3;
		float yaw = SiegeGiant.yaw(boss, aim);
		if (swing == 2) {
			inhale(boss, yaw, stage);
			return true;
		}
		int ticks = CLAW_TICKS[stage];
		BossBody.act(boss, swing == 0 ? DragonRig.CLAW_LEFT : DragonRig.CLAW_RIGHT, ticks, 0, WALK);
		Telegraph cone = new Telegraph(Telegraph.Shape.CONE, boss.position(), yaw, CLAW_REACH, CLAW_ANGLE, ticks, Telegraph.Kind.DAMAGE);
		Telegraphs.cast(boss, cone.following(boss), targets -> {
			sound(boss, SoundEvents.ENDER_DRAGON_FLAP);
			targets.forEach(target -> strike(boss, target, CLAW, CLAW_DAMAGE));
		});
		return true;
	}

	private static void inhale(ServerPlayer boss, float yaw, int stage) {
		int ticks = INHALE_TICKS[stage];
		BossInput.pause(ticks + BREATH_HITS * BREATH_BEAT + BREATH_PAUSE);
		BossBody.act(boss, DragonRig.INHALE, ticks);
		BossParts.expose(BossRig.Part.HEAD, INHALING_HEAD, ticks);
		sound(boss, SoundEvents.ENDER_DRAGON_GROWL);
		breathe(boss, yaw, stage, 0);
	}

	/** 브레스가 닿는 범위. side = 1페이즈 0, 2페이즈는 왼쪽 머리 -1과 오른쪽 머리 1 */
	public static Telegraph breathCone(Vec3 at, float yaw, int stage, int side) {
		return breathCone(at, yaw, stage, side, 0, Telegraph.Kind.DAMAGE);
	}

	private static Telegraph breathCone(Vec3 at, float yaw, int stage, int side, int ticks, Telegraph.Kind kind) {
		return new Telegraph(Telegraph.Shape.CONE, at, yaw + side * BREATH_SPREAD, BREATH_REACH[stage], BREATH_ANGLE[stage], ticks, kind)
				.covered(Telegraph.Cover.SIGHT);
	}

	/**
	 * beat번째로 닿을 자리를 예고하고, 다 차면 태운 뒤 다음으로. 0은 숨 머금기, 마지막({@link #BREATH_HITS})은 피해 없이 장판만 남긴다.
	 * 예고가 끊기면(추락·페이즈 전환) 브레스도 거기서 끝난다.
	 */
	private static void breathe(ServerPlayer boss, float yaw, int stage, int beat) {
		boolean last = beat == BREATH_HITS;
		int[] sides = stage == 0 ? new int[] {0} : new int[] {-1, 1};
		int[] waiting = {sides.length};
		// 두 갈래에 걸쳐도 한 번만 맞는다
		Set<LivingEntity> hit = new LinkedHashSet<>();
		for (int side : sides) {
			Telegraph cone = breathCone(boss.position(), yaw, stage, side, beat == 0 ? INHALE_TICKS[stage] : BREATH_BEAT,
					last ? Telegraph.Kind.SPECIAL : Telegraph.Kind.DAMAGE);
			Telegraphs.cast(boss, cone.following(boss), targets -> {
				hit.addAll(targets);
				if (--waiting[0] > 0) {
					return;
				}
				if (last) {
					for (int each : sides) {
						BreathPatches.leave(boss, breathCone(boss.position(), yaw, stage, each));
					}
					BossBody.endAct(boss, BREATH);
					return;
				}
				if (beat == 0) {
					BossBody.act(boss, BREATH, BREATH_HITS * BREATH_BEAT, 0, WALK);
				}
				sound(boss, SoundEvents.ENDER_DRAGON_SHOOT);
				for (int each : sides) {
					flames(boss, breathCone(boss.position(), yaw, stage, each));
				}
				hit.forEach(target -> burn(boss, target));
				// 이번에 판이 끝났거나 쓰러졌으면 더 뿜지 않는다
				if (RaidTeams.fighting(boss.level().getServer()) && !BossGuard.halted(boss)) {
					breathe(boss, yaw, stage, beat + 1);
				}
			});
		}
	}

	/** 막히지 않은 자리에만 피어오르는 숨결 */
	private static void flames(ServerPlayer boss, Telegraph cone) {
		ServerLevel level = boss.level();
		for (double d = 3; d <= cone.length(); d += 1) {
			for (float angle = -cone.width() / 2 + 5; angle < cone.width() / 2; angle += 12) {
				Vec3 at = cone.at().add(Vec3.directionFromRotation(0, cone.yaw() + angle).scale(d));
				if (cone.reaches(level, at)) {
					level.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1F), at.x, at.y + 1, at.z, 2, 0.4, 0.5, 0.4, 0.02);
				}
			}
		}
	}

	/** 브레스에 한 번 닿았다. 막아도 방패가 무력화되지 않는다({@link BossGuard#onShielded}) */
	public static boolean burn(ServerPlayer boss, LivingEntity target) {
		return hurt(boss, target, BREATH, BREATH_DAMAGE, boss.damageSources().thrown(boss, boss));
	}

	/** 몸으로 때린다(방패로 막힌다) */
	public static boolean strike(ServerPlayer boss, LivingEntity target, String skill, float amount) {
		return hurt(boss, target, skill, amount, boss.damageSources().playerAttack(boss));
	}

	private static void sound(ServerPlayer boss, SoundEvent sound) {
		boss.level().playSound(null, boss.getX(), boss.getY(), boss.getZ(), sound, SoundSource.PLAYERS, LOUD, 1F);
	}

	private static boolean hurt(ServerPlayer boss, LivingEntity target, String skill, float amount, DamageSource source) {
		float scale = RaidState.get(boss.level().getServer()).settings().damagePercent() / 100F;
		return AugmentDamage.dealAs(skill, boss, target, source, amount * scale, false);
	}
}
