package com.mayhem.test;

import static com.mayhem.test.RaidGameTests.aimAt;
import static com.mayhem.test.RaidGameTests.castAt;
import static com.mayhem.test.RaidGameTests.check;
import static com.mayhem.test.RaidGameTests.endRaid;
import static com.mayhem.test.RaidGameTests.fightRaid;
import static com.mayhem.test.RaidGameTests.lost;
import static com.mayhem.test.RaidGameTests.plainBoss;
import static com.mayhem.test.RaidGameTests.planks;
import static com.mayhem.test.RaidGameTests.press;
import static com.mayhem.test.RaidGameTests.target;
import static com.mayhem.test.RaidGameTests.tickRaid;
import static com.mayhem.test.RaidGameTests.vulnerable;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mayhem.Mayhem;
import com.mayhem.augment.AugmentService;
import com.mayhem.augment.ModAttributes;
import com.mayhem.combat.DamageHooks;
import com.mayhem.combat.KeraunosBolt;
import com.mayhem.combat.Targets;
import com.mayhem.game.GameState;
import com.mayhem.network.BossInputPayload;
import com.mayhem.raid.Arena;
import com.mayhem.raid.ArenaDefinition;
import com.mayhem.raid.BossBody;
import com.mayhem.raid.BossDefinition;
import com.mayhem.raid.BossFlight;
import com.mayhem.raid.BossGuard;
import com.mayhem.raid.BossInput;
import com.mayhem.raid.BossParts;
import com.mayhem.raid.BossRaid;
import com.mayhem.raid.BossRegistry;
import com.mayhem.raid.BossRig;
import com.mayhem.raid.BreathPatches;
import com.mayhem.raid.FixedDamage;
import com.mayhem.raid.RaidPhase;
import com.mayhem.raid.RaidSettings;
import com.mayhem.raid.RaidState;
import com.mayhem.raid.RaidTeams;
import com.mayhem.raid.RaidTestAccess;
import com.mayhem.raid.Telegraph;
import com.mayhem.raid.Telegraphs;
import com.mayhem.raid.boss.DragonCrystal;
import com.mayhem.raid.boss.DragonFx;
import com.mayhem.raid.boss.EndCrystals;
import com.mayhem.raid.boss.EnderDragon;
import com.mayhem.raid.boss.SiegeGiant;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 엔더 드래곤과, 그것을 위해 보스마다 다르게 만든 공통 규칙. */
public class DragonGameTests {
	private static final Identifier GIANT = com.mayhem.Mayhem.id("siege_giant");

	/** 파성거인의 정의에서 페이즈만 둘로 바꾼 것 */
	private static JsonObject twoPhases() {
		try (Reader in = new InputStreamReader(BossDefinition.class.getResourceAsStream("/data/mayhem/mayhem/boss/siege_giant.json"), StandardCharsets.UTF_8)) {
			JsonObject json = JsonParser.parseReader(in).getAsJsonObject();
			json.add("phases", JsonParser.parseString("[0.5]"));
			json.addProperty("phase_tokens", 2);
			json.addProperty("health", 0.9);
			json.add("basic_interval", JsonParser.parseString("[24, 20]"));
			return json;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** 페이즈 경계·보상·체력 배율은 보스마다 다르다 */
	@GameTest
	public void phasesComeFromTheDefinition(GameTestHelper helper) {
		var giant = BossRegistry.get(helper.getLevel().getServer(), GIANT).orElseThrow();
		check(helper, giant.phases().at().equals(List.of(0.66F, 0.33F)) && giant.phases().tokens() == 1 && giant.body().health() == 1, "the giant is unchanged");
		JsonObject json = twoPhases();
		var two = BossDefinition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
		check(helper, two.phases().at().equals(List.of(0.5F)) && two.phases().tokens() == 2 && two.body().health() == 0.9F, "two phases " + two.phases());
		json.add("basic_interval", JsonParser.parseString("[24, 20, 16]"));
		check(helper, BossDefinition.CODEC.parse(JsonOps.INSTANCE, json).isError(), "one interval per phase");
		json.add("basic_interval", JsonParser.parseString("[24, 20, 16]"));
		json.add("phases", JsonParser.parseString("[0.3, 0.6]"));
		check(helper, BossDefinition.CODEC.parse(JsonOps.INSTANCE, json).isError(), "phases go down");
		helper.succeed();
	}

	/** 두 칸을 쌓으면 뒤에 있는 사람은 맞지 않고, 한 칸이면 맞는다 */
	@GameTest
	public void coverStopsTheBreath(GameTestHelper helper) {
		ServerPlayer boss = plainBoss(helper, fightRaid(helper, 1));
		LivingEntity low = target(boss, 6, 0);
		LivingEntity high = target(boss, -6, 0);
		planks(boss, 4, 4, 0, 0, -2, 2);
		planks(boss, -4, -4, 0, 1, -2, 2);
		Telegraph circle = new Telegraph(Telegraph.Shape.CIRCLE, boss.position(), 0, 8, 0, 5, Telegraph.Kind.DAMAGE).covered(Telegraph.Cover.SIGHT);
		List<LivingEntity> hit = Telegraphs.targets(boss, circle);
		check(helper, hit.contains(low) && !hit.contains(high), "one block does not cover, two do");
		endRaid(helper);
		helper.succeed();
	}

	/** 예고가 몸을 따라오고, 그동안 절반 속도로 걷되 다른 공격은 못 한다 */
	@GameTest
	public void walkingAttackFollowsTheBody(GameTestHelper helper) {
		ServerPlayer boss = plainBoss(helper, fightRaid(helper, 1));
		tickRaid(helper, 1);
		double speed = boss.getAttributeValue(Attributes.MOVEMENT_SPEED);
		LivingEntity left = target(boss, 0, 6);
		LivingEntity reached = target(boss, 10, 6);
		BossBody.act(boss, "test_walk", 10, 0, 0.5F);
		Telegraphs.cast(boss, new Telegraph(Telegraph.Shape.CONE, boss.position(), 0, 8, 90, 10, Telegraph.Kind.DAMAGE).following(boss),
				targets -> targets.forEach(t -> SiegeGiant.melee(boss, t, "test_walk", 8)));
		tickRaid(helper, 1);
		check(helper, Math.abs(boss.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed / 2) < 1e-4, "half speed");
		press(boss, 1, 5, 0);
		check(helper, BossInput.cooldown(1) == 0, "no other attack meanwhile");
		boss.setPos(boss.getX() + 10, boss.getY(), boss.getZ());
		float[] lost = lost(helper, 12, left, reached);
		check(helper, lost[0] == 0 && lost[1] > 0, "the range moved with the body");
		check(helper, Math.abs(boss.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed) < 1e-4, "full speed again");
		endRaid(helper);
		helper.succeed();
	}

	/** 방어구와 저항이 있어도 초당 2, 겹쳐도 초당 2 */
	@GameTest
	public void breathPatchDealsFixedDamage(GameTestHelper helper) {
		ServerPlayer boss = plainBoss(helper, fightRaid(helper, 1));
		LivingEntity target = target(boss, 5, 0);
		target.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
		target.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 400, 2));
		LivingEntity outside = target(boss, 5, 5);
		Telegraph circle = new Telegraph(Telegraph.Shape.CIRCLE, target.position(), 0, 3, 0, 0, Telegraph.Kind.DAMAGE);
		BreathPatches.leave(boss, circle);
		BreathPatches.leave(boss, circle);
		float[] lost = lost(helper, 40, target, outside);
		check(helper, lost[0] == 4 && lost[1] == 0, "2 a second, lost " + lost[0] + " and outside " + lost[1]);
		target.setPos(target.getX(), target.getY() + 1.2, target.getZ());
		check(helper, lost(helper, 20, target)[0] == 2, "jumping does not help");
		tickRaid(helper, 1);
		check(helper, BreathPatches.count() == 0, "gone after 3 seconds");
		endRaid(helper);
		helper.succeed();
	}

	/** 비행 장판은 끝날 때까지 남았다가 3초 뒤 한꺼번에 사라진다 */
	@GameTest
	public void heldPatchesVanishTogether(GameTestHelper helper) {
		ServerPlayer boss = plainBoss(helper, fightRaid(helper, 1));
		Telegraph line = new Telegraph(Telegraph.Shape.LINE, boss.position(), 0, 10, 3, 0, Telegraph.Kind.DAMAGE);
		boss.setAttached(BossFlight.STATE, new BossFlight(boss.position(), false));
		BreathPatches.hold(boss, line);
		tickRaid(helper, 100);
		BreathPatches.hold(boss, line);
		check(helper, BreathPatches.count() == 2, "still there after 5 seconds");
		BreathPatches.release();
		tickRaid(helper, 59);
		check(helper, BreathPatches.count() == 2, "both until 3 seconds later");
		tickRaid(helper, 1);
		check(helper, BreathPatches.count() == 0, "both gone in the same tick");
		BreathPatches.hold(boss, line);
		endRaid(helper);
		check(helper, BreathPatches.count() == 0, "gone with the raid");
		helper.succeed();
	}

	/** 고정 피해는 방어구를 무시하고, 보스의 피해로 기록되며, 죽을 양이면 보스의 처치다 */
	@GameTest
	public void fixedDamageIsCredited(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = plainBoss(helper, players);
		ServerPlayer hunter = players.get(1);
		vulnerable(hunter);
		hunter.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
		hunter.setHealth(20);
		check(helper, FixedDamage.deal(hunter, 3, boss, "dragon_breath") && hunter.getHealth() == 17, "3 exactly, left " + hunter.getHealth());
		var log = GameState.get(helper.getLevel().getServer()).stats().get(boss.getUUID().toString()).dealtLog();
		check(helper, log.size() == 1 && log.keySet().iterator().next().endsWith("|dragon_breath") && log.containsValue(3F), "logged for the boss, got " + log);
		LivingEntity target = target(boss, 5, 0);
		target.setHealth(2);
		check(helper, FixedDamage.deal(target, 2, boss, "dragon_breath") && target.isDeadOrDying() && target.getLastHurtByMob() == boss,
				"killed by the boss");
		endRaid(helper);
		helper.succeed();
	}

	/** 기절에 걸리지 않고 물에 약한 보스. water = 물 피해 배율 */
	private static BossDefinition stunImmune(double water) {
		JsonObject json = twoPhases();
		json.addProperty("immune_stun", true);
		json.addProperty("water_taken", water);
		return BossDefinition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
	}

	/** 기절 면역: 덫과 시간정지도 공격을 끊지 못하고, 정해진 약점(추락)만 쓰러뜨린다 */
	@GameTest
	public void stunImmuneBossStillTopples(GameTestHelper helper) {
		ServerPlayer boss = plainBoss(helper, fightRaid(helper, 1));
		RaidTestAccess.define(stunImmune(1.5));
		tickRaid(helper, 1);
		double speed = boss.getAttributeValue(Attributes.MOVEMENT_SPEED);
		BossGuard.stun(boss, 40);
		check(helper, !BossGuard.stunned(boss) && !BossGuard.trap(boss), "neither stuns nor traps work");
		BossGuard.inTimeZone(boss, true);
		tickRaid(helper, 1);
		check(helper, Math.abs(boss.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed * 0.6) < 1e-4, "a time stop slows by 40%");
		castAt(boss, new int[1]);
		BossGuard.inTimeZone(boss, true);
		check(helper, !BossGuard.stunned(boss) && Telegraphs.casting(boss), "and does not break the attack");
		BossGuard.topple(boss, 80);
		check(helper, BossGuard.stunned(boss) && !Telegraphs.casting(boss), "toppling ignores the immunity");
		tickRaid(helper, 81);
		check(helper, !BossGuard.stunned(boss), "for four seconds");
		endRaid(helper);
		helper.succeed();
	}

