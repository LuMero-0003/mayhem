package com.mayhem.client.raid;

import com.mayhem.Mayhem;
import com.mayhem.raid.BossBody;
import com.mayhem.raid.boss.DragonCrystal;
import com.mayhem.raid.boss.DragonRig;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

/** 보스 id → 렌더러. {@code EntityRenderDispatcherBossMixin}이 리소스를 다시 읽을 때 만들고, 그릴 때 찾는다. */
public final class BossRenderers {
	private static final Map<Identifier, Function<EntityRendererProvider.Context, BossRenderer>> PROVIDERS = new HashMap<>();
	private static final Map<Identifier, BossRenderer> RENDERERS = new HashMap<>();

	private BossRenderers() {
	}

	public static void register() {
		ModelLayerRegistry.registerModelLayer(SiegeGiantModel.LAYER, SiegeGiantGeometry::create);
		Identifier giant = Mayhem.id("siege_giant");
		PROVIDERS.put(giant, context -> new BossRenderer(context, giant, new SiegeGiantModel(context.bakeLayer(SiegeGiantModel.LAYER)),
				com.mayhem.raid.boss.SiegeGiantRig.SIZE, 3.2F));
		// 임시 모습: 정식 모델을 만들면 바꾼다
		Identifier dragon = Mayhem.id("ender_dragon");
		ModelLayerLocation layer = new ModelLayerLocation(dragon, "main");
		ModelLayerRegistry.registerModelLayer(layer, () -> RigBoxModel.create(new DragonRig()));
		PROVIDERS.put(dragon, context -> new BossRenderer(context, dragon, new RigBoxModel(context.bakeLayer(layer), new DragonRig()),
				DragonRig.SIZE, 3.2F));
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, ResourceKey.create(ClientRegistries.ENTITY_RENDERER, DragonCrystal.KEY.identifier()),
				(EntityRendererProvider<DragonCrystal>) DragonCrystalRenderer::new);
	}

	public static void reload(EntityRendererProvider.Context context) {
		RENDERERS.clear();
		PROVIDERS.forEach((id, provider) -> RENDERERS.put(id, provider.apply(context)));
	}

	/** 보스로 그릴 플레이어가 아니면 null */
	public static @Nullable BossRenderer of(Entity entity) {
		if (!(entity instanceof AbstractClientPlayer player) || player.isSpectator()) {
			return null;
		}
		Identifier boss = player.getAttached(BossBody.BOSS);
		return boss == null ? null : RENDERERS.get(boss);
	}
}
