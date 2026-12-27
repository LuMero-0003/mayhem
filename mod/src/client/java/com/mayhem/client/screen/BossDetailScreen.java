package com.mayhem.client.screen;

import com.mayhem.client.AugmentKeys;
import com.mayhem.client.raid.Cutscenes;
import com.mayhem.client.raid.RaidCards;
import com.mayhem.client.raid.RaidHud;
import com.mayhem.client.ui.MayhemButton;
import com.mayhem.client.ui.MayhemUi;
import com.mayhem.network.BossDetailPayload;
import com.mayhem.network.RaidStatePayload;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;

/** 판이 끝날 때까지 보스에게만 보이는 자기 보스의 상세 설명. 숫자는 서버의 보스 정의에서, 글은 번역 파일에서 온다. */
public class BossDetailScreen extends RaidStageScreen {
	private static final int X = 14;
	private static final int Y = 14;
	private static final int W = 612;
	private static final int H = 332;
	private static final int ROW = 0xFF1B2029;
	/** 둘째 페이즈, 셋째 페이즈 */
	private static final int[] PHASES = {0xFF3FE08C, 0xFFFF8A4A};
	private static final int BRONZE = 0xFF8A8171;
	private static final int BRONZE_DARK = 0xFF3A352D;

	private Button party;

	public BossDetailScreen() {
		super(Component.translatable("mayhem.raid.detail.title"));
	}

	@Override
	protected void init() {
		super.init();
		party = button(partyText(), X + 10, Y + 306, 150, 18, MayhemButton.Style.NORMAL, b -> minecraft.gui.setScreen(new RaidJobScreen()));
		party.setVisible(!RaidHud.jobs().party().isEmpty());
		addRenderableWidget(party);
	}

	/** 토벌대가 고른 직업을 보러 가는 버튼: 고른 사람 수 */
	private static Component partyText() {
		var members = RaidHud.jobs().party();
		return Component.translatable("mayhem.raid.detail.party", members.stream().filter(member -> member.job().isPresent()).count(), members.size());
	}

	@Override
	public void tick() {
		if (!RaidHud.hasDetail() || Cutscenes.busy()) {
			onClose();
			return;
		}
		party.setVisible(!RaidHud.jobs().party().isEmpty());
		party.setMessage(partyText());
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		return ScreenToggle.closeOnKey(this, event, AugmentKeys.STATUS) || super.keyPressed(event);
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, float mx, float my) {
		BossDetailPayload detail = RaidHud.detail();
		Identifier id = detail.id().orElse(null);
		if (id == null) {
			return;
		}
		g.fill(X - 1, Y - 1, X + W + 1, Y + H + 1, 0xD0000000);
		g.fill(X, Y, X + W, Y + H, 0xF412151B);
		MayhemUi.bevel(g, X, Y, W, H, BRONZE, BRONZE_DARK);
		MayhemUi.bevel(g, X + 2, Y + 2, W - 4, H - 4, 0xFF5A5347, 0xFF241F19);
		String key = "boss." + id.getNamespace() + "." + id.getPath();
		summary(g, detail, id, key);
		skills(g, detail);
		damage(g, detail, key);
		RaidCards.text(g, Component.translatable("mayhem.raid.detail.close", AugmentKeys.STATUS.getTranslatedKeyMessage()), X + W - 10, Y + H - 14,
				MayhemUi.TEXT_MUTED, 1, 2, 150);
	}

	/** 왼쪽: 그림과 이름, 이번 판의 수치 */
	private void summary(GuiGraphicsExtractor g, BossDetailPayload detail, Identifier id, String key) {
		g.fill(X + 10, Y + 10, X + 160, Y + 144, 0xFF000000);
		RaidCards.part(g, RaidCards.art("boss/" + id.getPath() + "_art"), X + 11, Y + 11, 0, 0, 148, 132, 148, 132);
		MayhemUi.bevel(g, X + 10, Y + 10, 150, 134, BRONZE, BRONZE_DARK);
		RaidCards.text(g, RaidHud.bossName(id), X + 85, Y + 150, MayhemUi.GOLD, 2, 1, 148);
		RaidCards.text(g, Component.translatable("mayhem.raid.detail.private"), X + 85, Y + 170, MayhemUi.TEXT_MUTED, 1, 1, 148);
		RaidStatePayload state = RaidHud.state();
		int y = Y + 188;
		stat(g, Component.translatable("mayhem.raid.detail.health"), Component.literal(String.format("%,d", Math.round(detail.health()))), MayhemUi.TEXT, y);
		stat(g, Component.translatable("mayhem.raid.detail.hunters"), Component.translatable("mayhem.raid.detail.people", state.hunters()), MayhemUi.TEXT, y + 13);
		stat(g, Component.translatable("mayhem.raid.detail.cooldown"), Component.literal("-" + detail.cooldownCut() + "%"), MayhemUi.ACCENT, y + 26);
		stat(g, Component.translatable(key + ".trait"), Component.translatable(key + ".trait.limit"), MayhemUi.TEXT, y + 39);
		g.fill(X + 10, y + 54, X + 160, y + 55, 0x20FFFFFF);
		RaidCards.paragraph(g, Component.translatable("mayhem.raid.detail.scaling"), X + 12, y + 62, 146, 10, MayhemUi.TEXT_DIM, 5);
	}

