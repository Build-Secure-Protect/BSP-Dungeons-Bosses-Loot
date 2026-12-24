#!/usr/bin/env python3
"""Writes the new blocks' data and assets (New Blocks brief, DBL-2d). Edit this script, never the output.

For each block: its blockstate, block and item models, and loot table. The tags its blocks need are written by their
one writer: create:non_movable and minecraft:mineable/<tool> are shared with the trap blocks, so
tools/gen_trap_assets.py writes them whole (write_shared_tags), reading NEW_BLOCKS from here. This script calls it at
the end, and so does gen_trap_assets.py: whichever runs, the shared tags come out the same. Their textures come from
tools/gen_new_block_textures.py and their names from tools/gen_lang.py.

The Totem Shard (D201, D205, D214 to D216, D219), look A, the riven crystal: flat blade-like shards broken off jagged at
the top, pale violet, a faint glyph inside the largest, a few crumbs of end stone at the foot. Three shapes, each its own
block (block/DungeonBlocks): a small cluster, a spike a block long and the great shard two blocks long (its base and tip
halves are the block state "part"). Each grows from the face it is set on: the models are drawn standing on a floor and
the blockstate turns them to the six facings, as vanilla's amethyst. Its loot table gives the block to a pickaxe (the
item tag minecraft:pickaxes) with silk touch only (D132's rule, D201); for the great shard only the base's table gives it
(GreatTotemShardBlock hands the base's loot to a player who breaks the tip), so a shard gives one item.

The Marked Tile (D204, D210, D212, D213, D218, D219), look A, the carved flagstone: a stone block whose top is a
flagstone a sixteenth inside the block's edge (so a floor of tiles shows the joints between them), worn at the corners
with a groove round its edge, its glyph cut through the flagstone to a channel floor 1.5 sixteenths down. The channel's
floor carries the light: dark when dim, and drawn full bright in teal, pale, red or gold when lit, half, wrong or solved.
The blockstate is multipart: the flagstone with its cut glyph by (facing, glyph), the channel's floor by (facing,
light), so 16 glyph models per stone and 5 light models shared by the four stones. The models are drawn as a floor tile
(the glyph facing up, its top to the north) and turned to the six facings so a wall tile's glyph stands upright. Its
loot table is empty (D213); it is in create:non_movable and create:non_breakable and in no mineable tag (hardness -1).

The Sealed Vault Door (D202, D206, D207, D212, D213, D219), look A, the ringed seal: nine blocks fill a 3 by 3 doorway
(block/VaultDoorBlock, the block state "part", row by row from the bottom, left to right from the corridor). Each block's
own model is only the frame round the doorway: the dark jambs with a bronze strip down the corridor face, the threshold
on the floor, and over the top row the carved lintel standing a little proud of the wall above. The two stone leaves
(sunk panels, three bronze straps with studs, hinge pins) and the seal (a stone disc, three bronze glyph rings, their
violet marks and the boss in the middle) are models no blockstate names, which client/VaultDoorRenderer draws from the
middle block, turning the rings, drawing the seal back and swinging the leaves in. The lintel's three glyphs are drawn
there too, tinted by the seal's state. The models are drawn for a door facing north (the vault to the north, the
corridor to the south) and the blockstate turns them; the geometry is the mock-up's (tools/preview/new_blocks_concepts.html,
the door's look A), in blocks from the doorway's middle. Each stone of D212 is its own block with its own models. The
item is the whole door at a third of its size. Loot table empty (D213), create:non_movable and create:non_breakable, no
mineable tag.

The Boss Altar (D203, D208, D209, D212, D213, D219), look A, the keepers' table: six blocks, three wide and two deep
(block/BossAltarBlock, the block state "part", the front row 0 to 2, the back row 3 to 5). Each block's own model is its
share of the table: the dark plinth, two stone trestles with sunk panels and top rails, the slab with a dark band under
it and the frieze's strip along its front edge, the bronze brazier with its coals in the middle (eight-sided: two of its
boxes turned 45 degrees, whole in the front middle block), and the low dark step in front, where the Legendary chest
stands (drawn by the front middle block, in the chest's block). The frieze's eight glyphs, the coals' glow and the seal's
band of glyphs are models no blockstate names, which client/BossAltarRenderer draws from the front middle block: the
glyphs dark or lit, the coals while the ember burns, the band three times round the chest, tilted and turning. The
models are drawn for an altar facing north (its front, and the step, to the north) and the blockstate turns them; the
geometry is the mock-up's (look A of the altar), in blocks. Each stone of D212 is its own block; the stone, dark stone
and bronze textures are the vault door's (the same stones and metal, D212), the frieze's accent is the altar's own. The
item is the whole altar at a third of its size. Loot table empty (D213), create:non_movable and create:non_breakable, no
mineable tag.

The Turning Plinth (D268, D272 to D274, D282, D285), look A, the drum plinth: one block whose own model (one for every
state: the top, the turn and the light are drawn by client/TurningPlinthRenderer) is the bevelled foot with its step,
worn dark corners and cut groove, the fluted eight-sided drum with two dark bands, and the bronze index tooth at the
front (south). The renderer draws, turned to the plinth's step, the stone disc in its bronze rim, the eight step glyphs
(the altar's glyph textures), and the top: the mirror (an oval silvered both sides in a bronze rim, on a bronze yoke),
the hooded keeper statue (the altar's accent stone, holding a shard), the empty socket, or the socket with the shard's
crystals (the Totem Shard's, small); and the beam's core and halo, stretched along the light's path. Models no block
can turn in eighths are drawn at rest and turned by the renderer (D273). Each stone of D212 is its own block; the stone,
dark stone and bronze are the vault door's textures. The item is the plinth with its mirror. Loot table empty (D213),
create:non_movable and create:non_breakable, no mineable tag.

The Puzzle Lever (D269, D275 to D277, D282, D285), look A, the socket lever: one block on a floor, a wall or a ceiling.
Its blockstate is multipart, every part turned by (face, facing) as vanilla's lever is (the models are a floor lever with
its front, the pips, to the south; block/PuzzleLeverBlock.xTurn and yTurn are the same turns): each stone's plate (the
bevelled stone plate with its raised top, worn dark corners, the slot cut across it between two bronze rails), the pip
cups by the lever's kind (three, two, or the pull's one), and the lit pip by (notch, light) in the Marked Tile's teal or
gold, drawn full bright (a dark lever shows only its cups). The haft (bronze, two collars, the carved knob in the altar's
accent stone) is a model no blockstate names, which client/PuzzleLeverRenderer swings to the notch. The stone, dark stone
and bronze are the vault door's, the cut the plinth's, the pips' light the Marked Tile's: no texture of its own. The item
is the three-way lever upright. Loot table empty (D213), create:non_movable and create:non_breakable, no mineable tag.

The Puzzle Piece (D270, D278 to D280, D282, D285), look A, carved stone: one block whose own model gives only its
particles (one for every state); client/PuzzlePieceRenderer draws the whole piece, since it lifts, arcs, turns and turns
over, and its marks roll per copy (D280). The models it draws, each standing on its spot's floor about the block's
middle with its front to the south: a weight of each value 1 to 8 (a bevelled stone block as high as the mock-up's
0.16 + 0.03 a measure, worn dark corners, the bronze pips of its value on its front, a bronze lifting ring on two lugs);
the shard's carved cradle and its crystals (the Totem Shard's, small, full bright); a cut stone's dark tablet and one
raised cell (the altar's accent stone under a stone cap), which the renderer sets at each of its 4 by 4 cells, the first
cell a shade lighter (all accent, D421); a cut stone set in a socket (D419, look A of the fitting stones' mock-up page),
one carved block face per cell for each of the 16 sets of outline edges, and the thin line of the tiles' light along
each edge (teal and gold, full bright), made against a wall to the north and turned by the renderer; the cast
piece's bronze ingot and its cut glyph (16, one texture each); a mould plate in its bronze frame and one dark hole, set at
each of its 5 by 5 cells; and the lift's teal halo (the Marked Tile's light, full bright). The stone, dark stone and
bronze are the vault door's, the accent the altar's; the glyphs are this piece's own textures. The item is a weight of
5. Loot table empty (D213), create:non_movable and create:non_breakable, no mineable tag.

The Libation Basin (D271, D281, D282, D285), look A, the carved font: one block whose blockstate is multipart, every part
turned by its facing (the models face south: the pouring lip and the notches at the front). The font by size (3 to 12,
one model per size and stone): a square stone font, its rim standing proud with four worn dark corners, its bowl as deep
as its size (a measure a pixel below the rim) with a dark floor and a cut line inside the back wall for each measure,
the pouring lip at the front with a cut groove, and on the face a cut notch and a dark gem cup per measure. The gems lit
by (size, notch, light) while the water reaches them, in the Marked Tile's teal or gold, drawn full bright (shared by the
four stones). The water's surface (vanilla's still water, tinted by client/LibationBasinRenderer) and the chosen rim's
glow are models no blockstate names, which the renderer draws. The stone and dark stone are the vault door's, the cut
the plinth's, the gems' light the Marked Tile's: no texture of its own. The item is a basin of 8. Loot table empty
(D213), create:non_movable and create:non_breakable, no mineable tag.

  python3 tools/gen_new_block_assets.py
"""
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import gen_trap_assets as ta  # noqa: E402

MOD = ta.MOD
MAIN = ta.MAIN

# ---- Totem Shard: the riven crystal (D205) ------------------------------------------------------------------------
# Each crystal of a shape as on the mock-up (tools/preview/new_blocks_concepts.html, SHAPES): height, width, lean,
# turn, x, z, in blocks, standing on the floor of the block with its middle at x, z from the block's middle. A blade's
# thickness is a third of its width.
SHARD_SHAPES = {
    "cluster": [(0.34, 0.16, 0.25, 0.3, -0.12, 0.08), (0.44, 0.18, -0.18, 1.9, 0.1, -0.05), (0.26, 0.13, 0.4, 3.6, 0.04, 0.2)],
    "spike": [(0.92, 0.3, 0.08, 0.4, 0, 0), (0.4, 0.16, 0.5, 2.2, 0.18, 0.12), (0.3, 0.13, -0.5, 4.1, -0.16, -0.1)],
    "great": [(1.85, 0.5, 0.06, 0.5, 0, 0), (0.9, 0.26, 0.42, 2.4, 0.26, 0.16), (0.62, 0.2, -0.45, 4.3, -0.24, -0.14),
              (0.34, 0.14, 0.7, 1.2, 0.3, -0.28), (0.28, 0.12, -0.7, 5.4, -0.3, 0.26)],
}
# A blade's outline, cut into boxes: (left, right) across its width as fractions of it from the middle, (bottom, top) as
# fractions of its height, and how thick against the blade. The body, then two jagged prongs with a notch between.
BLADE_PARTS = [
    (-0.5, 0.5, 0.0, 0.58, 1.0),
    (-0.45, 0.44, 0.58, 0.72, 0.92),
    (-0.36, -0.04, 0.72, 0.9, 0.8),     # the left prong, the taller
    (-0.28, -0.12, 0.9, 1.0, 0.7),
    (0.04, 0.34, 0.72, 0.86, 0.8),      # the right prong
    (0.1, 0.22, 0.86, 0.94, 0.7),
]
SHARD_GLOW = 12      # the blades' own light, drawn unshaded (the mock-up's emissive crystal)
GLYPH_GLOW = 15
CRUMBS = 3           # crumbs of end stone round the foot (the mock-up's dark pebbles)
SHARD_TEXTURES = {
    "crystal": f"{MOD}:block/totem_shard",
    "glyph": f"{MOD}:block/totem_shard_glyph",
    "crumb": "minecraft:block/end_stone",
}


def snap_angle(rad):
    """A JSON model turns an element by -45, -22.5, 0, 22.5 or 45 degrees only: the nearest of those."""
    deg = math.degrees(rad)
    return max(-45.0, min(45.0, round(deg / 22.5) * 22.5))


