"""보스전 전투맵 생성기. Blender로 형태를 만들고(변형·회전·깨짐) 블록으로 바꿔 구조물 파일로 저장한다.

실행(Blender 5.2, 화면 없음):
  blender --background --factory-startup --python mod/tools/gen_boss_arenas.py -- <canyon|end_isle> [--preview <폴더>] [--write]

- 좌표: Blender (x, y, z) = 마인크래프트 (x, z, y). 1단위 = 1블록, 블록 중심에서 안팎을 판정한다.
- 결과: mod/src/main/resources/data/mayhem/structure/boss_arena/<맵>/<x>_<z>.nbt (32칸 조각, 공기는 넣지 않음)
        mod/src/main/resources/data/mayhem/mayhem/boss_arena/<맵>.json (보스·진지·상자·기둥 좌표)
- 게임 안에서 고쳐 저장한 맵은 이 스크립트로 덮어쓰지 않는다.
"""
import gzip
import json
import math
import os
import random
import struct
import sys

import bpy
import numpy as np
from mathutils import Euler, Matrix, Vector, noise
from mathutils.bvhtree import BVHTree

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
DATA = os.path.join(ROOT, "src", "main", "resources", "data", "mayhem")
DATA_VERSION = None  # 바닐라 JAR의 version.json에서 읽는다
PIECE = 32


# ---------------------------------------------------------------- Blender 형태

def reset():
    bpy.ops.wm.read_factory_settings(use_empty=True)


def cylinder(center, radius, height, vertices=24, rotation=(0, 0, 0), top=None):
    bpy.ops.mesh.primitive_cone_add(vertices=vertices, radius1=radius, radius2=radius if top is None else top,
                                    depth=height, location=center, rotation=rotation)
    return bpy.context.object


def box(center, size, rotation=(0, 0, 0)):
    bpy.ops.mesh.primitive_cube_add(size=1, location=center, rotation=rotation)
    obj = bpy.context.object
    obj.scale = size
    return obj


def rock(center, size, seed, rough=0.35):
    """울퉁불퉁한 바위: 공을 늘리고 노이즈로 민다."""
    bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=4, radius=1, location=center)
    obj = bpy.context.object
    offset = Vector((seed * 7.1, seed * 3.3, seed * 5.7))
    for v in obj.data.vertices:
        n = noise.fractal(v.co * 1.6 + offset, 0.9, 2.1, 4)
        cell = noise.voronoi(v.co * 1.8 + offset)[0][0]
        v.co *= 1 + rough * n + rough * 0.5 * (cell - 0.4)
    obj.scale = size
    obj.rotation_euler = Euler((seed * 0.7 % 0.5, seed * 1.3 % 0.5, seed * 2.1))
    return obj


def ring_wall(center, inner, outer, base, height_at, segments=180):
    """각도마다 높이가 다른 고리 벽(절벽·관중석 뒷벽)."""
    verts, faces = [], []
    for i in range(segments):
        a = 2 * math.pi * i / segments
        ri, ro, top = inner(a), outer(a), height_at(a)
        for r, z in ((ri, base), (ro, base), (ro, top), (ri, top)):
            verts.append((center[0] + math.cos(a) * r, center[1] + math.sin(a) * r, z))
        j = (i + 1) % segments
        for k in range(4):
            faces.append((i * 4 + k, i * 4 + (k + 1) % 4, j * 4 + (k + 1) % 4, j * 4 + k))
    mesh = bpy.data.meshes.new("ring")
    mesh.from_pydata(verts, [], faces)
    obj = bpy.data.objects.new("ring", mesh)
    bpy.context.collection.objects.link(obj)
    return obj


def cut(target, cutter):
    """불리언으로 깎는다(부러진 자리)."""
    mod = target.modifiers.new("cut", "BOOLEAN")
    mod.operation = "DIFFERENCE"
    mod.object = cutter
    cutter.hide_render = True
    return target


# ---------------------------------------------------------------- 블록 변환

class Grid:
    """[x, y, z] 블록 이름 격자. 빈 칸은 0."""

    def __init__(self, sx, sy, sz):
        self.size = (sx, sy, sz)
        self.cells = np.zeros((sx, sy, sz), dtype=np.int32)
        self.palette = [None]
        self.index = {}

    def id(self, block):
        if block not in self.index:
            self.index[block] = len(self.palette)
            self.palette.append(block)
        return self.index[block]

    def inside(self, x, y, z):
        return 0 <= x < self.size[0] and 0 <= y < self.size[1] and 0 <= z < self.size[2]

    def set(self, x, y, z, block):
        if self.inside(x, y, z):
            self.cells[x, y, z] = self.id(block) if block else 0

    def get(self, x, y, z):
        return self.palette[self.cells[x, y, z]] if self.inside(x, y, z) else None

    def top(self, x, z):
        """가장 위 블록의 y, 없으면 -1"""
        filled = np.nonzero(self.cells[x, :, z])[0]
        return int(filled[-1]) if len(filled) else -1

    def fill(self, obj, material):
        """닫힌 메시 안쪽 칸을 채운다. material(x, y, z) → 블록 이름(None이면 그대로)."""
        depsgraph = bpy.context.evaluated_depsgraph_get()
        evaluated = obj.evaluated_get(depsgraph)
        mesh = evaluated.to_mesh()
        mesh.transform(obj.matrix_world)
        tree = BVHTree.FromPolygons([v.co[:] for v in mesh.vertices], [p.vertices[:] for p in mesh.polygons])
        lo = [min(v.co[i] for v in mesh.vertices) for i in range(3)]
        hi = [max(v.co[i] for v in mesh.vertices) for i in range(3)]
        evaluated.to_mesh_clear()
        for x in range(max(0, math.floor(lo[0])), min(self.size[0], math.ceil(hi[0]) + 1)):
            for z in range(max(0, math.floor(lo[1])), min(self.size[2], math.ceil(hi[1]) + 1)):
                # 정확히 모서리를 지나 짝이 어긋나지 않게 중심에서 아주 조금 비킨다
                point = Vector((x + 0.5013, z + 0.4987, lo[2] - 2))
                hits = []
                while len(hits) < 64:
                    hit = tree.ray_cast(point, Vector((0, 0, 1)))[0]
                    if hit is None:
                        break
                    hits.append(hit.z)
                    point = hit + Vector((0, 0, 1e-3))
                for a, b in zip(hits[::2], hits[1::2]):
                    for y in range(max(0, math.ceil(a - 0.5)), min(self.size[1], math.floor(b - 0.5) + 1)):
                        block = material(x, y, z)
                        if block:
                            self.set(x, y, z, block)


def mix(options, x, y, z, scale=0.16, seed=0.0, grain=0.35):
    """덩어리진 무늬로 재질을 섞는다(점처럼 흩뿌리지 않음). options = [(블록, 비중)]"""
    n = noise.noise(Vector((x * scale + seed, y * scale * 1.4, z * scale - seed)))
    n += grain * (random.random() - 0.5)
    t = min(0.9999, max(0.0, 0.5 + n * 0.75))
    total = sum(w for _, w in options)
    for block, weight in options:
        t -= weight / total
        if t < 0:
            return block
    return options[-1][0]


# ---------------------------------------------------------------- 협곡 투기장

