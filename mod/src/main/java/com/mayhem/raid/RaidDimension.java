package com.mayhem.raid;

import com.mayhem.Mayhem;
import com.mayhem.mixin.RangedAttributeAccessor;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;

/** 보스전 전용 빈 차원(data/mayhem/dimension/boss_arena.json)과 보스 체력 한도. */
public final class RaidDimension {
	public static final ResourceKey<Level> KEY = ResourceKey.create(Registries.DIMENSION, Mayhem.id("boss_arena"));
	/** 바닐라 한도 1024로는 인원 보정한 보스 체력(3100+)을 담을 수 없다. */
	private static final double MAX_HEALTH_CAP = 1_000_000;

	private RaidDimension() {
	}

	/** 공용 초기화에서 부른다: 클라이언트도 같은 한도를 써야 받은 체력을 자르지 않는다. */
	public static void register() {
		((RangedAttributeAccessor) Attributes.MAX_HEALTH.value()).mayhem$setMaxValue(MAX_HEALTH_CAP);
	}

	/** 서버에 차원이 없으면 null(데이터팩이 빠진 경우). */
	public static ServerLevel level(MinecraftServer server) {
		return server.getLevel(KEY);
	}
}