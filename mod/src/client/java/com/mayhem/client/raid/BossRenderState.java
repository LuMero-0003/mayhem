package com.mayhem.client.raid;

import com.mayhem.raid.BossAction;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.jspecify.annotations.Nullable;

/** 보스가 된 플레이어의 렌더 상태. 26.4는 본인 플레이어의 상태가 AvatarRenderState가 아니면 멈추므로 그것을 상속한다. */
public class BossRenderState extends AvatarRenderState {
	/** 이 상태를 만든 렌더러(그릴 때 다시 찾는다) */
	private final EntityRenderer<?, ? super BossRenderState> renderer;
	/** 강화 단계 0~2 */
	int stage;
	@Nullable BossAction action;
	/** 동작을 시작한 뒤 지난 tick */
	float actionAge;
	com.mayhem.raid.BossTrail.Sample trail = com.mayhem.raid.BossTrail.Sample.STILL;
	com.mayhem.raid.BossRig.@Nullable Tail tail;

	BossRenderState(EntityRenderer<?, ? super BossRenderState> renderer) {
		this.renderer = renderer;
	}

	public EntityRenderer<?, ? super BossRenderState> renderer() {
		return renderer;
	}

	boolean acting(String name) {
		return action != null && action.name().equals(name);
	}
}
