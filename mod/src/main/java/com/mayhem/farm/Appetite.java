package com.mayhem.farm;

import com.mayhem.Mayhem;
import com.mayhem.raid.BossRaid;
import com.mayhem.raid.RaidSupport;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.entity.player.Player;

/** 소식가·대식가: 허기 소모량 배율 변화 {@code mayhem:hunger_rate}(-0.5 = 절반, +1 = 2배). */
public final class Appetite {
	public static final Holder<Attribute> HUNGER_RATE = Registry.registerForHolder(BuiltInRegistries.ATTRIBUTE,
			Mayhem.id("hunger_rate"), new RangedAttribute("attribute.name.mayhem.hunger_rate", 0.0, -1.0, 10.0));

	private Appetite() {
	}

	public static float scale(Player player, float exhaustion) {
		if (player.level().isClientSide()) {
			return exhaustion;
		}
		if (player instanceof ServerPlayer hunter && BossRaid.participating(hunter)) {
			exhaustion *= RaidSupport.HUNGER;
		}
		double rate = player.getAttributeValue(HUNGER_RATE);
		return rate == 0 ? exhaustion : (float) (exhaustion * Math.max(0, 1 + rate));
	}

	public static void init() {
	}
}
