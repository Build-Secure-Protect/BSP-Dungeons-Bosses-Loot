#!/usr/bin/env python3
"""Writes the new blocks' textures (PNG). Edit this script, never the output.

The colours follow the picked looks on tools/preview/new_blocks_concepts.html:
  - Totem Shard A, the riven crystal (D205): the pale violet crystal of the blades (streaked lighter along their length,
    with darker flaws), and the faint glyph caught inside the largest blade, drawn on a clear ground so the model can
    lay it over the blade's faces (drawn full bright).
  - Marked Tile A, the carved flagstone (D204): for each of the four stones (D212) the stone's side, the joint under the
    flagstone, and the flagstone's top for each of the 16 glyphs: worn dark corners, a dark groove round the edge, a
    few scuffs, and the glyph cut clean through (clear pixels, so the channel's floor shows through), its edges
    shadowed. The channel's floor in its five lights. The stones' colours are the mock-up's carve and dark tones; the
    lights its state colours. The first eight glyphs are the mock-up's own; the other eight are drawn in the same way
    (straight strokes in a unit square).

  - Sealed Vault Door A, the ringed seal (D202): for each stone the leaves' stone and the dark stone of the jambs and
    panel frames (the tiles' carve and dark tones), and the seal's disc (64 by 64, round on a clear ground, a dark rim);
    shared, the bronze of the straps and the three rings (64 by 64 each: a bronze ring of the mock-up's radius on a clear
    ground, lit from the top left), each ring's glyph marks and the lintel's three glyphs in white on a clear ground
    (the renderer tints them violet, teal, gold or red), and a plain white for the seal's boss.

  - Boss Altar A, the keepers' table (D203): each stone's accent for the frieze's strip and the trestles' panels (the
    mock-up's accent tones; the stone, dark stone and bronze are the vault door's), the coals' dark red-black, a plain
    white the renderer tints for the coals' glow and the seal's bands, and the mock-up's eight glyphs in white on a clear
    ground, two pixels thick, for the frieze and the bands.

  - Turning Plinth A, the drum plinth (D268): the mirror's silvered glass (a soft sheen from the top left) and the dark
    of the flutes, the groove and the keeper's face; everything else is the vault door's, the altar's or the Totem
    Shard's.

  - Puzzle Piece A, carved stone (D270): the cast piece's 16 glyphs, cut dark on a clear ground, two pixels thick (the
    Marked Tile's glyph strokes); everything else is the vault door's, the altar's, the Totem Shard's or the Marked
    Tile's.

Block textures are 16 by 16 unless said. Every texture is drawn from a fixed seed, so a rerun writes the same bytes. The PNG writer
and the seeded drawing surface are tools/gen_trap_textures.py's.

  python3 tools/gen_new_block_textures.py
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from gen_trap_textures import OUT, S, Tex, hex_rgb  # noqa: E402

# ---- Totem Shard: the riven crystal ---------------------------------------------------------------------------------
CRYSTAL = "#b994ff"        # the mock-up's blade colour
CRYSTAL_LIGHT = "#dcc8ff"  # streaks along the blade
CRYSTAL_WHITE = "#f4ecff"  # the brightest streaks, near the edges
CRYSTAL_FLAW = "#9672e0"   # darker flaws inside
GLYPH = "#fbf6ff"
# the glyph inside the largest blade: the mock-up's fifth glyph (an arrow up over a bar), as segments in a unit square, y up
GLYPH_SEGMENTS = [(0.5, 0, 0.5, 1), (0.5, 1, 0.15, 0.6), (0.5, 1, 0.85, 0.6), (0.2, 0.25, 0.8, 0.25)]


def totem_shard():
    t = Tex("totem_shard")
    t.fill(CRYSTAL, 12)
    # long streaks up the blade: a few columns lighter, leaning a little, as the grain of a split crystal
    for x0, colour, length in ((2, CRYSTAL_LIGHT, 12), (5, CRYSTAL_WHITE, 9), (9, CRYSTAL_LIGHT, 14), (12, CRYSTAL_LIGHT, 7), (14, CRYSTAL_WHITE, 10)):
        y0 = t.r.randrange(0, S - length + 1)
        for k in range(length):
            x = x0 + (k // 5)
            t.set(x % S, y0 + k, colour, 10)
    # darker flaws: short slanted cracks
    for _ in range(4):
        x, y = t.r.randrange(S), t.r.randrange(S)
        for k in range(3):
            t.set((x + k) % S, (y + k) % S, CRYSTAL_FLAW, 10)
    # a few bright glints
    for _ in range(6):
        t.set(t.r.randrange(S), t.r.randrange(S), CRYSTAL_WHITE, 6)
    return t


def totem_shard_glyph():
    """The glyph on a clear ground, with a soft fringe: drawn on a plane just in front of the largest blade."""
    t = Tex("totem_shard_glyph")
    core = set()
    margin = 2.5
    for x1, y1, x2, y2 in GLYPH_SEGMENTS:
        steps = 40
        for i in range(steps + 1):
            u = i / steps
            gx = margin + (x1 + (x2 - x1) * u) * (S - 1 - 2 * margin)
            gy = margin + (1 - (y1 + (y2 - y1) * u)) * (S - 1 - 2 * margin)
            core.add((int(round(gx)), int(round(gy))))
    fringe = set()
    for x, y in core:
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            if (x + dx, y + dy) not in core:
                fringe.add((x + dx, y + dy))
    for x, y in sorted(fringe):
        t.set(x, y, CRYSTAL_LIGHT, 0, alpha=150)
    for x, y in sorted(core):
        t.set(x, y, GLYPH, 4)
    return t


# ---- Marked Tile: the carved flagstone ------------------------------------------------------------------------------
# (carve, dark) of each stone, as the mock-up's palettes
TILE_STONES = {
    "temple": ("#b3ad9c", "#6e695e"),
    "blackstone": ("#5f5868", "#2a252f"),
    "basalt": ("#77767d", "#3a393f"),
    "end_stone": ("#e3dea9", "#9d976a"),
}
GROOVE = "#121418"   # the mock-up's channel colour, for the groove
# the channel's floor by light: the mock-up's dim glyph grey, then teal, pale, red and gold (its state colours)
TILE_LIGHTS = {"dim": "#3a3f48", "lit": "#19d3b0", "half": "#cfe6ff", "wrong": "#ff6b5c", "solved": "#ffd23a"}
# 16 glyphs as straight strokes in a unit square, y up: the mock-up's eight (GLYPHS), then eight more
TILE_GLYPHS = [
    [(0.2, 0, 0.2, 1), (0.2, 1, 0.75, 0.75), (0.75, 0.75, 0.2, 0.5), (0.2, 0.5, 0.8, 0)],
    [(0.5, 0, 0.5, 1), (0.15, 0.7, 0.85, 0.7), (0.2, 0.2, 0.5, 0.5), (0.8, 0.2, 0.5, 0.5)],
    [(0.2, 0, 0.8, 1), (0.8, 0, 0.2, 1), (0.5, 0, 0.5, 0.35)],
    [(0.2, 1, 0.2, 0), (0.2, 0, 0.8, 0), (0.8, 0, 0.8, 0.6), (0.8, 0.6, 0.4, 0.6)],
    [(0.5, 0, 0.5, 1), (0.5, 1, 0.15, 0.6), (0.5, 1, 0.85, 0.6), (0.2, 0.25, 0.8, 0.25)],
    [(0.2, 0, 0.5, 1), (0.5, 1, 0.8, 0), (0.3, 0.4, 0.7, 0.4)],
    [(0.15, 0.5, 0.85, 0.5), (0.5, 0.15, 0.5, 0.85), (0.25, 0.25, 0.75, 0.75)],
    [(0.2, 1, 0.8, 1), (0.8, 1, 0.2, 0), (0.2, 0, 0.8, 0)],
    [(0.2, 0, 0.2, 1), (0.8, 0, 0.8, 1), (0.2, 0.5, 0.8, 0.5)],
    [(0.5, 0, 0.5, 1), (0.2, 1, 0.8, 1), (0.2, 0, 0.5, 0.35), (0.8, 0, 0.5, 0.35)],
    [(0.5, 0, 0.5, 1), (0.2, 0.75, 0.8, 0.75), (0.2, 0.4, 0.8, 0.4)],
    [(0.2, 1, 0.5, 0.5), (0.8, 1, 0.5, 0.5), (0.5, 0.5, 0.5, 0)],
    [(0.2, 0, 0.2, 1), (0.2, 1, 0.8, 0.7), (0.8, 0.7, 0.2, 0.4)],
    [(0.15, 0.5, 0.5, 1), (0.5, 1, 0.85, 0.5), (0.85, 0.5, 0.5, 0), (0.5, 0, 0.15, 0.5)],
    [(0.2, 0, 0.2, 1), (0.8, 0, 0.8, 1), (0.2, 1, 0.8, 0)],
    [(0.2, 0.15, 0.8, 0.15), (0.2, 0.85, 0.8, 0.85), (0.5, 0.15, 0.5, 0.85)],
]
GLYPH_BOX = (3, 12)  # the glyph's pixels, inside the groove


def shaded(colour, d):
    r, g, b = hex_rgb(colour) if isinstance(colour, str) else colour
    return tuple(max(0, min(255, v + d)) for v in (r, g, b))


def glyph_pixels(segments):
    """The pixels a glyph's strokes cover, one pixel wide, the glyph's top at the texture's top (north on a floor)."""
    lo, hi = GLYPH_BOX
    out = set()
    for x1, y1, x2, y2 in segments:
        steps = 48
        for i in range(steps + 1):
            u = i / steps
            out.add((int(round(lo + (x1 + (x2 - x1) * u) * (hi - lo))), int(round(lo + (1 - (y1 + (y2 - y1) * u)) * (hi - lo)))))
    return out


