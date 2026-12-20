package com.mayhem.test;

import com.mayhem.Mayhem;
import com.mayhem.augment.AugmentBans;
import com.mayhem.augment.AugmentOffer;
import com.mayhem.augment.AugmentRegistry;
import com.mayhem.augment.AugmentService;
import com.mayhem.augment.AugmentTier;
import com.mayhem.combat.Guards;
import com.mayhem.game.GameState;
import com.mayhem.game.Presets;
import com.mayhem.item.GoldenCrownItem;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** 2026-12-20 편집기 반영: 증강 밴·아레나 프리셋 밴, 왕관의 무게 단계, 절대 방어 해금 피해 계산. */
public class BanGameTests {
	/** 밴한 증강은 후보에 나오지 않는다. 밴은 전역이라 같은 tick 안에서 되돌린다. */
	@GameTest
	public void bannedAugmentsAreNeverOffered(GameTestHelper helper) {
		ServerPlayer player = start(helper);
		MinecraftServer server = helper.getLevel().getServer();
		AugmentBans bans = AugmentBans.get(server);
		List<Identifier> before = bans.list();
		Identifier keep = Mayhem.id("sans");
		try {
			AugmentRegistry.lookup(server).listElements()
					.filter(h -> h.value().tier() == AugmentTier.DIAMOND && !h.key().identifier().equals(keep))
					.forEach(h -> bans.ban(h.key().identifier(), true));
			check(helper, AugmentService.forceOffer(player, AugmentTier.DIAMOND) == AugmentService.Result.OK, "offer opened");
			List<Identifier> offered = AugmentService.data(player).offer().orElseThrow().slots().stream()
					.map(AugmentOffer.Slot::augment).toList();
			check(helper, offered.equals(List.of(keep)), "only the unbanned augment: " + offered);
			int changed = AugmentBans.banSynergy(server, "miner", false);
			check(helper, changed > 0 && !AugmentBans.banned(server, Mayhem.id("ore_god")), "synergy unban: " + changed);
		} finally {
			bans.set(before);
		}
		helper.succeed();
	}

	/** 아레나 프리셋: 바다의 축복을 뺀 광부·상인 전부와 식목일·장작 패기·찹트리·외톨이 늑대를 밴한다. */
	@GameTest
	public void arenaPresetBansMinerAndMerchant(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		List<Identifier> banned = Presets.read(server, "@arena").orElseThrow().bannedAugments();
		for (String id : List.of("ore_god", "vein_nuker", "black_market", "interest", "arbor_day", "wood_splitter", "chop_tree",
				"lone_wolf")) {
			check(helper, banned.contains(Mayhem.id(id)), "arena bans " + id);
		}
		check(helper, !banned.contains(Mayhem.id("sea_blessing")), "sea blessing stays");
		check(helper, Presets.read(server, "@classic").orElseThrow().bannedAugments().isEmpty(), "classic bans nothing");
		helper.succeed();
	}

	@GameTest
	public void crownWeightStepsEveryFiveMinutes(GameTestHelper helper) {
		check(helper, GoldenCrownItem.steps(299, GoldenCrownItem.STEP_TICKS) == 0, "nothing before 5 minutes");
		check(helper, GoldenCrownItem.steps(300, GoldenCrownItem.STEP_TICKS) == 1, "I after 5 minutes");
		check(helper, GoldenCrownItem.steps(60, GoldenCrownItem.BR_STEP_TICKS) == 1, "battle royale: every minute");
		check(helper, GoldenCrownItem.steps(3600, GoldenCrownItem.BR_STEP_TICKS) == 3, "capped at III");
		helper.succeed();
	}

	/** 절대 방어 해금 통계는 방어력을 적용한 뒤의 피해로 센다. */
	@GameTest
	public void shieldBlockedCountsReducedDamage(GameTestHelper helper) {
		ServerPlayer player = start(helper);
		near(helper, Guards.afterReductions(player, player.damageSources().generic(), 10), 10, "no armor");
		// 장비 속성은 tick에 붙으므로 방어력 속성을 직접 올린다
		player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(14);
		float reduced = Guards.afterReductions(player, helper.getLevel().damageSources().mobAttack(player), 10);
		check(helper, reduced < 8, "armor reduces it: " + reduced);
		helper.succeed();
	}

