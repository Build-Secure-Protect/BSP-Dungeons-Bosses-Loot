package com.mrgregles.bsp_dungeons_bosses_loot.block;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Steps on Marked Tiles (D218): a player who counts ({@link MarkedTileBlock#counts}) standing on a floor tile at one of
 * its copy's puzzle spots is reported to the copy's rule <b>once, until they step off</b>.
 *
 * <p>Each player is looked at at the end of their own tick: the block they stand on is the game's own
 * ({@code getOnPos}, the block holding them up, which the server keeps from each move). A step is a player on the ground
 * on a floor tile they were not standing on. Stepping off is standing on the ground on any other block, or no longer
 * counting (another game mode, dead, gone, another dimension); a jump or a fall is neither, so a player who jumps on a
 * tile and lands on it again has not stepped off. A block over a tile (a slab, a carpet) is what holds a player up, so
 * the tile under it is not stepped on.
 *
 * <p>Cost: one look-up in memory per player per tick in a level that holds protected spots; the block under a player is
 * read only when it is a protected spot (its chunk is the one the player stands in, and is never loaded for this). Only
 * players stand in the table, only while on a tile, and the table forgets a player who logs out.
 */
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public final class MarkedTileSteps {
    /** Each player standing on a tile, and where. Server thread only. */
    private static final Map<Player, Standing> STANDING = new WeakHashMap<>();

    private record Standing(Level level, BlockPos pos) {
    }

    private MarkedTileSteps() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player) check(player);
    }

    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        STANDING.remove(event.getEntity());
    }

    /** Looks at where {@code player} stands, and reports a new step on a floor tile. */
    static void check(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return;
        Standing was = STANDING.get(player);
        if (was != null && (was.level() != level || player.isRemoved() || !MarkedTileBlock.counts(player))) {
            STANDING.remove(player);
            was = null;
        }
        if (was == null && CopyIndex.get(level).protectedCount() == 0) return;
        if (!MarkedTileBlock.counts(player) || !player.onGround()) return;
        BlockPos on = player.getOnPos();
        if (was != null) {
            if (was.pos().equals(on)) return;
            STANDING.remove(player);
        }
        if (!CopyIndex.get(level).isProtected(on) || !level.isLoaded(on) || !MarkedTileBlock.isFloor(level.getBlockState(on))) return;
        STANDING.put(player, new Standing(level, on.immutable()));
        PuzzleRules.report(level, player, on);
    }

    /** GameTests: whether {@code player} is held as standing on a tile. */
    public static boolean isStanding(Player player) {
        return STANDING.containsKey(player);
    }
}
