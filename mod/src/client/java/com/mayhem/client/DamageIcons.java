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

	/** 바닐라에 어울리는 아이콘이 없는 출처(2026-12-21, Codex 그림 gui/sprites/icon/) */
	private static final Identifier LIGHTNING = com.mayhem.Mayhem.id("icon/lightning");
	private static final Identifier BURNING = com.mayhem.Mayhem.id("icon/burning");
	private static final Identifier FIST = com.mayhem.Mayhem.id("icon/fist");
	/** 출처를 모르는 피해(종이 대신, 2026-12-21) */
	private static final Identifier OTHER = com.mayhem.Mayhem.id("icon/other_damage");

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
				yield item == Items.AIR ? new Source(new ItemStack(Items.AIR), Component.translatable("mayhem.result.log.unarmed"), FIST)
						: new Source(new ItemStack(item), new ItemStack(item).getHoverName(), null);
			}
			case "a", "p" -> {
				ItemStack icon = rid == null ? ItemStack.EMPTY : augmentIcon.apply(rid)
						.map(com.mayhem.augment.AugmentIcons::stack).orElse(ItemStack.EMPTY);
				yield new Source(icon, rid == null ? Component.literal(id) : AugmentCard.name(rid), icon.isEmpty() ? OTHER : null);
			}
			case "b" -> new Source(ItemStack.EMPTY, com.mayhem.client.raid.RaidHud.skillName(id), com.mayhem.client.raid.RaidHud.skillIcon(id));
			// 시너지: 그 시너지의 대표 증강 아이콘(호출하는 쪽이 정함), 모르면 책
			case "s" -> new Source(rid == null ? new ItemStack(Items.BOOK) : augmentIcon.apply(rid)
					.map(com.mayhem.augment.AugmentIcons::stack).orElseGet(() -> new ItemStack(Items.BOOK)),
					rid == null ? Component.literal(id) : Component.translatable("synergy." + rid.getNamespace() + "." + rid.getPath()), null);
			case "e" -> {
				Item icon = Items.POTION;
				Component name = id.contains(":") && rid != null
						? Component.translatable("effect." + rid.getNamespace() + "." + rid.getPath())
						: Component.translatable("mayhem.result.log.effect." + id);
				Identifier effectId = id.equals("freeze") ? Identifier.withDefaultNamespace("freezing") : id.contains(":") ? rid : null;
				Identifier sprite = switch (id) {
					case "fire" -> BURNING;
					case "lightning" -> LIGHTNING;
					default -> effectSprite(effectId);
				};
				yield new Source(new ItemStack(icon), Component.translatable("mayhem.result.log.effect", name), sprite);
			}
			case "pe", "o" -> {
				Optional<EntityType<?>> type = rid == null ? Optional.empty() : BuiltInRegistries.ENTITY_TYPE.getOptional(rid);
				if (type.isEmpty() && kind.equals("o")) {
					// 엔티티가 아니면 피해 종류 id(공격자는 있지만 직접 맞힌 것이 없는 피해)
					Source env = environment(id);
					if (!env.icon().isEmpty() || env.sprite() != null) {
						yield env;
					}
				}
				Identifier sprite = rid != null && rid.getPath().equals("lightning_bolt") ? LIGHTNING : null;
				ItemStack icon = type.flatMap(SpawnEggItem::byId).map(h -> new ItemStack(h.value()))
						.orElseGet(() -> new ItemStack(rid == null ? Items.AIR : entityItem(rid.getPath())));
				if (icon.isEmpty() && sprite == null) {
					if (kind.equals("o")) {
						sprite = OTHER;
					} else {
						icon = new ItemStack(Items.BONE);
					}
				}
				yield new Source(icon, type.<Component>map(EntityType::getDescription).orElseGet(() -> Component.literal(id)), sprite);
			}
			case "env" -> environment(id);
			default -> new Source(ItemStack.EMPTY, Component.translatable("mayhem.result.log.unknown", id), OTHER);
		};
	}

	/** 처치자 없는 죽음: 피해 종류별 아이콘 */
	private static Source environment(String id) {
		String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
		Identifier sprite = null;
		Item item = switch (path) {
			case "fall", "ender_pearl", "stalagmite", "falling_stalactite" -> Items.FEATHER;
			case "lava", "hot_floor" -> Items.LAVA_BUCKET;
			case "campfire" -> Items.CAMPFIRE;
			case "fireball", "unattributed_fireball" -> Items.FIRE_CHARGE;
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
			case "generic_kill" -> Items.COMMAND_BLOCK;
			case "arrow", "trident", "mob_projectile" -> Items.ARROW;
			case "thorns" -> Items.ROSE_BUSH;
			case "sonic_boom" -> Items.ECHO_SHARD;
			case "dragon_breath" -> Items.DRAGON_BREATH;
			case "wind_charge" -> Items.WIND_CHARGE;
			case "magic", "indirect_magic" -> Items.POTION;
			// 모르는 원인: 빈 아이콘(킬로그는 물음표)
			default -> Items.AIR;
		};
		switch (path) {
			case "outside_border" -> sprite = com.mayhem.client.ui.MayhemUi.ICON_ZONE;
			case "lightning_bolt" -> sprite = LIGHTNING;
			case "in_fire", "on_fire" -> sprite = BURNING;
			case "freeze" -> sprite = effectSprite(Identifier.withDefaultNamespace("freezing"));
			case "wither" -> sprite = effectSprite(Identifier.withDefaultNamespace("wither"));
			default -> {
			}
		}
		return new Source(new ItemStack(item), Component.literal(id), sprite);
	}

	/** 스폰 알이 없는 엔티티(투사체·폭발물 등)의 아이템 아이콘 */
	private static Item entityItem(String path) {
		return switch (path) {
			case "tnt" -> Items.TNT;
			case "tnt_minecart" -> Items.TNT_MINECART;
			case "firework_rocket" -> Items.FIREWORK_ROCKET;
			case "end_crystal" -> Items.END_CRYSTAL;
			case "area_effect_cloud", "lingering_potion" -> Items.LINGERING_POTION;
			case "splash_potion" -> Items.SPLASH_POTION;
			case "falling_block" -> Items.ANVIL;
			case "fireball", "small_fireball" -> Items.FIRE_CHARGE;
			case "dragon_fireball" -> Items.DRAGON_BREATH;
			case "wither_skull" -> Items.WITHER_SKELETON_SKULL;
			case "arrow" -> Items.ARROW;
			case "spectral_arrow" -> Items.SPECTRAL_ARROW;
			case "trident" -> Items.TRIDENT;
			case "snowball" -> Items.SNOWBALL;
			case "egg" -> Items.EGG;
			case "shulker_bullet" -> Items.SHULKER_SHELL;
			case "wind_charge", "breeze_wind_charge" -> Items.WIND_CHARGE;
			case "evoker_fangs" -> Items.EVOKER_SPAWN_EGG;
			case "llama_spit" -> Items.LLAMA_SPAWN_EGG;
			default -> Items.AIR;
		};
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
