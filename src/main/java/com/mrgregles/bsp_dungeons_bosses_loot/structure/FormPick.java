package com.mrgregles.bsp_dungeons_bosses_loot.structure;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.Structure;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The mod's own pick of a dungeon's form at a start with new land (D527 to D529), in place of the game's weighted draw.
 * The size is rolled first (small, middle, large, a third each) and kept: that size's designs are tried in a rolled order,
 * and only when none of them stands are the other two sizes tried, in a rolled order, each with its designs in a rolled
 * order. The first form in that order that stands by its own rules ({@link DungeonStructure#ownPoint}) is the one named.
 *
 * <p>Every form of the dungeon asks for the same pick at a start chunk and stands only if it is the one named, so whatever
 * order the game draws its forms in, only the named form stands (D528). The rolls come from the world's seed, the chunk
 * and the pick's own salt alone. A pick is kept for a while per chunk generator, biome source, noise state, seed, chunk
 * and dungeon, so the forms the game asks after the first do not redo it.
 */
public final class FormPick {
    /** The pick's own salt, apart from the structure set's and every form's rolls. */
    public static final int SALT = 5270529;
    /** The sizes, in the order a form's name ends with them. */
    public static final List<Character> SIZES = List.of('s', 'm', 'l');
    private static final int KEEP = 4096;

    private record Key(ChunkGenerator generator, BiomeSource biomes, RandomState random, long seed, long chunk, String dungeon) {
    }

    private static final Map<Key, Optional<ResourceLocation>> PICKS = Collections.synchronizedMap(new LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, Optional<ResourceLocation>> eldest) {
            return size() > KEEP;
        }
    });

    private FormPick() {
    }

    /** A form's size: the last letter of its file's name ({@code carvers_deep/2m} is middle). */
    public static char sizeOf(ResourceLocation file) {
        String path = file.getPath();
        return path.isEmpty() ? '?' : path.charAt(path.length() - 1);
    }

    /**
     * The order the pick tries {@code forms} in at {@code chunk} of a world with seed {@code seed}: the rolled size's forms
     * first, then each other size's (D529). {@code forms} are the structures' ids with their files, in any order.
     */
    public static List<ResourceLocation> order(long seed, ChunkPos chunk, Map<ResourceLocation, ResourceLocation> forms) {
        Map<Character, List<ResourceLocation>> bySize = new LinkedHashMap<>();
        List<ResourceLocation> ids = new ArrayList<>(forms.keySet());
        ids.sort(null);
        for (ResourceLocation id : ids) bySize.computeIfAbsent(sizeOf(forms.get(id)), k -> new ArrayList<>()).add(id);
        List<Character> sizes = new ArrayList<>();
        for (char s : SIZES) if (bySize.containsKey(s)) sizes.add(s);
        for (char s : bySize.keySet()) if (!sizes.contains(s)) sizes.add(s);
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
        random.setLargeFeatureWithSalt(seed, chunk.x, chunk.z, SALT);
        List<Character> tried = new ArrayList<>();
        if (!sizes.isEmpty()) tried.add(sizes.remove(random.nextInt(sizes.size())));
        while (!sizes.isEmpty()) tried.add(sizes.remove(random.nextInt(sizes.size())));
        List<ResourceLocation> out = new ArrayList<>();
        for (char s : tried) {
            List<ResourceLocation> designs = new ArrayList<>(bySize.get(s));
            for (int i = designs.size() - 1; i > 0; i--) Collections.swap(designs, i, random.nextInt(i + 1));
            out.addAll(designs);
        }
        return out;
    }

    /** Every form of {@code dungeon} in {@code structures}: each structure's id with its file. */
    public static Map<ResourceLocation, ResourceLocation> forms(Registry<Structure> structures, String dungeon) {
        Map<ResourceLocation, ResourceLocation> out = new LinkedHashMap<>();
        for (Map.Entry<net.minecraft.resources.ResourceKey<Structure>, Structure> e : structures.entrySet()) {
            if (e.getValue() instanceof DungeonStructure d && dungeon.equals(NaturalGeneration.dungeonOf(d.dungeon()))) out.put(e.getKey().location(), d.dungeon());
        }
        return out;
    }

    /**
     * The form of {@code dungeon} the pick names at {@code context}'s start chunk, made with new land: the first in {@link
     * #order} that stands by its own rules, asked with the biome test the game gives that form. Empty when none stands.
     */
    public static Optional<ResourceLocation> named(Structure.GenerationContext context, String dungeon) {
        Key key = new Key(context.chunkGenerator(), context.biomeSource(), context.randomState(), context.seed(), context.chunkPos().toLong(), dungeon);
        Optional<ResourceLocation> kept = PICKS.get(key);
        if (kept != null) return kept;
        Optional<ResourceLocation> named = pick(context, dungeon);
        PICKS.put(key, named);
        return named;
    }

    private static Optional<ResourceLocation> pick(Structure.GenerationContext context, String dungeon) {
        Registry<Structure> structures = context.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (ResourceLocation id : order(context.seed(), context.chunkPos(), forms(structures, dungeon))) {
            if (structures.get(id) instanceof DungeonStructure d && d.ownPoint(asked(context, d)).isPresent()) return Optional.of(id);
        }
        return Optional.empty();
    }

    /** {@code context} as the game would make it for {@code form}: a fresh random for the chunk, and that form's own biomes. */
    static Structure.GenerationContext asked(Structure.GenerationContext context, DungeonStructure form) {
        return new Structure.GenerationContext(context.registryAccess(), context.chunkGenerator(), context.biomeSource(), context.randomState(),
                context.structureTemplateManager(), context.seed(), context.chunkPos(), context.heightAccessor(), form.biomes()::contains);
    }

    /** Forgets every kept pick (for a test that changes what stands at a chunk it asked before). */
    public static void forget() {
        PICKS.clear();
    }
}
