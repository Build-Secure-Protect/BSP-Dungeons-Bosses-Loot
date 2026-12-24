package com.mrgregles.bsp_dungeons_bosses_loot.block;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * A hand on a free spot of a puzzle (D278): an empty spot has no block to click, so a player holding a lifted Puzzle
 * Piece clicks the block it rests on (or beside it) and the spot is the space in front of the face clicked; or clicks a
 * block that fills the spot itself. That spot, when it is a puzzle spot of a working copy (no arena copy) holding no
 * piece and no Marked Tile, is reported to the copy's puzzle rule as the hand ({@link PuzzleRules#report}), and the click
 * goes no further (no block's use, no item's use). A player holding no lifted piece clicks as anywhere else.
 *
 * <p>A sneaking hand on a cut stone reaches the stone whatever the hand holds (D420: it sets a lifted stone down), where
 * vanilla would skip a block's use for a sneaking player holding an item.
 */
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public final class PuzzlePieceHands {
    private PuzzlePieceHands() {
    }

    @SubscribeEvent
    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level) || event.getHand() != InteractionHand.MAIN_HAND) return;
        Player player = event.getEntity();
        if (!MarkedTileBlock.counts(player)) return;
        BlockState clicked = level.isLoaded(event.getPos()) ? level.getBlockState(event.getPos()) : null;
        if (player.isSecondaryUseActive() && clicked != null && clicked.getBlock() instanceof PuzzlePieceBlock
                && clicked.getValue(PuzzlePieceBlock.KIND) == PuzzlePieceBlock.Kind.CUT) {
            event.setUseBlock(Event.Result.ALLOW);
            return;
        }
        if (PuzzlePieceBlock.held(level, player) == null) return;
        BlockPos spot = spot(level, event.getPos(), event.getFace() == null ? null : event.getPos().relative(event.getFace()));
        if (spot == null) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        PuzzleRules.report(level, player, spot);
    }

    /**
     * The spot a click names: the space in front of the face clicked, if it is an empty puzzle spot (no piece, no tile)
     * of a working copy; else the block clicked, if it stands at such a spot (something fills it); else null.
     */
    @Nullable
    static BlockPos spot(ServerLevel level, BlockPos clicked, @Nullable BlockPos front) {
        if (front != null && emptySpot(level, front)) return front;
        return emptySpot(level, clicked) ? clicked : null;
    }

    private static boolean emptySpot(ServerLevel level, BlockPos pos) {
        DungeonCopy copy = CopyIndex.get(level).protectedCopy(pos);
        if (copy == null || copy.arena() || !copy.parts().isPuzzleSpot(pos) || PuzzleRules.rule(copy.parts().puzzle()) == null) return false;
        if (!level.isLoaded(pos)) return false;
        BlockState s = level.getBlockState(pos);
        // the puzzle set's own blocks answer a hand themselves
        return !(s.getBlock() instanceof PuzzlePieceBlock) && !(s.getBlock() instanceof MarkedTileBlock)
                && !(s.getBlock() instanceof PuzzleLeverBlock) && !(s.getBlock() instanceof TurningPlinthBlock);
    }
}
