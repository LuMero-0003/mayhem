package com.mayhem.client.mixin;

import com.mayhem.client.raid.RaidMusic;
import net.minecraft.client.sounds.MusicManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 보스전 BGM이 나오는 동안에는 바닐라 배경음악을 틀지 않는다. */
@Mixin(MusicManager.class)
public class MusicManagerRaidMixin {
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void mayhem$raidMusic(CallbackInfo ci) {
		if (RaidMusic.playing()) {
			ci.cancel();
		}
	}
}