	private static void stat(GuiGraphicsExtractor g, Component name, Component value, int color, int y) {
		RaidCards.text(g, name, X + 12, y, MayhemUi.TEXT_MUTED, 90);
		RaidCards.text(g, value, X + 158, y, color, 1, 2, 54);
	}

	/** 가운데: 기본 공격, 액티브, 점프 스킬. 초록·주황은 페이즈마다 더해지는 것 */
	private void skills(GuiGraphicsExtractor g, BossDetailPayload detail) {
		int x = X + 172;
		g.text(font, Component.translatable("mayhem.raid.detail.skills"), x, Y + 12, MayhemUi.GOLD);
		List<RaidStatePayload.Skill> actives = RaidHud.state().me().skills();
		// 액티브가 넷인 보스는 칸을 조금 줄인다
		float scale = Math.min(1, 5F / (actives.size() + 1));
		g.pose().pushMatrix();
		g.pose().translate(x, Y + 25);
		g.pose().scale(scale, scale);
		skill(g, detail, detail.basic(), minecraft.options.keyAttack.getTranslatedKeyMessage(), detail.basicTicks(), 0);
		for (int i = 0; i < actives.size(); i++) {
			skill(g, detail, actives.get(i).id(), RaidHud.key(i), i < detail.cooldowns().size() ? detail.cooldowns().get(i) : List.of(), (i + 1) * 59);
		}
		g.pose().popMatrix();
	}

	private void skill(GuiGraphicsExtractor g, BossDetailPayload detail, String id, Component key, List<Integer> ticks, int y) {
		int width = 238;
		g.fill(0, y, width, y + 55, ROW);
		MayhemUi.bevel(g, 0, y, width, 55, 0x20FFFFFF, 0x80000000);
		g.fill(5, y + 5, 39, y + 39, 0xFF0A0C10);
		MayhemUi.bevel(g, 5, y + 5, 34, 34, 0x903FE08C, 0x403FE08C);
		MayhemUi.icon(g, RaidHud.skillIcon(id), 6, y + 6, 32);
		Component name = RaidHud.skillName(id);
		int nameWidth = Math.min(90, font.width(name));
		RaidCards.text(g, name, 45, y + 6, MayhemUi.TEXT, 90);
		int keyWidth = Math.min(60, font.width(key));
		g.fill(51 + nameWidth, y + 4, 57 + nameWidth + keyWidth, y + 16, 0x30FFCC33);
		RaidCards.text(g, key, 54 + nameWidth, y + 6, MayhemUi.GOLD, 60);
		RaidCards.text(g, Component.translatable("mayhem.raid.detail.seconds", seconds(ticks)), width - 6, y + 6, MayhemUi.ACCENT, 1, 2, width - 71 - nameWidth - keyWidth);
		RaidCards.paragraph(g, Component.translatable("boss.skill." + id + ".desc"), 45, y + 18, width - 50, 10, MayhemUi.TEXT_DIM, 2);
		// 페이즈가 하나만 더 있으면 그 칸을 넓게 쓴다
		int phases = Math.min(PHASES.length, detail.phases().size());
		for (int i = 0; i < phases; i++) {
			upgrade(g, "boss.skill." + id + ".phase" + (i + 2), 45 + i * 95, y + 42, PHASES[i], phases == 1 ? 181 : 86);
		}
	}

	private static void upgrade(GuiGraphicsExtractor g, String key, int x, int y, int color, int width) {
		g.fill(x, y, x + 4, y + 8, color);
		RaidCards.text(g, Component.translatable(key), x + 7, y, color, width);
	}

	/** 페이즈마다 다르면 차례대로 */
	private static String seconds(List<Integer> ticks) {
		return ticks.stream().distinct().count() == 1 ? seconds(ticks.getFirst())
				: String.join(" / ", ticks.stream().map(each -> seconds((int) each)).toList());
	}

