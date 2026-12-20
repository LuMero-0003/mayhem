package com.mayhem.augment;

import com.mayhem.Mayhem;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/**
 * 히든 시너지 올림포스(2026-12-21, 포세이돈 + 키클롭스 삼형제): 켜지면 제우스·하데스 중 하나를 고르는 네더라이트 카드를
 * 리롤 없이 연다({@link AugmentService#openChoice}). 다른 후보가 열려 있거나 전투 중이면 게임 표식 {@link #PENDING}으로
 * 기다렸다가 1초마다 다시 연다. 두 증강은 {@code exclusive}라 다른 경로로는 나오지 않는다.
 */
public final class Olympus {
	public static final String PENDING = "olympus_pending";
	public static final List<Identifier> GODS = List.of(Mayhem.id("zeus"), Mayhem.id("hades"));

	private Olympus() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 == 0) {
				server.getPlayerList().getPlayers().forEach(Olympus::tryOpen);
			}
		});
	}

	static void request(ServerPlayer player) {
		AugmentMarks.set(player, PENDING, 1);
		player.sendSystemMessage(Component.translatable("mayhem.augment.olympus").withStyle(net.minecraft.ChatFormatting.GOLD));
		tryOpen(player);
	}

	private static void tryOpen(ServerPlayer player) {
		if (AugmentMarks.get(player, PENDING, 0) > 0 && player.isAlive()
				&& AugmentService.openChoice(player, AugmentTier.NETHERITE, GODS)) {
			AugmentMarks.set(player, PENDING, 0);
		}
	}
}