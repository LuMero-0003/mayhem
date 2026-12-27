package com.mayhem.client.raid;

import com.mayhem.Mayhem;
import com.mayhem.client.AugmentHud;
import com.mayhem.client.AugmentKeys;
import com.mayhem.client.screen.BossDetailScreen;
import com.mayhem.client.screen.BossPickScreen;
import com.mayhem.client.screen.RaidJobScreen;
import com.mayhem.client.ui.MayhemUi;
import com.mayhem.network.BossDetailPayload;
import com.mayhem.network.RaidActionPayload;
import com.mayhem.network.RaidJobsPayload;
import com.mayhem.network.RaidStatePayload;
import com.mayhem.raid.RaidPhase;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** 보스전 화면(서버 계산값 표시): 모두에게 위쪽 전용 보스바·남은 시간, 보스에게는 아래쪽 스킬 칸. */
public final class RaidHud implements HudElement {
	/** 왼쪽 위 증강 패널이 차지하는 폭 */
	private static final int AUGMENT_PANEL = 130;
	private static final int SLOT = 26;
	private static final int SLOT_GAP = 10;

	private static RaidStatePayload state = RaidStatePayload.INACTIVE;
	private static RaidJobsPayload jobs = RaidJobsPayload.NONE;
	private static BossDetailPayload detail = BossDetailPayload.NONE;
	/** 이번 판에서 설명창을 이미 띄웠는지(그 뒤에는 H로) */
	private static boolean explained;
	/** 마지막 상태를 받은 뒤 지난 tick(쿨다운을 부드럽게 줄인다) */
	private static int age;

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(RaidStatePayload.TYPE, (payload, context) -> apply(payload));
		HudElementRegistry.addLast(Mayhem.id("boss_raid"), new RaidHud());
		HudElementRegistry.addLast(Mayhem.id("boss_aim"), new AimMarker());
		com.mayhem.raid.VoidBlock.clientClosed = () -> state.phase() == RaidPhase.SEAL || Cutscenes.playing();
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
		if (!payload.active()) {
			BossRollOverlay.reset();
		}
	}

	public static void apply(RaidJobsPayload payload) {
		jobs = payload;
	}

	public static void apply(BossDetailPayload payload) {
		detail = payload;
	}

	/** 토벌자의 직업 카드와 토벌대가 고른 직업 */
	public static RaidJobsPayload jobs() {
		return jobs;
	}

	public static BossDetailPayload detail() {
		return detail;
	}

	/** 토벌대가 직업을 고를 때부터 판이 끝날 때까지의 보스인지: 자기 보스의 설명창을 볼 수 있다 */
	public static boolean hasDetail() {
		return (state.phase() == RaidPhase.JOBS || state.phase().inArena()) && state.me().role() == RaidStatePayload.Role.BOSS && detail.id().isPresent();
	}

	public static RaidStatePayload state() {
		return state;
	}

	public static void reset() {
		apply(RaidStatePayload.INACTIVE);
		apply(RaidJobsPayload.NONE);
		apply(BossDetailPayload.NONE);
		RaidMusic.reset();
	}

	public static void tick(Minecraft minecraft) {
		age++;
		BossBar.tick(state.boss());
		RaidMusic.tick(minecraft, state);
		RaidGuide.tick(minecraft, state);
		explained &= state.phase() == RaidPhase.JOBS || state.phase() == RaidPhase.BUILD || state.phase() == RaidPhase.SEAL;
		if (minecraft.player == null || minecraft.gui.screen() != null) {
			return;
		}
		if (!state.me().offered().isEmpty()) {
			minecraft.gui.setScreen(new BossPickScreen());
		} else if (!Cutscenes.busy() && !jobs.offered().isEmpty()) {
			minecraft.gui.setScreen(new RaidJobScreen());
		} else if (!Cutscenes.busy() && !explained && hasDetail() && !state.phase().fighting()) {
			explained = true;
			minecraft.gui.setScreen(new BossDetailScreen());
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
		if (!debug && state.phase() != RaidPhase.ROLL) {
			top(graphics, font);
			RaidGuide.draw(graphics, font, state);
		}
		if (state.me().respawn() > 0) {
			respawn(graphics, font, state.me().respawn());
		}
		if (boss) {
			bossPanel(graphics, font);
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
			} else if (hasDetail()) {
				g.centeredText(font, Component.translatable("mayhem.raid.hud.detail_key", AugmentKeys.STATUS.getTranslatedKeyMessage()), center, y + 57,
						MayhemUi.ACCENT);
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
		var basic = state.me().basic();
		int first = basic.isPresent() ? 1 : 0;
		int left = (g.guiWidth() - (skills.size() + first) * (SLOT + SLOT_GAP) + SLOT_GAP) / 2;
		int y = g.guiHeight() - SLOT - 8;
		basic.ifPresent(skill -> {
			slot(g, font, skill, left, y);
			KeyMapping attack = Minecraft.getInstance().options.keyAttack;
			if (attack.saveString().equals("key.mouse.left")) {
				leftClick(g, left + SLOT - 10, y + SLOT - 12);
			} else {
				keyName(g, font, attack.getTranslatedKeyMessage(), left, y);
			}
		});
		for (int i = 0; i < skills.size(); i++) {
			int x = left + (i + first) * (SLOT + SLOT_GAP);
			slot(g, font, skills.get(i), x, y);
			keyName(g, font, key(i), x, y);
		}
	}

	private static void slot(GuiGraphicsExtractor g, Font font, RaidStatePayload.Skill skill, int x, int y) {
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
	}

	/** 왼쪽 단추에 색이 든 마우스(9×11) */
	private static void leftClick(GuiGraphicsExtractor g, int x, int y) {
		g.fill(x + 1, y, x + 8, y + 11, 0xFF101418);
		g.fill(x, y + 1, x + 9, y + 10, 0xFF101418);
		g.fill(x + 1, y + 1, x + 8, y + 10, MayhemUi.TEXT);
		g.fill(x + 1, y + 1, x + 4, y + 5, MayhemUi.GOLD);
		g.fill(x + 4, y + 1, x + 5, y + 5, 0xFF101418);
		g.fill(x + 1, y + 5, x + 8, y + 6, 0xFF101418);
	}

	private static void keyName(GuiGraphicsExtractor g, Font font, Component key, int x, int y) {
		// 스페이스처럼 긴 이름은 칸에 맞춰 줄인다
		float scale = Math.min(1, (SLOT - 3F) / font.width(key));
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x + SLOT - 1 - font.width(key) * scale, y + SLOT - 1 - 8 * scale);
		pose.scale(scale, scale);
		g.text(font, key, 0, 0, MayhemUi.GOLD);
		pose.popMatrix();
	}

	/** 보스 스킬 칸의 키 이름 */
	public static Component key(int slot) {
		return (slot == TopView.jumpSlot() ? Minecraft.getInstance().options.keyJump : AugmentKeys.ACTIVE[slot]).getTranslatedKeyMessage();
	}
}
