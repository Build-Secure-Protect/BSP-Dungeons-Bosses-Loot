package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.ForgeHooks;

import java.util.List;

/**
 * A Sealing Room door (the shard-sealed doors look, D112): one block of a doorway's slab of polished stone. A doorway is
 * as many of them as it is wide and high; {@link SealingRooms} shuts and opens them all together.
 * <ul>
 *   <li><b>Open</b>, the slab is drawn up into the ceiling: the doorway is clear, and only the doorway's top block shows
 *   the slab's foot under the ceiling ({@link #TOP}). It mines like stone (hardness 3).</li>
 *   <li><b>Shut</b>, the slab fills the doorway, {@link #AXIS} its thin way along the corridor. It cannot be broken: no
 *   tool, explosion or wither breaks it (D114: hardness -1 while shut).</li>
 *   <li>As it shuts it pushes whatever stands in its part of the doorway out into the corridor, or into the room if the
 *   corridor has no room ({@link #clearDoorway}, D156); only if neither has room does that block wait open, so nobody is
 *   ever shut inside a door.</li>
 * </ul>
 * The block's own hardness is -1, which every other mod reads as unbreakable; a player mining an open door is given the
 * progress of hardness 3 ({@link #getDestroyProgress}). A shut door whose room has moved on (or that no room owns) opens
 * by its own scheduled tick ({@link SealingRooms#heal}).
 */
public class SealingDoorBlock extends TrapBlock implements EntityBlock {
    /** The corridor's way: the slab's thin side faces along it. */
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    public static final BooleanProperty SHUT = BooleanProperty.create("shut");
    /** No door above: the doorway's top row, which shows the open slab's foot under the ceiling. */
    public static final BooleanProperty TOP = BooleanProperty.create("top");

    /** How hard an open door is to mine: stone's. */
    public static final float OPEN_HARDNESS = 3.0F;
    public static final float OPEN_RESISTANCE = 6.0F;
    public static final float SHUT_RESISTANCE = 3_600_000.0F;

    private static final VoxelShape SLAB_Z = Block.box(0, 0, 3, 16, 16, 13);
    private static final VoxelShape SLAB_X = Block.box(3, 0, 0, 13, 16, 16);
    private static final VoxelShape FOOT_Z = Block.box(0, 14, 3, 16, 16, 13);
    private static final VoxelShape FOOT_X = Block.box(3, 14, 0, 13, 16, 16);