def blade(h, w, lean, turn, x, z, glyph):
    """One crystal as boxes, in sixteenths. Its width runs along x or z, whichever its turn is nearer; the tallest
    (barely leaning) blades stand upright and turn about the vertical instead, so they show their face at a slant. A
    leaning blade leans outward, in its own plane. A blade over a block high is cut at y 16 into whole boxes on each
    side, so the great shard's two halves split cleanly (gen_trap_assets.cut_at)."""
    H, W = h * 16, w * 16
    cx, cz = 8 + x * 16, 8 + z * 16
    along_x = math.cos(turn) ** 2 >= 0.5
    upright = abs(lean) < 0.15
    if upright:
        angle = snap_angle(turn if abs(turn) <= math.pi / 2 else turn - math.copysign(math.pi, turn))
        angle = max(-22.5, min(22.5, angle))
        rotation = {"angle": angle, "axis": "y", "origin": [ta.r4(cx), 0, ta.r4(cz)]} if angle else None
    else:
        a = 22.5 if abs(lean) < 0.55 else 45.0
        outward = (x if along_x else z) or lean
        if along_x:  # about z: a positive angle tips the top toward -x
            rotation = {"angle": -math.copysign(a, outward), "axis": "z", "origin": [ta.r4(cx), 0, ta.r4(cz)]}
        else:        # about x: a positive angle tips the top toward +z
            rotation = {"angle": math.copysign(a, outward), "axis": "x", "origin": [ta.r4(cx), 0, ta.r4(cz)]}
    T = W / 3
    els = []
    for left, right, bottom, top, thick in BLADE_PARTS:
        y1, y2, t = bottom * H, top * H, T * thick
        c = cx if along_x else cz
        u1, u2 = c + left * W, c + right * W
        o = cz if along_x else cx
        spans = [(y1, y2)]
        if y1 < 16 < y2:
            spans = [(y1, 16), (16, y2)]
        for k, (a1, a2) in enumerate(spans):
            if along_x:
                frm, to = [u1, a1, o - t / 2], [u2, a2, o + t / 2]
            else:
                frm, to = [o - t / 2, a1, u1], [o + t / 2, a2, u2]
            faces = {"west", "east", "north", "south", "up", "down"}
            if len(spans) == 2:  # the cut faces are inside the blade
                faces.discard("up" if k == 0 else "down")
            els.append(ta.box(frm, to, "crystal", only=faces, glow=SHARD_GLOW, rotation=dict(rotation, origin=list(rotation["origin"])) if rotation else None))
    if glyph:
        # the glyph inside the blade: a plane just before each broad face, centred four tenths up, seven tenths wide
        size, mid = 0.7 * W, 0.42 * H
        front = T / 2 + 0.05
        uv = [0, 0, 16, 16]
        for side in (-1, 1):
            if along_x:
                zf = cz + side * front
                frm, to = [cx - size / 2, mid - size / 2, zf], [cx + size / 2, mid + size / 2, zf]
                face = "south" if side > 0 else "north"
            else:
                xf = cx + side * front
                frm, to = [xf, mid - size / 2, cz - size / 2], [xf, mid + size / 2, cz + size / 2]
                face = "east" if side > 0 else "west"
            e = ta.box(frm, to, "glyph", only={face}, glow=GLYPH_GLOW, rotation=dict(rotation, origin=list(rotation["origin"])) if rotation else None)
            e["faces"][face]["uv"] = uv
            els.append(e)
    return els


def crumbs():
    """A few crumbs of end stone round the foot."""
    out = []
    for k in range(CRUMBS):
        a = k * 2.1
        x, z = 8 + math.cos(a) * 4.5, 8 + math.sin(a) * 4.5
        out.append(ta.box([x - 1.1, 0, z - 1.1], [x + 1.1, 1.3, z + 1.1], "crumb", only={"west", "east", "north", "south", "up"},
                          rotation={"angle": 22.5 if k % 2 else -22.5, "axis": "y", "origin": [ta.r4(x), 0, ta.r4(z)]}))
    return out


def shard_elements(shape):
    els = []
    for k, (h, w, lean, turn, x, z) in enumerate(SHARD_SHAPES[shape]):
        els += blade(h, w, lean, turn, x, z, glyph=(k == 0 and h > 0.6))
    return els + crumbs()


def shard_model(elements):
    m = ta.block_model(SHARD_TEXTURES, elements, SHARD_TEXTURES["crystal"])
    m["render_type"] = "minecraft:cutout"  # the glyph's clear ground
    m["ambientocclusion"] = False
    return m


ITEM_DISPLAY = {
    "gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.625, 0.625, 0.625]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
    "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.5, 0.5, 0.5]},
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
    "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4]},
    "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4]},
}
GREAT_ITEM_DISPLAY = {
    "gui": {"rotation": [30, 225, 0], "translation": [0, -3.5, 0], "scale": [0.4, 0.4, 0.4]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.18, 0.18, 0.18]},
    "fixed": {"rotation": [0, 0, 0], "translation": [0, -3.5, 0], "scale": [0.4, 0.4, 0.4]},
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 1.5, 1], "scale": [0.25, 0.25, 0.25]},
    "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, -1, 0], "scale": [0.28, 0.28, 0.28]},
    "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, -1, 0], "scale": [0.28, 0.28, 0.28]},
}

# the six facings as vanilla's amethyst: the model stands on a floor (facing up) and is turned
FACING_ROTATIONS = {"up": (0, 0), "down": (180, 0), "north": (90, 0), "south": (90, 180), "east": (90, 90), "west": (90, 270)}


def facing_variants(model, extra=""):
    return {f"facing={f}{extra}": (model, x, y) for f, (x, y) in FACING_ROTATIONS.items()}


def shard_models_one(shape, name):
    els = shard_elements(shape)
    item = dict(shard_model(ta.uvs_inside(shard_elements(shape))), display=ITEM_DISPLAY)
    for e in item["elements"]:
        for f in e["faces"].values():
            f.pop("cullface", None)
    return {name: shard_model(els), f"{name}_item": item}


def great_models():
    lower, upper = ta.cut_at(shard_elements("great"), 16)
    whole = shard_elements("great")
    for e in whole:
        for f in e["faces"].values():
            f.pop("cullface", None)
    item = dict(shard_model(ta.uvs_inside(whole)), display=GREAT_ITEM_DISPLAY)
    return {"great_totem_shard_base": shard_model(lower), "great_totem_shard_tip": shard_model(upper), "great_totem_shard_item": item}


def loot_table(name, only_state=None):
    """The block, to a pickaxe with silk touch only (D132, D201). An explosion's and a piston's tool is empty and a
    broken support's too, so they never match. only_state: the block state the block must be in to give it."""
    conditions = [{
        "condition": "minecraft:match_tool",
        "predicate": {"tag": "minecraft:pickaxes", "enchantments": [{"enchantment": "minecraft:silk_touch", "levels": {"min": 1}}]},
    }]
    if only_state:
        conditions.append({"condition": "minecraft:block_state_property", "block": f"{MOD}:{name}", "properties": only_state})
    return {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "bonus_rolls": 0, "entries": [{"type": "minecraft:item", "name": f"{MOD}:{name}"}], "conditions": conditions}],
    }


# ---- Marked Tile: the carved flagstone (D204) ----------------------------------------------------------------------
TILE_STONES = {"marked_tile": "temple", "blackstone_marked_tile": "blackstone", "basalt_marked_tile": "basalt", "end_stone_marked_tile": "end_stone"}
TILE_GLYPHS = 16
TILE_LIGHTS = ("dim", "lit", "half", "wrong", "solved")
TILE_SLAB_BOTTOM = 14     # the flagstone's underside: the body below it is a full block's width
TILE_INSET = 0.5          # the flagstone stands this far inside the block's edge
TILE_CHANNEL_Y = 14.5     # the floor of the cut glyph
TILE_GLOW = 15            # the lit channel, drawn full bright
# the floor model turned to each facing; the glyph's top (north on the floor) stays up on a wall
TILE_ROTATIONS = {"up": (0, 0), "down": (180, 0), "north": (270, 180), "south": (270, 0), "east": (270, 270), "west": (270, 90)}


def tile_tex(name):
    return f"{MOD}:block/marked_tile/{name}"


def tile_cut_elements():
    """The body and the flagstone with its cut glyph (the cut is holes in the flagstone's top texture, #cut)."""
    i, j = TILE_INSET, 16 - TILE_INSET
    body = ta.box([0, 0, 0], [16, TILE_SLAB_BOTTOM, 16], {"down": "side", "up": "top", "north": "side", "south": "side", "east": "side", "west": "side"})
    for face in ("north", "south", "east", "west"):
        body["faces"][face]["uv"] = [0, 16 - TILE_SLAB_BOTTOM, 16, 16]
    slab = ta.box([i, TILE_SLAB_BOTTOM, i], [j, 16, j], {"down": None, "up": "cut", "north": "side", "south": "side", "east": "side", "west": "side"})
    slab["faces"]["up"]["uv"] = [0, 0, 16, 16]
    slab["faces"]["up"]["cullface"] = "up"
    for face in ("north", "south", "east", "west"):
        slab["faces"][face]["uv"] = [i, 0, j, 16 - TILE_SLAB_BOTTOM]
    return [body, slab]


def tile_channel_elements(glow):
    """The floor of the cut: seen only through the glyph's holes."""
    e = ta.box([1, TILE_CHANNEL_Y, 1], [15, TILE_CHANNEL_Y, 15], "light", only={"up"}, glow=TILE_GLOW if glow else None)
    e["faces"]["up"]["uv"] = [1, 1, 15, 15]
    e["faces"]["up"].pop("cullface", None)
    return [e]


def tile_parent(elements, textures):
    m = {"parent": "minecraft:block/block", "render_type": "minecraft:cutout", "textures": textures, "elements": elements}
    return m


def tile_models():
    """Every Marked Tile model: two parents for the flagstone and the channel, the 16 glyphs of each stone, the five
    lights (shared by every stone) and each stone's item (glyph 0, lit)."""
    models = {
        "marked_tile/cut": tile_parent(tile_cut_elements(), {"particle": "#side"}),
        "marked_tile/channel_dim": tile_parent(tile_channel_elements(False), {"particle": "#light"}),
        "marked_tile/channel_glow": tile_parent(tile_channel_elements(True), {"particle": "#light"}),
    }
    for light in TILE_LIGHTS:
        parent = "channel_dim" if light == "dim" else "channel_glow"
        models[f"marked_tile/light_{light}"] = {"parent": f"{MOD}:block/marked_tile/{parent}", "textures": {"light": tile_tex(f"light_{light}")}}
    for stone in TILE_STONES.values():
        sides = {"side": tile_tex(f"{stone}_side"), "top": tile_tex(f"{stone}_top")}
        for g in range(TILE_GLYPHS):
            models[f"marked_tile/{stone}_glyph_{g}"] = {"parent": f"{MOD}:block/marked_tile/cut", "textures": dict(sides, cut=tile_tex(f"{stone}_glyph_{g}"))}
        item = tile_parent(tile_cut_elements() + tile_channel_elements(True), dict(sides, cut=tile_tex(f"{stone}_glyph_0"), light=tile_tex("light_lit"), particle="#side"))
        models[f"marked_tile/{stone}_item"] = item
    return models


def tile_blockstate(stone):
    parts = []
    for facing, (x, y) in TILE_ROTATIONS.items():
        turn = {k: v for k, v in (("x", x), ("y", y)) if v}
        for g in range(TILE_GLYPHS):
            parts.append({"when": {"facing": facing, "glyph": str(g)}, "apply": dict({"model": f"{MOD}:block/marked_tile/{stone}_glyph_{g}"}, **turn)})
        for light in TILE_LIGHTS:
            parts.append({"when": {"facing": facing, "light": light}, "apply": dict({"model": f"{MOD}:block/marked_tile/light_{light}"}, **turn)})
    return {"multipart": parts}


# never an item in survival (D213): nothing drops, even to silk touch
EMPTY_LOOT = {"type": "minecraft:block", "pools": []}
# the Marked Tile's models are shared by its four blocks: written once
SHARED_MODELS = tile_models()


def tile_block(name):
    stone = TILE_STONES[name]
    return {
        "models": {},
        "blockstate": tile_blockstate(stone),
        "item": f"marked_tile/{stone}_item",
        "loot": EMPTY_LOOT,
        "tool": None,
        "non_movable": True,
        "non_breakable": True,
    }


# ---- Sealed Vault Door: the ringed seal (D202) ---------------------------------------------------------------------
DOOR_STONES = {"sealed_vault_door": "temple", "blackstone_sealed_vault_door": "blackstone",
               "basalt_sealed_vault_door": "basalt", "end_stone_sealed_vault_door": "end_stone"}
# the blockstate's turn for each facing (the models face north: the vault north, the corridor south)
DOOR_TURNS = {"north": 0, "east": 90, "south": 180, "west": 270}
# the seal: its middle in the master block (blocks), the rings' radii, how many marks each carries, the quad's width
SEAL_MIDDLE = (0.5, 0.55, 0.76)
SEAL_RINGS = (0.64, 0.46, 0.28)
SEAL_MARKS = (6, 5, 4)
SEAL_QUAD = 1.4
# the leaves' hinges, left (s = 1) and right (s = -1), as x in the master block: client/VaultDoorRenderer.HINGE_X
DOOR_HINGE = 1.36
LINTEL_GLYPHS = (4, 5, 6)   # the mock-up's GLYPHS[(i + 5) % 8] for i = -1, 0, 1, left to right from the corridor


