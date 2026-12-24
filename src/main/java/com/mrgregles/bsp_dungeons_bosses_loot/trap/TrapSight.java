package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.Set;

/**
 * A trap's line of sight (Trap Blocks brief, rule 5): a block raycast that never loads a chunk.
 *
 * <p>It walks the blocks the line crosses, as vanilla's raycast does, and a block hides the far end when its collision
 * shape crosses the line (grass and open doors do not), unless the trap sees through it (a tag the trap names, such as
 * the Watcher Statue's glass and leaves). Each block is read only from a chunk that is already fully loaded
 * ({@code getChunkNow}, which never loads or waits); the first position whose chunk is not loaded ends the ray as hidden.
 * The trap's own blocks are passed over.
 */
public final class TrapSight {
    private TrapSight() {
    }

    /**
     * Whether nothing stands between {@code from} and {@code to}, passing over {@code ignore} and any block in
     * {@code seeThrough} (none if null). False as soon as the line reaches a chunk that is not loaded.
     */
    public static boolean clear(Level level, Vec3 from, Vec3 to, Set<BlockPos> ignore, @Nullable TagKey<Block> seeThrough) {
        if (from.distanceToSqr(to) < 1.0E-7) return true;
        Boolean hidden = BlockGetter.traverseBlocks(from, to, null, (nothing, pos) -> {
            if (ignore.contains(pos)) return null;
            LevelChunk chunk = level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
            if (chunk == null) return Boolean.TRUE;
            if (level.isOutsideBuildHeight(pos)) return null;
            BlockState state = chunk.getBlockState(pos);
            if (state.isAir() || (seeThrough != null && state.is(seeThrough))) return null;
            VoxelShape shape = state.getCollisionShape(level, pos, CollisionContext.empty());
            return !shape.isEmpty() && shape.clip(from, to, pos) != null ? Boolean.TRUE : null;
        }, nothing -> Boolean.FALSE);
        return !hidden;
    }
}
