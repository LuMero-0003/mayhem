package com.mayhem.client.raid;

import com.mayhem.Mayhem;
import com.mayhem.augment.AugmentIcons;
import com.mayhem.client.AugmentText;
import com.mayhem.client.ui.MayhemUi;
import com.mayhem.network.RaidJobsPayload;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** 보스 카드·직업 카드 그리기와 보스전 화면이 같이 쓰는 그림 도구. 원본은 design/raid_ui. */
public final class RaidCards {
	public static final int BOSS_W = 168;
	public static final int BOSS_H = 248;
	public static final int JOB_W = 136;
	public static final int JOB_H = 248;
	/** 기본템 칸 */
	private static final int KIT_X = 46;
	private static final int KIT_Y = 219;
	private static final int KIT_STEP = 20;
	/** 테두리 그림(152×264)은 카드보다 사방 8 크고, 모서리 28칸·변 두께 17칸·가운데 장식 44칸 */
	private static final int FRAME_W = 152;
	private static final int FRAME_H = 264;
	private static final int CORNER = 28;
	private static final int EDGE = 17;
	private static final int ORNAMENT = 44;
	private static final int BOX = 0xFF0C0F15;
	private static final Identifier GLOW = art("glow");
	private static final Map<String, Integer> COLORS = Map.ofEntries(
			Map.entry("knight", 0xFF7FB2E6), Map.entry("gladiator", 0xFFE8605E), Map.entry("assassin", 0xFFB48CFF),
			Map.entry("blood_knight", 0xFFE04458), Map.entry("brawler", 0xFFFF9A4A), Map.entry("destroyer", 0xFFD8A052),
			Map.entry("lancer", 0xFF4FD0C0), Map.entry("captain", 0xFF55A8F0), Map.entry("marksman", 0xFF86D65C),
			Map.entry("elementalist", 0xFFFF8A5C), Map.entry("chronomancer", 0xFF8F8CFF), Map.entry("priest", 0xFFFFDC78),
			Map.entry("summoner", 0xFF5DDC94), Map.entry("engineer", 0xFFE0935C));

	private RaidCards() {
	}

	public static Identifier art(String name) {
		return Mayhem.id("textures/gui/raid/" + name + ".png");
	}

	public static int color(Identifier job) {
		return COLORS.getOrDefault(job.getPath(), MayhemUi.TEXT_DIM);
	}

	public static Component jobName(Identifier job) {
		return Component.translatable("raid_job." + job.getNamespace() + "." + job.getPath());
	}

	private static Font font() {
		return Minecraft.getInstance().font;
	}

	/** 그림의 (u, v)부터 w×h를 그대로 */
	public static void part(GuiGraphicsExtractor g, Identifier id, int x, int y, int u, int v, int w, int h, int fullW, int fullH) {
		g.blit(GuiPipeline.TEXTURED, id, x, y, u, v, w, h, w, h, fullW, fullH);
	}

	/** 그림 전체를 w×h로 늘려 색을 입힌다 */
	public static void tinted(GuiGraphicsExtractor g, Identifier id, int x, int y, int w, int h, int fullW, int fullH, int color) {
		g.blit(GuiPipeline.TEXTURED, id, x, y, 0, 0, w, h, fullW, fullH, fullW, fullH, color);
	}

	public static void glow(GuiGraphicsExtractor g, int cx, int cy, int w, int h, int color) {
		tinted(g, GLOW, cx - w / 2, cy - h / 2, w, h, 128, 128, color);
	}

	/** align 0 왼쪽, 1 가운데, 2 오른쪽. 폭을 넘으면 넘지 않게 줄인다 */
	public static void text(GuiGraphicsExtractor g, Component text, float x, float y, int color, float scale, int align, int maxWidth) {
		int width = font().width(text);
		float s = width * scale > maxWidth ? maxWidth / (float) width : scale;
		g.pose().pushMatrix();
		// 줄여도 글자의 가운데 높이는 그대로
		g.pose().translate(x - width * s * align / 2, y + (scale - s) * 4);
		g.pose().scale(s, s);
		g.text(font(), text, 0, 0, color);
		g.pose().popMatrix();
	}

	public static void text(GuiGraphicsExtractor g, Component text, int x, int y, int color, int maxWidth) {
		text(g, text, x, y, color, 1, 0, maxWidth);
	}

	/** @return 글 아래의 y. 줄 수가 maxLines를 넘으면 남은 줄은 그리지 않는다 */
	public static int paragraph(GuiGraphicsExtractor g, Component text, int x, int y, int width, int lineHeight, int color, int maxLines) {
		List<FormattedCharSequence> lines = font().split(text, width);
		for (int i = 0; i < Math.min(lines.size(), maxLines); i++) {
			g.text(font(), lines.get(i), x, y, color);
			y += lineHeight;
		}
		return y;
	}

