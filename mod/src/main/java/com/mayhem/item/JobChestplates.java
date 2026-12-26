package com.mayhem.item;

import com.mayhem.Mayhem;
import com.mayhem.augment.ModAttributes;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorMaterials;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;

/**
 * 보스전 직업마다 하나인 고유 흉갑(2026-12-26, 수치 임시). 흉갑 하나에 그 직업의 기본 방어력을 모두 담고, 특수 효과는 착용 중 속성으로 붙는다.
 * 부서지지 않고, 귀속 저주로 벗을 수 없으며, 죽었다 살아나도 입은 채다. 보스전에서만 쓰므로 원래 월드로 돌아갈 때 없앤다({@link #takeOff}).
 */
public final class JobChestplates {
	/** 특수 효과: 속성과 값. 설명은 번역 키 {@code item.mayhem.<id>.effect} */
	private record Bonus(Holder<Attribute> attribute, double amount, Operation operation) {
		static Bonus add(Holder<Attribute> attribute, double amount) {
			return new Bonus(attribute, amount, Operation.ADD_VALUE);
		}
	}

	private static final Map<Identifier, Item> ALL = new LinkedHashMap<>();
	/** 착용한 것으로 간주되지 않는 흉갑(철인의 몸) */
	private static Item weightless;

	private JobChestplates() {
	}

	public static void init() {
		register("knight", 17, 2, Bonus.add(Attributes.KNOCKBACK_RESISTANCE, 0.2));
		register("gladiator", 13, 1, Bonus.add(ModAttributes.CRIT_DAMAGE, 0.1));
		register("assassin", 7, 0, Bonus.add(ModAttributes.DODGE, 0.12));
		register("blood_knight", 12, 0, Bonus.add(ModAttributes.HEAL_RECEIVED, 0.15));
		weightless = register("brawler", 9, 0);
		register("destroyer", 15, 1, new Bonus(Attributes.FALL_DAMAGE_MULTIPLIER, -0.5, Operation.ADD_MULTIPLIED_TOTAL));
		register("lancer", 13, 1, Bonus.add(ModAttributes.SPEAR_REACH, 0.5));
		register("captain", 11, 0, Bonus.add(ModAttributes.LOYALTY_SPEED, 0.5));
		register("marksman", 9, 0, Bonus.add(com.mayhem.combat.Archery.DRAW_TIME, -0.1));
		register("elementalist", 9, 0, Bonus.add(ModAttributes.COOLDOWN_REDUCTION, 0.08));
		register("chronomancer", 9, 0, Bonus.add(ModAttributes.SHIELD_GENERATOR, 4), Bonus.add(Attributes.MAX_ABSORPTION, 4));
		register("priest", 11, 0, Bonus.add(ModAttributes.HEAL_GIVEN, 0.2));
		register("summoner", 10, 0, Bonus.add(ModAttributes.SUMMON_RESPAWN_CUT, 400));
		register("engineer", 14, 1, Bonus.add(ModAttributes.EXPLOSION_RESIST, 0.2));
	}

	private static Item register(String job, int armor, int toughness, Bonus... bonuses) {
		String name = job + "_chestplate";
		Identifier id = Mayhem.id(name);
		ArmorMaterial material = new ArmorMaterial(50, ArmorMaterials.IRON.defense(), 1, SoundEvents.ARMOR_EQUIP_IRON, 0, 0,
				ArmorMaterials.IRON.repairIngredient(), ResourceKey.create(EquipmentAssets.ROOT_ID, id));
		ItemAttributeModifiers.Builder modifiers = ItemAttributeModifiers.builder();
		add(modifiers, Attributes.ARMOR, id, armor, Operation.ADD_VALUE, ItemAttributeModifiers.Display.attributeModifiers());
		if (toughness > 0) {
			add(modifiers, Attributes.ARMOR_TOUGHNESS, id, toughness, Operation.ADD_VALUE, ItemAttributeModifiers.Display.attributeModifiers());
		}
		for (Bonus bonus : bonuses) {
			add(modifiers, bonus.attribute(), id, bonus.amount(), bonus.operation(), ItemAttributeModifiers.Display.hidden());
		}
		Item item = ModItems.register(name, new Item.Properties().humanoidArmor(material, ArmorType.CHESTPLATE)
				.attributes(modifiers.build())
				.component(DataComponents.UNBREAKABLE, Unit.INSTANCE)
				.component(ModItems.BOUND, Unit.INSTANCE)
				.component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false)
				.component(DataComponents.LORE, new ItemLore(List.of(Component.translatable("item.mayhem." + name + ".effect")
						.withStyle(style -> style.withColor(ChatFormatting.GOLD).withItalic(false)))))
				.rarity(Rarity.EPIC), Item::new);
		ALL.put(id, item);
		return item;
	}

	private static void add(ItemAttributeModifiers.Builder builder, Holder<Attribute> attribute, Identifier id, double amount, Operation operation,
			ItemAttributeModifiers.Display display) {
		builder.add(attribute, new AttributeModifier(id, amount, operation), EquipmentSlotGroup.CHEST, display);
	}

	public static Map<Identifier, Item> all() {
		return Map.copyOf(ALL);
	}

	public static boolean is(ItemStack stack) {
		return !stack.isEmpty() && ALL.containsValue(stack.getItem());
	}

	/** 입고 있어도 빈칸으로 세는가 */
	public static boolean weightless(ItemStack stack) {
		return !stack.isEmpty() && stack.is(weightless);
	}

	public static void wear(ServerPlayer player, Identifier id) {
		Optional<Item> item = BuiltInRegistries.ITEM.getOptional(id);
		if (item.isEmpty()) {
			Mayhem.LOGGER.warn("Unknown job chestplate {}", id);
			return;
		}
		ItemStack stack = new ItemStack(item.get());
		stack.enchant(player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.BINDING_CURSE), 1);
		player.setItemSlot(EquipmentSlot.CHEST, stack);
	}

	/** 부활한 뒤 보관함에서 나온 흉갑을 다시 입는다. @return 입었으면 true */
	static boolean rewear(ServerPlayer player, ItemStack stack) {
		if (!is(stack) || !player.getItemBySlot(EquipmentSlot.CHEST).isEmpty()) {
			return false;
		}
		player.setItemSlot(EquipmentSlot.CHEST, stack.copy());
		return true;
	}

	/** 보스전이 끝나 원래 월드로 돌아간다. 부활을 기다리는 중이면 보관함에 있다 */
	public static void takeOff(ServerPlayer player) {
		var inventory = player.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			if (is(inventory.getItem(i))) {
				inventory.setItem(i, ItemStack.EMPTY);
			}
		}
		List<ItemStack> stash = player.getAttachedOrElse(BoundItems.STASH, List.of());
		if (stash.stream().anyMatch(JobChestplates::is)) {
			player.setAttached(BoundItems.STASH, stash.stream().filter(stack -> !is(stack)).toList());
		}
	}
}
