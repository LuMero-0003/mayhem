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
 * <li>보조 손에 도끼를 들고 근접 공격이 들어가면 {@link #SWING_DELAY} tick 뒤 보조 손 도끼를 휘둘러 {@link #OFFHAND_RATIO} 피해
 * ({@link DualBlades}의 추가 타격 경로).</li>
 * <li>방패 카운터: 그때 대상이 방패를 들고 있으면 보조 손 도끼가 먼저 방패를 무력화해 주 손 공격이 들어간다.</li>
 * <li>도끼 투척({@link AxeThrow})이 주 손 도끼를 던지면 {@link #THROW_DELAY} tick(0.2초) 뒤 보조 손 도끼도 던진다. 보조 손에서 던진
 * 도끼는 보조 손으로 돌아온다(부메랑·줍기 모두).</li>
 * <li>타고 있는 보트는 부서지지 않는다(mixin/VehicleVikingMixin).</li>
 * </ul>
 */
public final class Viking {
	public static final float OFFHAND_RATIO = 0.5F;
	/**
	 * 보조 손 도끼 타격은 주 손 휘두르기가 반을 넘긴 뒤에(쌍검·격투가 8과 같은 {@link DualBlades#DELAY}): 바닐라는 한 팔만
	 * 휘두르고, 휘두르기(기본 6 tick)의 앞 절반(ticks ≤ 3) 동안에는 서버·클라이언트 모두 새 휘두르기를 무시한다.
	 * 서버에서는 공격한 tick도 세어져 3 tick 뒤면 거부되어 보조 손이 움직이지 않았다(2026-12-21).
	 */
	public static final int SWING_DELAY = DualBlades.DELAY;

	/** 주 손 무기의 휘두르기가 기본(6 tick)보다 길면(창 등) 그 절반을 넘긴 뒤에 친다 */
	public static int swingDelay(Player player) {
		var swing = player.getMainHandItem().getOrDefault(DataComponents.ATTACK_ANIMATION,
				net.minecraft.world.item.component.SwingAnimation.DEFAULT);
		return Math.max(SWING_DELAY, swing.duration() / 2 + 1);
	}
	/** 보조 손 도끼는 주 손 도끼보다 이만큼 늦게 던진다(0.2초, 2026-12-21 확인 뒤 0.4초에서 되돌림) */
	public static final int THROW_DELAY = 4;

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
