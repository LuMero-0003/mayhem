package com.mayhem.client.screen;

import com.mayhem.Mayhem;
import com.mayhem.client.AugmentText;
import com.mayhem.client.ui.MayhemButton;
import com.mayhem.client.ui.MayhemUi;
import com.mayhem.network.AugmentRosterPayload;
import com.mayhem.network.GameResultPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;

/**
 * 게임 종료 결과 화면(서버 GameResultPayload 표시 전용, 순서도 서버가 정한다: 배틀로얄은 순위).
 * 플레이어마다 윗줄(머리·이름·수치·증강) + 아랫줄(켜진 시너지) + 구분선. 2026-12-20 개편:
 * 우승자 머리 위 왕관, 배틀로얄 열 = 처치(어시스트)·입힌 피해·받은 피해(줄인 피해)·사망·Lv·증강(개수),
 * 증강 칸에 마우스를 올리면 전체 증강 목록 창, 입힌 피해에 마우스를 올리면 출처별 피해 로그 창.
 */
public class GameResultScreen extends Screen {
	private static final Identifier CROWN = Mayhem.id("icon/crown");
	private static final int TOP = 58;
	private static final int MAIN = 22;
	private static final int LINE = 10;
	private static final int GAP = 6;
	private static final int CELL = 9;
	private static final int SYNERGY = 0xFF8FD18F;
	private final GameResultPayload result;
	/** H 창 [기록]에서 연 경우 닫으면 돌아갈 화면(2026-12-20) */
	private final @org.jspecify.annotations.Nullable Screen parent;
	private int scroll;
	private int contentHeight;

	/** 보스전이면 보스전 전용 결과 화면 */
	public static GameResultScreen of(GameResultPayload result, @org.jspecify.annotations.Nullable Screen parent) {
		return result.boss().isPresent() ? new RaidResultScreen(result, parent) : new GameResultScreen(result, parent);
	}

	public GameResultScreen(GameResultPayload result) {
		this(result, null);
	}

	public GameResultScreen(GameResultPayload result, @org.jspecify.annotations.Nullable Screen parent) {
		super(Component.translatable("mayhem.result.title"));
		this.result = result;
		this.parent = parent;
	}

	@Override
	public void onClose() {
		if (parent != null) {
			minecraft.gui.setScreen(parent);
		} else {
			super.onClose();
		}
	}

	@Override
	protected void init() {
		addRenderableWidget(MayhemButton.builder(Component.translatable("gui.done"), b -> onClose())
				.bounds(width / 2 - 50, height - 26, 100, 20).style(MayhemButton.Style.PRIMARY).build());
	}

	public GameResultPayload result() {
		return result;
	}

	private int tableLeft() {
		return Math.max(6, width / 2 - 260);
	}

	private int listTop() {
		return TOP + 10;
	}

	private int listBottom() {
		return height - 34;
	}

	/** 열 x 위치: 이름 | 처치 | (입힌 피해 | 받은 피해) | 사망 | Lv | 증강 */
	private record Columns(int kills, int dealt, int taken, int deaths, int level, int augments, int right) {
	}

