package com.mayhem.raid;

import com.mayhem.ServerMemory;
import com.mayhem.combat.Targets;
import com.mayhem.network.BreathPatchPayload;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 용의 숨결 장판: 브레스가 지나간 바닥에 남아 위에 있는 대상에게 고정 피해를 준다. 범위는 생긴 순간의 바닥 칸으로 정하고 그대로 보내므로
 * 나중에 블록이 바뀌어도 그림과 판정이 같다. 시간은 보스전 tick으로 센다.
 */
public final class BreathPatches {
	/** 대상마다 이 간격으로 한 번. 장판이 몇 개 겹쳐도, 나갔다 들어와도 같다 */
	public static final int INTERVAL = 20;
	public static final float DAMAGE = 2;
	/** 남는 시간. 비행 장판은 비행이 끝난 뒤부터 */
	public static final int LASTS = 60;
	/** 브레스에 맞자마자 겹쳐 다치지 않게 */
	private static final int DELAY = 10;
	/** 바닥에서 이 높이까지. 점프로는 피할 수 없다 */
	private static final double HEIGHT = 1.5;
	private static final String LABEL = "dragon_breath";

	private static final class Patch {
		final int id;
		final ServerPlayer boss;
		final ServerLevel level;
		final Set<Long> floor;
		final AABB box;
		final int from;
		int until;
		/** 받은 플레이어. 나중에 들어온 사람에게도 보인다 */
		final Set<ServerPlayer> shown = new HashSet<>();

		Patch(int id, ServerPlayer boss, Set<Long> floor, AABB box, int until) {
			this.id = id;
			this.boss = boss;
			this.level = boss.level();
			this.floor = floor;
			this.box = box;
			this.from = now + DELAY;
			this.until = until;
		}

		boolean under(LivingEntity target) {
			return under(target.position());
		}

		boolean under(Vec3 feet) {
			// 발밑 칸의 윗면에서 HEIGHT까지
			int x = Mth.floor(feet.x);
			int z = Mth.floor(feet.z);
			for (int y = Mth.floor(feet.y - 0.001); y + 1 + HEIGHT >= feet.y; y--) {
				if (floor.contains(BlockPos.asLong(x, y, z))) {
					return true;
				}
			}
			return false;
		}
	}

	private static final List<Patch> PATCHES = ServerMemory.list();
	/** 대상 → 다음에 다칠 수 있는 tick */
	private static final Map<UUID, Integer> NEXT = ServerMemory.map();
	private static int now;
	private static int nextId;

	private BreathPatches() {
	}

	static void register() {
		PayloadTypeRegistry.clientboundPlay().register(BreathPatchPayload.TYPE, BreathPatchPayload.CODEC);
	}

	/** {@link #LASTS} 뒤 사라지는 장판 */
	public static void leave(ServerPlayer boss, Telegraph shape) {
		add(boss, shape, now + LASTS);
	}

	/** {@link #release}를 부를 때까지 남는 장판 */
	public static void hold(ServerPlayer boss, Telegraph shape) {
		add(boss, shape, Integer.MAX_VALUE);
	}

	/** 남겨 둔 장판을 모두 {@link #LASTS} 뒤 한꺼번에 지운다 */
	public static void release() {
		PATCHES.stream().filter(patch -> patch.until == Integer.MAX_VALUE).forEach(patch -> patch.until = now + LASTS);
	}

	/** 이 자리에 서면 장판을 밟는지 */
	public static boolean at(Vec3 feet) {
		return PATCHES.stream().anyMatch(patch -> patch.box.contains(feet) && patch.under(feet));
	}

	public static int count() {
		return PATCHES.size();
	}

	private static void add(ServerPlayer boss, Telegraph shape, int until) {
		Set<Long> floor = new HashSet<>();
		Vec3 at = shape.at();
		double reach = shape.reach();
		for (int x = Mth.floor(at.x - reach); x <= Mth.floor(at.x + reach); x++) {
			for (int z = Mth.floor(at.z - reach); z <= Mth.floor(at.z + reach); z++) {
				if (shape.progress(x + 0.5, z + 0.5) < 0) {
					continue;
				}
				for (BlockPos pos : shape.surfaces(boss.level(), x, z)) {
					if (shape.reaches(boss.level(), new Vec3(x + 0.5, pos.getY() + 1, z + 0.5))) {
						floor.add(pos.asLong());
					}
				}
			}
		}
		if (!floor.isEmpty()) {
			PATCHES.add(new Patch(++nextId, boss, floor, new AABB(at.x - reach - 1, at.y - Telegraph.BELOW - 1, at.z - reach - 1,
					at.x + reach + 1, at.y + Telegraph.ABOVE + 1 + HEIGHT, at.z + reach + 1), until));
		}
	}

	static void tick() {
		now++;
		PATCHES.removeIf(patch -> {
			if (patch.until == Integer.MAX_VALUE && (patch.boss.isRemoved() || !BossFlight.flying(patch.boss))) {
				// 나는 도중에 끊겼다
				patch.until = now + LASTS;
			}
			if (now < patch.until) {
				return false;
			}
			hide(patch);
			return true;
		});
		for (Patch patch : List.copyOf(PATCHES)) {
			for (ServerPlayer player : patch.level.players()) {
				if (patch.shown.add(player) && ServerPlayNetworking.canSend(player, BreathPatchPayload.TYPE)) {
					ServerPlayNetworking.send(player, new BreathPatchPayload(patch.id, List.copyOf(patch.floor)));
				}
			}
			if (now < patch.from) {
				continue;
			}
			for (LivingEntity target : patch.level.getEntitiesOfClass(LivingEntity.class, patch.box,
					e -> now >= NEXT.getOrDefault(e.getUUID(), 0) && Targets.canHit(patch.boss, e) && patch.under(e))) {
				if (FixedDamage.deal(target, DAMAGE, patch.boss, LABEL)) {
					NEXT.put(target.getUUID(), now + INTERVAL);
				}
			}
		}
	}

	private static void hide(Patch patch) {
		for (ServerPlayer player : patch.shown) {
			if (!player.isRemoved() && ServerPlayNetworking.canSend(player, BreathPatchPayload.TYPE)) {
				ServerPlayNetworking.send(player, new BreathPatchPayload(patch.id, List.of()));
			}
		}
	}

	/** 판이 끝났다 */
	static void clear() {
		PATCHES.forEach(BreathPatches::hide);
		PATCHES.clear();
		NEXT.clear();
		now = 0;
	}
}
