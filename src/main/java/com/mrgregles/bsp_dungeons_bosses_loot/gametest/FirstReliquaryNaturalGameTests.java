package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonFile;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonStructure;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.FormPick;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.NaturalGeneration;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.NaturalGenerationGameTests.World;

/**
 * The First Reliquary made with new land (DBL-8b3c; D567, D569, D61, D491 to D495): one structure set of its three versions
 * at weight 1, random spread 96 by 48 (rare), its own salt; the overworld's land as the Carvers' Deep's; the arena form in
 * no set, standing in no biome and never tried by the form pick; its config switch; {@code /locate} by its tag of the three
 * versions. In the Reliquary's batch ({@link FirstReliquaryCopyGameTests#BATCH}). The rules each form stands by (the
 * footprint's land and its corners' slope, D523, D524) are the Carvers' Deep's, tested in {@link NaturalGenerationGameTests}.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class FirstReliquaryNaturalGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final String MOD = BspDungeonsBossesLoot.MODID;
    private static final String BATCH = FirstReliquaryCopyGameTests.BATCH;
    static final String DUNGEON = "first_reliquary";
    static final int SALT = 2018775206;
    static final List<String> VERSIONS = List.of("1", "2", "3");
    static final ResourceKey<StructureSet> SET = ResourceKey.create(Registries.STRUCTURE_SET, new ResourceLocation(MOD, DUNGEON));
    static final TagKey<Structure> LOCATE = TagKey.create(Registries.STRUCTURE, new ResourceLocation(MOD, DUNGEON));
    static final TagKey<Biome> HAS = TagKey.create(Registries.BIOME, new ResourceLocation(MOD, "has_structure/" + DUNGEON));

    static ResourceLocation id(String form) {
        return new ResourceLocation(MOD, DUNGEON + "_" + form);
    }

    static DungeonStructure form(ServerLevel level, String form) {
        Structure s = NaturalGenerationGameTests.structures(level).get(id(form));
        check(s instanceof DungeonStructure, "no dungeon structure " + id(form) + ": " + s);
        return (DungeonStructure) s;
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void the_set_holds_the_three_versions_at_weight_one_spaced_96_by_48_with_its_own_salt_and_never_the_arena_form(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        RegistryAccess ra = level.registryAccess();
        StructureSet set = ra.registryOrThrow(Registries.STRUCTURE_SET).get(SET);
        check(set != null, "no structure set " + SET.location());
        check(set.placement() instanceof RandomSpreadStructurePlacement, "the set's placement is " + set.placement());
        RandomSpreadStructurePlacement p = (RandomSpreadStructurePlacement) set.placement();
        check(p.spacing() == 96 && p.separation() == 48 && p.spreadType() == RandomSpreadType.LINEAR, "the set spreads " + p.spacing() + " by " + p.separation() + " " + p.spreadType());
        check(NaturalGeneration.saltOf(ra, p).orElse(0) == SALT, "the set's salt is " + NaturalGeneration.saltOf(ra, p));
        check(NaturalGeneration.saltOf(ra, p).orElse(0) != NaturalGenerationGameTests.SALT, "the Reliquary's salt is the Carvers' Deep's");
        List<String> ids = set.structures().stream().map(e -> {
            check(e.weight() == 1, "a form's weight is " + e.weight());
            return e.structure().unwrapKey().orElseThrow().location().toString();
        }).toList();
        check(ids.equals(VERSIONS.stream().map(f -> id(f).toString()).toList()), "the set holds " + ids);
        for (String f : VERSIONS) {
            DungeonStructure s = form(level, f);
            check(s.dungeon().equals(new ResourceLocation(MOD, DUNGEON + "/" + f)), id(f) + " reads " + s.dungeon());
            check(s.spawnOverrides().isEmpty() && s.getModifiedStructureSettings().spawnOverrides().isEmpty(), id(f) + " overrides spawns");
            check(s.biomes() instanceof NaturalGeneration.Biomes n && n.base().unwrapKey().equals(Optional.of(HAS)), id(f) + "'s biomes are " + s.biomes());
            check(s.footprint() == DungeonStructure.Footprint.MIDDLE_HALF, id(f) + " reads its " + s.footprint() + " footprint, not its middle half (D591)");
        }
        for (String f : NaturalGenerationGameTests.FORMS) check(NaturalGenerationGameTests.form(level, f).footprint() == DungeonStructure.Footprint.WHOLE, "carvers_deep_" + f + " reads only part of its footprint");
        // D567: the arena form is placed only: in no set, in no biome, and the pick never tries it
        DungeonStructure arena = form(level, "arena");
        for (Map.Entry<ResourceKey<StructureSet>, StructureSet> e : ra.registryOrThrow(Registries.STRUCTURE_SET).entrySet()) {
            for (StructureSet.StructureSelectionEntry s : e.getValue().structures()) check(s.structure().value() != arena, "the set " + e.getKey().location() + " holds the arena form");
        }
        check(arena.footprint() == DungeonStructure.Footprint.WHOLE, "the arena form reads " + arena.footprint());
        check(arena.biomes().size() == 0 && !arena.biomes().contains(NaturalGenerationGameTests.biome(level, Biomes.PLAINS)), "the arena form stands in " + arena.biomes().size() + " biomes");
        check(FormPick.madeForms(ra, DUNGEON).keySet().equals(VERSIONS.stream().map(FirstReliquaryNaturalGameTests::id).collect(Collectors.toSet())),
                "the pick tries " + FormPick.madeForms(ra, DUNGEON).keySet());
        check(FormPick.forms(NaturalGenerationGameTests.structures(level), DUNGEON).size() == 4, "the dungeon has " + FormPick.forms(NaturalGenerationGameTests.structures(level), DUNGEON).size() + " forms, not four");
        check(FormPick.madeForms(ra, "carvers_deep").equals(FormPick.forms(NaturalGenerationGameTests.structures(level), "carvers_deep")), "the Carvers' Deep's pick leaves a form out");
        h.succeed();
    }

    /**
     * D591, as the rule words it, worked out apart from the structure's code: the middle on land; the middle half of the
     * turned footprint (a quarter of its width and depth in from each side) on land at the middle's height, at its corners
     * and every 16 blocks with its far edges; its corners' surface within 12 blocks of the middle's.
     */
    static NaturalGenerationGameTests.Ground half(World w, DungeonFile f, ChunkPos c) {
        int x = c.getMiddleBlockX(), z = c.getMiddleBlockZ();
        int y = w.generator().getBaseHeight(x, z, net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, w.heights(), w.random());
        int oy = net.minecraft.util.Mth.clamp(y - f.originY, w.heights().getMinBuildHeight(), w.heights().getMaxBuildHeight() - f.sizeY) + f.originY;
        if (!NaturalGenerationGameTests.land(w.biomeAt(x, oy, z))) return NaturalGenerationGameTests.Ground.MIDDLE_IN_WATER;
        int[][] k = NaturalGenerationGameTests.corners(f, x, z, net.minecraft.world.level.block.Rotation.values()[NaturalGenerationGameTests.turnAt(w, f, c)]);
        int ix = (k[3][0] - k[0][0] + 1) / 4, iz = (k[3][1] - k[0][1] + 1) / 4;
        int minX = k[0][0] + ix, maxX = k[3][0] - ix, minZ = k[0][1] + iz, maxZ = k[3][1] - iz;
        int[][] k4 = {{minX, minZ}, {maxX, minZ}, {minX, maxZ}, {maxX, maxZ}};
        for (int[] q : k4) if (!NaturalGenerationGameTests.land(w.biomeAt(q[0], oy, q[1]))) return NaturalGenerationGameTests.Ground.CORNER_IN_WATER;
        for (int px : NaturalGenerationGameTests.every16(minX, maxX)) for (int pz : NaturalGenerationGameTests.every16(minZ, maxZ))
            if (!NaturalGenerationGameTests.land(w.biomeAt(px, oy, pz))) return NaturalGenerationGameTests.Ground.WATER_INSIDE;
        for (int[] q : k4) {
            int h = w.generator().getBaseHeight(q[0], q[1], net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, w.heights(), w.random());
            if (Math.abs(h - y) > 12) return NaturalGenerationGameTests.Ground.STEEP;
        }
        return NaturalGenerationGameTests.Ground.LAND;
    }

    /**
     * D591: over 400 starts of the test's overworld, version 1 stands by its own rules exactly where its middle half stands
     * (on land, dry across, gentle at its corners), among them starts its whole footprint would refuse (water or a slope
     * in its outer quarter), and never where the middle half reaches water or a slope; placing by command stands at all.
     */
    @GameTest(template = EMPTY, timeoutTicks = 600, batch = BATCH)
    public void a_version_reads_only_the_middle_half_of_its_footprint_for_water_and_slope(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        World w = World.of(level);
        DungeonStructure s = form(level, "1");
        DungeonFile f = DungeonFile.get(s.dungeon());
        check(f != null, "no file for version 1");
        Map<String, Integer> seen = new java.util.TreeMap<>();
        for (int i = 0; i < 400; i++) {
            ChunkPos c = new ChunkPos((i % 20 - 10) * 13, (i / 20 - 10) * 13);
            NaturalGenerationGameTests.Ground half = half(w, f, c), whole = NaturalGenerationGameTests.ground(w, f, c);
            boolean stands = s.ownPoint(w.context(level, c, s.biomes()::contains)).isPresent();
            check(stands == (half == NaturalGenerationGameTests.Ground.LAND), "at " + c + " version 1 " + (stands ? "stands" : "does not stand") + ", its middle half is " + half + ", its whole footprint " + whole);
            check(s.findValidGenerationPoint(w.context(level, c, b -> true)).isPresent(), "placing by command was refused at " + c);
            seen.merge(half + " / " + whole, 1, Integer::sum);
        }
        int outerOnly = 0, halfRefused = 0;
        for (Map.Entry<String, Integer> e : seen.entrySet()) {
            if (e.getKey().startsWith("LAND / ") && !e.getKey().equals("LAND / LAND")) outerOnly += e.getValue();
            if (!e.getKey().startsWith("LAND / ") && !e.getKey().startsWith("MIDDLE_IN_WATER")) halfRefused += e.getValue();
        }
        check(outerOnly > 0 && halfRefused > 0 && seen.getOrDefault("LAND / LAND", 0) > 0, "too few starts of each kind to prove the rule: " + seen);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_version_stands_in_the_overworld_s_land_and_never_in_a_sea_a_river_a_beach_the_nether_or_the_end(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Registry<Biome> biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        Set<Holder<Biome>> has = biomes.getTag(HAS).map(t -> t.stream().collect(Collectors.toSet())).orElse(Set.of());
        Set<Holder<Biome>> overworld = biomes.getTag(BiomeTags.IS_OVERWORLD).map(t -> t.stream().collect(Collectors.toSet())).orElse(Set.of());
        check(!has.isEmpty() && has.equals(overworld), "the land tag holds " + has.size() + " biomes, the overworld " + overworld.size());
        for (String f : VERSIONS) {
            HolderSet<Biome> set = form(level, f).biomes();
            int n = 0;
            for (Holder<Biome> b : biomes.holders().toList()) {
                boolean want = NaturalGenerationGameTests.land(b);
                check(set.contains(b) == want, id(f) + (want ? " may not stand in " : " may stand in ") + b.unwrapKey().orElseThrow().location());
                if (want) n++;
            }
            check(n > 20 && set.size() == n, id(f) + " stands in " + set.size() + " biomes, " + n + " expected");
        }
        h.succeed();
    }

    /**
     * D493, D494: the switch is on by default; switched off, no version starts on land the test's overworld offers, a new
     * world leaves the set out and placing by command still may; switched on again, all comes back.
     */
    @GameTest(template = EMPTY, timeoutTicks = 400, batch = BATCH)
    public void the_reliquary_switched_off_starts_nowhere_and_leaves_a_world_s_sets_and_on_again_comes_back(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        World w = World.of(level);
        DungeonStructure s = form(level, "2");
        DungeonFile f = DungeonFile.get(s.dungeon());
        check(f != null, "no file for version 2");
        ChunkPos at = NaturalGenerationGameTests.grounds(w, f, 1).get(NaturalGenerationGameTests.Ground.LAND).stream().findFirst().orElse(null);
        check(at != null, "no land for version 2 in the test overworld");
        ForgeConfigSpec.BooleanValue sw = NaturalGeneration.switchOf(DUNGEON);
        check(sw != null && NaturalGeneration.SPEC.isLoaded(), "the Reliquary has no switch, or the config is not loaded");
        check(sw.get() && sw.getDefault(), "the Reliquary is switched off before the test (D494: on)");
        Holder<Biome> plains = NaturalGenerationGameTests.biome(level, Biomes.PLAINS);
        try {
            check(NaturalGenerationGameTests.setsOf(w).contains(SET) && s.ownPoint(w.context(level, at, s.biomes()::contains)).isPresent(), "switched on, no start on land at " + at);
            sw.set(false);
            check(!NaturalGeneration.on(DUNGEON) && NaturalGeneration.on("carvers_deep"), "the switches read wrong after the Reliquary's was turned off");
            check(!s.biomes().contains(plains) && s.biomes().size() == 0, "switched off, a version still stands in " + s.biomes().size() + " biomes");
            check(s.ownPoint(w.context(level, at, s.biomes()::contains)).isEmpty(), "switched off, a start was made at " + at);
            check(!NaturalGenerationGameTests.setsOf(w).contains(SET) && NaturalGenerationGameTests.setsOf(w).contains(NaturalGenerationGameTests.SET),
                    "switched off, a new world still lists the Reliquary's set, or lost the Carvers' Deep's");
            check(s.findValidGenerationPoint(w.context(level, at, b -> true)).isPresent(), "switched off, placing by command was refused");
        } finally {
            sw.set(true);
        }
        check(s.biomes().contains(plains) && s.ownPoint(w.context(level, at, s.biomes()::contains)).isPresent() && NaturalGenerationGameTests.setsOf(w).contains(SET),
                "switched on again, no start at " + at);
        h.succeed();
    }

    /**
     * D100, D527: the pick names a version a third each (the versions are three sizes of one design each), never the arena
     * form; at starts of the test's overworld where a copy stands, the one named is a version.
     */
    @GameTest(template = EMPTY, timeoutTicks = 600, batch = BATCH)
    public void the_pick_names_each_version_a_third_of_the_time_and_never_the_arena_form(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Map<ResourceLocation, ResourceLocation> made = FormPick.madeForms(level.registryAccess(), DUNGEON);
        Map<ResourceLocation, Integer> first = new HashMap<>();
        int n = 3000;
        for (int i = 0; i < n; i++) {
            List<ResourceLocation> order = FormPick.order(NaturalGenerationGameTests.SEED, new ChunkPos(i % 60 * 96, i / 60 * 96), made);
            check(order.size() == 3 && !order.contains(id("arena")), "the pick's order is " + order);
            first.merge(order.get(0), 1, Integer::sum);
        }
        for (String f : VERSIONS) {
            double share = first.getOrDefault(id(f), 0) / (double) n;
            check(Math.abs(share - 1 / 3.0) < 0.04, "version " + f + " comes first " + share + " of the time");
        }
        World w = World.of(level);
        FormPick.forget();
        Map<ResourceLocation, Integer> named = new HashMap<>();
        for (int i = 0; i < 160; i++) {
            ChunkPos c = new ChunkPos((i % 16 - 8) * 96, (i / 16 - 5) * 96);
            Structure.GenerationContext ctx = w.context(level, c, b -> true);
            FormPick.named(ctx, DUNGEON).ifPresent(id -> named.merge(id, 1, Integer::sum));
        }
        FormPick.forget();
        check(!named.isEmpty() && VERSIONS.stream().map(FirstReliquaryNaturalGameTests::id).collect(Collectors.toSet()).containsAll(named.keySet()), "the pick named " + named);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void locate_takes_the_reliquarys_tag_of_its_three_versions(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Registry<Structure> reg = NaturalGenerationGameTests.structures(level);
        Set<String> tagged = reg.getTag(LOCATE).map(t -> t.stream().map(x -> x.unwrapKey().orElseThrow().location().toString()).collect(Collectors.toSet())).orElse(Set.of());
        check(tagged.equals(VERSIONS.stream().map(f -> id(f).toString()).collect(Collectors.toSet())), "the locate tag holds " + tagged);
        boolean listed = level.getChunkSource().getGeneratorState().possibleStructureSets().stream().anyMatch(x -> x.is(SET));
        if (Boolean.getBoolean(NaturalGeneration.TEST_WORLDS_WITHOUT_DUNGEONS)) check(!listed, "the GameTest world lists the Reliquary's set");
        String want = listed ? "commands.locate.structure.success" : "commands.locate.structure.not_found";
        List<String> byTag = NaturalGenerationGameTests.run(level, BlockPos.ZERO, "locate structure #" + MOD + ":" + DUNGEON);
        List<String> byId = NaturalGenerationGameTests.run(level, BlockPos.ZERO, "locate structure " + id("1"));
        check(byTag.contains(want), "locate by the tag told " + byTag + ", not " + want);
        check(byId.contains(want), "locate by a version's id told " + byId + ", not " + want);
        h.succeed();
    }
}
