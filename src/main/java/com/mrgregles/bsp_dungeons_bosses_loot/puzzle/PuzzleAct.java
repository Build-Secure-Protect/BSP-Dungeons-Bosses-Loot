package com.mrgregles.bsp_dungeons_bosses_loot.puzzle;

import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;

/**
 * What a puzzle's block reports: {@code player} acted at {@code spot}, one of {@code copy}'s puzzle spots, while the
 * copy's seal had {@code seed} and {@code solved} (the puzzle already solved since the boss last returned).
 */
public record PuzzleAct(ServerLevel level, DungeonCopy copy, Player player, BlockPos spot, long seed, boolean solved) {
    public PuzzleAct {
        spot = spot.immutable();
    }

    /** The answer is right: the copy's seal opens while the boss lives, until it returns (D46). */
    public void solve() {
        CopySeals.puzzleSolved(level, copy.id());
    }
}
