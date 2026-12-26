package com.mayhem.augment;

import com.mayhem.augment.effect.AugmentEffect;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import java.util.Locale;
import net.minecraft.util.StringRepresentable;

/**
 * 데이터팩으로 정의되는 증강 1개. 경로: data/&lt;ns&gt;/mayhem/augment/&lt;id&gt;.json
 * 이름·설명은 id에서 파생한 번역 키(augment.&lt;ns&gt;.&lt;path&gt;, .desc)를 쓴다.
 */
public record AugmentDefinition(AugmentTier tier, List<String> tags, int maxStacks, List<AugmentEffect> effects,
		Mode mode, Optional<Identifier> icon, Optional<UnlockCondition> unlock, List<Identifier> requires,
		Optional<Integer> maxLevel, int beforeTicks, double weight, boolean teamOnly, boolean exclusive, List<Identifier> paired,
		boolean bossRaid) {
	public static final Codec<AugmentDefinition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			AugmentTier.CODEC.fieldOf("tier").forGetter(AugmentDefinition::tier),
			Codec.STRING.listOf().optionalFieldOf("tags", List.of()).forGetter(AugmentDefinition::tags),
			Codec.intRange(1, 99).optionalFieldOf("max_stacks", 1).forGetter(AugmentDefinition::maxStacks),
			AugmentEffect.CODEC.listOf().optionalFieldOf("effects", List.of()).forGetter(AugmentDefinition::effects),
			Mode.CODEC.optionalFieldOf("mode", Mode.ANY).forGetter(AugmentDefinition::mode),
			// 카드·액티브 슬롯에 그릴 아이템 id(없으면 등급 재료)
			Identifier.CODEC.optionalFieldOf("icon").forGetter(AugmentDefinition::icon),
			// 에메랄드(히든) 증강의 획득 조건
			UnlockCondition.CODEC.optionalFieldOf("unlock").forGetter(AugmentDefinition::unlock),
			// 이 증강들을 모두 보유해야 추첨·무작위 획득 후보에 나온다(연계 증강, 예: 부메랑 도끼 ← 도끼 투척)
			Identifier.CODEC.listOf().optionalFieldOf("requires", List.of()).forGetter(AugmentDefinition::requires),
			// 증강 레벨이 이 값 이하일 때만 나온다(대기만성)
			Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("max_level").forGetter(AugmentDefinition::maxLevel),
			// 게임 진행 시간이 이 tick 전일 때만 나온다, 0 = 제한 없음(초심자의 행운)
			Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("before_ticks", 0).forGetter(AugmentDefinition::beforeTicks),
			// 후보 추첨 가중치(같은 등급 안에서 다른 증강 대비)
			Codec.doubleRange(0.01, 100).optionalFieldOf("weight", 1.0).forGetter(AugmentDefinition::weight),
			// 배틀로얄 팀전, 또는 토벌자가 둘 이상인 보스전에서만 나온다(최후의 보루·보스전 보조 증강)
			Codec.BOOL.optionalFieldOf("team_only", false).forGetter(AugmentDefinition::teamOnly),
			// 추첨·무작위 획득·묘지에서 항상 빠지고 정해진 경로로만 제시된다(2026-12-21, 올림포스의 제우스·하데스)
			Codec.BOOL.optionalFieldOf("exclusive", false).forGetter(AugmentDefinition::exclusive),
			// 짝 증강(2026-12-21, 도끼 투척 ↔ 부메랑 도끼): 이 중 하나를 가지고 있으면 추첨 가중치 × PAIRED_WEIGHT
			Identifier.CODEC.listOf().optionalFieldOf("paired", List.of()).forGetter(AugmentDefinition::paired),
			// false면 보스전(1 vs ALL) 증강 풀에서 뺀다(야생 요소·자기장·몹 처치가 전제인 증강)
			Codec.BOOL.optionalFieldOf("boss_raid", true).forGetter(AugmentDefinition::bossRaid)
	).apply(instance, AugmentDefinition::new));

	public AugmentDefinition(AugmentTier tier, List<String> tags, int maxStacks, List<AugmentEffect> effects) {
		this(tier, tags, maxStacks, effects, Mode.ANY, Optional.empty(), Optional.empty(), List.of(), Optional.empty(), 0, 1.0, false, false, List.of(), true);
	}

	/**
	 * 등장하는 게임 모드. battle_royale이면 배틀로얄 전용 증강(보스전도 배틀로얄 규칙을 따른다).
	 * boss_raid는 보스전 전용 증강, 또는 {@code attribute}·{@code grant_item} 효과(보스전에서 쓸모없는 효과를 대신한다)에 쓴다.
	 */
	public enum Mode implements StringRepresentable {
		ANY,
		SURVIVAL,
		BATTLE_ROYALE,
		BOSS_RAID;

		public static final Codec<Mode> CODEC = StringRepresentable.fromEnum(Mode::values);

		@Override
		public String getSerializedName() {
			return name().toLowerCase(Locale.ROOT);
		}

		public boolean allows(boolean battleRoyale) {
			return this == ANY || this != BOSS_RAID && (this == BATTLE_ROYALE) == battleRoyale;
		}

		public boolean allows(com.mayhem.game.GameState state) {
			return this == BOSS_RAID ? state.bossRaid() : allows(state.duelRules());
		}
	}

	/** 액티브 증강(단축바 슬롯을 차지함) 여부. */
	public boolean isActive() {
		return effects.stream().anyMatch(e -> e instanceof com.mayhem.augment.effect.ActiveEffect);
	}
}
