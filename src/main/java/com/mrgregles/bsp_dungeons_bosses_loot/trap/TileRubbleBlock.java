package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The rubble of a broken Crumbling Tile: only ever the block of a falling block (Trap Blocks brief, rule 6). The tile
 * starts it with its drop disabled and no item to drop, so where it lands it places nothing and drops nothing; this
 * block only plays the crumble there. It has no item and no loot table. If anything ever sets it as a block (a command),
 * it removes itself on the next tick.
 */
public class TileRubbleBlock extends Block implements Fallable {
    public TileRubbleBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    public void onBrokenAfterFall(Level level, BlockPos pos, FallingBlockEntity rubble) {
        if (!level.isClientSide) level.levelEvent(2001, pos, Block.getId(rubble.getBlockState()));
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        if (!level.isClientSide) level.scheduleTick(pos, this, 1);
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.removeBlock(pos, false);
    }
}
