package com.mayhem.combat;

import com.mayhem.ServerMemory;
import com.mayhem.game.GameResults;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;

/** 다른 플레이어에게 준 회복과 흡수 체력을 준 사람의 통계(결과 화면 "아군 회복 및 보호막")로 센다. 자신에게 준 것은 세지 않는다. */
public final class Support {
	/** 지금 재고 있는 대상: 같은 대상을 안쪽에서 또 재지 않는다 */
	private static @Nullable LivingEntity measuring;
	/** 재생을 걸어 준 사람(받은 플레이어 → 준 플레이어) */
	private static final Map<UUID, UUID> REGENERATION = ServerMemory.map();

	private Support() {
	}

	/** action 동안 늘어난 target의 체력과 흡수 체력을 giver의 것으로 센다 */
	public static <T> T give(@Nullable Entity giver, LivingEntity target, Supplier<T> action) {
		if (measuring == target || giver == target || !(giver instanceof ServerPlayer player) || !(target instanceof ServerPlayer)) {
			return action.get();
		}
		LivingEntity outer = measuring;
		measuring = target;
		float before = target.getHealth() + target.getAbsorptionAmount();
		try {
			return action.get();
		} finally {
			measuring = outer;
			float gained = target.getHealth() + target.getAbsorptionAmount() - before;
			if (gained > 0) {
				GameResults.record(player, stats -> stats.addSupport(gained));
			}
		}
	}

	/** 지금 target이 받는 회복을 다른 사람이 주고 있는가 */
	public static boolean fromOther(LivingEntity target) {
		return measuring == target;
	}

	public static void give(@Nullable Entity giver, LivingEntity target, Runnable action) {
		give(giver, target, () -> {
			action.run();
			return true;
		});
	}

	/** mixin/LivingEntityEffectMixin: source가 건 효과. 흡수는 바로, 재생은 회복할 때마다 센다 */
	public static boolean effect(LivingEntity target, MobEffectInstance effect, @Nullable Entity source, Supplier<Boolean> action) {
		boolean added = give(source, target, action);
		if (added && target instanceof ServerPlayer && effect.getEffect().equals(MobEffects.REGENERATION)) {
			if (source instanceof ServerPlayer giver && giver != target) {
				REGENERATION.put(target.getUUID(), giver.getUUID());
			} else {
				REGENERATION.remove(target.getUUID());
			}
		}
		return added;
	}

	/** target의 재생을 걸어 준 다른 플레이어 */
	public static @Nullable ServerPlayer regenerating(LivingEntity target) {
		UUID giver = REGENERATION.get(target.getUUID());
		return giver == null || target.level().getServer() == null ? null : target.level().getServer().getPlayerList().getPlayer(giver);
	}
}