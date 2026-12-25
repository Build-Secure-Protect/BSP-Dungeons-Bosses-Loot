package com.mrgregles.bsp_dungeons_bosses_loot.puzzle;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The puzzle rules by puzzle id, and the one way a puzzle's block reaches its copy's rule (New Blocks brief: "a tile or
 * piece reports to its copy's puzzle"). A report counts only at a spot the copy registered for its puzzle (rule 3: one
 * placed anywhere else is decoration). Memory only: no block or chunk is read.
 */
public final class PuzzleRules {
    private static final Map<String, PuzzleRule> RULES = new ConcurrentHashMap<>();

    /** What became of a report. */
    public enum Heard {
        /** The rule was told. */
        HEARD,
        /** The spot is no copy's puzzle spot (outside every copy, or a block the copy did not register). */
        NOT_A_SPOT,
        /** The copy's puzzle has no rule registered. */
        NO_RULE,
        /** A spectator or a dead player: never counts. */
        NOT_A_PLAYER,
        /** The rule threw: logged, and the copy's seal left as it was. */
        FAILED
    }

    private PuzzleRules() {
    }

    /** Registers the rule for puzzle {@code id}, replacing any rule there was. */
    public static void register(String id, PuzzleRule rule) {
        if (id == null || id.isEmpty()) throw new IllegalArgumentException("a puzzle rule needs an id");
        RULES.put(id, rule);
    }

    /** Forgets the rule for puzzle {@code id} (the GameTests' own rules). */
    public static void unregister(String id) {
        RULES.remove(id);
    }

    /** A copy was removed (D349): every rule drops what it keeps for it. A rule that throws is logged and the others still run. */
    public static void forget(ServerLevel level, int copyId) {
        for (Map.Entry<String, PuzzleRule> e : RULES.entrySet()) {
            try {
                e.getValue().forget(level, copyId);
            } catch (RuntimeException ex) {
                BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: the puzzle rule {} failed to forget copy {}", e.getKey(), copyId, ex);
            }
        }
    }

    /** Whether any rule keeps anything for the copy {@code copyId} (the GameTests). */
    public static boolean anyKeeps(ServerLevel level, int copyId) {
        for (PuzzleRule r : RULES.values()) if (r.keeps(level, copyId)) return true;
        return false;
    }

    @Nullable
    public static PuzzleRule rule(String id) {
        return RULES.get(id);
    }

    /**
     * A puzzle's block reports that {@code player} acted at {@code spot}. The block decides who may act (a Marked Tile
     * counts only survival and adventure players, D218); this refuses only spectators and the dead.
     */
    public static Heard report(ServerLevel level, Player player, BlockPos spot) {
        if (player.isSpectator() || !player.isAlive()) return Heard.NOT_A_PLAYER;
        CopyIndex index = CopyIndex.get(level);
        DungeonCopy copy = index.protectedCopy(spot);
        if (copy == null || !copy.parts().isPuzzleSpot(spot)) return Heard.NOT_A_SPOT;
        PuzzleRule rule = RULES.get(copy.parts().puzzle());
        CopySeal seal = index.seal(copy.id());
        if (rule == null || seal == null) return Heard.NO_RULE;
        try {
            rule.acted(new PuzzleAct(level, copy, player, spot, seal.seed(), seal.puzzleSolved()));
        } catch (RuntimeException e) {
            BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: the puzzle rule {} failed at {} in copy {}", copy.parts().puzzle(), spot, copy.id(), e);
            return Heard.FAILED;
        }
        return Heard.HEARD;
    }

    /**
     * The working copy and rule of {@code spot}: a puzzle spot of a copy that is no arena copy (the pieces stand still
     * there, D286), whose puzzle has a rule; else null.
     */
    @Nullable
    private static DungeonCopy working(ServerLevel level, BlockPos spot) {
        DungeonCopy copy = CopyIndex.get(level).protectedCopy(spot);
        if (copy == null || copy.arena() || !copy.parts().isPuzzleSpot(spot) || RULES.get(copy.parts().puzzle()) == null) return null;
        return copy;
    }

    /** The piece at {@code spot} asks its copy's rule to look again ({@link PuzzleRule#look}); nothing outside a working puzzle. */
    public static void look(ServerLevel level, BlockPos spot) {
        DungeonCopy copy = working(level, spot);
        if (copy == null) return;
        try {
            RULES.get(copy.parts().puzzle()).look(level, copy, spot.immutable());
        } catch (RuntimeException e) {
            BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: the puzzle rule {} failed to look at {} in copy {}", copy.parts().puzzle(), spot, copy.id(), e);
        }
    }

    /**
     * The piece at {@code spot} was loaded after its copy's seal rolled {@code seed} ({@link PuzzleRule#catchUp}); nothing
     * outside a working puzzle. Returns whether the rule was asked.
     */
    public static boolean catchUp(ServerLevel level, BlockPos spot, long seed) {
        DungeonCopy copy = working(level, spot);
        if (copy == null) return false;
        try {
            RULES.get(copy.parts().puzzle()).catchUp(level, copy, spot.immutable(), seed);
        } catch (RuntimeException e) {
            BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: the puzzle rule {} failed to catch up {} in copy {}", copy.parts().puzzle(), spot, copy.id(), e);
        }
        return true;
    }
}
