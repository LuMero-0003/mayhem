package com.mayhem.test;

import com.mayhem.Mayhem;
import com.mayhem.augment.AugmentOffer;
import com.mayhem.augment.AugmentRegistry;
import com.mayhem.augment.AugmentService;
import com.mayhem.augment.AugmentTier;
import com.mayhem.augment.ModAttributes;
import com.mayhem.augment.effect.RegistryFilter;
import com.mayhem.combat.Crits;
import com.mayhem.combat.Keraunos;
import com.mayhem.combat.KeraunosBolt;
import com.mayhem.item.ModItems;
import com.mayhem.pet.Companions;
import com.mayhem.wild.Sailor;
import com.mayhem.wild.Triaina;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 올림포스·제우스(케라우노스)·하데스(퀴네에·케르베로스)·포세이돈 트리아이나(2026-12-21). */
public class OlympusGameTests {
	private static final Identifier ZEUS = Mayhem.id("zeus");
	private static final Identifier HADES = Mayhem.id("hades");

	/** 제우스·하데스는 exclusive라 네더라이트 추첨에 나오지 않는다 */
	@GameTest(maxTicks = 40)
	public void godsAreExclusive(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		check(helper, AugmentRegistry.get(server, ZEUS).map(d -> d.exclusive()).orElse(false), "zeus exclusive");
		check(helper, AugmentRegistry.get(server, HADES).map(d -> d.exclusive()).orElse(false), "hades exclusive");
		check(helper, AugmentRegistry.get(server, Mayhem.id("cyclops_brothers")).isPresent(), "cyclops loaded");
		ServerPlayer player = player(helper, "poseidon");
		for (int i = 0; i < 40 && AugmentService.forceOffer(player, AugmentTier.NETHERITE) == AugmentService.Result.OK; i++) {
			List<Identifier> cards = AugmentService.data(player).offer().orElseThrow().slots().stream().map(AugmentOffer.Slot::augment).toList();
			check(helper, !cards.contains(ZEUS) && !cards.contains(HADES), "netherite draw has no gods: " + cards);
		}
		helper.succeed();
	}

	/** 포세이돈 + 키클롭스 삼형제 = 올림포스: 제우스·하데스 두 장(리롤 불가), 제우스를 고르면 케라우노스 */
	@GameTest(maxTicks = 40)
	public void olympusOffersGods(GameTestHelper helper) {
		ServerPlayer player = player(helper, "poseidon");
		AugmentService.giveAugment(player, Mayhem.id("cyclops_brothers"), 1);
		AugmentOffer offer = AugmentService.data(player).offer().orElse(null);
		check(helper, offer != null, "an offer opened");
		check(helper, offer.tier() == AugmentTier.NETHERITE && !offer.canReroll(), "netherite, no reroll");
		check(helper, offer.slots().stream().map(AugmentOffer.Slot::augment).toList().equals(List.of(ZEUS, HADES)), "zeus and hades");
		check(helper, AugmentService.pick(player, 0) == AugmentService.Result.OK, "picked zeus");
		check(helper, AugmentService.data(player).stacks(ZEUS) == 1, "owns zeus");
		check(helper, player.getInventory().contains(s -> s.is(ModItems.KERAUNOS)), "got keraunos");
		helper.succeed();
	}

