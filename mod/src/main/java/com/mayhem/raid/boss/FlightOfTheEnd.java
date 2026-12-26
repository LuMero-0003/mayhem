package com.mayhem.raid.boss;

import com.mayhem.fx.SkillFx;
import com.mayhem.raid.Arena;
import com.mayhem.raid.BossBody;
import com.mayhem.raid.BossFlight;
import com.mayhem.raid.BossInput;
import com.mayhem.raid.BossRaid;
import com.mayhem.raid.BossSkills;
import com.mayhem.raid.BreathPatches;
import com.mayhem.raid.RaidState;
import com.mayhem.raid.RaidTeams;
import com.mayhem.raid.Telegraph;
import com.mayhem.raid.Telegraphs;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 종말의 비행: 솟구치며 폭풍으로 놓은 블록을 모두 지우고, 무작위 방향에서 날아와 맵 끝에서 끝까지 세 번 브레스를 쏘며 지나간 뒤 커서에 내려온다.
 * 2페이즈에는 나란히 두 줄로 쏘고 마지막에 급강하한다. 몸은 서버가 매 tick 옮긴다. 수치는 모두 임시.
 */
final class FlightOfTheEnd {
	/** 솟구치는 동안. 그 가운데 RISE 뒤에는 보이지 않는다 */
	private static final int TAKEOFF = 20;
	private static final int RISE = 10;
	private static final int PASSES = 3;
	private static final int WARN = 26;
	private static final int SWEEP = 16;
	private static final int PASS = WARN + SWEEP + 8;
	private static final int LAND = 10;
	private static final int DIVE = 24;
	private static final float DIVE_RADIUS = 6;
	private static final float DIVE_DAMAGE = 14;
	private static final float DAMAGE = 12;
	/** 띠의 폭과, 가운데 줄에서 옆으로 떨어진 거리(페이즈마다) */
	private static final float[] WIDTH = {9.1F, 6.5F};
	private static final double[][] LANES = {{0}, {-5.85, 5.85}};
	/** 지나갈 때의 높이와, 보이지 않는 동안 머무는 높이 */
	private static final double HEIGHT = 9;
	private static final double AWAY = 20;
	/** 내려올 때 나타나는 높이 */
	private static final double DROP = 14;
	/** 커서가 아무 데나 가리켜도 방향만 쓴다 */
	private static final double ANYWHERE = 1000;

	/** 테스트가 정한 방향 */
	static @Nullable Float testHeading;

	private final ServerPlayer boss;
	private final int stage;
	private final Vec3 focus;
	private final Vec3 from;
	private final double stormReach;
	private final Set<UUID> chosen = new HashSet<>();
	private final Set<LivingEntity> caught = new HashSet<>();
	private final Set<LivingEntity> hit = new HashSet<>();
	private List<Telegraph> lanes = List.of();
	private Vec3 middle = Vec3.ZERO;
	private Vec3 to = Vec3.ZERO;
	private int tick;

	private FlightOfTheEnd(ServerPlayer boss, int stage, Vec3 focus) {
		this.boss = boss;
		this.stage = stage;
		this.focus = focus;
		this.from = boss.position();
		this.stormReach = Math.hypot(from.x - focus.x, from.z - focus.z) + BossRaid.edge(boss.level().getServer()) + 4;
	}

	static boolean cast(ServerPlayer boss, Vec3 aim, int stage) {
		Vec3 focus = BossRaid.centre(boss.level().getServer());
		if (focus == null) {
			return false;
		}
		BossBody.act(boss, EnderDragon.FLIGHT, RISE, TAKEOFF - RISE);
		Vec3 from = boss.position();
		show(boss, focus, new BossFlight.Path(from, from.add(0, AWAY, 0), boss.getYRot(), RISE));
		EnderDragon.sound(boss, "takeoff");
		BossSkills.start(boss, true, new FlightOfTheEnd(boss, stage, focus)::step);
		return true;
	}

	/** 도중에 판이 끝났다: 바로 바닥에 내려놓는다 */
	static void stop(ServerPlayer boss) {
		BossFlight flight = boss.getAttached(BossFlight.STATE);
		if (flight != null) {
			EnderDragon.place(boss, ground(boss, flight.focus(), flight.focus()));
			boss.removeAttached(BossFlight.STATE);
			BreathPatches.release();
		}
	}

