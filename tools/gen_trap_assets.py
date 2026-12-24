#!/usr/bin/env python3
"""Writes the trap blocks' data and assets. Edit this script, never the output.

For each trap: its blockstate (the hidden "armed" state draws the same either way), block and item models, and its loot
table (the block, unarmed, to a silk-touch tool only: nothing without it, nothing to an explosion, D66). The tags:
  - bsp_dungeons_bosses_loot:trap_blocks, every trap;
  - create:non_movable, so Create's contraptions never pick one up (pistons are stopped in the code);
  - the tool tag each trap is mined with;
  (those two are shared with tools/gen_new_block_assets.py's blocks: write_shared_tags is their one writer, and both
  scripts call it)
  - bsp_dungeons_bosses_loot:watcher_sees_through, the blocks the Watcher Statue sees through (D138).
The traps' own damage types (DAMAGE_TYPES: the Pendulum Blade's, the Sealing Room's sand streams') and any vanilla damage
type tags they are in.

TRAPS are the real traps, written to src/main/resources. Each has one model ("model") or several ("models", with
"variants" saying which state draws which, and "item" the model its item uses). Their textures come from
tools/gen_trap_textures.py. A variant may turn its model (the Watcher Statue's facing). PARTS are blocks a trap uses that are not traps (the tiles' falling rubble, the Sealing Room's trap sand): a blockstate and
a model, no item, no loot table, no tag. TEST_TRAPS exist only in the dev runs (gametest/TestBlocks):
their blockstate, models and loot table go to src/gametest/resources, which build.gradle adds to the dev runs only,
and the tags list them as optional entries, which a shipped game skips.

  python3 tools/gen_trap_assets.py
"""
import json
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

ROOT = Path(__file__).resolve().parent.parent
MOD = "bsp_dungeons_bosses_loot"
MAIN = ROOT / "src/main/resources"
DEV = ROOT / "src/gametest/resources"

# ---- model helpers (sixteenths of a block) ------------------------------------------------------------------------
FACES = (("west", 0, 0), ("east", 0, 16), ("down", 1, 0), ("up", 1, 16), ("north", 2, 0), ("south", 2, 16))


def r4(v):
    return round(v, 4)


def box(frm, to, tex, only=None, glow=None, rotation=None):
    """One element. tex: a texture key for every face, or {face: key}. A face on the block's edge is culled by a full
    neighbour. only: the faces drawn (default all). glow: the element's own light (0 to 15), drawn unshaded."""
    faces = {}
    for face, axis, edge in FACES:
        if only is not None and face not in only:
            continue
        key = tex[face] if isinstance(tex, dict) else tex
        if key is None:
            continue
        f = {"texture": "#" + key}
        if rotation is None and (frm if edge == 0 else to)[axis] == edge:
            f["cullface"] = face
        faces[face] = f
    e = {"from": [r4(v) for v in frm], "to": [r4(v) for v in to], "faces": faces}
    if rotation is not None:
        e["rotation"] = rotation
    if glow is not None:
        e["shade"] = False
        e["forge_data"] = {"block_light": glow, "sky_light": glow}
    return e


def block_model(textures, elements, particle):
    return {"parent": "minecraft:block/block", "textures": dict(textures, particle=particle), "elements": elements}


# ---- Crumbling Tiles, the thin crust (D109) ------------------------------------------------------------------------
# Six slate plates over a hollow, resting on a stone ledge; dripstone hangs under them. Four crack stages (the block
# state "cracks"): the cracks between the plates widen, the middle plates sag, and the top shows more cracks.
CRUST_BOTTOM = 12.5
LEDGE_T = 1.5
# the plates as (x1, z1, x2, z2), three rows cut at different places so the joints do not line up
PLATES = [(0, 0, 9, 6), (9, 0, 16, 6), (0, 6, 5, 11), (5, 6, 16, 11), (0, 11, 10, 16), (10, 11, 16, 16)]
# how far each plate sags at stage 3 (the middle ones most)
PLATE_SAG = [0.4, 0.3, 0.6, 1.0, 0.5, 0.3]
GAP = [0.25, 0.4, 0.6, 0.85]  # the crack between two plates, by stage
# dripstone under the crust: (x, z, length)
DRIPS = [(4, 3.5, 6.5), (11.5, 4, 4.5), (6, 12, 5.5), (12.5, 12.5, 7.5), (8.5, 8.5, 3.5)]


def ledge_elements():
    t = {"north": "ledge", "south": "ledge", "east": "ledge", "west": "ledge", "up": "ledge", "down": "ledge"}
    return [
        box([0, 0, 0], [16, CRUST_BOTTOM, LEDGE_T], t),
        box([0, 0, 16 - LEDGE_T], [16, CRUST_BOTTOM, 16], t),
        box([0, 0, LEDGE_T], [LEDGE_T, CRUST_BOTTOM, 16 - LEDGE_T], t),
        box([16 - LEDGE_T, 0, LEDGE_T], [16, CRUST_BOTTOM, 16 - LEDGE_T], t),
    ]


def drip_elements():
    out = []
    for x, z, length in DRIPS:
        top = CRUST_BOTTOM
        # three tapering pieces, each a third of the length
        for w, part in ((2.5, 0.4), (1.5, 0.35), (0.75, 0.25)):
            h = length * part
            out.append(box([x - w / 2, top - h, z - w / 2], [x + w / 2, top, z + w / 2], "drip", only={"north", "south", "east", "west", "down"}))
            top -= h
    return out


def plate_elements(stage, top_key):
    out = []
    g = GAP[stage] / 2
    for (x1, z1, x2, z2), sag in zip(PLATES, PLATE_SAG):
        # a crack only on the inner edges: the outer edges meet the next tile's plates
        a = [x1 + (g if x1 > 0 else 0), CRUST_BOTTOM + 0.0, z1 + (g if z1 > 0 else 0)]
        b = [x2 - (g if x2 < 16 else 0), 16 - sag * stage / 3, z2 - (g if z2 < 16 else 0)]
        a[1] = CRUST_BOTTOM - sag * stage / 3
        out.append(box(a, b, {"up": top_key, "down": "under", "north": "edge", "south": "edge", "east": "edge", "west": "edge"}))
    return out


CRUST_TEXTURES = {"edge": "bsp_dungeons_bosses_loot:block/crumbling_tiles_edge", "under": "bsp_dungeons_bosses_loot:block/crumbling_tiles_under",
                  "ledge": "bsp_dungeons_bosses_loot:block/crumbling_tiles_ledge", "drip": "minecraft:block/dripstone_block"}


def crust_model(stage):
    textures = dict(CRUST_TEXTURES, top=f"bsp_dungeons_bosses_loot:block/crumbling_tiles_top_{stage}")
    return block_model(textures, ledge_elements() + plate_elements(stage, "top") + drip_elements(), textures["top"])


def rubble_model():
    """What falls when a tile breaks (a falling block of trap/TileRubbleBlock): the six plates broken and tumbling,
    and two snapped dripstones."""
    textures = dict(CRUST_TEXTURES, top="bsp_dungeons_bosses_loot:block/crumbling_tiles_top_3")
    t = {"up": "top", "down": "under", "north": "edge", "south": "edge", "east": "edge", "west": "edge"}
    els = [
        box([1, 9, 1], [8, 12.5, 6.5], t, rotation={"angle": 22.5, "axis": "z", "origin": [4.5, 10.5, 4]}),
        box([8.5, 10, 1.5], [15, 13.5, 6], t, rotation={"angle": -45, "axis": "x", "origin": [12, 12, 4]}),
        box([1.5, 4, 7], [6, 7.5, 11.5], t, rotation={"angle": -22.5, "axis": "x", "origin": [4, 6, 9]}),
        box([6.5, 5.5, 6.5], [15, 9, 11], t, rotation={"angle": 22.5, "axis": "x", "origin": [11, 7, 9]}),
        box([1, 0.5, 11], [9.5, 4, 15.5], t, rotation={"angle": -22.5, "axis": "z", "origin": [5, 2, 13]}),
        box([10, 1, 11.5], [15, 4.5, 15.5], t, rotation={"angle": 45, "axis": "z", "origin": [12.5, 3, 13.5]}),
        box([7, 11, 7], [9, 15, 9], "drip", rotation={"angle": 45, "axis": "x", "origin": [8, 13, 8]}),
        box([3, 12.5, 12], [4.5, 15, 13.5], "drip", rotation={"angle": -22.5, "axis": "z", "origin": [3.75, 13.5, 12.75]}),
    ]
    return block_model(textures, els, textures["top"])


# ---- Flame Vents, the iron grate (D113) ----------------------------------------------------------------------------
# A stone block with a square well (10 by 10, 5 deep), coals glowing at its bottom, an iron grate across its mouth and
# soot round the rim. The renderer (client/FlameVentRenderer) lays the ember glow over the coals before and during a
# burst; the flame column is particles.
WELL_LO, WELL_HI, WELL_FLOOR = 3, 13, 11
COALS = [(4, 4.5, 2.5), (7, 4, 2), (10.5, 5, 2.5), (5, 8, 2), (8.5, 7.5, 3), (11, 9.5, 2), (4.5, 11, 2.5), (8, 11.5, 2), (11.5, 11.5, 1.5)]


