package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Trap sand: what a Sealing Room fills with. A layered block like snow ({@link #LAYERS}, eighths of a block); whoever
 * stands in it is lifted onto it as it rises ({@link SealingRooms}), so it never buries anyone.
 * <ul>
 *   <li>It never becomes an item: no item, no loot table, nothing to silk touch, and pistons and Create cannot move it.</li>
 *   <li>It never stays as a block outside its room's rules: a scheduled tick {@link SealingRooms#HEAL_TICKS} apart
 *   crumbles it to nothing once its room has opened, outside every room, or above the sand's two blocks (set by a
 *   command, or left in a chunk that was unloaded while its room moved on).</li>
 * </ul>
 */
public class TrapSandBlock extends Block {
    public static final IntegerProperty LAYERS = IntegerProperty.create("layers", 1, 8);
    private static final VoxelShape[] SHAPES = new VoxelShape[9];

    static {
        for (int i = 1; i <= 8; i++) SHAPES[i] = Block.box(0, 0, 0, 16, i * 2, 16);
    }

    public TrapSandBlock(BlockBehaviour.Properties properties) {
        super(properties.pushReaction(PushReaction.BLOCK));
        registerDefaultState(stateDefinition.any().setValue(LAYERS, 1));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LAYERS);
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(LAYERS)];
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        return false;
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean isPathfindable(BlockState state, BlockGetter level, BlockPos pos, PathComputationType type) {
        return type == PathComputationType.LAND && state.getValue(LAYERS) < 5;
    }

    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        return ItemStack.EMPTY;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (!level.isClientSide && !old.is(this)) level.scheduleTick(pos, this, SealingRooms.HEAL_TICKS);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        int allowed = SealingRooms.sandAllowed(level, pos);
        if (allowed <= 0) {
            crumble(level, pos, state);
            return;
        }
        if (state.getValue(LAYERS) > allowed) level.setBlock(pos, state.setValue(LAYERS, allowed), SealingRooms.QUIET);
        level.scheduleTick(pos, this, SealingRooms.HEAL_TICKS);
    }

    /** Takes the sand at {@code pos} away with a puff of grains: no item, no block left. */
    public static void crumble(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), SealingRooms.QUIET);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), pos.getX() + 0.5, pos.getY() + state.getValue(LAYERS) / 16.0, pos.getZ() + 0.5,
                4, 0.3, 0.05, 0.3, 0.05);
    }
}
