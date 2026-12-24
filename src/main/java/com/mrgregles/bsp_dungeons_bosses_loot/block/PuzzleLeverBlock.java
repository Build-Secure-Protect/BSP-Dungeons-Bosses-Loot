package com.mrgregles.bsp_dungeons_bosses_loot.block;

import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.ProtectedSpots;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.Map;

/**
 * The Puzzle Lever (Puzzle Set brief, piece 2; D269, D275 to D277, D281 to D286), look A, the socket lever: a bevelled
 * stone plate worn like the Marked Tile's flagstone, with a slot cut across it between two bronze rails; a bronze haft
 * with collars rises from the slot to a carved stone knob; pips in carved cups under the slot show its notch. Each stone
 * of D212 is its own block.
 *
 * <ul>
 *   <li><b>{@link #FACE} and {@link #FACING}</b>, as vanilla's lever: on a floor, a wall or a ceiling, its front (the
 *   pips) toward {@link #FACING}. A wall lever's plate stands on the wall behind it, its pips under the slot.</li>
 *   <li><b>{@link #WAYS}</b>: three notches (left, both, right; the Kiln's sluices), two (left and right) or a pull that
 *   rests at left and springs back from right ({@link #HOLD_TICKS} after its throw). <b>{@link #NOTCH}</b>: where the
 *   handle stands. A three-way lever goes left, both, right and back the way it came (D277, {@link #next}).</li>
 *   <li><b>{@link #LIGHT}</b>: the pip at the notch, dark (no working puzzle), teal (light 4) or gold once solved (7).</li>
 *   <li><b>It knows nothing of any answer</b> (as the Marked Tile and the Turning Plinth): a hand on it is reported to its
 *   copy's puzzle rule ({@link PuzzleRules#report}), which throws it ({@link #throwOnce}) or refuses. Only a player in
 *   survival or adventure counts (D283); a hand while it moves is ignored (a throw {@link #THROW_TICKS}, a pull's whole
 *   swing out and back), so a held button is one throw per throw. Anywhere but a puzzle spot its copy registered it is
 *   decoration (rule 3), and in an arena copy it stands still and dark (D286).</li>
 *   <li><b>No redstone</b> (D276): it gives no signal at any notch, a comparator reads nothing from it, and no signal
 *   moves it.</li>
 *   <li><b>Never an item in survival</b> (rule 2, D213): hardness -1, the highest blast resistance, an empty loot table,
 *   {@code PushReaction.BLOCK}, in {@code create:non_movable} and {@code create:non_breakable}, no creature breaks it; it
 *   needs no support, so digging out the wall behind it never drops it; no recipe, no creative tab; only a creative
 *   player sets one down.</li>
 * </ul>
 * The block entity ({@link PuzzleLeverBlockEntity}) keeps the last throw for the renderer, the notch it came from (for
 * the way back) and which roll of the copy's seal it was last set for (so a lever loaded after a return catches up).
 */
public class PuzzleLeverBlock extends Block implements EntityBlock {
    /** How many notches, or a pull that springs back. */
    public enum Ways implements StringRepresentable {
        TWO("two"), THREE("three"), PULL("pull");

        private final String name;

        Ways(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    /** Where the handle stands; a two-way lever and a pull use only left and right. */
    public enum Notch implements StringRepresentable {
        LEFT("left"), BOTH("both"), RIGHT("right");

        private final String name;

        Notch(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }

        /** The handle's lean: -1 left, 0 upright, 1 right. */
        public int lean() {
            return ordinal() - 1;
        }
    }

    /** The pip's light (D282: lit 4, solved 7). */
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

    public static final EnumProperty<AttachFace> FACE = BlockStateProperties.ATTACH_FACE;
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<Ways> WAYS = EnumProperty.create("ways", Ways.class);
    public static final EnumProperty<Notch> NOTCH = EnumProperty.create("notch", Notch.class);
    public static final EnumProperty<Light> LIGHT = EnumProperty.create("light", Light.class);
    /** D282: a throw takes 0.3 s; a hand while it moves is ignored. */
    public static final int THROW_TICKS = 6;
    /** D282: a pull springs back 0.6 s after its throw (then swings back in a throw's time). */
    public static final int HOLD_TICKS = 12;
    public static final float RESISTANCE = 3_600_000.0F;

    /** The plate (what is walked on) and the haft's reach (what a hand clicks), as a floor lever facing south, in sixteenths. */
    private static final double[][] PLATE = {{1.6, 0, 1.6, 14.4, 2.88, 14.4}};
    private static final double[][] OUTLINE = {{1.6, 0, 1.6, 14.4, 2.88, 14.4}, {3, 2.88, 5.6, 13, 13.6, 9.2}};
    private static final Map<AttachFace, Map<Direction, VoxelShape>> SHAPES = new EnumMap<>(AttachFace.class);
    private static final Map<AttachFace, Map<Direction, VoxelShape>> COLLISIONS = new EnumMap<>(AttachFace.class);

    static {
        for (AttachFace face : AttachFace.values()) {
            Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class), collisions = new EnumMap<>(Direction.class);
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                shapes.put(facing, turned(OUTLINE, face, facing));
                collisions.put(facing, turned(PLATE, face, facing));
            }
            SHAPES.put(face, shapes);
            COLLISIONS.put(face, collisions);
        }
    }

