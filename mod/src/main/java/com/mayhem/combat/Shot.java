package com.mayhem.combat;

import com.mayhem.augment.ModAttributes;
import com.mayhem.item.KeraunosItem;
import com.mayhem.item.StaffItem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.EggItem;
import net.minecraft.world.item.EnderpearlItem;
import net.minecraft.world.item.ExperienceBottleItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SnowballItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.WindChargeItem;
import org.jspecify.annotations.Nullable;

/** 날아가는 무기 하나의 던지는 힘·중력·바닐라가 위로 들어 던지는 각도. 토벌자 탑뷰와 봇의 조준이 같이 쓴다 */
public record Shot(double speed, double gravity, boolean thrown, float lift) {
	/** 눈보다 이만큼 아래에서 나간다 */
	public double below() {
		return gravity == 0 && !thrown ? 0.15 : 0.1;
	}

	/** 지금 든 것이 날아가는 무기면 그 힘. 근접 무기로도 쓰는 삼지창·케라우노스는 당기는 동안만 */
	public static @Nullable Shot of(Player player) {
		ItemStack stack = player.isUsingItem() ? player.getUseItem() : player.getMainHandItem();
		Item item = stack.getItem();
		if (item instanceof StaffItem) {
			return new Shot(MagicMissile.SPEED, 0, false, 0);
		}
		if (item instanceof BowItem || item instanceof CrossbowItem) {
			boolean applies = Archery.appliesTo(player, stack);
			double speed = (item instanceof BowItem ? 3 * draw(player, stack) : 3.15) * (1 + (applies ? player.getAttributeValue(Archery.SPEED) : 0));
			return new Shot(speed, Ballistics.ARROW * (1 - (applies ? player.getAttributeValue(Archery.GRAVITY) : 0)), false, 0);
		}
		if (player.isUsingItem() && (item instanceof TridentItem || item instanceof KeraunosItem)) {
			return new Shot(TridentItem.PROJECTILE_SHOOT_POWER * (1 + ModAttributes.value(player, ModAttributes.TRIDENT_SPEED)), Ballistics.ARROW, false, 0);
		}
		if (item instanceof SnowballItem || item instanceof EggItem || item instanceof EnderpearlItem) {
			return new Shot(SnowballItem.PROJECTILE_SHOOT_POWER, Ballistics.THROWN, true, 0);
		}
		if (item instanceof ThrowablePotionItem) {
			return new Shot(ThrowablePotionItem.PROJECTILE_SHOOT_POWER, Ballistics.POTION, true, -20);
		}
		if (item instanceof ExperienceBottleItem) {
			return new Shot(0.7, 0.07, true, -20);
		}
		return item instanceof WindChargeItem ? new Shot(WindChargeItem.PROJECTILE_SHOOT_POWER, 0, true, 0) : null;
	}

	/** 지금까지 당긴 정도. 당기고 있지 않으면 끝까지 당긴 것으로 본다 */
	private static double draw(Player player, ItemStack bow) {
		float power = player.isUsingItem() ? BowItem.getPowerForTime((int) (player.getTicksUsingItem() / Archery.drawScale(player, bow))) : 1;
		return power < 0.1F ? 1 : power;
	}
}
