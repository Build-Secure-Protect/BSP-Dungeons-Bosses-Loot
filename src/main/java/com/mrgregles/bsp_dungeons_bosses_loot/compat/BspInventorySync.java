package com.mrgregles.bsp_dungeons_bosses_loot.compat;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import net.minecraftforge.fml.ModList;

import javax.annotation.Nullable;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * BSP-InventorySync, optional, reached only through its {@code api} package. Every call to the api stays in the nested
 * {@link Api} class, which is never touched when the mod is not loaded.
 *
 * <p>{@code InventorySyncApi.isSyncing}: a trap does nothing to a player whose items are still arriving from another
 * server. Without the mod no player is ever syncing. When the mod is loaded but cannot be asked (an api this build does
 * not know, or the call failed), every player counts as syncing, so a trap leaves them alone. Server thread only.
 */
public final class BspInventorySync {
    public static final String MODID = "bsp_inventorysync";

    private static boolean broken;
    private static boolean warned;
    @Nullable
    private static Predicate<UUID> testCheck;
    private static boolean absentForTests;

    private BspInventorySync() {
    }

    /** At mod construction: says in one log line which way the adapter goes. */
    public static void init() {
        if (ModList.get().isLoaded(MODID)) {
            BspDungeonsBossesLoot.LOGGER.info("BSP-Dungeons-Bosses-Loot: BSP-InventorySync found, traps leave players alone while their items arrive");
        } else {
            BspDungeonsBossesLoot.LOGGER.info("BSP-Dungeons-Bosses-Loot: BSP-InventorySync not loaded, no player is ever syncing");
        }
    }

    public static boolean isPresent() {
        return !absentForTests && ModList.get().isLoaded(MODID);
    }

    /** Whether the player's items are still arriving from another server. */
    public static boolean isSyncing(UUID player) {
        Predicate<UUID> check = testCheck;
        boolean real = check == null;
        if (real && !isPresent()) return false;
        if (real && broken) return true;
        try {
            return real ? Api.isSyncing(player) : check.test(player);
        } catch (LinkageError e) {
            if (real) broken = true;
            warnOnce("BSP-InventorySync's api is not the one this build knows, so traps leave every player alone", e);
            return true;
        } catch (RuntimeException e) {
            warnOnce("BSP-InventorySync's isSyncing failed, so the trap leaves the player alone", e);
            return true;
        }
    }

    private static void warnOnce(String what, Throwable e) {
        if (warned) return;
        warned = true;
        BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: {} ({})", what, e.toString());
    }

    /** GameTests: answer with {@code check} instead of BSP-InventorySync (null for the real one again). */
    public static void setCheckForTests(@Nullable Predicate<UUID> check) {
        testCheck = check;
    }

    /** GameTests: behave as if BSP-InventorySync were not loaded. */
    public static void setAbsentForTests(boolean absent) {
        absentForTests = absent;
    }

    /** GameTests: back to the real mod, with nothing remembered. */
    public static void resetForTests() {
        testCheck = null;
        absentForTests = false;
        broken = false;
        warned = false;
    }

    private static final class Api {
        static boolean isSyncing(UUID player) {
            return com.mrgregles.bsp_inventorysync.api.InventorySyncApi.isSyncing(player);
        }
    }
}
