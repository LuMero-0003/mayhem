package com.mayhem.raid.bot;

import com.mayhem.combat.Archery;
import com.mayhem.combat.Shot;
import com.mayhem.combat.Targets;
import com.mayhem.raid.BossAction;
import com.mayhem.raid.BossBody;
import com.mayhem.raid.BossFlight;
import com.mayhem.raid.BossGuard;
import com.mayhem.raid.BossParts;
import com.mayhem.raid.BossRaid;
import com.mayhem.raid.RaidJobs;
import com.mayhem.raid.RaidPhase;
import com.mayhem.raid.RaidState;
import com.mayhem.raid.RaidTeams;
import com.mayhem.raid.boss.DragonCrystal;
import com.mayhem.raid.boss.EndCrystals;
import com.mayhem.skill.DefenseSkills;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** 토벌자 봇의 판단: 준비(증강·보급) → 피하기 → 회복 → 스킬 → 공격. */
final class HunterBrain {
	/** 지금 누르고 있는 것 */
	private enum Hold {
		NOTHING, SHOOT, CONSUME, BLOCK, PLAY
	}

	/** 체력이 이 아래면 물러나 회복한다 */
	private static final double HURT = 0.5;
	private static final double SAFE = 14;
	/** 회복하러 물러나는 가장 긴 시간과 그 뒤 다시 싸우는 시간 */
	private static final int REST = 240;
	private static final int FIGHT_ON = 500;
	/** 보스에게 맞으면 이만큼 날아간다: 그 끝이 공허면 서지 않는다 */
	private static final double THROWN = 10;
	private static final double[] ANGLES = {180, 150, -150, 120, -120, 90, -90, 60, -60, 30, -30, 0};

	private final BotBody bot;
	private final BotSupply supply;
	private final RandomSource random = RandomSource.create();
	private final BotDodge dodge = new BotDodge();
	private final BotPath path = new BotPath();
	private final BotClimb climb = new BotClimb();
	private final List<Float> health = new ArrayList<>();
	private Hold hold = Hold.NOTHING;
	private BotItems.Style style = BotItems.Style.MELEE;
	private @Nullable Vec3 bossWas;
	private Vec3 drift = Vec3.ZERO;
	private @Nullable Vec3 spot;
	private int spotAt;
	private int nextThought;
	private int playAgain;
	private int deviceAgain;
	private int throwAgain;
	private int circling = 1;
	/** 마지막으로 겨눈 부위의 배율 */
	private float aimed;
	private double offYaw;
	private double offPitch;
	private boolean ready;
	private BotLevel level = BotLevel.NORMAL;
	/** 물러나 회복하는 중이면 끝나는 때, 그 뒤 다시 물러날 수 있는 때 */
	private int restUntil;
	private int restAgain;

	HunterBrain(BotBody bot, BotSupply supply) {
		this.bot = bot;
		this.supply = supply;
	}

	void tick(MinecraftServer server, RaidPhase phase, BotLevel level) {
		ServerPlayer player = bot.player();
		int now = bot.age();
		this.level = level;
		if (RaidJobs.choosing(player)) {
			if (now % 30 == 0) {
				BotAugments.job(player, random);
			}
			return;
		}
		if (!phase.inArena() || player.isSpectator() || player.isDeadOrDying()) {
			hold = Hold.NOTHING;
			ready = false;
			health.clear();
			return;
		}
		if (com.mayhem.raid.RaidCutscenes.running()) {
			return;
		}
		boolean tending = now % 10 == 0 && BotAugments.tend(player, level, random);
		if (now % 20 == 0) {
			style = BotItems.style(player);
		}
		if (phase == RaidPhase.SEAL) {
			prepare(player, tending, now);
		} else {
			fight(server, player, level, now);
			Vec3 centre = BossRaid.centre(server);
			if (centre != null && !player.onGround() && (!BotPath.footing(player.level(), player.position(), 12)
					|| !BotPath.footing(player.level(), player.position().add(bot.velocity().multiply(8, 0, 8)), 12))) {
				returnToLand(player, centre);
			}
		}
	}

	/** 테스트: 무기와 실력을 정한다 */
	void set(BotItems.Style style, BotLevel level) {
		this.style = style;
		this.level = level;
	}

