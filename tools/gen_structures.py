#!/usr/bin/env python3
"""Writes a dungeon's version and form as the file the mod reads (D354): one gzipped NBT file per version and form, in our
own format (not a vanilla structure template), from what tools/export_dungeon.js exports, through tools/structure_palette.py.

  python3 tools/gen_structures.py carvers_deep 1S [more ids]
  python3 tools/gen_structures.py carvers_deep 1S 1M 1L 2S 2M 2L 3S 3M 3L     (the Carvers' Deep's nine forms, DBL-8a2)

For each id it runs the exporter (node, its checks must pass), then writes
src/main/resources/data/bsp_dungeons_bosses_loot/dungeons/<dungeon>/<id>.nbt, and the structure that makes copies of it,
src/main/resources/data/bsp_dungeons_bosses_loot/worldgen/structure/<dungeon>_<id>.json (our own type, D355: the file in
"dungeon", the generation step STEP, no spawn overrides, D20, and its dungeon's land tag as biomes, through
tools/gen_structure_sets.py's structure_json, which also writes the sets that make copies with new land, DBL-4a). The gzip header's time is fixed (mtime=0), so a rerun writes the same
bytes (D343).

What the writer adds to the page (D376, D438, D446, D574): a mural or glyph panel is set flush into the wall behind it; gravel or sand with carved air or a part-block under it is written as
its palette's block that does not fall (structure_palette, conn "fall"); a stone of the palette (kind "ladderback") is
set behind every ladder of the base whose back is the land; a ladder leaning on anything else that is not a whole block,
an overlay opening the cell under the base's loose fill, or an overlay laying a ladder stops the writer.

The file (format 1), every position relative to the copy's lowest corner, packed as x | z << 8 | y << 16:
  DataVersion, format, dungeon, version, form, name, size [x, y, z], origin (the page's origin: the footprint's middle,
  standing level on the surface)
  palette          block states: Name, Properties, and nbt for a block entity (a chest's table, a dispenser's arrows,
                   a puzzle stone's weight); the dungeon's first palette (tools/structure_palette.py PALETTES)
  palettes         when the dungeon has more than one palette (D440, D442): each further palette as a list of the same
                   length, entry i the block that palette writes where the first writes entry i (Name, Properties; the
                   block entity data is always the first's); a copy rolls which it writes (D443)
  palette_names    the palettes' letters, first to last
  columns          the base, cut into 16 by 16 columns: x, z (the column), pos and state (int arrays, one entry a cell;
                   carved air is a state like any other, and a cell the copy leaves as the land was is not written)
  traps            each trap spot: pos, axis, level, width, variants (kind, band, depth, pos, state, traps: the trap
                   blocks to record as the copy's trap spots, rooms: each Sealing Room's inner space, pits: each pit's
                   plate and the nine trapdoors of its lid, which the server opens while the plate is pressed, D479)
  puzzles          each puzzle of the pool: code, rule ("" for none yet: never rolled, D342), pos, state, spots (the
                   rule's order), weights (each stone's place and weight)
  rooms            each dressed room: box, kind (the page's), variants (kind, pos, state)
  ores             the ore candidates when the form has ore (D82): kit, count, levels, pos, level, and state: the palette
                   entries of the ore on levels 1 and 2 and on levels 3 and 4 (D434; a copy rolls its own veins from them)
  parts            bounds, entrance, chests (pos, tier, table), guards, boss, altar (box, master, facing, step),
                   vault_doors (box, master, facing), vaults (inner spaces)
"""
import gzip
import json
import struct
import subprocess
import sys
from pathlib import Path

import gen_structure_sets
import structure_palette as palette

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / "src/main/resources/data/bsp_dungeons_bosses_loot/dungeons"
EXPORT = ROOT / "build/dungeon_export"
WORLDGEN = ROOT / "src/main/resources/data/bsp_dungeons_bosses_loot/worldgen/structure"
DATA_VERSION = 3465  # Minecraft 1.20.1
FORMAT = 1
# The generation step, chosen by DBL-3c's count of foreign blocks in a generated copy's air (vault: Structure Pipeline brief)
STEP = "top_layer_modification"


# ---- NBT ------------------------------------------------------------------------------------------------------------
class IntArray(list):
    pass


class ByteArray(bytes):
    pass


def _s(s):
    b = s.encode("utf-8")
    return struct.pack(">H", len(b)) + b


