#!/usr/bin/env python3
"""The structure palette (D356): each page kind and shape class, or the role an exporter record gave a cell, to a block state,
for each dungeon. Read by tools/gen_structures.py; the pages keep their coloured stand-ins (D124).

  - the stone dress per dungeon (its walls, floors, props), with the shape classes the exporter writes (full, low, high,
    mid, panel, post, small, prop) and the side a thin prop leans on;
  - BSP-Core's ores, plain or deepslate (D77, D83);
  - our own blocks in the dungeon's stone (D212): the Sealed Vault Door, the Boss Altar, the Marked Tile, the Puzzle Piece;
  - our trap blocks, armed (D115), with the states their records give (facing, axis, half, top);
  - the chests as Lootr chests carrying their tier's table (D16, D358);
  - facings from the records, or else from a neighbour rule (a ladder backs onto the wall it leans on, a lantern hangs
    under a block, a chain runs along its run, rails follow their run); connected blocks (fences, iron bars, walls,
    redstone) written in their final shape, so nothing needs a neighbour update when placed.

  python3 tools/structure_palette.py      checks that every kind and role of every exported dungeon page has a block in
                                         every palette, and that the Carvers' Deep palettes match its palette page
"""
MOD = "bsp_dungeons_bosses_loot"

# D212: each dungeon's stone for our blocks (the temple stone's blocks have no prefix)
STONE = {"carvers_deep": "", "first_reliquary": "", "shard_circle": ""}

# D14, D358: the four tiers' tables
TABLES = {"B": f"{MOD}:chests/dungeon_basic", "M": f"{MOD}:chests/dungeon_mid", "E": f"{MOD}:vault/epic", "L": f"{MOD}:altar/legendary"}

OPPOSITE = {"north": "south", "south": "north", "east": "west", "west": "east", "up": "down", "down": "up"}
SIDES = {"north": (0, 0, -1), "south": (0, 0, 1), "east": (1, 0, 0), "west": (-1, 0, 0)}


def B(name, props=None, conn=None, full=True, nbt=None, trap=False, stand=None):
    """A block: its id, its fixed properties, how it joins its neighbours, and whether it is a whole cube; for a block that
    falls (conn "fall"), the block written instead where nothing whole holds it up (D438)."""
    b = {"name": name if ":" in name else "minecraft:" + name, "props": dict(props or {}), "conn": conn, "full": full, "nbt": nbt, "trap": trap}
    if stand:
        b["stand"] = stand
    return b


def slab(name, half="bottom"):
    return B(name, {"type": half, "waterlogged": "false"}, full=False)