	/** aim에서 가장 가까운 빈 바닥. 없으면 가운데 */
	private static Vec3 ground(ServerPlayer boss, Vec3 aim, Vec3 focus) {
		Vec3 at = EnderDragon.landing(boss, new Vec3(aim.x, focus.y, aim.z));
		return at.equals(boss.position()) ? focus : at;
	}

	private boolean step() {
		int t = tick++;
		if (t < TAKEOFF) {
			storm(t);
			if (t < RISE) {
				EnderDragon.place(boss, from.add(0, AWAY * (t + 1) / RISE, 0));
			} else if (t == RISE) {
				hide();
			}
			return false;
		}
		int flown = t - TAKEOFF;
		if (flown < PASSES * PASS) {
			pass(flown % PASS);
			return false;
		}
		int descent = flown - PASSES * PASS;
		int length = stage == 0 ? LAND : DIVE;
		if (descent == 0) {
			to = ground(boss, aim(), focus);
			BossBody.act(boss, DragonRig.LAND, length);
			if (stage > 0) {
				DragonSounds.play(boss.level(), to, "dive");
				Telegraphs.release(boss, new Telegraph(Telegraph.Shape.CIRCLE, to, 0, DIVE_RADIUS, 0, DIVE, Telegraph.Kind.DAMAGE),
						targets -> targets.forEach(target -> EnderDragon.strike(boss, target, EnderDragon.FLIGHT, DIVE_DAMAGE)));
			}
		}
		// 예고가 다 차는 tick에 닿는다
		int left = (stage == 0 ? LAND - 1 : DIVE) - descent;
		if (left < LAND) {
			Vec3 at = to.add(0, DROP * left / LAND, 0);
			if (BossFlight.hidden(boss)) {
				show(boss, focus, new BossFlight.Path(at, to, boss.getYRot(), Math.max(1, left)));
			}
			EnderDragon.place(boss, at);
		}
		if (left > 0) {
			return false;
		}
		// 그사이 막혔을 수 있다
		EnderDragon.place(boss, EnderDragon.landing(boss, to));
		boss.removeAttached(BossFlight.STATE);
		BreathPatches.release();
		EnderDragon.sound(boss, stage == 0 ? "land" : "dive_hit");
		if (stage > 0) {
			SkillFx.spawn(boss.level(), to, "shockwave", DIVE_RADIUS, 24, null);
		}
		return true;
	}

	private Vec3 aim() {
		return BossInput.aim(boss, ANYWHERE);
	}

	private void hide() {
		boss.setAttached(BossFlight.STATE, new BossFlight(focus, true));
		EnderDragon.place(boss, focus.add(0, AWAY, 0));
	}

	private static void show(ServerPlayer boss, Vec3 focus, BossFlight.Path path) {
		boss.setAttached(BossFlight.STATE, new BossFlight(focus, false, path));
	}

	/** 시전한 자리에서 바깥으로 퍼지는 고리 하나. 보이는 고리와 지우는 고리가 같다 */
	private void storm(int t) {
		double inner = stormReach * t / TAKEOFF;
		double outer = stormReach * (t + 1) / TAKEOFF;
		Arena.sweep(RaidState.get(boss.level().getServer()).slot(), from, inner, outer);
		double edge = BossRaid.edge(boss.level().getServer());
		int points = (int) Math.min(120, 12 + outer * 2);
		for (int i = 0; i < points; i++) {
			double angle = 2 * Math.PI * (i + (t % 2) / 2.0) / points;
			Vec3 at = from.add(Math.cos(angle) * outer, 0, Math.sin(angle) * outer);
			if (Math.hypot(at.x - focus.x, at.z - focus.z) <= edge) {
				boss.level().sendParticles(ParticleTypes.CLOUD, true, false, at.x, focus.y + 0.6, at.z, 0, Math.cos(angle), 0.15, Math.sin(angle), 0.9);
			}
		}
	}

	private void pass(int p) {
		if (p == 0) {
			aimLanes();
		} else if (p >= WARN && p < WARN + SWEEP) {
			sweep(p - WARN);
		} else if (p == WARN + SWEEP) {
			lanes.forEach(lane -> BreathPatches.hold(boss, lane));
			hide();
		}
	}

