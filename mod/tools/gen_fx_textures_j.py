"""지팡이를 다 모았을 때(client/fx/SkillFxArcane.ready) 텍스처: 빛 덩어리와 발밑 마법진. 알파 혼합용, 색은 그릴 때 곱한다.

실행: python gen_fx_textures_j.py  (numpy, Pillow)
"""
import numpy as np

from gen_fx_textures_h import save


def polar(n):
    y, x = np.mgrid[0:n, 0:n]
    dx, dy = (x + 0.5) / n * 2 - 1, (y + 0.5) / n * 2 - 1
    return dx, dy, np.hypot(dx, dy), np.arctan2(dy, dx)


def line(r, at, width):
    return np.exp(-((r - at) / width) ** 2)


def orb(n=128):
    _, _, r, _ = polar(n)
    save("staff_orb", (255, 255, 255), np.clip((0.95 - r) / 0.5, 0, 1) ** 1.3, clamp=True)


def circle(n=512):
    dx, dy, r, a = polar(n)
    alpha = np.maximum(line(r, 0.93, 0.018), line(r, 0.74, 0.012))
    ticks = (np.abs((a / (2 * np.pi) * 24) % 1 - 0.5) < 0.16) * (r > 0.79) * (r < 0.88)
    alpha = np.maximum(alpha, ticks * 0.9)
    for turn in (0, np.pi / 4):  # 엇갈린 두 사각형
        x, y = dx * np.cos(turn) + dy * np.sin(turn), -dx * np.sin(turn) + dy * np.cos(turn)
        alpha = np.maximum(alpha, line(np.maximum(np.abs(x), np.abs(y)), 0.51, 0.014) * (r < 0.75))
    halo = 0.28 * np.clip(1 - np.abs(r - 0.84) / 0.16, 0, 1) + 0.12 * (r < 0.93)
    save("staff_circle", (255, 255, 255), np.clip(np.maximum(alpha, halo), 0, 1), clamp=True)


if __name__ == "__main__":
    orb()
    circle()
