package com.mayhem.raid.bot;

import com.mayhem.augment.effect.ActiveEffect;
import com.mayhem.combat.Cleric;
import com.mayhem.combat.Targets;
import com.mayhem.raid.RaidSupport;
import com.mayhem.skill.ActiveLoadout;
import com.mayhem.skill.SkillService;
import com.mayhem.skill.Targeting;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;

/** 토벌자 봇이 액티브 스킬을 언제 쓰는지. 스킬마다 쓰임새와 닿는 거리를 적어 두고, 모르는 스킬은 가까운 공격으로 본다. */
final class BotSkills {
	enum Use {
		/** 보스가 이 거리 안이면 보스를 보고 쓴다 */
		STRIKE,
		/** 보스가 이 거리 안이고 발밑이 위험하지 않으면 켠다 */
		BOOST,
		/** 이 거리 안의 아군이 다쳤을 때 */
		HEAL,
		/** 이 거리 안의 아군(나 포함)이 싸우는 동안 */
		AID,
		/** 많이 다쳤을 때 */
		RECOVER,
		/** 피하지 못할 공격이 오거나 체력이 낮을 때 */
		GUARD,
		/** 피할 자리로 빨리 갈 때. 거리 = 옮겨 가는 칸 수 */
		ESCAPE,
		/** 보스의 등 뒤로 */
		BEHIND,
		/** 걸린 디버프를 지울 때 */
		CLEANSE,
		/** 보스에게는 소용없다 */
		NEVER
	}

	record Rule(Use use, double range) {
	}

	private static final Map<String, Rule> RULES = new HashMap<>();

	private static void rule(Use use, double range, String... skills) {
		for (String skill : skills) {
			RULES.put(skill, new Rule(use, range));
		}
	}

	static {
		rule(Use.STRIKE, 3, "hundred_fists", "bramble_wall");
		rule(Use.STRIKE, 3.5, "spin_slash");
		rule(Use.STRIKE, 4.5, "spear_whirl");
		rule(Use.STRIKE, 6, "shockwave", "titan", "dragon_breath");
		rule(Use.STRIKE, 7.5, "blood_magic", "tidal_wave");
		rule(Use.STRIKE, 9, "sonic_blast", "tnt_toss", "poison_flask");
		rule(Use.STRIKE, 11, "earthquake", "water_jet", "summon_storm", "frost_zone");
		rule(Use.STRIKE, 14, "turret", "bee_lord", "water_bomb", "body_slam");
		rule(Use.STRIKE, 22, "blizzard", "rainstorm", "whirlpool", "gravity_well", "vine_snare", "meteor");
		rule(Use.BOOST, 6, "thunder_god", "sandevistan");
		rule(Use.BOOST, 10, "berserk");
		rule(Use.HEAL, 8, "healing_bell");
		rule(Use.HEAL, 5, "mending_mist");
		rule(Use.AID, 16, "war_drum", "swift_order", "aid_shield");
		rule(Use.AID, 8, "blessing");
		rule(Use.AID, 6, "shield_beacon");
		rule(Use.RECOVER, 0, "wound_rewind", "time_rewind");
		rule(Use.GUARD, 0, "emergency_barrier", "karma", "ice_shell", "phase_shift", "guardian_dome", "decoy", "smoke_bomb", "portable_cover",
				"instant_fort", "blade_ward", "reflect_veil");
		rule(Use.ESCAPE, 8, "dash", "flame_dash");
		rule(Use.ESCAPE, 14, "teleport");
		rule(Use.BEHIND, 15, "shadow_step");
		rule(Use.CLEANSE, 0, "iron_will");
		rule(Use.NEVER, 0, "frozen_moment");
	}

	static Rule rule(String skill) {
		return RULES.getOrDefault(skill, new Rule(Use.STRIKE, 5));
	}

	static boolean known(String skill) {
		return RULES.containsKey(skill);
	}

	/** 지금 상황 */
	record Situation(@Nullable ServerPlayer boss, BotDodge.@Nullable Escape escape, boolean melee, double lost) {
	}

	private BotSkills() {
	}

	/** 쓸 만한 스킬 하나를 쓴다. 썼으면 true */
	static boolean use(BotBody bot, Situation now) {
		ServerPlayer player = bot.player();
		List<Map.@Nullable Entry<Identifier, ActiveEffect>> slots = SkillService.loadout(player);
		for (int slot = 0; slot < slots.size(); slot++) {
			var entry = slots.get(slot);
			if (entry == null || SkillService.onCooldown(player, entry.getKey())) {
				continue;
			}
			String skill = entry.getValue().skill();
			if (wants(bot, now, skill) && cast(player, slot, skill)) {
				bot.note("skill " + skill);
				return true;
			}
		}
		return false;
	}