# ---- the stone dress of each dungeon: kind -> {shape class: block}, "*" for any shape; each dungeon has one or more palettes ----
# Palette A, andesite and stone brick (the draft the test copy was first exported with)
CARVERS_A = {
    "stone": {"*": B("stone")},
    "brick": {"*": B("stone_bricks"), "low": slab("stone_brick_slab"), "high": slab("stone_brick_slab", "top")},
    "mossy": {"*": B("mossy_stone_bricks")},
    "cracked": {"*": B("cracked_stone_bricks")},
    "deep": {"*": B("deepslate_bricks")},
    "deeptile": {"*": B("deepslate_tiles")},
    "chis": {"*": B("chiseled_stone_bricks")},
    "polish": {"*": B("polished_andesite"), "low": slab("polished_andesite_slab"), "high": slab("polished_andesite_slab", "top"),
               "prop": slab("polished_andesite_slab"), "post": B("andesite_wall", conn="wall", full=False), "small": slab("polished_andesite_slab")},
    "calc": {"*": B("calcite"), "panel": B("white_carpet", full=False), "low": B("white_carpet", full=False)},
    "plinth": {"*": B("polished_andesite")},
    "cutst": {"*": B("smooth_sandstone"), "low": slab("smooth_sandstone_slab"), "small": slab("smooth_sandstone_slab"), "high": slab("smooth_sandstone_slab", "top")},
    "spoil": {"*": B("cobblestone"), "prop": slab("cobblestone_slab"), "low": slab("cobblestone_slab"), "small": slab("cobblestone_slab")},
    # D438, D446: loose fill over carved air or a part-block is written as the palette's own block that does not fall
    "gravel": {"*": B("gravel", conn="fall", stand=B("cobblestone"))},
    "sand": {"*": B("sand", conn="fall", stand=B("smooth_sandstone"))},
    # D438, D446: the stone the writer sets behind a ladder whose back is the land
    "ladderback": {"*": B("cobblestone")},
    "soil": {"*": B("coarse_dirt")},
    "dwood": {"*": B("dark_oak_fence", {"waterlogged": "false"}, conn="fence", full=False), "full": B("dark_oak_log", {"axis": "y"}),
              "prop": B("stripped_dark_oak_log", {"axis": "y"}), "low": slab("dark_oak_slab"), "mid": slab("dark_oak_slab")},
    "plank": {"*": B("oak_planks"), "low": slab("oak_slab"), "high": slab("oak_slab", "top")},
    "wood": {"*": B("spruce_planks")},
    "slab": {"*": slab("smooth_stone_slab")},
    "cloth": {"*": B("white_carpet", full=False)},
    "table": {"*": slab("spruce_slab", "top")},
    "books": {"*": B("bookshelf")},
    "lectern": {"*": B("lectern", {"facing": "south", "has_book": "false", "powered": "false"}, full=False)},
    "barrel": {"*": B("barrel", {"facing": "up", "open": "false"})},
    "pot": {"*": B("decorated_pot", {"facing": "south", "waterlogged": "false", "cracked": "false"}, full=False)},
    "anvil": {"*": B("anvil", {"facing": "north"}, full=False)},
    "cart": {"*": B("barrel", {"facing": "up", "open": "false"})},
    "rail": {"*": B("rail", {"shape": "north_south", "waterlogged": "false"}, conn="rail", full=False)},
    "iron": {"*": B("iron_bars", {"waterlogged": "false"}, conn="bars", full=False)},
    "chain": {"*": B("chain", {"axis": "y", "waterlogged": "false"}, conn="chain", full=False)},
    "rope": {"*": B("chain", {"axis": "y", "waterlogged": "false"}, conn="chain", full=False)},
    "lantern": {"*": B("lantern", {"hanging": "false", "waterlogged": "false"}, conn="lantern", full=False)},
    "candle": {"*": B("candle", {"candles": "1", "lit": "true", "waterlogged": "false"}, full=False)},
    "web": {"*": B("cobweb", full=False)},
    "ladder": {"*": B("ladder", {"facing": "north", "waterlogged": "false"}, conn="lean", full=False)},
    "trapdoor": {"*": B("spruce_trapdoor", {"facing": "north", "half": "top", "open": "false", "powered": "false", "waterlogged": "false"}, conn="trapdoor", full=False)},
    "plate": {"*": B("stone_pressure_plate", {"powered": "false"}, full=False)},
    "string": {"*": B("tripwire", {"attached": "false", "disarmed": "false", "powered": "false", "north": "false", "east": "false", "south": "false", "west": "false"}, conn="tripwire", full=False)},
    "redstone": {"*": B("redstone_wire", {"power": "0", "north": "none", "east": "none", "south": "none", "west": "none"}, conn="wire", full=False)},
    "dispenser": {"*": B("dispenser", {"facing": "north", "triggered": "false"})},
    "piston": {"*": B("sticky_piston", {"facing": "up", "extended": "false"})},
    "phead": {"*": B("stone_bricks")},
    "lev": {"*": B("lever", {"face": "floor", "facing": "north", "powered": "false"}, full=False)},
    "bone": {"*": B("bone_block", {"axis": "y"})},
    "skull": {"*": B("skeleton_skull", {"rotation": "0"}, full=False)},
    "water": {"*": B("water", {"level": "0"}, full=False), "prop": B("water_cauldron", {"level": "2"}, full=False)},
    "lava": {"*": B("lava", {"level": "0"}, full=False)},
    "drip": {"*": B("pointed_dripstone", {"vertical_direction": "up", "thickness": "tip", "waterlogged": "false"}, full=False)},
    "ember": {"*": B("magma_block")},
    "gold": {"*": B("gold_block"), "panel": B("light_weighted_pressure_plate", {"power": "0"}, full=False)},
    "tet": {"*": B("amethyst_cluster", {"facing": "up", "waterlogged": "false"}, full=False)},
    "ill": {"*": B("sea_lantern")},
    "oreM": {"*": B("bsp_core:magnatite_ore")},
    "oreMD": {"*": B("bsp_core:deepslate_magnatite_ore")},
    # stand-ins whose own block comes with a record's role: without one they are only drawn
    "sealdoor": {"*": B("stone_bricks")},
    "sandtrap": {"*": B("air", full=False), "full": B("stone_bricks")},
    "door": {"*": B("polished_andesite")},
    "tile": {"*": None},
    "altar": {"*": B("polished_andesite")},
    "flame": {"*": B("air", full=False)},
    "eye": {"*": B("air", full=False)},
    "blade": {"*": B("air", full=False)},
}



def _over(base, **kinds):
    """A palette: base with some kinds' shapes replaced."""
    out = dict(base)
    out.update(kinds)
    return out


