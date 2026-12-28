package com.mayhem.test;

import static com.mayhem.test.RaidGameTests.check;
import static com.mayhem.test.RaidGameTests.endRaid;
import static com.mayhem.test.RaidGameTests.fightRaid;

import com.mayhem.Mayhem;
import com.mayhem.augment.AugmentRegistry;
import com.mayhem.augment.AugmentService;
import com.mayhem.augment.effect.ActiveEffect;
import com.mayhem.combat.Shot;
import com.mayhem.game.GameState;
import com.mayhem.raid.Arena;
import com.mayhem.raid.ArenaDefinition;
import com.mayhem.raid.BossParts;
import com.mayhem.raid.BossRaid;
import com.mayhem.raid.BossRig;
import com.mayhem.raid.RaidState;
import com.mayhem.raid.RaidTestAccess;
import com.mayhem.raid.Telegraph;
import com.mayhem.raid.Telegraphs;
import com.mayhem.raid.boss.DragonCrystal;
import com.mayhem.raid.boss.EndCrystals;
import com.mayhem.raid.bot.BotLevel;
import com.mayhem.raid.bot.BotTestAccess;
import com.mayhem.raid.bot.RaidBots;
import java.util.List;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** 보스전 봇의 판단(2026-12-28): 약점, 회피, 스킬, 증강, 보급. 실제로 싸우는 모습은 {@code runRaidSoak -Psoak=match=true}로 본다. */
public class RaidBotGameTests {
	/** 보스전에서 얻을 수 있는 액티브는 모두 언제 쓸지 정해져 있다(새 액티브를 넣으면 BotSkills에도 넣는다) */
	@GameTest
	public void everyRaidActiveHasAUse(GameTestHelper helper) {
		List<String> unknown = AugmentRegistry.lookup(helper.getLevel().getServer()).listElements()
				.filter(h -> h.key().identifier().getNamespace().equals("mayhem") && h.value().bossRaid())
				.filter(h -> h.value().mode().allows(true) || h.value().mode().getSerializedName().equals("boss_raid"))
				.flatMap(h -> h.value().effects().stream()).filter(ActiveEffect.class::isInstance).map(e -> ((ActiveEffect) e).skill())
				.filter(skill -> !BotTestAccess.knows(skill)).distinct().toList();
		check(helper, unknown.isEmpty(), "no rule for " + unknown);
		helper.succeed();
	}

	/** 등 뒤에서는 등을, 앞에서는 머리·몸통을, 드러난 핵이 보이면 핵을 겨눈다 */
	@GameTest(maxTicks = 400)
	public void aimsAtTheWeakestPartInView(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = players.getFirst();
		ServerPlayer hunter = players.get(1);
		boss.setYRot(0);
		boss.setYHeadRot(0);
		boss.setYBodyRot(0);
		Vec3 back = boss.position().add(0, 0, -12);
		Vec3 front = Arena.ground(boss.level(), BlockPos.containing(boss.position().add(0, 0, 12))).add(0, 2, 0);
		float behind = BotTestAccess.bestPart(hunter, boss, back, 40, true, false);
		check(helper, Math.abs(behind - BossParts.taken(BossRig.Part.BACK, true)) < 0.01, "an arrow from behind goes for the back, " + behind);
		float before = BotTestAccess.bestPart(hunter, boss, front, 40, false, false);
		check(helper, before >= BossParts.taken(BossRig.Part.HEAD, false) - 0.01, "from the front the head, " + before);
		boss.setAttached(com.mayhem.raid.BossBody.STAGE, 2);
		float core = BotTestAccess.bestPart(hunter, boss, front, 40, false, false);
		check(helper, core == BossParts.taken(BossRig.Part.CORE, false), "the open core first, " + core);
		check(helper, BotTestAccess.bestPart(hunter, boss, front, 4, false, true) == 0, "nothing within a sword's reach from there");
		endRaid(helper);
		helper.succeed();
	}

	/** 활은 멀수록 위를, 지팡이는 곧장 겨눈다 */
	@GameTest
	public void allowsForTheDrop(GameTestHelper helper) {
		ServerPlayer hunter = RaidGameTests.player(helper);
		Vec3 far = hunter.getEyePosition().add(0, 0, 30);
		float bow = BotTestAccess.pitch(hunter, far, new Shot(3, 0.05, false, 0));
		float staff = BotTestAccess.pitch(hunter, far, new Shot(2, 0, false, 0));
		check(helper, bow < -2 && bow > -15, "above the target, " + bow);
		check(helper, Math.abs(staff) < 1, "straight, " + staff);
		helper.succeed();
	}

