package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * A Sealing Room's plate (the shard-sealed doors look, D112): a floor block whose mosaic tile sinks while the room is in
 * its cycle ({@link #PRESSED}). A player standing on it seals the room ({@link SealingRooms#press}); mobs, items, arrows
 * and redstone do nothing, and so does a plate that is not one of a room's own (D127).
 */
public class SealingPlateBlock extends TrapBlock {
    public static final BooleanProperty PRESSED = BooleanProperty.create("pressed");

    public SealingPlateBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(PRESSED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(PRESSED);
    }

    @Override
    protected BlockState restingState(BlockState state) {
        return state.setValue(PRESSED, false);
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        super.stepOn(level, pos, state, entity);
        if (level instanceof ServerLevel server && entity instanceof Player player && !state.getValue(PRESSED)) {
            SealingRooms.press(server, pos, state, player);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (!level.isClientSide && state.getValue(PRESSED)) level.scheduleTick(pos, this, SealingRooms.HEAL_TICKS);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (SealingRooms.heal(level, pos, state)) level.scheduleTick(pos, this, SealingRooms.HEAL_TICKS);
    }
}
