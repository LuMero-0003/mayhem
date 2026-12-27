package com.mayhem.raid.boss;

import com.mayhem.ServerMemory;
import com.mayhem.raid.Arena;
import com.mayhem.raid.BossBody;
import com.mayhem.raid.BossFlight;
import com.mayhem.raid.BossGuard;
import com.mayhem.raid.BossRaid;
import com.mayhem.raid.FixedDamage;
import com.mayhem.raid.RaidCutscenes;
import com.mayhem.raid.RaidPhase;
import com.mayhem.raid.RaidState;
import com.mayhem.raid.RaidTeams;
import com.mayhem.raid.Telegraph;
import com.mayhem.raid.Telegraphs;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 전장의 엔드 수정({@link DragonCrystal}) 전체. 부수기 전까지 남아 보스를 회복시키고, 토벌대가 스킬로 떨어뜨린 것을 모두 깨면 보스가 추락한다.
 * 처음부터 기둥마다 하나씩 박혀 있는 수정은 하나만 깨도 추락하고 광선으로 이어지지 않는다.
 * 시간은 보스전 tick으로 센다. 수치는 모두 임시.
 */
public final class EndCrystals {
	private static final int DROP_TICKS = EnderDragon.CRYSTAL_TICKS;
	private static final float DROP_RADIUS = 4;
	private static final float DROP_DAMAGE = 10;
	/** 커서에서 떨어지는 거리: 1페이즈는 양옆, 2페이즈는 둘레 */
	private static final double SIDE = 5;
	private static final double AROUND = 6;
	private static final int MAX = 6;
	/** 수정 하나당 초당 회복(최대 체력 대비)과 몇 개가 있어도 넘지 않는 한도 */
	private static final float HEAL = 0.0005F;
	private static final float HEAL_CAP = 0.0015F;
	/** 한도까지 회복시키는 개수: 가까운 것부터 이만큼이 회복 광선을 쏜다 */
	private static final int HEALERS = Math.round(HEAL_CAP / HEAL);
	/** 한 사람이 다시 한 대로 세기까지 */
	private static final int HIT_GAP = 10;
	/** 하나 깨질 때 보스가 받는 피해(최대 체력 대비)와, 모두 깨졌을 때의 추락 */
	private static final float BREAK_DAMAGE = 0.01F;
	private static final int TOPPLE_TICKS = 80;
	private static final int BEAM_DELAY = 20;
	private static final int BEAM_GAP = 10;
	private static final float BEAM_DAMAGE = 3;
	private static final float BEAM_WIDTH = 1.4F;
	/** 서로 이만큼은 떨어진다 */
	private static final double APART = 2;

	/** 오래된 것부터 */
	private static final List<DragonCrystal> CRYSTALS = ServerMemory.list();
	/** 광선에 닿은 대상 → 다음에 다칠 수 있는 tick */
	private static final Map<UUID, Integer> BURNT = ServerMemory.map();
	private static boolean toppleLater;
	/** 보스가 받을 수 없을 때(나가 있음, 하늘에 숨음, 전환 중) 깬 사람들: 받을 수 있게 되면 하나마다 피해가 들어간다 */
	private static final List<UUID> OWED = ServerMemory.list();
	private static int now;

	/** 기둥 윗면에서 떠 있는 높이: 붙어 있으면 바닥에서 쏜 것이 모두 윗면 모서리에 막힌다 */
	private static final double FLOAT = 1;

	private EndCrystals() {
	}

	/** 판이 끝났다 */
	public static void forget() {
		CRYSTALS.forEach(DragonCrystal::discard);
		CRYSTALS.clear();
		BURNT.clear();
		OWED.clear();
		toppleLater = false;
		now = 0;
	}

	/** 스킬로 떨어뜨린 수정 */
	public static List<DragonCrystal> alive() {
		return CRYSTALS.stream().filter(crystal -> !crystal.pillar).toList();
	}

	/** 기둥에 박힌 수정 */
	public static List<DragonCrystal> pillars() {
		return CRYSTALS.stream().filter(crystal -> crystal.pillar).toList();
	}

	/** 봉인될 때 기둥마다 하나씩. 결전 전에는 때려도 세지 않는다 */
	public static void plant(MinecraftServer server) {
		ServerLevel level = Arena.level(server);
		if (level == null || BossRaid.definition(server).filter(def -> def.basic().equals(EnderDragon.CLAW)).isEmpty()) {
			return;
		}
		for (Vec3 top : Arena.openPillars(RaidState.get(server).slot())) {
			add(level, top.add(0, FLOAT, 0)).pillar = true;
		}
	}

	/** 깨진 것이 아니라 없앤다 */
	static void vanish(DragonCrystal crystal) {
		CRYSTALS.remove(crystal);
		crystal.discard();
	}

	private static DragonCrystal add(ServerLevel level, Vec3 at) {
		DragonCrystal crystal = new DragonCrystal(DragonCrystal.TYPE, level);
		crystal.snapTo(at.x, at.y, at.z, 0, 0);
		level.addFreshEntity(crystal);
		CRYSTALS.add(crystal);
		return crystal;
	}