def vent_model():
    textures = {"top": "bsp_dungeons_bosses_loot:block/flame_vents_top", "side": "bsp_dungeons_bosses_loot:block/flame_vents_side",
                "well": "bsp_dungeons_bosses_loot:block/flame_vents_well", "ash": "bsp_dungeons_bosses_loot:block/flame_vents_ash",
                "coals": "bsp_dungeons_bosses_loot:block/flame_vents_coals", "grate": "bsp_dungeons_bosses_loot:block/flame_vents_grate"}
    lo, hi, fl = WELL_LO, WELL_HI, WELL_FLOOR
    outer = {"north": "side", "south": "side", "east": "side", "west": "side", "down": "side"}
    els = [
        # the base, its top the floor of the well
        box([0, 0, 0], [16, fl, 16], dict(outer, up="ash")),
        # the rim: four walls round the well, sooty inside
        box([0, fl, 0], [16, 16, lo], dict(outer, up="top", south="well"), only={"north", "east", "west", "up", "south"}),
        box([0, fl, hi], [16, 16, 16], dict(outer, up="top", north="well"), only={"south", "east", "west", "up", "north"}),
        box([0, fl, lo], [lo, 16, hi], dict(outer, up="top", east="well"), only={"west", "up", "east"}),
        box([hi, fl, lo], [16, 16, hi], dict(outer, up="top", west="well"), only={"east", "up", "west"}),
    ]
    # coals heaped on the well floor, glowing a little by themselves
    for x, z, w in COALS:
        h = 0.6 + w * 0.3
        els.append(box([x - w / 2, fl, z - w / 2], [x + w / 2, fl + h, z + w / 2], "coals", only={"up", "north", "south", "east", "west"}, glow=9))
    # the grate: five bars across the well, resting on two cross bars, both ends set into the rim
    for i in range(5):
        x = 4.5 + i * 1.75
        els.append(box([x - 0.5, 14.25, lo - 0.5], [x + 0.5, 15.25, hi + 0.5], "grate"))
    for z in (5.5, 10.5):
        els.append(box([lo - 0.5, 13.5, z - 0.5], [hi + 0.5, 14.25, z + 0.5], "grate"))
    return block_model(textures, els, textures["top"])


# ---- Watcher Statue, the owl sentinel (D108) -----------------------------------------------------------------------
# A squat stone owl gripping a carved perch, two blocks high, front to the north (the blockstate turns it). Drawn in the
# lower block's sixteenths, y 0 to 32, then cut at y 16 into the lower and upper halves' baked models:
#   - the perch: a plinth with a foot and a moulding, a lip with a worn top;
#   - bronze feet whose talons curl over the lip's front edge;
#   - the body in stacked layers, rounder at the middle, with chest feathers in four staggered rows;
#   - folded wings on both sides with three darker feather bands, their tips crossed behind over the tail.
# The head is a model of its own that client/WatcherStatueRenderer swivels and tilts about the neck at
# (8, OWL_NECK_Y, 8): the facial disc, brows, ear tufts, a bronze beak and the bronze lens rim round its one great eye.
# The iris ring and the pupil are models of their own too: the renderer turns the ring about the lens's axis and lays
# the red glow (watcher_statue_flare) over the pupil while the statue watches. The lens is at (8, 25, 3): its middle is
# WatcherStatueBlock's eye.
OWL_NECK_Y = 21.5
OWL_LENS = (8, 25, 3)
OWL_TEXTURES = {k: f"bsp_dungeons_bosses_loot:block/watcher_statue_{k}" for k in
                ("stone", "feathers", "wing", "band", "perch", "perch_top", "rim", "face", "bronze", "gold", "lens", "pupil", "glow")}


def faces_of(front=None, side=None, back=None, up=None, down=None):
    """A texture map for a north-facing part: the front is north."""
    return {"north": front, "south": back, "east": side, "west": side, "up": up, "down": down}


def owl_body():
    els = []
    # the perch
    els.append(box([0.5, 0, 0.5], [15.5, 1, 15.5], "rim"))
    els.append(box([1, 1, 1], [15, 6.5, 15], faces_of("perch", "perch", "perch")))
    els.append(box([0.75, 2, 0.75], [15.25, 3, 15.25], faces_of("rim", "rim", "rim", "rim", "rim")))
    els.append(box([0.5, 6.5, 0.5], [15.5, 8, 15.5], faces_of("rim", "rim", "rim", "perch_top", "rim")))
    # the feet and their talons, curled over the lip's front edge
    for fx in (5.5, 10.5):
        els.append(box([fx - 1.75, 8, 2.25], [fx + 1.75, 9, 5], "bronze", only={"north", "east", "west", "up"}))
        for x in (fx - 1.25, fx, fx + 1.25):
            els.append(box([x - 0.375, 8, 0.25], [x + 0.375, 8.75, 2.25], "bronze", only={"north", "east", "west", "up"}))
            els.append(box([x - 0.375, 6.25, 0], [x + 0.375, 8.75, 0.5], "bronze", only={"north", "east", "west", "down"}))
    # the body: layers, rounder at the middle; the chest is feathered, the back is plain stone
    layers = [((4, 8, 4), (12, 10, 12.5)), ((3, 10, 3.25), (13, 13, 13)), ((2.75, 13, 2.75), (13.25, 19, 13.25)),
              ((3.25, 19, 3.25), (12.75, 22, 12.75)), ((4.5, 22, 5), (11.5, 23.5, 11.5))]
    for frm, to in layers:
        els.append(box(list(frm), list(to), faces_of("feathers", "stone", "stone", "stone", "stone")))
    # chest feathers: four rows of scales standing half a sixteenth proud, each row set off from the last
    rows = [(11, 13.5, 5, 11, 3.25), (13.5, 16, 4, 12, 2.75), (16, 18.5, 4, 12, 2.75), (18.5, 21, 4.5, 11.5, 2.75)]
    for i, (y0, y1, x0, x1, front) in enumerate(rows):
        x = x0 + (1 if i % 2 else 0)
        while x + 2 <= x1 + 0.01:
            els.append(box([x + 0.1, y0, front - 0.5], [x + 1.9, y1, front], "feathers", only={"north", "east", "west", "down"}))
            x += 2
    # the folded wings, three feather bands on each, tips crossed behind over the tail
    for lo, hi, band_lo, band_hi, shoulder in ((1.5, 3.25, 1.0, 1.5, 2.0), (12.75, 14.5, 14.5, 15.0, 12.5)):
        els.append(box([lo, 9.5, 4.5], [hi, 21, 13], faces_of("band", "wing", "band", "stone", "band")))
        els.append(box([shoulder, 21, 5.5], [shoulder + 1.5, 22.5, 11.5], "wing"))
        for y0 in (11, 14, 17.5):
            els.append(box([band_lo, y0, 5], [band_hi, y0 + 1, 12.5], "band"))
    els.append(box([3.5, 8, 12.5], [7.75, 11.5, 14.25], faces_of("band", "wing", "wing", "wing", "band")))
    els.append(box([8.25, 8, 12.5], [12.5, 11.5, 14.25], faces_of("band", "wing", "wing", "wing", "band")))
    els.append(box([6, 5, 13.5], [10, 9, 15.75], faces_of("band", "wing", "wing", "band", "band")))
    return els


def owl_head():
    els = []
    els.append(box([4.5, 20, 4.5], [11.5, 21, 11.5], "stone"))
    els.append(box([3.25, 21, 4], [12.75, 27, 12], faces_of("face", "stone", "stone", "stone", "stone")))
    els.append(box([4.25, 27, 5], [11.75, 28.25, 11.25], "stone"))
    els.append(box([4.5, 21.5, 12], [11.5, 26.5, 12.75], "stone"))
    # the facial disc, half a sixteenth proud
    els.append(box([3.75, 21.25, 3.5], [12.25, 26.75, 4], faces_of("face", "face", None, "face", "face")))
    # brows in a stern V over the lens
    els.append(box([4, 27.25, 3], [8, 28.25, 4.25], "rim", rotation={"angle": 22.5, "axis": "z", "origin": [8, 27.5, 3.5]}))
    els.append(box([8, 27.25, 3], [12, 28.25, 4.25], "rim", rotation={"angle": -22.5, "axis": "z", "origin": [8, 27.5, 3.5]}))
    # ear tufts, leaning out
    for lo, angle in ((4, 22.5), (10, -22.5)):
        mid = lo + 1
        rot = {"angle": angle, "axis": "z", "origin": [mid, 27.5, 7]}
        els.append(box([lo, 27.5, 6], [lo + 2, 30, 8], faces_of("band", "stone", "stone", "stone", "stone"), rotation=rot))
        els.append(box([lo + 0.5, 30, 6.5], [lo + 1.5, 31.5, 7.5], "band", rotation=rot))
    # the beak, bronze, under the lens
    els.append(box([7.25, 20.5, 2.5], [8.75, 22.25, 3.5], "bronze"))
    els.append(box([7.5, 19.5, 2.75], [8.5, 20.5, 3.25], "bronze"))
    # the lens: dark glass sunk in a bronze rim
    lx, ly, lz = OWL_LENS
    els.append(box([lx - 2, ly - 2, lz], [lx + 2, ly + 2, 3.5], "lens", only={"north"}))
    rim = faces_of("bronze", "bronze", None, "bronze", "bronze")
    els.append(box([lx - 1.5, ly + 2, 2.75], [lx + 1.5, ly + 2.75, 3.5], rim))
    els.append(box([lx - 1.5, ly - 2.75, 2.75], [lx + 1.5, ly - 2, 3.5], rim))
    els.append(box([lx - 2.75, ly - 1.5, 2.75], [lx - 2, ly + 1.5, 3.5], rim))
    els.append(box([lx + 2, ly - 1.5, 2.75], [lx + 2.75, ly + 1.5, 3.5], rim))
    for cx, cy in ((lx - 1.75, ly + 1.75), (lx + 1.75, ly + 1.75), (lx - 1.75, ly - 1.75), (lx + 1.75, ly - 1.75)):
        els.append(box([cx - 0.5, cy - 0.5, 2.75], [cx + 0.5, cy + 0.5, 3.5], rim, rotation={"angle": 45, "axis": "z", "origin": [cx, cy, 3.125]}))
    return els