	// ---- 준비 ----

	private void prepare(ServerPlayer player, boolean tending, int now) {
		BlockPos chest = supply.claim(player);
		if (chest != null) {
			visit(player, chest, now);
			return;
		}
		if (now % 20 == 0 && !tending && !ready && RaidState.get(player.level().getServer()).phaseTicks() > 100) {
			var data = com.mayhem.augment.AugmentService.data(player);
			if (data.tokens() + data.netheriteTokens() == 0 && data.offer().isEmpty()) {
				BotItems.arm(player, style);
				if (!BossRaid.isReady(player.getUUID())) {
					BossRaid.ready(player);
				}
				ready = true;
			}
		}
	}

	private void visit(ServerPlayer player, BlockPos chest, int now) {
		Vec3 at = Vec3.atCenterOf(chest);
		if (player.getEyePosition().distanceTo(at) <= 4) {
			bot.look(at);
			if (now % 10 == 0) {
				release(player);
				bot.note("chest");
				BotItems.loot(player, chest, style, Math.max(1, RaidTeams.hunterCount(player.level().getServer())));
				supply.opened(chest);
			}
			return;
		}
		go(player, at, true);
	}

	// ---- 싸움 ----

	private void fight(MinecraftServer server, ServerPlayer player, BotLevel level, int now) {
		health.add(player.getHealth());
		if (health.size() > 60) {
			health.removeFirst();
		}
		ServerPlayer boss = RaidTeams.boss(server).filter(b -> b.level() == player.level() && BossGuard.isBoss(b) && !BossFlight.hidden(b)).orElse(null);
		drift = boss == null || bossWas == null || boss.position().distanceTo(bossWas) > 3 ? Vec3.ZERO : drift.lerp(boss.position().subtract(bossWas), 0.3);
		bossWas = boss == null ? null : boss.position();
		dodge.look(player, level, random, now);
		if (now % 100 == 0 && random.nextInt(3) == 0) {
			circling = -circling;
		}
		LivingEntity crystal = crystal(player, boss);
		DragonCrystal tower = !style.ranged && crystal instanceof DragonCrystal c && EndCrystals.pillars().contains(c) ? c : null;
		if (tower == null) {
			climb.stop();
		} else {
			climb.aim(tower);
		}
		Vec3 desired = desired(player, boss, crystal, now);
		BotDodge.Escape escape = dodge.escape(player, desired, now);
		boolean free = !DefenseSkills.locked(player);

		if (hold == Hold.CONSUME && !player.isUsingItem()) {
			hold = Hold.NOTHING;
		}
		bot.note(escape != null ? "~dodge" : hold == Hold.SHOOT ? "~shoot" : hold != Hold.NOTHING ? "~use" : weak(player) ? "~hurt" : "~move");
		if (BotBody.trace) {
			Vec3 middle = BossRaid.centre(server);
			bot.state(String.format(java.util.Locale.ROOT, "%s hp %.0f at r%.0f y%.1f %s boss %.1f %s %s want %.1f %s charge %.1f %s", style, player.getHealth(),
					player.position().subtract(middle).horizontalDistance(), player.getY() - middle.y, player.onGround() ? "ground" : "air",
					boss == null ? -1 : Math.sqrt(boss.getBoundingBox().distanceToSqr(player.position())), hold, player.getMainHandItem().getItem(),
					desired.subtract(player.position()).horizontalDistance(), escape == null ? "-" : "escape " + escape.hits() + " in " + escape.left(),
					player.getAttackStrengthScale(0), free ? "" : "locked"));
		}
		if (escape != null) {
			double far = escape.to().distanceTo(player.position());
			if (hold == Hold.CONSUME || hold == Hold.PLAY || hold == Hold.SHOOT && (escape.hits() > 0 || far > (escape.left() - 3) * 0.05)) {
				release(player);
			}
			go(player, escape.to(), true);
			if (far > 3 && level != BotLevel.ROOKIE && hold != Hold.BLOCK) {
				bot.jump();
			}
			if (escape.hits() > 0 && free) {
				block(player, boss, escape);
			}
		} else {
			if (hold == Hold.BLOCK) {
				release(player);
			}
			// 위험한 곳으로는 끝날 때까지 들어가지 않는다
			if (dodge.hits(player, desired) == 0 && !com.mayhem.raid.BreathPatches.at(desired) && player.position().subtract(desired).horizontalDistance() > 0.6) {
				go(player, desired, player.position().subtract(desired).horizontalDistance() > 4);
			}
		}
		if (!free) {
			return;
		}
		if (tower != null && escape == null && hold == Hold.NOTHING && climb.rise(bot, tower, now)) {
			return;
		}
		if (now >= nextThought && hold != Hold.CONSUME && hold != Hold.BLOCK) {
			nextThought = now + level.think;
			double lost = health.getFirst() - player.getHealth();
			if (BotSkills.use(bot, new BotSkills.Situation(boss, escape, !style.ranged, lost))) {
				return;
			}
			if (escape == null && care(player, boss, level, now)) {
				return;
			}
		}
		if (hold == Hold.CONSUME || hold == Hold.BLOCK) {
			return;
		}
		if (hold == Hold.PLAY) {
			if (player.getTicksUsingItem() > com.mayhem.raid.RaidSupport.LYRE_TICKS) {
				release(player);
			}
			return;
		}
		attack(player, boss, crystal, level, escape != null);
	}

