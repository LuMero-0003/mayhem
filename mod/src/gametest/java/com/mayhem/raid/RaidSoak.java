package com.mayhem.raid;

import com.mayhem.Mayhem;
import com.mayhem.augment.AugmentService;
import com.mayhem.command.MayhemCommand;
import com.mayhem.game.GamePhase;
import com.mayhem.game.GameState;
import com.mayhem.item.StaffItem;
import com.mayhem.network.BossInputPayload;
import com.mayhem.network.BossSkillPayload;
import com.mayhem.skill.SkillService;
import com.mayhem.skill.Targeting;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import io.netty.channel.ChannelHandler;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 보스전 내구 점검 도구({@code gradlew runRaidSoak}, 시스템 속성 {@code mayhem.raidSoak}가 있을 때만): 실제 데디케이티드 서버에서
 * 싸우는 봇(보스 1 + 토벌대 N)으로 여러 판을 이어 돌리고 단계별 tick 시간을 잰다. 봇은 클라이언트처럼 자기에게 온 속도 패킷으로 움직인다.
 * 실제 네트워크 전송과 모드 패킷(봇은 채널이 없다)의 비용은 들어 있지 않다. 화력과 회피는 사람과 다르므로 승률은 보지 않는다.
 */
public final class RaidSoak implements ModInitializer {
	private static final int HUNTERS = Integer.getInteger("mayhem.raidSoak.hunters", 8);
	private static final int ROUNDS = Integer.getInteger("mayhem.raidSoak.rounds", 3);
	/** 이 판까지는 실제 속도, 그 뒤는 tick sprint */
	private static final boolean QUICK = Boolean.getBoolean("mayhem.raidSoak.quick");
	/** 보스전 기본 설정 그대로, 나가는 사람 없이(전투 흐름을 볼 때) */
	private static final boolean NORMAL = Boolean.getBoolean("mayhem.raidSoak.normal");
	/** 싸울 보스 */
	private static final String BOSS = System.getProperty("mayhem.raidSoak.boss", "siege_giant");
	private static final int REAL_ROUNDS = Integer.getInteger("mayhem.raidSoak.real", 1);

	/** 단계별 tick 시간(ms) */
	private enum Part { LOBBY, CHOOSE, BUILD, SEAL, FIGHT, COLLAPSE, AFTER }

	private final Map<Part, List<Double>> times = new EnumMap<>(Part.class);
	private final List<Bot> bots = new ArrayList<>();
	private final Random random = new Random(20261226);
	private Method confirm;
	private volatile long started;
	private volatile boolean ticking;
	private int round;
	private int wait = 200;
	private int fightTicks;
	private int sealTicks;
	private int after;
	private boolean playing;
	private final Set<String> done = new HashSet<>();

	@Override
	public void onInitialize() {
		if (!Boolean.getBoolean("mayhem.raidSoak")) {
			return;
		}
		try {
			confirm = Targeting.class.getDeclaredMethod("confirm", ServerPlayer.class);
			confirm.setAccessible(true);
		} catch (NoSuchMethodException e) {
			throw new IllegalStateException(e);
		}
		if (Boolean.getBoolean("mayhem.raidSoak.stacks")) {
			ServerLifecycleEvents.SERVER_STARTED.register(server -> watch());
		}
		ServerTickEvents.START_SERVER_TICK.register(server -> {
			// 봇의 공격·스킬도 서버가 하는 일이라 함께 잰다
			started = System.nanoTime();
			ticking = true;
			drive(server);
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			ticking = false;
			double ms = (System.nanoTime() - started) / 1e6;
			Part part = part(server);
			times.computeIfAbsent(part, p -> new ArrayList<>()).add(ms);
			if (ms > 50) {
				Mayhem.LOGGER.info("[soak] long tick {} ms in {} (raid tick {})", Math.round(ms), part, RaidState.get(server).phaseTicks());
			}
		});
	}

