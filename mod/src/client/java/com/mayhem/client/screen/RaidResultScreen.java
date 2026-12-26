package com.mayhem.client.screen;

import com.mayhem.augment.AugmentIcons;
import com.mayhem.client.raid.RaidCards;
import com.mayhem.client.raid.RaidHud;
import com.mayhem.client.raid.RaidStage;
import com.mayhem.client.ui.MayhemButton;
import com.mayhem.client.ui.MayhemUi;
import com.mayhem.network.AugmentRosterPayload;
import com.mayhem.network.GameResultPayload;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/** 보스전 결과: 위에는 보스 플레이어의 큰 그림과 기록, 아래에는 토벌대(보스에게 준 피해 순). */
public class RaidResultScreen extends GameResultScreen {
	private static final int LEFT = 20;
	private static final int WIDTH = 600;
	private static final int BANNER = 14;
	private static final int BANNER_H = 92;
	private static final int TABLE = 116;
	private static final int TABLE_H = 208;
	private static final int LIST = TABLE + 20;
	private static final int ROW = 37;
	private static final int VISIBLE = 5;
	/** 열의 x */
	private static final int NAME = 92;
	private static final int DEALT = 214;
	private static final int TAKEN = 314;
	private static final int SUPPORT = 380;
	private static final int DEATHS = 474;
	private static final int AUGMENTS = 512;
	private static final int ICONS = 5;
	private static final int BAR = 84;
	private static final int BOSS_WIN = 0xFF3FE08C;

	private final GameResultPayload.Boss boss;
	private final Optional<GameResultPayload.Entry> bossEntry;
	private final List<GameResultPayload.Entry> hunters;
	private final boolean bossWon;
	private RaidStage stage = RaidStage.fit(RaidStage.WIDTH, RaidStage.HEIGHT);
	private int first;

	public RaidResultScreen(GameResultPayload result, @Nullable Screen parent) {
		super(result, parent);
		boss = result.boss().orElseThrow();
		bossEntry = result.players().stream().filter(entry -> entry.name().equals(boss.name())).findFirst();
		hunters = result.players().stream().filter(entry -> !entry.name().equals(boss.name()))
				.sorted(Comparator.comparing((GameResultPayload.Entry entry) -> -entry.combat().damageDealt())).toList();
		bossWon = bossEntry.map(GameResultPayload.Entry::winner).orElse(false);
	}

	@Override
	protected void init() {
		stage = RaidStage.fit(width, height);
		addRenderableWidget(MayhemButton.builder(Component.translatable("gui.done"), b -> onClose())
				.bounds(stage.x(260), stage.y(332), stage.size(120), stage.size(18)).style(MayhemButton.Style.PRIMARY).build());
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
		extractBlurredBackground(g);
		g.fill(0, 0, width, height, RaidStageScreen.BACKDROP);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
		first = Math.clamp(first + (scrollY > 0 ? -1 : 1), 0, Math.max(0, hunters.size() - VISIBLE));
		return true;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		float mx = stage.mouseX(g.mouseX());
		float my = stage.mouseY(g.mouseY());
		stage.draw(g, () -> {
			banner(g);
			table(g);
		});
		drawWidgets(g);
		if (inside(mx, my, LEFT + 88, BANNER + 67, 72, 20) && bossEntry.filter(entry -> !entry.combat().dealtLog().isEmpty()).isPresent()) {
			drawDealtPopup(g, bossEntry.get(), g.mouseX(), g.mouseY());
			return;
		}
		int row = (int) Math.floor((my - LIST) / ROW);
		if (row < 0 || row >= VISIBLE || first + row >= hunters.size()) {
			return;
		}
		GameResultPayload.Entry entry = hunters.get(first + row);
		int y = LIST + row * ROW;
		if (inside(mx, my, DEALT, y + 5, BAR, 20) && !entry.combat().dealtLog().isEmpty()) {
			drawDealtPopup(g, entry, g.mouseX(), g.mouseY());
		} else if (inside(mx, my, AUGMENTS, y + 6, LEFT + WIDTH - AUGMENTS, 20) && !entry.owned().isEmpty()) {
			drawAugmentPopup(g, entry, g.mouseX(), g.mouseY());
		} else if (inside(mx, my, TAKEN, y + 17, 60, 10)) {
			g.setTooltipForNextFrame(font, Component.translatable("mayhem.result.reduced"), g.mouseX(), g.mouseY());
		}
	}

