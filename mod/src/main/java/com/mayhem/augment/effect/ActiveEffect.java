package com.mayhem.augment.effect;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;

/** 액티브: 전용 단축바 슬롯에 놓이고 키로 스킬(skill)을 쓴다. 쿨다운 단위는 tick. raid가 있으면 보스전에서는 그 수치를 쓴다. */
public record ActiveEffect(String skill, int cooldown, float power, Optional<Raid> raid) implements AugmentEffect {
	public static final String TYPE = "active";

	public static final MapCodec<ActiveEffect> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Codec.STRING.fieldOf("skill").forGetter(ActiveEffect::skill),
			Codec.intRange(1, 72_000).fieldOf("cooldown").forGetter(ActiveEffect::cooldown),
			Codec.floatRange(0F, 100F).optionalFieldOf("power", 1F).forGetter(ActiveEffect::power),
			Raid.CODEC.optionalFieldOf("raid").forGetter(ActiveEffect::raid)
	).apply(instance, ActiveEffect::new));

	public record Raid(int cooldown, float power) {
		public static final Codec<Raid> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.intRange(1, 72_000).fieldOf("cooldown").forGetter(Raid::cooldown),
				Codec.floatRange(0F, 100F).optionalFieldOf("power", 1F).forGetter(Raid::power)
		).apply(instance, Raid::new));
	}

	public ActiveEffect inRaid() {
		return raid.map(r -> new ActiveEffect(skill, r.cooldown(), r.power(), Optional.empty())).orElse(this);
	}

	@Override
	public String type() {
		return TYPE;
	}
}