	/** 보스 카드. line = 이름 아래 한 줄(고른 사람의 이름 등) */
	public static void boss(GuiGraphicsExtractor g, Identifier id, Component line, int x, int y) {
		String key = "boss." + id.getNamespace() + "." + id.getPath();
		part(g, art("boss/" + id.getPath() + "_art"), x + 10, y + 18, 0, 0, 148, 132, 148, 132);
		part(g, art("boss/" + id.getPath() + "_frame"), x, y, 0, 0, BOSS_W, BOSS_H, BOSS_W, BOSS_H);
		text(g, RaidHud.bossName(id), x + BOSS_W / 2F, y + 157, MayhemUi.GOLD, 2, 1, 136);
		text(g, line, x + BOSS_W / 2F, y + 183, MayhemUi.TEXT, 1, 1, 140);
		paragraph(g, Component.translatable(key + ".card"), x + 14, y + 196, 140, 10, MayhemUi.TEXT_DIM, 3);
		Component weak = Component.translatable("mayhem.raid.card.weak");
		g.text(font(), weak, x + 14, y + 227, MayhemUi.GOLD);
		int left = font().width(weak) + 6;
		text(g, Component.translatable(key + ".weak"), x + 14 + left, y + 227, MayhemUi.TEXT, 140 - left);
	}

	/** 직업 테두리. 카드 크기가 원본(136×248)과 달라도 모서리와 장식은 그대로 두고 변만 잇는다 */
	public static void frame(GuiGraphicsExtractor g, Identifier job, int x, int y, int w, int h, boolean selected) {
		int color = color(job);
		if (selected) {
			glow(g, x + w / 2, y + h / 2, w * 5 / 2, h * 2, color);
		}
		g.fillGradient(x, y, x + w, y + h, 0xFF1C222D, BOX);
		g.fillGradient(x, y, x + w, y + h * 11 / 20, MayhemUi.withAlpha(color, 0x38), MayhemUi.withAlpha(color, 0));
		Identifier art = art("frame/" + job.getPath());
		int left = x - 8;
		int top = y - 8;
		int fullW = w + 16;
		int fullH = h + 16;
		if (fullW == FRAME_W && fullH == FRAME_H) {
			part(g, art, left, top, 0, 0, FRAME_W, FRAME_H, FRAME_W, FRAME_H);
			return;
		}
		for (int q = CORNER; q < fullW - CORNER; q += 8) {
			int length = Math.min(8, fullW - CORNER - q);
			int u = q + 4 < fullW / 2 ? CORNER : 100;
			part(g, art, left + q, top, u, 0, length, EDGE, FRAME_W, FRAME_H);
			part(g, art, left + q, top + fullH - EDGE, u, FRAME_H - EDGE, length, EDGE, FRAME_W, FRAME_H);
		}
		for (int q = CORNER; q < fullH - CORNER; q += 8) {
			int length = Math.min(8, fullH - CORNER - q);
			part(g, art, left, top + q, 0, CORNER, EDGE, length, FRAME_W, FRAME_H);
			part(g, art, left + fullW - EDGE, top + q, FRAME_W - EDGE, CORNER, EDGE, length, FRAME_W, FRAME_H);
		}
		for (int i = 0; i < 4; i++) {
			int dx = i % 2 == 0 ? 0 : 1;
			int dy = i / 2;
			part(g, art, left + dx * (fullW - CORNER), top + dy * (fullH - CORNER), dx * (FRAME_W - CORNER), dy * (FRAME_H - CORNER),
					CORNER, CORNER, FRAME_W, FRAME_H);
		}
		int middle = left + (fullW - ORNAMENT) / 2;
		part(g, art, middle, top, 54, 0, ORNAMENT, EDGE, FRAME_W, FRAME_H);
		part(g, art, middle, top + fullH - EDGE, 54, FRAME_H - EDGE, ORNAMENT, EDGE, FRAME_W, FRAME_H);
	}

	/** 작은 직업 문장(파티 HUD). 어두운 칸 + 아래에 직업 색 */
	public static void badge(GuiGraphicsExtractor g, Identifier job, int x, int y, int size) {
		g.fill(x, y, x + size, y + size, BOX);
		g.fill(x, y + size - 1, x + size, y + size, color(job));
		tinted(g, art("emblem/" + job.getPath()), x, y, size, size, size, size, 0xFFFFFFFF);
	}

