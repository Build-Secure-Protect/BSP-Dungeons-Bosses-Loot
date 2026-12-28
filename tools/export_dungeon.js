#!/usr/bin/env node
/*
 * Exports one version and form of a dungeon page as the base and its overlays (D351, D352), for tools/gen_structures.py.
 *
 *   node tools/export_dungeon.js tools/preview/<dungeon>_versions.html <concept id> [out.json]
 *
 * The page's own builders run here as tools/preview/dryrun.js runs them. The kits are hooked to record things:
 *   - the chests (tier, and the way each faces), the guard spots and the boss, as the page places them;
 *   - what the page's kits name through Builder.rec: trap blocks and their facings, Sealing Rooms, the Boss Altar and its
 *     front, the vault and its door, the entrance, a puzzle's spots in its rule's order, a pit's plate and the trapdoors of its lid (D479);
 *   - the trap spots, the puzzle pool and the dressed rooms, which are deferred.
 * The base is built with every trap spot, puzzle and room dressing deferred, so it is the finished copy with the late
 * passes (moss, cracks, crumbling) already run. Every overlay is then built on a copy of that finished base: each trap
 * spot once per kind (and per pit depth), each puzzle of the pool on its own, each dressed room once per room kind of the
 * page (D353: treasuries and mural rooms never roll). The ore kits are left out: a copy's ore is picked after its
 * overlays, from the candidates written here (D352).
 *
 * Cells are written in the page's kinds and shape classes with the role a record gave them; no Minecraft ids. The checks
 * of tools/export_checks.js run on the result; a variant they find touching a part, or cutting a chest, a guard or the
 * boss off, is dropped and listed. The exit code is 0 only when every check passes.
 */
'use strict';
const fs = require('fs'), path = require('path');
const checks = require('./export_checks');

/* ---------- the page, loaded as the dry run loads it ---------- */
function stub(name) {
  const f = function () { return stub(name + '()'); };
  return new Proxy(f, {
    get(t, p) {
      if (p === Symbol.toPrimitive) return () => 0;
      if (p === 'then') return undefined;
      if (p === 'length') return 0;
      if (p === 'clientWidth' || p === 'clientHeight') return 400;
      if (p === 'style') return {};
      if (p === 'children') return [];
      if (p === 'getBoundingClientRect') return () => ({ left: 0, top: 0, width: 400, height: 260 });
      if (p === 'querySelectorAll') return () => [stub('b1'), stub('b2'), stub('b3')];
      return stub(name + '.' + String(p));
    },
    apply() { return stub(name + '()'); },
    construct() { return stub('new ' + name); },
    set() { return true; }
  });
}
function loadPage(file) {
  global.document = stub('document'); global.window = stub('window');
  global.matchMedia = () => ({ matches: false }); global.devicePixelRatio = 1;
  global.ResizeObserver = class { observe() {} }; global.IntersectionObserver = class { observe() {} };
  global.requestAnimationFrame = () => 0; global.performance = { now: () => 0 }; global.setInterval = () => 0;
  global.THREE = stub('THREE');
  const html = fs.readFileSync(file, 'utf8');
  const start = html.lastIndexOf('<script>'), end = html.indexOf('</script>', start);
  let src = html.slice(start + '<script>'.length, end);
  const close = src.lastIndexOf('}');
  src = src.slice(0, close) + '\nglobalThis.__X = { Builder, SETS, K, rng, TRAPS: typeof TRAPS !== "undefined" ? TRAPS : null };\n' + src.slice(close);
  (0, eval)(src);
  return globalThis.__X;
}

/* ---------- shape classes: a prop's scale and offset, as the palette reads them ---------- */
function shapeClass(s) {
  if (!s) return 'full';
  const [sx, sy, sz, , oy] = s;
  if (sx >= 0.95 && sz >= 0.95) return sy >= 0.95 ? 'full' : (oy < 0 ? 'low' : oy > 0 ? 'high' : 'mid');
  if ((sx <= 0.3 && sz >= 0.8) || (sz <= 0.3 && sx >= 0.8)) return 'panel';
  if (sx <= 0.5 && sz <= 0.5) return sy >= 0.8 ? 'post' : 'small';
  return 'prop';
}
/* the side a thin prop leans on, from its offset (a ladder's or a banner's wall), or null */
function leanOf(s) {
  if (!s) return null;
  const [, , , ox, oy, oz] = s, m = Math.max(Math.abs(ox), Math.abs(oy), Math.abs(oz));
  if (m < 0.3) return null;
  if (Math.abs(ox) === m) return ox > 0 ? 'east' : 'west';
  if (Math.abs(oz) === m) return oz > 0 ? 'south' : 'north';
  return oy > 0 ? 'up' : 'down';
}

