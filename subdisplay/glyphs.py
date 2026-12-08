"""Our own pixel status glyphs for the outer screen, in the style of the launcher's status bar
(app/.../status/StatusStrip.kt): small grids drawn at 2 device px per pixel, a 2 px battery
outline whose fill follows the level, and four rising signal bars that dim above the level.

They replace the OEM's vector drawables (battery, SIM bars, sound mode, airplane, recorder,
charging, emergency message) in both builds, so no OEM art is shipped. Drawn here, so they are
GPL like the rest of the code.

Grids: '#' ink, 'c' the charging colour, 'l' the low-battery colour, 'r' accent (warnings),
's' bevel (dim signal bars), '.' transparent. Each glyph is centred on a canvas the size of the
view that shows it (layout.py: strip slots 22 px, battery slot battery_w × 22, mode rows 24 px),
so Android never rescales it.
"""
from PIL import Image

STRIP, MODE = (22, 22), (24, 24)

# The launcher's own grid (StatusStrip.kt), drawn at 2x.
PLANE = [
    "...#...",
    "...#...",
    "..###..",
    "#######",
    "...#...",
    "..###..",
]

# Same style, for icons the launcher doesn't have.
MUTE = [
    "...#....",
    "..##....",
    "####r.r.",
    "####.r..",
    "####r.r.",
    "..##....",
    "...#....",
]
VIBRATE = [
    "..#####..",
    "#.#...#.#",
    "..#...#..",
    "#.#...#.#",
    "..#...#..",
    "#.#.#.#.#",
    "..#####..",
]
RECORD = [
    "..rrr..",
    ".rrrrr.",
    "rrrrrrr",
    "rrrrrrr",
    "rrrrrrr",
    ".rrrrr.",
    "..rrr..",
]
PAUSE = [
    "##.##",
    "##.##",
    "##.##",
    "##.##",
    "##.##",
    "##.##",
    "##.##",
]
SMALL_BOLT = [
    "..##",
    ".##.",
    "####",
    ".##.",
    "##..",
]
BOLT = [
    "...###",
    "..###.",
    ".###..",
    "######",
    "..###.",
    ".###..",
    "###...",
    "##....",
]
ENVELOPE = [
    "#########.r",
    "##.....##.r",
    "#.#...#.#.r",
    "#..#.#..#.r",
    "#...#...#.r",
    "#.......#..",
    "#########.r",
]


def battery(pct, charging=False):
    """The launcher's Battery(): 24×14 body with a 2 px outline, 2×6 nub, fill 8 px tall from x=3,
    18 px wide at 100%; charging = charge colour, 15% and under = low colour, else ink. 1 px cells."""
    w, h = 26, 14
    g = [["."] * w for _ in range(h)]
    for x in range(24):
        for y in (0, 1, 12, 13):
            g[y][x] = "#"
    for y in range(14):
        for x in (0, 1, 22, 23):
            g[y][x] = "#"
    for y in range(4, 10):
        for x in (24, 25):
            g[y][x] = "#"
    fw = int(18 * max(0, min(100, pct)) / 100)
    if pct > 0:
        fw = max(fw, 2)
    fill = "c" if charging else ("l" if pct <= 15 else "#")
    for y in range(3, 11):
        for x in range(3, 3 + fw):
            g[y][x] = fill
    return ["".join(r) for r in g]


def sim(level, present=True):
    """The launcher's CellBars(): 16×14, bars 3 px wide every 4 px, 4/7/10/13 px tall; lit up to
    `level`, dim above. No SIM: all dim, with a small x in the top-left corner. 1 px cells."""
    g = [["."] * 16 for _ in range(14)]
    for i in range(4):
        bh = int(4 + i * 3.33)
        c = "#" if present and level > i else "s"
        for y in range(14 - bh, 14):
            for x in range(i * 4, i * 4 + 3):
                g[y][x] = c
    if not present:
        for k in range(3):
            for (px, py) in ((k * 2, k * 2), ((2 - k) * 2, k * 2)):
                for dx in range(2):
                    for dy in range(2):
                        g[py + dy][px + dx] = "#"
    return ["".join(r) for r in g]


def glyphs(battery_w):
    """name -> (grid, canvas (w, h) or None for the grid's own size, scale)."""
    bat = (battery_w, 22)
    g = {}
    for n in (0, 20, 30, 40, 50, 60, 70, 80, 90, 100):
        g[f"battery_{n}"] = (battery(n), bat, 1)
    g["ic_low_battery"] = (battery(10), bat, 1)
    for n in range(0, 101, 10):
        g[f"charge_battery_{n}"] = (battery(n, charging=True), bat, 1)
    for n in range(5):
        g[f"ic_sim_level{n}"] = (sim(n), STRIP, 1)
    g["ic_no_sim"] = (sim(0, present=False), STRIP, 1)
    g["ic_airplane_on"] = (PLANE, STRIP, 2)
    g["ic_mute"] = (MUTE, STRIP, 2)
    g["ic_vibrate"] = (VIBRATE, STRIP, 2)
    g["ic_record"] = (RECORD, STRIP, 2)
    g["ic_record_pause"] = (PAUSE, STRIP, 2)
    g["ic_small_charge"] = ([r.replace("#", "c") for r in SMALL_BOLT], None, 2)
    g["ic_charging"] = ([r.replace("#", "c") for r in BOLT], MODE, 3)
    g["ic_emergency_msg"] = (ENVELOPE, MODE, 2)
    return g


def render(grid, canvas, scale, t, dst):
    hexc = lambda c: tuple(int(c[i:i + 2], 16) for i in (1, 3, 5)) + (255,)
    colors = {"#": hexc(t["ink"]), "c": hexc(t["charge"]), "l": hexc(t["low"]),
              "r": hexc(t["accent"]), "s": hexc(t["bevel"])}
    gw, gh = max(len(r) for r in grid), len(grid)
    size = (gw * scale, gh * scale) if canvas is None else canvas
    im = Image.new("RGBA", size, (0, 0, 0, 0))
    ox = (size[0] - gw * scale) // 2
    oy = (size[1] - gh * scale) // 2
    for y, row in enumerate(grid):
        for x, c in enumerate(row):
            if c in colors:
                for dx in range(scale):
                    for dy in range(scale):
                        im.putpixel((ox + x * scale + dx, oy + y * scale + dy), colors[c])
    im.save(dst)


def write_all(t, drawable_dir, battery_w):
    for name, (grid, canvas, scale) in glyphs(battery_w).items():
        render(grid, canvas, scale, t, f"{drawable_dir}/{name}.png")