	private static boolean inside(float mx, float my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	private static Component number(float value) {
		return Component.literal(String.format("%,d", Math.round(value)));
	}

	private void banner(GuiGraphicsExtractor g) {
		int color = bossWon ? BOSS_WIN : MayhemUi.GOLD;
		int x = LEFT;
		int y = BANNER;
		g.fill(x - 2, y - 2, x + WIDTH + 2, y + BANNER_H + 2, bossWon ? 0xFF1F5A3C : 0xFF6B531C);
		boss.id().ifPresent(id -> RaidCards.part(g, RaidCards.art("boss/" + id.getPath() + (bossWon ? "_banner_win" : "_banner_lose")), x, y,
				0, 0, WIDTH, BANNER_H, WIDTH, BANNER_H));
		RaidCards.tinted(g, RaidCards.art("shade"), x, y, 330, BANNER_H, 128, 4, 0xF0080A0E);
		MayhemUi.bevel(g, x - 2, y - 2, WIDTH + 4, BANNER_H + 4, color, MayhemUi.withAlpha(color, 0x60));
		RaidCards.text(g, Component.translatable(bossWon ? "mayhem.result.raid.boss_wins" : "mayhem.result.raid.hunters_win"), x + 12, y + 10, color, 3, 0, 300);
		MayhemUi.face(g, boss.name(), x + 12, y + 42, 20);
		RaidCards.text(g, Component.literal(boss.name()), x + 38, y + 43, MayhemUi.TEXT, 100);
		boss.id().ifPresent(id -> RaidCards.text(g, RaidHud.bossName(id), x + 38, y + 54, bossWon ? BOSS_WIN : MayhemUi.TEXT_MUTED, 100));
		long seconds = result().durationTicks() / 20;
		RaidCards.text(g, Component.translatable(bossWon ? "mayhem.result.raid.boss_line" : "mayhem.result.raid.hunters_line", seconds / 60, seconds % 60),
				x + 146, y + 48, MayhemUi.TEXT_DIM, 180);
		Component health = Component.literal(boss.health() <= 0 ? "0" : Math.max(1, Math.round(boss.health() * 100)) + "%");
		record(g, 0, "mayhem.result.raid.health", health, color);
		record(g, 1, "mayhem.result.col.dealt", bossEntry.map(entry -> number(entry.combat().damageDealt())).orElse(Component.literal("-")), color);
		record(g, 2, "mayhem.result.col.mob_kills", bossEntry.map(entry -> number(entry.playerKills())).orElse(Component.literal("-")), color);
		record(g, 3, "mayhem.result.raid.phase", number(boss.stage() + 1), color);
	}

	private static void record(GuiGraphicsExtractor g, int index, String name, Component value, int color) {
		int x = LEFT + 12 + index * 76;
		int y = BANNER + 67;
		g.fill(x, y, x + 72, y + 20, 0xA0000000);
		g.fill(x, y, x + 1, y + 20, color);
		RaidCards.text(g, Component.translatable(name), x + 5, y + 2, MayhemUi.TEXT_MUTED, 64);
		RaidCards.text(g, value, x + 5, y + 11, MayhemUi.TEXT, 64);
	}

	private void table(GuiGraphicsExtractor g) {
		MayhemUi.panel(g, LEFT, TABLE, WIDTH, TABLE_H, 0xE812161E);
		column(g, "mayhem.result.raid.hunter", 28, 180);
		column(g, "mayhem.result.col.dealt", DEALT, 90);
		column(g, "mayhem.result.col.taken", TAKEN, 60);
		column(g, "mayhem.result.raid.support", SUPPORT, 88);
		column(g, "mayhem.result.col.deaths", DEATHS, 34);
		column(g, "mayhem.result.col.augments", AUGMENTS, 100);
		float most = Math.max(1, hunters.stream().map(entry -> entry.combat().damageDealt()).findFirst().orElse(1F));
		for (int i = 0; i < Math.min(VISIBLE, hunters.size() - first); i++) {
			row(g, hunters.get(first + i), LIST + i * ROW, first + i == 0, most);
		}
		if (hunters.size() > VISIBLE) {
			int track = VISIBLE * ROW - 4;
			int bar = track * VISIBLE / hunters.size();
			int y = LIST + (track - bar) * first / (hunters.size() - VISIBLE);
			g.fill(617, LIST, 619, LIST + track, 0xFF0A0C10);
			g.fill(617, y, 619, y + bar, MayhemUi.TEXT_MUTED);
		}
	}

	private static void column(GuiGraphicsExtractor g, String key, int x, int width) {
		RaidCards.text(g, Component.translatable(key), x, TABLE + 6, MayhemUi.TEXT_MUTED, width);
	}

	private void row(GuiGraphicsExtractor g, GameResultPayload.Entry entry, int y, boolean best, float most) {
		Identifier job = entry.job().orElse(null);
		int color = job == null ? MayhemUi.TEXT_DIM : RaidCards.color(job);
		GameResultPayload.Entry.Combat combat = entry.combat();
		g.fill(24, y, 616, y + 33, best && !bossWon ? 0x904A3C14 : 0xB01B2029);
		g.fill(24, y, 26, y + 33, color);
		MayhemUi.face(g, entry.name(), 32, y + 6, 20);
		if (job != null) {
			RaidCards.emblem(g, job, 57, y + 3);
			RaidCards.text(g, RaidCards.jobName(job), NAME, y + 18, color, DEALT - NAME - 6);
		}
		Component tag = Component.translatable("mayhem.result.raid.best");
		boolean tagged = best && combat.damageDealt() > 0;
		int tagWidth = tagged ? Math.min(46, font.width(tag)) : 0;
		int nameWidth = DEALT - NAME - 6 - (tagged ? tagWidth + 10 : 0);
		Component name = Component.literal(entry.name());
		RaidCards.text(g, name, NAME, y + 7, bossWon ? MayhemUi.TEXT : MayhemUi.GOLD, nameWidth);
		if (tagged) {
			int x = NAME + Math.min(nameWidth, font.width(name)) + 4;
			g.fill(x, y + 5, x + tagWidth + 6, y + 16, 0x30FFCC33);
			RaidCards.text(g, tag, x + 3, y + 7, MayhemUi.GOLD, tagWidth);
		}
		g.text(font, number(combat.damageDealt()), DEALT, y + 7, MayhemUi.TEXT);
		g.fill(DEALT, y + 20, DEALT + BAR, y + 24, 0xFF0A0C10);
		g.fill(DEALT, y + 20, DEALT + Math.round(BAR * Math.min(1, combat.damageDealt() / most)), y + 24, color);
		g.text(font, number(combat.damageTaken()), TAKEN, y + 7, MayhemUi.TEXT);
		RaidCards.text(g, Component.literal("(-" + number(combat.damageReduced()).getString() + ")"), TAKEN, y + 18, MayhemUi.TEXT_MUTED, 60);
		g.text(font, number(combat.support()), SUPPORT, y + 12, combat.support() >= 1 ? MayhemUi.SUCCESS : MayhemUi.TEXT_MUTED);
		g.text(font, String.valueOf(entry.deaths()), DEATHS, y + 12, entry.deaths() > 1 ? MayhemUi.DANGER : MayhemUi.TEXT);
		// 등급이 높은 것부터
		List<AugmentRosterPayload.Owned> owned = entry.owned().stream().sorted(Comparator.comparing(AugmentRosterPayload.Owned::tier).reversed()).toList();
		for (int i = 0; i < Math.min(ICONS, owned.size()); i++) {
			int x = AUGMENTS + i * 17;
			owned.get(i).icon().ifPresent(icon -> g.fakeItem(AugmentIcons.stack(icon), x, y + 8));
		}
		if (owned.size() > ICONS) {
			RaidCards.text(g, Component.literal("+" + (owned.size() - ICONS)), 614, y + 12, MayhemUi.TEXT_MUTED, 1, 2, 16);
		}
	}
}
