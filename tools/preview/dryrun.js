#!/usr/bin/env node
/*
 * Dry run of a mock-up page's script, outside the browser.
 *
 *   node tools/preview/dryrun.js tools/preview/<page>.html
 *
 * It takes the page's last inline script, runs it against stand-in browser and three.js objects, then:
 *   - builds every concept of every set in SETS, in each form it has (world and arena, each with secrets shut and open),
 *     and prints its block count, bounds, chest counts by tier, guard spots, rooms, corridor styles and secrets;
 *   - fails if a block has a position that is not a number, or a kind with no colour in K;
 *   - checks that every chest and guard the builder placed is still there at the end (nothing carved later removed it)
 *     and stands on a block, and fails if not;
 *   - floods through the air from above the ground: with secrets open (and the sealed vault door counted open) every chest,
 *     guard and the boss must be reachable, or it fails; with secrets shut it prints how many are cut off (the vault and
 *     hidden rooms are meant to be). Cells only touching at corners do not connect, as players cannot pass them;
 *   - rolls every puzzle object (a const whose name ends in P plus a capital, with roll and hint) 300 times and
 *     fails if a roll starts already solved, or if its answer is missing.
 * Exit code 0 when everything passes.
 */
const fs = require('fs');
const file = process.argv[2];
if (!file) { console.error('usage: node tools/preview/dryrun.js <page.html>'); process.exit(2); }
const html = fs.readFileSync(file, 'utf8');
const start = html.lastIndexOf('<script>'), end = html.indexOf('</script>', start);
if (start < 0 || end < 0) { console.error('no inline script found'); process.exit(2); }
let src = html.slice(start + '<script>'.length, end);

/* a stand-in that answers anything: properties, calls and new */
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
global.document = stub('document'); global.window = stub('window');
global.matchMedia = () => ({ matches: false }); global.devicePixelRatio = 1;
global.ResizeObserver = class { observe() {} }; global.IntersectionObserver = class { observe() {} };
global.requestAnimationFrame = () => 0; global.performance = { now: () => 0 }; global.setInterval = () => 0;
global.THREE = stub('THREE');

