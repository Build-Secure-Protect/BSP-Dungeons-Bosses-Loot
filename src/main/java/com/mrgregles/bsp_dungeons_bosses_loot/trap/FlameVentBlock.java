package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;

/**
 * Flame Vents (Trap Blocks brief, section 7; the iron grate look, D113): floor vents that burst fire on a beat.
 * <ul>
 *   <li>The beat is the world's clock: every vent belongs to one of {@link #GROUPS} groups by {@code (x + z) mod 3}, and
 *   group g burns for {@link #BURN_TICKS} out of every {@link #PERIOD_TICKS}, starting {@code g} seconds into the
 *   period. The server and every client work it out from the game time alone, with no packet.</li>
 *   <li>The coals glow for {@link #WARN_TICKS} before each burst (client/FlameVentRenderer) and the vent hisses; the flame
 *   column is particles.</li>
 *   <li>A living thing in the column ({@link #FLAME_HEIGHT} blocks over the vent, less where a block stands in it) takes
 *   vanilla's fire damage ({@code inFire}, 1 a hit, as in a fire block) and is set alight for {@link #ALIGHT_SECONDS}.
 *   Vanilla's rules apply: fire resistance and fire-immune mobs are spared. Items, experience orbs and players in
 *   creative or spectator mode are left alone, so loot dropped on the vents never burns.</li>
 *   <li>The flames never light, place or change a block.</li>
 * </ul>
 * Only an armed vent burns or shows a flame. Its block entity ({@link FlameVentBlockEntity}) does the server's work
 * only during a burst with a player within {@link #PLAYER_NEAR} blocks.
 */
public class FlameVentBlock extends TrapBlock implements EntityBlock {
    public static final int GROUPS = 3;
    /** One beat: 1 s on, 2 s off (D114). */
    public static final int PERIOD_TICKS = 60;
    public static final int BURN_TICKS = 20;
    /** The groups are a second apart. */
    public static final int GROUP_STEP_TICKS = 20;
    /** The coals glow half a second before a burst. */
    public static final int WARN_TICKS = 10;
    public static final int FLAME_HEIGHT = 2;
    public static final int ALIGHT_SECONDS = 3;
    /** The fire damage of one hit, as a fire block deals; the hurt cooldown makes it one hit each half second. */
    public static final float FIRE_DAMAGE = 1.0F;
    public static final double PLAYER_NEAR = 16.0;
    /** The column is a little narrower than the block, so brushing its edge from the next block does not count. */
    private static final double INSET = 1.0 / 16.0;

    public FlameVentBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    /** The vent's group, 0 to 2. */
    public static int group(BlockPos pos) {
        return Math.floorMod(pos.getX() + pos.getZ(), GROUPS);
    }

    /** Where in its beat the vent at {@code pos} stands at {@code gameTime}: 0 to {@link #PERIOD_TICKS} - 1, burning below {@link #BURN_TICKS}. */
    public static int phase(long gameTime, BlockPos pos) {
        return (int) Math.floorMod(gameTime - (long) group(pos) * GROUP_STEP_TICKS, (long) PERIOD_TICKS);
    }

    public static boolean isBurning(long gameTime, BlockPos pos) {
        return phase(gameTime, pos) < BURN_TICKS;
    }

    /** Whether the coals give their warning: the last {@link #WARN_TICKS} before a burst. */
    public static boolean isWarning(long gameTime, BlockPos pos) {
        return phase(gameTime, pos) >= PERIOD_TICKS - WARN_TICKS;
    }

    /** How brightly the coals glow, 0 to 1: rising through the warning, full while burning, fading just after. */
    public static float glow(long gameTime, float partialTick, BlockPos pos) {
        float p = phase(gameTime, pos) + partialTick;
        if (p >= PERIOD_TICKS - WARN_TICKS) return (p - (PERIOD_TICKS - WARN_TICKS)) / WARN_TICKS;
        if (p < BURN_TICKS) return 1.0F;
        if (p < BURN_TICKS + 6) return 1.0F - (p - BURN_TICKS) / 6.0F;
        return 0.0F;
    }

    /** How high the flame stands over the vent: up to {@link #FLAME_HEIGHT}, stopped by the first block with a shape. */
    public static int flameHeight(BlockGetter level, BlockPos pos) {
        for (int i = 1; i <= FLAME_HEIGHT; i++) {
            BlockPos at = pos.above(i);
            if (!level.getBlockState(at).getCollisionShape(level, at).isEmpty()) return i - 1;
        }
        return FLAME_HEIGHT;
    }

    /** The space the flame fills over the vent at {@code pos}. */
    public static AABB column(BlockPos pos, int height) {
        return new AABB(pos.getX() + INSET, pos.getY() + 1, pos.getZ() + INSET, pos.getX() + 1 - INSET, pos.getY() + 1 + height, pos.getZ() + 1 - INSET);
    }

    /** Whether the flames take hold of {@code entity}: living things, not players in creative or spectator mode. */
    public static boolean burns(Entity entity) {
        if (!(entity instanceof LivingEntity living) || !living.isAlive()) return false;
        return !(entity instanceof Player player && (player.isCreative() || player.isSpectator()));
    }

    /** One tick in the flame, as a fire block deals it. */
    public static void burn(Level level, LivingEntity entity) {
        if (!entity.fireImmune()) entity.setSecondsOnFire(ALIGHT_SECONDS);
        entity.hurt(level.damageSources().inFire(), FIRE_DAMAGE);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FlameVentBlockEntity(pos, state);
    }

    @Override
    @Nullable
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != TrapBlocks.FLAME_VENTS_BLOCK_ENTITY.get()) return null;
        return (BlockEntityTicker<T>) (BlockEntityTicker<FlameVentBlockEntity>) (l, pos, s, vent) -> FlameVentBlockEntity.tick(l, pos, s);
    }
}