	/** 공허 쪽으로 날아가고 있다: 하던 것을 멈추고 안쪽으로 몸을 튼다. 떨어지기 시작하면 엔더 진주를 던진다 */
	private void returnToLand(ServerPlayer player, Vec3 centre) {
		if (hold != Hold.NOTHING) {
			release(player);
		}
		bot.walk(centre.subtract(player.position()), true);
		int pearl = BotItems.find(player, 0, stack -> stack.is(Items.ENDER_PEARL) && !player.getCooldowns().isOnCooldown(stack));
		if (pearl >= 0 && bot.velocity().y < 0 && bot.age() >= throwAgain && !DefenseSkills.locked(player)) {
			throwAgain = bot.age() + 40;
			Vec3 out = player.position().subtract(centre).multiply(1, 0, 1).normalize();
			Vec3 land = centre.add(out.scale(BossRaid.ground(player.level().getServer()) - 12));
			BotAim.shoot(bot, land, new Shot(1.5, 0.03, true, 0), Vec3.ZERO, 0, 0);
			note(player, pearl);
			BotItems.use(player, pearl);
		}
	}

	/** 먹고 마시고 던지고 놓는다 */
	private boolean care(ServerPlayer player, @Nullable ServerPlayer boss, BotLevel level, int now) {
		float share = player.getHealth() / player.getMaxHealth();
		double away = boss == null ? 100 : Math.sqrt(boss.getBoundingBox().distanceToSqr(player.position()));
		if (share < HURT + 0.05) {
			int splash = BotItems.splashHeal(player);
			if (splash >= 0) {
				release(player);
				bot.face(player.getYRot(), 90);
				note(player, splash);
				return BotItems.use(player, splash);
			}
			int remedy = BotItems.remedy(player);
			if (remedy >= 0 && (away > 6 || share < 0.3)) {
				return consume(player, remedy);
			}
		}
		int splash = BotItems.splashHeal(player);
		if (splash >= 0 && now >= throwAgain) {
			for (LivingEntity ally : BotSkills.allies(player, 8)) {
				if (ally != player && ally.getHealth() < ally.getMaxHealth() * 0.5 && ally.distanceTo(player) < 9) {
					release(player);
					throwAgain = now + 40;
					BotItems.use(player, aimed(player, splash, ally.position().add(0, 0.3, 0)));
					return true;
				}
			}
		}
		int hunger = player.getFoodData().getFoodLevel();
		int food = BotItems.food(player);
		if (food >= 0 && (hunger <= 8 || hunger <= 17 && share < 0.9 || hunger <= 14) && (away > 8 || hunger <= 6)) {
			return consume(player, food);
		}
		int tonic = BotItems.tonic(player);
		if (tonic >= 0 && away > 6 && away < 40) {
			return consume(player, tonic);
		}
		int harm = BotItems.splashHarm(player);
		if (harm >= 0 && boss != null && away < 9 && now >= throwAgain) {
			release(player);
			throwAgain = now + 60;
			BotItems.use(player, aimed(player, harm, boss.position().add(0, 1.5, 0)));
			return true;
		}
		int lyre = BotItems.lyre(player);
		if (lyre >= 0 && now >= playAgain && away > 7 && BotSkills.allies(player, 8).stream().anyMatch(e -> e.getHealth() < e.getMaxHealth() * 0.9)) {
			release(player);
			playAgain = now + com.mayhem.raid.RaidSupport.LYRE_TICKS + com.mayhem.raid.RaidSupport.LYRE_REST;
			note(player, lyre);
			hold = BotItems.use(player, lyre) ? Hold.PLAY : Hold.NOTHING;
			return hold == Hold.PLAY;
		}
		int device = BotItems.device(player);
		if (device >= 0 && boss != null && away > 1.5 && away < 8 && now >= deviceAgain) {
			release(player);
			deviceAgain = now + 40;
			note(player, device);
			Vec3 toward = boss.position().subtract(player.position()).multiply(1, 0, 1).normalize().scale(2.2);
			Vec3 at = BotPath.stand(player.level(), player.getX() + toward.x, player.getY(), player.getZ() + toward.z);
			return at != null && BotItems.place(player, device, BlockPos.containing(at).below());
		}
		return false;
	}

