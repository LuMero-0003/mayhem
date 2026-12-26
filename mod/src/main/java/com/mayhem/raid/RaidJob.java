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
 * @param augment    고르는 순간 받는 기본 증강
 * @param effects    고유 효과(증강과 같은 형식)
 * @param kit        직업 기본템(첫 번째가 주 무기)
 * @param offhand    보조 손에 든 채로 시작하는 것
 * @param chestplate 벗을 수 없는 고유 흉갑(카드에는 보이지 않는다)
 * @param minHunters 토벌자가 이보다 적으면 나오지 않는다
 */
public record RaidJob(List<String> tags, Identifier augment, List<AugmentEffect> effects, List<GrantItemEffect> kit,
		Optional<GrantItemEffect> offhand, Identifier chestplate, int minHunters) {
	private static final Codec<GrantItemEffect> ITEM = GrantItemEffect.MAP_CODEC.codec();

	public static final Codec<RaidJob> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.listOf(1, 8).fieldOf("tags").forGetter(RaidJob::tags),
			Identifier.CODEC.fieldOf("augment").forGetter(RaidJob::augment),
			AugmentEffect.CODEC.listOf().optionalFieldOf("effects", List.of()).forGetter(RaidJob::effects),
			ITEM.listOf().optionalFieldOf("kit", List.of()).forGetter(RaidJob::kit),
			ITEM.optionalFieldOf("offhand").forGetter(RaidJob::offhand),
			Identifier.CODEC.fieldOf("chestplate").forGetter(RaidJob::chestplate),
			Codec.intRange(1, 100).optionalFieldOf("min_hunters", 1).forGetter(RaidJob::minHunters)
	).apply(i, RaidJob::new));

	public boolean suits(AugmentDefinition augment) {
		return augment.tags().stream().anyMatch(tags::contains);
	}
}
