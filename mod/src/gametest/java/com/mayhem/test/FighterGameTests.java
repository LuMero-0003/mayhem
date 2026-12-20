package com.mayhem.test;

import com.mayhem.Mayhem;
import com.mayhem.augment.AugmentService;
import com.mayhem.augment.ModAttributes;
import com.mayhem.augment.ScaledEffects;
import com.mayhem.combat.Fighter;
import com.mayhem.item.ModItems;
import com.mayhem.skill.SkillService;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** 격투가(2026-12-21): 맨손 조건·연타·무적 시간 무시·받아치기·가드·발경·어퍼컷·철인의 몸·백열권. */
public class FighterGameTests {
	/** 맨손 공격력 보너스는 주 손이 비었을 때만(케라우노스·검을 들면 없음) */
	@GameTest
	public void unarmedBonusOnlyBareHanded(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		AugmentService.giveAugment(player, Mayhem.id("iron_fist"), 1);
		ScaledEffects.update(player);
		check(helper, Math.abs(player.getAttributeValue(Attributes.ATTACK_DAMAGE) - 4) < 0.01,
				"bare hand 1 + 3: " + player.getAttributeValue(Attributes.ATTACK_DAMAGE));
		// mock 플레이어는 tick을 돌지 않아 아이템 자체 공격력은 붙지 않는다: 맨손 보너스(+3)가 빠졌는지만 본다
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.KERAUNOS));
		ScaledEffects.update(player);
		check(helper, player.getAttributeValue(Attributes.ATTACK_DAMAGE) < 1.01,
				"no fist bonus with keraunos: " + player.getAttributeValue(Attributes.ATTACK_DAMAGE));
		helper.succeed();
	}

	/** 6단계 무적 시간 무시 + 연타: 바로 두 번 친 피해가 모두 들어가고 두 번째는 +8% */
	@GameTest
	public void comboStacksWithoutCooldown(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		boost(player, ModAttributes.FIST_NO_IFRAMES, 1);
		boost(player, ModAttributes.FIST_COMBO, 0.08);
		IronGolem golem = helper.spawnWithNoFreeWill(EntityTypes.IRON_GOLEM, new BlockPos(3, 2, 4));
		float before = golem.getHealth();
		punch(player, golem, 1);
		punch(player, golem, 1);
		float lost = before - golem.getHealth();
		check(helper, Math.abs(lost - 2.08F) < 0.02F, "1 + 1.08 = " + lost);
		helper.succeed();
	}

	/** 받아치기: 맞은 직후 첫 맨손 공격만 확정 치명타(1.5배) */
	@GameTest
	public void counterPunchCrits(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		boost(player, ModAttributes.COUNTER_PUNCH, 1);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, new BlockPos(3, 2, 5));
		player.hurtServer(helper.getLevel(), player.damageSources().mobAttack(zombie), 2);
		IronGolem first = helper.spawnWithNoFreeWill(EntityTypes.IRON_GOLEM, new BlockPos(1, 2, 4));
		IronGolem second = helper.spawnWithNoFreeWill(EntityTypes.IRON_GOLEM, new BlockPos(5, 2, 4));
		float a = first.getHealth();
		punch(player, first, 1);
		check(helper, Math.abs(a - first.getHealth() - 1.5F) < 0.02F, "counter crit: " + (a - first.getHealth()));
		float b = second.getHealth();
		punch(player, second, 1);
		check(helper, Math.abs(b - second.getHealth() - 1F) < 0.02F, "only once: " + (b - second.getHealth()));
		helper.succeed();
	}

	/** 가드 자세: 웅크린 맨손이면 앞에서 받는 근접 피해 −40%, 뒤에서는 그대로 */
	@GameTest
	public void guardStanceFront(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		boost(player, ModAttributes.GUARD_STANCE, 0.4);
		player.setShiftKeyDown(true);
		Zombie front = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, new BlockPos(3, 2, 5));
		Zombie back = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, new BlockPos(3, 2, 0));
		player.hurtServer(helper.getLevel(), player.damageSources().mobAttack(front), 10);
		check(helper, Math.abs(player.getHealth() - 14) < 0.05F, "front 10 -> 6: " + player.getHealth());
		player.setHealth(20);
		player.damageCooldownTime = 0;
		player.setInvulnerableTime(0);
		player.hurtServer(helper.getLevel(), player.damageSources().mobAttack(back), 10);
		check(helper, Math.abs(player.getHealth() - 10) < 0.05F, "back 10: " + player.getHealth());
		helper.succeed();
	}

	/** 발경: 뒤 2칸 안의 대상에게 50% 관통 피해, 3초 동안 다시 나가지 않음 */
	@GameTest
	public void innerForcePierces(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		boost(player, ModAttributes.INNER_FORCE, 0.5);
		IronGolem target = helper.spawnWithNoFreeWill(EntityTypes.IRON_GOLEM, new BlockPos(3, 2, 4));
		IronGolem behind = helper.spawnWithNoFreeWill(EntityTypes.IRON_GOLEM, new BlockPos(3, 2, 6));
		float b = behind.getHealth();
		punch(player, target, 4);
		check(helper, Math.abs(b - behind.getHealth() - 2F) < 0.05F, "pierced half: " + (b - behind.getHealth()));
		behind.damageCooldownTime = 0;
		behind.setInvulnerableTime(0);
		target.damageCooldownTime = 0;
		target.setInvulnerableTime(0);
		float again = behind.getHealth();
		punch(player, target, 4);
		check(helper, behind.getHealth() == again, "cooldown 3s");
		helper.succeed();
	}

	/** 어퍼컷: 웅크리고 맨손으로 치면 다음 tick에 띄우고, 낙하 피해는 띄운 플레이어 몫 */
	@GameTest
	public void uppercutLaunches(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		boost(player, ModAttributes.UPPERCUT, 1);
		player.setShiftKeyDown(true);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, new BlockPos(3, 2, 4));
		punch(player, zombie, 1);
		helper.runAfterDelay(2, () -> {
			check(helper, Fighter.launcher(zombie) == player, "launcher recorded");
			check(helper, zombie.getDeltaMovement().y > 0.5, "launched up: " + zombie.getDeltaMovement());
			var credit = com.mayhem.combat.DamageCredit.attacker(zombie, zombie.damageSources().fall());
			check(helper, credit == player, "fall damage credited to the puncher");
			helper.succeed();
		});
	}

	/** 철인의 몸: 빈 장비 칸(6칸)마다 방어력 +3, 방어 강도 +0.5. 무기를 들면 한 칸 줄어든다. */
	@GameTest
	public void ironBodyCountsEmptySlots(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		boost(player, ModAttributes.IRON_BODY, 3);
		helper.runAfterDelay(6, () -> {
			check(helper, Math.abs(player.getAttributeValue(Attributes.ARMOR) - 18) < 0.01, "armor 18: " + player.getAttributeValue(Attributes.ARMOR));
			check(helper, Math.abs(player.getAttributeValue(Attributes.ARMOR_TOUGHNESS) - 3) < 0.01, "toughness 3");
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
			helper.runAfterDelay(6, () -> {
				check(helper, Math.abs(player.getAttributeValue(Attributes.ARMOR) - 15) < 0.01, "armor 15");
				helper.succeed();
			});
		});
	}

	/** 백열권: 맨손일 때만 쓰고, 앞의 대상에게 2초 동안 여러 번 피해 */
	@GameTest(maxTicks = 80)
	public void hundredFistsBarrage(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		AugmentService.giveAugment(player, Mayhem.id("hundred_fists"), 1);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
		check(helper, SkillService.useActive(player, 0) != SkillService.Result.OK, "needs a bare hand");
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		IronGolem golem = helper.spawnWithNoFreeWill(EntityTypes.IRON_GOLEM, new BlockPos(3, 2, 4));
		float before = golem.getHealth();
		check(helper, SkillService.useActive(player, 0) == SkillService.Result.OK, "used");
		helper.runAfterDelay(Fighter.HUNDRED_TICKS + 4, () -> {
			// 공격력 1 × 40% × (처음 1번 + 2 tick마다 19번) = 8. 병렬로 도는 다른 테스트가 게임을 끝내면(스킬 불가) 일찍 멈출 수 있어
			// 여러 번 맞았는지만 본다
			float lost = before - golem.getHealth();
			check(helper, lost > 1.1F && lost < 8.1F, "barrage hit several times: " + lost);
			helper.succeed();
		});
	}

	/** 맨손 근접 한 대(바닐라 공격 피해) */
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
		// 무작위 치명타 없이 계산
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
