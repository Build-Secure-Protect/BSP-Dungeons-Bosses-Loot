package com.mrgregles.bsp_dungeons_bosses_loot.block;

import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;

/**
 * A Puzzle Piece's block entity (D278 to D280).
 *
 * <p><b>Saved</b> (and in the update tag, so the renderer draws it): what rolls per copy, the weight (1 to 8), the glyph
 * (0 to 15) and the cells (a cut stone's 16 bits or a mould plate's 25, row by row from the north-west corner). Saved
 * only: its <b>home</b>, the spot it stood on when its puzzle first knew it (the return sends it back there), and which
 * roll of the copy's seal it was last set for ({@link #roll}, a check value, never the seed). All of it travels with the
 * piece when it moves. A cut stone also keeps the wall of the socket it was cut for (D421: its first cell is drawn a shade
 * lighter as one faces that wall), saved and in the update tag.
 *
 * <p><b>For the clients</b> (the update tag, never saved): the last move (where from, as an offset, and when) for the
 * 0.6 s arc, the last lift and set-down for the 0.2 s rise, and the last turn for the quarter turn and the turn-over.
 *
 * <p><b>On the server</b>: who holds it lifted (never saved: a lift ends when the piece unloads, so a piece loaded
 * lifted with no one holding it is set down on its first tick); the lift ends after {@link PuzzlePieceBlock#LIFT_FOR_TICKS}
 * or when its player is more than {@link PuzzlePieceBlock#REACH} blocks away, logs out, dies, changes world or stops
 * counting. At the end of a move it thunks and asks its rule to look again ({@link PuzzleRules#look}). While its roll is
 * not the seal's at a working puzzle spot (the boss returned while it was not loaded, or it is new), it asks the rule to
 * catch it up ({@link PuzzleRules#catchUp}) on its first tick and every half second after, until the rule has set it for
 * the roll (the rule may need the whole room loaded first). Nothing is loaded for this.
 */
public class PuzzlePieceBlockEntity extends BlockEntity {
    private static final long NEVER = Long.MIN_VALUE / 2;
    /** How often a piece behind its copy's roll asks again, in ticks. */
    public static final int CATCH_UP_TICKS = 10;

    private int weight = PuzzlePieceBlock.MIN_WEIGHT;
    private int glyph;
    private int cells;
    @Nullable
    private BlockPos home;
    /** The roll of the copy's seal the piece was last set for (0: never set). */
    private int roll;
    /** The wall of the socket a cut stone is cut for (D421), or null. */
    @Nullable
    private Direction wall;

    private int fromX, fromY, fromZ;
    private long movedAt = NEVER;
    private long liftedAt = NEVER;
    /** When the lift's 10 s started (the lift, or a turn in the hand, D420); the server's own. */
    private long heldSince = NEVER;
    private long loweredAt = NEVER;
    private int turnFrom;
    private boolean flipFrom;
    private long turnedAt = NEVER;

    @Nullable
    private Player holder;
    private boolean settling;
    private boolean known;

    public PuzzlePieceBlockEntity(BlockPos pos, BlockState state) {
        super(DungeonBlocks.PUZZLE_PIECE_BLOCK_ENTITY.get(), pos, state);
    }

    public int weight() {
        return weight;
    }

    public int glyph() {
        return glyph;
    }

    public int cells() {
        return cells;
    }

    @Nullable
    public BlockPos home() {
        return home;
    }

    public int roll() {
        return roll;
    }

    @Nullable
    public Direction wall() {
        return wall;
    }

    @Nullable
    Player holder() {
        return holder;
    }

    /** Whether the piece is in its arc at game time {@code now}. */
    public boolean moving(long now) {
        return now < movedAt + PuzzlePieceBlock.MOVE_TICKS;
    }

    // ---- what the rules set ------------------------------------------------------------------------------------------

    /** Keeps that the piece was set for the roll {@code seed}. */
    public void setRoll(long seed) {
        int r = TurningPlinthBlockEntity.rollOf(seed);
        if (r != roll) {
            roll = r;
            setChanged();
        }
    }

    /** Gives the piece {@code home} as where it started (the rule's, for a piece that has none). */
    public void setHome(BlockPos home) {
        if (!home.equals(this.home)) {
            this.home = home.immutable();
            setChanged();
        }
    }

    void setData(ServerLevel level, int weight, int glyph, int cells) {
        this.weight = Mth.clamp(weight, PuzzlePieceBlock.MIN_WEIGHT, PuzzlePieceBlock.MAX_WEIGHT);
        this.glyph = glyph & 15;
        this.cells = cells & ((1 << 25) - 1);
        sync(level);
    }

    void setWall(ServerLevel level, @Nullable Direction wall) {
        if (wall != this.wall) {
            this.wall = wall;
            sync(level);
        }
    }

    /** The lift's 10 s start again at {@code now} (D420). */
    void heldFrom(long now) {
        heldSince = now;
    }

