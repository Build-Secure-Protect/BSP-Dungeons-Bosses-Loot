package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * A sand spout's block entity, on the client only: how far its tiles hang open (easing toward the state's
 * {@link SandSpoutBlock#POURING}), where the stream lands (the first block under it that is not air: the sand's top), and
 * the grains and dust of the stream, with a player within {@link #NEAR}. Nothing is saved.
 */
public class SandSpoutBlockEntity extends BlockEntity {
    /** The tiles swing open or shut over about 7 ticks. */
    private static final float SWING = 0.15F;
    private static final double NEAR = 48;
    /** The farthest the stream falls. */
    public static final int MAX_FALL = 8;

    public float open, openO;
    /** Where the stream lands, in blocks below the spout's underside. */
    private float fall = 4;

    public SandSpoutBlockEntity(BlockPos pos, BlockState state) {
        super(TrapBlocks.SAND_SPOUT_BLOCK_ENTITY.get(), pos, state);
    }

    public float fall() {
        return fall;
    }

    void clientTick(Level level, BlockPos pos, BlockState state) {
        boolean pouring = TrapBlock.isArmed(state) && state.getValue(SandSpoutBlock.POURING);
        openO = open;
        open = pouring ? Math.min(1, open + SWING) : Math.max(0, open - SWING);
        if (open <= 0 && openO <= 0) return;
        if (level.getGameTime() % 5 == 0) fall = landing(level, pos);
        if (!pouring || !level.hasNearbyAlivePlayer(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, NEAR)) return;
        BlockState sand = TrapBlocks.TRAP_SAND.get().defaultBlockState();
        double x = pos.getX() + 0.5, z = pos.getZ() + 0.5, bottom = pos.getY() - fall;
        for (int i = 0; i < 2; i++) {
            level.addParticle(new BlockParticleOption(ParticleTypes.FALLING_DUST, sand), x + (level.random.nextDouble() - 0.5) * 0.3,
                    pos.getY() - 0.05, z + (level.random.nextDouble() - 0.5) * 0.3, 0, 0, 0);
        }
        if (level.random.nextInt(2) == 0) {
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, sand), x + (level.random.nextDouble() - 0.5) * 0.5, bottom + 0.05,
                    z + (level.random.nextDouble() - 0.5) * 0.5, (level.random.nextDouble() - 0.5) * 0.2, 0.15, (level.random.nextDouble() - 0.5) * 0.2);
        }
    }

    /** The distance from the spout's underside down to the first thing that is not air, at most {@link #MAX_FALL}. */
    private static float landing(Level level, BlockPos pos) {
        BlockPos.MutableBlockPos p = pos.mutable();
        for (int d = 1; d <= MAX_FALL; d++) {
            p.move(0, -1, 0);
            if (!level.isLoaded(p)) return d - 1;
            BlockState s = level.getBlockState(p);
            if (s.isAir()) continue;
            double top = s.getCollisionShape(level, p).isEmpty() ? 0 : s.getCollisionShape(level, p).max(net.minecraft.core.Direction.Axis.Y);
            return (float) (d - top);
        }
        return MAX_FALL;
    }

    /** The stream reaches down to the floor. */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).expandTowards(0, -MAX_FALL, 0);
    }
}
