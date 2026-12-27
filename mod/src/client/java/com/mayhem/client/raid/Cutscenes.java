package com.mayhem.client.raid;

import com.mayhem.client.ui.MayhemUi;
import com.mayhem.network.RaidCutscenePayload;
import com.mayhem.raid.BossBody;
import com.mayhem.raid.RaidCutscenes.Kind;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 보스전 컷씬: 카메라를 보스 둘레로 옮기고 위아래 검은 띠와 제목만 남긴다. 그동안 조작은 모두 무시한다.
 * 보스도 토벌대도 같은 장면을 본다.
 */
public final class Cutscenes {
	/** 원래 카메라와 이어지는 시간 */
	private static final float BLEND = 10;
	/** 띠가 들어오고 나가는 시간 */
	private static final float BARS = 7;
	/** 전투맵이 다 불러와지기를 기다리는 한도 */
	private static final int WAIT_TICKS = 200;
	/** 이보다 멀면 전투맵에 있지 않다 */
	private static final double NEAR = 160;
	/** 둘레가 기둥에 막혔으면 이만큼씩 돌려 본다 */
	private static final float[] TURNS = {0, 35, -35, 70, -70, 110, -110, 150, -150, 180};

	/** 보스 앞을 0도로 하는 카메라 자리: 각도, 거리, 높이, 바라보는 높이, 흔들림 */
	private record Shot(float angle, float distance, float height, float look, float shake) {
	}

	public record View(Vec3 position, float yaw, float pitch) {
	}

	private static @Nullable RaidCutscenePayload pending;
	private static int waited;
	private static @Nullable RaidCutscenePayload scene;
	private static @Nullable ClientLevel level;
	private static int age;
	private static float turn;
	/** 머리가 갈라지는 장면은 앞에서 봐야 하므로 이 각도 넘게 돌아가지 않는다 */
	private static final float SPLIT_TURN = 45;
	private static boolean asking;

	private Cutscenes() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(RaidCutscenePayload.TYPE, (payload, context) -> receive(context.client(), payload));
		ClientTickEvents.START_CLIENT_TICK.register(Cutscenes::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((listener, minecraft) -> minecraft.execute(Cutscenes::reset));
	}

	private static void receive(Minecraft minecraft, RaidCutscenePayload payload) {
		pending = payload;
		waited = 0;
		begin(minecraft);
	}

	private static void reset() {
		pending = null;
		scene = null;
		level = null;
		BossSounds.stopScene(Minecraft.getInstance());
	}

	public static boolean playing() {
		return scene != null;
	}

	/** 곧 시작하거나 나오는 중(결과 화면은 그 뒤에 연다) */
	public static boolean busy() {
		return scene != null || pending != null;
	}

	/** 나오는 컷씬(테스트용) */
	public static @Nullable Kind kind() {
		return scene == null ? null : scene.kind();
	}

	/** 컷씬이 3인칭으로 바꿔 보이기 전에 사용자가 고른 시점 */
	static CameraType chosen(Options options) {
		asking = true;
		try {
			return options.getCameraType();
		} finally {
			asking = false;
		}
	}

	/** 1인칭 손이 숨고 자기 몸이 보이게 */
	public static boolean forcesThirdPerson() {
		return scene != null && !asking;
	}

	private static void tick(Minecraft minecraft) {
		if (minecraft.isPaused()) {
			return;
		}
		if (scene != null && (++age >= scene.kind().ticks || minecraft.level != level || minecraft.player == null)) {
			if (minecraft.level != level) {
				BossSounds.stopScene(minecraft);
			}
			scene = null;
		}
		if (pending != null) {
			begin(minecraft);
			if (pending != null && ++waited > WAIT_TICKS) {
				pending = null;
			}
		}
	}

	private static void begin(Minecraft minecraft) {
		if (minecraft.level == null || minecraft.player == null || minecraft.gui.screen() instanceof LevelLoadingScreen
				|| minecraft.player.position().distanceTo(pending.at()) > NEAR
				|| !minecraft.level.hasChunkAt(BlockPos.containing(pending.at()))) {
			return;
		}
		scene = pending;
		pending = null;
		level = minecraft.level;
		age = 0;
		turn = clearTurn();
		BossSounds.scene(minecraft, scene.boss(), sound(minecraft.level));
	}

	private static String sound(ClientLevel level) {
		return switch (scene.kind()) {
			case INTRO -> "scene_intro";
			case UNSEAL -> "scene_unseal";
			// 단계는 컷씬보다 먼저 동기화된다
			case SHIFT -> "scene_shift_" + (1 + level.players().stream().mapToInt(player -> player.getAttachedOrElse(BossBody.STAGE, 0)).max().orElse(1));
			case HUNTERS_WIN -> "scene_boss_defeat";
			case BOSS_WIN -> "scene_boss_win";
		};
	}

