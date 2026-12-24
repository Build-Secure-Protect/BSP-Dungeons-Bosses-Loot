package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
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
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.Set;

/**
 * The Watcher Statue (Trap Blocks brief, section 2; the owl sentinel look, D108): a stone owl on a perch, two blocks high
 * like a door, that slows and weakens players who move in its sight.
 * <ul>
 *   <li>Every {@link #LOOK_TICKS} ticks it looks for players within {@link #REACH} blocks of its eye, inside the
 *   {@link #FIELD_OF_VIEW}-degree cone in front of it (D140), whose eyes its line of sight reaches ({@link TrapSight}: a
 *   block raycast that stops at the first chunk that is not loaded). It sees through glass, panes, leaves and iron bars
 *   ({@link #SEES_THROUGH}, D138); only solid blocks hide a player.</li>
 *   <li>Those who moved more than {@link #MOVED} blocks since its last look are given Slowness II and Weakness I for
 *   {@link #EFFECT_TICKS} ticks, renewed at every look while it keeps watching. Sneaking still counts as moving (D118);
 *   standing still or breaking its line of sight escapes it, and the effects wear off.</li>
 *   <li>Players only. An invisible player is not seen, armour or not (D139), and players in creative or spectator mode are
 *   left alone (D137). It only hinders: no damage, ever.</li>
 * </ul>
 * Only an armed statue watches. Its block entity ({@link WatcherStatueBlockEntity}, in the lower half) does the work, and
 * only with a player within reach. Each half drops the statue to silk touch; breaking one half removes the other with no
 * tool, which drops nothing, so a statue gives one item.
 */
public class WatcherStatueBlock extends TrapBlock implements EntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

    /** How far it sees, from its eye to a player's eyes (D114). */
    public static final double REACH = 12.0;
    /** The cone in front of it, in degrees (D114). */
    public static final double FIELD_OF_VIEW = 120.0;
    private static final double COS_HALF_VIEW = Math.cos(Math.toRadians(FIELD_OF_VIEW / 2));
    /** It looks every half second (D114). */
    public static final int LOOK_TICKS = 10;
    /** A player counts as moving after more than this many blocks since the last look (D114). */
    public static final double MOVED = 0.05;
    /** Slowness II and Weakness I last 3 s, renewed while it watches (D114). */
    public static final int EFFECT_TICKS = 60;
    public static final int SLOWNESS_AMPLIFIER = 1;
    public static final int WEAKNESS_AMPLIFIER = 0;

    /** The blocks it sees through: glass, glass panes, leaves and iron bars (D138); only solid blocks hide a player. */
    public static final TagKey<Block> SEES_THROUGH = BlockTags.create(new ResourceLocation(BspDungeonsBossesLoot.MODID, "watcher_sees_through"));

    /** The lens, in sixteenths of the lower block with the statue facing north: tools/gen_trap_assets.py draws it there. */
    public static final double EYE_FORWARD = 5.0 / 16, EYE_UP = 25.0 / 16;

    private static final VoxelShape LOWER = Shapes.join(Block.box(1, 0, 1, 15, 8, 15), Block.box(3, 8, 3, 13, 16, 13), BooleanOp.OR);
    private static final VoxelShape UPPER = Block.box(3, 0, 3, 13, 15, 13);

    public WatcherStatueBlock(BlockBehaviour.Properties properties) {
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

    /** Where the statue's eye is, for a lower half at {@code lower} facing {@code facing}. */
    public static Vec3 eye(BlockPos lower, Direction facing) {
        return new Vec3(lower.getX() + 0.5 + facing.getStepX() * EYE_FORWARD, lower.getY() + EYE_UP, lower.getZ() + 0.5 + facing.getStepZ() * EYE_FORWARD);
    }

    /** Whether {@code target} lies within reach of {@code eye} and inside the cone in front of a statue facing {@code facing}. */
    public static boolean inView(Vec3 eye, Direction facing, Vec3 target) {
        Vec3 d = target.subtract(eye);
        double len = d.length();
        if (len > REACH) return false;
        if (len < 1.0E-4) return true;
        return (d.x * facing.getStepX() + d.z * facing.getStepZ()) / len >= COS_HALF_VIEW;
    }

    /**
     * Whether the statue whose lower half is at {@code lower} sees {@code player}: a player not in creative or spectator
     * mode, not invisible, with their eyes in reach and in the cone, and nothing between.
     */
    public static boolean sees(Level level, BlockPos lower, Direction facing, Player player) {
        if (!player.isAlive() || player.isSpectator() || player.isCreative() || player.isInvisible()) return false;
        Vec3 eye = eye(lower, facing), target = player.getEyePosition();
        return inView(eye, facing, target) && TrapSight.clear(level, eye, target, Set.of(lower, lower.above()), SEES_THROUGH);
    }

    /** What a watched, moving player is given: Slowness II and Weakness I, as a renewal of any shorter ones. Never damage. */
    public static void hinder(LivingEntity player) {
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, EFFECT_TICKS, SLOWNESS_AMPLIFIER));
        player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, EFFECT_TICKS, WEAKNESS_AMPLIFIER));
    }

    // ---- two blocks high, like a door ----------------------------------------------------------------------------

    @Override
    @Nullable
    protected BlockState placementState(BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        Level level = context.getLevel();
        if (pos.getY() >= level.getMaxBuildHeight() - 1 || !level.getBlockState(pos.above()).canBeReplaced(context)) return null;
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()).setValue(HALF, DoubleBlockHalf.LOWER);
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
        return isLower(state) ? LOWER : UPPER;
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
        return isLower(state) ? new WatcherStatueBlockEntity(pos, state) : null;
    }

    @Override
    @Nullable
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != TrapBlocks.WATCHER_STATUE_BLOCK_ENTITY.get() || !isLower(state)) return null;
        return level.isClientSide
                ? (BlockEntityTicker<T>) (BlockEntityTicker<WatcherStatueBlockEntity>) (l, pos, s, statue) -> statue.clientTick(l, pos, s)
                : (BlockEntityTicker<T>) (BlockEntityTicker<WatcherStatueBlockEntity>) (l, pos, s, statue) -> statue.serverTick(l, pos, s);
    }

    /** The watched player, sent by the server only when it changes (and now and then while it watches): see the block entity. */
    @Override
    @SuppressWarnings("deprecation")
    public boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        BlockEntity be = level.getBlockEntity(pos);
        return be != null && be.triggerEvent(id, param);
    }
}
