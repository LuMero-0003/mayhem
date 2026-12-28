package com.mayhem.test;

import static com.mayhem.test.RaidGameTests.check;
import static com.mayhem.test.RaidGameTests.endRaid;
import static com.mayhem.test.RaidGameTests.fightRaid;
import static com.mayhem.test.RaidGameTests.plainBoss;

import com.mayhem.Mayhem;
import com.mayhem.augment.AugmentRegistry;
import com.mayhem.augment.AugmentService;
import com.mayhem.raid.Arena;
import com.mayhem.item.JobChestplates;
import com.mayhem.network.RaidActionPayload;
import com.mayhem.raid.BossRaid;
import com.mayhem.raid.RaidJobs;
import com.mayhem.raid.RaidNetworking;
import com.mayhem.raid.RaidPhase;
import com.mayhem.raid.RaidState;
import com.mayhem.raid.RaidTestAccess;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

/** 보스전 토벌자 직업: 카드, 고유 흉갑, 기본템, 보급·제작 금지, 디버프 보정, 아군 보조. */
public class RaidJobGameTests {
	/** 걸어 두는 피해는 2배(점화·위더·독), 자주 걸 수 없는 빙결은 3배이고, 때린 사람의 무적 시간에 막히지 않는다 */
	@GameTest
	public void debuffDamageIsRaised(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = plainBoss(helper, players);
		ServerPlayer hunter = players.get(1);
		var sources = boss.damageSources();
		// 냉기는 파성거인의 약점이라 다시 2배
		check(helper, lostAfterHit(boss, hunter, sources.onFire()) == 2F, "burning " + lostAfterHit(boss, hunter, sources.onFire()));
		check(helper, lostAfterHit(boss, hunter, sources.wither()) == 2F, "wither " + lostAfterHit(boss, hunter, sources.wither()));
		check(helper, lostAfterHit(boss, hunter, sources.magic()) == 2F, "poison " + lostAfterHit(boss, hunter, sources.magic()));
		check(helper, lostAfterHit(boss, hunter, sources.freeze()) == 6F, "freezing " + lostAfterHit(boss, hunter, sources.freeze()));
		// 물약의 즉시 피해는 건 사람이 있으므로 디버프가 아니다
		boss.setHealth(3100F);
		BossRaid.tick(helper.getLevel().getServer());
		for (int i = 0; i < 20; i++) {
			BossRaid.tick(helper.getLevel().getServer());
		}
		boss.hurtServer(boss.level(), sources.indirectMagic(hunter, hunter), 1);
		check(helper, boss.getHealth() == 3099F, "a splash potion as it is, health " + boss.getHealth());
		endRaid(helper);
		helper.succeed();
	}

	/** 방금 세게 때린 사람이 있어도 1짜리 디버프 피해가 들어간 양 */
	private static float lostAfterHit(ServerPlayer boss, ServerPlayer hunter, DamageSource debuff) {
		boss.hurtServer(boss.level(), hunter.damageSources().indirectMagic(hunter, hunter), 20);
		boss.setHealth(3100F);
		boss.setLastHurtByPlayer(hunter, 100);
		boss.hurtServer(boss.level(), debuff, 1);
		return 3100F - boss.getHealth();
	}

