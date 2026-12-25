package com.mayhem.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mayhem.raid.BossGuard;
import com.mayhem.raid.BossParts;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 보스전의 보스: 플레이어 히트박스 밖으로 나온 팔·머리도 조준과 투사체에 맞는다({@link BossParts}). */
@Mixin(ProjectileUtil.class)
public abstract class ProjectileUtilRaidBossMixin {
	@ModifyReturnValue(method = "getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;", at = @At("RETURN"))
	private static @Nullable EntityHitResult mayhem$aim(@Nullable EntityHitResult hit, Entity entity, Vec3 from, Vec3 to, AABB area,
			Predicate<Entity> filter, double range) {
		return mayhem$nearer(hit, BossParts.pick(entity.level(), entity, from, to, filter, 0), from);
	}

	@ModifyReturnValue(method = "getEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;F)Lnet/minecraft/world/phys/EntityHitResult;", at = @At("RETURN"))
	private static @Nullable EntityHitResult mayhem$projectile(@Nullable EntityHitResult hit, Level level, Entity entity, Vec3 from, Vec3 to,
			AABB area, Predicate<Entity> filter, float margin) {
		return mayhem$nearer(hit, BossParts.pick(level, entity, from, to, filter, margin), from);
	}

	@ModifyReturnValue(method = "getManyEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;FLnet/minecraft/world/level/ClipContext$Block;ZZ)Ljava/util/Collection;", at = @At("RETURN"))
	private static Collection<EntityHitResult> mayhem$many(Collection<EntityHitResult> hits, Level level, Entity entity, Vec3 from, Vec3 to,
			AABB area, Predicate<Entity> filter, float margin, ClipContext.Block block, boolean inside, boolean exact) {
		EntityHitResult part = BossParts.pick(level, entity, from, to, filter, margin);
		if (part == null) {
			return hits;
		}
		// 같은 보스가 두 번 맞지 않게 바꿔 넣는다
		List<EntityHitResult> out = new ArrayList<>(hits);
		out.removeIf(hit -> BossGuard.isBoss(hit.getEntity()));
		out.add(part);
		return out;
	}

	private static @Nullable EntityHitResult mayhem$nearer(@Nullable EntityHitResult hit, @Nullable EntityHitResult part, Vec3 from) {
		if (part == null || hit != null && hit.getLocation().distanceToSqr(from) <= part.getLocation().distanceToSqr(from)) {
			return hit;
		}
		return part;
	}
}
