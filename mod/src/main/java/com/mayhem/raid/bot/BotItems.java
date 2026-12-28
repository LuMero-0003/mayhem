package com.mayhem.raid.bot;

import com.mayhem.augment.ModAttributes;
import com.mayhem.combat.Primitive;
import com.mayhem.engineer.Engineer;
import com.mayhem.item.BardLyreItem;
import com.mayhem.item.BoundItems;
import com.mayhem.item.ModItems;
import com.mayhem.item.StaffItem;
import com.mayhem.raid.RaidJobs;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** 무기·방어구·소모품 고르기와 상자 챙기기. */
final class BotItems {
	/** 싸우는 방식 */
	enum Style {
		MELEE(false), FIST(false), SPEAR(false), MACE(false), BOW(true), STAFF(true), TRIDENT(true);

		final boolean ranged;

		Style(boolean ranged) {
			this.ranged = ranged;
		}
	}

	private static final int WEAPON = 0;
	private static final int TOOL = 7;

	private BotItems() {
	}

	// ---- 무기 ----

	/** 직업과 가진 것으로 정한 싸우는 방식 */
	static Style style(ServerPlayer player) {
		List<String> tags = RaidJobs.of(player).map(job -> job.tags()).orElse(List.of());
		if (tags.contains("fighter")) {
			return Style.FIST;
		}
		if (tags.contains("sailor")) {
			return Style.TRIDENT;
		}
		if (has(player, stack -> stack.getItem() instanceof StaffItem)) {
			return Style.STAFF;
		}
		boolean shoots = tags.contains("archer") || tags.contains("engineer") || tags.contains("summoner");
		if (shoots && has(player, stack -> stack.getItem() instanceof BowItem) && (has(player, stack -> stack.is(ItemTags.ARROWS)) || has(player, stack -> stack.is(ModItems.ELF_BOW)))) {
			return Style.BOW;
		}
		if (tags.contains("spearman") && has(player, stack -> stack.has(DataComponents.PIERCING_WEAPON) && !banned(player, stack))) {
			return Style.SPEAR;
		}
		return tags.contains("crusher") && has(player, stack -> stack.is(Items.MACE) && !banned(player, stack)) ? Style.MACE : Style.MELEE;
	}

	/** 무기를 손에 든다. 던진 삼지창이 아직 돌아오지 않았으면 false */
	static boolean arm(ServerPlayer player, Style style) {
		Inventory inventory = player.getInventory();
		if (style == Style.FIST) {
			int empty = -1;
			for (int i = 0; i < 9 && empty < 0; i++) {
				empty = inventory.getItem(i).isEmpty() ? i : -1;
			}
			if (empty < 0) {
				// 빈칸이 없으면 창고 쪽에 자리를 만든다
				for (int i = 9; i < 36; i++) {
					if (inventory.getItem(i).isEmpty()) {
						swap(inventory, WEAPON, i);
						empty = WEAPON;
						break;
					}
				}
			}
			if (empty < 0) {
				return false;
			}
			inventory.setSelectedSlot(empty);
			return true;
		}
		int best = -1;
		for (int i = 0; i < 36; i++) {
			ItemStack stack = inventory.getItem(i);
			if (fits(player, style, stack) && (best < 0 || rank(stack) > rank(inventory.getItem(best)) + 0.01)) {
				best = i;
			}
		}
		if (best < 0) {
			return false;
		}
		swap(inventory, WEAPON, best);
		inventory.setSelectedSlot(WEAPON);
		offhand(player, style);
		return true;
	}

	/** 원시인 증강이 막는 무기인지 */
	private static boolean banned(ServerPlayer player, ItemStack stack) {
		return ModAttributes.value(player, ModAttributes.PRIMITIVE) > 0 && stack.is(Primitive.BANNED_WEAPONS);
	}

	/** 원시인 증강을 얻으면 쓰던 무기를 못 쓰게 되는지(도끼를 쓰는 직업은 받은 돌도끼로 싸운다) */
	static boolean needsMetal(ServerPlayer player) {
		List<String> tags = RaidJobs.of(player).map(job -> job.tags()).orElse(List.of());
		Style style = style(player);
		return style == Style.SPEAR || style == Style.TRIDENT || style == Style.MACE || style == Style.MELEE && !tags.contains("crusher");
	}

	private static boolean fits(ServerPlayer player, Style style, ItemStack stack) {
		return !banned(player, stack) && switch (style) {
			case STAFF -> stack.getItem() instanceof StaffItem;
			case BOW -> stack.getItem() instanceof BowItem;
			case TRIDENT -> stack.is(Items.TRIDENT);
			case SPEAR -> stack.has(DataComponents.PIERCING_WEAPON);
			case MACE -> stack.is(Items.MACE);
			case MELEE -> stack.has(DataComponents.WEAPON) && !stack.is(Items.TRIDENT) && !stack.has(DataComponents.PIERCING_WEAPON)
					&& (kind(player, stack) || ModAttributes.value(player, ModAttributes.PRIMITIVE) > 0);
			case FIST -> false;
		};
	}

