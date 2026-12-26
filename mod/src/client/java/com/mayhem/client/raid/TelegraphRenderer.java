package com.mayhem.client.raid;

import com.mayhem.Mayhem;
import com.mayhem.network.TelegraphPayload;
import com.mayhem.raid.Telegraph;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * 보스 공격 예고를 바닥에 그린다. 서버 판정과 같은 함수로 1/4칸마다 안인지 확인해 칠하므로 보이는 범위가 곧 판정이다.
 * 칸은 판정 높이 안의 모든 바닥에 붙는다(계단·경사·쌓은 탑 위). 테두리는 바로 나타나고, 안쪽이 다 차오르는 순간이 타격이다.
 * 게임 정보이므로 화면 효과 끄기 설정과 상관없이 항상 그린다.
 */
public final class TelegraphRenderer {
	private static final Identifier WHITE = Mayhem.id("textures/fx/white.png");
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final double CELL = 0.25;
	/** 타격 순간 번쩍인 뒤 사라지는 시간 */
	private static final float AFTER = 4;
	/** 들리는 거리 = 16칸 × 음량, 한꺼번에 뜬 여러 예고는 한 번만 */
	private static final float WARN_LOUD = 3;
	private static final int WARN_GAP = 4;

	private record Cell(float x, float y, float z, float progress, boolean edge) {
	}

	private record Shown(Telegraph telegraph, List<Cell> cells, long start) {
	}

	private static final Map<Integer, Shown> SHOWN = new HashMap<>();
	private static long ticks;
	private static long warned = -WARN_GAP;

