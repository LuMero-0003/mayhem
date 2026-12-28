package com.mayhem.raid;

import com.mayhem.ServerMemory;
import com.mayhem.combat.Targets;
import com.mayhem.network.TelegraphPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 예고 후 시전: 범위를 먼저 보여 주고 시간이 다 차는 순간 그 안에 남아 있는 대상만 맞는다. 보스전 tick으로 센다. */
public final class Telegraphs {
	static final class Cast {
		final int id;
		final ServerPlayer caster;
		final ServerLevel level;
		/** 따라다니는 예고는 매 tick 자리가 바뀐다 */
		Telegraph shape;
		final Consumer<List<LivingEntity>> onHit;
		/** 다 찰 때까지 시전자가 멈춰 있어야 하는지 */
		final boolean roots;
		int left;

		Cast(int id, ServerPlayer caster, Telegraph shape, boolean roots, Consumer<List<LivingEntity>> onHit) {
			this.id = id;
			this.caster = caster;
			this.level = caster.level();
			this.shape = shape;
			this.roots = roots;
			this.onHit = onHit;
			this.left = shape.ticks();
		}
	}

	private static final List<Cast> CASTS = ServerMemory.list();
	private static int nextId;

	private Telegraphs() {
	}

	/** 지금 떠 있는 예고 */
	static List<Cast> casts() {
		return List.copyOf(CASTS);
	}

	/** 떠 있는 예고 하나(봇이 본다). left = 들어갈 때까지 남은 tick */
	public record Pending(int id, ServerPlayer caster, Telegraph shape, int left) {
	}

	public static List<Pending> pending() {
		return CASTS.stream().map(cast -> new Pending(cast.id, cast.caster, cast.shape, cast.left)).toList();
	}

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(TelegraphPayload.TYPE, TelegraphPayload.CODEC);
	}

	/** 예고를 띄우고 다 차면 onHit(맞은 대상들)을 한 번 부른다. 아무도 없어도 부른다. */
	public static int cast(ServerPlayer caster, Telegraph telegraph, Consumer<List<LivingEntity>> onHit) {
		return cast(caster, telegraph, true, onHit);
	}

	/** 이미 던진 것처럼 시전자가 그사이 움직이고 다른 공격을 해도 되는 예고. 기절·페이즈 전환·사망에는 함께 사라진다 */
	public static int release(ServerPlayer caster, Telegraph telegraph, Consumer<List<LivingEntity>> onHit) {
		return cast(caster, telegraph, false, onHit);
	}

	private static int cast(ServerPlayer caster, Telegraph telegraph, boolean roots, Consumer<List<LivingEntity>> onHit) {
		Cast cast = new Cast(++nextId, caster, telegraph, roots, onHit);
		CASTS.add(cast);
		show(cast.level, cast.id, Optional.of(telegraph));
		return cast.id;
	}

	/** 판정 없이 보여 주기만(모양 확인용) */
	public static void show(ServerLevel level, Telegraph telegraph) {
		show(level, ++nextId, Optional.of(telegraph));
	}

	private static void show(ServerLevel level, int id, Optional<Telegraph> telegraph) {
		TelegraphPayload payload = new TelegraphPayload(id, telegraph);
		for (ServerPlayer player : level.players()) {
			if (ServerPlayNetworking.canSend(player, TelegraphPayload.TYPE)) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}

	/** 시전자의 예고를 모두 지운다(기절·사망·판 종료). 공격은 나가지 않는다. */
	public static void cancel(ServerPlayer caster) {
		cancelIf(cast -> cast.caster == caster);
	}

	/** 예고 하나만 지운다 */
	public static void cancel(int id) {
		cancelIf(cast -> cast.id == id);
	}

	static void cancelAll() {
		cancelIf(cast -> true);
	}

	private static void cancelIf(java.util.function.Predicate<Cast> filter) {
		CASTS.removeIf(cast -> {
			if (!filter.test(cast)) {
				return false;
			}
			show(cast.level, cast.id, Optional.empty());
			return true;
		});
	}

	public static boolean casting(ServerPlayer caster) {
		return CASTS.stream().anyMatch(cast -> cast.caster == caster);
	}

	/** 시전자를 붙잡아 두는 예고가 떠 있는지 */
	static boolean rooting(ServerPlayer caster) {
		return CASTS.stream().anyMatch(cast -> cast.caster == caster && cast.roots);
	}

	static void tick() {
		cancelIf(cast -> cast.caster.isDeadOrDying() || cast.caster.isRemoved() || cast.caster.level() != cast.level);
		for (Cast cast : CASTS) {
			Entity followed = cast.shape.follow() < 0 ? null : cast.level.getEntity(cast.shape.follow());
			if (followed != null) {
				cast.shape = cast.shape.at(followed.position());
			}
		}
		List<Cast> ready = new ArrayList<>();
		CASTS.removeIf(cast -> {
			if (--cast.left > 0) {
				return false;
			}
			ready.add(cast);
			return true;
		});
		// onHit이 새 예고를 띄우거나 시전을 취소할 수 있으므로 목록에서 뺀 뒤에 부른다
		for (Cast cast : ready) {
			cast.onHit.accept(targets(cast.caster, cast.shape));
		}
	}

	/** 지금 범위 안에 있는, 시전자가 맞힐 수 있는 대상 */
	public static List<LivingEntity> targets(ServerPlayer caster, Telegraph shape) {
		Vec3 at = shape.at();
		double reach = shape.reach() + 2;
		AABB box = new AABB(at.x - reach, at.y - Telegraph.BELOW - 1, at.z - reach, at.x + reach, at.y + Telegraph.ABOVE + 1, at.z + reach);
		return caster.level().getEntitiesOfClass(LivingEntity.class, box, e -> Targets.canHit(caster, e) && touches(shape, e)
				&& shape.reaches(caster.level(), e.position()));
	}

	/** 플레이어 크기까지는 발 가운데가 기준(보이는 그대로), 더 큰 몸은 넘치는 만큼 너그럽게 */
	private static boolean touches(Telegraph shape, LivingEntity entity) {
		Vec3 feet = entity.position();
		if (shape.contains(feet)) {
			return true;
		}
		double extra = entity.getBbWidth() / 2 - 0.3;
		if (extra <= 0.05) {
			return false;
		}
		for (int i = 0; i < 8; i++) {
			double angle = Math.PI * i / 4;
			if (shape.contains(feet.add(Math.cos(angle) * extra, 0, Math.sin(angle) * extra))) {
				return true;
			}
		}
		return false;
	}
}
