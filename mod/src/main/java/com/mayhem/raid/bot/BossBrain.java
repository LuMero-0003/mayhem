package com.mayhem.raid.bot;

import com.mayhem.network.BossInputPayload;
import com.mayhem.network.BossSkillPayload;
import com.mayhem.raid.BossAction;
import com.mayhem.raid.BossBody;
import com.mayhem.raid.BossDefinition;
import com.mayhem.raid.BossFlight;
import com.mayhem.raid.BossGuard;
import com.mayhem.raid.BossInput;
import com.mayhem.raid.BossRaid;
import com.mayhem.raid.RaidCutscenes;
import com.mayhem.raid.RaidTeams;
import com.mayhem.raid.RespawnGuard;
import com.mayhem.raid.boss.EndCrystals;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** 보스 봇의 판단: 가장 많이 맞힐 스킬과 방향을 고르고, 쓸 스킬이 없으면 다가가 기본 공격을 한다. */
final class BossBrain {
	/** 스킬이 닿는 모양(발 가운데 기준). 실제 판정보다 조금 작게 잡는다 */
	enum Form {
		/** 바라보는 쪽 부채꼴: reach, size = 각도 */
		CONE,
		/** 바라보는 쪽 띠: reach, size = 폭 */
		LINE,
		/** 자기 둘레: reach */
		AROUND,
		/** 겨눈 자리 둘레: reach = 던지는 거리, size = 반지름 */
		SPOT,
		/** 맞히는 스킬이 아니다(엔드 수정) */
		SELF
	}

	/** need = 이만큼은 맞아야 쓴다(혼자 남은 토벌대에게는 1) */
	record Move(Form form, double reach, double size, int need) {
	}

	private static final Map<String, Move> MOVES = new HashMap<>();
	private static final String WINGBEAT = "dragon_wingbeat";
	/** 기둥이 막으면 이만큼 비껴 돌진한다(도) */
	private static final float[] ASIDE = {8, -8, 16, -16};
	/** 수정을 깨려는 토벌자는 이만큼 가까이 있는 것처럼 먼저 쫓는다 */
	private static final double GUARD = 18;

	static {
		MOVES.put("giant_fist", new Move(Form.CONE, 9.5, 84, 1));
		MOVES.put("giant_charge", new Move(Form.LINE, 23, 7.6, 1));
		MOVES.put("giant_upheaval", new Move(Form.LINE, 16, 4.6, 1));
		MOVES.put("giant_boulder", new Move(Form.SPOT, 40, 4.6, 1));
		MOVES.put("giant_leap", new Move(Form.SPOT, 14, 6, 2));
		MOVES.put("dragon_claw", new Move(Form.CONE, 8, 110, 1));
		MOVES.put("dragon_wingbeat", new Move(Form.AROUND, 11, 0, 2));
		MOVES.put("dragon_rush", new Move(Form.LINE, 26, 7, 1));
		MOVES.put("dragon_crystal", new Move(Form.SELF, 0, 0, 0));
		MOVES.put("dragon_flight", new Move(Form.SPOT, 60, 16, 1));
	}

	/** guarded = 맞는 토벌자 가운데 수정을 깨려는 사람 */
	record Plan(Vec3 aim, int hits, int guarded) {
	}

	private final BotBody bot;
	private final RandomSource random = RandomSource.create();
	private final Map<UUID, Vec3> was = new HashMap<>();
	private final Map<UUID, Vec3> drift = new HashMap<>();
	private @Nullable Vec3 aim;
	private int nextThought;
	private boolean down;

	BossBrain(BotBody bot) {
		this.bot = bot;
	}

	void tick(MinecraftServer server, BotLevel level) {
		ServerPlayer boss = bot.player();
		BossDefinition def = BossRaid.definition(server).orElse(null);
		if (def == null || !BossGuard.isBoss(boss) || boss.isDeadOrDying() || RaidCutscenes.running()) {
			return;
		}
		if (down != BossGuard.stunned(boss)) {
			down = !down;
			if (down) {
				bot.note("brought down");
			}
		}
		List<ServerPlayer> prey = prey(server, boss);
		if (prey.isEmpty()) {
			return;
		}
		int now = bot.age();
		ServerPlayer target = prey.stream().min(Comparator.comparingDouble(h -> value(boss, h, level))).orElseThrow();
		Vec3 to = ahead(target, level, 10);
		if (now >= nextThought && BossInput.free(boss)) {
			nextThought = now + Math.max(4, level.think / 2);
			if (cast(boss, def, prey, level)) {
				return;
			}
		}
		Move basic = MOVES.getOrDefault(def.basic(), new Move(Form.CONE, 8, 90, 1));
		Plan swing = best(boss, def.basic(), basic, prey, level);
		boolean near = swing.hits > 0;
		aim = near ? swing.aim : to;
		if (now % 2 == 0) {
			BossInput.input(boss, new BossInputPayload(aim.x, aim.y, aim.z, near));
		}
		BossAction action = boss.getAttached(BossBody.ACTION);
		if (action != null && action.holdsFacing(boss.level().getGameTime()) || BossFlight.flying(boss)) {
			return;
		}
		Vec3 face = aim.subtract(boss.position());
		if (face.horizontalDistanceSqr() > 0.25) {
			bot.face((float) Math.toDegrees(Math.atan2(-face.x, face.z)), 0);
		}
		// 맨 앞의 토벌자가 팔 길이보다 조금 안에 오도록
		if (to.subtract(boss.position()).horizontalDistance() > basic.reach * 0.6) {
			bot.walk(around(boss, to), false);
		}
	}

