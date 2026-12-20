package com.mayhem.client;

import com.mayhem.client.ui.MayhemUi;
import com.mayhem.network.KillFeedPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * 배틀로얄 킬로그(2026-12-20, S2C {@code mayhem:kill_feed}): 오른쪽 위에 [처치자 머리·이름] [처치 방법 아이콘] [피처치자 머리 + 가위표·이름].
 * 처치자: 본인 과실(낙사·몬스터 등)은 본인, 명령어(/kill)는 명령 블록, 알 수 없으면 검은 칸에 흰 물음표. 방법을 모르면 물음표.
 * 애니메이션: 오른쪽에서 튕기며 들어옴(흰 번쩍임) → 방법 아이콘이 튀어나옴 → 가위표가 그어지며 피처치자 머리가 흔들림 →
 * 연속 처치면 "×N" 배지가 튐 → {@link #LIFE_MS} 뒤 오른쪽으로 빠져나감. 새 줄이 오면 기존 줄이 부드럽게 아래로 밀린다.
 * 내가 처치하면 금색, 내가 죽으면 빨간색 테두리. 미니맵이 오른쪽 위면 그 아래에 그린다.
 */
public final class KillFeedHud implements HudElement {
	private static final int MAX = 6;
	private static final int ROW = 20;
	private static final int GAP = 3;
	private static final int HEAD = 12;
	private static final int ICON = 16;
	private static final long ENTER_MS = 300;
	private static final long LIFE_MS = 6000;
	private static final long LIFE_SELF_MS = 8000;
	private static final long EXIT_MS = 350;
	private static final long STREAK_MS = 10000;

	private static final class Entry {
		final KillFeedPayload payload;
		final long start;
		final int streak;
		final DamageIcons.Source method;
		long life;
		float y = -ROW;
		boolean placed;

		Entry(KillFeedPayload payload, long start, int streak, DamageIcons.Source method, long life) {
			this.payload = payload;
			this.start = start;
			this.streak = streak;
			this.method = method;
			this.life = life;
		}
	}

	private record Streak(int count, long last) {
	}

	private static final List<Entry> ENTRIES = new ArrayList<>();
	private static final Map<String, Streak> STREAKS = new HashMap<>();
	private static long lastFrame;

	public static void add(KillFeedPayload payload) {
		long now = MayhemUi.now();
		int streak = 1;
		if (payload.killerType() == KillFeedPayload.PLAYER && !payload.killer().isEmpty()) {
			Streak old = STREAKS.get(payload.killer());
			streak = old != null && now - old.last() <= STREAK_MS ? old.count() + 1 : 1;
			STREAKS.put(payload.killer(), new Streak(streak, now));
		}
		String self = self();
		boolean mine = payload.killer().equals(self) || payload.victim().equals(self);
		DamageIcons.Source method = DamageIcons.resolve(payload.method(), id -> payload.icon());
		ENTRIES.add(0, new Entry(payload, now, streak, method, mine ? LIFE_SELF_MS : LIFE_MS));
		// 넘치는 오래된 줄은 바로 빠져나가게
		for (int i = MAX; i < ENTRIES.size(); i++) {
			Entry old = ENTRIES.get(i);
			old.life = Math.min(old.life, now - old.start);
		}
	}

	public static void reset() {
		ENTRIES.clear();
		STREAKS.clear();
	}

	/** 지금 떠 있는 줄 수(테스트용) */
	public static int size() {
		return ENTRIES.size();
	}

	private static String self() {
		var player = Minecraft.getInstance().player;
		return player == null ? "" : player.getPlainTextName();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		long now = MayhemUi.now();
		float dt = lastFrame == 0 ? 0 : Math.min(0.1F, (now - lastFrame) / 1000F);
		lastFrame = now;
		ENTRIES.removeIf(e -> now - e.start > e.life + EXIT_MS);
		if (ENTRIES.isEmpty()) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		Font font = minecraft.font;
		int right = graphics.guiWidth() - 6;
		int top = ClientSettings.get().minimapTopRight ? 6 + MinimapHud.SIZE + 18 : 6;
		String self = self();
		for (int i = 0; i < ENTRIES.size(); i++) {
			Entry entry = ENTRIES.get(i);
			float target = top + i * (ROW + GAP);
			if (!entry.placed) {
				entry.y = target;
				entry.placed = true;
			} else {
				entry.y += (target - entry.y) * Math.min(1F, dt * 14);
			}
			draw(graphics, font, entry, right, Math.round(entry.y), now - entry.start, self);
		}
	}

	private static void draw(GuiGraphicsExtractor g, Font font, Entry entry, int right, int y, long t, String self) {
		KillFeedPayload p = entry.payload;
		boolean hasKiller = true;
		boolean myKill = p.killerType() == KillFeedPayload.PLAYER && p.killer().equals(self);
		boolean myDeath = p.victim().equals(self);
		Component victimName = Component.literal(p.victim());
		Component killerName = switch (p.killerType()) {
			case KillFeedPayload.COMMAND -> Component.translatable("mayhem.killfeed.command");
			case KillFeedPayload.UNKNOWN -> Component.empty();
			default -> Component.literal(p.killer());
		};
		Component out = p.out() ? Component.translatable("mayhem.killfeed.out") : null;
		String streakText = entry.streak > 1 ? "x" + entry.streak : null;
		int w = 6 + (hasKiller ? HEAD + 3 + font.width(killerName) + 6 : 0) + ICON + 6 + HEAD + 3 + font.width(victimName)
				+ (out != null ? 4 + font.width(out) : 0) + (streakText != null ? 4 + font.width(streakText) + 4 : 0) + 6;

		// 들어옴(튕김) / 빠져나감
		float enter = MayhemUi.easeOutBack(t / (float) ENTER_MS);
		float offset = (1 - enter) * (w + 24);
		if (t > entry.life) {
			float x = Math.clamp((t - entry.life) / (float) EXIT_MS, 0F, 1F);
			offset += x * x * (w + 24);
		}
		float alpha = Math.clamp(t / 150F, 0F, 1F);
		int x0 = Math.round(right - w + offset);

		int accent = myKill ? MayhemUi.GOLD : myDeath ? MayhemUi.DANGER : colorOf(hasKiller ? p.killerColor() : p.victimColor(), 0xFF8A93A3);
		int background = myKill ? 0xE02A2410 : myDeath ? 0xE02A1014 : 0xD0141820;
		g.fill(x0, y, x0 + w, y + ROW, MayhemUi.fade(background, alpha));
		// 테두리: 내 일이면 금/빨강 맥동
		int edge = myKill || myDeath ? MayhemUi.mix(accent, 0xFFFFFFFF, MayhemUi.pulse(900) * 0.35F) : 0x50FFFFFF;
		outline(g, x0, y, w, ROW, MayhemUi.fade(edge, alpha * (myKill || myDeath ? 1F : 0.6F)));
		// 왼쪽 강조 막대: 가운데에서 위아래로 자람
		int bar = Math.round(ROW / 2F * MayhemUi.easeOut(t / 200F));
		g.fill(x0, y + ROW / 2 - bar, x0 + 2, y + ROW / 2 + bar, MayhemUi.fade(accent, alpha));

		int cx = x0 + 6;
		int cy = y + (ROW - HEAD) / 2;
		if (hasKiller) {
			// 처치자: 머리가 살짝 커졌다 돌아옴
			float killerScale = 1 + 0.25F * bump(t, 60, 260);
			switch (p.killerType()) {
				case KillFeedPayload.COMMAND -> drawItemHead(g, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COMMAND_BLOCK), cx, cy, killerScale);
				case KillFeedPayload.UNKNOWN -> drawUnknown(g, font, cx, cy);
				default -> drawHead(g, p.killer(), cx, cy, killerScale);
			}
			cx += HEAD + 3;
			if (p.killerType() == KillFeedPayload.UNKNOWN) {
				cx -= 3;
			}
			g.text(font, killerName, cx, y + 6, MayhemUi.fade(colorOf(p.killerColor(), MayhemUi.TEXT), alpha));
			cx += font.width(killerName) + 6;
		}
		// 처치 방법 아이콘: 튀어나옴
		float pop = t >= 380 ? 1F : MayhemUi.easeOutBack((t - 120) / 260F);
		if (pop > 0) {
			var pose = g.pose();
			pose.pushMatrix();
			// 원래 크기(16px, 효과 아이콘은 18px)로 그려 선명하게. 튀어나오는 동안만 확대·축소
			pose.translate(cx + ICON / 2, y + ROW / 2);
			if (pop != 1F) {
				pose.scale(pop, pop);
			}
			if (p.method().equals("w|minecraft:air")) {
				// 맨손
				g.centeredText(font, "\u00BB", 0, -4, MayhemUi.fade(MayhemUi.TEXT_DIM, alpha));
			} else if (entry.method.sprite() == null && entry.method.icon().isEmpty()) {
				// 알 수 없는 방법
				g.centeredText(font, "?", 0, -4, MayhemUi.fade(MayhemUi.TEXT, alpha));
			} else {
				int size = entry.method.sprite() != null ? 18 : 16;
				DamageIcons.draw(g, entry.method, -size / 2, -size / 2, size);
			}
			pose.popMatrix();
		}
		cx += ICON + 6;
		// 피처치자: 가위표가 그어지는 순간 흔들림
		float shake = t > 260 && t < 560 ? (float) Math.sin(t / 18.0) * 1.5F * (1 - (t - 260) / 300F) : 0;
		int hx = Math.round(cx + shake);
		drawHead(g, p.victim(), hx, cy, 1);
		float cross = Math.clamp((t - 260) / 200F, 0F, 1F);
		if (cross > 0) {
			g.fill(hx, cy, hx + HEAD, cy + HEAD, MayhemUi.withAlpha(0xFF0000, Math.round(90 * cross)));
			drawCross(g, hx, cy, cross);
		}
		cx += HEAD + 3;
		int victimColor = p.out() ? 0xFFB0B0B0 : colorOf(p.victimColor(), MayhemUi.TEXT);
		g.text(font, victimName, cx, y + 6, MayhemUi.fade(victimColor, alpha));
		cx += font.width(victimName);
		if (out != null) {
			cx += 4;
			g.text(font, out, cx, y + 6, MayhemUi.fade(MayhemUi.DANGER, alpha * Math.clamp((t - 420) / 200F, 0F, 1F)));
			cx += font.width(out);
		}
		if (streakText != null) {
			cx += 4;
			float s = MayhemUi.easeOutBack((t - 380) / 280F);
			if (s > 0) {
				var pose = g.pose();
				pose.pushMatrix();
				int bw = font.width(streakText) + 4;
				pose.translate(cx + bw / 2F, y + ROW / 2F);
				float beat = 1 + 0.08F * MayhemUi.pulse(500);
				pose.scale(s * beat, s * beat);
				g.fill(-bw / 2 - 1, -7, bw / 2 + 1, 7, 0xFF000000);
				g.fill(-bw / 2, -6, bw / 2, 6, 0xFFFFCC33);
				g.text(font, streakText, -font.width(streakText) / 2 + 1, -3, 0xFF2A1A00, false);
				pose.popMatrix();
			}
		}
		// 들어올 때 흰 번쩍임
		if (t < 220) {
			g.fill(x0, y, x0 + w, y + ROW, MayhemUi.withAlpha(0xFFFFFF, Math.round(150 * (1 - t / 220F))));
		}
	}


	/** 처치자 머리 자리에 아이템(명령 블록) */
	private static void drawItemHead(GuiGraphicsExtractor g, net.minecraft.world.item.ItemStack stack, int x, int y, float scale) {
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x + HEAD / 2F, y + HEAD / 2F);
		pose.scale(scale * HEAD / 16F, scale * HEAD / 16F);
		g.fakeItem(stack, -8, -8);
		pose.popMatrix();
	}

	/** 처치자 불명: 머리 크기 검은 칸 + 흰 물음표 */
	private static void drawUnknown(GuiGraphicsExtractor g, Font font, int x, int y) {
		g.fill(x - 1, y - 1, x + HEAD + 1, y + HEAD + 1, 0xFF505050);
		g.fill(x, y, x + HEAD, y + HEAD, 0xFF000000);
		g.centeredText(font, "?", x + HEAD / 2 + 1, y + 1, 0xFFFFFFFF);
	}

	/** 0 → 1 → 0 한 번 튀는 곡선(start~end ms) */
	private static float bump(long t, long start, long end) {
		if (t < start || t > end) {
			return 0;
		}
		return (float) Math.sin(Math.PI * (t - start) / (end - start));
	}

	private static void drawHead(GuiGraphicsExtractor g, String name, int x, int y, float scale) {
		g.fill(x - 1, y - 1, x + HEAD + 1, y + HEAD + 1, 0xFF000000);
		if (scale == 1) {
			MayhemUi.face(g, name, x, y, HEAD);
			return;
		}
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x + HEAD / 2F, y + HEAD / 2F);
		pose.scale(scale, scale);
		MayhemUi.face(g, name, -HEAD / 2, -HEAD / 2, HEAD);
		pose.popMatrix();
	}

	/** 머리 위 빨간 가위표: progress(0~1)만큼 두 획이 그어진다(첫 획 → 둘째 획) */
	private static void drawCross(GuiGraphicsExtractor g, int x, int y, float progress) {
		int first = Math.round(Math.min(1F, progress * 2) * HEAD);
		int second = Math.round(Math.clamp(progress * 2 - 1, 0F, 1F) * HEAD);
		for (int pass = 0; pass < 2; pass++) {
			int color = pass == 0 ? 0xFF000000 : 0xFFFF2A2A;
			int pad = pass == 0 ? 1 : 0;
			for (int i = 0; i < first; i++) {
				g.fill(x + i - pad, y + i - pad, x + i + 2 + pad, y + i + 2 + pad, color);
			}
			for (int i = 0; i < second; i++) {
				g.fill(x + HEAD - 2 - i - pad, y + i - pad, x + HEAD - i + pad, y + i + 2 + pad, color);
			}
		}
	}

	private static void outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		g.fill(x, y, x + w, y + 1, color);
		g.fill(x, y + h - 1, x + w, y + h, color);
		g.fill(x + w - 1, y, x + w, y + h, color);
	}

	private static int colorOf(int teamColor, int fallback) {
		return teamColor == 0xFFFFFF || teamColor == 0 ? fallback : 0xFF000000 | teamColor;
	}
}
