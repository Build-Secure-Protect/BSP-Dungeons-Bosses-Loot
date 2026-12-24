#!/usr/bin/env python3
"""Writes the trap blocks' textures (PNG). Edit this script, never the output.

The colours follow the picked looks on tools/preview/trap_blocks_concepts.html:
  - Crumbling Tiles C, the thin crust (D109): a slate crust (four crack stages on its top), its plate edges, the stone
    ledge it rests on;
  - Flame Vents A, the iron grate (D113): stone with a soot ring round the well, the sooty well, the coals, the iron
    grate, and the ember glow the block-entity renderer lays over the coals before and during a burst;
  - Recall Rune A, the glyph circle (D107): the dark flagstone's sides and top with its border and bronze studs, the
    sunken disc, the eight violet glyphs (and their glow), the bronze ring, the inner ring's light and the gem; its
    Memory Stone, the rough standing stone: rough stone, the carved spiral, moss, bronze, the teal crystal and its glow,
    the pebbles;
  - Mirror Shade A, the silvered oval (D111): the dressed stone backing, the carved frame, the gilt rim and rosettes,
    the silver glass, the violet gem, and the dark cloud client/MirrorGlassRenderer turns over the glass; and the shade
    itself (textures/entity, 64 by 64 in the player skin's layout): a dark, smoky body fading toward the feet, and its
    two red eyes, drawn full bright;
  - Sealing Room C, the shard-sealed doors (D112): the doors' polished dark stone, its seams (violet, teal, and white
    for the renderer to tint), the round seal with its gold and glyphs (and their glow); the plate's mosaic; the spout's
    dressed ceiling stone, its well and the tiles that crack open; the lever's socket and its shard, dull and lit; the
    trap sand.

Block textures are 16 by 16 unless said. Every texture is drawn from a fixed seed, so a rerun writes the same bytes.

  python3 tools/gen_trap_textures.py
"""
import math
import random
import struct
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/bsp_dungeons_bosses_loot/textures/block"
ENTITY_OUT = ROOT / "src/main/resources/assets/bsp_dungeons_bosses_loot/textures/entity"
S = 16


def hex_rgb(h):
    n = int(h.lstrip("#"), 16)
    return (n >> 16) & 255, (n >> 8) & 255, n & 255


def clamp(v, lo=0, hi=255):
    return max(lo, min(hi, int(round(v))))


class Tex:
    def __init__(self, name, size=S):
        self.size = size
        self.px = [[(0, 0, 0, 0)] * size for _ in range(size)]
        seed = 7
        for ch in name:
            seed = (seed * 31 + ord(ch)) % 99991
        self.r = random.Random(seed)

    def set(self, x, y, colour, jitter=0, alpha=255):
        if not (0 <= x < self.size and 0 <= y < self.size):
            return
        r, g, b = hex_rgb(colour) if isinstance(colour, str) else colour
        d = (self.r.random() - 0.5) * jitter
        self.px[y][x] = (clamp(r + d), clamp(g + d), clamp(b + d), alpha)

    def fill(self, colour, jitter):
        for y in range(self.size):
            for x in range(self.size):
                self.set(x, y, colour, jitter)

    def darken(self, x, y, k):
        if not (0 <= x < self.size and 0 <= y < self.size):
            return
        r, g, b, a = self.px[y][x]
        self.px[y][x] = (clamp(r * k), clamp(g * k), clamp(b * k), a)

    def png(self):
        raw = b"".join(b"\x00" + b"".join(struct.pack("BBBB", *p) for p in row) for row in self.px)

        def chunk(kind, data):
            return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)

        return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", self.size, self.size, 8, 6, 0, 0, 0))
                + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


# ---- Crumbling Tiles: the thin crust -------------------------------------------------------------------------------
CRUST = "#4a4b52"     # slate, close to the dungeon floor tiles
CRUST_LIGHT = "#5a5b63"
CRACK = "#1d1b18"
EDGE = "#3a3a40"
LEDGE = "#717278"

# hairline cracks added at each stage, as (x, y) steps; stage n shows the first n paths
CRACK_PATHS = [
    [(3, 4), (4, 5), (5, 5), (6, 6), (7, 6), (8, 7)],
    [(11, 2), (11, 3), (10, 4), (10, 5), (9, 6), (9, 7), (8, 8), (8, 9)],
    [(4, 12), (5, 11), (6, 11), (7, 10), (8, 9), (9, 10), (10, 10), (11, 11), (12, 12), (13, 12)],
]


def crust_top(stage):
    t = Tex("crust_top")
    t.fill(CRUST, 18)
    for _ in range(22):  # paler flecks, as worn floor stone
        t.set(t.r.randrange(S), t.r.randrange(S), CRUST_LIGHT, 16)
    for _ in range(10):
        t.set(t.r.randrange(S), t.r.randrange(S), "#3e3f45", 10)
    for path in CRACK_PATHS[:stage]:
        for x, y in path:
            t.set(x, y, CRACK, 8)
            t.darken(x + 1, y, 0.82)
    if stage == 3:  # the last stage: grit dust round the cracks
        for path in CRACK_PATHS:
            for x, y in path[::2]:
                t.set(x, y + 1, "#6b6152", 12)
    return t


def crust_edge():
    t = Tex("crust_edge")
    t.fill(EDGE, 14)
    for x in range(S):  # layered crust: a pale band and a dark one
        for y in (3, 9):
            t.set(x, y, "#4d4c50", 10)
        for y in (6, 13):
            t.set(x, y, "#2c2c31", 8)
    return t