	private Columns columns(int left, int right) {
		int kills = left + 118;
		if (result.battleRoyale()) {
			int dealt = kills + 58;
			int taken = dealt + 58;
			int deaths = taken + 72;
			int level = deaths + 42;
			return new Columns(kills, dealt, taken, deaths, level, level + 30, right);
		}
		int deaths = kills + 46;
		int level = deaths + 40;
		return new Columns(kills, -1, -1, deaths, level, level + 30, right);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		int left = tableLeft();
		int tableWidth = width - left * 2;
		MayhemUi.panel(graphics, left - 4, 24, tableWidth + 8, height - 24 - 32, MayhemUi.PANEL);
		graphics.centeredText(font, title, width / 2, 8, MayhemUi.GOLD);
		graphics.centeredText(font, result.headline(), width / 2, 30, MayhemUi.TEXT);
		long minutes = result.durationTicks() / 1200;
		long seconds = result.durationTicks() / 20 % 60;
		graphics.centeredText(font, Component.translatable("mayhem.result.duration",
				Component.translatable(result.battleRoyale() ? "mayhem.result.mode.br" : "mayhem.result.mode.survival"),
				String.format("%d:%02d", minutes, seconds)), width / 2, 42, MayhemUi.TEXT_DIM);

		Columns col = columns(left, left + tableWidth);
		int header = TOP - 2;
		graphics.text(font, Component.translatable("mayhem.result.col.mob_kills"), col.kills(), header, MayhemUi.TEXT_MUTED);
		if (result.battleRoyale()) {
			graphics.text(font, Component.translatable("mayhem.result.col.dealt"), col.dealt(), header, MayhemUi.TEXT_MUTED);
			graphics.text(font, Component.translatable("mayhem.result.col.taken"), col.taken(), header, MayhemUi.TEXT_MUTED);
		}
		graphics.text(font, Component.translatable("mayhem.result.col.deaths"), col.deaths(), header, MayhemUi.TEXT_MUTED);
		graphics.text(font, Component.translatable("mayhem.result.col.level"), col.level(), header, MayhemUi.TEXT_MUTED);
		graphics.text(font, Component.translatable("mayhem.result.col.augments"), col.augments(), header, MayhemUi.TEXT_MUTED);

		int top = listTop();
		int bottom = listBottom();
		scroll = Math.max(0, Math.min(scroll, Math.max(0, contentHeight - (bottom - top))));
		int mx = graphics.mouseX();
		int my = graphics.mouseY();
		boolean mouseInList = my >= top && my < bottom;
		GameResultPayload.Entry popup = null;
		GameResultPayload.Entry dealtPopup = null;
		Component tooltip = null;
		graphics.enableScissor(left - 4, top - 2, left + tableWidth + 4, bottom);
		int y = top - scroll + 6;
		int start = y;
		for (int i = 0; i < result.players().size(); i++) {
			GameResultPayload.Entry entry = result.players().get(i);
			List<List<Component>> synergyLines = synergyLines(entry, col.right() - left - 20);
			int blockHeight = MAIN + synergyLines.size() * LINE;
			if (entry.winner()) {
				graphics.fill(left - 2, y - 4, left + tableWidth + 2, y + blockHeight, 0x30FFCC33);
			}
			// 머리 + 우승자 왕관
			MayhemUi.face(graphics, entry.name(), left + 2, y + 4, 16);
			if (entry.winner()) {
				MayhemUi.icon(graphics, CROWN, left + 4, y - 5, 12);
			}
			int textY = y + 8;
			int nameColor = entry.winner() ? MayhemUi.GOLD : MayhemUi.TEXT;
			graphics.text(font, font.plainSubstrByWidth(entry.name(), col.kills() - left - 28), left + 22, textY, nameColor);
			GameResultPayload.Entry.Combat combat = entry.combat();
			if (result.battleRoyale()) {
				graphics.text(font, withNote(Integer.toString(entry.playerKills()),
						Component.translatable("mayhem.result.assists", combat.assists())), col.kills(), textY, MayhemUi.TEXT);
				String dealt = number(combat.damageDealt());
				graphics.text(font, Component.literal(dealt), col.dealt(), textY, MayhemUi.TEXT);
				if (mouseInList && !combat.dealtLog().isEmpty() && mx >= col.dealt() - 2 && mx < col.dealt() + font.width(dealt) + 2
						&& my >= textY - 1 && my < textY + 9) {
					dealtPopup = entry;
				}
				MutableComponent reduced = Component.literal("-" + number(combat.damageReduced()));
				String taken = number(combat.damageTaken());
				graphics.text(font, withNote(taken, reduced), col.taken(), textY, MayhemUi.TEXT);
				int noteX = col.taken() + font.width(taken + " ");
				if (mouseInList && mx >= noteX && mx < noteX + font.width("(" + reduced.getString() + ")") && my >= textY - 1 && my < textY + 9) {
					tooltip = Component.translatable("mayhem.result.reduced");
				}
			} else {
				graphics.text(font, Integer.toString(entry.mobKills()), col.kills(), textY, MayhemUi.TEXT);
			}
			graphics.text(font, Integer.toString(entry.deaths()), col.deaths(), textY, MayhemUi.TEXT);
			graphics.text(font, entry.level() < 0 ? "-" : Integer.toString(entry.level()), col.level(), textY, MayhemUi.TEXT);
			int augmentsWidth = drawAugments(graphics, entry, col.augments(), textY, col.right() - col.augments());
			if (mouseInList && !entry.owned().isEmpty() && mx >= col.augments() && mx < col.augments() + augmentsWidth
					&& my >= textY - 1 && my < textY + CELL) {
				popup = entry;
			}
			// 아랫줄: 켜진 시너지
			int sy = y + MAIN;
			for (List<Component> line : synergyLines) {
				int x = left + 22;
				for (Component part : line) {
					graphics.text(font, part, x, sy, SYNERGY);
					x += font.width(part);
				}
				sy += LINE;
			}
			y += blockHeight + GAP;
			if (i < result.players().size() - 1) {
				graphics.fill(left, y - GAP / 2 - 1, left + tableWidth, y - GAP / 2, 0x40FFFFFF);
			}
			y += 4;
		}
		graphics.disableScissor();
		contentHeight = y - start + 6;
		super.extractRenderState(graphics);
		if (popup != null) {
			drawAugmentPopup(graphics, popup, mx, my);
		} else if (dealtPopup != null) {
			drawDealtPopup(graphics, dealtPopup, mx, my);
		} else if (tooltip != null) {
			graphics.setTooltipForNextFrame(font, tooltip, mx, my);
		}
	}

