"""Draws the wallpapers of the Pixel, Terminal, Aurora and Pop templates.

    python tools/make_skin_assets.py

Everything is generated from code (no third-party images). Needs Pillow and numpy.
"""
import math
import random
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
TEMPLATES = ROOT / "app" / "src" / "main" / "assets" / "templates"


def hexc(s):
    s = s.lstrip("#")
    return np.array([int(s[i:i + 2], 16) for i in (0, 2, 4)], dtype=np.float32)


def save_png(img: Image.Image, path: Path, colors=None):
    path.parent.mkdir(parents=True, exist_ok=True)
    if colors:
        img = img.convert("RGB").quantize(colors=colors, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE)
    img.save(path, optimize=True)
    print(f"{path.relative_to(ROOT)}: {img.size[0]}x{img.size[1]}, {path.stat().st_size} bytes")


def smooth_noise(n, scale, rng):
    """1D value noise in 0..1 with features about `scale` samples wide."""
    pts = rng.random(int(n / scale) + 3)
    x = np.arange(n) / scale
    i = x.astype(int)
    f = x - i
    f = f * f * (3 - 2 * f)
    return pts[i] * (1 - f) + pts[i + 1] * f


# ---- Pixel: 8-bit landscape at dusk --------------------------------------------------------

BAYER4 = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]) / 16.0