# Palette B, granite and mud brick: granite faces, mud-brick galleries, red bricks deep down, white diorite cut stone
CARVERS_B = _over(
    CARVERS_A,
    stone={"*": B("granite")},
    brick={"*": B("mud_bricks"), "low": slab("mud_brick_slab"), "high": slab("mud_brick_slab", "top")},
    mossy={"*": B("mossy_cobblestone")},
    cracked={"*": B("packed_mud")},
    gravel={"*": B("gravel", conn="fall", stand=B("granite"))},
    sand={"*": B("sand", conn="fall", stand=B("smooth_red_sandstone"))},
    ladderback={"*": B("granite")},
    deep={"*": B("bricks")},
    deeptile={"*": B("polished_granite")},
    chis={"*": B("chiseled_red_sandstone")},
    polish={"*": B("polished_granite"), "low": slab("polished_granite_slab"), "high": slab("polished_granite_slab", "top"),
            "prop": slab("polished_granite_slab"), "post": B("granite_wall", conn="wall", full=False), "small": slab("polished_granite_slab")},
    plinth={"*": B("polished_granite")},
    cutst={"*": B("polished_diorite"), "low": slab("polished_diorite_slab"), "small": slab("polished_diorite_slab"), "high": slab("polished_diorite_slab", "top")},
    dwood={"*": B("spruce_fence", {"waterlogged": "false"}, conn="fence", full=False), "full": B("spruce_log", {"axis": "y"}),
           "prop": B("stripped_spruce_log", {"axis": "y"}), "low": slab("spruce_slab"), "mid": slab("spruce_slab")},
    plank={"*": B("jungle_planks"), "low": slab("jungle_slab"), "high": slab("jungle_slab", "top")},
    slab={"*": slab("mud_brick_slab")},
    table={"*": slab("jungle_slab", "top")},
    trapdoor={"*": B("jungle_trapdoor", {"facing": "north", "half": "top", "open": "false", "powered": "false", "waterlogged": "false"}, conn="trapdoor", full=False)},
    phead={"*": B("mud_bricks")},
    sealdoor={"*": B("mud_bricks")},
    sandtrap={"*": B("air", full=False), "full": B("mud_bricks")},
    door={"*": B("polished_granite")},
    altar={"*": B("polished_granite")},
)

# Palette C, tuff and deepslate: tuff faces, deepslate galleries, smooth basalt, pale smooth-stone cut stone, dark oak
CARVERS_C = _over(
    CARVERS_A,
    stone={"*": B("tuff")},
    brick={"*": B("deepslate_bricks"), "low": slab("deepslate_brick_slab"), "high": slab("deepslate_brick_slab", "top")},
    mossy={"*": B("mossy_cobblestone")},
    cracked={"*": B("cracked_deepslate_bricks")},
    deep={"*": B("deepslate_tiles")},
    deeptile={"*": B("polished_deepslate")},
    chis={"*": B("chiseled_deepslate")},
    polish={"*": B("smooth_basalt"), "low": slab("polished_deepslate_slab"), "high": slab("polished_deepslate_slab", "top"),
            "prop": slab("polished_deepslate_slab"), "post": B("deepslate_tile_wall", conn="wall", full=False), "small": slab("polished_deepslate_slab")},
    plinth={"*": B("polished_deepslate")},
    cutst={"*": B("smooth_stone"), "low": slab("smooth_stone_slab"), "small": slab("smooth_stone_slab"), "high": slab("smooth_stone_slab", "top")},
    gravel={"*": B("gravel", conn="fall", stand=B("cobbled_deepslate"))},
    sand={"*": B("sand", conn="fall", stand=B("smooth_stone"))},
    ladderback={"*": B("cobbled_deepslate")},
    spoil={"*": B("cobbled_deepslate"), "prop": slab("cobbled_deepslate_slab"), "low": slab("cobbled_deepslate_slab"), "small": slab("cobbled_deepslate_slab")},
    plank={"*": B("dark_oak_planks"), "low": slab("dark_oak_slab"), "high": slab("dark_oak_slab", "top")},
    slab={"*": slab("polished_deepslate_slab")},
    table={"*": slab("dark_oak_slab", "top")},
    trapdoor={"*": B("dark_oak_trapdoor", {"facing": "north", "half": "top", "open": "false", "powered": "false", "waterlogged": "false"}, conn="trapdoor", full=False)},
    phead={"*": B("deepslate_bricks")},
    sealdoor={"*": B("deepslate_bricks")},
    sandtrap={"*": B("air", full=False), "full": B("deepslate_bricks")},
    door={"*": B("smooth_basalt")},
    altar={"*": B("smooth_basalt")},
)

# ---- the First Reliquary (D566, D572 to D574): three palettes, each copy rolling one; gold trims as honeycomb (D573) ----
def _wall_banner(colour):
    return B(f"{colour}_wall_banner", {"facing": "north"}, conn="lean", full=False)


# what every Reliquary palette adds to the Carvers' Deep's furniture: the temple's own kinds, its ore, honeycomb gold
_RELIQUARY = _over(
    CARVERS_A,
    gold={"*": B("honeycomb_block"), "panel": B("light_weighted_pressure_plate", {"power": "0"}, full=False)},
    tet={"*": B("amethyst_cluster", {"facing": "up", "waterlogged": "false"}, full=False), "full": B("bsp_core:tetrium_ore")},
    ill={"*": B("sea_lantern"), "full": B("bsp_core:illyrium_ore")},
    oreT={"*": B("bsp_core:tetrium_ore")},
    oreI={"*": B("bsp_core:illyrium_ore")},
    oreTD={"*": B("bsp_core:deepslate_tetrium_ore")},
    oreID={"*": B("bsp_core:deepslate_illyrium_ore")},
    moss={"*": B("moss_carpet", full=False)},
    root={"*": B("hanging_roots", {"waterlogged": "false"}, full=False)},
    leaf={"*": B("azalea_leaves", {"distance": "7", "persistent": "true", "waterlogged": "false"}, full=False)},
    bell={"*": B("bell", {"attachment": "floor", "facing": "north", "powered": "false"}, full=False)},
)

