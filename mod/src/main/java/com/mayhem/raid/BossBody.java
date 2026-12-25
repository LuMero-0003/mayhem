package com.mayhem.raid;

import com.mayhem.Mayhem;
import com.mayhem.augment.AugmentService;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.jspecify.annotations.Nullable;

/**
 * 보스가 된 플레이어의 몸: 체력·크기·속도(모두 transient)와 강화 단계. 저장하지 않으므로 접속이 끊겼다 돌아오면 {@link #restore}로
 * 다시 붙이고 마지막 체력을 되돌린다.
 */
public final class BossBody {
	/** 이 플레이어가 어떤 보스인지(모두에게 동기화: 모델·탑뷰·판정) */
	public static final AttachmentType<Identifier> BOSS = AttachmentRegistry.<Identifier>builder()
			.syncWith(Identifier.STREAM_CODEC.cast(), AttachmentSyncPredicate.all())
			.buildAndRegister(Mayhem.id("raid_boss"));
	/** 강화 단계가 오르는 체력 비율 */
	private static final float[] STAGES = {0.66F, 0.33F};
	/** 허기 회복도 배고픔 피해도 없는 값 */
	private static final int FOOD = 17;

	private static final Identifier BODY = Mayhem.id("raid_boss_body");
	private static final Identifier STUN = Mayhem.id("raid_boss_stun");
	private static final Identifier SLOW = Mayhem.id("raid_boss_slow");
	private static final Identifier CAST = Mayhem.id("raid_boss_cast");
	/** 예고 중 이동 속도 감소 */
	private static final double CAST_SLOW = 0.5;
	private static final List<Holder<Attribute>> CHANGED = List.of(Attributes.MAX_HEALTH, Attributes.SCALE, Attributes.MOVEMENT_SPEED,
			Attributes.STEP_HEIGHT, Attributes.KNOCKBACK_RESISTANCE, Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, Attributes.JUMP_STRENGTH);

	private static RaidScaling.@Nullable Row row;
	private static float damageTaken = 1;
	private static int stage;
	private static float lastHealth;

	private BossBody() {
	}

	public static void init() {
	}

	static void forget() {
		row = null;
		damageTaken = 1;
		stage = 0;
		lastHealth = 0;
	}

	/** 보스의 몸을 입히고 체력을 가득 채운다. 단계는 0부터. */
	public static void apply(ServerPlayer player, BossDefinition boss, RaidScaling.Row scaling) {
		stage = 0;
		body(player, boss, scaling);
		player.setHealth(player.getMaxHealth());
		lastHealth = player.getHealth();
	}

	/** 보스가 접속해 있지 않을 때: 돌아오면 {@link #restore}가 이 값으로 입힌다 */
	static void reserve(RaidScaling.Row scaling) {
		stage = 0;
		row = scaling;
		lastHealth = scaling.health();
	}

	/** 접속이 끊겼다 돌아온 보스: 몸은 다시, 체력과 단계는 나갈 때 그대로 */
	static void restore(ServerPlayer player, BossDefinition boss) {
		if (row != null && !player.hasAttached(BOSS) && !player.isDeadOrDying()) {
			body(player, boss, row);
			player.setHealth(Math.max(1, lastHealth));
		}
	}

	private static void body(ServerPlayer player, BossDefinition boss, RaidScaling.Row scaling) {
		row = scaling;
		damageTaken = boss.damageTaken();
		RaidState.get(player.level().getServer()).boss().ifPresent(id -> player.setAttached(BOSS, id));
		modify(player, Attributes.MAX_HEALTH, BODY, scaling.health() - player.getAttributeBaseValue(Attributes.MAX_HEALTH), Operation.ADD_VALUE);
		modify(player, Attributes.SCALE, BODY, boss.scale() - player.getAttributeBaseValue(Attributes.SCALE), Operation.ADD_VALUE);
		modify(player, Attributes.MOVEMENT_SPEED, BODY, boss.speed() - 1, Operation.ADD_MULTIPLIED_BASE);
		// 큰 몸은 한 칸 턱을 그냥 넘는다
		modify(player, Attributes.STEP_HEIGHT, BODY, 1, Operation.ADD_VALUE);
		modify(player, Attributes.KNOCKBACK_RESISTANCE, BODY, 1, Operation.ADD_VALUE);
		modify(player, Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, BODY, 1, Operation.ADD_VALUE);
	}

