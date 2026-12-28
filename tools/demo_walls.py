#!/usr/bin/env python3
"""Generates Wallzy's built-in demo wallpapers. Original artwork, drawn entirely by this script.

Each wallpaper is two layers: a complete background and a transparent subject.

    pip install numpy scipy pillow
    python3 tools/demo_walls.py
"""
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw
from scipy.ndimage import gaussian_filter, zoom

W, H = 1296, 2808
ROOT = Path(__file__).resolve().parent.parent / "engine/src/main"
ASSETS = ROOT / "assets/demo"
YY, XX = np.mgrid[0:H, 0:W].astype(np.float32)


def rgb(h):
    return np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)], np.float32) / 255


def gradient(*stops):
    pos = [p for p, _ in stops]
    cols = np.array([rgb(c) for _, c in stops])
    t = np.arange(H) / H
    line = np.stack([np.interp(t, pos, cols[:, i]) for i in range(3)], -1).astype(np.float32)
    return np.repeat(line[:, None], W, 1)


def noise(seed, cells, octaves=5, aspect=1.0):
    r = np.random.default_rng(seed)
    out = np.zeros((H, W), np.float32)
    for o in range(octaves):
        n = cells * 2 ** o
        gy, gx = max(2, int(n * H / W * aspect)) + 1, n + 1
        g = zoom(r.random((gy, gx), np.float32), (H / gy, W / gx), order=1 if n > 60 else 3)
        g = g[:H, :W]
        g = np.pad(g, ((0, H - g.shape[0]), (0, W - g.shape[1])), "edge")
        out += g * 0.5 ** o
    return (out - out.min()) / (out.max() - out.min())


def ridge(seed, base, height, rough=0.55, points=9):
    """Midpoint-displaced ridge line: one y value per column."""
    r = np.random.default_rng(seed)
    pts, amp = r.random(points) * height, height * 0.45
    while len(pts) < W:
        mid = (pts[:-1] + pts[1:]) / 2 + (r.random(len(pts) - 1) - 0.5) * amp
        new = np.empty(len(pts) + len(mid))
        new[0::2], new[1::2] = pts, mid
        pts, amp = new, amp * rough
    return base - np.interp(np.linspace(0, 1, W), np.linspace(0, 1, len(pts)), pts)


def below(line, soft=1.5):
    return np.clip((YY - line[None, :].astype(np.float32)) / soft + 0.5, 0, 1)


def over(img, colour, alpha):
    a = alpha[..., None]
    return img * (1 - a) + colour * a


def glow(cx, cy, r, power=2.0):
    return np.exp(-(np.hypot(XX - cx, YY - cy) / r) ** power)


def disc(cx, cy, r, soft=1.5):
    return np.clip((r - np.hypot(XX - cx, YY - cy)) / soft + 0.5, 0, 1)


def drawn(fn, scale=2):
    """Antialiased coverage of whatever fn draws with PIL."""
    im = Image.new("L", (W * scale, H * scale))
    fn(ImageDraw.Draw(im), scale)
    return np.asarray(im.resize((W, H), Image.LANCZOS), np.float32) / 255


def stars(seed, n, top=1.0):
    r = np.random.default_rng(seed)
    f = np.zeros((H, W), np.float32)
    f[(r.random(n) * H * top).astype(int), (r.random(n) * W).astype(int)] = r.random(n) ** 4 * 14 + 1
    return np.clip(gaussian_filter(f, 1.1) + gaussian_filter(f, 3) * 1.2, 0, 1)


def save(name, bg, colour, alpha, seed):
    grain = np.random.default_rng(seed).normal(0, 0.008, (H, W, 1)).astype(np.float32)
    out = ASSETS / name
    out.mkdir(parents=True, exist_ok=True)

    def u8(a):
        return (np.clip(a, 0, 1) * 255 + 0.5).astype(np.uint8)

    Image.fromarray(u8(bg + grain)).save(out / "background.webp", quality=86, method=5)
    colour = np.where(alpha[..., None] > 0, colour + grain, 0)
    Image.fromarray(np.dstack([u8(colour), u8(alpha)])).save(out / "subject.webp", quality=86, method=5)
    if name == "peak":
        full = Image.fromarray(u8(over(bg, colour, alpha))).resize((360, 780), Image.LANCZOS)
        full.save(ROOT / "res/drawable-nodpi/wallpaper_thumbnail.webp", quality=85)


