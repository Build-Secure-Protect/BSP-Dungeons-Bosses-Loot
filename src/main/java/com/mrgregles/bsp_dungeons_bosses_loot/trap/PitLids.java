package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.PitLid;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * A pit's lid opens while its plate is pressed (D479). The Carvers' Deep's pits lie in corridors three wide, under a lid
 * of three by three trapdoors with a stone pressure plate two blocks before it. Vanilla wiring cannot open the lid's
 * middle trapdoor, so in a registered copy the server does what the wiring would: when a pit's plate (the copy records
 * each pit it rolled, {@link PitLid}) changes, every trapdoor of its lid opens while the plate gives a signal and shuts
 * when it stops (a stone plate lets go about a second after nothing stands on it). A plate taken away shuts the lid.
 *
 * <p>A plate tells its neighbours whenever its power changes ({@code Level.updateNeighborsAt}), which Forge reports as a
 * {@link BlockEvent.NeighborNotifyEvent}; only a known pit's plate is acted on, looked up in the copy index's memory.
 * Only trapdoors whose chunk is loaded are moved (none is loaded for it); a cell that no longer holds a trapdoor (taken
 * or replaced by a player) is left as it is. The trapdoors are opened as a hand opens one, with no power of their own,
 * so a neighbour's update never shuts them early.
 */
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public final class PitLids {
    private PitLids() {
    }

    @SubscribeEvent
    public static void onNeighborNotify(BlockEvent.NeighborNotifyEvent event) {
        if (event.getLevel() instanceof ServerLevel level) plateChanged(level, event.getPos(), event.getState());
    }

    /**
     * The block at {@code pos} is now {@code state}: if it is a known pit's plate, its lid is opened or shut to match.
     * Returns whether any trapdoor moved.
     */
    public static boolean plateChanged(ServerLevel level, BlockPos pos, BlockState state) {
        PitLid pit = CopyIndex.get(level).pitAt(pos);
        if (pit == null) return false;
        boolean pressed = state.getBlock() instanceof BasePressurePlateBlock && state.getSignal(level, pos, Direction.UP) > 0;
        return setOpen(level, pit, pressed);
    }

    /** Opens or shuts every loaded trapdoor of the pit's lid. Returns whether any moved. */
    public static boolean setOpen(ServerLevel level, PitLid pit, boolean open) {
        BlockPos moved = null;
        for (BlockPos p : pit.lid()) {
            if (!level.isLoaded(p)) continue;
            BlockState s = level.getBlockState(p);
            if (!(s.getBlock() instanceof TrapDoorBlock) || s.getValue(TrapDoorBlock.OPEN) == open) continue;
            level.setBlock(p, s.setValue(TrapDoorBlock.OPEN, open), Block.UPDATE_ALL);
            moved = p;
        }
        if (moved == null) return false;
        level.playSound(null, moved, open ? SoundEvents.WOODEN_TRAPDOOR_OPEN : SoundEvents.WOODEN_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 1.0F, 0.9F);
        level.gameEvent(null, open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, moved);
        return true;
    }
}
