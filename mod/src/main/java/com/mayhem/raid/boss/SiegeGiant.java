package com.mayhem.raid.boss;

import com.mayhem.ServerMemory;
import com.mayhem.combat.AugmentDamage;
import com.mayhem.combat.Stun;
import com.mayhem.fx.SkillFx;
import com.mayhem.raid.Arena;
import com.mayhem.raid.ArenaDefinition;
import com.mayhem.raid.BossBody;
import com.mayhem.raid.BossGuard;
import com.mayhem.raid.BossInput;
import com.mayhem.raid.BossRaid;
import com.mayhem.raid.BossSkills;
import com.mayhem.raid.RaidState;
import com.mayhem.raid.RaidTeams;
import com.mayhem.raid.Telegraph;
import com.mayhem.raid.Telegraphs;
import com.mayhem.skill.FallGuard;
import com.mayhem.skill.ModSounds;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 파성거인({@code mayhem:siege_giant}): 바위 주먹·성벽 돌파·지각 뒤집기·낙석 투척·거인의 도약. 놓은 블록을 부술수록 바위 갑옷이 쌓이고,
 * 돌진 중 맵 기둥에 부딪히면 기절하며 갑옷을 모두 잃고 기둥은 무너진다. 모든 공격은 맞은 대상을 1초 동안 느리게 한다. 수치는 모두 임시.
 */
public final class SiegeGiant {
	private static final String FIST = "giant_fist";
	private static final String SLAM = "giant_slam";
	private static final String CHARGE = "giant_charge";
	private static final String UPHEAVAL = "giant_upheaval";
	private static final String BOULDER = "giant_boulder";
	private static final String LEAP = "giant_leap";

	private static final int BLOCKS_PER_ARMOR = 10;
	private static final int MAX_ARMOR = 5;
	private static final float ARMOR_SCALE = 0.5F;
	/** 이보다 작은 피해(독·화상 등)에는 갑옷이 벗겨지지 않는다 */
	private static final float ARMOR_MIN_DAMAGE = 2F;
	/** 몸이 부수는 높이(발밑부터) */
	private static final int BREAK_HEIGHT = 12;

	/** 주먹: 앞쪽 부채꼴. 3페이즈만 한 칸 멀리 닿고 각도는 같다 */
	private static final float[] FIST_REACH = {10, 10, 11};
	private static final float FIST_ANGLE = 92;
	private static final float SLAM_RADIUS = 8;
	/** 주먹·내려찍기가 떨어지기까지(페이즈별). 0.33(18 / 24)과 0.34(16 / 21)의 중간. 내려찍은 뒤에는 간격이 SLAM_PAUSE배 */
	private static final int[] FIST_TICKS = {17, 14, 11};
	private static final int[] SLAM_TICKS = {23, 19, 14};
	private static final int SLAM_PAUSE = 3;
	/** 이만큼 치지 않으면 내려찍기까지 세던 수를 잊는다 */
	private static final int COMBO_TICKS = 60;
	/** 충격파 고리: 2페이즈는 내려찍기, 3페이즈는 주먹마다. 주먹의 고리는 안쪽을 비워 등 뒤에 피할 자리를 둔다 */
	private static final float RING_INNER = 7;
	private static final float FIST_RING_INNER = 10;
	private static final float RING_OUTER = 12;

	private static final float CHARGE_LENGTH = 25;
	/** 페이즈별 예고(tick). 0.33(36)과 0.34(30)의 중간 */
	private static final int[] CHARGE_TICKS = {33, 24, 19};
	/** 돌진 예고음의 길이: 끝나는 순간이 출발 */
	private static final int CHARGE_SOUND = 18;
	private static final float CHARGE_WIDTH = 8.4F;
	/** tick마다 나아가는 거리 */
	private static final double CHARGE_STEP = 2;
	/** 블록은 이만큼 앞서 부순다: 보스 클라이언트가 지연 때문에 막히지 않게 */
	private static final double BREAK_AHEAD = 7;
	/** 기둥 가운데에서 이 거리 안이면 부딪힌 것 */
	private static final double PILLAR_CONTACT = 4.5;
	/** 몸이 벽에 닿는지 볼 때 쓰는 반폭 */
	private static final double BODY = 1.7;
	private static final int PILLAR_STUN = 120;
	private static final int CHAIN_TICKS = 80;
	/** 들이받힌 대상은 보스 앞 이만큼에 매달려 끌려간다: 앞으로, 옆으로 최대, 위로 */
	private static final double CARRY_AHEAD = 2.2;
	private static final double CARRY_SIDE = 2;
	private static final double CARRY_UP = 1.1;
	/** 달리는 동작이 발을 딛는 간격(tick) */
	private static final int RUN_STEP = 3;
	private static final int SETTLE_TICKS = 2;
	/** 타격 뒤에도 제자리에 멈춰 있는 시간 */
	private static final int REST = 6;

	/** 3페이즈: 돌진이 끝난 자리를 내려찍는다 */
	private static final String LANDING = "giant_landing";
	private static final float LANDING_RADIUS = 9;
	private static final int LANDING_TICKS = 10;

	/** 페이즈마다 */
	private static final int[] UPHEAVAL_LENGTH = {16, 18, 20};
	private static final float UPHEAVAL_WIDTH = 5;
	/** 2페이즈 세 갈래, 3페이즈 다섯 갈래(와 뒤로 한 갈래) 사이의 각도 */
	private static final float UPHEAVAL_FAN = 35;
	/** tick마다 솟는 길이 */
	private static final int UPHEAVAL_STEP = 2;
	/** 땅이 이만큼 솟을 때마다 소리 한 번: 음원(0.7초)이 여러 겹 쌓여 커지지 않게 */
	private static final int UPHEAVAL_SOUND = 4;
	private static final int WALL_TICKS = 120;
	private static final int BOULDER_TICKS = 28;
	private static final float BOULDER_RADIUS = 5;
	/** 2페이즈부터 하늘에서 더 떨어지는 바위: 던진 바위에서의 거리와 하나마다 늦어지는 시간 */
	private static final double ROCKFALL_GAP = 10;
	private static final int ROCKFALL_DELAY = 5;
	/** 던지는 동작이 끝나 다시 움직일 수 있을 때: 던진 바위가 떨어지기 이만큼 전 */
	private static final int BOULDER_FREE = 4;
	/** 3페이즈: 던진 바위가 떨어진 뒤 토벌자마다 하나씩 더 떨어지기까지 */
	private static final int AFTERSHOCK_TICKS = 28;
	private static final double LAUNCH = 0.8;

