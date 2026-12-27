package com.mayhem.raid;

import com.mayhem.ServerMemory;
import com.mayhem.combat.AugmentDamage;
import com.mayhem.combat.Bleed;
import com.mayhem.combat.DamageCredit;
import com.mayhem.combat.Frost;
import com.mayhem.combat.KeraunosBolt;
import com.mayhem.combat.TimedModifiers;
import com.mayhem.combat.WaterPrison;
import com.mayhem.mixin.LivingEntityHurtAccessor;
import com.mayhem.raid.boss.EnderDragon;
import com.mayhem.skill.FallGuard;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.UnaryOperator;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 여러 명에게 둘러싸이는 보스를 위한 보호: 때린 사람마다 따로 세는 무적 시간, 군중 제어 감소와 재적용 면역, 밀치기·끌기 면역.
 * 시간은 보스전 tick({@link #tick})으로 센다.
 */
public final class BossGuard {
	/** 군중 제어의 지속시간·세기에 곱하는 값 */
	public static final float CONTROL_SCALE = 0.3F;
	/** 같은 종류가 끝난 뒤 다시 걸리지 않는 시간 */
	public static final int CONTROL_IMMUNE = 160;
	/** 시간정지 대신 받는 기절. 하던 공격도 취소되므로 짧게, 여럿이 이어서 쓰지 못하게 다시 걸리기까지 길게 둔다(2026-12-26) */
	public static final int TIME_STOP_STUN = 20;
	public static final int TIME_STOP_IMMUNE = 400;
	/** 시간 감속 대신 받는 둔화 */
	public static final double TIME_SLOW = 0.4;
	public static final int TRAP_STUN = 20;
	public static final int TRAP_IMMUNE = 300;
	/** 체력 비율 피해의 한도(최대 체력 대비) */
	public static final float RATIO_CAP = 0.01F;

	private static final UUID NOBODY = new UUID(0, 0);

	/** 때린 사람 한 명의 무적 시간 */
	private record Slot(int endTick, float lastHurt) {
	}

	private static final Map<UUID, Slot> HITS = ServerMemory.map();
	/** 군중 제어 종류 → 다시 걸릴 수 있는 tick */
	private static final Map<String, Integer> CONTROL = ServerMemory.map();
	private static int now;
	private static int stunnedUntil;
	private static int slowedUntil;
	private static int pulledUntil;
	private static int shiftUntil;
	private static int nextHurtSound;
	private static boolean moving;
	/** 보스 자신의 tick(걷기·중력)이 도는 중 */
	private static boolean ticking;

	private BossGuard() {
	}

	static void tick() {
		now++;
	}

	static void forget() {
		HITS.clear();
		CONTROL.clear();
		LASTED.clear();
		now = 0;
		stunnedUntil = 0;
		slowedUntil = 0;
		pulledUntil = 0;
		shiftUntil = 0;
		nextHurtSound = 0;
		BossParts.cover();
	}

	/** 보스전 tick */
	static int now() {
		return now;
	}

	public static boolean isBoss(@Nullable Entity entity) {
		return entity instanceof Player player && player.hasAttached(BossBody.BOSS);
	}

	// ---- 피해 ----

	/** 맞는 소리가 들리는 거리 = 16칸 × 이 값: 보스의 탑뷰 카메라에도 들리게 */
	private static final float HURT_LOUD = 4;
	/** 여럿이 한꺼번에 때려도 이만큼 띄운다(tick) */
	private static final int HURT_GAP = 3;

	/** 보스가 맞는 동안의 처리 전체. 다치면 보스 전용 소리를 낸다(바닐라의 사람 비명은 {@code PlayerRaidBossMixin}이 끈다) */
	public static boolean hurt(ServerPlayer boss, DamageSource source, BooleanSupplier hurt) {
		boolean hit = guarded(boss, source, hurt);
		Identifier id = boss.getAttached(BossBody.BOSS);
		if (hit && id != null && now >= nextHurtSound) {
			nextHurtSound = now + HURT_GAP;
			boss.level().playSound(null, boss.getX(), boss.getY() + boss.getBbHeight() / 2, boss.getZ(),
					SoundEvent.createVariableRangeEvent(id.withPath("raid." + id.getPath() + ".hurt")), SoundSource.PLAYERS, HURT_LOUD, 1F);
		}
		return hit;
	}

	/** 보스가 맞는 동안 무적 시간을 때린 사람의 것으로 바꿔 끼운다. hurt = 원래 hurtServer */
	private static boolean guarded(ServerPlayer boss, DamageSource source, BooleanSupplier hurt) {
		if (source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.CRAMMING) || source.is(DamageTypes.FALL)) {
			// 큰 몸이 블록에 끼이거나 턱에서 내려올 때
			return false;
		}
		if ((shifting(boss) || BossFlight.hidden(boss)) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return false;
		}
		BossDefinition def = BossBody.definition();
		if (def != null && AugmentDamage.current() == null
				&& source.typeHolder().unwrapKey().filter(key -> def.immunity().damage().contains(key.identifier())).isPresent()) {
			return false;
		}
		if (AugmentDamage.current() != null || Bleed.ticking()) {
			// 증강 피해·출혈은 스스로 무적 시간을 지우고 되돌린다
			return hurt.getAsBoolean();
		}
		LivingEntityHurtAccessor access = (LivingEntityHurtAccessor) boss;
		if (RaidBalance.extraArrow(source) || RaidBalance.turretArrow(source) || RaidBalance.debuff(source)) {
			// 같이 쏜 추가 화살과 포탑 화살, 디버프: 쏜 사람의 무적 시간에 막히지도, 그 시간을 새로 재지도 않는다
			boss.damageCooldownTime = 0;
			access.mayhem$setLastHurt(0);
			try {
				return hurt.getAsBoolean();
			} finally {
				boss.damageCooldownTime = 0;
				access.mayhem$setLastHurt(0);
			}
		}
		UUID key = attacker(boss, source);
		Slot slot = HITS.get(key);
		boss.damageCooldownTime = slot == null ? 0 : Math.max(0, slot.endTick() - now);
		access.mayhem$setLastHurt(slot == null ? 0 : slot.lastHurt());
		try {
			return hurt.getAsBoolean();
		} finally {
			HITS.put(key, new Slot(now + boss.damageCooldownTime, access.mayhem$getLastHurt()));
			boss.damageCooldownTime = 0;
			access.mayhem$setLastHurt(0);
		}
	}

	private static UUID attacker(ServerPlayer boss, DamageSource source) {
		if (source.getEntity() != null) {
			return source.getEntity().getUUID();
		}
		ServerPlayer owner = DamageCredit.attacker(boss, source);
		return owner == null ? NOBODY : owner.getUUID();
	}

	/** 보스 고유 배율, 냉기 약점, 맞은 부위, 보스전 전용 증강 보정 */
	public static float modify(Entity target, DamageSource source, float amount) {
		if (!(target instanceof ServerPlayer boss) || !isBoss(boss)) {
			return amount;
		}
		BossDefinition def = BossBody.definition();
		return amount * BossBody.damageScale() * BossParts.multiplier(boss, source) * weakness(def, source)
				* RaidBalance.scale(source);
	}

	private static float weakness(@Nullable BossDefinition def, DamageSource source) {
		if (def == null) {
			return 1;
		}
		return Frost.cold(source) ? def.weakness().cold() : water(source) ? def.weakness().water() : 1;
	}

	/** 익사(물 감옥)와 던진 삼지창 */
	private static boolean water(DamageSource source) {
		return source.is(DamageTypes.DROWN) || source.getDirectEntity() instanceof ThrownTrident && !(source.getDirectEntity() instanceof KeraunosBolt);
	}

	/** 보스 공격 피해에서 방어력을 무시하는 비율. 방어력을 많이 쌓은 탱커가 사실상 죽지 않던 문제(2026-12-26). 보호 인챈트·저항·피해 감소는 그대로 듣는다 */
	public static final float ARMOR_PIERCE = 0.25F;

	/** absorb = 방어력으로 줄어든 피해 */
	public static float pierceArmor(DamageSource source, float amount, UnaryOperator<Float> absorb) {
		if (!isBoss(source.getEntity())) {
			return absorb.apply(amount);
		}
		float pierced = amount * ARMOR_PIERCE;
		return pierced + absorb.apply(amount - pierced);
	}

	/** 보스의 공격을 방패로 막을 때 줄어드는 비율 */
	public static float shieldBlock(DamageSource source) {
		BossDefinition def = isBoss(source.getEntity()) ? BossBody.definition() : null;
		return def == null ? 1 : def.shieldBlock();
	}

	/** 보스의 공격을 막은 방패는 잠시 쓸 수 없다. 무력화를 막거나 줄이는 증강은 그대로 적용된다({@code mixin/BlocksAttacksMixin}) */
	public static void onShielded(LivingEntity blocker, DamageSource source) {
		AugmentDamage.Hit hit = AugmentDamage.current();
		if (hit != null && EnderDragon.sparesShield(hit.label()) || source.getDirectEntity() instanceof Projectile) {
			// 여러 번 나눠 맞는 공격은 계속 막고 있을 수 있고, 되돌아온 화살은 보스의 몸이 아니다
			return;
		}
		BossDefinition def = isBoss(source.getEntity()) ? BossBody.definition() : null;
		ItemStack shield = blocker.getItemBlockingWith();
		if (def != null && def.shieldDisable() > 0 && shield != null && blocker.level() instanceof ServerLevel level) {
			shield.get(DataComponents.BLOCKS_ATTACKS).disable(level, blocker, def.shieldDisable(), shield);
		}
	}

	// ---- 지속 피해 디버프 ----

	/** 불·독·위더가 이어질 수 있는 시간과, 꺼진 뒤 다시 붙지 않는 시간. 때릴 때마다 갱신되어 싸우는 내내 이어지지 않게(2026-12-26, 임시) */
	public static final int LASTING = 160;
	public static final int LASTING_IMMUNE = 80;
	private static final String FIRE = "fire";
	/** 종류 → 이어진 tick */
	private static final Map<String, Integer> LASTED = ServerMemory.map();

	/** 매 tick: 너무 오래 이어진 불·독·위더를 끈다 */
	static void limitLasting(ServerPlayer boss) {
		if (outlasted(FIRE, boss.isOnFire())) {
			boss.clearFire();
		}
		for (Holder<MobEffect> effect : List.of(MobEffects.POISON, MobEffects.WITHER)) {
			if (outlasted(lasting(effect), boss.hasEffect(effect))) {
				boss.removeEffect(effect);
			}
		}
	}

	private static boolean outlasted(String kind, boolean on) {
		if (!on) {
			LASTED.remove(kind);
			return false;
		}
		if (LASTED.merge(kind, 1, Integer::sum) < LASTING) {
			return false;
		}
		LASTED.remove(kind);
		CONTROL.put(kind, now + LASTING_IMMUNE);
		return true;
	}

	private static @Nullable String lasting(Holder<MobEffect> effect) {
		return effect.is(MobEffects.POISON) ? "poison" : effect.is(MobEffects.WITHER) ? "wither" : null;
	}

	/** 불이 꺼진 지 얼마 안 된 보스에게는 다시 붙지 않는다 */
	public static boolean fireproof(Entity entity) {
		return entity instanceof ServerPlayer player && isBoss(player) && now < CONTROL.getOrDefault(FIRE, 0);
	}

	/** 최대 체력에 비례하는 피해의 한도 */
	public static float capRatio(LivingEntity target, float amount) {
		return isBoss(target) ? Math.min(amount, target.getMaxHealth() * RATIO_CAP) : amount;
	}

	// ---- 군중 제어 ----

	/** 줄어든 지속시간. 걸려 있거나 끝난 지 {@link #CONTROL_IMMUNE} tick이 안 됐으면 0(걸리지 않음) */
	public static int controlTicks(ServerPlayer boss, String kind, int ticks) {
		if (ticks <= 0 || shifting(boss) || !RaidTeams.fighting(boss.level().getServer()) || now < CONTROL.getOrDefault(kind, 0)) {
			return 0;
		}
		int reduced = Math.max(1, Math.round(ticks * CONTROL_SCALE));
		CONTROL.put(kind, now + reduced + CONTROL_IMMUNE);
		return reduced;
	}

	private static boolean stunImmune() {
		BossDefinition def = BossBody.definition();
		return def != null && def.immunity().stun();
	}

	/** 저항과 재적용 면역을 무시하는 기절. 기절하지 않는 보스에게는 듣지 않는다 */
	public static void stun(ServerPlayer boss, int ticks) {
		if (!stunImmune()) {
			topple(boss, ticks);
		}
	}

	/** 그 보스만의 약점: 기절 면역이어도 쓰러뜨린다 */
	public static void topple(ServerPlayer boss, int ticks) {
		if (isBoss(boss) && !shifting(boss) && !BossFlight.flying(boss)) {
			if (now + ticks > stunnedUntil) {
				stunnedUntil = now + ticks;
				BossBody.act(boss, BossAction.STUN, ticks);
			}
			Telegraphs.cancel(boss);
			BossParts.cover();
		}
	}

	public static boolean stunned(ServerPlayer boss) {
		return isBoss(boss) && now < stunnedUntil;
	}

	static boolean timeSlowed() {
		return now < slowedUntil;
	}

	/** 시간 감속·정지 영역 안(매 tick). 보스의 시간은 느려지지 않고 둔화·짧은 기절로 바뀐다. 기절하지 않는 보스는 둔화뿐이다. */
	public static void inTimeZone(ServerPlayer boss, boolean stop) {
		if (!stop || stunImmune()) {
			slowedUntil = now + 2;
		} else if (controlTicks(boss, "time_stop", 40) > 0) {
			CONTROL.put("time_stop", now + TIME_STOP_STUN + TIME_STOP_IMMUNE);
			stun(boss, TIME_STOP_STUN);
		}
	}

	/** 덫을 밟았다: 1초 기절. 한 번 걸리면 15초 동안 다른 덫은 발동하지 않는다. @return 발동했는지 */
	public static boolean trap(ServerPlayer boss) {
		if (stunImmune() || controlTicks(boss, "trap", TRAP_STUN) <= 0) {
			return false;
		}
		CONTROL.put("trap", now + TRAP_IMMUNE);
		stun(boss, TRAP_STUN);
		return true;
	}

	private static @Nullable String kind(Holder<MobEffect> effect) {
		return effect.is(MobEffects.SLOWNESS) ? "slowness"
				: effect.is(MobEffects.BLINDNESS) ? "blindness"
				: effect.is(MobEffects.DARKNESS) ? "darkness"
				: effect.is(MobEffects.NAUSEA) ? "nausea"
				: effect.is(MobEffects.FREEZING) ? "freezing"
				: effect.value() == WaterPrison.EFFECT.value() ? "water_prison"
				: null;
	}

	/** 보스에게 붙을 상태 효과. 붙지 않으면 null */
	public static @Nullable MobEffectInstance effect(ServerPlayer boss, MobEffectInstance effect, @Nullable Entity source) {
		BossDefinition def = BossBody.definition();
		if (def != null && effect.getEffect().unwrapKey().filter(key -> def.immunity().effects().contains(key.identifier())).isPresent()) {
			return null;
		}
		if (source == boss || effect.getEffect().value().getCategory() != MobEffectCategory.HARMFUL) {
			return effect;
		}
		if (shifting(boss) || !RaidTeams.fighting(boss.level().getServer()) || effect.is(MobEffects.LEVITATION)) {
			return null;
		}
		String lasting = lasting(effect.getEffect());
		if (lasting != null && now < CONTROL.getOrDefault(lasting, 0)) {
			return null;
		}
		String kind = kind(effect.getEffect());
		if (kind == null) {
			return effect;
		}
		int ticks = controlTicks(boss, kind, effect.getDuration());
		int level = Math.max(0, Math.round((effect.getAmplifier() + 1) * CONTROL_SCALE) - 1);
		return ticks <= 0 ? null : new MobEffectInstance(effect.getEffect(), ticks, level, effect.isAmbient(), effect.isVisible(),
				effect.showIcon());
	}

	// ---- 밀치기·끌기 ----

	/** 보스 자신의 스킬이 보스를 움직이는 동안만 속도 패킷을 보낼 수 있다 */
	public static void move(Runnable action) {
		boolean before = moving;
		moving = true;
		try {
			action.run();
		} finally {
			moving = before;
		}
	}

	/** 보스 자신의 tick(걷기·중력) */
	public static void own(Runnable tick) {
		ticking = true;
		try {
			tick.run();
		} finally {
			ticking = false;
		}
	}

	/** 해일·지진처럼 남이 직접 넣은 속도인지. 멈추거나 느려지는 것은 받는다 */
	public static boolean blocksMotion(Entity entity, Vec3 motion) {
		return entity instanceof ServerPlayer && !ticking && immovable(entity) && motion.lengthSqr() > entity.getDeltaMovement().lengthSqr();
	}

	/** 중력장처럼 끌어당기는 힘(매 tick). 보스는 끌리지 않고 그동안 느려지기만 한다({@link BossDefinition#pullSlow}) */
	public static void drag(LivingEntity target, Vec3 motion) {
		if (isBoss(target)) {
			pulledUntil = now + 2;
			return;
		}
		target.setDeltaMovement(motion);
		target.needsSync = true;
	}

	static boolean pulled() {
		return now < pulledUntil && now >= shiftUntil;
	}

	/** from에서 바깥으로 날린다. 밀치기 저항을 보지 않고, 떨어져도 다치지 않는다 */
	public static void fling(LivingEntity target, Vec3 from, double out, double up) {
		if (RespawnGuard.active(target)) {
			return;
		}
		Vec3 away = target.position().subtract(from).multiply(1, 0, 1);
		away = away.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : away.normalize();
		target.setDeltaMovement(away.x * out, up, away.z * out);
		target.needsSync = true;
		if (target instanceof ServerPlayer player) {
			FallGuard.protect(player);
			player.connection.send(new ClientboundSetEntityMotionPacket(player));
		}
	}

	/** 보스의 공격에 맞아 from에서 밀려난다. 밀치기 저항만큼 줄고, 이미 더 세게 밀려나는 중이면 그대로 */
	public static void push(LivingEntity target, Vec3 from, double out, double up) {
		double scale = 1 - Math.clamp(target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0, 1);
		Vec3 away = target.position().subtract(from).multiply(1, 0, 1);
		if (scale <= 0 || RespawnGuard.active(target) || away.lengthSqr() < 1e-4 || target.getDeltaMovement().horizontalDistance() >= out * scale) {
			return;
		}
		away = away.normalize().scale(out * scale);
		target.setDeltaMovement(away.x, Math.max(target.getDeltaMovement().y, up * scale), away.z);
		target.needsSync = true;
		if (target instanceof ServerPlayer player) {
			player.connection.send(new ClientboundSetEntityMotionPacket(player));
		}
	}

	// ---- 페이즈 전환 ----

	/** 하던 공격과 걸려 있던 디버프를 모두 지우고 ticks 동안 무적. 그동안 아무 행동도 할 수 없다 */
	static void shift(ServerPlayer boss, int ticks) {
		stunnedUntil = 0;
		slowedUntil = 0;
		pulledUntil = 0;
		shiftUntil = now + ticks;
		Telegraphs.cancel(boss);
		BossParts.cover();
		for (MobEffectInstance effect : List.copyOf(boss.getActiveEffects())) {
			if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
				boss.removeEffect(effect.getEffect());
			}
		}
		TimedModifiers.clearHarmful(boss);
		boss.clearFire();
		boss.setTicksFrozen(0);
	}

	static void endShift() {
		shiftUntil = 0;
	}

	public static boolean shifting(@Nullable Entity entity) {
		return now < shiftUntil && isBoss(entity);
	}

	/** 기절했거나 페이즈가 바뀌는 중: 새 공격을 할 수 없고 하던 공격도 멈춘다 */
	public static boolean halted(ServerPlayer boss) {
		return stunned(boss) || shifting(boss);
	}

	public static boolean immovable(Entity entity) {
		return !moving && isBoss(entity);
	}

	/** 플레이어는 자기 클라이언트가 움직이므로, 남이 준 속도는 이 패킷으로만 전해진다 */
	public static boolean blocksMotion(ServerPlayer receiver, Packet<?> packet) {
		return packet instanceof ClientboundSetEntityMotionPacket motion && motion.id() == receiver.getId() && immovable(receiver);
	}
}
