"""Builds "Pixelada", the original pixel font used by the Pixel and Terminal templates.

    python tools/make_pixel_font.py

Every glyph is drawn below on a 5x7 grid (caps and digits), with lowercase descenders and room
for accents above. Writes two .ttf files: a proportional one and a monospaced one.
Needs fontTools (pip install fonttools).
"""
from pathlib import Path

from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen

ROOT = Path(__file__).resolve().parent.parent
TEMPLATES = ROOT / "app" / "src" / "main" / "assets" / "templates"
OUTPUTS = {
    TEMPLATES / "pixel" / "fonts" / "pixelada.ttf": False,
    TEMPLATES / "arcade" / "fonts" / "pixelada.ttf": False,
    TEMPLATES / "terminal" / "fonts" / "pixelada-mono.ttf": True,
}

PX = 100            # font units per pixel; 1 em = 10 pixels
ASCENT = 10 * PX    # room for accents on capitals
DESCENT = 2 * PX
MONO_CELL = 6       # advance of the monospaced font, in pixels

# char -> (y of the top row, rows). y = 0 is the row sitting on the baseline.
G = {}


def caps(chars: str, *glyphs):
    for ch, rows in zip(chars, glyphs):
        G[ch] = (6, rows)


def put(ch, top, rows):
    G[ch] = (top, rows)


