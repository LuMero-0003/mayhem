package com.mayhem.raid;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.Identifier;

/**
 * 보스 증강 하나({@code data/<ns>/mayhem/boss/<id>.json}): 전투맵, 몸(크기·이동 속도 배율·받는 피해 배율), 기본 공격과 간격(tick),
 * 액티브 3개. 스킬 동작은 코드(BossSkills). 이름·설명은 번역 키 {@code boss.<ns>.<id>}.
 */
public record BossDefinition(Identifier arena, float scale, float speed, float damageTaken, String basic, int basicInterval,
		List<Active> actives) {
	public static final int ACTIVES = 3;

	/** cooldown은 tick */
	public record Active(String skill, int cooldown) {
		static final Codec<Active> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.fieldOf("skill").forGetter(Active::skill),
				Codec.intRange(1, 20 * 600).fieldOf("cooldown").forGetter(Active::cooldown)).apply(i, Active::new));
	}

	public static final Codec<BossDefinition> CODEC = RecordCodecBuilder.create(i -> i.group(
			Identifier.CODEC.fieldOf("arena").forGetter(BossDefinition::arena),
			Codec.floatRange(0.5F, 8F).fieldOf("scale").forGetter(BossDefinition::scale),
			Codec.floatRange(0.1F, 5F).optionalFieldOf("speed", 1F).forGetter(BossDefinition::speed),
			Codec.floatRange(0.1F, 5F).optionalFieldOf("damage_taken", 1F).forGetter(BossDefinition::damageTaken),
			Codec.STRING.fieldOf("basic").forGetter(BossDefinition::basic),
			Codec.intRange(1, 200).fieldOf("basic_interval").forGetter(BossDefinition::basicInterval),
			Active.CODEC.listOf(ACTIVES, ACTIVES).fieldOf("actives").forGetter(BossDefinition::actives)
	).apply(i, BossDefinition::new));
}