def tile_side(stone):
    carve, dark = TILE_STONES[stone]
    t = Tex(f"marked_tile_{stone}_side")
    t.fill(carve, 16)
    for x in range(S):
        t.set(x, 0, shaded(carve, 16), 8)        # the flagstone's worn top edge
        t.set(x, 2, shaded(dark, -6), 8)         # the joint under the flagstone
    for _ in range(7):                            # a few darker grains
        t.set(t.r.randrange(S), t.r.randrange(3, S), dark, 10)
    return t


def tile_top(stone):
    """The joint between flagstones: the body's top, seen round the flagstone's edge."""
    t = Tex(f"marked_tile_{stone}_top")
    t.fill(TILE_STONES[stone][1], 10)
    return t


def tile_glyph(stone, g):
    carve, dark = TILE_STONES[stone]
    t = Tex(f"marked_tile_{stone}_glyph_{g}")
    t.fill(carve, 16)
    # the worn bevel: the outer ring a little lighter, the corners chipped dark
    for k in range(S):
        for x, y in ((k, 0), (k, S - 1), (0, k), (S - 1, k)):
            t.set(x, y, shaded(carve, 12), 8)
    for cx, cy in ((0, 0), (S - 1, 0), (0, S - 1), (S - 1, S - 1)):
        dx, dy = (1 if cx == 0 else -1), (1 if cy == 0 else -1)
        for x, y in ((cx, cy), (cx + dx, cy), (cx, cy + dy)):
            t.set(x, y, dark, 10)
    # the groove round the edge
    for k in range(1, S - 1):
        for x, y in ((k, 1), (k, S - 2), (1, k), (S - 2, k)):
            t.set(x, y, shaded(GROOVE, 20), 6)
    cut = glyph_pixels(TILE_GLYPHS[g])
    # a few faint scuffs inside the groove, kept off the glyph so they never read as a stroke
    near = {(x + dx, y + dy) for x, y in cut for dx in (-1, 0, 1) for dy in (-1, 0, 1)}
    for _ in range(3):
        x, y = t.r.randrange(3, S - 4), t.r.randrange(3, S - 4)
        for k in range(t.r.randrange(2, 4)):
            if (x + k, y) not in near:
                t.set(x + k, y, shaded(carve, -18), 8)
    # the cut's edges in shadow, then the cut itself clear
    for x, y in sorted(cut):
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            if (x + dx, y + dy) not in cut:
                t.darken(x + dx, y + dy, 0.78)
    for x, y in sorted(cut):
        t.px[y][x] = (0, 0, 0, 0)
    return t


