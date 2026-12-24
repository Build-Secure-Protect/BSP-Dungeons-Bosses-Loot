package com.mrgregles.bsp_dungeons_bosses_loot.structure;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRule;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Registers the copies the dungeon structure makes (D357). A copy's chunks are written off the server thread, in any
 * order; after each, {@link DungeonStructure#afterPlace} hands the copy's record to this thread-safe queue ({@link #offer}).
 * At the end of the next server tick the server thread registers each record whose key the level's copy index does not
 * know ({@code CopyIndex.register} with its parts), never loading a chunk, and then runs its puzzle rule's first
 * {@code reset} with the new seal's seed (as the dev rooms do): the rule sets the pieces that are loaded and catches the
 * rest up when they load (D314, D336).
 *
 * <p><b>The backup:</b> a server stopped between a chunk's writing and the next tick never registers the copy from the
 * queue; so whenever the chunk holding a copy's structure start (its middle chunk) loads, its record is queued again,
 * and registered at the next tick if its key is still unknown.
 */
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public final class CopyRegistrar {
    private record Pending(ResourceKey<Level> dimension, CopyRecord record, String key) {
    }

    private static final ConcurrentLinkedQueue<Pending> QUEUE = new ConcurrentLinkedQueue<>();
    /** The keys waiting in the queue, so a copy written in nine chunks waits there once. */
    private static final Set<String> QUEUED = ConcurrentHashMap.newKeySet();
    /** Keys whose registration was refused this run (logged once each). */
    private static final Set<String> REFUSED = ConcurrentHashMap.newKeySet();

    private CopyRegistrar() {
    }

    /** Queues a copy's record for the server thread. Any thread. */
    public static void offer(ResourceKey<Level> dimension, CopyRecord record) {
        String key = record.key(dimension);
        if (QUEUED.add(key)) QUEUE.add(new Pending(dimension, record, key));
    }

    /** How many copies wait in the queue. */
    public static int waiting() {
        return QUEUE.size();
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !QUEUE.isEmpty()) drain(event.getServer());
    }

    /** Registers every queued copy whose key is new. Server thread. Returns how many it registered. */
    public static int drain(MinecraftServer server) {
        int n = 0;
        for (Pending p; (p = QUEUE.poll()) != null; ) {
            QUEUED.remove(p.key());
            ServerLevel level = server.getLevel(p.dimension());
            if (level != null && register(level, p.record(), p.key()) != null) n++;
        }
        return n;
    }

    /**
     * Registers the copy of {@code record} in {@code level} if its key is new, then rolls its puzzle's first start.
     * Returns the new copy, or null when the key was known or the copy was refused (logged once). Reads no block and
     * loads no chunk; the rule's reset sets only loaded pieces.
     */
    @Nullable
    public static DungeonCopy register(ServerLevel level, CopyRecord record, String key) {
        CopyIndex index = CopyIndex.get(level);
        if (index.byKey(key) != null) return null;
        long start = System.nanoTime();
        DungeonCopy copy;
        try {
            copy = index.register(key, record.box(), false, record.spots(), record.entrance(), record.rooms(), record.parts(), record.guards(), record.pits());
        } catch (IllegalArgumentException e) {
            if (REFUSED.add(key)) BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: the dungeon copy {} could not be registered: {}", key, e.getMessage());
            return null;
        }
        CopySeal seal = index.seal(copy.id());
        PuzzleRule rule = copy.parts().puzzle().isEmpty() ? null : PuzzleRules.rule(copy.parts().puzzle());
        if (rule != null && seal != null) {
            try {
                rule.reset(level, copy, seal.seed());
            } catch (RuntimeException e) {
                BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: the puzzle rule {} failed to roll the first start of copy {}", copy.parts().puzzle(), copy.id(), e);
            }
        }
        BspDungeonsBossesLoot.LOGGER.info("BSP-Dungeons-Bosses-Loot: registered dungeon copy {} ({}) in {} ms", copy.id(), key,
                String.format("%.2f", (System.nanoTime() - start) / 1e6));
        return copy;
    }

    /** A stopped server's waiting records are dropped (the backup registers them when their middle chunk next loads). */
    @SubscribeEvent
    public static void onServerStopped(net.minecraftforge.event.server.ServerStoppedEvent event) {
        QUEUE.clear();
        QUEUED.clear();
        REFUSED.clear();
    }

    /** The backup: a chunk holding a dungeon copy's start loads; its record is queued (registered at the next tick if still unknown). */
    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk chunk)) return;
        for (Map.Entry<Structure, StructureStart> e : chunk.getAllStarts().entrySet()) {
            if (!(e.getKey() instanceof DungeonStructure structure) || !e.getValue().isValid()) continue;
            ResourceLocation id = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getKey(structure);
            String name = id == null ? structure.dungeon().toString() : id.toString();
            for (StructurePiece piece : e.getValue().getPieces()) {
                if (piece instanceof CopyPiece copy) {
                    CopyRecord record = copy.record(name);
                    if (record != null) offer(level.dimension(), record);
                }
            }
        }
    }
}