	/** 이 칸의 던지는 물약으로 at을 맞히게 보고 칸 번호를 돌려준다 */
	private int aimed(ServerPlayer player, int slot, Vec3 at) {
		Shot shot = new Shot(net.minecraft.world.item.ThrowablePotionItem.PROJECTILE_SHOOT_POWER, com.mayhem.combat.Ballistics.POTION, true, -20);
		BotAim.shoot(bot, at, shot, Vec3.ZERO, 0, 0);
		note(player, slot);
		return slot;
	}

	private boolean consume(ServerPlayer player, int slot) {
		release(player);
		note(player, slot);
		hold = BotItems.use(player, slot) ? Hold.CONSUME : Hold.NOTHING;
		return hold == Hold.CONSUME;
	}

	private void note(ServerPlayer player, int slot) {
		bot.note("item " + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(player.getInventory().getItem(slot).getItem()).getPath());
	}

	private void block(ServerPlayer player, @Nullable ServerPlayer boss, BotDodge.Escape escape) {
		ItemStack shield = player.getOffhandItem();
		if (hold == Hold.BLOCK || escape.left() > 9 || !(shield.getItem() instanceof ShieldItem) || player.getCooldowns().isOnCooldown(shield)) {
			return;
		}
		release(player);
		if (boss != null) {
			bot.look(boss.position().add(0, 2, 0));
		}
		hold = player.gameMode.useItem(player, player.level(), shield, InteractionHand.OFF_HAND).consumesAction() ? Hold.BLOCK : Hold.NOTHING;
		bot.note("item shield");
	}

	private void release(ServerPlayer player) {
		if (player.isUsingItem()) {
			if (hold == Hold.SHOOT) {
				player.releaseUsingItem();
			} else {
				player.stopUsingItem();
			}
		}
		hold = Hold.NOTHING;
	}

	// ---- 자리 ----

	private void go(ServerPlayer player, Vec3 to, boolean run) {
		Vec3 way = path.toward(player.level(), player.position(), to, bot.age());
		if (way.lengthSqr() < 1.0E-4) {
			return;
		}
		// 섬 밖으로는 걸어 나가지 않는다
		if (!player.onGround() || BotPath.footing(player.level(), player.position().add(way.normalize().scale(1.3)), 12)) {
			bot.walk(way, run);
		}
	}

	private static boolean weak(ServerPlayer player) {
		return player.getHealth() < player.getMaxHealth() * 0.35;
	}

