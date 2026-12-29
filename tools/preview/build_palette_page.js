#!/usr/bin/env node
/*
 * Writes a dungeon in real blocks, three palettes to pick from (D364): tools/preview/carvers_deep_palettes.html (D432) and
 * tools/preview/first_reliquary_palettes.html (D566) and tools/preview/shard_circle_palettes.html (D598).
 *
 *   node tools/preview/build_palette_page.js [carvers_deep | first_reliquary | shard_circle | all]     (carvers_deep when none is named)
 *
 * The page's builders, kits and designs are copied out of the dungeon's versions page when this runs,
 * so the palette page always draws the same copies as the versions page. Each palette maps every page kind (and the shape
 * class a kit draws it in, as tools/export_dungeon.js names them) to a vanilla or BSP-Core block, and every block gets a
 * small pixel texture drawn in the page. Every copy rolls one of the three (D440, D443); tools/structure_palette.py holds them
 * for the game and checks that they name the same blocks as this page (python3 tools/structure_palette.py). Kinds that are our own
 * blocks, trap blocks, chests, guards and the boss keep the versions page's stand-in colours: their looks are settled.
 */
'use strict';
const fs = require('fs'), path = require('path');
const DIR = __dirname;

/* ---------- the builders, out of a versions page ---------- */
function buildersOf(src){
  const html = fs.readFileSync(path.join(DIR, src), 'utf8');
  const s0 = html.indexOf('/* ---------- palette: block kinds ---------- */'), s1 = html.indexOf('/* ---------- the viewer');
  if (s0 < 0 || s1 < 0) throw new Error(src + ' no longer has its palette or viewer markers');
  return html.slice(s0, s1).split('\n').filter(l => !l.startsWith("document.getElementById('legend')")).join('\n');
}

/* ---------- the blocks: a texture for each (pattern and colours), shared by the palettes ---------- */
/* patterns: noise, strata, bricks, small, tiles, polished, chiseled, cobble, planks, log, ore, shelf, staves, metal, bars, chain,
   rail, ladder, web, wire, glow, cluster, liquid, carpet, trapdoor, flat. Colours: base, dark, light, then an accent (moss, ore). */
const BLOCKS = {
  'stone': ['noise', '#7e7e7e', '#6d6d6d', '#8f8f8f'],
  'stone_bricks': ['bricks', '#7b7b7b', '#5c5c5c', '#8a8a8a'],
  'mossy_stone_bricks': ['bricks', '#7b7b7b', '#5c5c5c', '#8a8a8a', '#5b7330'],
  'cracked_stone_bricks': ['bricks', '#767676', '#575757', '#868686', 'crack'],
  'chiseled_stone_bricks': ['chiseled', '#787878', '#5a5a5a', '#929292'],
  'deepslate_bricks': ['bricks', '#4c4c50', '#2e2e32', '#5c5c61'],
  'cracked_deepslate_bricks': ['bricks', '#48484c', '#2b2b2f', '#58585d', 'crack'],
  'deepslate_tiles': ['tiles', '#3b3b3f', '#232326', '#4a4a4f'],
  'polished_deepslate': ['polished', '#4a4a4c', '#333335', '#5a5a5c'],
  'chiseled_deepslate': ['chiseled', '#46464a', '#2c2c2f', '#5d5d61'],
  'cobbled_deepslate': ['cobble', '#4f4f53', '#353538', '#646468'],
  'smooth_basalt': ['noise', '#4b4a50', '#3e3d42', '#57565c'],
  'tuff': ['strata', '#6c6d66', '#595a54', '#7f8078'],
  'polished_andesite': ['polished', '#858886', '#6c706e', '#979a98'],
  'calcite': ['noise', '#dfe0dc', '#cfd0cc', '#ececea'],
  'smooth_sandstone': ['polished', '#e0d6aa', '#cfc495', '#ebe2bb'],
  'smooth_stone': ['polished', '#9e9e9e', '#868686', '#adadad'],
  'polished_diorite': ['polished', '#c4c4c6', '#a9a9ab', '#d5d5d7'],
  'cobblestone': ['cobble', '#7a7a7a', '#585858', '#959595'],
  'mossy_cobblestone': ['cobble', '#727a6c', '#545c4e', '#8d9488', '#5b7330'],
  'gravel': ['noise', '#837d7a', '#5f5a58', '#a49f9c'],
  'granite': ['noise', '#976a58', '#7d5446', '#b38270'],
  'polished_granite': ['polished', '#a1705d', '#87594a', '#b5826e'],
  'mud_bricks': ['small', '#8a6a52', '#6a4f3c', '#9b7a60'],
  'packed_mud': ['noise', '#8d6b51', '#7a5b43', '#9f7c61'],
  'bricks': ['small', '#975846', '#b3a495', '#a86452'],
  'chiseled_red_sandstone': ['chiseled', '#b5622b', '#8f4a1d', '#c8763c'],
  'dark_oak_log': ['log', '#3d2b19', '#2c1f12', '#4a3520'],
  'stripped_dark_oak_log': ['log', '#5f4529', '#4d381f', '#6d5132'],
  'dark_oak_planks': ['planks', '#43301a', '#30220f', '#513a21'],
  'spruce_log': ['log', '#4f3721', '#3a2817', '#5d4229'],
  'stripped_spruce_log': ['log', '#76583a', '#614730', '#866748'],
  'spruce_planks': ['planks', '#735433', '#5b4227', '#81603b'],
  'oak_planks': ['planks', '#a2834f', '#83693d', '#b1925b'],
  'jungle_planks': ['planks', '#a0734d', '#7f5a3b', '#b2845b'],
  'jungle_log': ['log', '#584419', '#433312', '#6a5320'],
  'white_carpet': ['carpet', '#e9ecec', '#d2d6d6', '#f5f7f7'],
  'bookshelf': ['shelf', '#a2834f', '#5a3f1f', '#c9b28a'],
  'lectern': ['planks', '#a07c4b', '#7a5d37', '#b48f5a'],
  'barrel': ['staves', '#7a5a36', '#4f3a22', '#8d6a42'],
  'decorated_pot': ['flat', '#975a3e', '#7b4732', '#a8694a'],
  'anvil': ['metal', '#454749', '#323335', '#55585a'],
  'rail': ['rail', '#7a6450', '#9a9a9a', '#5d4a38'],
  'iron_bars': ['bars', '#a5a8ab', '#6f7275', '#c4c6c8'],
  'chain': ['chain', '#3b3f4a', '#262930', '#545a66'],
  'lantern': ['glow', '#f2b54a', '#4a4b52', '#ffe7a6'],
  'candle': ['flat', '#e9dcb6', '#cfc19a', '#f6edd2'],
  'cobweb': ['web', '#eef1f4', '#cfd5da', '#ffffff'],
  'ladder': ['ladder', '#8b6b3c', '#634b28', '#9c7a47'],
  'stone_pressure_plate': ['polished', '#8a8a8a', '#747474', '#9a9a9a'],
  'tripwire': ['wire', '#e8e8e8', '#bdbdbd', '#ffffff'],
  'redstone_wire': ['wire', '#c81b10', '#8a0f08', '#ff3a2a'],
  'dispenser': ['chiseled', '#707070', '#3d3d3d', '#8a8a8a'],
  'sticky_piston': ['planks', '#9d8a5e', '#6c7a4a', '#b39f72'],
  'lever': ['metal', '#8f8f8f', '#5f4a30', '#a8a8a8'],
  'bone_block': ['strata', '#e3dcc4', '#cfc7ad', '#efe9d6'],
  'water': ['liquid', '#3b6fd8', '#2f5bb8', '#5a8af0'],
  'water_cauldron': ['metal', '#3b3c40', '#2a2b2e', '#3b6fd8'],
  'lava': ['liquid', '#e0620f', '#b8430b', '#ffa13a'],
  'pointed_dripstone': ['strata', '#8b6b56', '#735644', '#a3806a'],
  'magma_block': ['glow', '#8d3a14', '#4c1d0b', '#ff8a2a'],
  'gold_block': ['polished', '#f3cf3a', '#d2a51e', '#fff17a'],
  'amethyst_cluster': ['cluster', '#9f6bd2', '#6e45a3', '#d7b8ff'],
  'sea_lantern': ['glow', '#cfe4dc', '#a3c3b8', '#f2fffb'],
  'bsp_core:magnatite_ore': ['ore', '#7e7e7e', '#6d6d6d', '#8f8f8f', '#6f8cc4'],
  'bsp_core:deepslate_magnatite_ore': ['ore', '#4a4a4e', '#3a3a3e', '#58585c', '#5f7bb3'],
  'spruce_trapdoor': ['trapdoor', '#6c4f2f', '#4f3a22', '#7e5d38'],
  'jungle_trapdoor': ['trapdoor', '#9a6d47', '#744f33', '#ad7f56'],
  'dark_oak_trapdoor': ['trapdoor', '#4a3520', '#2f2214', '#59412a']
};
/* blocks drawn with their parent's texture: slabs, walls, fences, carpets and plates of a block above */
const ALIAS = {
  'stone_brick_slab': 'stone_bricks', 'polished_andesite_slab': 'polished_andesite', 'andesite_wall': 'polished_andesite',
  'smooth_sandstone_slab': 'smooth_sandstone', 'cobblestone_slab': 'cobblestone', 'dark_oak_fence': 'dark_oak_planks',
  'dark_oak_slab': 'dark_oak_planks', 'oak_slab': 'oak_planks', 'spruce_slab': 'spruce_planks', 'smooth_stone_slab': 'smooth_stone',
  'mud_brick_slab': 'mud_bricks', 'polished_granite_slab': 'polished_granite', 'granite_wall': 'granite',
  'polished_diorite_slab': 'polished_diorite', 'spruce_fence': 'spruce_planks', 'jungle_slab': 'jungle_planks',
  'deepslate_brick_slab': 'deepslate_bricks', 'polished_deepslate_slab': 'polished_deepslate', 'deepslate_tile_wall': 'deepslate_tiles',
  'cobbled_deepslate_slab': 'cobbled_deepslate', 'light_weighted_pressure_plate': 'gold_block'
};

