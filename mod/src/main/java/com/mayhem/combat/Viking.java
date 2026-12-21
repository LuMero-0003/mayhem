package com.mayhem.combat;

import com.mayhem.augment.ModAttributes;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;

/**
 * 바이킹 {@code mayhem:viking}(2026-12-21, 벌목꾼·항해사, 다이아). 보트 속도는 데이터({@code boat_speed}).
 * <ul>
 * <li>보조 손에 도끼를 들고 근접 공격이 들어가면 보조 손 도끼로 같은 tick에 {@link #OFFHAND_RATIO} 피해({@link DualBlades}의
 * 추가 타격 경로).</li>
 * <li>방패 카운터: 그때 대상이 방패를 들고 있으면 보조 손 도끼가 먼저 방패를 무력화해 주 손 공격이 들어간다.</li>
 * <li>도끼 투척({@link AxeThrow})이 주 손 도끼를 던질 때 보조 손 도끼도 함께 던지고, 부메랑 도끼면 각자 던진 손으로 돌아온다.</li>
 * <li>타고 있는 보트는 부서지지 않는다(mixin/VehicleVikingMixin).</li>
 * </ul>
 */
public final class Viking {
	public static final float OFFHAND_RATIO = 0.5F;

	private Viking() {
	}

	public static void register() {
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (player instanceof ServerPlayer attacker && entity instanceof LivingEntity target && offhandAxe(attacker)) {
				breakShield(attacker, target);
			}
			return InteractionResult.PASS;
		});
	}

	public static boolean has(Player player) {
		return ModAttributes.value(player, ModAttributes.VIKING) > 0;
	}

	/** 바이킹이고 보조 손에 도끼 */
	public static boolean offhandAxe(Player player) {
		return has(player) && player.getOffhandItem().is(ItemTags.AXES);
	}

	/** 방패 카운터: 막고 있는 대상의 방패를 보조 손 도끼의 무력화 시간만큼 막는다 */
	static void breakShield(ServerPlayer attacker, LivingEntity target) {
		ItemStack blocking = target.getItemBlockingWith();
		if (blocking == null || !(attacker.level() instanceof ServerLevel level)) {
			return;
		}
		var blocks = blocking.get(DataComponents.BLOCKS_ATTACKS);
		var weapon = attacker.getOffhandItem().get(DataComponents.WEAPON);
		if (blocks == null || weapon == null || weapon.disableBlockingForSeconds() <= 0) {
			return;
		}
		blocks.disable(level, target, weapon.disableBlockingForSeconds(), blocking);
		attacker.swing(net.minecraft.world.InteractionHand.OFF_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
	}

	/** 탄 사람 중 바이킹이 있으면 그 보트는 부서지지 않는다 */
	public static boolean guards(AbstractBoat boat) {
		return boat.getPassengers().stream().anyMatch(p -> p instanceof Player player && has(player));
	}
}