	/** 긴 tick이 어디서 걸리는지: 50 ms를 넘긴 동안 10 ms마다 서버 스레드의 스택을 적는다 */
	private void watch() {
		Thread server = Thread.currentThread();
		Thread watcher = new Thread(() -> {
			while (server.isAlive()) {
				long ms = (System.nanoTime() - started) / 1_000_000;
				if (ticking && ms > 50) {
					StringBuilder out = new StringBuilder("[stack] " + ms + " ms");
					StackTraceElement[] stack = server.getStackTrace();
					for (int i = 0; i < Math.min(28, stack.length); i++) {
						out.append(" < ").append(stack[i].getClassName().replaceAll(".*\\.", "")).append('.').append(stack[i].getMethodName());
					}
					Mayhem.LOGGER.info(out.toString());
				}
				try {
					Thread.sleep(10);
				} catch (InterruptedException e) {
					return;
				}
			}
		}, "raid-soak-watch");
		watcher.setDaemon(true);
		watcher.start();
	}

	private Part part(MinecraftServer server) {
		return switch (RaidState.get(server).phase()) {
			case ROLL, PICK, JOBS -> Part.CHOOSE;
			case BUILD -> Part.BUILD;
			case SEAL -> Part.SEAL;
			case FIGHT -> Part.FIGHT;
			case COLLAPSE -> Part.COLLAPSE;
			case NONE -> playing ? Part.AFTER : Part.LOBBY;
		};
	}

	/** 판을 이어 가며 봇을 움직인다 */
	private void drive(MinecraftServer server) {
		if (wait > 0) {
			if (--wait == 0 && bots.isEmpty()) {
				for (int i = 0; i <= HUNTERS; i++) {
					Bot bot = new Bot("Soak" + i);
					bot.join(server);
					bots.add(bot);
				}
				wait = 100;
			}
			bots.forEach(Bot::live);
			return;
		}
		bots.forEach(Bot::live);
		RaidPhase phase = RaidState.get(server).phase();
		if (!playing) {
			if (round >= ROUNDS) {
				report("all rounds", server);
				server.halt(false);
				return;
			}
			round++;
			playing = true;
			done.clear();
			fightTicks = 0;
			sealTicks = 0;
			after = 0;
			if (round > REAL_ROUNDS) {
				server.tickRateManager().requestGameToSprint(200_000);
			}
			GameState.get(server).setBossRaid(true);
			RaidState.get(server).setSettings(settings(round));
			require(MayhemCommand.doStartGame(server), "round " + round + " starts");
			Mayhem.LOGGER.info("[soak] round {} started", round);
			return;
		}
		switch (phase) {
			case NONE -> finish(server);
			case PICK -> RaidTeams.boss(server).ifPresent(boss -> BossRaid.pickBoss(boss, Mayhem.id(BOSS)));
			case SEAL -> sealTicks++;
			case FIGHT, COLLAPSE -> {
				fightTicks++;
				leaveAndReturn(server);
			}
			default -> {
			}
		}
		for (Bot bot : bots) {
			if (bot.online()) {
				bot.think(server, phase);
			}
		}
	}

	/**
	 * 봇은 사람보다 훨씬 약하다. 모든 페이즈와 붕괴를 거치도록 보스를 약하게, 목숨은 많게 한다. 셋째 판마다 보스를 튼튼하게 해 붕괴까지 간다.
	 */
	private static RaidSettings settings(int round) {
		if (NORMAL) {
			return RaidSettings.DEFAULT;
		}
		if (QUICK) {
			return new RaidSettings(30, 300, 10, 5, 1, 0, 7, 5, 200, 100);
		}
		return new RaidSettings(30, 300, 240, 60, 10, 5, 7, 5, round % 3 == 0 ? 200 : 50, 50);
	}

