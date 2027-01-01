#!/usr/bin/env python3
"""Writes the lists of mobs a dungeon copy's guard spots spawn (guard/GuardKinds, D398). Edit this script, never the output.

Each guard spot, when a player first comes near, spawns one or two mobs (D75), each a kind drawn from its dungeon's list:
  data/bsp_dungeons_bosses_loot/guards/<dungeon>.json             a dungeon's own list (the dungeon file's folder, as
                                                                   carvers_deep for carvers_deep/1s)
  data/bsp_dungeons_bosses_loot/guards/dimension/<dimension>.json  the list for a dungeon with none of its own, by the
                                                                   dimension its copy stands in (any other dimension
                                                                   uses the overworld's)

These are placeholders, vanilla mobs (D338), until the bosses line tunes or replaces them (DBL-10 onward). Each later
DBL-8 task adds its dungeon's pair here. A kind no game knows, or one that is not a mob, is skipped where it is read.

  python3 tools/gen_guard_lists.py
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MOD = "bsp_dungeons_bosses_loot"
MAIN = ROOT / "src/main/resources"
NOTE = "Placeholder guards (vanilla mobs) until the bosses line tunes them. Written by tools/gen_guard_lists.py."

# a dungeon's own pair (D398): the Carvers' Deep is a mine, open to the sky in its pit, so neither kind burns in daylight
DUNGEONS = {
    "carvers_deep": ["minecraft:husk", "minecraft:cave_spider"],
    # D588: the First Reliquary is a cathedral buried whole, its undead those of a crypt
    "first_reliquary": ["minecraft:zombie", "minecraft:skeleton"],
    # D603: the Shard Circle's temple rings, the same crypt undead as the Reliquary
    "shard_circle": ["minecraft:zombie", "minecraft:skeleton"],
}

# the pair for a dungeon with no list of its own, by the dimension its copy stands in (D338)
DIMENSIONS = {
    "overworld": ["minecraft:husk", "minecraft:stray"],
    "the_nether": ["minecraft:wither_skeleton", "minecraft:piglin_brute"],
    "the_end": ["minecraft:endermite", "minecraft:shulker"],
}


def write(path, kinds):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps({"note": NOTE, "kinds": kinds}, indent=2) + "\n")
    return path


def main():
    base = MAIN / f"data/{MOD}/guards"
    written = [write(base / f"{d}.json", k) for d, k in DUNGEONS.items()]
    written += [write(base / "dimension" / f"{d}.json", k) for d, k in DIMENSIONS.items()]
    for p in written:
        print(p.relative_to(ROOT))


if __name__ == "__main__":
    main()
