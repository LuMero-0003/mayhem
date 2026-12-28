package com.mayhem.test;

import static com.mayhem.test.RaidGameTests.check;
import static com.mayhem.test.RaidGameTests.endRaid;
import static com.mayhem.test.RaidGameTests.fightRaid;
import static com.mayhem.test.RaidGameTests.plainBoss;
import static com.mayhem.test.RaidGameTests.tickRaid;

import com.mayhem.Mayhem;
import com.mayhem.augment.AugmentRegistry;
import com.mayhem.augment.AugmentService;
import com.mayhem.augment.ModAttachments;
import com.mayhem.augment.ModAttributes;
import com.mayhem.augment.PlayerAugmentData;
import com.mayhem.combat.Cleric;
import com.mayhem.combat.DamageCredit;
import com.mayhem.combat.SpectatorHold;
import com.mayhem.engineer.Engineer;
import com.mayhem.game.GameState;
import com.mayhem.game.PlayerStats;
import com.mayhem.raid.BossGuard;
import com.mayhem.raid.RaidSettings;
import com.mayhem.raid.RaidState;
import com.mayhem.skill.DefenseSkills;
import com.mayhem.skill.SkillService;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;

/** 보스전의 아군 보조: 강화된 기존 증강, 보스전 전용 증강 8개, 회복량·보호막 집계. */
public class RaidSupportGameTests {
	private static final List<String> RAID_ONLY = List.of("aid_shield", "guardian_angel", "battle_standard", "mending_mist",
			"shield_beacon", "swift_order", "life_link", "spirit_bond");

	/** 보스 + 토벌자 둘. 두 번째 토벌자는 첫 번째에게서 distance칸 떨어져 있다 */
	private static List<ServerPlayer> pair(GameTestHelper helper, double distance, String augment) {
		List<ServerPlayer> players = fightRaid(helper, 2);
		ServerPlayer giver = players.get(1);
		players.get(2).setPos(giver.getX() + distance, giver.getY(), giver.getZ());
		// 시험용 플레이어는 청크를 켜지 않는다: 갓 불러온 청크의 엔티티는 다음 tick까지 찾을 수 없어 아군이 빠지곤 했다
		var entities = helper.getLevel().getEntityManager();
		for (ServerPlayer player : players) {
			if (!entities.canPositionTick(player.blockPosition())) {
				entities.updateChunkStatus(player.chunkPosition(), net.minecraft.world.level.entity.Visibility.TICKING);
			}
		}
		check(helper, AugmentService.giveAugment(giver, Mayhem.id(augment), 1) == 1, "gets " + augment);
		return players;
	}

	private static void use(GameTestHelper helper, ServerPlayer player) {
		SkillService.Result result = SkillService.useActive(player, 0);
		check(helper, result == SkillService.Result.OK, "skill " + result);
	}

	private static float support(ServerPlayer player) {
		return GameState.get(player.level().getServer()).stats()
				.getOrDefault(player.getUUID().toString(), PlayerStats.empty("")).support();
	}

	private static void near(GameTestHelper helper, double value, double expected, String what) {
		check(helper, Math.abs(value - expected) < 0.01, what + " " + value + ", expected " + expected);
	}

	private static void done(GameTestHelper helper) {
		endRaid(helper);
		helper.succeed();
	}

	/** 치유의 종: 12칸 안을 7 회복, 쿨다운 30초. 자신에게 준 것은 세지 않는다 */
	@GameTest
	public void raidBellHealsMore(GameTestHelper helper) {
		List<ServerPlayer> players = pair(helper, 11, "healing_touch");
		ServerPlayer giver = players.get(1);
		ServerPlayer ally = players.get(2);
		giver.setHealth(5);
		ally.setHealth(5);
		use(helper, giver);
		near(helper, ally.getHealth(), 12, "ally health");
		near(helper, giver.getHealth(), 12, "own health");
		near(helper, support(giver), 7, "support");
		near(helper, SkillService.view(giver).slots().getFirst().cooldown(), 600, "cooldown");
		done(helper);
	}