	/** 결과가 나온 뒤: 모두 원래 월드에 서바이벌로 돌아왔는지 보고 다음 판 */
	private void finish(MinecraftServer server) {
		if (++after < 500) {
			return;
		}
		require(GameState.get(server).phase() == GamePhase.ENDED, "round " + round + " ended");
		for (Bot bot : bots) {
			require(bot.online(), bot.name + " is still connected");
			require(bot.player.level() == server.overworld(), bot.name + " is home, " + bot.player.level().dimension().identifier());
			require(!bot.player.isSpectator() && !BossGuard.isBoss(bot.player), bot.name + " plays normally again");
		}
		require(!RaidState.get(server).mapPlaced(), "the map is cleared");
		var arena = Arena.level(server);
		int left = 0;
		for (var entity : arena.getAllEntities()) {
			left++;
		}
		Mayhem.LOGGER.info("[soak] {} entities left in the arena", left);
		report("round " + round, server);
		MayhemCommand.resetGame(server);
		playing = false;
		wait = 100;
	}

	/** 둘째 판: 토벌자가 나갔다 20초 뒤에, 보스가 나갔다 10초 뒤에 돌아온다. 셋째 판: 토벌자 한 명이 돌아오지 않아 탈락 */
	private void leaveAndReturn(MinecraftServer server) {
		if (NORMAL) {
			return;
		}
		Bot hunter = bots.stream().filter(b -> !RaidTeams.isBoss(server, b.id())).findFirst().orElseThrow();
		Bot boss = bots.stream().filter(b -> RaidTeams.isBoss(server, b.id())).findFirst().orElseThrow();
		if (round == 2) {
			if (fightTicks >= 600 && done.add("hunter leaves")) {
				hunter.leave();
			} else if (fightTicks >= 1000 && done.add("hunter returns")) {
				hunter.join(server);
			} else if (fightTicks >= 1400 && done.add("boss leaves")) {
				boss.leave();
			} else if (fightTicks >= 1600 && done.add("boss returns")) {
				boss.join(server);
			}
		} else if (round == 3 && fightTicks >= 600 && done.add("hunter gone")) {
			hunter.leave();
		} else if (round == 3 && fightTicks >= 2400 && done.add("hunter back late")) {
			hunter.join(server);
		}
	}

	private static void require(boolean ok, String what) {
		if (ok) {
			Mayhem.LOGGER.info("[soak] ok: {}", what);
		} else {
			Mayhem.LOGGER.error("[soak] FAILED: {}", what);
		}
	}

	private void report(String title, MinecraftServer server) {
		Runtime runtime = Runtime.getRuntime();
		System.gc();
		Mayhem.LOGGER.info("[soak] == {} ==, heap {} MB after gc", title, (runtime.totalMemory() - runtime.freeMemory()) >> 20);
		times.forEach((part, list) -> {
			double[] sorted = list.stream().mapToDouble(d -> d).sorted().toArray();
			Mayhem.LOGGER.info("[soak] {}", String.format(java.util.Locale.ROOT, "%-8s ticks %6d avg %6.2f p95 %6.2f p99 %6.2f max %7.2f over50 %d", part,
					sorted.length, java.util.Arrays.stream(sorted).average().orElse(0), sorted[(int) (sorted.length * 0.95)],
					sorted[(int) (sorted.length * 0.99)], sorted[sorted.length - 1], java.util.Arrays.stream(sorted).filter(d -> d > 50).count()));
		});
		if (!title.startsWith("all")) {
			ALL.add(new EnumMap<>(times));
			times.clear();
		}
	}

	private static final List<Map<Part, List<Double>>> ALL = new ArrayList<>();

	private final class Bot {
		private final String name;
		private ServerPlayer player;
		private EmbeddedChannel channel;
		private Vec3 velocity = Vec3.ZERO;
		private int age;
		private Telegraph seen;
		private boolean dodges;

		private Bot(String name) {
			this.name = name;
		}

		private java.util.UUID id() {
			return UUIDUtil.createOfflinePlayerUUID(name);
		}

		private void join(MinecraftServer server) {
			var profile = UUIDUtil.createOfflineProfile(name);
			player = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
			Connection connection = new Connection(PacketFlow.SERVERBOUND);
			channel = new EmbeddedChannel(new ChannelHandler[] {connection});
			velocity = Vec3.ZERO;
			server.getPlayerList().placeNewPlayer(connection, player, CommonListenerCookie.createInitial(profile, false));
			Mayhem.LOGGER.info("[soak] {} joined", name);
		}

