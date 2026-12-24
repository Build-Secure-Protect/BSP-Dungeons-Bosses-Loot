package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/**
 * The Mirror Shade (Trap Blocks brief, section 5; the silvered oval look, D111): a mirror two blocks high, hung on a wall,
 * that releases a shade when a player looks into it.
 * <ul>
 *   <li>A player whose eyes are within {@link #LOOK_REACH} blocks of the glass's middle, in front of it, looking at it
 *   within {@link #LOOK_ANGLE} degrees, with nothing solid between ({@link TrapSight}, which never loads a chunk; glass,
 *   leaves and iron bars do not hide it, as for the Watcher Statue), for {@link #WAKE_TICKS} ticks without a break, wakes
 *   it (D114). Walking past without looking does not.</li>
 *   <li>It releases one {@link Shade} in the block in front of it, which copies the look of that player's armour and
 *   main-hand weapon and hits as the weapon would (D120). One shade at a time: the glass stays dark while it lives, then
 *   the mirror rests {@link #REST_TICKS} ticks before it can wake again.</li>
 *   <li>Players in creative or spectator mode never wake it and are never hunted (as D134, D137, D143, D159).</li>
 * </ul>
 * Only an armed mirror wakes. Its block entity ({@link MirrorShadeBlockEntity}, in the lower half) does the work, only with
 * a player near. Each half drops the mirror to silk touch; breaking one half removes the other with no tool, which drops
 * nothing, so a mirror gives one item.
 */
