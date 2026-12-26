package com.mayhem.test;

import com.mayhem.Mayhem;
import com.mayhem.augment.AugmentRegistry;
import com.mayhem.augment.AugmentService;
import com.mayhem.augment.ItemGrants;
import com.mayhem.combat.Archery;
import com.mayhem.combat.DamageCredit;
import com.mayhem.game.GameState;
import com.mayhem.raid.Arena;
import com.mayhem.raid.BossBody;
import com.mayhem.raid.BossRaid;
import com.mayhem.raid.BossRegistry;
import com.mayhem.raid.RaidPhase;
import com.mayhem.raid.RaidScaling;
import com.mayhem.raid.RaidSettings;
import com.mayhem.raid.RaidState;
import com.mayhem.raid.RaidTestAccess;
import com.mayhem.skill.SkillService;
import com.mayhem.skill.Targeting;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * 보스전 화력 측정 도구(테스트 묶음에는 들어 있지 않다. 실행은 {@code tools/raid_damage.ps1}).
 * 가만히 선 보스를 봇 한 명이 쉬지 않고 때린 초당 피해 = 이론상 최대치. 회피·접근 시간은 들어 있지 않다.
 * 입력: 환경 변수 {@code RAID_BUILDS} 파일, 한 줄에 "이름;방식;증강,증강;초".
 * 방식 = sword / bow / staff / fist / trident(던지기) / spear(찌르기) / mace(뛰어서 치기) / none(본인은 안 때림).
 * 이름에 "+back"이 있으면 등 뒤에서 친다. 이름이 "직업id/…"이면 그 직업의 기본 증강·흉갑·기본템으로 시작한다(직업이 없는 줄과 한 파일에 섞지 않는다).
 */
public class RaidDamageProbe {
	private static final Identifier GIANT = Mayhem.id("siege_giant");
	private static final int SETTLE = 60;

	private record Build(String name, String style, List<Identifier> augments, int ticks) {
		private Identifier job() {
			return name.contains("/") ? Mayhem.id(name.substring(0, name.indexOf('/'))) : null;
		}
	}

	private static ServerPlayer boss;
	private static Vec3 centre;
	private static int clock;
	/** 이번에 함께 재는 조합들의 측정 시간(tick) = 그중 가장 긴 것 */
	private static int span;
	private static boolean measuring;
	private static final Map<String, String> DEATHS = new TreeMap<>();

	private final List<String> out = new ArrayList<>();
	private int next;

	/** 봇 한 명. 같은 보스를 저마다의 조합으로 동시에 때린다(무적 시간은 때린 사람마다 따로 센다). */
	private static final class Bot {
	private final Map<String, Double> dealt = new TreeMap<>();
	private final ServerPlayer hunter;
	private Build build;

	private Bot(ServerPlayer hunter) {
		this.hunter = hunter;
	}
	private void prepare(Build b, MinecraftServer server) {
		dealt.clear();
		for (var owned : List.copyOf(AugmentService.data(hunter).owned().entrySet())) {
			AugmentService.removeAugment(hunter, owned.getKey(), owned.getValue());
		}
		hunter.stopUsingItem();
		hunter.removeAllEffects();
		hunter.removeAttached(ItemGrants.ATTACHMENT);
		hunter.removeAttached(ItemGrants.PENDING);
		Inventory inventory = hunter.getInventory();
		inventory.clearContent();
		if (b.job() != null) {
			if (!RaidTestAccess.take(hunter, b.job())) {
				throw new IllegalStateException("job " + b.job());
			}
		} else {
		hunter.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		hunter.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
		hunter.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
		hunter.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
		}
		for (Identifier id : b.augments()) {
			if (AugmentRegistry.get(server, id).isEmpty()) {
				Mayhem.LOGGER.error("[probe] no augment {}", id);
			}
			AugmentService.giveAugment(hunter, id, 1);
		}
		SkillService.resetCooldowns(hunter);
		hunter.level().getEntitiesOfClass(net.minecraft.world.entity.projectile.Projectile.class, boss.getBoundingBox().inflate(60))
				.forEach(net.minecraft.world.entity.Entity::discard);
	}

