#!/usr/bin/env python3
"""Синтетические «фотографии» рукописного текста с известными дефектами — для проверки движка анализа на JVM.
Использование: gen_synth.py <каталог вывода>"""
import sys, os, random, math
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import cv2

OUT = sys.argv[1]; os.makedirs(OUT, exist_ok=True)
FONT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app/src/main/assets/fonts/marck.ttf")
W, H = 1400, 700

def render(lines, size=84, hj=0.0, bj=0.0, sj=0.0, gj=0.0, wj=0.0, slant=0.0, seed=1, ink=(20, 20, 60), bg=235, rules=False):
    """hj — разброс высоты (доля), bj — разброс базовой линии (доля x-height), sj — разброс наклона (°),
    gj — разброс интервала букв (доля), wj — разброс пробелов (доля), slant — доп. наклон (°)."""
    rnd = random.Random(seed)
    img = Image.new("RGB", (W, H), (bg, bg, bg))
    d = ImageDraw.Draw(img)
    if rules:
        for y in range(100, H, 90): d.line([(0, y), (W, y)], fill=(150, 175, 215), width=2)
    font = ImageFont.truetype(FONT, size)
    xh = size * 0.42
    y0 = 140
    for li, text in enumerate(lines):
        x = 60.0
        base = y0 + li * 230
        for ch in text:
            if ch == " ":
                x += size * 0.35 * (1 + rnd.uniform(-wj, wj)); continue
            sc = 1 + rnd.uniform(-hj, hj)
            f = ImageFont.truetype(FONT, int(size * sc))
            layer = Image.new("L", (int(size * 3), int(size * 3)), 0)
            ld = ImageDraw.Draw(layer)
            ld.text((size, size), ch, font=f, fill=255, anchor="ls")   # якорь: базовая линия
            sh = math.tan(math.radians(slant + rnd.gauss(0, sj)))
            # сдвиг относительно базовой линии (size,size)
            m = (1, -sh, size * sh, 0, 1, 0) if False else (1, sh, -size * sh, 0, 1, 0)
            layer = layer.transform(layer.size, Image.AFFINE, m, resample=Image.BICUBIC)
            dy = rnd.gauss(0, bj * xh)
            col = Image.new("RGB", layer.size, ink)
            img.paste(col, (int(x - size), int(base + dy - size)), layer)
            x += f.getlength(ch) * (1 + rnd.uniform(-gj, gj))
    return img

def photo(img, light=0.0, noise=0.0, blur=0.0, rot=0.0, persp=False, dark=1.0, seed=3):
    a = np.array(img).astype(np.float32)
    h, w = a.shape[:2]
    rnd = np.random.default_rng(seed)
    if light > 0:
        gx = np.linspace(1 - light, 1, w)[None, :, None]; gy = np.linspace(1, 1 - light * 0.5, h)[:, None, None]
        a = a * gx * gy
    a = a * dark
    if noise > 0: a += rnd.normal(0, noise, a.shape)
    a = np.clip(a, 0, 255).astype(np.uint8)
    if blur > 0: a = cv2.GaussianBlur(a, (0, 0), blur)
    if rot or persp:
        src = np.float32([[0, 0], [w, 0], [w, h], [0, h]])
        if persp: dst = np.float32([[40, 25], [w - 20, 60], [w - 70, h - 30], [15, h - 50]])
        else: dst = src
        M = cv2.getPerspectiveTransform(src, dst)
        if rot:
            R = cv2.getRotationMatrix2D((w / 2, h / 2), rot, 1.0); M = np.vstack([R, [0, 0, 1]]) @ M
        a = cv2.warpPerspective(a, M, (w, h), borderValue=(60, 60, 60))
    return Image.fromarray(a)

L2 = ["малина мама мыла раму", "дом у реки живёт лиса"]
def save(name, im): im.save(os.path.join(OUT, name + ".png"))

# 1) дозированные дефекты по одной оси
for lvl, (hj, bj, sj, gj, wj) in enumerate([(0, 0, 0, 0, 0), (0.08, .06, 3, .08, .15), (0.18, .15, 7, .15, .35), (0.32, .30, 14, .25, .7)]):
    save(f"h{lvl}", render(L2, hj=hj, seed=5))
    save(f"b{lvl}", render(L2, bj=bj, seed=5))
    save(f"s{lvl}", render(L2, sj=sj, seed=5, slant=10))
    save(f"w{lvl}", render(L2, wj=wj, seed=5))
