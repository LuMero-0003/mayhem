package com.mayhem.raid.boss;

import com.mayhem.ServerMemory;
import com.mayhem.combat.AugmentDamage;
import com.mayhem.raid.Arena;
import com.mayhem.raid.BossAction;
import com.mayhem.raid.BossBody;
import com.mayhem.raid.BossGuard;
import com.mayhem.raid.BossInput;
import com.mayhem.raid.BossParts;
import com.mayhem.raid.BossRaid;
import com.mayhem.raid.BossRig;
import com.mayhem.raid.BossSkills;
import com.mayhem.raid.BreathPatches;
import com.mayhem.raid.RaidState;
import com.mayhem.raid.RaidTeams;
import com.mayhem.raid.TailSwipe;
import com.mayhem.raid.Telegraph;
import com.mayhem.raid.Telegraphs;
import com.mayhem.skill.DefenseSkills;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 엔더 드래곤({@code mayhem:ender_dragon}): 할퀴기와 브레스·저절로 나가는 꼬리치기·날갯짓·엔더 돌격·엔드 수정·종말의 비행. 브레스가 지나간 바닥에는
 * 고정 피해 장판이 남는다. 놓은 블록은 종말의 비행으로 떠오를 때와, 기본 공격 브레스를 끝까지 맞았을 때만 부서진다. 수치는 모두 임시.
 */
public final class EnderDragon {
	static final String CLAW = "dragon_claw";
	/** 세 번째 기본 공격. 따로 쓰는 칸은 없고 피해 기록과 이름에만 쓴다 */
	public static final String BREATH = "dragon_breath";
	/** 저절로 나가는 꼬리치기 */
	static final String TAIL = "dragon_tail";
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

	/** 브레스: 숨을 머금는 동안(예고) 떠올라 뒤로 물러나고, 서 있던 자리부터 뿜는다. 뿜는 동안 절반 속도 */
	private static final int[] INHALE_TICKS = {20, 12};
	/** 입에서부터 */
	private static final float[] BREATH_REACH = {10, 13};
	private static final float[] BREATH_ANGLE = {70, 45};
	/** 물러나는 움직임이 숨을 다 머금기 이만큼 전에 끝난다 */
	private static final int GLIDE_REST = 4;
	/** 물러난 자리가 이보다 어긋났으면 맞춘다 */
	private static final double GLIDE_OFF = 0.6;
	/** 뿜는 자세에서 몸 가운데부터 입까지: 단계마다, x 왼쪽·z 앞 */
	private static final List<List<Vec3>> MOUTHS = List.of(breathingMouths(0), breathingMouths(1));
	private static final float BREATH_DAMAGE = 4;
	private static final int BREATH_HITS = 6;
	/** 한 번 닿고 다음에 닿을 때까지 */
	private static final int BREATH_BEAT = 10;
	/** 브레스가 끝난 뒤 다음 공격까지 */
	private static final int BREATH_PAUSE = 60;
	/** 숨을 머금은 머리가 받는 배율 */
	private static final float INHALING_HEAD = 2;
	private static final float WALK = 0.5F;

	/** 꼬리치기: 이 사이의 무작위 시간마다, 몸 뒤쪽 부채꼴 */
	private static final int TAIL_EVERY = 200;
	private static final int TAIL_VARIES = 200;
	private static final int TAIL_TICKS = 15;
	private static final float TAIL_REACH = 12;
	public static final float TAIL_ANGLE = 100;
	private static final float TAIL_DAMAGE = 9;
	/** 꼬리가 뒤를 지나가기 시작하는 때(타격 전) */
	private static final int TAIL_SWING = 5;

