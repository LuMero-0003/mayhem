package com.mayhem.client.mixin;

import com.mayhem.client.raid.Cutscenes;
import com.mayhem.client.raid.TopView;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 보스 탑뷰 카메라: 방향 고정, 보스 위에서 내려다봄. 보스전 컷씬 카메라도 여기서 옮긴다. */
@Mixin(Camera.class)
public abstract class CameraTopViewMixin {
	@Shadow
	private Entity entity;

	@Shadow
	private Vec3 position;

	@Shadow
	private float xRot;

	@Shadow
	private float yRot;

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Shadow
	protected abstract void setPosition(Vec3 position);

	private boolean mayhem$topView() {
		return entity != null && entity == Minecraft.getInstance().player && TopView.boss();
	}

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void mayhem$align(float partialTicks, CallbackInfo ci) {
		if (mayhem$topView()) {
			setRotation(TopView.YAW, TopView.PITCH);
			setPosition(TopView.cameraAt(entity.getPosition(partialTicks), partialTicks));
		}
		Cutscenes.View view = Cutscenes.view(position, yRot, xRot, partialTicks);
		if (view != null) {
			setRotation(view.yaw(), view.pitch());
			setPosition(view.position());
		}
	}

	/** 걸음·피격 흔들림을 빼 커서가 가리키는 곳과 화면이 어긋나지 않게, 절벽 속에서도 맵이 사라지지 않게 */
	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void mayhem$steady(CameraRenderState state, DeltaTracker deltaTracker, CallbackInfo ci) {
		if (mayhem$topView() || Cutscenes.playing()) {
			state.entityRenderState.bob = 0;
			state.entityRenderState.hurtTime = 0;
			state.smartCull = false;
		}
	}
}
