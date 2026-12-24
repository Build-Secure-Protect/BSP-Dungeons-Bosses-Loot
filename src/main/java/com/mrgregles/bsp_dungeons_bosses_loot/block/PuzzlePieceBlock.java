package com.mrgregles.bsp_dungeons_bosses_loot.block;

import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.ProtectedSpots;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Puzzle Piece (Puzzle Set brief, piece 3; D270, D278 to D280, D282 to D286), look A, carved stone: a small carved
 * object a player moves by hand from spot to spot of its puzzle. Each stone of D212 is its own block.
 *
 * <ul>
 *   <li><b>{@link #KIND}</b>: a shard in a carved cradle, a weight (a bevelled block with bronze pips for its value and a
 *   lifting ring), a cut stone (raised cells on a dark tablet), a cast piece (a bronze ingot with a cut glyph) or a mould
 *   plate (a stone plate in a bronze frame, its holes cut through). <b>{@link #TURN}</b> (quarters) and
 *   <b>{@link #FLIPPED}</b>: how it lies; only a cut stone or a mould plate turns, only a mould plate turns over
 *   ({@link #turn}, {@link #flip}). <b>{@link #LIFTED}</b>: raised and glowing teal (light 4) in a player's hand.</li>
 *   <li><b>The block entity</b> ({@link PuzzlePieceBlockEntity}) keeps what rolls per copy: the weight (1 to 8), the glyph
 *   (0 to 15), the cut stone's or mould plate's cells; where it started (its home, for the return); the roll it was last
 *   set for; and, for the clients, the last move and lift. The renderer draws the whole piece (the shapes roll, D280).</li>
 *   <li><b>It knows nothing of any answer</b>: a hand on it, or on a free spot of its puzzle while the player holds a
 *   lifted piece ({@link PuzzlePieceHands}), is reported to its copy's puzzle rule ({@link PuzzleRules#report}), which
 *   lifts it ({@link #lift}), sets it down ({@link #setDown}) or moves it ({@link #move}). Only a player in survival or
 *   adventure counts (D283); a hand while it moves is ignored ({@link #MOVE_TICKS}). Anywhere but a puzzle spot its copy
 *   registered it is decoration (rule 3), and in an arena copy it stands still (D286).</li>
 *   <li><b>One lift per player and per piece</b> (D278): a lifted piece stays at its spot until set, and the lift ends
 *   after {@link #LIFT_FOR_TICKS} (10 s), or when its player is more than {@link #REACH} blocks away, logs out, dies,
 *   changes world or stops counting.</li>
 *   <li><b>{@link #SOCKET}</b> (D419): a cut stone set in the fitting stones' socket stands against the wall of tiles in
 *   that direction, drawn at full size over the tiles it fills; the rule sets it as the stone arrives and clears it as
 *   it leaves ({@link #move(ServerLevel, BlockPos, BlockPos, Socket)}).</li>
 *   <li><b>Never an item</b> (rule 2, D213): it is always a block, moved by the server from spot to spot in one tick, never
 *   carried, dropped or thrown. Hardness -1, the highest blast resistance, an empty loot table, {@code PushReaction.BLOCK},
 *   in {@code create:non_movable} and {@code create:non_breakable}, no creature breaks it; no recipe, no creative tab; only
 *   a creative player sets one down.</li>
 * </ul>
 */
public class PuzzlePieceBlock extends Block implements EntityBlock {
    /** The five kinds (the brief's parts list). */
    public enum Kind implements StringRepresentable {
        SHARD("shard"), WEIGHT("weight"), CUT("cut"), CAST("cast"), MOULD("mould");

        private final String name;

        Kind(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }

        /** Whether a piece of this kind turns a quarter where its puzzle allows (cut stones and mould plates). */
        public boolean turns() {
            return this == CUT || this == MOULD;
        }

        /** Whether a piece of this kind turns over where its puzzle allows (mould plates). */
        public boolean flips() {
            return this == MOULD;
        }

        /** How many cells its grid has across: a cut stone 4 by 4, a mould plate 5 by 5; none for the others. */
        public int grid() {
            return this == CUT ? 4 : this == MOULD ? 5 : 0;
        }
    }

    /** D419: the wall of tiles a cut stone set in a socket stands against (none: it lies as everywhere else). */
    public enum Socket implements StringRepresentable {
        NONE("none", null), NORTH("north", Direction.NORTH), EAST("east", Direction.EAST), SOUTH("south", Direction.SOUTH), WEST("west", Direction.WEST);

        private final String name;
        @Nullable
        private final Direction wall;

        Socket(String name, @Nullable Direction wall) {
            this.name = name;
            this.wall = wall;
        }

        @Override
        public String getSerializedName() {
            return name;
        }

        /** The direction from the piece to the wall it stands against, or null. */
        @Nullable
        public Direction wall() {
            return wall;
        }

        /** The socket standing against the wall in {@code wall} (a horizontal direction; anything else: none). */
        public static Socket of(@Nullable Direction wall) {
            for (Socket s : values()) if (s.wall != null && s.wall == wall) return s;
            return NONE;
        }
    }

    public static final EnumProperty<Kind> KIND = EnumProperty.create("kind", Kind.class);
    public static final EnumProperty<Socket> SOCKET = EnumProperty.create("socket", Socket.class);
    public static final IntegerProperty TURN = IntegerProperty.create("turn", 0, 3);
    public static final BooleanProperty FLIPPED = BooleanProperty.create("flipped");
    public static final BooleanProperty LIFTED = BooleanProperty.create("lifted");
    /** D282: a move takes 0.6 s (an arc); a hand while it moves is ignored. */
    public static final int MOVE_TICKS = 12;
    /** A lift rises in 0.2 s. */
    public static final int LIFT_TICKS = 4;
    /** D278, D282: a lift ends after 10 s... */
    public static final int LIFT_FOR_TICKS = 200;
    /** ...or when its player is more than 8 blocks from the piece. */
    public static final double REACH = 8.0;
    /** D282: a lifted piece gives light 4. */
    public static final int LIFTED_LIGHT = 4;
    public static final int MIN_WEIGHT = 1, MAX_WEIGHT = 8;
    public static final float RESISTANCE = 3_600_000.0F;
    /** How high a lifted piece is drawn over its spot, in blocks; its outline rises with it. */
    public static final double LIFT_HEIGHT = 0.3;
    /** How far a cut stone set in a socket stands out from its wall, in sixteenths (its cells' face included). */
    public static final double SOCKET_DEPTH = 4.0;

    /** Each kind's body, in sixteenths, at turn 0 (the renderer draws it; this is what is clicked and walked on). */
    private static final Map<Kind, double[]> BODY = new EnumMap<>(Map.of(
            Kind.SHARD, new double[]{3.36, 0, 5.6, 12.64, 6.4, 10.4},
            Kind.WEIGHT, new double[]{4.16, 0, 4.16, 11.84, 7.2, 11.84},
            Kind.CUT, new double[]{2.24, 0, 2.24, 13.76, 2.88, 13.76},
            Kind.CAST, new double[]{4.0, 0, 5.6, 12.0, 2.4, 10.4},
            Kind.MOULD, new double[]{1.6, 0, 1.6, 14.4, 1.28, 14.4}));
    private static final Map<Kind, VoxelShape[]> SHAPES = new EnumMap<>(Kind.class);
    private static final Map<Kind, VoxelShape[]> RAISED = new EnumMap<>(Kind.class);
    private static final Map<Socket, VoxelShape> SET_IN = new EnumMap<>(Socket.class);

    static {
        for (Kind k : Kind.values()) {
            double[] b = BODY.get(k);
            VoxelShape across = Block.box(b[0], b[1], b[2], b[3], b[4], b[5]), along = Block.box(b[2], b[1], b[0], b[5], b[4], b[3]);
            double up = LIFT_HEIGHT * 16;
            VoxelShape acrossUp = Block.box(b[0], b[1] + up, b[2], b[3], b[4] + up, b[5]), alongUp = Block.box(b[2], b[1] + up, b[0], b[5], b[4] + up, b[3]);
            SHAPES.put(k, new VoxelShape[]{across, along});
            RAISED.put(k, new VoxelShape[]{Shapes.or(across, acrossUp), Shapes.or(along, alongUp)});
        }
        double d = SOCKET_DEPTH;
        SET_IN.put(Socket.NORTH, Block.box(0, 0, 0, 16, 16, d));
        SET_IN.put(Socket.SOUTH, Block.box(0, 0, 16 - d, 16, 16, 16));
        SET_IN.put(Socket.WEST, Block.box(0, 0, 0, d, 16, 16));
        SET_IN.put(Socket.EAST, Block.box(16 - d, 0, 0, 16, 16, 16));
    }

    /** Who holds which piece (D278: one lift per player): the server thread's own, checked against the piece each time. */
    private static final Map<UUID, Held> HELD = new HashMap<>();

    private record Held(ResourceKey<Level> level, BlockPos pos) {
    }

    private final MarkedTileBlock.Stone stone;

    public PuzzlePieceBlock(MarkedTileBlock.Stone stone, Properties properties) {
        super(properties);
        this.stone = stone;
        registerDefaultState(stateDefinition.any().setValue(KIND, Kind.WEIGHT).setValue(TURN, 0).setValue(FLIPPED, false).setValue(LIFTED, false).setValue(SOCKET, Socket.NONE));
    }

    public MarkedTileBlock.Stone stone() {
        return stone;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(KIND, TURN, FLIPPED, LIFTED, SOCKET);
    }

    /** The light a piece in {@code state} gives: 4 while lifted. */
    public static int lightOf(BlockState state) {
        return state.getValue(LIFTED) ? LIFTED_LIGHT : 0;
    }

    // ---- shape -------------------------------------------------------------------------------------------------------

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        VoxelShape set = SET_IN.get(state.getValue(SOCKET));
        if (set != null) return set;
        VoxelShape[] s = (state.getValue(LIFTED) ? RAISED : SHAPES).get(state.getValue(KIND));
        return s[state.getValue(TURN) & 1];
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        VoxelShape set = SET_IN.get(state.getValue(SOCKET));
        if (set != null) return set;
        return SHAPES.get(state.getValue(KIND))[state.getValue(TURN) & 1];
    }

    /** The renderer draws the whole piece (it lifts, arcs and turns): the block's own model gives only its particles. */
    @Override
    @SuppressWarnings("deprecation")
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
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
     * Only a creative player (never a survival player or a block placer's fake player) sets a piece down, so a block no
     * one can break never stands in a base: a weight of 1, at rest. Staff set other kinds with {@code /setblock} and its
     * weight, glyph or cells with {@code /data}; a structure sets them through {@link #setData}.
     */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (!ProtectedSpots.mayBreak(context.getPlayer())) return null;
        return defaultBlockState();
    }

    /** A structure turned turns the piece with it (its cells are drawn by its turn), and the wall a set stone stands against. */
    @Override
    @SuppressWarnings("deprecation")
    public BlockState rotate(BlockState state, Rotation rotation) {
        Direction wall = state.getValue(SOCKET).wall();
        return state.setValue(TURN, (state.getValue(TURN) + rotation.ordinal()) & 3).setValue(SOCKET, wall == null ? Socket.NONE : Socket.of(rotation.rotate(wall)));
    }

    // ---- a hand on it ------------------------------------------------------------------------------------------------

    /**
     * A hand on the piece: reported to its copy's puzzle rule, which lifts it, sets it down or refuses. Passed by for a
     * player who does not count (a creative player builds against it, D283). Ignored while it moves, at a spot no copy
     * registered (decoration) and in an arena copy (D286), each taking the click with nothing done.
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

    // ---- what the rules do -------------------------------------------------------------------------------------------

    @Nullable
    static PuzzlePieceBlockEntity piece(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return null;
        return level.getBlockEntity(pos) instanceof PuzzlePieceBlockEntity be ? be : null;
    }

    /** Whether the piece at {@code pos} is moving (in its 0.6 s arc); false when it is not loaded or no piece. */
    public static boolean isMoving(ServerLevel level, BlockPos pos) {
        PuzzlePieceBlockEntity be = piece(level, pos);
        return be != null && be.moving(level.getGameTime());
    }

    /** The player holding the piece at {@code pos} lifted, or null (not lifted, not loaded, no piece). */
    @Nullable
    public static Player holder(ServerLevel level, BlockPos pos) {
        PuzzlePieceBlockEntity be = piece(level, pos);
        return be == null || !be.getBlockState().getValue(LIFTED) ? null : be.holder();
    }

    /**
     * The piece {@code player} holds lifted in {@code level}, or null. Read from the piece itself each time (where
     * loaded), so a lift that has ended for any reason is never answered.
     */
    @Nullable
    public static BlockPos held(ServerLevel level, Player player) {
        Held h = HELD.get(player.getUUID());
        if (h == null) return null;
        if (h.level() == level.dimension() && holder(level, h.pos()) == player) return h.pos();
        if (h.level() == level.dimension()) HELD.remove(player.getUUID());
        return null;
    }

    /**
     * Whether {@code player} holds a lifted piece in any world. A piece whose chunk is not loaded holds no lift (its lift
     * ends when it unloads: no one holds it when it loads again), so its entry is forgotten.
     */
    static boolean holdsAny(Player player) {
        Held h = HELD.get(player.getUUID());
        if (h == null) return false;
        ServerLevel at = player.getServer() == null ? null : player.getServer().getLevel(h.level());
        if (at != null && holder(at, h.pos()) == player) return true;
        HELD.remove(player.getUUID());
        return false;
    }

    /**
     * {@code player} lifts the piece at {@code pos} (D278): it rises and glows, and stays at its spot until set. Refused
     * (false) while it moves, when it is lifted already (by anyone), when the player holds another piece (one lift per
     * player), and when it is not loaded or no piece.
     */
    public static boolean lift(ServerLevel level, BlockPos pos, Player player) {
        PuzzlePieceBlockEntity be = piece(level, pos);
        if (be == null || be.moving(level.getGameTime()) || be.getBlockState().getValue(LIFTED) || holdsAny(player)) return false;
        be.liftBy(level, player);
        HELD.put(player.getUUID(), new Held(level.dimension(), pos.immutable()));
        level.playSound(null, pos, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.3F, 1.9F);
        level.playSound(null, pos, SoundEvents.STONE_HIT, SoundSource.BLOCKS, 0.8F, 0.8F);
        return true;
    }

    /** Ends the lift of the piece at {@code pos}, where it lies (set back down). False when it was not lifted, not loaded or no piece. */
    public static boolean setDown(ServerLevel level, BlockPos pos) {
        PuzzlePieceBlockEntity be = piece(level, pos);
        if (be == null || !be.getBlockState().getValue(LIFTED)) return false;
        be.lower(level, true);
        return true;
    }

    /** The lift held by {@code player} at {@code pos} has ended: forgotten, unless the player has lifted another since. */
    static void forget(Player player, ResourceKey<Level> level, BlockPos pos) {
        if (player == null) return;
        Held h = HELD.get(player.getUUID());
        if (h != null && h.level() == level && h.pos().equals(pos)) HELD.remove(player.getUUID());
    }

    /**
     * Whether a piece may be set at {@code pos}: nothing there but air, a fluid or something replaceable (snow, grass, a
     * flame), which the piece clears; never a piece or any other block, nor a spot not loaded.
     */
    public static boolean free(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return false;
        BlockState s = level.getBlockState(pos);
        return s.isAir() || (s.canBeReplaced() && !s.hasBlockEntity() && !(s.getBlock() instanceof PuzzlePieceBlock));
    }

    /**
     * Moves the piece at {@code from} to the free spot {@code to} (as {@link #free}): the server sets it there with all
     * it carries (its kind, turn, weight, glyph, cells, home and roll) and empties {@code from}, in one call, so the
     * piece is never in two places and never an item; its lift ends, and the clients draw the 0.6 s arc from {@code from}.
     * Refused (false) while it moves, when either spot is not loaded, when {@code to} is not free, and for no piece.
     */
    public static boolean move(ServerLevel level, BlockPos from, BlockPos to) {
        PuzzlePieceBlockEntity be = piece(level, from);
        if (be == null || from.equals(to) || be.moving(level.getGameTime()) || !free(level, to)) return false;
        Carried c = carry(level, from);
        set(level, to, c, from);
        return true;
    }

    /**
     * As {@link #move(ServerLevel, BlockPos, BlockPos)}, the piece arriving set in a socket against the wall {@code socket}
     * (D419), or lying ({@link Socket#NONE}); in the same call, so it is never drawn the wrong way for a tick.
     */
    public static boolean move(ServerLevel level, BlockPos from, BlockPos to, Socket socket) {
        PuzzlePieceBlockEntity be = piece(level, from);
        if (be == null || from.equals(to) || be.moving(level.getGameTime()) || !free(level, to)) return false;
        Carried c = carry(level, from);
        set(level, to, new Carried(c.state().setValue(SOCKET, socket), c.tag()), from);
        return true;
    }

    /** Sets the piece at {@code pos} lying or set in a socket ({@link #SOCKET}); false when it is not loaded or no piece. */
    public static boolean setSocket(ServerLevel level, BlockPos pos, Socket socket) {
        PuzzlePieceBlockEntity be = piece(level, pos);
        if (be == null) return false;
        if (be.getBlockState().getValue(SOCKET) != socket) level.setBlock(pos, be.getBlockState().setValue(SOCKET, socket), Block.UPDATE_CLIENTS);
        return true;
    }

    /** A piece taken up for a move: its block state (at rest) and its saved tag. Never an item. */
    public record Carried(BlockState state, CompoundTag tag) {
    }

    /**
     * Takes the piece at {@code pos} out of the world (its lift ended), returning what it carries; the spot left empty.
     * For a rule that moves several pieces at once (the return): every piece taken must be {@link #set} again in the
     * same call, so none is lost and none is ever an item.
     */
    public static Carried carry(ServerLevel level, BlockPos pos) {
        PuzzlePieceBlockEntity be = piece(level, pos);
        if (be == null) throw new IllegalStateException("no piece at " + pos);
        if (be.getBlockState().getValue(LIFTED)) be.lower(level, false);
        Carried c = new Carried(be.getBlockState().setValue(LIFTED, false), be.saveWithoutMetadata());
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        return c;
    }

    /** Sets a carried piece at {@code to}, which came from {@code from} (the arc drawn from there; null: no arc). */
    public static void set(ServerLevel level, BlockPos to, Carried c, @Nullable BlockPos from) {
        level.setBlock(to, c.state(), Block.UPDATE_ALL);
        if (level.getBlockEntity(to) instanceof PuzzlePieceBlockEntity moved) {
            moved.load(c.tag());
            moved.arrived(level, from);
        }
    }

    /** Turns the cut stone or mould plate at {@code pos} a quarter clockwise (seen from above); false for any other kind, not loaded or no piece. */
    public static boolean turn(ServerLevel level, BlockPos pos) {
        PuzzlePieceBlockEntity be = piece(level, pos);
        if (be == null || !be.getBlockState().getValue(KIND).turns()) return false;
        be.turnTo(level, (be.getBlockState().getValue(TURN) + 1) & 3, be.getBlockState().getValue(FLIPPED));
        return true;
    }

    /**
     * Turns the cut stone or mould plate at {@code pos} to {@code turn} quarters (drawn turning from where it stood); false
     * for any other kind, not loaded or no piece.
     */
    public static boolean turnTo(ServerLevel level, BlockPos pos, int turn) {
        PuzzlePieceBlockEntity be = piece(level, pos);
        if (be == null || !be.getBlockState().getValue(KIND).turns()) return false;
        if (be.getBlockState().getValue(TURN) != (turn & 3)) be.turnTo(level, turn & 3, be.getBlockState().getValue(FLIPPED));
        return true;
    }

    /** D420: the lift of the piece at {@code pos} starts its {@link #LIFT_FOR_TICKS} again; false when it is not lifted, not loaded or no piece. */
    public static boolean keepLifted(ServerLevel level, BlockPos pos) {
        PuzzlePieceBlockEntity be = piece(level, pos);
        if (be == null || !be.getBlockState().getValue(LIFTED)) return false;
        be.heldFrom(level.getGameTime());
        return true;
    }

    /**
     * D421: the wall of the socket the cut stone at {@code pos} is cut for (null: none), so its first cell is drawn a
     * shade lighter as one faces that wall. False when it is not loaded or no piece.
     */
    public static boolean setWall(ServerLevel level, BlockPos pos, @Nullable Direction wall) {
        PuzzlePieceBlockEntity be = piece(level, pos);
        if (be == null) return false;
        be.setWall(level, wall != null && wall.getAxis().isHorizontal() ? wall : null);
        return true;
    }

    // ---- a cut stone's cells as one faces a socket (D419 to D421) ----------------------------------------------------

    /**
     * The cells a cut stone with {@code bits} (4 by 4, row by row from the north-west) and {@code turn} (quarters,
     * clockwise seen from above) shows to a player facing the wall in {@code wall}: each {row, column, bit}, rows going down
     * from the wall's top (the side toward the wall lying on the floor) and columns to the player's right, shifted so the
     * least row and column are 0, in reading order (the first is the stone's first cell). Tilting the stone up against the
     * wall keeps what the player sees looking down at it. Empty for no cells.
     */
    public static List<int[]> socketCells(int bits, int turn, Direction wall) {
        Direction right = wall.getClockWise();
        List<int[]> out = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            if ((bits >> i & 1) == 0) continue;
            int x = 2 * (i & 3) - 3, z = 2 * (i >> 2) - 3;
            for (int t = 0; t < (turn & 3); t++) {
                int nx = -z;
                z = x;
                x = nx;
            }
            out.add(new int[]{-(x * wall.getStepX() + z * wall.getStepZ()), x * right.getStepX() + z * right.getStepZ(), i});
        }
        if (out.isEmpty()) return out;
        int r0 = Integer.MAX_VALUE, c0 = Integer.MAX_VALUE;
        for (int[] c : out) {
            r0 = Math.min(r0, c[0]);
            c0 = Math.min(c0, c[1]);
        }
        for (int[] c : out) {
            c[0] = (c[0] - r0) / 2;
            c[1] = (c[1] - c0) / 2;
        }
        out.sort(Comparator.<int[]>comparingInt(c -> c[0]).thenComparingInt(c -> c[1]));
        return out;
    }

    /**
     * The bits (4 by 4, row by row from the north-west) of a cut stone that, at turn 0, shows {@code cells} ({row, column}
     * as {@link #socketCells}) to a player facing the wall in {@code wall}, laid in the middle of its tablet. The cells
     * must fit in 4 by 4.
     */
    public static int bitsFor(List<int[]> cells, Direction wall) {
        Direction right = wall.getClockWise();
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        int[][] xz = new int[cells.size()][];
        for (int k = 0; k < cells.size(); k++) {
            int r = cells.get(k)[0], c = cells.get(k)[1];
            int x = -r * wall.getStepX() + c * right.getStepX(), z = -r * wall.getStepZ() + c * right.getStepZ();
            xz[k] = new int[]{x, z};
            minX = Math.min(minX, x);
            minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x);
            maxZ = Math.max(maxZ, z);
        }
        int ox = (3 - (maxX - minX)) / 2, oz = (3 - (maxZ - minZ)) / 2, bits = 0;
        for (int[] p : xz) {
            int x = p[0] - minX + ox, z = p[1] - minZ + oz;
            if (x < 0 || x > 3 || z < 0 || z > 3) throw new IllegalArgumentException("a cut stone is at most 4 by 4");
            bits |= 1 << (z * 4 + x);
        }
        return bits;
    }

    /** Turns the mould plate at {@code pos} over; false for any other kind, not loaded or no piece. */
    public static boolean flip(ServerLevel level, BlockPos pos) {
        PuzzlePieceBlockEntity be = piece(level, pos);
        if (be == null || !be.getBlockState().getValue(KIND).flips()) return false;
        be.turnTo(level, be.getBlockState().getValue(TURN), !be.getBlockState().getValue(FLIPPED));
        return true;
    }

    /**
     * Sets what the piece at {@code pos} carries (for the structures and the rules): its weight (clamped 1 to 8), glyph
     * (0 to 15) and cells (a cut stone's 16 bits or a mould plate's 25, row by row). False when it is not loaded or no piece.
     */
    public static boolean setData(ServerLevel level, BlockPos pos, int weight, int glyph, int cells) {
        PuzzlePieceBlockEntity be = piece(level, pos);
        if (be == null) return false;
        be.setData(level, weight, glyph, cells);
        return true;
    }

    /** The weight of the piece at {@code pos} (1 to 8); 0 when it is not loaded or no piece. */
    public static int weight(ServerLevel level, BlockPos pos) {
        PuzzlePieceBlockEntity be = piece(level, pos);
        return be == null ? 0 : be.weight();
    }

    /** Where the piece at {@code pos} started (its home), or null when it has none yet, is not loaded or is no piece. */
    @Nullable
    public static BlockPos home(ServerLevel level, BlockPos pos) {
        PuzzlePieceBlockEntity be = piece(level, pos);
        return be == null ? null : be.home();
    }

    /** D284: a thunk as a piece is set. */
    static void thunk(ServerLevel level, BlockPos pos, float volume) {
        level.playSound(null, pos, SoundEvents.DEEPSLATE_PLACE, SoundSource.BLOCKS, volume, 0.7F);
        level.playSound(null, pos, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, volume * 0.6F, 0.5F);
    }

    /** The middle of the block at {@code pos}, for the 8-block reach. */
    static Vec3 middle(BlockPos pos) {
        return Vec3.atCenterOf(pos);
    }

    // ---- the block entity --------------------------------------------------------------------------------------------

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PuzzlePieceBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != DungeonBlocks.PUZZLE_PIECE_BLOCK_ENTITY.get()) return null;
        return (l, p, s, be) -> ((PuzzlePieceBlockEntity) be).serverTick((ServerLevel) l, s);
    }
}
