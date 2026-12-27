package com.mayhem.client;

import com.mayhem.Mayhem;
import com.mayhem.client.fx.VisualCueManager;
import com.mayhem.network.AdminStatePayload;
import com.mayhem.network.BattleRoyaleStatePayload;
import com.mayhem.network.ClearProgressPayload;
import com.mayhem.network.ShopStatePayload;
import com.mayhem.network.AugmentRosterPayload;
import com.mayhem.network.AugmentStatePayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;

/** 클라이언트 전용 엔트리포인트. GUI·렌더링·PostEffect·키 입력은 이 소스셋에만 둔다. */
public class MayhemClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// A4: 네더라이트 주괴 설명줄에 우클릭 교환 비용을 보여 준다(판정은 서버)
		net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			if (stack.is(net.minecraft.world.item.Items.NETHERITE_INGOT)) {
				lines.add(net.minecraft.network.chat.Component.translatable("mayhem.netherite.ingot_tooltip",
						ClientAugmentState.nextIngotCost()).withStyle(style -> style.withColor(0xC77DFF)));
			}
			int forged = com.mayhem.gear.BattleForging.level(stack);
			if (forged > 0) {
				lines.add(net.minecraft.network.chat.Component.translatable("mayhem.battle_forging.tooltip", forged,
						com.mayhem.gear.BattleForging.MAX_LEVEL).withStyle(style -> style.withColor(0xFFAA55)));
			}
			if (com.mayhem.item.BoundItems.isBound(stack)) {
				lines.add(net.minecraft.network.chat.Component.translatable("mayhem.item.bound_tooltip")
						.withStyle(style -> style.withColor(0xFF6B6B)));
			}
		});
		Mayhem.LOGGER.info("[{}] client init", Mayhem.MOD_ID);
		ClientSettings.load();
		AugmentKeys.init();
		com.mayhem.client.item.ExcaliburRenderer.register();
		com.mayhem.client.item.KeraunosRenderer.register();
		com.mayhem.client.item.TriainaRenderer.register();
		com.mayhem.client.combat.CombatClient.init();
		// 접속 시 버전 확인: 서버가 묻으면 자기 버전을 답한다(판정은 서버)
		net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking.registerGlobalReceiver(
				com.mayhem.network.VersionCheckPayload.TYPE, (payload, context) -> context.responseSender()
						.sendPacket(new com.mayhem.network.VersionReplyPayload(com.mayhem.network.VersionCheck.clientVersion())));
		com.mayhem.client.raid.TelegraphRenderer.register();
		com.mayhem.client.raid.BreathPatchRenderer.register();
		com.mayhem.client.raid.TopView.register();
		com.mayhem.client.raid.HunterView.register();
		com.mayhem.client.raid.Cutscenes.register();
		com.mayhem.client.raid.RaidHud.register();
		com.mayhem.client.raid.BossRenderers.register();
		ClientPlayNetworking.registerGlobalReceiver(AugmentStatePayload.TYPE,
				(payload, context) -> ClientAugmentState.apply(payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.GraveyardPayloads.State.TYPE,
				(payload, context) -> com.mayhem.client.screen.ClientGraveyard.accept(payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.MonsterFactionPayload.TYPE,
				(payload, context) -> ClientAugmentState.applyFaction(payload));
		ClientPlayNetworking.registerGlobalReceiver(AugmentRosterPayload.TYPE,
				(payload, context) -> ClientAugmentState.applyRoster(payload));
		ClientPlayNetworking.registerGlobalReceiver(AdminStatePayload.TYPE,
				(payload, context) -> ClientAdminState.apply(payload));
		ClientPlayNetworking.registerGlobalReceiver(ClearProgressPayload.TYPE,
				(payload, context) -> ClearHud.apply(payload));
		ClientPlayNetworking.registerGlobalReceiver(ShopStatePayload.TYPE,
				(payload, context) -> ClientShopState.apply(payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.ActiveStatePayload.TYPE,
				(payload, context) -> ClientSkillState.apply(payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.VisualCuePayload.TYPE,
				(payload, context) -> VisualCueManager.play(payload.cue(), payload.ticks()));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.raid.ArenaMap.TYPE, (payload, context) -> com.mayhem.raid.Arena.clientMap(payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.RaidRollPayload.TYPE,
				(payload, context) -> com.mayhem.client.raid.BossRollOverlay.accept(payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.RaidJobsPayload.TYPE,
				(payload, context) -> com.mayhem.client.raid.RaidHud.apply(payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.BossDetailPayload.TYPE,
				(payload, context) -> com.mayhem.client.raid.RaidHud.apply(payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.GameResultPayload.TYPE,
				(payload, context) -> ClientGameResult.receive(context.client(), payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.GameHistoryPayloads.History.TYPE,
				(payload, context) -> ClientGameHistory.receive(payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.GameHistoryPayloads.Detail.TYPE,
				(payload, context) -> ClientGameHistory.receive(context.client(), payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.MinimapPayload.TYPE,
				(payload, context) -> MinimapHud.apply(payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.PartyPayload.TYPE,
				(payload, context) -> PartyHud.apply(payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.KillFeedPayload.TYPE,
				(payload, context) -> KillFeedHud.add(payload));
		ClientPlayNetworking.registerGlobalReceiver(BattleRoyaleStatePayload.TYPE,
				(payload, context) -> BattleRoyaleHud.apply(payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.LootSensePayload.TYPE,
				(payload, context) -> LootSenseClient.apply(payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.MonsterDraftPayload.TYPE,
				(payload, context) -> MonsterDraftOverlay.enqueue(payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.StartEffectPayload.TYPE,
				(payload, context) -> StartEffectOverlay.accept(payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.DamageNumberPayload.TYPE,
				(payload, context) -> com.mayhem.client.fx.DamageNumbers.accept(payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.OreSensePayload.TYPE,
				(payload, context) -> OreSenseClient.apply(payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.EspPayload.TYPE,
				(payload, context) -> EspClient.apply(payload));
		CritTooltip.register();
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.StatusAttackPayload.TYPE,
				(payload, context) -> StatusWindowClient.apply(payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.ScoutPayload.TYPE,
				(payload, context) -> ScoutClient.apply(payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.SkillAimPayload.TYPE,
				(payload, context) -> SkillAimClient.apply(payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.EnchantRevealPayload.TYPE,
				(payload, context) -> EnchantRevealClient.apply(payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.TimeWarpPayload.TYPE,
				(payload, context) -> com.mayhem.client.fx.TimeWarpClient.receive(payload));
		ClientPlayNetworking.registerGlobalReceiver(com.mayhem.network.TimeZonesPayload.TYPE,
				(payload, context) -> com.mayhem.client.fx.TimeWarpClient.receiveZones(payload));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			com.mayhem.client.fx.TimeWarpClient.reset();
			com.mayhem.client.mobility.MovementPerksClient.reset();
			ClientAugmentState.reset();
			com.mayhem.client.screen.ClientGraveyard.reset();
			ClearHud.reset();
			BattleRoyaleHud.reset();
			com.mayhem.client.raid.RaidHud.reset();
			MinimapHud.reset();
			PartyHud.reset();
			MonsterDraftOverlay.reset();
			ClientSkillState.reset();
			VisualCueManager.stop();
			ClientGameResult.reset();
			ClientGameHistory.reset();
			LootSenseClient.reset();
		com.mayhem.client.fx.DamageNumbers.reset();
			OreSenseClient.reset();
			EspClient.reset();
			ScoutClient.reset();
			EnchantRevealClient.reset();
			SkillAimClient.reset();
		});
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			MinimapHud.tick(client);
			com.mayhem.client.raid.RaidHud.tick(client);
			com.mayhem.client.raid.BossSounds.tick(client);
			com.mayhem.client.raid.FlightView.tick(client);
			AugmentKeys.tick(client);
			VisualCueManager.tick();
			ClientSkillState.tick();
			ClientGameResult.tick(client);
			com.mayhem.client.mobility.AirJumpClient.tick(client);
			com.mayhem.client.combat.CombatClient.tick(client);
			LootSenseClient.tick(client);
		com.mayhem.client.fx.DamageNumbers.tick(client);
			OreSenseClient.tick(client);
			StatusWindowClient.tick(client);
			TeammateMarkers.tick(client);
			SkillAimClient.tick(client);
			com.mayhem.client.fx.TimeWarpClient.tick(client);
			com.mayhem.client.mobility.MovementPerksClient.tick(client);
		});
		HudElementRegistry.addLast(Mayhem.id("augment_hint"), new AugmentHud());
		HudElementRegistry.addLast(Mayhem.id("clear_objectives"), new ClearHud());
		HudElementRegistry.addLast(Mayhem.id("battle_royale"), new BattleRoyaleHud());
		HudElementRegistry.addLast(Mayhem.id("minimap"), new MinimapHud());
		HudElementRegistry.addLast(Mayhem.id("party"), new PartyHud());
		HudElementRegistry.addLast(Mayhem.id("kill_feed"), new KillFeedHud());
		HudElementRegistry.addLast(Mayhem.id("active_bar"), new ActiveBarHud());
		HudElementRegistry.addLast(Mayhem.id("stun"), new StunHud());
		HudElementRegistry.addLast(Mayhem.id("respawn_guard"), new com.mayhem.client.raid.RespawnGuardHud());
		HudElementRegistry.addLast(Mayhem.id("hunter_bars"), new com.mayhem.client.raid.HunterBars());
		HudElementRegistry.addLast(Mayhem.id("start_effect"), new StartEffectOverlay());
		HudElementRegistry.addLast(Mayhem.id("raid_roll"), new com.mayhem.client.raid.BossRollOverlay());
		HudElementRegistry.addLast(Mayhem.id("monster_draft"), new MonsterDraftOverlay());
	}
}
