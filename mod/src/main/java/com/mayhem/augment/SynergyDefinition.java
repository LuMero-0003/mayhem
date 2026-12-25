package com.mayhem.augment;

import com.mayhem.augment.effect.AugmentEffect;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Comparator;
import java.util.List;

/**
 * 시너지 정의. 경로: data/&lt;ns&gt;/mayhem/synergy/&lt;tag&gt;.json
 * 파일 이름(id의 path)이 증강 tags 값과 일치하는 증강 수(서로 다른 증강 기준)를 센다.
 * <b>달성한 단계를 모두 누적 적용한다</b>(2026-12-11 결정). 단계 {@code mode}가 battle_royale이면 배틀로얄에서만,
 * survival이면 야생에서만 켜진다(증강 mode와 같은 값, 기본 any).
 * {@code hidden}(2026-12-20, 히든 시너지): 켜지기 전에는 증강 카드·현황에 드러나지 않고, 켜지면 숨겨진 발전과제
 * {@code mayhem:hidden_<tag>}를 준다. 클라이언트는 주황색으로 맨 앞에 표시한다(AugmentText.HIDDEN_SYNERGIES).
 */
public record SynergyDefinition(List<Level> levels, boolean hidden) {
	public static final Codec<SynergyDefinition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Level.CODEC.listOf(1, 16).fieldOf("levels").forGetter(SynergyDefinition::levels),
			Codec.BOOL.optionalFieldOf("hidden", false).forGetter(SynergyDefinition::hidden)
	).apply(instance, SynergyDefinition::new));

	public SynergyDefinition {
		levels = levels.stream().sorted(Comparator.comparingInt(Level::count)).toList();
	}

	public SynergyDefinition(List<Level> levels) {
		this(levels, false);
	}

	/** @return 단계 index가 지금 적용되는지(개수 달성 + 모드 일치) */
	public boolean isActive(int index, int tagCount, boolean battleRoyale) {
		Level level = levels.get(index);
		return tagCount >= level.count() && level.mode().allows(battleRoyale);
	}

	/** 지금 게임 모드 기준. 보스전에서는 {@code boss_raid: false} 단계가 켜지지 않는다. */
	public boolean isActive(int index, int tagCount, com.mayhem.game.GameState state) {
		return isActive(index, tagCount, state.duelRules()) && (!state.bossRaid() || levels.get(index).bossRaid());
	}

	public record Level(int count, List<AugmentEffect> effects, AugmentDefinition.Mode mode, boolean bossRaid) {
		public static final Codec<Level> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.intRange(1, 99).fieldOf("count").forGetter(Level::count),
				AugmentEffect.CODEC.listOf().optionalFieldOf("effects", List.of()).forGetter(Level::effects),
				AugmentDefinition.Mode.CODEC.optionalFieldOf("mode", AugmentDefinition.Mode.ANY).forGetter(Level::mode),
				Codec.BOOL.optionalFieldOf("boss_raid", true).forGetter(Level::bossRaid)
		).apply(instance, Level::new));

		public Level(int count, List<AugmentEffect> effects) {
			this(count, effects, AugmentDefinition.Mode.ANY, true);
		}
	}
}
