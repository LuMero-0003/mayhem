package com.mayhem.client.screen;

import com.mayhem.client.raid.RaidCards;
import com.mayhem.client.raid.RaidHud;
import com.mayhem.client.raid.RaidStage;
import com.mayhem.client.ui.MayhemButton;
import com.mayhem.client.ui.MayhemUi;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** 640×360 판에 그리는 보스전 화면의 바탕 */
abstract class RaidStageScreen extends Screen {
	static final int BACKDROP = 0xB00A0D14;
	protected RaidStage stage = RaidStage.fit(RaidStage.WIDTH, RaidStage.HEIGHT);

	protected RaidStageScreen(Component title) {
		super(title);
	}

	/** 판 좌표로 그린다. mx, my도 판 좌표 */
	protected abstract void draw(GuiGraphicsExtractor g, float mx, float my);

	/** 버튼보다 위에, 화면 좌표로(툴팁) */
	protected void drawOver(GuiGraphicsExtractor g, float mx, float my) {
	}

	@Override
	protected void init() {
		stage = RaidStage.fit(width, height);
	}

	protected MayhemButton button(Component text, int x, int y, int w, int h, MayhemButton.Style style, Button.OnPress press) {
		return MayhemButton.builder(text, press).bounds(stage.x(x), stage.y(y), stage.size(w), stage.size(h)).style(style).build();
	}

	/** 큰 제목과 설명, 남은 시간(0이면 없음) */
	protected static void header(GuiGraphicsExtractor g, Component title, Component line, int seconds) {
		RaidCards.text(g, title, RaidStage.WIDTH / 2F, 16, MayhemUi.GOLD, 2, 1, 520);
		RaidCards.text(g, line, RaidStage.WIDTH / 2F, 36, MayhemUi.TEXT_DIM, 1, 1, 520);
		if (seconds > 0) {
			MayhemUi.panel(g, 588, 14, 38, 16);
			RaidCards.text(g, Component.literal(RaidHud.time(seconds)), 607, 18, MayhemUi.GOLD, 1, 1, 34);
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		extractBlurredBackground(graphics);
		graphics.fill(0, 0, width, height, BACKDROP);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		float mx = stage.mouseX(graphics.mouseX());
		float my = stage.mouseY(graphics.mouseY());
		stage.draw(graphics, () -> draw(graphics, mx, my));
		super.extractRenderState(graphics);
		drawOver(graphics, mx, my);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