def tile_light(light):
    t = Tex(f"marked_tile_light_{light}")
    t.fill(TILE_LIGHTS[light], 10 if light == "dim" else 6)
    return t


def tile_textures():
    out = {}
    for stone in TILE_STONES:
        out[f"marked_tile/{stone}_side"] = lambda stone=stone: tile_side(stone)
        out[f"marked_tile/{stone}_top"] = lambda stone=stone: tile_top(stone)
        for g in range(len(TILE_GLYPHS)):
            out[f"marked_tile/{stone}_glyph_{g}"] = lambda stone=stone, g=g: tile_glyph(stone, g)
    for light in TILE_LIGHTS:
        out[f"marked_tile/light_{light}"] = lambda light=light: tile_light(light)
    return out


# ---- Sealed Vault Door: the ringed seal --------------------------------------------------------------------------
DOOR_BRONZE = "#a8752f"     # the mock-up's bronze
SEAL_QUAD = 1.4             # blocks across the seal's square (tools/gen_new_block_assets.py, SEAL_QUAD)
SEAL_RINGS = (0.64, 0.46, 0.28)
SEAL_MARKS = (6, 5, 4)
SEAL_TUBE = 0.045           # the ring's half thickness
SEAL_DISC = 0.7
SEAL_SIZE = 64
LINTEL_GLYPHS = (4, 5, 6)