# Palette A, stone brick and deepslate: the versions page in real blocks; terracotta murals, copper glyphs, red cloth, spruce
RELIQUARY_A = _over(
    _RELIQUARY,
    plinth={"*": B("polished_andesite")},
    sarc={"*": B("polished_andesite")},
    mural={"*": B("terracotta")},
    glyph={"*": B("oxidized_cut_copper")},
    banner={"*": _wall_banner("red")},
    carpet={"*": B("red_carpet", full=False)},
    dwood={"*": B("spruce_fence", {"waterlogged": "false"}, conn="fence", full=False), "full": B("spruce_log", {"axis": "y"})},
    wood={"*": B("spruce_planks"), "prop": slab("spruce_slab")},
)

# Palette B, quartz and calcite: a white marble temple over a grey crypt; blue terracotta murals, prismarine glyphs, blue cloth, birch
RELIQUARY_B = _over(
    RELIQUARY_A,
    stone={"*": B("calcite")},
    brick={"*": B("quartz_bricks"), "low": slab("quartz_slab"), "high": slab("quartz_slab", "top")},
    mossy={"*": B("mossy_stone_bricks")},
    cracked={"*": B("diorite")},
    deep={"*": B("stone_bricks")},
    deeptile={"*": B("smooth_stone")},
    chis={"*": B("chiseled_quartz_block")},
    polish={"*": B("smooth_quartz"), "low": slab("smooth_quartz_slab"), "high": slab("smooth_quartz_slab", "top"),
            "prop": slab("smooth_quartz_slab"), "post": B("diorite_wall", conn="wall", full=False), "small": slab("smooth_quartz_slab")},
    plinth={"*": B("quartz_pillar", {"axis": "y"})},
    sarc={"*": B("quartz_block")},
    mural={"*": B("light_blue_terracotta")},
    glyph={"*": B("prismarine_bricks")},
    banner={"*": _wall_banner("blue")},
    carpet={"*": B("blue_carpet", full=False)},
    gravel={"*": B("gravel", conn="fall", stand=B("diorite"))},
    ladderback={"*": B("diorite")},
    dwood={"*": B("birch_fence", {"waterlogged": "false"}, conn="fence", full=False), "full": B("birch_log", {"axis": "y"})},
    wood={"*": B("birch_planks"), "prop": slab("birch_slab")},
    table={"*": slab("birch_slab", "top")},
    slab={"*": slab("smooth_quartz_slab")},
    trapdoor={"*": B("birch_trapdoor", {"facing": "north", "half": "top", "open": "false", "powered": "false", "waterlogged": "false"}, conn="trapdoor", full=False)},
    phead={"*": B("quartz_bricks")},
    sealdoor={"*": B("quartz_bricks")},
    sandtrap={"*": B("air", full=False), "full": B("quartz_bricks")},
    door={"*": B("smooth_quartz")},
    altar={"*": B("smooth_quartz")},
)

# Palette C, blackstone and deepslate: a dark temple; purple terracotta murals, amethyst glyphs, purple cloth, dark oak
RELIQUARY_C = _over(
    RELIQUARY_A,
    stone={"*": B("deepslate", {"axis": "y"})},
    brick={"*": B("polished_blackstone_bricks"), "low": slab("polished_blackstone_brick_slab"), "high": slab("polished_blackstone_brick_slab", "top")},
    mossy={"*": B("mossy_cobblestone")},
    cracked={"*": B("cracked_polished_blackstone_bricks")},
    deep={"*": B("deepslate_tiles")},
    deeptile={"*": B("polished_deepslate")},
    chis={"*": B("chiseled_polished_blackstone")},
    polish={"*": B("polished_blackstone"), "low": slab("polished_blackstone_slab"), "high": slab("polished_blackstone_slab", "top"),
            "prop": slab("polished_blackstone_slab"), "post": B("polished_blackstone_wall", conn="wall", full=False), "small": slab("polished_blackstone_slab")},
    plinth={"*": B("chiseled_deepslate")},
    sarc={"*": B("polished_basalt", {"axis": "y"})},
    mural={"*": B("purple_terracotta")},
    glyph={"*": B("amethyst_block")},
    banner={"*": _wall_banner("purple")},
    carpet={"*": B("purple_carpet", full=False)},
    gravel={"*": B("gravel", conn="fall", stand=B("cobbled_deepslate"))},
    ladderback={"*": B("cobbled_deepslate")},
    dwood={"*": B("dark_oak_fence", {"waterlogged": "false"}, conn="fence", full=False), "full": B("dark_oak_log", {"axis": "y"})},
    wood={"*": B("dark_oak_planks"), "prop": slab("dark_oak_slab")},
    table={"*": slab("dark_oak_slab", "top")},
    slab={"*": slab("polished_blackstone_slab")},
    trapdoor={"*": B("dark_oak_trapdoor", {"facing": "north", "half": "top", "open": "false", "powered": "false", "waterlogged": "false"}, conn="trapdoor", full=False)},
    phead={"*": B("polished_blackstone_bricks")},
    sealdoor={"*": B("polished_blackstone_bricks")},
    sandtrap={"*": B("air", full=False), "full": B("polished_blackstone_bricks")},
    door={"*": B("polished_blackstone")},
    altar={"*": B("polished_blackstone")},
)