public class MirrorShadeBlock extends TrapBlock implements EntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

    /** How close a player's eyes must be to the glass's middle (D114). */
    public static final double LOOK_REACH = 6.0;
    /** How far off the glass's middle a look may be, in degrees (D114: "within about 15 degrees"). */
    public static final double LOOK_ANGLE = 15.0;
    private static final double COS_LOOK = Math.cos(Math.toRadians(LOOK_ANGLE));
    /** A held look of 0.75 s wakes it (D114). */
    public static final int WAKE_TICKS = 15;
    /** The mirror rests 90 s once its shade is gone (D114). */
    public static final int REST_TICKS = 90 * 20;

    /**
     * The glass, in sixteenths of the lower block with the mirror facing north (its back against the wall to the south):
     * tools/gen_trap_assets.py draws its front at {@link #GLASS_Z}, its middle a block up, {@link #GLASS_RX} across and
     * {@link #GLASS_RY} up and down from the middle.
     */
    public static final double GLASS_Z = 12.75, GLASS_RX = 5.5, GLASS_RY = 12.0;
    /** How far the mirror stands out from the wall, in sixteenths (the keystone's front). */
    private static final double DEPTH = 5.0;

    private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Direction.class);

    static {
        double d = DEPTH;
        SHAPES.put(Direction.NORTH, Block.box(0, 0, 16 - d, 16, 16, 16));
        SHAPES.put(Direction.SOUTH, Block.box(0, 0, 0, 16, 16, d));
        SHAPES.put(Direction.EAST, Block.box(0, 0, 0, d, 16, 16));
        SHAPES.put(Direction.WEST, Block.box(16 - d, 0, 0, 16, 16, 16));
    }

    public MirrorShadeBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(HALF, DoubleBlockHalf.LOWER));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FACING, HALF);
    }

    public static boolean isLower(BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER;
    }

    /** The middle of the glass's face, for a lower half at {@code lower} whose glass faces {@code facing}. */
    public static Vec3 glassCentre(BlockPos lower, Direction facing) {
        double back = (8 - GLASS_Z) / 16.0; // from the block's middle toward the wall
        return new Vec3(lower.getX() + 0.5 + facing.getStepX() * back, lower.getY() + 1.0, lower.getZ() + 0.5 + facing.getStepZ() * back);
    }

    /**
     * Whether {@code player} is looking into the mirror whose lower half is at {@code lower}: alive, not in creative or
     * spectator mode, eyes within reach and in front of the glass, the look within {@link #LOOK_ANGLE} degrees of the
     * glass's middle, and nothing solid between. Reads no block in a chunk that is not loaded.
     */
    public static boolean looksInto(Level level, BlockPos lower, Direction facing, Player player) {
        if (!player.isAlive() || player.isSpectator() || player.isCreative() || player.isSleeping()) return false;
        Vec3 glass = glassCentre(lower, facing), eye = player.getEyePosition();
        Vec3 toGlass = glass.subtract(eye);
        double dist = toGlass.length();
        if (dist > LOOK_REACH || dist < 1.0E-3) return false;
        // in front of the glass: the eye is on the side the glass faces
        if (-(toGlass.x * facing.getStepX() + toGlass.z * facing.getStepZ()) <= 0) return false;
        Vec3 look = player.getViewVector(1.0F);
        if (look.dot(toGlass) / dist < COS_LOOK) return false;
        return TrapSight.clear(level, eye, glass, Set.of(lower, lower.above()), WatcherStatueBlock.SEES_THROUGH);
    }

    /**
     * Where a shade stands when the mirror at {@code lower} wakes: the middle of the floor of the block in front of its
     * lower half, or null when that block's chunk is not loaded (it is never loaded for this) or two blocks of room are
     * not free there.
     */
    @Nullable
    public static Vec3 shadeSpot(Level level, BlockPos lower, Direction facing) {
        BlockPos front = lower.relative(facing);
        if (level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(front.getX()), SectionPos.blockToSectionCoord(front.getZ())) == null) return null;
        if (level.isOutsideBuildHeight(front) || level.isOutsideBuildHeight(front.above())) return null;
        Vec3 at = new Vec3(front.getX() + 0.5, front.getY(), front.getZ() + 0.5);
        AABB body = TrapBlocks.SHADE.get().getDimensions().makeBoundingBox(at);
        if (!level.noCollision(body) || level.containsAnyLiquid(body)) return null;
        return at;
    }

    // ---- two blocks high, like a door ----------------------------------------------------------------------------

    /** Hung on the face clicked; set down on a floor or ceiling, the glass faces the player. Needs room above. */
    @Override
    @Nullable
    protected BlockState placementState(BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        Level level = context.getLevel();
        if (pos.getY() >= level.getMaxBuildHeight() - 1 || !level.getBlockState(pos.above()).canBeReplaced(context)) return null;
        Direction face = context.getClickedFace();
        Direction facing = face.getAxis().isHorizontal() ? face : context.getHorizontalDirection().getOpposite();
        return defaultBlockState().setValue(FACING, facing).setValue(HALF, DoubleBlockHalf.LOWER);
    }

    /** The base arms the lower half where it is set down; the upper half follows it. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        BlockState lower = level.getBlockState(pos);
        if (!lower.is(this)) return;
        level.setBlock(pos.above(), lower.setValue(HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
    }

    /** A half whose other half is gone goes too, with no tool, so it drops nothing. */
    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        DoubleBlockHalf half = state.getValue(HALF);
        if (direction.getAxis() == Direction.Axis.Y && (half == DoubleBlockHalf.LOWER) == (direction == Direction.UP)) {
            return neighbour.is(this) && neighbour.getValue(HALF) != half ? state : Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, direction, neighbour, level, pos, neighbourPos);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    // ---- the block entity, in the lower half ---------------------------------------------------------------------

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return isLower(state) ? new MirrorShadeBlockEntity(pos, state) : null;
    }

    @Override
    @Nullable
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != TrapBlocks.MIRROR_SHADE_BLOCK_ENTITY.get() || !isLower(state)) return null;
        return level.isClientSide
                ? (BlockEntityTicker<T>) (BlockEntityTicker<MirrorShadeBlockEntity>) (l, pos, s, mirror) -> mirror.clientTick(l, pos, s)
                : (BlockEntityTicker<T>) (BlockEntityTicker<MirrorShadeBlockEntity>) (l, pos, s, mirror) -> mirror.serverTick(l, pos, s);
    }
}
