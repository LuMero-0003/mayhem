package com.mayhem.game;

import com.mayhem.augment.AugmentDefinition;
import com.mayhem.augment.AugmentRegistry;
import com.mayhem.combat.DamageCredit;
import com.mayhem.network.KillFeedPayload;
import java.util.Optional;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.jspecify.annotations.Nullable;

/**
 * 배틀로얄 킬로그(2026-12-20): 플레이어가 죽으면 처치자·처치 방법·피처치자를 모두에게 S2C {@code mayhem:kill_feed}로 보낸다
 * (클라이언트 오른쪽 위 KillFeedHud). 처치 방법은 결과 화면 피해 로그와 같은 분류(DamageCredit.describe → GameResults.logKey):
 * 무기·증강(아이콘)·디버프·소환수, 처치자가 직접 준 피해가 아니면(낙하 등) 그 피해 종류.
 */
public final class BrKillFeed {
	private BrKillFeed() {
	}

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(KillFeedPayload.TYPE, KillFeedPayload.CODEC);
		// 배틀로얄 밖(대기실·야생·게임 종료 뒤)의 플레이어 사망도 킬로그로(2026-12-21). 배틀로얄 참가자 사망은 BattleRoyale이 보낸다.
		net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (!(entity instanceof ServerPlayer victim)) {
				return;
			}
			MinecraftServer server = victim.level().getServer();
			GameState state = GameState.get(server);
			if (BattleRoyale.isRunning(state) && state.battleRoyaleRun().livesOf(victim.getStringUUID()) > 0) {
				return;
			}
			send(server, victim, killer(server, victim, source), source, false);
		});
	}

	/** 처치자: 피해 원인 플레이어(소환수는 주인) → 공격자 없는 피해의 주인(낙뢰 등) → 바닐라 마지막으로 때린 플레이어 */
	static @Nullable ServerPlayer killer(MinecraftServer server, ServerPlayer victim, DamageSource source) {
		if (com.mayhem.pet.TamerBonus.creditedPlayer(server, source.getEntity()) instanceof ServerPlayer p && p != victim) {
			return p;
		}
		if (source.getEntity() == null && DamageCredit.attacker(victim, source) instanceof ServerPlayer p && p != victim) {
			return p;
		}
		return victim.getKillCredit() instanceof ServerPlayer p && p != victim ? p : null;
	}

	public static void send(MinecraftServer server, ServerPlayer victim, @Nullable ServerPlayer killer, DamageSource source,
			boolean out) {
		KillFeedPayload payload = payload(server, victim, killer, source, out);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (ServerPlayNetworking.canSend(player, KillFeedPayload.TYPE)) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}

	public static KillFeedPayload payload(MinecraftServer server, ServerPlayer victim, @Nullable ServerPlayer killer,
			DamageSource source, boolean out) {
		String method = null;
		Optional<Identifier> icon = Optional.empty();
		if (killer != null) {
			DamageCredit.Credit credit = DamageCredit.describe(victim, source);
			if (credit != null && credit.attacker() == killer) {
				method = GameResults.logKey(credit);
				icon = icon(server, method);
			}
		}
		String type = source.typeHolder().unwrapKey().map(k -> k.identifier().getPath()).orElse("generic");
		int killerType = KillFeedPayload.PLAYER;
		if (killer == null) {
			if (type.equals("generic_kill")) {
				killerType = KillFeedPayload.COMMAND;
			} else if (source.getEntity() != null && source.getEntity() != victim || SELF_CAUSES.contains(type)) {
				// 몬스터·낙사 같은 본인 과실: 처치자 = 본인
				killerType = KillFeedPayload.SELF;
			} else {
				killerType = KillFeedPayload.UNKNOWN;
			}
		}
		if (method == null && source.getEntity() != null && source.getEntity() != victim) {
			// 몹에게 죽음: 그 몹(스폰 알 아이콘)
			method = "o|" + net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(source.getEntity().getType());
		}
		if (method == null) {
			method = "env|" + source.typeHolder().unwrapKey().map(k -> k.identifier().toString()).orElse("generic");
		}
		ServerPlayer shown = killerType == KillFeedPayload.PLAYER ? killer : killerType == KillFeedPayload.SELF ? victim : null;
		return new KillFeedPayload(killerType, shown == null ? "" : shown.getPlainTextName(),
				shown == null ? 0xFFFFFF : shown.getTeamColor(), victim.getPlainTextName(), victim.getTeamColor(), method, icon, out);
	}

	/** 처치자 없이 죽었을 때 본인 과실로 보는 피해 종류(바닐라 damage_type 경로) */
	static final java.util.Set<String> SELF_CAUSES = java.util.Set.of("fall", "ender_pearl", "stalagmite", "falling_stalactite",
			"lava", "hot_floor", "in_fire", "on_fire", "campfire", "drown", "dry_out", "out_of_world", "outside_border", "starve",
			"cactus", "sweet_berry_bush", "fly_into_wall", "in_wall", "cramming", "freeze", "wither", "magic", "falling_block",
			"falling_anvil", "lightning_bolt", "explosion", "bad_respawn_point");

	/** 증강(a|·p|)이면 그 증강의 아이콘 */
	private static Optional<Identifier> icon(MinecraftServer server, String method) {
		if (method.startsWith("s|")) {
			// 시너지: 그 시너지 태그를 가진 증강 중 id가 가장 앞선 것의 아이콘
			Identifier synergy = Identifier.tryParse(method.substring(2));
			return synergy == null ? Optional.empty() : AugmentRegistry.lookup(server).listElements()
					.filter(h -> h.value().tags().contains(synergy.getPath()) && h.value().icon().isPresent())
					.sorted(java.util.Comparator.comparing(h -> h.key().identifier().toString()))
					.findFirst().flatMap(h -> h.value().icon());
		}
		if (!method.startsWith("a|") && !method.startsWith("p|")) {
			return Optional.empty();
		}
		Identifier id = Identifier.tryParse(method.substring(2));
		return id == null ? Optional.empty() : AugmentRegistry.get(server, id).flatMap(AugmentDefinition::icon);
	}
}
