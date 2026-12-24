package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A Pendulum Blade's ticking part. It saves nothing: the swing follows from the game time and the blade's place.
 * <ul>
 *   <li><b>Server:</b> while the blade is armed and a player is within {@link PendulumBladeBlock#PLAYER_NEAR} blocks, it
 *   works out where the blade is this tick and cuts the living things it touches ({@link PendulumBladeBlock#touching}: a
 *   box search, which loads nothing).</li>
 *   <li><b>Once per pass.</b> For each entity it touches it keeps, in memory only, the pass it last cut them in and
 *   whether they have been in the blade without a break since the cut. A cut needs a new touch (the entity was out of the
 *   blade the tick before, or has been since its last cut) in a pass it has not been cut in yet. So a creature the blade
 *   sweeps through is cut once a pass; one standing where the blade turns, in the blade across the turn, is cut once for
 *   the whole stay; and stepping in and out within one pass adds nothing. If vanilla's hurt cooldown refuses a cut, it is
 *   tried again each tick of the same touch. The record is forgotten once nobody is near, and an entry once its entity has
 *   been out of the blade a whole swing.</li>
 *   <li><b>Client:</b> a swish each time an armed blade passes the middle, with the local player within
 *   {@link #HEARD_FROM} blocks. client/PendulumBladeRenderer draws the arm and crescent at the same angle.</li>
 * </ul>
 */
public class PendulumBladeBlockEntity extends BlockEntity {
    static final double HEARD_FROM = 24.0;

    /** Whom the blade touched, and when it last cut them. Never saved. */
    private static final class Touch {
        long lastTouched = Long.MIN_VALUE;
        long cutInPass = Long.MIN_VALUE;
        boolean cutThisTouch;
    }

    private final Map<UUID, Touch> touches = new HashMap<>();
    private double serverAngle;
    private long serverAngleTime = -1;
    private int cutsMade;

    public PendulumBladeBlockEntity(BlockPos pos, BlockState state) {
        super(TrapBlocks.PENDULUM_BLADE_BLOCK_ENTITY.get(), pos, state);
    }

    void serverTick(Level level, BlockPos pos, BlockState state) {
        if (!TrapBlock.isArmed(state) || !TrapNearby.playerNear(level, pos, PendulumBladeBlock.PLAYER_NEAR)) {
            touches.clear();
            return;
        }
        long now = level.getGameTime();
        Direction.Axis axis = state.getValue(PendulumBladeBlock.AXIS);
        double angle = PendulumBladeBlock.angle(now, pos);
        serverAngle = angle;
        serverAngleTime = now;
        long pass = PendulumBladeBlock.pass(now, pos);
        int heading = PendulumBladeBlock.heading(now, pos);
        for (LivingEntity entity : PendulumBladeBlock.touching(level, pos, axis, angle)) {
            Touch t = touches.computeIfAbsent(entity.getUUID(), k -> new Touch());
            if (t.lastTouched != now - 1) t.cutThisTouch = false; // a new touch
            t.lastTouched = now;
            if (t.cutThisTouch || t.cutInPass == pass) continue;
            if (PendulumBladeBlock.cut(level, entity, axis, heading)) {
                t.cutThisTouch = true;
                t.cutInPass = pass;
                cutsMade++;
            }
        }
        if (now % PendulumBladeBlock.PASS_TICKS == 0) touches.values().removeIf(t -> t.lastTouched < now - PendulumBladeBlock.PERIOD_TICKS);
    }

    void clientTick(Level level, BlockPos pos, BlockState state) {
        if (!TrapBlock.isArmed(state)) return;
        long now = level.getGameTime();
        if (Math.floorMod(now + PendulumBladeBlock.offset(pos), (long) PendulumBladeBlock.PASS_TICKS) != 0) return;
        Vec3 pivot = PendulumBladeBlock.pivot(pos);
        if (!level.hasNearbyAlivePlayer(pivot.x, pivot.y - 2, pivot.z, HEARD_FROM)) return;
        level.playLocalSound(pivot.x, pivot.y - 2.5, pivot.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.BLOCKS,
                0.45F, 0.55F + level.random.nextFloat() * 0.1F, false);
    }

    /** The angle the server last worked out, and the game time it was for (-1 before the first hit check). For the GameTests. */
    public double serverAngle() {
        return serverAngle;
    }

    public long serverAngleTime() {
        return serverAngleTime;
    }

    /** How many cuts the blade has made since it was loaded. For the GameTests. */
    public int cutsMade() {
        return cutsMade;
    }

    /** How many entities' touches it remembers: none once nobody is near. */
    public int remembered() {
        return touches.size();
    }

    /** The arm and crescent swing out about 2.7 blocks either side and hang about 3.7 below the block. */
    @Override
    public AABB getRenderBoundingBox() {
        BlockPos p = getBlockPos();
        return new AABB(p.getX() - 3, p.getY() - 4, p.getZ() - 3, p.getX() + 4, p.getY() + 1, p.getZ() + 4);
    }
}