/* ---------- the three palettes: page kind -> block, or {shape class: block, '*': any other shape} ---------- */
/* what every palette shares: the furniture, metal, light, liquids, ore and loose fill */
const COMMON = {
  calc: { '*': 'calcite', panel: 'white_carpet', low: 'white_carpet' }, gravel: 'gravel', cloth: 'white_carpet',
  books: 'bookshelf', lectern: 'lectern', barrel: 'barrel', pot: 'decorated_pot', anvil: 'anvil', cart: 'barrel', rail: 'rail',
  iron: 'iron_bars', chain: 'chain', rope: 'chain', lantern: 'lantern', candle: 'candle', web: 'cobweb', ladder: 'ladder',
  plate: 'stone_pressure_plate', string: 'tripwire', redstone: 'redstone_wire', dispenser: 'dispenser', piston: 'sticky_piston',
  lev: 'lever', bone: 'bone_block', water: { '*': 'water', prop: 'water_cauldron' }, lava: 'lava', drip: 'pointed_dripstone',
  ember: 'magma_block', gold: { '*': 'gold_block', panel: 'light_weighted_pressure_plate' }, tet: 'amethyst_cluster', ill: 'sea_lantern',
  oreM: 'bsp_core:magnatite_ore', oreMD: 'bsp_core:deepslate_magnatite_ore'
};
const PAL = {
  A: { name: 'Andesite and stone brick', short: 'Grey quarry',
    text: 'The draft the test copy was exported with. Natural stone faces, stone-brick galleries going mossy and cracked, deepslate bricks and tiles on the lower levels, polished andesite for stairs, plinths and busts, and the cut blocks in pale smooth sandstone. Oak, spruce and dark oak timber. It sits in ordinary overworld stone without a seam.',
    dress: { ...COMMON,
      stone: 'stone', brick: { '*': 'stone_bricks', low: 'stone_brick_slab', high: 'stone_brick_slab' }, mossy: 'mossy_stone_bricks',
      cracked: 'cracked_stone_bricks', deep: 'deepslate_bricks', deeptile: 'deepslate_tiles', chis: 'chiseled_stone_bricks',
      polish: { '*': 'polished_andesite', low: 'polished_andesite_slab', high: 'polished_andesite_slab', prop: 'polished_andesite_slab', small: 'polished_andesite_slab', post: 'andesite_wall' },
      plinth: 'polished_andesite', cutst: { '*': 'smooth_sandstone', low: 'smooth_sandstone_slab', small: 'smooth_sandstone_slab', high: 'smooth_sandstone_slab' },
      spoil: { '*': 'cobblestone', prop: 'cobblestone_slab', low: 'cobblestone_slab', small: 'cobblestone_slab' },
      dwood: { '*': 'dark_oak_fence', full: 'dark_oak_log', prop: 'stripped_dark_oak_log', low: 'dark_oak_slab', mid: 'dark_oak_slab' },
      plank: { '*': 'oak_planks', low: 'oak_slab', high: 'oak_slab' }, wood: 'spruce_planks', slab: 'smooth_stone_slab', table: 'spruce_slab',
      trapdoor: 'spruce_trapdoor', phead: 'stone_bricks' } },
  B: { name: 'Granite and mud brick', short: 'Warm quarry',
    text: 'A granite quarry. Pink granite faces, workshops and galleries of mud brick weathering to packed mud and mossy cobble, red clay bricks deep down with polished granite floors, carved trims in chiselled red sandstone, and the cut blocks in white polished diorite, bright against the granite. Spruce and jungle timber. Warm in the open pit, it shows its seam where it meets grey stone.',
    dress: { ...COMMON,
      stone: 'granite', brick: { '*': 'mud_bricks', low: 'mud_brick_slab', high: 'mud_brick_slab' }, mossy: 'mossy_cobblestone',
      cracked: 'packed_mud', deep: 'bricks', deeptile: 'polished_granite', chis: 'chiseled_red_sandstone',
      polish: { '*': 'polished_granite', low: 'polished_granite_slab', high: 'polished_granite_slab', prop: 'polished_granite_slab', small: 'polished_granite_slab', post: 'granite_wall' },
      plinth: 'polished_granite', cutst: { '*': 'polished_diorite', low: 'polished_diorite_slab', small: 'polished_diorite_slab', high: 'polished_diorite_slab' },
      spoil: { '*': 'cobblestone', prop: 'cobblestone_slab', low: 'cobblestone_slab', small: 'cobblestone_slab' },
      dwood: { '*': 'spruce_fence', full: 'spruce_log', prop: 'stripped_spruce_log', low: 'spruce_slab', mid: 'spruce_slab' },
      plank: { '*': 'jungle_planks', low: 'jungle_slab', high: 'jungle_slab' }, wood: 'spruce_planks', slab: 'mud_brick_slab', table: 'jungle_slab',
      trapdoor: 'jungle_trapdoor', phead: 'mud_bricks' } },
  C: { name: 'Tuff and deepslate', short: 'Dark works',
    text: 'A dark working cut into tuff. Tuff faces, deepslate-brick galleries breaking into cracked bricks and mossy cobble, deepslate tiles and polished deepslate deeper down, chiselled deepslate trims, smooth basalt for stairs and plinths, and the cut blocks in pale smooth stone. Dark oak throughout. Lanterns and the sea-lantern cores read strongly against it; it is the gloomiest of the three.',
    dress: { ...COMMON,
      stone: 'tuff', brick: { '*': 'deepslate_bricks', low: 'deepslate_brick_slab', high: 'deepslate_brick_slab' }, mossy: 'mossy_cobblestone',
      cracked: 'cracked_deepslate_bricks', deep: 'deepslate_tiles', deeptile: 'polished_deepslate', chis: 'chiseled_deepslate',
      polish: { '*': 'smooth_basalt', low: 'polished_deepslate_slab', high: 'polished_deepslate_slab', prop: 'polished_deepslate_slab', small: 'polished_deepslate_slab', post: 'deepslate_tile_wall' },
      plinth: 'polished_deepslate', cutst: { '*': 'smooth_stone', low: 'smooth_stone_slab', small: 'smooth_stone_slab', high: 'smooth_stone_slab' },
      spoil: { '*': 'cobbled_deepslate', prop: 'cobbled_deepslate_slab', low: 'cobbled_deepslate_slab', small: 'cobbled_deepslate_slab' },
      dwood: { '*': 'dark_oak_fence', full: 'dark_oak_log', prop: 'stripped_dark_oak_log', low: 'dark_oak_slab', mid: 'dark_oak_slab' },
      plank: { '*': 'dark_oak_planks', low: 'dark_oak_slab', high: 'dark_oak_slab' }, wood: 'spruce_planks', slab: 'polished_deepslate_slab', table: 'dark_oak_slab',
      trapdoor: 'dark_oak_trapdoor', phead: 'deepslate_bricks' } }
};
/* the swatch board's groups: what each kind is for */
const GROUPS = [['Rock faces', ['stone']], ['Galleries and walls', ['brick', 'mossy', 'cracked']], ['Deep levels', ['deep', 'deeptile']],
  ['Carved and polished', ['chis', 'polish', 'plinth']], ['Cut stone and rubble', ['cutst', 'spoil', 'gravel']],
  ['Timber', ['dwood', 'plank', 'wood', 'trapdoor']], ['Ore (middle and large copies)', ['oreM', 'oreMD']]];

