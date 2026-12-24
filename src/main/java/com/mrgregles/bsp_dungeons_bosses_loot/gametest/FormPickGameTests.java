package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonFile;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonStructure;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.FormPick;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.NaturalGenerationGameTests.SEED;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.NaturalGenerationGameTests.World;

/**
 * The mod's own pick of a Carvers' Deep form at a start with new land (DBL-4e; D527 to D529): the size rolled first and
 * kept, that size's designs before any other size, and only the named form standing whichever order the game asks the
 * forms in. Asked of the real overworld generator {@link NaturalGenerationGameTests} builds for itself; nothing in the
 * level is written or loaded. These tests stand in the default batch, as that class's do.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class FormPickGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final String DUNGEON = "carvers_deep";

    record Form(ResourceLocation id, String name, DungeonStructure structure, DungeonFile file) {
        char size() {
            return name.charAt(name.length() - 1);
        }
    }

    static Map<ResourceLocation, Form> forms(ServerLevel level) {
        Map<ResourceLocation, Form> out = new LinkedHashMap<>();
        for (String name : NaturalGenerationGameTests.FORMS) {
            DungeonStructure s = NaturalGenerationGameTests.form(level, name);
            DungeonFile f = DungeonFile.get(s.dungeon());
            check(f != null, "no file for " + name);
            ResourceLocation id = NaturalGenerationGameTests.structures(level).getKey(s);
            out.put(id, new Form(id, name, s, f));
        }
        return out;
    }

    static Map<ResourceLocation, ResourceLocation> files(Map<ResourceLocation, Form> forms) {
        Map<ResourceLocation, ResourceLocation> out = new HashMap<>();
        for (Form f : forms.values()) out.put(f.id, f.structure.dungeon());
        return out;
    }

    /** A start's context for {@code f} with new land, as the game makes it ({@code f}'s own biomes); {@code biomes} null for the real ones. */
    static Structure.GenerationContext natural(ServerLevel level, World w, ChunkPos c, Form f, net.minecraft.world.level.biome.BiomeSource biomes) {
        return new Structure.GenerationContext(w.access(), w.generator(), biomes == null ? w.biomes() : biomes, w.random(), level.getStructureManager(), SEED, c, w.heights(),
                f.structure.biomes()::contains);
    }

    static Structure.GenerationContext placed(ServerLevel level, World w, ChunkPos c) {
        Predicate<Holder<Biome>> any = b -> true;
        return new Structure.GenerationContext(w.access(), w.generator(), w.biomes(), w.random(), level.getStructureManager(), SEED, c, w.heights(), any);
    }

    /** The forms the game's own check finds a start for at {@code c}, asked in {@code order}. */
    static List<ResourceLocation> stood(ServerLevel level, World w, ChunkPos c, List<Form> order, net.minecraft.world.level.biome.BiomeSource biomes) {
        List<ResourceLocation> out = new ArrayList<>();
        for (Form f : order) if (f.structure.findValidGenerationPoint(natural(level, w, c, f, biomes)).isPresent()) out.add(f.id);
        return out;
    }

    // ---- the roll ----------------------------------------------------------------------------------------------------

    /**
     * D527, D529: the pick's order holds every form once, the rolled size's three first and each other size's three
     * together; over 30,000 chunks each size comes first a third of the time, each form first a ninth, and after a size
     * each of the other two comes next half the time. Another seed gives another order at most chunks.
     */
    @GameTest(template = EMPTY)
    public void the_pick_rolls_the_size_first_a_third_each_and_tries_that_size_s_designs_before_any_other(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Map<ResourceLocation, Form> forms = forms(level);
        Map<ResourceLocation, ResourceLocation> files = files(forms);
        check(FormPick.forms(NaturalGenerationGameTests.structures(level), DUNGEON).equals(files), "the pick's forms are " + FormPick.forms(NaturalGenerationGameTests.structures(level), DUNGEON));
        int n = 30000;
        Map<Character, Integer> firstSize = new HashMap<>();
        Map<ResourceLocation, Integer> firstForm = new HashMap<>();
        Map<String, Integer> next = new HashMap<>();
        int differ = 0;
        for (int i = 0; i < n; i++) {
            ChunkPos c = new ChunkPos((i % 173) * 7 - 600, (i / 173) * 7 - 600);
            List<ResourceLocation> order = FormPick.order(SEED, c, files);
            check(order.size() == 9 && new java.util.HashSet<>(order).equals(files.keySet()), "the order at " + c + " is " + order);
            char[] block = new char[3];
            for (int b = 0; b < 3; b++) {
                block[b] = forms.get(order.get(b * 3)).size();
                for (int k = 1; k < 3; k++)
                    check(forms.get(order.get(b * 3 + k)).size() == block[b], "the order at " + c + " mixes sizes in its block " + b + ": " + order);
            }
            check(block[0] != block[1] && block[1] != block[2] && block[0] != block[2], "the order at " + c + " repeats a size: " + order);
            firstSize.merge(block[0], 1, Integer::sum);
            firstForm.merge(order.get(0), 1, Integer::sum);
            next.merge("" + block[0] + block[1], 1, Integer::sum);
            if (!FormPick.order(SEED + 1, c, files).equals(order)) differ++;
        }
        BspDungeonsBossesLoot.LOGGER.info("DBL-4e: over {} chunks, first size {}, first form {}, next size {}, another seed's order differs at {}", n, firstSize, firstForm, next, differ);
        for (char s : FormPick.SIZES) {
            double share = firstSize.getOrDefault(s, 0) / (double) n;
            check(share > 0.31 && share < 0.357, "size " + s + " comes first at " + share + " of chunks");
            for (char t : FormPick.SIZES) {
                if (t == s) continue;
                double half = next.getOrDefault("" + s + t, 0) / (double) firstSize.get(s);
                check(half > 0.47 && half < 0.53, "after " + s + ", " + t + " comes next at " + half);
            }
        }
        for (Form f : forms.values()) {
            double share = firstForm.getOrDefault(f.id, 0) / (double) n;
            check(share > 0.1 && share < 0.122, f.name + " comes first at " + share + " of chunks");
        }
        check(differ > n * 0.8, "another seed gives the same order at " + (n - differ) + " of " + n + " chunks");
        h.succeed();
    }

    // ---- the pick at real starts -------------------------------------------------------------------------------------

    /**
     * D528, D529 over the test overworld's chunks: of the forms that stand there by their own rules, only the first in the
     * pick's order stands, whichever order the forms are asked in and after the kept picks are forgotten, and none stands
     * where none can. Seen among them: a rolled size whose first design is refused while another of that size stands (it
     * wins over every other size that stands), and a rolled size with no design standing (another size's form stands).
     * {@code /place} still places every form that stands by its own rules.
     */
    @GameTest(template = EMPTY, timeoutTicks = 600)
    public void only_the_form_the_pick_names_stands_whichever_order_the_game_asks_the_forms_in(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        World w = World.of(level);
        Map<ResourceLocation, Form> forms = forms(level);
        Map<ResourceLocation, ResourceLocation> files = files(forms);
        List<Form> forward = new ArrayList<>(forms.values()), backward = new ArrayList<>(forward);
        java.util.Collections.reverse(backward);
        int tried = 0, some = 0, several = 0, sameSize = 0, otherSize = 0;
        FormPick.forget();
        for (int i = 0; i < 6000 && (some < 60 || several < 30 || sameSize < 3 || otherSize < 3); i++) {
            ChunkPos c = new ChunkPos((i % 101 - 50) * 11, (i / 101 - 30) * 11);
            tried++;
            List<ResourceLocation> own = new ArrayList<>();
            for (Form f : forward) if (f.structure.ownPoint(natural(level, w, c, f, null)).isPresent()) own.add(f.id);
            List<ResourceLocation> order = FormPick.order(SEED, c, files);
            ResourceLocation expected = order.stream().filter(own::contains).findFirst().orElse(null);
            List<ResourceLocation> ahead = stood(level, w, c, forward, null);
            FormPick.forget();
            List<ResourceLocation> behind = stood(level, w, c, backward, null);
            List<ResourceLocation> again = stood(level, w, c, forward, null);
            check(ahead.equals(behind) && ahead.equals(again), "at " + c + " the forms asked in another order stand differently: " + ahead + " " + behind + " " + again);
            check(expected == null ? ahead.isEmpty() : ahead.equals(List.of(expected)), "at " + c + " " + ahead + " stood; by its own rules " + own + ", the pick's order " + order);
            for (ResourceLocation id : own)
                check(forms.get(id).structure.findValidGenerationPoint(placed(level, w, c)).isPresent(), forms.get(id).name + " at " + c + ": placing by command was refused");
            if (expected == null) continue;
            some++;
            if (own.size() > 1) several++;
            char rolled = forms.get(order.get(0)).size();
            boolean rolledStands = own.stream().anyMatch(id -> forms.get(id).size() == rolled);
            boolean otherStands = own.stream().anyMatch(id -> forms.get(id).size() != rolled);
            if (!own.contains(order.get(0)) && rolledStands && otherStands) {
                sameSize++;
                check(forms.get(expected).size() == rolled, "at " + c + " the rolled size " + rolled + " stands but " + forms.get(expected).name + " stood");
            }
            if (!rolledStands) {
                otherSize++;
                check(forms.get(expected).size() != rolled, "at " + c + " no form of size " + rolled + " stands but " + forms.get(expected).name + " stood");
            }
        }
        BspDungeonsBossesLoot.LOGGER.info("DBL-4e: {} chunks tried: a start at {}, several forms could stand at {}, the rolled size's first design refused for another of its size at {}, no form of the rolled size at {}",
                tried, some, several, sameSize, otherSize);
        check(some >= 60 && several >= 30 && sameSize >= 3 && otherSize >= 3, "the test overworld shows too few starts of each kind in " + tried + " chunks: " + some + " " + several + " " + sameSize + " " + otherSize);
        h.succeed();
    }

    /**
     * D528: a pick is kept per biome source as well as per generator, seed and chunk. At a chunk where the pick names one
     * form and another also stands, a test biome source that puts water at the named form's low corner only (outside the
     * other's footprint) refuses it there, and the next form the pick's order holds that still stands is the one that stands.
     */
    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void a_pick_kept_for_one_biome_source_is_not_used_for_another(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        World w = World.of(level);
        Map<ResourceLocation, Form> forms = forms(level);
        Map<ResourceLocation, ResourceLocation> files = files(forms);
        List<Form> all = new ArrayList<>(forms.values());
        Holder<Biome> plains = NaturalGenerationGameTests.biome(level, Biomes.PLAINS), river = NaturalGenerationGameTests.biome(level, Biomes.RIVER);
        FormPick.forget();
        int found = 0;
        for (int i = 0; i < 6000 && found < 2; i++) {
            ChunkPos c = new ChunkPos((i % 101 - 50) * 13, (i / 101 - 30) * 13);
            List<ResourceLocation> real = stood(level, w, c, all, null);
            if (real.isEmpty()) continue;
            Form named = forms.get(real.get(0));
            int[] lowQ = lowCornerQuart(w, named, c);
            // another form standing whose footprint keeps clear of that corner's quart (its reads never reach it)
            Optional<Form> other = all.stream().filter(f -> f != named && f.structure.ownPoint(natural(level, w, c, f, null)).isPresent() && clear(w, f, c, lowQ)).findFirst();
            if (other.isEmpty()) continue;
            var painted = new NaturalGenerationGameTests.Painted(plains, river, (qx, qy, qz) -> qx == lowQ[0] && qz == lowQ[1]);
            check(named.structure.ownPoint(natural(level, w, c, named, painted)).isEmpty(), named.name + " at " + c + " stands with water at its low corner");
            List<ResourceLocation> order = FormPick.order(SEED, c, files);
            ResourceLocation expected = order.stream().filter(id -> forms.get(id).structure.ownPoint(natural(level, w, c, forms.get(id), painted)).isPresent()).findFirst().orElse(null);
            check(expected != null && !expected.equals(named.id), "at " + c + " with water at " + named.name + "'s low corner the pick's next form is " + expected);
            List<ResourceLocation> wet = stood(level, w, c, all, painted);
            check(wet.equals(List.of(expected)), "at " + c + " with water at " + named.name + "'s low corner " + wet + " stood, not " + expected + " (" + other.get().name + " also stands)");
            check(stood(level, w, c, all, null).equals(real), "at " + c + " with the real biomes again " + stood(level, w, c, all, null) + " stood, not " + real);
            found++;
        }
        check(found == 2, "the test overworld shows only " + found + " chunks where a second form stands clear of the named one's corner");
        h.succeed();
    }

    /** The quart (x, z) of the low corner of {@code f}'s footprint at {@code c}, as the start there turns it. */
    static int[] lowCornerQuart(World w, Form f, ChunkPos c) {
        int[][] k = NaturalGenerationGameTests.corners(f.file, c.getMiddleBlockX(), c.getMiddleBlockZ(), Rotation.values()[NaturalGenerationGameTests.turnAt(w, f.file, c)]);
        return new int[]{QuartPos.fromBlock(k[0][0]), QuartPos.fromBlock(k[0][1])};
    }

    /** Whether {@code f}'s footprint at {@code c} keeps a quart clear of the quart column {@code q} (and so never reads it). */
    static boolean clear(World w, Form f, ChunkPos c, int[] q) {
        int[][] k = NaturalGenerationGameTests.corners(f.file, c.getMiddleBlockX(), c.getMiddleBlockZ(), Rotation.values()[NaturalGenerationGameTests.turnAt(w, f.file, c)]);
        int minQX = QuartPos.fromBlock(k[0][0]), maxQX = QuartPos.fromBlock(k[3][0]), minQZ = QuartPos.fromBlock(k[0][1]), maxQZ = QuartPos.fromBlock(k[3][1]);
        return q[0] < minQX - 1 || q[0] > maxQX + 1 || q[1] < minQZ - 1 || q[1] > maxQZ + 1;
    }
}