# ---- the Shard Circle (D598, D605, D606): three palettes, each copy rolling one; the Reliquary's kinds and furniture, honeycomb
# gold, flush murals; the standing stones (calc) dressed per palette ----
# Palette A, grey sarsens: andesite standing stones over the Reliquary's stone brick and deepslate; green cloth, spruce
SHARD_A = _over(
    RELIQUARY_A,
    calc={"*": B("andesite"), "panel": slab("andesite_slab"), "low": slab("andesite_slab")},
    banner={"*": _wall_banner("green")},
    carpet={"*": B("green_carpet", full=False)},
)

# Palette B, sun-baked: sandstone standing stones, cut sandstone rings, terracotta deep levels; orange murals, cyan glyphs, yellow cloth, jungle
SHARD_B = _over(
    SHARD_A,
    calc={"*": B("smooth_sandstone"), "panel": slab("smooth_sandstone_slab"), "low": slab("smooth_sandstone_slab")},
    brick={"*": B("cut_sandstone"), "low": slab("cut_sandstone_slab"), "high": slab("cut_sandstone_slab", "top")},
    mossy={"*": B("mossy_cobblestone")},
    cracked={"*": B("sandstone")},
    deep={"*": B("terracotta")},
    deeptile={"*": B("brown_terracotta")},
    chis={"*": B("chiseled_sandstone")},
    polish={"*": B("smooth_sandstone"), "low": slab("smooth_sandstone_slab"), "high": slab("smooth_sandstone_slab", "top"),
            "prop": slab("smooth_sandstone_slab"), "post": B("sandstone_wall", conn="wall", full=False), "small": slab("smooth_sandstone_slab")},
    plinth={"*": B("cut_sandstone")},
    sarc={"*": B("smooth_sandstone")},
    mural={"*": B("orange_terracotta")},
    glyph={"*": B("cyan_terracotta")},
    banner={"*": _wall_banner("yellow")},
    carpet={"*": B("yellow_carpet", full=False)},
    gravel={"*": B("gravel", conn="fall", stand=B("sandstone"))},
    ladderback={"*": B("sandstone")},
    dwood={"*": B("jungle_fence", {"waterlogged": "false"}, conn="fence", full=False), "full": B("jungle_log", {"axis": "y"})},
    wood={"*": B("jungle_planks"), "prop": slab("jungle_slab")},
    table={"*": slab("jungle_slab", "top")},
    slab={"*": slab("smooth_sandstone_slab")},
    trapdoor={"*": B("jungle_trapdoor", {"facing": "north", "half": "top", "open": "false", "powered": "false", "waterlogged": "false"}, conn="trapdoor", full=False)},
    phead={"*": B("cut_sandstone")},
    sealdoor={"*": B("cut_sandstone")},
    sandtrap={"*": B("air", full=False), "full": B("cut_sandstone")},
    door={"*": B("smooth_sandstone")},
    altar={"*": B("smooth_sandstone")},
)

# Palette C, shard-dark: basalt standing stones, deepslate rings and deep levels; purple murals, amethyst glyphs, purple cloth, dark oak
SHARD_C = _over(
    SHARD_A,
    calc={"*": B("smooth_basalt"), "panel": slab("polished_deepslate_slab"), "low": slab("polished_deepslate_slab")},
    stone={"*": B("deepslate", {"axis": "y"})},
    brick={"*": B("deepslate_bricks"), "low": slab("deepslate_brick_slab"), "high": slab("deepslate_brick_slab", "top")},
    mossy={"*": B("mossy_cobblestone")},
    cracked={"*": B("cracked_deepslate_bricks")},
    deep={"*": B("deepslate_tiles")},
    deeptile={"*": B("polished_deepslate")},
    chis={"*": B("chiseled_deepslate")},
    polish={"*": B("polished_deepslate"), "low": slab("polished_deepslate_slab"), "high": slab("polished_deepslate_slab", "top"),
            "prop": slab("polished_deepslate_slab"), "post": B("polished_deepslate_wall", conn="wall", full=False), "small": slab("polished_deepslate_slab")},
    plinth={"*": B("polished_basalt", {"axis": "y"})},
    sarc={"*": B("polished_basalt", {"axis": "y"})},
    mural={"*": B("purple_terracotta")},
    glyph={"*": B("amethyst_block")},
    banner={"*": _wall_banner("purple")},
    carpet={"*": B("purple_carpet", full=False)},
    gravel={"*": B("gravel", conn="fall", stand=B("cobbled_deepslate"))},
    ladderback={"*": B("cobbled_deepslate")},
    dwood={"*": B("dark_oak_fence", {"waterlogged": "false"}, conn="fence", full=False), "full": B("dark_oak_log", {"axis": "y"})},
    wood={"*": B("dark_oak_planks"), "prop": slab("dark_oak_slab")},
    table={"*": slab("dark_oak_slab", "top")},
    slab={"*": slab("polished_deepslate_slab")},
    trapdoor={"*": B("dark_oak_trapdoor", {"facing": "north", "half": "top", "open": "false", "powered": "false", "waterlogged": "false"}, conn="trapdoor", full=False)},
    phead={"*": B("deepslate_bricks")},
    sealdoor={"*": B("deepslate_bricks")},
    sandtrap={"*": B("air", full=False), "full": B("deepslate_bricks")},
    door={"*": B("polished_deepslate")},
    altar={"*": B("polished_deepslate")},
)

