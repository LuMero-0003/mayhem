"""부활 보호(raid/RespawnGuard) 텍스처: 몸을 감싼 육각 막, 소환 구역의 빛 벽. 알파 혼합용(밝은 바닥에서도 보이게).

실행: python gen_fx_textures_h.py  (numpy, Pillow)
"""
from pathlib import Path

import numpy as np
from PIL import Image

OUT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/mayhem/textures/fx"


def save(name, rgb, alpha, clamp=False):
    image = np.dstack([np.broadcast_to(np.asarray(rgb, float), alpha.shape + (3,)) if np.ndim(rgb) == 1 else rgb, alpha * 255])
    Image.fromarray(np.clip(image, 0, 255).astype(np.uint8), "RGBA").save(OUT / f"{name}.png")
    (OUT / f"{name}.png.mcmeta").write_text(
        '{"texture":{"blur":true%s}}\n' % (',"clamp":true' if clamp else ""), encoding="ascii")


def mix(a, b, t):
    return np.asarray(a, float) + (np.asarray(b, float) - np.asarray(a, float)) * t[..., None]


def shell(w=512, h=256, across=16):
    """정육각형 격자의 선. 가로로 이어진다."""
    y, x = np.mgrid[0:h, 0:w]
    size = w / across
    row = size * np.sqrt(3) / 2
    rows = round(h / row)
    u, v = x / size, y / h * rows
    best = np.full((2, h, w), 9.0)
    for dy in range(-1, 3):
        cy = np.floor(v) + dy
        for dx in range(-1, 3):
            cx = np.floor(u) + dx + 0.5 * (cy % 2)
            d = np.hypot(u - cx, (v - cy) * np.sqrt(3) / 2)
            near = np.minimum(best[0], d)
            best[1] = np.where(d < best[0], best[0], np.minimum(best[1], d))
            best[0] = near
    line = np.clip(1 - (best[1] - best[0]) / 0.13, 0, 1)
    save("respawn_shell", mix((255, 206, 84), (255, 246, 200), line), 0.2 + 0.7 * line)


def wall(w=512, h=128):
    """v 0 = 바닥. 아래가 진하고 위로 사라지는 빛 벽과 세로 빛줄기."""
    y, x = np.mgrid[0:h, 0:w]
    up = y / (h - 1)
    streak = 0.75 + 0.25 * np.cos(x / w * np.pi * 2 * 48)
    base = np.clip(1 - up / 0.09, 0, 1)
    save("respawn_wall", mix((255, 190, 60), (255, 244, 190), base), np.clip(0.85 * (1 - up) ** 1.4 * streak + base, 0, 1), clamp=True)


if __name__ == "__main__":
    shell()
    wall()
