#!/usr/bin/env python3
"""Рисует все схемы букв из glyphs/ru.txt в PNG для визуальной проверки: tools/preview_glyphs.py out.png"""
import sys, re
from PIL import Image, ImageDraw, ImageFont
try: font = ImageFont.truetype("DejaVuSans.ttf", 11)
except OSError: font = ImageFont.load_default()
def cr(p, step=2.0):
    if len(p) < 3: return p
    out = []; q = [p[0]] + p + [p[-1]]
    for i in range(1, len(q) - 2):
        p0, p1, p2, p3 = q[i-1], q[i], q[i+1], q[i+2]
        d = max(1, int(((p2[0]-p1[0])**2 + (p2[1]-p1[1])**2) ** .5 / step))
        for k in range(d):
            t = k / d
            f = lambda a, b, c, e: .5*((2*b) + (-a+c)*t + (2*a-5*b+4*c-e)*t*t + (-a+3*b-3*c+e)*t**3)
            out.append((f(p0[0], p1[0], p2[0], p3[0]), f(p0[1], p1[1], p2[1], p3[1])))
    out.append(p[-1]); return out
gl = {}; cur = None
for line in open("app/src/main/assets/glyphs/ru.txt", encoding="utf-8"):
    line = line.strip()
    if line.startswith("G "):
        cur = line.split()[1]; gl[cur] = (float(line.split("adv=")[1]), [])
    elif line[:2] in ("S ", "L "):
        pts = [tuple(map(float, t.split(","))) for t in line[2:].split()]
        gl[cur][1].append((line[0], pts))
cols = 11; cw, ch = 90, 190; sc = 1.0
rows = (len(gl) + cols - 1) // cols
im = Image.new("RGB", (cols * cw, rows * ch), "white"); d = ImageDraw.Draw(im)
for i, (k, (adv, strokes)) in enumerate(gl.items()):
    ox, oy = (i % cols) * cw + 10, (i // cols) * ch + 30
    for y in (0, 50, 100, 150): d.line([(ox - 5, oy + y), (ox + 80, oy + y)], fill=(210, 210, 210) if y != 100 else (150, 150, 200))
    for kind, pts in strokes:
        pl = cr(pts) if kind == "S" else pts
        pl = [(ox + x * sc, oy + y * sc) for x, y in pl]
        d.line(pl, fill="black", width=3, joint="curve")
        if len(pl) == 1 or all(p == pl[0] for p in pl): d.ellipse([pl[0][0]-2, pl[0][1]-2, pl[0][0]+2, pl[0][1]+2], fill="black")
    d.text((ox, oy - 25), k.replace("ru.", ""), fill=(200, 0, 0), font=font)
im.save(sys.argv[1])
