package com.mayhem.test;

import com.mayhem.Mayhem;
import com.mayhem.augment.AugmentService;
import com.mayhem.augment.ModAttributes;
import com.mayhem.combat.AugmentDamage;
import com.mayhem.combat.Hydromancer;
import com.mayhem.combat.WaterPrison;
import com.mayhem.game.GameState;
import com.mayhem.skill.Skill;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** 하이드로맨서(2026-12-27): 물 피해, 물 감옥 단계, 액티브 네 개. */
public class HydromancerGameTests {
	/** 익사·물 스킬·던진 삼지창만 물 피해. 주는 피해와 받는 피해 */
	@GameTest
	public void waterDamageScales(GameTestHelper helper) {
		ServerPlayer player = start(helper);
		LivingEntity target = dummy(helper, 4, 4);
		check(helper, near(drown(player, target, 10), 10), "plain");
		player.getAttribute(ModAttributes.WATER_DAMAGE).setBaseValue(0.5);
		check(helper, near(drown(player, target, 10), 15), "drowning is water damage");
		ThrownTrident trident = new ThrownTrident(helper.getLevel(), player, new ItemStack(Items.TRIDENT));
		check(helper, Hydromancer.water(trident.damageSources().trident(trident, player)), "thrown tridents too");
		check(helper, !Hydromancer.water(player.damageSources().playerAttack(player)), "not a sword");
		player.getAttribute(ModAttributes.WATER_RESIST).setBaseValue(0.5);
		check(helper, near(com.mayhem.combat.DamageHooks.modify(player, player.damageSources().drown(), 10), 5), "half taken");
		finish(helper, target);
	}

	/** 물 감옥에 저절로 익사하는 피해에도 건 사람의 보너스가 붙는다 */
	@GameTest(maxTicks = 60)
	public void prisonDrowningCountsAsMine(GameTestHelper helper) {
		ServerPlayer player = start(helper);
		player.getAttribute(ModAttributes.WATER_DAMAGE).setBaseValue(1);
		LivingEntity target = dummy(helper, 4, 4);
		WaterPrison.apply(target, 20, 0, player);
		helper.runAfterDelay(25, () -> {
			check(helper, near(200 - target.getHealth(), 4), "one drowning tick of 2, doubled: " + (200 - target.getHealth()));
			finish(helper, target);
		});
	}

	/** 3단계: 공격이 1초의 물 감옥 I. 4단계: +1초, 걸린 적에게 +20%. 익사 자체는 다시 걸지 않는다 */
	@GameTest
	public void attacksImprison(GameTestHelper helper) {
		ServerPlayer player = start(helper);
		LivingEntity target = dummy(helper, 4, 4);
		player.getAttribute(ModAttributes.WATER_PRISON_CHANCE).setBaseValue(1);
		player.getAttribute(ModAttributes.PRISON_BONUS).setBaseValue(0.2);
		player.getAttribute(ModAttributes.PRISON_DURATION).setBaseValue(1);
		float first = strike(player, target);
		MobEffectInstance prison = target.getEffect(WaterPrison.EFFECT);
		check(helper, prison != null && prison.getAmplifier() == 0 && prison.getDuration() == 40, "1 + 1 seconds of level I: " + prison);
		float second = strike(player, target);
		check(helper, near(second, first * 1.2F), "+20% to the imprisoned, " + first + " then " + second);
		target.removeEffect(WaterPrison.EFFECT);
		target.damageCooldownTime = 0;
		target.setLastHurtByPlayer(player, 100);
		target.hurtServer(helper.getLevel(), target.damageSources().onFire(), 1);
		check(helper, !WaterPrison.active(target), "burning is no attack");
		finish(helper, target);
	}

