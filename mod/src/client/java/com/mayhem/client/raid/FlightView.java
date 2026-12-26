package com.mayhem.client.raid;

import com.mayhem.raid.BossFlight;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 하늘을 나는 보스를 그릴 자리. 서버는 몸을 한 tick에 7칸 넘게 순간이동시키므로(본인 화면은 뚝뚝 끊기고 남의 화면은 늦게 따라온다)
 * 처음 본 순간부터 길({@link BossFlight.Path})을 프레임마다 따라간다.
 */
public final class FlightView {
	private static BossFlight.@Nullable Path path;
	private static int start;

	private FlightView() {
	}

	static BossFlight.@Nullable Path path(AbstractClientPlayer player) {
		BossFlight flight = player.getAttached(BossFlight.STATE);
		return flight == null ? null : flight.path();
	}

	/** 나는 중이 아니면 null */
	public static @Nullable Vec3 at(AbstractClientPlayer player, float partialTick) {
		BossFlight.Path now = path(player);
		if (now == null) {
			return null;
		}
		if (!now.equals(path)) {
			path = now;
			start = player.tickCount;
		}
		return now.at(player.tickCount - start + partialTick);
	}

	/** 다른 사람의 화면: 착지한 뒤 늦은 자리에서 미끄러지지 않게 몸도 길 위에 둔다 */
	public static void tick(Minecraft minecraft) {
		if (minecraft.level == null) {
			path = null;
			return;
		}
		for (AbstractClientPlayer player : minecraft.level.players()) {
			Vec3 at = player == minecraft.player ? null : at(player, 1);
			if (at != null) {
				player.setPos(at);
			}
		}
	}
}
