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

/** 보스전 화면(서버 계산값 표시): 모두에게 위쪽 전용 보스바·남은 시간, 보스에게는 아래쪽 스킬 칸. */
public final class RaidHud implements HudElement {
	/** 왼쪽 위 증강 패널이 차지하는 폭 */
	private static final int AUGMENT_PANEL = 130;
	private static final int SLOT = 26;
	private static final int SLOT_GAP = 10;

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
		// 전용 보스바가 바닐라 보스바 자리를 대신한다
		HudElementRegistry.replaceElement(VanillaHudElements.BOSS_BAR, vanilla -> graphics -> {
			if (!showsBar()) {
				vanilla.extractRenderState(graphics);
			}
		});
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
		RaidMusic.reset();
	}

	public static void tick(Minecraft minecraft) {
		age++;
		BossBar.tick(state.boss());
		RaidMusic.tick(minecraft, state);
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
		boolean debug = AugmentHud.hidden(minecraft);
		if (!debug) {
			top(graphics, font);
		}
		if (state.me().respawn() > 0) {
			respawn(graphics, font, state.me().respawn());
		}
		if (boss) {
			bossPanel(graphics, font);
			if (state.phase() == RaidPhase.SEAL && !debug) {
				describeSkills(graphics, font);
			}
		}
	}

	/** 위 가운데: 보스바(보스가 정해지면)와 남은 시간, 내 상태 */
	private static void top(GuiGraphicsExtractor g, Font font) {
		Component phase = Component.translatable("mayhem.raid.hud." + state.phase().getSerializedName());
		boolean urgent = state.phase() == RaidPhase.COLLAPSE;
		String time = state.seconds() > 0 ? time(state.seconds()) : "";
		RaidStatePayload.Boss boss = state.boss();
		if (!showsBar()) {
			int width = Math.max(120, font.width(phase) + font.width(time) + 20);
			int x = (g.guiWidth() - width) / 2;
			MayhemUi.panel(g, x - 6, 4, width + 12, 18, MayhemUi.PANEL_SOFT);
			g.text(font, phase, x, 9, MayhemUi.GOLD);
			g.text(font, time, x + width - font.width(time), 9, MayhemUi.TEXT);
			return;
		}
		Identifier id = boss.id().orElseThrow();
		// 좁은 화면에서는 왼쪽 위 증강 패널을 피해 오른쪽으로
		int x = Math.max((g.guiWidth() - BossBar.WIDTH) / 2, Math.min(AUGMENT_PANEL, g.guiWidth() - BossBar.WIDTH));
		int y = 2;
		BossBar.draw(g, font, boss, id, x, y);
		int center = x + BossBar.WIDTH / 2;
		g.centeredText(font, time.isEmpty() ? phase : Component.literal(time), center, y + 41, urgent ? MayhemUi.DANGER : MayhemUi.GOLD);
		Component name = bossName(id).copy().append(" (" + boss.player() + ")");
		int nameRight = x + 98;
		if (nameRight - font.width(name) < AUGMENT_PANEL) {
			name = bossName(id);
		}
		g.text(font, name, nameRight - font.width(name), y + 41, MayhemUi.TEXT);
		RaidStatePayload.Me me = state.me();
		boolean hunter = me.role() == RaidStatePayload.Role.HUNTER;
		int right = x + 151;
		if (state.phase() == RaidPhase.SEAL) {
			g.text(font, Component.translatable("mayhem.raid.hud.ready", state.ready(), state.hunters()), right, y + 41, MayhemUi.TEXT);
			if (hunter) {
				g.centeredText(font, Component.translatable(me.ready() ? "mayhem.raid.hud.ready_done" : "mayhem.raid.hud.ready_key",
						AugmentKeys.RAID_READY.getTranslatedKeyMessage()), center, y + 57, me.ready() ? MayhemUi.SUCCESS : MayhemUi.ACCENT);
			}
			return;
		}
		Component line = Component.translatable("mayhem.raid.hud.hunters", state.hunters());
		if (hunter) {
			line = line.copy().append(" · ").append(Component.translatable("mayhem.raid.hud.lives", me.lives()).withColor(0xFFFF8080));
		}
		g.text(font, line, right, y + 41, MayhemUi.TEXT);
	}

	/** 부활을 기다리는 동안 화면 가운데 위: 남은 시간 */
	private static void respawn(GuiGraphicsExtractor g, Font font, int seconds) {
		Component label = Component.translatable("mayhem.raid.hud.respawn");
		int width = Math.max(90, font.width(label) + 24);
		int x = (g.guiWidth() - width) / 2;
		int y = g.guiHeight() / 2 - 62;
		MayhemUi.accentPanel(g, x, y, width, 46, MayhemUi.DANGER);
		g.centeredText(font, label, g.guiWidth() / 2, y + 6, MayhemUi.TEXT);
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(g.guiWidth() / 2F, y + 19);
		pose.scale(2.5F, 2.5F);
		g.centeredText(font, String.valueOf(seconds), 0, 0, MayhemUi.GOLD);
		pose.popMatrix();
	}

	private static boolean showsBar() {
		return state.active() && state.boss().id().isPresent() && state.boss().maxHealth() > 0;
	}

	private static void bossPanel(GuiGraphicsExtractor g, Font font) {
		List<RaidStatePayload.Skill> skills = state.me().skills();
		int left = (g.guiWidth() - skills.size() * (SLOT + SLOT_GAP) + SLOT_GAP) / 2;
		for (int i = 0; i < skills.size(); i++) {
			slot(g, font, skills.get(i), i, left + i * (SLOT + SLOT_GAP), g.guiHeight() - SLOT - 8);
		}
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
		Component key = key(index);
		// 스페이스처럼 긴 이름은 칸에 맞춰 줄인다
		float scale = Math.min(1, (SLOT - 3F) / font.width(key));
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x + SLOT - 1 - font.width(key) * scale, y + SLOT - 1 - 8 * scale);
		pose.scale(scale, scale);
		g.text(font, key, 0, 0, MayhemUi.GOLD);
		pose.popMatrix();
	}

	private static Component key(int slot) {
		return (slot == TopView.jumpSlot() ? Minecraft.getInstance().options.keyJump : AugmentKeys.ACTIVE[slot]).getTranslatedKeyMessage();
	}

	/** 봉인 중: 고른 보스의 능력과 스킬 설명 */
	private static void describeSkills(GuiGraphicsExtractor g, Font font) {
		Identifier id = state.boss().id().orElse(null);
		if (id == null) {
			return;
		}
		int width = Math.min(230, g.guiWidth() * 2 / 5 - 8);
		int top = BossBar.HEIGHT + 8;
		List<FormattedCharSequence> passive = font.split(Component.translatable("boss." + id.getNamespace() + "." + id.getPath() + ".desc"), width - 12);
		List<List<FormattedCharSequence>> texts = state.me().skills().stream()
				.map(s -> font.split(Component.translatable("boss.skill." + s.id() + ".desc"), width - 34)).toList();
		int height = 10 + passive.size() * 9 + texts.stream().mapToInt(t -> 16 + t.size() * 9).sum();
		// 설명이 길면 화면 안에 다 들어가게 창을 통째로 줄인다
		float scale = Math.min(1, (g.guiHeight() - top - 4F) / height);
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(g.guiWidth() - 4 - width * scale, top);
		pose.scale(scale, scale);
		int x = 0;
		MayhemUi.accentPanel(g, x, 0, width, height, MayhemUi.GOLD);
		int row = 5;
		for (FormattedCharSequence line : passive) {
			g.text(font, line, x + 7, row, MayhemUi.TEXT);
			row += 9;
		}
		for (int i = 0; i < texts.size(); i++) {
			RaidStatePayload.Skill skill = state.me().skills().get(i);
			row += 5;
			MayhemUi.icon(g, skillIcon(skill.id()), x + 7, row, 16);
			g.text(font, Component.literal("[").append(key(i)).append("] ").append(skillName(skill.id())),
					x + 27, row, MayhemUi.GOLD);
			row += 11;
			for (FormattedCharSequence line : texts.get(i)) {
				g.text(font, line, x + 27, row, MayhemUi.TEXT_DIM);
				row += 9;
			}
		}
		pose.popMatrix();
	}
}
