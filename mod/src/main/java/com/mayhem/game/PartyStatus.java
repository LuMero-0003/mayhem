package com.mayhem.game;

import com.mayhem.ServerMemory;
import com.mayhem.combat.SpectatorHold;
import com.mayhem.network.PartyPayload;
import com.mayhem.network.PartyPayload.Member;
import com.mayhem.network.PartyPayload.Status;
import com.mayhem.raid.RaidPhase;
import com.mayhem.raid.RaidState;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * 팀 HUD에 보일 팀원 상태(2026-12-26): 보스전 토벌대와 배틀로얄 팀전. 멀리 있거나 다른 차원인 팀원의 체력은 바닐라가
 * 보내지 않아 서버가 보낸다. 적의 정보는 보내지 않는다.
 */
public final class PartyStatus {
	private static final int SYNC_TICKS = 5;
	private static final int GREEN = 0xFF55FF55;
	private static final PartyPayload EMPTY = new PartyPayload(List.of());
	private static final Map<UUID, PartyPayload> LAST_SENT = ServerMemory.map();

	private PartyStatus() {
	}

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(PartyPayload.TYPE, PartyPayload.CODEC);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> LAST_SENT.remove(handler.player.getUUID()));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % SYNC_TICKS == 0) {
				syncAll(server);
			}
		});
	}

	private static void syncAll(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!ServerPlayNetworking.canSend(player, PartyPayload.TYPE)) {
				continue;
			}
			PartyPayload view = view(server, player);
			if (!view.equals(LAST_SENT.getOrDefault(player.getUUID(), EMPTY))) {
				LAST_SENT.put(player.getUUID(), view);
				ServerPlayNetworking.send(player, view);
			}
		}
	}

	/** 이름순(자리가 바뀌지 않게), 탈락자는 뒤로 */
	public static PartyPayload view(MinecraftServer server, ServerPlayer viewer) {
		GameState state = GameState.get(server);
		List<Member> members = new ArrayList<>();
		if (state.bossRaid()) {
			RaidState raid = RaidState.get(server);
			if (raid.phase() != RaidPhase.NONE && raid.phase() != RaidPhase.ROLL && raid.hunter(viewer.getUUID())) {
				raid.lives().forEach((id, lives) -> {
					if (!id.equals(viewer.getUUID())) {
						members.add(member(server, id, raid.name(id), lives, GREEN, raid.job(id)));
					}
				});
			}
		} else if (state.battleRoyale() && state.phase() != GamePhase.LOBBY) {
			BattleRoyaleRun run = state.battleRoyaleRun();
			int color = viewer.getTeamColor() != 0xFFFFFF ? 0xFF000000 | viewer.getTeamColor() : GREEN;
			run.lives().forEach((id, lives) -> {
				if (!id.equals(viewer.getStringUUID()) && run.sameTeam(id, viewer.getStringUUID())) {
					members.add(member(server, UUID.fromString(id), run.names().getOrDefault(id, id), lives, color, Optional.empty()));
				}
			});
		}
		members.sort(Comparator.comparing((Member m) -> m.status() == Status.OUT).thenComparing(Member::name));
		return new PartyPayload(members);
	}

	private static Member member(MinecraftServer server, UUID id, String name, int lives, int color,
			Optional<Identifier> job) {
		ServerPlayer player = server.getPlayerList().getPlayer(id);
		if (lives <= 0) {
			return new Member(name, Status.OUT, 0, 1, 0, 0, 0, color, job);
		}
		if (player == null) {
			return new Member(name, Status.OFFLINE, 0, 1, 0, lives, 0, color, job);
		}
		int wait = Math.max(SpectatorHold.remaining(player), BrRespawn.remaining(player));
		return new Member(name, wait > 0 ? Status.WAITING : Status.ALIVE, half(player.getHealth()), half(player.getMaxHealth()),
				half(player.getAbsorptionAmount()), lives, (wait + 19) / 20, color, job);
	}

	/** 반 칸 단위(조금씩 회복할 때마다 보내지 않게). 살아 있으면 0으로 보이지 않는다 */
	private static float half(float value) {
		return (float) Math.ceil(value * 2) / 2;
	}
}
