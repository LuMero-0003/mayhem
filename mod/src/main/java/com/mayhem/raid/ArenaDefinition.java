package com.mayhem.raid;

import com.mayhem.Mayhem;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;

/**
 * 전투맵 좌표({@code data/<ns>/mayhem/boss_arena/<id>.json}, 생성기 {@code mod/tools/gen_boss_arenas.py}). 모두 맵 모서리 기준.
 * boss·camps·chests는 서 있을 빈칸, pillars는 기둥 밑동 가운데, floor는 바닥 윗면, buildHeight는 블록을 놓을 수 있는 가장 높은 y.
 */
public record ArenaDefinition(Vec3i size, BlockPos boss, List<BlockPos> camps, List<BlockPos> chests, List<BlockPos> pillars,
		int floor, int buildHeight) {
	public static final ResourceKey<Registry<ArenaDefinition>> KEY = ResourceKey.createRegistryKey(Mayhem.id("boss_arena"));
	public static final Codec<ArenaDefinition> CODEC = RecordCodecBuilder.create(i -> i.group(
			Vec3i.CODEC.fieldOf("size").forGetter(ArenaDefinition::size),
			BlockPos.CODEC.fieldOf("boss").forGetter(ArenaDefinition::boss),
			BlockPos.CODEC.listOf().fieldOf("camps").forGetter(ArenaDefinition::camps),
			BlockPos.CODEC.listOf().fieldOf("chests").forGetter(ArenaDefinition::chests),
			BlockPos.CODEC.listOf().optionalFieldOf("pillars", List.of()).forGetter(ArenaDefinition::pillars),
			Codec.INT.fieldOf("floor").forGetter(ArenaDefinition::floor),
			Codec.INT.fieldOf("build_height").forGetter(ArenaDefinition::buildHeight)
	).apply(i, ArenaDefinition::new));

	public static void register() {
		DynamicRegistries.registerReloadable(KEY, CODEC);
	}

	public static Optional<ArenaDefinition> get(MinecraftServer server, Identifier id) {
		return server.reloadableRegistries().lookup().lookupOrThrow(KEY).get(ResourceKey.create(KEY, id)).map(Holder::value);
	}
}
