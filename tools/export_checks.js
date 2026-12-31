/*
 * The checks on an exported version (tools/export_dungeon.js runs them; Structure Pipeline brief 3.1):
 *   - exactly one Legendary chest, on the Boss Altar's step (D208), and every chest, guard and the boss standing on a block;
 *   - both blocks a guard or the boss stands in (its spot and the block over it, D388) open in the base: its own marker and air;
 *   - no overlay variant changes a part (a chest, a guard, the boss, the altar, a vault door) or the block under one, or
 *     the block over a chest, a guard or the boss; a trap or room variant that does is dropped and listed, a puzzle with
 *     a rule that does fails;
 *   - every chest, guard and the boss reachable with secrets open, the base alone and with each overlay variant alone
 *     (the sealed vault door counted open); a variant that cuts one off is dropped as above;
 *   - neighbouring overlays agree where they share cells (every pair of variants of two different overlays);
 *   - every trap spot keeps every trap of the page's list, at every depth it digs (D455: none dropped, so every spot rolls a Sealing Room),
 *     and each kept variant holds every trap block it records;
 *   - nothing over a floor trap (crumbling tiles, flame vents, the recall rune, a pit's lid): the cell above each is open (D465);
 *   - every puzzle's spots present, as its rule reads them (the counterweights, the rail yard traced as puzzle/RailYard follows its
 *     rails, the fitting stones' socket and spaced sill; the glyph murals' rows, the bell peal's board, bells and tiles, the founders'
 *     stars straight over their floor tiles);
 *   - no cell of the base or of an overlay is ore (D434, D460: a copy's ore is only the veins it rolls from the candidates);
 *   - every arrow trap wired (D480): two tripwire hooks facing each other across the corridor, each hung on a solid block, string
 *     from one to the other; redstone lying on the block each hook hangs on and on the block behind every dispenser, joined as
 *     vanilla's wire joins (along, and one up or down where the cell over the lower is open), at most 15 from its hook; every
 *     redstone cell and every cell opened for it closed in on every side but by more of the wiring, so it opens into nothing;
 *   - every pit's plate and lid recorded (D479): one record, the plate on a solid block, its nine cells shut trapdoors;
 *   - the parts as the server's CopyParts.check and SealingRooms.check would take them.
 */
'use strict';
/* kinds a player walks or falls through (as tools/preview/dryrun.js) */
const THROUGH = new Set(['water', 'web', 'string', 'plate', 'trapdoor', 'ladder', 'redstone', 'carpet', 'moss', 'candle', 'lantern', 'chain',
  'banner', 'flame', 'sandtrap', 'bone', 'skull', 'ember', 'leaf', 'root', 'gravel', 'rail', 'plever', 'hook']);
/* the floor traps, whose cell above must be open (D465); a pit's lid is its trapdoors */
const FLOOR_TRAPS = new Set(['crumbling tiles', 'flame vents', 'recall rune']);
/* the server's numbers (copy/CopyParts, trap/SealingRooms) */
const MAX_PART_BLOCKS = 64, MAX_SPOTS = 4096, MAX_VAULTS = 16, MAX_VAULT_SPAN = 64, SAND_LAYERS = 2, MIN_HEIGHT = SAND_LAYERS + 2,
  LEVER_LOWEST = SAND_LAYERS, LEVER_HIGHEST = SAND_LAYERS + 1;
const key = (x, y, z) => x + ',' + y + ',' + z;
const DV = { north: [0, 0, -1], south: [0, 0, 1], east: [1, 0, 0], west: [-1, 0, 0], up: [0, 1, 0], down: [0, -1, 0] };