	@GameTest(maxTicks = 40)
	public void triainaEvolves(GameTestHelper helper) {
		ServerPlayer player = player(helper, "cyclops_brothers");
		ItemStack trident = new ItemStack(Items.TRIDENT);
		CustomData.update(DataComponents.CUSTOM_DATA, trident, tag -> tag.putBoolean(Sailor.MARK, true));
		player.getInventory().setItem(9, trident);
		ItemStack held = player.getInventory().getItem(9);
		Triaina.update(player);
		check(helper, !Triaina.is(held), "no poseidon, still a trident");
		AugmentService.giveAugment(player, Mayhem.id("poseidon"), 1);
		Triaina.update(player);
		check(helper, Triaina.is(held), "evolved");
		check(helper, Crits.weaponBonus(held) == 0.20 && Crits.weaponDamage(held) == 0.10, "triaina crits");
		// 플레이어 기본 공격력 1 + 무기 9 = 10
		check(helper, Math.abs(com.mayhem.combat.DualBlades.itemDamage(held) + 1 - Triaina.MELEE_DAMAGE) < 0.01,
				"melee 10: " + com.mayhem.combat.DualBlades.itemDamage(held));
		AugmentService.removeAugment(player, Mayhem.id("poseidon"), 1);
		Triaina.update(player);
		check(helper, !Triaina.is(held) && held.is(Items.TRIDENT) && Sailor.isSailorTrident(held), "reverted");
		helper.succeed();
	}

