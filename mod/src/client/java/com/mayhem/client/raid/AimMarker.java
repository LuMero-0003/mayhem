package com.mayhem.client.raid;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** 탑뷰(보스와 토벌자)의 조준점: 커서 자리에 직접 그린다. 창의 커서는 밝은 바닥에 묻히거나 숨겨질 수 있다. */
final class AimMarker implements HudElement {
	private static final int LIGHT = 0xFFFFE08A;
	private static final int DARK = 0xD0101418;

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		Minecraft minecraft = Minecraft.getInstance();
		if (!TopView.active() && !HunterView.aiming()) {
			return;
		}
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate((float) minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()), (float) minecraft.mouseHandler.getScaledYPos(minecraft.getWindow()));
		pose.scale(0.5F, 0.5F);
		for (int i = 0; i < 4; i++) {
			g.fill(-2, -17, 2, -6, DARK);
			g.fill(-1, -16, 1, -7, LIGHT);
			pose.rotate((float) Math.PI / 2);
		}
		g.fill(-2, -2, 2, 2, DARK);
		g.fill(-1, -1, 1, 1, LIGHT);
		pose.popMatrix();
		if (HunterView.aiming()) {
			charge(g, minecraft);
		}
	}

	/** 1인칭 조준점 아래에 나오던 공격 충전 */
	private static void charge(GuiGraphicsExtractor g, Minecraft minecraft) {
		float ready = minecraft.player.getAttackStrengthScale(0);
		if (ready >= 1) {
			return;
		}
		int x = (int) minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()) - 8;
		int y = (int) minecraft.mouseHandler.getScaledYPos(minecraft.getWindow()) + 11;
		g.fill(x - 1, y - 1, x + 17, y + 2, DARK);
		g.fill(x, y, x + Math.round(16 * ready), y + 1, LIGHT);
	}
}