function run(T, R, forms) {
  const lines = [];
  let failed = 0;
  const fail = m => { lines.push('  FAIL: ' + m); failed++; };
  const note = m => lines.push('  ' + m);
  const S = forms.shut, O = forms.open, P = R.parts, tok = R.tokens;
  if (O.traps.length !== S.traps.length || O.pools.length !== S.pools.length || O.rooms.length !== S.rooms.length) fail('the open and shut builds defer different overlays');

  /* ---- the Legendary chest and the parts ---- */
  const L = P.chests.filter(c => c.tier === 'L');
  if (L.length !== 1) fail(`exactly one Legendary chest wanted, found ${L.length}`);
  else if (!P.altar) fail('a Legendary chest but no Boss Altar');
  else if (L[0].at.join() !== P.altar.step.join()) fail(`the Legendary chest at ${L[0].at} is not on the altar's step ${P.altar.step}`);
  else note(`one Legendary chest, on the altar's step ${P.altar.step.join(',')}`);
  const baseMap = new Map(R.base.map(([x, y, z, t]) => [key(x, y, z), t]));
  const solidAt = (m, x, y, z) => { const t = m.get(key(x, y, z)); return t !== undefined && tok[t].k !== 'air' && !THROUGH.has(tok[t].k); };
  for (const [what, list] of [['chest', P.chests.map(c => c.at)], ['guard', P.guards], ['boss', P.boss]]) for (const [x, y, z] of list) {
    if (!solidAt(baseMap, x, y - 1, z) && !(y - 1 === -1 && !baseMap.has(key(x, -1, z)))) fail(`the ${what} at ${x},${y},${z} stands on nothing`);
  }
  /* head room in the base (D388): a guard's or the boss's spot holds its marker and the block over it is air (a cell the copy
     leaves as the land was is open only above the page's ground) */
  const airAt = (m, x, y, z) => { const t = m.get(key(x, y, z)); return t === undefined ? y >= 0 : tok[t].k === 'air'; };
  let heads = 0;
  for (const [what, list] of [['guard', P.guards], ['boss', P.boss]]) for (const [x, y, z] of list) {
    const t = baseMap.get(key(x, y, z));
    if (t === undefined || tok[t].k !== what) fail(`the ${what} at ${x},${y},${z} does not stand in its own spot in the base`);
    if (!airAt(baseMap, x, y + 1, z)) fail(`the ${what} at ${x},${y},${z} has no head room in the base: ${baseMap.has(key(x, y + 1, z)) ? tok[baseMap.get(key(x, y + 1, z))].k : 'the land'} over it`);
    else heads++;
  }
  note(`${heads} of ${P.guards.length + P.boss.length} guard and boss spots open to the head in the base`);
  const parts = new Map();
  const addPart = (at, what) => parts.set(key(...at), what);
  for (const c of P.chests) { addPart(c.at, 'chest'); addPart([c.at[0], c.at[1] - 1, c.at[2]], 'under a chest'); addPart([c.at[0], c.at[1] + 1, c.at[2]], 'over a chest'); }
  for (const g of P.guards) { addPart(g, 'guard spot'); addPart([g[0], g[1] - 1, g[2]], 'under a guard spot'); addPart([g[0], g[1] + 1, g[2]], 'head room over a guard spot'); }
  for (const b of P.boss) { addPart(b, 'boss'); addPart([b[0], b[1] - 1, b[2]], 'under the boss'); addPart([b[0], b[1] + 1, b[2]], 'head room over the boss'); }
  if (P.altar) for (const a of P.altar.cells) { addPart(a, 'altar'); addPart([a[0], a[1] - 1, a[2]], 'under the altar'); }
  for (const v of P.vaults) for (const d of v.door) { addPart(d, 'vault door'); if (d[1] === v.master[1] - 1) addPart([d[0], d[1] - 1, d[2]], 'under a vault door'); }
  const touches = cells => { for (const c of cells) { const w = parts.get(key(c[0], c[1], c[2])); if (w) return `${w} at ${c[0]},${c[1]},${c[2]}`; } return null; };
  const addsChest = cells => cells.some(c => tok[c[3]].role === 'chest');

  /* ---- reach, with secrets open, the base alone and with each variant alone ---- */
  const targets = [...P.chests.map(c => ['chest', c.at]), ...P.guards.map(g => ['guard', g]), ...P.boss.map(b => ['boss', b])];
  const cut = b => {
    const seen = flood(b, R);
    return targets.filter(([, [x, y, z]]) => ![[0, 0, 0], [1, 0, 0], [-1, 0, 0], [0, 1, 0], [0, 0, 1], [0, 0, -1]].some(([a, c, d]) => seen.has(key(x + a, y + c, z + d))))
      .map(([w, p]) => `${w} at ${p.join(',')}`);
  };
  const cut0 = cut(O.base);
  if (cut0.length) fail('cut off in the base with secrets open: ' + cut0.join('; '));

  /* a Sealing Room must close: every block of its walls, floor and ceiling solid, but for its doors, plate, spouts and lever */
  const leaky = v => {
    for (const inner of v.rooms) {
      const m = new Map(baseMap); for (const [x, y, z, t] of v.cells) m.set(key(x, y, z), t);
      const own = new Set(v.blocks.map(b => key(...b.at)));
      for (let x = inner[0] - 1; x <= inner[3] + 1; x++) for (let y = inner[1] - 1; y <= inner[4] + 1; y++) for (let z = inner[2] - 1; z <= inner[5] + 1; z++) {
        const inIn = x >= inner[0] && x <= inner[3] && y >= inner[1] && y <= inner[4] && z >= inner[2] && z <= inner[5];
        if (inIn || own.has(key(x, y, z))) continue;
        if (!solidAt(m, x, y, z)) return `its walls are open at ${x},${y},${z}`;
      }
    }
    return null;
  };
  /* ---- each trap spot's variants ---- */
  R.traps.forEach((spot, i) => {
    const keep = [];
    spot.variants.forEach((v, j) => {
      const label = `${v.kind}${['shallow pit', 'deep pit'].includes(v.kind) ? ' ' + v.depth : ''}`;
      const t = touches(v.cells) || leaky(v), add = addsChest(v.cells), c = t ? [] : cut(O.traps[i].variants[j].b);
      const missing = v.blocks.filter(b => !v.cells.some(cl => cl[0] === b.at[0] && cl[1] === b.at[1] && cl[2] === b.at[2]));
      if (t || add || c.length) spot.dropped.push({ kind: v.kind, depth: v.depth, why: t ? (t.startsWith('its walls') ? t : 'touches the ' + t) : add ? 'adds a chest' : 'cuts off ' + c.join('; ') });
      else if (missing.length) fail(`trap spot ${i} ${label}: its ${missing[0].role} at ${missing[0].at} is not in its cells`);
      else keep.push(v);
    });
    spot.variants = keep;
    /* D465: nothing stands on a floor trap (crumbling tiles, flame vents, the rune, a pit's lid): the cell over each is open */
    for (const v of keep) {
      const m = new Map(v.cells.map(c => [key(c[0], c[1], c[2]), c[3]])), at = (x, y, z) => m.has(key(x, y, z)) ? m.get(key(x, y, z)) : baseMap.get(key(x, y, z));
      for (const [x, y, z, tt] of v.cells) {
        const T0 = tok[tt]; if (!FLOOR_TRAPS.has(T0.role) && !(T0.k === 'trapdoor' && /pit$/.test(v.kind))) continue;
        const u = at(x, y + 1, z); if (u === undefined ? y + 1 < 0 : tok[u].k !== 'air') fail(`trap spot ${i} ${v.kind}: ${u === undefined ? 'the land' : tok[u].k} over its ${T0.role || 'lid'} at ${x},${y},${z} (D465)`);
      }
    }
    /* D480: every arrow trap's hooks, string and redstone; D479: every pit's plate and lid recorded */
    for (const v of keep) {
      const why = /arrows$/.test(v.kind) ? wiring(v, baseMap, tok) : /pit$/.test(v.kind) ? pitRecord(v, baseMap, tok) : (v.pits && v.pits.length ? 'records a pit' : null);
      if (why) fail(`trap spot ${i} ${v.kind}${/pit$/.test(v.kind) ? ' ' + v.depth : ''}: ${why}`);
    }
    for (const band of ['mild', 'mid', 'deadly']) if (!keep.some(v => v.band === band)) fail(`trap spot ${i} at ${spot.at} keeps no ${band} trap`);
    /* D455: every spot rolls every trap, so none is dropped; D584: but those the page names as not fitting, never built */
    const skip = spot.skip || [], kinds = Object.values(T.TRAPS).flat();
    for (const kind of skip) if (!kinds.includes(kind)) fail(`trap spot ${i} at ${spot.at} leaves out ${kind}, which is no trap`);
    for (const kind of kinds) if (!skip.includes(kind) && !keep.some(v => v.kind === kind)) fail(`trap spot ${i} at ${spot.at} keeps no ${kind} (D455)`);
    if (spot.dropped.length) fail(`trap spot ${i} at ${spot.at} drops ${spot.dropped.map(d => d.kind + (d.depth ? ' ' + d.depth : '')).join(', ')} (D455)`);
    note(`trap spot ${i} at ${spot.at.join(',')} (level ${spot.level}, ${spot.axis}): ${keep.length} variants kept, ${spot.dropped.length} dropped`
      + (skip.length ? `, leaves out ${skip.join(', ')} (D584)` : '')
      + (spot.dropped.length ? ' (' + spot.dropped.map(d => d.kind + (d.depth ? ' ' + d.depth : '') + ': ' + d.why).join('; ') + ')' : ''));
  });

  /* ---- the puzzles: each pool puzzle alone; one with a rule must pass whole ---- */
  let k = 0;
  O.pools.forEach(pool => pool.forEach(p => {
    const R0 = R.puzzles[k++], t = touches(R0.cells), add = addsChest(R0.cells), c = cut(p.b);
    const why = t ? 'touches the ' + t : add ? 'adds a chest' : c.length ? 'cuts off ' + c.join('; ') : null;
    if (why && R0.rule) fail(`the puzzle ${R0.code} (${R0.rule}) ${why}`);
    else if (why) { R0.dropped = why; note(`puzzle ${R0.code} (no rule yet) dropped: ${why}`); }
    if (!R0.rule) return;
    /* its spots as the rule reads them */
    const m = new Map(baseMap); for (const [x, y, z, tt] of R0.cells) m.set(key(x, y, z), tt);
    const why2 = (PUZZLE_CHECKS[R0.rule] || (() => [`no export check for the rule ${R0.rule}`]))(R0, m, tok, baseMap, R);
    for (const w of why2) fail(`the puzzle ${R0.code} (${R0.rule}): ${w}`);
    const role = {};
    for (const s of R0.spots) role[s.role] = (role[s.role] || 0) + 1;
    note(`puzzle ${R0.code} (${R0.rule}): ${R0.spots.length} spots in the rule's order (${Object.entries(role).map(([a, b]) => b + ' ' + a).join(', ')}), ${R0.cells.length} cells`);
  }));
  if (!R.puzzles.some(p => p.rule && !p.dropped)) fail('no puzzle of the pool has a rule (D342)');

  /* ---- the dressed rooms (D353) ---- */
  R.rooms.forEach((room, i) => {
    const keep = [];
    room.variants.forEach((v, j) => {
      const t = touches(v.cells), add = addsChest(v.cells), c = t || add ? [] : cut(O.rooms[i].variants[j].b);
      if (t || add || c.length) room.dropped.push({ kind: v.kind, why: t ? 'touches the ' + t : add ? 'adds a chest' : 'cuts off ' + c.join('; ') });
      else keep.push(v);
    });
    room.variants = keep;
    if (!keep.length) fail(`dressed room ${i} (${room.kind}) keeps no kind`);
    note(`dressed room ${i} (${room.kind}, ${room.box.join(',')}): ${keep.length} kinds kept${room.dropped.length ? ', dropped ' + room.dropped.map(d => d.kind + ' (' + d.why + ')').join('; ') : ''}`);
  });

  /* ---- neighbouring overlays agree where they share cells ---- */
  const groups = [
    ...R.traps.map((s, i) => ({ name: `trap spot ${i}`, vars: s.variants.map(v => ({ name: v.kind + ' ' + v.depth, cells: v.cells })) })),
    { name: 'the puzzle pool', vars: R.puzzles.filter(p => !p.dropped).map(p => ({ name: p.code, cells: p.cells })) },
    ...R.rooms.map((r, i) => ({ name: `room ${i}`, vars: r.variants.map(v => ({ name: v.kind, cells: v.cells })) }))];
  for (const g of groups) for (const v of g.vars) v.map = new Map(v.cells.map(c => [key(c[0], c[1], c[2]), c[3]]));
  let shared = 0, clash = [];
  for (let a = 0; a < groups.length; a++) for (let b = a + 1; b < groups.length; b++) for (const va of groups[a].vars) for (const vb of groups[b].vars) {
    const [small, big] = va.map.size < vb.map.size ? [va, vb] : [vb, va];
    for (const [kk, t] of small.map) if (big.map.has(kk)) { shared++; if (big.map.get(kk) !== t) clash.push(`${groups[a].name} ${va.name} and ${groups[b].name} ${vb.name} at ${kk}`); }
  }
  if (clash.length) fail(`overlays disagree on ${clash.length} shared cells: ${clash.slice(0, 6).join('; ')}${clash.length > 6 ? '; ...' : ''}`);
  else note(`overlays agree on every shared cell (${shared} shared cell pairs)`);
  for (const g of groups) for (const v of g.vars) delete v.map;

  /* ---- ore only in the rolled veins (D434, D460): no cell the copy writes from its base or an overlay is ore ---- */
  const oreCells = [['the base', R.base], ...R.traps.flatMap((s, i) => s.variants.map(v => [`trap spot ${i} ${v.kind}`, v.cells])),
    ...R.puzzles.map(p => [`the puzzle ${p.code}`, p.cells]), ...R.rooms.flatMap((r, i) => r.variants.map(v => [`room ${i} ${v.kind}`, v.cells]))]
    .flatMap(([what, cells]) => cells.filter(c => /^ore/.test(tok[c[3]].k)).map(c => `${what} at ${c.slice(0, 3)}`));
  if (oreCells.length) fail(`ore written outside the rolled veins (D460): ${oreCells.slice(0, 4).join('; ')}${oreCells.length > 4 ? '; ...' : ''}`);
  else note('no ore written but the rolled veins');

  /* ---- the parts as the server reads them ---- */
  const all = [...R.base.map(c => c.slice(0, 3)), ...R.traps.flatMap(s => s.variants.flatMap(v => v.cells.map(c => c.slice(0, 3)))),
    ...R.puzzles.flatMap(p => p.cells.map(c => c.slice(0, 3))), ...R.rooms.flatMap(r => r.variants.flatMap(v => v.cells.map(c => c.slice(0, 3))))];
  /* the box of a list of cells, by a loop (a spread of a large dungeon's cells overflows the stack) */
  const boxOf = cells => { const b = [Infinity, Infinity, Infinity, -Infinity, -Infinity, -Infinity];
    for (const c of cells) for (let i = 0; i < 3; i++) { if (c[i] < b[i]) b[i] = c[i]; if (c[i] > b[i + 3]) b[i + 3] = c[i]; }
    return b; };
  const bounds = boxOf(all);
  R.bounds = bounds;
  const inside = ([x, y, z]) => x >= bounds[0] && y >= bounds[1] && z >= bounds[2] && x <= bounds[3] && y <= bounds[4] && z <= bounds[5];
  const span = b => (b[3] - b[0] + 1) * (b[4] - b[1] + 1) * (b[5] - b[2] + 1);
  const copyParts = () => {
    for (const v of P.vaults) { const b = boxOf(v.door); if (!inside(b.slice(0, 3)) || !inside(b.slice(3))) return 'a vault door lies outside the bounds'; if (span(b) > MAX_PART_BLOCKS) return 'a vault door is too large'; }
    if (P.altar) { const b = boxOf(P.altar.cells); if (!inside(b.slice(0, 3)) || !inside(b.slice(3)) || span(b) > MAX_PART_BLOCKS) return 'the altar lies outside the bounds or is too large'; }
    for (const c of P.chests) if (!inside(c.at)) return `the chest at ${c.at} lies outside the bounds`;
    for (const p of R.puzzles) { for (const s of p.spots) if (!inside(s.at)) return `a puzzle spot at ${s.at} lies outside the bounds`; if (p.spots.length && !p.rule && !p.dropped) return null; }
    const spots = Math.max(0, ...R.puzzles.map(p => p.spots.length));
    const n = P.vaults.reduce((s, v) => s + v.door.length, 0) + (P.altar ? P.altar.cells.length : 0) + P.chests.length + spots;
    if (n > MAX_SPOTS) return `${n} protected spots`;
    if (P.vaults.length > MAX_VAULTS) return `${P.vaults.length} vaults`;
    for (const v of P.vaults) { const b = v.inner;
      if (b[3] - b[0] + 1 > MAX_VAULT_SPAN || b[4] - b[1] + 1 > MAX_VAULT_SPAN || b[5] - b[2] + 1 > MAX_VAULT_SPAN) return 'a vault is too wide';
      if (!inside([b[0] - 1, b[1] - 1, b[2] - 1]) || !inside([b[3] + 1, b[4] + 1, b[5] + 1])) return `the vault ${b} has walls outside the bounds`; }
    return null;
  };
  const cp = copyParts();
  if (cp) fail('CopyParts.check would refuse: ' + cp); else note(`the parts fit the bounds ${bounds.join(',')} as CopyParts.check reads them`);
  /* Sealing Rooms: each variant's room alone, then every pair of spots that could both roll one */
  const shellOf = b => [b[0] - 1, b[1] - 1, b[2] - 1, b[3] + 1, b[4] + 1, b[5] + 1];
  const hit = (a, b) => a[0] <= b[3] && a[3] >= b[0] && a[1] <= b[4] && a[4] >= b[1] && a[2] <= b[5] && a[5] >= b[2];
  const within = (p, b) => p[0] >= b[0] && p[0] <= b[3] && p[1] >= b[1] && p[1] <= b[4] && p[2] >= b[2] && p[2] <= b[5];
  let rooms = 0;
  const shellsBySpot = R.traps.map(() => []);
  R.traps.forEach((s, i) => s.variants.forEach(v => v.rooms.forEach(inner => {
    rooms++;
    const shell = shellOf(inner), why = (() => {
      if (!inside(shell.slice(0, 3)) || !inside(shell.slice(3))) return 'its walls lie outside the bounds';
      if (inner[4] - inner[1] + 1 < MIN_HEIGHT) return `it is under ${MIN_HEIGHT} high`;
      let plates = 0, spouts = 0, doors = 0, levers = 0;
      for (const b of v.blocks) { const p = b.at; if (!within(p, shell)) continue;
        const over = p[0] >= inner[0] && p[0] <= inner[3] && p[2] >= inner[2] && p[2] <= inner[5];
        if (b.role === 'sealing plate') { if (!over || p[1] !== inner[1] - 1) return `its plate at ${p} is not in its floor`; plates++; }
        else if (b.role === 'sand spout') { if (!over || p[1] !== inner[4] + 1) return `a spout at ${p} is not in its ceiling`; spouts++; }
        else if (b.role === 'sealing door') { if (within(p, inner) || p[1] < inner[1] || p[1] > inner[4]) return `a door at ${p} is not in its doorway`; doors++; }
        else if (b.role === 'sealing lever') { const up = p[1] - inner[1], f = DV[b.facing] || [0, 1, 0];
          if (up < LEVER_LOWEST || up > LEVER_HIGHEST || f[1] !== 0 || !within([p[0] + f[0], p[1], p[2] + f[2]], inner)) return `its lever at ${p} is not in a wall facing in, ${LEVER_LOWEST} or ${LEVER_HIGHEST} up`; levers++; }
      }
      if (!plates || !spouts || !doors || !levers) return `it lacks a part (${plates} plates, ${spouts} spouts, ${doors} doors, ${levers} levers)`;
      return null;
    })();
    if (why) fail(`trap spot ${i} sealing room ${inner}: SealingRooms.check would refuse: ${why}`);
    shellsBySpot[i].push(shell);
  })));
  for (let a = 0; a < shellsBySpot.length; a++) for (let b = a + 1; b < shellsBySpot.length; b++)
    for (const s1 of shellsBySpot[a]) for (const s2 of shellsBySpot[b]) if (hit(s1, s2)) fail(`trap spots ${a} and ${b} could both roll Sealing Rooms whose walls touch`);
  note(`${rooms} Sealing Room variants checked as SealingRooms.check reads them`);
  return { lines, failed };
}