def owl_iris():
    """An open ring of six gold segments round the pupil (two of eight left out, so its turning shows)."""
    lx, ly, _ = OWL_LENS
    els = []
    for k in range(6):
        a = k * math.pi / 4
        cx, cy = lx + 1.4 * math.cos(a), ly + 1.4 * math.sin(a)
        rot = None if k % 2 == 0 else {"angle": 45 if k % 4 == 1 else -45, "axis": "z", "origin": [r4(cx), r4(cy), 2.75]}
        # a segment lies along the ring: across for the top and bottom ones, upright for the sides
        if k % 4 == 0:
            frm, to = [cx - 0.25, cy - 0.55, 2.6], [cx + 0.25, cy + 0.55, 2.9]
        elif k % 4 == 2:
            frm, to = [cx - 0.55, cy - 0.25, 2.6], [cx + 0.55, cy + 0.25, 2.9]
        else:
            frm, to = [cx - 0.55, cy - 0.25, 2.6], [cx + 0.55, cy + 0.25, 2.9]
        els.append(box(frm, to, "gold", only={"north", "east", "west", "up", "down"}, rotation=rot))
    return els


def owl_pupil():
    lx, ly, _ = OWL_LENS
    return [box([lx - 0.6, ly - 0.6, 2.55], [lx + 0.6, ly + 0.6, 2.95], "pupil", only={"north", "east", "west", "up", "down"}, glow=15)]


def owl_flare():
    """The glow laid over the pupil while the statue watches: one flat face, drawn with additive light."""
    lx, ly, _ = OWL_LENS
    return [box([lx - 1.25, ly - 1.25, 2.5], [lx + 1.25, ly + 1.25, 2.5], "glow", only={"north"})]


def default_uv(face, frm, to):
    """The UV Minecraft gives a face with none: its place on the block (BlockElement's rule)."""
    x1, y1, z1 = frm
    x2, y2, z2 = to
    return {"down": [x1, 16 - z2, x2, 16 - z1], "up": [x1, z1, x2, z2], "north": [16 - x2, 16 - y2, 16 - x1, 16 - y1],
            "south": [x1, 16 - y2, x2, 16 - y1], "west": [z1, 16 - y2, z2, 16 - y1], "east": [16 - z2, 16 - y2, 16 - z1, 16 - y1]}[face]


def uvs_inside(elements):
    """Gives every face a UV inside its texture: a part above the block (y over 16) would otherwise read the next
    texture on the atlas."""
    for e in elements:
        for face, f in e["faces"].items():
            u1, v1, u2, v2 = default_uv(face, e["from"], e["to"])
            du = -min(u1, u2) if min(u1, u2) < 0 else (16 - max(u1, u2) if max(u1, u2) > 16 else 0)
            dv = -min(v1, v2) if min(v1, v2) < 0 else (16 - max(v1, v2) if max(v1, v2) > 16 else 0)
            f["uv"] = [r4(u1 + du), r4(v1 + dv), r4(u2 + du), r4(v2 + dv)]
    return elements


def cut_at(elements, y_cut):
    """Splits elements at y_cut into the parts below and above it (the upper part moved down a block). The two cut faces
    are inside the body and are left out. A turned element may lie wholly below or above the cut, never across it."""
    lower, upper = [], []
    for e in elements:
        y1, y2 = e["from"][1], e["to"][1]
        if y2 <= y_cut:
            lower.append(e)
            continue
        if "rotation" in e and y1 < y_cut:
            raise ValueError("a rotated element crosses the cut")
        if y1 >= y_cut:
            lower_part, upper_part = None, e
        else:
            lower_part = json.loads(json.dumps(e))
            lower_part["to"][1] = y_cut
            lower_part["faces"].pop("up", None)
            lower.append(lower_part)
            upper_part = json.loads(json.dumps(e))
            upper_part["from"][1] = y_cut
            upper_part["faces"].pop("down", None)
        upper_part = json.loads(json.dumps(upper_part))
        upper_part["from"][1] = r4(upper_part["from"][1] - 16)
        upper_part["to"][1] = r4(upper_part["to"][1] - 16)
        if "rotation" in upper_part:  # a turned element wholly above the cut turns about its own point, moved down too
            upper_part["rotation"]["origin"][1] = r4(upper_part["rotation"]["origin"][1] - 16)
        for f in upper_part["faces"].values():  # the cull faces were worked out on the lower block
            f.pop("cullface", None)
        upper.append(upper_part)
    for e in lower:
        if e["to"][1] < 16:
            for f in e["faces"].values():
                if f.get("cullface") == "up":
                    f.pop("cullface")
    return lower, upper


def owl_models():
    lower, upper = cut_at(owl_body(), 16)
    whole = owl_body() + owl_head() + owl_iris() + owl_pupil()
    for e in whole:
        for f in e["faces"].values():
            f.pop("cullface", None)
    particle = OWL_TEXTURES["stone"]
    item = dict(block_model(OWL_TEXTURES, uvs_inside(whole), particle), display={
        "gui": {"rotation": [30, 225, 0], "translation": [0, -3.5, 0], "scale": [0.36, 0.36, 0.36]},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.18, 0.18, 0.18]},
        "fixed": {"rotation": [0, 0, 0], "translation": [0, -3.5, 0], "scale": [0.36, 0.36, 0.36]},
        "head": {"rotation": [0, 0, 0], "translation": [0, 6, 0], "scale": [0.5, 0.5, 0.5]},
        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 1.5, 1], "scale": [0.2, 0.2, 0.2]},
        "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.22, 0.22, 0.22]},
        "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.22, 0.22, 0.22]},
    })
    return {
        "watcher_statue_lower": block_model(OWL_TEXTURES, lower, particle),
        "watcher_statue_upper": block_model(OWL_TEXTURES, upper, particle),
        "watcher_statue_item": item,
        "watcher_statue_head": block_model(OWL_TEXTURES, uvs_inside(owl_head()), particle),
        "watcher_statue_iris": block_model(OWL_TEXTURES, uvs_inside(owl_iris()), particle),
        "watcher_statue_pupil": block_model(OWL_TEXTURES, uvs_inside(owl_pupil()), particle),
        "watcher_statue_flare": block_model(OWL_TEXTURES, uvs_inside(owl_flare()), particle),
    }


def owl_variants():
    out = {}
    for facing, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        for half in ("lower", "upper"):
            out[f"facing={facing},half={half}"] = (f"watcher_statue_{half}", y)
    return out


# ---- Pendulum Blade, the crescent axe (D110) ----------------------------------------------------------------------
# A ceiling block. The baked model is the mount: a carved stone cap and lip, two bronze cheek plates with gold rivets,
# an iron axle through them and the bronze bearing drum between, round the pivot at (8, PEND_PIVOT_Y, 8). It is drawn
# with the bearing along z (the blockstate turns it for axis=x), so the blade swings in x.
# client/PendulumBladeRenderer draws the rest, swung about the pivot: the iron arm (pendulum_blade_rod, a block long,
# three times), three bronze collars (pendulum_blade_collar) and the head (pendulum_blade_head): the bronze hub on a
# tang and the steel crescent, horns up, with its honed outer edge, a column a sixteenth wide at a time.
# The shape is PendulumBladeBlock's (its hit points follow it): the hub ARM blocks below the pivot, horns PEND_HALF
# either side and a sixteenth above the hub, the edge dipping PEND_OUTER and the inner curve PEND_INNER at the middle.
PEND_PIVOT_Y = 5
PEND_HUB_Y = 24          # the hub's middle in the head model
PEND_HALF = 14
PEND_HORN = 1
PEND_OUTER, PEND_INNER = 12, 5
PEND_COLLARS = (0.55, 1.55, 2.55)  # blocks below the pivot: PendulumBladeRenderer.COLLARS
PEND_TEXTURES = {k: f"bsp_dungeons_bosses_loot:block/pendulum_blade_{k}" for k in
                 ("stone", "cap", "lip", "bronze", "gold", "iron", "steel", "edge")}


