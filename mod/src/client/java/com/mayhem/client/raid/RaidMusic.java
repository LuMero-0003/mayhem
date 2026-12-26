package com.mayhem.client.raid;

import com.mayhem.Mayhem;
import com.mayhem.client.mixin.SoundEngineAccessor;
import com.mayhem.client.mixin.SoundManagerAccessor;
import com.mayhem.network.GameResultPayload;
import com.mayhem.network.RaidStatePayload;
import com.mayhem.raid.RaidPhase;
import com.mojang.blaze3d.audio.Channel;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.sounds.SoundSource;
import org.jspecify.annotations.Nullable;
import org.lwjgl.BufferUtils;

/**
 * 보스전 BGM. 보스마다 {@code sounds/music/raid/<보스>/}의 seal·phase_1~3·shift_12·shift_23·victory·defeat.ogg를 쓰고
 * (phase_1이 없으면 음악 없음, 페이즈가 둘인 보스는 phase_3·shift_23이 없음), {@link RaidMixer}가 한 줄기로 섞은 소리 하나만 튼다.
 */
public final class RaidMusic {
	private static final Identifier EVENT = Mayhem.id("music.raid");
	/** 소리 엔진은 버퍼 4개를 미리 채운다. 짧을수록 전환 요청이 빨리 반영된다(0.1초 × 4) */
	private static final int CHUNK = RaidMixer.RATE / 10;
	private static final int PUMP_MS = 40;
	private static final int RETRY_TICKS = 20;
	/** 소리 장치가 없어 재생이 나아가지 않아도 끝난 음악은 정리한다 */
	private static final int END_TICKS = 20 * 15;

	private static @Nullable Identifier boss;
	private static @Nullable CompletableFuture<@Nullable RaidMixer> loading;
	private static @Nullable RaidMixer mixer;
	private static @Nullable Sound sound;
	private static int sinceStart;
	private static boolean wasAudible;
	private static @Nullable ClientLevel level;
	private static int ended;
	private static int interruptions;
	private static @Nullable ScheduledExecutorService pump;

	private RaidMusic() {
	}

	public static boolean playing() {
		return mixer != null;
	}

	/** 지금 나오는 전투 곡(0~2). 전투 곡이 아니면 -1 */
	public static int phase() {
		return mixer == null ? -1 : mixer.phase();
	}

	/** 소리 엔진이 실제로 재생 중인지 */
	public static boolean audible(Minecraft minecraft) {
		return sound != null && minecraft.getSoundManager().isActive(sound);
	}

	/** 이번 곡들에서 저절로 멈춰 다시 튼 횟수(차원 이동 제외, 0이면 끊긴 적 없음) */
	public static int interruptions() {
		return interruptions;
	}

	public static void tick(Minecraft minecraft, RaidStatePayload state) {
		RaidPhase phase = state.phase();
		boolean wanted = phase == RaidPhase.SEAL || phase.fighting();
		// 맵을 놓는 동안 미리 푼다
		if ((wanted || phase == RaidPhase.JOBS || phase == RaidPhase.BUILD) && state.boss().id().isPresent() && !state.boss().id().get().equals(boss)) {
			reset();
			Identifier id = state.boss().id().get();
			boss = id;
			ResourceManager resources = minecraft.getResourceManager();
			loading = CompletableFuture.supplyAsync(() -> load(resources, id));
		}
		if (loading != null && loading.isDone() && wanted) {
			mixer = loading.join();
			loading = null;
			if (mixer != null) {
				minecraft.getMusicManager().stopPlaying();
			}
		}
		if (mixer == null) {
			if (!state.active()) {
				reset();
			}
			return;
		}
		if (phase == RaidPhase.SEAL) {
			mixer.seal();
			ended = 0;
		} else if (phase.fighting()) {
			mixer.fight(state.boss().stage());
		} else if (!state.active()) {
			mixer.stop();
			ended++;
		}
		if (mixer.finished() || ended > END_TICKS) {
			reset();
			return;
		}
		// 바닐라는 차원을 옮길 때 모든 소리를 끈다. 그때와 소리 엔진이 다시 시작될 때(장치 변경·리소스 다시 불러오기) 멈춘 자리에서 바로 이어
		// 튼다. 틀어도 나오지 않으면 잠시 뒤에 다시 해 본다
		boolean moved = minecraft.level != level;
		level = minecraft.level;
		boolean audible = audible(minecraft);
		if (++sinceStart >= RETRY_TICKS && !audible || !audible && wasAudible) {
			if (sound != null && !moved) {
				interruptions++;
				Mayhem.LOGGER.debug("Raid music stopped, playing on");
			}
			play(minecraft, mixer);
			audible = audible(minecraft);
		}
		wasAudible = audible;
	}

	/** 게임 결과. 결과 패킷은 보스전 상태가 꺼지기 전에 온다 */
	public static void result(GameResultPayload result) {
		if (mixer != null && result.boss().isPresent()) {
			String name = result.boss().get().name();
			mixer.ending(result.players().stream().noneMatch(entry -> entry.winner() && entry.name().equals(name)));
		}
	}

