package com.mayhem.client.raid;

import java.util.ArrayList;
import java.util.List;

/**
 * 보스전 BGM을 한 줄기로 섞는다. 곡마다 소리를 따로 틀면 시작이 tick(0.05초) 단위로 어긋나므로, 전환을 샘플 단위로 직접 계산한다.
 * 규격: design/music/siege_giant/v2/README.md (120 BPM, 한 마디 = 2초, 전투 곡은 모두 같은 길이·화성).
 * 요청은 게임 스레드, {@link #mix}는 소리 스레드에서 부른다.
 */
public final class RaidMixer {
	public static final int RATE = 44100;
	/** 한 마디의 프레임 수 */
	public static final int BAR = RATE * 2;
	/** 새 곡이 들어오는 시각과 길이(전환 시작 기준) */
	private static final int ENTER = RATE * 3 / 2;
	private static final int CROSSFADE = RATE / 2;
	private static final float SHIFT_GAIN = 0.66F;
	/** 전환음 아래로 기존 곡이 내려가는 모양: 프레임, 게인 */
	private static final int[] DUCK_AT = {0, RATE * 8 / 100, RATE * 7 / 10, ENTER, BAR};
	private static final float[] DUCK = {1F, 0.59F, 0.54F, 0.29F, 0F};
	/** 봉인 → 결전처럼 바로 바꿀 때 앞 곡이 딱 끊기는 잡음만 없앤다 */
	private static final int DECLICK = RATE / 20;

	/** 채널이 번갈아 놓인 44.1kHz 스테레오. phases는 단계 순서, shifts[n]은 n → n+1 전환음 */
	public record Songs(short[] seal, short[][] phases, short[][] shifts, short[] victory, short[] defeat) {
	}

	private enum Mode {
		IDLE, SEAL, FIGHT, END
	}

	private interface Gain {
		/** @param age 이 게인이 걸린 뒤 지난 프레임 */
		float at(int age);
	}

	private static final class Voice {
		private final short[] pcm;
		private final boolean loop;
		private int frame;
		private Gain gain;
		private int age;
		/** 이 나이에 사라진다 */
		private int end = Integer.MAX_VALUE;

		private Voice(short[] pcm, boolean loop, int frame, Gain gain) {
			this.pcm = pcm;
			this.loop = loop;
			this.frame = frame;
			this.gain = gain;
		}

		private void fade(int frames, Gain gain) {
			this.gain = gain;
			age = 0;
			end = frames;
		}

		private boolean over() {
			return age >= end || !loop && frame >= pcm.length / 2;
		}
	}

	private static final Gain FULL = age -> 1F;

	private final Songs songs;
	private final List<Voice> voices = new ArrayList<>();
	private Mode mode = Mode.IDLE;
	/** 결전이 시작된 뒤 섞은 프레임. 전투 곡은 모두 이 시계의 자리에서 재생한다 */
	private long clock;
	private int phase = -1;
	private int target = -1;
	private Voice song;
	/** 전환음의 잔향이 끝나는 시각. 그 전에는 다음 전환을 시작하지 않는다 */
	private long busyUntil;

	public RaidMixer(Songs songs) {
		this.songs = songs;
	}

	public synchronized void seal() {
		if (mode != Mode.SEAL) {
			mode = Mode.SEAL;
			phase = target = -1;
			replace(songs.seal(), true);
		}
	}

	/** 단계는 올라가기만 한다. 진행 중이면 다음 마디 경계에서 바뀐다. */
	public synchronized void fight(int stage) {
		int wanted = Math.clamp(stage, 0, songs.phases().length - 1);
		if (mode == Mode.FIGHT) {
			target = Math.max(target, wanted);
		} else if (mode != Mode.END) {
			mode = Mode.FIGHT;
			clock = busyUntil = 0;
			phase = target = wanted;
			song = replace(songs.phases()[wanted], true);
		}
	}

	/** 결과가 나왔다: 승리·패배 곡을 한 번 */
	public synchronized void ending(boolean huntersWin) {
		if (mode != Mode.END) {
			mode = Mode.END;
			replace(huntersWin ? songs.victory() : songs.defeat(), false);
		}
	}

	/** 결과 없이 끝났다(무효·대기실 복귀): 1초 동안 줄인다 */
	public synchronized void stop() {
		if (mode != Mode.END) {
			mode = Mode.END;
			fadeAll(RATE);
		}
	}

	public synchronized int phase() {
		return phase;
	}

	public synchronized boolean finished() {
		return mode == Mode.END && voices.isEmpty();
	}

	private Voice replace(short[] pcm, boolean loop) {
		fadeAll(DECLICK);
		Voice voice = new Voice(pcm, loop, 0, FULL);
		voices.add(voice);
		return voice;
	}

	private void fadeAll(int frames) {
		for (Voice voice : voices) {
			float from = voice.gain.at(voice.age);
			voice.fade(frames, age -> from * (1F - (float) age / frames));
		}
	}

	private void bar() {
		if (target <= phase || clock < busyUntil) {
			return;
		}
		int at = (int) (clock % (songs.phases()[target].length / 2));
		int enter = target == phase + 1 ? ENTER : 0;
		if (enter > 0) {
			short[] shift = songs.shifts()[phase];
			voices.add(new Voice(shift, false, 0, age -> SHIFT_GAIN));
			song.fade(BAR, RaidMixer::duck);
			busyUntil = clock + shift.length / 2;
		} else {
			song.fade(CROSSFADE, age -> (float) Math.cos(quarter(age)));
			busyUntil = clock + CROSSFADE;
		}
		// 새 곡은 소리 없이 같은 자리에서 함께 돌다가 제 시각에 커진다
		song = new Voice(songs.phases()[target], true, at,
				age -> age < enter ? 0F : age >= enter + CROSSFADE ? 1F : (float) Math.sin(quarter(age - enter)));
		voices.add(song);
		phase = target;
	}

	private static double quarter(int age) {
		return Math.PI / 2 * age / CROSSFADE;
	}

	private static float duck(int age) {
		int i = 1;
		while (i < DUCK.length - 1 && age >= DUCK_AT[i]) {
			i++;
		}
		return DUCK[i - 1] + (DUCK[i] - DUCK[i - 1]) * (age - DUCK_AT[i - 1]) / (DUCK_AT[i] - DUCK_AT[i - 1]);
	}

	/** out을 다음 소리로 가득 채운다(없으면 무음) */
	public synchronized void mix(short[] out) {
		for (int i = 0; i < out.length; i += 2) {
			if (mode == Mode.FIGHT) {
				if (clock % BAR == 0) {
					bar();
				}
				clock++;
			}
			float left = 0;
			float right = 0;
			for (int v = voices.size() - 1; v >= 0; v--) {
				Voice voice = voices.get(v);
				if (voice.over()) {
					voices.remove(v);
					continue;
				}
				float gain = voice.gain.at(voice.age);
				left += voice.pcm[2 * voice.frame] * gain;
				right += voice.pcm[2 * voice.frame + 1] * gain;
				if (voice.age < Integer.MAX_VALUE - 1) {
					voice.age++;
				}
				if (++voice.frame == voice.pcm.length / 2 && voice.loop) {
					voice.frame = 0;
				}
			}
			out[i] = sample(left);
			out[i + 1] = sample(right);
		}
		voices.removeIf(Voice::over);
	}

	private static short sample(float value) {
		return (short) Math.clamp(Math.round(value), Short.MIN_VALUE, Short.MAX_VALUE);
	}
}