def crust_under():
    t = Tex("crust_under")
    t.fill("#34322f", 16)
    for _ in range(26):  # mineral crust under the plates
        t.set(t.r.randrange(S), t.r.randrange(S), "#5d5246", 14)
    return t


def ledge():
    t = Tex("ledge")
    t.fill(LEDGE, 22)
    for x in range(S):
        t.set(x, 0, "#5a5b60", 8)
        t.set(x, 15, "#56575c", 8)
    for _ in range(12):
        t.set(t.r.randrange(S), t.r.randrange(S), "#64656b", 10)
    return t


# ---- Flame Vents: the iron grate ----------------------------------------------------------------------------------
STONE = "#717278"
SOOT = "#2a2622"
WELL = "#1c1714"
IRON = "#3c3f46"


def vent_top():
    t = Tex("vent_top")
    t.fill(STONE, 22)
    for x in range(S):  # a worn border
        t.set(x, 0, "#5e5f64", 8)
        t.set(0, x, "#5e5f64", 8)
    # soot round the well (the well is the middle 10 by 10: x and y 3 to 12)
    for y in range(S):
        for x in range(S):
            d = max(abs(x - 7.5), abs(y - 7.5))
            if d < 5:
                continue
            k = max(0.0, (6.6 - d) / 1.6)
            if k > 0:
                r, g, b, a = t.px[y][x]
                sr, sg, sb = hex_rgb(SOOT)
                j = (t.r.random() - 0.5) * 0.25
                f = min(1.0, k * 0.85 + j)
                t.px[y][x] = (clamp(r + (sr - r) * f), clamp(g + (sg - g) * f), clamp(b + (sb - b) * f), a)
    return t


def vent_side():
    t = Tex("vent_side")
    t.fill(STONE, 22)
    for x in range(S):
        t.set(x, 0, "#4a4746", 10)  # soot on the top edge
        t.set(x, 15, "#5a5b60", 8)
    for _ in range(12):
        t.set(t.r.randrange(S), t.r.randrange(S), "#64656b", 10)
    return t


def vent_well():
    t = Tex("vent_well")
    t.fill("#2b2622", 14)
    for y in range(S):  # sootier towards the coals (the bottom of the texture is the bottom of the well)
        for x in range(S):
            t.darken(x, y, 1.0 - 0.035 * y)
    for _ in range(8):
        t.set(t.r.randrange(S), t.r.randrange(S), "#4a2a1a", 10)
    return t


def vent_ash():
    t = Tex("vent_ash")
    t.fill(WELL, 10)
    for _ in range(30):
        t.set(t.r.randrange(S), t.r.randrange(S), "#3d3632", 12)
    return t


def vent_coals():
    t = Tex("vent_coals")
    t.fill("#2a1a12", 14)
    for _ in range(40):
        t.set(t.r.randrange(S), t.r.randrange(S), "#ff5a1a", 40)
    for _ in range(14):
        t.set(t.r.randrange(S), t.r.randrange(S), "#ffb347", 30)
    return t


def vent_grate():
    t = Tex("vent_grate")
    t.fill(IRON, 12)
    for x in range(S):
        t.set(x, 0, "#5a5e66", 8)  # a highlight along the bar
        t.set(x, 15, "#2a2c31", 8)
    for _ in range(10):
        t.set(t.r.randrange(S), t.r.randrange(S), "#5a3a26", 14)  # rust
    return t


def vent_embers():
    """Laid over the coals with additive light by the renderer: black adds nothing, so only the bright specks glow."""
    t = Tex("vent_embers")
    t.fill("#000000", 0)
    for _ in range(70):
        t.set(t.r.randrange(S), t.r.randrange(S), "#c83a0a", 50)
    for _ in range(36):
        t.set(t.r.randrange(S), t.r.randrange(S), "#ff7a22", 40)
    for _ in range(14):
        t.set(t.r.randrange(S), t.r.randrange(S), "#ffd27a", 30)
    return t


# ---- Watcher Statue: the owl sentinel -----------------------------------------------------------------------------
OWL_STONE = "#b2ab98"
OWL_DARK = "#8d8778"
OWL_RIM = "#7b7568"
BRONZE = "#a8752f"


def owl_stone():
    t = Tex("owl_stone")
    t.fill(OWL_STONE, 20)
    for _ in range(24):  # weathering: pale and dark flecks
        t.set(t.r.randrange(S), t.r.randrange(S), "#c2bba8", 12)
    for _ in range(14):
        t.set(t.r.randrange(S), t.r.randrange(S), "#99927f", 10)
    return t


def owl_feathers():
    """Chest feathers in rows: scallops four wide, each row set off by two."""
    t = Tex("owl_feathers")
    t.fill("#bab39f", 16)
    for row in range(4):
        y0 = row * 4
        off = 2 * (row % 2)
        for k in range(-1, 5):
            x0 = k * 4 + off
            # the scallop's lower edge: a shallow U, darker, with a pale tip above it
            for dx, dy in ((0, 1), (1, 2), (2, 2), (3, 1)):
                t.set(x0 + dx, y0 + dy + 1, "#8e8775", 8)
            t.set(x0 + 1, y0 + 1, "#cfc8b4", 8)
            t.set(x0 + 2, y0 + 1, "#cfc8b4", 8)
    return t


