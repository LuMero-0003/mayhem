package com.mayhem.client.raid;

import com.mayhem.raid.BossAction;
import com.mayhem.raid.BossBody;
import com.mayhem.raid.BossFlight;
import com.mayhem.raid.BossParts;
import com.mayhem.raid.BossRig;
import com.mayhem.raid.boss.DragonSounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 화면의 모습에 맞춰 클라이언트가 스스로 내는 보스 소리: 모델이 발을 딛는 순간의 발소리, 드러난 핵의 울림, 컷씬.
 * 소리 이벤트는 {@code raid.<보스>.<이름>}이고 없는 것은 내지 않는다. 공격 소리는 서버가 낸다.
 */
public final class BossSounds {
	/** 발소리가 들리는 거리 = 16칸 × 이 값 */
	private static final float STEP_LOUD = 4;
	private static final float STEP_MIN_SPEED = 0.25F;
	/** 핵의 높이 */
	private static final double CORE = 5.5;
	private static final int RETRY_TICKS = 20;

	/** 보스의 엔티티 id → 지금까지 디딘 걸음 */
	private static final Map<Integer, Integer> STEPS = new HashMap<>();
	private static @Nullable ClientLevel level;
	private static @Nullable Hum hum;
	private static int sinceHum;
	private static final List<SoundInstance> SCENE = new ArrayList<>();
	/** 아직 나오지 않은 겹 → 남은 tick */
	private static final Map<Identifier, Integer> SCENE_LATE = new HashMap<>();

	private BossSounds() {
	}

	public static void tick(Minecraft minecraft) {
		if (minecraft.level != level) {
			level = minecraft.level;
			STEPS.clear();
			hum = null;
			sinceHum = RETRY_TICKS;
		}
		if (level == null || minecraft.isPaused()) {
			return;
		}
		sinceHum++;
		SCENE_LATE.entrySet().removeIf(late -> {
			if (late.setValue(late.getValue() - 1) > 1) {
				return false;
			}
			sceneSound(minecraft, late.getKey());
			return true;
		});
		for (Player player : level.players()) {
			Identifier boss = player.getAttached(BossBody.BOSS);
			if (boss == null) {
				STEPS.remove(player.getId());
				continue;
			}
			step(minecraft, player, boss);
			if (bareCore(player) && sinceHum >= RETRY_TICKS && (hum == null || hum.isStopped() || !minecraft.getSoundManager().isActive(hum))) {
				Identifier id = event(boss, "core_hum");
				if (exists(minecraft, id)) {
					sinceHum = 0;
					hum = new Hum(id, player);
					minecraft.getSoundManager().play(hum);
				}
			}
		}
	}

	private static void step(Minecraft minecraft, Player player, Identifier boss) {
		BossRig rig = BossParts.rig(player);
		float flap = rig == null ? 0 : rig.flapTicks(player.getAttachedOrElse(BossBody.STAGE, 0));
		if (flap > 0) {
			flap(minecraft, player, boss, Mth.floor(player.tickCount / flap - 0.75F));
			return;
		}
		int now = rig == null ? 0 : Mth.floor(player.walkAnimation.position() * rig.stride() / Mth.PI);
		Integer before = STEPS.put(player.getId(), now);
		BossAction action = player.getAttached(BossBody.ACTION);
		if (before == null || before == now || !player.onGround() || player.walkAnimation.speed() < STEP_MIN_SPEED
				|| action != null && action.walk() == 0 && action.holdsFacing(player.level().getGameTime())) {
			return;
		}
		// 전용 음원에 바닐라의 묵직한 발소리를 겹친다
		for (String name : new String[] {"step", "step_low"}) {
			at(minecraft, player, event(boss, name));
		}
	}

	/** 떠 있는 보스: 날개를 내려칠 때마다. 하늘을 날거나 쓰러져 있으면 내지 않는다 */
	private static void flap(Minecraft minecraft, Player player, Identifier boss, int now) {
		Integer before = STEPS.put(player.getId(), now);
		BossAction action = player.getAttached(BossBody.ACTION);
		boolean down = action != null && switch (action.name()) {
			case BossAction.DEATH, BossAction.TRIUMPH -> true;
			case BossAction.STUN, BossAction.SHIFT -> action.holdsFacing(player.level().getGameTime());
			default -> false;
		};
		if (before != null && before != now && !down && !BossFlight.flying(player)) {
			at(minecraft, player, event(boss, "flap"));
		}
	}

