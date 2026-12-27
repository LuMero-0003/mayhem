package com.mayhem.client.fx;

import com.mayhem.network.DamageNumberPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;

/**
 * 내가 준 피해량 표시(S2C {@code mayhem:damage_number}, 서버가 때린 본인에게만 보냄). 바닐라 tick 기즈모 글자로
 * 대상 머리 위에 숫자를 띄우고 위로 떠오르며 사라진다.
 * <ul>
 * <li>일반: 주황 숫자만.</li>
 * <li>증강 치명타: 치명타 연출(후처리 {@code crit})과 같은 붉은 숫자(치명타음은 서버가 대상 위치에서 재생).</li>
 * <li>바닐라 낙하 치명타만: 일반 피해처럼 주황 숫자(연출·효과음 없음).</li>
 * <li>보스전 보스의 부위: 약점(배율 1 초과)은 크고 노란 숫자, 단단한 부위(1 미만)는 회색 숫자. 배율에도 곱한다.</li>
 * <li>배율이 1이 아니면 위에 작은 흰 글씨로 최종 배율(둘 다면 곱한 값).</li>
 * </ul>
 */
public final class DamageNumbers {
	/** 표시 시간(tick)과 떠오르는 높이(칸). 2026-12-12: 너무 빨리 올라가서 24 tick·0.9칸 → 28 tick·0.75칸, 시작 속도도 완만하게. */
	private static final int LIFE = 28;
	private static final double RISE = 0.75;
	private static final int ORANGE = 0xFFFF9A2E;
	private static final int CRIT = 0xFFFF3A28;
	private static final int WEAK = 0xFFFFE84A;
	private static final int TOUGH = 0xFFA8A8B0;
	private static final int WHITE = 0xFFFFFFFF;
	private static final float NUMBER_SCALE = 0.4F;
	private static final float CRIT_SCALE = 0.5F;
	private static final float MULTIPLIER_SCALE = 0.22F;
	/** 보스전의 보스: 이보다 멀면 거리에 비례해 키워 화면에서 같은 크기로 보인다(칸) */
	private static final double BOSS_NEAR = 7;
	/** 보스가 보는 숫자: 탑뷰 카메라가 34칸 떨어져 있어 5배로(두 배는 1080p에서 8픽셀이라 읽기 어려웠다) */
	private static final float BOSS_VIEW = 5;
	/** 토벌자의 가까운 탑뷰 */
	private static final float HUNTER_VIEW = 2;

	private record Entry(Vec3 at, String text, float multiplier, boolean crit, float part, boolean boss, double drift) {
		int color() {
			return crit ? CRIT : part > 1 ? WEAK : part < 1 ? TOUGH : ORANGE;
		}
	}

	private static final class Live {
		final Entry entry;
		int age;

		Live(Entry entry) {
			this.entry = entry;
		}
	}

	private static final List<Live> LIVE = new ArrayList<>();

	private DamageNumbers() {
	}

	public static void accept(DamageNumberPayload payload) {
		Minecraft minecraft = Minecraft.getInstance();
		float multiplier = payload.critMultiplier() * (payload.vanillaCrit() ? 1.5F : 1F) * payload.part();
		// 아수라장 치명타만 치명타로 꾸민다(바닐라 낙하 치명타는 배율 표시만)
		boolean crit = payload.critMultiplier() > 1.0001F;
		double drift = (minecraft.level != null ? minecraft.level.getRandom().nextDouble() - 0.5 : 0) * 0.6;
		if (LIVE.size() > 64) {
			LIVE.removeFirst();
		}
		LIVE.add(new Live(new Entry(new Vec3(payload.x(), payload.y() + 0.3, payload.z()), format(payload.amount()),
				multiplier, crit, payload.part(),
				minecraft.level != null && com.mayhem.raid.BossGuard.isBoss(minecraft.level.getEntity(payload.entityId())), drift)));
		if (crit) {
			VisualCueManager.play("crit", 6);
			// 치명타음은 서버가 대상 위치에서 skill.crit(전용 효과음)으로 재생한다. 본인 전용 바닐라 소리는 겹쳐서 뺐다(2026-12-12)
		}
	}

	/** 소수점 한 자리(정수면 정수만). */
	static String format(float amount) {
		float rounded = Math.round(amount * 10F) / 10F;
		return rounded == Math.round(rounded) ? Integer.toString(Math.round(rounded))
				: String.format(Locale.ROOT, "%.1f", rounded);
	}

	/** 배율: 소수점 둘째 자리까지, 끝의 0은 뺀다(x1.5, x2.25). */
	static String multiplier(float value) {
		String text = String.format(Locale.ROOT, "%.2f", value);
		return text.replaceAll("0+$", "").replaceAll("\\.$", "");
	}

	public static void reset() {
		LIVE.clear();
	}

	/** 글자를 키우는 배율. atBoss = 보스가 맞은 숫자 */
	public static float zoom(boolean atBoss, Vec3 at) {
		if (com.mayhem.client.raid.TopView.boss()) {
			return BOSS_VIEW;
		}
		if (com.mayhem.client.raid.HunterView.on()) {
			return HUNTER_VIEW;
		}
		var player = Minecraft.getInstance().player;
		return atBoss && player != null ? (float) Math.max(1, player.getEyePosition().distanceTo(at) / BOSS_NEAR) : 1F;
	}

	public static void tick(Minecraft minecraft) {
		LIVE.removeIf(live -> ++live.age >= LIFE);
		if (LIVE.isEmpty() || minecraft.level == null) {
			return;
		}
		try (var collection = minecraft.collectPerTickGizmos()) {
			for (Live live : LIVE) {
				Entry e = live.entry;
				float t = live.age / (float) LIFE;
				float alpha = Math.clamp((1F - t) * 2.2F, 0F, 1F);
				// 처음엔 빠르게, 점점 느리게 떠오른다
				Vec3 at = e.at().add(e.drift() * t, RISE * (1 - Math.pow(1 - t, 1.8)), 0);
				float pop = e.crit() ? CRIT_SCALE * (1F + 0.35F * Math.max(0F, 1F - live.age / 4F)) : e.part() > 1 ? CRIT_SCALE : NUMBER_SCALE;
				float far = zoom(e.boss(), at);
				Gizmos.billboardText(e.text(), at,
						TextGizmo.Style.forColorAndCentered(ARGB.multiplyAlpha(e.color(), alpha)).withScale(pop * far))
						.setAlwaysOnTop();
				if (Math.abs(e.multiplier() - 1F) > 0.0001F) {
					Gizmos.billboardText("x" + multiplier(e.multiplier()), at.add(0, 0.26 * far, 0),
							TextGizmo.Style.forColorAndCentered(ARGB.multiplyAlpha(e.part() < 1 ? TOUGH : WHITE, alpha)).withScale(MULTIPLIER_SCALE * far))
							.setAlwaysOnTop();
				}
			}
		}
	}
}
