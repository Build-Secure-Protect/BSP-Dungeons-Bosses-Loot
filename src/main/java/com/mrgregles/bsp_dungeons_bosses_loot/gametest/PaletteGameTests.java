package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.ProtectedSpots;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.TrapSpot;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyPiece;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRecord;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRolls;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonFile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.Copy;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.far;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.file;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.generate;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.holds;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.piece;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.seedFor;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.structure;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.tableAt;

/**
 * A palette rolled per copy (DBL-8a1; D440 to D446): the test copy's file carries the Carvers' Deep's three palettes (A
 * andesite and stone brick, B granite and mud brick, C tuff and deepslate) side by side; each copy rolls one at even odds
 * from its seed, after its other rolls, saves it with its piece, and writes only that palette's blocks. The placed copies
 * stand in far land as in {@link DungeonStructureGameTests} (slots 22 to 24 of its strips), in its batch.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class PaletteGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    /** The test copy's file as written, to read again in other forms. */
    private static CompoundTag root(ServerLevel level) {
        try (InputStream in = level.getServer().getResourceManager().getResource(new ResourceLocation(BspDungeonsBossesLoot.MODID, "dungeons/carvers_deep/1s.nbt")).orElseThrow().open()) {
            return NbtIo.readCompressed(in);
        } catch (Exception e) {
            throw new GameTestAssertException("the test copy does not read: " + e);
        }
    }

    /** The file read from {@code root} under an id of its own, or the reason it was refused. */
    private static Object read(String name, CompoundTag root) {
        try {
            return DungeonFile.of(new ResourceLocation(BspDungeonsBossesLoot.MODID, "carvers_deep/" + name), root, true);
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
    }

    /** The blocks palette {@code p} writes where another palette writes another block: its own dress. */
    static Set<Block> dress(DungeonFile f, int p) {
        Set<Block> out = new HashSet<>();
        for (int i = 0; i < f.states.length; i++) {
            for (int q = 0; q < f.paletteCount(); q++) {
                if (f.state(q, i).getBlock() != f.state(p, i).getBlock()) {
                    out.add(f.state(p, i).getBlock());
                    break;
                }
            }
        }
        return out;
    }

    @GameTest(template = EMPTY, batch = "dbl_palette")
    public void each_palette_comes_up_about_a_third_of_the_time_and_a_seed_rolls_the_same_copy_as_before_palettes(GameTestHelper h) {
        DungeonFile f = file();
        check(f.paletteCount() == 3 && f.paletteNames.equals(List.of("A", "B", "C")), "the test copy's file carries " + f.paletteNames + ", not A, B and C");
        for (BlockState[] pal : f.palettes) check(pal.length == f.states.length, "a palette of " + pal.length + " entries, not " + f.states.length);
        check(f.palettes[0] == f.states, "the first palette is not the file's own");
        // each its own dress: A stone brick and andesite, B granite and mud brick, C tuff and deepslate
        check(dress(f, 0).containsAll(Set.of(Blocks.STONE, Blocks.STONE_BRICKS, Blocks.POLISHED_ANDESITE)), "palette A's dress is " + dress(f, 0));
        check(dress(f, 1).containsAll(Set.of(Blocks.GRANITE, Blocks.MUD_BRICKS, Blocks.POLISHED_GRANITE)), "palette B's dress is " + dress(f, 1));
        check(dress(f, 2).containsAll(Set.of(Blocks.TUFF, Blocks.DEEPSLATE_BRICKS, Blocks.SMOOTH_BASALT)), "palette C's dress is " + dress(f, 2));
        // our own blocks, the trap blocks and the chests are the same in every palette (D446)
        for (int i = 0; i < f.states.length; i++) {
            String ns = BuiltInRegistries.BLOCK.getKey(f.states[i].getBlock()).getNamespace();
            if (ns.equals("minecraft")) continue;
            for (int q = 1; q < f.paletteCount(); q++) check(f.state(q, i) == f.states[i], "palette " + q + " changes " + f.states[i] + " into " + f.state(q, i));
        }
        // even odds over 30,000 seeds, within two points of a third
        int[] n = new int[3];
        int seeds = 30_000;
        for (int s = 0; s < seeds; s++) n[CopyRolls.roll(f, s * 0x9E3779B97F4A7C15L + 13).palette()]++;
        BspDungeonsBossesLoot.LOGGER.info("DBL-8a1 test: palettes over {} seeds: A {}, B {}, C {}", seeds, n[0], n[1], n[2]);
        for (int p = 0; p < 3; p++) check(Math.abs(n[p] / (double) seeds - 1 / 3.0) < 0.02, "palette " + f.paletteNames.get(p) + " came up " + n[p] + " times in " + seeds);
        // one seed, one copy
        for (long s = 0; s < 200; s++) check(CopyRolls.roll(f, s).equals(CopyRolls.roll(f, s)), "seed " + s + " rolled two copies");
        // the palette is drawn after the rest: the same file with one palette rolls each seed's traps, puzzle and rooms as before
        CompoundTag one = root(h.getLevel());
        one.remove("palettes");
        one.remove("palette_names");
        Object single = read("1s_one_palette", one);
        check(single instanceof DungeonFile, "the file with its first palette alone is refused: " + single);
        DungeonFile g = (DungeonFile) single;
        check(g.paletteCount() == 1 && g.paletteNames.equals(List.of("A")), "a file with no palettes carries " + g.paletteNames);
        for (long s = 0; s < 2000; s++) {
            CopyRolls a = CopyRolls.roll(f, s * 31 + 1), b = CopyRolls.roll(g, s * 31 + 1);
            check(b.palette() == 0, "a file with one palette rolled palette " + b.palette());
            check(new CopyRolls(a.traps(), a.puzzle(), a.rooms()).equals(b.withTurn(0)), "seed " + (s * 31 + 1) + " rolls " + a + " with palettes and " + b + " without");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "dbl_palette")
    public void a_file_whose_palettes_disagree_is_refused_whole(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        DungeonFile f = file();
        // a whole block in one palette and an open one (a ladder) in another: the land's fluids would be sealed for one and not the other
        int whole = -1;
        for (int i = 0; i < f.states.length && whole < 0; i++) if (f.states[i].is(Blocks.STONE_BRICKS)) whole = i;
        check(whole >= 0, "the test copy writes no stone bricks");
        CompoundTag r = root(level);
        ListTag b = r.getList("palettes", Tag.TAG_LIST).getList(0);
        CompoundTag ladder = new CompoundTag();
        ladder.putString("Name", "minecraft:ladder");
        b.set(whole, ladder);
        Object read = read("1s_open_in_b", r);
        check(read instanceof String s && s.contains("whole block"), "a palette that opens a whole block was read: " + read);
        // a palette short of an entry
        r = root(level);
        r.getList("palettes", Tag.TAG_LIST).getList(1).remove(0);
        read = read("1s_short_c", r);
        check(read instanceof String s && s.contains("entries"), "a palette short of an entry was read: " + read);
        // names that do not match the palettes
        r = root(level);
        ListTag names = new ListTag();
        names.add(StringTag.valueOf("A"));
        r.put("palette_names", names);
        read = read("1s_one_name", r);
        check(read instanceof String s && s.contains("palette names"), "one name for three palettes was read: " + read);
        // a block no mod registers in a later palette
        r = root(level);
        CompoundTag nothing = new CompoundTag();
        nothing.putString("Name", "bsp_dungeons_bosses_loot:no_such_block");
        r.getList("palettes", Tag.TAG_LIST).getList(1).set(whole, nothing);
        read = read("1s_unknown_c", r);
        check(read instanceof String s && s.contains("registers"), "a palette naming an unknown block was read: " + read);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "dbl_palette")
    public void a_copy_keeps_its_palette_when_saved_and_one_saved_before_palettes_reads_as_the_first(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        DungeonFile f = file();
        ChunkPos chunk = new ChunkPos(far(h, 22, 0));
        for (int p = 0; p < 3; p++) {
            int want = p;
            long seed = seedFor(level, structure(level), chunk, r -> r.palette() == want);
            CopyPiece piece = piece(generate(level, structure(level), seed, chunk));
            CopyPiece back = new CopyPiece(StructurePieceSerializationContext.fromLevel(level), piece.createTag(StructurePieceSerializationContext.fromLevel(level)));
            check(back.rolls().equals(piece.rolls()) && back.rolls().palette() == p, "a copy in palette " + p + " was read back in " + back.rolls().palette());
            check(CopyRolls.roll(f, piece.seed()).palette() == p, "the piece's palette is not its seed's");
        }
        // a piece saved before palettes rolled: no palette in its rolls, so the first
        CopyPiece piece = piece(generate(level, structure(level), seedFor(level, structure(level), chunk, r -> r.palette() == 2), chunk));
        CompoundTag tag = piece.createTag(StructurePieceSerializationContext.fromLevel(level));
        tag.getCompound("rolls").remove("palette");
        CopyPiece old = new CopyPiece(StructurePieceSerializationContext.fromLevel(level), tag);
        check(old.rolls().palette() == 0, "a copy saved before palettes reads as palette " + old.rolls().palette());
        Map<BlockPos, Integer> cells = old.cells();
        check(!cells.isEmpty() && old.record(DungeonStructureGameTests.STRUCTURE.toString()) != null, "a copy saved before palettes does not read");
        // rolls naming a palette the file does not have are not trusted
        CopyRolls r = piece.rolls();
        check(!new CopyRolls(r.traps(), r.puzzle(), r.rooms(), 1).equals(new CopyRolls(r.traps(), r.puzzle(), r.rooms(), 2)), "two copies differing only in palette count as one");
        check(new CopyRolls(r.traps(), r.puzzle(), r.rooms(), 2).fits(f) && new CopyRolls(r.traps(), r.puzzle(), r.rooms(), 0).fits(f), "a palette the file has does not fit it");
        check(!new CopyRolls(r.traps(), r.puzzle(), r.rooms(), 3).fits(f) && !new CopyRolls(r.traps(), r.puzzle(), r.rooms(), -1).fits(f), "a palette the file lacks fits it");
        CompoundTag one = root(level);
        one.remove("palettes");
        one.remove("palette_names");
        DungeonFile g = (DungeonFile) read("1s_one_palette_fit", one);
        check(!new CopyRolls(r.traps(), r.puzzle(), r.rooms(), 1).fits(g), "palette 1 fits a file with one palette");
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 400, batch = "dbl_copy_far")
    public void a_placed_copy_in_each_palette_writes_only_that_palettes_blocks_with_every_part_where_its_record_says(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        DungeonFile f = file();
        List<Copy> copies = new ArrayList<>();
        List<CopyRecord> records = new ArrayList<>();
        for (int p = 0; p < 3; p++) {
            int want = p;
            BlockPos origin = far(h, 22 + p, 0);
            Copy c = new Copy(h, seedFor(level, structure(level), new ChunkPos(origin), r -> r.palette() == want), origin, 0);
            check(c.piece.rolls().palette() == p, "the copy in slot " + (22 + p) + " rolled palette " + c.piece.rolls().palette());
            copies.add(c);
            c.placeAll();
            records.add(c.record());
        }
        h.startSequence().thenExecuteAfter(3, () -> {
            try {
                CopyIndex index = CopyIndex.get(level);
                for (int p = 0; p < 3; p++) {
                    Copy c = copies.get(p);
                    CopyRecord rec = records.get(p);
                    Set<Block> own = dress(f, p), others = new HashSet<>();
                    for (int q = 0; q < 3; q++) if (q != p) others.addAll(dress(f, q));
                    others.removeAll(own);
                    int ownCells = 0;
                    for (Map.Entry<BlockPos, Integer> e : c.piece.cells().entrySet()) {
                        BlockState want = f.state(p, e.getValue()), got = level.getBlockState(e.getKey());
                        check(holds(level, e.getKey(), want), "palette " + f.paletteNames.get(p) + ": " + e.getKey() + " holds " + got + ", not " + want);
                        check(!others.contains(got.getBlock()), "palette " + f.paletteNames.get(p) + " wrote another palette's " + got + " at " + e.getKey());
                        if (own.contains(got.getBlock())) ownCells++;
                    }
                    check(ownCells > 1000, "palette " + f.paletteNames.get(p) + " wrote only " + ownCells + " cells of its own dress");
                    // registered as its record says: one Legendary chest on the altar's step, every chest with its table, every trap where its spot says
                    DungeonCopy copy = c.registered();
                    check(copy.parts().equals(rec.parts()) && copy.spots().equals(rec.spots()) && index.guardSpots(copy.id()).equals(rec.guards()), "palette " + p + ": the registered copy is not its record");
                    check(ProtectedSpots.LEGENDARY_TABLE.equals(tableAt(level, copy.parts().legendaryChest())), "palette " + p + ": no Legendary chest where the copy says");
                    for (Map.Entry<BlockPos, String> t : rec.tables().entrySet()) check(t.getValue().equals(tableAt(level, t.getKey())), "palette " + p + ": the chest at " + t.getKey() + " holds " + tableAt(level, t.getKey()));
                    for (TrapSpot s : copy.spots()) {
                        check(BuiltInRegistries.BLOCK.getKey(level.getBlockState(s.pos()).getBlock()).equals(s.block()), "palette " + p + ": the trap spot at " + s.pos() + " holds " + level.getBlockState(s.pos()));
                        check(s.state() != null && level.getBlockState(s.pos()) == s.state(), "palette " + p + ": the trap at " + s.pos() + " is not the state its spot keeps");
                    }
                    for (BlockPos g : rec.guards()) check(level.getBlockState(g).isAir() && level.getBlockState(g.above()).isAir(), "palette " + p + ": a guard spot at " + g + " is walled");
                }
            } finally {
                for (Copy c : copies) c.finish();
            }
        }).thenSucceed();
    }
}
