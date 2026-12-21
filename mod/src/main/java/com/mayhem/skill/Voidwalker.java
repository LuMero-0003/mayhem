package com.mayhem.skill;

import com.mayhem.ServerMemory;
import com.mayhem.augment.BuffTimers;
import com.mayhem.augment.ModAttributes;
import com.mayhem.combat.Targets;
import com.mayhem.fx.SkillFx;
import com.mayhem.game.GameState;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 공허술사 시너지·증강(2026-12-14).
 * <ul>
 * <li>{@code pearl_safe}: 엔더 진주 피해 없음. {@code pearl_cooldown_cut}: 진주 재사용 대기 감소(바닐라 1초).</li>
 * <li>{@link #onTeleport}: 순간이동 스킬·그림자 밟기·되감기·공허 걸음·엔더 진주가 부른다. BuffTimers "teleport"(scaled source
 * teleported), {@code teleport_guard}(2초 동안 받는 피해 감소, {@link com.mayhem.combat.NewDamageMods}), {@code teleport_well}(도착 지점
 * 0.5초 미니 중력장).</li>
 * <li>2026-12-20 재설계: 2 영원의 엔더진주(귀속·안 줄어듦 {@code mayhem:infinite}·재사용 30초 = 바닐라 use_cooldown, 던진 사람 피해 없음),
 * 3 {@code teleport_strike}(순간이동 뒤 {@link #STRIKE_TICKS} 안 첫 공격 피해 +배율), 4 {@code void_burst}(도착 지점 공허 폭발),
 * 5 {@code teleport_cooldown_cut}(SkillService.TELEPORT_SKILLS).</li>
 * <li>{@code void_step}: 웅크린 채 점프하면 시선 방향 4칸 순간이동(재사용 {@link #VOID_STEP_COOLDOWN}).</li>
 * <li>{@code black_hole_arrow}: 내 화살이 맞은 곳에 1초 미니 중력장(재사용 {@link #ARROW_WELL_COOLDOWN}).</li>
 * </ul>
 */
public final class Voidwalker {
	public static final int PEARL_COOLDOWN = 20;
	public static final int GUARD_TICKS = 40;
	public static final int VOID_STEP_COOLDOWN = 160;
	public static final int ARROW_WELL_COOLDOWN = 200;
	public static final double WELL_RADIUS = 4;
	public static final int STRIKE_TICKS = 40;
	public static final double BURST_RADIUS = 3;
	public static final float BURST_DAMAGE = 4;
	public static final int BURST_COOLDOWN = 60;

	private record MiniWell(UUID owner, ServerLevel level, Vec3 center, int end) {
	}

	private static final List<MiniWell> WELLS = ServerMemory.list();
	private static final List<ServerPlayer> PEARL_COOLDOWNS = ServerMemory.list();
	private static final Map<UUID, Boolean> JUMP_WAS = ServerMemory.map();
	private static final Map<UUID, Integer> VOID_STEP_AT = ServerMemory.map();
	/** 마지막으로 땅에 있던 서버 tick: 점프 입력이 처리될 때는 이동 패킷으로 이미 땅을 떠나 있다. */
	private static final Map<UUID, Integer> GROUND_AT = ServerMemory.map();
	private static final int GROUND_GRACE = 4;
	private static final Map<UUID, Integer> ARROW_WELL_AT = ServerMemory.map();
	/** 날아가는 영원의 엔더진주 */
	private static final java.util.Set<ThrownEnderpearl> ETERNAL = ServerMemory.set();
	/** 순간이동 뒤 첫 공격을 이미 쓴 순간이동 tick */
	private static final Map<UUID, Integer> STRIKE_USED = ServerMemory.map();
	private static final Map<UUID, Integer> BURST_AT = ServerMemory.map();

	private Voidwalker() {
	}

	public static void register() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (entity instanceof ServerPlayer player && source.is(DamageTypes.ENDER_PEARL)) {
				onTeleport(player);
				return ModAttributes.value(player, ModAttributes.PEARL_SAFE) <= 0 && !eternalLanding(player);
			}
			return true;
		});
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof ThrownEnderpearl pearl && pearl.getOwner() instanceof ServerPlayer player
					&& pearl.getItem().has(com.mayhem.item.ModItems.INFINITE)) {
				returnEternal(player, pearl);
			}
			if (entity instanceof ThrownEnderpearl pearl && pearl.getOwner() instanceof ServerPlayer player
					&& ModAttributes.value(player, ModAttributes.PEARL_COOLDOWN_CUT) > 0) {
				// 바닐라가 use 뒤에 재사용 대기를 덮어쓰므로 tick 끝에 다시 건다
				PEARL_COOLDOWNS.add(player);
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(Voidwalker::tick);
	}

	private static void tick(MinecraftServer server) {
		for (ServerPlayer player : PEARL_COOLDOWNS) {
			double cut = Math.min(1, ModAttributes.value(player, ModAttributes.PEARL_COOLDOWN_CUT));
			ItemStack pearl = new ItemStack(Items.ENDER_PEARL);
			player.getCooldowns().removeCooldown(player.getCooldowns().getCooldownGroup(pearl));
			int ticks = (int) Math.round(PEARL_COOLDOWN * (1 - cut));
			if (ticks > 0) {
				player.getCooldowns().addCooldown(pearl, ticks);
			}
		}
		PEARL_COOLDOWNS.clear();
		ETERNAL.removeIf(ThrownEnderpearl::isRemoved);
		for (EternalReturn entry : ETERNAL_RETURNS) {
			giveBack(entry.player(), entry.hand(), entry.stack());
		}
		ETERNAL_RETURNS.clear();
		int now = server.getTickCount();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			voidStep(player, now);
		}
		WELLS.removeIf(well -> tickWell(server, well, now));
	}

	private record EternalReturn(ServerPlayer player, net.minecraft.world.InteractionHand hand, ItemStack stack) {
	}

	/** 이번 tick에 던진 영원의 엔더진주: 바닐라가 손의 진주를 줄인 뒤(tick 끝)에 돌려준다 */
	private static final java.util.List<EternalReturn> ETERNAL_RETURNS = com.mayhem.ServerMemory.list();

	/**
	 * 영원의 엔더진주: 던지면 같은 아이템을 던진 손으로 돌려준다(손이 차 있으면 인벤토리). 재사용 대기는 아이템의 use_cooldown.
	 * 진주가 생기는 순간에는 바닐라가 아직 손의 진주를 줄이기 전이라 tick 끝에 돌려준다(2026-12-21: 주 손에서 던지면
	 * 보조 손으로 옮겨지던 문제).
	 */
	private static void returnEternal(ServerPlayer player, ThrownEnderpearl pearl) {
		ETERNAL.add(pearl);
		ItemStack back = pearl.getItem().copyWithCount(1);
		var hand = player.getMainHandItem().is(Items.ENDER_PEARL) || !player.getOffhandItem().is(Items.ENDER_PEARL)
				? net.minecraft.world.InteractionHand.MAIN_HAND : net.minecraft.world.InteractionHand.OFF_HAND;
		ETERNAL_RETURNS.add(new EternalReturn(player, hand, back));
	}

	private static void giveBack(ServerPlayer player, net.minecraft.world.InteractionHand hand, ItemStack back) {
		if (player.isRemoved()) {
			return;
		}
		if (player.getItemInHand(hand).isEmpty()) {
			player.setItemInHand(hand, back);
		} else {
			com.mayhem.augment.ItemGrants.give(player, back);
		}
	}

	/** 진주 피해 순간: 이 플레이어의 영원의 엔더진주가 바로 옆에서 터지는 중인가 */
	private static boolean eternalLanding(ServerPlayer player) {
		return ETERNAL.stream().anyMatch(p -> !p.isRemoved() && p.getOwner() == player && p.distanceToSqr(player) <= 9);
	}

	/** 모든 순간이동 뒤 */
	public static void onTeleport(ServerPlayer player) {
		BuffTimers.mark(player, "teleport");
		if (ModAttributes.value(player, ModAttributes.TELEPORT_WELL) > 0) {
			miniWell(player, player.position().add(0, 1, 0), 10);
		}
		if (ModAttributes.value(player, ModAttributes.VOID_BURST) > 0) {
			voidBurst(player);
		}
	}

	/** 공허술사 4: 도착 지점에 공허 폭발(피해 + 실명 1초, 재사용 {@link #BURST_COOLDOWN}) */
	private static void voidBurst(ServerPlayer player) {
		ServerLevel level = player.level();
		int now = level.getServer().getTickCount();
		if (now < BURST_AT.getOrDefault(player.getUUID(), 0)) {
			return;
		}
		BURST_AT.put(player.getUUID(), now + BURST_COOLDOWN);
		Vec3 center = player.position().add(0, 1, 0);
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(BURST_RADIUS),
				e -> Targets.canHit(player, e) && e.distanceToSqr(player) <= BURST_RADIUS * BURST_RADIUS)) {
			com.mayhem.combat.AugmentDamage.dealAs("void_burst", player, e, level.damageSources().indirectMagic(player, player),
					BURST_DAMAGE, false);
			e.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.BLINDNESS, 20, 0), player);
		}
		level.sendParticles(ParticleTypes.REVERSE_PORTAL, center.x, center.y, center.z, 60, BURST_RADIUS * 0.4, 0.6, BURST_RADIUS * 0.4,
				0.15);
		level.sendParticles(ParticleTypes.SQUID_INK, center.x, center.y, center.z, 20, BURST_RADIUS * 0.3, 0.4, BURST_RADIUS * 0.3, 0.05);
		level.playSound(null, center.x, center.y, center.z, ModSounds.SKILL_GRAVITY_PULL, SoundSource.PLAYERS, 1F, 0.8F);
	}

	/** 공허술사 3: 순간이동 뒤 {@link #STRIKE_TICKS} 안 첫 공격 피해 배율(쓰면 그 순간이동에서는 끝) */
	public static float teleportStrike(ServerPlayer attacker) {
		double bonus = ModAttributes.value(attacker, ModAttributes.TELEPORT_STRIKE);
		int since = BuffTimers.ticksSince(attacker, "teleport");
		if (bonus <= 0 || since > STRIKE_TICKS) {
			return 1;
		}
		int teleportTick = attacker.level().getServer().getTickCount() - since;
		Integer used = STRIKE_USED.get(attacker.getUUID());
		if (used != null && used == teleportTick) {
			return 1;
		}
		STRIKE_USED.put(attacker.getUUID(), teleportTick);
		attacker.level().sendParticles(ParticleTypes.PORTAL, attacker.getX(), attacker.getY() + 1, attacker.getZ(), 20, 0.4, 0.6, 0.4, 0.3);
		return 1 + (float) bonus;
	}

	/** 짧은 미니 중력장: 반경 {@link #WELL_RADIUS} 안 대상을 끌어당긴다(피해 없음). */
	public static void miniWell(ServerPlayer owner, Vec3 center, int ticks) {
		ServerLevel level = owner.level();
		WELLS.add(new MiniWell(owner.getUUID(), level, center, level.getServer().getTickCount() + ticks));
		SkillFx.spawn(level, center, "gravity_well", (float) WELL_RADIUS * 0.5F, ticks, null);
		level.playSound(null, center.x, center.y, center.z, ModSounds.SKILL_GRAVITY_PULL, SoundSource.PLAYERS, 1F, 1.4F);
	}

	private static boolean tickWell(MinecraftServer server, MiniWell well, int now) {
		ServerPlayer owner = server.getPlayerList().getPlayer(well.owner());
		if (now >= well.end() || owner == null || owner.level() != well.level()) {
			return true;
		}
		for (LivingEntity e : well.level().getEntitiesOfClass(LivingEntity.class, new AABB(well.center(), well.center()).inflate(WELL_RADIUS),
				e -> Targets.canHit(owner, e) && e.getBoundingBox().getCenter().distanceToSqr(well.center()) <= WELL_RADIUS * WELL_RADIUS)) {
			Vec3 to = well.center().subtract(e.getBoundingBox().getCenter());
			double distance = to.length();
			if (distance > 0.3) {
				e.setDeltaMovement(e.getDeltaMovement().scale(0.5).add(to.normalize().scale(Math.min(distance, 0.45))));
				e.needsSync = true;
			}
		}
		well.level().sendParticles(ParticleTypes.REVERSE_PORTAL, well.center().x, well.center().y, well.center().z, 8, 0.6, 0.6, 0.6, 0.05);
		return false;
	}

	private static void voidStep(ServerPlayer player, int now) {
		boolean jump = player.getLastClientInput().jump();
		boolean was = Boolean.TRUE.equals(JUMP_WAS.put(player.getUUID(), jump));
		if (player.onGround()) {
			GROUND_AT.put(player.getUUID(), now);
		}
		boolean grounded = now - GROUND_AT.getOrDefault(player.getUUID(), now - GROUND_GRACE - 1) <= GROUND_GRACE;
		if (!jump || was || !player.getLastClientInput().shift() || !grounded
				|| ModAttributes.value(player, ModAttributes.VOID_STEP) <= 0 || player.isSpectator()
				|| !GameState.get(player.level().getServer()).allowsSkills()
				|| now < VOID_STEP_AT.getOrDefault(player.getUUID(), 0)) {
			return;
		}
		double blocks = ModAttributes.value(player, ModAttributes.VOID_STEP);
		if (Skills.get("teleport").run(new Skill.Context(player, (float) (blocks / Skills.TELEPORT_RANGE), null, 0))) {
			VOID_STEP_AT.put(player.getUUID(), now + VOID_STEP_COOLDOWN);
			player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.SKILL_VOID_STEP, SoundSource.PLAYERS, 0.8F,
					1F);
		}
	}

	/** AbstractArrowMixin: 화살이 블록·대상에 맞았을 때 */
	public static void onArrowHit(AbstractArrow arrow, Vec3 at) {
		if (!(arrow.getOwner() instanceof ServerPlayer player) || ModAttributes.value(player, ModAttributes.BLACK_HOLE_ARROW) <= 0
				|| !com.mayhem.combat.Archery.arrowEffects(arrow)) {
			return;
		}
		int now = player.level().getServer().getTickCount();
		if (now < ARROW_WELL_AT.getOrDefault(player.getUUID(), 0)) {
			return;
		}
		ARROW_WELL_AT.put(player.getUUID(), now + ARROW_WELL_COOLDOWN);
		miniWell(player, at, 20);
	}

	public static void clear(UUID player) {
		JUMP_WAS.remove(player);
		VOID_STEP_AT.remove(player);
		GROUND_AT.remove(player);
		ARROW_WELL_AT.remove(player);
		STRIKE_USED.remove(player);
		BURST_AT.remove(player);
	}
}
