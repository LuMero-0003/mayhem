package com.mayhem.client.screen;

import com.mayhem.client.AugmentKeys;
import com.mayhem.client.AugmentText;
import com.mayhem.client.raid.Cutscenes;
import com.mayhem.client.raid.RaidCards;
import com.mayhem.client.raid.RaidHud;
import com.mayhem.client.raid.RaidStage;
import com.mayhem.client.ui.MayhemButton;
import com.mayhem.client.ui.MayhemUi;
import com.mayhem.network.RaidActionPayload;
import com.mayhem.network.RaidJobsPayload;
import com.mayhem.raid.RaidPhase;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * 보스는 직업을 고르지 않고 토벌대가 고른 카드만 본다({@link BossDetailScreen}의 버튼으로 연다).
 * 토벌자의 직업 화면: 보스 카드를 보여 주고, 왼쪽으로 옮긴 뒤 오른쪽에 직업 카드 3장. 고르고 나면 오른쪽이 토벌대원들이 고른 카드로 바뀐다.
 */
public class RaidJobScreen extends RaidStageScreen {
	/** 보스 카드만 보이는 시간과 옆으로 옮기는 시간(ms) */
	private static final int REVEAL = 2000;
	private static final int MOVE = 450;
	/** 서버가 보스 카드를 위해 더 준 2초가 남아 있을 때만 보스 카드부터 */
	private static final int REVEAL_SECONDS = 30;
	private static final int BOSS_X = 14;
	private static final int TOP = 58;
	private static final int JOB_X = 198;
	private static final int JOB_STEP = 148;
	/** 이 인원까지는 그림이 있는 카드, 넘으면 이름만 있는 작은 칸 */
	private static final int LARGE_PARTY = 8;
	private static final int PARTY_X = 202;
	private static final int PARTY_STEP = 110;
	private static final int PARTY_W = 94;

	private final long opened = MayhemUi.now();
	private final boolean reveal = RaidHud.jobs().seconds() > REVEAL_SECONDS;
	private List<Identifier> shown = List.of();
	private @Nullable Identifier selected;
	private @Nullable Button done;

	public RaidJobScreen() {
		super(Component.translatable("mayhem.raid.job.title"));
	}

	private static List<Identifier> offered() {
		return RaidHud.jobs().offered().stream().map(RaidJobsPayload.Card::id).toList();
	}

	private long age() {
		return reveal ? MayhemUi.now() - opened : REVEAL + MOVE;
	}

	/** 보스 카드가 왼쪽으로 옮겨 간 정도 0~1 */
	private float moved() {
		return MayhemUi.easeOut((age() - REVEAL) / (float) MOVE);
	}

	@Override
	protected void init() {
		super.init();
		shown = offered();
		if (!shown.contains(selected)) {
			selected = null;
		}
		done = null;
		if (age() < REVEAL + MOVE) {
			return;
		}
		if (shown.isEmpty()) {
			if (RaidHud.hasDetail()) {
				addRenderableWidget(button(Component.translatable("mayhem.raid.party.boss"), JOB_X, 320, 90, 20, MayhemButton.Style.NORMAL,
						b -> minecraft.gui.setScreen(new BossDetailScreen())));
			}
			addRenderableWidget(button(Component.translatable("mayhem.raid.party.close"), 296, 320, 186, 20, MayhemButton.Style.PRIMARY, b -> onClose()));
			return;
		}
		for (int i = 0; i < shown.size(); i++) {
			addRenderableWidget(new CardButton(shown.get(i), i));
		}
		Button redraw = button(Component.translatable("mayhem.raid.job.redraw", RaidHud.jobs().redraws()), JOB_X, 320, 90, 20,
				MayhemButton.Style.NORMAL, b -> {
					b.active = false;
					ClientPlayNetworking.send(RaidActionPayload.REDRAW);
				});
		redraw.active = RaidHud.jobs().redraws() > 0;
		addRenderableWidget(redraw);
		done = button(Component.translatable("mayhem.raid.job.done"), 296, 320, 186, 20, MayhemButton.Style.PRIMARY, b -> {
			b.active = false;
			ClientPlayNetworking.send(new RaidActionPayload(Optional.of(selected)));
		});
		done.active = selected != null;
		addRenderableWidget(done);
	}

	@Override
	public void tick() {
		boolean choosing = !RaidHud.jobs().offered().isEmpty();
		if (Cutscenes.busy() || !choosing && RaidHud.state().phase() != RaidPhase.JOBS && RaidHud.state().phase() != RaidPhase.SEAL) {
			onClose();
		} else if (!shown.equals(offered()) || children().isEmpty() && age() >= REVEAL + MOVE) {
			rebuildWidgets();
		}
	}

