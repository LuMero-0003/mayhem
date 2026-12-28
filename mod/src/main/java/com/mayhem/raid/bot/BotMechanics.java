package com.mayhem.raid.bot;

import com.mayhem.raid.Arena;
import com.mayhem.raid.ArenaDefinition;
import com.mayhem.raid.BossRaid;
import com.mayhem.raid.RaidState;
import com.mayhem.raid.boss.DragonCrystal;
import com.mayhem.raid.boss.EndCrystals;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** 맵과 보스의 기믹: 기둥과 엔드 수정. 토벌대는 이용하고 보스는 막는다. */
final class BotMechanics {
	/** 기둥에 부딪히면 기절하는 스킬과 그 거리 */
	static final String CHARGE = "giant_charge";
	private static final double CHARGE_LENGTH = 25;
	/** 돌진하는 몸과 기둥이 스치지 않는 거리: 옆으로, 앞으로(끝에서 걸리는 기둥) */
	private static final double CLEAR = 6.7;
	private static final double REACH = CHARGE_LENGTH + 5;
	/** 기둥 가운데에서 토벌자가 서는 거리: 앞(유인)과 뒤(숨기) */
	private static final double BEFORE = 6.5;
	private static final double BEHIND = 5;
	/** 떨어뜨린 수정에서 이 안이면 깨러 온 것으로 본다 */
	private static final double NEAR_CRYSTAL = 7;

	private BotMechanics() {
	}

	/** 서 있는 기둥의 밑동. 무너진 것은 빼고 */
	static List<Vec3> pillars(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		BlockPos origin = Arena.origin(RaidState.get(server).slot());
		return BossRaid.definition(server).flatMap(def -> ArenaDefinition.get(server, def.arena())).map(ArenaDefinition::pillars).orElse(List.of()).stream()
				.map(origin::offset).filter(at -> !player.level().getBlockState(at.above(3)).isAir()).map(Vec3::atBottomCenterOf).toList();
	}

	/** 기둥에 부딪히면 기절하는 보스인지 */
	static boolean rams(MinecraftServer server) {
		return BossRaid.definition(server).filter(def -> def.skills().stream().anyMatch(each -> each.skill().equals(CHARGE))).isPresent();
	}

	/** 보스가 이쪽으로 달리면 기둥에 부딪히는지 */
	static boolean blocked(ServerPlayer boss, Vec3 aim) {
		Vec3 way = aim.subtract(boss.position()).multiply(1, 0, 1).normalize();
		return pillars(boss).stream().anyMatch(pillar -> {
			Vec3 to = pillar.subtract(boss.position()).multiply(1, 0, 1);
			double along = to.dot(way);
			return along > 0 && along < REACH && Math.sqrt(Math.max(0, to.lengthSqr() - along * along)) < CLEAR;
		});
	}

	/** 나에게 돌진하면 내 뒤의 기둥에 부딪히는 자리. 보스에게서 min~max 떨어진 곳 가운데 가장 가까운 것 */
	static @Nullable Vec3 bait(ServerPlayer hunter, ServerPlayer boss, double min, double max) {
		return beside(hunter, boss, -BEFORE, min, Math.min(max, CHARGE_LENGTH - BEFORE));
	}

	/** 기둥을 사이에 두고 숨는 자리 */
	static @Nullable Vec3 cover(ServerPlayer hunter, ServerPlayer boss, double min) {
		return beside(hunter, boss, BEHIND, min, 45);
	}

	private static @Nullable Vec3 beside(ServerPlayer hunter, ServerPlayer boss, double beyond, double min, double max) {
		Vec3 best = null;
		for (Vec3 pillar : pillars(hunter)) {
			Vec3 out = pillar.subtract(boss.position()).multiply(1, 0, 1);
			double away = out.length() + beyond;
			if (away < min || away > max) {
				continue;
			}
			Vec3 at = boss.position().add(out.normalize().scale(away));
			Vec3 stand = BotPath.stand(hunter.level(), at.x, pillar.y, at.z);
			if (stand != null && (best == null || stand.distanceToSqr(hunter.position()) < best.distanceToSqr(hunter.position()))) {
				best = stand;
			}
		}
		return best;
	}

	/** 수정을 깨려는 토벌자인지: 떨어뜨린 수정 곁에 있거나, 기둥 옆에 탑을 쌓고 있거나, 수정을 겨누고 당기는 중 */
	static boolean breaking(ServerPlayer hunter) {
		if (EndCrystals.alive().stream().anyMatch(crystal -> crystal.position().distanceTo(hunter.position()) < NEAR_CRYSTAL)) {
			return true;
		}
		if (EndCrystals.pillars().stream().anyMatch(crystal -> crystal.position().subtract(hunter.position()).horizontalDistance() < 4
				&& hunter.getY() > BossRaid.centre(hunter.level().getServer()).y + 1.5)) {
			return true;
		}
		return hunter.isUsingItem() && Stream.concat(EndCrystals.alive().stream(), EndCrystals.pillars().stream())
				.anyMatch(crystal -> facing(hunter, crystal.position().add(0, DragonCrystal.TYPE.getHeight() / 2, 0)));
	}

	/** at 쪽을 보는지. 활은 위로 겨누므로 높이는 너그럽게 */
	static boolean facing(ServerPlayer hunter, Vec3 at) {
		Vec3 to = at.subtract(hunter.getEyePosition());
		double pitch = -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance()));
		double yaw = Math.toDegrees(Math.atan2(-to.x, to.z));
		return Math.abs(net.minecraft.util.Mth.wrapDegrees(yaw - hunter.getYRot())) < 8 && Math.abs(pitch - hunter.getXRot()) < 15;
	}
}
