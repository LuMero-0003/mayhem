package com.mayhem.raid;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 보스의 뼈대: 관절의 자세와 부위별 판정 상자. 클라이언트 모델과 부위 판정({@link BossParts})이 같은 자세 계산을 쓴다.
 * 좌표는 모델 픽셀(아래가 +y, 앞이 -z, 왼쪽이 +x, 바닥 {@link #FLOOR}). 상자는 회전 전 절대 좌표다.
 */
public abstract class BossRig {
	/** 모델의 바닥 높이(바닐라 모델 원점 1.501칸) */
	public static final float FLOOR = 24.016F;

	/** 맞은 부위. 배율은 보스 정의의 {@code parts} */
	public enum Part {
		HEAD, CORE, TORSO, BACK, LEG, ARM, WING, TAIL;

		public String id() {
			return name().toLowerCase(java.util.Locale.ROOT);
		}
	}

	/** 자세를 정하는 값. headYaw는 도, action이 없으면 null */
	public record Pose(float age, int stage, float headYaw, float walkPos, float walkSpeed, float deathTime,
			@org.jspecify.annotations.Nullable BossAction action, float actionAge, BossTrail.Sample trail, @org.jspecify.annotations.Nullable Tail tail) {
		/** 서 있는 몸 */
		public Pose(float age, int stage, float headYaw, float walkPos, float walkSpeed, float deathTime,
				@org.jspecify.annotations.Nullable BossAction action, float actionAge) {
			this(age, stage, headYaw, walkPos, walkSpeed, deathTime, action, actionAge, BossTrail.Sample.STILL, null);
		}
	}

	/** 꼬리치기({@link TailSwipe}). side = 먼저 감는 쪽, yaw = 치는 쪽이 몸의 바로 뒤에서 벗어난 각도 */
	public record Tail(int side, int ticks, float age, float yaw) {
	}

	/** 관절 하나. x·y·z는 기본 위치에서 움직인 거리, 회전은 절대값(라디안, x → y → z 순서) */
	public static final class Joint {
		public final String path;
		private final Joint parent;
		private final Vec3 pivot;
		private final float restX;
		private final float restY;
		private final float restZ;
		public float x;
		public float y;
		public float z;
		public float xRot;
		public float yRot;
		public float zRot;
		/** 겉모습만: 늘어난 비율과 보이는지. 판정 상자가 있는 관절에는 쓰지 않는다 */
		public float xScale;
		public float zScale;
		public boolean shown;

		private Joint(String path, Joint parent, Vec3 pivot, float restX, float restY, float restZ) {
			this.path = path;
			this.parent = parent;
			this.pivot = pivot;
			this.restX = restX;
			this.restY = restY;
			this.restZ = restZ;
			reset();
		}

		private void reset() {
			x = y = z = 0;
			xRot = restX;
			yRot = restY;
			zRot = restZ;
			xScale = zScale = 1;
			shown = true;
		}

		/** 회전 전 절대 좌표 */
		public Vec3 pivot() {
			return pivot;
		}

		/** 부모 관절 기준 위치(모델 파트의 x·y·z) */
		public Vec3 offset() {
			return (parent == null ? pivot : pivot.subtract(parent.pivot)).add(x, y, z);
		}

		/** 모델 좌표 → 이 관절의 회전 전 좌표 */
		private Vec3 unpose(Vec3 at) {
			Vec3 p = (parent == null ? at : parent.unpose(at)).subtract(pivot).subtract(x, y, z);
			p = turnZ(p, -zRot);
			p = turnY(p, -yRot);
			return turnX(p, -xRot).add(pivot);
		}

		private Vec3 pose(Vec3 at) {
			Vec3 p = turnZ(turnY(turnX(at.subtract(pivot), xRot), yRot), zRot).add(pivot).add(x, y, z);
			return parent == null ? p : parent.pose(p);
		}
	}

	/** 부위 판정 상자. box는 회전 전 절대 좌표, stages는 단계 비트 */
	public record Box(Part part, Joint joint, AABB box, int stages) {
	}

	/** 뼈대에 맞은 곳: 부위와 모델 좌표 */
	record Touch(Part part, Vec3 at) {
	}

	private final List<Joint> joints = new ArrayList<>();
	private final List<Box> boxes = new ArrayList<>();

	/** 모델 1픽셀의 크기(칸) */
	public abstract float pixel();

	protected abstract void animate(Pose pose);

	/** 겉모습의 단계. 변신하는 장면에서 모습이 늦게 바뀌는 보스가 다시 정한다 */
	public int look(int stage, @org.jspecify.annotations.Nullable BossAction action, float actionAge) {
		return stage;
	}

	/** 페이즈가 바뀔 때의 이펙트 */
	public String phaseFx() {
		return "boss_phase";
	}

	/** 걷지 않고 떠 있는 단계면 날갯짓 한 번의 길이(tick), 걸으면 0 */
	public float flapTicks(int stage) {
		return 0;
	}

	/** 걸음 위치 → 다리 각도. π마다 한 발을 딛는다(발소리도 이것으로 맞춘다) */
	public float stride() {
		return 0.3F;
	}

	/** 페이즈가 바뀔 때 겉에서 떨어지는 블록 */
	public abstract List<Block> debris();

	public final List<Box> boxes() {
		return List.copyOf(boxes);
	}

	/** 몸통의 뒤쪽을 등으로 나누는지 */
	public boolean hasBack() {
		return true;
	}

	/** 단계 비트(1 = 0단계, 2 = 1단계, 4 = 2단계)에 해당할 때만 있는 상자 */
	protected void box(Part part, Joint joint, int stages, double x, double y, double z, double w, double h, double d) {
		boxes.add(new Box(part, joint, new AABB(x, y, z, x + w, y + h, z + d), stages));
	}

	protected Joint joint(Joint parent, String name, float x, float y, float z, float xRot, float yRot, float zRot) {
		Joint joint = new Joint(parent == null ? name : parent.path + "/" + name, parent, new Vec3(x, y, z), xRot * Mth.DEG_TO_RAD,
				yRot * Mth.DEG_TO_RAD, zRot * Mth.DEG_TO_RAD);
		joints.add(joint);
		return joint;
	}

	/** 지금 자세에서 입의 자리(모델 좌표). 입에서 뿜는 이펙트에 쓴다 */
	public List<Vec3> mouths(int stage) {
		return List.of();
	}

	/** 관절의 회전 전 좌표 → 모델 좌표 */
	protected static Vec3 posed(Joint joint, Vec3 at) {
		return joint.pose(at);
	}

	/** 기본 자세 */
	public final List<Joint> rest() {
		joints.forEach(Joint::reset);
		return joints;
	}

	/** 자세를 새로 계산한다 */
	public final List<Joint> pose(Pose pose) {
		rest();
		animate(pose);
		return joints;
	}

	/** 선분이 가장 먼저 닿는 부위. margin은 모델 픽셀. 없으면 null */
	@org.jspecify.annotations.Nullable Touch clip(Vec3 from, Vec3 to, int stage, double margin) {
		Touch best = null;
		double nearest = Double.MAX_VALUE;
		for (Box box : boxes) {
			if ((box.stages() >> stage & 1) == 0) {
				continue;
			}
			AABB grown = box.box().inflate(margin);
			Vec3 a = box.joint().unpose(from);
			Vec3 at = grown.contains(a) ? a : grown.clip(a, box.joint().unpose(to)).orElse(null);
			if (at != null && at.distanceToSqr(a) < nearest) {
				nearest = at.distanceToSqr(a);
				// 등: 몸통에 맞은 곳이 몸 가운데에서 보아 뒤쪽 120도
				Part part = hasBack() && box.part() == Part.TORSO && behind(at.x, at.z) ? Part.BACK : box.part();
				best = new Touch(part, box.joint().pose(at));
			}
		}
		return best;
	}

	/** 뒤(+z)를 가운데로 120도 안 */
	static boolean behind(double x, double z) {
		return z > 0 && z * z >= 0.25 * (x * x + z * z);
	}

	/** 모든 상자의 가운데(모델 좌표) */
	List<Vec3> middles(int stage) {
		return boxes.stream().filter(box -> (box.stages() >> stage & 1) != 0).map(box -> box.joint().pose(box.box().getCenter())).toList();
	}

	/** 모든 상자의 꼭짓점(모델 좌표) */
	List<Vec3> corners(int stage) {
		List<Vec3> out = new ArrayList<>();
		for (Box box : boxes) {
			if ((box.stages() >> stage & 1) != 0) {
				for (int i = 0; i < 8; i++) {
					AABB b = box.box();
					out.add(box.joint().pose(new Vec3((i & 1) == 0 ? b.minX : b.maxX, (i & 2) == 0 ? b.minY : b.maxY,
							(i & 4) == 0 ? b.minZ : b.maxZ)));
				}
			}
		}
		return out;
	}

	private static Vec3 turnX(Vec3 v, float angle) {
		double c = Math.cos(angle);
		double s = Math.sin(angle);
		return new Vec3(v.x, v.y * c - v.z * s, v.y * s + v.z * c);
	}

	private static Vec3 turnY(Vec3 v, float angle) {
		double c = Math.cos(angle);
		double s = Math.sin(angle);
		return new Vec3(v.x * c + v.z * s, v.y, v.z * c - v.x * s);
	}

	private static Vec3 turnZ(Vec3 v, float angle) {
		double c = Math.cos(angle);
		double s = Math.sin(angle);
		return new Vec3(v.x * c - v.y * s, v.x * s + v.y * c, v.z);
	}
}