/* ---------- the page ---------- */
function pageOf(D){ return `<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${D.title}</title>
<link rel="preconnect" href="https://fonts.googleapis.com">
<link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
<link href="https://fonts.googleapis.com/css2?family=Silkscreen&family=IBM+Plex+Sans:wght@400;600&display=swap" rel="stylesheet">
<style>
${D.voice}
:root{color-scheme:dark;--bg:#0F1115;--panel:#10151C;--slot:#0C0E12;--dim:#2A2F3A;--muted:#9AA3B5;--ink:#E6E9F0;--teal:#19D3B0;--violet:#B58CFF;--gold:#FFD23A;--red:#FF6B5C}
*{box-sizing:border-box;min-width:0}
html,body{margin:0;background:var(--bg);color:var(--ink)}
body{font:16px/1.55 "IBM Plex Sans",system-ui,sans-serif;overflow-x:clip}
.band{padding:clamp(24px,4vw,48px) max(4vw,16px)}
h1{font:400 clamp(30px,4.4vw,46px)/1.05 Silkscreen,monospace;margin:0 0 10px;text-wrap:balance}
h2{font:400 clamp(24px,3vw,32px)/1.1 Silkscreen,monospace;margin:0 0 6px}
h3{font:400 18px/1.2 Silkscreen,monospace;margin:0 0 6px}
p{margin:0 0 10px;max-width:70ch}
.lede{color:var(--muted);max-width:80ch}
.note{color:var(--muted);font-size:14px}
.wrap{max-width:1240px;margin:0 auto}
.dg{display:grid;grid-template-columns:minmax(0,1.55fr) minmax(0,1fr);gap:18px;align-items:start}
@media(max-width:900px){.dg{grid-template-columns:minmax(0,1fr)}}
.view{position:relative;background:var(--slot);border:1px solid var(--dim);min-height:600px;height:clamp(600px,80vh,860px);overflow:hidden}
.view canvas{position:absolute;inset:0;width:100%;height:100%;display:block;touch-action:none;cursor:grab}
.lbl{position:absolute;transform:translate(-50%,-100%);font:400 11px/1 Silkscreen,monospace;color:var(--ink);background:rgba(12,14,18,.82);border:1px solid var(--dim);padding:3px 5px;white-space:nowrap;pointer-events:none}
.lbl.b{border-color:var(--red);color:#ffd2cc}.lbl.v{border-color:var(--violet)}.lbl.e{border-color:var(--teal)}.lbl.p{border-color:var(--gold)}.lbl.s{border-color:#ff2a1a;color:#ffc7bf}
.bar{position:absolute;left:8px;right:8px;bottom:8px;display:flex;flex-wrap:wrap;gap:6px;align-items:center}
.top{position:absolute;left:8px;top:8px;display:flex;flex-wrap:wrap;gap:6px;right:8px}
.top .gap{width:10px}
.key{font:400 13px/1 Silkscreen,monospace;background:var(--panel);color:var(--ink);border:1px solid var(--dim);min-height:36px;min-width:36px;padding:0 10px;cursor:pointer}
.key:hover{border-color:var(--muted)}.key:focus-visible{outline:2px solid var(--teal);outline-offset:1px}
.key[aria-pressed=true]{border-color:var(--teal);color:var(--teal)}
.key.big{min-height:44px;min-width:44px;font-size:16px}
.range{display:flex;align-items:center;gap:6px;background:var(--panel);border:1px solid var(--dim);padding:0 8px;min-height:36px;font:400 12px Silkscreen,monospace}
input[type=range]{accent-color:var(--teal);width:86px}
.card{background:var(--panel);border:1px solid var(--dim);padding:16px;display:flex;flex-direction:column;gap:8px}
.stats{display:grid;grid-template-columns:repeat(auto-fit,minmax(7.5em,1fr));gap:6px}
.stat{background:var(--slot);border:1px solid var(--dim);padding:6px 8px}
.stat b{display:block;font:400 18px/1.1 Silkscreen,monospace}.stat span{font-size:13px;color:var(--muted)}
.uses{display:grid;grid-template-columns:auto 1fr auto;gap:4px 8px;align-items:center;font-size:14px}
.uses canvas,.sws canvas{width:32px;height:32px;image-rendering:pixelated;border:1px solid #000;display:block}
.uses span:last-child{color:var(--muted);font-variant-numeric:tabular-nums}
.boards{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,340px),1fr));gap:14px;margin-top:14px}
.board{background:var(--panel);border:1px solid var(--dim);padding:14px;display:flex;flex-direction:column;gap:10px}
.board.on{border-color:var(--teal)}
.board h3 button{all:unset;cursor:pointer}.board h3 button:focus-visible{outline:2px solid var(--teal)}
.grp{font:400 12px/1.2 Silkscreen,monospace;color:var(--muted);margin-top:4px}
.sws{display:grid;grid-template-columns:repeat(auto-fill,minmax(150px,1fr));gap:6px}
.sw{display:flex;gap:8px;align-items:center;font-size:13px;line-height:1.25}
.sw small{display:block;color:var(--muted);font-size:12px}
ol li{margin:4px 0}
@media(prefers-reduced-motion:reduce){*{animation:none!important}}
</style>
</head>
<body>
<header class="band wrap">
  <h1>${D.title}</h1>
  ${D.lede}
</header>

<section class="band wrap" id="deep">
  <h2>One copy, three dresses</h2>
  ${D.keys}
  <div class="dg">
    <div class="view" id="v-${D.key}"></div>
    <div class="card" id="c-${D.key}"></div>
  </div>
</section>

<section class="band wrap" id="boards">
  <h2>Every block of each palette</h2>
  <p class="lede">What each page kind becomes in each palette, grouped by what it is for. Click a palette's name to show it in the viewer.</p>
  <div class="boards" id="b-${D.key}"></div>
</section>

<section class="band wrap">
  <h2>How a copy picks</h2>
  ${D.pick}
  <p class="note">Sample copies and stand-in colours for our own blocks; the textures are drawn by this page, not the game's own.</p>
</section>

<script src="https://cdnjs.cloudflare.com/ajax/libs/three.js/r128/three.min.js"></script>
<script>
{
${D.builders}${D.extra}
/* ======================= THE PALETTES (written by tools/preview/build_palette_page.js) ======================= */
const BLOCKS = ${JSON.stringify(D.blocks)};
const ALIAS = ${JSON.stringify(D.alias)};
const PAL = ${JSON.stringify(D.PAL)};
const GROUPS = ${JSON.stringify(D.GROUPS)};
/* the shape class of a stand-in's scale, as tools/export_dungeon.js names it */
function shapeClass(s){ if (!s) return 'full'; const [sx,sy,sz,,oy] = s;
  if (sx >= 0.95 && sz >= 0.95) return sy >= 0.95 ? 'full' : (oy < 0 ? 'low' : oy > 0 ? 'high' : 'mid');
  if ((sx <= 0.3 && sz >= 0.8) || (sz <= 0.3 && sx >= 0.8)) return 'panel';
  if (sx <= 0.5 && sz <= 0.5) return sy >= 0.8 ? 'post' : 'small';
  return 'prop'; }
/* the block a cell is written as in palette p, or null for our own blocks, chests, guards and the boss */
function blockFor(p, t, s){ const d = PAL[p].dress[t]; if (d == null) return null; if (typeof d === 'string') return d; const c = shapeClass(s); return d[c] || d['*'] || null; }
const texOf = id => BLOCKS[id] ? id : ALIAS[id] || id;
const CUT = new Set(['bars','chain','rail','ladder','web','wire','cluster']);
/* ---------- a block's 16 by 16 texture ---------- */
const TEX = {};
function texture(id){
  const key = texOf(id); if (TEX[key]) return TEX[key];
  const spec = BLOCKS[key] || ['flat','#ff00ff','#aa00aa','#ff66ff'];
  const [pat, base, dark, light, acc] = spec, c = document.createElement('canvas'); c.width = c.height = 16;
  const g = c.getContext('2d'); let h = 0; for (const ch of key) h = (h*31 + ch.charCodeAt(0)) >>> 0; const R = rng(h % 2147483646 + 1);
  const px = (x,y,col) => { g.fillStyle = col; g.fillRect(x,y,1,1); };
  const noisy = (x,y,p) => px(x,y, R() < (p||0.22) ? (R() < 0.5 ? dark : light) : base);
  const all = fn => { for (let y=0;y<16;y++) for (let x=0;x<16;x++) fn(x,y); };
  switch (pat){
    case 'noise': all((x,y) => noisy(x,y,0.32)); break;
    case 'strata': all((x,y) => px(x,y, (y%5===0 && R()<0.7) ? dark : R()<0.2 ? light : base)); break;
    case 'bricks': case 'small': { const w = pat==='small' ? 4 : 8; all((x,y) => { const row = y>>2, off = row%2 ? w>>1 : 0; px(x,y, (y%4===3 || (x+off)%w===w-1) ? dark : R()<0.18 ? light : base); }); break; }
    case 'tiles': all((x,y) => px(x,y, (y%4===3 || (x+((y>>2)%2?2:0))%4===3) ? dark : R()<0.15 ? light : base)); break;
    case 'polished': all((x,y) => px(x,y, (x===15||y===15) ? dark : (x===0||y===0) ? light : R()<0.08 ? light : base)); break;
    case 'chiseled': all((x,y) => { const e = Math.min(x,y,15-x,15-y); px(x,y, e===0||e===4 ? dark : e===1||e===5 ? light : (e>=6 && (x+y)%3===0) ? dark : base); }); break;
    case 'cobble': { const C = []; for (let i=0;i<11;i++) C.push([R()*16, R()*16, R()]);
      all((x,y) => { let a = 1e9, b = 1e9, k = 0; for (let i=0;i<C.length;i++){ const d = (C[i][0]-x)**2 + (C[i][1]-y)**2; if (d < a){ b = a; a = d; k = i; } else if (d < b) b = d; }
        px(x,y, Math.sqrt(b)-Math.sqrt(a) < 1 ? dark : C[k][2] < 0.35 ? light : base); }); break; }
    case 'planks': all((x,y) => px(x,y, y%4===3 ? dark : ((x*7+(y>>2)*5)%11===0) ? dark : R()<0.15 ? light : base)); break;
    case 'log': all((x,y) => px(x,y, (x%4===1 && R()<0.8) ? dark : R()<0.18 ? light : base)); break;
    case 'ore': all((x,y) => noisy(x,y,0.3)); for (let i=0;i<4;i++){ let x = 2+Math.floor(R()*11), y = 2+Math.floor(R()*11); for (let k=0;k<4;k++){ px(x,y,acc); x += R()<0.5?1:0; y += R()<0.5?1:0; } } break;
    case 'shelf': all((x,y) => px(x,y, (y<2||y>13||y===7||y===8) ? base : (x%3===0 ? dark : ['#7a3b2c','#2f5a7a','#5a7a2f','#7a6a2f'][(x>>1)%4]))); break;
    case 'staves': all((x,y) => px(x,y, (y===3||y===12) ? '#3b3b3b' : x%4===0 ? dark : R()<0.15 ? light : base)); break;
    case 'metal': all((x,y) => px(x,y, (x%5===0||y%5===0) ? dark : R()<0.1 ? light : base)); break;
    case 'bars': g.clearRect(0,0,16,16); all((x,y) => { if (x%5===1||x%5===2||y===0||y===15) px(x,y, x%5===2 ? dark : base); }); break;
    case 'chain': g.clearRect(0,0,16,16); all((x,y) => { if (x>=6&&x<=9 && (x===6||x===9||y%6===0)) px(x,y, y%6===0 ? light : base); }); break;
    case 'rail': g.clearRect(0,0,16,16); all((x,y) => { if (x===2||x===13) px(x,y,dark); else if (y%4===1) px(x,y,base); }); break;
    case 'ladder': g.clearRect(0,0,16,16); all((x,y) => { if (x===2||x===13) px(x,y,dark); else if (y%4===1) px(x,y,base); }); break;
    case 'web': g.clearRect(0,0,16,16); all((x,y) => { if (x===y||x===15-y||x===8||y===8||(Math.abs(x-8)+Math.abs(y-8))===6) px(x,y, R()<0.3 ? light : base); }); break;
    case 'wire': g.clearRect(0,0,16,16); all((x,y) => { if (y>=7&&y<=8 || x>=7&&x<=8) px(x,y, R()<0.3 ? light : base); }); break;
    case 'cluster': g.clearRect(0,0,16,16); all((x,y) => { const d = Math.abs(x-8)*2; if (y > d-2 && y > 3) px(x,y, x===8 ? light : base); }); break;
    case 'glow': all((x,y) => { const e = Math.min(x,y,15-x,15-y); px(x,y, e<2 ? dark : (e===2 ? base : light)); }); break;
    case 'liquid': all((x,y) => px(x,y, ((x+y*3)%7===0) ? light : R()<0.2 ? dark : base)); break;
    case 'carpet': all((x,y) => px(x,y, R()<0.2 ? dark : R()<0.1 ? light : base)); break;
    case 'trapdoor': all((x,y) => px(x,y, (x<2||x>13||y<2||y>13||y===7||y===8) ? dark : (x>=4&&x<=11&&y>=3&&y<=12&&(x===5||x===10)) ? '#00000000' : base)); break;
    default: all((x,y) => noisy(x,y,0.15));
  }
  if (acc && /^#/.test(acc) && pat !== 'ore'){ for (let i=0;i<5;i++){ let x = Math.floor(R()*16), y = Math.floor(R()*16); for (let k=0;k<6;k++){ px(x,y,acc); x = (x + (R()<0.5?1:-1) + 16) % 16; y = (y + (R()<0.6?1:0)) % 16; } } }
  if (acc === 'crack'){ let x = 3+Math.floor(R()*4), y = 0; while (y < 16){ px(x,y,'#2a2a2a'); y++; x += R()<0.4 ? (R()<0.5?-1:1) : 0; } }
  return TEX[key] = c;
}
/* ---------- the viewer: the versions page's, with palette keys and textured blocks ---------- */
const reduced = matchMedia('(prefers-reduced-motion: reduce)').matches;
const views = [];
function makeViewer(setKey){
  const set = SETS[setKey], host = document.getElementById(set.el), card = document.getElementById(set.card);
  if (typeof THREE === 'undefined'){ host.innerHTML = '<p class="note" style="padding:16px">The 3D viewer needs three.js from cdnjs, which did not load.</p>'; return null; }
  const canvas = document.createElement('canvas'); host.appendChild(canvas);
  const top = document.createElement('div'); top.className = 'top'; host.appendChild(top);
  const bar = document.createElement('div'); bar.className = 'bar'; host.appendChild(bar);
  const renderer = new THREE.WebGLRenderer({canvas, antialias:true}); renderer.setPixelRatio(Math.min(devicePixelRatio||1, 2));
  const scene = new THREE.Scene(); scene.background = new THREE.Color('#0C0E12');
  const cam = new THREE.PerspectiveCamera(38, 1, 0.5, 1200);
  scene.add(new THREE.HemisphereLight(0xdfe6ff, 0x2a2018, 0.9));
  const sun = new THREE.DirectionalLight(0xffffff, 0.7); sun.position.set(40,80,55); scene.add(sun);
  const box = new THREE.BoxGeometry(1,1,1);
  let meshes = [], earth = null, labels = [], cur = null;
  const st = {pal:'A', design:'1', size:'M', i:0, cut:1, peel:99, ground:true, turn:!reduced, yaw:0.65, pitch:0.42, dist:115, labels:!matchMedia('(max-width: 700px)').matches, axis:'x'};
  const caches = {}, mats = {};
  function mat(id){ if (mats[id]) return mats[id]; const tx = new THREE.CanvasTexture(texture(id)); tx.magFilter = THREE.NearestFilter; tx.minFilter = THREE.NearestFilter;
    const spec = BLOCKS[texOf(id)] || [], cut = CUT.has(spec[0]) || spec[0] === 'trapdoor', glow = spec[0] === 'glow' || id === 'lava' || id === 'redstone_wire';
    return mats[id] = glow ? new THREE.MeshBasicMaterial({map:tx}) : new THREE.MeshLambertMaterial({map:tx, alphaTest:cut ? 0.5 : 0, transparent:false, side:cut ? THREE.DoubleSide : THREE.FrontSide}); }
  const flat = {lit:new THREE.MeshLambertMaterial({color:0xffffff}), glow:new THREE.MeshBasicMaterial({color:0xffffff}), grass:new THREE.MeshLambertMaterial({color:0xffffff, transparent:true, opacity:0.16, depthWrite:false})};
  function build(c){
    if (caches[c.id]) return caches[c.id];
    const b = new Builder(c.seed); b.open = false; b.trapSeed = 0; c.build(b);
    let minX=999,maxX=-999,minZ=999,maxZ=-999,minY=0,maxY=0;
    for (const e of b.v.values()){ minX=Math.min(minX,e.x);maxX=Math.max(maxX,e.x);minZ=Math.min(minZ,e.z);maxZ=Math.max(maxZ,e.z);minY=Math.min(minY,e.y);maxY=Math.max(maxY,e.y); }
    const vox = [...b.v.values()], g0x = Math.min(-34,minX-4), g1x = Math.max(33,maxX+4), g0z = Math.min(-34,minZ-4), g1z = Math.max(33,maxZ+4);
    for (let x=g0x; x<=g1x; x++) for (let z=g0z; z<=g1z; z++){ const k = b.key(x,-1,z); if (!b.v.has(k) && !b.air.has(k)) vox.push({x,y:-1,z,t:'grass',s:null}); }
    return caches[c.id] = {vox, anchors:b.anchors.filter(a => a.cls !== 's'), size:[maxX-minX+1, maxZ-minZ+1], depth:-minY, height:maxY+1, g:[g0x,g1x,g0z,g1z], b:[minX,maxX,minZ,maxZ]};
  }
  function shade(x,y,z){ const h = Math.sin(x*12.9898+y*78.233+z*37.719)*43758.5453; return 0.9 + (h - Math.floor(h))*0.14; }
  function show(keepView){
    const i = set.concepts.findIndex(c => c.design===st.design && c.size===st.size); st.i = i;
    const c = set.concepts[i], d = build(c); cur = d; st.axis = c.axis || 'x';
    meshes.forEach(m => scene.remove(m)); meshes = [];
    const groups = new Map(), uses = new Map();
    for (const e of d.vox){
      let g;
      if (e.t === 'grass') g = 'flat:grass';
      else { const id = blockFor(st.pal, e.t, e.s); if (id){ g = 'b:' + id; uses.set(id, (uses.get(id)||0) + 1); } else g = (K[e.t]||[])[1] ? 'flat:glow' : 'flat:lit'; }
      if (!groups.has(g)) groups.set(g, []); groups.get(g).push(e); }
    for (const [g, arr] of groups){ const m = new THREE.InstancedMesh(box, g.startsWith('b:') ? mat(g.slice(2)) : flat[g.slice(5)], arr.length);
      m.instanceColor = new THREE.InstancedBufferAttribute(new Float32Array(arr.length*3), 3);   /* every mesh has its colours, even one the cut hides whole: its material may be compiled with them */
      m.userData = {vox:arr, flat:!g.startsWith('b:')}; m.renderOrder = g === 'flat:grass' ? 2 : 0; meshes.push(m); scene.add(m); }
    if (earth) scene.remove(earth);
    const [g0x,g1x,g0z,g1z] = d.g, ew = g1x-g0x+1, ed = g1z-g0z+1;
    earth = new THREE.Mesh(new THREE.BoxGeometry(ew, d.depth+4, ed), new THREE.MeshLambertMaterial({color:0x5b4630, transparent:true, opacity:0.08, depthWrite:false}));
    earth.userData = {cx:(g0x+g1x)/2, cz:(g0z+g1z)/2, w:ew, d:ed, lo:st.axis==='x'?g0x-0.5:g0z-0.5}; earth.position.set(earth.userData.cx, -1.5-(d.depth+4)/2, earth.userData.cz); earth.renderOrder = 1; scene.add(earth);
    labels.forEach(l => l.el.remove()); labels = d.anchors.map(a => { const el = document.createElement('div'); el.className = 'lbl ' + a.cls; el.textContent = a.text; host.appendChild(el); return {a, el}; });
    const [b0x,b1x,b0z,b1z] = d.b, lo = st.axis==='x' ? b0x : b0z, hi = st.axis==='x' ? b1x : b1z;
    cutR.min = lo-1; cutR.max = hi+1; if (!keepView){ st.cut = (lo<0 && hi>0) ? 1 : Math.round((lo+hi)/2)+1; st.dist = Math.min(300, Math.max(70, Math.max(d.size[0], d.size[1], d.depth)*2)); }
    cutR.value = st.cut; peelR.min = -d.depth-1; peelR.max = d.height+1; if (!keepView) st.peel = d.height+1; peelR.value = st.peel;
    if (!keepView) st.yaw = st.axis==='x' ? 1.2 : 0.35;
    aim(); apply(); renderCard(c, d, uses);
    palKeys.forEach(k => k.setAttribute('aria-pressed', k.dataset.v===st.pal)); designKeys.forEach(k => k.setAttribute('aria-pressed', k.dataset.v===st.design)); sizeKeys.forEach(k => k.setAttribute('aria-pressed', k.dataset.v===st.size));
    document.querySelectorAll('.board').forEach(el => el.classList.toggle('on', el.dataset.p === st.pal));
  }
  const m4 = new THREE.Matrix4(), col = new THREE.Color(), v3 = new THREE.Vector3(), target = new THREE.Vector3(0,-12,0);
  function aim(){ const d = cur, [b0x,b1x,b0z,b1z] = d.b, cx = st.axis==='x' ? (b0x+Math.min(b1x,st.cut))/2 : (b0x+b1x)/2, cz = st.axis==='z' ? (b0z+Math.min(b1z,st.cut))/2 : (b0z+b1z)/2; target.set(cx, (d.height - d.depth)/2, cz); }
  function apply(){
    for (const m of meshes){ let n = 0;
      for (const e of m.userData.vox){ if ((st.axis==='z' ? e.z : e.x) > st.cut || e.y > st.peel) continue; if (e.t==='grass' && !st.ground) continue;
        const s = e.s; if (s){ m4.makeScale(s[0],s[1],s[2]); m4.setPosition(e.x+s[3], e.y+s[4], e.z+s[5]); } else m4.makeTranslation(e.x, e.y, e.z);
        m.setMatrixAt(n, m4);
        if (m.userData.flat){ col.set((K[e.t]||['#ff00ff'])[0]); if (!(K[e.t]||[])[1]) col.multiplyScalar(shade(e.x,e.y,e.z)); } else col.setScalar(shade(e.x,e.y,e.z));
        m.setColorAt(n, col); n++; }
      m.count = n; m.instanceMatrix.needsUpdate = true; if (m.instanceColor) m.instanceColor.needsUpdate = true; }
    if (earth){ const u = earth.userData, full = st.axis==='x' ? u.w : u.d, hi = Math.min(st.cut+0.5, u.lo+full), f = Math.max(0.01,(hi-u.lo)/full), mid = (hi+u.lo)/2;
      earth.visible = st.ground; earth.scale.set(st.axis==='x'?f:1, 1, st.axis==='z'?f:1); earth.position.x = st.axis==='x' ? mid : u.cx; earth.position.z = st.axis==='z' ? mid : u.cz; }
  }
  function renderCard(c, d, uses){
    const P = PAL[st.pal], total = [...uses.values()].reduce((a,b) => a+b, 0), most = [...uses].sort((a,b) => b[1]-a[1]).slice(0,10);
    card.innerHTML = '<h3>' + st.pal + ': ' + P.name + '</h3><p>' + P.text + '</p><p class="note">' + ${D.note} + '</p>'
      + '<div class="stats"><div class="stat"><b>' + d.size[0] + ' × ' + d.size[1] + '</b><span>footprint, blocks</span></div><div class="stat"><b>' + d.depth + '</b><span>deepest, blocks down</span></div><div class="stat"><b>' + uses.size + '</b><span>kinds of block</span></div></div>'
      + '<h3 style="margin-top:6px">The blocks most used here</h3><div class="uses" id="uses"></div>';
    const u = card.querySelector('#uses');
    for (const [id, n] of most){ const cv = document.createElement('canvas'); cv.width = cv.height = 16; cv.getContext('2d').drawImage(texture(id),0,0); u.appendChild(cv);
      const nm = document.createElement('span'); nm.textContent = id.replace(/^bsp_core:/,'BSP-Core ').replace(/_/g,' '); u.appendChild(nm);
      const pc = document.createElement('span'); pc.textContent = Math.round(n/total*100) + ' %'; u.appendChild(pc); }
  }
  const palKeys = Object.keys(PAL).map(pk => { const k = document.createElement('button'); k.className = 'key big'; k.textContent = pk; k.title = PAL[pk].name; k.dataset.v = pk; k.addEventListener('click', () => { st.pal = pk; show(true); }); top.appendChild(k); return k; });
  { const gap = document.createElement('span'); gap.className = 'gap'; top.appendChild(gap); }
  const designKeys = [...new Set(set.concepts.map(c => c.design))].map(dk => { const c = set.concepts.find(x => x.design===dk), k = document.createElement('button'); k.className = 'key big'; k.textContent = dk; k.title = c.name; k.dataset.v = dk; k.addEventListener('click', () => { st.design = dk; show(); }); top.appendChild(k); return k; });
  { const gap = document.createElement('span'); gap.className = 'gap'; top.appendChild(gap); }
  const sizeKeys = ${D.sizes}.map(sk => { const k = document.createElement('button'); k.className = 'key big'; k.textContent = sk; k.title = CDZ[sk].word + (sk==='S' ? ' (arena form)' : ''); k.dataset.v = sk; k.addEventListener('click', () => { st.size = sk; show(); }); top.appendChild(k); return k; });
  function key(text, fn, pressed){ const k = document.createElement('button'); k.className = 'key'; k.textContent = text; if (pressed !== undefined) k.setAttribute('aria-pressed', pressed); k.addEventListener('click', () => fn(k)); bar.appendChild(k); return k; }
  function slider(text, min, max, val, fn){ const w = document.createElement('label'); w.className = 'range'; w.textContent = text; const r = document.createElement('input'); r.type = 'range'; r.min = min; r.max = max; r.value = val; r.addEventListener('input', () => fn(+r.value)); w.appendChild(r); bar.appendChild(w); return r; }
  const cutR = slider('CUT', -40, 40, 1, v => { st.cut = v; aim(); apply(); });
  const peelR = slider('PEEL', -60, 30, 30, v => { st.peel = v; apply(); });
  key('GROUND', k => { st.ground = !st.ground; k.setAttribute('aria-pressed', st.ground); apply(); }, true);
  key('LABELS', k => { st.labels = !st.labels; k.setAttribute('aria-pressed', st.labels); }, st.labels);
  key('TURN', k => { st.turn = !st.turn; k.setAttribute('aria-pressed', st.turn); }, st.turn);
  key('+', () => { st.dist = Math.max(25, st.dist*0.85); }); key('−', () => { st.dist = Math.min(380, st.dist/0.85); });
  let drag = null;
  canvas.addEventListener('pointerdown', e => { drag = {x:e.clientX, y:e.clientY}; canvas.setPointerCapture(e.pointerId); });
  canvas.addEventListener('pointermove', e => { if (!drag) return; st.yaw -= (e.clientX-drag.x)*0.008; st.pitch = Math.max(-0.2, Math.min(1.45, st.pitch + (e.clientY-drag.y)*0.006)); drag = {x:e.clientX, y:e.clientY}; });
  canvas.addEventListener('pointerup', () => { drag = null; });
  canvas.addEventListener('wheel', e => { e.preventDefault(); st.dist = Math.max(25, Math.min(380, st.dist * (e.deltaY > 0 ? 1.08 : 0.92))); }, {passive:false});
  let W = 0, H = 0;
  const ro = new ResizeObserver(() => { W = host.clientWidth; H = host.clientHeight; renderer.setSize(W, H, false); cam.aspect = W/Math.max(1,H); cam.updateProjectionMatrix(); });
  ro.observe(host);
  let last = performance.now(), visible = true;
  const io = new IntersectionObserver(es => { visible = es[0].isIntersecting; }); io.observe(host);
  function frame(t){
    const dt = Math.min(0.05,(t-last)/1000); last = t;
    if (visible){
      if (st.turn && !drag) st.yaw += dt*0.15;
      cam.position.set(target.x + Math.sin(st.yaw)*Math.cos(st.pitch)*st.dist, target.y + Math.sin(st.pitch)*st.dist, target.z + Math.cos(st.yaw)*Math.cos(st.pitch)*st.dist);
      cam.lookAt(target); renderer.render(scene, cam);
      for (const l of labels){ const a = l.a; if (!st.labels || (st.axis==='z' ? a.z : a.x) > st.cut+2 || a.y > st.peel+2){ l.el.style.display = 'none'; continue; }
        v3.set(a.x, a.y, a.z).project(cam); if (v3.z > 1){ l.el.style.display = 'none'; continue; }
        l.el.style.display = ''; l.el.style.left = ((v3.x+1)/2*W) + 'px'; l.el.style.top = ((1-v3.y)/2*H) + 'px'; }
    }
    requestAnimationFrame(frame);
  }
  show(); requestAnimationFrame(frame);
  return { pick(p){ st.pal = p; show(true); } };
}
/* ---------- the swatch boards ---------- */
function boards(view){
  const host = document.getElementById('b-${D.key}');
  for (const p of Object.keys(PAL)){
    const P = PAL[p], el = document.createElement('div'); el.className = 'board'; el.dataset.p = p;
    const h = document.createElement('h3'), btn = document.createElement('button'); btn.textContent = p + ': ' + P.name; btn.addEventListener('click', () => { if (view) view.pick(p); document.getElementById('deep').scrollIntoView({behavior: reduced ? 'auto' : 'smooth'}); }); h.appendChild(btn); el.appendChild(h);
    const t = document.createElement('p'); t.className = 'note'; t.textContent = P.short; el.appendChild(t);
    for (const [name, kinds] of GROUPS){
      const g = document.createElement('div'); g.className = 'grp'; g.textContent = name; el.appendChild(g);
      const sws = document.createElement('div'); sws.className = 'sws'; el.appendChild(sws);
      const seen = new Set();
      for (const k of kinds){ const d = P.dress[k], ids = typeof d === 'string' ? [d] : [...new Set(Object.values(d))];
        for (const id of ids){ if (seen.has(id)) continue; seen.add(id);
          const sw = document.createElement('div'); sw.className = 'sw'; const cv = document.createElement('canvas'); cv.width = cv.height = 16; cv.getContext('2d').drawImage(texture(id),0,0); sw.appendChild(cv);
          const tx = document.createElement('div'); tx.textContent = id.replace(/^bsp_core:/,'BSP-Core ').replace(/_/g,' '); const sm = document.createElement('small'); sm.textContent = k; tx.appendChild(sm); sw.appendChild(tx); sws.appendChild(sw); } } }
    host.appendChild(el);
  }
}
const view = makeViewer('${D.set}');
boards(view);
document.querySelectorAll('.board').forEach(el => el.classList.toggle('on', el.dataset.p === 'A'));
}
</script>
</body>
</html>
`; }

