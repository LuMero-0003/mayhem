package com.mayhem.client;

import com.mayhem.client.screen.AugmentCard;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import org.jspecify.annotations.Nullable;

/**
 * 피해 출처 키(서버 GameResults.logKey 형식 "분류|id", 킬로그는 환경 사망 "env|피해 종류 id"도)의 아이콘·이름.
 * 결과 화면 피해 로그와 배틀로얄 킬로그(KillFeedHud)가 같이 쓴다. 상태 효과가 있는 피해는 그 효과 아이콘(sprite).
 */
public final class DamageIcons {
	public record Source(ItemStack icon, Component name, @Nullable Identifier sprite) {
	}

	private DamageIcons() {
	}

	/** augmentIcon: 증강 id → 아이콘(모르면 빈 값) */
	public static Source resolve(String key, Function<Identifier, Optional<Identifier>> augmentIcon) {
		int bar = key.indexOf('|');
		String kind = bar < 0 ? "o" : key.substring(0, bar);
		String id = bar < 0 ? key : key.substring(bar + 1);
		Identifier rid = Identifier.tryParse(id);
		return switch (kind) {
			case "w" -> {
				Item item = rid == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(rid);
				yield item == Items.AIR ? new Source(new ItemStack(Items.AIR), Component.translatable("mayhem.result.log.unarmed"), null)
						: new Source(new ItemStack(item), new ItemStack(item).getHoverName(), null);
			}
			case "a", "p" -> new Source(rid == null ? new ItemStack(Items.PAPER) : augmentIcon.apply(rid)
					.map(com.mayhem.augment.AugmentIcons::stack).orElseGet(() -> new ItemStack(Items.PAPER)),
					rid == null ? Component.literal(id) : AugmentCard.name(rid), null);
			case "s" -> new Source(new ItemStack(Items.BOOK),
					rid == null ? Component.literal(id) : Component.translatable("synergy." + rid.getNamespace() + "." + rid.getPath()), null);
			case "e" -> {
				Item icon = switch (id) {
					case "fire" -> Items.FIRE_CHARGE;
					case "lightning" -> Items.TRIDENT;
					default -> Items.POTION;
				};
				Component name = id.contains(":") && rid != null
						? Component.translatable("effect." + rid.getNamespace() + "." + rid.getPath())
						: Component.translatable("mayhem.result.log.effect." + id);
				Identifier effectId = id.equals("freeze") ? Identifier.withDefaultNamespace("freezing") : id.contains(":") ? rid : null;
				yield new Source(new ItemStack(icon), Component.translatable("mayhem.result.log.effect", name), effectSprite(effectId));
			}
			case "pe", "o" -> {
				Optional<EntityType<?>> type = rid == null ? Optional.empty() : BuiltInRegistries.ENTITY_TYPE.getOptional(rid);
				ItemStack icon = type.flatMap(SpawnEggItem::byId).map(h -> new ItemStack(h.value()))
						.orElseGet(() -> new ItemStack(kind.equals("o") ? Items.GUNPOWDER : Items.BONE));
				yield new Source(icon, type.<Component>map(EntityType::getDescription).orElseGet(() -> Component.literal(id)), null);
			}
			case "env" -> environment(id);
			default -> new Source(new ItemStack(Items.PAPER), Component.translatable("mayhem.result.log.unknown", id), null);
		};
	}

	/** 처치자 없는 죽음: 피해 종류별 아이콘 */
	private static Source environment(String id) {
		String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
		Identifier sprite = null;
		Item item = switch (path) {
			case "fall", "ender_pearl", "stalagmite", "falling_stalactite" -> Items.FEATHER;
			case "lava", "hot_floor" -> Items.LAVA_BUCKET;
			case "in_fire", "on_fire", "campfire", "fireball", "unattributed_fireball" -> Items.FIRE_CHARGE;
			case "drown" -> Items.WATER_BUCKET;
			case "out_of_world" -> Items.ENDER_PEARL;
			case "explosion", "player_explosion", "bad_respawn_point" -> Items.TNT;
			case "starve" -> Items.ROTTEN_FLESH;
			case "cactus" -> Items.CACTUS;
			case "sweet_berry_bush" -> Items.SWEET_BERRIES;
			case "fly_into_wall" -> Items.ELYTRA;
			case "falling_block", "falling_anvil" -> Items.ANVIL;
			case "in_wall", "cramming" -> Items.GRAVEL;
			case "dry_out" -> Items.SPONGE;
			case "generic_kill" -> Items.IRON_SWORD;
			case "lightning_bolt" -> Items.TRIDENT;
			case "magic", "indirect_magic" -> Items.POTION;
			// 모르는 원인: 빈 아이콘(킬로그는 물음표)
			default -> Items.AIR;
		};
		switch (path) {
			case "outside_border" -> sprite = com.mayhem.client.ui.MayhemUi.ICON_ZONE;
			case "freeze" -> sprite = effectSprite(Identifier.withDefaultNamespace("freezing"));
			case "wither" -> sprite = effectSprite(Identifier.withDefaultNamespace("wither"));
			default -> {
			}
		}
		return new Source(new ItemStack(item), Component.literal(id), sprite);
	}

	private static @Nullable Identifier effectSprite(@Nullable Identifier effectId) {
		return effectId == null ? null : BuiltInRegistries.MOB_EFFECT.get(effectId)
				.map(net.minecraft.client.gui.Hud::getMobEffectSprite).orElse(null);
	}

	/** size×size 칸에 아이콘(효과 sprite가 있으면 그것, 아이템은 축소). 빈손이면 그리지 않는다. */
	public static void draw(GuiGraphicsExtractor graphics, Source source, int x, int y, int size) {
		if (source.sprite() != null) {
			graphics.blitSprite(net.minecraft.client.gui.GuiPipeline.TEXTURED, source.sprite(), x, y, size, size);
		} else if (!source.icon().isEmpty()) {
			var pose = graphics.pose();
			pose.pushMatrix();
			pose.translate(x, y);
			pose.scale(size / 16F, size / 16F);
			graphics.fakeItem(source.icon(), 0, 0);
			pose.popMatrix();
		}
	}
}
