package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.RoomState;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.TrapSpot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Sealing Room (Trap Blocks brief, section 6; the shard-sealed doors look, D112): a stretch of corridor that becomes a
 * cell.
 *
 * <p><b>What a room is.</b> A dungeon copy lists its rooms ({@link DungeonCopy#rooms()}): each room's inner space, the
 * air between its floor, ceiling, walls and doors. A room's parts are the copy's trap spots in that space and the shell
 * one block round it: {@link SealingDoorBlock doors} at its ends, a {@link SealingPlateBlock plate} in its floor,
 * {@link SandSpoutBlock spouts} in its ceiling and a {@link SealingLeverBlock lever} in a wall. A part is the room's own
 * only where the copy's spot list holds that block at that very place, as with the Memory Stone (D148), so a plate, door,
 * spout or lever a player sets down never seals anything (D127), in a dungeon or an arena copy (D129).
 *
 * <p><b>The cycle</b> (numbers from D114 and D121), kept by the game's clock in the copy's saved data ({@link RoomState}):
 * <ol>
 *   <li>A player standing on the plate, inside the room, not in creative or spectator mode, presses it. The room seals only
 *   while its lever stands armed with its front free, so a room never shuts with no way out.</li>
 *   <li>{@link #SHUT_TICKS} later the doors are shut: they cannot be broken. A creature in a doorway is pushed out of it
 *   into the corridor (D156), or into the room if the corridor has no room for it; only if neither has room does that
 *   block of the door wait open, so nobody is ever shut inside a door.</li>
 *   <li>{@link #SAND_DELAY_TICKS} after that the spouts pour {@link TrapSandBlock trap sand}, an eighth of a block every
 *   {@link #STEP_TICKS} (a block every 4 s), lifting whoever stands in it, until it is {@link #SAND_LAYERS} blocks deep:
 *   two blocks of air stay in a room {@link #MIN_HEIGHT} high. A living thing under a pouring spout takes
 *   {@link #STREAM_DAMAGE} every second.</li>
 *   <li>The lever, pulled from inside, or the timer {@link #OPEN_AFTER_TICKS} after the doors shut, opens the doors; the
 *   sand crumbles away and drops nothing.</li>
 *   <li>{@link #RESET_TICKS} after it opens, the room waits for its plate again.</li>
 * </ol>
 *
 * <p><b>Never a chunk loaded.</b> The cycle runs from {@link SealingRoomTicker} for the rooms in a cycle only, and every
 * read and write first checks that the position is loaded; writes make no neighbour updates (which would read the next
 * block, perhaps in an unloaded chunk). A part left in its active state in a chunk that was unloaded while the room moved
 * on (a player logging out inside) puts itself back by its own scheduled tick when the chunk loads again ({@link #heal}).
 */
public final class SealingRooms {
    public static final ResourceLocation DOOR_ID = id("sealing_door");
    public static final ResourceLocation PLATE_ID = id("sealing_plate");
    public static final ResourceLocation SPOUT_ID = id("sand_spout");
    public static final ResourceLocation LEVER_ID = id("sealing_lever");

    /** From the plate to the doors shut: 0.25 s (D114). */
    public static final int SHUT_TICKS = 5;
    /** From the doors shut to the sand beginning: 1 s. */
    public static final int SAND_DELAY_TICKS = 20;
    /** A block of sand every 4 s, laid an eighth at a time (the trap sand's layers, like snow). */
    public static final int LAYER_TICKS = 80;
    public static final int STEPS_PER_LAYER = 8;
    public static final int STEP_TICKS = LAYER_TICKS / STEPS_PER_LAYER;
    /** The sand stops two blocks deep, leaving two blocks of air in a room four high. */
    public static final int SAND_LAYERS = 2;
    public static final int SAND_STEPS = SAND_LAYERS * STEPS_PER_LAYER;
    /** How long the spouts pour: until the sand is at its deepest. */
    public static final int POUR_TICKS = SAND_STEPS * STEP_TICKS;
    /** Under a stream: 1 damage a second (D121). */
    public static final float STREAM_DAMAGE = 1.0F;
    public static final int STREAM_EVERY = 20;
    /** The doors open by themselves 2 minutes after they shut (D121). */
    public static final int OPEN_AFTER_TICKS = 2 * 60 * 20;
    /** The room waits for its plate again 30 s after it opens. */
    public static final int RESET_TICKS = 30 * 20;
    /** No room is lower inside: the sand's two blocks and two blocks of air. */
    public static final int MIN_HEIGHT = SAND_LAYERS + 2;
    /** The lever is in the third or fourth block up the wall: above the highest sand, within a standing player's reach. */
    public static final int LEVER_LOWEST = SAND_LAYERS, LEVER_HIGHEST = SAND_LAYERS + 1;
    /** The least time any block of a room's shell takes to mine, whatever the tool: 60 s (D164; SealingRoomShell). */
    public static final int SHELL_BREAK_TICKS = 60 * 20;
    /** How often a part left in its active state checks that its room is still in that part of the cycle. */
    public static final int HEAL_TICKS = 20;

    /** The streams' damage: "was ground down by pouring sand"; armour does not lessen it (tools/gen_trap_assets.py). */
    public static final ResourceKey<DamageType> DAMAGE_TYPE = ResourceKey.create(Registries.DAMAGE_TYPE, id("sand_stream"));

    /** Writes that change no neighbour: no block update and no shape update is sent to the blocks round it. */
    static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    public enum Phase { WAITING, SEALING, SHUT, OPEN }

    private SealingRooms() {
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspDungeonsBossesLoot.MODID, path);
    }

    // ---- the clock -------------------------------------------------------------------------------------------------

    public static Phase phase(@Nullable RoomState s, long now) {
        if (s == null) return Phase.WAITING;
        if (s.isOpen()) return now < s.opened() + RESET_TICKS ? Phase.OPEN : Phase.WAITING;
        return now < shutAt(s) ? Phase.SEALING : Phase.SHUT;
    }

    public static long shutAt(RoomState s) {
        return s.pressed() + SHUT_TICKS;
    }

    public static long sandStart(RoomState s) {
        return shutAt(s) + SAND_DELAY_TICKS;
    }

    public static long timerOpensAt(RoomState s) {
        return shutAt(s) + OPEN_AFTER_TICKS;
    }

    /** How deep the sand stands, in eighths of a block, 0 to {@link #SAND_STEPS}. None once the room opens. */
    public static int sandSteps(@Nullable RoomState s, long now) {
        if (phase(s, now) != Phase.SHUT || now < sandStart(s)) return 0;
        return (int) Math.min(SAND_STEPS, (now - sandStart(s)) / STEP_TICKS);
    }

    /** The trap sand's layers in the row {@code row} blocks above the floor when the sand is {@code steps} deep. */
    public static int layersInRow(int steps, int row) {
        return Math.max(0, Math.min(STEPS_PER_LAYER, steps - STEPS_PER_LAYER * row));
    }

    public static boolean pouring(@Nullable RoomState s, long now) {
        return phase(s, now) == Phase.SHUT && now >= sandStart(s) && now < sandStart(s) + POUR_TICKS;
    }

    // ---- the rooms -------------------------------------------------------------------------------------------------

    /** One room of a copy: the copy, its place in the copy's list, its inner space. */
    public record Room(DungeonCopy copy, int index, BoundingBox inner) {
        /** The inner space and the block round it: floor, ceiling, walls and the doorways. */
        public BoundingBox shell() {
            return grow(inner, 1);
        }

        /** The copy's spots of {@code block} in the room's shell. */
        public List<TrapSpot> parts(ResourceLocation block) {
            return partsOf(copy.spots(), shell(), block);
        }

        public boolean inside(BlockPos pos) {
            return inner.isInside(pos);
        }

        @Nullable
        public RoomState state(ServerLevel level) {
            return CopyIndex.get(level).roomState(copy.id(), index);
        }
    }

    static BoundingBox grow(BoundingBox b, int by) {
        return new BoundingBox(b.minX() - by, b.minY() - by, b.minZ() - by, b.maxX() + by, b.maxY() + by, b.maxZ() + by);
    }

    private static List<TrapSpot> partsOf(List<TrapSpot> spots, BoundingBox shell, ResourceLocation block) {
        List<TrapSpot> out = new ArrayList<>();
        for (TrapSpot spot : spots) {
            if (spot.block().equals(block) && shell.isInside(spot.pos())) out.add(spot);
        }
        return out;
    }

    public static List<Room> rooms(DungeonCopy copy) {
        List<Room> out = new ArrayList<>(copy.rooms().size());
        for (int i = 0; i < copy.rooms().size(); i++) out.add(new Room(copy, i, copy.rooms().get(i)));
        return out;
    }

    /**
     * The room whose own {@code block} stands at {@code pos}: a copy's spot list holds that block there, inside the
     * room's shell. Null for a part a player set down (D127) or one outside every room. Read from memory only.
     */
    @Nullable
    public static Room roomOfPart(ServerLevel level, BlockPos pos, ResourceLocation block) {
        for (DungeonCopy copy : CopyIndex.get(level).copiesAt(pos)) {
            if (!copy.hasSpot(pos, block)) continue;
            for (Room room : rooms(copy)) {
                if (room.shell().isInside(pos)) return room;
            }
        }
        return null;
    }

    /** The room whose inner space holds {@code pos}, or null. */
    @Nullable
    public static Room roomAround(ServerLevel level, BlockPos pos) {
        for (DungeonCopy copy : CopyIndex.get(level).copiesAt(pos)) {
            for (Room room : rooms(copy)) {
                if (room.inside(pos)) return room;
            }
        }
        return null;
    }

    /**
     * Whether a copy's rooms are whole and safe, as the generator must build them; throws if not. Each room: its shell
     * inside the copy's bounds and apart from every other room's; at least {@link #MIN_HEIGHT} high inside; a plate in
     * its floor, a spout in its ceiling, a door in its shell outside its inner space; every lever in the third or
     * fourth block up a wall, facing into the room; and no plate, spout or door anywhere else in its shell.
     *
     * @throws IllegalArgumentException naming what is wrong
     */
    public static void check(BoundingBox box, List<TrapSpot> spots, List<BoundingBox> rooms) {
        List<BoundingBox> shells = new ArrayList<>();
        for (BoundingBox inner : rooms) {
            BoundingBox shell = grow(inner, 1);
            if (!box.isInside(shell.minX(), shell.minY(), shell.minZ()) || !box.isInside(shell.maxX(), shell.maxY(), shell.maxZ())) {
                throw new IllegalArgumentException("the Sealing Room " + inner + " and its walls do not lie inside " + box);
            }
            for (BoundingBox other : shells) {
                if (other.intersects(shell)) throw new IllegalArgumentException("the Sealing Room " + inner + " touches another room");
            }
            shells.add(shell);
            if (inner.getYSpan() < MIN_HEIGHT) throw new IllegalArgumentException("the Sealing Room " + inner + " is under " + MIN_HEIGHT + " high");
            int plates = 0, spouts = 0, doors = 0, levers = 0;
            for (TrapSpot spot : spots) {
                BlockPos p = spot.pos();
                if (!shell.isInside(p)) continue;
                boolean overFloor = p.getX() >= inner.minX() && p.getX() <= inner.maxX() && p.getZ() >= inner.minZ() && p.getZ() <= inner.maxZ();
                if (spot.block().equals(PLATE_ID)) {
                    if (!overFloor || p.getY() != inner.minY() - 1) throw new IllegalArgumentException("a Sealing Room plate at " + p + " is not in its room's floor");
                    plates++;
                } else if (spot.block().equals(SPOUT_ID)) {
                    if (!overFloor || p.getY() != inner.maxY() + 1) throw new IllegalArgumentException("a sand spout at " + p + " is not in its room's ceiling");
                    spouts++;
                } else if (spot.block().equals(DOOR_ID)) {
                    if (inner.isInside(p) || p.getY() < inner.minY() || p.getY() > inner.maxY()) throw new IllegalArgumentException("a Sealing Room door at " + p + " is not in its room's doorway");
                    doors++;
                } else if (spot.block().equals(LEVER_ID)) {
                    int up = p.getY() - inner.minY();
                    if (up < LEVER_LOWEST || up > LEVER_HIGHEST || !spot.facing().getAxis().isHorizontal() || !inner.isInside(p.relative(spot.facing()))) {
                        throw new IllegalArgumentException("a Sealing Room lever at " + p + " is not in a wall, facing in, " + LEVER_LOWEST + " or " + LEVER_HIGHEST + " blocks above the floor");
                    }
                    levers++;
                }
            }
            if (plates == 0 || spouts == 0 || doors == 0 || levers == 0) {
                throw new IllegalArgumentException("the Sealing Room " + inner + " lacks a part: " + plates + " plates, " + spouts + " spouts, " + doors + " doors, " + levers + " levers");
            }
        }
    }

    // ---- what players do -------------------------------------------------------------------------------------------

    /** Whether the room answers to {@code player} at all: alive, not in creative or spectator mode. */
    public static boolean answersTo(Player player) {
        return player.isAlive() && !player.isSpectator() && !player.isCreative();
    }

    /**
     * A player stands on the plate at {@code plate}. The room seals if the plate is its own and armed, the player stands
     * inside the room, the room is waiting, and its lever is ready. Returns whether it sealed.
     */
    public static boolean press(ServerLevel level, BlockPos plate, BlockState plateState, Player player) {
        if (!TrapBlock.isArmed(plateState) || !answersTo(player)) return false;
        Room room = roomOfPart(level, plate, PLATE_ID);
        if (room == null || !room.inside(player.blockPosition())) return false;
        CopyIndex index = CopyIndex.get(level);
        if (index.roomState(room.copy().id(), room.index()) != null || !leverReady(level, room)) return false;
        long now = level.getGameTime();
        RoomState state = new RoomState(now, RoomState.SHUT);
        index.setRoomState(room.copy().id(), room.index(), state);
        for (TrapSpot door : room.parts(DOOR_ID)) {
            BlockState s = loadedState(level, door.pos());
            if (s != null && s.getBlock() instanceof SealingDoorBlock && TrapBlock.isArmed(s)) {
                level.blockEvent(door.pos(), s.getBlock(), SealingDoorBlockEntity.EVENT_CLOSING, 0);
            }
        }
        level.playSound(null, plate, SoundEvents.STONE_PRESSURE_PLATE_CLICK_ON, SoundSource.BLOCKS, 0.8F, 0.6F);
        sound(level, room, SoundEvents.PISTON_EXTEND, 1.2F, 0.5F);
        apply(level, room, state, now);
        return true;
    }

    /**
     * Whether the room may seal: one of its own levers stands, armed, in a loaded chunk, with nothing in front of it a
     * player would have to break. A room never shuts without a way out (the timer aside).
     */
    public static boolean leverReady(ServerLevel level, Room room) {
        for (TrapSpot spot : room.parts(LEVER_ID)) {
            BlockState s = loadedState(level, spot.pos());
            if (s == null || !(s.getBlock() instanceof SealingLeverBlock) || !TrapBlock.isArmed(s)) continue;
            BlockPos front = spot.pos().relative(s.getValue(SealingLeverBlock.FACING));
            BlockState f = loadedState(level, front);
            if (f != null && f.getCollisionShape(level, front).isEmpty() && !f.is(TrapBlocks.TRAP_SAND.get())) return true;
        }
        return false;
    }

    /**
     * A player pulls the lever at {@code lever}, on {@code face}. It opens the room if the lever is armed and the room's
     * own, the player pulls its face from inside the room, and the room is sealing or shut. Nobody opens it from outside.
     */
    public static boolean pull(ServerLevel level, BlockPos lever, BlockState leverState, Player player, Direction face) {
        if (!TrapBlock.isArmed(leverState) || player.isSpectator() || !player.isAlive() || face != leverState.getValue(SealingLeverBlock.FACING)) return false;
        Room room = roomOfPart(level, lever, LEVER_ID);
        if (room == null || !room.inside(player.blockPosition())) return false;
        RoomState state = room.state(level);
        long now = level.getGameTime();
        Phase phase = phase(state, now);
        if (phase != Phase.SEALING && phase != Phase.SHUT) return false;
        open(level, room, state, now);
        return true;
    }

    // ---- the cycle -------------------------------------------------------------------------------------------------

    /** Moves every room in a cycle on by one tick (from {@link SealingRoomTicker}). Reads nothing for waiting rooms. */
    public static void tick(ServerLevel level) {
        CopyIndex index = CopyIndex.get(level);
        if (!index.hasRoomStates()) return;
        long now = level.getGameTime();
        for (Map.Entry<Long, RoomState> e : index.roomStates().entrySet()) {
            DungeonCopy copy = index.byId(CopyIndex.copyOfKey(e.getKey()));
            int i = CopyIndex.roomOfKey(e.getKey());
            if (copy == null || i >= copy.rooms().size()) continue; // dropped with its copy
            Room room = new Room(copy, i, copy.rooms().get(i));
            RoomState state = e.getValue();
            if (!state.isOpen() && now >= timerOpensAt(state)) {
                open(level, room, state, now);
            } else if (state.isOpen() && now >= state.opened() + RESET_TICKS) {
                index.setRoomState(copy.id(), i, null);
                apply(level, room, null, now);
                for (TrapSpot plate : room.parts(PLATE_ID)) {
                    if (level.isLoaded(plate.pos())) level.playSound(null, plate.pos(), SoundEvents.STONE_PRESSURE_PLATE_CLICK_OFF, SoundSource.BLOCKS, 0.8F, 0.5F);
                }
            } else {
                apply(level, room, state, now);
                streams(level, room, state, now);
            }
        }
    }

    private static void open(ServerLevel level, Room room, RoomState state, long now) {
        RoomState opened = state.openAt(now);
        CopyIndex.get(level).setRoomState(room.copy().id(), room.index(), opened);
        for (TrapSpot door : room.parts(DOOR_ID)) {
            BlockState s = loadedState(level, door.pos());
            if (s != null && s.getBlock() instanceof SealingDoorBlock && TrapBlock.isArmed(s)) {
                level.blockEvent(door.pos(), s.getBlock(), SealingDoorBlockEntity.EVENT_OPENING, 0);
            }
        }
        sound(level, room, SoundEvents.PISTON_CONTRACT, 1.2F, 0.5F);
        sound(level, room, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0F, 0.8F);
        apply(level, room, opened, now);
    }

    /**
     * Brings every loaded part of the room to where the cycle stands: doors shut or open, the plate pressed, the spouts
     * pouring, the lever lit, the sand at its depth or crumbled. Only changes what differs; never reads or writes an
     * unloaded position.
     */
    static void apply(ServerLevel level, Room room, @Nullable RoomState state, long now) {
        Phase phase = phase(state, now);
        boolean shutting = false, opening = false;
        for (TrapSpot spot : room.parts(DOOR_ID)) {
            BlockState s = loadedState(level, spot.pos());
            if (s == null || !(s.getBlock() instanceof SealingDoorBlock)) continue;
            boolean want = phase == Phase.SHUT && TrapBlock.isArmed(s);
            boolean shut = s.getValue(SealingDoorBlock.SHUT);
            if (want && !shut && SealingDoorBlock.clearDoorway(level, spot.pos(), s, room.inner())) {
                level.setBlock(spot.pos(), s.setValue(SealingDoorBlock.SHUT, true), QUIET);
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, s), spot.pos().getX() + 0.5, spot.pos().getY() + 0.1, spot.pos().getZ() + 0.5, 3, 0.4, 0.05, 0.4, 0.02);
                shutting = true;
            } else if (!want && shut) {
                level.setBlock(spot.pos(), s.setValue(SealingDoorBlock.SHUT, false), QUIET);
                opening = true;
            }
        }
        if (shutting) sound(level, room, SoundEvents.IRON_DOOR_CLOSE, 1.5F, 0.45F);
        setFlag(level, room.parts(PLATE_ID), SealingPlateBlock.class, SealingPlateBlock.PRESSED, phase != Phase.WAITING);
        setFlag(level, room.parts(SPOUT_ID), SandSpoutBlock.class, SandSpoutBlock.POURING, pouring(state, now));
        setFlag(level, room.parts(LEVER_ID), SealingLeverBlock.class, SealingLeverBlock.LIT, phase == Phase.OPEN);
        if (phase == Phase.SEALING || phase == Phase.SHUT) {
            if (sand(level, room, sandSteps(state, now))) sound(level, room, SoundEvents.SAND_PLACE, 0.6F, 0.7F);
        } else if (crumble(level, room)) {
            sound(level, room, SoundEvents.SAND_BREAK, 1.2F, 0.6F);
        }
        if (opening) sound(level, room, SoundEvents.DEEPSLATE_TILES_BREAK, 0.8F, 0.6F);
    }

    private static void setFlag(ServerLevel level, List<TrapSpot> spots, Class<? extends Block> type,
                                net.minecraft.world.level.block.state.properties.BooleanProperty flag, boolean on) {
        for (TrapSpot spot : spots) {
            BlockState s = loadedState(level, spot.pos());
            if (s == null || !type.isInstance(s.getBlock())) continue;
            boolean want = on && TrapBlock.isArmed(s);
            if (s.getValue(flag) != want) level.setBlock(spot.pos(), s.setValue(flag, want), QUIET);
        }
    }

    /**
     * Lays the sand {@code steps} eighths deep over the room's floor: into air or trap sand only, the second block only
     * over a full first one, lifting whoever stands in it. Returns whether any sand was added.
     */
    private static boolean sand(ServerLevel level, Room room, int steps) {
        BoundingBox in = room.inner();
        TrapSandBlock block = TrapBlocks.TRAP_SAND.get();
        boolean added = false;
        for (int x = in.minX(); x <= in.maxX(); x++) {
            for (int z = in.minZ(); z <= in.maxZ(); z++) {
                for (int row = 0; row < SAND_LAYERS; row++) {
                    BlockPos pos = new BlockPos(x, in.minY() + row, z);
                    BlockState s = loadedState(level, pos);
                    if (s == null) break;
                    int want = layersInRow(steps, row);
                    int have = s.is(block) ? s.getValue(TrapSandBlock.LAYERS) : 0;
                    if (!s.is(block) && !s.isAir()) break; // a block that is not air or sand: this column stops here
                    if (want == have) {
                        if (have < STEPS_PER_LAYER) break;
                        continue;
                    }
                    if (want == 0) {
                        level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), QUIET);
                    } else {
                        level.setBlock(pos, block.defaultBlockState().setValue(TrapSandBlock.LAYERS, want), QUIET);
                        if (want > have) {
                            lift(level, pos, pos.getY() + want / (double) STEPS_PER_LAYER);
                            added = true;
                        }
                    }
                    if (want < STEPS_PER_LAYER) break; // the next block up only over a full one
                }
            }
        }
        return added;
    }

    /** Takes every block of trap sand out of the room's inner space, dropping nothing. Returns whether any was there. */
    private static boolean crumble(ServerLevel level, Room room) {
        BoundingBox in = room.inner();
        boolean any = false;
        for (int x = in.minX(); x <= in.maxX(); x++) {
            for (int z = in.minZ(); z <= in.maxZ(); z++) {
                for (int y = in.minY(); y <= in.maxY(); y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState s = loadedState(level, pos);
                    if (s == null || !s.is(TrapBlocks.TRAP_SAND.get())) continue;
                    TrapSandBlock.crumble(level, pos, s);
                    any = true;
                }
            }
        }
        return any;
    }

    /** Lifts whoever stands in the sand at {@code pos} onto its new top, if there is room over them. */
    private static void lift(ServerLevel level, BlockPos pos, double top) {
        AABB column = new AABB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, top, pos.getZ() + 1);
        List<Entity> found = new ArrayList<>(level.getEntities((Entity) null, column, e -> !e.isSpectator() && e.isAlive()));
        for (Player p : TrapNearby.testPlayersTouching(level, Vec3.atCenterOf(pos), column)) {
            if (!found.contains(p) && !p.isSpectator()) found.add(p);
        }
        for (Entity e : found) {
            if (e.isPassenger() || e.getY() >= top || e.getY() < pos.getY() - 0.5) continue;
            AABB moved = e.getBoundingBox().move(0, top - e.getY(), 0);
            if (!level.noCollision(e, moved)) continue;
            if (e instanceof ServerPlayer sp) {
                sp.connection.teleport(sp.getX(), top, sp.getZ(), sp.getYRot(), sp.getXRot());
            } else {
                e.teleportTo(e.getX(), top, e.getZ());
            }
            e.resetFallDistance();
        }
    }

    /** Once a second while the spouts pour, every living thing under a pouring spout takes {@link #STREAM_DAMAGE}. */
    private static void streams(ServerLevel level, Room room, RoomState state, long now) {
        if (!pouring(state, now) || (now - sandStart(state)) % STREAM_EVERY != 0) return;
        DamageSource source = damageSource(level);
        for (TrapSpot spot : room.parts(SPOUT_ID)) {
            BlockState s = loadedState(level, spot.pos());
            if (s == null || !(s.getBlock() instanceof SandSpoutBlock) || !TrapBlock.isArmed(s)) continue;
            BlockPos p = spot.pos();
            AABB stream = streamBox(p, room.inner().minY());
            List<LivingEntity> hit = new ArrayList<>(level.getEntitiesOfClass(LivingEntity.class, stream, SealingRooms::hurtByStream));
            for (Player player : TrapNearby.testPlayersTouching(level, Vec3.atCenterOf(p), stream)) {
                if (!hit.contains(player) && hurtByStream(player)) hit.add(player);
            }
            for (LivingEntity e : hit) e.hurt(source, STREAM_DAMAGE);
            level.playSound(null, p.below(), SoundEvents.SAND_FALL, SoundSource.BLOCKS, 0.7F, 0.8F);
        }
    }

    /** The stream under the spout at {@code spout}: a narrow column from the ceiling to the room's floor. */
    public static AABB streamBox(BlockPos spout, int floorY) {
        return new AABB(spout.getX() + 0.3, floorY, spout.getZ() + 0.3, spout.getX() + 0.7, spout.getY(), spout.getZ() + 0.7);
    }

    /** Living things are hurt by a stream; players in creative or spectator mode are left alone. */
    public static boolean hurtByStream(LivingEntity e) {
        return e.isAlive() && !e.isSpectator() && !(e instanceof Player p && p.isCreative());
    }

    public static DamageSource damageSource(Level level) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE_TYPE));
    }

    // ---- parts left behind -----------------------------------------------------------------------------------------

    /**
     * A part's own check ({@link #HEAL_TICKS} apart while it is in an active state): whether its room is still in the
     * part of the cycle that state belongs to. A door shut, a plate pressed, a spout pouring or a lever lit whose room
     * has moved on (it went on while the chunk was unloaded), whose copy is gone, or which no room owns (a state set by a
     * command), goes back to rest. Returns whether the part is still active, so it looks again.
     */
    static boolean heal(ServerLevel level, BlockPos pos, BlockState state) {
        long now = level.getGameTime();
        if (state.getBlock() instanceof SealingDoorBlock && state.getValue(SealingDoorBlock.SHUT)) {
            return keepOrRest(level, pos, state, SealingDoorBlock.SHUT, ph -> ph == Phase.SHUT, DOOR_ID, now);
        }
        if (state.getBlock() instanceof SealingPlateBlock && state.getValue(SealingPlateBlock.PRESSED)) {
            return keepOrRest(level, pos, state, SealingPlateBlock.PRESSED, ph -> ph != Phase.WAITING, PLATE_ID, now);
        }
        if (state.getBlock() instanceof SealingLeverBlock && state.getValue(SealingLeverBlock.LIT)) {
            return keepOrRest(level, pos, state, SealingLeverBlock.LIT, ph -> ph == Phase.OPEN, LEVER_ID, now);
        }
        if (state.getBlock() instanceof SandSpoutBlock && state.getValue(SandSpoutBlock.POURING)) {
            Room room = roomOfPart(level, pos, SPOUT_ID);
            if (room != null && pouring(room.state(level), now)) return true;
            level.setBlock(pos, state.setValue(SandSpoutBlock.POURING, false), QUIET);
            return false;
        }
        return false;
    }

    private static boolean keepOrRest(ServerLevel level, BlockPos pos, BlockState state, net.minecraft.world.level.block.state.properties.BooleanProperty flag,
                                      java.util.function.Predicate<Phase> keeps, ResourceLocation id, long now) {
        Room room = roomOfPart(level, pos, id);
        if (room != null && keeps.test(phase(room.state(level), now))) return true;
        level.setBlock(pos, state.setValue(flag, false), QUIET);
        return false;
    }

    /**
     * How many layers the trap sand at {@code pos} may have: its room's depth there while the room is shut, else none
     * (it is not in a room, its room has opened, or it is above the sand's two blocks).
     */
    static int sandAllowed(ServerLevel level, BlockPos pos) {
        Room room = roomAround(level, pos);
        if (room == null) return 0;
        int row = pos.getY() - room.inner().minY();
        if (row < 0 || row >= SAND_LAYERS) return 0;
        return layersInRow(sandSteps(room.state(level), level.getGameTime()), row);
    }

    // ---- helpers ---------------------------------------------------------------------------------------------------

    /** The block at {@code pos}, or null when its chunk is not loaded (it is never loaded for this). */
    @Nullable
    static BlockState loadedState(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) ? level.getBlockState(pos) : null;
    }

    private static void sound(ServerLevel level, Room room, SoundEvent sound, float volume, float pitch) {
        BoundingBox in = room.inner();
        BlockPos mid = new BlockPos((in.minX() + in.maxX()) / 2, in.minY() + 1, (in.minZ() + in.maxZ()) / 2);
        if (level.isLoaded(mid)) level.playSound(null, mid, sound, SoundSource.BLOCKS, volume, pitch);
    }
}
