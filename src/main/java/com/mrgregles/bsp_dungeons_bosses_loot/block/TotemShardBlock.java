package com.mrgregles.bsp_dungeons_bosses_loot.block;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * A Totem Shard (New Blocks brief, section 4; the riven crystal look, D205): a shard of the Great Totem, decoration only
 * (D201). It grows out of the block it is set on, facing away from it (floor, wall or ceiling, D214), and needs that face
 * to be sturdy; when its support goes, it breaks to nothing.
 * <ul>
 *   <li>Light by shape (D219): the cluster 7, the spike 10, the great shard 13 ({@link DungeonBlocks}).</li>
 *   <li>Mined as amethyst (1.5) with a pickaxe. Its loot table (tools/gen_new_block_assets.py) gives the block itself
 *   to a silk-touch pickaxe only (D132's rule); any other tool, a hand, an explosion or a piston gives nothing.
 *   {@code PushReaction.DESTROY}, as amethyst; Create's contraptions never pick one up ({@code create:non_movable}).</li>
 *   <li>Never crafted, no behaviour and no copy rule: it is the same anywhere (rule 3 of the brief).</li>
 *   <li>Waterlogs as an amethyst cluster does.</li>
 * </ul>
 * The model has no block entity; the motes rising from it are client particles ({@link #animateTick}).
 */
public class TotemShardBlock extends Block implements SimpleWaterloggedBlock {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    /** The motes' colour: the pale violet of the shard's glow. */
    private static final DustParticleOptions MOTE = new DustParticleOptions(new Vector3f(0.90F, 0.77F, 1.0F), 0.55F);

    private final Map<Direction, VoxelShape> shapes;
    private final int motes;

    /**
     * @param height how far the shard stands out from its support, in sixteenths
     * @param inset  how far its outline keeps in from the block's sides, in sixteenths
     * @param motes  one in how many of its display ticks gives a mote (0: none)
     */
    public TotemShardBlock(int height, int inset, int motes, BlockBehaviour.Properties properties) {
        super(properties);
        this.shapes = shapes(height, inset);
        this.motes = motes;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.UP).setValue(WATERLOGGED, false));
    }

    /** The outline of a shard standing {@code height} out from the face it grows on, {@code inset} in from the sides. */
    static Map<Direction, VoxelShape> shapes(double height, double inset) {
        double a = inset, b = 16 - inset;
        Map<Direction, VoxelShape> out = new EnumMap<>(Direction.class);
        out.put(Direction.UP, Block.box(a, 0, a, b, height, b));
        out.put(Direction.DOWN, Block.box(a, 16 - height, a, b, 16, b));
        out.put(Direction.NORTH, Block.box(a, a, 16 - height, b, b, 16));
        out.put(Direction.SOUTH, Block.box(a, a, 0, b, b, height));
        out.put(Direction.EAST, Block.box(0, a, a, height, b, b));
        out.put(Direction.WEST, Block.box(16 - height, a, a, 16, b, b));
        return out;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, WATERLOGGED);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.get(state.getValue(FACING));
    }

    /** The block a shard grows from: behind it, against its facing. */
    public static BlockPos supportOf(BlockPos pos, BlockState state) {
        return pos.relative(state.getValue(FACING).getOpposite());
    }

    /** It stands only on a sturdy face of the block behind it. */
    @Override
    @SuppressWarnings("deprecation")
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        BlockPos support = pos.relative(facing.getOpposite());
        return level.getBlockState(support).isFaceSturdy(level, support, facing);
    }

    /**
     * Set on the face clicked, growing away from it; refused (no block, the item kept) where that face is not sturdy.
     * Its waterlogging follows the water already there.
     */
    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState().setValue(FACING, context.getClickedFace())
                .setValue(WATERLOGGED, context.getLevel().getFluidState(context.getClickedPos()).getType() == Fluids.WATER);
        return state.canSurvive(context.getLevel(), context.getClickedPos()) ? state : null;
    }

    /**
     * A shard whose support is gone becomes air. The game then breaks it with no tool (Block.updateOrDestroy), so the
     * silk-touch loot table gives nothing.
     */
    @Override
    @SuppressWarnings("deprecation")
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        if (direction == state.getValue(FACING).getOpposite() && !state.canSurvive(level, pos)) return Blocks.AIR.defaultBlockState();
        return super.updateShape(state, direction, neighbour, level, pos, neighbourPos);
    }

    @Override
    @SuppressWarnings("deprecation")
    public FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    /** Pale violet motes drift up and away from the shard (client only, as the mock-up's "fx"). */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (motes <= 0 || random.nextInt(motes) != 0) return;
        Direction out = state.getValue(FACING);
        double x = pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.5 + out.getStepX() * 0.3;
        double y = pos.getY() + 0.5 + (random.nextDouble() - 0.5) * 0.5 + out.getStepY() * 0.3;
        double z = pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.5 + out.getStepZ() * 0.3;
        level.addParticle(MOTE, x, y, z, 0.0, 0.6, 0.0);
    }

    /** One grey line: what it is, and that it is only that (the brief's hazard about the Shatter Totem). */
    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.bsp_dungeons_bosses_loot.totem_shard").withStyle(ChatFormatting.GRAY));
    }
}