const ROOM_FIXED = new Set(['treasury', 'murals']);   // D353: never roll
const CHEST = /^ch([BMEL])$/;

function main() {
  const [file, id, outArg] = process.argv.slice(2);
  if (!file || !id) { console.error('usage: node tools/export_dungeon.js <page.html> <concept id> [out.json]'); process.exit(2); }
  const dungeon = path.basename(file).replace(/_versions\.html$/, '');
  const T = loadPage(file), BP = T.Builder.prototype;
  const concepts = Object.values(T.SETS).flatMap(s => s.concepts), c = concepts.find(x => String(x.id) === String(id));
  if (!c) { console.error('no concept ' + id + ' in ' + file); process.exit(2); }
  const orig = { rec: BP.rec, chest: BP.chest, guard: BP.guard, boss: BP.boss, trapSpot: BP.trapSpot, decor: BP.decor,
    puzzlePool: BP.puzzlePool, magnatite: BP.magnatite, ores: BP.ores };
  if (!orig.rec || !orig.puzzlePool) { console.error(file + ' has no Builder.rec or puzzlePool: its kits are not ready for the exporter (D360)'); process.exit(2); }

  /* the room kinds the page's halls use (D353), from every concept of the page */
  const roomKinds = new Set();
  BP.decor = function (x0, y0, z0, x1, y1, z1, kind) { if (kind) roomKinds.add(kind); };
  for (const cc of concepts) for (const fn of [cc.build, cc.arena]) if (fn) { const b = new T.Builder(cc.seed); fn(b); }
  const rollKinds = [...roomKinds].filter(k => !ROOM_FIXED.has(k)).sort();

  /* the hooks: every record goes to the builder it was made on */
  BP.rec = function (type, d) { (this.recs || (this.recs = [])).push({ type, ...d }); };
  BP.chest = function (x, y, z, t) { orig.chest.call(this, x, y, z, t); this.rec('chest', { at: [x, y, z], tier: t }); };
  BP.guard = function (x, y, z) { orig.guard.call(this, x, y, z); this.rec('guard', { at: [x, y, z] }); };
  BP.boss = function (x, y, z) { orig.boss.call(this, x, y, z); this.rec('boss', { at: [x, y, z] }); };
  BP.trapSpot = function (...a) { if (this.deferring) this.deferred.traps.push(a); else orig.trapSpot.apply(this, a); };
  BP.decor = function (...a) { if (this.deferring && !ROOM_FIXED.has(a[6])) this.deferred.rooms.push(a); else orig.decor.apply(this, a); };
  BP.puzzlePool = function (pool) { if (this.deferring) this.deferred.pools.push(pool); else orig.puzzlePool.call(this, pool); };
  BP.magnatite = function (...a) { this.deferred.ore = { kit: 'magnatite', n: a[0], keep: a[1], levels: a[2] }; };
  BP.ores = function (...a) { this.deferred.ore = { kit: 'ores', n: a[0], keep: a[1] }; };

  const forms = {};
  for (const open of [false, true]) forms[open ? 'open' : 'shut'] = buildForm(T, c, open, rollKinds);
  const result = assemble(T, dungeon, c, forms.shut, rollKinds);
  const report = checks.run(T, result, forms);
  result.checks = report.lines;
  const out = outArg || path.join(__dirname, '..', 'build', 'dungeon_export', `${dungeon}_${c.id}.json`);
  fs.mkdirSync(path.dirname(out), { recursive: true });
  fs.writeFileSync(out, JSON.stringify(result));
  for (const l of report.lines) console.log(l);
  console.log(`${dungeon} ${c.id}: base ${result.base.length} cells, ${result.tokens.length} tokens, ${result.traps.length} trap spots `
    + `(${result.traps.reduce((s, t) => s + t.variants.length, 0)} variants kept, ${result.traps.reduce((s, t) => s + t.dropped.length, 0)} dropped), `
    + `${result.puzzles.length} puzzles, ${result.rooms.length} dressed rooms, written to ${path.relative(process.cwd(), out)}`);
  console.log(report.failed ? `${report.failed} check(s) failed` : 'all export checks passed');
  process.exit(report.failed ? 1 : 0);
}