def pixel_landscape(path: Path):
    W, H = 240, 135
    rng = np.random.default_rng(7)
    sky = [hexc(c) for c in ("#1b1036", "#241446", "#311858", "#431d68", "#5b2474", "#782c7c",
                             "#97377f", "#b9457e", "#d75b79", "#ee7b70", "#ffa36f", "#ffc983")]
    horizon = 96
    img = np.zeros((H, W, 3), dtype=np.float32)
    ys, xs = np.mgrid[0:H, 0:W]
    t = np.clip(ys / horizon, 0, 1) ** 1.45
    p = t * (len(sky) - 1)
    base = np.floor(p).astype(int)
    frac = p - base
    # Dither only near the edge of each band, like hand-made pixel art.
    edge = np.clip((frac - 0.5) * 3.2 + 0.5, 0, 1)
    idx = np.clip(base + (edge > BAYER4[ys % 4, xs % 4]), 0, len(sky) - 1)
    pal = np.stack(sky)
    img[:] = pal[idx]

    def px(x, y, c):
        if 0 <= x < W and 0 <= y < H:
            img[y, x] = hexc(c) if isinstance(c, str) else c

    # Moon with a dithered halo.
    mx, my, mr = 186, 30, 12
    for y in range(my - mr - 7, my + mr + 8):
        for x in range(mx - mr - 7, mx + mr + 8):
            d = math.hypot(x - mx, y - my)
            if mr < d <= mr + 3 and (x + y) % 2 == 0:
                px(x, y, img[y, x] * 0.55 + hexc("#ffd9a8") * 0.45 if 0 <= y < H and 0 <= x < W else "#000000")
            elif mr + 3 < d <= mr + 6 and (x % 2 == 0 and y % 2 == 0):
                px(x, y, img[y, x] * 0.7 + hexc("#ffd9a8") * 0.3 if 0 <= y < H and 0 <= x < W else "#000000")
    for y in range(my - mr, my + mr + 1):
        for x in range(mx - mr, mx + mr + 1):
            d = math.hypot(x - mx, y - my)
            if d <= mr + 0.3:
                c = "#fff1c7"
                if math.hypot(x - mx - 4, y - my - 3) > mr - 0.5:
                    c = "#f6d79a"   # shaded rim, bottom-left
                px(x, y, c)
    for cx, cy, r in ((-4, -3, 2.6), (3, 4, 2.0), (5, -5, 1.3), (-2, 6, 1.2), (-7, 3, 1.0)):
        for y in range(my + cy - 3, my + cy + 4):
            for x in range(mx + cx - 3, mx + cx + 4):
                if math.hypot(x - mx - cx, y - my - cy) <= r:
                    px(x, y, "#ecc98c")

    # Stars, denser at the top.
    for _ in range(170):
        x, y = int(rng.integers(0, W)), int(rng.integers(0, 70))
        if math.hypot(x - mx, y - my) < mr + 8 or rng.random() < y / 80:
            continue
        r = rng.random()
        px(x, y, "#fff6d5" if r < 0.25 else "#cdb9ff" if r < 0.6 else "#8c78d0")
    for x, y in ((22, 12), (64, 26), (118, 9), (150, 40), (224, 16), (96, 44), (40, 52)):
        px(x, y, "#ffffff")
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            px(x + dx, y + dy, "#b9a6f5")

    # Pixel clouds: a dark body with a lit top edge.
    def cloud(cx, cy, w):
        mask = np.zeros((H, W), bool)
        for k in range(5):
            bx = cx - w / 2 + w * (k + 0.5) / 5
            bw = w / 4 + (k % 2) * w / 10
            bh = 2.2 + (k % 3)
            mask |= ((xs - bx) / bw) ** 2 + ((ys - cy) / bh) ** 2 <= 1
        mask &= ys <= cy + 1
        top = mask & ~np.roll(mask, 1, axis=0)
        img[mask] = hexc("#6a2f7d")
        img[top] = hexc("#c4608c")
    cloud(66, 60, 70)
    cloud(170, 50, 54)
    cloud(118, 72, 46)

    def ridge(base_y, amp, scale, seed, sharp):
        r = np.random.default_rng(seed)
        n = smooth_noise(W, scale, r) * 0.65 + smooth_noise(W, scale / 3, r) * 0.35
        if sharp:
            n = 1 - np.abs(n * 2 - 1)
        return (base_y - n * amp).astype(int)

    def fill_ridge(top, body, rim):
        for x in range(W):
            img[top[x]:, x] = hexc(body)
            img[top[x], x] = hexc(rim)

    fill_ridge(ridge(92, 26, 48, 3, True), "#7b3a80", "#d0668a")
    fill_ridge(ridge(104, 18, 34, 5, True), "#542467", "#8c3f7f")
    hills = ridge(116, 7, 60, 11, False)
    fill_ridge(hills, "#2c1444", "#3d1c57")

    # Pine trees along the hills: back row lighter, front row darker.
    def pine(x0, base_y, h, color):
        for i in range(h):
            half = int((i % 4) * 0.8 + i * 0.28)
            y = base_y - h + i
            for x in range(x0 - half, x0 + half + 1):
                px(x, y, color)
        px(x0, base_y, color)
    for x in range(-2, W + 2, 7):
        pine(x + int(rng.integers(-2, 3)), int(hills[min(max(x, 0), W - 1)]) + 2, int(rng.integers(9, 15)), "#24103b")
    front = np.array([126 - 3 * math.sin(x / 19) for x in range(W)]).astype(int)
    for x in range(W):
        img[front[x]:, x] = hexc("#160a26")
    for x in range(0, W, 11):
        pine(x + int(rng.integers(-3, 4)), int(front[min(max(x, 0), W - 1)]) + 3, int(rng.integers(14, 24)), "#160a26")

    # A small cabin with a lit window, and fireflies.
    cx, cy = 58, int(hills[58]) + 1
    for y in range(cy - 6, cy + 1):
        for x in range(cx - 5, cx + 6):
            px(x, y, "#1d0e30")
    for i in range(5):
        for x in range(cx - 6 + i, cx + 7 - i):
            px(x, cy - 7 - i, "#1d0e30")
    for y in range(cy - 4, cy - 1):
        for x in range(cx - 2, cx + 1):
            px(x, y, "#ffd23f")
    px(cx + 3, cy - 12, "#1d0e30"); px(cx + 3, cy - 13, "#1d0e30")
    for i, (dx, dy) in enumerate(((3, -16), (4, -19), (3, -22), (5, -25), (4, -28))):
        px(cx + dx, cy + dy, img[cy + dy, cx + dx] * 0.5 + hexc("#b98fb8") * 0.5)
    for _ in range(26):
        x, y = int(rng.integers(0, W)), int(rng.integers(112, H))
        px(x, y, "#ffd23f" if rng.random() < 0.6 else "#ff9f40")

    save_png(Image.fromarray(img.clip(0, 255).astype(np.uint8)), path, colors=64)


