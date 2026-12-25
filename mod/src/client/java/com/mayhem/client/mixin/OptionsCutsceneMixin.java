package com.mayhem.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mayhem.client.raid.Cutscenes;
import net.minecraft.client.CameraType;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 컷씬 동안만 3인칭으로 보인다. 사용자가 고른 시점은 바꾸지 않는다. */
@Mixin(Options.class)
public abstract class OptionsCutsceneMixin {
	@ModifyReturnValue(method = "getCameraType", at = @At("RETURN"))
	private CameraType mayhem$cutscene(CameraType type) {
		return Cutscenes.forcesThirdPerson() ? CameraType.THIRD_PERSON_BACK : type;
	}
}
