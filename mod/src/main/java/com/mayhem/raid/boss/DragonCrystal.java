package com.mayhem.raid.boss;

import com.mayhem.Mayhem;
import com.mayhem.combat.DamageCredit;
import com.mayhem.pet.TamerBonus;
import com.mayhem.raid.BossGuard;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * 드래곤을 회복시키는 엔드 수정. 피해량과 상관없이 토벌대가 {@link #MAX_HITS}대 때리면 깨진다. 생명체라서 휩쓸기와 증강 스킬에도 맞는다.
 * 움직이지 않고 저장하지 않는다. 규칙은 {@link EndCrystals}.
 */
public class DragonCrystal extends Mob {
	public static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Mayhem.id("dragon_crystal"));
	public static final EntityType<DragonCrystal> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY,
			EntityType.Builder.<DragonCrystal>of(DragonCrystal::new, MobCategory.MISC).sized(1.6F, 2.2F).noSave().noSummon().fireImmune()
					.clientTrackingRange(8).updateInterval(10).build(KEY));
	public static final int MAX_HITS = 5;

	private static final EntityDataAccessor<Integer> HITS = SynchedEntityData.defineId(DragonCrystal.class, EntityDataSerializers.INT);
	/** 광선이 이어진 수정의 엔티티 id. 없으면 -1 */
	private static final EntityDataAccessor<Integer> LINK = SynchedEntityData.defineId(DragonCrystal.class, EntityDataSerializers.INT);

	/** 보스에게 회복 광선을 쏘는 중 */
	private static final EntityDataAccessor<Boolean> HEALING = SynchedEntityData.defineId(DragonCrystal.class, EntityDataSerializers.BOOLEAN);

	/** 처음부터 기둥에 박혀 있던 것 */
	boolean pillar;
	/** 때린 사람 → 다시 셀 수 있는 tick */
	final Map<UUID, Integer> hitBy = new HashMap<>();
	/** 켜질 광선의 상대와 켜지는 tick */
	@Nullable DragonCrystal next;
	int linkAt;

	public DragonCrystal(EntityType<? extends DragonCrystal> type, Level level) {
		super(type, level);
		setNoAi(true);
		setNoGravity(true);
	}

	public static void register() {
		FabricDefaultAttributeRegistry.register(TYPE, Mob.createMobAttributes().add(Attributes.KNOCKBACK_RESISTANCE, 1));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(HITS, MAX_HITS);
		builder.define(LINK, -1);
		builder.define(HEALING, false);
	}

	/** 깨질 때까지 남은 대 */
	public int hits() {
		return entityData.get(HITS);
	}

	void setHits(int hits) {
		entityData.set(HITS, hits);
	}

	void setLink(@Nullable DragonCrystal other) {
		entityData.set(LINK, other == null ? -1 : other.getId());
	}

	void setHealing(boolean healing) {
		entityData.set(HEALING, healing);
	}

	public boolean healing() {
		return entityData.get(HEALING);
	}

	/** 광선이 이어진 수정. 없으면 null */
	public @Nullable Entity link() {
		int id = entityData.get(LINK);
		return id < 0 ? null : level().getEntity(id);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (isRemoved() || amount <= 0) {
			return false;
		}
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			// /kill
			discard();
			return true;
		}
		ServerPlayer hitter = DamageCredit.attacker(this, source);
		if (hitter == null && source.getEntity() != null) {
			hitter = TamerBonus.creditedPlayer(level.getServer(), source.getEntity());
		}
		return hitter != null && !BossGuard.isBoss(hitter) && EndCrystals.hit(this, hitter);
	}

	@Override
	public boolean addEffect(MobEffectInstance effect, @Nullable Entity source) {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	protected void doPush(Entity entity) {
	}

	@Override
	public boolean canBeLeashed() {
		return false;
	}

	@Override
	public boolean canFreeze() {
		return false;
	}

	@Override
	public boolean canUsePortal(boolean ignorePassenger) {
		return false;
	}

	@Override
	public void checkDespawn() {
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}
}