	/** 심해의 압력: 한 단계 위 + 구속 II */
	@GameTest
	public void deepSeaPressure(GameTestHelper helper) {
		ServerPlayer player = start(helper);
		LivingEntity target = dummy(helper, 4, 4);
		AugmentService.giveAugment(player, Mayhem.id("deep_sea_pressure"), 1);
		WaterPrison.apply(target, 60, 0, player);
		MobEffectInstance slow = target.getEffect(MobEffects.SLOWNESS);
		check(helper, target.getEffect(WaterPrison.EFFECT).getAmplifier() == 1, "level II");
		check(helper, slow != null && slow.getAmplifier() == 1 && slow.getDuration() == 60, "Slowness II as long: " + slow);
		finish(helper, target);
	}

	@GameTest
	public void springOfLifeHeals(GameTestHelper helper) {
		ServerPlayer player = start(helper);
		LivingEntity target = dummy(helper, 4, 4);
		AugmentService.giveAugment(player, Mayhem.id("spring_of_life"), 1);
		player.setHealth(10);
		strike(player, target);
		check(helper, near(player.getHealth(), 10), "a sword does not heal");
		drown(player, target, 10);
		check(helper, near(player.getHealth(), 12), "20% of 10, " + player.getHealth());
		finish(helper, target);
	}

	/** 시너지는 켜진 단계까지 모두, 해일과 포세이돈도 센다 */
	@GameTest
	public void synergyStages(GameTestHelper helper) {
		ServerPlayer player = start(helper);
		AugmentService.giveAugment(player, Mayhem.id("tidal_wave"), 1);
		AugmentService.giveAugment(player, Mayhem.id("poseidon"), 1);
		check(helper, value(player, 0.5, 0.2, 0, 0, 0), "two");
		AugmentService.giveAugment(player, Mayhem.id("water_pressure"), 1);
		check(helper, value(player, 0.5, 0.5, 0.05, 0, 0), "three, with Water Pressure");
		AugmentService.giveAugment(player, Mayhem.id("water_bomb"), 1);
		check(helper, value(player, 0.5, 0.5, 0.05, 0.2, 1), "four");
		helper.succeed();
	}

	private static boolean value(ServerPlayer player, double... wanted) {
		var attributes = List.of(ModAttributes.WATER_RESIST, ModAttributes.WATER_DAMAGE, ModAttributes.WATER_PRISON_CHANCE, ModAttributes.PRISON_BONUS,
				ModAttributes.PRISON_DURATION);
		for (int i = 0; i < wanted.length; i++) {
			if (Math.abs(ModAttributes.value(player, attributes.get(i)) - wanted[i]) > 0.001) {
				return false;
			}
		}
		return true;
	}

