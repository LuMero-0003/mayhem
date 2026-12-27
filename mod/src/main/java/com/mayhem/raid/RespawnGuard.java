package com.mayhem.raid;

import com.mayhem.Mayhem;
import com.mayhem.ServerMemory;
import com.mayhem.combat.DamageCredit;
import com.mayhem.fx.SkillFx;
import com.mayhem.skill.ModSounds;
import com.mayhem.skill.Skills;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 부활 보호(2026-12-27): 다시 나타난 소환 구역 안에 있는 동안 최대 10초 무적. 피해·밀치기를 받지 않으므로 맞아야 걸리는 기절·끌려가기도 없다.
 * 구역에서 나오거나 보스를 공격하거나 시간이 지나면 바로 풀리고, 되돌아가도 다시 켜지지 않는다. /kill과 공허는 막지 않는다.
 */
public final class RespawnGuard {
	public static final int TICKS = 200;
	/** 소환 구역: 진지 가운데에서 이만큼 */
	public static final float RADIUS = 6;
	/** 몸을 감싼 막과 소환 구역의 테두리 */
	public static final String SHELL = "respawn_shell";
	public static final String ZONE = "respawn_zone";

	/** 끝나는 게임 시각. 화면 표시용으로 모두에게 동기화한다 */
	public static final AttachmentType<Long> UNTIL = AttachmentRegistry.<Long>builder()
			.syncWith(ByteBufCodecs.VAR_LONG.cast(), AttachmentSyncPredicate.all())
			.buildAndRegister(Mayhem.id("respawn_guard"));

	private static final class Guard {
		private final ServerPlayer player;
		private final Vec3 centre;
		private int left = TICKS;

		private Guard(ServerPlayer player, Vec3 centre) {
			this.player = player;
			this.centre = centre;
		}
	}

	private static final Map<UUID, Guard> GUARDS = ServerMemory.map();

	private RespawnGuard() {
	}

	static void register() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damageTaken, blocked) -> {
			if (!GUARDS.isEmpty() && BossGuard.isBoss(entity)) {
				struck(entity, source);
			}
		});
	}

	/** 직접 공격한 사람만 풀린다: 남아 있던 디버프, 소환수, 스스로 쏘는 포탑은 아니다 */
	private static void struck(LivingEntity boss, DamageSource source) {
		DamageCredit.Credit credit = RaidBalance.turretArrow(source) ? null : DamageCredit.describe(boss, source);
		if (credit != null && (credit.source() == DamageCredit.Source.WEAPON || credit.source() == DamageCredit.Source.AUGMENT)
				&& active(credit.attacker())) {
			end(GUARDS.get(credit.attacker().getUUID()), true);
		}
	}

	/** 서버에서만 */
	public static boolean active(Entity entity) {
		Guard guard = GUARDS.get(entity.getUUID());
		return guard != null && guard.player == entity;
	}

	static void start(ServerPlayer player, Vec3 centre) {
		GUARDS.put(player.getUUID(), new Guard(player, centre));
		player.setAttached(UNTIL, player.level().getGameTime() + TICKS);
		player.clearFire();
		SkillFx.spawn(player.level(), player.position(), SHELL, 1.25F, TICKS, player);
		SkillFx.spawn(player.level(), centre, ZONE, RADIUS, TICKS, player);
		Skills.sound(player, ModSounds.SKILL_DIVINE, 1.2F);
	}

	/** 매 tick. 싸움이 끝났으면 모두 푼다 */
	static void tick(boolean fighting) {
		for (Guard guard : List.copyOf(GUARDS.values())) {
			ServerPlayer player = guard.player;
			boolean gone = player.isRemoved() || !player.isAlive();
			if (!fighting || gone || --guard.left <= 0 || player.position().subtract(guard.centre).horizontalDistance() > RADIUS) {
				end(guard, fighting && !gone);
			}
		}
	}

	private static void end(Guard guard, boolean sound) {
		GUARDS.remove(guard.player.getUUID());
		guard.player.removeAttached(UNTIL);
		if (sound) {
			Skills.sound(guard.player, ModSounds.SKILL_GUARD_END, 1);
		}
	}
}
