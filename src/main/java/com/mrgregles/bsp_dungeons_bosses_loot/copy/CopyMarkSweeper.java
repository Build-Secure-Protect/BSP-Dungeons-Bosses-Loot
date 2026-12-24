package com.mrgregles.bsp_dungeons_bosses_loot.copy;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Once a second per level, forgets the Memory Stone marks that no longer hold ({@link CopyIndex#sweepMarks}): a player
 * seen outside the copy's bounds or in another level, or a mark 30 minutes old. Only a level whose index holds marks
 * does any work, and the work reads the server's player list and nothing else: no block, no chunk.
 */
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public final class CopyMarkSweeper {
    /** How often the marks are swept, in ticks. */
    public static final int SWEEP_TICKS = 20;

    private CopyMarkSweeper() {
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        if (now % SWEEP_TICKS != 0) return;
        CopyIndex index = CopyIndex.get(level);
        if (!index.hasMarks()) return;
        index.sweepMarks(level, now, uuid -> level.getServer().getPlayerList().getPlayer(uuid));
    }
}
