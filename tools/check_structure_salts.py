#!/usr/bin/env python3
"""Looks for a structure set in a pack that shares a salt with one of the dungeons' sets (D491). Reads only.

  python3 tools/check_structure_salts.py <mods folder, jar or data pack folder> [more]

Reads every data/<namespace>/worldgen/structure_set/*.json in the jars and folders given (a folder is searched for jars
and for data/ folders) and compares each salt with tools/gen_structure_sets.py's table. Sets a mod registers in code,
and the game's own, are not in any JSON: the server names those clashes in its log at each start
(structure/NaturalGeneration). Exits 1 on a clash.
"""
import json
import re
import sys
import zipfile
from pathlib import Path

import gen_structure_sets

SET = re.compile(r"^data/([^/]+)/worldgen/structure_set/(.+)\.json$")


def sets_in_jar(jar):
    try:
        with zipfile.ZipFile(jar) as z:
            for name in z.namelist():
                m = SET.match(name)
                if m:
                    yield f"{jar.name}: {m.group(1)}:{m.group(2)}", z.read(name)
    except zipfile.BadZipFile:
        return


def sets_in_folder(folder):
    for path in folder.rglob("*"):
        if path.suffix == ".jar":
            yield from sets_in_jar(path)
        elif path.suffix == ".json":
            rel = path.relative_to(folder).as_posix()
            i = rel.find("data/")
            m = SET.match(rel[i:]) if i >= 0 else None
            if m:
                yield f"{rel}: {m.group(1)}:{m.group(2)}", path.read_bytes()


def main():
    if len(sys.argv) < 2:
        raise SystemExit(__doc__)
    ours = {d["salt"]: d["dungeon"] for d in gen_structure_sets.DUNGEONS}
    seen = clashes = 0
    for arg in sys.argv[1:]:
        p = Path(arg)
        found = sets_in_jar(p) if p.suffix == ".jar" else sets_in_folder(p)
        for where, raw in found:
            if f"{gen_structure_sets.MOD}:" in where.split(": ")[-1]:
                continue
            try:
                salt = json.loads(raw).get("placement", {}).get("salt")
            except (ValueError, AttributeError):
                continue
            seen += 1
            if salt in ours:
                clashes += 1
                print(f"CLASH: {where} uses salt {salt}, the {ours[salt]} set's")
    print(f"{seen} structure sets read, {clashes} sharing a dungeon's salt")
    sys.exit(1 if clashes else 0)


if __name__ == "__main__":
    main()
