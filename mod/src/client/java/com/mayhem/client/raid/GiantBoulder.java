package com.mayhem.client.raid;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** 낙석 투척의 바위: 땅에서 뽑아 머리 위로 들었다가 던져, 예고가 다 차는 순간 떨어진다. 원점 = 떨어지는 지점 */
public final class GiantBoulder {
	/** 손을 떠나 떨어지기까지 */
	static final int FLIGHT = com.mayhem.raid.boss.SiegeGiantRig.BOULDER_FLIGHT;
	private static final int LIFT = 10;
	private static final float SIZE = 2.2F;
	private static final Identifier STONE = Identifier.withDefaultNamespace("textures/block/mossy_cobblestone.png");
	private static final Vec3[] AXES = {new Vec3(1, 0, 0), new Vec3(0, 1, 0), new Vec3(0, 0, 1)};

	private GiantBoulder() {
	}

	/** head = 보스 눈 위치(원점 기준, null이면 하늘에서), origin = 떨어지는 지점(월드 좌표) */
	public static void submit(PoseStack poseStack, SubmitNodeCollector collector, @Nullable Vec3 head, float time, int lifetime,
			Vec3 origin) {
		float release = lifetime - FLIGHT;
		if (head == null && time < release) {
			return;
		}
		// 던진 사람이 없으면 하늘에서 곧장 떨어진다
		Vec3 held = head == null ? new Vec3(0, 34, 0) : head.add(0, 4.4, 0);
		Vec3 at;
		if (head == null) {
			float u = Math.min(1F, (time - release) / FLIGHT);
			at = held.lerp(new Vec3(0, 1.4, 0), u);
		} else if (time < release) {
			float k = Math.clamp(time / LIFT, 0F, 1F);
			at = held.add(0, -13 * (1 - k) * (1 - k), 0);
		} else {
			float u = Math.min(1F, (time - release) / FLIGHT);
			at = held.lerp(new Vec3(0, 1.4, 0), u).add(0, 16 * u * (1 - u), 0);
		}
		// 빛은 지금 바위가 있는 곳에서(원점은 블록 속일 수 있다)
		Level level = Minecraft.getInstance().level;
		BlockPos lit = BlockPos.containing(origin.add(at).add(0, SIZE, 0));
		int light = LightCoordsUtil.pack(level.getBrightness(LightLayer.BLOCK, lit), level.getBrightness(LightLayer.SKY, lit));
		poseStack.pushPose();
		poseStack.translate(at.x, at.y, at.z);
		float spin = Math.max(0, time - release) * 14;
		poseStack.rotate(Axis.XP.rotationDegrees(spin));
		// 서로 돌려 겹친 상자 셋 = 모난 바위
		for (int i = 0; i < 3; i++) {
			poseStack.pushPose();
			poseStack.rotate(Axis.YP.rotationDegrees(i * 37));
			poseStack.rotate(Axis.ZP.rotationDegrees(i * 31));
			float half = SIZE * (1 - i * 0.06F);
			collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(STONE), (pose, buffer) -> cube(pose, buffer, half, light));
			poseStack.popPose();
		}
		poseStack.popPose();
	}

	private static void cube(PoseStack.Pose pose, VertexConsumer buffer, float half, int light) {
		for (int axis = 0; axis < 3; axis++) {
			for (int sign = -1; sign <= 1; sign += 2) {
				Vec3 n = AXES[axis].scale(sign);
				Vec3 u = AXES[(axis + 1) % 3].scale(half / 2);
				Vec3 v = AXES[(axis + 2) % 3].scale(half / 2 * sign);
				// 텍스처를 늘리지 않게 한 면을 4×4로 나눈다
				for (int i = 0; i < 16; i++) {
					Vec3 corner = n.scale(half).add(u.scale(i % 4 - 2)).add(v.scale(i / 4 - 2));
					vertex(pose, buffer, corner, 0, 0, n, light);
					vertex(pose, buffer, corner.add(u), 1, 0, n, light);
					vertex(pose, buffer, corner.add(u).add(v), 1, 1, n, light);
					vertex(pose, buffer, corner.add(v), 0, 1, n, light);
				}
			}
		}
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Vec3 p, float u, float v, Vec3 n, int light) {
		buffer.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(255, 255, 255, 255).setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
	}
}
