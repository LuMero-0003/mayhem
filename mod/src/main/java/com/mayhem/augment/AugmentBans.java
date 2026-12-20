package com.mayhem.augment;

import com.mayhem.Mayhem;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * 증강 밴(2026-12-20, SavedData {@code mayhem:augment_bans}): 밴한 증강은 해제할 때까지 모든 게임의 추첨·무작위 획득·묘지에서 빠진다
 * (관리자 지급은 그대로). 시너지 밴·해제는 그 시너지 태그를 가진 증강을 한꺼번에 넣고 뺀다(저장은 증강 목록 하나).
 * 프리셋에도 저장된다(Presets {@code banned_augments}).
 */
public final class AugmentBans extends SavedData {
	private static final Codec<AugmentBans> CODEC = RecordCodecBuilder.create(i -> i.group(
			Identifier.CODEC.listOf().optionalFieldOf("banned", List.of()).forGetter(AugmentBans::list)
	).apply(i, AugmentBans::new));

	public static final SavedDataType<AugmentBans> TYPE = new SavedDataType<>(Mayhem.id("augment_bans"), AugmentBans::new, CODEC,
			DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final Set<Identifier> banned = new LinkedHashSet<>();

	public AugmentBans() {
	}

	private AugmentBans(List<Identifier> banned) {
		this.banned.addAll(banned);
	}

	public static AugmentBans get(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	public static boolean banned(MinecraftServer server, Identifier augment) {
		return get(server).banned.contains(augment);
	}

	public List<Identifier> list() {
		return List.copyOf(banned);
	}

	public void set(Collection<Identifier> augments) {
		banned.clear();
		banned.addAll(augments);
		setDirty();
	}

	public boolean ban(Identifier augment, boolean on) {
		boolean changed = on ? banned.add(augment) : banned.remove(augment);
		if (changed) {
			setDirty();
		}
		return changed;
	}

	/** 시너지 태그를 가진 증강을 모두 밴하거나 해제한다. @return 바뀐 증강 수 */
	public static int banSynergy(MinecraftServer server, String tag, boolean on) {
		AugmentBans bans = get(server);
		int[] changed = {0};
		AugmentRegistry.lookup(server).listElements().filter(holder -> holder.value().tags().contains(tag))
				.forEach(holder -> changed[0] += bans.ban(holder.key().identifier(), on) ? 1 : 0);
		return changed[0];
	}
}
