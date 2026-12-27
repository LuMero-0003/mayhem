package com.mayhem.raid;

import com.mayhem.Mayhem;
import com.mayhem.ServerMemory;
import com.mayhem.network.BossInputPayload;
import com.mayhem.network.BossSkillPayload;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 보스의 입력. 클라이언트는 조준 지점과 누름만 보내고, 보스인지·결전 중인지·공격 간격·쿨다운은 여기서 판정한다.
 * 시간은 보스전 tick으로 센다.
 */
public final class BossInput {
	/** 이 시간 동안 새 입력이 없으면 누르고 있지 않은 것으로 본다(접속 문제) */
	private static final int STALE_TICKS = 20;
	/** 조준 지점의 높이는 보스에서 이만큼까지만 */
	private static final double HEIGHT = 8;

	/** 칸 → 다시 쓸 수 있는 tick */
	private static final Map<Integer, Integer> READY = ServerMemory.map();
	private static @Nullable Vec3 aim;
	private static boolean attacking;
	private static int heardAt;
	private static int nextBasic;
	/** 방금 한 기본 공격 뒤의 간격에 곱하는 값 */
	private static int stretch = 1;
	/** 0이 아니면 그 대신 쓰는 간격 */
	private static int pause;
	private static int now;
	/** 이어 쓰기 */
	private static int chainSlot;
	private static String chainSkill = "";
	private static int chainUntil;

	private BossInput() {
	}

