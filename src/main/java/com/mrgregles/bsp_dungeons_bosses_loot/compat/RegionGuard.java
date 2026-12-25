package com.mrgregles.bsp_dungeons_bosses_loot.compat;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraftforge.fml.ModList;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * BSP-Region Guard, an optional mod, reached only through its {@code api} package (API 13). Every call to the api stays in
 * the nested {@link Api} class, so a missing or older BSP-Region Guard costs the warning, never a crash.
 *
 * <p>Placing a dungeon by command (DBL-5a, D533) warns about Region Guard's regions and claims its box would overlap
 * (D11: staff decide; nothing is refused for them). When the api cannot be asked, the site report says so instead.
 */
public final class RegionGuard {
    public static final String MODID = "bsp_region_guard";

    /** What the api answered: the overlapping regions' and claims' names, or that it could not be asked. */
    public record Overlaps(List<String> names, boolean asked) {
        public static final Overlaps NOT_ASKED = new Overlaps(List.of(), false);
    }

    /** A stand-in for the api, for the GameTests. */
    @FunctionalInterface
    public interface OverlapCheck {
        List<String> overlapping(ServerLevel level, BoundingBox box);
    }

    @Nullable
    private static OverlapCheck testCheck;
    private static boolean broken;
    private static boolean warned;

    private RegionGuard() {
    }

    /** Whether BSP-Region Guard is loaded (or a test stands in for it). */
    public static boolean present() {
        return testCheck != null || ModList.get().isLoaded(MODID);
    }

    /**
     * The names of Region Guard's regions and claims in {@code level} whose bounds overlap {@code box}, each once, regions
     * first; {@link Overlaps#NOT_ASKED} when Region Guard is not loaded or its api could not be asked. Server thread.
     */
    public static Overlaps overlapping(ServerLevel level, BoundingBox box) {
        OverlapCheck check = testCheck;
        if (check != null) return new Overlaps(List.copyOf(check.overlapping(level, box)), true);
        if (broken || !ModList.get().isLoaded(MODID)) return Overlaps.NOT_ASKED;
        try {
            return new Overlaps(Api.overlapping(level, box), true);
        } catch (LinkageError e) {
            broken = true;
            warnOnce("BSP-Region Guard's api is not the one this build knows, so placement reports cannot name its regions", e);
            return Overlaps.NOT_ASKED;
        } catch (RuntimeException e) {
            warnOnce("BSP-Region Guard's regions could not be read for a placement report", e);
            return Overlaps.NOT_ASKED;
        }
    }

    private static void warnOnce(String what, Throwable e) {
        if (warned) return;
        warned = true;
        BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: {} ({})", what, e.toString());
    }

    /** GameTests: answer with {@code check} instead of BSP-Region Guard (null for the real one again). */
    public static void setOverlapCheckForTests(@Nullable OverlapCheck check) {
        testCheck = check;
    }

    /** GameTests: back to the real BSP-Region Guard, with nothing remembered. */
    public static void resetForTests() {
        testCheck = null;
        broken = false;
        warned = false;
    }

    private static final class Api {
        static List<String> overlapping(ServerLevel level, BoundingBox box) {
            var api = com.mrgregles.bsp_region_guard.api.RegionGuardApi.get();
            var area = new com.mrgregles.bsp_region_guard.api.Cuboid(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
            List<String> out = new ArrayList<>();
            for (var region : api.regions().all(level)) {
                var b = region.bounds();
                if (b != null && b.intersects(area)) {
                    String name = region.name() == null || region.name().isEmpty() ? region.id() : region.name();
                    if (!out.contains(name)) out.add(name);
                }
            }
            for (var claim : api.claims().claimsNear(level, area)) {
                if (claim.bounds() == null || !claim.bounds().intersects(area)) continue;
                String name = claim.name() == null || claim.name().isEmpty() ? claim.id() : claim.name();
                if (!out.contains(name)) out.add(name);
            }
            return out;
        }
    }
}
