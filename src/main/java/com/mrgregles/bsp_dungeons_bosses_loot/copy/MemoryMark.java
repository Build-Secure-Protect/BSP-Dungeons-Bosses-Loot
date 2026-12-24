package com.mrgregles.bsp_dungeons_bosses_loot.copy;

import net.minecraft.core.BlockPos;

/**
 * A player's mark from a Memory Stone in one dungeon copy (Trap Blocks brief, section 1): which stone, where a Recall
 * Rune sends them for it, and the game time the stone last saw them. The copy index keeps one per player per copy, the
 * newest, in the copy's saved data (never in player data).
 *
 * @param stone   the Memory Stone that marked them
 * @param arrival the block in front of the stone a player is sent to stand in
 * @param time    the level's game time of the mark, refreshed while the player stays by the stone
 */
public record MemoryMark(BlockPos stone, BlockPos arrival, long time) {
    public MemoryMark {
        stone = stone.immutable();
        arrival = arrival.immutable();
    }
}
