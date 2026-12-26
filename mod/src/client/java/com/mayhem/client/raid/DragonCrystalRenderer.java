package com.mayhem.client.raid;

import com.mayhem.Mayhem;
import com.mayhem.raid.boss.DragonCrystal;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.ThrownItemRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** 엔드 수정(임시 모습): 바닐라 엔드 수정 아이템을 크게 띄워 돌린다. 맞을수록 작아지고, 이어진 수정까지 보라색 광선을 그린다. */
public class DragonCrystalRenderer extends EntityRenderer<DragonCrystal, DragonCrystalRenderer.State> {
	private static final Identifier GLOW = Mayhem.id("textures/fx/fx_glow.png");
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final double BEAM_HEIGHT = 1.1;
	private static final double BEAM_HALF = 0.7;
	/** 광선이 닿는 다른 수정까지의 거리를 넉넉히 */
	private static final double REACH = 16;

	public static class State extends ThrownItemRenderState {
		float time;
		float size;
		@Nullable Vec3 beam;
	}

	private final ItemModelResolver items;

	public DragonCrystalRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.items = context.getItemModelResolver();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(DragonCrystal entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		items.updateForNonLiving(state.item, new ItemStack(Items.END_CRYSTAL), ItemDisplayContext.FIXED, entity);
		state.time = entity.tickCount + partialTick;
		state.size = 1.6F + 0.6F * entity.hits() / DragonCrystal.MAX_HITS;
		Entity link = entity.link();
		state.beam = link == null ? null : link.position().subtract(entity.position());
	}

	@Override
	protected AABB getBoundingBoxForCulling(DragonCrystal entity, float partialTick) {
		return super.getBoundingBoxForCulling(entity, partialTick).inflate(REACH, 1, REACH);
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		poseStack.pushPose();
		poseStack.translate(0, BEAM_HEIGHT + 0.12 * Math.sin(state.time * 0.12), 0);
		poseStack.rotate(Axis.YP.rotationDegrees(state.time * 4));
		poseStack.scale(state.size, state.size, state.size);
		state.item.submit(poseStack, collector, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, state.outlineColor);
		poseStack.popPose();
		if (state.beam != null) {
			Vec3 from = new Vec3(0, BEAM_HEIGHT, 0);
			Vec3 to = state.beam.add(from);
			Vec3 way = state.beam.normalize();
			Vec3 flat = way.cross(new Vec3(0, 1, 0)).normalize().scale(BEAM_HALF);
			Vec3 tall = new Vec3(0, BEAM_HALF * 0.7, 0);
			float pulse = 0.8F + 0.2F * (float) Math.sin(state.time * 0.7);
			collector.submitCustomGeometry(poseStack, RenderTypes.energySwirl(GLOW, 0F, 0F), (pose, buffer) -> {
				band(pose, buffer, from, to, flat, new Vec3(0, 1, 0), pulse);
				band(pose, buffer, from, to, tall, flat.normalize(), pulse);
			});
		}
		super.submit(state, poseStack, collector, camera);
	}

	/** 빛 텍스처의 한가운데 줄을 길게 늘인 띠(양면) */
	private static void band(PoseStack.Pose pose, VertexConsumer buffer, Vec3 from, Vec3 to, Vec3 half, Vec3 normal, float brightness) {
		for (int side = -1; side <= 1; side += 2) {
			Vec3 edge = half.scale(side);
			vertex(pose, buffer, from.subtract(edge), 0, brightness, normal.scale(side));
			vertex(pose, buffer, to.subtract(edge), 0, brightness, normal.scale(side));
			vertex(pose, buffer, to.add(edge), 1, brightness, normal.scale(side));
			vertex(pose, buffer, from.add(edge), 1, brightness, normal.scale(side));
		}
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Vec3 p, float v, float brightness, Vec3 n) {
		buffer.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(0.75F * brightness, 0.25F * brightness, brightness, 1F)
				.setUv(0.5F, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT)
				.setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
	}
}