	/** 하고 싶은 일을 할 수 있는 자리 */
	private Vec3 desired(ServerPlayer player, @Nullable ServerPlayer boss, @Nullable LivingEntity crystal, int now) {
		Vec3 feet = player.position();
		if (weak(player) && now >= restAgain) {
			restUntil = now + REST;
			restAgain = restUntil + FIGHT_ON;
		} else if (player.getHealth() > player.getMaxHealth() * 0.6) {
			restUntil = 0;
		}
		if (spot != null && now - spotAt < 10) {
			return spot;
		}
		spotAt = now;
		if (boss == null && crystal == null) {
			return spot = inside(player, feet);
		}
		if (!style.ranged && crystal instanceof DragonCrystal c && EndCrystals.pillars().contains(c)) {
			BlockPos foot = BotClimb.foot(player, c);
			return spot = foot == null ? inside(player, near(player, crystal)) : Vec3.atBottomCenterOf(foot);
		}
		if (crystal != null) {
			return spot = style.ranged ? view(player, crystal) : inside(player, near(player, crystal));
		}
		double away = Math.sqrt(boss.getBoundingBox().distanceToSqr(feet));
		boolean down = BossGuard.stunned(boss) && player.getHealth() > player.getMaxHealth() * 0.2;
		if (now < restUntil && !down || hold == Hold.CONSUME || hold == Hold.PLAY) {
			// 기둥 뒤로: 돌진은 기둥이 막고(거인은 기절한다) 바닥에서 뿜는 브레스도 막힌다
			Vec3 cover = level == BotLevel.ROOKIE ? null : BotMechanics.cover(player, boss, 12);
			if (cover != null && cover.distanceTo(feet) < 25 && inside(player, cover) == cover && dodge.hits(player, cover) == 0) {
				bot.note("behind pillar");
				return spot = cover;
			}
			return spot = away > SAFE ? inside(player, feet) : around(player, boss.position(), SAFE + 4, 0);
		}
		BlockPos chest = away > 18 && (BotItems.food(player) < 0 || BotItems.remedy(player) < 0) ? supply.claim(player) : null;
		if (chest != null) {
			Vec3 at = Vec3.atCenterOf(chest);
			if (player.getEyePosition().distanceTo(at) <= 4) {
				release(player);
				bot.note("chest");
				BotItems.loot(player, chest, style, Math.max(1, RaidTeams.hunterCount(player.level().getServer())));
				supply.opened(chest);
			}
			return spot = at;
		}
		if (style.ranged) {
			double wanted = style == BotItems.Style.TRIDENT ? 9 : 14;
			// 기둥을 등지고 싸운다: 이쪽으로 돌진하면 기둥에 부딪힌다
			if (level != BotLevel.ROOKIE && !BossGuard.stunned(boss) && BotMechanics.rams(player.level().getServer())) {
				Vec3 bait = BotMechanics.bait(player, boss, wanted, wanted + 9);
				if (bait != null && dodge.hits(player, bait) == 0 && !com.mayhem.raid.BreathPatches.at(bait)) {
					bot.note("before pillar");
					return spot = bait;
				}
			}
			return spot = away < wanted - 4 || away > wanted + 3 ? around(player, boss.position(), wanted + boss.getBbWidth() / 2, 0)
					: around(player, boss.position(), away + boss.getBbWidth() / 2, 3);
		}
		return spot = strike(player, boss);
	}

	/** at에서 distance만큼 떨어진, 지금 있는 쪽의 자리. turn만큼 옆으로 돈다 */
	private Vec3 around(ServerPlayer player, Vec3 at, double distance, double turn) {
		Vec3 out = player.position().subtract(at).multiply(1, 0, 1);
		Vec3 way = out.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : out.normalize();
		Vec3 second = null;
		for (int i = 0; i < 12; i++) {
			double angle = Math.toRadians((i + 1) / 2 * (i % 2 == 0 ? 1 : -1) * 30 * circling) + circling * turn / distance;
			Vec3 to = at.add(way.yRot((float) angle).scale(distance));
			Vec3 stand = BotPath.stand(player.level(), to.x, player.getY(), to.z);
			if (stand != null && inside(player, stand) == stand && dodge.hits(player, stand) == 0) {
				if (!exposed(player, at, stand)) {
					return stand;
				}
				second = second == null ? stand : second;
			}
		}
		return second != null ? second : inside(player, player.position());
	}

