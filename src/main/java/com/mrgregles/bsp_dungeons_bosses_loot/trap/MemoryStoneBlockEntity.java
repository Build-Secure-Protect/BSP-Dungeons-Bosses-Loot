package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.MemoryMark;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A Memory Stone's ticking part.
 * <ul>
 *   <li><b>Server:</b> every {@link MemoryStoneBlock#LOOK_TICKS} ticks (on its own tick, spread by its place), armed,
 *   with a player near, and only if it is one of its copy's own stones (D126), it marks the players within reach who
 *   stand inside the copy. The marks go to the copy index; nothing is kept here. A new mark sends a block event to the
 *   clients near.</li>
 *   <li><b>Client:</b> the block event's game time, from which client/MemoryStoneRenderer lights the crystal and spreads
 *   a ring of light over the floor.</li>
 * </ul>
 */
public class MemoryStoneBlockEntity extends BlockEntity {
    /** The block event sent when the stone marks a player. */
    public static final int EVENT_MARKED = 1;

    private int marksMade;
    /** The client's game time of the last mark it was told of, or a long time ago. */
    private long lastMarkTime = Long.MIN_VALUE / 2;

    public MemoryStoneBlockEntity(BlockPos pos, BlockState state) {
        super(TrapBlocks.MEMORY_STONE_BLOCK_ENTITY.get(), pos, state);
    }

    /** How many new marks this stone has made since it was loaded (the GameTests read it). */
    public int marksMade() {
        return marksMade;
    }

    public long lastMarkTime() {
        return lastMarkTime;
    }

    public static boolean looksAt(long gameTime, BlockPos pos) {
        return Math.floorMod(gameTime + Long.hashCode(pos.asLong()), (long) MemoryStoneBlock.LOOK_TICKS) == 0;
    }

    void serverTick(Level level, BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel server) || !TrapBlock.isArmed(state) || !looksAt(level.getGameTime(), pos)) return;
        if (!TrapNearby.playerNear(level, pos, MemoryStoneBlock.REACH + 1)) return;
        DungeonCopy copy = MemoryStoneBlock.ownCopy(server, pos);
        if (copy == null) return; // a stone a player set down: decoration (D126)
        CopyIndex index = CopyIndex.get(server);
        long now = level.getGameTime();
        Vec3 middle = Vec3.atCenterOf(pos);
        Direction facing = state.getValue(MemoryStoneBlock.FACING);
        double reach2 = MemoryStoneBlock.REACH * MemoryStoneBlock.REACH;
        boolean marked = false;
        for (Player player : TrapNearby.players(level, middle, MemoryStoneBlock.REACH)) {
            if (!MemoryStoneBlock.marks(player) || !copy.contains(player.blockPosition())) continue;
            MemoryMark old = index.markOf(copy.id(), player.getUUID(), now);
            boolean ours = old != null && old.stone().equals(pos);
            // still by the stone that marked them: that one keeps them, so two stones in reach never take turns
            if (old != null && !ours && Vec3.atCenterOf(old.stone()).distanceToSqr(player.position()) <= reach2) continue;
            if (ours && now - old.time() < MemoryStoneBlock.REFRESH_TICKS) continue;
            index.mark(copy.id(), player.getUUID(), new MemoryMark(pos, MemoryStoneBlock.arrival(pos, facing), now));
            if (!ours) {
                marked = true;
                marksMade++;
            }
        }
        if (marked) {
            level.blockEvent(pos, state.getBlock(), EVENT_MARKED, 0);
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0F, 0.7F);
        }
    }

    @Override
    public boolean triggerEvent(int id, int param) {
        if (id != EVENT_MARKED) return super.triggerEvent(id, param);
        if (level != null) lastMarkTime = level.getGameTime();
        return true;
    }

    /** The ring of light reaches the stone's reach. */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(MemoryStoneBlock.REACH + 0.5, 0.5, MemoryStoneBlock.REACH + 0.5);
    }
}