	/** 도약: 커서 쪽으로 최대 거리, 가운데(피해 전부) 반지름, 그 둘레로 퍼지는 충격파(절반) 한 겹의 폭과 다음 겹까지의 tick */
	private static final float LEAP_RANGE = 14;
	private static final float LEAP_CENTRE = 6;
	private static final float LEAP_WAVE = 6;
	private static final int LEAP_WAVE_TICKS = 8;
	private static final float LEAP_DAMAGE = 14;
	private static final int LEAP_STUN = 60;
	/** 웅크림·솟음·머묾·낙하(tick), 높이 */
	private static final int LEAP_CROUCH = SiegeGiantRig.LEAP_CROUCH;
	private static final int LEAP_RISE = 6;
	private static final int LEAP_HANG = 1;
	private static final int LEAP_FALL = 3;
	private static final int LEAP_TICKS = LEAP_CROUCH + LEAP_RISE + LEAP_HANG + LEAP_FALL;
	private static final double LEAP_HEIGHT = 13;
	/** 솟기 시작하고 이만큼은 제자리에서: 앞에 놓인 벽에 걸리지 않게 */
	private static final int LEAP_CLEAR = 2;
	/** 내릴 자리에 놓인 블록은 내려오기 전에 몸통만큼 부순다 */
	private static final float LEAP_BODY = 4;
	private static final BlockState WALL = Blocks.TUFF.defaultBlockState();

	/** 들리는 거리 = 16칸 × 음량. 보스의 탑뷰 카메라가 약 34칸 떨어져 있고 투기장이 넓어 80칸까지 들리게 한다(가까이서도 1배를 넘지 않음) */
	private static final float LOUD = 5;
	/** 휘두르는 준비음의 길이: 끝나는 순간이 타격 */
	private static final int SWING_SOUND = 9;
	/** 벽을 부수는 소리는 돌진처럼 매 tick 부숴도 이만큼 띄운다 */
	private static final int WALL_SOUND_GAP = 8;

	/** 맞은 대상이 느려지는 시간 */
	private static final int HIT_SLOW = 20;

	private static int swings;
	private static int lastSwing;
	private static int broken;
	private static int armor;
	private static int nextWallSound;
	/** 지금 솟아 있는 돌 → 원래 블록 */
	private static final Map<BlockPos, BlockState> WALLS = ServerMemory.map();

	private SiegeGiant() {
	}

	public static void register() {
		BossSkills.register(FIST, SiegeGiant::fist);
		BossSkills.register(CHARGE, SiegeGiant::charge);
		BossSkills.register(UPHEAVAL, SiegeGiant::upheaval);
		BossSkills.register(BOULDER, SiegeGiant::boulder);
		BossSkills.register(LEAP, SiegeGiant::leap);
	}

	public static void forget() {
		swings = 0;
		lastSwing = 0;
		broken = 0;
		armor = 0;
		nextWallSound = 0;
		WALLS.clear();
	}

	// ---- 바위 주먹 ----

	private static boolean fist(ServerPlayer boss, Vec3 aim, int stage) {
		if (BossInput.now() - lastSwing > COMBO_TICKS) {
			swings = 0;
		}
		lastSwing = BossInput.now();
		boolean slam = ++swings % 3 == 0;
		Vec3 at = boss.position();
		int ticks = (slam ? SLAM_TICKS : FIST_TICKS)[stage];
		BossBody.act(boss, slam ? SLAM : FIST, ticks, REST);
		windUp(boss, at, ModSounds.SKILL_GIANT_SWING, ticks - SWING_SOUND);
		if (slam) {
			BossInput.stretch(SLAM_PAUSE);
		}
		Telegraph shape = slam ? new Telegraph(Telegraph.Shape.CIRCLE, at, 0, SLAM_RADIUS, 0, ticks, Telegraph.Kind.DAMAGE)
				: new Telegraph(Telegraph.Shape.CONE, at, yaw(boss, aim), FIST_REACH[stage], FIST_ANGLE, ticks, Telegraph.Kind.DAMAGE);
		Telegraphs.cast(boss, shape, targets -> {
			breakPlaced(boss, shape);
			targets.forEach(target -> {
				if (melee(boss, target, FIST, slam ? 13 : 9)) {
					BossGuard.push(target, at, slam ? 0.8 : 0.65, slam ? 0.38 : 0.3);
				}
			});
			if (slam) {
				slamSound(boss, at);
				SkillFx.spawn(boss.level(), at, "shockwave", SLAM_RADIUS, 24, null);
			} else {
				sound(boss, at, ModSounds.SKILL_GIANT_FIST);
				dust(boss.level(), at.add(Vec3.directionFromRotation(0, shape.yaw()).scale(7)), 2.4);
			}
		});
		if (stage >= 2 || stage == 1 && slam) {
			Telegraph ring = new Telegraph(Telegraph.Shape.RING, at, 0, RING_OUTER, slam ? RING_INNER : FIST_RING_INNER, ticks, Telegraph.Kind.DAMAGE);
			Telegraphs.cast(boss, ring, targets -> {
				targets.forEach(target -> {
					if (melee(boss, target, FIST, 4)) {
						BossGuard.push(target, at, 0.45, 0.25);
					}
				});
				SkillFx.spawn(boss.level(), at, "shockwave", RING_OUTER, 24, null);
			});
		}
		return true;
	}