	/** 버튼만 */
	final void drawWidgets(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
	}

	/** 수치 뒤에 회색 괄호 내용 */
	private static MutableComponent withNote(String value, Component note) {
		return Component.literal(value + " ").append(Component.empty().append("(").append(note).append(")")
				.withColor(MayhemUi.TEXT_MUTED));
	}

	private static String number(float value) {
		return Integer.toString(Math.round(value));
	}

	/**
	 * 켜진 시너지 "이름(개수)": 전용 시너지 → 보유 수가 많은 순, 폭에 맞춰 여러 줄로 접는다.
	 * 이름은 시너지 색(전용 연보라·불이익 빨강), 괄호는 회색.
	 */
	private List<List<Component>> synergyLines(GameResultPayload.Entry entry, int maxWidth) {
		List<AugmentRosterPayload.Synergy> synergies = entry.synergies().stream()
				.sorted(Comparator.comparingInt((AugmentRosterPayload.Synergy s) -> AugmentText.synergyRank(s.synergy().getPath()))
						.thenComparing(Comparator.comparingInt(AugmentRosterPayload.Synergy::count).reversed()))
				.toList();
		List<List<Component>> lines = new ArrayList<>();
		List<Component> line = new ArrayList<>();
		int width = 0;
		for (int i = 0; i < synergies.size(); i++) {
			AugmentRosterPayload.Synergy synergy = synergies.get(i);
			Identifier id = synergy.synergy();
			String path = id.getPath();
			int color = AugmentText.synergyColor(path, SYNERGY);
			MutableComponent part = Component.translatable("synergy." + id.getNamespace() + "." + path).withColor(color)
					.append(Component.literal("(" + synergy.count() + ")").withColor(MayhemUi.TEXT_MUTED));
			if (i < synergies.size() - 1) {
				part.append(Component.literal(", ").withColor(MayhemUi.TEXT_MUTED));
			}
			int w = font.width(part);
			if (!line.isEmpty() && width + w > maxWidth) {
				lines.add(line);
				line = new ArrayList<>();
				width = 0;
			}
			line.add(part);
			width += w;
		}
		if (!line.isEmpty()) {
			lines.add(line);
		}
		return lines;
	}