/* ---------- the First Reliquary (D566): its own blocks, its three palettes and its page ---------- */
const REL_BLOCKS = { ...BLOCKS,
  'terracotta': ['noise', '#985e43', '#87523a', '#a66a4e'],
  'light_blue_terracotta': ['noise', '#716d8a', '#625e79', '#7f7b98'],
  'purple_terracotta': ['noise', '#764656', '#663c4a', '#845161'],
  'oxidized_cut_copper': ['tiles', '#4fab90', '#3b8a73', '#62c2a5'],
  'prismarine_bricks': ['bricks', '#63aca0', '#4a8b80', '#7cc3b6'],
  'amethyst_block': ['cluster', '#8561c2', '#6845a0', '#b38ef3'],
  'red_wall_banner': ['carpet', '#a12722', '#7d1c18', '#c9a227'],
  'blue_wall_banner': ['carpet', '#35399d', '#272a78', '#c9a227'],
  'purple_wall_banner': ['carpet', '#7b2fbe', '#5c2290', '#c9a227'],
  'red_carpet': ['carpet', '#a12722', '#7d1c18', '#b8352f'],
  'blue_carpet': ['carpet', '#35399d', '#272a78', '#4448b3'],
  'purple_carpet': ['carpet', '#7b2fbe', '#5c2290', '#8e40d1'],
  'quartz_bricks': ['bricks', '#ebe5de', '#cfc8bf', '#f6f2ed'],
  'chiseled_quartz_block': ['chiseled', '#e7e2da', '#c9c2b8', '#f5f1ec'],
  'smooth_quartz': ['polished', '#ece6df', '#d6cfc6', '#f7f3ee'],
  'quartz_pillar': ['log', '#ebe5de', '#d3ccc3', '#f6f2ed'],
  'quartz_block': ['polished', '#e9e3dc', '#d1cac1', '#f4f0eb'],
  'diorite': ['noise', '#bcbcbc', '#9d9d9d', '#d8d8d8'],
  'polished_blackstone_bricks': ['bricks', '#302a33', '#1f1b22', '#3e3742'],
  'cracked_polished_blackstone_bricks': ['bricks', '#2c262f', '#1b181e', '#3a333e', 'crack'],
  'chiseled_polished_blackstone': ['chiseled', '#35303a', '#211d25', '#47404c'],
  'polished_blackstone': ['polished', '#35303a', '#252129', '#433d48'],
  'polished_basalt': ['strata', '#5a5a5e', '#454549', '#6b6b70'],
  'deepslate': ['strata', '#505055', '#3d3d42', '#606065'],
  'birch_log': ['log', '#d8d7d2', '#4a4a43', '#e8e7e2'],
  'birch_planks': ['planks', '#c0af79', '#a49565', '#cfbf88'],
  'birch_trapdoor': ['trapdoor', '#cdbd85', '#a49565', '#dccb94'],
  'coarse_dirt': ['noise', '#77553b', '#5d412c', '#8a6749'],
  'skeleton_skull': ['flat', '#d6d1c0', '#b8b2a0', '#e6e2d4'],
  'moss_carpet': ['carpet', '#596e2d', '#4a5c25', '#6c8538'],
  'hanging_roots': ['cluster', '#a1735c', '#7d5947', '#b8876e'],
  'azalea_leaves': ['noise', '#5a7425', '#45591c', '#6e8c2f', '#c56ba6'],
  'bell': ['metal', '#d9a838', '#9c7522', '#f2cd5e'],
  'honeycomb_block': ['small', '#e5a22c', '#c07f19', '#f3be4a'],
  'bsp_core:tetrium_ore': ['ore', '#7e7e7e', '#6d6d6d', '#8f8f8f', '#8a6fcf'],
  'bsp_core:deepslate_tetrium_ore': ['ore', '#4a4a4e', '#3a3a3e', '#58585c', '#7a5fbf'],
  'bsp_core:illyrium_ore': ['ore', '#7e7e7e', '#6d6d6d', '#8f8f8f', '#2fd3b0'],
  'bsp_core:deepslate_illyrium_ore': ['ore', '#4a4a4e', '#3a3a3e', '#58585c', '#24b294']
};
const REL_ALIAS = { ...ALIAS, 'quartz_slab': 'quartz_block', 'smooth_quartz_slab': 'smooth_quartz', 'diorite_wall': 'diorite',
  'polished_blackstone_brick_slab': 'polished_blackstone_bricks', 'polished_blackstone_slab': 'polished_blackstone',
  'polished_blackstone_wall': 'polished_blackstone', 'birch_fence': 'birch_planks', 'birch_slab': 'birch_planks',
  'spruce_trapdoor': 'spruce_trapdoor' };
