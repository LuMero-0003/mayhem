package com.mayhem.client.raid;

import com.mayhem.client.fx.MayhemSounds;
import com.mayhem.client.ui.MayhemUi;
import com.mayhem.network.RaidRollPayload;
import com.mayhem.raid.BossRaid;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * 보스전 시작: "이번 보스는" 아래에서 참가자의 머리와 이름이 세로로 돌다가 느려지며 보스에서 멈춘다.
 * 보스를 미리 정해 두었으면 돌리지 않고 바로 보인다. 길이는 서버({@link BossRaid#ROLL_SPIN_TICKS})와 같다.
 */
public final class BossRollOverlay implements HudElement {
	private static final long SPIN_MS = BossRaid.ROLL_SPIN_TICKS * 50L;
	private static final long SHOW_MS = BossRaid.ROLL_SHOW_TICKS * 50L;
	private static final long FADE_MS = 500;
	/** 돌아가는 이름 수 */
	private static final int TURNS = 26;
	private static final int ROW = 26;
	private static final int FACE = 20;

	private static @Nullable RaidRollPayload roll;
	private static long startedAt;
	private static int lastStep;
	private static boolean revealed;

	public static void accept(RaidRollPayload payload) {
		roll = payload;
		startedAt = MayhemUi.now();
		lastStep = 0;
		revealed = false;
	}

	public static void reset() {
		roll = null;
	}

	/** 멈춘 뒤 보이는 보스 이름. 돌고 있거나 연출이 없으면 null */
	public static @Nullable String result() {
		return roll != null && revealed ? roll.boss() : null;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		if (roll == null) {
			return;
		}
		long spin = roll.spin() ? SPIN_MS : 0;
		long t = MayhemUi.now() - startedAt;
		long left = spin + SHOW_MS - t;
		if (left <= 0) {
			roll = null;
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.debugEntries.isOverlayVisible()) {
			return;
		}
		Font font = minecraft.font;
		int alpha = (int) (255 * Math.min(1F, left / (float) FADE_MS));
		if (alpha < 8) {
			return;
		}
		int cx = g.guiWidth() / 2;
		int cy = g.guiHeight() / 2 - 10;
		int top = cy - 54;
		int bottom = cy + 44;
		g.fill(0, top, g.guiWidth(), bottom, MayhemUi.withAlpha(0xFF000000, alpha * 2 / 3));
		g.fill(0, top, g.guiWidth(), top + 1, MayhemUi.withAlpha(MayhemUi.GOLD, alpha));
		g.fill(0, bottom - 1, g.guiWidth(), bottom, MayhemUi.withAlpha(MayhemUi.GOLD, alpha));
		scaled(g, font, Component.translatable("mayhem.raid.roll.title"), cx, top + 13, 1.5F, MayhemUi.withAlpha(MayhemUi.TEXT_DIM, alpha));
		if (t < spin) {
			float done = 1 - t / (float) spin;
			float at = TURNS * (1 - done * done * done);
			int step = Math.round(at);
			if (step != lastStep) {
				lastStep = step;
				MayhemSounds.startEffectTick(t / (float) spin);
			}
			g.enableScissor(0, top + 24, g.guiWidth(), bottom - 1);
			for (int i = step - 2; i <= step + 2; i++) {
				float offset = i - at;
				float near = Math.max(0, 1 - Math.abs(offset) / 2);
				entry(g, font, name(i), cx, cy + 8 + Math.round(offset * ROW), 1.2F + 0.8F * near, MayhemUi.withAlpha(MayhemUi.TEXT, Math.max(8, (int) (255 * near))),
						near > 0.4F);
			}
			g.disableScissor();
			return;
		}
		if (!revealed) {
			revealed = true;
			MayhemSounds.startEffectReveal();
		}
		float pop = Math.max(0.3F, MayhemUi.easeOutBack(Math.min(1F, (t - spin) / 350F)));
		entry(g, font, roll.boss(), cx, cy + 4, 2.6F * pop, MayhemUi.withAlpha(MayhemUi.GOLD, alpha), true);
		if (roll.boss().equals(minecraft.getUser().getName())) {
			g.centeredText(font, Component.translatable("mayhem.raid.roll.you"), cx, cy + 27, MayhemUi.withAlpha(MayhemUi.DANGER, alpha));
		}
	}

	/** i번째로 지나가는 이름. {@link #TURNS}번째가 보스 */
	private static String name(int i) {
		int boss = Math.max(0, roll.names().indexOf(roll.boss()));
		return roll.names().isEmpty() ? roll.boss() : roll.names().get(Math.floorMod(boss + i - TURNS, roll.names().size()));
	}

	/** 머리와 이름을 (cx, cy) 가운데에 */
	private static void entry(GuiGraphicsExtractor g, Font font, String name, int cx, int cy, float scale, int color, boolean face) {
		int size = FACE / 2;
		int width = font.width(name) + size + 4;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx, cy);
		pose.scale(scale, scale);
		if (face) {
			MayhemUi.face(g, name, -width / 2, -size / 2, size);
		}
		g.text(font, name, -width / 2 + size + 4, -4, color);
		pose.popMatrix();
	}

	private static void scaled(GuiGraphicsExtractor g, Font font, Component text, int cx, int cy, float scale, int color) {
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx, cy);
		pose.scale(scale, scale);
		g.centeredText(font, text, 0, -4, color);
		pose.popMatrix();
	}
}
