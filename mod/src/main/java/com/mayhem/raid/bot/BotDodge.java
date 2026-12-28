package com.mayhem.raid.bot;

import com.mayhem.raid.BossRaid;
import com.mayhem.raid.BreathPatches;
import com.mayhem.raid.Telegraph;
import com.mayhem.raid.Telegraphs;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** 알아챈 예고와 장판을 피할 자리를 찾는다. */
final class BotDodge {
	/** 테두리에서 이만큼 더 물러선다 */
	private static final double MARGIN = 0.5;
	private static final double[] STEPS = {1.5, 3, 4.5, 6, 8, 10, 13, 16, 20};
	private static final int TURNS = 16;
	/** 가장자리에서 이만큼 안쪽까지만 */
	private static final double RIM = 2.5;
	/** 달리며 뛰어서 한 tick에 가는 거리와 출발에 걸리는 시간 */
	private static final double PACE = 0.32;
	private static final double START = 2;

	private record Seen(int at, boolean missed) {
	}

	/** 피할 자리. hits = 그래도 맞는 예고 수, left = 가장 먼저 들어올 때까지 */
	record Escape(Vec3 to, int hits, int left) {
	}

	private final Map<Integer, Seen> seen = new HashMap<>();
	private List<Telegraphs.Pending> threats = List.of();
	private @Nullable Escape escape;
	private int decidedAt;

	/** 떠 있는 예고 가운데 이 봇이 알아챈 것 */
	void look(ServerPlayer player, BotLevel level, RandomSource random, int now) {
		List<Telegraphs.Pending> all = Telegraphs.pending();
		seen.keySet().removeIf(id -> all.stream().noneMatch(each -> each.id() == id));
		List<Telegraphs.Pending> known = new ArrayList<>();
		for (Telegraphs.Pending each : all) {
			if (each.caster() == player || each.caster().level() != player.level() || each.shape().kind() == Telegraph.Kind.TASK) {
				continue;
			}
			Seen mine = seen.computeIfAbsent(each.id(), id -> new Seen(now + level.reaction + random.nextInt(level.reaction / 2 + 1), random.nextDouble() < level.miss));
			if (!mine.missed && now >= mine.at) {
				known.add(each);
			}
		}
		threats = known;
	}

	private static boolean covers(Telegraph shape, ServerPlayer player, Vec3 feet) {
		boolean inside = shape.contains(feet);
		for (int i = 0; !inside && i < 4; i++) {
			inside = shape.contains(feet.add(i == 0 ? MARGIN : i == 1 ? -MARGIN : 0, 0, i == 2 ? MARGIN : i == 3 ? -MARGIN : 0));
		}
		return inside && shape.reaches(player.level(), feet);
	}

	/** 이 자리에 있으면 맞는 예고 수 */
	int hits(ServerPlayer player, Vec3 feet) {
		return (int) threats.stream().filter(each -> covers(each.shape(), player, feet)).count();
	}

	/** 지금 자리가 위험하면 피할 곳, 아니면 null. desired = 할 일을 하러 가려던 곳 */
	@Nullable Escape escape(ServerPlayer player, Vec3 desired, int now) {
		Vec3 feet = player.position();
		boolean burning = BreathPatches.at(feet);
		if (hits(player, feet) == 0 && !burning) {
			escape = null;
			return null;
		}
		if (escape != null && now - decidedAt < 5 && hits(player, escape.to) <= escape.hits) {
			return escape;
		}
		decidedAt = now;
		Vec3 centre = BossRaid.centre(player.level().getServer());
		double rim = BossRaid.ground(player.level().getServer()) - RIM;
		record Spot(Vec3 at, int hits, double cost) {
		}
		List<Spot> spots = new ArrayList<>();
		for (int i = 0; i < TURNS; i++) {
			double angle = Math.PI * 2 * i / TURNS;
			for (double far : STEPS) {
				Vec3 at = feet.add(Math.cos(angle) * far, 0, Math.sin(angle) * far);
				if (centre != null && at.subtract(centre).horizontalDistance() > rim) {
					break;
				}
				double arrives = START + far / PACE;
				int hits = 0;
				double cost = far * 0.6 + at.subtract(desired).horizontalDistance() * 0.25;
				for (Telegraphs.Pending each : threats) {
					// 그때까지 갈 수 있는 곳에서 맞는지
					Vec3 then = arrives <= each.left() ? at : feet.lerp(at, Math.max(0, each.left() - START) / arrives);
					if (covers(each.shape(), player, then)) {
						hits++;
						cost += 60;
					}
				}
				if (BreathPatches.at(at)) {
					cost += 40;
				}
				spots.add(new Spot(at, hits, cost));
			}
		}
		spots.sort(Comparator.comparingDouble(Spot::cost));
		int left = threats.stream().filter(each -> covers(each.shape(), player, feet)).mapToInt(Telegraphs.Pending::left).min().orElse(20);
		int tried = 0;
		for (Spot spot : spots) {
			if (++tried > 40) {
				break;
			}
			Vec3 at = BotPath.stand(player.level(), spot.at.x, feet.y, spot.at.z);
			if (at != null && BotPath.straight(player.level(), feet, at)) {
				return escape = new Escape(at, spot.hits, left);
			}
		}
		return escape = new Escape(feet, Math.max(1, hits(player, feet)), left);
	}
}