/* ---------- an overlay's cells: a layer over the finished base, keeping only what the overlay changes ----------
   A form of a large dungeon has hundreds of overlays (every trap of every spot, every puzzle, every room kind of every room); a whole
   copy of the base for each runs out of memory (DBL-8b2c). The kits only set, delete and read cells; none rewrites a cell it read, so
   an overlay hands back the base's own cell where it changed nothing. */
class LayerMap {
  constructor(base) { this.base = base; this.own = new Map(); this.gone = new Set(); }
  get(k) { const e = this.own.get(k); return e !== undefined ? e : this.gone.has(k) ? undefined : this.base.get(k); }
  has(k) { return this.own.has(k) || (!this.gone.has(k) && this.base.has(k)); }
  set(k, v) { this.gone.delete(k); this.own.set(k, v); return this; }
  delete(k) { const had = this.has(k); this.own.delete(k); if (this.base.has(k)) this.gone.add(k); return had; }
  get size() { let n = this.own.size; for (const k of this.base.keys()) if (!this.own.has(k) && !this.gone.has(k)) n++; return n; }
  *keys() { for (const k of this.base.keys()) if (!this.own.has(k) && !this.gone.has(k)) yield k; yield* this.own.keys(); }
  *values() { for (const k of this.keys()) yield this.get(k); }
  *entries() { for (const k of this.keys()) yield [k, this.get(k)]; }
  [Symbol.iterator]() { return this.entries(); }
  forEach(fn) { for (const [k, v] of this.entries()) fn(v, k, this); }
  changed() { return [...this.own.keys(), ...this.gone]; }
}
class LayerSet {
  constructor(base) { this.base = base; this.own = new Set(); this.gone = new Set(); }
  has(k) { return this.own.has(k) || (!this.gone.has(k) && this.base.has(k)); }
  add(k) { this.gone.delete(k); if (!this.base.has(k)) this.own.add(k); return this; }
  delete(k) { const had = this.has(k); this.own.delete(k); if (this.base.has(k)) this.gone.add(k); return had; }
  get size() { let n = this.own.size; for (const k of this.base) if (!this.gone.has(k)) n++; return n; }
  *values() { for (const k of this.base) if (!this.gone.has(k)) yield k; yield* this.own; }
  keys() { return this.values(); }
  [Symbol.iterator]() { return this.values(); }
  forEach(fn) { for (const k of this.values()) fn(k, k, this); }
  changed() { return [...this.own, ...this.gone]; }
}

