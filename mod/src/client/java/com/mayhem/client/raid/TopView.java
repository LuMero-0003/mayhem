package com.mayhem.client.raid;

import com.mayhem.network.BossInputPayload;
import com.mayhem.network.BossSkillPayload;
import com.mayhem.raid.BossFlight;
import com.mayhem.raid.BossGuard;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * 보스가 된 플레이어의 탑뷰: 방향이 고정된 카메라, 풀린 커서, 화면 기준 이동.
 * 서버로는 커서가 가리키는 지점과 누름만 보낸다.
 */
public final class TopView {
	/** 카메라가 보는 방향(북쪽이 화면 위) */
	public static final float YAW = 180;
	public static final float PITCH = 60;
	private static final double MIN_HEIGHT = 22;
	private static final double MAX_HEIGHT = 40;
	private static final double START_HEIGHT = 30;
	/** 커서 광선은 보스 머리 위 이 높이부터 살핀다(카메라가 절벽 속에 있을 때) */
	private static final double RAY_TOP = 9;
	private static final double FAR = 80;

	/** 나는 동안 전장을 넓게 보는 높이 */
	private static final double FLIGHT_HEIGHT = 60;

	private static double height = START_HEIGHT;
	private static double shownHeight = START_HEIGHT;
	/** 카메라가 몸 대신 focus를 보는 정도(0~1)와 그 직전 값 */
	private static double away;
	private static double awayBefore;
	private static Vec3 focus = Vec3.ZERO;
	private static boolean on;
	private static CameraType before = CameraType.FIRST_PERSON;
	private static boolean sentAttacking;
	private static int ticks;
	private static com.mayhem.raid.@Nullable BossAction lastAction;
	private static boolean held;
	/** 몸은 돌리지 못해도 걸을 수는 있는 공격 */
	private static boolean walking;

	private TopView() {
	}

	public static void register() {
		ClientTickEvents.START_CLIENT_TICK.register(TopView::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((listener, minecraft) -> minecraft.execute(() -> leave(minecraft)));
	}

	/** 내가 보스인가(화면이 열려 있어도 카메라는 탑뷰 그대로) */
	public static boolean boss() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player != null && BossGuard.isBoss(player) && !player.isSpectator();
	}

	/** 보스로 조작 중인가: 화면(채팅·메뉴)이 열려 있지 않고 컷씬도 아니다 */
	public static boolean active() {
		return boss() && !Cutscenes.playing() && Minecraft.getInstance().gui.screen() == null;
	}

	private static void enter(Minecraft minecraft) {
		on = true;
		before = Cutscenes.chosen(minecraft.options);
		height = START_HEIGHT;
		shownHeight = START_HEIGHT;
		if (minecraft.gui.screen() == null) {
			minecraft.mouseHandler.releaseMouse();
		}
	}

	private static void leave(Minecraft minecraft) {
		if (!on) {
			return;
		}
		on = false;
		away = 0;
		awayBefore = 0;
		held = false;
		sentAttacking = false;
		minecraft.options.setCameraType(before);
		if (minecraft.player != null && minecraft.gui.screen() == null) {
			minecraft.mouseHandler.grabMouse();
		}
	}

