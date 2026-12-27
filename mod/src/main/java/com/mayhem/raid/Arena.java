package com.mayhem.raid;

import com.mayhem.Mayhem;
import com.mayhem.ServerMemory;
import com.mayhem.engineer.Engineer;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 전투맵 놓기·지우기·보호. 맵은 32칸 조각 구조물({@code structure/boss_arena/<맵>/<x>_<z>.nbt})이고 tick마다 한 조각씩 처리한다.
 * 판마다 다른 자리(slot, 1,024칸 간격)를 쓴다. 맵 블록은 누구도 바꿀 수 없고({@code ArenaLevelMixin}·{@code ArenaExplosionMixin}),
 * 나중에 놓은 블록만 부서진다. 보스의 돌진과 도약만 기둥과 쓰러진 토막을 부순다({@link #demolish}).
 */
public final class Arena {
	public static final int PIECE = 32;
	private static final int SLOT_SPACING = 1024;
	private static final int BASE_Y = 64;
	/** 지울 때 훑는 범위: 어떤 맵이 있었는지 몰라도(서버가 꺼진 뒤 등) 지울 수 있게 가장 큰 크기로 잡는다. */
	private static final int CLEAR_SIZE = 224;
	private static final int CLEAR_HEIGHT = 64;
	private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS
			| Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;
	public static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE, Mayhem.id("chests/raid_camp"));

	/** 다시 채울 때: 장비가 없다 */
	public static final ResourceKey<LootTable> REFILL = ResourceKey.create(Registries.LOOT_TABLE, Mayhem.id("chests/raid_camp_refill"));

	private static final List<Item> FOODS = List.of(Items.COOKED_BEEF, Items.COOKED_PORKCHOP, Items.COOKED_MUTTON, Items.COOKED_CHICKEN, Items.COOKED_SALMON,
			Items.GOLDEN_CARROT, Items.BREAD, Items.BAKED_POTATO, Items.PUMPKIN_PIE);

	/** GameTest 서버에는 전용 차원이 없어 테스트 월드를 대신 쓴다. */
	public static @Nullable ServerLevel testLevel;

	/** 보이지 않는 벽의 두께. 맵의 반지름({@link ArenaDefinition#radius})부터 */
	private static final double WALL = 2;

	/** 놓인 맵. solid = 무엇으로도 바꿀 수 없는 칸, decor = 부술 수는 없지만 그 자리에 놓을 수는 있는 얇은 장식 */
	private record Placed(ServerLevel level, ArenaDefinition def, BlockPos origin, BitSet solid, BitSet decor) {
		int index(BlockPos pos) {
			return ArenaMap.index(origin, def.size(), pos);
		}
	}

	/** 보스의 돌진과 도약이 부술 수 있는 맵 구조물의 블록(바닥과 섞이지 않게 바닥 위의 것만 본다) */
	private static final TagKey<Block> STRUCTURE = TagKey.create(Registries.BLOCK, Mayhem.id("arena_structure"));
	private static final int STRUCTURE_HEIGHT = 12;

	/** 전투맵에서 싸우는 동안은 월드 설정과 관계없이 어려움 */
	public static boolean hard(ServerLevel level) {
		return (level == testLevel || level.dimension() == RaidDimension.KEY) && RaidState.get(level.getServer()).phase().inArena();
	}

	private static boolean partOf(Placed placed, ArenaDefinition.Structure structure, BlockPos pos, BlockState state) {
		int height = pos.getY() - placed.origin().getY() - placed.def().floor();
		return height >= 0 && height <= STRUCTURE_HEIGHT && state.is(STRUCTURE)
				&& Math.hypot(pos.getX() - placed.origin().getX() - structure.at().getX(), pos.getZ() - placed.origin().getZ() - structure.at().getZ())
						<= structure.radius();
	}

	/** 부술 수 있는 맵 구조물(기둥·쓰러진 토막)의 블록인지 */
	public static boolean isStructure(Level level, BlockPos pos) {
		return inStructure(level, pos, false);
	}

	/** 그 가운데 쓰러진 토막의 블록인지 */
	public static boolean isRubble(Level level, BlockPos pos) {
		return inStructure(level, pos, true);
	}

	private static boolean inStructure(Level level, BlockPos pos, boolean rubbleOnly) {
		Placed placed = at(level, pos);
		if (placed == null || !isProtected(level, pos)) {
			return false;
		}
		BlockState state = level.getBlockState(pos);
		return placed.def().structures().stream().anyMatch(structure -> !(rubbleOnly && structure.pillar()) && partOf(placed, structure, pos, state));
	}

	/**
	 * 범위에 닿는 맵 구조물을 통째로 부순다. 바닥·절벽·진지는 그대로다.
	 *
	 * @param pillars 기둥도 부술지
	 * @return 부순 구조물의 가운데(바닥 높이)
	 */
	public static List<Vec3> demolish(ServerLevel level, Telegraph shape, boolean pillars) {
		Placed placed = at(level, BlockPos.containing(shape.at()));
		if (placed == null) {
			return List.of();
		}
		List<Vec3> broken = new ArrayList<>();
		for (ArenaDefinition.Structure structure : placed.def().structures()) {
			Vec3 centre = Vec3.atBottomCenterOf(placed.origin().offset(structure.at()));
			if (!pillars && structure.pillar() || centre.distanceTo(shape.at().multiply(1, 0, 1).add(0, centre.y, 0)) > shape.reach() + structure.radius() + 1) {
				continue;
			}
			List<BlockPos> blocks = new ArrayList<>();
			int reach = Mth.ceil(structure.radius());
			BlockPos base = placed.origin().offset(structure.at().getX(), placed.def().floor(), structure.at().getZ());
			for (BlockPos pos : BlockPos.betweenClosed(base.offset(-reach, 0, -reach), base.offset(reach, STRUCTURE_HEIGHT, reach))) {
				if (isProtected(level, pos) && partOf(placed, structure, pos, level.getBlockState(pos))) {
					blocks.add(pos.immutable());
				}
			}
			if (blocks.stream().anyMatch(pos -> shape.progress(pos.getX() + 0.5, pos.getZ() + 0.5) >= 0)) {
				blocks.forEach(pos -> crumble(placed, pos));
				broken.add(centre);
			}
		}
		if (!broken.isEmpty()) {
			// 클라이언트도 이제 부서지지 않는 칸이 아님을 알아야 그 자리에 놓은 블록을 캘 수 있다
			for (ServerPlayer player : List.copyOf(level.players())) {
				sendMap(player);
			}
		}
		return broken;
	}

	private static void crumble(Placed placed, BlockPos pos) {
		ServerLevel level = placed.level();
		if (level.getRandom().nextInt(3) == 0) {
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(pos)), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
					8, 0.4, 0.4, 0.4, 0.15);
		}
		int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
		// 위에 얹힌 풀·이끼도 함께
		BlockPos above = pos.above();
		if (isDecor(level, above, level.getBlockState(above))) {
			placed.decor().clear(placed.index(above));
			level.setBlock(above, Blocks.AIR.defaultBlockState(), flags);
		}
		placed.solid().clear(placed.index(pos));
		level.setBlock(pos, Blocks.AIR.defaultBlockState(), flags);
	}

	/** 한 tick에 한 번 부른다. 끝나면 true */
	private interface Job {
		boolean step();

		/** 이 자리에 맵을 놓는 일인지 */
		default boolean places(int slot) {
			return false;
		}
	}

	private static final Map<Integer, Placed> PLACED = ServerMemory.map();
	private static final Deque<Job> JOBS = ServerMemory.deque();

	private Arena() {
	}

	public static void register() {
		ArenaDefinition.register();
		VoidBlock.init();
		ServerMemory.onStop(() -> testLevel = null);
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			Job job = JOBS.peek();
			if (job != null && job.step()) {
				JOBS.remove(job);
			}
		});
		PayloadTypeRegistry.clientboundPlay().register(ArenaMap.TYPE, ArenaMap.CODEC);
		ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, from, to) -> sendMap(player));
		ServerPlayerEvents.JOIN.register(Arena::sendMap);
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> !isProtected(level, pos) && !isDecor(level, pos, state));
	}

	public static @Nullable ServerLevel level(MinecraftServer server) {
		return testLevel != null ? testLevel : RaidDimension.level(server);
	}

	public static BlockPos origin(int slot) {
		return new BlockPos(slot * SLOT_SPACING, BASE_Y, 0);
	}

	/** 여러 tick에 나눠 놓고 결과를 알린다. 실패하면 놓던 조각도 지운다. */
	public static void place(MinecraftServer server, Identifier id, int slot, Consumer<Boolean> done) {
		ServerLevel level = level(server);
		Optional<ArenaDefinition> found = ArenaDefinition.get(server, id);
		if (level == null || found.isEmpty()) {
			Mayhem.LOGGER.error("Cannot place arena {}: {}", id, level == null ? "no arena dimension" : "unknown arena");
			done.accept(false);
			return;
		}
		ArenaDefinition def = found.get();
		Placed placed = new Placed(level, def, origin(slot), new BitSet(), new BitSet());
		int columns = Math.ceilDiv(def.size().getX(), PIECE);
		int rows = Math.ceilDiv(def.size().getZ(), PIECE);
		JOBS.add(new Job() {
			private int next;

			@Override
			public boolean places(int at) {
				return at == slot;
			}

			@Override
			public boolean step() {
				if (!placePiece(server, id, placed, next / rows, next % rows)) {
					clear(server, slot);
					done.accept(false);
					return true;
				}
				if (++next < columns * rows) {
					return false;
				}
				placeChests(placed);
				PLACED.put(slot, placed);
				Mayhem.LOGGER.info("Arena {} placed at {}", id, placed.origin());
				done.accept(true);
				return true;
			}
		});
	}

	private static boolean placePiece(MinecraftServer server, Identifier id, Placed placed, int column, int row) {
		Identifier piece = id.withPath("boss_arena/" + id.getPath() + "/" + column + "_" + row);
		Optional<StructureTemplate> template = server.getStructureTemplateManager().get(piece);
		if (template.isEmpty()) {
			Mayhem.LOGGER.error("Missing arena piece {}", piece);
			return false;
		}
		ServerLevel level = placed.level();
		BlockPos corner = placed.origin().offset(column * PIECE, 0, row * PIECE);
		loadChunks(level, corner);
		var biome = server.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(placed.def().biome());
		for (int x = 0; x < PIECE; x += 16) {
			for (int z = 0; z < PIECE; z += 16) {
				var chunk = level.getChunk(corner.offset(x, 0, z));
				chunk.fillBiomes((quartX, quartY, quartZ) -> biome);
				chunk.markUnsaved();
			}
		}
		StructurePlaceSettings settings = new StructurePlaceSettings().setKnownShape(true).setIgnoreEntities(true);
		// 블록이 하나도 없는 구석 조각이면 false를 돌려주지만 실패가 아니다
		template.get().placeInWorld(level, corner, corner, settings, level.getRandom(), QUIET);
		for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(template.get().getSize()).offset(-1, -1, -1))) {
			BlockState state = level.getBlockState(pos);
			if (!thin(level, pos, state)) {
				placed.solid().set(placed.index(pos));
			} else if (!state.isAir()) {
				placed.decor().set(placed.index(pos));
			}
		}
		enclose(placed, column, row);
		return true;
	}

	/** 풀·이끼 양탄자처럼 얇은 것 */
	private static boolean thin(Level level, BlockPos pos, BlockState state) {
		return state.getCollisionShape(level, pos).max(Direction.Axis.Y) <= 0.1;
	}

	private static final BlockState VOID_EDGE = VoidBlock.BLOCK.defaultBlockState();
	private static final BlockState VOID_FLOOR = VOID_EDGE.setValue(VoidBlock.FLOOR, true);

	/** 공허 위의 보이지 않는 바닥 */
	public static boolean isVoidFloor(BlockGetter level, BlockPos pos) {
		return level.getBlockState(pos) == VOID_FLOOR;
	}

	/** 공허의 가장자리(보이지 않음) */
	public static boolean isVoidEdge(BlockGetter level, BlockPos pos) {
		return level.getBlockState(pos) == VOID_EDGE;
	}

	/**
	 * 기둥 꼭대기의 장식을 치우고 투사체가 닿게 비운다(맵에는 보스 공격이 닿지 않는 높이라 배리어가 차 있다).
	 *
	 * @return 기둥마다 비운 자리의 바닥 가운데
	 */
	public static List<Vec3> openPillars(int slot) {
		Placed placed = PLACED.get(slot);
		if (placed == null) {
			return List.of();
		}
		List<Vec3> tops = new ArrayList<>();
		for (BlockPos pillar : placed.def().pillars()) {
			BlockPos top = placed.origin().offset(pillar);
			while (top.getY() - placed.origin().getY() < placed.def().size().getY() - CROWN && !ornament(placed.level().getBlockState(top))) {
				top = top.above();
			}
			for (BlockPos pos : BlockPos.betweenClosed(top.offset(-3, 0, -3), top.offset(3, CROWN - 1, 3))) {
				if (isProtected(placed.level(), pos) && ornament(placed.level().getBlockState(pos))) {
					placed.solid().clear(placed.index(pos));
					placed.level().setBlock(pos, Blocks.AIR.defaultBlockState(), QUIET);
				}
			}
			tops.add(Vec3.atBottomCenterOf(top));
		}
		return tops;
	}

	/** 기둥 꼭대기에 비우는 높이 */
	private static final int CROWN = 4;

	private static boolean ornament(BlockState state) {
		return state.is(Blocks.BARRIER) || state.is(Blocks.AMETHYST_BLOCK) || state.is(Blocks.AMETHYST_CLUSTER);
	}

	/** 가장자리와 하늘을 배리어로 막는다. 공허가 열린 맵은 그 바깥 끝에서 막는다. 붕괴로 땅이 사라진 곳은 배리어도 함께 사라진다. */
	private static void enclose(Placed placed, int column, int row) {
		BlockPos boss = placed.def().boss();
		int top = placed.def().size().getY() - 1;
		for (int x = column * PIECE; x < Math.min((column + 1) * PIECE, placed.def().size().getX()); x++) {
			for (int z = row * PIECE; z < Math.min((row + 1) * PIECE, placed.def().size().getZ()); z++) {
				double distance = Math.hypot(x - boss.getX(), z - boss.getZ());
				ArenaDefinition def = placed.def();
				int wall = def.open() ? def.outer() : def.radius();
				if (distance > wall + WALL) {
					continue;
				}
				int barrier = distance >= wall ? 0 : barrierFrom(placed, x, z);
				boolean outside = def.open() && distance >= def.radius();
				for (int y = outside ? 0 : barrier; y <= top; y++) {
					BlockState fill = y >= barrier ? Blocks.BARRIER.defaultBlockState() : y == def.floor() - 1 ? VOID_FLOOR
							: distance < def.radius() + WALL ? VOID_EDGE : null;
					BlockPos pos = placed.origin().offset(x, y, z);
					int index = placed.index(pos);
					if (fill != null && !placed.solid().get(index)) {
						placed.level().setBlock(pos, fill, QUIET);
						placed.solid().set(index);
						placed.decor().clear(index);
					}
				}
			}
		}
	}

	/** 안쪽 기둥의 배리어가 시작하는 높이: 보스 공격이 닿지 않는 높은 절벽 위는 설 수 없게 채우고, 나머지는 천장만 */
	private static int barrierFrom(Placed placed, int x, int z) {
		int top = placed.def().size().getY() - 1;
		int reach = placed.def().floor() + (int) Telegraph.ABOVE;
		for (int y = top; y >= reach; y--) {
			if (placed.solid().get(placed.index(placed.origin().offset(x, y, z)))) {
				return reach;
			}
		}
		return top;
	}

	private static void placeChests(Placed placed) {
		BlockPos boss = placed.def().boss();
		for (BlockPos chest : placed.def().chests()) {
			BlockPos pos = placed.origin().offset(chest);
			Direction facing = Direction.getApproximateNearest(boss.getX() - chest.getX(), 0, boss.getZ() - chest.getZ());
			placed.level().setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), Block.UPDATE_ALL);
			if (placed.level().getBlockEntity(pos) instanceof RandomizableContainerBlockEntity container) {
				stock(placed.level(), container, LOOT);
			}
			placed.solid().set(placed.index(pos));
		}
	}

	private static void stock(ServerLevel level, RandomizableContainerBlockEntity container, ResourceKey<LootTable> loot) {
		container.setLootTable(loot);
		container.setLootTableSeed(level.getRandom().nextLong());
		container.setChanged();
	}

	/**
	 * 한 번이라도 연 보급품을 비우고 새로 채운다(붕괴로 사라진 것은 빼고). 장비는 첫 보급에만 있으므로 남겨 둔 장비와
	 * 아직 열지 않은 상자는 그대로 둔다. 열어 보던 사람은 닫힌다
	 */
	public static void restock(int slot) {
		Placed placed = PLACED.get(slot);
		if (placed == null) {
			return;
		}
		for (BlockPos chest : placed.def().chests()) {
			BlockPos pos = placed.origin().offset(chest);
			if (!(placed.level().getBlockEntity(pos) instanceof RandomizableContainerBlockEntity container) || container.getLootTable() != null) {
				continue;
			}
			for (ServerPlayer player : List.copyOf(placed.level().players())) {
				if (player.containerMenu instanceof ChestMenu menu && menu.getContainer() == container) {
					player.closeContainer();
				}
			}
			for (int i = 0; i < container.getContainerSize(); i++) {
				if (!container.getItem(i).isDamageableItem()) {
					container.setItem(i, ItemStack.EMPTY);
				}
			}
			stock(placed.level(), container, REFILL);
			placed.level().sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 20, 0.5, 0.4, 0.5, 0);
		}
	}

	/** 보급품이 채워진 직후: 바닐라가 잘게 나눈 묶음을 합치고, 음식 두세 가지를 토벌대 인원 × 3~5개 넣는다({@code mixin/LootTableFillMixin}) */
	public static void finishSupply(Container container) {
		if (!(container instanceof RandomizableContainerBlockEntity chest) || !(chest.getLevel() instanceof ServerLevel level)) {
			return;
		}
		Placed placed = at(level, chest.getBlockPos());
		if (placed == null || !placed.def().chests().contains(chest.getBlockPos().subtract(placed.origin()))) {
			return;
		}
		RandomSource random = level.getRandom();
		merge(container);
		int hunters = Math.max(1, RaidTeams.hunterCount(level.getServer()));
		int food = Mth.nextInt(random, hunters * 3, hunters * 5);
		List<Item> kinds = Util.toShuffledList(FOODS.stream(), random).subList(0, Mth.nextInt(random, 2, 3));
		for (int i = 0; i < kinds.size(); i++) {
			put(container, new ItemStack(kinds.get(i), food / kinds.size() + (i < food % kinds.size() ? 1 : 0)), random);
		}
	}

	private static void merge(Container container) {
		for (int to = 0; to < container.getContainerSize(); to++) {
			ItemStack stack = container.getItem(to);
			for (int from = to + 1; from < container.getContainerSize() && !stack.isEmpty(); from++) {
				ItemStack other = container.getItem(from);
				if (ItemStack.isSameItemSameComponents(stack, other)) {
					stack.grow(other.split(stack.getMaxStackSize() - stack.getCount()).getCount());
				}
			}
		}
	}

	private static void put(Container container, ItemStack stack, RandomSource random) {
		if (stack.isEmpty()) {
			return;
		}
		int size = container.getContainerSize();
		int from = random.nextInt(size);
		for (int i = 0; i < size; i++) {
			if (container.getItem((from + i) % size).isEmpty()) {
				container.setItem((from + i) % size, stack);
				return;
			}
		}
	}

	private static void loadChunks(ServerLevel level, BlockPos corner) {
		for (int x = 0; x < PIECE; x += 16) {
			for (int z = 0; z < PIECE; z += 16) {
				level.getChunk((corner.getX() + x) >> 4, (corner.getZ() + z) >> 4);
			}
		}
	}

	public static void clear(MinecraftServer server, int slot) {
		clear(server, slot, () -> { });
	}

	/** 보호를 바로 풀고 여러 tick에 나눠 지운다. 아직 놓는 중이면 그 일은 알리지 않고 그만둔다. */
	public static void clear(MinecraftServer server, int slot, Runnable done) {
		JOBS.removeIf(job -> job.places(slot));
		PLACED.remove(slot);
		ServerLevel level = level(server);
		if (level == null) {
			done.run();
			return;
		}
		BlockPos origin = origin(slot);
		int side = CLEAR_SIZE / PIECE;
		JOBS.add(new Job() {
			private int next;

			@Override
			public boolean step() {
				BlockPos corner = origin.offset(next / side * PIECE, 0, next % side * PIECE);
				loadChunks(level, corner);
				BlockState air = Blocks.AIR.defaultBlockState();
				for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(PIECE - 1, CLEAR_HEIGHT - 1, PIECE - 1))) {
					if (!level.getBlockState(pos).isAir()) {
						level.setBlock(pos, air, QUIET);
					}
				}
				AABB box = new AABB(corner.getX(), level.getMinY(), corner.getZ(), corner.getX() + PIECE, level.getMaxY(),
						corner.getZ() + PIECE);
				level.getEntitiesOfClass(Entity.class, box, e -> !(e instanceof Player)).forEach(Entity::discard);
				if (++next < side * side) {
					return false;
				}
				done.run();
				return true;
			}
		});
	}

	/** 예약된 일을 지금 모두 끝낸다(테스트용). */
	public static void finishJobs() {
		while (!JOBS.isEmpty()) {
			Job job = JOBS.peek();
			if (job.step()) {
				JOBS.remove(job);
			}
		}
	}

	/** 붕괴: 가운데에서 inner 넘게 outer까지 떨어진 기둥을 통째로 지운다(그 위에 놓은 블록 포함). */
	public static void collapse(int slot, double outer, double inner) {
		Placed placed = PLACED.get(slot);
		if (placed == null) {
			return;
		}
		BlockPos boss = placed.def().boss();
		BlockState air = Blocks.AIR.defaultBlockState();
		for (int x = 0; x < placed.def().size().getX(); x++) {
			for (int z = 0; z < placed.def().size().getZ(); z++) {
				double distance = Math.hypot(x - boss.getX(), z - boss.getZ());
				if (distance <= inner || distance > outer) {
					continue;
				}
				int bits = (x * placed.def().size().getZ() + z) * placed.def().size().getY();
				placed.solid().clear(bits, bits + placed.def().size().getY());
				BlockPos hole = placed.origin().offset(x, placed.def().floor() - 1, z);
				for (BlockPos pos : BlockPos.betweenClosed(placed.origin().offset(x, 0, z), placed.origin().offset(x, CLEAR_HEIGHT - 1, z))) {
					if (!placed.level().getBlockState(pos).isAir()) {
						placed.level().setBlock(pos, air, QUIET);
					}
				}
				if (placed.def().open()) {
					// 무너진 자리도 공허다: 떠 있는 보스는 그 위에 머문다
					placed.level().setBlock(hole, VOID_FLOOR, QUIET);
					placed.solid().set(placed.index(hole));
				}
			}
		}
	}

	/**
	 * from에서 수평으로 inner 이상 outer 미만 떨어진 칸의 놓은 것을 아이템 없이 지운다. 덫·지뢰·액체도 지우고 지뢰는 터지지 않는다.
	 *
	 * @return 지운 칸 수
	 */
	public static int sweep(int slot, Vec3 from, double inner, double outer) {
		Placed placed = PLACED.get(slot);
		if (placed == null) {
			return 0;
		}
		ServerLevel level = placed.level();
		int swept = 0;
		for (int x = 0; x < placed.def().size().getX(); x++) {
			for (int z = 0; z < placed.def().size().getZ(); z++) {
				double distance = Math.hypot(placed.origin().getX() + x + 0.5 - from.x, placed.origin().getZ() + z + 0.5 - from.z);
				if (distance < inner || distance >= outer) {
					continue;
				}
				for (int y = 0; y <= placed.def().buildHeight(); y++) {
					BlockPos pos = placed.origin().offset(x, y, z);
					BlockState state = level.getBlockState(pos);
					if (!isPlaced(level, pos, state)) {
						continue;
					}
					if (swept++ % 4 == 0) {
						level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
								8, 0.3, 0.3, 0.3, 0.15);
					}
					wipe(level, pos, state);
				}
			}
		}
		return swept;
	}

	/** 맵의 것이 아니라 누가 놓은 것인지 */
	private static boolean isPlaced(ServerLevel level, BlockPos pos, BlockState state) {
		return !state.isAir() && !isProtected(level, pos) && !isDecor(level, pos, state);
	}

	/** 아이템 없이 지운다 */
	private static void wipe(ServerLevel level, BlockPos pos, BlockState state) {
		if (state.is(Engineer.LANDMINE)) {
			Engineer.Mines.get(level).remove(pos);
		}
		level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIET);
	}

	/** shape에 직접 닿는, 놓은 블록 모두 */
	public static List<BlockPos> exposed(ServerLevel level, Telegraph shape) {
		Vec3 at = shape.at();
		Placed placed = at(level, BlockPos.containing(at));
		if (placed == null) {
			return List.of();
		}
		List<BlockPos> found = new ArrayList<>();
		int reach = Mth.ceil(shape.reach());
		int top = placed.origin().getY() + placed.def().buildHeight();
		for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(at.x - reach, at.y - Telegraph.BELOW, at.z - reach),
				BlockPos.containing(at.x + reach, Math.min(top, at.y + Telegraph.ABOVE), at.z + reach))) {
			if (shape.progress(pos.getX() + 0.5, pos.getZ() + 0.5) >= 0 && isPlaced(level, pos, level.getBlockState(pos)) && shape.touches(level, pos)) {
				found.add(pos.immutable());
			}
		}
		return found;
	}

	/** 놓은 블록 하나가 타서 무너진다 */
	public static void burnAway(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (isPlaced(level, pos, state)) {
			level.levelEvent(2001, pos, Block.getId(state));
			wipe(level, pos, state);
		}
	}

	/** 그 칸 기둥에서 가장 위의 디딜 곳(발 위치). 없으면 받은 높이 그대로 */
	public static Vec3 ground(ServerLevel level, BlockPos near) {
		level.getChunk(near.getX() >> 4, near.getZ() >> 4);
		int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, near.getX(), near.getZ());
		BlockPos below = near.atY(top - 1);
		// 전투맵의 배리어 천장은 땅이 아니다
		while (below.getY() >= level.getMinY() && (level.getBlockState(below).isAir() || level.getBlockState(below).is(Blocks.BARRIER) || level.getBlockState(below).is(VoidBlock.BLOCK))) {
			below = below.below();
		}
		if (below.getY() < level.getMinY()) {
			return Vec3.atBottomCenterOf(near);
		}
		return Vec3.atBottomCenterOf(below).add(0, Math.max(0, level.getBlockState(below).getCollisionShape(level, below).max(Direction.Axis.Y)), 0);
	}

	private static @Nullable Placed at(Level level, BlockPos pos) {
		if (PLACED.isEmpty() || level.isClientSide()) {
			return null;
		}
		// 맵 바깥(양옆 절반)도 그 자리의 것으로 본다: 맵 밖 설치를 막기 위해
		Placed placed = PLACED.get(Math.floorDiv(pos.getX() + SLOT_SPACING / 2, SLOT_SPACING));
		return placed != null && placed.level() == level ? placed : null;
	}

	/** 맵 블록이면 true, 나중에 놓은 블록이나 빈칸이면 false */
	public static boolean isProtected(Level level, BlockPos pos) {
		Placed placed = at(level, pos);
		if (placed == null) {
			return false;
		}
		int index = placed.index(pos);
		return index >= 0 && placed.solid().get(index);
	}

	/** 클라이언트: 서버가 보낸, 지금 있는 전투맵 */
	private static @Nullable ArenaMap clientMap;

	public static void clientMap(@Nullable ArenaMap map) {
		clientMap = map;
	}

	private static void sendMap(ServerPlayer player) {
		Placed placed = at(player.level(), player.blockPosition());
		if (placed != null && ServerPlayNetworking.canSend(player, ArenaMap.TYPE)) {
			ServerPlayNetworking.send(player, new ArenaMap(placed.origin(), new BlockPos(placed.def().size().getX(), placed.def().size().getY(), placed.def().size().getZ()),
					(BitSet) placed.solid().clone(), (BitSet) placed.decor().clone()));
		}
	}

	/** 전투맵에 있는지. 양쪽 사이드에서 쓴다 */
	static boolean inside(Player player) {
		return player.level().isClientSide() ? player.level().dimension() == RaidDimension.KEY : at(player.level(), player.blockPosition()) != null;
	}

	/** 부술 수 없는 맵 블록인지. 양쪽 사이드에서 쓴다 */
	public static boolean unbreakable(Level level, BlockPos pos, BlockState state) {
		if (!level.isClientSide()) {
			return isProtected(level, pos) || isDecor(level, pos, state);
		}
		ArenaMap map = clientMap;
		int index = map == null || level.dimension() != RaidDimension.KEY ? -1 : ArenaMap.index(map.origin(), map.size(), pos);
		return index >= 0 && (map.solid().get(index) || map.decor().get(index) && thin(level, pos, state));
	}

	/** 맵에 원래 있던 얇은 장식이면 true. 그 자리에 다른 블록을 놓았으면 false */
	private static boolean isDecor(Level level, BlockPos pos, BlockState state) {
		Placed placed = at(level, pos);
		if (placed == null) {
			return false;
		}
		int index = placed.index(pos);
		return index >= 0 && placed.decor().get(index) && thin(level, pos, state);
	}

	/** 플레이어가 그 칸에 블록을 놓아도 되는지: 맵 안쪽·높이 제한, 공허 쪽은 안 됨. 전투맵이 없는 곳은 항상 true */
	public static boolean canPlace(Level level, BlockPos pos) {
		Placed placed = at(level, pos);
		if (placed == null) {
			return true;
		}
		BlockPos at = pos.subtract(placed.origin());
		BlockPos centre = placed.def().boss();
		return placed.index(pos) >= 0 && at.getY() <= placed.def().buildHeight()
				&& (!placed.def().open() || Math.hypot(at.getX() - centre.getX(), at.getZ() - centre.getZ()) < placed.def().radius());
	}

	/** 개발용: 게임 안에서 고칠 수 있게 보호만 푼다. */
	public static void unprotect(int slot) {
		PLACED.remove(slot);
	}
}