	// ---- 성벽 돌파 ----

	private static boolean charge(ServerPlayer boss, Vec3 aim, int stage) {
		boolean again = BossInput.chaining(CHARGE);
		Vec3 at = boss.position();
		float yaw = yaw(boss, aim);
		Telegraph line = new Telegraph(Telegraph.Shape.LINE, at, yaw, CHARGE_LENGTH, CHARGE_WIDTH, CHARGE_TICKS[stage], Telegraph.Kind.DAMAGE);
		windUp(boss, at, ModSounds.SKILL_GIANT_CHARGE, line.ticks() - CHARGE_SOUND);
		// 달리는 동안도 방향을 바꾸지 못한다. 끝나면 endAct가 먼저 푼다
		BossBody.act(boss, CHARGE, line.ticks(), (int) Math.ceil(CHARGE_LENGTH / CHARGE_STEP) + SETTLE_TICKS + 2);
		Telegraphs.cast(boss, line, targets -> run(boss, line, stage >= 1 && !again, stage >= 2));
		return true;
	}

	/** 어디까지 갈 수 있는지. feet는 {@link #CHARGE_STEP}칸마다의 발 위치(마지막은 멈추는 곳), pillar는 부딪혀 멈추는 기둥의 가운데(없으면 null) */
	private record Path(List<Vec3> feet, @Nullable Vec3 pillar) {
	}

	/** 쓰러진 토막은 부수고 지나가므로 없는 것으로 본다. rams면 기둥에 부딪히고(돌진), 아니면 벽처럼 그 앞에서 멈춘다(도약) */
	private static Path path(ServerPlayer boss, Telegraph line, boolean rams) {
		ServerLevel level = boss.level();
		MinecraftServer server = level.getServer();
		Vec3 forward = Vec3.directionFromRotation(0, line.yaw());
		Vec3 centre = BossRaid.centre(server);
		List<Vec3> pillars = rams ? pillars(server, level) : List.of();
		Predicate<BlockPos> wall = pos -> Arena.isProtected(level, pos) && !(rams ? Arena.isStructure(level, pos) : Arena.isRubble(level, pos));
		List<Vec3> feet = new ArrayList<>();
		Vec3 last = line.at();
		double y = last.y;
		for (double d = 0.5; d <= line.length(); d += 0.5) {
			Vec3 next = line.at().add(forward.scale(d));
			Vec3 pillar = pillars.stream().filter(p -> horizontal(p, next) < PILLAR_CONTACT).findFirst().orElse(null);
			if (pillar != null) {
				feet.add(last);
				return new Path(feet, pillar);
			}
			y = ground(next.x, y, next.z, wall, level);
			if (blocked(next.x, y, next.z, wall)) {
				// 튀어나온 돌에 어깨가 먼저 걸려도 기둥은 기둥
				feet.add(last);
				return new Path(feet, pillars.stream().filter(p -> horizontal(p, next) < PILLAR_CONTACT + 2).findFirst().orElse(null));
			}
			if (centre != null && Math.hypot(next.x - centre.x, next.z - centre.z) > BossRaid.edge(boss.level().getServer()) - 1) {
				break;
			}
			last = new Vec3(next.x, y, next.z);
			if (d % CHARGE_STEP == 0) {
				feet.add(last);
			}
		}
		if (feet.isEmpty() || !feet.getLast().equals(last)) {
			feet.add(last);
		}
		return new Path(feet, null);
	}

	/** 디딜 수 없는 높이의 맵 블록에 몸이 닿는지 */
	private static boolean blocked(double x, double y, double z, Predicate<BlockPos> wall) {
		return BlockPos.betweenClosedStream(BlockPos.containing(x - BODY, y + 3, z - BODY), BlockPos.containing(x + BODY, y + 10, z + BODY))
				.anyMatch(wall);
	}

	/** 아직 서 있는 맵 기둥(붕괴로 사라진 것 제외)의 가운데 */
	private static List<Vec3> pillars(MinecraftServer server, ServerLevel level) {
		BlockPos origin = Arena.origin(RaidState.get(server).slot());
		return BossRaid.definition(server).flatMap(def -> ArenaDefinition.get(server, def.arena())).map(ArenaDefinition::pillars)
				.orElse(List.of()).stream().map(origin::offset).filter(pos -> Arena.isProtected(level, pos)).map(Vec3::atBottomCenterOf).toList();
	}