    private final MarkedTileBlock.Stone stone;

    public PuzzleLeverBlock(MarkedTileBlock.Stone stone, Properties properties) {
        super(properties);
        this.stone = stone;
        registerDefaultState(stateDefinition.any().setValue(FACE, AttachFace.FLOOR).setValue(FACING, Direction.SOUTH)
                .setValue(WAYS, Ways.THREE).setValue(NOTCH, Notch.LEFT).setValue(LIGHT, Light.DIM));
    }

    public MarkedTileBlock.Stone stone() {
        return stone;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACE, FACING, WAYS, NOTCH, LIGHT);
    }

    /** The light a lever in {@code state} gives: its pip's. */
    public static int lightOf(BlockState state) {
        return state.getValue(LIGHT).light;
    }

    // ---- the notches ---------------------------------------------------------------------------------------------------

    /** Whether a lever of {@code ways} has the notch {@code notch} (a two-way lever and a pull have no "both"). */
    public static boolean has(Ways ways, Notch notch) {
        return ways == Ways.THREE || notch != Notch.BOTH;
    }

    /**
     * The notch a hand moves a lever of {@code ways} to from {@code at}, having come there from {@code came} (null: not
     * known). Three-way (D277): left to both, right to both, and from both on the way it was going (from left on to right,
     * from right on to left; not known, to left, as the mock-up's rolled start). Two-way: left and right in turn. A pull:
     * from left to right (it springs back by itself); null at right, where a hand does nothing.
     */
    @Nullable
    public static Notch next(Ways ways, Notch at, @Nullable Notch came) {
        return switch (ways) {
            case TWO -> at == Notch.LEFT ? Notch.RIGHT : Notch.LEFT;
            case PULL -> at == Notch.LEFT ? Notch.RIGHT : null;
            case THREE -> at != Notch.BOTH ? Notch.BOTH : came == Notch.LEFT ? Notch.RIGHT : Notch.LEFT;
        };
    }

    // ---- facing and shape ----------------------------------------------------------------------------------------------

    /** The blockstate's turn about x for {@code face} (the models are a floor lever facing south): 0, 270 or 180. */
    public static int xTurn(AttachFace face) {
        return switch (face) {
            case FLOOR -> 0;
            case WALL -> 270;
            case CEILING -> 180;
        };
    }

    /** The blockstate's turn about y for {@code face} and {@code facing}: south 0, west 90, north 180, east 270 (a ceiling's a half turn more). */
    public static int yTurn(AttachFace face, Direction facing) {
        int y = switch (facing) {
            case WEST -> 90;
            case NORTH -> 180;
            case EAST -> 270;
            default -> 0;
        };
        return face == AttachFace.CEILING ? (y + 180) % 360 : y;
    }

    /** Boxes drawn for a floor lever facing south, turned as the blockstate turns the model (about x, then about y). */
    private static VoxelShape turned(double[][] boxes, AttachFace face, Direction facing) {
        double ax = Math.toRadians(-xTurn(face)), ay = Math.toRadians(-yTurn(face, facing));
        VoxelShape out = Shapes.empty();
        for (double[] b : boxes) {
            double minX = 16, minY = 16, minZ = 16, maxX = 0, maxY = 0, maxZ = 0;
            for (int corner = 0; corner < 8; corner++) {
                double x = ((corner & 1) == 0 ? b[0] : b[3]) - 8, y = ((corner & 2) == 0 ? b[1] : b[4]) - 8, z = ((corner & 4) == 0 ? b[2] : b[5]) - 8;
                double y1 = y * Math.cos(ax) - z * Math.sin(ax), z1 = y * Math.sin(ax) + z * Math.cos(ax);
                double x2 = x * Math.cos(ay) + z1 * Math.sin(ay), z2 = -x * Math.sin(ay) + z1 * Math.cos(ay);
                double px = Math.round((x2 + 8) * 1000) / 1000.0, py = Math.round((y1 + 8) * 1000) / 1000.0, pz = Math.round((z2 + 8) * 1000) / 1000.0;
                minX = Math.min(minX, px);
                minY = Math.min(minY, py);
                minZ = Math.min(minZ, pz);
                maxX = Math.max(maxX, px);
                maxY = Math.max(maxY, py);
                maxZ = Math.max(maxZ, pz);
            }
            out = Shapes.or(out, Shapes.create(new AABB(minX / 16, minY / 16, minZ / 16, maxX / 16, maxY / 16, maxZ / 16)));
        }
        return out.optimize();
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACE)).get(state.getValue(FACING));
    }

    /** Only the plate: the haft is walked through, as vanilla's lever. */
    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return COLLISIONS.get(state.getValue(FACE)).get(state.getValue(FACING));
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
     * Only a creative player (never a survival player or a block placer's fake player) sets a lever down, so a block no
     * one can break never stands in a base: on the face clicked (a floor, a wall or a ceiling), its front toward them; a
     * three-way lever at left. Staff set two-way levers and pulls with {@code /setblock} or the debug stick.
     */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (!ProtectedSpots.mayBreak(context.getPlayer())) return null;
        Direction clicked = context.getClickedFace();
        BlockState s = defaultBlockState();
        if (clicked == Direction.UP) return s.setValue(FACE, AttachFace.FLOOR).setValue(FACING, context.getHorizontalDirection().getOpposite());
        if (clicked == Direction.DOWN) return s.setValue(FACE, AttachFace.CEILING).setValue(FACING, context.getHorizontalDirection().getOpposite());
        return s.setValue(FACE, AttachFace.WALL).setValue(FACING, clicked);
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

    // ---- no redstone (D276) --------------------------------------------------------------------------------------------

    @Override
    @SuppressWarnings("deprecation")
    public boolean isSignalSource(BlockState state) {
        return false;
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return 0;
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return 0;
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean hasAnalogOutputSignal(BlockState state) {
        return false;
    }

    // ---- a hand on it ------------------------------------------------------------------------------------------------

    /**
     * A hand on the lever: reported to its copy's puzzle rule, which throws it. Passed by for a player who does not count
     * (a creative player builds against it, D283). Ignored while it moves, at a spot no copy registered (decoration) and
     * in an arena copy (D286), each taking the click with nothing done.
     */
    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!MarkedTileBlock.counts(player)) return InteractionResult.PASS;
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.sidedSuccess(level.isClientSide);
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        if (isMoving(server, pos)) return InteractionResult.CONSUME;
        DungeonCopy copy = CopyIndex.get(server).protectedCopy(pos);
        if (copy == null || copy.arena()) return InteractionResult.CONSUME;
        PuzzleRules.report(server, player, pos);
        return InteractionResult.CONSUME;
    }

    // ---- what the rules set -------------------------------------------------------------------------------------------

    @Nullable
    private static PuzzleLeverBlockEntity lever(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return null;
        return level.getBlockEntity(pos) instanceof PuzzleLeverBlockEntity be ? be : null;
    }

    /** Whether the lever at {@code pos} is moving: in a throw, or a pull out or on its way back (false when not loaded or no lever). */
    public static boolean isMoving(ServerLevel level, BlockPos pos) {
        PuzzleLeverBlockEntity be = lever(level, pos);
        return be != null && be.moving(level.getGameTime());
    }

    /**
     * Throws the lever at {@code pos} one notch, as a hand does ({@link #next}): for the rules. Refused (null) while it
     * moves, when it is not loaded (never loaded for this) or is no lever, and for a pull still out. Returns the new notch.
     */
    @Nullable
    public static Notch throwOnce(ServerLevel level, BlockPos pos) {
        PuzzleLeverBlockEntity be = lever(level, pos);
        if (be == null || be.moving(level.getGameTime())) return null;
        BlockState state = level.getBlockState(pos);
        Notch to = next(state.getValue(WAYS), state.getValue(NOTCH), be.came());
        if (to == null) return null;
        be.throwTo(level, to, true);
        return to;
    }

    /**
     * Throws the lever at {@code pos} to {@code notch} as the start of the roll {@code seed} (the boss's return or a
     * catch-up), and keeps that it was set for that roll; the way back from both is then to the left, as a new lever's. A
     * throw under way is taken over from where it stands. False when it is not loaded, is no lever, or has no such notch.
     */
    public static boolean setNotch(ServerLevel level, BlockPos pos, Notch notch, long seed) {
        PuzzleLeverBlockEntity be = lever(level, pos);
        if (be == null || !has(level.getBlockState(pos).getValue(WAYS), notch)) return false;
        be.setTo(level, notch);
        be.setRoll(seed);
        return true;
    }

    /** Sets the pip's light of the lever at {@code pos}, only where loaded. False when it is not loaded or is no lever. */
    public static boolean setLight(ServerLevel level, BlockPos pos, Light light) {
        if (!level.isLoaded(pos)) return false;
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof PuzzleLeverBlock)) return false;
        if (state.getValue(LIGHT) != light) level.setBlock(pos, state.setValue(LIGHT, light), Block.UPDATE_CLIENTS);
        return true;
    }

    /** D284: a heavy stone-and-bronze clack per notch. */
    static void clack(ServerLevel level, BlockPos pos) {
        level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.6F, 0.5F);
        level.playSound(null, pos, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.5F, 0.7F);
    }

    /** D284: a ratchet as a pull swings back. */
    static void ratchet(ServerLevel level, BlockPos pos) {
        level.playSound(null, pos, SoundEvents.CROSSBOW_LOADING_MIDDLE, SoundSource.BLOCKS, 0.6F, 0.6F);
    }

    // ---- the block entity --------------------------------------------------------------------------------------------

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PuzzleLeverBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != DungeonBlocks.PUZZLE_LEVER_BLOCK_ENTITY.get()) return null;
        return (l, p, s, be) -> ((PuzzleLeverBlockEntity) be).serverTick((ServerLevel) l, s);
    }
}