# D440, D442: each dungeon's palettes; a copy rolls one of them (D443). The first is the one older files carry alone.
PALETTES = {
    "carvers_deep": [("A", "andesite and stone brick", CARVERS_A), ("B", "granite and mud brick", CARVERS_B), ("C", "tuff and deepslate", CARVERS_C)],
    "first_reliquary": [("A", "stone brick and deepslate", RELIQUARY_A), ("B", "quartz and calcite", RELIQUARY_B), ("C", "blackstone and deepslate", RELIQUARY_C)],
    "shard_circle": [("A", "grey sarsens", SHARD_A), ("B", "sun-baked", SHARD_B), ("C", "shard-dark", SHARD_C)],
}


# kinds the pages draw only where a record names the cell (a chest, a guard spot, a trap block; the Shard Circle's mirror plinths,
# Turning Plinths placed by their records, D608): never mapped by kind
ROLE_KINDS = {"chB", "chM", "chE", "chL", "guard", "boss", "crumb", "memst", "mshade", "rune", "vent", "watch", "dispSlow", "dispPoison", "plever", "hook",
              "mirror"}


def ours(dungeon, name):
    """One of our blocks in the dungeon's stone (D212)."""
    return f"{MOD}:{STONE[dungeon] + '_' if STONE[dungeon] else ''}{name}"


def trap(name, props=None, full=False):
    """Our trap block, armed (D115)."""
    p = dict(props or {})
    p["armed"] = "true"
    return B(f"{MOD}:{name}", p, full=full, trap=True)


def by_role(dungeon, t, pal=0):
    """The block a record's role names in palette pal, or None when the cell has no role the palette knows."""
    r, f = t.get("role"), t.get("facing")
    if r is None:
        return None
    if r == "marker":                      # a guard spot or the boss: a place, not a block
        return B("air", full=False)
    if r == "chest":                       # D16, D358
        return B("lootr:lootr_chest", {"facing": f, "type": "single", "waterlogged": "false"}, full=False, nbt={"LootTable": TABLES[t["tier"]]})
    if r == "boss altar":
        return B(ours(dungeon, "boss_altar"), {"facing": f, "part": str(t["part"]), "lit": "false"})
    if r == "vault door":
        return B(ours(dungeon, "sealed_vault_door"), {"facing": f, "part": str(t["part"]), "open": "false"})
    if r == "marked tile":
        return B(ours(dungeon, "marked_tile"), {"facing": f, "glyph": "0", "light": "dim"})
    if r == "puzzle piece":
        return B(ours(dungeon, "puzzle_piece"), {"kind": t["piece"], "turn": "0", "flipped": "false", "lifted": "false"}, full=False,
                 nbt={"weight": t["weight"]} if "weight" in t else None)
    if r == "puzzle lever":                # the rail yard's two-way levers (D413), at their left notch, dim
        return B(ours(dungeon, "puzzle_lever"), {"face": t.get("face", "floor"), "facing": f, "ways": t.get("ways", "two"), "notch": "left", "light": "dim"}, full=False)
    if r == "yard rail":                   # a rail of the rail yard in the shape the page lays it (a switch's curve is the rule's to set)
        return B("rail", {"shape": t["shape"], "waterlogged": "false"}, full=False)
    if r == "rig weight":                  # the counterweights' gate weight on its chain, in the palette's polished stone
        return block_of(dungeon, {"k": "polish", "s": "full"}, pal)
    if r == "wall":                        # a block of the dungeon's own wall stone (a Sealing Room's ceiling over its doors)
        return block_of(dungeon, {"k": "brick", "s": "full"}, pal)
    if r == "dispenser":
        arrows = t.get("arrows")
        item = {"Slot": ("byte", 0), "id": "minecraft:tipped_arrow" if arrows else "minecraft:arrow", "Count": ("byte", 16)}
        if arrows:
            item["tag"] = {"Potion": "minecraft:" + arrows}
        return B("dispenser", {"facing": f, "triggered": "false"}, nbt={"Items": [item]})
    if r == "tripwire hook":               # an arrow trap's hook, hung on the rock behind it and joined to its string (D480)
        return B("tripwire_hook", {"attached": "true", "facing": f, "powered": "false"}, conn="hook", full=False)
    if r == "recall rune":
        return trap("recall_rune", full=True)
    if r == "memory stone":
        return trap("memory_stone", {"facing": f})
    if r in ("watcher statue", "watcher statue top"):
        return trap("watcher_statue", {"facing": f, "half": "upper" if r.endswith("top") else "lower"})
    if r in ("mirror shade", "mirror shade top"):
        return trap("mirror_shade", {"facing": f, "half": "upper" if r.endswith("top") else "lower"})
    if r == "crumbling tiles":
        return trap("crumbling_tiles", {"cracks": "0", "broken": "false"}, full=True)
    if r == "flame vents":
        return trap("flame_vents", full=True)
    if r == "pendulum blade":
        return trap("pendulum_blade", {"axis": t["axis"]}, full=True)
    if r == "sealing door":
        return trap("sealing_door", {"axis": t["axis"], "shut": "false", "top": "true" if t.get("top") else "false"})
    if r == "sealing plate":
        return trap("sealing_plate", {"pressed": "false"}, full=True)
    if r == "sand spout":
        return trap("sand_spout", {"pouring": "false"}, full=True)
    if r == "sealing lever":
        return trap("sealing_lever", {"facing": f, "lit": "false"}, full=True)
    if r == "turning plinth":             # the light of the shard's plinths (D272, D608): the shard's or a mirror, at its recorded step, dim
        return B(ours(dungeon, "turning_plinth"), {"top": t["top"], "turn": str(t["turn"]), "light": "dim"}, full=False)
    if r == "puzzle bell":                 # the bell peal's bells (D561, D577): vanilla bells, hung as the page hangs them
        return B("bell", {"attachment": t["attachment"], "facing": t["facing"], "powered": "false"}, full=False)
    raise KeyError(f"no block for the role {r!r}")