	@GameTest
	public void raidBlessingShields(GameTestHelper helper) {
		List<ServerPlayer> players = pair(helper, 11, "blessing");
		use(helper, players.get(1));
		near(helper, players.get(2).getAbsorptionAmount(), 4, "absorption");
		near(helper, support(players.get(1)), 4, "support");
		near(helper, SkillService.view(players.get(1)).slots().getFirst().cooldown(), 1200, "cooldown");
		done(helper);
	}

	@GameTest
	public void raidDrumDomeAndChainAreStronger(GameTestHelper helper) {
		List<ServerPlayer> players = pair(helper, 5, "war_drum");
		ServerPlayer giver = players.get(1);
		ServerPlayer ally = players.get(2);
		use(helper, giver);
		near(helper, ally.getAttribute(Attributes.ATTACK_DAMAGE).getModifier(Mayhem.id("war_drum")).amount(), 0.3, "drum");
		AugmentService.giveAugment(giver, Mayhem.id("guardian_chain"), 1);
		near(helper, ModAttributes.value(giver, ModAttributes.GUARDIAN_CHAIN), 0.3, "chain");
		AugmentService.giveAugment(giver, Mayhem.id("guardian_dome"), 1);
		check(helper, SkillService.useActive(giver, 1) == SkillService.Result.OK, "dome");
		near(helper, DefenseSkills.domeScale(ally), 0.6, "dome");
		near(helper, SkillService.view(giver).slots().get(1).cooldown(), 800, "dome cooldown");
		done(helper);
	}

