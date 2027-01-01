package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.block.VaultDoorBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyParts;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.ProtectedSpots;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.TrapSpot;
import com.mrgregles.bsp_dungeons_bosses_loot.guard.Guards;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.Counterweights;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.FittingStones;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.RailYard;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyPiece;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRecord;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRegistrar;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRolls;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonFile;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonStructure;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapNearby;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepFormGameTests.FORMS;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepFormGameTests.RULES;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepFormGameTests.cell;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepFormGameTests.file;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepFormGameTests.fileId;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepFormGameTests.structure;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepFormGameTests.structureId;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.chunksOf;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.clear;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.far;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.fillLand;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.generate;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.hold;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.piece;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.release;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.tableAt;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.FittingStonesGameTests.rc;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.FittingStonesGameTests.same;

/**
 * The Carvers' Deep in Java (DBL-8a3; D433, D434, D439, D449): each copy's ore veins; whole copies of all nine forms placed
 * in far land and registered; each puzzle driven to a solve by a survival player's hands in a placed copy of each design
 * at its small size; a small copy registered as an arena; the palette in {@code /dbl_dev seal}'s line.
 *
 * <ul>
 * <li>{@code dbl_carvers_ores} (no world): the veins' rolls over many seeds in each middle and large form, drawn after every
 * other roll; saved, read back and checked against the file; files whose ore entries are wrong refused; no form writing
 * Magnatite but its rolled veins (D460); the seal line's palette from a copy's key.</li>
 * <li>{@code dbl_carvers_copies_far}: each of the nine forms placed whole (far slots 40 to 48) and a small copy registered
 * as an arena (slot 49).</li>
 * <li>{@code dbl_carvers_drives_far}: each small form with each puzzle of the pool solved by hand (slots 50 to 58), the
 * rail yard's with a player's own minecart standing in the gate's bay; before the first hand, the room its rule reads
 * checked to be the page's (D511; the same in turned copies, {@link TurnedPuzzleGameTests}).</li>
 * </ul>
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class CarversDeepCopyGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final int REST = PuzzlePieceBlock.MOVE_TICKS + 2;
    /** The forms with ore (D82: the small, arena forms have none). */
    static final List<String> ORE_FORMS = List.of("1m", "1l", "2m", "2l", "3m", "3l");
    static final ResourceLocation MAGNATITE = new ResourceLocation("bsp_core", "magnatite_ore");
    static final ResourceLocation DEEP_MAGNATITE = new ResourceLocation("bsp_core", "deepslate_magnatite_ore");
    /** The First Reliquary's two ores (D570): Tetrium, and Illyrium in two veins of five; the deepslate blocks on levels 3 and 4. */
    static final ResourceLocation TETRIUM = new ResourceLocation("bsp_core", "tetrium_ore");
    static final ResourceLocation DEEP_TETRIUM = new ResourceLocation("bsp_core", "deepslate_tetrium_ore");
    static final ResourceLocation ILLYRIUM = new ResourceLocation("bsp_core", "illyrium_ore");
    static final ResourceLocation DEEP_ILLYRIUM = new ResourceLocation("bsp_core", "deepslate_illyrium_ore");

    /** The ore blocks a dungeon's copies may hold: the Carvers' Deep's Magnatite (D82), the First Reliquary's Tetrium and Illyrium (D570). */
    static Set<ResourceLocation> oreBlocksOf(DungeonFile f) {
        // the `ores` kit's two kinds (D570: the First Reliquary and, D602, the Shard Circle), else the Magnatite kit's
        return f.ores != null && "ores".equals(f.ores.kit()) || "first_reliquary".equals(f.dungeon) ? Set.of(TETRIUM, DEEP_TETRIUM, ILLYRIUM, DEEP_ILLYRIUM) : Set.of(MAGNATITE, DEEP_MAGNATITE);
    }

    static long seedOf(int s) {
        return s * 0x9E3779B97F4A7C15L + 13;
    }

    /** The cells a copy's rolled overlays write (trap variants, puzzle, room dressings), as packed positions. */
    static Set<Integer> overlayCells(DungeonFile f, CopyRolls r) {
        Set<Integer> out = new HashSet<>();
        for (int i = 0; i < r.traps().length; i++) if (r.traps()[i] >= 0) for (int p : f.traps.get(i).variants().get(r.traps()[i]).cells().pos()) out.add(p);
        if (r.puzzle() >= 0) for (int p : f.puzzles.get(r.puzzle()).cells().pos()) out.add(p);
        for (int i = 0; i < r.rooms().length; i++) if (r.rooms()[i] >= 0) for (int p : f.rooms.get(i).variants().get(r.rooms()[i]).cells().pos()) out.add(p);
        return out;
    }

    /** The form's file as written, its tag read from the jar's resources (to read again with a part changed). */
    static CompoundTag rootOf(ServerLevel level, String form) {
        try (InputStream in = level.getServer().getResourceManager().getResource(new ResourceLocation(BspDungeonsBossesLoot.MODID, "dungeons/carvers_deep/" + form + ".nbt")).orElseThrow().open()) {
            return NbtIo.readCompressed(in);
        } catch (Exception e) {
            throw new GameTestAssertException("the form " + form + " does not read: " + e);
        }
    }

    // ---- the ore veins (no world) ------------------------------------------------------------------------------------

    /**
     * D434, D82: over 2,000 seeds of each middle and large form, a copy's ore is 20 to 28 blocks in a middle form and 28 to
     * 40 in a large one, every count of the range rolled; each level holds the page's share (rounded, the last level what is
     * left); each vein is 1 to 6 blocks of one level grown through touching candidates (each block after the first touches
     * an earlier one), 3 or more but where its level's share ran out; no block is ore twice, none in a cell a rolled trap,
     * puzzle or room dressing writes; Magnatite on levels 1 and 2 and deepslate Magnatite on 3 and 4, in every palette;
     * the most blocks on the lowest two levels; the small forms carry no candidates and roll none.
     */
    @GameTest(template = EMPTY, timeoutTicks = 400, batch = "dbl_carvers_ores")
    public void every_middle_and_large_copy_rolls_its_ore_veins_from_its_seed_as_the_pages_kit_does(GameTestHelper h) {
        for (String form : FORMS) {
            DungeonFile f = file(form);
            if (form.endsWith("s")) {
                check(f.ores == null, form + ", a small form, carries ore candidates");
                for (int s = 0; s < 50; s++) check(CopyRolls.roll(f, seedOf(s)).ores().length == 0, form + " rolled ore");
                continue;
            }
            DungeonFile.Ores o = f.ores;
            check(o != null && o.pos().length > 1000, form + " has " + (o == null ? "no" : o.pos().length) + " ore candidates");
            boolean large = form.endsWith("l");
            check(o.levels() == (large ? 4 : 3), form + "'s ore spreads over " + o.levels() + " levels");
            // the ore's blocks: Magnatite above, deepslate Magnatite on levels 3 and 4, the same in every palette
            for (int pal = 0; pal < f.paletteCount(); pal++) {
                check(BuiltInRegistries.BLOCK.getKey(f.state(pal, o.upper()).getBlock()).equals(MAGNATITE)
                        && BuiltInRegistries.BLOCK.getKey(f.state(pal, o.lower()).getBlock()).equals(DEEP_MAGNATITE), form + "'s palette " + f.paletteNames.get(pal) + " writes "
                        + f.state(pal, o.upper()) + " and " + f.state(pal, o.lower()) + " as ore");
            }
            Map<Integer, Integer> at = new HashMap<>();
            for (int i = 0; i < o.pos().length; i++) at.put(o.pos()[i], i);
            int least = large ? CopyRolls.LARGE_FEWEST : CopyRolls.MIDDLE_FEWEST, most = large ? CopyRolls.LARGE_MOST : CopyRolls.MIDDLE_MOST;
            double[] share = large ? new double[]{0.10, 0.15, 0.40, 0.35} : new double[]{0.12, 0.38, 0.50};
            Set<Integer> counts = new HashSet<>();
            long[] byLevel = new long[5];
            int short3 = 0;
            long veinsSeen = 0, oreSeen = 0;
            for (int s = 0; s < 2000; s++) {
                CopyRolls r = CopyRolls.roll(f, seedOf(s));
                check(r.equals(CopyRolls.roll(f, seedOf(s))), form + ": one seed rolled two copies");
                check(r.fits(f), form + ": the rolls " + r + " do not fit their own file");
                int n = r.ores().length;
                counts.add(n);
                check(n >= least && n <= most, form + " rolled " + n + " ore blocks, not " + least + " to " + most);
                int[] quota = new int[share.length];
                int given = 0;
                for (int l = 0; l < share.length - 1; l++) given += quota[l] = (int) Math.round(n * share[l]);
                quota[share.length - 1] = n - given;
                int[] got = new int[share.length];
                Set<Integer> written = overlayCells(f, r), seen = new HashSet<>();
                int k = 0;
                for (int v : r.veins()) {
                    check(v >= 1 && v <= CopyRolls.VEIN_MOST, form + " rolled a vein of " + v);
                    int level = o.level()[r.ores()[k]];
                    List<Integer> vein = new ArrayList<>();
                    for (int j = 0; j < v; j++, k++) {
                        int c = r.ores()[k], p = o.pos()[c];
                        check(seen.add(c), form + ": the candidate " + cell(p) + " is ore twice");
                        check(!written.contains(p), form + ": ore at " + cell(p) + ", a cell the copy's rolled overlays write");
                        check(o.level()[c] == level, form + ": a vein crosses from level " + level + " to " + o.level()[c]);
                        if (j > 0) {
                            boolean touches = false;
                            for (int q : vein) touches |= Math.abs(DungeonFile.x(q) - DungeonFile.x(p)) + Math.abs(DungeonFile.y(q) - DungeonFile.y(p)) + Math.abs(DungeonFile.z(q) - DungeonFile.z(p)) == 1;
                            check(touches, form + ": the vein's block at " + cell(p) + " touches none before it");
                        }
                        check(f.state(0, o.state(c)).getBlock() == f.state(0, level >= 3 ? o.lower() : o.upper()).getBlock(), form + ": level " + level + "'s ore is the wrong block");
                        vein.add(p);
                    }
                    got[level - 1] += v;
                    byLevel[level] += v;
                    if (v < CopyRolls.VEIN_FEWEST) short3++;
                    veinsSeen++;
                    oreSeen += v;
                }
                check(Arrays.equals(got, quota), form + " spread its " + n + " ore blocks " + Arrays.toString(got) + " over its levels, not " + Arrays.toString(quota));
            }
            check(counts.size() == most - least + 1, form + " rolled only " + counts.size() + " of the " + (most - least + 1) + " ore counts");
            long lowest = large ? byLevel[3] + byLevel[4] : byLevel[2] + byLevel[3], rest = large ? byLevel[1] + byLevel[2] : byLevel[1];
            check(lowest > 2 * rest, form + ": the lowest two levels hold " + lowest + " ore blocks, the others " + rest);
            check(veinsSeen > 0 && (double) oreSeen / veinsSeen >= CopyRolls.VEIN_FEWEST && short3 * 3 < veinsSeen, form + ": " + short3 + " of " + veinsSeen
                    + " veins under three blocks, " + oreSeen + " blocks in all");
        }
        h.succeed();
    }

    /**
     * The veins are drawn after every other roll (D434): the same file read without its ore candidates rolls every seed's
     * traps, puzzle, rooms and palette alike, so every seed search finds the same copy as before; and a copy's veins differ
     * with its seed (not every copy of a form the same).
     */
    @GameTest(template = EMPTY, timeoutTicks = 400, batch = "dbl_carvers_ores")
    public void the_ore_is_drawn_after_every_other_roll_so_each_seed_rolls_the_same_copy_as_before(GameTestHelper h) {
        boolean lootr = ModList.get().isLoaded("lootr");
        for (String form : ORE_FORMS) {
            DungeonFile f = file(form);
            CompoundTag root = rootOf(h.getLevel(), form);
            root.remove("ores");
            DungeonFile bare = DungeonFile.of(new ResourceLocation(BspDungeonsBossesLoot.MODID, "test_bare_" + form), root, lootr);
            check(bare.ores == null, form + " read without ores still has some");
            Set<String> veins = new HashSet<>();
            for (int s = 0; s < 2000; s++) {
                CopyRolls a = CopyRolls.roll(f, seedOf(s)), b = CopyRolls.roll(bare, seedOf(s));
                check(Arrays.equals(a.traps(), b.traps()) && a.puzzle() == b.puzzle() && Arrays.equals(a.rooms(), b.rooms()) && a.palette() == b.palette(),
                        form + ": seed " + s + " rolls " + a + " with ore and " + b + " without");
                check(b.ores().length == 0, form + " without candidates rolled ore");
                veins.add(Arrays.toString(a.ores()));
            }
            check(veins.size() > 1990, form + ": only " + veins.size() + " different sets of veins in 2,000 seeds");
        }
        h.succeed();
    }

    /**
     * A copy's veins are saved with its piece and read back; rolls differing only in their ore are different copies; rolls
     * whose ore does not fit the file are refused (a candidate out of range or ore twice, veins not adding up to the ore,
     * a vein over six, ore in a form with none); a piece saved before ore rolled reads with none. A file whose ore entries
     * are not one whole block in every palette, or whose candidates lie on no level of the form, is refused whole.
     */
    @GameTest(template = EMPTY, batch = "dbl_carvers_ores")
    public void a_copys_veins_are_saved_with_it_and_rolls_or_files_whose_ore_does_not_fit_are_refused(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        DungeonFile f = file("2m"), small = file("2s");
        CopyRolls r = CopyRolls.roll(f, seedOf(7));
        check(r.ores().length >= CopyRolls.MIDDLE_FEWEST, "2M rolled no ore");
        CopyPiece piece = new CopyPiece(f, new BlockPos(1000, 10, 1000), seedOf(7), r);
        StructurePieceSerializationContext ctx = StructurePieceSerializationContext.fromLevel(level);
        CompoundTag saved = piece.createTag(ctx);
        CopyPiece back = new CopyPiece(ctx, saved);
        check(back.rolls().equals(r) && Arrays.equals(back.rolls().ores(), r.ores()) && Arrays.equals(back.rolls().veins(), r.veins()), "the veins did not come back: " + back.rolls());
        // the ore is written chunk by chunk, each block only in the chunk it stands in: the writes in each chunk add up to the copy's
        for (String form : ORE_FORMS) {
            DungeonFile of = file(form);
            CopyPiece whole = new CopyPiece(of, new BlockPos(1003, 10, 997), seedOf(11), CopyRolls.roll(of, seedOf(11)).withTurn(0));
            int each = 0, all = whole.writesByChunk().values().stream().mapToInt(Integer::intValue).sum();
            for (ChunkPos cp : chunksOf(whole.getBoundingBox())) each += whole.cellsIn(DungeonStructureGameTests.chunkBox(level, cp));
            Map<BlockPos, Integer> cells = whole.cells();
            int ore = 0;
            for (int i : whole.rolls().ores()) if (Integer.valueOf(of.ores.state(i)).equals(cells.get(DungeonFile.at(whole.corner(), of.ores.pos()[i])))) ore++;
            check(each == all && ore == whole.rolls().ores().length, form + ": the chunks write " + each + " cells, the copy " + all + "; " + ore + " of its "
                    + whole.rolls().ores().length + " ore blocks written last");
        }
        // a piece saved before ore rolled: no ore, and it still fits
        CompoundTag old = saved.copy();
        old.getCompound("rolls").remove("ores");
        old.getCompound("rolls").remove("veins");
        old.getCompound("rolls").remove("kinds");   // nor the veins' kinds (DBL-8b3a)
        CopyRolls older = new CopyPiece(ctx, old).rolls();
        check(older.ores().length == 0 && older.veins().length == 0 && older.fits(f), "a piece saved before ore reads " + older);
        // the same copy but its ore: not equal
        int[] ores = r.ores().clone();
        ores[0] = (ores[0] + 1) % f.ores.pos().length;
        CopyRolls other = new CopyRolls(r.traps(), r.puzzle(), r.rooms(), r.palette(), ores, r.veins());
        check(!other.equals(r), "rolls differing only in their ore are equal");
        // rolls whose ore does not fit
        int[] out = r.ores().clone();
        out[0] = f.ores.pos().length;
        int[] twice = r.ores().clone();
        twice[1] = twice[0];
        int[] veins = r.veins().clone();
        veins[0]++;
        check(!new CopyRolls(r.traps(), r.puzzle(), r.rooms(), r.palette(), out, r.veins()).fits(f), "an ore candidate out of range fits");
        check(!new CopyRolls(r.traps(), r.puzzle(), r.rooms(), r.palette(), new int[]{-1}, new int[]{1}).fits(f), "a candidate -1 fits");
        check(!new CopyRolls(r.traps(), r.puzzle(), r.rooms(), r.palette(), twice, r.veins()).fits(f), "a candidate ore twice fits");
        check(!new CopyRolls(r.traps(), r.puzzle(), r.rooms(), r.palette(), r.ores(), veins).fits(f), "veins not adding up to the ore fit");
        check(!new CopyRolls(r.traps(), r.puzzle(), r.rooms(), r.palette(), new int[]{0, 1, 2, 3, 4, 5, 6}, new int[]{7}).fits(f), "a vein of seven fits");
        check(!new CopyRolls(r.traps(), r.puzzle(), r.rooms(), r.palette(), r.ores(), new int[0]).fits(f), "ore in no vein fits");
        CopyRolls smallRolls = CopyRolls.roll(small, seedOf(7));
        check(smallRolls.fits(small) && !new CopyRolls(smallRolls.traps(), smallRolls.puzzle(), smallRolls.rooms(), smallRolls.palette(), new int[]{0}, new int[]{1}).fits(small),
                "ore fits a small form");
        // files whose ore is wrong are refused whole
        boolean lootr = ModList.get().isLoaded("lootr");
        CompoundTag root = rootOf(level, "2m");
        int air = -1;
        for (int i = 0; i < f.states.length && air < 0; i++) if (f.states[i].isAir()) air = i;
        check(air >= 0, "2M names no air");
        refused(lootr, root, t -> t.getCompound("ores").putIntArray("state", new int[]{f.ores.upper()}), "one ore entry");
        int airEntry = air;
        refused(lootr, root, t -> t.getCompound("ores").putIntArray("state", new int[]{airEntry, f.ores.lower()}), "air as ore");
        refused(lootr, root, t -> t.getCompound("ores").putIntArray("state", new int[]{f.states.length, f.ores.lower()}), "an ore entry past the palette");
        int stone = -1;
        for (int i = 0; i < f.states.length && stone < 0; i++) if (!f.open[i] && f.state(0, i).getBlock() != f.state(1, i).getBlock()) stone = i;
        check(stone >= 0, "2M has no whole block that differs between palettes");
        int dress = stone;
        refused(lootr, root, t -> t.getCompound("ores").putIntArray("state", new int[]{dress, f.ores.lower()}), "an ore that differs between palettes");
        refused(lootr, root, t -> {
            byte[] lv = t.getCompound("ores").getByteArray("level").clone();
            lv[0] = 4;
            t.getCompound("ores").putByteArray("level", lv);
        }, "a candidate on level 4 of a three-level form");
        refused(lootr, root, t -> t.getCompound("ores").putIntArray("pos", Arrays.copyOf(t.getCompound("ores").getIntArray("pos"), 10)), "candidates and levels of different lengths");
        check(DungeonFile.of(new ResourceLocation(BspDungeonsBossesLoot.MODID, "test_ore_ok"), root.copy(), lootr).ores != null, "the form as written is refused");
        h.succeed();
    }

    private static void refused(boolean lootr, CompoundTag root, java.util.function.Consumer<CompoundTag> change, String what) {
        CompoundTag t = root.copy();
        change.accept(t);
        try {
            DungeonFile.of(new ResourceLocation(BspDungeonsBossesLoot.MODID, "test_ore_bad"), t, lootr);
        } catch (IllegalArgumentException e) {
            return;
        }
        throw new GameTestAssertException("a file with " + what + " was read");
    }

    /**
     * D460: no form writes Magnatite but its rolled veins. The base, every trap variant, every puzzle and every room
     * dressing name neither ore in any palette; the large Open Pit's ore cart is drawn on the page only, and its file writes
     * the rail it stands on (the page's rail line from x 3 to 8 at z 0, a block over the pit floor) with the cart's cell
     * and the open air over it.
     */
    @GameTest(template = EMPTY, batch = "dbl_carvers_ores")
    public void no_form_writes_magnatite_but_its_rolled_veins(GameTestHelper h) {
        for (String form : FORMS) {
            DungeonFile f = file(form);
            List<int[]> states = new ArrayList<>();
            for (DungeonFile.Column c : f.columns) states.add(c.state());
            for (DungeonFile.TrapSpotData s : f.traps) for (DungeonFile.TrapVariant v : s.variants()) states.add(v.cells().state());
            for (DungeonFile.Puzzle p : f.puzzles) states.add(p.cells().state());
            for (DungeonFile.Room r : f.rooms) for (DungeonFile.RoomVariant v : r.variants()) states.add(v.cells().state());
            for (int pal = 0; pal < f.paletteCount(); pal++) {
                for (int[] list : states) {
                    for (int st : list) {
                        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(f.state(pal, st).getBlock());
                        check(!id.equals(MAGNATITE) && !id.equals(DEEP_MAGNATITE), form + " (palette " + f.paletteNames.get(pal) + ") writes " + id + " outside its rolled veins");
                    }
                }
            }
        }
        // the large Open Pit's cart: its rail line whole, open over the cart's cell (page cells: x 3 to 8, y -25, z 0)
        DungeonFile l = file("1l");
        Map<Integer, Integer> base = new HashMap<>();
        for (DungeonFile.Column c : l.columns) for (int i = 0; i < c.pos().length; i++) base.put(c.pos()[i], c.state()[i]);
        java.util.function.IntBinaryOperator at = (x, y) -> (l.originX + x) | l.originZ << 8 | (l.originY + y) << 16;
        for (int pal = 0; pal < l.paletteCount(); pal++) {
            for (int x = 3; x <= 8; x++) {
                Integer st = base.get(at.applyAsInt(x, -25));
                check(st != null && l.state(pal, st).getBlock() instanceof BaseRailBlock, "1l's rail line at page x " + x + " is " + (st == null ? "not written" : l.state(pal, st)));
            }
            Integer over = base.get(at.applyAsInt(5, -24));
            check(over != null && l.state(pal, over).isAir(), "over 1l's ore cart stands " + (over == null ? "the land" : l.state(pal, over)));
        }
        h.succeed();
    }

    /**
     * D449: {@code /dbl_dev seal} names the palette a copy a dungeon structure made is written in, read from its key (its
     * structure and seed), for 300 seeds of each form as their copies rolled it; a copy with no key (a dev room's) shows
     * none; keys that name nothing readable give none.
     */
    @GameTest(template = EMPTY, batch = "dbl_carvers_ores")
    public void the_seal_line_names_a_copys_palette_from_its_key(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Set<String> letters = new HashSet<>();
        for (String form : FORMS) {
            DungeonFile f = file(form);
            for (int s = 0; s < 300; s++) {
                long seed = seedOf(s);
                String key = level.dimension().location() + "|" + structureId(form) + "|1,2,3|" + Long.toHexString(seed);
                String want = f.paletteNames.get(CopyRolls.roll(f, seed).palette());
                check(want.equals(DungeonStructure.paletteOf(level, key)), form + ": the key " + key + " names " + DungeonStructure.paletteOf(level, key) + ", not " + want);
                letters.add(want);
                // a record named by its dungeon file where its structure has no name
                String byFile = level.dimension().location() + "|" + fileId(form) + "|1,2,3|" + Long.toHexString(seed);
                check(want.equals(DungeonStructure.paletteOf(level, byFile)), form + ": the key by file names " + DungeonStructure.paletteOf(level, byFile));
            }
        }
        check(letters.equals(Set.of("A", "B", "C")), "the keys named only " + letters);
        for (String bad : new String[]{null, "", "a|b|c", "minecraft:overworld|bsp_dungeons_bosses_loot:no_such|1,2,3|ff", "minecraft:overworld|" + structureId("1s") + "|1,2,3|zz"}) {
            check(DungeonStructure.paletteOf(level, bad) == null, "the key " + bad + " names a palette");
        }
        CopyIndex index = CopyIndex.get(level);
        BlockPos at = h.absolutePos(new BlockPos(1, 1, 1));
        DungeonCopy keyless = index.register(new BoundingBox(at).inflatedBy(1), false, List.of());
        try {
            check(DevCommands.palette(level, index, keyless).isEmpty(), "a copy with no key shows a palette: " + DevCommands.palette(level, index, keyless));
        } finally {
            index.remove(keyless.id());
        }
        h.succeed();
    }

    // ---- whole copies placed in far land -----------------------------------------------------------------------------

    /** A whole copy of a form made, moved to its far place, its land held, cleared and filled with ground below its origin. */
    static final class Placed {
        final GameTestHelper h;
        final ServerLevel level;
        final String form;
        final DungeonFile file;
        final StructureStart start;
        final CopyPiece piece;
        final BoundingBox box;
        final List<ChunkPos> chunks;
        final int distance;
        /** The turn the test asked for (its seed rolls it, D496), or -1 for an older test's copy, written unturned (D505). */
        final int turn;
        final DungeonStructure structure;
        final List<Entity> spawned = new ArrayList<>();

        Placed(GameTestHelper h, String form, Predicate<CopyRolls> want, int slot, int distance) {
            this(h, form, want, slot, distance, -1);
        }

        Placed(GameTestHelper h, String form, Predicate<CopyRolls> want, int slot, int distance, int turn) {
            this(h, form, made(h, form, want, slot, turn), far(h, slot, 0), distance, turn);
        }

        /**
         * A copy of the form from {@code start}, its page origin moved to {@code origin} (null: the start's pieces already
         * stand where the test moved them, as BSP-Region Guard moves them), its land held, cleared and filled with ground
         * below its origin; placed by the test.
         */
        Placed(GameTestHelper h, String form, StructureStart start, @javax.annotation.Nullable BlockPos origin, int distance, int turn) {
            this.h = h;
            this.level = h.getLevel();
            this.form = form;
            this.file = file(form);
            this.turn = turn;
            this.structure = structure(level, form);
            this.start = start;
            this.piece = piece(start);
            check(piece.rolls().turn() == Math.max(turn, 0), form + "'s copy turned " + piece.rolls().turn() + ", not " + Math.max(turn, 0));
            if (origin != null) {
                BlockPos at = piece.record(structureId(form).toString()).origin();
                for (StructurePiece p : start.getPieces()) p.move(origin.getX() - at.getX(), origin.getY() - at.getY(), origin.getZ() - at.getZ());
            }
            this.box = piece.getBoundingBox();
            this.chunks = chunksOf(box.inflatedBy(1));
            this.distance = distance;
            for (ChunkPos c : chunks) hold(level, c, distance);
            clear(level, box.inflatedBy(1));
            fillLand(level, box, origin().getY());
        }

        /** The form's start at the far slot's chunk rolling what {@code want} asks: unturned (-1, D509), else turned as asked, as rolled. */
        private static StructureStart made(GameTestHelper h, String form, Predicate<CopyRolls> want, int slot, int turn) {
            ServerLevel level = h.getLevel();
            DungeonStructure structure = structure(level, form);
            ChunkPos chunk = new ChunkPos(far(h, slot, 0));
            if (turn < 0) return generate(level, structure, DungeonStructureGameTests.seedFor(level, structure, chunk, want), chunk);
            // a seed whose start turns as asked, made as the structure makes it (its turn its seed's last roll)
            return DungeonStructureGameTests.generateAsRolled(level, structure, DungeonStructureGameTests.seedForTurn(level, structure, chunk, want, turn), chunk);
        }

        BlockPos origin() {
            return record().origin();
        }

        void placeAll() {
            for (ChunkPos c : chunksOf(box)) DungeonStructureGameTests.place(level, start, c);
        }

        CopyRecord record() {
            CopyRecord r = piece.record(structureId(form).toString());
            check(r != null, form + "'s copy has no record");
            return r;
        }

        String key() {
            return record().key(level.dimension());
        }

        /** The registered copy, or a test failure (never a null) while it is not. */
        DungeonCopy registered() {
            DungeonCopy copy = CopyIndex.get(level).byKey(key());
            if (copy == null) throw new GameTestAssertException(form + "'s copy is not registered yet");
            return copy;
        }

        ServerPlayer player(BlockPos near) {
            ServerPlayer p = new BossAltarGameTests.Listening(h, GameType.SURVIVAL);
            p.moveTo(near.getX() + 0.5, near.getY(), near.getZ() + 0.5, 0, 0);
            spawned.add(p);
            return p;
        }

        void finish() {
            for (Entity e : spawned) e.discard();
            RailYard.removeCarts(level, AABB.of(box).inflate(2));
            clear(level, box.inflatedBy(1));
            for (ChunkPos c : chunks) release(level, c, distance);
        }
    }

    /** A right-click with an empty hand on the face {@code face} of the block at {@code abs}, as a client's click reaches the server. */
    static void hand(ServerLevel level, ServerPlayer p, BlockPos abs, Direction face) {
        p.gameMode.useItemOn(p, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(abs).relative(face, 0.5), face, abs, false));
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_open_pit_small_placed_whole_registers_once_with_every_part_as_recorded(GameTestHelper h) {
        whole(h, "1s", 40);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_open_pit_middle_placed_whole_registers_once_with_every_part_and_its_ore_as_recorded(GameTestHelper h) {
        whole(h, "1m", 41);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_open_pit_large_placed_whole_registers_once_with_every_part_and_its_ore_as_recorded(GameTestHelper h) {
        whole(h, "1l", 42);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_slanted_mine_small_placed_whole_registers_once_with_every_part_as_recorded(GameTestHelper h) {
        whole(h, "2s", 43);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_slanted_mine_middle_placed_whole_registers_once_with_every_part_and_its_ore_as_recorded(GameTestHelper h) {
        whole(h, "2m", 44);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_slanted_mine_large_placed_whole_registers_once_with_every_part_and_its_ore_as_recorded(GameTestHelper h) {
        whole(h, "2l", 45);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_workshop_terraces_small_placed_whole_register_once_with_every_part_as_recorded(GameTestHelper h) {
        whole(h, "3s", 46);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_workshop_terraces_middle_placed_whole_register_once_with_every_part_and_their_ore_as_recorded(GameTestHelper h) {
        whole(h, "3m", 47);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_workshop_terraces_large_placed_whole_register_once_with_every_part_and_their_ore_as_recorded(GameTestHelper h) {
        whole(h, "3l", 48);
    }

    /**
     * D439, D433, D434, D449: a whole copy of the form (its puzzle and palette chosen by the form's place in the list, so
     * every puzzle and palette is placed in three forms) placed chunk by chunk and registered once, as a world copy (sealed,
     * every guard spot waiting); one Legendary chest in the box, on the altar's step facing as the altar; every chest with
     * its table and protected; every trap spot registered and its block in the world, armed, facing as recorded; every
     * puzzle spot protected and where its rule reads it, showing the rule's first look; guard and boss spots as recorded,
     * each a place to stand; in a middle or large form its rolled ore and no other; the seal line naming its palette. Then
     * the copy's record offered again and its chunk placed again: still one copy.
     */
    private static void whole(GameTestHelper h, String form, int slot) {
        whole(h, form, slot, -1);
    }

    /**
     * As above, the copy turned {@code turn} quarters clockwise (D372, D496; -1: an older test's unturned copy, D505). A turned
     * copy's puzzle moves on with the turn (the form's puzzle plus the turn), so each turn places each puzzle in three forms.
     * Every check of a turned copy is also {@link CopyTurnGameTests#againstThePage}: each cell against the page, and every
     * facing part pointing at what the page's points at.
     */
    static void whole(GameTestHelper h, String form, int slot, int turn) {
        int k = FORMS.indexOf(form);
        int puzzle = (k + Math.max(turn, 0)) % 3, palette = (k / 3 + k) % 3;
        whole(h, form, () -> new Placed(h, form, r -> r.puzzle() == puzzle && r.palette() == palette, slot, 0, turn), Placed::placeAll, p -> {
        });
    }

    /**
     * As above, for a copy {@code make} makes and {@code place} writes (DBL-4b2: as BSP-Region Guard makes and writes one);
     * {@code more} checks what else the test asks once every check above has passed.
     */
    static void whole(GameTestHelper h, String form, java.util.function.Supplier<Placed> make, java.util.function.Consumer<Placed> place, java.util.function.Consumer<Placed> more) {
        Placed[] c = new Placed[1];
        CopyRecord[] rec = new CopyRecord[1];
        GameTestSequence seq = h.startSequence();
        seq.thenExecute(() -> {
                    c[0] = null;
                    Placed p = make.get();
                    c[0] = p;
                    place.accept(p);
                    rec[0] = p.record();
                })
                .thenWaitUntil(() -> {
                    check(c[0] != null, form + "'s copy was not placed");
                    c[0].registered();
                })
                // the rail yard's cart is made once its start's chunk has its creatures: waited for, not counted
                .thenWaitUntil(() -> {
                    check(c[0] != null, form + "'s copy was not placed");
                    DungeonCopy copy = c[0].registered();
                    if (RailYard.ID.equals(copy.parts().puzzle())) {
                        // as a player's look shows the room: the rule makes its cart once the start's chunk has its creatures
                        if (c[0].level.getEntitiesOfClass(Minecart.class, AABB.of(c[0].box), e -> RailYard.copyOf(e) == copy.id()).isEmpty()) RailYard.RULE.show(c[0].level, copy);
                        check(c[0].level.getEntitiesOfClass(Minecart.class, AABB.of(c[0].box), e -> RailYard.copyOf(e) == copy.id()).size() == 1, form + "'s yard has no cart yet");
                    }
                })
                .thenExecute(() -> {
                    check(c[0] != null, form + "'s copy was not placed");
                    Placed p = c[0];
                    try {
                        parts(p, rec[0]);
                        if (p.turn >= 0) CopyTurnGameTests.againstThePage(p, rec[0]);
                        more.accept(p);
                    } catch (RuntimeException e) {
                        p.finish();
                        throw e;
                    }
                    // offered and placed again: still the one copy
                    CopyRegistrar.offer(p.level.dimension(), rec[0]);
                    check(CopyRegistrar.register(p.level, rec[0], p.key()) == null, form + "'s known key registered again");
                    DungeonStructureGameTests.place(p.level, p.start, new ChunkPos(p.origin()));
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    check(c[0] != null, form + "'s copy was not placed");
                    Placed p = c[0];
                    try {
                        DungeonCopy copy = p.registered();
                        long same = CopyIndex.get(p.level).all().stream().filter(o -> o.box().intersects(p.box)).count();
                        check(same == 1, form + ": " + same + " copies stand in the box after its record came again");
                    } finally {
                        p.finish();
                    }
                })
                .thenSucceed();
    }

    /** Every check of {@link #whole} on the registered copy. */
    private static void parts(Placed p, CopyRecord r) {
        ServerLevel level = p.level;
        CopyIndex index = CopyIndex.get(level);
        DungeonCopy copy = p.registered();
        String form = p.form;
        check(!copy.arena() && index.isSealed(copy.id()), form + " did not register as a sealed world copy (D433)");
        check(copy.parts().equals(r.parts()) && copy.spots().equals(r.spots()) && copy.rooms().equals(r.rooms()) && java.util.Objects.equals(copy.entrance(), r.entrance()),
                form + "'s registered copy is not its record");
        check(index.guardSpots(copy.id()).equals(r.guards()) && index.waitingGuardSpots(copy.id()).size() == r.guards().size() && !r.guards().isEmpty(),
                form + "'s guard spots are not its record's, all waiting");
        // one Legendary chest in the box, on the altar's step facing as the altar; the altar and vault doors whole
        List<BlockPos> legendary = new ArrayList<>();
        Map<ResourceLocation, Integer> ores = new HashMap<>();
        Set<ResourceLocation> oreBlocks = oreBlocksOf(p.file);
        BoundingBox b = p.box;
        for (BlockPos q : BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) {
            BlockState st = level.getBlockState(q);
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(st.getBlock());
            if (oreBlocks.contains(id)) ores.merge(id, 1, Integer::sum);
            if (st.hasBlockEntity() && ProtectedSpots.LEGENDARY_TABLE.equals(tableAt(level, q))) legendary.add(q.immutable());
        }
        check(legendary.size() == 1 && legendary.get(0).equals(copy.parts().legendaryChest()), form + ": Legendary chests at " + legendary + ", the copy's at " + copy.parts().legendaryChest());
        DungeonFile.Altar altar = p.file.parts.altar();
        BlockPos master = p.piece.at(altar.master());
        // the altar's master faces as the page draws it, turned as the game turns a direction (D372); the chest on its step faces so too
        net.minecraft.core.Direction facing = net.minecraft.world.level.block.Rotation.values()[p.piece.rolls().turn()].rotate(altar.facing());
        BlockState masterState = level.getBlockState(master);
        check(masterState.getBlock() instanceof com.mrgregles.bsp_dungeons_bosses_loot.block.BossAltarBlock && masterState.getValue(BlockStateProperties.HORIZONTAL_FACING) == facing,
                form + "'s altar master at " + master + " is " + masterState + ", not facing " + facing);
        check(master.relative(facing).equals(legendary.get(0)) && level.getBlockState(legendary.get(0)).getValue(BlockStateProperties.HORIZONTAL_FACING) == facing,
                form + "'s Legendary chest is not on the altar's step facing as the altar");
        for (BoundingBox door : copy.parts().vaultDoors()) {
            for (BlockPos q : BlockPos.betweenClosed(door.minX(), door.minY(), door.minZ(), door.maxX(), door.maxY(), door.maxZ())) {
                check(level.getBlockState(q).getBlock() instanceof VaultDoorBlock, form + "'s vault door at " + q + " is " + level.getBlockState(q));
            }
        }
        // every chest with its table, protected
        for (Map.Entry<BlockPos, String> e : r.tables().entrySet()) {
            check(tableAt(level, e.getKey()).equals(e.getValue()) && index.isProtected(e.getKey()), form + "'s chest at " + e.getKey() + " holds " + tableAt(level, e.getKey()) + ", not " + e.getValue());
        }
        // every trap spot: its block, armed, facing as recorded
        int rows = 0;
        for (int i = 0; i < p.piece.rolls().traps().length; i++) if (p.piece.rolls().traps()[i] >= 0) rows += p.file.traps.get(i).variants().get(p.piece.rolls().traps()[i]).traps().size();
        check(copy.spots().size() == rows, form + " registered " + copy.spots().size() + " trap blocks, its rolled traps place " + rows);
        for (TrapSpot t : copy.spots()) {
            BlockState st = level.getBlockState(t.pos());
            check(BuiltInRegistries.BLOCK.getKey(st.getBlock()).equals(t.block()), form + "'s trap spot " + t + " holds " + st);
            if (st.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) check(st.getValue(BlockStateProperties.HORIZONTAL_FACING) == t.facing(), form + "'s trap " + t + " faces " + st);
            check(st.hasProperty(TrapBlock.ARMED) && st.getValue(TrapBlock.ARMED), form + "'s trap " + t + " is not armed");
        }
        // guards and the boss stand in the open on a floor
        List<BlockPos> stands = new ArrayList<>(r.guards());
        stands.addAll(r.boss());
        for (BlockPos q : stands) check(!level.getBlockState(q).isSolid() && !level.getBlockState(q.above()).isSolid() && !level.getBlockState(q.below()).isAir(), form + ": " + q + " is no place to stand");
        // the puzzle: every spot protected, read by its rule, showing its first look
        for (BlockPos s : copy.parts().puzzleSpots()) check(index.isProtected(s), form + "'s puzzle spot " + s + " is not protected");
        firstLook(level, copy, form);
        // the ore: the rolled veins, each vein in its kind and each block in its level's ore, and no ore the copy does not write
        // (none in a small or arena form; the large Open Pit's ore cart is drawn on the page only and its rail written, D460)
        CopyRolls rolls = p.piece.rolls();
        int written = 0;
        for (Map.Entry<BlockPos, Integer> e : p.piece.cells().entrySet()) {
            if (oreBlocks.contains(BuiltInRegistries.BLOCK.getKey(p.file.state(rolls.palette(), e.getValue()).getBlock()))) written++;
        }
        DungeonFile.Ores o = p.file.ores;
        Map<ResourceLocation, Integer> rolled = new HashMap<>();
        int total = 0;
        if (o != null) {
            boolean reliquary = "ores".equals(o.kit());
            int k = 0;
            for (int v = 0; v < rolls.veins().length; v++) {
                int kind = rolls.kinds()[v];
                for (int j = 0; j < rolls.veins()[v]; j++, k++) {
                    int i = rolls.ores()[k];
                    BlockPos q = p.piece.at(o.pos()[i]);
                    boolean deep = o.level()[i] >= 3;
                    ResourceLocation want = !reliquary ? deep ? DEEP_MAGNATITE : MAGNATITE : kind == 1 ? deep ? DEEP_ILLYRIUM : ILLYRIUM : deep ? DEEP_TETRIUM : TETRIUM;
                    check(BuiltInRegistries.BLOCK.getKey(level.getBlockState(q).getBlock()).equals(want), form + ": the ore at " + q + " (level " + o.level()[i] + ", vein " + v + " of kind " + kind + ") is " + level.getBlockState(q) + ", not " + want);
                    rolled.merge(want, 1, Integer::sum);
                    total++;
                }
            }
            check(k == rolls.ores().length, form + "'s veins hold " + k + " blocks, its rolls " + rolls.ores().length);
            int least = reliquary ? 20 : o.levels() >= 4 ? CopyRolls.LARGE_FEWEST : CopyRolls.MIDDLE_FEWEST, most = reliquary ? 40 : o.levels() >= 4 ? CopyRolls.LARGE_MOST : CopyRolls.MIDDLE_MOST;
            check(total >= least && total <= most, form + "'s copy has " + total + " ore blocks");
        }
        int inWorld = 0;
        for (int n : ores.values()) inWorld += n;
        boolean enough = true;
        for (Map.Entry<ResourceLocation, Integer> e : rolled.entrySet()) enough &= ores.getOrDefault(e.getKey(), 0) >= e.getValue();
        check(enough && inWorld == written && written == total, form + " holds " + ores + ", the copy writes " + written + " ore blocks, " + total + " of them rolled: " + rolled);
        // D449: the seal line names the copy's palette; D504: and its turn, read from its start in its middle chunk (the test's
        // placing keeps none there: "turn unknown"; a turned copy's test keeps its start there while it asks, as worldgen would)
        PuzzleTestRoomGameTests.Heard heard = new PuzzleTestRoomGameTests.Heard();
        CommandSourceStack caller = PuzzleTestRoomGameTests.caller(level, p.origin(), Direction.NORTH, heard);
        net.minecraft.world.level.chunk.LevelChunk middle = level.getChunkAt(p.origin());
        Map<net.minecraft.world.level.levelgen.structure.Structure, StructureStart> before = new HashMap<>(middle.getAllStarts());
        String turnWords = ", turn unknown";
        try {
            if (p.turn >= 0) {
                middle.setStartForStructure(p.structure, p.start);
                turnWords = CopyTurnGameTests.WORDS.get(rolls.turn());
            }
            level.getServer().getCommands().performPrefixedCommand(caller, "dbl_dev seal");
        } finally {
            if (p.turn >= 0) middle.setAllStarts(before);
        }
        String letter = p.file.paletteNames.get(rolls.palette());
        check(heard.lines.size() == 1 && heard.lines.get(0).startsWith("Copy " + copy.id() + ": sealed") && heard.lines.get(0).endsWith(turnWords + ", palette " + letter)
                        && heard.lines.get(0).contains(", puzzle " + copy.parts().puzzle() + " unsolved,"),
                form + "'s seal line is " + heard.lines + ", not naming the turn \"" + turnWords + "\" and palette " + letter);
    }

    /** The rule reads the copy's room, and it shows the first roll (the seal's seed) as the rule's reset left it. */
    static void firstLook(ServerLevel level, DungeonCopy copy, String form) {
        CopySeal seal = CopyIndex.get(level).seal(copy.id());
        check(seal != null && !seal.puzzleSolved(), form + "'s copy has no seal or is solved");
        long seed = seal.seed();
        switch (copy.parts().puzzle()) {
            case Counterweights.ID -> {
                Counterweights.Room room = Counterweights.Room.read(level, copy);
                check(room != null && room.pieces().size() == 5 && room.gate().size() == 17 && room.pan().size() == 4, form + ": the counterweights' room does not read");
                int target = Counterweights.target(seed, room.weights(level), room.pan().size());
                check(target > 0, form + ": no gate weight");
                for (int i = 0; i < 17; i++) {
                    check(level.getBlockState(room.gate().get(i)).getValue(MarkedTileBlock.LIGHT) == (i < target ? MarkedTileBlock.Light.HALF : MarkedTileBlock.Light.DIM),
                            form + ": gate tile " + i + " does not show the first roll's weight " + target);
                }
                for (BlockPos s : room.pan()) check(PuzzlePieceBlock.free(level, s), form + ": the pan holds a stone");
            }
            case RailYard.ID -> {
                RailYard.Room room = RailYard.Room.read(level, copy);
                check(room != null && room.yard().switches() == 7 && room.yard().bays() == 8 && room.levers().size() == 4, form + ": the rail yard does not read");
                RailYard.Roll roll = RailYard.roll(seed, room.yard(), room.levers().size());
                for (BlockPos l : room.levers()) check(level.getBlockState(l).getValue(PuzzleLeverBlock.NOTCH) == PuzzleLeverBlock.Notch.LEFT, form + ": a lever is not at the left");
                int bits = roll.switches(0);
                check(RailYard.switches(level, room, roll) == bits, form + ": the levers do not stand as the start");
                for (int i = 0; i < room.switches().size(); i++) {
                    RailShape want = room.shapes()[i][(bits >> i) & 1];
                    check(want == null || level.getBlockState(room.switches().get(i)).getValue(RailBlock.SHAPE) == want, form + ": switch " + i + " is not set for the first roll");
                }
                for (int i = 0; i < room.gate().size(); i++) {
                    check(level.getBlockState(room.gate().get(i)).getValue(MarkedTileBlock.LIGHT) == (i == roll.target() ? MarkedTileBlock.Light.HALF : MarkedTileBlock.Light.DIM),
                            form + ": gate tile " + i + " does not show the first roll's bay " + roll.target());
                }
                List<Minecart> carts = level.getEntitiesOfClass(Minecart.class, room.area(), e -> RailYard.copyOf(e) == copy.id());
                check(carts.size() == 1 && carts.get(0).position().distanceToSqr(RailYard.seat(level, room.start())) < 0.01, form + ": the yard's cart is not one at its start: " + carts);
            }
            case FittingStones.ID -> {
                FittingStones.Room room = FittingStones.Room.read(level, copy);
                check(room != null && room.valid(), form + ": the fitting stones' room is not valid");
                FittingStones.Roll roll = FittingStones.roll(seed, room.stones().size());
                check(roll != null, form + ": no roll for " + room.stones().size() + " stones");
                int r = TurningPlinthBlockEntity.rollOf(seed);
                boolean[] used = new boolean[roll.shapes().size()];
                for (BlockPos s : room.stones()) {
                    check(level.getBlockEntity(s) instanceof PuzzlePieceBlockEntity, form + ": no stone at " + s);
                    PuzzlePieceBlockEntity be = (PuzzlePieceBlockEntity) level.getBlockEntity(s);
                    check(be.roll() == r, form + ": the stone at " + s + " was not cut for the first roll");
                    List<int[]> cells = rc(PuzzlePieceBlock.socketCells(be.cells(), 0, room.wall()));
                    int j = -1;
                    for (int i = 0; i < used.length && j < 0; i++) if (!used[i] && same(cells, roll.shapes().get(i))) j = i;
                    check(j >= 0, form + ": the stone at " + s + " is no shape of the first roll");
                    used[j] = true;
                }
                for (int i = 0; i < room.tiles().size(); i++) {
                    check(level.getBlockState(room.tiles().get(i)).getValue(MarkedTileBlock.LIGHT) == (roll.isRock(i) ? MarkedTileBlock.Light.DIM : MarkedTileBlock.Light.HALF),
                            form + ": socket tile " + i + " does not show the first roll");
                }
            }
            default -> FirstReliquaryCopyGameTests.firstLook(level, copy, form, seed);
        }
    }

    /**
     * D433: a small copy registered as an arena (as BSP-Region Guard's placement will register one, DBL-6) is never sealed,
     * its Legendary chest opens to a survival player's hand, no guard spot waits, and a survival player standing at a guard
     * spot wakes none; its puzzle stands as written (the rule's pieces stand still in an arena copy). The registrar, given
     * its record afterwards, does not register it again as a world copy.
     */
    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void a_small_copy_registered_as_an_arena_opens_and_wakes_no_guard(GameTestHelper h) {
        Placed[] c = new Placed[1];
        DungeonCopy[] arena = new DungeonCopy[1];
        h.startSequence()
                .thenExecute(() -> {
                    c[0] = null;
                    Placed p = new Placed(h, "2s", r -> r.puzzle() == 0, 49, 0);
                    c[0] = p;
                    p.placeAll(); // offers the record to the registrar's queue, drained at the end of the next tick
                    CopyRecord r = p.record();
                    arena[0] = CopyIndex.get(p.level).register(p.key(), r.box(), true, r.spots(), r.entrance(), r.rooms(), r.parts(), r.guards());
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    check(c[0] != null && arena[0] != null, "the arena copy was not placed");
                    Placed p = c[0];
                    try {
                        CopyIndex index = CopyIndex.get(p.level);
                        DungeonCopy copy = p.registered();
                        check(copy.id() == arena[0].id() && copy.arena(), "the registrar registered the arena's record again as " + copy);
                        check(index.all().stream().filter(o -> o.box().intersects(p.box)).count() == 1, "two copies stand in the arena's box");
                        check(!index.isSealed(copy.id()), "the arena copy is sealed");
                        check(index.guardSpots(copy.id()).size() == p.file.parts.guards().length && index.waitingGuardSpots(copy.id()).isEmpty(), "the arena copy's guard spots wait");
                        // a survival player at each guard spot in turn wakes none
                        for (BlockPos spot : index.guardSpots(copy.id())) {
                            ServerPlayer near = p.player(spot);
                            TrapNearby.addPlayerForTests(near, AABB.of(p.box));
                            try {
                                check(Guards.wake(p.level) == 0, "a player at " + spot + " woke an arena copy's guards");
                            } finally {
                                TrapNearby.removePlayerForTests(near);
                            }
                        }
                        check(p.level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, AABB.of(p.box), m -> Guards.markOf(m) != null).isEmpty(), "the arena copy has guards");
                        // the Legendary chest opens to a survival hand
                        BlockPos chest = copy.parts().legendaryChest();
                        ServerPlayer opener = p.player(chest.relative(p.file.parts.altar().facing()));
                        hand(p.level, opener, chest, Direction.UP);
                        check(opener.containerMenu != opener.inventoryMenu, "the arena's Legendary chest did not open to a survival hand");
                        opener.closeContainer();
                        // the puzzle stands as written: the gate dark, no first roll shown
                        Counterweights.Room room = Counterweights.Room.read(p.level, copy);
                        check(room != null, "the arena's counterweights do not read");
                        for (BlockPos g : room.gate()) check(p.level.getBlockState(g).getValue(MarkedTileBlock.LIGHT) == MarkedTileBlock.Light.DIM, "an arena gate tile was lit");
                    } finally {
                        p.finish();
                    }
                })
                .thenSucceed();
    }

    // ---- each small form's puzzles solved by hand ------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_open_pit_small_counterweights_are_solved_by_a_survival_players_hands(GameTestHelper h) {
        drive(h, "1s", 0, 50);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_open_pit_small_rail_yard_is_solved_by_a_survival_players_hands_with_their_own_minecart_in_the_gates_bay(GameTestHelper h) {
        drive(h, "1s", 1, 51);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_open_pit_small_fitting_stones_are_solved_by_a_survival_players_hands(GameTestHelper h) {
        drive(h, "1s", 2, 52);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_slanted_mine_small_counterweights_are_solved_by_a_survival_players_hands(GameTestHelper h) {
        drive(h, "2s", 0, 53);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_slanted_mine_small_rail_yard_is_solved_by_a_survival_players_hands_with_their_own_minecart_in_the_gates_bay(GameTestHelper h) {
        drive(h, "2s", 1, 54);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_slanted_mine_small_fitting_stones_are_solved_by_a_survival_players_hands(GameTestHelper h) {
        drive(h, "2s", 2, 55);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_workshop_terraces_small_counterweights_are_solved_by_a_survival_players_hands(GameTestHelper h) {
        drive(h, "3s", 0, 56);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_workshop_terraces_small_rail_yard_is_solved_by_a_survival_players_hands_with_their_own_minecart_in_the_gates_bay(GameTestHelper h) {
        drive(h, "3s", 1, 57);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_workshop_terraces_small_fitting_stones_are_solved_by_a_survival_players_hands(GameTestHelper h) {
        drive(h, "3s", 2, 58);
    }

    /**
     * D439: a whole small copy of the form rolling puzzle {@code k} of its pool (by seed search), placed with its land
     * ticking and registered; then driven to a solve by a survival player's hands, the puzzle unsolved until the last hand;
     * after it, the copy is open (its boss alive, its puzzle solved).
     */
    private static void drive(GameTestHelper h, String form, int k, int slot) {
        drive(h, form, k, slot, -1);
    }

    /**
     * As above, the copy turned {@code turn} quarters clockwise (-1: an older test's unturned copy, D509; DBL-4b2, D510).
     * Before the first hand, the room the rule reads is checked to be the page's room in every turn (D511,
     * {@link TurnedPuzzleGameTests#samePagesRoom}).
     */
    static void drive(GameTestHelper h, String form, int k, int slot, int turn) {
        Placed[] c = new Placed[1];
        GameTestSequence seq = h.startSequence()
                .thenExecute(() -> {
                    c[0] = null;
                    Placed p = new Placed(h, form, r -> r.puzzle() == k, slot, 2, turn);
                    c[0] = p;
                    p.placeAll();
                })
                .thenWaitUntil(() -> {
                    check(c[0] != null, form + "'s copy was not placed");
                    check(RULES.get(k).equals(c[0].registered().parts().puzzle()), form + "'s copy rolled " + c[0].registered().parts().puzzle());
                })
                .thenExecute(() -> {
                    check(c[0] != null, form + "'s copy was not placed");
                    TurnedPuzzleGameTests.samePagesRoom(c[0]);
                });
        seq = switch (k) {
            case 0 -> counterweights(seq, c);
            case 1 -> railYard(seq, c);
            default -> fittingStones(seq, c);
        };
        seq.thenExecute(() -> {
                    check(c[0] != null, form + "'s copy was not placed");
                    Placed p = c[0];
                    try {
                        DungeonCopy copy = p.registered();
                        CopySeal seal = CopyIndex.get(p.level).seal(copy.id());
                        check(seal.puzzleSolved() && seal.bossAlive() && !CopyIndex.get(p.level).isSealed(copy.id()), form + "'s solved copy is still sealed");
                    } finally {
                        p.finish();
                    }
                })
                .thenSucceed();
    }

    /** The counterweights: the stones weighing the gate's weight lifted and set on the pan, one each {@link #REST}. */
    private static GameTestSequence counterweights(GameTestSequence seq, Placed[] c) {
        List<int[]> moves = new ArrayList<>();
        Object[] held = new Object[2]; // the room, the player
        seq = seq.thenExecute(() -> {
            check(c[0] != null, "the copy was not placed");
            Placed p = c[0];
            DungeonCopy copy = p.registered();
            Counterweights.Room room = Counterweights.Room.read(p.level, copy);
            check(room != null, p.form + ": the counterweights do not read");
            int[] w = room.weights(p.level);
            int target = Counterweights.target(CopyIndex.get(p.level).seal(copy.id()).seed(), w, room.pan().size());
            int answer = 0;
            for (int m = 1; m < 1 << w.length && answer == 0; m++) {
                int sum = 0;
                for (int i = 0; i < w.length; i++) if ((m >> i & 1) != 0) sum += w[i];
                if (sum == target && Integer.bitCount(m) <= room.pan().size()) answer = m;
            }
            check(answer != 0, p.form + ": no stones weigh the gate's " + target);
            int pan = 0;
            for (int i = 0; i < w.length; i++) if ((answer >> i & 1) != 0) moves.add(new int[]{i, pan++});
            held[0] = room;
            held[1] = p.player(room.pan().get(0));
        });
        for (int step = 0; step < 4; step++) {
            int s = step;
            seq = seq.thenExecuteAfter(REST, () -> {
                check(c[0] != null && held[0] != null, "the counterweights were not read");
                if (s >= moves.size()) return;
                Placed p = c[0];
                Counterweights.Room room = (Counterweights.Room) held[0];
                ServerPlayer player = (ServerPlayer) held[1];
                check(CopyIndex.get(p.level).isSealed(p.registered().id()), p.form + ": the puzzle solved before its last stone was set");
                BlockPos from = room.pieces().get(moves.get(s)[0]), to = room.pan().get(moves.get(s)[1]);
                hand(p.level, player, from, Direction.UP);
                check(p.level.getBlockState(from).getValue(PuzzlePieceBlock.LIFTED), p.form + ": a hand did not lift the stone at " + from);
                hand(p.level, player, to.below(), Direction.UP);
                check(p.level.getBlockState(to).getBlock() instanceof PuzzlePieceBlock, p.form + ": the stone did not go to the pan at " + to);
            });
        }
        return seq.thenIdle(REST).thenWaitUntil(() -> {
            check(c[0] != null, "the copy was not placed");
            check(CopyIndex.get(c[0].level).seal(c[0].registered().id()).puzzleSolved(), c[0].form + ": the pan holding the gate's weight has not solved the puzzle");
        });
    }

    /**
     * The rail yard: a player's own minecart (no rule's) set in the gate's bay first; the levers that reach the gate's bay
     * thrown by hand, the rule's cart sent by a hand, the cart reaching the bay solving the puzzle. The player's cart is
     * never taken as the rule's, nor taken away; the yard's rails all stand; nothing drops; one rule's cart stays.
     */
    private static GameTestSequence railYard(GameTestSequence seq, Placed[] c) {
        Object[] held = new Object[4]; // the room, the player, the player's own cart, the rails at the yard's spots
        // a player stands in a yard whose land has its creatures: a hand on the cart while fresh far land (a few ticks old)
        // has not loaded its creatures is held (D461), so the hands wait for that, not a tick count
        return seq.thenWaitUntil(() -> {
                    check(c[0] != null, "the copy was not placed");
                    DungeonCopy copy = c[0].registered();
                    check(RailYard.Room.read(c[0].level, copy) != null, c[0].form + ": the rail yard does not read");
                    Set<ChunkPos> yard = new HashSet<>();
                    for (BlockPos s : copy.parts().puzzleSpots()) yard.add(new ChunkPos(s));
                    for (ChunkPos cp : yard) check(c[0].level.areEntitiesLoaded(cp.toLong()), c[0].form + ": the yard's chunk " + cp + " has not loaded its creatures yet");
                })
                .thenExecute(() -> {
                    check(c[0] != null, "the copy was not placed");
                    Placed p = c[0];
                    DungeonCopy copy = p.registered();
                    RailYard.Room room = RailYard.Room.read(p.level, copy);
                    check(room != null, p.form + ": the rail yard does not read");
                    RailYard.Roll roll = RailYard.roll(CopyIndex.get(p.level).seal(copy.id()).seed(), room.yard(), room.levers().size());
                    Vec3 bay = RailYard.seat(p.level, room.bays().get(roll.target()));
                    Minecart own = new Minecart(p.level, bay.x, bay.y, bay.z);
                    p.level.addFreshEntity(own);
                    p.spawned.add(own);
                    ServerPlayer player = p.player(room.levers().get(0));
                    int answer = roll.answer(room.yard());
                    for (int i = 0; i < room.levers().size(); i++) if ((answer >> i & 1) != 0) hand(p.level, player, room.levers().get(i), Direction.UP);
                    check(CopyIndex.get(p.level).isSealed(copy.id()), p.form + ": the levers alone solved the yard");
                    held[0] = room;
                    held[1] = player;
                    held[2] = own;
                    held[3] = rails(p.level, copy);
                })
                .thenExecuteAfter(PuzzleLeverBlock.THROW_TICKS + 2, () -> {
                })
                .thenWaitUntil(() -> {
                    check(c[0] != null && held[0] != null, "the yard was not read");
                    // the test world keeps its far land: a yard's cart of an earlier run's copy, saved there, loads with the land later
                    int id = c[0].registered().id();
                    for (Minecart m : c[0].level.getEntitiesOfClass(Minecart.class, AABB.of(c[0].box).inflate(2), m -> RailYard.isCart(m) && RailYard.copyOf(m) != id)) m.discard();
                    check(c[0].level.getEntitiesOfClass(Minecart.class, ((RailYard.Room) held[0]).area(), m -> RailYard.copyOf(m) == id).size() == 1, c[0].form + ": the yard has no one cart");
                })
                .thenExecute(() -> {
                    check(c[0] != null && held[0] != null, "the yard was not read");
                    Placed p = c[0];
                    RailYard.Room room = (RailYard.Room) held[0];
                    int id = p.registered().id();
                    List<Minecart> carts = p.level.getEntitiesOfClass(Minecart.class, room.area(), m -> RailYard.copyOf(m) == id);
                    check(carts.size() == 1, p.form + ": the yard has " + carts.size() + " rule's carts");
                    ((ServerPlayer) held[1]).interactOn(carts.get(0), InteractionHand.MAIN_HAND);
                    check(RailYard.running(p.level, p.registered().id()), p.form + ": a hand did not send the yard's cart");
                })
                .thenWaitUntil(() -> {
                    check(c[0] != null && held[0] != null, "the yard was not read");
                    if (!CopyIndex.get(c[0].level).seal(c[0].registered().id()).puzzleSolved()) {
                        throw new GameTestAssertException(c[0].form + ": the yard's cart has not solved the puzzle: " + yard(c[0], (RailYard.Room) held[0], (Minecart) held[2]));
                    }
                })
                .thenExecuteAfter(RailYard.WAIT_TICKS + 2, () -> {
                    check(c[0] != null && held[0] != null, "the yard was not read");
                    Placed p = c[0];
                    DungeonCopy copy = p.registered();
                    RailYard.Room room = (RailYard.Room) held[0];
                    Minecart own = (Minecart) held[2];
                    check(own.isAlive() && !RailYard.isCart(own) && RailYard.copyOf(own) == -1, p.form + ": the player's own minecart was taken away or taken as the rule's");
                    check(p.level.getEntitiesOfClass(Minecart.class, room.area().inflate(2), m -> RailYard.copyOf(m) == copy.id()).size() == 1, p.form + ": the yard does not keep one rule's cart");
                    int rails = rails(p.level, copy);
                    check(rails == (Integer) held[3] && rails == 55, p.form + ": the yard has " + rails + " rails at its spots, not the " + held[3] + " it had");
                    check(RailYard.Room.read(p.level, copy) != null && RailYard.Room.read(p.level, copy).yard().bays() == 8, p.form + ": the yard no longer reads");
                    List<ItemEntity> dropped = p.level.getEntitiesOfClass(ItemEntity.class, AABB.of(p.box));
                    StringBuilder what = new StringBuilder();
                    for (ItemEntity e : dropped) what.append(' ').append(e.getItem()).append(" at ").append(e.blockPosition().toShortString()).append(" (").append(p.level.getBlockState(e.blockPosition())).append(')');
                    check(dropped.isEmpty(), p.form + ": something dropped in the copy:" + what);
                });
    }

    /** What the yard shows, for a failure: the roll, the levers, the switches, the carts. */
    private static String yard(Placed p, RailYard.Room room, Minecart own) {
        DungeonCopy copy = p.registered();
        RailYard.Roll roll = RailYard.roll(CopyIndex.get(p.level).seal(copy.id()).seed(), room.yard(), room.levers().size());
        StringBuilder b = new StringBuilder("target bay " + roll.target() + ", answer " + roll.answer(room.yard()) + ", running " + RailYard.running(p.level, copy.id()) + "; levers");
        for (BlockPos l : room.levers()) b.append(' ').append(p.level.getBlockState(l).getValue(PuzzleLeverBlock.NOTCH));
        int bits = RailYard.switches(p.level, room, roll);
        b.append("; switches want ").append(bits).append(" leading to bay ").append(room.yard().bay(bits)).append(", stand");
        for (int i = 0; i < room.switches().size(); i++) b.append(' ').append(p.level.getBlockState(room.switches().get(i)).getValue(RailBlock.SHAPE)).append('/').append(room.shapes()[i][(bits >> i) & 1]);
        b.append("; carts");
        for (Minecart m : p.level.getEntitiesOfClass(Minecart.class, room.area().inflate(4))) b.append(' ').append(RailYard.isCart(m) ? "rule" : "own").append('@').append(m.position());
        b.append("; bays");
        for (BlockPos bay : room.bays()) b.append(' ').append(bay.toShortString());
        b.append("; own cart alive ").append(own.isAlive()).append(" at ").append(own.position());
        return b.toString();
    }

    /** How many of the copy's puzzle spots hold a rail. */
    private static int rails(ServerLevel level, DungeonCopy copy) {
        int n = 0;
        for (BlockPos s : copy.parts().puzzleSpots()) if (level.getBlockState(s).getBlock() instanceof BaseRailBlock) n++;
        return n;
    }

    /** The fitting stones: each stone lifted, turned in the hand to the answer's turn and set at the answer's tile. */
    private static GameTestSequence fittingStones(GameTestSequence seq, Placed[] c) {
        return seq.thenIdle(3).thenExecute(() -> {
            check(c[0] != null, "the copy was not placed");
            Placed p = c[0];
            DungeonCopy copy = p.registered();
            FittingStones.Room room = FittingStones.Room.read(p.level, copy);
            check(room != null && room.valid(), p.form + ": the fitting stones do not read");
            int n = room.stones().size();
            FittingStones.Roll roll = FittingStones.roll(CopyIndex.get(p.level).seal(copy.id()).seed(), n);
            check(roll != null, p.form + ": no roll");
            Direction face = room.wall().getOpposite();
            ServerPlayer player = p.player(room.sill().get(room.sill().size() - 1));
            boolean[] used = new boolean[n];
            List<BlockPos> stones = List.copyOf(room.stones());
            for (int i = 0; i < n; i++) {
                check(!CopyIndex.get(p.level).seal(copy.id()).puzzleSolved(), p.form + ": the socket solved before its last stone was set");
                BlockPos st = stones.get(i);
                PuzzlePieceBlockEntity be = (PuzzlePieceBlockEntity) p.level.getBlockEntity(st);
                check(be != null, p.form + ": no stone at " + st);
                List<int[]> base = rc(PuzzlePieceBlock.socketCells(be.cells(), 0, room.wall()));
                int j = -1;
                for (int s = 0; s < n && j < 0; s++) if (!used[s] && same(base, roll.shapes().get(s))) j = s;
                check(j >= 0, p.form + ": the stone at " + st + " has no answer's shape");
                used[j] = true;
                hand(p.level, player, st, face);
                check(p.level.getBlockState(st).getValue(PuzzlePieceBlock.LIFTED), p.form + ": a hand did not lift the stone at " + st);
                for (int t = (4 - p.level.getBlockState(st).getValue(PuzzlePieceBlock.TURN)) & 3; t > 0; t--) hand(p.level, player, st, face);
                hand(p.level, player, room.tiles().get(roll.at()[j]), face);
                check(p.level.getBlockState(room.fronts().get(roll.at()[j])).getBlock() instanceof PuzzlePieceBlock, p.form + ": the stone from " + st + " was not set at tile " + roll.at()[j]);
            }
        }).thenIdle(REST).thenWaitUntil(() -> {
            check(c[0] != null, "the copy was not placed");
            check(CopyIndex.get(c[0].level).seal(c[0].registered().id()).puzzleSolved(), c[0].form + ": the full socket has not solved the puzzle; " + socket(c[0]));
        });
    }

    /** What the socket shows, for a failure: the roll, each stone's state and place, the cells each stone covers, the seal. */
    private static String socket(Placed p) {
        DungeonCopy copy = p.registered();
        FittingStones.Room room = FittingStones.Room.read(p.level, copy);
        if (room == null) return "the room does not read";
        CopySeal seal = CopyIndex.get(p.level).seal(copy.id());
        FittingStones.Roll roll = FittingStones.roll(seal.seed(), room.stones().size());
        StringBuilder b = new StringBuilder("valid " + room.valid() + ", roll at " + (roll == null ? "none" : Arrays.toString(roll.at()) + " turns " + Arrays.toString(roll.turns())
                + " rock cells " + java.util.stream.IntStream.range(0, 16).filter(roll::isRock).boxed().toList()) + "; stones");
        for (BlockPos st : room.stones()) {
            BlockState s = p.level.getBlockState(st);
            b.append(' ').append(st.toShortString()).append(' ');
            if (s.getBlock() instanceof PuzzlePieceBlock) b.append("lifted ").append(s.getValue(PuzzlePieceBlock.LIFTED)).append(" turn ").append(s.getValue(PuzzlePieceBlock.TURN))
                    .append(" moving ").append(PuzzlePieceBlock.isMoving(p.level, st));
            else b.append(s);
        }
        b.append("; cover ").append(Arrays.toString(room.cover(p.level))).append("; seal solved ").append(seal.puzzleSolved()).append(", sealed ").append(CopyIndex.get(p.level).isSealed(copy.id()));
        return b.toString();
    }
}
