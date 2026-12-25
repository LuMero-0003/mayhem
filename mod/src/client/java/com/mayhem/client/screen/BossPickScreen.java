package com.mayhem.client.screen;

import com.mayhem.client.raid.RaidHud;
import com.mayhem.client.ui.MayhemButton;
import com.mayhem.client.ui.MayhemUi;
import com.mayhem.network.RaidActionPayload;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/** 보스가 된 플레이어가 보스 증강을 고르는 창. 시간이 다 되면 서버가 무작위로 고른다. */
public class BossPickScreen extends Screen {
	private static final int CARD = 150;
	private static final int GAP = 12;
	private static final int TOP = 50;

	private final List<Identifier> offered = RaidHud.state().me().offered();

	public BossPickScreen() {
		super(Component.translatable("mayhem.raid.pick.title"));
	}

	private int cardX(int index) {
		return (width - offered.size() * (CARD + GAP) + GAP) / 2 + index * (CARD + GAP);
	}

	private int cardBottom() {
		return Math.min(height - 24, TOP + 200);
	}

	@Override
	protected void init() {
		for (int i = 0; i < offered.size(); i++) {
			Identifier id = offered.get(i);
			addRenderableWidget(MayhemButton.builder(Component.translatable("mayhem.raid.pick.choose"),
					b -> ClientPlayNetworking.send(new RaidActionPayload(Optional.of(id))))
					.bounds(cardX(i) + 10, cardBottom() - 28, CARD - 20, 20).style(MayhemButton.Style.PRIMARY).build());
		}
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

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		graphics.centeredText(font, title, width / 2, 24, MayhemUi.GOLD);
		graphics.centeredText(font, RaidHud.time(RaidHud.state().seconds()), width / 2, 38, MayhemUi.TEXT);
		for (int i = 0; i < offered.size(); i++) {
			Identifier id = offered.get(i);
			int x = cardX(i);
			MayhemUi.accentPanel(graphics, x, TOP, CARD, cardBottom() - TOP, MayhemUi.DANGER);
			graphics.centeredText(font, RaidHud.bossName(id), x + CARD / 2, TOP + 10, MayhemUi.GOLD);
			int y = TOP + 28;
			for (FormattedCharSequence line : font.split(Component.translatable("boss." + id.getNamespace() + "." + id.getPath() + ".pick"), CARD - 16)) {
				graphics.text(font, line, x + 9, y, MayhemUi.TEXT_DIM);
				y += 10;
			}
		}
		super.extractRenderState(graphics);
	}
}