	/** 남이 걸어 준 재생·즉시 치유·흡수도 준 사람의 것으로 센다 */
	@GameTest
	public void effectsFromOthersCount(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 2);
		ServerPlayer giver = players.get(1);
		ServerPlayer ally = players.get(2);
		ally.setHealth(5);
		ally.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200), giver);
		MobEffects.REGENERATION.value().applyEffectTick(ally.level(), ally, 0);
		near(helper, support(giver), 1, "regeneration");
		MobEffects.INSTANT_HEALTH.value().applyInstantaneousEffect(ally.level(), null, giver, ally, 0, 1);
		near(helper, support(giver), 5, "instant health");
		ally.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200), giver);
		near(helper, support(giver), 9, "absorption");
		// 스스로 건 것
		giver.setHealth(5);
		giver.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200), giver);
		MobEffects.REGENERATION.value().applyEffectTick(giver.level(), giver, 0);
		near(helper, support(giver), 9, "own regeneration");
		done(helper);
	}

	/**
	 * 거인은 폭 3.8칸·키 11.5칸이다: 범위 스킬은 발 가운데나 몸 중심이 아니라 몸까지의 거리로 잰다.
	 * (가짜 플레이어는 크리에이티브로 고정되어 스킬 대상에서 빠지므로 판정 함수를 직접 본다)
	 */
	@GameTest
	public void areaSkillsReachTheGiantsBody(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 2);
		ServerPlayer boss = plainBoss(helper, players);
		ServerPlayer hunter = players.get(1);
		facing(hunter, boss, 4.4);
		net.minecraft.world.phys.Vec3 eye = hunter.getEyePosition();
		net.minecraft.world.phys.Vec3 look = hunter.getLookAngle();
		check(helper, com.mayhem.combat.Targets.within(boss, hunter.position(), 3), "body is 2.5 blocks away");
		check(helper, !com.mayhem.combat.Targets.within(boss, hunter.position(), 2), "not closer");
		check(helper, com.mayhem.combat.Targets.centerWithin(boss, eye, 3), "body from the eye");
		check(helper, com.mayhem.combat.Targets.facing(boss, eye, look) > 0.99, "looking at its legs is looking at it");
		check(helper, com.mayhem.combat.Targets.facing(boss, eye, look.scale(-1)) < 0, "behind the back");
		ServerPlayer other = players.get(2);
		facing(hunter, other, 4.4);
		check(helper, !com.mayhem.combat.Targets.within(other, hunter.position(), 4.3), "others are still measured from the feet");
		done(helper);
	}

	/** 거인의 몸을 조준한 스킬은 몸을 뚫고 뒤쪽 땅이 아니라 거인의 발밑으로 간다 */
	@GameTest
	public void aimingAtTheGiantLandsOnIt(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = plainBoss(helper, players);
		ServerPlayer hunter = players.get(1);
		facing(hunter, boss, 9);
		net.minecraft.world.phys.Vec3 eye = hunter.getEyePosition();
		net.minecraft.world.phys.Vec3 behind = eye.add(hunter.getLookAngle().scale(20));
		check(helper, com.mayhem.combat.Targets.overBoss(hunter, behind).distanceTo(boss.position()) < 0.01, "stops at the giant");
		net.minecraft.world.phys.Vec3 front = eye.add(hunter.getLookAngle().scale(4));
		check(helper, com.mayhem.combat.Targets.overBoss(hunter, front).equals(front), "nearer point stays");
		done(helper);
	}

	private static void facing(ServerPlayer hunter, ServerPlayer boss, double distance) {
		boss.refreshDimensions();
		hunter.setPos(boss.getX(), boss.getY(), boss.getZ() + distance);
		hunter.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, boss.position().add(0, 2, 0));
	}

	/** 힐링 팩터: 보스전에서는 재생 효과 대신 5초마다 1(전투 밖 2) */
	@GameTest
	public void healingFactorIsHalvedInARaid(GameTestHelper helper) {
		List<ServerPlayer> players = pair(helper, 5, "healing_factor");
		ServerPlayer hunter = players.get(1);
		check(helper, !hunter.hasEffect(MobEffects.REGENERATION), "no regeneration effect");
		hunter.setHealth(5);
		com.mayhem.augment.CombatTracker.mark(hunter);
		tickRaid(helper, 100);
		near(helper, hunter.getHealth(), 6, "in combat");
		com.mayhem.augment.CombatTracker.clear(hunter);
		tickRaid(helper, 100);
		near(helper, hunter.getHealth(), 8, "out of combat");
		done(helper);
	}

	/** 포탑 화살: 주인이 방금 때렸어도 들어가고, 피해는 야생과 같다. 쿨다운 60초 */
	@GameTest
	public void turretIsNotBlockedByItsOwner(GameTestHelper helper) {
		List<ServerPlayer> players = pair(helper, 5, "portable_turret");
		ServerPlayer boss = plainBoss(helper, players);
		ServerPlayer owner = players.get(1);
		near(helper, com.mayhem.engineer.Turret.arrowDamage(owner), 3, "arrow damage");
		check(helper, dealt(boss, owner) == 10, "first hit");
		boss.setHealth(3000);
		var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(boss.level(), 0, 0, 0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
		arrow.setOwner(owner);
		arrow.addTag("mayhem_turret_arrow");
		boss.hurtServer(boss.level(), boss.damageSources().arrow(arrow, owner), 5);
		check(helper, boss.getHealth() < 3000, "the arrow counts too");
		use(helper, owner);
		near(helper, SkillService.view(owner).slots().getFirst().cooldown(), 1200, "cooldown");
		done(helper);
	}

	/** 리라: 연타해도 빨라지지 않는다. 1초를 누르고 있어야 첫 효과가 나온다 */
	@GameTest
	public void tappingTheLyreDoesNothing(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer hunter = players.get(1);
		var lyre = new net.minecraft.world.item.ItemStack(com.mayhem.item.ModItems.BARD_LYRE);
		for (int tap = 0; tap < 10; tap++) {
			for (int used = 0; used < 4; used++) {
				lyre.getItem().onUseTick(hunter.level(), hunter, lyre, 72000 - used);
			}
		}
		near(helper, hunter.getAbsorptionAmount(), 0, "absorption from tapping");
		check(helper, !hunter.hasEffect(MobEffects.REGENERATION), "no regeneration from tapping");
		lyre.getItem().onUseTick(hunter.level(), hunter, lyre, 72000 - 20);
		near(helper, hunter.getAbsorptionAmount(), 1, "after one second");
		check(helper, hunter.hasEffect(MobEffects.REGENERATION), "regeneration after one second");
		done(helper);
	}

	/** 원시인은 직업 무기를 못 쓰고 제작도 못 하므로 보스전에서는 돌도끼를 준다 */
	@GameTest
	public void cavemanGetsAStoneAxeInARaid(GameTestHelper helper) {
		List<ServerPlayer> players = pair(helper, 5, "caveman");
		check(helper, players.get(1).getInventory().contains(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE_AXE))
				|| players.get(1).getInventory().countItem(net.minecraft.world.item.Items.STONE_AXE) == 1, "no stone axe");
		done(helper);
	}

	/** 새 증강은 보스전에서 토벌자가 둘 이상일 때만 나온다 */
	@GameTest
	public void raidOnlyAugmentsNeedATeam(GameTestHelper helper) {
		Set<Identifier> ids = Set.copyOf(RAID_ONLY.stream().map(Mayhem::id).toList());
		for (int hunters = 1; hunters <= 2; hunters++) {
			ServerPlayer hunter = fightRaid(helper, hunters).get(1);
			seen(hunter, ids);
			int size = AugmentService.graveyardPool(hunter).size();
			check(helper, size == (hunters == 1 ? 0 : 8), hunters + " hunters, " + AugmentService.graveyardPool(hunter));
			endRaid(helper);
			seen(hunter, ids);
			check(helper, AugmentService.graveyardPool(hunter).isEmpty(), "not outside a raid");
		}
		helper.succeed();
	}

	private static void seen(ServerPlayer player, Set<Identifier> ids) {
		player.setAttached(ModAttachments.PLAYER_AUGMENTS,
				PlayerAugmentData.fresh(GameState.get(player.level().getServer()).gameId()).withSeen(ids));
	}

	@GameTest
	public void aidShieldFindsTheWeakest(GameTestHelper helper) {
		List<ServerPlayer> players = pair(helper, 15, "aid_shield");
		players.get(2).setHealth(5);
		use(helper, players.get(1));
		near(helper, players.get(2).getAbsorptionAmount(), 6, "ally");
		near(helper, players.get(1).getAbsorptionAmount(), 3, "self");
		near(helper, support(players.get(1)), 6, "support");
		near(helper, SkillService.view(players.get(1)).slots().getFirst().cooldown(), 600, "cooldown");
		done(helper);
	}

	/** 수호천사: 팀원의 부활 대기 40% 감소. 가진 사람이 죽어 있으면 없다 */
	@GameTest
	public void guardianAngelShortensRespawns(GameTestHelper helper) {
		List<ServerPlayer> players = pair(helper, 5, "guardian_angel");
		var server = helper.getLevel().getServer();
		RaidSettings f = RaidState.get(server).settings();
		RaidState.get(server).setSettings(new RaidSettings(f.pickSeconds(), f.sealSeconds(), f.fightSeconds(), f.collapseSeconds(), 3, 10,
				f.startTokens(), f.startFragments(), 100, 100));
		ServerPlayer ally = players.get(2);
		dieAndRespawn(ally);
		near(helper, SpectatorHold.remaining(ally), 120, "wait");
		dieAndRespawn(players.get(1));
		near(helper, SpectatorHold.remaining(players.get(1)), 200, "not for the angel");
		dieAndRespawn(ally);
		near(helper, SpectatorHold.remaining(ally), 200, "the angel is down");
		done(helper);
	}

	private static void dieAndRespawn(ServerPlayer player) {
		ServerLivingEntityEvents.AFTER_DEATH.invoker().afterDeath(player, player.damageSources().fall());
		ServerPlayerEvents.AFTER_RESPAWN.invoker().afterRespawn(player, player, false);
	}

	/** 군기: 10칸 안의 아군이 주는 피해 +10%, 겹치지 않는다 */
	@GameTest
	public void battleStandardRaisesDamage(GameTestHelper helper) {
		List<ServerPlayer> players = pair(helper, 9, "battle_standard");
		ServerPlayer boss = plainBoss(helper, players);
		ServerPlayer ally = players.get(2);
		near(helper, dealt(boss, ally), 11, "with the standard");
		// 때린 사람의 무적 시간이 지난 뒤, 전투장 밖이면 되돌려지지 않게 바로 잰다
		tickRaid(helper, 20);
		ally.setPos(players.get(1).getX() + 11, players.get(1).getY(), players.get(1).getZ());
		near(helper, dealt(boss, ally), 10, "too far");
		done(helper);
	}

	private static float dealt(ServerPlayer boss, ServerPlayer hunter) {
		boss.setHealth(3000);
		boss.hurtServer(boss.level(), hunter.damageSources().indirectMagic(hunter, hunter), 10);
		return 3000 - boss.getHealth();
	}

	/** 치유의 안개: 반경 5칸에 8초 동안 초당 1. 밖은 아니다 */
	@GameTest
	public void mendingMistHealsInside(GameTestHelper helper) {
		List<ServerPlayer> players = pair(helper, 4, "mending_mist");
		ServerPlayer ally = players.get(2);
		ally.setHealth(2);
		use(helper, players.get(1));
		tickRaid(helper, 60);
		near(helper, SkillService.view(players.get(1)).slots().getFirst().cooldown(), 800, "cooldown");
		near(helper, ally.getHealth(), 5, "3 seconds");
		ally.setPos(ally.getX() + 4, ally.getY(), ally.getZ());
		tickRaid(helper, 40);
		near(helper, ally.getHealth(), 5, "outside");
		ally.setPos(ally.getX() - 4, ally.getY(), ally.getZ());
		tickRaid(helper, 40);
		near(helper, ally.getHealth(), 7, "back inside");
		done(helper);
	}

	/** 보호막 발생 장치: 2초마다 흡수 체력 2, 이 장치로는 8까지 */
	@GameTest
	public void shieldBeaconBuildsAbsorption(GameTestHelper helper) {
		List<ServerPlayer> players = pair(helper, 5, "shield_beacon");
		use(helper, players.get(1));
		tickRaid(helper, 40);
		near(helper, players.get(2).getAbsorptionAmount(), 2, "2 seconds");
		tickRaid(helper, 120);
		near(helper, players.get(2).getAbsorptionAmount(), 8, "8 seconds");
		tickRaid(helper, 40);
		near(helper, players.get(2).getAbsorptionAmount(), 8, "no more than 8");
		near(helper, support(players.get(1)), 8, "support");
		done(helper);
	}

	@GameTest
	public void swiftOrderSpeedsAllies(GameTestHelper helper) {
		List<ServerPlayer> players = pair(helper, 15, "swift_order");
		use(helper, players.get(1));
		near(helper, players.get(2).getAttribute(Attributes.MOVEMENT_SPEED).getModifier(Mayhem.id("swift_order")).amount(), 0.2, "speed");
		done(helper);
	}

	/** 생명 공유: 내가 받는 회복의 40%가 가까운 아군에게. 둘이 같이 가져도 끝없이 오가지 않는다 */
	@GameTest
	public void lifeLinkSharesHealing(GameTestHelper helper) {
		List<ServerPlayer> players = pair(helper, 10, "life_link");
		ServerPlayer giver = players.get(1);
		ServerPlayer ally = players.get(2);
		AugmentService.giveAugment(ally, Mayhem.id("life_link"), 1);
		giver.setHealth(5);
		ally.setHealth(5);
		giver.heal(5);
		near(helper, giver.getHealth(), 10, "own");
		near(helper, ally.getHealth(), 7, "shared");
		near(helper, support(giver), 2, "support");
		done(helper);
	}

	/** 생명 공유를 여럿이 가져도 한 아군은 1초에 한 번만 나눠 받는다 */
	@GameTest
	public void lifeLinkReachesAnAllyOnceASecond(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 3);
		ServerPlayer first = players.get(1);
		ServerPlayer second = players.get(2);
		ServerPlayer weak = players.get(3);
		for (ServerPlayer holder : List.of(first, second)) {
			holder.setPos(weak.getX() + 3, weak.getY(), weak.getZ());
			AugmentService.giveAugment(holder, Mayhem.id("life_link"), 1);
			holder.setHealth(10);
		}
		weak.setHealth(2);
		first.heal(5);
		second.heal(5);
		near(helper, weak.getHealth(), 4, "shared once");
		tickRaid(helper, 20);
		float before = weak.getHealth();
		second.heal(5);
		near(helper, weak.getHealth() - before, 2, "again after a second");
		done(helper);
	}

	/** 남에게 받는 회복은 10까지 그대로, 넘는 만큼은 30%. 10초에 걸쳐 다시 찬다. 스스로 하는 회복은 줄지 않는다 */
	@GameTest
	public void healingFromOthersHasALimit(GameTestHelper helper) {
		List<ServerPlayer> players = pair(helper, 5, "healing_touch");
		ServerPlayer giver = players.get(1);
		ServerPlayer ally = players.get(2);
		ally.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
		ally.setHealth(99);
		Cleric.heal(giver, ally, 10);
		near(helper, ally.getHealth(), 100, "full");
		// 넘쳐서 버려진 회복은 한도를 쓰지 않는다: 9 남음
		ally.setHealth(10);
		Cleric.heal(giver, ally, 8);
		near(helper, ally.getHealth(), 18, "within the limit");
		Cleric.heal(giver, ally, 8);
		near(helper, ally.getHealth(), 18 + 1 + 7 * 0.3, "past the limit");
		float before = ally.getHealth();
		ally.heal(8);
		near(helper, ally.getHealth() - before, 8, "own healing");
		tickRaid(helper, 100);
		before = ally.getHealth();
		Cleric.heal(giver, ally, 8);
		near(helper, ally.getHealth() - before, 5 + 3 * 0.3, "half back after 5s");
		done(helper);
	}

	/** 리라: 보호막은 연주를 시작하고 8초 동안만 쌓이고 20초 쉰다. 재생은 계속된다. 끊어 쳐도 시간은 흐른다 */
	@GameTest
	public void lyreShieldRests(GameTestHelper helper) {
		List<ServerPlayer> players = pair(helper, 5, "wandering_bard");
		ServerPlayer bard = players.get(1);
		ServerPlayer ally = players.get(2);
		var lyre = new net.minecraft.world.item.ItemStack(com.mayhem.item.ModItems.BARD_LYRE);
		for (int second = 1; second <= 12; second++) {
			lyre.getItem().onUseTick(bard.level(), bard, lyre, 72000 - 20 * second);
			tickRaid(helper, 20);
		}
		near(helper, ally.getAbsorptionAmount(), 8, "eight seconds of shield");
		ally.removeAllEffects();
		tickRaid(helper, 15 * 20);
		lyre.getItem().onUseTick(bard.level(), bard, lyre, 72000 - 20);
		near(helper, ally.getAbsorptionAmount(), 8, "still resting after 27s");
		check(helper, ally.hasEffect(MobEffects.REGENERATION), "regeneration goes on");
		tickRaid(helper, 20);
		lyre.getItem().onUseTick(bard.level(), bard, lyre, 72000 - 20);
		near(helper, ally.getAbsorptionAmount(), 9, "again after 28s");
		done(helper);
	}

	/** 정령의 유대: 내 소환수가 보스를 때리면 1초에 한 번 가장 약한 아군이 1 회복 */
	@GameTest
	public void spiritBondHealsOnSummonHits(GameTestHelper helper) {
		List<ServerPlayer> players = pair(helper, 10, "spirit_bond");
		ServerPlayer ally = players.get(2);
		ally.setHealth(5);
		var hit = new DamageCredit.Credit(players.get(1), players.getFirst(), 5, DamageCredit.Source.PET, "minecraft:wolf");
		DamageCredit.CREDITED.invoker().onCredited(hit);
		DamageCredit.CREDITED.invoker().onCredited(hit);
		near(helper, ally.getHealth(), 6, "once a second");
		tickRaid(helper, 20);
		DamageCredit.CREDITED.invoker().onCredited(hit);
		near(helper, ally.getHealth(), 7, "again");
		done(helper);
	}

	/** 제작하던 증강템(덫·지뢰): 처음에 여러 개, 30초마다 2개 더, 들고 있을 수 있는 것은 8개까지 */
	@GameTest
	public void craftedDevicesAreSupplied(GameTestHelper helper) {
		ServerPlayer hunter = fightRaid(helper, 1).get(1);
		longFight(helper);
		check(helper, AugmentRegistry.get(helper.getLevel().getServer(), Mayhem.id("trapper")).orElseThrow().bossRaid()
				&& AugmentRegistry.get(helper.getLevel().getServer(), Mayhem.id("landmine")).orElseThrow().bossRaid(), "in the raid pool");
		var inventory = hunter.getInventory();
		var trap = Engineer.TRAP.asItem();
		var mine = Engineer.LANDMINE.asItem();
		AugmentService.giveAugment(hunter, Mayhem.id("trapper"), 1);
		AugmentService.giveAugment(hunter, Mayhem.id("landmine"), 1);
		near(helper, inventory.countItem(trap), 6, "traps at first");
		near(helper, inventory.countItem(mine), 4, "mines at first");
		tickRaid(helper, 600);
		near(helper, inventory.countItem(trap), 8, "traps after 30 seconds");
		near(helper, inventory.countItem(mine), 6, "mines after 30 seconds");
		tickRaid(helper, 1200);
		near(helper, inventory.countItem(trap), 8, "no more than 8");
		inventory.getItem(inventory.findSlotMatchingItem(new net.minecraft.world.item.ItemStack(trap))).shrink(5);
		tickRaid(helper, 580);
		near(helper, inventory.countItem(trap), 3, "a full wait after using some");
		tickRaid(helper, 40);
		near(helper, inventory.countItem(trap), 5, "supplied again");
		done(helper);
	}

	private static void longFight(GameTestHelper helper) {
		RaidState raid = RaidState.get(helper.getLevel().getServer());
		RaidSettings f = raid.settings();
		raid.setSettings(new RaidSettings(f.pickSeconds(), f.sealSeconds(), 900, f.collapseSeconds(), f.lives(), f.respawnSeconds(),
				f.startTokens(), f.startFragments(), 100, 100));
	}

	/** 토벌자는 덫·지뢰를 건드리지 않는다. 덫을 밟은 보스는 1초 기절하고, 15초 동안은 다른 덫이 남아 있다 */
	@GameTest
	public void devicesWaitForTheBoss(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 2);
		longFight(helper);
		ServerPlayer boss = players.getFirst();
		var level = helper.getLevel();
		var pos = helper.absolutePos(new net.minecraft.core.BlockPos(1, 2, 1));
		level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
		for (var device : List.of(Engineer.TRAP, Engineer.LANDMINE)) {
			level.setBlockAndUpdate(pos, device.defaultBlockState());
			if (device == Engineer.LANDMINE) {
				Engineer.Mines.get(level).put(pos, players.get(1).getUUID());
			}
			step(level, pos, players.get(1));
			step(level, pos, players.get(2));
			check(helper, level.getBlockState(pos).is(device), device + " is still there");
			step(level, pos, boss);
			check(helper, level.getBlockState(pos).isAir(), device + " goes off under the boss");
		}
		check(helper, BossGuard.stunned(boss), "stunned");
		tickRaid(helper, 21);
		check(helper, !BossGuard.stunned(boss), "for one second");
		level.setBlockAndUpdate(pos, Engineer.TRAP.defaultBlockState());
		step(level, pos, boss);
		check(helper, level.getBlockState(pos).is(Engineer.TRAP) && !BossGuard.stunned(boss), "not again so soon");
		tickRaid(helper, 300);
		step(level, pos, boss);
		check(helper, BossGuard.stunned(boss), "again after 15 seconds");
		level.setBlockAndUpdate(pos.below(), Blocks.AIR.defaultBlockState());
		done(helper);
	}

	/** 지뢰: 보스전이라고 더 아프지 않고, 피해 로그에는 손에 든 아이템이 아니라 지뢰로 남는다 */
	@GameTest
	public void landmineIsLoggedAsALandmine(GameTestHelper helper) {
		List<ServerPlayer> players = pair(helper, 5, "landmine");
		ServerPlayer boss = plainBoss(helper, players);
		ServerPlayer owner = players.get(1);
		owner.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COOKED_BEEF));
		String[] logged = new String[1];
		com.mayhem.combat.DamageCredit.CREDITED.register(credit -> {
			if (credit.attacker() == owner) {
				logged[0] = com.mayhem.game.GameResults.logKey(credit);
			}
		});
		Engineer.detonate(boss.level(), boss.blockPosition(), owner.getUUID());
		float lost = 3100F - boss.getHealth();
		check(helper, lost > 20 && lost <= 43, "one mine took " + lost);
		check(helper, "a|mayhem:landmine".equals(logged[0]), "logged as " + logged[0]);
		done(helper);
	}

	private static void step(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos, ServerPlayer player) {
		level.getBlockState(pos).entityInside(level, pos, player, InsideBlockEffectApplier.NOOP, false);
	}
}
