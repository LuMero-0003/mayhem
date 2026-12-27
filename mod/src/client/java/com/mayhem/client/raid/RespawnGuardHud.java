package com.mayhem.client.raid;

import com.mayhem.client.AugmentHud;
import com.mayhem.client.ui.MayhemUi;
import com.mayhem.raid.RespawnGuard;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

/** 부활 보호를 받는 본인의 화면: 금빛 가장자리와 이름·남은 시간·풀리는 조건. */
public final class RespawnGuardHud implements HudElement {
	/** 남은 시간(tick). 보호를 받지 않으면 0 */
	public static int remaining() {
		LocalPlayer player = Minecraft.getInstance().player;
		Long until = player == null || player.isSpectator() ? null : player.getAttached(RespawnGuard.UNTIL);
		return until == null ? 0 : (int) Math.clamp(until - player.level().getGameTime(), 0, RespawnGuard.TICKS);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		int remaining = remaining();
		Minecraft minecraft = Minecraft.getInstance();
		if (remaining == 0 || AugmentHud.hiddenByScreen(minecraft)) {
			return;
		}
		float pulse = 0.8F + 0.2F * (float) Math.sin(MayhemUi.now() / 300.0);
		// 끝나기 2초 전부터 옅어진다
		MayhemUi.edgeGlow(g, MayhemUi.GOLD, (int) (120 * pulse * Math.min(1, remaining / 40F)));
		Font font = minecraft.font;
		Component name = Component.translatable("mayhem.raid.hud.guard", String.format("%.1f", remaining / 20F));
		Component hint = Component.translatable("mayhem.raid.hud.guard.hint");
		int width = Math.max(font.width(name), font.width(hint)) + 16;
		int x = (g.guiWidth() - width) / 2;
		int y = g.guiHeight() / 2 + 18;
		MayhemUi.accentPanel(g, x, y, width, 36, MayhemUi.GOLD);
		g.centeredText(font, name, g.guiWidth() / 2, y + 5, MayhemUi.GOLD);
		g.centeredText(font, hint, g.guiWidth() / 2, y + 16, MayhemUi.TEXT);
		MayhemUi.bar(g, x + 6, y + 28, width - 12, 4, (float) remaining / RespawnGuard.TICKS, MayhemUi.GOLD);
	}
}
