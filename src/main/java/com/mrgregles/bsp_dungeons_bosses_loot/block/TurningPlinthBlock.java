package com.mrgregles.bsp_dungeons_bosses_loot.block;

import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.ProtectedSpots;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * The Turning Plinth (Puzzle Set brief, piece 1; D268, D272 to D274, D282 to D286), look A, the drum plinth: a bevelled
 * square foot worn like the Marked Tile's flagstone, a fluted drum with two dark bands and a bronze index tooth, and a
 * stone disc in a bronze rim that turns, eight glyphs round its edge, the one at the index lit. On the disc stands its
 * {@link #TOP}: a mirror in a bronze yoke, a hooded keeper statue holding a shard, an empty socket, or the shard's socket
 * that the light of the shard starts from. Each stone of D212 is its own block.
 *
 * <ul>
 *   <li><b>{@link #TURN}</b>, 0 to 7: how far the top stands turned, in eighths of a turn clockwise seen from above (D272).
 *   At 0 the top's front faces south, toward the index tooth; a mirror's plane then runs east and west. The disc and the
 *   top are drawn by {@code client/TurningPlinthRenderer} at the turn's angle (D273), turning in {@link #TURN_TICKS}.</li>
 *   <li><b>{@link #LIGHT}</b>: the step glyph at the index, dim (no working puzzle), lit (teal, light 4) or solved (gold,
 *   light 7). The shard's plinth always gives the Totem Shard cluster's light, 7.</li>
 *   <li><b>It knows nothing of any answer</b> (as the Marked Tile): a hand on it is reported to its copy's puzzle rule
 *   ({@link PuzzleRules#report}), which says how far it turns ({@link #turn}) or refuses. Only a player in survival or
 *   adventure counts (D283: a creative player's hand passes through to building); a hand while it turns is ignored, so
 *   a held button is one turn per turn. Anywhere but a puzzle spot its copy registered it is decoration (rule 3), and in
 *   an arena copy it stands still and dim (D286).</li>
 *   <li><b>Never an item in survival</b> (rule 2, D213): hardness -1, the highest blast resistance, an empty loot table,
 *   {@code PushReaction.BLOCK}, in {@code create:non_movable} and {@code create:non_breakable}, no creature breaks it; no
 *   recipe, no creative tab; only a creative player sets one down, its front toward them.</li>
 * </ul>
 * The block entity ({@link TurningPlinthBlockEntity}) keeps the turn's start for the clients, the shard plinth's beam,
 * and which roll of the copy's seal it was last set for (so a plinth loaded after a return catches up).
 */
public class TurningPlinthBlock extends Block implements EntityBlock {
    /** What stands on the turning disc. */
    public enum Top implements StringRepresentable {
        MIRROR("mirror"), STATUE("statue"), SOCKET("socket"), SHARD("shard");

        private final String name;

        Top(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    /** The step glyph's light (D282: lit 4, solved 7). */
    public enum Light implements StringRepresentable {
        DIM("dim", 0), LIT("lit", 4), SOLVED("solved", 7);

        private final String name;
        public final int light;

        Light(String name, int light) {
            this.name = name;
            this.light = light;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    /** Eight steps of 45 degrees (D272). */
    public static final int STEPS = 8;
    public static final EnumProperty<Top> TOP = EnumProperty.create("top", Top.class);
    public static final IntegerProperty TURN = IntegerProperty.create("turn", 0, STEPS - 1);
    public static final EnumProperty<Light> LIGHT = EnumProperty.create("light", Light.class);
    /** D282: a turn takes 0.5 s; a hand while it turns is ignored. */
    public static final int TURN_TICKS = 10;
    /** The shard's plinth gives the Totem Shard cluster's light (D282: "its Totem Shard gives its light"). */
    public static final int SHARD_LIGHT = DungeonBlocks.CLUSTER_LIGHT;
    public static final float RESISTANCE = 3_600_000.0F;
    /** The light of the shard's height over a plinth's floor: the mirror's middle (the models' MIRROR_Y, 14.16 sixteenths). */
    public static final double BEAM_Y = 0.885;

    /** The foot, the drum and the disc (the top's mirror, keeper or socket stands over it and is not in the shape). */
    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(0.32, 0, 0.32, 15.68, 2.72, 15.68),
            Block.box(2.4, 2.72, 2.4, 13.6, 8.9, 13.6),
            Block.box(4, 8.9, 4, 12, 16, 12)).optimize();

    private final MarkedTileBlock.Stone stone;

    public TurningPlinthBlock(MarkedTileBlock.Stone stone, Properties properties) {
        super(properties);
        this.stone = stone;
        registerDefaultState(stateDefinition.any().setValue(TOP, Top.MIRROR).setValue(TURN, 0).setValue(LIGHT, Light.DIM));
    }

    public MarkedTileBlock.Stone stone() {
        return stone;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TOP, TURN, LIGHT);
    }

    /** The light a plinth in {@code state} gives: the shard's 7 on the shard's plinth, else its step glyph's. */
    public static int lightOf(BlockState state) {
        return state.getValue(TOP) == Top.SHARD ? SHARD_LIGHT : state.getValue(LIGHT).light;
    }

    // ---- the turn's directions ---------------------------------------------------------------------------------------

    /** The step {@code step} taken to 0 to 7. */
    public static int step(int step) {
        return Math.floorMod(step, STEPS);
    }

    /**
     * The way the top's front faces at {@code step}, as a step across the floor ({x, z}, each -1, 0 or 1): south at 0,
     * then clockwise seen from above, south-west at 1, west at 2 and so on. The shard's light leaves its plinth this way.
     */
    public static int[] front(int step) {
        return switch (step(step)) {
            case 0 -> new int[]{0, 1};
            case 1 -> new int[]{-1, 1};
            case 2 -> new int[]{-1, 0};
            case 3 -> new int[]{-1, -1};
            case 4 -> new int[]{0, -1};
            case 5 -> new int[]{1, -1};
            case 6 -> new int[]{1, 0};
            default -> new int[]{1, 1};
        };
    }

    // ---- shape -------------------------------------------------------------------------------------------------------

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean isPathfindable(BlockState state, BlockGetter level, BlockPos pos, PathComputationType type) {
        return false;
    }

    // ---- never broken, blown up or moved -----------------------------------------------------------------------------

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

    // ---- set down by staff -------------------------------------------------------------------------------------------

    /**
     * Only a creative player (never a survival player or a block placer's fake player) sets a plinth down, so a block
     * no one can break never stands in a base: the top's front toward them, to the nearest eighth. The top is a mirror;
     * staff set another with {@code /setblock} or the debug stick.
     */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (!ProtectedSpots.mayBreak(context.getPlayer())) return null;
        // the player's yaw: 0 looks south, 90 west; the front faces back the other way, 45 degrees a step
        int turn = step(Mth.floor((context.getRotation() + 180.0F) / 45.0F + 0.5F));
        return defaultBlockState().setValue(TURN, turn);
    }

    /** A structure turned by quarter turns: the top turns with it, two steps a quarter. */
    @Override
    @SuppressWarnings("deprecation")
    public BlockState rotate(BlockState state, Rotation rotation) {
        int quarters = switch (rotation) {
            case CLOCKWISE_90 -> 1;
            case CLOCKWISE_180 -> 2;
            case COUNTERCLOCKWISE_90 -> 3;
            default -> 0;
        };
        return state.setValue(TURN, step(state.getValue(TURN) + 2 * quarters));
    }

    /** A mirrored structure: north and south swapped turns a front at step s to 4 - s; east and west swapped, to -s. */
    @Override
    @SuppressWarnings("deprecation")
    public BlockState mirror(BlockState state, Mirror mirror) {
        int s = state.getValue(TURN);
        return switch (mirror) {
            case LEFT_RIGHT -> state.setValue(TURN, step(4 - s));
            case FRONT_BACK -> state.setValue(TURN, step(-s));
            default -> state;
        };
    }

    // ---- a hand on it ------------------------------------------------------------------------------------------------

    /**
     * A hand on the plinth: reported to its copy's puzzle rule, which says how far it turns. Passed by for a player who
     * does not count (a creative player builds against it, D283). Ignored while it turns, at a spot no copy registered
     * (decoration) and in an arena copy (D286), each taking the click with nothing done.
     */
    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!MarkedTileBlock.counts(player)) return InteractionResult.PASS;
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.sidedSuccess(level.isClientSide);
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        if (isTurning(server, pos)) return InteractionResult.CONSUME;
        DungeonCopy copy = CopyIndex.get(server).protectedCopy(pos);
        if (copy == null || copy.arena()) return InteractionResult.CONSUME;
        PuzzleRules.report(server, player, pos);
        return InteractionResult.CONSUME;
    }

    // ---- what the rules set -------------------------------------------------------------------------------------------

    @Nullable
    private static TurningPlinthBlockEntity plinth(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return null;
        return level.getBlockEntity(pos) instanceof TurningPlinthBlockEntity be ? be : null;
    }

    /** Whether the plinth at {@code pos} is turning (false when it is not loaded or is no plinth). */
    public static boolean isTurning(ServerLevel level, BlockPos pos) {
        TurningPlinthBlockEntity be = plinth(level, pos);
        return be != null && be.turning(level.getGameTime());
    }

    /**
     * Turns the plinth at {@code pos} by {@code steps} eighths, clockwise for more than 0 (the rules, D272: a quarter is
     * 2). Refused (false) while it still turns, when it is not loaded (never loaded for this) or is no plinth; 0 steps
     * turns nothing.
     */
    public static boolean turn(ServerLevel level, BlockPos pos, int steps) {
        TurningPlinthBlockEntity be = plinth(level, pos);
        if (be == null || be.turning(level.getGameTime())) return false;
        return be.turnBy(level, steps);
    }

    /**
     * Turns the plinth at {@code pos} to {@code step}, the short way forward, as the start of the roll {@code seed} (the
     * boss's return or a catch-up), and keeps that it was set for that roll. A turn under way is taken over from where
     * it stands. False when it is not loaded or is no plinth.
     */
    public static boolean turnTo(ServerLevel level, BlockPos pos, int step, long seed) {
        TurningPlinthBlockEntity be = plinth(level, pos);
        if (be == null) return false;
        be.turnBy(level, step(step - level.getBlockState(pos).getValue(TURN)));
        be.setRoll(seed);
        return true;
    }

    /** Sets the step glyph's light of the plinth at {@code pos}, only where loaded. False when it is not loaded or is no plinth. */
    public static boolean setLight(ServerLevel level, BlockPos pos, Light light) {
        if (!level.isLoaded(pos)) return false;
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof TurningPlinthBlock)) return false;
        if (state.getValue(LIGHT) != light) level.setBlock(pos, state.setValue(LIGHT, light), Block.UPDATE_CLIENTS);
        return true;
    }

    /**
     * Sets the beam the plinth at {@code pos} draws (the shard's light): its points as {x, z} pairs in half blocks from
     * the plinth's middle, at most {@link TurningPlinthBlockEntity#MAX_POINTS}; empty for none. Sent to the clients only
     * when it changed. False when it is not loaded or is no plinth.
     */
    public static boolean setBeam(ServerLevel level, BlockPos pos, int[] path) {
        TurningPlinthBlockEntity be = plinth(level, pos);
        if (be == null) return false;
        be.setBeam(level, path);
        return true;
    }

    /** The grind at a turn's start; the clicks per step are the block entity's. */
    static void grind(ServerLevel level, BlockPos pos) {
        level.playSound(null, pos, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.45F, 0.55F);
    }

    // ---- the block entity --------------------------------------------------------------------------------------------

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TurningPlinthBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != DungeonBlocks.TURNING_PLINTH_BLOCK_ENTITY.get()) return null;
        return (l, p, s, be) -> ((TurningPlinthBlockEntity) be).serverTick((ServerLevel) l, s);
    }
}