	/** 수정이 보이는 가장 가까운 자리. 기둥 위의 것은 조금 물러나야 모서리에 가리지 않는다 */
	private Vec3 view(ServerPlayer player, LivingEntity crystal) {
		double most = style == BotItems.Style.STAFF ? com.mayhem.combat.MagicMissile.RANGE - 1.5 : style == BotItems.Style.TRIDENT ? 24 : 32;
		double up = player.getEyeHeight();
		if (sees(player, player.getEyePosition(), crystal, most) && dodge.hits(player, player.position()) == 0) {
			return inside(player, player.position());
		}
		Vec3 best = null;
		for (int i = 0; i < 16; i++) {
			Vec3 way = Vec3.directionFromRotation(0, i * 22.5F);
			for (double far : new double[] {10, 12, 16, 20, 25}) {
				Vec3 at = crystal.position().add(way.scale(far));
				Vec3 stand = BotPath.stand(player.level(), at.x, BossRaid.centre(player.level().getServer()).y, at.z);
				if (stand != null && (best == null || stand.distanceToSqr(player.position()) < best.distanceToSqr(player.position()))
						&& inside(player, stand) == stand && dodge.hits(player, stand) == 0 && sees(player, stand.add(0, up, 0), crystal, most)) {
					best = stand;
				}
			}
		}
		return best != null ? best : inside(player, around(player, crystal.position(), 12, 5));
	}

	private static boolean sees(ServerPlayer player, Vec3 eye, LivingEntity crystal, double most) {
		Vec3 at = crystal.position().add(0, crystal.getBbHeight() * 0.7, 0);
		return eye.distanceTo(at) <= most && BotAim.free(player, eye, at);
	}

	/** 이 자리에서 보스에게 맞아 날아가면 공허에 떨어지는지 */
	private static boolean exposed(ServerPlayer player, Vec3 boss, Vec3 stand) {
		MinecraftServer server = player.level().getServer();
		Vec3 centre = BossRaid.centre(server);
		if (centre == null || BossRaid.outer(server) <= BossRaid.edge(server)) {
			return false;
		}
		Vec3 out = stand.subtract(boss).multiply(1, 0, 1);
		return stand.add(out.normalize().scale(THROWN)).subtract(centre).horizontalDistance() > BossRaid.edge(server);
	}

	/** 사거리 안에서 배율이 가장 높은 자리 */
	private Vec3 strike(ServerPlayer player, ServerPlayer boss) {
		BossParts.Snapshot body = BossParts.snapshot(boss);
		if (body == null) {
			return near(player, boss);
		}
		double reach = player.entityInteractionRange() - 0.3;
		Vec3 best = null;
		double most = Double.NEGATIVE_INFINITY;
		Vec3 front = Vec3.directionFromRotation(0, boss.yBodyRot);
		Vec3 centre = BossRaid.centre(player.level().getServer());
		double rim = BossRaid.ground(player.level().getServer()) - 4;
		for (double angle : ANGLES) {
			Vec3 way = front.yRot((float) Math.toRadians(angle));
			for (double far = boss.getBbWidth() / 2 + 0.6; far <= boss.getBbWidth() / 2 + 3.1; far += 1.25) {
				Vec3 at = boss.position().add(way.scale(far));
				Vec3 stand = BotPath.stand(player.level(), at.x, boss.getY(), at.z);
				if (stand == null || stand.subtract(centre).horizontalDistance() > rim) {
					continue;
				}
				BotAim.Spot aim = BotAim.best(player, boss, body, stand.add(0, player.getEyeHeight(), 0), reach, false, true);
				if (aim == null) {
					continue;
				}
				// 앞은 기본 공격이 오는 곳이라 조금 꺼린다
				double score = aim.taken() * 4 + Math.abs(angle) / 360 - stand.distanceTo(player.position()) * 0.08 - dodge.hits(player, stand) * 5
						- (exposed(player, boss.position(), stand) ? 2 : 0);
				if (score > most) {
					most = score;
					best = stand;
				}
			}
		}
		return best == null ? near(player, boss) : best;
	}

	private Vec3 near(ServerPlayer player, LivingEntity target) {
		Vec3 out = player.position().subtract(target.position()).multiply(1, 0, 1);
		Vec3 at = target.position().add((out.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : out.normalize()).scale(target.getBbWidth() / 2 + 1.8));
		Vec3 stand = BotPath.stand(player.level(), at.x, player.getY(), at.z);
		return inside(player, stand == null ? at : stand);
	}

