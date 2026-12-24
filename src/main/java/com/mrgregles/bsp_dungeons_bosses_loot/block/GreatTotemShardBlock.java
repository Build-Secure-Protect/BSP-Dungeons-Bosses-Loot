package com.mrgregles.bsp_dungeons_bosses_loot.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.Map;

/**
 * The great shard (D214): a Totem Shard two blocks long. The base grows from its support; the tip is the next block out
 * along its facing (above it on a floor, below it on a ceiling, out from a wall). Set down only where the tip's block
 * is free and inside the world; either half gone takes the other with it, with no tool, so that half drops nothing.
 * <p>
 * <b>One item, whichever half is broken.</b> Only the base's loot can give the item (its loot table asks for
 * {@code part=base}). A player breaking the tip is given the base's loot instead, worked out with the tool in their
 * hand just before the tip goes, and only while the base is still there; the base then goes with no tool. So a tip
 * left on its own (by a command, or a machine that skips the game's updates) gives nothing, and asking the loot of
 * both halves gives one item between them.
 */
public class GreatTotemShardBlock extends TotemShardBlock {
    public enum Part implements StringRepresentable {
        BASE("base"), TIP("tip");

        private final String name;

        Part(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);

    private static final Map<Direction, VoxelShape> BASE_SHAPES = shapes(16, 3);
    private static final Map<Direction, VoxelShape> TIP_SHAPES = shapes(14, 4);

    public GreatTotemShardBlock(int motes, BlockBehaviour.Properties properties) {
        super(16, 3, motes, properties);
        registerDefaultState(defaultBlockState().setValue(PART, Part.BASE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(PART);
    }

    public static boolean isTip(BlockState state) {
        return state.getValue(PART) == Part.TIP;
    }

    /** Where the other half of the shard at {@code pos} is. */
    public static BlockPos otherHalf(BlockPos pos, BlockState state) {
        Direction facing = state.getValue(FACING);
        return isTip(state) ? pos.relative(facing.getOpposite()) : pos.relative(facing);
    }

    /** Whether {@code other} is the matching other half of {@code state}: this block, the other part, the same facing. */
    private boolean matches(BlockState state, BlockState other) {
        return other.is(this) && other.getValue(PART) != state.getValue(PART) && other.getValue(FACING) == state.getValue(FACING);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return (isTip(state) ? TIP_SHAPES : BASE_SHAPES).get(state.getValue(FACING));
    }

    /** The base needs a sturdy support; the tip needs its base. */
    @Override
    @SuppressWarnings("deprecation")
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        if (!isTip(state)) return super.canSurvive(state, level, pos);
        return matches(state, level.getBlockState(otherHalf(pos, state)));
    }

    /** Refused (no block, the item kept) unless the tip's block, the next one out, is free and inside the world. */
    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState base = super.getStateForPlacement(context);
        if (base == null) return null;
        BlockPos tip = context.getClickedPos().relative(base.getValue(FACING));
        Level level = context.getLevel();
        if (level.isOutsideBuildHeight(tip) || !level.getBlockState(tip).canBeReplaced(context)) return null;
        return base.setValue(PART, Part.BASE);
    }

    /** The tip follows the base, as a door's top follows its foot. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!state.is(this) || isTip(state)) return;
        BlockPos tip = otherHalf(pos, state);
        level.setBlock(tip, state.setValue(PART, Part.TIP).setValue(WATERLOGGED, level.getFluidState(tip).getType() == Fluids.WATER), Block.UPDATE_ALL);
    }

    /** A half whose other half is gone goes too, with no tool (nothing drops); the base also goes with its support. */
    @Override
    @SuppressWarnings("deprecation")
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        Direction facing = state.getValue(FACING);
        Direction towardOther = isTip(state) ? facing.getOpposite() : facing;
        if (direction == towardOther && !matches(state, neighbour)) {
            if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
            return Blocks.AIR.defaultBlockState();
        }
        if (isTip(state)) {
            // the tip has no support of its own: only the base's side matters, handled above
            if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
            return state;
        }
        return super.updateShape(state, direction, neighbour, level, pos, neighbourPos);
    }

    /**
     * A player breaking the tip gets the base's loot (worked out here, while the base is still there), so either half
     * gives the one item. Creative players get nothing, as everywhere.
     */
    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (level instanceof ServerLevel server && isTip(state) && !player.isCreative()) {
            BlockPos basePos = otherHalf(pos, state);
            BlockState base = server.getBlockState(basePos);
            if (matches(state, base)) {
                ItemStack tool = player.getMainHandItem();
                for (ItemStack drop : Block.getDrops(base, server, pos, null, player, tool)) Block.popResource(server, pos, drop);
            }
        }
        super.playerWillDestroy(level, pos, state, player);
    }
}