	/** 원래 몸으로. 보스가 아니면 아무것도 하지 않는다. */
	public static void remove(ServerPlayer player) {
		if (player.removeAttached(BOSS) == null) {
			return;
		}
		for (Holder<Attribute> attribute : CHANGED) {
			AttributeInstance instance = player.getAttribute(attribute);
			instance.removeModifier(BODY);
			instance.removeModifier(STUN);
			instance.removeModifier(SLOW);
			instance.removeModifier(CAST);
		}
		player.setHealth(Math.min(player.getHealth(), player.getMaxHealth()));
	}

	private static void modify(ServerPlayer player, Holder<Attribute> attribute, Identifier id, double amount, Operation operation) {
		player.getAttribute(attribute).addOrUpdateTransientModifier(new AttributeModifier(id, amount, operation));
	}

	private static void toggle(ServerPlayer player, Holder<Attribute> attribute, Identifier id, double amount, boolean on) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (on != instance.hasModifier(id)) {
			if (on) {
				modify(player, attribute, id, amount, Operation.ADD_MULTIPLIED_TOTAL);
			} else {
				instance.removeModifier(id);
			}
		}
	}

	/** 봉인·결전 중 매 tick: 기절·둔화, 강화 단계 */
	static void tick(MinecraftServer server) {
		ServerPlayer boss = RaidTeams.boss(server).orElse(null);
		if (boss == null || !boss.hasAttached(BOSS) || boss.isDeadOrDying()) {
			return;
		}
		boss.getFoodData().setFoodLevel(FOOD);
		boss.getFoodData().setSaturation(0);
		boolean stunned = BossGuard.stunned(boss);
		toggle(boss, Attributes.MOVEMENT_SPEED, STUN, -1, stunned);
		toggle(boss, Attributes.JUMP_STRENGTH, STUN, -1, stunned);
		toggle(boss, Attributes.MOVEMENT_SPEED, SLOW, -BossGuard.TIME_SLOW, BossGuard.timeSlowed());
		toggle(boss, Attributes.MOVEMENT_SPEED, CAST, -CAST_SLOW, Telegraphs.casting(boss));
		// 돌진은 두 칸 턱도 그대로 넘는다
		toggle(boss, Attributes.STEP_HEIGHT, CAST, 1, BossSkills.busy());
		lastHealth = boss.getHealth();
		while (RaidTeams.fighting(server) && stage < STAGES.length && lastHealth <= boss.getMaxHealth() * STAGES[stage]) {
			stage++;
			for (ServerPlayer hunter : RaidTeams.hunters(server)) {
				if (RaidState.get(server).lives(hunter.getUUID()) > 0) {
					AugmentService.grantTokens(hunter, 1);
				}
			}
			BossRaid.announce(server, Component.translatable("mayhem.raid.stage"), null);
		}
	}

	/** 강화 단계: 0 기본, 1 = 체력 66% 이하였던 적이 있음, 2 = 33% 이하. 회복해도 내려가지 않는다. */
	public static int stage(ServerPlayer player) {
		return player.hasAttached(BOSS) ? stage : 0;
	}

	/** 보스가 받는 피해 배율(보스 고유 × 인원 보정) */
	static float damageScale() {
		return damageTaken * (1 - (row == null ? 0 : row.reduction()));
	}

	/** 인원 보정을 적용한 액티브 쿨다운(tick) */
	public static int cooldown(int ticks) {
		return Math.round(ticks * (1 - (row == null ? 0 : row.cooldownCut())));
	}
}
