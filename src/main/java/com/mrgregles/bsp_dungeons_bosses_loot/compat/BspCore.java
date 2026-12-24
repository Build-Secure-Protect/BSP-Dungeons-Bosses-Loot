package com.mrgregles.bsp_dungeons_bosses_loot.compat;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.ModList;

import javax.annotation.Nullable;

/**
 * BSP-Core, which this mod requires, reached only through its {@code api} package. Every call to the api stays in the
 * nested {@link Api} class, so an older or missing BSP-Core costs a feature, never a crash.
 *
 * <p>The Warp Ward (BSP-Core's {@code BspWarpWard.why}): before a trap moves a player (the Recall Rune), it asks whether
 * a Warp Ward stops the move. When the api cannot be asked (BSP-Core missing, or a build without that call, or the call
 * failed), the answer is a refusal: a move is never let past a ward that could not be asked. Server thread only.
 */
public final class BspCore {
    public static final String MODID = "bsp_core";

    /** A stand-in for the ward check, for the GameTests. */
    @FunctionalInterface
    public interface WardCheck {
        @Nullable
        Component why(ServerPlayer player, ServerLevel toLevel, BlockPos to);
    }

    private static boolean broken;
    private static boolean warned;
    @Nullable
    private static WardCheck testCheck;
    private static boolean absentForTests;

    private BspCore() {
    }

    /**
     * Why a Warp Ward stops {@code player} going to {@code to} in {@code toLevel} (BSP-Core's own words), or null when
     * nothing stops it. When the api cannot be asked, a refusal of this mod's own.
     */
    @Nullable
    public static Component warpWardWhy(ServerPlayer player, ServerLevel toLevel, BlockPos to) {
        WardCheck check = testCheck;
        boolean real = check == null;
        if (real && (absentForTests || broken || !ModList.get().isLoaded(MODID))) return cannotAsk();
        try {
            return real ? Api.why(player, toLevel, to) : check.why(player, toLevel, to);
        } catch (LinkageError e) {
            if (real) broken = true;
            warnOnce("BSP-Core's Warp Ward api is not the one this build knows, so trap moves are refused", e);
            return cannotAsk();
        } catch (RuntimeException e) {
            warnOnce("BSP-Core's Warp Ward check failed, so the trap move is refused", e);
            return cannotAsk();
        }
    }

    private static Component cannotAsk() {
        return Component.translatable("message.bsp_dungeons_bosses_loot.trap.ward_unknown");
    }

    private static void warnOnce(String what, Throwable e) {
        if (warned) return;
        warned = true;
        BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: {} ({})", what, e.toString());
    }

    /** GameTests: answer with {@code check} instead of BSP-Core (null for BSP-Core again). */
    public static void setWardCheckForTests(@Nullable WardCheck check) {
        testCheck = check;
    }

    /** GameTests: behave as if BSP-Core were not loaded. */
    public static void setAbsentForTests(boolean absent) {
        absentForTests = absent;
    }

    /** GameTests: back to the real BSP-Core, with nothing remembered. */
    public static void resetForTests() {
        testCheck = null;
        absentForTests = false;
        broken = false;
        warned = false;
    }

    private static final class Api {
        @Nullable
        static Component why(ServerPlayer player, ServerLevel toLevel, BlockPos to) {
            return com.mrgregles.bsp_core.api.BspWarpWard.why(player, toLevel, to);
        }
    }
}