/* what every Reliquary palette shares: the Carvers' Deep's furniture, plus the temple's own; gold is honeycomb, which looks gold and is worth little */
const REL_COMMON = { ...COMMON,
  gold: { '*': 'honeycomb_block', panel: 'light_weighted_pressure_plate' },
  tet: { '*': 'amethyst_cluster', full: 'bsp_core:tetrium_ore' }, ill: { '*': 'sea_lantern', full: 'bsp_core:illyrium_ore' },
  oreT: 'bsp_core:tetrium_ore', oreI: 'bsp_core:illyrium_ore', oreTD: 'bsp_core:deepslate_tetrium_ore', oreID: 'bsp_core:deepslate_illyrium_ore',
  soil: 'coarse_dirt', skull: 'skeleton_skull', moss: 'moss_carpet', root: 'hanging_roots', leaf: 'azalea_leaves', bell: 'bell' };
const REL_PAL = {
  A: { name: 'Stone brick and deepslate', short: 'Weathered grey',
    text: 'The versions page in real blocks. Stone-brick naves going mossy and cracked, deepslate bricks and tiles on the crypt levels, chiselled stone brick for the carved trims and polished andesite for stairs, plinths and sarcophagi. The murals are faded terracotta with glyphs of weathered green copper; red banners and carpets. Spruce timber. It sits in ordinary overworld stone without a seam.',
    dress: { ...REL_COMMON,
      stone: 'stone', brick: { '*': 'stone_bricks', low: 'stone_brick_slab' }, mossy: 'mossy_stone_bricks', cracked: 'cracked_stone_bricks',
      deep: 'deepslate_bricks', deeptile: 'deepslate_tiles', chis: 'chiseled_stone_bricks',
      polish: { '*': 'polished_andesite', prop: 'polished_andesite_slab' }, plinth: 'polished_andesite', sarc: 'polished_andesite',
      mural: 'terracotta', glyph: 'oxidized_cut_copper', banner: 'red_wall_banner', carpet: 'red_carpet',
      dwood: { '*': 'spruce_fence', full: 'spruce_log' }, wood: { '*': 'spruce_planks', prop: 'spruce_slab' }, table: 'spruce_slab',
      slab: 'smooth_stone_slab', trapdoor: 'spruce_trapdoor', phead: 'stone_bricks' } },
  B: { name: 'Quartz and calcite', short: 'White marble',
    text: 'A white marble temple over a grey crypt. Quartz-brick naves weathering to diorite and mossy stone brick, calcite rock, chiselled quartz trims, smooth quartz stairs and sarcophagi and quartz pillars for the plinths; the crypt levels in stone brick and smooth stone. The murals are pale blue terracotta with prismarine glyphs; blue banners and carpets. Birch timber. The brightest of the three: it stands out of any hillside.',
    dress: { ...REL_COMMON,
      stone: 'calcite', brick: { '*': 'quartz_bricks', low: 'quartz_slab' }, mossy: 'mossy_stone_bricks', cracked: 'diorite',
      deep: 'stone_bricks', deeptile: 'smooth_stone', chis: 'chiseled_quartz_block',
      polish: { '*': 'smooth_quartz', prop: 'smooth_quartz_slab' }, plinth: 'quartz_pillar', sarc: 'quartz_block',
      mural: 'light_blue_terracotta', glyph: 'prismarine_bricks', banner: 'blue_wall_banner', carpet: 'blue_carpet',
      dwood: { '*': 'birch_fence', full: 'birch_log' }, wood: { '*': 'birch_planks', prop: 'birch_slab' }, table: 'birch_slab',
      slab: 'smooth_quartz_slab', trapdoor: 'birch_trapdoor', phead: 'quartz_bricks' } },
  C: { name: 'Blackstone and deepslate', short: 'Shadowed',
    text: 'A dark temple. Polished blackstone-brick naves breaking into cracked bricks and mossy cobble, deepslate rock, deepslate tiles and polished deepslate on the crypt levels, chiselled blackstone trims, polished blackstone stairs, chiselled deepslate plinths and basalt sarcophagi. The murals are purple terracotta with amethyst glyphs that pick up the shards\' colour; purple banners and carpets. Dark oak timber. The gloomiest of the three; lanterns and candles read strongly against it.',
    dress: { ...REL_COMMON,
      stone: 'deepslate', brick: { '*': 'polished_blackstone_bricks', low: 'polished_blackstone_brick_slab' }, mossy: 'mossy_cobblestone',
      cracked: 'cracked_polished_blackstone_bricks', deep: 'deepslate_tiles', deeptile: 'polished_deepslate', chis: 'chiseled_polished_blackstone',
      polish: { '*': 'polished_blackstone', prop: 'polished_blackstone_slab' }, plinth: 'chiseled_deepslate', sarc: 'polished_basalt',
      mural: 'purple_terracotta', glyph: 'amethyst_block', banner: 'purple_wall_banner', carpet: 'purple_carpet',
      dwood: { '*': 'dark_oak_fence', full: 'dark_oak_log' }, wood: { '*': 'dark_oak_planks', prop: 'dark_oak_slab' }, table: 'dark_oak_slab',
      slab: 'polished_blackstone_slab', trapdoor: 'dark_oak_trapdoor', phead: 'polished_blackstone_bricks' } }
};
const REL_GROUPS = [['Naves and walls', ['brick', 'mossy', 'cracked']], ['Crypt levels', ['deep', 'deeptile']],
  ['Carved and polished', ['chis', 'polish', 'plinth', 'sarc']], ['Murals, banners and carpets', ['mural', 'glyph', 'banner', 'carpet']],
  ['Rock and fill', ['stone', 'gravel', 'soil']], ['Timber', ['dwood', 'wood', 'table', 'trapdoor']], ['Gold trims', ['gold']],
  ['Ore (the three versions, not the arena form)', ['oreT', 'oreI', 'oreTD', 'oreID']]];