# 2) наклон: известные углы
for a in (0, 10, 20, 30): save(f"slant{a}", render(L2, slant=a, seed=2))
# 3) искажения съёмки одной и той же чистой строки
base = render(L2, hj=0.12, bj=0.08, sj=4, seed=9)
save("clean", base)
save("p_light", photo(base, light=0.45, noise=6))
save("p_rot", photo(base, rot=3, noise=5))
save("p_persp", photo(base, persp=True, noise=5, light=0.2))
save("p_blur2", photo(base, blur=2.0, noise=3))
save("p_blur6", photo(base, blur=6.0))
save("p_dark", photo(base, dark=0.18, noise=2))
save("p_ruled", photo(render(L2, hj=0.12, bj=0.08, sj=4, seed=9, rules=True), noise=5))
save("p_blank", Image.new("RGB", (W, H), (235, 235, 235)))
# 4) отдельные элементы
def elems(kind, jit, seed=4):
    rnd = random.Random(seed); img = Image.new("RGB", (W, 400), (235, 235, 235)); d = ImageDraw.Draw(img)
    n = 9
    for i in range(n):
        cx = 110 + i * (1180 / n) * (1 + rnd.uniform(-jit, jit) * .3) + rnd.uniform(-jit, jit) * 40
        cy = 200 + rnd.gauss(0, jit * 12)
        if kind == "lines":
            ang = math.radians(15 + rnd.gauss(0, jit * 12)); L = 150 * (1 + rnd.gauss(0, jit * .25))
            dx, dy = math.sin(ang) * L / 2, math.cos(ang) * L / 2
            bow = rnd.gauss(0, jit * 14)
            pts = [(cx - dx + bow * math.sin(math.pi * t) * math.cos(ang) + 2 * dx * t, cy + dy - 2 * dy * t) for t in np.linspace(0, 1, 30)]
            d.line(pts, fill=(20, 20, 60), width=6, joint="curve")
        elif kind == "circles":
            r = 60 * (1 + rnd.gauss(0, jit * .2)); asp = 1 + abs(rnd.gauss(0, jit * .35))
            pts = []
            for t in np.linspace(0, 2 * math.pi * 1.03, 90):
                rr = r * (1 + rnd.gauss(0, jit * .03)); pts.append((cx + rr * asp * math.cos(t), cy + rr * math.sin(t)))
            d.line(pts, fill=(20, 20, 60), width=6, joint="curve")
        elif kind == "letters":
            f = ImageFont.truetype(FONT, int(110 * (1 + rnd.gauss(0, jit * .15))))
            d.text((cx - 30, cy + 45 + rnd.gauss(0, jit * 10)), "и", font=f, fill=(20, 20, 60), anchor="ls")
    return img
for k in ("lines", "circles", "letters"):
    for lvl, j in enumerate((0.0, 0.5, 1.0, 1.8)): save(f"{k}{lvl}", elems(k, j))
# волны
def wave(jit, seed=6):
    rnd = random.Random(seed); img = Image.new("RGB", (W, 400), (235, 235, 235)); d = ImageDraw.Draw(img)
    pts = []; x = 60.0; ph = 0.0
    while x < W - 260:
        per = 120 * (1 + rnd.uniform(-jit, jit) * .4); amp = 50 * (1 + rnd.uniform(-jit, jit) * .5)
        for t in np.linspace(0, 1, 30, endpoint=False):
            pts.append((x + per * t, 200 + amp * math.sin(2 * math.pi * t) + rnd.gauss(0, jit * 1.5)))
        x += per
    d.line(pts, fill=(20, 20, 60), width=6, joint="curve"); return img
for lvl, j in enumerate((0.0, 0.5, 1.0)): save(f"wave{lvl}", wave(j))
# страница с перспективой на тёмном столе (для автодетекта листа)
pg = render(L2, seed=11)
tab = Image.new("RGB", (1800, 1300), (55, 45, 40)); tab.paste(pg.resize((1200, 600)), (300, 350))
a = np.array(tab); src = np.float32([[300, 350], [1500, 350], [1500, 950], [300, 950]]); dst = np.float32([[330, 330], [1560, 420], [1470, 1010], [260, 930]])
a = cv2.warpPerspective(a, cv2.getPerspectiveTransform(src, dst), (1800, 1300), borderValue=(55, 45, 40))
save("page_persp", Image.fromarray(a))
print("ok", len(os.listdir(OUT)))
