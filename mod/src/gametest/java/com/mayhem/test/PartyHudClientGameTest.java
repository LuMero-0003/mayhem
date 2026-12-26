package com.mayhem.test;

import com.mayhem.client.PartyHud;
import com.mayhem.client.PartyLayout;
import com.mayhem.game.BattleRoyaleSettings;
import com.mayhem.game.BrOptions;
import com.mayhem.game.GameState;
import com.mayhem.network.PartyPayload;
import com.mayhem.network.PartyPayload.Member;
import com.mayhem.network.PartyPayload.Status;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

/** 팀 HUD: 인원별 배치, 배틀로얄 팀전에서 실제로 도착하는지, F3와 겹치지 않는지. */
public class PartyHudClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		layouts();
		try (var world = context.worldBuilder().create()) {
			// 묘지에서 고를 것이 남은 채 새 게임을 시작하면 지난 게임의 목록은 사라진다
			world.getServer().runOnServer(s -> {
				var me = s.getPlayerList().getPlayers().getFirst();
				com.mayhem.augment.AugmentService.forceOffer(me, com.mayhem.augment.AugmentTier.IRON);
				com.mayhem.augment.AugmentService.pick(me, 0);
				require(com.mayhem.augment.Graveyard.grant(me), "something to revive");
			});
			context.waitFor(mc -> com.mayhem.client.screen.ClientGraveyard.picks() == 1, 40);
			context.runOnClient(mc -> mc.gui.setScreen(null));
			world.getServer().runOnServer(s -> {
				for (int i = 1; i <= 3; i++) {
					s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "mayhem bot add Mate" + i);
				}
				GameState state = GameState.get(s);
				state.setBattleRoyale(true);
				state.setBattleRoyaleSettings(BattleRoyaleSettings.DEFAULT.withOptions(new BrOptions(10, false, false, false, 0, 0, 2, 60, true)));
				require(com.mayhem.command.MayhemCommand.doStartGame(s), "team battle royale starts");
			});
			context.waitFor(mc -> PartyHud.members().size() == 1 && PartyHud.members().getFirst().status() == Status.ALIVE, 100);
			context.waitTicks(20);
			require(context.computeOnClient(mc -> com.mayhem.client.screen.ClientGraveyard.picks() == 0
					&& com.mayhem.client.screen.ClientGraveyard.entries().isEmpty()), "the graveyard of the last game is gone");
			context.takeScreenshot(TestScreenshotOptions.of("party_br"));
			for (int count : new int[] {4, 8, 16, 30}) {
				context.runOnClient(mc -> PartyHud.apply(new PartyPayload(party(count))));
				context.waitTicks(2);
				context.takeScreenshot(TestScreenshotOptions.of("party_" + count));
			}
			context.runOnClient(mc -> mc.debugEntries.setOverlayVisible(true));
			context.waitTicks(3);
			context.takeScreenshot(TestScreenshotOptions.of("party_f3"));
			require(context.computeOnClient(mc -> com.mayhem.client.AugmentHud.hidden(mc)), "side HUDs give way to F3");
			context.runOnClient(mc -> mc.debugEntries.setOverlayVisible(false));
			context.waitTicks(2);
			require(context.computeOnClient(mc -> !com.mayhem.client.AugmentHud.hidden(mc)), "and come back");
		}
	}

	private static void layouts() {
		for (int count = 1; count <= 60; count++) {
			for (int height : new int[] {48, 88, 300}) {
				PartyLayout layout = PartyLayout.of(party(count), height);
				int cells = layout.shown().size() + (layout.hidden() > 0 ? 1 : 0);
				int rows = (cells + layout.style().columns - 1) / layout.style().columns;
				require(rows * layout.style().pitch <= Math.min(height, PartyLayout.MAX_HEIGHT), count + " members fit in " + height + ": " + layout);
				require(layout.shown().size() + layout.hidden() == count, count + " members are all counted: " + layout);
			}
		}
		require(PartyLayout.of(party(4), 88).style() == PartyLayout.Style.FULL && PartyLayout.of(party(5), 88).style() == PartyLayout.Style.COMPACT
				&& PartyLayout.of(party(9), 88).style() == PartyLayout.Style.GRID && PartyLayout.of(party(16), 88).hidden() == 0
				&& PartyLayout.of(party(17), 88).hidden() == 2, "styles by size");
		// 넘치면 체력이 적은 사람은 남고 탈락자가 먼저 빠진다
		List<Member> many = new ArrayList<>(party(30));
		Member dying = new Member("Zed", Status.ALIVE, 1, 20, 0, 1, 0, 0xFF55FF55, java.util.Optional.empty());
		many.add(dying);
		many.add(new Member("Out", Status.OUT, 0, 1, 0, 0, 0, 0xFF55FF55, java.util.Optional.empty()));
		PartyLayout layout = PartyLayout.of(many, 88);
		require(layout.shown().contains(dying) && layout.shown().stream().noneMatch(m -> m.status() == Status.OUT), "urgent first: " + layout);
	}

	private static List<Member> party(int count) {
		List<Member> list = new ArrayList<>();
		// 직업이 있는 사람과 없는 사람(배틀로얄)
		java.util.Optional<net.minecraft.resources.Identifier>[] jobs = new java.util.Optional[] {java.util.Optional.of(com.mayhem.Mayhem.id("knight")),
				java.util.Optional.of(com.mayhem.Mayhem.id("priest")), java.util.Optional.empty()};
		for (int i = 0; i < count; i++) {
			Status status = i % 8 == 2 ? Status.WAITING : i == count - 1 && count > 3 ? Status.OUT : Status.ALIVE;
			list.add(new Member("Player" + (char) ('A' + i % 26) + i, status, status == Status.ALIVE ? 20 - i * 7 % 19 : 0, 20, i % 5 == 1 ? 6 : 0,
					status == Status.OUT ? 0 : 1 + i % 2, status == Status.WAITING ? 9 : 0, 0xFF5599FF, jobs[i % 3]));
		}
		return list;
	}

	private static void require(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