	private static void run(ServerPlayer boss, Telegraph line, boolean chain, boolean landing) {
		Path path = path(boss, line, true);
		ServerLevel level = boss.level();
		Vec3 forward = Vec3.directionFromRotation(0, line.yaw());
		// 예고 동안 옆으로 걸어 나온 만큼은 달리는 동안 되돌린다
		Vec3 drift = line.at().subtract(boss.position()).multiply(1, 0, 1).scale(1.0 / path.feet().size());
		Set<LivingEntity> hit = new HashSet<>();
		// 들이받혀 끌려가는 대상 → 보스 한가운데에서 옆으로 비낀 거리
		Map<LivingEntity, Double> carried = new LinkedHashMap<>();
		boolean lands = landing && path.pillar() == null;
		int[] tick = new int[1];
		// 달리는 몸을 따라간다
		level.playSound(null, boss, ModSounds.SKILL_GIANT_CHARGE_RUN, SoundSource.PLAYERS, LOUD, 1F);
		BossSkills.start(boss, true, () -> {
			if (tick[0] >= path.feet().size()) {
				// 마지막 걸음이 보스 클라이언트에 닿은 뒤에 세우고, 어긋났으면 자리를 맞춘다
				push(boss, Vec3.ZERO);
				if (tick[0]++ < path.feet().size() + SETTLE_TICKS) {
					return false;
				}
				settle(boss, path.feet().getLast());
				carried.forEach((target, side) -> drop(boss, target, slot(path.feet().getLast(), forward, side)));
				BossBody.endAct(boss, CHARGE);
				if (lands) {
					land(boss);
				}
				if (chain && path.pillar() == null) {
					BossInput.again(boss, CHARGE, CHAIN_TICKS);
				}
				return true;
			}
			if (BossGuard.halted(boss)) {
				push(boss, Vec3.ZERO);
				carried.keySet().forEach(target -> target.removeEffect(Stun.EFFECT));
				return true;
			}
			if (tick[0] % RUN_STEP == 0) {
				sound(boss, boss.position(), ModSounds.SKILL_GIANT_CHARGE_STEP);
			}
			Vec3 from = tick[0] == 0 ? line.at() : path.feet().get(tick[0] - 1);
			Vec3 to = path.feet().get(tick[0]++);
			double done = horizontal(line.at(), from);
			double step = horizontal(from, to);
			double left = line.length() - done;
			breakPlaced(boss, new Telegraph(Telegraph.Shape.LINE, from, line.yaw(), (float) Math.min(left, step + BREAK_AHEAD), CHARGE_WIDTH, 0,
					Telegraph.Kind.DAMAGE));
			smash(boss, new Telegraph(Telegraph.Shape.LINE, from, line.yaw(), (float) Math.min(left, step + BREAK_AHEAD), CHARGE_WIDTH, 0,
					Telegraph.Kind.DAMAGE));
			// 몸 앞쪽까지 맞지만 예고한 범위를 넘지는 않는다
			boolean struck = false;
			Set<LivingEntity> held = Set.copyOf(carried.keySet());
			for (LivingEntity target : Telegraphs.targets(boss, new Telegraph(Telegraph.Shape.LINE, from, line.yaw(),
					(float) Math.min(left, step + 1), CHARGE_WIDTH, 0, Telegraph.Kind.DAMAGE))) {
				if (hit.add(target) && melee(boss, target, CHARGE, 12)) {
					struck = true;
					if (target.isAlive()) {
						target.stopRiding();
						// 끝난 뒤의 내려찍기까지 피할 수 없게
						Stun.apply(target, path.feet().size() - tick[0] + SETTLE_TICKS + 2 + (lands ? LANDING_TICKS + 4 : 0), boss);
						Vec3 aside = target.position().subtract(to);
						carried.put(target, Math.clamp(aside.x * -forward.z + aside.z * forward.x, -CARRY_SIDE, CARRY_SIDE));
					}
				}
			}
			carried.keySet().removeIf(target -> !target.isAlive() || target.isRemoved() || target.level() != level);
			carried.forEach((target, side) -> carry(target, slot(from, forward, side), slot(to, forward, side), held.contains(target)));
			if (struck) {
				sound(boss, to, ModSounds.SKILL_GIANT_CHARGE_HIT);
			}
			push(boss, forward.scale(step).add(drift));
			dust(level, to, 1);
			if (tick[0] == path.feet().size() && path.pillar() != null) {
				crash(boss, to.add(forward.scale(2)), path.pillar());
			}
			return false;
		});
	}

	private static Vec3 slot(Vec3 feet, Vec3 forward, double side) {
		return feet.add(forward.scale(CARRY_AHEAD)).add(-forward.z * side, CARRY_UP, forward.x * side);
	}

	/** 끌려가는 대상을 다음 자리로. 플레이어는 자기 클라이언트가 움직이므로 보스처럼 속도로 보내고 끝에서 자리를 맞춘다 */
	private static void carry(LivingEntity target, Vec3 slot, Vec3 next, boolean held) {
		if (target instanceof ServerPlayer player) {
			FallGuard.protect(player);
			// 처음에는 지금 있는 곳에서, 그 뒤로는 한 걸음씩
			player.connection.send(new ClientboundSetEntityMotionPacket(player.getId(), next.subtract(held ? slot : player.position())));
		} else {
			target.setPos(next);
			target.setDeltaMovement(Vec3.ZERO);
			target.resetFallDistance();
			target.needsSync = true;
		}
	}

	/** 돌진이 끝났다: 매달려 있던 자리의 바닥에 내려놓는다. 벽 속이면 보스 발밑에 */
	private static void drop(ServerPlayer boss, LivingEntity target, Vec3 at) {
		Vec3 floor = new Vec3(at.x, ground(boss.level(), at.x, at.y - CARRY_UP, at.z), at.z);
		Vec3 to = boss.level().noCollision(target, target.getBoundingBox().move(floor.subtract(target.position()))) ? floor : boss.position();
		if (target instanceof ServerPlayer player) {
			player.teleportTo(player.level(), to.x, to.y, to.z, Set.of(), player.getYRot(), player.getXRot(), true);
			player.setDeltaMovement(Vec3.ZERO);
			player.resetFallDistance();
		} else {
			target.setPos(to);
		}
	}

	/** 범위에 닿은 쓰러진 토막을 부순다. 기둥은 돌진으로 부딪혔을 때만 무너진다({@link #crash}) */
	private static void smash(ServerPlayer boss, Telegraph shape) {
		for (Vec3 at : Arena.demolish(boss.level(), shape, false)) {
			sound(boss, at, ModSounds.SKILL_GIANT_WALL_BREAK);
			dust(boss.level(), at, 2.5);
		}
	}

	private static void land(ServerPlayer boss) {
		Telegraph circle = new Telegraph(Telegraph.Shape.CIRCLE, boss.position(), 0, LANDING_RADIUS, 0, LANDING_TICKS, Telegraph.Kind.DAMAGE);
		BossBody.act(boss, LANDING, LANDING_TICKS, REST);
		Telegraphs.cast(boss, circle, targets -> {
			breakPlaced(boss, circle);
			targets.forEach(target -> melee(boss, target, CHARGE, 8));
			slamSound(boss, circle.at());
			SkillFx.spawn(boss.level(), circle.at(), "shockwave", LANDING_RADIUS, 24, null);
		});
	}

