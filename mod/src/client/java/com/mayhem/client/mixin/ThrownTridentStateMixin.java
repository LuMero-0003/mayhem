package com.mayhem.client.mixin;

import net.minecraft.client.renderer.entity.state.ThrownTridentRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** 던진 삼지창이 트리아이나인지 담는 칸(ThrownTridentRendererMixin) */
@Mixin(ThrownTridentRenderState.class)
public abstract class ThrownTridentStateMixin implements com.mayhem.client.item.TriainaRenderer.ThrownState {
	@Unique
	private boolean mayhem$triaina;

	@Override
	public boolean mayhem$triaina() {
		return mayhem$triaina;
	}

	@Override
	public void mayhem$setTriaina(boolean triaina) {
		mayhem$triaina = triaina;
	}
}