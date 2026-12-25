package com.mayhem.mixin;

import com.mayhem.raid.BossGuard;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 보스전의 보스에게 남이 준 속도(끌기·띄우기·피격)를 보내지 않는다. 보스 자신의 스킬은 {@link BossGuard#move} 안에서 보낸다. */
@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class RaidBossMotionMixin {
	@Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V", at = @At("HEAD"),
			cancellable = true)
	private void mayhem$immovable(Packet<?> packet, ChannelFutureListener listener, CallbackInfo ci) {
		if ((Object) this instanceof ServerGamePacketListenerImpl game && BossGuard.blocksMotion(game.player, packet)) {
			ci.cancel();
		}
	}
}