	private List<ServerPlayer> prey(MinecraftServer server, ServerPlayer boss) {
		List<ServerPlayer> prey = new ArrayList<>();
		for (ServerPlayer hunter : RaidTeams.hunters(server)) {
			if (hunter.isSpectator() || hunter.isDeadOrDying() || hunter.level() != boss.level()) {
				was.remove(hunter.getUUID());
				continue;
			}
			Vec3 before = was.put(hunter.getUUID(), hunter.position());
			Vec3 moved = before == null || before.distanceTo(hunter.position()) > 3 ? Vec3.ZERO : hunter.position().subtract(before).multiply(1, 0, 1);
			drift.merge(hunter.getUUID(), moved, (old, fresh) -> old.lerp(fresh, 0.3));
			// 부활 보호 중이거나 보이지 않는 토벌자는 노리지 않는다
			if (!RespawnGuard.active(hunter) && (!hunter.isInvisible() || hunter.distanceTo(boss) < 5)) {
				prey.add(hunter);
			}
		}
		return prey;
	}

	/** 낮을수록 먼저 쫓는다: 가깝고 약한 토벌자, 수정을 깨려는 토벌자 */
	static double value(ServerPlayer boss, ServerPlayer hunter, BotLevel level) {
		return hunter.distanceTo(boss) + 12 * hunter.getHealth() / hunter.getMaxHealth() - (level != BotLevel.ROOKIE && BotMechanics.breaking(hunter) ? GUARD : 0);
	}

	/** ticks 뒤에 있을 자리. 실력이 좋을수록 앞을 본다 */
	private Vec3 ahead(ServerPlayer hunter, BotLevel level, int ticks) {
		return hunter.position().add(drift.getOrDefault(hunter.getUUID(), Vec3.ZERO).scale(ticks * level.lead * 0.6));
	}

	// ---- 스킬 ----

	private boolean cast(ServerPlayer boss, BossDefinition def, List<ServerPlayer> prey, BotLevel level) {
		int chosen = -1;
		double most = 0;
		Vec3 at = null;
		for (int slot = 0; slot < def.skills().size(); slot++) {
			if (BossInput.cooldown(slot) > 0) {
				continue;
			}
			String skill = def.skills().get(slot).skill();
			Move move = MOVES.getOrDefault(skill, new Move(Form.SPOT, 12, 4, 1));
			Plan plan = best(boss, skill, move, prey, level);
			double score;
			if (move.form == Form.SELF) {
				// 다쳤을 때, 토벌대에게서 먼 쪽에. 이미 여럿 남아 있으면 아낀다
				score = boss.getHealth() < boss.getMaxHealth() * 0.97 ? EndCrystals.alive().size() < 4 ? 1.6 : 0.5 : 0;
			} else {
				boolean lonely = prey.size() < move.need;
				score = plan.hits >= move.need || plan.guarded > 0 || lonely && plan.hits > 0 ? plan.hits + plan.guarded * 0.75 : 0;
				// 두 번째 단계의 날갯짓은 쏘려는 사람이 여럿일 때 화살을 튕겨 낸다
				if (skill.equals(WINGBEAT) && level != BotLevel.ROOKIE && BossBody.currentStage() >= 1) {
					long drawing = prey.stream().filter(h -> h.isUsingItem() && BotMechanics.facing(h, boss.position().add(0, boss.getBbHeight() / 2, 0))).count();
					score += drawing >= 2 ? drawing * 0.6 : 0;
				}
				// 점프 스킬은 오래 기다려야 하니 둘 이상일 때 더 아낀다. 이어 쓰기는 놓치지 않는다
				score += score > 0 && BossInput.chaining(skill) ? 2 : 0;
			}
			if (score > 0 && score + random.nextDouble() * 0.5 > most) {
				most = score;
				chosen = slot;
				at = plan.aim;
			}
		}
		if (chosen < 0) {
			return false;
		}
		double off = level.spread * 0.25;
		aim = at.add(random.nextGaussian() * off, 0, random.nextGaussian() * off);
		String skill = def.skills().get(chosen).skill();
		if (skill.equals(BotMechanics.CHARGE) && level != BotLevel.ROOKIE && BotMechanics.blocked(boss, aim)) {
			aim = at;
		}
		BossInput.input(boss, new BossInputPayload(aim.x, aim.y, aim.z, false));
		Vec3 face = aim.subtract(boss.position());
		if (face.horizontalDistanceSqr() > 0.25) {
			bot.face((float) Math.toDegrees(Math.atan2(-face.x, face.z)), 0);
		}
		BossInput.skill(boss, new BossSkillPayload(chosen, aim.x, aim.y, aim.z));
		return true;
	}