		private void leave() {
			Mayhem.LOGGER.info("[soak] {} leaves", name);
			player.connection.onDisconnect(new DisconnectionDetails(Component.literal("soak")));
			player = null;
		}

		private boolean online() {
			return player != null;
		}

		/** 클라이언트가 하는 일: 받은 속도로 움직이고, 죽으면 부활을 누른다 */
		private void live() {
			if (player == null) {
				return;
			}
			// 부활하면 다른 플레이어 객체가 된다
			ServerPlayer current = player.level().getServer().getPlayerList().getPlayer(player.getUUID());
			if (current != null) {
				player = current;
			}
			for (Object packet = channel.readOutbound(); packet != null; packet = channel.readOutbound()) {
				if (packet instanceof ClientboundSetEntityMotionPacket motion && motion.id() == player.getId()) {
					velocity = motion.movement();
				}
				ReferenceCountUtil.release(packet);
			}
			if (player.isDeadOrDying()) {
				velocity = Vec3.ZERO;
				player.connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
				return;
			}
			if (player.isChangingDimension()) {
				player.hasChangedDimension();
			}
			if (++age % 10 == 0) {
				player.level().getChunkSource().move(player);
			}
			player.doTick();
			if (!player.isSpectator()) {
				walk(Vec3.ZERO);
			}
		}

		/** 바닐라 걷기와 비슷하게: 입력을 더하고, 옮기고, 마찰과 중력 */
		private void walk(Vec3 toward) {
			boolean ground = player.onGround();
			if (toward.lengthSqr() > 0) {
				Vec3 flat = toward.multiply(1, 0, 1).normalize();
				velocity = velocity.add(flat.scale(player.getAttributeValue(Attributes.MOVEMENT_SPEED) * (ground ? 0.98 : 0.2)));
				if (ground && player.horizontalCollision && !BossGuard.isBoss(player)) {
					velocity = new Vec3(velocity.x, 0.42, velocity.z);
				}
				return;
			}
			player.move(MoverType.PLAYER, velocity);
			ground = player.onGround();
			double friction = ground ? 0.546 : 0.91;
			velocity = new Vec3(velocity.x * friction, ground && velocity.y < 0 ? -0.08 : (velocity.y - 0.08) * 0.98, velocity.z * friction);
		}

		private void think(MinecraftServer server, RaidPhase phase) {
			if (player.isDeadOrDying() || player.isSpectator()) {
				return;
			}
			if (RaidTeams.isBoss(server, id())) {
				if (phase.fighting()) {
					boss(server);
				}
				return;
			}
			if (RaidJobs.choosing(player)) {
				if (age % 40 == 0) {
					List<net.minecraft.resources.Identifier> cards = RaidJobs.offered(player);
					RaidJobs.pick(player, cards.get(random.nextInt(cards.size())));
				}
				return;
			}
			if (!phase.inArena()) {
				return;
			}
			if (age % 20 == 0) {
				augment();
			}
			if (phase == RaidPhase.SEAL) {
				if (sealTicks == 100) {
					loot(server);
				} else if (sealTicks == 400 && !BossRaid.isReady(id())) {
					BossRaid.ready(player);
				}
				return;
			}
			fight(server);
		}

		private void augment() {
			if (AugmentService.data(player).offer().isEmpty() && AugmentService.data(player).tokens() + AugmentService.data(player).netheriteTokens() > 0) {
				AugmentService.open(player);
			} else if (AugmentService.data(player).offer().isPresent()) {
				AugmentService.pick(player, random.nextInt(3));
			}
		}

		/** 보급 상자 하나를 열어 다 챙긴다 */
		private void loot(MinecraftServer server) {
			RaidState raid = RaidState.get(server);
			var chests = BossRaid.definition(server).flatMap(def -> ArenaDefinition.get(server, def.arena())).orElseThrow().chests();
			BlockPos chest = Arena.origin(raid.slot()).offset(chests.get(bots.indexOf(this) % chests.size()));
			player.gameMode.useItemOn(player, player.level(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(chest), Direction.UP, chest, false));
			for (int i = 0; i < 27 && player.containerMenu != player.inventoryMenu; i++) {
				player.containerMenu.quickMoveStack(player, i);
			}
			player.closeContainer();
		}

