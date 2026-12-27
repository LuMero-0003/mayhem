package com.mayhem.client.fx;

import com.mayhem.Mayhem;
import com.mayhem.client.combat.MagicMissileRenderer;
import com.mayhem.combat.MagicMissile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/** 마법 미사일이 맞았을 때의 작은 폭발(2026-12-26): 번지는 빛 + 퍼지는 고리 + 별. 카메라를 향한다. */
final class SkillFxArcane {
	private static final Identifier GLOW = Mayhem.id("textures/fx/fx_glow.png");
	private static final Identifier RING = Mayhem.id("textures/fx/crit_ring.png");
	/** 알파 혼합(밝은 바닥에서도 보이게): 빛 덩어리와 마법진. gen_fx_textures_j.py */
	private static final Identifier ORB = Mayhem.id("textures/fx/staff_orb.png");
	private static final Identifier CIRCLE = Mayhem.id("textures/fx/staff_circle.png");
	private static final Identifier STAR = Mayhem.id("textures/fx/crit_star.png");

	private SkillFxArcane() {
	}

	/** 지팡이를 다 모은 동안: 끝에 맥동하는 빛 덩어리와 도는 별, 발밑에 도는 고리. 멀리서 볼수록(탑뷰) 크게 */
	static void ready(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		if (!s.hasMouth) {
			return;
		}
		boolean chrono = s.kind.endsWith("1");
		int head = MagicMissile.color(chrono, 0);
		int tail = MagicMissile.color(chrono, 1);
		Vec3 eye = s.mouth.subtract(s.look.scale(0.5)).add(0, 0.2, 0);
		Vec3 side = s.look.cross(new Vec3(0, 1, 0));
		side = side.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : side.normalize();
		Vec3 above = side.cross(s.look);
		// 1인칭의 지팡이는 언제나 시야각 70도로 그려지므로, 보석 뒤에 오도록 시야각에 맞춘다
		double wide = Math.tan(Math.toRadians(Minecraft.getInstance().gameRenderer.mainCamera().getFov()) / 2) / Math.tan(Math.toRadians(35));
		Vec3 tip = s.ownView ? eye.add(s.look.scale(1.1)).add(side.scale(0.9 * wide)).add(above.scale(-0.1 * wide)) : eye.add(s.look.scale(1.15)).add(side.scale(0.12)).add(above.scale(0.3));
		float far = s.ownView ? 0.5F : (float) Math.clamp(camera.pos.distanceTo(new Vec3(s.x, s.y, s.z)) / 11, 1, 2.3);
		float pop = Math.clamp(s.time / 5, 0F, 1F);
		float beat = 1 + 0.12F * (float) Math.sin(s.time * 0.5F);
		float size = 0.62F * far * beat;
		poseStack.pushPose();
		poseStack.translate(tip.x, tip.y, tip.z);
		poseStack.rotate(camera.orientation);
		collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(ORB), (pose, buffer) -> MagicMissileRenderer.front(pose, buffer, size * 0.62F, 0xFFFFFF, 1));
		collector.submitCustomGeometry(poseStack, RenderTypes.energySwirl(GLOW, 0F, 0F), (pose, buffer) -> {
			MagicMissileRenderer.square(pose, buffer, size * 1.7F, head, 0.9F);
			MagicMissileRenderer.square(pose, buffer, size * 0.9F, 0xFFFFFF, 0.8F);
		});
		if (pop < 1) {
			collector.submitCustomGeometry(poseStack, RenderTypes.energySwirl(RING, 0F, 0F), (pose, buffer) -> MagicMissileRenderer.square(pose, buffer, size * (0.6F + 3 * pop), tail, 1 - pop));
		}
		for (int i = 0; i < 2; i++) {
			int color = i == 0 ? head : tail;
			float reach = size * (i == 0 ? 1.9F : 1.35F);
			poseStack.pushPose();
			poseStack.rotate(Axis.ZP.rotation(s.time * (i == 0 ? 0.12F : -0.17F)));
			collector.submitCustomGeometry(poseStack, RenderTypes.energySwirl(STAR, 0F, 0F), (pose, buffer) -> MagicMissileRenderer.square(pose, buffer, reach, color, 0.9F));
			poseStack.popPose();
		}
		poseStack.popPose();
		if (!s.ownView) {
			poseStack.pushPose();
			poseStack.translate(0, 0.06, 0);
			poseStack.rotate(Axis.YP.rotation(s.time * 0.06F));
			poseStack.rotate(Axis.XP.rotation((float) -Math.PI / 2));
			collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(CIRCLE), (pose, buffer) -> MagicMissileRenderer.front(pose, buffer, 1.25F * (0.4F + 0.6F * pop), head, 1));
			poseStack.popPose();
		}
	}

	static void submit(SkillFxRenderer.State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		boolean chrono = s.kind.endsWith("1");
		int head = MagicMissile.color(chrono, 0);
		int tail = MagicMissile.color(chrono, 1);
		float t = Math.clamp(s.time / s.lifetime, 0F, 1F);
		float out = 1 - (1 - t) * (1 - t) * (1 - t);
		float fade = 1 - t;
		poseStack.pushPose();
		poseStack.rotate(camera.orientation);
		collector.submitCustomGeometry(poseStack, RenderTypes.energySwirl(GLOW, 0F, 0F), (pose, buffer) -> {
			MagicMissileRenderer.square(pose, buffer, s.radius * (0.6F + 0.4F * out), head, fade);
			MagicMissileRenderer.square(pose, buffer, s.radius * 0.45F, 0xFFFFFF, fade * fade);
		});
		collector.submitCustomGeometry(poseStack, RenderTypes.energySwirl(RING, 0F, 0F),
				(pose, buffer) -> MagicMissileRenderer.square(pose, buffer, s.radius * (0.3F + 1.1F * out), tail, fade));
		collector.submitCustomGeometry(poseStack, RenderTypes.energySwirl(STAR, 0F, 0F),
				(pose, buffer) -> MagicMissileRenderer.square(pose, buffer, s.radius * (0.5F + 0.6F * out), head, fade));
		poseStack.popPose();
	}
}