# ---- Terminal: green phosphor CRT -----------------------------------------------------------

def crt(path: Path):
    W, H = 960, 540
    ys, xs = np.mgrid[0:H, 0:W].astype(np.float32)
    nx = (xs / W - 0.5) * 2
    ny = (ys / H - 0.5) * 2
    r2 = nx ** 2 + ny ** 2
    base = np.where((ys.astype(int) % 2) == 0, 1.0, 0.62)[..., None]
    col = hexc("#03150a") * base
    glow = np.exp(-r2 * 1.6)[..., None] * hexc("#0b3a1c") * 0.9
    img = (col + glow) * (1 - 0.55 * np.clip(r2 / 2, 0, 1) ** 1.3)[..., None]
    # Rounded black corners, like the bezel of an old monitor.
    m, rad = 10, 60
    qx = np.clip(np.maximum(m + rad - xs, xs - (W - m - rad)), 0, None)
    qy = np.clip(np.maximum(m + rad - ys, ys - (H - m - rad)), 0, None)
    outside = (np.hypot(qx, qy) > rad) | (xs < m) | (xs >= W - m) | (ys < m) | (ys >= H - m)
    img[outside] = 0
    save_png(Image.fromarray(img.clip(0, 255).astype(np.uint8)), path, colors=48)


# ---- Aurora: northern lights over a lake ---------------------------------------------------

