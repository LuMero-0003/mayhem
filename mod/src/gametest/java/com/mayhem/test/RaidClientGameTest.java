package com.mayhem.test;

import com.mayhem.raid.Arena;
import com.mayhem.raid.RaidDimension;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/** 보스전 클라이언트·실제 월드 검증. GameTest 서버는 모드 차원을 만들지 않아 차원 확인은 여기서 한다. */
public class RaidClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		RaidMixerTest.run();
		context.runOnClient(mc -> songs(mc, "siege_giant", 3));
		context.runOnClient(mc -> songs(mc, "ender_dragon", 2));
		context.runOnClient(RaidClientGameTest::sounds);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			require(world.getServer().computeOnServer(s -> RaidDimension.level(s) != null), "arena dimension exists");
			require(world.getServer().computeOnServer(s -> RaidDimension.level(s).getBlockState(new BlockPos(0, 64, 0)).isAir()),
					"arena dimension is empty");
			showArena(context, world);
			raid(context, world);
			hunter(context, world);
			wholeRound(context, world);
		}
	}

	/** 실제 전용 차원에 전투맵을 놓고 예고·탑뷰·보스 모델을 확인한다. 모양을 찍어 보는 단계는 새로 다듬을 때만 넣는다(2026-12-26에 뺌) */
	private static void showArena(ClientGameTestContext context, TestSingleplayerContext world) {
		var canyon = com.mayhem.Mayhem.id("canyon");
		boolean[] placed = new boolean[2];
		world.getServer().runOnServer(s -> Arena.place(s, canyon, 1, ok -> {
			placed[0] = true;
			placed[1] = ok;
		}));
		context.waitFor(mc -> placed[0], 400);
		require(placed[1], "canyon placed in the arena dimension");
		watch(world);
		telegraphs(context, world);
		topView(context, world);
		model(context, world);
		boolean[] cleared = new boolean[1];
		world.getServer().runOnServer(s -> {
			ServerPlayer player = s.getPlayerList().getPlayers().getFirst();
			player.teleportTo(s.overworld(), 0.5, 100, 0.5, Set.of(), 0F, 0F, true);
			Arena.clear(s, 1, () -> cleared[0] = true);
		});
		context.waitFor(mc -> cleared[0], 400);
	}

	/** 예고: 구덩이 계단 위에 네 모양을 띄운다. 끝나면 스스로 사라진다. */
	private static void telegraphs(ClientGameTestContext context, TestSingleplayerContext world) {
		world.getServer().runOnServer(s -> {
			var level = Arena.level(s);
			var at = net.minecraft.world.phys.Vec3.atBottomCenterOf(Arena.origin(1).offset(48, 12, 48));
			var damage = com.mayhem.raid.Telegraph.Kind.DAMAGE;
			show(level, com.mayhem.raid.Telegraph.Shape.CIRCLE, at.add(-10, 0, 0), 0, 5, 0, damage);
			show(level, com.mayhem.raid.Telegraph.Shape.RING, at.add(10, 0, 0), 0, 6, 3, com.mayhem.raid.Telegraph.Kind.SPECIAL);
			show(level, com.mayhem.raid.Telegraph.Shape.CONE, at, 180, 6, 100, damage);
			show(level, com.mayhem.raid.Telegraph.Shape.LINE, at.add(-8, 0, 8), -90, 16, 3, com.mayhem.raid.Telegraph.Kind.TASK);
		});
		context.waitFor(mc -> com.mayhem.client.raid.TelegraphRenderer.count() == 4, 40);
		context.waitFor(mc -> com.mayhem.client.raid.TelegraphRenderer.count() == 0, 60);
	}

	/** 탑뷰: 보스가 되면 커서가 풀리고 카메라가 위로, 화면을 열면 누름이 멈추고, 끝나면 1인칭으로 */
	private static void topView(ClientGameTestContext context, TestSingleplayerContext world) {
		world.getServer().runOnServer(s -> {
			ServerPlayer player = s.getPlayerList().getPlayers().getFirst();
			player.setGameMode(GameType.SURVIVAL);
			player.setAttached(com.mayhem.raid.BossBody.BOSS, com.mayhem.Mayhem.id("siege_giant"));
			var at = Arena.ground(Arena.level(s), Arena.origin(1).offset(48, 12, 48));
			player.teleportTo(Arena.level(s), at.x, at.y, at.z, Set.of(), 0F, 0F, true);
		});
		context.waitFor(mc -> com.mayhem.client.raid.TopView.active() && !mc.mouseHandler.isMouseGrabbed(), 60);
		context.waitTicks(25);
		context.runOnClient(mc -> {
			var camera = mc.gameRenderer.mainCamera();
			require(Math.abs(camera.position().y - mc.player.getY() - 30) < 0.2, "camera 30 above, got " + (camera.position().y - mc.player.getY()));
			require(Math.abs(camera.xRot() - 60) < 0.01 && camera.isDetached(), "looks down 60 degrees");
		});
		// 화면 위쪽(북쪽)을 가리키면 그쪽을 보고, W는 화면 위로 간다
		context.getInput().setCursorPos(960, 300);
		context.waitTicks(4);
		double[] start = new double[3];
		context.runOnClient(mc -> {
			var cursor = com.mayhem.client.raid.TopView.cursor(mc);
			require(cursor.z < mc.player.getZ() - 3 && Math.abs(cursor.x - mc.player.getX()) < 0.5, "cursor to the north, got " + cursor);
			require(com.mayhem.client.raid.TopView.roundTrip(mc) < 1, "a point in the world is drawn under the cursor, off by " + com.mayhem.client.raid.TopView.roundTrip(mc));
			require(Math.abs(net.minecraft.util.Mth.wrapDegrees(mc.player.getYRot() - 180)) < 10, "faces the cursor, got " + mc.player.getYRot());
			start[0] = mc.player.getX();
			start[1] = mc.player.getZ();
		});
		context.getInput().setCursorPos(1500, 540);
		context.waitTicks(3);
		context.getInput().holdKeyFor(options -> options.keyUp, 10);
		context.runOnClient(mc -> require(mc.player.getZ() < start[1] - 1 && Math.abs(mc.player.getX() - start[0]) < 0.6,
				"W goes up the screen while facing east, moved " + (mc.player.getX() - start[0]) + ", " + (mc.player.getZ() - start[1])));
		context.takeScreenshot(TestScreenshotOptions.of("raid_top_view"));
		context.getInput().holdKey(options -> options.keyAttack);
		context.waitTicks(3);
		require(context.computeOnClient(mc -> com.mayhem.client.raid.TopView.attacking()), "attack held");
		context.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.ChatScreen("", false)));
		context.waitTicks(3);
		require(!context.computeOnClient(mc -> com.mayhem.client.raid.TopView.attacking()), "a screen stops the attack");
		context.getInput().releaseKey(options -> options.keyAttack);
		context.runOnClient(mc -> mc.gui.setScreen(null));
		context.waitTicks(2);
		require(context.computeOnClient(mc -> !mc.mouseHandler.isMouseGrabbed()), "cursor still free after closing a screen");
		world.getServer().runOnServer(s -> s.getPlayerList().getPlayers().getFirst().removeAttached(com.mayhem.raid.BossBody.BOSS));
		context.waitFor(mc -> !com.mayhem.client.raid.TopView.boss() && mc.options.getCameraType().isFirstPerson(), 60);
	}

	/** 보스가 된 봇은 스킨 대신 보스 모델로 보인다. 모델과 부위 판정이 같은 뼈대를 쓴다. */
	private static void model(ClientGameTestContext context, TestSingleplayerContext world) {
		var body = com.mayhem.raid.BossBody.BOSS;
		watch(world);
		world.getServer().runOnServer(s -> {
			s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "mayhem bot add Model");
			ServerPlayer bot = s.getPlayerList().getPlayerByName("Model");
			var at = Arena.ground(Arena.level(s), Arena.origin(1).offset(48, 12, 48));
			bot.teleportTo(Arena.level(s), at.x, at.y, at.z, Set.of(), 160F, 0F, true);
			bot.setYBodyRot(160F);
		});
		context.waitTicks(15);
		context.runOnClient(mc -> require(!(renderer(mc) instanceof com.mayhem.client.raid.BossRenderer), "a normal player keeps the skin"));
		world.getServer().runOnServer(s -> {
			ServerPlayer bot = s.getPlayerList().getPlayerByName("Model");
			bot.setAttached(body, com.mayhem.Mayhem.id("siege_giant"));
			bot.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE).setBaseValue(6.4);
		});
		context.waitTicks(15);
		context.runOnClient(mc -> require(renderer(mc) instanceof com.mayhem.client.raid.BossRenderer, "the boss has its own model"));
		// 부위 판정과 모델이 같은 뼈대를 쓰는지
		context.runOnClient(mc -> {
			var model = (com.mayhem.client.raid.SiegeGiantModel) ((com.mayhem.client.raid.BossRenderer) renderer(mc)).getModel();
			require(model.mismatched().isEmpty(), "the rig matches the geometry: " + model.mismatched());
			// 핵은 크기가 그대로이고 초록 결정의 밝기만 변한다
			var state = ((com.mayhem.client.raid.BossRenderer) renderer(mc)).createRenderState();
			float dim = 1;
			float bright = 0;
			for (int age = 0; age < 80; age++) {
				state.ageInTicks = age;
				model.setupAnim(state);
				var core = model.root().getChild("hips").getChild("torso").getChild("core");
				require(core.xScale == 1 && core.yScale == 1 && core.zScale == 1, "the core keeps its size, " + core.xScale);
				float light = com.mayhem.client.raid.BossRenderer.coreBrightness(state);
				dim = Math.min(dim, light);
				bright = Math.max(bright, light);
			}
			require(dim < 0.6F && bright > 0.95F && bright <= 1, "the core pulses, " + dim + " to " + bright);
			for (int stage = 0; stage < 3; stage++) {
				require(mc.getResourceManager().getResource(com.mayhem.Mayhem.id("textures/entity/boss/siege_giant_core_" + stage + ".png")).isPresent(),
						"core light of stage " + stage);
			}
			var bot = mc.level.players().stream().filter(p -> p != mc.player).findFirst().orElseThrow();
			var facing = net.minecraft.world.phys.Vec3.directionFromRotation(0, bot.yBodyRot);
			var side = new net.minecraft.world.phys.Vec3(facing.z, 0, -facing.x).scale(3.4).add(bot.position()).add(0, 4.5, 0);
			var hit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(mc.player, side.add(facing.scale(8)), side,
					new net.minecraft.world.phys.AABB(side, side), e -> true, 100);
			require(hit != null && hit.getEntity() == bot, "the crosshair finds the arm");
		});
		world.getServer().runOnServer(s -> s.getPlayerList().getPlayerByName("Model").setAttached(body, com.mayhem.Mayhem.id("ender_dragon")));
		context.waitTicks(5);
		context.runOnClient(mc -> {
			var model = (com.mayhem.client.raid.RigModel) ((com.mayhem.client.raid.BossRenderer) renderer(mc)).getModel();
			require(model.mismatched().isEmpty(), "the dragon's rig matches its geometry: " + model.mismatched());
		});
		require(context.computeOnClient(mc -> com.mayhem.client.fx.DamageNumbers.zoom(false, mc.player.getEyePosition())) == 1F, "normal numbers for hunters");
		world.getServer().runOnServer(s -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "mayhem bot remove Model"));
	}

	private static Object renderer(net.minecraft.client.Minecraft mc) {
		var bot = mc.level.players().stream().filter(p -> p != mc.player).findFirst().orElseThrow();
		return mc.getEntityRenderDispatcher().getRenderer(bot);
	}

	/** 봇 한 명을 상대로 한 진짜 판: 보스 클라이언트에서 스킬을 쓰고, 돌진이 끊기거나 되돌아가지 않는지 본다 */
	private static void raid(ClientGameTestContext context, TestSingleplayerContext world) {
		world.getServer().runOnServer(s -> {
			s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "mayhem bot add Hunter");
			com.mayhem.game.GameState.get(s).setBossRaid(true);
			com.mayhem.raid.RaidState.get(s).setChosenBoss(java.util.Optional.of(s.getPlayerList().getPlayers().getFirst().getUUID()));
			require(com.mayhem.command.MayhemCommand.doStartGame(s), "raid starts");
		});
		// 보스는 고르는 창에서 직접 고른다
		context.waitForScreen(com.mayhem.client.screen.BossPickScreen.class);
		context.waitTicks(5);
		context.takeScreenshot(TestScreenshotOptions.of("raid_pick"));
		chooseGiant(context);
		phase(context, world, com.mayhem.raid.RaidPhase.JOBS);
		// 토벌대가 직업을 고르는 동안 자기 보스의 설명창이 저절로 한 번 뜨고, H로 닫고 다시 연다
		for (int i = 0; i < 2; i++) {
			context.waitForScreen(com.mayhem.client.screen.BossDetailScreen.class);
			context.waitTicks(2);
			if (i == 0) {
				var shot = context.takeScreenshot(TestScreenshotOptions.of("raid_boss_detail"));
				require(orange(shot) > 0, "the giant has a third phase");
			}
			context.getInput().pressKey(com.mayhem.client.AugmentKeys.STATUS);
			context.waitTicks(3);
			require(context.computeOnClient(mc -> mc.gui.screen() == null), "H closes the boss details");
			if (i == 0) {
				context.getInput().pressKey(com.mayhem.client.AugmentKeys.STATUS);
			}
		}
		botJob(context, world);
		context.waitFor(mc -> com.mayhem.client.raid.RaidHud.state().phase() == com.mayhem.raid.RaidPhase.SEAL, 60);
		sceneOver(context);
		context.waitTicks(5);
		require(context.computeOnClient(mc -> mc.gui.screen() == null && com.mayhem.client.raid.RaidHud.hasDetail()), "the details do not open twice");
		// 봉인: 키를 누르고 커서를 돌려도 꼼짝하지 않는다
		float[] yaw = {context.computeOnClient(mc -> mc.player.getYRot())};
		float fov = context.computeOnClient(mc -> mc.gameRenderer.mainCamera().getFov());
		still(context, "sealed", () -> {
			context.getInput().setCursorPos(1700, 900);
			context.getInput().holdKeyFor(options -> options.keyUp, 8);
			context.getInput().setCursorPos(200, 200);
			context.getInput().holdKeyFor(options -> options.keyJump, 8);
		});
		require(context.computeOnClient(mc -> mc.player.getYRot()) == yaw[0], "the sealed boss does not turn");
		require(!guide(context, com.mayhem.client.raid.RaidGuide::showsMove), "nothing to learn while sealed");
		context.takeScreenshot(TestScreenshotOptions.of("raid_seal_boss"));
		world.getServer().runOnServer(s -> {
			ServerPlayer hunter = s.getPlayerList().getPlayerByName("Hunter");
			com.mayhem.raid.BossRaid.ready(hunter);
		});
		phase(context, world, com.mayhem.raid.RaidPhase.FIGHT);
		context.waitTicks(5);
		context.takeScreenshot(TestScreenshotOptions.of("raid_seal_break"));
		context.waitFor(mc -> com.mayhem.client.raid.TopView.active() && mc.player.getScale() > 6, 200);
		context.waitTicks(20);
		require(guide(context, com.mayhem.client.raid.RaidGuide::showsMove), "the boss is told how to move");
		require(context.computeOnClient(mc -> mc.level.players().stream().filter(p -> com.mayhem.client.raid.HunterBars.visible(mc, p)).count()) == 1, "a health bar over the hunter");
		require(context.computeOnClient(mc -> mc.level.players().stream().filter(p -> p != mc.player)
				.allMatch(p -> mc.getEntityRenderDispatcher().extractEntity(p, 1).nameTag == null)), "the bar replaces the name tag");
		context.takeScreenshot(TestScreenshotOptions.of("raid_boss_move"));
		// 주먹: 걷다가 때려도 휘두르는 동안 제자리이고 화면이 당겨지지 않는다
		context.getInput().setCursorPos(960, 300);
		context.getInput().holdKey(options -> options.keyRight);
		context.waitTicks(4);
		context.getInput().holdKey(options -> options.keyAttack);
		context.waitFor(mc -> com.mayhem.client.raid.TopView.held(), 20);
		context.getInput().releaseKey(options -> options.keyAttack);
		context.waitTicks(1);
		still(context, "punching", () -> context.waitTicks(6));
		require(Math.abs(context.computeOnClient(mc -> mc.gameRenderer.mainCamera().getFov()) - fov) < 0.01, "same field of view while rooted");
		context.getInput().releaseKey(options -> options.keyRight);
		require(!guide(context, com.mayhem.client.raid.RaidGuide::showsMove), "gone after walking");
		context.waitTicks(20);

		context.getInput().setCursorPos(1700, 540);
		context.waitTicks(4);
		double[] x = {context.computeOnClient(mc -> mc.player.getX())};
		double start = x[0];
		HEARD.clear();
		context.getInput().pressKey(com.mayhem.client.AugmentKeys.ACTIVE[0]);
		context.waitTicks(27);
		context.takeScreenshot(TestScreenshotOptions.of("raid_giant_charge"));
		StringBuilder steps = new StringBuilder();
		for (int i = 0; i < 26; i++) {
			context.waitTicks(1);
			double now = context.computeOnClient(mc -> mc.player.getX());
			double step = now - x[0];
			steps.append(String.format(java.util.Locale.ROOT, "%.2f ", step));
			require(step > -0.6 && step < 3, "charge steps " + steps);
			x[0] = now;
		}
		com.mayhem.Mayhem.LOGGER.info("Charge steps on the boss client: {}", steps);
		require(Math.abs(x[0] - start - 25) < 1.5, "charged 25 blocks, moved " + (x[0] - start) + ": " + steps);
		double server = world.getServer().computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getX());
		require(Math.abs(server - x[0]) < 0.5, "server agrees, " + server + " and " + x[0]);
		gap("skill.giant_charge", "skill.giant_charge_run", 18);
		require(audible("skill.giant_charge_step") && heard("skill.giant_charge_step").size() == 5, "pounding feet, " + HEARD);
		HEARD.clear();

		context.getInput().setCursorPos(300, 540);
		context.waitTicks(4);
		context.getInput().pressKey(com.mayhem.client.AugmentKeys.ACTIVE[1]);
		context.waitTicks(30);
		context.takeScreenshot(TestScreenshotOptions.of("raid_giant_upheaval"));
		upheavalSounds(1);
		// 앞에 쌓은 벽: 한 번에 부서지고, 10개가 넘으니 갑옷도 한 겹
		world.getServer().runOnServer(s -> {
			ServerPlayer boss = s.getPlayerList().getPlayers().getFirst();
			BlockPos.betweenClosed(boss.blockPosition().offset(-7, 1, -1), boss.blockPosition().offset(-5, 3, 1)).forEach(pos -> {
				if (boss.level().getBlockState(pos).canBeReplaced()) {
					boss.level().setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState());
				}
			});
		});
		HEARD.clear();
		context.getInput().holdKey(options -> options.keyAttack);
		context.waitTicks(17);
		context.takeScreenshot(TestScreenshotOptions.of("raid_giant_fist"));
		context.waitTicks(89);
		context.getInput().releaseKey(options -> options.keyAttack);
		gap("skill.giant_swing", "skill.giant_fist", 9);
		require(heard("skill.giant_wall_break").size() == 1 && audible("skill.giant_armor"), "one crash of the wall and a layer of armor, " + HEARD);
		// 세 번째는 내려찍기: 준비음은 여기서도 0.45초 뒤 타격으로 이어진다
		require(audible("skill.giant_slam") && audible("skill.giant_slam_low"), "the third hit is the slam, " + HEARD);
		long slam = heard("skill.giant_slam").getFirst().tick();
		require(heard("skill.giant_swing").stream().anyMatch(note -> Math.abs(slam - note.tick() - 9) <= 1), "the swing leads into the slam, " + HEARD);
		context.waitTicks(20);
		HEARD.clear();
		context.getInput().pressKey(com.mayhem.client.AugmentKeys.ACTIVE[2]);
		context.waitTicks(40);
		gap("skill.giant_throw", "skill.giant_boulder", 28);
		require(heard("raid.telegraph").isEmpty(), "no warning for the boss");
		leap(context, world);
		world.getServer().runOnServer(s -> com.mayhem.command.MayhemCommand.resetGame(s));
		context.waitFor(mc -> !com.mayhem.client.raid.TopView.boss() && mc.player.getScale() == 1, 100);
		world.getServer().runOnServer(s -> {
			com.mayhem.game.GameState.get(s).setBossRaid(false);
			s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "mayhem bot remove Hunter");
		});
	}

	/** 갈래 수와 관계없이 한 벌만: 치켜듦, 박음, 솟는 동안 네 번 */
	private static void upheavalSounds(int lanes) {
		for (var expected : java.util.Map.of("skill.giant_upheaval_cast", 1, "skill.giant_upheaval_hit", 1, "skill.giant_upheaval", 4,
				"skill.giant_gravel", 4).entrySet()) {
			require(audible(expected.getKey()) && heard(expected.getKey()).size() == expected.getValue(),
					lanes + " lanes, " + expected + ", heard " + heard(expected.getKey()));
		}
	}

	/** 점프 키: 뛰는 대신 도약 스킬. 움츠리는 동안 제자리, 높이 솟아 커서 자리에 내리고, 쿨다운 중에는 꿈쩍하지 않는다 */
	private static void leap(ClientGameTestContext context, TestSingleplayerContext world) {
		HEARD.clear();
		context.getInput().setCursorPos(1200, 540);
		context.waitTicks(4);
		var from = context.computeOnClient(mc -> mc.player.position());
		var aim = context.computeOnClient(com.mayhem.client.raid.TopView::cursor);
		double range = Math.min(14, Math.hypot(aim.x - from.x, aim.z - from.z));
		context.getInput().pressKey(options -> options.keyJump);
		double top = 0;
		StringBuilder path = new StringBuilder();
		for (int i = 0; i < 34; i++) {
			context.waitTicks(1);
			var at = context.computeOnClient(mc -> mc.player.position());
			path.append(String.format(java.util.Locale.ROOT, "%.1f/%.1f ", at.x - from.x, at.y - from.y));
			top = Math.max(top, at.y - from.y);
			if (i == 12) {
				require(at.distanceTo(from) < 0.3, "crouches first, " + path);
				context.takeScreenshot(TestScreenshotOptions.of("raid_giant_leap_crouch"));
			} else if (i == 20 || i == 27) {
				context.takeScreenshot(TestScreenshotOptions.of("raid_giant_leap_" + i));
			}
		}
		com.mayhem.Mayhem.LOGGER.info("Leap on the boss client: {}", path);
		require(top > 11, "leaps high, " + path);
		var landed = context.computeOnClient(mc -> mc.player.position());
		require(Math.abs(landed.x - from.x - range) < 1.5 && Math.abs(landed.y - from.y) < 2.1, "lands at the cursor " + range + " away, " + path);
		var server = world.getServer().computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().position());
		require(server.distanceTo(landed) < 0.5, "server agrees, " + server + " and " + landed);
		gap("skill.giant_leap", "skill.giant_slam", 10);
		context.getInput().holdKeyFor(options -> options.keyJump, 6);
		require(context.computeOnClient(mc -> mc.player.getY()) - landed.y < 0.1, "no ordinary jump");
	}

	/** 보스 카드 → 직업 카드 3장 → 다시 뽑기 → 고르기 → 토벌대가 고른 카드 */
	private static void chooseJob(ClientGameTestContext context, TestSingleplayerContext world) {
		context.waitForScreen(com.mayhem.client.screen.RaidJobScreen.class);
		context.waitTicks(10);
		require(context.computeOnClient(mc -> mc.gui.screen().children().isEmpty()), "the boss card alone at first");
		context.takeScreenshot(TestScreenshotOptions.of("raid_job_reveal"));
		context.waitFor(mc -> !mc.gui.screen().children().isEmpty(), 80);
		var before = context.computeOnClient(mc -> com.mayhem.client.raid.RaidHud.jobs().offered().stream().map(card -> card.id()).toList());
		context.clickScreenButton("Redraw 2");
		context.waitFor(mc -> com.mayhem.client.raid.RaidHud.jobs().offered().stream().noneMatch(card -> before.contains(card.id())), 40);
		context.waitTicks(3);
		var job = context.computeOnClient(mc -> com.mayhem.client.raid.RaidHud.jobs().offered().get(1).id());
		require(context.computeOnClient(mc -> mc.gui.screen().children().stream().anyMatch(child ->
				child instanceof net.minecraft.client.gui.components.Button button && button.getMessage().getString().equals("Confirm") && !button.active)),
				"nothing to confirm yet");
		context.clickScreenButton(context.computeOnClient(mc -> com.mayhem.client.raid.RaidCards.jobName(job).getString()));
		context.waitTicks(2);
		context.takeScreenshot(TestScreenshotOptions.of("raid_job_pick"));
		context.clickScreenButton("Confirm");
		context.waitFor(mc -> com.mayhem.client.raid.RaidHud.jobs().offered().isEmpty(), 40);
		require(world.getServer().computeOnServer(s -> com.mayhem.raid.RaidJobs.id(s.getPlayerList().getPlayers().getFirst())).equals(java.util.Optional.of(job)),
				"the server gave " + job);
		context.waitTicks(3);
		context.takeScreenshot(TestScreenshotOptions.of("raid_party"));
		context.clickScreenButton("Close");
		context.waitTicks(3);
		require(context.computeOnClient(mc -> mc.gui.screen() == null), "the party window stays closed");
	}

	/** 봇 보스의 도약에 가운데에서 맞는다: 그 자리에서 기절하고, 풀릴 때까지 걸을 수 없다 */
	private static void crushed(ClientGameTestContext context, TestSingleplayerContext world) {
		double[] land = new double[2];
		world.getServer().runOnServer(s -> {
			var giant = s.getPlayerList().getPlayerByName("Giant");
			var me = s.getPlayerList().getPlayers().getFirst();
			var at = giant.position().add(9, 0, 0);
			land[0] = at.x - 1;
			land[1] = at.z;
			me.teleportTo(giant.level(), at.x, at.y, at.z, Set.of(), 90F, 0F, true);
			me.setHealth(me.getMaxHealth());
			// 직업은 무작위다: 암살자의 회피를 끈다
			me.getAttribute(com.mayhem.augment.ModAttributes.DODGE).setBaseValue(-1);
			com.mayhem.raid.BossSkills.get("giant_leap").cast(giant, at.add(-1, 0, 0), 0);
		});
		context.waitTicks(10);
		context.takeScreenshot(TestScreenshotOptions.of("raid_leap_warning"));
		context.waitFor(mc -> mc.player.hasEffect(com.mayhem.combat.Stun.EFFECT), 30);
		context.waitTicks(22);
		double away = context.computeOnClient(mc -> Math.hypot(mc.player.getX() - land[0], mc.player.getZ() - land[1]));
		require(away < 3, "stunned on the spot, " + away);
		require(context.computeOnClient(mc -> com.mayhem.client.StunHud.remaining() > 0
				&& com.mayhem.client.fx.VisualCueManager.activeEffects().stream().anyMatch(id -> id.getPath().startsWith("skill/stunned"))), "the screen reels");
		context.takeScreenshot(TestScreenshotOptions.of("raid_leap_stunned"));
		still(context, "stunned", () -> context.getInput().holdKeyFor(options -> options.keyUp, 10));
		context.waitFor(mc -> !mc.player.hasEffect(com.mayhem.combat.Stun.EFFECT), 40);
	}

	/** 봇 보스의 돌진에 비껴 맞는다: 기절한 채 보스 앞으로 당겨져 끝까지 끌려간다(내 클라이언트에서 부드럽게) */
	private static void carried(ClientGameTestContext context, TestSingleplayerContext world) {
		double[] line = new double[3];
		world.getServer().runOnServer(s -> {
			var giant = s.getPlayerList().getPlayerByName("Giant");
			var me = s.getPlayerList().getPlayers().getFirst();
			var centre = Arena.ground(Arena.level(s), BlockPos.containing(com.mayhem.raid.BossRaid.centre(s)));
			giant.teleportTo(giant.level(), centre.x - 10, centre.y, centre.z, Set.of(), -90F, 0F, true);
			var at = Arena.ground(giant.level(), BlockPos.containing(centre.add(-4, 0, 3.5)));
			me.teleportTo(giant.level(), at.x, at.y, at.z, Set.of(), 90F, 0F, true);
			me.setHealth(me.getMaxHealth());
			line[0] = giant.getX();
			line[1] = giant.getZ();
			com.mayhem.raid.BossSkills.get("giant_charge").cast(giant, giant.position().add(20, 0, 0), 0);
		});
		context.waitFor(mc -> mc.player.hasEffect(com.mayhem.combat.Stun.EFFECT), 50);
		StringBuilder path = new StringBuilder();
		double nearest = 9;
		for (int i = 0; i < 8; i++) {
			context.waitTicks(1);
			var at = context.computeOnClient(mc -> mc.player.position());
			path.append(String.format(java.util.Locale.ROOT, "%.1f/%.1f ", at.x - line[0], at.z - line[1]));
			nearest = Math.min(nearest, Math.abs(at.z - line[1]));
		}
		context.takeScreenshot(TestScreenshotOptions.of("raid_carried"));
		com.mayhem.Mayhem.LOGGER.info("Carried on the hunter's client: {}", path);
		require(nearest < 2.6, "pulled in front of the giant, " + path);
		context.waitTicks(12);
		var end = context.computeOnClient(mc -> mc.player.position());
		require(Math.abs(end.x - line[0] - 27.2) < 2.5 && Math.abs(end.z - line[1]) < 2.6, "dropped where the charge ends, " + (end.x - line[0]) + "/" + (end.z - line[1]) + ": " + path);
		context.waitFor(mc -> !mc.player.hasEffect(com.mayhem.combat.Stun.EFFECT), 40);
	}

	/** 화면 가운데의 평균 밝기(0~255) */
	private static double brightness(java.nio.file.Path shot) {
		try {
			var image = javax.imageio.ImageIO.read(shot.toFile());
			long sum = 0;
			int count = 0;
			for (int x = image.getWidth() * 2 / 5; x < image.getWidth() * 3 / 5; x += 7) {
				for (int y = image.getHeight() / 4; y < image.getHeight() * 2 / 3; y += 7) {
					int rgb = image.getRGB(x, y);
					sum += ((rgb >> 16 & 255) + (rgb >> 8 & 255) + (rgb & 255)) / 3;
					count++;
				}
			}
			return (double) sum / count;
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	/** F5 두 번: 정면 카메라 대신 가까운 탑뷰. 커서 쪽을 보고, 커서 방향의 적을 때리고, 화면 기준으로 달린다. 한 번 더 누르면 1인칭 */
	private static void hunterView(ClientGameTestContext context, TestSingleplayerContext world) {
		context.getInput().pressKey(options -> options.keyTogglePerspective);
		context.waitTicks(2);
		require(!context.computeOnClient(mc -> com.mayhem.client.raid.HunterView.on()), "the back camera stays vanilla");
		context.getInput().pressKey(options -> options.keyTogglePerspective);
		context.waitTicks(3);
		require(context.computeOnClient(mc -> com.mayhem.client.raid.HunterView.on() && !mc.mouseHandler.isMouseGrabbed()), "top view with a free cursor");
		var camera = context.computeOnClient(mc -> mc.gameRenderer.mainCamera().position().subtract(mc.player.getEyePosition()));
		require(camera.y > 6 && camera.y < 10 && camera.length() < 14, "above me and near, " + camera);
		float tilt = context.computeOnClient(mc -> mc.gameRenderer.mainCamera().xRot());
		require(tilt < 50, "looks down at an angle, not from straight above, " + tilt);
		// 시야각이 넓어 커서가 지평선 너머에 있어도 나 자신이 아니라 그 방향을 가리킨다
		int fov = context.computeOnClient(mc -> mc.options.fov().get());
		context.runOnClient(mc -> mc.options.fov().set(110));
		context.getInput().setCursorPos(960, 4);
		context.waitTicks(5);
		var beyond = context.computeOnClient(mc -> com.mayhem.client.raid.TopView.cursor(mc).subtract(mc.player.position()));
		require(beyond.z < -20, "the horizon is north of me, " + beyond);
		context.runOnClient(mc -> mc.options.fov().set(fov));
		context.waitTicks(5);
		// 바로 오른쪽(동쪽)의 보스: 커서는 그 앞 바닥
		float[] health = new float[1];
		double[][] back = new double[2][];
		world.getServer().runOnServer(s -> {
			var giant = s.getPlayerList().getPlayerByName("Giant");
			var me = s.getPlayerList().getPlayers().stream().filter(p -> p != giant).findFirst().orElseThrow();
			back[0] = new double[] {giant.getX(), giant.getY(), giant.getZ()};
			back[1] = new double[] {me.getX(), me.getY(), me.getZ()};
			me.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
			me.getInventory().setItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_PLANKS, 8));
			giant.setPos(me.getX() + 4.6, me.getY(), me.getZ());
			health[0] = giant.getHealth();
		});
		context.getInput().pressKey(options -> options.keyHotbarSlots[0]);
		context.getInput().setCursorPos(1120, 600);
		context.waitTicks(20);
		float yaw = context.computeOnClient(mc -> net.minecraft.util.Mth.wrapDegrees(mc.player.getYRot()));
		require(Math.abs(yaw + 90) < 35, "faces the cursor, " + yaw);
		context.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(4);
		require(world.getServer().computeOnServer(s -> s.getPlayerList().getPlayerByName("Giant").getHealth()) < health[0], "hits the enemy towards the cursor");
		require(brightness(context.takeScreenshot(TestScreenshotOptions.of("raid_hunter_top"))) > 40, "no block covers the screen");
		world.getServer().runOnServer(s -> s.getPlayerList().getPlayerByName("Giant").setPos(back[0][0], back[0][1], back[0][2]));
		// 블록은 커서가 가리키는 바닥에
		context.getInput().pressKey(options -> options.keyHotbarSlots[1]);
		context.getInput().setCursorPos(775, 611);
		context.waitTicks(4);
		context.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(4);
		require(world.getServer().computeOnServer(s -> s.getPlayerList().getPlayers().stream()
				.anyMatch(p -> p.getInventory().getItem(1).is(net.minecraft.world.item.Items.OAK_PLANKS) && p.getInventory().getItem(1).getCount() == 7)), "places a block at the cursor");
		// 화면 위(북쪽)로 달린다: 동쪽을 보고 있어도
		context.getInput().setCursorPos(1500, 560);
		context.waitTicks(2);
		var from = context.computeOnClient(mc -> mc.player.position());
		context.getInput().holdKey(options -> options.keySprint);
		context.getInput().holdKey(options -> options.keyUp);
		context.waitTicks(8);
		boolean sprinting = context.computeOnClient(mc -> mc.player.isSprinting());
		context.getInput().releaseKey(options -> options.keyUp);
		context.getInput().releaseKey(options -> options.keySprint);
		var moved = context.computeOnClient(mc -> mc.player.position()).subtract(from);
		require(moved.z < -1 && Math.abs(moved.x) < 0.5 && sprinting, "runs up the screen, " + moved + " sprinting " + sprinting);
		context.getInput().pressKey(options -> options.keyTogglePerspective);
		context.waitTicks(3);
		require(context.computeOnClient(mc -> mc.options.getCameraType().isFirstPerson() && mc.mouseHandler.isMouseGrabbed()), "back to first person");
		context.getInput().pressKey(options -> options.keyHotbarSlots[0]);
		world.getServer().runOnServer(s -> {
			var giant = s.getPlayerList().getPlayerByName("Giant");
			var me = s.getPlayerList().getPlayers().stream().filter(p -> p != giant).findFirst().orElseThrow();
			me.connection.teleport(back[1][0], back[1][1], back[1][2], 0, 0);
			me.getInventory().setItem(1, net.minecraft.world.item.ItemStack.EMPTY);
			giant.setHealth(health[0]);
		});
		context.waitTicks(3);
	}

	/** 이번에는 봇이 보스, 나는 토벌대: 준비 키와 토벌대 화면, 관리자 보스전 탭 */
	static void hunter(ClientGameTestContext context, TestSingleplayerContext world) {
		world.getServer().runOnServer(s -> {
			s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "mayhem bot add Giant");
			var list = s.getPlayerList();
			var me = list.getPlayers().getFirst();
			list.op(me.nameAndId());
			list.sendPlayerPermissionLevel(me);
			com.mayhem.game.GameState.get(s).setBossRaid(true);
			com.mayhem.raid.RaidState.get(s).setChosenBoss(java.util.Optional.of(list.getPlayerByName("Giant").getUUID()));
		});
		context.waitTicks(5);
		context.getInput().pressKey(com.mayhem.client.AugmentKeys.ADMIN);
		context.waitForScreen(com.mayhem.client.screen.AdminScreen.class);
		context.clickScreenButton("Raid");
		context.waitTicks(3);
		context.takeScreenshot(TestScreenshotOptions.of("raid_admin"));
		context.runOnClient(mc -> mc.gui.screen().children().stream()
				.filter(w -> w instanceof net.minecraft.client.gui.components.EditBox)
				.map(w -> (net.minecraft.client.gui.components.EditBox) w).findFirst().orElseThrow().setValue("20"));
		context.clickScreenButton("Apply");
		context.waitTicks(5);
		require(world.getServer().computeOnServer(s -> com.mayhem.raid.RaidState.get(s).settings().pickSeconds()) == 20, "raid rules applied");
		context.runOnClient(mc -> mc.gui.setScreen(null));
		world.getServer().runOnServer(s -> {
			com.mayhem.raid.RaidState.get(s).setSettings(com.mayhem.raid.RaidSettings.DEFAULT);
			SCENES.clear();
			require(com.mayhem.command.MayhemCommand.doStartGame(s), "raid starts");
		});
		// 정해 둔 보스라 룰렛 없이 바로 이름이 나온다
		context.waitFor(mc -> "Giant".equals(com.mayhem.client.raid.BossRollOverlay.result()), 30);
		phase(context, world, com.mayhem.raid.RaidPhase.PICK);
		// 무작위일 때의 룰렛: 다 돌 때까지 결과가 없다
		context.runOnClient(mc -> com.mayhem.client.raid.BossRollOverlay.accept(new com.mayhem.network.RaidRollPayload(
				java.util.List.of("Giant", "Steve", mc.getUser().getName(), "Alex"), "Giant", true)));
		context.waitTicks(20);
		require(context.computeOnClient(mc -> com.mayhem.client.raid.BossRollOverlay.result()) == null, "still rolling");
		context.takeScreenshot(TestScreenshotOptions.of("raid_roll"));
		context.waitFor(mc -> "Giant".equals(com.mayhem.client.raid.BossRollOverlay.result()), 100);
		context.waitTicks(10);
		context.takeScreenshot(TestScreenshotOptions.of("raid_roll_result"));
		world.getServer().runOnServer(s ->
			require(com.mayhem.raid.BossRaid.pickBoss(s.getPlayerList().getPlayerByName("Giant"), com.mayhem.Mayhem.id("siege_giant")), "bot is the boss"));
		chooseJob(context, world);
		phase(context, world, com.mayhem.raid.RaidPhase.SEAL);
		context.waitFor(mc -> com.mayhem.client.raid.RaidHud.state().phase() == com.mayhem.raid.RaidPhase.SEAL, 60);
		sceneOver(context);
		context.waitTicks(3);
		require(context.computeOnClient(mc -> mc.gui.screen() == null), "nothing left to choose in the arena");
		require(context.computeOnClient(mc -> !com.mayhem.client.raid.TopView.boss()), "a hunter keeps the normal view");
		require(guide(context, com.mayhem.client.raid.RaidGuide::showsTips), "a hunter sees the short tips");
		context.takeScreenshot(TestScreenshotOptions.of("raid_seal_hunter"));
		allies(context, world);
		music(context, "seal music", 10, mc -> com.mayhem.client.raid.RaidMusic.audible(mc) && com.mayhem.client.raid.RaidMusic.phase() == -1);
		context.getInput().pressKey(com.mayhem.client.AugmentKeys.RAID_READY);
		phase(context, world, com.mayhem.raid.RaidPhase.FIGHT);
		music(context, "phase 1 music", 2, mc -> com.mayhem.client.raid.RaidMusic.phase() == 0);
		// 컷씬 동안 조작은 무시되고, 끝난 뒤에 몰아서 실행되지도 않는다
		scene(context, com.mayhem.raid.RaidCutscenes.Kind.UNSEAL);
		still(context, "watching", () -> {
			context.getInput().holdKeyFor(options -> options.keyUp, 6);
			context.getInput().pressKey(options -> options.keyInventory);
		});
		scene(context, com.mayhem.raid.RaidCutscenes.Kind.UNSEAL);
		sceneOver(context);
		context.waitTicks(3);
		require(context.computeOnClient(mc -> mc.gui.screen() == null && mc.options.getCameraType().isFirstPerson()), "back to my own view");
		require(!guide(context, com.mayhem.client.raid.RaidGuide::showsTips) && !guide(context, com.mayhem.client.raid.RaidGuide::showsMove), "no tips in the fight");
		context.takeScreenshot(TestScreenshotOptions.of("raid_fight_hunter"));
		hunterView(context, world);
		staff(context, world);
		// 예고: 토벌대에게만, 한꺼번에 여러 개가 떠도 한 번
		HEARD.clear();
		world.getServer().runOnServer(s -> {
			var giant = s.getPlayerList().getPlayerByName("Giant");
			for (int i = 0; i < 3; i++) {
				com.mayhem.raid.Telegraphs.cast(giant, new com.mayhem.raid.Telegraph(com.mayhem.raid.Telegraph.Shape.CIRCLE,
						giant.position().add(4 * i, 0, 0), 0, 1, 0, 10, com.mayhem.raid.Telegraph.Kind.DAMAGE), targets -> {
				});
			}
		});
		context.waitTicks(15);
		require(heard("raid.telegraph").size() == 1, "one warning, heard " + HEARD);
		crushed(context, world);
		carried(context, world);
		int song = 0;
		// 화면이 1.5초 멈춰도(버퍼 0.4초) 음악은 이어진다
		context.runOnClient(mc -> {
			try {
				Thread.sleep(1500);
			} catch (InterruptedException e) {
				throw new IllegalStateException(e);
			}
		});
		context.waitTicks(5);
		for (float health : new float[] {0.6F, 0.25F}) {
			world.getServer().runOnServer(s -> {
				var giant = s.getPlayerList().getPlayerByName("Giant");
				giant.setHealth(giant.getMaxHealth() * health);
			});
			require(heard(HUM).isEmpty(), "no core hum before the last phase");
			int next = ++song;
			// 박자 하나(0.5초), 앞 전환이 막 시작됐으면 두 마디 더
			music(context, "phase " + (next + 1) + " music", 8, mc -> com.mayhem.client.raid.RaidMusic.phase() == next);
			require(context.computeOnClient(mc -> com.mayhem.client.raid.RaidMusic.audible(mc) && com.mayhem.client.raid.RaidMusic.interruptions() == 0),
					"the sound never stops through a freeze and the shifts");
			sceneOver(context);
			context.takeScreenshot(TestScreenshotOptions.of("raid_bar_" + Math.round(health * 100)));
		}
		scenes("scene_intro", "scene_unseal", "scene_shift_2", "scene_shift_3");
		context.waitTicks(5);
		// 바닐라는 반복하는 소리를 주기적으로 다시 알린다(자막용): 알림이 아니라 소리의 수를 센다
		require(heard(HUM).stream().mapToInt(Note::sound).distinct().count() == 1, "the bare core hums once and loops, " + heard(HUM));
		core(context, world);
		// 죽으면 사망 화면 없이 그 자리에서 남은 시간을 보며 기다린다
		var died = context.computeOnClient(mc -> mc.player.position());
		world.getServer().runOnServer(s -> s.getPlayerList().getPlayers().getFirst().kill(s.getPlayerList().getPlayers().getFirst().level()));
		for (int i = 0; i < 100 && context.computeOnClient(mc -> com.mayhem.client.raid.RaidHud.state().me().respawn()) == 0; i++) {
			require(context.computeOnClient(mc -> !(mc.gui.screen() instanceof net.minecraft.client.gui.screens.DeathScreen)), "no death screen");
			context.waitTicks(1);
		}
		// 원래 월드에서 부활한 뒤 죽은 자리로 옮겨진다
		context.waitFor(mc -> mc.player != null && mc.player.isSpectator() && mc.player.position().closerThan(died, 1) && mc.gui.screen() == null, 60);
		context.waitTicks(20);
		require(context.computeOnClient(mc -> mc.player.isSpectator() && mc.player.position().closerThan(died, 1)
				&& com.mayhem.client.raid.RaidHud.state().me().respawn() > 0), "stays where it died with the timer");
		context.takeScreenshot(TestScreenshotOptions.of("raid_respawn"));
		// 돌아오면 소환 구역 안에서 무적이고, 화면에 남은 시간이 보인다
		context.waitFor(mc -> !mc.player.isSpectator() && com.mayhem.client.raid.RespawnGuardHud.remaining() > 0, 400);
		context.waitTicks(20);
		require(context.computeOnClient(mc -> java.util.stream.StreamSupport.stream(mc.level.entitiesForRendering().spliterator(), false)
				.filter(e -> e instanceof com.mayhem.fx.SkillFx fx && fx.kind().startsWith("respawn_")).count()) == 2, "the shell and the zone");
		context.takeScreenshot(TestScreenshotOptions.of("raid_respawn_guard"));
		context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
		context.waitTicks(3);
		context.takeScreenshot(TestScreenshotOptions.of("raid_respawn_guard_out"));
		context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
		world.getServer().runOnServer(s -> {
			// 부활한 사람은 접속자 목록의 끝으로 간다
			var me = s.getPlayerList().getPlayers().stream().filter(p -> !p.getPlainTextName().equals("Giant")).findFirst().orElseThrow();
			var to = com.mayhem.raid.BossRaid.centre(s).subtract(me.position()).multiply(1, 0, 1).normalize().scale(10);
			me.teleportTo(me.getX() + to.x, me.getY() + 1, me.getZ() + to.z);
		});
		context.waitFor(mc -> com.mayhem.client.raid.RespawnGuardHud.remaining() == 0, 20);
		// 보스 승리: 컷씬이 끝난 뒤에 결과가 열린다
		world.getServer().runOnServer(s -> com.mayhem.raid.BossRaid.finish(s, false));
		scene(context, com.mayhem.raid.RaidCutscenes.Kind.BOSS_WIN);
		require(context.computeOnClient(mc -> mc.gui.screen() == null), "the result waits for the scene");
		context.waitFor(mc -> mc.gui.screen() instanceof com.mayhem.client.screen.GameResultScreen, 200);
		scenes("scene_boss_win");
		context.runOnClient(mc -> mc.gui.setScreen(null));
		world.getServer().runOnServer(s -> com.mayhem.command.MayhemCommand.resetGame(s));
		context.waitFor(mc -> !com.mayhem.client.raid.RaidHud.state().active(), 100);
		music(context, "music fades after a reset", 4, mc -> !com.mayhem.client.raid.RaidMusic.playing());
		world.getServer().runOnServer(s -> {
			com.mayhem.game.GameState.get(s).setBossRaid(false);
			s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "mayhem bot remove Giant");
		});
	}

	/** 셋째 페이즈의 색으로 칠한 점의 수 */
	static long orange(java.nio.file.Path screenshot) {
		try {
			var image = javax.imageio.ImageIO.read(screenshot.toFile());
			long count = 0;
			for (int y = 0; y < image.getHeight(); y++) {
				for (int x = 0; x < image.getWidth(); x++) {
					if ((image.getRGB(x, y) & 0xFFFFFF) == 0xFF8A4A) {
						count++;
					}
				}
			}
			return count;
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	/** 지팡이: 모았다가 놓으면 미사일이 날아가 블록에서 터진다. 놓은 블록만 철 도구로 캐지고 맵 블록은 금도 가지 않는다 */
	private static void staff(ClientGameTestContext context, TestSingleplayerContext world) {
		var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
		var before = new net.minecraft.world.item.ItemStack[1];
		var wall = world.getServer().computeOnServer(s -> {
			var p = s.getPlayerList().getPlayers().getFirst();
			before[0] = p.getMainHandItem();
			var centre = s.getPlayerList().getPlayerByName("Giant").position().subtract(p.position());
			float yaw = (float) Math.toDegrees(Math.atan2(-centre.x, centre.z));
			p.connection.teleport(p.getX(), p.getY(), p.getZ(), yaw, 0);
			p.setItemInHand(hand, new net.minecraft.world.item.ItemStack(com.mayhem.item.ModItems.ELEMENTAL_STAFF));
			var at = net.minecraft.core.BlockPos.containing(p.getEyePosition().add(net.minecraft.world.phys.Vec3.directionFromRotation(0, yaw).scale(9)));
			p.level().setBlock(at, net.minecraft.world.level.block.Blocks.COBBLESTONE.defaultBlockState(), 3);
			return at;
		});
		context.waitTicks(10);
		require(context.computeOnClient(mc -> {
			var stone = mc.level.getBlockState(wall);
			var below = mc.player.blockPosition().below();
			float mined = stone.getDestroyProgress(mc.player, mc.level, wall);
			return Math.abs(mined - 0.1F) < 1.0E-4F && mc.level.getBlockState(below).getDestroyProgress(mc.player, mc.level, below) == 0;
		}), "placed cobblestone breaks as with an iron pickaxe, the map does not crack");
		context.getInput().holdKeyFor(options -> options.keyUse, 24);
		context.waitFor(mc -> !mc.level.getEntitiesOfClass(com.mayhem.combat.MagicMissile.class,
				mc.player.getBoundingBox().inflate(20)).isEmpty(), 10);
		context.waitFor(mc -> java.util.stream.StreamSupport.stream(mc.level.entitiesForRendering().spliterator(), false)
				.anyMatch(e -> e instanceof com.mayhem.fx.SkillFx fx && fx.kind().startsWith(com.mayhem.combat.MagicMissile.BURST)), 10);
		world.getServer().runOnServer(s -> {
			var p = s.getPlayerList().getPlayers().getFirst();
			p.setItemInHand(hand, before[0]);
			p.level().removeBlock(wall, false);
		});
	}

	/** 카드 순서는 무작위이므로 그 보스 카드의 버튼을 누른다 */
	private static void chooseGiant(ClientGameTestContext context) {
		choose(context, "siege_giant");
	}

	static void choose(ClientGameTestContext context, String boss) {
		context.runOnClient(mc -> mc.gui.screen().children().stream()
				.filter(child -> child instanceof net.minecraft.client.gui.components.AbstractButton button && button.getMessage().getString().equals("Choose"))
				.map(net.minecraft.client.gui.components.AbstractButton.class::cast)
				.toList().get(com.mayhem.client.raid.RaidHud.state().me().offered().indexOf(com.mayhem.Mayhem.id(boss)))
				.onPress(new net.minecraft.client.input.MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT, 0)));
	}

	/** 고르기부터 결과, 원래 월드, 그다음 배틀로얄 시작까지 한 판을 끊지 않고 */
	static void wholeRound(ClientGameTestContext context, TestSingleplayerContext world) {
		var d = com.mayhem.raid.RaidSettings.DEFAULT;
		world.getServer().runOnServer(s -> {
			s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "mayhem bot add Hunter");
			com.mayhem.game.GameState.get(s).setBossRaid(true);
			com.mayhem.raid.RaidState raid = com.mayhem.raid.RaidState.get(s);
			raid.setSettings(new com.mayhem.raid.RaidSettings(d.pickSeconds(), 5, d.fightSeconds(), d.collapseSeconds(), d.lives(),
					d.respawnSeconds(), d.startTokens(), d.startFragments(), d.healthPercent(), d.damagePercent()));
			raid.setChosenBoss(java.util.Optional.of(s.getPlayerList().getPlayers().getFirst().getUUID()));
			SCENES.clear();
			require(com.mayhem.command.MayhemCommand.doStartGame(s), "raid starts");
		});
		context.waitForScreen(com.mayhem.client.screen.BossPickScreen.class);
		chooseGiant(context);
		botJob(context, world);
		// 준비하지 않아도 봉인 시간이 지나면 풀린다
		phase(context, world, com.mayhem.raid.RaidPhase.FIGHT);
		context.waitFor(mc -> com.mayhem.client.raid.TopView.active(), 200);
		double[] z = {context.computeOnClient(mc -> mc.player.getZ())};
		HEARD.clear();
		context.getInput().holdKeyFor(options -> options.keyUp, 40);
		require(audible("raid.siege_giant.step") && heard("raid.siege_giant.step").size() <= 5
				&& heard("raid.siege_giant.step_low").size() == heard("raid.siege_giant.step").size(), "heavy steps, " + HEARD);
		require(HEARD.stream().noneMatch(note -> note.id().startsWith("block.") && note.id().endsWith(".step")), "no player footsteps, " + HEARD);
		require(context.computeOnClient(mc -> mc.player.getZ()) < z[0] - 1, "the boss walks after the seal");
		context.takeScreenshot(TestScreenshotOptions.of("raid_boss_walk"));
		// 봇을 거인 앞에 세우고 기본 공격
		float before = world.getServer().computeOnServer(s -> {
			ServerPlayer boss = s.getPlayerList().getPlayers().getFirst();
			ServerPlayer bot = s.getPlayerList().getPlayerByName("Hunter");
			bot.teleportTo(boss.level(), boss.getX(), boss.getY(), boss.getZ() - 3.5, Set.of(), 0F, 0F, true);
			// 직업은 무작위다: 암살자의 회피를 끈다
			bot.getAttribute(com.mayhem.augment.ModAttributes.DODGE).setBaseValue(-1);
			return bot.getHealth() + bot.getAbsorptionAmount();
		});
		context.getInput().setCursorPos(960, 300);
		context.waitTicks(3);
		context.getInput().holdKey(options -> options.keyAttack);
		context.waitTicks(25);
		context.getInput().releaseKey(options -> options.keyAttack);
		float after = world.getServer().computeOnServer(s -> {
			ServerPlayer bot = s.getPlayerList().getPlayerByName("Hunter");
			return bot.getHealth() + bot.getAbsorptionAmount();
		});
		context.takeScreenshot(TestScreenshotOptions.of("raid_boss_numbers"));
		require(context.computeOnClient(mc -> com.mayhem.client.fx.DamageNumbers.zoom(false, mc.player.getEyePosition())) == 5F, "five times as large on the boss's screen");
		require(after < before, "the fist hits the hunter, " + before + " -> " + after);
		// 봇이 마지막 한 방
		world.getServer().runOnServer(s -> {
			ServerPlayer boss = s.getPlayerList().getPlayers().getFirst();
			boss.setHealth(1);
			boss.hurtServer(boss.level(), boss.damageSources().playerAttack(s.getPlayerList().getPlayerByName("Hunter")), 10);
		});
		scene(context, com.mayhem.raid.RaidCutscenes.Kind.HUNTERS_WIN);
		require(context.computeOnClient(mc -> mc.gui.screen() == null), "the result waits for the scene");
		for (int i = 0; i < 200 && !context.computeOnClient(mc -> mc.gui.screen() instanceof com.mayhem.client.screen.GameResultScreen); i++) {
			if (context.computeOnClient(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.DeathScreen)) {
				context.runOnClient(mc -> mc.player.respawn());
			}
			context.waitTicks(1);
		}
		require(context.computeOnClient(mc -> mc.gui.screen() instanceof com.mayhem.client.screen.RaidResultScreen), "result screen opens");
		scenes("scene_intro", "scene_unseal", "scene_boss_defeat");
		context.waitTicks(5);
		context.takeScreenshot(TestScreenshotOptions.of("raid_result"));
		require(context.computeOnClient(mc -> com.mayhem.client.raid.RaidMusic.playing()), "the ending song plays");
		music(context, "the ending song ends", 12, mc -> !com.mayhem.client.raid.RaidMusic.playing());
		context.runOnClient(mc -> mc.gui.setScreen(null));
		context.waitFor(mc -> mc.level.dimension() == net.minecraft.world.level.Level.OVERWORLD, 400);
		for (int i = 0; i < 40 && context.computeOnClient(mc -> com.mayhem.client.raid.TopView.boss() || mc.player.getScale() != 1); i++) {
			context.waitTicks(1);
		}
		String left = context.computeOnClient(mc -> "boss " + com.mayhem.client.raid.TopView.boss() + ", scale " + mc.player.getScale()
				+ ", health " + mc.player.getHealth());
		require(left.equals("boss false, scale 1.0, health 20.0"), "a normal player again: " + left);
		world.getServer().runOnServer(s -> {
			com.mayhem.command.MayhemCommand.resetGame(s);
			com.mayhem.raid.RaidState.get(s).setSettings(d);
			var game = com.mayhem.game.GameState.get(s);
			game.setBossRaid(false);
			game.setBattleRoyale(true);
			require(com.mayhem.command.MayhemCommand.doStartGame(s), "battle royale starts after a raid");
		});
		context.waitTicks(20);
		require(context.computeOnClient(mc -> !com.mayhem.client.raid.RaidHud.state().active()), "no raid HUD in battle royale");
		world.getServer().runOnServer(s -> {
			com.mayhem.command.MayhemCommand.resetGame(s);
			com.mayhem.game.GameState.get(s).setBattleRoyale(false);
			s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "mayhem bot remove Hunter");
		});
	}

	/** 봇 토벌자가 직업을 고르고 전장으로 */
	static void botJob(ClientGameTestContext context, TestSingleplayerContext world) {
		phase(context, world, com.mayhem.raid.RaidPhase.JOBS);
		world.getServer().runOnServer(s -> {
			ServerPlayer hunter = s.getPlayerList().getPlayerByName("Hunter");
			require(com.mayhem.raid.RaidJobs.pick(hunter, com.mayhem.raid.RaidJobs.offered(hunter).getFirst()), "the bot takes a job");
		});
		phase(context, world, com.mayhem.raid.RaidPhase.SEAL);
	}

	/** 시작이 늦은 컷씬까지 모두 끝날 때까지 */
	static void sceneOver(ClientGameTestContext context) {
		context.waitTicks(3);
		context.waitFor(mc -> !com.mayhem.client.raid.Cutscenes.busy(), 300);
	}

	/** 지금 나오는(또는 곧 나올) 컷씬이 kind인지 */
	private static void scene(ClientGameTestContext context, com.mayhem.raid.RaidCutscenes.Kind kind) {
		context.waitFor(mc -> com.mayhem.client.raid.Cutscenes.kind() == kind, 100);
	}

	/** 드러난 핵: 몸 방향이 서버와 화면에서 같고, 땅에 서서 핵을 올려다보고 때리면 핵에 맞는다 */
	static void core(ClientGameTestContext context, TestSingleplayerContext world) {
		for (float yaw : new float[] {30, -35}) {
			world.getServer().runOnServer(s -> {
				var giant = s.getPlayerList().getPlayerByName("Giant");
				giant.setYRot(yaw);
				giant.setYHeadRot(yaw);
			});
			context.waitTicks(40);
			float server = world.getServer().computeOnServer(s -> s.getPlayerList().getPlayerByName("Giant").yBodyRot);
			float client = context.computeOnClient(mc -> mc.level.players().stream().filter(p -> p != mc.player).findFirst().orElseThrow().yBodyRot);
			require(Math.abs(net.minecraft.util.Mth.wrapDegrees(server - yaw)) < 3 && Math.abs(net.minecraft.util.Mth.wrapDegrees(client - yaw)) < 3,
					"the giant faces " + yaw + ", server body " + server + ", client body " + client);
			world.getServer().runOnServer(s -> {
				var giant = s.getPlayerList().getPlayerByName("Giant");
				var me = s.getPlayerList().getPlayers().getFirst();
				var front = net.minecraft.world.phys.Vec3.directionFromRotation(0, yaw);
				var at = giant.position().add(front.scale(3.6));
				me.teleportTo(giant.level(), at.x, at.y, at.z, Set.of(), 0F, 0F, true);
				me.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, giant.position().add(front.scale(2)).add(0, 5.6, 0));
			});
			context.waitTicks(25);
			float before = world.getServer().computeOnServer(s -> s.getPlayerList().getPlayerByName("Giant").getHealth());
			context.takeScreenshot(TestScreenshotOptions.of("raid_core_melee"));
			HEARD.clear();
			context.getInput().pressKey(options -> options.keyAttack);
			context.waitTicks(5);
			world.getServer().runOnServer(s -> {
				var giant = s.getPlayerList().getPlayerByName("Giant");
				var last = com.mayhem.raid.BossParts.last(giant);
				require(audible("raid.siege_giant.hurt") && heard("entity.player.hurt").isEmpty(), "the giant's own cry, " + HEARD);
				require(giant.getHealth() < before && last != null && last.hit().part() == com.mayhem.raid.BossRig.Part.CORE,
						"a punch from the ground hits the core, health " + before + " -> " + giant.getHealth() + ", " + last);
			});
		}
	}

	/** 소리 엔진이 재생하려 한 모드·발소리: 들리는 거리와 그때 카메라에서의 거리 */
	private record Note(String id, float range, double distance, long tick, int sound) {
	}

	private static final String HUM = "raid.siege_giant.core_hum";
	static final java.util.List<Note> HEARD = new java.util.concurrent.CopyOnWriteArrayList<>();

	/** 나온 컷씬 소리의 이름, 차례대로 */
	private static final java.util.List<String> SCENES = new java.util.concurrent.CopyOnWriteArrayList<>();

	static java.util.List<Note> heard(String id) {
		return HEARD.stream().filter(note -> note.id().equals(id)).toList();
	}

	static boolean audible(String id) {
		return !heard(id).isEmpty() && heard(id).stream().allMatch(note -> note.distance() < note.range() * 0.75);
	}

	/** 두 소리가 모두 카메라까지 들리고, 처음 난 때의 간격이 ticks인지 */
	static void gap(String first, String second, int ticks) {
		require(audible(first) && audible(second), first + " and " + second + " reach the camera, " + HEARD);
		long between = heard(second).getFirst().tick() - heard(first).getFirst().tick();
		require(Math.abs(between - ticks) <= 1, second + " comes " + between + " ticks after " + first + ", expected " + ticks);
	}

	private static void scenes(String... names) {
		require(SCENES.equals(java.util.Arrays.stream(names).map(name -> "raid.siege_giant." + name).toList()), "scene sounds, heard " + SCENES);
		SCENES.clear();
	}

	/** 소리마다 전용 파일이 있는지 보고, 지금부터 나는 소리를 적는다 */
	private static void sounds(net.minecraft.client.Minecraft minecraft) {
		var random = net.minecraft.util.RandomSource.create();
		for (String name : new String[] {"skill.giant_swing", "skill.giant_fist", "skill.giant_slam", "skill.giant_charge", "skill.giant_charge_run",
				"skill.giant_crash", "skill.giant_upheaval", "skill.giant_throw", "skill.giant_boulder", "skill.giant_armor",
				"skill.giant_armor_break", "skill.giant_wall_break", "raid.telegraph", "raid.siege_giant.step", HUM, "raid.siege_giant.scene_intro",
				"raid.siege_giant.scene_unseal", "raid.siege_giant.scene_shift_2", "raid.siege_giant.scene_shift_3",
				"raid.siege_giant.scene_boss_defeat", "raid.siege_giant.scene_boss_win"}) {
			var event = minecraft.getSoundManager().getSoundEvent(com.mayhem.Mayhem.id(name));
			require(event != null, "sound event " + name);
			for (int i = 0; i < 12; i++) {
				var file = event.getSound(random).getPath();
				require(file.getNamespace().equals("mayhem") && minecraft.getResourceManager().getResource(file).isPresent(), name + " has its own file, " + file);
			}
		}
		listen(minecraft);
	}

	private static boolean listening;

	/** 지금부터 나는 소리를 적는다(한 번만 붙인다) */
	static void listen(net.minecraft.client.Minecraft minecraft) {
		if (listening) {
			return;
		}
		listening = true;
		minecraft.getSoundManager().addListener((sound, event, range, loaded) -> {
			var camera = minecraft.gameRenderer.mainCamera().position();
			double distance = sound.isRelative() ? 0 : camera.distanceTo(new net.minecraft.world.phys.Vec3(sound.getX(), sound.getY(), sound.getZ()));
			if (sound.getIdentifier().getPath().contains(".scene_")) {
				SCENES.add(sound.getIdentifier().getPath());
			}
			HEARD.add(new Note(sound.getIdentifier().getPath(), range, distance, minecraft.level == null ? 0 : minecraft.level.getGameTime(),
					System.identityHashCode(sound)));
		});
	}

	/** 음악은 tick이 아니라 실제 시간으로 흐른다 */
	static void music(ClientGameTestContext context, String what, int seconds,
			java.util.function.Predicate<net.minecraft.client.Minecraft> done) {
		long start = System.nanoTime();
		while (!context.computeOnClient(done::test)) {
			require(System.nanoTime() - start < seconds * 1_000_000_000L, what + " within " + seconds + " s");
			context.waitTicks(1);
		}
	}

	/** 토벌자 화면: 아군 머리 위에 이름표 대신 체력바. 멀수록 작다 */
	private static void allies(ClientGameTestContext context, TestSingleplayerContext world) {
		world.getServer().runOnServer(s -> {
			ServerPlayer me = s.getPlayerList().getPlayers().stream().filter(p -> !p.getPlainTextName().equals("Giant")).findFirst().orElseThrow();
			int i = 0;
			for (String name : new String[] {"AllyNear", "AllyFar"}) {
				s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "mayhem bot add " + name);
				ServerPlayer ally = s.getPlayerList().getPlayerByName(name);
				ally.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
				ally.setAttached(com.mayhem.raid.RaidJobs.JOB, com.mayhem.Mayhem.id(i == 0 ? "priest" : "lancer"));
				net.minecraft.world.phys.Vec3 look = net.minecraft.world.phys.Vec3.directionFromRotation(0, me.getYRot() + (i == 0 ? -12 : 10));
				net.minecraft.world.phys.Vec3 at = me.position().add(look.scale(i == 0 ? 3 : 14));
				ally.teleportTo(me.level(), at.x, at.y, at.z, java.util.Set.of(), me.getYRot() + 180, 0, true);
				ally.setHealth(i == 0 ? 13 : 5);
				i++;
			}
		});
		context.waitFor(mc -> mc.level.players().stream().filter(p -> p.getPlainTextName().startsWith("Ally") && p.hasAttached(com.mayhem.raid.RaidJobs.JOB)
				&& p.getHealth() < 20).count() == 2, 40);
		context.waitTicks(2);
		context.takeScreenshot(TestScreenshotOptions.of("raid_ally_bars"));
		require(context.computeOnClient(mc -> mc.level.players().stream().filter(p -> p.getPlainTextName().startsWith("Ally"))
				.allMatch(p -> com.mayhem.client.raid.HunterBars.visible(mc, p) && mc.getEntityRenderDispatcher().extractEntity(p, 1).nameTag == null)),
				"a hunter sees a bar over each ally, and no name tag");
		world.getServer().runOnServer(s -> {
			for (String name : new String[] {"AllyNear", "AllyFar"}) {
				s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "mayhem bot remove " + name);
			}
		});
		context.waitFor(mc -> mc.level.players().size() == 2, 40);
	}

	/** 바닐라 디코더로 풀어도 곡의 길이가 마디에 딱 맞는지(반복 이음새) */
	private static void songs(net.minecraft.client.Minecraft minecraft, String boss, int phases) {
		int bar = com.mayhem.client.raid.RaidMixer.BAR;
		java.util.Map.of("seal", 24 * bar, "phase_1", 48 * bar, "phase_2", 48 * bar, "phase_3", 48 * bar,
				"shift_12", 141_120, "shift_23", 141_120, "victory", 4 * bar, "defeat", 4 * bar).forEach((name, frames) -> {
			if (phases < 3 && (name.equals("phase_3") || name.equals("shift_23"))) {
				return;
			}
			try {
				int actual = com.mayhem.client.raid.RaidMusic.decode(minecraft.getResourceManager(),
						com.mayhem.client.raid.RaidMusic.file(com.mayhem.Mayhem.id(boss), name)).length / 2;
				require(actual == frames, boss + " " + name + " has " + actual + " frames, expected " + frames);
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
		});
	}

	/** action 동안 보스 화면에서 몸이 움직이지 않는지 */
	private static void still(ClientGameTestContext context, String what, Runnable action) {
		var before = context.computeOnClient(mc -> mc.player.position());
		action.run();
		var after = context.computeOnClient(mc -> mc.player.position());
		require(before.distanceTo(after) < 0.05, what + " boss moved from " + before + " to " + after);
	}

	static void phase(ClientGameTestContext context, TestSingleplayerContext world, com.mayhem.raid.RaidPhase phase) {
		for (int i = 0; i < 200; i++) {
			if (world.getServer().computeOnServer(s -> com.mayhem.raid.RaidState.get(s).phase() == phase)) {
				return;
			}
			context.waitTicks(1);
		}
		throw new AssertionError("raid phase " + phase + " not reached");
	}

	private static void show(net.minecraft.server.level.ServerLevel level, com.mayhem.raid.Telegraph.Shape shape,
			net.minecraft.world.phys.Vec3 at, float yaw, float length, float width, com.mayhem.raid.Telegraph.Kind kind) {
		com.mayhem.raid.Telegraphs.show(level, new com.mayhem.raid.Telegraph(shape, at, yaw, length, width, 40, kind));
	}

	/** 투기장 위에서 지켜본다 */
	private static void watch(TestSingleplayerContext world) {
		world.getServer().runOnServer(s -> {
			ServerPlayer player = s.getPlayerList().getPlayers().getFirst();
			player.setGameMode(GameType.SPECTATOR);
			BlockPos origin = Arena.origin(1);
			player.teleportTo(Arena.level(s), origin.getX() + 48, origin.getY() + 30, origin.getZ() + 30, Set.of(), 0F, 55F, true);
		});
	}

	static void require(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}

	private static boolean guide(ClientGameTestContext context, java.util.function.Predicate<com.mayhem.network.RaidStatePayload> shown) {
		return context.computeOnClient(mc -> shown.test(com.mayhem.client.raid.RaidHud.state()));
	}
}