	private TelegraphRenderer() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(TelegraphPayload.TYPE, (payload, context) -> apply(payload));
		ClientPlayConnectionEvents.DISCONNECT.register((listener, minecraft) -> minecraft.execute(SHOWN::clear));
		ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
			if (!minecraft.isPaused()) {
				ticks++;
			}
			SHOWN.values().removeIf(shown -> minecraft.level == null || ticks - shown.start() > shown.telegraph().ticks() + AFTER);
			SHOWN.replaceAll((id, shown) -> follow(minecraft.level, shown));
		});
		LevelRenderEvents.COLLECT_SUBMITS.register(TelegraphRenderer::submit);
	}

	/** 화면에 떠 있는 예고 수(테스트용) */
	public static int count() {
		return SHOWN.size();
	}

	private static void apply(TelegraphPayload payload) {
		ClientLevel level = Minecraft.getInstance().level;
		if (payload.telegraph().isEmpty() || level == null) {
			SHOWN.remove(payload.id());
			return;
		}
		Telegraph telegraph = payload.telegraph().get();
		SHOWN.put(payload.id(), new Shown(telegraph, cells(level, telegraph), ticks));
		warn(telegraph.at());
	}

	/** 따라다니는 예고: 따라갈 몸이 움직였으면 그 자리의 바닥에 다시 맞춘다. 다 찬 뒤에는 그 자리에 남는다 */
	private static Shown follow(ClientLevel level, Shown shown) {
		Telegraph telegraph = shown.telegraph();
		Entity followed = followed(level, shown, 0);
		if (followed == null || followed.position().add(telegraph.offset()).distanceToSqr(telegraph.at()) < 0.01) {
			return shown;
		}
		Telegraph moved = telegraph.at(followed.position());
		return new Shown(moved, cells(level, moved), shown.start());
	}

	private static @Nullable Entity followed(ClientLevel level, Shown shown, float partial) {
		Telegraph telegraph = shown.telegraph();
		return telegraph.follow() < 0 || ticks - shown.start() + partial >= telegraph.ticks() ? null : level.getEntity(telegraph.follow());
	}

	/** 맞을 수 있는 토벌대에게만 */
	private static void warn(Vec3 at) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null || minecraft.player.isSpectator() || TopView.boss() || ticks - warned < WARN_GAP) {
			return;
		}
		warned = ticks;
		minecraft.getSoundManager().play(new SimpleSoundInstance(Mayhem.id("raid.telegraph"), SoundSource.PLAYERS, WARN_LOUD, 1F,
				SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.LINEAR, at.x, at.y, at.z, false));
	}

	private static List<Cell> cells(ClientLevel level, Telegraph t) {
		List<Cell> cells = new ArrayList<>();
		Vec3 at = t.at();
		double reach = t.reach();
		int minX = Mth.floor(at.x - reach);
		int maxX = Mth.floor(at.x + reach);
		int minZ = Mth.floor(at.z - reach);
		int maxZ = Mth.floor(at.z + reach);
		int side = (int) Math.round(1 / CELL);
		for (int bx = minX; bx <= maxX; bx++) {
			for (int bz = minZ; bz <= maxZ; bz++) {
				List<BlockPos> surfaces = null;
				for (int i = 0; i < side * side; i++) {
					double x = bx + (i % side + 0.5) * CELL;
					double z = bz + (i / side + 0.5) * CELL;
					double progress = t.progress(x, z);
					if (progress < 0) {
						continue;
					}
					if (surfaces == null) {
						surfaces = t.surfaces(level, bx, bz);
					}
					boolean edge = t.progress(x + CELL, z) < 0 || t.progress(x - CELL, z) < 0 || t.progress(x, z + CELL) < 0
							|| t.progress(x, z - CELL) < 0;
					for (BlockPos ground : surfaces) {
						VoxelShape shape = level.getBlockState(ground).getCollisionShape(level, ground);
						double top = shape.max(Direction.Axis.Y, x - bx, z - bz);
						if (!Double.isFinite(top)) {
							top = shape.max(Direction.Axis.Y);
						}
						if (!t.reaches(level, new Vec3(x, ground.getY() + top, z))) {
							continue;
						}
						cells.add(new Cell((float) (x - CELL / 2 - at.x), (float) (ground.getY() + top + 0.02 - at.y),
								(float) (z - CELL / 2 - at.z), (float) progress, edge));
					}
				}
			}
		}
		return cells;
	}

	private static void submit(LevelSubmitContext context) {
		if (SHOWN.isEmpty()) {
			return;
		}
		float partial = context.levelState().worldPartialTicks;
		Vec3 camera = context.levelState().cameraRenderState.pos;
		PoseStack poseStack = context.poseStack();
		for (Shown shown : SHOWN.values()) {
			Vec3 at = shown.telegraph().at();
			Entity followed = followed(Minecraft.getInstance().level, shown, partial);
			if (followed != null) {
				// 몸과 함께 매끄럽게. 높이는 칸을 맞춘 바닥 그대로
				Vec3 body = followed.getPosition(partial).add(shown.telegraph().offset());
				at = new Vec3(body.x, at.y, body.z);
			}
			float time = ticks - shown.start() + partial;
			poseStack.pushPose();
			poseStack.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
			context.submitNodeCollector().submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(WHITE),
					(pose, buffer) -> draw(shown, time, pose, buffer));
			poseStack.popPose();
		}
	}

	private static void draw(Shown shown, float time, PoseStack.Pose pose, VertexConsumer buffer) {
		Telegraph t = shown.telegraph();
		float fill = Math.clamp(time / t.ticks(), 0F, 1F);
		float after = Math.clamp((time - t.ticks()) / AFTER, 0F, 1F);
		int rgb = switch (t.kind()) {
			case DAMAGE -> 0xFF2A1A;
			case SPECIAL -> 0xB03CFF;
			case TASK -> 0x38D0FF;
		};
		for (Cell cell : shown.cells()) {
			boolean line = cell.edge() && solid(t.kind(), cell);
			boolean front = !line && cell.progress() <= fill && cell.progress() > fill - 0.06F;
			float alpha = line ? 0.95F : front ? 0.8F : cell.progress() <= fill ? 0.5F : 0.16F;
			int color = line || front ? lighter(rgb) : rgb;
			if (after > 0) {
				// 타격: 전체가 한 번 밝아졌다가 사라진다
				alpha = 0.75F * (1 - after);
				color = lighter(rgb);
			}
			quad(pose, buffer, cell, color, alpha);
		}
	}

	/** 색을 구분하기 어려워도 읽히게 테두리 무늬를 다르게: 피해 = 실선, 특수 = 끊긴 선, 할 일 = 점선 */
	private static boolean solid(Telegraph.Kind kind, Cell cell) {
		int step = Mth.floor((cell.x() + cell.z() + 1000) / CELL);
		return switch (kind) {
			case DAMAGE -> true;
			case SPECIAL -> step % 8 < 5;
			case TASK -> step % 4 < 2;
		};
	}

	private static int lighter(int rgb) {
		int r = (rgb >> 16 & 255) + 255 >> 1;
		int g = (rgb >> 8 & 255) + 255 >> 1;
		int b = (rgb & 255) + 255 >> 1;
		return r << 16 | g << 8 | b;
	}

	private static void quad(PoseStack.Pose pose, VertexConsumer buffer, Cell cell, int rgb, float alpha) {
		float s = (float) CELL;
		vertex(pose, buffer, cell.x(), cell.y(), cell.z(), 0, 0, rgb, alpha);
		vertex(pose, buffer, cell.x(), cell.y(), cell.z() + s, 0, 1, rgb, alpha);
		vertex(pose, buffer, cell.x() + s, cell.y(), cell.z() + s, 1, 1, rgb, alpha);
		vertex(pose, buffer, cell.x() + s, cell.y(), cell.z(), 1, 0, rgb, alpha);
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float u, float v, int rgb, float alpha) {
		buffer.addVertex(pose, x, y, z).setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, Math.round(alpha * 255)).setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0, 1, 0);
	}
}
