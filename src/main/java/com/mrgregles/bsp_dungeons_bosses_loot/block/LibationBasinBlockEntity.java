package com.mrgregles.bsp_dungeons_bosses_loot.block;

import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;

/**
 * A Libation Basin's block entity (D271, D282). The size, the water and the choice are the block state; this keeps:
 *
 * <p><b>Saved</b>: only which roll of the copy's seal the basin was last set for ({@link #roll}, a check value of the seed,
 * never the seed or an answer). While its roll is not the seal's at a working puzzle spot (the boss returned while it was
 * not loaded, or it is new), it asks the rule to catch it up ({@link PuzzleRules#catchUp}) on its first tick and every half
 * second after, until the rule has set it for the roll (the rule needs the whole room loaded). Nothing is loaded for this.
 *
 * <p><b>For the clients</b> (the update tag, never saved): the last change of its water (the level it had, the game time
 * it began) for the renderer's water falling and rising over {@link LibationBasinBlock#POUR_TICKS}, where the water came
 * from (the giver, as an offset) for the arc of drops and the splash, and when it was chosen (the rim's glow).
 *
 * <p><b>On the server</b>: who has chosen it (never saved: a choice ends when the basin unloads); the choice ends after
 * {@link LibationBasinBlock#CHOOSE_FOR_TICKS} or when its player is more than {@link LibationBasinBlock#REACH} blocks
 * away, logs out, dies, changes world or stops counting. At the end of a pour into it, it splashes and asks its rule to
 * look again ({@link PuzzleRules#look}).
 */
public class LibationBasinBlockEntity extends BlockEntity {
    private static final long NEVER = Long.MIN_VALUE / 2;
    /** How often a basin behind its copy's roll asks again, in ticks. */
    public static final int CATCH_UP_TICKS = 10;

    /** The roll of the copy's seal the basin was last set for (0: never set). */
    private int roll;

    private int previous;
    private long changedAt = NEVER;
    private boolean poured;
    private int fromX, fromY, fromZ;
    private long chosenAt = NEVER;

    @Nullable
    private Player chooser;
    private boolean settling;
    private boolean known;

    public LibationBasinBlockEntity(BlockPos pos, BlockState state) {
        super(DungeonBlocks.LIBATION_BASIN_BLOCK_ENTITY.get(), pos, state);
    }

    public int roll() {
        return roll;
    }

    @Nullable
    Player chooser() {
        return chooser;
    }

    /** Whether the basin pours or is poured into at game time {@code now} (also while a start fills or drains it). */
    public boolean pouring(long now) {
        return now < changedAt + LibationBasinBlock.POUR_TICKS;
    }

    // ---- what the rules set ------------------------------------------------------------------------------------------

    /** Keeps that the basin was set for the roll {@code seed}. */
    public void setRoll(long seed) {
        int r = TurningPlinthBlockEntity.rollOf(seed);
        if (r != roll) {
            roll = r;
            setChanged();
        }
    }

    void chooseBy(ServerLevel level, Player player) {
        chooser = player;
        chosenAt = level.getGameTime();
        level.setBlock(worldPosition, getBlockState().setValue(LibationBasinBlock.CHOSEN, true), Block.UPDATE_CLIENTS);
        sync(level);
    }

    void unchoose(ServerLevel level) {
        LibationBasinBlock.forget(chooser, level.dimension(), worldPosition);
        chooser = null;
        if (getBlockState().getValue(LibationBasinBlock.CHOSEN)) {
            level.setBlock(worldPosition, getBlockState().setValue(LibationBasinBlock.CHOSEN, false), Block.UPDATE_CLIENTS);
        }
        sync(level);
    }

    /** Sets the water to {@code water} over a pour's time, from the basin at {@code from} (null: a start filling or draining it). */
    void changeTo(ServerLevel level, int water, @Nullable BlockPos from) {
        BlockState state = getBlockState();
        previous = LibationBasinBlock.levelOf(state);
        changedAt = level.getGameTime();
        poured = from != null;
        if (from != null) {
            fromX = from.getX() - worldPosition.getX();
            fromY = from.getY() - worldPosition.getY();
            fromZ = from.getZ() - worldPosition.getZ();
        }
        settling = true;
        known = true; // its first tick has nothing to catch up: the rule set it
        level.setBlock(worldPosition, state.setValue(LibationBasinBlock.LEVEL, Mth.clamp(water, 0, state.getValue(LibationBasinBlock.SIZE))), Block.UPDATE_CLIENTS);
        sync(level);
    }

    // ---- the server --------------------------------------------------------------------------------------------------

    void serverTick(ServerLevel level, BlockState state) {
        long now = level.getGameTime();
        if (!known) {
            known = true;
            firstTick(level);
        }
        if (getBlockState().getValue(LibationBasinBlock.CHOSEN) && choiceEnds(level, now)) unchoose(level);
        if (settling && now >= changedAt + LibationBasinBlock.POUR_TICKS) {
            settling = false;
            if (poured) level.playSound(null, worldPosition, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 0.4F, 1.4F);
            PuzzleRules.look(level, worldPosition);
        }
        if (Math.floorMod(now + worldPosition.asLong(), CATCH_UP_TICKS) == 0) catchUp(level, false);
    }