def door_tex(name):
    return f"{MOD}:block/vault_door/{name}"


def mock_box(w, h, d, x, y, z, tex):
    """The mock-up's bx(): a box w by h by d (along its x, y, z) round (x, y, z), its x the door's front (the corridor)
    and z across the doorway, y up from the doorway's floor. Returned in the master block's frame, in blocks: X across
    (west to east), Y up from the master's floor, Z toward the corridor (south)."""
    cx, cy, cz = 0.5 - z, y - 1, 0.5 + x
    return {"frm": [cx - d / 2, cy - h / 2, cz - w / 2], "to": [cx + d / 2, cy + h / 2, cz + w / 2], "tex": tex}


def door_frame():
    """The frame round the doorway, in the master's frame: the jambs, the threshold and the lintel (with its two dark
    bands). Every box is opaque stone, dark stone or bronze."""
    boxes = []
    for s in (-1, 1):
        boxes.append(mock_box(0.96, 3, 0.1, 0, 1.5, s * 1.45, "dark"))
        boxes.append(mock_box(0.1, 3, 0.06, 0.45, 1.5, s * 1.42, "bronze"))
    boxes.append(mock_box(0.96, 0.06, 2.9, 0, 0.03, 0, "dark"))
    boxes.append(mock_box(0.08, 1, 3.2, 0.54, 3.5, 0, "stone"))
    boxes.append(mock_box(0.1, 0.1, 3.2, 0.55, 3.08, 0, "dark"))
    boxes.append(mock_box(0.1, 0.1, 3.2, 0.55, 3.92, 0, "dark"))
    return boxes


def px_box(b, dx=0.0, dy=0.0, dz=0.0, scale=16.0, only=None, cut=()):
    """A box (in blocks) as a model element in sixteenths, moved by (dx, dy, dz) blocks first. cut: the faces on a
    clipping plane, left out (they lie inside the whole piece)."""
    frm = [(b["frm"][0] + dx) * scale, (b["frm"][1] + dy) * scale, (b["frm"][2] + dz) * scale]
    to = [(b["to"][0] + dx) * scale, (b["to"][1] + dy) * scale, (b["to"][2] + dz) * scale]
    faces = {f for f in ("north", "south", "east", "west", "up", "down") if f not in cut}
    if only is not None:
        faces &= set(only)
    e = ta.box(frm, to, b["tex"], only=faces)
    for f in e["faces"].values():
        f.pop("cullface", None)  # nothing next to a door hides any of it: the door's blocks never occlude
    return e


def clip(b, axis, lo, hi):
    """The part of box b between lo and hi along axis (0 x, 1 y), with the faces on the cut planes named; None if empty."""
    a0, a1 = b["frm"][axis], b["to"][axis]
    n0, n1 = max(a0, lo), min(a1, hi)
    if n1 - n0 <= 1e-6:
        return None
    out = {"frm": list(b["frm"]), "to": list(b["to"]), "tex": b["tex"], "cut": set(b.get("cut", ()))}
    out["frm"][axis], out["to"][axis] = n0, n1
    names = (("west", "east"), ("down", "up"))[axis]
    if n0 > a0 + 1e-6:
        out["cut"].add(names[0])
    if n1 < a1 - 1e-6:
        out["cut"].add(names[1])
    return out


def door_part_elements(part):
    """The frame's pieces in one block of the doorway: the jambs in the side columns, the threshold in the bottom row,
    the lintel (standing over the doorway) in the top row, its ends running into the wall from the side columns; each
    cut at the block's sides."""
    col, row = part % 3 - 1, part // 3
    lo, hi = (-9.0 if col < 0 else col), (9.0 if col > 0 else col + 1)
    els = []
    for b in door_frame():
        if b["frm"][1] >= 2 - 1e-6:  # the lintel, over the top row
            piece = clip(b, 0, lo, hi) if row == 2 else None
        else:
            piece = clip(b, 0, col, col + 1)
            piece = clip(piece, 1, row - 1, row) if piece else None
        if piece:
            els.append(px_box(piece, dx=-col, dy=-(row - 1), cut=piece["cut"]))
    return fit(els)


