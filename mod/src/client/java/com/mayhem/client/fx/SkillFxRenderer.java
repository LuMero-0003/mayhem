package com.mayhem.client.fx;

import com.mayhem.fx.SkillFx;
import com.mayhem.raid.boss.DragonFx;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 스킬 월드 이펙트({@link SkillFx}) 렌더러: 그 순간의 상태를 모아 종류(kind)에 맞는 그림에 넘긴다. */
public class SkillFxRenderer extends EntityRenderer<SkillFx, SkillFxRenderer.State> {
	/** 새 그림({@link FxScene}) 위에 예전 그림도 겹치는 종류 */
	private static final Set<String> LAYERED = Set.of("keraunos_strike", com.mayhem.combat.Fighter.HUNDRED_FX, "spear_flurry", "spear_pierce");

	public static class State extends EntityRenderState {
		String kind = "";
		float radius;
		float time;
		int lifetime;
		/** 브레스: 입 위치(엔티티 렌더 위치 기준)와 시선 방향. 따라가는 대상이 없으면 false. */
		boolean hasMouth;
		Vec3 mouth = Vec3.ZERO;
		Vec3 look = new Vec3(0, 0, 1);
		/** 내 화면 1인칭에서 내 브레스: 시야를 덜 가리게 흐리게·조금 앞에서 시작. */
		boolean ownView;
		/** 물대포: 눈에서 물줄기가 멈추는 곳까지 */
		float reach;
		/** 따라가는 대상의 키(머리 위 아이콘 높이). */
		float ownerHeight;
		/** 따라가는 대상의 머리 중심(렌더 위치 기준, 물 감옥). */
		Vec3 head = Vec3.ZERO;
		/** 엔티티마다 다른 각도(치명타 별·불똥 방향). */
		int seed;
		/** 산데비스탄 잔상: 몸 방향(도)·팔다리 흔들림(도). 엔티티 yRot·xRot으로 온다. */
		float bodyYaw;
		float swing;
		/** 드래곤 공격의 그 순간 모습({@link SkillFxDragon}). 다른 이펙트면 null */
		SkillFxDragon.Scene dragon;
	}

	public SkillFxRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(SkillFx entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.kind = entity.kind();
		state.radius = entity.radius();
		state.time = entity.tickCount + partialTick;
		state.lifetime = Math.max(1, entity.lifetime());
		state.seed = entity.getId();
		state.bodyYaw = entity.getYRot();
		state.swing = entity.getXRot();
		Entity owner = entity.followed();
		if (owner instanceof net.minecraft.world.entity.AreaEffectCloud cloud) {
			// 잔류 물약 구름은 스스로 줄어든다
			state.radius = cloud.getRadius();
		}
		state.hasMouth = owner != null;
		if (owner != null && !SkillFx.anchored(state.kind)) {
			// 따라가는 이펙트는 대상의 보간 위치에 그린다: 서버 위치 동기화와 클라이언트 tick 이동이 엇갈려 떨리던 문제(2026-12-13)
			Vec3 at = owner.getPosition(partialTick);
			state.x = at.x;
			state.y = at.y;
			state.z = at.z;
		}
		if (owner != null) {
			Vec3 look = owner.getViewVector(partialTick);
			Vec3 eye = owner.getEyePosition(partialTick);
			state.look = look;
			state.ownerHeight = owner.getBbHeight();
			state.head = eye.subtract(state.x, state.y, state.z);
			if (owner.getBbHeight() < owner.getBbWidth() * 1.8F) {
				// 네발 동물은 머리가 몸통 앞에 있다
				Vec3 front = new Vec3(look.x, 0, look.z).normalize().scale(owner.getBbWidth() * 0.6);
				state.head = state.head.add(front);
			}
			state.mouth = eye.add(look.scale(0.5)).add(0, -0.2, 0).subtract(state.x, state.y, state.z);
			if ("water_jet".equals(state.kind)) {
				state.reach = (float) owner.level().clip(new net.minecraft.world.level.ClipContext(eye, eye.add(look.scale(state.radius)),
						net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, owner)).getLocation().distanceTo(eye);
			}
			Minecraft minecraft = Minecraft.getInstance();
			state.ownView = owner == minecraft.getCameraEntity() && minecraft.options.getCameraType().isFirstPerson();
		}
		state.dragon = state.kind.startsWith(DragonFx.PREFIX) ? SkillFxDragon.scene(entity, state, owner, partialTick) : null;
	}

	@Override
	protected AABB getBoundingBoxForCulling(SkillFx entity, float partialTick) {
		// 던진 바위는 보스 머리 위에서 온다
		float r = entity.kind().startsWith(DragonFx.PREFIX) ? entity.radius() + 20F : SkillFx.anchored(entity.kind()) ? 40F : entity.radius() + 1.5F;
		return entity.getBoundingBox().inflate(r, Math.max("rainstorm".equals(entity.kind()) ? SkillFxWater.SKY + 4 : 2F, r), r);
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		boolean drawn = FxScene.submit(state, poseStack, collector, camera);
		if (drawn && !LAYERED.contains(state.kind)) {
			super.submit(state, poseStack, collector, camera);
			return;
		}
		switch (state.kind) {
			case "crit" -> SkillFxCrit.submit(state, poseStack, collector, camera);
			case "keraunos_strike", "frost_breath", "cerberus_bite" -> SkillFxOlympus.submit(state, poseStack, collector, camera);
			case "giant_boulder" -> com.mayhem.client.raid.GiantBoulder.submit(poseStack, collector, state.hasMouth ? state.head : null, state.time,
					state.lifetime, new Vec3(state.x, state.y, state.z));
			case DragonFx.CLAW, DragonFx.TAIL, DragonFx.BREATH, DragonFx.GUST, DragonFx.RUSH, DragonFx.IMPACT, DragonFx.SHATTER, DragonFx.STORM, DragonFx.LANE ->
					SkillFxDragon.submit(state, poseStack, collector, camera);
			case "rainstorm", "whirlpool", "water_orb", "water_burst", "water_jet" -> SkillFxWater.submit(state, poseStack, collector, camera);
			case "boss_phase", "boss_phase_void", "pillar_break" -> SkillFxRaid.submit(state, poseStack, collector, camera);
			case "seal_break" -> com.mayhem.client.raid.SealChains.submit(poseStack, collector, state.ageInTicks,
					state.time - com.mayhem.raid.RaidCutscenes.CHAINS_BREAK, state.lightCoords);
			case com.mayhem.combat.MagicMissile.BURST + 0, com.mayhem.combat.MagicMissile.BURST + 1 -> SkillFxArcane.submit(state, poseStack, collector, camera);
			case com.mayhem.item.StaffItem.READY + 0, com.mayhem.item.StaffItem.READY + 1 -> SkillFxArcane.ready(state, poseStack, collector, camera);
			case com.mayhem.combat.Fighter.HUNDRED_FX -> SkillFxFist.submit(state, poseStack, collector, camera);
			default -> SkillFxExtra.submit(state, poseStack, collector, camera);
		}
		super.submit(state, poseStack, collector, camera);
	}
}
