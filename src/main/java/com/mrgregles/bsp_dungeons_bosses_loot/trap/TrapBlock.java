package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;

import javax.annotation.Nullable;
import java.util.List;

/**
 * What every trap block shares (Trap Blocks brief, rules 1 to 3):
 * <ul>
 *   <li>a hidden {@link #ARMED} state, drawn the same either way. Only an armed trap works. The dungeon generator places
 *   them armed; one a player sets down is armed only inside a dungeon copy's bounds and never inside an arena copy
 *   (D115, D129), as the level's {@link CopyIndex} says at the moment of placing;</li>
 *   <li>no piston or contraption moves one: {@link PushReaction#BLOCK} here, and the {@code create:non_movable} tag in the
 *   data (tools/gen_trap_assets.py);</li>
 *   <li>its loot table drops the block, unarmed, only to a silk-touch tool; without it, and to explosions, nothing (D66);</li>
 *   <li>a second hidden state, {@link #RESTORED}: a trap its copy put back when the boss returned (D116) drops nothing at
 *   all, so each trap spot gives its item once (D125). Only the return writes it ({@code TrapReturns}).</li>
 * </ul>
 * The item never carries either state: a trap set down from an item is armed by where it is set, whatever the item says,
 * and is never a restored one.
 */
public class TrapBlock extends Block {
    public static final BooleanProperty ARMED = BooleanProperty.create("armed");
    /** Put back by its copy when the boss returned (D116): drops nothing, even to silk touch (D125). */
    public static final BooleanProperty RESTORED = BooleanProperty.create("restored");

    public TrapBlock(BlockBehaviour.Properties properties) {
        super(properties.pushReaction(PushReaction.BLOCK));
        registerDefaultState(stateDefinition.any().setValue(ARMED, false).setValue(RESTORED, false));
    }

    public static boolean isArmed(BlockState state) {
        return state.getBlock() instanceof TrapBlock && state.getValue(ARMED);
    }

    /** Whether a trap a player sets down at {@code pos} is armed. On a client it is not: the server's answer follows. */
    /** Whether {@code state} is a trap its copy put back when the boss returned (D116), which drops nothing (D125). */
    public static boolean isRestored(BlockState state) {
        return state.getBlock() instanceof TrapBlock && state.getValue(RESTORED);
    }

    public static boolean armsWhenPlaced(Level level, BlockPos pos) {
        return level instanceof ServerLevel server && CopyIndex.get(server).armsPlayerPlacedTrap(pos);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ARMED, RESTORED);
    }

    /** The state a trap is set down in before it is armed or not: the facing and the like. Subclasses add their own here. */
    @Nullable
    protected BlockState placementState(BlockPlaceContext context) {
        return defaultBlockState();
    }

    @Override
    @Nullable
    public final BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = placementState(context);
        return state == null ? null : state.setValue(ARMED, armsWhenPlaced(context.getLevel(), context.getClickedPos()));
    }

    /**
     * The state a trap set down from an item rests in, whatever the item's block state tag said: the base keeps every
     * state but {@link #ARMED}. A trap whose other states mean it is at work (a door shut, a lever lit) puts them back here.
     */
    protected BlockState restingState(BlockState state) {
        return state;
    }

    /**
     * A trap its copy put back drops nothing, whatever the tool or the loot table says (D125): each spot's item comes
     * once, from the trap the dungeon first placed. Every other trap drops as its loot table says.
     */
    @Override
    @SuppressWarnings("deprecation")
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        if (state.getValue(RESTORED)) return List.of();
        return super.getDrops(state, params);
    }

    /** Runs after the item's own block state tag is applied, so a tag that says "armed" (or shut, or lit) changes nothing. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide || state.getBlock() != this) return;
        BlockState want = restingState(state).setValue(ARMED, armsWhenPlaced(level, pos)).setValue(RESTORED, false);
        if (want != state) level.setBlock(pos, want, Block.UPDATE_ALL);
    }
}
