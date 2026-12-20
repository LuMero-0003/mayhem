package com.mayhem.client.item;

import com.mayhem.Mayhem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.NoDataSpecialModelRenderer;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import org.joml.Vector3fc;

/**
 * 케라우노스(제우스의 번개, 2026-12-21): Blender 메시 두 개(원본 design/models/keraunos). 금 손잡이는 보통 조명,
 * 번개 날은 최대 밝기 + 살짝 크게 한 번 더 가산 혼합으로 빛 번짐. 원점 = 손잡이 가운데(아이템 공간 가운데 0.5).
 */
public record KeraunosRenderer(ObjMesh grip, ObjMesh bolts) implements NoDataSpecialModelRenderer {
	private static final Identifier GRIP = Mayhem.id("meshes/keraunos.obj");
	private static final Identifier BOLTS = Mayhem.id("meshes/keraunos_bolts.obj");
	private static final Identifier TEXTURE = Mayhem.id("textures/entity/keraunos.png");
	private static final float CENTER = 0.5F;
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final float GLOW_SCALE = 1.06F;
	private static final int GLOW = 55;

	public static void register() {
		Registry.register(BuiltInClientRegistries.SPECIAL_MODEL_RENDERER_TYPE, Mayhem.id("keraunos"), Unbaked.CODEC);
	}

	@Override
	public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay, boolean foil, int outline) {
		poseStack.pushPose();
		poseStack.translate(CENTER, CENTER, CENTER);
		collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(TEXTURE),
				(pose, buffer) -> this.grip.render(pose, buffer, light, overlay));
		collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(TEXTURE),
				(pose, buffer) -> this.bolts.render(pose, buffer, FULL_BRIGHT, overlay));
		poseStack.pushPose();
		poseStack.scale(GLOW_SCALE, GLOW_SCALE, GLOW_SCALE * 1.4F);
		collector.submitCustomGeometry(poseStack, RenderTypes.energySwirl(TEXTURE, 0F, 0F),
				(pose, buffer) -> this.bolts.render(pose, buffer, FULL_BRIGHT, overlay, GLOW));
		poseStack.popPose();
		if (foil) {
			collector.submitCustomGeometry(poseStack, RenderTypes.entitySolidGlint(TEXTURE),
					(pose, buffer) -> this.grip.render(pose, buffer, light, overlay));
		}
		poseStack.popPose();
	}

	@Override
	public void getExtents(Consumer<Vector3fc> output) {
		this.grip.extents(CENTER, output);
		this.bolts.extents(CENTER, output);
	}

	public record Unbaked() implements NoDataSpecialModelRenderer.Unbaked {
		static final MapCodec<Unbaked> CODEC = MapCodec.unit(new Unbaked());

		@Override
		public MapCodec<Unbaked> type() {
			return CODEC;
		}

		@Override
		public KeraunosRenderer bake(SpecialModelRenderer.BakingContext context) {
			var resources = Minecraft.getInstance().getResourceManager();
			return new KeraunosRenderer(ObjMesh.load(resources, GRIP), ObjMesh.load(resources, BOLTS));
		}
	}
}