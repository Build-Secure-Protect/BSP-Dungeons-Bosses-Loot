package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.TrapSpot;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * A copy's traps come back when its boss returns (D116, D125, D128; Trap Blocks brief, rule 9). At the return every trap
 * spot of the copy waits in its copy index ({@link CopyIndex#bossReturned}); each spot whose land is loaded is then
 * looked at ({@link #restoreLoaded}), and the rest when their chunk next loads ({@link #onChunkLoad}, at the end of that
 * server tick). A spot looked at:
 * <ul>
 *   <li>holding its own trap block (in any state): its trap is not missing; left as it is;</li>
 *   <li>empty (air, a fluid, fire, grass, anything a placed block would replace) or holding the dungeon's own leftovers
 *   (trap sand, crumbled tile rubble): its trap is written back as the copy first wrote it, armed and marked
 *   {@link TrapBlock#RESTORED}, so it drops nothing even to silk touch (D125);</li>
 *   <li>holding any other block (a player's, D128): left alone; it does not wait again until the next return.</li>
 * </ul>
 * A two-block trap (the Watcher Statue, the Mirror Shade) comes back whole or not at all: both halves are looked at
 * together and both written. A trap whose blocks would hold a creature (a player standing where the statue stood) waits
 * and is tried again every second while its land stays loaded.
 *
 * <p><b>No chunk is loaded:</b> a spot counts as loaded only when its chunk is already loaded ({@link Level#isLoaded}),
 * and a trap is written as the copy piece writes (block snapshots, so no block's placing logic runs, then the clients
 * told with no neighbour or shape updates), so nothing beside it is read.
 */
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public final class TrapReturns {
    /** As the copy piece writes: clients told, no neighbour updates, no neighbours' shapes updated. */
    static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    /** How often traps that would have held a creature are tried again: every second. */
    public static final int RETRY_TICKS = 20;

    /** What a spot holds, as the return reads it. */
    public enum Found { OWN, EMPTY, PLAYERS }

    private record Loaded(ResourceKey<Level> dimension, long chunk) {
    }

    /** Chunks that loaded since the last tick's end (any thread). */
    private static final ConcurrentLinkedQueue<Loaded> LOADED = new ConcurrentLinkedQueue<>();
    /** Per level, the copies with a trap that waited for a creature to move: tried again every {@link #RETRY_TICKS}. */
    private static final Map<ResourceKey<Level>, Set<Integer>> BLOCKED = new ConcurrentHashMap<>();

    private TrapReturns() {
    }

    /**
     * Looks at every waiting trap spot of the copy whose land is loaded, puts back the missing ones that may come back,
     * and stops waiting for those it looked at. Server thread; loads no chunk. Returns how many blocks were written.
     */
    public static int restoreLoaded(ServerLevel level, int copyId) {
        CopyIndex index = CopyIndex.get(level);
        DungeonCopy copy = index.byId(copyId);
        if (copy == null) return 0;
        return restore(level, index, copy, null);
    }

    /** As {@link #restoreLoaded}, for the spots in {@code chunk} only (null: everywhere loaded). */
    static int restore(ServerLevel level, CopyIndex index, DungeonCopy copy, ChunkPos chunk) {
        List<BlockPos> waiting = index.trapReturns(copy.id());
        if (waiting.isEmpty()) return 0;
        Map<BlockPos, TrapSpot> spots = new LinkedHashMap<>();
        for (TrapSpot s : copy.spots()) spots.put(s.pos(), s);
        Set<BlockPos> seen = new HashSet<>();
        int written = 0;
        boolean blocked = false;
        for (BlockPos p : waiting) {
            if (seen.contains(p)) continue;
            TrapSpot spot = spots.get(p);
            if (spot == null) {
                index.trapReturned(copy.id(), p);
                continue;
            }
            List<TrapSpot> group = group(spot, spots);
            for (TrapSpot s : group) seen.add(s.pos());
            if (chunk != null && group.stream().noneMatch(s -> new ChunkPos(s.pos()).equals(chunk))) continue;
            if (group.stream().anyMatch(s -> !level.isLoaded(s.pos()))) continue;
            int n = restoreGroup(level, group);
            if (n < 0) {
                blocked = true;
                continue;
            }
            written += n;
            for (TrapSpot s : group) index.trapReturned(copy.id(), s.pos());
        }
        if (blocked) BLOCKED.computeIfAbsent(level.dimension(), k -> ConcurrentHashMap.newKeySet()).add(copy.id());
        return written;
    }

    /**
     * The spots that come back together with {@code spot}: both halves of a two-block trap (the lower half and the spot
     * above it, of the same block), or the spot alone.
     */
    static List<TrapSpot> group(TrapSpot spot, Map<BlockPos, TrapSpot> spots) {
        BlockState s = spot.restoreState();
        if (s == null || !s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) return List.of(spot);
        boolean lower = s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER;
        TrapSpot other = spots.get(lower ? spot.pos().above() : spot.pos().below());
        if (other == null || !other.block().equals(spot.block())) return List.of(spot);
        return lower ? List.of(spot, other) : List.of(other, spot);
    }

    /**
     * Puts the group's trap back if it may: every spot holds its own trap or is empty, at least one is empty, and none of
     * the blocks would hold a creature. Returns how many blocks were written (0: left as it is, or left alone for a
     * player's block), or -1 when a creature stands in the way (the group waits).
     */
    static int restoreGroup(ServerLevel level, List<TrapSpot> group) {
        boolean missing = false;
        List<BlockState> want = new ArrayList<>(group.size());
        for (TrapSpot s : group) {
            BlockState w = s.restoreState();
            if (w == null) return 0; // a block this game does not know: nothing to put back
            want.add(w);
            Found f = found(level.getBlockState(s.pos()), w);
            if (f == Found.PLAYERS) return 0;
            if (f == Found.EMPTY) missing = true;
        }
        if (!missing) return 0;
        for (int i = 0; i < group.size(); i++) {
            BlockPos p = group.get(i).pos();
            VoxelShape shape = want.get(i).getCollisionShape(level, p, CollisionContext.empty());
            if (!shape.isEmpty() && !level.isUnobstructed(null, shape.move(p.getX(), p.getY(), p.getZ()))) return -1;
        }
        for (int i = 0; i < group.size(); i++) write(level, group.get(i).pos(), want.get(i));
        return group.size();
    }

    /** What the block {@code at} a spot is to the return of {@code want}. */
    public static Found found(BlockState at, BlockState want) {
        if (at.is(want.getBlock())) return Found.OWN;
        if (at.isAir() || at.canBeReplaced() || at.getBlock() instanceof TrapSandBlock || at.getBlock() instanceof TileRubbleBlock) return Found.EMPTY;
        return Found.PLAYERS;
    }

    /** Writes {@code state} at {@code pos} as the copy piece writes: no placing logic, no neighbour updates; then tells the clients. */
    static void write(ServerLevel level, BlockPos pos, BlockState state) {
        boolean was = level.captureBlockSnapshots;
        int from = level.capturedBlockSnapshots.size();
        level.captureBlockSnapshots = true;
        List<BlockSnapshot> ours;
        try {
            level.setBlock(pos, state, FLAGS);
        } finally {
            level.captureBlockSnapshots = was;
            List<BlockSnapshot> all = level.capturedBlockSnapshots;
            ours = new ArrayList<>(all.subList(Math.min(from, all.size()), all.size()));
            all.subList(Math.min(from, all.size()), all.size()).clear();
        }
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return;
        for (BlockSnapshot snap : ours) level.markAndNotifyBlock(snap.getPos(), chunk, snap.getReplacedBlock(), level.getBlockState(snap.getPos()), FLAGS, 512);
    }

    // ---- the rest when their chunk loads, and the traps a creature stood in ---------------------------------------

    /** A chunk loads: queued, and its waiting spots looked at at the end of this server tick. Any thread. */
    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && event.getChunk() instanceof LevelChunk chunk) {
            LOADED.add(new Loaded(level.dimension(), chunk.getPos().toLong()));
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = event.getServer();
        if (!LOADED.isEmpty()) drainLoaded(server);
        if (!BLOCKED.isEmpty() && server.getTickCount() % RETRY_TICKS == 0) retryBlocked(server);
    }

    /** Looks at the waiting spots of every chunk that loaded since the last call. Server thread. Returns how many blocks were written. */
    public static int drainLoaded(MinecraftServer server) {
        int written = 0;
        Map<ResourceKey<Level>, Set<Long>> chunks = new HashMap<>();
        for (Loaded l; (l = LOADED.poll()) != null; ) chunks.computeIfAbsent(l.dimension(), k -> new HashSet<>()).add(l.chunk());
        for (Map.Entry<ResourceKey<Level>, Set<Long>> e : chunks.entrySet()) {
            ServerLevel level = server.getLevel(e.getKey());
            if (level == null) continue;
            CopyIndex index = CopyIndex.get(level);
            if (!index.hasTrapReturns()) continue;
            for (long c : e.getValue()) {
                ChunkPos chunk = new ChunkPos(c);
                for (DungeonCopy copy : index.trapReturnsIn(chunk)) written += restore(level, index, copy, chunk);
            }
        }
        return written;
    }

    /** Tries again the traps a creature stood in. Server thread. */
    static void retryBlocked(MinecraftServer server) {
        for (Map.Entry<ResourceKey<Level>, Set<Integer>> e : BLOCKED.entrySet()) {
            ServerLevel level = server.getLevel(e.getKey());
            List<Integer> ids = List.copyOf(e.getValue());
            e.getValue().clear();
            if (level == null) continue;
            CopyIndex index = CopyIndex.get(level);
            for (int id : ids) {
                DungeonCopy copy = index.byId(id);
                if (copy != null) restore(level, index, copy, null);
            }
        }
        BLOCKED.values().removeIf(Set::isEmpty);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        LOADED.clear();
        BLOCKED.clear();
    }
}
