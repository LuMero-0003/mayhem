package com.mayhem.raid;

import com.mayhem.Mayhem;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 공허가 열린 전투맵({@link ArenaDefinition#outer})의 보이지 않는 칸. 사람에 따라 막는다.
 * {@link #FLOOR}: 공허 위의 바닥 높이. 떠 있는 보스만 딛는다. 나머지(가장자리): 걷는 보스를 막고, 준비 시간과 컷씬 동안에는 토벌대도 막는다.
 */
public class VoidBlock extends Block {
	public static final BooleanProperty FLOOR = BooleanProperty.create("floor");
	private static final ResourceKey<Block> KEY = ResourceKey.create(Registries.BLOCK, Mayhem.id("arena_void"));
	/** 단단한 블록으로 쳐서 물이 밀어내지 못하게 한다 */
	public static final Block BLOCK = Registry.register(BuiltInRegistries.BLOCK, KEY, new VoidBlock(BlockBehaviour.Properties.of()
			.strength(-1F, 3600000F).noLootTable().noOcclusion().dynamicShape().forceSolidOn().noTerrainParticles().pushReaction(PushReaction.IMMOVEABLE).setId(KEY)));

	/** 클라이언트: 지금 토벌대도 막는지 */
	public static BooleanSupplier clientClosed = () -> false;

	private VoidBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(FLOOR, false));
	}

	static void init() {
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FLOOR);
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.INVISIBLE;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return Shapes.empty();
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		if (!(context instanceof EntityCollisionContext entity && entity.getEntity() instanceof Player player)) {
			return Shapes.empty();
		}
		boolean blocks = state.getValue(FLOOR) ? BossBody.airborne(player)
				: BossGuard.isBoss(player) ? !BossBody.airborne(player) : closed(player.level());
		return blocks ? Shapes.block() : Shapes.empty();
	}

	private static boolean closed(Level level) {
		return level instanceof ServerLevel server ? RaidState.get(server.getServer()).phase() == RaidPhase.SEAL || RaidCutscenes.running()
				: clientClosed.getAsBoolean();
	}
}