	/** 예고 안에 서 있으면 밖으로, 고리면 안쪽도 괜찮고, 밖이면 그대로. 알아채기 전에는 움직이지 않는다 */
	@GameTest(maxTicks = 400)
	public void stepsOutOfTelegraphs(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = players.getFirst();
		ServerPlayer hunter = players.get(1);
		Vec3 at = boss.position().add(9, 0, 0);
		Vec3 stand = Arena.ground(boss.level(), BlockPos.containing(at));
		hunter.teleportTo(stand.x, stand.y, stand.z);
		check(helper, BotTestAccess.escape(hunter, BotLevel.EXPERT, 10) == null, "nothing to avoid yet");
		Telegraph circle = new Telegraph(Telegraph.Shape.CIRCLE, stand, 0, 4, 0, 60, Telegraph.Kind.DAMAGE);
		int id = Telegraphs.cast(boss, circle, hit -> {
		});
		check(helper, BotTestAccess.escape(hunter, BotLevel.EXPERT, 0) == null, "not noticed at once");
		Vec3 out = BotTestAccess.escape(hunter, BotLevel.EXPERT, 10);
		check(helper, out != null && !circle.contains(out), "leaves the circle, " + out);
		check(helper, out.distanceTo(stand) < 9, "by a short way, " + out.distanceTo(stand));
		Telegraphs.cancel(id);
		hunter.teleportTo(stand.x + 0.01, stand.y, stand.z);
		Telegraph ring = new Telegraph(Telegraph.Shape.RING, stand.add(-6, 0, 0), 0, 12, 5, 60, Telegraph.Kind.DAMAGE);
		Telegraphs.cast(boss, ring, hit -> {
		});
		Vec3 inside = BotTestAccess.escape(hunter, BotLevel.EXPERT, 10);
		check(helper, inside != null && !ring.contains(inside), "out of the ring, " + inside);
		endRaid(helper);
		helper.succeed();
	}

	/** 직업에 맞는 증강은 높게, 반대되는 증강은 낮게 보고 실제로 그 카드를 고른다. 조각이 남으면 선택권을 산다 */
	@GameTest(maxTicks = 400)
	public void picksAugmentsForItsJob(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer hunter = players.get(1);
		RaidTestAccess.jobs(true);
		check(helper, RaidTestAccess.take(hunter, Mayhem.id("marksman")), "becomes a marksman");
		double arrows = BotTestAccess.score(hunter, Mayhem.id("split_arrow"));
		double fists = BotTestAccess.score(hunter, Mayhem.id("iron_fist"));
		check(helper, arrows > 4 && fists < 0, "arrows " + arrows + ", fists " + fists);
		AugmentService.addFragments(hunter, 40);
		int before = AugmentService.data(hunter).owned().size();
		int fragments = AugmentService.data(hunter).fragments();
		for (int i = 0; i < 80; i++) {
			BotTestAccess.tend(hunter);
		}
		check(helper, AugmentService.data(hunter).owned().size() > before && AugmentService.data(hunter).fragments() < fragments, "buys and picks, owned "
				+ AugmentService.data(hunter).owned().size() + ", fragments " + AugmentService.data(hunter).fragments());
		check(helper, BotTestAccess.ranged(hunter), "and fights from afar");
		RaidTestAccess.jobs(false);
		endRaid(helper);
		helper.succeed();
	}

	/** 원시인: 검을 쓰는 직업은 피하고, 그래도 얻었으면 막힌 검 대신 돌도끼로 싸운다 */
	@GameTest(maxTicks = 400)
	public void cavemanDoesNotDisarmABot(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer hunter = players.get(1);
		RaidTestAccess.jobs(true);
		check(helper, RaidTestAccess.take(hunter, Mayhem.id("gladiator")), "becomes a gladiator");
		check(helper, BotTestAccess.score(hunter, Mayhem.id("caveman")) < 0, "not wanted, " + BotTestAccess.score(hunter, Mayhem.id("caveman")));
		BotTestAccess.arm(hunter);
		check(helper, hunter.getMainHandItem().is(Items.IRON_SWORD), "a sword before, " + hunter.getMainHandItem());
		AugmentService.giveAugment(hunter, Mayhem.id("caveman"), 1);
		BotTestAccess.arm(hunter);
		check(helper, hunter.getMainHandItem().is(Items.STONE_AXE), "the stone axe after, " + hunter.getMainHandItem());
		RaidTestAccess.jobs(false);
		endRaid(helper);
		helper.succeed();
	}