	/** 장면 내내 보스가 가려지지 않는 방향. 없으면 가장 덜 가리는 방향 */
	private static float clearTurn() {
		float best = 0;
		int fewest = Integer.MAX_VALUE;
		for (float candidate : TURNS) {
			if (splits() && Math.abs(candidate) > SPLIT_TURN) {
				continue;
			}
			int blocked = 0;
			for (int t = 0; t <= scene.kind().ticks; t += 8) {
				Shot shot = shot(scene.kind(), t);
				Vec3 focus = scene.at().add(0, shot.look(), 0);
				if (clip(focus, place(shot, candidate)) != null) {
					blocked++;
				}
			}
			if (blocked < fewest) {
				fewest = blocked;
				best = candidate;
			}
		}
		return best;
	}

	private static Vec3 place(Shot shot, float turned) {
		return scene.at().add(Vec3.directionFromRotation(0, scene.yaw() + shot.angle() + turned).scale(shot.distance())).add(0, shot.height(), 0);
	}

	private static @Nullable Vec3 clip(Vec3 from, Vec3 to) {
		BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
				Minecraft.getInstance().player));
		return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : null;
	}

	private static Shot shot(Kind kind, float t) {
		return switch (kind) {
			// 투기장을 훑은 뒤 봉인된 거인에게 다가간다
			case INTRO -> t < 52
					? between(new Shot(150, 34, 24, 5, 0), new Shot(80, 27, 21, 5, 0), smooth(t / 52))
					: between(new Shot(24, 19, 3.5F, 5, 0), new Shot(-6, 14, 4.5F, 5.5F, 0), smooth((t - 52) / 56));
			// 사슬이 끊기고(16) 일어서서 포효(32~62)
			case UNSEAL -> {
				Shot shot = between(new Shot(18, 14, 3, 5, 0), new Shot(-4, 19, 3.5F, 7.5F, 0), smooth((t - 12) / 26));
				yield shake(shot, 0.35F * fade(t, 16, 10) + 0.28F * hold(t, 34, 62));
			}
			case SHIFT -> {
				if (splits()) {
					yield splitting(t);
				}
				Shot shot = between(new Shot(40, 22, 9, 6, 0), new Shot(-12, 16, 4, 7, 0), smooth(t / 66));
				yield shake(shot, 0.45F * fade(t, 0, 12) + 0.2F * hold(t, 6, 58));
			}
			// 무릎(6)과 붕괴(44)
			case HUNTERS_WIN -> {
				Shot shot = between(new Shot(30, 17, 4, 7, 0), new Shot(-25, 19, 7, 2.5F, 0), smooth(t / 100));
				yield shake(shot, 0.2F * fade(t, 6, 8) + 0.55F * fade(t, 44, 16));
			}
			case BOSS_WIN -> {
				Shot shot = between(new Shot(-25, 20, 2.5F, 6, 0), new Shot(10, 16, 1.8F, 8, 0), smooth(t / 80));
				yield shake(shot, 0.3F * hold(t, 18, 72));
			}
		};
	}

	private static boolean splits() {
		return scene.kind() == Kind.SHIFT && scene.boss().equals(com.mayhem.raid.boss.DragonSounds.BOSS);
	}

	/** 드래곤의 머리가 갈라지는 장면: 쳐든 머리를 올려다보다가 갈라질 때 다가가고, 두 머리가 내려오면 물러난다 */
	private static Shot splitting(float t) {
		Shot raised = new Shot(10, 15.5F, 4.5F, 9.8F, 0);
		Shot close = new Shot(-3, 14, 8, 10.5F, 0);
		int split = com.mayhem.raid.boss.DragonRig.SPLIT_AT;
		int grown = com.mayhem.raid.boss.DragonRig.GROWN_AT;
		Shot shot = t < split ? between(new Shot(22, 17, 7, 6, 0), raised, smooth(t / 18))
				: t < grown ? between(raised, close, smooth((t - split) / 24)) : between(close, new Shot(-10, 17, 4, 7, 0), smooth((t - grown) / 10));
		return shake(shot, 0.25F * fade(t, 0, 10) + 0.5F * fade(t, split, 12) + 0.22F * hold(t, grown + 4, 78));
	}

	private static Shot between(Shot a, Shot b, float k) {
		return new Shot(Mth.lerp(k, a.angle, b.angle), Mth.lerp(k, a.distance, b.distance), Mth.lerp(k, a.height, b.height),
				Mth.lerp(k, a.look, b.look), 0);
	}

	private static Shot shake(Shot shot, float amount) {
		return new Shot(shot.angle, shot.distance, shot.height, shot.look, amount);
	}

	/** start에서 1, length 동안 사라진다 */
	private static float fade(float t, float start, float length) {
		return t < start ? 0 : Math.max(0, 1 - (t - start) / length);
	}

	private static float hold(float t, float start, float end) {
		return smooth((t - start) / 5) * (1 - smooth((t - end + 8) / 8));
	}

	private static float smooth(float x) {
		float k = Math.clamp(x, 0F, 1F);
		return k * k * (3 - 2 * k);
	}

	/** 원래 카메라 자리에서 컷씬 자리로. 컷씬이 아니면 null */
	public static @Nullable View view(Vec3 position, float yaw, float pitch, float partialTick) {
		if (scene == null || level != Minecraft.getInstance().level) {
			return null;
		}
		Kind kind = scene.kind();
		float t = Math.min(kind.ticks, age + partialTick);
		Shot shot = shot(kind, t);
		Vec3 focus = scene.at().add(0, shot.look(), 0);
		Vec3 at = place(shot, turn);
		Vec3 hit = clip(focus, at);
		if (hit != null) {
			at = focus.add(hit.subtract(focus).scale(0.94));
		}
		Vec3 look = focus.subtract(at);
		float toYaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z)) + shot.shake() * 2 * Mth.sin(t * 2.9F);
		float toPitch = (float) -Math.toDegrees(Math.atan2(look.y, Math.hypot(look.x, look.z))) + shot.shake() * 2 * Mth.sin(t * 3.7F + 1);
		at = at.add(0, shot.shake() * 0.4 * Mth.sin(t * 3.3F), 0);
		float in = kind == Kind.UNSEAL || kind == Kind.SHIFT ? smooth(t / BLEND) : 1;
		float out = kind.ending() ? 1 : smooth((kind.ticks - t) / BLEND);
		float k = Math.min(in, out);
		return new View(position.lerp(at, k), Mth.rotLerp(k, yaw, toYaw), Mth.lerp(k, pitch, toPitch));
	}

	/** 컷씬 동안 누른 키는 끝난 뒤에 몰아서 실행되지 않게 버린다 */
	public static void drainKeys(Options options) {
		for (KeyMapping key : options.keyMappings) {
			while (key.consumeClick()) {
				// 버린다
			}
		}
	}

	/** HUD 대신: 검은 띠, 제목 */
	public static void draw(GuiGraphicsExtractor g) {
		Minecraft minecraft = Minecraft.getInstance();
		RaidCutscenePayload now = scene;
		Kind kind = now.kind();
		float t = age + minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		int width = g.guiWidth();
		int height = g.guiHeight();
		float bars = smooth(t / BARS) * (kind.ending() ? 1 : smooth((kind.ticks - t) / BARS));
		int bar = Math.round(height * 0.11F * bars);
		g.fill(0, 0, width, bar, 0xFF000000);
		g.fill(0, height - bar, width, height, 0xFF000000);
		// 화면이 바로 바뀌는 장면은 어둠에서 시작한다
		float dark = kind == Kind.INTRO || kind.ending() ? 1 - smooth(t / 9) : 0;
		if (dark > 0.01F) {
			g.fill(0, 0, width, height, Math.round(255 * dark) << 24);
		}
		Component boss = RaidHud.bossName(now.boss());
		Component player = Component.translatable("mayhem.raid.cutscene.player", now.name());
		switch (kind) {
			case INTRO -> title(g, minecraft.font, boss, player, MayhemUi.GOLD, t, 58, 104);
			case UNSEAL -> title(g, minecraft.font, Component.translatable("mayhem.raid.unsealed.title"), boss, MayhemUi.GOLD, t, 34, 66);
			// 짧게 지나가므로 글자를 넣지 않는다
			case SHIFT -> {
			}
			case HUNTERS_WIN -> title(g, minecraft.font, Component.translatable("mayhem.raid.cutscene.hunters_win"), boss, MayhemUi.GOLD, t, 56,
					1000);
			case BOSS_WIN -> title(g, minecraft.font, Component.translatable("mayhem.raid.cutscene.boss_win"), player, MayhemUi.DANGER, t, 24,
					1000);
		}
	}

	/** 아래 띠 바로 위의 큰 제목과 작은 부제. from에 나타나 to에 사라진다 */
	private static void title(GuiGraphicsExtractor g, Font font, Component title, Component sub, int color, float t, float from, float to) {
		float k = smooth((t - from) / 8) * (1 - smooth((t - to) / 6));
		int alpha = Math.round(255 * k);
		if (alpha < 8) {
			return;
		}
		int x = g.guiWidth() / 2;
		int y = Math.round(g.guiHeight() * 0.71F);
		int half = Math.round((font.width(title) * 1.5F + 24) * k);
		g.fill(x - half, y + 30, x + half, y + 31, alpha << 24 | color & 0xFFFFFF);
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(3, 3);
		g.centeredText(font, title, 0, 0, alpha << 24 | color & 0xFFFFFF);
		g.pose().popMatrix();
		g.centeredText(font, sub, x, y + 36, alpha << 24 | 0xF2F2F2);
	}
}