	private static boolean cast(ServerPlayer player, int slot, String skill) {
		if (SkillService.useActive(player, slot) != SkillService.Result.OK) {
			return false;
		}
		if (Targeting.targeted(skill)) {
			Targeting.confirm(player);
		}
		return true;
	}

	/** 지금 쓸 때인지. 쓸 때면 그 스킬에 맞는 곳을 본다 */
	private static boolean wants(BotBody bot, Situation now, String skill) {
		ServerPlayer player = bot.player();
		ServerPlayer boss = now.boss();
		Rule rule = rule(skill);
		float health = player.getHealth() / player.getMaxHealth();
		boolean cornered = now.escape() != null && now.escape().hits() > 0 && now.escape().left() <= 12;
		return switch (rule.use()) {
			case STRIKE, BOOST -> {
				if (boss == null || now.escape() != null || !Targets.within(boss, player.position(), rule.range())
						|| skill.equals("blood_magic") && player.getHealth() < 10
						// 던진 TNT에 내가 맞지 않게
						|| skill.equals("tnt_toss") && Targets.within(boss, player.position(), 5)) {
					yield false;
				}
				// 바닥에 떨어지는 스킬은 발밑을, 나머지는 몸통을
				bot.look(boss.position().add(0, Targeting.targeted(skill) || skill.equals("meteor") ? 0.5 : Math.min(3, boss.getBbHeight() * 0.4), 0));
				yield true;
			}
			case HEAL -> allies(player, rule.range()).stream().mapToDouble(e -> Math.min(6, e.getMaxHealth() - e.getHealth())).sum() >= 6
					&& (now.escape() == null || !skill.equals("mending_mist"));
			case AID -> boss != null && Targets.within(boss, player.position(), 24) && !allies(player, rule.range()).isEmpty();
			case RECOVER -> skill.equals("time_rewind") ? health < 0.35 && now.lost() >= 6 : health < 0.6 && now.lost() >= 6;
			case GUARD -> cornered || health < 0.3 && boss != null && Targets.within(boss, player.position(), 12);
			case ESCAPE -> {
				if (now.escape() == null || now.escape().hits() > 0 || now.escape().to().distanceTo(player.position()) < 4
						|| rule.range() > now.escape().to().distanceTo(player.position()) * 2 && skill.contains("dash")) {
					yield false;
				}
				bot.look(now.escape().to().add(0, skill.equals("teleport") ? 0.1 : player.getEyeHeight(), 0));
				yield true;
			}
			case BEHIND -> {
				if (boss == null || !now.melee() || now.escape() != null || BotAim.behind(boss, player.position()) || !Targets.within(boss, player.position(), rule.range())) {
					yield false;
				}
				bot.look(boss.position().add(0, boss.getBbHeight() * 0.4, 0));
				yield true;
			}
			case CLEANSE -> player.getActiveEffects().stream().filter(e -> e.getEffect().value().getCategory() == MobEffectCategory.HARMFUL).count() > 0;
			case NEVER -> false;
		};
	}

	/** 다른 토벌자를 포함한 아군(동물 제외) */
	static List<LivingEntity> allies(ServerPlayer player, double range) {
		return Cleric.allies(player, RaidSupport.radius(player, range)).stream().filter(ServerPlayer.class::isInstance).toList();
	}

	/** 자주 쓰이는 것부터 칸에 넣는다 */
	static void arrange(ServerPlayer player) {
		List<Identifier> owned = ActiveLoadout.ownedActives(player);
		int slots = ActiveLoadout.slotCount(player);
		if (owned.size() <= slots) {
			return;
		}
		var effects = new HashMap<Identifier, String>();
		for (Identifier id : owned) {
			com.mayhem.augment.AugmentRegistry.get(player.level().getServer(), id).stream().flatMap(def -> def.effects().stream())
					.filter(ActiveEffect.class::isInstance).findFirst().ifPresent(effect -> effects.put(id, ((ActiveEffect) effect).skill()));
		}
		List<Identifier> wanted = owned.stream().sorted(Comparator.comparingInt((Identifier id) -> rank(rule(effects.getOrDefault(id, "")).use()))).limit(slots).toList();
		Identifier[] now = ActiveLoadout.slots(player);
		for (Identifier id : wanted) {
			if (java.util.Arrays.asList(now).contains(id)) {
				continue;
			}
			for (int slot = 0; slot < slots; slot++) {
				if (now[slot] == null || !wanted.contains(now[slot])) {
					ActiveLoadout.move(player, id, slot);
					now = ActiveLoadout.slots(player);
					break;
				}
			}
		}
	}

	private static int rank(Use use) {
		return switch (use) {
			case HEAL -> 0;
			case STRIKE -> 1;
			case AID -> 2;
			case BOOST -> 3;
			case GUARD -> 4;
			case RECOVER -> 5;
			case ESCAPE -> 6;
			case BEHIND -> 7;
			case CLEANSE -> 8;
			case NEVER -> 9;
		};
	}
}