def pend_mount():
    py = PEND_PIVOT_Y
    sides = {"north", "south", "east", "west"}
    els = [
        # the carved stone cap, set in the ceiling, and its lip
        box([0, 10, 0], [16, 16, 16], {"north": "stone", "south": "stone", "east": "stone", "west": "stone", "up": "stone", "down": "cap"}),
        box([1, 8, 1], [15, 10, 15], "lip", only=sides | {"down"}),
    ]
    # the cheek plates, rounded off below, each with two gold rivets on its outer face
    for z0, z1, outer in ((2.5, 4, 2), (12, 13.5, 14)):
        els.append(box([5, 3, z0], [11, 8, z1], "bronze", only=sides | {"down"}))
        els.append(box([6, 1.5, z0], [10, 3, z1], "bronze", only=sides | {"down"}))
        zr = (outer, z0) if outer < z0 else (z1, outer)
        for x in (5.5, 9.5):
            els.append(box([x, 6.25, zr[0]], [x + 1, 7.25, zr[1]], "gold", only=sides | {"up", "down"}))
    # the axle, through both plates, with a bronze cap at each end
    els.append(box([7, py - 1, 1.5], [9, py + 1, 14.5], "iron", only={"east", "west", "up", "down"}))
    els.append(box([6.5, py - 1.5, 1], [9.5, py + 1.5, 1.5], "bronze"))
    els.append(box([6.5, py - 1.5, 14.5], [9.5, py + 1.5, 15], "bronze"))
    # the bearing drum between the plates, octagonal in section, round the pivot
    els.append(box([6, py - 1.5, 4], [10, py + 1.5, 12], "bronze", only={"east", "west", "up", "down"}))
    els.append(box([6.5, py - 2, 4], [9.5, py + 2, 12], "bronze", only={"east", "west", "up", "down"}))
    return els


def pend_rod():
    """A block of the iron arm, hanging from its top."""
    return [box([7, 0, 7], [9, 16, 9], "iron", only={"north", "south", "east", "west"})]


def pend_collar():
    """A bronze band round the arm, its middle at y 8."""
    return [box([6.5, 7.25, 6.5], [9.5, 8.75, 9.5], "bronze")]


def pend_head(dy=0):
    """The hub on its tang and the crescent, the hub's middle at (8, PEND_HUB_Y + dy, 8)."""
    hy = PEND_HUB_Y + dy
    els = [
        box([6.5, hy + 2, 6.5], [9.5, hy + 3.5, 9.5], "bronze"),        # the collar where the arm meets the hub
        box([6, hy - 2, 6.5], [10, hy + 2, 9.5], "bronze"),             # the hub
        box([6.5, hy - 2.5, 6.75], [9.5, hy + 2.5, 9.25], "bronze"),    # rounding it off
        box([7, hy - 1, 6], [9, hy + 1, 10], "iron", only={"north", "south", "up", "down"}),  # the pin through it
        box([7, hy - 5, 7.25], [9, hy - 2, 8.75], "bronze"),            # the tang down into the steel
    ]
    def curve(c, dip):
        u = c + 0.5
        return r4(round((hy + PEND_HORN - dip * (1 - (u / PEND_HALF) ** 2)) * 4) / 4)

    for c in range(-PEND_HALF, PEND_HALF):
        outer, inner = curve(c, PEND_OUTER), curve(c, PEND_INNER)
        # the steel reaches up past the foot of the next column toward the horn, so the horns do not stand apart
        tipward = c - 1 if c < 0 else c + 1
        if -PEND_HALF <= tipward < PEND_HALF:
            inner = max(inner, curve(tipward, PEND_OUTER) + 0.5)
        x0, x1 = 8 + c, 9 + c
        # the honed edge: a sixteenth of bright steel along the outer curve, a hair thinner than the blade
        els.append(box([x0, outer, 7.6], [x1, outer + 1, 8.4], "edge"))
        if inner > outer + 1:
            els.append(box([x0, outer + 1, 7.5], [x1, inner, 8.5], "steel"))
    return els


def pend_models():
    whole = pend_mount() + [box([7, PEND_PIVOT_Y - 8, 7], [9, PEND_PIVOT_Y, 9], "iron", only={"north", "south", "east", "west"})]
    whole += [box([6.5, -0.5, 6.5], [9.5, 1, 9.5], "bronze")] + pend_head(dy=-29)
    for e in whole:
        for f in e["faces"].values():
            f.pop("cullface", None)
    particle = PEND_TEXTURES["stone"]
    item = dict(block_model(PEND_TEXTURES, uvs_inside(whole), particle), display={
        "gui": {"rotation": [30, 45, 0], "translation": [0, 3, 0], "scale": [0.42, 0.42, 0.42]},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 4, 0], "scale": [0.22, 0.22, 0.22]},
        "fixed": {"rotation": [0, 90, 0], "translation": [0, 3, 0], "scale": [0.42, 0.42, 0.42]},
        "head": {"rotation": [0, 0, 0], "translation": [0, 13, 0], "scale": [0.5, 0.5, 0.5]},
        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 2], "scale": [0.24, 0.24, 0.24]},
        "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 3, 0], "scale": [0.26, 0.26, 0.26]},
        "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 3, 0], "scale": [0.26, 0.26, 0.26]},
    })
    return {
        "pendulum_blade": block_model(PEND_TEXTURES, pend_mount(), particle),
        "pendulum_blade_item": item,
        "pendulum_blade_rod": block_model(PEND_TEXTURES, pend_rod(), particle),
        "pendulum_blade_collar": block_model(PEND_TEXTURES, pend_collar(), particle),
        "pendulum_blade_head": block_model(PEND_TEXTURES, uvs_inside(pend_head()), particle),
    }


# ---- Recall Rune, the glyph circle, and its Memory Stone, the rough standing stone (D107) ---------------------------
# The rune: a dark flagstone, its top a frame round a sunken disc a sixteenth deep (radius RUNE_DISC_R), a bronze ring of
# sixteen segments on the disc's edge, and eight violet glyphs inlaid round the disc (a cutout plane over the disc floor,
# glowing a little). client/RecallRuneRenderer draws the rest: the inner ring (recall_rune_ring), which turns slowly and
# spins up on a charge, the floating gem (recall_rune_gem), the glyphs' brighter glow through the charge
# (recall_rune_glyph_glow) and the violet column of a send. The block is a full block to stand on.
RUNE_DISC_R = 7.0
RUNE_RING_R = 6.9
RUNE_INNER_R = (3.5, 2.5)
RUNE_TEXTURES = {k: f"bsp_dungeons_bosses_loot:block/recall_rune_{k}" for k in
                 ("side", "top", "disc", "glyphs", "glyphs_glow", "bronze", "violet", "gem")}


def segment(cx, cz, length, width, y0, y1, psi, tex, glow=None):
    """A bar of the given length centred on (cx, cz), its long axis at psi degrees from +x (positive toward -z, as
    Minecraft turns a model about y). psi is a multiple of 22.5; a bar whose axis is nearer z is drawn long in z."""
    psi = ((psi + 90) % 180) - 90  # a bar is the same turned half round: -90 to 90
    if abs(psi) <= 45:
        frm, to, angle = [cx - length / 2, y0, cz - width / 2], [cx + length / 2, y1, cz + width / 2], psi
    else:
        frm, to, angle = [cx - width / 2, y0, cz - length / 2], [cx + width / 2, y1, cz + length / 2], psi - 90 if psi > 0 else psi + 90
    rot = None if angle == 0 else {"origin": [r4(cx), r4((y0 + y1) / 2), r4(cz)], "axis": "y", "angle": angle}
    return box(frm, to, tex, rotation=rot, glow=glow)


def ring_of(r, n, length, width, y0, y1, tex, skip=(), glow=None):
    """n bars round a circle of radius r about the block's middle, each along its tangent."""
    out = []
    for k in range(n):
        if k in skip:
            continue
        a = 360.0 * k / n
        cx, cz = 8 + r * math.cos(math.radians(a)), 8 - r * math.sin(math.radians(a))
        out.append(segment(cx, cz, length, width, y0, y1, a + 90, tex, glow))
    return out


def rune_block():
    t = {"north": "side", "south": "side", "east": "side", "west": "side", "down": "side"}
    els = [box([0, 0, 0], [16, 15, 16], dict(t, up="disc"))]
    # the flagstone's top, a sixteenth thick, a row at a time round the disc
    r = RUNE_DISC_R
    els.append(box([0, 15, 0], [16, 16, 1], dict(t, up="top"), only={"north", "east", "west", "up", "south"}))
    els.append(box([0, 15, 15], [16, 16, 16], dict(t, up="top"), only={"south", "east", "west", "up", "north"}))
    for z in range(1, 15):
        dz = max(abs(z - 8), abs(z + 1 - 8))
        half = math.sqrt(max(r * r - dz * dz, 0))
        x0, x1 = 8 - half, 8 + half
        if x1 - x0 < 0.5:
            els.append(box([0, 15, z], [16, 16, z + 1], dict(t, up="top"), only={"east", "west", "up"}))
            continue
        # the faces toward the disc show where the next row steps in or out
        els.append(box([0, 15, z], [r4(x0), 16, z + 1], dict(t, up="top"), only={"west", "up", "east", "north", "south"}))
        els.append(box([r4(x1), 15, z], [16, 16, z + 1], dict(t, up="top"), only={"east", "up", "west", "north", "south"}))
    # the bronze ring on the disc's edge, and the glyphs inlaid round the disc
    els += ring_of(RUNE_RING_R, 16, 2.8, 0.8, 15, 15.9, "bronze")
    els.append(box([1, 15.05, 1], [15, 15.05, 15], "glyphs", only={"up"}, glow=9))
    return els


