package com.mayhem.test;

import com.mayhem.client.raid.RaidMixer;

/**
 * 보스전 BGM 믹서 검증(design/music/siege_giant/v2/README.md의 재생 규격). 게임 없이 돌 수 있다.
 * 곡은 구별되는 상수 값이고, 2페이즈 곡만 위치를 알 수 있는 값이다.
 */
final class RaidMixerTest {
	private static final int BAR = RaidMixer.BAR;
	private static final int LOOP = 4 * BAR;
	private static final int SHIFT = 141_120;
	/** 봉인·결전 곡이 들어오는 길이 */
	private static final int START = 3 * RaidMixer.RATE;
	private static final double HALF = Math.sin(Math.PI / 4);

	private RaidMixerTest() {
	}

	static void run() {
		loops();
		shiftsOnTheBar();
		requestsDuringAShiftWait();
		waitsForTheIntro();
		skipsCrossfadeWithoutTheShiftSound();
		neverGoesBack();
		endings();
		stops();
	}

	private static RaidMixer mixer() {
		short[] second = new short[LOOP * 2];
		for (int i = 0; i < LOOP; i++) {
			second[2 * i] = second[2 * i + 1] = position(i);
		}
		return new RaidMixer(new RaidMixer.Songs(constant(2 * BAR, 500), new short[][] {constant(LOOP, 8000), second, constant(LOOP, 6000)},
				new short[][] {constant(SHIFT, 3000), constant(SHIFT, 2000)}, constant(BAR, 700), constant(BAR, 900)));
	}

	private static short position(long frame) {
		return (short) (10000 + frame % LOOP / 100);
	}

	private static short[] constant(int frames, int value) {
		short[] pcm = new short[frames * 2];
		java.util.Arrays.fill(pcm, (short) value);
		return pcm;
	}

	/** 왼쪽 채널만 돌려준다(두 채널이 같은지도 본다). 실제 재생처럼 어중간한 크기로 나눠 읽는다. */
	private static int[] play(RaidMixer mixer, int frames) {
		int[] left = new int[frames];
		for (int from = 0; from < frames; from += 4410) {
			short[] out = new short[Math.min(4410, frames - from) * 2];
			mixer.mix(out);
			for (int i = 0; i < out.length / 2; i++) {
				near(out[2 * i + 1], out[2 * i], 0, "both channels");
				left[from + i] = out[2 * i];
			}
		}
		return left;
	}

	private static void loops() {
		RaidMixer mixer = mixer();
		mixer.seal();
		int[] seal = play(mixer, 5 * BAR);
		near(seal[0], 0, 1, "seal fades in");
		for (int i = START; i < seal.length; i++) {
			near(seal[i], 500, 0, "seal loops without a gap at " + i);
		}
		mixer.fight(0);
		mixer.fight(0);
		int[] first = play(mixer, 2 * LOOP);
		// 봉인 곡은 줄고 1페이즈 곡은 커진다
		near(first[0], 500, 2, "the fight starts quietly");
		near(first[START / 2], (500 + 8000) * HALF, 3, "half way both songs");
		smooth(first, START, "seal to phase 1");
		for (int i = START; i < first.length; i++) {
			near(first[i], 8000, 0, "phase 1 alone, without a gap at " + i);
		}
	}

	private static void shiftsOnTheBar() {
		RaidMixer mixer = mixer();
		mixer.fight(0);
		play(mixer, 3 * BAR + 1000);
		mixer.fight(1);
		near(mixer.phase(), 0, 0, "waits for the bar");
		int[] before = play(mixer, BAR - 1000);
		near(before[before.length - 1], 8000, 0, "nothing changes before the bar");
		int[] at = play(mixer, 3 * BAR);
		near(mixer.phase(), 1, 0, "phase after the shift");
		// 두 마디 동안 겹친다 + 전환음 0.66
		near(at[0], 8000 + 1980, 2, "shift starts on the bar");
		near(at[BAR], (8000 + position(BAR)) * HALF + 1980, 3, "one bar later both songs, in step");
		near(at[2 * BAR], position(2 * BAR), 0, "two bars later only the new song");
		smooth(java.util.Arrays.copyOf(at, SHIFT), SHIFT, "phase 1 to 2");
		int[] on = play(mixer, 2 * LOOP);
		for (int i = 0; i < on.length; i++) {
			near(on[i], position(3L * BAR + i), 0, "the new song keeps the clock at " + i);
		}
	}

