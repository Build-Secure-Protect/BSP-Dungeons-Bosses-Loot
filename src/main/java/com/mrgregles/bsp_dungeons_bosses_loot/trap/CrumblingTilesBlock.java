package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Crumbling Tiles (Trap Blocks brief, section 3; the thin crust look, D109): a floor of thin crust over a short drop.
 * <ul>
 *   <li>A player standing on an armed tile starts it cracking ({@link #CRACKS} 1 to 3, drawn by the model, with grit and
 *   a creak). One second ({@link #CRACK_TICKS}) after the first touch it breaks, whether they are still on it or not.
 *   Mobs, items and players in creative or spectator mode do nothing.</li>
 *   <li>Every armed tile touching a cracking tile (the four sides, same level) starts cracking {@link #SPREAD_TICKS}
 *   later, so a patch goes as one (D123).</li>
 *   <li>A broken tile ({@link #BROKEN}) has no shape and is not drawn. Its rubble is a falling block of
 *   {@link TileRubbleBlock} that breaks to nothing where it lands: it never places a block and never drops an item.</li>
 *   <li>A broken tile reforms {@link #REFORM_TICKS} later, once nothing is in its space; while something is, it looks
 *   again every {@link #RETRY_TICKS}.</li>
 * </ul>
 * All of it runs on the level's scheduled block ticks, which run only in loaded, ticking chunks and wait while the
 * chunk is unloaded, so no tile reads, writes or loads a chunk that is not loaded. There is no block entity.
 */
public class CrumblingTilesBlock extends TrapBlock {
    public static final IntegerProperty CRACKS = IntegerProperty.create("cracks", 0, 3);
    public static final BooleanProperty BROKEN = BooleanProperty.create("broken");

    /** From the first touch to the break: 1 s (D114). */
    public static final int CRACK_TICKS = 20;
    /** From a tile starting to crack to the touching tiles starting: 0.25 s (D114, D123). */
    public static final int SPREAD_TICKS = 5;
    /** From the break to the reform: 60 s (D114). */
    public static final int REFORM_TICKS = 1200;
    /** How often a broken tile whose space is taken looks again. */
    public static final int RETRY_TICKS = 20;
    /** Ticks spent at crack stages 1 and 2; stage 3 lasts the rest of {@link #CRACK_TICKS}. */
    private static final int STAGE_TICKS = 7;

    public CrumblingTilesBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(CRACKS, 0).setValue(BROKEN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CRACKS, BROKEN);
    }

    public static boolean isBroken(BlockState state) {
        return state.getValue(BROKEN);
    }

    /** Whether {@code entity} can set a tile off: a player, not in creative or spectator mode. */
    public static boolean setsOff(Entity entity) {
        return entity instanceof Player player && !player.isCreative() && !player.isSpectator();
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        super.stepOn(level, pos, state, entity);
        if (!(level instanceof ServerLevel server) || !setsOff(entity)) return;
        if (!isArmed(state) || isBroken(state) || state.getValue(CRACKS) > 0) return;
        // a touching tile's crack is already on its way here: it starts this one
        if (server.getBlockTicks().hasScheduledTick(pos, this)) return;
        startCracking(server, pos, state);
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (isBroken(state)) {
            tryReform(level, pos, state);
            return;
        }
        if (!isArmed(state)) return;
        int cracks = state.getValue(CRACKS);
        if (cracks == 0) {
            startCracking(level, pos, state); // the spread from a touching tile
        } else if (cracks < 3) {
            level.setBlock(pos, state.setValue(CRACKS, cracks + 1), Block.UPDATE_CLIENTS);
            level.scheduleTick(pos, this, cracks == 1 ? STAGE_TICKS : CRACK_TICKS - 2 * STAGE_TICKS);
            crackEffects(level, pos, state, cracks + 1);
        } else {
            breakTile(level, pos, state);
        }
    }

    private void startCracking(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state.setValue(CRACKS, 1), Block.UPDATE_CLIENTS);
        level.scheduleTick(pos, this, STAGE_TICKS);
        crackEffects(level, pos, state, 1);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos next = pos.relative(side);
            if (!level.isLoaded(next)) continue;
            BlockState other = level.getBlockState(next);
            if (other.is(this) && isArmed(other) && !isBroken(other) && other.getValue(CRACKS) == 0
                    && !level.getBlockTicks().hasScheduledTick(next, this)) {
                level.scheduleTick(next, this, SPREAD_TICKS);
            }
        }
    }

    private void breakTile(ServerLevel level, BlockPos pos, BlockState state) {
        level.levelEvent(2001, pos, Block.getId(state)); // the break sound and crumbs
        // fall() empties the tile's space to start the falling block there; the broken tile goes straight back in
        FallingBlockEntity rubble = FallingBlockEntity.fall(level, pos, TrapBlocks.CRUMBLING_TILES_RUBBLE.get().defaultBlockState());
        rubble.dropItem = false;
        rubble.disableDrop(); // where it lands: no block placed, no item; TileRubbleBlock crumbles it
        level.setBlock(pos, state.setValue(CRACKS, 0).setValue(BROKEN, true), Block.UPDATE_ALL);
        level.scheduleTick(pos, this, REFORM_TICKS);
    }

    private void tryReform(ServerLevel level, BlockPos pos, BlockState state) {
        if (!level.isLoaded(pos)) return; // scheduled ticks run only in loaded chunks: kept as the rule says
        if (!level.getEntities((Entity) null, new AABB(pos), e -> !e.isSpectator()).isEmpty()) {
            level.scheduleTick(pos, this, RETRY_TICKS);
            return;
        }
        level.setBlock(pos, state.setValue(CRACKS, 0).setValue(BROKEN, false), Block.UPDATE_ALL);
        level.playSound(null, pos, SoundEvents.DEEPSLATE_TILES_PLACE, SoundSource.BLOCKS, 0.7F, 0.8F);
        level.sendParticles(ParticleTypes.ASH, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 8, 0.3, 0.05, 0.3, 0.0);
    }

    /** Grit trickling from under the crust and a creak, louder at each stage. */
    private static void crackEffects(ServerLevel level, BlockPos pos, BlockState state, int stage) {
        level.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, state), pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5,
                3 + stage * 2, 0.3, 0.0, 0.3, 0.0);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), pos.getX() + 0.5, pos.getY() + 1.02, pos.getZ() + 0.5,
                stage * 2, 0.3, 0.0, 0.3, 0.02);
        level.playSound(null, pos, SoundEvents.DEEPSLATE_TILES_HIT, SoundSource.BLOCKS, 0.5F + 0.2F * stage, 0.55F + 0.05F * stage);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return isBroken(state) ? RenderShape.INVISIBLE : RenderShape.MODEL;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return isBroken(state) ? Shapes.empty() : Shapes.block();
    }
}
