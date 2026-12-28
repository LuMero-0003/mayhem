package com.mayhem.raid.bot;

import com.mayhem.Mayhem;
import com.mayhem.augment.AugmentDefinition;
import com.mayhem.augment.AugmentOffer;
import com.mayhem.augment.AugmentRegistry;
import com.mayhem.augment.AugmentService;
import com.mayhem.augment.ModAttributes;
import com.mayhem.augment.effect.AttributeEffect;
import com.mayhem.raid.RaidJob;
import com.mayhem.raid.RaidJobs;
import com.mayhem.raid.RaidState;
import com.mayhem.shop.ShopService;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;

/** 직업·증강·상점 고르기. 초보는 직업에 맞는 카드를 가끔 놓친다. */
final class BotAugments {
	/** 이보다 낮은 카드뿐이면 다시 뽑는다 */
	private static final double POOR = 2.5;

	private BotAugments() {
	}

	/** 겹치지 않는 직업을, 치유사와 방패가 없으면 그것부터 */
	static void job(ServerPlayer player, RandomSource random) {
		MinecraftServer server = player.level().getServer();
		RaidState raid = RaidState.get(server);
		List<Identifier> taken = raid.lives().keySet().stream().flatMap(id -> raid.job(id).stream()).toList();
		Identifier best = null;
		double most = Double.NEGATIVE_INFINITY;
		for (Identifier card : RaidJobs.offered(player)) {
			double score = random.nextDouble() - 3 * taken.stream().filter(card::equals).count();
			if (raid.lives().size() >= 3 && (card.getPath().equals("priest") || card.getPath().equals("knight")) && !taken.contains(card)) {
				score += 1;
			}
			if (score > most) {
				most = score;
				best = card;
			}
		}
		if (best != null) {
			RaidJobs.pick(player, best);
		}
	}

	/** 할 일이 남았으면 true: 선택권을 쓰고, 남은 조각으로 선택권이나 황금 사과를 산다 */
	static boolean tend(ServerPlayer player, BotLevel level, RandomSource random) {
		var data = AugmentService.data(player);
		if (data.offer().isPresent()) {
			choose(player, data.offer().get(), level, random);
			return true;
		}
		if (data.tokens() + data.netheriteTokens() > 0) {
			return AugmentService.open(player) == AugmentService.Result.OK;
		}
		if (buy(player, "augment_token")) {
			return true;
		}
		if (player.getInventory().countItem(net.minecraft.world.item.Items.GOLDEN_APPLE) < 2 && buy(player, "golden_apple")) {
			return true;
		}
		BotSkills.arrange(player);
		return false;
	}

	private static boolean buy(ServerPlayer player, String item) {
		return ShopService.buy(player, Mayhem.id(item)) == AugmentService.Result.OK;
	}

	private static void choose(ServerPlayer player, AugmentOffer offer, BotLevel level, RandomSource random) {
		int best = 0;
		double most = Double.NEGATIVE_INFINITY;
		for (int i = 0; i < offer.slots().size(); i++) {
			var slot = offer.slots().get(i);
			double score = slot.hidden() ? 1 : score(player, slot.augment());
			score += random.nextGaussian() * (level == BotLevel.ROOKIE ? 3 : level == BotLevel.NORMAL ? 0.6 : 0.2);
			if (score > most) {
				most = score;
				best = i;
			}
		}
		if (most < POOR && level != BotLevel.ROOKIE && offer.canReroll()) {
			for (int i = 0; i < offer.slots().size(); i++) {
				if (!offer.slots().get(i).freeUsedUp() && AugmentService.reroll(player, i) == AugmentService.Result.OK) {
					// 바뀐 카드는 다음에 다시 본다
					return;
				}
			}
		}
		AugmentService.pick(player, best);
	}

	/** 직업에 맞으면 높게, 시너지를 다음 단계로 올리면 더 높게, 직업과 반대되면 낮게 */
	static double score(ServerPlayer player, Identifier id) {
		MinecraftServer server = player.level().getServer();
		AugmentDefinition def = AugmentRegistry.get(server, id).orElse(null);
		if (def == null) {
			return -5;
		}
		RaidJob job = RaidJobs.of(player).orElse(null);
		double score = 1;
		if (job != null) {
			score += job.suits(id, def) ? 3 : 0;
			score -= job.clashes(id, def) ? 4 : 0;
		}
		if (def.effects().stream().anyMatch(e -> e instanceof AttributeEffect own && own.attribute().is(ModAttributes.PRIMITIVE)) && BotItems.needsMetal(player)) {
			score -= 6;
		}
		Map<String, Integer> counts = AugmentService.tagCounts(server, AugmentService.data(player));
		for (String tag : def.tags()) {
			int have = counts.getOrDefault(tag, 0);
			if (have > 0) {
				score += 0.3;
			}
			var synergy = AugmentRegistry.synergies(server).get(ResourceKey.create(AugmentRegistry.SYNERGY_KEY, Mayhem.id(tag)));
			if (synergy.isPresent() && !tag.equals("cheat") && synergy.get().value().levels().stream().anyMatch(step -> step.count() == have + 1)) {
				score += have > 0 ? 1.5 : 0.3;
			}
			if (tag.equals("cheat") && have > 0) {
				score -= 2;
			}
		}
		return score;
	}
}
