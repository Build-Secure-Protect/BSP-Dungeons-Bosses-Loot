package com.mrgregles.bsp_dungeons_bosses_loot.block;

import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapNearby;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.Arrays;

/**
 * A Turning Plinth's block entity (D273, D274). For the clients it keeps the last turn (the step it started from, how
 * many steps, the game time it started), so the renderer turns the top in {@link TurningPlinthBlock#TURN_TICKS}; and, on
 * the shard's plinth, the beam the light of the shard's rule worked out (its points, at most {@link #MAX_POINTS}),
 * drawn by the renderer. Both go in the update tag; neither is saved (the step is the block state; the beam is worked
 * out again when a player comes near).
 *
 * <p>What is saved is only which roll of the copy's seal the plinth was last set for ({@link #roll}: a check value made
 * from the seed, never the seed). On its first tick after loading, a plinth at a working puzzle spot whose roll is not
 * the seal's asks the copy's rule to catch it up ({@link PuzzleRules#catchUp}): the boss returned while its chunk was
 * not loaded (D116), or the copy is new. Nothing is loaded for this.
 *
 * <p>On the server it also clicks once per step as it turns, asks the rule to look again when a turn ends
 * ({@link PuzzleRules#look}), and on the shard's plinth asks the rule to look every {@link #LOOK_TICKS} (0.5 s) while a
 * player is within {@link #NEAR} blocks (rule 7), so a block set in the light's way, or taken out of it, is seen.
 */
public class TurningPlinthBlockEntity extends BlockEntity {
    /** D282: the beam goes at most 24 blocks: with its start, its end and a turn at each mirror, never more points than these. */
    public static final int MAX_POINTS = 26;
    /** The shard's plinth looks again every 0.5 s while a player is this near (rule 7, as the vault door and the altar). */
    public static final int LOOK_TICKS = 10;
    public static final double NEAR = 32;
    private static final long NEVER = Long.MIN_VALUE / 2;

    private int from;
    private int steps;
    private long turnedAt = NEVER;
    private boolean settling;
    private int clicked;
    private int[] beam = new int[0];
    /** The roll of the copy's seal the plinth was last set for (0: never set). */
    private int roll;
    private boolean known;

    public TurningPlinthBlockEntity(BlockPos pos, BlockState state) {
        super(DungeonBlocks.TURNING_PLINTH_BLOCK_ENTITY.get(), pos, state);
    }

    /** The step the last turn started from. */
    public int from() {
        return from;
    }

    /** How many steps the last turn took, clockwise for more than 0. */
    public int steps() {
        return steps;
    }

    /** The game time the last turn started. */
    public long turnedAt() {
        return turnedAt;
    }

    /** The beam's points, {x, z} pairs in half blocks from the plinth's middle (a copy). */
    public int[] beam() {
        return beam.clone();
    }

    /** Whether a turn is still under way at game time {@code now}. */
    public boolean turning(long now) {
        return steps != 0 && now >= turnedAt && now < turnedAt + TurningPlinthBlock.TURN_TICKS;
    }

    /** The check value kept for the roll {@code seed} (never 0, never the seed itself). */
    public static int rollOf(long seed) {
        long h = seed * 0x9E3779B97F4A7C15L;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        int v = (int) (h ^ (h >>> 32));
        return v == 0 ? 1 : v;
    }

    public int roll() {
        return roll;
    }

    void setRoll(long seed) {
        int r = rollOf(seed);
        if (r != roll) {
            roll = r;
            setChanged();
        }
    }

    // ---- the server --------------------------------------------------------------------------------------------------

    /** Turns the top by {@code by} steps from where it stands, and tells the clients. */
    boolean turnBy(ServerLevel level, int by) {
        if (by == 0) return true;
        BlockState state = getBlockState();
        int at = state.getValue(TurningPlinthBlock.TURN);
        from = at;
        steps = by;
        turnedAt = level.getGameTime();
        settling = true;
        clicked = 0;
        level.setBlock(worldPosition, state.setValue(TurningPlinthBlock.TURN, TurningPlinthBlock.step(at + by)), Block.UPDATE_CLIENTS);
        sync(level);
        TurningPlinthBlock.grind(level, worldPosition);
        return true;
    }

