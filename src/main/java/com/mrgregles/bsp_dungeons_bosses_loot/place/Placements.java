package com.mrgregles.bsp_dungeons_bosses_loot.place;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.guard.Guards;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.RailYard;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyPiece;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRecord;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRegistrar;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRolls;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonFile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Placing a dungeon copy by command, and removing it (DBL-5a1, D531 to D538): one queue for the whole server, in the
 * overworld's saved data, so a restart resumes a job at the step it was on.
 *
 * <p><b>A placement</b> ({@code /dbl place}, confirmed): it holds the box's land with tickets (each chunk of the ring,
 * with its neighbours) and does nothing until every chunk and its creatures are loaded; it loads none itself (D9). It
 * checks the site again ({@link Site}); then saves the land of the box and its ring part by part ({@link SavedLand}, D43,
 * D382), finding the trees and plants of the footprint it will clear (D534); then writes the copy part by part (at most
 * {@link #CELLS_A_TICK} cells of the land a tick, D538), clearing the plants of each chunk first, with the copy's own
 * writer ({@link CopyPiece#postProcess}: no placing logic, no neighbour updates, land fluids beside it sealed). Only
 * when every part is written is the copy registered, once ({@link CopyRegistrar#register}), and its puzzle's first start
 * rolled: no puzzle rule ever reads a half-written room.
 *
 * <p><b>A removal</b> ({@code /dbl remove}, confirmed; only a copy this placed, D536): once its land is loaded it forgets
 * the copy (its guards and every other creature or item in its box, its rail yard's cart, its index entry and each puzzle
 * rule's saved entry, D349), then puts back the saved land part by part, block entities included, and last the plants.
 *
 * <p>While a placement writes, it pauses whenever a player stands in its box or ring, and tells the staff member who
 * started it once per pause (D541). A removal is refused when its land is loaded with a player standing inside (D539).
 *
 * <p><b>Under water or lava</b> (DBL-5a3, D547 to D551): the job holds, saves and puts back its airlock's land with
 * the copy's (its ring widens once it has read the site), seals the land's fluids beside the copy with the copy's own
 * stone (D548), and writes the {@link Airlock} in one step after the copy, before it registers it.
 *
 * <p>One job runs at a time, a step a tick; others wait in order. Server thread only.
 */
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public final class Placements extends SavedData {
    public static final String NAME = BspDungeonsBossesLoot.MODID + "_placements";
    /** D538: the most cells of land a job saves, writes or puts back in one tick. */
    public static final int CELLS_A_TICK = 16384;
    /** Written with no neighbour updates, as the copy's own writer writes. */
    static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    /** The trees and plants a placement clears from its footprint (D534; {@code tools/gen_copy_tags.py}). */
    public static final TagKey<Block> CLEARS = TagKey.create(Registries.BLOCK, new ResourceLocation(BspDungeonsBossesLoot.MODID, "placement_clears"));
    private static final TicketType<ChunkPos> HOLD = TicketType.create(BspDungeonsBossesLoot.MODID + "_placement", Comparator.comparingLong(ChunkPos::toLong));
    /** Numbers for the GameTests' own queues, far from any real placement's. */
    private static final AtomicInteger DETACHED = new AtomicInteger(1_000_000);

    public enum Phase {WAIT, SAVE, WRITE, AIRLOCK, REGISTER, FORGET, RESTORE}

    /** A job in the queue: a placement, or a removal of placement {@code land}. */
    public static final class Job {
        public final int number;
        public final boolean removal;
        public final ResourceKey<Level> dimension;
        public final ResourceLocation form;
        public final long seed;
        public final int x, z, surface;
        public final BoundingBox box;
        /** The box with its ring, and round a copy under water or lava its airlock too (widened once the job reads its site). */
        public BoundingBox ring;
        /** The placement whose land this job saves (its own number) or puts back. */
        public final int land;
        /** A removal's copy (-1 when it never registered); a placement's is -1. */
        public final int copyId;
        public final String by;
        @Nullable
        public final UUID byId;
        Phase phase;
        int next;
        /** Under water or lava (D551): the fluid, the airlock's spot and its well's top, set once the job's site is read. */
        @Nullable
        Fluid under;
        @Nullable
        Airlock.Spot airlock;
        int wellTop = Airlock.NO_WELL;

        Job(int number, boolean removal, ResourceKey<Level> dimension, ResourceLocation form, long seed, int x, int z, int surface, BoundingBox box,
            BoundingBox ring, int land, int copyId, String by, @Nullable UUID byId, Phase phase, int next) {
            this.number = number;
            this.removal = removal;
            this.dimension = dimension;
            this.form = form;
            this.seed = seed;
            this.x = x;
            this.z = z;
            this.surface = surface;
            this.box = box;
            this.ring = ring;
            this.land = land;
            this.copyId = copyId;
            this.by = by;
            this.byId = byId;
            this.phase = phase;
            this.next = next;
        }

        public Phase phase() {
            return phase;
        }

        public int next() {
            return next;
        }

        /** The fluid a placement writes its copy under, or null (on dry land, or before its site is read). */
        @Nullable
        public Fluid under() {
            return under;
        }

        @Nullable
        public Airlock.Spot airlock() {
            return airlock;
        }
    }

    /** A copy this placed, kept until it is removed: what removal needs, and its turn for {@code /dbl_dev seal}. */
    public record Placed(int number, ResourceKey<Level> dimension, int copyId, String key, ResourceLocation form, long seed, int turn,
                         int x, int z, int surface, BoundingBox box, BoundingBox ring, String by, long at) {
    }

    private final ArrayDeque<Job> queue = new ArrayDeque<>();
    private final List<Placed> placed = new ArrayList<>();
    private int nextNumber;
    /** The jobs whose tickets this run has added (tickets are not saved: a restart adds them again). */
    private final Set<Integer> held = new HashSet<>();
    /** The jobs paused for a player inside since they last wrote (D541): the starter is told once per pause. */
    private final java.util.Map<Integer, String> paused = new java.util.HashMap<>();
    /** Who may stand in a job's land: the level's players (GameTests stand in their own). */
    private java.util.function.Function<ServerLevel, Collection<? extends Player>> players = ServerLevel::players;

    private Placements(int first) {
        this.nextNumber = first;
    }

    public Placements() {
        this(1);
    }

    /** The server's queue, in the overworld's saved data. */
    public static Placements get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Placements::load, Placements::new, NAME);
    }

    /** GameTests: a queue of the test's own, never saved and never ticked by the server; its land files have numbers of their own. */
    public static Placements detached() {
        return new Placements(DETACHED.getAndAdd(1000));
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Placements p = get(event.getServer());
        if (!p.queue.isEmpty()) p.step(event.getServer());
    }

    // ---- the queue ---------------------------------------------------------------------------------------------------

    public List<Job> queue() {
        return List.copyOf(queue);
    }

    public List<Placed> placed() {
        return List.copyOf(placed);
    }

    /** The rings of every queued job: no new site may overlap them. */
    public List<BoundingBox> busy() {
        List<BoundingBox> out = new ArrayList<>();
        for (Job j : queue) out.add(j.ring);
        return out;
    }

    private List<BoundingBox> busyBesides(Job job) {
        List<BoundingBox> out = new ArrayList<>();
        for (Job j : queue) if (j != job) out.add(j.ring);
        return out;
    }

    /** Queues the placement of a site its report accepted. */
    public Job enqueue(ServerLevel level, Site site, String by, @Nullable UUID byId) {
        if (site.refused() || site.box == null || site.ring == null) throw new IllegalArgumentException("the site is refused");
        return enqueue(level, site.form, site.seed, site.x, site.z, site.surface, by, byId);
    }

    /**
     * Queues the placement of {@code form} rolled from {@code seed}, its middle at ({@code x}, {@code z}) on {@code surface}.
     * Reads no block: the job checks the site itself once its land is loaded.
     */
    public Job enqueue(ServerLevel level, ResourceLocation form, long seed, int x, int z, int surface, String by, @Nullable UUID byId) {
        DungeonFile f = Site.fileOf(level, form);
        if (f == null) throw new IllegalArgumentException("no dungeon structure " + form);
        CopyRolls rolls = CopyRolls.roll(f, seed);
        BoundingBox box = new CopyPiece(f, Site.cornerAt(f, rolls, x, surface, z), seed, rolls).getBoundingBox();
        int n = nextNumber++;
        Job job = new Job(n, false, level.dimension(), form, seed, x, z, surface, box, Site.ring(level, box), n, -1, by, byId, Phase.WAIT, 0);
        queue.add(job);
        setDirty();
        post(new com.mrgregles.bsp_dungeons_bosses_loot.api.event.DungeonPlacementEvent.Queued(job.dimension, job.number, job.removal, job.form.getPath(), job.by));
        return job;
    }

    /** Drops job {@code number} while it still waits (nothing saved or written yet, D543). Returns whether it did. */
    public boolean cancel(MinecraftServer server, int number) {
        return cancel(server, number, "server");
    }

    /** As {@link #cancel(MinecraftServer, int)}, naming who cancelled it in the log and the event. */
    public boolean cancel(MinecraftServer server, int number, String by) {
        for (Job j : queue) {
            if (j.number != number) continue;
            if (j.phase != Phase.WAIT) return false;
            release(server, j);
            queue.remove(j);
            setDirty();
            BspDungeonsBossesLoot.LOGGER.info("BSP-Dungeons-Bosses-Loot: placement job {} cancelled by {}", j.number, by);
            post(new com.mrgregles.bsp_dungeons_bosses_loot.api.event.DungeonPlacementEvent.Cancelled(j.dimension, j.number, j.removal, j.form.getPath(), j.by, by));
            return true;
        }
        return false;
    }

    /** The job numbered {@code number}, or null. */
    @Nullable
    public Job job(int number) {
        for (Job j : queue) if (j.number == number) return j;
        return null;
    }

    /** Posts a job's news on Forge's bus (D544); a listener that throws is logged and the job goes on. */
    static void post(com.mrgregles.bsp_dungeons_bosses_loot.api.event.DungeonPlacementEvent event) {
        try {
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        } catch (RuntimeException e) {
            BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: a listener of {} failed", event.getClass().getSimpleName(), e);
        }
    }

    /** GameTests: the players this queue sees in a level instead of the level's own. */
    public void setPlayersForTests(java.util.function.Function<ServerLevel, Collection<? extends Player>> players) {
        this.players = players;
    }

    /** The player job {@code number} waits for while they stand inside it (D541), or null. */
    @Nullable
    public String pausedFor(int number) {
        return paused.get(number);
    }

    /** How many times job {@code number} has paused for a player since it was queued (the GameTests). */
    public int pauses(int number) {
        Integer n = pauseCount.get(number);
        return n == null ? 0 : n;
    }

    private final java.util.Map<Integer, Integer> pauseCount = new java.util.HashMap<>();

    /** The name of a player standing in {@code ring}, or null (D533, D539, D541). */
    @Nullable
    public static String playerInside(Collection<? extends Player> players, BoundingBox ring) {
        AABB inside = AABB.of(ring);
        for (Player p : players) if (p.getBoundingBox().intersects(inside)) return p.getGameProfile().getName();
        return null;
    }

    /** GameTests: takes away every ticket this queue added (a queue a test abandons, as a restart would). */
    public void releaseAll(MinecraftServer server) {
        for (Job j : List.copyOf(queue)) release(server, j);
    }

    /** Queues the removal of a copy this placed. */
    public Job enqueueRemoval(Placed p, String by, @Nullable UUID byId) {
        Job job = new Job(nextNumber++, true, p.dimension(), p.form(), p.seed(), p.x(), p.z(), p.surface(), p.box(), p.ring(), p.number(), p.copyId(), by, byId, Phase.WAIT, 0);
        queue.add(job);
        setDirty();
        post(new com.mrgregles.bsp_dungeons_bosses_loot.api.event.DungeonPlacementEvent.Queued(job.dimension, job.number, job.removal, job.form.getPath(), job.by));
        return job;
    }

    /** The copy this placed whose box holds {@code pos} in {@code level}, or null. */
    @Nullable
    public Placed placedAt(ServerLevel level, BlockPos pos) {
        for (Placed p : placed) if (p.dimension() == level.dimension() && p.box().isInside(pos)) return p;
        return null;
    }

    /** The copy this placed registered as {@code copyId} in {@code level}, or null (a copy of new land, or Region Guard's, or none). */
    @Nullable
    public Placed placedCopy(ServerLevel level, int copyId) {
        for (Placed p : placed) if (p.dimension() == level.dimension() && p.copyId() == copyId && copyId >= 0) return p;
        return null;
    }

    /** Whether a removal of placement {@code number} is already queued. */
    public boolean removalQueued(int number) {
        for (Job j : queue) if (j.removal && j.land == number) return true;
        return false;
    }

    /** The turn of the copy this placed under {@code key} in {@code level}, or null when it placed none (D504's line). */
    @Nullable
    public static Integer turnOf(ServerLevel level, String key) {
        for (Placed p : get(level.getServer()).placed) if (p.dimension() == level.dimension() && p.key().equals(key)) return p.turn();
        return null;
    }

    // ---- the parts ---------------------------------------------------------------------------------------------------

    /**
     * {@code box} cut into the parts a job takes one a tick: each chunk's column of it (west to east, then north to south
     * within), in slabs of at most {@link #CELLS_A_TICK} cells from the bottom up. Always the same parts for one box.
     */
    public static List<BoundingBox> parts(BoundingBox box) {
        List<BoundingBox> out = new ArrayList<>();
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
                int x0 = Math.max(box.minX(), cx << 4), x1 = Math.min(box.maxX(), (cx << 4) + 15);
                int z0 = Math.max(box.minZ(), cz << 4), z1 = Math.min(box.maxZ(), (cz << 4) + 15);
                int slab = Math.max(1, CELLS_A_TICK / ((x1 - x0 + 1) * (z1 - z0 + 1)));
                for (int y = box.minY(); y <= box.maxY(); y += slab) out.add(new BoundingBox(x0, y, z0, x1, Math.min(box.maxY(), y + slab - 1), z1));
            }
        }
        return out;
    }

    static List<ChunkPos> chunks(BoundingBox box) {
        List<ChunkPos> out = new ArrayList<>();
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) out.add(new ChunkPos(cx, cz));
        return out;
    }

    // ---- the steps ---------------------------------------------------------------------------------------------------

    /** Runs one step of the first job in the queue. */
    public void step(MinecraftServer server) {
        Job job = queue.peek();
        if (job == null) return;
        ServerLevel level = server.getLevel(job.dimension);
        if (level == null) {
            refuse(server, job, Site.msg("no_level", job.dimension.location().toString()));
            return;
        }
        try {
            stepOf(server, level, job);
        } catch (RuntimeException e) {
            BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: placement job {} failed at {} {}", job.number, job.phase, job.next, e);
            if (!job.removal && (job.phase == Phase.WRITE || job.phase == Phase.AIRLOCK || job.phase == Phase.REGISTER)) {
                // part of the copy is written: its land stays saved, so standing in it /dbl remove still puts the land back
                placed.add(new Placed(job.land, job.dimension, -1, "", job.form, job.seed, CopyRolls.roll(file(level, job), job.seed).turn(), job.x, job.z, job.surface,
                        job.box, job.ring, job.by, System.currentTimeMillis()));
            }
            refuse(server, job, Site.msg(job.removal ? "remove_failed" : "place_failed", job.number));
        }
        setDirty();
    }

    private static DungeonFile file(ServerLevel level, Job job) {
        DungeonFile f = Site.fileOf(level, job.form);
        if (f == null) throw new IllegalStateException("no dungeon structure " + job.form);
        return f;
    }

    /** The copy a placement job writes. */
    static CopyPiece piece(ServerLevel level, Job job) {
        DungeonFile f = file(level, job);
        CopyRolls rolls = CopyRolls.roll(f, job.seed);
        return new CopyPiece(f, Site.cornerAt(f, rolls, job.x, job.surface, job.z), job.seed, rolls);
    }

    private void stepOf(MinecraftServer server, ServerLevel level, Job job) {
        switch (job.phase) {
            case WAIT -> {
                hold(level, job);
                if (!ready(level, job.ring)) return;
                if (job.removal) {
                    // D539: never with a player inside; the copy and its land stay as they are
                    String inside = playerInside(players.apply(level), job.ring);
                    if (inside != null) {
                        refuse(server, job, Site.msg("remove_refused_player", job.copyId, inside));
                        return;
                    }
                    job.phase = Phase.FORGET;
                    return;
                }
                Site site = Site.at(level, job.form, job.seed, job.x, job.z, job.surface, players.apply(level), busyBesides(job));
                if (site.ring != null && !site.ring.equals(job.ring)) {
                    // under water or lava the airlock's land is held too (D549): hold the wider land and wait for it
                    release(server, job);
                    job.ring = site.ring;
                    hold(level, job);
                    setDirty();
                    return;
                }
                if (site.refused()) {
                    Component why = Component.empty();
                    for (Site.Note n : site.notes) if (n.kind().refuses) why = n.text();
                    refuse(server, job, Site.msg("refused_now", job.number, why));
                    return;
                }
                job.under = site.under;
                job.airlock = site.airlock;
                job.wellTop = site.wellTop;
                job.phase = Phase.SAVE;
                job.next = 0;
            }
            case SAVE -> {
                List<BoundingBox> parts = parts(job.ring);
                BoundingBox part = parts.get(job.next);
                SavedLand land = land(server, job.land);
                land.savePart(level, job.next, part);
                findClears(level, job, land, part);
                if (++job.next >= parts.size()) {
                    job.phase = Phase.WRITE;
                    job.next = 0;
                    post(new com.mrgregles.bsp_dungeons_bosses_loot.api.event.DungeonPlacementEvent.Writing(job.dimension, job.number, job.form.getPath(), job.by));
                }
            }
            case WRITE -> {
                // D541: no writing while a player stands in the box or its ring; the starter is told once per pause
                String inside = playerInside(players.apply(level), job.ring);
                if (inside != null) {
                    if (paused.put(job.number, inside) == null) {
                        pauseCount.merge(job.number, 1, Integer::sum);
                        tell(server, job, Site.msg("paused", job.number, inside));
                        post(new com.mrgregles.bsp_dungeons_bosses_loot.api.event.DungeonPlacementEvent.Paused(job.dimension, job.number, job.form.getPath(), job.by, inside));
                    }
                    return;
                }
                paused.remove(job.number);
                List<BoundingBox> parts = parts(job.ring);
                BoundingBox part = parts.get(job.next);
                ChunkPos chunk = new ChunkPos(part.minX() >> 4, part.minZ() >> 4);
                if (part.minY() == job.ring.minY()) clearPlants(level, land(server, job.land).clears(chunk.toLong()));
                // the copy's own writer, given this part as its chunk box: it writes the copy's cells in it and seals the land's
                // fluids in it beside the copy's open cells (the ring's cells too), as worldgen writes a chunk
                CopyPiece piece = piece(level, job);
                if (job.under != null) piece.underFluid(Airlock.stone(file(level, job), piece.rolls()));
                piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), RandomSource.create(chunk.toLong()), part, chunk,
                        job.box.getCenter());
                if (++job.next >= parts.size()) job.phase = job.under != null ? Phase.AIRLOCK : Phase.REGISTER;
            }
            case AIRLOCK -> {
                // D547: written after the copy (over the cells its seal closed), in one step, as quietly as the copy
                if (job.under == null || job.airlock == null || job.wellTop == Airlock.NO_WELL) throw new IllegalStateException("no airlock to write");
                DungeonFile f = file(level, job);
                CopyPiece piece = piece(level, job);
                java.util.Map<BlockPos, BlockState> cells = Airlock.cells(job.airlock, job.wellTop, job.under, Airlock.stone(f, piece.rolls()), Airlock.copyOf(piece, f));
                quietly(level, () -> {
                    for (java.util.Map.Entry<BlockPos, BlockState> e : cells.entrySet()) set(level, e.getKey(), e.getValue(), null);
                });
                job.phase = Phase.REGISTER;
            }
            case REGISTER -> {
                CopyPiece piece = piece(level, job);
                CopyRecord record = piece.record(job.form.toString());
                if (record == null) throw new IllegalStateException("the copy's file does not read");
                String key = record.key(level.dimension());
                DungeonCopy copy = CopyRegistrar.register(level, record, key);
                placed.add(new Placed(job.land, job.dimension, copy == null ? -1 : copy.id(), key, job.form, job.seed, piece.rolls().turn(), job.x, job.z, job.surface,
                        job.box, job.ring, job.by, System.currentTimeMillis()));
                finish(server, job, copy == null ? Site.msg("placed_unregistered", job.number) : Site.msg("placed", job.number, copy.id(), job.x, job.surface, job.z));
                post(new com.mrgregles.bsp_dungeons_bosses_loot.api.event.DungeonPlacementEvent.Done(job.dimension, job.number, job.form.getPath(), job.by, copy == null ? -1 : copy.id(), job.x, job.surface, job.z));
            }
            case FORGET -> {
                forget(level, job.copyId, job.box);
                job.phase = Phase.RESTORE;
                job.next = 0;
            }
            case RESTORE -> {
                List<BoundingBox> parts = parts(job.ring);
                SavedLand land = land(server, job.land);
                if (job.next < parts.size()) {
                    SavedLand.Part part = land.part(job.next);
                    if (part != null) restore(level, land, part);
                    job.next++;
                    return;
                }
                restoreAbove(level, land);
                land.clear();
                placed.removeIf(p -> p.number() == job.land);
                finish(server, job, Site.msg("removed", job.copyId));
                post(new com.mrgregles.bsp_dungeons_bosses_loot.api.event.DungeonPlacementEvent.Removed(job.dimension, job.number, job.form.getPath(), job.by, job.copyId));
            }
        }
    }

    private static SavedLand land(MinecraftServer server, int number) {
        return SavedLand.get(server.overworld(), number);
    }

    /** Adds the job's tickets once a run: each chunk of its ring, with its neighbours. */
    private void hold(ServerLevel level, Job job) {
        if (!held.add(job.number)) return;
        for (ChunkPos c : chunks(job.ring)) level.getChunkSource().addRegionTicket(HOLD, c, 1, c);
    }

    private void release(MinecraftServer server, Job job) {
        if (!held.remove(job.number)) return;
        ServerLevel level = server.getLevel(job.dimension);
        if (level == null) return;
        for (ChunkPos c : chunks(job.ring)) level.getChunkSource().removeRegionTicket(HOLD, c, 1, c);
    }

    /** Whether every chunk of {@code ring} and its creatures are loaded. Asks; never loads. */
    static boolean ready(ServerLevel level, BoundingBox ring) {
        if (!Site.loaded(level, ring)) return false;
        for (ChunkPos c : chunks(ring)) if (!level.areEntitiesLoaded(c.toLong())) return false;
        return true;
    }

    private void finish(MinecraftServer server, Job job, Component message) {
        release(server, job);
        queue.remove(job);
        paused.remove(job.number);
        setDirty();
        tell(server, job, message);
    }

    /** Ends a job that did not do its work (refused when checked, or failed), with its news (D544). */
    private void refuse(MinecraftServer server, Job job, Component message) {
        finish(server, job, message);
        post(new com.mrgregles.bsp_dungeons_bosses_loot.api.event.DungeonPlacementEvent.Refused(job.dimension, job.number, job.removal, job.form.getPath(), job.by, message.getString()));
    }

    /** Logs {@code message} and tells the staff member who started the job, if they are online. */
    private static void tell(MinecraftServer server, Job job, Component message) {
        BspDungeonsBossesLoot.LOGGER.info("BSP-Dungeons-Bosses-Loot: placement job {} ({}) by {}: {}", job.number, job.removal ? "removal" : "placement", job.by, message.getString());
        if (job.byId != null) {
            ServerPlayer p = server.getPlayerList().getPlayer(job.byId);
            if (p != null) p.sendSystemMessage(message);
        }
    }

    /** Whether the job clears {@code state}: a tree or plant (D534) that holds no water or lava. */
    public static boolean clears(BlockState state) {
        return state.is(CLEARS) && state.getFluidState().isEmpty();
    }

    /**
     * The plants of the footprint in {@code part} at or above the box's floor are noted to clear (they are saved with the
     * part); at the top of each chunk's column, those above the ring up to the land's top are saved too, and noted.
     */
    private static void findClears(ServerLevel level, Job job, SavedLand land, BoundingBox part) {
        long chunk = ChunkPos.asLong(part.minX() >> 4, part.minZ() >> 4);
        int x0 = Math.max(part.minX(), job.box.minX()), x1 = Math.min(part.maxX(), job.box.maxX());
        int z0 = Math.max(part.minZ(), job.box.minZ()), z1 = Math.min(part.maxZ(), job.box.maxZ());
        if (x0 > x1 || z0 > z1) return;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int y = Math.max(part.minY(), job.box.minY()); y <= part.maxY(); y++) {
                    if (clears(level.getBlockState(p.set(x, y, z)))) land.addClear(chunk, p);
                }
                if (part.maxY() != job.ring.maxY()) continue;
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                for (int y = job.ring.maxY() + 1; y < top; y++) {
                    if (clears(level.getBlockState(p.set(x, y, z)))) {
                        land.saveAbove(level, p);
                        land.addClear(chunk, p);
                    }
                }
            }
        }
    }

    /** Sets blocks as the copy's own writer does: no placing logic, no neighbour updates, each sent to the clients. */
    private static void quietly(ServerLevel level, Runnable writes) {
        boolean was = level.captureBlockSnapshots;
        int from = level.capturedBlockSnapshots.size();
        level.captureBlockSnapshots = true;
        List<BlockSnapshot> ours;
        try {
            writes.run();
        } finally {
            level.captureBlockSnapshots = was;
            List<BlockSnapshot> all = level.capturedBlockSnapshots;
            ours = new ArrayList<>(all.subList(Math.min(from, all.size()), all.size()));
            all.subList(Math.min(from, all.size()), all.size()).clear();
        }
        for (BlockSnapshot snap : ours) {
            BlockPos pos = snap.getPos();
            level.markAndNotifyBlock(pos, level.getChunkAt(pos), snap.getReplacedBlock(), level.getBlockState(pos), FLAGS, 512);
        }
    }

    /** Sets {@code state} at {@code pos} (a block entity there gives up its contents first, nothing drops), then the saved data. */
    private static void set(ServerLevel level, BlockPos pos, BlockState state, @Nullable CompoundTag data) {
        BlockState now = level.getBlockState(pos);
        if (now == state && data == null) return;
        if (now.hasBlockEntity()) Clearable.tryClear(level.getBlockEntity(pos));
        level.setBlock(pos, state, FLAGS);
        if (data == null) return;
        BlockEntity be = level.getBlockEntity(pos);
        if (be != null) {
            be.load(data);
            be.setChanged();
        }
    }

    private static void clearPlants(ServerLevel level, List<BlockPos> plants) {
        quietly(level, () -> {
            for (BlockPos p : plants) if (clears(level.getBlockState(p))) set(level, p, Blocks.AIR.defaultBlockState(), null);
        });
    }

    private static void restore(ServerLevel level, SavedLand land, SavedLand.Part part) {
        BoundingBox b = part.box();
        quietly(level, () -> {
            int i = 0;
            for (BlockPos p : BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) {
                if (i < part.states().length) set(level, p, land.state(part.states()[i]), part.entities().get(i));
                i++;
            }
        });
    }

    private static void restoreAbove(ServerLevel level, SavedLand land) {
        quietly(level, () -> {
            for (SavedLand.Plant p : land.above()) set(level, p.pos(), land.state(p.state()), p.entity());
        });
    }

    /**
     * Forgets the copy (D536): its guards wherever they are loaded, every other creature, item or cart in its box (players
     * aside), its rail yard's cart, its index entry and each puzzle rule's saved entry for it (D349).
     */
    static void forget(ServerLevel level, int copyId, BoundingBox box) {
        if (copyId >= 0) {
            List<Entity> guards = new ArrayList<>();
            for (Entity e : level.getAllEntities()) {
                Guards.Mark m = Guards.markOf(e);
                if (m != null && m.copy() == copyId && m.dimension() == level.dimension()) guards.add(e);
            }
            for (Entity e : guards) e.discard();
        }
        RailYard.removeCarts(level, AABB.of(box).inflate(1));
        for (Entity e : level.getEntities((Entity) null, AABB.of(box), e -> !(e instanceof Player))) e.discard();
        if (copyId >= 0) {
            CopyIndex.get(level).remove(copyId);
            PuzzleRules.forget(level, copyId);
        }
    }

    // ---- saving ------------------------------------------------------------------------------------------------------

    private static int[] box(BoundingBox b) {
        return new int[]{b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ()};
    }

    @Nullable
    private static BoundingBox box(int[] b) {
        return b.length == 6 ? new BoundingBox(b[0], b[1], b[2], b[3], b[4], b[5]) : null;
    }

    private static ResourceKey<Level> dimension(String s) {
        ResourceLocation id = ResourceLocation.tryParse(s);
        return ResourceKey.create(Registries.DIMENSION, id == null ? Level.OVERWORLD.location() : id);
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt("next", nextNumber);
        ListTag jobs = new ListTag();
        for (Job j : queue) {
            CompoundTag t = new CompoundTag();
            t.putInt("n", j.number);
            t.putBoolean("removal", j.removal);
            t.putString("dim", j.dimension.location().toString());
            t.putString("form", j.form.toString());
            t.putLong("seed", j.seed);
            t.putIntArray("xz", new int[]{j.x, j.surface, j.z});
            t.put("box", new IntArrayTag(box(j.box)));
            t.put("ring", new IntArrayTag(box(j.ring)));
            t.putInt("land", j.land);
            t.putInt("copy", j.copyId);
            t.putString("by", j.by);
            if (j.byId != null) t.putUUID("byId", j.byId);
            t.putString("phase", j.phase.name());
            t.putInt("step", j.next);
            if (j.under != null && j.airlock != null) {
                t.putString("under", j.under.isSame(Fluids.LAVA) ? "lava" : "water");
                t.putIntArray("airlock", j.airlock.save());
                t.putInt("well", j.wellTop);
            }
            jobs.add(t);
        }
        tag.put("jobs", jobs);
        ListTag list = new ListTag();
        for (Placed p : placed) {
            CompoundTag t = new CompoundTag();
            t.putInt("n", p.number());
            t.putString("dim", p.dimension().location().toString());
            t.putInt("copy", p.copyId());
            t.putString("key", p.key());
            t.putString("form", p.form().toString());
            t.putLong("seed", p.seed());
            t.putInt("turn", p.turn());
            t.putIntArray("xz", new int[]{p.x(), p.surface(), p.z()});
            t.put("box", new IntArrayTag(box(p.box())));
            t.put("ring", new IntArrayTag(box(p.ring())));
            t.putString("by", p.by());
            t.putLong("at", p.at());
            list.add(t);
        }
        tag.put("placed", list);
        return tag;
    }

    public static Placements load(CompoundTag tag) {
        Placements p = new Placements();
        loadInto(p, tag);
        return p;
    }

    /** GameTests: a detached queue read back from {@code tag}, as a restart reads the server's. */
    public static Placements loadDetached(CompoundTag tag) {
        Placements p = new Placements(0);
        loadInto(p, tag);
        return p;
    }

    private static void loadInto(Placements p, CompoundTag tag) {
        p.nextNumber = Math.max(p.nextNumber, tag.getInt("next"));
        ListTag jobs = tag.getList("jobs", Tag.TAG_COMPOUND);
        for (int i = 0; i < jobs.size(); i++) {
            CompoundTag t = jobs.getCompound(i);
            BoundingBox b = box(t.getIntArray("box")), r = box(t.getIntArray("ring"));
            int[] xz = t.getIntArray("xz");
            ResourceLocation form = ResourceLocation.tryParse(t.getString("form"));
            if (b == null || r == null || xz.length != 3 || form == null) continue;
            Phase phase;
            try {
                phase = Phase.valueOf(t.getString("phase"));
            } catch (IllegalArgumentException e) {
                continue;
            }
            Job job = new Job(t.getInt("n"), t.getBoolean("removal"), dimension(t.getString("dim")), form, t.getLong("seed"), xz[0], xz[2], xz[1], b, r,
                    t.getInt("land"), t.getInt("copy"), t.getString("by"), t.hasUUID("byId") ? t.getUUID("byId") : null, phase, t.getInt("step"));
            if (t.contains("under", Tag.TAG_STRING)) {
                job.under = "lava".equals(t.getString("under")) ? Fluids.LAVA : Fluids.WATER;
                job.airlock = Airlock.Spot.load(t.getIntArray("airlock"));
                job.wellTop = t.getInt("well");
            }
            p.queue.add(job);
        }
        ListTag list = tag.getList("placed", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            BoundingBox b = box(t.getIntArray("box")), r = box(t.getIntArray("ring"));
            int[] xz = t.getIntArray("xz");
            ResourceLocation form = ResourceLocation.tryParse(t.getString("form"));
            if (b == null || r == null || xz.length != 3 || form == null) continue;
            p.placed.add(new Placed(t.getInt("n"), dimension(t.getString("dim")), t.getInt("copy"), t.getString("key"), form, t.getLong("seed"), t.getInt("turn"),
                    xz[0], xz[2], xz[1], b, r, t.getString("by"), t.getLong("at")));
        }
    }
}
