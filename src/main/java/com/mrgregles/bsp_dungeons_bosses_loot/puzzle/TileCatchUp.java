package com.mrgregles.bsp_dungeons_bosses_loot.puzzle;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.BiConsumer;

/**
 * The catch-up of the puzzles whose pieces are Marked Tiles only (D560): a tile has no block entity to ask its rule on
 * its first tick, as the other pieces do, so a tile that was not loaded when its copy's seal rolled (the copy's first
 * roll, or the boss's return) is set when its chunk loads. Each loaded chunk is noted as it loads and, at the end of that
 * server tick, every copy of such a puzzle whose bounds reach into it is shown by its rule from the rule's saved state
 * (a rule leaves an arena copy's tiles as they stand, D286). A rule's show only sets loaded tiles and never loads a
 * chunk. Showing is idempotent, so a chunk that loads again changes nothing.
 */
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public final class TileCatchUp {
    private record Loaded(ResourceKey<Level> dimension, long chunk) {
    }

    /** The tile-only rules by puzzle id: each shows a copy's loaded tiles. */
    private static final Map<String, BiConsumer<ServerLevel, DungeonCopy>> SHOWS = new ConcurrentHashMap<>();
    private static final ConcurrentLinkedQueue<Loaded> LOADED = new ConcurrentLinkedQueue<>();

    private TileCatchUp() {
    }

    /** Registers the show of the tile-only puzzle {@code id}. */
    static void register(String id, BiConsumer<ServerLevel, DungeonCopy> show) {
        SHOWS.put(id, show);
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && event.getChunk() instanceof LevelChunk chunk) {
            LOADED.add(new Loaded(level.dimension(), chunk.getPos().toLong()));
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !LOADED.isEmpty()) drain(event.getServer());
    }

    /** Shows every tile-only copy reaching into a chunk loaded since the last drain (public for the GameTests). */
    public static void drain(MinecraftServer server) {
        Map<ResourceKey<Level>, Set<Long>> chunks = new HashMap<>();
        for (Loaded l; (l = LOADED.poll()) != null; ) chunks.computeIfAbsent(l.dimension(), k -> new HashSet<>()).add(l.chunk());
        for (Map.Entry<ResourceKey<Level>, Set<Long>> e : chunks.entrySet()) {
            ServerLevel level = server.getLevel(e.getKey());
            if (level != null) showIn(level, e.getValue());
        }
    }

    /** Shows every tile-only copy of {@code level} whose bounds reach into one of {@code chunks}. */
    static void showIn(ServerLevel level, Set<Long> chunks) {
        for (DungeonCopy copy : CopyIndex.get(level).all()) {
            BiConsumer<ServerLevel, DungeonCopy> show = SHOWS.get(copy.parts().puzzle());
            if (show == null || !reaches(copy, chunks)) continue; // each show leaves an arena copy alone itself
            try {
                show.accept(level, copy);
            } catch (RuntimeException ex) {
                BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: the puzzle rule {} failed to catch up copy {}", copy.parts().puzzle(), copy.id(), ex);
            }
        }
    }

    private static boolean reaches(DungeonCopy copy, Set<Long> chunks) {
        int x0 = copy.box().minX() >> 4, x1 = copy.box().maxX() >> 4, z0 = copy.box().minZ() >> 4, z1 = copy.box().maxZ() >> 4;
        for (long c : chunks) {
            int x = ChunkPos.getX(c), z = ChunkPos.getZ(c);
            if (x >= x0 && x <= x1 && z >= z0 && z <= z1) return true;
        }
        return false;
    }
}