caps("ABCDEFGHIJKLM",
     [".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"],
     ["####.", "#...#", "#...#", "####.", "#...#", "#...#", "####."],
     [".###.", "#...#", "#....", "#....", "#....", "#...#", ".###."],
     ["####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####."],
     ["#####", "#....", "#....", "####.", "#....", "#....", "#####"],
     ["#####", "#....", "#....", "####.", "#....", "#....", "#...."],
     [".###.", "#...#", "#....", "#.###", "#...#", "#...#", ".###."],
     ["#...#", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"],
     ["###", ".#.", ".#.", ".#.", ".#.", ".#.", "###"],
     ["....#", "....#", "....#", "....#", "#...#", "#...#", ".###."],
     ["#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#"],
     ["#....", "#....", "#....", "#....", "#....", "#....", "#####"],
     ["#...#", "##.##", "#.#.#", "#.#.#", "#...#", "#...#", "#...#"])
caps("NOPQRSTUVWXYZ",
     ["#...#", "#...#", "##..#", "#.#.#", "#..##", "#...#", "#...#"],
     [".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."],
     ["####.", "#...#", "#...#", "####.", "#....", "#....", "#...."],
     [".###.", "#...#", "#...#", "#...#", "#.#.#", "#..#.", ".##.#"],
     ["####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"],
     [".####", "#....", "#....", ".###.", "....#", "....#", "####."],
     ["#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."],
     ["#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."],
     ["#...#", "#...#", "#...#", "#...#", "#...#", ".#.#.", "..#.."],
     ["#...#", "#...#", "#...#", "#.#.#", "#.#.#", "#.#.#", ".#.#."],
     ["#...#", "#...#", ".#.#.", "..#..", ".#.#.", "#...#", "#...#"],
     ["#...#", "#...#", ".#.#.", "..#..", "..#..", "..#..", "..#.."],
     ["#####", "....#", "...#.", "..#..", ".#...", "#....", "#####"])
caps("0123456789",
     [".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###."],
     ["..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."],
     [".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####"],
     ["####.", "....#", "....#", ".###.", "....#", "....#", "####."],
     ["...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."],
     ["#####", "#....", "####.", "....#", "....#", "#...#", ".###."],
     [".###.", "#....", "#....", "####.", "#...#", "#...#", ".###."],
     ["#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."],
     [".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."],
     [".###.", "#...#", "#...#", ".####", "....#", "....#", ".###."])

# Lowercase: x-height 5 (rows 4..0), ascenders up to row 6, descenders down to row -2.
put("a", 4, [".###.", "....#", ".####", "#...#", ".####"])
put("b", 6, ["#....", "#....", "####.", "#...#", "#...#", "#...#", "####."])
put("c", 4, [".###.", "#....", "#....", "#....", ".###."])
put("d", 6, ["....#", "....#", ".####", "#...#", "#...#", "#...#", ".####"])
put("e", 4, [".###.", "#...#", "#####", "#....", ".###."])
put("f", 6, ["..##", ".#..", "####", ".#..", ".#..", ".#..", ".#.."])
put("g", 4, [".####", "#...#", "#...#", "#...#", ".####", "....#", ".###."])
put("h", 6, ["#....", "#....", "####.", "#...#", "#...#", "#...#", "#...#"])
put("i", 6, ["#", ".", "#", "#", "#", "#", "#"])
put("j", 6, ["..#", "...", "..#", "..#", "..#", "..#", "..#", "..#", "##."])
put("k", 6, ["#...", "#...", "#..#", "#.#.", "##..", "#.#.", "#..#"])
put("l", 6, ["#.", "#.", "#.", "#.", "#.", "#.", ".#"])
put("m", 4, ["##.#.", "#.#.#", "#.#.#", "#.#.#", "#.#.#"])
put("n", 4, ["####.", "#...#", "#...#", "#...#", "#...#"])
put("o", 4, [".###.", "#...#", "#...#", "#...#", ".###."])
put("p", 4, ["####.", "#...#", "#...#", "#...#", "####.", "#....", "#...."])
put("q", 4, [".####", "#...#", "#...#", "#...#", ".####", "....#", "....#"])
put("r", 4, ["#.##", "##..", "#...", "#...", "#..."])
put("s", 4, [".####", "#....", ".###.", "....#", "####."])
put("t", 6, [".#..", ".#..", "####", ".#..", ".#..", ".#..", "..##"])
put("u", 4, ["#...#", "#...#", "#...#", "#...#", ".####"])
put("v", 4, ["#...#", "#...#", "#...#", ".#.#.", "..#.."])
put("w", 4, ["#...#", "#.#.#", "#.#.#", "#.#.#", ".#.#."])
put("x", 4, ["#...#", ".#.#.", "..#..", ".#.#.", "#...#"])
put("y", 4, ["#...#", "#...#", "#...#", "#...#", ".####", "....#", ".###."])
put("z", 4, ["#####", "...#.", "..#..", ".#...", "#####"])

# Punctuation and symbols.
put(" ", 0, [])
put(" ", 0, [])
put("!", 6, ["#", "#", "#", "#", "#", ".", "#"])
put('"', 6, ["#.#", "#.#"])
put("#", 6, [".#.#.", ".#.#.", "#####", ".#.#.", "#####", ".#.#.", ".#.#."])
put("$", 6, ["..#..", ".####", "#.#..", ".###.", "..#.#", "####.", "..#.."])
put("%", 6, ["##..#", "##..#", "...#.", "..#..", ".#...", "#..##", "#..##"])
put("&", 6, [".##..", "#..#.", "#.#..", ".#...", "#.#.#", "#..#.", ".##.#"])
put("'", 6, ["#", "#"])
put("(", 6, ["..#", ".#.", "#..", "#..", "#..", ".#.", "..#"])
put(")", 6, ["#..", ".#.", "..#", "..#", "..#", ".#.", "#.."])
put("*", 5, ["..#..", "#.#.#", ".###.", "#.#.#", "..#.."])
put("+", 4, ["..#..", "..#..", "#####", "..#..", "..#.."])
put(",", 0, [".#", "#."])
put("-", 3, ["####"])
put(".", 0, ["#"])
put("/", 6, ["....#", "....#", "...#.", "..#..", ".#...", "#....", "#...."])
put(":", 4, ["#", ".", ".", "#"])
put(";", 4, [".#", "..", "..", ".#", ".#", "#."])
put("<", 6, ["...#", "..#.", ".#..", "#...", ".#..", "..#.", "...#"])
put("=", 4, ["#####", ".....", "#####"])
put(">", 6, ["#...", ".#..", "..#.", "...#", "..#.", ".#..", "#..."])
put("?", 6, [".###.", "#...#", "....#", "...#.", "..#..", ".....", "..#.."])
put("@", 6, [".###.", "#...#", "#.###", "#.#.#", "#.###", "#....", ".###."])
put("[", 6, ["###", "#..", "#..", "#..", "#..", "#..", "###"])
put("\\", 6, ["#....", "#....", ".#...", "..#..", "...#.", "....#", "....#"])
put("]", 6, ["###", "..#", "..#", "..#", "..#", "..#", "###"])
put("^", 6, [".#.", "#.#"])
put("_", -1, ["#####"])
put("`", 6, ["#.", ".#"])
put("{", 6, [".##", ".#.", ".#.", "#..", ".#.", ".#.", ".##"])
put("|", 6, ["#", "#", "#", "#", "#", "#", "#", "#", "#"])
put("}", 6, ["##.", ".#.", ".#.", "..#", ".#.", ".#.", "##."])
put("~", 4, [".#..#", "#.##."])
put("¡", 4, ["#", ".", "#", "#", "#", "#", "#"])
put("¿", 4, ["..#..", ".....", "..#..", ".#...", "#....", "#...#", ".###."])
put("«", 4, ["..#.#", ".#.#.", "#.#..", ".#.#.", "..#.#"])
put("»", 4, ["#.#..", ".#.#.", "..#.#", ".#.#.", "#.#.."])
put("°", 6, [".#.", "#.#", ".#."])
put("º", 6, [".#.", "#.#", ".#.", "...", "###"])
put("ª", 6, [".##", "#.#", ".##", "...", "###"])
put("·", 3, ["#"])
put("•", 4, [".#.", "###", ".#."])
put("…", 0, ["#.#.#"])
put("–", 3, ["#####"])
put("—", 3, ["#####"])
put("‘", 6, [".#", "#.", "##"])
put("’", 6, ["##", ".#", "#."])
put("“", 6, [".#..#", "#..#.", "##.##"])
put("”", 6, ["##.##", ".#..#", "#..#."])
put("€", 6, ["..###", ".#...", "####.", ".#...", "####.", ".#...", "..###"])
put("★", 6, ["...#...", "...#...", "#######", ".#####.", "..###..", ".##.##.", ".#...#."])
put("☆", 6, ["...#...", "..#.#..", "##...##", "#.....#", ".#...#.", "#..#..#", "##.#.##"])
put("♥", 5, [".##.##.", "#######", "#######", ".#####.", "..###..", "...#..."])
put("▶", 6, ["#...", "##..", "###.", "####", "###.", "##..", "#..."])
put("◀", 6, ["...#", "..##", ".###", "####", ".###", "..##", "...#"])
put("▲", 4, ["..#..", ".###.", "#####"])
put("▼", 4, ["#####", ".###.", "..#.."])
put("█", 7, ["#####"] * 10)
put("▌", 7, ["###"] * 10)
put("▒", 7, ["#.#.#", ".#.#.", "#.#.#", ".#.#.", "#.#.#", ".#.#.", "#.#.#", ".#.#.", "#.#.#", ".#.#."])
put("❯", 5, ["#...", ".#..", "..#.", "..#.", ".#..", "#..."])

# Accents, composed on top of the base letters.
ACCENTS = {
    "acute": ["..#", ".#."],
    "grave": ["#..", ".#."],
    "circ": [".#.", "#.#"],
    "diaer": ["#.#"],
    "tilde": [".#.#", "#.#."],
}
put("dotless_i", 4, ["#", "#", "#", "#", "#"])
COMPOSED = {
    "á": ("a", "acute"), "é": ("e", "acute"), "í": ("dotless_i", "acute"), "ó": ("o", "acute"), "ú": ("u", "acute"),
    "à": ("a", "grave"), "è": ("e", "grave"), "ì": ("dotless_i", "grave"), "ò": ("o", "grave"), "ù": ("u", "grave"),
    "â": ("a", "circ"), "ê": ("e", "circ"), "î": ("dotless_i", "circ"), "ô": ("o", "circ"), "û": ("u", "circ"),
    "ä": ("a", "diaer"), "ë": ("e", "diaer"), "ï": ("dotless_i", "diaer"), "ö": ("o", "diaer"), "ü": ("u", "diaer"),
    "ã": ("a", "tilde"), "õ": ("o", "tilde"), "ñ": ("n", "tilde"),
    "Á": ("A", "acute"), "É": ("E", "acute"), "Í": ("I", "acute"), "Ó": ("O", "acute"), "Ú": ("U", "acute"),
    "À": ("A", "grave"), "È": ("E", "grave"), "Ì": ("I", "grave"), "Ò": ("O", "grave"), "Ù": ("U", "grave"),
    "Â": ("A", "circ"), "Ê": ("E", "circ"), "Î": ("I", "circ"), "Ô": ("O", "circ"), "Û": ("U", "circ"),
    "Ä": ("A", "diaer"), "Ë": ("E", "diaer"), "Ï": ("I", "diaer"), "Ö": ("O", "diaer"), "Ü": ("U", "diaer"),
    "Ã": ("A", "tilde"), "Õ": ("O", "tilde"), "Ñ": ("N", "tilde"),
}


def pixels(top, rows):
    """-> (set of (x, y), width)"""
    width = max((len(r) for r in rows), default=0)
    pts = {(x, top - i) for i, r in enumerate(rows) for x, c in enumerate(r) if c == "#"}
    return pts, width


def compose(base, accent):
    bpts, bw = pixels(*G[base])
    arows = ACCENTS[accent]
    aw = max(len(r) for r in arows)
    upper = base.isupper()
    # Two-row accents sit at rows 7-6 on lowercase and 9-8 on capitals; one-row ones on the lower row.
    atop = (9 if upper else 7) - (1 if len(arows) == 1 else 0)
    width = max(bw, aw)
    bx = (width - bw) // 2
    ax = (width - aw) // 2
    pts = {(x + bx, y) for x, y in bpts}
    pts |= {(x + ax, atop - i) for i, r in enumerate(arows) for x, c in enumerate(r) if c == "#"}
    return pts, width


def cedilla(base):
    pts, w = pixels(*G[base])
    ox = (w - 3) // 2
    return pts | {(ox + 1, -1), (ox, -2), (ox + 1, -2)}, w


def all_glyphs():
    out = {}
    for ch, (top, rows) in G.items():
        if len(ch) == 1:
            out[ch] = pixels(top, rows)
    for ch, (base, acc) in COMPOSED.items():
        out[ch] = compose(base, acc)
    out["ç"] = cedilla("c")
    out["Ç"] = cedilla("C")
    out[" "] = (set(), 2)   # narrow no-break space (used in some time formats)
    out[" "] = (set(), 2)   # thin space
    return out


def rects(pts):
    """Merges pixels into rectangles (row runs, then identical runs on consecutive rows)."""
    if not pts:
        return []
    ys = sorted({y for _, y in pts}, reverse=True)
    active = {}  # (x0, x1) -> top y
    done = []
    prev_y = None
    for y in ys + [None]:
        runs = set()
        if y is not None:
            xs = sorted(x for x, yy in pts if yy == y)
            start = xs[0]
            for a, b in zip(xs, xs[1:] + [None]):
                if b != a + 1:
                    runs.add((start, a + 1))
                    start = b
        contiguous = y is not None and prev_y is not None and prev_y - y == 1
        for key in list(active):
            if not (contiguous and key in runs):
                done.append((key[0], prev_y, key[1], active.pop(key)))
        for key in runs:
            active.setdefault(key, y)
        prev_y = y
    # (x0, bottom row, x1, top row)
    return done


def glyph(pts, ox):
    pen = TTGlyphPen(None)
    for x0, y_bottom, x1, y_top in rects(pts):
        l, r = (x0 + ox) * PX, (x1 + ox) * PX
        b, t = y_bottom * PX, (y_top + 1) * PX
        pen.moveTo((l, b))
        pen.lineTo((l, t))
        pen.lineTo((r, t))
        pen.lineTo((r, b))
        pen.closePath()
    return pen.glyph()


def build(path: Path, mono: bool):
    glyphs_px = all_glyphs()
    order = [".notdef"]
    cmap, glyphs, metrics = {}, {}, {}
    pen = TTGlyphPen(None)
    for (l, b, r, t) in ((0, 0, 400, 700), (100, 100, 300, 600)):
        pen.moveTo((l, b)); pen.lineTo((l, t)); pen.lineTo((r, t)); pen.lineTo((r, b)); pen.closePath()
    glyphs[".notdef"] = pen.glyph()
    metrics[".notdef"] = (500, 0)
    for ch, (pts, width) in sorted(glyphs_px.items()):
        name = "uni%04X" % ord(ch)
        order.append(name)
        cmap[ord(ch)] = name
        if mono:
            ox = max(0, (MONO_CELL - 1 - width) // 2)
            adv = max(MONO_CELL, width + 1) if pts or ch == " " else MONO_CELL
        else:
            ox = 0
            adv = (width + 1) if pts else (3 if ch in (" ", " ") else width)
        glyphs[name] = glyph(pts, ox)
        xmin = (min(x for x, _ in pts) + ox) * PX if pts else 0
        metrics[name] = (adv * PX, xmin)
    family = "Pixelada Mono" if mono else "Pixelada"
    fb = FontBuilder(10 * PX, isTTF=True)
    fb.setupGlyphOrder(order)
    fb.setupCharacterMap(cmap)
    fb.setupGlyf(glyphs)
    fb.setupHorizontalMetrics(metrics)
    fb.setupHorizontalHeader(ascent=ASCENT, descent=-DESCENT)
    fb.setupNameTable({
        "familyName": family,
        "styleName": "Regular",
        "uniqueFontIdentifier": f"MappScreen:{family}:1.0",
        "fullName": family,
        "psName": family.replace(" ", "") + "-Regular",
        "version": "Version 1.000",
        "copyright": "Original pixel font made for TV Launcher (MappScreen)",
    })
    fb.setupOS2(
        sTypoAscender=ASCENT, sTypoDescender=-DESCENT, sTypoLineGap=0,
        usWinAscent=ASCENT, usWinDescent=DESCENT, sxHeight=5 * PX, sCapHeight=7 * PX,
        achVendID="MAPP", fsType=0,
    )
    fb.setupPost(isFixedPitch=1 if mono else 0)
    path.parent.mkdir(parents=True, exist_ok=True)
    fb.save(str(path))
    print(f"{path.relative_to(ROOT)}: {len(order) - 1} glyphs, {path.stat().st_size} bytes")


if __name__ == "__main__":
    for out, mono in OUTPUTS.items():
        build(out, mono)