	/** 지급된 무기가 있으면 그것을, 없으면 기본 무기를 든다 */
	private void arm(Build b) {
		Inventory inventory = hunter.getInventory();
		ItemStack best = ItemStack.EMPTY;
		int bestSlot = 0;
		boolean bow = b.style().equals("bow");
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			ItemStack stack = inventory.getItem(i);
			boolean fits = b.style().equals("staff") ? stack.getItem() instanceof com.mayhem.item.StaffItem
					: bow ? stack.getItem() instanceof net.minecraft.world.item.BowItem
					: b.style().equals("trident") ? stack.is(Items.TRIDENT)
					: b.style().equals("spear") ? stack.has(DataComponents.PIERCING_WEAPON)
					: b.style().equals("mace") ? stack.is(Items.MACE)
					: stack.has(DataComponents.WEAPON) && stack.has(DataComponents.ATTRIBUTE_MODIFIERS);
			if (com.mayhem.augment.ModAttributes.value(hunter, com.mayhem.augment.ModAttributes.PRIMITIVE) > 0
					&& stack.is(com.mayhem.combat.Primitive.BANNED_WEAPONS)) {
				continue;
			}
			if (fits && (best.isEmpty() || rank(stack) > rank(best))) {
				best = stack.copy();
				bestSlot = i;
			}
		}
		if (b.job() != null && !best.isEmpty()) {
			ItemStack before = hunter.getMainHandItem();
			hunter.setItemSlot(EquipmentSlot.MAINHAND, best);
			inventory.setItem(bestSlot, before);
			for (int i = 1; i < 36 && com.mayhem.item.ModItems.isBlade(best); i++) {
				if (com.mayhem.item.ModItems.isBlade(inventory.getItem(i))) {
					hunter.setItemSlot(EquipmentSlot.OFFHAND, inventory.getItem(i));
					inventory.setItem(i, ItemStack.EMPTY);
					break;
				}
			}
		}
		if (best.isEmpty()) {
			best = new ItemStack(bow ? Items.BOW : Items.IRON_SWORD);
		}
		hunter.setItemSlot(EquipmentSlot.MAINHAND, b.style().equals("fist") || b.style().equals("none") ? ItemStack.EMPTY : best);
		if (b.name().contains("+axe")) {
			hunter.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
		}
		if (b.name().contains("+off")) {
			Item off = b.name().contains("+offaxe") ? Items.IRON_AXE : Items.IRON_SWORD;
			hunter.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(off));
		} else if (bow) {
			hunter.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.ARROW, 64));
		}
	}

	private static double rank(ItemStack stack) {
		return stack.getItem() instanceof com.mayhem.item.StaffItem ? 1 : stack.getItem() instanceof net.minecraft.world.item.BowItem ? stack.is(Items.BOW) ? 0 : 1
				: stack.get(DataComponents.ATTRIBUTE_MODIFIERS).compute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE, 1,
						EquipmentSlot.MAINHAND)
				* stack.get(DataComponents.ATTRIBUTE_MODIFIERS).compute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_SPEED, 4,
						EquipmentSlot.MAINHAND);
	}

	private void step(Build b, Method confirm) throws Exception {
		hunter.setHealth(hunter.getMaxHealth());
		hunter.getFoodData().setFoodLevel(20);
		// 경호원은 주인을 때린 대상만 공격한다
		if (clock % 60 == 0) {
			hunter.damageCooldownTime = 0;
			hunter.hurtServer(hunter.level(), boss.damageSources().playerAttack(boss), 1);
		}
		boolean staff = b.style().equals("staff");
		boolean bow = b.style().equals("bow") || staff;
		boolean trident = b.style().equals("trident");
		double away = bow ? 14 : trident ? 7 : b.style().equals("none") ? 10 : 3.4;
		// "+back": 보스의 등 뒤에서
		boolean back = b.name().contains("+back");
		boss.setYRot(0);
		boss.setYHeadRot(0);
		boss.setYBodyRot(0);
		Vec3 stand = centre.add(0, 0, back ? -away : away);
		// 분지의 계단 안에 끼지 않게 지면 위로
		while (!hunter.level().noCollision(hunter, hunter.getDimensions(hunter.getPose()).makeBoundingBox(stand))) {
			stand = stand.add(0, 1, 0);
		}
		if (hunter.position().multiply(1, 0, 1).distanceTo(stand.multiply(1, 0, 1)) > 0.4) {
			hunter.teleportTo(stand.x, stand.y, stand.z);
		}
		if (boss.position().distanceTo(centre) > 0.4) {
			boss.teleportTo(centre.x, centre.y, centre.z);
		}
		// 근접은 다리, 활은 몸통 높이
		hunter.lookAt(EntityAnchorArgument.Anchor.EYES, centre.add(bow || trident ? 0 : 0.8, bow ? 7.4 : trident ? 6.5 : 2, 0));
		if (clock < SETTLE) {
			if (clock == SETTLE - 20) {
				arm(b);
			}
			return;
		}
		if (clock == SETTLE) {
			SkillService.resetCooldowns(hunter);
		}
		for (int slot = 0; slot < 4; slot++) {
			SkillService.useActive(hunter, slot);
			confirm.invoke(null, hunter);
		}
		if (bow) {
			if (hunter.getOffhandItem().is(Items.ARROW)) {
				hunter.getOffhandItem().setCount(64);
			}
			ItemStack weapon = hunter.getMainHandItem();
			if (!hunter.isUsingItem()) {
				weapon.use(hunter.level(), hunter, InteractionHand.MAIN_HAND);
			} else if (hunter.getTicksUsingItem() >= (staff ? 20 : Math.ceil(20 * Archery.drawScale(hunter, weapon)))) {
				hunter.releaseUsingItem();
			}
		} else if (trident) {
			Inventory inventory = hunter.getInventory();
			for (int i = 1; i < 36 && !hunter.getMainHandItem().is(Items.TRIDENT); i++) {
				if (inventory.getItem(i).is(Items.TRIDENT)) {
					ItemStack other = hunter.getMainHandItem();
					hunter.setItemSlot(EquipmentSlot.MAINHAND, inventory.getItem(i));
					inventory.setItem(i, other);
				}
			}
			ItemStack weapon = hunter.getMainHandItem();
			if (weapon.is(Items.TRIDENT)) {
				if (!hunter.isUsingItem()) {
					weapon.use(hunter.level(), hunter, InteractionHand.MAIN_HAND);
				} else if (hunter.getTicksUsingItem() >= com.mayhem.wild.Sailor.chargeTicks(hunter, 10)) {
					hunter.releaseUsingItem();
				}
			}
		} else if (b.style().equals("spear") && hunter.getAttackStrengthScale(0) >= 1) {
			hunter.getMainHandItem().get(DataComponents.PIERCING_WEAPON).attack(hunter, EquipmentSlot.MAINHAND);
			hunter.resetAttackStrengthTicker();
		} else if (!b.style().equals("none") && !b.style().equals("spear") && hunter.getAttackStrengthScale(0) >= 1) {
			if (b.style().equals("mace")) {
				// 제자리 점프에서 떨어지며 친다
				hunter.fallDistance = 1.2;
				hunter.setOnGround(false);
			}
			hunter.attack(boss);
		}
	}

	private String report(Build b) {
		double seconds = span / 20.0;
		double total = dealt.values().stream().mapToDouble(d -> d).sum();
		StringBuilder line = new StringBuilder(String.format(java.util.Locale.ROOT, "%s;%.2f;%s;", b.name(), total / seconds,
				net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(hunter.getMainHandItem().getItem()).getPath()));
		dealt.entrySet().stream().sorted(Comparator.comparing(e -> -e.getValue())).limit(7)
				.forEach(e -> line.append(String.format(java.util.Locale.ROOT, "%s=%.1f ", e.getKey(), e.getValue() / seconds)));
		DEATHS.forEach((who, why) -> {
			if (who.startsWith(hunter.getStringUUID())) {
				line.append(" died:").append(who.substring(37)).append('/').append(why);
			}
		});
		return line.toString();
	}
	}

	@GameTest(maxTicks = 2_000_000)
	public void measure(GameTestHelper helper) throws Exception {
		MinecraftServer server = helper.getLevel().getServer();
		List<Build> builds = Files.readAllLines(Path.of(System.getenv("RAID_BUILDS"))).stream().filter(l -> !l.isBlank()).map(l -> {
			String[] p = l.split(";");
			return new Build(p[0], p[1], p[2].isBlank() ? List.of()
					: java.util.Arrays.stream(p[2].split(",")).map(s -> Mayhem.id(s.trim())).toList(), Integer.parseInt(p[3].trim()) * 20);
		}).toList();
		Path result = Path.of(System.getenv("RAID_RESULT"));
		boss = bot(server, "ProbeBoss");
		int parallel = Integer.parseInt(System.getenv().getOrDefault("RAID_PARALLEL", "1"));
		List<Bot> bots = new ArrayList<>();
		List<ServerPlayer> players = new ArrayList<>(List.of(boss));
		for (int i = 0; i < parallel; i++) {
			ServerPlayer hunter = bot(server, "ProbeHunter" + i);
			bots.add(new Bot(hunter));
			players.add(hunter);
		}
		Arena.testLevel = helper.getLevel();
		GameState state = GameState.get(server);
		state.reset();
		state.setBossRaid(true);
		RaidState.get(server).setSettings(new RaidSettings(3, 5, 3600, 900, 10, 0, 0, 0, 100, 100));
		state.start();
		players.forEach(AugmentService::resetIfNewGame);
		RaidTestAccess.jobs(false);
		RaidGameTests.check(helper, BossRaid.start(server, players, boss.getUUID()), "raid starts");
		RaidTestAccess.skipRoll(server);
		RaidGameTests.check(helper, BossRaid.pickBoss(boss, GIANT), "boss picks");
		Arena.finishJobs();
		players.stream().skip(1).forEach(BossRaid::ready);
		BossRaid.tick(server);
		RaidGameTests.check(helper, RaidState.get(server).phase() == RaidPhase.FIGHT, "fight");
		RaidTestAccess.skipCutscene(boss);
		BossBody.apply(boss, BossRegistry.get(server, GIANT).orElseThrow(), new RaidScaling.Row(3100, 0));
		centre = boss.position();
		// GameTest 서버는 봇 둘레의 청크를 다 움직이지 않는다: 넘어간 소환수가 멈추지 않게
		for (int x = -4; x <= 4; x++) {
			for (int z = -4; z <= 4; z++) {
				boss.level().setChunkForced((boss.getBlockX() >> 4) + x, (boss.getBlockZ() >> 4) + z, true);
			}
		}
		DamageCredit.CREDITED.register(c -> {
			if (measuring && c.target() == boss) {
				bots.stream().filter(b -> b.hunter == c.attacker())
						.forEach(b -> b.dealt.merge(c.source() + ":" + c.key(), (double) c.amount(), Double::sum));
			}
		});
		net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register((e, source) -> {
			var pet = com.mayhem.pet.Companion.of(e);
			if (pet != null) {
				DEATHS.merge(pet.owner() + " " + pet.kind(), source.getMsgId(), (a, c) -> a + "," + c);
			}
		});
		Method confirm = Targeting.class.getDeclaredMethod("confirm", ServerPlayer.class);
		confirm.setAccessible(true);
		helper.onEachTick(() -> {
			try {
				if (next == 0 || clock >= SETTLE + span) {
					for (Bot b : bots) {
						if (b.build != null) {
							out.add(b.report(b.build));
						}
						b.build = null;
					}
					Files.write(result, out);
					if (next >= builds.size()) {
						helper.succeed();
						return;
					}
					clock = 0;
					span = 0;
					measuring = false;
					boss.removeAllEffects();
					clean();
					DEATHS.clear();
					for (Bot b : bots) {
						if (next < builds.size()) {
							b.build = builds.get(next++);
							span = Math.max(span, b.build.ticks());
							b.prepare(b.build, server);
						}
					}
				}
				boss.setHealth(boss.getMaxHealth());
				if (System.getenv("RAID_TRACE") != null && clock % 10 == 0) {
					StringBuilder line = new StringBuilder("  t" + clock);
					for (var e : boss.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, boss.getBoundingBox().inflate(30))) {
						var pet = com.mayhem.pet.Companion.of(e);
						var d = e.position().subtract(centre);
						line.append(String.format(java.util.Locale.ROOT, " %s(%.1f %.1f %.1f hp%.0f %s)", pet == null ? e.getType().toShortString() : pet.kind(),
								d.x, d.y, d.z, e.getHealth(), e.getTarget() == null ? "-" : e.getTarget() == boss ? "B" : e.getTarget().getType().toShortString()));
					}
					out.add(line.toString());
				}
				measuring = clock >= SETTLE;
				for (Bot b : bots) {
					if (b.build != null) {
						b.step(b.build, confirm);
					}
				}
				clock++;
			} catch (Exception e) {
				throw new IllegalStateException(e);
			}
		});
	}

	/** 앞 조합이 남긴 불·화살·몹과 소환수 부활 대기를 치운다 */
	private static void clean() throws Exception {
		boss.clearFire();
		var level = boss.level();
		for (var pos : net.minecraft.core.BlockPos.betweenClosed(boss.blockPosition().offset(-24, -4, -24), boss.blockPosition().offset(24, 14, 24))) {
			if (level.getBlockState(pos).is(net.minecraft.tags.BlockTags.FIRE)) {
				level.removeBlock(pos, false);
			}
		}
		level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, boss.getBoundingBox().inflate(60)).forEach(net.minecraft.world.entity.Entity::discard);
		var slots = com.mayhem.pet.Companions.class.getDeclaredField("SLOTS");
		slots.setAccessible(true);
		((Map<?, ?>) slots.get(null)).clear();
	}

	private static ServerPlayer bot(MinecraftServer server, String name) {
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "mayhem bot add " + name);
		ServerPlayer bot = server.getPlayerList().getPlayerByName(name);
		bot.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
		return bot;
	}

}