def rune_inner_ring():
    """The inner ring the renderer turns: an open ring of violet light, a smaller open ring inside, four ticks."""
    els = ring_of(RUNE_INNER_R[0], 8, 2.9, 0.55, 15.2, 15.55, "violet", skip=(7,), glow=12)
    els += ring_of(RUNE_INNER_R[1], 8, 2.0, 0.45, 15.2, 15.5, "violet", skip=(2, 5), glow=12)
    for k in range(4):
        a = 90.0 * k + 45
        cx, cz = 8 + RUNE_INNER_R[0] * math.cos(math.radians(a)), 8 - RUNE_INNER_R[0] * math.sin(math.radians(a))
        els.append(segment(cx, cz, 1.1, 0.35, 15.2, 15.6, a, "violet", glow=12))
    return els


def rune_gem():
    """The gem floating over the disc's middle: a violet crystal, its point up and down."""
    return [
        box([7.2, 16.9, 7.2], [8.8, 18.5, 8.8], "gem", glow=14, rotation={"origin": [8, 17.7, 8], "axis": "y", "angle": 45}),
        box([7.55, 16.3, 7.55], [8.45, 19.1, 8.45], "gem", glow=14, rotation={"origin": [8, 17.7, 8], "axis": "y", "angle": 45}),
    ]


def rune_models():
    particle = RUNE_TEXTURES["top"]
    whole = rune_block() + rune_inner_ring() + rune_gem()
    for e in whole:
        for f in e["faces"].values():
            f.pop("cullface", None)
    block = dict(block_model(RUNE_TEXTURES, rune_block(), particle), render_type="minecraft:cutout")
    item = dict(block_model(RUNE_TEXTURES, uvs_inside(whole), particle), render_type="minecraft:cutout")
    return {
        "recall_rune": block,
        "recall_rune_item": item,
        "recall_rune_ring": block_model(RUNE_TEXTURES, rune_inner_ring(), particle),
        "recall_rune_gem": block_model(RUNE_TEXTURES, uvs_inside(rune_gem()), particle),
        "recall_rune_glyph_glow": block_model(RUNE_TEXTURES, [box([1, 15.1, 1], [15, 15.1, 15], "glyphs_glow", only={"up"})], particle),
    }


# The Memory Stone: a rough standing stone a block high, front to the north (the blockstate turns it): layers that
# narrow as they rise, each with its corners knocked off (a second layer turned 45 degrees), a dressed panel on the front
# with the carved spiral, above it a teal crystal in a bronze ring, moss low on its sides and pebbles round its foot.
# client/MemoryStoneRenderer lights the crystal (memory_stone_flare) and spreads a ring of light when it marks.
STONE_LAYERS = [(0, 3, 4.6, 4.1, 0.0), (3, 6, 4.2, 3.8, 0.25), (6, 9, 3.9, 3.5, -0.1), (9, 12, 3.6, 3.2, 0.15), (12, 14.4, 3.2, 2.8, 0.0), (14.4, 15.2, 2.3, 1.9, 0.1)]
STONE_CRYSTAL = (8, 12.4)
STONE_TEXTURES = {k: f"bsp_dungeons_bosses_loot:block/memory_stone_{k}" for k in
                  ("stone", "top", "spiral", "moss", "bronze", "crystal", "flare", "pebble")}


def stone_body():
    els = []
    for y0, y1, hx, hz, off in STONE_LAYERS:
        tex = {"north": "stone", "south": "stone", "east": "stone", "west": "stone", "up": "top", "down": "stone"}
        els.append(box([8 - hx + off, y0, 8 - hz], [8 + hx + off, y1, 8 + hz], tex))
        k = min(hx, hz) * 0.78  # turned 45 degrees, its corners stay behind the front panel and the crystal
        els.append(box([8 - k + off, y0, 8 - k], [8 + k + off, y1 - 0.01, 8 + k], tex, rotation={"origin": [8 + off, (y0 + y1) / 2, 8], "axis": "y", "angle": 45}))
    # the dressed panel with the spiral, standing a little proud of the rough front
    els.append(box([5, 3.5, 3.6], [11, 10.5, 6], {"north": "spiral", "east": "stone", "west": "stone", "up": "top", "down": "stone"}, only={"north", "east", "west", "up", "down"}))
    # the bronze ring round the crystal, and the crystal
    cx, cy = STONE_CRYSTAL
    for frm, to in (([cx - 1.6, cy + 1.3, 4.1], [cx + 1.6, cy + 1.8, 5.2]), ([cx - 1.6, cy - 1.8, 4.1], [cx + 1.6, cy - 1.3, 5.2]),
                    ([cx - 1.6, cy - 1.3, 4.1], [cx - 1.1, cy + 1.3, 5.2]), ([cx + 1.1, cy - 1.3, 4.1], [cx + 1.6, cy + 1.3, 5.2])):
        els.append(box(frm, to, "bronze"))
    els.append(box([cx - 1.1, cy - 1.3, 3.9], [cx + 1.1, cy + 1.3, 5.2], "crystal", glow=7))
    # moss low on the sides and back
    for frm, to in (([12.1, 1.5, 6], [12.7, 4.5, 9.5]), ([3.4, 0.5, 8], [4.0, 3, 11]), ([6, 2, 11.6], [9.5, 5, 12.2]), ([11.3, 6.5, 9], [11.9, 8, 10.5])):
        els.append(box(frm, to, "moss"))
    # pebbles round the foot
    for frm, to in (([1, 0, 2.5], [3.5, 1.4, 5]), ([12.5, 0, 11], [15, 1.2, 13.5]), ([2, 0, 11.5], [4.2, 1, 13.5]), ([12.2, 0, 2.5], [14.2, 1.3, 4.5])):
        els.append(box(frm, to, "pebble"))
    return els


def stone_flare():
    """The glow laid over the crystal when the stone marks: one flat face in front of it, drawn with additive light."""
    cx, cy = STONE_CRYSTAL
    return [box([cx - 2.2, cy - 2.4, 3.8], [cx + 2.2, cy + 2.4, 3.8], "flare", only={"north"})]


def stone_models():
    particle = STONE_TEXTURES["stone"]
    item = block_model(STONE_TEXTURES, stone_body(), particle)
    for e in item["elements"]:
        for f in e["faces"].values():
            f.pop("cullface", None)
    return {
        "memory_stone": block_model(STONE_TEXTURES, stone_body(), particle),
        "memory_stone_item": item,
        "memory_stone_flare": block_model(STONE_TEXTURES, stone_flare(), particle),
    }


def facing_variants(model):
    return {f"facing={f}": (model, y) for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}


# ---- Sealing Room, the shard-sealed doors (D112) --------------------------------------------------------------------
# A doorway is a slab of polished dark stone, a block of it per door block: drawn here with its thin side along z
# (axis=z; the blockstate turns it for axis=x), 10 sixteenths thick, with seams round every block of it, violet while
# shut. Open, the slab is drawn up into the ceiling: only the doorway's top row shows its foot, with a teal seam, and the
# rows below are empty. client/SealingDoorRenderer draws the slab falling and rising (sealing_door_body and the seams,
# tinted teal to violet), and the round seal of glyphs on the doorway's middle block, turned a quarter as it shuts
# (sealing_door_seal, drawn flat and stood up by the renderer, with its glyphs' glow).
SEAL_TEXTURES = {k: f"bsp_dungeons_bosses_loot:block/sealing_door_{k}" for k in
                 ("face", "edge", "seam_violet", "seam_teal", "seam_white", "seal", "seal_rim", "gold", "glyphs", "glyphs_glow")}
DOOR_Z = (3, 13)
SEAM_W = 0.6
SEAL_R = 12.0           # the seal's radius in sixteenths: 0.75 of a block, as the mock-up
SEAL_Y = (2.2, 13.8)    # its thickness, flat: 0.8 proud of each face of the slab once stood up


def door_body(y0=0, y1=16):
    t = {"north": "face", "south": "face", "east": "edge", "west": "edge", "up": "edge", "down": "edge"}
    return [box([0, y0, DOOR_Z[0]], [16, y1, DOOR_Z[1]], t)]


def door_seams(key, glow=None, tint=False, y0=0, y1=16, sides=("bottom", "top", "left", "right")):
    """Thin strips round the block's part of the slab, on both faces, a hair proud of them."""
    out = []
    for z, face in ((DOOR_Z[0] - 0.05, "north"), (DOOR_Z[1] + 0.05, "south")):
        strips = []
        if "bottom" in sides:
            strips.append(([0, y0, z], [16, y0 + SEAM_W, z]))
        if "top" in sides:
            strips.append(([0, y1 - SEAM_W, z], [16, y1, z]))
        if "left" in sides:
            strips.append(([0, y0 + SEAM_W, z], [SEAM_W, y1 - SEAM_W, z]))
        if "right" in sides:
            strips.append(([16 - SEAM_W, y0 + SEAM_W, z], [16, y1 - SEAM_W, z]))
        for frm, to in strips:
            e = box(frm, to, key, only={face}, glow=glow)
            if tint:
                e["faces"][face]["tintindex"] = 0
            out.append(e)
    return out


def seal_uv(x1, z1, x2, z2):
    """The seal's face texture spread over its whole width (-4 to 20 sixteenths)."""
    k = 16 / (2 * SEAL_R)
    lo = 8 - SEAL_R
    return [r4((x1 - lo) * k), r4((z1 - lo) * k), r4((x2 - lo) * k), r4((z2 - lo) * k)]


