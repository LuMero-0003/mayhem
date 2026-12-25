package com.mayhem.client.raid;

import java.util.ArrayList;
import java.util.List;

/**
 * 보스전 BGM을 한 줄기로 섞는다. 곡마다 소리를 따로 틀면 시작이 tick(0.05초) 단위로 어긋나므로, 전환을 샘플 단위로 직접 계산한다.
 * 규격: design/music/siege_giant/v2/README.md (120 BPM, 한 마디 = 2초).
 * 요청은 게임 스레드, {@link #mix}는 소리 스레드에서 부른다.
 */
public final class RaidMixer {
	public static final int RATE = 44100;
	/** 한 마디의 프레임 수 */
	public static final int BAR = RATE * 2;
	private static final int BEAT = RATE / 2;
	/**
	 * 페이즈가 바뀔 때(2026-12-26 사용자가 들어 보고 고름): 앞 곡은 전환음 아래로 OUT 동안 사라지고, 새 곡은 ENTER 뒤에 곡의 끝자락부터
	 * RISE 동안 커지며 들어와 한 마디 뒤 언제나 첫 마디가 된다. 앞 곡의 위치에서 이으면 자리에 따라 전환음과 화음이 부딪혔다.
	 */
	private static final int OUT = BAR;
	private static final int ENTER = RATE;
	private static final int RISE = RATE * 3 / 2;
	/** 다음 전환까지 */
	private static final int SETTLE = BAR * 2;
	private static final float PHASE_GAIN = 0.81F;
	private static final float SHIFT_GAIN = 0.66F;
	/** 봉인·결전 곡이 들어오고 그 앞 곡이 나가는 길이 */
	private static final int START = RATE * 3;
	/** 결과가 나오거나 무효가 됐을 때 앞 곡이 나가는 길이, 승리·패배 곡이 들어오는 길이 */
	private static final int LEAVE = RATE * 2;
	private static final int ENDING_IN = RATE / 2;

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

	private final Songs songs;
	private final List<Voice> voices = new ArrayList<>();
	private Mode mode = Mode.IDLE;
	/** 결전이 시작된 뒤 섞은 프레임(박자를 센다) */
	private long clock;
	private int phase = -1;
	private int target = -1;
	private Voice song;
	/** 앞 전환이 끝나는 시각. 그 전에는 다음 전환을 시작하지 않는다 */
	private long busyUntil;

	public RaidMixer(Songs songs) {
		this.songs = songs;
	}

	public synchronized void seal() {
		if (mode != Mode.SEAL) {
			mode = Mode.SEAL;
			phase = target = -1;
			replace(songs.seal(), true, 1F, START, START);
		}
	}

	/** 단계는 올라가기만 한다. 진행 중이면 다음 박자에서 바뀐다. */
	public synchronized void fight(int stage) {
		int wanted = Math.clamp(stage, 0, songs.phases().length - 1);
		if (mode == Mode.FIGHT) {
			target = Math.max(target, wanted);
		} else if (mode != Mode.END) {
			mode = Mode.FIGHT;
			clock = 0;
			busyUntil = START;
			phase = target = wanted;
			song = replace(songs.phases()[wanted], true, PHASE_GAIN, START, START);
		}
	}

	/** 결과가 나왔다: 승리·패배 곡을 한 번 */
	public synchronized void ending(boolean huntersWin) {
		if (mode != Mode.END) {
			mode = Mode.END;
			replace(huntersWin ? songs.victory() : songs.defeat(), false, 1F, LEAVE, ENDING_IN);
		}
	}

	/** 결과 없이 끝났다(무효·대기실 복귀): 줄이며 끝낸다 */
	public synchronized void stop() {
		if (mode != Mode.END) {
			mode = Mode.END;
			fadeAll(LEAVE);
		}
	}

	public synchronized int phase() {
		return phase;
	}

	public synchronized boolean finished() {
		return mode == Mode.END && voices.isEmpty();
	}

	private Voice replace(short[] pcm, boolean loop, float gain, int out, int in) {
		fadeAll(out);
		Voice voice = new Voice(pcm, loop, 0, age -> gain * rise(age, in));
		voices.add(voice);
		return voice;
	}

	private void fadeAll(int frames) {
		for (Voice voice : voices) {
			float from = voice.gain.at(voice.age);
			voice.fade(frames, age -> from * fall(age, frames));
		}
	}

	private void beat() {
		if (target <= phase || clock < busyUntil) {
			return;
		}
		short[] next = songs.phases()[target];
		voices.add(new Voice(songs.shifts()[target - 1], false, 0, age -> SHIFT_GAIN));
		song.fade(OUT, age -> PHASE_GAIN * fall(age, OUT));
		song = new Voice(next, true, next.length / 2 - BAR, age -> PHASE_GAIN * rise(Math.max(0, age - ENTER), RISE));
		voices.add(song);
		busyUntil = clock + SETTLE;
		phase = target;
	}

	/** 커지는 게인. {@link #fall}과 함께 걸면 전체 크기가 일정하고, 처음과 끝이 완만하다 */
	private static float rise(int age, int frames) {
		if (age >= frames) {
			return 1F;
		}
		double u = (double) age / frames;
		return (float) Math.sin(Math.PI / 2 * u * u * (3 - 2 * u));
	}

	private static float fall(int age, int frames) {
		return rise(frames - age, frames);
	}

	/** out을 다음 소리로 가득 채운다(없으면 무음) */
	public synchronized void mix(short[] out) {
		for (int i = 0; i < out.length; i += 2) {
			if (mode == Mode.FIGHT) {
				if (clock % BEAT == 0) {
					beat();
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
