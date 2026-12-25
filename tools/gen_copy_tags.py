#!/usr/bin/env python3
"""Writes the tags a dungeon copy's rules read. Edit this script, never the output.

  - bsp_dungeons_bosses_loot:barred_in_copies (blocks): blocks that may not be set down inside a copy's bounds by anyone
    but a creative player (copy/BarredInCopies, D220). Create's Mechanical Drill and Mechanical Saw break blocks with no
    break event, so no protected spot can stop them one by one. Other mods' blocks are optional entries: a game without
    the mod skips them. A pack may add more with a data pack (the tag does not replace, it adds).
  - bsp_dungeons_bosses_loot:land_seals (blocks): the land's own blocks a water or lava block of the land may become when
    a copy is written beside it (structure/CopyPiece, D371): the commonest of these touching the fluid in that chunk is
    used, else stone (deepslate below height 0). Plain ground only: no ore, no falling block, no block with contents,
    nothing that cannot be mined, so sealing never makes anything worth having or anything that falls.
  - bsp_dungeons_bosses_loot:placement_clears (blocks): the trees and plants a copy placed by /dbl place clears from its
    footprint (place/Placements, D534): saved first and put back when the copy is removed. A water or lava block among
    them (vanilla's #replaceable_by_trees holds water) is never cleared.

The new blocks' own tags (create:non_breakable and create:non_movable for the vault door, the altar and the tiles) are
written with those blocks (DBL-2d2 to 2d5), never here: a tag entry naming a block that is not registered breaks a
shipped game. Both are written whole by tools/gen_trap_assets.py (write_shared_tags) from the blocks' table in
tools/gen_new_block_assets.py, so add to them there.

  python3 tools/gen_copy_tags.py
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MOD = "bsp_dungeons_bosses_loot"
MAIN = ROOT / "src/main/resources"

# (block id, required): optional entries are skipped when their mod is absent
BARRED_IN_COPIES = [
    ("create:mechanical_drill", False),
    ("create:mechanical_saw", False),
]

# the land's plain ground: vanilla's tags of natural stone and dirt, and the natural stones they leave out
LAND_SEALS = [
    "#minecraft:base_stone_overworld",
    "#minecraft:base_stone_nether",
    "#minecraft:dirt",
    "#minecraft:terracotta",
    "minecraft:sandstone",
    "minecraft:red_sandstone",
    "minecraft:calcite",
    "minecraft:clay",
    "minecraft:end_stone",
]


# trees and plants: vanilla's tags of them, and the plants they leave out
PLACEMENT_CLEARS = [
    "#minecraft:logs",
    "#minecraft:leaves",
    "#minecraft:flowers",
    "#minecraft:saplings",
    "#minecraft:beehives",
    "#minecraft:replaceable_by_trees",
    "#minecraft:cave_vines",
    "minecraft:vine",
    "minecraft:glow_lichen",
    "minecraft:moss_carpet",
    "minecraft:azalea",
    "minecraft:flowering_azalea",
    "minecraft:red_mushroom",
    "minecraft:brown_mushroom",
    "minecraft:red_mushroom_block",
    "minecraft:brown_mushroom_block",
    "minecraft:mushroom_stem",
    "minecraft:cactus",
    "minecraft:sugar_cane",
    "minecraft:bamboo",
    "minecraft:cocoa",
    "minecraft:sweet_berry_bush",
    "minecraft:mangrove_roots",
    "minecraft:muddy_mangrove_roots",
    "minecraft:hanging_roots",
    "minecraft:spore_blossom",
    "minecraft:big_dripleaf",
    "minecraft:big_dripleaf_stem",
    "minecraft:small_dripleaf",
]


def entry(block, required):
    return block if required else {"id": block, "required": False}


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n")
    return path


def main():
    written = [
        write(MAIN / f"data/{MOD}/tags/blocks/placement_clears.json",
              {"replace": False, "values": PLACEMENT_CLEARS}),
        write(MAIN / f"data/{MOD}/tags/blocks/barred_in_copies.json",
              {"replace": False, "values": [entry(b, r) for b, r in BARRED_IN_COPIES]}),
        write(MAIN / f"data/{MOD}/tags/blocks/land_seals.json", {"replace": False, "values": LAND_SEALS}),
    ]
    for p in written:
        print(p.relative_to(ROOT))


if __name__ == "__main__":
    main()