    public SealingDoorBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.Z).setValue(SHUT, false).setValue(TOP, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(AXIS, SHUT, TOP);
    }

    public static boolean isShut(BlockState state) {
        return state.getBlock() instanceof SealingDoorBlock && state.getValue(SHUT);
    }

    /** Set down open, its slab across the way the player faces. */
    @Override
    protected BlockState placementState(BlockPlaceContext context) {
        BlockState above = context.getLevel().getBlockState(context.getClickedPos().above());
        return defaultBlockState().setValue(AXIS, context.getHorizontalDirection().getAxis()).setValue(TOP, !(above.getBlock() instanceof SealingDoorBlock));
    }

    @Override
    protected BlockState restingState(BlockState state) {
        return state.setValue(SHUT, false);
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState updateShape(BlockState state, Direction side, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        if (side == Direction.UP) return state.setValue(TOP, !(other.getBlock() instanceof SealingDoorBlock));
        return state;
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState rotate(BlockState state, Rotation rotation) {
        if (rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90) {
            return state.setValue(AXIS, state.getValue(AXIS) == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X);
        }
        return state;
    }

    /** The slab's box in its block, shut. */
    public static VoxelShape slab(Direction.Axis axis) {
        return axis == Direction.Axis.X ? SLAB_X : SLAB_Z;
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        boolean x = state.getValue(AXIS) == Direction.Axis.X;
        if (state.getValue(SHUT)) return x ? SLAB_X : SLAB_Z;
        if (state.getValue(TOP)) return x ? FOOT_X : FOOT_Z;
        return Shapes.empty();
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean isPathfindable(BlockState state, BlockGetter level, BlockPos pos, PathComputationType type) {
        return !state.getValue(SHUT) && type == PathComputationType.LAND;
    }

    /** Shut: no progress at all. Open: as stone, with the right tool needed for a drop (the loot table asks silk touch). */
    @Override
    @SuppressWarnings("deprecation")
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        if (state.getValue(SHUT)) return 0.0F;
        int scale = ForgeHooks.isCorrectToolForDrops(state, player) ? 30 : 100;
        return player.getDigSpeed(state, pos) / OPEN_HARDNESS / scale;
    }

    @Override
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
        return state.getValue(SHUT) ? SHUT_RESISTANCE : OPEN_RESISTANCE;
    }

    @Override
    public boolean canEntityDestroy(BlockState state, BlockGetter level, BlockPos pos, Entity entity) {
        return !state.getValue(SHUT) && super.canEntityDestroy(state, level, pos, entity);
    }

    /**
     * Pushes every living thing (but a spectator) out of the slab's way, then says whether the way is clear (D156): out of
     * the room into the corridor if there is room for it there, else into the room, else it is left where it stands and
     * this block of the door waits open. {@code inner} is the room's inner space, which says which side is the corridor.
     */
    public static boolean clearDoorway(ServerLevel level, BlockPos pos, BlockState state, net.minecraft.world.level.levelgen.structure.BoundingBox inner) {
        Direction.Axis axis = state.getValue(AXIS);
        AABB slab = slab(axis).bounds().move(pos);
        List<LivingEntity> inWay = new java.util.ArrayList<>(level.getEntitiesOfClass(LivingEntity.class, slab, e -> e.isAlive() && !e.isSpectator()));
        for (Player p : TrapNearby.testPlayersTouching(level, Vec3.atCenterOf(pos), slab)) {
            if (p.isAlive() && !p.isSpectator() && !inWay.contains(p)) inWay.add(p);
        }
        int at = pos.get(axis);
        int outward = at < (axis == Direction.Axis.X ? inner.minX() : inner.minZ()) ? -1 : 1;
        for (LivingEntity e : inWay) {
            for (int dir : new int[]{outward, -outward}) {
                double half = e.getBbWidth() / 2;
                double target = dir < 0 ? slab.min(axis) - half - 0.01 : slab.max(axis) + half + 0.01;
                double shift = target - (axis == Direction.Axis.X ? e.getX() : e.getZ());
                Vec3 move = axis == Direction.Axis.X ? new Vec3(shift, 0, 0) : new Vec3(0, 0, shift);
                if (!level.noCollision(e, e.getBoundingBox().move(move))) continue;
                Vec3 to = e.position().add(move);
                if (e instanceof net.minecraft.server.level.ServerPlayer sp) sp.connection.teleport(to.x, to.y, to.z, sp.getYRot(), sp.getXRot());
                else e.teleportTo(to.x, to.y, to.z);
                break;
            }
        }
        return doorwayClear(level, pos, state);
    }

    /** Whether nothing alive (but a spectator) stands where the door's slab would shut. Reads entities only. */
    public static boolean doorwayClear(ServerLevel level, BlockPos pos, BlockState state) {
        AABB slab = slab(state.getValue(AXIS)).bounds().move(pos);
        if (!level.getEntitiesOfClass(LivingEntity.class, slab, e -> e.isAlive() && !e.isSpectator()).isEmpty()) return false;
        List<Player> test = TrapNearby.testPlayersTouching(level, Vec3.atCenterOf(pos), slab);
        for (Player p : test) {
            if (p.isAlive() && !p.isSpectator()) return false;
        }
        return true;
    }

    // ---- left shut -------------------------------------------------------------------------------------------------

    @Override
    @SuppressWarnings("deprecation")
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (!level.isClientSide && state.getValue(SHUT)) level.scheduleTick(pos, this, SealingRooms.HEAL_TICKS);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (SealingRooms.heal(level, pos, state)) level.scheduleTick(pos, this, SealingRooms.HEAL_TICKS);
    }

    // ---- the block entity: the renderer's clock --------------------------------------------------------------------

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SealingDoorBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        BlockEntity be = level.getBlockEntity(pos);
        return be != null && be.triggerEvent(id, param);
    }
}
