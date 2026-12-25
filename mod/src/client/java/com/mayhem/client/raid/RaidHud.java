package com.mayhem.client.raid;

import com.mayhem.Mayhem;
import com.mayhem.client.AugmentHud;
import com.mayhem.client.AugmentKeys;
import com.mayhem.client.screen.BossPickScreen;
import com.mayhem.client.ui.MayhemUi;
import com.mayhem.network.RaidActionPayload;
import com.mayhem.network.RaidStatePayload;
import com.mayhem.raid.RaidPhase;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/** 보스전 화면(서버 계산값 표시): 모두에게 위쪽 보스 체력·남은 시간, 보스에게는 아래쪽 큰 체력바와 스킬 칸. */
public final class RaidHud implements HudElement {
	private static final int WIDTH = 240;
	/** 왼쪽 위 증강 패널이 차지하는 폭 */
	private static final int AUGMENT_PANEL = 130;
	private static final int SLOT = 26;
	private static final int SLOT_GAP = 10;
	/** 강화되는 체력 비율 */
	private static final float[] STAGES = {0.66F, 0.33F};

	private static RaidStatePayload state = RaidStatePayload.INACTIVE;
	/** 마지막 상태를 받은 뒤 지난 tick(쿨다운을 부드럽게 줄인다) */
	private static int age;

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(RaidStatePayload.TYPE, (payload, context) -> apply(payload));
		HudElementRegistry.addLast(Mayhem.id("boss_raid"), new RaidHud());
		// 보스는 바닐라 체력·허기·단축바 대신 전용 화면을 본다
		for (Identifier element : List.of(VanillaHudElements.HEALTH_BAR, VanillaHudElements.ARMOR_BAR, VanillaHudElements.FOOD_BAR,
				VanillaHudElements.AIR_BAR, VanillaHudElements.INFO_BAR, VanillaHudElements.INFO_BAR_FOREGROUND,
				VanillaHudElements.EXPERIENCE_LEVEL, VanillaHudElements.HOTBAR, VanillaHudElements.HELD_ITEM_TOOLTIP)) {
			HudElementRegistry.replaceElement(element, vanilla -> graphics -> {
				if (!TopView.boss()) {
					vanilla.extractRenderState(graphics);
				}
			});
		}
	}

	public static void apply(RaidStatePayload payload) {
		state = payload;
		age = 0;
	}

	public static RaidStatePayload state() {
		return state;
	}

	public static void reset() {
		apply(RaidStatePayload.INACTIVE);
	}

	public static void tick(Minecraft minecraft) {
		age++;
		if (!state.me().offered().isEmpty() && minecraft.gui.screen() == null) {
			minecraft.gui.setScreen(new BossPickScreen());
		}
	}

	/** 준비 완료 켜기/끄기 */
	public static void ready() {
		if (state.phase() == RaidPhase.SEAL && state.me().role() == RaidStatePayload.Role.HUNTER) {
			ClientPlayNetworking.send(RaidActionPayload.READY);
		}
	}

	public static Component bossName(Identifier id) {
		return Component.translatable("boss." + id.getNamespace() + "." + id.getPath());
	}

	public static Component skillName(String skill) {
		return Component.translatable("boss.skill." + skill);
	}

	public static Identifier skillIcon(String skill) {
		return Mayhem.id("icon/" + skill);
	}

	public static String time(int seconds) {
		return String.format("%d:%02d", seconds / 60, seconds % 60);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		Minecraft minecraft = Minecraft.getInstance();
		if (!state.active() || minecraft.player == null || AugmentHud.hiddenByScreen(minecraft)) {
			return;
		}
		Font font = minecraft.font;
		boolean boss = TopView.boss();
		top(graphics, font, !boss);
		if (boss) {
			bossPanel(graphics, font);
			if (state.phase() == RaidPhase.SEAL) {
				describeSkills(graphics, font);
			}
		}
	}

	/** 위 가운데: 단계와 남은 시간, 보스 체력, 내 상태 */
	private static void top(GuiGraphicsExtractor g, Font font, boolean health) {
		int width = Math.clamp(g.guiWidth() - 2 * AUGMENT_PANEL, 180, WIDTH);
		int x = (g.guiWidth() - width) / 2;
		boolean bar = health && state.boss().maxHealth() > 0;
		MayhemUi.panel(g, x - 6, 4, width + 12, bar ? 42 : 28, MayhemUi.PANEL_SOFT);
		Component phase = Component.translatable("mayhem.raid.hud." + state.phase().getSerializedName());
		boolean urgent = state.phase() == RaidPhase.COLLAPSE;
		g.text(font, phase, x, 9, urgent ? MayhemUi.DANGER : MayhemUi.GOLD);
		int left = x + font.width(phase);
		int right = x + width;
		if (state.seconds() > 0) {
			String time = time(state.seconds());
			right -= font.width(time);
			g.text(font, time, right, 9, urgent ? MayhemUi.DANGER : MayhemUi.TEXT);
		}
		if (state.boss().id().isPresent()) {
			g.centeredText(font, bossName(state.boss().id().get()).copy().append(" (" + state.boss().player() + ")"),
					(left + right) / 2, 9, MayhemUi.TEXT);
		}
		int y = 20;
		if (bar) {
			health(g, font, x, y, width, 11);
			y += 14;
		}
		Component line;
		RaidStatePayload.Me me = state.me();
		if (state.phase() == RaidPhase.SEAL) {
			line = Component.translatable("mayhem.raid.hud.ready", state.ready(), state.hunters());
			if (me.role() == RaidStatePayload.Role.HUNTER) {
				line = line.copy().append(" · ").append(Component.translatable(me.ready() ? "mayhem.raid.hud.ready_done"
						: "mayhem.raid.hud.ready_key", AugmentKeys.RAID_READY.getTranslatedKeyMessage())
						.withColor(me.ready() ? MayhemUi.SUCCESS : MayhemUi.ACCENT));
			}
		} else {
			line = Component.translatable("mayhem.raid.hud.hunters", state.hunters());
			if (me.role() == RaidStatePayload.Role.HUNTER) {
				line = line.copy().append(" · ").append(Component.translatable("mayhem.raid.hud.lives", me.lives()).withColor(0xFFFF8080));
			}
		}
		g.centeredText(font, line, x + width / 2, y, MayhemUi.TEXT_DIM);
	}

	/** 체력 숫자, 강화 눈금, 바위 갑옷 칸이 있는 막대 */
	private static void health(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h) {
		RaidStatePayload.Boss boss = state.boss();
		MayhemUi.bar(g, x, y, w, h, boss.health() / Math.max(1F, boss.maxHealth()), MayhemUi.DANGER);
		for (float stage : STAGES) {
			int at = x + Math.round(w * stage);
			g.fill(at, y, at + 1, y + h, MayhemUi.GOLD);
		}
		g.centeredText(font, Math.round(boss.health()) + " / " + Math.round(boss.maxHealth()), x + w / 2, y + (h - 7) / 2, MayhemUi.TEXT);
		for (int i = 0; i < boss.armor(); i++) {
			int px = x + 3 + i * 8;
			g.fill(px, y + 2, px + 6, y + h - 2, 0xFFB9AE93);
			MayhemUi.bevel(g, px, y + 2, 6, h - 4, 0xFFE3DAC2, 0xFF6B6350);
		}
	}

	private static void bossPanel(GuiGraphicsExtractor g, Font font) {
		// 체력바는 채팅에 가리지 않게 맨 아래
		int bar = g.guiHeight() - 20;
		List<RaidStatePayload.Skill> skills = state.me().skills();
		int left = (g.guiWidth() - skills.size() * (SLOT + SLOT_GAP) + SLOT_GAP) / 2;
		for (int i = 0; i < skills.size(); i++) {
			slot(g, font, skills.get(i), i, left + i * (SLOT + SLOT_GAP), bar - SLOT - 5);
		}
		health(g, font, (g.guiWidth() - WIDTH) / 2, bar, WIDTH, 15);
	}

	private static void slot(GuiGraphicsExtractor g, Font font, RaidStatePayload.Skill skill, int index, int x, int y) {
		int remaining = Math.max(0, skill.remaining() - age);
		int accent = remaining == 0 ? MayhemUi.ACCENT : MayhemUi.TEXT_MUTED;
		g.fill(x, y, x + SLOT, y + SLOT, 0xD0101418);
		MayhemUi.icon(g, skillIcon(skill.id()), x + 5, y + 5, 16);
		if (remaining > 0) {
			int cover = Math.round((SLOT - 2) * Math.clamp((float) remaining / Math.max(1, skill.cooldown()), 0F, 1F));
			g.fill(x + 1, y + SLOT - 1 - cover, x + SLOT - 1, y + SLOT - 1, 0xB0000000);
			g.centeredText(font, remaining >= 200 ? String.valueOf((remaining + 19) / 20) : String.format("%.1f", remaining / 20F),
					x + SLOT / 2, y + 9, MayhemUi.TEXT);
		}
		MayhemUi.bevel(g, x, y, SLOT, SLOT, MayhemUi.withAlpha(accent, 0xC0), 0xA0000000);
		Component key = AugmentKeys.ACTIVE[index].getTranslatedKeyMessage();
		g.text(font, key, x + SLOT - 1 - font.width(key), y + SLOT - 9, MayhemUi.GOLD);
	}

	/** 봉인 중: 고른 보스의 능력과 스킬 설명 */
	private static void describeSkills(GuiGraphicsExtractor g, Font font) {
		Identifier id = state.boss().id().orElse(null);
		if (id == null) {
			return;
		}
		int width = Math.min(230, g.guiWidth() * 2 / 5 - 8);
		int x = g.guiWidth() - width - 4;
		int y = 40;
		List<FormattedCharSequence> passive = font.split(Component.translatable("boss." + id.getNamespace() + "." + id.getPath() + ".desc"), width - 12);
		List<List<FormattedCharSequence>> texts = state.me().skills().stream()
				.map(s -> font.split(Component.translatable("boss.skill." + s.id() + ".desc"), width - 34)).toList();
		int height = 10 + passive.size() * 9 + texts.stream().mapToInt(t -> 16 + t.size() * 9).sum();
		MayhemUi.accentPanel(g, x, y, width, height, MayhemUi.GOLD);
		int row = y + 5;
		for (FormattedCharSequence line : passive) {
			g.text(font, line, x + 7, row, MayhemUi.TEXT);
			row += 9;
		}
		for (int i = 0; i < texts.size(); i++) {
			RaidStatePayload.Skill skill = state.me().skills().get(i);
			row += 5;
			MayhemUi.icon(g, skillIcon(skill.id()), x + 7, row, 16);
			g.text(font, Component.literal("[").append(AugmentKeys.ACTIVE[i].getTranslatedKeyMessage()).append("] ").append(skillName(skill.id())),
					x + 27, row, MayhemUi.GOLD);
			row += 11;
			for (FormattedCharSequence line : texts.get(i)) {
				g.text(font, line, x + 27, row, MayhemUi.TEXT_DIM);
				row += 9;
			}
		}
	}
}
