package com.mayhem.client.fx;

import com.mayhem.Mayhem;
import com.mayhem.client.combat.MagicMissileRenderer;
import com.mayhem.combat.MagicMissile;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;

/** 마법 미사일이 맞았을 때의 작은 폭발(2026-12-26): 번지는 빛 + 퍼지는 고리 + 별. 카메라를 향한다. */
final class SkillFxArcane {
	private static final Identifier GLOW = Mayhem.id("textures/fx/fx_glow.png");
	private static final Identifier RING = Mayhem.id("textures/fx/crit_ring.png");
	private static final Identifier STAR = Mayhem.id("textures/fx/crit_star.png");

	private SkillFxArcane() {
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