	/** 검을 쓰는 직업은 검, 단검은 단검, 도끼는 도끼: 증강이 그 무기에만 붙는다 */
	private static boolean kind(ServerPlayer player, ItemStack stack) {
		List<String> tags = RaidJobs.of(player).map(job -> job.tags()).orElse(List.of());
		if (tags.contains("assassin")) {
			return stack.is(ModItems.DAGGERS);
		}
		return tags.contains("crusher") || tags.contains("lumberjack") ? stack.is(ItemTags.AXES) : ModItems.isBlade(stack);
	}

	private static double rank(ItemStack stack) {
		if (stack.getItem() instanceof BowItem) {
			return stack.is(Items.BOW) ? 0 : 1;
		}
		var modifiers = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
		return modifiers == null ? 0 : modifiers.compute(Attributes.ATTACK_DAMAGE, 1, EquipmentSlot.MAINHAND)
				* modifiers.compute(Attributes.ATTACK_SPEED, 4, EquipmentSlot.MAINHAND);
	}

	/** 보조 손: 쌍검이면 둘째 칼, 근접이면 방패 */
	private static void offhand(ServerPlayer player, Style style) {
		boolean dual = ModAttributes.value(player, ModAttributes.DUAL_BLADES) > 0;
		ItemStack held = player.getOffhandItem();
		Predicate<ItemStack> wanted = dual ? ModItems::isBlade : stack -> stack.getItem() instanceof ShieldItem;
		if (style == Style.BOW || style == Style.STAFF || wanted.test(held)) {
			return;
		}
		int at = find(player, 1, wanted);
		if (at > 0) {
			ItemStack stack = player.getInventory().getItem(at);
			player.getInventory().setItem(at, held);
			player.setItemSlot(EquipmentSlot.OFFHAND, stack);
		}
	}

	// ---- 찾기 ----

	static boolean has(ServerPlayer player, Predicate<ItemStack> filter) {
		return find(player, 0, filter) >= 0 || filter.test(player.getOffhandItem());
	}

	static int find(ServerPlayer player, int from, Predicate<ItemStack> filter) {
		for (int i = from; i < 36; i++) {
			ItemStack stack = player.getInventory().getItem(i);
			if (!stack.isEmpty() && filter.test(stack)) {
				return i;
			}
		}
		return -1;
	}

	private static void swap(Inventory inventory, int a, int b) {
		if (a != b) {
			ItemStack stack = inventory.getItem(a);
			inventory.setItem(a, inventory.getItem(b));
			inventory.setItem(b, stack);
		}
	}

	/** 소모품 하나를 손에 들고 쓴다. 쓰기 시작했으면 true */
	static boolean use(ServerPlayer player, int slot) {
		Inventory inventory = player.getInventory();
		int hand = slot < 9 ? slot : TOOL;
		swap(inventory, hand, slot);
		inventory.setSelectedSlot(hand);
		ItemStack stack = inventory.getItem(hand);
		return player.gameMode.useItem(player, player.level(), stack, InteractionHand.MAIN_HAND).consumesAction();
	}

	// ---- 소모품 ----

	private static boolean gives(ItemStack stack, Predicate<MobEffectInstance> filter) {
		PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
		if (contents == null) {
			return false;
		}
		for (MobEffectInstance effect : contents.getAllEffects()) {
			if (filter.test(effect)) {
				return true;
			}
		}
		return false;
	}

	static boolean heals(ItemStack stack) {
		return gives(stack, effect -> effect.is(MobEffects.INSTANT_HEALTH) || effect.is(MobEffects.REGENERATION));
	}

	private static boolean harms(ItemStack stack) {
		return gives(stack, effect -> effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL);
	}

	static boolean drink(ItemStack stack) {
		return stack.is(Items.POTION);
	}

	static boolean splash(ItemStack stack) {
		return stack.getItem() instanceof ThrowablePotionItem;
	}