	/** 와! + 불사조: 회피 확률이 0이면 알이 되고, 바로 부화하지 않는다(제보: 바로 부활). */
	@GameTest(maxTicks = 200)
	public void sansWithPhoenixDoesNotHatchAtOnce(GameTestHelper helper) {
		ServerPlayer player = start(helper);
		player.getAbilities().invulnerable = false;
		player.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
		AugmentService.giveAugment(player, Mayhem.id("sans"), 1);
		AugmentService.giveAugment(player, Mayhem.id("phoenix"), 1);
		com.mayhem.augment.AugmentMarks.set(player, "sans_loss", 99000);
		check(helper, Guards.sansChance(player) == 0, "chance used up");
		player.hurtServer(helper.getLevel(), player.damageSources().generic(), 1000);
		check(helper, player.isAlive() && com.mayhem.combat.Phoenix.shielded(player), "became an egg");
		helper.runAfterDelay(20, () -> {
			check(helper, com.mayhem.combat.Phoenix.shielded(player), "still an egg a second later");
			helper.succeed();
		});
	}

	/** 아서왕(히든 시너지): 엑스칼리버만 있으면 드러나지 않고, 왕관의 무게까지 가지면 켜져 엑스칼리버에 인챈트가 붙는다. */
	@GameTest
	public void kingArthurHiddenUntilActive(GameTestHelper helper) {
		ServerPlayer player = start(helper);
		MinecraftServer server = helper.getLevel().getServer();
		AugmentService.giveAugment(player, Mayhem.id("excalibur"), 1);
		var roster = com.mayhem.network.AugmentNetworking.rosterEntry(server, player);
		check(helper, roster.synergies().stream().noneMatch(s -> s.synergy().getPath().equals("king_arthur")), "hidden before");
		check(helper, roster.owned().stream().noneMatch(o -> o.tags().contains("king_arthur")), "tag hidden before");
		AugmentService.giveAugment(player, Mayhem.id("crown_weight"), 1);
		check(helper, com.mayhem.augment.ModAttributes.value(player, com.mayhem.augment.ModAttributes.KING_ARTHUR) > 0, "synergy on");
		roster = com.mayhem.network.AugmentNetworking.rosterEntry(server, player);
		check(helper, roster.synergies().stream().anyMatch(s -> s.synergy().getPath().equals("king_arthur") && s.anyActive()), "shown when on");
		net.minecraft.world.item.ItemStack sword = new net.minecraft.world.item.ItemStack(com.mayhem.item.ModItems.EXCALIBUR);
		check(helper, com.mayhem.item.KingArthur.apply(player, sword, true), "enchanted");
		var sharpness = helper.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
				.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS);
		check(helper, net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(sharpness, sword) == 5, "sharpness V");
		com.mayhem.item.KingArthur.apply(player, sword, false);
		check(helper, net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(sharpness, sword) == 0, "removed when off");
		helper.succeed();
	}

	/** 피해 로그 키: 스킬·소환수 속성은 보유 증강으로, 무기는 아이템 id로 */
	@GameTest
	public void damageLogKeysResolveAugments(GameTestHelper helper) {
		ServerPlayer player = start(helper);
		AugmentService.giveAugment(player, Mayhem.id("gravity_well"), 1);
		AugmentService.giveAugment(player, Mayhem.id("vex_pact"), 1);
		AugmentService.giveAugment(player, Mayhem.id("dual_blades"), 1);
		java.util.function.BiFunction<com.mayhem.combat.DamageCredit.Source, String, String> key = (source, label) ->
				com.mayhem.game.GameResults.logKey(new com.mayhem.combat.DamageCredit.Credit(player, player, 1, source, label));
		check(helper, key.apply(com.mayhem.combat.DamageCredit.Source.AUGMENT, "gravity_well").equals("a|mayhem:gravity_well"), "skill");
		check(helper, key.apply(com.mayhem.combat.DamageCredit.Source.AUGMENT, "dual_blades").equals("a|mayhem:dual_blades"), "attribute");
		check(helper, key.apply(com.mayhem.combat.DamageCredit.Source.PET, "summon_vex").equals("p|mayhem:vex_pact"), "pet");
		check(helper, key.apply(com.mayhem.combat.DamageCredit.Source.PET, "minecraft:wolf").equals("pe|minecraft:wolf"), "tamed");
		check(helper, key.apply(com.mayhem.combat.DamageCredit.Source.AUGMENT, "meteor").equals("a?|meteor"), "unknown");
		helper.succeed();
	}

	private static ServerPlayer start(GameTestHelper helper) {
		GameState state = GameState.get(helper.getLevel().getServer());
		state.reset();
		if (state.battleRoyale()) {
			state.setBattleRoyale(false);
		}
		state.start();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.snapTo(helper.absoluteVec(new Vec3(1, 2, 1)));
		AugmentService.resetIfNewGame(player);
		return player;
	}

	private static void near(GameTestHelper helper, float actual, float expected, String message) {
		check(helper, Math.abs(actual - expected) < 0.01F, message + ": " + actual);
	}

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}
}