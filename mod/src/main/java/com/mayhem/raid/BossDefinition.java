package com.mayhem.raid;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;

/**
 * 보스 증강 하나({@code data/<ns>/mayhem/boss/<id>.json}): 전투맵, 몸(크기·이동 속도 배율·받는 피해 배율·방어력·인원 보정표의 체력에 곱하는 배율), 페이즈(바뀌는 체력 비율·페이즈마다 빨라지는 비율·바뀔 때 토벌자가 받는 선택권), 기본 공격과 페이즈마다의 간격(tick),
 * 액티브 3개 이상, 점프 스킬(보스는 점프하지 못하고 점프 키로 이것을 쓴다), 걸리지 않는 상태 효과·받지 않는 피해 종류(증강 스킬의 피해는 받는다)·냉기와 물 피해 배율·부위별 받는 피해 배율(이름은 {@link BossRig.Part}),
 * 투사체 피해 배율과 그 배율을 받지 않는 약점 부위, 방패로 막을 때 줄어드는 비율과 그 뒤 방패가 무력화되는 시간(초),
 * 끌어당기는 힘(중력장 등)에 끌리는 대신 느려지는 비율, 이 보스와 싸울 때만 나오지 않는 증강({@code excluded_augments}). 스킬 동작은 코드(BossSkills). 이름·설명은 번역 키 {@code boss.<ns>.<id>}.
 */