def peak():
    bg = gradient((0, "16305c"), (0.3, "5a77ab"), (0.5, "f0a987"), (0.62, "ffd9a8"), (1, "ffe9cf"))
    bg += glow(930, 1480, 700)[..., None] * rgb("ff9a5a") * 0.35
    for i, (y, h, c) in enumerate([(1560, 260, "c98f93"), (1720, 300, "a4748a")]):
        bg = over(bg, rgb(c), below(ridge(10 + i, y, h)))
    # One summit rising into the clock.
    x = np.arange(W)
    rough = ridge(5, 0, 150, 0.6, 14)
    line = 640 + np.abs(x - 690) ** 0.93 * 1.75 + rough + 80
    a = below(line)
    n1, n2 = noise(3, 9, 6), noise(4, 5, 5)
    gy, gx = np.gradient(gaussian_filter(n1, 2))
    light = np.clip(0.5 + (gx * 0.9 - gy * 0.5) * 55 + (XX - 690) / 1500, 0, 1)
    rock = rgb("2b2f4d") + light[..., None] * (rgb("a8728a") - rgb("2b2f4d"))
    depth = (YY - line[None]) / 900
    snow = np.clip((0.62 - depth - (n2 - 0.5) * 1.5 + light * 0.25) * 6, 0, 1)
    white = rgb("7f93c4") + light[..., None] * (rgb("ffe6d6") - rgb("7f93c4"))
    col = over(rock, white, snow)
    haze = np.clip((YY - 1500) / 1000, 0, 0.75)
    col = over(col, rgb("6b5478"), haze)
    front = below(ridge(21, 2420, 330))
    col = over(col, rgb("231f3a"), front)
    save("peak", bg, col, np.maximum(a, front), 1)


def planet():
    bg = gradient((0, "060816"), (0.55, "141237"), (1, "2a1547"))
    neb = np.clip(noise(31, 3, 6) - 0.42, 0, 1) * 1.5
    bg += neb[..., None] * rgb("6a3fb5") * 0.8 + glow(200, 2300, 900)[..., None] * rgb("d1477a") * 0.3
    bg += stars(32, 1500)[..., None]
    cx, cy, r = 660, 1180, 440
    dx, dy = (XX - cx) / r, (YY - cy) / r
    rr = np.hypot(dx, dy)
    nz = np.sqrt(np.clip(1 - rr ** 2, 0, 1))
    tilt = np.deg2rad(-20)
    lat = -dx * np.sin(tilt) + dy * np.cos(tilt)
    turb = noise(33, 4, 5, 2.0) - 0.5
    b = 0.5 + 0.5 * np.sin(lat * 19 + turb * 5)
    b2 = 0.5 + 0.5 * np.sin(lat * 7 + 1 + turb * 3)
    col = rgb("e8a064") + b[..., None] * (rgb("ffdcae") - rgb("e8a064"))
    col = over(col, rgb("c4607a"), b2 * 0.55)
    lit = np.clip(-0.62 * dx - 0.5 * dy + 0.6 * nz, 0, 1) ** 0.8
    col = col * (0.05 + lit[..., None] * 1.05) + ((1 - nz) ** 3 * lit)[..., None] * rgb("ffb48a") * 0.5
    body = disc(cx, cy, r)
    u = dx * np.cos(tilt) + dy * np.sin(tilt)
    v = lat / 0.27
    q = np.hypot(u, v)
    band = np.clip((q - 1.25) * 60, 0, 1) * np.clip((2.02 - q) * 60, 0, 1)
    detail = 0.62 + 0.3 * np.sin(q * 48) * np.sin(q * 17)
    ring = band * np.clip(detail, 0, 1) * np.where(np.abs(q - 1.68) < 0.025, 0.1, 1)
    ring_col = rgb("f3cfa5") * (0.65 + 0.35 * np.clip(-u, -1, 1))[..., None]
    back, front = ring * (lat < 0), ring * (lat >= 0)
    a = np.maximum(back, body)
    col = np.where(body[..., None] > 0.5, col, ring_col)
    save("planet", bg, over(col, ring_col, front), np.maximum(a, front), 2)


