package com.mayhem.client.raid;

import com.mayhem.client.ui.MayhemUi;
import com.mayhem.network.RaidStatePayload;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;

/**
 * 보스마다 그림이 다른 보스바. 스프라이트 {@code boss/<보스>_*}: {@code frame_<단계>}(248×56, 체력 창 200×10은 투명),
 * {@code fill}(200×10), {@code mark}·{@code mark_broken}(15×22, 단계가 바뀌는 지점).
 */
final class BossBar {
	static final int WIDTH = 248;
	static final int HEIGHT = 56;
	/** 체력 창 */
	private static final int WINDOW_X = 24;
	private static final int WINDOW_Y = 24;
	private static final int WINDOW_W = 200;
	private static final int WINDOW_H = 10;
	private static final int MARK_W = 15;
	private static final int MARK_H = 22;
	private static final int SHAKE_TICKS = 14;

	/** 뒤늦게 따라 줄어드는 체력 비율(방금 깎인 양이 밝게 남는다) */
	private static float trail = 1;
	private static int stage;
	private static int shake;

	private BossBar() {
	}

	static void tick(RaidStatePayload.Boss boss) {
		float ratio = ratio(boss);
		trail = trail < ratio ? ratio : Math.max(ratio, trail - Math.max(0.002F, (trail - ratio) * 0.08F));
		if (boss.stage() > stage) {
			shake = SHAKE_TICKS;
		} else if (shake > 0) {
			shake--;
		}
		stage = boss.stage();
	}

	private static float ratio(RaidStatePayload.Boss boss) {
		return Math.clamp(boss.health() / Math.max(1F, boss.maxHealth()), 0F, 1F);
	}

	/** x·y = 틀의 왼쪽 위 */
	static void draw(GuiGraphicsExtractor g, Font font, RaidStatePayload.Boss boss, Identifier id, int x, int y) {
		if (shake > 0) {
			x += shake % 2 == 0 ? 1 : -1;
			y += shake % 4 < 2 ? 1 : 0;
		}
		int left = x + WINDOW_X;
		int top = y + WINDOW_Y;
		// 토벌자 탑뷰에서 기둥 위 수정이 뒤에 있으면 비쳐 보이게
		int alpha = HunterView.behind(x, y, WIDTH, HEIGHT) ? 0x50000000 : 0xFF000000;
		int white = alpha | 0xFFFFFF;
		g.fill(left, top, left + WINDOW_W, top + WINDOW_H, alpha | 0x14181A);
		int filled = Math.round(WINDOW_W * ratio(boss));
		g.fill(left + filled, top, left + Math.max(filled, Math.round(WINDOW_W * trail)), top + WINDOW_H, alpha | 0xE8FFE9);
		if (filled > 0) {
			g.blitSprite(GuiPipeline.TEXTURED, sprite(id, "fill"), WINDOW_W, WINDOW_H, 0, 0, left, top, filled, WINDOW_H, white);
		}
		g.blitSprite(GuiPipeline.TEXTURED, sprite(id, "frame_" + Math.clamp(boss.stage(), 0, boss.marks().size())), x, y, WIDTH, HEIGHT, white);
		for (int i = 0; i < boss.marks().size(); i++) {
			g.blitSprite(GuiPipeline.TEXTURED, sprite(id, boss.stage() > i ? "mark_broken" : "mark"),
					left + Math.round(WINDOW_W * boss.marks().get(i)) - MARK_W / 2, top - 6, MARK_W, MARK_H, white);
		}
		g.centeredText(font, Math.round(boss.health()) + " / " + Math.round(boss.maxHealth()), left + WINDOW_W / 2, top + 1, MayhemUi.TEXT);
		// 바위 갑옷 겹
		for (int i = 0; i < boss.armor(); i++) {
			int px = left + 3 + i * 8;
			g.fill(px, top + 2, px + 6, top + WINDOW_H - 2, 0xFFB9AE93);
			MayhemUi.bevel(g, px, top + 2, 6, WINDOW_H - 4, 0xFFE3DAC2, 0xFF6B6350);
		}
	}

	private static Identifier sprite(Identifier boss, String part) {
		return boss.withPath("boss/" + boss.getPath() + "_" + part);
	}
}