	/** 급할 때 먹는 것: 황금 사과, 마시는 치유 물약 */
	static int remedy(ServerPlayer player) {
		int potion = find(player, 0, stack -> drink(stack) && heals(stack));
		return potion >= 0 ? potion : find(player, 0, stack -> stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE));
	}

	/** 아직 걸리지 않은 이로운 효과를 주는 마시는 물약 */
	static int tonic(ServerPlayer player) {
		return find(player, 0, stack -> drink(stack) && !heals(stack) && !harms(stack)
				&& gives(stack, effect -> effect.getEffect().value().getCategory() == MobEffectCategory.BENEFICIAL && !player.hasEffect(effect.getEffect())
						&& !effect.is(MobEffects.NIGHT_VISION) && !effect.is(MobEffects.WATER_BREATHING) && !effect.is(MobEffects.INVISIBILITY)));
	}

	static int splashHeal(ServerPlayer player) {
		return find(player, 0, stack -> splash(stack) && heals(stack));
	}

	static int splashHarm(ServerPlayer player) {
		return find(player, 0, stack -> splash(stack) && harms(stack) && !heals(stack));
	}

	static int food(ServerPlayer player) {
		return find(player, 0, stack -> stack.has(DataComponents.FOOD) && !stack.is(Items.GOLDEN_APPLE) && !stack.is(Items.ENCHANTED_GOLDEN_APPLE)
				&& !stack.is(Items.ROTTEN_FLESH) && !stack.is(Items.SPIDER_EYE) && !stack.is(Items.POISONOUS_POTATO));
	}

	static int lyre(ServerPlayer player) {
		return find(player, 0, stack -> stack.getItem() instanceof BardLyreItem);
	}

	static int device(ServerPlayer player) {
		return find(player, 0, stack -> stack.is(Engineer.TRAP.asItem()) || stack.is(Engineer.LANDMINE.asItem()));
	}

	/** 바닥 on 위에 이 칸의 블록을 놓는다 */
	static boolean place(ServerPlayer player, int slot, BlockPos on) {
		Inventory inventory = player.getInventory();
		int hand = slot < 9 ? slot : TOOL;
		swap(inventory, hand, slot);
		inventory.setSelectedSlot(hand);
		return player.gameMode.useItemOn(player, player.level(), inventory.getItem(hand), InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(on).add(0, 0.5, 0), Direction.UP, on, false)).consumesAction();
	}

	// ---- 상자 ----

	/** 앞의 상자를 열어 쓸 것을 제 몫만큼 챙긴다. share = 나눠 가질 토벌자 수 */
	static void loot(ServerPlayer player, BlockPos chest, Style style, int share) {
		player.gameMode.useItemOn(player, player.level(), ItemStack.EMPTY, InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(chest), Direction.UP, chest, false));
		if (player.containerMenu == player.inventoryMenu) {
			return;
		}
		Container box = player.containerMenu.getSlot(0).container;
		for (int i = 0; i < box.getContainerSize() && i < 54; i++) {
			ItemStack stack = box.getItem(i);
			if (stack.isEmpty()) {
				continue;
			}
			EquipmentSlot slot = armor(stack);
			if (slot != null) {
				ItemStack worn = player.getItemBySlot(slot);
				if (!BoundItems.isBound(worn) && defence(stack, slot) > defence(worn, slot)) {
					player.setItemSlot(slot, stack);
					box.setItem(i, worn);
				}
			} else {
				int count = Math.min(stack.getCount(), wanted(player, stack, style, share));
				if (count > 0) {
					ItemStack mine = stack.split(count);
					player.getInventory().add(mine);
					if (!mine.isEmpty()) {
						stack.grow(mine.getCount());
					}
					box.setItem(i, stack);
				}
			}
		}
		box.setChanged();
		player.closeContainer();
	}

	private static EquipmentSlot armor(ItemStack stack) {
		var equippable = stack.get(DataComponents.EQUIPPABLE);
		return equippable != null && equippable.slot().getType() == EquipmentSlot.Type.HUMANOID_ARMOR ? equippable.slot() : null;
	}

	private static double defence(ItemStack stack, EquipmentSlot slot) {
		var modifiers = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
		return stack.isEmpty() || modifiers == null ? 0 : modifiers.compute(Attributes.ARMOR, 0, slot) + modifiers.compute(Attributes.ARMOR_TOUGHNESS, 0, slot) * 0.5;
	}

	private static int wanted(ServerPlayer player, ItemStack stack, Style style, int share) {
		int have = player.getInventory().countItem(stack.getItem());
		if (stack.has(DataComponents.FOOD)) {
			return Math.max(0, Math.min((stack.getCount() + share - 1) / share, 24 - have));
		}
		if (stack.has(DataComponents.POTION_CONTENTS)) {
			return Math.max(0, Math.min((stack.getCount() + share - 1) / share, 6 - have));
		}
		if (BotClimb.block(stack)) {
			return style.ranged ? 0 : Math.max(0, Math.min((stack.getCount() + share - 1) / share, 64 - have));
		}
		if (stack.is(ItemTags.ARROWS)) {
			return style == Style.BOW ? Math.max(0, 128 - have) : 0;
		}
		if (stack.getItem() instanceof ShieldItem) {
			return style == Style.MELEE && have == 0 && !(player.getOffhandItem().getItem() instanceof ShieldItem) ? 1 : 0;
		}
		if (style == Style.MELEE && fits(player, style, stack)) {
			int best = -1;
			for (int i = 0; i < 36; i++) {
				if (fits(player, style, player.getInventory().getItem(i)) && (best < 0 || rank(player.getInventory().getItem(i)) > rank(player.getInventory().getItem(best)))) {
					best = i;
				}
			}
			return best < 0 || rank(stack) > rank(player.getInventory().getItem(best)) + 0.01 ? 1 : 0;
		}
		return 0;
	}
}