	/** 전환 중에 온 요청은 버려지지 않고, 앞 전환이 끝난 뒤의 마디에서 한 번만 이어진다 */
	private static void requestsDuringAShiftWait() {
		RaidMixer mixer = mixer();
		mixer.fight(0);
		play(mixer, LOOP + 100);
		mixer.fight(1);
		play(mixer, BAR);
		mixer.fight(2);
		mixer.fight(2);
		int[] on = play(mixer, 4 * BAR);
		// 앞 전환은 LOOP + BAR에서 시작: on[i]는 전환 시작 뒤 i + 100
		near(on[BAR - 100], (8000 + position(2 * BAR)) * HALF + 1980, 3, "first shift goes on undisturbed");
		near(on[2 * BAR - 101], position(3 * BAR - 1), 2, "second waits for the first");
		near(on[2 * BAR - 100], position(3 * BAR) + 1320, 2, "second shift on the next bar with its own sound");
		near(on[4 * BAR - 101], 6000, 2, "phase 3");
		near(mixer.phase(), 2, 0, "phase 3 reached");
	}

	/** 결전이 시작되자마자 단계가 올라도 1페이즈 곡이 다 커진 뒤에 바뀐다 */
	private static void waitsForTheIntro() {
		RaidMixer mixer = mixer();
		mixer.fight(0);
		mixer.fight(1);
		int[] on = play(mixer, 2 * BAR);
		near(on[START], 8000, 0, "phase 1 comes in first");
		near(mixer.phase(), 0, 0, "still phase 1");
		play(mixer, 10);
		near(mixer.phase(), 1, 0, "then phase 2");
	}

	private static void skipsCrossfadeWithoutTheShiftSound() {
		RaidMixer mixer = mixer();
		mixer.fight(0);
		play(mixer, LOOP + 100);
		mixer.fight(2);
		int[] on = play(mixer, 4 * BAR);
		int bar = BAR - 100;
		near(on[bar + BAR], (8000 + 6000) * HALF, 3, "equal power crossfade");
		near(on[bar + 2 * BAR], 6000, 0, "two bars later only phase 3");
	}

	private static void neverGoesBack() {
		RaidMixer mixer = mixer();
		mixer.fight(1);
		play(mixer, 100);
		mixer.fight(0);
		play(mixer, 2 * BAR);
		near(mixer.phase(), 1, 0, "stays in phase 2");
	}

	private static void endings() {
		for (boolean win : new boolean[] {true, false}) {
			RaidMixer mixer = mixer();
			mixer.fight(0);
			play(mixer, LOOP);
			mixer.ending(win);
			mixer.ending(win);
			mixer.fight(1);
			mixer.stop();
			int[] end = play(mixer, 2 * BAR);
			near(end[0], 8000, 2, "no jump at the end");
			smooth(end, BAR, "into the ending");
			near(end[BAR - 1], win ? 700 : 900, 1, "ending plays once, alone");
			require(mixer.finished(), "finished after the ending");
			near(play(mixer, 100)[50], 0, 0, "silence afterwards");
		}
	}

	private static void stops() {
		RaidMixer mixer = mixer();
		mixer.fight(0);
		play(mixer, LOOP);
		mixer.stop();
		int[] fade = play(mixer, BAR);
		smooth(fade, BAR, "fades");
		near(fade[BAR - 1], 0, 1, "silent after two seconds");
		require(mixer.finished(), "finished after the fade");
	}

	/** 소리가 갑자기 커지거나 작아지지 않는다(0.05초에 전체의 12%까지) */
	private static void smooth(int[] played, int frames, String what) {
		int step = RaidMixer.RATE / 20;
		for (int i = step; i < frames; i++) {
			if (Math.abs(played[i] - played[i - step]) > 1200) {
				throw new AssertionError(what + " jumps at " + i + ": " + played[i - step] + " -> " + played[i]);
			}
		}
	}

	private static void near(double actual, double expected, double tolerance, String what) {
		if (Math.abs(actual - expected) > tolerance) {
			throw new AssertionError(what + ": expected " + expected + ", got " + actual);
		}
	}

	private static void require(boolean condition, String what) {
		if (!condition) {
			throw new AssertionError(what);
		}
	}

	public static void main(String[] args) {
		run();
		System.out.println("RaidMixerTest OK");
	}
}