def _tag(v):
    """(type id, payload) for a value: dict is a compound, list a list, str a string, int an int, ("byte", n) a byte."""
    if isinstance(v, tuple) and v[0] == "byte":
        return 1, struct.pack(">b", v[1])
    if isinstance(v, bool):
        return 1, struct.pack(">b", 1 if v else 0)
    if isinstance(v, int):
        return 3, struct.pack(">i", v)
    if isinstance(v, str):
        return 8, _s(v)
    if isinstance(v, ByteArray):
        return 7, struct.pack(">i", len(v)) + bytes(v)
    if isinstance(v, IntArray):
        return 11, struct.pack(">i", len(v)) + b"".join(struct.pack(">i", x) for x in v)
    if isinstance(v, dict):
        out = b""
        for k, x in v.items():
            t, p = _tag(x)
            out += bytes([t]) + _s(k) + p
        return 10, out + b"\x00"
    if isinstance(v, list):
        if not v:
            return 9, bytes([0]) + struct.pack(">i", 0)
        items = [_tag(x) for x in v]
        if len({t for t, _ in items}) != 1:
            raise ValueError("a list of mixed tags")
        return 9, bytes([items[0][0]]) + struct.pack(">i", len(items)) + b"".join(p for _, p in items)
    raise TypeError(f"no tag for {v!r}")


def nbt_file(root):
    t, p = _tag(root)
    return bytes([t]) + _s("") + p


# ---- the export -----------------------------------------------------------------------------------------------------
def export(page, cid):
    out = EXPORT / f"{page.stem.replace('_versions', '')}_{cid}.json"
    run = subprocess.run(["node", str(ROOT / "tools/export_dungeon.js"), str(page), cid, str(out)], capture_output=True, text=True)
    sys.stdout.write(run.stdout)
    if run.returncode != 0:
        sys.stderr.write(run.stderr)
        raise SystemExit(f"the export of {page.name} {cid} failed its checks; nothing written")
    return json.loads(out.read_text())