	/** 보유 증강을 등급 색 칸으로 나열하고 뒤에 "(n개)". 넘치는 칸은 생략(목록 창에서 모두 보임). @return 그린 폭 */
	private int drawAugments(GuiGraphicsExtractor graphics, GameResultPayload.Entry entry, int x, int y, int maxWidth) {
		if (entry.owned().isEmpty()) {
			graphics.text(font, "-", x, y, MayhemUi.TEXT_MUTED);
			return 0;
		}
		int total = entry.owned().stream().mapToInt(AugmentRosterPayload.Owned::stacks).sum();
		Component count = Component.translatable("mayhem.result.augment_count", total);
		int countWidth = font.width(count) + 3;
		int fit = Math.max(1, (maxWidth - countWidth) / CELL);
		int shown = Math.min(fit, entry.owned().size());
		for (int i = 0; i < shown; i++) {
			int cx = x + i * CELL;
			graphics.fill(cx, y, cx + CELL - 2, y + CELL - 2, AugmentScreen.tierColor(entry.owned().get(i).tier()));
		}
		int countX = x + shown * CELL + 1;
		graphics.text(font, count, countX, y, MayhemUi.TEXT_MUTED);
		return countX + countWidth - x;
	}

	/** 증강 칸에 마우스를 올리는 동안만 보이는 전체 증강 목록(등급 색 칸 + 이름, 길면 여러 열). */
	void drawAugmentPopup(GuiGraphicsExtractor graphics, GameResultPayload.Entry entry, int mx, int my) {
		List<Component> names = new ArrayList<>();
		for (AugmentRosterPayload.Owned owned : entry.owned()) {
			Identifier id = owned.augment();
			MutableComponent text = Component.translatable("augment." + id.getNamespace() + "." + id.getPath());
			if (owned.stacks() > 1) {
				text.append(Component.literal(" x" + owned.stacks()).withColor(MayhemUi.TEXT_MUTED));
			}
			names.add(text);
		}
		int rowsPerColumn = Math.max(1, Math.min(names.size(), (height - 40) / LINE));
		int columns = (names.size() + rowsPerColumn - 1) / rowsPerColumn;
		rowsPerColumn = (names.size() + columns - 1) / columns;
		int columnWidth = names.stream().mapToInt(font::width).max().orElse(0) + CELL + 10;
		Component title = Component.literal(entry.name() + " · ")
				.append(Component.translatable("mayhem.result.augment_count", entry.owned().stream()
						.mapToInt(AugmentRosterPayload.Owned::stacks).sum()));
		int w = Math.max(columns * columnWidth, font.width(title)) + 10;
		int h = rowsPerColumn * LINE + 22;
		int x = Math.min(mx + 10, width - w - 4);
		int y = Math.max(4, Math.min(my + 10, height - h - 4));
		if (mx + 10 > width - w - 4) {
			x = Math.max(4, mx - w - 10);
		}
		graphics.nextStratum();
		MayhemUi.panel(graphics, x, y, w, h, 0xF0101418);
		graphics.text(font, title, x + 5, y + 5, MayhemUi.GOLD);
		for (int i = 0; i < names.size(); i++) {
			int cx = x + 5 + (i / rowsPerColumn) * columnWidth;
			int cy = y + 18 + (i % rowsPerColumn) * LINE;
			graphics.fill(cx, cy, cx + CELL - 2, cy + CELL - 2, AugmentScreen.tierColor(entry.owned().get(i).tier()));
			graphics.text(font, names.get(i), cx + CELL + 1, cy, MayhemUi.TEXT);
		}
	}

	private static final int LOG_ROW = 12;

	/** 피해 로그 한 줄: 출처(아이콘·이름)·피해량 */
	private record LogLine(com.mayhem.client.DamageIcons.Source source, float amount) {
		Component name() {
			return source.name();
		}
	}

