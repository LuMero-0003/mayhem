package com.mayhem.raid.bot;

/**
 * 봇의 실력(수치 임시). 봇은 예고를 서버에서 바로 알기 때문에 사람만큼만 하도록 일부러 늦추고 틀리게 한다.
 *
 * @param reaction 예고가 뜬 뒤 알아채기까지(tick)
 * @param miss     예고 하나를 끝까지 못 보는 확률
 * @param spread   조준이 어긋나는 정도(도, 표준편차)
 * @param think    스킬·아이템을 새로 판단하는 간격(tick)
 * @param lead     움직이는 상대를 앞질러 겨누는 정도(0~1)
 */
public enum BotLevel {
	OFF(0, 1, 0, 1000, 0), ROOKIE(14, 0.35, 5, 50, 0), NORMAL(8, 0.12, 2, 20, 0.5), EXPERT(4, 0.02, 0.7, 8, 0.9);

	public final int reaction;
	public final double miss;
	public final double spread;
	public final int think;
	public final double lead;

	BotLevel(int reaction, double miss, double spread, int think, double lead) {
		this.reaction = reaction;
		this.miss = miss;
		this.spread = spread;
		this.think = think;
		this.lead = lead;
	}
}