	/** 보스는 설명창처럼 H로도 닫는다 */
	@Override
	public boolean keyPressed(KeyEvent event) {
		return RaidHud.hasDetail() && ScreenToggle.closeOnKey(this, event, AugmentKeys.STATUS) || super.keyPressed(event);
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return RaidHud.jobs().offered().isEmpty();
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, float mx, float my) {
		RaidJobsPayload jobs = RaidHud.jobs();
		Identifier boss = RaidHud.state().boss().id().orElse(null);
		float moved = moved();
		if (moved <= 0 && boss != null) {
			RaidCards.glow(g, RaidStage.WIDTH / 2, RaidStage.HEIGHT / 2, 460, 460, 0x603FE08C);
			RaidCards.text(g, Component.translatable("mayhem.raid.reveal.title"), RaidStage.WIDTH / 2F, 18, MayhemUi.TEXT_DIM, 1, 1, 500);
			RaidCards.text(g, Component.translatable("mayhem.raid.reveal.line", RaidHud.bossName(boss)), RaidStage.WIDTH / 2F, 30, MayhemUi.GOLD, 2, 1, 500);
		}
		if (boss != null) {
			// 등장: 살짝 튀어 오르며 커진다
			float scale = 1 + 0.1F * (1 - moved);
			if (reveal) {
				scale *= 0.6F + 0.4F * MayhemUi.easeOutBack(age() / 350F);
			}
			float centreX = net.minecraft.util.Mth.lerp(moved, RaidStage.WIDTH / 2F, BOSS_X + RaidCards.BOSS_W / 2F);
			float centreY = net.minecraft.util.Mth.lerp(moved, 196, TOP + RaidCards.BOSS_H / 2F);
			g.pose().pushMatrix();
			g.pose().translate(centreX, centreY);
			g.pose().scale(scale, scale);
			RaidCards.boss(g, boss, Component.literal(RaidHud.state().boss().player()), -RaidCards.BOSS_W / 2, -RaidCards.BOSS_H / 2);
			g.pose().popMatrix();
		}
		if (moved <= 0) {
			return;
		}
		int slide = Math.round((1 - moved) * (RaidStage.WIDTH - JOB_X));
		if (jobs.offered().isEmpty()) {
			boolean waiting = RaidHud.state().phase() == RaidPhase.JOBS;
			header(g, Component.translatable("mayhem.raid.party.title"), RaidHud.hasDetail() ? Component.translatable("mayhem.raid.party.hint.boss")
					: waiting ? Component.translatable("mayhem.raid.party.hint.jobs")
					: Component.translatable("mayhem.raid.party.hint",
					com.mayhem.client.AugmentKeys.OPEN.getTranslatedKeyMessage(), com.mayhem.client.AugmentKeys.RAID_READY.getTranslatedKeyMessage()),
					RaidHud.state().seconds());
			party(g, jobs.party(), slide);
		} else {
			header(g, title, Component.translatable("mayhem.raid.job.hint"), Math.min(REVEAL_SECONDS, jobs.seconds()));
			for (int i = 0; i < jobs.offered().size(); i++) {
				RaidJobsPayload.Card card = jobs.offered().get(i);
				boolean on = card.id().equals(selected);
				boolean raised = on || hot(i);
				int x = JOB_X + i * JOB_STEP + slide;
				RaidCards.job(g, card, x, raised ? TOP - 3 : TOP, on);
				if (selected != null && !raised) {
					// 고른 카드가 눈에 띄게 나머지는 어둡게
					g.fill(x, TOP, x + RaidCards.JOB_W, TOP + RaidCards.JOB_H, 0x90080A0E);
				}
			}
		}
		long picked = jobs.party().stream().filter(member -> member.job().isPresent()).count();
		RaidCards.text(g, Component.translatable("mayhem.raid.job.count", picked, jobs.party().size()), RaidStage.WIDTH - 12, 326,
				MayhemUi.TEXT_DIM, 1, 2, 130);
	}

	private boolean hot(int card) {
		return children().stream().anyMatch(child -> child instanceof CardButton button && button.index == card && (button.isHovered() || button.isFocused()));
	}

