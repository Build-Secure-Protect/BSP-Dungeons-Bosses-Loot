package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import com.mrgregles.bsp_dungeons_bosses_loot.compat.BspInventorySync;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A Recall Rune's ticking part.
 * <ul>
 *   <li><b>Server:</b> the charges under way (who, and when each ends) and the rest after each one, per player. All in
 *   memory, never saved: a rune whose chunk unloads forgets its charges, and the player is not sent. With no charge and
 *   no rest it does nothing at all. When a charge ends, {@link RecallRuneBlock#send} applies the movement rules. A player
 *   charges on one rune at a time.</li>
 *   <li><b>Clients</b> are told of a charge and of a send by block events: the inner ring turns slowly while it waits,
 *   spins up through the charge, and a violet column flashes on the send (client/RecallRuneRenderer). An unarmed rune's
 *   ring stands still.</li>
 * </ul>
 */
public class RecallRuneBlockEntity extends BlockEntity {
    public static final int EVENT_CHARGE = 1;
    public static final int EVENT_SENT = 2;
    /** How long the column stays after a send, in ticks. */
    public static final int FLASH_TICKS = 14;
    private static final double HEARD_FROM = 48.0;

    /** A player's charge under way on some rune: the game time it ends. One at a time per player, across every rune. */
    private static final Map<UUID, Long> CHARGING = new HashMap<>();

    private record Charge(ServerPlayer player, long endsAt) {
    }

    // server
    private final Map<UUID, Charge> charges = new LinkedHashMap<>();
    private final Map<UUID, Long> restUntil = new HashMap<>();
    private final Map<UUID, RecallRuneBlock.Result> lastResults = new HashMap<>();

    // client (the block events also land on the server's copy, harmlessly)
    private long chargeStart = Long.MIN_VALUE / 2;
    private long flashStart = Long.MIN_VALUE / 2;
    public float spin, spinO;

    public RecallRuneBlockEntity(BlockPos pos, BlockState state) {
        super(TrapBlocks.RECALL_RUNE_BLOCK_ENTITY.get(), pos, state);
    }

    // ---- server --------------------------------------------------------------------------------------------------

    /**
     * Starts {@code player}'s charge, unless they are not one the rune sends, are syncing, are resting on this rune, or
     * are charging already (here or on another rune). Returns whether it started.
     */
    public boolean startCharge(ServerLevel level, BlockPos pos, BlockState state, ServerPlayer player) {
        long now = level.getGameTime();
        UUID id = player.getUUID();
        if (!RecallRuneBlock.sendable(player) || charges.containsKey(id)) return false;
        Long rest = restUntil.get(id);
        if (rest != null && now < rest) return false;
        Long elsewhere = CHARGING.get(id);
        if (elsewhere != null && elsewhere >= now) return false;
        if (BspInventorySync.isSyncing(id)) return false;
        long ends = now + RecallRuneBlock.CHARGE_TICKS;
        charges.put(id, new Charge(player, ends));
        CHARGING.put(id, ends);
        level.blockEvent(pos, state.getBlock(), EVENT_CHARGE, RecallRuneBlock.CHARGE_TICKS);
        level.playSound(null, pos, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.BLOCKS, 0.6F, 1.5F);
        return true;
    }

    void serverTick(Level level, BlockPos pos, BlockState state) {
        if (charges.isEmpty() && restUntil.isEmpty()) return;
        if (!(level instanceof ServerLevel server)) return;
        long now = level.getGameTime();
        for (Iterator<Map.Entry<UUID, Long>> it = restUntil.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Long> e = it.next();
            if (now >= e.getValue()) {
                it.remove();
                lastResults.remove(e.getKey());
            }
        }
        if (charges.isEmpty()) return;
        boolean armed = TrapBlock.isArmed(state);
        List<Charge> due = new ArrayList<>();
        for (Iterator<Charge> it = charges.values().iterator(); it.hasNext(); ) {
            Charge c = it.next();
            if (!armed || now >= c.endsAt()) {
                it.remove();
                CHARGING.remove(c.player().getUUID(), c.endsAt());
                if (armed) due.add(c);
            }
        }
        for (Charge c : due) {
            RecallRuneBlock.Result result = RecallRuneBlock.send(server, pos, c.player());
            lastResults.put(c.player().getUUID(), result);
            restUntil.put(c.player().getUUID(), now + RecallRuneBlock.REST_TICKS);
            if (result.outcome() == RecallRuneBlock.Outcome.SENT) level.blockEvent(pos, state.getBlock(), EVENT_SENT, 0);
        }
    }

    /** Whether {@code player} has a charge under way on this rune. */
    public boolean isCharging(UUID player) {
        return charges.containsKey(player);
    }

    public int charges() {
        return charges.size();
    }

    /** Whether the rune is resting for {@code player} at {@code now}. */
    public boolean isResting(UUID player, long now) {
        Long rest = restUntil.get(player);
        return rest != null && now < rest;
    }

    /** What came of {@code player}'s last charge here, while the rune rests for them; else null. For the GameTests. */
    @Nullable
    public RecallRuneBlock.Result lastResult(UUID player) {
        return lastResults.get(player);
    }

    @Override
    public boolean triggerEvent(int id, int param) {
        if (level == null) return super.triggerEvent(id, param);
        if (id == EVENT_CHARGE) {
            chargeStart = level.getGameTime();
            return true;
        }
        if (id == EVENT_SENT) {
            flashStart = level.getGameTime();
            return true;
        }
        return super.triggerEvent(id, param);
    }

    // ---- client --------------------------------------------------------------------------------------------------

    /** 0 to 1 through the charge, then falling back over a second. */
    public float charge(float time) {
        float t = time - chargeStart;
        if (t < 0) return 0;
        if (t <= RecallRuneBlock.CHARGE_TICKS) return t / RecallRuneBlock.CHARGE_TICKS;
        return Mth.clamp(1 - (t - RecallRuneBlock.CHARGE_TICKS) / 20F, 0, 1);
    }

    /** 1 at the send, fading to 0 over {@link #FLASH_TICKS}. */
    public float flash(float time) {
        float t = time - flashStart;
        if (t < 0 || t > FLASH_TICKS) return 0;
        return 1 - t / FLASH_TICKS;
    }

    void clientTick(Level level, BlockPos pos, BlockState state) {
        spinO = spin;
        if (!TrapBlock.isArmed(state)) return;
        Vec3 middle = Vec3.atCenterOf(pos);
        if (!level.hasNearbyAlivePlayer(middle.x, middle.y, middle.z, HEARD_FROM)) return;
        float now = level.getGameTime();
        float c = charge(now), f = flash(now);
        // slowly while it waits (about 0.5 rad a second), spinning up through the charge, still racing as it sends
        spin += 0.025F + 0.9F * c * c + 0.5F * f;
        if (spin > Mth.TWO_PI * 64) {
            spin -= Mth.TWO_PI * 64;
            spinO -= Mth.TWO_PI * 64;
        }
        if (c > 0.05F && c < 1 && level.random.nextInt(2) == 0) {
            double a = level.random.nextDouble() * Mth.TWO_PI;
            level.addParticle(ParticleTypes.WITCH, pos.getX() + 0.5 + Math.cos(a) * 0.4, pos.getY() + 1.05, pos.getZ() + 0.5 + Math.sin(a) * 0.4, 0, 0.05, 0);
        }
    }

    /** The column rises three blocks over the rune. */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).expandTowards(0, 4, 0);
    }
}
