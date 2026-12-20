package com.mayhem.client.item;

import com.mayhem.Mayhem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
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
 * 트리아이나(포세이돈이 진화시킨 삼지창, 2026-12-21): Blender 메시(원본 design/models/triaina, Codex 제작).
 * 손·바닥 등은 이 특수 렌더러(items/triaina.json), 인벤토리 아이콘은 픽셀 그림, 던진 것은 mixin/ThrownTridentRendererMixin이 {@link #submitThrown}.
 * 메시 원점 = 손잡이(+Y = 갈래 쪽).
 */
public record TriainaRenderer(ObjMesh mesh) implements NoDataSpecialModelRenderer {
	private static final Identifier MESH = Mayhem.id("meshes/triaina.obj");
	public static final Identifier TEXTURE = Mayhem.id("textures/entity/triaina.png");
	private static final float CENTER = 0.5F;
	/** 던진 것: 가운데 갈래 끝(1.15)이 엔티티 위치 조금 앞에 오도록 */
	private static final float THROWN_SHIFT = 1.0F;
	private static ObjMesh loaded;

	/** 던진 삼지창 렌더 상태에 붙이는 트리아이나 표식(mixin/ThrownTridentStateMixin) */
	public interface ThrownState {
		boolean mayhem$triaina();

		void mayhem$setTriaina(boolean triaina);
	}

	public static void register() {
		Registry.register(BuiltInClientRegistries.SPECIAL_MODEL_RENDERER_TYPE, Mayhem.id("triaina"), Unbaked.CODEC);
	}

	@Override
	public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay, boolean foil, int outline) {
		poseStack.pushPose();
		poseStack.translate(CENTER, CENTER, CENTER);
		draw(this.mesh, poseStack, collector, light, overlay, foil);
		poseStack.popPose();
	}

	private static void draw(ObjMesh mesh, PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay, boolean foil) {
		collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(TEXTURE), (pose, buffer) -> mesh.render(pose, buffer, light, overlay));
		if (foil) {
			collector.submitCustomGeometry(poseStack, RenderTypes.entitySolidGlint(TEXTURE), (pose, buffer) -> mesh.render(pose, buffer, light, overlay));
		}
	}

	/** 던진 트리아이나. 바닐라 회전(yRot − 90, xRot + 90) 뒤 바닐라 모델은 −Y가 날아가는 쪽이라 메시를 뒤집는다. */
	public static boolean submitThrown(PoseStack poseStack, SubmitNodeCollector collector, float yRot, float xRot, int light, int overlay, boolean foil) {
		if (loaded == null) {
			return false;
		}
		poseStack.pushPose();
		poseStack.rotateDegrees(Axis.YP, yRot - 90F);
		poseStack.rotateDegrees(Axis.ZP, xRot + 90F + 180F);
		poseStack.translate(0F, -THROWN_SHIFT, 0F);
		draw(loaded, poseStack, collector, light, overlay, foil);
		poseStack.popPose();
		return true;
	}

	@Override
	public void getExtents(Consumer<Vector3fc> output) {
		this.mesh.extents(CENTER, output);
	}

	public record Unbaked() implements NoDataSpecialModelRenderer.Unbaked {
		static final MapCodec<Unbaked> CODEC = MapCodec.unit(new Unbaked());

		@Override
		public MapCodec<Unbaked> type() {
			return CODEC;
		}

		@Override
		public TriainaRenderer bake(SpecialModelRenderer.BakingContext context) {
			loaded = ObjMesh.load(Minecraft.getInstance().getResourceManager(), MESH);
			return new TriainaRenderer(loaded);
		}
	}
}