/* ---------- one form (secrets shut, or open for the reach checks): the base, then every overlay on a layer over it ---------- */
function buildForm(T, c, open, rollKinds) {
  const base = new T.Builder(c.seed); base.open = open; base.deferring = true; base.deferred = { traps: [], rooms: [], pools: [], ore: null };
  c.build(base); base.deferring = false;
  const clone = () => {
    const b = new T.Builder(c.seed); b.open = open; b.deferred = { traps: [], rooms: [], pools: [], ore: null };
    b.v = new LayerMap(base.v); b.air = new LayerSet(base.air); b.anchors = []; b.minY = base.minY;
    b.st = { rooms: 0, cor: {}, sec: [] }; b.tSalt = base.tSalt; b.trapSeed = base.trapSeed; b.recs = []; return b;
  };
  const traps = base.deferred.traps.map((args, i) => {
    const variants = [], skip = (args[6] && args[6].skip) || [];   // D584: the traps the page says cannot fit at this spot
    for (const band of ['mild', 'mid', 'deadly']) for (const kind of T.TRAPS[band]) {
      if (skip.includes(kind)) continue;
      const depths = kind === 'shallow pit' ? [3, 4, 5] : kind === 'deep pit' ? [8, 9, 10, 11, 12] : [null];
      for (const depth of depths) {
        const b = clone(); b.trapForce = { kind, depth }; b.trapDepth = null; T.Builder.prototype.trapSpot.apply(b, args); b.trapForce = null;
        /* a pit the page cut short (D437) keeps its real depth, each depth once */
        const real = b.trapDepth != null ? b.trapDepth : depth;
        if (variants.some(v => v.kind === kind && v.depth === real)) continue;
        variants.push({ kind, band, depth: real == null ? (kind === 'spike pit' ? 6 : kind === 'lava pit' ? 4 : kind === 'crumbling tiles' ? 3 : 0) : real, b });
      }
    }
    return { index: i, args, skip, variants };
  });
  const pools = base.deferred.pools.map(pool => pool.map(([code, rule, fn]) => { const b = clone(); fn(b); return { code, rule, b }; }));
  const rooms = base.deferred.rooms.map((a, i) => {
    const kinds = [a[6], ...rollKinds.filter(k => k !== a[6])];
    return { index: i, box: a.slice(0, 6), kind: a[6], variants: kinds.map((k, j) => {
      const b = clone(); b.r = T.rng(c.seed * 7919 + i * 104729 + rollKinds.indexOf(k) * 131 + 17); T.Builder.prototype.decor.call(b, ...a.slice(0, 6), k);
      return { kind: k, b };
    }) };
  });
  return { base, traps, pools, rooms };
}

