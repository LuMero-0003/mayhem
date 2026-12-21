package com.mayhem.combat;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 던진 도끼({@link AxeThrow}). 판정 크기 1×1(2026-12-13, 잘 빗나가서 키움). 맞으면 피해와 타격음을 낸다.
 * 2026-12-21: 삼지창처럼 블록에 박힌 채 남고(대상을 맞히면 그 자리에서 떨어져 바닥에 박힘), 박힌 도끼는 던진 사람이 닿으면
 * 줍는다(배틀로얄은 {@link AxeThrow#BR_RELEASE_TICKS} 뒤 누구나). 던진 사람의 화면에서만 발광(클라이언트 MinecraftGlowingMixin).
 * 풀·꽃 등 충돌하지 않는 블록은 그대로 지나간다(바닐라 COLLIDER 판정). 부메랑 도끼는 블록에 {@link #BOOMERANG_PAUSE} tick 박혔다가
 * 돌아오는 소리와 함께 돌아온다. 보조 손에서 던진 도끼는 주울 때도 보조 손으로 돌아간다.
 * 렌더러는 클라이언트 ThrownAxeRenderer(날아가는 동안 회전, 박히면 날이 진행 방향).
 */
public class ThrownAxe extends ThrowableItemProjectile {
	private float damage;
	/** 부메랑 도끼(2026-12-13): 맞은 뒤 주인에게 돌아오는 중. 돌아오는 길에 맞힌 대상은 한 번씩 */
	private boolean returning;
	private static final net.minecraft.network.syncher.EntityDataAccessor<Boolean> RETURNING =
			net.minecraft.network.syncher.SynchedEntityData.defineId(ThrownAxe.class,
					net.minecraft.network.syncher.EntityDataSerializers.BOOLEAN);
	/** 블록에 박혔다(위치·방향 고정, 주울 수 있음) */
	private static final net.minecraft.network.syncher.EntityDataAccessor<Boolean> STUCK =
			net.minecraft.network.syncher.SynchedEntityData.defineId(ThrownAxe.class,
					net.minecraft.network.syncher.EntityDataSerializers.BOOLEAN);
	private int returnTicks;
	private final java.util.Set<Entity> returnHits = new java.util.HashSet<>();
	/** 이미 대상을 맞혔다: 떨어지는 동안 다른 대상을 맞히지 않는다 */
	private boolean spent;
	private BlockPos stuckIn;
	/** 박힌 뒤 흐른 tick(배틀로얄에서 누구나 주울 수 있게 되는 시점) */
	private int stuckTicks;
	/** 부메랑으로 돌아올 손(바이킹: 보조 손에서 던진 도끼는 보조 손으로) */
	private net.minecraft.world.InteractionHand returnHand = net.minecraft.world.InteractionHand.MAIN_HAND;

	/** 부메랑 도끼가 블록에 박힌 뒤 돌아오기까지 남은 tick(2026-12-21: 박히는 소리·돌아오는 소리가 들리게) */
	private int returnDelay;
	public static final int BOOMERANG_PAUSE = 6;

	public void setReturnHand(net.minecraft.world.InteractionHand hand) {
		this.returnHand = hand;
	}

	public ThrownAxe(EntityType<? extends ThrownAxe> type, Level level) {
		super(type, level);
	}

	public ThrownAxe(Level level, LivingEntity owner, ItemStack axe, float damage) {
		super(AxeThrow.TYPE, owner, level, axe);
		this.damage = damage;
	}

	@Override
	protected Item getDefaultItem() {
		return Items.IRON_AXE;
	}

	@Override
	protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(RETURNING, false);
		builder.define(STUCK, false);
	}

	public boolean isStuck() {
		return entityData.get(STUCK);
	}

	@Override
	public void tick() {
		if (isStuck()) {
			baseTick();
			if (level() instanceof ServerLevel level) {
				stuckTicks++;
				if (returnDelay > 0 && --returnDelay == 0) {
					// 부메랑 도끼: 잠깐 박혀 있다가 돌아온다
					entityData.set(STUCK, false);
					startReturn();
					return;
				}
				if (stuckIn == null || level.getBlockState(stuckIn).getCollisionShape(level, stuckIn).isEmpty()) {
					// 박힌 블록이 사라지면 다시 떨어진다
					entityData.set(STUCK, false);
					setNoGravity(false);
					noPhysics = false;
					spent = true;
				}
			}
			return;
		}
		if (level().isClientSide() && entityData.get(RETURNING)) {
			// 클라이언트: 돌아오는 도끼는 중력·충돌 없이 서버가 보낸 속도로만 움직인다
			baseTick();
			setPos(position().add(getDeltaMovement()));
			return;
		}
		if (!returning) {
			super.tick();
			return;
		}
		baseTick();
		if (!(level() instanceof ServerLevel level) || !(getOwner() instanceof ServerPlayer owner)
				|| owner.level() != level || !owner.isAlive()) {
			fall();
			return;
		}
		Vec3 to = owner.getEyePosition().subtract(0, 0.4, 0).subtract(position());
		if (to.length() < 1.5 || ++returnTicks > 100) {
			giveBack(owner);
			discard();
			return;
		}
		Vec3 motion = to.normalize().scale(Math.min(1.6, to.length()));
		setDeltaMovement(motion);
		needsSync = true;
		for (Entity target : level.getEntities(this, getBoundingBox().expandTowards(motion).inflate(0.4),
				e -> e instanceof LivingEntity living && living.isAlive() && e != owner && !returnHits.contains(e)
						&& !owner.getUUID().equals(com.mayhem.pet.TamerBonus.owner(living)))) {
			returnHits.add(target);
			// 나갈 때 맞은 대상도 돌아올 때 다시 맞게: 첫 적중의 무적 시간을 지운다
			((LivingEntity) target).damageCooldownTime = 0;
			target.setInvulnerableTime(0);
			hitTarget(level, target);
		}
		setPos(position().add(motion));
	}

	/** 주인에게 돌려준다: 보조 손에서 던진 도끼는 보조 손이 비어 있으면 보조 손으로(부메랑이 아니어도, 2026-12-21) */
	private void giveBack(ServerPlayer owner) {
		if (returnHand == net.minecraft.world.InteractionHand.OFF_HAND && owner.getOffhandItem().isEmpty()) {
			owner.setItemInHand(returnHand, getItem().copy());
		} else {
			com.mayhem.augment.ItemGrants.give(owner, getItem().copy());
		}
	}

	public boolean isReturning() {
		return returning;
	}

	/** 결계 등에 막혔을 때: 부메랑 도끼면 돌아가고 아니면 그 자리에서 떨어진다 */
	public void stop() {
		if (!startReturn()) {
			fall();
		}
	}

	/** 그 자리에서 아래로 떨어져 바닥에 박힌다(대상을 더 맞히지 않음) */
	private void fall() {
		returning = false;
		entityData.set(RETURNING, false);
		spent = true;
		noPhysics = false;
		setNoGravity(false);
		setDeltaMovement(getDeltaMovement().multiply(-0.01, 0, -0.01));
		needsSync = true;
	}

	private void hitTarget(ServerLevel level, Entity target) {
		if (target.hurtServer(level, damageSources().thrown(this, getOwner()), damage)) {
			level.playSound(null, target.getX(), target.getY(), target.getZ(), com.mayhem.skill.ModSounds.SKILL_AXE_HIT,
					net.minecraft.sounds.SoundSource.PLAYERS, 1F, 0.9F + random.nextFloat() * 0.2F);
			level.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, target.getX(), target.getY(0.6),
					target.getZ(), 8, 0.3, 0.3, 0.3, 0.2);
		}
	}

	/** 부메랑 도끼 속성이 있는 주인이면 돌아오기 시작한다 */
	private boolean startReturn() {
		if (returning || !(getOwner() instanceof ServerPlayer owner)
				|| com.mayhem.augment.ModAttributes.value(owner, com.mayhem.augment.ModAttributes.BOOMERANG_AXE) <= 0) {
			return false;
		}
		returning = true;
		entityData.set(RETURNING, true);
		noPhysics = true;
		setNoGravity(true);
		level().playSound(null, getX(), getY(), getZ(), net.minecraft.sounds.SoundEvents.TRIDENT_RETURN,
				net.minecraft.sounds.SoundSource.PLAYERS, 1F, 1.2F);
		return true;
	}

	@Override
	protected void onHitEntity(EntityHitResult hit) {
		super.onHitEntity(hit);
		if (level() instanceof ServerLevel level && hit.getEntity() != getOwner()) {
			hitTarget(level, hit.getEntity());
		}
	}

	@Override
	protected boolean canHitEntity(Entity entity) {
		return !spent && entity != getOwner() && super.canHitEntity(entity);
	}

	@Override
	protected void onHit(HitResult hit) {
		if (returning || isStuck()) {
			return;
		}
		super.onHit(hit);
		if (level() instanceof ServerLevel && !isRemoved() && hit.getType() == HitResult.Type.ENTITY && !startReturn()) {
			fall();
		}
	}

	@Override
	protected void onHitBlock(BlockHitResult hit) {
		super.onHitBlock(hit);
		if (returning || isStuck() || !(level() instanceof ServerLevel)) {
			return;
		}
		stick(hit);
		if (getOwner() instanceof ServerPlayer owner
				&& com.mayhem.augment.ModAttributes.value(owner, com.mayhem.augment.ModAttributes.BOOMERANG_AXE) > 0) {
			returnDelay = BOOMERANG_PAUSE;
		}
	}

	/** 블록에 박는다: 날 가운데가 맞은 면 바로 안쪽에 오게 */
	private void stick(BlockHitResult hit) {
		Vec3 motion = getDeltaMovement();
		Vec3 dir = motion.lengthSqr() < 1.0E-6 ? new Vec3(0, -1, 0) : motion.normalize();
		updateRotation();
		Vec3 at = hit.getLocation().subtract(dir.scale(0.3)).subtract(0, 0.25, 0);
		setPos(at);
		setDeltaMovement(Vec3.ZERO);
		setNoGravity(true);
		noPhysics = true;
		spent = true;
		stuckIn = hit.getBlockPos();
		stuckTicks = 0;
		entityData.set(STUCK, true);
		needsSync = true;
		level().playSound(null, getX(), getY(), getZ(), net.minecraft.sounds.SoundEvents.TRIDENT_HIT_GROUND,
				net.minecraft.sounds.SoundSource.PLAYERS, 1F, 1.1F);
	}

	@Override
	public void playerTouch(Player player) {
		if (!isStuck() || !(player instanceof ServerPlayer picker) || !picker.isAlive() || picker.isSpectator()) {
			return;
		}
		if (picker == getOwner()) {
			giveBack(picker);
			discard();
		} else if (released(picker) && picker.getInventory().add(getItem().copy())) {
			discard();
		}
	}

	/** 다른 사람이 주울 수 있나: 배틀로얄에서 박힌 지 {@link AxeThrow#BR_RELEASE_TICKS} 뒤 */
	private boolean released(ServerPlayer picker) {
		return stuckTicks >= AxeThrow.BR_RELEASE_TICKS && com.mayhem.game.GameState.get(picker.level().getServer()).battleRoyale();
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putFloat("damage", damage);
		output.putBoolean("spent", spent);
		output.putBoolean("off_hand", returnHand == net.minecraft.world.InteractionHand.OFF_HAND);
		if (isStuck() && stuckIn != null) {
			output.putLong("stuck_in", stuckIn.asLong());
			output.putInt("stuck_ticks", stuckTicks);
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		damage = input.getFloatOr("damage", 1F);
		spent = input.getBooleanOr("spent", false);
		returnHand = input.getBooleanOr("off_hand", false) ? net.minecraft.world.InteractionHand.OFF_HAND
				: net.minecraft.world.InteractionHand.MAIN_HAND;
		input.getLong("stuck_in").ifPresent(pos -> {
			stuckIn = BlockPos.of(pos);
			stuckTicks = input.getIntOr("stuck_ticks", 0);
			entityData.set(STUCK, true);
			setNoGravity(true);
			noPhysics = true;
		});
	}
}