	/** 가장자리 밖이면 안쪽으로 */
	private static Vec3 inside(ServerPlayer player, Vec3 at) {
		Vec3 centre = BossRaid.centre(player.level().getServer());
		MinecraftServer server = player.level().getServer();
		// 떨어지면 죽는 맵에서는 날려도 섬에 남을 만큼 안쪽에 선다
		double most = BossRaid.ground(server) - (BossRaid.outer(server) > BossRaid.edge(server) ? 12 : 4);
		if (centre == null || at.subtract(centre).horizontalDistance() <= most) {
			return at;
		}
		Vec3 to = centre.add(at.subtract(centre).multiply(1, 0, 1).normalize().scale(most - 1));
		Vec3 stand = BotPath.stand(player.level(), to.x, centre.y, to.z);
		return stand == null ? to : stand;
	}

	// ---- 공격 ----

	/** 먼저 깰 엔드 수정: 떨어뜨린 것은 모두가, 기둥 위의 것은 쏘는 사람과 블록을 쌓아 오를 수 있는 사람이. 추락해 있는 동안은 보스를 친다 */
	@Nullable LivingEntity crystal(ServerPlayer player, @Nullable ServerPlayer boss) {
		if (boss != null && BossGuard.stunned(boss)) {
			return null;
		}
		// 서툰 봇은 눈앞의 것만 본다
		double reach = level == BotLevel.ROOKIE ? 22 : 120;
		boolean climbs = !style.ranged && level != BotLevel.ROOKIE && climb.ready(player, bot.age());
		if (climbs && climb.target() != null) {
			return climb.target();
		}
		Stream<DragonCrystal> all = style.ranged || climbs ? Stream.concat(EndCrystals.alive().stream(), EndCrystals.pillars().stream()) : EndCrystals.alive().stream();
		return all.filter(c -> c.isAlive() && c.level() == player.level() && c.distanceTo(player) < reach)
				.min(Comparator.comparingDouble(c -> c.distanceTo(player) - (c.healing() ? 10 : 0) + (climbs && EndCrystals.pillars().contains(c) ? BotClimb.EFFORT : 0) - (DragonCrystal.MAX_HITS - c.hits()) * 6)).orElse(null);
	}

	/** 용이 날개로 투사체를 튕겨 내는 동안인지 */
	private boolean reflecting(@Nullable ServerPlayer boss) {
		BossAction action = boss == null ? null : boss.getAttached(BossBody.ACTION);
		return action != null && level != BotLevel.ROOKIE && action.name().equals("dragon_wingbeat") && BossBody.currentStage() >= 1
				&& boss.level().getGameTime() - action.start() < action.ticks() + 12;
	}

	private void attack(ServerPlayer player, @Nullable ServerPlayer boss, @Nullable LivingEntity crystal, BotLevel level, boolean dodging) {
		if (boss == null && crystal == null) {
			release(player);
			return;
		}
		if (hold == Hold.NOTHING && !BotItems.arm(player, style)) {
			return;
		}
		if (style.ranged) {
			shoot(player, boss, crystal, level, dodging);
			return;
		}
		double reach = player.entityInteractionRange();
		Vec3 eye = player.getEyePosition();
		Entity target = crystal;
		Vec3 at = crystal == null ? null : nearest(crystal.getBoundingBox(), eye);
		float taken = 0;
		if (at == null || at.distanceTo(eye) > reach) {
			target = boss;
			BossParts.Snapshot body = boss == null ? null : BossParts.snapshot(boss);
			BotAim.Spot aim = body == null ? null : BotAim.best(player, boss, body, eye, reach, false, true);
			at = aim == null ? null : aim.at();
			taken = aim == null ? 0 : aim.taken();
		}
		bot.note(at == null ? "^out of reach" : "^in reach");
		if (at == null) {
			if (boss != null) {
				bot.look(boss.position().add(0, 2, 0));
			}
			return;
		}
		bot.look(at);
		float charge = player.getAttackStrengthScale(0);
		// 떨어지며 치면 치명타: 다 차기 조금 전에 뛴다
		if (!dodging && level != BotLevel.ROOKIE && style != BotItems.Style.SPEAR && charge > 0.55F && charge < 0.8F && player.onGround()) {
			bot.jump();
		}
		if (charge < 1) {
			return;
		}
		ItemStack weapon = player.getMainHandItem();
		if (style == BotItems.Style.SPEAR && weapon.has(DataComponents.PIERCING_WEAPON)) {
			weapon.get(DataComponents.PIERCING_WEAPON).attack(player, EquipmentSlot.MAINHAND);
			player.resetAttackStrengthTicker();
		} else {
			player.attack(target);
		}
		bot.note(taken > 0 ? String.format(java.util.Locale.ROOT, "hit x%.1f", taken) : "hit crystal");
		player.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
	}

