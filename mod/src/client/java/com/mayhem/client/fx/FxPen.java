package com.mayhem.client.fx;

import static com.mayhem.client.fx.SkillFxWater.hash;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Arrays;
import java.util.Comparator;
import java.util.function.IntFunction;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 증강 이펙트를 그리는 붓: 텍스처 하나에 모양을 그린다. 좌표는 이펙트의 자리 기준.
 * 26.4는 뒤집힌 면을 어둡게 칠하므로 모든 면은 카메라를 향한 쪽만 그리고, 카메라에 닿을 만큼 가까우면 옅어진다.
 */
final class FxPen {
	static final float TAU = (float) (Math.PI * 2);

	/** 면 위의 한 점: x, y, z, u, v, 투명도 */
	@FunctionalInterface
	interface Shape {
		float[] at(float u, float t);
	}

	@FunctionalInterface
	interface Along {
		float at(float t);
	}

	/** 카메라 자리와 화면의 오른쪽·위(이펙트 기준) */
	record View(Vec3 eye, Vector3f right, Vector3f up) {
	}

	record Puff(double x, double y, double z, float size, float turn, float alpha) {
	}

	private final PoseStack.Pose pose;
	private final VertexConsumer buffer;
	private final View view;
	/** 빛을 더하는 혼합: 알파 대신 색을 어둡게 해 옅어진다 */
	private final boolean glow;
	private float[] tint = {1, 1, 1};
	/** 면의 방향에 따른 음영 없이 언제나 밝게(눈발처럼 스스로 밝은 것) */
	private boolean flat;

	FxPen(PoseStack.Pose pose, VertexConsumer buffer, View view, boolean glow) {
		this.pose = pose;
		this.buffer = buffer;
		this.view = view;
		this.glow = glow;
	}