	/** 커서 둘레에 떨어질 자리를 예고하고, 다 차면 떨어뜨린다 */
	public static void drop(ServerPlayer boss, Vec3 aim, int stage) {
		float yaw = SiegeGiant.yaw(boss, aim);
		List<Vec3> spots = new ArrayList<>();
		int count = stage == 0 ? 2 : 3;
		for (int i = 0; i < count; i++) {
			float turn = stage == 0 ? i == 0 ? -90 : 90 : 120F * i;
			spots.add(spot(boss, aim.add(Vec3.directionFromRotation(0, yaw + turn).scale(stage == 0 ? SIDE : AROUND)), spots));
		}
		// 자리가 겹쳐도 한 번만 맞는다
		Set<LivingEntity> hit = new HashSet<>();
		List<DragonCrystal> fallen = new ArrayList<>();
		int[] waiting = {count};
		for (Vec3 spot : spots) {
			Telegraphs.cast(boss, new Telegraph(Telegraph.Shape.CIRCLE, spot, 0, DROP_RADIUS, 0, DROP_TICKS, Telegraph.Kind.DAMAGE), targets -> {
				targets.stream().filter(hit::add)
						.forEach(target -> EnderDragon.hurt(boss, target, EnderDragon.CRYSTAL, DROP_DAMAGE, boss.damageSources().thrown(boss, boss)));
				if (!RaidTeams.fighting(boss.level().getServer())) {
					return;
				}
				if (standing(boss.level(), spot)) {
					fallen.add(land(boss, spot));
				}
				DragonFx.spawn(boss, DragonFx.IMPACT, spot, DROP_RADIUS, 26, 0, 30);
				if (--waiting[0] == 0) {
					link(boss, fallen);
				}
			});
		}
	}

	/** to에서 가장 가까운, 다른 수정과 겹치지 않는 빈 바닥 */
	public static Vec3 spot(ServerPlayer boss, Vec3 to, List<Vec3> taken) {
		return EnderDragon.landing(boss, to, DragonCrystal.TYPE.getWidth() / 2, DragonCrystal.TYPE.getHeight(), false,
				at -> taken.stream().allMatch(other -> other.distanceTo(at) >= APART)
						&& CRYSTALS.stream().allMatch(other -> other.position().distanceTo(at) >= APART));
	}

	private static boolean standing(ServerLevel level, Vec3 at) {
		BlockPos below = BlockPos.containing(at.x, at.y - 0.5, at.z);
		return Arena.isProtected(level, below) && !Arena.isVoidFloor(level, below);
	}

	private static DragonCrystal land(ServerPlayer boss, Vec3 at) {
		List<DragonCrystal> before = alive();
		if (before.size() >= MAX) {
			// 가장 오래된 것이 새 자리로 옮겨 온다. 깨진 것이 아니다
			CRYSTALS.remove(before.getFirst());
			before.getFirst().discard();
		}
		DragonCrystal crystal = add(boss.level(), at);
		sound(crystal, "crystal_land");
		return crystal;
	}

	/** 같이 떨어진 수정끼리 고리로 잇는다. 켜지기 전까지 그 자리를 예고한다 */
	private static void link(ServerPlayer boss, List<DragonCrystal> fallen) {
		for (int i = 0; i < fallen.size() && fallen.size() > 1; i++) {
			DragonCrystal from = fallen.get(i);
			DragonCrystal to = fallen.get((i + 1) % fallen.size());
			if (fallen.size() == 2 && i == 1) {
				return;
			}
			from.next = to;
			from.linkAt = now + 1 + BEAM_DELAY;
			Telegraphs.release(boss, beam(from, to, BEAM_DELAY), targets -> { });
		}
	}

	private static Telegraph beam(DragonCrystal from, DragonCrystal to, int ticks) {
		Vec3 way = to.position().subtract(from.position());
		return new Telegraph(Telegraph.Shape.LINE, from.position(), (float) Math.toDegrees(Math.atan2(-way.x, way.z)), (float) way.horizontalDistance(),
				BEAM_WIDTH, ticks, Telegraph.Kind.DAMAGE);
	}

	/** 한 대 맞았다. @return 센 한 대인지 */
	static boolean hit(DragonCrystal crystal, ServerPlayer hitter) {
		if (!CRYSTALS.contains(crystal) || !RaidTeams.fighting(hitter.level().getServer()) || now < crystal.hitBy.getOrDefault(hitter.getUUID(), 0)) {
			return false;
		}
		crystal.hitBy.put(hitter.getUUID(), now + HIT_GAP);
		int left = crystal.hits() - 1;
		ServerLevel level = (ServerLevel) crystal.level();
		if (left > 0) {
			crystal.setHits(left);
			sound(crystal, "crystal_hit");
			level.sendParticles(ParticleTypes.END_ROD, crystal.getX(), crystal.getY() + 1.1, crystal.getZ(), 6, 0.5, 0.6, 0.5, 0.05);
			return true;
		}
		CRYSTALS.remove(crystal);
		crystal.discard();
		sound(crystal, "crystal_break");
		com.mayhem.fx.SkillFx.spawn(level, crystal.position(), DragonFx.SHATTER, 4, 22, null);
		OWED.add(hitter.getUUID());
		toppleLater |= crystal.pillar || alive().isEmpty();
		RaidTeams.boss(level.getServer()).filter(BossGuard::isBoss).ifPresent(boss -> {
			settle(boss);
			topple(boss);
		});
		return true;
	}