	/** 가장 많이 맞는 곳 */
	Plan best(ServerPlayer boss, String skill, Move move, List<ServerPlayer> prey, BotLevel level) {
		Vec3 from = boss.position();
		List<Vec3> spots = prey.stream().map(hunter -> ahead(hunter, level, 16)).toList();
		if (move.form == Form.SELF) {
			return new Plan(hideout(boss, spots), 0, 0);
		}
		List<Vec3> aims = new ArrayList<>(spots);
		for (int i = 0; i < spots.size(); i++) {
			for (int j = i + 1; j < spots.size(); j++) {
				aims.add(spots.get(i).lerp(spots.get(j), 0.5));
			}
		}
		boolean charge = skill.equals(BotMechanics.CHARGE);
		if (charge) {
			for (Vec3 spot : spots) {
				for (float turn : ASIDE) {
					aims.add(from.add(spot.subtract(from).yRot((float) Math.toRadians(turn))));
				}
			}
		}
		List<Boolean> guarded = prey.stream().map(hunter -> level != BotLevel.ROOKIE && BotMechanics.breaking(hunter)).toList();
		// 서툰 보스는 가끔 기둥을 보지 못한다
		boolean careful = level != BotLevel.ROOKIE || random.nextDouble() >= level.miss;
		Plan best = new Plan(spots.getFirst(), 0, 0);
		for (Vec3 at : aims) {
			if (charge && careful && BotMechanics.blocked(boss, at)) {
				continue;
			}
			int hits = 0;
			int guards = 0;
			for (int i = 0; i < spots.size(); i++) {
				if (hits(move, from, at, spots.get(i))) {
					hits++;
					guards += guarded.get(i) ? 1 : 0;
				}
			}
			if (hits + guards * 0.75 > best.hits + best.guarded * 0.75) {
				best = new Plan(at, hits, guards);
			}
		}
		return best;
	}

	/** 수정을 떨어뜨릴 곳: 토벌대에게서 멀고, 내가 지킬 수 있게 너무 멀지 않은 자리 */
	static Vec3 hideout(ServerPlayer boss, List<Vec3> hunters) {
		MinecraftServer server = boss.level().getServer();
		Vec3 centre = BossRaid.centre(server);
		double rim = BossRaid.ground(server) - 10;
		Vec3 best = boss.position();
		double most = Double.NEGATIVE_INFINITY;
		for (int i = 0; i < 16; i++) {
			Vec3 way = Vec3.directionFromRotation(0, i * 22.5F);
			for (double far = 8; far <= 24; far += 4) {
				Vec3 at = boss.position().add(way.scale(far));
				if (at.subtract(centre).horizontalDistance() > rim) {
					break;
				}
				double score = hunters.stream().mapToDouble(hunter -> hunter.subtract(at).horizontalDistance()).min().orElse(0) - far * 0.5;
				if (score > most) {
					most = score;
					best = at;
				}
			}
		}
		return best;
	}

	static boolean hits(Move move, Vec3 from, Vec3 aim, Vec3 spot) {
		Vec3 to = spot.subtract(from).multiply(1, 0, 1);
		Vec3 way = aim.subtract(from).multiply(1, 0, 1);
		double distance = to.length();
		if (way.lengthSqr() < 0.01) {
			way = new Vec3(1, 0, 0);
		}
		Vec3 front = way.normalize();
		return switch (move.form) {
			case AROUND -> distance <= move.reach;
			case CONE -> distance <= move.reach && (distance < 0.5 || Math.toDegrees(Math.acos(Math.clamp(to.normalize().dot(front), -1, 1))) <= move.size / 2);
			case LINE -> {
				double along = to.dot(front);
				yield along >= -0.5 && along <= move.reach && Math.sqrt(Math.max(0, to.lengthSqr() - along * along)) <= move.size / 2;
			}
			case SPOT -> {
				Vec3 land = way.length() <= move.reach ? way : front.scale(move.reach);
				yield to.distanceTo(land) <= move.size;
			}
			case SELF -> false;
		};
	}

	// ---- 기둥 ----

	/** 기둥을 돌아서 to로 가는 방향 */
	private static Vec3 around(ServerPlayer boss, Vec3 to) {
		Vec3 way = to.subtract(boss.position()).multiply(1, 0, 1);
		double far = way.length();
		Vec3 front = way.normalize();
		for (Vec3 pillar : BotMechanics.pillars(boss)) {
			Vec3 at = pillar.subtract(boss.position()).multiply(1, 0, 1);
			double along = at.dot(front);
			Vec3 side = at.subtract(front.scale(along));
			if (along > 0 && along < Math.min(far, 12) && side.length() < 5) {
				// 기둥의 반대쪽으로 비킨다
				Vec3 out = side.lengthSqr() < 0.01 ? new Vec3(-front.z, 0, front.x) : side.normalize().scale(-1);
				return front.scale(0.5).add(out);
			}
		}
		return way;
	}
}