	private static void at(Minecraft minecraft, Player player, Identifier id) {
		if (exists(minecraft, id)) {
			minecraft.getSoundManager().play(new SimpleSoundInstance(id, SoundSource.PLAYERS, STEP_LOUD, 1F, SoundInstance.createUnseededRandom(),
					false, 0, SoundInstance.Attenuation.LINEAR, player.getX(), player.getY(), player.getZ(), false));
		}
	}

	/** 마지막 단계에서 핵이 드러나 있고, 컷씬의 소리가 그것을 대신하지 않는 동안 */
	private static boolean bareCore(Player player) {
		BossAction action = player.getAttached(BossBody.ACTION);
		int last = RaidHud.state().boss().marks().size();
		if (last == 0 || player.isRemoved() || !player.hasAttached(BossBody.BOSS) || player.getAttachedOrElse(BossBody.STAGE, 0) < last) {
			return false;
		}
		return action == null || switch (action.name()) {
			case BossAction.DEATH, BossAction.TRIUMPH -> false;
			case BossAction.SHIFT -> !action.holdsFacing(player.level().getGameTime());
			default -> true;
		};
	}

	/** 컷씬의 소리 하나를 처음부터 끝까지. 카메라가 보스에게서 떨어져 움직이므로 방향 없이 튼다 */
	static void scene(Minecraft minecraft, Identifier boss, String name) {
		stopScene(minecraft);
		Identifier id = event(boss, name);
		if (exists(minecraft, id)) {
			sceneSound(minecraft, id);
			return;
		}
		// 바닐라 음원을 겹친 보스
		int[] delays = boss.equals(DragonSounds.BOSS) ? DragonSounds.delays(name) : new int[0];
		for (int i = 0; i < delays.length; i++) {
			if (delays[i] == 0) {
				sceneSound(minecraft, DragonSounds.event(name, i));
			} else {
				SCENE_LATE.put(DragonSounds.event(name, i), delays[i]);
			}
		}
	}

	private static void sceneSound(Minecraft minecraft, Identifier id) {
		SoundInstance sound = new SimpleSoundInstance(id, SoundSource.PLAYERS, 1F, 1F, SoundInstance.createUnseededRandom(), false, 0,
				SoundInstance.Attenuation.NONE, 0, 0, 0, true);
		SCENE.add(sound);
		minecraft.getSoundManager().play(sound);
	}

	static void stopScene(Minecraft minecraft) {
		SCENE.forEach(minecraft.getSoundManager()::stop);
		SCENE.clear();
		SCENE_LATE.clear();
	}

	private static Identifier event(Identifier boss, String name) {
		return boss.withPath("raid." + boss.getPath() + "." + name);
	}

	private static boolean exists(Minecraft minecraft, Identifier id) {
		return minecraft.getSoundManager().getSoundEvent(id) != null;
	}

	/** 끊김 없이 반복하며 보스를 따라간다 */
	private static final class Hum extends AbstractSoundInstance implements TickableSoundInstance {
		private static final float FADE = 1 / 20F;
		private final Player player;
		/** 이어서 조용했던 tick. 서버 시각이 보정되면 전환이 끝났다가 잠깐 되돌아가므로 바로 멈추지 않는다 */
		private int silent;

		private Hum(Identifier id, Player player) {
			super(id, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
			this.player = player;
			looping = true;
			volume = 0;
			follow();
		}

		private void follow() {
			Vec3 at = player.position();
			x = at.x;
			y = at.y + CORE;
			z = at.z;
		}

		@Override
		public void tick() {
			follow();
			volume = Math.clamp(volume + (bareCore(player) ? FADE : -FADE), 0F, 1F);
			silent = volume > 0 ? 0 : silent + 1;
		}

		@Override
		public boolean isStopped() {
			return silent > RETRY_TICKS;
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}
	}
}
