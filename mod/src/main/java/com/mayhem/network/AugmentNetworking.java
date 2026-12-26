package com.mayhem.network;

import com.mayhem.Mayhem;
import com.mayhem.augment.AugmentDefinition;
import com.mayhem.augment.AugmentRegistry;
import com.mayhem.augment.AugmentService;
import com.mayhem.augment.PlayerAugmentData;
import com.mayhem.augment.SynergyDefinition;
import com.mayhem.augment.XpRules;
import com.mayhem.game.GameState;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Map;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** 증강 패킷 등록과 서버 측 처리. 클라이언트 전용 클래스를 참조하지 않는다. */
public final class AugmentNetworking {
	private AugmentNetworking() {
	}

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(AugmentStatePayload.TYPE, AugmentStatePayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(AugmentRosterPayload.TYPE, AugmentRosterPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(MonsterFactionPayload.TYPE, MonsterFactionPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(AugmentActionPayload.TYPE, AugmentActionPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(AugmentActionPayload.TYPE,
				(payload, context) -> handleAction(context.player(), payload));
	}

	private static void handleAction(ServerPlayer player, AugmentActionPayload payload) {
		if (payload.action() == AugmentActionPayload.Action.ROSTER) {
			ServerPlayNetworking.send(player, roster(player.level().getServer(), player));
			ServerPlayNetworking.send(player, MonsterFactionPayload.of(player.level().getServer()));
			return;
		}
		AugmentService.Result result = switch (payload.action()) {
			case OPEN -> AugmentService.open(player);
			case REROLL -> AugmentService.reroll(player, payload.slot());
			case PICK -> AugmentService.pick(player, payload.slot());
			case FORFEIT -> AugmentService.forfeit(player);
			case ROSTER -> throw new IllegalStateException("handled above");
		};
		if (result != AugmentService.Result.OK) {
			Mayhem.LOGGER.info("{} augment action {} failed: {}", player.getName().getString(), payload.action(), result);
			player.sendSystemMessage(Component.translatable(result.translationKey()), true);
		}
		sync(player);
	}

	/** 현재 상태를 클라이언트에 보낸다. 모드가 없는 클라이언트·테스트용 mock 플레이어에는 보내지 않는다. */
	public static void sync(ServerPlayer player) {
		if (!ServerPlayNetworking.canSend(player, AugmentStatePayload.TYPE)) {
			return;
		}
		MinecraftServer server = player.level().getServer();
		PlayerAugmentData data = AugmentService.data(player);
		Optional<AugmentStatePayload.OfferView> offer = data.offer().map(o -> new AugmentStatePayload.OfferView(
				o.tier(), GameState.get(server).fragmentRules().forTier(o.tier()), o.bonusRerolls(),
				o.slots().stream().map(slot -> slot.hidden()
						// 가려진 카드는 내용을 보내지 않는다(서버 권위). 클라이언트는 augment.mayhem.hidden 문구로 그린다.
						? new AugmentStatePayload.SlotView(com.mayhem.Mayhem.id("hidden"), slot.freeUsedUp(), List.of(), Optional.empty(),
								slot.tierOr(o.tier()))
						: new AugmentStatePayload.SlotView(slot.augment(), slot.freeUsedUp(),
						visibleTags(server, AugmentRegistry.get(server, slot.augment()).map(AugmentDefinition::tags).orElse(List.of()), Set.of()),
						AugmentRegistry.get(server, slot.augment()).flatMap(AugmentDefinition::icon), slot.tierOr(o.tier())))
						.toList(), o.canReroll(), offerSynergies(server, data, o)));
		ServerPlayNetworking.send(player, new AugmentStatePayload(data.tokens(), data.fragments(), data.rerolls(), offer,
				xpView(server, data), GameState.get(server).duelRules(), data.netheriteTokens(),
				com.mayhem.augment.NetheriteRewards.ingotCost(data)));
		if (com.mayhem.augment.Graveyard.picks(player) > 0) {
			// 보유 증강이 바뀌면 묘지 목록도 바뀐다
			com.mayhem.augment.Graveyard.sync(player, false);
		}
	}

	/** 후보 카드(가린 카드 제외)에 붙은 시너지의 지금 현황(보유 0개 포함) */
	private static List<AugmentRosterPayload.Synergy> offerSynergies(MinecraftServer server, PlayerAugmentData data,
			com.mayhem.augment.AugmentOffer offer) {
		java.util.Set<String> tags = new java.util.LinkedHashSet<>();
		offer.slots().stream().filter(slot -> !slot.hidden()).forEach(slot -> AugmentRegistry.get(server, slot.augment())
				.ifPresent(def -> tags.addAll(visibleTags(server, def.tags(), Set.of()))));
		Map<String, Integer> counts = AugmentService.tagCounts(server, data);
		List<AugmentRosterPayload.Synergy> list = new ArrayList<>();
		AugmentRegistry.synergies(server).listElements().filter(holder -> tags.contains(holder.key().identifier().getPath()))
				.forEach(holder -> list.add(synergyView(server, holder.key().identifier(), holder.value(),
						counts.getOrDefault(holder.key().identifier().getPath(), 0))));
		return list;
	}

	/** 보스전 풀에 남은 그 태그의 증강 수 */
	private static long raidTagSize(MinecraftServer server, String tag) {
		return AugmentRegistry.lookup(server).listElements()
				.filter(h -> com.mayhem.raid.BossRaid.allows(server, h.key().identifier(), h.value()) && h.value().mode().allows(GameState.get(server))
						&& (!h.value().teamOnly() || com.mayhem.augment.AugmentService.teamGame(server)) && h.value().tags().contains(tag)).count();
	}

	/** 보스전에서 켤 수 있는 단계가 하나라도 있는 시너지인지 */
	public static boolean raidSynergyVisible(MinecraftServer server, String tag) {
		var synergy = AugmentRegistry.synergies(server).get(net.minecraft.resources.ResourceKey.create(
				AugmentRegistry.SYNERGY_KEY, com.mayhem.Mayhem.id(tag)));
		long size = raidTagSize(server, tag);
		return synergy.isEmpty() || synergy.get().value().levels().stream()
				.anyMatch(level -> level.bossRaid() && level.mode().allows(true) && level.count() <= size);
	}

	/** 히든 시너지(SynergyDefinition.hidden) 태그를 뺀다. shown에 든 태그(켜진 히든 시너지)는 남긴다. */
	private static List<String> visibleTags(MinecraftServer server, List<String> tags, Set<String> shown) {
		var registry = AugmentRegistry.synergies(server);
		boolean raid = GameState.get(server).bossRaid();
		return tags.stream().filter(tag -> !raid || raidSynergyVisible(server, tag)).filter(tag -> shown.contains(tag) || registry.get(net.minecraft.resources.ResourceKey.create(
				AugmentRegistry.SYNERGY_KEY, com.mayhem.Mayhem.id(tag))).map(h -> !h.value().hidden()).orElse(true)).toList();
	}

	private static AugmentRosterPayload.Synergy synergyView(MinecraftServer server, Identifier id, SynergyDefinition def, int count) {
		GameState state = GameState.get(server);
		long reachable = state.bossRaid() ? raidTagSize(server, id.getPath()) : Long.MAX_VALUE;
		List<AugmentRosterPayload.Step> steps = new ArrayList<>();
		for (int i = 0; i < def.levels().size(); i++) {
			SynergyDefinition.Level level = def.levels().get(i);
			boolean active = def.isActive(i, count, state);
			// 단계 번호가 설명 번역 키라 목록에서 빼지 않고, 보스전에서 켤 수 없는 단계는 야생 전용으로 보내 클라이언트가 숨기게 한다
			boolean hide = !active && state.bossRaid() && (!level.bossRaid() || level.count() > reachable);
			steps.add(new AugmentRosterPayload.Step(level.count(), active,
					(hide ? AugmentDefinition.Mode.SURVIVAL : level.mode()).ordinal()));
		}
		return new AugmentRosterPayload.Synergy(id, count, steps);
	}

	static AugmentStatePayload.XpView xpView(MinecraftServer server, PlayerAugmentData data) {
		XpRules rules = GameState.get(server).xpRules();
		return new AugmentStatePayload.XpView(data.level(), data.xp(),
				clampInt(rules.totalXpForLevel(data.level())), clampInt(rules.totalXpForLevel(data.level() + 1)));
	}

	private static int clampInt(long value) {
		return (int) Math.min(Integer.MAX_VALUE, value);
	}

	/**
	 * viewer가 볼 접속자 현황. 보유 증강은 등급 → 이름 순, 시너지는 1개 이상 보유한 것만.
	 * 배틀로얄 진행 중에는 다른 플레이어 정보를 공개 범위(A12)에 맞춰 서버에서 빼고 보낸다.
	 */
	public static AugmentRosterPayload roster(MinecraftServer server, ServerPlayer viewer) {
		List<AugmentRosterPayload.Entry> entries = new ArrayList<>();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			entries.add(rosterEntry(server, player, visibility(server, viewer, player)));
		}
		return new AugmentRosterPayload(entries, GameState.get(server).duelRules(), selfStats(viewer));
	}

	/** 본인 능력치(서버 속성 값). 순서는 AugmentRosterPayload.Stat. */
	public static List<Float> selfStats(ServerPlayer player) {
		return List.of(
				player.getMaxHealth(),
				(float) player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE),
				(float) player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR),
				(float) player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS),
				(float) player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED),
				(float) (com.mayhem.augment.ModAttributes.value(player, com.mayhem.augment.ModAttributes.CRIT_CHANCE)
						+ com.mayhem.combat.Crits.weaponBonus(player.getMainHandItem())),
				(float) (com.mayhem.augment.ModAttributes.value(player, com.mayhem.augment.ModAttributes.CRIT_DAMAGE)
						+ com.mayhem.combat.Crits.weaponDamage(player.getMainHandItem())),
				(float) com.mayhem.augment.ModAttributes.value(player, com.mayhem.mining.MiningBonus.FORTUNE),
				(float) player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.LUCK),
				(float) com.mayhem.augment.ModAttributes.value(player, com.mayhem.loot.ChestLootBonus.ATTRIBUTE));
	}

	/** viewer가 target을 볼 때의 공개 범위. 자기 자신·야생·대기실은 전체 공개. */
	public static com.mayhem.game.RosterVisibility visibility(MinecraftServer server, ServerPlayer viewer,
			ServerPlayer target) {
		GameState state = GameState.get(server);
		if (viewer == target || !state.battleRoyale() || state.phase() != com.mayhem.game.GamePhase.RUNNING) {
			return com.mayhem.game.RosterVisibility.FULL;
		}
		return state.battleRoyaleSettings().rosterVisibility();
	}

	public static AugmentRosterPayload.Entry rosterEntry(MinecraftServer server, ServerPlayer player,
			com.mayhem.game.RosterVisibility visibility) {
		AugmentRosterPayload.Entry full = rosterEntry(server, player);
		return switch (visibility) {
			case FULL -> full;
			case NAMES -> new AugmentRosterPayload.Entry(full.name(), visibility, new AugmentStatePayload.XpView(0, 0, 0, 0),
					full.owned().stream().map(o -> new AugmentRosterPayload.Owned(o.augment(), o.tier(), 1, o.icon(), o.tags())).toList(),
					List.of());
			case HIDDEN -> new AugmentRosterPayload.Entry(full.name(), visibility,
					new AugmentStatePayload.XpView(0, 0, 0, 0), List.of(), List.of());
		};
	}

	public static AugmentRosterPayload.Entry rosterEntry(MinecraftServer server, ServerPlayer player) {
		PlayerAugmentData data = AugmentService.data(player);
		Map<String, Integer> tagCounts = AugmentService.tagCounts(server, data);
		// 히든 시너지는 켜진 뒤에만 드러난다
		Set<String> shownHidden = new java.util.HashSet<>();
		AugmentRegistry.synergies(server).listElements().forEach(holder -> {
			if (holder.value().hidden() && synergyView(server, holder.key().identifier(), holder.value(),
					tagCounts.getOrDefault(holder.key().identifier().getPath(), 0)).anyActive()) {
				shownHidden.add(holder.key().identifier().getPath());
			}
		});
		List<AugmentRosterPayload.Owned> owned = new ArrayList<>();
		data.owned().forEach((id, stacks) -> AugmentRegistry.get(server, id).ifPresent(
				def -> owned.add(new AugmentRosterPayload.Owned(id, def.tier(), stacks, def.icon(),
						visibleTags(server, def.tags(), shownHidden)))));
		owned.sort(Comparator.comparing(AugmentRosterPayload.Owned::tier)
				.thenComparing(o -> o.augment().toString()));
		List<AugmentRosterPayload.Synergy> synergies = new ArrayList<>();
		AugmentRegistry.synergies(server).listElements().forEach(holder -> {
			Identifier id = holder.key().identifier();
			int count = tagCounts.getOrDefault(id.getPath(), 0);
			if (count > 0 && (!holder.value().hidden() || shownHidden.contains(id.getPath()))
					&& (!GameState.get(server).bossRaid() || raidSynergyVisible(server, id.getPath()))) {
				synergies.add(synergyView(server, id, holder.value(), count));
			}
		});
		synergies.sort(Comparator.comparing(s -> s.synergy().toString()));
		return new AugmentRosterPayload.Entry(player.getPlainTextName(), com.mayhem.game.RosterVisibility.FULL,
				xpView(server, data), owned, synergies);
	}
}
