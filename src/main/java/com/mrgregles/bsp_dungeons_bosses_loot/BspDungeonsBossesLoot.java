package com.mrgregles.bsp_dungeons_bosses_loot;

import com.mojang.logging.LogUtils;
import com.mrgregles.bsp_dungeons_bosses_loot.compat.BspInventorySync;
import com.mrgregles.bsp_dungeons_bosses_loot.compat.ChiselsAndBits;
import com.mrgregles.bsp_dungeons_bosses_loot.compat.Create;
import com.mrgregles.bsp_dungeons_bosses_loot.gametest.TestBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlocks;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/**
 * Entry point for BSP-Dungeons-Bosses-Loot: dungeons, bosses and loot for the Build Secure Protect modpack. Features
 * live in their own packages and are wired up here. Other BSP mods are reached only through one adapter class each in
 * {@code compat/}, and other mods reach this one only through {@code api/}.
 */
@Mod(BspDungeonsBossesLoot.MODID)
public class BspDungeonsBossesLoot {
    /** Mod id. Must match {@code mod_id} in gradle.properties and {@code modId} in mods.toml. */
    public static final String MODID = "bsp_dungeons_bosses_loot";
    public static final Logger LOGGER = LogUtils.getLogger();

    public BspDungeonsBossesLoot(FMLJavaModLoadingContext context) {
        IEventBus modBus = context.getModEventBus();
        TrapBlocks.register(modBus);
        com.mrgregles.bsp_dungeons_bosses_loot.block.DungeonBlocks.register(modBus);
        // the dungeon structure type and its copy piece (structure/, DBL-3c)
        com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonStructures.register(modBus);
        // the dungeons with new land: the switch per dungeon (common config) and the salt check at each start (DBL-4a)
        com.mrgregles.bsp_dungeons_bosses_loot.structure.NaturalGeneration.register(context);
        // the puzzles' rules (puzzle/PuzzleRules): the light of the shard (DBL-2d7a), the pouring channels (DBL-2d7b),
        // the counterweights (DBL-2d7c), the libation basins (DBL-2d7d), the rail yard (DBL-2f5), the fitting stones (DBL-2f6)
        com.mrgregles.bsp_dungeons_bosses_loot.puzzle.LightOfTheShard.register();
        com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PouringChannels.register();
        com.mrgregles.bsp_dungeons_bosses_loot.puzzle.Counterweights.register();
        com.mrgregles.bsp_dungeons_bosses_loot.puzzle.LibationBasins.register();
        com.mrgregles.bsp_dungeons_bosses_loot.puzzle.RailYard.register();
        com.mrgregles.bsp_dungeons_bosses_loot.puzzle.FittingStones.register();
        com.mrgregles.bsp_dungeons_bosses_loot.puzzle.GlyphMurals.register();
        com.mrgregles.bsp_dungeons_bosses_loot.puzzle.FoundersStars.register();
        com.mrgregles.bsp_dungeons_bosses_loot.puzzle.BellPeal.register();
        com.mrgregles.bsp_dungeons_bosses_loot.puzzle.TurningRings.register();
        com.mrgregles.bsp_dungeons_bosses_loot.puzzle.ShadowClock.register();
        TestBlocks.register(modBus);
        com.mrgregles.bsp_dungeons_bosses_loot.network.DungeonsNetwork.register();
        BspInventorySync.init();
        // Create's and Chisels & Bits' checks (compat/), once every mod is constructed
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            Create.init();
            ChiselsAndBits.init();
        }));
        LOGGER.info("BSP-Dungeons-Bosses-Loot loaded (api version {})", com.mrgregles.bsp_dungeons_bosses_loot.api.BspDungeons.VERSION);
    }
}
