package com.mrgregles.bsp_dungeons_bosses_loot.block;

import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.ProtectedSpots;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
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
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The Boss Altar (New Blocks brief, block 2; D203, D208, D209, D211 to D213, D217, D219), look A, the keepers' table: a
 * stone slab on two carved trestles, a frieze of eight glyphs along its front edge, a bronze brazier with the ember in
 * its middle, and a low step in front on which the copy's Legendary chest stands (D208). It is three blocks wide and two
 * deep: six blocks of this one block, told apart by {@link #PART} (the front row 0 to 2, the back row 3 to 5, left to
 * right toward {@code facing}'s clockwise side), the front middle ({@link #MASTER}) holding the block entity that runs
 * it ({@link BossAltarBlockEntity}). Each stone of D212 is its own block.
 *
 * <ul>
 *   <li><b>{@link #FACING}</b> is the altar's front: the way to its step, where the Legendary chest stands.</li>
 *   <li><b>{@link #LIT}</b>, on the master only: the ember burns (the boss lives), giving light; set by the block entity.</li>
 *   <li><b>Only the copy's own altar works</b> (rule 3): an altar whose six blocks lie inside the altar its copy registered
 *   ({@code CopyParts.altar}). Anywhere else it is decoration: the ember out, no seal, no glyphs, no words.</li>
 *   <li><b>Never an item in survival</b> (D213): hardness -1, the highest blast resistance, an empty loot table, no
 *   recipe, no creative tab, {@code PushReaction.BLOCK}, in {@code create:non_movable} and {@code create:non_breakable};
 *   no creature breaks it. Creative pick-block gives the item, and only a creative player sets one down (as the vault
 *   door): the clicked spot becomes the front middle, the front toward the player.</li>
 *   <li>If any block of it goes (only a creative player or a command can), the rest go with it, with no drop.</li>
 * </ul>
 * The seal itself is the copy's ({@code copy/CopySeal}); the Legendary chest's refusal is {@code copy/ProtectedSpots}'s.
 */
public class BossAltarBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** The block's place: {@code row * 3 + column + 1}, row 0 the front and 1 the back, column -1 to 1 toward {@code facing}'s clockwise side. */
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 5);
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    /** The front middle block, which holds the block entity. */
    public static final int MASTER = 1;
    public static final float RESISTANCE = 3_600_000.0F;
    /** The ember's light while it burns. */
    public static final int EMBER_LIGHT = 10;

    /** The shapes by part, for an altar facing north (the front to the north): the slab on its trestles, the plinth, the brazier. */
    private static final VoxelShape[] SHAPES_NORTH = new VoxelShape[6];
    private static final Map<Direction, VoxelShape[]> SHAPES = new EnumMap<>(Direction.class);

    static {
        // in sixteenths, an altar facing north, the master at x 0..16, z 0..16 (the front row z 0..16, the back row 16..32)
        for (int part = 0; part < 6; part++) {
            int col = column(part), row = row(part);
            double x0 = -16 * col, z0 = -16 * row; // shifts this block's corner to the master's frame
            VoxelShape s = Shapes.or(
                    Block.box(0, 0, 0, 16, 2, 16), // the plinth
                    clipped(-15.2, 2, 2.4, 31.2, 18, 29.6, x0, z0)); // the slab and trestles (the mock-up's 1.7 deep, 3 wide, up to 1.12)
            if (col == 0) s = Shapes.or(s, clipped(1.6, 18, 9.6, 14.4, 22.5, 22.4, x0, z0)); // the brazier
            SHAPES_NORTH[part] = s.optimize();
        }
        for (Direction d : Direction.Plane.HORIZONTAL) {
            VoxelShape[] out = new VoxelShape[6];
            for (int p = 0; p < 6; p++) out[p] = turn(SHAPES_NORTH[p], d);
            SHAPES.put(d, out);
        }
    }

    private final MarkedTileBlock.Stone stone;

    public BossAltarBlock(MarkedTileBlock.Stone stone, Properties properties) {
        super(properties);
        this.stone = stone;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, MASTER).setValue(LIT, false));
    }

    public MarkedTileBlock.Stone stone() {
        return stone;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART, LIT);
    }

    // ---- the altar's blocks ----------------------------------------------------------------------------------------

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
        Direction facing = state.getValue(FACING);
        return pos.relative(facing.getClockWise(), -column(part)).relative(facing, row(part));
    }

    /** Where the block {@code part} of the altar whose master is at {@code master}, facing {@code facing}, stands. */
    public static BlockPos at(BlockPos master, Direction facing, int part) {
        return master.relative(facing.getClockWise(), column(part)).relative(facing.getOpposite(), row(part));
    }

    /** The six blocks of the altar whose master is at {@code master}, in part order. */
    public static List<BlockPos> blocks(BlockPos master, Direction facing) {
        List<BlockPos> out = new ArrayList<>(6);
        for (int p = 0; p < 6; p++) out.add(at(master, facing, p));
        return out;
    }

    /** The altar's six blocks as a box (for the copy's registered altar). */
    public static BoundingBox box(BlockPos master, Direction facing) {
        return BoundingBox.fromCorners(at(master, facing, 0), at(master, facing, 5));
    }

    /** The altar's front step, where the Legendary chest stands (D208): the block in front of the master. */
    public static BlockPos step(BlockPos master, Direction facing) {
        return master.relative(facing);
    }

    private boolean isPart(BlockState state, Direction facing, int part) {
        return state.is(this) && state.getValue(FACING) == facing && state.getValue(PART) == part;
    }

    /**
     * The copy whose own altar this is: a copy that registered an altar holding all six of its blocks (memory only: the
     * copy index). Null for an altar at any other spot, which is decoration.
     */
    @Nullable
    public static DungeonCopy copyOf(ServerLevel level, BlockPos master, Direction facing) {
        DungeonCopy copy = CopyIndex.get(level).protectedCopy(master);
        if (copy == null || copy.parts().altar() == null) return null;
        BoundingBox altar = copy.parts().altar();
        return altar.isInside(at(master, facing, 0)) && altar.isInside(at(master, facing, 5)) ? copy : null;
    }

    // ---- shape -----------------------------------------------------------------------------------------------------

    /** The box (x0..x1, y0..y1, z0..z1 in the master's frame, sixteenths) as seen from one block of the altar, cut to it. */
    private static VoxelShape clipped(double x0, double y0, double z0, double x1, double y1, double z1, double dx, double dz) {
        double a = Math.max(0, x0 + dx), b = Math.min(16, x1 + dx), c = Math.max(0, z0 + dz), d = Math.min(16, z1 + dz);
        if (b - a <= 0 || d - c <= 0) return Shapes.empty();
        return Block.box(a, y0, c, b, y1, d);
    }

    /** A shape drawn for an altar facing north, turned to face {@code facing} about the block's middle. */
    private static VoxelShape turn(VoxelShape north, Direction facing) {
        int turns = (facing.get2DDataValue() + 2) & 3; // north 0, east 1, south 2, west 3 quarter turns clockwise
        VoxelShape[] out = {Shapes.empty()};
        north.forAllBoxes((x0, y0, z0, x1, y1, z1) -> {
            double ax = x0, az = z0, bx = x1, bz = z1;
            for (int i = 0; i < turns; i++) {
                // a quarter turn clockwise seen from above: (x, z) -> (1 - z, x)
                double nax = 1 - bz, nbx = 1 - az, naz = ax, nbz = bx;
                ax = nax;
                bx = nbx;
                az = naz;
                bz = nbz;
            }
            out[0] = Shapes.or(out[0], Shapes.box(ax, y0, az, bx, y1, bz));
        });
        return out[0].optimize();
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING))[state.getValue(PART)];
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean isPathfindable(BlockState state, BlockGetter level, BlockPos pos, PathComputationType type) {
        return false;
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
     * Only a creative player (never a fake player) sets an altar down: the clicked spot becomes the front middle, the
     * front toward the player, the back row behind it. Refused where any of the six blocks is taken or out of the world.
     */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (!ProtectedSpots.mayBreak(context.getPlayer())) return null;
        Direction facing = context.getHorizontalDirection().getOpposite();
        Level level = context.getLevel();
        BlockPos master = context.getClickedPos();
        for (BlockPos p : blocks(master, facing)) {
            if (p.getY() >= level.getMaxBuildHeight() || p.getY() < level.getMinBuildHeight()) return null;
            if (!p.equals(master) && !level.getBlockState(p).canBeReplaced(context)) return null;
        }
        return defaultBlockState().setValue(FACING, facing).setValue(PART, MASTER);
    }

    /** The other five blocks: the back middle first, then the sides (so each finds its own beside it). */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (level.isClientSide || state.getValue(PART) != MASTER) return;
        Direction facing = state.getValue(FACING);
        for (int p : new int[]{4, 0, 2, 3, 5}) {
            level.setBlock(at(pos, facing, p), state.setValue(PART, p).setValue(LIT, false), Block.UPDATE_ALL);
        }
    }

    /** The block beside this one that it hangs on: the middle of its row for a side block, the master for the back middle; none for the master. */
    @Nullable
    private static Direction towardParent(BlockState state) {
        int part = state.getValue(PART);
        int col = column(part), row = row(part);
        Direction facing = state.getValue(FACING);
        if (col > 0) return facing.getCounterClockWise();
        if (col < 0) return facing.getClockWise();
        if (row == 1) return facing;
        return null;
    }

    private static int parentPart(int part) {
        return column(part) != 0 ? part(0, row(part)) : MASTER;
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState updateShape(BlockState state, Direction side, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        if (side == towardParent(state) && !isPart(other, state.getValue(FACING), parentPart(state.getValue(PART)))) return Blocks.AIR.defaultBlockState();
        return state;
    }

    /** A creative player breaking any block of the altar takes the master with it, so the whole altar goes (nothing drops). */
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

    /** A mirror turns the front about and swaps the left and right columns. */
    @Override
    @SuppressWarnings("deprecation")
    public BlockState mirror(BlockState state, Mirror mirror) {
        if (mirror == Mirror.NONE) return state;
        int part = state.getValue(PART);
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING))).setValue(PART, part(-column(part), row(part)));
    }

    // ---- a hand on it ----------------------------------------------------------------------------------------------

    /** A hand on any block of the altar goes to the master, which tells roughly how the keeper stands (D209). A decoration altar passes. */
    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        BlockPos master = master(pos, state);
        if (!server.isLoaded(master) || !(server.getBlockEntity(master) instanceof BossAltarBlockEntity altar)) return InteractionResult.PASS;
        return altar.hand(server, player);
    }

    // ---- the ember -------------------------------------------------------------------------------------------------

    /** The ember's flames and smoke over the brazier while it burns (client only). */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(PART) != MASTER || !state.getValue(LIT)) return;
        Direction back = state.getValue(FACING).getOpposite();
        // the brazier's middle: on the line between the front and back rows, 1.4 blocks up
        double x = pos.getX() + 0.5 + back.getStepX() * 0.5, z = pos.getZ() + 0.5 + back.getStepZ() * 0.5, y = pos.getY() + 1.42;
        for (int i = 0; i < 2; i++) {
            if (random.nextFloat() < 0.6F) {
                level.addParticle(ParticleTypes.FLAME, x + (random.nextDouble() - 0.5) * 0.3, y, z + (random.nextDouble() - 0.5) * 0.3, 0, 0.015 + random.nextDouble() * 0.02, 0);
            }
        }
        if (random.nextFloat() < 0.25F) level.addParticle(ParticleTypes.SMOKE, x, y + 0.4, z, 0, 0.03, 0);
        if (random.nextFloat() < 0.05F) level.addParticle(ParticleTypes.LAVA, x, y, z, 0, 0, 0);
    }

    // ---- the master's block entity ---------------------------------------------------------------------------------

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == MASTER ? new BossAltarBlockEntity(pos, state) : null;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || state.getValue(PART) != MASTER || type != DungeonBlocks.BOSS_ALTAR_BLOCK_ENTITY.get()) return null;
        return (l, p, s, be) -> ((BossAltarBlockEntity) be).serverTick((ServerLevel) l, s);
    }
}
