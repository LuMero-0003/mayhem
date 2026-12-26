package com.mayhem.raid;

import com.mayhem.Mayhem;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** 보스전 설정과 진행 중인 판(SavedData {@code mayhem:boss_raid}). 판 도중 서버가 꺼지면 다시 켤 때 무효로 한다({@link BossRaid#recover}). */
public final class RaidState extends SavedData {
	/** slots: 0은 개발 명령 전용, 판은 1부터 돌려 쓴다. */
	private static final int SLOTS = 16;

	private static final Codec<RaidState> CODEC = RecordCodecBuilder.create(i -> i.group(
			RaidSettings.CODEC.optionalFieldOf("settings", RaidSettings.DEFAULT).forGetter(s -> s.settings),
			ItemStack.CODEC.listOf().optionalFieldOf("kit", List.of()).forGetter(s -> s.kit),
			UUIDUtil.STRING_CODEC.optionalFieldOf("chosen_boss").forGetter(s -> s.chosenBoss),
			RaidPhase.CODEC.optionalFieldOf("phase", RaidPhase.NONE).forGetter(s -> s.phase),
			Codec.LONG.optionalFieldOf("phase_ticks", 0L).forGetter(s -> s.phaseTicks),
			UUIDUtil.STRING_CODEC.optionalFieldOf("boss_player").forGetter(s -> s.bossId),
			Identifier.CODEC.optionalFieldOf("boss").forGetter(s -> s.boss),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.INT).optionalFieldOf("lives", Map.of()).forGetter(s -> s.lives),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.STRING).optionalFieldOf("names", Map.of()).forGetter(s -> s.names),
			Codec.INT.optionalFieldOf("slot", 0).forGetter(s -> s.slot),
			Codec.BOOL.optionalFieldOf("map_placed", false).forGetter(s -> s.mapPlaced),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Identifier.CODEC).optionalFieldOf("jobs", Map.of()).forGetter(s -> s.jobs)
	).apply(i, RaidState::new));

	public static final SavedDataType<RaidState> TYPE = new SavedDataType<>(Mayhem.id("boss_raid"), RaidState::new, CODEC,
			DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private RaidSettings settings;
	private List<ItemStack> kit;
	private Optional<UUID> chosenBoss;
	private RaidPhase phase;
	private long phaseTicks;
	private Optional<UUID> bossId;
	private Optional<Identifier> boss;
	/** 토벌대: 남은 목숨. 판에 참가한 토벌자는 0이어도 남아 있다. */
	private final Map<UUID, Integer> lives;
	private final Map<UUID, String> names;
	private int slot;
	/** 전용 차원에 치워야 할 맵이 있는지 */
	private boolean mapPlaced;
	/** 토벌자가 고른 직업({@link RaidJobs}) */
	private final Map<UUID, Identifier> jobs;

	public RaidState() {
		this(RaidSettings.DEFAULT, List.of(), Optional.empty(), RaidPhase.NONE, 0, Optional.empty(), Optional.empty(), Map.of(),
				Map.of(), 0, false, Map.of());
	}

	private RaidState(RaidSettings settings, List<ItemStack> kit, Optional<UUID> chosenBoss, RaidPhase phase, long phaseTicks,
			Optional<UUID> bossId, Optional<Identifier> boss, Map<UUID, Integer> lives, Map<UUID, String> names, int slot,
			boolean mapPlaced, Map<UUID, Identifier> jobs) {
		this.settings = settings;
		this.kit = kit;
		this.chosenBoss = chosenBoss;
		this.phase = phase;
		this.phaseTicks = phaseTicks;
		this.bossId = bossId;
		this.boss = boss;
		this.lives = new HashMap<>(lives);
		this.names = new HashMap<>(names);
		this.slot = slot;
		this.mapPlaced = mapPlaced;
		this.jobs = new HashMap<>(jobs);
	}

	public static RaidState get(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	public RaidSettings settings() {
		return settings;
	}

	public void setSettings(RaidSettings settings) {
		this.settings = settings;
		setDirty();
	}

	/** 관리자가 정한 기본템. 비어 있으면 {@link BossRaid}의 기본 구성을 쓴다. */
	public List<ItemStack> kit() {
		return kit.stream().map(ItemStack::copy).toList();
	}

	public void setKit(List<ItemStack> items) {
		kit = items.stream().filter(s -> !s.isEmpty()).limit(com.mayhem.game.MatchSettings.MAX_KIT).map(ItemStack::copy).toList();
		setDirty();
	}

	/** 관리자가 지정한 다음 판의 보스. 비어 있으면 무작위 */
	public Optional<UUID> chosenBoss() {
		return chosenBoss;
	}

	public void setChosenBoss(Optional<UUID> player) {
		chosenBoss = player;
		setDirty();
	}

	public RaidPhase phase() {
		return phase;
	}

	void setPhase(RaidPhase next) {
		phase = next;
		phaseTicks = 0;
		setDirty();
	}

	public long phaseTicks() {
		return phaseTicks;
	}

	long tickPhase() {
		setDirty();
		return ++phaseTicks;
	}

	public Optional<UUID> bossId() {
		return bossId;
	}

	public Optional<Identifier> boss() {
		return boss;
	}

	void setBoss(Identifier id) {
		boss = Optional.of(id);
		setDirty();
	}

	public Map<UUID, Integer> lives() {
		return Map.copyOf(lives);
	}

	public int lives(UUID player) {
		return lives.getOrDefault(player, 0);
	}

	void setLives(UUID player, int left) {
		lives.put(player, left);
		setDirty();
	}

	/** 이 판의 토벌자인지(탈락해도 참) */
	public boolean hunter(UUID player) {
		return lives.containsKey(player);
	}

	public boolean participant(UUID player) {
		return hunter(player) || bossId.filter(player::equals).isPresent();
	}

	public String name(UUID player) {
		return names.getOrDefault(player, player.toString());
	}

	public Optional<Identifier> job(UUID player) {
		return Optional.ofNullable(jobs.get(player));
	}

	void setJob(UUID player, Identifier job) {
		jobs.put(player, job);
		setDirty();
	}

	void clearJobs() {
		jobs.clear();
		setDirty();
	}

	public int slot() {
		return slot;
	}

	public boolean mapPlaced() {
		return mapPlaced;
	}

	void setMapPlaced(boolean placed) {
		mapPlaced = placed;
		setDirty();
	}

	void begin(UUID bossPlayer, Map<UUID, String> players) {
		bossId = Optional.of(bossPlayer);
		boss = Optional.empty();
		names.clear();
		names.putAll(players);
		lives.clear();
		jobs.clear();
		int each = settings.lives() + RaidScaling.extraLives(players.size() - 1);
		players.keySet().stream().filter(id -> !id.equals(bossPlayer)).forEach(id -> lives.put(id, each));
		slot = slot % SLOTS + 1;
		setPhase(RaidPhase.PICK);
	}

	void clearRun() {
		bossId = Optional.empty();
		boss = Optional.empty();
		lives.clear();
		jobs.clear();
		names.clear();
		setPhase(RaidPhase.NONE);
	}
}
