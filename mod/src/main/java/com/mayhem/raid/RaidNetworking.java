package com.mayhem.raid;

import com.mayhem.Mayhem;
import com.mayhem.ServerMemory;
import com.mayhem.combat.SpectatorHold;
import com.mayhem.network.BossDetailPayload;
import com.mayhem.network.RaidActionPayload;
import com.mayhem.network.RaidJobsPayload;
import com.mayhem.network.RaidRollPayload;
import com.mayhem.network.RaidStatePayload;
import com.mayhem.raid.boss.SiegeGiant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** 보스전 화면 상태 보내기와 보스 고르기·준비 요청 받기. */
public final class RaidNetworking {
	private static final int SYNC_TICKS = 5;
	private static final Map<UUID, RaidStatePayload> LAST_SENT = ServerMemory.map();
	private static final Map<UUID, RaidJobsPayload> LAST_JOBS = ServerMemory.map();
	private static final Map<UUID, BossDetailPayload> LAST_DETAIL = ServerMemory.map();

	private RaidNetworking() {
	}

	static void register() {
		PayloadTypeRegistry.clientboundPlay().register(RaidStatePayload.TYPE, RaidStatePayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(RaidRollPayload.TYPE, RaidRollPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(RaidJobsPayload.TYPE, RaidJobsPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(BossDetailPayload.TYPE, BossDetailPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(RaidActionPayload.TYPE, RaidActionPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(RaidActionPayload.TYPE, (payload, context) -> action(context.player(), payload));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			LAST_SENT.remove(handler.player.getUUID());
			LAST_JOBS.remove(handler.player.getUUID());
			LAST_DETAIL.remove(handler.player.getUUID());
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % SYNC_TICKS == 0) {
				syncAll(server);
			}
		});
	}

	public static void action(ServerPlayer player, RaidActionPayload payload) {
		if (payload.pick().isPresent()) {
			Identifier id = payload.pick().get();
			if (!BossRaid.pickBoss(player, id) && !RaidJobs.pick(player, id)) {
				Mayhem.LOGGER.debug("Ignored raid pick {} from {}", id, player.getPlainTextName());
			}
		} else if (payload.redraw()) {
			RaidJobs.redraw(player);
		} else {
			BossRaid.ready(player);
		}
	}

	private static void syncAll(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!ServerPlayNetworking.canSend(player, RaidStatePayload.TYPE)) {
				continue;
			}
			RaidStatePayload view = view(player);
			if (!view.equals(LAST_SENT.getOrDefault(player.getUUID(), RaidStatePayload.INACTIVE))) {
				LAST_SENT.put(player.getUUID(), view);
				ServerPlayNetworking.send(player, view);
			}
			RaidJobsPayload jobs = RaidJobs.view(player);
			if (!jobs.equals(LAST_JOBS.getOrDefault(player.getUUID(), RaidJobsPayload.NONE))) {
				LAST_JOBS.put(player.getUUID(), jobs);
				ServerPlayNetworking.send(player, jobs);
			}
			BossDetailPayload detail = detail(player);
			if (!detail.equals(LAST_DETAIL.getOrDefault(player.getUUID(), BossDetailPayload.NONE))) {
				LAST_DETAIL.put(player.getUUID(), detail);
				ServerPlayNetworking.send(player, detail);
			}
		}
	}

	/** 토벌대가 직업을 고를 때부터 보스에게만 보일 자기 보스의 값 */
	public static BossDetailPayload detail(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		RaidState raid = RaidState.get(server);
		if (raid.phase() != RaidPhase.JOBS && !raid.phase().inArena() || !RaidTeams.isBoss(server, player.getUUID())) {
			return BossDetailPayload.NONE;
		}
		// 싸우는 동안에는 봉인이 풀릴 때 정해진 값 그대로
		RaidScaling.Row row = raid.phase().fighting() && BossBody.row() != null ? BossBody.row() : BossRaid.scaling(server);
		return BossRaid.definition(server).map(def -> new BossDetailPayload(raid.boss(), row.health(), def.basic(), def.basicInterval(),
				def.skills().stream().map(active -> active.cooldown().stream().map(row::cooldown).toList()).toList(),
				Math.round(row.cooldownCut() * 100), def.parts(), def.weakness().cold(), def.weakness().water(), def.projectiles().taken(), def.projectiles().weak(),
				def.phases().at())).orElse(BossDetailPayload.NONE);
	}

	public static RaidStatePayload view(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		RaidState raid = RaidState.get(server);
		if (raid.phase() == RaidPhase.NONE) {
			return RaidStatePayload.INACTIVE;
		}
		if (raid.phase() == RaidPhase.ROLL) {
			// 룰렛이 멈출 때까지 누가 보스인지 알리지 않는다
			return new RaidStatePayload(raid.phase(), 0, 0, 0, RaidStatePayload.INACTIVE.boss(), RaidStatePayload.Me.WATCHER);
		}
		ServerPlayer boss = RaidTeams.boss(server).orElse(null);
		boolean embodied = boss != null && BossGuard.isBoss(boss);
		return new RaidStatePayload(raid.phase(), raid.phase() == RaidPhase.JOBS ? (BossRaid.jobTicksLeft(server) + 19) / 20 : secondsLeft(raid), RaidTeams.hunterCount(server), BossRaid.readyCount(),
				new RaidStatePayload.Boss(raid.bossId().map(raid::name).orElse(""), raid.boss(), embodied ? Math.max(0, boss.getHealth()) : 0,
						embodied ? boss.getMaxHealth() : 0, embodied ? BossBody.stage(boss) : 0, SiegeGiant.armor(),
						BossRaid.definition(server).map(def -> def.phases().at()).orElse(List.of())),
				me(server, raid, player));
	}

	private static RaidStatePayload.Me me(MinecraftServer server, RaidState raid, ServerPlayer viewer) {
		UUID player = viewer.getUUID();
		if (RaidTeams.isBoss(server, player)) {
			List<RaidStatePayload.Skill> skills = new ArrayList<>();
			BossRaid.definition(server).ifPresent(def -> {
				List<BossDefinition.Active> all = def.skills();
				for (int i = 0; i < all.size(); i++) {
					skills.add(new RaidStatePayload.Skill(all.get(i).skill(), BossInput.cooldown(i), BossBody.cooldown(all.get(i).cooldown(BossBody.stage(viewer)))));
				}
			});
			return new RaidStatePayload.Me(RaidStatePayload.Role.BOSS, 0, 0, false,
					raid.phase() == RaidPhase.PICK ? BossRaid.offered() : List.of(), BossRaid.definition(server).map(def ->
					new RaidStatePayload.Skill(def.basic(), BossInput.basicCooldown(), BossInput.basicInterval(def, viewer))), skills);
		}
		return raid.hunter(player) ? new RaidStatePayload.Me(RaidStatePayload.Role.HUNTER, raid.lives(player),
				(SpectatorHold.remaining(viewer) + 19) / 20, BossRaid.isReady(player), List.of(), Optional.empty(), List.of()) : RaidStatePayload.Me.WATCHER;
	}

	/** 이 단계가 끝나기까지. 끝이 정해지지 않았으면 0 */
	private static int secondsLeft(RaidState raid) {
		RaidSettings settings = raid.settings();
		int total = switch (raid.phase()) {
			case PICK -> settings.pickSeconds();
			case SEAL -> settings.sealSeconds();
			case FIGHT -> settings.fightSeconds();
			case COLLAPSE -> settings.collapseSeconds();
			default -> 0;
		};
		return (int) Math.max(0, (total * 20L - raid.phaseTicks() + 19) / 20);
	}
}
