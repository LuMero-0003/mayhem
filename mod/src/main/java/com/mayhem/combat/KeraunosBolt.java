package com.mayhem.combat;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

/**
 * 케라우노스로 던진 번개({@link Keraunos}). 던진 삼지창을 상속해 삼지창 피해 계산(wild/Sailor: 기본 9 + 공격력 보너스)과
 * 화살 효과(튕김·유도·빙결 등, combat/Archery)를 그대로 받는다. 주울 수 없고 충성으로 돌아오지 않으며,
 * 대상이나 블록에 닿으면(튕기지 않으면) 그 자리에 낙뢰 + 충격파를 일으키고 사라진다.
 */
public class KeraunosBolt extends ThrownTrident {
	public static final int LIFETIME = 100;

	public KeraunosBolt(EntityType<? extends KeraunosBolt> type, Level level) {
		super(type, level);
		pickup = Pickup.DISALLOWED;
	}

	public KeraunosBolt(Level level, LivingEntity owner, ItemStack weapon) {
		this(Keraunos.BOLT_TYPE, level);
		setOwner(owner);
		setPos(owner.getX(), owner.getEyeY() - 0.1, owner.getZ());
		setPickupItemStack(weapon.copyWithCount(1));
	}

	@Override
	public void tick() {
		super.tick();
		if (level() instanceof ServerLevel level && !isRemoved()) {
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY(), getZ(), 4, 0.08, 0.08, 0.08, 0.02);
			level.sendParticles(ParticleTypes.END_ROD, getX(), getY(), getZ(), 1, 0, 0, 0, 0);
			if (tickCount > LIFETIME) {
				discard();
			}
		}
	}

	@Override
	protected void onHitEntity(EntityHitResult hit) {
		super.onHitEntity(hit);
		if (level() instanceof ServerLevel level) {
			Keraunos.strike(level, this, hit.getEntity().position());
			discard();
		}
	}

	@Override
	protected void onHitBlock(BlockHitResult hit) {
		super.onHitBlock(hit);
		// 튕기는 번개(화살 튕김 증강)는 블록에서 튕겨 계속 날아간다
		if (level() instanceof ServerLevel level && isInGround() && !isRemoved()) {
			Keraunos.strike(level, this, hit.getLocation());
			discard();
		}
	}

	@Override
	protected boolean tryPickup(Player player) {
		return false;
	}

	@Override
	protected ItemStack getDefaultPickupItem() {
		return new ItemStack(com.mayhem.item.ModItems.KERAUNOS);
	}
}