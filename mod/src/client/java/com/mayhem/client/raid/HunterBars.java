package com.mayhem.client.raid;

import com.mayhem.client.AugmentHud;
import com.mayhem.client.ui.MayhemUi;
import com.mayhem.raid.RaidJobs;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/**
 * 보스와 토벌자의 화면: 다른 토벌자 머리 위에 이름, 직업 문장과 체력(막대 + 숫자). 바닐라 이름표는 숨긴다(CamouflageNameMixin).
 * 보스에게는 숨은 토벌자를 드러내지 않는다.
 */
public final class HunterBars implements HudElement {
	private static final int BADGE = 10;
	private static final int BAR = 34;
	/** 여러 명이 모여도 화면을 가리지 않게 작게 */
	private static final float SCALE = 2F / 3;
	/** 토벌자는 아군이 코앞에 있을 수 있어 더 작게, 멀어지면 읽을 수 있는 데까지 줄인다 */
	private static final float ALLY_NEAR = 0.55F;
	private static final float ALLY_FAR = 0.42F;
	/** 이 거리(칸)까지는 ALLY_NEAR 그대로 */
	private static final double ALLY_FULL = 8;
	private static final double ABOVE_HEAD = 0.4;
	private static final double ABOVE_ALLY = 0.25;
	private static final float LOW = 0.3F;

	/** 내 화면에 이 토벌자의 체력바가 나오는지(이름표 대신) */
	public static boolean visible(Minecraft minecraft, AbstractClientPlayer hunter) {
		return minecraft.player != null && hunter != minecraft.player && hunter.hasAttached(RaidJobs.JOB) && hunter.isAlive() && !hunter.isSpectator()
				&& (minecraft.player.hasAttached(RaidJobs.JOB) || TopView.boss() && !hunter.isInvisible());
	}

	/** 토벌자 화면에서의 크기 */
	private static float allyScale(double distance) {
		return (float) Math.clamp(ALLY_NEAR * ALLY_FULL / Math.max(distance, 0.1), ALLY_FAR, ALLY_NEAR);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level == null || Cutscenes.playing() || AugmentHud.hiddenByScreen(minecraft)) {
			return;
		}
		float partial = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		Vec3 eye = minecraft.gameRenderer.mainCamera().position();
		// 가까운 아군이 위에 그려지게 먼 쪽부터
		List<AbstractClientPlayer> hunters = minecraft.level.players().stream().filter(hunter -> visible(minecraft, hunter))
				.sorted(Comparator.comparingDouble(hunter -> -hunter.distanceToSqr(eye))).toList();
		for (AbstractClientPlayer hunter : hunters) {
			Vec2 at = TopView.onScreen(minecraft, hunter.getPosition(partial).add(0, hunter.getBbHeight() + (TopView.boss() ? ABOVE_HEAD : ABOVE_ALLY), 0));
			if (at != null) {
				draw(g, minecraft.font, hunter, at, TopView.boss() ? SCALE : allyScale(hunter.getPosition(partial).distanceTo(eye)));
			}
		}
	}

	private static void draw(GuiGraphicsExtractor g, Font font, AbstractClientPlayer hunter, Vec2 at, float scale) {
		Identifier job = hunter.getAttached(RaidJobs.JOB);
		String text = Mth.ceil(hunter.getHealth()) + "/" + Mth.ceil(hunter.getMaxHealth());
		String name = hunter.getPlainTextName();
		int width = BADGE + 2 + BAR + 3 + font.width(text);
		int x = -width / 2;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(at.x, at.y);
		pose.scale(scale, scale);
		g.text(font, name, -font.width(name) / 2, -BADGE - 10, MayhemUi.TEXT);
		RaidCards.badge(g, job, x, -BADGE, BADGE);
		float health = hunter.getHealth() / hunter.getMaxHealth();
		MayhemUi.bar(g, x + BADGE + 2, -BADGE + 2, BAR, 6, health, health <= LOW ? MayhemUi.DANGER : MayhemUi.SUCCESS);
		g.text(font, text, x + BADGE + 2 + BAR + 3, -BADGE + 1, MayhemUi.TEXT);
		pose.popMatrix();
	}
}
