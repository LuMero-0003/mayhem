package com.mayhem.raid.bot;

import com.mayhem.combat.Shot;
import com.mayhem.raid.BossParts;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** 봇의 판단 하나하나를 테스트에서 부른다. */
public final class BotTestAccess {
	private BotTestAccess() {
	}

	public static boolean knows(String skill) {
		return BotSkills.known(skill);
	}

	/** from에 선 사람이 겨눌 부위의 배율. 닿는 곳이 없으면 0 */
	public static float bestPart(ServerPlayer hunter, ServerPlayer boss, Vec3 from, double reach, boolean arrow, boolean melee) {
		BotAim.Spot spot = BotAim.best(hunter, boss, BossParts.snapshot(boss), from.add(0, hunter.getEyeHeight(), 0), reach, arrow, melee);
		return spot == null ? 0 : spot.taken();
	}

	/** 활로 at을 맞히려고 볼 각도(pitch) */
	public static float pitch(ServerPlayer hunter, Vec3 at, Shot shot) {
		BotBody bot = new BotBody("aim");
		bot.bind(hunter);
		BotAim.shoot(bot, at, shot, Vec3.ZERO, 0, 0);
		return hunter.getXRot();
	}

	/** 지금 떠 있는 예고를 알아챈 뒤 피하러 갈 곳. 위험하지 않으면 null. 알아채기 전이면 waited를 0으로 */
	public static @Nullable Vec3 escape(ServerPlayer hunter, BotLevel level, int waited) {
		BotDodge dodge = new BotDodge();
		RandomSource random = RandomSource.create(1);
		dodge.look(hunter, level, random, 0);
		dodge.look(hunter, level, random, waited);
		BotDodge.Escape escape = dodge.escape(hunter, hunter.position(), waited);
		return escape == null ? null : escape.to();
	}

	public static double score(ServerPlayer hunter, Identifier augment) {
		return BotAugments.score(hunter, augment);
	}

	public static boolean tend(ServerPlayer hunter) {
		return BotAugments.tend(hunter, BotLevel.EXPERT, RandomSource.create(1));
	}

	public static void loot(ServerPlayer hunter, BlockPos chest) {
		BotItems.loot(hunter, chest, BotItems.style(hunter), 1);
	}

	public static boolean ranged(ServerPlayer hunter) {
		return BotItems.style(hunter).ranged;
	}

	public static void arm(ServerPlayer hunter) {
		BotItems.arm(hunter, BotItems.style(hunter));
	}

	public static int remedy(ServerPlayer hunter) {
		return BotItems.remedy(hunter);
	}

	/** 보스가 이 자리들의 토벌자에게 돌진할 때 기둥에 막히는지 */
	public static boolean blocked(ServerPlayer boss, Vec3 aim) {
		return BotMechanics.blocked(boss, aim);
	}

	/** 부채꼴·띠·둘레에 맞는지 */
	public static boolean hits(String form, double reach, double size, Vec3 aim, Vec3 spot) {
		return BossBrain.hits(new BossBrain.Move(BossBrain.Form.valueOf(form), reach, size, 1), Vec3.ZERO, aim, spot);
	}

	/** 이 무기를 든 토벌자가 먼저 깨러 갈 수정. 없으면 null */
	public static @Nullable LivingEntity crystal(ServerPlayer hunter, ServerPlayer boss, boolean ranged) {
		BotBody bot = new BotBody("crystal");
		bot.bind(hunter);
		HunterBrain brain = new HunterBrain(bot, new BotSupply());
		brain.set(ranged ? BotItems.Style.BOW : BotItems.Style.MELEE, BotLevel.EXPERT);
		return brain.crystal(hunter, boss);
	}

