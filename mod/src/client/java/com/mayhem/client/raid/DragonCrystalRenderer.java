package com.mayhem.client.raid;

import com.mayhem.Mayhem;
import com.mayhem.raid.BossFlight;
import com.mayhem.raid.BossGuard;
import com.mayhem.raid.boss.DragonCrystal;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EndCrystalRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EndCrystalRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** 엔드 수정: 바닐라 엔드 수정 엔티티의 모습 그대로(바닐라 렌더러에 맡긴다). 맞을수록 작아지고, 이어진 수정까지 보라색 광선을, 회복시키는 보스까지 바닐라의 회복 광선을 그린다. */
public class DragonCrystalRenderer extends EntityRenderer<DragonCrystal, DragonCrystalRenderer.State> {
	private static final Identifier BEAM = Mayhem.id("textures/fx/void_beam.png");
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final double BEAM_HEIGHT = 1.1;
	private static final double BEAM_HALF = 0.7;
	/** 광선이 닿는 다른 수정까지의 거리를 넉넉히 */
	private static final double REACH = 16;

	public static class State extends EndCrystalRenderState {
		float size;
		boolean hidden;
		@Nullable Vec3 beam;
	}

	private final EndCrystalRenderer vanilla;

	public DragonCrystalRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.vanilla = new EndCrystalRenderer(context);
		this.shadowRadius = 0.5F;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(DragonCrystal entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.size = 0.75F + 0.35F * entity.hits() / DragonCrystal.MAX_HITS;
		// 토벌자 탑뷰에서 기둥을 걷어 내면 받침도 빼고, 나를 가리는 수정은 그리지 않는다
		state.showsBottom = !Cutaway.hides(entity.blockPosition().below(2));
		state.hidden = !state.showsBottom && HunterView.inFront(entity.getBoundingBox());
		Vec3 boss = healed(entity, partialTick);
		// 바닐라 렌더러는 줄인 크기 안에서 광선을 그린다
		state.beamOffset = boss == null ? null : boss.subtract(entity.getPosition(partialTick)).scale(1 / state.size);
		Entity link = entity.link();
		state.beam = link == null ? null : link.position().subtract(entity.position());
	}

	@Override
	protected AABB getBoundingBoxForCulling(DragonCrystal entity, float partialTick) {
		AABB box = super.getBoundingBoxForCulling(entity, partialTick).inflate(REACH, 1, REACH);
		Vec3 boss = healed(entity, partialTick);
		return boss == null ? box : box.minmax(new AABB(boss, boss));
	}

	/** 이 수정이 회복시키는 보스의 몸 가운데. 없으면 null */
	private static @Nullable Vec3 healed(DragonCrystal entity, float partialTick) {
		if (!entity.healing()) {
			return null;
		}
		for (Player player : entity.level().players()) {
			if (BossGuard.isBoss(player) && !BossFlight.hidden(player) && player instanceof AbstractClientPlayer boss) {
				Vec3 at = FlightView.at(boss, partialTick);
				return (at == null ? boss.getPosition(partialTick) : at).add(0, boss.getBbHeight() * 0.55, 0);
			}
		}
		return null;
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.hidden) {
			return;
		}
		poseStack.pushPose();
		poseStack.scale(state.size, state.size, state.size);
		// 이름표 등 공통 부분까지 바닐라가 그린다
		vanilla.submit(state, poseStack, collector, camera);
		poseStack.popPose();
		if (state.beam != null) {
			Vec3 from = new Vec3(0, BEAM_HEIGHT, 0);
			Vec3 to = state.beam.add(from);
			Vec3 way = state.beam.normalize();
			Vec3 flat = way.cross(new Vec3(0, 1, 0)).normalize().scale(BEAM_HALF);
			Vec3 tall = new Vec3(0, BEAM_HALF * 0.7, 0);
			// 1초에 한 번 넘게 흐르는 물결
			float flow = -(state.ageInTicks * 0.06F % 1);
			float end = flow + (float) state.beam.length() / 5;
			collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BEAM), (pose, buffer) -> {
				band(pose, buffer, from, to, flat, new Vec3(0, 1, 0), flow, end);
				band(pose, buffer, from, to, tall, flat.normalize(), flow, end);
			});
		}
	}

	/** 광선 텍스처를 길이로 되풀이한 띠(양면) */
	private static void band(PoseStack.Pose pose, VertexConsumer buffer, Vec3 from, Vec3 to, Vec3 half, Vec3 normal, float u0, float u1) {
		for (int side = -1; side <= 1; side += 2) {
			Vec3 edge = half.scale(side);
			vertex(pose, buffer, from.subtract(edge), u0, 0, normal.scale(side));
			vertex(pose, buffer, to.subtract(edge), u1, 0, normal.scale(side));
			vertex(pose, buffer, to.add(edge), u1, 1, normal.scale(side));
			vertex(pose, buffer, from.add(edge), u0, 1, normal.scale(side));
		}
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Vec3 p, float u, float v, Vec3 n) {
		buffer.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(1F, 1F, 1F, 0.9F)
				.setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT)
				.setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
	}
}