/* ---- each rule's spots, as the server's rule reads them ---- */
const tokAt = (m, tok, at) => { const t = m.get(key(...at)); return t === undefined ? null : tok[t]; };
const isSolid = (m, tok, at) => { const T0 = tokAt(m, tok, at); return at[1] < 0 && !T0 ? true : !!T0 && T0.k !== 'air' && !THROUGH.has(T0.k) && T0.role !== 'yard rail' && T0.role !== 'puzzle lever'; };
const isOpen = (m, tok, at) => { const T0 = tokAt(m, tok, at); return T0 ? (T0.k === 'air' && !T0.role) || THROUGH.has(T0.k) && !T0.role : at[1] >= 0; };
const H4 = { north: [0, -1], south: [0, 1], east: [1, 0], west: [-1, 0] };
const PUZZLE_CHECKS = {
  /* puzzle/Counterweights (D310): five stones with their weights, a free sill spot, a pan of four over four floor tiles, seventeen gate tiles */
  counterweights(P, m, tok) {
    const out = [], role = { stone: 0, sill: 0, pan: 0, 'pan tile': 0, gate: 0 };
    for (const s of P.spots) {
      const T0 = tokAt(m, tok, s.at);
      const ok = s.role === 'stone' ? T0 && T0.role === 'puzzle piece' && T0.weight === s.weight
        : s.role === 'sill' || s.role === 'pan' ? (!T0 || T0.k === 'air' || THROUGH.has(T0.k)) && isSolid(m, tok, [s.at[0], s.at[1] - 1, s.at[2]])
        : T0 && T0.role === 'marked tile' && T0.facing === s.facing;
      if (!ok) out.push(`its ${s.role} spot at ${s.at} is not as its rule reads it`);
      role[s.role]++;
    }
    if (!(role.stone === 5 && role.sill >= 1 && role.pan === 4 && role['pan tile'] === 4 && role.gate === 17)) out.push(`the counterweights want 5 stones, a free sill spot, a pan of 4 and 17 gate tiles: ${JSON.stringify(role)}`);
    return out;
  },
  /* puzzle/RailYard (D413, D435): every rail a spot, the start first; a switch is a plain rail on a floor tile that is a spot; the floor under every
     other rail a spot; four two-way levers; the gate's tiles one per bay in the bays' order. The yard is followed here as the rule follows it, and
     must be the tested yard: seven switches, eight bays, bay 1 the cart's leftmost, each gate tile in the wall beyond its bay, one block up */
  rail_yard(P, m, tok) {
    const out = [], by = r => P.spots.filter(s => s.role === r);
    const rails = by('rail'), tiles = by('switch tile'), floors = by('rail floor'), levers = by('lever'), gate = by('gate');
    const idx = new Map(rails.map((s, i) => [key(...s.at), i])), tileSet = new Set(tiles.map(s => key(...s.at)));
    if (new Set(P.spots.map(s => key(...s.at))).size !== P.spots.length) out.push('a spot is listed twice');
    for (const s of rails) {
      const T0 = tokAt(m, tok, s.at), below = [s.at[0], s.at[1] - 1, s.at[2]];
      if (!T0 || T0.role !== 'yard rail') out.push(`its rail spot at ${s.at} holds no rail`);
      if (!tileSet.has(key(...below)) && !floors.some(f => key(...f.at) === key(...below))) out.push(`the block under the rail at ${s.at} is not a spot`);
      if (!isSolid(m, tok, below)) out.push(`the rail at ${s.at} stands on nothing`);
      if (!isOpen(m, tok, [s.at[0], s.at[1] + 1, s.at[2]])) out.push(`the cart has no room over the rail at ${s.at}`);
    }
    for (const s of tiles) { const T0 = tokAt(m, tok, s.at); if (!T0 || T0.role !== 'marked tile' || T0.facing !== 'up') out.push(`its switch tile at ${s.at} is no floor tile`); }
    for (const s of levers) { const T0 = tokAt(m, tok, s.at); if (!T0 || T0.role !== 'puzzle lever' || T0.ways !== 'two') out.push(`its lever at ${s.at} is no two-way Puzzle Lever`);
      else if (!isSolid(m, tok, [s.at[0], s.at[1] - 1, s.at[2]])) out.push(`its lever at ${s.at} stands on nothing`); }
    for (const s of gate) { const T0 = tokAt(m, tok, s.at); if (!T0 || T0.role !== 'marked tile' || !H4[T0.facing]) out.push(`its gate tile at ${s.at} is no wall tile`); }
    if (levers.length !== 4) out.push(`four levers wanted, found ${levers.length}`);
    if (!rails.length) return out.concat(['no rails']);
    /* the rule's tracer (RailYard.Tracer), flat rails only */
    const shapeAt = at => (tokAt(m, tok, at) || {}).shape || '';
    const exits = sh => ({ north_south: ['north', 'south'], east_west: ['east', 'west'], south_east: ['south', 'east'], south_west: ['south', 'west'],
      north_west: ['north', 'west'], north_east: ['north', 'east'] })[sh] || [];
    const OPP = { north: 'south', south: 'north', east: 'west', west: 'east' }, CCW = { north: 'west', west: 'south', south: 'east', east: 'north' };
    const CW = { north: 'east', east: 'south', south: 'west', west: 'north' };
    const step = (at, d) => [at[0] + H4[d][0], at[1], at[2] + H4[d][1]];
    const start = rails[0].at, isSwitch = at => key(...at) !== key(...start) && idx.has(key(...at)) && tileSet.has(key(at[0], at[1] - 1, at[2]));
    const next = (cur, d) => { const c = step(cur, d); if (!idx.has(key(...c)) || key(...c) === key(...start)) return null;
      if (isSwitch(c)) return c; return exits(shapeAt(c)).includes(OPP[d]) ? c : null; };
    const trace = (from, d) => { let cur = from, seen = new Set(); const path = [];
      for (let n = 0; n < 256; n++) { const nx = next(cur, d); if (!nx) return path.length ? { at: cur, bay: true, d } : { at: cur, lost: true };
        if (seen.has(key(...nx))) return { at: nx, lost: true }; seen.add(key(...nx)); path.push(nx);
        if (isSwitch(nx)) return { at: nx, stem: OPP[d] };
        const out2 = exits(shapeAt(nx)).filter(h => h !== OPP[d]); if (!out2.length) return { at: nx, bay: true, d }; cur = nx; d = out2[0]; }
      return { at: cur, lost: true }; };
    let root = null, d0 = null;
    for (const h of exits(shapeAt(start))) { const t = trace(start, h); if (!t.lost && (t.stem || t.bay)) { root = t; d0 = h; break; } }
    if (!root || !root.stem) return out.concat(['the start leads to no switch']);
    const stems = new Map([[key(...root.at), root]]), todo = [root], bays = [];
    while (todo.length && stems.size <= 24) {
      const sw = todo.shift(), travel = OPP[sw.stem], ways = [CCW[travel], travel, CW[travel]].filter(d => next(sw.at, d));
      if (ways.length !== 2) { out.push(`the switch at ${sw.at} has ${ways.length} ways out, not two`); continue; }
      for (const w of ways) { const e = trace(sw.at, w);
        if (e.lost) out.push(`a way out of the switch at ${sw.at} leads nowhere`);
        else if (e.stem) { if (stems.has(key(...e.at))) out.push(`two ways meet at the switch at ${e.at}`); else { stems.set(key(...e.at), e); todo.push(e); } }
        else bays.push(e); }
    }
    bays.sort((p, q) => idx.get(key(...p.at)) - idx.get(key(...q.at)));
    if (stems.size !== 7 || bays.length !== 8) out.push(`the tested yard has 7 switches and 8 bays, found ${stems.size} and ${bays.length}`);
    if (tiles.length !== stems.size || [...stems.keys()].some(k => { const [x, y, z] = k.split(',').map(Number); return !tileSet.has(key(x, y - 1, z)); })) out.push("the switch tiles are not the switches' tiles");
    if (gate.length !== bays.length) out.push(`one gate tile per bay wanted: ${gate.length} tiles, ${bays.length} bays`);
    /* bay 1 the cart's leftmost: the bays in order run from the cart's left to its right */
    const left = H4[CCW[d0]], along = b => b.at[0] * left[0] + b.at[2] * left[1];
    for (let i = 1; i < bays.length; i++) if (along(bays[i]) >= along(bays[i - 1])) { out.push(`bay ${i + 1} is not to the right of bay ${i} as the cart runs`); break; }
    bays.forEach((b, i) => { const g = gate[i]; if (!g) return; const w = step(b.at, b.d);
      if (key(w[0], w[1] + 1, w[2]) !== key(...g.at)) out.push(`gate tile ${i + 1} at ${g.at} is not in the wall beyond bay ${i + 1} (${b.at}), one block up`);
      else if (tokAt(m, tok, g.at).facing !== OPP[b.d]) out.push(`gate tile ${i + 1} does not face its bay`); });
    for (const s of floors) if (!rails.some(r => key(r.at[0], r.at[1] - 1, r.at[2]) === key(...s.at))) out.push(`a rail floor spot at ${s.at} has no rail over it`);
    return out;
  },
  /* puzzle/FittingStones (D427, D429, D436): the cut stones at their sill spots and the free sill spot (stones + 1 spots, none beside another or a socket
     spot), then the sixteen wall tiles row by row from the top left as one faces them, in one flat wall, then the open spot in front of each */
  fitting_stones(P, m, tok, baseMap, R) {
    const out = [], by = r => P.spots.filter(s => s.role === r);
    const stones = by('stone'), free = by('sill'), tiles = by('socket'), fronts = by('front');
    const want = String(R.id).endsWith('S') ? 3 : 4;
    if (stones.length !== want) out.push(`${want} stones wanted (D436), found ${stones.length}`);
    if (free.length !== 1) out.push(`one free sill spot wanted, found ${free.length}`);
    if (tiles.length !== 16 || fronts.length !== 16) return out.concat([`16 socket tiles and 16 spots in front wanted, found ${tiles.length} and ${fronts.length}`]);
    const f = tiles[0].facing, F = H4[f]; if (!F) return out.concat(['the socket does not face a side']);
    const Rt = [F[1], -F[0]];
    tiles.forEach((s, i) => { const want2 = [tiles[0].at[0] + Rt[0] * (i % 4), tiles[0].at[1] - Math.floor(i / 4), tiles[0].at[2] + Rt[1] * (i % 4)], T0 = tokAt(m, tok, s.at);
      if (key(...s.at) !== key(...want2)) out.push(`socket tile ${i + 1} at ${s.at} is not in its row and column (${want2})`);
      if (!T0 || T0.role !== 'marked tile' || T0.facing !== f) out.push(`socket tile ${i + 1} at ${s.at} is no wall tile facing ${f}`);
      if (!isSolid(baseMap, tok, s.at)) out.push(`socket tile ${i + 1} at ${s.at} is not in a wall`);
      const fr = fronts[i].at; if (key(...fr) !== key(s.at[0] + F[0], s.at[1], s.at[2] + F[1])) out.push(`the spot in front of socket tile ${i + 1} is not in front of it`);
      if (!isOpen(m, tok, fr)) out.push(`the spot in front of socket tile ${i + 1} at ${fr} is not open`); });
    for (const s of fronts.slice(12)) if (!isSolid(m, tok, [s.at[0], s.at[1] - 1, s.at[2]])) out.push(`the bottom row's spot at ${s.at} is not on the floor`);
    for (const s of stones) { const T0 = tokAt(m, tok, s.at); if (!T0 || T0.role !== 'puzzle piece' || T0.piece !== 'cut') out.push(`its stone at ${s.at} is no cut stone`); }
    for (const s of free) if (!isOpen(m, tok, s.at)) out.push(`its free sill spot at ${s.at} is not open`);
    const sill = [...stones, ...free], others = P.spots;
    for (const s of sill) {
      if (!isSolid(m, tok, [s.at[0], s.at[1] - 1, s.at[2]])) out.push(`the sill spot at ${s.at} stands on nothing`);
      for (const o of others) if (o !== s && o.at[1] === s.at[1] && Math.abs(o.at[0] - s.at[0]) + Math.abs(o.at[2] - s.at[2]) === 1) out.push(`the sill spot at ${s.at} has the ${o.role} spot at ${o.at} beside it (D429)`);
    }
    return out;
  },
  /* the First Reliquary's three (D555 to D565, D568): each tile a Marked Tile facing as its spot says, with the cell in front of it open */
  glyph_murals(P, m, tok) { return reliquaryTiles(P, m, tok, { 'mural glyph': 4, 'mural tally': 16, 'floor tile': 9 }, out => {
    for (let n = 0; n < 4; n++) { const row = P.spots.slice(n * 5, n * 5 + 5);
      if (row[0].role !== 'mural glyph' || row.slice(1).some(s => s.role !== 'mural tally')) out.push(`mural ${n + 1} is not its glyph tile then four tally tiles`);
      else if (!straight(row)) out.push(`mural ${n + 1}'s five tiles are not a row in one wall`); }
    const floor = P.spots.slice(20);
    if (floor.some(s => s.role !== 'floor tile' || s.facing !== 'up' || s.at[1] !== floor[0].at[1])) out.push('the nine floor tiles are not one floor, facing up');
  }); },
  bell_peal(P, m, tok) { return reliquaryTiles(P, m, tok, { 'hymn tile': 25, bell: 5, 'bell tile': 5 }, out => {
    const board = P.spots.slice(0, 25), bells = P.spots.slice(25, 30), tiles = P.spots.slice(30);
    if (board.some(s => s.role !== 'hymn tile') || bells.some(s => s.role !== 'bell') || tiles.some(s => s.role !== 'bell tile')) out.push('its spots are not the board, the five bells, then their tiles');
    for (let r = 0; r < 5; r++) if (!straight(board.slice(r * 5, r * 5 + 5)) || board[r * 5].at[1] !== board[0].at[1] - r) out.push(`the hymn board's row ${r + 1} is not a row under the one above`);
    bells.forEach((b, i) => { const [x, y, z] = b.at, T0 = tokAt(m, tok, b.at), t = tiles[i];
      if (!T0 || T0.role !== 'puzzle bell' || T0.attachment !== b.attachment || T0.facing !== b.facing) out.push(`bell ${i + 1} at ${b.at} is not a puzzle bell as recorded`);
      const holder = b.attachment === 'ceiling' ? [x, y + 1, z] : b.attachment === 'floor' ? [x, y - 1, z] : null;
      if (!holder || !isSolid(m, tok, holder)) out.push(`bell ${i + 1} at ${b.at} hangs on nothing (attachment ${b.attachment})`);
      const sides = b.attachment === 'ceiling' ? Object.values(H4) : (b.facing === 'north' || b.facing === 'south') ? [[0, -1], [0, 1]] : [[-1, 0], [1, 0]];
      if (!sides.some(([dx, dz]) => isOpen(m, tok, [x + dx, y, z + dz]))) out.push(`bell ${i + 1} at ${b.at} has no side a player can ring it from`);
      if (t && !(Math.abs(t.at[0] - x) + Math.abs(t.at[2] - z) === 1 && t.at[1] <= y && t.at[1] >= y - 3)) out.push(`bell ${i + 1}'s tile at ${t.at} is not in front of it`); });
  }); },
  founders_stars(P, m, tok) { return reliquaryTiles(P, m, tok, { 'star tile': 25, 'lantern tile': 25 }, out => {
    const stars = P.spots.slice(0, 25), lamps = P.spots.slice(25);
    if (stars.some(s => s.role !== 'star tile' || s.facing !== 'down') || lamps.some(s => s.role !== 'lantern tile' || s.facing !== 'up')) out.push('its spots are not the 25 ceiling tiles, then the 25 floor tiles');
    const cols = new Set(stars.map(s => s.at[0] + ',' + s.at[2]));
    if (cols.size !== 25 || lamps.some(l => !cols.has(l.at[0] + ',' + l.at[2]) || !stars.some(s => s.at[0] === l.at[0] && s.at[2] === l.at[2] && s.at[1] > l.at[1])))
      out.push('a floor tile is not straight under its own ceiling tile');
  }); },
  /* the Shard Circle's three (D600, D608): puzzle/LightOfTheShard, puzzle/TurningRings, puzzle/ShadowClock */
  light_of_the_shard(P, m, tok) {
    const out = [], src = P.spots[0], lens = P.spots[P.spots.length - 1], mirrors = P.spots.slice(1, -1);
    if (new Set(P.spots.map(s => key(...s.at))).size !== P.spots.length) out.push('a spot is listed twice');
    const T0 = src && tokAt(m, tok, src.at);
    if (!src || src.role !== 'shard plinth' || !T0 || T0.role !== 'turning plinth' || T0.top !== 'shard' || T0.turn !== src.turn) out.push('its first spot is not the shard\'s plinth as recorded');
    for (const s of mirrors) { const T = tokAt(m, tok, s.at);
      if (s.role !== 'mirror' || !T || T.role !== 'turning plinth' || T.top !== 'mirror') out.push(`its spot at ${s.at} is not a mirror plinth`); }
    for (const s of [src, ...mirrors]) if (s && !isSolid(m, tok, [s.at[0], s.at[1] - 1, s.at[2]])) out.push(`the plinth at ${s.at} stands on nothing`);
    const TL = lens && tokAt(m, tok, lens.at);
    if (!lens || lens.role !== 'lens' || !TL || TL.role !== 'marked tile' || TL.facing !== lens.facing) out.push('its last spot is not the lens, a Marked Tile facing as recorded');
    if (mirrors.length < 2) out.push(`${mirrors.length} mirrors, fewer than 2`);
    if (mirrors.length > 16) out.push(`${mirrors.length} mirrors: too many to try every turn`);
    if (out.length) return out;
    /* the light as the rule traces it (at most 24 blocks and 8 mirrors), each mirror on one of its two diagonals; any block that is not see-through stops it */
    const FRONT = [[0, 1], [-1, 1], [-1, 0], [-1, -1], [0, -1], [1, -1], [1, 0], [1, 1]], C = [1, Math.SQRT1_2, 0, -Math.SQRT1_2, -1, -Math.SQRT1_2, 0, Math.SQRT1_2],
      S = [0, Math.SQRT1_2, 1, Math.SQRT1_2, 0, -Math.SQRT1_2, -1, -Math.SQRT1_2], ix = new Map(mirrors.map((s, i) => [key(...s.at), i])), lensKey = key(...lens.at);
    const reaches = steps => { let [dx, dz] = FRONT[((src.turn % 8) + 8) % 8], at = src.at, n = 0, hit = 0;
      while (n < 24) { at = [at[0] + dx, at[1], at[2] + dz]; n++; const k = key(...at);
        if (ix.has(k)) { if (hit >= 8) return false; hit++; const st = steps[ix.get(k)], dot = dx * C[st] + dz * S[st]; [dx, dz] = [Math.round(2 * dot * C[st] - dx), Math.round(2 * dot * S[st] - dz)]; continue; }
        if (k === lensKey) { const f = DV[lens.facing]; return f[0] === -dx && f[2] === -dz; }
        if (isSolid(m, tok, at)) return false; }
      return false; };
    let solved = 0, total = 1 << mirrors.length;
    for (let b = 0; b < total; b++) if (reaches(mirrors.map((_, i) => (b >> i) & 1 ? 3 : 1))) solved++;
    if (!solved) out.push('no turning of the mirrors leads the light to the lens');
    else if (solved === total) out.push('every turning of the mirrors leads the light to the lens');
    return out;
  },
  turning_rings(P, m, tok) {
    const rings = [0, 1, 2].map(i => P.spots.slice(i * 8, i * 8 + 8)), levers = P.spots.slice(24, 27), keys = P.spots.slice(27);
    const out = shardTiles(P, m, tok, { 'ring tile': 24, lever: 3, 'key tile': 3 });
    if (out.length) return out;
    if (P.spots.length !== 30 || rings.flat().some(s => s.role !== 'ring tile' || s.facing !== 'up') || levers.some(s => s.role !== 'lever') || keys.some(s => s.role !== 'key tile'))
      return ['its spots are not the 24 ring tiles, the 3 levers, then the 3 keystone tiles'];
    const c = [rings[2].reduce((a, s) => a + s.at[0], 0) / 8, rings[2][0].at[1], rings[2].reduce((a, s) => a + s.at[2], 0) / 8];
    const CW = [[0, -1], [1, -1], [1, 0], [1, 1], [0, 1], [-1, 1], [-1, 0], [-1, -1]], dirOf = s => CW.findIndex(([a, b]) => Math.sign(s.at[0] - c[0]) === a && Math.sign(s.at[2] - c[2]) === b);
    rings.forEach((ring, i) => { const r = [6, 4, 2][i], g = dirOf(ring[0]);
      ring.forEach((s, k) => { const [a, b] = CW[(g + k) % 8];
        if (g < 0 || s.at[1] !== c[1] || s.at[0] !== c[0] + a * r || s.at[2] !== c[2] + b * r) out.push(`ring ${i + 1}'s tile ${k + 1} at ${s.at} is not ${r} out, clockwise from its gate`); });
      if (dirOf(ring[0]) !== dirOf(rings[0][0])) out.push(`ring ${i + 1}'s gate is not on the outer ring's side`); });
    levers.forEach((s, i) => { const T = tokAt(m, tok, s.at), f = DV[s.facing];
      if (!T || T.role !== 'puzzle lever' || T.ways !== 'pull' || T.face !== 'wall' || T.facing !== s.facing) out.push(`lever ${i + 1} at ${s.at} is not a pull lever on a wall facing ${s.facing}`);
      else if (!f || !isSolid(m, tok, [s.at[0] - f[0], s.at[1], s.at[2] - f[2]])) out.push(`lever ${i + 1} at ${s.at} hangs on no wall`); });
    if (!straightN(levers, 2) && !straightN(levers, 1)) out.push('the three levers are not a row on one wall');
    if (!straightN(keys, 1)) out.push('the keystone\'s three tiles are not a row in one wall');
    return out;
  },
  shadow_clock(P, m, tok) {
    const stones = P.spots.slice(0, 12), tablet = P.spots.slice(12, 15), over = P.spots.slice(15, 27), cradle = P.spots[27];
    const out = shardTiles(P, m, tok, { stone: 12, 'tablet tile': 3, 'over stone': 12, cradle: 1 });
    if (out.length) return out;
    if (P.spots.length !== 28 || stones.some(s => s.role !== 'stone' || s.facing !== 'up') || tablet.some(s => s.role !== 'tablet tile') || over.some(s => s.role !== 'over stone') || cradle.role !== 'cradle')
      return ['its spots are not the 12 stones, the 3 tablet tiles, the 12 spots over the stones, then the cradle'];
    const HOURS = [[0, -4], [2, -3], [3, -2], [4, 0], [3, 2], [2, 3], [0, 4], [-2, 3], [-3, 2], [-4, 0], [-3, -2], [-2, -3]], c = [stones[0].at[0], stones[0].at[1], stones[0].at[2] + 4];
    stones.forEach((s, k) => { if (s.at[1] !== c[1] || s.at[0] !== c[0] + HOURS[k][0] || s.at[2] !== c[2] + HOURS[k][1]) out.push(`stone ${k + 1} at ${s.at} is not in the ring, clockwise from the north stone`); });
    over.forEach((s, k) => { const st = stones[k].at;
      if (s.at[0] !== st[0] || s.at[1] !== st[1] + 1 || s.at[2] !== st[2]) out.push(`the spot over stone ${k + 1} is not straight over it`);
      else if (!isOpen(m, tok, s.at)) out.push(`the spot over stone ${k + 1} at ${s.at} is not open`); });
    const T = tokAt(m, tok, cradle.at);
    if (!T || T.role !== 'puzzle piece' || T.piece !== 'shard') out.push(`the cradle at ${cradle.at} holds no shard`);
    else if (!isSolid(m, tok, [cradle.at[0], cradle.at[1] - 1, cradle.at[2]])) out.push(`the cradle at ${cradle.at} stands on nothing`);
    if (!straightN(tablet, 1)) out.push('the tablet\'s three tiles are not a row in one wall');
    return out;
  },
};

