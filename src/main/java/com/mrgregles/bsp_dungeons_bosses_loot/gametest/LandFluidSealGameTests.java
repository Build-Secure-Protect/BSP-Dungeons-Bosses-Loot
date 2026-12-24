package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyPiece;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonFile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.Copy;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.chunkBox;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.chunksOf;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.far;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.fillLand;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.generate;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.hold;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.release;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.structure;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.within;

/**
 * Fluids of the land beside a copy (DBL-3c2, D371): when the copy piece writes a chunk, water and lava of the land (cells
 * the copy does not write) touching the copy's open cells by a face in that chunk become the plain ground around them, a
 * waterlogged block loses its water, and nothing else changes: fluids touching only a wall of the copy, an edge or a
 * corner, fluids in other chunks, the copy's own lava, anything outside the chunk. In a running world it loads no other
 * chunk.
 *
 * <p>The copies stand in far land as in {@link DungeonStructureGameTests} (slots 14 and 15 of its strips), in its batch,
 * so the far chunks keep that batch's order.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public class LandFluidSealGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();
    private static final BlockState FLOWING = Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 3);
    private static final BlockState LAVA = Blocks.LAVA.defaultBlockState();
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();

    // ---- watching chunks load (nothing of the copy's may load one) ------------------------------------------------

    private static final Set<Long> WATCHED = ConcurrentHashMap.newKeySet();
    private static final Set<Long> LOADED = ConcurrentHashMap.newKeySet();

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel && event.getChunk() instanceof LevelChunk c && WATCHED.contains(c.getPos().toLong()) && LOADED.add(c.getPos().toLong())) {
            BspDungeonsBossesLoot.LOGGER.info("DBL-3c2 test: the watched chunk {} loaded", c.getPos(), new Throwable("loaded here"));
        }
    }

    // ---- where the copy's open cells meet the land -----------------------------------------------------------------

    /** The copy's cells (final palette index at each place) and which of them are open, to find land cells beside them. */
    record Cells(Map<BlockPos, Integer> all, DungeonFile file) {
        boolean open(BlockPos p) {
            Integer s = all.get(p);
            return s != null && file.open[s];
        }

        boolean land(BlockPos p) {
            return !all.containsKey(p);
        }

        /** The faces of the land cell {@code p} that touch an open cell of the copy. */
        Set<Direction> openFaces(BlockPos p) {
            Set<Direction> out = EnumSet.noneOf(Direction.class);
            for (Direction d : Direction.values()) if (open(p.relative(d))) out.add(d);
            return out;
        }

        /** The land cells beside {@code p} by a face (not written by the copy). */
        List<BlockPos> landFaces(BlockPos p) {
            List<BlockPos> out = new ArrayList<>();
            for (Direction d : Direction.values()) if (land(p.relative(d))) out.add(p.relative(d));
            return out;
        }

        /** Whether {@code p} touches open cells of the copy by a face, none of them air. */
        boolean openNotAir(BlockPos p) {
            Set<Direction> faces = openFaces(p);
            if (faces.isEmpty()) return false;
            for (Direction d : faces) if (file.states[all.get(p.relative(d))].isAir()) return false;
            return true;
        }

        /** Whether an open cell of the copy touches {@code p} only by an edge or a corner. */
        boolean openOnlyByEdge(BlockPos p) {
            if (!openFaces(p).isEmpty()) return false;
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) if (open(p.offset(dx, dy, dz))) return true;
            return false;
        }

        /** Whether a cell the copy writes as a whole block touches {@code p} by a face, and no open cell touches it at all. */
        boolean onlyByWall(BlockPos p) {
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) if (open(p.offset(dx, dy, dz))) return false;
            for (Direction d : Direction.values()) if (all.containsKey(p.relative(d))) return true;
            return false;
        }
    }

    /** Picks land cells in {@code inside} meeting {@code want}, each at least three apart from every cell already picked. */
    static BlockPos pick(BoundingBox inside, Cells cells, List<BlockPos> taken, Predicate<BlockPos> want, String what) {
        for (BlockPos q : BlockPos.betweenClosed(inside.minX(), inside.minY(), inside.minZ(), inside.maxX(), inside.maxY(), inside.maxZ())) {
            if (!cells.land(q) || !want.test(q)) continue;
            boolean apart = true;
            for (BlockPos t : taken) if (Math.abs(t.getX() - q.getX()) < 3 && Math.abs(t.getY() - q.getY()) < 3 && Math.abs(t.getZ() - q.getZ()) < 3) apart = false;
            if (!apart) continue;
            BlockPos p = q.immutable();
            taken.add(p);
            return p;
        }
        throw new GameTestAssertException("no land cell " + what + " in " + inside);
    }

    /** A trial copy, its cells, the chunk to write and the copy's part of it (with one block round), for a test's picks. */
    record Probe(Copy c, Cells cells, ChunkPos k, BoundingBox part) {
    }

    /** Whether {@code picks} finds every cell it looks for (a pick that finds none throws). */
    static boolean finds(Runnable picks) {
        try {
            picks.run();
            return true;
        } catch (GameTestAssertException e) {
            return false;
        }
    }

    /** A start, the chunk of it to write, and where its page origin stands. */
    record Found(StructureStart start, ChunkPos chunk, BlockPos origin) {
    }

    /**
     * A copy at {@code origin} meeting the land as a test needs (the rolls, and so the copy's open cells, follow the seed
     * and the place): the first of 2,000 seeds whose copy has a chunk with land meeting open cells inside it and across its
     * edge ({@code back}: both ways), and with {@code lava}, a lava pit of its own, where {@code fits} finds every land cell
     * the test will pick. Each seed is tried with the origin where it is asked for, then at seven other places in the same
     * chunk (DBL-8a2: the test copy's corridors moved, D454, and with its origin in a chunk's middle no chunk edge of it met
     * the land as these tests need any longer).
     */
    static Found find(GameTestHelper h, BlockPos origin, boolean lava, boolean back, Predicate<Probe> fits) {
        ServerLevel level = h.getLevel();
        DungeonFile f = DungeonStructureGameTests.file();
        for (long seed = 1; seed <= 2000; seed++) {
            for (int[] shift : new int[][]{{0, 0}, {-8, 0}, {0, -8}, {-8, -8}, {-4, 0}, {4, 0}, {0, -4}, {0, 4}}) {
                BlockPos at = origin.offset(shift[0], 0, shift[1]);
                StructureStart s = generate(level, structure(level), seed * 0x9E3779B97F4A7C15L + 3, new ChunkPos(origin));
                // palette A only (D440): the checks name plain stone as the seal, and a copy in granite or tuff counts its own walls toward it
                if (DungeonStructureGameTests.piece(s).rolls().palette() != 0) break;
                if (lava && DungeonStructureGameTests.piece(s).cells().values().stream().noneMatch(i -> f.states[i].is(Blocks.LAVA))) break;
                Copy trial = new Copy(h, s, at, 0, false);
                Cells cells = new Cells(trial.piece.cells(), f);
                ChunkPos k = chunkFor(trial, cells, back);
                if (k != null && fits.test(new Probe(trial, cells, k, within(trial.box.inflatedBy(1), k)))) return new Found(s, k, at);
            }
        }
        throw new GameTestAssertException("no seed of 2,000 makes a copy meeting the land as the test needs");
    }

    /**
     * The chunk of the copy to write: the first whose land meets open cells inside it and across its edge only, and with
     * {@code back}, land of another chunk meeting its open cells; null for none.
     */
    static ChunkPos chunkFor(Copy c, Cells cells, boolean back) {
        for (ChunkPos k : c.chunks) {
            BoundingBox part = within(c.box.inflatedBy(1), k);
            boolean across = false, inside = false;
            for (BlockPos q : BlockPos.betweenClosed(part.minX(), part.minY(), part.minZ(), part.maxX(), part.maxY(), part.maxZ())) {
                if (!cells.land(q)) continue;
                BlockPos at = q.immutable();
                Set<Direction> faces = cells.openFaces(at);
                if (faces.isEmpty()) continue;
                if (faces.stream().allMatch(d -> !new ChunkPos(at.relative(d)).equals(k))) across = true;
                else inside = true;
            }
            if (across && inside && (!back || backAcross(c, cells, k) != null)) return k;
        }
        return null;
    }

    /** A land cell in another chunk of the copy touching open cells of chunk {@code k} by a face, or null. */
    static BlockPos backAcross(Copy c, Cells cells, ChunkPos k) {
        BoundingBox g = c.box.inflatedBy(1);
        for (BlockPos q : BlockPos.betweenClosed(g.minX(), g.minY(), g.minZ(), g.maxX(), g.maxY(), g.maxZ())) {
            if (new ChunkPos(q).equals(k) || !c.chunks.contains(new ChunkPos(q)) || !cells.land(q)) continue;
            BlockPos at = q.immutable();
            if (cells.openFaces(at).stream().anyMatch(d -> new ChunkPos(at.relative(d)).equals(k))) return at;
        }
        return null;
    }

    /** How many walls the copy writes beside {@code p} by a face in a block of plain ground (which counts toward its seal). */
    static long plainWalls(Cells cells, BlockPos p) {
        long n = 0;
        for (Direction d : Direction.values()) {
            Integer s = cells.all().get(p.relative(d));
            if (s != null && cells.file().states[s].is(CopyPiece.LAND_SEALS)) n++;
        }
        return n;
    }

    /** The land cells the sealing test sets its fluids in, picked in its order (each at least three from the others). */
    record FluidPicks(BlockPos across, BlockPos notAir, Map<BlockPos, Direction> faces, BlockPos flowing, BlockPos grass, BlockPos slab, BlockPos lava,
                      BlockPos tie, BlockPos bare, BlockPos edge, BlockPos wall, BlockPos deep, BlockPos next) {
    }

    static FluidPicks fluidPicks(Copy c, Cells cells, BoundingBox part, ChunkPos k) {
        List<BlockPos> taken = new ArrayList<>();
        BlockPos across = pick(part, cells, taken, q -> !cells.openFaces(q).isEmpty() && cells.openFaces(q).stream().allMatch(d -> !new ChunkPos(q.relative(d)).equals(k)), "touching open air only across the chunk's edge");
        BlockPos notAir = pick(c.box.inflatedBy(1), cells, taken, cells::openNotAir, "touching only open cells that are not air");
        Map<BlockPos, Direction> faces = new LinkedHashMap<>();
        for (Direction d : Direction.values()) faces.put(pick(c.box.inflatedBy(1), cells, taken, q -> cells.openFaces(q).equals(EnumSet.of(d)), "touching open air only " + d), d);
        BlockPos flowing = pick(part, cells, taken, q -> !cells.openFaces(q).isEmpty(), "beside open air for flowing water");
        BlockPos grass = pick(part, cells, taken, q -> !cells.openFaces(q).isEmpty(), "beside open air for seagrass");
        BlockPos slab = pick(part, cells, taken, q -> !cells.openFaces(q).isEmpty(), "beside open air for a waterlogged slab");
        BlockPos lava = pick(part, cells, taken, q -> !cells.openFaces(q).isEmpty() && cells.landFaces(q).stream().filter(part::isInside).count() >= 3 && plainWalls(cells, q) == 0, "beside open air with three land faces and no plain stone wall");
        BlockPos tie = pick(part, cells, taken, q -> !cells.openFaces(q).isEmpty() && cells.landFaces(q).stream().filter(part::isInside).count() >= 2 && plainWalls(cells, q) == 0, "beside open air with two land faces and no plain stone wall");
        BlockPos bare = pick(part, cells, taken, q -> !cells.openFaces(q).isEmpty() && cells.landFaces(q).stream().anyMatch(part::isInside) && plainWalls(cells, q) == 0, "beside open air with a land face and no plain stone wall");
        BlockPos edge = pick(part, cells, taken, cells::openOnlyByEdge, "touching open air only by an edge");
        BlockPos wall = pick(part, cells, taken, cells::onlyByWall, "touching only a wall of the copy");
        BlockPos deep = pick(part, cells, taken, q -> {
            for (int dx = -2; dx <= 2; dx++) for (int dy = -2; dy <= 2; dy++) for (int dz = -2; dz <= 2; dz++) if (!cells.land(q.offset(dx, dy, dz))) return false;
            return true;
        }, "deep in the land");
        BlockPos next = backAcross(c, cells, k);
        check(next != null, "no land in the next chunks touches open air in " + k);
        return new FluidPicks(across, notAir, faces, flowing, grass, slab, lava, tie, bare, edge, wall, deep, next);
    }

    /** The land cells the worldgen test sets its fluids in. */
    record WorldgenPicks(BlockPos inside, BlockPos across, BlockPos edge, BlockPos slab) {
    }

    static WorldgenPicks worldgenPicks(Cells cells, BoundingBox part, ChunkPos k) {
        List<BlockPos> taken = new ArrayList<>();
        BlockPos inside = pick(part, cells, taken, q -> !cells.openFaces(q).isEmpty() && cells.openFaces(q).stream().anyMatch(d -> new ChunkPos(q.relative(d)).equals(k)), "touching open air inside the chunk");
        BlockPos across = pick(part, cells, taken, q -> !cells.openFaces(q).isEmpty() && cells.openFaces(q).stream().allMatch(d -> !new ChunkPos(q.relative(d)).equals(k)), "touching open air only across the chunk's edge");
        BlockPos edge = pick(part, cells, taken, cells::openOnlyByEdge, "touching open air only by an edge");
        BlockPos slab = pick(part, cells, taken, q -> !cells.openFaces(q).isEmpty(), "beside open air for a waterlogged slab");
        return new WorldgenPicks(inside, across, edge, slab);
    }

    /** Sets a block with no neighbour updates and none of its placing logic (a fluid's would read the next chunk, and load it). */
    static void set(ServerLevel level, BlockPos p, BlockState s) {
        boolean was = level.captureBlockSnapshots;
        int from = level.capturedBlockSnapshots.size();
        level.captureBlockSnapshots = true;
        try {
            level.setBlock(p, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        } finally {
            level.captureBlockSnapshots = was;
            level.capturedBlockSnapshots.subList(Math.min(from, level.capturedBlockSnapshots.size()), level.capturedBlockSnapshots.size()).clear();
        }
    }

    // ---- the tests ---------------------------------------------------------------------------------------------------

    /** Why a waterlogged block counts: vanilla pours its water into the air beside it as a fluid block does. */
    @GameTest(template = EMPTY)
    public void a_waterlogged_block_pours_its_water_into_the_air_beside_it(GameTestHelper h) {
        BlockPos slab = new BlockPos(1, 2, 1), beside = slab.east();
        for (int x = 0; x <= 3; x++) for (int z = 0; z <= 2; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        // the slab walled in, then the wall beside it opened: the change reaches the slab as it reaches one in the land
        for (Direction d : Direction.Plane.HORIZONTAL) h.setBlock(slab.relative(d), Blocks.STONE);
        h.setBlock(slab, Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM).setValue(BlockStateProperties.WATERLOGGED, true));
        h.setBlock(beside, Blocks.AIR);
        h.succeedWhen(() -> {
            check(h.getBlockState(beside).getFluidState().is(Fluids.FLOWING_WATER), "no water poured beside the waterlogged slab: " + h.getBlockState(beside));
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 300, batch = "dbl_copy_far")
    public void fluids_of_the_land_touching_the_copys_open_cells_in_the_chunk_written_become_its_ground_and_nothing_else_changes(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos origin = far(h, 14, 0);
        // a copy whose rolls lay a lava pit (the copy's own lava, which no seal may touch) and that meets land across a
        // chunk's edge both ways (the overlays make these: the base meets no land across a chunk's edge)
        DungeonFile f = DungeonStructureGameTests.file();
        // the file's open cells: carved air and every cell that is not a whole block; walls and floors are not
        int opened = 0, closed = 0;
        for (int i = 0; i < f.states.length; i++) {
            BlockState st = f.states[i];
            if (st.isAir() || st.is(Blocks.LAVA) || st.is(Blocks.LADDER) || st.is(Blocks.RAIL) || st.is(Blocks.OAK_SLAB) || st.is(Blocks.DARK_OAK_FENCE) || st.is(Blocks.LANTERN) || st.is(Blocks.CHAIN)) {
                check(f.open[i], st + " does not count as open");
                opened++;
            }
            if (st.is(Blocks.STONE) || st.is(Blocks.STONE_BRICKS) || st.is(Blocks.DEEPSLATE_BRICKS) || st.is(Blocks.DEEPSLATE_TILES) || st.is(Blocks.COBBLESTONE)) {
                check(!f.open[i], st + " counts as open");
                closed++;
            }
        }
        check(opened >= 8 && closed >= 5, "the file lacks the blocks the open-cell check looks at: " + opened + " open, " + closed + " whole");
        Found found = find(h, origin, true, true, p -> finds(() -> fluidPicks(p.c(), p.cells(), p.part(), p.k())));
        Copy c = new Copy(h, found.start(), found.origin(), 0, true);
        // the land: plain stone all round the copy, above its ground too, so the copy meets land on every side
        fillLand(level, c.box.inflatedBy(1), c.box.maxY() + 2);
        Cells cells = new Cells(c.piece.cells(), c.file);
        ChunkPos k = found.chunk();
        BoundingBox part = within(c.box.inflatedBy(1), k);
        Map<BlockPos, BlockState> put = new LinkedHashMap<>();
        Map<BlockPos, BlockState> want = new LinkedHashMap<>();
        FluidPicks P = fluidPicks(c, cells, part, k);
        BlockPos across = P.across(), notAir = P.notAir(), flowing = P.flowing(), grass = P.grass(), slab = P.slab(), lava = P.lava(), tie = P.tie(), bare = P.bare(),
                edge = P.edge(), wall = P.wall(), deep = P.deep(), next = P.next();
        Map<BlockPos, Direction> faces = P.faces();
        // water in this chunk touching open cells only in the next chunk: sealed, though that chunk is not written
        put.put(across, WATER);
        want.put(across, STONE);
        // water touching only open cells that are not air (a ladder, a rail, a slab, the copy's lava), anywhere in the copy:
        // the land's stone once its chunk is written
        put.put(notAir, WATER);
        // water touching an open cell by each one face of six, anywhere in the copy: the land's stone once its chunk is written
        for (BlockPos q : faces.keySet()) put.put(q, WATER);
        // flowing water, and seagrass (water held by a plant): the land's stone
        put.put(flowing, FLOWING);
        want.put(flowing, STONE);
        put.put(grass, Blocks.SEAGRASS.defaultBlockState());
        want.put(grass, STONE);
        // a waterlogged block keeps its block and loses its water
        BlockState slabState = Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM).setValue(BlockStateProperties.WATERLOGGED, true);
        put.put(slab, slabState);
        want.put(slab, slabState.setValue(BlockStateProperties.WATERLOGGED, false));
        // lava among deepslate (two or more) and one dirt: the commonest, deepslate
        put.put(lava, LAVA);
        List<BlockPos> lavaLand = cells.landFaces(lava).stream().filter(part::isInside).toList();
        for (int i = 0; i < lavaLand.size(); i++) put.put(lavaLand.get(i), i == lavaLand.size() - 1 ? Blocks.DIRT.defaultBlockState() : Blocks.DEEPSLATE.defaultBlockState());
        want.put(lava, Blocks.DEEPSLATE.defaultBlockState());
        // a tie, one dirt and one deepslate: the one counted first (dirt, the first face looked at), the rest gravel and ore
        put.put(tie, WATER);
        List<BlockPos> tieLand = cells.landFaces(tie).stream().filter(part::isInside).toList();
        for (int i = 0; i < tieLand.size(); i++) put.put(tieLand.get(i), i == 0 ? Blocks.DIRT.defaultBlockState() : i == 1 ? Blocks.DEEPSLATE.defaultBlockState() : Blocks.GRAVEL.defaultBlockState());
        want.put(tie, Blocks.DIRT.defaultBlockState());
        // no plain ground beside it (gravel and ore only; no wall of the copy that is plain stone): the ground by height, stone here
        put.put(bare, WATER);
        List<BlockPos> bareLand = cells.landFaces(bare).stream().filter(part::isInside).toList();
        for (int i = 0; i < bareLand.size(); i++) put.put(bareLand.get(i), i % 2 == 0 ? Blocks.GRAVEL.defaultBlockState() : Blocks.COAL_ORE.defaultBlockState());
        check(CopyPiece.ground(bare.getY()).is(Blocks.STONE), "the test land is not above height 0");
        want.put(bare, STONE);
        // left alone: water touching open air only by an edge or a corner, water touching only the copy's walls, water deep in the land
        put.put(edge, WATER);
        want.put(edge, WATER);
        put.put(wall, LAVA);
        want.put(wall, LAVA);
        put.put(deep, WATER);
        want.put(deep, WATER);
        // left alone: water in the next chunk touching open air in this one (that chunk is not written)
        put.put(next, WATER);
        want.put(next, WATER);
        for (Map.Entry<BlockPos, BlockState> e : put.entrySet()) set(level, e.getKey(), e.getValue());
        // everything outside the chunk, as it stands before the chunk is written
        BoundingBox around = c.box.inflatedBy(2);
        Map<BlockPos, BlockState> outside = new HashMap<>();
        for (BlockPos q : BlockPos.betweenClosed(around.minX(), around.minY(), around.minZ(), around.maxX(), around.maxY(), around.maxZ())) {
            if (!new ChunkPos(q).equals(k)) outside.put(q.immutable(), level.getBlockState(q));
        }
        c.placeChunk(k);
        for (Map.Entry<BlockPos, BlockState> e : want.entrySet()) {
            BlockState got = level.getBlockState(e.getKey());
            check(got == e.getValue(), "at " + e.getKey() + " (" + (put.containsKey(e.getKey()) ? put.get(e.getKey()) : "") + ") stands " + got + ", not " + e.getValue());
        }
        // in the chunk written, no fluid of the land is left touching an open cell of the copy by a face
        for (BlockPos q : BlockPos.betweenClosed(part.minX(), part.minY(), part.minZ(), part.maxX(), part.maxY(), part.maxZ())) {
            if (cells.land(q) && !cells.openFaces(q).isEmpty()) check(level.getBlockState(q).getFluidState().isEmpty(), "a fluid of the land is left beside open air at " + q);
        }
        for (Map.Entry<BlockPos, BlockState> e : outside.entrySet()) {
            check(level.getBlockState(e.getKey()) == e.getValue(), "outside the chunk written, " + e.getKey() + " changed from " + e.getValue() + " to " + level.getBlockState(e.getKey()));
        }
        check(CopyPiece.ground(-1).is(Blocks.DEEPSLATE) && CopyPiece.ground(0).is(Blocks.STONE), "the ground by height is not deepslate below 0 and stone from 0");
        BlockPos nextWater = next;
        h.startSequence().thenExecuteAfter(1, () -> {
            try {
                // the rest of the copy: the next chunk's water beside this chunk's open air is sealed when its own chunk is written
                for (ChunkPos o : c.chunks) if (!o.equals(k)) c.placeChunk(o);
                check(level.getBlockState(nextWater).is(Blocks.STONE), "the water at " + nextWater + " stood beside open air after its chunk was written: " + level.getBlockState(nextWater));
                check(level.getBlockState(notAir).is(Blocks.STONE), "the water touching only open cells that are not air at " + notAir + " stands as " + level.getBlockState(notAir));
                for (Map.Entry<BlockPos, Direction> e : faces.entrySet()) {
                    check(level.getBlockState(e.getKey()).is(Blocks.STONE), "the water touching open air only " + e.getValue() + " at " + e.getKey() + " stands as " + level.getBlockState(e.getKey()));
                }
                int lavaCells = 0;
                for (Map.Entry<BlockPos, Integer> e : cells.all().entrySet()) {
                    if (!f.states[e.getValue()].is(Blocks.LAVA)) continue;
                    lavaCells++;
                    check(level.getBlockState(e.getKey()).is(Blocks.LAVA), "the copy's own lava at " + e.getKey() + " became " + level.getBlockState(e.getKey()));
                }
                check(lavaCells > 0, "the copy laid no lava");
            } finally {
                c.finish();
            }
        }).thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 300, batch = "dbl_copy_far")
    public void a_copy_written_into_a_running_world_seals_its_chunk_and_loads_no_other_chunk(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos origin = far(h, 15, 0);
        // the copy made and moved, none of its land loaded yet
        Found found = find(h, origin, false, false, p -> finds(() -> worldgenPicks(p.cells(), p.part(), p.k())));
        Copy c = new Copy(h, found.start(), found.origin(), 0, false);
        Cells cells = new Cells(c.piece.cells(), c.file);
        List<ChunkPos> ring = chunksOf(c.box.inflatedBy(32));
        for (ChunkPos o : ring) check(!level.getChunkSource().hasChunk(o.x, o.z), "the far land at " + o + " is loaded before the test");
        ChunkPos k = found.chunk();
        BoundingBox part = within(c.box.inflatedBy(1), k);
        List<BlockPos> taken = new ArrayList<>();
        BlockPos inside = pick(part, cells, taken, q -> !cells.openFaces(q).isEmpty() && cells.openFaces(q).stream().anyMatch(d -> new ChunkPos(q.relative(d)).equals(k)), "touching open air inside the chunk");
        BlockPos across = pick(part, cells, taken, q -> !cells.openFaces(q).isEmpty() && cells.openFaces(q).stream().allMatch(d -> !new ChunkPos(q.relative(d)).equals(k)), "touching open air only across the chunk's edge");
        for (ChunkPos o : ring) if (!o.equals(k)) WATCHED.add(o.toLong());
        hold(level, k, 0);
        fillLand(level, part, c.box.maxY() + 2);
        set(level, inside, WATER);
        set(level, across, LAVA);
        c.placeChunk(k);
        check(level.getBlockState(inside).is(Blocks.STONE), "the water beside open air in the chunk written stands as " + level.getBlockState(inside));
        check(level.getBlockState(across).is(Blocks.STONE), "the lava beside open air across the chunk's edge stands as " + level.getBlockState(across));
        BlockPos sealedA = inside, sealedB = across;
        h.startSequence().thenExecuteAfter(3, () -> {
            try {
                Set<Long> loaded = Set.copyOf(LOADED);
                check(loaded.isEmpty(), "writing the copy's chunk loaded " + loaded.stream().map(ChunkPos::new).toList());
                for (ChunkPos o : ring) if (!o.equals(k)) check(!level.getChunkSource().hasChunk(o.x, o.z), "the chunk " + o + " is loaded");
                check(level.getBlockState(sealedA).is(Blocks.STONE) && level.getBlockState(sealedB).is(Blocks.STONE), "a sealed cell changed again");
            } finally {
                for (ChunkPos o : ring) WATCHED.remove(o.toLong());
                LOADED.clear();
                for (BlockPos q : BlockPos.betweenClosed(part.minX(), part.minY(), part.minZ(), part.maxX(), part.maxY(), part.maxZ())) {
                    if (level.getBlockState(q).isAir()) continue;
                    net.minecraft.world.Clearable.tryClear(level.getBlockEntity(q));
                    set(level, q, Blocks.AIR.defaultBlockState());
                }
                CopyIndex index = CopyIndex.get(level);
                for (DungeonCopy copy : List.copyOf(index.all())) if (copy.box().intersects(c.box)) index.remove(copy.id());
                release(level, k, 0);
            }
        }).thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 300, batch = "dbl_copy_far")
    public void in_worldgen_the_copy_seals_the_land_fluids_beside_it_as_in_a_running_world(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos origin = far(h, 16, 0);
        Found found = find(h, origin, false, false, p -> finds(() -> worldgenPicks(p.cells(), p.part(), p.k())));
        Copy c = new Copy(h, found.start(), found.origin(), 0, true);
        fillLand(level, c.box.inflatedBy(1), c.box.maxY() + 2);
        Cells cells = new Cells(c.piece.cells(), c.file);
        ChunkPos k = found.chunk();
        BoundingBox part = within(c.box.inflatedBy(1), k);
        WorldgenPicks W = worldgenPicks(cells, part, k);
        BlockPos inside = W.inside(), across = W.across(), edge = W.edge(), slab = W.slab();
        BlockState slabState = Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM).setValue(BlockStateProperties.WATERLOGGED, true);
        set(level, inside, WATER);
        set(level, across, LAVA);
        set(level, edge, WATER);
        set(level, slab, slabState);
        // the chunk written through a worldgen region of it and the eight around it, as worldgen writes a structure
        List<ChunkPos> extra = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (!c.chunks.contains(new ChunkPos(k.x + dx, k.z + dz))) extra.add(new ChunkPos(k.x + dx, k.z + dz));
        for (ChunkPos o : extra) hold(level, o, 0);
        List<ChunkAccess> around = new ArrayList<>();
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) around.add(level.getChunk(k.x + dx, k.z + dz));
        WorldGenRegion region = new WorldGenRegion(level, around, ChunkStatus.FEATURES, 0);
        check(region.getCenter().equals(k), "the region is not centred on the chunk written");
        c.start.placeInChunk(region, level.structureManager().forWorldGenRegion(region), level.getChunkSource().getGenerator(), RandomSource.create(k.toLong()), chunkBox(level, k), k);
        check(level.getBlockState(inside).is(Blocks.STONE), "in worldgen the water beside open air stands as " + level.getBlockState(inside));
        check(level.getBlockState(across).is(Blocks.STONE), "in worldgen the lava beside open air across the chunk's edge stands as " + level.getBlockState(across));
        check(level.getBlockState(edge) == WATER, "in worldgen the water touching open air only by an edge became " + level.getBlockState(edge));
        check(level.getBlockState(slab) == slabState.setValue(BlockStateProperties.WATERLOGGED, false), "in worldgen the waterlogged slab became " + level.getBlockState(slab));
        h.startSequence().thenExecuteAfter(2, () -> {
            try {
                check(c.registered() != null, "the copy written through worldgen did not register");
            } finally {
                c.finish();
                for (ChunkPos o : extra) release(level, o, 0);
            }
        }).thenSucceed();
    }
}