    void liftBy(ServerLevel level, Player player) {
        holder = player;
        liftedAt = level.getGameTime();
        heldSince = liftedAt;
        level.setBlock(worldPosition, getBlockState().setValue(PuzzlePieceBlock.LIFTED, true), Block.UPDATE_CLIENTS);
        sync(level);
    }

    /** Sets the lifted piece down where it lies; a thunk when {@code sound}. */
    void lower(ServerLevel level, boolean sound) {
        PuzzlePieceBlock.forget(holder, level.dimension(), worldPosition);
        holder = null;
        loweredAt = level.getGameTime();
        if (getBlockState().getValue(PuzzlePieceBlock.LIFTED)) {
            level.setBlock(worldPosition, getBlockState().setValue(PuzzlePieceBlock.LIFTED, false), Block.UPDATE_CLIENTS);
        }
        sync(level);
        if (sound) PuzzlePieceBlock.thunk(level, worldPosition, 0.5F);
    }

    /** Just set here by a move from {@code from} (null: no arc): the arc starts now. */
    void arrived(ServerLevel level, @Nullable BlockPos from) {
        long now = level.getGameTime();
        if (from != null) {
            fromX = from.getX() - worldPosition.getX();
            fromY = from.getY() - worldPosition.getY();
            fromZ = from.getZ() - worldPosition.getZ();
            movedAt = now;
            settling = true;
        }
        known = true; // its first tick has nothing to catch up: the rule moved it
        sync(level);
    }

    void turnTo(ServerLevel level, int turn, boolean flipped) {
        BlockState s = getBlockState();
        turnFrom = s.getValue(PuzzlePieceBlock.TURN);
        flipFrom = s.getValue(PuzzlePieceBlock.FLIPPED);
        turnedAt = level.getGameTime();
        level.setBlock(worldPosition, s.setValue(PuzzlePieceBlock.TURN, turn & 3).setValue(PuzzlePieceBlock.FLIPPED, flipped), Block.UPDATE_CLIENTS);
        sync(level);
    }

    // ---- the server --------------------------------------------------------------------------------------------------

    void serverTick(ServerLevel level, BlockState state) {
        long now = level.getGameTime();
        if (!known) {
            known = true;
            firstTick(level);
        }
        if (state.getValue(PuzzlePieceBlock.LIFTED) && liftEnds(level, now)) lower(level, false);
        if (settling && now >= movedAt + PuzzlePieceBlock.MOVE_TICKS) {
            settling = false;
            PuzzlePieceBlock.thunk(level, worldPosition, 0.9F);
            PuzzleRules.look(level, worldPosition);
        }
        if (Math.floorMod(now + worldPosition.asLong(), CATCH_UP_TICKS) == 0) catchUp(level, false);
    }

    /** Whether the lift ends at {@code now}: no one holds it, or 10 s have passed, or its player is gone, far or no longer counts. */
    private boolean liftEnds(ServerLevel level, long now) {
        Player p = holder;
        if (p == null || now >= heldSince + PuzzlePieceBlock.LIFT_FOR_TICKS) return true;
        if (p.isRemoved() || !p.isAlive() || p.level() != level || !MarkedTileBlock.counts(p)) return true;
        double reach = PuzzlePieceBlock.REACH;
        return p.position().distanceToSqr(PuzzlePieceBlock.middle(worldPosition)) > reach * reach;
    }

    /**
     * The first tick after loading: a piece loaded lifted is set down (no one holds it); in an arena copy that is all
     * (D286); at a working puzzle spot it catches up if behind and asks the rule to look, so the room shows its puzzle.
     */
    private void firstTick(ServerLevel level) {
        if (getBlockState().getValue(PuzzlePieceBlock.LIFTED) && holder == null) lower(level, false);
        DungeonCopy copy = CopyIndex.get(level).protectedCopy(worldPosition);
        if (copy == null || copy.arena() || !copy.parts().isPuzzleSpot(worldPosition)) return;
        catchUp(level, true);
    }