	public static void register() {
		PayloadTypeRegistry.serverboundPlay().register(BossInputPayload.TYPE, BossInputPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(BossSkillPayload.TYPE, BossSkillPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(BossInputPayload.TYPE, (payload, context) -> input(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(BossSkillPayload.TYPE, (payload, context) -> skill(context.player(), payload));
	}

	static void forget() {
		READY.clear();
		aim = null;
		attacking = false;
		heardAt = 0;
		nextBasic = 0;
		stretch = 1;
		pause = 0;
		now = 0;
		chainUntil = 0;
	}

	public static void input(ServerPlayer player, BossInputPayload payload) {
		if (accept(player, payload.x(), payload.y(), payload.z())) {
			attacking = payload.attacking();
			heardAt = now;
		}
	}

	public static void skill(ServerPlayer player, BossSkillPayload payload) {
		BossDefinition def = BossRaid.definition(player.level().getServer()).orElse(null);
		if (def == null || payload.slot() < 0 || payload.slot() >= def.skills().size()) {
			Mayhem.LOGGER.debug("Ignored boss skill slot {} from {}", payload.slot(), player.getPlainTextName());
			return;
		}
		if (accept(player, payload.x(), payload.y(), payload.z())) {
			use(player, def, payload.slot());
		}
	}

	private static boolean accept(ServerPlayer player, double x, double y, double z) {
		if (!BossGuard.isBoss(player) || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
			// 결전이 끝나는 순간에도 정상으로 올 수 있어 경고는 남기지 않는다
			Mayhem.LOGGER.debug("Ignored boss input from {}", player.getPlainTextName());
			return false;
		}
		aim = new Vec3(x, y, z);
		return true;
	}

	/** 지금 새 공격을 시작할 수 있는지 */
	public static boolean free(ServerPlayer boss) {
		return RaidTeams.fighting(boss.level().getServer()) && !boss.isDeadOrDying() && !boss.isSpectator() && !BossGuard.halted(boss)
				&& !Telegraphs.rooting(boss) && !BossSkills.busy();
	}

	private static void use(ServerPlayer boss, BossDefinition def, int slot) {
		if (cooldown(slot) > 0 || !free(boss)) {
			return;
		}
		BossDefinition.Active active = def.skills().get(slot);
		if (cast(boss, active.skill())) {
			if (slot == chainSlot) {
				chainUntil = 0;
			}
			READY.put(slot, now + BossBody.cooldown(active.cooldown(BossBody.stage(boss))));
		}
	}

	private static boolean cast(ServerPlayer boss, String id) {
		BossSkill skill = BossSkills.get(id);
		return skill != null && skill.cast(boss, aim == null ? boss.position() : aim, BossBody.stage(boss));
	}

	static void tick(MinecraftServer server) {
		now++;
		if (!attacking || now - heardAt > STALE_TICKS || now < nextBasic) {
			return;
		}
		ServerPlayer boss = RaidTeams.boss(server).orElse(null);
		BossDefinition def = BossRaid.definition(server).orElse(null);
		if (boss != null && def != null && BossGuard.isBoss(boss) && free(boss)) {
			stretch = 1;
			pause = 0;
			if (cast(boss, def.basic())) {
				nextBasic = now + basicInterval(def, boss);
			}
		}
	}

	/** 기본 공격 스킬이 부른다: 이번 공격 뒤에는 times배 오래 쉰다 */
	public static void stretch(int times) {
		stretch = times;
	}

	/** 기본 공격 스킬이 부른다: 이번 공격의 간격은 ticks */
	public static void pause(int ticks) {
		pause = ticks;
	}

	/** 지금 세고 있는(다 셌으면 보통의) 기본 공격 간격 */
	static int basicInterval(BossDefinition def, ServerPlayer boss) {
		return pause > 0 ? pause : def.basicInterval().get(BossBody.stage(boss)) * stretch;
	}

	/** 페이즈가 바뀌었다: 모든 쿨다운 초기화 */
	static void refresh() {
		READY.clear();
		chainUntil = 0;
		nextBasic = 0;
		stretch = 1;
		pause = 0;
	}

	/** 모든 스킬의 남은 쿨다운을 ticks만큼 줄인다 */
	static void hasten(int ticks) {
		READY.replaceAll((slot, ready) -> ready - ticks);
	}

	/** 결전이 시작된 뒤 지난 보스전 tick */
	public static int now() {
		return now;
	}

	/** 남은 쿨다운(tick) */
	public static int cooldown(int slot) {
		return now < chainUntil && slot == chainSlot ? 0 : Math.max(0, READY.getOrDefault(slot, 0) - now);
	}

	/** 다음 기본 공격까지 남은 tick */
	public static int basicCooldown() {
		return Math.max(0, nextBasic - now);
	}

	/** ticks 안에 이 스킬을 쿨다운 없이 한 번 더 쓸 수 있게 한다. 쓰지 않으면 원래 쿨다운이 그대로 흐른다. */
	public static void again(ServerPlayer boss, String skill, int ticks) {
		BossRaid.definition(boss.level().getServer()).ifPresent(def -> {
			for (int i = 0; i < def.skills().size(); i++) {
				if (def.skills().get(i).skill().equals(skill)) {
					chainSlot = i;
					chainSkill = skill;
					chainUntil = now + ticks;
				}
			}
		});
	}

	/** 지금 쓰면 이어 쓰기인지 */
	public static boolean chaining(String skill) {
		return now < chainUntil && skill.equals(chainSkill);
	}

	/** 조준 지점을 보스에서 range 칸 안으로 줄인 곳. 아직 조준한 적이 없으면 보는 방향으로 range만큼. */
	public static Vec3 aim(ServerPlayer boss, double range) {
		return within(boss, aim == null ? boss.position().add(Vec3.directionFromRotation(0, boss.getYRot()).scale(range)) : aim, range);
	}

	public static Vec3 within(ServerPlayer boss, Vec3 point, double range) {
		Vec3 from = boss.position();
		double dx = point.x - from.x;
		double dz = point.z - from.z;
		double distance = Math.hypot(dx, dz);
		if (distance <= range) {
			return new Vec3(point.x, Math.clamp(point.y, from.y - HEIGHT, from.y + HEIGHT), point.z);
		}
		return new Vec3(from.x + dx / distance * range, from.y, from.z + dz / distance * range);
	}
}
