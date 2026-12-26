package com.mayhem.client.raid;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * 보스전 화면은 640×360 판에 좌표를 정해 그린다. GUI 배율 때문에 화면이 더 작으면 판을 통째로 줄이고, 크면 가운데에 둔다.
 * 버튼은 줄이지 않은 화면 좌표에 놓는다(마우스 판정이 바닐라 그대로이게).
 */
public record RaidStage(float scale, float left, float top) {
	public static final int WIDTH = 640;
	public static final int HEIGHT = 360;

	public static RaidStage fit(int width, int height) {
		float scale = Math.min(1, Math.min(width / (float) WIDTH, height / (float) HEIGHT));
		return new RaidStage(scale, (width - WIDTH * scale) / 2, (height - HEIGHT * scale) / 2);
	}

	public int x(float x) {
		return Math.round(left + x * scale);
	}

	public int y(float y) {
		return Math.round(top + y * scale);
	}

	public int size(float size) {
		return Math.round(size * scale);
	}

	public float mouseX(double x) {
		return (float) (x - left) / scale;
	}

	public float mouseY(double y) {
		return (float) (y - top) / scale;
	}

	public void draw(GuiGraphicsExtractor g, Runnable content) {
		g.pose().pushMatrix();
		g.pose().translate(left, top);
		g.pose().scale(scale, scale);
		content.run();
		g.pose().popMatrix();
	}
}
