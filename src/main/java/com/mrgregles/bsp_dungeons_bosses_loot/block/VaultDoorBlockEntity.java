package com.mrgregles.bsp_dungeons_bosses_loot.block;

import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapNearby;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * The Sealed Vault Door's master block entity: it runs the door on the server and keeps the client's renderer in time.
 *
 * <p><b>On the server</b>, every {@link #CHECK_TICKS} (0.5 s) while a player is within {@link #NEAR} blocks (rule 7), it
 * reads the copy's seal from the copy index (memory only) and moves the door toward it (D206):
 * <ul>
 *   <li>sealed while the boss lives, open for everyone once the boss is slain or the puzzle solved, shut again at the
 *   boss's return; an arena copy is never sealed, so its door stands open (D217);</li>
 *   <li>opening takes {@link #OPEN_TICKS} (the rings turn and the seal draws back, then the leaves swing in); the
 *   doorway is free once the leaves stand open;</li>
 *   <li>before it shuts, everything in the doorway is pushed out, to the corridor side if there is room, else into the
 *   vault ({@link #clearDoorway}, D156); while anything alive or a boat or cart cannot be moved either way, the door
 *   waits open and looks again every 0.5 s. Shutting takes {@link #SHUT_TICKS} to draw;</li>
 *   <li>a hand from inside the vault opens a shut door, even sealed, and it stays open {@link #HOLD_TICKS} (5 s) once
 *   open, then shuts again unless the seal is open (never a cell). A creative player's hand opens it from either side
 *   (as D223 for the sealed chest). A sealed door answers a hand from the corridor with a line on the action bar.</li>
 * </ul>
 * A door at a spot no copy registered ({@link VaultDoorBlock#copyOf}) stands shut and answers nothing. The nine blocks
 * are set with {@code UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE} and only where loaded, so nothing reads or loads a chunk.
 * Nothing is saved: after a reload the door finds its way again from the block state and the seal.
 *
 * <p><b>To the client</b> it sends its phase, when it began, the seal's colour and when a hand was last refused (the
 * block entity's update tag), from which client/VaultDoorRenderer draws the rings, the seal and the leaves by the
 * world's clock.
 */
public class VaultDoorBlockEntity extends BlockEntity {
    /** The door's four phases, as the renderer draws them. */
    public enum Phase { SHUT, OPENING, OPEN, CLOSING }

    /** How the seal's glyphs are lit: violet while it holds (also when a hand opened it from inside), teal for a slain boss, gold for a solved puzzle. */
    public static final int VIOLET = 0, TEAL = 1, GOLD = 2;

    /** D219: opening 3 s (the seal 1.5 s, then the leaves 1.5 s), shutting 2 s, open from inside for 5 s, the doorway looked at every 0.5 s. */
    public static final int OPEN_TICKS = 60, SEAL_TICKS = 30, SHUT_TICKS = 40, HOLD_TICKS = 100, CHECK_TICKS = 10;
    /** How long a refused hand shows red. */
    public static final int REFUSE_TICKS = 20;
    /** Rule 7: the door works only with a player this near. */
    public static final double NEAR = 32;

    private Phase phase = Phase.SHUT;
    private long phaseStart = Long.MIN_VALUE / 2;
    private int colour = VIOLET;
    private long refusedAt = Long.MIN_VALUE / 2;
    /** Until when a hand from inside keeps the door open (server only). */
    private long heldUntil = Long.MIN_VALUE / 2;
    /** Whether the server has read the phase from the block state since it loaded. */
    private boolean known;
    /** Whether the client has been told anything since it loaded the door (else it draws the block state). */
    private boolean told;

    public VaultDoorBlockEntity(BlockPos pos, BlockState state) {
        super(DungeonBlocks.VAULT_DOOR_BLOCK_ENTITY.get(), pos, state);
    }

    public Phase phase() {
        return phase;
    }

    public long phaseStart() {
        return phaseStart;
    }

    public int colour() {
        return colour;
    }

    public long refusedAt() {
        return refusedAt;
    }

    /** Whether the client has a phase from the server; if not, the renderer draws the block state (shut or open). */
    public boolean told() {
        return told;
    }

    private Direction facing() {
        return getBlockState().getValue(VaultDoorBlock.FACING);
    }

    // ---- the server ------------------------------------------------------------------------------------------------

    void serverTick(ServerLevel level, BlockState state) {
        long now = level.getGameTime();
        if (!known) {
            known = true;
            phase = state.getValue(VaultDoorBlock.OPEN) ? Phase.OPEN : Phase.SHUT;
        }
        if (phase == Phase.OPENING && now - phaseStart >= OPEN_TICKS) {
            phase = Phase.OPEN;
            setParts(level, true);
            sync(level);
        } else if (phase == Phase.CLOSING && now - phaseStart >= SHUT_TICKS) {
            phase = Phase.SHUT;
        }
        if (Math.floorMod(now, CHECK_TICKS) != 0) return;
        if (!TrapNearby.playerNear(level, worldPosition, NEAR)) return;
        check(level, now);
    }

    /** Moves the door toward what its seal (or a hand from inside) wants, and keeps its nine blocks in step. */
    void check(ServerLevel level, long now) {
        DungeonCopy copy = VaultDoorBlock.copyOf(level, worldPosition, facing());
        int want = copy == null ? -1 : sealColour(level, copy);
        boolean open = want != -1 && (want != VIOLET || now < heldUntil);
        if (open) {
            if (phase == Phase.SHUT || phase == Phase.CLOSING) {
                startOpening(level, now, want);
            } else if (colour != want) {
                colour = want;
                sync(level);
            }
        } else if (phase == Phase.OPEN) {
            if (clearDoorway(level)) {
                setParts(level, false);
                phase = Phase.CLOSING;
                phaseStart = now;
                if (copy != null) colour = VIOLET;
                level.playSound(null, worldPosition, SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 1.5F, 0.45F);
                sync(level);
            }
        }
        setParts(level, phase == Phase.OPEN);
    }

    /** The seal's colour for an open seal (teal slain, gold solved while the boss lives), or {@link #VIOLET} while it holds. */
    private static int sealColour(ServerLevel level, DungeonCopy copy) {
        CopyIndex index = CopyIndex.get(level);
        if (index.isSealed(copy.id())) return VIOLET;
        CopySeal seal = index.seal(copy.id());
        return seal != null && seal.bossAlive() && seal.puzzleSolved() ? GOLD : TEAL;
    }

    private void startOpening(ServerLevel level, long now, int sealColour) {
        phase = Phase.OPENING;
        phaseStart = now;
        colour = sealColour;
        level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.0F, 0.8F);
        level.playSound(null, worldPosition, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 1.0F, 0.5F);
        sync(level);
    }

    /**
     * A hand on the door (D206). From inside the vault (the player's middle past the door's plane on the vault side), a
     * player who counts opens a shut door and keeps it open {@link #HOLD_TICKS} once it stands open; so does a creative
     * player from either side. From the corridor, a sealed door refuses with the line "The seal holds while the keeper
     * lives." Fake players never count. A decoration door passes.
     */
    InteractionResult hand(ServerLevel level, Player player) {
        DungeonCopy copy = VaultDoorBlock.copyOf(level, worldPosition, facing());
        if (copy == null || player.isSpectator() || !player.isAlive()) return InteractionResult.PASS;
        long now = level.getGameTime();
        int want = sealColour(level, copy);
        boolean real = !(player instanceof FakePlayer);
        boolean opener = real && (inside(player) || player.isCreative());
        if (opener) {
            long openAt = phase == Phase.OPEN ? now : phase == Phase.OPENING ? phaseStart + OPEN_TICKS : now + OPEN_TICKS;
            heldUntil = Math.max(heldUntil, openAt + HOLD_TICKS);
            if (phase == Phase.SHUT || phase == Phase.CLOSING) startOpening(level, now, want);
            return InteractionResult.SUCCESS;
        }
        if (want == VIOLET) {
            refusedAt = now;
            level.playSound(null, worldPosition, SoundEvents.STONE_BUTTON_CLICK_OFF, SoundSource.BLOCKS, 0.6F, 0.5F);
            if (real) player.displayClientMessage(Component.translatable("message.bsp_dungeons_bosses_loot.seal.holds"), true);
            sync(level);
            return InteractionResult.CONSUME;
        }
        // the seal is open and the door has not caught up yet: open it now
        if (phase == Phase.SHUT || phase == Phase.CLOSING) startOpening(level, now, want);
        return InteractionResult.SUCCESS;
    }

    /** Whether {@code player} stands on the vault side of the door's plane. */
    public boolean inside(Player player) {
        Direction f = facing();
        Vec3 mid = Vec3.atCenterOf(worldPosition);
        return (player.getX() - mid.x) * f.getStepX() + (player.getZ() - mid.z) * f.getStepZ() > 0;
    }

    /** Sets the door's loaded blocks open or shut, without neighbour or shape updates. Blocks that are not this door's are left. */
    private void setParts(ServerLevel level, boolean open) {
        BlockState own = getBlockState();
        Direction facing = facing();
        for (int p = 0; p < 9; p++) {
            BlockPos pos = VaultDoorBlock.at(worldPosition, facing, p);
            if (!level.isLoaded(pos)) continue;
            BlockState s = level.getBlockState(pos);
            if (!s.is(own.getBlock()) || s.getValue(VaultDoorBlock.FACING) != facing || s.getValue(VaultDoorBlock.PART) != p) continue;
            if (s.getValue(VaultDoorBlock.OPEN) != open) level.setBlock(pos, s.setValue(VaultDoorBlock.OPEN, open), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    /**
     * Pushes everything in the doorway out of the shut slab's way along the corridor's axis (D156): just past the slab
     * to the corridor side if there is room there, else just past it into the vault, else leaves it where it stands. Says whether the
     * doorway is clear of anything alive (but spectators), boats and carts; other things (items, arrows) do not hold the
     * door. Reads only entities and the blocks round them, in loaded land.
     */
    public boolean clearDoorway(ServerLevel level) {
        Direction facing = facing();
        Direction.Axis axis = facing.getAxis();
        int out = -(axis == Direction.Axis.X ? facing.getStepX() : facing.getStepZ());
        AABB slab = null;
        for (BlockPos p : VaultDoorBlock.blocks(worldPosition, facing)) {
            AABB b = VaultDoorBlock.slab(facing).bounds().move(p);
            slab = slab == null ? b : slab.minmax(b);
        }
        List<Entity> inWay = inWay(level, slab);
        for (Entity e : inWay) push(level, e, slab, axis, out);
        for (Entity e : inWay(level, slab)) {
            if (holdsDoor(e)) return false;
        }
        return true;
    }

    private List<Entity> inWay(ServerLevel level, AABB slab) {
        List<Entity> found = new ArrayList<>(level.getEntities((Entity) null, slab, e -> e.isAlive() && !e.isSpectator() && !e.isPassenger()));
        for (Player p : TrapNearby.testPlayersTouching(level, Vec3.atCenterOf(worldPosition), slab)) {
            if (p.isAlive() && !p.isSpectator() && !found.contains(p)) found.add(p);
        }
        return found;
    }

    /** Whether {@code e} in the doorway keeps the door from shutting: anything alive, a boat or a cart. */
    private static boolean holdsDoor(Entity e) {
        return e instanceof LivingEntity || e instanceof Boat || e instanceof AbstractMinecart;
    }

    private static void push(ServerLevel level, Entity e, AABB slab, Direction.Axis axis, int out) {
        double half = e.getBbWidth() / 2;
        double here = axis == Direction.Axis.X ? e.getX() : e.getZ();
        for (int dir : new int[]{out, -out}) {
            double target = dir < 0 ? slab.min(axis) - half - 0.01 : slab.max(axis) + half + 0.01;
            double shift = target - here;
            Vec3 move = axis == Direction.Axis.X ? new Vec3(shift, 0, 0) : new Vec3(0, 0, shift);
            if (!level.noCollision(e, e.getBoundingBox().move(move))) continue;
            Vec3 to = e.position().add(move);
            if (e instanceof ServerPlayer sp) sp.connection.teleport(to.x, to.y, to.z, sp.getYRot(), sp.getXRot());
            else e.teleportTo(to.x, to.y, to.z);
            return;
        }
    }

    // ---- the client ------------------------------------------------------------------------------------------------

    private void sync(ServerLevel level) {
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("phase", phase.name());
        tag.putLong("start", phaseStart);
        tag.putInt("colour", colour);
        tag.putLong("refused", refusedAt);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** Only the client's tag carries a phase; the saved tag carries nothing (the door is never saved). */
    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (!tag.contains("phase")) return;
        try {
            phase = Phase.valueOf(tag.getString("phase"));
        } catch (IllegalArgumentException e) {
            phase = Phase.SHUT;
        }
        phaseStart = tag.getLong("start");
        colour = tag.getInt("colour");
        refusedAt = tag.getLong("refused");
        told = true;
    }

    /** The leaves swing 1.35 blocks into the vault and the lintel stands a block over the doorway. */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(2.5);
    }
}
