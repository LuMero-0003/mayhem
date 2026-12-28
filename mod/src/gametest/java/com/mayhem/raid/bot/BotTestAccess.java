package com.mayhem.raid.bot;

import com.mayhem.combat.Shot;
import com.mayhem.raid.BossParts;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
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
		return BossBrain.blocked(boss, aim, 23);
	}

	/** 부채꼴·띠·둘레에 맞는지 */
	public static boolean hits(String form, double reach, double size, Vec3 aim, Vec3 spot) {
		return BossBrain.hits(new BossBrain.Move(BossBrain.Form.valueOf(form), reach, size, 1), Vec3.ZERO, aim, spot);
	}
}
