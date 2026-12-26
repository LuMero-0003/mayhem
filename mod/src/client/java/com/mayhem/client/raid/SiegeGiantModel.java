package com.mayhem.client.raid;

import com.mayhem.Mayhem;
import com.mayhem.raid.BossAction;
import com.mayhem.raid.RaidCutscenes;
import com.mayhem.raid.boss.SiegeGiantRig;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** 파성거인(시안 B)의 모델. 공통 부분에 더해 판정에 없는 작은 움직임(문짝·잔해)만. */
public class SiegeGiantModel extends RigModel {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(Mayhem.id("siege_giant"), "main");

	private final ModelPart[] debris = new ModelPart[4];
	private final ModelPart gate;

	public SiegeGiantModel(ModelPart root) {
		super(root, new SiegeGiantRig(), SiegeGiantGeometry.STAGES);
		for (int i = 0; i < debris.length; i++) {
			debris[i] = root.getChild("debris_" + (i + 1));
		}
		gate = find("hips/torso/gate");
	}

	@Override
	public void setupAnim(BossRenderState state) {
		super.setupAnim(state);
		decorate(state.ageInTicks, state.stage, state.acting(BossAction.DEATH) ? state.actionAge - RaidCutscenes.COLLAPSE : 0);
	}

	/** fallen = 무너진 뒤 지난 tick: 떠 있던 잔해도 바닥(y 24)으로 떨어진다 */
	private void decorate(float age, int stage, float fallen) {
		if (stage == 2) {
			gate.zRot += 0.03F * Mth.sin(age * 0.13F);
			for (int i = 0; i < debris.length; i++) {
				debris[i].y += 2.2F * Mth.sin(age * 0.06F + i * 1.7F);
				debris[i].yRot += age * (i % 2 == 0 ? 0.02F : -0.027F);
				debris[i].xRot += 0.2F * Mth.sin(age * 0.05F + i);
				if (fallen > 0) {
					debris[i].y = Math.min(22, debris[i].y + 0.5F * fallen * fallen);
				}
			}
		}
	}
}