def seal_disc():
    """The seal lying flat about (8, 8, 8): a disc a row at a time, a gold ring on each face, a gold boss."""
    els = []
    y0, y1 = SEAL_Y
    n = int(SEAL_R)
    for k in range(-n, n):
        z0, z1 = 8 + k, 8 + k + 1
        dz = abs(k + 0.5)
        half = math.sqrt(max(SEAL_R * SEAL_R - dz * dz, 0))
        x0, x1 = 8 - half, 8 + half
        e = box([r4(x0), y0, z0], [r4(x1), y1, z1], {"up": "seal", "down": "seal", "north": "seal_rim", "south": "seal_rim", "east": "seal_rim", "west": "seal_rim"})
        e["faces"]["up"]["uv"] = seal_uv(x0, z0, x1, z1)
        e["faces"]["down"]["uv"] = seal_uv(x0, 16 - z1, x1, 16 - z0)
        for side in ("north", "south", "east", "west"):
            e["faces"][side]["uv"] = [0, 0, 16, 2]
        els.append(e)
    for ya, yb in ((y1, y1 + 0.5), (y0 - 0.5, y0)):
        els += ring_of(SEAL_R - 0.9, 16, 4.6, 1.0, ya, yb, "gold")
    # the gold boss in the middle, through the seal
    els.append(box([6.6, y0 - 0.8, 6.6], [9.4, y1 + 0.8, 9.4], "gold"))
    for e in els:
        for f in e["faces"].values():
            f.pop("cullface", None)
    return uvs_inside_keep(els)


def uvs_inside_keep(elements):
    """uvs_inside for the faces that have no UV yet."""
    for e in elements:
        for face, f in e["faces"].items():
            if "uv" in f:
                continue
            u1, v1, u2, v2 = default_uv(face, e["from"], e["to"])
            du = -min(u1, u2) if min(u1, u2) < 0 else (16 - max(u1, u2) if max(u1, u2) > 16 else 0)
            dv = -min(v1, v2) if min(v1, v2) < 0 else (16 - max(v1, v2) if max(v1, v2) > 16 else 0)
            f["uv"] = [r4(u1 + du), r4(v1 + dv), r4(u2 + du), r4(v2 + dv)]
    return elements


def seal_glyphs(key, lift):
    """The glyphs laid on both faces of the seal (flat), {lift} sixteenths over them."""
    lo, hi = 8 - SEAL_R, 8 + SEAL_R
    y0, y1 = SEAL_Y
    up = box([lo, y1 + lift, lo], [hi, y1 + lift, hi], key, only={"up"})
    up["faces"]["up"]["uv"] = [0, 0, 16, 16]
    down = box([lo, y0 - lift, lo], [hi, y0 - lift, hi], key, only={"down"})
    down["faces"]["down"]["uv"] = [0, 0, 16, 16]
    return [up, down]


def door_models():
    particle = SEAL_TEXTURES["face"]
    shut = door_body() + door_seams("seam_violet", glow=10)
    foot = door_body(14, 16) + door_seams("seam_teal", glow=10, y0=14, y1=16, sides=("bottom",))
    item = door_body() + door_seams("seam_teal", glow=10)
    for e in item:
        for f in e["faces"].values():
            f.pop("cullface", None)
    return {
        "sealing_door": block_model(SEAL_TEXTURES, shut, particle),
        "sealing_door_foot": block_model(SEAL_TEXTURES, foot, particle),
        "sealing_door_open": {"textures": {"particle": particle}, "elements": []},
        "sealing_door_item": block_model(SEAL_TEXTURES, item, particle),
        "sealing_door_body": block_model(SEAL_TEXTURES, door_body(), particle),
        "sealing_door_seams": block_model(SEAL_TEXTURES, door_seams("seam_white", tint=True), particle),
        "sealing_door_seal": dict(block_model(SEAL_TEXTURES, seal_disc() + seal_glyphs("glyphs", 0.02), particle), render_type="minecraft:cutout"),
        "sealing_door_seal_glow": block_model(SEAL_TEXTURES, seal_glyphs("glyphs_glow", 0.06), particle),
    }


def door_variants():
    out = {}
    for axis, y in (("z", 0), ("x", 90)):
        out[f"axis={axis},shut=true"] = ("sealing_door", y)
        out[f"axis={axis},shut=false,top=true"] = ("sealing_door_foot", y)
        out[f"axis={axis},shut=false,top=false"] = ("sealing_door_open", y)
    return out


# The plate: a floor block with a stone rim round a mosaic tile of blue, violet and teal with a bronze ring; the tile sinks
# while the room is in its cycle (pressed=true).
PLATE_TEXTURES = {k: f"bsp_dungeons_bosses_loot:block/sealing_plate_{k}" for k in ("side", "rim", "mosaic", "bronze")}


def plate_model(pressed):
    top = 14.2 if pressed else 15.0
    rim = {"north": "side", "south": "side", "east": "side", "west": "side", "up": "rim", "down": "side"}
    els = [box([0, 0, 0], [16, top, 16], dict(rim, up="mosaic"))]
    els += [box([0, top, 0], [16, 16, 1.2], rim), box([0, top, 14.8], [16, 16, 16], rim),
            box([0, top, 1.2], [1.2, 16, 14.8], rim), box([14.8, top, 1.2], [16, 16, 14.8], rim)]
    els[0]["faces"]["up"]["uv"] = [1.2, 1.2, 14.8, 14.8]
    els += ring_of(4.6, 16, 1.9, 0.6, top, top + 0.35, "bronze")
    return block_model(PLATE_TEXTURES, els, PLATE_TEXTURES["side"])


# The sand spout: a ceiling block with a square well open below; client/SandSpoutRenderer draws its four tiles
# (sand_spout_tile, a quarter, hinged at its outer corner) that crack open to pour, and the stream.
SPOUT_TEXTURES = {k: f"bsp_dungeons_bosses_loot:block/sand_spout_{k}" for k in ("stone", "bottom", "well", "tile")}
SPOUT_WELL = (3, 13)
SPOUT_DEPTH = 6


def spout_model():
    a, b = SPOUT_WELL
    d = SPOUT_DEPTH
    side = {"north": "stone", "south": "stone", "east": "stone", "west": "stone", "up": "stone", "down": "bottom"}
    well = {"north": "well", "south": "well", "east": "well", "west": "well", "down": "bottom", "up": None}
    els = [box([0, d, 0], [16, 16, 16], dict(side, down="well"))]
    els += [box([0, 0, 0], [16, d, a], dict(well, north="stone", east="stone", west="stone")),
            box([0, 0, b], [16, d, 16], dict(well, south="stone", east="stone", west="stone")),
            box([0, 0, a], [a, d, b], dict(well, west="stone")),
            box([b, 0, a], [16, d, b], dict(well, east="stone"))]
    return els


def spout_tile():
    """The north-west quarter of the tiles that close the well: the renderer turns it for the other three."""
    a = SPOUT_WELL[0]
    return [box([a, 0, a], [8, 1, 8], {"up": "well", "down": "tile", "north": "tile", "south": "tile", "east": "tile", "west": "tile"})]


def spout_models():
    item = spout_model() + spout_tile()
    for e in item:
        for f in e["faces"].values():
            f.pop("cullface", None)
    return {
        "sand_spout": block_model(SPOUT_TEXTURES, spout_model(), SPOUT_TEXTURES["stone"]),
        "sand_spout_item": block_model(SPOUT_TEXTURES, item + [
            box([8, 0, 3], [13, 1, 8], "tile"), box([3, 0, 8], [8, 1, 13], "tile"), box([8, 0, 8], [13, 1, 13], "tile")], SPOUT_TEXTURES["stone"]),
        "sand_spout_tile": block_model(SPOUT_TEXTURES, spout_tile(), SPOUT_TEXTURES["tile"]),
    }


# The lever: a wall block of dressed stone with a carved round socket on its front (north; the blockstate turns it) and a
# dull shard standing in it; pulled, the shard lies turned a quarter and glows teal (lit=true).
LEVER_TEXTURES = {k: f"bsp_dungeons_bosses_loot:block/sealing_lever_{k}" for k in ("stone", "socket", "shard", "shard_lit")}


def lever_model(lit):
    st = {"north": "stone", "south": "stone", "east": "stone", "west": "stone", "up": "stone", "down": "stone"}
    hole = {"north": "stone", "south": "stone", "east": "socket", "west": "socket", "up": "socket", "down": "socket"}
    els = [box([0, 0, 2], [16, 16, 16], dict(st, north="socket")),
           box([0, 0, 0], [16, 5, 2], dict(hole, east="stone", west="stone", down="stone")),
           box([0, 11, 0], [16, 16, 2], dict(hole, east="stone", west="stone", up="stone")),
           box([0, 5, 0], [5, 11, 2], dict(hole, west="stone", up="stone", down="stone")),
           box([11, 5, 0], [16, 11, 2], dict(hole, east="stone", up="stone", down="stone"))]
    # the socket's carved corners, which make the square hole read round
    for x0, y0 in ((5, 5), (10, 5), (5, 10), (10, 10)):
        els.append(box([x0, y0, 0.6], [x0 + 1, y0 + 1, 2], "socket"))
    key, glow = ("shard_lit", 12) if lit else ("shard", None)
    if lit:  # turned a quarter: lying across the socket
        els.append(box([5.6, 6.6, 0.4], [10.4, 9.4, 2], key, glow=glow))
        els.append(box([6.2, 7.2, -0.2], [9.8, 8.8, 1], key, glow=glow))
    else:
        els.append(box([6.6, 5.6, 0.4], [9.4, 10.4, 2], key, glow=glow))
        els.append(box([7.2, 6.2, -0.2], [8.8, 9.8, 1], key, glow=glow))
    return block_model(LEVER_TEXTURES, els, LEVER_TEXTURES["stone"])