	/** 폭풍우: 비 12번 + 낙뢰 4번 + 물 감옥 */
	@GameTest(maxTicks = 100)
	public void rainstormRainsAndStrikes(GameTestHelper helper) {
		ServerPlayer player = start(helper);
		LivingEntity target = dummy(helper, 4, 4);
		LivingEntity outside = dummy(helper, 4, 4);
		outside.setPos(target.position().add(7, 0, 0));
		int[] bolts = new int[1];
		check(helper, Hydromancer.rainstorm(at(player, target)), "cast");
		for (int t = 1; t <= 66; t++) {
			helper.runAfterDelay(t, () -> bolts[0] += (int) helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.LightningBolt.class,
					target.getBoundingBox().inflate(3), bolt -> bolt.tickCount <= 1).stream().map(net.minecraft.world.entity.Entity::getId).filter(SEEN::add).count());
		}
		helper.runAfterDelay(20, () -> check(helper, WaterPrison.active(target), "imprisoned while it rains"));
		helper.runAfterDelay(68, () -> {
			float lost = 200 - target.getHealth();
			check(helper, bolts[0] == 4, "four bolts, " + bolts[0]);
			check(helper, lost >= 12 + 4 * 5, "rain and lightning, " + lost);
			check(helper, outside.getHealth() == 200, "nothing outside");
			check(helper, player.getHealth() == player.getMaxHealth(), "not the caster");
			outside.discard();
			finish(helper, target);
		});
	}

	private static final java.util.Set<Integer> SEEN = new java.util.HashSet<>();

	/** 소용돌이: 가운데로 끌고 0.5초마다 2 */
	@GameTest(maxTicks = 100)
	public void whirlpoolDragsAndHurts(GameTestHelper helper) {
		ServerPlayer player = start(helper);
		LivingEntity target = dummy(helper, 6, 4);
		target.setNoGravity(false);
		((net.minecraft.world.entity.Mob) target).setNoAi(false);
		Vec3 centre = helper.absoluteVec(new Vec3(3.5, 2, 4.5));
		double before = target.position().subtract(centre).horizontalDistance();
		Hydromancer.whirlpool(new Skill.Context(player, 1, null, 0, null, BlockPos.containing(centre), null));
		helper.runAfterDelay(55, () -> check(helper, target.position().subtract(centre).horizontalDistance() < 1.2,
				"dragged in, " + target.position().subtract(centre).horizontalDistance() + " from " + before));
		helper.runAfterDelay(66, () -> {
			check(helper, near(200 - target.getHealth(), 12), "six times 2, " + (200 - target.getHealth()));
			finish(helper, target);
		});
	}

	@GameTest(maxTicks = 60)
	public void waterBombBursts(GameTestHelper helper) {
		ServerPlayer player = start(helper);
		LivingEntity target = dummy(helper, 1, 6);
		face(player, target);
		Hydromancer.waterBomb(new Skill.Context(player, 1, null, 0));
		helper.runAfterDelay(12, () -> {
			float lost = 200 - target.getHealth();
			check(helper, near(lost, 8), "8 once, " + lost);
			check(helper, WaterPrison.active(target) && player.getHealth() == player.getMaxHealth(), "imprisoned, the thrower is not hurt");
			finish(helper, target);
		});
	}

	@GameTest(maxTicks = 80)
	public void waterJetSpraysAhead(GameTestHelper helper) {
		ServerPlayer player = start(helper);
		LivingEntity target = dummy(helper, 1, 6);
		LivingEntity aside = dummy(helper, 6, 2);
		face(player, target);
		Hydromancer.waterJet(new Skill.Context(player, 1, null, 0));
		helper.runAfterDelay(50, () -> {
			check(helper, near(200 - target.getHealth(), 12), "eight times 1.5, " + (200 - target.getHealth()));
			check(helper, aside.getHealth() == 200, "only ahead");
			aside.discard();
			finish(helper, target);
		});
	}

	private static Skill.Context at(ServerPlayer player, LivingEntity target) {
		return new Skill.Context(player, 1, null, 0, null, target.blockPosition(), null);
	}

	private static void face(ServerPlayer player, LivingEntity target) {
		player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter());
	}

	private static float drown(ServerPlayer player, LivingEntity target, float amount) {
		float before = target.getHealth();
		AugmentDamage.deal(player, target, target.damageSources().drown(), amount, false);
		return before - target.getHealth();
	}

	private static float strike(ServerPlayer player, LivingEntity target) {
		float before = target.getHealth();
		target.damageCooldownTime = 0;
		target.hurtServer(player.level(), player.damageSources().playerAttack(player), 10);
		return before - target.getHealth();
	}

	private static boolean near(float a, float b) {
		return Math.abs(a - b) < 0.05F;
	}

	/** 낙뢰에 변하지 않는 몹: 체력 200, 방어력 0 */
	private static LivingEntity dummy(GameTestHelper helper, int x, int z) {
		var cow = helper.spawn(EntityTypes.COW, new BlockPos(x, 2, z), EntitySpawnReason.COMMAND);
		cow.setNoAi(true);
		cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
		cow.setHealth(200);
		return cow;
	}

	private static ServerPlayer start(GameTestHelper helper) {
		GameState state = GameState.get(helper.getLevel().getServer());
		state.reset();
		if (state.battleRoyale()) {
			state.setBattleRoyale(false);
		}
		state.start();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.snapTo(helper.absoluteVec(new Vec3(1.5, 2, 1.5)));
		AugmentService.resetIfNewGame(player);
		player.getAttribute(ModAttributes.CRIT_CHANCE).setBaseValue(0);
		return player;
	}

	private static void finish(GameTestHelper helper, LivingEntity target) {
		target.discard();
		helper.succeed();
	}

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}
}