	/** 이제부터 곱할 색(0xRRGGBB) */
	FxPen tint(int color) {
		tint = new float[] {(color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F};
		return this;
	}

	FxPen flat() {
		flat = true;
		return this;
	}

	// ---- 면 ----

	void grid(int across, int steps, Shape shape) {
		float[][] low = row(shape, across, 0);
		for (int j = 1; j <= steps; j++) {
			float[][] high = row(shape, across, (float) j / steps);
			for (int i = 0; i < across; i++) {
				face(low[i], low[i + 1], high[i + 1], high[i]);
			}
			low = high;
		}
	}

	private static float[][] row(Shape shape, int across, float t) {
		float[][] points = new float[across + 1][];
		for (int i = 0; i <= across; i++) {
			points[i] = shape.at((float) i / across, t);
		}
		return points;
	}

	private void face(float[]... c) {
		float[] near = new float[4];
		for (int k = 0; k < 4; k++) {
			near[k] = Math.clamp((float) (Math.sqrt(view.eye.distanceToSqr(c[k][0], c[k][1], c[k][2])) - 0.45) / 1.3F, 0F, 1F);
		}
		face(pose, buffer, view.eye, tint, glow, flat, near, c);
	}

	/** 언제나 카메라를 향하는 사각형. near = 꼭짓점마다 투명도에 곱할 값(null이면 1) */
	static void face(PoseStack.Pose pose, VertexConsumer buffer, Vec3 eye, float[] tint, boolean glow, boolean flat, float[] near, float[]... c) {
		if (c[0][5] <= 0.01F && c[1][5] <= 0.01F && c[2][5] <= 0.01F && c[3][5] <= 0.01F) {
			return;
		}
		Vector3f normal = new Vector3f(c[2][0] - c[0][0], c[2][1] - c[0][1], c[2][2] - c[0][2])
				.cross(c[3][0] - c[1][0], c[3][1] - c[1][1], c[3][2] - c[1][2]);
		if (normal.lengthSquared() < 1e-10F) {
			return;
		}
		normal.normalize();
		boolean front = normal.x * (eye.x - c[0][0]) + normal.y * (eye.y - c[0][1]) + normal.z * (eye.z - c[0][2]) >= 0;
		if (!front) {
			normal.negate();
		}
		if (flat) {
			normal.set(0, 1, 0);
		}
		for (int k = 0; k < 4; k++) {
			int at = front ? k : 3 - k;
			float[] v = c[at];
			float a = Math.clamp(v[5], 0F, 1F) * (near == null ? 1 : near[at]);
			float shade = glow ? a : 1;
			buffer.addVertex(pose, v[0], v[1], v[2]).setColor(tint[0] * shade, tint[1] * shade, tint[2] * shade, a).setUv(v[3], v[4]).setOverlay(OverlayTexture.NO_OVERLAY)
					.setLight(0xF000F0).setNormal(pose, normal.x, normal.y, normal.z);
		}
	}

	/** 바닥 그림을 가운데부터 shown까지만 드러낸다(그림의 크기 = full) */
	void floor(double x, double y, double z, float full, float shown, float turn, float alpha) {
		float part = Math.min(1, shown / full);
		grid(48, 5, (u, t) -> {
			float a = u * TAU;
			float px = (float) Math.cos(a) * t * part;
			float pz = (float) Math.sin(a) * t * part;
			float c = (float) Math.cos(turn);
			float s = (float) Math.sin(turn);
			return new float[] {(float) x + px * full, (float) y, (float) z + pz * full, 0.5F + (px * c - pz * s) * 0.5F, 0.5F + (px * s + pz * c) * 0.5F, alpha};
		});
	}

	/** 납작한 고리. v 0 = 안쪽 → 1 = 바깥, repeat = 둘레를 따라 되풀이하는 수 */
	void ring(float inner, float outer, float y, float repeat, float spin, float alpha) {
		grid(Math.clamp((int) (outer * 14), 48, 128), 2, (u, t) -> round(u, Math.max(0, inner + (outer - inner) * t), y, u * repeat + spin, t, alpha));
	}

	/** 둘레의 벽. v 0 = 아래. 위쪽 반지름과 높이가 다르면 기운다 */
	void wall(float low, float y0, float high, float y1, float repeat, float spin, float alpha) {
		grid(Math.clamp((int) (high * 14), 32, 128), 4, (u, t) -> round(u, low + (high - low) * t, y0 + (y1 - y0) * t, u * repeat + spin, 0.01F + 0.97F * t, alpha));
	}

	static float[] round(float turn, float radius, float y, float u, float v, float alpha) {
		return new float[] {(float) Math.cos(turn * TAU) * radius, y, (float) Math.sin(turn * TAU) * radius, u, v, alpha};
	}

	/** 공 모양 막: 보는 쪽 가운데는 base, 둘레는 rim만큼 진하다. squash = 세로 비율, from·to = 위에서부터 그릴 범위(0~1) */
	void dome(double cx, double cy, double cz, float r, float squash, float repeat, float spin, float from, float to, float base, float rim) {
		grid(48, 20, (u, t) -> {
			double polar = Math.PI * (from + (to - from) * t);
			double a = u * TAU + spin;
			double nx = Math.cos(a) * Math.sin(polar);
			double ny = Math.cos(polar);
			double nz = Math.sin(a) * Math.sin(polar);
			Vec3 at = new Vec3(cx + nx * r, cy + ny * r * squash, cz + nz * r);
			double facing = Math.abs(view.eye.subtract(at).normalize().dot(new Vec3(nx, ny, nz)));
			float edge = (float) Math.pow(1 - Math.min(1, facing), 2.2);
			return new float[] {(float) at.x, (float) at.y, (float) at.z, u * repeat, (from + (to - from) * t) * repeat * 0.5F, base + rim * edge};
		});
	}

	/** 여섯 모 결정: 밑동에서 dir 쪽으로 뾰족해진다 */
	void crystal(Vec3 at, Vec3 dir, float length, float width, float alpha) {
		Vec3 axis = dir.normalize();
		Vec3 side = axis.cross(Math.abs(axis.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
		Vec3 other = axis.cross(side);
		float[] far = {0, 0.62F, 1};
		float[] wide = {0.8F, 1, 0};
		for (int j = 0; j < 2; j++) {
			for (int i = 0; i < 6; i++) {
				float[][] c = new float[4][];
				for (int k = 0; k < 4; k++) {
					int step = j + (k < 2 ? 0 : 1);
					double a = (i + (k == 1 || k == 2 ? 1 : 0)) * TAU / 6;
					Vec3 p = at.add(axis.scale(far[step] * length)).add(side.scale(Math.cos(a) * width * wide[step])).add(other.scale(Math.sin(a) * width * wide[step]));
					c[k] = new float[] {(float) p.x, (float) p.y, (float) p.z, i * 0.37F + (k == 1 || k == 2 ? 0.3F : 0), far[step] * 0.9F, alpha};
				}
				if (wide[j + 1] == 0) {
					// 끝은 한 점이라 사각형의 두 변이 겹친다
					c[2][0] = c[3][0];
				}
				face(c);
			}
		}
	}

	// ---- 카메라를 향한 그림 ----

	void sprite(double x, double y, double z, float w, float h, float turn, float alpha) {
		sprite(x, y, z, w, h, turn, alpha, 0, 0, 1);
	}

	/** 카메라를 향한 고리. v 0 = 안쪽 → 1 = 바깥 */
	void hoop(double x, double y, double z, float inner, float outer, float repeat, float alpha) {
		grid(40, 2, (u, t) -> {
			float far = inner + (outer - inner) * t;
			float c = (float) Math.cos(u * TAU) * far;
			float n = (float) Math.sin(u * TAU) * far;
			return new float[] {(float) x + view.right.x * c + view.up.x * n, (float) y + view.right.y * c + view.up.y * n, (float) z + view.right.z * c + view.up.z * n, u * repeat, t, alpha};
		});
	}

	/** 네 칸 그림 가운데 하나 */
	void cell(int which, double x, double y, double z, float size, float turn, float alpha) {
		sprite(x, y, z, size, size, turn, alpha, (which & 1) * 0.5F, (which >> 1 & 1) * 0.5F, 0.5F);
	}

	private void sprite(double x, double y, double z, float w, float h, float turn, float alpha, float u, float v, float span) {
		float c = (float) Math.cos(turn);
		float n = (float) Math.sin(turn);
		Vector3f a = new Vector3f(view.right).mul(c * w).add(new Vector3f(view.up).mul(n * w));
		Vector3f b = new Vector3f(view.up).mul(c * h).sub(new Vector3f(view.right).mul(n * h));
		float px = (float) x;
		float py = (float) y;
		float pz = (float) z;
		face(new float[] {px - a.x - b.x, py - a.y - b.y, pz - a.z - b.z, u, v + span, alpha}, new float[] {px + a.x - b.x, py + a.y - b.y, pz + a.z - b.z, u + span, v + span, alpha},
				new float[] {px + a.x + b.x, py + a.y + b.y, pz + a.z + b.z, u + span, v, alpha}, new float[] {px - a.x + b.x, py - a.y + b.y, pz - a.z + b.z, u, v, alpha});
	}

	/** 움직이는 쪽의 반대로 꼬리가 늘어난 그림(그림의 아래가 머리) */
	void streak(double x, double y, double z, double vx, double vy, double vz, float size, float stretch, float alpha) {
		double across = -(vx * view.right.x + vy * view.right.y + vz * view.right.z);
		double up = -(vx * view.up.x + vy * view.up.y + vz * view.up.z);
		sprite(x, y, z, size, size * stretch, (float) Math.atan2(-across, up), alpha);
	}

	/** 네 칸 구름·불꽃 덩이들: 먼 것부터 그린다 */
	void cloud(int count, IntFunction<Puff> each) {
		Puff[] all = new Puff[count];
		Integer[] order = new Integer[count];
		for (int i = 0; i < count; i++) {
			all[i] = each.apply(i);
			order[i] = i;
		}
		Arrays.sort(order, Comparator.comparingDouble(i -> -view.eye.distanceToSqr(all[i].x, all[i].y, all[i].z)));
		for (int i : order) {
			Puff puff = all[i];
			cell(i & 3, puff.x, puff.y, puff.z, puff.size, puff.turn, puff.alpha);
		}
	}

	// ---- 줄 ----

	/** 점들을 잇는, 카메라를 향한 띠. u = 길이를 따라, v = 폭 */
	void ribbon(Vec3[] points, Along width, float repeat, float flow, Along alpha) {
		ribbon(points, width, repeat, flow, alpha, false);
	}

	/** 세로로 이어지는 그림(사슬·덩굴)을 길이를 따라 까는 띠 */
	void strand(Vec3[] points, Along width, float repeat, float flow, Along alpha) {
		ribbon(points, width, repeat, flow, alpha, true);
	}

	private void ribbon(Vec3[] points, Along width, float repeat, float flow, Along alpha, boolean upright) {
		int n = points.length;
		float[][] left = new float[n][];
		float[][] right = new float[n][];
		for (int i = 0; i < n; i++) {
			float t = i / (float) (n - 1);
			Vec3 along = points[Math.min(n - 1, i + 1)].subtract(points[Math.max(0, i - 1)]);
			Vec3 side = along.cross(view.eye.subtract(points[i]));
			side = side.lengthSqr() < 1e-8 ? new Vec3(0, 1, 0) : side.normalize();
			side = side.scale(width.at(t));
			Vec3 a = points[i].subtract(side);
			Vec3 b = points[i].add(side);
			left[i] = new float[] {(float) a.x, (float) a.y, (float) a.z, upright ? 0 : t * repeat + flow, upright ? t * repeat + flow : 0, alpha.at(t)};
			right[i] = new float[] {(float) b.x, (float) b.y, (float) b.z, upright ? 1 : t * repeat + flow, upright ? t * repeat + flow : 1, alpha.at(t)};
		}
		for (int i = 0; i + 1 < n; i++) {
			face(left[i], left[i + 1], right[i + 1], right[i]);
		}
	}

	/** 두 점 사이의 번개 자리: 가운데일수록 크게 꺾인다 */
	static Vec3[] jagged(Vec3 from, Vec3 to, int bends, double sway, int seed) {
		Vec3 along = to.subtract(from);
		Vec3 side = along.cross(Math.abs(along.normalize().y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
		Vec3 other = along.cross(side).normalize();
		Vec3[] points = new Vec3[bends + 1];
		for (int i = 0; i <= bends; i++) {
			double t = i / (double) bends;
			double much = sway * Math.min(1, Math.min(t, 1 - t) * 5);
			points[i] = from.add(along.scale(t)).add(side.scale((hash(i, seed) - 0.5) * 2 * much)).add(other.scale((hash(i, seed + 7) - 0.5) * 2 * much));
		}
		return points;
	}

	static Vec3[] line(Vec3 from, Vec3 to, int parts) {
		Vec3[] points = new Vec3[parts + 1];
		for (int i = 0; i <= parts; i++) {
			points[i] = from.lerp(to, i / (double) parts);
		}
		return points;
	}
}