def trap_sand_model(layers):
    return block_model({"sand": "bsp_dungeons_bosses_loot:block/trap_sand"}, [box([0, 0, 0], [16, 2 * layers, 16], "sand")], "bsp_dungeons_bosses_loot:block/trap_sand")



# ---- Mirror Shade, the silvered oval (D111) -------------------------------------------------------------------------
# A mirror two blocks high hung on a wall, front to the north and its back against the wall to the south (the
# blockstate turns it). Drawn in the lower block's sixteenths, y 0 to 32, then cut at y 16 into the halves' models:
#   - a dressed stone backing the whole height, and a carved frame standing proud round its edge;
#   - an oval of silver glass (MirrorShadeBlock.GLASS_Z, _RX, _RY), drawn a row at a time, sunk inside a gilt rim;
#   - four gold rosettes with violet hearts in the corners between the frame and the rim;
#   - a carved keystone at the top with a gold band and a violet gem that glows a little.
# client/MirrorGlassRenderer draws the rest over the glass: the clouding while the shade lives, and the ripples.
MIRROR_TEXTURES = {k: f"bsp_dungeons_bosses_loot:block/mirror_shade_{k}" for k in
                   ("stone", "frame", "back", "gold", "glass", "gem")}
MIRROR_MID_Y = 16
MIRROR_GLASS = (5.5, 12.0, 12.75)    # x and y radii, the face's z: MirrorShadeBlock.GLASS_RX, GLASS_RY, GLASS_Z
MIRROR_RIM = (6.75, 13.0, 11.25)     # the gilt rim's outer radii and its front
MIRROR_BACK_Z = 13.5                 # the backing's front face
MIRROR_FRAME_Z = 11.5                # the frame's front
MIRROR_FRAME_W = 2


def half_width(r_x, r_y, dy):
    k = 1 - (dy / r_y) ** 2
    return r_x * math.sqrt(k) if k > 0 else 0.0


def mirror_body():
    gx, gy, gz = MIRROR_GLASS
    rx, ry, rz = MIRROR_RIM
    bz, fz, fw = MIRROR_BACK_Z, MIRROR_FRAME_Z, MIRROR_FRAME_W
    els = []
    # the backing: dressed stone, its back against the wall
    els.append(box([0, 0, bz], [16, 32, 16], faces_of("stone", "frame", "back", "frame", "frame")))
    # the frame, proud of the backing, with a moulding line a half-sixteenth in
    els.append(box([0, 0, fz], [16, fw, bz], faces_of("frame", "frame", None, "frame", "frame")))
    els.append(box([0, 32 - fw, fz], [16, 32, bz], faces_of("frame", "frame", None, "frame", "frame")))
    els.append(box([0, fw, fz], [fw, 32 - fw, bz], faces_of("frame", "frame", None, None, None)))
    els.append(box([16 - fw, fw, fz], [16, 32 - fw, bz], faces_of("frame", "frame", None, None, None)))
    for frm, to in (([fw, fw, fz + 1], [16 - fw, fw + 0.5, bz]), ([fw, 32 - fw - 0.5, fz + 1], [16 - fw, 32 - fw, bz]),
                    ([fw, fw + 0.5, fz + 1], [fw + 0.5, 32 - fw - 0.5, bz]), ([16 - fw - 0.5, fw + 0.5, fz + 1], [16 - fw, 32 - fw - 0.5, bz])):
        els.append(box(frm, to, "gold", only={"north", "east", "west", "up", "down"}))
    # the oval, a row a sixteenth high at a time: the glass in the middle, the gilt rim either side (one piece where the
    # row passes above or below the glass)
    y0 = MIRROR_MID_Y - math.floor(ry)
    for y in range(y0, MIRROR_MID_Y + math.floor(ry)):
        dy = y + 0.5 - MIRROR_MID_Y
        wo, wg = half_width(rx, ry, dy), half_width(gx, gy, dy)
        wo, wg = round(wo * 4) / 4, round(wg * 4) / 4
        if wo <= 0:
            continue
        rim = faces_of("gold", "gold", None, "gold", "gold")
        if wg <= 0:
            els.append(box([8 - wo, y, rz], [8 + wo, y + 1, bz], rim))
            continue
        els.append(box([8 - wo, y, rz], [8 - wg, y + 1, bz], rim))
        els.append(box([8 + wg, y, rz], [8 + wo, y + 1, bz], rim))
        els.append(box([8 - wg, y, gz], [8 + wg, y + 1, bz], "glass", only={"north"}))
    # rosettes in the four corners: a gold square turned 45 degrees over a square of petals, a violet heart
    for cx, cy in ((3.75, 3.75), (12.25, 3.75), (3.75, 28.25), (12.25, 28.25)):
        petals = faces_of("gold", "gold", None, "gold", "gold")
        els.append(box([cx - 1, cy - 1, bz - 0.75], [cx + 1, cy + 1, bz], petals))
        els.append(box([cx - 1, cy - 1, bz - 1.1], [cx + 1, cy + 1, bz - 0.75], petals,
                       rotation={"angle": 45, "axis": "z", "origin": [cx, cy, bz - 0.9]}))
        els.append(box([cx - 0.5, cy - 0.5, bz - 1.6], [cx + 0.5, cy + 0.5, bz - 1.1], "gem", glow=6))
    # the keystone over the top of the oval, with a gold band and its violet gem
    els.append(box([6, 27, 11], [10, 32, bz], faces_of("frame", "frame", None, "frame", "frame")))
    els.append(box([6.5, 26, 11.5], [9.5, 27, bz], faces_of("frame", "frame", None, None, "frame")))
    els.append(box([5.75, 31, 10.75], [10.25, 32, 11.75], faces_of("gold", "gold", None, "gold", "gold")))
    els.append(box([7.1, 28.4, 10.25], [8.9, 30.2, 11], "gem", glow=9, rotation={"angle": 45, "axis": "z", "origin": [8, 29.3, 10.6]}))
    return els


def mirror_models():
    lower, upper = cut_at(mirror_body(), MIRROR_MID_Y)
    whole = mirror_body()
    for e in whole:
        for f in e["faces"].values():
            f.pop("cullface", None)
    particle = MIRROR_TEXTURES["frame"]
    item = dict(block_model(MIRROR_TEXTURES, uvs_inside(whole), particle), display={
        "gui": {"rotation": [15, 200, 0], "translation": [0, -3.25, 0], "scale": [0.38, 0.38, 0.38]},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.2, 0.2, 0.2]},
        "fixed": {"rotation": [0, 180, 0], "translation": [0, -3.5, 0], "scale": [0.38, 0.38, 0.38]},
        "head": {"rotation": [0, 180, 0], "translation": [0, 6, 0], "scale": [0.5, 0.5, 0.5]},
        "thirdperson_righthand": {"rotation": [75, 225, 0], "translation": [0, 1.5, 1], "scale": [0.22, 0.22, 0.22]},
        "firstperson_righthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.24, 0.24, 0.24]},
        "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.24, 0.24, 0.24]},
    })
    return {
        "mirror_shade_lower": block_model(MIRROR_TEXTURES, lower, particle),
        "mirror_shade_upper": block_model(MIRROR_TEXTURES, upper, particle),
        "mirror_shade_item": item,
    }


def mirror_variants():
    out = {}
    for facing, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        for half in ("lower", "upper"):
            out[f"facing={facing},half={half}"] = (f"mirror_shade_{half}", y)
    return out


