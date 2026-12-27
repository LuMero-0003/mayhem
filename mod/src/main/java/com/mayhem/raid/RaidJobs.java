package com.mayhem.raid;

import com.mayhem.Mayhem;
import com.mayhem.ServerMemory;
import com.mayhem.augment.AugmentRegistry;
import com.mayhem.augment.AugmentService;
import com.mayhem.augment.ItemGrants;
import com.mayhem.augment.effect.GrantItemEffect;
import com.mayhem.game.GameState;
import com.mayhem.item.JobChestplates;
import com.mayhem.network.RaidJobsPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 토벌자 직업: 카드 3장을 내밀고(다시 뽑기 2번), 고르면 기본 증강·고유 효과·고유 흉갑·기본템·시작 선택권을 준다.
 * 고른 직업은 {@link RaidState#job}에 남아 판이 끝날 때까지 유지된다. 고르지 않은 카드는 서버가 꺼지면 판이 무효라 저장하지 않는다.
 */
public final class RaidJobs {
	public static final ResourceKey<Registry<RaidJob>> KEY = ResourceKey.createRegistryKey(Mayhem.id("raid_job"));
	public static final int CHOICES = 3;
	private static final int REDRAWS = 2;
	/** 고르는 시간. 컷씬 동안은 흐르지 않고, 앞의 2초는 보스 카드를 보여 준다 */
	public static final int PICK_TICKS = 32 * 20;

	/** 토벌자가 고른 직업(모두에게 동기화: 보스 화면의 체력바) */
	public static final AttachmentType<Identifier> JOB = AttachmentRegistry.<Identifier>builder()
			.syncWith(Identifier.STREAM_CODEC.cast(), AttachmentSyncPredicate.all()).copyOnDeath()
			.buildAndRegister(Mayhem.id("raid_job"));

	/** 동기화하는 직업을 판의 기록에 맞춘다 */
	static void show(ServerPlayer player) {
		id(player).ifPresentOrElse(id -> player.setAttached(JOB, id), () -> player.removeAttached(JOB));
	}

	private static final class Offer {
		private List<Identifier> cards;
		/** 앞에 나온 카드까지 모두: 다시 뽑아도 나오지 않는다 */
		private final List<Identifier> seen;
		private int redraws = REDRAWS;
		private int left = PICK_TICKS;

		private Offer(List<Identifier> cards) {
			this.cards = cards;
			seen = new ArrayList<>(cards);
		}
	}

	private static final Map<UUID, Offer> OFFERS = ServerMemory.map();
	/** 테스트 전용: 직업 없이 예전 기본 구성으로 시작한다 */
	static boolean off;

	private RaidJobs() {
	}

	static void register() {
		DynamicRegistries.registerReloadable(KEY, RaidJob.CODEC);
	}

	static void forget() {
		OFFERS.clear();
	}

	private static HolderLookup.RegistryLookup<RaidJob> lookup(MinecraftServer server) {
		return server.reloadableRegistries().lookup().lookupOrThrow(KEY);
	}

	public static Optional<RaidJob> get(MinecraftServer server, Identifier id) {
		return lookup(server).get(ResourceKey.create(KEY, id)).map(Holder::value);
	}

	public static List<Identifier> ids(MinecraftServer server) {
		return lookup(server).listElementIds().map(ResourceKey::identifier).sorted().toList();
	}

	/** 이번 판에서 고른 직업 */
	public static Optional<Identifier> id(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		return GameState.get(server).bossRaid() ? RaidState.get(server).job(player.getUUID()) : Optional.empty();
	}

	public static Optional<RaidJob> of(ServerPlayer player) {
		return id(player).flatMap(id -> get(player.level().getServer(), id));
	}

	static boolean enabled(MinecraftServer server) {
		return !off && !ids(server).isEmpty();
	}

	public static boolean choosing(ServerPlayer player) {
		return OFFERS.containsKey(player.getUUID());
	}

	/** 서로 다른 카드 3장. except(앞에 나온 카드)는 뺀다 */
	private static List<Identifier> draw(MinecraftServer server, List<Identifier> except) {
		int hunters = RaidState.get(server).lives().size();
		List<Identifier> pool = new ArrayList<>(ids(server).stream().filter(id -> !except.contains(id))
				.filter(id -> get(server, id).orElseThrow().minHunters() <= hunters).toList());
		Util.shuffle(pool, server.overworld().getRandom());
		return List.copyOf(pool.subList(0, Math.min(CHOICES, pool.size())));
	}

	static void offer(ServerPlayer hunter) {
		OFFERS.put(hunter.getUUID(), new Offer(draw(hunter.level().getServer(), List.of())));
	}

	/** 아직 고르는 중이 아니면 카드를 내민다 */
	static void invite(ServerPlayer hunter) {
		if (!choosing(hunter)) {
			offer(hunter);
		}
	}

	/** 고를 수 있는 시간(tick). 고르는 중이 아니면 0 */
	static int ticksLeft(ServerPlayer hunter) {
		Offer offer = OFFERS.get(hunter.getUUID());
		return offer == null ? 0 : offer.left;
	}

	/** 테스트 전용: 이 카드 하나만 내민다 */
	static void offerOnly(ServerPlayer hunter, Identifier job) {
		OFFERS.put(hunter.getUUID(), new Offer(List.of(job)));
	}

	public static List<Identifier> offered(ServerPlayer player) {
		Offer offer = OFFERS.get(player.getUUID());
		return offer == null ? List.of() : offer.cards;
	}

	/** 카드 3장을 앞에 나오지 않은 것으로 바꾼다({@link #REDRAWS}번) */
	public static boolean redraw(ServerPlayer player) {
		Offer offer = OFFERS.get(player.getUUID());
		if (offer == null || offer.redraws <= 0) {
			return false;
		}
		offer.redraws--;
		offer.cards = draw(player.level().getServer(), offer.seen);
		offer.seen.addAll(offer.cards);
		return true;
	}

	/** 직업을 정한다. 증강과 장비는 전장에서 받는다(전장에서 늦게 고르면 바로) */
	public static boolean pick(ServerPlayer player, Identifier id) {
		Offer offer = OFFERS.get(player.getUUID());
		MinecraftServer server = player.level().getServer();
		if (offer == null || !offer.cards.contains(id) || !player.isAlive()) {
			return false;
		}
		if (get(server, id).isEmpty()) {
			return false;
		}
		OFFERS.remove(player.getUUID());
		RaidState.get(server).setJob(player.getUUID(), id);
		show(player);
		Mayhem.LOGGER.info("{} took the raid job {}", player.getPlainTextName(), id);
		if (RaidState.get(server).phase().inArena()) {
			begin(player);
		}
		return true;
	}

	/** 고른 직업의 기본 증강, 장비, 시작 선택권 */
	static void begin(ServerPlayer player) {
		RaidJob job = of(player).orElseThrow();
		// 창·활을 주는 기본 증강이 첫 칸을 차지하도록 먼저
		if (AugmentService.giveAugment(player, job.augment(), 1) == 0) {
			AugmentService.applyEffects(player);
		}
		equip(player, job);
		handOver(player, job);
		BossRaid.grantTokens(player);
	}

	/** 기본 증강이 준 무기(활·창)는 첫 칸에: 시너지가 준 것이 먼저 들어와 있을 수 있다 */
	private static void handOver(ServerPlayer player, RaidJob job) {
		var inventory = player.getInventory();
		AugmentRegistry.get(player.level().getServer(), job.augment()).stream().flatMap(def -> def.effects().stream())
				.filter(GrantItemEffect.class::isInstance).findFirst().ifPresent(effect -> {
					for (int i = 1; i < 36; i++) {
						ItemStack stack = inventory.getItem(i);
						if (BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(((GrantItemEffect) effect).item())) {
							inventory.setItem(i, inventory.getItem(0));
							inventory.setItem(0, stack);
							return;
						}
					}
				});
	}

	private static void equip(ServerPlayer player, RaidJob job) {
		JobChestplates.wear(player, job.chestplate());
		for (GrantItemEffect item : job.kit()) {
			ItemGrants.give(player, stack(item));
		}
		job.offhand().map(RaidJobs::stack).ifPresent(stack -> toOffhand(player, stack));
		RaidState raid = RaidState.get(player.level().getServer());
		for (ItemStack stack : raid.kit().isEmpty() ? commonKit() : raid.kit()) {
			EquipmentSlot slot = player.getEquipmentSlotForItem(stack);
			if (slot == EquipmentSlot.CHEST) {
				// 고유 흉갑을 벗을 수 없다
				continue;
			}
			if (slot.isArmor() && player.getItemBySlot(slot).isEmpty()) {
				player.setItemSlot(slot, stack);
			} else if (stack.has(DataComponents.BLOCKS_ATTACKS)) {
				toOffhand(player, stack);
			} else {
				ItemGrants.give(player, stack);
			}
		}
		player.getInventory().setSelectedSlot(0);
		player.connection.send(new ClientboundSetHeldSlotPacket(0));
	}

	private static void toOffhand(ServerPlayer player, ItemStack stack) {
		if (player.getOffhandItem().isEmpty()) {
			player.setItemSlot(EquipmentSlot.OFFHAND, stack);
		} else {
			ItemGrants.give(player, stack);
		}
	}

	static ItemStack stack(GrantItemEffect item) {
		ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getOptional(item.item()).orElseThrow(), item.count());
		stack.applyComponents(item.components());
		return stack;
	}

	/** 직업과 관계없이 모두가 받는 것(임시) */
	static List<ItemStack> commonKit() {
		return List.of(new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.OAK_PLANKS, 64),
				new ItemStack(Items.COOKED_BEEF, 16));
	}

	/** 고르는 단계와 봉인·결전 동안 매 tick: 시간이 다 된 사람은 첫 카드로 */
	static void tick(MinecraftServer server) {
		if (OFFERS.isEmpty() || RaidCutscenes.running()) {
			return;
		}
		for (UUID id : List.copyOf(OFFERS.keySet())) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			Offer offer = OFFERS.get(id);
			if (player != null && --offer.left <= 0) {
				pick(player, offer.cards.getFirst());
			}
		}
	}

	/** 봉인이 풀린다: 아직 고르지 않은 사람은 첫 카드로 */
	static void settle(MinecraftServer server) {
		for (UUID id : List.copyOf(OFFERS.keySet())) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player != null) {
				pick(player, OFFERS.get(id).cards.getFirst());
			}
		}
	}

	/** 직업 기본템으로 이미 받은 것과 같은 물건인지(선장의 삼지창 = 항해사 3단계의 삼지창) */
	public static boolean alreadyInKit(ServerPlayer player, GrantItemEffect item) {
		return of(player).map(job -> job.kit().stream().anyMatch(own -> own.item().equals(item.item())
				&& own.components().equals(item.components()))).orElse(false);
	}

	/** 카드에 그릴 것. 고유 흉갑은 넣지 않는다 */
	private static RaidJobsPayload.Card card(MinecraftServer server, Identifier id) {
		RaidJob job = get(server, id).orElseThrow();
		List<ItemStack> kit = new ArrayList<>(job.kit().stream().map(RaidJobs::stack).toList());
		job.offhand().map(RaidJobs::stack).ifPresent(kit::add);
		return new RaidJobsPayload.Card(id, job.augment(), AugmentRegistry.get(server, job.augment()).flatMap(def -> def.icon()), job.tags(), kit);
	}

	/** 토벌자에게 보일 직업 화면 상태. 보스는 봉인이 풀리기 전까지 토벌대 현황만 본다. 볼 것이 없으면 {@link RaidJobsPayload#NONE} */
	public static RaidJobsPayload view(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		RaidState raid = RaidState.get(server);
		boolean before = raid.phase() == RaidPhase.JOBS || raid.phase() == RaidPhase.SEAL;
		if (!before && !raid.phase().inArena() || !raid.hunter(player.getUUID()) && !(before && RaidTeams.isBoss(server, player.getUUID())) || !enabled(server)) {
			return RaidJobsPayload.NONE;
		}
		Offer offer = OFFERS.get(player.getUUID());
		List<RaidJobsPayload.Card> cards = offer == null ? List.of() : offer.cards.stream().map(id -> card(server, id)).toList();
		List<RaidJobsPayload.Member> party = new ArrayList<>();
		new java.util.TreeMap<>(raid.lives()).keySet().forEach(id ->
				party.add(new RaidJobsPayload.Member(raid.name(id), raid.job(id), BossRaid.isReady(id))));
		return new RaidJobsPayload(cards, offer == null ? 0 : offer.redraws, offer == null ? 0 : (offer.left + 19) / 20, party);
	}
}
