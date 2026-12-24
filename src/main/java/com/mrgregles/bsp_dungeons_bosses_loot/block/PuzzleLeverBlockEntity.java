package com.mrgregles.bsp_dungeons_bosses_loot.block;

import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Notch;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Ways;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/**
 * A Puzzle Lever's block entity (D275, D277). For the clients it keeps the last throw (the notch it left, the game time
 * it started), so the renderer swings the handle through {@link PuzzleLeverBlock#THROW_TICKS}; that goes in the update
 * tag and is not saved (the notch is the block state).
 *
 * <p>What is saved: the notch it came from, so a three-way lever at "both" goes on the way it was going (D277) after a
 * reload; and which roll of the copy's seal it was last set for ({@link #roll}, a check value, never the seed). On its first
 * tick after loading, a lever at a working puzzle spot whose roll is not the seal's asks the copy's rule to catch it up
 * ({@link PuzzleRules#catchUp}: the boss returned while its chunk was not loaded, D116), and asks the rule to look again
 * ({@link PuzzleRules#look}), so the room shows its puzzle once it is all loaded. Nothing is loaded for this.
 *
 * <p>On the server it asks the rule to look again when a throw ends, and springs a pull back {@link PuzzleLeverBlock#HOLD_TICKS}
 * after its throw (at once when it was loaded standing out).
 */
public class PuzzleLeverBlockEntity extends BlockEntity {
    private static final long NEVER = Long.MIN_VALUE / 2;

    private Notch from = Notch.LEFT;
    private long thrownAt = NEVER;
    private long busyUntil = NEVER;
    private long springAt = NEVER;
    private boolean settling;
    @Nullable
    private Notch came;
    /** The roll of the copy's seal the lever was last set for (0: never set). */
    private int roll;
    private boolean known;

    public PuzzleLeverBlockEntity(BlockPos pos, BlockState state) {
        super(DungeonBlocks.PUZZLE_LEVER_BLOCK_ENTITY.get(), pos, state);
    }

    /** The notch the last throw left. */
    public Notch from() {
        return from;
    }

    /** The game time the last throw started. */
    public long thrownAt() {
        return thrownAt;
    }

    /** The notch the lever came to its notch from (null: not known, as a new or rolled lever). */
    @Nullable
    public Notch came() {
        return came;
    }

    /** Whether the lever is moving at game time {@code now}: in a throw, or a pull out or on its way back. */
    public boolean moving(long now) {
        return now < busyUntil;
    }

    public int roll() {
        return roll;
    }

    void setRoll(long seed) {
        int r = TurningPlinthBlockEntity.rollOf(seed);
        if (r != roll) {
            roll = r;
            setChanged();
        }
    }

    // ---- the server --------------------------------------------------------------------------------------------------

    /** Throws the handle to {@code to} from where it stands and tells the clients; a pull thrown out springs back later. */
    void throwTo(ServerLevel level, Notch to, boolean clack) {
        BlockState state = getBlockState();
        Notch at = state.getValue(PuzzleLeverBlock.NOTCH);
        if (to == at) return;
        long now = level.getGameTime();
        from = at;
        came = at;
        thrownAt = now;
        settling = true;
        boolean pulledOut = state.getValue(PuzzleLeverBlock.WAYS) == Ways.PULL && to == Notch.RIGHT;
        busyUntil = now + PuzzleLeverBlock.THROW_TICKS + (pulledOut ? PuzzleLeverBlock.HOLD_TICKS + PuzzleLeverBlock.THROW_TICKS : 0);
        springAt = pulledOut ? now + PuzzleLeverBlock.THROW_TICKS + PuzzleLeverBlock.HOLD_TICKS : NEVER;
        level.setBlock(worldPosition, state.setValue(PuzzleLeverBlock.NOTCH, to), Block.UPDATE_CLIENTS);
        sync(level);
        if (clack) PuzzleLeverBlock.clack(level, worldPosition);
        else PuzzleLeverBlock.ratchet(level, worldPosition);
    }

    /** Sets the lever to {@code to} as a rolled start: thrown there if it stands elsewhere, the way back from both to the left. */
    void setTo(ServerLevel level, Notch to) {
        if (getBlockState().getValue(PuzzleLeverBlock.NOTCH) != to) throwTo(level, to, true);
        // a rolled pull at left is at rest: no spring is due
        if (to != Notch.RIGHT) springAt = NEVER;
        if (came != null) {
            came = null;
            setChanged();
        }
    }

    void serverTick(ServerLevel level, BlockState state) {
        long now = level.getGameTime();
        if (!known) {
            known = true;
            catchUp(level);
        }
        if (settling && now >= thrownAt + PuzzleLeverBlock.THROW_TICKS) {
            settling = false;
            PuzzleRules.look(level, worldPosition);
        }
        state = getBlockState();
        if (state.getValue(PuzzleLeverBlock.WAYS) == Ways.PULL && state.getValue(PuzzleLeverBlock.NOTCH) == Notch.RIGHT && now >= springAt) {
            throwTo(level, Notch.LEFT, false);
        }
    }

    /**
     * The first tick after loading: in an arena copy the lever stands dark (D286); at a working puzzle spot whose roll is
     * not the seal's, the rule catches it up; at a working spot the rule looks again. Elsewhere (decoration) nothing.
     */
    private void catchUp(ServerLevel level) {
        CopyIndex index = CopyIndex.get(level);
        DungeonCopy copy = index.protectedCopy(worldPosition);
        if (copy == null || !copy.parts().isPuzzleSpot(worldPosition)) return;
        if (copy.arena()) {
            PuzzleLeverBlock.setLight(level, worldPosition, PuzzleLeverBlock.Light.DIM);
            return;
        }
        CopySeal seal = index.seal(copy.id());
        if (seal == null) return;
        if (TurningPlinthBlockEntity.rollOf(seal.seed()) != roll) {
            PuzzleRules.catchUp(level, worldPosition, seal.seed());
            setRoll(seal.seed());
        }
        PuzzleRules.look(level, worldPosition);
    }

    // ---- the client --------------------------------------------------------------------------------------------------

    private void sync(ServerLevel level) {
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /**
     * The handle's lean at {@code time} (game time and part of a tick): -1 left, 0 upright, 1 right; the last throw eased
     * in and out over {@link PuzzleLeverBlock#THROW_TICKS}, at rest the block state's notch.
     */
    public float leanAt(float time) {
        Notch now = getBlockState().getValue(PuzzleLeverBlock.NOTCH);
        float k = Mth.clamp((time - thrownAt) / PuzzleLeverBlock.THROW_TICKS, 0, 1);
        if (k >= 1 || from == now) return now.lean();
        float eased = k * k * (3 - 2 * k);
        return from.lean() + (now.lean() - from.lean()) * eased;
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("from", from.ordinal());
        tag.putLong("thrown", thrownAt);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** The saved tag holds only the roll and the notch it came from; the update tag only what the renderer draws. */
    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("roll", Tag.TAG_INT)) roll = tag.getInt("roll");
        if (tag.contains("came", Tag.TAG_INT)) came = notch(tag.getInt("came"));
        if (tag.contains("thrown", Tag.TAG_LONG)) {
            from = notch(tag.getInt("from"));
            thrownAt = tag.getLong("thrown");
        }
    }

    private static Notch notch(int i) {
        Notch[] all = Notch.values();
        return all[Mth.clamp(i, 0, all.length - 1)];
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (roll != 0) tag.putInt("roll", roll);
        if (came != null) tag.putInt("came", came.ordinal());
    }
}