def door_stone(stone):
    carve, dark = TILE_STONES[stone]
    t = Tex(f"vault_door_{stone}_stone")
    t.fill(carve, 14)
    for _ in range(9):
        t.set(t.r.randrange(S), t.r.randrange(S), dark, 12)
    for _ in range(5):
        t.set(t.r.randrange(S), t.r.randrange(S), shaded(carve, 14), 8)
    return t


def door_dark(stone):
    carve, dark = TILE_STONES[stone]
    t = Tex(f"vault_door_{stone}_dark")
    t.fill(dark, 10)
    for _ in range(6):
        t.set(t.r.randrange(S), t.r.randrange(S), shaded(dark, -12), 6)
    return t


def door_bronze():
    t = Tex("vault_door_bronze")
    t.fill(DOOR_BRONZE, 12)
    for y in (0, 1):
        for x in range(S):
            t.set(x, y, shaded(DOOR_BRONZE, 34 - 14 * y), 8)
    for x in range(S):
        t.set(x, S - 1, shaded(DOOR_BRONZE, -30), 8)
    return t


def seal_xy(px, py):
    """A pixel's middle on the seal's square, in blocks from its middle, y up."""
    k = SEAL_QUAD / SEAL_SIZE
    return (px + 0.5) * k - SEAL_QUAD / 2, SEAL_QUAD / 2 - (py + 0.5) * k


def seal_disc(stone):
    carve, dark = TILE_STONES[stone]
    t = Tex(f"vault_door_{stone}_disc", SEAL_SIZE)
    for py in range(SEAL_SIZE):
        for px in range(SEAL_SIZE):
            x, y = seal_xy(px, py)
            r = (x * x + y * y) ** 0.5
            if r > SEAL_DISC:
                continue
            if r > SEAL_DISC - 0.05:
                t.set(px, py, shaded(dark, -10), 8)
            else:
                t.set(px, py, shaded(carve, int(-14 * r)), 12)
    return t


