package com.mayhem.raid;

import com.mayhem.Mayhem;
import com.mayhem.ServerMemory;
import com.mayhem.augment.ModAttributes;
import com.mayhem.combat.Cleric;
import com.mayhem.combat.DamageCredit;
import com.mayhem.combat.Guards;
import com.mayhem.combat.SpectatorHold;
import com.mayhem.combat.Support;
import com.mayhem.combat.TimedModifiers;
import com.mayhem.fx.SkillFx;
import com.mayhem.skill.ModSounds;
import com.mayhem.skill.Skill;
import com.mayhem.skill.Skills;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * 보스전의 아군 보조(수치 임시). 전투맵이 넓어 기존 보조 증강은 범위를 {@link #RADIUS_SCALE}배로 넓히고,
 * 보스전 전용 증강 8개(토벌자가 둘 이상일 때만 나옴)를 여기서 처리한다. 지속 시간은 보스전 tick으로 센다.
 */
public final class RaidSupport {
	public static final double RADIUS_SCALE = 1.5;
	public static final double AID_RADIUS = 16;
	public static final double STANDARD_RADIUS = 10;
	public static final double LINK_RADIUS = 12;
	public static final int LINK_INTERVAL = 20;
	public static final double BOND_RADIUS = 16;
	public static final int BOND_INTERVAL = 20;
	public static final float ANGEL_SHIELD = 8;

	/** 바닥에 놓이는 보조 지대 */
	private enum Kind {
		MIST(5, 160, 10),
		BEACON(6, 200, 40);

		private final double radius;
		private final int ticks;
		private final int interval;

		Kind(double radius, int ticks, int interval) {
			this.radius = radius;
			this.ticks = ticks;
			this.interval = interval;
		}
	}

	private static final class Zone {
		private final UUID owner;
		private final ServerLevel level;
		private final Vec3 center;
		private final Kind kind;
		private final float power;
		private int age;

		private Zone(ServerPlayer owner, Kind kind, float power) {
			this.owner = owner.getUUID();
			this.level = owner.level();
			this.center = owner.position();
			this.kind = kind;
			this.power = power;
		}
	}

	private static final List<Zone> ZONES = ServerMemory.list();
	private static final Map<UUID, Integer> BOND_READY = ServerMemory.map();
	/** 생명 공유로 다시 회복할 수 있는 때 */
	private static final Map<UUID, Integer> LINK_READY = ServerMemory.map();
	private static final Map<UUID, Pool> POOLS = ServerMemory.map();
	/** 리라의 보호막이 쌓이기 시작한 때 */
	private static final Map<UUID, Integer> LYRE = ServerMemory.map();
	private static int clock;
	private static boolean linking;

	private RaidSupport() {
	}

	static void register() {
		DamageCredit.CREDITED.register(RaidSupport::spiritBond);
	}

	static void forget() {
		ZONES.clear();
		BOND_READY.clear();
		LINK_READY.clear();
		POOLS.clear();
		LYRE.clear();
		clock = 0;
	}

	/** 보조 스킬의 반경: 보스전에서는 넓다 */
	public static double radius(ServerPlayer player, double base) {
		return BossRaid.participating(player) ? base * RADIUS_SCALE : base;
	}

	/** 허기로 저절로 회복하는 양에 곱하는 값: 회복 효과와 허기 관리가 중요해지게(2026-12-27, 임시) */
	public static final float NATURAL_HEAL = 0.35F;
	/** 허기가 닳는 속도에 곱하는 값 */
	public static final float HUNGER = 0.5F;
	/** 힐링 팩터({@code mayhem:raid_regeneration})가 회복시키는 간격. 전투 밖에서는 두 배로 회복한다 */
	public static final int REGENERATION_TICKS = 100;

	/** 남에게 받는 회복은 이만큼까지 그대로 받는다. 여러 사람의 회복이 겹쳐 한 번에 가득 차지 않게(2026-12-27, 임시) */
	public static final float HEAL_LIMIT = 10;
	/** 한도가 다시 다 차는 시간 */
	public static final int HEAL_LIMIT_TICKS = 200;
	/** 한도를 넘은 회복에 곱하는 값 */
	public static final float OVER_LIMIT = 0.3F;

	/** 남은 한도와 그것을 잰 때 */
	private record Pool(float left, int at) {
	}

	/** mixin/LivingEntityHealMixin: 토벌자가 남에게 받는 회복량. 체력이 차서 버려지는 회복은 한도를 쓰지 않는다 */
	public static float limit(LivingEntity entity, float amount) {
		if (amount <= 0 || !Support.fromOther(entity) || !(entity instanceof ServerPlayer player) || !BossRaid.participating(player)) {
			return amount;
		}
		Pool pool = POOLS.getOrDefault(player.getUUID(), new Pool(HEAL_LIMIT, clock));
		float left = Math.min(HEAL_LIMIT, pool.left + (clock - pool.at) * HEAL_LIMIT / HEAL_LIMIT_TICKS);
		float full = Math.min(left, amount);
		POOLS.put(player.getUUID(), new Pool(left - Math.min(full, player.getMaxHealth() - player.getHealth()), clock));
		return full + (amount - full) * OVER_LIMIT;
	}

	/** 리라의 보호막이 쌓이는 시간과 그 뒤 쉬는 시간(2026-12-27, 임시) */
	public static final int LYRE_TICKS = 160;
	public static final int LYRE_REST = 400;

	/** 지금 연주로 보호막이 쌓이는가. 보스전에서만 쉰다. 멈춰도 시간은 흐르므로 끊어 쳐도 이득이 없다 */
	public static boolean lyreShields(ServerPlayer player) {
		if (!BossRaid.participating(player)) {
			return true;
		}
		Integer since = LYRE.get(player.getUUID());
		if (since == null || clock - since >= LYRE_TICKS + LYRE_REST) {
			LYRE.put(player.getUUID(), clock);
			return true;
		}
		return clock - since < LYRE_TICKS;
	}

	private static void regenerate(ServerPlayer player) {
		float amount = (float) ModAttributes.value(player, ModAttributes.RAID_REGENERATION);
		if (amount > 0 && standing(player)) {
			player.heal(com.mayhem.augment.CombatTracker.inCombat(player) ? amount : amount * 2);
		}
	}

	public static float naturalHeal(LivingEntity entity, float amount) {
		return entity instanceof ServerPlayer player && BossRaid.participating(player) ? amount * NATURAL_HEAL : amount;
	}

	public static float value(ServerPlayer player, float normal, float raid) {
		return BossRaid.participating(player) ? raid : normal;
	}

	private static boolean standing(ServerPlayer player) {
		return player.isAlive() && !player.isSpectator() && !SpectatorHold.active(player);
	}

	/** 체력 비율이 가장 낮은 아군 플레이어(자신 제외) */
	private static Optional<ServerPlayer> weakest(ServerPlayer player, double radius) {
		return player.level().players().stream()
				.filter(other -> other != player && standing(other) && other.distanceToSqr(player) <= radius * radius && Cleric.ally(player, other))
				.min(Comparator.comparingDouble(other -> other.getHealth() / other.getMaxHealth()));
	}

	/** 근처에서 이 증강을 가진 아군(자신 포함)의 가장 큰 값 */
	private static double best(ServerPlayer player, Holder<Attribute> attribute, double radius) {
		double best = 0;
		for (ServerPlayer other : player.level().players()) {
			if (standing(other) && other.distanceToSqr(player) <= radius * radius && Cleric.ally(player, other)) {
				best = Math.max(best, ModAttributes.value(other, attribute));
			}
		}
		return best;
	}

	private static void shield(ServerPlayer giver, ServerPlayer target, String id, float amount, int ticks) {
		Support.give(giver, target, () -> Guards.addAbsorption(target, id, amount, ticks));
		target.level().sendParticles(ParticleTypes.END_ROD, target.getX(), target.getY() + 1, target.getZ(), 10, 0.4, 0.6, 0.4, 0.02);
	}

	/** 수호의 손길: 가장 약한 아군에게 흡수 체력 6, 나에게 3(10초) */
	public static boolean aidShield(Skill.Context c) {
		ServerPlayer player = c.player();
		weakest(player, AID_RADIUS).ifPresent(ally -> {
			shield(player, ally, "aid_shield", 6 * c.power(), 200);
			Skills.sound(ally, ModSounds.SKILL_SHIELD_CHARGE, 1);
		});
		shield(player, player, "aid_shield", 3 * c.power(), 200);
		Skills.sound(player, ModSounds.SKILL_SHIELD_CHARGE, 1);
		Skills.cue(player, "second_wind", 12);
		return true;
	}

	/** 신속 명령: 16칸 안 아군(자신 포함) 이동 속도 +20%, 6초 */
	public static boolean swiftOrder(Skill.Context c) {
		ServerPlayer player = c.player();
		for (LivingEntity ally : Cleric.allies(player, AID_RADIUS)) {
			TimedModifiers.apply(ally, Attributes.MOVEMENT_SPEED, Mayhem.id("swift_order"), 0.2 * c.power(),
					AttributeModifier.Operation.ADD_MULTIPLIED_BASE, 120);
			player.level().sendParticles(ParticleTypes.CLOUD, ally.getX(), ally.getY() + 0.2, ally.getZ(), 8, 0.3, 0.1, 0.3, 0.03);
			SkillFx.spawn(player.level(), ally.position(), "icon:swift_order", 0.3F, 120, ally);
		}
		ring(player.level(), player.position(), AID_RADIUS, ParticleTypes.CLOUD);
		Skills.sound(player, ModSounds.SKILL_WAR_DRUM, 1.2F);
		return true;
	}

	/** 치유의 안개: 제자리 반경 5칸, 8초 동안 초당 1 회복 */
	public static boolean mendingMist(Skill.Context c) {
		place(c, Kind.MIST);
		Skills.sound(c.player(), ModSounds.SKILL_BLESSING, 1);
		return true;
	}

	/** 보호막 발생 장치: 제자리 반경 6칸, 10초 동안 2초마다 흡수 체력 2(최대 8) */
	public static boolean shieldBeacon(Skill.Context c) {
		place(c, Kind.BEACON);
		SkillFx.spawn(c.player().level(), c.player().position(), "divine", 0.8F, Kind.BEACON.ticks, null);
		Skills.sound(c.player(), ModSounds.SKILL_DOME, 1);
		return true;
	}

	private static void place(Skill.Context c, Kind kind) {
		ZONES.removeIf(zone -> zone.owner.equals(c.player().getUUID()) && zone.kind == kind);
		ZONES.add(new Zone(c.player(), kind, c.power()));
		Skills.cue(c.player(), "second_wind", 12);
	}

	/** 봉인·결전 동안 매 tick */
	static void tick(MinecraftServer server) {
		clock++;
		if (clock % REGENERATION_TICKS == 0) {
			RaidTeams.hunters(server).forEach(RaidSupport::regenerate);
		}
		ZONES.removeIf(zone -> {
			ServerPlayer owner = server.getPlayerList().getPlayer(zone.owner);
			if (owner == null || ++zone.age > zone.kind.ticks) {
				return true;
			}
			if (zone.age % 40 == 1 && zone.kind == Kind.MIST) {
				SkillFx.spawn(zone.level, zone.center, "heal_bell", (float) zone.kind.radius, 30, null);
			}
			if (zone.age % 10 == 0) {
				ring(zone.level, zone.center, zone.kind.radius, zone.kind == Kind.MIST ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.END_ROD);
			}
			if (zone.age % zone.kind.interval == 0) {
				pulse(owner, zone);
			}
			return false;
		});
	}

	private static void pulse(ServerPlayer owner, Zone zone) {
		double reach = zone.kind.radius * zone.kind.radius;
		for (ServerPlayer ally : List.copyOf(zone.level.players())) {
			if (!standing(ally) || ally.distanceToSqr(zone.center) > reach || !Cleric.ally(owner, ally)) {
				continue;
			}
			if (zone.kind == Kind.MIST) {
				Cleric.heal(owner, ally, 0.5F * zone.power);
				continue;
			}
			float cap = 8 * zone.power;
			TimedModifiers.apply(ally, Attributes.MAX_ABSORPTION, Mayhem.id("shield_beacon"), cap, AttributeModifier.Operation.ADD_VALUE, 200);
			// 다른 효과로 이미 더 많으면 깎지 않는다
			if (ally.getAbsorptionAmount() < cap) {
				Support.give(owner, ally, () -> ally.setAbsorptionAmount(Math.min(cap, ally.getAbsorptionAmount() + 2 * zone.power)));
			}
		}
		if (zone.kind == Kind.BEACON) {
			zone.level.playSound(null, zone.center.x, zone.center.y, zone.center.z, ModSounds.SKILL_SHIELD_CHARGE,
					net.minecraft.sounds.SoundSource.PLAYERS, 0.8F, 1);
		}
	}

	private static Optional<ServerPlayer> angel(ServerPlayer player) {
		return RaidTeams.hunters(player.level().getServer()).stream()
				.filter(other -> other != player && standing(other) && ModAttributes.value(other, ModAttributes.GUARDIAN_ANGEL) > 0)
				.max(Comparator.comparingDouble(other -> ModAttributes.value(other, ModAttributes.GUARDIAN_ANGEL)));
	}

	/** 수호천사: 가진 사람이 살아 있으면 다른 토벌자의 부활 대기가 짧다 */
	static int respawnTicks(ServerPlayer player, int ticks) {
		return angel(player).map(angel -> (int) Math.round(ticks * (1 - ModAttributes.value(angel, ModAttributes.GUARDIAN_ANGEL)))).orElse(ticks);
	}

	static void cameBack(ServerPlayer player) {
		POOLS.remove(player.getUUID());
		angel(player).ifPresent(angel -> shield(angel, player, "guardian_angel", ANGEL_SHIELD, 200));
	}

	/** 군기: 근처에 가진 아군(자신 포함)이 있으면 주는 피해가 는다. 여러 개여도 하나만 */
	public static float standard(ServerPlayer attacker) {
		return BossRaid.participating(attacker) ? 1 + (float) best(attacker, ModAttributes.BATTLE_STANDARD, STANDARD_RADIUS) : 1;
	}

	/** 생명 공유: 받은 회복의 일부를 가장 약한 아군에게도. 나눠 받은 회복은 다시 나누지 않고, 한 아군은 1초에 한 번만 나눠 받는다 */
	public static void onHeal(LivingEntity entity, float amount) {
		if (linking || amount <= 0 || !(entity instanceof ServerPlayer player) || !player.isAlive()) {
			return;
		}
		double share = ModAttributes.value(player, ModAttributes.LIFE_LINK);
		if (share <= 0) {
			return;
		}
		linking = true;
		try {
			weakest(player, LINK_RADIUS).filter(ally -> ally.getHealth() < ally.getMaxHealth()
					&& LINK_READY.getOrDefault(ally.getUUID(), 0) <= clock).ifPresent(ally -> {
						LINK_READY.put(ally.getUUID(), clock + LINK_INTERVAL);
						Support.give(player, ally, () -> ally.heal(amount * (float) share));
					});
		} finally {
			linking = false;
		}
	}

	/** 정령의 유대: 내 소환수가 보스를 때리면 1초에 한 번 가장 약한 아군이 회복 */
	private static void spiritBond(DamageCredit.Credit credit) {
		ServerPlayer owner = credit.attacker();
		if (credit.source() != DamageCredit.Source.PET || !(credit.target() instanceof ServerPlayer boss) || !BossGuard.isBoss(boss)) {
			return;
		}
		double amount = ModAttributes.value(owner, ModAttributes.SPIRIT_BOND);
		if (amount <= 0 || BOND_READY.getOrDefault(owner.getUUID(), 0) > clock) {
			return;
		}
		weakest(owner, BOND_RADIUS).filter(ally -> ally.getHealth() < ally.getMaxHealth()).ifPresent(ally -> {
			BOND_READY.put(owner.getUUID(), clock + BOND_INTERVAL);
			Cleric.healPassively(owner, ally, (float) amount);
		});
	}

	private static void ring(ServerLevel level, Vec3 center, double radius, SimpleParticleType particle) {
		int points = (int) Math.ceil(radius * 4);
		for (int i = 0; i < points; i++) {
			double angle = Math.PI * 2 * i / points;
			level.sendParticles(particle, center.x + Math.cos(angle) * radius, center.y + 0.2, center.z + Math.sin(angle) * radius, 1, 0, 0.05, 0, 0.01);
		}
	}
}