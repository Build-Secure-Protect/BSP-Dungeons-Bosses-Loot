package com.mrgregles.bsp_dungeons_bosses_loot.puzzle;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock.Light;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * The glyph murals (relPA on the First Reliquary's page; D555 to D557), a rule of Marked Tiles only: four murals hidden
 * in the dungeon each show a glyph and their numeral I to IV; the antechamber's nine floor tiles must be stepped on in
 * the murals' order.
 *
 * <p><b>The room</b> is the copy's puzzle spots in this order (what the structures set): the four murals, I to IV, each
 * five wall tiles (its glyph tile, then its four tally tiles); then the nine floor tiles. A copy with any other number of
 * spots shows nothing and answers nothing. The murals may stand far from the floor (the chapels): each tile is set when
 * it is loaded, and a step counts only while all nine floor tiles are loaded. Nothing is loaded for this.
 *
 * <p><b>The roll</b> ({@link #roll}) picks six of the tile's sixteen glyphs from the seal's seed (D556): the first four are
 * the order, one on each mural's glyph tile; the floor carries the four, the other two, and the first three again,
 * shuffled (the page's roll), so every order has its tiles. A mural's glyph tile glows teal and its first I to IV tally
 * tiles pale (D555); all of them gold once solved.
 *
 * <p><b>A step</b> on a floor tile whose glyph is the next in the order lights the tile teal; the fourth solves the
 * puzzle ({@link CopySeals#puzzleSolved}): every floor tile and mural gold until the boss returns, and later steps change
 * nothing. A step on any other glyph is wrong (D557): every floor tile red for a second (D247), then dim, and the order
 * starts again; the wrong step is never the first step. A tile stepped twice in a row (off onto the floor between, then
 * back) is a step like any other.
 *
 * <p><b>The return</b> ({@link #reset}) rolls anew and shows the loaded tiles; the rest are shown as their chunks load
 * ({@link TileCatchUp}, D560). The progress (the steps taken and which tiles) is kept per copy in saved data. In an arena
 * copy the tiles stand still (D286).
 */
public final class GlyphMurals implements PuzzleRule {
    public static final String ID = "glyph_murals";
    public static final GlyphMurals RULE = new GlyphMurals();
    /** The murals, their tiles each, the order's length, the floor's tiles, and every spot. */
    public static final int MURALS = 4, MURAL_TILES = 5, FLOOR = 9, SPOTS = MURALS * MURAL_TILES + FLOOR;
    public static final String DATA = BspDungeonsBossesLoot.MODID + "_glyph_murals";
    private static final long SALT = 0x6C79_7068_5061_4D75L;

    private GlyphMurals() {
    }

    public static void register() {
        PuzzleRules.register(ID, RULE);
        TileCatchUp.register(ID, RULE::show);
    }

    /** A roll: the order (four glyphs) and the floor's nine glyphs, in the spots' order. */
    public record Roll(int[] order, int[] floor) {
    }

    /** The roll of seed {@code seed}: six of the sixteen glyphs, the first four the order; the floor as the page rolls it. */
    public static Roll roll(long seed) {
        Random r = new Random(seed ^ SALT);
        List<Integer> all = new ArrayList<>();
        for (int g = 0; g < MarkedTileBlock.GLYPHS; g++) all.add(g);
        Collections.shuffle(all, r);
        int[] order = new int[MURALS];
        for (int i = 0; i < MURALS; i++) order[i] = all.get(i);
        List<Integer> floor = new ArrayList<>(List.of(all.get(0), all.get(1), all.get(2), all.get(3), all.get(4), all.get(5), all.get(0), all.get(1), all.get(2)));
        Collections.shuffle(floor, r);
        int[] f = new int[FLOOR];
        for (int i = 0; i < FLOOR; i++) f[i] = floor.get(i);
        return new Roll(order, f);
    }

    // ---- the progress: the steps taken (bits 0 to 7) and the tiles stepped (from bit 8) -----------------------------

    static int steps(long progress) {
        return (int) (progress & 0xFF);
    }

    static int stepped(long progress) {
        return (int) (progress >>> 8) & ((1 << FLOOR) - 1);
    }

    static long progress(int steps, int stepped) {
        return steps | ((long) stepped << 8);
    }

    /** The copy's steps taken in roll {@code seed} (the GameTests). */
    public static int stepsTaken(ServerLevel level, int copyId, long seed) {
        return steps(TileProgress.get(level, DATA).of(copyId, seed));
    }

    // ---- a step ----------------------------------------------------------------------------------------------------

    @Override
    public void acted(PuzzleAct act) {
        ServerLevel level = act.level();
        DungeonCopy copy = act.copy();
        List<BlockPos> spots = copy.parts().puzzleSpots();
        if (copy.arena() || spots.size() != SPOTS) return;
        int k = spots.indexOf(act.spot()) - MURALS * MURAL_TILES;
        if (k < 0 || !floorLoaded(level, spots)) return; // a hand on a mural, or the floor not all loaded
        show(level, copy);
        if (act.solved()) return;
        Roll roll = roll(act.seed());
        TileProgress data = TileProgress.get(level, DATA);
        long p = data.of(copy.id(), act.seed());
        int steps = steps(p), stepped = stepped(p);
        if (steps >= MURALS) return;
        BlockPos tile = spots.get(MURALS * MURAL_TILES + k);
        if (roll.floor()[k] == roll.order()[steps]) {
            steps++;
            stepped |= 1 << k;
            data.put(copy.id(), act.seed(), progress(steps, stepped));
            if (steps == MURALS) {
                CopySeals.puzzleSolved(level, copy.id());
                level.playSound(null, tile, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.2F, 1.2F);
                level.playSound(null, tile, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.0F, 1.2F);
            } else {
                level.playSound(null, tile, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.6F, 0.8F + 0.15F * steps);
            }
            show(level, copy);
        } else {
            data.put(copy.id(), act.seed(), 0L);
            for (int i = 0; i < FLOOR; i++) MarkedTileBlock.setLight(level, spots.get(MURALS * MURAL_TILES + i), Light.WRONG);
            level.playSound(null, tile, SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.BLOCKS, 0.8F, 0.6F);
        }
    }

    private static boolean floorLoaded(ServerLevel level, List<BlockPos> spots) {
        for (int i = 0; i < FLOOR; i++) if (!level.isLoaded(spots.get(MURALS * MURAL_TILES + i))) return false;
        return true;
    }

    // ---- the return ------------------------------------------------------------------------------------------------

    @Override
    public void reset(ServerLevel level, DungeonCopy copy, long seed) {
        if (copy.arena()) return; // the tiles stand still in an arena copy (D286)
        TileProgress.get(level, DATA).put(copy.id(), seed, 0L);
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
     * Sets every loaded tile of the copy for the seal's roll and the kept progress: the murals' glyphs and lights, the
     * floor's glyphs, its stepped tiles teal and the rest dim (a tile still red from a wrong step is left to go dim by
     * itself); all gold once solved. Idempotent; nothing is loaded.
     */
    void show(ServerLevel level, DungeonCopy copy) {
        List<BlockPos> spots = copy.parts().puzzleSpots();
        CopySeal seal = CopyIndex.get(level).seal(copy.id());
        if (copy.arena() || seal == null || spots.size() != SPOTS) return;
        boolean solved = seal.puzzleSolved();
        Roll roll = roll(seal.seed());
        long p = TileProgress.get(level, DATA).of(copy.id(), seal.seed());
        int stepped = stepped(p);
        for (int m = 0; m < MURALS; m++) {
            BlockPos glyph = spots.get(m * MURAL_TILES);
            MarkedTileBlock.setGlyph(level, glyph, roll.order()[m]);
            MarkedTileBlock.setLight(level, glyph, solved ? Light.SOLVED : Light.LIT);
            for (int t = 0; t < MURAL_TILES - 1; t++) {
                BlockPos tally = spots.get(m * MURAL_TILES + 1 + t);
                MarkedTileBlock.setLight(level, tally, t > m ? Light.DIM : solved ? Light.SOLVED : Light.HALF);
            }
        }
        for (int i = 0; i < FLOOR; i++) {
            BlockPos tile = spots.get(MURALS * MURAL_TILES + i);
            MarkedTileBlock.setGlyph(level, tile, roll.floor()[i]);
            Light want = solved ? Light.SOLVED : (stepped >> i & 1) != 0 ? Light.LIT : Light.DIM;
            if (want == Light.DIM && level.isLoaded(tile) && isWrong(level.getBlockState(tile))) continue;
            MarkedTileBlock.setLight(level, tile, want);
        }
    }

    private static boolean isWrong(BlockState s) {
        return s.getBlock() instanceof MarkedTileBlock && s.getValue(MarkedTileBlock.LIGHT) == Light.WRONG;
    }
}