	private void shoot(ServerPlayer player, @Nullable ServerPlayer boss, @Nullable LivingEntity crystal, BotLevel level, boolean dodging) {
		if (hold == Hold.NOTHING) {
			double away = crystal != null ? 0 : Math.sqrt(boss.getBoundingBox().distanceToSqr(player.position()));
			double most = style == BotItems.Style.STAFF ? com.mayhem.combat.MagicMissile.RANGE - 1 : style == BotItems.Style.TRIDENT ? 18 : 30;
			// 가까이 붙은 보스에게서는 먼저 벗어난다(당기는 동안은 느리다)
			if (dodging || crystal == null && reflecting(boss) || away > most || away < 5 && spot != null && spot.distanceTo(player.position()) > 2) {
				return;
			}
			offYaw = random.nextGaussian() * level.spread;
			offPitch = random.nextGaussian() * level.spread * 0.6;
			aim(player, boss, crystal, level);
			ItemStack weapon = player.getMainHandItem();
			hold = player.gameMode.useItem(player, player.level(), weapon, InteractionHand.MAIN_HAND).consumesAction() ? Hold.SHOOT : Hold.NOTHING;
			return;
		}
		if (!player.isUsingItem()) {
			hold = Hold.NOTHING;
			return;
		}
		boolean clear = aim(player, boss, crystal, level);
		int full = switch (style) {
			case STAFF -> 20;
			case TRIDENT -> com.mayhem.wild.Sailor.chargeTicks(player, 10);
			default -> (int) Math.ceil(20 * Archery.drawScale(player, player.getUseItem()));
		};
		if (player.getTicksUsingItem() >= full && (clear || player.getTicksUsingItem() > full + 40) && !(crystal == null && reflecting(boss))) {
			bot.note(crystal != null ? "shot crystal" : String.format(java.util.Locale.ROOT, "shot x%.2f", aimed));
			release(player);
		}
	}

	/** 쏠 곳을 본다. 막히지 않고 닿으면 true */
	private boolean aim(ServerPlayer player, @Nullable ServerPlayer boss, @Nullable LivingEntity crystal, BotLevel level) {
		Shot shot = Shot.of(player);
		if (shot == null) {
			shot = new Shot(com.mayhem.combat.MagicMissile.SPEED, 0, false, 0);
		}
		Vec3 eye = player.getEyePosition().add(0, -shot.below(), 0);
		if (crystal != null) {
			AABB box = crystal.getBoundingBox();
			Vec3 at = com.mayhem.combat.Ballistics.visible(player.level(), player, eye, box, box.getCenter(), shot.speed(), shot.gravity(), shot.thrown());
			BotAim.shoot(bot, at, shot, Vec3.ZERO, offYaw * 0.5, offPitch * 0.5);
			return com.mayhem.combat.Ballistics.open(player.level(), player, eye, at, shot.speed(), shot.gravity(), shot.thrown());
		}
		BossParts.Snapshot body = boss == null ? null : BossParts.snapshot(boss);
		if (body == null) {
			return false;
		}
		double reach = style == BotItems.Style.STAFF ? com.mayhem.combat.MagicMissile.RANGE - 0.5 : 40;
		BotAim.Spot spot = BotAim.best(player, boss, body, eye, reach, style != BotItems.Style.STAFF, false);
		aimed = spot == null ? 0 : spot.taken();
		Vec3 at = spot == null ? boss.position().add(0, boss.getBbHeight() * 0.5, 0) : spot.at();
		BotAim.shoot(bot, at, shot, drift.scale(level.lead), offYaw, offPitch);
		return spot != null;
	}

	private static Vec3 nearest(AABB box, Vec3 at) {
		return new Vec3(Math.clamp(at.x, box.minX, box.maxX), Math.clamp(at.y, box.minY, box.maxY), Math.clamp(at.z, box.minZ, box.maxZ));
	}
}