def balloon():
    bg = gradient((0, "3f8fd0"), (0.45, "9bd0ea"), (0.75, "ffe3c2"), (1, "ffc7a0"))
    cl = np.clip((noise(41, 3, 6, 2.6) - 0.52) * 3.2, 0, 1) * np.clip((YY - 500) / 1300, 0, 1)
    bg = over(bg, rgb("fff6ec"), gaussian_filter(cl, 3) * 0.85)
    for i, (y, c) in enumerate([(2380, "c9a7b4"), (2520, "8f7f9f"), (2660, "5c5c80")]):
        bg = over(bg, rgb(c), below(ridge(42 + i, y, 170, 0.45)))
    cx, cy, r = 650, 1010, 400
    y = (YY - cy) / r
    # Round crown that tapers to the mouth.
    half = np.where(y < 0.1, np.sqrt(np.clip(1.0 - np.minimum(y - 0.1, 0) ** 2 / 1.1 ** 2, 0, 1)),
                    np.clip(1 - np.clip((y - 0.1) / 1.33, 0, 1) ** 1.9 * 0.86, 0, 1))
    half = np.where((y < -1.0) | (y > 1.43), 0, half) * r
    x = (XX - cx) / np.maximum(half, 1)
    a = np.clip((half - np.abs(XX - cx)) / 1.5 + 0.5, 0, 1) * (half > 1)
    lon = np.arcsin(np.clip(x, -1, 1))
    gore = np.floor((lon / np.pi + 0.5) * 10 - 1e-4).astype(int) % 5
    pal = np.array([rgb(c) for c in ("e4483d", "f7b23b", "fff3df", "2e8c8c", "24476b")])
    col = pal[gore]
    seam = np.abs(((lon / np.pi + 0.5) * 10) % 1 - 0.5) * 2
    shade = 0.62 + 0.5 * np.clip(0.75 * np.cos(lon + 0.55) - 0.25 * y, 0, 1)
    col = col * (shade * (1 - 0.16 * seam ** 6))[..., None]
    band = np.abs(y - 0.32) < 0.07
    col = np.where(band[..., None], rgb("fff3df") * shade[..., None], col)
    ropes = drawn(lambda d, s: [d.line([(p * s, 1575 * s), (q * s, 1735 * s)], fill=255, width=4 * s)
                                for p, q in ((600, 612), (633, 637), (667, 663), (700, 688))])
    basket = drawn(lambda d, s: d.rounded_rectangle([604 * s, 1730 * s, 696 * s, 1815 * s], 14 * s, fill=255))
    weave = 0.8 + 0.2 * np.sign(np.sin(XX / 5) * np.sin(YY / 5))
    col = over(col, rgb("4a3527"), ropes)
    col = np.where(basket[..., None] > 0.02, rgb("9a6338") * weave[..., None], col)
    save("balloon", bg, col, np.maximum(np.maximum(a, ropes), basket), 3)