	private static void tick(Minecraft minecraft) {
		if (!boss()) {
			leave(minecraft);
			return;
		}
		if (!on) {
			enter(minecraft);
		}
		// F5로 바꿔도 되돌린다: 3인칭이라야 자기 몸이 보이고 손·조준점이 사라진다
		minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
		LocalPlayer player = minecraft.player;
		BossFlight flight = player.getAttached(BossFlight.STATE);
		if (flight != null) {
			focus = flight.focus();
		}
		awayBefore = away;
		away = Math.clamp(away + (flight != null ? 0.1 : -0.1), 0, 1);
		shownHeight += ((flight != null ? Math.max(height, FLIGHT_HEIGHT) : height) - shownHeight) * (flight != null || away > 0 ? 0.2 : 0.4);
		ticks++;
		com.mayhem.raid.BossAction action = player.getAttached(com.mayhem.raid.BossBody.ACTION);
		held = action != null && action.holdsFacing(player.level().getGameTime());
		walking = action != null && action.walk() > 0;
		if (action != lastAction) {
			lastAction = action;
			if (held()) {
				// 걷거나 뛰던 힘으로 미끄러지지 않고 바로 멈춘다
				player.setDeltaMovement(0, player.getDeltaMovement().y, 0);
			}
		}
		boolean attacking = active() && minecraft.isWindowActive() && minecraft.options.keyAttack.isDown();
		if (active()) {
			// 다른 화면이나 창을 오가다 커서가 잡혀 있으면 놓는다
			minecraft.mouseHandler.releaseMouse();
			player.setSprinting(false);
			Vec3 cursor = cursor(minecraft);
			// 공격 방향은 시전할 때 정해지므로 끝날 때까지 몸을 돌리지 않는다. 봉인 중에는 아예
			if (!held) {
				face(player, cursor);
			}
			if (ticks % 2 == 0 || attacking != sentAttacking) {
				send(cursor, attacking);
			}
		} else if (sentAttacking) {
			send(player.position(), false);
		}
	}

	private static void send(Vec3 at, boolean attacking) {
		sentAttacking = attacking;
		if (ClientPlayNetworking.canSend(BossInputPayload.TYPE)) {
			ClientPlayNetworking.send(new BossInputPayload(at.x, at.y, at.z, attacking));
		}
	}

	/** 액티브 키 */
	public static void skill(int slot) {
		if (slot < jumpSlot()) {
			use(slot);
		}
	}

	/** 점프 키: 보스는 점프하는 대신 점프 스킬을 쓴다 */
	public static void jump() {
		if (jumpSlot() >= 0) {
			use(jumpSlot());
		}
	}

	/** 점프 스킬은 언제나 마지막 칸 */
	static int jumpSlot() {
		return RaidHud.state().me().skills().size() - 1;
	}

	private static void use(int slot) {
		if (active() && ClientPlayNetworking.canSend(BossSkillPayload.TYPE)) {
			Vec3 at = cursor(Minecraft.getInstance());
			ClientPlayNetworking.send(new BossSkillPayload(slot, at.x, at.y, at.z));
		}
	}

	/** 봉인·공격 중이라 움직이는 키를 무시한다 */
	public static boolean held() {
		return held && !walking && boss();
	}

	public static void zoom(double scroll) {
		height = Math.clamp(height - Math.signum(scroll) * 2, MIN_HEIGHT, MAX_HEIGHT);
	}

	/** 마지막으로 보낸 누름 상태(테스트용) */
	public static boolean attacking() {
		return sentAttacking;
	}

	private static void face(LocalPlayer player, Vec3 cursor) {
		double dx = cursor.x - player.getX();
		double dz = cursor.z - player.getZ();
		if (dx * dx + dz * dz > 0.25) {
			float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
			player.setYRot(player.getYRot() + Mth.wrapDegrees(yaw - player.getYRot()));
		}
		player.setXRot(0);
	}

	/** 카메라가 있을 곳. 벽에 막혀 당겨지지 않는다. */
	public static Vec3 cameraAt(Vec3 feet, float partialTicks) {
		double rad = Math.toRadians(PITCH);
		return feet.lerp(focus, Mth.smoothstep((float) Mth.lerp(partialTicks, awayBefore, away))).add(0, shownHeight, shownHeight / Math.tan(rad));
	}

	/** 화면 기준 입력(왼쪽, 앞)을 보스가 보는 방향 기준으로 바꾼다 */
	public static Vec2 turn(Vec2 input, float bodyYaw) {
		double rad = Math.toRadians(YAW - bodyYaw);
		float cos = (float) Math.cos(rad);
		float sin = (float) Math.sin(rad);
		return new Vec2(input.x * cos - input.y * sin, input.y * cos + input.x * sin);
	}

	/** 조준하는 바닥의 높이: 나는 동안에는 몸이 아니라 전장 */
	private static double floor(LocalPlayer player) {
		BossFlight flight = player.getAttached(BossFlight.STATE);
		return flight == null ? player.getY() : flight.focus().y;
	}

