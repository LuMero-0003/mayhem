package com.mayhem.raid;

import com.mayhem.Mayhem;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;

/** 보스 정의 레지스트리(/reload로 갱신, 서버 전용). 일반 증강과 섞이지 않는다. */
public final class BossRegistry {
	public static final ResourceKey<Registry<BossDefinition>> KEY = ResourceKey.createRegistryKey(Mayhem.id("boss"));

	private BossRegistry() {
	}

	public static void register() {
		DynamicRegistries.registerReloadable(KEY, BossDefinition.CODEC);
	}

	private static HolderLookup.RegistryLookup<BossDefinition> lookup(MinecraftServer server) {
		return server.reloadableRegistries().lookup().lookupOrThrow(KEY);
	}

	public static Optional<BossDefinition> get(MinecraftServer server, Identifier id) {
		return lookup(server).get(ResourceKey.create(KEY, id)).map(Holder::value);
	}

	public static List<Identifier> ids(MinecraftServer server) {
		return lookup(server).listElementIds().map(ResourceKey::identifier).sorted().toList();
	}
}
