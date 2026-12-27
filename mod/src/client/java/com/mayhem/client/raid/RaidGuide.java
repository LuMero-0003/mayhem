package com.mayhem.client.raid;

import com.mayhem.client.ui.MayhemUi;
import com.mayhem.network.RaidStatePayload;
import com.mayhem.raid.RaidPhase;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * 첫 플레이 안내. 보스: 봉인이 풀리면 이동 키 한 줄, 걸어 보면 사라진다(스킬은 H 설명창). 토벌대: 봉인 동안 짧은 네 줄(마지막은 탑뷰 전환), 준비를 마치면 사라진다.
 * 보스에 대한 정보는 알려 주지 않는다.
 */
public final class RaidGuide {
	private static final List<String> HUNTER = List.of("dodge", "supply", "stage", "view");
	/** 이만큼 걸으면 이동 안내를 치운다(tick) */
	private static final int LEARNED = 10;
	private static final int PAD = 6;
	private static final int LINE = 12;
	private static final int KEY = 13;
	/** 위쪽 보스바와 준비 인원 아래 */
	private static final int TOP = 58;
	/** 보스 스킬 칸 위 */
	private static final int BOTTOM = 60;

	private static int walked;

	private RaidGuide() {
	}

	/** 보스에게 이동 키를 알려 주는 중인지 */
	public static boolean showsMove(RaidStatePayload state) {
		return state.phase().fighting() && state.me().role() == RaidStatePayload.Role.BOSS && walked < LEARNED;
	}

	/** 토벌자에게 요령을 보여 주는 중인지 */
	public static boolean showsTips(RaidStatePayload state) {
		return state.phase() == RaidPhase.SEAL && state.me().role() == RaidStatePayload.Role.HUNTER && !state.me().ready();
	}

	static void tick(Minecraft minecraft, RaidStatePayload state) {
		if (!state.phase().fighting()) {
			walked = 0;
		} else if (showsMove(state) && !Cutscenes.busy() && minecraft.gui.screen() == null
				&& keys(minecraft.options).stream().anyMatch(KeyMapping::isDown)) {
			walked++;
		}
	}

	private static List<KeyMapping> keys(Options options) {
		return List.of(options.keyUp, options.keyLeft, options.keyDown, options.keyRight);
	}

	static void draw(GuiGraphicsExtractor g, Font font, RaidStatePayload state) {
		if (showsMove(state)) {
			move(g, font);
		} else if (showsTips(state)) {
			tips(g, font);
		}
	}

	/** [W][A][S][D] 눌러 이동할 수 있습니다 */
	private static void move(GuiGraphicsExtractor g, Font font) {
		Component text = Component.translatable("mayhem.raid.guide.move");
		List<Component> keys = keys(Minecraft.getInstance().options).stream().map(KeyMapping::getTranslatedKeyMessage).toList();
		int width = keys.stream().mapToInt(key -> keyWidth(font, key) + 2).sum() + 4 + font.width(text);
		int x = (g.guiWidth() - width) / 2;
		int y = g.guiHeight() - BOTTOM;
		MayhemUi.panel(g, x - PAD, y - 4, width + PAD * 2, KEY + 8, MayhemUi.PANEL_SOFT);
		for (Component key : keys) {
			int w = keyWidth(font, key);
			g.fill(x, y, x + w, y + KEY, 0xFF2A3038);
			MayhemUi.bevel(g, x, y, w, KEY, 0xC0FFFFFF, 0xC0000000);
			g.centeredText(font, key, x + w / 2 + 1, y + 3, MayhemUi.GOLD);
			x += w + 2;
		}
		g.text(font, text, x + 4, y + 3, MayhemUi.TEXT);
	}

	private static int keyWidth(Font font, Component key) {
		return Math.max(KEY, font.width(key) + 6);
	}

	private static void tips(GuiGraphicsExtractor g, Font font) {
		List<Component> lines = HUNTER.stream().map(line -> (Component) Component.translatable("mayhem.raid.guide." + line,
				Minecraft.getInstance().options.keyTogglePerspective.getTranslatedKeyMessage())).toList();
		int width = lines.stream().mapToInt(font::width).max().orElse(0) + PAD * 2 + 2;
		int x = g.guiWidth() - width - 6;
		MayhemUi.accentPanel(g, x, TOP, width, lines.size() * LINE + PAD * 2 - 3, MayhemUi.ACCENT);
		for (int i = 0; i < lines.size(); i++) {
			g.text(font, lines.get(i), x + PAD + 2, TOP + PAD + i * LINE, MayhemUi.TEXT);
		}
	}
}
