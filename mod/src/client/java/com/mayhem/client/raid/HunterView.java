package com.mayhem.client.raid;

import com.mayhem.augment.ModAttributes;
import com.mayhem.client.SkillAimClient;
import com.mayhem.combat.Archery;
import com.mayhem.combat.Ballistics;
import com.mayhem.combat.MagicMissile;
import com.mayhem.item.KeraunosItem;
import com.mayhem.item.StaffItem;
import com.mayhem.network.RaidStatePayload;
import com.mayhem.raid.BossFlight;
import com.mayhem.raid.BossGuard;
import com.mayhem.raid.BossParts;
import com.mayhem.raid.boss.DragonCrystal;
import com.mayhem.raid.boss.DragonSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.EggItem;
import net.minecraft.world.item.EnderpearlItem;
import net.minecraft.world.item.ExperienceBottleItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SnowballItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.WindChargeItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 토벌자의 탑뷰(2026-12-27): 보스전 전장에서 F5의 정면 카메라 대신, 내 캐릭터가 잘 보이는 거리에서 내려다본다. 방향은 보스 탑뷰와 같다(북쪽이 위).
 * 조작은 바닐라 그대로 두고 시선만 커서에 맞춘다: 공격·사용·스킬은 모두 시선으로 정해지므로 서버는 달라지는 것이 없다.
 * <ul>
 * <li>커서가 적을 가리키면 그 부위를, 아니면 커서 방향의 사거리 안 적을 본다(근접).</li>
 * <li>활·지팡이·던지는 것은 커서 지점에 떨어지도록 낙차를 보정한다({@link Ballistics}). 높이가 다른 적은 블록에 가리지 않은 부분을 노린다.</li>
 * <li>블록을 들었거나 커서가 상자에 있으면 그 블록을, 지점 지정 스킬을 조준 중이면 그 지점을 본다. 그 밖에는 수평.</li>
 * </ul>
 */
public final class HunterView {
	private static final double MIN = 6;
	private static final double MAX = 42;
	private static final double START = 14;
	/** 드래곤의 기둥(높이 14) 꼭대기에 있는 수정까지 보이는 거리 */
	private static final double START_CRYSTALS = 36;
	/** 그 거리에서 화면 가운데를 나보다 북쪽으로 옮기는 칸 수: 높은 것은 화면 위로 밀려나므로 남북의 수정이 고르게 보이게 */
	private static final double NORTH = 4;
	/** 화면 가운데에 두는 높이(발에서) */
	private static final double MIDDLE = 1.2;
	/** 커서 방향에서 이만큼 벗어난 적까지 때린다 */
	private static final double ASSIST = Math.cos(Math.toRadians(45));
	private static final int VEIL = 8;
	private static final float STRAIGHT = 90;
	/** 몇 tick 앞까지 미리 보는지 */
	private static final double AHEAD = 6;

	private static double distance = START;
	/** 이 거리를 정한 보스: 보스가 바뀌면 처음 거리로 */
	private static Optional<Identifier> boss = Optional.empty();
	private static double shown = START;
	private static double shownBefore = START;
	private static double north;
	private static float pitch = TopView.PITCH;
	private static float pitchBefore = TopView.PITCH;
	private static boolean was;
	private static int veiled;

	/** 던지는 힘·중력·바닐라가 위로 들어 던지는 각도 */
	private record Shot(double speed, double gravity, boolean thrown, float lift) {
		/** 눈보다 이만큼 아래에서 나간다 */
		double below() {
			return gravity == 0 && !thrown ? 0.15 : 0.1;
		}
	}

	/** 커서가 가리킨 대상: 겨눌 곳과 몸(보스는 부위를 겨누므로 null) */
	private record Target(Vec3 aim, @Nullable AABB body) {
	}

	private HunterView() {
	}