	/** 상자에서 더 좋은 장비를 갈아입고 쓸 것을 챙긴다. 다치면 치유 물약을 먼저 찾는다 */
	@GameTest(maxTicks = 400)
	public void takesWhatItNeedsFromSupplies(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		MinecraftServer server = helper.getLevel().getServer();
		ServerPlayer hunter = players.get(1);
		BlockPos chest = Arena.origin(RaidState.get(server).slot())
				.offset(ArenaDefinition.get(server, Mayhem.id("canyon")).orElseThrow().chests().getFirst());
		Vec3 near = Arena.ground(hunter.level(), chest.west());
		hunter.teleportTo(near.x, near.y, near.z);
		Container box = (Container) hunter.level().getBlockEntity(chest);
		// 첫 보급의 내용 대신
		box.getItem(0);
		box.clearContent();
		hunter.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
		hunter.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
		box.setItem(0, new ItemStack(Items.DIAMOND_LEGGINGS));
		box.setItem(1, new ItemStack(Items.IRON_BOOTS));
		box.setItem(2, new ItemStack(Items.DIAMOND_SWORD));
		box.setItem(3, new ItemStack(Items.BREAD, 5));
		box.setItem(4, net.minecraft.world.item.alchemy.PotionContents.createItemStack(Items.POTION, net.minecraft.world.item.alchemy.Potions.HEALING));
		BotTestAccess.loot(hunter, chest);
		check(helper, hunter.getItemBySlot(EquipmentSlot.LEGS).is(Items.DIAMOND_LEGGINGS), "better leggings on");
		check(helper, hunter.getItemBySlot(EquipmentSlot.FEET).is(Items.DIAMOND_BOOTS) && box.getItem(1).is(Items.IRON_BOOTS), "worse boots stay");
		check(helper, hunter.getInventory().countItem(Items.BREAD) >= 5, "food taken");
		BotTestAccess.arm(hunter);
		check(helper, hunter.getMainHandItem().is(Items.DIAMOND_SWORD), "the better sword in hand, " + hunter.getMainHandItem());
		check(helper, hunter.containerMenu == hunter.inventoryMenu, "the chest is closed");
		int remedy = BotTestAccess.remedy(hunter);
		check(helper, remedy >= 0 && hunter.getInventory().getItem(remedy).is(Items.POTION), "a healing potion when hurt");
		endRaid(helper);
		helper.succeed();
	}

	/** 보스 봇: 모양마다 맞는 자리를 알고, 거인은 기둥 쪽으로 돌진하지 않는다 */
	@GameTest(maxTicks = 400)
	public void bossKnowsItsReachAndThePillars(GameTestHelper helper) {
		Vec3 east = new Vec3(5, 0, 0);
		check(helper, BotTestAccess.hits("CONE", 10, 90, east, new Vec3(8, 0, 2)) && !BotTestAccess.hits("CONE", 10, 90, east, new Vec3(-3, 0, 0)), "cone");
		check(helper, BotTestAccess.hits("LINE", 23, 8, east, new Vec3(20, 0, 3)) && !BotTestAccess.hits("LINE", 23, 8, east, new Vec3(20, 0, 6)), "line");
		check(helper, BotTestAccess.hits("SPOT", 14, 6, new Vec3(30, 0, 0), new Vec3(18, 0, 0)) && !BotTestAccess.hits("SPOT", 14, 6, new Vec3(30, 0, 0), new Vec3(30, 0, 0)),
				"a jump lands within its range");
		List<ServerPlayer> players = fightRaid(helper, 1);
		MinecraftServer server = helper.getLevel().getServer();
		ServerPlayer boss = players.getFirst();
		Vec3 pillar = Vec3.atBottomCenterOf(Arena.origin(RaidState.get(server).slot())
				.offset(ArenaDefinition.get(server, Mayhem.id("canyon")).orElseThrow().pillars().getFirst()));
		Vec3 out = pillar.subtract(BossRaid.centre(server)).multiply(1, 0, 1).normalize();
		Vec3 before = pillar.subtract(out.scale(12));
		boss.teleportTo(before.x, boss.getY(), before.z);
		check(helper, BotTestAccess.blocked(boss, pillar), "a pillar ahead");
		check(helper, !BotTestAccess.blocked(boss, pillar.subtract(out.scale(12)).add(new Vec3(-out.z, 0, out.x).scale(5)).add(out.scale(-3))), "free to the side");
		Vec3 far = pillar.subtract(out.scale(28));
		boss.teleportTo(far.x, boss.getY(), far.z);
		check(helper, BotTestAccess.blocked(boss, pillar), "one it would just touch at the end of the charge");
		endRaid(helper);
		helper.succeed();
	}

