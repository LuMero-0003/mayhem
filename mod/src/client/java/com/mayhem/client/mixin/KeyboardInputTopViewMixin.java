package com.mayhem.client.mixin;

import com.mayhem.client.raid.Cutscenes;
import com.mayhem.client.raid.HunterView;
import com.mayhem.client.raid.TopView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 탑뷰 이동은 보는 방향이 아니라 화면 기준. 보스는 웅크리기·달리기·점프는 쓰지 않는다(점프 키는 점프 스킬). */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputTopViewMixin extends ClientInput {
	@Inject(method = "tick", at = @At("TAIL"))
	private void mayhem$screenRelative(CallbackInfo ci) {
		if (TopView.held() || Cutscenes.playing()) {
			// 속도를 0으로 해도 공중에서는 방향키로 밀린다
			keyPresses = Input.EMPTY;
			moveVector = Vec2.ZERO;
		} else if (TopView.boss()) {
			keyPresses = new Input(keyPresses.forward(), keyPresses.backward(), keyPresses.left(), keyPresses.right(), false, false,
					false);
			moveVector = TopView.turn(moveVector, Minecraft.getInstance().player.getYRot());
		} else if (HunterView.on()) {
			// 토벌자는 달리기·점프·웅크리기를 그대로 쓴다
			moveVector = TopView.turn(moveVector, Minecraft.getInstance().player.getYRot());
		}
	}
}
