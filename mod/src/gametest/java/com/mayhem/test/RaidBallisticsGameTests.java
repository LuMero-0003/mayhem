package com.mayhem.test;

import com.mayhem.combat.Ballistics;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** 토벌자 탑뷰의 낙차 보정(combat/Ballistics): 바닐라 투사체가 겨눈 곳을 지나간다 */
public class RaidBallisticsGameTests {
	@GameTest
	public void arrowsReachTheAim(GameTestHelper helper) {
		var level = helper.getLevel();
		reaches(helper, new Arrow(level, 0, 0, 0, new ItemStack(Items.ARROW), null), Ballistics.ARROW, false, 3, new Vec3(0, -1.5, 24), 0.15);
	}

	@GameTest
	public void weakArrowsReachTheAim(GameTestHelper helper) {
		var level = helper.getLevel();
		reaches(helper, new Arrow(level, 0, 0, 0, new ItemStack(Items.ARROW), null), Ballistics.ARROW, false, 1.2, new Vec3(0, 2, 14), 0.15);
	}

	@GameTest
	public void snowballsReachTheAim(GameTestHelper helper) {
		reaches(helper, new Snowball(helper.getLevel(), 0, 0, 0, new ItemStack(Items.SNOWBALL)), Ballistics.THROWN, true, 1.5, new Vec3(0, -1.5, 15), 0.15);
	}

	@GameTest
	public void potionsReachTheAim(GameTestHelper helper) {
		reaches(helper, new ThrownSplashPotion(helper.getLevel(), 0, 0, 0, new ItemStack(Items.SPLASH_POTION)), Ballistics.POTION, true, 0.5, new Vec3(0, -1.5, 5), 0.15);
	}

	/** 하늘에서 던져 지나간 길과 목표의 거리를 잰다. 시험 구역 밖은 서버가 돌리지 않으므로 직접 움직인다 */
	private static void reaches(GameTestHelper helper, Projectile shot, double gravity, boolean thrown, double speed, Vec3 aim, double miss) {
		Vec3 last = helper.absoluteVec(new Vec3(3.5, 60, 3.5));
		Vec3 goal = last.add(aim);
		double rad = Math.toRadians(Ballistics.pitch(aim.horizontalDistance(), aim.y, speed, gravity, thrown));
		shot.setPos(last);
		shot.shoot(0, -Math.sin(rad), Math.cos(rad), (float) speed, 0);
		double best = Double.MAX_VALUE;
		for (int t = 0; t < 60; t++) {
			shot.tick();
			Vec3 step = shot.position().subtract(last);
			Vec3 to = goal.subtract(last);
			double along = step.lengthSqr() < 1e-6 ? 0 : Math.clamp(to.dot(step) / step.lengthSqr(), 0, 1);
			best = Math.min(best, to.distanceTo(step.scale(along)));
			last = shot.position();
		}
		shot.discard();
		if (best > miss) {
			helper.fail("missed by " + best);
		}
		helper.succeed();
	}
}