		private void boss(MinecraftServer server) {
			ServerPlayer target = RaidTeams.hunters(server).stream().filter(h -> !h.isSpectator() && !h.isDeadOrDying() && h.level() == player.level())
					.min(Comparator.comparingDouble(h -> h.distanceToSqr(player))).orElse(null);
			if (target == null) {
				return;
			}
			Vec3 aim = target.position();
			Vec3 to = aim.subtract(player.position());
			if (to.horizontalDistance() > 6) {
				walk(to);
			}
			player.setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
			player.setYHeadRot(player.getYRot());
			if (age % 4 == 0) {
				BossInput.input(player, new BossInputPayload(aim.x, aim.y, aim.z, to.horizontalDistance() < 10));
			}
			if (age % 15 == 0) {
				int slots = BossRaid.definition(server).orElseThrow().skills().size();
				BossInput.skill(player, new BossSkillPayload(random.nextInt(slots), aim.x, aim.y, aim.z));
			}
		}

		private void fight(MinecraftServer server) {
			ServerPlayer boss = RaidTeams.boss(server).orElse(null);
			if (boss == null || boss.level() != player.level()) {
				return;
			}
			ItemStack weapon = player.getInventory().getItem(0);
			boolean ranged = weapon.getItem() instanceof BowItem || weapon.getItem() instanceof StaffItem;
			Vec3 to = boss.position().subtract(player.position());
			Telegraph danger = danger();
			if (danger != null) {
				Vec3 out = player.position().subtract(danger.at()).multiply(1, 0, 1);
				boolean along = danger.shape() == Telegraph.Shape.LINE;
				Vec3 side = Vec3.directionFromRotation(0, danger.yaw() + 90);
				walk(along ? side.scale(out.dot(side) >= 0 ? 1 : -1) : out.lengthSqr() < 0.01 ? side : out);
			} else if (to.horizontalDistance() > (ranged ? 16 : 3.4)) {
				walk(to);
			} else if (ranged && to.horizontalDistance() < 10) {
				walk(to.scale(-1));
			}
			player.lookAt(EntityAnchorArgument.Anchor.EYES, boss.position().add(0, ranged ? 7 : 2, 0));
			if (age % 20 == 0) {
				for (int slot = 0; slot < 4; slot++) {
					SkillService.useActive(player, slot);
					try {
						confirm.invoke(null, player);
					} catch (ReflectiveOperationException e) {
						throw new IllegalStateException(e);
					}
				}
			}
			if (age % 160 == bots.indexOf(this) * 10) {
				build();
			}
			if (ranged) {
				if (!player.isUsingItem()) {
					weapon.use(player.level(), player, InteractionHand.MAIN_HAND);
				} else if (player.getTicksUsingItem() >= 20) {
					player.releaseUsingItem();
				}
			} else if (to.horizontalDistance() < 5 && player.getAttackStrengthScale(0) >= 1) {
				player.attack(boss);
			}
		}

		/** 서 있는 자리의 예고. 셋 중 둘은 알아채고 피한다 */
		private Telegraph danger() {
			for (Telegraphs.Cast cast : Telegraphs.casts()) {
				if (cast.shape.contains(player.position())) {
					if (seen != cast.shape) {
						seen = cast.shape;
						dodges = random.nextInt(3) > 0;
					}
					return dodges ? seen : null;
				}
			}
			return null;
		}

		/** 앞에 블록 하나를 놓는다 */
		private void build() {
			for (int i = 0; i < 36; i++) {
				ItemStack stack = player.getInventory().getItem(i);
				if (stack.is(Items.COBBLESTONE)) {
					BlockPos under = BlockPos.containing(player.position().add(player.getLookAngle().multiply(1.6, 0, 1.6))).below();
					player.gameMode.useItemOn(player, player.level(), stack, InteractionHand.MAIN_HAND,
							new BlockHitResult(Vec3.atCenterOf(under).add(0, 0.5, 0), Direction.UP, under, false));
					return;
				}
			}
		}
	}
}
