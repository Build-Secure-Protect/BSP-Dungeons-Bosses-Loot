package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.compat.BspCore;
import com.mrgregles.bsp_dungeons_bosses_loot.compat.RegionGuard;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.guard.Guards;
import com.mrgregles.bsp_dungeons_bosses_loot.place.PlaceCommands;
import com.mrgregles.bsp_dungeons_bosses_loot.place.Placements;
import com.mrgregles.bsp_dungeons_bosses_loot.place.SavedLand;
import com.mrgregles.bsp_dungeons_bosses_loot.place.Site;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.Counterweights;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.RailYard;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyPiece;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRecord;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRolls;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonFile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.far;

/**
 * Placing a dungeon copy by command and removing it (DBL-5a1, D531 to D538): the job ({@link Placements}), its site report
 * ({@link Site}) and what the commands decide ({@link PlaceCommands}). Each test drives a queue of its own, step by step
 * (never the server's), in far land of its own (slots 300 to 305), all in one batch.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public class PlacementGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final String BATCH = "dbl_placement_far";
    static final ResourceLocation FORM = new ResourceLocation(BspDungeonsBossesLoot.MODID, "carvers_deep_1s");

    // ---- a chunk loaded while a job takes a step (none may be) -------------------------------------------------------

    private static final AtomicBoolean STEPPING = new AtomicBoolean();
    private static final Set<Long> LOADED_IN_STEP = ConcurrentHashMap.newKeySet();

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (STEPPING.get() && event.getLevel() instanceof ServerLevel && event.getChunk() instanceof LevelChunk c) LOADED_IN_STEP.add(c.getPos().toLong());
    }

    /** One step of the queue's first job, watching for any chunk loaded during it. */
    static void step(Placements q, MinecraftServer server) {
        STEPPING.set(true);
        try {
            q.step(server);
        } finally {
            STEPPING.set(false);
        }
    }

    /** Runs every job of the queue to its end in this tick (its land must be loaded). */
    static void runAll(Placements q, MinecraftServer server) {
        for (int i = 0; i < 50_000 && !q.queue().isEmpty(); i++) step(q, server);
        if (!q.queue().isEmpty()) check(false, "the queue still holds " + q.queue().size() + " jobs after 50,000 steps (the first at " + q.queue().get(0).phase() + ")");
    }

    // ---- the test's land ---------------------------------------------------------------------------------------------

    static DungeonFile file(ServerLevel level) {
        DungeonFile f = Site.fileOf(level, FORM);
        check(f != null, "the form " + FORM + " does not read");
        return f;
    }

    /** A seed whose rolls {@code want} asks for (at most 4,000 tried). */
    static long seedFor(DungeonFile f, Predicate<CopyRolls> want) {
        for (long s = 1; s <= 4000; s++) {
            long seed = s * 0x9E3779B97F4A7C15L + 11;
            if (want.test(CopyRolls.roll(f, seed))) return seed;
        }
        throw new AssertionError("no seed rolls what the test needs");
    }

    /** How far round the middle the test holds and prepares land: past the largest turned footprint of the form, with its ring. */
    static int half(DungeonFile f) {
        return Math.max(f.sizeX, f.sizeZ) / 2 + 8;
    }

    static List<ChunkPos> chunksAround(BlockPos mid, int half) {
        List<ChunkPos> out = new ArrayList<>();
        for (int cx = (mid.getX() - half) >> 4; cx <= (mid.getX() + half) >> 4; cx++) {
            for (int cz = (mid.getZ() - half) >> 4; cz <= (mid.getZ() + half) >> 4; cz++) out.add(new ChunkPos(cx, cz));
        }
        return out;
    }

    static void holdLand(ServerLevel level, BlockPos mid, int half) {
        for (ChunkPos c : chunksAround(mid, half)) DungeonStructureGameTests.hold(level, c, 0);
    }

    static void releaseLand(ServerLevel level, BlockPos mid, int half) {
        for (ChunkPos c : chunksAround(mid, half)) DungeonStructureGameTests.release(level, c, 0);
    }

    static boolean landReady(ServerLevel level, BlockPos mid, int half) {
        for (ChunkPos c : chunksAround(mid, half)) if (!level.hasChunk(c.x, c.z) || !level.areEntitiesLoaded(c.toLong())) return false;
        return true;
    }

    /** No water or lava on top of any column round the middle (a far test's land may hold a pond): each such top block becomes stone. */
    static void dry(ServerLevel level, BlockPos mid, int half) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = mid.getX() - half; x <= mid.getX() + half; x++) {
            for (int z = mid.getZ() - half; z <= mid.getZ() + half; z++) {
                for (int k = 0; k < 8; k++) {
                    int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                    p.set(x, top - 1, z);
                    if (!(level.getBlockState(p).getBlock() instanceof LiquidBlock)) break;
                    level.setBlock(p, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
    }

    /** Every written cell of the copy is its page's (at the puzzle's spots, its block: the rule sets their states). */
    static void matchesPage(ServerLevel level, CopyPiece piece, DungeonFile f, CopyRecord record) {
        int n = 0;
        for (Map.Entry<BlockPos, Integer> e : piece.cells().entrySet()) {
            BlockState want = f.state(piece.rolls().palette(), e.getValue(), piece.rolls().turn());
            BlockState got = level.getBlockState(e.getKey());
            boolean spot = record.parts().isPuzzleSpot(e.getKey());
            check(spot ? got.getBlock() == want.getBlock() : got == want, "at " + e.getKey().toShortString() + " the page has " + want + " but the world " + got);
            n++;
        }
        check(n > 1000, "only " + n + " cells were checked");
    }

    static Map<BlockPos, BlockState> snapshot(ServerLevel level, BoundingBox b) {
        Map<BlockPos, BlockState> out = new HashMap<>();
        for (BlockPos p : BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) out.put(p.immutable(), level.getBlockState(p));
        return out;
    }

    static int diamondsLying(ServerLevel level, BoundingBox area) {
        int n = 0;
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, AABB.of(area).inflate(4))) if (e.getItem().is(Items.DIAMOND)) n += e.getItem().getCount();
        return n;
    }

    static int diamondsIn(ServerLevel level, BlockPos chest) {
        BlockEntity be = level.getBlockEntity(chest);
        if (!(be instanceof Container c)) return -1;
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(Items.DIAMOND)) n += c.getItem(i).getCount();
        return n;
    }

    // ---- the tests ---------------------------------------------------------------------------------------------------

    /**
     * D9, D538: a placement whose land is not loaded holds it with tickets and does nothing else; no chunk is loaded while
     * it takes a step. Once its land is loaded it checks the site, saves, writes and registers; a second job queued behind
     * it waits, untouched, until it is done (and is then cancelled while still waiting). Last, the copy is removed again.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public void a_placement_waits_for_its_land_loads_no_chunk_itself_and_runs_one_job_at_a_time(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        DungeonFile f = file(level);
        BlockPos mid = far(h, 300, 0);
        long seed = seedFor(f, r -> true);
        int surface = level.getChunkSource().getGenerator().getBaseHeight(mid.getX(), mid.getZ(), Heightmap.Types.WORLD_SURFACE_WG, level, level.getChunkSource().randomState());
        Placements q = Placements.detached();
        Placements.Job job = q.enqueue(level, FORM, seed, mid.getX(), mid.getZ(), surface, "dbl-test", null);
        Placements.Job behind = q.enqueue(level, FORM, seed, mid.getX(), mid.getZ() + 160, surface, "dbl-test", null);
        check(!Site.loaded(level, job.ring), "the far land was loaded before the test (another test holds it?)");
        LOADED_IN_STEP.clear();
        step(q, server);
        check(job.phase() == Placements.Phase.WAIT, "the job left its wait with its land not loaded: " + job.phase());
        check(LOADED_IN_STEP.isEmpty(), "chunks were loaded during the job's step: " + LOADED_IN_STEP);
        h.startSequence()
                .thenWaitUntil(() -> {
                    // the land is dried (no pond may refuse the site) once the job's tickets have loaded it, before its check
                    BoundingBox area = new BoundingBox(mid.getX() - half(f), job.ring.minY(), mid.getZ() - half(f), mid.getX() + half(f), job.ring.maxY(), mid.getZ() + half(f));
                    if (Site.loaded(level, area)) dry(level, mid, half(f));
                    LOADED_IN_STEP.clear();
                    step(q, server);
                    check(LOADED_IN_STEP.isEmpty(), "chunks were loaded during the job's step: " + LOADED_IN_STEP);
                    check(Site.loaded(level, job.ring), "the job's land is not loaded yet");
                    check(job.phase() != Placements.Phase.WAIT, "the job still waits");
                })
                .thenExecute(() -> {
                    check(job.phase() == Placements.Phase.SAVE, "after its wait the job is at " + job.phase() + " (refused?)");
                    check(behind.phase() == Placements.Phase.WAIT && behind.next() == 0, "the job behind moved: " + behind.phase());
                    check(!Site.loaded(level, behind.ring), "the job behind holds its land already");
                    while (q.queue().get(0) == job) {
                        step(q, server);
                        check(behind.phase() == Placements.Phase.WAIT && behind.next() == 0, "the job behind moved while the first ran: " + behind.phase());
                    }
                    check(LOADED_IN_STEP.isEmpty(), "chunks were loaded during the job's steps: " + LOADED_IN_STEP);
                    check(q.placed().size() == 1 && q.placed().get(0).copyId() >= 0, "the job placed " + q.placed());
                    check(q.cancel(server, behind.number), "the waiting job could not be cancelled");
                    check(q.queue().isEmpty(), "the queue is not empty after the cancel");
                    Placements.Placed p = q.placed().get(0);
                    q.enqueueRemoval(p, "dbl-test", null);
                    runAll(q, server);
                    check(CopyIndex.get(level).byId(p.copyId()) == null, "the removed copy is still registered");
                    q.releaseAll(server);
                })
                .thenSucceed();
    }

    /**
     * D531, D538: a placed copy is written exactly as its page draws it, with no write outside the box and its ring; it is
     * registered once, only after its last part is written (none of its parts is in the index before), its key named by its
     * form; its puzzle's first start is rolled; no part saves, writes or puts back more than 16,384 cells; its land is saved
     * in its own file; and {@code /dbl_dev seal}'s turn line reads the turn from the placement.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public void a_placed_copy_matches_its_page_writes_nothing_outside_its_ring_and_registers_once_at_the_end(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        DungeonFile f = file(level);
        int weights = -1;
        for (int i = 0; i < f.puzzles.size(); i++) if (Counterweights.ID.equals(f.puzzles.get(i).rule())) weights = i;
        int wanted = weights;
        check(wanted >= 0, "the form has no counterweights");
        long seed = seedFor(f, r -> r.puzzle() == wanted && r.turn() == 1);
        BlockPos mid = far(h, 301, 0);
        int half = half(f);
        holdLand(level, mid, half);
        h.startSequence()
                .thenWaitUntil(() -> check(landReady(level, mid, half), "the land is not loaded yet"))
                .thenExecute(() -> {
                    dry(level, mid, half);
                    Site site = Site.survey(level, FORM, seed, mid.getX(), mid.getZ(), List.of(), List.of());
                    check(!site.refused(), "the site is refused: " + site.notes);
                    BoundingBox ring = site.ring;
                    BoundingBox outer = new BoundingBox(ring.minX() - 1, ring.minY() - 1, ring.minZ() - 1, ring.maxX() + 1, ring.maxY(), ring.maxZ() + 1);
                    Map<BlockPos, BlockState> outside = new HashMap<>();
                    for (Map.Entry<BlockPos, BlockState> e : snapshot(level, outer).entrySet()) if (!ring.isInside(e.getKey())) outside.put(e.getKey(), e.getValue());
                    CopyPiece piece = site.piece();
                    CopyRecord record = piece.record(FORM.toString());
                    String key = record.key(level.dimension());
                    Placements q = Placements.detached();
                    Placements.Job job = q.enqueue(level, site, "dbl-test", null);
                    for (BoundingBox part : Placements.parts(job.ring)) {
                        check(part.getXSpan() * part.getYSpan() * part.getZSpan() <= Placements.CELLS_A_TICK, "a part holds more than 16,384 cells: " + part);
                    }
                    while (!q.queue().isEmpty()) {
                        boolean beforeRegister = job.phase() != Placements.Phase.REGISTER;
                        step(q, server);
                        if (beforeRegister && !q.queue().isEmpty()) check(CopyIndex.get(level).byKey(key) == null, "the copy was registered at " + job.phase() + " " + job.next());
                    }
                    check(LOADED_IN_STEP.isEmpty(), "chunks were loaded during the job's steps: " + LOADED_IN_STEP);
                    DungeonCopy copy = CopyIndex.get(level).byKey(key);
                    check(copy != null, "the copy was not registered under " + key);
                    check(q.placed().size() == 1 && q.placed().get(0).copyId() == copy.id() && q.placed().get(0).key().equals(key), "the placement's record is " + q.placed());
                    int withKey = 0;
                    for (DungeonCopy c : CopyIndex.get(level).all()) if (key.equals(CopyIndex.get(level).keyOf(c.id()))) withKey++;
                    check(withKey == 1, withKey + " copies are registered under its key");
                    check(copy.box().equals(site.box), "the registered box " + copy.box() + " is not the site's " + site.box);
                    check(CopyIndex.get(level).seal(copy.id()) != null, "the copy has no seal");
                    check(PuzzleRules.anyKeeps(level, copy.id()), "the puzzle rule keeps no start for the copy (its first start was not rolled)");
                    matchesPage(level, piece, f, record);
                    for (Map.Entry<BlockPos, BlockState> e : outside.entrySet()) {
                        check(level.getBlockState(e.getKey()) == e.getValue(), "outside the ring, " + e.getKey().toShortString() + " changed from " + e.getValue() + " to " + level.getBlockState(e.getKey()));
                    }
                    SavedLand land = SavedLand.get(server.overworld(), job.land);
                    check(land.partCount() == Placements.parts(job.ring).size(), "the land saved " + land.partCount() + " parts of " + Placements.parts(job.ring).size());
                    // the turn of a copy with no structure start comes from its placement (here the test's own queue is not the server's, so none)
                    check(com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonStructure.turnOf(level, key) == com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonStructure.TURN_UNKNOWN,
                            "a copy not in the server's placements still answered a turn");
                    q.enqueueRemoval(q.placed().get(0), "dbl-test", null);
                    runAll(q, server);
                    check(!PuzzleRules.anyKeeps(level, copy.id()), "the counterweights still keep the removed copy's start (D349)");
                    for (Map.Entry<BlockPos, BlockState> e : outside.entrySet()) {
                        check(level.getBlockState(e.getKey()) == e.getValue(), "outside the ring, " + e.getKey().toShortString() + " changed after removal");
                    }
                    releaseLand(level, mid, half);
                })
                .thenSucceed();
    }

    /**
     * D43, D382, D534, D536, D349: removing a placed copy puts back every cell of its box and ring as it was (a chest of the
     * land with its diamond, handed back once and never dropped; a water cell of the land the copy sealed, water again; a
     * log over the footprint the placement cleared, back), and forgets the copy: its index entry, its puzzle rule's saved
     * entry, its rail yard's cart, its guards and anything lying in its box. Its land file is emptied.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public void removing_a_placed_copy_puts_back_its_land_and_forgets_the_copy(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        DungeonFile f = file(level);
        int yard = -1;
        for (int i = 0; i < f.puzzles.size(); i++) if (RailYard.ID.equals(f.puzzles.get(i).rule())) yard = i;
        int wanted = yard;
        check(wanted >= 0, "the form has no rail yard");
        long seed = seedFor(f, r -> r.puzzle() == wanted);
        BlockPos mid = far(h, 303, 0);
        int half = half(f);
        holdLand(level, mid, half);
        h.startSequence()
                .thenWaitUntil(() -> check(landReady(level, mid, half), "the land is not loaded yet"))
                .thenExecute(() -> {
                    dry(level, mid, half);
                    Site site = Site.survey(level, FORM, seed, mid.getX(), mid.getZ(), List.of(), List.of());
                    check(!site.refused(), "the site is refused: " + site.notes);
                    BoundingBox box = site.box, ring = site.ring;
                    CopyPiece piece = site.piece();
                    Map<BlockPos, Integer> cells = piece.cells();
                    // the land's chest, on a cell the copy writes
                    BlockPos chest = null;
                    for (BlockPos p : cells.keySet()) {
                        if (p.getY() > box.minY() + 2 && p.getX() > box.minX() + 2 && p.getZ() > box.minZ() + 2) {
                            chest = p;
                            break;
                        }
                    }
                    check(chest != null, "no cell for the chest");
                    level.setBlock(chest, Blocks.CHEST.defaultBlockState(), Block.UPDATE_CLIENTS);
                    ((Container) level.getBlockEntity(chest)).setItem(0, new ItemStack(Items.DIAMOND, 3));
                    // the land's water, in a cell of the box or ring the copy does not write, beside an open cell of the copy
                    BlockPos water = null;
                    for (Map.Entry<BlockPos, Integer> e : cells.entrySet()) {
                        if (!f.open[e.getValue()]) continue;
                        for (Direction d : Direction.values()) {
                            BlockPos n = e.getKey().relative(d);
                            // under the ground, so it is no pond on the footprint (which the job's own check refuses)
                            if (ring.isInside(n) && !cells.containsKey(n) && n.getY() < level.getHeight(Heightmap.Types.MOTION_BLOCKING, n.getX(), n.getZ()) - 2) {
                                water = n;
                                break;
                            }
                        }
                        if (water != null) break;
                    }
                    check(water != null, "no cell of the land touches an open cell of the copy under the ground");
                    level.setBlock(water, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    // a log above the box, in the footprint
                    BlockPos log = new BlockPos(box.minX() + 1, ring.maxY() + 2, box.minZ() + 1);
                    level.setBlock(log, Blocks.OAK_LOG.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    BlockPos chestAt = chest, waterAt = water;
                    Map<BlockPos, BlockState> before = snapshot(level, ring);
                    BlockState logBefore = level.getBlockState(log);

                    Placements q = Placements.detached();
                    Placements.Job job = q.enqueue(level, site, "dbl-test", null);
                    runAll(q, server);
                    check(q.placed().size() == 1, "the copy was not placed (the job's check refused it?)");
                    check(diamondsLying(level, ring) == 0, "diamonds lie in the world after placing: " + diamondsLying(level, ring));
                    check(level.getBlockState(waterAt).getFluidState().isEmpty(), "the land's water at " + waterAt.toShortString() + " beside the copy was not sealed");
                    check(level.getBlockState(log).isAir(), "the log over the footprint was not cleared: " + level.getBlockState(log));
                    Placements.Placed placed = q.placed().get(0);
                    DungeonCopy copy = CopyIndex.get(level).byId(placed.copyId());
                    check(copy != null, "the copy is not registered");
                    int carts = level.getEntitiesOfClass(Entity.class, AABB.of(box).inflate(1), RailYard::isCart).size();
                    check(carts == 1, "the rail yard has " + carts + " carts after its first start");
                    // a guard of the copy, and an item lying in its box
                    List<BlockPos> spots = CopyIndex.get(level).guardSpots(copy.id());
                    Mob guard = null;
                    if (!spots.isEmpty()) {
                        List<Mob> spawned = Guards.spawn(level, CopyIndex.get(level), copy, 0);
                        guard = spawned.isEmpty() ? Guards.spawnOne(level, EntityType.HUSK, spots.get(0), copy.id(), 0) : spawned.get(0);
                    }
                    ItemEntity lying = new ItemEntity(level, box.getCenter().getX() + 0.5, box.getCenter().getY() + 0.5, box.getCenter().getZ() + 0.5, new ItemStack(Items.STICK));
                    level.addFreshEntity(lying);
                    Mob guardAt = guard;

                    Placements.Placed p = q.placed().get(0);
                    q.enqueueRemoval(p, "dbl-test", null);
                    runAll(q, server);
                    int changed = 0;
                    String first = null;
                    for (Map.Entry<BlockPos, BlockState> e : before.entrySet()) {
                        if (level.getBlockState(e.getKey()) != e.getValue()) {
                            if (first == null) first = e.getKey().toShortString() + ": " + e.getValue() + " is now " + level.getBlockState(e.getKey());
                            changed++;
                        }
                    }
                    check(changed == 0, changed + " cells of the box and ring were not put back; the first, " + first);
                    check(level.getBlockState(log) == logBefore, "the log over the footprint was not put back: " + level.getBlockState(log));
                    check(level.getBlockState(waterAt).is(Blocks.WATER), "the land's water was not put back");
                    check(diamondsIn(level, chestAt) == 3, "the land's chest holds " + diamondsIn(level, chestAt) + " diamonds, not 3");
                    check(diamondsLying(level, ring) == 0, "diamonds lie in the world after removal");
                    check(CopyIndex.get(level).byId(copy.id()) == null, "the copy is still registered");
                    check(!PuzzleRules.anyKeeps(level, copy.id()), "a puzzle rule still keeps the removed copy");
                    check(level.getEntitiesOfClass(Entity.class, AABB.of(box).inflate(1), RailYard::isCart).isEmpty(), "the rail yard's cart is still there (" + carts + " before)");
                    check(guardAt == null || guardAt.isRemoved(), "the copy's guard is still there");
                    check(lying.isRemoved(), "the item lying in the copy's box is still there");
                    check(q.placed().isEmpty(), "the placement is still listed");
                    check(SavedLand.get(server.overworld(), job.land).partCount() == 0, "the land file still holds its parts");
                    releaseLand(level, mid, half);
                })
                .thenSucceed();
    }

    /**
     * Restart-safety: a queue saved in the middle of writing and read back (as the server reads its saved data after a
     * restart, its tickets gone) adds its tickets again and finishes the same copy, matching its page; its land file reads
     * back the same parts; and the removal from the read-back queue puts the land back.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public void a_queue_read_back_in_the_middle_of_writing_finishes_the_same_copy(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        DungeonFile f = file(level);
        long seed = seedFor(f, r -> r.turn() == 2);
        BlockPos mid = far(h, 302, 0);
        int half = half(f);
        holdLand(level, mid, half);
        h.startSequence()
                .thenWaitUntil(() -> check(landReady(level, mid, half), "the land is not loaded yet"))
                .thenExecute(() -> {
                    dry(level, mid, half);
                    Site site = Site.survey(level, FORM, seed, mid.getX(), mid.getZ(), List.of(), List.of());
                    check(!site.refused(), "the site is refused: " + site.notes);
                    Map<BlockPos, BlockState> before = snapshot(level, site.ring);
                    Placements q = Placements.detached();
                    Placements.Job job = q.enqueue(level, site, "dbl-test", null);
                    int writes = Placements.parts(job.ring).size();
                    while (!(job.phase() == Placements.Phase.WRITE && job.next() == writes / 2)) step(q, server);
                    CompoundTag saved = q.save(new CompoundTag());
                    SavedLand land = SavedLand.get(server.overworld(), job.land);
                    SavedLand landBack = SavedLand.load(level, land.save(new CompoundTag()));
                    check(landBack.partCount() == land.partCount() && landBack.aboveCount() == land.aboveCount(), "the land file read back " + landBack.partCount() + " parts");
                    q.releaseAll(server);
                    Placements back = Placements.loadDetached(saved);
                    check(back.queue().size() == 1 && back.queue().get(0).phase() == Placements.Phase.WRITE && back.queue().get(0).next() == writes / 2,
                            "the queue read back holds " + back.queue());
                    runAll(back, server);
                    check(back.placed().size() == 1, "the queue read back placed " + back.placed());
                    CopyPiece piece = site.piece();
                    matchesPage(level, piece, f, piece.record(FORM.toString()));
                    back.enqueueRemoval(back.placed().get(0), "dbl-test", null);
                    runAll(back, server);
                    int changed = 0;
                    for (Map.Entry<BlockPos, BlockState> e : before.entrySet()) if (level.getBlockState(e.getKey()) != e.getValue()) changed++;
                    check(changed == 0, changed + " cells were not put back by the queue read back");
                    releaseLand(level, mid, half);
                })
                .thenSucceed();
    }

    /**
     * D533: a site is refused when its box does not fit the world's height, its ring crosses the world border, it overlaps
     * a registered copy or a copy being placed, water lies on its footprint, or a player stands inside it; with none of
     * these it is not refused. Nothing is written by a report.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public void a_site_is_refused_for_its_height_the_border_an_overlap_water_and_a_player_inside(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        DungeonFile f = file(level);
        long seed = seedFor(f, r -> true);
        BlockPos mid = far(h, 304, 0);
        int half = half(f);
        holdLand(level, mid, half);
        h.startSequence()
                .thenWaitUntil(() -> check(landReady(level, mid, half), "the land is not loaded yet"))
                .thenExecute(() -> {
                    dry(level, mid, half);
                    Site ok = Site.survey(level, FORM, seed, mid.getX(), mid.getZ(), List.of(), List.of());
                    check(!ok.refused(), "the plain site is refused: " + ok.notes);
                    Map<BlockPos, BlockState> before = snapshot(level, ok.ring);

                    Site high = Site.at(level, FORM, seed, mid.getX(), mid.getZ(), level.getMaxBuildHeight() - 2, List.of(), List.of());
                    check(high.has(Site.Kind.HEIGHT) && high.refused(), "a box reaching over the world's top is not refused: " + high.notes);
                    Site low = Site.at(level, FORM, seed, mid.getX(), mid.getZ(), level.getMinBuildHeight() + 1, List.of(), List.of());
                    check(low.has(Site.Kind.HEIGHT), "a box reaching under the world's floor is not refused: " + low.notes);

                    WorldBorder border = new WorldBorder();
                    check(Site.insideBorder(border, ok.ring), "the default border refuses the site");
                    border.setCenter(ok.ring.minX(), ok.ring.minZ());
                    border.setSize(20);
                    check(!Site.insideBorder(border, ok.ring), "a border through the ring does not refuse it");

                    DungeonCopy other = CopyIndex.get(level).register(new BoundingBox(ok.box.maxX(), ok.box.minY(), ok.box.maxZ(), ok.box.maxX() + 10, ok.box.minY() + 5,
                            ok.box.maxZ() + 10), false, List.of());
                    try {
                        Site over = Site.survey(level, FORM, seed, mid.getX(), mid.getZ(), List.of(), List.of());
                        check(over.has(Site.Kind.OVERLAP), "overlapping copy " + other.id() + " is not refused: " + over.notes);
                    } finally {
                        CopyIndex.get(level).remove(other.id());
                    }
                    Site busy = Site.survey(level, FORM, seed, mid.getX(), mid.getZ(), List.of(), List.of(ok.ring));
                    check(busy.has(Site.Kind.OVERLAP), "a site a job holds is not refused: " + busy.notes);

                    int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, ok.box.minX() + 2, ok.box.minZ() + 2);
                    BlockPos pond = new BlockPos(ok.box.minX() + 2, top, ok.box.minZ() + 2);
                    BlockState pondWas = level.getBlockState(pond);
                    level.setBlock(pond, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    try {
                        Site wet = Site.survey(level, FORM, seed, mid.getX(), mid.getZ(), List.of(), List.of());
                        check(wet.has(Site.Kind.FLUID), "water on the footprint is not refused: " + wet.notes);
                    } finally {
                        level.setBlock(pond, pondWas, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    }

                    ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
                    player.setPos(ok.box.getCenter().getX() + 0.5, ok.surface, ok.box.getCenter().getZ() + 0.5);
                    Site crowded = Site.survey(level, FORM, seed, mid.getX(), mid.getZ(), List.of(player), List.of());
                    check(crowded.has(Site.Kind.PLAYER), "a player inside is not refused: " + crowded.notes);
                    player.setPos(ok.ring.maxX() + 30, ok.surface, ok.ring.maxZ() + 30);
                    check(!Site.survey(level, FORM, seed, mid.getX(), mid.getZ(), List.of(player), List.of()).refused(), "a player outside refuses the site");

                    int changed = 0;
                    for (Map.Entry<BlockPos, BlockState> e : before.entrySet()) if (level.getBlockState(e.getKey()) != e.getValue()) changed++;
                    check(changed == 0, "the reports changed " + changed + " cells");
                    releaseLand(level, mid, half);
                })
                .thenSucceed();
    }

    /**
     * D533, D11: Shatter Totems within the steal radius plus 32 of the box, Region Guard's regions and claims over the ring,
     * a no-totem server and a corner's ground more than 12 blocks off the middle's are warned about (through stand-ins for
     * BSP-Core and BSP-Region Guard), and none of them refuses the site; a totem farther off is not named.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public void a_site_warns_of_totems_regions_a_no_totem_server_and_a_slope_and_none_refuses_it(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        DungeonFile f = file(level);
        long seed = seedFor(f, r -> true);
        BlockPos mid = far(h, 305, 0);
        int half = half(f);
        holdLand(level, mid, half);
        h.startSequence()
                .thenWaitUntil(() -> check(landReady(level, mid, half), "the land is not loaded yet"))
                .thenExecute(() -> {
                    dry(level, mid, half);
                    Site plain = Site.survey(level, FORM, seed, mid.getX(), mid.getZ(), List.of(), List.of());
                    check(!plain.refused(), "the plain site is refused: " + plain.notes);
                    BoundingBox box = plain.box;
                    // a pillar on one corner: its ground 20 blocks over the middle's surface
                    int cornerTop = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, box.minX(), box.minZ());
                    List<BlockPos> pillar = new ArrayList<>();
                    for (int y = cornerTop; y <= plain.surface + 20; y++) pillar.add(new BlockPos(box.minX(), y, box.minZ()));
                    Map<BlockPos, BlockState> pillarWas = new HashMap<>();
                    for (BlockPos p : pillar) {
                        pillarWas.put(p, level.getBlockState(p));
                        level.setBlock(p, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    }
                    BlockPos nearTotem = new BlockPos(box.maxX() + 16 + 30, box.minY() + 2, box.minZ() + 2);
                    BlockPos farTotem = new BlockPos(box.maxX() + 16 + 40, box.minY() + 2, box.minZ() + 2);
                    BspCore.setTotemCheckForTests((l, p, r) -> new BspCore.TotemNews(List.of(nearTotem, farTotem), 16, true, true));
                    RegionGuard.setOverlapCheckForTests((l, b) -> b.intersects(plain.ring) ? List.of("Spawn Town") : List.of());
                    try {
                        Site site = Site.survey(level, FORM, seed, mid.getX(), mid.getZ(), List.of(), List.of());
                        check(!site.refused(), "the warnings refused the site: " + site.notes);
                        check(site.has(Site.Kind.TOTEM), "the totem within 48 blocks is not warned about: " + site.notes);
                        Object counted = null;
                        for (Site.Note n : site.notes) {
                            if (n.kind() == Site.Kind.TOTEM && n.text().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t) counted = t.getArgs()[0];
                        }
                        check(Integer.valueOf(1).equals(counted), "the totem line counts " + counted + " totems, not the near one only");
                        check(site.has(Site.Kind.NO_TOTEM_SERVER), "the no-totem server is not warned about: " + site.notes);
                        check(site.has(Site.Kind.REGION), "the region is not warned about: " + site.notes);
                        check(site.has(Site.Kind.SLOPE), "the corner 20 blocks up is not warned about: " + site.notes);
                    } finally {
                        BspCore.setTotemCheckForTests(null);
                        RegionGuard.setOverlapCheckForTests(null);
                        for (Map.Entry<BlockPos, BlockState> e : pillarWas.entrySet()) level.setBlock(e.getKey(), e.getValue(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    }
                    releaseLand(level, mid, half);
                })
                .thenSucceed();
    }

    /**
     * D536, D532, D535, D538: only copies this placed can be removed (a copy registered any other way is not listed); a
     * report waits for its confirm 60 seconds and no longer; with no form named, the sizes come up a third each and the
     * designs of a size alike; and a box's parts cover it exactly once, none over 16,384 cells.
     */
    @GameTest(template = EMPTY)
    public void only_placed_copies_are_removable_a_report_waits_a_minute_and_the_roll_and_parts_are_fair(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Placements q = Placements.detached();
        DungeonCopy natural = CopyIndex.get(level).register("dbl-test|" + FORM + "|0,0,0|1", new BoundingBox(9000, 0, 9000, 9010, 10, 9010), false, List.of(), null,
                List.of(), com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyParts.NONE, List.of());
        try {
            check(q.placedCopy(level, natural.id()) == null, "a copy registered by a structure counts as placed");
            check(q.placedAt(level, new BlockPos(9005, 5, 9005)) == null, "a copy registered by a structure counts as placed where it stands");
        } finally {
            CopyIndex.get(level).remove(natural.id());
        }

        PlaceCommands.Pending p = new PlaceCommands.Pending(null, null, level.dimension(), 1000);
        check(p.fresh(1000 + PlaceCommands.CONFIRM_TICKS), "a confirm after exactly 60 seconds is refused");
        check(!p.fresh(1000 + PlaceCommands.CONFIRM_TICKS + 1), "a confirm after more than 60 seconds is taken");

        Map<String, ResourceLocation> forms = PlaceCommands.formNames(level, "carvers_deep");
        check(forms.size() == 9, "the Carvers' Deep has " + forms.size() + " forms: " + forms.keySet());
        Map<ResourceLocation, Integer> count = new HashMap<>();
        Map<Character, Integer> sizes = new HashMap<>();
        RandomSource random = RandomSource.create(5);
        int n = 30_000;
        for (int i = 0; i < n; i++) count.merge(PlaceCommands.rollForm(forms, random), 1, Integer::sum);
        for (Map.Entry<String, ResourceLocation> e : forms.entrySet()) {
            int c = count.getOrDefault(e.getValue(), 0);
            sizes.merge(e.getKey().charAt(e.getKey().length() - 1), c, Integer::sum);
            check(Math.abs(c / (double) n - 1 / 9.0) < 0.012, "the form " + e.getKey() + " came up " + c + " times in " + n);
        }
        for (Map.Entry<Character, Integer> e : sizes.entrySet()) check(Math.abs(e.getValue() / (double) n - 1 / 3.0) < 0.015, "size " + e.getKey() + " came up " + e.getValue() + " times");

        BoundingBox box = new BoundingBox(-37, -20, 5, 41, 101, 77);
        Set<BlockPos> seen = new HashSet<>();
        long cells = 0;
        for (BoundingBox part : Placements.parts(box)) {
            long v = (long) part.getXSpan() * part.getYSpan() * part.getZSpan();
            check(v <= Placements.CELLS_A_TICK, "a part holds " + v + " cells");
            check(part.minX() >> 4 == part.maxX() >> 4 && part.minZ() >> 4 == part.maxZ() >> 4, "a part crosses a chunk's edge: " + part);
            for (BlockPos c : BlockPos.betweenClosed(part.minX(), part.minY(), part.minZ(), part.maxX(), part.maxY(), part.maxZ())) {
                check(box.isInside(c) && seen.add(c.immutable()), "the parts cover " + c + " twice or outside the box");
            }
            cells += v;
        }
        check(cells == (long) box.getXSpan() * box.getYSpan() * box.getZSpan(), "the parts cover " + cells + " cells of the box's " + box.getXSpan() * box.getYSpan() * box.getZSpan());
        h.succeed();
    }

    /**
     * D541, D539: while a placement writes, it stops for as long as a player stands in its box or ring (no part written)
     * and tells its starter once per pause, then goes on; the copy is finished whole. A removal whose land holds a player is
     * refused, the copy and its land left as they are; with no one inside it runs.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public void a_placement_pauses_while_a_player_stands_inside_and_a_removal_with_a_player_inside_is_refused(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        DungeonFile f = file(level);
        long seed = seedFor(f, r -> r.turn() == 3);
        BlockPos mid = far(h, 306, 0);
        int half = half(f);
        holdLand(level, mid, half);
        h.startSequence()
                .thenWaitUntil(() -> check(landReady(level, mid, half), "the land is not loaded yet"))
                .thenExecute(() -> {
                    dry(level, mid, half);
                    Site site = Site.survey(level, FORM, seed, mid.getX(), mid.getZ(), List.of(), List.of());
                    check(!site.refused(), "the site is refused: " + site.notes);
                    List<ServerPlayer> who = new ArrayList<>();
                    ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
                    player.setPos(site.box.getCenter().getX() + 0.5, site.surface, site.box.getCenter().getZ() + 0.5);
                    check(Placements.playerInside(List.of(player), site.ring) != null, "a player in the box is not seen inside");
                    ServerPlayer outside = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
                    outside.setPos(site.ring.maxX() + 3, site.surface, site.ring.maxZ() + 3);
                    check(Placements.playerInside(List.of(outside), site.ring) == null, "a player outside the ring is seen inside");
                    Placements q = Placements.detached();
                    q.setPlayersForTests(l -> who);
                    Placements.Job job = q.enqueue(level, site, "dbl-test", null);
                    while (job.phase() != Placements.Phase.WRITE) step(q, server);
                    for (int k = 0; k < 3; k++) step(q, server);
                    int at = job.next();
                    who.add(player);
                    for (int k = 0; k < 5; k++) step(q, server);
                    check(job.phase() == Placements.Phase.WRITE && job.next() == at, "the job wrote with a player inside: part " + job.next() + ", was " + at);
                    check(q.pauses(job.number) == 1, "the starter was told " + q.pauses(job.number) + " times of one pause");
                    who.clear();
                    step(q, server);
                    check(job.next() == at + 1, "the job did not go on once no one was inside");
                    who.add(player);
                    step(q, server);
                    step(q, server);
                    check(job.next() == at + 1 && q.pauses(job.number) == 2, "a second pause: part " + job.next() + ", told " + q.pauses(job.number) + " times");
                    who.clear();
                    runAll(q, server);
                    check(q.placed().size() == 1, "the copy was not placed after its pauses");
                    CopyPiece piece = site.piece();
                    matchesPage(level, piece, f, piece.record(FORM.toString()));
                    Placements.Placed placed = q.placed().get(0);

                    who.add(player);
                    q.enqueueRemoval(placed, "dbl-test", null);
                    runAll(q, server);
                    check(q.placed().size() == 1 && CopyIndex.get(level).byId(placed.copyId()) != null, "the copy was removed with a player inside");
                    matchesPage(level, piece, f, piece.record(FORM.toString()));
                    who.clear();
                    q.enqueueRemoval(placed, "dbl-test", null);
                    runAll(q, server);
                    check(q.placed().isEmpty() && CopyIndex.get(level).byId(placed.copyId()) == null, "the copy was not removed with no one inside");
                    releaseLand(level, mid, half);
                })
                .thenSucceed();
    }

    /**
     * D540: a guard whose copy has been removed never joins the world again, loaded or added (a removal could not reach it
     * where its chunk was not loaded); a guard of a copy still known, and any unmarked creature, joins as before.
     */
    @GameTest(template = EMPTY)
    public void a_guard_of_a_removed_copy_never_joins_the_world(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        CopyIndex index = CopyIndex.get(level);
        BoundingBox box = new BoundingBox(h.absolutePos(BlockPos.ZERO).getX(), h.absolutePos(BlockPos.ZERO).getY(), h.absolutePos(BlockPos.ZERO).getZ(),
                h.absolutePos(new BlockPos(9, 5, 9)).getX(), h.absolutePos(new BlockPos(9, 5, 9)).getY(), h.absolutePos(new BlockPos(9, 5, 9)).getZ());
        DungeonCopy gone = index.register(box, false, List.of());
        DungeonCopy kept = index.register(new BoundingBox(box.minX(), box.minY() + 40, box.minZ(), box.maxX(), box.maxY() + 40, box.maxZ()), false, List.of());
        BlockPos at = h.absolutePos(new BlockPos(5, 1, 5));
        try {
            Mob guard = Guards.spawnOne(level, EntityType.HUSK, at, gone.id(), 0);
            check(guard != null, "a guard of a known copy was refused");
            CompoundTag saved = new CompoundTag();
            check(guard.save(saved), "the guard could not be saved");
            guard.discard();
            index.remove(gone.id());
            Entity back = EntityType.loadEntityRecursive(saved, level, e -> e);
            check(back != null && Guards.markOf(back) != null && Guards.markOf(back).copy() == gone.id(), "the saved guard read back without its mark");
            check(!level.addFreshEntity(back), "a guard of the removed copy joined the world");
            check(Guards.spawnOne(level, EntityType.HUSK, at, gone.id(), 0) == null, "a new guard of the removed copy joined the world");
            Mob live = Guards.spawnOne(level, EntityType.HUSK, at, kept.id(), 0);
            check(live != null && !live.isRemoved(), "a guard of a copy still known was refused");
            live.discard();
            Entity plain = EntityType.HUSK.create(level);
            plain.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            check(level.addFreshEntity(plain), "an unmarked husk was refused");
            plain.discard();
        } finally {
            index.remove(gone.id());
            index.remove(kept.id());
        }
        h.succeed();
    }
}
