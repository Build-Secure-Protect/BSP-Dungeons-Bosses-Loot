#!/usr/bin/env python3
"""Writes how the dungeons are made with new land (DBL-4a; D489 to D498), from the one table below. Edit this script,
never the output.

For each dungeon in DUNGEONS:
  data/bsp_dungeons_bosses_loot/worldgen/structure_set/<dungeon>.json
      one structure set holding every form at weight 1 (D490); which form stands at a start is the mod's own pick, the
      size rolled first and kept (D527 to D529, structure/FormPick.java), whatever order the game asks them in; random spread with the dungeon's spacing and separation in chunks (D48, D61) and its
      own salt (D491; tools/check_structure_salts.py looks for a clash in a pack)
  data/bsp_dungeons_bosses_loot/tags/worldgen/structure/<dungeon>.json
      the forms, for /locate structure #bsp_dungeons_bosses_loot:<dungeon> (D495); no other tag names a form (D41)
  data/bsp_dungeons_bosses_loot/tags/worldgen/biome/has_structure/<dungeon>.json
      the biomes its forms' JSON names (D492)
  data/bsp_dungeons_bosses_loot/worldgen/structure/<dungeon>_<form>.json
      each form's structure, through structure_json (tools/gen_structures.py writes the same with a form's file); a
      dungeon's "footprint" ("middle_half", D591) goes into its made forms' JSON
and once:
  data/bsp_dungeons_bosses_loot/tags/worldgen/biome/no_dungeons.json
      the biomes no copy stands in, at its middle or at a corner of its footprint (D492, D31, D381, D500): seas, rivers, beaches, stony shores

The switch per dungeon is a line of the mod's common config (structure/NaturalGeneration): a dungeon added here needs its
line there too (a GameTest checks the two agree). The nether's and the end's dungeons join with their own tasks (D497).

  python3 tools/gen_structure_sets.py
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MOD = "bsp_dungeons_bosses_loot"
DATA = ROOT / "src/main/resources/data" / MOD
STEP = "top_layer_modification"  # chosen by DBL-3c's count of foreign blocks in a copy (Structure Pipeline brief, D369)

DUNGEONS = [
    {
        "dungeon": "carvers_deep",
        # three designs at three sizes: design and size rolled a third each (D100, D527)
        "forms": ["1s", "1m", "1l", "2s", "2m", "2l", "3s", "3m", "3l"],
        "spacing": 64, "separation": 32,  # uncommon (D48)
        "salt": 1846203917,  # D491: in none of the pack's 47 JSON sets on 2026-12-23
        "biomes": ["#minecraft:is_overworld"],
    },
    {
        "dungeon": "first_reliquary",
        # three versions, one design each: a third each (D100); the arena form is placed only, never made with new land (D567)
        "forms": ["1", "2", "3"],
        "spacing": 96, "separation": 48,  # rare (D61, D569)
        "salt": 2018775206,  # D491: in none of the pack's JSON sets on 2026-12-28 (tools/check_structure_salts.py)
        "biomes": ["#minecraft:is_overworld"],
        # D591: the land rule and the slope bar read over the middle half of the 160-block footprint, where the cathedral is buried
        "footprint": "middle_half",
    },
]

NO_DUNGEONS = ["#minecraft:is_ocean", "#minecraft:is_deep_ocean", "#minecraft:is_river", "#minecraft:is_beach", "minecraft:stony_shore"]


def structure_json(dungeon, form):
    """A form's structure (our own type, D355): its file, the dungeon's land tag (D492) where the form is made with new land
    (none for a form the set leaves out, as the First Reliquary's arena form, D567), no spawn overrides (D20)."""
    made = {(d["dungeon"], f): d.get("footprint", "whole") for d in DUNGEONS for f in d["forms"]}
    biomes = f"#{MOD}:has_structure/{dungeon}" if (dungeon, form) in made else []
    out = {"type": f"{MOD}:dungeon", "dungeon": f"{MOD}:{dungeon}/{form}",
           "biomes": biomes, "spawn_overrides": {}, "step": STEP, "terrain_adaptation": "none"}
    # D591: how much of the footprint the land and slope rules read with new land, written only where it is not the whole
    if made.get((dungeon, form), "whole") != "whole":
        out["footprint"] = made[(dungeon, form)]
    return out


def write_json(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2) + "\n")


def main():
    salts = [d["salt"] for d in DUNGEONS]
    if len(set(salts)) != len(salts):
        raise SystemExit("two dungeons share a salt")
    for d in DUNGEONS:
        name = d["dungeon"]
        if not 0 < d["separation"] < d["spacing"]:
            raise SystemExit(f"{name}: separation must be above 0 and below the spacing")
        for form in d["forms"]:
            if not (DATA / "dungeons" / name / f"{form}.nbt").is_file():
                raise SystemExit(f"{name}: no file for the form {form} (tools/gen_structures.py writes it)")
            write_json(DATA / "worldgen/structure" / f"{name}_{form}.json", structure_json(name, form))
        write_json(DATA / "worldgen/structure_set" / f"{name}.json", {
            "structures": [{"structure": f"{MOD}:{name}_{form}", "weight": 1} for form in d["forms"]],
            "placement": {"type": "minecraft:random_spread", "spacing": d["spacing"], "separation": d["separation"], "salt": d["salt"]},
        })
        write_json(DATA / "tags/worldgen/structure" / f"{name}.json", {"replace": False, "values": [f"{MOD}:{name}_{form}" for form in d["forms"]]})
        write_json(DATA / "tags/worldgen/biome/has_structure" / f"{name}.json", {"replace": False, "values": d["biomes"]})
        print(f"{name}: {len(d['forms'])} forms, spacing {d['spacing']}, separation {d['separation']}, salt {d['salt']}")
    write_json(DATA / "tags/worldgen/biome/no_dungeons.json", {"replace": False, "values": NO_DUNGEONS})


if __name__ == "__main__":
    main()
