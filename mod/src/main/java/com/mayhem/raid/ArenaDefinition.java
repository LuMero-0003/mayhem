package com.mayhem.raid;

import com.mayhem.Mayhem;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;

/**
 * 전투맵 좌표({@code data/<ns>/mayhem/boss_arena/<id>.json}, 생성기 {@code mod/tools/gen_boss_arenas.py}). 모두 맵 모서리 기준.
 * boss·camps·chests는 서 있을 빈칸, pillars는 기둥 밑동 가운데, floor는 바닥 윗면, rubble은 쓰러진 기둥 토막(돌진과 도약에 부서진다. 기둥은 돌진에만), buildHeight는 블록을 놓을 수 있는 가장 높은 y.
 * outer가 있으면 radius 밖이 막히지 않고 outer까지 공허다: 토벌자는 떨어져 죽고, 떠 있는 보스만 나갈 수 있으며, 블록을 놓을 수 없다.
 * levitateSeconds가 있으면 결전 동안 그 간격으로 토벌대가 잠깐 떠오른다.
 */
public record ArenaDefinition(Vec3i size, BlockPos boss, List<BlockPos> camps, List<BlockPos> chests, List<BlockPos> pillars,
		List<Rubble> rubble, int floor, int buildHeight, int radius, ResourceKey<Biome> biome, int outer, int levitateSeconds) {
	/** 중형(파성거인 맵) */
	private static final int MEDIUM = 45;
	/** 기둥 받침과 둘레 등불까지 */
	private static final double PILLAR_RADIUS = 5;

	public record Rubble(BlockPos at, double radius) {
		static final Codec<Rubble> CODEC = RecordCodecBuilder.create(i -> i.group(
				BlockPos.CODEC.fieldOf("at").forGetter(Rubble::at),
				Codec.doubleRange(0.5, 16).fieldOf("radius").forGetter(Rubble::radius)).apply(i, Rubble::new));
	}

	/** 가장자리 밖이 공허로 열려 있는지 */
	public boolean open() {
		return outer > 0;
	}

	/** 보스가 부술 수 있는 구조물 하나 */
	public record Structure(BlockPos at, double radius, boolean pillar) {
	}

	public List<Structure> structures() {
		return Stream.concat(pillars.stream().map(at -> new Structure(at, PILLAR_RADIUS, true)),
				rubble.stream().map(each -> new Structure(each.at(), each.radius(), false))).toList();
	}

	public static final ResourceKey<Registry<ArenaDefinition>> KEY = ResourceKey.createRegistryKey(Mayhem.id("boss_arena"));
	public static final Codec<ArenaDefinition> CODEC = RecordCodecBuilder.create(i -> i.group(
			Vec3i.CODEC.fieldOf("size").forGetter(ArenaDefinition::size),
			BlockPos.CODEC.fieldOf("boss").forGetter(ArenaDefinition::boss),
			BlockPos.CODEC.listOf().fieldOf("camps").forGetter(ArenaDefinition::camps),
			BlockPos.CODEC.listOf().fieldOf("chests").forGetter(ArenaDefinition::chests),
			BlockPos.CODEC.listOf().optionalFieldOf("pillars", List.of()).forGetter(ArenaDefinition::pillars),
			Rubble.CODEC.listOf().optionalFieldOf("rubble", List.of()).forGetter(ArenaDefinition::rubble),
			Codec.INT.fieldOf("floor").forGetter(ArenaDefinition::floor),
			Codec.INT.fieldOf("build_height").forGetter(ArenaDefinition::buildHeight),
			// 돌아다닐 수 있는 거리(보스 자리 기준). 그 밖은 배리어
			Codec.intRange(20, 62).optionalFieldOf("radius", MEDIUM).forGetter(ArenaDefinition::radius),
			// 하늘의 모습
			ResourceKey.codec(Registries.BIOME).optionalFieldOf("biome", Biomes.THE_VOID).forGetter(ArenaDefinition::biome),
			Codec.intRange(0, 110).optionalFieldOf("outer", 0).forGetter(ArenaDefinition::outer),
			Codec.intRange(0, 600).optionalFieldOf("levitate_seconds", 0).forGetter(ArenaDefinition::levitateSeconds)
	).apply(i, ArenaDefinition::new));

	public static void register() {
		DynamicRegistries.registerReloadable(KEY, CODEC);
	}

	public static Optional<ArenaDefinition> get(MinecraftServer server, Identifier id) {
		return server.reloadableRegistries().lookup().lookupOrThrow(KEY).get(ResourceKey.create(KEY, id)).map(Holder::value);
	}
}