def block_of(dungeon, t, pal=0):
    """The block for one exported token (kind, shape class, lean and role) in palette pal, before its neighbours are read."""
    if t["k"] == "air" and not t.get("role"):
        return B("air", full=False)
    b = by_role(dungeon, t, pal)
    if b is not None:
        return b
    if t["k"] in ROLE_KINDS:
        raise KeyError(f"{dungeon}: the kind {t['k']!r} at a cell no record names")
    shapes = PALETTES[dungeon][pal][2].get(t["k"])
    if shapes is None:
        raise KeyError(f"{dungeon}: no block for the kind {t['k']!r}")
    b = shapes.get(t.get("s", "full"), shapes.get("*"))
    if b is None and t["k"] == "tile":     # a puzzle tile with no rule's record: a Marked Tile left as decoration
        lean = t.get("l")
        return B(ours(dungeon, "marked_tile"), {"facing": OPPOSITE[lean] if lean else "up", "glyph": "0", "light": "dim"})
    if b is None:
        raise KeyError(f"{dungeon}: no block for {t}")
    return {**b, "props": dict(b["props"]), "lean": t.get("l")}


def finish(b, near):
    """The block's final state from its neighbours. near(dx, dy, dz) gives the neighbour's block (before this pass), or
    {"full": True} for untouched land under the surface, or None for open air."""
    c, p = b.get("conn"), b["props"]
    full = lambda n: bool(n) and n.get("full")
    if c in ("fence", "bars"):
        fam = "_fence" if c == "fence" else "iron_bars"
        for side, (dx, dy, dz) in SIDES.items():
            n = near(dx, dy, dz)
            p[side] = "true" if n and (full(n) or fam in n.get("name", "") or (c == "bars" and "pane" in n.get("name", ""))) else "false"
    elif c == "wall":
        joined = []
        for side, (dx, dy, dz) in SIDES.items():
            n = near(dx, dy, dz)
            j = bool(n) and (full(n) or n.get("name", "").endswith("_wall"))
            p[side] = "low" if j else "none"
            if j:
                joined.append(side)
        straight = sorted(joined) in (["north", "south"], ["east", "west"])
        p["up"] = "false" if straight else "true"
        p["waterlogged"] = "false"
    elif c == "chain":
        same = lambda n: bool(n) and n.get("conn") == "chain"
        if same(near(0, 1, 0)) or same(near(0, -1, 0)):
            p["axis"] = "y"
        elif same(near(1, 0, 0)) or same(near(-1, 0, 0)):
            p["axis"] = "x"
        elif same(near(0, 0, 1)) or same(near(0, 0, -1)):
            p["axis"] = "z"
    elif c == "lantern":
        above, below = near(0, 1, 0), near(0, -1, 0)
        p["hanging"] = "true" if (above and (full(above) or above.get("conn") == "chain")) and not full(below) else "false"
    elif c == "rail":
        rail = lambda n: bool(n) and n.get("conn") == "rail"
        p["shape"] = "east_west" if (rail(near(1, 0, 0)) or rail(near(-1, 0, 0))) and not (rail(near(0, 0, 1)) or rail(near(0, 0, -1))) else "north_south"
    elif c == "fall":                       # gravel or sand: where nothing whole holds it up, the palette's block that does not fall (D438)
        if not full(near(0, -1, 0)):
            st = b["stand"]
            return {**st, "props": dict(st["props"])}
    elif c == "lean":                       # a ladder: it faces away from the wall it leans on
        lean = b.get("lean")
        if lean in SIDES:
            p["facing"] = OPPOSITE[lean]
        else:
            for side, (dx, dy, dz) in SIDES.items():
                if full(near(dx, dy, dz)):
                    p["facing"] = OPPOSITE[side]
                    break
    elif c == "trapdoor":                   # shut in a floor's top half, or open against the side it leans on
        lean = b.get("lean")
        if lean in SIDES:
            p.update({"open": "true", "half": "bottom", "facing": OPPOSITE[lean]})
    elif c == "tripwire":                   # as vanilla's TripWireBlock: joined to string, and to a hook facing it; attached when the line
        hooked = []                         # runs to a hook facing it at both ends (TripWireHookBlock.calculateState, at most 40 long)
        for side, (dx, dy, dz) in SIDES.items():
            n = near(dx, dy, dz)
            p[side] = "true" if n and (n.get("conn") == "tripwire" or (n.get("conn") == "hook" and n["props"].get("facing") == OPPOSITE[side])) else "false"
        for a, b2 in (("north", "south"), ("east", "west")):
            ends = []
            for side in (a, b2):
                dx, dy, dz = SIDES[side]
                for i in range(1, 42):
                    n = near(dx * i, dy * i, dz * i)
                    if not n or n.get("conn") != "tripwire":
                        ends.append(bool(n) and n.get("conn") == "hook" and n["props"].get("facing") == OPPOSITE[side])
                        break
            hooked.append(all(ends) and len(ends) == 2)
        p["attached"] = "true" if any(hooked) else "false"
    elif c == "wire":                       # as vanilla's RedStoneWireBlock.getConnectionState for a freshly placed wire (D480)
        above = near(0, 1, 0)
        open_above = not full(above)
        source = lambda n: bool(n) and (n.get("conn") == "wire" or n.get("name") in ("minecraft:lever", "minecraft:tripwire_hook", "minecraft:redstone_torch", "minecraft:redstone_block")
                                         or n.get("name", "").endswith("_pressure_plate"))
        for side, (dx, dy, dz) in SIDES.items():
            n = near(dx, dy, dz)
            if open_above and full(n) and (near(dx, 1, dz) or {}).get("conn") == "wire":
                p[side] = "up"
            elif source(n) or (not full(n) and (near(dx, -1, dz) or {}).get("conn") == "wire"):
                p[side] = "side"
            else:
                p[side] = "none"
        ns = p["north"] == "none" and p["south"] == "none"
        ew = p["east"] == "none" and p["west"] == "none"
        for side, empty in (("west", ns), ("east", ns), ("north", ew), ("south", ew)):
            if p[side] == "none" and empty:
                p[side] = "side"
    return b


