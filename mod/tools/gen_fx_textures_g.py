"""스킬 월드 이펙트 텍스처 6차(2026-12-27: 엔더 드래곤).

실행(mod 폴더 기준, numpy·Pillow가 있는 Python): python tools/gen_fx_textures_g.py
전장 바닥이 밝아서 가산 혼합은 하얗게 날아간다. 모두 색 그대로 보이는 알파 혼합용이다(RGB = 색, A = 진하기).
void_flame: 불꽃 덩어리 8장(4×2, 갈수록 흩어짐). void_slash: 발톱 자국(왼쪽 꼬리 → 오른쪽 머리).
void_ring: 고리 띠(가로 반복). void_crack: 바닥 균열. void_beam: 광선(가로 반복, 세로 가운데가 밝음).
"""
import json
import math
import os

import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "assets", "mayhem", "textures", "fx")
TAU = math.pi * 2
RNG = np.random.default_rng(27)
# 짙은 보라 → 보라 → 자홍 → 흰빛
STOPS = np.array([[0.10, 0.02, 0.17], [0.36, 0.06, 0.56], [0.74, 0.16, 0.95], [1.0, 0.55, 1.0], [1.0, 0.95, 1.0]])


def save(name, rgb, alpha, clamp):
    img = np.dstack([np.clip(rgb, 0, 1), np.clip(alpha, 0, 1)])
    Image.fromarray((img * 255).round().astype(np.uint8), "RGBA").save(os.path.join(OUT, name + ".png"))
    texture = {"blur": True, "clamp": True} if clamp else {"blur": True}
    with open(os.path.join(OUT, name + ".png.mcmeta"), "w", encoding="utf-8", newline="\n") as f:
        f.write(json.dumps({"texture": texture}) + "\n")
    print("generated", name, img.shape[:2])


def ramp(heat):
    x = np.clip(heat, 0, 1) * (len(STOPS) - 1)
    i = np.minimum(x.astype(int), len(STOPS) - 2)
    k = (x - i)[..., None]
    return STOPS[i] * (1 - k) + STOPS[i + 1] * k


def noise(h, w, cells_y, cells_x):
    """양쪽으로 이어지는 부드러운 잡음 0~1"""
    grid = RNG.random((cells_y, cells_x))
    y = np.arange(h) / h * cells_y
    x = np.arange(w) / w * cells_x
    y0, x0 = y.astype(int), x.astype(int)
    fy = (y - y0)
    fx = (x - x0)
    fy = (fy * fy * (3 - 2 * fy))[:, None]
    fx = (fx * fx * (3 - 2 * fx))[None, :]
    y1, x1 = (y0 + 1) % cells_y, (x0 + 1) % cells_x
    return ((grid[y0][:, x0] * (1 - fx) + grid[y0][:, x1] * fx) * (1 - fy) + (grid[y1][:, x0] * (1 - fx) + grid[y1][:, x1] * fx) * fy)


def fbm(h, w, cells, octaves=4):
    out = np.zeros((h, w))
    total = 0
    for o in range(octaves):
        out += noise(h, w, cells << o, cells << o) * 0.5 ** o
        total += 0.5 ** o
    return out / total


# 불꽃 덩어리: 둥근 덩어리를 잡음으로 뜯고, 갈수록 더 뜯어 조각과 연기로 흩는다
S = 256
yy, xx = np.mgrid[0:S, 0:S] / S * 2 - 1 + 1 / S
sheet_rgb = np.zeros((S * 2, S * 4, 3))
sheet_a = np.zeros((S * 2, S * 4))
billow, detail = fbm(S, S, 3), fbm(S, S, 6)
for i in range(8):
    age = i / 7
    n = np.roll(billow, i * 9, axis=0) * 0.6 + np.roll(detail, i * 17, axis=0) * 0.4
    r = np.hypot(xx, yy * (1 - 0.12 * age) + 0.08)
    body = 1 - r / (0.86 + 0.1 * age) + (n - 0.5) * (1.1 + 0.9 * age)
    edge = 0.12 + 0.34 * age
    alpha = np.clip((body - edge) / 0.5, 0, 1) ** 1.2 * np.clip((1 - r) / 0.25, 0, 1)
    # 가운데만 밝고, 결이 보이게 잡음으로 식힌다
    heat = np.clip((body - edge) * (0.95 - 0.55 * age) + (detail - 0.5) * 0.7 + 0.14 - 0.12 * age, 0, 0.92)
    y, x = i // 4 * S, i % 4 * S
    sheet_rgb[y:y + S, x:x + S] = ramp(heat)
    sheet_a[y:y + S, x:x + S] = alpha * (1 - 0.35 * age)
save("void_flame", sheet_rgb, sheet_a, True)

# 발톱 자국: 머리는 굵고 꼬리로 갈수록 가늘다. 가운데 흰 심
W, H = 512, 128
u = (np.arange(W) + 0.5) / W
v = np.abs((np.arange(H) + 0.5) / H * 2 - 1)[:, None]
half = (np.sin(np.clip(u, 0, 1) ** 1.6 * math.pi * 0.86) ** 0.8 * 0.9 + 0.02)[None, :]
rough = (fbm(H, W, 4) - 0.5) * 0.35
d = v / half + rough * (1 - u[None, :] * 0.6)
save("void_slash", ramp(np.clip(1.05 - d * 0.85, 0, 1)), np.clip((1 - d) / 0.3, 0, 1) * np.clip(u / 0.25, 0, 1)[None, :], True)

# 고리 띠: 위(v=0)가 바깥쪽 날카로운 앞, 아래로 흐려지는 꼬리
W, H = 1024, 128
v = ((np.arange(H) + 0.5) / H)[:, None]
n = noise(H, W, 4, 32) * 0.6 + noise(H, W, 8, 64) * 0.4
front = np.clip(v / 0.07, 0, 1)
tail = np.clip(1 - (v - 0.07) / (0.35 + 0.6 * n), 0, 1)
save("void_ring", ramp(np.clip(front * tail * 1.15 - 0.1, 0, 1)), front * tail ** 1.4, False)

# 균열: 충격파 균열 그림의 밝기를 보라색으로
src = np.asarray(Image.open(os.path.join(OUT, "ground_crack.png")).convert("RGBA")).astype(float) / 255
light = src[..., :3].max(axis=2) * src[..., 3]
save("void_crack", ramp(np.clip(light * 1.1, 0, 1)), np.clip(light * 1.6, 0, 1), True)

# 광선: 물결치는 심지와 옅은 껍질
W, H = 512, 128
u = (np.arange(W) + 0.5) / W
v = ((np.arange(H) + 0.5) / H * 2 - 1)[:, None]
wave = 0.10 * np.sin(TAU * 3 * u) + 0.06 * np.sin(TAU * 7 * u + 1)
core = np.exp(-((v - wave[None, :]) / 0.13) ** 2)
strand = np.exp(-((v - 0.42 * np.sin(TAU * 2 * u)[None, :]) / 0.07) ** 2) + np.exp(-((v + 0.42 * np.sin(TAU * 2 * u)[None, :]) / 0.07) ** 2)
shell = np.clip(1 - v ** 2, 0, 1) ** 2
save("void_beam", ramp(np.clip(core + 0.6 * strand + 0.32 * shell, 0, 1)), np.clip(core + 0.75 * strand + 0.45 * shell, 0, 1) * np.clip((1 - np.abs(v)) / 0.1, 0, 1), False)