def seal_ring(i):
    radius = SEAL_RINGS[i]
    t = Tex(f"vault_door_ring_{i}", SEAL_SIZE)
    for py in range(SEAL_SIZE):
        for px in range(SEAL_SIZE):
            x, y = seal_xy(px, py)
            r = (x * x + y * y) ** 0.5
            d = r - radius
            if abs(d) > SEAL_TUBE:
                continue
            # a round tube lit from the top left: lighter on its outer top edge, darker below
            light = int(40 * (-d / SEAL_TUBE) * 0.4 + 30 * ((y - x) / max(r, 1e-6)) * 0.5)
            t.set(px, py, shaded(DOOR_BRONZE, light), 10)
    return t


def seal_marks(i):
    """The ring's glyph marks (the mock-up's small blocks round the ring, n of them, and a longer one at the top), white."""
    radius, n = SEAL_RINGS[i], SEAL_MARKS[i]
    t = Tex(f"vault_door_ring_{i}_marks", SEAL_SIZE)
    import math
    marks = [(2 * math.pi * k / n, 0.04, 0.04) for k in range(n)] + [(0.0, 0.08, 0.025)]
    for py in range(SEAL_SIZE):
        for px in range(SEAL_SIZE):
            x, y = seal_xy(px, py)
            for a, radial, across in marks:
                # the mark's own frame: along the radius at angle a from the top, clockwise on the face seen from the corridor
                ux, uy = -math.sin(a), math.cos(a)
                along = x * ux + y * uy - radius
                side = x * uy - y * ux
                if abs(along) <= radial and abs(side) <= across:
                    t.set(px, py, "#ffffff", 0)
                    break
    return t


def lintel_glyph(g):
    t = Tex(f"vault_door_glyph_{g}")
    for x, y in sorted(glyph_pixels(TILE_GLYPHS[g])):
        t.set(x, y, "#ffffff", 0)
    return t


def door_glow():
    t = Tex("vault_door_glow")
    t.fill("#ffffff", 0)
    return t


def door_textures():
    out = {}
    for stone in TILE_STONES:
        out[f"vault_door/{stone}_stone"] = lambda stone=stone: door_stone(stone)
        out[f"vault_door/{stone}_dark"] = lambda stone=stone: door_dark(stone)
        out[f"vault_door/{stone}_disc"] = lambda stone=stone: seal_disc(stone)
    out["vault_door/bronze"] = door_bronze
    for i in range(len(SEAL_RINGS)):
        out[f"vault_door/ring_{i}"] = lambda i=i: seal_ring(i)
        out[f"vault_door/ring_{i}_marks"] = lambda i=i: seal_marks(i)
    for g in LINTEL_GLYPHS:
        out[f"vault_door/glyph_{g}"] = lambda g=g: lintel_glyph(g)
    out["vault_door/glow"] = door_glow
    return out


# ---- Boss Altar: the keepers' table ---------------------------------------------------------------------------------
# the frieze's strip and the trestles' inner panels: each stone's accent tone (the mock-up's pAcc); the stone, dark stone
# and bronze are the vault door's textures (tools/gen_new_block_assets.py, altar_textures)
ALTAR_ACCENT = {"temple": "#cfc9b5", "blackstone": "#b08f3e", "basalt": "#ddd6bd", "end_stone": "#b98fc0"}
COAL = "#3a1410"            # the mock-up's coal, dark red-black
COAL_HOT = "#7a2a14"


def altar_accent(stone):
    colour = ALTAR_ACCENT[stone]
    t = Tex(f"boss_altar_{stone}_accent")
    t.fill(colour, 10)
    for x in range(S):
        t.set(x, 0, shaded(colour, 18), 6)
        t.set(x, S - 1, shaded(colour, -28), 6)
    return t


def altar_coal():
    t = Tex("boss_altar_coal")
    t.fill(COAL, 14)
    for _ in range(14):
        t.set(t.r.randrange(S), t.r.randrange(S), COAL_HOT, 16)
    return t


