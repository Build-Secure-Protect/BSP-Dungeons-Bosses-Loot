package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A Mirror Shade's ticking part, in its lower half.
 * <ul>
 *   <li><b>Server:</b> while the mirror is ready and a player is near, it counts for each player the ticks they have
 *   looked into the glass without a break ({@link MirrorShadeBlock#looksInto}); the first to reach
 *   {@link MirrorShadeBlock#WAKE_TICKS} wakes it, and it releases one {@link Shade} copied from that player. While its
 *   shade lives it only checks that the shade is still there (the level's entity lookup, which loads nothing); once the
 *   shade is gone (its time, its death, its chunk unloading) the mirror rests {@link MirrorShadeBlock#REST_TICKS} ticks.
 *   The counts are kept in memory only; the shade's id, the end of the rest and the moment it woke are saved with the
 *   block, so an unload never cuts the rest short or lets a second shade out while the first lives.</li>
 *   <li><b>Clients</b> are sent whether a shade lives, the end of the rest and the moment it woke, on each change. The
 *   glass clouds over while the shade lives and stays half clouded through the rest; it ripples as it wakes, and gently
 *   while the local player holds a look. client/MirrorGlassRenderer draws both.</li>
 * </ul>
 * An unarmed mirror does neither.
 */
public class MirrorShadeBlockEntity extends BlockEntity {
    /** Ripples run this long after a wake. */
    public static final int RIPPLE_TICKS = 40;
    /** How dark the glass is through the rest, against 1 while the shade lives. */
    public static final float RESTING_CLOUD = 0.45F;

    // server, in memory
    private final Map<UUID, Integer> looking = new HashMap<>();
    // saved, and sent to the clients
    @Nullable
    private UUID shadeId;
    private long restUntil = Long.MIN_VALUE;
    private long wokeAt = Long.MIN_VALUE;
    private boolean shadeShown;
    private int shadesMade;

    // client
    public float cloud, cloudO, ripple, rippleO, swirl, swirlO;
    private int localLook;

    public MirrorShadeBlockEntity(BlockPos pos, BlockState state) {
        super(TrapBlocks.MIRROR_SHADE_BLOCK_ENTITY.get(), pos, state);
    }

    // ---- server --------------------------------------------------------------------------------------------------

    void serverTick(Level level, BlockPos pos, BlockState state) {
        if (!TrapBlock.isArmed(state) || !(level instanceof ServerLevel server)) {
            looking.clear();
            return;
        }
        long now = level.getGameTime();
        if (shadeId != null) {
            Entity shade = server.getEntity(shadeId);
            if (shade == null || !shade.isAlive()) shadeGone(now);
            looking.clear();
            return;
        }
        if (now < restUntil || !TrapNearby.playerNear(level, pos, MirrorShadeBlock.LOOK_REACH + 3)) {
            looking.clear();
            return;
        }
        Direction facing = state.getValue(MirrorShadeBlock.FACING);
        List<Player> near = TrapNearby.players(level, MirrorShadeBlock.glassCentre(pos, facing), MirrorShadeBlock.LOOK_REACH + 2);
        Map<UUID, Integer> held = new HashMap<>();
        Player waker = null;
        int longest = 0;
        for (Player player : near) {
            if (!MirrorShadeBlock.looksInto(level, pos, facing, player)) continue;
            int ticks = looking.getOrDefault(player.getUUID(), 0) + 1;
            held.put(player.getUUID(), ticks);
            if (ticks >= MirrorShadeBlock.WAKE_TICKS && ticks > longest) {
                longest = ticks;
                waker = player;
            }
        }
        looking.clear();
        looking.putAll(held);
        if (waker != null) wake(server, pos, facing, waker, now);
    }

    /** Releases the shade copied from {@code waker}, if there is room in front of the mirror. */
    private void wake(ServerLevel level, BlockPos pos, Direction facing, Player waker, long now) {
        Vec3 at = MirrorShadeBlock.shadeSpot(level, pos, facing);
        if (at == null) return; // no room, or the block in front is not loaded: the look goes on counting
        Shade shade = Shade.fromMirror(level, pos, facing, waker, at);
        if (shade == null || !level.addFreshEntity(shade)) return;
        shadeId = shade.getUUID();
        wokeAt = now;
        shadesMade++;
        looking.clear();
        Vec3 glass = MirrorShadeBlock.glassCentre(pos, facing);
        level.playSound(null, glass.x, glass.y, glass.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.2F, 0.5F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.SOUL_ESCAPE, SoundSource.HOSTILE, 1.0F, 0.7F);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y + 1.0, at.z, 30, 0.3, 0.6, 0.3, 0.02);
        changed();
    }

    private void shadeGone(long now) {
        shadeId = null;
        restUntil = now + MirrorShadeBlock.REST_TICKS;
        changed();
    }

    private void changed() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    // ---- saved and sent ------------------------------------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        writeState(tag);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        shadeId = tag.hasUUID("shade") ? tag.getUUID("shade") : null;
        restUntil = tag.contains("rest_until") ? tag.getLong("rest_until") : Long.MIN_VALUE;
        wokeAt = tag.contains("woke_at") ? tag.getLong("woke_at") : Long.MIN_VALUE;
        shadeShown = tag.getBoolean("shade_lives") || shadeId != null;
    }

    private void writeState(CompoundTag tag) {
        if (shadeId != null) tag.putUUID("shade", shadeId);
        if (restUntil != Long.MIN_VALUE) tag.putLong("rest_until", restUntil);
        if (wokeAt != Long.MIN_VALUE) tag.putLong("woke_at", wokeAt);
    }

    /** What the clients are told: the shade's life as a flag (never its id), the rest and the wake. */
    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        if (restUntil != Long.MIN_VALUE) tag.putLong("rest_until", restUntil);
        if (wokeAt != Long.MIN_VALUE) tag.putLong("woke_at", wokeAt);
        tag.putBoolean("shade_lives", shadeId != null);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    // ---- client --------------------------------------------------------------------------------------------------

    void clientTick(Level level, BlockPos pos, BlockState state) {
        cloudO = cloud;
        rippleO = ripple;
        swirlO = swirl;
        if (!TrapBlock.isArmed(state)) {
            cloud = 0;
            ripple = 0;
            return;
        }
        long now = level.getGameTime();
        float want = shadeShown ? 1.0F : now < restUntil ? RESTING_CLOUD : 0.0F;
        cloud += Mth.clamp(want - cloud, -0.02F, 0.06F);
        swirl += 0.01F + 0.02F * cloud;
        Direction facing = state.getValue(MirrorShadeBlock.FACING);
        boolean ready = !shadeShown && now >= restUntil;
        // only the local player's look is known here: the glass stirs for the one looking into it
        boolean looked = false;
        if (ready) {
            for (Player me : level.players()) {
                if (me.isLocalPlayer() && MirrorShadeBlock.looksInto(level, pos, facing, me)) looked = true;
            }
        }
        localLook = looked ? Math.min(localLook + 1, MirrorShadeBlock.WAKE_TICKS) : Math.max(localLook - 2, 0);
        float waking = wokeAt == Long.MIN_VALUE || now - wokeAt > RIPPLE_TICKS ? 0 : 1.0F - (now - wokeAt) / (float) RIPPLE_TICKS;
        ripple = Math.max(0.6F * localLook / MirrorShadeBlock.WAKE_TICKS, waking);
        if (waking > 0.5F && now % 3 == 0) {
            Vec3 g = MirrorShadeBlock.glassCentre(pos, facing);
            level.addParticle(ParticleTypes.REVERSE_PORTAL, g.x + facing.getStepX() * 0.1, g.y + (level.random.nextDouble() - 0.5) * 1.2,
                    g.z + facing.getStepZ() * 0.1, facing.getStepX() * 0.05, 0.0, facing.getStepZ() * 0.05);
        }
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection net, ClientboundBlockEntityDataPacket packet) {
        CompoundTag tag = packet.getTag();
        if (tag != null) handleUpdateTag(tag);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag) {
        restUntil = tag.contains("rest_until") ? tag.getLong("rest_until") : Long.MIN_VALUE;
        wokeAt = tag.contains("woke_at") ? tag.getLong("woke_at") : Long.MIN_VALUE;
        shadeShown = tag.getBoolean("shade_lives");
    }

    /** The glass is drawn over a block and a half round the lower half. */
    @Override
    public AABB getRenderBoundingBox() {
        BlockPos p = getBlockPos();
        return new AABB(p.getX(), p.getY(), p.getZ(), p.getX() + 1, p.getY() + 2, p.getZ() + 1);
    }

    // ---- for the GameTests -----------------------------------------------------------------------------------------

    /** The living shade's id, or null. */
    @Nullable
    public UUID shadeId() {
        return shadeId;
    }

    /** The game time the rest ends at (the lowest long when it never rested). */
    public long restUntil() {
        return restUntil;
    }

    /** How many shades this mirror has released since it was loaded. */
    public int shadesMade() {
        return shadesMade;
    }

    /** How long {@code player} has held their look, in ticks (0 if not looking). */
    public int lookTicks(UUID player) {
        return looking.getOrDefault(player, 0);
    }

    /** Test hook: ends the rest at {@code gameTime}. */
    public void restUntilForTests(long gameTime) {
        restUntil = gameTime;
    }
}