	/** 기둥이 깨져 튄다(무너지기 직전의 연출) */
	public static void breakPillar(ServerLevel level, Vec3 at) {
		SkillFx.spawn(level, at, "pillar_break", 6, 44, null);
		BlockPos centre = BlockPos.containing(at.x, at.y + 5, at.z);
		int id = -1000;
		for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-5, -4, -5), centre.offset(5, 5, 5))) {
			double distance = Math.sqrt(pos.distSqr(centre));
			if (distance > 5.5 || !Arena.isProtected(level, pos)) {
				continue;
			}
			level.destroyBlockProgress(id--, pos.immutable(), Math.clamp((int) (10 - distance * 1.4), 2, 9));
			if (level.getRandom().nextInt(3) == 0) {
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(pos)), pos.getX() + 0.5, pos.getY() + 0.5,
						pos.getZ() + 0.5, 12, 0.7, 0.7, 0.7, 0.3);
			}
		}
	}

	private static void crash(ServerPlayer boss, Vec3 at, Vec3 pillar) {
		armor = 0;
		broken = 0;
		BossGuard.stun(boss, PILLAR_STUN);
		sound(boss, at, ModSounds.SKILL_GIANT_CRASH);
		boss.level().sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 6, at.z, 12, 2, 3, 2, 0);
		breakPillar(boss.level(), at);
		Arena.demolish(boss.level(), new Telegraph(Telegraph.Shape.CIRCLE, pillar, 0, 1, 0, 0, Telegraph.Kind.DAMAGE), true);
		BossRaid.announce(boss.level().getServer(), net.minecraft.network.chat.Component.translatable("mayhem.raid.giant.crash"), null);
	}

	/** 플레이어는 자기 클라이언트가 움직이므로 속도를 보내고, 끝에서 서버가 계산한 자리로 맞춘다 */
	private static void push(ServerPlayer boss, Vec3 motion) {
		BossGuard.move(() -> boss.connection.send(new ClientboundSetEntityMotionPacket(boss.getId(), motion.add(0, boss.getDeltaMovement().y, 0))));
	}

	private static void settle(ServerPlayer boss, Vec3 at) {
		if (boss.position().distanceTo(at) > 1) {
			boss.teleportTo(boss.level(), at.x, at.y, at.z, Set.of(), boss.getYRot(), boss.getXRot(), true);
		}
	}

	// ---- 지각 뒤집기 ----

	private static boolean upheaval(ServerPlayer boss, Vec3 aim, int stage) {
		int ticks = 16;
		float yaw = yaw(boss, aim);
		int length = UPHEAVAL_LENGTH[stage];
		BossBody.act(boss, UPHEAVAL, ticks, length / UPHEAVAL_STEP);
		// 팔을 치켜들었다가 땅에 박는다. 소리는 갈래 수와 관계없이 한 벌만
		sound(boss, boss.position(), ModSounds.SKILL_GIANT_UPHEAVAL_CAST);
		windUp(boss, boss.position(), ModSounds.SKILL_GIANT_SWING, ticks - SWING_SOUND);
		// 갈래가 겹치는 곳에 있어도 한 번만 맞는다
		Set<LivingEntity> hit = new HashSet<>();
		List<Float> lanes = new ArrayList<>();
		for (int lane = -stage; lane <= stage; lane++) {
			lanes.add(lane * UPHEAVAL_FAN);
		}
		if (stage >= 2) {
			lanes.add(180F);
		}
		for (float lane : lanes) {
			boolean middle = lane == 0;
			Telegraph line = new Telegraph(Telegraph.Shape.LINE, boss.position(), yaw + lane, length, UPHEAVAL_WIDTH, ticks, Telegraph.Kind.DAMAGE);
			Telegraphs.cast(boss, line, targets -> erupt(boss, line, new ArrayList<>(targets), hit, middle));
		}
		return true;
	}

	/** 앞에서부터 차례로 솟는다. 다 찼을 때 안에 있던 대상 중, 차례가 왔을 때도 안에 있는 대상만 맞는다. */
	private static void erupt(ServerPlayer boss, Telegraph line, List<LivingEntity> targets, Set<LivingEntity> hit, boolean loud) {
		Map<BlockPos, BlockState> raised = new LinkedHashMap<>();
		int[] row = new int[1];
		if (loud) {
			sound(boss, line.at(), ModSounds.SKILL_GIANT_UPHEAVAL_HIT);
		}
		BossSkills.start(boss, false, () -> {
			double from = row[0] / (double) line.length();
			row[0] += UPHEAVAL_STEP;
			double to = row[0] / (double) line.length();
			boolean last = row[0] >= line.length();
			targets.removeIf(target -> {
				if (!last && line.progress(target.getX(), target.getZ()) >= to) {
					return false;
				}
				if (target.isAlive() && !hit.contains(target) && Telegraphs.targets(boss, line).contains(target)
						&& melee(boss, target, UPHEAVAL, 10)) {
					hit.add(target);
					launch(target);
				}
				return true;
			});
			raise(boss, line, from, to, raised);
			if (loud && row[0] % UPHEAVAL_SOUND == 0) {
				Vec3 at = line.at().add(Vec3.directionFromRotation(0, line.yaw()).scale(to * line.length()));
				sound(boss, at, ModSounds.SKILL_GIANT_UPHEAVAL);
				sound(boss, at, ModSounds.SKILL_GIANT_GRAVEL);
			}
			if (last) {
				BossSkills.after(WALL_TICKS, () -> lower(boss.level(), raised));
			}
			return last;
		});
	}

	private static void launch(LivingEntity target) {
		Vec3 motion = target.getDeltaMovement();
		target.setDeltaMovement(motion.x, LAUNCH, motion.z);
		target.needsSync = true;
		if (target instanceof ServerPlayer player) {
			player.connection.send(new ClientboundSetEntityMotionPacket(player));
		}
	}

	private static void raise(ServerPlayer boss, Telegraph line, double from, double to, Map<BlockPos, BlockState> raised) {
		ServerLevel level = boss.level();
		Telegraph middle = new Telegraph(line.shape(), line.at(), line.yaw(), line.length(), 1.2F, 0, line.kind());
		for (BlockPos column : columns(line)) {
			double x = column.getX() + 0.5;
			double z = column.getZ() + 0.5;
			double progress = line.progress(x, z);
			if (progress < from || progress >= to || Math.hypot(x - boss.getX(), z - boss.getZ()) < 3) {
				continue;
			}
			BlockPos base = BlockPos.containing(x, ground(level, x, line.at().y, z) + 0.01, z);
			int height = middle.progress(x, z) >= 0 ? 3 : 1 + level.getRandom().nextInt(2);
			if (!level.getEntitiesOfClass(LivingEntity.class, new AABB(base).expandTowards(0, height, 0), e -> !e.isSpectator()).isEmpty()) {
				continue;
			}
			for (int i = 0; i < height; i++) {
				BlockPos pos = base.above(i);
				BlockState before = level.getBlockState(pos);
				if (!before.canBeReplaced() || Arena.isProtected(level, pos)) {
					break;
				}
				raised.put(pos, before);
				WALLS.put(pos, before);
				level.setBlock(pos, WALL, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, WALL), x, base.getY() + 1, z, 8, 0.4, 0.8, 0.4, 0.1);
		}
	}

	/** 아직 남아 있는 돌만 원래 블록으로 */
	private static void lower(ServerLevel level, Map<BlockPos, BlockState> raised) {
		raised.forEach((pos, before) -> {
			if (WALLS.remove(pos) != null && level.getBlockState(pos) == WALL) {
				level.setBlock(pos, before, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		});
	}

	// ---- 낙석 투척 ----

	private static boolean boulder(ServerPlayer boss, Vec3 aim, int stage) {
		Vec3 to = BossInput.within(boss, aim, 26);
		sound(boss, boss.position(), ModSounds.SKILL_GIANT_THROW);
		List<Vec3> spots = new ArrayList<>(List.of(to));
		// 2페이즈: 좌우로 둘, 3페이즈: 앞뒤로 둘 더
		float yaw = yaw(boss, to);
		for (int i = 0; i < 2 * stage; i++) {
			Vec3 side = Vec3.directionFromRotation(0, yaw + new int[] {90, -90, 0, 180}[i]);
			spots.add(to.add(side.scale(ROCKFALL_GAP)));
		}
		// 토벌자가 많으면 커서에서 먼 토벌자의 발밑에도. 다른 바위와 범위가 겹치는 사람은 건너뛴다
		int limit = spots.size() + BossBody.extraTargets();
		RaidTeams.hunters(boss.level().getServer()).stream()
				.filter(hunter -> hunter.level() == boss.level() && hunter.isAlive() && !hunter.isSpectator())
				.map(ServerPlayer::position).sorted(Comparator.comparingDouble((Vec3 at) -> horizontal(at, to)).reversed())
				.forEach(at -> {
					if (spots.size() < limit && spots.stream().allMatch(spot -> horizontal(at, spot) >= 2 * BOULDER_RADIUS)) {
						spots.add(at);
					}
				});
		// 던지는 동작이 끝나면 바위가 떨어지기 전에도 움직이고 공격할 수 있다
		BossBody.act(boss, BOULDER, BOULDER_TICKS, -BOULDER_FREE);
		for (int i = 0; i < spots.size(); i++) {
			// 3페이즈: 던진 바위가 떨어지는 순간, 살아 있는 토벌자마다 그 자리에 하나씩 더
			drop(boss, spots.get(i), BOULDER_TICKS + i * ROCKFALL_DELAY, i == 0, new HashSet<>(), i == 0 && stage >= 2 ? () -> aftershock(boss) : () -> {
			});
		}
		return true;
	}

	/** 모여 있어 범위가 겹쳐도 한 사람은 한 번만 맞는다 */
	private static void aftershock(ServerPlayer boss) {
		Set<LivingEntity> hit = new HashSet<>();
		for (ServerPlayer hunter : RaidTeams.hunters(boss.level().getServer())) {
			if (hunter.level() == boss.level() && hunter.isAlive() && !hunter.isSpectator()) {
				drop(boss, hunter.position(), AFTERSHOCK_TICKS, false, hit, () -> {
				});
			}
		}
	}

	/** thrown = 보스가 던진 바위. 아니면 하늘에서 떨어진다. hit = 이미 맞아 다시 맞지 않는 대상(같이 떨어지는 바위끼리 나눠 쓴다) */
	private static void drop(ServerPlayer boss, Vec3 to, int ticks, boolean thrown, Set<LivingEntity> hit, Runnable landed) {
		Vec3 at = new Vec3(to.x, ground(boss.level(), to.x, to.y, to.z), to.z);
		SkillFx rock = SkillFx.spawn(boss.level(), at, "giant_boulder", BOULDER_RADIUS, ticks, thrown ? boss : null);
		BossSkills.start(boss, false, () -> {
			if (BossGuard.halted(boss)) {
				rock.discard();
			}
			return rock.isRemoved();
		});
		Telegraphs.release(boss, new Telegraph(Telegraph.Shape.CIRCLE, at, 0, BOULDER_RADIUS, 0, ticks, Telegraph.Kind.DAMAGE), targets -> {
			targets.stream().filter(hit::add).forEach(target -> hurt(boss, target, BOULDER, 16, boss.damageSources().thrown(boss, boss)));
			SkillFx.spawn(boss.level(), at, "shockwave", BOULDER_RADIUS, 34, null);
			dust(boss.level(), at, 2.5);
			sound(boss, at, ModSounds.SKILL_GIANT_BOULDER);
			landed.run();
		});
	}

	// ---- 거인의 도약(점프 스킬) ----

	/** 커서 쪽으로 높이 뛰어올랐다가 내려찍는다. 쓰러진 토막 위로 내리면 부수고, 기둥·절벽·진지는 넘지 못해 그 앞에 내린다 */
	private static boolean leap(ServerPlayer boss, Vec3 aim, int stage) {
		ServerLevel level = boss.level();
		Vec3 from = boss.position();
		Vec3 to = BossInput.within(boss, aim, LEAP_RANGE);
		Vec3 land = path(boss, new Telegraph(Telegraph.Shape.LINE, from, yaw(boss, to), (float) horizontal(from, to), CHARGE_WIDTH, 0,
				Telegraph.Kind.DAMAGE), false).feet().getLast();
		BossBody.act(boss, LEAP, LEAP_TICKS, REST + stage * LEAP_WAVE_TICKS);
		Telegraphs.cast(boss, new Telegraph(Telegraph.Shape.CIRCLE, land, 0, LEAP_CENTRE, 0, LEAP_TICKS, Telegraph.Kind.SPECIAL), targets -> {
			for (LivingEntity target : targets) {
				if (melee(boss, target, LEAP, LEAP_DAMAGE)) {
					Stun.apply(target, LEAP_STUN, boss);
				}
			}
			slamSound(boss, land);
			dust(level, land, 3);
		});
		// 1페이즈 한 겹, 페이즈마다 한 겹씩 더 바깥으로. 따라 나가며 맞으면 겹마다 다친다
		for (int i = 0; i <= stage; i++) {
			float inner = LEAP_CENTRE + i * LEAP_WAVE;
			Telegraph wave = new Telegraph(Telegraph.Shape.RING, land, 0, inner + LEAP_WAVE, inner, LEAP_TICKS + i * LEAP_WAVE_TICKS,
					Telegraph.Kind.DAMAGE);
			Telegraphs.cast(boss, wave, targets -> {
				breakPlaced(boss, new Telegraph(Telegraph.Shape.CIRCLE, land, 0, wave.length(), 0, 0, Telegraph.Kind.DAMAGE));
				for (LivingEntity target : targets) {
					if (melee(boss, target, LEAP, LEAP_DAMAGE / 2)) {
						BossGuard.push(target, land, 0.6, 0.3);
					}
				}
				SkillFx.spawn(level, land, "shockwave", wave.length(), 30, null);
			});
		}
		int[] tick = new int[1];
		BossSkills.start(boss, true, () -> {
			if (BossGuard.halted(boss)) {
				push(boss, Vec3.ZERO);
				return true;
			}
			int air = ++tick[0] - LEAP_CROUCH;
			if (air <= 0) {
				return false;
			}
			if (tick[0] > LEAP_TICKS) {
				push(boss, Vec3.ZERO);
				if (tick[0] <= LEAP_TICKS + SETTLE_TICKS) {
					return false;
				}
				settle(boss, land);
				return true;
			}
			if (air == 1) {
				sound(boss, from, ModSounds.SKILL_GIANT_LEAP);
				dust(level, from, 2.5);
			}
			if (air == LEAP_RISE + LEAP_HANG) {
				breakPlaced(boss, new Telegraph(Telegraph.Shape.CIRCLE, land, 0, LEAP_BODY, 0, 0, Telegraph.Kind.DAMAGE));
				smash(boss, new Telegraph(Telegraph.Shape.CIRCLE, land, 0, LEAP_CENTRE, 0, 0, Telegraph.Kind.DAMAGE));
			}
			Vec3 step = leapAt(from, land, air).subtract(leapAt(from, land, air - 1));
			BossGuard.move(() -> boss.connection.send(new ClientboundSetEntityMotionPacket(boss.getId(), step)));
			return false;
		});
		return true;
	}

	/** 뛰어오른 지 tick 뒤의 발 위치 */
	private static Vec3 leapAt(Vec3 from, Vec3 land, int tick) {
		float along = Math.clamp((tick - LEAP_CLEAR) / (float) (LEAP_RISE + LEAP_HANG - LEAP_CLEAR), 0F, 1F);
		double rise = 1 - Math.min(1, tick / (double) LEAP_RISE);
		double fall = Math.max(0, tick - LEAP_RISE - LEAP_HANG) / (double) LEAP_FALL;
		return from.lerp(land, along * along * (3 - 2 * along)).add(0, LEAP_HEIGHT * (1 - rise * rise - fall * fall), 0);
	}

	// ---- 피해 ----

	/** 근접 판정(방패로 막힌다) */
	public static boolean melee(ServerPlayer boss, LivingEntity target, String skill, float amount) {
		return hurt(boss, target, skill, amount, boss.damageSources().playerAttack(boss));
	}

	private static boolean hurt(ServerPlayer boss, LivingEntity target, String skill, float amount, DamageSource source) {
		float scale = RaidState.get(boss.level().getServer()).settings().damagePercent() / 100F;
		boolean dealt = AugmentDamage.dealAs(skill, boss, target, source, amount * scale, false);
		if (dealt && target.isAlive()) {
			target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, HIT_SLOW), boss);
		}
		return dealt;
	}

	// ---- 바위 갑옷 ----

	public static int armor() {
		return armor;
	}

	/** 다음 겹까지 부순 블록 수 */
	public static int broken() {
		return broken;
	}

	/** 놓은 블록을 부순 만큼 갑옷을 쌓는다. 가득 차면 더 세지 않는다. */
	public static void broke(ServerPlayer boss, int blocks) {
		broken += blocks;
		int layers = Math.min(MAX_ARMOR - armor, broken / BLOCKS_PER_ARMOR);
		armor += layers;
		broken = armor >= MAX_ARMOR ? 0 : broken - layers * BLOCKS_PER_ARMOR;
		if (layers > 0) {
			sound(boss, boss.position(), ModSounds.SKILL_GIANT_ARMOR);
		}
	}

	/** 한 겹이 피해 한 번을 절반으로 줄인다(방어력까지 계산한 피해) */
	public static float absorb(ServerPlayer boss, float amount) {
		if (armor <= 0 || amount < ARMOR_MIN_DAMAGE) {
			return amount;
		}
		armor--;
		boss.level().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, WALL), boss.getX(), boss.getY() + 6, boss.getZ(), 60, 2, 3, 2, 0.1);
		sound(boss, boss.position(), ModSounds.SKILL_GIANT_ARMOR_BREAK);
		return amount * ARMOR_SCALE;
	}

	/** 범위 안의 놓은 블록을 부순다. 맵 블록은 그대로, 자기가 솟게 한 돌은 부수되 세지 않는다. */
	private static void breakPlaced(ServerPlayer boss, Telegraph shape) {
		ServerLevel level = boss.level();
		int count = 0;
		Vec3 wall = null;
		int feet = Mth.floor(shape.at().y + 0.01);
		for (BlockPos column : columns(shape)) {
			for (int i = -(int) Telegraph.BELOW; i <= BREAK_HEIGHT; i++) {
				BlockPos pos = column.atY(feet + i);
				BlockState state = level.getBlockState(pos);
				if (state.isAir() || Arena.isProtected(level, pos) || state.getDestroySpeed(level, pos) < 0
						|| state.getCollisionShape(level, pos).max(Direction.Axis.Y) <= 0.1) {
					continue;
				}
				boolean own = state == WALL && WALLS.containsKey(pos);
				if (level.destroyBlock(pos, false, boss) && !own) {
					count++;
					wall = Vec3.atCenterOf(pos);
				}
			}
		}
		if (count > 0) {
			if (BossInput.now() >= nextWallSound) {
				nextWallSound = BossInput.now() + WALL_SOUND_GAP;
				sound(boss, wall, ModSounds.SKILL_GIANT_WALL_BREAK);
			}
			broke(boss, count);
		}
	}

	// ---- 공용 ----

	/** 범위에 가운데가 들어가는 기둥들(y는 의미 없음) */
	private static List<BlockPos> columns(Telegraph shape) {
		List<BlockPos> columns = new ArrayList<>();
		int reach = Mth.ceil(shape.reach());
		BlockPos at = BlockPos.containing(shape.at());
		for (int x = -reach; x <= reach; x++) {
			for (int z = -reach; z <= reach; z++) {
				BlockPos column = at.offset(x, 0, z);
				if (shape.progress(column.getX() + 0.5, column.getZ() + 0.5) >= 0) {
					columns.add(column);
				}
			}
		}
		return columns;
	}

	/** y 근처(위 2칸 ~ 아래 4칸)에서 디딜 맵 바닥의 높이. 없으면 y 그대로 */
	private static double ground(ServerLevel level, double x, double y, double z) {
		return ground(x, y, z, pos -> Arena.isProtected(level, pos), level);
	}

	private static double ground(double x, double y, double z, Predicate<BlockPos> solid, ServerLevel level) {
		for (int i = 2; i >= -4; i--) {
			BlockPos pos = BlockPos.containing(x, y + i + 0.01, z);
			if (solid.test(pos) && !solid.test(pos.above())) {
				return pos.getY() + level.getBlockState(pos).getCollisionShape(level, pos).max(Direction.Axis.Y);
			}
		}
		return y;
	}

	private static double horizontal(Vec3 a, Vec3 b) {
		return Math.hypot(a.x - b.x, a.z - b.z);
	}

	/** 보스에서 조준 지점 쪽. 발밑이면 보고 있는 방향 */
	static float yaw(ServerPlayer boss, Vec3 aim) {
		double dx = aim.x - boss.getX();
		double dz = aim.z - boss.getZ();
		return dx * dx + dz * dz < 0.01 ? boss.getYRot() : (float) Math.toDegrees(Math.atan2(-dx, dz));
	}

	/** 음원의 타격 시점이 게임 시간에 맞춰져 있으므로 음높이(재생 속도)를 바꾸지 않는다 */
	private static void sound(ServerPlayer boss, Vec3 at, Holder<SoundEvent> sound) {
		boss.level().playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, LOUD, 1F);
	}

	/** 내려찍는 소리: 전용 음원에 바닐라의 낮은 울림을 겹친다 */
	private static void slamSound(ServerPlayer boss, Vec3 at) {
		sound(boss, at, ModSounds.SKILL_GIANT_SLAM);
		sound(boss, at, ModSounds.SKILL_GIANT_SLAM_LOW);
	}

	/** 준비음을 wait tick 뒤에. 그 전에 끊기면 내지 않는다 */
	private static void windUp(ServerPlayer boss, Vec3 at, Holder<SoundEvent> sound, int wait) {
		if (wait <= 0) {
			sound(boss, at, sound);
			return;
		}
		int[] left = {wait};
		BossSkills.start(boss, false, () -> {
			if (BossGuard.halted(boss)) {
				return true;
			}
			if (--left[0] > 0) {
				return false;
			}
			sound(boss, at, sound);
			return true;
		});
	}

	private static void dust(ServerLevel level, Vec3 at, double spread) {
		BlockState below = level.getBlockState(BlockPos.containing(at.x, at.y - 0.5, at.z));
		if (!below.isAir()) {
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, below), at.x, at.y + 0.2, at.z, 25, spread, 0.2, spread, 0.15);
		}
	}
}
