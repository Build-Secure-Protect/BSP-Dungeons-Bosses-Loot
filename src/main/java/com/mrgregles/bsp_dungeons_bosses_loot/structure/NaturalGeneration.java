package com.mrgregles.bsp_dungeons_bosses_loot.structure;

import com.google.gson.JsonElement;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.JsonOps;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.BooleanSupplier;

/**
 * Where and whether the dungeons are made with new land (DBL-4a; D489 to D498).
 *
 * <ul>
 *   <li><b>The switch</b> (D493, D494): one line per dungeon under {@code [naturalGeneration]} in the common config file
 *   {@code config/bsp_dungeons_bosses_loot-common.toml}, on unless staff turn it off. It is read each time the game asks
 *   whether a dungeon's form may stand in a biome, so new land and {@code /locate} skip a dungeon switched off at once; a
 *   copy already started finishes its chunks. A dungeon switched on again while the server runs comes back at the next
 *   start, when the game lists each world's structure sets again.</li>
 *   <li><b>The land</b> (D492, D31, D381): a form's biomes are its JSON's (all of {@code #minecraft:is_overworld} for the
 *   Carvers' Deep and the First Reliquary's versions) without any biome of {@link #NO_DUNGEONS} (seas, rivers, beaches, stony shores). {@link DungeonStructure} also asks
 *   the same of its footprint's four corners. Forge 1.20.1's structure modifiers never reach {@code Structure.biomes()},
 *   which the game reads for this, so the structure answers it itself ({@link Biomes}).</li>
 *   <li><b>The salt</b> (D491): each dungeon's set has its own salt; at every server start any other loaded set sharing
 *   one is named in the log.</li>
 * </ul>
 *
 * <p>Only the game's natural making and {@code /locate} read these. {@code /place structure} and BSP-Region Guard's arenas
 * make a copy with a biome test of their own that accepts every biome, so neither the switch nor the land stops them.
 */
public final class NaturalGeneration {
    /** Biomes no dungeon's copy stands in, at its middle or at a corner of its footprint (D492; {@code tools/gen_structure_sets.py}). */
    public static final TagKey<Biome> NO_DUNGEONS = TagKey.create(Registries.BIOME, new ResourceLocation(BspDungeonsBossesLoot.MODID, "no_dungeons"));
    /** The config file, outside the world folder, so a season reset keeps it (D493). */
    public static final String FILE = BspDungeonsBossesLoot.MODID + "-common.toml";
    /** The dungeons made with new land, by the name their files' folder carries, and their config keys. */
    public static final Map<String, String> DUNGEONS = Map.of("carvers_deep", "carversDeep", "first_reliquary", "firstReliquary");

    /**
     * Dev runs only: {@code -Dbsp_dungeons_bosses_loot.test_worlds_without_dungeons=true}, set by {@code build.gradle} on
     * the GameTest server, which reuses a real noise world: while that server makes its worlds at start, every dungeon
     * reads as switched off, so the game leaves the dungeons' sets out of those worlds and no copy is ever made in the
     * test land; from the end of the start the switches read as configured (the tests ask them of worlds of their own).
     */
    public static final String TEST_WORLDS_WITHOUT_DUNGEONS = BspDungeonsBossesLoot.MODID + ".test_worlds_without_dungeons";
    private static volatile boolean starting;