    /** Asks the rule to catch the piece up while its roll is not the seal's; then (or on the first tick) to look. */
    private void catchUp(ServerLevel level, boolean look) {
        CopyIndex index = CopyIndex.get(level);
        DungeonCopy copy = index.protectedCopy(worldPosition);
        if (copy == null || copy.arena() || !copy.parts().isPuzzleSpot(worldPosition)) return;
        CopySeal seal = index.seal(copy.id());
        if (seal == null) return;
        if (TurningPlinthBlockEntity.rollOf(seal.seed()) != roll) PuzzleRules.catchUp(level, worldPosition, seal.seed());
        else if (look) PuzzleRules.look(level, worldPosition);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level instanceof ServerLevel server) PuzzlePieceBlock.forget(holder, server.dimension(), worldPosition);
        holder = null;
    }

    // ---- the client --------------------------------------------------------------------------------------------------

    private void sync(ServerLevel level) {
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    private static float ease(float k) {
        k = Mth.clamp(k, 0, 1);
        return k * k * (3 - 2 * k);
    }

    /** How far through its arc the piece is at {@code time} (game time and part of a tick): 0 at the old spot, 1 at rest. */
    public float arcAt(float time) {
        return Mth.clamp((time - movedAt) / PuzzlePieceBlock.MOVE_TICKS, 0, 1);
    }

    /** Where the last move came from, as an offset from this block. */
    public int fromX() {
        return fromX;
    }

    public int fromY() {
        return fromY;
    }

    public int fromZ() {
        return fromZ;
    }

    /** How high the piece is raised at {@code time}: 0 at rest, 1 lifted, eased over the 0.2 s rise and set-down. */
    public float liftAt(float time) {
        if (getBlockState().getValue(PuzzlePieceBlock.LIFTED)) return ease((time - liftedAt) / PuzzlePieceBlock.LIFT_TICKS);
        return 1 - ease((time - loweredAt) / PuzzlePieceBlock.LIFT_TICKS);
    }

    /** The quarter turns drawn at {@code time}, eased from the last turn's start over 0.3 s. */
    public float turnAt(float time) {
        int now = getBlockState().getValue(PuzzlePieceBlock.TURN);
        float k = ease((time - turnedAt) / 6F);
        if (k >= 1) return now;
        int d = ((now - turnFrom) % 4 + 4) % 4;
        if (d == 3) d = -1;
        return turnFrom + d * k;
    }

    /** How far turned over at {@code time}: 0 face up, 1 over, eased over 0.3 s. */
    public float flipAt(float time) {
        boolean now = getBlockState().getValue(PuzzlePieceBlock.FLIPPED);
        float k = ease((time - turnedAt) / 6F);
        float a = flipFrom ? 1 : 0, b = now ? 1 : 0;
        return a + (b - a) * k;
    }

    /** The arc leaves the block: the box grows to the spot it came from and the height it rises to. */
    @Override
    public AABB getRenderBoundingBox() {
        AABB box = new AABB(worldPosition).expandTowards(0, 1, 0);
        // a stone set in a socket is drawn over up to 4 by 4 tiles from its first cell (D419)
        if (getBlockState().getValue(PuzzlePieceBlock.SOCKET) != PuzzlePieceBlock.Socket.NONE) box = box.inflate(4);
        if (fromX != 0 || fromY != 0 || fromZ != 0) box = box.minmax(new AABB(worldPosition.offset(fromX, fromY, fromZ)).expandTowards(0, 1, 0));
        return box;
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        writeShape(tag);
        tag.putIntArray("from", new int[]{fromX, fromY, fromZ});
        tag.putLong("moved", movedAt);
        tag.putLong("lifted", liftedAt);
        tag.putLong("lowered", loweredAt);
        tag.putInt("turnFrom", turnFrom);
        tag.putBoolean("flipFrom", flipFrom);
        tag.putLong("turned", turnedAt);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    private void writeShape(CompoundTag tag) {
        tag.putInt("weight", weight);
        tag.putInt("glyph", glyph);
        tag.putInt("cells", cells);
        tag.putInt("wall", wall == null ? -1 : wall.get2DDataValue());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("weight", Tag.TAG_INT)) weight = Mth.clamp(tag.getInt("weight"), PuzzlePieceBlock.MIN_WEIGHT, PuzzlePieceBlock.MAX_WEIGHT);
        if (tag.contains("glyph", Tag.TAG_INT)) glyph = tag.getInt("glyph") & 15;
        if (tag.contains("cells", Tag.TAG_INT)) cells = tag.getInt("cells") & ((1 << 25) - 1);
        if (tag.contains("wall", Tag.TAG_INT)) wall = tag.getInt("wall") < 0 ? null : Direction.from2DDataValue(tag.getInt("wall"));
        if (tag.contains("home", Tag.TAG_COMPOUND)) home = NbtUtils.readBlockPos(tag.getCompound("home"));
        if (tag.contains("roll", Tag.TAG_INT)) roll = tag.getInt("roll");
        if (tag.contains("moved", Tag.TAG_LONG)) {
            int[] f = tag.getIntArray("from");
            if (f.length == 3) {
                fromX = f[0];
                fromY = f[1];
                fromZ = f[2];
            }
            movedAt = tag.getLong("moved");
            liftedAt = tag.getLong("lifted");
            loweredAt = tag.getLong("lowered");
            turnFrom = tag.getInt("turnFrom") & 3;
            flipFrom = tag.getBoolean("flipFrom");
            turnedAt = tag.getLong("turned");
        }
    }

    /** Saved: the shape (weight, glyph, cells), the home and the roll; never a lift or a move. */
    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        writeShape(tag);
        if (home != null) tag.put("home", NbtUtils.writeBlockPos(home));
        if (roll != 0) tag.putInt("roll", roll);
    }
}