/* an arrow trap's wiring (D480), or why it would not fire: null when its hooks, string and redstone are as vanilla needs them */
const H6 = [[1, 0, 0], [-1, 0, 0], [0, 1, 0], [0, -1, 0], [0, 0, 1], [0, 0, -1]];
/* the First Reliquary's tile puzzles: the role counts, every tile a Marked Tile facing as its spot says with the cell in front open, nothing listed twice */
function reliquaryTiles(P, m, tok, counts, more) {
  const out = [], n = {};
  if (new Set(P.spots.map(s => key(...s.at))).size !== P.spots.length) out.push('a spot is listed twice');
  for (const s of P.spots) { n[s.role] = (n[s.role] || 0) + 1; if (s.role === 'bell') continue;
    const T0 = tokAt(m, tok, s.at), f = DV[s.facing];
    if (!T0 || T0.role !== 'marked tile' || T0.facing !== s.facing) out.push(`its ${s.role} at ${s.at} is not a Marked Tile facing ${s.facing}`);
    else if (!f || !isOpen(m, tok, [s.at[0] + f[0], s.at[1] + f[1], s.at[2] + f[2]])) out.push(`its ${s.role} at ${s.at} faces into a block`); }
  for (const [r, c] of Object.entries(counts)) if (n[r] !== c) out.push(`${c} ${r} spots wanted, found ${n[r] || 0}`);
  if (!out.length) more(out);
  return out;
}
/* the Shard Circle's spots: the role counts, every Marked Tile spot a Marked Tile facing as its spot says with the cell in front open, nothing listed twice */
function shardTiles(P, m, tok, counts) {
  const out = [], n = {};
  if (new Set(P.spots.map(s => key(...s.at))).size !== P.spots.length) out.push('a spot is listed twice');
  for (const s of P.spots) { n[s.role] = (n[s.role] || 0) + 1; if (!s.facing || s.role === 'lever') continue;
    const T0 = tokAt(m, tok, s.at), f = DV[s.facing];
    if (!T0 || T0.role !== 'marked tile' || T0.facing !== s.facing) out.push(`its ${s.role} at ${s.at} is not a Marked Tile facing ${s.facing}`);
    else if (!f || !isOpen(m, tok, [s.at[0] + f[0], s.at[1] + f[1], s.at[2] + f[2]])) out.push(`its ${s.role} at ${s.at} faces into a block`); }
  for (const [r, c] of Object.entries(counts)) if (n[r] !== c) out.push(`${c} ${r} spots wanted, found ${n[r] || 0}`);
  return out;
}
/* spots in a straight row on one level, gap apart, all facing one way */
function straightN(row, gap) {
  if (row.some(s => s.facing !== row[0].facing || s.at[1] !== row[0].at[1])) return false;
  const d = [row[1].at[0] - row[0].at[0], row[1].at[2] - row[0].at[2]];
  return Math.abs(d[0]) + Math.abs(d[1]) === gap && (d[0] === 0 || d[1] === 0) && row.every((s, i) => s.at[0] === row[0].at[0] + d[0] * i && s.at[2] === row[0].at[2] + d[1] * i);
}
/* five spots in a straight row of touching cells on one level, all facing one way */
function straight(row) {
  if (row.length !== 5 || row.some(s => s.facing !== row[0].facing || s.at[1] !== row[0].at[1])) return false;
  const d = [row[1].at[0] - row[0].at[0], row[1].at[2] - row[0].at[2]];
  return Math.abs(d[0]) + Math.abs(d[1]) === 1 && row.every((s, i) => s.at[0] === row[0].at[0] + d[0] * i && s.at[2] === row[0].at[2] + d[1] * i);
}