/* hand the page's own objects out before its closing brace */
const puzzles = [...src.matchAll(/const (\w+P[A-Z]\w*) = \{/g)].map(m => m[1]);
const close = src.lastIndexOf('}');
src = src.slice(0, close) + `\nglobalThis.__T = { Builder, SETS, K, puzzles: { ${puzzles.map(n => n + ':' + n).join(', ')} } };\n` + src.slice(close);
eval(src);
const { Builder, SETS, K } = globalThis.__T;

/* record every chest and guard as it is placed */
const BP = Builder.prototype, oChest = BP.chest, oGuard = BP.guard;
BP.chest = function (x, y, z, t) { (this.log || (this.log = [])).push({ x, y, z, t: 'ch' + t }); return oChest.call(this, x, y, z, t); };
BP.guard = function (x, y, z) { (this.log || (this.log = [])).push({ x, y, z, t: 'guard' }); return oGuard.call(this, x, y, z); };
/* kinds a player walks or falls through; chests, guards and the boss are the targets themselves */
const THROUGH = new Set(['water', 'web', 'string', 'plate', 'trapdoor', 'ladder', 'redstone', 'carpet', 'moss', 'candle', 'lantern', 'chain',
  'banner', 'flame', 'sandtrap', 'bone', 'skull', 'ember', 'leaf', 'root', 'gravel', 'rail', 'plever']);
function reachable(b) {
  const N = 256, seen = new Uint8Array(N * N * N), id = (x, y, z) => ((x + 120) * N + (y + 100)) * N + (z + 120);
  const pass = (x, y, z) => {
    if (x < -110 || x > 110 || z < -110 || z > 110 || y < -95 || y > 60) return false;
    const e = b.v.get(b.key(x, y, z));
    /* only the four chest tiers count as chests: other kinds starting "ch" (chiselled stone, chain) are not chests */
    if (e) return THROUGH.has(e.t) || /^ch[BMEL]$|^guard$|^boss$/.test(e.t) || (b.open && e.t === 'door');
    return y >= 0 || b.air.has(b.key(x, y, z));
  };
  const q = [];
  for (let x = -100; x <= 100; x += 4) for (let z = -100; z <= 100; z += 4) if (pass(x, 30, z)) { seen[id(x, 30, z)] = 1; q.push(x, 30, z); }
  for (let i = 0; i < q.length; i += 3) {
    const x = q[i], y = q[i + 1], z = q[i + 2];
    for (const [a, c, d] of [[1, 0, 0], [-1, 0, 0], [0, 1, 0], [0, -1, 0], [0, 0, 1], [0, 0, -1]]) {
      const X = x + a, Y = y + c, Z = z + d, k = id(X, Y, Z);
      if (!seen[k] && pass(X, Y, Z)) { seen[k] = 1; q.push(X, Y, Z); }
    }
  }
  return (x, y, z) => [[0, 0, 0], [1, 0, 0], [-1, 0, 0], [0, 1, 0], [0, 0, 1], [0, 0, -1]].some(([a, c, d]) => seen[id(x + a, y + c, z + d)]);
}
const at = p => `${p.t} at ${p.x},${p.y},${p.z}`;

let failed = 0;
for (const [key, set] of Object.entries(SETS)) for (const c of set.concepts) {
  const forms = [['world', c.build, false], ['world-open', c.build, true]];
  if (c.arena) forms.push(['arena', c.arena, false], ['arena-open', c.arena, true]);
  for (const [form, fn, open] of forms) {
    const b = new Builder(c.seed); b.open = open; fn(b);
    const v = [...b.v.values()], n = { chB: 0, chM: 0, chE: 0, chL: 0, guard: 0, boss: 0 };
    let mnx = 1e9, mxx = -1e9, mnz = 1e9, mxz = -1e9, mny = 0, mxy = 0, bad = 0;
    const noColour = new Set();
    for (const e of v) {
      if (n[e.t] !== undefined) n[e.t]++;
      if (!K[e.t]) noColour.add(e.t);
      if (!Number.isFinite(e.x + e.y + e.z)) bad++;
      mnx = Math.min(mnx, e.x); mxx = Math.max(mxx, e.x); mnz = Math.min(mnz, e.z); mxz = Math.max(mxz, e.z); mny = Math.min(mny, e.y); mxy = Math.max(mxy, e.y);
    }
    const S = b.st;
    console.log(`${key} ${c.id} ${form.padEnd(10)} ${String(v.length).padStart(6)} blocks  ${mxx - mnx + 1} x ${mxz - mnz + 1}, ${-mny} down, ${mxy + 1} up  `
      + `B${n.chB} M${n.chM} E${n.chE} L${n.chL} guards ${n.guard} boss ${n.boss}`
      + (S ? `  rooms ${S.rooms}  corridors ${JSON.stringify(S.cor)}  secrets ${S.sec.length}` : ''));
    if (bad) { console.log('  FAIL: blocks at positions that are not numbers:', bad); failed++; }
    if (noColour.size) { console.log('  FAIL: kinds with no colour in K:', [...noColour].join(', ')); failed++; }
    if (n.chL !== 1) { console.log('  FAIL: a concept needs exactly one Legendary chest, found', n.chL); failed++; }
    const log = b.log || [], lost = log.filter(p => b.get(p.x, p.y, p.z) !== p.t);
    const floating = log.filter(p => !b.has(p.x, p.y - 1, p.z) && !(p.y - 1 === -1 && !b.isAir(p.x, -1, p.z)));
    if (lost.length) { console.log('  FAIL: placed, then removed or replaced by later building:', lost.map(at).join('; ')); failed++; }
    if (floating.length) { console.log('  FAIL: standing on nothing:', floating.map(at).join('; ')); failed++; }
    const reach = reachable(b), boss = v.filter(e => e.t === 'boss'), cut = [...log, ...boss.map(e => ({ x: e.x, y: e.y, z: e.z, t: 'boss' }))].filter(p => !reach(p.x, p.y, p.z));
    if (open && cut.length) { console.log('  FAIL: cannot be reached with secrets open:', cut.map(at).join('; ')); failed++; }
    else if (!open && cut.length) console.log(`  shut: ${cut.length} chests and guards behind secrets or the vault door`);
  }
}
const a = { say(t, cls) { this.last = t; this.cls = cls; }, ctx: stub('ctx') };
for (const [name, P] of Object.entries(globalThis.__T.puzzles)) {
  if (!P || typeof P.roll !== 'function' || typeof P.hint !== 'function') continue;
  let startOpen = 0, noAnswer = 0;
  for (let k = 0; k < 300; k++) {
    P.roll(a); if (P.open) startOpen++;
    a.last = ''; P.hint(a); if (!(P.open || /Answer/.test(a.last))) noAnswer++;
  }
  console.log(`puzzle ${name}: opened at the start ${startOpen} of 300, no answer ${noAnswer} of 300`);
  if (startOpen || noAnswer) failed++;
}
console.log(failed ? `${failed} check(s) failed` : 'all checks passed');
process.exit(failed ? 1 : 0);
