package com.mayhem.test;

import static com.mayhem.test.RaidGameTests.check;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mayhem.raid.BossDefinition;
import com.mayhem.raid.BossRegistry;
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
}
