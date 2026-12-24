package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.compat.BspCore;
import com.mrgregles.bsp_dungeons_bosses_loot.compat.BspInventorySync;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * The compat adapters the traps use (DBL-2e1): BSP-Core's Warp Ward and BSP-InventorySync's isSyncing, each with its
 * answer when the other mod is missing or cannot be asked. The adapters' test hooks are shared state, so each test has
 * a batch of its own and puts the adapter back in a finally.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class CompatGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final String WARD_UNKNOWN = "message.bsp_dungeons_bosses_loot.trap.ward_unknown";

    private static String key(Component c) {
        return c != null && c.getContents() instanceof TranslatableContents t ? t.getKey() : String.valueOf(c);
    }

    @GameTest(template = EMPTY, batch = "dbl_compat_core")
    public void the_warp_ward_is_asked_through_bsp_core_and_refuses_when_it_cannot_be_asked(GameTestHelper h) {
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        BlockPos here = h.absolutePos(new BlockPos(5, 2, 5));
        player.moveTo(here.getX() + 0.5, here.getY(), here.getZ() + 0.5);
        BlockPos to = h.absolutePos(new BlockPos(15, 2, 15));
        try {
            BspCore.resetForTests();
            if (!ModList.get().isLoaded(BspCore.MODID)) throw new GameTestAssertException("BSP-Core is not loaded in the dev run");
            // the real BSP-Core: no projector here, so no ward
            Component real = BspCore.warpWardWhy(player, h.getLevel(), to);
            if (real != null) throw new GameTestAssertException("BSP-Core's Warp Ward stopped a move with no projector near: " + real.getString());

            Component kept = Component.literal("A Warp Ward keeps you out (stand-in)");
            BspCore.setWardCheckForTests((p, l, t) -> t.equals(to) && p == player ? kept : null);
            if (BspCore.warpWardWhy(player, h.getLevel(), to) != kept) throw new GameTestAssertException("BSP-Core's own words were not passed on");

            BspCore.setWardCheckForTests((p, l, t) -> {
                throw new NoClassDefFoundError("com/mrgregles/bsp_core/api/BspWarpWard");
            });
            if (!WARD_UNKNOWN.equals(key(BspCore.warpWardWhy(player, h.getLevel(), to)))) throw new GameTestAssertException("a missing api did not refuse the move");

            BspCore.setWardCheckForTests((p, l, t) -> {
                throw new IllegalStateException("stand-in failure");
            });
            if (!WARD_UNKNOWN.equals(key(BspCore.warpWardWhy(player, h.getLevel(), to)))) throw new GameTestAssertException("a failed check did not refuse the move");

            BspCore.setWardCheckForTests(null);
            BspCore.setAbsentForTests(true);
            if (!WARD_UNKNOWN.equals(key(BspCore.warpWardWhy(player, h.getLevel(), to)))) throw new GameTestAssertException("without BSP-Core the move was not refused");

            BspCore.resetForTests();
            if (BspCore.warpWardWhy(player, h.getLevel(), to) != null) throw new GameTestAssertException("after the reset the real BSP-Core was not asked");
        } finally {
            BspCore.resetForTests();
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "dbl_compat_inventorysync")
    public void without_bsp_inventorysync_nobody_is_syncing_and_a_failing_one_holds_everyone(GameTestHelper h) {
        UUID someone = UUID.randomUUID();
        try {
            BspInventorySync.resetForTests();
            boolean loaded = ModList.get().isLoaded(BspInventorySync.MODID);
            if (BspInventorySync.isPresent() != loaded) throw new GameTestAssertException("the adapter's presence does not match the mod list");
            // the dev run has no BSP-InventorySync (unless -PwithBsp); a stranger is never syncing either way
            if (BspInventorySync.isSyncing(someone)) throw new GameTestAssertException("a player with no data on the way counts as syncing");

            BspInventorySync.setAbsentForTests(true);
            if (BspInventorySync.isPresent() || BspInventorySync.isSyncing(someone)) throw new GameTestAssertException("without the mod a player counts as syncing");
            BspInventorySync.setAbsentForTests(false);

            BspInventorySync.setCheckForTests(id -> id.equals(someone));
            if (!BspInventorySync.isSyncing(someone) || BspInventorySync.isSyncing(UUID.randomUUID())) throw new GameTestAssertException("the mod's answer was not passed on");

            BspInventorySync.setCheckForTests(id -> {
                throw new NoSuchMethodError("isSyncing");
            });
            if (!BspInventorySync.isSyncing(someone)) throw new GameTestAssertException("an api this build does not know did not hold the player");

            BspInventorySync.setCheckForTests(id -> {
                throw new IllegalStateException("stand-in failure");
            });
            if (!BspInventorySync.isSyncing(someone)) throw new GameTestAssertException("a failed call did not hold the player");
        } finally {
            BspInventorySync.resetForTests();
        }
        if (BspInventorySync.isSyncing(someone)) throw new GameTestAssertException("after the reset the stand-in still answered");
        h.succeed();
    }
}