	/** 엔더 돌격(페이즈마다). 두 번째는 더 짧고 빠르기는 같다 */
	private static final int[] RUSH_TICKS = {24, 18};
	private static final int[] RUSH_RUN = {18, 13};
	private static final int RUSH_AGAIN_RUN = 8;
	private static final float RUSH_LENGTH = 28;
	private static final float RUSH_AGAIN_LENGTH = 17;
	public static final float RUSH_WIDTH = 8;
	private static final float[] RUSH_DAMAGE = {12, 15};
	private static final float RUSH_AGAIN_DAMAGE = 9;
	private static final double[] RUSH_PUSH = {1.6, 1.85};
	private static final double[] RUSH_LIFT = {0.4, 0.45};
	private static final int RUSH_CHAIN = 100;
	/** 마지막 걸음이 보스 클라이언트에 닿을 때까지 */
	private static final int SETTLE_TICKS = 2;

	/** 수정이 떨어지기까지({@link EndCrystals}) */
	static final int CRYSTAL_TICKS = 24;

	/** 서 있을 때 필요한 반폭과, 맵 가장자리에서 띄우는 거리 */
	private static final double BODY = 1.4;
	private static final double EDGE = 2;
	/** 막힌 자리에서 이만큼까지 빈 바닥을 찾는다 */
	private static final int LANDING_REACH = 16;

	/** 날갯짓: 안쪽 반경(페이즈마다)과 2페이즈의 바깥 바람 */
	/** 2페이즈는 더 넓어 달려서 벗어날 시간을 더 준다 */
	private static final int[] WINGBEAT_TICKS = {26, 34};
	private static final float[] WINGBEAT_RADIUS = {12, 13};
	private static final float WINGBEAT_DAMAGE = 10;
	private static final double[] WINGBEAT_PUSH = {1.4, 1.6};
	private static final double[] WINGBEAT_LIFT = {0.7, 0.8};
	private static final float WIND_RADIUS = 22;
	private static final float WIND_DAMAGE = 5;
	/** 2페이즈: 날개를 친 순간부터 이만큼 투사체를 튕겨 낸다 */
	private static final int REFLECT_TICKS = 10;
	/** 튕겨 낸 투사체에 붙는 태그와 그 피해 배율 */
	public static final String REFLECTED = "mayhem_reflected";
	private static final float REFLECTED_DAMAGE = 0.5F;

	/** 테스트: 저절로 나가는 꼬리치기를 끈다 */
	static boolean tailOff;

	private static int swings;
	private static int lastSwing;
	/** 다음 꼬리치기. 0이면 아직 정하지 않았다 */
	private static int nextTail;
	/** 떠 있는 꼬리치기 예고 */
	private static int swiping;
	/** 이번 브레스에 닿은 놓은 블록 → 닿은 횟수. 두 머리가 함께 닿으면 두 번으로 센다 */
	private static final Map<BlockPos, Integer> BURNT = ServerMemory.map();

	private EnderDragon() {
	}

	public static void register() {
		BossSkills.register(CLAW, EnderDragon::claw);
		BossSkills.register(WINGBEAT, EnderDragon::wingbeat);
		BossSkills.register(RUSH, EnderDragon::rush);
		BossSkills.register(CRYSTAL, EnderDragon::crystal);
		DragonCrystal.register();
		BossSkills.register(FLIGHT, FlightOfTheEnd::cast);
		// 스킬 칸은 없지만 결과 화면이 보스 기술로 알아보게
		BossSkills.register(BREATH, (boss, aim, stage) -> false);
		BossSkills.register(TAIL, (boss, aim, stage) -> false);
	}

	public static void forget() {
		swings = 0;
		lastSwing = 0;
		nextTail = 0;
		BURNT.clear();
		EndCrystals.forget();
		DragonSounds.forget();
	}