def canyon():
    random.seed(20261225)
    noise.seed_set(41)
    size, height, c, floor = 96, 46, 48.0, 12  # floor = 바닥 윗면 y
    grid = Grid(size, height, size)
    centre = (c, c)

    def polar(x, z):
        dx, dz = x + 0.5 - c, z + 0.5 - c
        return math.hypot(dx, dz), math.atan2(dz, dx)

    # 땅: 가운데 구덩이(-2), 완만한 굴곡, 길은 평평하게
    ground = np.zeros((size, size), dtype=np.int32)
    for x in range(size):
        for z in range(size):
            r, a = polar(x, z)
            h = 0.0
            if r < 9.5:
                h = -2
            elif r < 12.5:
                h = -1
            elif r > 25:
                h = 1.5 * noise.noise(Vector((x * 0.055, z * 0.055, 3.7)))
                h += min(1.0, (r - 25) / 9) * 0.6
            ground[x, z] = floor + int(round(h))
    # 경사가 2칸 이상 나지 않게 다듬는다(걸어서 지나갈 수 있어야 한다)
    for _ in range(6):
        for x in range(1, size - 1):
            for z in range(1, size - 1):
                low = min(ground[x - 1, z], ground[x + 1, z], ground[x, z - 1], ground[x, z + 1])
                ground[x, z] = min(ground[x, z], low + 1)

    soil = [("moss_block", 3), ("rooted_dirt", 2), ("packed_mud", 4), ("dripstone_block", 3), ("coarse_dirt", 2), ("granite", 1)]
    paving = [("cracked_stone_bricks", 3), ("stone_bricks", 5), ("mossy_stone_bricks", 3), ("gravel", 1)]
    pit = [("polished_andesite", 4), ("andesite", 2), ("cobblestone", 2), ("mossy_cobblestone", 2)]
    spokes = [math.pi / 4 + i * math.pi / 2 for i in range(4)]

    def spoke(r, a):
        """진지 쪽으로 뻗은 포장길 안인지(폭 8)"""
        return r > 12 and any(abs(r * math.sin(a - s)) < 4 and math.cos(a - s) > 0 for s in spokes)

    for x in range(size):
        for z in range(size):
            r, a = polar(x, z)
            if r > 47.5:
                continue
            top = ground[x, z]
            for y in range(top - 5 - int(2 * noise.noise(Vector((x * .1, z * .1, 9)))), top):
                grid.set(x, y, z, mix([("deepslate", 2), ("tuff", 2), ("stone", 3)], x, y, z, seed=5))
            worn = noise.noise(Vector((x * 0.13, z * 0.13, 21.0)))
            if r < 12.5:
                block = "chiseled_stone_bricks" if 11.5 <= r else mix(pit, x, top, z, seed=2)
                if abs(r - 6) < 0.6:
                    block = "polished_diorite"
            elif (abs(r - 22) < 5.5 and worn < 0.34) or (spoke(r, a) and worn < 0.28):
                block = mix(paving, x, top, z, seed=8)
            else:
                block = mix(soil, x, top, z, scale=0.11, seed=1, grain=0.25)
            grid.set(x, top - 1, z, block)

    # 절벽: 바깥 고리, 각도마다 높이와 두께가 다르고 지층이 보인다
    def cliff_noise(a, k, seed):
        return noise.fractal(Vector((math.cos(a) * k, math.sin(a) * k, seed)), 0.8, 2.0, 4)

    strata = ["tuff", "granite", "dripstone_block", "dripstone_block", "packed_mud", "white_terracotta", "dripstone_block",
              "granite", "packed_mud", "white_terracotta", "light_gray_terracotta", "dripstone_block", "packed_mud",
              "white_terracotta"]

    def cliff_material(x, y, z):
        band = y + 1.8 * noise.noise(Vector((x * 0.07, z * 0.07, 1.3))) + 0.7 * random.random()
        block = strata[int(max(0, band - 8) / 2.1) % len(strata)]
        if grid.get(x, y + 1, z) is None and random.random() < 0.22:
            return "moss_block"
        return block

    cliff = ring_wall(centre, lambda a: 44.6 + 1.3 * cliff_noise(a, 5, 3), lambda a: 49.5, floor - 6,
                      lambda a: floor + 15 + 8 * cliff_noise(a, 2.4, 8) + 3 * cliff_noise(a, 9, 2))
    grid.fill(cliff, cliff_material)
    for i in range(26):  # 절벽 발치와 어깨의 바위
        a = 2 * math.pi * i / 26 + random.uniform(-0.09, 0.09)
        r = random.uniform(44.4, 46.5)
        s = random.uniform(2.0, 3.6)
        grid.fill(rock((c + math.cos(a) * r, c + math.sin(a) * r, floor + random.uniform(0, 13)),
                       (s, s, s * random.uniform(1.0, 1.9)), i + 3), cliff_material)

    # 관중석: 네 방향 사이(동서남북)에 남은 계단식 좌석, 가장자리는 불리언으로 부순다
    seat = [("smooth_sandstone", 5), ("sandstone", 3), ("cut_sandstone", 3)]
    for side in range(4):
        mid = side * math.pi / 2
        half = (0.36, 0.30, 0.34, 0.27)[side]
        breakers = [rock((c + math.cos(mid + half * k) * 41, c + math.sin(mid + half * k) * 41, floor + 5),
                         (4.2, 4.2, 6.5), 40 + side * 3 + i, 0.5) for i, k in enumerate((-1.0, 0.95, 0.25))]
        breakers[2].scale = (2.2, 2.2, 3.0)
        for step in range(5):
            r0 = 36.5 + step * 1.7
            verts, faces, n = [], [], 28
            for i in range(n + 1):
                a = mid - half + 2 * half * i / n
                for r, h in ((r0, floor - 3), (46, floor - 3), (46, floor + 1 + step), (r0, floor + 1 + step)):
                    verts.append((c + math.cos(a) * r, c + math.sin(a) * r, h))
            for i in range(n):
                for k in range(4):
                    faces.append((i * 4 + k, i * 4 + (k + 1) % 4, i * 4 + 4 + (k + 1) % 4, i * 4 + 4 + k))
            faces += [(3, 2, 1, 0), tuple(n * 4 + k for k in range(4))]
            mesh = bpy.data.meshes.new("seat")
            mesh.from_pydata(verts, [], faces)
            obj = bpy.data.objects.new("seat", mesh)
            bpy.context.collection.objects.link(obj)
            for b in breakers:
                cut(obj, b)
            grid.fill(obj, lambda x, y, z, step=step: "cut_sandstone" if y == floor + step and random.random() < 0.7
                      else mix(seat, x, y, z, seed=12))
        # 뒷벽 기둥(부러진 높이)
        for k in (-0.7, -0.35, 0.0, 0.35, 0.7):
            a = mid + half * k
            h = random.uniform(9, 17)
            column = box((c + math.cos(a) * 44.4, c + math.sin(a) * 44.4, floor + h / 2), (2.2, 2.2, h), (0, 0, a))
            cut(column, rock((c + math.cos(a) * 44.4, c + math.sin(a) * 44.4, floor + h), (2, 2, 1.8), side * 7 + k * 5, 0.6))
            grid.fill(column, lambda x, y, z: "chiseled_sandstone" if (y - floor) % 5 == 4
                      else mix([("cut_sandstone", 4), ("smooth_sandstone", 3)], x, y, z, seed=30))

    # 돌진 유도 기둥 6개: 위에서 봐도 알 수 있게 밝은 돌 + 짙은 청록 윗면 무늬
    pillars = []
    for i in range(6):
        a = math.pi / 6 + i * math.pi / 3
        px, pz = round(c + math.cos(a) * 22), round(c + math.sin(a) * 22)
        pillars.append((px, floor, pz))
        base = (px + 0.5, pz + 0.5)
        for x in range(px - 4, px + 5):  # 기둥 밑은 평평하게
            for z in range(pz - 4, pz + 5):
                if math.hypot(x - px, z - pz) < 4.4:
                    for y in range(floor, floor + 3):
                        grid.set(x, y, z, None)
                    grid.set(x, floor - 1, z, mix(paving, x, 0, z, seed=8))
        grid.fill(cylinder((*base, floor + 0.5), 3.4, 1, 16), lambda x, y, z: "polished_andesite")
        shaft = cylinder((*base, floor + 5), 2.55, 8, 20)
        grid.fill(shaft, lambda x, y, z: "polished_diorite" if (x + z) % 2 == 0 else "polished_andesite")
        for y in (floor + 1, floor + 8):
            for x in range(px - 2, px + 3):
                for z in range(pz - 2, pz + 3):
                    if grid.get(x, y, z):
                        grid.set(x, y, z, "chiseled_stone_bricks")
        for x in range(px - 2, px + 3):
            for z in range(pz - 2, pz + 3):
                if grid.get(x, floor + 8, z):
                    d = max(abs(x - px), abs(z - pz))
                    grid.set(x, floor + 8, z, "dark_prismarine" if d == 1 else "sea_lantern" if d == 0 else "polished_diorite")

    # 쓰러진 기둥 토막: 낮은 엄폐물. 회전시킨 원기둥이라 방향이 제각각이다. 돌진과 도약에 부서진다
    rubble = []
    for i, (deg, r, yaw, length) in enumerate(((20, 31, 70, 7), (68, 30, 10, 5), (112, 31, 130, 6), (160, 30.5, 95, 7),
                                               (203, 31, 40, 6), (250, 30, 160, 7), (293, 31, 20, 5), (340, 30.5, 115, 6))):
        a = math.radians(deg)
        x, z = c + math.cos(a) * r, c + math.sin(a) * r
        drum = cylinder((x, z, floor + 1.1), 1.7, length, 16, (math.radians(90), 0, math.radians(yaw)))
        cut(drum, rock((x + math.cos(math.radians(yaw)) * 1.5, z + math.sin(math.radians(yaw)) * 1.5, floor + 3),
                       (1.4, 1.4, 1.2), i + 60, 0.5))
        rubble.append({"at": [round(x), floor, round(z)], "radius": length / 2 + 1.7})
        grid.fill(drum, lambda x, y, z: mix([("polished_diorite", 4), ("diorite", 2), ("mossy_cobblestone", 1)], x, y, z, 0.3))

    # 쓰러진 기둥·바위 밑의 틈을 메운다(지붕과 겹치는 층 금지)
    for x in range(size):
        for z in range(size):
            if polar(x, z)[0] < 41:
                for y in range(grid.top(x, z) - 1, floor - 5, -1):
                    if grid.get(x, y, z) is None:
                        grid.set(x, y, z, grid.get(x, y + 1, z))

    # 진지 4곳: 한 칸 높인 단, 허리 높이 담, 앞이 트임, 깃대와 불빛
    camps, chests = [], []
    for i, a in enumerate(spokes):
        x0, z0 = c + math.cos(a) * 36.5, c + math.sin(a) * 36.5
        grid.fill(cylinder((x0, z0, floor - 1), 6.4, 5, 8, (0, 0, a)), lambda x, y, z: mix(paving, x, y, z, seed=17))
        cx, cz = int(x0), int(z0)
        deck = floor + 2  # 단 윗면 y(여기부터 공기)
        for x in range(cx - 8, cx + 9):
            for z in range(cz - 8, cz + 9):
                d = math.hypot(x + 0.5 - x0, z + 0.5 - z0)
                if d < 6.6:
                    for y in range(floor + 1, floor + 9):
                        if grid.get(x, y, z) and d < 6.0:
                            grid.set(x, y, z, None)
                    grid.set(x, floor, z, mix(paving, x, 0, z, seed=17))
                    front = math.cos(math.atan2(z + 0.5 - z0, x + 0.5 - x0) - (a + math.pi))
                    if d > 5.4 and front < 0.62:  # 목책: 뒤는 2칸, 옆은 진흙 벽돌 1칸
                        if front < 0.1:
                            grid.set(x, floor + 1, z, "stripped_dark_oak_log")
                            grid.set(x, floor + 2, z, "stripped_dark_oak_log" if (x * 3 + z) % 4 else "dark_oak_fence")
                        else:
                            grid.set(x, floor + 1, z, "mud_bricks")
        deck = floor + 1
        camps.append((cx, deck, cz))
        for k in (-1, 1):  # 상자는 진지 안쪽 좌우
            b = a + k * math.pi / 2
            chests.append((int(x0 + math.cos(b) * 3.2), deck, int(z0 + math.sin(b) * 3.2)))
        fx, fz = int(x0 + math.cos(a) * 3.6), int(z0 + math.sin(a) * 3.6)
        for y in range(deck, deck + 6):
            grid.set(fx, y, fz, "dark_oak_fence")
        for dy in (3, 4, 5):  # 천이 찢어진 깃발
            for d in range(1, 4 - (5 - dy) // 2):
                grid.set(fx + (d if i % 3 == 0 else -d), deck + dy, fz, "cyan_wool" if d != 2 else "white_wool")
        grid.set(int(x0), deck, int(z0), "campfire[lit=false]")  # 연기는 시야를 가린다
        for k, prop in ((-1, "barrel"), (1, "hay_block")):  # 깃대 옆 짐
            b = a + k * 0.75
            grid.set(int(x0 + math.cos(b) * 4.4), deck, int(z0 + math.sin(b) * 4.4), prop)

    # 풀·이끼·등불
    for x in range(size):
        for z in range(size):
            r, a = polar(x, z)
            y = grid.top(x, z)
            if r > 43 or y < 0 or y + 1 >= height:
                continue
            block = grid.get(x, y, z)
            if block == "moss_block" and random.random() < 0.34:
                grid.set(x, y + 1, z, random.choice(["short_grass", "short_grass", "fern", "moss_carpet", "moss_carpet"]))
            elif block in ("mossy_stone_bricks", "mossy_cobblestone") and random.random() < 0.10:
                grid.set(x, y + 1, z, "moss_carpet")
    # 한 칸 단차 아래에 반 블록을 놓아 뛰지 않고 오르내린다
    slab = {"stone_bricks": "stone_brick_slab", "cracked_stone_bricks": "stone_brick_slab", "andesite": "andesite_slab",
            "mossy_stone_bricks": "mossy_stone_brick_slab", "stone": "stone_slab", "tuff": "tuff_slab",
            "polished_andesite": "polished_andesite_slab", "chiseled_stone_bricks": "stone_brick_slab",
            "moss_block": "mossy_cobblestone_slab", "mossy_cobblestone": "mossy_cobblestone_slab",
            "coarse_dirt": "mud_brick_slab", "gravel": "andesite_slab", "cobblestone": "cobblestone_slab",
            "packed_mud": "mud_brick_slab", "rooted_dirt": "mud_brick_slab", "dripstone_block": "mud_brick_slab",
            "granite": "granite_slab", "smooth_sandstone": "smooth_sandstone_slab", "sandstone": "sandstone_slab",
            "cut_sandstone": "cut_sandstone_slab"}
    plants = {"short_grass", "fern", "moss_carpet"}
    tops = np.array([[grid.top(x, z) for z in range(size)] for x in range(size)])
    for x in range(size):
        for z in range(size):
            if grid.get(x, tops[x, z], z) in plants:
                tops[x, z] -= 1
    for x in range(1, size - 1):
        for z in range(1, size - 1):
            r, _ = polar(x, z)
            if r > 41:
                continue
            for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                if tops[x + dx, z + dz] == tops[x, z] + 1:
                    block = slab.get(grid.get(x + dx, tops[x + dx, z + dz], z + dz))
                    if block:
                        grid.set(x, tops[x, z] + 1, z, block + "[type=bottom]")
                        break
    for px, y, pz in pillars:  # 기둥 받침 둘레 등불
        a = math.atan2(pz - c, px - c)
        grid.set(int(px + 0.5 + math.cos(a) * 3.0), y + 1, int(pz + 0.5 + math.sin(a) * 3.0), "lantern")
    for x, y, z in chests:
        grid.set(x, y, z, None)

    info = {"size": [size, height, size], "boss": [int(c), floor - 2, int(c)], "camps": [list(p) for p in camps],
            "chests": [list(p) for p in chests], "pillars": [list(p) for p in pillars], "rubble": rubble, "floor": floor,
            "build_height": floor + 8}
    return grid, info


# ---------------------------------------------------------------- 엔드 섬(용의 제단)

def chorus(grid, x, y, z, height, rng):
    """코러스 나무. 줄기의 이어진 방향까지 적어 넣는다."""
    stem, tips = {(x, y + i, z) for i in range(height)}, []
    for _ in range(rng.randint(2, 4)):
        dx, dz = rng.choice(((1, 0), (-1, 0), (0, 1), (0, -1)))
        at = y + rng.randint(1, height - 1)
        up = rng.randint(1, 3)
        branch = [(x + dx, at + i, z + dz) for i in range(up)]
        if all(grid.get(*p) is None for p in branch):
            stem.update(branch)
            tips.append((x + dx, at + up, z + dz))
    tips.append((x, y + height, z))
    around = {"east": (1, 0, 0), "west": (-1, 0, 0), "south": (0, 0, 1), "north": (0, 0, -1), "up": (0, 1, 0), "down": (0, -1, 0)}
    tips = [t for t in tips if t not in stem]
    for px, py, pz in stem:
        sides = [f"{name}={'true' if (px + d[0], py + d[1], pz + d[2]) in stem or (px + d[0], py + d[1], pz + d[2]) in tips or name == 'down' and py == y else 'false'}"
                 for name, d in around.items()]
        grid.set(px, py, pz, "chorus_plant[" + ",".join(sides) + "]")
    for t in tips:
        grid.set(*t, "chorus_flower[age=5]")


def islet(grid, x, z, top, radius, seed, rng, trees=1):
    """섬 밖에 떠 있는 조각섬. top = 윗면 y(여기부터 공기)"""
    deep = radius * 1.5
    for px in range(int(x - radius) - 1, int(x + radius) + 2):
        for pz in range(int(z - radius) - 1, int(z + radius) + 2):
            d = math.hypot(px + 0.5 - x, pz + 0.5 - z) / (radius * (1 + 0.35 * noise.noise(Vector((px * 0.3, pz * 0.3, seed)))))
            if d >= 1:
                continue
            under = 1 + (1 - d * d) * deep * (0.75 + 0.5 * noise.noise(Vector((px * 0.5, pz * 0.5, seed + 9))))
            for y in range(max(0, round(top - under)), top):
                low = (top - y) / max(1, under)
                grid.set(px, y, pz, "end_stone" if low < 0.45 or y == top - 1
                         else mix([("deepslate", 4), ("purpur_block", 2), ("end_stone", 2), ("calcite", 1)], px, y, pz, 0.3, seed))
    for _ in range(trees):
        t = rng.uniform(0, math.tau)
        px, pz = int(x + math.cos(t) * radius * 0.45), int(z + math.sin(t) * radius * 0.45)
        if grid.get(px, top - 1, pz) and grid.get(px, top, pz) is None:
            chorus(grid, px, top, pz, rng.randint(3, 6), rng)


BONE = [("bone_block", 7), ("calcite", 3), ("diorite", 1)]


def rib(grid, points, thick, thin_end, seed, start=0.0, end=1.0):
    """세 점을 잇는 휘어진 뼈(2차 베지어). 굵기가 끝으로 갈수록 가늘어지고 마디가 보인다. start~end만 남기면 부러진 뼈가 된다."""
    steps = 260
    for i in range(int(steps * start), int(steps * end) + 1):
        t = i / steps
        p = [(1 - t) ** 2 * points[0][k] + 2 * t * (1 - t) * points[1][k] + t * t * points[2][k] for k in range(3)]
        r = thick + (thin_end - thick) * t ** 0.8
        ring = int(t * 26) % 4 == 0
        r += 0.4 if ring else 0
        snapped = end < 1 and t > end - 0.05 or start > 0 and t < start + 0.05
        for x in range(math.floor(p[0] - r), math.ceil(p[0] + r) + 1):
            for y in range(max(0, math.floor(p[1] - r)), math.ceil(p[1] + r) + 1):
                for z in range(math.floor(p[2] - r), math.ceil(p[2] + r) + 1):
                    if (x + 0.5 - p[0]) ** 2 + (y + 0.5 - p[1]) ** 2 + (z + 0.5 - p[2]) ** 2 > r * r:
                        continue
                    if snapped and noise.noise(Vector((x * 0.9, y * 0.9, z * 0.9 + seed))) > 0.05:
                        continue
                    if ring or grid.get(x, y, z) != "calcite":
                        grid.set(x, y, z, "calcite" if ring else mix([("bone_block", 8), ("diorite", 1)], x, y, z, 0.3, seed))


def skull(grid, ax, base, tip):
    """남쪽(+z)을 보는 용의 두개골. tip = 주둥이 끝의 z, base = 아래턱 바닥의 y. 길이 28, 폭 약 22, 높이 약 19."""
    def ball(u, v, w, c, r):
        return ((abs(u) - c[0]) / r[0]) ** 2 + ((v - c[1]) / r[1]) ** 2 + ((w - c[2]) / r[2]) ** 2 < 1

    for x in range(int(ax) - 16, int(ax) + 17):
        for z in range(int(tip) - 30, int(tip) + 1):
            for y in range(base, base + 24):
                u, v, w = x + 0.5 - ax, y + 0.5 - base, tip - z - 0.5
                side = abs(u)
                solid = ball(u, v, w, (0, 11, 19.5), (10, 7.5, 8.5))
                if 0 <= w <= 17:  # 위턱: 앞으로 갈수록 좁고 낮다
                    k = w / 17
                    half, top = 4.6 + 3.4 * k, 9.2 + 5 * k
                    solid |= side < half and 5.4 < v < top and (side / half) ** 4 + max(0, (v - 6) / (top - 6)) ** 3 < 1.15
                solid |= ball(u, v, w, (6.8, 15, 13.5), (3.2, 2.2, 5)) or ball(u, v, w, (8.8, 6.8, 17.5), (2.6, 3, 6.5))
                if 1 <= w <= 21:  # 아래턱: 가운데가 빈 U자
                    half = 4 + 4.4 * w / 21
                    solid |= v < 2.8 + (w > 17) * (w - 17) * 1.4 and side < half and (side > half - 2.4 or w < 4)
                hole = ball(u, v, w, (7.6, 11, 11.2), (3.3, 2.7, 3.1)) or ball(u, v, w, (2.1, 9.4, 1.2), (1.2, 1.5, 3)) \
                    or ball(u, v, w, (10, 10.5, 21), (2.6, 2.4, 3))
                if solid and not hole:
                    grid.set(x, y, z, mix(BONE, x, y, z, 0.22, 31))
    for k in (-1, 1):
        # 이빨: 위는 길게, 아래는 그 사이에
        for i, w in enumerate((1.5, 4.5, 7.5, 10.5, 13.5)):
            half = 4.0 + 3.4 * w / 17
            for j in range(4 if i < 2 else 3):
                grid.set(int(ax + k * half), base + 5 - j, int(tip - w), "calcite")
                if j < 2:
                    grid.set(int(ax + k * half), base + 5 - j, int(tip - w) - 1, "calcite")
            grid.set(int(ax + k * (half - 0.4)), base + 3, int(tip - w) - 2, "calcite")
        # 눈구멍 속의 빛
        for dy in (0, 1):
            for dz in (0, 1):
                grid.set(int(ax + k * 6.2), base + 10 + dy, int(tip - 11.5) + dz, "pearlescent_froglight")
        # 뒤로 감아 올라가는 뿔
        rib(grid, [(ax + k * 7, base + 16, tip - 19), (ax + k * 19, base + 19, tip - 27), (ax + k * 17, base + 31, tip - 17)], 2.7, 0.7, 5 + k)
        rib(grid, [(ax + k * 9, base + 9, tip - 23), (ax + k * 16, base + 9, tip - 27), (ax + k * 19, base + 15, tip - 22)], 1.6, 0.6, 9 + k)


def crystals(grid, x, y, z, shape):
    """자수정 기둥 묶음. shape = [(dx, dz, 높이)]"""
    for dx, dz, tall in shape:
        for i in range(tall):
            grid.set(x + dx, y + i, z + dz, "amethyst_block")
        grid.set(x + dx, y + tall, z + dz, "amethyst_cluster[facing=up]")


def end_isle():
    """시안 C "용의 제단": 옛 용의 유해 한가운데에 뜬 제단. 별 문양이 새겨진 둥근 섬, 흑요석 기둥 12개, 진지 4곳.
    섬 밖에는 갈비뼈(동서), 두개골과 수정 제단(북쪽), 조각섬.

    바닥에는 보라색을 쓰지 않는다(용의 숨결 장판과 헷갈린다). 보스 카메라가 있는 남쪽 섬 밖에는 바닥보다 높은 것이 없다.
    """
    rng = random.Random(20261227)
    random.seed(20261227)
    noise.seed_set(17)
    size, height, c, floor, radius = 224, 64, 112.0, 20, 60
    rim = radius + 2
    grid = Grid(size, height, size)

    def distance(x, z, px=c, pz=c):
        return math.hypot(x + 0.5 - px, z + 0.5 - pz)

    # 별: 긴 꼭짓점 넷(동서남북), 짧은 꼭짓점 넷(대각선)
    tips = [(k * math.pi / 4, 47 if k % 2 == 0 else 33, 9.0 if k % 2 == 0 else 6.5) for k in range(8)]
    ground = [("end_stone", 9), ("end_stone_bricks", 2)]

    def pattern(x, z):
        """바닥 문양. 문양이 없는 곳은 None"""
        r = distance(x, z)
        a = math.atan2(z + 0.5 - c, x + 0.5 - c)
        if r < 12.6:
            if r > 11.5:
                return "polished_tuff"
            if r > 10.4:  # 글자 고리
                return "chiseled_tuff_bricks" if int((a + math.pi) * 11.5 / 2) % 2 == 0 else "calcite"
            if r > 9.4:
                return "polished_tuff"
            # 용의 눈: 세로로 찢어진 동공
            dx, dz = abs(x + 0.5 - c), abs(z + 0.5 - c)
            lid = 4.9 * (1 - (dx / 8.6) ** 2)
            if dx < 8.6 and dz < lid:
                pupil = 1.3 * (1 - (dz / 4.9) ** 2)
                if dx < pupil + 0.3:
                    return "polished_deepslate"
                if dx * dx + dz * dz < 13:
                    return "smooth_quartz" if dx * dx + dz * dz < 7 else "polished_tuff"
                return "calcite"
            return "polished_tuff" if dx < 9.6 and dz < lid + 1.2 else None
        best = None
        for angle, length, half in tips:
            d = a - angle
            along, side = r * math.cos(d), abs(r * math.sin(d))
            if 12 < along < length:
                room = half * (1 - (along - 10) / (length - 10)) - side
                if room > 0 and (best is None or room > best[0]):
                    best = room, along, side
        if best is not None:
            room, along, side = best
            if room < 1.1:
                return "polished_tuff"
            if room < 2.3:
                return "calcite"
            if side < 0.8:  # 가운데 등줄기
                return "chiseled_tuff_bricks" if int(along) % 5 == 0 else "tuff_bricks"
            return "end_stone_bricks"
        deg = math.degrees(a) % 90
        if 48.4 < r < 51.8 and 12 < deg < 78 and not 34 < deg < 56:
            if r < 49.4 or r > 50.8:
                return "tuff_bricks"
            return "chiseled_tuff_bricks" if int(deg * 0.9) % 3 == 0 else "calcite"
        if 56 < r < 57.2 and 7 < deg < 83:
            return "calcite"
        if 57.2 <= r < 58.3 and 7 < deg < 83:
            return "polished_tuff"
        for k in range(4):  # 동서남북 끝의 마름모
            px, pz = c + math.cos(k * math.pi / 2) * 54, c + math.sin(k * math.pi / 2) * 54
            d = abs(x + 0.5 - px) + abs(z + 0.5 - pz)
            if d < 5.2:
                return "polished_tuff" if d > 3.8 else "chiseled_tuff_bricks" if d < 1.2 else "calcite" if d < 2.4 else None
        return None

    worn = {"calcite": "diorite", "polished_tuff": "tuff", "tuff_bricks": "tuff", "end_stone_bricks": "end_stone", "chiseled_tuff_bricks": "tuff_bricks"}
    for x in range(size):
        for z in range(size):
            r = distance(x, z)
            if r > rim + 1.2 * noise.noise(Vector((x * 0.25, z * 0.25, 2.0))):
                continue
            # 아랫면: 가운데가 깊고 종유석처럼 늘어진다
            spike = max(0.0, noise.noise(Vector((x * 0.24, z * 0.24, 4.0)))) * 13
            depth = 4 + 7 * (1 - (r / rim) ** 2) + spike * (0.4 + 0.6 * r / rim)
            for y in range(max(0, round(floor - depth)), floor - 1):
                below = (floor - y) / depth
                grid.set(x, y, z, "end_stone" if below < 0.5
                         else mix([("deepslate", 5), ("end_stone", 2), ("purpur_block", 2), ("calcite", 1), ("sculk", 1)], x, y, z, 0.18, 6))
            block = pattern(x, z)
            age = noise.noise(Vector((x * 0.11, z * 0.11, 40.0))) + 0.25 * noise.noise(Vector((x * 0.6, z * 0.6, 41.0)))
            if block and r > 13 and age > 0.42:  # 문양이 닳아 없어진 자리
                block = None
            elif block and age > 0.24:
                block = worn.get(block, block)
            # 가느다란 금
            crack = abs(noise.noise(Vector((x * 0.075, z * 0.075, 60.0)))) < 0.012 and noise.noise(Vector((x * 0.03, z * 0.03, 61.0))) > 0.02
            if crack and r > 13:
                block = "tuff"
            grid.set(x, floor - 1, z, block or mix(ground, x, 0, z, scale=0.13, seed=3))

    # 기둥: 안쪽 넷은 대각선, 바깥쪽 여덟은 진지를 피해 엇갈리게. 판정이 되는 지름 5칸을 벗어나지 않는다
    pillars = []
    tall = 10  # 블록을 쌓아 위의 수정에 닿을 수 있는 높이(놓을 수 있는 높이는 바닥 위 8칸)
    for i in range(12):
        a = math.pi / 4 + math.pi / 2 * i if i < 4 else math.pi / 8 + math.pi / 4 * i
        r = 16 if i < 4 else 38
        px, pz = round(c + math.cos(a) * r), round(c + math.sin(a) * r)
        pillars.append((px, floor, pz))
        for x in range(px - 4, px + 5):
            for z in range(pz - 4, pz + 5):
                dx, dz = abs(x - px), abs(z - pz)
                d = math.hypot(dx, dz)
                if d < 2.6:
                    face = max(dx, dz) == 2 and min(dx, dz) == 0  # 네 면의 가운데 줄
                    for h in range(tall):
                        block = "obsidian"
                        if h in (0, tall - 2):
                            block = "polished_blackstone_bricks" if (x + z + h) % 4 else "cracked_polished_blackstone_bricks"
                        elif h in (1, tall - 3, tall - 1):
                            block = "chiseled_polished_blackstone" if face else "polished_blackstone"
                        elif face and h in (3, 4, 6):  # 룬
                            block = "crying_obsidian"
                        elif max(dx, dz) == 2 and min(dx, dz) == 1 and h == 5:
                            block = "gilded_blackstone"
                        elif noise.noise(Vector((x * 0.7, h * 0.5 + i, z * 0.7))) > 0.34:
                            block = "blackstone"
                        grid.set(x, floor + h, z, block)
                    # 관: 모서리 여덟 곳에 솟은 발톱, 가운데 수정
                    if min(dx, dz) == 1 and max(dx, dz) == 2:
                        grid.set(x, floor + tall, z, "polished_blackstone_brick_wall[up=true]")
                        if (dx == 2) == (i % 2 == 0):
                            grid.set(x, floor + tall + 1, z, "polished_blackstone_brick_wall[up=true]")
                elif d < 3.7:
                    grid.set(x, floor - 1, z, "polished_deepslate" if (x + z) % 2 else "polished_tuff")
                elif d < 4.4:
                    grid.set(x, floor - 1, z, "calcite")
        grid.set(px, floor + tall, pz, "amethyst_block")
        grid.set(px, floor + tall + 1, pz, "amethyst_cluster[facing=up]")

    # 진지: 부러진 기둥이 둘러선 옛 제실. 뒤가 막힌 낮은 담, 등불, 짐
    camps, chests = [], []
    for i in range(4):
        a = math.pi / 4 + i * math.pi / 2
        x0, z0 = c + math.cos(a) * 50, c + math.sin(a) * 50
        for x in range(int(x0) - 7, int(x0) + 8):
            for z in range(int(z0) - 7, int(z0) + 8):
                d = distance(x, z, x0, z0)
                if d < 5.6 and distance(x, z) < rim - 1:
                    spoke = min(abs((x + 0.5 - x0) * math.sin(q) - (z + 0.5 - z0) * math.cos(q)) for q in (a, a + math.pi / 2)) < 0.8
                    grid.set(x, floor - 1, z, "polished_tuff" if d > 4.6 else "calcite" if d > 3.6 or spoke and d > 1.5
                             else "chiseled_tuff_bricks" if d < 1.5 else "tuff_bricks")
                    front = math.cos(math.atan2(z + 0.5 - z0, x + 0.5 - x0) - (a + math.pi))
                    if d > 4.6 and front < 0.3:
                        grid.set(x, floor, z, "end_stone_bricks")
                        if front < -0.2:
                            grid.set(x, floor + 1, z, "end_stone_brick_wall[up=true]" if (x + z) % 3 else "end_stone_bricks")
        for k, tall in ((-2.55, 5), (-1.75, 3), (0.95 + i * 0.02, 6), (1.75, 2), (2.55, 4)):  # 담에 섞인 부러진 기둥
            q = a + k
            qx, qz = int(x0 + math.cos(q) * 5.1), int(z0 + math.sin(q) * 5.1)
            if abs(k) < 1:
                qx, qz = int(x0 + math.cos(a) * 5.6), int(z0 + math.sin(a) * 5.6)
            for h in range(tall):
                grid.set(qx, floor + h, qz, "purpur_block" if h == 0 else "purpur_pillar[axis=y]")
            grid.set(qx, floor + tall, qz, "soul_lantern" if tall % 2 else "purpur_slab[type=bottom]")
        camps.append((int(x0), floor, int(z0)))
        for k in (-1, 1):
            b = a + k * math.pi / 2
            chests.append((int(x0 + math.cos(b) * 3), floor, int(z0 + math.sin(b) * 3)))
            grid.set(int(x0 + math.cos(a + k * 0.8) * 3.4), floor, int(z0 + math.sin(a + k * 0.8) * 3.4), "end_rod" if k < 0 else "barrel[facing=up]")

    # 섬 가장자리의 무너진 난간(배리어 안이라 닿지 않는다). 남쪽은 한 칸
    for x in range(size):
        for z in range(size):
            r = distance(x, z)
            if not 60.6 < r < 61.9 or grid.get(x, floor - 1, z) is None:
                continue
            a = math.degrees(math.atan2(z + 0.5 - c, x + 0.5 - c)) % 360
            standing = noise.noise(Vector((math.cos(math.radians(a)) * 5, math.sin(math.radians(a)) * 5, 80.0)))
            if standing < -0.12:
                continue
            post = int(a / 6) != int((a + 1.1) / 6)
            grid.set(x, floor, z, "end_stone_bricks" if post or standing > 0.1 else "end_stone_brick_slab[type=bottom]")
            if standing > 0.02 and not 20 < a < 160:
                grid.set(x, floor + 1, z, "end_stone_bricks" if post else "end_stone_brick_wall[up=true]")
                if post and standing > 0.12:
                    grid.set(x, floor + 2, z, "purpur_slab[type=bottom]")

    # ---- 섬 밖 풍경
    # 갈비뼈: 동서에 다섯 개씩, 머리(북쪽)로 갈수록 작아지고 섬 위로 휘어 들어온다. 하나는 부러졌다
    for side in (0, 1):
        for k, (deg, tall) in enumerate(((-7, 42), (10, 40), (26, 36), (41, 30), (55, 23))):
            a = -math.radians(deg) if side == 0 else math.pi + math.radians(deg)
            ux, uz = math.cos(a), math.sin(a)
            base = 78
            islet(grid, c + ux * base, c + uz * base, floor - 1, 9.5 - k * 0.7, 20 + k + side * 9, rng, trees=2)
            crystals(grid, int(c + ux * (base - 3)), floor - 1, int(c + uz * (base - 3)) + 3, [(0, 0, 3), (1, 0, 1), (0, 1, 2)])
            points = [(c + ux * base, floor - 4, c + uz * base), (c + ux * (base + 15), floor + tall * 0.62, c + uz * (base + 15)),
                      (c + ux * 66, floor + tall, c + uz * 66)]
            if (side, k) == (0, 1):
                rib(grid, points, 3.7, 0.8, k, end=0.58)
            else:
                rib(grid, points, 3.7 - k * 0.32, 0.8, k)
    # 수정 제단: 북쪽, 계단식 단과 수정
    ax, az = c, c - 77
    islet(grid, ax, az, floor, 13, 50, rng, trees=0)
    for x in range(size):
        for z in range(size):
            d = distance(x, z, ax, az)
            for step, reach in enumerate((10.5, 8.5, 6.5)):
                if d < reach:
                    grid.set(x, floor + step, z, "end_stone_bricks" if d > reach - 1.2 else "purpur_block")
    crystals(grid, int(ax), floor + 3, int(az), ((0, 0, 11), (1, 0, 9), (0, 1, 8), (-1, 0, 7), (0, -1, 8), (1, 1, 5), (-1, 1, 4), (-1, -1, 5),
                                                 (2, 0, 4), (0, 2, 3), (-2, 0, 3), (2, 1, 2), (1, -1, 6), (-2, 1, 1)))
    for k in (-1, 1):
        for dz in (-6, 6):
            for y in range(floor, floor + 6):
                grid.set(int(ax + k * 8), y, int(az + dz), "purpur_pillar[axis=y]")
            grid.set(int(ax + k * 8), floor + 6, int(az + dz), "end_rod")
    # 제단을 내려다보는 두개골. 정수리의 금에서 수정이 자란다
    islet(grid, c, c - 98, floor + 5, 14, 58, rng, trees=0)
    skull(grid, c, floor + 4, int(c - 83))
    crystals(grid, int(c) + 3, floor + 20, int(c) - 102, ((0, 0, 9), (1, 0, 6), (0, 1, 5), (-1, 0, 7), (0, -1, 4), (1, 1, 3), (2, 0, 2)))
    # 끊어진 돌길: 제단과 섬 사이
    for z in range(int(c - 68), int(c - 62)):
        for x in range(int(c) - 3, int(c) + 3):
            if noise.noise(Vector((x * 0.5, z * 0.5, 7.0))) < 0.18:
                grid.set(x, floor - 2, z, "end_stone_bricks")
    # 조각섬: 남쪽은 바닥보다 낮고 나무가 없다
    for i, (deg, r, top, big, trees) in enumerate((
            (-122, 90, 3, 6, 3), (-58, 91, 2, 6, 3), (-136, 106, 10, 8, 4), (-44, 107, 12, 8, 4), (-108, 100, 20, 4, 1), (-70, 101, 23, 4, 1),
            (-160, 104, 15, 6, 3), (-20, 105, 14, 6, 3), (172, 104, 4, 5, 2), (8, 104, 6, 5, 2),
            (28, 86, -7, 6, 0), (152, 87, -6, 6, 0), (55, 80, -9, 7, 0), (124, 81, -8, 7, 0),
            (78, 84, -11, 5, 0), (101, 86, -7, 5, 0), (43, 106, -8, 6, 0), (137, 105, -9, 6, 0), (90, 103, -10, 7, 0))):
        a = math.radians(deg)
        islet(grid, c + math.cos(a) * r, c + math.sin(a) * r, floor + top, big, 70 + i, rng, trees)
    # 떠다니는 돌 부스러기
    for i in range(110):
        a, r = rng.uniform(0, math.tau), rng.uniform(67, 108)
        x, z = c + math.cos(a) * r, c + math.sin(a) * r
        y = rng.randint(floor - 14, floor - 4) if math.sin(a) > 0.12 else rng.randint(floor - 10, floor + 26)
        big = rng.choice((0.8, 0.8, 1.2, 1.7))
        spots = [(int(x) + dx, y + dy, int(z) + dz) for dx in range(-2, 3) for dy in range(-2, 3) for dz in range(-2, 3)
                 if dx * dx + dy * dy * 1.4 + dz * dz <= big * big]
        if all(grid.get(*p) is None for p in spots):
            for p in spots:
                grid.set(*p, rng.choice(("end_stone", "end_stone", "end_stone", "purpur_block", "bone_block")))

    info = {"size": [size, height, size], "boss": [int(c), floor, int(c)], "camps": [list(p) for p in camps],
            "chests": [list(p) for p in chests], "pillars": [list(p) for p in pillars], "rubble": [], "floor": floor,
            "build_height": floor + 8, "radius": radius, "outer": 108, "levitate_seconds": 30, "biome": "mayhem:end_isle"}
    return grid, info


# ---------------------------------------------------------------- 저장

def nbt_string(s):
    raw = s.encode("utf-8")
    return struct.pack(">H", len(raw)) + raw


def tag(kind, name, payload):
    return bytes([kind]) + nbt_string(name) + payload


def int_list(values):
    return bytes([3]) + struct.pack(">i", len(values)) + struct.pack(f">{len(values)}i", *values)


def parse(block):
    name, _, props = block.partition("[")
    return "minecraft:" + name, dict(p.split("=") for p in props.rstrip("]").split(",")) if props else {}


def write_piece(path, grid, x0, z0):
    sx, sz = min(PIECE, grid.size[0] - x0), min(PIECE, grid.size[2] - z0)
    sub = grid.cells[x0:x0 + sx, :, z0:z0 + sz]
    used = sorted(set(np.unique(sub)) - {0})
    remap = {v: i for i, v in enumerate(used)}
    palette = b""
    for v in used:
        name, props = parse(grid.palette[v])
        entry = tag(8, "id", nbt_string(name))  # 26.4: 예전 이름은 Name/Properties
        if props:
            entry += tag(10, "properties", b"".join(tag(8, k, nbt_string(p)) for k, p in props.items()) + b"\0")
        palette += entry + b"\0"
    blocks, count = [], 0
    for x, y, z in np.argwhere(sub):
        blocks.append(tag(9, "pos", int_list([int(x), int(y), int(z)]))
                      + tag(3, "state", struct.pack(">i", remap[sub[x, y, z]])) + b"\0")
        count += 1
    root = tag(3, "DataVersion", struct.pack(">i", DATA_VERSION))
    root += tag(9, "size", int_list([sx, grid.size[1], sz]))
    root += tag(9, "palette", bytes([10]) + struct.pack(">i", len(used)) + palette)
    root += tag(9, "blocks", bytes([10]) + struct.pack(">i", count) + b"".join(blocks))
    root += tag(9, "entities", bytes([10]) + struct.pack(">i", 0))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(gzip.compress(bytes([10]) + nbt_string("") + root + b"\0", mtime=0))
    return count


def save(name, grid, info):
    folder = os.path.join(DATA, "structure", "boss_arena", name)
    total = 0
    for x0 in range(0, grid.size[0], PIECE):
        for z0 in range(0, grid.size[2], PIECE):
            total += write_piece(os.path.join(folder, f"{x0 // PIECE}_{z0 // PIECE}.nbt"), grid, x0, z0)
    path = os.path.join(DATA, "mayhem", "boss_arena", name + ".json")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    data = {k: info[k] for k in ("size", "boss", "camps", "chests", "pillars", "rubble", "floor", "build_height", "radius", "outer", "levitate_seconds", "biome") if k in info}
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(json.dumps(data, indent=2) + "\n")
    print("SAVED", name, total, "blocks")


# ---------------------------------------------------------------- 미리보기

def texture_colors(jar, blocks):
    """바닐라 텍스처의 평균색(윗면 텍스처 우선)"""
    import tempfile
    import zipfile
    colors = {}
    with zipfile.ZipFile(jar) as z, tempfile.TemporaryDirectory() as tmp:
        names = set(z.namelist())
        for block in blocks:
            base = block.partition("[")[0]
            trimmed = base.replace("_slab", "").replace("_wall", "").replace("_fence", "_planks").replace("mud_brick", "mud_bricks").replace("smooth_sandstone", "sandstone_top")
            for cand in (base + "_top", base, trimmed + "_top", trimmed, trimmed + "s", base.replace("_carpet", "_block"), "stone"):
                path = f"assets/minecraft/textures/block/{cand}.png"
                if path in names:
                    break
            file = os.path.join(tmp, cand + ".png")
            with open(file, "wb") as f:
                f.write(z.read(path))
            image = bpy.data.images.load(file)
            px = np.array(image.pixels[:]).reshape(-1, 4)
            px = px[px[:, 3] > 0.5]
            rgb = px[:, :3].mean(axis=0) if len(px) else np.array([.4, .4, .4])
            if base in ("short_grass", "fern"):
                rgb = np.array([0.35, 0.55, 0.22])
            colors[block] = tuple(rgb ** 2.2) + (1.0,)
            bpy.data.images.remove(image)
    return colors


def preview(grid, info, jar, folder, name):
    colors = texture_colors(jar, [b for b in grid.palette if b])
    solid = grid.cells > 0
    verts, faces, cols = [], [], []
    quads = {(1, 0, 0): ((1, 0, 0), (1, 1, 0), (1, 1, 1), (1, 0, 1)), (-1, 0, 0): ((0, 0, 0), (0, 0, 1), (0, 1, 1), (0, 1, 0)),
             (0, 1, 0): ((0, 1, 0), (0, 1, 1), (1, 1, 1), (1, 1, 0)), (0, 0, 1): ((0, 0, 1), (1, 0, 1), (1, 1, 1), (0, 1, 1)),
             (0, 0, -1): ((0, 0, 0), (0, 1, 0), (1, 1, 0), (1, 0, 0))}
    thin = {i for i, b in enumerate(grid.palette) if b and any(k in b for k in ("slab", "carpet", "grass", "fern", "lantern", "campfire", "chorus_flower", "end_rod", "wall", "cluster"))
            and b != "sea_lantern"}
    for x, y, z in np.argwhere(solid):
        cell = grid.cells[x, y, z]
        h = 0.5 if cell in thin else 1.0
        for (dx, dy, dz), quad in quads.items():
            nx, ny, nz = x + dx, y + dy, z + dz
            if grid.inside(nx, ny, nz) and solid[nx, ny, nz] and grid.cells[nx, ny, nz] not in thin and h == 1:
                continue
            i = len(verts)
            verts += [(x + a, -(z + c), y + b * h) for a, b, c in quad]
            faces.append((i, i + 1, i + 2, i + 3))
            cols += [colors[grid.palette[cell]]] * 4
    reset()
    mesh = bpy.data.meshes.new("preview")
    mesh.from_pydata(verts, [], faces)
    attribute = mesh.color_attributes.new("Col", "FLOAT_COLOR", "CORNER")
    attribute.data.foreach_set("color", np.array(cols, dtype=np.float32).ravel())
    obj = bpy.data.objects.new("preview", mesh)
    bpy.context.collection.objects.link(obj)
    material = bpy.data.materials.new("m")
    material.use_nodes = True
    nodes = material.node_tree.nodes
    shader = next(n for n in nodes if n.type == "BSDF_PRINCIPLED")
    color = nodes.new("ShaderNodeVertexColor")
    color.layer_name = "Col"
    material.node_tree.links.new(color.outputs["Color"], shader.inputs["Base Color"])
    shader.inputs["Roughness"].default_value = 1
    mesh.materials.append(material)
    scene = bpy.context.scene
    world = bpy.data.worlds.new("w")
    scene.world = world
    world.use_nodes = True
    next(n for n in world.node_tree.nodes if n.type == "BACKGROUND").inputs["Color"].default_value = (0.05, 0.03, 0.09, 1) if info.get("biome") else (0.5, 0.65, 0.9, 1)
    bpy.ops.object.light_add(type="SUN", rotation=(0.6, 0.35, 0.4))
    bpy.context.object.data.energy = 4.2 if info.get("biome") else 3.2
    scene.view_settings.view_transform = "Standard"
    scene.render.resolution_x, scene.render.resolution_y = 1280, 960
    sx, _, sz = grid.size
    fl = info["floor"]
    camp = info["camps"][0]
    mid, reach = info["boss"][0], sx / 128
    # (눈, 보는 곳, 시야각), 좌표는 마인크래프트 x, z, y
    shots = {"top": ((mid, mid, 140 * reach), (mid, mid, fl), 42),
             "angle": ((mid, mid + 116 * reach, 95 * reach), (mid, mid - 4, fl), 45),
             "boss": ((mid, mid + 17, fl + 30), (mid, mid, fl + 1), 70),
             "camp": ((camp[0] + 2.5, camp[2] + 2.5, fl + 3.7), (mid, mid, fl + 6), 80),
             "north": ((mid + 6, mid + 40, fl + 3), (mid, mid - 60, fl + 14), 85)}
    os.makedirs(folder, exist_ok=True)
    for shot, (eye, target, fov) in shots.items():
        camera = bpy.data.cameras.new(shot)
        camera.angle = math.radians(fov)
        camera.clip_end = 500
        cam = bpy.data.objects.new(shot, camera)
        bpy.context.collection.objects.link(cam)
        eye, target = ((p[0], -p[1], p[2]) for p in (eye, target))
        cam.location = eye
        direction = Vector(target) - Vector(eye)
        cam.rotation_euler = direction.to_track_quat("-Z", "Y").to_euler()
        scene.camera = cam
        scene.render.filepath = os.path.join(folder, f"{name}_{shot}.png")
        bpy.ops.render.render(write_still=True)
    print("PREVIEW", folder, len(faces), "faces")


def main():
    global DATA_VERSION
    args = sys.argv[sys.argv.index("--") + 1:]
    name = args[0]
    import glob
    import zipfile
    cache = os.path.join(ROOT, ".gradle", "loom-cache", "minecraftMaven", "net", "minecraft")
    common = [p for p in glob.glob(os.path.join(cache, "minecraft-common-*", "26.4", "*26.4.jar"))][0]
    client = [p for p in glob.glob(os.path.join(cache, "minecraft-clientOnly-*", "26.4", "*26.4.jar"))][0]
    for jar in (common, client):
        with zipfile.ZipFile(jar) as z:
            if "version.json" in z.namelist():
                DATA_VERSION = json.loads(z.read("version.json"))["world_version"]
    reset()
    grid, info = {"canyon": canyon, "end_isle": end_isle}[name]()
    print("BUILT", name, int((grid.cells > 0).sum()), "blocks, data version", DATA_VERSION, json.dumps(info))
    if "--write" in args:
        save(name, grid, info)
    if "--preview" in args:
        preview(grid, info, client, args[args.index("--preview") + 1], name)


main()