function wiring(v, baseMap, tok) {
  const m = new Map(baseMap); for (const [x, y, z, t] of v.cells) m.set(key(x, y, z), t);
  const kind = at => { const t = m.get(key(...at)); return t === undefined ? (at[1] < 0 ? 'land' : 'air') : tok[t].k; };
  const solid = at => { const k = kind(at); return k === 'land' || (k !== 'air' && !THROUGH.has(k)); };
  const add = (a, d, n) => [a[0] + d[0] * (n || 1), a[1] + d[1] * (n || 1), a[2] + d[2] * (n || 1)];
  const hooks = v.blocks.filter(b => b.role === 'tripwire hook'), disp = v.blocks.filter(b => b.role === 'dispenser');
  if (hooks.length !== 2) return `${hooks.length} tripwire hooks, not 2`;
  if (!disp.length) return 'no dispensers';
  for (const h of hooks) if (kind(h.at) !== 'hook') return `no hook at its record ${h.at}`;
  const [h0, h1] = hooks, d0 = DV[h0.facing];
  if (!d0 || h1.facing !== { north: 'south', south: 'north', east: 'west', west: 'east' }[h0.facing]) return `its hooks face ${h0.facing} and ${h1.facing}, not each other`;
  let n = 1; for (; n < 42 && kind(add(h0.at, d0, n)) === 'string'; n++);
  if (n === 1 || key(...add(h0.at, d0, n)) !== key(...h1.at)) return `no string from the hook at ${h0.at} to the hook at ${h1.at}`;
  const wire = new Set(v.cells.filter(c => tok[c[3]].k === 'redstone').map(c => key(c[0], c[1], c[2])));
  /* the cells opened for the redstone to climb: an overlay's air where the base had a block, over a redstone cell */
  const wasSolid = (x, y, z) => { const t = baseMap.get(key(x, y, z)); return t === undefined ? y < 0 : tok[t].k !== 'air' && !THROUGH.has(tok[t].k); };
  const opened = new Set(v.cells.filter(c => tok[c[3]].k === 'air' && wasSolid(c[0], c[1], c[2]) && wire.has(key(c[0], c[1] - 1, c[2]))).map(c => key(c[0], c[1], c[2])));
  for (const w of [...wire, ...opened]) {
    const at = w.split(',').map(Number);
    if (wire.has(w) && !solid(add(at, [0, -1, 0]))) return `its redstone at ${w} lies on nothing solid`;
    for (const d of H6) { const q = add(at, d), k = key(...q); if (!wire.has(k) && !opened.has(k) && !solid(q)) return `its wiring at ${w} opens into ${kind(q)} at ${k}`; }
  }
  /* the signal: from the redstone on each hook's block, along the wire as vanilla joins it, 15 at the hook's block and one less a step */
  const reach = new Map(), q = [];
  for (const h of hooks) { const s = key(...add(add(h.at, DV[h.facing], -1), [0, 1, 0])); if (!solid(add(h.at, DV[h.facing], -1))) return `its hook at ${h.at} hangs on nothing solid`;
    if (!wire.has(s)) return `no redstone on the block its hook at ${h.at} hangs on`; reach.set(s, 15); q.push(s); }
  for (let i = 0; i < q.length; i++) {
    const at = q[i].split(',').map(Number), p = reach.get(q[i]);
    for (const d of [[1, 0, 0], [-1, 0, 0], [0, 0, 1], [0, 0, -1]]) for (const dy of [0, 1, -1]) {
      const to = add(at, [d[0], dy, d[2]]), k = key(...to);
      if (!wire.has(k) || reach.has(k)) continue;
      if (dy === 1 && solid(add(at, [0, 1, 0]))) continue;              // climbing: the cell over the lower must be open
      if (dy === -1 && solid(add(to, [0, 1, 0]))) continue;
      if (p - 1 < 1) continue;
      reach.set(k, p - 1); q.push(k);
    }
  }
  for (const w of wire) if (!reach.has(w)) return `its redstone at ${w} is joined to no hook`;
  for (const d of disp) {
    const back = add(d.at, DV[d.facing], -1);
    if (!solid(back)) return `the block behind its dispenser at ${d.at} is not solid`;
    if (!reach.has(key(...add(back, [0, 1, 0])))) return `no powered redstone on the block behind its dispenser at ${d.at}`;
  }
  return null;
}
/* a pit's record (D479), or why the server's rule could not open it */
function pitRecord(v, baseMap, tok) {
  if (!v.pits || v.pits.length !== 1) return `${v.pits ? v.pits.length : 0} pit records, not 1`;
  const m = new Map(baseMap); for (const [x, y, z, t] of v.cells) m.set(key(x, y, z), t);
  const kind = at => { const t = m.get(key(...at)); return t === undefined ? (at[1] < 0 ? 'land' : 'air') : tok[t].k; };
  const { plate, lid } = v.pits[0];
  if (kind(plate) !== 'plate') return `no plate at its record ${plate}`;
  const under = kind([plate[0], plate[1] - 1, plate[2]]);
  if (under === 'air' || THROUGH.has(under)) return `its plate at ${plate} stands on ${under}`;
  if (lid.length !== 9) return `${lid.length} trapdoors in its lid, not 9`;
  for (const c of lid) if (kind(c) !== 'trapdoor') return `its lid at ${c} is ${kind(c)}, not a trapdoor`;
  if (Math.min(...lid.map(c => Math.abs(c[0] - plate[0]) + Math.abs(c[2] - plate[2]))) !== 2) return `its plate at ${plate} is not two from its lid`;
  return null;
}

