package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.BossAltarBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.VaultDoorBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.ProtectedSpots;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.TrapSpot;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.Counterweights;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.FittingStones;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.RailYard;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyPiece;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRecord;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRegistrar;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRolls;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonFile;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonStructure;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Clearable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * The dungeon structure (DBL-3c, D352 to D359): the test copy (the Carvers' Deep Open Pit at its smallest, D340) made
 * through {@code Structure.generate}, placed chunk by chunk through {@code StructureStart.placeInChunk} (as worldgen and
 * BSP-Region Guard place it) and by {@code /place structure}; its rolls, its record, its registration from the queue and
 * from its middle chunk's load, its first puzzle roll, its chests and the Legendary chest's refusal before registration.
 *
 * <p>The copies stand in far land, 480 blocks west of each test, in a strip of land of each test's own far to the north
 * (256 blocks each, clear of every other test's far land), all of them in one batch of their own; the test loads the
 * land it needs itself, clears the copy's box before and after, and forgets its copy.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public class DungeonStructureGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    /** The test copy's structure and its file (D340). */
    static final ResourceLocation STRUCTURE = new ResourceLocation(BspDungeonsBossesLoot.MODID, "carvers_deep_1s");
    static final ResourceLocation FILE = new ResourceLocation(BspDungeonsBossesLoot.MODID, "carvers_deep/1s");
    static final ResourceLocation LOOTR_CHEST = new ResourceLocation("lootr", "lootr_chest");
    private static final TicketType<ChunkPos> HOLD = TicketType.create(BspDungeonsBossesLoot.MODID + "_copy_test", Comparator.comparingLong(ChunkPos::toLong));
    /** Where the copies stand: their page origin 100 blocks up, clear of the flat test world's ground. */
    private static final int ORIGIN_Y = 100;
    private static final int REST = PuzzlePieceBlock.MOVE_TICKS + 2;

    // ---- watching chunks load and unload (nothing of the mod's may load one) --------------------------------------

    private static final Set<Long> WATCHED = ConcurrentHashMap.newKeySet();
    private static final Set<Long> LOADED = ConcurrentHashMap.newKeySet();
    private static final Set<Long> UNLOADED = ConcurrentHashMap.newKeySet();

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel && event.getChunk() instanceof LevelChunk c && WATCHED.contains(c.getPos().toLong()) && LOADED.add(c.getPos().toLong())) {
            BspDungeonsBossesLoot.LOGGER.info("DBL-3c test: the watched chunk {} loaded", c.getPos(), new Throwable("loaded here"));
        }
    }

    /** What a test has made happen as a chunk loads (once), as the land's own doing. */
    private static final Map<Long, Runnable> AT_LOAD = new ConcurrentHashMap<>();

    @SubscribeEvent
    public static void onChunkLoadRun(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel && event.getChunk() instanceof LevelChunk c) {
            Runnable r = AT_LOAD.remove(c.getPos().toLong());
            if (r != null) r.run();
        }
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel && event.getChunk() instanceof LevelChunk c && WATCHED.contains(c.getPos().toLong())) UNLOADED.add(c.getPos().toLong());
    }

    private static void watch(ChunkPos... chunks) {
        for (ChunkPos c : chunks) {
            WATCHED.add(c.toLong());
            LOADED.remove(c.toLong());
            UNLOADED.remove(c.toLong());
        }
    }

    private static void unwatch(ChunkPos... chunks) {
        for (ChunkPos c : chunks) WATCHED.remove(c.toLong());
    }

    // ---- making and placing a copy ---------------------------------------------------------------------------------

    static DungeonStructure structure(ServerLevel level) {
        Structure s = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(STRUCTURE);
        if (!(s instanceof DungeonStructure d)) throw new GameTestAssertException("the structure " + STRUCTURE + " is not registered as a dungeon structure: " + s);
        return d;
    }

    static DungeonFile file() {
        DungeonFile f = DungeonFile.get(FILE);
        check(f != null, "the test copy's file " + FILE + " does not read");
        return f;
    }

    /** A start of {@code structure} at {@code chunk}, made as BSP-Region Guard makes one (the level as height accessor). */
    /** The start the structure makes with {@code seed} at {@code chunk}, as rolled: its copy in the turn its seed rolls (D496). */
    static StructureStart generateAsRolled(ServerLevel level, Structure structure, long seed, ChunkPos chunk) {
        ChunkGenerator gen = level.getChunkSource().getGenerator();
        return structure.generate(level.registryAccess(), gen, gen.getBiomeSource(), level.getChunkSource().randomState(), level.getStructureManager(), seed,
                chunk, 0, level, b -> true);
    }

    /**
     * D505: the start the structure makes with {@code seed} at {@code chunk}, its copy written unturned: the seed's rolls with
     * the turn (drawn after them all) set to none, its page origin where the structure stood it. So every test written
     * before copies turned places the very copy it placed then. The turns are tested in {@link CopyTurnGameTests}.
     */
    static StructureStart generate(ServerLevel level, Structure structure, long seed, ChunkPos chunk) {
        StructureStart start = generateAsRolled(level, structure, seed, chunk);
        if (!start.isValid() || start.getPieces().size() != 1 || !(start.getPieces().get(0) instanceof CopyPiece p) || p.rolls().turn() == 0) return start;
        DungeonFile f = DungeonFile.get(p.fileId());
        check(f != null, "no file for " + p.fileId());
        BlockPos origin = p.turn().at(p.corner(), f.originX, f.originY, f.originZ);
        CopyPiece unturned = new CopyPiece(f, origin.offset(-f.originX, -f.originY, -f.originZ), p.seed(), p.rolls().withTurn(0));
        return new StructureStart(start.getStructure(), start.getChunkPos(), start.getReferences(),
                new net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer(List.of(unturned)));
    }

    static CopyPiece piece(StructureStart start) {
        check(start.isValid() && start.getPieces().size() == 1 && start.getPieces().get(0) instanceof CopyPiece, "the start is not one copy piece: " + start.getPieces());
        return (CopyPiece) start.getPieces().get(0);
    }

    static BlockPos originOf(CopyPiece p, DungeonFile f) {
        return p.corner().offset(f.originX, f.originY, f.originZ);
    }

    /** Moves every piece of the start so the copy's page origin stands at {@code origin}, as BSP-Region Guard moves pieces. */
    static void moveTo(StructureStart start, BlockPos origin) {
        BlockPos now = originOf(piece(start), file());
        for (StructurePiece p : start.getPieces()) p.move(origin.getX() - now.getX(), origin.getY() - now.getY(), origin.getZ() - now.getZ());
    }

    /**
     * The test copy's rolls of the counterweights, the first puzzle of its pool (DBL-8a2: the rail yard and the fitting stones
     * have their rules now, so a copy rolls any of the three; the tests that drive the counterweights search for a seed).
     */
    static final Predicate<CopyRolls> COUNTERWEIGHTS = r -> r.puzzle() == 0;

    /** A seed whose start at {@code chunk} rolls what {@code want} asks (at most 4,000 tried). */
    static long seedFor(ServerLevel level, Structure structure, ChunkPos chunk, Predicate<CopyRolls> want) {
        for (long s = 1; s <= 4000; s++) {
            long seed = s * 0x9E3779B97F4A7C15L + 7;
            if (want.test(piece(generate(level, structure, seed, chunk)).rolls())) return seed;
        }
        throw new GameTestAssertException("no seed rolls what the test needs");
    }

    /** A seed whose start at {@code chunk}, as rolled ({@link #generateAsRolled}), turns {@code turn} quarters and rolls what {@code want} asks (at most 4,000 tried). */
    static long seedForTurn(ServerLevel level, Structure structure, ChunkPos chunk, Predicate<CopyRolls> want, int turn) {
        for (long s = 1; s <= 4000; s++) {
            long seed = s * 0x9E3779B97F4A7C15L + 7;
            CopyRolls r = piece(generateAsRolled(level, structure, seed, chunk)).rolls();
            if (r.turn() == turn && want.test(r)) return seed;
        }
        throw new GameTestAssertException("no seed rolls what the test needs turned " + turn);
    }

    /**
     * The far place of a copy: the middle of a chunk 480 blocks west of the test, {@link #ORIGIN_Y} up, in a strip of land
     * of the test's own ({@code slot}, 256 blocks each) far to the north, clear of every other test's far land (they lie
     * west of their tests, which are laid out in rows going east and south from 0), and {@code dz} into that strip.
     */
    static BlockPos far(GameTestHelper h, int slot, int dz) {
        ChunkPos c = new ChunkPos(new BlockPos(h.absolutePos(BlockPos.ZERO).getX() - 480, 0, -4096 - slot * 256 + dz));
        return new BlockPos(c.getMiddleBlockX(), ORIGIN_Y, c.getMiddleBlockZ());
    }

    /** The spawn's land the server keeps loaded: 11 chunks round its chunk, with two to spare. */
    static final int SPAWN_CHUNKS = 13;

    /**
     * D590: a place {@code west} blocks west of the test's {@code rel}, for a test that needs land nothing else loads. The test
     * server lays its tests out in one grid, in rows going east and south from 0, in its batches' order, so every test added
     * in an earlier batch moves the test; where the place then falls in the spawn's land (always loaded) or the grid's (each
     * test's chunks kept loaded), it moves north of both, keeping its x. Its land never depends on where the grid puts it.
     */
    static BlockPos westOfTheTests(GameTestHelper h, BlockPos rel, int west) {
        BlockPos p = h.absolutePos(rel).offset(-west, 0, 0);
        BlockPos spawn = h.getLevel().getSharedSpawnPos();
        int sx = spawn.getX() >> 4, sz = spawn.getZ() >> 4;
        boolean spawnLand = Math.abs((p.getX() >> 4) - sx) <= SPAWN_CHUNKS && Math.abs((p.getZ() >> 4) - sz) <= SPAWN_CHUNKS;
        boolean grid = p.getX() >= -16 && p.getZ() >= -16;
        if (!spawnLand && !grid) return p;
        return new BlockPos(p.getX(), p.getY(), Math.min(p.getZ(), (Math.min(sz, 0) - SPAWN_CHUNKS - 2) * 16 + (p.getZ() & 15)));
    }

    /**
     * A copy's box from the test's corner to {@code top} (the test's own space), reaching {@code margin} blocks west of
     * {@code far} and as far north or south as holds it with that margin.
     */
    static BoundingBox reaching(GameTestHelper h, BlockPos far, int margin, BlockPos top) {
        BlockPos corner = h.absolutePos(BlockPos.ZERO);
        return new BoundingBox(far.getX() - margin, corner.getY(), Math.min(corner.getZ(), far.getZ() - margin), top.getX(), top.getY(), Math.max(top.getZ(), far.getZ() + margin));
    }

    static List<ChunkPos> chunksOf(BoundingBox box) {
        List<ChunkPos> out = new ArrayList<>();
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) out.add(new ChunkPos(cx, cz));
        return out;
    }

    /** Holds {@code chunk} loaded (distance 0: loaded, not ticking; 2: its blocks tick) and loads it now, as the test's own doing. */
    static void hold(ServerLevel level, ChunkPos chunk, int distance) {
        landing(() -> {
            level.getChunkSource().addRegionTicket(HOLD, chunk, distance, chunk);
            level.getChunk(chunk.x, chunk.z);
        });
    }

    // ---- the land's own creatures (D393) -----------------------------------------------------------------------------

    /**
     * The creatures that joined the level while a test was loading or clearing land ({@link #landing}): the animals chunk
     * generation gives the far land. A new chunk's creatures join while its land is made, but the level shows them to
     * {@code getEntities} only once the chunk's full status has reached its entity sections, a task the server may still
     * have waiting when the test clears the copy's box; so {@link #clear} also takes away each of these inside the box
     * itself, seen or not, and a creature of the land never turns up later in a cleared copy.
     */
    private static final List<Entity> LANDED = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final java.util.concurrent.atomic.AtomicInteger LANDING = new java.util.concurrent.atomic.AtomicInteger();

    @SubscribeEvent
    public static void onEntityJoin(net.minecraftforge.event.entity.EntityJoinLevelEvent event) {
        if (LANDING.get() > 0 && event.getLevel() instanceof ServerLevel && !(event.getEntity() instanceof net.minecraft.world.entity.player.Player)) LANDED.add(event.getEntity());
    }

    /** Runs {@code r}, counting every creature that joins the level meanwhile as the land's own. */
    static void landing(Runnable r) {
        LANDING.incrementAndGet();
        try {
            r.run();
        } finally {
            LANDING.decrementAndGet();
        }
    }

    /** Takes away every creature of the land ({@link #LANDED}) inside {@code area}, whether the level shows it yet or not. */
    static void clearLanded(AABB area) {
        for (Entity e : LANDED) {
            if (!e.isRemoved() && area.contains(e.position())) e.discard();
            if (e.isRemoved()) LANDED.remove(e);
        }
    }

    static void release(ServerLevel level, ChunkPos chunk, int distance) {
        level.getChunkSource().removeRegionTicket(HOLD, chunk, distance, chunk);
    }

    /** The part of {@code box} in chunk {@code c}. */
    static BoundingBox within(BoundingBox box, ChunkPos c) {
        return new BoundingBox(Math.max(box.minX(), c.getMinBlockX()), box.minY(), Math.max(box.minZ(), c.getMinBlockZ()),
                Math.min(box.maxX(), c.getMaxBlockX()), box.maxY(), Math.min(box.maxZ(), c.getMaxBlockZ()));
    }

    static BoundingBox chunkBox(ServerLevel level, ChunkPos c) {
        return new BoundingBox(c.getMinBlockX(), level.getMinBuildHeight(), c.getMinBlockZ(), c.getMaxBlockX(), level.getMaxBuildHeight(), c.getMaxBlockZ());
    }

    /** Places the start in one chunk, as worldgen does (then its {@code afterPlace}); returns the time it took in ms. */
    static double place(ServerLevel level, StructureStart start, ChunkPos c) {
        long t = System.nanoTime();
        start.placeInChunk(level, level.structureManager(), level.getChunkSource().getGenerator(), RandomSource.create(c.toLong()), chunkBox(level, c), c);
        return (System.nanoTime() - t) / 1e6;
    }

    /** Clears {@code b} to air, with no drops and no block updates, takes away what stands in it and forgets the copies it touches. */
    static void clear(ServerLevel level, BoundingBox b) {
        clear(level, b, true);
    }

    /** As {@link #clear(ServerLevel, BoundingBox)}; {@code forget} false keeps the copies it touches. */
    static void clear(ServerLevel level, BoundingBox b, boolean forget) {
        landing(() -> {
            for (BlockPos p : BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) {
                if (level.getBlockState(p).isAir()) continue;
                Clearable.tryClear(level.getBlockEntity(p));
                level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        });
        for (Entity e : level.getEntities((Entity) null, AABB.of(b), e -> !(e instanceof ServerPlayer))) e.discard();
        clearLanded(AABB.of(b));
        if (!forget) return;
        CopyIndex index = CopyIndex.get(level);
        for (DungeonCopy c : List.copyOf(index.all())) if (c.box().intersects(b)) index.remove(c.id());
    }

    /** The land a copy stands in, in its box: stone below its origin's height (the ground), air above. */
    static BlockState land(BlockPos p, int groundTop) {
        return p.getY() < groundTop ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState();
    }

    /** Fills {@code box} with its land ({@link #land}), with no block updates. */
    static void fillLand(ServerLevel level, BoundingBox box, int groundTop) {
        for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            BlockState want = land(p, groundTop);
            if (level.getBlockState(p) != want) level.setBlock(p, want, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    /** A copy made and moved to its far place, its land held, cleared and filled with ground below its origin; placed by the test. */
    static class Copy {
        final GameTestHelper h;
        final ServerLevel level;
        final StructureStart start;
        final CopyPiece piece;
        final DungeonFile file = file();
        final BoundingBox box;
        final List<ChunkPos> chunks;
        final int distance;
        final List<Entity> spawned = new ArrayList<>();
        final List<Double> times = new ArrayList<>();

        Copy(GameTestHelper h, long seed, BlockPos origin, int distance) {
            this(h, generate(h.getLevel(), structure(h.getLevel()), seed, new ChunkPos(origin)), origin, distance, true);
        }

        Copy(GameTestHelper h, StructureStart start, BlockPos origin, int distance, boolean hold) {
            this.h = h;
            this.level = h.getLevel();
            this.start = start;
            this.piece = piece(start);
            moveTo(start, origin);
            this.box = piece.getBoundingBox();
            this.chunks = chunksOf(box);
            this.distance = distance;
            if (hold) {
                for (ChunkPos c : chunks) hold(level, c, distance);
                prepare();
            }
        }

        /** Clears the box and lays the ground: stone below the origin, air above. */
        void prepare() {
            clear(level, box.inflatedBy(1));
            fillLand(level, box, origin().getY());
        }

        BlockPos origin() {
            return originOf(piece, file);
        }

        CopyRecord record() {
            CopyRecord r = piece.record(STRUCTURE.toString());
            check(r != null, "the copy has no record");
            return r;
        }

        String key() {
            return record().key(level.dimension());
        }

        void placeAll() {
            for (ChunkPos c : chunks) placeChunk(c);
        }

        void placeChunk(ChunkPos c) {
            times.add(DungeonStructureGameTests.place(level, start, c));
        }

        DungeonCopy registered() {
            DungeonCopy copy = CopyIndex.get(level).byKey(key());
            if (copy == null) throw new GameTestAssertException("the copy is not registered yet");
            return copy;
        }

        ServerPlayer player(GameType mode, BlockPos near) {
            BossAltarGameTests.Listening p = new BossAltarGameTests.Listening(h, mode);
            p.moveTo(near.getX() + 0.5, near.getY(), near.getZ() + 0.5, 0, 0);
            spawned.add(p);
            return p;
        }

        void finish() {
            for (Entity e : spawned) e.discard();
            clear(level, box.inflatedBy(1));
            for (ChunkPos c : chunks) release(level, c, distance);
        }
    }

    /** A right-click with an empty hand on the top of the block at {@code abs}, as a click from a client reaches the server. */
    static InteractionResult use(ServerLevel level, ServerPlayer player, BlockPos abs) {
        return player.gameMode.useItemOn(player, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(abs).add(0, 0.5, 0), Direction.UP, abs, false));
    }

    static int itemsShown(ServerPlayer player) {
        return LegendaryChestGameTests.itemsShown(player);
    }

    static int takeAllAndClose(ServerPlayer player) {
        int n = 0;
        for (Slot slot : player.containerMenu.slots) {
            if (slot.container instanceof Inventory) continue;
            n += slot.getItem().getCount();
            slot.set(ItemStack.EMPTY);
        }
        player.closeContainer();
        return n;
    }

    /** Whether the world holds the copy's block {@code want} at {@code p} (a gravel or sand cell over air may have fallen: its cell then holds air). */
    static boolean holds(ServerLevel level, BlockPos p, BlockState want) {
        BlockState got = level.getBlockState(p);
        return got.getBlock() == want.getBlock() || want.getBlock() instanceof net.minecraft.world.level.block.FallingBlock && got.isAir();
    }

    /** What the player's open chest screen holds, item by item, in slot order. */
    static String contents(ServerPlayer player) {
        StringBuilder b = new StringBuilder();
        for (Slot slot : player.containerMenu.slots) if (!(slot.container instanceof Inventory) && !slot.getItem().isEmpty()) b.append(slot.getItem()).append(';');
        return b.toString();
    }

    static String tableAt(ServerLevel level, BlockPos p) {
        return level.getBlockEntity(p) instanceof RandomizableContainerBlockEntity c ? c.saveWithoutMetadata().getString("LootTable") : "";
    }

    // ---- the rolls, the record, the budget (no world) ----------------------------------------------------------------

    @GameTest(template = EMPTY)
    public void a_copys_rolls_come_from_its_seed_alone_and_never_pick_a_puzzle_without_a_rule(GameTestHelper h) {
        DungeonFile f = file();
        // DBL-8a2: the whole pool has its rules now (the counterweights, the rail yard, the fitting stones: D415, D427)
        check(f.puzzles.size() == 3 && f.ruledPuzzles().size() == 3 && f.puzzles.stream().map(DungeonFile.Puzzle::rule).toList()
                .equals(List.of(Counterweights.ID, RailYard.ID, FittingStones.ID)), "the test copy's pool is not the counterweights, the rail yard and the fitting stones, each with its rule");
        int[] puzzles = new int[3];
        int[][] bands = new int[2][3];
        int[] spotRolls = new int[2];
        Set<String> roomKinds = new HashSet<>(), depths = new HashSet<>();
        long t = System.nanoTime();
        int n = 20000;
        for (int i = 0; i < n; i++) {
            long seed = i * 0x9E3779B97F4A7C15L + 3;
            CopyRolls r = CopyRolls.roll(f, seed);
            check(r.puzzle() >= 0 && r.puzzle() < 3 && !f.puzzles.get(r.puzzle()).rule().isEmpty(), "seed " + seed + " rolled the puzzle " + r.puzzle() + ", which has no rule (D342)");
            puzzles[r.puzzle()]++;
            for (int s = 0; s < r.traps().length; s++) {
                DungeonFile.TrapVariant v = f.traps.get(s).variants().get(r.traps()[s]);
                int lower = f.traps.get(s).level() >= 3 ? 1 : 0;
                bands[lower][List.of("mild", "mid", "deadly").indexOf(v.band())]++;
                spotRolls[lower]++;
                if (v.kind().endsWith("pit")) depths.add(s + v.kind() + v.depth());
            }
            for (int k = 0; k < r.rooms().length; k++) roomKinds.add(k + f.rooms.get(k).variants().get(r.rooms()[k]).kind());
        }
        double perRoll = (System.nanoTime() - t) / 1e3 / n;
        // D64 / D78: 50, 35, 15 on levels 1 and 2; D79: 35, 40, 25 on levels 3 and 4 (within two points)
        double[][] want = {{0.50, 0.35, 0.15}, {0.35, 0.40, 0.25}};
        for (int l = 0; l < 2; l++) {
            for (int b = 0; b < 3; b++) {
                double share = bands[l][b] / (double) spotRolls[l];
                check(Math.abs(share - want[l][b]) < 0.02, (l == 0 ? "upper" : "lower") + " levels' band " + b + " rolled " + share + ", not " + want[l][b]);
            }
        }
        int variants = 0;
        for (DungeonFile.Room r : f.rooms) variants += r.variants().size();
        check(roomKinds.size() == variants, "only " + roomKinds.size() + " of " + variants + " room kinds ever rolled");
        // every pit depth of every spot rolls: 3 shallow, 5 deep (one where the pit is cut short over the antechamber, D437), the lava pit and the spike pit
        Set<String> kept = new HashSet<>();
        for (int s = 0; s < f.traps.size(); s++) for (DungeonFile.TrapVariant v : f.traps.get(s).variants()) if (v.kind().endsWith("pit")) kept.add(s + v.kind() + v.depth());
        check(kept.size() == 26 && depths.equals(kept), "only " + depths.size() + " of the " + kept.size() + " pit depths kept (26) ever rolled");
        // each puzzle of the pool comes up about a third of the time (within two points)
        for (int k = 0; k < 3; k++) check(Math.abs(puzzles[k] / (double) n - 1 / 3.0) < 0.02, "the puzzle " + k + " rolled " + puzzles[k] + " of " + n);
        // the same seed rolls the same copy; the start's seed and chunk alone make the copy's seed
        ServerLevel level = h.getLevel();
        ChunkPos c = new ChunkPos(far(h, 0, 0).offset(-1000, 0, 0));
        CopyPiece a = piece(generateAsRolled(level, structure(level), 42L, c)), b = piece(generateAsRolled(level, structure(level), 42L, c));
        check(a.seed() == b.seed() && a.rolls().equals(b.rolls()) && a.corner().equals(b.corner()), "two starts with one seed made different copies");
        check(CopyRolls.roll(f, a.seed()).equals(a.rolls()), "the piece's rolls are not its seed's");
        check(piece(generateAsRolled(level, structure(level), 43L, c)).seed() != a.seed(), "two seeds made one copy seed");
        check(!level.hasChunk(c.x, c.z), "making a start loaded its chunk");
        BspDungeonsBossesLoot.LOGGER.info("DBL-3c: a copy's rolls take {} microseconds", String.format("%.2f", perRoll));
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void every_trap_room_and_puzzle_variant_records_parts_the_copy_index_accepts(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        DungeonFile f = file();
        CopyIndex index = CopyIndex.get(level);
        BlockPos corner = far(h, 1, 0).offset(-f.originX, -f.originY, -f.originZ);
        int puzzle = f.puzzles.indexOf(f.ruledPuzzles().get(0));
        check(Counterweights.ID.equals(f.puzzles.get(puzzle).rule()), "the pool's first ruled puzzle is not the counterweights");
        int recorded = 0, sealing = 0;
        for (int s = 0; s < f.traps.size(); s++) {
            for (int v = 0; v < f.traps.get(s).variants().size(); v++) {
                int[] traps = new int[f.traps.size()];
                java.util.Arrays.fill(traps, -1);
                traps[s] = v;
                int[] rooms = new int[f.rooms.size()];
                for (int r = 0; r < rooms.length; r++) rooms[r] = v % f.rooms.get(r).variants().size();
                CopyPiece p = new CopyPiece(f, corner, 1000L + s * 100 + v, new CopyRolls(traps, puzzle, rooms));
                CopyRecord r = p.record(STRUCTURE.toString());
                DungeonFile.TrapVariant tv = f.traps.get(s).variants().get(v);
                check(r.spots().size() == tv.traps().size() && r.rooms().size() == tv.rooms().size(), "the " + tv.kind() + " at spot " + s + " recorded the wrong spots or rooms");
                DungeonCopy copy;
                try {
                    copy = index.register(r.key(level.dimension()), r.box(), false, r.spots(), r.entrance(), r.rooms(), r.parts(), r.guards());
                } catch (IllegalArgumentException e) {
                    throw new GameTestAssertException("the " + tv.kind() + " at spot " + s + " is refused by the copy index: " + e.getMessage());
                }
                check(index.byKey(r.key(level.dimension())) == copy && index.guardSpots(copy.id()).size() == 8, "the copy is not known by its key with its 8 guard spots");
                check(index.register(r.key(level.dimension()), r.box(), false, r.spots(), r.entrance(), r.rooms(), r.parts(), r.guards()) == copy,
                        "a known key registered a second copy");
                for (TrapSpot t : r.spots()) check(copy.hasSpot(t.pos(), t.block()), "the copy lacks its trap block " + t);
                if (!r.rooms().isEmpty()) sealing++;
                if (recorded == 0) {
                    // the keys and guard spots are saved with the level and read back
                    CopyIndex back = CopyIndex.load(index.save(new CompoundTag()));
                    DungeonCopy again = back.byKey(r.key(level.dimension()));
                    check(again != null && again.box().equals(copy.box()) && back.guardSpots(again.id()).equals(r.guards()), "the copy's key or guard spots did not survive a save");
                    // two copies made at one place with two seeds are two copies
                    CopyPiece other = new CopyPiece(f, corner, 999L, p.rolls());
                    check(!other.record(STRUCTURE.toString()).key(level.dimension()).equals(r.key(level.dimension())), "two seeds at one place give one key");
                }
                index.remove(copy.id());
                check(index.byKey(r.key(level.dimension())) == null && index.keyOf(copy.id()) == null, "a removed copy is still known by its key");
                recorded++;
            }
        }
        // DBL-8a2: 56 kept (the level-1 spot over the antechamber keeps one deep pit, cut short: D437), a Sealing Room at each of the three spots (D454)
        check(recorded == 56 && sealing == 3, recorded + " trap variants recorded (56 kept), " + sealing + " Sealing Rooms (3)");
        // the record's parts: 31 counterweights spots in the rule's order with five stones of 1, 2, 3, 5 and 8, one Legendary on the altar's step
        CopyRolls seven = CopyRolls.roll(f, 7L);
        CopyRecord r = new CopyPiece(f, corner, 7L, new CopyRolls(seven.traps(), puzzle, seven.rooms(), seven.palette())).record(STRUCTURE.toString());
        check(r.parts().puzzle().equals(Counterweights.ID) && r.parts().puzzleSpots().size() == 31, "the record's puzzle is " + r.parts().puzzle() + " with " + r.parts().puzzleSpots().size() + " spots");
        List<Integer> w = new ArrayList<>();
        for (int i = 0; i < 5; i++) w.add(r.weights().get(r.parts().puzzleSpots().get(i)));
        check(w.equals(List.of(1, 2, 3, 5, 8)), "the sill's stones weigh " + w);
        check(r.parts().legendaryChest() != null && r.parts().chests().size() == 10 && r.tables().size() == 11, "the record's chests are not B5 M3 E2 L1");
        DungeonFile.Altar altar = f.parts.altar();
        check(r.parts().legendaryChest().equals(DungeonFile.at(corner, altar.master()).relative(altar.facing())), "the Legendary chest is not on the altar's step");
        check(r.tables().get(r.parts().legendaryChest()).equals(ProtectedSpots.LEGENDARY_TABLE), "the Legendary chest carries " + r.tables().get(r.parts().legendaryChest()));
        check(r.parts().vaultDoors().size() == 1 && r.parts().vaults().size() == 1 && r.parts().altar() != null && r.entrance() != null && r.boss().size() == 1,
                "the record's doors, vault, altar, entrance or boss are missing");
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void the_copy_writes_at_most_16384_cells_in_any_chunk_for_any_roll(GameTestHelper h) {
        DungeonFile f = file();
        int most = 0, pieces = 0;
        long t = System.nanoTime();
        int[][] shifts = {{0, 0}, {8, 8}, {15, 3}, {5, 12}};
        for (int[] s : shifts) {
            for (long seed = 0; seed < 100; seed++) {
                CopyPiece p = new CopyPiece(f, new BlockPos(s[0], 0, s[1]), seed * 31 + 5, CopyRolls.roll(f, seed * 31 + 5));
                for (int n : p.writesByChunk().values()) most = Math.max(most, n);
                pieces++;
            }
        }
        // the count agrees with what a chunk's own pass writes
        CopyPiece p = new CopyPiece(f, BlockPos.ZERO, 5L, CopyRolls.roll(f, 5L));
        for (Map.Entry<ChunkPos, Integer> e : p.writesByChunk().entrySet()) {
            int n = p.cellsIn(new BoundingBox(e.getKey().getMinBlockX(), -2048, e.getKey().getMinBlockZ(), e.getKey().getMaxBlockX(), 2048, e.getKey().getMaxBlockZ()));
            check(n == e.getValue(), "chunk " + e.getKey() + " counts " + e.getValue() + " but its pass writes " + n);
        }
        check(most <= 16384, "a chunk takes " + most + " cell writes, more than 16,384 (D359)");
        BspDungeonsBossesLoot.LOGGER.info("DBL-3c: at most {} cell writes in one chunk over {} copies (budget 16,384); the file holds {} cells, about {} KiB packed; {} ms",
                most, pieces, f.cells, f.bytes / 1024, String.format("%.0f", (System.nanoTime() - t) / 1e6));
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void the_piece_saves_and_loads_and_moves_every_position_with_its_box(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        DungeonFile f = file();
        CopyPiece p = piece(generate(level, structure(level), 11L, new ChunkPos(far(h, 2, 0))));
        CopyRecord before = p.record(STRUCTURE.toString());
        BoundingBox b0 = p.getBoundingBox(), box = new BoundingBox(b0.minX(), b0.minY(), b0.minZ(), b0.maxX(), b0.maxY(), b0.maxZ());
        check(box.getXSpan() == f.sizeX && box.getYSpan() == f.sizeY && box.getZSpan() == f.sizeZ && box.getXSpan() == 38 && box.getYSpan() == 52 && box.getZSpan() == 44,
                "the piece's box is " + box + ", not the file's 38 x 52 x 44");
        p.move(37, 5, -21);
        CopyRecord after = p.record(STRUCTURE.toString());
        check(p.getBoundingBox().equals(box.moved(37, 5, -21)) && after.box().equals(p.getBoundingBox()), "the box did not move with the piece");
        check(after.origin().equals(before.origin().offset(37, 5, -21)) && after.parts().legendaryChest().equals(before.parts().legendaryChest().offset(37, 5, -21))
                && after.parts().puzzleSpots().get(30).equals(before.parts().puzzleSpots().get(30).offset(37, 5, -21))
                && after.entrance().equals(before.entrance().offset(37, 5, -21)) && after.guards().get(7).equals(before.guards().get(7).offset(37, 5, -21)),
                "a recorded position did not move with the box");
        Map<BlockPos, Integer> cells = p.cells();
        for (BlockPos c : cells.keySet()) check(p.getBoundingBox().isInside(c), "a cell " + c + " lies outside the moved box");
        // saved with its chunk and read back: the same copy
        CompoundTag tag = p.createTag(StructurePieceSerializationContext.fromLevel(level));
        CopyPiece back = new CopyPiece(StructurePieceSerializationContext.fromLevel(level), tag);
        check(back.getBoundingBox().equals(p.getBoundingBox()) && back.corner().equals(p.corner()) && back.seed() == p.seed() && back.rolls().equals(p.rolls())
                && back.record(STRUCTURE.toString()).key(level.dimension()).equals(after.key(level.dimension())), "the piece read back is another copy");
        check(BuiltInRegistries.STRUCTURE_PIECE.getKey(p.getType()).equals(new ResourceLocation(BspDungeonsBossesLoot.MODID, "dungeon_copy")), "the piece's type is " + p.getType());
        // a world too low for the copy's top: it is lowered to fit; one lower than the copy is tall: no copy. The copy stands on
        // the land's surface, which the generator reads in whole noise cells (8 high: 56 at most in a world 60 high), so it
        // is lowered only where that surface stands high enough. The world's own seed decides where caves are, and a cave
        // in the column (a surface of 47, say) leaves the copy low enough to need no lowering: a chunk of the test's far
        // strip whose middle column stands high enough is used
        ChunkGenerator gen = level.getChunkSource().getGenerator();
        net.minecraft.world.level.LevelHeightAccessor low60 = net.minecraft.world.level.LevelHeightAccessor.create(0, 60);
        ChunkPos at = null;
        List<Integer> tooLow = new ArrayList<>();
        for (int dz = 0; dz < 256; dz += 16) {
            ChunkPos c = new ChunkPos(far(h, 2, dz));
            int top = gen.getBaseHeight(c.getMiddleBlockX(), c.getMiddleBlockZ(), net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, low60, level.getChunkSource().randomState());
            if (top - f.originY <= 60 - f.sizeY) tooLow.add(top);
            else if (at == null) at = c;
        }
        BspDungeonsBossesLoot.LOGGER.info("DBL-3c4: {} of 16 far columns too low to lower the copy in a world 60 high (surfaces {})", tooLow.size(), tooLow);
        check(at != null, "no chunk of the far strip stands high enough in a world 60 high to lower the copy");
        StructureStart low = structure(level).generate(level.registryAccess(), gen, gen.getBiomeSource(), level.getChunkSource().randomState(), level.getStructureManager(),
                11L, at, 0, low60, b -> true);
        check(low.isValid() && piece(low).getBoundingBox().minY() == 60 - f.sizeY && piece(low).getBoundingBox().maxY() == 59, "the copy was not lowered into a world 60 high: " + low.getPieces());
        StructureStart none = structure(level).generate(level.registryAccess(), gen, gen.getBiomeSource(), level.getChunkSource().randomState(), level.getStructureManager(),
                11L, at, 0, net.minecraft.world.level.LevelHeightAccessor.create(0, 40), b -> true);
        check(!none.isValid(), "a copy 52 high was made in a world 40 high");
        h.succeed();
    }

    // ---- placed in the world -----------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 400, batch = "dbl_copy_far")
    public void the_copy_placed_chunk_by_chunk_in_any_order_registers_exactly_once(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        CopyIndex index = CopyIndex.get(level);
        List<Copy> copies = new ArrayList<>();
        for (int i = 0; i < 3; i++) copies.add(new Copy(h, 100L + i, far(h, 3, i * 64), 0));
        // three orders: as listed, backwards, and shuffled by a fixed seed
        List<List<ChunkPos>> orders = new ArrayList<>();
        orders.add(new ArrayList<>(copies.get(0).chunks));
        List<ChunkPos> back = new ArrayList<>(copies.get(1).chunks);
        java.util.Collections.reverse(back);
        orders.add(back);
        List<ChunkPos> shuffled = new ArrayList<>(copies.get(2).chunks);
        java.util.Collections.shuffle(shuffled, new java.util.Random(5));
        orders.add(shuffled);
        int[] seen = new int[3];
        GameTestSequence seq = h.startSequence();
        int most = orders.stream().mapToInt(List::size).max().orElse(0);
        for (int step = 0; step < most; step++) {
            int k = step;
            seq = seq.thenExecuteAfter(1, () -> {
                for (int i = 0; i < 3; i++) {
                    Copy c = copies.get(i);
                    // after the first chunk, the copy is known once and stays so
                    if (k > 0) {
                        check(index.byKey(c.key()) != null, "copy " + i + " is not registered after its first chunk");
                        seen[i] = index.byKey(c.key()).id();
                    }
                    if (k < orders.get(i).size()) c.times.add(place(level, c.start, orders.get(i).get(k)));
                }
            });
        }
        seq.thenExecuteAfter(2, () -> {
            try {
                for (int i = 0; i < 3; i++) {
                    Copy c = copies.get(i);
                    long same = index.all().stream().filter(x -> x.box().intersects(c.box)).count();
                    check(same == 1, same + " copies registered in copy " + i + "'s box, not one");
                    DungeonCopy copy = c.registered();
                    check(copy.id() == seen[i], "copy " + i + " was registered again with another id");
                    check(copy.box().equals(c.box) && !copy.arena() && index.isSealed(copy.id()), "copy " + i + " is registered with the wrong box, as an arena or unsealed");
                    check(CopyRegistrar.waiting() == 0, "records still wait in the queue");
                }
                BspDungeonsBossesLoot.LOGGER.info("DBL-3c: placing a chunk of the test copy took {} ms on average ({} ms at most)",
                        String.format("%.2f", copies.stream().flatMap(c -> c.times.stream()).mapToDouble(d -> d).average().orElse(0)),
                        String.format("%.2f", copies.stream().flatMap(c -> c.times.stream()).mapToDouble(d -> d).max().orElse(0)));
            } finally {
                copies.forEach(Copy::finish);
            }
        }).thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 300, batch = "dbl_copy_far")
    public void the_copy_fits_its_box_writes_only_the_chunk_it_is_given_and_has_no_spawner_or_mob(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Copy c = new Copy(h, 200L, far(h, 4, 0), 0);
        // D20: no spawn overrides, no spawner in the file; its JSON's biomes are its dungeon's land tag (DBL-4a, NaturalGenerationGameTests)
        DungeonStructure s = structure(level);
        check(s.spawnOverrides().isEmpty(), "the structure overrides spawns: " + s.spawnOverrides());
        check(s.biomes() instanceof com.mrgregles.bsp_dungeons_bosses_loot.structure.NaturalGeneration.Biomes n
                && n.base().unwrapKey().map(k -> k.location().toString()).orElse("").equals("bsp_dungeons_bosses_loot:has_structure/carvers_deep"), "the structure's biomes are " + s.biomes());
        for (BlockState[] pal : c.file.palettes) for (BlockState st : pal) check(!st.is(Blocks.SPAWNER) && !(st.getBlock() instanceof net.minecraft.world.level.block.SpawnerBlock), "the file holds a spawner");
        check(c.box.getXSpan() == 38 && c.box.getYSpan() == 52 && c.box.getZSpan() == 44, "the box is " + c.box);
        // one chunk alone: its cells written, nothing in the other chunks of the box
        ChunkPos first = new ChunkPos(c.record().origin());
        Map<BlockPos, Integer> cells = c.piece.cells();
        // a vanilla spawner grown in the land first (a monster room): one inside the box, at a cell the copy does not write, one just outside
        BlockPos inside = null;
        BoundingBox part = within(c.box, first);
        for (BlockPos p : BlockPos.betweenClosed(part.minX(), part.minY(), part.minZ(), part.maxX(), part.maxY(), part.maxZ())) {
            if (!cells.containsKey(p)) {
                inside = p.immutable();
                break;
            }
        }
        check(inside != null, "the copy writes every cell of its middle chunk");
        BlockPos outside = new BlockPos(part.minX(), c.box.maxY() + 1, part.minZ());
        level.setBlock(inside, Blocks.SPAWNER.defaultBlockState(), 2);
        level.setBlock(outside, Blocks.SPAWNER.defaultBlockState(), 2);
        c.placeChunk(first);
        check(level.getBlockState(inside).isAir() && level.getBlockEntity(inside) == null, "a spawner in the copy's box was left: " + level.getBlockState(inside));
        check(level.getBlockState(outside).is(Blocks.SPAWNER), "the copy took away a spawner outside its box");
        level.setBlock(outside, Blocks.AIR.defaultBlockState(), 2);
        BlockPos spawnerWas = inside;
        int inFirst = 0;
        for (Map.Entry<BlockPos, Integer> e : cells.entrySet()) {
            BlockPos p = e.getKey();
            check(c.box.isInside(p), "the copy writes " + p + ", outside its box");
            BlockState want = c.file.state(c.piece.rolls().palette(), e.getValue()), got = level.getBlockState(p);
            if (new ChunkPos(p).equals(first)) {
                inFirst++;
                check(holds(level, p, want), "in the placed chunk " + p + " holds " + got + ", not " + want);
            } else {
                check(got == land(p, c.origin().getY()), "a chunk not yet placed holds " + got + " at " + p);
            }
        }
        for (BlockPos p : BlockPos.betweenClosed(part.minX(), part.minY(), part.minZ(), part.maxX(), part.maxY(), part.maxZ())) {
            if (!cells.containsKey(p) && !p.equals(spawnerWas) && !(level.getBlockState(p.above()).getBlock() instanceof net.minecraft.world.level.block.FallingBlock)) {
                check(level.getBlockState(p) == land(p, c.origin().getY()), "the copy changed the land at " + p + " in its first chunk");
            }
        }
        check(inFirst > 0, "the middle chunk holds none of the copy");
        h.startSequence()
                .thenExecuteAfter(1, () -> c.placeAll())
                .thenExecuteAfter(3, () -> {
                    try {
                        // every cell the copy says, and nothing beyond its box (the box grown by one stays air)
                        for (Map.Entry<BlockPos, Integer> e : cells.entrySet()) {
                            BlockState want = c.file.state(c.piece.rolls().palette(), e.getValue()), got = level.getBlockState(e.getKey());
                            check(holds(level, e.getKey(), want), e.getKey() + " holds " + got + ", not " + want);
                        }
                        BoundingBox g = c.box.inflatedBy(1);
                        for (BlockPos p : BlockPos.betweenClosed(g.minX(), g.minY(), g.minZ(), g.maxX(), g.maxY(), g.maxZ())) {
                            if (!c.box.isInside(p)) check(level.getBlockState(p).isAir(), "the copy wrote " + level.getBlockState(p) + " at " + p + ", outside its box");
                            else if (!cells.containsKey(p) && !p.equals(spawnerWas) && !(level.getBlockState(p.above()).getBlock() instanceof net.minecraft.world.level.block.FallingBlock)) {
                                check(level.getBlockState(p) == land(p, c.origin().getY()), "the copy changed the land at " + p + ", a cell it does not write");
                            }
                            BlockEntity be = level.getBlockEntity(p);
                            check(!(be instanceof SpawnerBlockEntity) && !level.getBlockState(p).is(Blocks.SPAWNER), "a spawner stands at " + p);
                        }
                        List<Mob> mobs = level.getEntitiesOfClass(Mob.class, AABB.of(g));
                        check(mobs.isEmpty(), "the copy brought mobs: " + mobs);
                        check(c.registered().box().equals(c.box), "the registered bounds are not the piece's box");
                    } finally {
                        c.finish();
                    }
                })
                .thenSucceed();
    }

    /**
     * D393: a creature of the land in a copy's box goes with the box, whether the level shows it yet or not. One chicken
     * joins far land whose chunk is not loaded, so no query sees it; another joins as the next chunk's land loads (as
     * chunk generation's animals join while a test holds the land). Each chunk is then held ticking and its box cleared,
     * as a copy's setup does: both chickens are taken away, and the land held a few ticks more shows no creature in either box.
     */
    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "dbl_copy_far")
    public void a_creature_of_the_land_the_level_does_not_show_yet_is_cleared_with_the_copys_box(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos at = far(h, 19, 0), next = far(h, 19, 96);
        ChunkPos k = new ChunkPos(at), kn = new ChunkPos(next);
        for (ChunkPos c : List.of(k, kn)) check(!level.hasChunk(c.x, c.z), "the far chunk " + c + " is loaded before the test");
        BoundingBox box = new BoundingBox(at.getX() - 4, at.getY() - 4, at.getZ() - 4, at.getX() + 4, at.getY() + 4, at.getZ() + 4);
        BoundingBox boxNext = box.moved(next.getX() - at.getX(), 0, next.getZ() - at.getZ());
        Mob[] chickens = new Mob[2];
        // the first joins land not loaded: no query sees it
        landing(() -> chickens[0] = chicken(level, at));
        check(level.getEntity(chickens[0].getId()) == null && level.getEntities((Entity) null, AABB.of(box), e -> e == chickens[0]).isEmpty(),
                "the level already shows the first chicken, so this test shows nothing");
        hold(level, k, 2);
        clear(level, box);
        check(chickens[0].isRemoved(), "the chicken the level did not show is still there after its box was cleared");
        // the second joins as its chunk's land loads, while the test holds it
        AT_LOAD.put(kn.toLong(), () -> chickens[1] = chicken(level, next));
        hold(level, kn, 2);
        check(chickens[1] != null, "the next chunk's land loaded without its chicken");
        clear(level, boxNext);
        check(chickens[1].isRemoved(), "the chicken that joined as the land loaded is still there after its box was cleared");
        h.startSequence().thenExecuteAfter(5, () -> {
            try {
                for (BoundingBox b : List.of(box, boxNext)) {
                    List<Mob> mobs = level.getEntitiesOfClass(Mob.class, AABB.of(b));
                    check(mobs.isEmpty(), "creatures in a cleared box: " + mobs);
                }
            } finally {
                AT_LOAD.remove(kn.toLong());
                clear(level, box);
                clear(level, boxNext);
                release(level, k, 2);
                release(level, kn, 2);
            }
        }).thenSucceed();
    }

    /** A chicken standing still in the air at {@code at}, added to the level. */
    private static Mob chicken(ServerLevel level, BlockPos at) {
        Mob c = EntityType.CHICKEN.create(level);
        check(c != null, "no chicken was made");
        c.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        c.setNoAi(true);
        c.setNoGravity(true);
        check(level.addFreshEntity(c), "the chicken did not join the level");
        return c;
    }

    @GameTest(template = EMPTY, timeoutTicks = 300, batch = "dbl_copy_far")
    public void every_part_stands_where_the_copy_says_with_one_legendary_chest_on_the_altars_step(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos origin = far(h, 5, 0);
        // a roll with the Sealing Room at the boss corridor's spot, so its parts are checked too
        long seed = seedFor(level, structure(level), new ChunkPos(origin), r -> r.traps()[2] == 19 && COUNTERWEIGHTS.test(r));
        Copy c = new Copy(h, seed, origin, 0);
        c.placeAll();
        CopyRecord r = c.record();
        h.startSequence().thenExecuteAfter(2, () -> {
            try {
                CopyIndex index = CopyIndex.get(level);
                DungeonCopy copy = c.registered();
                check(copy.parts().equals(r.parts()) && copy.spots().equals(r.spots()) && copy.rooms().equals(r.rooms()) && copy.rooms().size() == 1
                        && r.entrance().equals(copy.entrance()) && index.guardSpots(copy.id()).equals(r.guards()), "the registered copy is not its record");
                // exactly one Legendary chest, on the altar's step, facing as the altar does
                List<BlockPos> legendary = new ArrayList<>();
                for (BlockPos p : BlockPos.betweenClosed(c.box.minX(), c.box.minY(), c.box.minZ(), c.box.maxX(), c.box.maxY(), c.box.maxZ())) {
                    if (ProtectedSpots.LEGENDARY_TABLE.equals(tableAt(level, p))) legendary.add(p.immutable());
                }
                check(legendary.size() == 1 && legendary.get(0).equals(copy.parts().legendaryChest()), "Legendary chests at " + legendary + ", the copy's at " + copy.parts().legendaryChest());
                BlockState chest = level.getBlockState(legendary.get(0));
                DungeonFile.Altar altar = c.file.parts.altar();
                BlockPos master = DungeonFile.at(c.piece.corner(), altar.master());
                check(BuiltInRegistries.BLOCK.getKey(chest.getBlock()).equals(LOOTR_CHEST) && chest.getValue(BlockStateProperties.HORIZONTAL_FACING) == altar.facing(),
                        "the Legendary chest is " + chest);
                check(master.relative(altar.facing()).equals(legendary.get(0)), "the Legendary chest is not on the altar's step");
                for (BlockPos p : BlockPos.betweenClosed(copy.parts().altar().minX(), copy.parts().altar().minY(), copy.parts().altar().minZ(),
                        copy.parts().altar().maxX(), copy.parts().altar().maxY(), copy.parts().altar().maxZ())) {
                    check(level.getBlockState(p).getBlock() instanceof BossAltarBlock, "the altar's " + p + " is " + level.getBlockState(p));
                }
                // the vault door and the vault
                BoundingBox door = copy.parts().vaultDoors().get(0);
                for (BlockPos p : BlockPos.betweenClosed(door.minX(), door.minY(), door.minZ(), door.maxX(), door.maxY(), door.maxZ())) {
                    check(level.getBlockState(p).getBlock() instanceof VaultDoorBlock, "the vault door's " + p + " is " + level.getBlockState(p));
                }
                BoundingBox vault = copy.parts().vaults().get(0);
                // every chest with its tier's table, two of them in the vault, and protected
                int inVault = 0;
                for (Map.Entry<BlockPos, String> e : r.tables().entrySet()) {
                    check(BuiltInRegistries.BLOCK.getKey(level.getBlockState(e.getKey()).getBlock()).equals(LOOTR_CHEST) && tableAt(level, e.getKey()).equals(e.getValue()),
                            "the chest at " + e.getKey() + " is " + level.getBlockState(e.getKey()) + " with " + tableAt(level, e.getKey()));
                    check(index.isProtected(e.getKey()), "the chest at " + e.getKey() + " is not protected");
                    if (vault.isInside(e.getKey())) {
                        inVault++;
                        check(e.getValue().endsWith("vault/epic"), "a " + e.getValue() + " chest stands in the vault");
                    }
                }
                check(inVault == 2, inVault + " Epic chests in the vault, not 2");
                // the puzzle's spots in the rule's order: five stones of 1, 2, 3, 5, 8, a free sill spot, a pan of four over its tiles, a gate of 17
                List<BlockPos> s = copy.parts().puzzleSpots();
                int[] weights = {1, 2, 3, 5, 8};
                for (int i = 0; i < 5; i++) {
                    check(level.getBlockState(s.get(i)).getBlock() instanceof PuzzlePieceBlock && PuzzlePieceBlock.weight(level, s.get(i)) == weights[i],
                            "sill spot " + i + " holds " + level.getBlockState(s.get(i)) + " weighing " + PuzzlePieceBlock.weight(level, s.get(i)));
                }
                check(PuzzlePieceBlock.free(level, s.get(5)), "the free sill spot is taken");
                for (int k = 0; k < 4; k++) {
                    check(PuzzlePieceBlock.free(level, s.get(6 + k)) && s.get(6 + k).below().equals(s.get(10 + k))
                            && level.getBlockState(s.get(10 + k)).getBlock() instanceof MarkedTileBlock && level.getBlockState(s.get(10 + k)).getValue(MarkedTileBlock.FACING) == Direction.UP,
                            "pan spot " + k + " is not free over a floor tile");
                }
                for (int k = 0; k < 17; k++) check(level.getBlockState(s.get(14 + k)).getBlock() instanceof MarkedTileBlock, "gate tile " + k + " is " + level.getBlockState(s.get(14 + k)));
                for (BlockPos p : s) check(index.isProtected(p), "puzzle spot " + p + " is not protected");
                // the first roll ran: the gate shows its weight as a tally
                int target = Counterweights.target(index.seal(copy.id()).seed(), weights, 4);
                for (int k = 0; k < 17; k++) {
                    check(level.getBlockState(s.get(14 + k)).getValue(MarkedTileBlock.LIGHT) == (k < target ? MarkedTileBlock.Light.HALF : MarkedTileBlock.Light.DIM),
                            "gate tile " + k + " does not show the first roll's weight " + target);
                }
                // each trap block where the copy says, facing as recorded where it faces; the Sealing Room's inner space open
                for (TrapSpot t : copy.spots()) {
                    BlockState st = level.getBlockState(t.pos());
                    check(BuiltInRegistries.BLOCK.getKey(st.getBlock()).equals(t.block()), "the trap spot " + t + " holds " + st);
                    if (st.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) check(st.getValue(BlockStateProperties.HORIZONTAL_FACING) == t.facing(), "the trap " + t + " faces " + st);
                    check(st.hasProperty(com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlock.ARMED) && st.getValue(com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlock.ARMED),
                            "the trap " + t + " is not armed");
                }
                BoundingBox room = copy.rooms().get(0);
                for (BlockPos p : BlockPos.betweenClosed(room.minX(), room.minY(), room.minZ(), room.maxX(), room.maxY(), room.maxZ())) {
                    check(!level.getBlockState(p).isSolid() || copy.hasSpot(p.immutable(), BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock())),
                            "the Sealing Room's inner space is walled at " + p);
                }
                // the guards and the boss stand in the open on a floor; the entrance is open
                check(!level.getBlockState(r.entrance()).isSolid() && !level.getBlockState(r.entrance().above()).isSolid(), "the entrance is walled");
                List<BlockPos> stands = new ArrayList<>(r.guards());
                stands.addAll(r.boss());
                for (BlockPos p : stands) {
                    check(!level.getBlockState(p).isSolid() && !level.getBlockState(p.above()).isSolid() && !level.getBlockState(p.below()).isAir(), p + " is no place to stand");
                }
            } finally {
                c.finish();
            }
        }).thenSucceed();
    }

    /**
     * D388: no roll of the test copy puts a block in either block a guard or the boss stands in (its spot and the block over
     * it). A copy is its base and one variant of each overlay, so the base and every variant the file holds are looked at:
     * the base writes both blocks as air, and no trap variant, no puzzle of the pool (with a rule or not) and no room kind
     * writes either. Room 1 keeps all six kinds, the office among them (the page leaves a stacked prop out over a guard
     * instead of the kind being dropped), and 20,000 seeds' rolls, laid as the piece lays them, roll every kind of it and
     * never write either block.
     */
    @GameTest(template = EMPTY)
    public void no_roll_of_the_test_copy_puts_a_block_where_a_guard_or_the_boss_stands(GameTestHelper h) {
        DungeonFile f = file();
        check(f.parts.guards().length == 8 && f.parts.boss().length == 1, "the test copy has " + f.parts.guards().length + " guard spots and " + f.parts.boss().length + " bosses, not 8 and 1");
        Map<Integer, String> stands = new HashMap<>();
        for (int[] list : new int[][]{f.parts.guards(), f.parts.boss()}) {
            String what = list == f.parts.boss() ? "the boss" : "a guard";
            for (int p : list) {
                check(DungeonFile.y(p) + 1 < f.sizeY, what + " at " + cell(p) + " stands at the copy's top");
                stands.put(p, what + "'s spot " + cell(p));
                stands.put(p + (1 << 16), "the head room over " + what + " at " + cell(p));
            }
        }
        check(stands.size() == 18, "two guard or boss spots share a block");
        // the base: both blocks written, as air
        Map<Integer, Integer> base = new HashMap<>();
        for (DungeonFile.Column c : f.columns) for (int i = 0; i < c.pos().length; i++) base.put(c.pos()[i], c.state()[i]);
        for (Map.Entry<Integer, String> e : stands.entrySet()) {
            Integer st = base.get(e.getKey());
            check(st != null && f.states[st].isAir(), "the base writes " + (st == null ? "nothing (the land)" : f.states[st]) + " in " + e.getValue());
        }
        // every variant of every overlay: neither block written
        Map<String, DungeonFile.Cells> variants = new LinkedHashMap<>();
        for (int i = 0; i < f.traps.size(); i++) for (DungeonFile.TrapVariant v : f.traps.get(i).variants()) variants.put("trap spot " + i + "'s " + v.kind() + " " + v.depth(), v.cells());
        for (DungeonFile.Puzzle p : f.puzzles) variants.put("the puzzle " + p.code(), p.cells());
        for (int i = 0; i < f.rooms.size(); i++) for (DungeonFile.RoomVariant v : f.rooms.get(i).variants()) variants.put("room " + i + "'s " + v.kind(), v.cells());
        check(variants.size() == 56 + 3 + 17, variants.size() + " overlay variants, not 76");
        for (Map.Entry<String, DungeonFile.Cells> e : variants.entrySet()) {
            int[] pos = e.getValue().pos();
            for (int i = 0; i < pos.length; i++) {
                if (stands.containsKey(pos[i])) check(false, e.getKey() + " writes " + f.states[e.getValue().state()[i]] + " in " + stands.get(pos[i]));
            }
        }
        // room 1 (the cutting room) keeps every kind, the office too, and every roll lays none of them where one stands
        List<String> kinds = f.rooms.get(1).variants().stream().map(DungeonFile.RoomVariant::kind).toList();
        check(kinds.size() == 6 && kinds.contains("office"), "room 1 keeps " + kinds + ", not six kinds with the office");
        Set<Integer> rolled = new HashSet<>();
        for (int s = 0; s < 20000; s++) {
            CopyRolls r = CopyRolls.roll(f, s * 0x9E3779B97F4A7C15L + 11);
            rolled.add(r.rooms()[1]);
            List<DungeonFile.Cells> laid = new ArrayList<>();
            for (int i = 0; i < r.traps().length; i++) if (r.traps()[i] >= 0) laid.add(f.traps.get(i).variants().get(r.traps()[i]).cells());
            if (r.puzzle() >= 0) laid.add(f.puzzles.get(r.puzzle()).cells());
            for (int i = 0; i < r.rooms().length; i++) if (r.rooms()[i] >= 0) laid.add(f.rooms.get(i).variants().get(r.rooms()[i]).cells());
            for (DungeonFile.Cells c : laid) for (int p : c.pos()) if (stands.containsKey(p)) check(false, "the roll " + r + " writes in " + stands.get(p));
        }
        check(rolled.size() == 6, "room 1 rolled only " + rolled.size() + " of its six kinds");
        h.succeed();
    }

    private static String cell(int p) {
        return DungeonFile.x(p) + "," + DungeonFile.y(p) + "," + DungeonFile.z(p);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_copy_far")
    public void the_counterweights_are_solved_by_hand_in_a_placed_copy(GameTestHelper h) {
        Copy c = new Copy(h, seedFor(h.getLevel(), structure(h.getLevel()), new ChunkPos(far(h, 6, 0)), COUNTERWEIGHTS), far(h, 6, 0), 2);
        c.placeAll();
        drive(h.startSequence().thenIdle(3), c)
                .thenExecute(c::finish)
                .thenSucceed();
    }

    /**
     * Steps that drive the copy's counterweights to a solve as a survival player's hands would (the stones that weigh
     * the gate's weight onto the pan, one each {@link #REST}), on {@code seq}. The puzzle must not solve before the last
     * stone rests. The plan is made when the first step runs, from the copy's seal then.
     */
    static GameTestSequence drive(GameTestSequence seq, Copy c) {
        ServerLevel level = c.level;
        CopyIndex index = CopyIndex.get(level);
        int[] weights = {1, 2, 3, 5, 8};
        List<int[]> moves = new ArrayList<>();
        Object[] held = new Object[3]; // the copy, the player, the gate's weight
        seq = seq.thenExecute(() -> {
            DungeonCopy copy = c.registered();
            int target = Counterweights.target(index.seal(copy.id()).seed(), weights, 4);
            int answer = 0;
            for (int m = 1; m < 32 && answer == 0; m++) {
                int sum = 0;
                for (int i = 0; i < 5; i++) if ((m >> i & 1) != 0) sum += weights[i];
                if (sum == target && Integer.bitCount(m) <= 4) answer = m;
            }
            check(answer != 0, "no four stones weigh the gate's " + target);
            int pan = 6;
            for (int i = 0; i < 5; i++) if ((answer >> i & 1) != 0) moves.add(new int[]{i, pan++});
            held[0] = copy;
            held[1] = c.player(GameType.SURVIVAL, copy.parts().puzzleSpots().get(6));
            held[2] = target;
        });
        for (int step = 0; step < 4; step++) {
            int k = step;
            seq = seq.thenExecuteAfter(REST, () -> {
                if (k >= moves.size()) return;
                DungeonCopy copy = (DungeonCopy) held[0];
                ServerPlayer p = (ServerPlayer) held[1];
                List<BlockPos> s = copy.parts().puzzleSpots();
                int[] mv = moves.get(k);
                check(index.isSealed(copy.id()), "the puzzle solved before its last stone was set");
                BlockPos from = s.get(mv[0]), to = s.get(mv[1]);
                check(PuzzlePieceBlock.weight(level, from) == weights[mv[0]], "the stone of " + weights[mv[0]] + " is not at its sill spot");
                use(level, p, from);
                check(level.getBlockState(from).getValue(PuzzlePieceBlock.LIFTED), "a hand did not lift the stone of " + weights[mv[0]]);
                use(level, p, to.below());
                check(level.getBlockState(to).getBlock() instanceof PuzzlePieceBlock, "the stone of " + weights[mv[0]] + " did not go to the pan");
            });
        }
        // the last stone rests MOVE_TICKS after it was set; waited for (within the test's time) rather than counted
        return seq.thenIdle(REST).thenWaitUntil(() -> {
            DungeonCopy copy = (DungeonCopy) held[0];
            if (!index.seal(copy.id()).puzzleSolved()) {
                StringBuilder b = new StringBuilder();
                List<BlockPos> s = copy.parts().puzzleSpots();
                for (int i = 0; i < 14; i++) {
                    BlockState st = level.getBlockState(s.get(i));
                    b.append(i).append('=').append(st.getBlock() instanceof PuzzlePieceBlock ? "stone" + PuzzlePieceBlock.weight(level, s.get(i)) + (st.getValue(PuzzlePieceBlock.LIFTED) ? "L" : "")
                            + (PuzzlePieceBlock.isMoving(level, s.get(i)) ? "M" : "") : st.getBlock() instanceof MarkedTileBlock ? "tile:" + st.getValue(MarkedTileBlock.LIGHT) : BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath()).append(' ');
                }
                b.append("gate0=").append(level.getBlockState(s.get(14)).getValue(MarkedTileBlock.LIGHT));
                for (int i = 0; i < 10; i++) b.append(" t").append(i).append(new ChunkPos(s.get(i))).append(level.shouldTickBlocksAt(s.get(i)))
                        .append(level.getBlockEntity(s.get(i)) == null ? "" : level.getBlockEntity(s.get(i)).saveWithoutMetadata().toString());
                b.append(" now=").append(level.getGameTime());
                throw new GameTestAssertException("the pan holding the gate's " + held[2] + " has not solved the copy's puzzle: " + b);
            }
        }).thenExecute(() -> {
            DungeonCopy copy = (DungeonCopy) held[0];
            check(!index.isSealed(copy.id()), "the solved copy is still sealed");
            check(level.getBlockState(copy.parts().puzzleSpots().get(14)).getValue(MarkedTileBlock.LIGHT) == MarkedTileBlock.Light.SOLVED, "the gate is not gold after the solve");
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_copy_far")
    public void a_copy_whose_puzzle_room_loads_last_registers_without_loading_it_and_its_puzzle_catches_up(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        StructureStart start = generate(level, structure(level), seedFor(level, structure(level), new ChunkPos(far(h, 7, 0)), COUNTERWEIGHTS), new ChunkPos(far(h, 7, 0)));
        Copy c = new Copy(h, start, far(h, 7, 0), 2, false);
        CopyRecord r = c.record();
        Set<ChunkPos> puzzleChunks = new LinkedHashSet<>();
        for (BlockPos p : r.parts().puzzleSpots()) puzzleChunks.add(new ChunkPos(p));
        List<ChunkPos> rest = c.chunks.stream().filter(x -> !puzzleChunks.contains(x)).toList();
        check(!rest.isEmpty(), "every chunk of the copy holds a puzzle spot");
        ChunkPos[] last = puzzleChunks.toArray(new ChunkPos[0]);
        for (ChunkPos p : last) check(!level.hasChunk(p.x, p.z), "the puzzle room's chunk " + p + " is loaded before the test");
        watch(last);
        // every other chunk first (loaded, not ticking, so the puzzle room's chunk is not loaded with them)
        for (ChunkPos p : rest) hold(level, p, 0);
        for (ChunkPos p : rest) {
            BoundingBox part = within(c.box, p);
            clear(level, part);
            fillLand(level, part, c.origin().getY());
        }
        for (ChunkPos p : rest) c.placeChunk(p);
        CopyIndex index = CopyIndex.get(level);
        GameTestSequence seq = h.startSequence()
                .thenExecuteAfter(2, () -> {
                    // registered and rolled with the puzzle room not loaded, and nothing loaded it
                    DungeonCopy copy = c.registered();
                    check(copy.parts().puzzle().equals(Counterweights.ID) && index.isSealed(copy.id()), "the copy registered without its puzzle or unsealed");
                    for (ChunkPos p : last) {
                        check(!LOADED.contains(p.toLong()), "the puzzle room's chunk " + p + " loaded (a LevelChunk) before it was asked for");
                        check(!level.hasChunk(p.x, p.z), "the puzzle room's chunk " + p + " is loaded before it was asked for");
                    }
                    unwatch(last);
                    // now the puzzle room loads (every chunk ticking) and is written last
                    for (ChunkPos p : c.chunks) hold(level, p, 2);
                    for (ChunkPos p : rest) release(level, p, 0);
                    for (ChunkPos p : last) {
                        BoundingBox part = within(c.box, p);
                        clear(level, part, false);
                        fillLand(level, part, c.origin().getY());
                        c.placeChunk(p);
                    }
                })
                .thenWaitUntil(() -> {
                    DungeonCopy copy = c.registered();
                    int target = Counterweights.target(index.seal(copy.id()).seed(), new int[]{1, 2, 3, 5, 8}, 4);
                    List<BlockPos> s = copy.parts().puzzleSpots();
                    for (int k = 0; k < 17; k++) {
                        BlockState tile = level.getBlockState(s.get(k + 14));
                        if (!(tile.getBlock() instanceof MarkedTileBlock)) throw new GameTestAssertException("gate tile " + k + " at " + s.get(k + 14) + " is " + tile);
                        if (tile.getValue(MarkedTileBlock.LIGHT) != (k < target ? MarkedTileBlock.Light.HALF : MarkedTileBlock.Light.DIM)) {
                            throw new GameTestAssertException("the gate has not caught up with the first roll yet");
                        }
                    }
                })
                .thenExecute(() -> check(index.all().stream().filter(x -> x.box().equals(c.box)).count() == 1, "the copy registered twice"));
        drive(seq, c)
                .thenExecute(c::finish)
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 300, batch = "dbl_copy_far")
    public void a_copy_moved_as_region_guard_moves_it_is_written_and_registered_where_it_was_moved(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        // made at a chunk far from where it will stand, then every piece moved (not to a chunk's middle), as Region Guard does
        ChunkPos madeAt = new ChunkPos(far(h, 8, 0).offset(-160, 0, 160));
        StructureStart start = generate(level, structure(level), 500L, madeAt);
        CopyPiece p = piece(start);
        CopyRecord atMade = p.record(STRUCTURE.toString());
        BlockPos to = far(h, 8, 0).offset(5, 0, -3);
        Copy c = new Copy(h, start, to, 0, true);
        CopyRecord moved = c.record();
        BlockPos d = to.subtract(atMade.origin());
        check(moved.origin().equals(to) && moved.box().equals(atMade.box().moved(d.getX(), d.getY(), d.getZ())), "the record did not move with the pieces");
        c.placeAll();
        check(!level.hasChunk(madeAt.x, madeAt.z), "the copy loaded the chunk it was made at");
        h.startSequence().thenExecuteAfter(2, () -> {
            try {
                DungeonCopy copy = c.registered();
                check(copy.box().equals(moved.box()) && copy.parts().legendaryChest().equals(atMade.parts().legendaryChest().offset(d)) && copy.entrance().equals(atMade.entrance().offset(d)),
                        "the copy registered where it was made, not where it was moved");
                check(CopyIndex.get(level).byKey(atMade.key(level.dimension())) == null, "a copy is registered where the start was made");
                for (Map.Entry<BlockPos, Integer> e : c.piece.cells().entrySet()) {
                    BlockState want = c.file.state(c.piece.rolls().palette(), e.getValue()), got = level.getBlockState(e.getKey());
                    check(holds(level, e.getKey(), want), "the moved copy's " + e.getKey() + " holds " + got + ", not " + want);
                }
                check(ProtectedSpots.LEGENDARY_TABLE.equals(tableAt(level, copy.parts().legendaryChest())), "the moved copy's Legendary chest is not where it says");
            } finally {
                c.finish();
            }
        }).thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 300, batch = "dbl_copy_far")
    public void a_legendary_chest_no_copy_knows_refuses_every_hand_until_its_copy_registers(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Copy c = new Copy(h, 600L, far(h, 9, 0), 0);
        c.placeAll();
        // the same tick: written but not registered yet
        BlockPos legendary = c.record().parts().legendaryChest();
        check(CopyIndex.get(level).byKey(c.key()) == null, "the copy registered before the tick ended (the test proves nothing)");
        BossAltarGameTests.Listening survival = (BossAltarGameTests.Listening) c.player(GameType.SURVIVAL, legendary);
        BossAltarGameTests.Listening creative = (BossAltarGameTests.Listening) c.player(GameType.CREATIVE, legendary);
        for (ServerPlayer p : List.of(survival, creative)) {
            use(level, p, legendary);
            check(itemsShown(p) == -1, "the unregistered Legendary chest opened for a " + p.gameMode.getGameModeForPlayer().getName() + " player");
        }
        check(survival.lastKey().equals("message.bsp_dungeons_bosses_loot.seal.holds"), "the refusal said " + survival.lastKey());
        check(ProtectedSpots.LEGENDARY_TABLE.equals(tableAt(level, legendary)), "a refused hand took the chest's table");
        // a Basic chest of the same copy opens (only the Legendary table is refused)
        BlockPos basic = c.record().tables().entrySet().stream().filter(e -> e.getValue().endsWith("dungeon_basic")).findFirst().orElseThrow().getKey();
        ServerPlayer opener = c.player(GameType.SURVIVAL, basic);
        use(level, opener, basic);
        check(itemsShown(opener) > 0, "a Basic chest of the unregistered copy did not open");
        opener.closeContainer();
        // a loose Lootr chest with the Legendary table, outside every copy, refuses too; with the Mid table it opens
        BlockPos loose = new BlockPos(c.box.getCenter().getX(), c.box.maxY() + 3, c.box.getCenter().getZ()), looseMid = loose.east(2);
        for (BlockPos p : List.of(loose, looseMid)) {
            level.setBlock(p.above(), Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(p, BuiltInRegistries.BLOCK.get(LOOTR_CHEST).defaultBlockState(), 2);
        }
        ((RandomizableContainerBlockEntity) level.getBlockEntity(loose)).setLootTable(new ResourceLocation(ProtectedSpots.LEGENDARY_TABLE), 1L);
        ((RandomizableContainerBlockEntity) level.getBlockEntity(looseMid)).setLootTable(new ResourceLocation(BspDungeonsBossesLoot.MODID, "chests/dungeon_mid"), 1L);
        use(level, creative, loose);
        check(itemsShown(creative) == -1, "a loose Legendary chest opened for a creative player");
        InteractionResult res = use(level, survival, looseMid);
        check(itemsShown(survival) > 0, "a loose Mid chest did not open: " + res + " " + survival.containerMenu + " " + level.getBlockState(looseMid) + " " + level.getBlockEntity(looseMid)
                + " " + (level.getBlockEntity(looseMid) == null ? "" : level.getBlockEntity(looseMid).saveWithoutMetadata()) + " above " + level.getBlockState(looseMid.above()));
        survival.closeContainer();
        for (BlockPos p : List.of(loose, looseMid)) {
            Clearable.tryClear(level.getBlockEntity(p));
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        h.startSequence().thenExecuteAfter(2, () -> {
            try {
                // registered: sealed, so survival is refused by the seal and creative opens it (D223); unsealed, survival opens it once
                DungeonCopy copy = c.registered();
                check(CopyIndex.get(level).legendaryChestAt(legendary) == copy, "the registered copy does not know its Legendary chest");
                use(level, survival, legendary);
                check(itemsShown(survival) == -1, "the sealed Legendary chest opened for a survival player");
                use(level, creative, legendary);
                check(itemsShown(creative) > 0, "the registered copy's sealed chest did not open for a creative player (D223)");
                creative.closeContainer();
                CopySeals.puzzleSolved(level, copy.id());
                use(level, survival, legendary);
                int first = itemsShown(survival);
                check(first > 0 && takeAllAndClose(survival) == first, "the unsealed Legendary chest gave the survival player " + first);
                use(level, survival, legendary);
                check(itemsShown(survival) == 0, "a second open gave the survival player Legendary loot again");
                survival.closeContainer();
            } finally {
                c.finish();
            }
        }).thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 1200, batch = "dbl_copy_far")
    public void the_middle_chunks_load_registers_a_copy_the_queue_never_saw(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        DungeonStructure structure = structure(level);
        ChunkPos middle = new ChunkPos(far(h, 10, 0));
        check(!level.hasChunk(middle.x, middle.z), "the middle chunk is loaded before the test");
        // a start kept in its middle chunk, as worldgen keeps it, whose chunks were never written (a server stopped first)
        StructureStart start = generate(level, structure, 700L, middle);
        CopyPiece p = piece(start);
        CopyRecord r = p.record(STRUCTURE.toString());
        check(new ChunkPos(r.origin()).equals(middle), "the copy's middle is not its start's chunk");
        String key = r.key(level.dimension());
        CopyIndex index = CopyIndex.get(level);
        List<ChunkPos> others = chunksOf(r.box()).stream().filter(x -> !x.equals(middle)).toList();
        hold(level, middle, 0);
        LevelChunk chunk = level.getChunk(middle.x, middle.z);
        chunk.setStartForStructure(structure, start);
        chunk.setUnsaved(true);
        watch(middle);
        watch(others.toArray(new ChunkPos[0]));
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    check(index.byKey(key) == null, "the copy registered with no chunk written and no load");
                    release(level, middle, 0);
                })
                .thenWaitUntil(() -> {
                    if (!UNLOADED.contains(middle.toLong())) throw new GameTestAssertException("the middle chunk has not unloaded yet");
                })
                .thenExecute(() -> {
                    check(index.byKey(key) == null, "the copy registered when its middle chunk unloaded");
                    hold(level, middle, 0); // loads it again from the world's save
                })
                .thenWaitUntil(() -> {
                    if (index.byKey(key) == null) throw new GameTestAssertException("the copy is not registered after its middle chunk loaded");
                })
                .thenExecute(() -> {
                    try {
                        DungeonCopy copy = index.byKey(key);
                        check(copy.box().equals(r.box()) && copy.parts().equals(r.parts()) && index.isSealed(copy.id()), "the backup registered another copy than the record");
                        for (ChunkPos o : others) check(!LOADED.contains(o.toLong()), "registering from the middle chunk loaded the copy's chunk " + o);
                        check(index.all().stream().filter(x -> x.box().equals(r.box())).count() == 1, "the backup registered the copy twice");
                        // loaded again: never a second copy
                        CopyRegistrar.offer(level.dimension(), r);
                        CopyRegistrar.drain(level.getServer());
                        check(index.all().stream().filter(x -> x.box().equals(r.box())).count() == 1, "a second offer registered the copy again");
                        index.remove(copy.id());
                    } finally {
                        LevelChunk again = level.getChunk(middle.x, middle.z);
                        Map<Structure, StructureStart> starts = new HashMap<>(again.getAllStarts());
                        starts.remove(structure);
                        again.setAllStarts(starts);
                        again.setUnsaved(true);
                        release(level, middle, 0);
                        unwatch(middle);
                        unwatch(others.toArray(new ChunkPos[0]));
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 300, batch = "dbl_copy_far")
    public void place_structure_places_and_registers_the_test_copy(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos at = far(h, 11, 0);
        ChunkPos chunk = new ChunkPos(at);
        // the copy /place makes there (the world's seed), to know its box and key beforehand
        StructureStart same = generateAsRolled(level, structure(level), level.getSeed(), chunk);
        CopyRecord r = piece(same).record(STRUCTURE.toString());
        List<ChunkPos> chunks = chunksOf(r.box());
        for (ChunkPos c : chunks) hold(level, c, 0);
        // the flat land there, kept to be put back
        Map<BlockPos, BlockState> land = new HashMap<>();
        for (BlockPos p : BlockPos.betweenClosed(r.box().minX(), r.box().minY(), r.box().minZ(), r.box().maxX(), r.box().maxY(), r.box().maxZ())) {
            BlockState s = level.getBlockState(p);
            if (!s.isAir()) land.put(p.immutable(), s);
        }
        CommandSourceStack op = level.getServer().createCommandSourceStack().withLevel(level).withPosition(Vec3.atCenterOf(at)).withPermission(4).withSuppressedOutput();
        int result = level.getServer().getCommands().performPrefixedCommand(op, "place structure " + STRUCTURE + " " + at.getX() + " " + at.getY() + " " + at.getZ());
        check(result > 0, "/place structure failed");
        h.startSequence().thenExecuteAfter(2, () -> {
            try {
                DungeonCopy copy = CopyIndex.get(level).byKey(r.key(level.dimension()));
                check(copy != null && copy.box().equals(r.box()), "/place structure's copy is not registered with its box");
                check(r.box().minY() >= level.getMinBuildHeight(), "the copy reaches below the world");
                check(ProtectedSpots.LEGENDARY_TABLE.equals(tableAt(level, copy.parts().legendaryChest())), "/place structure's Legendary chest is not where the copy says");
                // the world's seed rolls any puzzle of the pool here (DBL-8a2): the one it rolled stands where the copy says
                BlockState first = level.getBlockState(copy.parts().puzzleSpots().get(0));
                check(com.mrgregles.bsp_dungeons_bosses_loot.puzzle.RailYard.ID.equals(copy.parts().puzzle()) ? first.getBlock() instanceof net.minecraft.world.level.block.BaseRailBlock
                        : first.getBlock() instanceof PuzzlePieceBlock, "/place structure's puzzle " + copy.parts().puzzle() + " is not where the copy says: " + first);
                CopyIndex.get(level).remove(copy.id());
            } finally {
                for (BlockPos p : BlockPos.betweenClosed(r.box().minX(), r.box().minY(), r.box().minZ(), r.box().maxX(), r.box().maxY(), r.box().maxZ())) {
                    BlockState want = land.getOrDefault(p, Blocks.AIR.defaultBlockState());
                    if (level.getBlockState(p) == want) continue;
                    Clearable.tryClear(level.getBlockEntity(p));
                    level.setBlock(p, want, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
                for (Entity e : level.getEntities((Entity) null, AABB.of(r.box().inflatedBy(1)), e -> !(e instanceof ServerPlayer))) e.discard();
                for (ChunkPos c : chunks) release(level, c, 0);
            }
        }).thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 300, batch = "dbl_copy_far")
    public void a_copys_chests_hand_each_player_their_loot_once_and_a_survival_player_cannot_break_one(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Copy c = new Copy(h, 800L, far(h, 12, 0), 0);
        c.placeAll();
        Set<UUID> old = new HashSet<>();
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, AABB.of(c.box.inflatedBy(2)))) old.add(e.getUUID());
        h.startSequence().thenExecuteAfter(2, () -> {
            try {
                c.registered();
                int tiers = 0;
                for (Map.Entry<BlockPos, String> e : c.record().tables().entrySet()) {
                    if (e.getValue().equals(ProtectedSpots.LEGENDARY_TABLE)) continue;
                    BlockPos chest = e.getKey();
                    ServerPlayer a = c.player(GameType.SURVIVAL, chest), b = c.player(GameType.ADVENTURE, chest);
                    use(level, a, chest);
                    int first = itemsShown(a);
                    check(first > 0 && takeAllAndClose(a) == first, "the " + e.getValue() + " chest gave the first player " + first);
                    use(level, a, chest);
                    check(itemsShown(a) == 0, "the " + e.getValue() + " chest gave the same player loot again");
                    a.closeContainer();
                    use(level, b, chest);
                    check(itemsShown(b) > 0, "the " + e.getValue() + " chest gave the second player none of their own");
                    b.closeContainer();
                    a.gameMode.destroyBlock(chest);
                    check(BuiltInRegistries.BLOCK.getKey(level.getBlockState(chest).getBlock()).equals(LOOTR_CHEST), "a survival player broke the " + e.getValue() + " chest");
                    tiers++;
                }
                check(tiers == 10, tiers + " chests opened, not 10");
                List<ItemEntity> dropped = level.getEntitiesOfClass(ItemEntity.class, AABB.of(c.box.inflatedBy(2)), e -> !old.contains(e.getUUID()));
                check(dropped.isEmpty(), "items dropped from the copy's chests: " + dropped);
            } finally {
                c.finish();
            }
        }).thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 300, batch = "dbl_copy_far")
    public void without_lootr_the_chests_are_vanilla_chests_with_the_same_tables_handing_out_their_loot_once(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        // the test copy as read where Lootr is absent, under an id of its own
        ResourceLocation id = new ResourceLocation(BspDungeonsBossesLoot.MODID, "carvers_deep/1s_without_lootr");
        CompoundTag root;
        try (InputStream in = level.getServer().getResourceManager().getResource(new ResourceLocation(BspDungeonsBossesLoot.MODID, "dungeons/carvers_deep/1s.nbt")).orElseThrow().open()) {
            root = NbtIo.readCompressed(in);
        } catch (Exception e) {
            throw new GameTestAssertException("the test copy does not read: " + e);
        }
        DungeonFile f = DungeonFile.of(id, root, false);
        for (BlockState s : f.states) check(!BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals("lootr"), "a Lootr block is left without Lootr: " + s);
        DungeonFile.put(f);
        DungeonStructure plain = new DungeonStructure(new Structure.StructureSettings(HolderSet.direct(), Map.of(), GenerationStep.Decoration.UNDERGROUND_STRUCTURES, TerrainAdjustment.NONE), id);
        BlockPos origin = far(h, 13, 0);
        Copy c = new Copy(h, generate(level, plain, 900L, new ChunkPos(origin)), origin, 0, true) {
            @Override
            CopyRecord record() {
                return piece.record(id.toString());
            }
        };
        c.placeAll();
        CopyRecord r = c.record();
        BlockPos legendary = r.parts().legendaryChest();
        ServerPlayer a = c.player(GameType.SURVIVAL, legendary), b = c.player(GameType.SURVIVAL, legendary);
        check(level.getBlockState(legendary).is(Blocks.CHEST) && ProtectedSpots.LEGENDARY_TABLE.equals(tableAt(level, legendary)), "the Legendary chest is " + level.getBlockState(legendary));
        use(level, a, legendary);
        check(itemsShown(a) == -1, "the unregistered vanilla Legendary chest opened");
        Set<UUID> old = new HashSet<>();
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, AABB.of(c.box.inflatedBy(2)))) old.add(e.getUUID());
        h.startSequence().thenExecuteAfter(2, () -> {
            try {
                DungeonCopy copy = CopyIndex.get(level).byKey(r.key(level.dimension()));
                check(copy != null, "the copy without Lootr did not register");
                for (Map.Entry<BlockPos, String> e : r.tables().entrySet()) {
                    check(level.getBlockState(e.getKey()).is(Blocks.CHEST) && tableAt(level, e.getKey()).equals(e.getValue()), "the chest at " + e.getKey() + " is not a vanilla chest with " + e.getValue());
                }
                use(level, a, legendary);
                check(itemsShown(a) == -1, "the sealed vanilla Legendary chest opened");
                CopySeals.puzzleSolved(level, copy.id());
                Set<String> basics = new HashSet<>();
                for (BlockPos chest : r.tables().keySet()) {
                    use(level, a, chest);
                    if (r.tables().get(chest).endsWith("dungeon_basic")) basics.add(contents(a));
                    int first = itemsShown(a);
                    check(first > 0 && takeAllAndClose(a) == first, "the vanilla chest at " + chest + " gave " + first);
                    use(level, b, chest);
                    check(itemsShown(b) == 0, "the vanilla chest at " + chest + " handed out its loot a second time");
                    b.closeContainer();
                    check(tableAt(level, chest).isEmpty(), "the opened chest still carries its table");
                    a.gameMode.destroyBlock(chest);
                    check(level.getBlockState(chest).is(Blocks.CHEST), "a survival player broke the vanilla chest at " + chest);
                }
                check(level.getEntitiesOfClass(ItemEntity.class, AABB.of(c.box.inflatedBy(2)), e -> !old.contains(e.getUUID())).isEmpty(), "items dropped from the vanilla chests");
                // each chest rolls its loot from its own seed: the five Basic chests do not all hold the same
                check(basics.size() > 1, "every Basic chest held the same loot: " + basics);
            } finally {
                c.finish();
            }
        }).thenSucceed();
    }
}