/* ---------- cells, tokens and the parts record ---------- */
function assemble(T, dungeon, c, F, rollKinds) {
  const base = F.base, tokens = [], tokenIx = new Map();
  const token = t => { const k = JSON.stringify(t); if (!tokenIx.has(k)) { tokenIx.set(k, tokens.length); tokens.push(t); } return tokenIx.get(k); };
  const AIR = token({ k: 'air' });
  const key = (x, y, z) => x + ',' + y + ',' + z, unkey = k => k.split(',').map(Number);
  /* the things the base records */
  const recs = base.recs || [];
  const chests = recs.filter(r => r.type === 'chest' && base.get(...r.at) === 'ch' + r.tier);
  const guards = recs.filter(r => r.type === 'guard'), bosses = recs.filter(r => r.type === 'boss');
  const altarRec = recs.find(r => r.type === 'altar'), vaultRecs = recs.filter(r => r.type === 'vault'), entrance = recs.find(r => r.type === 'entrance');
  const DV = { north: [0, -1], south: [0, 1], east: [1, 0], west: [-1, 0] };
  const cw = f => ({ north: 'east', east: 'south', south: 'west', west: 'north' })[f];
  /* the altar's six blocks (BossAltarBlock: the front row 0 to 2, the back row 3 to 5, left to right toward the front's clockwise side) */
  const altar = altarRec && (() => {
    const [x, y, z] = altarRec.at, f = DV[altarRec.facing], r = DV[cw(altarRec.facing)], cells = [];
    for (let row = 0; row < 2; row++) for (let col = -1; col <= 1; col++) cells.push({ at: [x + r[0] * col - f[0] * row, y, z + r[1] * col - f[1] * row], part: row * 3 + col + 1 });
    return { master: [x, y, z], facing: altarRec.facing, cells, step: [x + f[0], y, z + f[1]] };
  })();
  /* each vault door's nine blocks (VaultDoorBlock: row by row from the bottom, left to right as seen from the corridor) */
  const vaults = vaultRecs.map(v => {
    const [x, y, z] = v.door, r = DV[cw(v.facing)], cells = [];
    for (let row = 0; row < 3; row++) for (let col = -1; col <= 1; col++) cells.push({ at: [x + r[0] * col, y + row - 1, z + r[1] * col], part: row * 3 + col + 1 });
    return { master: [x, y, z], facing: v.facing, cells, inner: v.inner };
  });
  /* a chest faces away from a wall behind it into open floor; the Legendary chest faces as its altar does */
  const solid = (b, x, y, z) => { const t = b.get(x, y, z); return !!t && !checks.THROUGH.has(t) && !CHEST.test(t) && t !== 'guard' && t !== 'boss'; };
  const open = (b, x, y, z) => { const t = b.get(x, y, z); return t ? checks.THROUGH.has(t) : (y >= 0 || b.isAir(x, y, z)); };
  const chestFacing = (b, ch) => {
    const [x, y, z] = ch.at;
    if (altar && ch.tier === 'L' && x === altar.step[0] && y === altar.step[1] && z === altar.step[2]) return altar.facing;
    let best = null, score = -1;
    for (const f of ['south', 'west', 'north', 'east']) {
      const [dx, dz] = DV[f], s = (open(b, x + dx, y, z + dz) ? 2 : 0) + (solid(b, x - dx, y, z - dz) ? 1 : 0);
      if (s > score) { score = s; best = f; }
    }
    return best;
  };
  /* the role each record gives a cell */
  const roleCells = (b, list, from) => {
    const m = new Map(from || []);
    for (const r of list || []) {
      if (r.type === 'cell') { const { type, at, ...rest } = r; m.set(key(...at), rest); }
      else if (r.type === 'chest') m.set(key(...r.at), { role: 'chest', tier: r.tier, facing: chestFacing(b, r) });
      else if (r.type === 'guard' || r.type === 'boss') m.set(key(...r.at), { role: 'marker' });
    }
    return m;
  };
  const baseRoles = roleCells(base, recs);
  if (altar) for (const a of altar.cells) baseRoles.set(key(...a.at), { role: 'boss altar', facing: altar.facing, part: a.part });
  for (const v of vaults) for (const a of v.cells) baseRoles.set(key(...a.at), { role: 'vault door', facing: v.facing, part: a.part });
  const cellToken = (b, k, roles) => {
    const e = b.v.get(k), role = roles.get(k);
    /* a cell drawn on the page only is air, or the kind its record names to write there instead (as, with its scale s: the rail under an ore cart, D460;
       air over a Sealing Room's plate) */
    if (role && role.role === 'drawn') {
      if (!role.as || role.as === 'air') return AIR;
      const t = { k: role.as, s: shapeClass(role.s) }, lean = leanOf(role.s);
      if (lean) t.l = lean;
      return token(t);
    }
    if (!e) return role ? token({ k: 'air', ...role }) : AIR;
    const t = { k: e.t, s: shapeClass(e.s) };
    const lean = leanOf(e.s); if (lean) t.l = lean;
    /* a mural or glyph panel's thin side (D574): the wall it is set into lies across it, which a corner cannot tell */
    if ((e.t === 'mural' || e.t === 'glyph') && t.s === 'panel') t.ax = e.s[0] < e.s[2] ? 'x' : 'z';
    if (role) Object.assign(t, role);
    return token(t);
  };
  const baseKeys = [...new Set([...base.v.keys(), ...base.air])];
  const baseTok = new Map(baseKeys.map(k => [k, cellToken(base, k, baseRoles)]));

  /* an overlay variant: the cells that differ from the finished base; a cell its kit only draws keeps the base's block, unless its record names
     what to write there (as) */
  const diff = b => {
    const roles = roleCells(b, b.recs, baseRoles), out = [];
    /* only what the overlay changed can differ from the base: its cells, its air, and the cells its own records name */
    const keys = b.v instanceof LayerMap ? new Set([...b.v.changed(), ...b.air.changed(), ...(b.recs || []).filter(r => r.at).map(r => key(...r.at))])
      : new Set([...b.v.keys(), ...b.air, ...base.v.keys(), ...base.air]);
    for (const k of keys) {
      const role = roles.get(k);
      if (role && role.role === 'drawn' && !role.as) continue;
      const inB = b.v.has(k) || b.air.has(k);
      if (!inB) { if (baseTok.has(k)) out.push([k, AIR, 'unbuilt']); continue; }
      const t = cellToken(b, k, roles);
      if (t !== baseTok.get(k)) out.push([k, t]);
    }
    return out.sort((p, q) => (p[0] < q[0] ? -1 : 1)).map(([k, t, note]) => note ? [...unkey(k), t, note] : [...unkey(k), t]);
  };
  const thingsOf = b => (b.recs || []).filter(r => r.type !== 'cell' && r.type !== 'chest' && r.type !== 'guard' && r.type !== 'boss');
  const trapCellsOf = b => (b.recs || []).filter(r => r.type === 'cell' && r.role !== 'drawn' && r.role !== 'wall').map(({ type, ...r }) => r);

  const traps = F.traps.map(s => {
    const [x, y, z, axis, level, w] = s.args;
    return { at: [x, y, z], axis, level, width: w || 3, ...(s.skip.length ? { skip: s.skip } : {}), variants: s.variants.map(v => ({ kind: v.kind, band: v.band, depth: v.depth,
      cells: diff(v.b), blocks: trapCellsOf(v.b), rooms: thingsOf(v.b).filter(r => r.type === 'sealing room').map(r => r.inner),
      pits: thingsOf(v.b).filter(r => r.type === 'pit').map(r => ({ plate: r.plate, lid: r.lid })) })), dropped: [] };
  });
  const puzzles = F.pools.flatMap((pool, pi) => pool.map(p => {
    const rec = thingsOf(p.b).find(r => r.type === 'puzzle');
    return { pool: pi, code: p.code, rule: p.rule, cells: diff(p.b), spots: rec ? rec.spots : [], dropped: null };
  }));
  const rooms = F.rooms.map(r => ({ box: r.box, kind: r.kind, variants: r.variants.map(v => ({ kind: v.kind, cells: diff(v.b) })), dropped: [] }));

  /* ore candidates: wall cells next to air, outside the kit's keep boxes and three blocks from a door, by level (D82, D352) */
  let ore = null;
  const od = base.deferred.ore;
  if (od) {
    const OREWALL = new Set(['brick', 'mossy', 'cracked', 'deep', 'deeptile', 'stone', 'chis']), lvOf = y => y >= -13 ? 1 : y >= -27 ? 2 : y >= -43 ? 3 : 4;
    const doors = [...base.v.values()].filter(e => e.t === 'door');
    const banned = (x, y, z) => od.keep.some(([x0, y0, z0, x1, y1, z1]) => x >= x0 - 1 && x <= x1 + 1 && y >= y0 - 1 && y <= y1 + 1 && z >= z0 - 1 && z <= z1 + 1)
      || doors.some(d => Math.abs(d.x - x) <= 3 && Math.abs(d.y - y) <= 3 && Math.abs(d.z - z) <= 3);
    const D6 = [[1, 0, 0], [-1, 0, 0], [0, 1, 0], [0, -1, 0], [0, 0, 1], [0, 0, -1]];
    const cand = [];
    for (const e of base.v.values()) if (!e.s && OREWALL.has(e.t) && e.y < -2 && !banned(e.x, e.y, e.z) && D6.some(([a, b2, d]) => base.isAir(e.x + a, e.y + b2, e.z + d))) cand.push([e.x, e.y, e.z, lvOf(e.y)]);
    cand.sort((p, q) => p[1] - q[1] || p[0] - q[0] || p[2] - q[2]);
    ore = { kit: od.kit, n: od.n, levels: od.levels || 4, candidates: cand };
  }

  const baseCells = baseKeys.map(k => [...unkey(k), baseTok.get(k)]).sort((p, q) => p[1] - q[1] || p[2] - q[2] || p[0] - q[0]);
  return {
    format: 1, dungeon, id: c.id, name: c.name, seed: c.seed, rollKinds,
    tokens, base: baseCells, traps, puzzles, rooms, ore,
    parts: {
      entrance: entrance ? entrance.at : null,
      chests: chests.map(r => ({ at: r.at, tier: r.tier, facing: chestFacing(base, r) })),
      guards: guards.map(r => r.at), boss: bosses.map(r => r.at),
      altar: altar ? { master: altar.master, facing: altar.facing, cells: altar.cells.map(a => a.at), step: altar.step } : null,
      vaults: vaults.map(v => ({ master: v.master, facing: v.facing, door: v.cells.map(a => a.at), inner: v.inner }))
    }
  };
}

if (require.main === module) main();
module.exports = { shapeClass, leanOf, loadPage };