/* air a player could move through, flooded from above the copy (as the dry run's reach). The cells go in a grid of numbers: the
   base's grid is built once and an overlay that is a layer over it (export_dungeon's LayerMap) copies it and changes only its own
   cells, so a large dungeon's thousands of overlays are flooded in time (DBL-8b2c). The answer is the same as walking the cells by key. */
const GRIDS = new WeakMap();
const PASS_KIND = /^ch[BMEL]$|^guard$|^boss$/;
const passOf = (e, open) => THROUGH.has(e.t) || PASS_KIND.test(e.t) || (open && e.t === 'door');
function boundsOf(v, air) {
  let mnx = 1e9, mny = 1e9, mnz = 1e9, mxx = -1e9, mxy = -1e9, mxz = -1e9;
  const grow = (x, y, z) => { if (x < mnx) mnx = x; if (x > mxx) mxx = x; if (y < mny) mny = y; if (y > mxy) mxy = y; if (z < mnz) mnz = z; if (z > mxz) mxz = z; };
  for (const e of v.values()) grow(e.x, e.y, e.z);
  for (const k of air) grow(...k.split(',').map(Number));
  return [mnx, mny, mnz, mxx, mxy, mxz];
}
function gridOf(b, bounds) {
  let [mnx, mny, mnz, mxx, mxy, mxz] = bounds;
  mnx -= 2; mnz -= 2; mxx += 2; mxz += 2; mny -= 1; mxy = Math.max(mxy, 0) + 2;
  const W = mxx - mnx + 1, H = mxy - mny + 1, D = mxz - mnz + 1, cells = new Uint8Array(W * H * D);
  const at = (x, y, z) => ((y - mny) * D + (z - mnz)) * W + (x - mnx);
  for (let y = Math.max(0, mny); y <= mxy; y++) cells.fill(1, at(mnx, y, mnz), at(mnx, y, mnz) + W * D);
  return { mnx, mny, mnz, mxx, mxy, mxz, W, H, D, cells, at };
}
function setCell(g, b, k) {
  const [x, y, z] = k.split(',').map(Number);
  if (x < g.mnx || x > g.mxx || y < g.mny || y > g.mxy || z < g.mnz || z > g.mxz) return;
  const e = b.v.get(k);
  g.cells[g.at(x, y, z)] = e ? (passOf(e, b.open) ? 1 : 0) : (y >= 0 || b.air.has(k)) ? 1 : 0;
}
function passGrid(b) {
  const layered = b.v && typeof b.v.changed === 'function' && b.air && typeof b.air.changed === 'function';
  if (layered) {
    const baseKey = b.v.base, cached = GRIDS.get(baseKey);
    const changed = [...b.v.changed(), ...b.air.changed()];
    if (cached && cached.open === b.open) {
      /* a change strictly inside the base's bounds cannot move them (the bounds are set by cells on their faces); a change on a face
         or outside is walked afresh */
      const [mnx, mny, mnz, mxx, mxy, mxz] = cached.bounds, g0 = cached.grid;
      const inside = changed.every(k => { const [x, y, z] = k.split(',').map(Number); return x > mnx && x < mxx && y > mny && y < mxy && z > mnz && z < mxz; });
      if (inside) {
        const g = { ...g0, cells: g0.cells.slice() };
        for (const k of changed) setCell(g, b, k);
        return g;
      }
    }
  }
  const bounds = boundsOf(b.v, b.air), g = gridOf(b, bounds);
  for (const k of b.air) { const [x, y, z] = k.split(',').map(Number); g.cells[g.at(x, y, z)] = 1; }
  for (const e of b.v.values()) g.cells[g.at(e.x, e.y, e.z)] = passOf(e, b.open) ? 1 : 0;
  if (!layered && !GRIDS.has(b.v)) GRIDS.set(b.v, { open: b.open, grid: g, bounds });
  return g;
}
function flood(b, R) {
  const g = passGrid(b), { W, H, D, cells, at } = g, seen = new Uint8Array(cells.length), q = new Int32Array(cells.length);
  let n = 0;
  for (let x = g.mnx; x <= g.mxx; x++) for (let z = g.mnz; z <= g.mxz; z++) { const i = at(x, g.mxy, z); if (cells[i] && !seen[i]) { seen[i] = 1; q[n++] = i; } }
  const WD = W * D;
  for (let h = 0; h < n; h++) {
    const i = q[h], xi = i % W, zi = ((i - xi) / W) % D, yi = Math.floor(i / WD);
    const visit = j => { if (cells[j] && !seen[j]) { seen[j] = 1; q[n++] = j; } };
    if (xi + 1 < W) visit(i + 1); if (xi > 0) visit(i - 1);
    if (yi + 1 < H) visit(i + WD); if (yi > 0) visit(i - WD);
    if (zi + 1 < D) visit(i + W); if (zi > 0) visit(i - W);
  }
  return { has(k) { const [x, y, z] = k.split(',').map(Number);
    return x >= g.mnx && x <= g.mxx && y >= g.mny && y <= g.mxy && z >= g.mnz && z <= g.mxz && seen[at(x, y, z)] === 1; } };
}

module.exports = { run, THROUGH };