def owl_wing():
    """Folded wing: long feathers running down, with darker shafts between them and rounded tips at the bottom."""
    t = Tex("owl_wing")
    t.fill("#aaa38f", 16)
    for x in range(0, S, 3):
        for y in range(S):
            t.set(x, y, "#878070", 8)
        t.set(x + 1, 15, "#878070", 6)
    for y in range(0, S, 5):  # the coverts' edges across the wing
        for x in range(S):
            if (x + y) % 3:
                t.darken(x, y, 0.88)
    return t


def owl_band():
    t = Tex("owl_band")
    t.fill(OWL_DARK, 14)
    for x in range(0, S, 2):
        t.set(x, 15, "#6e695c", 8)  # notched feather tips
    for x in range(S):
        t.set(x, 0, "#9d9785", 6)
    return t


def owl_perch():
    """The carved perch: stone with a band of zigzag carving between two grooves."""
    t = Tex("owl_perch")
    t.fill("#9e9786", 18)
    for x in range(S):
        t.set(x, 5, "#6f6a5d", 6)
        t.set(x, 11, "#6f6a5d", 6)
        zig = 7 + (x % 4 if x % 8 < 4 else 3 - x % 4)
        t.set(x, zig, "#77715f", 8)
    for _ in range(12):
        t.set(t.r.randrange(S), t.r.randrange(S), "#b0a996", 10)
    return t


def owl_perch_top():
    t = Tex("owl_perch_top")
    t.fill("#a39c8a", 18)
    for _ in range(16):  # moss in the worn hollows
        t.set(t.r.randrange(S), t.r.randrange(S), "#6f7a4a", 18)
    for _ in range(10):
        t.set(t.r.randrange(S), t.r.randrange(S), "#8a8472", 10)
    return t


def owl_rim():
    t = Tex("owl_rim")
    t.fill(OWL_RIM, 14)
    for x in range(S):
        t.set(x, 0, "#8a8476", 6)
        t.set(x, 15, "#605b50", 6)
    return t


def owl_face():
    """The facial disc: pale stone with fine lines raying out from the middle."""
    t = Tex("owl_face")
    t.fill("#c8c1ad", 12)
    for k in range(12):
        a = k * math.pi / 6
        for r in range(3, 8):
            t.set(int(7.5 + math.cos(a) * r), int(7.5 + math.sin(a) * r), "#a59e8b", 8)
    return t


def owl_bronze():
    t = Tex("owl_bronze")
    t.fill(BRONZE, 22)
    for _ in range(14):
        t.set(t.r.randrange(S), t.r.randrange(S), "#d09a4a", 16)  # polish
    for _ in range(8):
        t.set(t.r.randrange(S), t.r.randrange(S), "#4f8a74", 14)  # verdigris
    return t


def owl_gold():
    t = Tex("owl_gold")
    t.fill("#d4ab2c", 20)
    for _ in range(12):
        t.set(t.r.randrange(S), t.r.randrange(S), "#f5d66a", 14)
    return t


def owl_lens():
    """The lens glass: dark, a bronze tint toward its edge and a gleam at the top left."""
    t = Tex("owl_lens")
    for y in range(S):
        for x in range(S):
            d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
            t.set(x, y, "#3a2614" if d > 6 else "#1a1410", 8)
    for x, y in ((3, 3), (4, 3), (3, 4), (5, 2), (2, 5)):
        t.set(x, y, "#e8d6b0", 10)
    return t


def owl_pupil():
    t = Tex("owl_pupil")
    for y in range(S):
        for x in range(S):
            d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
            t.set(x, y, "#ff5a40" if d < 3 else "#ff3030" if d < 6 else "#b81a1a", 10)
    return t


def owl_glow():
    """Laid over the pupil with additive light while the statue watches: black adds nothing."""
    t = Tex("owl_glow")
    for y in range(S):
        for x in range(S):
            d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
            k = max(0.0, 1.0 - d / 8.0) ** 1.6
            t.set(x, y, (clamp(255 * k), clamp(60 * k * k), clamp(40 * k * k)), 0)
    return t


# ---- Pendulum Blade: the crescent axe -----------------------------------------------------------------------------
PEND_STONE = "#7d7a72"
PEND_BRONZE = "#a8752f"


def pend_stone():
    """The ceiling block's carved stone: dressed blocks with a faint joint."""
    t = Tex("pend_stone")
    t.fill(PEND_STONE, 20)
    for x in range(S):
        t.set(x, 7, "#64615a", 8)
    for y in range(S):
        t.set(3 if y < 7 else 11, y, "#64615a", 8)
    for _ in range(16):
        t.set(t.r.randrange(S), t.r.randrange(S), "#8c897f", 12)
    return t


def pend_cap():
    """The cap's underside, seen from the corridor: a carved border round a darker sunken square."""
    t = Tex("pend_cap")
    t.fill(PEND_STONE, 18)
    for y in range(S):
        for x in range(S):
            d = max(abs(x - 7.5), abs(y - 7.5))
            if d < 5.5:
                t.set(x, y, "#5f5c55", 14)
            elif d < 6.5:
                t.set(x, y, "#4c4a44", 8)  # the carved groove
            elif d >= 7.5:
                t.set(x, y, "#6d6a63", 8)
    for k in range(4):  # chisel marks in the sunken square
        x = t.r.randrange(4, 12)
        y = t.r.randrange(4, 12)
        t.set(x, y, "#514f49", 6)
    return t