	/** 거인: 토벌대는 기둥을 등지고 유인하거나 기둥 뒤에 숨고, 보스는 그 유인에 걸리지 않게 비껴 돌진하거나 참는다 */
	@GameTest(maxTicks = 400)
	public void bothSidesKnowThePillars(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = players.getFirst();
		ServerPlayer hunter = players.get(1);
		Vec3 bait = BotTestAccess.bait(hunter, boss);
		check(helper, bait != null && BotTestAccess.blocked(boss, bait), "a charge at the bait ends in a pillar, " + bait);
		Vec3 cover = BotTestAccess.cover(hunter, boss);
		check(helper, cover != null && BotTestAccess.blocked(boss, cover) && cover.distanceTo(boss.position()) > bait.distanceTo(boss.position()), "cover is behind one, " + cover);
		hunter.teleportTo(bait.x, bait.y, bait.z);
		Vec3 aim = BotTestAccess.charge(boss, List.of(hunter));
		check(helper, aim == null || !BotTestAccess.blocked(boss, aim), "the boss does not fall for it, " + aim);
		Vec3 pillar = boss.position().add(bait.subtract(boss.position()).yRot((float) Math.toRadians(30)));
		check(helper, !BotTestAccess.blocked(boss, pillar), "free between two pillars");
		hunter.teleportTo(pillar.x, bait.y, pillar.z);
		check(helper, BotTestAccess.charge(boss, List.of(hunter)) != null, "and charges where it is free");
		endRaid(helper);
		helper.succeed();
	}

	/** 봇은 사람만큼 뛰고 달리고 날아간다(서버가 제 속도로 한 번 더 옮기지 않는다) */
	@GameTest(maxTicks = 400)
	public void botsMoveLikePlayers(GameTestHelper helper) {
		ServerPlayer boss = fightRaid(helper, 1, Mayhem.id("ender_dragon")).getFirst();
		double[] moved = BotTestAccess.motion(boss.level(), BossRaid.centre(boss.level().getServer()).add(0, 0, -40));
		String all = java.util.Arrays.toString(moved);
		System.out.println("BOT MOTION " + all);
		check(helper, Math.abs(moved[0] - 1.25) < 0.02, "a jump is 1.25 blocks high, " + all);
		check(helper, moved[1] > 12 && moved[1] < 15.5, "sprint jumping, " + all);
		check(helper, Math.abs(moved[2] - 3.12) < 0.1, "thrown once, not twice, " + all);
		endRaid(helper);
		helper.succeed();
	}