	private static void settle(ServerPlayer boss) {
		if (OWED.isEmpty() || BossGuard.shifting(boss) || BossFlight.hidden(boss) || RaidCutscenes.running()) {
			return;
		}
		// 깬 사람이 나가 있거나 보스가 막 돌아와 무적이면 들어갈 때까지 남겨 둔다
		for (UUID id : List.copyOf(OWED)) {
			ServerPlayer hitter = boss.level().getServer().getPlayerList().getPlayer(id);
			// 앞의 피해로 판이 끝났으면 목록이 비어 있다
			if (hitter != null && OWED.contains(id) && FixedDamage.deal(boss, boss.getMaxHealth() * BREAK_DAMAGE, hitter, EnderDragon.CRYSTAL)) {
				OWED.remove(id);
			}
		}
	}

	/** 모두 깨졌으면 추락시킨다. 페이즈가 바뀌거나(곧 바뀔 때도) 나는 중이면 끝난 뒤에 */
	private static void topple(ServerPlayer boss) {
		if (toppleLater && !BossBody.shiftDue(boss) && !BossGuard.shifting(boss) && !BossFlight.flying(boss)) {
			toppleLater = false;
			BossGuard.topple(boss, TOPPLE_TICKS);
			EnderDragon.sound(boss, "topple");
		}
	}

	/** 결전과 붕괴 동안 매 tick */
	public static void tick(MinecraftServer server) {
		now++;
		DragonSounds.tick();
		// 바닥이 무너진 자리의 수정은 깨진 것이 아니라 없어진 것이다
		CRYSTALS.removeIf(crystal -> {
			if (!crystal.isRemoved() && standing((ServerLevel) crystal.level(), crystal.position().subtract(0, crystal.pillar ? FLOAT : 0, 0))) {
				return false;
			}
			crystal.discard();
			return true;
		});
		ServerPlayer boss = RaidTeams.boss(server).filter(BossGuard::isBoss).orElse(null);
		healers(server, boss);
		if (boss == null) {
			return;
		}
		settle(boss);
		topple(boss);
		if (now % 20 == 0 && RaidState.get(server).phase() == RaidPhase.FIGHT) {
			heal(server, boss);
		}
		beams(boss);
	}

	/** 회복 광선: 실제로 회복시키는 만큼, 보스에게 가까운 것부터 */
	private static void healers(MinecraftServer server, @Nullable ServerPlayer boss) {
		List<DragonCrystal> healing = boss == null || BossFlight.hidden(boss) || RaidState.get(server).phase() != RaidPhase.FIGHT ? List.of()
				: CRYSTALS.stream().sorted(java.util.Comparator.comparingDouble(crystal -> crystal.distanceToSqr(boss))).limit(HEALERS).toList();
		CRYSTALS.forEach(crystal -> crystal.setHealing(healing.contains(crystal)));
	}

	private static void heal(MinecraftServer server, ServerPlayer boss) {
		float amount = boss.getMaxHealth() * Math.min(HEAL_CAP, HEAL * CRYSTALS.size());
		// 넘긴 페이즈로 되돌아가지 않고, 착지를 기다리는 전환도 취소되지 않는다
		int passed = BossBody.stage(boss) + (BossBody.shiftDue(boss) ? 1 : 0);
		if (passed > 0) {
			float limit = BossRaid.definition(server).map(def -> def.phases().at().get(passed - 1)).orElse(1F) * boss.getMaxHealth();
			amount = Math.min(amount, limit - boss.getHealth());
		}
		if (amount > 0) {
			boss.heal(amount);
		}
	}

	private static void beams(ServerPlayer boss) {
		Set<LivingEntity> touched = new HashSet<>();
		for (DragonCrystal crystal : CRYSTALS) {
			if (crystal.next == null || now < crystal.linkAt) {
				continue;
			}
			if (!CRYSTALS.contains(crystal.next)) {
				crystal.next = null;
				crystal.setLink(null);
				continue;
			}
			if (now == crystal.linkAt) {
				sound(crystal, "crystal_beam");
			}
			crystal.setLink(crystal.next);
			touched.addAll(Telegraphs.targets(boss, beam(crystal, crystal.next, 0)));
		}
		for (LivingEntity target : touched) {
			if (now >= BURNT.getOrDefault(target.getUUID(), 0)) {
				BURNT.put(target.getUUID(), now + BEAM_GAP);
				EnderDragon.hurt(boss, target, EnderDragon.CRYSTAL, BEAM_DAMAGE, boss.damageSources().thrown(boss, boss));
			}
		}
	}

	private static void sound(DragonCrystal crystal, String name) {
		DragonSounds.play((ServerLevel) crystal.level(), crystal.position(), name);
	}
}
