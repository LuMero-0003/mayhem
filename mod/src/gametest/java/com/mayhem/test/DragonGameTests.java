package com.mayhem.test;

import static com.mayhem.test.RaidGameTests.check;
import static com.mayhem.test.RaidGameTests.endRaid;
import static com.mayhem.test.RaidGameTests.fightRaid;
import static com.mayhem.test.RaidGameTests.lost;
import static com.mayhem.test.RaidGameTests.plainBoss;
import static com.mayhem.test.RaidGameTests.planks;
import static com.mayhem.test.RaidGameTests.press;
import static com.mayhem.test.RaidGameTests.target;
import static com.mayhem.test.RaidGameTests.tickRaid;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mayhem.raid.BossBody;
import com.mayhem.raid.BossDefinition;
import com.mayhem.raid.BossInput;
import com.mayhem.raid.BossRegistry;
import com.mayhem.raid.Telegraph;
import com.mayhem.raid.Telegraphs;
import com.mayhem.raid.boss.SiegeGiant;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;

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

	/** 위에서 쏘는 브레스는 막은 것 바로 뒤 3칸만 가려진다 */
	@GameTest
	public void shadowIsThreeBlocksLong(GameTestHelper helper) {
		ServerPlayer boss = plainBoss(helper, fightRaid(helper, 1));
		planks(boss, -2, 2, 0, 2, 4, 4);
		Telegraph line = new Telegraph(Telegraph.Shape.LINE, boss.position(), 0, 12, 5, 5, Telegraph.Kind.DAMAGE).covered(Telegraph.Cover.SHADOW);
		LivingEntity near = target(boss, 0, 6);
		LivingEntity far = target(boss, 0, 9);
		List<LivingEntity> hit = Telegraphs.targets(boss, line);
		check(helper, !hit.contains(near) && hit.contains(far), "only the first three blocks are safe");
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
}
