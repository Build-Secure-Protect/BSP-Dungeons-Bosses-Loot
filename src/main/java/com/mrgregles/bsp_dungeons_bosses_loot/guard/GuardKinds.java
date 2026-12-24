package com.mrgregles.bsp_dungeons_bosses_loot.guard;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonStructure;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The mobs a copy's guard spots spawn (D398): its dungeon's list ({@code data/bsp_dungeons_bosses_loot/guards/<dungeon>.json},
 * the dungeon being the dungeon file's folder, as {@code carvers_deep} for {@code carvers_deep/1s}), or, for a dungeon
 * with no list, its dimension's ({@code guards/dimension/<dimension>.json}; any dimension with none uses the overworld's).
 * The lists are written by {@code tools/gen_guard_lists.py}; placeholders, vanilla mobs (D338), until the bosses line.
 * Read once each and forgotten on a data pack reload. A kind no game knows is skipped (logged once).
 */
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public final class GuardKinds {
    private static final Map<ResourceLocation, List<EntityType<?>>> CACHE = new ConcurrentHashMap<>();

    private GuardKinds() {
    }

    /**
     * The kinds a guard of the copy registered under {@code key} may be ({@code null} for a keyless copy): its dungeon's
     * list, else its dimension's, else the overworld's. Empty only when none of those reads.
     */
    public static List<EntityType<?>> of(ServerLevel level, @Nullable String key) {
        String dungeon = dungeonOf(level, key);
        if (dungeon != null) {
            List<EntityType<?>> own = list(level.getServer(), new ResourceLocation(BspDungeonsBossesLoot.MODID, "guards/" + dungeon + ".json"));
            if (!own.isEmpty()) return own;
        }
        List<EntityType<?>> dim = list(level.getServer(), dimensionList(level.dimension().location().getPath()));
        return dim.isEmpty() ? list(level.getServer(), dimensionList("overworld")) : dim;
    }

    private static ResourceLocation dimensionList(String dimension) {
        return new ResourceLocation(BspDungeonsBossesLoot.MODID, "guards/dimension/" + dimension + ".json");
    }

    /**
     * The dungeon of the copy registered under {@code key} (the dimension, the structure, the origin and the salt, D357):
     * the folder of the file its structure reads, or of the file named in the key where the structure is not registered.
     * Null for a keyless copy or a key that names no dungeon file.
     */
    @Nullable
    static String dungeonOf(ServerLevel level, @Nullable String key) {
        if (key == null) return null;
        String[] parts = key.split("\\|");
        if (parts.length < 2) return null;
        ResourceLocation named = ResourceLocation.tryParse(parts[1]);
        if (named == null) return null;
        Structure s = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(named);
        ResourceLocation file = s instanceof DungeonStructure d ? d.dungeon() : named;
        int slash = file.getPath().indexOf('/');
        return slash <= 0 ? null : file.getPath().substring(0, slash);
    }

    private static List<EntityType<?>> list(MinecraftServer server, ResourceLocation path) {
        return CACHE.computeIfAbsent(path, p -> read(server.getResourceManager(), p));
    }

    /** The kinds in the list at {@code path}; empty when it is missing or names no kind this game knows. */
    static List<EntityType<?>> read(ResourceManager resources, ResourceLocation path) {
        java.util.Optional<Resource> resource = resources.getResource(path);
        if (resource.isEmpty()) return List.of();
        List<EntityType<?>> out = new ArrayList<>();
        try (Reader in = resource.get().openAsReader()) {
            JsonObject root = JsonParser.parseReader(in).getAsJsonObject();
            JsonArray kinds = root.getAsJsonArray("kinds");
            for (JsonElement e : kinds) {
                ResourceLocation id = ResourceLocation.tryParse(e.getAsString());
                if (id == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
                    BspDungeonsBossesLoot.LOGGER.warn("BSP-Dungeons-Bosses-Loot: the guard list {} names {}, which this game does not know; skipped", path, e);
                    continue;
                }
                out.add(BuiltInRegistries.ENTITY_TYPE.get(id));
            }
        } catch (Exception e) {
            BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: the guard list {} does not read", path, e);
            return List.of();
        }
        return List.copyOf(out);
    }

    /** Forgets every list read once a data pack reload has applied: each is read again when next used. */
    @SubscribeEvent
    public static void onReload(AddReloadListenerEvent event) {
        event.addListener(new net.minecraft.server.packs.resources.SimplePreparableReloadListener<Void>() {
            @Override
            protected Void prepare(ResourceManager resources, net.minecraft.util.profiling.ProfilerFiller profiler) {
                return null;
            }

            @Override
            protected void apply(Void nothing, ResourceManager resources, net.minecraft.util.profiling.ProfilerFiller profiler) {
                CACHE.clear();
            }
        });
    }
}
