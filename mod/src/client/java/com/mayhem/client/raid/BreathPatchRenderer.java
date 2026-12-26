package com.mayhem.client.raid;

import com.mayhem.Mayhem;
import com.mayhem.network.BreathPatchPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 바닥에 남은 용의 숨결 장판. 서버가 판정하는 칸을 그대로 보라색으로 덮는다. 공격 예고(테두리가 있는 빨강)와 헷갈리지 않게 테두리가 없다.
 * 여러 장판이 겹친 칸도 한 번만 그린다(피해도 겹치지 않는다).
 */
public final class BreathPatchRenderer {
	private static final Identifier WHITE = Mayhem.id("textures/fx/white.png");
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final int RED = 0x8A;
	private static final int GREEN = 0x2B;
	private static final int BLUE = 0xE2;
	private static final float FADE = 6;
	/** 이만큼의 칸마다 tick에 입자 하나 */
	private static final int CELLS_PER_PARTICLE = 60;

	private static final class Cell {
		final float top;
		int patches;
		long start;
		/** 사라지기 시작한 때. 아직 있으면 -1 */
		long end = -1;

		Cell(float top) {
			this.top = top;
		}
	}

	private static final Map<Integer, List<Long>> PATCHES = new HashMap<>();
	private static final Map<Long, Cell> CELLS = new HashMap<>();
	private static long ticks;

	private BreathPatchRenderer() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(BreathPatchPayload.TYPE, (payload, context) -> apply(payload));
		ClientPlayConnectionEvents.DISCONNECT.register((listener, minecraft) -> minecraft.execute(BreathPatchRenderer::clear));
		ClientTickEvents.END_CLIENT_TICK.register(BreathPatchRenderer::tick);
		LevelRenderEvents.COLLECT_SUBMITS.register(BreathPatchRenderer::submit);
	}

	/** 떠 있는 장판 수(테스트용) */
	public static int count() {
		return PATCHES.size();
	}

	private static void clear() {
		PATCHES.clear();
		CELLS.clear();
	}

	private static void apply(BreathPatchPayload payload) {
		ClientLevel level = Minecraft.getInstance().level;
		List<Long> before = PATCHES.remove(payload.id());
		if (before != null) {
			for (long key : before) {
				Cell cell = CELLS.get(key);
				if (cell != null && --cell.patches == 0) {
					cell.end = ticks;
				}
			}
		}
		if (payload.floor().isEmpty() || level == null) {
			return;
		}
		PATCHES.put(payload.id(), payload.floor());
		for (long key : payload.floor()) {
			Cell cell = CELLS.get(key);
			if (cell == null || cell.end >= 0) {
				cell = new Cell(top(level, BlockPos.of(key)));
				cell.start = ticks;
				CELLS.put(key, cell);
			}
			cell.patches++;
		}
	}

	private static float top(ClientLevel level, BlockPos pos) {
		VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
		return shape.isEmpty() ? 1 : (float) shape.max(Direction.Axis.Y);
	}

	private static void tick(Minecraft minecraft) {
		if (minecraft.level == null) {
			clear();
			return;
		}
		if (CELLS.isEmpty() || minecraft.isPaused()) {
			return;
		}
		ticks++;
		CELLS.values().removeIf(cell -> cell.end >= 0 && ticks - cell.end > FADE);
		var random = minecraft.level.getRandom();
		CELLS.forEach((key, cell) -> {
			if (cell.end < 0 && random.nextInt(CELLS_PER_PARTICLE) == 0) {
				BlockPos pos = BlockPos.of(key);
				minecraft.level.addParticle(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1F), pos.getX() + random.nextDouble(),
						pos.getY() + cell.top + 0.1, pos.getZ() + random.nextDouble(), 0, 0.02, 0);
			}
		});
	}

	private static void submit(LevelSubmitContext context) {
		if (CELLS.isEmpty()) {
			return;
		}
		float time = ticks + context.levelState().worldPartialTicks;
		// 큰 좌표에서 떨리지 않게 아무 칸 하나를 기준으로 삼는다
		BlockPos origin = BlockPos.of(CELLS.keySet().iterator().next());
		Vec3 camera = context.levelState().cameraRenderState.pos;
		PoseStack poseStack = context.poseStack();
		poseStack.pushPose();
		poseStack.translate(origin.getX() - camera.x, origin.getY() - camera.y, origin.getZ() - camera.z);
		context.submitNodeCollector().submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(WHITE),
				(pose, buffer) -> CELLS.forEach((key, cell) -> draw(pose, buffer, BlockPos.of(key), cell, origin, time)));
		poseStack.popPose();
	}

	private static void draw(PoseStack.Pose pose, VertexConsumer buffer, BlockPos pos, Cell cell, BlockPos origin, float time) {
		float fade = Math.clamp((time - cell.start) / FADE, 0F, 1F) * (cell.end < 0 ? 1 : Math.clamp(1 - (time - cell.end) / FADE, 0F, 1F));
		float x = pos.getX() - origin.getX();
		float y = pos.getY() - origin.getY() + cell.top + 0.015F;
		float z = pos.getZ() - origin.getZ();
		vertex(pose, buffer, x, y, z, 0, 0, alpha(pos.getX(), pos.getZ(), time) * fade);
		vertex(pose, buffer, x, y, z + 1, 0, 1, alpha(pos.getX(), pos.getZ() + 1, time) * fade);
		vertex(pose, buffer, x + 1, y, z + 1, 1, 1, alpha(pos.getX() + 1, pos.getZ() + 1, time) * fade);
		vertex(pose, buffer, x + 1, y, z, 1, 0, alpha(pos.getX() + 1, pos.getZ(), time) * fade);
	}

	/** 꼭짓점마다의 물결이라 칸 사이가 이어진다 */
	private static float alpha(int x, int z, float time) {
		return 0.42F + 0.08F * (float) Math.sin(x * 0.9 + z * 0.6 + time * 0.12);
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float u, float v, float alpha) {
		buffer.addVertex(pose, x, y, z).setColor(RED, GREEN, BLUE, Math.round(alpha * 255)).setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0, 1, 0);
	}
}
