package com.mayhem.combat;

import com.mayhem.Mayhem;
import com.mayhem.augment.ModAttributes;
import com.mayhem.fx.SkillFx;
import com.mayhem.item.ModItems;
import com.mayhem.item.StaffItem;
import com.mayhem.ServerMemory;
import com.mayhem.skill.ModSounds;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 지팡이({@link StaffItem})가 쏘는 마법 미사일(2026-12-26, 수치 임시): 중력 없이 곧게 날아가 {@link #RANGE}칸에서 흩어진다.
 * 증강 피해로 주므로 스킬 피해 증가와 치명타를 받고, 화살이 아니라서 활 증강은 붙지 않는다.
 * 보스에게는 투사체 감소 없이 맞은 부위 배율만 적용된다(BossParts).
 */
public class MagicMissile extends Projectile {
	public static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Mayhem.id("magic_missile"));
	public static final EntityType<MagicMissile> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY,
			EntityType.Builder.<MagicMissile>of(MagicMissile::new, MobCategory.MISC).sized(0.3F, 0.3F).noSave()
					.clientTrackingRange(6).updateInterval(20).build(KEY));
	public static final float DAMAGE = 8;
	public static final double RANGE = 20;
	/** tick당 칸 */
	public static final double SPEED = 2;
	/** 맞았을 때의 SkillFx: 뒤에 색 번호가 붙는다 */
	public static final String BURST = "arcane_burst_";

	private static final EntityDataAccessor<Boolean> CHRONO = SynchedEntityData.defineId(MagicMissile.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Float> POWER = SynchedEntityData.defineId(MagicMissile.class, EntityDataSerializers.FLOAT);

	/** 시간의 메아리: 적중한 뒤 되풀이될 때까지 */
	public static final int ECHO_DELAY = 20;

	private record Echo(MagicMissile missile, ServerPlayer owner, LivingEntity target, Vec3 offset, float amount, int at) {
	}

	private static final List<Echo> ECHOES = ServerMemory.list();

	private ItemStack staff = ItemStack.EMPTY;
	private double travelled;

	public MagicMissile(EntityType<? extends MagicMissile> type, Level level) {
		super(type, level);
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> echo(server.getTickCount()));
	}

	/** @param power 모은 정도 0~1 */
	public static void shoot(ServerPlayer player, ItemStack staff, float power) {
		MagicMissile missile = new MagicMissile(TYPE, player.level());
		missile.setOwner(player);
		missile.staff = staff.copy();
		missile.entityData.set(CHRONO, staff.is(ModItems.CHRONO_STAFF));
		missile.entityData.set(POWER, power);
		Vec3 look = player.getViewVector(1);
		Vec3 eye = player.getEyePosition();
		missile.setPos(eye.x, eye.y - 0.15, eye.z);
		missile.setDeltaMovement(look.scale(SPEED));
		player.level().addFreshEntity(missile);
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.SKILL_STAFF_SHOOT, SoundSource.PLAYERS,
				0.5F + 0.5F * power, 1);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(CHRONO, false);
		builder.define(POWER, 1F);
	}

	public boolean chrono() {
		return entityData.get(CHRONO);
	}

	public float power() {
		return entityData.get(POWER);
	}

	/** 꼬리·폭발 입자 색: 원소술사는 주황과 하늘색을 번갈아, 시공술사는 보라색 */
	public static int color(boolean chrono, int i) {
		return chrono ? i % 2 == 0 ? 0xB45CFF : 0x7A3CF0 : i % 2 == 0 ? 0xFF8A2A : 0x62CFFF;
	}

	@Override
	public ItemStack getWeaponItem() {
		return staff;
	}

	/** 클라이언트는 누가 아군인지 모르므로 블록에만 막히고, 맞은 것은 서버가 지운다 */
	@Override
	protected boolean canHitEntity(Entity target) {
		return !level().isClientSide() && target instanceof LivingEntity living && super.canHitEntity(target)
				&& (!(getOwner() instanceof ServerPlayer owner) || Targets.canHit(owner, living));
	}

	@Override
	public void tick() {
		super.tick();
		double left = RANGE - travelled;
		Vec3 step = getDeltaMovement();
		boolean last = step.length() >= left - 1.0E-6;
		if (last) {
			step = step.normalize().scale(left);
			setDeltaMovement(step);
		}
		HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
		Vec3 from = position();
		if (hit.getType() == HitResult.Type.MISS) {
			setPos(from.add(step));
			travelled += step.length();
			trail(from, step);
			if (last) {
				fade();
			}
			return;
		}
		setPos(hit.getLocation());
		if (level().isClientSide()) {
			discard();
		} else if (hitTargetOrDeflectSelf(hit) == ProjectileDeflection.NONE) {
			burst();
		}
	}

	@Override
	protected void onHitEntity(EntityHitResult hit) {
		super.onHitEntity(hit);
		if (getOwner() instanceof ServerPlayer owner && hit.getEntity() instanceof LivingEntity target) {
			boolean hurt = AugmentDamage.dealAs("magic_missile", owner, target, damageSources().thrown(this, owner), DAMAGE * power(), true);
			float echo = (float) ModAttributes.value(owner, ModAttributes.TIME_ECHO);
			if (hurt && echo > 0) {
				ECHOES.add(new Echo(this, owner, target, position().subtract(target.position()), DAMAGE * power() * echo,
						owner.level().getServer().getTickCount() + ECHO_DELAY));
			}
		}
	}

	/** 때가 된 메아리를 같은 자리에 되풀이한다. 메아리는 다시 메아리치지 않는다 */
	static void echo(int now) {
		List<Echo> due = ECHOES.stream().filter(echo -> echo.at() <= now).toList();
		ECHOES.removeAll(due);
		for (Echo echo : due) {
			LivingEntity target = echo.target();
			ServerPlayer owner = echo.owner();
			if (owner.isRemoved() || !target.isAlive() || target.isRemoved() || target.level() != owner.level()) {
				continue;
			}
			Vec3 at = target.position().add(echo.offset());
			echo.missile().setPos(at);
			AugmentDamage.dealAs("magic_missile", owner, target, target.damageSources().thrown(echo.missile(), owner), echo.amount(), true);
			SkillFx.spawn(owner.level(), at, BURST + 1, 0.8F, 9, null);
			owner.level().playSound(null, at.x, at.y, at.z, ModSounds.SKILL_STAFF_HIT, SoundSource.PLAYERS, 0.6F, 1.4F);
		}
	}

	private void trail(Vec3 from, Vec3 step) {
		if (level().isClientSide()) {
			for (int i = 0; i < 4; i++) {
				Vec3 at = from.add(step.scale(i / 4.0));
				level().addParticle(new DustParticleOptions(color(chrono(), tickCount + i), 0.3F + 0.3F * power()), at.x + (random.nextDouble() - 0.5) * 0.15,
						at.y + 0.15 + (random.nextDouble() - 0.5) * 0.15, at.z + (random.nextDouble() - 0.5) * 0.15, 0, 0, 0);
			}
		}
	}

	private void sparks(int count, double spread) {
		if (level() instanceof ServerLevel level) {
			for (int i = 0; i < 2; i++) {
				level.sendParticles(new DustParticleOptions(color(chrono(), i), 0.6F), getX(), getY() + 0.15, getZ(), count, spread, spread, spread, 0);
			}
		}
	}

	/** 사거리 끝: 터지지 않고 흩어진다 */
	private void fade() {
		sparks(6, 0.2);
		discard();
	}

	private void burst() {
		ServerLevel level = (ServerLevel) level();
		// 맞은 면에 묻히지 않게 온 쪽으로 조금 뺀다
		Vec3 at = position().add(0, 0.15, 0).subtract(getDeltaMovement().normalize().scale(0.3));
		SkillFx.spawn(level, at, BURST + (chrono() ? 1 : 0), 0.6F + 0.6F * power(), 9, null);
		sparks(3, 0.35);
		level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 4, 0.1, 0.1, 0.1, 0.08);
		level.playSound(null, at.x, at.y, at.z, ModSounds.SKILL_STAFF_HIT, SoundSource.PLAYERS, 0.5F + 0.5F * power(), 1);
		discard();
	}
}