	@GameTest(maxTicks = 200)
	public void keraunosThrowsLightning(GameTestHelper helper) {
		ItemStack keraunos = new ItemStack(ModItems.KERAUNOS);
		check(helper, Crits.weaponBonus(keraunos) == 0.30 && Crits.weaponDamage(keraunos) == 0.20, "keraunos crits");
		for (String filter : new String[] {"#minecraft:swords", "#minecraft:axes", "#minecraft:spears", "minecraft:trident", "minecraft:mace"}) {
			RegistryFilter parsed = RegistryFilter.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
					new com.google.gson.JsonPrimitive(filter)).getOrThrow();
			check(helper, parsed.matches(keraunos), "counts as " + filter);
		}
		check(helper, !RegistryFilter.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
				new com.google.gson.JsonPrimitive("#mayhem:non_sword_weapons")).getOrThrow().matches(keraunos), "no non-sword penalty");
		ServerPlayer player = player(helper, "cyclops_brothers");
		check(helper, Keraunos.chargeTicks(player) == 8, "charge 10 - 25% = 8 ticks: " + Keraunos.chargeTicks(player));
		Zombie husk = helper.spawnWithNoFreeWill(EntityTypes.HUSK, new BlockPos(3, 2, 8));
		player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, keraunos);
		Keraunos.throwBolt(player, keraunos);
		AABB area = new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(16);
		check(helper, !helper.getLevel().getEntitiesOfClass(KeraunosBolt.class, area, b -> true).isEmpty(), "bolt thrown");
		check(helper, player.getMainHandItem().is(ModItems.KERAUNOS), "keraunos stays in hand");
		helper.succeedWhen(() -> {
			check(helper, husk.getHealth() < husk.getMaxHealth() || !husk.isAlive(), "husk hit");
			check(helper, helper.getLevel().getEntitiesOfClass(KeraunosBolt.class, area, b -> true).isEmpty(), "bolt gone");
			check(helper, player.getHealth() >= player.getMaxHealth(), "thrower unharmed: " + player.getHealth() + " " + player.getLastDamageSource());
		});
	}

	/** 케라우노스도 다중 발사(±10° 2발)·분열(번개마다 1발 더)을 받는다: 1 → 3 → 6발 */
	@GameTest(maxTicks = 40)
	public void keraunosVolleyAndSplit(GameTestHelper helper) {
		ServerPlayer player = player(helper, "cyclops_brothers");
		ItemStack keraunos = new ItemStack(ModItems.KERAUNOS);
		player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, keraunos);
		player.setXRot(-60F);
		AABB area = new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(16);
		var id = com.mayhem.Mayhem.id("test_keraunos_copies");
		player.getAttribute(com.mayhem.combat.Archery.VOLLEY).addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(id, 1,
				net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
		Keraunos.throwBolt(player, keraunos);
		int volley = helper.getLevel().getEntitiesOfClass(KeraunosBolt.class, area, b -> b.getOwner() == player).size();
		player.getAttribute(com.mayhem.combat.Archery.SPLIT).addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(id, 1,
				net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
		Keraunos.throwBolt(player, keraunos);
		int both = helper.getLevel().getEntitiesOfClass(KeraunosBolt.class, area, b -> b.getOwner() == player).size() - volley;
		helper.getLevel().getEntitiesOfClass(KeraunosBolt.class, area, b -> b.getOwner() == player).forEach(KeraunosBolt::discard);
		check(helper, volley == 3 && both == 6, "volley 3, volley + split 6: " + volley + " " + both);
		helper.succeed();
	}
	/** 퀴네에: 화살이 통과한다. 케르베로스가 소환된다 */
	@GameTest(maxTicks = 120)
	public void hadesVeilAndCerberus(GameTestHelper helper) {
		ServerPlayer player = player(helper, "hades");
		check(helper, player.getAttributeValue(ModAttributes.HADES_VEIL) > 0, "veil on");
		Zombie husk = helper.spawnWithNoFreeWill(EntityTypes.HUSK, new BlockPos(3, 2, 6));
		Arrow arrow = new Arrow(EntityTypes.ARROW, helper.getLevel());
		arrow.setPos(player.getEyePosition().add(0, -0.3, 2));
		arrow.setDeltaMovement(new Vec3(0, 0, -1.5));
		arrow.setOwner(husk);
		helper.getLevel().addFreshEntity(arrow);
		helper.runAfterDelay(30, () -> {
			check(helper, player.getHealth() >= player.getMaxHealth(), "arrow passed through: " + player.getHealth());
			helper.succeedWhen(() -> {
				var cerberus = Companions.companion(player, Companions.Kind.CERBERUS);
				check(helper, cerberus instanceof LivingEntity living && living.getMaxHealth() >= 100, "cerberus summoned");
			});
		});
	}

	/** 케르베로스는 소환수라 조련사(pet_*)와 소환사(summon_*) 보너스를 둘 다 받는다 */
	@GameTest(maxTicks = 120)
	public void cerberusGetsTamerAndSummonerBonus(GameTestHelper helper) {
		ServerPlayer player = player(helper, "hades");
		boost(player, com.mayhem.pet.TamerBonus.HEALTH, 0.5);
		boost(player, ModAttributes.SUMMON_HEALTH, 0.5);
		boost(player, com.mayhem.pet.TamerBonus.DAMAGE, 0.2);
		boost(player, ModAttributes.SUMMON_DAMAGE, 0.3);
		helper.succeedWhen(() -> {
			var cerberus = Companions.companion(player, Companions.Kind.CERBERUS);
			check(helper, cerberus instanceof LivingEntity, "cerberus summoned");
			LivingEntity living = (LivingEntity) cerberus;
			com.mayhem.pet.TamerBonus.apply(helper.getLevel().getServer(), living);
			double health = living.getMaxHealth();
			double attack = living.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
			check(helper, Math.abs(health - 200) < 0.01, "health 100 x (1 + 0.5 + 0.5): " + health);
			check(helper, Math.abs(attack - 15) < 0.01, "attack 10 x (1 + 0.2 + 0.3): " + attack);
		});
	}

	private static void boost(ServerPlayer player, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
			double amount) {
		player.getAttribute(attribute).addOrUpdateTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
				Mayhem.id("test_" + attribute.unwrapKey().orElseThrow().identifier().getPath()), amount,
				net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
	}

	private static ServerPlayer player(GameTestHelper helper, String augment) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.getAbilities().invulnerable = false;
		player.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
		Vec3 at = helper.absoluteVec(new Vec3(3.5, 2, 2.5));
		player.snapTo(at.x, at.y, at.z, 0, 0);
		player.setYHeadRot(0);
		AugmentService.giveAugment(player, Mayhem.id(augment), 1);
		check(helper, AugmentService.data(player).owned().containsKey(Mayhem.id(augment)), "has " + augment);
		player.setHealth(player.getMaxHealth());
		return player;
	}

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}
}