	public static void reset() {
		silence();
		boss = null;
		loading = null;
		mixer = null;
		sinceStart = RETRY_TICKS;
		wasAudible = false;
		level = null;
		ended = 0;
		interruptions = 0;
	}

	private static void silence() {
		if (pump != null) {
			pump.shutdownNow();
			pump = null;
		}
		if (sound != null) {
			Minecraft.getInstance().getSoundManager().stop(sound);
			sound = null;
		}
	}

	private static void play(Minecraft minecraft, RaidMixer mixer) {
		silence();
		sinceStart = 0;
		sound = new Sound(mixer);
		minecraft.getSoundManager().play(sound);
		var engine = ((SoundManagerAccessor) minecraft.getSoundManager()).mayhem$soundEngine();
		ChannelAccess.ChannelHandle handle = ((SoundEngineAccessor) engine).mayhem$channels().get(sound);
		if (handle != null) {
			// 바닐라는 클라이언트 tick마다 버퍼를 채워, 화면이 잠깐 멈추면 짧은 버퍼가 비어 음악이 끊긴다. 화면과 별개로 채운다.
			pump = Executors.newSingleThreadScheduledExecutor(task -> {
				Thread thread = new Thread(task, "Mayhem raid music");
				thread.setDaemon(true);
				return thread;
			});
			pump.scheduleAtFixedRate(() -> handle.execute(Channel::updateStream), PUMP_MS, PUMP_MS, TimeUnit.MILLISECONDS);
		}
	}

	private static @Nullable RaidMixer load(ResourceManager resources, Identifier boss) {
		if (resources.getResource(file(boss, "phase_1")).isEmpty()) {
			return null;
		}
		try {
			int count = resources.getResource(file(boss, "phase_3")).isPresent() ? 3 : 2;
			short[][] phases = new short[count][];
			short[][] shifts = new short[count - 1][];
			for (int i = 0; i < count; i++) {
				phases[i] = decode(resources, file(boss, "phase_" + (i + 1)));
				if (i > 0) {
					shifts[i - 1] = decode(resources, file(boss, "shift_" + i + (i + 1)));
				}
			}
			return new RaidMixer(new RaidMixer.Songs(decode(resources, file(boss, "seal")), phases, shifts,
					decode(resources, file(boss, "victory")), decode(resources, file(boss, "defeat"))));
		} catch (IOException | RuntimeException e) {
			Mayhem.LOGGER.error("Failed to load raid music of {}", boss, e);
			return null;
		}
	}

	public static Identifier file(Identifier boss, String song) {
		return boss.withPath("sounds/music/raid/" + boss.getPath() + "/" + song + ".ogg");
	}

	/** 44.1kHz 스테레오 OGG를 통째로 푼다 */
	public static short[] decode(ResourceManager resources, Identifier file) throws IOException {
		try (InputStream in = resources.open(file); JOrbisAudioStream ogg = new JOrbisAudioStream(in)) {
			AudioFormat format = ogg.getFormat();
			if (format.getChannels() != 2 || (int) format.getSampleRate() != RaidMixer.RATE) {
				throw new IOException(file + " must be 44.1 kHz stereo, is " + format);
			}
			short[][] pcm = {new short[RaidMixer.BAR * 8]};
			int[] size = {0};
			boolean more = true;
			while (more) {
				more = ogg.readChunk(value -> {
					if (size[0] == pcm[0].length) {
						pcm[0] = Arrays.copyOf(pcm[0], pcm[0].length * 2);
					}
					pcm[0][size[0]++] = (short) Math.clamp(Math.round(value * 32767F), Short.MIN_VALUE, Short.MAX_VALUE);
				});
			}
			return Arrays.copyOf(pcm[0], size[0]);
		}
	}

	private static final class Sound extends AbstractSoundInstance {
		private final RaidMixer mixer;

		private Sound(RaidMixer mixer) {
			super(EVENT, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
			this.mixer = mixer;
			relative = true;
			attenuation = Attenuation.NONE;
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}

		@Override
		public CompletableFuture<AudioStream> getAudioStream(SoundBufferLibrary library, Identifier id, boolean repeat) {
			return CompletableFuture.completedFuture(new Stream(mixer));
		}
	}

	private record Stream(RaidMixer mixer) implements AudioStream {
		private static final AudioFormat FORMAT = new AudioFormat(RaidMixer.RATE, 16, 2, true, false);

		@Override
		public AudioFormat getFormat() {
			return FORMAT;
		}

		/** 엔진이 달라는 1초 대신 짧게 준다 */
		@Override
		public @Nullable ByteBuffer read(int size) {
			if (mixer.finished()) {
				return null;
			}
			short[] pcm = new short[CHUNK * 2];
			mixer.mix(pcm);
			ByteBuffer buffer = BufferUtils.createByteBuffer(pcm.length * 2);
			buffer.asShortBuffer().put(pcm);
			return buffer;
		}

		@Override
		public void close() {
		}
	}
}
