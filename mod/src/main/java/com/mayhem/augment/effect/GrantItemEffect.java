package com.mayhem.augment.effect;

import com.mayhem.augment.AugmentDefinition;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.resources.Identifier;

/**
 * 아이템 1회 지급: 효과가 켜지면(증강 보유·시너지 단계 달성) 게임마다 한 번 item을 count개 준다(진행 중에만).
 * components(선택)는 바닐라 아이템 컴포넌트 패치(예: {"minecraft:unbreakable": {}}).
 * raid_components(선택)는 보스전에서 components 위에 덮어쓰는 패치(예: 낮은 마법 부여).
 * raid_supply(선택)는 보스전의 지급량: 제작할 수 없으므로 처음에 여러 개 주고 일정 시간마다 보충한다(raid/RaidRefill).
 * 지급 기록은 플레이어 첨부 mayhem:granted_items(ItemGrants)에 남고 새 게임에서 비워진다.
 */
public record GrantItemEffect(Identifier item, int count, DataComponentPatch components, DataComponentPatch raidComponents,
		AugmentDefinition.Mode mode, Optional<Supply> raidSupply)
		implements AugmentEffect {
	public static final String TYPE = "grant_item";

	public static final MapCodec<GrantItemEffect> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Identifier.CODEC.fieldOf("item").forGetter(GrantItemEffect::item),
			Codec.intRange(1, 64).optionalFieldOf("count", 1).forGetter(GrantItemEffect::count),
			DataComponentPatch.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY).forGetter(GrantItemEffect::components),
			DataComponentPatch.CODEC.optionalFieldOf("raid_components", DataComponentPatch.EMPTY).forGetter(GrantItemEffect::raidComponents),
			AugmentDefinition.Mode.CODEC.optionalFieldOf("mode", AugmentDefinition.Mode.ANY).forGetter(GrantItemEffect::mode),
			Supply.CODEC.optionalFieldOf("raid_supply").forGetter(GrantItemEffect::raidSupply)
	).apply(instance, GrantItemEffect::new));

	/** 보스전: 처음에 count개, 가진 것이 max보다 적으면 every tick마다 add개 더 */
	public record Supply(int count, int every, int add, int max) {
		public static final Codec<Supply> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.intRange(1, 64).fieldOf("count").forGetter(Supply::count),
				Codec.intRange(20, 72_000).fieldOf("every").forGetter(Supply::every),
				Codec.intRange(1, 64).fieldOf("add").forGetter(Supply::add),
				Codec.intRange(1, 64).fieldOf("max").forGetter(Supply::max)
		).apply(instance, Supply::new));
	}

	@Override
	public String type() {
		return TYPE;
	}
}
