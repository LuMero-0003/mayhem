package com.mayhem.combat;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;

/** 시험용 플레이어는 크리에이티브로 고정돼 증강 대상에서 빠진다(Targets.canHit): 몸에 닿은 순간의 처리를 직접 부른다. */
public final class MagicMissileTestAccess {
	private MagicMissileTestAccess() {
	}

	/** ticks 뒤가 된 것처럼 메아리를 친다 */
	public static void echo(net.minecraft.server.MinecraftServer server, int ticks) {
		MagicMissile.echo(server.getTickCount() + ticks);
	}

	/** 보스의 몸 앞까지 날아가 맞힌다. 닿지 않으면 false */
	public static boolean strike(MagicMissile missile, Player target) {
		for (int i = 0; i < 20 && missile.isAlive(); i++) {
			if (com.mayhem.raid.BossParts.clip(target, missile.position(), missile.position().add(missile.getDeltaMovement()), 0) != null) {
				missile.onHitEntity(new EntityHitResult(target));
				missile.discard();
				return true;
			}
			missile.tick();
		}
		return false;
	}
}
