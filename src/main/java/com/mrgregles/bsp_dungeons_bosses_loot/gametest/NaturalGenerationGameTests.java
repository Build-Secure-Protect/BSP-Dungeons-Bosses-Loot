package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonFile;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonStructure;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.NaturalGeneration;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRolls;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * The Carvers' Deep made with new land (DBL-4a; D489 to D498): its structure set (one set of the nine forms at weight 1,
 * random spread 64 by 32, its own salt), the land its copies stand in (the overworld without seas, rivers and beaches, at
 * the middle and at the footprint's four corners), the switch per dungeon, the {@code /locate} tag, no spawn list (D20).
 *
 * <p>The GameTest server makes its world without the dungeons' sets ({@code build.gradle}, {@link
 * NaturalGeneration#TEST_WORLDS_WITHOUT_DUNGEONS}), so no copy is made in the test land; where copies stand is asked of a
 * real overworld generator of the test's own (the game's overworld noise and biomes, seed {@link #SEED}), built from the
 * server's registries and never part of the level: nothing in the level is written or loaded. These tests stand in the
 * default batch, so no new batch name moves the far-land tests.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class NaturalGenerationGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final String MOD = BspDungeonsBossesLoot.MODID;
    static final long SEED = 20261223L;
    /**
     * The set's start chunks in the test world's regions {@code (-880 + k, 880)}, about 900,000 blocks from every other
     * test's land, where {@code s} stands with the switch on (its own rules, and the pick names it): a fresh test world has a
     * seed of its own, so its land there differs from run to run. Read from the noise only; nothing is loaded.
     */
    static List<ChunkPos> farLandStarts(ServerLevel level, DungeonStructure s, int want) {
        StructureSet set = level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).getOrThrow(SET);
        RandomSpreadStructurePlacement p = (RandomSpreadStructurePlacement) set.placement();
        net.minecraft.world.level.chunk.ChunkGenerator gen = level.getChunkSource().getGenerator();
        List<ChunkPos> out = new ArrayList<>();
        // only where the pick names s (D528): about one start in nine of those on land
        for (int k = 0; k < 800 && out.size() < want; k++) {
            ChunkPos c = p.getPotentialStructureChunk(level.getChunkSource().getGeneratorState().getLevelSeed(), (-880 + k) * p.spacing(), 880 * p.spacing());
            Structure.GenerationContext ctx = new Structure.GenerationContext(level.registryAccess(), gen, gen.getBiomeSource(), level.getChunkSource().randomState(),
                    level.getStructureManager(), level.getSeed(), c, level, s.biomes()::contains);
            if (s.findValidGenerationPoint(ctx).isPresent()) out.add(c);
        }
        check(out.size() == want, "only " + out.size() + " far start chunks of the test world stand on land");
        return out;
    }
    static final int SALT = 1846203917;
    static final List<String> FORMS = List.of("1s", "1m", "1l", "2s", "2m", "2l", "3s", "3m", "3l");
    static final ResourceKey<StructureSet> SET = ResourceKey.create(Registries.STRUCTURE_SET, new ResourceLocation(MOD, "carvers_deep"));
    static final TagKey<Structure> LOCATE = TagKey.create(Registries.STRUCTURE, new ResourceLocation(MOD, "carvers_deep"));
    static final TagKey<Biome> HAS = TagKey.create(Registries.BIOME, new ResourceLocation(MOD, "has_structure/carvers_deep"));
    static final List<TagKey<Biome>> WATER = List.of(BiomeTags.IS_OCEAN, BiomeTags.IS_DEEP_OCEAN, BiomeTags.IS_RIVER, BiomeTags.IS_BEACH);

    /** A real overworld generator of the test's own: the game's overworld noise and biome preset. */
    record World(RegistryAccess access, BiomeSource biomes, NoiseBasedChunkGenerator generator, RandomState random, LevelHeightAccessor heights) {
        static World of(ServerLevel level) {
            RegistryAccess ra = level.registryAccess();
            BiomeSource src = MultiNoiseBiomeSource.createFromPreset(ra.registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
                    .getHolderOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD));
            Holder<NoiseGeneratorSettings> noise = ra.registryOrThrow(Registries.NOISE_SETTINGS).getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD);
            RandomState rs = RandomState.create(noise.value(), ra.lookupOrThrow(Registries.NOISE), SEED);
            return new World(ra, src, new NoiseBasedChunkGenerator(src, noise), rs, LevelHeightAccessor.create(-64, 384));
        }

        Structure.GenerationContext context(ServerLevel level, ChunkPos chunk, Predicate<Holder<Biome>> valid) {
            return new Structure.GenerationContext(access, generator, biomes, random, level.getStructureManager(), SEED, chunk, heights, valid);
        }

        Holder<Biome> biomeAt(int x, int y, int z) {
            return biomes.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z), random.sampler());
        }
    }

    static Registry<Structure> structures(ServerLevel level) {
        return level.registryAccess().registryOrThrow(Registries.STRUCTURE);
    }

    static DungeonStructure form(ServerLevel level, String form) {
        Structure s = structures(level).get(new ResourceLocation(MOD, "carvers_deep_" + form));
        check(s instanceof DungeonStructure, "no dungeon structure carvers_deep_" + form + ": " + s);
        return (DungeonStructure) s;
    }

    static Holder<Biome> biome(ServerLevel level, ResourceKey<Biome> key) {
        return level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(key);
    }

    /** Whether a biome is the overworld's land as D492 words it, read from the game's own tags. */
    static boolean land(Holder<Biome> b) {
        if (!b.is(BiomeTags.IS_OVERWORLD)) return false;
        for (TagKey<Biome> t : WATER) if (b.is(t)) return false;
        // D500: a rocky seashore the game's beach tag leaves out
        return !b.is(Biomes.STONY_SHORE);
    }

    @GameTest(template = EMPTY)
    public void the_set_holds_the_nine_forms_at_weight_one_spaced_64_by_32_with_its_own_salt_and_no_spawn_list(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        RegistryAccess ra = level.registryAccess();
        StructureSet set = ra.registryOrThrow(Registries.STRUCTURE_SET).get(SET);
        check(set != null, "no structure set " + SET.location());
        check(set.placement() instanceof RandomSpreadStructurePlacement, "the set's placement is " + set.placement());
        RandomSpreadStructurePlacement p = (RandomSpreadStructurePlacement) set.placement();
        check(p.spacing() == 64 && p.separation() == 32 && p.spreadType() == RandomSpreadType.LINEAR, "the set spreads " + p.spacing() + " by " + p.separation() + " " + p.spreadType());
        check(NaturalGeneration.saltOf(ra, p).orElse(0) == SALT, "the set's salt is " + NaturalGeneration.saltOf(ra, p));
        List<String> ids = new ArrayList<>();
        for (StructureSet.StructureSelectionEntry e : set.structures()) {
            check(e.weight() == 1, "a form weighs " + e.weight());
            ids.add(e.structure().unwrapKey().map(k -> k.location().toString()).orElse("?"));
            check(e.structure().value() instanceof DungeonStructure, "the set holds " + e.structure().value());
        }
        check(ids.equals(FORMS.stream().map(f -> MOD + ":carvers_deep_" + f).toList()), "the set holds " + ids);
        for (String f : FORMS) {
            DungeonStructure s = form(level, f);
            check(s.dungeon().toString().equals(MOD + ":carvers_deep/" + f), "carvers_deep_" + f + " reads " + s.dungeon());
            // D20: no spawn list, in the JSON or after Forge's structure modifiers
            check(s.spawnOverrides().isEmpty() && s.getModifiedStructureSettings().spawnOverrides().isEmpty(), "carvers_deep_" + f + " overrides spawns");
            check(s.biomes() instanceof NaturalGeneration.Biomes n && n.base().unwrapKey().equals(Optional.of(HAS)), "carvers_deep_" + f + "'s biomes are " + s.biomes());
        }
        // every set of ours belongs to a dungeon with a switch, and every switch to a set (tools/gen_structure_sets.py and the config agree)
        Set<String> withSets = new HashSet<>();
        for (Map.Entry<ResourceKey<StructureSet>, StructureSet> e : ra.registryOrThrow(Registries.STRUCTURE_SET).entrySet()) {
            if (!e.getKey().location().getNamespace().equals(MOD)) continue;
            withSets.add(e.getKey().location().getPath());
            for (StructureSet.StructureSelectionEntry s : e.getValue().structures()) {
                check(s.structure().value() instanceof DungeonStructure d && NaturalGeneration.dungeonOf(d.dungeon()).equals(e.getKey().location().getPath()),
                        "the set " + e.getKey().location() + " holds a form of another dungeon");
            }
            check(NaturalGeneration.switchOf(e.getKey().location().getPath()) != null, "the set " + e.getKey().location() + " has no switch in the config");
        }
        check(withSets.equals(NaturalGeneration.DUNGEONS.keySet()), "sets " + withSets + ", switches " + NaturalGeneration.DUNGEONS.keySet());
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_form_stands_in_the_overworld_s_land_and_never_in_a_sea_a_river_a_beach_the_nether_or_the_end(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Registry<Biome> biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        // the JSON's tag is the whole overworld
        Set<Holder<Biome>> has = biomes.getTag(HAS).map(t -> t.stream().collect(Collectors.toSet())).orElse(Set.of());
        Set<Holder<Biome>> overworld = biomes.getTag(BiomeTags.IS_OVERWORLD).map(t -> t.stream().collect(Collectors.toSet())).orElse(Set.of());
        check(!has.isEmpty() && has.equals(overworld), "the land tag holds " + has.size() + " biomes, the overworld " + overworld.size());
        for (String f : FORMS) {
            HolderSet<Biome> set = form(level, f).biomes();
            Set<Holder<Biome>> listed = set.stream().collect(Collectors.toSet());
            int n = 0;
            for (Holder<Biome> b : biomes.holders().toList()) {
                boolean want = land(b);
                check(set.contains(b) == want, "carvers_deep_" + f + (want ? " may not stand in " : " may stand in ") + b.unwrapKey().orElseThrow().location());
                check(listed.contains(b) == want, "carvers_deep_" + f + "'s list of biomes is wrong at " + b.unwrapKey().orElseThrow().location());
                if (want) n++;
            }
            check(n > 20 && set.size() == n, "carvers_deep_" + f + " stands in " + set.size() + " biomes, " + n + " expected");
        }
        HolderSet<Biome> set = form(level, "1s").biomes();
        for (ResourceKey<Biome> k : List.of(Biomes.PLAINS, Biomes.DESERT, Biomes.FOREST, Biomes.JAGGED_PEAKS, Biomes.SWAMP, Biomes.DEEP_DARK))
            check(set.contains(biome(level, k)), "a copy may not stand in " + k.location());
        for (ResourceKey<Biome> k : List.of(Biomes.OCEAN, Biomes.DEEP_OCEAN, Biomes.WARM_OCEAN, Biomes.FROZEN_OCEAN, Biomes.RIVER, Biomes.FROZEN_RIVER,
                Biomes.BEACH, Biomes.SNOWY_BEACH, Biomes.STONY_SHORE, Biomes.NETHER_WASTES, Biomes.THE_END, Biomes.END_HIGHLANDS, Biomes.THE_VOID))
            check(!set.contains(biome(level, k)), "a copy may stand in " + k.location());
        h.succeed();
    }

    /**
     * Where the test's overworld lets a form's copy stand, as D492, D523 and D524 word them, worked out apart from the
     * structure: the middle, then the corners, then the rest of the footprint every 16 blocks, then the corners' surface.
     */
    enum Ground { LAND, MIDDLE_IN_WATER, CORNER_IN_WATER, WATER_INSIDE, STEEP }

    /** Every 16 blocks from {@code min}, and {@code max} itself (D524), read apart from the structure's own code. */
    static List<Integer> every16(int min, int max) {
        List<Integer> out = new ArrayList<>();
        for (int v = min; v < max; v += 16) out.add(v);
        out.add(max);
        return out;
    }

    /** The most a corner's surface lies above or below the middle's, for the footprint of the start at {@code c}. */
    static int slope(World w, DungeonFile f, ChunkPos c) {
        int x = c.getMiddleBlockX(), z = c.getMiddleBlockZ();
        int y = w.generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, w.heights, w.random);
        int most = 0;
        for (int[] k : corners(f, x, z, Rotation.values()[turnAt(w, f, c)]))
            most = Math.max(most, Math.abs(w.generator.getBaseHeight(k[0], k[1], Heightmap.Types.WORLD_SURFACE_WG, w.heights, w.random) - y));
        return most;
    }

    static Ground ground(World w, DungeonFile f, ChunkPos c) {
        return ground(w, f, c, Rotation.values()[turnAt(w, f, c)]);
    }

    /**
     * The turn the start at {@code c} rolls (D496): its seed is the first draw of the start's own random, as the structure
     * draws it, and the turn that seed's last roll.
     */
    static int turnAt(World w, DungeonFile f, ChunkPos c) {
        long seed = new Structure.GenerationContext(w.access, w.generator, w.biomes, w.random, null, SEED, c, w.heights, b -> true).random().nextLong();
        return CopyRolls.roll(f, seed).turn();
    }

    /** As {@link #ground(World, DungeonFile, ChunkPos)} for the footprint turned {@code turn} about the page's origin (the game's own position turn). */
    static Ground ground(World w, DungeonFile f, ChunkPos c, Rotation turn) {
        int x = c.getMiddleBlockX(), z = c.getMiddleBlockZ();
        int y = w.generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, w.heights, w.random);
        int cornerY = Mth.clamp(y - f.originY, w.heights.getMinBuildHeight(), w.heights.getMaxBuildHeight() - f.sizeY);
        int oy = cornerY + f.originY;
        if (!land(w.biomeAt(x, oy, z))) return Ground.MIDDLE_IN_WATER;
        int[][] k4 = corners(f, x, z, turn);
        for (int[] k : k4) if (!land(w.biomeAt(k[0], oy, k[1]))) return Ground.CORNER_IN_WATER;
        for (int px : every16(k4[0][0], k4[3][0])) for (int pz : every16(k4[0][1], k4[3][1])) if (!land(w.biomeAt(px, oy, pz))) return Ground.WATER_INSIDE;
        for (int[] k : k4) if (Math.abs(w.generator.getBaseHeight(k[0], k[1], Heightmap.Types.WORLD_SURFACE_WG, w.heights, w.random) - y) > 12) return Ground.STEEP;
        return Ground.LAND;
    }

    /** The footprint's four corners for a page origin at ({@code x}, {@code z}), the page turned {@code turn} about its origin. */
    static int[][] corners(DungeonFile f, int x, int z, Rotation turn) {
        BlockPos a = new BlockPos(-f.originX, 0, -f.originZ).rotate(turn), b = new BlockPos(f.sizeX - 1 - f.originX, 0, f.sizeZ - 1 - f.originZ).rotate(turn);
        int minX = x + Math.min(a.getX(), b.getX()), maxX = x + Math.max(a.getX(), b.getX()), minZ = z + Math.min(a.getZ(), b.getZ()), maxZ = z + Math.max(a.getZ(), b.getZ());
        return new int[][]{{minX, minZ}, {maxX, minZ}, {minX, maxZ}, {maxX, maxZ}};
    }

    /**
     * Whether {@code c} has a corner in water at the surface's height whose biome at the world's floor is land (a cave biome
     * under a river or the sea): the rule must read the corners at the surface, not deep down.
     */
    static boolean waterCornerOverCaves(World w, DungeonFile f, ChunkPos c) {
        if (ground(w, f, c) != Ground.CORNER_IN_WATER) return false;
        int x = c.getMiddleBlockX(), z = c.getMiddleBlockZ();
        int y = w.generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, w.heights, w.random);
        int oy = Mth.clamp(y - f.originY, w.heights.getMinBuildHeight(), w.heights.getMaxBuildHeight() - f.sizeY) + f.originY;
        for (int[] k : corners(f, x, z, Rotation.values()[turnAt(w, f, c)]))
            if (!land(w.biomeAt(k[0], oy, k[1])) && !land(w.biomeAt(k[0], w.heights.getMinBuildHeight(), k[1]))) return false;
        return true;
    }

    /** Chunks of the test's overworld of each kind for {@code form}, a few of each, searched from the origin outward. */
    static Map<Ground, List<ChunkPos>> grounds(World w, DungeonFile f, int each) {
        Map<Ground, List<ChunkPos>> out = new java.util.EnumMap<>(Ground.class);
        for (Ground g : Ground.values()) out.put(g, new ArrayList<>());
        for (int i = 0; i < 4000; i++) {
            ChunkPos c = new ChunkPos((i % 63 - 31) * 9, (i / 63 - 31) * 9);
            List<ChunkPos> l = out.get(ground(w, f, c));
            if (l.size() < each) l.add(c);
            if (out.values().stream().allMatch(x -> x.size() >= each)) break;
        }
        return out;
    }

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void in_a_real_overworld_a_copy_starts_on_land_and_never_with_its_middle_or_a_corner_in_water_while_place_and_arenas_still_may(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        World w = World.of(level);
        for (String name : List.of("1l", "3s")) {
            DungeonStructure s = form(level, name);
            DungeonFile f = DungeonFile.get(s.dungeon());
            check(f != null, "no file for " + name);
            Map<Ground, List<ChunkPos>> g = grounds(w, f, 3);
            BspDungeonsBossesLoot.LOGGER.info("DBL-4a, DBL-4d: {} in the test overworld: {}", name, g);
            for (Ground kind : Ground.values()) check(g.get(kind).size() == 3, name + ": the test overworld shows too few chunks with " + kind + ": " + g.get(kind));
            for (Ground kind : Ground.values()) {
                for (ChunkPos c : g.get(kind)) {
                    // natural making and /locate: the structure's own biomes, as the game passes them
                    Optional<Structure.GenerationStub> natural = s.ownPoint(w.context(level, c, s.biomes()::contains));
                    check(natural.isPresent() == (kind == Ground.LAND), name + " at " + c + " (" + kind + "): a start " + (natural.isPresent() ? "was" : "was not") + " made");
                    natural.ifPresent(st -> check(st.position().getX() == c.getMiddleBlockX() && st.position().getZ() == c.getMiddleBlockZ(),
                            name + "'s start stands at " + st.position() + ", not the chunk's middle"));
                    // /place structure and BSP-Region Guard: every biome accepted, so neither the land, the footprint nor the slope stops them
                    check(s.findValidGenerationPoint(w.context(level, c, b -> true)).isPresent(), name + " at " + c + " (" + kind + "): placing by command was refused");
                }
            }
            // a corner in a river or the sea over cave biomes: refused too (the corners are read at the surface's height)
            ChunkPos over = null;
            for (int i = 0; i < 6000 && over == null; i++) {
                ChunkPos c = new ChunkPos((i % 77 - 38) * 7, (i / 77 - 38) * 7);
                if (waterCornerOverCaves(w, f, c)) over = c;
            }
            BspDungeonsBossesLoot.LOGGER.info("DBL-4a: {} with a water corner over cave biomes at {}", name, over);
            check(over != null, name + ": the test overworld shows no water corner over cave biomes");
            check(s.ownPoint(w.context(level, over, s.biomes()::contains)).isEmpty(), name + " at " + over + " (a water corner over caves): a start was made");
        }
        h.succeed();
    }

    /** A biome source of the test's own: {@code land} everywhere but where {@code wet} says, which is {@code water} (quart positions). */
    static final class Painted extends BiomeSource {
        interface Wet {
            boolean at(int qx, int qy, int qz);
        }

        final Holder<Biome> land, water;
        final Wet wet;

        Painted(Holder<Biome> land, Holder<Biome> water, Wet wet) {
            this.land = land;
            this.water = water;
            this.wet = wet;
        }

        @Override
        protected com.mojang.serialization.Codec<? extends BiomeSource> codec() {
            throw new UnsupportedOperationException("a test's own biome source is never saved");
        }

        @Override
        protected java.util.stream.Stream<Holder<Biome>> collectPossibleBiomes() {
            return java.util.stream.Stream.of(land, water);
        }

        @Override
        public Holder<Biome> getNoiseBiome(int qx, int qy, int qz, net.minecraft.world.level.biome.Climate.Sampler sampler) {
            return wet.at(qx, qy, qz) ? water : land;
        }
    }

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void the_land_rule_reads_the_whole_footprint_at_the_middle_s_height_every_16_blocks_and_its_far_edges(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        World w = World.of(level);
        Holder<Biome> plains = biome(level, Biomes.PLAINS), river = biome(level, Biomes.RIVER);
        for (String name : List.of("1l", "2s")) {
            DungeonStructure s = form(level, name);
            DungeonFile f = DungeonFile.get(s.dungeon());
            check(f != null, "no file for " + name);
            // real ground where the copy stands (level enough), its biomes painted by the test
            ChunkPos c = grounds(w, f, 1).get(Ground.LAND).get(0);
            int x = c.getMiddleBlockX(), z = c.getMiddleBlockZ();
            int y = w.generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, w.heights, w.random);
            int oy = Mth.clamp(y - f.originY, w.heights.getMinBuildHeight(), w.heights.getMaxBuildHeight() - f.sizeY) + f.originY;
            int[][] k4 = corners(f, x, z, Rotation.values()[turnAt(w, f, c)]);
            int minX = k4[0][0], minZ = k4[0][1], maxX = k4[3][0], maxZ = k4[3][1];
            int qMid = QuartPos.fromBlock(oy);
            // the last 16-block point short of each far edge, and the quart past it that only the edge itself reaches
            int lastX = minX + (maxX - minX) / 16 * 16, lastZ = minZ + (maxZ - minZ) / 16 * 16;
            check(maxX - lastX >= 4 || maxZ - lastZ >= 4, name + "'s footprint " + (maxX - minX + 1) + " by " + (maxZ - minZ + 1) + " has both far edges on a 16-block point");
            boolean alongX = maxX - lastX >= 4;
            int qLast = QuartPos.fromBlock(alongX ? lastX : lastZ);
            java.util.Map<String, Painted.Wet> refused = new java.util.LinkedHashMap<>(), stands = new java.util.LinkedHashMap<>();
            stands.put("no river", (qx, qy, qz) -> false);
            // D524: read at the copy's middle height, not above or below it
            stands.put("a river at every height but the middle's", (qx, qy, qz) -> qy != qMid);
            refused.put("a river past the last 16-block point, at the far edge only", (qx, qy, qz) -> qy == qMid && (alongX ? qx > qLast : qz > qLast));
            refused.put("a river at the second 16-block point inside", (qx, qy, qz) -> qy == qMid && qx == QuartPos.fromBlock(minX + 16) && qz == QuartPos.fromBlock(minZ + 16));
            refused.put("a river at the low corner", (qx, qy, qz) -> qy == qMid && qx == QuartPos.fromBlock(minX) && qz == QuartPos.fromBlock(minZ));
            for (var e : stands.entrySet()) {
                var ctx = new Structure.GenerationContext(w.access, w.generator, new Painted(plains, river, e.getValue()), w.random, level.getStructureManager(), SEED, c, w.heights, s.biomes()::contains);
                check(s.ownPoint(ctx).isPresent(), name + " at " + c + " with " + e.getKey() + ": no start");
            }
            for (var e : refused.entrySet()) {
                var ctx = new Structure.GenerationContext(w.access, w.generator, new Painted(plains, river, e.getValue()), w.random, level.getStructureManager(), SEED, c, w.heights, s.biomes()::contains);
                check(s.ownPoint(ctx).isEmpty(), name + " at " + c + " with " + e.getKey() + ": a start was made");
                var place = new Structure.GenerationContext(w.access, w.generator, new Painted(plains, river, e.getValue()), w.random, level.getStructureManager(), SEED, c, w.heights, b -> true);
                check(s.findValidGenerationPoint(place).isPresent(), name + " at " + c + " with " + e.getKey() + ": placing by command was refused");
            }
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void a_start_whose_corners_lie_12_blocks_off_the_middle_s_surface_stands_and_13_off_does_not_while_place_still_may(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        World w = World.of(level);
        for (String name : List.of("2m", "3l")) {
            DungeonStructure s = form(level, name);
            DungeonFile f = DungeonFile.get(s.dungeon());
            check(f != null, "no file for " + name);
            // D523's bar, found in the test's own overworld: a start that every other rule lets stand, its corners 12 and 13 off
            ChunkPos at12 = null, at13 = null;
            for (int i = 0; i < 20000 && (at12 == null || at13 == null); i++) {
                ChunkPos c = new ChunkPos((i % 141 - 70) * 5, (i / 141 - 70) * 5);
                Ground g = ground(w, f, c);
                if (g != Ground.LAND && g != Ground.STEEP) continue;
                int most = slope(w, f, c);
                if (most == 12 && at12 == null) at12 = c;
                if (most == 13 && at13 == null) at13 = c;
            }
            BspDungeonsBossesLoot.LOGGER.info("DBL-4d: {} with its corners 12 off at {}, 13 off at {}", name, at12, at13);
            check(at12 != null && at13 != null, name + ": the test overworld shows no start 12 or 13 off (" + at12 + ", " + at13 + ")");
            check(s.ownPoint(w.context(level, at12, s.biomes()::contains)).isPresent(), name + " at " + at12 + ", its corners 12 off: no start");
            check(s.ownPoint(w.context(level, at13, s.biomes()::contains)).isEmpty(), name + " at " + at13 + ", its corners 13 off: a start was made");
            // /place structure and BSP-Region Guard place on any slope
            check(s.findValidGenerationPoint(w.context(level, at13, b -> true)).isPresent(), name + " at " + at13 + ": placing by command was refused on a slope");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void a_dungeon_switched_off_starts_nowhere_and_leaves_a_world_s_sets_and_on_again_comes_back(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        World w = World.of(level);
        DungeonStructure s = form(level, "2m");
        DungeonFile f = DungeonFile.get(s.dungeon());
        check(f != null, "no file for 2m");
        ChunkPos at = grounds(w, f, 1).get(Ground.LAND).stream().findFirst().orElse(null);
        check(at != null, "no land for 2m in the test overworld");
        ForgeConfigSpec.BooleanValue sw = NaturalGeneration.switchOf("carvers_deep");
        check(sw != null && NaturalGeneration.SPEC.isLoaded(), "the Carvers' Deep has no switch, or the config is not loaded");
        check(sw.get() && sw.getDefault(), "the Carvers' Deep is switched off before the test (D494: on)");
        check(NaturalGeneration.switchOf("kiln_of_binding") == null && !NaturalGeneration.on("kiln_of_binding"), "a dungeon with no line is on");
        Holder<Biome> plains = biome(level, Biomes.PLAINS);
        List<ChunkPos> far = farLandStarts(level, s, 2);
        try {
            check(setsOf(w).contains(SET) && s.ownPoint(w.context(level, at, s.biomes()::contains)).isPresent(), "switched on, no start on land at " + at);
            sw.set(false);
            check(!NaturalGeneration.on("carvers_deep"), "the switch reads on after it was turned off");
            check(!s.biomes().contains(plains) && s.biomes().size() == 0, "switched off, a form still stands in " + s.biomes().size() + " biomes");
            check(s.ownPoint(w.context(level, at, s.biomes()::contains)).isEmpty(), "switched off, a start was made at " + at);
            check(!setsOf(w).contains(SET), "switched off, a new world still lists the set");
            check(s.findValidGenerationPoint(w.context(level, at, b -> true)).isPresent(), "switched off, placing by command was refused");
            // /locate in the test world skips it: the check /locate makes at each of the set's chunks, at one far from
            // every other test (the game keeps what it found per chunk for the session)
            StructureCheckResult off = level.structureManager().checkStructurePresence(far.get(0), s, false);
            check(off == StructureCheckResult.START_NOT_PRESENT, "switched off, locate's check at " + far.get(0) + " found " + off);
        } finally {
            sw.set(true);
        }
        check(s.biomes().contains(plains) && s.ownPoint(w.context(level, at, s.biomes()::contains)).isPresent() && setsOf(w).contains(SET),
                "switched on again, no start at " + at);
        // a chunk never made: the check answers that its land must be made to see the start (it can stand there)
        StructureCheckResult on = level.structureManager().checkStructurePresence(far.get(1), s, false);
        check(on == StructureCheckResult.CHUNK_LOAD_NEEDED, "switched on again, locate's check at " + far.get(1) + " found " + on);
        h.succeed();
    }

    /** The structure sets a new world on the test's overworld generator would list (as the game does when a level is made). */
    static Set<ResourceKey<StructureSet>> setsOf(World w) {
        ChunkGeneratorStructureState state = ChunkGeneratorStructureState.createForNormal(w.random, SEED, w.biomes, w.access.lookupOrThrow(Registries.STRUCTURE_SET));
        return state.possibleStructureSets().stream().map(x -> x.unwrapKey().orElse(null)).filter(java.util.Objects::nonNull).collect(Collectors.toSet());
    }

    /** What a command source was told. */
    static final class Told implements CommandSource {
        final List<Component> lines = new ArrayList<>();

        @Override
        public void sendSystemMessage(Component c) {
            lines.add(c);
        }

        @Override
        public boolean acceptsSuccess() {
            return true;
        }

        @Override
        public boolean acceptsFailure() {
            return true;
        }

        @Override
        public boolean shouldInformAdmins() {
            return false;
        }

        /** The translation keys in what it was told, a message's parts and arguments included. */
        List<String> keys() {
            List<String> out = new ArrayList<>();
            for (Component c : lines) keys(c, out);
            return out;
        }

        private static void keys(Component c, List<String> out) {
            if (c.getContents() instanceof TranslatableContents t) {
                out.add(t.getKey());
                for (Object arg : t.getArgs()) if (arg instanceof Component a) keys(a, out);
            }
            for (Component s : c.getSiblings()) keys(s, out);
        }
    }

    static List<String> run(ServerLevel level, BlockPos from, String command) {
        Told told = new Told();
        CommandSourceStack src = new CommandSourceStack(told, Vec3.atCenterOf(from), Vec2.ZERO, level, 4, "dbl-test", Component.literal("dbl-test"), level.getServer(), null);
        level.getServer().getCommands().performPrefixedCommand(src, command);
        return told.keys();
    }

    @GameTest(template = EMPTY)
    public void locate_takes_the_dungeon_s_tag_of_its_nine_forms_and_no_other_tag_names_a_form(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Registry<Structure> reg = structures(level);
        Set<String> tagged = reg.getTag(LOCATE).map(t -> t.stream().map(x -> x.unwrapKey().orElseThrow().location().toString()).collect(Collectors.toSet())).orElse(Set.of());
        check(tagged.equals(FORMS.stream().map(f -> MOD + ":carvers_deep_" + f).collect(Collectors.toSet())), "the locate tag holds " + tagged);
        // D41: nothing else points to a copy (no explorer map, no eye, no other tag): a dungeon's own tag names only its forms
        reg.getTags().forEach(p -> {
            ResourceLocation tag = p.getFirst().location();
            boolean own = tag.getNamespace().equals(MOD) && NaturalGeneration.DUNGEONS.containsKey(tag.getPath());
            p.getSecond().stream().forEach(x -> check(!(x.value() instanceof DungeonStructure d) || own && NaturalGeneration.dungeonOf(d.dungeon()).equals(tag.getPath()),
                    "the tag " + tag + " names " + x.unwrapKey().orElseThrow().location()));
        });
        // the command reads the tag and each form's id; an unknown tag is refused. The GameTest server makes its world
        // without the dungeons' sets (build.gradle), so there it finds none; a dev server run with the GameTests finds one
        boolean listed = level.getChunkSource().getGeneratorState().possibleStructureSets().stream().anyMatch(x -> x.is(SET));
        if (Boolean.getBoolean(NaturalGeneration.TEST_WORLDS_WITHOUT_DUNGEONS)) check(!listed, "the GameTest world lists the dungeon's set");
        String want = listed ? "commands.locate.structure.success" : "commands.locate.structure.not_found";
        List<String> unknown = run(level, BlockPos.ZERO, "locate structure #" + MOD + ":no_such_dungeon");
        check(unknown.contains("commands.locate.structure.invalid"), "an unknown tag was not refused: " + unknown);
        List<String> byTag = run(level, BlockPos.ZERO, "locate structure #" + MOD + ":carvers_deep");
        List<String> byId = run(level, BlockPos.ZERO, "locate structure " + MOD + ":carvers_deep_1s");
        check(byTag.contains(want), "locate by the tag told " + byTag + ", not " + want);
        check(byId.contains(want), "locate by a form's id told " + byId + ", not " + want);
        h.succeed();
    }

    /** Warnings logged by {@link NaturalGeneration} while attached. */
    static final class Catch extends AbstractAppender implements AutoCloseable {
        final List<String> lines = Collections.synchronizedList(new ArrayList<>());

        Catch() {
            super("dbl-salt-catch", null, null, true, Property.EMPTY_ARRAY);
            start();
            ((Logger) LogManager.getLogger(NaturalGeneration.class)).addAppender(this);
        }

        @Override
        public void append(LogEvent event) {
            if (event.getLevel().isMoreSpecificThan(org.apache.logging.log4j.Level.WARN)) lines.add(event.getMessage().getFormattedMessage());
        }

        @Override
        public void close() {
            ((Logger) LogManager.getLogger(NaturalGeneration.class)).removeAppender(this);
            stop();
        }
    }

    @GameTest(template = EMPTY)
    public void no_loaded_set_shares_the_set_s_salt_and_one_that_does_is_named_in_the_log(GameTestHelper h) {
        RegistryAccess ra = h.getLevel().registryAccess();
        check(NaturalGeneration.sharedSalts(ra, Map.of()).isEmpty(), "loaded sets share our salt: " + NaturalGeneration.sharedSalts(ra, Map.of()));
        ResourceLocation clash = new ResourceLocation("dbl_test", "clash"), other = new ResourceLocation("dbl_test", "other");
        StructureSet same = new StructureSet(List.of(), new RandomSpreadStructurePlacement(10, 5, RandomSpreadType.LINEAR, SALT));
        StructureSet apart = new StructureSet(List.of(), new RandomSpreadStructurePlacement(10, 5, RandomSpreadType.LINEAR, SALT + 1));
        try (Catch log = new Catch()) {
            NaturalGeneration.warnSharedSalts(ra, Map.of(clash, same, other, apart));
            List<String> got = List.copyOf(log.lines);
            check(got.size() == 1 && got.get(0).contains(MOD + ":carvers_deep") && got.get(0).contains(clash.toString()) && got.get(0).contains(String.valueOf(SALT)),
                    "a set sharing the salt was logged as " + got);
            log.lines.clear();
            NaturalGeneration.warnSharedSalts(ra, Map.of(other, apart));
            check(log.lines.isEmpty(), "a set with another salt was logged: " + log.lines);
        }
        h.succeed();
    }
}
