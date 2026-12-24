#!/usr/bin/env python3
"""Writes the four chest tiers' loot tables (D14, D339, D358) as placeholders: a few vanilla items each, so a play-test finds
something in every chest. The loot line (DBL-11) replaces their contents, never their ids. Basic and Mid lie under
chests/ (other mods' chest loot joins only them, D14); Epic and Legendary do not.

  python3 tools/gen_loot_tables.py
"""
import json
from pathlib import Path

MOD = "bsp_dungeons_bosses_loot"
DATA = Path(__file__).resolve().parent.parent / f"src/main/resources/data/{MOD}/loot_tables"
NOTE = "Placeholder table: a few vanilla items until the loot line replaces it (its id stays)."


def item(name, weight, lo=1, hi=1):
    e = {"type": "minecraft:item", "name": f"minecraft:{name}", "weight": weight}
    if (lo, hi) != (1, 1):
        e["functions"] = [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}]
    return e


# tier: (path, rolls min, rolls max, entries)
TABLES = {
    "basic": ("chests/dungeon_basic", 2, 4, [item("bread", 20, 1, 3), item("arrow", 15, 4, 12), item("torch", 15, 2, 8),
                                             item("coal", 15, 2, 6), item("iron_nugget", 10, 3, 9), item("bone", 10, 1, 4)]),
    "mid": ("chests/dungeon_mid", 3, 5, [item("iron_ingot", 20, 1, 4), item("gold_ingot", 15, 1, 3), item("redstone", 15, 2, 8),
                                         item("lapis_lazuli", 10, 2, 6), item("emerald", 8, 1, 2), item("golden_apple", 2)]),
    "epic": ("vault/epic", 3, 5, [item("diamond", 15, 1, 3), item("emerald", 15, 2, 5), item("gold_block", 10), item("golden_apple", 10, 1, 2),
                                  item("experience_bottle", 10, 2, 6)]),
    "legendary": ("altar/legendary", 4, 6, [item("diamond", 20, 2, 5), item("netherite_scrap", 8, 1, 2), item("enchanted_golden_apple", 4),
                                            item("totem_of_undying", 4), item("emerald_block", 10)]),
}


def table(rolls_lo, rolls_hi, entries):
    return {"type": "minecraft:chest", "placeholder": NOTE,
            "pools": [{"rolls": {"type": "minecraft:uniform", "min": rolls_lo, "max": rolls_hi}, "bonus_rolls": 0.0, "entries": entries}]}


def main():
    for tier, (path, lo, hi, entries) in TABLES.items():
        out = DATA / f"{path}.json"
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(json.dumps(table(lo, hi, entries), indent=2) + "\n")
        print(f"{tier}: {MOD}:{path} ({len(entries)} items)")


if __name__ == "__main__":
    main()