public record BossDefinition(Identifier arena, Body body, Phases phases, String basic, List<Integer> basicInterval,
		List<Active> actives, Active jump, Immunity immunity, Weakness weakness,
		Map<String, Float> parts, float shieldBlock, float shieldDisable, float pullSlow, Projectiles projectiles) {
	/** 액티브 수. 위는 스킬 키의 수({@code SkillService.MAX_ACTIVE_SLOTS}) */
	private static final int MIN_ACTIVES = 3;
	private static final int MAX_ACTIVES = 4;
	/** 페이즈가 바뀌는 횟수 */
	private static final int MAX_SHIFTS = 2;

	public record Body(float scale, float speed, float damageTaken, float armor, float health) {
		static final MapCodec<Body> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
				Codec.floatRange(0.5F, 8F).fieldOf("scale").forGetter(Body::scale),
				Codec.floatRange(0.1F, 5F).optionalFieldOf("speed", 1F).forGetter(Body::speed),
				Codec.floatRange(0.1F, 5F).optionalFieldOf("damage_taken", 1F).forGetter(Body::damageTaken),
				Codec.floatRange(0F, 30F).optionalFieldOf("armor", 0F).forGetter(Body::armor),
				Codec.floatRange(0.1F, 5F).optionalFieldOf("health", 1F).forGetter(Body::health)).apply(i, Body::new));
	}

	/** at = 다음 페이즈로 넘어가는 체력 비율(내림차순) */
	public record Phases(List<Float> at, float speed, int tokens) {
		static final MapCodec<Phases> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
				Codec.floatRange(0.01F, 0.99F).listOf(1, MAX_SHIFTS).optionalFieldOf("phases", List.of(0.66F, 0.33F)).forGetter(Phases::at),
				Codec.floatRange(0F, 1F).optionalFieldOf("speed_per_phase", 0F).forGetter(Phases::speed),
				Codec.intRange(0, 10).optionalFieldOf("phase_tokens", 1).forGetter(Phases::tokens)).apply(i, Phases::new));
	}

	/** cooldown은 페이즈마다의 tick. 하나만 적으면 모든 페이즈가 같다 */
	public record Active(String skill, List<Integer> cooldown) {
		private static final Codec<Integer> TICKS = Codec.intRange(1, 20 * 600);
		static final Codec<Active> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.fieldOf("skill").forGetter(Active::skill),
				Codec.withAlternative(TICKS.listOf(1, MAX_SHIFTS + 1), TICKS, List::of).fieldOf("cooldown").forGetter(Active::cooldown)
		).apply(i, Active::new));

		int cooldown(int stage) {
			return cooldown.get(Math.min(stage, cooldown.size() - 1));
		}
	}

	/** 더 받거나 덜 받는 피해의 배율: 냉기, 물(익사·던진 삼지창) */
	public record Weakness(float cold, float water) {
		static final MapCodec<Weakness> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
				Codec.floatRange(0F, 5F).optionalFieldOf("cold_taken", 1F).forGetter(Weakness::cold),
				Codec.floatRange(0F, 5F).optionalFieldOf("water_taken", 1F).forGetter(Weakness::water)).apply(i, Weakness::new));
	}

	/** 기절하지 않는지(덫·시간정지 포함), 걸리지 않는 상태 효과, 받지 않는 피해 종류, 그래서(또는 그런 공격이 없어서) 이 보스에게 쓸모없는 증강 */
	public record Immunity(boolean stun, List<Identifier> effects, List<Identifier> damage, List<Identifier> excludedAugments) {
		static final MapCodec<Immunity> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
				Codec.BOOL.optionalFieldOf("immune_stun", false).forGetter(Immunity::stun),
				Identifier.CODEC.listOf().optionalFieldOf("immune_effects", List.of()).forGetter(Immunity::effects),
				Identifier.CODEC.listOf().optionalFieldOf("immune_damage", List.of()).forGetter(Immunity::damage),
				Identifier.CODEC.listOf().optionalFieldOf("excluded_augments", List.of()).forGetter(Immunity::excludedAugments)
		).apply(i, Immunity::new));
	}

	/** 투사체가 weak 밖의 부위에 맞으면 피해 × taken(부위 배율과 곱한다) */
	public record Projectiles(float taken, List<String> weak) {
		static final Projectiles NORMAL = new Projectiles(1, List.of());
		static final Codec<Projectiles> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.floatRange(0F, 5F).fieldOf("taken").forGetter(Projectiles::taken),
				Codec.STRING.listOf().optionalFieldOf("weak", List.of()).forGetter(Projectiles::weak)).apply(i, Projectiles::new));
	}

	public static final Codec<BossDefinition> CODEC = RecordCodecBuilder.<BossDefinition>create(i -> i.group(
			Identifier.CODEC.fieldOf("arena").forGetter(BossDefinition::arena),
			Body.CODEC.forGetter(BossDefinition::body),
			Phases.CODEC.forGetter(BossDefinition::phases),
			Codec.STRING.fieldOf("basic").forGetter(BossDefinition::basic),
			Codec.intRange(1, 200).listOf().fieldOf("basic_interval").forGetter(BossDefinition::basicInterval),
			Active.CODEC.listOf(MIN_ACTIVES, MAX_ACTIVES).fieldOf("actives").forGetter(BossDefinition::actives),
			Active.CODEC.fieldOf("jump").forGetter(BossDefinition::jump),
			Immunity.CODEC.forGetter(BossDefinition::immunity),
			Weakness.CODEC.forGetter(BossDefinition::weakness),
			Codec.unboundedMap(Codec.STRING, Codec.floatRange(0F, 5F)).optionalFieldOf("parts", Map.of()).forGetter(BossDefinition::parts),
			Codec.floatRange(0F, 1F).optionalFieldOf("shield_block", 1F).forGetter(BossDefinition::shieldBlock),
			Codec.floatRange(0F, 60F).optionalFieldOf("shield_disable", 0F).forGetter(BossDefinition::shieldDisable),
			Codec.floatRange(0F, 1F).optionalFieldOf("pull_slow", 0F).forGetter(BossDefinition::pullSlow),
			Projectiles.CODEC.optionalFieldOf("projectiles", Projectiles.NORMAL).forGetter(BossDefinition::projectiles)
	).apply(i, BossDefinition::new)).validate(BossDefinition::check);

	private static DataResult<BossDefinition> check(BossDefinition def) {
		List<Float> at = def.phases.at();
		if (def.basicInterval.size() != at.size() + 1) {
			return DataResult.error(() -> "basic_interval needs " + (at.size() + 1) + " values, one per phase");
		}
		if (at.size() > 1 && at.get(0) <= at.get(1)) {
			return DataResult.error(() -> "phases must go down: " + at);
		}
		return DataResult.success(def);
	}

	/** 스킬 칸 순서: 액티브들, 마지막이 점프 스킬 */
	public List<Active> skills() {
		List<Active> skills = new ArrayList<>(actives);
		skills.add(jump);
		return skills;
	}
}
