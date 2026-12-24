#!/usr/bin/env python3
"""Checks the text: every key the code looks up exists in the language file, and no value breaks Minecraft's
formatting. A missing key would show in game as the raw key, so it is caught here. Keys built from a prefix and an id
are added to NEEDED as the features that build them arrive.

  python3 tools/gen_lang.py && python3 tools/check_lang.py
"""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MOD = "bsp_dungeons_bosses_loot"
SRC = ROOT / "src/main/java/com/mrgregles" / MOD
LANG = ROOT / f"src/main/resources/assets/{MOD}/lang/en_us.json"

# keys the code builds rather than writes whole, and keys the game itself looks up
NEEDED = {f"{MOD}.name"}
# the words a hand on the Boss Altar hears (block/BossAltarBlockEntity.words builds them from a prefix)
NEEDED |= {f"message.{MOD}.altar.{w}" for w in ("awake", "solved", "sleeps", "minutes", "hour", "hours")}


def main():
    lang = json.loads(LANG.read_text())
    every = "\n".join(p.read_text() for p in SRC.rglob("*.java"))
    needed = set(NEEDED)
    # keys written whole: translatable("gui.bsp_dungeons_bosses_loot.x")
    needed |= set(re.findall(r'translatable\("([a-z0-9_.]+)"\s*[,)]', every))
    needed |= set(re.findall(r'"(key\.[a-z0-9_.]+)"', every))
    # every block the mod registers for a game is named by the game as block.<mod>.<id> (the dev-run test blocks in
    # gametest/ are not, and have no name)
    blocks = (SRC / "trap/TrapBlocks.java").read_text()
    registries = blocks + (SRC / "block/DungeonBlocks.java").read_text()
    needed |= {f"block.{MOD}.{b}" for b in re.findall(r'BLOCKS\.register\("([a-z0-9_]+)"', registries)}
    # and every entity as entity.<mod>.<id> (its name in death messages and the like)
    needed |= {f"entity.{MOD}.{e}" for e in re.findall(r'(?<![A-Z_])ENTITIES\.register\("([a-z0-9_]+)"', blocks)}
    # every damage type the mod adds names its death messages by its message id: the plain one, and ".player" for a
    # death while fighting someone
    for f in (ROOT / f"src/main/resources/data/{MOD}/damage_type").glob("*.json"):
        msg = json.loads(f.read_text())["message_id"]
        needed |= {f"death.attack.{msg}", f"death.attack.{msg}.player"}
    missing = sorted(k for k in needed if k not in lang)
    unused = sorted(k for k in lang if k not in needed and not k.startswith("itemGroup."))
    bad = 0
    for k, v in lang.items():
        if re.search(r"(?<!%)%(?!(\d+\$)?s|%)", v):  # %s, %1$s and %% are fine
            print("BAD %   ", k, repr(v), "(write %% for a percent sign)")
            bad += 1
    for k in missing:
        print("MISSING", k)
    for k in unused:
        print("unused ", k)
    print(f"{len(needed)} keys used, {len(missing)} missing, {len(unused)} unused")
    return 1 if missing or bad else 0


if __name__ == "__main__":
    sys.exit(main())