	/**
	 * 입힌 피해 로그(2026-12-20): 분류별 합계 4줄(무기 / 증강과 디버프 / 팔로워 / 기타) + 구분선 + 출처별 줄(많은 순).
	 * 키 형식은 서버 GameResults.logKey.
	 */
	void drawDealtPopup(GuiGraphicsExtractor graphics, GameResultPayload.Entry entry, int mx, int my) {
		float[] totals = new float[4];
		List<LogLine> lines = new ArrayList<>();
		entry.combat().dealtLog().forEach((key, amount) -> {
			int bar = key.indexOf('|');
			String kind = bar < 0 ? "o" : key.substring(0, bar);
			String id = bar < 0 ? key : key.substring(bar + 1);
			totals[switch (kind) {
				case "w" -> 0;
				case "a", "a?", "b", "s", "e" -> 1;
				case "p", "pe" -> 2;
				default -> 3;
			}] += amount;
			lines.add(logLine(entry, kind, id, amount));
		});
		lines.sort(Comparator.comparingDouble(LogLine::amount).reversed());
		String[] keys = {"weapon", "augment", "pet", "other"};
		List<Component> header = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			header.add(Component.translatable("mayhem.result.log." + keys[i])
					.append(Component.literal(" - " + decimal(totals[i])).withColor(MayhemUi.TEXT)));
		}
		Component title = Component.literal(entry.name() + " · ").append(Component.translatable("mayhem.result.col.dealt"));
		int w = font.width(title);
		for (Component line : header) {
			w = Math.max(w, font.width(line));
		}
		for (LogLine line : lines) {
			w = Math.max(w, 14 + font.width(line.name()) + font.width(" - " + decimal(line.amount())));
		}
		w += 10;
		int h = 18 + header.size() * LINE + 6 + lines.size() * LOG_ROW + 4;
		int x = mx + 10;
		if (x + w > width - 4) {
			x = Math.max(4, mx - w - 10);
		}
		int y = Math.max(4, Math.min(my + 10, height - h - 4));
		graphics.nextStratum();
		MayhemUi.panel(graphics, x, y, w, h, 0xF0101418);
		graphics.text(font, title, x + 5, y + 5, MayhemUi.GOLD);
		int cy = y + 18;
		for (Component line : header) {
			graphics.text(font, line, x + 5, cy, MayhemUi.TEXT_DIM);
			cy += LINE;
		}
		graphics.fill(x + 5, cy + 1, x + w - 5, cy + 2, 0x40FFFFFF);
		cy += 6;
		for (LogLine line : lines) {
			com.mayhem.client.DamageIcons.draw(graphics, line.source(), x + 5, cy, 10);
			graphics.text(font, line.name(), x + 19, cy + 1, MayhemUi.TEXT);
			graphics.text(font, " - " + decimal(line.amount()), x + 19 + font.width(line.name()), cy + 1, MayhemUi.TEXT_DIM);
			cy += LOG_ROW;
		}
	}

	private static String decimal(float value) {
		return String.format(java.util.Locale.ROOT, "%.1f", value);
	}

	private static LogLine logLine(GameResultPayload.Entry entry, String kind, String id, float amount) {
		if (kind.equals("s")) {
			// 시너지: 그 시너지의 보유 증강 중 따로 피해 줄이 없는 것의 아이콘(증강 줄과 겹치지 않게)
			return new LogLine(com.mayhem.client.DamageIcons.resolve(kind + "|" + id, rid -> entry.owned().stream()
					.filter(o -> o.tags().contains(rid.getPath()) && o.icon().isPresent())
					.sorted(Comparator.comparing((AugmentRosterPayload.Owned o) -> entry.combat().dealtLog().containsKey("a|" + o.augment())))
					.findFirst().flatMap(AugmentRosterPayload.Owned::icon)), amount);
		}
		return new LogLine(com.mayhem.client.DamageIcons.resolve(kind + "|" + id, rid -> entry.owned().stream()
				.filter(o -> o.augment().equals(rid)).findFirst().flatMap(AugmentRosterPayload.Owned::icon)), amount);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
		scroll = Math.max(0, scroll + (scrollY > 0 ? -20 : 20));
		return true;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