def write(dungeon, cid):
    page = ROOT / "tools/preview" / f"{dungeon}_versions.html"
    R = export(page, cid)
    tokens = R["tokens"]
    x0, y0, z0, x1, y1, z1 = R["bounds"]
    size = [x1 - x0 + 1, y1 - y0 + 1, z1 - z0 + 1]
    if max(size) > 255:
        raise SystemExit(f"{dungeon} {cid}: {size} is wider than 255, more than a packed position holds")
    pack = lambda x, y, z: (x - x0) | ((z - z0) << 8) | ((y - y0) << 16)
    base = {(x, y, z): t for x, y, z, t in R["base"]}

    # the palettes (D440, D442): each cell's block in every palette of the dungeon, its neighbours read from the base and the
    # overlay it belongs to. One index names a cell's block in every palette, so the cells are the same whichever a copy rolls.
    npal = len(palette.PALETTES[dungeon])
    states, index = [], {}

    def raw(t, pal):
        return palette.block_of(dungeon, tokens[t], pal)

    stood = set()

    def state_of(pos, t, over):
        blocks = []
        for pal in range(npal):
            b = raw(t, pal)
            if b.get("conn"):
                def near(dx, dy, dz, pal=pal):
                    q = (pos[0] + dx, pos[1] + dy, pos[2] + dz)
                    n = over.get(q, base.get(q))
                    if n is None:
                        return {"full": True} if q[1] < 0 else None
                    return raw(n, pal)
                fall = b.get("conn") == "fall"
                b = palette.finish(b, near)
                if fall and b.get("conn") != "fall":
                    stood.add(pos)
            blocks.append(b)
        if len({json.dumps(b["nbt"], sort_keys=True) for b in blocks}) > 1 or len({bool(b["full"]) for b in blocks}) > 1:
            raise SystemExit(f"{dungeon} {cid}: the palettes disagree on a cell's block entity data or whether it is whole at {pos}: "
                             + ", ".join(b["name"] for b in blocks))
        key = tuple((palette.state_key(b), json.dumps(b["nbt"], sort_keys=True) if b["nbt"] else "") for b in blocks)
        if key not in index:
            index[key] = len(states)
            entries = []
            for b in blocks:
                entry = {"Name": b["name"]}
                if b["props"]:
                    entry["Properties"] = dict(sorted(b["props"].items()))
                if b["nbt"]:
                    entry["nbt"] = b["nbt"]
                entries.append(entry)
            states.append(entries)
        return index[key], blocks[0]

    def cells(list_, over_map=None):
        over = over_map if over_map is not None else {(c[0], c[1], c[2]): c[3] for c in list_}
        rows = sorted(((pack(c[0], c[1], c[2]), state_of((c[0], c[1], c[2]), c[3], over)[0]) for c in list_))
        return IntArray(p for p, _ in rows), IntArray(s for _, s in rows)

    # D574: a mural or glyph the page draws as a thin panel on a wall is written flush, as the wall block behind it, and its own
    # cell left open. The wall is the one side whose cell is whole and not another panel, with the cell across from it not whole;
    # only the sides across the panel's thin side count (its export token's ax), so a panel in a corner still has one.
    FLAT = ("mural", "glyph")
    flushed = 0
    air_token = next((i for i, t in enumerate(tokens) if t.get("k") == "air" and not t.get("role")), None)
    whole = lambda q: q in base and raw(base[q], 0)["full"] and not (tokens[base[q]].get("k") in FLAT and tokens[base[q]].get("s") == "panel")
    for pos, t in sorted(base.items()):
        tk = tokens[t]
        if tk.get("k") not in FLAT or tk.get("s") != "panel" or tk.get("role"):
            continue
        walls = []
        for dx, dy, dz in palette.SIDES.values():
            if tk.get("ax") == "x" and dx == 0 or tk.get("ax") == "z" and dz == 0:
                continue                   # the panel's wall lies across its thin side (a corner has two walls)
            q, o = (pos[0] + dx, pos[1], pos[2] + dz), (pos[0] - dx, pos[1], pos[2] - dz)
            if whole(q) and not (o in base and raw(base[o], 0)["full"]):
                walls.append(q)
        if len(walls) != 1:
            raise SystemExit(f"{dungeon} {cid}: the {tk['k']} panel at {pos} has {len(walls)} walls to be set into, not one (D574)")
        flat = next((i for i, u in enumerate(tokens) if u == {"k": tk["k"]}), None)
        if flat is None:
            flat = len(tokens)
            tokens.append({"k": tk["k"]})
        if air_token is None:
            air_token = len(tokens)
            tokens.append({"k": "air"})
        base[walls[0]] = flat
        base[pos] = air_token
        flushed += 1

    # D438, D446: a stone behind every ladder of the base whose back is the land (so the land cannot take its wall away);
    # loose fill over open space is written as the palette's non-falling block by the palette itself (conn "fall")
    backs = 0
    back_token = None
    for pos, t in sorted(base.items()):
        blk = state_of(pos, t, {})[1]
        if blk.get("conn") != "lean":
            continue
        wall = palette.OPPOSITE[blk["props"]["facing"]]
        dx, dy, dz = palette.SIDES[wall]
        q = (pos[0] + dx, pos[1] + dy, pos[2] + dz)
        if q in base:
            if not raw(base[q], 0)["full"]:
                raise SystemExit(f"{dungeon} {cid}: the ladder at {pos} leans on nothing whole at {q} (D376: the page must give it a wall)")
            continue
        if q[1] >= 0:
            raise SystemExit(f"{dungeon} {cid}: the ladder at {pos} leans on open air at {q}")
        if not (x0 <= q[0] <= x1 and y0 <= q[1] <= y1 and z0 <= q[2] <= z1):
            raise SystemExit(f"{dungeon} {cid}: the ladder at {pos} leans on the land outside the copy's bounds at {q}")
        if back_token is None:
            back_token = len(tokens)
            tokens.append({"k": "ladderback"})
        base[q] = back_token
        backs += 1
    for spot in R["traps"]:
        for v in spot["variants"]:
            if any(palette.block_of(dungeon, tokens[c[3]]).get("conn") == "lean" for c in v["cells"]):
                raise SystemExit(f"{dungeon} {cid}: a trap variant lays a ladder; only the base's ladders are backed")

    # the base by 16 by 16 column
    cols = {}
    for (x, y, z), t in base.items():
        cols.setdefault(((x - x0) >> 4, (z - z0) >> 4), []).append((pack(x, y, z), state_of((x, y, z), t, {})[0]))
    columns = []
    for (cx, cz) in sorted(cols):
        rows = sorted(cols[(cx, cz)])
        columns.append({"x": cx, "z": cz, "pos": IntArray(p for p, _ in rows), "state": IntArray(s for _, s in rows)})

    traps = []
    for spot in R["traps"]:
        variants = []
        for v in spot["variants"]:
            pos, st = cells(v["cells"])
            over = {(c[0], c[1], c[2]): c[3] for c in v["cells"]}
            blocks = []
            for b in v["blocks"]:
                at = tuple(b["at"])
                t = over.get(at, base.get(at))
                blk = state_of(at, t, over)[1]
                if blk["trap"]:
                    p = blk["props"]
                    facing = p.get("facing") or ({"x": "east", "z": "south"}.get(p.get("axis"), "north"))
                    blocks.append({"pos": pack(*at), "block": blk["name"], "facing": facing, "look": ""})
            variants.append({"kind": v["kind"], "band": v["band"], "depth": v["depth"], "pos": pos, "state": st,
                             "traps": blocks, "rooms": [IntArray([r[0] - x0, r[1] - y0, r[2] - z0, r[3] - x0, r[4] - y0, r[5] - z0]) for r in v["rooms"]],
                             "pits": [{"plate": pack(*q["plate"]), "lid": IntArray(pack(*c) for c in q["lid"])} for q in v.get("pits", [])]})
        traps.append({"pos": pack(*spot["at"]), "axis": spot["axis"], "level": spot["level"], "width": spot["width"], "variants": variants})

    puzzles = []
    for p in R["puzzles"]:
        if p["dropped"]:
            continue
        pos, st = cells(p["cells"])
        puzzles.append({"code": p["code"], "rule": p["rule"], "pos": pos, "state": st,
                        "spots": IntArray(pack(*s["at"]) for s in p["spots"]),
                        "weights": [{"pos": pack(*s["at"]), "weight": s["weight"]} for s in p["spots"] if "weight" in s]})

    rooms = []
    for r in R["rooms"]:
        bx = r["box"]
        rooms.append({"box": IntArray([bx[0] - x0, bx[1] - y0, bx[2] - z0, bx[3] - x0, bx[4] - y0, bx[5] - z0]), "kind": r["kind"],
                      "variants": [dict(zip(("kind", "pos", "state"), (v["kind"], *cells(v["cells"])))) for v in r["variants"]]})

    # loose fill of the base that an overlay opens under (a pit dug beneath it) would fall when touched: such a variant must not exist
    for name, lists in (("trap", [v["cells"] for sp in R["traps"] for v in sp["variants"]]), ("puzzle", [q["cells"] for q in R["puzzles"] if not q["dropped"]]),
                        ("room", [v["cells"] for r in R["rooms"] for v in r["variants"]])):
        for cl in lists:
            over = {(c[0], c[1], c[2]): c[3] for c in cl}
            for q, t in over.items():
                above = (q[0], q[1] + 1, q[2])
                if above in over or above not in base or raw(t, 0)["full"]:
                    continue
                if raw(base[above], 0).get("conn") == "fall" and above not in stood:
                    raise SystemExit(f"{dungeon} {cid}: a {name} overlay opens the cell under the base's loose fill at {above}")

    P = R["parts"]
    box6 = lambda cs: IntArray([min(c[0] for c in cs) - x0, min(c[1] for c in cs) - y0, min(c[2] for c in cs) - z0,
                                max(c[0] for c in cs) - x0, max(c[1] for c in cs) - y0, max(c[2] for c in cs) - z0])
    parts = {"bounds": IntArray([0, 0, 0, size[0] - 1, size[1] - 1, size[2] - 1])}
    if P["entrance"]:
        parts["entrance"] = pack(*P["entrance"])
    parts["chests"] = [{"pos": pack(*c["at"]), "tier": c["tier"], "table": palette.TABLES[c["tier"]]} for c in P["chests"]]
    parts["guards"] = IntArray(pack(*g) for g in P["guards"])
    parts["boss"] = IntArray(pack(*b) for b in P["boss"])
    if P["altar"]:
        a = P["altar"]
        parts["altar"] = {"box": box6(a["cells"]), "master": pack(*a["master"]), "facing": a["facing"], "step": pack(*a["step"])}
    parts["vault_doors"] = [{"box": box6(v["door"]), "master": pack(*v["master"]), "facing": v["facing"]} for v in P["vaults"]]
    parts["vaults"] = [IntArray([v["inner"][0] - x0, v["inner"][1] - y0, v["inner"][2] - z0, v["inner"][3] - x0, v["inner"][4] - y0, v["inner"][5] - z0]) for v in P["vaults"]]

    root = {"DataVersion": DATA_VERSION, "format": FORMAT, "dungeon": dungeon, "id": str(R["id"]), "name": R["name"],
            "size": IntArray(size), "origin": IntArray([-x0, -y0, -z0]), "palette": [e[0] for e in states], "columns": columns,
            "traps": traps, "puzzles": puzzles, "rooms": rooms}
    if npal > 1:
        root["palettes"] = [[{k: v for k, v in e[p].items() if k != "nbt"} for e in states] for p in range(1, npal)]
        root["palette_names"] = [letter for letter, _, _ in palette.PALETTES[dungeon]]
    # D586: the First Reliquary's two ores (the page's `ores` kit) are written with their roll in DBL-8b3; until then its files carry none
    if R["ore"] and R["ore"]["kit"] == "ores":
        R["ore"] = None
    if R["ore"]:
        o = R["ore"]
        # D434: the ore's two blocks (levels 1 and 2, then 3 and 4 in deepslate) as palette entries, added after every cell's,
        # so a copy writes its rolled veins through the palette as it writes every other cell; the same block in each palette
        kits = {"magnatite": ("oreM", "oreMD")}
        if o["kit"] not in kits:
            raise SystemExit(f"{dungeon} {cid}: no ore blocks for the kit {o['kit']!r}")
        ore_states = []
        for k in kits[o["kit"]]:
            tokens.append({"k": k})
            i, blk = state_of((0, 0, 0), len(tokens) - 1, {})
            if not blk["full"] or len({states[i][p]["Name"] for p in range(npal)}) != 1:
                raise SystemExit(f"{dungeon} {cid}: the ore {k} is not one whole block in every palette")
            ore_states.append(i)
        root["palette"] = [e[0] for e in states]
        if npal > 1:
            root["palettes"] = [[{k: v for k, v in e[p].items() if k != "nbt"} for e in states] for p in range(1, npal)]
        root["ores"] = {"kit": o["kit"], "count": o["n"], "levels": o["levels"],
                        "pos": IntArray(pack(c[0], c[1], c[2]) for c in o["candidates"]), "level": ByteArray(bytes(c[3] for c in o["candidates"])),
                        "state": IntArray(ore_states)}
    root["parts"] = parts

    out = DATA / dungeon / f"{str(R['id']).lower()}.nbt"
    out.parent.mkdir(parents=True, exist_ok=True)
    data = gzip.compress(nbt_file(root), mtime=0)
    out.write_bytes(data)
    structure = gen_structure_sets.structure_json(dungeon, str(R['id']).lower())
    if structure["step"] != STEP:
        raise SystemExit("tools/gen_structure_sets.py and this script name different generation steps")
    js = WORLDGEN / f"{dungeon}_{str(R['id']).lower()}.json"
    js.parent.mkdir(parents=True, exist_ok=True)
    js.write_text(json.dumps(structure, indent=2) + "\n")
    n_over = sum(len(v["pos"]) for s in traps for v in s["variants"]) + sum(len(p["pos"]) for p in puzzles) + sum(len(v["pos"]) for r in rooms for v in r["variants"])
    widest = max(len(c["pos"]) for c in columns)
    print(f"{out.relative_to(ROOT)}: {size[0]} x {size[1]} x {size[2]}, {len(base)} base cells in {len(columns)} columns (most {widest}), "
          f"{len(states)} block states in {npal} palette{'s' if npal > 1 else ''}, {sum(len(s['variants']) for s in traps)} trap variants, {len(puzzles)} puzzles, "
          f"{sum(len(r['variants']) for r in rooms)} room variants ({n_over} overlay cells), {len(data):,} bytes; "
          f"{len(stood)} cells of loose fill written as their palette's stand-in, {backs} stones set behind ladders (D438), "
          f"{flushed} mural and glyph panels set flush into their walls (D574)")


def main():
    if len(sys.argv) < 3:
        raise SystemExit("usage: python3 tools/gen_structures.py <dungeon> <id> [more ids]")
    for cid in sys.argv[2:]:
        write(sys.argv[1], cid)


if __name__ == "__main__":
    main()