	/** 물 피해: 익사와 던진 삼지창. 삼지창을 물려받은 케라우노스의 번개는 물이 아니다 */
	@GameTest
	public void waterHurtsMore(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1);
		ServerPlayer boss = plainBoss(helper, players);
		ServerPlayer hunter = players.get(1);
		var trident = new ThrownTrident(boss.level(), hunter, new ItemStack(Items.TRIDENT));
		var bolt = new KeraunosBolt(boss.level(), hunter, new ItemStack(Items.TRIDENT));
		bolt.setPos(trident.position());
		float[][] taken = new float[2][];
		for (int i = 0; i < 2; i++) {
			RaidTestAccess.define(stunImmune(i == 0 ? 1.5 : 1));
			taken[i] = new float[] {BossGuard.modify(boss, boss.damageSources().drown(), 10),
					BossGuard.modify(boss, boss.damageSources().trident(trident, hunter), 10),
					BossGuard.modify(boss, boss.damageSources().trident(bolt, hunter), 10),
					BossGuard.modify(boss, boss.damageSources().generic(), 10)};
		}
		float[] expected = {1.5F, 1.5F, 1, 1};
		for (int i = 0; i < 4; i++) {
			check(helper, Math.abs(taken[0][i] - taken[1][i] * expected[i]) < 0.01F, "source " + i + ": " + taken[0][i] + " vs " + taken[1][i]);
		}
		endRaid(helper);
		helper.succeed();
	}

	private static final Identifier DRAGON = com.mayhem.Mayhem.id("ender_dragon");

	/** 봉인을 풀고 +z를 보며 가만히 선 드래곤 */
	static ServerPlayer dragon(GameTestHelper helper, int hunters) {
		return ready(fightRaid(helper, hunters, DRAGON).getFirst());
	}

	/** 남은 동작을 지우고 +z를 보게 한다 */
	static ServerPlayer ready(ServerPlayer boss) {
		com.mayhem.raid.boss.FlightTestAccess.tail(false);
		com.mayhem.raid.boss.FlightTestAccess.clearPillars();
		vulnerable(boss);
		BossBody.act(boss, "ready", 0);
		boss.removeAttached(BossBody.ACTION);
		boss.setYRot(0);
		boss.setYHeadRot(0);
		boss.setYBodyRot(0);
		return boss;
	}

	/** 체력을 2페이즈로 내리고 전환 장면을 건너뛴다 */
	static void secondPhase(GameTestHelper helper, ServerPlayer boss) {
		boss.setHealth(boss.getMaxHealth() * 0.49F);
		tickRaid(helper, 1);
		RaidTestAccess.skipCutscene(boss);
		check(helper, BossBody.stage(boss) == 1, "second phase");
		ready(boss);
	}

	@GameTest
	public void dragonHasItsOwnBody(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 3, DRAGON);
		ServerPlayer boss = ready(players.getFirst());
		check(helper, Math.abs(boss.getMaxHealth() - 8190) < 1, "90% of the table, got " + boss.getMaxHealth());
		tickRaid(helper, 1);
		int tokens = AugmentService.data(players.get(1)).tokens();
		double speed = boss.getAttributeValue(Attributes.MOVEMENT_SPEED);
		boss.setHealth(4000);
		tickRaid(helper, 1);
		check(helper, BossBody.stage(boss) == 1 && AugmentService.data(players.get(1)).tokens() == tokens + 2, "one phase, two tokens");
		RaidTestAccess.skipCutscene(boss);
		ready(boss);
		tickRaid(helper, 1);
		check(helper, Math.abs(boss.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed * 1.15) < 1e-4, "faster");
		boss.setHealth(1000);
		tickRaid(helper, 1);
		check(helper, BossBody.stage(boss) == 1, "no third phase");
		endRaid(helper);
		helper.succeed();
	}

	private static BossRig.Part partAt(ServerPlayer boss, double x, double y) {
		Vec3 from = boss.position().add(x, y, 9);
		BossParts.Hit hit = BossParts.clip(boss, from, from.add(0, 0, -5.5), 0);
		return hit == null ? null : hit.part();
	}

	/** 머리는 손이 닿는 높이에 있고 2페이즈에는 좌우로 둘이다 */
	@GameTest
	public void dragonHeadIsInReach(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		check(helper, partAt(boss, 0, 4.2) == BossRig.Part.HEAD, "one head in front, got " + partAt(boss, 0, 4.2));
		Vec3 eye = boss.position().add(0, 1.62, 7.5);
		BossParts.Hit up = BossParts.clip(boss, eye, eye.add(0, 3, 0), 0);
		check(helper, up != null && up.part() == BossRig.Part.HEAD, "a sword reaches it from the ground");
		check(helper, partAt(boss, 2.2, 4.2) != BossRig.Part.HEAD, "only one");
		secondPhase(helper, boss);
		check(helper, partAt(boss, 2.2, 4.2) == BossRig.Part.HEAD && partAt(boss, -2.2, 4.2) == BossRig.Part.HEAD, "two heads");
		check(helper, partAt(boss, 0, 4.2) != BossRig.Part.HEAD, "with a gap");
		endRaid(helper);
		helper.succeed();
	}

	@GameTest(maxTicks = 400)
	public void endIsleLayoutIsValid(GameTestHelper helper) {
		var def = ArenaDefinition.get(helper.getLevel().getServer(), com.mayhem.Mayhem.id("end_isle")).orElseThrow();
		check(helper, def.radius() == 60 && def.pillars().size() == 12 && def.chests().size() == 8 && def.camps().size() == 4, "radius 60, 12 pillars, 8 chests, 4 camps");
		for (var a : def.pillars()) {
			for (var b : def.pillars()) {
				// 지름 5칸 기둥 사이의 빈 폭
				check(helper, a.equals(b) || Math.sqrt(a.distSqr(b)) - 5 >= 9, "room between pillars " + a + " and " + b);
			}
		}
		RaidGameTests.layoutIsValid(helper, com.mayhem.Mayhem.id("end_isle"), 113);
	}

	/** 기본 공격을 누른 채 +z를 조준하고 있는 동안 표적이 잃은 체력 */
	private static float[] attack(GameTestHelper helper, ServerPlayer boss, int ticks, LivingEntity... targets) {
		float[] lost = new float[targets.length];
		for (int i = 0; i < ticks; i++) {
			aimAt(boss, 0, 6, true);
			float[] now = lost(helper, 1, targets);
			for (int j = 0; j < now.length; j++) {
				lost[j] += now[j];
			}
		}
		aimAt(boss, 0, 6, false);
		return lost;
	}

	/** 두 번 할퀴고 숨을 머금기 시작할 때까지(1페이즈) */
	private static final int UNTIL_BREATH = 49;

	@GameTest
	public void clawClawBreath(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		LivingEntity target = target(boss, 0, 6);
		LivingEntity under = target(boss, 0, -4);
		LivingEntity far = target(boss, 0, 11.5);
		Vec3 stood = boss.position();
		check(helper, attack(helper, boss, 14, target)[0] == 0, "time to dodge the claw");
		check(helper, attack(helper, boss, 1, target)[0] == 8, "first claw");
		check(helper, attack(helper, boss, 24, target)[0] == 8, "second claw");
		// 49 tick에 뒤로 떠오르며 숨 머금기 시작, 69부터 여섯 번
		check(helper, attack(helper, boss, 29, target)[0] == 0, "inhaling");
		double back = stood.z - boss.getZ();
		check(helper, back > 6.5 && back < 9 && Math.abs(boss.getX() - stood.x) < 0.1, "glides back while inhaling, " + back);
		float[] breath = attack(helper, boss, 52, target, under, far);
		check(helper, Math.abs(breath[0] - 24) < 0.01, "six breath hits where the claws reached, got " + breath[0]);
		check(helper, breath[1] == 0 && breath[2] == 0, "from where it stood to 10 blocks ahead, got " + breath[1] + " and " + breath[2]);
		check(helper, BreathPatches.count() == 0, "no patch while it still breathes");
		tickRaid(helper, 9);
		check(helper, BreathPatches.count() == 1, "leaves a patch when the breath ends");
		check(helper, BossInput.basicCooldown() > 50, "a long pause after the breath, " + BossInput.basicCooldown());
		endRaid(helper);
		helper.succeed();
	}

	/** 두 머리가 비스듬히 가운데를 보고 뿜어 앞쪽 가운데가 겹친다. 겹친 곳에서도 한 번씩만 맞는다 */
	@GameTest
	public void twoHeadsCrossInFront(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		Telegraph left = EnderDragon.breathCone(boss.position(), 0, 1, -1);
		Telegraph right = EnderDragon.breathCone(boss.position(), 0, 1, 1);
		Vec3 middle = left.at().add(right.at()).scale(0.5);
		check(helper, Math.abs(middle.x - boss.getX()) < 0.2 && left.at().x - right.at().x > 1, "a mouth on each side, " + left.at() + " and " + right.at());
		for (double ahead : new double[] {4, 8, 12}) {
			Vec3 front = middle.add(0, 0, ahead);
			check(helper, left.contains(front) && right.contains(front), "both cover the middle at " + ahead);
		}
		check(helper, left.length() == 13 && EnderDragon.breathCone(boss.position(), 0, 0, 0).length() == 10, "10 and 13 blocks");
		for (int angle : new int[] {-28, 28}) {
			Vec3 side = middle.add(Vec3.directionFromRotation(0, angle).scale(11));
			check(helper, left.contains(side) ^ right.contains(side), "only one head covers " + angle);
		}
		secondPhase(helper, boss);
		LivingEntity target = target(boss, 0, 6);
		// 할퀴기 1·21, 숨 머금기 41~53, 브레스 113까지
		float[] lost = attack(helper, boss, 113, target);
		check(helper, Math.abs(lost[0] - 40) < 0.01, "two claws and six hits, " + lost[0]);
		check(helper, BreathPatches.count() == 2, "a patch for each head");
		endRaid(helper);
		helper.succeed();
	}

	/** 뒤가 막혀 있으면 그 앞까지만 물러난다 */
	@GameTest
	public void glideStopsAtWalls(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		Vec3 stood = boss.position();
		attack(helper, boss, UNTIL_BREATH - 1);
		var wall = planks(boss, -4, 4, 0, 5, -6, -6);
		attack(helper, boss, 21);
		double back = stood.z - boss.getZ();
		check(helper, back > 2 && back < 5, "in front of the wall, " + back);
		check(helper, wall.stream().noneMatch(pos -> boss.level().getBlockState(pos).isAir()), "the wall stands");
		endRaid(helper);
		helper.succeed();
	}

	/** 10~20초마다 저절로 꼬리를 휘둘러 뒤쪽 100도를 친다 */
	@GameTest
	public void tailSwipesBehindByItself(GameTestHelper helper) {
		ServerPlayer boss = longFight(helper, 1).getFirst();
		com.mayhem.raid.boss.FlightTestAccess.tail(true);
		boss.setYRot(0);
		LivingEntity behind = target(boss, 0, -9);
		LivingEntity corner = target(boss, 6, -7);
		LivingEntity beside = target(boss, 9, -3);
		LivingEntity front = target(boss, 0, 6);
		int since = 0;
		for (int round = 0; round < 2; round++) {
			int waited = 0;
			while (RaidTestAccess.telegraphs().isEmpty() && waited <= 401) {
				check(helper, lost(helper, 1, behind)[0] == 0, "nothing before the warning");
				waited++;
			}
			check(helper, since + waited >= 200 && since + waited <= 401, "every 10 to 20 seconds, " + (since + waited));
			Telegraph shape = RaidTestAccess.telegraphs().getFirst();
			check(helper, shape.shape() == Telegraph.Shape.CONE && shape.width() == 100 && Math.abs(net.minecraft.util.Mth.wrapDegrees(shape.yaw() - 180)) < 0.1F,
					"100 degrees behind, " + shape);
			check(helper, shape.ticks() == 15, "20% faster than 18 ticks, " + shape.ticks());
			float[] lost = lost(helper, shape.ticks(), behind, corner, beside, front);
			check(helper, lost[0] == 9 && lost[1] == 9 && lost[2] == 0 && lost[3] == 0, "only behind, " + java.util.Arrays.toString(lost));
			since = shape.ticks();
		}
		com.mayhem.raid.boss.FlightTestAccess.tail(false);
		endRaid(helper);
		helper.succeed();
	}

	/** 꼬리를 휘두르는 동안에도 몸을 돌리고 다른 공격과 스킬을 쓴다. 꼬리는 예고한 쪽을 그대로 친다 */
	@GameTest
	public void tailLeavesTheBodyFree(GameTestHelper helper) {
		ServerPlayer boss = longFight(helper, 1).getFirst();
		com.mayhem.raid.boss.FlightTestAccess.tail(true);
		boss.setYRot(0);
		for (int i = 0; i < 402 && RaidTestAccess.telegraphs().isEmpty(); i++) {
			tickRaid(helper, 1);
		}
		com.mayhem.raid.boss.FlightTestAccess.tail(false);
		LivingEntity behind = target(boss, 0, -9);
		LivingEntity front = target(boss, 0, 6);
		var action = boss.getAttached(BossBody.ACTION);
		check(helper, action == null || !action.holdsFacing(boss.level().getGameTime()), "free to turn");
		boss.setYRot(90);
		float[] lost = attack(helper, boss, 1, behind, front);
		press(boss, 0, 0, 5);
		check(helper, RaidTestAccess.telegraphs().size() == 2 && BossInput.cooldown(0) == 0, "claws meanwhile, one attack at a time");
		lost = lost(helper, 14, behind, front);
		check(helper, lost[0] == 9 && lost[1] == 8, "both land, " + lost[0] + " and " + lost[1]);
		endRaid(helper);
		helper.succeed();
	}

	/** 페이즈가 바뀔 때의 이펙트는 파성거인의 비취색이 아니라 드래곤의 것이다 */
	@GameTest
	public void phaseShiftHasItsOwnColour(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		secondPhase(helper, boss);
		check(helper, shown(boss, "boss_phase_void").size() == 1 && shown(boss, "boss_phase").isEmpty(), "violet, not jade");
		endRaid(helper);
		helper.succeed();
	}

	/** 브레스를 끝까지 막은 벽은 닿은 칸만 무너진다. 그때까지 뒤는 안전하다 */
	@GameTest
	public void breathStopsAtWalls(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		attack(helper, boss, UNTIL_BREATH);
		var wall = planks(boss, -4, 4, 0, 1, 3, 3);
		LivingEntity behind = target(boss, 0, 6);
		Telegraph cone = EnderDragon.breathCone(boss.position(), 0, 0, 0);
		check(helper, attack(helper, boss, 68, behind)[0] == 0, "the wall takes the breath");
		check(helper, wall.stream().noneMatch(pos -> boss.level().getBlockState(pos).isAir()), "it stands until the last hit");
		check(helper, attack(helper, boss, 4, behind)[0] == 0, "safe to the end");
		cone = EnderDragon.breathCone(boss.position(), 0, 0, 0);
		int broken = 0;
		for (BlockPos pos : wall) {
			boolean burnt = cone.contains(Vec3.atBottomCenterOf(pos));
			broken += burnt ? 1 : 0;
			check(helper, boss.level().getBlockState(pos).isAir() == burnt, (burnt ? "burnt away " : "out of reach ") + pos);
		}
		check(helper, broken >= 6 && broken < wall.size(), "only where it breathed, " + broken);
		check(helper, boss.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(boss.blockPosition()).inflate(20)).isEmpty(), "drops nothing");
		endRaid(helper);
		helper.succeed();
	}

	/** 한 번이라도 덜 맞은 블록은 남는다 */
	@GameTest
	public void partOfABreathLeavesBlocks(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		attack(helper, boss, UNTIL_BREATH + 25);
		var wall = planks(boss, -1, 1, 0, 1, 12, 12);
		attack(helper, boss, 60);
		check(helper, wall.stream().noneMatch(pos -> boss.level().getBlockState(pos).isAir()), "five hits are not enough");
		endRaid(helper);
		helper.succeed();
	}

	/** 두 갈래가 겹친 곳은 두 배로 닳아 절반 만에 무너진다 */
	@GameTest
	public void crossedBreathsBreakBlocksSooner(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		secondPhase(helper, boss);
		attack(helper, boss, 45);
		var wall = planks(boss, -7, 7, 0, 1, 11, 11);
		attack(helper, boss, 9);
		Telegraph left = EnderDragon.breathCone(boss.position(), 0, 1, -1);
		Telegraph right = EnderDragon.breathCone(boss.position(), 0, 1, 1);
		// 53부터 10 tick마다 닿는다: 세 번째는 73, 여섯 번째는 103
		attack(helper, boss, 16);
		check(helper, wall.stream().noneMatch(pos -> boss.level().getBlockState(pos).isAir()), "two hits each are not enough");
		int[] seen = new int[3];
		for (int until : new int[] {75, 106}) {
			attack(helper, boss, until == 75 ? 5 : 31);
			for (BlockPos pos : wall) {
				Vec3 at = Vec3.atBottomCenterOf(pos);
				int heads = (left.contains(at) ? 1 : 0) + (right.contains(at) ? 1 : 0);
				seen[heads]++;
				boolean gone = heads == 2 || heads == 1 && until == 106;
				check(helper, boss.level().getBlockState(pos).isAir() == gone, heads + " heads at " + until + ", " + pos.subtract(boss.blockPosition()));
			}
		}
		check(helper, seen[0] > 0 && seen[1] > 0 && seen[2] > 0, "all three kinds, " + java.util.Arrays.toString(seen));
		endRaid(helper);
		helper.succeed();
	}

	/** 머리가 기둥 너머로 나가도 그 뒤로 새지 않는다. 머리 밑에 쌓은 낮은 블록은 막지 못한다 */
	@GameTest
	public void neckBehindAPillarCannotBreathe(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		Vec3 ahead = boss.position().add(0, 0, 14);
		Telegraph cone = EnderDragon.breathCone(boss.position(), 0, 0, 0);
		check(helper, cone.contains(ahead) && cone.reaches(boss.level(), ahead), "open");
		planks(boss, -1, 1, 0, 1, 5, 8);
		check(helper, cone.reaches(boss.level(), ahead), "low blocks under the head do not plug the mouth");
		planks(boss, -1, 1, 2, 7, 5, 6);
		check(helper, !cone.reaches(boss.level(), ahead), "a pillar across the neck does");
		endRaid(helper);
		helper.succeed();
	}

	/** 판정이 시작하는 자리는 화면에서 불을 뿜는 입의 자리다 */
	@GameTest
	public void breathStartsAtTheMouth(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		for (int stage = 0; stage < 2; stage++) {
			if (stage == 1) {
				secondPhase(helper, boss);
			}
			BossBody.act(boss, EnderDragon.BREATH, 0, 0, 0.5F);
			tickRaid(helper, 1);
			var action = boss.getAttached(BossBody.ACTION);
			boss.setAttached(BossBody.ACTION, new com.mayhem.raid.BossAction(action.name(), 30, action.rest(), action.start() - 10, action.walk()));
			for (int side : stage == 0 ? new int[] {0} : new int[] {-1, 1}) {
				Vec3 from = EnderDragon.breathCone(boss.position(), 0, stage, side).at();
				double off = BossParts.mouths(boss).stream().mapToDouble(m -> m.subtract(from).horizontalDistance()).min().orElse(99);
				check(helper, off < 1, "phase " + (stage + 1) + " side " + side + " is " + off + " from a mouth");
			}
		}
		endRaid(helper);
		helper.succeed();
	}

	/** 머리를 겨눈 근접 공격 10이 들어가는 양 */
	private static float headTaken(ServerPlayer boss, ServerPlayer hunter) {
		for (double y = 1; y < 10; y += 0.2) {
			Vec3 eye = boss.position().add(0, y, 10);
			BossParts.Hit hit = BossParts.clip(boss, eye, eye.add(0, 0, -12), 0);
			if (hit != null && hit.part() == BossRig.Part.HEAD) {
				hunter.snapTo(eye.x, eye.y - hunter.getEyeHeight(), eye.z, 180, 0);
				hunter.setYHeadRot(180);
				hunter.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
				return BossGuard.modify(boss, hunter.damageSources().playerAttack(hunter), 10);
			}
		}
		return 0;
	}

	@GameTest
	public void inhalingHeadTakesDouble(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1, DRAGON);
		ServerPlayer boss = ready(players.getFirst());
		ServerPlayer hunter = players.get(1);
		check(helper, headTaken(boss, hunter) == 15, "usually 1.5, got " + headTaken(boss, hunter));
		attack(helper, boss, UNTIL_BREATH + 10);
		check(helper, headTaken(boss, hunter) == 20, "2 while inhaling, got " + headTaken(boss, hunter));
		tickRaid(helper, 11);
		check(helper, headTaken(boss, hunter) == 15, "1.5 again once it breathes, got " + headTaken(boss, hunter));
		endRaid(helper);
		helper.succeed();
	}

	/** 머금는 동안은 제자리, 뿜는 동안은 절반 속도. 브레스는 몸을 따라가고 방향은 그대로다 */
	@GameTest
	public void breathMovesAtHalfSpeed(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		tickRaid(helper, 1);
		double speed = boss.getAttributeValue(Attributes.MOVEMENT_SPEED);
		attack(helper, boss, UNTIL_BREATH + 5);
		check(helper, boss.getAttributeValue(Attributes.MOVEMENT_SPEED) < 1e-6, "rooted while inhaling");
		LivingEntity first = target(boss, 0, 6);
		LivingEntity later = target(boss, 7, 6);
		float[] hit = lost(helper, 17, first, later);
		check(helper, hit[0] == 4 && hit[1] == 0, "the first hit, " + hit[0] + " and " + hit[1]);
		check(helper, Math.abs(boss.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed / 2) < 1e-4, "half speed");
		boss.setPos(boss.getX() + 7, boss.getY(), boss.getZ());
		boss.setYRot(90);
		hit = lost(helper, 20, first, later);
		check(helper, hit[0] == 0 && hit[1] == 8, "the rest from the new place, the same way, " + hit[0] + " and " + hit[1]);
		endRaid(helper);
		helper.succeed();
	}

	/** 3초 쉬면 다시 첫 할퀴기부터 */
	@GameTest
	public void idleClawStartsOver(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		attack(helper, boss, 26);
		tickRaid(helper, 62);
		LivingEntity target = target(boss, 0, 6);
		check(helper, attack(helper, boss, 15, target)[0] == 8, "a claw, not the breath");
		endRaid(helper);
		helper.succeed();
	}

	/** 할퀴기를 막은 방패는 내려가지만 브레스는 나눠 맞으므로 그대로 막고 있을 수 있다 */
	@GameTest
	public void breathDoesNotDisableShields(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1, DRAGON);
		ServerPlayer boss = ready(players.getFirst());
		ServerPlayer hunter = players.get(1);
		vulnerable(hunter);
		hunter.getInventory().clearContent();
		hunter.snapTo(boss.getX(), boss.getY(), boss.getZ() + 6, 180, 0);
		hunter.setYHeadRot(180);
		hunter.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHIELD));
		hunter.getAttribute(ModAttributes.SHIELD_TRAINING).setBaseValue(1);
		hunter.startUsingItem(InteractionHand.MAIN_HAND);
		EnderDragon.burn(boss, hunter);
		float blocked = hunter.getMaxHealth() - hunter.getHealth();
		check(helper, hunter.isUsingItem() && !hunter.getCooldowns().isOnCooldown(hunter.getMainHandItem()), "the shield stays up");
		EnderDragon.strike(boss, hunter, "dragon_claw", 8);
		check(helper, hunter.getCooldowns().isOnCooldown(hunter.getMainHandItem()), "a claw knocks it down");
		hunter.setHealth(hunter.getMaxHealth());
		EnderDragon.burn(boss, hunter);
		float open = hunter.getMaxHealth() - hunter.getHealth();
		check(helper, blocked > 0 && Math.abs(blocked * 2 - open) < 0.01F, "blocked half: " + blocked + " of " + open);
		endRaid(helper);
		helper.succeed();
	}

	/** 할퀴기는 놓은 블록을 부수지 않고, 블록에 막히지도 않는다 */
	@GameTest
	public void clawsLeavePlacedBlocks(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		var wall = planks(boss, -4, 4, 0, 1, 3, 3);
		LivingEntity behind = target(boss, 0, 6);
		check(helper, attack(helper, boss, 15, behind)[0] == 8, "reaches over the wall");
		check(helper, wall.size() == 18 && wall.stream().noneMatch(pos -> boss.level().getBlockState(pos).isAir()), "the wall stands");
		endRaid(helper);
		helper.succeed();
	}

	/** 보스 앞 +z 12칸에서 보스 쪽으로 날아오는 토벌자의 화살 */
	private static Arrow arrowAt(ServerPlayer boss, ServerPlayer hunter) {
		Arrow arrow = new Arrow(boss.level(), hunter, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
		arrow.setPos(boss.getX(), boss.getY() + 3, boss.getZ() + 12);
		arrow.setDeltaMovement(0, 0, -2);
		boss.level().addFreshEntity(arrow);
		return arrow;
	}

	@GameTest
	public void wingbeatReflectsForHalfASecond(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1, DRAGON);
		ServerPlayer boss = ready(players.getFirst());
		ServerPlayer hunter = players.get(1);
		secondPhase(helper, boss);
		press(boss, 0, 0, 5);
		tickRaid(helper, 10);
		Arrow early = arrowAt(boss, hunter);
		tickRaid(helper, 1);
		check(helper, early.getDeltaMovement().z < 0, "not while the warning fills");
		early.discard();
		tickRaid(helper, 24);
		Arrow turned = arrowAt(boss, hunter);
		tickRaid(helper, 1);
		check(helper, turned.getDeltaMovement().z > 0 && turned.getOwner() == boss && turned.entityTags().contains(EnderDragon.REFLECTED), "sent back");
		var trident = new ThrownTrident(boss.level(), hunter, new ItemStack(Items.TRIDENT));
		trident.setPos(turned.position());
		trident.setDeltaMovement(0, 0, -2);
		boss.level().addFreshEntity(trident);
		tickRaid(helper, 1);
		check(helper, trident.getDeltaMovement().z > 0 && trident.getOwner() == hunter, "a trident still belongs to its thrower");
		tickRaid(helper, 11);
		Arrow late = arrowAt(boss, hunter);
		tickRaid(helper, 1);
		check(helper, late.getDeltaMovement().z < 0, "only for half a second");
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void firstPhaseDoesNotReflect(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1, DRAGON);
		ServerPlayer boss = ready(players.getFirst());
		press(boss, 0, 0, 5);
		tickRaid(helper, 27);
		Arrow arrow = arrowAt(boss, players.get(1));
		tickRaid(helper, 1);
		check(helper, arrow.getDeltaMovement().z < 0 && arrow.getOwner() == players.get(1), "flies on");
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void wingbeatRanges(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		LivingEntity near = target(boss, 0, 11);
		LivingEntity far = target(boss, 0, 13);
		press(boss, 0, 0, 5);
		check(helper, lost(helper, 25, near)[0] == 0, "time to get away");
		float[] lost = lost(helper, 2, near, far);
		check(helper, lost[0] == 10 && lost[1] == 0, "12 blocks, " + lost[0] + " and " + lost[1]);
		near.discard();
		far.discard();
		secondPhase(helper, boss);
		LivingEntity inner = target(boss, 0, 12);
		LivingEntity wind = target(boss, 0, 15);
		LivingEntity outside = target(boss, 0, 23);
		press(boss, 0, 0, 5);
		check(helper, lost(helper, 33, inner)[0] == 0, "longer to get away from the wider one");
		lost = lost(helper, 2, inner, wind, outside);
		check(helper, lost[0] == 10 && lost[1] == 5 && lost[2] == 0, "13 and 22 blocks, " + lost[0] + ", " + lost[1] + ", " + lost[2]);
		endRaid(helper);
		helper.succeed();
	}

	/** 바깥으로 띄워 날리고, 놓은 블록은 그대로 둔다 */
	@GameTest
	public void wingbeatPushesButLeavesBlocks(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		var wall = planks(boss, -3, 3, 0, 1, 5, 5);
		LivingEntity target = target(boss, 0, 8);
		target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
		press(boss, 0, 0, 5);
		tickRaid(helper, 26);
		Vec3 motion = target.getDeltaMovement();
		check(helper, Math.abs(motion.z - 1.4) < 0.01 && Math.abs(motion.y - 0.7) < 0.01, "blown away, " + motion);
		check(helper, wall.size() == 14 && wall.stream().noneMatch(pos -> boss.level().getBlockState(pos).isAir()), "the wall stands");
		endRaid(helper);
		helper.succeed();
	}

	/** 튕겨 낸 투사체의 피해는 절반 */
	@GameTest
	public void reflectedArrowHurtsHalf(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1, DRAGON);
		ServerPlayer boss = ready(players.getFirst());
		// 활에는 늘 치명타 확률이 붙어 있으므로 확률이 아니라 배율을 없앤다
		boss.getAttribute(ModAttributes.CRIT_DAMAGE).setBaseValue(1);
		Arrow arrow = arrowAt(boss, players.get(1));
		arrow.setOwner(boss);
		LivingEntity target = target(boss, 0, 14);
		float whole = DamageHooks.modify(target, boss.damageSources().arrow(arrow, boss), 10);
		arrow.addTag(EnderDragon.REFLECTED);
		float half = DamageHooks.modify(target, boss.damageSources().arrow(arrow, boss), 10);
		check(helper, whole > 0 && Math.abs(half * 2 - whole) < 0.01F, "half of " + whole + ", got " + half);
		endRaid(helper);
		helper.succeed();
	}

	/** 맵 가운데에서 (x, z)칸 떨어진 바닥에 선다 */
	private static void standAt(ServerPlayer boss, int x, int z) {
		var server = boss.level().getServer();
		BlockPos middle = ArenaDefinition.get(server, com.mayhem.Mayhem.id("end_isle")).orElseThrow().boss();
		boss.setPos(Vec3.atBottomCenterOf(Arena.origin(RaidState.get(server).slot()).offset(middle).offset(x, 0, z)));
	}

	/** 바깥쪽 기둥의 10칸 앞에 서서 기둥 너머로 28칸 */
	@GameTest
	public void rushPassesThroughPillars(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		standAt(boss, 15, -45);
		Vec3 from = boss.position();
		BlockPos pillar = BlockPos.containing(from.add(0, 3, 10));
		check(helper, Arena.isProtected(boss.level(), pillar), "a pillar in the way");
		LivingEntity behind = target(boss, 0, 18);
		press(boss, 1, 0, 20);
		check(helper, lost(helper, 23, behind)[0] == 0 && !BossBody.phasing(boss), "time to dodge");
		tickRaid(helper, 3);
		check(helper, BossBody.phasing(boss), "passes through while it rushes");
		check(helper, lost(helper, 20, behind)[0] == 12, "hits behind the pillar");
		check(helper, Math.abs(boss.position().distanceTo(from) - 28) < 0.1, "went all the way, " + boss.position().distanceTo(from));
		check(helper, Arena.isProtected(boss.level(), pillar) && !boss.level().getBlockState(pillar).isAir(), "the pillar still stands");
		check(helper, !BossBody.phasing(boss), "solid again");
		endRaid(helper);
		helper.succeed();
	}

	private static void standsFree(GameTestHelper helper, ServerPlayer boss, double y) {
		check(helper, boss.getY() == y && boss.level().noCollision(boss, boss.getBoundingBox().deflate(1.0E-3))
				&& Arena.isProtected(boss.level(), BlockPos.containing(boss.position()).below()), "on the free floor, " + boss.position());
	}

	/** 기둥이나 놓은 블록 안에서 끝나면 옆 바닥에 선다 */
	@GameTest
	public void rushEndsBesideThePillar(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		standAt(boss, 11, -17);
		Vec3 end = boss.position().add(0, 0, 28);
		press(boss, 1, 0, 20);
		tickRaid(helper, 46);
		double off = boss.position().distanceTo(end);
		check(helper, off > 3 && off < 7, "next to the pillar, " + off);
		standsFree(helper, boss, end.y);
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void rushPassesPlacedBlocks(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		standAt(boss, 0, -14);
		Vec3 from = boss.position();
		var wall = planks(boss, -5, 5, 0, 1, 6, 6);
		wall.addAll(planks(boss, -2, 2, 0, 1, 27, 29));
		press(boss, 1, 0, 20);
		tickRaid(helper, 46);
		double off = boss.position().distanceTo(from.add(0, 0, 28));
		check(helper, off > 2 && off < 6, "through the first wall and beside the second, " + off);
		standsFree(helper, boss, from.y);
		check(helper, wall.size() == 52 && wall.stream().noneMatch(pos -> boss.level().getBlockState(pos).isAir()), "both walls stand");
		endRaid(helper);
		helper.succeed();
	}

	/** 2페이즈: 28칸 15, 5초 안에 한 번 더 17칸 9, 그 뒤에는 쿨타임 */
	@GameTest
	public void secondRushIsShorter(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		secondPhase(helper, boss);
		standAt(boss, 0, -14);
		Vec3 from = boss.position();
		LivingEntity first = target(boss, 0, 10);
		press(boss, 1, 0, 20);
		check(helper, lost(helper, 34, first)[0] == 15, "15 the first time");
		check(helper, Math.abs(boss.position().distanceTo(from) - 28) < 0.1, "28 blocks, " + boss.position().distanceTo(from));
		first.discard();
		from = boss.position();
		LivingEntity second = target(boss, 0, -8);
		LivingEntity beyond = target(boss, 0, -18);
		check(helper, BossInput.cooldown(1) == 0, "again within five seconds");
		press(boss, 1, 0, -20);
		float[] lost = lost(helper, 29, second, beyond);
		check(helper, lost[0] == 9 && lost[1] == 0, "9 the second time, " + lost[0] + " and " + lost[1]);
		check(helper, Math.abs(boss.position().distanceTo(from) - 17) < 0.1, "17 blocks, " + boss.position().distanceTo(from));
		check(helper, BossInput.cooldown(1) > 0, "not a third time");
		endRaid(helper);
		helper.succeed();
	}

	/** 맞으면 길 옆으로 밀려난다. 한가운데 있어도 */
	@GameTest
	public void rushPushesSideways(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		standAt(boss, 0, -14);
		LivingEntity right = target(boss, 2, 10);
		LivingEntity left = target(boss, -2, 12);
		LivingEntity middle = target(boss, 0, 14);
		for (LivingEntity each : List.of(right, left, middle)) {
			each.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
		}
		press(boss, 1, 0, 20);
		tickRaid(helper, 46);
		check(helper, right.getDeltaMovement().x > 1.5 && left.getDeltaMovement().x < -1.5 && Math.abs(middle.getDeltaMovement().x) > 1.5
				&& Math.abs(right.getDeltaMovement().z) < 0.1, "pushed aside, " + right.getDeltaMovement() + ", " + left.getDeltaMovement() + ", " + middle.getDeltaMovement());
		endRaid(helper);
		helper.succeed();
	}

	/** 결전 시간이 넉넉한 판(시험용은 10초 뒤 붕괴한다) */
	private static List<ServerPlayer> longFight(GameTestHelper helper, int hunters) {
		List<ServerPlayer> players = fightRaid(helper, hunters, DRAGON);
		RaidState state = RaidState.get(helper.getLevel().getServer());
		RaidSettings fast = state.settings();
		state.setSettings(new RaidSettings(fast.pickSeconds(), fast.sealSeconds(), 900, fast.collapseSeconds(), fast.lives(),
				fast.respawnSeconds(), fast.startTokens(), fast.startFragments(), fast.healthPercent(), fast.damagePercent()));
		ready(players.getFirst());
		return players;
	}

	/** 수정을 떨어뜨리고 바닥에 박힐 때까지 */
	private static List<DragonCrystal> drop(GameTestHelper helper, ServerPlayer boss, double x, double z) {
		EndCrystals.drop(boss, boss.position().add(x, 0, z), BossBody.stage(boss));
		tickRaid(helper, 24);
		return EndCrystals.alive();
	}

	private static boolean hit(DragonCrystal crystal, ServerPlayer hunter) {
		return crystal.hurtServer(hunter.level(), hunter.damageSources().playerAttack(hunter), 1);
	}

	/** 한 사람이 10 tick마다 한 대씩 다섯 대 */
	private static void breakCrystals(GameTestHelper helper, ServerPlayer hunter, DragonCrystal... crystals) {
		for (int i = 1; i <= 5; i++) {
			for (DragonCrystal crystal : crystals) {
				check(helper, crystal.isAlive() && hit(crystal, hunter), "stands until the fifth hit, hit " + i);
			}
			if (i < 5) {
				tickRaid(helper, 10);
			}
		}
		for (DragonCrystal crystal : crystals) {
			check(helper, crystal.isRemoved(), "five hits break it");
		}
	}

	@GameTest
	public void crystalsStayUntilBroken(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		ServerPlayer hunter = players.get(1);
		LivingEntity under = target(boss, 5, 15);
		boss.setHealth(2500);
		press(boss, 2, 0, 15);
		check(helper, lost(helper, 25, under)[0] == 10, "falls on whoever stays");
		List<DragonCrystal> crystals = EndCrystals.alive();
		check(helper, crystals.size() == 2, "two crystals, got " + crystals.size());
		float health = boss.getHealth();
		tickRaid(helper, 400);
		check(helper, EndCrystals.alive().size() == 2, "still there after 20 seconds");
		// 2700 x 0.02% x 2개 x 20초
		check(helper, Math.abs(boss.getHealth() - health - 21.6) < 2, "healed " + (boss.getHealth() - health));
		health = boss.getHealth();
		breakCrystals(helper, hunter, crystals.get(0));
		check(helper, !BossGuard.stunned(boss) && health - boss.getHealth() > 20, "1% each, less what they heal meanwhile, no fall yet, " + (health - boss.getHealth()));
		breakCrystals(helper, hunter, crystals.get(1));
		check(helper, EndCrystals.alive().isEmpty() && BossGuard.stunned(boss), "falls when the last one breaks");
		tickRaid(helper, 81);
		check(helper, !BossGuard.stunned(boss), "for four seconds");
		endRaid(helper);
		helper.succeed();
	}

	/** 한 사람은 0.5초에 한 대, 소환수는 주인의 몫. 보스와 주인 없는 피해는 세지 않는다 */
	@GameTest
	public void oneHitPerPersonHalfSecond(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 2);
		ServerPlayer boss = players.getFirst();
		DragonCrystal crystal = drop(helper, boss, 0, 15).getFirst();
		for (int i = 0; i < 3; i++) {
			hit(crystal, players.get(1));
		}
		check(helper, crystal.hits() == 4, "one of three, left " + crystal.hits());
		hit(crystal, players.get(2));
		check(helper, crystal.hits() == 3, "another person counts, left " + crystal.hits());
		Wolf wolf = EntityTypes.WOLF.create(boss.level(), EntitySpawnReason.COMMAND);
		wolf.tame(players.get(1));
		crystal.hurtServer(boss.level(), boss.damageSources().mobAttack(wolf), 4);
		check(helper, crystal.hits() == 3, "the wolf hits for its owner");
		tickRaid(helper, 10);
		crystal.hurtServer(boss.level(), boss.damageSources().mobAttack(wolf), 4);
		check(helper, crystal.hits() == 2, "half a second later it counts, left " + crystal.hits());
		tickRaid(helper, 10);
		hit(crystal, boss);
		crystal.hurtServer(boss.level(), boss.damageSources().generic(), 100);
		check(helper, crystal.hits() == 2 && !Targets.canHit(boss, crystal) && Targets.canHit(players.get(1), crystal), "only the hunters");
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void healingIsCapped(GameTestHelper helper) {
		ServerPlayer boss = longFight(helper, 1).getFirst();
		EndCrystals.drop(boss, boss.position().add(0, 0, 14), 0);
		EndCrystals.drop(boss, boss.position().add(14, 0, 0), 0);
		check(helper, drop(helper, boss, 0, -14).size() == 6, "six crystals");
		boss.setHealth(2000);
		tickRaid(helper, 100);
		// 여섯이어도 셋의 몫: 2700 x 0.06% x 5초
		check(helper, Math.abs(boss.getHealth() - 2008.1) < 0.1, "0.06% a second, " + boss.getHealth());
		secondPhase(helper, boss);
		boss.setHealth(boss.getMaxHealth() * 0.4995F);
		tickRaid(helper, 60);
		check(helper, Math.abs(boss.getHealth() - boss.getMaxHealth() / 2) < 0.01, "never back over half, " + boss.getHealth());
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void seventhCrystalMovesTheOldest(GameTestHelper helper) {
		ServerPlayer boss = longFight(helper, 1).getFirst();
		List<DragonCrystal> oldest = drop(helper, boss, 0, 14);
		drop(helper, boss, 14, 0);
		drop(helper, boss, 0, -14);
		boss.setHealth(boss.getMaxHealth());
		List<DragonCrystal> now = drop(helper, boss, -14, 0);
		check(helper, now.size() == 6 && oldest.stream().allMatch(DragonCrystal::isRemoved), "the first two make room, " + now.size());
		check(helper, boss.getHealth() == boss.getMaxHealth() && !BossGuard.stunned(boss), "nobody broke them");
		endRaid(helper);
		helper.succeed();
	}

	/** 페이즈가 바뀌어도 남고, 바뀌는 동안 마지막 하나를 깨면 끝난 뒤에 추락한다 */
	@GameTest
	public void crystalsSurviveThePhase(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		drop(helper, boss, 0, 14);
		boss.setHealth(boss.getMaxHealth() * 0.49F);
		tickRaid(helper, 1);
		check(helper, BossGuard.shifting(boss) && EndCrystals.alive().size() == 2, "both still there");
		breakCrystals(helper, players.get(1), EndCrystals.alive().toArray(DragonCrystal[]::new));
		check(helper, BossGuard.shifting(boss) && !BossGuard.stunned(boss), "not during the change");
		RaidTestAccess.skipCutscene(boss);
		tickRaid(helper, 1);
		check(helper, BossGuard.stunned(boss), "right after it");
		endRaid(helper);
		helper.succeed();
	}

	/** 2페이즈: 셋이 광선으로 이어진다. 1초 뒤 켜지고, 여러 개에 닿아도 0.5초에 한 번 3 */
	@GameTest
	public void crystalBeamsHurtOnce(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		secondPhase(helper, boss);
		List<DragonCrystal> crystals = drop(helper, boss, 0, 15);
		check(helper, crystals.size() == 3, "three crystals");
		LivingEntity first = target(boss, 0, 0);
		first.setPos(crystals.get(0).position().lerp(crystals.get(1).position(), 0.5));
		LivingEntity second = target(boss, 0, 0);
		second.setPos(crystals.get(1).position().lerp(crystals.get(2).position(), 0.5));
		LivingEntity corner = target(boss, 0, 0);
		corner.setPos(crystals.get(1).position());
		float[] lost = lost(helper, 19, first, second, corner);
		check(helper, lost[0] == 0 && lost[1] == 0 && lost[2] == 0, "a second to step out");
		lost = lost(helper, 10, first, second, corner);
		check(helper, lost[0] == 3 && lost[1] == 3 && lost[2] == 3, "3 each half second, two beams or one, " + lost[0] + ", " + lost[1] + ", " + lost[2]);
		breakCrystals(helper, players.get(1), crystals.get(0));
		lost = lost(helper, 10, first, second);
		check(helper, lost[0] == 0 && lost[1] == 3, "only its own beams go out, " + lost[0] + " and " + lost[1]);
		endRaid(helper);
		helper.succeed();
	}

	/** 수정을 깨서 준 피해로도 이긴다 */
	@GameTest
	public void lastCrystalCanWin(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		secondPhase(helper, boss);
		List<DragonCrystal> crystals = drop(helper, boss, 0, 15);
		boss.setHealth(1);
		breakCrystals(helper, players.get(1), crystals.get(0));
		tickRaid(helper, 1);
		check(helper, !RaidTeams.fighting(helper.getLevel().getServer()) && EndCrystals.alive().isEmpty(), "the hunters win and the rest vanish");
		endRaid(helper);
		helper.succeed();
	}

	/** 붕괴로 바닥이 사라지면 수정도 없어진다: 추락도 피해도 회복도 없다 */
	@GameTest
	public void collapsedCrystalsDoNotTopple(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1, DRAGON);
		ServerPlayer boss = ready(players.getFirst());
		var state = RaidState.get(helper.getLevel().getServer());
		check(helper, drop(helper, boss, 0, 53).size() == 2, "two at the edge");
		boss.setHealth(2000);
		while (state.phase() == RaidPhase.FIGHT) {
			tickRaid(helper, 1);
		}
		check(helper, boss.getHealth() > 2000 && EndCrystals.alive().size() == 2, "they heal until the collapse");
		float health = boss.getHealth();
		tickRaid(helper, 90);
		check(helper, EndCrystals.alive().isEmpty() && !BossGuard.stunned(boss) && boss.getHealth() == health, "gone with the ground, nothing else, " + boss.getHealth());
		endRaid(helper);
		helper.succeed();
	}

	/** 기둥·놓은 블록·맵 밖을 가리키면 가까운 빈 바닥 */
	@GameTest
	public void crystalsLandOnTheFloor(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		var wall = planks(boss, -2, 2, 0, 1, 6, 10);
		for (Vec3 at : List.of(new Vec3(0, 0, 8), new Vec3(11, 0, 11), new Vec3(0, 0, 95))) {
			Vec3 spot = EndCrystals.spot(boss, boss.position().add(at), List.of());
			AABB body = new AABB(spot.x - 0.8, spot.y + 0.01, spot.z - 0.8, spot.x + 0.8, spot.y + 2.2, spot.z + 0.8);
			check(helper, spot.y == boss.getY() && !boss.level().getBlockCollisions(null, body).iterator().hasNext()
					&& Arena.isProtected(boss.level(), BlockPos.containing(spot).below())
					&& Math.hypot(spot.x - boss.getX(), spot.z - boss.getZ()) < BossRaid.edge(boss.level().getServer()), "on the free floor for " + at + ", " + spot);
		}
		check(helper, wall.stream().noneMatch(pos -> boss.level().getBlockState(pos).isAir()), "the blocks stay");
		endRaid(helper);
		helper.succeed();
	}

	/** 넓은 맵: 파성거인 맵의 끝(45칸)을 넘어도 그대로 있고, 60칸 밖은 공허다: 블록을 놓을 수 없고, 떨어지면 죽는다 */
	@GameTest
	public void isleReachesSixtyBlocks(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		ServerPlayer hunter = players.get(1);
		Vec3 centre = boss.position();
		Vec3 far = centre.add(0, 0, 56);
		hunter.teleportTo(far.x, far.y, far.z);
		tickRaid(helper, 2);
		check(helper, hunter.position().distanceTo(far) < 0.1 && Arena.isProtected(hunter.level(), BlockPos.containing(far).below()), "stands at 56, " + hunter.position().subtract(centre));
		check(helper, Arena.isProtected(hunter.level(), BlockPos.containing(centre.add(0, 3, 61))), "walled at 61");
		hunter.teleportTo(centre.x, centre.y, centre.z + 62);
		tickRaid(helper, 1);
		check(helper, hunter.position().distanceTo(centre) > 61, "nothing holds a hunter back, " + hunter.position().subtract(centre));
		check(helper, Arena.canPlace(hunter.level(), BlockPos.containing(centre.add(0, 0, 58))) && !Arena.canPlace(hunter.level(), BlockPos.containing(centre.add(0, 0, 63))),
				"no bridge over the void");
		vulnerable(hunter);
		int lives = RaidState.get(hunter.level().getServer()).lives(hunter.getUUID());
		hunter.teleportTo(centre.x, centre.y - 21, centre.z + 75);
		tickRaid(helper, 1);
		check(helper, hunter.isDeadOrDying() && RaidState.get(hunter.level().getServer()).lives(hunter.getUUID()) == lives - 1, "the void kills");
		endRaid(helper);
		helper.succeed();
	}

	private static boolean blocks(ServerPlayer player, Vec3 at) {
		BlockPos pos = BlockPos.containing(at);
		return !player.level().getBlockState(pos).getCollisionShape(player.level(), pos, net.minecraft.world.phys.shapes.CollisionContext.of(player)).isEmpty();
	}

	/** 준비 시간에는 토벌대를 막고, 걷는 보스는 늘 막고, 떠 있는 보스는 바깥 벽까지 공허 위를 다닌다 */
	@GameTest
	public void voidOpensWithTheFight(GameTestHelper helper) {
		List<ServerPlayer> players = RaidGameTests.sealRaid(helper, 1, DRAGON);
		ServerPlayer boss = players.getFirst();
		ServerPlayer hunter = players.get(1);
		Vec3 centre = BossRaid.centre(boss.level().getServer());
		Vec3 edge = centre.add(0, 1, 60.7);
		// 섬 밖 남동쪽, 풍경이 없는 곳
		Vec3 out = centre.add(45, -0.5, 52);
		check(helper, blocks(hunter, edge) && blocks(boss, edge), "closed while preparing");
		var pillar = EndCrystals.pillars();
		check(helper, pillar.size() == 12 && pillar.stream().allMatch(c -> c.getY() == centre.y + 11), "one crystal on every pillar, " + pillar.size());
		check(helper, !hit(pillar.getFirst(), hunter), "not to be broken yet");
		tickRaid(helper, 1);
		check(helper, !hunter.hasEffect(MobEffects.LEVITATION), "no floating yet");
		players.stream().skip(1).forEach(BossRaid::ready);
		tickRaid(helper, 1);
		check(helper, blocks(hunter, edge), "closed during the scene");
		RaidTestAccess.skipCutscene(boss);
		check(helper, !blocks(hunter, edge) && blocks(boss, edge) && !blocks(boss, out), "open to hunters, not to a walking dragon");
		ready(boss);
		secondPhase(helper, boss);
		check(helper, !blocks(boss, edge) && blocks(boss, out) && !blocks(hunter, out), "a flying dragon stands over the void");
		boss.setPos(centre.add(45, 0, 52));
		tickRaid(helper, 2);
		check(helper, boss.position().distanceTo(centre.add(45, 0, 52)) < 0.1, "and may stay there, " + boss.position().subtract(centre));
		press(boss, 1, 10, 12);
		tickRaid(helper, 45);
		double away = boss.position().subtract(centre).horizontalDistance();
		check(helper, away > 90 && away < 108 && boss.getY() == centre.y, "rushes on over the void, " + away);
		endRaid(helper);
		helper.succeed();
	}

	/** 30초마다 토벌대만 1초 떠오른다 */
	@GameTest
	public void huntersFloatEveryHalfMinute(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer hunter = players.get(1);
		RaidTestAccess.fightAgain(helper.getLevel().getServer());
		tickRaid(helper, 598);
		check(helper, !hunter.hasEffect(MobEffects.LEVITATION), "not before");
		tickRaid(helper, 3);
		var effect = hunter.getEffect(MobEffects.LEVITATION);
		check(helper, effect != null && effect.getAmplifier() == 1 && effect.getDuration() == 40, "two seconds of Levitation II, " + effect);
		check(helper, !players.getFirst().hasEffect(MobEffects.LEVITATION), "not the boss");
		endRaid(helper);
		helper.succeed();
	}

	/** 기둥의 수정은 하나만 깨도 추락하고, 가까운 셋이 회복 광선을 쏜다 */
	@GameTest
	public void onePillarCrystalTopples(GameTestHelper helper) {
		List<ServerPlayer> players = fightRaid(helper, 1, DRAGON);
		ServerPlayer boss = players.getFirst();
		vulnerable(boss);
		tickRaid(helper, 1);
		var pillar = EndCrystals.pillars();
		check(helper, pillar.stream().filter(DragonCrystal::healing).count() == 3, "three heal");
		check(helper, pillar.stream().allMatch(c -> c.link() == null), "no beams between them");
		DragonCrystal one = pillar.getFirst();
		Vec3 centre = one.position().add(0, 1.1, 0);
		check(helper, helper.getLevel().clip(new net.minecraft.world.level.ClipContext(centre.add(20, -8, 0), centre, net.minecraft.world.level.ClipContext.Block.COLLIDER,
				net.minecraft.world.level.ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty())).getType() == net.minecraft.world.phys.HitResult.Type.MISS, "arrows reach it");
		breakCrystals(helper, players.get(1), one);
		check(helper, BossGuard.stunned(boss) && EndCrystals.pillars().size() == 11, "one is enough");
		endRaid(helper);
		helper.succeed();
	}

	/** 1페이즈의 두 수정도 광선으로 이어진다 */
	@GameTest
	public void firstPhaseCrystalsAreLinked(GameTestHelper helper) {
		ServerPlayer boss = longFight(helper, 1).getFirst();
		var crystals = drop(helper, boss, 0, 15);
		LivingEntity between = target(boss, 0, 15);
		check(helper, crystals.size() == 2 && lost(helper, 19, between)[0] == 0, "a second to step out");
		check(helper, lost(helper, 5, between)[0] == 3, "then it burns");
		endRaid(helper);
		helper.succeed();
	}

	/** 꼬리치기는 결과 화면에서 보스 기술로 나온다 */
	@GameTest
	public void tailIsABossSkillInTheResults(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		vulnerable(players.get(1));
		players.get(1).setPos(boss.position().add(0, 0, 5));
		EnderDragon.strike(boss, players.get(1), "dragon_tail", 5);
		var log = GameState.get(helper.getLevel().getServer()).stats().get(boss.getUUID().toString()).dealtLog();
		check(helper, log.containsKey("b|dragon_tail"), "named, got " + log);
		endRaid(helper);
		helper.succeed();
	}

	/** 비행이 시작된 뒤 첫 띠가 뜨는 tick, 띠 하나의 길이, 1페이즈의 착지가 끝나는 tick */
	private static final int FIRST_LANE = 21;
	private static final int PASS = 50;
	private static final int LANDED = 181;

	private static void aim(ServerPlayer boss, Vec3 at) {
		BossInput.input(boss, new BossInputPayload(at.x, at.y, at.z, false));
	}

	/** 방향을 정해 놓고 비행한다(끝나면 다시 무작위) */
	private static void fly(ServerPlayer boss, float yaw, double x, double z) {
		com.mayhem.raid.boss.FlightTestAccess.heading(yaw);
		press(boss, 3, x, z);
	}

	/** 띠의 가운데 줄에서 point까지의 수평 거리 */
	private static double off(Telegraph lane, Vec3 point) {
		Vec3 way = Vec3.directionFromRotation(0, lane.yaw());
		Vec3 to = point.subtract(lane.at());
		return Math.abs(to.x * way.z - to.z * way.x);
	}

	@GameTest
	public void flightPatchesVanishAfterItEnds(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		press(boss, 3, 5, 5);
		tickRaid(helper, FIRST_LANE);
		check(helper, BossFlight.hidden(boss) && !boss.isPickable()
				&& !boss.hurtServer(boss.level(), boss.damageSources().playerAttack(players.get(1)), 50), "gone and untouchable");
		tickRaid(helper, 150);
		check(helper, BreathPatches.count() == 3, "all three passes still burn, " + BreathPatches.count());
		tickRaid(helper, 10);
		check(helper, !boss.hasAttached(BossFlight.STATE) && BreathPatches.count() == 3, "landed");
		tickRaid(helper, 57);
		check(helper, BreathPatches.count() == 3, "not yet");
		tickRaid(helper, 4);
		check(helper, BreathPatches.count() == 0, "all at once, three seconds after landing");
		endRaid(helper);
		helper.succeed();
	}

	/** 떠오르는 동안의 폭풍은 놓은 것만 모두 지운다. 사람은 건드리지 않는다 */
	@GameTest
	public void stormClearsEveryPlacedBlock(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		ServerPlayer hunter = players.get(1);
		var level = boss.level();
		var def = ArenaDefinition.get(level.getServer(), com.mayhem.Mayhem.id("end_isle")).orElseThrow();
		BlockPos origin = Arena.origin(RaidState.get(level.getServer()).slot());
		BlockPos feet = boss.blockPosition();
		standAt(boss, -40, 0);
		var placed = java.util.Map.of(feet.offset(-37, 0, 0), Blocks.COBBLESTONE, feet.offset(57, 0, 0), Blocks.COBBLESTONE,
				feet.offset(4, def.buildHeight() - def.floor(), 0), Blocks.COBBLESTONE, feet.offset(5, 0, 3), com.mayhem.engineer.Engineer.TRAP,
				feet.offset(5, 0, 5), com.mayhem.engineer.Engineer.LANDMINE, feet.offset(5, 0, 7), Blocks.WATER);
		placed.forEach((pos, block) -> level.setBlock(pos, block.defaultBlockState(), 2));
		check(helper, placed.entrySet().stream().allMatch(e -> level.getBlockState(e.getKey()).is(e.getValue())), "all placed");
		vulnerable(hunter);
		hunter.setPos(Vec3.atBottomCenterOf(feet.offset(5, 0, 4)));
		hunter.setDeltaMovement(0.1, 0, 0);
		float health = hunter.getHealth();
		press(boss, 3, 5, 5);
		tickRaid(helper, 5);
		check(helper, !level.getBlockState(feet.offset(57, 0, 0)).isAir(), "it spreads, not all at once");
		tickRaid(helper, FIRST_LANE - 5);
		placed.forEach((pos, block) -> check(helper, level.getBlockState(pos).isAir(), block + " is gone"));
		check(helper, level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(feet).inflate(70)).isEmpty(), "drops nothing");
		check(helper, hunter.getHealth() == health && hunter.getDeltaMovement().x == 0.1, "only blocks");
		check(helper, def.pillars().stream().noneMatch(at -> level.getBlockState(origin.offset(at)).isAir())
				&& def.chests().stream().allMatch(at -> level.getBlockState(origin.offset(at)).is(Blocks.CHEST)), "the map stays");
		endRaid(helper);
		helper.succeed();
	}

	/** 비행 브레스는 폭풍 뒤에 쌓은 벽으로도 막을 수 없다 */
	@GameTest
	public void nothingBlocksTheFlightBreath(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		Vec3 centre = boss.position();
		players.get(1).setPos(centre.add(0, 0, 20));
		fly(boss, 0, 0, 40);
		tickRaid(helper, FIRST_LANE);
		com.mayhem.raid.boss.FlightTestAccess.heading(null);
		boss.setPos(centre);
		LivingEntity behind = target(boss, 0, 20);
		LivingEntity further = target(boss, 0, 24);
		var wall = planks(boss, -3, 3, 0, 1, 18, 18);
		float[] lost = lost(helper, 41, behind, further);
		check(helper, lost[0] == 12 && lost[1] == 12, "right behind the wall too, " + lost[0] + " and " + lost[1]);
		check(helper, wall.stream().noneMatch(pos -> boss.level().getBlockState(pos).isAir()), "the wall stands");
		endRaid(helper);
		helper.succeed();
	}

	/** 띠는 대상을 지난다. 예고 때와 지나갈 때 모두 있어야 맞는다 */
	@GameTest
	public void flightCrossesItsVictim(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		Vec3 centre = boss.position();
		Vec3 at = centre.add(0, 0, 20);
		players.get(1).setPos(at);
		LivingEntity stays = target(boss, 0, 20);
		LivingEntity leaves = target(boss, 1, 22);
		LivingEntity comes = target(boss, 20, 20);
		fly(boss, 0, 30, 0);
		tickRaid(helper, FIRST_LANE);
		com.mayhem.raid.boss.FlightTestAccess.heading(null);
		var lanes = RaidTestAccess.telegraphs();
		check(helper, lanes.size() == 1 && off(lanes.getFirst(), at) < 0.01 && Math.abs(lanes.getFirst().yaw()) < 0.1 && lanes.getFirst().width() == 9.1F,
				"through its victim, wherever the cursor is, " + lanes);
		check(helper, lanes.getFirst().contains(centre.add(0, 0, 58)) && lanes.getFirst().contains(centre.add(0, 0, -58)), "from edge to edge");
		tickRaid(helper, 20);
		leaves.setPos(centre.add(20, 0, 0));
		float[] first = lost(helper, 6, stays);
		check(helper, first[0] == 0, "time to leave");
		comes.setPos(at.add(1, 0, 2));
		float[] lost = lost(helper, 15, stays, leaves, comes);
		check(helper, lost[0] == 12 && lost[1] == 0 && lost[2] == 0, "12 once, " + lost[0] + ", " + lost[1] + ", " + lost[2]);
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void flightPicksEveryoneOnce(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 3);
		ServerPlayer boss = players.getFirst();
		Vec3 centre = boss.position();
		players.get(1).setPos(centre.add(30, 0, 0));
		players.get(2).setPos(centre.add(0, 0, 30));
		players.get(3).setPos(centre.add(-30, 0, 6));
		press(boss, 3, 5, -12);
		java.util.Set<Integer> crossed = new java.util.HashSet<>();
		tickRaid(helper, FIRST_LANE);
		for (int pass = 0; pass < 3; pass++) {
			Telegraph lane = RaidTestAccess.telegraphs().getFirst();
			for (int i = 1; i <= 3; i++) {
				if (off(lane, players.get(i).position()) < 0.01) {
					crossed.add(i);
				}
			}
			tickRaid(helper, PASS);
		}
		check(helper, crossed.size() == 3, "each of them once, " + crossed);
		endRaid(helper);
		helper.succeed();
	}

	/** 모두 부활을 기다리는 중이면 가운데를 가로지르고 끝까지 간다 */
	@GameTest
	public void flightWithNobodyLeft(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		Vec3 centre = boss.position();
		players.get(1).setPos(centre.add(25, 0, 10));
		players.get(1).setHealth(0);
		press(boss, 3, 0, 15);
		tickRaid(helper, FIRST_LANE);
		check(helper, off(RaidTestAccess.telegraphs().getFirst(), centre) < 0.01, "across the middle");
		tickRaid(helper, LANDED - FIRST_LANE);
		check(helper, !BossFlight.flying(boss) && boss.position().distanceTo(centre.add(0, 0, 15)) < 0.1, "lands at the cursor, " + boss.position().subtract(centre));
		players.get(1).setHealth(20);
		endRaid(helper);
		helper.succeed();
	}

	/** 2페이즈: 가운데가 겹치는 두 줄로 네 번 지나가고, 끝에는 급강하 */
	@GameTest
	public void fourCrossedPassesAndADive(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		secondPhase(helper, boss);
		Vec3 centre = boss.position();
		players.get(1).setPos(centre.add(-30, 0, 0));
		LivingEntity middle = target(boss, -30, -5);
		LivingEntity left = target(boss, -24.5, -5);
		LivingEntity right = target(boss, -35.5, -5);
		LivingEntity outside = target(boss, -23, -5);
		LivingEntity near = target(boss, 0, -7);
		LivingEntity far = target(boss, 0, -9);
		fly(boss, 0, 0, 10);
		float[] lost = lost(helper, 70, middle, left, right, outside, near, far);
		check(helper, lost[0] == 12 && lost[1] == 12 && lost[2] == 12 && lost[3] == 0, "once each, the middle too, " + java.util.Arrays.toString(lost));
		check(helper, lost[4] == 0 && lost[5] == 0, "nowhere else");
		lost = lost(helper, 252, near, far);
		com.mayhem.raid.boss.FlightTestAccess.heading(null);
		check(helper, lost[0] == 0 && lost[1] == 0 && BossFlight.flying(boss), "time to leave before the dive, " + lost[0] + " and " + lost[1]);
		check(helper, BreathPatches.count() == 8, "two patches a pass, four passes, " + BreathPatches.count());
		lost = lost(helper, 1, near, far);
		check(helper, lost[0] == 14 && lost[1] == 0, "14 within eighteen blocks, " + lost[0] + " and " + lost[1]);
		check(helper, !BossFlight.flying(boss) && boss.position().distanceTo(centre.add(0, 0, 10)) < 0.1, "lands with the hit");
		endRaid(helper);
		helper.succeed();
	}

	/** 내릴 자리가 막혀 있으면 옆 바닥. 놓은 블록은 그대로 */
	@GameTest
	public void diveLandsBesideWhatIsThere(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		secondPhase(helper, boss);
		Vec3 centre = boss.position();
		press(boss, 3, 0, 10);
		tickRaid(helper, FIRST_LANE);
		boss.setPos(centre);
		var wall = planks(boss, -2, 2, 0, 1, 9, 11);
		tickRaid(helper, 303);
		double off = boss.position().distanceTo(centre.add(0, 0, 10));
		check(helper, !BossFlight.flying(boss) && off > 2 && off < 6, "beside the blocks, " + off);
		standsFree(helper, boss, centre.y);
		check(helper, wall.stream().noneMatch(pos -> boss.level().getBlockState(pos).isAir()), "they stay");
		boss.setPos(centre);
		tickRaid(helper, BossInput.cooldown(3));
		press(boss, 3, 11, 11);
		tickRaid(helper, 324);
		off = boss.position().distanceTo(centre.add(11, 0, 11));
		check(helper, !BossFlight.flying(boss) && off > 3 && off < 7, "beside the pillar, " + off);
		standsFree(helper, boss, centre.y);
		endRaid(helper);
		helper.succeed();
	}

	/** 지나갈 때는 맞고, 그때 50%가 돼도 페이즈는 착지한 다음에 바뀐다 */
	@GameTest
	public void phaseWaitsForTheLanding(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		press(boss, 3, 5, 5);
		tickRaid(helper, 52);
		boss.setHealth(boss.getMaxHealth() * 0.5F + 1);
		check(helper, !BossFlight.hidden(boss) && boss.isPickable()
				&& boss.hurtServer(boss.level(), boss.damageSources().playerAttack(players.get(1)), 50), "can be hit while it passes");
		check(helper, boss.getHealth() < boss.getMaxHealth() * 0.5F, "under half");
		tickRaid(helper, LANDED - 52 - 1);
		check(helper, BossBody.stage(boss) == 0 && !BossGuard.shifting(boss), "not in the air");
		tickRaid(helper, 1);
		check(helper, BossBody.stage(boss) == 1 && BossGuard.shifting(boss), "right after landing");
		endRaid(helper);
		helper.succeed();
	}

	/** 돌격하던 중에 판이 끝나면 기둥 밖 바닥에 선다 */
	@GameTest
	public void rushEndsWithTheRaid(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		standAt(boss, 11, -17);
		double ground = boss.getY();
		press(boss, 1, 0, 20);
		tickRaid(helper, 26);
		// 기둥 한가운데를 지나는 순간
		standAt(boss, 11, -11);
		check(helper, BossBody.phasing(boss) && !boss.level().noCollision(boss, boss.getBoundingBox().deflate(1.0E-3)), "inside the pillar");
		BossRaid.finish(helper.getLevel().getServer(), true);
		standsFree(helper, boss, ground);
		endRaid(helper);
		helper.succeed();
	}

	/** 하늘에 숨어 있을 때 깨도 1% 피해는 사라지지 않고 다시 나타나면 들어간다 */
	@GameTest
	public void crystalDamageWaitsWhileUnseen(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		var crystals = drop(helper, boss, 0, 14);
		press(boss, 3, 5, 5);
		tickRaid(helper, 1);
		for (int i = 0; i < 4; i++) {
			hit(crystals.getFirst(), players.get(1));
			tickRaid(helper, 10);
		}
		check(helper, BossFlight.hidden(boss), "out of sight");
		float health = boss.getHealth();
		check(helper, hit(crystals.getFirst(), players.get(1)) && crystals.getFirst().isRemoved() && boss.getHealth() == health, "not while it is unseen");
		for (int i = 0; i < 60 && BossFlight.hidden(boss); i++) {
			tickRaid(helper, 1);
		}
		tickRaid(helper, 1);
		check(helper, health - boss.getHealth() > boss.getMaxHealth() * 0.009F, "takes it afterwards, " + health + " to " + boss.getHealth());
		endRaid(helper);
		helper.succeed();
	}

	/** 페이즈가 바뀌는 동안 깨도 마찬가지 */
	@GameTest
	public void crystalDamageWaitsForThePhaseShift(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		var crystals = drop(helper, boss, 0, 14);
		boss.setHealth(boss.getMaxHealth() * 0.49F);
		tickRaid(helper, 1);
		check(helper, BossGuard.shifting(boss), "changing");
		float health = boss.getHealth();
		com.mayhem.raid.boss.FlightTestAccess.weaken(crystals.getFirst());
		check(helper, hit(crystals.getFirst(), players.get(1)) && crystals.getFirst().isRemoved(), "broken");
		check(helper, boss.getHealth() == health, "nothing yet");
		RaidTestAccess.skipCutscene(boss);
		tickRaid(helper, 1);
		check(helper, health - boss.getHealth() > boss.getMaxHealth() * 0.009F, "takes it afterwards, " + health + " to " + boss.getHealth());
		endRaid(helper);
		helper.succeed();
	}

	/** 보스가 나가 있는 동안 모두 깨면 돌아왔을 때 피해를 받고 추락한다 */
	@GameTest
	public void crystalsBrokenWhileTheBossIsAway(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		var crystals = drop(helper, boss, 0, 14);
		float health = boss.getHealth();
		boss.connection.onDisconnect(new net.minecraft.network.DisconnectionDetails(net.minecraft.network.chat.Component.literal("test")));
		breakCrystals(helper, players.get(1), crystals.toArray(DragonCrystal[]::new));
		ServerPlayer again = RaidGameTests.rejoin(helper, boss);
		tickRaid(helper, 2);
		check(helper, again.getHealth() == health, "not while it is still loading");
		vulnerable(again);
		tickRaid(helper, 1);
		check(helper, health - again.getHealth() > again.getMaxHealth() * 0.019F, "two broken crystals, " + health + " to " + again.getHealth());
		check(helper, BossGuard.stunned(again), "and it falls");
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void toppleWaitsForTheLanding(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		var crystals = drop(helper, boss, 0, 14);
		press(boss, 3, 5, 5);
		tickRaid(helper, 20);
		breakCrystals(helper, players.get(1), crystals.toArray(DragonCrystal[]::new));
		check(helper, EndCrystals.alive().isEmpty() && BossFlight.flying(boss) && !BossGuard.stunned(boss), "it flies on");
		tickRaid(helper, LANDED - 60);
		check(helper, !BossFlight.flying(boss) && BossGuard.stunned(boss), "falls over once it lands");
		endRaid(helper);
		helper.succeed();
	}

	/** 비행 중에 나갔다 오면 바닥에 서 있고, 남긴 장판은 나간 때부터 3초 뒤 사라진다 */
	@GameTest
	public void leavingInTheAir(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		double ground = boss.getY();
		press(boss, 3, 5, 5);
		tickRaid(helper, 100);
		check(helper, BreathPatches.count() == 1, "one pass so far");
		boss.connection.onDisconnect(new net.minecraft.network.DisconnectionDetails(net.minecraft.network.chat.Component.literal("test")));
		tickRaid(helper, 5);
		check(helper, BreathPatches.count() == 1, "burns on");
		ServerPlayer again = RaidGameTests.rejoin(helper, boss);
		tickRaid(helper, 1);
		check(helper, BossGuard.isBoss(again) && !BossFlight.flying(again) && !BossBody.phasing(again), "not flying any more");
		standsFree(helper, again, ground);
		tickRaid(helper, 57);
		check(helper, BreathPatches.count() == 0, "burnt out");
		endRaid(helper);
		helper.succeed();
	}

	@GameTest
	public void flightEndsWithTheRaid(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		double ground = boss.getY();
		press(boss, 3, 5, 5);
		tickRaid(helper, 100);
		BossRaid.finish(helper.getLevel().getServer(), true);
		check(helper, !BossFlight.flying(boss) && BreathPatches.count() == 0 && RaidTestAccess.telegraphs().isEmpty(), "nothing goes on");
		standsFree(helper, boss, ground);
		endRaid(helper);
		helper.succeed();
	}

	/** 마지막 수정의 피해로 50%에 닿으면 전환이 먼저이고, 추락은 그다음에 온전히 */
	@GameTest
	public void toppleComesAfterThePhaseShift(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		var crystals = drop(helper, boss, 0, 14);
		boss.setHealth(boss.getMaxHealth() * 0.51F);
		breakCrystals(helper, players.get(1), crystals.toArray(DragonCrystal[]::new));
		tickRaid(helper, 1);
		check(helper, BossBody.stage(boss) == 1 && BossGuard.shifting(boss), "second phase first");
		RaidTestAccess.skipCutscene(boss);
		tickRaid(helper, 1);
		check(helper, BossGuard.stunned(boss), "then it falls");
		tickRaid(helper, 75);
		check(helper, BossGuard.stunned(boss), "for the whole four seconds");
		endRaid(helper);
		helper.succeed();
	}

	/** 비행 중에 50%와 마지막 수정이 함께 오면 착지 → 전환 → 추락 */
	@GameTest
	public void landingThenShiftThenTopple(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		var crystals = drop(helper, boss, 0, 14);
		press(boss, 3, 5, 5);
		tickRaid(helper, 20);
		boss.setHealth(boss.getMaxHealth() * 0.49F);
		breakCrystals(helper, players.get(1), crystals.toArray(DragonCrystal[]::new));
		tickRaid(helper, LANDED - 60 + 1);
		check(helper, BossBody.stage(boss) == 1 && BossGuard.shifting(boss), "shifts after landing");
		RaidTestAccess.skipCutscene(boss);
		tickRaid(helper, 1);
		check(helper, BossGuard.stunned(boss), "then it falls");
		endRaid(helper);
		helper.succeed();
	}

	/** 비행 중 50% 아래로 내려갔으면 수정이 회복시켜도 전환은 취소되지 않는다 */
	@GameTest
	public void healingDoesNotCancelTheShift(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		drop(helper, boss, 0, 14);
		press(boss, 3, 5, 5);
		tickRaid(helper, 60);
		float half = boss.getMaxHealth() * 0.5F;
		boss.setHealth(half - 0.5F);
		tickRaid(helper, 60);
		check(helper, boss.getHealth() <= half, "stays at half, " + boss.getHealth());
		tickRaid(helper, LANDED - 120 + 1);
		check(helper, BossBody.stage(boss) == 1, "second phase after landing");
		endRaid(helper);
		helper.succeed();
	}

	/** 예고를 보고 도착할 자리에 쌓은 블록에 끼이지 않는다 */
	@GameTest
	public void rushEndsBesideBlocksPlacedInTime(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		standAt(boss, 0, -14);
		Vec3 from = boss.position();
		press(boss, 1, 0, 20);
		tickRaid(helper, 10);
		boss.setPos(from);
		var wall = planks(boss, -2, 2, 0, 1, 27, 29);
		tickRaid(helper, 36);
		standsFree(helper, boss, from.y);
		check(helper, boss.position().distanceTo(from) > 15 && wall.stream().noneMatch(pos -> boss.level().getBlockState(pos).isAir()), "beside them");
		endRaid(helper);
		helper.succeed();
	}

	/** 기둥을 지나던 중에 나갔다 와도 끼이지 않는다 */
	@GameTest
	public void leavingInsideAPillar(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		double ground = boss.getY();
		Vec3 pillar = boss.position().add(11, 0, 11);
		tickRaid(helper, 1);
		boss.connection.onDisconnect(new net.minecraft.network.DisconnectionDetails(net.minecraft.network.chat.Component.literal("test")));
		ServerPlayer again = RaidGameTests.rejoin(helper, boss);
		again.teleportTo(Arena.level(helper.getLevel().getServer()), pillar.x, pillar.y, pillar.z, java.util.Set.of(), 0F, 0F, true);
		tickRaid(helper, 1);
		check(helper, BossGuard.isBoss(again), "the boss again");
		standsFree(helper, again, ground);
		check(helper, again.position().distanceTo(pillar) < 8, "near where it left, " + again.position().subtract(pillar));
		endRaid(helper);
		helper.succeed();
	}

	/** 커서가 기둥의 높은 옆면을 가리켜도 그 아래 바닥에 떨어진다 */
	@GameTest
	public void crystalsFallBelowAHighAim(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		Vec3 spot = EndCrystals.spot(boss, boss.position().add(11, 9, 8.4), List.of());
		check(helper, spot.y == boss.getY() && spot.subtract(boss.position()).distanceTo(new Vec3(11, 0, 8.4)) < 4, "below the cursor, " + spot.subtract(boss.position()));
		endRaid(helper);
		helper.succeed();
	}

	/** 부활 직후의 보호(저항 V) 동안에는 고정 피해도 들어가지 않는다 */
	@GameTest
	public void fixedDamageSparesTheJustRespawned(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer hunter = players.get(1);
		vulnerable(hunter);
		hunter.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 3));
		check(helper, FixedDamage.deal(hunter, 2, players.getFirst(), "dragon_breath"), "ordinary resistance does not help");
		hunter.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 4));
		float health = hunter.getHealth();
		check(helper, !FixedDamage.deal(hunter, 2, players.getFirst(), "dragon_breath") && hunter.getHealth() == health, "protected right after coming back");
		endRaid(helper);
		helper.succeed();
	}

	/** 드래곤에게 쓸모없는 증강은 이 보스전에서 나오지 않고, 다른 보스전에는 남아 있다 */
	@GameTest
	public void dragonLeavesOutUselessAugments(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		var server = boss.level().getServer();
		for (String name : List.of("poison_blade", "poison_flask", "trapper", "frozen_moment", "blade_ward", "guardian_orbs", "reflect_veil", "bomb_squad", "fire_extinguisher", "blaze_human", "exorcist", "tourniquet", "armor_shred", "piercing_thrust", "quake_step")) {
			var id = Mayhem.id(name);
			var def = com.mayhem.augment.AugmentRegistry.get(server, id).orElseThrow();
			check(helper, def.bossRaid() && !BossRaid.allows(server, id, def), name + " is left out");
		}
		var kept = Mayhem.id("lethal_wound");
		check(helper, BossRaid.allows(server, kept, com.mayhem.augment.AugmentRegistry.get(server, kept).orElseThrow()), "bleeding works on the dragon");
		endRaid(helper);
		helper.succeed();
	}

	/** 엔드 섬: 어두운 하늘, 숨결 장판과 헷갈리지 않는 바닥, 카메라가 있는 남쪽은 트여 있다 */
	@GameTest(maxTicks = 400)
	public void endIsleHasItsOwnSky(GameTestHelper helper) {
		var server = helper.getLevel().getServer();
		var level = helper.getLevel();
		var id = com.mayhem.Mayhem.id("end_isle");
		var def = ArenaDefinition.get(server, id).orElseThrow();
		int slot = 114;
		boolean[] placed = RaidGameTests.placeArena(helper, id, slot);
		BlockPos origin = Arena.origin(slot);
		helper.startSequence().thenWaitUntil(() -> check(helper, placed[0], "placing")).thenExecute(() -> {
			// 바이옴 경계는 시드에 따라 몇 칸 흔들리므로 모서리에서 조금 안쪽을 본다
			for (BlockPos at : List.of(def.boss(), def.camps().getFirst(), new BlockPos(8, 0, 8))) {
				// 놓은 뒤 내려간 청크는 생성기의 바이옴을 돌려준다
				level.getChunk(origin.offset(at));
				check(helper, level.getBiome(origin.offset(at)).is(com.mayhem.Mayhem.id("end_isle")), "its own sky at " + at);
			}
			int scenery = 0;
			for (int x = 0; x < def.size().getX(); x++) {
				for (int z = 0; z < def.size().getZ(); z++) {
					double away = Math.hypot(x - def.boss().getX(), z - def.boss().getZ());
					if (away < def.radius()) {
						String name = level.getBlockState(origin.offset(x, def.floor() - 1, z)).toString();
						check(helper, !name.contains("purpur") && !name.contains("crying") && !name.contains("amethyst"), "purple floor at " + x + "," + z + " " + name);
					} else if (away > def.radius() + 3) {
						for (int y = def.floor() + 1; y < def.size().getY(); y++) {
							if (!level.getBlockState(origin.offset(x, y, z)).isAir() && !level.getBlockState(origin.offset(x, y, z)).is(Blocks.BARRIER)) {
								scenery++;
								check(helper, z < def.boss().getZ() + 20, "in front of the camera at " + x + "," + y + "," + z);
							}
						}
					}
				}
			}
			check(helper, scenery > 2000, "something to look at outside, " + scenery);
			Arena.clear(server, slot, () -> { });
		}).thenSucceed();
	}

	/** 지나가는 길을 한 번에 알려 주고(화면은 그 길로 프레임마다 그린다), 몸은 언제나 그 길 위에 있다 */
	@GameTest(maxTicks = 400)
	public void flightFollowsASharedPath(GameTestHelper helper) {
		ServerPlayer boss = dragon(helper, 1);
		fly(boss, 0, 0, 0);
		int passing = 0;
		BossFlight.Path last = null;
		for (int i = 0; i < 69; i++) {
			tickRaid(helper, 1);
			BossFlight flight = boss.getAttached(BossFlight.STATE);
			if (flight.hidden()) {
				check(helper, flight.path() == null, "no path while hidden");
				continue;
			}
			BossFlight.Path path = flight.path();
			double off = java.util.stream.IntStream.rangeClosed(0, path.ticks() * 2).mapToDouble(t -> path.at(t / 2F).distanceTo(boss.position())).min().orElseThrow();
			check(helper, off < 0.1, "on its path, " + off);
			if (path.from().y == path.to().y) {
				passing++;
				check(helper, last == null || last.equals(path), "one path for the whole pass");
				last = path;
			}
		}
		check(helper, passing == 16, "passes for 16 ticks, " + passing);
		com.mayhem.raid.boss.FlightTestAccess.heading(null);
		endRaid(helper);
		helper.succeed();
	}

	/** 지금 떠 있는, 이름이 kind인 이펙트의 크기들 */
	private static List<Float> shown(ServerPlayer boss, String kind) {
		return boss.level().getEntitiesOfClass(com.mayhem.fx.SkillFx.class, new AABB(boss.blockPosition()).inflate(130), fx -> !fx.isRemoved() && fx.kind().equals(kind))
				.stream().map(com.mayhem.fx.SkillFx::radius).sorted().toList();
	}

	/** 공격마다 맞는 범위와 같은 크기의 이펙트가 뜬다 */
	@GameTest(maxTicks = 400)
	public void attacksShowTheirRange(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		target(boss, 0, 6);
		attack(helper, boss, 15);
		check(helper, shown(boss, DragonFx.CLAW).equals(List.of(8F)), "claw " + shown(boss, DragonFx.CLAW));
		attack(helper, boss, 56);
		check(helper, shown(boss, DragonFx.BREATH).contains(10F), "breath " + shown(boss, DragonFx.BREATH));
		tickRaid(helper, 100);
		press(boss, 0, 0, 5);
		tickRaid(helper, 27);
		check(helper, shown(boss, DragonFx.GUST).equals(List.of(12F)), "wingbeat " + shown(boss, DragonFx.GUST));
		press(boss, 1, 0, 20);
		tickRaid(helper, 26);
		check(helper, shown(boss, DragonFx.RUSH).equals(List.of(28F)), "rush " + shown(boss, DragonFx.RUSH));
		tickRaid(helper, 30);
		List<DragonCrystal> crystals = drop(helper, boss, 0, -5);
		check(helper, shown(boss, DragonFx.IMPACT).equals(List.of(4F, 4F)), "crystals " + shown(boss, DragonFx.IMPACT));
		breakCrystals(helper, players.get(1), crystals.get(0));
		check(helper, shown(boss, DragonFx.SHATTER).size() == 1, "shatters");
		secondPhase(helper, boss);
		fly(boss, 0, 0, 0);
		tickRaid(helper, 2);
		check(helper, shown(boss, DragonFx.STORM).size() == 1, "storm");
		tickRaid(helper, FIRST_LANE + 34);
		check(helper, shown(boss, DragonFx.LANE).size() == 2, "a stream for each lane " + shown(boss, DragonFx.LANE));
		com.mayhem.raid.boss.FlightTestAccess.heading(null);
		endRaid(helper);
		helper.succeed();
	}

	/** 날아오는 방향은 매번 무작위. 커서와 상관없고 언제나 대상을 지난다 */
	@GameTest
	public void flightComesFromAnywhere(GameTestHelper helper) {
		List<ServerPlayer> players = longFight(helper, 1);
		ServerPlayer boss = players.getFirst();
		Vec3 at = boss.position().add(0, 0, 20);
		players.get(1).setPos(at);
		java.util.Set<Integer> quarters = new java.util.HashSet<>();
		java.util.Set<Float> yaws = new java.util.HashSet<>();
		for (int flight = 0; flight < 6; flight++) {
			press(boss, 3, 0, 40);
			tickRaid(helper, FIRST_LANE);
			for (int pass = 0; pass < 3; pass++) {
				Telegraph lane = RaidTestAccess.telegraphs().getFirst();
				check(helper, off(lane, at) < 0.01, "through its victim, " + lane);
				yaws.add(lane.yaw());
				quarters.add(Math.floorMod((int) Math.floor(lane.yaw() / 90), 4));
				tickRaid(helper, PASS);
			}
			tickRaid(helper, 20);
			tickRaid(helper, BossInput.cooldown(3));
		}
		check(helper, yaws.size() == 18 && quarters.size() >= 3, "from every side, " + yaws);
		endRaid(helper);
		helper.succeed();
	}
}