	/** 카메라에서 커서를 지나는 방향 */
	static Vec3 ray(Minecraft minecraft) {
		Camera camera = minecraft.gameRenderer.mainCamera();
		double x = 2 * minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()) / minecraft.getWindow().getGuiScaledWidth() - 1;
		double y = 1 - 2 * minecraft.mouseHandler.getScaledYPos(minecraft.getWindow()) / minecraft.getWindow().getGuiScaledHeight();
		double tan = Math.tan(Math.toRadians(camera.getFov()) / 2);
		double aspect = (double) minecraft.getWindow().getWidth() / minecraft.getWindow().getHeight();
		return vec(camera.forwardVector()).add(vec(camera.leftVector()).scale(-x * tan * aspect)).add(vec(camera.upVector()).scale(y * tan));
	}

	/** 커서가 가리키는 지점: 전투맵 블록과 만나는 곳, 없으면 발 높이의 평면 */
	public static Vec3 cursor(Minecraft minecraft) {
		LocalPlayer player = minecraft.player;
		Camera camera = minecraft.gameRenderer.mainCamera();
		Vec3 ray = ray(minecraft);
		Vec3 from = camera.position();
		double floor = floor(player);
		Vec3 plane = atHeight(from, ray, floor);
		if (plane == null) {
			// 시야각이 넓으면 화면 위쪽은 지평선 너머다: 그 방향의 먼 바닥
			return new Vec3(from.x, floor, from.z).add(ray.multiply(1, 0, 1).normalize().scale(FAR));
		}
		Vec3 top = from.y > floor + RAY_TOP ? atHeight(from, ray, floor + RAY_TOP) : from;
		Vec3 end = atHeight(from, ray, floor - RAY_TOP);
		if (end == null) {
			return plane;
		}
		// 화면에서 걷어 낸 기둥은 커서도 지나간다
		BlockHitResult hit = BlockGetter.traverseBlocks(top, end, minecraft.level, (level, pos) -> Cutaway.hides(pos) ? null
				: level.clipWithInteractionOverride(top, end, pos, level.getBlockState(pos).getCollisionShape(level, pos, CollisionContext.of(player)), level.getBlockState(pos)), level -> null);
		return hit != null && !hit.isInside() ? hit.getLocation() : plane;
	}

	/** 월드의 한 점이 화면(GUI 좌표) 어디에 보이는지. 카메라 뒤면 null. {@link #cursor}의 반대 */
	public static @Nullable Vec2 onScreen(Minecraft minecraft, Vec3 at) {
		Camera camera = minecraft.gameRenderer.mainCamera();
		Vec3 to = at.subtract(camera.position());
		double depth = to.dot(vec(camera.forwardVector()));
		if (depth < 0.1) {
			return null;
		}
		double tan = Math.tan(Math.toRadians(camera.getFov()) / 2) * depth;
		double aspect = (double) minecraft.getWindow().getWidth() / minecraft.getWindow().getHeight();
		double x = -to.dot(vec(camera.leftVector())) / (tan * aspect);
		double y = to.dot(vec(camera.upVector())) / tan;
		return new Vec2((float) ((x + 1) / 2 * minecraft.getWindow().getGuiScaledWidth()), (float) ((1 - y) / 2 * minecraft.getWindow().getGuiScaledHeight()));
	}

	/** 테스트용: 커서가 가리키는 지점을 다시 화면으로 옮겼을 때의 어긋남(GUI 픽셀) */
	public static double roundTrip(Minecraft minecraft) {
		Vec2 back = onScreen(minecraft, cursor(minecraft));
		return back == null ? Double.MAX_VALUE : Math.hypot(back.x - minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()),
				back.y - minecraft.mouseHandler.getScaledYPos(minecraft.getWindow()));
	}

	private static @Nullable Vec3 atHeight(Vec3 from, Vec3 ray, double y) {
		double t = (y - from.y) / ray.y;
		return ray.y < -1e-3 && t >= 0 && t < 400 ? from.add(ray.scale(t)) : null;
	}

	private static Vec3 vec(Vector3fc v) {
		return new Vec3(v.x(), v.y(), v.z());
	}
}