# id: {"model" or "models" + "variants" + "item", "tool": the mineable tag}
# The other traps (D65) are added here by their own build tasks.
TRAPS = {
    "crumbling_tiles": {
        "models": {f"crumbling_tiles_{n}": crust_model(n) for n in range(4)},
        # a broken tile is not drawn (CrumblingTilesBlock gives it no render shape); its rubble is a falling block
        "variants": dict({f"broken=false,cracks={n}": f"crumbling_tiles_{n}" for n in range(4)}, **{"broken=true": "crumbling_tiles_3"}),
        "item": "crumbling_tiles_0",
        "tool": "pickaxe",
    },
    "flame_vents": {
        "model": vent_model(),
        "tool": "pickaxe",
    },
    "watcher_statue": {
        # the head, iris, pupil and flare are drawn by client/WatcherStatueRenderer (registered as extra models)
        "models": owl_models(),
        "variants": owl_variants(),
        "item": "watcher_statue_item",
        "tool": "pickaxe",
    },
    "pendulum_blade": {
        # the arm, collars and head are drawn and swung by client/PendulumBladeRenderer (registered as extra models)
        "models": pend_models(),
        "variants": {"axis=z": "pendulum_blade", "axis=x": ("pendulum_blade", 90)},
        "item": "pendulum_blade_item",
        "tool": "pickaxe",
    },
    "recall_rune": {
        # the inner ring, gem, glyph glow and column are drawn by client/RecallRuneRenderer (ring, gem, glow as extra models)
        "models": rune_models(),
        "variants": {"": "recall_rune"},
        "item": "recall_rune_item",
        "tool": "pickaxe",
    },
    "memory_stone": {
        # the crystal's glow and the ring of light are drawn by client/MemoryStoneRenderer (the flare as an extra model)
        "models": stone_models(),
        "variants": facing_variants("memory_stone"),
        "item": "memory_stone_item",
        "tool": "pickaxe",
    },
    "sealing_door": {
        # the falling and rising slab and the round seal are drawn by client/SealingDoorRenderer (extra models)
        "models": door_models(),
        "variants": door_variants(),
        "item": "sealing_door_item",
        "tool": "pickaxe",
    },
    "sealing_plate": {
        "models": {"sealing_plate": plate_model(False), "sealing_plate_pressed": plate_model(True)},
        "variants": {"pressed=false": "sealing_plate", "pressed=true": "sealing_plate_pressed"},
        "item": "sealing_plate",
        "tool": "pickaxe",
    },
    "sand_spout": {
        # the tiles and the stream are drawn by client/SandSpoutRenderer (the tile as an extra model)
        "models": spout_models(),
        "variants": {"": "sand_spout"},
        "item": "sand_spout_item",
        "tool": "pickaxe",
    },
    "sealing_lever": {
        "models": {"sealing_lever": lever_model(False), "sealing_lever_lit": lever_model(True)},
        "variants": dict({f"facing={f},lit=false": ("sealing_lever", y) for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))},
                         **{f"facing={f},lit=true": ("sealing_lever_lit", y) for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}),
        "item": "sealing_lever",
        "tool": "pickaxe",
    },
    "mirror_shade": {
        # the clouding and the ripples over the glass are drawn by client/MirrorGlassRenderer; the shade is an entity
        "models": mirror_models(),
        "variants": mirror_variants(),
        "item": "mirror_shade_item",
        "tool": "pickaxe",
    },
}

# The traps' own damage types: (id, its death message's id, the vanilla damage type tags it is in). The Pendulum Blade's
# is in none of them: armour, enchantments, effects and resistance all count against it, and a shield has nothing to
# block, as the blade's damage has no source position (PendulumBladeBlock.damageSource). Its death messages are
# tools/gen_lang.py's ("death.attack.<message id>" and ".player").
DAMAGE_TYPES = {
    "pendulum_blade": {"message_id": f"{MOD}.pendulum_blade", "exhaustion": 0.1, "scaling": "never", "tags": []},
    # a Sealing Room's sand streams (SealingRooms.damageSource): 1 a second, which armour does not lessen
    "sand_stream": {"message_id": f"{MOD}.sand_stream", "exhaustion": 0.0, "scaling": "never", "tags": ["bypasses_armor"]},
    # a Mirror Shade's shade (trap/Shade.damageSource): the copied weapon's hit; armour and shields count, no difficulty scaling
    "shade": {"message_id": f"{MOD}.shade", "exhaustion": 0.1, "scaling": "never", "tags": []},
}

PARTS = {
    "crumbling_tiles_rubble": {"model": rubble_model()},
    # what a Sealing Room fills with, eighths of a block deep like snow (TrapSandBlock): no item, no loot table
    "trap_sand": {"models": {f"trap_sand_height{2 * n}": trap_sand_model(n) for n in range(1, 9)},
                  "variants": {f"layers={n}": f"trap_sand_height{2 * n}" for n in range(1, 9)}},
}

TEST_TRAPS = {
    "test_trap": {
        "model": {"parent": "minecraft:block/cube_all", "textures": {"all": "minecraft:block/chiseled_stone_bricks"}},
        "tool": "pickaxe",
    },
}


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n")
    return path


def blockstate(name, variants=None):
    # a variant key names only the states it depends on; "" matches every state. Armed or not, a trap looks the same.
    # A variant is a model's name, or (name, y) for a model turned y degrees about the vertical.
    if variants is None:
        variants = {"": name}
    out = {}
    for k, m in variants.items():
        if isinstance(m, tuple):
            m, y = m
            out[k] = {"model": f"{MOD}:block/{m}", "y": y} if y else {"model": f"{MOD}:block/{m}"}
        else:
            out[k] = {"model": f"{MOD}:block/{m}"}
    return {"variants": out}


def loot_table(name):
    return {
        "type": "minecraft:block",
        "pools": [{
            "rolls": 1,
            "bonus_rolls": 0,
            "entries": [{"type": "minecraft:item", "name": f"{MOD}:{name}"}],
            # silk touch only; an explosion's tool is empty, so it never matches
            "conditions": [{
                "condition": "minecraft:match_tool",
                "predicate": {"enchantments": [{"enchantment": "minecraft:silk_touch", "levels": {"min": 1}}]},
            }],
        }],
    }


def models_of(name, block):
    return block["models"] if "models" in block else {name: block["model"]}


def assets(base, name, trap):
    models = models_of(name, trap)
    out = [write(base / f"assets/{MOD}/blockstates/{name}.json", blockstate(name, trap.get("variants")))]
    out += [write(base / f"assets/{MOD}/models/block/{m}.json", model) for m, model in models.items()]
    out += [
        write(base / f"assets/{MOD}/models/item/{name}.json", {"parent": f"{MOD}:block/{trap.get('item', name)}"}),
        write(base / f"data/{MOD}/loot_tables/blocks/{name}.json", loot_table(name)),
    ]
    return out


def part_assets(base, name, part):
    out = [write(base / f"assets/{MOD}/blockstates/{name}.json", blockstate(name, part.get("variants")))]
    out += [write(base / f"assets/{MOD}/models/block/{m}.json", model) for m, model in models_of(name, part).items()]
    return out


def tag_entries(names_real, names_test):
    return [f"{MOD}:{n}" for n in sorted(names_real)] + [{"id": f"{MOD}:{n}", "required": False} for n in sorted(names_test)]


def write_shared_tags():
    """The one writer of the tags the traps share with tools/gen_new_block_assets.py's blocks: create:non_movable (every
    trap, and each new block marked non_movable), create:non_breakable (each new block marked non_breakable: Create's
    drills and saws leave it) and minecraft:mineable/<tool> (a new block with no tool is in none). Both scripts call
    this, so whichever runs last, each file holds every entry."""
    import gen_new_block_assets as new_blocks  # here, not at the top: that script imports this one
    blocks = new_blocks.NEW_BLOCKS
    written = []
    non_movable = list(TRAPS) + [n for n, b in blocks.items() if b["non_movable"]]
    written.append(write(MAIN / "data/create/tags/blocks/non_movable.json", {"replace": False, "values": tag_entries(non_movable, TEST_TRAPS)}))
    non_breakable = [n for n, b in blocks.items() if b.get("non_breakable")]
    written.append(write(MAIN / "data/create/tags/blocks/non_breakable.json", {"replace": False, "values": tag_entries(non_breakable, {})}))
    tools = sorted({t["tool"] for t in list(TRAPS.values()) + list(TEST_TRAPS.values()) + list(blocks.values()) if t["tool"]})
    for tool in tools:
        real = [n for n, t in TRAPS.items() if t["tool"] == tool] + [n for n, b in blocks.items() if b["tool"] == tool]
        test = [n for n, t in TEST_TRAPS.items() if t["tool"] == tool]
        written.append(write(MAIN / f"data/minecraft/tags/blocks/mineable/{tool}.json", {"replace": False, "values": tag_entries(real, test)}))
    return written


def main():
    written = []
    for name, trap in TRAPS.items():
        written += assets(MAIN, name, trap)
    for name, part in PARTS.items():
        written += part_assets(MAIN, name, part)
    for name, trap in TEST_TRAPS.items():
        written += assets(DEV, name, trap)

    every = tag_entries(TRAPS, TEST_TRAPS)
    written.append(write(MAIN / f"data/{MOD}/tags/blocks/trap_blocks.json", {"replace": False, "values": every}))
    written += write_shared_tags()

    # the traps' damage types, and the vanilla tags any of them is in
    tags = {}
    for name, dt in DAMAGE_TYPES.items():
        body = {k: v for k, v in dt.items() if k != "tags"}
        written.append(write(MAIN / f"data/{MOD}/damage_type/{name}.json", body))
        for tag in dt["tags"]:
            tags.setdefault(tag, []).append(f"{MOD}:{name}")
    for tag, values in sorted(tags.items()):
        written.append(write(MAIN / f"data/minecraft/tags/damage_type/{tag}.json", {"replace": False, "values": values}))

    # what the Watcher Statue sees through (D138): glass of every kind, glass panes, leaves and iron bars. The forge
    # tags are optional entries, so a game without them keeps the rest.
    written.append(write(MAIN / f"data/{MOD}/tags/blocks/watcher_sees_through.json", {"replace": False, "values": [
        "#minecraft:impermeable", "#minecraft:leaves", "minecraft:iron_bars",
        {"id": "#forge:glass", "required": False}, {"id": "#forge:glass_panes", "required": False},
    ]}))

    for p in written:
        print(p.relative_to(ROOT))
    print(f"{len(TRAPS)} traps, {len(PARTS)} parts, {len(TEST_TRAPS)} dev-run test traps, {len(written)} files")


if __name__ == "__main__":
    main()
