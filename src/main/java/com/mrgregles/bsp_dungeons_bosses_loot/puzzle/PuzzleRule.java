package com.mrgregles.bsp_dungeons_bosses_loot.puzzle;

import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * One kind of puzzle (the glyph murals, the bell peal, the beacon floor, ...): the only place that knows its answer. The
 * puzzle's blocks know nothing of it; a Marked Tile or a puzzle piece only reports "player P acted at spot S" through
 * {@link PuzzleRules#report}, and the rule sets the blocks' states and, when the answer is right, calls
 * {@link PuzzleAct#solve()}. One rule serves every copy that rolled its puzzle; each copy's answer comes from its seal's
 * seed (D47), so a rule keeps no answer of its own.
 *
 * <p>Rules are registered once, at start-up, by the puzzle tasks (DBL-2d7): the light of the shard ({@link LightOfTheShard}).
 */
public interface PuzzleRule {
    /** A player acted at one of the copy's puzzle spots. Called on the server thread, at most once per report. */
    void acted(PuzzleAct act);

    /**
     * The copy's boss returned: the puzzle is unsolved and {@code seed} is its new roll. The rule puts its loaded blocks
     * back (tiles dim, new glyphs); blocks in unloaded chunks are put back when their chunk loads, never by loading it.
     */
    default void reset(ServerLevel level, DungeonCopy copy, long seed) {
    }

    /**
     * The piece at {@code spot} asks the rule to look again (DBL-2d7a): a Turning Plinth's turn has ended, or the shard's
     * plinth looks every half second while a player is near. A rule that shows something the world can change (the
     * shard's light, which a block set in its way stops) looks again here. Only loaded blocks are read.
     */
    default void look(ServerLevel level, DungeonCopy copy, BlockPos spot) {
    }

    /**
     * The piece at {@code spot} was loaded after the copy's seal last rolled ({@code seed}, at the boss's return or when
     * the copy was new) and was not set then: the rule sets it to its start for that roll, as {@link #reset} set the
     * pieces that were loaded (D116's catch-up). Called once per piece per roll, from the piece's first tick.
     */
    default void catchUp(ServerLevel level, DungeonCopy copy, BlockPos spot, long seed) {
    }
}
