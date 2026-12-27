package com.mayhem.client.screen;

import com.mayhem.client.raid.RaidCards;
import com.mayhem.client.raid.RaidHud;
import com.mayhem.client.raid.RaidStage;
import com.mayhem.client.ui.MayhemButton;
import com.mayhem.network.RaidActionPayload;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** 보스가 된 플레이어가 보스 증강을 고르는 창. 시간이 다 되면 서버가 무작위로 고른다. */
public class BossPickScreen extends RaidStageScreen {
	private static final int GAP = 20;
	private static final int TOP = 56;

	private final List<Identifier> offered = RaidHud.state().me().offered();

	public BossPickScreen() {
		super(Component.translatable("mayhem.raid.pick.title"));
	}

	private int cardX(int index) {
		return (RaidStage.WIDTH - offered.size() * (RaidCards.BOSS_W + GAP) + GAP) / 2 + index * (RaidCards.BOSS_W + GAP);
	}

	@Override
	protected void init() {
		super.init();
		for (int i = 0; i < offered.size(); i++) {
			Identifier id = offered.get(i);
			addRenderableWidget(new CardButton(id, cardX(i)));
			addRenderableWidget(button(Component.translatable("mayhem.raid.pick.choose"), cardX(i) + 10, TOP + RaidCards.BOSS_H + 10,
					RaidCards.BOSS_W - 20, 20, MayhemButton.Style.PRIMARY, b -> choose(id)));
		}
	}

	private static void choose(Identifier id) {
		ClientPlayNetworking.send(new RaidActionPayload(Optional.of(id)));
	}

	/** 뛰던 키(스페이스)로 첫 카드가 골라지지 않게 */
	@Override
	protected void setInitialFocus() {
	}

	@Override
	public void tick() {
		if (RaidHud.state().me().offered().isEmpty()) {
			onClose();
		}
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}

	private static String key(Identifier id) {
		return "boss." + id.getNamespace() + "." + id.getPath();
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, float mx, float my) {
		header(g, title, Component.translatable("mayhem.raid.pick.hint"), RaidHud.state().seconds());
		for (int i = 0; i < offered.size(); i++) {
			if (over(i, mx, my)) {
				RaidCards.glow(g, cardX(i) + RaidCards.BOSS_W / 2, TOP + RaidCards.BOSS_H / 2, 360, 420, 0x80FFD35A);
			}
			RaidCards.boss(g, offered.get(i), Component.translatable(key(offered.get(i)) + ".type"), cardX(i), TOP);
		}
	}

	@Override
	protected void drawOver(GuiGraphicsExtractor g, float mx, float my) {
		for (int i = 0; i < offered.size(); i++) {
			if (over(i, mx, my)) {
				g.setTooltipForNextFrame(font, font.split(Component.translatable(key(offered.get(i)) + ".pick"), 240), g.mouseX(), g.mouseY());
			}
		}
	}

	private boolean over(int card, float mx, float my) {
		return mx >= cardX(card) && mx < cardX(card) + RaidCards.BOSS_W && my >= TOP && my < TOP + RaidCards.BOSS_H;
	}

	/** 카드 그림 위의 보이지 않는 버튼: 그림을 눌러도 고른다 */
	private final class CardButton extends Button {
		private CardButton(Identifier id, int x) {
			super(stage.x(x), stage.y(TOP), stage.size(RaidCards.BOSS_W), stage.size(RaidCards.BOSS_H), RaidHud.bossName(id), b -> choose(id), DEFAULT_NARRATION);
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g) {
		}
	}
}
