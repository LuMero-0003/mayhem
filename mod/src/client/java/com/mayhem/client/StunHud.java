package com.mayhem.client;

import com.mayhem.client.ui.MayhemUi;
import com.mayhem.combat.Stun;
import com.mayhem.raid.BossAction;
import com.mayhem.raid.BossBody;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

/** 기절한 동안 화면 가운데 아래에 이름과 남은 시간. 후처리를 꺼도 보인다(화면 효과는 VisualCueManager의 stunned). */
public final class StunHud implements HudElement {
	private static final int WIDTH = 72;

	/** 이번 기절의 처음 길이(막대의 끝) */
	private static int total;

	/** 남은 기절 시간(tick). 보스는 상태 효과 대신 동작으로 기절한다 */
	public static int remaining() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || !player.isAlive() || player.isSpectator()) {
			return 0;
		}
		var effect = player.getEffect(Stun.EFFECT);
		if (effect != null) {
			return effect.getDuration();
		}
		BossAction action = player.getAttached(BossBody.ACTION);
		return action != null && action.name().equals(BossAction.STUN)
				? (int) Math.max(0, action.start() + action.ticks() - player.level().getGameTime()) : 0;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		int remaining = remaining();
		total = remaining == 0 ? 0 : Math.max(total, remaining);
		Minecraft minecraft = Minecraft.getInstance();
		if (remaining == 0 || AugmentHud.hiddenByScreen(minecraft)) {
			return;
		}
		Component name = Stun.EFFECT.value().getDisplayName();
		int x = (g.guiWidth() - WIDTH) / 2;
		int y = g.guiHeight() / 2 + 18;
		MayhemUi.accentPanel(g, x, y, WIDTH, 24, MayhemUi.DANGER);
		g.centeredText(minecraft.font, name, g.guiWidth() / 2, y + 4, MayhemUi.TEXT);
		MayhemUi.bar(g, x + 6, y + 15, WIDTH - 12, 5, (float) remaining / total, MayhemUi.DANGER);
	}
}
