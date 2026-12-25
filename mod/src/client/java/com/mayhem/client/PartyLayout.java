package com.mayhem.client;

import com.mayhem.network.PartyPayload.Member;
import com.mayhem.network.PartyPayload.Status;
import java.util.Comparator;
import java.util.List;

/**
 * 팀 HUD 배치: 인원이 늘면 줄을 줄이고, 어떤 인원에서도 높이가 {@link #MAX_HEIGHT}를 넘지 않는다.
 * 4명까지 큰 줄, 8명까지 한 줄 막대, 그 위로는 두 칸씩. 그래도 넘치면 급한 사람부터 보이고 마지막 칸은 나머지 수.
 */
public record PartyLayout(Style style, List<Member> shown, int hidden) {
	public static final int MAX_HEIGHT = 88;

	public enum Style {
		FULL(22, 1, 4),
		COMPACT(11, 1, 8),
		GRID(11, 2, 8);

		public final int pitch;
		public final int columns;
		public final int rows;

		Style(int pitch, int columns, int rows) {
			this.pitch = pitch;
			this.columns = columns;
			this.rows = rows;
		}
	}

	/** @param height 쓸 수 있는 높이(작은 창에서는 MAX_HEIGHT보다 작다) */
	public static PartyLayout of(List<Member> members, int height) {
		int room = Math.clamp(height, Style.GRID.pitch * 2, MAX_HEIGHT);
		for (Style style : Style.values()) {
			if (members.size() <= capacity(style, room)) {
				return new PartyLayout(style, members, 0);
			}
		}
		int count = capacity(Style.GRID, room) - 1;
		List<Member> urgent = members.stream().sorted(Comparator.comparingInt(PartyLayout::urgency)).limit(count).toList();
		// 고른 사람들도 원래 순서대로 놓아 자리가 덜 움직이게 한다
		return new PartyLayout(Style.GRID, members.stream().filter(urgent::contains).limit(count).toList(), members.size() - count);
	}

	private static int capacity(Style style, int height) {
		return Math.min(style.rows, height / style.pitch) * style.columns;
	}

	/** 체력이 적을수록 먼저. 조금 변할 때마다 바뀌지 않게 1/4 단위로 본다 */
	private static int urgency(Member member) {
		return member.status() == Status.ALIVE ? (int) Math.ceil(member.fraction() * 4)
				: member.status() == Status.WAITING ? 5 : member.status() == Status.OFFLINE ? 6 : 7;
	}
}
