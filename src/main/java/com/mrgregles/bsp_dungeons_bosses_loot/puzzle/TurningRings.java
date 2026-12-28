package com.mrgregles.bsp_dungeons_bosses_loot.puzzle;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock.Light;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Notch;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Ways;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * The turning rings (relPF on the Shard Circle's page; D86, D592, D593): three rings of eight floor Marked Tiles round a
 * centre, each tile cut with a glyph; a pull Puzzle Lever per ring turns it one step, and a ring may drag the ring inside
 * it round with it. A keystone of three wall tiles, hidden away in the dungeon, shows the three glyphs that must meet
 * under the gate.
 *
 * <p><b>The room</b> is the copy's puzzle spots in this order (what the structures set, D592): the 24 ring tiles, the
 * outer ring first, each ring from its gate tile clockwise (seen from above); then the three pull levers, outer, middle
 * and inner; then the keystone's three wall tiles, outer, middle and inner. A copy with any other number of spots shows
 * nothing and answers nothing. A pull counts only while every ring tile and every lever is loaded; the keystone may stand
 * far away and is set when it is loaded. Nothing is loaded for this.
 *
 * <p><b>The roll</b> ({@link #roll}) picks six of the tile's sixteen glyphs from the seal's seed, then rolls as the page
 * does: each ring's key glyph, its eight glyphs (the key once, the rest of the other five), whether the outer ring drags
 * the middle and the middle the inner (each 65 in 100, D86), and the rings' start turns, never already solved.
 *
 * <p><b>A pull</b> on a ring's lever turns that ring one step: every glyph moves one tile clockwise; a dragging ring
 * turns the next ring in one step with it (the outer drags only the middle, the middle only the inner). The three gate
 * tiles holding the keystone's glyphs solve the puzzle ({@link CopySeals#puzzleSolved}): every tile and lever gold until
 * the boss returns, and later pulls do nothing. The gate tiles glow pale and never tell whether a glyph is right (D593);
 * the other ring tiles are dim; the keystone glows teal.
 *
 * <p><b>The return</b> ({@link #reset}) rolls anew, puts the rings at their new start and the levers back, and shows the
 * loaded tiles; the rest are shown as their chunks load ({@link TileCatchUp}), a lever by its own catch-up. The rings'
 * turns are kept per copy in saved data. In an arena copy the pieces stand still (D286).
 */
public final class TurningRings implements PuzzleRule {
    public static final String ID = "turning_rings";
    public static final TurningRings RULE = new TurningRings();
    /** The rings, the tiles in a ring, the glyphs a copy uses, and every spot. */
    public static final int RINGS = 3, TILES = 8, GLYPHS = 6, SPOTS = RINGS * TILES + RINGS + RINGS;
    /** D86: a ring drags the one inside it 65 times in 100 (the page). */
    public static final double DRAG = 0.65;
    /** The page's tries for a start that is not solved and needs a turn. */
    private static final int TRIES = 60;
    public static final String DATA = BspDungeonsBossesLoot.MODID + "_turning_rings";
    private static final long SALT = 0x7475_726E_5269_6E67L;
    static final String HELD = "message.bsp_dungeons_bosses_loot.rings.held";

    private TurningRings() {
    }

    public static void register() {
        PuzzleRules.register(ID, RULE);
        TileCatchUp.register(ID, RULE::show);
    }

    /**
     * A roll: each ring's key glyph (outer first), each ring's eight glyphs from its gate tile's (at turn 0), whether the
     * outer and the middle ring drag the next one in, and the rings' start turns. Glyphs are the tile's (0 to 15).
     */
    public record Roll(int[] key, int[][] rings, boolean[] drag, int[] start) {
        /** The glyph ring {@code ring} shows at the tile {@code tile} places clockwise from its gate, turned {@code turn}. */
        public int glyph(int ring, int turn, int tile) {
            return rings[ring][Math.floorMod(turn - tile, TILES)];
        }

        /** Whether the rings turned {@code turns} hold the key under the gate. */
        public boolean solved(int[] turns) {
            for (int i = 0; i < RINGS; i++) if (glyph(i, turns[i], 0) != key[i]) return false;
            return true;
        }

        /** The pulls per lever, outer first, that solve the rings from {@code turns} (the page's plan). */
        public int[] plan(int[] turns) {
            int[] need = new int[RINGS];
            for (int i = 0; i < RINGS; i++) need[i] = Math.floorMod(indexOf(rings[i], key[i]) - turns[i], TILES);
            int[] c = {need[0], 0, 0};
            c[1] = Math.floorMod(need[1] - (drag[0] ? c[0] : 0), TILES);
            c[2] = Math.floorMod(need[2] - (drag[1] ? c[1] : 0), TILES);
            return c;
        }

        /** The turns after one pull of ring {@code ring}'s lever from {@code turns}. */
        public int[] pull(int[] turns, int ring) {
            int[] t = turns.clone();
            t[ring] = (t[ring] + 1) % TILES;
            if (ring < RINGS - 1 && drag[ring]) t[ring + 1] = (t[ring + 1] + 1) % TILES;
            return t;
        }
    }

    private static int indexOf(int[] a, int v) {
        for (int i = 0; i < a.length; i++) if (a[i] == v) return i;
        return -1;
    }

    /** The roll of seed {@code seed}: six of the sixteen glyphs, then the page's rings, drags and start. */
    public static Roll roll(long seed) {
        Random r = new Random(seed ^ SALT);
        List<Integer> all = new ArrayList<>();
        for (int g = 0; g < MarkedTileBlock.GLYPHS; g++) all.add(g);
        Collections.shuffle(all, r);
        int[] key = new int[RINGS], start = new int[RINGS];
        int[][] rings = new int[RINGS][TILES];
        boolean[] drag = new boolean[RINGS - 1];
        for (int t = 0; t < TRIES; t++) {
            for (int i = 0; i < RINGS; i++) {
                int k = r.nextInt(GLYPHS);
                int[] others = new int[GLYPHS - 1];
                for (int v = 0, n = 0; v < GLYPHS; v++) if (v != k) others[n++] = v;
                for (int j = 0; j < TILES; j++) rings[i][j] = others[r.nextInt(GLYPHS - 1)];
                rings[i][r.nextInt(TILES)] = k;
                key[i] = k;
            }
            for (int i = 0; i < RINGS - 1; i++) drag[i] = r.nextDouble() < DRAG;
            for (int i = 0; i < RINGS; i++) start[i] = r.nextInt(TILES);
            Roll roll = new Roll(key, rings, drag, start);
            if (!roll.solved(start)) break;
        }
        // every try solved (the page keeps the last; next to never): the outer ring one step on, off its key
        Roll first = new Roll(key, rings, drag, start);
        if (first.solved(start)) start[0] = (start[0] + 1) % TILES;
        int[] k = new int[RINGS];
        int[][] g = new int[RINGS][TILES];
        for (int i = 0; i < RINGS; i++) {
            k[i] = all.get(key[i]);
            for (int j = 0; j < TILES; j++) g[i][j] = all.get(rings[i][j]);
        }
        return new Roll(k, g, drag, start);
    }

    // ---- the progress: the rings' turns (3 bits each) and a mark that they were kept (bit 9) -----------------------

    private static final long KEPT = 1L << 9;

    static int[] turns(long progress, Roll roll) {
        if ((progress & KEPT) == 0) return roll.start().clone();
        return new int[]{(int) (progress & 7), (int) (progress >>> 3 & 7), (int) (progress >>> 6 & 7)};
    }

    static long progress(int[] turns) {
        return KEPT | turns[0] | (long) turns[1] << 3 | (long) turns[2] << 6;
    }

    /** The copy's rings' turns in roll {@code seed}, outer first (the GameTests). */
    public static int[] turnsOf(ServerLevel level, int copyId, long seed) {
        return turns(TileProgress.get(level, DATA).of(copyId, seed), roll(seed));
    }

    // ---- a pull ----------------------------------------------------------------------------------------------------

    @Override
    public void acted(PuzzleAct act) {
        ServerLevel level = act.level();
        DungeonCopy copy = act.copy();
        List<BlockPos> spots = copy.parts().puzzleSpots();
        if (copy.arena() || spots.size() != SPOTS) return;
        int ring = spots.indexOf(act.spot()) - RINGS * TILES;
        if (ring < 0 || ring >= RINGS || !roomLoaded(level, spots)) return; // a step on a tile, a hand on the keystone
        BlockState state = level.getBlockState(act.spot());
        if (!(state.getBlock() instanceof PuzzleLeverBlock) || state.getValue(PuzzleLeverBlock.WAYS) != Ways.PULL) return;
        if (act.solved()) {
            act.player().displayClientMessage(Component.translatable(HELD), true);
            return;
        }
        Roll roll = roll(act.seed());
        TileProgress data = TileProgress.get(level, DATA);
        int[] turns = turns(data.of(copy.id(), act.seed()), roll);
        if (roll.solved(turns) || PuzzleLeverBlock.throwOnce(level, act.spot()) == null) return;
        turns = roll.pull(turns, ring);
        data.put(copy.id(), act.seed(), progress(turns));
        BlockPos gate = spots.get(ring * TILES);
        level.playSound(null, gate, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.7F, 0.6F + 0.15F * ring);
        if (roll.solved(turns)) {
            CopySeals.puzzleSolved(level, copy.id());
            level.playSound(null, gate, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.2F, 1.2F);
            level.playSound(null, gate, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.0F, 1.2F);
        }
        show(level, copy);
    }

    /** Whether every ring tile and every lever is loaded (the keystone may be away). */
    private static boolean roomLoaded(ServerLevel level, List<BlockPos> spots) {
        for (int i = 0; i < RINGS * TILES + RINGS; i++) if (!level.isLoaded(spots.get(i))) return false;
        return true;
    }

    @Override
    public void look(ServerLevel level, DungeonCopy copy, BlockPos spot) {
        show(level, copy);
    }

    // ---- the return and the catch-up -------------------------------------------------------------------------------

    @Override
    public void reset(ServerLevel level, DungeonCopy copy, long seed) {
        List<BlockPos> spots = copy.parts().puzzleSpots();
        if (copy.arena() || spots.size() != SPOTS) return; // the pieces stand still in an arena copy (D286)
        TileProgress.get(level, DATA).put(copy.id(), seed, 0L);
        for (int i = 0; i < RINGS; i++) PuzzleLeverBlock.setNotch(level, spots.get(RINGS * TILES + i), Notch.LEFT, seed);
        show(level, copy);
    }

    /** A lever loaded after the roll: back at rest for it, then the room shown. */
    @Override
    public void catchUp(ServerLevel level, DungeonCopy copy, BlockPos spot, long seed) {
        List<BlockPos> spots = copy.parts().puzzleSpots();
        if (copy.arena() || spots.size() != SPOTS) return;
        int i = spots.indexOf(spot) - RINGS * TILES;
        if (i >= 0 && i < RINGS) PuzzleLeverBlock.setNotch(level, spot, Notch.LEFT, seed);
        show(level, copy);
    }

    @Override
    public void forget(ServerLevel level, int copyId) {
        TileProgress.get(level, DATA).forget(copyId);
    }

    @Override
    public boolean keeps(ServerLevel level, int copyId) {
        return TileProgress.get(level, DATA).has(copyId);
    }

    // ---- what the copy shows ---------------------------------------------------------------------------------------

    /**
     * Sets every loaded tile and lever of the copy for the seal's roll and the kept turns: each ring tile its glyph, the
     * gate tiles pale and the rest dim; the keystone the key, teal; the levers' pips lit; all gold once solved.
     * Idempotent; nothing is loaded.
     */
    void show(ServerLevel level, DungeonCopy copy) {
        List<BlockPos> spots = copy.parts().puzzleSpots();
        CopySeal seal = CopyIndex.get(level).seal(copy.id());
        if (copy.arena() || seal == null || spots.size() != SPOTS) return;
        boolean solved = seal.puzzleSolved();
        Roll roll = roll(seal.seed());
        int[] turns = turns(TileProgress.get(level, DATA).of(copy.id(), seal.seed()), roll);
        for (int i = 0; i < RINGS; i++) {
            for (int j = 0; j < TILES; j++) {
                BlockPos tile = spots.get(i * TILES + j);
                MarkedTileBlock.setGlyph(level, tile, roll.glyph(i, turns[i], j));
                MarkedTileBlock.setLight(level, tile, solved ? Light.SOLVED : j == 0 ? Light.HALF : Light.DIM);
            }
            PuzzleLeverBlock.setLight(level, spots.get(RINGS * TILES + i), solved ? PuzzleLeverBlock.Light.SOLVED : PuzzleLeverBlock.Light.LIT);
            BlockPos key = spots.get(RINGS * TILES + RINGS + i);
            MarkedTileBlock.setGlyph(level, key, roll.key()[i]);
            MarkedTileBlock.setLight(level, key, solved ? Light.SOLVED : Light.LIT);
        }
    }
}