def cactus():
    bg = gradient((0, "f26b4f"), (0.35, "ff9d62"), (0.62, "ffd08a"), (1, "ffe2ad"))
    sun = disc(650, 1060, 360, 2)
    bg += glow(650, 1060, 760)[..., None] * rgb("ffd07a") * 0.28
    bg = over(bg, rgb("fff0c4"), sun)
    bg = over(bg, rgb("d9694f"), below(ridge(51, 1880, 330, 0.4, 6)))
    bg = over(bg, rgb("b14c4a"), below(ridge(52, 2060, 230, 0.42, 7)))

    def shape(d, s):
        def limb(pts, w):
            pts = [(x * s, y * s) for x, y in pts]
            d.line(pts, fill=255, width=w * s, joint="curve")
            for x, y in pts:
                d.ellipse([x - w * s / 2, y - w * s / 2, x + w * s / 2, y + w * s / 2], fill=255)

        def elbow(x0, x1, y, top, w):
            k = 1 if x1 > x0 else -1
            t = np.linspace(0, np.pi / 2, 14)
            bend = [(x1 - k * 90 + k * 90 * np.sin(u), y - 90 + 90 * np.cos(u)) for u in t]
            limb([(x0, y)] + bend + [(x1, top)], w)

        limb([(650, 860), (650, 2500)], 190)
        elbow(650, 330, 1620, 1190, 128)
        elbow(650, 960, 1440, 960, 132)

    a = drawn(shape)
    # Distance from the edge stands in for roundness.
    soft = gaussian_filter(a, 26)
    gy, gx = np.gradient(soft)
    light = np.clip(0.42 - gx * 26 - gy * 12, 0, 1)
    col = rgb("0f3f3c") + light[..., None] * (rgb("5fa36b") - rgb("0f3f3c"))
    ribs = 0.5 + 0.5 * np.cos((XX - 650) / 32 * 2 * np.pi)
    col *= (0.8 + 0.2 * ribs)[..., None]
    r = np.random.default_rng(53)
    sp = np.zeros((H, W), np.float32)
    for x in range(26, W, 32):
        for y in range(820 + (x // 32 % 2) * 22, 2500, 44):
            sp[y:y + 5, x:x + 3] = 0.6 + r.random() * 0.4
    col = over(col, rgb("ffe9b8"), gaussian_filter(sp, 0.7))
    x = np.arange(W)
    dune = 2330 + 60 * np.sin(x / 260 + 0.6) + 22 * np.sin(x / 90)
    ground = below(dune)
    sand = rgb("8d3c43") + np.clip((YY - 2280) / 520, 0, 1)[..., None] * (rgb("4c2036") - rgb("8d3c43"))
    sand = sand * (0.94 + 0.1 * np.sin(YY / 9 + np.sin(XX / 120) * 5))[..., None]
    col = over(col, sand, ground)
    save("cactus", bg, col, np.maximum(a, ground), 4)


def lighthouse():
    bg = gradient((0, "07152b"), (0.4, "15395a"), (0.62, "3d7487"), (0.72, "7fa79c"), (1, "163a4e"))
    bg += (stars(61, 900, 0.55) * np.clip(1 - YY / 1700, 0, 1))[..., None]
    lx, ly = 760, 905
    ang = np.arctan2(YY - ly, XX - lx)
    dist = np.hypot(XX - lx, YY - ly)
    for centre in (np.pi - 0.16, -0.16):
        d = np.abs(np.angle(np.exp(1j * (ang - centre))))
        bg += (np.exp(-(d / 0.075) ** 2) * np.exp(-dist / 900))[..., None] * rgb("ffe3a1") * 0.6
    sea = below(np.full(W, 2010.0), 2)
    waves = 0.5 + 0.5 * np.sin(YY / 7 + noise(62, 6, 4, 3) * 14)
    bg = over(bg, rgb("0d2c40") + (waves * np.exp(-(YY - 2010) / 420))[..., None] * rgb("3c6a72") * 0.6, sea)

    def poly(*p):
        return drawn(lambda d, s: d.polygon([(x * s, y * s) for x, y in p], fill=255))

    tower = poly((655, 1010), (865, 1010), (925, 2160), (595, 2160))
    half = 105 + (YY - 1010) / 1150 * 60
    u = np.clip((XX - lx) / half, -1, 1)
    shade = 0.3 + 0.75 * np.clip(np.cos(u * 1.35 + 0.65), 0, 1)
    stripe = ((YY - 1010 + u ** 2 * 26) // 230).astype(int) % 2
    col = np.where(stripe[..., None] == 0, rgb("eef0ea"), rgb("c8413c")) * shade[..., None]
    a = tower
    for shp, c in [
        (poly((620, 965), (900, 965), (875, 1018), (645, 1018)), "24384a"),
        (poly((690, 830), (830, 830), (830, 968), (690, 968)), "ffe9ae"),
        (poly((660, 834), (860, 834), (760, 725)), "a8322f"),
        (poly((752, 660), (768, 660), (768, 740), (752, 740)), "24384a"),
    ]:
        col, a = over(col, rgb(c) * (0.8 + 0.2 * shade[..., None]), shp), np.maximum(a, shp)
    bars = drawn(lambda d, s: [d.rectangle([x * s, 830 * s, (x + 6) * s, 968 * s], fill=255) for x in (690, 733, 777, 824)])
    col = over(col, rgb("24384a"), bars)
    for y in (1330, 1790):
        win = drawn(lambda d, s, y=y: d.rounded_rectangle([738 * s, y * s, 782 * s, (y + 84) * s], 22 * s, fill=255))
        col = over(col, rgb("ffcf73"), win)
    x = np.arange(W)
    cliff = 2150 + np.clip(np.abs(x - 860) - 260, 0, None) ** 1.12 * 0.9 + ridge(63, 0, 70, 0.6, 20) + 40
    rock = below(cliff)
    n = noise(64, 10, 5)
    gy, gx = np.gradient(gaussian_filter(n, 2))
    rc = rgb("0b1a28") + np.clip(0.3 - gx * 30 - gy * 30, 0, 1)[..., None] * rgb("35556a")
    col = over(col, rc, rock)
    save("lighthouse", bg, col, np.maximum(a, rock), 5)


def wave():
    bg = gradient((0, "f7d9c4"), (0.4, "f4b8a8"), (0.7, "c98aa6"), (1, "80628f"))
    bg = over(bg, rgb("f2614e"), disc(860, 900, 230, 2))
    bg = over(bg, rgb("fbe9da"), np.clip((noise(71, 3, 4, 5) - 0.6) * 4, 0, 1) * 0.6)
    x = np.arange(W)
    col = np.zeros((H, W, 3), np.float32)
    a = np.zeros((H, W), np.float32)
    layers = [
        (960, 330, 2.05, 0.2, "2f7f95", "dff3ef"),
        (1330, 260, 1.55, 1.9, "1f6484", "cfeae9"),
        (1690, 210, 2.2, 3.9, "174b70", "bfe0e6"),
        (2060, 170, 1.7, 5.3, "10355a", "a9d2de"),
        (2400, 120, 2.4, 0.9, "0b2444", "8fbfd2"),
    ]
    for i, (y, amp, f, ph, c, foam) in enumerate(layers):
        t = x / W * np.pi * f + ph
        # Sharpened crests read as swell rather than a sine curve.
        line = y + amp * (1 - 2 * np.exp(1.1 * (np.sin(t) - 1)))
        m = below(line)
        d = YY - line[None]
        flow = np.sin(d / 21 + np.sin(XX / 150 + i) * 1.6)
        lines = np.clip((flow - 0.8) * 6, 0, 1) * np.exp(-d / 330) * 0.65
        body = rgb(c) * (1.12 - np.clip(d / 900, 0, 0.45))[..., None]
        body = over(body, rgb(foam), np.clip(lines, 0, 1))
        edge = 26 + 20 * noise(72 + i, 16, 3)
        body = over(body, rgb("fffaf2"), np.clip((edge - d) / 3, 0, 1))
        shadow = np.exp(-np.clip(-d, 0, None) / 45) * (d < 0) * 0.3
        col = over(col * (1 - (shadow * (a > 0))[..., None]), body, m)
        a = np.maximum(a, m)
    save("wave", bg, col, a, 6)


def pines():
    bg = gradient((0, "0b1d33"), (0.45, "1f4f63"), (0.75, "6fa08f"), (1, "c9d8b0"))
    bg += (stars(81, 700, 0.5) * np.clip(1 - YY / 1500, 0, 1))[..., None]
    moon = disc(430, 760, 210, 2)
    bg += glow(430, 760, 560)[..., None] * rgb("bfe3d0") * 0.22
    bg = over(bg, rgb("f3f1dc") * (0.9 + 0.1 * noise(82, 8, 4))[..., None], moon)
    bg = over(bg, rgb("3a6a72"), below(ridge(83, 1700, 260)))
    r = np.random.default_rng(84)

    def forest(trees):
        def draw(d, s):
            for cx, top, h, w in trees:
                tiers = 11
                for i in range(tiers):
                    y0, y1 = top + h * i / tiers * 0.94, top + h * (i + 1.75) / tiers
                    half = w * (0.12 + 0.88 * (i + 1) / tiers) / 2
                    jag = [(cx - half + 2 * half * k / 8, y1 + (18 if k % 2 else -6)) for k in range(9)]
                    d.polygon([(x * s, y * s) for x, y in [(cx, y0)] + jag[::-1]], fill=255)
                d.rectangle([(cx - w * 0.03) * s, (top + h * 0.9) * s, (cx + w * 0.03) * s, H * s], fill=255)
        return drawn(draw)

    far = forest([(x, 1500 + r.random() * 260, 1000, 250) for x in range(-40, W + 90, 105)])
    bg = over(bg, rgb("28545c"), far)
    near = forest([(890, 560, 1950, 640), (330, 1130, 1500, 480), (1230, 1250, 1400, 460), (60, 1500, 1200, 400), (610, 1560, 1200, 400)])
    mist = np.clip((YY - 1300) / 1500, 0, 1)[..., None]
    col = rgb("0c2a30") + mist * (rgb("1d4a4a") - rgb("0c2a30"))
    col = col * (0.86 + 0.28 * noise(85, 24, 4))[..., None]
    ground = below(ridge(86, 2620, 90))
    save("pines", bg, over(col, rgb("081d22"), ground), np.maximum(near, ground), 7)


def city():
    bg = gradient((0, "2a1b4e"), (0.4, "8a3f7d"), (0.62, "f0785f"), (0.8, "ffc27a"), (1, "ffd9a0"))
    bg = over(bg, rgb("ffe7b0"), disc(420, 1500, 260, 2))
    r = np.random.default_rng(91)
    for c, lo, hi in (("a34f76", 1350, 1750), ("6d3568", 1500, 1900)):
        x = 0
        while x < W:
            w = int(70 + r.random() * 120)
            top = int(lo + r.random() * (hi - lo))
            bg[top:, x:x + w] = rgb(c)
            x += w
    col = np.zeros((H, W, 3), np.float32)
    a = np.zeros((H, W), np.float32)

    def tower(x, w, top, base, lit, crown):
        body = rgb(base) * (1.15 - 0.5 * (np.arange(w) / w))[None, :, None]
        col[top:, x:x + w] = body
        a[top:, x:x + w] = 1
        cw, ch = 26, 40
        for yy in range(top + 40, H - ch, ch):
            for xx in range(x + 16, x + w - 24, cw):
                on = r.random() < 0.42
                col[yy:yy + 22, xx:xx + 14] = rgb(lit) * (0.7 + 0.3 * r.random()) if on else rgb(base) * 0.62
        if crown == "spire":
            for k, (cwid, y1) in enumerate(((0.7, 70), (0.42, 130), (0.18, 190))):
                hw = int(w * cwid / 2)
                col[top - y1:top, x + w // 2 - hw:x + w // 2 + hw] = rgb(base) * (1 - 0.1 * k)
                a[top - y1:top, x + w // 2 - hw:x + w // 2 + hw] = 1
            col[top - 430:top - 190, x + w // 2 - 4:x + w // 2 + 4] = rgb(base)
            a[top - 430:top - 190, x + w // 2 - 4:x + w // 2 + 4] = 1
        if crown == "slope":
            for i in range(w):
                y = int(top - 150 * i / w)
                col[y:top, x + i] = rgb(base) * (1.15 - 0.5 * i / w)
                a[y:top, x + i] = 1

    tower(30, 270, 1500, "3b2357", "ffd27f", "slope")
    tower(960, 300, 1260, "35204f", "ffcf8a", "slope")
    tower(500, 330, 980, "2a1a45", "ffe2a6", "spire")
    tower(250, 250, 1820, "21153a", "ffc56b", "")
    tower(800, 260, 1960, "1d1233", "ffd58c", "")
    tower(0, 210, 2140, "180f2c", "ffc97a", "")
    tower(1080, 216, 2060, "180f2c", "ffc97a", "")
    save("city", bg, col, a, 8)


def flower():
    bg = gradient((0, "ffe9ec"), (0.6, "f9c6d0"), (1, "e79bb0"))
    bg += (noise(101, 2, 3)[..., None] - 0.5) * 0.05
    cx, cy = 650, 1330
    ang, dist = np.arctan2(YY - cy, XX - cx), np.hypot(XX - cx, YY - cy)
    col = np.zeros((H, W, 3), np.float32)
    a = np.zeros((H, W), np.float32)
    x = np.clip((YY - cy) / (H - cy), 0, 1)
    stem_x = cx + 60 * np.sin(x * 2.4)
    stem = np.clip((27 - np.abs(XX - stem_x)) / 1.5, 0, 1) * (YY > cy)
    col = over(col, rgb("3f7d58") * (0.75 + 0.5 * np.clip((stem_x - XX) / 54 + 0.5, 0, 1))[..., None], stem)
    a = np.maximum(a, stem)
    for lx, ly, rot, c in ((860, 2080, -0.62, "4c9168"), (470, 2310, 0.7 + np.pi, "3c7a56")):
        u = (XX - lx) * np.cos(rot) + (YY - ly) * np.sin(rot)
        v = -(XX - lx) * np.sin(rot) + (YY - ly) * np.cos(rot)
        m = np.clip((95 * np.clip(1 - (u / 260) ** 2, 0, 1) - np.abs(v)) / 1.5, 0, 1)
        shade = 0.8 + 0.3 * (v < 0) + 0.12 * np.sin(u / 14 + np.abs(v) / 8)
        col, a = over(col, rgb(c) * shade[..., None], m), np.maximum(a, m)
    for n, radius, off, c0, c1 in ((14, 600, 0, "c81f4f", "ff7d8f"), (12, 480, 0.2, "d92f5a", "ff97a0"), (10, 350, 0.05, "e8476a", "ffb3b3")):
        k = np.pi / n
        rel = (ang + off + k) % (2 * k) - k
        width = np.abs(rel) / k
        edge = radius * (0.72 + 0.28 * np.sqrt(np.clip(1 - width ** 2, 0, 1)))
        m = np.clip((edge - dist) / 1.5, 0, 1)
        shadow = np.exp(-np.clip(dist - edge, 0, None) / 28) * 0.35 * (dist > edge)
        col *= (1 - shadow)[..., None]
        t = np.clip(dist / radius, 0, 1)
        body = rgb(c0) + (t ** 1.4)[..., None] * (rgb(c1) - rgb(c0))
        body = body * (1.06 - 0.3 * width ** 3 + 0.03 * np.cos(rel * n * 9))[..., None]
        col, a = over(col, body, m), np.maximum(a, m)
    core = disc(cx, cy, 128, 2)
    seeds = 0.5 + 0.5 * np.cos(dist / 6.2 + ang * 13) * np.cos(dist / 6.2 - ang * 21)
    col = over(col, rgb("f2a72e") * (0.55 + 0.6 * seeds * (1 - dist / 300))[..., None], core)
    save("flower", bg, col, a, 9)


def orbs():
    bg = gradient((0, "8f8be6"), (0.5, "a9b4f5"), (1, "7f95e6"))
    bg += glow(1100, 500, 800)[..., None] * rgb("ff9fd0") * 0.12
    col = np.zeros((H, W, 3), np.float32)
    a = np.zeros((H, W), np.float32)
    for cx, cy, r, c, d in ((320, 1230, 250, "8f7bff", "3b2bb0"), (980, 1080, 190, "ffb36b", "d4552b"),
                            (900, 2130, 460, "6fd3ff", "1c5fd0"), (180, 2420, 380, "ff9ad0", "b5327f"), (690, 1500, 340, "ff7f8f", "b71f4a")):
        dx, dy = (XX - cx) / r, (YY - cy) / r
        q = np.clip(1 - dx ** 2 - dy ** 2, 0, 1)
        nz = np.sqrt(q)
        lit = np.clip(-0.5 * dx - 0.62 * dy + 0.6 * nz, 0, 1)
        body = rgb(d) + lit[..., None] * (rgb(c) - rgb(d))
        spec = np.clip(-0.42 * dx - 0.52 * dy + 0.745 * nz, 0, 1) ** 70
        rim = (1 - nz) ** 4 * np.clip(0.6 * dx + 0.7 * dy, 0, 1)
        body = body + spec[..., None] * 0.9 + rim[..., None] * rgb("dfe6ff") * 0.7
        shadow = np.exp(-np.clip(np.hypot(XX - cx - 30, YY - cy - 60) - r, 0, None) / 70) * 0.35
        col = col * (1 - shadow * (a > 0))[..., None]
        m = disc(cx, cy, r)
        col, a = over(col, body, m), np.maximum(a, m)
    save("orbs", bg, col, a, 10)


def sail():
    bg = gradient((0, "14304f"), (0.35, "3f7d9c"), (0.58, "f6c79a"), (0.68, "ffe5bd"), (1, "ffe5bd"))
    bg += glow(900, 1830, 700)[..., None] * rgb("ffb36b") * 0.4
    bg = over(bg, rgb("fff3d8"), disc(900, 1790, 130, 2))
    cl = np.clip((noise(111, 3, 5, 5) - 0.55) * 3, 0, 1)
    bg = over(bg, rgb("ffd9c0"), cl * 0.55)
    water = below(np.full(W, 1900.0), 2)
    ripple = 0.5 + 0.5 * np.sin(YY / 6 + noise(112, 5, 4, 4) * 16)
    path = np.exp(-((XX - 900) / (90 + (YY - 1900) * 0.35)) ** 2) * ripple
    sea = rgb("2f6a86") + np.clip((YY - 1900) / 900, 0, 1)[..., None] * (rgb("123650") - rgb("2f6a86"))
    bg = over(bg, sea + path[..., None] * rgb("ffc98f") * 0.6, water)

    def poly(points):
        return drawn(lambda d, s: d.polygon([(x * s, y * s) for x, y in points], fill=255))

    def curve(p0, p1, bulge, n=30):
        t = np.linspace(0, 1, n)
        nx, ny = -(p1[1] - p0[1]), p1[0] - p0[0]
        ln = np.hypot(nx, ny)
        return [(p0[0] + (p1[0] - p0[0]) * u + nx / ln * bulge * np.sin(np.pi * u),
                 p0[1] + (p1[1] - p0[1]) * u + ny / ln * bulge * np.sin(np.pi * u)) for u in t]

    main = poly(curve((600, 720), (1010, 1880), -70) + curve((1010, 1880), (600, 1900), 14))
    jib = poly(curve((575, 830), (240, 1870), 46) + curve((240, 1870), (565, 1890), -16))
    mast = poly([(578, 660), (590, 660), (594, 2010), (574, 2010)])
    hull = poly([(190, 1960), (1080, 1945), (985, 2110)] + [(960, 2125), (340, 2125)] + [(270, 2080)])
    stripe = hull * np.clip(1 - np.abs(YY - 1990) / 12, 0, 1)
    seams = 0.9 + 0.1 * np.clip(np.abs(((YY + (XX - 600) * 0.12) % 150) - 75) / 6, 0, 1)
    col = np.zeros((H, W, 3), np.float32)
    white = (rgb("fff7ea") * (0.72 + 0.32 * np.clip((XX - 600) / 420, 0, 1))[..., None]) * seams[..., None]
    red = (rgb("ea5a4a") * (0.72 + 0.34 * np.clip((XX - 240) / 330, 0, 1))[..., None]) * seams[..., None]
    a = np.zeros((H, W), np.float32)
    for m, c in ((mast, rgb("5a3a2a")), (main, white), (jib, red), (hull, rgb("1d2f45")), (stripe, rgb("fff7ea"))):
        col, a = over(col, c, m), np.maximum(a, m)
    wave_line = 2095 + 10 * np.sin(np.arange(W) / 40) + 6 * np.sin(np.arange(W) / 17)
    front = below(wave_line) * np.exp(-np.clip((np.abs(XX - 640) - 520) / 90, 0, None)) * np.clip((2230 - YY) / 90, 0, 1)
    col, a = over(col, rgb("2b617c") + path[..., None] * 0.2, front), np.maximum(a, front)
    save("sail", bg, col, a, 11)


def arches():
    bg = gradient((0, "f4e6d6"), (1, "e7cdb5"))
    bg = over(bg, rgb("e98a5b"), disc(900, 800, 210, 2))
    col = np.zeros((H, W, 3), np.float32)
    a = np.zeros((H, W), np.float32)
    for cx, top, half, c, seed in ((930, 1330, 420, "c9694b", 1), (330, 1010, 400, "2f5d62", 2), (760, 1820, 470, "e6b566", 3)):
        cy = top + half
        for i, k in enumerate((1.0, 0.78, 0.56, 0.34)):
            r = half * k
            m = np.where(YY < cy, disc(cx, cy, r), np.clip((r - np.abs(XX - cx)) / 1.5 + 0.5, 0, 1))
            shade = 1.08 - 0.13 * i + 0.1 * np.clip((cx - XX) / half, -1, 1)
            tex = 0.97 + 0.06 * noise(120 + seed, 60, 3)
            sh = np.exp(-np.clip(np.hypot(XX - cx, np.minimum(YY - cy, 0)) - r, 0, None) / 40) * 0.25
            col = col * (1 - sh * (a > 0))[..., None]
            col, a = over(col, rgb(c) * (shade * tex)[..., None], m), np.maximum(a, m)
    save("arches", bg, col, a, 12)


def recolour(source, name, hue, sat=1.0, val=1.0):
    """A second palette for an existing scene: turns the hue and scales saturation and brightness."""
    out = ASSETS / name
    out.mkdir(parents=True, exist_ok=True)
    k = np.array([0.299, 0.587, 0.114], np.float32)
    c, s = np.cos(np.deg2rad(hue)), np.sin(np.deg2rad(hue))
    m = np.array([[.299 + .701 * c + .168 * s, .587 - .587 * c + .330 * s, .114 - .114 * c - .497 * s],
                  [.299 - .299 * c - .328 * s, .587 + .413 * c + .035 * s, .114 - .114 * c + .292 * s],
                  [.299 - .300 * c + 1.25 * s, .587 - .588 * c - 1.05 * s, .114 + .886 * c - .203 * s]], np.float32)
    for part in ("background", "subject"):
        im = Image.open(ASSETS / source / f"{part}.webp")
        px = np.asarray(im.convert("RGBA"), np.float32) / 255
        c3 = px[..., :3] @ m.T
        grey = (c3 @ k)[..., None]
        c3 = np.clip((grey + (c3 - grey) * sat) * val, 0, 1)
        arr = np.dstack([c3, px[..., 3:]]) if part == "subject" else c3
        Image.fromarray((arr * 255 + 0.5).astype(np.uint8)).save(out / f"{part}.webp", quality=86, method=5)


SCENES = (peak, planet, balloon, cactus, lighthouse, wave, pines, city, flower, orbs, sail, arches)
VARIANTS = (("planet", "planet-jade", 150, 0.9), ("wave", "wave-dusk", -50, 0.95), ("cactus", "cactus-night", 140, 0.7, 0.72),
            ("city", "city-frost", 65, 0.8, 1.05), ("orbs", "orbs-citrus", 120, 1.0), ("flower", "flower-violet", 70, 0.85))

if __name__ == "__main__":
    with ProcessPoolExecutor(3) as pool:
        for job in [pool.submit(f) for f in SCENES]:
            job.result()
        for job in [pool.submit(recolour, *v) for v in VARIANTS]:
            job.result()