def state_key(b):
    """A block's state as it goes in a palette: its id and its properties, in name order."""
    return b["name"], tuple(sorted(b["props"].items()))


def main():
    """Every kind (with every shape class it is drawn in) of the dungeon pages that have a dress here, in every palette, and
    every role; and, where a palette page exists (tools/preview/build_palette_page.js), that it names the same blocks."""
    import json
    import subprocess
    from pathlib import Path
    root = Path(__file__).resolve().parent
    missing = differ = 0
    for dungeon in STONE:
        page = root / "preview" / f"{dungeon}_versions.html"
        code = r"""
const load = require(process.argv[1]); const T = load.loadPage(process.argv[2]); const out = new Set();
const { shapeClass } = require(process.argv[3]);
T.Builder.prototype.puzzlePool = function (pool) { for (const p of pool) p[2](this); };   // every puzzle of the pool, not only the page's draw
for (const c of Object.values(T.SETS).flatMap(s => s.concepts)) for (const open of [false, true]) { const b = new T.Builder(c.seed); b.open = open; c.build(b);
  for (const e of b.v.values()) out.add(e.t + '|' + shapeClass(e.s)); }
console.log(JSON.stringify([...out].sort()));"""
        pairs = json.loads(subprocess.run(["node", "-e", code, str(root / "export_dungeon.js"), str(page), str(root / "export_dungeon.js")],
                                          check=True, capture_output=True, text=True).stdout)
        shown = None
        if (root / "preview" / "build_palette_page.js").exists():
            shown = json.loads(subprocess.run(["node", "-e", "const D = require(process.argv[1]).DUNGEONS[process.argv[2]]; console.log(JSON.stringify(D ? D.PAL : null))",
                                               str(root / "preview" / "build_palette_page.js"), dungeon], check=True, capture_output=True, text=True).stdout)
        for pal, (letter, name, _) in enumerate(PALETTES[dungeon]):
            missing0, differ0 = missing, differ
            for pair in pairs:
                k, s = pair.split("|")
                if k in ROLE_KINDS:
                    continue                # these always come with their record's role
                try:
                    b = block_of(dungeon, {"k": k, "s": s}, pal)
                except KeyError as e:
                    print("missing:", letter, e)
                    missing += 1
                    continue
                d = shown and shown[letter]["dress"].get(k)
                if d:
                    want = d if isinstance(d, str) else d.get(s, d.get("*"))
                    got = b["name"].removeprefix("minecraft:")
                    if want != got:
                        print(f"differs from the palette page: {letter} {k} {s}: {got} here, {want} on the page")
                        differ += 1
            print(f"{dungeon} {letter} ({name}): {len(pairs)} kind and shape pairs, {missing - missing0} without a block, {differ - differ0} differing from the page")
    raise SystemExit(1 if missing or differ else 0)

if __name__ == "__main__":
    main()