def pend_lip():
    t = Tex("pend_lip")
    t.fill("#6a675f", 16)
    for x in range(S):
        t.set(x, 0, "#8a877d", 8)   # a worn upper edge
        t.set(x, 15, "#4f4d47", 8)  # a shadowed lower edge
    for _ in range(10):
        t.set(t.r.randrange(S), t.r.randrange(S), "#57554e", 10)
    return t


def pend_bronze():
    t = Tex("pend_bronze")
    t.fill(PEND_BRONZE, 22)
    for _ in range(16):
        t.set(t.r.randrange(S), t.r.randrange(S), "#d09a4a", 16)  # polish where it turns
    for _ in range(9):
        t.set(t.r.randrange(S), t.r.randrange(S), "#4f8a74", 14)  # verdigris
    return t


def pend_gold():
    t = Tex("pend_gold")
    t.fill("#d4ab2c", 20)
    for _ in range(12):
        t.set(t.r.randrange(S), t.r.randrange(S), "#f5d66a", 14)
    return t


def pend_iron():
    """The arm: dark wrought iron with a highlight down one side and a little rust."""
    t = Tex("pend_iron")
    t.fill("#4a4e56", 12)
    for y in range(S):
        t.set(0, y, "#6b707a", 8)
        t.set(15, y, "#33363c", 8)
    for _ in range(10):
        t.set(t.r.randrange(S), t.r.randrange(S), "#5e3c27", 14)
    return t


def pend_steel():
    """The crescent's broad faces: bright steel, darker toward the inner curve, with grinding streaks."""
    t = Tex("pend_steel")
    for y in range(S):
        for x in range(S):
            t.set(x, y, (clamp(196 - 3 * (15 - y)), clamp(201 - 3 * (15 - y)), clamp(209 - 3 * (15 - y))), 10)
    for _ in range(7):  # streaks along the blade
        y = t.r.randrange(S)
        x0 = t.r.randrange(S - 5)
        for x in range(x0, x0 + 5):
            t.set(x, y, "#dfe4ea", 8)
    return t


def pend_edge():
    """The honed edge: almost white."""
    t = Tex("pend_edge")
    t.fill("#eef2fa", 8)
    for x in range(S):
        t.set(x, 15, "#ffffff", 0)
    return t


# ---- Recall Rune: the glyph circle; Memory Stone: the rough standing stone -----------------------------------------
RUNE_STONE = "#3c3d44"
RUNE_TOP = "#4a4b52"
RUNE_BRONZE = "#9a6b33"
RUNE_VIOLET = "#9b6bff"
# eight glyphs, three by three, each a different rune; "#" a stroke
GLYPHS = [
    ["#..", "##.", "#.."], ["#.#", ".#.", ".#."], ["##.", ".#.", ".##"], ["#..", "#..", ".##"],
    [".#.", "#.#", "..."], ["#.#", ".#.", "#.."], [".#.", ".#.", "#.#"], ["##.", "..#", ".#."],
]
GLYPH_R = 5.4  # the glyphs lie round the disc at this radius


def glyph_pixels():
    """The pixels of the eight glyphs, as they lie on the rune's top (texture x, y are the block's x, z)."""
    out = []
    for i, rows in enumerate(GLYPHS):
        a = math.radians(45 * i + 22.5)
        cx, cy = 8 + GLYPH_R * math.cos(a), 8 - GLYPH_R * math.sin(a)
        x0, y0 = int(round(cx - 1.5)), int(round(cy - 1.5))
        for dy, row in enumerate(rows):
            for dx, c in enumerate(row):
                if c == "#":
                    out.append((x0 + dx, y0 + dy))
    return out


def rune_side():
    """The flagstone's sides: dark deepslate, a darker band under the top."""
    t = Tex("rune_side")
    t.fill(RUNE_STONE, 16)
    for x in range(S):
        t.set(x, 0, "#2e2f35", 6)
        t.set(x, 1, "#34353b", 8)
    for _ in range(14):
        t.set(t.r.randrange(S), t.r.randrange(2, S), "#47484f", 10)
    return t


def rune_top():
    """The flagstone's top: dark stone, a dark border bar round the edge and a bronze stud in each corner."""
    t = Tex("rune_top")
    t.fill(RUNE_TOP, 16)
    for _ in range(18):
        t.set(t.r.randrange(S), t.r.randrange(S), "#55565e", 12)
    for i in range(S):
        for j in (0, 15):
            t.set(i, j, "#2c2c32", 6)
            t.set(j, i, "#2c2c32", 6)
    for x0, y0 in ((1, 1), (13, 1), (1, 13), (13, 13)):
        for dx in (0, 1):
            for dy in (0, 1):
                t.set(x0 + dx, y0 + dy, "#c08a44" if dx == dy == 0 else RUNE_BRONZE, 12)
    return t


def rune_disc():
    """The sunken disc: almost black violet, with a faint ring scratched where the inner ring turns."""
    t = Tex("rune_disc")
    t.fill("#16131e", 8)
    for k in range(40):
        a = k * math.pi / 20
        t.set(int(round(7.5 + 3.5 * math.cos(a))), int(round(7.5 + 3.5 * math.sin(a))), "#221c2e", 4)
    return t


def rune_glyphs(bright):
    """The glyphs inlaid round the disc on a see-through ground (the model's cutout plane); bright, the glow laid over
    them through a charge, on black (black adds nothing)."""
    t = Tex("rune_glyphs_glow" if bright else "rune_glyphs")
    if bright:
        t.fill("#000000", 0)
    for x, y in glyph_pixels():
        t.set(x, y, "#d8c4ff" if bright else RUNE_VIOLET, 0 if bright else 10)
    return t