	/** 보급: 흉갑은 없고, 방어구는 철이 기본, 다이아는 매우 드물다 */
	@GameTest
	public void suppliesHaveIronArmorAndNoChestplates(GameTestHelper helper) {
		var level = helper.getLevel();
		var table = level.getServer().reloadableRegistries().getLootTable(Arena.LOOT);
		var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO).create(LootContextParamSets.CHEST);
		int iron = 0;
		int diamond = 0;
		for (int i = 0; i < 1000; i++) {
			for (ItemStack stack : table.getRandomItems(params, i)) {
				EquipmentSlot slot = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL).getEquipmentSlotForItem(stack);
				check(helper, slot != EquipmentSlot.CHEST, "no chestplates, got " + stack);
				if (slot.isArmor()) {
					boolean isIron = stack.is(Items.IRON_HELMET) || stack.is(Items.IRON_LEGGINGS) || stack.is(Items.IRON_BOOTS);
					iron += isIron ? 1 : 0;
					diamond += isIron ? 0 : 1;
				}
			}
		}
		check(helper, iron > 300 && diamond > 0 && diamond * 10 < iron, "iron " + iron + ", diamond " + diamond);
		helper.succeed();
	}

	/** 보스전에서는 제작 결과가 나오지 않는다 */
	@GameTest
	public void noCraftingInARaid(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer hunter = players.get(1);
		var grid = hunter.inventoryMenu.getCraftSlots();
		grid.setItem(0, new ItemStack(Items.OAK_LOG));
		check(helper, hunter.inventoryMenu.getSlot(0).getItem().isEmpty(), "crafted " + hunter.inventoryMenu.getSlot(0).getItem());
		grid.setItem(0, ItemStack.EMPTY);
		endRaid(helper);
		grid.setItem(0, new ItemStack(Items.OAK_LOG));
		check(helper, hunter.inventoryMenu.getSlot(0).getItem().is(Items.OAK_PLANKS), "crafting works outside, " + hunter.inventoryMenu.getSlot(0).getItem());
		grid.setItem(0, ItemStack.EMPTY);
		helper.succeed();
	}

	/** 제작·마법 부여·흉갑 증강은 나오지 않고, 원시인은 가죽만 입는 대가를 받지 않는다 */
	@GameTest
	public void uselessGearAugmentsAreOut(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		var server = helper.getLevel().getServer();
		for (String name : List.of("enchant_gift_box", "enchanting_starter_pack", "issued_vest")) {
			check(helper, !AugmentRegistry.get(server, Mayhem.id(name)).orElseThrow().bossRaid(), name + " is out");
		}
		ServerPlayer hunter = players.get(1);
		double armor = hunter.getAttributeValue(Attributes.ARMOR);
		AugmentService.giveAugment(hunter, Mayhem.id("caveman"), 1);
		check(helper, hunter.getAttributeValue(Attributes.ARMOR) == armor + 4, "armor " + armor + " -> " + hunter.getAttributeValue(Attributes.ARMOR));
		endRaid(helper);
		helper.succeed();
	}

	/** 직업을 고르는 단계까지 */
	private static List<ServerPlayer> choosingRaid(GameTestHelper helper, int hunters) {
		List<ServerPlayer> players = RaidGameTests.startRaid(helper, hunters);
		RaidTestAccess.jobs(true);
		check(helper, BossRaid.pickBoss(players.getFirst(), Mayhem.id("siege_giant")), "boss picks");
		return players;
	}

	/** 직업을 고르지 않고 봉인까지(늦게 들어온 사람처럼 전장에서 고른다) */
	private static List<ServerPlayer> jobRaid(GameTestHelper helper, int hunters) {
		List<ServerPlayer> players = choosingRaid(helper, hunters);
		RaidTestAccess.skipJobs(helper.getLevel().getServer());
		Arena.finishJobs();
		RaidTestAccess.skipCutscene(players.getFirst());
		return players;
	}

	/** 서로 다른 카드 3장, 다시 뽑기는 두 번이고 앞에 나온 카드는 나오지 않는다. 고르기 전에는 준비할 수 없다 */
	@GameTest
	public void threeJobCardsAndTwoRedraws(GameTestHelper helper) {
		ServerPlayer hunter = jobRaid(helper, 1).get(1);
		var server = helper.getLevel().getServer();
		check(helper, RaidJobs.ids(server).size() == 14, "14 jobs, got " + RaidJobs.ids(server));
		List<Identifier> first = RaidJobs.offered(hunter);
		check(helper, Set.copyOf(first).size() == 3, "three different cards, got " + first);
		check(helper, AugmentService.data(hunter).tokens() == 0, "no tokens before the job");
		BossRaid.ready(hunter);
		check(helper, BossRaid.readyCount() == 0, "a job first");
		RaidNetworking.action(hunter, RaidActionPayload.REDRAW);
		List<Identifier> second = RaidJobs.offered(hunter);
		check(helper, Set.copyOf(second).size() == 3 && second.stream().noneMatch(first::contains), first + " -> " + second);
		RaidNetworking.action(hunter, RaidActionPayload.REDRAW);
		List<Identifier> third = RaidJobs.offered(hunter);
		check(helper, Set.copyOf(third).size() == 3 && third.stream().noneMatch(id -> first.contains(id) || second.contains(id)),
				first + " -> " + second + " -> " + third);
		check(helper, RaidJobs.view(hunter).redraws() == 0, "none left");
		RaidNetworking.action(hunter, RaidActionPayload.REDRAW);
		check(helper, RaidJobs.offered(hunter).equals(third), "only two redraws");
		RaidNetworking.action(hunter, new RaidActionPayload(Optional.of(first.getFirst())));
		check(helper, RaidJobs.id(hunter).isEmpty(), "that card is gone");
		RaidNetworking.action(hunter, new RaidActionPayload(Optional.of(third.get(1))));
		check(helper, RaidJobs.id(hunter).equals(Optional.of(third.get(1))), "job " + RaidJobs.id(hunter));
		check(helper, AugmentService.data(hunter).tokens() == RaidState.get(server).settings().startTokens(), "tokens with the job");
		BossRaid.ready(hunter);
		check(helper, BossRaid.readyCount() == 1, "ready");
		endRaid(helper);
		check(helper, RaidJobs.id(hunter).isEmpty(), "gone after the raid");
		helper.succeed();
	}

	/** 직업은 전장으로 가기 전에: 모두 고르면 3초 뒤 맵을 놓고, 증강과 장비는 전장에서 받는다. 나간 사람은 기다리지 않는다 */
	@GameTest
	public void jobsComeBeforeTheArena(GameTestHelper helper) {
		var server = helper.getLevel().getServer();
		RaidState raid = RaidState.get(server);
		List<ServerPlayer> players = choosingRaid(helper, 3);
		ServerPlayer first = players.get(1);
		ServerPlayer second = players.get(2);
		check(helper, raid.phase() == RaidPhase.JOBS && !raid.mapPlaced(), "no map yet, " + raid.phase());
		check(helper, RaidJobs.view(first).offered().size() == 3 && RaidNetworking.view(first).seconds() == 32, "cards for " + RaidNetworking.view(first).seconds());
		check(helper, RaidNetworking.detail(players.getFirst()).id().isPresent(), "the boss reads its details meanwhile");
		Identifier job = RaidJobs.offered(first).get(1);
		RaidNetworking.action(first, new RaidActionPayload(Optional.of(job)));
		check(helper, RaidJobs.id(first).equals(Optional.of(job)) && AugmentService.data(first).tokens() == 0
				&& AugmentService.data(first).owned().isEmpty() && first.getInventory().isEmpty(), "only decided for now");
		check(helper, RaidJobs.view(second).party().stream().anyMatch(m -> m.job().equals(Optional.of(job))), "the others see it");
		players.get(3).connection.onDisconnect(new net.minecraft.network.DisconnectionDetails(net.minecraft.network.chat.Component.literal("test")));
		RaidGameTests.tickRaid(helper, 100);
		check(helper, raid.phase() == RaidPhase.JOBS, "waits for the second hunter");
		RaidNetworking.action(second, new RaidActionPayload(Optional.of(RaidJobs.offered(second).getFirst())));
		RaidGameTests.tickRaid(helper, 59);
		check(helper, raid.phase() == RaidPhase.JOBS, "a moment to see the party");
		RaidGameTests.tickRaid(helper, 1);
		check(helper, raid.phase() == RaidPhase.BUILD, "then the arena, " + raid.phase());
		Arena.finishJobs();
		RaidTestAccess.skipCutscene(players.getFirst());
		check(helper, raid.phase() == RaidPhase.SEAL && RaidJobs.offered(first).isEmpty(), "no more cards in the arena");
		check(helper, AugmentService.data(first).tokens() == raid.settings().startTokens()
				&& AugmentService.data(first).owned().equals(java.util.Map.of(RaidJobs.of(first).orElseThrow().augment(), 1))
				&& JobChestplates.is(first.getItemBySlot(EquipmentSlot.CHEST)), "equipped in the arena");
		BossRaid.ready(first);
		check(helper, BossRaid.readyCount() == 1, "ready");
		endRaid(helper);
		helper.succeed();
	}

	/** 고르지 않으면 32초(보스 카드 2초 포함) 뒤 첫 카드 */
	@GameTest
	public void jobTimeRunsOut(GameTestHelper helper) {
		RaidState raid = RaidState.get(helper.getLevel().getServer());
		ServerPlayer hunter = choosingRaid(helper, 1).get(1);
		Identifier first = RaidJobs.offered(hunter).getFirst();
		RaidGameTests.tickRaid(helper, RaidJobs.PICK_TICKS - 1);
		check(helper, RaidJobs.id(hunter).isEmpty(), "still choosing");
		RaidGameTests.tickRaid(helper, 1);
		check(helper, RaidJobs.id(hunter).equals(Optional.of(first)) && raid.phase() == RaidPhase.JOBS, "first card, got " + RaidJobs.id(hunter));
		RaidGameTests.tickRaid(helper, 60);
		check(helper, raid.phase() == RaidPhase.BUILD, "then the arena");
		endRaid(helper);
		helper.succeed();
	}

	/** 파티 HUD에 직업이 간다 */
	@GameTest
	public void partyHudCarriesTheJob(GameTestHelper helper) {
		List<ServerPlayer> players = jobRaid(helper, 2);
		RaidTestAccess.take(players.get(1), Mayhem.id("priest"));
		var members = com.mayhem.game.PartyStatus.view(helper.getLevel().getServer(), players.get(2)).members();
		check(helper, members.size() == 1 && members.getFirst().job().equals(Optional.of(Mayhem.id("priest"))), "members " + members);
		endRaid(helper);
		helper.succeed();
	}

	/** 늦게 고르는 경우: 시간이 다 되거나 봉인이 먼저 풀리면 첫 카드. 컷씬 동안은 시간이 흐르지 않는다 */
	@GameTest
	public void slowHuntersGetTheFirstCard(GameTestHelper helper) {
		ServerPlayer hunter = jobRaid(helper, 1).get(1);
		Identifier first = RaidJobs.offered(hunter).getFirst();
		// 봉인(5초)이 고르는 시간보다 짧다
		RaidGameTests.tickRaid(helper, 20);
		check(helper, RaidJobs.id(hunter).isEmpty(), "still choosing");
		RaidGameTests.tickRaid(helper, RaidState.get(helper.getLevel().getServer()).settings().sealSeconds() * 20);
		check(helper, RaidJobs.id(hunter).equals(Optional.of(first)), "first card, got " + RaidJobs.id(hunter));
		endRaid(helper);
		helper.succeed();
	}

	/** 사제는 도울 사람이 있을 때만 */
	@GameTest
	public void noPriestAlone(GameTestHelper helper) {
		var server = helper.getLevel().getServer();
		check(helper, RaidJobs.get(server, Mayhem.id("priest")).orElseThrow().minHunters() == 2, "needs a second hunter");
		ServerPlayer hunter = jobRaid(helper, 1).get(1);
		for (int i = 0; i < 40; i++) {
			RaidTestAccess.offer(hunter);
			check(helper, !RaidJobs.offered(hunter).contains(Mayhem.id("priest")), "offered a priest");
		}
		endRaid(helper);
		helper.succeed();
	}

	private record Outfit(String job, String augment, double armor, double toughness, Item first, Item offhand) {
	}

	/** 고르는 순간 기본 증강, 고유 흉갑, 첫 칸의 무기, 보조 손까지 갖춘다. 공통 기본템에 방어구는 없다 */
	@GameTest
	public void jobsStartFullyEquipped(GameTestHelper helper) {
		var server = helper.getLevel().getServer();
		Item air = Items.AIR;
		List<Outfit> outfits = List.of(
				new Outfit("knight", "juggernaut", 17, 2, Items.IRON_SWORD, Items.SHIELD),
				new Outfit("gladiator", "warlord", 13, 1, Items.IRON_SWORD, Items.SHIELD),
				new Outfit("assassin", "dual_blades", 10, 0, item("iron_dagger"), item("iron_dagger")),
				new Outfit("blood_knight", "blood_pact", 12, 0, Items.IRON_SWORD, air),
				new Outfit("brawler", "hundred_fists", 9, 0, Items.GOLDEN_APPLE, air),
				new Outfit("destroyer", "earthquake", 15, 1, Items.IRON_AXE, Items.SHIELD),
				new Outfit("lancer", "knight_lance", 15, 1, Items.DIAMOND_SPEAR, air),
				new Outfit("captain", "poseidon", 11, 0, Items.TRIDENT, air),
				new Outfit("marksman", "elf_bow", 9, 0, item("elf_bow"), air),
				new Outfit("elementalist", "meteor", 9, 0, item("elemental_staff"), Items.SHIELD),
				new Outfit("chronomancer", "phase_shift", 9, 0, item("chrono_staff"), air),
				new Outfit("priest", "healing_touch", 11, 0, Items.IRON_SWORD, Items.SHIELD),
				new Outfit("summoner", "golem_guard", 10, 0, Items.IRON_SWORD, air),
				new Outfit("engineer", "portable_turret", 14, 1, Items.IRON_SWORD, air));
		check(helper, outfits.stream().map(o -> Mayhem.id(o.job())).sorted().toList().equals(RaidJobs.ids(server)), "ids " + RaidJobs.ids(server));
		List<ServerPlayer> players = jobRaid(helper, outfits.size());
		for (int i = 0; i < outfits.size(); i++) {
			Outfit outfit = outfits.get(i);
			ServerPlayer hunter = players.get(i + 1);
			check(helper, RaidTestAccess.take(hunter, Mayhem.id(outfit.job())), outfit.job());
			check(helper, AugmentService.data(hunter).owned().equals(java.util.Map.of(Mayhem.id(outfit.augment()), 1)),
					outfit.job() + " owns " + AugmentService.data(hunter).owned());
			ItemStack chest = hunter.getItemBySlot(EquipmentSlot.CHEST);
			check(helper, JobChestplates.is(chest) && chest.is(item(outfit.job() + "_chestplate")), outfit.job() + " wears " + chest);
			var modifiers = chest.get(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS);
			check(helper, modifiers.compute(Attributes.ARMOR, 0, EquipmentSlot.CHEST) == outfit.armor()
					&& modifiers.compute(Attributes.ARMOR_TOUGHNESS, 0, EquipmentSlot.CHEST) == outfit.toughness(), outfit.job() + " armor " + modifiers);
			check(helper, hunter.getInventory().getSelectedSlot() == 0 && hunter.getMainHandItem().is(outfit.first()),
					outfit.job() + " holds " + hunter.getMainHandItem());
			check(helper, outfit.offhand() == air ? hunter.getOffhandItem().isEmpty() : hunter.getOffhandItem().is(outfit.offhand()),
					outfit.job() + " off hand " + hunter.getOffhandItem());
			check(helper, hunter.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && hunter.getItemBySlot(EquipmentSlot.LEGS).isEmpty(), "no other armor");
			check(helper, hunter.getInventory().countItem(Items.COBBLESTONE) == 128 && hunter.getInventory().countItem(Items.COOKED_BEEF) == 16,
					outfit.job() + " has the common kit");
			if (outfit.first() == item("elemental_staff") || outfit.first() == item("chrono_staff")) {
				check(helper, hunter.getInventory().getItem(1).is(Items.IRON_SWORD), outfit.job() + " keeps the sword in the second slot");
			}
			// 카드에는 고유 흉갑이 보이지 않는다
			RaidTestAccess.offerOnly(hunter, Mayhem.id(outfit.job()));
			var card = RaidJobs.view(hunter).offered().getFirst();
			check(helper, card.kit().stream().noneMatch(JobChestplates::is) && !card.kit().isEmpty() | outfit.job().equals("marksman"),
					outfit.job() + " card " + card.kit());
		}
		check(helper, players.get(7).getInventory().countItem(Items.SHIELD) == 0 && !players.get(7).getOffhandItem().is(Items.SHIELD),
				"no shield for the lancer");
		endRaid(helper);
		helper.succeed();
	}

	private static Item item(String name) {
		return net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Mayhem.id(name));
	}

	/** 기사: 직업 효과가 보스의 공격을 약 1.2배 더 버티게 한다 */
	@GameTest
	public void knightLastsAFifthLonger(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = players.getFirst();
		ServerPlayer hunter = players.get(1);
		RaidGameTests.vulnerable(hunter);
		boss.getAttribute(com.mayhem.augment.ModAttributes.CRIT_CHANCE).setBaseValue(0);
		RaidTestAccess.take(hunter, Mayhem.id("knight"));
		var resist = hunter.getAttribute(com.mayhem.augment.ModAttributes.ALL_RESIST);
		check(helper, Math.abs(resist.getValue() - 0.17) < 1.0E-6, "resist " + resist.getValue());
		double with = taken(boss, hunter);
		resist.removeModifiers();
		double ratio = taken(boss, hunter) / with;
		check(helper, ratio > 1.17 && ratio < 1.25, "lasts " + ratio + " times as long");
		endRaid(helper);
		helper.succeed();
	}

	/** 파성거인의 공격 피해(9·13·16)를 한 번씩 맞았을 때 잃는 체력 */
	private static float taken(ServerPlayer boss, ServerPlayer hunter) {
		float lost = 0;
		for (int amount : new int[] {9, 13, 16}) {
			hunter.setHealth(hunter.getMaxHealth());
			hunter.damageCooldownTime = 0;
			hunter.hurtServer(hunter.level(), boss.damageSources().playerAttack(boss), amount);
			lost += hunter.getMaxHealth() - hunter.getHealth();
		}
		return lost;
	}

	/** 고유 흉갑은 벗을 수 없고 죽어도 입은 채이며, 판이 끝나면 사라진다 */
	@GameTest
	public void chestplateStaysOn(GameTestHelper helper) {
		ServerPlayer hunter = jobRaid(helper, 1).get(1);
		RaidTestAccess.take(hunter, Mayhem.id("knight"));
		// 시험용 플레이어는 크리에이티브라 칸 대신 귀속 저주를 본다
		check(helper, net.minecraft.world.item.enchantment.EnchantmentHelper.has(hunter.getItemBySlot(EquipmentSlot.CHEST),
				net.minecraft.world.item.enchantment.EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE), "cannot be taken off");
		com.mayhem.item.BoundItems.stashOnDeath(hunter);
		check(helper, hunter.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), "kept aside on death");
		com.mayhem.item.BoundItems.restore(hunter);
		check(helper, JobChestplates.is(hunter.getItemBySlot(EquipmentSlot.CHEST)), "worn again, " + hunter.getItemBySlot(EquipmentSlot.CHEST));
		endRaid(helper);
		check(helper, hunter.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), "taken off at the end");
		helper.succeed();
	}

	/** 무투가의 흉갑은 입은 것으로 치지 않는다: 철인의 몸이 여섯 칸을 모두 센다 */
	@GameTest
	public void brawlerChestplateCountsAsEmpty(GameTestHelper helper) {
		ServerPlayer hunter = jobRaid(helper, 1).get(1);
		RaidTestAccess.take(hunter, Mayhem.id("brawler"));
		AugmentService.giveAugment(hunter, Mayhem.id("iron_body"), 1);
		hunter.getInventory().setSelectedSlot(8);
		double perSlot = com.mayhem.augment.ModAttributes.value(hunter, com.mayhem.augment.ModAttributes.IRON_BODY);
		check(helper, com.mayhem.combat.Fighter.emptySlots(hunter) == 6 && perSlot == 1.5, "empty slots " + com.mayhem.combat.Fighter.emptySlots(hunter) + ", armor for each " + perSlot);
		AugmentService.giveAugment(hunter, Mayhem.id("guard_stance"), 1);
		double guard = com.mayhem.augment.ModAttributes.value(hunter, com.mayhem.augment.ModAttributes.GUARD_STANCE);
		check(helper, Math.abs(guard - 0.25) < 1.0E-6, "guard " + guard);
		endRaid(helper);
		helper.succeed();
	}

	/** 고유 효과와 흉갑의 효과가 붙고, 판이 끝나면 떨어진다 */
	@GameTest
	public void jobEffectsLastForTheRaid(GameTestHelper helper) {
		ServerPlayer hunter = jobRaid(helper, 1).get(1);
		double health = hunter.getMaxHealth();
		RaidTestAccess.take(hunter, Mayhem.id("knight"));
		check(helper, hunter.getAttribute(Attributes.MAX_HEALTH).getModifiers().stream().anyMatch(m -> m.amount() == 4 && m.id().getPath().startsWith("job/")),
				"job effect, max health " + health + " -> " + hunter.getMaxHealth());
		endRaid(helper);
		check(helper, hunter.getAttribute(Attributes.MAX_HEALTH).getModifiers().stream().noneMatch(m -> m.id().getPath().startsWith("job/")), "gone");
		helper.succeed();
	}

	/** 일반 후보에는 언제나 직업에 어울리는 증강이 있다. 그 카드를 다시 뽑아도 마찬가지 */
	@GameTest
	public void everyOfferHasAJobCard(GameTestHelper helper) {
		var server = helper.getLevel().getServer();
		ServerPlayer hunter = jobRaid(helper, 1).get(1);
		RaidTestAccess.take(hunter, Mayhem.id("knight"));
		var job = RaidJobs.of(hunter).orElseThrow();
		for (int round = 0; round < 7; round++) {
			check(helper, AugmentService.open(hunter) == AugmentService.Result.OK, "opened " + round);
			for (int slot = 0; slot < 3; slot++) {
				check(helper, suits(server, job, hunter) >= 1, "round " + round + " without a job card");
				check(helper, AugmentService.reroll(hunter, slot) == AugmentService.Result.OK, "rerolled");
			}
			check(helper, suits(server, job, hunter) >= 1, "round " + round + " after rerolls");
			AugmentService.forfeit(hunter);
			if (round == 1) {
				// 기사 풀(18장)이 바닥나기 전까지만 본다
				break;
			}
		}
		endRaid(helper);
		helper.succeed();
	}

	/** 그 등급의 직업 증강이 바닥나면(파괴자는 철이 하나뿐) 가까운 등급의 것으로 채워 언제나 한 장은 직업 증강이다 */
	@GameTest
	public void jobCardsComeFromOtherTiers(GameTestHelper helper) {
		var server = helper.getLevel().getServer();
		var state = com.mayhem.game.GameState.get(server);
		var weights = state.tierWeights();
		ServerPlayer hunter = jobRaid(helper, 1).get(1);
		RaidTestAccess.take(hunter, Mayhem.id("destroyer"));
		var job = RaidJobs.of(hunter).orElseThrow();
		state.setTierWeights(new com.mayhem.augment.TierWeights(0, 0, 1));
		try {
			// 파괴자의 다이아는 6장(기본 증강 제외)
			for (int round = 0; round < 7; round++) {
				check(helper, AugmentService.open(hunter) == AugmentService.Result.OK, "opened " + round);
				check(helper, suits(server, job, hunter) >= 1, "round " + round + " without a job card");
				AugmentService.forfeit(hunter);
			}
		} finally {
			state.setTierWeights(weights);
		}
		endRaid(helper);
		helper.succeed();
	}

	/** 두 번째 직업 카드가 절반쯤 더 붙는다 */
	@GameTest
	public void secondJobCardIsCommon(GameTestHelper helper) {
		var server = helper.getLevel().getServer();
		ServerPlayer hunter = jobRaid(helper, 1).get(1);
		RaidTestAccess.take(hunter, Mayhem.id("knight"));
		var job = RaidJobs.of(hunter).orElseThrow();
		int two = 0;
		for (int round = 0; round < 200; round++) {
			AugmentService.clear(hunter);
			AugmentService.grantTokens(hunter, 1);
			check(helper, AugmentService.open(hunter) == AugmentService.Result.OK, "opened " + round);
			two += suits(server, job, hunter) >= 2 ? 1 : 0;
		}
		// 보통 추첨만으로는 20% 안팎, 50% 보정이면 60% 안팎
		check(helper, two > 90 && two < 150, "two job cards in " + two + " of 200");
		endRaid(helper);
		helper.succeed();
	}

	/** 직업과 반대되는 증강은 덜 나온다. 하나 고르면 그 계열은 돌아온다 */
	@GameTest
	public void clashingAugmentsAreRare(GameTestHelper helper) {
		var server = helper.getLevel().getServer();
		List<ServerPlayer> players = jobRaid(helper, 2);
		ServerPlayer assassin = players.get(1);
		RaidTestAccess.take(assassin, Mayhem.id("assassin"));
		for (String name : List.of("iron_skin", "elf_bow", "trident_master", "mace_mastery", "serrated_arrow")) {
			check(helper, AugmentRegistry.get(server, Mayhem.id(name)).isPresent() && AugmentService.clashing(assassin, Mayhem.id(name)), name + " clashes");
		}
		for (String name : List.of("excalibur", "acrobat", "battle_standard", "aid_shield")) {
			check(helper, AugmentRegistry.get(server, Mayhem.id(name)).isPresent() && !AugmentService.clashing(assassin, Mayhem.id(name)), name + " is fine");
		}
		AugmentService.giveAugment(assassin, Mayhem.id("iron_skin"), 1);
		check(helper, !AugmentService.clashing(assassin, Mayhem.id("shield_training")), "guardians are back");
		check(helper, AugmentService.clashing(assassin, Mayhem.id("elf_bow")), "bows are not");

		ServerPlayer marksman = players.get(2);
		RaidTestAccess.take(marksman, Mayhem.id("marksman"));
		var job = RaidJobs.of(marksman).orElseThrow();
		int clashing = 0;
		for (int round = 0; round < 200; round++) {
			AugmentService.clear(marksman);
			AugmentService.grantTokens(marksman, 1);
			check(helper, AugmentService.open(marksman) == AugmentService.Result.OK, "opened " + round);
			clashing += (int) AugmentService.data(marksman).offer().orElseThrow().slots().stream()
					.filter(slot -> job.clashes(slot.augment(), AugmentRegistry.get(server, slot.augment()).orElseThrow())).count();
		}
		// 가중치가 같으면 90장 안팎, 1/5이면 25장 안팎
		check(helper, clashing > 0 && clashing < 50, clashing + " clashing cards in 200 offers");
		endRaid(helper);
		helper.succeed();
	}

	/** 반대되는 계열은 있는 시너지·증강이고 직업의 시너지와 겹치지 않는다 */
	@GameTest
	public void avoidListsAreValid(GameTestHelper helper) {
		var server = helper.getLevel().getServer();
		Set<String> synergies = new java.util.HashSet<>();
		AugmentRegistry.synergies(server).listElementIds().forEach(key -> synergies.add(key.identifier().getPath()));
		for (Identifier id : RaidJobs.ids(server)) {
			var job = RaidJobs.get(server, id).orElseThrow();
			check(helper, !job.avoid().tags().isEmpty() && synergies.containsAll(job.avoid().tags()), id + " tags " + job.avoid().tags());
			check(helper, job.avoid().tags().stream().noneMatch(job.tags()::contains), id + " avoids itself");
			for (Identifier augment : job.avoid().augments()) {
				check(helper, AugmentRegistry.get(server, augment).isPresent(), id + " avoids unknown " + augment);
			}
			check(helper, !job.clashes(job.augment(), AugmentRegistry.get(server, job.augment()).orElseThrow()), id + " base augment");
		}
		helper.succeed();
	}

	private static long suits(net.minecraft.server.MinecraftServer server, com.mayhem.raid.RaidJob job, ServerPlayer hunter) {
		return AugmentService.data(hunter).offer().orElseThrow().slots().stream()
				.filter(slot -> job.suits(slot.augment(), AugmentRegistry.get(server, slot.augment()).orElseThrow())).count();
	}

	/** 선장은 항해사 3단계가 켜져도 삼지창을 또 받지 않는다 */
	@GameTest
	public void captainGetsOneTrident(GameTestHelper helper) {
		var server = helper.getLevel().getServer();
		ServerPlayer hunter = jobRaid(helper, 1).get(1);
		RaidTestAccess.take(hunter, Mayhem.id("captain"));
		AugmentRegistry.lookup(server).listElements().filter(h -> h.value().tags().contains("sailor")).limit(5)
				.forEach(h -> AugmentService.giveAugment(hunter, h.key().identifier(), 1));
		check(helper, AugmentService.tagCounts(server, AugmentService.data(hunter)).get("sailor") >= 3, "three sailor augments");
		check(helper, hunter.getInventory().countItem(Items.TRIDENT) == 1, "tridents " + hunter.getInventory().countItem(Items.TRIDENT));
		endRaid(helper);
		helper.succeed();
	}

	/** 사제: 5초마다 근처 아군이 체력 1 회복 */
	@GameTest
	public void priestHealsNearbyAllies(GameTestHelper helper) {
		List<ServerPlayer> players = jobRaid(helper, 2);
		ServerPlayer priest = players.get(1);
		ServerPlayer friend = players.get(2);
		RaidTestAccess.take(priest, Mayhem.id("priest"));
		friend.snapTo(priest.getX() + 3, priest.getY(), priest.getZ());
		friend.setHealth(10);
		// 장비의 속성은 다음 tick에 붙는다
		priest.doTick();
		com.mayhem.combat.Cleric.aura(priest);
		// 사제의 흉갑: 주는 회복량 +20%
		check(helper, Math.abs(friend.getHealth() - 11.2F) < 0.01F, "healed to " + friend.getHealth());
		endRaid(helper);
		helper.succeed();
	}

	/** 성직자 3단계: 저절로 되는 회복은 보호막을 주지 않고, 직접 쓴 회복 스킬만 준다 */
	@GameTest
	public void onlyCastHealsGiveTheClericShield(GameTestHelper helper) {
		List<ServerPlayer> players = jobRaid(helper, 2);
		ServerPlayer priest = players.get(1);
		ServerPlayer friend = players.get(2);
		RaidTestAccess.take(priest, Mayhem.id("priest"));
		AugmentService.giveAugment(priest, Mayhem.id("divine_shield"), 1);
		AugmentService.giveAugment(priest, Mayhem.id("prayer"), 1);
		check(helper, com.mayhem.augment.ModAttributes.value(priest, com.mayhem.augment.ModAttributes.HEAL_ABSORB) > 0, "cleric 3");
		friend.snapTo(priest.getX() + 3, priest.getY(), priest.getZ());
		friend.setHealth(10);
		com.mayhem.combat.Cleric.aura(priest);
		check(helper, friend.getHealth() > 10.9F, "healed to " + friend.getHealth());
		check(helper, friend.getAbsorptionAmount() == 0, "aura shield " + friend.getAbsorptionAmount());
		com.mayhem.combat.Cleric.heal(priest, friend, 1);
		check(helper, friend.getAbsorptionAmount() == 4, "cast shield " + friend.getAbsorptionAmount());
		endRaid(helper);
		helper.succeed();
	}

	/** 토벌대는 서로가 고른 직업과 준비 상태를 본다. 보스도 봉인이 풀릴 때까지 본다 */
	@GameTest
	public void partySeesTheJobs(GameTestHelper helper) {
		List<ServerPlayer> players = jobRaid(helper, 2);
		ServerPlayer hunter = players.get(1);
		check(helper, RaidJobs.view(hunter).offered().size() == 3 && RaidJobs.view(hunter).redraws() == 2, "choosing");
		RaidTestAccess.take(hunter, Mayhem.id("lancer"));
		BossRaid.ready(hunter);
		var view = RaidJobs.view(players.get(2));
		check(helper, view.party().size() == 2 && view.party().stream().anyMatch(m -> m.name().equals(hunter.getPlainTextName())
				&& m.job().equals(Optional.of(Mayhem.id("lancer"))) && m.ready()), "party " + view.party());
		var boss = RaidJobs.view(players.getFirst());
		check(helper, boss.offered().isEmpty() && boss.party().equals(view.party()), "the boss sees the same party, " + boss);
		RaidTestAccess.unseal(server(helper));
		check(helper, RaidJobs.view(players.getFirst()).equals(com.mayhem.network.RaidJobsPayload.NONE), "nothing for the boss once it fights");
		endRaid(helper);
		helper.succeed();
	}

	/** 카드에는 기본 증강의 아이콘도 그린다 */
	@GameTest
	public void jobCardsCarryTheAugmentIcon(GameTestHelper helper) {
		var server = helper.getLevel().getServer();
		List<ServerPlayer> players = jobRaid(helper, 1);
		for (var card : RaidJobs.view(players.get(1)).offered()) {
			var icon = AugmentRegistry.get(server, card.augment()).orElseThrow().icon();
			check(helper, icon.isPresent() && card.icon().equals(icon), card.id() + " icon " + card.icon());
		}
		endRaid(helper);
		helper.succeed();
	}

	/** 상세 설명창: 보스에게만, 정의 파일의 값 그대로 */
	@GameTest
	public void onlyTheBossGetsTheDetails(GameTestHelper helper) {
		List<ServerPlayer> players = jobRaid(helper, 2);
		var detail = RaidNetworking.detail(players.getFirst());
		check(helper, detail.id().equals(Optional.of(Mayhem.id("siege_giant"))) && detail.basic().equals("giant_fist") && detail.basicTicks().equals(List.of(33, 30, 26)),
				"basic " + detail);
		check(helper, detail.cooldowns().equals(List.of(List.of(304), List.of(342), List.of(551), List.of(1140, 950, 760))), "cooldowns " + detail.cooldowns());
		check(helper, detail.health() == players.getFirst().getMaxHealth(), "health " + detail.health() + " and " + players.getFirst().getMaxHealth());
		check(helper, detail.cooldownCut() == 5, "two hunters cut 5%, got " + detail.cooldownCut());
		check(helper, detail.parts().equals(java.util.Map.of("head", 1.2F, "core", 1.5F, "torso", 1F, "back", 1.3F, "leg", 0.8F, "arm", 0.6F))
				&& detail.cold() == 2F && detail.projectiles() == 0.5F && detail.weak().equals(List.of("back", "core")), "damage taken " + detail);
		check(helper, RaidNetworking.detail(players.get(1)).equals(com.mayhem.network.BossDetailPayload.NONE), "nothing for a hunter");
		endRaid(helper);
		check(helper, RaidNetworking.detail(players.getFirst()).equals(com.mayhem.network.BossDetailPayload.NONE), "nothing afterwards");
		helper.succeed();
	}

	/** 직업을 고르는 동안(아직 보스의 몸이 없다)에도 체력과 토벌대가 보인다 */
	@GameTest
	public void theBossReadsWhileOthersChoose(GameTestHelper helper) {
		List<ServerPlayer> players = choosingRaid(helper, 2);
		ServerPlayer boss = players.getFirst();
		float health = RaidNetworking.detail(boss).health();
		check(helper, RaidJobs.view(boss).party().size() == 2 && RaidJobs.view(boss).party().stream().allMatch(m -> m.job().isEmpty()), "nobody has chosen");
		RaidTestAccess.take(players.get(1), RaidJobs.offered(players.get(1)).getFirst());
		check(helper, RaidJobs.view(boss).party().stream().filter(m -> m.job().isPresent()).count() == 1, "one has chosen");
		RaidTestAccess.skipJobs(server(helper));
		Arena.finishJobs();
		check(helper, health > 0 && health == boss.getMaxHealth(), "the health it will have, " + health + " and " + boss.getMaxHealth());
		endRaid(helper);
		helper.succeed();
	}

	private static net.minecraft.server.MinecraftServer server(GameTestHelper helper) {
		return helper.getLevel().getServer();
	}

	/** 결과: 토벌자의 직업, 보스의 종류·남은 체력·페이즈 */
	@GameTest
	public void resultShowsJobsAndTheBoss(GameTestHelper helper) {
		var server = helper.getLevel().getServer();
		List<ServerPlayer> players = jobRaid(helper, 1);
		ServerPlayer boss = players.getFirst();
		RaidTestAccess.take(players.get(1), Mayhem.id("lancer"));
		BossRaid.ready(players.get(1));
		RaidGameTests.tickRaid(helper, 1);
		RaidTestAccess.skipCutscene(boss);
		boss.setHealth(boss.getMaxHealth() * 0.5F);
		RaidGameTests.tickRaid(helper, 1);
		var result = com.mayhem.game.GameResults.build(server, net.minecraft.network.chat.Component.literal("end"));
		var view = result.boss().orElseThrow();
		check(helper, view.name().equals(boss.getPlainTextName()) && view.id().equals(Optional.of(Mayhem.id("siege_giant")))
				&& Math.abs(view.health() - 0.5F) < 0.01F && view.stage() == 1, "boss " + view);
		check(helper, result.players().stream().map(e -> e.job().orElse(null)).filter(java.util.Objects::nonNull).toList()
				.equals(List.of(Mayhem.id("lancer"))), "jobs " + result.players().stream().map(e -> e.job()).toList());
		endRaid(helper);
		helper.succeed();
	}
}
