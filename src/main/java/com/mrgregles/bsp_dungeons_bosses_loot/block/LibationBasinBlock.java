package com.mrgregles.bsp_dungeons_bosses_loot.block;

import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.ProtectedSpots;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The Libation Basin (Puzzle Set brief, piece 4; D271, D281 to D286), look A, the carved font: a square font cut from the
 * copy's stone, worn at the corners, with a pouring lip at its front; its bowl as deep as its size (a measure a pixel)
 * with a cut line inside for each measure, and a row of notches on its face, one per measure, whose gems light to the
 * water's level. Each stone of D212 is its own block.
 *
 * <ul>
 *   <li><b>{@link #SIZE}</b> (3 to 12 measures) is set by its puzzle; <b>{@link #LEVEL}</b> (0 to its size) is the water,
 *   drawn by the renderer and shown by the lit gems; <b>{@link #CHOSEN}</b> the rim's glow while a player has chosen it;
 *   <b>{@link #LIGHT}</b> the gems' light, dark (no working puzzle), teal (4) or gold once solved (7); <b>{@link #FACING}</b>
 *   its front, the lip and the notches.</li>
 *   <li><b>It knows nothing of any answer</b> (as the other pieces): a hand on it is reported to its copy's puzzle rule
 *   ({@link PuzzleRules#report}), which chooses it ({@link #choose}), sets it down ({@link #setDown}) or pours another
 *   chosen basin into it ({@link #pour}). Only a player in survival or adventure counts (D283); a hand while it pours is
 *   ignored ({@link #POUR_TICKS}). Anywhere but a puzzle spot its copy registered it is decoration (rule 3), and in an
 *   arena copy it stands still and dark (D286).</li>
 *   <li><b>One choice per player and per basin</b>: a chosen basin stays chosen until its player pours it or sets it
 *   down, for at most {@link #CHOOSE_FOR_TICKS} (10 s), and while its player is within {@link #REACH} blocks, alive, in
 *   its world and counting.</li>
 *   <li><b>Never a water source and never a cauldron:</b> its water is a number, not a fluid: buckets and bottles take
 *   nothing from it and fill nothing in it (a hand with them is the block's own use, which chooses or pours), no rain,
 *   snow, dripstone, dye or lava touches it, and no fluid flows into it.</li>
 *   <li><b>Never an item in survival</b> (rule 2, D213): hardness -1, the highest blast resistance, an empty loot table,
 *   {@code PushReaction.BLOCK}, in {@code create:non_movable} and {@code create:non_breakable}, no creature breaks it; no
 *   recipe, no creative tab; only a creative player sets one down. No redstone: no signal and no comparator output.</li>
 * </ul>
 * The block entity ({@link LibationBasinBlockEntity}) keeps the last change of level (from what, when, and from which
 * basin the water came) for the renderer's water and the pour's drops, and which roll of the copy's seal it was set for.
 */
public class LibationBasinBlock extends Block implements EntityBlock {
    /** The gems' light (D282: each lit mark 4, solved 7). */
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

    public static final int MIN_SIZE = 3, MAX_SIZE = 12;
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final IntegerProperty SIZE = IntegerProperty.create("size", MIN_SIZE, MAX_SIZE);
    public static final IntegerProperty LEVEL = IntegerProperty.create("level", 0, MAX_SIZE);
    public static final BooleanProperty CHOSEN = BooleanProperty.create("chosen");
    public static final EnumProperty<Light> LIGHT = EnumProperty.create("light", Light.class);
    /** D282: a pour takes 0.9 s; a hand on either basin while it pours is ignored. */
    public static final int POUR_TICKS = 18;
    /** D282: a choice lasts 10 s... */
    public static final int CHOOSE_FOR_TICKS = 200;
    /** ...or until its player is more than 8 blocks from the basin. */
    public static final double REACH = 8.0;
    public static final float RESISTANCE = 3_600_000.0F;
    /** The bowl's rim, in sixteenths: a full basin's water stands here, and the bowl's floor a measure a pixel below. */
    public static final double RIM = 15.04;
    /** The font's outer and the bowl's inner edges, in sixteenths (tools/gen_new_block_assets.py, BASIN_OUTER, BASIN_INNER). */
    public static final double OUTER = 0.64, INNER = 2.88;

    private static final VoxelShape[] SHAPES = new VoxelShape[MAX_SIZE + 1];

    static {
        VoxelShape font = Block.box(OUTER, 0, OUTER, 16 - OUTER, 15.84, 16 - OUTER);
        for (int s = MIN_SIZE; s <= MAX_SIZE; s++) {
            SHAPES[s] = Shapes.join(font, Block.box(INNER, RIM - s, INNER, 16 - INNER, 16, 16 - INNER), BooleanOp.ONLY_FIRST).optimize();
        }
    }

    /** Who has chosen which basin (one choice per player): the server thread's own, checked against the basin each time. */
    private static final Map<UUID, Chosen> CHOICES = new HashMap<>();

    private record Chosen(ResourceKey<Level> level, BlockPos pos) {
    }

    private final MarkedTileBlock.Stone stone;

    public LibationBasinBlock(MarkedTileBlock.Stone stone, Properties properties) {
        super(properties);
        this.stone = stone;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(SIZE, MIN_SIZE).setValue(LEVEL, 0)
                .setValue(CHOSEN, false).setValue(LIGHT, Light.DIM));
    }

    public MarkedTileBlock.Stone stone() {
        return stone;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SIZE, LEVEL, CHOSEN, LIGHT);
    }

    /** The light a basin in {@code state} gives: its gems', when any is lit (it holds water). */
    public static int lightOf(BlockState state) {
        return levelOf(state) > 0 ? state.getValue(LIGHT).light : 0;
    }

    /** The water in a basin in {@code state}, never more than its size. */
    public static int levelOf(BlockState state) {
        return Math.min(state.getValue(LEVEL), state.getValue(SIZE));
    }

    /** The blockstate's turn about y for {@code facing} (the models face south): south 0, west 90, north 180, east 270. */
    public static int yTurn(Direction facing) {
        return switch (facing) {
            case WEST -> 90;
            case NORTH -> 180;
            case EAST -> 270;
            default -> 0;
        };
    }

    // ---- shape -------------------------------------------------------------------------------------------------------

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(SIZE)];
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

    // ---- no redstone ---------------------------------------------------------------------------------------------------

    @Override
    @SuppressWarnings("deprecation")
    public boolean hasAnalogOutputSignal(BlockState state) {
        return false;
    }

    // ---- set down by staff -------------------------------------------------------------------------------------------

    /**
     * Only a creative player (never a survival player or a block placer's fake player) sets a basin down, so a block no
     * one can break never stands in a base: its front toward them, empty, of the smallest size. Staff set others with
     * {@code /setblock}; a puzzle's rule sets the sizes and the water it rolls.
     */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (!ProtectedSpots.mayBreak(context.getPlayer())) return null;
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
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

    // ---- a hand on it ------------------------------------------------------------------------------------------------

    /**
     * A hand on the basin, whatever it holds (a bucket or a bottle too: the block's use comes first and takes the click,
     * so the item's own use never runs): reported to its copy's puzzle rule. Passed by for a player who does not count (a
     * creative player builds against it, D283). Ignored while it pours, at a spot no copy registered (decoration) and in
     * an arena copy (D286), each taking the click with nothing done.
     */
    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!MarkedTileBlock.counts(player)) return InteractionResult.PASS;
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.sidedSuccess(level.isClientSide);
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        if (isPouring(server, pos)) return InteractionResult.CONSUME;
        DungeonCopy copy = CopyIndex.get(server).protectedCopy(pos);
        if (copy == null || copy.arena()) return InteractionResult.CONSUME;
        PuzzleRules.report(server, player, pos);
        return InteractionResult.CONSUME;
    }

    // ---- what the rules do -------------------------------------------------------------------------------------------

    @Nullable
    static LibationBasinBlockEntity basin(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return null;
        return level.getBlockEntity(pos) instanceof LibationBasinBlockEntity be ? be : null;
    }

    /** Whether the basin at {@code pos} is pouring or being poured into (0.9 s); false when it is not loaded or no basin. */
    public static boolean isPouring(ServerLevel level, BlockPos pos) {
        LibationBasinBlockEntity be = basin(level, pos);
        return be != null && be.pouring(level.getGameTime());
    }

    /** The water in the basin at {@code pos}; -1 when it is not loaded or no basin. */
    public static int level(ServerLevel level, BlockPos pos) {
        LibationBasinBlockEntity be = basin(level, pos);
        return be == null ? -1 : levelOf(be.getBlockState());
    }

    /** The size of the basin at {@code pos}; -1 when it is not loaded or no basin. */
    public static int size(ServerLevel level, BlockPos pos) {
        LibationBasinBlockEntity be = basin(level, pos);
        return be == null ? -1 : be.getBlockState().getValue(SIZE);
    }

    /** The player who has chosen the basin at {@code pos}, or null (not chosen, not loaded, no basin). */
    @Nullable
    public static Player chooser(ServerLevel level, BlockPos pos) {
        LibationBasinBlockEntity be = basin(level, pos);
        return be == null || !be.getBlockState().getValue(CHOSEN) ? null : be.chooser();
    }

    /** The basin {@code player} has chosen in {@code level}, or null; read from the basin each time, so an ended choice is never answered. */
    @Nullable
    public static BlockPos chosen(ServerLevel level, Player player) {
        Chosen c = CHOICES.get(player.getUUID());
        if (c == null) return null;
        if (c.level() == level.dimension() && chooser(level, c.pos()) == player) return c.pos();
        if (c.level() == level.dimension()) CHOICES.remove(player.getUUID());
        return null;
    }

    /** Whether {@code player} has a basin chosen in any world (an unloaded basin holds no choice: its entry is forgotten). */
    static boolean choosesAny(Player player) {
        Chosen c = CHOICES.get(player.getUUID());
        if (c == null) return false;
        ServerLevel at = player.getServer() == null ? null : player.getServer().getLevel(c.level());
        if (at != null && chooser(at, c.pos()) == player) return true;
        CHOICES.remove(player.getUUID());
        return false;
    }

    /**
     * {@code player} chooses the basin at {@code pos}: its rim glows until they pour it or set it down. Refused (false)
     * while it pours, when it is empty, when it is chosen already (by anyone), when the player has another basin chosen
     * (one per player), and when it is not loaded or no basin.
     */
    public static boolean choose(ServerLevel level, BlockPos pos, Player player) {
        LibationBasinBlockEntity be = basin(level, pos);
        if (be == null || be.pouring(level.getGameTime()) || levelOf(be.getBlockState()) == 0 || be.getBlockState().getValue(CHOSEN) || choosesAny(player)) return false;
        be.chooseBy(level, player);
        CHOICES.put(player.getUUID(), new Chosen(level.dimension(), pos.immutable()));
        level.playSound(null, pos, SoundEvents.STONE_HIT, SoundSource.BLOCKS, 0.6F, 1.3F);
        return true;
    }

    /** Ends the choice of the basin at {@code pos}. False when it was not chosen, not loaded or no basin. */
    public static boolean setDown(ServerLevel level, BlockPos pos) {
        LibationBasinBlockEntity be = basin(level, pos);
        if (be == null || !be.getBlockState().getValue(CHOSEN)) return false;
        be.unchoose(level);
        return true;
    }

    /** The choice held by {@code player} at {@code pos} has ended: forgotten, unless the player has chosen another since. */
    static void forget(@Nullable Player player, ResourceKey<Level> level, BlockPos pos) {
        if (player == null) return;
        Chosen c = CHOICES.get(player.getUUID());
        if (c != null && c.level() == level && c.pos().equals(pos)) CHOICES.remove(player.getUUID());
    }

    /**
     * Pours the basin at {@code from} into the basin at {@code to} until the first is empty or the second full: moves
     * min(from's water, to's room) measures, ends {@code from}'s choice, and the clients draw the 0.9 s pour (the water
     * falling and rising, an arc of drops and a splash). Returns the measures moved: 0 (nothing done) when they are the
     * same basin, either pours already, either is not loaded or no basin, {@code from} is empty or {@code to} is full.
     */
    public static int pour(ServerLevel level, BlockPos from, BlockPos to) {
        LibationBasinBlockEntity a = basin(level, from), b = basin(level, to);
        long now = level.getGameTime();
        if (a == null || b == null || from.equals(to) || a.pouring(now) || b.pouring(now)) return 0;
        int have = levelOf(a.getBlockState()), room = b.getBlockState().getValue(SIZE) - levelOf(b.getBlockState());
        int m = Math.min(have, room);
        if (m <= 0) return 0;
        if (a.getBlockState().getValue(CHOSEN)) a.unchoose(level);
        if (b.getBlockState().getValue(CHOSEN)) b.unchoose(level);
        a.changeTo(level, have - m, null);
        b.changeTo(level, levelOf(b.getBlockState()) + m, from);
        level.playSound(null, from, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.6F, 1.2F);
        return m;
    }

    /**
     * Sets the basin at {@code pos} to {@code size} holding {@code water} (clamped to 0..size) as the start of the roll
     * {@code seed} (the boss's return, the spill lever or a catch-up), ending its choice; the water drawn falling or
     * rising over a pour's time. False when it is not loaded or no basin.
     */
    public static boolean setStart(ServerLevel level, BlockPos pos, int size, int water, long seed) {
        LibationBasinBlockEntity be = basin(level, pos);
        if (be == null) return false;
        if (be.getBlockState().getValue(CHOSEN)) be.unchoose(level);
        int s = Mth.clamp(size, MIN_SIZE, MAX_SIZE);
        BlockState state = be.getBlockState();
        if (state.getValue(SIZE) != s) level.setBlock(pos, state.setValue(SIZE, s), Block.UPDATE_CLIENTS);
        int w = Mth.clamp(water, 0, s);
        if (w != state.getValue(LEVEL)) be.changeTo(level, w, null);
        be.setRoll(seed);
        return true;
    }

    /** Sets the gems' light of the basin at {@code pos}, only where loaded. False when it is not loaded or is no basin. */
    public static boolean setLight(ServerLevel level, BlockPos pos, Light light) {
        if (!level.isLoaded(pos)) return false;
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof LibationBasinBlock)) return false;
        if (state.getValue(LIGHT) != light) level.setBlock(pos, state.setValue(LIGHT, light), Block.UPDATE_CLIENTS);
        return true;
    }

    /** The middle of the basin at {@code pos}, for the 8-block reach. */
    static Vec3 middle(BlockPos pos) {
        return Vec3.atCenterOf(pos);
    }

    // ---- the block entity --------------------------------------------------------------------------------------------

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LibationBasinBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != DungeonBlocks.LIBATION_BASIN_BLOCK_ENTITY.get()) return null;
        if (level.isClientSide) return (l, p, s, be) -> ((LibationBasinBlockEntity) be).clientTick(l);
        return (l, p, s, be) -> ((LibationBasinBlockEntity) be).serverTick((ServerLevel) l, s);
    }
}
