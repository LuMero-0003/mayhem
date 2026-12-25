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

	private RaidMixerTest() {
	}

	static void run() {
		loops();
		shiftsOnTheBar();
		requestsDuringAShiftWait();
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
		for (int i = 0; i < seal.length; i++) {
			near(seal[i], 500, 0, "seal loops without a gap at " + i);
		}
		mixer.fight(0);
		mixer.fight(0);
		int[] first = play(mixer, 2 * LOOP);
		for (int i = BAR / 10; i < first.length; i++) {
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
		// 기존 곡 게인 1, 0.59, 0.54, 0.29, 0 (0, 0.08, 0.7, 1.5, 2초) + 전환음 0.66
		near(at[0], 8000 + 1980, 2, "shift starts on the bar");
		near(at[3528], 8000 * 0.59 + 1980, 3, "0.08 s");
		near(at[30870], 8000 * 0.54 + 1980, 3, "0.7 s");
		near(at[66150], 8000 * 0.29 + 1980, 3, "1.5 s, new song still silent");
		// 새 곡은 두 번째 바퀴의 같은 자리에서 sin으로 들어온다
		near(at[77175], 8000 * 0.145 + 1980 + position(77175) * Math.sin(Math.PI / 4), 4, "1.75 s");
		near(at[BAR], position(BAR) + 1980, 2, "2 s: only the new song and the shift tail");
		near(at[SHIFT - 1], position(SHIFT - 1) + 1980, 2, "tail rings out");
		near(at[SHIFT], position(SHIFT), 0, "tail over");
		int[] on = play(mixer, 2 * LOOP);
		for (int i = 0; i < on.length; i++) {
			near(on[i], position(3L * BAR + i), 0, "the new song keeps the clock at " + i);
		}
	}

	/** 전환 중에 온 요청은 버려지지 않고, 앞 전환음이 끝난 뒤의 마디에서 한 번만 이어진다 */
	private static void requestsDuringAShiftWait() {
		RaidMixer mixer = mixer();
		mixer.fight(0);
		play(mixer, 100);
		mixer.fight(1);
		play(mixer, BAR);
		mixer.fight(2);
		mixer.fight(2);
		int[] on = play(mixer, 4 * BAR);
		// 앞 전환은 BAR에서 시작: on[i]는 전환 시작 뒤 i + 100
		near(on[BAR - 100], position(2 * BAR) + 1980, 2, "first shift finishes undisturbed");
		near(on[2 * BAR - 101], position(3 * BAR - 1), 0, "second waits for the tail");
		near(on[2 * BAR - 100], position(3 * BAR) + 1320, 2, "second shift on the next bar with its own sound");
		near(on[4 * BAR - 101], 6000, 0, "phase 3");
		near(mixer.phase(), 2, 0, "phase 3 reached");
	}

	private static void skipsCrossfadeWithoutTheShiftSound() {
		RaidMixer mixer = mixer();
		mixer.fight(0);
		play(mixer, 100);
		mixer.fight(2);
		int[] on = play(mixer, 2 * BAR);
		int bar = BAR - 100;
		near(on[bar + 11025], (8000 + 6000) * Math.sin(Math.PI / 4), 3, "equal power crossfade");
		near(on[bar + 22050], 6000, 0, "0.5 s later only phase 3");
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
			play(mixer, 100);
			mixer.ending(win);
			mixer.ending(win);
			mixer.fight(1);
			mixer.stop();
			int[] end = play(mixer, BAR);
			near(end[BAR / 2], win ? 700 : 900, 0, "ending plays once, alone");
			require(mixer.finished(), "finished after the ending");
			near(play(mixer, 100)[50], 0, 0, "silence afterwards");
		}
	}

	private static void stops() {
		RaidMixer mixer = mixer();
		mixer.fight(0);
		play(mixer, 100);
		mixer.stop();
		int[] fade = play(mixer, BAR);
		near(fade[22050], 4000, 2, "fades over a second");
		near(fade[44100], 0, 0, "silent");
		require(mixer.finished(), "finished after the fade");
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
