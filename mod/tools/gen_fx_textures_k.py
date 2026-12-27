"""증강 이펙트 공용 텍스처(client/fx/FxPen으로 그림): 알파 혼합용.

색이 정해진 것(불꽃·피·얼음)과, 그릴 때 색을 곱하는 밝은 회색 것(연기·베기·마법진)이 있다.
실행: python gen_fx_textures_k.py [이름…]  (numpy, Pillow)
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image

from gen_fx_textures_h import mix, save
from gen_fx_textures_i import noise, polar, sample, step, web

RNG = np.random.default_rng(41)
WHITE = (255, 255, 255)


def ramp(stops, t):
    """0~1 값을 색 사다리로"""
    t = np.clip(t, 0, 1)
    at = [s[0] for s in stops]
    return np.dstack([np.interp(t, at, [s[1][k] for s in stops]) for k in range(3)])


def seg(x, y, ax, ay, bx, by):
    """점에서 선분까지의 거리"""
    dx, dy = bx - ax, by - ay
    k = np.clip(((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy), 0, 1)
    return np.hypot(x - ax - k * dx, y - ay - k * dy)


def line(d, width, soft=0.004):
    return np.clip((width + soft - d) / (2 * soft), 0, 1)


def atlas(tiles):
    """네 칸을 2×2로"""
    return np.vstack([np.hstack(tiles[:2]), np.hstack(tiles[2:])])


# ---- 연기와 불꽃 ----

def billow(n, seed_low=3):
    """둥근 덩이가 뭉친 구름의 높이 0~1"""
    dx, dy, r, _ = polar(n)
    h = np.zeros((n, n))
    for _ in range(26):
        a, d, size = RNG.uniform(0, 6.28), RNG.uniform(0, 0.52) ** 0.9, RNG.uniform(0.2, 0.4)
        ball = np.sqrt(np.clip(1 - ((dx - np.cos(a) * d) ** 2 + (dy - np.sin(a) * d) ** 2) / size ** 2, 0, 1)) * size * 2.2
        h = np.maximum(h, ball + 0.12 * RNG.random() * (ball > 0))
    return h, r


def soften(x, k):
    """가장자리까지 부드럽게 번지게"""
    for axis in (0, 1):
        for _ in range(3):
            x = sum(np.roll(x, i, axis) for i in range(-k, k + 1)) / (2 * k + 1)
    return x


def smoke(n=256):
    colors, alphas = [], []
    for _ in range(4):
        h, r = billow(n)
        rough = noise(n, n, 2.6, low=3)
        h = soften(h, n // 40)
        gy, _ = np.gradient(h + 0.03 * rough, 2 / n)
        colors.append(np.clip(0.80 + 0.11 * np.clip(gy, -1.8, 1.8) + 0.03 * rough, 0.55, 1))
        alphas.append(step(0.06, 0.80, h + 0.06 * rough) * step(0, 0.2, 1 - r))
    save("fx_smoke", atlas(colors)[..., None] * np.array(WHITE, float), atlas(alphas), clamp=True)


FIRE = [(0, (60, 14, 6)), (0.25, (168, 36, 8)), (0.5, (246, 104, 14)), (0.72, (255, 186, 44)), (0.9, (255, 240, 150)), (1, (255, 255, 232))]
VIOLET = [(0, (32, 6, 62)), (0.25, (92, 18, 168)), (0.5, (178, 46, 236)), (0.72, (232, 112, 255)), (0.9, (255, 196, 255)), (1, (255, 244, 255))]


def flame(n=256):
    heats, alphas = [], []
    for _ in range(4):
        h, r = billow(n)
        wisp = noise(n, n, 1.7, low=3)
        body = h * 1.15 + 0.13 * wisp - 0.15 * r
        heats.append(np.clip(body * 0.98 + 0.05, 0, 1))
        alphas.append(step(0.10, 0.34, body) * step(0, 0.1, 1 - r))
    heat, alpha = atlas(heats), atlas(alphas)
    save("fx_flame", ramp(FIRE, heat), alpha, clamp=True)
    save("fx_flame_violet", ramp(VIOLET, heat), alpha, clamp=True)


def flame_sheet(w=512, h=256):
    """불의 벽. v 0 = 뿌리, 1 = 끝. 가로로 이어진다"""
    y, x = np.mgrid[0:h, 0:w]
    v = (y + 0.5) / h
    swirl = noise(h * 2, w, 2.4, 1.4)[:h]
    grain = noise(w, w, 1.9, 2.6)
    body = np.full((h, w), -9.0)
    for _ in range(30):
        cx, high, wide = RNG.uniform(0, w), RNG.uniform(0.42, 0.98), RNG.uniform(22, 46)
        dx = (x - cx - 26 * v * swirl - 14 * np.sin(v * 7 + cx) + w / 2) % w - w / 2
        part = np.clip(1 - v / high, 0, 1)
        body = np.maximum(body, part ** 0.6 * 1.25 - np.abs(dx) / (wide * (0.25 + 0.95 * part)))
    body = np.maximum(body, 1.1 - v * 4.4) + 0.12 * sample(grain, x / w, v * 0.5)
    heat = np.clip(0.18 + body * 0.82, 0, 1)
    alpha = step(0.0, 0.22, body) * np.clip((1 - v) / 0.05, 0, 1)
    save("fx_flame_sheet", ramp(FIRE, heat), alpha)


def spark(w=32, h=128):
    """꼬리가 위로 뻗은 불똥: 머리가 희다. 색을 곱한다"""
    y, x = np.mgrid[0:h, 0:w]
    u, v = (x + 0.5) / w * 2 - 1, (y + 0.5) / h
    wide = 0.75 * np.clip(v / 0.86, 0, 1) ** 1.6 * np.sqrt(np.clip((1 - v) / 0.14, 0, 1))
    body = np.clip(1 - np.abs(u) / np.maximum(wide, 1e-3), 0, 1) * (wide > 0.02)
    save("fx_spark", mix((214, 214, 214), WHITE, step(0.2, 0.7, body)), np.clip(body * 2.4, 0, 1) * step(0, 0.35, v), clamp=True)


def shine(name, rgb, alpha, clamp=True):
    """가산 혼합(FxScene.shine)용: 투명도를 보지 않으므로 색에 세기를 곱해 둔다"""
    save(name, np.broadcast_to(np.asarray(rgb, float), alpha.shape + (3,)) * np.clip(alpha, 0, 1)[..., None], alpha, clamp=clamp)


def halo(n=128):
    _, _, r, _ = polar(n)
    shine("fx_halo", WHITE, np.clip(1 - r, 0, 1) ** 2.2)


def glint(n=256):
    """네 갈래로 뻗는 섬광"""
    dx, dy, r, _ = polar(n)
    star = lambda x, y, k: np.clip(1 - (np.abs(x) ** k + np.abs(y) ** k) ** (1 / k), 0, 1)
    c = np.sqrt(0.5)
    big = star(dx, dy, 0.42)
    small = star((dx + dy) * c * 1.7, (dx - dy) * c * 1.7, 0.42)
    save("fx_glint", WHITE, np.clip(np.maximum(big, small) * 5.5 + 0.5 * np.clip(1 - r / 0.42, 0, 1) ** 2, 0, 1), clamp=True)


# ---- 베기 ----

def slash(w=1024, h=256):
    """휘두른 자국. u 0 = 꼬리 → 1 = 칼날, v 0 = 안쪽 → 1 = 바깥"""
    y, x = np.mgrid[0:h, 0:w]
    u, v = (x + 0.5) / w, (y + 0.5) / h
    grain = sample(noise(512, 512, 1.5, 3.0), v * 0.9, u * 0.22)      # 휘두른 쪽으로 긴 결
    fine = sample(noise(512, 512, 0.9, 4.0), v * 1.0 + 0.3, u * 0.12)
    inner = 0.88 - 0.84 * u ** 0.75                          # 칼날 쪽으로 갈수록 넓다
    body = step(0, 0.42, v - inner) * np.clip((0.965 - v) / 0.02, 0, 1)
    body *= step(0.0, 0.45, u) * np.clip((1 - u) / 0.010, 0, 1)
    tear = step(-0.9, 0.7, grain + 3.0 * (u - 0.35) + 1.6 * (v - 0.6))
    light = np.clip(0.52 + 0.30 * step(0.3, 0.95, v) + 0.12 * fine + 0.10 * grain + 0.12 * step(0.8, 1, u), 0.3, 1)
    save("fx_slash", light[..., None] * np.array(WHITE, float), np.clip(body * tear, 0, 1), clamp=True)
    edge = np.exp(-((v - 0.925) / (0.010 + 0.028 * u)) ** 2) * step(0.02, 0.6, u) * np.clip((1 - u) / 0.010, 0, 1)
    front = np.exp(-((1 - u) / 0.03) ** 2) * step(0, 0.5, v - inner) * 0.7
    save("fx_slash_edge", WHITE, np.clip(edge * 1.15 + front * np.clip((0.96 - v) / 0.02, 0, 1), 0, 1), clamp=True)


def wind(w=512, h=128):
    """바람 줄무늬. 가로로 이어진다"""
    v = (np.mgrid[0:h, 0:w][0] + 0.5) / h
    streak = np.zeros((h, w))
    x = np.arange(w)
    for _ in range(34):
        cy, start, length, thick, power = RNG.uniform(0.08, 0.92), RNG.uniform(0, w), RNG.uniform(120, 380), RNG.uniform(0.008, 0.022), RNG.uniform(0.35, 1)
        along = ((x - start) % w) / length
        wave = cy + 0.03 * np.sin(2 * np.pi * (x / w * RNG.integers(1, 3) + RNG.random()))
        on = np.where(along < 1, np.sin(np.pi * np.clip(along, 0, 1)) ** 0.8, 0)
        streak = np.maximum(streak, on[None] * power * np.exp(-((v - wave[None]) / (thick * (0.3 + on[None]))) ** 2))
    save("fx_wind", WHITE, np.clip(streak, 0, 1) * np.clip(np.minimum(v, 1 - v) / 0.06, 0, 1))


def pressure(w=1024, h=128):
    """퍼지는 압력파의 앞면. v 0 = 안쪽 → 1 = 바깥. 가로로 이어진다"""
    v = (np.mgrid[0:h, 0:w][0] + 0.5) / h
    ray = np.concatenate([noise(1, w, 0.7, low=6)[0]])[None]
    front = np.exp(-((v - 0.90) / 0.035) ** 2)
    tail = np.clip(v / 0.9, 0, 1) ** (2.6 + 1.1 * ray) * (v < 0.92)
    save("fx_pressure", mix((205, 205, 205), WHITE, np.clip(front, 0, 1)), np.clip(front + 0.55 * tail, 0, 1) * np.clip((1 - v) / 0.04, 0, 1))


def beam(w=512, h=64):
    """빛줄기의 단면. v 0.5 = 심지. 가로로 이어진다"""
    v = np.abs((np.mgrid[0:h, 0:w][0] + 0.5) / h * 2 - 1)
    flow = 1 + 0.16 * noise(h, w, 1.5, 4.0)
    shine("fx_beam", mix((176, 176, 176), WHITE, step(0.55, 0.1, v)), np.clip((1 - v) ** 1.7 * 1.25 * flow, 0, 1) * np.clip((1 - v) / 0.1, 0, 1), clamp=False)


# ---- 땅 ----

def cells(n, count, seed):
    """가운데에서 터져 나간 조각들: 경계까지의 거리, 조각 번호"""
    rng = np.random.default_rng(seed)
    dx, dy, r, a = polar(n)
    pts = []
    for ring_r, k in ((0.10, 6), (0.26, 11), (0.45, 17), (0.67, 24), (0.90, 32)):
        turn = rng.uniform(0, 6.28)
        for i in range(k):
            t = turn + (i + rng.uniform(-0.3, 0.3)) / k * 2 * np.pi
            d = ring_r * rng.uniform(0.86, 1.14)
            pts.append((np.cos(t) * d, np.sin(t) * d))
    wx, wy = dx + 0.012 * noise(n, n, 1.8, low=4), dy + 0.012 * noise(n, n, 1.8, low=4)
    best = np.full((n, n), 9.0)
    second = np.full((n, n), 9.0)
    who = np.zeros((n, n), int)
    for i, (px, py) in enumerate(pts):
        # 바깥 조각일수록 방사형으로 길다
        d = np.hypot(wx - px, wy - py)
        closer = d < best
        second = np.where(closer, best, np.minimum(second, d))
        who = np.where(closer, i, who)
        best = np.minimum(best, d)
    return second - best, who, r, a, np.array(pts), dx, dy


def shatter(n=768):
    """깨진 땅: 어두운 틈과 기운 조각의 명암만 남겨 어느 바닥에나 어울린다"""
    gap, who, r, a, pts, dx, dy = cells(n, 90, 5)
    rng = np.random.default_rng(6)
    tilt = rng.uniform(0, 6.28, len(pts))
    # 조각마다 한쪽이 들린다
    lean = ((dx - pts[who, 0]) * np.cos(tilt[who]) + (dy - pts[who, 1]) * np.sin(tilt[who])) * 7
    shade = np.clip(lean + rng.uniform(-0.35, 0.35, len(pts))[who], -1, 1)
    width = 0.026 * (1.15 - 0.85 * r)
    crack = step(1.0, 0.25, gap / np.maximum(width, 1e-3))
    lip = step(2.6, 1.0, gap / np.maximum(width, 1e-3)) * (1 - crack)
    edge = step(0, 0.16, 0.97 + 0.045 * noise(n, n, 2.0) + 0.05 * np.cos(a * 9 + 1) - r)
    broken = step(-1.1, 0.4, noise(n, n, 2.0) + 2.4 * (0.72 - r))
    rgb = np.where((shade > 0)[..., None], 255.0, 0.0)
    alpha = np.abs(shade) * np.where(shade > 0, 0.16, 0.36)
    rgb = rgb + (np.array((255, 246, 232.0)) - rgb) * (lip * 0.8)[..., None]
    alpha = np.maximum(alpha, lip * 0.30)
    rgb = rgb + (np.array((22, 16, 14.0)) - rgb) * crack[..., None]
    alpha = np.maximum(alpha, crack * 0.93)
    save("fx_shatter", rgb, alpha * edge * broken, clamp=True)
    glow = np.exp(-(gap / np.maximum(width * 0.8, 1e-3)) ** 2)
    wide = np.exp(-(gap / np.maximum(width * 2.6, 1e-3)) ** 2)
    shine("fx_shatter_glow", mix((190, 190, 190), WHITE, glow), np.clip(glow + 0.45 * wide, 0, 1) * edge * broken)


def scorch(n=512):
    _, _, r, a = polar(n)
    body = 0.86 + 0.10 * noise(n, n, 1.8, low=3) + 0.06 * np.cos(a * 11) - r
    save("fx_scorch", (24, 16, 13), step(0, 0.55, body) * 0.86 * (0.82 + 0.12 * np.clip(noise(n, n, 1.3), -1.5, 1.5)), clamp=True)


def rock(n=128):
    """깨진 바위 겉면. 색을 곱한다"""
    a = noise(n, n, 1.9, low=2)
    gy, gx = np.gradient(a, 1 / 12)
    save("fx_rock", np.clip(0.70 + 0.07 * a - 0.035 * gy + 0.02 * gx + 0.03 * noise(n, n, 0.6), 0.38, 1)[..., None] * np.array((255, 250, 244.0)), np.ones((n, n)))


# ---- 얼음 ----

def ice(n=256):
    """얼음 결정의 면: 결이 비치는 푸른빛"""
    a, b = noise(n, n, 2.6, 1.8), noise(n, n, 1.6, 2.4)
    vein = np.exp(-(a / 0.06) ** 2)
    save("fx_ice", mix(mix((92, 168, 226), (190, 232, 252), step(-1.4, 1.4, a + 0.5 * b)), WHITE, np.clip(vein * 0.8 + 0.4 * step(1, 2, b), 0, 1)), 0.80 + 0.2 * vein)


def fern(n):
    """가운데에서 뻗는 성에 가지까지의 거리(작을수록 가지)"""
    dx, dy, r, _ = polar(n)
    best = np.full((n, n), 9.0)
    for i in range(13):
        t = (i + RNG.uniform(-0.25, 0.25)) / 13 * 2 * np.pi
        long = RNG.uniform(0.74, 0.97)
        cx, cy = np.cos(t), np.sin(t)
        best = np.minimum(best, seg(dx, dy, cx * 0.04, cy * 0.04, cx * long, cy * long) - 0.005)
        d = 0.14
        while d < long - 0.04:
            size = (long - d) * 0.42 + 0.03
            for side in (-1, 1):
                b = t + side * RNG.uniform(0.85, 1.1)
                best = np.minimum(best, seg(dx, dy, cx * d, cy * d, cx * d + np.cos(b) * size, cy * d + np.sin(b) * size) - 0.002)
                for k in (0.35, 0.65):
                    ox, oy = cx * d + np.cos(b) * size * k, cy * d + np.sin(b) * size * k
                    best = np.minimum(best, seg(dx, dy, ox, oy, ox + np.cos(t) * size * 0.32, oy + np.sin(t) * size * 0.32) - 0.001)
            d += RNG.uniform(0.07, 0.11)
    return best, r


def frost(n=768):
    dist, r = fern(n)
    vein = np.clip(1 - dist / 0.007, 0, 1)
    near = np.clip(1 - dist / 0.05, 0, 1)
    sheet = step(-1.6, 1.8, noise(n, n, 1.9))
    edge = step(0, 0.22, 1.0 + 0.05 * noise(n, n, 1.9) - r)
    rgb = mix(mix((112, 184, 232), (206, 238, 253), sheet * 0.7 + near * 0.4), WHITE, vein)
    save("fx_frost", rgb, np.clip(0.34 + 0.22 * sheet + 0.25 * near + 0.7 * vein, 0, 0.97) * edge, clamp=True)


def frost_edge(w=1024, h=256):
    """둘레를 따라 자란 성에. v 0 = 안쪽(가늘게 사라짐) → 1 = 바깥 경계. 가로로 이어진다"""
    y, x = np.mgrid[0:h, 0:w]
    u, v = x / w * 4, y / h
    best = np.full((h, w), 9.0)
    k = 46
    for i in range(k):
        ox = (i + RNG.uniform(-0.3, 0.3)) / k * 4
        long, lean = RNG.uniform(0.35, 0.9), RNG.uniform(-0.12, 0.12)
        for wrap in (-4, 0, 4):
            if ox + wrap < -0.6 or ox + wrap > 4.6:
                continue
            best = np.minimum(best, seg(u, v, ox + wrap, 0.97, ox + wrap + lean, 0.97 - long) - 0.004)
            d = 0.12
            while d < long:
                size = (long - d) * 0.34 + 0.02
                for side in (-1, 1):
                    px, py = ox + wrap + lean * d / long, 0.97 - d
                    best = np.minimum(best, seg(u, v, px, py, px + side * size * 0.75, py - size * 0.66) - 0.001)
                d += RNG.uniform(0.08, 0.13)
    vein = np.clip(1 - best / 0.012, 0, 1)
    near = np.clip(1 - best / 0.09, 0, 1)
    rim = np.exp(-((v - 0.95) / 0.022) ** 2)
    save("fx_frost_edge", mix(mix((116, 188, 234), (212, 240, 253), near), WHITE, np.clip(vein + rim, 0, 1)),
         np.clip((0.55 * v ** 1.6 + 0.35 * near * v + 0.8 * vein) + rim, 0, 0.97) * np.clip((1 - v) / 0.02, 0, 1))


def snow(n=512):
    """바람에 날리는 눈발. 가로로 길게, 양쪽으로 이어진다"""
    alpha = np.zeros((n, n))
    y, x = np.mgrid[0:n, 0:n]
    for _ in range(170):
        cx, cy, length, thick, power = RNG.uniform(0, n), RNG.uniform(0, n), RNG.uniform(6, 46), RNG.uniform(1.4, 4.2), RNG.uniform(0.35, 1)
        dy = (y - cy + n / 2) % n - n / 2
        dx = (x - cx + n / 2) % n - n / 2
        dy2 = dy + dx * 0.16
        alpha = np.maximum(alpha, power * np.exp(-(dy2 / thick) ** 2 - (np.maximum(np.abs(dx) - length / 2, 0) / (thick * 1.6)) ** 2))
    veil = step(0.2, 2.2, noise(n, n, 1.9, 2.6)) * 0.34
    save("fx_snow", mix((196, 224, 244), WHITE, alpha), np.clip(alpha + veil, 0, 1))


def flake(n=128):
    dx, dy, r, _ = polar(n)
    best = np.full((n, n), 9.0)
    for i in range(6):
        t = i / 6 * 2 * np.pi
        c, s = np.cos(t), np.sin(t)
        best = np.minimum(best, seg(dx, dy, 0, 0, c * 0.9, s * 0.9) - 0.03)
        for d, size in ((0.38, 0.28), (0.64, 0.2)):
            for side in (-1, 1):
                b = t + side * np.pi / 3
                best = np.minimum(best, seg(dx, dy, c * d, s * d, c * d + np.cos(b) * size, s * d + np.sin(b) * size) - 0.022)
    save("fx_flake", mix((160, 214, 246), WHITE, np.clip(1 - best / 0.03, 0, 1)), np.clip(1 - best / 0.05, 0, 1), clamp=True)


# ---- 피 ----

BLOOD = [(0, (54, 2, 6)), (0.4, (128, 6, 12)), (0.7, (196, 18, 22)), (0.9, (240, 72, 64)), (1, (255, 190, 176))]


def blood(w=512, h=256, n=512):
    v = np.mgrid[0:h, 0:w][0] / (h - 1)
    bump = noise(h * 2, w, 2.1, 1.6)[:h]
    shine = np.gradient(bump, axis=1) * 6 - np.gradient(bump, axis=0) * 4
    finger = noise(1, w, 1.0, low=5)[0][None]
    top = 0.70 + 0.12 * finger
    body = step(0, 0.10, top - v + 0.05 * bump)
    holes = step(-1.9, -1.0, bump + 1.8 * (top - v))
    alpha = np.maximum(body * holes, 0)
    rim = np.exp(-((top - v + 0.05 * bump - 0.05) / 0.04) ** 2)
    save("fx_blood_sheet", ramp(BLOOD, 0.45 + 0.13 * bump + 0.14 * np.clip(shine, -1.5, 2.6) + 0.18 * rim), alpha * 0.96 * step(0, 0.05, v))
    dx, dy, r, a = polar(n)
    edge = 0.60 + sum(0.06 * np.cos(k * a + RNG.uniform(0, 6.28)) for k in (3, 5, 8, 13, 19)) + 0.04 * noise(n, n, 2.2)
    shape = step(0, 0.05, edge - r)
    for _ in range(60):
        t, d, size = RNG.uniform(0, 6.28), RNG.uniform(0.62, 0.95), RNG.uniform(0.008, 0.036)
        along = (dx - np.cos(t) * d) * np.cos(t) + (dy - np.sin(t) * d) * np.sin(t)
        side = -(dx - np.cos(t) * d) * np.sin(t) + (dy - np.sin(t) * d) * np.cos(t)
        shape = np.maximum(shape, step(0, 0.35, 1 - np.hypot(along / (size * 2.4), side / size)))
    bump = noise(n, n, 2.4)
    gy, gx = np.gradient(bump, 0.02)
    save("fx_blood_splat", ramp(BLOOD, 0.36 + 0.10 * bump + 0.10 * np.clip(gx - gy, -1.5, 3.5)), shape * 0.93, clamp=True)
    m = 96
    dx, dy, r, _ = polar(m)
    width = 0.62 * np.sqrt(np.clip(1 - ((dy - 0.22) / 0.72) ** 2, 0, 1)) * np.clip((dy + 1.0) / 0.9, 0, 1)
    inside = np.clip((np.maximum(width, 1e-3) - np.abs(dx)) / 0.08, 0, 1) * (width > 0.01)
    shine = np.exp(-(((dx + 0.18) / 0.13) ** 2 + ((dy - 0.05) / 0.22) ** 2))
    save("fx_blood_drop", ramp(BLOOD, 0.62 - 0.35 * np.clip(np.abs(dx) / np.maximum(width, 1e-3), 0, 1) ** 2 + 0.5 * shine), inside, clamp=True)


# ---- 마법진 ----

def ring_line(r, at, width):
    return line(np.abs(r - at), width, 0.0025)


def sigil(name, draw, n=1024):
    dx, dy, r, a = polar(n)
    ink = draw(dx, dy, r, a)
    soft = sum(np.roll(np.roll(ink, i, 0), j, 1) for i in (-9, -4, 0, 4, 9) for j in (-9, -4, 0, 4, 9)) / 25
    save(name, mix((186, 186, 186), WHITE, ink), np.clip(ink + 0.42 * soft + 0.07 * (r < 0.93), 0, 1) * (r < 0.995), clamp=True)


def petals(r, a, count, inner, outer, width, turn=0.0):
    """둥글게 놓인 꽃잎 테두리"""
    k = ((a + turn) / (2 * np.pi) * count) % 1 - 0.5
    mid, half = (inner + outer) / 2, (outer - inner) / 2
    q = np.clip((r - mid) / half, -1, 1)
    shape = 0.46 * np.sqrt(1 - q ** 2) * (1 - 0.25 * q)
    d = np.abs(np.abs(k) - shape) * (2 * np.pi * r / count)
    return line(d, width) * (np.abs(r - mid) < half)


def clock(dx, dy, r, a):
    ink = np.maximum.reduce([ring_line(r, 0.955, 0.012), ring_line(r, 0.90, 0.004), ring_line(r, 0.70, 0.004), ring_line(r, 0.34, 0.006), ring_line(r, 0.05, 0.03)])
    minute = np.abs(((a / (2 * np.pi) * 60) + 0.5) % 1 - 0.5) * 2 * np.pi * r / 60
    ink = np.maximum(ink, line(minute, 0.004) * (r > 0.905) * (r < 0.95))
    # 로마 숫자 열두 개
    marks = {1: "I", 2: "II", 3: "III", 4: "IV", 5: "V", 6: "VI", 7: "VII", 8: "VIII", 9: "IX", 10: "X", 11: "XI", 12: "XII"}
    width = {"I": 0.030, "V": 0.075, "X": 0.075}
    for hour, text in marks.items():
        t = hour / 12 * 2 * np.pi - np.pi / 2
        # 숫자의 자리에서 가로(px)·바깥쪽(py)
        px = -dx * np.sin(t) + dy * np.cos(t)
        py = dx * np.cos(t) + dy * np.sin(t)
        total = sum(width[c] for c in text)
        at = -total / 2
        for c in text:
            m = at + width[c] / 2
            w = width[c] * 0.36
            if c == "I":
                d = seg(px, py, m, 0.735, m, 0.865)
            elif c == "V":
                d = np.minimum(seg(px, py, m - w, 0.865, m, 0.735), seg(px, py, m + w, 0.865, m, 0.735))
            else:
                d = np.minimum(seg(px, py, m - w, 0.865, m + w, 0.735), seg(px, py, m + w, 0.865, m - w, 0.735))
            ink = np.maximum(ink, line(d, 0.0085))
            at += width[c]
    teeth = (a / (2 * np.pi) * 18) % 1
    ink = np.maximum(ink, line(np.abs(r - np.where(teeth < 0.5, 0.58, 0.51)), 0.006) * (r > 0.45))
    edge = np.abs(((a / (2 * np.pi) * 36) + 0.5) % 1 - 0.5) * 2 * np.pi * r / 36
    ink = np.maximum(ink, line(edge, 0.006) * (r > 0.51) * (r < 0.58))
    for i in range(6):
        t = i / 6 * 2 * np.pi + 0.3
        ink = np.maximum(ink, line(seg(dx, dy, np.cos(t) * 0.35, np.sin(t) * 0.35, np.cos(t) * 0.51, np.sin(t) * 0.51), 0.006))
    return ink


def sigils():
    sigil("fx_sigil_clock", clock)


def rune_band(w=1024, h=64):
    """둘레를 도는 글자 띠"""
    y, x = np.mgrid[0:h, 0:w]
    u, v = x / h, y / h
    ink = np.maximum(line(np.abs(v - 0.06), 0.022, 0.012), line(np.abs(v - 0.94), 0.022, 0.012))
    rng = np.random.default_rng(12)
    for i in range(16):
        spot = [(i + 0.5 + rng.uniform(-0.24, 0.24), rng.uniform(0.2, 0.8)) for _ in range(5)]
        for p, q in zip(spot, spot[1:]):
            ink = np.maximum(ink, line(seg(u, v, *p, *q), 0.034, 0.014))
    save("fx_rune_band", mix((190, 190, 190), WHITE, ink), np.clip(ink + 0.10, 0, 1))


def rune_bold(w=1024, h=128):
    """작은 이펙트에 두르는 굵은 글자 띠: 지어낸 글자 8개. 밝은 획에 짙은 테를 둘러 어디서나 읽힌다"""
    y, x = np.mgrid[0:h, 0:w]
    u, v = x / h, y / h
    d = np.minimum(np.abs(v - 0.08), np.abs(v - 0.92)) + 0.03
    # 글자마다 꺾은선들(가운데 = 0, 위 = -)과 둥근 것들(x, y, 반지름. 반지름 0 = 점)
    glyphs = (
        ([[(0, -0.27), (0.22, 0), (0, 0.27), (-0.22, 0), (0, -0.27)]], [(0, 0, 0)]),
        ([[(0, 0.02), (0, 0.27)], [(-0.15, 0.27), (0.15, 0.27)]], [(0, -0.12, 0.14)]),
        ([[(-0.2, -0.02), (0, -0.25), (0.2, -0.02)], [(-0.2, 0.22), (0, -0.01), (0.2, 0.22)]], []),
        ([[(-0.2, -0.25), (-0.2, 0.0), (0, 0.12), (0.2, 0.0), (0.2, -0.25)], [(0, -0.2), (0, 0.27)]], []),
        ([[(0, -0.25), (0.23, 0.24), (-0.23, 0.24), (0, -0.25)]], [(0, 0.09, 0)]),
        ([[(-0.2, -0.25), (0.2, -0.25), (-0.2, 0.25), (0.2, 0.25), (-0.2, -0.25)]], []),
        ([[(-0.24, 0.05), (0.24, 0.05)]], [(0, 0.05, 0.19), (0, -0.25, 0)]),
        ([[(-0.15, -0.26), (-0.15, 0.27)], [(0.15, -0.26), (0.15, 0.27)], [(-0.15, 0.0), (0.15, -0.14)], [(-0.15, 0.17), (0.15, 0.03)]], []),
    )
    for i, (lines, rounds) in enumerate(glyphs):
        cx = i + 0.5
        for pts in lines:
            for (ax, ay), (bx, by) in zip(pts, pts[1:]):
                d = np.minimum(d, seg(u, v, cx + ax, 0.5 + ay, cx + bx, 0.5 + by))
        for px, py, r in rounds:
            far = np.hypot(u - cx - px, v - 0.5 - py)
            d = np.minimum(d, np.abs(far - r) if r else far - 0.02)
    ink = line(d, 0.045, 0.014)
    save("fx_rune_bold", mix((38, 38, 38), WHITE, ink), np.maximum(line(d, 0.095, 0.03) * 0.85, ink))


# ---- 바닥의 빛·소용돌이, 꽃, 북 ----

def light(n=512):
    """바닥에 고인 빛: 가운데가 밝고, 나뭇잎 사이로 든 볕처럼 둥근 얼룩이 겹치다 둘레에서 풀어진다"""
    dx, dy, r, a = polar(n)
    body = 0.62 * np.clip(1 - r, 0, 1) ** 1.1
    spots = np.zeros((n, n))
    for _ in range(46):
        t, d, size = RNG.uniform(0, 6.28), 0.86 * RNG.uniform(0, 1) ** 0.6, RNG.uniform(0.05, 0.13)
        spots = np.maximum(spots, np.clip((size - np.hypot(dx - np.cos(t) * d, dy - np.sin(t) * d)) / 0.035, 0, 1) * RNG.uniform(0.3, 0.7) * (1.1 - 0.7 * d))
    save("fx_light", mix((226, 226, 226), WHITE, np.clip(spots + body, 0, 1)), np.clip(body + spots * 0.6, 0, 0.95) * np.clip((1 - r) / 0.08, 0, 1), clamp=True)


def swirl(n=512):
    """빨려 드는 공허: 검은 가운데로 감겨 드는 보랏빛 팔"""
    dx, dy, r, a = polar(n)
    arm = 0.5 + 0.5 * np.sin(3 * a + 9 * np.log(r + 0.08) + 0.5 * noise(n, n, 1.6))
    edge = np.clip((1 - r + 0.04 * noise(n, n, 1.2)) / 0.35, 0, 1)
    lit = arm ** 3 * step(0.16, 0.45, r)
    rgb = ramp([(0, (10, 3, 22)), (0.35, (58, 20, 112)), (0.7, (150, 84, 240)), (1, (232, 204, 255))], lit)
    save("fx_swirl", rgb, np.clip(0.35 + 0.65 * lit + 0.9 * np.clip(1 - r / 0.4, 0, 1), 0, 0.96) * edge, clamp=True)


def flower(n=128):
    """줄기 위의 꽃 네 가지"""
    colors, alphas = [], []
    for k, (petal, count) in enumerate((((255, 246, 250), 5), ((255, 206, 92), 6), ((255, 150, 178), 5), ((186, 206, 255), 7))):
        dx, dy, _, _ = polar(n)
        stem = line(np.abs(dx - 0.06 * np.sin(dy * 3)), 0.035, 0.02) * (dy > -0.3) * (dy < 0.98)
        leaf_ = np.zeros((n, n))
        for side in (-1, 1):
            u, v = dx * side - 0.24, dy - 0.55 + 0.35 * (dx * side)
            leaf_ = np.maximum(leaf_, np.clip((1 - (u / 0.24) ** 2 - (v / 0.09) ** 2) * 4, 0, 1))
        fx, fy = dx, dy + 0.42
        fr, fa = np.hypot(fx, fy), np.arctan2(fy, fx)
        shape = 0.27 + 0.20 * np.abs(np.cos(fa * count / 2 + 0.3))
        bloom = np.clip((shape - fr) / 0.03, 0, 1)
        heart = np.clip((0.13 - fr) / 0.03, 0, 1)
        green = mix((58, 132, 48), (128, 200, 84), np.clip(0.5 - dx, 0, 1))
        rgb = green * (1 - bloom[..., None]) + mix(np.array(petal) * 0.72, petal, np.clip(fr / 0.32, 0, 1)) * bloom[..., None]
        rgb = rgb * (1 - heart[..., None]) + np.array((250, 176, 40) if k != 1 else (158, 88, 30)) * heart[..., None]
        colors.append(rgb)
        alphas.append(np.maximum(np.maximum(stem, leaf_), bloom))
    save("fx_flower", np.vstack([np.hstack(colors[:2]), np.hstack(colors[2:])]), atlas(alphas), clamp=True)


def drum(w=256, h=256):
    """북: 붉은 옻칠에 금빛 끈을 엇갈려 맨 통과, 못을 박은 가죽"""
    u, v = np.meshgrid((np.arange(w) + 0.5) / w, (np.arange(h) + 0.5) / h)
    grain = 0.9 + 0.05 * noise(h, w, 1.2)
    zig = np.abs((u * 4) % 1 * 2 - 1)
    rope = line(np.abs(zig - (v - 0.14) / 0.72) * 0.6, 0.075, 0.02) * (v > 0.12) * (v < 0.88)
    band = ((v < 0.13) | (v > 0.87)).astype(float)
    rgb = np.array((176, 40, 32.0)) * grain[..., None]
    gold = mix((168, 104, 24), (255, 218, 116), np.clip(0.55 + 0.3 * np.cos(v * 50) * band + 0.25 * rope, 0, 1))
    k = np.maximum(rope, band)[..., None]
    save("fx_drum_side", rgb * (1 - k) + gold * k, np.ones((h, w)))
    dx, dy, r, a = polar(h)
    skin = mix((226, 196, 146), (255, 240, 208), np.clip(1 - r + 0.08 * noise(h, h, 1.4), 0, 1))
    rim = np.clip((r - 0.84) / 0.02, 0, 1)[..., None]
    nail = np.clip((0.05 - np.hypot((r - 0.92), (((a / (2 * np.pi)) * 20) % 1 - 0.5) * 0.3)) / 0.015, 0, 1)[..., None]
    rgb = skin * (1 - rim) + np.array((150, 34, 28)) * rim
    save("fx_drum_head", rgb * (1 - nail) + np.array((255, 214, 110)) * nail, np.clip((0.99 - r) / 0.015, 0, 1), clamp=True)


def shaft(w=512, h=256):
    """위로 사라지는 빛기둥의 벽. v 0 = 바닥. 가로로 이어진다"""
    v = (np.mgrid[0:h, 0:w][0] + 0.5) / h
    ray = 0.5 + 0.5 * np.tanh(noise(1, w, 0.9, low=5)[0])[None]
    fine = 0.5 + 0.5 * np.tanh(noise(1, w, 0.5, low=14)[0])[None]
    reach = 0.35 + 0.65 * ray
    body = np.clip(1 - v / reach, 0, 1) ** 1.3 * (0.45 + 0.55 * fine)
    foot = np.exp(-(v / 0.05) ** 2)
    save("fx_shaft", mix((222, 222, 222), WHITE, np.clip(foot + body, 0, 1)), np.clip(body + foot * 0.9, 0, 1))


def shell(w=1024, h=512, across=18):
    """보호막 겉면: 육각 판. 판마다 밝기가 다르고 테두리가 빛난다. 가로로 이어진다"""
    y, x = np.mgrid[0:h, 0:w]
    size = w / across
    rows = round(h / (size * np.sqrt(3) / 2))
    u, v = x / size, y / h * rows
    best, second, who = np.full((h, w), 9.0), np.full((h, w), 9.0), np.zeros((h, w), int)
    for ky in range(-1, 3):
        cy = np.floor(v) + ky
        for kx in range(-1, 3):
            cx = np.floor(u) + kx + 0.5 * (cy % 2)
            d = np.hypot(u - cx, (v - cy) * np.sqrt(3) / 2)
            closer = d < best
            second = np.where(closer, best, np.minimum(second, d))
            who = np.where(closer, (np.floor(cx * 2) % (across * 2) * 131 + cy * 17).astype(int), who)
            best = np.minimum(best, d)
    gap = second - best
    edge = np.clip(1 - gap / 0.09, 0, 1)
    glow = np.clip(1 - gap / 0.42, 0, 1) ** 2
    plate = np.random.default_rng(3).random(4096)[who % 4096]
    save("fx_shell", mix((206, 206, 206), WHITE, np.clip(edge + glow * 0.5, 0, 1)), np.clip(0.10 + 0.20 * plate ** 2 + 0.28 * glow + 0.72 * edge, 0, 1))


def veil(n=512):
    """매끈한 막에 흐르는 빛결. 양쪽으로 이어진다"""
    flow = web(n, n, 1.6)
    save("fx_veil", mix((200, 200, 200), WHITE, flow), np.clip(0.18 + 0.12 * step(-1, 2, noise(n, n, 1.8)) + 0.55 * flow ** 1.5, 0, 1))


# ---- 작은 그림 ----

def feather(w=128, h=256):
    y, x = np.mgrid[0:h, 0:w]
    u, v = (x + 0.5) / w * 2 - 1, (y + 0.5) / h
    bend = u - 0.28 * np.sin(np.pi * v) + 0.12
    wide = 0.62 * np.sin(np.pi * np.clip((v - 0.02) / 0.84, 0, 1)) ** 0.7
    barb = 0.5 + 0.5 * np.sin((v * 46 + np.abs(bend) * 9) * 2 * np.pi / 2.2)
    inside = np.clip((wide - np.abs(bend)) / 0.07, 0, 1) * (v < 0.86)
    quill = np.clip((0.035 - np.abs(bend)) / 0.02, 0, 1) * (v > 0.05) * (v < 0.99)
    save("fx_feather", mix((198, 198, 198), WHITE, np.clip(barb * 0.6 + 0.4 * (1 - np.abs(bend)) + quill, 0, 1)), np.maximum(inside * (0.78 + 0.22 * barb), quill), clamp=True)


def plus(n=64):
    dx, dy, r, _ = polar(n)
    d = np.minimum(np.maximum(np.abs(dx) - 0.22, np.abs(dy) - 0.72), np.maximum(np.abs(dy) - 0.22, np.abs(dx) - 0.72))
    save("fx_plus", mix((150, 150, 150), WHITE, step(0.0, -0.09, d)), np.clip(0.5 - d / 0.05, 0, 1), clamp=True)


def shield(n=256):
    """방패 문장"""
    dx, dy, r, _ = polar(n)
    side = np.where(dy < 0.0, 0.72, 0.72 * np.sqrt(np.clip(1 - (np.abs(dy) / 0.93) ** 1.9, 0, 1)))
    top = -0.80 + 0.13 * np.cos(dx / 0.72 * np.pi) * -1
    d = np.maximum(np.abs(dx) - side, top - dy)
    rim = np.clip(1 - np.abs(d + 0.075) / 0.05, 0, 1)
    cross = np.maximum(np.clip((0.07 - np.abs(dx)) / 0.02, 0, 1), np.clip((0.07 - np.abs(dy + 0.16)) / 0.02, 0, 1)) * (d < -0.15)
    inside = np.clip(-d / 0.02, 0, 1)
    save("fx_shield", mix((168, 168, 168), WHITE, np.clip(rim + cross, 0, 1)), inside * np.clip(0.38 + rim + 0.8 * cross, 0, 1), clamp=True)


def note(n=128):
    def one(kind):
        dx, dy, _, _ = polar(n)
        head = lambda x, y: np.hypot(((dx - x) * 0.94 + (dy - y) * 0.34) / 0.25, ((dy - y) * 0.94 - (dx - x) * 0.34) / 0.18) < 1
        ink = np.zeros((n, n), bool)
        if kind == 0:
            ink |= head(-0.12, 0.55) | ((np.abs(dx - 0.09) < 0.04) & (dy > -0.72) & (dy < 0.52))
            ink |= (dx > 0.06) & (dx < 0.5) & (np.abs(dy + 0.62 - (dx - 0.06) * 0.95) < 0.13 - (dx - 0.06) * 0.16)
        elif kind == 1:
            ink |= head(-0.5, 0.55) | head(0.34, 0.42)
            ink |= (np.abs(dx + 0.29) < 0.04) & (dy > -0.55) & (dy < 0.52) | (np.abs(dx - 0.55) < 0.04) & (dy > -0.68) & (dy < 0.4)
            ink |= (dx > -0.33) & (dx < 0.59) & (np.abs(dy + 0.55 + (dx + 0.29) * 0.155) < 0.11)
        elif kind == 2:
            ink |= head(-0.05, 0.52) | ((np.abs(dx - 0.16) < 0.04) & (dy > -0.75) & (dy < 0.5))
        else:
            ink |= head(-0.5, 0.5) | head(0.34, 0.5)
            for y in (0, 0.26):
                ink |= (dx > -0.33) & (dx < 0.59) & (np.abs(dy + 0.6 - y) < 0.085)
            ink |= (np.abs(dx + 0.29) < 0.04) & (dy > -0.65) & (dy < 0.5) | (np.abs(dx - 0.55) < 0.04) & (dy > -0.65) & (dy < 0.5)
        f = ink.astype(float)
        soft = sum(np.roll(np.roll(f, i, 0), j, 1) for i in range(-2, 3) for j in range(-2, 3)) / 25
        wide = sum(np.roll(np.roll(f, i, 0), j, 1) for i in range(-5, 6, 2) for j in range(-5, 6, 2)) / 36
        return soft, wide
    tiles = [one(k) for k in range(4)]
    ink, out = atlas([t[0] for t in tiles]), atlas([t[1] for t in tiles])
    save("fx_note", mix((96, 96, 96), WHITE, step(0.4, 0.8, ink)), np.clip(out * 2.2, 0, 1), clamp=True)


def skull(n=256):
    dx, dy, r, _ = polar(n)
    head = np.hypot(dx / 0.70, (dy + 0.18) / 0.66) - 1
    jaw = np.maximum(np.abs(dx) / 0.42, np.abs(dy - 0.52) / 0.32) - 1
    d = np.minimum(head, jaw)
    eye = np.minimum(np.hypot((dx - 0.30) / 0.20, (dy + 0.06) / 0.21), np.hypot((dx + 0.30) / 0.20, (dy + 0.06) / 0.21)) - 1
    nose = np.abs(dx) / 0.09 + np.abs(dy - 0.26) / 0.14 - 1
    teeth = (np.abs((dx * 5.2 + 0.5) % 1 - 0.5) < 0.09) & (dy > 0.50) & (dy < 0.80)
    hole = np.clip(np.maximum(np.maximum(-eye, -nose) * 6, teeth * 1.0), 0, 1)
    light = np.clip(0.92 - 0.25 * (dy + 0.3) - 0.22 * np.abs(dx), 0.4, 1)
    save("fx_skull", (light * (1 - 0.93 * hole))[..., None] * np.array(WHITE, float), np.clip(-d / 0.05, 0, 1), clamp=True)


def wisp(w=128, h=256):
    """꼬리를 끄는 넋. 머리가 아래, 꼬리가 위"""
    y, x = np.mgrid[0:h, 0:w]
    u, v = (x + 0.5) / w * 2 - 1, (y + 0.5) / h
    bend = u - 0.22 * np.sin(v * 5.2 + 0.5) * (1 - v)
    wide = 0.62 * np.clip(v / 0.78, 0, 1) ** 1.4 * np.sqrt(np.clip((1 - v) / 0.24, 0, 1))
    body = np.clip(1 - np.abs(bend) / np.maximum(wide, 1e-3), 0, 1) * (wide > 0.02)
    eyes = np.exp(-(((np.abs(u) - 0.21) / 0.10) ** 2 + ((v - 0.77) / 0.040) ** 2) ** 2)
    save("fx_wisp", (np.clip(0.62 + 0.5 * body, 0, 1) * (1 - 0.92 * eyes))[..., None] * np.array(WHITE, float), np.clip(body * 1.9, 0, 1) * step(0, 0.3, v) * 0.95, clamp=True)


def leaf(n=128):
    dx, dy, r, _ = polar(n)
    wide = 0.50 * np.clip(1 - np.abs(dy / 0.92) ** 1.7, 0, 1) * (1 + 0.25 * dy)
    inside = np.clip((wide - np.abs(dx)) / 0.05, 0, 1)
    vein = np.maximum(np.exp(-(dx / 0.035) ** 2), 0.6 * np.exp(-((((dy - np.abs(dx) * 0.8) * 5) % 1 - 0.5) / 0.12) ** 2))
    save("fx_leaf", mix((58, 116, 34), (158, 214, 84), np.clip(0.45 + 0.35 * np.sign(dx) * -0.6 + 0.6 * vein, 0, 1)), inside, clamp=True)


def vine(w=64, h=256):
    """덩굴 줄기. 세로로 이어진다"""
    y, x = np.mgrid[0:h, 0:w]
    u, v = (x + 0.5) / w * 2 - 1, y / h
    twist = 0.5 + 0.5 * np.sin((u * 0.55 + v * 5) * 2 * np.pi)
    light = np.clip(1 - np.abs(u + 0.25) * 0.75, 0.15, 1) * (0.72 + 0.28 * twist)
    save("fx_vine", mix((26, 52, 18), (122, 176, 66), light), np.ones((h, w)))


def bubble(n=128):
    dx, dy, r, _ = polar(n)
    z = np.sqrt(np.clip(1 - (r / 0.92) ** 2, 0, 1))
    shine = np.exp(-(((dx + 0.34) / 0.17) ** 2 + ((dy + 0.42) / 0.13) ** 2))
    save("fx_bubble", mix((196, 196, 196), WHITE, np.clip(shine + (1 - z) * 0.4, 0, 1)), np.clip((0.92 - r) / 0.04, 0, 1) * np.clip(0.32 + 0.62 * (1 - z) ** 1.5 + shine, 0, 1), clamp=True)


def chain(w=64, h=128):
    """사슬 고리 두 개(정면 하나, 옆면 하나). 세로로 이어진다"""
    y, x = np.mgrid[0:h, 0:w]
    u, v = (x + 0.5) / w * 2 - 1, (y + 0.5) / h * 2
    best = np.zeros((h, w))
    light = np.zeros((h, w))
    for wrap in (-2, 0, 2):
        q = v - 0.5 - wrap
        core = np.abs(np.hypot(u / 0.62, np.maximum(np.abs(q) - 0.36, 0) / 0.30) - 1) * 0.5
        on = np.clip((0.17 - core) / 0.05, 0, 1)
        best = np.maximum(best, on)
        light = np.maximum(light, on * np.clip(1 - core / 0.17 * 0.6 - 0.15 * u, 0.3, 1))
        q = v - 1.5 - wrap
        on = np.clip((0.20 - np.abs(u)) / 0.05, 0, 1) * np.clip((0.68 - np.abs(q)) / 0.05, 0, 1)
        light = np.where(on > 0.5, np.clip(1 - np.abs(u + 0.05) / 0.2 * 0.6, 0.3, 1), light)
        best = np.maximum(best, on)
    save("fx_chain", light[..., None] * np.array(WHITE, float), best)


def metal(w=256, h=256):
    """닦은 금속의 세로 광택. 가로로 이어진다. 색을 곱한다"""
    y, x = np.mgrid[0:h, 0:w]
    u, v = x / w, y / h
    light = 0.62 + 0.22 * np.cos(2 * np.pi * u) + 0.20 * np.exp(-((u - 0.12) / 0.035) ** 2) + 0.03 * noise(1, w, 0.4)[0][None]
    for at in (0.10, 0.30, 0.74, 0.86, 0.95):
        light = light + 0.24 * np.exp(-((v - at) / 0.010) ** 2) - 0.22 * np.exp(-((v - at - 0.022) / 0.012) ** 2)
    save("fx_metal", np.clip(light, 0.2, 1.2)[..., None] * np.array(WHITE, float), np.ones((h, w)))


def rift(w=256, h=512):
    """세로로 찢어진 틈: 안은 검고 테두리가 빛난다"""
    y, x = np.mgrid[0:h, 0:w]
    u, v = (x + 0.5) / w * 2 - 1, (y + 0.5) / h * 2 - 1
    jag = noise(1, h, 1.9, low=3)[0][:, None]
    wide = 0.46 * np.clip(1 - np.abs(v) ** 1.5, 0, 1) * (1 + 0.22 * jag)
    d = np.abs(u - 0.10 * jag * (1 - np.abs(v))) - wide
    core = step(0.0, -0.10, d)
    rim = np.exp(-(d / 0.045) ** 2)
    glow = np.exp(-np.clip(d, 0, 9) / 0.16) * (d > 0)
    save("fx_rift", mix(mix((176, 176, 176), WHITE, np.clip(rim, 0, 1)), (10, 2, 20), core), np.clip(core * 0.97 + rim + 0.6 * glow, 0, 1) * np.clip((1 - np.abs(v)) / 0.05, 0, 1) * np.clip((1 - np.abs(u)) / 0.2, 0, 1), clamp=True)


# 이름: 테 그림, 가운데 그림
CIRCLES = {
    "meteor": ("meteor_circle/candidate_a", "meteor_circle/candidate_a"),
    "bell": ("skill_circles/bell_b", "skill_circles/bell_a"),
    "blood": ("skill_circles/blood_b", "skill_circles/blood_b"),
}


def circles(n=1024, gap=0.60):
    """스킬 전용 마법진(Codex 그림, design/): 따로 돌리도록 빈 자리(gap)에서 테와 가운데로 나눈다. gap은 FxScene.GAP과 같다"""
    for title, sources in CIRCLES.items():
        for name, source, part, size in (("ring", sources[0], 1.0, n), ("core", sources[1], gap, n // 2)):
            art = Image.open(Path(__file__).parents[2] / "design" / (source + ".png")).convert("RGB")
            ys, xs = np.where(np.asarray(art).max(axis=2) > 60)
            art = art.crop((int(xs.min()), int(ys.min()), int(xs.max()) + 1, int(ys.max()) + 1))
            w = art.width
            cut = w * (1 - part) / 2
            rgb = np.asarray(art.resize((size, size), Image.LANCZOS, box=(cut, cut, w - cut, w - cut))).astype(float)
            r = polar(size)[2] * part
            # 검은 바탕 = 투명. 색은 알파로 나눠 검은 테가 끼지 않게 한다
            alpha = np.clip(rgb.max(axis=2) / 140, 0, 1)
            color = np.clip(rgb / np.maximum(alpha, 0.02)[..., None], 0, 255)
            lit = alpha > 0.9
            color = np.where((alpha < 0.05)[..., None], color[lit].mean(axis=0) * 0.7, color)
            save(f"fx_{title}_{name}", color, alpha * ((r >= gap) if name == "ring" else (r < gap)), clamp=True)


ALL = (smoke, flame, flame_sheet, spark, halo, glint, slash, wind, pressure, beam, shatter, scorch, rock, ice, frost, frost_edge, snow, flake, blood, sigils,
       rune_band, rune_bold, light, swirl, flower, drum, shaft, shell, veil, feather, plus, shield, note, skull, wisp, leaf, vine, bubble, chain, metal, rift, circles)

if __name__ == "__main__":
    for make in ALL:
        if len(sys.argv) < 2 or make.__name__ in sys.argv[1:]:
            make()
