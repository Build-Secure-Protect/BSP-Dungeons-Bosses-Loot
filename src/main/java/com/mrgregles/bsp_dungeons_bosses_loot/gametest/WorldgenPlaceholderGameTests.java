package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.BossAltarBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.VaultDoorBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyPiece;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRolls;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonFile;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.MirrorShadeBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.WatcherStatueBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepFormGameTests.file;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * Worldgen's placeholder block entities at a copy's cells (DBL-3c3, D383, D486, D487). Worldgen writes into chunks still
 * being made ({@link ProtoChunk}): a block that can hold a block entity gets a placeholder there, made real when the
 * chunk becomes whole, and the game warns where the block then makes none (the other parts of the altar, the vault door,
 * the statue and the mirror). A real block entity the land made earlier stays under any new block that holds one.
 *
 * <p>These tests write a whole copy into proto chunks of their own, never part of the level (nothing is read, written or
 * loaded in it), through real {@link WorldGenRegion}s of 3 × 3 of them centred on each chunk written, as worldgen does;
 * then make each chunk whole with the game's own {@link LevelChunk} and ask it for every pending block entity, as the game
 * does when a chunk is finished, catching the game's warnings.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class WorldgenPlaceholderGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final String FORM = "1s";
    private static final BlockPos CORNER = new BlockPos(48_000 + 5, 0, 48_000 + 9);
    private static final List<String> LOGGERS = List.of(LevelChunk.class.getName(), WorldGenRegion.class.getName());

    /** The game's warnings while it is attached to the chunk and region loggers. */
    static final class Catch extends AbstractAppender implements AutoCloseable {
        final List<String> lines = Collections.synchronizedList(new ArrayList<>());

        Catch() {
            super("dbl-worldgen-placeholder-catch", null, null, true, Property.EMPTY_ARRAY);
            start();
            for (String name : LOGGERS) ((Logger) LogManager.getLogger(name)).addAppender(this);
        }

        @Override
        public void append(LogEvent event) {
            if (event.getLevel().isMoreSpecificThan(org.apache.logging.log4j.Level.WARN)) lines.add(event.getMessage().getFormattedMessage());
        }

        @Override
        public void close() {
            for (String name : LOGGERS) ((Logger) LogManager.getLogger(name)).removeAppender(this);
            stop();
        }
    }

    /** Proto chunks of the test's own, made on first use at worldgen's step, never part of the level. */
    static final class Protos {
        final ServerLevel level;
        final Map<ChunkPos, ProtoChunk> chunks = new LinkedHashMap<>();

        Protos(ServerLevel level) {
            this.level = level;
        }

        ProtoChunk at(ChunkPos k) {
            return chunks.computeIfAbsent(k, c -> {
                ProtoChunk p = new ProtoChunk(c, UpgradeData.EMPTY, level, level.registryAccess().registryOrThrow(Registries.BIOME), null);
                p.setStatus(ChunkStatus.FEATURES);
                return p;
            });
        }

        ProtoChunk at(BlockPos pos) {
            return at(new ChunkPos(pos));
        }

        /** A worldgen region of the 3 × 3 chunks round {@code k}, as worldgen makes one to write a chunk's structures. */
        WorldGenRegion region(ChunkPos k) {
            List<ChunkAccess> around = new ArrayList<>();
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) around.add(at(new ChunkPos(k.x + dx, k.z + dz)));
            WorldGenRegion region = new WorldGenRegion(level, around, ChunkStatus.FEATURES, 0);
            check(region.getCenter().equals(k), "the region is not centred on " + k);
            return region;
        }

        /** Every chunk {@code piece} reaches written through its own region, as worldgen writes a structure's chunks. */
        void write(CopyPiece piece) {
            BoundingBox box = piece.getBoundingBox();
            for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
                ChunkPos k = new ChunkPos(cx, cz);
                WorldGenRegion region = region(k);
                BoundingBox chunkBox = new BoundingBox(k.getMinBlockX(), level.getMinBuildHeight(), k.getMinBlockZ(), k.getMaxBlockX(), level.getMaxBuildHeight() - 1, k.getMaxBlockZ());
                piece.postProcess(region, level.structureManager().forWorldGenRegion(region), level.getChunkSource().getGenerator(), RandomSource.create(k.toLong()), chunkBox, k, box.getCenter());
            }
        }

        /** Each chunk made whole by the game's own code, every pending block entity asked for as the game does then. */
        Map<ChunkPos, LevelChunk> whole() {
            Map<ChunkPos, LevelChunk> out = new HashMap<>();
            for (Map.Entry<ChunkPos, ProtoChunk> e : chunks.entrySet()) {
                LevelChunk chunk = new LevelChunk(level, e.getValue(), null);
                for (BlockPos p : List.copyOf(chunk.getBlockEntitiesPos())) chunk.getBlockEntity(p);
                out.put(e.getKey(), chunk);
            }
            return out;
        }
    }

    static boolean makes(BlockState state, BlockPos pos) {
        return state.getBlock() instanceof EntityBlock block && block.newBlockEntity(pos, state) != null;
    }

    static boolean isPart(BlockState state, Class<? extends Block> kind, BlockPos pos) {
        return kind.isInstance(state.getBlock()) && !makes(state, pos);
    }

    /** The test's copy of 1S: its own rolls, with a statue and a mirror rolled, and arrow traps where the spot has them. */
    static CopyPiece piece(DungeonFile f) {
        CopyRolls rolled = CopyRolls.roll(f, 20261221L);
        int[] traps = rolled.traps().clone();
        boolean statue = false, mirror = false;
        for (int i = 0; i < traps.length; i++) {
            List<DungeonFile.TrapVariant> variants = f.traps.get(i).variants();
            int s = variantWith(f, rolled.palette(), variants, st -> st.getBlock() instanceof WatcherStatueBlock);
            int m = variantWith(f, rolled.palette(), variants, st -> st.getBlock() instanceof MirrorShadeBlock);
            int a = variantWith(f, rolled.palette(), variants, st -> st.is(Blocks.DISPENSER));
            if (!statue && s >= 0) {
                traps[i] = s;
                statue = true;
            } else if (!mirror && m >= 0) {
                traps[i] = m;
                mirror = true;
            } else if (a >= 0) {
                traps[i] = a;
            }
        }
        check(statue && mirror, FORM + " rolls no Watcher Statue or no Mirror Shade at any trap spot");
        CopyRolls rolls = new CopyRolls(traps, rolled.puzzle(), rolled.rooms(), rolled.palette());
        check(rolls.fits(f), "the test's rolls do not fit " + FORM);
        return new CopyPiece(f, CORNER, 20261221L, rolls);
    }

    static int variantWith(DungeonFile f, int palette, List<DungeonFile.TrapVariant> variants, Predicate<BlockState> wanted) {
        for (int v = 0; v < variants.size(); v++) for (int s : variants.get(v).cells().state()) if (wanted.test(f.state(palette, s))) return v;
        return -1;
    }

    /** The first cell the copy writes (its last write there) whose state passes {@code wanted}. */
    static BlockPos cellWith(Map<BlockPos, BlockState> written, java.util.function.BiPredicate<BlockPos, BlockState> wanted, String what) {
        for (Map.Entry<BlockPos, BlockState> e : written.entrySet()) if (wanted.test(e.getKey(), e.getValue())) return e.getKey();
        throw new net.minecraft.gametest.framework.GameTestAssertException(FORM + " writes no " + what);
    }

    static Map<BlockPos, BlockState> written(CopyPiece piece, DungeonFile f) {
        Map<BlockPos, BlockState> out = new LinkedHashMap<>();
        for (Map.Entry<BlockPos, Integer> e : piece.cells().entrySet()) out.put(e.getKey(), f.state(piece.rolls().palette(), e.getValue()));
        return out;
    }

    /** The game's own warning, caught: a placeholder left at a mirror's upper half and made whole (the catch works). */
    static void catchWorks(ServerLevel level, BlockState upper) {
        Protos p = new Protos(level);
        BlockPos at = new BlockPos(-48_000 + 3, 10, -48_000 + 3);
        WorldGenRegion region = p.region(new ChunkPos(at));
        try (Catch c = new Catch()) {
            region.setBlock(at, upper, Block.UPDATE_CLIENTS);
            check(p.at(at).getBlockEntityNbt(at) != null, "worldgen left no placeholder at a mirror's upper half written by hand");
            p.whole();
            check(c.lines.stream().anyMatch(l -> l.startsWith("Tried to load a block entity for block") && l.contains(at.toString())),
                    "the game's warning for a placeholder at a mirror's upper half was not caught: " + c.lines);
        }
    }

    @GameTest(template = EMPTY, batch = "dbl_worldgen_placeholders")
    public void a_copy_made_in_worldgen_leaves_no_placeholder_at_its_parts_and_logs_nothing(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        DungeonFile f = file(FORM);
        CopyPiece piece = piece(f);
        Map<BlockPos, BlockState> written = written(piece, f);
        Map<BlockPos, Integer> cells = piece.cells();
        BlockPos mirrorUpper = cellWith(written, (p, s) -> isPart(s, MirrorShadeBlock.class, p), "Mirror Shade upper half");
        catchWorks(level, written.get(mirrorUpper));

        Protos p = new Protos(level);
        Map<ChunkPos, LevelChunk> whole;
        List<String> placing, finishing;
        try (Catch c = new Catch()) {
            p.write(piece);
            placing = List.copyOf(c.lines);
            c.lines.clear();
            // before the chunks are whole: a placeholder or a real block entity exactly where the written block makes one
            for (Map.Entry<BlockPos, BlockState> e : written.entrySet()) {
                BlockPos pos = e.getKey();
                ProtoChunk chunk = p.at(pos);
                boolean held = chunk.getBlockEntity(pos) != null || chunk.getBlockEntityNbt(pos) != null;
                check(held == makes(chunk.getBlockState(pos), pos), "in worldgen, " + chunk.getBlockState(pos) + " at " + pos + (held ? " holds a block entity or a placeholder" : " holds none"));
            }
            whole = p.whole();
            finishing = List.copyOf(c.lines);
        }
        check(placing.isEmpty(), "writing the copy in worldgen logged " + placing.size() + " warnings: " + first(placing));
        check(finishing.isEmpty(), "the copy's chunks made whole logged " + finishing.size() + " warnings: " + first(finishing));

        Map<String, Integer> parts = new LinkedHashMap<>();
        int held = 0, chests = 0, dispensers = 0;
        for (Map.Entry<BlockPos, BlockState> e : written.entrySet()) {
            BlockPos pos = e.getKey();
            LevelChunk chunk = whole.get(new ChunkPos(pos));
            BlockState state = chunk.getBlockState(pos);
            check(state == e.getValue(), "the copy wrote " + state + " at " + pos + ", not " + e.getValue());
            BlockEntity be = chunk.getBlockEntity(pos);
            if (!makes(state, pos)) {
                check(be == null, "a stray " + (be == null ? "" : typeOf(be)) + " block entity at " + state + " " + pos);
                if (state.getBlock() instanceof EntityBlock) parts.merge(state.getBlock().getClass().getSimpleName(), 1, Integer::sum);
                continue;
            }
            check(be != null && be.getType().isValid(state), "the copy's " + state + " at " + pos + " holds " + (be == null ? "no block entity" : "a " + typeOf(be) + " block entity"));
            held++;
            CompoundTag data = f.blockData[cells.get(pos)];
            CompoundTag saved = be.saveWithoutMetadata();
            if (data != null && data.contains("LootTable")) {
                check(data.getString("LootTable").equals(saved.getString("LootTable")), "the chest at " + pos + " carries the table " + saved.getString("LootTable") + ", not " + data.getString("LootTable"));
                chests++;
            }
            if (state.is(Blocks.DISPENSER)) {
                check(be instanceof Container box && !box.isEmpty(), "the dispenser at " + pos + " lost its arrows");
                dispensers++;
            }
        }
        for (Class<? extends Block> kind : List.of(BossAltarBlock.class, VaultDoorBlock.class, WatcherStatueBlock.class, MirrorShadeBlock.class)) {
            check(parts.getOrDefault(kind.getSimpleName(), 0) > 0, "the test's copy writes no part of a " + kind.getSimpleName() + " that holds none");
        }
        check(chests >= 11 && dispensers > 0, "the copy's ordinary block entities were not all looked at: " + chests + " chests, " + dispensers + " dispensers");
        BspDungeonsBossesLoot.LOGGER.info("DBL-3c3: {} written in worldgen: parts without a block entity {}, none with a placeholder; {} block entities kept ({} chests with their tables, {} dispensers with their arrows); no warning",
                FORM, parts, held, chests, dispensers);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "dbl_worldgen_placeholders")
    public void in_worldgen_the_land_s_block_entities_under_a_copy_give_way_to_the_copy_s_own(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        DungeonFile f = file(FORM);
        CopyPiece piece = piece(f);
        Map<BlockPos, BlockState> written = written(piece, f);
        Map<BlockPos, Integer> cells = piece.cells();
        BlockPos chest = cellWith(written, (p, s) -> {
            CompoundTag d = f.blockData[cells.get(p)];
            return d != null && d.contains("LootTable");
        }, "chest with a table");
        BlockPos statue = cellWith(written, (p, s) -> s.getBlock() instanceof WatcherStatueBlock && makes(s, p), "Watcher Statue lower half");
        BlockPos mirrorUpper = cellWith(written, (p, s) -> isPart(s, MirrorShadeBlock.class, p), "Mirror Shade upper half");
        BlockPos altarPart = cellWith(written, (p, s) -> isPart(s, BossAltarBlock.class, p), "Boss Altar part without a block entity");
        BlockPos plain = cellWith(written, (p, s) -> !(s.getBlock() instanceof EntityBlock) && !s.isAir(), "plain solid block");
        BlockPos outside = null;
        BoundingBox box = piece.getBoundingBox();
        for (int y = box.minY(); outside == null && y <= box.maxY(); y++) {
            for (int x = box.minX(); outside == null && x <= box.maxX(); x++) {
                BlockPos q = new BlockPos(x, y, box.minZ() - 1);
                if ((q.getZ() >> 4) == (box.minZ() >> 4) && !written.containsKey(q)) outside = q;
            }
        }
        if (outside == null) {
            for (int y = box.minY(); outside == null && y <= box.maxY(); y++) for (int x = box.minX(); outside == null && x <= box.maxX(); x++) for (int z = box.minZ(); outside == null && z <= box.maxZ(); z++) {
                BlockPos q = new BlockPos(x, y, z);
                if (!written.containsKey(q)) outside = q;
            }
        }
        check(outside != null, "no land cell beside the copy in its chunks");

        Protos p = new Protos(level);
        // the land as earlier features leave it: real block entities (a chest with its contents, a spawner), a chest still a
        // placeholder, and a mirror's upper half (no block entity at all)
        BlockState chestState = Blocks.CHEST.defaultBlockState();
        landChest(p, chest, chestState);
        p.at(statue).setBlockState(statue, Blocks.SPAWNER.defaultBlockState(), false);
        p.at(statue).setBlockEntity(new SpawnerBlockEntity(statue, Blocks.SPAWNER.defaultBlockState()));
        landChest(p, mirrorUpper, chestState);
        p.at(plain).setBlockState(plain, chestState, false);
        p.at(plain).setBlockEntityNbt(dummy(plain));
        p.at(altarPart).setBlockState(altarPart, written.get(mirrorUpper), false);
        landChest(p, outside, chestState);

        Map<ChunkPos, LevelChunk> whole;
        List<String> lines;
        try (Catch c = new Catch()) {
            p.write(piece);
            whole = p.whole();
            lines = List.copyOf(c.lines);
        }
        check(lines.isEmpty(), "writing over the land's block entities logged " + lines.size() + " warnings: " + first(lines));
        BlockEntity atChest = whole.get(new ChunkPos(chest)).getBlockEntity(chest);
        BlockState chestWritten = written.get(chest);
        check(atChest != null && atChest.getType().isValid(chestWritten), "the copy's chest over a land chest holds " + (atChest == null ? "nothing" : "a " + typeOf(atChest)));
        check(atChest instanceof Container box2 && box2.isEmpty(), "the copy's chest over a land chest kept the land chest's contents");
        check(f.blockData[cells.get(chest)].getString("LootTable").equals(atChest.saveWithoutMetadata().getString("LootTable")), "the copy's chest over a land chest lost its table");
        BlockEntity atStatue = whole.get(new ChunkPos(statue)).getBlockEntity(statue);
        check(atStatue != null && atStatue.getType().isValid(written.get(statue)), "the copy's statue over a land spawner holds " + (atStatue == null ? "nothing" : "a " + typeOf(atStatue)));
        check(whole.get(new ChunkPos(mirrorUpper)).getBlockEntity(mirrorUpper) == null, "the mirror's upper half over a land chest kept the chest's block entity");
        check(whole.get(new ChunkPos(plain)).getBlockEntity(plain) == null && p.at(plain).getBlockEntityNbt(plain) == null, "the copy's " + written.get(plain) + " over a land chest's placeholder kept it");
        check(whole.get(new ChunkPos(altarPart)).getBlockEntity(altarPart) == null, "the altar's part over a land mirror's upper half holds a block entity");
        BlockEntity atOutside = whole.get(new ChunkPos(outside)).getBlockEntity(outside);
        check(atOutside instanceof ChestBlockEntity land && land.getItem(0).is(Items.DIAMOND), "the land's chest beside the copy at " + outside + " was touched: " + atOutside);
        h.succeed();
    }

    static String typeOf(BlockEntity be) {
        return String.valueOf(net.minecraft.world.level.block.entity.BlockEntityType.getKey(be.getType()));
    }

    static String first(List<String> lines) {
        return lines.isEmpty() ? "none" : lines.get(0);
    }

    static void landChest(Protos p, BlockPos at, BlockState chest) {
        p.at(at).setBlockState(at, chest, false);
        ChestBlockEntity be = new ChestBlockEntity(at, chest);
        be.setItem(0, new ItemStack(Items.DIAMOND));
        p.at(at).setBlockEntity(be);
    }

    static CompoundTag dummy(BlockPos at) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("x", at.getX());
        tag.putInt("y", at.getY());
        tag.putInt("z", at.getZ());
        tag.putString("id", "DUMMY");
        return tag;
    }
}
