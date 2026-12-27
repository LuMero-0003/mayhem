"""하이드로맨서 스킬(client/fx/SkillFxWater) 텍스처: 알파 혼합용.

실행: python gen_fx_textures_i.py  (numpy, Pillow)
"""
import numpy as np

from gen_fx_textures_h import mix, save

RNG = np.random.default_rng(27)


def noise(h, w, slope=1.6, stretch=1.0, low=2):
    """가로세로로 이어지는 구름무늬(평균 0, 표준편차 1). stretch > 1이면 세로로 길다"""
    fy, fx = np.fft.fftfreq(h)[:, None] * h * stretch, np.fft.fftfreq(w)[None] * w
    f = np.hypot(fx, fy)
    amp = np.where(f < low, 0, 1 / np.maximum(f, 1) ** slope)
    n = np.fft.ifft2(amp * np.exp(2j * np.pi * RNG.random((h, w)))).real
    return (n - n.mean()) / n.std()


def step(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def web(h, w, stretch=1.0):
    """물결이 겹친 밝은 그물무늬 0~1"""
    a, b = noise(h, w, 3.2, stretch, 3), noise(h, w, 3.2, stretch, 3)
    return np.maximum(np.exp(-(a / 0.16) ** 2), 0.8 * np.exp(-(b / 0.13) ** 2))


def sample(tex, u, v):
    """이어지는 텍스처를 0~1 좌표로 부드럽게 읽는다"""
    h, w = tex.shape
    x, y = (u % 1) * w, (v % 1) * h
    x0, y0 = np.floor(x).astype(int), np.floor(y).astype(int)
    fx, fy = x - x0, y - y0
    g = lambda j, i: tex[j % h, i % w]
    return (g(y0, x0) * (1 - fx) + g(y0, x0 + 1) * fx) * (1 - fy) + (g(y0 + 1, x0) * (1 - fx) + g(y0 + 1, x0 + 1) * fx) * fy


def polar(n):
    y, x = np.mgrid[0:n, 0:n]
    dx, dy = (x + 0.5) / n * 2 - 1, (y + 0.5) / n * 2 - 1
    return dx, dy, np.hypot(dx, dy), np.arctan2(dy, dx)


def rain(w=512, h=512):
    alpha = np.zeros((h, w))
    y = np.arange(h)
    for _ in range(260):
        cx, length, top, power = RNG.uniform(0, w), RNG.uniform(50, 200), RNG.uniform(0, h), RNG.uniform(0.25, 1)
        along = ((y - top) % h) / length
        body = np.where(along < 1, np.clip(along, 0, 1) ** 1.3 * np.clip((1 - along) / 0.06, 0, 1), 0)
        for dx in range(-3, 4):
            xi = int(cx + dx) % w
            alpha[:, xi] = np.maximum(alpha[:, xi], body * power * np.exp(-(dx / 1.5) ** 2))
    save("rain_sheet", mix((96, 156, 226), (232, 246, 255), alpha), 0.05 + 0.95 * alpha)


def pool(n=512):
    line = web(n, n)
    deep = step(-1.5, 1.5, noise(n, n, 2.0))
    save("water_pool", mix(mix((18, 70, 140), (44, 122, 200), deep), (214, 243, 255), line ** 1.3), 0.62 + 0.38 * line)


def puff(n=256):
    """빛을 위에서 받은 구름 덩이. 색은 그릴 때 곱한다"""
    dx, dy, r, _ = polar(n)
    bump = noise(n, n, 2.6, low=3)
    body = 1 - r - 0.13 * np.clip(-bump, -1.2, 2)
    gy, gx = np.gradient(bump * 0.16 + np.sqrt(np.clip(1 - r ** 2, 0, 1)), 2 / n)
    light = np.clip(0.66 + 0.26 * gy + 0.08 * gx, 0.3, 1)
    save("water_puff", mix((104, 112, 132), (255, 255, 255), light), step(0.05, 0.42, body), clamp=True)


def vortex(n=1024):
    """물이 도는 방향으로 안으로 말려드는 깔때기 수면. 위에서 볼 때 바깥으로 갈수록 각이 커진다"""
    _, _, r, a = polar(n)
    s = np.log(r + 0.10)
    u = a / (2 * np.pi)
    streak, lace = noise(512, 512, 1.5, 0.28), web(512, 512, 0.45)
    wind = u * 1 - s * 0.62
    band = sample(streak, wind * 2, s * 0.35)
    fine = sample(streak, wind * 5 + 0.3, s * 0.8 + 0.4)
    arm = 0.5 + 0.5 * np.cos(2 * np.pi * wind * 4 + 0.7 * band)
    relief = 0.55 * arm + 0.22 * step(-1.5, 1.5, band) + 0.23 * step(-1.5, 1.5, fine)
    rgb = mix((8, 44, 108), (58, 150, 222), step(0.15, 0.9, relief))
    foam = np.clip(step(0.72, 0.98, relief) * (0.45 + 0.75 * sample(lace, wind * 3, s * 0.9)) + 0.8 * step(0.80, 0.93, r) * sample(lace, u * 6, r * 2), 0, 1)
    rgb = rgb + (np.array((238, 250, 255.0)) - rgb) * foam[..., None]
    rgb *= (0.30 + 0.70 * step(0.02, 0.42, r))[..., None]
    save("water_vortex", rgb, np.clip((1 - r) / 0.03, 0, 1) * (0.84 + 0.16 * foam), clamp=True)
    # 위에 겹쳐 더 빨리 도는 거품 줄
    thread = step(0.80, 0.98, 0.5 + 0.5 * np.cos(2 * np.pi * wind * 7 + 1.5 * fine)) * step(-0.4, 1.2, fine)
    save("water_thread", (240, 251, 255), thread * step(0.06, 0.3, r) * np.clip((1 - r) / 0.12, 0, 1) * 0.85, clamp=True)


def foam(w=512, h=256):
    """v 0 = 뿌리, 1 = 끝: 아래는 물, 위는 레이스처럼 찢어지는 거품"""
    v = np.mgrid[0:h, 0:w][0] / (h - 1)
    lace = web(h * 2, w, 0.6)[:h]
    crest = np.exp(-((v - 0.80 - 0.05 * noise(h * 2, w, 1.8)[:h]) / 0.07) ** 2)
    body = 0.55 * step(0.0, 0.25, v) * (1 - step(0.62, 0.9, v))
    alpha = np.clip(crest + lace * step(0.1, 0.7, v) * 0.9 + body, 0, 1) * np.clip((1 - v) / 0.06, 0, 1) * step(0, 0.08, v)
    save("water_foam", mix((60, 146, 224), (244, 252, 255), np.clip(crest + lace * 0.8, 0, 1)), alpha)


def stream(w=256, h=512):
    """세로로 흐르는 물살: 요철에 빛을 준다"""
    bump = noise(h, w, 1.8, 5.0)
    light = np.gradient(bump, axis=1) * 7
    glint = step(0.75, 1.9, light)
    save("water_stream", mix(mix((22, 86, 178), (92, 180, 240), step(-1.4, 1.6, bump + light * 0.6)), (242, 252, 255), glint), 0.66 + 0.34 * np.clip(glint + step(0, 2, bump) * 0.6, 0, 1))


def drop(n=96):
    dx, dy, r, _ = polar(n)
    # 위가 가는 물방울
    width = 0.62 * np.sqrt(np.clip(1 - ((dy - 0.22) / 0.72) ** 2, 0, 1)) * np.clip((dy + 1.0) / 0.9, 0, 1)
    inside = np.clip((np.maximum(width, 1e-3) - np.abs(dx)) / 0.08, 0, 1) * (width > 0.01)
    shine = np.exp(-(((dx + 0.18) / 0.14) ** 2 + ((dy - 0.05) / 0.24) ** 2))
    edge = np.clip(np.abs(dx) / np.maximum(width, 1e-3), 0, 1) ** 3
    save("water_drop", mix(mix((110, 188, 244), (40, 116, 204), edge), (255, 255, 255), np.clip(shine, 0, 1)), inside * 0.95, clamp=True)


def orb(n=256):
    dx, dy, r, _ = polar(n)
    z = np.sqrt(np.clip(1 - (r / 0.94) ** 2, 0, 1))
    wave = web(n, n)
    shine = np.exp(-(((dx + 0.34) / 0.17) ** 2 + ((dy + 0.42) / 0.12) ** 2)) + 0.45 * np.exp(-(((r - 0.76) / 0.06) ** 2)) * step(0.1, 0.8, dy)
    rgb = mix(mix((150, 216, 250), (24, 92, 186), (1 - z) ** 1.4), (255, 255, 255), np.clip(shine + 0.35 * wave * z, 0, 1))
    save("water_ball", rgb, np.clip((0.94 - r) / 0.03, 0, 1) * np.clip(0.55 + 0.5 * (1 - z) + shine, 0, 1), clamp=True)


def ripple(n=128):
    _, _, r, _ = polar(n)
    ring = np.exp(-((r - 0.82) / 0.07) ** 2) + 0.55 * np.exp(-((r - 0.52) / 0.07) ** 2)
    save("water_ripple", (232, 247, 255), np.clip(ring, 0, 1) * np.clip((1 - r) / 0.05, 0, 1), clamp=True)


def splat(n=512):
    """바닥에 튄 물: 들쭉날쭉한 둘레와 방울"""
    dx, dy, r, a = polar(n)
    edge = 0.62 + sum(0.05 * np.cos(k * a + RNG.uniform(0, 6.28)) for k in (3, 5, 8, 13, 21)) + 0.05 * noise(n, n, 2.2)
    shape = step(0, 0.05, edge - r)
    rim = np.exp(-((edge - r - 0.03) / 0.025) ** 2)
    for _ in range(46):
        t, d, size = RNG.uniform(0, 6.28), RNG.uniform(0.68, 0.94), RNG.uniform(0.008, 0.032)
        along = (dx - np.cos(t) * d) * np.cos(t) + (dy - np.sin(t) * d) * np.sin(t)
        side = -(dx - np.cos(t) * d) * np.sin(t) + (dy - np.sin(t) * d) * np.cos(t)
        shape = np.maximum(shape, step(0, 0.35, 1 - np.hypot(along / (size * 1.8), side / size)))
    line = web(n, n)
    save("water_splat", mix((34, 104, 186), (236, 249, 255), np.clip(rim + 0.6 * line, 0, 1)), shape * np.clip(0.55 + rim + 0.4 * line, 0, 1), clamp=True)


if __name__ == "__main__":
    for make in (rain, pool, puff, vortex, foam, stream, drop, orb, ripple, splat):
        make()