	/** 용: 쏘는 봇은 기둥 위 수정을, 근접 봇은 떨어뜨린 수정을 깨러 가고, 추락하면 보스를 친다. 보스는 수정을 멀리 두고 깨려는 사람을 먼저 쫓는다 */
	@GameTest(maxTicks = 400)
	public void bothSidesKnowTheCrystals(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 2, Mayhem.id("ender_dragon"));
		ServerPlayer boss = players.getFirst();
		ServerPlayer near = players.get(1);
		ServerPlayer far = players.get(2);
		Vec3 centre = BossRaid.centre(boss.level().getServer());
		check(helper, BotTestAccess.crystal(near, boss, true) instanceof DragonCrystal c && EndCrystals.pillars().contains(c), "bows go for the pillars");
		near.getInventory().clearContent();
		check(helper, BotTestAccess.crystal(near, boss, false) == null, "swords cannot reach them");
		near.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 32));
		check(helper, BotTestAccess.crystal(near, boss, false) instanceof DragonCrystal c && EndCrystals.pillars().contains(c), "unless they have blocks to climb");
		DragonCrystal top = EndCrystals.pillars().getFirst();
		double floor = BossRaid.centre(boss.level().getServer()).y;
		int built = BotTestAccess.climb(near, top);
		check(helper, built == 8 && near.getY() == floor + 8, "eight blocks beside the pillar, " + built + " at " + (near.getY() - floor));
		check(helper, top.getBoundingBox().distanceToSqr(near.getEyePosition()) < 9, "in reach of a sword");
		check(helper, BotTestAccess.breaking(near), "and the boss sees it");
		near.getInventory().clearContent();
		near.teleportTo(centre.x + 10, centre.y, centre.z);
		far.teleportTo(centre.x + 10, centre.y, centre.z + 3);
		Vec3 hideout = BotTestAccess.hideout(boss, List.of(near.position(), far.position()));
		check(helper, hideout.distanceTo(near.position()) > 18, "crystals drop away from the hunters, " + hideout.subtract(centre));
		EndCrystals.drop(boss, hideout, 0);
		RaidGameTests.tickRaid(helper, 60);
		check(helper, EndCrystals.alive().size() == 2, "two crystals, " + EndCrystals.alive().size());
		check(helper, BotTestAccess.crystal(near, boss, false) instanceof DragonCrystal c && EndCrystals.alive().contains(c), "swords go for those");
		Vec3 at = EndCrystals.alive().getFirst().position();
		double before = BotTestAccess.value(boss, near);
		near.teleportTo(at.x + 2, at.y, at.z);
		check(helper, BotTestAccess.value(boss, near) < BotTestAccess.value(boss, far), "the boss turns on the one at the crystal, " + before + " -> " + BotTestAccess.value(boss, near));
		com.mayhem.raid.BossGuard.topple(boss, 80);
		check(helper, BotTestAccess.crystal(near, boss, false) == null && BotTestAccess.crystal(far, boss, true) == null, "everyone on the boss while it is down");
		endRaid(helper);
		helper.succeed();
	}

	/** /mayhem bot: 여러 명을 한 번에 넣고 실력을 바꾼다 */
	@GameTest
	public void botCommands(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		var source = server.createCommandSourceStack();
		check(helper, RaidBots.level() == BotLevel.OFF, "bots stand still in tests");
		server.getCommands().performPrefixedCommand(source, "mayhem bot fill 3");
		check(helper, RaidBots.all().size() == 3 && RaidBots.all().stream().allMatch(bot -> server.getPlayerList().getPlayerByName(bot.name()) != null), "three bots");
		server.getCommands().performPrefixedCommand(source, "mayhem bot level expert");
		check(helper, RaidBots.level() == BotLevel.EXPERT, "level set");
		server.getCommands().performPrefixedCommand(source, "mayhem bot level nonsense");
		check(helper, RaidBots.level() == BotLevel.EXPERT, "unknown level ignored");
		server.getCommands().performPrefixedCommand(source, "mayhem bot level off");
		for (int i = 1; i <= 3; i++) {
			server.getCommands().performPrefixedCommand(source, "mayhem bot remove Bot" + i);
		}
		check(helper, RaidBots.all().isEmpty() && server.getPlayerList().getPlayerByName("Bot1") == null, "all gone");
		helper.succeed();
	}

	/** 공허에서 살아남아도 결과의 받은 피해는 잃을 수 있는 체력까지만 센다 */
	@GameTest
	public void survivingTheVoidDoesNotFillTheRecord(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		GameState state = GameState.get(server);
		state.reset();
		state.start();
		ServerPlayer player = RaidGameTests.player(helper);
		ServerLivingEntityEvents.AFTER_DAMAGE.invoker().afterDamage(player, player.damageSources().fellOutOfWorld(), Float.MAX_VALUE, Float.MAX_VALUE, false);
		ServerLivingEntityEvents.AFTER_DAMAGE.invoker().afterDamage(player, player.damageSources().generic(), 10, 4, false);
		var stats = state.stats().get(player.getStringUUID());
		check(helper, stats.damageTaken() == player.getMaxHealth() + 4 && stats.damageReduced() == 6, "taken " + stats.damageTaken() + ", reduced " + stats.damageReduced());
		RaidGameTests.lobby(server);
		helper.succeed();
	}
}