    /** Whether the choice ends at {@code now}: no one holds it, or 10 s have passed, or its player is gone, far or no longer counts. */
    private boolean choiceEnds(ServerLevel level, long now) {
        Player p = chooser;
        if (p == null || now >= chosenAt + LibationBasinBlock.CHOOSE_FOR_TICKS) return true;
        if (p.isRemoved() || !p.isAlive() || p.level() != level || !MarkedTileBlock.counts(p)) return true;
        double reach = LibationBasinBlock.REACH;
        return p.position().distanceToSqr(LibationBasinBlock.middle(worldPosition)) > reach * reach;
    }

    /**
     * The first tick after loading: a basin loaded chosen is set down (no one holds it); in an arena copy it stands dark
     * (D286); at a working puzzle spot it catches up if behind and asks the rule to look, so the room shows its puzzle.
     */
    private void firstTick(ServerLevel level) {
        if (getBlockState().getValue(LibationBasinBlock.CHOSEN) && chooser == null) unchoose(level);
        DungeonCopy copy = CopyIndex.get(level).protectedCopy(worldPosition);
        if (copy == null || !copy.parts().isPuzzleSpot(worldPosition)) return;
        if (copy.arena()) {
            LibationBasinBlock.setLight(level, worldPosition, LibationBasinBlock.Light.DIM);
            return;
        }
        catchUp(level, true);
    }

    /** Asks the rule to catch the basin up while its roll is not the seal's; then (or on the first tick) to look. */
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
        if (level instanceof ServerLevel server) LibationBasinBlock.forget(chooser, server.dimension(), worldPosition);
        chooser = null;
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

    /** The water drawn at {@code time} (game time and part of a tick), in measures: eased from the last level to the present over the pour. */
    public float waterAt(float time) {
        float now = LibationBasinBlock.levelOf(getBlockState());
        float k = ease((time - changedAt - 2) / (LibationBasinBlock.POUR_TICKS - 4F));
        return previous + (now - previous) * k;
    }

    /** How bright the chosen rim glows at {@code time}: 0 to 1 over 0.2 s while chosen, 0 when not. */
    public float glowAt(float time) {
        if (!getBlockState().getValue(LibationBasinBlock.CHOSEN)) return 0;
        return ease((time - chosenAt) / 4F);
    }

    /**
     * The pour's drops, drawn by the basin poured into: an arc of falling water from the giver's lip to this basin's water
     * over the pour, and a splash where it lands. Nothing on the server.
     */
    void clientTick(Level level) {
        if (!poured) return;
        long now = level.getGameTime();
        float k = (now - changedAt) / (float) LibationBasinBlock.POUR_TICKS;
        if (k < 0 || k > 1) return;
        double sx = worldPosition.getX() + fromX + 0.5, sy = worldPosition.getY() + fromY + 1.0, sz = worldPosition.getZ() + fromZ + 0.5;
        double ex = worldPosition.getX() + 0.5, ez = worldPosition.getZ() + 0.5;
        double ey = worldPosition.getY() + (LibationBasinBlock.RIM - getBlockState().getValue(LibationBasinBlock.SIZE) + waterAt(now)) / 16.0;
        for (int d = 0; d < 3; d++) {
            double u = Mth.clamp(k * 1.3 - d * 0.1, 0, 1);
            if (u <= 0 || u >= 1) continue;
            double x = Mth.lerp(u, sx, ex), z = Mth.lerp(u, sz, ez), y = Mth.lerp(u, sy, ey) + 0.75 * Math.sin(Math.PI * u);
            level.addParticle(ParticleTypes.FALLING_WATER, x, y, z, 0, 0, 0);
        }
        if (k > 0.35) level.addParticle(ParticleTypes.SPLASH, ex + (level.random.nextDouble() - 0.5) * 0.4, ey + 0.05, ez + (level.random.nextDouble() - 0.5) * 0.4, 0, 0.05, 0);
    }

    /** The drops leave the block: the box grows to the giver and over both. */
    @Override
    public AABB getRenderBoundingBox() {
        AABB box = new AABB(worldPosition).expandTowards(0, 1, 0);
        if (poured) box = box.minmax(new AABB(worldPosition.offset(fromX, fromY, fromZ)).expandTowards(0, 1, 0));
        return box;
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("previous", previous);
        tag.putLong("changed", changedAt);
        tag.putBoolean("poured", poured);
        tag.putIntArray("from", new int[]{fromX, fromY, fromZ});
        tag.putLong("chosen", chosenAt);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** The saved tag holds only the roll; the update tag only what the renderer and the drops draw. */
    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("roll", Tag.TAG_INT)) roll = tag.getInt("roll");
        if (tag.contains("changed", Tag.TAG_LONG)) {
            previous = Mth.clamp(tag.getInt("previous"), 0, LibationBasinBlock.MAX_SIZE);
            changedAt = tag.getLong("changed");
            poured = tag.getBoolean("poured");
            int[] f = tag.getIntArray("from");
            if (f.length == 3) {
                fromX = f[0];
                fromY = f[1];
                fromZ = f[2];
            }
            chosenAt = tag.getLong("chosen");
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (roll != 0) tag.putInt("roll", roll);
    }
}
