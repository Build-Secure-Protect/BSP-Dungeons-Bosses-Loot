package com.mrgregles.bsp_dungeons_bosses_loot.block;

import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.ProtectedSpots;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The Sealed Vault Door (New Blocks brief, block 1; D202, D206, D207, D211 to D213, D217, D219), look A, the ringed
 * seal: two stone leaves under a carved lintel, bound with bronze straps, a round seal of three glyph rings across their
 * join. It fills a 3 by 3 doorway: nine blocks of this one block, told apart by {@link #PART} (row by row from the
 * bottom, left to right as seen from the corridor), the middle one ({@link #MASTER}) holding the block entity that runs
 * the door ({@link VaultDoorBlockEntity}). Each stone of D212 is its own block.
 *
 * <ul>
 *   <li><b>{@link #FACING}</b> is the way from the corridor into the vault: the way the leaves swing.</li>
 *   <li><b>Shut</b>, each block is a slab across the doorway, as thick as the leaves; <b>open</b> ({@link #OPEN}), it
 *   has no shape at all, so the doorway is free to walk through, but its nine blocks stay where they are: nothing can be
 *   set in an open doorway, no water flows in and nothing falls into it. The block's own model draws only the frame (the
 *   jambs, the threshold, the lintel over the doorway); the leaves and the seal are drawn by the master's renderer,
 *   which turns them.</li>
 *   <li><b>Only the copy's own door works</b> (rule 3): a door whose nine blocks lie inside a vault door its copy
 *   registered ({@code CopyParts.vaultDoors}). Anywhere else it is decoration and stands shut.</li>
 *   <li><b>Never an item in survival</b> (D213): hardness -1, the highest blast resistance, an empty loot table, no
 *   recipe, no creative tab, {@code PushReaction.BLOCK}, in {@code create:non_movable} and {@code create:non_breakable};
 *   no creature breaks it. Creative pick-block gives the item, and only a creative player sets one down (as the Marked
 *   Tile, D249): it takes the nine blocks in front of the player, the clicked block's top the doorway's floor.</li>
 *   <li>If any block of it goes (only a creative player or a command can), the rest go with it, with no drop.</li>
 * </ul>
 */
public class VaultDoorBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** The block's place in the doorway: {@code row * 3 + column + 1}, row 0 the bottom, column -1 to 1 left to right from the corridor. */
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 8);
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    /** The middle block, which holds the block entity. */
    public static final int MASTER = 4;
    /** The placed block: the bottom row's middle, on the doorway's floor. */
    public static final int FOOT = 1;
    public static final float RESISTANCE = 3_600_000.0F;

    /** The shut slab, as thick as the leaves (5 to 11 sixteenths), across the corridor's axis. */
    private static final VoxelShape SLAB_Z = Block.box(0, 0, 5, 16, 16, 11);
    private static final VoxelShape SLAB_X = Block.box(5, 0, 0, 11, 16, 16);

    private final MarkedTileBlock.Stone stone;

    public VaultDoorBlock(MarkedTileBlock.Stone stone, Properties properties) {
        super(properties);
        this.stone = stone;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, MASTER).setValue(OPEN, false));
    }

    public MarkedTileBlock.Stone stone() {
        return stone;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART, OPEN);
    }

    // ---- the doorway's blocks --------------------------------------------------------------------------------------

    public static int column(int part) {
        return part % 3 - 1;
    }

    public static int row(int part) {
        return part / 3;
    }

    public static int part(int column, int row) {
        return row * 3 + column + 1;
    }

    /** Where the master stands for the block at {@code pos} in {@code state}. */
    public static BlockPos master(BlockPos pos, BlockState state) {
        int part = state.getValue(PART);
        Direction right = state.getValue(FACING).getClockWise();
        return pos.relative(right, -column(part)).above(1 - row(part));
    }

    /** Where the block {@code part} of the door whose master is at {@code master}, facing {@code facing}, stands. */
    public static BlockPos at(BlockPos master, Direction facing, int part) {
        return master.relative(facing.getClockWise(), column(part)).above(row(part) - 1);
    }

    /** The nine blocks of the door whose master is at {@code master}, in part order. */
    public static List<BlockPos> blocks(BlockPos master, Direction facing) {
        List<BlockPos> out = new ArrayList<>(9);
        for (int p = 0; p < 9; p++) out.add(at(master, facing, p));
        return out;
    }

    /** The door's doorway as a box (for the copy's registered vault doors). */
    public static BoundingBox doorway(BlockPos master, Direction facing) {
        return BoundingBox.fromCorners(at(master, facing, 0), at(master, facing, 8));
    }

    /** Whether {@code state} is part {@code part} of a door of this kind facing {@code facing}. */
    private boolean isPart(BlockState state, Direction facing, int part) {
        return state.is(this) && state.getValue(FACING) == facing && state.getValue(PART) == part;
    }

    /**
     * The copy whose own door this is: a copy that registered a vault door holding all nine of its blocks (memory only:
     * the copy index). Null for a door at any other spot, which is decoration.
     */
    @Nullable
    public static DungeonCopy copyOf(ServerLevel level, BlockPos master, Direction facing) {
        DungeonCopy copy = CopyIndex.get(level).protectedCopy(master);
        if (copy == null) return null;
        BlockPos a = at(master, facing, 0), b = at(master, facing, 8);
        for (BoundingBox door : copy.parts().vaultDoors()) {
            if (door.isInside(a) && door.isInside(b)) return copy;
        }
        return null;
    }

    // ---- shape -----------------------------------------------------------------------------------------------------

    public static VoxelShape slab(Direction facing) {
        return facing.getAxis() == Direction.Axis.X ? SLAB_X : SLAB_Z;
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(OPEN) ? Shapes.empty() : slab(state.getValue(FACING));
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean isPathfindable(BlockState state, BlockGetter level, BlockPos pos, PathComputationType type) {
        return state.getValue(OPEN) && type == PathComputationType.LAND;
    }

    // ---- never broken, blown up or moved ---------------------------------------------------------------------------

    @Override
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
        return RESISTANCE;
    }

    @Override
    public boolean canEntityDestroy(BlockState state, BlockGetter level, BlockPos pos, Entity entity) {
        return false;
    }

    @Override
    public boolean canDropFromExplosion(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
        return false;
    }

    // ---- set down by staff -----------------------------------------------------------------------------------------

    /**
     * Only a creative player (never a fake player) sets a door down: on the clicked block's top, the doorway across the
     * way they look, which becomes the vault side. Refused where any of the nine blocks is taken or past the world's top.
     */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (!ProtectedSpots.mayBreak(context.getPlayer())) return null;
        Direction facing = context.getHorizontalDirection();
        Level level = context.getLevel();
        BlockPos foot = context.getClickedPos();
        BlockPos master = foot.above();
        for (BlockPos p : blocks(master, facing)) {
            if (p.getY() >= level.getMaxBuildHeight() || p.getY() < level.getMinBuildHeight()) return null;
            if (!p.equals(foot) && !level.getBlockState(p).canBeReplaced(context)) return null;
        }
        return defaultBlockState().setValue(FACING, facing).setValue(PART, FOOT);
    }

    /** The other eight blocks, the master first, then the middle column and row, then the corners (so each finds its own beside it). */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (level.isClientSide || state.getValue(PART) != FOOT) return;
        Direction facing = state.getValue(FACING);
        BlockPos master = master(pos, state);
        for (int p : new int[]{MASTER, 7, 3, 5, 0, 2, 6, 8}) {
            level.setBlock(at(master, facing, p), state.setValue(PART, p), Block.UPDATE_ALL);
        }
    }

    /**
     * The block beside this one that it hangs on: the middle column for a side block, the master for the middle
     * column's top and bottom; none for the master. When that block goes, this one goes too.
     */
    @Nullable
    private static Direction towardParent(BlockState state) {
        int part = state.getValue(PART);
        int col = column(part), row = row(part);
        Direction facing = state.getValue(FACING);
        if (col > 0) return facing.getCounterClockWise();
        if (col < 0) return facing.getClockWise();
        if (row == 0) return Direction.UP;
        if (row == 2) return Direction.DOWN;
        return null;
    }

    private static int parentPart(int part) {
        int col = column(part), row = row(part);
        return col != 0 ? part(0, row) : MASTER;
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState updateShape(BlockState state, Direction side, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        if (side == towardParent(state) && !isPart(other, state.getValue(FACING), parentPart(state.getValue(PART)))) return Blocks.AIR.defaultBlockState();
        return state;
    }

    /** A creative player breaking any block of the door takes the master with it, so the whole door goes (nothing drops). */
    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && state.getValue(PART) != MASTER) {
            BlockPos master = master(pos, state);
            if (level.isLoaded(master) && isPart(level.getBlockState(master), state.getValue(FACING), MASTER)) {
                level.setBlock(master, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
            }
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    /** A mirror turns the vault side about and swaps the left and right columns. */
    @Override
    @SuppressWarnings("deprecation")
    public BlockState mirror(BlockState state, Mirror mirror) {
        if (mirror == Mirror.NONE) return state;
        int part = state.getValue(PART);
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING))).setValue(PART, part(-column(part), row(part)));
    }

    // ---- a hand on it ----------------------------------------------------------------------------------------------

    /**
     * A hand on any block of the shut door goes to the master: from inside the vault it opens the door for a while, even
     * sealed (D206); from the corridor a sealed door answers with a line on the action bar. A decoration door passes.
     */
    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        BlockPos master = master(pos, state);
        if (!server.isLoaded(master) || !(server.getBlockEntity(master) instanceof VaultDoorBlockEntity door)) return InteractionResult.PASS;
        return door.hand(server, player);
    }

    // ---- the master's block entity ---------------------------------------------------------------------------------

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == MASTER ? new VaultDoorBlockEntity(pos, state) : null;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || state.getValue(PART) != MASTER || type != DungeonBlocks.VAULT_DOOR_BLOCK_ENTITY.get()) return null;
        return (l, p, s, be) -> ((VaultDoorBlockEntity) be).serverTick((ServerLevel) l, s);
    }
}