def altar_glow():
    """Plain white: the renderer tints it (the ember's orange, the seal's violet, gold, teal or red)."""
    t = Tex("boss_altar_glow")
    t.fill("#ffffff", 0)
    return t


def altar_glyph(g):
    """The frieze's and the seal's glyph g (the mock-up's eight), white on a clear ground, two pixels thick so it still
    reads drawn small."""
    t = Tex(f"boss_altar_glyph_{g}")
    for x, y in sorted(glyph_pixels(TILE_GLYPHS[g])):
        t.set(x, y, "#ffffff", 0)
        if x + 1 < S:
            t.set(x + 1, y, "#ffffff", 0)
    return t


def altar_textures():
    out = {}
    for stone in ALTAR_ACCENT:
        out[f"boss_altar/{stone}_accent"] = lambda stone=stone: altar_accent(stone)
    out["boss_altar/coal"] = altar_coal
    out["boss_altar/glow"] = altar_glow
    for g in range(8):
        out[f"boss_altar/glyph_{g}"] = lambda g=g: altar_glyph(g)
    return out


# ---- Turning Plinth: the drum plinth ----------------------------------------------------------------------------------
# the plinth's stone, dark stone and bronze are the vault door's; its keeper's robe is the altar's accent; its glyphs are
# the altar's; the shard's crystals are the Totem Shard's. Its own: the mirror's silvered glass, and the dark of the
# drum's flutes, the foot's groove and the keeper's face (the mock-up's cut colour)
SILVER = "#dfeaf6"         # the mock-up's silver
SILVER_LIGHT = "#ffffff"
SILVER_DARK = "#a9bccf"
CUT = "#121418"


def plinth_silver():
    t = Tex("turning_plinth_silver")
    t.fill(SILVER, 4)
    # a soft sheen across the glass from the top left, darker toward the bottom right
    for k in range(S):
        for j in range(3):
            x, y = (k + j) % S, (S - 1 - k)
            t.set(x, y, SILVER_LIGHT, 2)
    for k in range(S):
        t.set(S - 1, k, SILVER_DARK, 4)
        t.set(k, S - 1, SILVER_DARK, 4)
    return t


def plinth_cut():
    t = Tex("turning_plinth_cut")
    t.fill(CUT, 4)
    return t


def plinth_textures():
    return {"turning_plinth/silver": plinth_silver, "turning_plinth/cut": plinth_cut}


# ---- Puzzle Piece: carved stone ----------------------------------------------------------------------------------------
# the piece's stone, dark stone and bronze are the vault door's, its cells' accent the altar's, its crystals the Totem
# Shard's and its halo the Marked Tile's light. Its own: the cast piece's 16 glyphs, cut dark into the bronze (the
# mock-up's cut colour) on a clear ground, two pixels thick as the altar's so they read drawn small


def piece_glyph(g):
    t = Tex(f"puzzle_piece_glyph_{g}")
    for x, y in sorted(glyph_pixels(TILE_GLYPHS[g])):
        t.set(x, y, CUT, 0)
        if x + 1 < S:
            t.set(x + 1, y, CUT, 0)
    return t


def piece_textures():
    return {f"puzzle_piece/glyph_{g}": (lambda g=g: piece_glyph(g)) for g in range(len(TILE_GLYPHS))}


TEXTURES = {
    "totem_shard": totem_shard,
    "totem_shard_glyph": totem_shard_glyph,
    **tile_textures(),
    **door_textures(),
    **altar_textures(),
    **plinth_textures(),
    **piece_textures(),
}


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for name, draw in TEXTURES.items():
        (OUT / f"{name}.png").parent.mkdir(parents=True, exist_ok=True)
        (OUT / f"{name}.png").write_bytes(draw().png())
        print((OUT / f"{name}.png").relative_to(OUT.parents[6]))
    print(f"{len(TEXTURES)} block textures")


if __name__ == "__main__":
    main()
