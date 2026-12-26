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

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The founders' stars (relPE on the First Reliquary's page; D558, D559), a rule of Marked Tiles only: a constellation
 * glows on the antechamber's ceiling; the floor lanterns under its stars must be lit, and only those.
 *
 * <p><b>The room</b> is the copy's puzzle spots in this order (what the structures set): the ceiling tiles, then the
 * floor tiles, as many of each (from {@link #MIN_PAIRS} to {@link #MAX_PAIRS}), every floor tile directly under one
 * ceiling tile (the same column). A copy laid otherwise shows nothing and answers nothing. The room is read only when
 * every spot is loaded; nothing is loaded for this.
 *
 * <p><b>The roll</b> ({@link #stars}) picks four to six of the ceiling tiles as stars from the seal's seed. A star glows
 * pale; the other ceiling tiles are dim. The answer is the floor tile under each star (D558: looking up turns the
 * painting left for right by itself). Ceiling tiles show the star glyph and floor tiles the lantern glyph.
 *
 * <p><b>A step</b> on a floor tile lights it (teal) or puts it out. The lit tiles being exactly those under the stars
 * solves the puzzle ({@link CopySeals#puzzleSolved}): the stars and the lit tiles gold until the boss returns, and later
 * steps change nothing. There is no wrong step. The start (every lantern out) is never the answer.
 *
 * <p><b>The return</b> ({@link #reset}) rolls anew, puts every lantern out and shows the room if it is all loaded; else it
 * is shown when its chunks load ({@link TileCatchUp}, D560). The lit lanterns are kept per copy in saved data. In an
 * arena copy the tiles stand still (D286).
 */
public final class FoundersStars implements PuzzleRule {
    public static final String ID = "founders_stars";
    public static final FoundersStars RULE = new FoundersStars();
    /** The fewest and most ceiling-and-floor pairs a room may have (the page's is 25). */
    public static final int MIN_PAIRS = 9, MAX_PAIRS = 64;
    /** The fewest and most stars a roll picks (the page: four to six). */
    public static final int MIN_STARS = 4, MAX_STARS = 6;
    /** The glyphs the ceiling's stars and the floor's lanterns show. */
    public static final int STAR_GLYPH = 6, LANTERN_GLYPH = 13;
    public static final String DATA = BspDungeonsBossesLoot.MODID + "_founders_stars";
    private static final long SALT = 0x466F_756E_6453_7461L;

    private FoundersStars() {
    }

    public static void register() {
        PuzzleRules.register(ID, RULE);
        TileCatchUp.register(ID, RULE::show);
    }

    /** The stars of roll {@code seed} in a room of {@code pairs}: a bit per ceiling tile, in the spots' order. */
    public static long stars(long seed, int pairs) {
        Random r = new Random(seed ^ SALT);
        int k = MIN_STARS + r.nextInt(MAX_STARS - MIN_STARS + 1);
        List<Integer> all = new ArrayList<>();
        for (int i = 0; i < pairs; i++) all.add(i);
        Collections.shuffle(all, r);
        long mask = 0;
        for (int i = 0; i < k; i++) mask |= 1L << all.get(i);
        return mask;
    }

    /**
     * The room as the rule reads it: the ceiling tiles in the spots' order, and for each the floor tile under it. Null
     * when the spots are not laid as the rule needs (even, within the bounds, each floor tile under exactly one ceiling
     * tile above it). Only positions are read: nothing is loaded.
     */
    public record Room(List<BlockPos> ceiling, List<BlockPos> under) {
        @Nullable
        public static Room of(List<BlockPos> spots) {
            int n = spots.size() / 2;
            if (spots.size() % 2 != 0 || n < MIN_PAIRS || n > MAX_PAIRS) return null;
            Map<Long, BlockPos> floorByColumn = new HashMap<>();
            for (BlockPos f : spots.subList(n, 2 * n)) if (floorByColumn.put(column(f), f) != null) return null;
            List<BlockPos> ceiling = spots.subList(0, n), under = new ArrayList<>();
            for (BlockPos c : ceiling) {
                BlockPos f = floorByColumn.remove(column(c));
                if (f == null || f.getY() >= c.getY()) return null;
                under.add(f);
            }
            return new Room(List.copyOf(ceiling), List.copyOf(under));
        }

        private static long column(BlockPos p) {
            return ((long) p.getX() << 32) ^ (p.getZ() & 0xFFFFFFFFL);
        }

        boolean loaded(ServerLevel level) {
            for (BlockPos p : ceiling) if (!level.isLoaded(p)) return false;
            for (BlockPos p : under) if (!level.isLoaded(p)) return false;
            return true;
        }
    }

    /** The copy's lit lanterns in roll {@code seed}, a bit per pair (the GameTests). */
    public static long litOf(ServerLevel level, int copyId, long seed) {
        return TileProgress.get(level, DATA).of(copyId, seed);
    }

    // ---- a step ----------------------------------------------------------------------------------------------------

    @Override
    public void acted(PuzzleAct act) {
        ServerLevel level = act.level();
        DungeonCopy copy = act.copy();
        Room room = copy.arena() ? null : Room.of(copy.parts().puzzleSpots());
        if (room == null || !room.loaded(level)) return;
        int k = room.under().indexOf(act.spot());
        if (k < 0) return; // a ceiling tile answers nothing
        show(level, copy);
        if (act.solved()) return;
        TileProgress data = TileProgress.get(level, DATA);
        long lit = data.of(copy.id(), act.seed()) ^ (1L << k);
        data.put(copy.id(), act.seed(), lit);
        BlockPos tile = act.spot();
        if (lit == stars(act.seed(), room.ceiling().size())) {
            CopySeals.puzzleSolved(level, copy.id());
            level.playSound(null, tile, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.2F, 1.2F);
            level.playSound(null, tile, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.0F, 1.2F);
        } else {
            level.playSound(null, tile, SoundEvents.AMETHYST_BLOCK_STEP, SoundSource.BLOCKS, 0.8F, (lit >> k & 1) != 0 ? 1.4F : 0.8F);
        }
        show(level, copy);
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
     * With the whole room loaded: the stars pale and the other ceiling tiles dim, the lit lanterns teal and the rest dim;
     * the stars and the lit lanterns gold once solved. Idempotent; nothing is loaded.
     */
    void show(ServerLevel level, DungeonCopy copy) {
        CopySeal seal = CopyIndex.get(level).seal(copy.id());
        Room room = copy.arena() || seal == null ? null : Room.of(copy.parts().puzzleSpots());
        if (room == null || !room.loaded(level)) return;
        boolean solved = seal.puzzleSolved();
        long stars = stars(seal.seed(), room.ceiling().size());
        long lit = TileProgress.get(level, DATA).of(copy.id(), seal.seed());
        for (int i = 0; i < room.ceiling().size(); i++) {
            BlockPos c = room.ceiling().get(i), f = room.under().get(i);
            MarkedTileBlock.setGlyph(level, c, STAR_GLYPH);
            MarkedTileBlock.setLight(level, c, (stars >> i & 1) == 0 ? Light.DIM : solved ? Light.SOLVED : Light.HALF);
            MarkedTileBlock.setGlyph(level, f, LANTERN_GLYPH);
            MarkedTileBlock.setLight(level, f, (lit >> i & 1) == 0 ? Light.DIM : solved ? Light.SOLVED : Light.LIT);
        }
    }
}
