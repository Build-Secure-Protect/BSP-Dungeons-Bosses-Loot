package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.api.BspDungeons;
import com.mrgregles.bsp_dungeons_bosses_loot.api.DungeonPlacements;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.place.Airlock;
import com.mrgregles.bsp_dungeons_bosses_loot.place.Placements;
import com.mrgregles.bsp_dungeons_bosses_loot.place.Site;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyPiece;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRecord;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRolls;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonFile;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.Turn;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.far;

/**
 * Placing a dungeon copy under water or lava (DBL-5a3, D547 to D551): the site report ({@link Site}), the job's wider land
 * and its airlock step ({@link Placements}), the seal with the copy's own stone ({@link CopyPiece#underFluid}) and the
 * moon-pool airlock ({@link Airlock}). Each test floods far land of its own (slots 309 to 312) as a lake or a lava sea
 * and drives a queue of its own, in the placement batch.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class UnderFluidGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final String BATCH = "dbl_placement_far";
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    static ResourceLocation form(String name) {
        return new ResourceLocation(BspDungeonsBossesLoot.MODID, "carvers_deep_" + name);
    }

    static DungeonFile file(ServerLevel level, ResourceLocation form) {
        DungeonFile f = Site.fileOf(level, form);
        check(f != null, "the form " + form + " does not read");
        return f;
    }

    /** How far round the middle the test floods: past the largest turned footprint, its ring and any airlock. */
    static int reach(DungeonFile f) {
        return Math.max(f.sizeX, f.sizeZ) / 2 + 22;
    }

    static void hold(ServerLevel level, BlockPos mid, int half) {
        // distance 2: the land's blocks tick, so a fluid set flowing below really flows
        for (ChunkPos c : PlacementGameTests.chunksAround(mid, half)) DungeonStructureGameTests.hold(level, c, 2);
    }

    static void release(ServerLevel level, BlockPos mid, int half) {
        for (ChunkPos c : PlacementGameTests.chunksAround(mid, half)) DungeonStructureGameTests.release(level, c, 2);
    }

    /**
     * Makes a lake (or a lava sea) round the middle: a flat bed of stone at {@code bed - 1}, {@code fluid} from {@code bed} up
     * {@code depth} cells, and nothing above it. Written quietly: nothing flows until a test makes it.
     */
    static void flood(ServerLevel level, BlockPos mid, int half, int bed, int depth, Fluid fluid) {
        BlockState source = fluid.defaultFluidState().createLegacyBlock();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = mid.getX() - half; x <= mid.getX() + half; x++) {
            for (int z = mid.getZ() - half; z <= mid.getZ() + half; z++) {
                int top = Math.max(level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), bed + depth);
                level.setBlock(p.set(x, bed - 1, z), Blocks.STONE.defaultBlockState(), QUIET);
                for (int y = bed; y < bed + depth; y++) level.setBlock(p.set(x, y, z), source, QUIET);
                for (int y = bed + depth; y <= top; y++) level.setBlock(p.set(x, y, z), Blocks.AIR.defaultBlockState(), QUIET);
            }
        }
    }

    /**
     * D590: the land's own fluids round the site from {@code low} up to the bed (an aquifer, or water or lava a kept test
     * world's earlier runs left there) set to stone, a waterlogged block dried, so the only fluid that can reach the copy is
     * the one the test floods it with. Only land the test holds is touched.
     */
    static void dryLand(ServerLevel level, BlockPos mid, int half, int low, int bed) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = mid.getX() - half; x <= mid.getX() + half; x++) {
            for (int z = mid.getZ() - half; z <= mid.getZ() + half; z++) {
                for (int y = Math.max(low, level.getMinBuildHeight()); y < bed; y++) {
                    BlockState st = level.getBlockState(p.set(x, y, z));
                    if (st.getFluidState().isEmpty()) continue;
                    if (st.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED)) {
                        level.setBlock(p, st.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, false), QUIET);
                    } else {
                        level.setBlock(p, Blocks.STONE.defaultBlockState(), QUIET);
                    }
                }
            }
        }
    }

    /** The depth of fluid that covers the copy's box on {@code bed}, with some over it. */
    static int depth(DungeonFile f) {
        return f.sizeY - f.originY + 8;
    }

    /** Whether the page leaves the copy's cell at {@code index} without any fluid (all but its own lava). */
    static boolean dryCell(DungeonFile f, CopyRolls rolls, int index) {
        return f.state(rolls.palette(), index, rolls.turn()).getFluidState().isEmpty();
    }

    /**
     * Nothing of {@code fluid} stands in the copy or the airlock's room: every cell the page draws dry holds none, the room's
     * air and its door are dry, and the trapdoor holds none.
     */
    static void dry(ServerLevel level, CopyPiece piece, DungeonFile f, Airlock.Spot spot) {
        int n = 0;
        for (Map.Entry<BlockPos, Integer> e : piece.cells().entrySet()) {
            if (!dryCell(f, piece.rolls(), e.getValue())) continue;
            FluidState got = level.getFluidState(e.getKey());
            check(got.isEmpty(), "the copy's cell " + e.getKey().toShortString() + " holds " + got.getType() + " (" + level.getBlockState(e.getKey()) + ")");
            n++;
        }
        check(n > 1000, "only " + n + " of the copy's cells were looked at");
        for (BlockPos p : Airlock.room(spot)) check(level.getFluidState(p).isEmpty(), "the airlock's room holds a fluid at " + p.toShortString());
    }

    /** Sets every fluid cell of {@code box} to flow on its next tick, as a block update beside it would. */
    static int stir(ServerLevel level, BoundingBox box) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            FluidState s = level.getFluidState(p);
            if (s.isEmpty()) continue;
            level.scheduleTick(p.immutable(), s.getType(), 1);
            n++;
        }
        return n;
    }

    /** The airlock as the test expects it: its door, trapdoor, pool, lantern, room, the opening and the way from it to the pool. */
    static void airlockStands(ServerLevel level, Site site, Fluid fluid) {
        Airlock.Spot s = site.airlock;
        BlockState lower = level.getBlockState(s.door()), upper = level.getBlockState(s.door().above());
        check(lower.is(Blocks.CRIMSON_DOOR) && lower.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER && !lower.getValue(DoorBlock.OPEN), "the door's lower half is " + lower);
        check(upper.is(Blocks.CRIMSON_DOOR) && upper.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER, "the door's upper half is " + upper);
        BlockState hatch = level.getBlockState(Airlock.hatch(s));
        check(hatch.is(Blocks.CRIMSON_TRAPDOOR) && !hatch.getValue(TrapDoorBlock.OPEN), "the pool's trapdoor is " + hatch);
        check(level.getFluidState(Airlock.pool(s)).getType().isSame(fluid) && level.getFluidState(Airlock.pool(s)).isSource(), "the pool holds " + level.getBlockState(Airlock.pool(s)));
        check(level.getBlockState(Airlock.lantern(s)).is(Blocks.SEA_LANTERN), "the roof's lantern is " + level.getBlockState(Airlock.lantern(s)));
        for (BlockPos p : Airlock.room(s)) {
            if (p.equals(s.door()) || p.equals(s.door().above()) || p.equals(Airlock.hatch(s))) continue;
            check(level.getBlockState(p).isAir(), "the airlock's room holds " + level.getBlockState(p) + " at " + p.toShortString());
        }
        BlockPos opening = Airlock.opening(s, site.wellTop);
        check(level.getFluidState(opening).getType().isSame(fluid), "the well opens into " + level.getBlockState(opening));
        // from the opening, down through the well and along the way, to the pool: all of the fluid
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>(List.of(opening.below()));
        Set<BlockPos> way = Airlock.flooded(s, site.wellTop);
        while (!todo.isEmpty()) {
            BlockPos p = todo.poll();
            if (!way.contains(p) || !seen.add(p)) continue;
            check(level.getFluidState(p).getType().isSame(fluid), "the flooded way holds " + level.getBlockState(p) + " at " + p.toShortString());
            for (Direction d : Direction.values()) todo.add(p.relative(d));
        }
        check(seen.contains(Airlock.pool(s)), "the way from the well does not reach the pool");
        // every face of the room and the way is shut: the room's air meets only the room, the copy, stone, the door or the pool
        for (BlockPos p : Airlock.room(s)) {
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                FluidState f = level.getFluidState(n);
                check(f.isEmpty() || n.equals(Airlock.pool(s)), "the airlock's room meets " + level.getBlockState(n) + " at " + n.toShortString());
            }
        }
    }

    /** From the airlock's room, through its door, a player walks to the copy's entrance (each step two cells free). */
    static void walksIn(ServerLevel level, Airlock.Spot s, BlockPos entrance) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>(List.of(Airlock.at(s, 1, 0, 0)));
        int y = s.door().getY();
        while (!todo.isEmpty()) {
            BlockPos p = todo.poll();
            if (Math.abs(p.getX() - s.door().getX()) > 24 || Math.abs(p.getZ() - s.door().getZ()) > 24 || !seen.add(p)) continue;
            if (p.equals(entrance)) return;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos n = p.relative(d);
                if (n.getY() == y && passable(level, n) && passable(level, n.above())) todo.add(n);
            }
        }
        throw new AssertionError("no walk from the airlock's room to the entrance " + entrance.toShortString() + " (" + seen.size() + " cells reached)");
    }

    static boolean passable(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.getBlock() instanceof DoorBlock || s.getCollisionShape(level, p).isEmpty() || !s.isCollisionShapeFullBlock(level, p);
    }

    /** Places {@code form} rolled from {@code seed} under the flooded land at {@code mid}, checks it, stirs the fluid, checks again and removes it. */
    static void placeUnder(GameTestHelper h, ResourceLocation form, long seed, BlockPos mid, Fluid fluid, boolean readBack, int stirTicks) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        DungeonFile f = file(level, form);
        int half = reach(f);
        hold(level, mid, half + 2);
        int[] bed = new int[1];
        Site[] site = new Site[1];
        Map<BlockPos, BlockState>[] before = new Map[1];
        Placements[] q = new Placements[1];
        h.startSequence()
                .thenWaitUntil(() -> check(PlacementGameTests.landReady(level, mid, half + 2), "the land is not loaded yet"))
                .thenExecute(() -> {
                    bed[0] = level.getChunkSource().getGenerator().getBaseHeight(mid.getX(), mid.getZ(), Heightmap.Types.WORLD_SURFACE_WG, level, level.getChunkSource().randomState());
                    dryLand(level, mid, half + 2, bed[0] - f.originY - 8, bed[0]);
                    flood(level, mid, half, bed[0], depth(f), fluid);
                    Site s = Site.survey(level, form, seed, mid.getX(), mid.getZ(), List.of(), List.of());
                    site[0] = s;
                    check(!s.refused(), "the site under " + fluid + " is refused: " + s.notes);
                    check(s.under != null && s.under.isSame(fluid), "the site is not under " + fluid + ": " + s.under);
                    check(s.surface == bed[0], "the copy stands at " + s.surface + ", not on the bed at " + bed[0]);
                    check(s.has(Site.Kind.UNDER), "the report does not say the copy goes under the fluid: " + s.notes);
                    check(s.has(Site.Kind.LAVA) == fluid.isSame(Fluids.LAVA), "the fire resistance warning is wrong: " + s.notes);
                    check(s.airlock != null && s.wellTop != Airlock.NO_WELL, "no airlock: " + s.notes);
                    BoundingBox reach = Airlock.reach(s.airlock);
                    check(s.ring.isInside(new BlockPos(reach.minX(), reach.minY(), reach.minZ())) && s.ring.isInside(new BlockPos(reach.maxX(), reach.maxY(), reach.maxZ())),
                            "the ring " + s.ring + " does not hold the airlock's reach " + reach);
                    // queued by the numbers alone, as the api queues it: the job widens its own land once it reads the site
                    q[0] = Placements.detached();
                    Placements.Job job = q[0].enqueue(level, form, seed, mid.getX(), mid.getZ(), s.surface, "dbl-test", null);
                    check(!job.ring.equals(s.ring), "the job's ring is the airlock's already before it read the site");
                    for (int i = 0; i < 20 && job.phase() == Placements.Phase.WAIT; i++) PlacementGameTests.step(q[0], server);
                    check(job.phase() == Placements.Phase.SAVE, "the job is at " + job.phase() + " after its wait (refused?)");
                    // the land as it stands once the job holds it, before it saves or writes anything (holding land lets the game
                    // finish its own work on new chunks, such as reshaping a plant)
                    before[0] = PlacementGameTests.snapshot(level, new BoundingBox(s.ring.minX() - 1, s.ring.minY(), s.ring.minZ() - 1, s.ring.maxX() + 1, s.ring.maxY(), s.ring.maxZ() + 1));
                    check(job.ring.equals(s.ring), "the job's ring " + job.ring + " is not the site's " + s.ring);
                    check(job.under() != null && job.under().isSame(fluid) && s.airlock.equals(job.airlock()), "the job does not hold the airlock: " + job.airlock());
                    if (readBack) {
                        for (int i = 0; i < 50_000 && !q[0].queue().isEmpty() && job.phase() != Placements.Phase.AIRLOCK; i++) PlacementGameTests.step(q[0], server);
                        check(job.phase() == Placements.Phase.AIRLOCK && !q[0].queue().isEmpty(), "the job never came to its airlock step: " + job.phase());
                        check(level.getBlockState(Airlock.hatch(s.airlock)).isAir() || !level.getBlockState(Airlock.hatch(s.airlock)).is(Blocks.CRIMSON_TRAPDOOR),
                                "the airlock stands before its step");
                        q[0].releaseAll(server);
                        CompoundTag saved = q[0].save(new CompoundTag());
                        q[0] = Placements.loadDetached(saved);
                        check(q[0].queue().size() == 1 && q[0].queue().get(0).phase() == Placements.Phase.AIRLOCK && s.airlock.equals(q[0].queue().get(0).airlock()),
                                "the queue read back does not hold the job at its airlock: " + q[0].queue());
                    }
                    PlacementGameTests.runAll(q[0], server);
                    check(q[0].placed().size() == 1 && q[0].placed().get(0).copyId() >= 0, "the job placed " + q[0].placed());
                    CopyPiece piece = s.piece();
                    CopyRecord record = piece.record(form.toString());
                    PlacementGameTests.matchesPage(level, piece, f, record);
                    airlockStands(level, s, fluid);
                    walksIn(level, s.airlock, record.entrance());
                    // every cell the seal closed is the copy's own stone, or a sea lantern in a roof (D548)
                    Airlock.Copy copy = Airlock.copyOf(piece, f);
                    Map<BlockPos, BlockState> lock = Airlock.cells(s.airlock, s.wellTop, fluid, Airlock.stone(f, piece.rolls()), copy);
                    BlockState stone = Airlock.stone(f, piece.rolls());
                    int sealed = 0, lanterns = 0;
                    for (Map.Entry<BlockPos, BlockState> e : before[0].entrySet()) {
                        BlockPos p = e.getKey();
                        if (copy.has(p) || lock.containsKey(p) || !s.ring.isInside(p)) {
                            continue;
                        }
                        BlockState now = level.getBlockState(p);
                        if (now == e.getValue()) continue;
                        // a plant the placement clears from the footprint (D534) is gone; nothing else changes but the sealed fluid
                        if (Placements.clears(e.getValue()) && now.isAir()) continue;
                        // a plant of the land redrawn by the game, still holding the same water (a kelp stalk become its head)
                        if (!e.getValue().getFluidState().isEmpty() && now.getFluidState().getType().isSame(e.getValue().getFluidState().getType())
                                && !(now.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock)) continue;
                        // a spawner of the land (a monster room) inside the box is taken away (D20)
                        if (e.getValue().getBlock() instanceof net.minecraft.world.level.block.SpawnerBlock && now.isAir() && s.box.isInside(p)) continue;
                        // a waterlogged block of the land beside the copy keeps its block and loses its water (D371)
                        if (e.getValue().hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED)
                                && now == e.getValue().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, false)) continue;
                        check(!e.getValue().getFluidState().isEmpty() && (now == stone || now.is(Blocks.SEA_LANTERN)),
                                "at " + p.toShortString() + " the land's " + e.getValue() + " became " + now + " (not the copy's stone " + stone + ")");
                        if (now.is(Blocks.SEA_LANTERN)) {
                            lanterns++;
                            check(copy.isOpen(p.below()), "a sea lantern at " + p.toShortString() + " is not in a roof");
                        }
                        sealed++;
                    }
                    check(sealed > 50, "only " + sealed + " cells of the fluid were sealed");
                    check(lanterns > 0, "no roof over the copy's open cells has a sea lantern");
                    for (Map.Entry<BlockPos, BlockState> e : before[0].entrySet()) {
                        if (!s.ring.isInside(e.getKey())) check(level.getBlockState(e.getKey()) == e.getValue(), "outside the ring, " + e.getKey().toShortString() + " changed");
                    }
                    dry(level, piece, f, s.airlock);
                    int stirred = stir(level, s.ring);
                    check(stirred > 100, "only " + stirred + " fluid cells to stir");
                })
                .thenIdle(stirTicks)
                .thenExecute(() -> {
                    // the fluid has flowed wherever it could: still nothing in the copy or the room
                    Site s = site[0];
                    CopyPiece piece = s.piece();
                    dry(level, piece, f, s.airlock);
                    airlockStands(level, s, fluid);
                    q[0].enqueueRemoval(q[0].placed().get(0), "dbl-test", null);
                    int copyId = q[0].placed().get(0).copyId();
                    PlacementGameTests.runAll(q[0], server);
                    check(CopyIndex.get(level).byId(copyId) == null, "the removed copy is still registered");
                    int changed = 0;
                    String first = "";
                    for (Map.Entry<BlockPos, BlockState> e : before[0].entrySet()) {
                        // the ring only: the stirred land's own fluids may have flowed past it, which no placement puts back
                        if (s.ring.isInside(e.getKey()) && level.getBlockState(e.getKey()) != e.getValue()) {
                            if (changed++ == 0) first = e.getKey().toShortString() + " " + e.getValue() + " -> " + level.getBlockState(e.getKey());
                        }
                    }
                    check(changed == 0, changed + " cells were not put back (first: " + first + ")");
                    q[0].releaseAll(server);
                    release(level, mid, half + 2);
                })
                .thenSucceed();
    }

    // ---- the tests ---------------------------------------------------------------------------------------------------

    /**
     * D547, D548, D549, D551: an Open Pit placed in a lake stands on the bed, exactly as its page draws it; the land's water
     * beside it is sealed with its own stone, a sea lantern in its roofs; its airlock stands at the entrance (a crimson
     * door, a dry room, a trapdoor over a pool whose flooded way runs under the floor to a well open to the lake), and a
     * player walks from the room to the entrance. The job, queued by the numbers alone, widens its land to hold the
     * airlock. With every water cell round it set flowing, after 60 ticks nothing of it stands in the copy or the room.
     * Removing it puts back every cell of the land and the airlock's.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public void a_copy_placed_in_a_lake_stands_on_the_bed_stays_dry_and_has_an_airlock_at_its_entrance(GameTestHelper h) {
        DungeonFile f = file(h.getLevel(), form("1s"));
        placeUnder(h, form("1s"), PlacementGameTests.seedFor(f, r -> r.turn() == 0), far(h, 309, 0), Fluids.WATER, false, 60);
    }

    /**
     * D547, D550: a Slanted Mine turned a quarter, placed under a lava sea, has the same airlock with a lava pool; the
     * report warns that reaching it needs fire resistance. A queue read back from its save just before the airlock step
     * writes the same airlock. With every lava cell round it set flowing, after 200 ticks nothing of it stands in the copy
     * or the room. Removing it puts back every cell.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1600)
    public void a_turned_copy_placed_under_lava_has_the_same_airlock_and_a_queue_read_back_writes_it(GameTestHelper h) {
        DungeonFile f = file(h.getLevel(), form("2s"));
        placeUnder(h, form("2s"), PlacementGameTests.seedFor(f, r -> r.turn() == 1), far(h, 310, 0), Fluids.LAVA, true, 200);
    }

    /**
     * D549, D551: under water, a site is refused where water lies on only part of the footprint, where water and lava both
     * lie on it, where the form's airlock fits nowhere at its entrance (the Workshop Terraces: their entrance opens over
     * their own pit), and where the well meets no water within its reach; the api's report names the codes. No report
     * changes a cell.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public void a_site_under_fluid_is_refused_for_part_cover_both_fluids_no_airlock_and_a_blocked_well(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ResourceLocation open = form("1s"), terraces = form("3s");
        DungeonFile f = file(level, open), t = file(level, terraces);
        long seed = PlacementGameTests.seedFor(f, r -> r.turn() == 0);
        long tSeed = PlacementGameTests.seedFor(t, r -> true);
        BlockPos mid = far(h, 311, 0);
        int half = Math.max(reach(f), reach(t));
        hold(level, mid, half + 2);
        h.startSequence()
                .thenWaitUntil(() -> check(PlacementGameTests.landReady(level, mid, half + 2), "the land is not loaded yet"))
                .thenExecute(() -> {
                    int bed = level.getChunkSource().getGenerator().getBaseHeight(mid.getX(), mid.getZ(), Heightmap.Types.WORLD_SURFACE_WG, level, level.getChunkSource().randomState());
                    flood(level, mid, half, bed, Math.max(depth(f), depth(t)), Fluids.WATER);
                    Site ok = Site.survey(level, open, seed, mid.getX(), mid.getZ(), List.of(), List.of());
                    check(!ok.refused() && ok.under != null && ok.has(Site.Kind.UNDER), "the lake's site is refused or not under water: " + ok.notes);
                    Map<BlockPos, BlockState> before = PlacementGameTests.snapshot(level, ok.ring);

                    DungeonPlacements.SiteReport api = BspDungeons.placements().report(level, "carvers_deep", "1s", mid.getX(), mid.getZ());
                    boolean under = false;
                    for (DungeonPlacements.Line l : api.lines()) if (l.code().equals("UNDER") && !l.refuses()) under = true;
                    check(under && api.surface() == bed, "the api's report does not say UNDER on the bed: " + api.lines() + " at " + api.surface());

                    Site terraced = Site.survey(level, terraces, tSeed, mid.getX(), mid.getZ(), List.of(), List.of());
                    check(terraced.has(Site.Kind.AIRLOCK) && terraced.refused() && terraced.airlock == null, "the Workshop Terraces under water are not refused for their airlock: " + terraced.notes);

                    // the well's column, stopped with stone to past its reach: no water to open into
                    List<BlockPos> stopped = new java.util.ArrayList<>();
                    for (int dy = -1; dy <= Airlock.WELL_MOST + 1; dy++) stopped.add(Airlock.at(ok.airlock, 6, 0, dy));
                    Map<BlockPos, BlockState> wellWas = new java.util.HashMap<>();
                    for (BlockPos p : stopped) {
                        wellWas.put(p, level.getBlockState(p));
                        level.setBlock(p, Blocks.STONE.defaultBlockState(), QUIET);
                    }
                    Site blocked = Site.survey(level, open, seed, mid.getX(), mid.getZ(), List.of(), List.of());
                    check(blocked.has(Site.Kind.AIRLOCK) && blocked.wellTop == Airlock.NO_WELL, "a well that meets no water is not refused: " + blocked.notes);
                    for (Map.Entry<BlockPos, BlockState> e : wellWas.entrySet()) level.setBlock(e.getKey(), e.getValue(), QUIET);

                    // part of the footprint dry: refused as before, the columns counted
                    BlockPos corner = new BlockPos(ok.box.minX() + 1, bed, ok.box.minZ() + 1);
                    Map<BlockPos, BlockState> dryWas = new java.util.HashMap<>();
                    for (int dx = 0; dx < 3; dx++) {
                        for (int y = bed; y < bed + depth(f); y++) {
                            BlockPos p = corner.offset(dx, y - bed, 0);
                            dryWas.put(p, level.getBlockState(p));
                            level.setBlock(p, y == bed ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), QUIET);
                        }
                    }
                    Site part = Site.survey(level, open, seed, mid.getX(), mid.getZ(), List.of(), List.of());
                    check(part.has(Site.Kind.FLUID) && part.under == null, "water on part of the footprint is not refused: " + part.notes);
                    for (Map.Entry<BlockPos, BlockState> e : dryWas.entrySet()) level.setBlock(e.getKey(), e.getValue(), QUIET);

                    // lava on the footprint's west half, water on the rest
                    Map<BlockPos, BlockState> lavaWas = new java.util.HashMap<>();
                    for (int x = ok.box.minX(); x <= ok.box.getCenter().getX(); x++) {
                        for (int z = ok.box.minZ(); z <= ok.box.maxZ(); z++) {
                            BlockPos p = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1, z);
                            lavaWas.put(p, level.getBlockState(p));
                            level.setBlock(p, Blocks.LAVA.defaultBlockState(), QUIET);
                        }
                    }
                    Site mixed = Site.survey(level, open, seed, mid.getX(), mid.getZ(), List.of(), List.of());
                    check(mixed.has(Site.Kind.FLUID) && mixed.under == null, "water and lava on the footprint are not refused: " + mixed.notes);
                    for (Map.Entry<BlockPos, BlockState> e : lavaWas.entrySet()) level.setBlock(e.getKey(), e.getValue(), QUIET);

                    int changed = 0;
                    for (Map.Entry<BlockPos, BlockState> e : before.entrySet()) if (level.getBlockState(e.getKey()) != e.getValue()) changed++;
                    check(changed == 0, "the reports changed " + changed + " cells");
                    release(level, mid, half + 2);
                })
                .thenSucceed();
    }

    /**
     * D549, D554: from the page alone, in every turn, an airlock fits at the entrance of every Open Pit and Slanted Mine,
     * under water and under lava (where none of its own lava could light the copy), and of no Workshop Terraces; where it fits, a player walks from the entrance to its door through the copy's open cells, none of
     * its room or flooded way is the copy's, its flooded way touches none of the copy's open cells, and everything it
     * writes lies in its reach.
     */
    @GameTest(template = EMPTY)
    public void the_airlock_fits_the_open_pits_and_slanted_mines_in_every_turn_and_no_workshop_terraces(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (String name : List.of("1s", "1m", "1l", "2s", "2m", "2l", "3s", "3m", "3l")) {
            DungeonFile f = file(level, form(name));
            for (int turn = 0; turn < Turn.TURNS; turn++) {
                int want = turn;
                long seed = PlacementGameTests.seedFor(f, r -> r.turn() == want);
                CopyRolls rolls = CopyRolls.roll(f, seed);
                CopyPiece piece = new CopyPiece(f, new BlockPos(1000, 0, 1000), seed, rolls);
                Airlock.Copy copy = Airlock.copyOf(piece, f);
                Airlock.Spot s = Airlock.find(copy, false), underLava = Airlock.find(copy, true);
                if (name.startsWith("3")) {
                    check(s == null && underLava == null, name + " turned " + turn + " has an airlock at " + s + " / " + underLava);
                    continue;
                }
                check(s != null, name + " turned " + turn + " has no airlock");
                check(underLava != null, name + " turned " + turn + " has no airlock under lava");
                // under lava none of its own lava lights a fire that reaches the copy (D554)
                for (BlockPos p : Airlock.flooded(underLava, Airlock.WELL_MOST - 1)) {
                    check(!Airlock.lights(p, copy, Airlock.room(underLava)), name + " turned " + turn + ": the lava at " + p.toShortString() + " of its airlock could light the copy");
                }
                // the walk: from the entrance to the cell behind the door, each step two cells open
                BlockPos behind = s.door().relative(s.facing().getOpposite());
                check(Airlock.walkable(copy, behind), name + " turned " + turn + ": behind the door is not open two high");
                Set<BlockPos> seen = new HashSet<>();
                ArrayDeque<BlockPos> todo = new ArrayDeque<>(List.of(copy.entrance()));
                while (!todo.isEmpty()) {
                    BlockPos p = todo.poll();
                    if (!Airlock.walkable(copy, p) || !seen.add(p) || seen.size() > 500) continue;
                    for (Direction d : Direction.Plane.HORIZONTAL) todo.add(p.relative(d));
                }
                check(seen.contains(behind), name + " turned " + turn + ": the door is not reached from the entrance");
                Set<BlockPos> room = Airlock.room(s), way = Airlock.flooded(s, Airlock.WELL_MOST - 1);
                for (BlockPos p : room) check(!copy.has(p), name + " turned " + turn + ": the room meets the copy at " + p.toShortString());
                for (BlockPos p : way) {
                    check(!copy.has(p), name + " turned " + turn + ": the flooded way meets the copy at " + p.toShortString());
                    for (Direction d : Direction.values()) {
                        BlockPos n = p.relative(d);
                        check(room.contains(n) || way.contains(n) || !copy.isOpen(n), name + " turned " + turn + ": the flooded way touches the copy's open cell " + n.toShortString());
                    }
                }
                BoundingBox reach = Airlock.reach(s);
                for (int top = -2; top < Airlock.WELL_MOST; top++) {
                    for (BlockPos p : Airlock.cells(s, top, Fluids.WATER, Blocks.STONE.defaultBlockState(), copy).keySet()) {
                        check(reach.isInside(p), name + " turned " + turn + ": the airlock writes " + p.toShortString() + " outside its reach " + reach);
                        check(!copy.has(p), name + " turned " + turn + ": the airlock writes the copy's cell " + p.toShortString());
                    }
                }
            }
        }
        h.succeed();
    }

    /**
     * D554: a Slanted Mine (its headframe of dark oak standing out of the lava's top) placed under lava catches no fire. With the game's fire rule on, every
     * lava block of its land is given 40 of lava's random ticks; none sets fire in the copy or beside any of its blocks, and
     * every block of the copy is still its page's. Beside it, outside its land, an air cell next to planks over the same
     * lava catches fire from the same ticks, so the ticks do light fires.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public void a_copy_placed_under_lava_catches_no_fire_from_the_lava(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        ResourceLocation form = form("2s");
        DungeonFile f = file(level, form);
        long seed = PlacementGameTests.seedFor(f, r -> r.turn() == 2);
        BlockPos mid = far(h, 312, 0);
        int half = reach(f);
        hold(level, mid, half + 2);
        h.startSequence()
                .thenWaitUntil(() -> check(PlacementGameTests.landReady(level, mid, half + 2), "the land is not loaded yet"))
                .thenExecute(() -> {
                    int bed = level.getChunkSource().getGenerator().getBaseHeight(mid.getX(), mid.getZ(), Heightmap.Types.WORLD_SURFACE_WG, level, level.getChunkSource().randomState());
                    // the lava four blocks short of the copy's top: its headframe stands out of it, in the air over the lava
                    flood(level, mid, half, bed, f.sizeY - f.originY - 4, Fluids.LAVA);
                    Site s = Site.survey(level, form, seed, mid.getX(), mid.getZ(), List.of(), List.of());
                    check(!s.refused() && s.under != null && s.under.isSame(Fluids.LAVA), "the site under lava is refused: " + s.notes);
                    int above = 0;
                    for (BlockPos p : BlockPos.betweenClosed(s.box.minX(), bed + f.sizeY - f.originY - 4, s.box.minZ(), s.box.maxX(), s.box.maxY(), s.box.maxZ())) {
                        if (s.piece().cells().containsKey(p)) above++;
                    }
                    check(above > 0, "nothing of the copy stands out of the lava");
                    Placements q = Placements.detached();
                    q.enqueue(level, s, "dbl-test", null);
                    PlacementGameTests.runAll(q, server);
                    check(q.placed().size() == 1, "the job placed " + q.placed());
                    CopyPiece piece = s.piece();
                    Airlock.Copy copy = Airlock.copyOf(piece, f);
                    // the control: an air cell beside planks, in the lava outside the copy's land
                    BlockPos air = new BlockPos(mid.getX() - half + 4, bed + 4, mid.getZ() - half + 4);
                    check(!s.ring.isInside(air), "the control stands in the copy's land");
                    level.setBlock(air, Blocks.AIR.defaultBlockState(), QUIET);
                    level.setBlock(air.east(), Blocks.OAK_PLANKS.defaultBlockState(), QUIET);
                    List<BlockPos> lava = new java.util.ArrayList<>();
                    BoundingBox control = new BoundingBox(air.getX() - 3, air.getY() - 3, air.getZ() - 3, air.getX() + 3, air.getY(), air.getZ() + 3);
                    for (BoundingBox b : List.of(s.ring, control)) {
                        for (BlockPos p : BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) {
                            if (level.getFluidState(p).is(net.minecraft.tags.FluidTags.LAVA)) lava.add(p.immutable());
                        }
                    }
                    check(lava.size() > 1000, "only " + lava.size() + " lava cells to tick");
                    // before any tick: no air cell in or beside the copy that has something burnable beside it lies within lava's fire reach
                    List<String> open = new java.util.ArrayList<>();
                    for (BlockPos a : BlockPos.betweenClosed(s.ring.minX(), s.ring.minY(), s.ring.minZ(), s.ring.maxX(), s.ring.maxY(), s.ring.maxZ())) {
                        if (!level.getBlockState(a).isAir()) continue;
                        boolean near = copy.has(a), burnable = false;
                        for (Direction d : Direction.values()) {
                            near |= copy.has(a.relative(d));
                            burnable |= level.getBlockState(a.relative(d)).isFlammable(level, a.relative(d), d.getOpposite());
                        }
                        if (!near || !burnable) continue;
                        for (int dy = 1; dy <= 2; dy++) {
                            for (int dx = -dy; dx <= dy; dx++) {
                                for (int dz = -dy; dz <= dy; dz++) {
                                    BlockPos l = a.offset(-dx, -dy, -dz);
                                    if (level.getFluidState(l).is(net.minecraft.tags.FluidTags.LAVA) && open.size() < 6) {
                                        StringBuilder around = new StringBuilder();
                                        for (Direction d : Direction.values()) around.append(d.getName().charAt(0)).append('=').append(level.getBlockState(a.relative(d)).getBlock()).append(copy.has(a.relative(d)) ? "(copy) " : " ");
                                        open.add("air " + a.toShortString() + (copy.has(a) ? " (copy)" : "") + " from lava " + l.toShortString() + (copy.has(l) ? " (copy)" : "")
                                                + (s.ring.isInside(l) ? " in the land" : " OUTSIDE the land") + " (" + level.getBlockState(l) + "); " + around);
                                    }
                                }
                            }
                        }
                    }
                    check(open.isEmpty(), "lava's fire still reaches (box " + s.box + ", land " + s.ring + ", job's land " + q.placed().get(0).ring() + "): " + open);
                    net.minecraft.world.level.GameRules.BooleanValue fire = level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOFIRETICK);
                    boolean was = fire.get();
                    fire.set(true, server);
                    try {
                        net.minecraft.util.RandomSource random = net.minecraft.util.RandomSource.create(554);
                        for (int round = 0; round < 40; round++) {
                            for (BlockPos p : lava) {
                                FluidState st = level.getFluidState(p);
                                if (st.is(net.minecraft.tags.FluidTags.LAVA)) st.randomTick(level, p, random);
                            }
                        }
                    } finally {
                        fire.set(was, server);
                    }
                    check(level.getBlockState(air).getBlock() instanceof net.minecraft.world.level.block.BaseFireBlock, "the control caught no fire: the ticks light none");
                    int fires = 0;
                    String first = "";
                    for (BlockPos p : BlockPos.betweenClosed(s.ring.minX(), s.ring.minY(), s.ring.minZ(), s.ring.maxX(), s.ring.maxY(), s.ring.maxZ())) {
                        if (!(level.getBlockState(p).getBlock() instanceof net.minecraft.world.level.block.BaseFireBlock)) continue;
                        boolean near = copy.has(p);
                        for (Direction d : Direction.values()) near |= copy.has(p.relative(d));
                        if (near && fires++ == 0) first = p.toShortString();
                    }
                    check(fires == 0, fires + " fires in or beside the copy (first at " + first + ")");
                    PlacementGameTests.matchesPage(level, piece, f, piece.record(form.toString()));
                    level.setBlock(air, Blocks.LAVA.defaultBlockState(), QUIET);
                    level.setBlock(air.east(), Blocks.LAVA.defaultBlockState(), QUIET);
                    q.enqueueRemoval(q.placed().get(0), "dbl-test", null);
                    PlacementGameTests.runAll(q, server);
                    release(level, mid, half + 2);
                })
                .thenSucceed();
    }
}
