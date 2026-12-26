package com.mayhem.test;

import static com.mayhem.test.RaidClientGameTest.botJob;
import static com.mayhem.test.RaidClientGameTest.choose;
import static com.mayhem.test.RaidClientGameTest.orange;
import static com.mayhem.test.RaidClientGameTest.phase;
import static com.mayhem.test.RaidClientGameTest.require;

import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.server.level.ServerPlayer;

/** 엔더 드래곤이 된 사람의 화면. */
public class DragonClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(DragonClientGameTest::texts);
		require(context.computeOnClient(mc -> mc.getSoundManager().getSoundEvent(com.mayhem.Mayhem.id("raid.ender_dragon.hurt"))) != null, "a cry when it is hit");
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			dragon(context, world);
		}
	}

	/** 드래곤이 된 화면: 돌격이 기둥을 통과하고, 비행하는 동안 카메라는 전장 가운데에 머문다 */
	private static void dragon(ClientGameTestContext context, TestSingleplayerContext world) {
		var d = com.mayhem.raid.RaidSettings.DEFAULT;
		world.getServer().runOnServer(s -> {
			s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "mayhem bot add Hunter");
			com.mayhem.game.GameState.get(s).setBossRaid(true);
			com.mayhem.raid.RaidState raid = com.mayhem.raid.RaidState.get(s);
			raid.setSettings(new com.mayhem.raid.RaidSettings(d.pickSeconds(), 5, d.fightSeconds(), d.collapseSeconds(), d.lives(),
					d.respawnSeconds(), d.startTokens(), d.startFragments(), d.healthPercent(), d.damagePercent()));
			raid.setChosenBoss(java.util.Optional.of(s.getPlayerList().getPlayers().getFirst().getUUID()));
			require(com.mayhem.command.MayhemCommand.doStartGame(s), "raid starts");
		});
		context.waitForScreen(com.mayhem.client.screen.BossPickScreen.class);
		choose(context, "ender_dragon");
		context.waitForScreen(com.mayhem.client.screen.BossDetailScreen.class);
		context.waitTicks(3);
		require(orange(context.takeScreenshot(TestScreenshotOptions.of("raid_dragon_detail"))) == 0, "two phases, nothing in orange");
		require(context.computeOnClient(mc -> com.mayhem.client.raid.RaidHud.detail().phases()).equals(java.util.List.of(0.5F)), "changes at half health");
		botJob(context, world);
		phase(context, world, com.mayhem.raid.RaidPhase.FIGHT);
		context.waitFor(mc -> com.mayhem.client.raid.TopView.active(), 200);
		var centre = world.getServer().computeOnServer(com.mayhem.raid.BossRaid::centre);
		// 기둥(11, -11)의 바로 앞에서 화면 위쪽으로
		world.getServer().runOnServer(s -> {
			var me = s.getPlayerList().getPlayers().getFirst();
			me.teleportTo(me.level(), centre.x + 11, centre.y, centre.z, Set.of(), 180F, 0F, true);
		});
		context.getInput().setCursorPos(960, 200);
		context.waitTicks(10);
		context.takeScreenshot(TestScreenshotOptions.of("raid_dragon"));
		context.getInput().pressKey(com.mayhem.client.AugmentKeys.ACTIVE[1]);
		context.waitTicks(52);
		var rushed = context.computeOnClient(mc -> mc.player.position());
		require(Math.abs(rushed.x - centre.x - 11) < 1 && Math.abs(rushed.z - centre.z + 28) < 1 && Math.abs(rushed.y - centre.y) < 0.6,
				"rushes through the pillar on its own client, " + rushed.subtract(centre));
		together(context, world, "after the rush");
		context.getInput().setCursorPos(960, 540);
		context.waitTicks(3);
		context.getInput().pressKey(options -> options.keyJump);
		context.waitTicks(40);
		var above = context.computeOnClient(mc -> mc.gameRenderer.mainCamera().position());
		require(Math.abs(above.x - centre.x) < 0.5 && !context.computeOnClient(mc -> com.mayhem.client.raid.BossRenderer.shown(mc.player)),
				"looks at the middle of the arena, unseen, " + above.subtract(centre));
		context.takeScreenshot(TestScreenshotOptions.of("raid_dragon_lane"));
		require(!hittable(world), "skills miss it in the sky");
		context.waitFor(mc -> com.mayhem.client.raid.BossRenderer.shown(mc.player), 30);
		context.waitTicks(6);
		context.takeScreenshot(TestScreenshotOptions.of("raid_dragon_pass"));
		require(hittable(world), "skills hit it while it passes");
		require(context.computeOnClient(mc -> mc.gameRenderer.mainCamera().position()).distanceTo(above) < 1, "the camera stays while it passes");
		context.waitFor(mc -> !com.mayhem.raid.BossFlight.flying(mc.player), 200);
		context.waitTicks(15);
		together(context, world, "after landing");
		require(context.computeOnClient(mc -> Math.abs(mc.player.getY() - centre.y)) < 0.6, "on the ground");
		world.getServer().runOnServer(s -> {
			com.mayhem.command.MayhemCommand.resetGame(s);
			com.mayhem.raid.RaidState.get(s).setSettings(d);
			com.mayhem.game.GameState.get(s).setBossRaid(false);
			s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "mayhem bot remove Hunter");
		});
		context.waitFor(mc -> !com.mayhem.client.raid.TopView.boss() && mc.player.getScale() == 1, 100);
	}

	/** 두 언어의 보스 설명이 모두 그려지는 줄 수 안에 들어가는지(넘치면 뒤가 잘린다) */
	private static void texts(net.minecraft.client.Minecraft minecraft) {
		java.util.List<String> cut = new java.util.ArrayList<>();
		for (String language : new String[] {"ko_kr", "en_us"}) {
			try (var reader = minecraft.getResourceManager().getResourceOrThrow(com.mayhem.Mayhem.id("lang/" + language + ".json")).openAsReader()) {
				com.google.gson.JsonParser.parseReader(reader).getAsJsonObject().entrySet().forEach(entry -> {
					String key = entry.getKey();
					int[] box = !key.startsWith("boss.") ? null
							: key.startsWith("boss.skill.") ? key.endsWith(".desc") ? new int[] {188, 2} : null
							: key.endsWith(".trait.desc") ? new int[] {180, 3} : key.endsWith(".warning") ? new int[] {166, 3}
							: key.endsWith(".phase2") || key.endsWith(".phase3") ? new int[] {166, 2} : key.endsWith(".card") ? new int[] {140, 3} : null;
					if (box != null) {
						int lines = minecraft.font.split(net.minecraft.network.chat.Component.literal(entry.getValue().getAsString()), box[0]).size();
						if (lines > box[1]) {
							cut.add(language + " " + key + " " + lines + "/" + box[1]);
						}
					}
				});
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
		}
		require(cut.isEmpty(), "boss texts fit, " + cut);
	}

	private static boolean hittable(TestSingleplayerContext world) {
		return world.getServer().computeOnServer(s -> com.mayhem.combat.Targets.canHit(s.getPlayerList().getPlayerByName("Hunter"), s.getPlayerList().getPlayers().getFirst()));
	}

	private static void together(ClientGameTestContext context, TestSingleplayerContext world, String when) {
		var client = context.computeOnClient(mc -> mc.player.position());
		var server = world.getServer().computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().position());
		require(client.distanceTo(server) < 1, "server and client agree " + when + ", " + server + " and " + client);
	}
}