    private static final Logger LOG = LogManager.getLogger(NaturalGeneration.class);
    private static final Map<String, ForgeConfigSpec.BooleanValue> SWITCHES = new LinkedHashMap<>();
    public static final ForgeConfigSpec SPEC;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.comment("Dungeons made with new land. A dungeon switched off is never started in new chunks and /locate skips it;",
                "a copy already started still finishes its chunks. Switching one back on takes effect at the next server start.")
                .push("naturalGeneration");
        SWITCHES.put("carvers_deep", b.comment("The Carvers' Deep, in the overworld's land.").define(DUNGEONS.get("carvers_deep"), true));
        SWITCHES.put("first_reliquary", b.comment("The First Reliquary, in the overworld's land (its three versions; the arena form is only placed).")
                .define(DUNGEONS.get("first_reliquary"), true));
        b.pop();
        SPEC = b.build();
    }

    private NaturalGeneration() {
    }

    public static void register(FMLJavaModLoadingContext context) {
        context.registerConfig(ModConfig.Type.COMMON, SPEC, FILE);
        MinecraftForge.EVENT_BUS.addListener((ServerAboutToStartEvent event) -> {
            starting = Boolean.getBoolean(TEST_WORLDS_WITHOUT_DUNGEONS);
            warnSharedSalts(event.getServer().registryAccess(), Map.of());
        });
        MinecraftForge.EVENT_BUS.addListener((ServerStartedEvent event) -> starting = false);
    }

    /** The dungeon a file belongs to: its id's folder ({@code carvers_deep} for {@code bsp_dungeons_bosses_loot:carvers_deep/1s}). */
    public static String dungeonOf(ResourceLocation file) {
        String path = file.getPath();
        int slash = path.indexOf('/');
        return slash < 0 ? path : path.substring(0, slash);
    }

    /** Whether {@code dungeon} is switched on: a dungeon with no line is never made with new land; before the file loads, its default. */
    public static boolean on(String dungeon) {
        ForgeConfigSpec.BooleanValue value = SWITCHES.get(dungeon);
        if (value == null || starting) return false;
        return SPEC.isLoaded() ? value.get() : value.getDefault();
    }

    /** The switch's value itself, for the GameTests. */
    @Nullable
    public static ForgeConfigSpec.BooleanValue switchOf(String dungeon) {
        return SWITCHES.get(dungeon);
    }

    /**
     * A form's biomes as the game reads them for natural making and {@code /locate}: the JSON's, without {@link #NO_DUNGEONS},
     * and none while the dungeon is switched off. Read live: the tags as they are bound now, the switch as it is set now.
     */
    public static final class Biomes extends HolderSet.ListBacked<Biome> {
        private final HolderSet<Biome> base;
        private final BooleanSupplier on;

        public Biomes(HolderSet<Biome> base, BooleanSupplier on) {
            this.base = base;
            this.on = on;
        }

        /** The JSON's own biomes, before this rule. */
        public HolderSet<Biome> base() {
            return base;
        }

        private static boolean land(Holder<Biome> biome) {
            return !biome.is(NO_DUNGEONS);
        }

        @Override
        protected List<Holder<Biome>> contents() {
            if (!on.getAsBoolean()) return List.of();
            return base.stream().filter(Biomes::land).toList();
        }

        @Override
        public boolean contains(Holder<Biome> biome) {
            return on.getAsBoolean() && base.contains(biome) && land(biome);
        }

        @Override
        public Either<TagKey<Biome>, List<Holder<Biome>>> unwrap() {
            return Either.right(contents());
        }

        @Override
        public Optional<TagKey<Biome>> unwrapKey() {
            return Optional.empty();
        }

        @Override
        public String toString() {
            return "NaturalBiomes[" + base + " without #" + NO_DUNGEONS.location() + "]";
        }
    }

    /** A set's salt, read through the game's own codec (the field is not public); empty where it does not encode. */
    public static OptionalInt saltOf(RegistryAccess access, StructurePlacement placement) {
        Optional<JsonElement> json = StructurePlacement.CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, access), placement).result();
        if (json.isEmpty() || !json.get().isJsonObject() || !json.get().getAsJsonObject().has("salt")) return OptionalInt.empty();
        return OptionalInt.of(json.get().getAsJsonObject().get("salt").getAsInt());
    }

    /**
     * Every set in {@code sets} sharing a salt with one of this mod's sets, as lines naming both (D491). {@code extra} is
     * looked at too, as if loaded (for the GameTests).
     */
    public static List<String> sharedSalts(RegistryAccess access, Map<ResourceLocation, StructureSet> extra) {
        Registry<StructureSet> registry = access.registryOrThrow(Registries.STRUCTURE_SET);
        Map<ResourceLocation, StructureSet> all = new LinkedHashMap<>();
        for (Map.Entry<net.minecraft.resources.ResourceKey<StructureSet>, StructureSet> e : registry.entrySet()) all.put(e.getKey().location(), e.getValue());
        all.putAll(extra);
        Map<ResourceLocation, Integer> salts = new LinkedHashMap<>();
        all.forEach((id, set) -> saltOf(access, set.placement()).ifPresent(s -> salts.put(id, s)));
        List<String> out = new ArrayList<>();
        salts.forEach((ours, salt) -> {
            if (!ours.getNamespace().equals(BspDungeonsBossesLoot.MODID)) return;
            salts.forEach((other, s) -> {
                if (!other.equals(ours) && s.intValue() == salt.intValue()) out.add(ours + " shares its salt " + salt + " with " + other);
            });
        });
        return out;
    }

    /**
     * At each server start: a warning for each set sharing a salt with one of ours (copies would start in the same chunks).
     * {@code extra} as in {@link #sharedSalts}.
     */
    public static void warnSharedSalts(RegistryAccess access, Map<ResourceLocation, StructureSet> extra) {
        for (String line : sharedSalts(access, extra)) LOG.warn("Structure set salt clash: {}", line);
    }
}
