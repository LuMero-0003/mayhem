package com.mayhem.test;

import com.mayhem.Mayhem;
import com.mayhem.augment.AugmentService;
import com.mayhem.augment.ModAttributes;
import com.mayhem.combat.ThrownAxe;
import com.mayhem.pet.Cerberus;
import com.mayhem.pet.Companions;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** 2026-12-21 편집기 반영: 바이킹·던진 도끼 박힘·불타는 주먹·거신화 착지·케르베로스. */
public class VikingGameTests {
	/** 바이킹: 보조 손 도끼가 같은 tick에 50%로 함께 친다(주 손 맨손 1 + 다이아 도끼 9 × 0.5) */
	@GameTest
	public void vikingOffhandAxeStrikes(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.getAttribute(ModAttributes.CRIT_CHANCE).setBaseValue(0);
		player.getAttribute(ModAttributes.CRIT_DAMAGE).setBaseValue(1); // 확률은 0 아래로 내려가지 않아 도끼의 5%가 남는다
		boost(player, ModAttributes.VIKING, 1);
		player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.DIAMOND_AXE));
		IronGolem golem = helper.spawnWithNoFreeWill(EntityTypes.IRON_GOLEM, new BlockPos(3, 2, 4));
		float before = golem.getHealth();
		punch(player, golem, 1);
		helper.runAfterDelay(2, () -> check(helper, Math.abs(before - golem.getHealth() - 1F) < 0.05F, "off hand waits for the swing"));
		helper.runAfterDelay(6, () -> {
			float lost = before - golem.getHealth();
			check(helper, Math.abs(lost - 5.5F) < 0.05F, "1 + 4.5 = " + lost);
			helper.succeed();
		});
	}

	/** 바이킹이 탄 보트는 부서지지 않는다 */
	@GameTest
	public void vikingBoatIsNotDestroyed(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		boost(player, ModAttributes.VIKING, 1);
		AbstractBoat boat = EntityTypes.OAK_BOAT.create(helper.getLevel(), EntitySpawnReason.TRIGGERED);
		Vec3 at = helper.absoluteVec(new Vec3(3.5, 2, 4.5));
		boat.snapTo(at.x, at.y, at.z, 0, 0);
		helper.getLevel().addFreshEntity(boat);
		player.startRiding(boat, true, false);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, new BlockPos(1, 2, 4));
		for (int i = 0; i < 5; i++) {
			boat.hurtServer(helper.getLevel(), boat.damageSources().mobAttack(zombie), 40);
		}
		check(helper, !boat.isRemoved(), "the boat survives");
		player.stopRiding();
		boat.hurtServer(helper.getLevel(), boat.damageSources().mobAttack(zombie), 40);
		check(helper, boat.isRemoved(), "an empty boat breaks");
		helper.succeed();
	}

	/** 던진 도끼는 블록에 박히고, 던진 사람이 닿으면 줍는다 */
	@GameTest
	public void thrownAxeSticksAndOwnerPicksUp(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		for (int x = 1; x <= 5; x++) {
			for (int y = 1; y <= 4; y++) {
				helper.setBlock(new BlockPos(x, y, 7), Blocks.STONE);
			}
		}
		ThrownAxe axe = new ThrownAxe(helper.getLevel(), player, new ItemStack(Items.IRON_AXE), 5);
		Vec3 from = helper.absoluteVec(new Vec3(3.5, 2.5, 3.5));
		axe.setPos(from);
		axe.setDeltaMovement(new Vec3(0, 0, 1.5));
		helper.getLevel().addFreshEntity(axe);
		helper.runAfterDelay(10, () -> {
			check(helper, axe.isStuck() && !axe.isRemoved(), "stuck in the wall: stuck " + axe.isStuck() + " removed " + axe.isRemoved()
					+ " at " + helper.relativeVec(axe.position()) + " moving " + axe.getDeltaMovement());
			check(helper, axe.getDeltaMovement().lengthSqr() < 1.0E-6, "not moving");
			Zombie other = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, new BlockPos(3, 2, 5));
			check(helper, !other.isRemoved(), "zombie");
			axe.playerTouch(player);
			check(helper, axe.isRemoved(), "picked up");
			check(helper, player.getInventory().countItem(Items.IRON_AXE) == 1, "back in the inventory");
			helper.succeed();
		});
	}

	/** 풀·키 큰 잔디는 지나가 뒤 벽에 박히고, 보조 손에서 던진 도끼는 주우면 보조 손으로 */
	@GameTest
	public void axePassesGrassAndReturnsToOffhand(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		wall(helper);
		helper.setBlock(new BlockPos(3, 2, 5), Blocks.TALL_GRASS.defaultBlockState());
		helper.setBlock(new BlockPos(3, 3, 5), Blocks.TALL_GRASS.defaultBlockState()
				.setValue(net.minecraft.world.level.block.DoublePlantBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
		helper.setBlock(new BlockPos(3, 2, 6), Blocks.SHORT_GRASS);
		ThrownAxe axe = launch(helper, player);
		axe.setReturnHand(InteractionHand.OFF_HAND);
		helper.runAfterDelay(10, () -> {
			check(helper, axe.isStuck() && axe.position().z > helper.absoluteVec(new Vec3(0, 0, 6.5)).z, "went through the grass");
			axe.playerTouch(player);
			check(helper, player.getOffhandItem().is(Items.IRON_AXE), "back in the off hand");
			helper.succeed();
		});
	}

	/** 부메랑 도끼: 블록에 잠깐 박혔다가 돌아온다 */
	@GameTest(maxTicks = 60)
	public void boomerangPausesInTheBlock(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		boost(player, ModAttributes.BOOMERANG_AXE, 1);
		wall(helper);
		ThrownAxe axe = launch(helper, player);
		helper.runAfterDelay(5, () -> check(helper, axe.isStuck() && !axe.isReturning(), "stuck for a moment"));
		helper.runAfterDelay(30, () -> {
			check(helper, axe.isRemoved(), "came back");
			check(helper, player.getInventory().countItem(Items.IRON_AXE) == 1, "in the inventory");
			helper.succeed();
		});
	}

	/** 바이킹: 보조 손 도끼는 주 손 도끼보다 조금 늦게 던진다 */
	@GameTest
	public void vikingThrowsOffhandAxeAfterwards(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		boost(player, ModAttributes.VIKING, 1);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
		player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.IRON_AXE));
		com.mayhem.combat.AxeThrow.throwAxe(player, InteractionHand.MAIN_HAND);
		check(helper, axes(helper, player) == 1 && !player.getOffhandItem().isEmpty(), "main hand first");
		// 우클릭을 누르고 있으면 주 손이 비어 보조 손 사용이 반복된다: 예약 중에는 던지지 않는다
		player.setShiftKeyDown(true);
		boost(player, ModAttributes.AXE_THROW, 0.25);
		check(helper, net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.invoker().interact(player, helper.getLevel(),
				InteractionHand.OFF_HAND) == net.minecraft.world.InteractionResult.FAIL, "held use waits");
		helper.runAfterDelay(2, () -> check(helper, axes(helper, player) == 1, "still waiting at 0.1 s"));
		helper.runAfterDelay(6, () -> {
			check(helper, axes(helper, player) == 2 && player.getOffhandItem().isEmpty(), "then the off hand");
			helper.getLevel().getEntitiesOfClass(ThrownAxe.class, player.getBoundingBox().inflate(64), a -> a.getOwner() == player)
					.forEach(ThrownAxe::discard);
			helper.succeed();
		});
	}

	private static int axes(GameTestHelper helper, ServerPlayer player) {
		return helper.getLevel().getEntitiesOfClass(ThrownAxe.class, player.getBoundingBox().inflate(64), a -> a.getOwner() == player).size();
	}

	private static void wall(GameTestHelper helper) {
		for (int x = 1; x <= 5; x++) {
			for (int y = 1; y <= 4; y++) {
				helper.setBlock(new BlockPos(x, y, 7), Blocks.STONE);
			}
		}
	}

	private static ThrownAxe launch(GameTestHelper helper, ServerPlayer player) {
		ThrownAxe axe = new ThrownAxe(helper.getLevel(), player, new ItemStack(Items.IRON_AXE), 5);
		axe.setPos(helper.absoluteVec(new Vec3(3.5, 2.2, 3.5)));
		axe.setDeltaMovement(new Vec3(0, 0, 1.5));
		helper.getLevel().addFreshEntity(axe);
		return axe;
	}

	/** 불타는 주먹: 맨손 근접 적중 시 점화, 무기를 들면 아님 */
	@GameTest
	public void burningFistIgnitesBareHanded(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		AugmentService.giveAugment(player, Mayhem.id("burning_fist"), 1);
		Zombie bare = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, new BlockPos(2, 2, 4));
		punch(player, bare, 1);
		check(helper, bare.getRemainingFireTicks() > 0, "bare hand ignites");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		Zombie armed = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, new BlockPos(4, 2, 4));
		punch(player, armed, 1);
		check(helper, armed.getRemainingFireTicks() <= 0, "not with a sword");
		helper.succeed();
	}

	/** 거신화 착지: 16 + 최대 체력 20% */
	@GameTest
	public void titanLandingDamage(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		IronGolem golem = helper.spawnWithNoFreeWill(EntityTypes.IRON_GOLEM, new BlockPos(3, 2, 6));
		float before = golem.getHealth();
		com.mayhem.combat.Crusher.titanLanding(player, 1, false);
		float lost = before - golem.getHealth();
		float expected = 16 + player.getMaxHealth() * 0.2F;
		check(helper, Math.abs(lost - expected) < 0.05F, expected + " = " + lost);
		helper.succeed();
	}

	/** 케르베로스: 화염 면역, 부활 60초 */
	@GameTest
	public void cerberusFireImmuneAndQuickRespawn(GameTestHelper helper) {
		check(helper, Cerberus.TYPE.fireImmune(), "fire immune");
		check(helper, Companions.Kind.CERBERUS.respawn == 1200, "60 s respawn");
		check(helper, Cerberus.SCALE == 3.6 && Cerberus.SPEED == 0.5, "twice as big and fast");
		helper.succeed();
	}

	private static void punch(ServerPlayer player, LivingEntity target, float amount) {
		target.hurtServer((net.minecraft.server.level.ServerLevel) target.level(), player.damageSources().playerAttack(player), amount);
	}

	private static ServerPlayer player(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.getAbilities().invulnerable = false;
		player.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
		Vec3 at = helper.absoluteVec(new Vec3(3.5, 2, 2.5));
		player.snapTo(at.x, at.y, at.z, 0, 0);
		player.setYHeadRot(0);
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		boost(player, ModAttributes.CRIT_CHANCE, -1);
		player.setHealth(player.getMaxHealth());
		return player;
	}

	private static void boost(ServerPlayer player, Holder<Attribute> attribute, double amount) {
		player.getAttribute(attribute).addOrUpdateTransientModifier(new AttributeModifier(
				Mayhem.id("test_" + attribute.unwrapKey().orElseThrow().identifier().getPath()), amount, AttributeModifier.Operation.ADD_VALUE));
	}

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}
}