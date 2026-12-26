package com.mayhem.client;

import com.mayhem.client.raid.RaidCards;
import com.mayhem.client.ui.MayhemUi;
import com.mayhem.network.PartyPayload;
import com.mayhem.network.PartyPayload.Member;
import com.mayhem.network.PartyPayload.Status;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** 팀원 체력(2026-12-26, 보스전 토벌대·배틀로얄 팀전): 왼쪽 증강 패널 아래. 인원별 모양은 {@link PartyLayout}. */
public final class PartyHud implements HudElement {
	private static final int X = 4;
	/** 증강 패널과 선택 안내 아래 */
	private static final int Y = 62;
	private static final int WIDTH = 118;
	/** 아래쪽 채팅 자리. 1080p 기본 배율(세로 270)에서 PartyLayout.MAX_HEIGHT가 딱 들어간다 */
	private static final int CHAT = 120;
	private static final float LOW = 0.3F;
	private static final int BAR_BACK = 0xC00A0C10;

	private static List<Member> members = List.of();

	public static void apply(PartyPayload payload) {
		members = List.copyOf(payload.members());
	}

	public static List<Member> members() {
		return members;
	}

	public static void reset() {
		members = List.of();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		Minecraft minecraft = Minecraft.getInstance();
		if (members.isEmpty() || minecraft.player == null || AugmentHud.hidden(minecraft)) {
			return;
		}
		Font font = minecraft.font;
		PartyLayout layout = PartyLayout.of(members, g.guiHeight() - CHAT - Y);
		PartyLayout.Style style = layout.style();
		int width = (WIDTH - (style.columns - 1) * 2) / style.columns;
		int cells = layout.shown().size() + (layout.hidden() > 0 ? 1 : 0);
		for (int i = 0; i < cells; i++) {
			int x = X + i % style.columns * (width + 2);
			int y = Y + i / style.columns * style.pitch;
			if (i == layout.shown().size()) {
				g.fill(x, y, x + width, y + 10, BAR_BACK);
				g.centeredText(font, "+" + layout.hidden(), x + width / 2, y + 1, MayhemUi.TEXT_DIM);
			} else if (style == PartyLayout.Style.FULL) {
				full(g, font, layout.shown().get(i), x, y);
			} else {
				cell(g, font, layout.shown().get(i), x, y, width, style == PartyLayout.Style.COMPACT);
			}
		}
	}

	/** 큰 줄: 머리, 직업(보스전), 이름, 목숨, 체력 막대와 숫자 */
	private static void full(GuiGraphicsExtractor g, Font font, Member m, int x, int y) {
		boolean gone = gone(m);
		MayhemUi.accentPanel(g, x, y, WIDTH, 21, gone ? MayhemUi.TEXT_MUTED : m.color());
		MayhemUi.face(g, m.name(), x + 4, y + 2, 16);
		if (gone) {
			g.fill(x + 4, y + 2, x + 20, y + 18, 0xA0000000);
		}
		int text = 24;
		if (m.job().isPresent()) {
			RaidCards.badge(g, m.job().get(), x + 22, y + 4, 12);
			text = 37;
		}
		int right = x + WIDTH - 4;
		if (!gone) {
			String lives = String.valueOf(m.lives());
			g.text(font, lives, right - font.width(lives), y + 2, MayhemUi.TEXT);
			MayhemUi.icon(g, MayhemUi.ICON_LIVES, right - font.width(lives) - 10, y + 2, 8);
		}
		g.text(font, fit(font, m.name(), WIDTH - text - (gone ? 4 : 24)), x + text, y + 2, gone ? MayhemUi.TEXT_MUTED : MayhemUi.TEXT);
		if (m.status() != Status.ALIVE) {
			g.text(font, label(m), x + text, y + 11, m.status() == Status.WAITING ? MayhemUi.GOLD : MayhemUi.TEXT_MUTED);
			return;
		}
		String health = String.valueOf((int) Math.ceil(m.health() + m.absorption()));
		int bar = WIDTH - text - 4 - 22;
		MayhemUi.bar(g, x + text, y + 12, bar, 6, m.fraction(), color(m));
		absorption(g, m, x + text, y + 12, bar);
		g.text(font, health, right - font.width(health), y + 11, m.fraction() <= LOW ? color(m) : MayhemUi.TEXT);
	}

	/** 작은 줄·칸: 머리(두 칸씩 놓을 때 직업이 있으면 직업)와 이름이 들어간 체력 막대 */
	private static void cell(GuiGraphicsExtractor g, Font font, Member m, int x, int y, int width, boolean lives) {
		boolean gone = gone(m);
		int left = x + 10;
		if (lives || m.job().isEmpty()) {
			MayhemUi.face(g, m.name(), x, y + 1, 8);
		}
		if (m.job().isPresent()) {
			RaidCards.badge(g, m.job().get(), lives ? left : x, y, 10);
			left += lives ? 11 : 1;
		}
		int right = x + width - (lives ? 9 : 0);
		g.fill(left, y, right, y + 10, BAR_BACK);
		if (m.status() == Status.ALIVE) {
			int filled = Math.round((right - left) * m.fraction());
			// 글자가 읽히도록 어둡게
			g.fill(left, y, left + filled, y + 10, MayhemUi.mix(color(m), 0xFF000000, 0.45F));
			absorption(g, m, left, y, right - left);
		} else if (gone) {
			g.fill(x, y + 1, x + 8, y + 9, 0xA0000000);
		}
		String wait = m.status() == Status.WAITING ? String.valueOf(m.respawn()) : "";
		g.text(font, fit(font, m.name(), right - left - 4 - (wait.isEmpty() ? 0 : font.width(wait) + 3)), left + 2, y + 1,
				m.status() == Status.ALIVE ? MayhemUi.TEXT : MayhemUi.TEXT_MUTED);
		g.text(font, wait, right - 2 - font.width(wait), y + 1, MayhemUi.GOLD);
		if (lives && !gone) {
			g.text(font, String.valueOf(m.lives()), right + 3, y + 1, 0xFFFF8080);
		}
	}

	private static void absorption(GuiGraphicsExtractor g, Member m, int x, int y, int width) {
		if (m.absorption() > 0) {
			g.fill(x, y, x + Math.round(width * Math.min(1F, m.absorption() / Math.max(1, m.maxHealth()))), y + 2, MayhemUi.GOLD);
		}
	}

	private static boolean gone(Member m) {
		return m.status() == Status.OUT || m.status() == Status.OFFLINE;
	}

	private static Component label(Member m) {
		return switch (m.status()) {
			case WAITING -> Component.translatable("mayhem.party.respawn", m.respawn());
			case OFFLINE -> Component.translatable("mayhem.party.offline");
			default -> Component.translatable("mayhem.party.out");
		};
	}

	/** 초록 → 노랑 → 빨강(30% 이하는 깜박임) */
	private static int color(Member m) {
		float fraction = m.fraction();
		return fraction > 0.6F ? MayhemUi.SUCCESS : fraction > LOW ? MayhemUi.GOLD
				: MayhemUi.mix(MayhemUi.DANGER, 0xFFFFFFFF, MayhemUi.pulse(700) * 0.5F);
	}

	private static String fit(Font font, String name, int width) {
		return font.width(name) <= width ? name : font.plainSubstrByWidth(name, width);
	}
}
