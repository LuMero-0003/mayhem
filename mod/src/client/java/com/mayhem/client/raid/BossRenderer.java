package com.mayhem.client.raid;

import com.mayhem.raid.BossAction;
import com.mayhem.raid.BossBody;
import com.mayhem.raid.BossFlight;
import com.mayhem.raid.RaidCutscenes;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 보스가 된 플레이어를 스킨 대신 보스 모델로 그린다(이름표·갑옷·든 아이템 없음). 모델 크기는 size로 정하고 크기 속성은 되돌린다.
 * 텍스처는 {@code textures/entity/boss/<보스>_<단계>.png}, 빛나는 층은 {@code <보스>_glow_<단계>.png},
 * 그 위에서 따로 맥동하는 핵의 빛은 {@code <보스>_core_<단계>.png}.
 */
public class BossRenderer extends LivingEntityRenderer<AbstractClientPlayer, BossRenderState, EntityModel<BossRenderState>> {
	private static final int STAGES = 3;
	/** 모델 1픽셀 = 1/16칸 × 이 값 */
	private final float size;
	private final Identifier[] textures = new Identifier[STAGES];

	public BossRenderer(EntityRendererProvider.Context context, Identifier boss, EntityModel<BossRenderState> model, float size, float shadow) {
		super(context, model, shadow);
		this.size = size;
		Identifier[] glow = new Identifier[STAGES];
		Identifier[] core = new Identifier[STAGES];
		for (int i = 0; i < STAGES; i++) {
			textures[i] = boss.withPath("textures/entity/boss/" + boss.getPath() + "_" + i + ".png");
			glow[i] = boss.withPath("textures/entity/boss/" + boss.getPath() + "_glow_" + i + ".png");
			core[i] = boss.withPath("textures/entity/boss/" + boss.getPath() + "_core_" + i + ".png");
		}
		addLayer(new RenderLayer<>(this) {
			@Override
			public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, BossRenderState state, float yRot, float xRot) {
				light(poseStack, collector, 1, glow[state.stage], light, state, brightness(state));
				light(poseStack, collector, 2, core[state.stage], light, state, coreBrightness(state));
			}

			private void light(PoseStack poseStack, SubmitNodeCollector collector, int order, Identifier texture, int light, BossRenderState state,
					float brightness) {
				int shade = Math.round(255 * brightness * (state.isInvisible ? 0.2F : 1));
				collector.order(order).submitModel(getParentModel(), state, poseStack, RenderTypes.eyes(texture), light,
						OverlayTexture.NO_OVERLAY, 0xFF000000 | shade << 16 | shade << 8 | shade, null, state.outlineColor);
			}
		});
	}

	/** 봉인 중에는 꺼져 가고, 단계가 오를수록 세게 뛴다 */
	private static float brightness(BossRenderState state) {
		if (state.acting(BossAction.SEALED)) {
			return 0.35F + 0.1F * (float) Math.sin(state.ageInTicks * 0.05F);
		}
		if (state.acting(BossAction.DEATH)) {
			// 무너진 뒤 천천히 꺼진다
			return 0.9F * Math.clamp(1 - (state.actionAge - RaidCutscenes.COLLAPSE) / 45, 0F, 1F);
		}
		return 0.88F + 0.12F * (float) Math.sin(state.ageInTicks * (0.08F + 0.08F * state.stage));
	}

	/** 핵은 크기가 아니라 빛으로 뛴다 */
	public static float coreBrightness(BossRenderState state) {
		if (state.acting(BossAction.SEALED) || state.acting(BossAction.DEATH)) {
			return brightness(state);
		}
		return 0.75F + 0.25F * (float) Math.sin(state.ageInTicks * (0.12F + 0.06F * state.stage));
	}

	@Override
	public void submit(BossRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		super.submit(state, poseStack, collector, camera);
		if (state.acting(BossAction.SEALED)) {
			SealChains.submit(poseStack, collector, state.ageInTicks, -1, state.lightCoords);
		}
	}

	/** 하늘로 사라진 동안에는 그리지 않는다 */
	public static boolean shown(AbstractClientPlayer player) {
		return !BossFlight.hidden(player);
	}

	@Override
	public boolean shouldRender(AbstractClientPlayer player, Frustum frustum, double x, double y, double z, float partialTick) {
		return shown(player) && (FlightView.path(player) != null || super.shouldRender(player, frustum, x, y, z, partialTick));
	}

	@Override
	public BossRenderState createRenderState() {
		return new BossRenderState(this);
	}

	@Override
	public void extractRenderState(AbstractClientPlayer player, BossRenderState state, float partialTick) {
		super.extractRenderState(player, state, partialTick);
		if (HunterView.veils()) {
			// 바닐라가 투명한 아군을 그리는 방식: 옅게 비친다
			state.isInvisible = true;
			state.isInvisibleToPlayer = false;
		}
		state.skin = player.getSkin();
		state.id = player.getId();
		state.stage = Math.clamp(player.getAttachedOrElse(BossBody.STAGE, 0), 0, STAGES - 1);
		state.action = player.getAttached(BossBody.ACTION);
		Vec3 flying = FlightView.at(player, partialTick);
		if (flying != null) {
			state.x = flying.x;
			state.y = flying.y;
			state.z = flying.z;
			state.bodyRot = FlightView.path(player).yaw();
			state.yRot = 0;
		}
		state.actionAge = state.action == null ? 0 : Math.max(0, player.level().getGameTime() - state.action.start() + partialTick);
		state.trail = com.mayhem.raid.BossTrail.of(player, partialTick);
		state.tail = com.mayhem.raid.TailSwipe.of(player, state.bodyRot, partialTick);
		if (model instanceof RigModel rig) {
			state.stage = rig.look(state);
		}
	}

	@Override
	public Identifier getTextureLocation(BossRenderState state) {
		return textures[state.stage];
	}

	@Override
	protected void scale(BossRenderState state, PoseStack poseStack) {
		float scale = size / state.scale;
		poseStack.scale(scale, scale, scale);
	}

	@Override
	protected float getShadowRadius(BossRenderState state) {
		return shadowRadius;
	}

	/** 쓰러지는 모습은 모델이 그린다 */
	@Override
	protected float getFlipDegrees() {
		return 0;
	}

	@Override
	protected boolean shouldShowName(AbstractClientPlayer player, double distance) {
		return false;
	}

	@Override
	protected AABB getBoundingBoxForCulling(AbstractClientPlayer player, float partialTick) {
		return super.getBoundingBoxForCulling(player, partialTick).inflate(12, 5, 12);
	}
}
