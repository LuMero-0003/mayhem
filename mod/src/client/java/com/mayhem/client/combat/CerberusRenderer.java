package com.mayhem.client.combat;

import com.mayhem.Mayhem;
import com.mayhem.pet.Cerberus;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.animal.wolf.Wolf;

/** 케르베로스 엔티티(mayhem:cerberus, 늑대 클래스) 렌더러: 전용 블록 모델 {@link CerberusModel}. */
public class CerberusRenderer extends MobRenderer<Wolf, CerberusRenderer.State, CerberusModel> {
	private static final Identifier TEXTURE = Mayhem.id("textures/entity/cerberus.png");

	public static class State extends LivingEntityRenderState {
		float tailAngle = (float) Math.PI / 5F;
		/** 스킬을 쓰는 머리(0 = 없음)와 그 뒤 지난 tick */
		int actHead;
		float actAge;
	}

	public CerberusRenderer(EntityRendererProvider.Context context) {
		super(context, new CerberusModel(context.bakeLayer(CerberusModel.LAYER)), 0.6F);
	}

	@Override
	public Identifier getTextureLocation(State state) {
		return TEXTURE;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Wolf entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.tailAngle = entity.getTailAngle();
		Long action = entity.getAttached(Cerberus.ACTION);
		if (action != null) {
			state.actHead = (int) (action & 3);
			state.actAge = entity.level().getGameTime() - (action >> 2) + partialTick;
		} else {
			state.actHead = 0;
		}
	}
}