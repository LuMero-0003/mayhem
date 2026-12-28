package com.mayhem.raid;

import com.mayhem.Mayhem;
import com.mayhem.augment.AugmentService;
import com.mayhem.combat.Targets;
import com.mayhem.fx.SkillFx;
import com.mayhem.raid.boss.EnderDragon;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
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
	/** 강화 단계(1부터, 모두에게 동기화: 모습) */
	public static final AttachmentType<Integer> STAGE = AttachmentRegistry.<Integer>builder()
			.syncWith(ByteBufCodecs.VAR_INT.cast(), AttachmentSyncPredicate.all())
			.buildAndRegister(Mayhem.id("raid_boss_stage"));
	/** 지금 하는 동작(모두에게 동기화: 애니메이션) */
	public static final AttachmentType<BossAction> ACTION = AttachmentRegistry.<BossAction>builder()
			.syncWith(BossAction.CODEC.cast(), AttachmentSyncPredicate.all())
			.buildAndRegister(Mayhem.id("raid_boss_action"));
	/** 페이즈가 바뀔 때: 무적으로 멈춰 있는 시간, 밀쳐내는 거리와 속도(칸/tick) */
	static final int SHIFT_TICKS = 80;
	private static final float SHIFT_RADIUS = 16;
	private static final double SHIFT_PUSH = 4;
	private static final double SHIFT_LIFT = 1.6;
	/** 허기 회복도 배고픔 피해도 없는 값 */
	private static final int FOOD = 17;

	private static final Identifier BODY = Mayhem.id("raid_boss_body");
	private static final Identifier STUN = Mayhem.id("raid_boss_stun");
	private static final Identifier SLOW = Mayhem.id("raid_boss_slow");
	private static final Identifier CAST = Mayhem.id("raid_boss_cast");
	private static final Identifier PULL = Mayhem.id("raid_boss_pull");
	private static final List<Holder<Attribute>> CHANGED = List.of(Attributes.MAX_HEALTH, Attributes.SCALE, Attributes.MOVEMENT_SPEED,
			Attributes.STEP_HEIGHT, Attributes.KNOCKBACK_RESISTANCE, Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, Attributes.JUMP_STRENGTH,
			Attributes.ARMOR);

	private static RaidScaling.@Nullable Row row;
	private static float damageTaken = 1;
	private static int stage;
	private static float lastHealth;
	/** 공격이 끝나 다시 걸을 수 있을 때까지 남은 tick */
	private static int rooted;
	private static @Nullable BossDefinition definition;

	private BossBody() {
	}

	public static void init() {
		BossFlight.init();
	}

	static void forget() {
		row = null;
		damageTaken = 1;
		stage = 0;
		lastHealth = 0;
		rooted = 0;
		definition = null;
	}

	/** 보스의 몸을 입히고 체력을 가득 채운다. 단계는 0부터. */
	public static void apply(ServerPlayer player, BossDefinition boss, RaidScaling.Row scaling) {
		stage = 0;
		player.removeAttached(STAGE);
		body(player, boss, scaling);
		if (RaidState.get(player.level().getServer()).phase() == RaidPhase.SEAL) {
			act(player, BossAction.SEALED, 0);
		} else {
			roar(player);
			SkillFx.spawn(player.level(), player.position(), "seal_break", 8, RaidCutscenes.CHAINS_BREAK + 26, null);
		}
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
			settle(player);
			if (RaidState.get(player.level().getServer()).phase() == RaidPhase.SEAL) {
				act(player, BossAction.SEALED, 0);
			}
		}
	}

	/** 하늘이나 블록 속에서 나갔던 보스는 가까운 바닥에 */
	private static void settle(ServerPlayer player) {
		Vec3 centre = BossRaid.centre(player.level().getServer());
		player.refreshDimensions();
		if (centre != null && (player.level().noCollision(player, player.getBoundingBox().expandTowards(0, -3, 0))
				|| player.level().getBlockCollisions(player, player.getBoundingBox().deflate(0.01)).iterator().hasNext())) {
			Vec3 at = EnderDragon.landing(player, new Vec3(player.getX(), centre.y, player.getZ()));
			BossRaid.teleport(player, player.level(), at.equals(player.position()) ? centre : at);
		}
	}

	/** 판 기록용: 남은 체력/최대 체력. 나가 있으면 나갈 때의 체력 */
	static String healthLine() {
		return row == null ? "?" : Math.round(BossRaid.bossDown() ? 0 : lastHealth) + "/" + Math.round(row.health());
	}

	/** 판 기록용: 지금 강화 단계 */
	public static int currentStage() {
		return stage;
	}

	private static void body(ServerPlayer player, BossDefinition boss, RaidScaling.Row scaling) {
		row = scaling;
		damageTaken = boss.body().damageTaken();
		definition = boss;
		RaidState.get(player.level().getServer()).boss().ifPresent(id -> player.setAttached(BOSS, id));
		if (stage > 0) {
			player.setAttached(STAGE, stage);
		}
		modify(player, Attributes.MAX_HEALTH, BODY, scaling.health() - player.getAttributeBaseValue(Attributes.MAX_HEALTH), Operation.ADD_VALUE);
		modify(player, Attributes.SCALE, BODY, boss.body().scale() - player.getAttributeBaseValue(Attributes.SCALE), Operation.ADD_VALUE);
		modify(player, Attributes.ARMOR, BODY, boss.body().armor(), Operation.ADD_VALUE);
		speed(player, boss);
		// 큰 몸은 한 칸 턱을 그냥 넘는다
		modify(player, Attributes.STEP_HEIGHT, BODY, 2, Operation.ADD_VALUE);
		// 점프 대신 점프 스킬을 쓴다
		modify(player, Attributes.JUMP_STRENGTH, BODY, -1, Operation.ADD_MULTIPLIED_TOTAL);
		modify(player, Attributes.KNOCKBACK_RESISTANCE, BODY, 1, Operation.ADD_VALUE);
		modify(player, Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, BODY, 1, Operation.ADD_VALUE);
	}

	/** 페이즈마다 빨라지는 이동 속도 */
	private static void speed(ServerPlayer player, BossDefinition boss) {
		modify(player, Attributes.MOVEMENT_SPEED, BODY, boss.body().speed() * (1 + boss.phases().speed() * stage) - 1, Operation.ADD_MULTIPLIED_BASE);
	}

	/** 원래 몸으로. 보스가 아니면 아무것도 하지 않는다. */
	public static void remove(ServerPlayer player) {
		player.removeAttached(BossFlight.STATE);
		if (player.removeAttached(BOSS) == null) {
			return;
		}
		player.removeAttached(STAGE);
		player.removeAttached(ACTION);
		player.removeAttached(TailSwipe.STATE);
		for (Holder<Attribute> attribute : CHANGED) {
			AttributeInstance instance = player.getAttribute(attribute);
			instance.removeModifier(BODY);
			instance.removeModifier(STUN);
			instance.removeModifier(SLOW);
			instance.removeModifier(CAST);
			instance.removeModifier(PULL);
		}
		player.setHealth(Math.min(player.getHealth(), player.getMaxHealth()));
	}

	/** 동작을 시작한다. ticks = 타격까지 */
	public static void act(ServerPlayer boss, String name, int ticks) {
		act(boss, name, ticks, 0);
	}

	/** 공격 동작: 타격까지 ticks, 그 뒤 rest tick 동안도 움직이지 못한다 */
	public static void act(ServerPlayer boss, String name, int ticks, int rest) {
		act(boss, name, ticks, rest, 0);
	}

	/** walk = 끝날 때까지의 이동 속도 비율 */
	public static void act(ServerPlayer boss, String name, int ticks, int rest, float walk) {
		if (boss.hasAttached(BOSS)) {
			BossAction action = new BossAction(name, ticks, rest, boss.level().getGameTime(), walk);
			boss.setAttached(ACTION, action);
			rooted = action.holdsFacing(action.start()) ? ticks + rest : 0;
			root(boss);
		}
	}

	/** 봉인·예고·공격 중에는 뛰지 못하고, 걸으며 하는 공격이 아니면 걷지도 못한다. 돌진은 서버가 보내는 속도로 움직인다. */
	private static void root(ServerPlayer boss) {
		BossAction action = boss.getAttached(ACTION);
		boolean on = rooted > 0 || action != null && action.name().equals(BossAction.SEALED) || Telegraphs.rooting(boss) || BossSkills.busy();
		toggle(boss, Attributes.MOVEMENT_SPEED, CAST, action == null ? -1 : action.walk() - 1, on);
		toggle(boss, Attributes.JUMP_STRENGTH, CAST, -1, on);
	}

	/** 하던 동작을 끝낸다. 그사이 다른 동작으로 바뀌었으면 그대로 둔다. */
	public static void endAct(ServerPlayer boss, String name) {
		BossAction action = boss.getAttached(ACTION);
		if (action != null && action.name().equals(name)) {
			act(boss, name + BossAction.END, 0);
		}
	}

	/** 컷씬 동안 공격도 이동도 하지 못하고 name 동작만 한다. 디버프와 하던 공격은 지워진다 */
	static void perform(ServerPlayer boss, String name, RaidCutscenes.Kind kind) {
		BossGuard.shift(boss, kind.ticks);
		act(boss, name, kind.ticks);
		RaidCutscenes.play(boss, kind);
	}

	/** 블록을 통과해 움직이는 중인지. 양쪽 사이드에서 쓴다 */
	public static boolean phasing(Player player) {
		BossAction action = player.getAttached(ACTION);
		return BossFlight.flying(player) || action != null && action.name().equals(BossAction.RUSH);
	}

	private static void roar(ServerPlayer boss) {
		act(boss, BossAction.ROAR, 10);
	}

	/**
	 * 단계가 올랐다: 하던 공격을 끊고, 디버프와 쿨다운을 지우고, 주변을 날려 보낸 뒤 {@link #SHIFT_TICKS} 동안 무적으로 멈춰 있다.
	 * 겉은 부서져 떨어진다. 소리는 음악의 전환음뿐이다.
	 */
	private static void shift(ServerPlayer boss) {
		boss.setAttached(STAGE, stage);
		if (definition != null) {
			speed(boss, definition);
		}
		BossInput.refresh();
		perform(boss, BossAction.SHIFT, RaidCutscenes.Kind.SHIFT);
		BossRig rig = BossParts.rig(boss);
		SkillFx.spawn(boss.level(), boss.position(), rig == null ? "boss_phase" : rig.phaseFx(), SHIFT_RADIUS, SHIFT_TICKS, boss);
		for (LivingEntity target : boss.level().getEntitiesOfClass(LivingEntity.class, boss.getBoundingBox().inflate(SHIFT_RADIUS),
				e -> Targets.canHit(boss, e) && Math.hypot(e.getX() - boss.getX(), e.getZ() - boss.getZ()) <= SHIFT_RADIUS)) {
			target.stopRiding();
			BossGuard.fling(target, boss.position(), SHIFT_PUSH, SHIFT_LIFT);
		}
		for (var block : rig == null ? List.<Block>of() : rig.debris()) {
			boss.level().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, block.defaultBlockState()), boss.getX(), boss.getY() + 7,
					boss.getZ(), 160, 2.8, 2.8, 2.8, 0.2);
		}
	}

	private static void modify(ServerPlayer player, Holder<Attribute> attribute, Identifier id, double amount, Operation operation) {
		player.getAttribute(attribute).addOrUpdateTransientModifier(new AttributeModifier(id, amount, operation));
	}

	private static void toggle(ServerPlayer player, Holder<Attribute> attribute, Identifier id, double amount, boolean on) {
		AttributeInstance instance = player.getAttribute(attribute);
		AttributeModifier now = instance.getModifier(id);
		if (!on) {
			instance.removeModifier(id);
		} else if (now == null || now.amount() != amount) {
			modify(player, attribute, id, amount, Operation.ADD_MULTIPLIED_TOTAL);
		}
	}

	/** 봉인·결전 중 매 tick: 기절·둔화, 강화 단계 */
	static void tick(MinecraftServer server) {
		ServerPlayer boss = RaidTeams.boss(server).orElse(null);
		if (boss == null || !boss.hasAttached(BOSS) || boss.isDeadOrDying() || BossRaid.bossDown()) {
			return;
		}
		boss.getFoodData().setFoodLevel(FOOD);
		boss.getFoodData().setSaturation(0);
		BossGuard.limitLasting(boss);
		boolean stunned = BossGuard.stunned(boss);
		toggle(boss, Attributes.MOVEMENT_SPEED, STUN, -1, stunned);
		toggle(boss, Attributes.JUMP_STRENGTH, STUN, -1, stunned);
		toggle(boss, Attributes.MOVEMENT_SPEED, SLOW, -BossGuard.TIME_SLOW, BossGuard.timeSlowed());
		toggle(boss, Attributes.MOVEMENT_SPEED, PULL, definition == null ? 0 : -definition.pullSlow(), BossGuard.pulled());
		rooted = Math.max(0, rooted - 1);
		root(boss);
		// 돌진은 두 칸 턱도 그대로 넘는다
		toggle(boss, Attributes.STEP_HEIGHT, CAST, 1, BossSkills.busy());
		lastHealth = boss.getHealth();
		if (definition == null) {
			return;
		}
		BossDefinition.Phases phases = definition.phases();
		while (RaidTeams.fighting(server) && !BossFlight.flying(boss) && stage < phases.at().size() && lastHealth <= boss.getMaxHealth() * phases.at().get(stage)) {
			stage++;
			shift(boss);
			for (ServerPlayer hunter : RaidTeams.hunters(server)) {
				if (RaidState.get(server).lives(hunter.getUUID()) > 0) {
					AugmentService.grantTokens(hunter, phases.tokens());
				}
			}
			Arena.restock(RaidState.get(server).slot());
			BossRaid.announce(server, Component.translatable("mayhem.raid.stage", phases.tokens()), null);
		}
	}

	/** 언제나 떠 있는 2페이즈부터의 몸인지(공허 위로 나갈 수 있음). 양쪽 사이드에서 쓴다 */
	public static boolean airborne(Player player) {
		return player.hasAttached(BOSS) && player.getAttachedOrElse(STAGE, 0) >= 1;
	}

	/** 다음 페이즈의 체력에 닿았는데 아직 바뀌지 않았다(다음 tick이나 착지한 뒤에 바뀐다) */
	public static boolean shiftDue(ServerPlayer boss) {
		return definition != null && stage < definition.phases().at().size()
				&& boss.getHealth() <= boss.getMaxHealth() * definition.phases().at().get(stage);
	}

	/** 강화 단계: 0 기본, n = 체력이 보스 정의의 n번째 경계 이하였던 적이 있음. 회복해도 내려가지 않는다. */
	public static int stage(ServerPlayer player) {
		return player.hasAttached(BOSS) ? stage : 0;
	}

	/** 보스가 받는 피해 배율(보스 고유) */
	static float damageScale() {
		return damageTaken;
	}

	/** 보스 고유의 면역과 약점. 보스가 없으면 null */
	static @Nullable BossDefinition definition() {
		return definition;
	}

	/** 테스트용: 이 판의 정의만 바꾼다 */
	static void define(BossDefinition def) {
		definition = def;
	}

	/** 인원 보정: 던지는 스킬이 커서 말고 더 노리는 토벌자 수 */
	public static int extraTargets() {
		return row == null ? 0 : row.extraTargets();
	}

	/** 몸에 적용한 인원 보정. 아직 없으면 null */
	static RaidScaling.@Nullable Row row() {
		return row;
	}

	static int killRefund() {
		return row == null ? 0 : row.killRefund();
	}

	/** 인원 보정을 적용한 액티브 쿨다운(tick) */
	public static int cooldown(int ticks) {
		return row == null ? ticks : row.cooldown(ticks);
	}
}