/* the viewer's copies: the three versions and the arena form, each its own key */
const REL_EXTRA = `
SETS.relp = { el:'v-rel', card:'c-rel', concepts: SETS.rel.concepts.map(c => ({ ...c, design:c.id, size:'M', sizeText:'Levels: ' + c.floors.replace(/^\\d+: /, '') + '.' }))
  .concat([{ id:'arena', design:'4', size:'M', name:'Arena form', build:relA, seed:SETS.rel.concepts[0].seed, axis:'x',
    sizeText:'Levels: nave, antechamber, crypt. The same for all three versions; for Region Guard\\'s arenas and staff placement, never in new land.' }]) };`;

/* ---------- the Shard Circle (D598): the Reliquary's kinds and furniture, the standing stones (calc) dressed per palette ---------- */
const SC_BLOCKS = { ...REL_BLOCKS,
  'andesite': ['noise', '#888888', '#737373', '#9b9b9b'],
  'sandstone': ['strata', '#d8cb9a', '#c4b585', '#e3d8ab'],
  'cut_sandstone': ['bricks', '#d9cc9c', '#bfb184', '#e5daae'],
  'chiseled_sandstone': ['chiseled', '#d6c897', '#b9aa7c', '#e4d8aa'],
  'orange_terracotta': ['noise', '#a15325', '#8c471f', '#b0602e'],
  'brown_terracotta': ['noise', '#4d3324', '#41291d', '#5a3d2b'],
  'cyan_terracotta': ['noise', '#575b5b', '#4a4e4e', '#656a6a'],
  'green_wall_banner': ['carpet', '#546d1b', '#405314', '#c9a227'],
  'green_carpet': ['carpet', '#546d1b', '#405314', '#627f21'],
  'yellow_wall_banner': ['carpet', '#f8c527', '#d9a61a', '#8b5a2b'],
  'yellow_carpet': ['carpet', '#f8c527', '#d9a61a', '#fbd348']
};
const SC_ALIAS = { ...REL_ALIAS, 'andesite_slab': 'andesite', 'cut_sandstone_slab': 'cut_sandstone', 'jungle_fence': 'jungle_planks' };
const SC_PAL = {
  A: { name: 'Grey sarsens', short: 'Andesite and stone brick',
    text: 'The versions page in real blocks. Standing stones and trilithons of rough andesite, stone-brick rings and shrines going mossy and cracked, deepslate bricks and tiles on the deep levels, chiselled stone brick for the carved bands and polished andesite for plinths, stairs and sarcophagi. Faded terracotta murals with glyphs of weathered green copper; green banners and carpets. Spruce timber. It sits in ordinary overworld stone without a seam.',
    dress: { ...REL_COMMON,
      calc: { '*': 'andesite', panel: 'andesite_slab', low: 'andesite_slab' },
      stone: 'stone', brick: { '*': 'stone_bricks', low: 'stone_brick_slab' }, mossy: 'mossy_stone_bricks', cracked: 'cracked_stone_bricks',
      deep: 'deepslate_bricks', deeptile: 'deepslate_tiles', chis: 'chiseled_stone_bricks',
      polish: { '*': 'polished_andesite', prop: 'polished_andesite_slab' }, plinth: 'polished_andesite', sarc: 'polished_andesite',
      mural: 'terracotta', glyph: 'oxidized_cut_copper', banner: 'green_wall_banner', carpet: 'green_carpet',
      dwood: { '*': 'spruce_fence', full: 'spruce_log' }, wood: { '*': 'spruce_planks', prop: 'spruce_slab' }, table: 'spruce_slab',
      slab: 'smooth_stone_slab', trapdoor: 'spruce_trapdoor', phead: 'stone_bricks' } },
  B: { name: 'Sun-baked', short: 'Sandstone and terracotta',
    text: 'A circle of sun-bleached stones. Standing stones of smooth sandstone, rings and shrines of cut sandstone weathering to plain sandstone and mossy cobble, the deep levels in baked terracotta, brown below, chiselled sandstone bands and cut sandstone plinths. Orange terracotta murals with grey-cyan glyphs; yellow banners and carpets. Jungle timber. The warmest of the three: it shows its seam where it meets grey stone.',
    dress: { ...REL_COMMON,
      calc: { '*': 'smooth_sandstone', panel: 'smooth_sandstone_slab', low: 'smooth_sandstone_slab' },
      stone: 'stone', brick: { '*': 'cut_sandstone', low: 'cut_sandstone_slab' }, mossy: 'mossy_cobblestone', cracked: 'sandstone',
      deep: 'terracotta', deeptile: 'brown_terracotta', chis: 'chiseled_sandstone',
      polish: { '*': 'smooth_sandstone', prop: 'smooth_sandstone_slab' }, plinth: 'cut_sandstone', sarc: 'smooth_sandstone',
      mural: 'orange_terracotta', glyph: 'cyan_terracotta', banner: 'yellow_wall_banner', carpet: 'yellow_carpet',
      dwood: { '*': 'jungle_fence', full: 'jungle_log' }, wood: { '*': 'jungle_planks', prop: 'jungle_slab' }, table: 'jungle_slab',
      slab: 'smooth_sandstone_slab', trapdoor: 'jungle_trapdoor', phead: 'cut_sandstone' } },
  C: { name: 'Shard-dark', short: 'Basalt and amethyst',
    text: 'A circle of dark stones round the shards. Standing stones of smooth basalt, rings and shrines of deepslate brick breaking into cracked bricks and mossy cobble over deepslate rock, deepslate tiles and polished deepslate on the deep levels, chiselled deepslate bands, polished basalt plinths and sarcophagi. Purple terracotta murals with amethyst glyphs that pick up the shards\' colour; purple banners and carpets. Dark oak timber. The gloomiest of the three; lanterns and the shards read strongly against it.',
    dress: { ...REL_COMMON,
      calc: { '*': 'smooth_basalt', panel: 'polished_deepslate_slab', low: 'polished_deepslate_slab' },
      stone: 'deepslate', brick: { '*': 'deepslate_bricks', low: 'deepslate_brick_slab' }, mossy: 'mossy_cobblestone',
      cracked: 'cracked_deepslate_bricks', deep: 'deepslate_tiles', deeptile: 'polished_deepslate', chis: 'chiseled_deepslate',
      polish: { '*': 'polished_deepslate', prop: 'polished_deepslate_slab' }, plinth: 'polished_basalt', sarc: 'polished_basalt',
      mural: 'purple_terracotta', glyph: 'amethyst_block', banner: 'purple_wall_banner', carpet: 'purple_carpet',
      dwood: { '*': 'dark_oak_fence', full: 'dark_oak_log' }, wood: { '*': 'dark_oak_planks', prop: 'dark_oak_slab' }, table: 'dark_oak_slab',
      slab: 'polished_deepslate_slab', trapdoor: 'dark_oak_trapdoor', phead: 'deepslate_bricks' } }
};
const SC_GROUPS = [['Standing stones', ['calc']], ['Rings and shrines', ['brick', 'mossy', 'cracked']], ['Deep levels', ['deep', 'deeptile']],
  ['Carved and polished', ['chis', 'polish', 'plinth', 'sarc']], ['Murals, banners and carpets', ['mural', 'glyph', 'banner', 'carpet']],
  ['Rock and fill', ['stone', 'gravel', 'soil']], ['Timber', ['dwood', 'wood', 'table', 'trapdoor']], ['Gold trims', ['gold']],
  ['Ore (the three versions, not the arena form)', ['oreT', 'oreI', 'oreTD', 'oreID']]];
