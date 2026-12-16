"""Generates the images of the example community template (examples/templates/neon).

Pure Python (no Pillow needed). Run:  python tools/make_example_assets.py
"""
import math
import struct
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "examples" / "templates" / "neon"


def write_png(path: Path, w: int, h: int, pixel) -> None:
    rows = bytearray()
    for y in range(h):
        rows.append(0)  # filter: none
        for x in range(w):
            r, g, b = pixel(x, y)
            rows += bytes((max(0, min(255, int(r))), max(0, min(255, int(g))), max(0, min(255, int(b)))))

    def chunk(tag: bytes, data: bytes) -> bytes:
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    png = b"\x89PNG\r\n\x1a\n"
    png += chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(bytes(rows), 9))
    png += chunk(b"IEND", b"")
    path.write_bytes(png)


def neon_background(w: int, h: int):
    def blob(x, y, cx, cy, r):
        d = math.hypot(x - cx, y - cy) / r
        return max(0.0, 1.0 - d) ** 2

    def pixel(x, y):
        fx, fy = x / w, y / h
        # deep violet vertical gradient
        r = 10 + 22 * fy
        g = 0 + 4 * fy
        b = 26 + 30 * fy
        m = blob(fx, fy * 0.5625, 0.12, 0.52, 0.55)   # magenta, bottom-left
        c = blob(fx, fy * 0.5625, 0.92, 0.05, 0.45)   # cyan, top-right
        r += 255 * 0.55 * m + 34 * 0.5 * c
        g += 43 * 0.55 * m + 211 * 0.5 * c
        b += 214 * 0.55 * m + 238 * 0.5 * c
        # synthwave grid on the lower third
        if fy > 0.66:
            depth = (fy - 0.66) / 0.34
            line_y = (depth * 12) % 1.0 < 0.06 + 0.04 * depth
            vx = (fx - 0.5) / max(0.05, depth)
            line_x = (vx * 8) % 1.0 < 0.05
            if line_y or line_x:
                k = 0.18 + 0.35 * depth
                r += 255 * k
                g += 43 * k
                b += 214 * k
        return r, g, b

    return pixel


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    write_png(OUT / "bg.png", 960, 540, neon_background(960, 540))

    bg = neon_background(480, 270)
    tiles = []
    # dock row + two grid rows, like the template layout (480x270 = half of the 960x540 canvas)
    for i in range(5):
        tiles.append((24 + i * 85, 92, 75, 42, i))
    for row in range(2):
        for i in range(5):
            tiles.append((24 + i * 85, 168 + row * 50, 75, 42, i + row + 2))
    palette = [(255, 43, 214), (34, 211, 238), (167, 139, 250), (250, 204, 21), (52, 211, 153), (248, 113, 113)]

    def preview(x, y):
        r, g, b = bg(x, y)
        if 24 <= x < 90 and 26 <= y < 44:      # clock
            return 245, 243, 255
        for tx, ty, tw, th, ci in tiles:
            if tx <= x < tx + tw and ty <= y < ty + th:
                cr, cg, cb = palette[ci % len(palette)]
                return r * 0.3 + cr * 0.7, g * 0.3 + cg * 0.7, b * 0.3 + cb * 0.7
        return r, g, b

    write_png(OUT / "preview.png", 480, 270, preview)
    print("Wrote", OUT / "bg.png", "and", OUT / "preview.png")


if __name__ == "__main__":
    main()
