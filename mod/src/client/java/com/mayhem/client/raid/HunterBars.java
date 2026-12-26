package com.mayhem.client.raid;

import com.mayhem.client.AugmentHud;
import com.mayhem.client.ui.MayhemUi;
import com.mayhem.raid.RaidJobs;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;

/** 보스 화면: 토벌자 머리 위에 이름, 직업 문장과 체력(막대 + 숫자). 숨은 토벌자는 드러내지 않는다. */
public final class HunterBars implements HudElement {
	private static final int BADGE = 10;
	private static final int BAR = 34;
	/** 여러 명이 모여도 화면을 가리지 않게 작게 */
	private static final float SCALE = 2F / 3;
	private static final double ABOVE_HEAD = 0.4;
	private static final float LOW = 0.3F;

	/** 지금 체력바를 그릴 토벌자인지 */
	public static boolean shows(AbstractClientPlayer hunter) {
		return hunter.hasAttached(RaidJobs.JOB) && hunter.isAlive() && !hunter.isSpectator() && !hunter.isInvisible();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		Minecraft minecraft = Minecraft.getInstance();
		if (!TopView.boss() || Cutscenes.playing() || AugmentHud.hiddenByScreen(minecraft)) {
			return;
		}
		float partial = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		for (AbstractClientPlayer hunter : minecraft.level.players()) {
			if (hunter == minecraft.player || !shows(hunter)) {
				continue;
			}
			Vec2 at = TopView.onScreen(minecraft, hunter.getPosition(partial).add(0, hunter.getBbHeight() + ABOVE_HEAD, 0));
			if (at != null) {
				draw(g, minecraft.font, hunter, Math.round(at.x), Math.round(at.y));
			}
		}
	}

	private static void draw(GuiGraphicsExtractor g, Font font, AbstractClientPlayer hunter, int centre, int bottom) {
		Identifier job = hunter.getAttached(RaidJobs.JOB);
		String text = Mth.ceil(hunter.getHealth()) + "/" + Mth.ceil(hunter.getMaxHealth());
		String name = hunter.getPlainTextName();
		int width = BADGE + 2 + BAR + 3 + font.width(text);
		int x = -width / 2;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(centre, bottom);
		pose.scale(SCALE, SCALE);
		g.text(font, name, -font.width(name) / 2, -BADGE - 10, MayhemUi.TEXT);
		RaidCards.badge(g, job, x, -BADGE, BADGE);
		float health = hunter.getHealth() / hunter.getMaxHealth();
		MayhemUi.bar(g, x + BADGE + 2, -BADGE + 2, BAR, 6, health, health <= LOW ? MayhemUi.DANGER : MayhemUi.SUCCESS);
		g.text(font, text, x + BADGE + 2 + BAR + 3, -BADGE + 1, MayhemUi.TEXT);
		pose.popMatrix();
	}
}