    void setBeam(ServerLevel level, int[] path) {
        int[] next = path.length > 2 * MAX_POINTS ? Arrays.copyOf(path, 2 * MAX_POINTS) : path.clone();
        if (Arrays.equals(next, beam)) return;
        beam = next;
        sync(level);
    }

    void serverTick(ServerLevel level, BlockState state) {
        long now = level.getGameTime();
        if (!known) {
            known = true;
            catchUp(level);
        }
        if (settling) {
            int n = Math.abs(steps);
            int done = (int) Math.min(n, (now - turnedAt) * n / TurningPlinthBlock.TURN_TICKS);
            if (done > clicked) {
                clicked = done;
                level.playSound(null, worldPosition, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.5F, 0.6F);
            }
            if (now >= turnedAt + TurningPlinthBlock.TURN_TICKS) {
                settling = false;
                PuzzleRules.look(level, worldPosition);
            }
        }
        if (state.getValue(TurningPlinthBlock.TOP) == TurningPlinthBlock.Top.SHARD && Math.floorMod(now, LOOK_TICKS) == 0
                && TrapNearby.playerNear(level, worldPosition, NEAR)) {
            PuzzleRules.look(level, worldPosition);
        }
    }

    /**
     * The first tick after loading: in an arena copy the plinth stands dim with no beam (D286); at a working puzzle spot
     * whose roll is not the seal's, the rule catches it up. Elsewhere (decoration) nothing changes.
     */
    private void catchUp(ServerLevel level) {
        CopyIndex index = CopyIndex.get(level);
        DungeonCopy copy = index.protectedCopy(worldPosition);
        if (copy == null || !copy.parts().isPuzzleSpot(worldPosition)) return;
        if (copy.arena()) {
            TurningPlinthBlock.setLight(level, worldPosition, TurningPlinthBlock.Light.DIM);
            setBeam(level, new int[0]);
            return;
        }
        CopySeal seal = index.seal(copy.id());
        if (seal == null || rollOf(seal.seed()) == roll) return;
        PuzzleRules.catchUp(level, worldPosition, seal.seed());
        setRoll(seal.seed());
    }

    // ---- the client --------------------------------------------------------------------------------------------------

    private void sync(ServerLevel level) {
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /**
     * The top's angle at {@code time} (game time and part of a tick), in steps: the last turn eased in and out over
     * {@link TurningPlinthBlock#TURN_TICKS}, at rest the block state's step.
     */
    public float angleAt(float time) {
        int now = getBlockState().getValue(TurningPlinthBlock.TURN);
        if (steps == 0 || TurningPlinthBlock.step(from + steps) != now) return now;
        float k = Mth.clamp((time - turnedAt) / TurningPlinthBlock.TURN_TICKS, 0, 1);
        if (k >= 1) return now;
        float eased = k * k * (3 - 2 * k);
        return from + steps * eased;
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("from", from);
        tag.putInt("steps", steps);
        tag.putLong("turned", turnedAt);
        tag.putIntArray("beam", beam);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** The saved tag holds only the roll; the update tag only what the renderer draws. */
    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("roll", Tag.TAG_INT)) roll = tag.getInt("roll");
        if (tag.contains("turned", Tag.TAG_LONG)) {
            from = tag.getInt("from");
            steps = tag.getInt("steps");
            turnedAt = tag.getLong("turned");
            int[] b = tag.getIntArray("beam");
            beam = b.length > 2 * MAX_POINTS ? Arrays.copyOf(b, 2 * MAX_POINTS) : b;
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (roll != 0) tag.putInt("roll", roll);
    }

    /** The plinth and its top; the shard's plinth's box grows to hold its beam. */
    @Override
    public AABB getRenderBoundingBox() {
        AABB box = new AABB(worldPosition).expandTowards(0, 0.4, 0);
        for (int i = 0; i + 1 < beam.length; i += 2) {
            double x = worldPosition.getX() + 0.5 + beam[i] / 2.0, z = worldPosition.getZ() + 0.5 + beam[i + 1] / 2.0;
            box = box.minmax(new AABB(x - 0.5, worldPosition.getY(), z - 0.5, x + 0.5, worldPosition.getY() + 1.4, z + 0.5));
        }
        return box;
    }
}
