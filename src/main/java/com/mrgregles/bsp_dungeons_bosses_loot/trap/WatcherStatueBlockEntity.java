package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A Watcher Statue's ticking part, in its lower half.
 * <ul>
 *   <li><b>Server:</b> every {@link WatcherStatueBlock#LOOK_TICKS} ticks, with a player within reach, it notes where each
 *   player in reach stands, and hinders those it sees who moved since its last look. Where they stood is kept in memory
 *   only (never saved), and forgotten when nobody is in reach. The block raycast loads no chunk; the player query reads
 *   only the level's player list.</li>
 *   <li><b>The watched player</b>, the nearest one it is hindering, is sent to the clients as a block event when it
 *   changes, and again every {@link #RESEND_LOOKS} looks while it watches (for a player who came in range since): never a
 *   packet a tick.</li>
 *   <li><b>Client:</b> the head turns toward the watched player, or else toward the local player when the statue could see
 *   them, or else sweeps slowly; it tilts while it watches. The lens's iris ring turns, faster while it watches, and the
 *   pupil flares. A grey swirl of motes circles the watched player. client/WatcherStatueRenderer draws the head, the lens
 *   and the red line of sight from these.</li>
 * </ul>
 * An unarmed statue does neither: its head stays still and its eye dim.
 */
public class WatcherStatueBlockEntity extends BlockEntity {
    /** The block event that carries the watched player: its entity id plus one, or 0 for nobody. */
    public static final int EVENT_WATCHED = 1;
    static final int RESEND_LOOKS = 4;
    /** How far the client turns the head each tick, in radians. */
    private static final float TURN_PER_TICK = 0.16F;
    /** The head's reach either side of its facing, and up and down, in radians. */
    public static final float MAX_YAW = 1.2F, MAX_PITCH = 0.6F;
    private static final double SEEN_FROM = 48.0;

    // server
    private final Map<UUID, Vec3> lastPositions = new HashMap<>();
    private int watchedId;
    private int looksSinceSent;

    // client (also the server's copy of the watched id, through the block event)
    private int shownWatchedId;
    public float headYaw, headYawO, headPitch, headPitchO, watch, watchO, iris, irisO;

    public WatcherStatueBlockEntity(BlockPos pos, BlockState state) {
        super(TrapBlocks.WATCHER_STATUE_BLOCK_ENTITY.get(), pos, state);
    }

    /** The entity id of the player the statue is hindering, or -1. The server's own answer. */
    public int watchedEntityId() {
        return watchedId - 1;
    }

    /** The block event's answer, as the clients have it. */
    public int shownWatchedEntityId() {
        return shownWatchedId - 1;
    }

    /** How many players' places it remembers: none once nobody is in reach. */
    public int remembered() {
        return lastPositions.size();
    }

    /** Which tick of each {@link WatcherStatueBlock#LOOK_TICKS} this statue looks on, spread by its place so statues take turns. */
    public static int lookOffset(BlockPos pos) {
        return Math.floorMod(Long.hashCode(pos.asLong()), WatcherStatueBlock.LOOK_TICKS);
    }

    public static boolean looksAt(long gameTime, BlockPos pos) {
        return Math.floorMod(gameTime, (long) WatcherStatueBlock.LOOK_TICKS) == lookOffset(pos);
    }

    // ---- server --------------------------------------------------------------------------------------------------

    void serverTick(Level level, BlockPos pos, BlockState state) {
        if (!TrapBlock.isArmed(state) || !looksAt(level.getGameTime(), pos)) return;
        Direction facing = state.getValue(WatcherStatueBlock.FACING);
        Vec3 eye = WatcherStatueBlock.eye(pos, facing);
        if (!TrapNearby.playerNear(level, pos, WatcherStatueBlock.REACH + 2)) {
            lastPositions.clear();
            setWatched(level, pos, state, null);
            return;
        }
        // the players whose eyes could be in reach: feet within reach plus their height
        List<Player> near = TrapNearby.players(level, eye, WatcherStatueBlock.REACH + 2);
        Map<UUID, Vec3> now = new HashMap<>();
        Player nearest = null;
        double nearestDist = Double.MAX_VALUE;
        for (Player player : near) {
            Vec3 at = player.position();
            now.put(player.getUUID(), at);
            Vec3 before = lastPositions.get(player.getUUID());
            boolean moved = before != null && before.distanceTo(at) > WatcherStatueBlock.MOVED;
            if (!moved || !WatcherStatueBlock.sees(level, pos, facing, player)) continue;
            WatcherStatueBlock.hinder(player);
            double d = player.getEyePosition().distanceToSqr(eye);
            if (d < nearestDist) {
                nearestDist = d;
                nearest = player;
            }
        }
        lastPositions.clear();
        lastPositions.putAll(now);
        setWatched(level, pos, state, nearest);
    }

    private void setWatched(Level level, BlockPos pos, BlockState state, Player player) {
        int id = player == null ? 0 : player.getId() + 1;
        boolean resend = id != 0 && ++looksSinceSent >= RESEND_LOOKS;
        if (id == watchedId && !resend) return;
        watchedId = id;
        looksSinceSent = 0;
        level.blockEvent(pos, state.getBlock(), EVENT_WATCHED, id);
    }

    @Override
    public boolean triggerEvent(int id, int param) {
        if (id != EVENT_WATCHED) return super.triggerEvent(id, param);
        shownWatchedId = param;
        return true;
    }

    // ---- client --------------------------------------------------------------------------------------------------

    void clientTick(Level level, BlockPos pos, BlockState state) {
        headYawO = headYaw;
        headPitchO = headPitch;
        watchO = watch;
        irisO = iris;
        if (!TrapBlock.isArmed(state)) {
            watch = 0;
            return;
        }
        Vec3 middle = Vec3.atCenterOf(pos);
        if (!level.hasNearbyAlivePlayer(middle.x, middle.y, middle.z, SEEN_FROM)) return;
        Direction facing = state.getValue(WatcherStatueBlock.FACING);
        Vec3 eye = WatcherStatueBlock.eye(pos, facing);
        Entity watched = shownWatchedId > 0 ? level.getEntity(shownWatchedId - 1) : null;
        if (watched != null && watched.distanceToSqr(eye) > (WatcherStatueBlock.REACH + 4) * (WatcherStatueBlock.REACH + 4)) watched = null;
        Entity follow = watched;
        if (follow == null) {
            // only the local player: the head never turns toward someone the local player could not otherwise know of
            for (Player me : level.players()) {
                if (me.isLocalPlayer() && WatcherStatueBlock.sees(level, pos, facing, me)) follow = me;
            }
        }
        float wantYaw, wantPitch;
        if (follow != null) {
            Vec3 d = follow.getEyePosition().subtract(eye);
            wantYaw = Mth.wrapDegrees((float) Math.toDegrees(yawOf(d.x, d.z) - yawOf(facing.getStepX(), facing.getStepZ()))) * Mth.DEG_TO_RAD;
            wantPitch = (float) Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z));
        } else {
            // nobody to follow: a slow sweep, each statue in its own time
            float t = (level.getGameTime() + lookOffset(pos) * 37L) * 0.025F;
            wantYaw = 0.7F * Mth.sin(t);
            wantPitch = -0.08F + 0.06F * Mth.sin(t * 0.7F);
        }
        wantYaw = Mth.clamp(wantYaw, -MAX_YAW, MAX_YAW);
        wantPitch = Mth.clamp(wantPitch, -MAX_PITCH, MAX_PITCH);
        float turn = watched != null ? TURN_PER_TICK * 1.6F : TURN_PER_TICK;
        headYaw += Mth.clamp(wantYaw - headYaw, -turn, turn);
        headPitch += Mth.clamp(wantPitch - headPitch, -turn, turn);
        float wantWatch = watched != null ? 1 : 0;
        if (watched != null && watch == 0) {
            level.playLocalSound(eye.x, eye.y, eye.z, SoundEvents.SCULK_CLICKING, SoundSource.BLOCKS, 0.7F, 0.6F, false);
        }
        watch += Mth.clamp(wantWatch - watch, -0.15F, 0.2F);
        iris += (0.6F + 3.0F * watch) / 20F;
        if (watched != null && watch > 0.5F) swirl(level, watched);
    }

    /** The yaw of a horizontal direction, in radians, as the renderer turns a model whose front faces north. */
    public static double yawOf(double dx, double dz) {
        return Math.atan2(-dx, -dz);
    }

    /** The grey swirl on a watched player: motes circling them as they rise. */
    private static void swirl(Level level, Entity watched) {
        long time = level.getGameTime();
        if (time % 2 != 0) return;
        AABB box = watched.getBoundingBox();
        double r = watched.getBbWidth() * 0.9 + 0.1;
        for (int k = 0; k < 2; k++) {
            double a = time * 0.35 + k * Math.PI;
            double up = ((time * 0.06 + k * 0.5) % 1.0) * box.getYsize();
            level.addParticle(ParticleTypes.ENTITY_EFFECT, watched.getX() + Math.cos(a) * r, box.minY + 0.1 + up, watched.getZ() + Math.sin(a) * r, 0.55, 0.58, 0.64);
        }
    }

    /** The head and the line of sight are drawn reaching up to {@link WatcherStatueBlock#REACH} blocks from the statue. */
    @Override
    public AABB getRenderBoundingBox() {
        BlockPos p = getBlockPos();
        double r = WatcherStatueBlock.REACH + 2;
        return new AABB(p.getX() - r, p.getY() - r, p.getZ() - r, p.getX() + 1 + r, p.getY() + 2 + r, p.getZ() + 1 + r);
    }

    /** Whether it remembers where {@code player} stood at its last look (for the GameTests). Never saved. */
    public boolean remembers(UUID player) {
        return lastPositions.containsKey(player);
    }
}