	private void aimLanes() {
		caught.clear();
		hit.clear();
		Vec3 victim = victim();
		float yaw = testHeading != null ? testHeading : boss.getRandom().nextFloat() * 360 - 180;
		Vec3 forward = Vec3.directionFromRotation(0, yaw);
		Vec3 aside = new Vec3(-forward.z, 0, forward.x);
		// 맵 끝에서 끝까지
		double edge = BossRaid.edge(boss.level().getServer());
		Vec3 off = victim.subtract(focus).multiply(1, 0, 1);
		double along = off.dot(forward);
		double half = Math.sqrt(Math.max(1, edge * edge - off.lengthSqr() + along * along));
		middle = new Vec3(victim.x, focus.y, victim.z).add(forward.scale(-along - half));
		BossBody.act(boss, DragonRig.FLY, PASS);
		lanes = new ArrayList<>();
		for (double side : LANES[stage]) {
			Telegraph lane = new Telegraph(Telegraph.Shape.LINE, middle.add(aside.scale(side)), yaw, (float) (half * 2), WIDTH[stage], WARN,
					Telegraph.Kind.DAMAGE).covered(Telegraph.Cover.SHADOW);
			lanes.add(lane);
			Telegraphs.release(boss, lane, caught::addAll);
		}
	}

	/** 아직 고르지 않은 토벌자 가운데 한 명이 있는 곳. 싸울 수 있는 사람이 없으면 가운데 */
	private Vec3 victim() {
		MinecraftServer server = boss.level().getServer();
		List<ServerPlayer> alive = RaidTeams.hunters(server).stream()
				.filter(hunter -> hunter.level() == boss.level() && hunter.isAlive() && !hunter.isSpectator()).toList();
		List<ServerPlayer> fresh = alive.stream().filter(hunter -> !chosen.contains(hunter.getUUID())).toList();
		if (alive.isEmpty()) {
			return focus;
		}
		ServerPlayer victim = Util.getRandom(fresh.isEmpty() ? alive : fresh, boss.level().getRandom());
		chosen.add(victim.getUUID());
		return victim.position();
	}

	/** 예고가 찼을 때 안에 있었고 지금 브레스가 지나가는 자리에도 있으면 맞는다 */
	private void sweep(int i) {
		if (i == 0) {
			// 사라지는 신호가 늦게 닿아도 멈춰 보이지 않게 조금 더 간다
			Telegraph lane = lanes.getFirst();
			Vec3 pace = Vec3.directionFromRotation(0, lane.yaw()).scale(lane.length() / SWEEP);
			Vec3 start = middle.add(0, HEIGHT, 0);
			show(boss, focus, new BossFlight.Path(start, start.add(pace.scale(SWEEP + 2)), lane.yaw(), SWEEP + 2));
			EnderDragon.sound(boss, "flyby");
		}
		for (Telegraph lane : lanes) {
			Vec3 forward = Vec3.directionFromRotation(0, lane.yaw());
			double pace = lane.length() / SWEEP;
			Vec3 at = lane.at().add(forward.scale(pace * i));
			Telegraph part = new Telegraph(Telegraph.Shape.LINE, at, lane.yaw(), (float) Math.min(lane.length() - pace * i, pace + 1), lane.width(), 0,
					Telegraph.Kind.DAMAGE).covered(Telegraph.Cover.SHADOW);
			for (LivingEntity target : Telegraphs.targets(boss, part)) {
				if (caught.contains(target) && hit.add(target)) {
					EnderDragon.hurt(boss, target, EnderDragon.FLIGHT, DAMAGE, boss.damageSources().thrown(boss, boss));
				}
			}
			for (double d = 0; d < pace; d += 1.5) {
				Vec3 flame = at.add(forward.scale(d));
				boss.level().sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1F), true, false, flame.x, flame.y + 0.8, flame.z,
						6, lane.width() / 4, 0.4, lane.width() / 4, 0.03);
			}
		}
		if (!lanes.isEmpty()) {
			Telegraph lane = lanes.getFirst();
			Vec3 at = middle.add(Vec3.directionFromRotation(0, lane.yaw()).scale(lane.length() * (i + 0.5) / SWEEP));
			EnderDragon.place(boss, at.add(0, HEIGHT, 0), lane.yaw());
		}
	}
}
