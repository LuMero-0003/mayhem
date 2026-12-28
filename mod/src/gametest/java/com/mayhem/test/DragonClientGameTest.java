package com.mayhem.test;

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
		context.runOnClient(DragonClientGameTest::icons);
		require(context.computeOnClient(mc -> mc.getSoundManager().getSoundEvent(com.mayhem.Mayhem.id("raid.ender_dragon.hurt"))) != null, "a cry when it is hit");
		context.runOnClient(RaidClientGameTest::listen);
		context.runOnClient(DragonClientGameTest::sounds);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			dragon(context, world);
			crystals(context, world);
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
		// 버튼이 아니라 카드 그림을 눌러도 그 보스가 된다
		int[] card = context.computeOnClient(mc -> {
			var offered = com.mayhem.client.raid.RaidHud.state().me().offered();
			int step = com.mayhem.client.raid.RaidCards.BOSS_W + 20;
			int scale = mc.getWindow().getWidth() / mc.gui.screen().width;
			return new int[] {(mc.gui.screen().width - offered.size() * step + 20) / 2 * scale
					+ (offered.indexOf(com.mayhem.Mayhem.id("ender_dragon")) * step + com.mayhem.client.raid.RaidCards.BOSS_W / 2) * scale, 150 * scale};
		});
		context.getInput().setCursorPos(card[0], card[1]);
		context.waitTicks(2);
		context.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
		context.waitFor(mc -> com.mayhem.client.raid.RaidHud.state().boss().id().equals(java.util.Optional.of(com.mayhem.Mayhem.id("ender_dragon"))), 60);
		context.waitForScreen(com.mayhem.client.screen.BossDetailScreen.class);
		context.waitTicks(3);
		require(orange(context.takeScreenshot(TestScreenshotOptions.of("raid_dragon_detail"))) == 0, "two phases, nothing in orange");
		require(context.computeOnClient(mc -> com.mayhem.client.raid.RaidHud.detail().phases()).equals(java.util.List.of(0.5F)), "changes at half health");
		require(context.computeOnClient(mc -> com.mayhem.client.raid.RaidHud.detail().health()) > 1000, "health before it has its body");
		context.clickScreenButton("Hunter jobs 0/1");
		context.waitForScreen(com.mayhem.client.screen.RaidJobScreen.class);
		context.clickScreenButton("Boss details");
		context.waitForScreen(com.mayhem.client.screen.BossDetailScreen.class);
		context.clickScreenButton("Hunter jobs 0/1");
		context.waitForScreen(com.mayhem.client.screen.RaidJobScreen.class);
		world.getServer().runOnServer(s -> {
			ServerPlayer hunter = s.getPlayerList().getPlayerByName("Hunter");
			require(com.mayhem.raid.RaidJobs.pick(hunter, com.mayhem.raid.RaidJobs.offered(hunter).getFirst()), "the bot takes a job");
		});
		context.waitFor(mc -> com.mayhem.client.raid.RaidHud.jobs().party().getFirst().job().isPresent(), 40);
		context.waitTicks(3);
		context.takeScreenshot(TestScreenshotOptions.of("raid_boss_party"));
		context.getInput().pressKey(com.mayhem.client.AugmentKeys.STATUS);
		context.waitTicks(2);
		require(context.computeOnClient(mc -> mc.gui.screen() == null), "H closes the hunters' jobs");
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
		context.getInput().pressKey(com.mayhem.client.AugmentKeys.STATUS);
		context.waitForScreen(com.mayhem.client.screen.BossDetailScreen.class);
		context.waitTicks(3);
		context.getInput().pressKey(com.mayhem.client.AugmentKeys.STATUS);
		context.waitTicks(3);
		require(context.computeOnClient(mc -> mc.gui.screen() == null && com.mayhem.client.raid.TopView.active() && !mc.mouseHandler.isMouseGrabbed()), "H opens and closes the details in the fight");
		context.getInput().setCursorPos(960, 200);
		context.waitTicks(3);
		com.mayhem.raid.boss.FlightTestAccess.tail(false);
		RaidClientGameTest.HEARD.clear();
		context.getInput().pressKey(com.mayhem.client.AugmentKeys.ACTIVE[1]);
		context.waitTicks(52);
		RaidClientGameTest.gap("raid.ender_dragon.rush_ready_1", "raid.ender_dragon.rush_1", 24);
		require(RaidClientGameTest.audible("raid.ender_dragon.rush_2"), "layers of the rush, " + RaidClientGameTest.HEARD);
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
		// 한 tick에 7칸 넘게 움직이므로 프레임 사이도 이어져야 한다
		require(context.computeOnClient(mc -> {
			var path = mc.player.getAttached(com.mayhem.raid.BossFlight.STATE).path();
			var a = com.mayhem.client.raid.FlightView.at(mc.player, 0);
			var b = com.mayhem.client.raid.FlightView.at(mc.player, 0.5F);
			var c = com.mayhem.client.raid.FlightView.at(mc.player, 1);
			double pace = path.from().distanceTo(path.to()) / path.ticks();
			return Math.abs(a.distanceTo(b) - pace / 2) < 0.01 && Math.abs(b.distanceTo(c) - pace / 2) < 0.01;
		}), "drawn between ticks while it passes");
		context.waitTicks(6);
		context.takeScreenshot(TestScreenshotOptions.of("raid_dragon_pass"));
		require(hittable(world), "skills hit it while it passes");
		require(context.computeOnClient(mc -> mc.gameRenderer.mainCamera().position()).distanceTo(above) < 1, "the camera stays while it passes");
		context.waitFor(mc -> !com.mayhem.raid.BossFlight.flying(mc.player), 200);
		context.waitTicks(15);
		together(context, world, "after landing");
		require(context.computeOnClient(mc -> Math.abs(mc.player.getY() - centre.y)) < 0.6, "on the ground");
		RaidClientGameTest.music(context, "phase 1 music", 5, mc -> com.mayhem.client.raid.RaidMusic.audible(mc) && com.mayhem.client.raid.RaidMusic.phase() == 0);
		breath(context, world, "raid_dragon_breath_1");
		RaidClientGameTest.HEARD.clear();
		world.getServer().runOnServer(s -> {
			var me = s.getPlayerList().getPlayers().getFirst();
			me.setHealth(me.getMaxHealth() * 0.4F);
		});
		RaidClientGameTest.music(context, "phase 2 music", 8, mc -> com.mayhem.client.raid.RaidMusic.phase() == 1);
		require(context.computeOnClient(mc -> com.mayhem.client.raid.RaidMusic.interruptions()) == 0, "the music never stops");
		context.waitFor(mc -> com.mayhem.client.raid.TopView.active() && !mc.player.getAttached(com.mayhem.raid.BossBody.ACTION)
				.holdsFacing(mc.level.getGameTime()), 100);
		RaidClientGameTest.HEARD.clear();
		context.waitTicks(40);
		require(RaidClientGameTest.audible("raid.ender_dragon.flap") && !RaidClientGameTest.audible("raid.ender_dragon.step"),
				"flies instead of walking, " + RaidClientGameTest.HEARD);
		breath(context, world, "raid_dragon_breath_2");
		world.getServer().runOnServer(s -> {
			com.mayhem.command.MayhemCommand.resetGame(s);
			com.mayhem.raid.RaidState.get(s).setSettings(d);
			com.mayhem.game.GameState.get(s).setBossRaid(false);
			s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "mayhem bot remove Hunter");
		});
		context.waitFor(mc -> !com.mayhem.client.raid.TopView.boss() && mc.player.getScale() == 1, 100);
	}

	/** 토벌자 탑뷰: 기둥 꼭대기의 수정이 화면에 들어오고, 기둥 바로 뒤에 서도 가리지 않는다 */
	private static void crystals(ClientGameTestContext context, TestSingleplayerContext world) {
		world.getServer().runOnServer(s -> {
			var source = s.createCommandSourceStack();
			s.getCommands().performPrefixedCommand(source, "mayhem bot add Dragon");
			s.getCommands().performPrefixedCommand(source, "mayhem bot boss ender_dragon");
			com.mayhem.game.GameState.get(s).setBossRaid(true);
			var d = com.mayhem.raid.RaidSettings.DEFAULT;
			com.mayhem.raid.RaidState.get(s).setSettings(new com.mayhem.raid.RaidSettings(d.pickSeconds(), 5, d.fightSeconds(), d.collapseSeconds(), d.lives(),
					d.respawnSeconds(), d.startTokens(), d.startFragments(), d.healthPercent(), d.damagePercent()));
			com.mayhem.raid.RaidState.get(s).setChosenBoss(java.util.Optional.of(s.getPlayerList().getPlayerByName("Dragon").getUUID()));
			require(com.mayhem.command.MayhemCommand.doStartGame(s), "raid starts");
		});
		context.waitForScreen(com.mayhem.client.screen.RaidJobScreen.class);
		world.getServer().runOnServer(s -> {
			ServerPlayer me = s.getPlayerList().getPlayers().stream().filter(p -> !p.getPlainTextName().equals("Dragon")).findFirst().orElseThrow();
			require(com.mayhem.raid.RaidJobs.pick(me, com.mayhem.raid.RaidJobs.offered(me).getFirst()), "takes a job");
		});
		phase(context, world, com.mayhem.raid.RaidPhase.SEAL);
		phase(context, world, com.mayhem.raid.RaidPhase.FIGHT);
		RaidClientGameTest.sceneOver(context);
		context.waitTicks(3);
		context.getInput().pressKey(options -> options.keyTogglePerspective);
		context.getInput().pressKey(options -> options.keyTogglePerspective);
		var centre = world.getServer().computeOnServer(com.mayhem.raid.BossRaid::centre);
		// 기둥(11, -11)에서 남쪽으로 13칸
		stand(context, world, centre.add(11, 0, 2));
		var screen = context.computeOnClient(mc -> com.mayhem.client.raid.TopView.onScreen(mc, centre.add(11, 11, -11)));
		int[] size = context.computeOnClient(mc -> new int[] {mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(), mc.getWindow().getWidth()});
		context.takeScreenshot(TestScreenshotOptions.of("raid_hunter_crystal"));
		float tilt = context.computeOnClient(mc -> mc.gameRenderer.mainCamera().xRot());
		require(tilt < 50, "looks down at an angle, " + tilt);
		require(screen != null && screen.x > 0 && screen.x < size[0] && screen.y > size[1] * 0.1 && screen.y < size[1] * 0.9, "the crystal is on the screen, " + screen.x + " " + screen.y);
		world.getServer().runOnServer(s -> s.getPlayerList().getPlayers().stream().filter(p -> !p.getPlainTextName().equals("Dragon")).findFirst().orElseThrow()
				.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(com.mayhem.item.ModItems.ELEMENTAL_STAFF)));
		context.getInput().setCursorPos(screen.x * size[2] / size[0], screen.y * size[2] / size[0]);
		context.waitTicks(4);
		context.getInput().holdKeyFor(options -> options.keyUse, 27);
		context.takeScreenshot(TestScreenshotOptions.of("raid_hunter_staff"));
		require(context.computeOnClient(mc -> mc.player.getXRot()) < -30, "looks up at the crystal");
		require(context.computeOnClient(DragonClientGameTest::glowing), "a charged staff glows");
		// 아래에서 쏜 것이 기둥 윗면의 테두리에 막히지 않는다
		context.waitFor(mc -> !mc.level.getEntitiesOfClass(com.mayhem.raid.boss.DragonCrystal.class, mc.player.getBoundingBox().inflate(24),
				crystal -> crystal.hits() < com.mayhem.raid.boss.DragonCrystal.MAX_HITS).isEmpty(), 40);
		require(!context.computeOnClient(DragonClientGameTest::glowing), "no longer after the shot");
		// 기둥의 북쪽에 붙어 선다
		stand(context, world, centre.add(11, 0, -14.3));
		// 기둥이 앞을 막아도 카메라는 그대로이고, 막는 블록만 화면에서 빠진다(블록은 그대로 있다)
		int[] walls = context.computeOnClient(mc -> {
			var camera = mc.gameRenderer.mainCamera();
			require(camera.xRot() < 50 && camera.position().distanceTo(mc.player.position()) > 20, "the camera stays put behind a pillar, " + camera.xRot());
			var from = mc.player.position().add(0, 1.6, 0);
			int[] count = new int[2];
			for (double k = 0; k < 1; k += 0.01) {
				var pos = net.minecraft.core.BlockPos.containing(from.lerp(camera.position(), k));
				if (!mc.level.getBlockState(pos).getCollisionShape(mc.level, pos).isEmpty()) {
					count[com.mayhem.client.raid.Cutaway.hides(pos) ? 0 : 1]++;
				}
			}
			return count;
		});
		require(walls[0] > 0 && walls[1] == 0, "nothing hides me behind a pillar, " + walls[0] + " " + walls[1]);
		context.takeScreenshot(TestScreenshotOptions.of("raid_hunter_pillar"));
		var pillar = context.computeOnClient(mc -> net.minecraft.core.BlockPos.containing(centre.add(11, 6, -11)));
		require(context.computeOnClient(mc -> com.mayhem.client.raid.Cutaway.hides(pillar)), "the pillar is cut away");
		context.getInput().pressKey(options -> options.keyTogglePerspective);
		context.waitTicks(2);
		require(!context.computeOnClient(mc -> com.mayhem.client.raid.Cutaway.hides(pillar)), "and back in first person");
		world.getServer().runOnServer(s -> {
			com.mayhem.command.MayhemCommand.resetGame(s);
			com.mayhem.game.GameState.get(s).setBossRaid(false);
			com.mayhem.raid.RaidState.get(s).setSettings(com.mayhem.raid.RaidSettings.DEFAULT);
			s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "mayhem bot remove Dragon");
		});
		context.waitTicks(5);
	}

	private static boolean glowing(net.minecraft.client.Minecraft minecraft) {
		return !minecraft.level.getEntitiesOfClass(com.mayhem.fx.SkillFx.class, minecraft.player.getBoundingBox().inflate(4),
				fx -> fx.kind().startsWith(com.mayhem.item.StaffItem.READY)).isEmpty();
	}

	private static void stand(ClientGameTestContext context, TestSingleplayerContext world, net.minecraft.world.phys.Vec3 at) {
		world.getServer().runOnServer(s -> {
			var me = s.getPlayerList().getPlayers().stream().filter(p -> !p.getPlainTextName().equals("Dragon")).findFirst().orElseThrow();
			me.connection.teleport(at.x, at.y, at.z, 180, 0);
		});
		context.waitTicks(40);
	}

	/** 두 번 할퀸 뒤 자기 화면에서도 뒤로 떠올라 물러나고, 입에서 뿜은 숨결이 서 있던 자리부터 깔린다 */
	private static void breath(ClientGameTestContext context, TestSingleplayerContext world, String shot) {
		context.waitTicks(65);
		var stood = context.computeOnClient(mc -> mc.player.position());
		context.getInput().setCursorPos(960, 300);
		context.waitTicks(3);
		context.getInput().holdMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
		context.waitFor(mc -> acting(mc, "dragon_inhale"), 80);
		context.getInput().releaseMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
		context.waitFor(mc -> acting(mc, com.mayhem.raid.boss.EnderDragon.BREATH), 30);
		double back = context.computeOnClient(mc -> mc.player.position()).distanceTo(stood);
		require(back > 6 && back < 9.5, "glides back before it breathes, " + back);
		together(context, world, "after gliding back");
		context.waitTicks(16);
		context.takeScreenshot(TestScreenshotOptions.of(shot));
		context.waitTicks(70);
	}

	private static boolean acting(net.minecraft.client.Minecraft minecraft, String name) {
		var action = minecraft.player.getAttached(com.mayhem.raid.BossBody.ACTION);
		return action != null && action.name().equals(name);
	}

	/** 겹치는 소리마다 이벤트가 있고, 가리키는 바닐라 음원이 모두 있는지(없는 음원은 게임이 경고만 하고 뺀다) */
	private static void sounds(net.minecraft.client.Minecraft minecraft) {
		java.util.List<String> missing = new java.util.ArrayList<>();
		java.util.Map<String, Integer> files = new java.util.HashMap<>();
		try (var reader = minecraft.getResourceManager().getResourceOrThrow(com.mayhem.Mayhem.id("sounds.json")).openAsReader()) {
			com.google.gson.JsonParser.parseReader(reader).getAsJsonObject().entrySet()
					.forEach(entry -> files.put(entry.getKey(), entry.getValue().getAsJsonObject().getAsJsonArray("sounds").size()));
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		java.util.List<net.minecraft.resources.Identifier> ids = new java.util.ArrayList<>(java.util.List.of(
				com.mayhem.Mayhem.id("raid.ender_dragon.step"), com.mayhem.Mayhem.id("raid.ender_dragon.flap"), com.mayhem.Mayhem.id("raid.ender_dragon.core_hum")));
		for (String name : com.mayhem.raid.boss.DragonSounds.names()) {
			for (int i = 0; i < com.mayhem.raid.boss.DragonSounds.delays(name).length; i++) {
				ids.add(com.mayhem.raid.boss.DragonSounds.event(name, i));
			}
		}
		// 물 스킬도 바닐라 음원을 겹친다
		ids.addAll(com.mayhem.combat.Hydromancer.soundIds());
		for (var id : ids) {
			var event = minecraft.getSoundManager().getSoundEvent(id);
			if (event == null || event.getWeight() != files.get(id.getPath())) {
				missing.add(id + " " + (event == null ? "none" : event.getWeight() + "/" + files.get(id.getPath())));
			}
		}
		require(missing.isEmpty(), "layered sounds, " + missing);
	}

	/** 이름이 있는 보스 기술은 모두 아이콘이 있어야 한다: 스킬 칸에 없는 것(용의 숨결)도 킬로그와 결과 화면에 나온다 */
	private static void icons(net.minecraft.client.Minecraft minecraft) {
		java.util.List<String> missing = new java.util.ArrayList<>();
		try (var reader = minecraft.getResourceManager().getResourceOrThrow(com.mayhem.Mayhem.id("lang/en_us.json")).openAsReader()) {
			com.google.gson.JsonParser.parseReader(reader).getAsJsonObject().keySet().forEach(key -> {
				String skill = key.startsWith("boss.skill.") ? key.substring("boss.skill.".length()) : ".";
				if (!skill.contains(".") && minecraft.getResourceManager()
						.getResource(com.mayhem.client.raid.RaidHud.skillIcon(skill).withPath(p -> "textures/gui/sprites/" + p + ".png")).isEmpty()) {
					missing.add(skill);
				}
			});
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		require(missing.isEmpty(), "boss skill icons, missing " + missing);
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