	private static String seconds(int ticks) {
		double seconds = ticks / 20.0;
		return seconds >= 10 || seconds == Math.round(seconds) ? String.valueOf(Math.round(seconds)) : String.format("%.1f", seconds);
	}

	/** 오른쪽: 받는 피해, 면역, 페이즈, 보스 고유의 것 */
	private void damage(GuiGraphicsExtractor g, BossDetailPayload detail, String key) {
		int x = X + 422;
		int width = 180;
		g.text(font, Component.translatable("mayhem.raid.detail.taken"), x, Y + 12, MayhemUi.GOLD);
		int y = Y + 25;
		List<Map.Entry<String, Float>> parts = detail.parts().entrySet().stream()
				.sorted(Map.Entry.<String, Float>comparingByValue(Comparator.reverseOrder()).thenComparing(Map.Entry.comparingByKey())).toList();
		for (int i = 0; i < parts.size(); i++) {
			taken(g, Component.translatable("boss.part." + parts.get(i).getKey()), parts.get(i).getValue(), x + i % 2 * 92, y + i / 2 * 17, 88);
		}
		y += (parts.size() + 1) / 2 * 17 + 3;
		if (detail.cold() != 1) {
			taken(g, Component.translatable("mayhem.raid.detail.cold"), detail.cold(), x, y, width);
			y += 17;
		}
		if (detail.water() != 1) {
			taken(g, Component.translatable("mayhem.raid.detail.water"), detail.water(), x, y, width);
			y += 17;
		}
		if (detail.projectiles() != 1) {
			MutableComponent weak = Component.empty();
			for (int i = 0; i < detail.weak().size(); i++) {
				weak.append(i == 0 ? "" : "·").append(Component.translatable("boss.part." + detail.weak().get(i) + ".short"));
			}
			taken(g, detail.weak().isEmpty() ? Component.translatable("mayhem.raid.detail.projectiles")
					: Component.translatable("mayhem.raid.detail.projectiles_except", weak), detail.projectiles(), x, y, width);
			y += 17;
		}
		Component immune = Component.translatable("mayhem.raid.detail.immune");
		g.text(font, immune, x + 5, y + 4, MayhemUi.TEXT_MUTED);
		int left = font.width(immune) + 9;
		RaidCards.text(g, Component.translatable(key + ".immune"), x + left, y + 4, MayhemUi.TEXT, width - left);
		y += 21;
		g.text(font, Component.translatable("mayhem.raid.detail.phases"), x, y, MayhemUi.GOLD);
		y += 12;
		for (int i = 0; i < Math.min(PHASES.length, detail.phases().size()); i++) {
			y = note(g, Component.translatable("mayhem.raid.detail.phase", Math.round(detail.phases().get(i) * 100)),
					Component.translatable(key + ".phase" + (i + 2)), x, y, width, PHASES[i]);
		}
		g.text(font, Component.translatable(key + ".trait"), x, y + 3, MayhemUi.GOLD);
		y = RaidCards.paragraph(g, Component.translatable(key + ".trait.desc"), x, y + 15, width, 10, MayhemUi.TEXT_DIM, 3) + 3;
		Component warning = Component.translatable(key + ".warning");
		int height = Math.min(3, font.split(warning, width - 14).size()) * 10 + 8;
		g.fill(x, y, x + width, y + height, 0x905A1F1F);
		g.fill(x, y, x + 2, y + height, MayhemUi.DANGER);
		RaidCards.paragraph(g, warning, x + 8, y + 5, width - 14, 10, 0xFFFF9C9C, 3);
	}

	private static void taken(GuiGraphicsExtractor g, Component name, float scale, int x, int y, int width) {
		g.fill(x, y, x + width, y + 15, ROW);
		RaidCards.text(g, name, x + 5, y + 4, MayhemUi.TEXT_DIM, width - 36);
		String value = scale == Math.round(scale) ? String.valueOf(Math.round(scale)) : String.format("%.1f", scale);
		RaidCards.text(g, Component.literal("x" + value), x + width - 5, y + 4,
				scale > 1 ? MayhemUi.DANGER : scale < 1 ? MayhemUi.SUCCESS : MayhemUi.TEXT, 1, 2, 30);
	}

	private int note(GuiGraphicsExtractor g, Component name, Component text, int x, int y, int width, int color) {
		int height = 17 + Math.min(2, font.split(text, width - 14).size()) * 10;
		g.fill(x, y, x + width, y + height, ROW);
		g.fill(x, y, x + 2, y + height, color);
		g.text(font, name, x + 8, y + 4, color);
		RaidCards.paragraph(g, text, x + 8, y + 15, width - 14, 10, MayhemUi.TEXT_DIM, 2);
		return y + height + 4;
	}
}
