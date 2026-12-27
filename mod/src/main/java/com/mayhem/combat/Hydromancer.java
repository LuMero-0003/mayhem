package com.mayhem.combat;

import com.mayhem.Mayhem;
import com.mayhem.ServerMemory;
import com.mayhem.augment.ModAttributes;
import com.mayhem.fx.SkillFx;
import com.mayhem.game.GameState;
import com.mayhem.raid.BossGuard;
import com.mayhem.raid.RaidSupport;
import com.mayhem.skill.MoreSkills;
import com.mayhem.skill.Skill;
import com.mayhem.skill.Skills;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 하이드로맨서(2026-12-27, 수치 임시). 물 피해 = 익사(물 감옥 포함)·물 스킬(모두 익사 피해로 준다)·던진 삼지창({@link #water}).
 * <ul>
 * <li>2단계 {@code water_resist}·{@code water_damage}: 받는·주는 물 피해(수압도 {@code water_damage}).</li>
 * <li>3단계 {@code water_prison_chance}: 내 공격이 이 확률로 1초의 물 감옥 I. 걸어 둔 지속 피해는 공격이 아니다.</li>
 * <li>4단계 {@code prison_bonus}(물 감옥에 걸린 적에게 주는 피해)·{@code prison_duration}(내가 거는 물 감옥 +초).</li>
 * <li>생명의 샘 {@code water_lifesteal}, 심해의 압력 {@code prison_level}(한 단계 위 + 구속 II).</li>
 * </ul>
 * 스킬: rainstorm·whirlpool(지점 지정), water_bomb, water_jet.
 */
public final class Hydromancer {
	public static final double RANGE = 24;
	public static final double RAIN_RADIUS = 5;
	public static final int RAIN_TICKS = 60;
	public static final int RAIN_PERIOD = 5;
	public static final float RAIN_DAMAGE = 1;
	private static final int RAIN_PRISON = 25;
	public static final int BOLT_PERIOD = 20;
	/** 낙뢰 하나가 둘레까지 맞히므로 이만큼 가까운 대상에게는 따로 치지 않는다 */
	private static final double BOLT_SPREAD = 4;
	public static final double WHIRL_RADIUS = 5;
	public static final int WHIRL_TICKS = 60;
	public static final int WHIRL_PERIOD = 10;
	public static final float WHIRL_DAMAGE = 2;
	public static final float BOMB_DAMAGE = 8;
	public static final double BOMB_RADIUS = 3;
	public static final int BOMB_PRISON = 40;
	public static final double JET_RANGE = 12;
	public static final int JET_TICKS = 40;
	public static final int JET_PERIOD = 5;
	public static final float JET_DAMAGE = 1.5F;
	private static final double JET_WIDTH = 0.8;
	private static final int PROC_PRISON = 20;

	/** 스킬 소리의 크기: 28칸까지 들린다. sounds.json의 volume은 이 값으로 나눈 것이다 */
	private static final float LOUD = 1.75F;
	/** 바닐라 음원을 겹친 소리({@code skill.<이름>_<1부터>}): 겹마다 시작하는 tick */
	private static final Map<String, int[]> SOUNDS = Map.ofEntries(
			Map.entry("rainstorm", new int[] {0, 0, 0, 0, 12, 26, 28, 36}),
			Map.entry("whirlpool", new int[] {0, 0, 2, 10, 20, 24, 32, 40, 56}),
			Map.entry("water_bomb", new int[] {0, 0, 0, 0}),
			Map.entry("water_bomb_throw", new int[] {0, 0}),
			Map.entry("water_jet", new int[] {0, 0, 0, 3, 6, 14, 22, 22, 30, 38}),
			Map.entry("water_jet_hit", new int[] {0}));

	private record Zone(UUID owner, ServerLevel level, Vec3 center, int start, float power, boolean storm) {
	}

	private record Jet(UUID owner, ServerLevel level, int start, float power) {
	}

	private static final List<Zone> ZONES = ServerMemory.list();
	private static final List<Jet> JETS = ServerMemory.list();

	private Hydromancer() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(Hydromancer::tick);
		ServerLivingEntityEvents.AFTER_DAMAGE.register((target, source, base, taken, blocked) -> {
			if (taken > 0) {
				afterHit(target, source, taken);
			}
		});
	}

	/** 겹친 소리의 모든 이벤트(검사용) */
	public static List<Identifier> soundIds() {
		List<Identifier> ids = new ArrayList<>();
		SOUNDS.forEach((name, delays) -> {
			for (int i = 1; i <= delays.length; i++) {
				ids.add(Mayhem.id("skill." + name + "_" + i));
			}
		});
		return ids;
	}

	/** 이 소리에서 age tick에 시작하는 겹을 모두 낸다 */
	private static void sound(ServerLevel level, Vec3 at, String name, int age) {
		int[] delays = SOUNDS.get(name);
		for (int i = 0; i < delays.length; i++) {
			if (delays[i] == age) {
				level.playSound(null, at.x, at.y, at.z, SoundEvent.createVariableRangeEvent(Mayhem.id("skill." + name + "_" + (i + 1))), SoundSource.PLAYERS, LOUD,
						0.97F + level.getRandom().nextFloat() * 0.06F);
			}
		}
	}

	/** 물 피해인지: 익사 피해와 던진 삼지창(번개인 케라우노스 제외) */
	public static boolean water(DamageSource source) {
		return source.is(DamageTypeTags.IS_DROWNING)
				|| source.getDirectEntity() instanceof ThrownTrident && !(source.getDirectEntity() instanceof KeraunosBolt);
	}

	/** DamageHooks.modify: 물 저항, 물 피해 증가, 물 감옥에 걸린 적에게 주는 피해 */
	static float modify(LivingEntity target, DamageSource source, float amount) {
		boolean water = water(source);
		boolean trapped = WaterPrison.active(target);
		if (!water && !trapped) {
			return amount;
		}
		ServerPlayer attacker = DamageCredit.attacker(target, source);
		if (attacker != null && attacker != target) {
			amount *= 1 + (water ? (float) ModAttributes.value(attacker, ModAttributes.WATER_DAMAGE) : 0);
			amount *= 1 + (trapped ? (float) ModAttributes.value(attacker, ModAttributes.PRISON_BONUS) : 0);
		}
		return water ? amount * (float) Math.max(0, 1 - ModAttributes.value(target, ModAttributes.WATER_RESIST)) : amount;
	}

	private static void afterHit(LivingEntity target, DamageSource source, float taken) {
		ServerPlayer attacker = DamageCredit.attacker(target, source);
		if (attacker == null || attacker == target) {
			return;
		}
		double heal = ModAttributes.value(attacker, ModAttributes.WATER_LIFESTEAL);
		if (heal > 0 && water(source) && attacker.isAlive()) {
			attacker.heal(taken * (float) heal * RaidSupport.value(attacker, 1, 0.4F));
		}
		boolean attack = !Bleed.ticking() && (AugmentDamage.current() != null || source.getEntity() == attacker || source.is(DamageTypes.LIGHTNING_BOLT));
		double chance = ModAttributes.value(attacker, ModAttributes.WATER_PRISON_CHANCE);
		if (attack && chance > 0 && attacker.getRandom().nextDouble() < chance) {
			WaterPrison.apply(target, PROC_PRISON, 0, attacker);
		}
	}

	private static List<LivingEntity> targets(ServerPlayer owner, ServerLevel level, AABB box, Predicate<LivingEntity> inside) {
		return level.getEntitiesOfClass(LivingEntity.class, box, e -> Targets.canHit(owner, e) && inside.test(e));
	}

	/** 바닥의 원 안, 위아래 넉넉히 */
	private static List<LivingEntity> inZone(ServerPlayer owner, Zone zone, double radius) {
		Vec3 center = zone.center();
		return targets(owner, zone.level(), new AABB(center, center).inflate(radius, 5, radius), e -> Targets.within(e, new Vec3(center.x, e.getY(), center.z), radius));
	}

	// ---- 폭풍우·소용돌이 ----

	/** 폭풍우: 3초 동안 0.25초마다 물 피해와 물 감옥 I, 처음과 1초마다(모두 4번) 낙뢰 */
	public static boolean rainstorm(Skill.Context c) {
		return zone(c, true, "rainstorm", RAIN_RADIUS, RAIN_TICKS);
	}

	/** 소용돌이: 3초 동안 가운데로 끌어당기며 0.5초마다 물 피해 */
	public static boolean whirlpool(Skill.Context c) {
		return zone(c, false, "whirlpool", WHIRL_RADIUS, WHIRL_TICKS);
	}

	private static boolean zone(Skill.Context c, boolean storm, String fx, double radius, int ticks) {
		if (c.pos() == null) {
			return false;
		}
		ServerPlayer player = c.player();
		Vec3 center = Vec3.atBottomCenterOf(c.pos());
		ZONES.add(new Zone(player.getUUID(), player.level(), center, player.level().getServer().getTickCount(), c.power(), storm));
		SkillFx.spawn(player.level(), center, fx, (float) radius, ticks, null);
		Skills.cue(player, "water_cast", 14);
		return true;
	}

	private static void tick(MinecraftServer server) {
		if (ZONES.isEmpty() && JETS.isEmpty()) {
			return;
		}
		int now = server.getTickCount();
		boolean allowed = GameState.get(server).allowsSkills();
		ZONES.removeIf(zone -> {
			ServerPlayer owner = server.getPlayerList().getPlayer(zone.owner());
			int age = now - zone.start();
			if (!allowed || owner == null || !owner.isAlive() || owner.level() != zone.level() || age > (zone.storm() ? RAIN_TICKS : WHIRL_TICKS)) {
				return true;
			}
			sound(zone.level(), zone.center(), zone.storm() ? "rainstorm" : "whirlpool", age);
			if (zone.storm()) {
				rain(owner, zone, age);
			} else {
				whirl(owner, zone, age);
			}
			return false;
		});
		JETS.removeIf(jet -> {
			ServerPlayer owner = server.getPlayerList().getPlayer(jet.owner());
			int age = now - jet.start();
			if (!allowed || owner == null || !owner.isAlive() || owner.level() != jet.level() || age >= JET_TICKS) {
				return true;
			}
			spray(owner, jet, age);
			return false;
		});
	}

	private static void rain(ServerPlayer owner, Zone zone, int age) {
		if (age % RAIN_PERIOD == 0 && age < RAIN_TICKS) {
			for (LivingEntity target : inZone(owner, zone, RAIN_RADIUS)) {
				AugmentDamage.dealOverTimeAs("rainstorm", owner, target, zone.level().damageSources().drown(), RAIN_DAMAGE * zone.power());
				WaterPrison.apply(target, RAIN_PRISON, 0, owner);
			}
		}
		if (age % BOLT_PERIOD == 0) {
			List<Vec3> struck = new ArrayList<>();
			for (LivingEntity target : inZone(owner, zone, RAIN_RADIUS)) {
				if (target.isAlive() && struck.stream().allMatch(spot -> spot.distanceTo(target.position()) > BOLT_SPREAD)) {
					struck.add(target.position());
					MoreSkills.stormBolt(owner, target.position());
				}
			}
		}
	}

	private static void whirl(ServerPlayer owner, Zone zone, int age) {
		Vec3 at = zone.center();
		for (LivingEntity target : inZone(owner, zone, WHIRL_RADIUS)) {
			Vec3 in = at.subtract(target.position()).multiply(1, 0, 1);
			double distance = in.length();
			Vec3 toward = distance < 0.3 ? Vec3.ZERO : in.normalize();
			// 안쪽으로 끌리며 돈다
			Vec3 pull = toward.scale(Math.min(distance, 0.24)).add(new Vec3(-toward.z, 0, toward.x).scale(0.16));
			BossGuard.drag(target, pull.add(0, Math.min(0, target.getDeltaMovement().y), 0));
			if (target instanceof ServerPlayer player && !BossGuard.isBoss(player)) {
				player.connection.send(new ClientboundSetEntityMotionPacket(player));
			}
			if (age % WHIRL_PERIOD == 0 && age > 0) {
				AugmentDamage.dealOverTimeAs("whirlpool", owner, target, zone.level().damageSources().drown(), WHIRL_DAMAGE * zone.power());
			}
		}
	}

	// ---- 물 폭탄 ----

	/** 던진 물 폭탄: 눈덩이처럼 날아가 닿은 곳에서 터진다. 아이템은 그리지 않고 따라가는 이펙트 water_orb가 모습이다. 저장되지 않는 정보라 다시 불러오면 평범한 눈덩이다 */
	private static final class Bomb extends Snowball {
		private final float power;

		Bomb(ServerPlayer owner, float power) {
			super(owner.level(), owner, ItemStack.EMPTY);
			this.power = power;
		}

		@Override
		protected void onHit(HitResult hit) {
			if (level() instanceof ServerLevel level && !isRemoved()) {
				burst(level, hit.getLocation());
				discard();
			}
		}

		private void burst(ServerLevel level, Vec3 at) {
			SkillFx.spawn(level, at, "water_burst", (float) BOMB_RADIUS, 20, null);
			sound(level, at, "water_bomb", 0);
			if (!(getOwner() instanceof ServerPlayer owner) || owner.level() != level) {
				return;
			}
			for (LivingEntity target : targets(owner, level, new AABB(at, at).inflate(BOMB_RADIUS), e -> Targets.within(e, at, BOMB_RADIUS))) {
				AugmentDamage.dealAs("water_bomb", owner, target, level.damageSources().drown(), BOMB_DAMAGE * power, false);
				WaterPrison.apply(target, BOMB_PRISON, 0, owner);
				target.clearFire();
			}
		}
	}

	public static boolean waterBomb(Skill.Context c) {
		ServerPlayer player = c.player();
		Bomb bomb = new Bomb(player, c.power());
		bomb.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, 1.4F, 0);
		player.level().addFreshEntity(bomb);
		SkillFx.spawn(player.level(), bomb.position(), "water_orb", 0.42F, 200, bomb);
		sound(player.level(), player.position(), "water_bomb_throw", 0);
		Skills.cue(player, "water_cast", 8);
		return true;
	}

	// ---- 물대포 ----

	/** 물대포: 2초 동안 바라보는 쪽으로 물줄기. 0.25초마다 피해를 주며 밀어낸다 */
	public static boolean waterJet(Skill.Context c) {
		ServerPlayer player = c.player();
		JETS.removeIf(jet -> jet.owner().equals(player.getUUID()));
		int now = player.level().getServer().getTickCount();
		// 첫 피해는 다음 tick에
		JETS.add(new Jet(player.getUUID(), player.level(), now, c.power()));
		SkillFx.spawn(player.level(), player.position(), "water_jet", (float) JET_RANGE, JET_TICKS, player);
		Skills.cue(player, "water_cast", 14);
		return true;
	}

	private static void spray(ServerPlayer owner, Jet jet, int age) {
		ServerLevel level = jet.level();
		Vec3 eye = owner.getEyePosition();
		Vec3 look = owner.getLookAngle();
		Vec3 end = level.clip(new ClipContext(eye, eye.add(look.scale(JET_RANGE)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner)).getLocation();
		sound(level, owner.position(), "water_jet", age);
		if (age % 10 == 5) {
			sound(level, end, "water_jet_hit", 0);
		}
		if (age % JET_PERIOD != 0) {
			return;
		}
		for (LivingEntity target : targets(owner, level, new AABB(eye, end).inflate(JET_WIDTH + 1), e -> {
			AABB body = e.getBoundingBox().inflate(JET_WIDTH);
			return body.contains(eye) || body.clip(eye, end).isPresent();
		})) {
			AugmentDamage.dealOverTimeAs("water_jet", owner, target, level.damageSources().drown(), JET_DAMAGE * jet.power());
			target.clearFire();
			target.setDeltaMovement(target.getDeltaMovement().scale(0.3).add(look.x * 0.55, 0.08, look.z * 0.55));
			target.needsSync = true;
			if (target instanceof ServerPlayer player && !BossGuard.isBoss(player)) {
				player.connection.send(new ClientboundSetEntityMotionPacket(player));
			}
		}
	}

	/** 심해의 압력: 물 감옥에 걸린 동안의 구속 */
	static void slow(ServerPlayer owner, LivingEntity target, int ticks) {
		if (ModAttributes.value(owner, ModAttributes.PRISON_LEVEL) > 0) {
			target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 1), owner);
		}
	}
}
