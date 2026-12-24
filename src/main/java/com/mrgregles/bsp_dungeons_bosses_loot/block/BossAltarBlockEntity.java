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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.util.FakePlayer;

import javax.annotation.Nullable;

/**
 * The Boss Altar's master block entity: it shows the copy's seal on the server's word and keeps the client's renderer in
 * time. It never moves the seal and never gives loot (rule 8): the seal is the copy's ({@code copy/CopySeals}) and the
 * Legendary chest's loot is Lootr's, once for each player.
 *
 * <p><b>On the server</b>, every {@link #CHECK_TICKS} (0.5 s) while a player is within {@link #NEAR} blocks (rule 7), it
 * reads the copy's seal from the copy index (memory only) and shows how the keeper stands (D203, D209):
 * <ul>
 *   <li>{@link Shows#AWAKE}: the boss lives and the seal holds; the ember burns ({@link BossAltarBlock#LIT}) and the seal's
 *   three bands of violet glyphs turn round the Legendary chest on the step;</li>
 *   <li>{@link Shows#SOLVED}: the puzzle is solved while the boss lives; the ember burns, the bands open in gold and are
 *   gone, the frieze's eight glyphs stand lit in gold;</li>
 *   <li>{@link Shows#SLAIN}: the boss is slain; the ember goes out, the bands open and are gone, and the frieze's glyphs
 *   light one by one toward the boss's return ({@link #litGlyphs});</li>
 *   <li>{@link Shows#STILL}: an arena copy's altar (D217) or one no copy registered: nothing burns, turns or lights.</li>
 * </ul>
 * A change of what it shows is sent to the clients with the game time it happened, so the renderer draws the seal opening
 * ({@link #OPEN_TICKS}) or closing ({@link #CLOSE_TICKS}) from there; so is each glyph that lights. The clients are told
 * how many glyphs stand lit, never when the boss fell or is due back (D209: no exact time, even to a modded client). Nothing is saved: after a reload the altar reads the
 * seal again and shows it at once, with no animation.
 *
 * <p>A hand on the altar (D209) says roughly how the keeper stands, never an exact time ({@link #words}).
 */
public class BossAltarBlockEntity extends BlockEntity {
    /** What the altar shows. */
    public enum Shows { STILL, AWAKE, SOLVED, SLAIN }

    /** D219: the seal opens in 2 s and closes in 1.5 s; the altar looks at the seal every 0.5 s. */
    public static final int OPEN_TICKS = 40, CLOSE_TICKS = 30, CHECK_TICKS = 10;
    /** How long the seal's bands flash red when the Legendary chest refuses a hand. */
    public static final int REFUSE_TICKS = 20;
    /** D219: the frieze's glyphs that light toward the boss's return. */
    public static final int GLYPHS = 8;
    /** Rule 7: the altar works only with a player this near. */
    public static final double NEAR = 32;
    /** The hand's rounding (D209): up to 10 minutes left is "within minutes", up to an hour "within the hour", more "within hours". */
    public static final long MINUTES_TICKS = 10L * 60L * 20L, HOUR_TICKS = 60L * 60L * 20L;

    private Shows shows = Shows.STILL;
    private long changedAt = Long.MIN_VALUE / 2;
    /** How many of the frieze's glyphs stand lit (the client is told the count, never the boss's times). */
    private int glyphs;
    private boolean chestOnStep;
    private long refusedAt = Long.MIN_VALUE / 2;
    /** Whether the server has read the seal since it loaded (the first reading is shown at once, with no animation). */
    private boolean known;

    public BossAltarBlockEntity(BlockPos pos, BlockState state) {
        super(DungeonBlocks.BOSS_ALTAR_BLOCK_ENTITY.get(), pos, state);
    }

    public Shows shows() {
        return shows;
    }

    public long changedAt() {
        return changedAt;
    }

    /** How many of the frieze's glyphs stand lit toward a slain boss's return ({@link #litGlyphs}); 0 unless slain. */
    public int glyphs() {
        return glyphs;
    }

    /** Whether the copy's Legendary chest stands on this altar's step (D208): only then is the seal drawn round it. */
    public boolean chestOnStep() {
        return chestOnStep;
    }

    public long refusedAt() {
        return refusedAt;
    }

    private Direction facing() {
        return getBlockState().getValue(BossAltarBlock.FACING);
    }

    /** The step in front of the altar, where the Legendary chest stands. */
    public BlockPos step() {
        return BossAltarBlock.step(worldPosition, facing());
    }

    // ---- the server ------------------------------------------------------------------------------------------------

    void serverTick(ServerLevel level, BlockState state) {
        long now = level.getGameTime();
        if (Math.floorMod(now, CHECK_TICKS) != 0) return;
        if (!TrapNearby.playerNear(level, worldPosition, NEAR)) return;
        check(level, now);
    }

    /** Reads the copy's seal and shows it: the ember, the seal, the glyphs. */
    void check(ServerLevel level, long now) {
        DungeonCopy copy = BossAltarBlock.copyOf(level, worldPosition, facing());
        CopySeal seal = copy == null ? null : CopyIndex.get(level).seal(copy.id());
        Shows want = showsFor(copy, seal);
        int wantGlyphs = want == Shows.SLAIN ? litGlyphs(seal.slainAt(), seal.returnAt(), now) : 0;
        boolean onStep = copy != null && step().equals(copy.parts().legendaryChest());
        boolean changed = false;
        if (want != shows) {
            if (known) {
                changedAt = now;
                sound(level, shows, want);
            }
            shows = want;
            changed = true;
        }
        if (wantGlyphs != glyphs || onStep != chestOnStep) {
            glyphs = wantGlyphs;
            chestOnStep = onStep;
            changed = true;
        }
        known = true;
        boolean lit = shows == Shows.AWAKE || shows == Shows.SOLVED;
        BlockState state = getBlockState();
        if (state.getValue(BossAltarBlock.LIT) != lit) level.setBlock(worldPosition, state.setValue(BossAltarBlock.LIT, lit), Block.UPDATE_CLIENTS);
        if (changed) sync(level);
    }