def rune_bronze():
    t = Tex("rune_bronze")
    t.fill(RUNE_BRONZE, 22)
    for _ in range(14):
        t.set(t.r.randrange(S), t.r.randrange(S), "#d09a4a", 14)
    for _ in range(6):
        t.set(t.r.randrange(S), t.r.randrange(S), "#4f8a74", 12)
    return t


def rune_violet():
    """The inner ring's light."""
    t = Tex("rune_violet")
    t.fill("#a37bff", 16)
    for _ in range(12):
        t.set(t.r.randrange(S), t.r.randrange(S), "#c9b2ff", 10)
    return t


def rune_gem():
    t = Tex("rune_gem")
    for y in range(S):
        for x in range(S):
            t.set(x, y, "#e6d8ff" if x + y < 8 else "#c9a8ff" if x > y else "#a684f0", 10)
    return t


STONE_GREY = "#9a968a"


def stone_rough(name, cracks):
    """The standing stone's rough face: grey-beige with lichen flecks and pits."""
    t = Tex(name)
    t.fill(STONE_GREY, 22)
    for _ in range(16):
        t.set(t.r.randrange(S), t.r.randrange(S), "#86826f", 12)
    for _ in range(8):
        t.set(t.r.randrange(S), t.r.randrange(S), "#b5ad8c", 12)  # lichen
    for _ in range(cracks):
        x, y = t.r.randrange(S), t.r.randrange(S)
        for k in range(4):
            t.set(x + k, y + (k // 2), "#6e6a5e", 6)
    return t


def stone_spiral():
    """The dressed panel with the carved spiral, centred where the model's panel shows it."""
    t = Tex("stone_spiral")
    t.fill("#a29e91", 14)
    for _ in range(8):
        t.set(t.r.randrange(S), t.r.randrange(S), "#8c887a", 10)
    for k in range(80):
        a = k * 0.3
        r = 0.35 + a * 0.3
        if r > 3.2:
            break
        t.set(int(round(7.5 + r * math.cos(a))), int(round(8.5 + r * math.sin(a))), "#4c4a44", 6)
    return t


def stone_moss():
    t = Tex("stone_moss")
    t.fill("#4f6b3c", 20)
    for _ in range(14):
        t.set(t.r.randrange(S), t.r.randrange(S), "#6b8a4a", 14)
    return t


def stone_crystal():
    """The teal crystal: lighter facets to the top left."""
    t = Tex("stone_crystal")
    for y in range(S):
        for x in range(S):
            t.set(x, y, "#a8ecff" if x + y < 10 else "#5ad1ff" if x > y - 3 else "#2f9cc4", 10)
    return t


def stone_flare():
    """Laid over the crystal with additive light when the stone marks: black adds nothing."""
    t = Tex("stone_flare")
    for y in range(S):
        for x in range(S):
            d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
            k = max(0.0, 1.0 - d / 8.0) ** 1.5
            t.set(x, y, (clamp(90 * k), clamp(209 * k), clamp(255 * k)), 0)
    return t


def stone_pebble():
    t = Tex("stone_pebble")
    t.fill("#6f6c63", 20)
    return t


# ---- Sealing Room: the shard-sealed doors (D112) ------------------------------------------------------------------
DOOR_STONE = "#2c2b34"   # polished dark stone
TEAL = "#19D3B0"
VIOLET = "#B58CFF"


def door_face():
    """The slab's face: polished dark stone with pale veins, a lighter bevel above and left, a darker one below and right."""
    t = Tex("door_face")
    t.fill(DOOR_STONE, 8)
    for _ in range(3):  # veins running across
        x, y = t.r.randrange(S), t.r.randrange(3, 13)
        for k in range(9):
            t.set((x + k) % S, y + (1 if k % 4 == 3 else 0), "#45434f", 6)
            if k % 4 == 3:
                y += 1
    for _ in range(10):
        t.set(t.r.randrange(S), t.r.randrange(S), "#36353f", 6)
    for i in range(S):
        t.set(i, 1, "#3b3a45", 4)
        t.set(1, i, "#3b3a45", 4)
        t.set(i, 14, "#222129", 4)
        t.set(14, i, "#222129", 4)
    return t


def door_edge():
    t = Tex("door_edge")
    t.fill("#24232b", 8)
    for x in range(S):
        t.set(x, 7, "#2f2e38", 4)
        t.set(x, 8, "#1d1c23", 4)
    return t


def flat(name, colour, jitter, light=None):
    """A glowing seam: one colour, a lighter middle row."""
    def make():
        t = Tex(name)
        t.fill(colour, jitter)
        if light:
            for i in range(S):
                t.set(i, 8, light, 4)
                t.set(8, i, light, 4)
        return t
    return make


def seal_face():
    """The seal's face (spread over its 1.5 blocks): pale stone, a carved ring inside the gold one, fine radial lines."""
    t = Tex("seal_face")
    t.fill("#a8a39a", 10)
    for k in range(64):
        a = k * math.pi / 32
        for r in (6.4, 3.0):
            t.set(int(round(7.5 + r * math.cos(a))), int(round(7.5 + r * math.sin(a))), "#86817a", 4)
    for k in range(8):
        a = k * math.pi / 4 + math.pi / 8
        for r in (3.6, 4.4, 5.2, 5.8):
            t.darken(int(round(7.5 + r * math.cos(a))), int(round(7.5 + r * math.sin(a))), 0.9)
    return t


def seal_rim():
    t = Tex("seal_rim")
    t.fill("#8a857c", 10)
    return t


def seal_gold():
    t = Tex("seal_gold")
    t.fill("#d8a84a", 18)
    for x in range(S):
        t.set(x, 0, "#f2cf7a", 8)
        t.set(x, 15, "#9c7426", 8)
    return t


SEAL_GLYPH_R = 4.6  # the six glyphs lie round the seal at this radius (texture pixels; the seal is 16 across)


def seal_glyphs(bright):
    """Six glyphs round the seal on a see-through ground; bright, their glow on black (black adds nothing)."""
    t = Tex("seal_glyphs_glow" if bright else "seal_glyphs")
    if bright:
        t.fill("#000000", 0)
    for i, rows in enumerate(GLYPHS[:6]):
        a = math.radians(60 * i + 30)
        x0, y0 = int(round(7.5 + SEAL_GLYPH_R * math.cos(a) - 1)), int(round(7.5 - SEAL_GLYPH_R * math.sin(a) - 1))
        for dy, row in enumerate(rows):
            for dx, c in enumerate(row):
                if c == "#":
                    t.set(x0 + dx, y0 + dy, "#e2d2ff" if bright else "#6d4fa8", 0 if bright else 10)
    return t


PLATE_STONE = "#6f6e6a"


def plate_side():
    t = Tex("plate_side")
    t.fill(PLATE_STONE, 14)
    for x in range(S):
        t.set(x, 0, "#7d7c77", 6)
        t.set(x, 1, "#5d5c58", 6)
    for _ in range(10):
        t.set(t.r.randrange(S), t.r.randrange(2, S), "#64635f", 8)
    return t


def plate_rim():
    t = Tex("plate_rim")
    t.fill("#77766f", 12)
    return t


def plate_mosaic():
    """Small square tiles of blue, violet and teal in pale grout, a rosette in the middle."""
    t = Tex("plate_mosaic")
    t.fill("#cfc6b0", 8)
    colours = ["#3b5f9e", "#7a5bc4", "#2aa58e", "#4a6fb0", "#6a4fb0"]
    for ty in range(0, S, 3):
        for tx in range(0, S, 3):
            c = colours[t.r.randrange(len(colours))]
            for dy in range(2):
                for dx in range(2):
                    t.set(tx + dx, ty + dy, c, 16)
    for x, y in ((7, 6), (8, 6), (6, 7), (9, 7), (6, 8), (9, 8), (7, 9), (8, 9)):
        t.set(x, y, "#d8a84a", 10)
    for x, y in ((7, 7), (8, 7), (7, 8), (8, 8)):
        t.set(x, y, "#19a88e", 6)
    return t


SPOUT_STONE = "#6f6e6a"


def dressed_stone(name, colour):
    """Dressed ceiling or wall stone: two courses of blocks with dark joints."""
    def make():
        t = Tex(name)
        t.fill(colour, 14)
        for x in range(S):
            t.set(x, 7, "#4d4c48", 6)
            t.set(x, 15, "#4d4c48", 6)
        for y in range(0, 7):
            t.set(3, y, "#4d4c48", 6)
            t.set(11, y, "#4d4c48", 6)
        for y in range(8, 15):
            t.set(7, y, "#4d4c48", 6)
            t.set(15, y, "#4d4c48", 6)
        for _ in range(10):
            t.set(t.r.randrange(S), t.r.randrange(S), "#7c7b76", 8)
        return t
    return make


def spout_bottom():
    """The spout's underside: ceiling stone with a carved square border round the well."""
    t = dressed_stone("spout_bottom", SPOUT_STONE)()
    for i in range(2, 14):
        for j in (2, 13):
            t.set(i, j, "#55544f", 6)
            t.set(j, i, "#55544f", 6)
    return t


def spout_well():
    t = Tex("spout_well")
    t.fill("#2a2620", 10)
    for _ in range(14):
        t.set(t.r.randrange(S), t.r.randrange(S), "#6b5f45", 12)  # sand dust
    return t


def spout_tile():
    """The ceiling tile that cracks open: pale stone with a hairline crack."""
    t = Tex("spout_tile")
    t.fill("#807a6c", 12)
    for x, y in ((2, 3), (3, 4), (4, 4), (5, 5), (6, 6), (7, 6), (8, 7), (9, 8), (10, 8), (11, 9)):
        t.set(x, y, "#4e4a40", 6)
    return t


def lever_socket():
    t = Tex("lever_socket")
    t.fill("#2b2924", 10)
    for _ in range(8):
        t.set(t.r.randrange(S), t.r.randrange(S), "#3a3731", 8)
    return t


def lever_shard(lit):
    """The shard in the socket: dull grey-teal facets; lit, bright teal with pale highlights."""
    t = Tex("lever_shard_lit" if lit else "lever_shard")
    for y in range(S):
        for x in range(S):
            if lit:
                c = "#c8fff2" if x + y < 8 else TEAL if x > y - 4 else "#0f9c82"
            else:
                c = "#6f8a85" if x + y < 8 else "#4f6b66" if x > y - 4 else "#3a4f4b"
            t.set(x, y, c, 10)
    return t


def trap_sand():
    """Pale sand with darker grains and a few chips of shard, teal and violet."""
    t = Tex("trap_sand")
    t.fill("#d9c58e", 14)
    for _ in range(26):
        t.set(t.r.randrange(S), t.r.randrange(S), "#b9a46c", 12)
    for _ in range(10):
        t.set(t.r.randrange(S), t.r.randrange(S), "#efe0ae", 10)
    for c in ("#3fbfa4", "#9c7ae0"):
        for _ in range(2):
            t.set(t.r.randrange(S), t.r.randrange(S), c, 10)
    return t


# ---- Mirror Shade: the silvered oval (D111) -----------------------------------------------------------------------
MIRROR_STONE = "#9a968a"


def mirror_stone():
    """The dressed backing seen round the oval: smooth pale stone, fine speckle."""
    t = Tex("mirror_stone")
    t.fill(MIRROR_STONE, 12)
    for _ in range(14):
        t.set(t.r.randrange(S), t.r.randrange(S), "#8a8679", 8)
    for _ in range(6):
        t.set(t.r.randrange(S), t.r.randrange(S), "#aaa699", 8)
    return t


def mirror_frame():
    """The carved frame: a darker, tooled stone than the backing, with fine chisel marks (the model's steps carry the
    moulding, so the texture has no lines to band across the long pieces)."""
    t = Tex("mirror_frame")
    t.fill("#8c887c", 12)
    for _ in range(18):
        x, y = t.r.randrange(S), t.r.randrange(S)
        t.set(x, y, "#7b776c", 6)
        t.set(x + 1, y, "#9d998d", 6)
    return t


def mirror_back():
    t = Tex("mirror_back")
    t.fill("#6e6b62", 14)
    return t


def mirror_gold():
    """The gilt: warm gold with bright flecks, even all over so the rim's rows show no bands."""
    t = Tex("mirror_gold")
    t.fill("#d6a640", 16)
    for _ in range(14):
        t.set(t.r.randrange(S), t.r.randrange(S), "#f4d77f", 10)
    for _ in range(8):
        t.set(t.r.randrange(S), t.r.randrange(S), "#b88a2e", 8)
    return t


def mirror_glass():
    """Silver glass: pale blue-grey with bright diagonal sheens. It repeats each block up the oval, so the sheens run
    corner to corner and meet across the joint."""
    t = Tex("mirror_glass")
    for y in range(S):
        for x in range(S):
            d = (x + y) % 16
            k = 1.0 if d in (3, 4) else 0.6 if d in (2, 5) else 0.45 if d in (10,) else 0.0
            base = (196, 210, 224)
            c = tuple(clamp(v + (248 - v) * k) for v in base)
            t.set(x, y, c, 6)
    return t


def mirror_gem():
    """The violet gem: lighter facets to the top left."""
    t = Tex("mirror_gem")
    for y in range(S):
        for x in range(S):
            t.set(x, y, "#e2d2ff" if x + y < 9 else "#b58cff" if x > y else "#8a5ce8", 10)
    return t


def mirror_cloud():
    """What clouds the glass while the shade lives (32 by 32): a dark swirl of three arms. The renderer turns its middle
    disc and lays it over the glass with its own see-through, so every pixel here is solid."""
    n = 32
    t = Tex("mirror_cloud", n)
    for y in range(n):
        for x in range(n):
            dx, dy = x - 15.5, y - 15.5
            r = math.hypot(dx, dy)
            a = math.atan2(dy, dx)
            k = 0.5 + 0.5 * math.sin(3 * a + r * 0.45)
            k = k ** 2
            dark, light = (22, 25, 38), (58, 66, 96)
            t.set(x, y, tuple(clamp(d + (l - d) * k) for d, l in zip(dark, light)), 8)
    return t


# ---- the shade, in the player skin's layout (64 by 64) -------------------------------------------------------------
SHADE_BODY = "#25304a"
# the base layer's faces: (x, y, w, h) of each part's net (the overlay layer stays see-through)
SHADE_PARTS = {
    "head": (0, 0, 32, 16),
    "body": (16, 16, 24, 16),
    "right_arm": (40, 16, 16, 16),
    "right_leg": (0, 16, 16, 16),
    "left_leg": (16, 48, 16, 16),
    "left_arm": (32, 48, 16, 16),
}


def shade_skin():
    """The shade's body: deep blue-black, smoky, half see-through and fading toward the feet and hands, with pale wisps
    rising. Its face is dark with two sockets where client/ShadeRenderer's eye layer lights the eyes."""
    t = Tex("shade_skin", 64)
    for part, (x0, y0, w, h) in SHADE_PARTS.items():
        for y in range(y0, y0 + h):
            for x in range(x0, x0 + w):
                if part in ("right_leg", "left_leg", "right_arm", "left_arm") and y >= y0 + 4:
                    alpha = clamp(225 - (y - y0 - 4) * 9)  # down the limb's sides, toward the feet and hands
                else:
                    alpha = 225
                t.set(x, y, SHADE_BODY, 14, alpha)
        for _ in range(w * h // 10):  # wisps
            x, y = x0 + t.r.randrange(w), y0 + t.r.randrange(h)
            r, g, b, a = t.px[y][x]
            t.px[y][x] = (clamp(r + 40), clamp(g + 46), clamp(b + 60), a)
    # the face (front of the head, 8..16 by 8..16): darker sockets round the eyes, a darker mouth line
    for x, y in ((9, 12), (10, 12), (13, 12), (14, 12), (9, 11), (10, 11), (13, 11), (14, 11)):
        t.set(x, y, "#0b0f1a", 4, 240)
    for x in range(10, 14):
        t.set(x, 14, "#131826", 4, 235)
    return t


def shade_eyes():
    """The shade's eyes, laid over its face full bright: two red eyes, brighter at the inner corner. Black adds nothing."""
    t = Tex("shade_eyes", 64)
    for x, y, c in ((9, 12, "#c42a1e"), (10, 12, "#ff4a3a"), (13, 12, "#ff4a3a"), (14, 12, "#c42a1e")):
        t.set(x, y, c, 0)
    return t


TEXTURES = {
    "crumbling_tiles_top_0": lambda: crust_top(0),
    "crumbling_tiles_top_1": lambda: crust_top(1),
    "crumbling_tiles_top_2": lambda: crust_top(2),
    "crumbling_tiles_top_3": lambda: crust_top(3),
    "crumbling_tiles_edge": crust_edge,
    "crumbling_tiles_under": crust_under,
    "crumbling_tiles_ledge": ledge,
    "flame_vents_top": vent_top,
    "flame_vents_side": vent_side,
    "flame_vents_well": vent_well,
    "flame_vents_ash": vent_ash,
    "flame_vents_coals": vent_coals,
    "flame_vents_grate": vent_grate,
    "flame_vents_embers": vent_embers,
    "watcher_statue_stone": owl_stone,
    "watcher_statue_feathers": owl_feathers,
    "watcher_statue_wing": owl_wing,
    "watcher_statue_band": owl_band,
    "watcher_statue_perch": owl_perch,
    "watcher_statue_perch_top": owl_perch_top,
    "watcher_statue_rim": owl_rim,
    "watcher_statue_face": owl_face,
    "watcher_statue_bronze": owl_bronze,
    "watcher_statue_gold": owl_gold,
    "watcher_statue_lens": owl_lens,
    "watcher_statue_pupil": owl_pupil,
    "watcher_statue_glow": owl_glow,
    "pendulum_blade_stone": pend_stone,
    "pendulum_blade_cap": pend_cap,
    "pendulum_blade_lip": pend_lip,
    "pendulum_blade_bronze": pend_bronze,
    "pendulum_blade_gold": pend_gold,
    "pendulum_blade_iron": pend_iron,
    "pendulum_blade_steel": pend_steel,
    "pendulum_blade_edge": pend_edge,
    "recall_rune_side": rune_side,
    "recall_rune_top": rune_top,
    "recall_rune_disc": rune_disc,
    "recall_rune_glyphs": lambda: rune_glyphs(False),
    "recall_rune_glyphs_glow": lambda: rune_glyphs(True),
    "recall_rune_bronze": rune_bronze,
    "recall_rune_violet": rune_violet,
    "recall_rune_gem": rune_gem,
    "memory_stone_stone": lambda: stone_rough("stone_stone", 2),
    "memory_stone_top": lambda: stone_rough("stone_top", 4),
    "memory_stone_spiral": stone_spiral,
    "memory_stone_moss": stone_moss,
    "memory_stone_bronze": rune_bronze,
    "memory_stone_crystal": stone_crystal,
    "memory_stone_flare": stone_flare,
    "memory_stone_pebble": stone_pebble,
    "sealing_door_face": door_face,
    "sealing_door_edge": door_edge,
    "sealing_door_seam_violet": flat("seam_violet", VIOLET, 10, "#d6bdff"),
    "sealing_door_seam_teal": flat("seam_teal", TEAL, 10, "#8af0dc"),
    "sealing_door_seam_white": flat("seam_white", "#f4f4f4", 8),
    "sealing_door_seal": seal_face,
    "sealing_door_seal_rim": seal_rim,
    "sealing_door_gold": seal_gold,
    "sealing_door_glyphs": lambda: seal_glyphs(False),
    "sealing_door_glyphs_glow": lambda: seal_glyphs(True),
    "sealing_plate_side": plate_side,
    "sealing_plate_rim": plate_rim,
    "sealing_plate_mosaic": plate_mosaic,
    "sealing_plate_bronze": rune_bronze,
    "sand_spout_stone": dressed_stone("spout_stone", SPOUT_STONE),
    "sand_spout_bottom": spout_bottom,
    "sand_spout_well": spout_well,
    "sand_spout_tile": spout_tile,
    "sealing_lever_stone": dressed_stone("lever_stone", SPOUT_STONE),
    "sealing_lever_socket": lever_socket,
    "sealing_lever_shard": lambda: lever_shard(False),
    "sealing_lever_shard_lit": lambda: lever_shard(True),
    "trap_sand": trap_sand,
    "mirror_shade_stone": mirror_stone,
    "mirror_shade_frame": mirror_frame,
    "mirror_shade_back": mirror_back,
    "mirror_shade_gold": mirror_gold,
    "mirror_shade_glass": mirror_glass,
    "mirror_shade_gem": mirror_gem,
    "mirror_shade_cloud": mirror_cloud,
}

# textures/entity
ENTITY_TEXTURES = {
    "shade": shade_skin,
    "shade_eyes": shade_eyes,
}


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for name, make in TEXTURES.items():
        (OUT / f"{name}.png").write_bytes(make().png())
        print(f"{(OUT / name).relative_to(ROOT)}.png")
    ENTITY_OUT.mkdir(parents=True, exist_ok=True)
    for name, make in ENTITY_TEXTURES.items():
        (ENTITY_OUT / f"{name}.png").write_bytes(make().png())
        print(f"{(ENTITY_OUT / name).relative_to(ROOT)}.png")
    print(f"{len(TEXTURES)} block textures, {len(ENTITY_TEXTURES)} entity textures")


if __name__ == "__main__":
    main()
