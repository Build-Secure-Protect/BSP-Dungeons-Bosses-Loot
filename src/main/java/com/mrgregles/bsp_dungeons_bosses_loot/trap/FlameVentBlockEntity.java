package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A Flame Vent's ticking part. It holds no data: everything follows from the game time and the vent's place.
 * <ul>
 *   <li>Server: during its group's burst, and only with a player within {@link FlameVentBlock#PLAYER_NEAR}, it burns
 *   what stands in the column. The entity query is a box search, which loads nothing; the column is the block straight
 *   above, which is in the vent's own loaded chunk.</li>
 *   <li>Client: the hiss before a burst, the roar as it starts, and the flame column's particles, with the local player
 *   within 48 blocks.</li>
 * </ul>
 * An unarmed vent does neither.
 */
public class FlameVentBlockEntity extends BlockEntity {
    private static final double SEEN_FROM = 48.0;

    public FlameVentBlockEntity(BlockPos pos, BlockState state) {
        super(TrapBlocks.FLAME_VENTS_BLOCK_ENTITY.get(), pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state) {
        if (!TrapBlock.isArmed(state)) return;
        int phase = FlameVentBlock.phase(level.getGameTime(), pos);
        if (level.isClientSide) {
            effects(level, pos, phase);
            return;
        }
        if (phase >= FlameVentBlock.BURN_TICKS) return;
        if (!TrapNearby.playerNear(level, pos, FlameVentBlock.PLAYER_NEAR)) return;
        int height = FlameVentBlock.flameHeight(level, pos);
        if (height == 0) return;
        for (Entity entity : level.getEntities((Entity) null, FlameVentBlock.column(pos, height), FlameVentBlock::burns)) {
            FlameVentBlock.burn(level, (LivingEntity) entity);
        }
    }

    private static void effects(Level level, BlockPos pos, int phase) {
        double x = pos.getX() + 0.5, y = pos.getY(), z = pos.getZ() + 0.5;
        if (!level.hasNearbyAlivePlayer(x, y, z, SEEN_FROM)) return;
        RandomSource r = level.random;
        if (phase >= FlameVentBlock.PERIOD_TICKS - FlameVentBlock.WARN_TICKS) {
            if (phase == FlameVentBlock.PERIOD_TICKS - FlameVentBlock.WARN_TICKS) {
                level.playLocalSound(x, y + 1, z, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.25F, 1.6F + r.nextFloat() * 0.2F, false);
            }
            if (r.nextInt(3) == 0) level.addParticle(ParticleTypes.SMALL_FLAME, x + (r.nextDouble() - 0.5) * 0.5, y + 0.85, z + (r.nextDouble() - 0.5) * 0.5, 0.0, 0.01, 0.0);
            return;
        }
        if (phase >= FlameVentBlock.BURN_TICKS) return;
        int height = FlameVentBlock.flameHeight(level, pos);
        if (height == 0) {
            // a block over the grate chokes the flame: smoke only
            if (r.nextInt(4) == 0) level.addParticle(ParticleTypes.SMOKE, x + (r.nextDouble() - 0.5) * 0.5, y + 0.95, z + (r.nextDouble() - 0.5) * 0.5, 0.0, 0.0, 0.0);
            return;
        }
        if (phase == 0) {
            level.playLocalSound(x, y + 1, z, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.6F, 0.7F + r.nextFloat() * 0.2F, false);
        } else if (phase % 8 == 4) {
            level.playLocalSound(x, y + 1, z, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 0.7F, 0.8F + r.nextFloat() * 0.3F, false);
        }
        // the column: flames rising from the grate, about as high as the flame stands
        double lift = 0.04 + 0.05 * height;
        for (int i = 0; i < 4; i++) {
            level.addParticle(ParticleTypes.FLAME, x + (r.nextDouble() - 0.5) * 0.55, y + 0.95 + r.nextDouble() * 0.2, z + (r.nextDouble() - 0.5) * 0.55,
                    (r.nextDouble() - 0.5) * 0.02, lift + r.nextDouble() * 0.04, (r.nextDouble() - 0.5) * 0.02);
        }
        if (r.nextInt(3) == 0) level.addParticle(ParticleTypes.LAVA, x, y + 1.0, z, 0.0, 0.0, 0.0);
        if (phase % 4 == 0) level.addParticle(ParticleTypes.LARGE_SMOKE, x + (r.nextDouble() - 0.5) * 0.3, y + 1.0 + height, z + (r.nextDouble() - 0.5) * 0.3, 0.0, 0.03, 0.0);
    }
}