	/** 28×28 칸 안의 직업 문장 */
	public static void emblem(GuiGraphicsExtractor g, Identifier job, int x, int y) {
		int color = color(job);
		g.fill(x, y, x + 28, y + 28, BOX);
		MayhemUi.bevel(g, x, y, 28, 28, color, color);
		part(g, art("emblem/" + job.getPath()), x + 2, y + 2, 0, 0, 24, 24, 24, 24);
	}

	/** 직업 그림(116×92)의 가운데 w×h */
	public static void picture(GuiGraphicsExtractor g, Identifier job, int x, int y, int w, int h) {
		g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF000000);
		part(g, art("job/" + job.getPath()), x, y, (116 - w) / 2, (92 - h) * 10 / 34, w, h, 116, 92);
	}

	public static void job(GuiGraphicsExtractor g, RaidJobsPayload.Card card, int x, int y, boolean selected) {
		Identifier id = card.id();
		int color = color(id);
		int inner = JOB_W - 20;
		frame(g, id, x, y, JOB_W, JOB_H, selected);
		picture(g, id, x + 10, y + 10, 116, 92);
		emblem(g, id, x + 54, y + 90);
		text(g, jobName(id), x + JOB_W / 2F, y + 122, MayhemUi.TEXT, 2, 1, inner);
		tags(g, card.tags(), x + JOB_W / 2F, y + 142, inner, color);
		g.fill(x + 10, y + 159, x + JOB_W - 10, y + 183, 0xD00A0C10);
		MayhemUi.bevel(g, x + 10, y + 159, inner, 24, 0x804DEBE6, 0x404DEBE6);
		card.icon().ifPresent(icon -> g.fakeItem(AugmentIcons.stack(icon), x + 13, y + 163));
		text(g, Component.translatable("mayhem.raid.job.augment"), x + 33, y + 162, MayhemUi.TEXT_MUTED, inner - 26);
		text(g, Component.translatable(AugmentText.key(card.augment())), x + 33, y + 172, 0xFF4DEBE6, inner - 26);
		g.text(font(), Component.translatable("mayhem.raid.job.effect"), x + 10, y + 189, MayhemUi.TEXT_MUTED);
		paragraph(g, Component.translatable("raid_job." + id.getNamespace() + "." + id.getPath() + ".effect"), x + 10, y + 199, inner, 10,
				MayhemUi.TEXT, 2);
		text(g, Component.translatable("mayhem.raid.job.kit"), x + 10, y + 223, MayhemUi.TEXT_MUTED, KIT_X - 12);
		for (int i = 0; i < card.kit().size(); i++) {
			int left = x + KIT_X + i * KIT_STEP;
			g.fill(left, y + KIT_Y, left + 18, y + KIT_Y + 18, 0xFF0A0C10);
			MayhemUi.bevel(g, left, y + KIT_Y, 18, 18, 0x80000000, 0x30FFFFFF);
			g.fakeItem(card.kit().get(i), left + 1, y + KIT_Y + 1);
			g.itemDecorations(font(), card.kit().get(i), left + 1, y + KIT_Y + 1);
		}
	}

	private static void tags(GuiGraphicsExtractor g, List<String> tags, float centre, int y, int maxWidth, int color) {
		List<Component> names = tags.stream().<Component>map(tag -> Component.translatable("synergy.mayhem." + tag)).toList();
		int width = names.stream().mapToInt(name -> font().width(name) + 9).sum() - 3;
		float scale = Math.min(1, maxWidth / (float) width);
		g.pose().pushMatrix();
		g.pose().translate(centre - width * scale / 2, y + (1 - scale) * 5);
		g.pose().scale(scale, scale);
		int x = 0;
		for (Component name : names) {
			int w = font().width(name) + 6;
			g.fill(x, 0, x + w, 11, MayhemUi.withAlpha(color, 0x40));
			g.fill(x, 10, x + w, 11, color);
			g.text(font(), name, x + 3, 1, color);
			x += w + 3;
		}
		g.pose().popMatrix();
	}

	/** 카드 안 (mx, my)에 있는 기본템. 없으면 빈 것 */
	public static ItemStack kitAt(RaidJobsPayload.Card card, float mx, float my) {
		int slot = (int) Math.floor((mx - KIT_X) / KIT_STEP);
		return my >= KIT_Y && my < KIT_Y + 18 && slot >= 0 && slot < card.kit().size() && mx - KIT_X - slot * KIT_STEP < 18
				? card.kit().get(slot) : ItemStack.EMPTY;
	}

	/** 카드 안 (mx, my)가 기본 증강 칸이면 그 증강 */
	public static Optional<Identifier> augmentAt(RaidJobsPayload.Card card, float mx, float my) {
		return mx >= 10 && mx < JOB_W - 10 && my >= 159 && my < 183 ? Optional.of(card.augment()) : Optional.empty();
	}
}