	private static void party(GuiGraphicsExtractor g, List<RaidJobsPayload.Member> party, int slide) {
		String self = Minecraft.getInstance().getUser().getName();
		boolean large = party.size() <= LARGE_PARTY;
		int rows = large ? 2 : 6;
		int shown = Math.min(party.size(), rows * 4);
		for (int i = 0; i < shown; i++) {
			int x = PARTY_X + i % 4 * PARTY_STEP + slide;
			if (large) {
				member(g, party.get(i), x, TOP + i / 4 * 132, party.get(i).name().equals(self));
			} else {
				smallMember(g, party.get(i), x, TOP + i / 4 * 42, party.get(i).name().equals(self));
			}
		}
		if (shown < party.size()) {
			g.text(Minecraft.getInstance().font, "+" + (party.size() - shown), PARTY_X + slide, TOP + rows * 42 + 2, MayhemUi.TEXT_DIM);
		}
	}

	private static void member(GuiGraphicsExtractor g, RaidJobsPayload.Member member, int x, int y, boolean self) {
		Identifier job = member.job().orElse(null);
		if (job == null) {
			MayhemUi.panel(g, x, y, PARTY_W, 114, 0xFF141820);
			g.fill(x + 5, y + 5, x + 89, y + 75, 0xFF0A0C10);
			RaidCards.text(g, Component.literal("?"), x + PARTY_W / 2F, y + 30, MayhemUi.TEXT_MUTED, 3, 1, 60);
			RaidCards.text(g, Component.translatable("mayhem.raid.party.choosing"), x + PARTY_W / 2F, y + 82, MayhemUi.TEXT_MUTED, 1, 1, 82);
		} else {
			RaidCards.frame(g, job, x, y, PARTY_W, 114, self);
			RaidCards.picture(g, job, x + 6, y + 6, 82, 58);
			RaidCards.emblem(g, job, x + 33, y + 50);
			RaidCards.text(g, RaidCards.jobName(job), x + PARTY_W / 2F, y + 82, RaidCards.color(job), 1, 1, 82);
		}
		g.fill(x + 6, y + 93, x + PARTY_W - 6, y + 108, 0xC00A0C10);
		name(g, member, x + 8, y + 94, PARTY_W - 17, self);
	}

	private static void smallMember(GuiGraphicsExtractor g, RaidJobsPayload.Member member, int x, int y, boolean self) {
		int color = member.job().map(RaidCards::color).orElse(MayhemUi.TEXT_MUTED);
		MayhemUi.panel(g, x - 6, y, 106, 38, 0xFF141820);
		g.fill(x - 6, y, x - 4, y + 38, color);
		member.job().ifPresent(job -> RaidCards.emblem(g, job, x, y + 5));
		RaidCards.text(g, member.job().map(RaidCards::jobName).orElse(Component.translatable("mayhem.raid.party.choosing")), x + 32, y + 7, color, 64);
		name(g, member, x + 32, y + 20, 64, self);
	}

	private static void name(GuiGraphicsExtractor g, RaidJobsPayload.Member member, int x, int y, int width, boolean self) {
		MayhemUi.face(g, member.name(), x, y, 12);
		int right = 0;
		if (member.ready()) {
			Component ready = Component.translatable("mayhem.raid.party.ready");
			right = Math.min(24, Minecraft.getInstance().font.width(ready));
			RaidCards.text(g, ready, x + width, y + 3, MayhemUi.SUCCESS, 1, 2, right);
		}
		RaidCards.text(g, Component.literal(member.name()), x + 15, y + 3, self ? MayhemUi.GOLD : MayhemUi.TEXT, width - 18 - right);
	}

	@Override
	protected void drawOver(GuiGraphicsExtractor g, float mx, float my) {
		if (age() < REVEAL + MOVE) {
			return;
		}
		List<RaidJobsPayload.Card> cards = RaidHud.jobs().offered();
		for (int i = 0; i < cards.size(); i++) {
			float x = mx - JOB_X - i * JOB_STEP;
			float y = my - TOP + 3;
			ItemStack item = RaidCards.kitAt(cards.get(i), x, y);
			if (!item.isEmpty()) {
				g.setTooltipForNextFrame(font, item, g.mouseX(), g.mouseY());
			}
			RaidCards.augmentAt(cards.get(i), x, y).ifPresent(id ->
					g.setTooltipForNextFrame(font, font.split(AugmentText.description(id, true), 200), g.mouseX(), g.mouseY()));
		}
	}

	/** 카드 위의 보이지 않는 버튼: 클릭과 키보드 선택, 화면 읽기를 바닐라대로 */
	private final class CardButton extends Button {
		private final int index;

		private CardButton(Identifier job, int index) {
			super(stage.x(JOB_X + index * JOB_STEP), stage.y(TOP), stage.size(RaidCards.JOB_W), stage.size(RaidCards.JOB_H), RaidCards.jobName(job),
					b -> {
						selected = job;
						if (done != null) {
							done.active = true;
						}
					}, DEFAULT_NARRATION);
			this.index = index;
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g) {
		}
	}
}