	/** 봇이 실제로 움직이는 정도: 제자리 뛰기 높이, 달리며 뛰어 40 tick에 간 거리, (1.4, 0.7)로 맞아 날아간 높이와 거리 */
	public static double[] motion(net.minecraft.server.level.ServerLevel level, Vec3 at) {
		BotBody bot = new BotBody("Runner");
		bot.join(level);
		try {
			ServerPlayer player = bot.player();
			player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
			player.teleportTo(level, at.x, at.y, at.z, java.util.Set.of(), 0, 0, false);
			settle(bot);
			double y = player.getY();
			double high = 0;
			bot.jump();
			for (int i = 0; i < 14; i++) {
				bot.tick(true);
				high = Math.max(high, player.getY() - y);
			}
			settle(bot);
			Vec3 from = player.position();
			for (int i = 0; i < 40; i++) {
				bot.walk(new Vec3(0, 0, 1), true);
				bot.jump();
				bot.tick(true);
			}
			double ran = player.position().subtract(from).horizontalDistance();
			player.teleportTo(level, at.x, at.y, at.z, java.util.Set.of(), 0, 0, false);
			settle(bot);
			player.setDeltaMovement(0, 0.7, 1.4);
			player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(player));
			double up = 0;
			for (int i = 0; i < 40; i++) {
				bot.tick(true);
				up = Math.max(up, player.getY() - y);
			}
			return new double[] {high, ran, up, player.position().subtract(at).horizontalDistance()};
		} finally {
			bot.leave("measured");
		}
	}

	private static void settle(BotBody bot) {
		for (int i = 0; i < 20; i++) {
			bot.tick(true);
		}
	}

	/** 기둥 옆에 서서 닿을 때까지 쌓는다. 걷고 뛰는 것은 흉내만 낸다. 놓은 블록 수 */
	public static int climb(ServerPlayer hunter, com.mayhem.raid.boss.DragonCrystal crystal) {
		BotBody bot = new BotBody("climb");
		bot.bind(hunter);
		BotClimb climb = new BotClimb();
		Vec3 foot = Vec3.atBottomCenterOf(BotClimb.foot(hunter, crystal));
		hunter.teleportTo(foot.x, foot.y, foot.z);
		hunter.setOnGround(true);
		int built = 0;
		while (built < 20 && climb.rise(bot, crystal, 0)) {
			double y = hunter.getY();
			hunter.setPos(foot.x, y + 1.2, foot.z);
			hunter.setOnGround(false);
			climb.rise(bot, crystal, 0);
			if (hunter.level().getBlockState(BlockPos.containing(foot.x, y, foot.z)).isAir()) {
				break;
			}
			built++;
			hunter.setPos(foot.x, y + 1, foot.z);
			hunter.setOnGround(true);
		}
		return built;
	}

	public static boolean breaking(ServerPlayer hunter) {
		return BotMechanics.breaking(hunter);
	}

	/** 돌진을 유인할 자리와 숨을 자리 */
	public static @Nullable Vec3 bait(ServerPlayer hunter, ServerPlayer boss) {
		return BotMechanics.bait(hunter, boss, 10, 23);
	}

	public static @Nullable Vec3 cover(ServerPlayer hunter, ServerPlayer boss) {
		return BotMechanics.cover(hunter, boss, 12);
	}

	/** 보스 봇이 돌진할 방향. 돌진하지 않으면 null */
	public static @Nullable Vec3 charge(ServerPlayer boss, List<ServerPlayer> hunters) {
		BotBody bot = new BotBody("charge");
		bot.bind(boss);
		BossBrain.Plan plan = new BossBrain(bot).best(boss, BotMechanics.CHARGE, new BossBrain.Move(BossBrain.Form.LINE, 23, 7.6, 1), hunters, BotLevel.EXPERT);
		return plan.hits() == 0 ? null : plan.aim();
	}

	/** 보스 봇이 먼저 쫓는 순서(낮을수록 먼저) */
	public static double value(ServerPlayer boss, ServerPlayer hunter) {
		return BossBrain.value(boss, hunter, BotLevel.EXPERT);
	}

	public static Vec3 hideout(ServerPlayer boss, List<Vec3> hunters) {
		return BossBrain.hideout(boss, hunters);
	}
}
