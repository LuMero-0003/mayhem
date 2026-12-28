package com.mayhem.raid.bot;

import com.mayhem.raid.Arena;
import com.mayhem.raid.BossRaid;
import com.mayhem.raid.boss.DragonCrystal;
import java.util.Comparator;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** 근접 봇이 기둥 옆에 블록을 쌓고 올라가 기둥 위 수정에 닿는다. 사람과 같이 뛰면서 발밑에 놓는다. */
final class BotClimb {
	/** 한 번 오르는 데 드는 블록 */
	static final int BLOCKS = 9;
	/** 기둥 가운데에서 탑까지: 기둥 바로 옆 칸 */
	private static final int BESIDE = 3;
	/** 이만큼 걸려도 못 깨면 그만두고 쉰다 */
	private static final int LONGEST = 400;
	private static final int REST = 200;
	/** 오르는 수고를 걷는 거리로 친 것: 떨어뜨린 수정이 이만큼 더 멀면 기둥을 고른다 */
	static final double EFFORT = 12;

	private @Nullable DragonCrystal target;
	private @Nullable BlockPos under;
	private int since = -1;
	private int again;

	static boolean block(ItemStack stack) {
		return stack.is(Items.COBBLESTONE) || stack.is(ItemTags.PLANKS);
	}

	static int blocks(ServerPlayer player) {
		int count = 0;
		for (int i = 0; i < 36; i++) {
			ItemStack stack = player.getInventory().getItem(i);
			count += block(stack) ? stack.getCount() : 0;
		}
		return count;
	}

	/** 지금 오를 만한지. 오르는 중이면 조금 다쳐도 계속한다 */
	boolean ready(ServerPlayer player, int now) {
		float share = player.getHealth() / player.getMaxHealth();
		return now >= again && (since >= 0 ? share > 0.35F : share > 0.6F && blocks(player) >= BLOCKS);
	}

	/** 고른 수정. 보스가 움직여도 바꾸지 않는다 */
	void aim(DragonCrystal crystal) {
		target = crystal;
	}

	@Nullable DragonCrystal target() {
		return target != null && target.isAlive() ? target : null;
	}

	void stop() {
		target = null;
		since = -1;
		under = null;
	}

	/** 탑을 쌓을 칸(바닥). 이미 쌓고 있으면 그 자리, 빈 곳이 없으면 null */
	static @Nullable BlockPos foot(ServerPlayer player, DragonCrystal crystal) {
		double floor = BossRaid.centre(player.level().getServer()).y;
		BlockPos middle = BlockPos.containing(crystal.getX(), floor + 0.1, crystal.getZ());
		return Stream.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST).map(side -> middle.relative(side, BESIDE))
				.filter(at -> on(player, at) || open(player, at, crystal))
				.min(Comparator.comparingDouble(at -> Vec3.atBottomCenterOf(at).subtract(player.position()).horizontalDistanceSqr())).orElse(null);
	}

	private static boolean on(ServerPlayer player, BlockPos at) {
		return player.getY() > at.getY() + 0.9 && Vec3.atBottomCenterOf(at).subtract(player.position()).horizontalDistance() < 0.8;
	}

	private static boolean open(ServerPlayer player, BlockPos at, DragonCrystal crystal) {
		for (BlockPos pos = at; pos.getY() <= crystal.getY(); pos = pos.above()) {
			if (!player.level().getBlockState(pos).isAir()) {
				return false;
			}
		}
		return !player.level().getBlockState(at.below()).isAir();
	}

	/** 탑 자리에 섰으면 한 칸씩 오른다. 아직 오르는 중이면 true */
	boolean rise(BotBody bot, DragonCrystal crystal, int now) {
		ServerPlayer player = bot.player();
		if (since < 0) {
			since = now;
		} else if (now - since > LONGEST) {
			again = now + REST;
			stop();
			return false;
		}
		BlockPos foot = foot(player, crystal);
		Vec3 off = foot == null ? null : Vec3.atBottomCenterOf(foot).subtract(player.position()).multiply(1, 0, 1);
		if (off == null || off.length() > 0.6) {
			under = null;
			return false;
		}
		if (player.onGround() && crystal.getBoundingBox().distanceToSqr(player.getEyePosition()) < Math.pow(player.entityInteractionRange() - 0.1, 2)) {
			under = null;
			return false;
		}
		if (off.length() > 0.2) {
			bot.walk(off, false);
		}
		if (player.onGround()) {
			under = BlockPos.containing(player.position().add(0, 0.1, 0)).below();
			if (blocks(player) == 0 || !Arena.canPlace(player.level(), under.above())) {
				again = now + REST;
				stop();
				return false;
			}
			bot.jump();
		} else if (under != null && player.getY() >= under.getY() + 2) {
			player.setXRot(90);
			if (BotItems.place(player, BotItems.find(player, 0, BotClimb::block), under)) {
				bot.note("tower block");
			}
			under = null;
		}
		return true;
	}
}