	/** 판이 끝났다: 날고 있으면 내려놓고, 돌격하며 기둥을 지나던 중이면 옆 바닥에 세운다 */
	public static void land(ServerPlayer boss) {
		FlightOfTheEnd.stop(boss);
		if (BossBody.phasing(boss)) {
			place(boss, landing(boss, boss.position()));
			BossBody.endAct(boss, BossAction.RUSH);
		}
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
			sound(boss, "claw");
			DragonFx.spawn(boss, DragonFx.CLAW, boss.position(), CLAW_REACH, 18, yaw, swing == 0 ? 30 : -30);
			targets.forEach(target -> strike(boss, target, CLAW, CLAW_DAMAGE));
		});
		return true;
	}

	private static void inhale(ServerPlayer boss, float yaw, int stage) {
		int ticks = INHALE_TICKS[stage];
		BossInput.pause(ticks + BREATH_HITS * BREATH_BEAT + BREATH_PAUSE);
		BossBody.act(boss, DragonRig.INHALE, ticks);
		BossParts.expose(BossRig.Part.HEAD, INHALING_HEAD, ticks);
		sound(boss, stage == 0 ? "inhale" : "inhale_2");
		Vec3 at = retreat(boss, yaw, stage);
		glide(boss, at, ticks);
		breathe(boss, at, yaw, stage, 0);
		heal(boss.level());
		BossSkills.after(ticks + (BREATH_HITS + 1) * BREATH_BEAT, () -> heal(boss.level()));
	}

	/** 놓은 블록에 브레스가 한 번 닿았다. 한 갈래를 끝까지 맞은 만큼({@link #BREATH_HITS}) 닿으면 무너진다 */
	private static void wear(ServerPlayer boss, List<Telegraph> flames) {
		ServerLevel level = boss.level();
		flames.stream().flatMap(flame -> Arena.exposed(level, flame).stream()).toList().forEach(pos -> {
			int times = BURNT.merge(pos, 1, Integer::sum);
			if (times >= BREATH_HITS) {
				BURNT.remove(pos);
				crack(level, pos, -1);
				Arena.burnAway(level, pos);
			} else {
				crack(level, pos, times * 9 / BREATH_HITS);
			}
		});
	}

	/** 덜 닳은 블록의 금을 지운다 */
	private static void heal(ServerLevel level) {
		BURNT.keySet().forEach(pos -> crack(level, pos, -1));
		BURNT.clear();
	}

	/** 금이 간 정도 0~9, -1이면 없앤다. 번호는 캐는 사람의 엔티티 번호와 겹치지 않게 음수 */
	private static void crack(ServerLevel level, BlockPos pos, int stage) {
		level.destroyBlockProgress(-1 - (pos.hashCode() & 0x3FFFFFFF), pos, stage);
	}

	/** 입이 서 있던 자리에 오도록 물러난 곳. 뒤가 막혔거나 맵 끝이면 그 앞까지만 */
	private static Vec3 retreat(ServerPlayer boss, float yaw, int stage) {
		Vec3 back = Vec3.directionFromRotation(0, yaw).scale(-1);
		double length = MOUTHS.get(stage).getFirst().z;
		Vec3 at = boss.position();
		for (double done = 0.5; done <= length + 0.25; done += 0.5) {
			Vec3 floor = floor(boss, boss.position().add(back.scale(Math.min(done, length))), BossBody.airborne(boss));
			if (floor == null || Math.abs(floor.y - at.y) > 1.1 || !inside(boss, floor, BossBody.airborne(boss))
					|| boss.level().getBlockCollisions(boss, standing(floor, BODY, boss.getBbHeight())).iterator().hasNext()) {
				break;
			}
			at = floor;
		}
		return at;
	}

	/** 떠올라 물러난다: 천천히 떠나 천천히 멈춘다 */
	private static void glide(ServerPlayer boss, Vec3 to, int ticks) {
		int run = ticks - GLIDE_REST;
		Vec3 way = to.subtract(boss.position()).multiply(1, 0, 1);
		int[] tick = new int[1];
		BossSkills.start(boss, false, () -> {
			int now = tick[0]++;
			if (BossGuard.halted(boss)) {
				move(boss, Vec3.ZERO);
				return true;
			}
			if (now < run) {
				move(boss, way.scale(DragonRig.smooth((now + 1F) / run) - DragonRig.smooth((float) now / run)));
				return false;
			}
			move(boss, Vec3.ZERO);
			if (now < ticks - 2) {
				return false;
			}
			if (boss.position().distanceTo(to) > GLIDE_OFF) {
				place(boss, to);
			}
			return true;
		});
	}

	/** 몸이 at에 있을 때 브레스가 닿는 범위. 입에서 시작한다. side = 1페이즈 0, 2페이즈는 왼쪽 머리 -1과 오른쪽 머리 1 */
	public static Telegraph breathCone(Vec3 at, float yaw, int stage, int side) {
		return breathCone(at, yaw, stage, side, 0, Telegraph.Kind.DAMAGE);
	}

	private static Telegraph breathCone(Vec3 at, float yaw, int stage, int side, int ticks, Telegraph.Kind kind) {
		return new Telegraph(Telegraph.Shape.CONE, at, yaw - side * DragonRig.BREATH_CROSS * Mth.RAD_TO_DEG, BREATH_REACH[stage], BREATH_ANGLE[stage], ticks, kind)
				.covered(Telegraph.Cover.SIGHT).from(mouth(yaw, stage, side));
	}

	/** 뿜는 동안 몸에서 입까지(수평) */
	private static Vec3 mouth(float yaw, int stage, int side) {
		Vec3 mouth = MOUTHS.get(stage).get(Math.max(0, side));
		return Vec3.directionFromRotation(0, yaw).scale(mouth.z).add(Vec3.directionFromRotation(0, yaw - 90).scale(mouth.x));
	}

	/** 판정이 화면의 입에서 시작하도록 자세에서 바로 구한다. 왼쪽 머리부터 */
	private static List<Vec3> breathingMouths(int stage) {
		DragonRig rig = new DragonRig();
		rig.pose(new BossRig.Pose(0, stage, 0, 0, 0, 0, new BossAction(BREATH, BREATH_BEAT, 0, 0, WALK), BREATH_BEAT));
		return rig.mouths(stage).stream().map(mouth -> new Vec3(stage == 0 ? 0 : mouth.x * rig.pixel(), 0, -mouth.z * rig.pixel()))
				.sorted(java.util.Comparator.comparingDouble(mouth -> -mouth.x)).toList();
	}

	/**
	 * beat번째로 닿을 자리를 예고하고, 다 차면 태운 뒤 다음으로. 0은 숨 머금기, 마지막({@link #BREATH_HITS})은 피해 없이 장판만 남긴다.
	 * 예고가 끊기면(추락·페이즈 전환) 브레스도 거기서 끝난다. at = 몸의 자리(숨을 머금는 동안에는 물러날 곳에 미리 예고한다)
	 */
	private static void breathe(ServerPlayer boss, Vec3 at, float yaw, int stage, int beat) {
		boolean last = beat == BREATH_HITS;
		int[] sides = stage == 0 ? new int[] {0} : new int[] {-1, 1};
		int[] waiting = {sides.length};
		// 두 갈래에 걸쳐도 한 번만 맞는다
		Set<LivingEntity> hit = new LinkedHashSet<>();
		for (int side : sides) {
			Telegraph cone = breathCone(at, yaw, stage, side, beat == 0 ? INHALE_TICKS[stage] : BREATH_BEAT,
					last ? Telegraph.Kind.SPECIAL : Telegraph.Kind.DAMAGE);
			Telegraphs.cast(boss, beat == 0 ? cone : cone.following(boss), targets -> {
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
				sound(boss, beat > 0 ? "breath_on" : stage == 0 ? "breath" : "breath_2");
				List<Telegraph> flames = new ArrayList<>();
				for (int each : sides) {
					Telegraph flame = breathCone(boss.position(), yaw, stage, each);
					if (!flame.free(boss.level())) {
						continue;
					}
					DragonFx.spawn(boss, DragonFx.BREATH, flame.at(), flame.length(), BREATH_BEAT + DragonFx.LINGER, flame.yaw(), flame.width());
					flames.add(flame);
				}
				wear(boss, flames);
				hit.forEach(target -> burn(boss, target));
				// 이번에 판이 끝났거나 쓰러졌으면 더 뿜지 않는다
				if (RaidTeams.fighting(boss.level().getServer()) && !BossGuard.halted(boss)) {
					breathe(boss, boss.position(), yaw, stage, beat + 1);
				}
			});
		}
	}

	// ---- 꼬리치기 ----

	/** 보스전 tick마다. 다른 공격을 하고 있으면 끝날 때까지 미룬다 */
	public static void tick(MinecraftServer server) {
		ServerPlayer boss = RaidTeams.boss(server).filter(BossGuard::isBoss).orElse(null);
		if (tailOff || boss == null || BossRaid.definition(server).filter(def -> def.basic().equals(CLAW)).isEmpty()) {
			nextTail = 0;
			return;
		}
		int now = BossInput.now();
		boolean strikes = nextTail > 0 && now >= nextTail && BossInput.free(boss);
		if (strikes) {
			swipe(boss);
		}
		if (nextTail == 0 || strikes) {
			nextTail = now + TAIL_EVERY + boss.getRandom().nextInt(TAIL_VARIES + 1);
		}
	}

	/** 떠오르며 끊긴다 */
	static void dropTail(ServerPlayer boss) {
		Telegraphs.cancel(swiping);
		boss.removeAttached(TailSwipe.STATE);
	}

	/** 뒤를 휩쓴다. 그동안 몸을 돌리고 다른 공격을 해도 예고한 쪽을 친다 */
	private static void swipe(ServerPlayer boss) {
		float yaw = boss.getYRot() + 180;
		TailSwipe swipe = new TailSwipe(TAIL_TICKS, boss.level().getGameTime(), yaw);
		boss.setAttached(TailSwipe.STATE, swipe);
		// 꼬리가 지나가는 쪽
		int side = swipe.side();
		sound(boss, "tail_ready");
		int[] left = {TAIL_TICKS - TAIL_SWING};
		BossSkills.start(boss, false, () -> {
			if (BossGuard.halted(boss) || !swipe.equals(boss.getAttached(TailSwipe.STATE))) {
				boss.removeAttached(TailSwipe.STATE);
				return true;
			}
			if (--left[0] > 0) {
				return false;
			}
			sound(boss, "tail");
			DragonFx.spawn(boss, DragonFx.TAIL, boss.position(), TAIL_REACH, 24, yaw, -side * 30);
			return true;
		});
		Telegraph cone = new Telegraph(Telegraph.Shape.CONE, boss.position(), yaw, TAIL_REACH, TAIL_ANGLE, TAIL_TICKS, Telegraph.Kind.DAMAGE);
		Vec3 sweep = Vec3.directionFromRotation(0, yaw - side * 90);
		swiping = Telegraphs.release(boss, cone.following(boss), targets -> targets.forEach(target -> {
			if (strike(boss, target, TAIL, TAIL_DAMAGE)) {
				// 꼬리가 지나가는 쪽 바깥으로
				Vec3 out = target.position().subtract(boss.position()).multiply(1, 0, 1).normalize();
				BossGuard.push(target, target.position().subtract(sweep.add(out)), 1.1, 0.4);
			}
		}));
	}

	// ---- 날갯짓 ----

	private static boolean wingbeat(ServerPlayer boss, Vec3 aim, int stage) {
		Vec3 at = boss.position();
		float radius = WINGBEAT_RADIUS[stage];
		BossBody.act(boss, WINGBEAT, WINGBEAT_TICKS[stage]);
		sound(boss, "wingbeat_ready");
		Telegraphs.cast(boss, new Telegraph(Telegraph.Shape.CIRCLE, at, 0, radius, 0, WINGBEAT_TICKS[stage], Telegraph.Kind.DAMAGE), targets -> {
			sound(boss, "wingbeat");
			DragonFx.spawn(boss, DragonFx.GUST, at, radius, 22, 0, 0);
			if (stage >= 1) {
				DragonFx.spawn(boss, DragonFx.GUST, at, WIND_RADIUS, 24, 0, 0);
			}
			blow(boss, at, targets, WINGBEAT_DAMAGE, WINGBEAT_PUSH[stage], WINGBEAT_LIFT[stage]);
			if (stage >= 1) {
				reflect(boss);
			}
		});
		if (stage >= 1) {
			Telegraphs.cast(boss, new Telegraph(Telegraph.Shape.RING, at, 0, WIND_RADIUS, radius, WINGBEAT_TICKS[stage], Telegraph.Kind.DAMAGE),
					targets -> blow(boss, at, targets, WIND_DAMAGE, WINGBEAT_PUSH[stage] / 2, WINGBEAT_LIFT[stage] / 2));
		}
		return true;
	}

	private static void blow(ServerPlayer boss, Vec3 from, List<LivingEntity> targets, float damage, double out, double up) {
		for (LivingEntity target : targets) {
			if (strike(boss, target, WINGBEAT, damage)) {
				BossGuard.push(target, from, out, up);
			}
		}
	}

	private static void reflect(ServerPlayer boss) {
		int[] left = {REFLECT_TICKS};
		BossSkills.start(boss, false, () -> {
			for (Projectile projectile : boss.level().getEntitiesOfClass(Projectile.class, boss.getBoundingBox().inflate(WIND_RADIUS))) {
				Vec3 motion = projectile.getDeltaMovement();
				Vec3 toBoss = boss.position().subtract(projectile.position());
				if (projectile.getOwner() != boss && !projectile.entityTags().contains(REFLECTED) && DefenseSkills.deflectable(projectile)
						&& toBoss.horizontalDistance() <= WIND_RADIUS && motion.lengthSqr() > 0.01 && motion.dot(toBoss) > 0) {
					projectile.addTag(REFLECTED);
					DefenseSkills.turnBack(boss, projectile);
					DragonSounds.play(boss.level(), projectile.position(), "reflect");
				}
			}
			return --left[0] <= 0;
		});
	}

	/** 튕겨 낸 투사체가 주는 피해의 배율. 그 밖의 피해는 1 */
	public static float reflectedScale(DamageSource source) {
		return source.getDirectEntity() instanceof Projectile projectile && projectile.entityTags().contains(REFLECTED) ? REFLECTED_DAMAGE : 1;
	}

	// ---- 엔드 수정 ----

	private static boolean crystal(ServerPlayer boss, Vec3 aim, int stage) {
		BossBody.act(boss, CRYSTAL, CRYSTAL_TICKS);
		sound(boss, "crystal_cast");
		EndCrystals.drop(boss, aim, stage);
		return true;
	}

	// ---- 엔더 돌격 ----

	private static boolean rush(ServerPlayer boss, Vec3 aim, int stage) {
		boolean again = BossInput.chaining(RUSH);
		float yaw = SiegeGiant.yaw(boss, aim);
		Vec3 from = boss.position();
		Vec3 forward = Vec3.directionFromRotation(0, yaw);
		double length = insideAlong(boss, from, forward, again ? RUSH_AGAIN_LENGTH : RUSH_LENGTH);
		Vec3 to = landing(boss, from.add(forward.scale(length)));
		Telegraph line = new Telegraph(Telegraph.Shape.LINE, from, yaw, (float) length, RUSH_WIDTH, RUSH_TICKS[stage], Telegraph.Kind.DAMAGE);
		BossBody.act(boss, RUSH, line.ticks());
		sound(boss, "rush_ready");
		Telegraphs.cast(boss, line, targets -> dash(boss, line, to, stage, again));
		return true;
	}

	private static void dash(ServerPlayer boss, Telegraph line, Vec3 to, int stage, boolean again) {
		int run = again ? RUSH_AGAIN_RUN : RUSH_RUN[stage];
		float damage = again ? RUSH_AGAIN_DAMAGE : RUSH_DAMAGE[stage];
		Vec3 from = line.at();
		Vec3 step = to.subtract(from).scale(1.0 / run);
		double pace = line.length() / run;
		Vec3 forward = Vec3.directionFromRotation(0, line.yaw());
		Set<LivingEntity> hit = new HashSet<>();
		BossBody.act(boss, BossAction.RUSH, run, SETTLE_TICKS);
		sound(boss, "rush");
		DragonFx.spawn(boss, DragonFx.RUSH, from, line.length(), run + DragonFx.LINGER, line.yaw(), 0);
		int[] tick = new int[1];
		BossSkills.start(boss, true, () -> {
			if (BossGuard.halted(boss)) {
				place(boss, landing(boss, boss.position()));
				return true;
			}
			if (tick[0] >= run) {
				move(boss, Vec3.ZERO);
				if (tick[0]++ < run + SETTLE_TICKS) {
					return false;
				}
				// 예고를 보고 그 자리에 블록을 쌓았을 수 있다
				place(boss, landing(boss, to));
				BossBody.endAct(boss, BossAction.RUSH);
				if (stage >= 1 && !again) {
					BossInput.again(boss, RUSH, RUSH_CHAIN);
				}
				return true;
			}
			double done = pace * tick[0]++;
			// 예고한 범위를 넘지 않게
			Telegraph part = new Telegraph(Telegraph.Shape.LINE, from.add(forward.scale(done)), line.yaw(),
					(float) Math.min(line.length() - done, pace + 1), RUSH_WIDTH, 0, Telegraph.Kind.DAMAGE);
			for (LivingEntity target : Telegraphs.targets(boss, part)) {
				if (hit.add(target) && strike(boss, target, RUSH, damage)) {
					DragonSounds.play(boss.level(), target.position(), "rush_hit");
					target.stopRiding();
					Vec3 off = target.position().subtract(from);
					Vec3 aside = new Vec3(-forward.z, 0, forward.x);
					double side = off.dot(aside) < 0 ? -1 : 1;
					BossGuard.push(target, target.position().subtract(aside.scale(side)), RUSH_PUSH[stage], RUSH_LIFT[stage]);
				}
			}
			move(boss, step);
			return false;
		});
	}

	/** 플레이어는 자기 클라이언트가 움직이므로 속도를 보내고, 끝에서 {@link #place}로 맞춘다 */
	private static void move(ServerPlayer boss, Vec3 step) {
		BossGuard.move(() -> boss.connection.send(new ClientboundSetEntityMotionPacket(boss.getId(), step)));
	}

	static void place(ServerPlayer boss, Vec3 at) {
		place(boss, at, boss.getYRot());
	}

	static void place(ServerPlayer boss, Vec3 at, float yaw) {
		boss.teleportTo(boss.level(), at.x, at.y, at.z, Set.of(), yaw, boss.getXRot(), true);
	}

	/** from에서 forward 쪽으로 맵 안에 남아 있는 만큼(최대 length) */
	private static double insideAlong(ServerPlayer boss, Vec3 from, Vec3 forward, double length) {
		double reach = length;
		while (reach > 0 && !inside(boss, from.add(forward.scale(reach)), BossBody.airborne(boss))) {
			reach -= 0.5;
		}
		return Math.max(0, reach);
	}

	/** air = 떠 있어서 공허 위도 되는지 */
	private static boolean inside(ServerPlayer boss, Vec3 at, boolean air) {
		Vec3 centre = BossRaid.centre(boss.level().getServer());
		return centre == null || Math.hypot(at.x - centre.x, at.z - centre.z) <= limit(boss, air);
	}

	private static double limit(ServerPlayer boss, boolean air) {
		MinecraftServer server = boss.level().getServer();
		return (air ? BossRaid.outer(server) : BossRaid.edge(server)) - EDGE;
	}

	/** to에서 가장 가까운, 몸이 들어가는 맵 바닥(떠 있는 페이즈에는 공허 위도). 기둥과 놓은 블록을 피한다. 없으면 지금 자리 */
	public static Vec3 landing(ServerPlayer boss, Vec3 to) {
		return landing(boss, to, BODY, boss.getBbHeight(), BossBody.airborne(boss), at -> true);
	}

	/** 반폭 half, 높이 height인 것이 설 수 있는, allowed인 자리. 커서가 기둥 옆면을 가리켜도 바닥 높이에서 찾는다 */
	static Vec3 landing(ServerPlayer boss, Vec3 aim, double half, double height, boolean air, Predicate<Vec3> allowed) {
		Vec3 centre = BossRaid.centre(boss.level().getServer());
		Vec3 out = centre == null ? Vec3.ZERO : aim.subtract(centre).multiply(1, 0, 1);
		double limit = limit(boss, air);
		// 맵 밖을 가리키면 그쪽 가장자리에서부터 찾는다
		Vec3 inside = out.length() <= limit ? aim : centre.add(out.normalize().scale(limit));
		Vec3 to = centre == null ? aim : new Vec3(inside.x, centre.y, inside.z);
		for (double r = 0; r <= LANDING_REACH; r += 0.5) {
			int around = r == 0 ? 1 : 24;
			for (int i = 0; i < around; i++) {
				double angle = 2 * Math.PI * i / around;
				Vec3 floor = floor(boss, to.add(Math.cos(angle) * r, 0, Math.sin(angle) * r), air);
				if (floor != null && inside(boss, floor, air) && allowed.test(floor)) {
					if (boss.level().getBlockCollisions(boss, standing(floor, half, height)).iterator().hasNext()) {
						continue;
					}
					return floor;
				}
			}
		}
		return boss.position();
	}

	private static AABB standing(Vec3 floor, double half, double height) {
		return new AABB(floor.x - half, floor.y + 0.01, floor.z - half, floor.x + half, floor.y + height, floor.z + half);
	}

	/** 그 자리 위 3칸~아래 6칸에서 디딜 맵 바닥. air면 공허 위도 바닥으로 친다. 없으면 null */
	private static @Nullable Vec3 floor(ServerPlayer boss, Vec3 at, boolean air) {
		ServerLevel level = boss.level();
		for (int i = 3; i >= -6; i--) {
			BlockPos pos = BlockPos.containing(at.x, at.y + i + 0.01, at.z);
			if (solid(level, pos) && !solid(level, pos.above())) {
				double top = Arena.isVoidFloor(level, pos) ? air ? 1 : 0 : level.getBlockState(pos).getCollisionShape(level, pos).max(Direction.Axis.Y);
				return top <= 0 ? null : new Vec3(at.x, pos.getY() + top, at.z);
			}
		}
		return null;
	}

	private static boolean solid(ServerLevel level, BlockPos pos) {
		return Arena.isProtected(level, pos) && !Arena.isVoidEdge(level, pos);
	}

	/** 브레스에 한 번 닿았다. 막아도 방패가 무력화되지 않는다({@link BossGuard#onShielded}) */
	public static boolean burn(ServerPlayer boss, LivingEntity target) {
		return hurt(boss, target, BREATH, BREATH_DAMAGE, boss.damageSources().thrown(boss, boss));
	}

	/** 몸으로 때린다(방패로 막힌다) */
	public static boolean strike(ServerPlayer boss, LivingEntity target, String skill, float amount) {
		return hurt(boss, target, skill, amount, boss.damageSources().playerAttack(boss));
	}

	static void sound(ServerPlayer boss, String name) {
		DragonSounds.play(boss.level(), boss.position(), name);
	}

	/** 막아도 방패가 무력화되지 않는 공격: 여러 번 나눠 맞거나 하늘에서 떨어지는 것 */
	public static boolean sparesShield(String skill) {
		return BREATH.equals(skill) || CRYSTAL.equals(skill) || FLIGHT.equals(skill);
	}

	static boolean hurt(ServerPlayer boss, LivingEntity target, String skill, float amount, DamageSource source) {
		float scale = RaidState.get(boss.level().getServer()).settings().damagePercent() / 100F;
		return AugmentDamage.dealAs(skill, boss, target, source, amount * scale, false);
	}
}
