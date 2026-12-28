package com.mayhem.raid;

import com.mayhem.augment.AugmentDefinition;
import com.mayhem.augment.effect.AugmentEffect;
import com.mayhem.augment.effect.GrantItemEffect;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.Identifier;

/**
 * 토벌자 직업 하나({@code data/<ns>/mayhem/raid_job/<id>.json}). 이름·설명은 번역 키 {@code raid_job.<ns>.<id>}, {@code .effect}.
 *
 * @param tags       어울리는 시너지: 일반 후보 3장 중 1장은 이 태그의 증강이다
 * @param avoid      직업과 반대되는 증강: 일반 후보에 덜 나온다({@code AugmentService.CLASHING_WEIGHT})
 * @param augment    고르는 순간 받는 기본 증강
 * @param effects    고유 효과(증강과 같은 형식)
 * @param kit        직업 기본템(첫 번째가 주 무기)
 * @param offhand    보조 손에 든 채로 시작하는 것
 * @param chestplate 벗을 수 없는 고유 흉갑(카드에는 보이지 않는다)
 * @param minHunters 토벌자가 이보다 적으면 나오지 않는다
 */
public record RaidJob(List<String> tags, Avoid avoid, Identifier augment, List<AugmentEffect> effects, List<GrantItemEffect> kit,
		Optional<GrantItemEffect> offhand, Identifier chestplate, int minHunters) {
	/** 반대되는 시너지와, 시너지로는 가를 수 없는 증강 */
	public record Avoid(List<String> tags, List<Identifier> augments) {
		private static final Avoid NONE = new Avoid(List.of(), List.of());
		private static final Codec<Avoid> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.listOf().optionalFieldOf("tags", List.of()).forGetter(Avoid::tags),
				Identifier.CODEC.listOf().optionalFieldOf("augments", List.of()).forGetter(Avoid::augments)
		).apply(i, Avoid::new));
	}

	private static final Codec<GrantItemEffect> ITEM = GrantItemEffect.MAP_CODEC.codec();

	public static final Codec<RaidJob> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.listOf(1, 8).fieldOf("tags").forGetter(RaidJob::tags),
			Avoid.CODEC.optionalFieldOf("avoid", Avoid.NONE).forGetter(RaidJob::avoid),
			Identifier.CODEC.fieldOf("augment").forGetter(RaidJob::augment),
			AugmentEffect.CODEC.listOf().optionalFieldOf("effects", List.of()).forGetter(RaidJob::effects),
			ITEM.listOf().optionalFieldOf("kit", List.of()).forGetter(RaidJob::kit),
			ITEM.optionalFieldOf("offhand").forGetter(RaidJob::offhand),
			Identifier.CODEC.fieldOf("chestplate").forGetter(RaidJob::chestplate),
			Codec.intRange(1, 100).optionalFieldOf("min_hunters", 1).forGetter(RaidJob::minHunters)
	).apply(i, RaidJob::new));

	/** 태그가 맞아도 {@code avoid.augments}에 적은 증강은 어울리지 않는다(단검을 쓰는 암살자에게 활 전용 약점 증강 등) */
	public boolean suits(Identifier id, AugmentDefinition augment) {
		return !avoid.augments().contains(id) && augment.tags().stream().anyMatch(tags::contains);
	}

	/** 직업과 반대되는 증강인지. 어울리는 시너지도 있으면 아니고, 보스전 전용(아군 보조)도 아니다 */
	public boolean clashes(Identifier id, AugmentDefinition augment) {
		return !suits(id, augment) && augment.mode() != AugmentDefinition.Mode.BOSS_RAID
				&& (avoid.augments().contains(id) || augment.tags().stream().anyMatch(avoid.tags()::contains));
	}
}
