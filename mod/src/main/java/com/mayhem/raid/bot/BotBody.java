package com.mayhem.raid.bot;

import com.mayhem.raid.BossGuard;
import io.netty.channel.ChannelHandler;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/** 서버 안에서 연결을 흉내 낸 플레이어 하나. 클라이언트가 하던 일(받은 속도로 움직이기, 걷기, 부활 누르기)을 대신한다. */
public final class BotBody {
	private final String name;
	private ServerPlayer player;
	private EmbeddedChannel channel;
	private Vec3 velocity = Vec3.ZERO;
	private Vec3 way = Vec3.ZERO;
	private boolean sprint;
	private boolean jump;
	private int age;
	/** 무엇을 몇 번 했는지(자동 대전의 표) */
	private final Map<String, Integer> notes = new TreeMap<>();

	public BotBody(String name) {
		this.name = name;
	}

	public String name() {
		return name;
	}

	public UUID id() {
		return UUIDUtil.createOfflinePlayerUUID(name);
	}

	public boolean online() {
		return player != null;
	}

	public ServerPlayer player() {
		return player;
	}

	public int age() {
		return age;
	}

	/** 지금 무엇을 하는지(점검 도구의 기록). 켜지 않으면 빈칸 */
	public static boolean trace;
	private String state = "";

	void state(String now) {
		state = now;
	}

	public String state() {
		return state;
	}

	void note(String what) {
		notes.merge(what, 1, Integer::sum);
	}

	/** 지금까지의 기록을 꺼내고 비운다 */
	public Map<String, Integer> notes() {
		Map<String, Integer> taken = Map.copyOf(notes);
		notes.clear();
		return taken;
	}

	public Vec3 velocity() {
		return velocity;
	}

	public void join(ServerLevel level) {
		MinecraftServer server = level.getServer();
		var profile = UUIDUtil.createOfflineProfile(name);
		player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		channel = new EmbeddedChannel(new ChannelHandler[] {connection});
		velocity = Vec3.ZERO;
		server.getPlayerList().placeNewPlayer(connection, player, CommonListenerCookie.createInitial(profile, false));
	}

	public void leave(String why) {
		player.connection.onDisconnect(new DisconnectionDetails(Component.literal(why)));
		player = null;
	}

	/** 이미 접속해 있는 플레이어의 시선을 다룬다(시험용) */
	void bind(ServerPlayer other) {
		player = other;
	}

	/** 이번 tick에 걸어갈 방향(수평). 0이면 서 있는다 */
	void walk(Vec3 way, boolean sprint) {
		this.way = way.multiply(1, 0, 1);
		this.sprint = sprint;
	}

	void jump() {
		jump = true;
	}

	/** 매 tick 한 번. moves가 false면 서 있기만 한다(위치를 테스트가 정하는 봇) */
	public void tick(boolean moves) {
		if (player == null) {
			return;
		}
		// 부활하면 다른 플레이어 객체가 된다
		ServerPlayer current = player.level().getServer().getPlayerList().getPlayer(player.getUUID());
		if (current == null) {
			player = null;
			return;
		}
		player = current;
		for (Object packet = channel.readOutbound(); packet != null; packet = channel.readOutbound()) {
			if (packet instanceof ClientboundSetEntityMotionPacket motion && motion.id() == player.getId()) {
				velocity = motion.movement();
			}
			ReferenceCountUtil.release(packet);
		}
		if (player.isDeadOrDying()) {
			velocity = Vec3.ZERO;
			way = Vec3.ZERO;
			player.connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
			return;
		}
		// 클라이언트의 차원 이동 완료 응답을 대신한다. 없으면 다른 차원에서 계속 무적이다
		if (player.isChangingDimension()) {
			player.hasChangedDimension();
		}
		if (++age % 10 == 0) {
			player.level().getChunkSource().move(player);
		}
		Vec3 before = player.position();
		boolean ground = player.onGround();
		double push = player.getDeltaMovement().length() + 0.2;
		player.doTick();
		if (moves && !player.isSpectator() && !player.isPassenger()) {
			// 서버가 제 속도와 중력으로 옮긴 만큼은 되돌린다: 바닐라도 접속한 플레이어의 자리를 이렇게 돌려놓는다
			if (player.position().distanceTo(before) <= push) {
				player.setPos(before);
				player.setOnGround(ground);
			}
			move();
		} else {
			velocity = Vec3.ZERO;
		}
		way = Vec3.ZERO;
		jump = false;
	}

	/** 바닐라 걷기와 같게: 입력을 더하고, 옮기고, 마찰과 중력 */
	private void move() {
		boolean ground = player.onGround();
		// 마찰은 옮기기 전의 땅으로: 뛰거나 날려진 첫 tick은 땅에서 느려진다
		boolean stood = ground;
		boolean boss = BossGuard.isBoss(player);
		boolean moving = way.lengthSqr() > 1.0E-4;
		boolean run = moving && sprint && !boss && ground && !player.isUsingItem() && player.getFoodData().getFoodLevel() > 6;
		if (run != player.isSprinting() && (ground || !moving)) {
			player.setSprinting(run);
		}
		if (moving) {
			double push = ground ? player.getAttributeValue(Attributes.MOVEMENT_SPEED) * 0.98 : 0.0255;
			velocity = velocity.add(way.normalize().scale(push * (player.isUsingItem() ? 0.2 : 1)));
		}
		if (ground && !boss && (jump || moving && player.horizontalCollision)) {
			velocity = new Vec3(velocity.x, Math.max(velocity.y, player.getAttributeValue(Attributes.JUMP_STRENGTH)), velocity.z);
			if (player.isSprinting()) {
				// 달리며 뛰면 앞으로 더 나간다(바닐라)
				velocity = velocity.add(way.normalize().scale(0.2));
			}
		}
		Vec3 before = player.position();
		player.move(MoverType.PLAYER, velocity);
		Vec3 moved = player.position().subtract(before);
		player.setKnownMovement(moved);
		player.checkMovementStatistics(moved.x, moved.y, moved.z);
		ground = player.onGround();
		player.updateFallDistanceAndCheckFallDamageForClientControlledEntity(moved, ground);
		double friction = stood ? 0.546 : 0.91;
		var floating = player.getEffect(MobEffects.LEVITATION);
		double fall = floating != null ? velocity.y + (0.05 * (floating.getAmplifier() + 1) - velocity.y) * 0.2
				: ground && velocity.y < 0 ? 0 : velocity.y;
		velocity = new Vec3(velocity.x * friction, floating != null ? fall : (fall - player.getAttributeValue(Attributes.GRAVITY)) * 0.98, velocity.z * friction);
	}

	/** 이 지점을 본다 */
	void look(Vec3 at) {
		Vec3 to = at.subtract(player.getEyePosition());
		face((float) Math.toDegrees(Math.atan2(-to.x, to.z)), (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())));
	}

	void face(float yaw, float pitch) {
		player.setYRot(Mth.wrapDegrees(yaw));
		player.setYHeadRot(player.getYRot());
		player.setXRot(Math.clamp(pitch, -90, 90));
	}
}