    /** What an altar of {@code copy} (null: decoration) with {@code seal} shows. */
    static Shows showsFor(@Nullable DungeonCopy copy, @Nullable CopySeal seal) {
        if (copy == null || seal == null || copy.arena()) return Shows.STILL;
        if (!seal.bossAlive()) return Shows.SLAIN;
        return seal.puzzleSolved() ? Shows.SOLVED : Shows.AWAKE;
    }

    private void sound(ServerLevel level, Shows from, Shows to) {
        if (to == Shows.AWAKE && from != Shows.STILL) {
            // the return: the ember catches and the seal closes
            level.playSound(null, worldPosition, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.8F, 0.7F);
            level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.0F, 0.6F);
        } else if (to == Shows.SLAIN) {
            level.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.8F, 0.8F);
            if (from == Shows.AWAKE) level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.0F, 1.0F);
        } else if (to == Shows.SOLVED) {
            level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.2F, 1.2F);
            level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.0F, 1.2F);
        }
    }

    /**
     * How many of the frieze's {@link #GLYPHS} glyphs stand lit at game time {@code now} for a boss slain at
     * {@code slainAt} and due back at {@code returnAt}: one more for each eighth of the wait that has passed, all of them
     * once it is due; none when either time is not known.
     */
    public static int litGlyphs(long slainAt, long returnAt, long now) {
        if (slainAt == CopySeal.NO_TIME || returnAt == CopySeal.NO_TIME) return 0;
        long span = returnAt - slainAt;
        if (span <= 0 || now >= returnAt) return GLYPHS;
        if (now <= slainAt) return 0;
        return (int) Math.min(GLYPHS, (now - slainAt) * GLYPHS / span);
    }

    /**
     * A hand on the altar (D209). A player who counts (alive, not a spectator, never a fake player) is told on the action
     * bar roughly how the keeper stands ({@link #words}). A decoration or arena altar passes.
     */
    InteractionResult hand(ServerLevel level, Player player) {
        DungeonCopy copy = BossAltarBlock.copyOf(level, worldPosition, facing());
        CopySeal seal = copy == null ? null : CopyIndex.get(level).seal(copy.id());
        if (showsFor(copy, seal) == Shows.STILL || player.isSpectator() || !player.isAlive()) return InteractionResult.PASS;
        if (player instanceof FakePlayer) return InteractionResult.CONSUME;
        player.displayClientMessage(Component.translatable(words(seal, level.getGameTime())), true);
        return InteractionResult.SUCCESS;
    }

    /**
     * The words a hand hears (D209), as a translation key: the keeper awake; awake with the seal broken (the puzzle
     * solved); slain with no return time known ("sleeps"); slain and due back within {@link #MINUTES_TICKS} (or already
     * due), within {@link #HOUR_TICKS}, or later. Never an exact time.
     */
    public static String words(CopySeal seal, long now) {
        String key = "message.bsp_dungeons_bosses_loot.altar.";
        if (seal.bossAlive()) return key + (seal.puzzleSolved() ? "solved" : "awake");
        if (seal.returnAt() == CopySeal.NO_TIME) return key + "sleeps";
        long left = seal.returnAt() - now;
        if (left <= MINUTES_TICKS) return key + "minutes";
        if (left <= HOUR_TICKS) return key + "hour";
        return key + "hours";
    }

    /**
     * The Legendary chest on this altar's step refused a hand (copy/ProtectedSpots): the seal's bands flash red. Only an
     * altar whose step holds {@code chest} answers; only loaded blocks are read.
     */
    public static void chestRefused(ServerLevel level, BlockPos chest) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos master = chest.relative(d);
            if (!level.isLoaded(master) || !(level.getBlockEntity(master) instanceof BossAltarBlockEntity altar)) continue;
            if (!altar.step().equals(chest)) continue;
            altar.refusedAt = level.getGameTime();
            altar.sync(level);
        }
    }

    // ---- the client ------------------------------------------------------------------------------------------------

    private void sync(ServerLevel level) {
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("shows", shows.name());
        tag.putLong("changed", changedAt);
        tag.putInt("glyphs", glyphs);
        tag.putBoolean("chest", chestOnStep);
        tag.putLong("refused", refusedAt);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** Only the client's tag carries what the altar shows; the saved tag carries nothing (the altar is never saved). */
    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (!tag.contains("shows")) return;
        try {
            shows = Shows.valueOf(tag.getString("shows"));
        } catch (IllegalArgumentException e) {
            shows = Shows.STILL;
        }
        changedAt = tag.getLong("changed");
        glyphs = tag.getInt("glyphs");
        chestOnStep = tag.getBoolean("chest");
        refusedAt = tag.getLong("refused");
    }

    /** The altar is three blocks wide and two deep, the seal's bands turn round the chest a block in front, the ember's glow over it. */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(2.5);
    }
}
