package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The test world keeps its saved data between runs, so the copy index could still hold copies an earlier run left (a
 * run stopped mid-test). Before the first test, the test server's copy indexes are emptied and its puzzle test rooms
 * ({@link PuzzleTestRooms}) forgotten. Only the test server is touched; a game's own server keeps its copies and rooms.
 */
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public final class TestCopies {
    private TestCopies() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!(event.getServer() instanceof GameTestServer server)) return;
        for (ServerLevel level : server.getAllLevels()) {
            CopyIndex.get(level).clearAll();
            PuzzleTestRooms.Saved.get(level).forgetAll(); // their copies are gone too; the test areas are rebuilt per test
        }
    }
}