def fit(elements):
    """Cuts every element at each whole block (16 sixteenths) it crosses, leaving out the faces on the cuts, and gives
    each face the UV of its place in its own block: no face then reads past its texture, however large the element."""
    out = []
    for e in elements:
        pieces = [e]
        for axis, (lo_face, hi_face) in enumerate((("west", "east"), ("down", "up"), ("north", "south"))):
            nxt = []
            for q in pieces:
                a0, a1 = q["from"][axis], q["to"][axis]
                cuts = [a0] + [16 * k for k in range(int(a0 // 16) + 1, int(-(-a1 // 16))) if a0 < 16 * k < a1] + [a1]
                for i in range(len(cuts) - 1):
                    r = {"from": list(q["from"]), "to": list(q["to"]), "faces": {k: dict(v) for k, v in q["faces"].items()}}
                    r["from"][axis], r["to"][axis] = cuts[i], cuts[i + 1]
                    if i > 0:
                        r["faces"].pop(lo_face, None)
                    if i < len(cuts) - 2:
                        r["faces"].pop(hi_face, None)
                    if q["from"][axis] == q["to"][axis]:
                        r["from"][axis] = r["to"][axis] = a0
                    nxt.append(r)
            pieces = nxt
        for q in pieces:
            shift = [16 * ((q["from"][a] + q["to"][a]) / 2 // 16) for a in range(3)]
            frm = [q["from"][a] - shift[a] for a in range(3)]
            to = [q["to"][a] - shift[a] for a in range(3)]
            for face, f in q["faces"].items():
                if "uv" not in f:
                    f["uv"] = [ta.r4(v) for v in ta.default_uv(face, frm, to)]
            q["from"] = [ta.r4(v) for v in q["from"]]
            q["to"] = [ta.r4(v) for v in q["to"]]
            if q["faces"]:
                out.append(q)
    return out


def leaf_boxes(s):
    """A leaf (s = 1 the left, hinged on the west; s = -1 the right) shut, in the master's frame: the stone leaf, the
    sunk panels and their dark frames, three bronze straps with five studs each, two hinge pins."""
    lx = s * 0.68  # the leaf's middle across the doorway (the mock-up's L group)
    boxes = [mock_box(0.34, 2.94, 1.34, 0, 1.5, lx, "stone")]
    for y in (0.8, 2.25):
        boxes.append(mock_box(0.03, 1.05, 0.95, 0.18, y, lx, "dark"))
        boxes.append(mock_box(0.03, 0.85, 0.75, 0.2, y, lx, "stone"))
    for y in (0.32, 1.55, 2.75):
        boxes.append(mock_box(0.05, 0.14, 1.34, 0.19, y, lx, "bronze"))
        for k in range(-2, 3):
            boxes.append(mock_box(0.07, 0.07, 0.07, 0.22, y, lx + k * 0.27, "bronze"))
    for y in (0.6, 2.4):
        boxes.append(mock_box(0.12, 0.25, 0.12, 0, y, s * DOOR_HINGE, "bronze"))
    return boxes


def flat_quad(cx, cy, z, size, tex, scale=16.0, dx=0.0, dy=0.0, dz=0.0):
    """A square facing the corridor (south), its middle at (cx, cy) and at depth z, in blocks; the whole texture on it."""
    h = size / 2
    frm = [(cx - h + dx) * scale, (cy - h + dy) * scale, (z + dz) * scale]
    to = [(cx + h + dx) * scale, (cy + h + dy) * scale, (z + dz) * scale]
    e = ta.box(frm, to, tex, only={"south"})
    e["faces"]["south"]["uv"] = [0, 0, 16, 16]
    e["faces"]["south"].pop("cullface", None)
    return e


def door_textures(stone):
    return {"stone": door_tex(f"{stone}_stone"), "dark": door_tex(f"{stone}_dark"), "bronze": door_tex("bronze")}


def door_model(textures, elements, particle, render_type=None):
    m = {"parent": "minecraft:block/block", "textures": dict(textures, particle=particle), "elements": elements}
    if render_type:
        m["render_type"] = render_type
    return m


DOOR_ITEM_DISPLAY = dict(ITEM_DISPLAY, gui={"rotation": [15, 200, 0], "translation": [0, 0, 0], "scale": [0.6, 0.6, 0.6]},
                         fixed={"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [0.5, 0.5, 0.5]})


def door_item_elements():
    """The whole door shut, the doorway's 3 blocks squeezed into one: the frame, both leaves, the seal's disc and rings."""
    third = 16.0 / 3
    els = [px_box(b, dx=1, dy=1, dz=-0.5 + 1.5, scale=third) for b in door_frame() + leaf_boxes(1) + leaf_boxes(-1)]
    mx, my, mz = SEAL_MIDDLE
    els.append(flat_quad(mx, my, mz - 0.01, SEAL_QUAD, "disc", scale=third, dx=1, dy=1, dz=1))
    for i in range(len(SEAL_RINGS)):
        els.append(flat_quad(mx, my, mz + 0.045, SEAL_QUAD, f"ring_{i}", scale=third, dx=1, dy=1, dz=1))
    return fit(els)


def door_models():
    """Every Sealed Vault Door model: the nine frame parents and each stone's nine parts and item; the renderer's
    leaves and seal disc for each stone, and the rings, their marks and the lintel's glyphs (shared)."""
    models = {}
    for part in range(9):
        models[f"vault_door/part_{part}"] = {"parent": "minecraft:block/block", "textures": {"particle": "#stone"}, "elements": door_part_elements(part)}
    for stone in DOOR_STONES.values():
        tex = door_textures(stone)
        for part in range(9):
            models[f"vault_door/{stone}_part_{part}"] = {"parent": f"{MOD}:block/vault_door/part_{part}", "textures": tex}
        for side, s in (("left", 1), ("right", -1)):
            models[f"vault_door/{stone}_leaf_{side}"] = door_model(tex, fit([px_box(b) for b in leaf_boxes(s)]), tex["stone"])
        disc = flat_quad(0.5, 0.5, 0.5 - 0.01, SEAL_QUAD, "disc")
        models[f"vault_door/{stone}_seal_disc"] = door_model({"disc": door_tex(f"{stone}_disc")}, [disc], door_tex(f"{stone}_disc"), "minecraft:cutout")
        item_tex = dict(tex, disc=door_tex(f"{stone}_disc"), **{f"ring_{i}": door_tex(f"ring_{i}") for i in range(len(SEAL_RINGS))})
        models[f"vault_door/{stone}_item"] = dict(door_model(item_tex, door_item_elements(), tex["stone"], "minecraft:cutout"), display=DOOR_ITEM_DISPLAY)
    for i in range(len(SEAL_RINGS)):
        models[f"vault_door/ring_{i}"] = door_model({"ring": door_tex(f"ring_{i}")}, [flat_quad(0.5, 0.5, 0.5 + 0.045, SEAL_QUAD, "ring")], door_tex(f"ring_{i}"), "minecraft:cutout")
        marks = [flat_quad(0.5, 0.5, 0.5 + 0.065, SEAL_QUAD, "marks")]
        if i == len(SEAL_RINGS) - 1:  # the boss in the seal's middle, glowing with the marks
            boss = ta.box([6.4, 6.4, 8.32 - 1.6], [9.6, 9.6, 8.32 + 1.6], "glow")
            for f in boss["faces"].values():
                f.pop("cullface", None)
            marks += fit([boss])
        models[f"vault_door/ring_{i}_marks"] = door_model({"marks": door_tex(f"ring_{i}_marks"), "glow": door_tex("glow")}, marks, door_tex("glow"), "minecraft:cutout")
    # the lintel's three glyphs, the middle one at the master's middle; the renderer lifts them two blocks
    glyphs = [flat_quad(0.5 - i * 0.95, 0.5, 1.1, 0.5, f"g{i + 1}") for i in (-1, 0, 1)]
    models["vault_door/lintel_glyphs"] = door_model({f"g{k}": door_tex(f"glyph_{g}") for k, g in enumerate(LINTEL_GLYPHS)}, glyphs, door_tex("glow"), "minecraft:cutout")
    return models


def door_variants(stone):
    out = {}
    for facing, y in DOOR_TURNS.items():
        for part in range(9):
            for open_ in ("false", "true"):
                out[f"facing={facing},open={open_},part={part}"] = (f"vault_door/{stone}_part_{part}", 0, y)
    return out


DOOR_MODELS = door_models()


def door_block(name):
    stone = DOOR_STONES[name]
    return {
        "models": {},
        "variants": door_variants(stone),
        "item": f"vault_door/{stone}_item",
        "loot": EMPTY_LOOT,
        "tool": None,
        "non_movable": True,
        "non_breakable": True,
    }


# ---- Boss Altar: the keepers' table (D203) -------------------------------------------------------------------------
ALTAR_STONES = {"boss_altar": "temple", "blackstone_boss_altar": "blackstone",
                "basalt_boss_altar": "basalt", "end_stone_boss_altar": "end_stone"}
# the frieze's eight glyphs on the slab's front edge: their middles across the altar (the mock-up's z), height and size
FRIEZE_Z = tuple(-1.23 + i * 0.35 for i in range(8))
FRIEZE_Y = 1.02
FRIEZE_SIZE = 0.13
FRIEZE_FRONT = 0.12        # the strip's front face, as Z in the master's frame
# the brazier's middle in the master's frame (on the line between the front and back rows) and its coals
BRAZIER = (0.5, 1.0)
COALS = [(math.cos(k * 2.1) * 0.17, math.sin(k * 2.1) * 0.17) for k in range(7)]
# the seal's bands (client/BossAltarRenderer draws one model three times): radius, segments of the ring, glyphs on it
BAND_RADIUS = 0.66
BAND_SEGMENTS = 16
BAND_TUBE = 0.05
BAND_GLYPH = 0.14


def altar_tex(name):
    return f"{MOD}:block/boss_altar/{name}"


def altar_box(w, h, d, x, y, z, tex):
    """The mock-up's bx() for the altar: a box w (along its x, toward the altar's front) by h by d (along its z, across)
    round (x, y, z), x 0 the line between the front and back rows, z 0 the middle column's middle. Returned in the
    master's frame, in blocks, for an altar facing north: X across (west to east), Y up, Z toward the back (south); the
    master is X 0..1, Z 0..1, the back row Z 1..2, the step (the chest's block) Z -1..0."""
    cx, cz = 0.5 + z, 1 - x
    return {"frm": [cx - d / 2, y - h / 2, cz - w / 2], "to": [cx + d / 2, y + h / 2, cz + w / 2], "tex": tex}


def altar_boxes():
    """The keepers' table, axis-aligned: the plinth and the front step, two trestles with their sunk panels and top rails,
    the slab with a dark band under it, the frieze's strip, the brazier's foot and rim, the coals."""
    b = [altar_box(2.1, 0.1, 3.1, 0.1, 0.05, 0, "dark"),
         altar_box(1.05, 0.12, 1.2, 1.5, 0.06, 0, "dark")]
    for s in (-1, 1):
        b.append(altar_box(1.3, 0.82, 0.6, 0, 0.51, s * 1.05, "stone"))
        b.append(altar_box(0.03, 0.55, 0.4, 0.66, 0.5, s * 1.05, "dark"))
        b.append(altar_box(0.03, 0.4, 0.26, 0.67, 0.5, s * 1.05, "accent"))
        b.append(altar_box(1.3, 0.22, 0.28, 0, 0.81, s * 0.79, "stone"))
    b.append(altar_box(1.7, 0.2, 3.0, 0, 1.02, 0, "stone"))
    b.append(altar_box(1.74, 0.05, 3.04, 0, 0.9, 0, "dark"))
    b.append(altar_box(0.04, 0.16, 2.9, 0.86, FRIEZE_Y, 0, "accent"))
    # the brazier's bowl: an eight-sided foot and body (the turned halves are altar_turned), a square rim round the coals
    bx, bz = BRAZIER
    mx, mz = bz - 1, bx - 0.5  # the mock-up's x, z of the brazier's middle
    b.append(altar_box(0.5, 0.06, 0.5, -mx, 1.15, mz, "bronze"))
    b.append(altar_box(0.72, 0.16, 0.72, -mx, 1.26, mz, "bronze"))
    for k in (-1, 1):
        b.append(altar_box(0.06, 0.06, 0.84, -mx + k * 0.39, 1.37, mz, "bronze"))
        b.append(altar_box(0.72, 0.06, 0.06, -mx, 1.37, mz + k * 0.39, "bronze"))
    for cx, cz in COALS:
        b.append(altar_box(0.11, 0.09, 0.11, -mx + cx, 1.385, mz + cz, "coal"))
    return b


def altar_turned():
    """The brazier's turned halves: its foot and body again, turned 45 degrees about the brazier's middle, so the bowl has
    eight sides. In the master's frame, in blocks, with the turn's origin."""
    bx, bz = BRAZIER
    out = []
    for size, y0, y1 in ((0.5, 1.12, 1.18), (0.72, 1.18, 1.34)):
        h = size / 2
        out.append({"frm": [bx - h, y0, bz - h], "to": [bx + h, y1, bz + h], "tex": "bronze", "origin": [bx, (y0 + y1) / 2, bz]})
    return out


def own_uv(e):
    """Gives each face of a small element the UV of its own size from the texture's corner (it never crosses 16)."""
    (x1, y1, z1), (x2, y2, z2) = e["from"], e["to"]
    sizes = {"north": (x2 - x1, y2 - y1), "south": (x2 - x1, y2 - y1), "east": (z2 - z1, y2 - y1), "west": (z2 - z1, y2 - y1),
             "up": (x2 - x1, z2 - z1), "down": (x2 - x1, z2 - z1)}
    for face, f in e["faces"].items():
        u, v = sizes[face]
        f["uv"] = [0, 0, ta.r4(min(16.0, u)), ta.r4(min(16.0, v))]
    return e


def turned_element(b, dx=0.0, dz=0.0, scale=16.0, dy=0.0):
    """A turned box as a model element (45 degrees about y), moved by (dx, dy, dz) blocks first."""
    frm = [(b["frm"][0] + dx) * scale, (b["frm"][1] + dy) * scale, (b["frm"][2] + dz) * scale]
    to = [(b["to"][0] + dx) * scale, (b["to"][1] + dy) * scale, (b["to"][2] + dz) * scale]
    origin = [ta.r4((b["origin"][0] + dx) * scale), ta.r4((b["origin"][1] + dy) * scale), ta.r4((b["origin"][2] + dz) * scale)]
    e = ta.box(frm, to, b["tex"], rotation={"angle": 45, "axis": "y", "origin": origin})
    return own_uv(e)


def altar_part_elements(part):
    """The altar's pieces in one block: every box cut at the block's sides (the outer columns and rows keep what stands
    past the altar's edge: the plinth's lip, the front step), the brazier's turned halves whole in the master."""
    col, row = part % 3 - 1, part // 3
    xlo, xhi = (-9.0 if col < 0 else col), (9.0 if col > 0 else col + 1)
    zlo, zhi = (-1.0 if row == 0 else row), (9.0 if row == 1 else row + 1)
    els = []
    for b in altar_boxes():
        piece = clip(b, 0, xlo, xhi)
        piece = clip_z(piece, zlo, zhi) if piece else None
        if piece:
            els.append(px_box(piece, dx=-col, dz=-row, cut=piece["cut"]))
    out = fit(els)
    if part == 1:
        out += [turned_element(b) for b in altar_turned()]
    return out


def clip_z(b, lo, hi):
    """As clip, along z (the faces on the cut planes are north and south)."""
    a0, a1 = b["frm"][2], b["to"][2]
    n0, n1 = max(a0, lo), min(a1, hi)
    if n1 - n0 <= 1e-6:
        return None
    out = {"frm": list(b["frm"]), "to": list(b["to"]), "tex": b["tex"], "cut": set(b.get("cut", ()))}
    out["frm"][2], out["to"][2] = n0, n1
    if n0 > a0 + 1e-6:
        out["cut"].add("north")
    if n1 < a1 - 1e-6:
        out["cut"].add("south")
    return out


def altar_textures(stone):
    return {"stone": door_tex(f"{stone}_stone"), "dark": door_tex(f"{stone}_dark"), "bronze": door_tex("bronze"),
            "accent": altar_tex(f"{stone}_accent"), "coal": altar_tex("coal")}


def glyph_quad(cx, cy, z, size, tex):
    """A square facing north (the altar's front), its middle at (cx, cy) and at depth z in the master's frame, in blocks."""
    h = size / 2
    e = ta.box([(cx - h) * 16, (cy - h) * 16, z * 16], [(cx + h) * 16, (cy + h) * 16, z * 16], tex, only={"north"})
    e["faces"]["north"]["uv"] = [0, 0, 16, 16]
    e["faces"]["north"].pop("cullface", None)
    return e


def band_elements():
    """One of the seal's bands, about the middle of a block (client/BossAltarRenderer moves it to the chest, tilts and
    turns it): a ring of BAND_SEGMENTS straight pieces of light, and eight glyphs standing on it, facing out (both faces)."""
    els = []
    c = 8.0
    r = BAND_RADIUS * 16
    t = BAND_TUBE * 16 / 2
    seg = 2 * r * math.tan(math.pi / BAND_SEGMENTS) / 2 + 0.05
    for k in range(BAND_SEGMENTS):
        theta = 2 * math.pi * k / BAND_SEGMENTS
        px, pz = c + r * math.cos(theta), c + r * math.sin(theta)
        phi = math.degrees(theta) + 90  # the tangent's angle in (x, z)
        # a box along x is turned to angle -a by a turn of a about y (Minecraft's turn); along z to 90 - a
        a_x = (((-phi) + 90) % 180) - 90
        a_z = (((90 - phi) + 90) % 180) - 90
        if abs(a_x) <= 45 + 1e-6:
            frm, to, a = [px - seg, c - t, pz - t], [px + seg, c + t, pz + t], a_x
        else:
            frm, to, a = [px - t, c - t, pz - seg], [px + t, c + t, pz + seg], a_z
        rot = None if abs(a) < 1e-6 else {"angle": ta.r4(snap_band(a)), "axis": "y", "origin": [ta.r4(px), c, ta.r4(pz)]}
        e = ta.box(frm, to, "glow", rotation=rot)
        for f in e["faces"].values():
            f.pop("cullface", None)
        els.append(own_uv(e))
    g = BAND_GLYPH * 16 / 2
    for k in range(8):
        theta = 2 * math.pi * (k + 0.5) / 8
        px, pz = c + (r + t + 0.15) * math.cos(theta), c + (r + t + 0.15) * math.sin(theta)
        # the glyph's face looks out along theta: a flat box thin along x faces along -a after a turn of a
        a_x = (((-math.degrees(theta)) + 90) % 180) - 90
        a_z = (((90 - math.degrees(theta)) + 90) % 180) - 90
        if abs(a_x) <= 45 + 1e-6:
            frm, to, a, faces = [px, c - g, pz - g], [px, c + g, pz + g], a_x, {"east", "west"}
        else:
            frm, to, a, faces = [px - g, c - g, pz], [px + g, c + g, pz], a_z, {"north", "south"}
        rot = None if abs(a) < 1e-6 else {"angle": ta.r4(snap_band(a)), "axis": "y", "origin": [ta.r4(px), c, ta.r4(pz)]}
        e = ta.box(frm, to, f"g{k}", only=faces, rotation=rot)
        for f in e["faces"].values():
            f.pop("cullface", None)
            f["uv"] = [0, 0, 16, 16]
        els.append(e)
    return els


def snap_band(a):
    """Minecraft turns an element only by -45, -22.5, 0, 22.5 or 45 degrees."""
    allowed = (-45.0, -22.5, 0.0, 22.5, 45.0)
    best = min(allowed, key=lambda v: abs(v - a))
    assert abs(best - a) < 1e-6, f"the band's turn {a} is not one Minecraft draws"
    return best


ALTAR_ITEM_DISPLAY = dict(ITEM_DISPLAY, gui={"rotation": [25, 210, 0], "translation": [0, 1, 0], "scale": [0.9, 0.9, 0.9]},
                          fixed={"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [0.8, 0.8, 0.8]})


def altar_item_elements():
    """The whole altar at a third of its size: the three blocks across and the step and two rows in one block."""
    third = 16.0 / 3
    els = [px_box(b, dx=1, dz=1, scale=third) for b in altar_boxes()]
    out = fit(els) + [turned_element(b, dx=1, dz=1, scale=third) for b in altar_turned()]
    return out


def altar_models():
    """Every Boss Altar model: the six part parents, each stone's six parts and item; shared, the renderer's frieze
    glyphs (one model each, in place), the coals' glow and the seal's band."""
    models = {}
    for part in range(6):
        models[f"boss_altar/part_{part}"] = {"parent": "minecraft:block/block", "textures": {"particle": "#stone"}, "elements": altar_part_elements(part)}
    for stone in ALTAR_STONES.values():
        tex = altar_textures(stone)
        for part in range(6):
            models[f"boss_altar/{stone}_part_{part}"] = {"parent": f"{MOD}:block/boss_altar/part_{part}", "textures": tex}
        models[f"boss_altar/{stone}_item"] = dict(door_model(tex, altar_item_elements(), tex["stone"]), display=ALTAR_ITEM_DISPLAY)
    for i, z in enumerate(FRIEZE_Z):
        quad = glyph_quad(0.5 + z, FRIEZE_Y, FRIEZE_FRONT - 0.004, FRIEZE_SIZE, "glyph")
        models[f"boss_altar/frieze_{i}"] = door_model({"glyph": altar_tex(f"glyph_{i}")}, [quad], altar_tex(f"glyph_{i}"), "minecraft:cutout")
    glow = []
    bx, bz = BRAZIER
    for cx, cz in COALS:
        b = {"frm": [bx + cx - 0.06, 1.335, bz + cz - 0.06], "to": [bx + cx + 0.06, 1.435, bz + cz + 0.06], "tex": "glow"}
        glow.append(px_box(b))
    models["boss_altar/coals_glow"] = door_model({"glow": altar_tex("glow")}, fit(glow), altar_tex("glow"), "minecraft:cutout")
    models["boss_altar/seal_band"] = door_model(dict({"glow": altar_tex("glow")}, **{f"g{k}": altar_tex(f"glyph_{k}") for k in range(8)}),
                                                band_elements(), altar_tex("glow"), "minecraft:cutout")
    return models


def altar_variants(stone):
    out = {}
    for facing, y in DOOR_TURNS.items():
        for part in range(6):
            for lit in ("false", "true"):
                out[f"facing={facing},lit={lit},part={part}"] = (f"boss_altar/{stone}_part_{part}", 0, y)
    return out


ALTAR_MODELS = altar_models()


def altar_block(name):
    stone = ALTAR_STONES[name]
    return {
        "models": {},
        "variants": altar_variants(stone),
        "item": f"boss_altar/{stone}_item",
        "loot": EMPTY_LOOT,
        "tool": None,
        "non_movable": True,
        "non_breakable": True,
    }


# ---- Turning Plinth: the drum plinth (D268) ------------------------------------------------------------------------
PLINTH_STONES = {"turning_plinth": "temple", "blackstone_turning_plinth": "blackstone",
                 "basalt_turning_plinth": "basalt", "end_stone_turning_plinth": "end_stone"}
# the mock-up's drum plinth (tools/preview/puzzle_set_concepts.html, the plinth's look A), in sixteenths, the front (the
# bronze index tooth) to the south: the drum's half width, the disc's bottom and the top's floor (where the top stands)
DRUM = 5.44
DISC_Y = 7.68
TOP_Y = 8.9
STEP_GLYPH_R = 4.6        # the step glyphs' middles from the disc's middle
STEP_GLYPH = 2.4          # their size
MIRROR_Y = 14.16          # the mirror's middle, where the light runs: block/TurningPlinthBlock.BEAM_Y is this over 16
MIRROR_RX, MIRROR_RY = 3.84, 4.68
MIRROR_BANDS = 7
# the shard's crystals in their socket: height, width, lean, turn, x, z in blocks (as SHARD_SHAPES)
PLINTH_SHARD = [(0.3, 0.1, 0.08, 0.4, 0, 0), (0.18, 0.07, 0.5, 2.2, 0.05, 0.03), (0.15, 0.06, -0.5, 4.1, -0.04, -0.03)]


def plinth_tex(name):
    return f"{MOD}:block/turning_plinth/{name}"


def pbox(frm, to, tex, angle=None, origin=(8, 8, 8), only=None, glow=None):
    """A box in sixteenths, turned about y by angle (one Minecraft draws) round origin; each face given its own size's UV."""
    rot = {"angle": angle, "axis": "y", "origin": list(origin)} if angle else None
    return own_uv(ta.box(frm, to, tex, only=only, glow=glow, rotation=rot))


def polygon(h, y0, y1, tex, sides=8, only=None):
    """A drum of 8 or 16 sides with inner half width h about the block's middle: squares turned 45 (and 22.5) degrees."""
    angles = (None, 45.0) if sides == 8 else (None, 22.5, 45.0, -22.5)
    return [pbox([8 - h, y0, 8 - h], [8 + h, y1, 8 + h], tex, angle=a, origin=(8, (y0 + y1) / 2, 8), only=only) for a in angles]


def loose(elements):
    """No face of a drawn part is hidden by a neighbour."""
    for e in elements:
        for f in e["faces"].values():
            f.pop("cullface", None)
    return elements


def plinth_base_elements():
    """The foot, its step with worn dark corners and a cut groove, the fluted drum with two dark bands, the index tooth."""
    els = [ta.box([0.32, 0, 0.32], [15.68, 1.92, 15.68], "stone"), pbox([0.96, 1.92, 0.96], [15.04, 2.72, 15.04], "stone")]
    els[0] = own_uv(els[0])
    for x in (0.86, 13.54):
        for z in (0.86, 13.54):
            els.append(pbox([x, 2.0, z], [x + 1.6, 2.8, z + 1.6], "dark"))
    for z in (1.6, 14.08):
        els.append(pbox([1.76, 2.72, z], [14.24, 2.88, z + 0.32], "cut", only={"up", "north", "south", "east", "west"}))
        els.append(pbox([z, 2.72, 1.76], [z + 0.32, 2.88, 14.24], "cut", only={"up", "north", "south", "east", "west"}))
    els += polygon(DRUM, 2.72, DISC_Y, "stone")
    for y in (3.0, 6.84):
        els += polygon(DRUM + 0.16, y, y + 0.4, "dark")
    for angle in (None, 45.0):
        for flute in ([7.6, 3.84, 8 + DRUM - 0.24], [8 + DRUM - 0.24, 3.84, 7.6], [7.6, 3.84, 8 - DRUM - 0.12], [8 - DRUM - 0.12, 3.84, 7.6]):
            x, y, z = flute
            w = (0.8, 2.56, 0.36) if flute[2] != 7.6 else (0.36, 2.56, 0.8)
            els.append(pbox([x, y, z], [x + w[0], y + w[1], z + w[2]], "cut", angle=angle, origin=(8, 5.12, 8)))
    els.append(pbox([7.6, 7.0, 13.9], [8.4, 8.6, 14.7], "bronze"))
    els.append(pbox([7.75, 8.6, 14.0], [8.25, 9.2, 14.5], "bronze"))
    return els


def plinth_disc_elements():
    """The turning disc: stone under a bronze rim, the stone's top a little higher inside the rim."""
    return loose(polygon(6.24, DISC_Y, 7.9, "stone", 16) + polygon(6.4, 7.9, 8.85, "bronze", 16) + polygon(5.9, 7.9, TOP_Y, "stone", 16))


def step_glyph_elements():
    """A step glyph lying on the disc at the front (south); the renderer turns it to its place."""
    e = ta.box([8 - STEP_GLYPH / 2, TOP_Y + 0.02, 8 + STEP_GLYPH_R - STEP_GLYPH / 2], [8 + STEP_GLYPH / 2, TOP_Y + 0.02, 8 + STEP_GLYPH_R + STEP_GLYPH / 2], "glyph", only={"up"})
    e["faces"]["up"]["uv"] = [0, 0, 16, 16]
    e["faces"]["up"]["rotation"] = 180  # the glyph's top outward, toward the index when it is lit
    return loose([e])


def oval(rx, ry, z0, z1, tex):
    """The mirror's oval, standing across the disc (its plane east and west), as bands of boxes."""
    els = []
    h = 2 * ry / MIRROR_BANDS
    for i in range(MIRROR_BANDS):
        y0 = MIRROR_Y - ry + i * h
        mid = y0 + h / 2 - MIRROR_Y
        w = rx * math.sqrt(max(0.0, 1 - (mid / ry) ** 2))
        els.append(pbox([8 - w, y0, z0], [8 + w, y0 + h, z1], tex))
    return els


def mirror_elements():
    """The mirror in its bronze yoke (look A): a bar across the disc, two posts with caps, pins at the pivot, the oval
    glass silvered both sides in a bronze rim with six studs."""
    els = [pbox([2.72, TOP_Y, 7.28], [13.28, 9.7, 8.72], "bronze")]
    for x0 in (3.2, 12.0):
        els.append(pbox([x0, 9.22, 7.52], [x0 + 0.8, 16.26, 8.48], "bronze"))
        els.append(pbox([x0 - 0.16, 16.26, 7.36], [x0 + 0.96, 17.0, 8.64], "bronze"))
    els.append(pbox([4.0, MIRROR_Y - 0.48, 7.6], [4.6, MIRROR_Y + 0.48, 8.4], "bronze"))
    els.append(pbox([11.4, MIRROR_Y - 0.48, 7.6], [12.0, MIRROR_Y + 0.48, 8.4], "bronze"))
    els += oval(MIRROR_RX + 0.4, MIRROR_RY + 0.4, 7.85, 8.15, "bronze")
    els += oval(MIRROR_RX, MIRROR_RY, 7.75, 8.25, "silver")
    for k in range(6):
        a = k / 6 * 2 * math.pi
        x, y = 8 + math.cos(a) * (MIRROR_RX + 0.2), MIRROR_Y + math.sin(a) * (MIRROR_RY + 0.2)
        els.append(pbox([x - 0.3, y - 0.3, 7.7], [x + 0.3, y + 0.3, 8.3], "bronze"))
    return loose(els)


def statue_elements():
    """The hooded keeper (look A) on a stone base: a robe narrowing up, shoulders, a hood, the dark face, two arms and the
    shard it holds (its own light)."""
    els = [pbox([5.6, TOP_Y, 5.6], [10.4, 9.7, 10.4], "stone"),
           pbox([5.6, 9.7, 5.6], [10.4, 11.3, 10.4], "accent"),
           pbox([6.1, 11.3, 6.1], [9.9, 12.9, 9.9], "accent"),
           pbox([6.55, 12.9, 6.55], [9.45, 14.0, 9.45], "accent"),
           pbox([5.84, 14.0, 6.24], [10.16, 15.9, 9.76], "accent"),
           pbox([6.56, 15.6, 6.4], [9.44, 17.2, 9.6], "accent"),
           pbox([7.1, 17.2, 7.0], [8.9, 18.3, 9.0], "accent"),
           pbox([7.2, 15.7, 9.3], [8.8, 16.9, 9.7], "cut"),
           pbox([6.6, 13.6, 8.3], [7.7, 14.4, 10.2], "accent"),
           pbox([8.3, 13.6, 8.3], [9.4, 14.4, 10.2], "accent"),
           pbox([7.6, 13.8, 10.0], [8.4, 15.6, 10.8], "crystal", glow=SHARD_GLOW)]
    return loose(els)


def socket_elements():
    """The empty socket: a stone cup, its bronze rim, the dark hollow."""
    return loose(polygon(2.56, TOP_Y, 10.4, "stone") + polygon(2.72, 10.4, 10.9, "bronze") + polygon(1.8, 10.9, 10.96, "cut", only={"up"}))


def shard_crystal_elements():
    """The shard's crystals in the socket (the riven crystal of D205, small), standing on the hollow."""
    els = []
    for h, w, lean, turn, x, z in PLINTH_SHARD:
        for e in blade(h, w, lean, turn, x, z, glyph=False):
            e["from"][1] = ta.r4(e["from"][1] + 10.9)
            e["to"][1] = ta.r4(e["to"][1] + 10.9)
            if "rotation" in e:
                e["rotation"]["origin"][1] = ta.r4(e["rotation"]["origin"][1] + 10.9)
            els.append(e)
    return loose(els)


def beam_elements(half):
    """A piece of the beam a block long, along z from 0 to 16 about x and y 8 (the renderer stretches and turns it)."""
    return loose([pbox([8 - half, 8 - half, 0], [8 + half, 8 + half, 16], "glow")])


def plinth_textures(stone):
    return {"stone": door_tex(f"{stone}_stone"), "dark": door_tex(f"{stone}_dark"), "bronze": door_tex("bronze"), "cut": plinth_tex("cut")}


PLINTH_ITEM_DISPLAY = dict(ITEM_DISPLAY, gui={"rotation": [30, 225, 0], "translation": [0, -1.5, 0], "scale": [0.5, 0.5, 0.5]},
                           fixed={"rotation": [0, 0, 0], "translation": [0, -1.5, 0], "scale": [0.45, 0.45, 0.45]})


def plinth_models():
    """Every Turning Plinth model: each stone's base (the block's own), disc, statue, socket and item; shared, the eight
    step glyphs, the mirror, the shard's crystals and the beam's core and halo, which the renderer draws."""
    models = {"turning_plinth/base": {"parent": "minecraft:block/block", "textures": {"particle": "#stone"}, "elements": plinth_base_elements()}}
    for stone in PLINTH_STONES.values():
        tex = plinth_textures(stone)
        models[f"turning_plinth/{stone}_base"] = {"parent": f"{MOD}:block/turning_plinth/base", "textures": tex}
        models[f"turning_plinth/{stone}_disc"] = door_model(tex, plinth_disc_elements(), tex["stone"])
        models[f"turning_plinth/{stone}_statue"] = door_model(dict(tex, accent=altar_tex(f"{stone}_accent"), crystal=SHARD_TEXTURES["crystal"]),
                                                              statue_elements(), tex["stone"])
        models[f"turning_plinth/{stone}_socket"] = door_model(tex, socket_elements(), tex["stone"])
        item_els = loose(plinth_base_elements()) + plinth_disc_elements() + mirror_elements()
        models[f"turning_plinth/{stone}_item"] = dict(door_model(dict(tex, silver=plinth_tex("silver")), item_els, tex["stone"]), display=PLINTH_ITEM_DISPLAY)
    for k in range(8):
        models[f"turning_plinth/step_glyph_{k}"] = door_model({"glyph": altar_tex(f"glyph_{k}")}, step_glyph_elements(), altar_tex(f"glyph_{k}"), "minecraft:cutout")
    models["turning_plinth/mirror"] = door_model({"bronze": door_tex("bronze"), "silver": plinth_tex("silver")}, mirror_elements(), plinth_tex("silver"))
    crystal = shard_model(shard_crystal_elements())
    crystal["textures"] = dict(SHARD_TEXTURES)
    crystal["textures"]["particle"] = SHARD_TEXTURES["crystal"]
    models["turning_plinth/shard_crystal"] = crystal
    models["turning_plinth/beam_core"] = door_model({"glow": altar_tex("glow")}, beam_elements(0.5), altar_tex("glow"))
    models["turning_plinth/beam_halo"] = door_model({"glow": altar_tex("glow")}, beam_elements(1.3), altar_tex("glow"))
    return models


PLINTH_MODELS = plinth_models()


def plinth_block(name):
    stone = PLINTH_STONES[name]
    return {
        "models": {},
        "variants": {"": (f"turning_plinth/{stone}_base", 0, 0)},
        "item": f"turning_plinth/{stone}_item",
        "loot": EMPTY_LOOT,
        "tool": None,
        "non_movable": True,
        "non_breakable": True,
    }


# ---- Puzzle Lever: the socket lever (D269) -------------------------------------------------------------------------
LEVER_STONES = {"puzzle_lever": "temple", "blackstone_puzzle_lever": "blackstone",
                "basalt_puzzle_lever": "basalt", "end_stone_puzzle_lever": "end_stone"}
# the mock-up's socket lever (tools/preview/puzzle_set_concepts.html, the lever's look A), in sixteenths, as a floor lever
# with its front (the pips) to the south: the plate's top, the slot's middle (z), the pips' row (z) and their x by notch
LEVER_TOP = 2.88
LEVER_SLOT_Z = 7.36
LEVER_PIP_Z = 11.84
LEVER_PIP_X = {"left": 8 - 3.52, "both": 8.0, "right": 8 + 3.52}
# which pips a lever of each kind has (the mock-up: a two-way lever has no middle pip, a pull only the right one)
LEVER_CUPS = {"three": ("left", "both", "right"), "two": ("left", "right"), "pull": ("right",)}
# the haft's pivot in the slot: client/PuzzleLeverRenderer.PIVOT_Y and PIVOT_Z are these over 16
LEVER_PIVOT = (8.0, 0.96, LEVER_SLOT_Z)
# the blockstate's turns, as block/PuzzleLeverBlock.xTurn and yTurn: about x by face, then about y by facing (a ceiling's
# a half turn more), so the front (the pips) faces the block state's facing and a wall lever's pips sit under its slot
LEVER_X = {"floor": 0, "wall": 270, "ceiling": 180}
LEVER_Y = {"south": 0, "west": 90, "north": 180, "east": 270}


def lever_turn(face, facing):
    y = LEVER_Y[facing]
    if face == "ceiling":
        y = (y + 180) % 360
    return {k: v for k, v in (("x", LEVER_X[face]), ("y", y)) if v}


def lever_plate_elements():
    """The bevelled stone plate and its raised top, four worn dark corners, the slot cut across it between two bronze rails."""
    els = [pbox([1.6, 0, 1.6], [14.4, 2.24, 14.4], "stone"), pbox([2.24, 2.24, 2.24], [13.76, LEVER_TOP, 13.76], "stone")]
    for x in (1.6, 13.12):
        for z in (1.6, 13.12):
            els.append(pbox([x, 1.92, z], [x + 1.28, 2.96, z + 1.28], "dark"))
    slot = ta.box([3.36, LEVER_TOP + 0.02, LEVER_SLOT_Z - 0.56], [12.64, LEVER_TOP + 0.02, LEVER_SLOT_Z + 0.56], "cut", only={"up"})
    els.append(own_uv(slot))
    for z in (LEVER_SLOT_Z - 0.96, LEVER_SLOT_Z + 0.64):
        els.append(pbox([3.2, LEVER_TOP, z], [12.8, 3.2, z + 0.32], "bronze"))
    return loose(els)


def lever_cup_elements(ways):
    """The carved cups the pips sit in, under the slot: one per notch of the lever's kind."""
    els = []
    for notch in LEVER_CUPS[ways]:
        x = LEVER_PIP_X[notch]
        els.append(own_uv(ta.box([x - 0.72, LEVER_TOP + 0.02, LEVER_PIP_Z - 0.72], [x + 0.72, LEVER_TOP + 0.02, LEVER_PIP_Z + 0.72], "cut", only={"up"})))
    return loose(els)


def lever_pip_elements(notch):
    """The lit pip at the notch, a small bead in its cup drawn full bright."""
    x = LEVER_PIP_X[notch]
    return loose([pbox([x - 0.48, LEVER_TOP, LEVER_PIP_Z - 0.48], [x + 0.48, LEVER_TOP + 0.4, LEVER_PIP_Z + 0.48], "light",
                       only={"up", "north", "south", "east", "west"}, glow=15)])


def lever_haft_elements():
    """The bronze haft rising from the slot, two collars, the carved stone knob (the accent stone, eight-sided) and its cap."""
    px, py, pz = LEVER_PIVOT
    els = [pbox([px - 0.44, py, pz - 0.44], [px + 0.44, 10.88, pz + 0.44], "bronze"),
           pbox([px - 0.72, 8.4, pz - 0.72], [px + 0.72, 8.88, pz + 0.72], "bronze"),
           pbox([px - 0.96, 10.32, pz - 0.96], [px + 0.96, 10.8, pz + 0.96], "bronze")]
    for angle in (None, 45.0):
        els.append(pbox([px - 1.2, 10.8, pz - 1.2], [px + 1.2, 13.2, pz + 1.2], "accent", angle=angle, origin=(px, 12.0, pz)))
    els.append(pbox([px - 0.8, 13.2, pz - 0.8], [px + 0.8, 13.84, pz + 0.8], "accent"))
    return loose(els)


def lever_textures(stone):
    return {"stone": door_tex(f"{stone}_stone"), "dark": door_tex(f"{stone}_dark"), "bronze": door_tex("bronze"), "cut": plinth_tex("cut")}


LEVER_ITEM_DISPLAY = dict(ITEM_DISPLAY, gui={"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.7, 0.7, 0.7]})


def lever_models():
    """Every Puzzle Lever model: each stone's plate (the block's own), haft (the renderer's) and item; shared, the pip
    cups of each kind and the lit pip at each notch in teal and gold."""
    models = {"puzzle_lever/plate": {"parent": "minecraft:block/block", "textures": {"particle": "#stone"}, "elements": lever_plate_elements()}}
    for stone in LEVER_STONES.values():
        tex = lever_textures(stone)
        models[f"puzzle_lever/{stone}_plate"] = {"parent": f"{MOD}:block/puzzle_lever/plate", "textures": tex}
        models[f"puzzle_lever/{stone}_haft"] = door_model({"bronze": door_tex("bronze"), "accent": altar_tex(f"{stone}_accent")}, lever_haft_elements(), door_tex("bronze"))
        item_els = lever_plate_elements() + lever_cup_elements("three") + lever_pip_elements("left") + lever_haft_elements()
        item_tex = dict(tex, accent=altar_tex(f"{stone}_accent"), light=tile_tex("light_lit"))
        models[f"puzzle_lever/{stone}_item"] = dict(door_model(item_tex, item_els, tex["stone"]), display=LEVER_ITEM_DISPLAY)
    for ways in LEVER_CUPS:
        models[f"puzzle_lever/cups_{ways}"] = door_model({"cut": plinth_tex("cut")}, lever_cup_elements(ways), plinth_tex("cut"))
    for notch in LEVER_PIP_X:
        for light in ("lit", "solved"):
            models[f"puzzle_lever/pip_{notch}_{light}"] = door_model({"light": tile_tex(f"light_{light}")}, lever_pip_elements(notch), tile_tex(f"light_{light}"))
    return models


def lever_blockstate(stone):
    parts = []
    for face in LEVER_X:
        for facing in LEVER_Y:
            turn = lever_turn(face, facing)
            parts.append({"when": {"face": face, "facing": facing}, "apply": dict({"model": f"{MOD}:block/puzzle_lever/{stone}_plate"}, **turn)})
            for ways in LEVER_CUPS:
                parts.append({"when": {"face": face, "facing": facing, "ways": ways}, "apply": dict({"model": f"{MOD}:block/puzzle_lever/cups_{ways}"}, **turn)})
            for notch in LEVER_PIP_X:
                for light in ("lit", "solved"):
                    parts.append({"when": {"face": face, "facing": facing, "notch": notch, "light": light},
                                  "apply": dict({"model": f"{MOD}:block/puzzle_lever/pip_{notch}_{light}"}, **turn)})
    return {"multipart": parts}


LEVER_MODELS = lever_models()


def lever_block(name):
    stone = LEVER_STONES[name]
    return {
        "models": {},
        "blockstate": lever_blockstate(stone),
        "item": f"puzzle_lever/{stone}_item",
        "loot": EMPTY_LOOT,
        "tool": None,
        "non_movable": True,
        "non_breakable": True,
    }


# ---- Puzzle Piece: carved stone (D270) ------------------------------------------------------------------------------
PIECE_STONES = {"puzzle_piece": "temple", "blackstone_puzzle_piece": "blackstone",
                "basalt_puzzle_piece": "basalt", "end_stone_puzzle_piece": "end_stone"}
# the mock-up's carved stone (tools/preview/puzzle_set_concepts.html, the piece's look A, buildPiece), in sixteenths, each
# piece standing on its spot's floor about the block's middle, its front to the south
PIECE_WEIGHTS = range(1, 9)
# a weight's pips on its front by value, as the mock-up's PIPS: (across, up) in steps from the face's middle
PIECE_PIPS = {1: [(0, 0)], 2: [(-1, 1), (1, -1)], 3: [(-1, 1), (0, 0), (1, -1)], 4: [(-1, 1), (1, 1), (-1, -1), (1, -1)],
              5: [(-1, 1), (1, 1), (0, 0), (-1, -1), (1, -1)], 6: [(-1, 1), (1, 1), (-1, 0), (1, 0), (-1, -1), (1, -1)],
              7: [(-1, 1), (1, 1), (-1, 0), (0, 0), (1, 0), (-1, -1), (1, -1)],
              8: [(-1, 1), (0, 1), (1, 1), (-1, 0), (1, 0), (-1, -1), (0, -1), (1, -1)]}
PIECE_CELL = 2.72         # a cut stone's cell pitch (client/PuzzlePieceRenderer.CELL is this over 16), 4 by 4
PIECE_HOLE = 2.08         # a mould plate's hole pitch (client/PuzzlePieceRenderer.HOLE), 5 by 5
PIECE_HALO = 5.44         # the lift's halo's radius
PIECE_GLYPHS = 16
# the shard's crystals in its cradle: height, width, lean, turn, x, z in blocks (as SHARD_SHAPES), along the cradle
PIECE_SHARD = [(0.34, 0.11, 0.08, 0.0, 0, 0), (0.22, 0.08, 0.5, 0.0, 0.07, 0), (0.2, 0.07, -0.5, 0.0, -0.07, 0)]
PIECE_SHARD_FLOOR = 1.04  # the cradle's slot, where the crystals stand


def piece_tex(name):
    return f"{MOD}:block/puzzle_piece/{name}"


def weight_height(v):
    """A weight's height in sixteenths, cap included: the mock-up's 0.16 + 0.03 per measure."""
    return (0.16 + 0.03 * v) * 16


def weight_elements(v):
    """A weight of v (look A): a bevelled stone block, its cap a little narrower, four worn dark corners, the bronze pips
    of its value on the front (south) face, and a bronze lifting ring on two lugs on top."""
    H = weight_height(v)
    body = H - 0.64
    els = [pbox([4.16, 0, 4.16], [11.84, body, 11.84], "stone"), pbox([4.64, body, 4.64], [11.36, H, 11.36], "stone")]
    for x in (4.06, 10.82):
        for z in (4.06, 10.82):
            els.append(pbox([x, 0, z], [x + 1.12, body - 0.32, z + 1.12], "dark"))
    yc, dy = body / 2, min(0.88, body / 3.2)
    for px, py in PIECE_PIPS[v]:
        x, y = 8 + px * 1.76, yc + py * dy
        els.append(pbox([x - 0.38, y - 0.38, 11.84], [x + 0.38, y + 0.38, 12.06], "bronze", only={"south", "up", "down", "east", "west"}))
    for s in (-1, 1):
        els.append(pbox([8 + s * 1.28 - 0.32, H - 0.24, 7.52], [8 + s * 1.28 + 0.32, H + 0.4, 8.48], "bronze"))
        els.append(pbox([8 + s * 1.28 - 0.25, H + 0.4, 7.75], [8 + s * 1.28 + 0.25, H + 2.32, 8.25], "bronze"))
    els.append(pbox([8 - 1.53, H + 2.32, 7.75], [8 + 1.53, H + 2.82, 8.25], "bronze"))
    return loose(els)


def shard_cradle_elements():
    """The shard's carved cradle (look A): a stone base, rails along both sides and across both ends, the dark slot."""
    els = [pbox([3.36, 0, 5.6], [12.64, 0.96, 10.4], "stone")]
    for s in (-1, 1):
        els.append(pbox([3.36, 0.96, 8 + s * 2 - 0.4], [12.64, 2.56, 8 + s * 2 + 0.4], "stone"))
        els.append(pbox([8 + s * 4.24 - 0.4, 0.96, 5.6], [8 + s * 4.24 + 0.4, 2.56, 10.4], "stone"))
    els.append(pbox([4.16, 0.96, 6.4], [11.84, PIECE_SHARD_FLOOR, 9.6], "dark", only={"up"}))
    return loose(els)


def piece_crystal_elements():
    """The shard's crystals standing in the cradle's slot (the riven crystal of D205, small, drawn full bright)."""
    els = []
    for h, w, lean, turn, x, z in PIECE_SHARD:
        for e in blade(h, w, lean, turn, x, z, glyph=False):
            e["from"][1] = ta.r4(e["from"][1] + PIECE_SHARD_FLOOR)
            e["to"][1] = ta.r4(e["to"][1] + PIECE_SHARD_FLOOR)
            if "rotation" in e:
                e["rotation"]["origin"][1] = ta.r4(e["rotation"]["origin"][1] + PIECE_SHARD_FLOOR)
            els.append(e)
    return loose(els)


def cut_tablet_elements():
    """A cut stone's dark tablet; its cells are drawn by the renderer."""
    return loose([pbox([2.24, 0, 2.24], [13.76, 0.96, 13.76], "dark")])


def cut_cell_elements():
    """One raised cell of a cut stone at the block's middle (the renderer moves it to its place): the accent stone with a
    stone cap."""
    return loose([pbox([6.72, 0.96, 6.72], [9.28, 2.56, 9.28], "accent"), pbox([6.88, 2.56, 6.88], [9.12, 2.88, 9.12], "stone")])


def cut_cell_first_elements():
    """A cut stone's first cell (D421: the top-left one in reading order as one faces the socket), a shade lighter: the
    accent stone with an accent cap, so a player sees which cell goes on the tile they click."""
    return loose([pbox([6.72, 0.96, 6.72], [9.28, 2.56, 9.28], "accent"), pbox([6.88, 2.56, 6.88], [9.12, 2.88, 9.12], "accent")])


# A cut stone set in the socket (D419, look A of tools/preview/fitting_stones_concepts.html, fsWall): each cell a carved
# block face over the wall tile it fills, standing SOCKET_DEPTH sixteenths proud of the wall; parted by SOCKET_INSET round the
# stone's outline, where a thin line of the tiles' light shows; its face plate bevelled in by SOCKET_BEVEL at the outline.
# Made against a wall to the north (z 0), its face to the south, x to the right and y up as one faces the wall; the
# renderer turns it to the wall the piece stands against and moves it to each cell. The edges: 1 left, 2 right, 4 up,
# 8 down, set where the stone's outline runs.
SOCKET_DEPTH = 3.52
SOCKET_INSET = 0.56
SOCKET_BEVEL = 1.12
SOCKET_FACE = 0.48
SOCKET_SEAM = 0.48
SOCKET_EDGES = {"left": 1, "right": 2, "up": 4, "down": 8}


def socket_cell_elements(edges):
    """One cell of a set stone at the outline edges `edges`: the accent body, the stone face plate on it, and a worn dark
    corner where the outline turns at the top left."""
    left, right, up, down = (edges & SOCKET_EDGES[k] != 0 for k in ("left", "right", "up", "down"))
    x0, x1 = (SOCKET_INSET if left else 0), 16 - (SOCKET_INSET if right else 0)
    y0, y1 = (SOCKET_INSET if down else 0), 16 - (SOCKET_INSET if up else 0)
    els = [pbox([x0, y0, 0], [x1, y1, SOCKET_DEPTH], "accent")]
    fx0, fx1 = x0 + (SOCKET_BEVEL if left else 0), x1 - (SOCKET_BEVEL if right else 0)
    fy0, fy1 = y0 + (SOCKET_BEVEL if down else 0), y1 - (SOCKET_BEVEL if up else 0)
    els.append(pbox([fx0, fy0, SOCKET_DEPTH], [fx1, fy1, SOCKET_DEPTH + SOCKET_FACE], "stone", only={"south", "east", "west", "up", "down"}))
    if left and up:
        els.append(pbox([x0, y1 - 1.6, SOCKET_DEPTH - 0.32], [x0 + 1.6, y1, SOCKET_DEPTH + SOCKET_FACE + 0.16], "dark"))
    return loose(els)


def socket_seam_elements(side):
    """The thin line of the tiles' light along one outline edge of a set stone's cell, at the wall (drawn full bright)."""
    s, d = SOCKET_SEAM, 0.32
    frm, to = {"left": ([0, 0, 0], [s, 16, d]), "right": ([16 - s, 0, 0], [16, 16, d]),
               "up": ([0, 16 - s, 0], [16, 16, d]), "down": ([0, 0, 0], [16, s, d])}[side]
    return loose([pbox(frm, to, "light", glow=15)])


def cast_elements():
    """A cast piece (look A): a bronze ingot with a narrower top; its glyph is drawn by the renderer."""
    return loose([pbox([4.0, 0, 5.6], [12.0, 1.6, 10.4], "bronze"), pbox([4.64, 1.6, 6.08], [11.36, 2.4, 9.92], "bronze")])


def cast_glyph_elements():
    """The cut glyph lying on the ingot's top, its top to the north."""
    e = ta.box([6.4, 2.42, 6.4], [9.6, 2.42, 9.6], "glyph", only={"up"})
    e["faces"]["up"]["uv"] = [0, 0, 16, 16]
    return loose([e])


def mould_elements():
    """A mould plate (look A): a stone plate in a bronze frame; its holes are drawn by the renderer."""
    els = [pbox([2.56, 0, 2.56], [13.44, 0.96, 13.44], "stone")]
    for s in (-1, 1):
        els.append(pbox([1.6, 0, 8 + s * 5.92 - 0.48], [14.4, 1.28, 8 + s * 5.92 + 0.48], "bronze"))
        els.append(pbox([8 + s * 5.92 - 0.48, 0, 2.64], [8 + s * 5.92 + 0.48, 1.28, 13.36], "bronze"))
    return loose(els)


def hole_elements():
    """One hole cut through a mould plate at the block's middle (dark, a hair proud of both faces, so it shows turned over)."""
    return loose([pbox([7.16, -0.04, 7.16], [8.84, 1.0, 8.84], "dark")])


def halo_elements():
    """The lift's teal halo on the spot: an eight-sided ring of thin bars (four square, four turned 45 degrees)."""
    r, half, t = PIECE_HALO, PIECE_HALO * math.tan(math.pi / 8), 0.24
    els = []
    for angle in (None, 45.0):
        for frm, to in (([8 - half, 0.16, 8 - r - t], [8 + half, 0.48, 8 - r + t]), ([8 - half, 0.16, 8 + r - t], [8 + half, 0.48, 8 + r + t]),
                        ([8 - r - t, 0.16, 8 - half], [8 - r + t, 0.48, 8 + half]), ([8 + r - t, 0.16, 8 - half], [8 + r + t, 0.48, 8 + half])):
            els.append(pbox(frm, to, "light", angle=angle, origin=(8, 0.32, 8), glow=15))
    return loose(els)


def piece_textures(stone):
    return {"stone": door_tex(f"{stone}_stone"), "dark": door_tex(f"{stone}_dark"), "bronze": door_tex("bronze"), "accent": altar_tex(f"{stone}_accent")}


PIECE_ITEM_DISPLAY = dict(ITEM_DISPLAY, gui={"rotation": [30, 225, 0], "translation": [0, 3, 0], "scale": [1.0, 1.0, 1.0]},
                          fixed={"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.8, 0.8, 0.8]})


def piece_models():
    """Every Puzzle Piece model: each stone's block model (particles only: the renderer draws the piece), its weights of
    1 to 8, shard cradle, cut stone's tablet and cell, mould plate and item; shared, the cast piece, its 16 glyphs, the
    mould plate's hole, the shard's crystals and the lift's halo."""
    models = {}
    for stone in PIECE_STONES.values():
        tex = piece_textures(stone)
        models[f"puzzle_piece/{stone}_block"] = {"parent": "minecraft:block/block", "textures": {"particle": tex["stone"]}}
        for v in PIECE_WEIGHTS:
            models[f"puzzle_piece/{stone}_weight_{v}"] = door_model(tex, weight_elements(v), tex["stone"])
        models[f"puzzle_piece/{stone}_shard"] = door_model(tex, shard_cradle_elements(), tex["stone"])
        models[f"puzzle_piece/{stone}_cut"] = door_model(tex, cut_tablet_elements(), tex["dark"])
        models[f"puzzle_piece/{stone}_cell"] = door_model(tex, cut_cell_elements(), tex["stone"])
        models[f"puzzle_piece/{stone}_cell_first"] = door_model(tex, cut_cell_first_elements(), tex["accent"])
        for edges in range(16):
            models[f"puzzle_piece/{stone}_socket_cell_{edges}"] = door_model(tex, socket_cell_elements(edges), tex["stone"])
        models[f"puzzle_piece/{stone}_mould"] = door_model(tex, mould_elements(), tex["stone"])
        models[f"puzzle_piece/{stone}_item"] = dict(door_model(tex, weight_elements(5), tex["stone"]), display=PIECE_ITEM_DISPLAY)
    models["puzzle_piece/cast"] = door_model({"bronze": door_tex("bronze")}, cast_elements(), door_tex("bronze"))
    for g in range(PIECE_GLYPHS):
        models[f"puzzle_piece/cast_glyph_{g}"] = door_model({"glyph": piece_tex(f"glyph_{g}")}, cast_glyph_elements(), piece_tex(f"glyph_{g}"), "minecraft:cutout")
    models["puzzle_piece/hole"] = door_model({"dark": door_tex("temple_dark")}, hole_elements(), door_tex("temple_dark"))
    crystal = shard_model(piece_crystal_elements())
    crystal["textures"] = dict(SHARD_TEXTURES)
    crystal["textures"]["particle"] = SHARD_TEXTURES["crystal"]
    models["puzzle_piece/shard_crystal"] = crystal
    models["puzzle_piece/halo"] = door_model({"light": tile_tex("light_lit")}, halo_elements(), tile_tex("light_lit"))
    for light in ("lit", "solved"):
        for side in SOCKET_EDGES:
            models[f"puzzle_piece/socket_seam_{light}_{side}"] = door_model({"light": tile_tex(f"light_{light}")}, socket_seam_elements(side), tile_tex(f"light_{light}"))
    return models


PIECE_MODELS = piece_models()


def piece_block(name):
    stone = PIECE_STONES[name]
    return {
        "models": {},
        "variants": {"": (f"puzzle_piece/{stone}_block", 0, 0)},
        "item": f"puzzle_piece/{stone}_item",
        "loot": EMPTY_LOOT,
        "tool": None,
        "non_movable": True,
        "non_breakable": True,
    }


# ---- Libation Basin: the carved font (D271) -------------------------------------------------------------------------
BASIN_STONES = {"libation_basin": "temple", "blackstone_libation_basin": "blackstone",
                "basalt_libation_basin": "basalt", "end_stone_libation_basin": "end_stone"}
BASIN_SIZES = range(3, 13)
# the mock-up's carved font (tools/preview/puzzle_set_concepts.html, the basin's look A), in sixteenths, with its front
# (the lip and the notches) to the south: the font's outer edge, the bowl's inner edge, the rim (a full basin's water;
# the bowl's floor a measure a pixel below it) and the rim's top. block/LibationBasinBlock.OUTER, INNER and RIM are these.
BASIN_OUTER = 0.64
BASIN_INNER = 2.88
BASIN_RIM = 15.04
BASIN_TOP = 15.84
# the face's row of notches and their gems (one per measure), in sixteenths: the notches' and the gems' heights
BASIN_NOTCH_Y = (9.6, 11.52)
BASIN_GEM_Y = (8.0, 8.96)
BASIN_FRONT = 16 - BASIN_OUTER
BASIN_Y = {"south": 0, "west": 90, "north": 180, "east": 270}


def basin_tex(name):
    return f"{MOD}:block/libation_basin/{name}"


def basin_notch_x(size, k):
    """The middle of notch k (0 to size - 1) across the face: the mock-up's spacing min(0.06, 0.72 / size) blocks."""
    pitch = min(0.96, 11.52 / size)
    return 8 + (k - (size - 1) / 2) * pitch


def basin_elements(size):
    """The font for a basin of size measures: its body and walls round a bowl as deep as its size (a measure a pixel),
    the rim standing proud with four worn dark corners, the dark floor of the bowl, the pouring lip at the front with its
    cut groove, a cut line inside the back wall for each measure, and on the face a cut notch and a dark gem cup per
    measure."""
    o, i, rim, top = BASIN_OUTER, BASIN_INNER, BASIN_RIM, BASIN_TOP
    floor = rim - size
    els = [pbox([o, 0, o], [16 - o, floor, 16 - o], "stone"),
           pbox([o, floor, o], [16 - o, rim, i], "stone"), pbox([o, floor, 16 - i], [16 - o, rim, 16 - o], "stone"),
           pbox([o, floor, i], [i, rim, 16 - i], "stone"), pbox([16 - i, floor, i], [16 - o, rim, 16 - i], "stone"),
           pbox([0.32, rim, 0.32], [15.68, top, i], "stone"), pbox([0.32, rim, 16 - i], [15.68, top, 15.68], "stone"),
           pbox([0.32, rim, i], [i, top, 16 - i], "stone"), pbox([16 - i, rim, i], [15.68, top, 16 - i], "stone"),
           pbox([i, floor, i], [16 - i, floor + 0.16, 16 - i], "dark", only={"up"})]
    for x in (0.24, 14.48):
        for z in (0.24, 14.48):
            els.append(pbox([x, 15.2, z], [x + 1.28, 15.92, z + 1.28], "dark"))
    els.append(pbox([6.88, 13.92, 15.36], [9.12, top, 16.96], "stone"))
    els.append(pbox([7.52, top + 0.02, 13.6], [8.48, top + 0.02, 16.96], "cut", only={"up"}))
    for k in range(1, size):
        els.append(pbox([4.0, floor + k - 0.08, i - 0.04], [12.0, floor + k + 0.08, i], "cut", only={"south"}))
    for k in range(size):
        x = basin_notch_x(size, k)
        els.append(pbox([x - 0.16, BASIN_NOTCH_Y[0], BASIN_FRONT], [x + 0.16, BASIN_NOTCH_Y[1], BASIN_FRONT + 0.04], "cut", only={"south"}))
        els.append(pbox([x - 0.24, BASIN_GEM_Y[0], BASIN_FRONT], [x + 0.24, BASIN_GEM_Y[1], BASIN_FRONT + 0.06], "dark", only={"south"}))
    return loose(els)


def basin_gem_elements(size, k):
    """The lit gem in notch k's cup, a small bead drawn full bright."""
    x = basin_notch_x(size, k)
    return loose([pbox([x - 0.24, BASIN_GEM_Y[0], BASIN_FRONT], [x + 0.24, BASIN_GEM_Y[1], BASIN_FRONT + 0.32], "light",
                       only={"up", "south", "east", "west"}, glow=15)])


def basin_water_elements():
    """The water's surface, a flat face the bowl's width at y 0 (the renderer raises it to the level), tinted."""
    i = BASIN_INNER
    e = ta.box([i, 0, i], [16 - i, 0, 16 - i], "water", only={"up"})
    e["faces"]["up"]["uv"] = [i, i, 16 - i, 16 - i]
    e["faces"]["up"]["tintindex"] = 0
    return loose([e])


def basin_rim_glow_elements():
    """The chosen rim's glow: four thin bars just over the rim, drawn full bright, tinted by how bright it glows."""
    y0, y1 = BASIN_TOP + 0.04, BASIN_TOP + 0.2
    els = [pbox([0.32, y0, 0.32], [15.68, y1, 0.96], "light", glow=15), pbox([0.32, y0, 15.04], [15.68, y1, 15.68], "light", glow=15),
           pbox([0.32, y0, 0.96], [0.96, y1, 15.04], "light", glow=15), pbox([15.04, y0, 0.96], [15.68, y1, 15.04], "light", glow=15)]
    for e in els:
        for f in e["faces"].values():
            f["tintindex"] = 0
    return loose(els)


def basin_textures(stone):
    return {"stone": door_tex(f"{stone}_stone"), "dark": door_tex(f"{stone}_dark"), "cut": plinth_tex("cut")}


BASIN_ITEM_DISPLAY = dict(ITEM_DISPLAY, gui={"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.6, 0.6, 0.6]})


def basin_models():
    """Every Libation Basin model: the font of each size (a parent per size, a child per stone), each stone's item (a
    basin of 8); shared, the lit gem of each notch of each size in teal and gold, the water's surface and the rim's glow."""
    models = {}
    for size in BASIN_SIZES:
        models[f"libation_basin/size_{size}"] = {"parent": "minecraft:block/block", "textures": {"particle": "#stone"}, "elements": basin_elements(size)}
        for k in range(size):
            for light in ("lit", "solved"):
                models[f"libation_basin/gem_{size}_{k}_{light}"] = door_model({"light": tile_tex(f"light_{light}")}, basin_gem_elements(size, k), tile_tex(f"light_{light}"))
    for stone in BASIN_STONES.values():
        tex = basin_textures(stone)
        for size in BASIN_SIZES:
            models[f"libation_basin/{stone}_size_{size}"] = {"parent": f"{MOD}:block/libation_basin/size_{size}", "textures": tex}
        models[f"libation_basin/{stone}_item"] = dict(door_model(tex, basin_elements(8), tex["stone"]), display=BASIN_ITEM_DISPLAY)
    models["libation_basin/water"] = door_model({"water": "minecraft:block/water_still"}, basin_water_elements(), "minecraft:block/water_still", "minecraft:translucent")
    models["libation_basin/rim_glow"] = door_model({"light": tile_tex("light_lit")}, basin_rim_glow_elements(), tile_tex("light_lit"))
    return models


def basin_blockstate(stone):
    """Multipart, every part turned by facing: the font by size, and the gem of each notch lit (teal or gold) while the
    water reaches it (level above the notch)."""
    parts = []
    for facing, y in BASIN_Y.items():
        turn = {"y": y} if y else {}
        for size in BASIN_SIZES:
            parts.append({"when": {"facing": facing, "size": str(size)}, "apply": dict({"model": f"{MOD}:block/libation_basin/{stone}_size_{size}"}, **turn)})
            for k in range(size):
                for light in ("lit", "solved"):
                    parts.append({"when": {"facing": facing, "size": str(size), "level": "|".join(str(v) for v in range(k + 1, 13)), "light": light},
                                  "apply": dict({"model": f"{MOD}:block/libation_basin/gem_{size}_{k}_{light}"}, **turn)})
    return {"multipart": parts}


BASIN_MODELS = basin_models()


def basin_block(name):
    stone = BASIN_STONES[name]
    return {
        "models": {},
        "blockstate": basin_blockstate(stone),
        "item": f"libation_basin/{stone}_item",
        "loot": EMPTY_LOOT,
        "tool": None,
        "non_movable": True,
        "non_breakable": True,
    }


# id: models, variants (key -> (model, x, y)) or a whole blockstate, the item's model, the loot table, the mineable tool
# (None: in no mineable tag), whether Create's contraptions must leave it (create:non_movable) and whether Create's
# drills and saws must leave it (create:non_breakable)
NEW_BLOCKS = {
    "totem_shard_cluster": {
        "models": shard_models_one("cluster", "totem_shard_cluster"),
        "variants": facing_variants("totem_shard_cluster"),
        "item": "totem_shard_cluster_item",
        "loot": loot_table("totem_shard_cluster"),
        "tool": "pickaxe",
        "non_movable": True,
    },
    "totem_shard_spike": {
        "models": shard_models_one("spike", "totem_shard_spike"),
        "variants": facing_variants("totem_shard_spike"),
        "item": "totem_shard_spike_item",
        "loot": loot_table("totem_shard_spike"),
        "tool": "pickaxe",
        "non_movable": True,
    },
    "great_totem_shard": {
        "models": great_models(),
        "variants": dict(facing_variants("great_totem_shard_base", ",part=base"), **facing_variants("great_totem_shard_tip", ",part=tip")),
        "item": "great_totem_shard_item",
        "loot": loot_table("great_totem_shard", only_state={"part": "base"}),
        "tool": "pickaxe",
        "non_movable": True,
    },
    **{name: tile_block(name) for name in TILE_STONES},
    **{name: door_block(name) for name in DOOR_STONES},
    **{name: altar_block(name) for name in ALTAR_STONES},
    **{name: plinth_block(name) for name in PLINTH_STONES},
    **{name: lever_block(name) for name in LEVER_STONES},
    **{name: piece_block(name) for name in PIECE_STONES},
    **{name: basin_block(name) for name in BASIN_STONES},
}


def blockstate(variants):
    out = {}
    for key, (model, x, y) in variants.items():
        v = {"model": f"{MOD}:block/{model}"}
        if x:
            v["x"] = x
        if y:
            v["y"] = y
        out[key] = v
    return {"variants": out}


def main():
    written = []
    for name, b in NEW_BLOCKS.items():
        written.append(ta.write(MAIN / f"assets/{MOD}/blockstates/{name}.json", b["blockstate"] if "blockstate" in b else blockstate(b["variants"])))
        written += [ta.write(MAIN / f"assets/{MOD}/models/block/{m}.json", model) for m, model in b["models"].items()]
        written.append(ta.write(MAIN / f"assets/{MOD}/models/item/{name}.json", {"parent": f"{MOD}:block/{b['item']}"}))
        written.append(ta.write(MAIN / f"data/{MOD}/loot_tables/blocks/{name}.json", b["loot"]))
    written += [ta.write(MAIN / f"assets/{MOD}/models/block/{m}.json", model) for m, model in SHARED_MODELS.items()]
    written += [ta.write(MAIN / f"assets/{MOD}/models/block/{m}.json", model) for m, model in DOOR_MODELS.items()]
    written += [ta.write(MAIN / f"assets/{MOD}/models/block/{m}.json", model) for m, model in ALTAR_MODELS.items()]
    written += [ta.write(MAIN / f"assets/{MOD}/models/block/{m}.json", model) for m, model in PLINTH_MODELS.items()]
    written += [ta.write(MAIN / f"assets/{MOD}/models/block/{m}.json", model) for m, model in LEVER_MODELS.items()]
    written += [ta.write(MAIN / f"assets/{MOD}/models/block/{m}.json", model) for m, model in PIECE_MODELS.items()]
    written += [ta.write(MAIN / f"assets/{MOD}/models/block/{m}.json", model) for m, model in BASIN_MODELS.items()]
    written += ta.write_shared_tags()
    for p in written:
        print(p.relative_to(ta.ROOT))
    print(f"{len(NEW_BLOCKS)} new blocks, {len(written)} files (the shared tags included)")


if __name__ == "__main__":
    main()
