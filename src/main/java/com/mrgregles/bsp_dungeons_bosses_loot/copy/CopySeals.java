package com.mrgregles.bsp_dungeons_bosses_loot.copy;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRule;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapReturns;
import net.minecraft.server.level.ServerLevel;

/**
 * The three things that move a copy's seal, and the one entry point for each (New Blocks brief, rule 6). The bosses line
 * (DBL-3 onward) calls {@link #bossSlain} when a copy's boss dies and {@link #bossReturned} when it comes back at its
 * altar; a puzzle's rule calls {@link #puzzleSolved}. <b>Until the bosses exist</b>, only the GameTests and the dev-run
 * command {@code /dbl_dev seal} (gametest/DevCommands, registered in dev runs only) call the first two.
 *
 * <p>Each reads and writes the copy index in memory only; nothing here loads a chunk. The vault doors and the Boss Altar
 * (DBL-2d4, DBL-2d5) read the seal from the index when they tick near a player, so they follow within half a second
 * wherever a player is near, and catch up when one comes.
 */
public final class CopySeals {
    private CopySeals() {
    }

    /**
     * The copy's boss is slain: its vault doors and Legendary chest open for everyone until it returns (D34, D206). No
     * return time is known, so the Boss Altar lights none of its glyphs and a hand on it says only that the keeper sleeps.
     */
    public static boolean bossSlain(ServerLevel level, int copyId) {
        return CopyIndex.get(level).bossSlain(copyId, level.getGameTime(), CopySeal.NO_TIME);
    }

    /**
     * The copy's boss is slain and will return in {@code returnTicks} of game time (the bosses line sets how long): as
     * {@link #bossSlain(ServerLevel, int)}, and the Boss Altar lights its glyphs one by one toward the return and tells a
     * hand roughly how long (D209). The return itself is still the bosses line's call to {@link #bossReturned}.
     */
    public static boolean bossSlain(ServerLevel level, int copyId, long returnTicks) {
        long now = level.getGameTime();
        return CopyIndex.get(level).bossSlain(copyId, now, now + Math.max(0L, returnTicks));
    }

    /** The copy's puzzle is solved: its vault doors and Legendary chest open while the boss lives, until it returns (D46). */
    public static boolean puzzleSolved(ServerLevel level, int copyId) {
        return CopyIndex.get(level).puzzleSolved(copyId);
    }

    /**
     * The copy's boss returns: the seal closes, the puzzle's answer rolls anew (D47) and the puzzle's rule puts its
     * blocks back; the Memory Stone marks are forgotten ({@link CopyIndex#bossReturned}); the copy's missing traps come
     * back where their land is loaded, and the rest when it loads ({@link TrapReturns}, D116).
     */
    public static void bossReturned(ServerLevel level, int copyId) {
        CopyIndex index = CopyIndex.get(level);
        index.bossReturned(copyId);
        try {
            TrapReturns.restoreLoaded(level, copyId);
        } catch (RuntimeException e) {
            // a failure here must not stop the boss's return: the spots still wait, and their chunks' loads try again
            BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: the traps of copy {} could not be put back", copyId, e);
        }
        DungeonCopy copy = index.byId(copyId);
        CopySeal seal = index.seal(copyId);
        if (copy == null || seal == null || copy.parts().puzzle().isEmpty()) return;
        PuzzleRule rule = PuzzleRules.rule(copy.parts().puzzle());
        if (rule == null) return;
        try {
            rule.reset(level, copy, seal.seed());
        } catch (RuntimeException e) {
            // a faulty rule must not stop the boss's return: the seal has closed whatever the rule did
            BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: the puzzle rule {} failed to reset copy {}", copy.parts().puzzle(), copyId, e);
        }
    }
}