/* the viewer's copies: the three versions and the arena form, each its own key */
const SC_EXTRA = `
SETS.scp = { el:'v-sc', card:'c-sc', concepts: SETS.sc.concepts.map(c => ({ ...c, design:c.id, size:'M', sizeText:'Levels: ' + c.floors.replace(/^\\d+: /, '') + '.' }))
  .concat([{ id:'arena', design:'4', size:'M', name:'Arena form', build:relB, seed:SETS.sc.concepts[0].seed, axis:'x',
    sizeText:'Levels: shrine ring, vault, boss chamber. The same for all three versions; for Region Guard\\'s arenas and staff placement, never in new land.' }]) };`;

/* ---------- the dungeons ---------- */
const DUNGEONS = {
  carvers_deep: { src: 'carvers_deep_versions.html', out: 'carvers_deep_palettes.html', key: 'cd', set: 'cd', extra: '',
    title: "The Carvers' Deep in real blocks: three palettes", sizes: "['S','M','L']", PAL, GROUPS, blocks: BLOCKS, alias: ALIAS,
    voice: "/* VOICE everyday: a designer's board of the three block palettes a quarry dungeon's copies roll between\n   IDEA the same carved copy dressed three ways (each copy rolls one), turning in the viewer, every block laid out on a swatch board under it\n   PICTURE one large turning voxel cutaway with palette keys A / B / C, designs 1 / 2 / 3 and sizes S / M / L; three swatch boards below\n   COLOUR BSP dark board: ground #0F1115, panels #10151C, slots #0C0E12; teal for the picked palette\n   TYPE Silkscreen for labels and keys, IBM Plex Sans for text\n   LAYOUT title band; viewer left with its card right (stacked under 900px); three boards in a row; picks */",
    lede: "<p class=\"lede\">The same copies as the versions page, dressed in the blocks a copy is written in. Every Carvers' Deep copy picks one of the three palettes at random when it is made, a third each, and keeps it. Only the stone, brick, timber and cut-stone dress changes between them; the furniture, rails, chains, lanterns, liquids, ore and loose gravel are the same in all three, and our own blocks (vault door, altar, Marked Tiles, puzzle pieces, the trap blocks) and the chests keep the stand-in colours of the versions page, since their looks are already chosen. Drag to turn, scroll or use + and &minus; to zoom; CUT opens the copy down its middle and PEEL lifts away the levels above.</p>",
    keys: "<p class=\"lede\">A, B and C show each palette; 1, 2 and 3 switch designs (Open Pit, Slanted Mine, Workshop Terraces); S, M and L switch sizes. The blocks are drawn as small pixel textures close to the game's, at the stand-ins' shapes.</p>",
    pick: "<p class=\"note\">Each copy rolls its palette from its own seed, after its traps, puzzle and rooms, so the same seed always makes the same copy in the same palette. The rooms, traps, chests, guards and puzzle are the same whichever palette it rolls; only the blocks named here change. The small (arena) copies roll theirs too.</p>",
    note: "c.design + ': ' + c.name + ', ' + CDZ[c.size].word + (c.size==='S' ? ' (arena form)' : '') + '. ' + c.sizeText" },
  first_reliquary: { src: 'first_reliquary_versions.html', out: 'first_reliquary_palettes.html', key: 'rel', set: 'relp', extra: REL_EXTRA,
    title: 'The First Reliquary in real blocks: three palettes', sizes: '[]', PAL: REL_PAL, GROUPS: REL_GROUPS, blocks: REL_BLOCKS, alias: REL_ALIAS,
    voice: `/* VOICE everyday: a designer's board of the three block palettes a sunken temple's copies could be written in
   IDEA the same temple dressed three ways, turning in the viewer, every block laid out on a swatch board under it
   PICTURE one large turning voxel cutaway with palette keys A / B / C and copies 1 / 2 / 3 / 4; three swatch boards below
   COLOUR BSP dark board: ground #0F1115, panels #10151C, slots #0C0E12; teal for the picked palette
   TYPE Silkscreen for labels and keys, IBM Plex Sans for text
   LAYOUT title band; viewer left with its card right (stacked under 900px); three boards in a row; picks */`,
    lede: '<p class="lede">The same copies as the versions page, dressed in the blocks a copy would be written in: three palettes to pick from. Only the stone, brick, carving, mural, cloth and timber dress changes between them; the furniture, chains, lanterns, candles, bells, liquids and our own blocks stay the same. Pick one, two or all three; with more than one, each copy rolls one when it is made and keeps it.</p>',
    keys: '<p class="lede">A, B and C show each palette; 1, 2 and 3 switch versions (Cruciform Cathedral, Twin Naves, Monastery of the Shards) and 4 shows the arena form. The blocks are drawn as small pixel textures close to the game’s, at the stand-ins’ shapes. The versions are about 160 blocks across, so give each a moment to draw.</p>',
    pick: '<p class="note">If more than one palette is picked, each copy rolls its palette from its own seed, after its traps, puzzle and rooms, so the same seed always makes the same copy in the same palette. The rooms, traps, chests, guards and puzzle are the same whichever palette it rolls; only the blocks named here change. The arena form rolls one too.</p>',
    note: "c.design + ': ' + c.name + '. ' + c.sizeText" },
  shard_circle: { src: 'shard_circle_versions.html', out: 'shard_circle_palettes.html', key: 'sc', set: 'scp', extra: SC_EXTRA,
    title: 'The Shard Circle in real blocks: three palettes', sizes: '[]', PAL: SC_PAL, GROUPS: SC_GROUPS, blocks: SC_BLOCKS, alias: SC_ALIAS,
    voice: `/* VOICE everyday: a designer's board of the three block palettes a ring of standing stones and its buried shrines could be written in
   IDEA the same henge dressed three ways, turning in the viewer, every block laid out on a swatch board under it
   PICTURE one large turning voxel cutaway with palette keys A / B / C and copies 1 / 2 / 3 / 4; three swatch boards below
   COLOUR BSP dark board: ground #0F1115, panels #10151C, slots #0C0E12; teal for the picked palette
   TYPE Silkscreen for labels and keys, IBM Plex Sans for text
   LAYOUT title band; viewer left with its card right (stacked under 900px); three boards in a row; picks */`,
    lede: '<p class="lede">The same copies as the versions page, dressed in the blocks a copy would be written in: three palettes to pick from. The standing stones, rings, shrines, carving, murals, cloth and timber change between them; the furniture, chains, lanterns, candles, liquids, the shards and our own blocks stay the same. Pick one, two or all three; with more than one, each copy rolls one when it is made and keeps it.</p>',
    keys: '<p class="lede">A, B and C show each palette; 1, 2 and 3 switch versions (Great Henge, The Spiral, The Seven Circles) and 4 shows the arena form. The blocks are drawn as small pixel textures close to the game’s, at the stand-ins’ shapes. The versions are about 155 blocks across, so give each a moment to draw.</p>',
    pick: '<p class="note">If more than one palette is picked, each copy rolls its palette from its own seed, after its traps, puzzle and rooms, so the same seed always makes the same copy in the same palette. The rooms, traps, chests, guards and puzzle are the same whichever palette it rolls; only the blocks named here change. The arena form rolls one too.</p>',
    note: "c.design + ': ' + c.name + '. ' + c.sizeText" }
};

if (require.main === module){
  const arg = process.argv[2] || 'carvers_deep', names = arg === 'all' ? Object.keys(DUNGEONS) : [arg];
  for (const name of names){
    const D = DUNGEONS[name]; if (!D) throw new Error('no palette page for ' + name + '; known: ' + Object.keys(DUNGEONS).join(', '));
    const page = pageOf({ ...D, builders: buildersOf(D.src) }), out = path.join(DIR, D.out);
    fs.writeFileSync(out, page);
    console.log(path.relative(process.cwd(), out) + ': ' + page.length + ' bytes, ' + Object.keys(D.PAL).length + ' palettes, ' + Object.keys(D.blocks).length + ' textured blocks');
  }
}
module.exports = { PAL, BLOCKS, ALIAS, DUNGEONS };
