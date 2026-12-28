package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyPiece;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRolls;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonFile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepCopyGameTests.overlayCells;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepCopyGameTests.seedOf;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepFormGameTests.cell;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.chunksOf;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.SetupGameTests.EMPTY;

/**
 * The First Reliquary's ore (D570, D586): each version copy rolls 20 to 40 blocks of Tetrium and Illyrium from its seed as
 * the page's {@code ores} kit grows them, written in each vein's kind of ore for its level; none in the arena form. The
 * Carvers' Deep's rolls stay seed for seed as they were: {@link CopyTurnGameTests}' digests hold them, ore included.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class FirstReliquaryOreGameTests {
    static final List<String> VERSIONS = List.of("1", "2", "3");
    static final ResourceLocation TETRIUM = new ResourceLocation("bsp_core", "tetrium_ore"), DEEP_TETRIUM = new ResourceLocation("bsp_core", "deepslate_tetrium_ore");
    static final ResourceLocation ILLYRIUM = new ResourceLocation("bsp_core", "illyrium_ore"), DEEP_ILLYRIUM = new ResourceLocation("bsp_core", "deepslate_illyrium_ore");
    /** The page's {@code ores} kit's level shares (level 3 what is left). */
    static final double[] SHARE = {0.10, 0.15, 0.0, 0.35};

    static DungeonFile file(String form) {
        DungeonFile f = DungeonFile.get(FirstReliquaryFileGameTests.fileId(form));
        check(f != null, "the form " + form + "'s file does not read");
        return f;
    }

    static CompoundTag rootOf(ServerLevel level, String form) {
        try (InputStream in = level.getServer().getResourceManager().getResource(new ResourceLocation(BspDungeonsBossesLoot.MODID, "dungeons/first_reliquary/" + form + ".nbt")).orElseThrow().open()) {
            return NbtIo.readCompressed(in);
        } catch (Exception e) {
            throw new GameTestAssertException("the form " + form + " does not read: " + e);
        }
    }

    /** Whether {@code kinds} follow the kit's cycle of five from some start: the second and fourth of every five Illyrium (1), the rest Tetrium (0). */
    static int cycleStart(int[] kinds) {
        for (int c = 0; c < 5; c++) {
            boolean all = true;
            for (int v = 0; v < kinds.length && all; v++) {
                int place = (c + v) % 5;
                all = kinds[v] == (place == 1 || place == 3 ? 1 : 0);
            }
            if (all) return c;
        }
        return -1;
    }

    /**
     * D570: over 2,000 seeds of each version, a copy's ore is 20 to 40 blocks, every count of the range rolled; each level
     * holds the page's share (rounded, level 3 what is left); each vein is 1 to 6 blocks of one level grown through
     * touching candidates; no block is ore twice, none in a cell a rolled trap, puzzle or room dressing writes; each vein
     * Tetrium or Illyrium by the kit's cycle of five (two in five Illyrium, the cycle's start rolled); Tetrium and Illyrium
     * ore on levels 1 and 2, their deepslate ores on 3 and 4, the same in every palette; the most on the lowest two levels.
     * The arena form carries no candidates and rolls none.
     */
    @GameTest(template = EMPTY, timeoutTicks = 400, batch = "dbl_reliquary_ores")
    public void every_first_reliquary_version_rolls_tetrium_and_illyrium_veins_from_its_seed_as_the_pages_kit_does(GameTestHelper h) {
        DungeonFile arena = file("arena");
        check(arena.ores == null, "the arena form carries ore candidates");
        for (int s = 0; s < 50; s++) check(CopyRolls.roll(arena, seedOf(s)).ores().length == 0, "the arena form rolled ore");
        for (String form : VERSIONS) {
            DungeonFile f = file(form);
            DungeonFile.Ores o = f.ores;
            check(o != null && o.pos().length > 1000, form + " has " + (o == null ? "no" : o.pos().length) + " ore candidates");
            check("ores".equals(o.kit()) && o.levels() == 4 && o.kinds() == 2, form + "'s ore is kit " + o.kit() + " over " + o.levels() + " levels, " + o.kinds() + " kinds");
            ResourceLocation[][] want = {{TETRIUM, DEEP_TETRIUM}, {ILLYRIUM, DEEP_ILLYRIUM}};
            for (int pal = 0; pal < f.paletteCount(); pal++) for (int kind = 0; kind < 2; kind++) for (int deep = 0; deep < 2; deep++) {
                ResourceLocation got = BuiltInRegistries.BLOCK.getKey(f.state(pal, o.states()[2 * kind + deep]).getBlock());
                check(got.equals(want[kind][deep]), form + "'s palette " + f.paletteNames.get(pal) + " writes " + got + " for " + want[kind][deep]);
            }
            Set<Integer> counts = new HashSet<>(), starts = new HashSet<>();
            long[] byLevel = new long[5];
            long veinsSeen = 0, illyrium = 0, oreSeen = 0;
            int short3 = 0;
            for (int s = 0; s < 2000; s++) {
                CopyRolls r = CopyRolls.roll(f, seedOf(s));
                check(r.equals(CopyRolls.roll(f, seedOf(s))), form + ": one seed rolled two copies");
                check(r.fits(f), form + ": the rolls " + r + " do not fit their own file");
                int n = r.ores().length;
                counts.add(n);
                check(n >= 20 && n <= 40, form + " rolled " + n + " ore blocks, not 20 to 40");
                int[] quota = new int[4];
                int given = 0;
                for (int l : new int[]{0, 1, 3}) given += quota[l] = (int) Math.round(n * SHARE[l]);
                quota[2] = n - given;
                check(r.kinds().length == r.veins().length, form + ": " + r.kinds().length + " kinds for " + r.veins().length + " veins");
                int start = cycleStart(r.kinds());
                check(start >= 0, form + ": the veins' kinds " + Arrays.toString(r.kinds()) + " follow no cycle of five");
                if (r.veins().length >= 5) starts.add(start);
                int[] got = new int[4];
                Set<Integer> written = overlayCells(f, r), seen = new HashSet<>();
                int k = 0;
                for (int v = 0; v < r.veins().length; v++) {
                    int size = r.veins()[v];
                    check(size >= 1 && size <= CopyRolls.VEIN_MOST, form + " rolled a vein of " + size);
                    int level = o.level()[r.ores()[k]];
                    List<Integer> vein = new ArrayList<>();
                    for (int j = 0; j < size; j++, k++) {
                        int c = r.ores()[k], p = o.pos()[c];
                        check(seen.add(c), form + ": the candidate " + cell(p) + " is ore twice");
                        check(!written.contains(p), form + ": ore at " + cell(p) + ", a cell the copy's rolled overlays write");
                        check(o.level()[c] == level, form + ": a vein crosses from level " + level + " to " + o.level()[c]);
                        if (j > 0) {
                            boolean touches = false;
                            for (int q : vein) touches |= Math.abs(DungeonFile.x(q) - DungeonFile.x(p)) + Math.abs(DungeonFile.y(q) - DungeonFile.y(p)) + Math.abs(DungeonFile.z(q) - DungeonFile.z(p)) == 1;
                            check(touches, form + ": the vein's block at " + cell(p) + " touches none before it");
                        }
                        ResourceLocation block = BuiltInRegistries.BLOCK.getKey(f.state(0, o.state(c, r.kinds()[v])).getBlock());
                        check(block.equals(want[r.kinds()[v]][level >= 3 ? 1 : 0]), form + ": a level " + level + " vein of kind " + r.kinds()[v] + " is " + block);
                        vein.add(p);
                    }
                    got[level - 1] += size;
                    byLevel[level] += size;
                    if (size < CopyRolls.VEIN_FEWEST) short3++;
                    veinsSeen++;
                    illyrium += r.kinds()[v];
                    oreSeen += size;
                }
                check(Arrays.equals(got, quota), form + " spread its " + n + " ore blocks " + Arrays.toString(got) + " over its levels, not " + Arrays.toString(quota));
            }
            check(counts.size() == 21, form + " rolled only " + counts.size() + " of the 21 ore counts");
            check(starts.size() == 5, form + ": the kinds' cycle started at only " + starts + " of five places");
            double share = (double) illyrium / veinsSeen;
            check(share > 0.35 && share < 0.45, form + ": " + illyrium + " of " + veinsSeen + " veins Illyrium, not about two in five");
            long lowest = byLevel[3] + byLevel[4], rest = byLevel[1] + byLevel[2];
            check(lowest > 2 * rest, form + ": the lowest two levels hold " + lowest + " ore blocks, the others " + rest);
            check((double) oreSeen / veinsSeen >= CopyRolls.VEIN_FEWEST && short3 * 3 < veinsSeen, form + ": " + short3 + " of " + veinsSeen + " veins under three blocks");
        }
        h.succeed();
    }

    /**
     * The veins and their kinds are drawn after every other roll (D434): the same file read without its ore candidates rolls
     * every seed's traps, puzzle, rooms and palette alike; and a copy's veins differ with its seed.
     */
    @GameTest(template = EMPTY, timeoutTicks = 400, batch = "dbl_reliquary_ores")
    public void the_reliquarys_ore_is_drawn_after_every_other_roll(GameTestHelper h) {
        boolean lootr = ModList.get().isLoaded("lootr");
        for (String form : VERSIONS) {
            DungeonFile f = file(form);
            CompoundTag root = rootOf(h.getLevel(), form);
            root.remove("ores");
            DungeonFile bare = DungeonFile.of(new ResourceLocation(BspDungeonsBossesLoot.MODID, "test_bare_reliquary_" + form), root, lootr);
            check(bare.ores == null, form + " read without ores still has some");
            Set<String> veins = new HashSet<>();
            for (int s = 0; s < 2000; s++) {
                CopyRolls a = CopyRolls.roll(f, seedOf(s)), b = CopyRolls.roll(bare, seedOf(s));
                check(Arrays.equals(a.traps(), b.traps()) && a.puzzle() == b.puzzle() && Arrays.equals(a.rooms(), b.rooms()) && a.palette() == b.palette(),
                        form + ": seed " + s + " rolls " + a + " with ore and " + b + " without");
                check(b.ores().length == 0 && b.kinds().length == 0, form + " without candidates rolled ore");
                veins.add(Arrays.toString(a.ores()) + Arrays.toString(a.kinds()));
            }
            check(veins.size() > 1990, form + ": only " + veins.size() + " different sets of veins in 2,000 seeds");
        }
        h.succeed();
    }

    /**
     * A copy's veins and their kinds are saved with its piece and read back; rolls differing only in a vein's kind are
     * different copies; a piece saved before kinds rolled reads every vein as the first kind; kinds that do not fit are
     * refused (one too few, a kind the file does not name, Illyrium in a Carvers' Deep copy). Every ore block a copy writes,
     * chunk by chunk, is its vein's kind for its level. A file whose ore names the wrong number of entries for its kit, or
     * a kit no copy rolls, is refused whole.
     */
    @GameTest(template = EMPTY, timeoutTicks = 400, batch = "dbl_reliquary_ores")
    public void a_reliquary_copys_ore_kinds_are_saved_written_and_refused_where_they_do_not_fit(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        DungeonFile f = file("2");
        CopyRolls r = null;
        for (int s = 0; r == null && s < 200; s++) {
            CopyRolls t = CopyRolls.roll(f, seedOf(s));
            if (Arrays.stream(t.kinds()).anyMatch(k -> k == 1) && Arrays.stream(t.kinds()).anyMatch(k -> k == 0)) r = t;
        }
        check(r != null, "no copy of version 2 in 200 seeds has both Tetrium and Illyrium veins");
        StructurePieceSerializationContext ctx = StructurePieceSerializationContext.fromLevel(level);
        CopyPiece piece = new CopyPiece(f, new BlockPos(1000, 10, 1000), 7L, r);
        CompoundTag saved = piece.createTag(ctx);
        CopyRolls back = new CopyPiece(ctx, saved).rolls();
        check(back.equals(r) && Arrays.equals(back.kinds(), r.kinds()), "the kinds did not come back: " + back + " for " + r);
        CompoundTag old = saved.copy();
        old.getCompound("rolls").remove("kinds");
        CopyRolls older = new CopyPiece(ctx, old).rolls();
        check(older.kinds().length == r.veins().length && Arrays.stream(older.kinds()).allMatch(k -> k == 0) && older.fits(f), "a piece saved before kinds reads " + older);
        int[] flipped = r.kinds().clone();
        flipped[0] = 1 - flipped[0];
        CopyRolls other = new CopyRolls(r.traps(), r.puzzle(), r.rooms(), r.palette(), r.ores(), r.veins(), flipped, r.turn());
        check(!other.equals(r) && other.fits(f), "rolls differing only in a vein's kind are equal, or do not fit");
        check(!new CopyRolls(r.traps(), r.puzzle(), r.rooms(), r.palette(), r.ores(), r.veins(), Arrays.copyOf(r.kinds(), r.kinds().length - 1), r.turn()).fits(f), "one kind too few fits");
        int[] third = r.kinds().clone();
        third[0] = 2;
        check(!new CopyRolls(r.traps(), r.puzzle(), r.rooms(), r.palette(), r.ores(), r.veins(), third, r.turn()).fits(f), "a third kind fits");
        DungeonFile carvers = CarversDeepFormGameTests.file("2m");
        CopyRolls cr = CopyRolls.roll(carvers, seedOf(7));
        check(cr.fits(carvers) && Arrays.stream(cr.kinds()).allMatch(k -> k == 0), "a Carvers' Deep copy rolled a second kind: " + cr);
        int[] ill = cr.kinds().clone();
        ill[0] = 1;
        check(!new CopyRolls(cr.traps(), cr.puzzle(), cr.rooms(), cr.palette(), cr.ores(), cr.veins(), ill, cr.turn()).fits(carvers), "Illyrium fits a Carvers' Deep copy");
        // every ore block written, chunk by chunk, in its vein's kind for its level
        for (String form : VERSIONS) {
            DungeonFile of = file(form);
            CopyRolls rolls = CopyRolls.roll(of, seedOf(11)).withTurn(0);
            CopyPiece whole = new CopyPiece(of, new BlockPos(1003, 10, 997), seedOf(11), rolls);
            int each = 0, all = whole.writesByChunk().values().stream().mapToInt(Integer::intValue).sum();
            for (ChunkPos cp : chunksOf(whole.getBoundingBox())) each += whole.cellsIn(DungeonStructureGameTests.chunkBox(level, cp));
            Map<BlockPos, Integer> cells = whole.cells();
            int ore = 0, k = 0;
            for (int v = 0; v < rolls.veins().length; v++) for (int j = 0; j < rolls.veins()[v]; j++, k++) {
                int i = rolls.ores()[k];
                if (Integer.valueOf(of.ores.state(i, rolls.kinds()[v])).equals(cells.get(DungeonFile.at(whole.corner(), of.ores.pos()[i])))) ore++;
            }
            check(each == all && ore == rolls.ores().length, form + ": the chunks write " + each + " cells, the copy " + all + "; " + ore + " of its "
                    + rolls.ores().length + " ore blocks written in their kind");
        }
        // files whose ore does not fit its kit are refused whole
        boolean lootr = ModList.get().isLoaded("lootr");
        CompoundTag root = rootOf(level, "2");
        int[] states = f.ores.states();
        refused(lootr, root, t -> t.getCompound("ores").putIntArray("state", new int[]{states[0], states[1]}), "one kind for the two-kind kit");
        refused(lootr, root, t -> t.getCompound("ores").putIntArray("state", new int[]{states[0], states[1], states[2]}), "three ore entries");
        refused(lootr, root, t -> {                      // two entries, as a one-kind kit would have
            t.getCompound("ores").putString("kit", "quarry");
            t.getCompound("ores").putIntArray("state", new int[]{states[0], states[1]});
        }, "a kit no copy rolls");
        check(DungeonFile.of(new ResourceLocation(BspDungeonsBossesLoot.MODID, "test_reliquary_ore_ok"), root.copy(), lootr).ores != null, "version 2 as written is refused");
        CompoundTag carversRoot = CarversDeepCopyGameTests.rootOf(level, "2m");
        int[] cs = carvers.ores.states();
        refused(lootr, carversRoot, t -> t.getCompound("ores").putIntArray("state", new int[]{cs[0], cs[1], cs[0], cs[1]}), "two kinds for the Magnatite kit");
        h.succeed();
    }

    private static void refused(boolean lootr, CompoundTag root, Consumer<CompoundTag> change, String what) {
        CompoundTag t = root.copy();
        change.accept(t);
        try {
            DungeonFile.of(new ResourceLocation(BspDungeonsBossesLoot.MODID, "test_reliquary_ore_bad"), t, lootr);
        } catch (IllegalArgumentException e) {
            return;
        }
        throw new GameTestAssertException("a file with " + what + " was read");
    }
}