	public static void register() {
		ClientTickEvents.START_CLIENT_TICK.register(HunterView::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((listener, minecraft) -> minecraft.execute(() -> {
			was = false;
			boss = Optional.empty();
			distance = START;
			north = 0;
		}));
	}

	/** 토벌자가 탑뷰를 켰는가. 컷씬 동안에는 카메라 종류가 달라져 거짓이다 */
	public static boolean on() {
		Minecraft minecraft = Minecraft.getInstance();
		LocalPlayer player = minecraft.player;
		RaidStatePayload state = RaidHud.state();
		return player != null && state.phase().inArena() && state.me().role() == RaidStatePayload.Role.HUNTER && !BossGuard.isBoss(player)
				&& !player.isSpectator() && player.isAlive() && minecraft.options.getCameraType() == CameraType.THIRD_PERSON_FRONT;
	}

	public static boolean aiming() {
		return on() && !Cutscenes.playing() && Minecraft.getInstance().gui.screen() == null;
	}

	public static void zoom(double scroll) {
		distance = Math.clamp(distance - Math.signum(scroll) * (distance > 16 ? 2 : 1), MIN, MAX);
	}

	/** 피해 숫자의 크기: 멀리서 볼수록 크게 */
	public static float numbers() {
		return (float) Math.clamp(shown / 5.5, 2, 5);
	}

	private static void tick(Minecraft minecraft) {
		if (!on()) {
			if (was) {
				was = false;
				veiled = 0;
				if (minecraft.player != null && minecraft.gui.screen() == null) {
					minecraft.mouseHandler.grabMouse();
				}
			}
			return;
		}
		LocalPlayer player = minecraft.player;
		if (!RaidHud.state().boss().id().equals(boss)) {
			boss = RaidHud.state().boss().id();
			distance = boss.equals(Optional.of(DragonSounds.BOSS)) ? START_CRYSTALS : START;
			north = distance == START_CRYSTALS ? NORTH / START_CRYSTALS : 0;
		}
		Vec3 middle = player.position().add(0, MIDDLE, 0);
		List<Vec3> body = body(player);
		float free = freePitch(player, body);
		double room = room(player, body, free, distance);
		if (!was) {
			was = true;
			pitch = free;
			shown = room;
			player.sendOverlayMessage(Component.translatable("mayhem.raid.view.zoom"));
			if (minecraft.gui.screen() == null) {
				minecraft.mouseHandler.releaseMouse();
			}
		}
		pitchBefore = pitch;
		shownBefore = shown;
		// 가리면 빨리 올라가고, 트이면 천천히 내려온다
		pitch += (free - pitch) * (free > pitch ? 0.45F : 0.12F);
		shown += (room - shown) * 0.4;
		veiled = covered(minecraft, middle) ? VEIL : Math.max(0, veiled - 1);
		if (aiming()) {
			minecraft.mouseHandler.releaseMouse();
			face(minecraft, player, false);
		}
	}

	// ---- 카메라 ----

	/** 나에게서 카메라까지, 거리 1당 */
	private static Vec3 away(float pitch) {
		double rad = Math.toRadians(pitch);
		return new Vec3(0, Math.sin(rad), Math.cos(rad) - north);
	}

	/** 가려지면 안 되는 곳: 머리·발·양옆과, 지금 움직이는 쪽으로 조금 앞(기둥 뒤로 들어가기 전에 미리 올라간다) */
	private static List<Vec3> body(LocalPlayer player) {
		Vec3 feet = player.position();
		List<Vec3> points = new ArrayList<>(List.of(feet.add(0, player.getBbHeight() - 0.05, 0), feet.add(0, 0.25, 0), feet.add(0.5, 1, 0), feet.add(-0.5, 1, 0)));
		Vec3 middle = feet.add(0, 1, 0);
		// 벽에 붙어 서면 옆 지점이 벽 속이다
		points.removeIf(point -> blocked(player, middle, point));
		points.add(middle);
		Vec3 ahead = middle.add(feet.subtract(player.xo, player.yo, player.zo).multiply(AHEAD, 0, AHEAD));
		if (!blocked(player, middle, ahead)) {
			points.add(ahead);
		}
		return points;
	}

	private static boolean blocked(LocalPlayer player, Vec3 from, Vec3 to) {
		return player.level().clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS;
	}

	/** 기둥이나 벽이 몸 어디든 가리면 안 가릴 때까지 위로, 끝내 가리면(지붕 아래) 가장 트인 각도 */
	private static float freePitch(LocalPlayer player, List<Vec3> body) {
		float best = TopView.PITCH;
		double most = 0;
		for (float angle = TopView.PITCH; angle <= STRAIGHT; angle += 3) {
			double room = room(player, body, angle, distance);
			if (room >= distance) {
				return angle;
			}
			if (room > most + 0.5) {
				most = room;
				best = angle;
			}
		}
		return best;
	}

	/** 몸의 모든 지점이 보이는 거리 */
	private static double room(LocalPlayer player, List<Vec3> body, float angle, double wanted) {
		double room = wanted;
		for (Vec3 point : body) {
			HitResult hit = player.level().clip(new ClipContext(point, point.add(away(angle).scale(wanted)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
			if (hit.getType() != HitResult.Type.MISS) {
				room = Math.min(room, Math.max(2, hit.getLocation().distanceTo(point) - 0.3));
			}
		}
		return room;
	}

	public static float cameraPitch(float partial) {
		return Mth.lerp(partial, pitchBefore, pitch);
	}

	public static Vec3 cameraAt(Vec3 feet, float partial) {
		return feet.add(0, MIDDLE, 0).add(away(cameraPitch(partial)).scale(Mth.lerp(partial, shownBefore, shown)));
	}

	/** 보스가 카메라와 나 사이에 있는가 */
	private static boolean covered(Minecraft minecraft, Vec3 middle) {
		Vec3 from = middle.add(away(pitch).scale(shown));
		return minecraft.level.players().stream().filter(BossGuard::isBoss)
				.anyMatch(boss -> BossParts.bounds(boss).contains(from) || BossParts.clip(boss, from, middle, 0.5) != null);
	}

	/** 나를 가린 보스는 비쳐 보이게 그린다 */
	static boolean veils() {
		return veiled > 0 && on();
	}

	/** 화면의 이 칸(HUD) 뒤에 커서나 부술 수정이 있는가 */
	static boolean behind(int x, int y, int width, int height) {
		if (!aiming()) {
			return false;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (within(new Vec2((float) minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()), (float) minecraft.mouseHandler.getScaledYPos(minecraft.getWindow())), x, y, width, height)) {
			return true;
		}
		for (DragonCrystal crystal : minecraft.level.getEntitiesOfClass(DragonCrystal.class, minecraft.player.getBoundingBox().inflate(32))) {
			if (within(TopView.onScreen(minecraft, crystal.getBoundingBox().getCenter()), x, y, width, height)) {
				return true;
			}
		}
		return false;
	}

	private static boolean within(@Nullable Vec2 at, int x, int y, int width, int height) {
		return at != null && at.x >= x && at.x < x + width && at.y >= y && at.y < y + height;
	}

	// ---- 조준 ----

	/** 스킬을 쓰기 직전: 든 무기와 상관없이 커서의 적이나 커서 방향을 보고 서버에 알린다 */
	public static void beforeSkill() {
		Minecraft minecraft = Minecraft.getInstance();
		if (aiming()) {
			face(minecraft, minecraft.player, true);
			sendLook();
		}
	}

	/** 다음 이동 패킷을 기다리지 않고 지금 시선을 알린다 */
	public static void sendLook() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (on()) {
			player.connection.send(new ServerboundMovePlayerPacket.Rot(player.getYRot(), player.getXRot(), player.onGround(), player.horizontalCollision));
		}
	}

	private static void face(Minecraft minecraft, LocalPlayer player, boolean skill) {
		Vec3 cursor = TopView.cursor(minecraft);
		Vec3 eye = player.getEyePosition();
		if (SkillAimClient.active()) {
			look(player, eye, cursor);
			return;
		}
		Target target = under(minecraft, player, cursor);
		Vec3 enemy = target == null ? null : target.aim();
		Shot shot = skill ? null : shot(player);
		if (enemy != null && shot == null && !skill && enemy.distanceTo(eye) > player.entityInteractionRange() + BossParts.CORE_REACH) {
			enemy = null;
		}
		Vec3 inside = cursor.add(TopView.ray(minecraft).normalize().scale(0.01));
		BlockPos block = BlockPos.containing(inside);
		boolean near = eye.distanceTo(cursor) <= player.blockInteractionRange();
		boolean container = near && !skill && player.level().getBlockState(block).getMenuProvider(player.level(), block) != null;
		if (enemy == null && container && !player.isUsingItem()) {
			look(player, eye, cursor);
		} else if (shot != null) {
			Vec3 at = enemy != null ? enemy : cursor;
			if (target != null && target.body() != null) {
				at = Ballistics.visible(player.level(), player, eye.add(0, -shot.below(), 0), target.body(), at, shot.speed(), shot.gravity(), shot.thrown());
			}
			shoot(player, eye, at, shot);
		} else if (enemy != null) {
			look(player, eye, enemy);
		} else if (near && !skill && building(player.getMainHandItem())) {
			look(player, eye, cursor);
		} else {
			Vec3 close = assist(player, eye, cursor);
			boolean placed = near && !skill && !com.mayhem.raid.Arena.unbreakable(player.level(), block, player.level().getBlockState(block)) && !player.level().getBlockState(block).isAir();
			if (close != null) {
				look(player, eye, close);
			} else if (placed) {
				look(player, eye, cursor);
			} else {
				look(player, eye, new Vec3(cursor.x, eye.y, cursor.z));
			}
		}
	}

	private static boolean building(ItemStack stack) {
		return stack.getItem() instanceof BlockItem || stack.getItem() instanceof BucketItem;
	}

	private static void look(LocalPlayer player, Vec3 eye, Vec3 at) {
		Vec3 to = at.subtract(eye);
		turn(player, to, (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())));
	}

	private static void shoot(LocalPlayer player, Vec3 eye, Vec3 at, Shot shot) {
		Vec3 to = at.subtract(eye).add(0, shot.below(), 0);
		turn(player, to, Ballistics.pitch(to.horizontalDistance(), to.y, shot.speed(), shot.gravity(), shot.thrown()) - shot.lift());
	}

	private static void turn(LocalPlayer player, Vec3 to, float pitch) {
		if (to.horizontalDistanceSqr() > 0.1) {
			float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
			player.setYRot(player.getYRot() + Mth.wrapDegrees(yaw - player.getYRot()));
		}
		player.setXRot(Math.clamp(pitch, -90, 90));
	}

	/** 커서가 가리키는 대상의 조준 지점: 보스는 닿은 부위, 나머지는 몸 가운데 */
	private static @Nullable Target under(Minecraft minecraft, LocalPlayer player, Vec3 cursor) {
		Vec3 from = minecraft.gameRenderer.mainCamera().position();
		Vec3 to = cursor.add(TopView.ray(minecraft).normalize().scale(0.5));
		Target best = null;
		double closest = Double.MAX_VALUE;
		for (Entity entity : player.level().getEntities(player, new AABB(from, to).inflate(12), HunterView::hittable)) {
			Vec3 at;
			Vec3 aim;
			if (entity instanceof Player boss && BossGuard.isBoss(boss)) {
				// 카메라와 나 사이로 비쳐 보이는 보스는 가리킨 것이 아니다
				BossParts.Hit hit = veiled > 0 ? null : BossParts.clip(boss, from, to, 0.1);
				at = hit == null ? null : hit.at();
				aim = at;
			} else {
				at = entity.getBoundingBox().inflate(0.25).clip(from, to).orElse(null);
				aim = entity.getBoundingBox().getCenter();
			}
			if (at != null && at.distanceTo(from) < closest) {
				closest = at.distanceTo(from);
				best = new Target(aim, entity instanceof Player ? null : entity.getBoundingBox());
			}
		}
		return best;
	}

	private static boolean hittable(Entity entity) {
		return entity.isPickable() && !entity.isSpectator() && !(entity instanceof Player player && BossFlight.hidden(player));
	}

	/** 커서 방향으로 사거리에 닿는 적 가운데 가장 가까운 것 */
	private static @Nullable Vec3 assist(LocalPlayer player, Vec3 eye, Vec3 cursor) {
		Vec3 flat = cursor.subtract(eye).multiply(1, 0, 1);
		if (flat.lengthSqr() < 0.1) {
			return null;
		}
		Vec3 way = flat.normalize();
		double reach = player.entityInteractionRange();
		Vec3 best = null;
		double closest = reach;
		for (Entity entity : player.level().getEntities(player, player.getBoundingBox().inflate(reach + 2), HunterView::enemy)) {
			AABB box = entity.getBoundingBox().deflate(0.05);
			Vec3 edge = clamp(box, eye);
			Vec3 wanted = eye.add(way.scale(Math.min(reach, edge.distanceTo(eye) + 0.5)));
			Vec3 at = clamp(box, wanted);
			Vec3 to = at.subtract(eye).multiply(1, 0, 1);
			double distance = edge.distanceTo(eye);
			if (distance < closest && (to.lengthSqr() < 0.1 || to.normalize().dot(way) >= ASSIST)) {
				closest = distance;
				best = at;
			}
		}
		return best;
	}

	private static Vec3 clamp(AABB box, Vec3 at) {
		return new Vec3(Math.clamp(at.x, box.minX, box.maxX), Math.clamp(at.y, box.minY, box.maxY), Math.clamp(at.z, box.minZ, box.maxZ));
	}

	private static boolean enemy(Entity entity) {
		return hittable(entity) && entity.isAttackable()
				&& (entity instanceof Player player ? BossGuard.isBoss(player) : !(entity instanceof OwnableEntity pet && pet.getOwnerReference() != null)
						&& !entity.hasAttached(com.mayhem.pet.Companion.ATTACHMENT));
	}

	/** 지금 든 것이 날아가는 무기면 그 힘. 근접 무기로도 쓰는 삼지창·케라우노스는 당기는 동안만 */
	private static @Nullable Shot shot(LocalPlayer player) {
		ItemStack stack = player.isUsingItem() ? player.getUseItem() : player.getMainHandItem();
		Item item = stack.getItem();
		if (item instanceof StaffItem) {
			return new Shot(MagicMissile.SPEED, 0, false, 0);
		}
		if (item instanceof BowItem || item instanceof CrossbowItem) {
			boolean applies = Archery.appliesTo(player, stack);
			double speed = (item instanceof BowItem ? 3 * draw(player, stack) : 3.15) * (1 + (applies ? player.getAttributeValue(Archery.SPEED) : 0));
			return new Shot(speed, Ballistics.ARROW * (1 - (applies ? player.getAttributeValue(Archery.GRAVITY) : 0)), false, 0);
		}
		if (player.isUsingItem() && (item instanceof TridentItem || item instanceof KeraunosItem)) {
			return new Shot(TridentItem.PROJECTILE_SHOOT_POWER * (1 + ModAttributes.value(player, ModAttributes.TRIDENT_SPEED)), Ballistics.ARROW, false, 0);
		}
		if (item instanceof SnowballItem || item instanceof EggItem || item instanceof EnderpearlItem) {
			return new Shot(SnowballItem.PROJECTILE_SHOOT_POWER, Ballistics.THROWN, true, 0);
		}
		if (item instanceof ThrowablePotionItem) {
			return new Shot(ThrowablePotionItem.PROJECTILE_SHOOT_POWER, Ballistics.POTION, true, -20);
		}
		if (item instanceof ExperienceBottleItem) {
			return new Shot(0.7, 0.07, true, -20);
		}
		return item instanceof WindChargeItem ? new Shot(WindChargeItem.PROJECTILE_SHOOT_POWER, 0, true, 0) : null;
	}

	/** 지금까지 당긴 정도. 당기고 있지 않으면 끝까지 당긴 것으로 본다 */
	private static double draw(LocalPlayer player, ItemStack bow) {
		float power = player.isUsingItem() ? BowItem.getPowerForTime((int) (player.getTicksUsingItem() / Archery.drawScale(player, bow))) : 1;
		return power < 0.1F ? 1 : power;
	}

	/** 달리며 뛸 때 밀리는 방향: 보는 쪽이 아니라 가는 쪽 */
	public static float heading(LocalPlayer player) {
		var input = player.input.getMoveVector();
		return player.getYRot() - (float) Math.toDegrees(Math.atan2(input.x, input.y));
	}
}
