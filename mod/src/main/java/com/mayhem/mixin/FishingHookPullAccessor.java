package com.mayhem.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 낚싯줄로 끄는 힘(테스트에서 직접 부른다) */
@Mixin(FishingHook.class)
public interface FishingHookPullAccessor {
	@Invoker("pullEntity")
	void mayhem$pullEntity(Entity entity);
}