def aurora(path: Path):
    W, H = 960, 540
    rng = np.random.default_rng(21)
    ys, xs = np.mgrid[0:H, 0:W].astype(np.float32)
    t = ys / H
    top, mid, low = hexc("#01030a"), hexc("#04102a"), hexc("#0b2a44")
    sky = np.where((t < 0.55)[..., None],
                   top + (mid - top) * (t / 0.55)[..., None],
                   mid + (low - mid) * np.clip((t - 0.55) / 0.3, 0, 1)[..., None])
    img = sky.copy()
    # Stars (fainter where the aurora is).
    for _ in range(700):
        x, y = int(rng.integers(0, W)), int(rng.integers(0, int(H * 0.72)))
        b = rng.random() ** 3 * 255
        img[y, x] += b * np.array([0.9, 0.95, 1.0])
    light = np.zeros_like(img)
    for base, amp, ph, height, strength, low_c, high_c in (
            (0.38, 0.06, 0.4, 0.30, 1.15, "#2dffa8", "#7a4dff"),
            (0.25, 0.05, 2.1, 0.22, 0.6, "#36f2c0", "#c04dff")):
        yc = H * (base + amp * np.sin(2 * math.pi * xs[0] / W * 1.2 + ph) + amp * 0.45 * np.sin(2 * math.pi * xs[0] / W * 3.3 + ph * 2))
        rays = smooth_noise(W, 90, rng) * 0.55 + smooth_noise(W, 14, rng) * 0.3 + smooth_noise(W, 4, rng) * 0.15
        env = np.clip(smooth_noise(W, 300, rng) * 1.6 - 0.2, 0, 1)
        inten = (0.25 + 0.75 * rays ** 1.6) * env * strength
        d = yc[None, :] - ys            # > 0 above the lower edge
        up = np.exp(-np.clip(d, 0, None) / (H * height)) * (1 - np.exp(-np.clip(d, 0, None) / 4))
        down = np.exp(-(np.clip(-d, 0, None) / 5) ** 2)
        f = np.where(d >= 0, up, down) * inten[None, :]
        mix = np.clip(d / (H * 0.24), 0, 1)[..., None]
        color = hexc(low_c) * (1 - mix) + hexc(high_c) * mix
        light += color * f[..., None]
    light_img = Image.fromarray(np.clip(light, 0, 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(2.2))
    img += np.asarray(light_img).astype(np.float32) * 1.15

    def ridge(base_y, amp, scale, seed):
        r = np.random.default_rng(seed)
        n = smooth_noise(W, scale, r) * 0.6 + smooth_noise(W, scale / 4, r) * 0.3 + smooth_noise(W, scale / 16, r) * 0.1
        return (H * base_y - (1 - np.abs(n * 2 - 1)) * H * amp).astype(int)
    lake = int(H * 0.86)
    for base_y, amp, seed, color, rim in ((0.80, 0.22, 4, "#0c1b2b", "#2f7a72"), (0.86, 0.12, 9, "#040a12", "#14373a")):
        top_y = ridge(base_y, amp, 260, seed)
        for x in range(W):
            if top_y[x] < lake:
                img[top_y[x]:lake, x] = hexc(color)
                img[top_y[x]:top_y[x] + 2, x] = hexc(rim)
    # Lake: blurred, darker reflection with small ripples.
    for y in range(lake, H):
        src = 2 * lake - y - 1
        shift = int(round(2.5 * math.sin(y * 0.9)))
        img[y] = np.roll(img[src], shift, axis=0) * (0.42 - 0.18 * (y - lake) / (H - lake))
    out = Image.fromarray(np.clip(img, 0, 255).astype(np.uint8))
    path.parent.mkdir(parents=True, exist_ok=True)
    out.save(path, "WEBP", quality=82, method=6)
    print(f"{path.relative_to(ROOT)}: {W}x{H}, {path.stat().st_size} bytes")


# ---- Pop: comic halftone ---------------------------------------------------------------------

def pop(path: Path):
    W, H, S = 960, 540, 3
    img = Image.new("RGB", (W * S, H * S), "#fff3d6")
    d = ImageDraw.Draw(img)
    step = 18
    for row in range(-1, H // step * 2 + 4):
        y = row * step * 0.866
        for col in range(-1, W // step + 3):
            x = col * step + (step / 2 if row % 2 else 0)
            g1 = max(0.0, 1 - math.hypot(x - W, y) / (W * 0.62))        # pink, top-right
            g2 = max(0.0, 1 - math.hypot(x, y - H) / (W * 0.55))        # cyan, bottom-left
            for g, c in ((g1, "#ff6b9a"), (g2, "#4cc9f0")):
                r = 7.2 * g ** 0.8
                if r > 0.8:
                    d.ellipse([(x - r) * S, (y - r) * S, (x + r) * S, (y + r) * S], fill=c)
    # Comic burst behind the clock.
    cx, cy, ro, ri, n = 100, 54, 70, 52, 14
    pts = []
    for i in range(n * 2):
        a = math.pi * i / n - math.pi / 2
        r = ro if i % 2 == 0 else ri
        r *= 1 + 0.06 * math.sin(i * 2.3)
        pts.append(((cx + r * math.cos(a)) * S, (cy + r * math.sin(a) * 0.76) * S))
    d.polygon(pts, fill="#ffd23f", outline="#111111", width=4 * S)
    img = img.resize((W, H), Image.LANCZOS)
    save_png(img, path, colors=40)


# ---- Arcade: cabinet with marquee, screen bezel, control deck and wheel pointer ---------------

def arcade(path: Path):
    W, H, S = 960, 540, 3
    rng = np.random.default_rng(5)
    ys, xs = np.mgrid[0:H, 0:W].astype(np.float32)
    base = hexc("#0d0524") * (1 - ys / H)[..., None] + hexc("#05020c") * (ys / H)[..., None]
    for _ in range(260):
        x, y = int(rng.integers(0, W)), int(rng.integers(0, H))
        base[y, x] += rng.random() ** 2 * 160
    # Darker panel behind the wheel (right column).
    panel = np.clip((xs - 560) / 40, 0, 1)[..., None]
    base = base * (1 - 0.45 * panel)
    img = Image.fromarray(np.clip(base, 0, 255).astype(np.uint8)).resize((W * S, H * S), Image.NEAREST)
    glow = Image.new("RGB", (W * S, H * S), "black")
    d = ImageDraw.Draw(img)
    g = ImageDraw.Draw(glow)

    def box(x0, y0, x1, y1):
        return [x0 * S, y0 * S, x1 * S, y1 * S]

    # Marquee behind the title, with chasing bulbs.
    d.rounded_rectangle(box(62, 12, 542, 66), radius=10 * S, fill="#2a0838", outline="#ff6ad5", width=2 * S)
    g.rounded_rectangle(box(62, 12, 542, 66), radius=10 * S, outline="#ff2bd6", width=6 * S)
    colors = ["#ffe066", "#ff9f43", "#ff6ad5"]
    for i, x in enumerate(range(74, 536, 15)):
        for y in (18, 60):
            c = colors[(i + (y > 30)) % 3]
            g.ellipse(box(x - 5, y - 5, x + 5, y + 5), fill=c)
            d.ellipse(box(x - 2.4, y - 2.4, x + 2.4, y + 2.4), fill=c)
    # Screen bezel (the hero art sits inside it).
    d.rounded_rectangle(box(38, 62, 566, 358), radius=14 * S, fill="#120c26", outline="#2c2150", width=3 * S)
    d.rounded_rectangle(box(46, 66, 558, 354), radius=8 * S, fill="#05030b")
    # Side stripes of the cabinet.
    for x, c in ((10, "#ff2bd6"), (18, "#22d3ee"), (26, "#ffe066")):
        g.rectangle(box(x - 2, 70, x + 2, 470), fill=c)
        d.rectangle(box(x - 1, 70, x + 1, 470), fill=c)
    # Control deck: joystick and buttons.
    d.polygon([(30 * S, 540 * S), (70 * S, 478 * S), (534 * S, 478 * S), (574 * S, 540 * S)], fill="#1b1036", outline="#3b2a66")
    d.line([(70 * S, 478 * S), (534 * S, 478 * S)], fill="#7fdbff", width=2 * S)
    d.rectangle(box(128, 498, 136, 524), fill="#9aa0b8")
    d.ellipse(box(118, 486, 146, 512), fill="#ff3b5c", outline="#7a0f25", width=2 * S)
    d.ellipse(box(124, 490, 132, 497), fill="#ffb3c0")
    for i, (x, y) in enumerate(((380, 500), (412, 494), (444, 490), (380, 524), (412, 518), (444, 514))):
        c = ["#ffe066", "#22d3ee", "#ff6ad5", "#7CFF6B", "#ff9f43", "#ffffff"][i]
        d.ellipse(box(x - 11, y - 8, x + 11, y + 8), fill="#0b0716")
        d.ellipse(box(x - 9, y - 9, x + 9, y + 5), fill=c, outline="#0b0716", width=S)
    # Pointer at the middle slot of the wheel.
    cy = 270
    tri = [(598 * S, (cy - 12) * S), (616 * S, cy * S), (598 * S, (cy + 12) * S)]
    g.polygon(tri, fill="#ffe066")
    d.polygon(tri, fill="#ffe066")
    glow = glow.filter(ImageFilter.GaussianBlur(5 * S))
    img = Image.fromarray(np.clip(np.asarray(img).astype(np.int32) + np.asarray(glow).astype(np.int32) * 0.8, 0, 255).astype(np.uint8))
    img = img.resize((W, H), Image.LANCZOS)
    # Faint scanlines.
    a = np.asarray(img).astype(np.float32)
    a[1::2] *= 0.86
    save_png(Image.fromarray(a.astype(np.uint8)), path, colors=64)


if __name__ == "__main__":
    pixel_landscape(TEMPLATES / "pixel" / "bg.png")
    crt(TEMPLATES / "terminal" / "bg.png")
    aurora(TEMPLATES / "aurora" / "bg.webp")
    pop(TEMPLATES / "pop" / "bg.png")
    arcade(TEMPLATES / "arcade" / "bg.png")
