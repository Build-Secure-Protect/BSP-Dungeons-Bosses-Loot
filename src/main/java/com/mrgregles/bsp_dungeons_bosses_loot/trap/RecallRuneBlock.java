package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import com.mrgregles.bsp_dungeons_bosses_loot.compat.BspCore;
import com.mrgregles.bsp_dungeons_bosses_loot.compat.BspInventorySync;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.MemoryMark;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The Recall Rune (Trap Blocks brief, section 1; the glyph circle look, D107): a floor rune. A player who steps on an
 * armed rune is sent back, after a {@link #CHARGE_TICKS} charge, to the newest Memory Stone mark they hold in this
 * dungeon copy, or to the copy's entrance when they hold none (D117). They are sent from wherever they stand when the
 * charge ends, as long as that is still inside the copy. Then the rune rests {@link #REST_TICKS} for that player.
 *
 * <p>Who it answers to: only a player, standing on it or riding something that stands on it. Mobs, items and arrows do
 * nothing; nor do players in creative or spectator mode, dead or sleeping players (D134, D137, D143), or a player whose
 * items are still arriving from another server.
 *
 * <p>The movement rules ({@link #send}), all checked when the charge ends, in this order:
 * <ol>
 *   <li>the player is still in this level and inside the rune's copy; the target is that copy's own mark or entrance,
 *   inside its bounds: nothing crosses copies, levels or servers;</li>
 *   <li>the Warp Ward first: if BSP-Core answers (or cannot be asked, D130), its words go on the action bar and nothing
 *   happens;</li>
 *   <li>the target's chunk must be loaded: it is read with {@code getChunkNow}, which never loads or waits for one;
 *   unloaded, the rune fizzles with a message;</li>
 *   <li>the two blocks at the target must be free (nothing to collide with, no lava), or it fizzles with a message, so
 *   nobody is ever put in a wall;</li>
 *   <li>a rider is dismounted and anything riding the player is put off; only the player is sent, and their fall
 *   distance resets. Nothing else about them changes.</li>
 * </ol>
 */
public class RecallRuneBlock extends TrapBlock implements EntityBlock {
    /** The charge before the send: 0.5 s (D114). */
    public static final int CHARGE_TICKS = 10;
    /** The rest after a send, for that player on this rune: 3 s (D114). */
    public static final int REST_TICKS = 60;

    /** What came of a charge. */
    public enum Outcome {
        /** Sent to the target. */
        SENT,
        /** Not sent, silently: the player left the copy or the level, died, slept, or turned to creative or spectator. */
        LEFT_ALONE,
        /** Not sent, silently: the player's items are still arriving from another server. */
        SYNCING,
        /** The Warp Ward stopped it (or could not be asked). */
        WARD,
        /** No mark and no entrance in this copy. */
        NO_WAY_BACK,
        /** The target's chunk is not loaded. */
        UNLOADED,
        /** The two blocks at the target are not free. */
        BLOCKED
    }

    /** A charge's outcome, the words shown on the action bar (or null), and the target it was for (or null). */
    public record Result(Outcome outcome, @Nullable Component message, @Nullable BlockPos target) {
    }

    public RecallRuneBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    /** Whether the rune would ever send {@code player}: alive, awake, not in creative or spectator mode. */
    public static boolean sendable(Player player) {
        return player.isAlive() && !player.isSleeping() && !player.isSpectator() && !player.isCreative();
    }

    /**
     * The player a step on the rune is for: the entity itself when it is a player, or a player riding it (a player on a
     * horse stands on the rune through the horse). Anything else: null.
     */
    @Nullable
    public static ServerPlayer playerOf(Entity entity) {
        if (entity instanceof ServerPlayer player) return player;
        for (Entity rider : entity.getIndirectPassengers()) {
            if (rider instanceof ServerPlayer player) return player;
        }
        return null;
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        super.stepOn(level, pos, state, entity);
        if (!(level instanceof ServerLevel server) || !isArmed(state)) return;
        ServerPlayer player = playerOf(entity);
        if (player == null) return;
        if (level.getBlockEntity(pos) instanceof RecallRuneBlockEntity rune) rune.startCharge(server, pos, state, player);
    }

    /**
     * The copy the rune at {@code rune} sends {@code player} within: the one (of lowest id, should copies overlap) that
     * holds both the rune and where the player stands. Null when there is none.
     */
    @Nullable
    public static DungeonCopy copyFor(ServerLevel level, BlockPos rune, Player player) {
        List<DungeonCopy> copies = new ArrayList<>(CopyIndex.get(level).copiesAt(rune));
        copies.sort(Comparator.comparingInt(DungeonCopy::id));
        for (DungeonCopy copy : copies) {
            if (copy.contains(player.blockPosition())) return copy;
        }
        return null;
    }

    /**
     * Where the player would be sent: their newest live mark in the copy, else its entrance, else null. Read from
     * memory only.
     */
    @Nullable
    public static BlockPos targetFor(ServerLevel level, DungeonCopy copy, Player player) {
        MemoryMark mark = CopyIndex.get(level).markOf(copy.id(), player.getUUID(), level.getGameTime());
        BlockPos target = mark != null ? mark.arrival() : copy.entrance();
        return target != null && copy.contains(target) ? target : null;
    }

    /** The charge has ended: sends {@code player} back if every rule allows it (see the class comment). */
    public static Result send(ServerLevel level, BlockPos rune, ServerPlayer player) {
        if (!sendable(player) || player.level() != level || player.isRemoved()) return new Result(Outcome.LEFT_ALONE, null, null);
        if (BspInventorySync.isSyncing(player.getUUID())) return new Result(Outcome.SYNCING, null, null);
        DungeonCopy copy = copyFor(level, rune, player);
        if (copy == null) return new Result(Outcome.LEFT_ALONE, null, null);
        BlockPos target = targetFor(level, copy, player);
        if (target == null) return fizzle(level, player, Outcome.NO_WAY_BACK, Component.translatable("message.bsp_dungeons_bosses_loot.recall_rune.no_way_back"), null);
        Component ward = BspCore.warpWardWhy(player, level, target);
        if (ward != null) return fizzle(level, player, Outcome.WARD, ward, target);
        if (level.isOutsideBuildHeight(target) || level.isOutsideBuildHeight(target.above())) {
            return fizzle(level, player, Outcome.BLOCKED, Component.translatable("message.bsp_dungeons_bosses_loot.recall_rune.blocked"), target);
        }
        LevelChunk chunk = level.getChunkSource().getChunkNow(target.getX() >> 4, target.getZ() >> 4);
        if (chunk == null) return fizzle(level, player, Outcome.UNLOADED, Component.translatable("message.bsp_dungeons_bosses_loot.recall_rune.unloaded"), target);
        if (!free(level, chunk, target) || !free(level, chunk, target.above())) {
            return fizzle(level, player, Outcome.BLOCKED, Component.translatable("message.bsp_dungeons_bosses_loot.recall_rune.blocked"), target);
        }
        Vec3 from = player.position();
        player.stopRiding();
        player.ejectPassengers();
        player.teleportTo(level, target.getX() + 0.5, target.getY(), target.getZ() + 0.5, player.getYRot(), player.getXRot());
        player.resetFallDistance();
        column(level, from);
        column(level, Vec3.atBottomCenterOf(target));
        level.playSound(null, from.x, from.y, from.z, SoundEvents.CHORUS_FRUIT_TELEPORT, SoundSource.PLAYERS, 0.8F, 0.7F);
        level.playSound(null, target, SoundEvents.CHORUS_FRUIT_TELEPORT, SoundSource.PLAYERS, 0.8F, 0.8F);
        return new Result(Outcome.SENT, null, target);
    }

    /** Whether a player's body can stand in {@code pos}: nothing to collide with and no lava. Read from a loaded chunk. */
    private static boolean free(ServerLevel level, LevelChunk chunk, BlockPos pos) {
        BlockState state = chunk.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && !state.getFluidState().is(FluidTags.LAVA);
    }

    private static Result fizzle(ServerLevel level, ServerPlayer player, Outcome outcome, Component message, @Nullable BlockPos target) {
        player.displayClientMessage(message, true);
        level.sendParticles(ParticleTypes.SMOKE, player.getX(), player.getY() + 0.2, player.getZ(), 10, 0.25, 0.1, 0.25, 0.01);
        level.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 1.4F);
        return new Result(outcome, message, target);
    }

    private static final DustParticleOptions VIOLET = new DustParticleOptions(new Vector3f(0.64F, 0.48F, 1.0F), 1.2F);

    /** The violet column and sparks where a player leaves and where they arrive. */
    private static void column(ServerLevel level, Vec3 at) {
        for (int i = 0; i < 12; i++) {
            level.sendParticles(VIOLET, at.x, at.y + i * 0.25, at.z, 2, 0.18, 0.05, 0.18, 0.0);
        }
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y + 1.0, at.z, 24, 0.3, 0.8, 0.3, 0.02);
    }

    // ---- the block entity ------------------------------------------------------------------------------------------

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RecallRuneBlockEntity(pos, state);
    }

    @Override
    @Nullable
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != TrapBlocks.RECALL_RUNE_BLOCK_ENTITY.get()) return null;
        return level.isClientSide
                ? (BlockEntityTicker<T>) (BlockEntityTicker<RecallRuneBlockEntity>) (l, pos, s, rune) -> rune.clientTick(l, pos, s)
                : (BlockEntityTicker<T>) (BlockEntityTicker<RecallRuneBlockEntity>) (l, pos, s, rune) -> rune.serverTick(l, pos, s);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        BlockEntity be = level.getBlockEntity(pos);
        return be != null && be.triggerEvent(id, param);
    }
}
