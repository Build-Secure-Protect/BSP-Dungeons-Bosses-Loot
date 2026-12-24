package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

import javax.annotation.Nullable;

/**
 * A Sealing Room's sand spout (the shard-sealed doors look, D112): a ceiling block whose four tiles crack open and pour
 * sand while the room fills ({@link #POURING}). The sand itself is laid by {@link SealingRooms}; the spout is the look
 * (client/SandSpoutRenderer: the tiles and the stream) and the stream that hurts whoever stands under it.
 */
public class SandSpoutBlock extends TrapBlock implements EntityBlock {
    public static final BooleanProperty POURING = BooleanProperty.create("pouring");

    public SandSpoutBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(POURING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(POURING);
    }

    @Override
    protected BlockState restingState(BlockState state) {
        return state.setValue(POURING, false);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (!level.isClientSide && state.getValue(POURING)) level.scheduleTick(pos, this, SealingRooms.HEAL_TICKS);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (SealingRooms.heal(level, pos, state)) level.scheduleTick(pos, this, SealingRooms.HEAL_TICKS);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SandSpoutBlockEntity(pos, state);
    }

    /** The client's tick only: the tiles' swing and the stream's grains. The server has nothing to tick here. */
    @Override
    @Nullable
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (!level.isClientSide || type != TrapBlocks.SAND_SPOUT_BLOCK_ENTITY.get()) return null;
        return (BlockEntityTicker<T>) (BlockEntityTicker<SandSpoutBlockEntity>) (l, pos, s, spout) -> spout.clientTick(l, pos, s);
    }
}
