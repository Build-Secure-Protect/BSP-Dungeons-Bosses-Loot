package com.mrgregles.bsp_dungeons_bosses_loot.copy;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.SealingRooms;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;

/**
 * The dungeon copies of one level: each copy's bounds, whether it is an arena copy, its generator's trap spots, its
 * entrance, its Sealing Rooms, the Memory Stone marks of the players in it, and where each of its Sealing Rooms is in
 * its cycle ({@link RoomState}), its parts ({@link CopyParts}: vault doors, Boss Altar, chests, puzzle) and its seal
 * ({@link CopySeal}). Saved with the level and held in memory while it runs, so
 * every question is answered from memory: no lookup reads a chunk or a block, loaded or not. Server thread only.
 *
 * <p><b>Marks</b> (Trap Blocks brief, section 1): each player has at most one mark per copy, the newest. A mark is
 * forgotten after {@link #MARK_LASTS_TICKS}, when the player is seen outside the copy's bounds or in another level
 * ({@link #sweepMarks}, every second from {@link CopyMarkSweeper}), when the copy's boss returns ({@link #bossReturned}),
 * and with the copy. Marks live here, in the copy's saved data, never in player data.
 *
 * <p><b>Protected spots</b> (D211): every block of a copy's parts is held in a map from position to copy, so
 * {@link #protectedCopy} answers a break, a blast or a piston from memory.
 *
 * <p>Copies are found through a grid of 256-block cells, so a lookup checks only the copies whose bounds touch the
 * position's cell.
 *
 * <p>The dungeon structure registers each copy it makes here under the copy's key ({@link #register(String, BoundingBox,
 * boolean, List, BlockPos, List, CopyParts, List)}, from {@code structure/CopyRegistrar} at the next server tick), so a
 * copy registers once whatever order its chunks are made in; the GameTests and the dev rooms register keyless copies.
 */
public final class CopyIndex extends SavedData {
    /** The file under the level's {@code data/} folder. */
    public static final String NAME = BspDungeonsBossesLoot.MODID + "_copies";
    /** The widest copy accepted on x or z: the largest dungeon is about 160 across. */
    public static final int MAX_WIDTH = 512;
    private static final int CELL_SHIFT = 8;
    /** How long a Memory Stone's mark lasts after the stone last saw the player: 30 minutes (D114). */
    public static final long MARK_LASTS_TICKS = 30L * 60L * 20L;

    private final Map<Integer, DungeonCopy> copies = new LinkedHashMap<>();
    private final Map<Long, List<DungeonCopy>> cells = new HashMap<>();
    /** Copy id to each player's mark in it. */
    private final Map<Integer, Map<UUID, MemoryMark>> marks = new HashMap<>();
    /** The Sealing Rooms that are not waiting for their plate: {@link #roomKey} to its state. */
    private final Map<Long, RoomState> roomStates = new LinkedHashMap<>();
    /** Each copy's seal. Every known copy has one. */
    private final Map<Integer, CopySeal> seals = new HashMap<>();
    /** Each protected block (its {@code asLong}) to its copy's id; 0 for none. */
    private final Long2IntOpenHashMap guarded = new Long2IntOpenHashMap();
    /** Each structure-made copy's key (DBL-3c, D357: dimension, structure, origin and salt) to its id, so a copy registers once. */
    private final Map<String, Integer> keys = new HashMap<>();
    /**
     * The trap spots waiting for their copy's boss's return to reach them (D116): copy id to the spots' positions, every
     * spot of the copy from the moment the boss returns until its trap is put back or left alone ({@code TrapReturns}).
     */
    private final Map<Integer, LongLinkedOpenHashSet> trapReturns = new LinkedHashMap<>();
    /** Each structure-made copy's guard spots, by copy id. */
    private final Map<Integer, List<BlockPos>> guards = new HashMap<>();
    /**
     * The guard spots that wake the next time a player comes near (DBL-3e, D399, D400): copy id to the spots' indexes in
     * {@link #guardSpots}. A copy's spots all wait when it registers (never in an arena copy) and again at the boss's
     * return for each spot whose guards are all gone (D401).
     */
    private final Map<Integer, BitSet> guardsWaiting = new HashMap<>();
    /** The living guards each spot spawned (D401): copy id to spot index to the guards' UUIDs. */
    private final Map<Integer, Map<Integer, Set<UUID>>> guardsAlive = new HashMap<>();
    /** Each structure-made copy's pits (D479), by copy id. */
    private final Map<Integer, List<PitLid>> pits = new HashMap<>();
    /** Each pit's plate (its {@code asLong}) to its pit, for every known copy's pits. */
    private final Map<Long, PitLid> pitPlates = new HashMap<>();
    private int nextId = 1;
    /** Goes up whenever a copy with Sealing Rooms comes or goes, so the clients are told the rooms' shells again. Not saved. */
    private int roomsVersion;

    public CopyIndex() {
    }

    /** The level's index, read from its saved data the first time and held in memory after. */
    public static CopyIndex get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(CopyIndex::load, CopyIndex::new, NAME);
    }

    /** Records a copy with no entrance (a Recall Rune with no mark to go to fizzles there). See {@link #register(BoundingBox, boolean, List, BlockPos)}. */
    public DungeonCopy register(BoundingBox box, boolean arena, List<TrapSpot> spots) {
        return register(box, arena, spots, null);
    }

    /**
     * Records a copy and returns it with its new id. Every trap spot and the entrance must lie inside the bounds. The
     * dungeon generator calls this when it places a copy; until the structures exist, only the GameTests do.
     *
     * @param entrance the block a player is sent to stand in by a Recall Rune when they have no mark (D117)
     * @throws IllegalArgumentException when the bounds are wider than {@link #MAX_WIDTH}, or a spot or the entrance lies outside them
     */
    public DungeonCopy register(BoundingBox box, boolean arena, List<TrapSpot> spots, @Nullable BlockPos entrance) {
        return register(box, arena, spots, entrance, List.of());
    }

    /**
     * Records a copy with its Sealing Rooms: each room's inner space, its parts among {@code spots}. Every room must be
     * whole and safe as {@link SealingRooms#check} says: at least 4 high, its lever above the highest sand and within
     * reach, a plate in its floor, a spout in its ceiling and at least one door.
     *
     * @throws IllegalArgumentException as {@link #register(BoundingBox, boolean, List, BlockPos)}, and for a room that is not whole and safe
     */
    public DungeonCopy register(BoundingBox box, boolean arena, List<TrapSpot> spots, @Nullable BlockPos entrance, List<BoundingBox> rooms) {
        return register(box, arena, spots, entrance, rooms, CopyParts.NONE);
    }

    /**
     * Records a copy with its parts too: its vault doors, Boss Altar, Legendary chest, other chests and puzzle (New Blocks
     * brief, rule 3). Every one of their blocks becomes a protected spot (D211), and the copy starts sealed with a new
     * seed ({@link CopySeal#fresh}).
     *
     * @throws IllegalArgumentException as {@link #register(BoundingBox, boolean, List, BlockPos, List)}, and for parts that do not fit ({@link CopyParts#check})
     */
    public DungeonCopy register(BoundingBox box, boolean arena, List<TrapSpot> spots, @Nullable BlockPos entrance, List<BoundingBox> rooms, CopyParts parts) {
        if (box.getXSpan() > MAX_WIDTH || box.getZSpan() > MAX_WIDTH) {
            throw new IllegalArgumentException("a copy may be at most " + MAX_WIDTH + " blocks across, not " + box);
        }
        for (TrapSpot spot : spots) {
            if (!box.isInside(spot.pos())) throw new IllegalArgumentException("trap spot " + spot.pos() + " lies outside " + box);
        }
        if (entrance != null && !box.isInside(entrance)) throw new IllegalArgumentException("the entrance " + entrance + " lies outside " + box);
        SealingRooms.check(box, spots, rooms);
        parts.check(box);
        DungeonCopy copy = new DungeonCopy(nextId++, box, arena, spots, entrance, rooms, parts);
        if (!rooms.isEmpty() || !parts.vaults().isEmpty()) roomsVersion++;
        add(copy);
        seals.put(copy.id(), CopySeal.fresh(newSeed(0L)));
        setDirty();
        return copy;
    }

    /**
     * Records a copy a structure made, under its {@code key} (D357), with its guard spots: as
     * {@link #register(BoundingBox, boolean, List, BlockPos, List, CopyParts)}. A key already known registers nothing and
     * returns the copy it names, so a copy is registered exactly once.
     *
     * @throws IllegalArgumentException as that method, for an empty key, and for a guard spot outside the bounds
     */
    public DungeonCopy register(String key, BoundingBox box, boolean arena, List<TrapSpot> spots, @Nullable BlockPos entrance, List<BoundingBox> rooms,
                                CopyParts parts, List<BlockPos> guardSpots) {
        return register(key, box, arena, spots, entrance, rooms, parts, guardSpots, List.of());
    }

    /**
     * As {@link #register(String, BoundingBox, boolean, List, BlockPos, List, CopyParts, List)}, with the copy's pits
     * (D479): each pit's plate opens its lid while pressed ({@link com.mrgregles.bsp_dungeons_bosses_loot.trap.PitLids}).
     *
     * @throws IllegalArgumentException as that method, and for a pit that does not lie inside the bounds or whose plate
     *                                  another pit of the copy already has
     */
    public DungeonCopy register(String key, BoundingBox box, boolean arena, List<TrapSpot> spots, @Nullable BlockPos entrance, List<BoundingBox> rooms,
                                CopyParts parts, List<BlockPos> guardSpots, List<PitLid> pitLids) {
        if (key == null || key.isEmpty()) throw new IllegalArgumentException("a structure's copy needs a key");
        DungeonCopy known = byKey(key);
        if (known != null) return known;
        for (BlockPos g : guardSpots) if (!box.isInside(g)) throw new IllegalArgumentException("guard spot " + g + " lies outside " + box);
        java.util.Set<BlockPos> plates = new java.util.HashSet<>();
        for (PitLid pit : pitLids) {
            if (!pit.within(box)) throw new IllegalArgumentException("the pit at " + pit.plate() + " does not lie inside " + box);
            if (!plates.add(pit.plate())) throw new IllegalArgumentException("two pits share the plate at " + pit.plate());
        }
        DungeonCopy copy = register(box, arena, spots, entrance, rooms, parts);
        keys.put(key, copy.id());
        if (!pitLids.isEmpty()) addPits(copy.id(), List.copyOf(pitLids));
        if (!guardSpots.isEmpty()) {
            guards.put(copy.id(), guardSpots.stream().map(BlockPos::immutable).toList());
            if (!arena) guardsWaiting.put(copy.id(), allSpots(guardSpots.size()));
        }
        setDirty();
        return copy;
    }

    /** The copy a structure registered under {@code key}, or null. */
    @Nullable
    public DungeonCopy byKey(String key) {
        Integer id = keys.get(key);
        return id == null ? null : copies.get(id);
    }

    /** The key a structure registered the copy under, or null for a keyless copy. */
    @Nullable
    public String keyOf(int copyId) {
        for (Map.Entry<String, Integer> e : keys.entrySet()) if (e.getValue() == copyId) return e.getKey();
        return null;
    }

    /** The copy's pits (D479; empty for a copy no structure made, or one with no pit rolled). */
    public List<PitLid> pits(int copyId) {
        return pits.getOrDefault(copyId, List.of());
    }

    /** The pit whose plate is at {@code plate} in a known copy, or null. */
    @Nullable
    public PitLid pitAt(BlockPos plate) {
        return pitPlates.isEmpty() ? null : pitPlates.get(plate.asLong());
    }

    private void addPits(int copyId, List<PitLid> list) {
        pits.put(copyId, list);
        for (PitLid p : list) pitPlates.put(p.plate().asLong(), p);
    }

    private boolean pitKnown(PitLid pit) {
        for (List<PitLid> list : pits.values()) if (list.contains(pit)) return true;
        return false;
    }

    /** The copy's guard spots (empty for a copy no structure made). */
    public List<BlockPos> guardSpots(int copyId) {
        return guards.getOrDefault(copyId, List.of());
    }

    // ---- guards (DBL-3e) -------------------------------------------------------------------------------------------

    private static BitSet allSpots(int n) {
        BitSet b = new BitSet(n);
        b.set(0, n);
        return b;
    }

    /** Whether any copy of the level has a guard spot waiting for a player to come near. */
    public boolean hasWaitingGuards() {
        return !guardsWaiting.isEmpty();
    }

    /** The indexes (in {@link #guardSpots}) of the copy's spots waiting for a player to come near, in order. */
    public List<Integer> waitingGuardSpots(int copyId) {
        BitSet b = guardsWaiting.get(copyId);
        if (b == null) return List.of();
        List<Integer> out = new ArrayList<>(b.cardinality());
        for (int i = b.nextSetBit(0); i >= 0; i = b.nextSetBit(i + 1)) out.add(i);
        return out;
    }

    /** Whether the copy's spot {@code spot} waits for a player to come near. */
    public boolean guardSpotWaiting(int copyId, int spot) {
        BitSet b = guardsWaiting.get(copyId);
        return b != null && b.get(spot);
    }

    /**
     * The copy's spot {@code spot} spawned {@code spawned}: it stops waiting until the boss returns, and these are its
     * living guards. Ignored for a copy or spot not known.
     */
    public void guardsSpawned(int copyId, int spot, Collection<UUID> spawned) {
        if (spot < 0 || spot >= guardSpots(copyId).size()) return;
        BitSet b = guardsWaiting.get(copyId);
        if (b != null) {
            b.clear(spot);
            if (b.isEmpty()) guardsWaiting.remove(copyId);
        }
        if (!spawned.isEmpty()) guardsAlive.computeIfAbsent(copyId, k -> new HashMap<>()).computeIfAbsent(spot, k -> new java.util.LinkedHashSet<>()).addAll(spawned);
        setDirty();
    }

    /** The guard {@code guard} of the copy's spot {@code spot} is gone for good (killed, or taken out of the world). */
    public void guardGone(int copyId, int spot, UUID guard) {
        Map<Integer, Set<UUID>> bySpot = guardsAlive.get(copyId);
        Set<UUID> alive = bySpot == null ? null : bySpot.get(spot);
        if (alive == null || !alive.remove(guard)) return;
        if (alive.isEmpty()) bySpot.remove(spot);
        if (bySpot.isEmpty()) guardsAlive.remove(copyId);
        setDirty();
    }

    /** The guard {@code from} of the copy's spot {@code spot} became {@code to} (a husk drowned into a zombie): {@code to} is that spot's guard now. */
    public void guardConverted(int copyId, int spot, UUID from, UUID to) {
        if (spot < 0 || spot >= guardSpots(copyId).size()) return;
        Map<Integer, Set<UUID>> bySpot = guardsAlive.computeIfAbsent(copyId, k -> new HashMap<>());
        Set<UUID> alive = bySpot.computeIfAbsent(spot, k -> new java.util.LinkedHashSet<>());
        alive.remove(from);
        alive.add(to);
        setDirty();
    }

    /** The living guards the copy's spot {@code spot} spawned (a copy of the set). */
    public Set<UUID> livingGuards(int copyId, int spot) {
        Map<Integer, Set<UUID>> bySpot = guardsAlive.get(copyId);
        Set<UUID> alive = bySpot == null ? null : bySpot.get(spot);
        return alive == null ? Set.of() : Set.copyOf(alive);
    }

    /** How many living guards the copy's spots spawned in all. */
    public int livingGuardCount(int copyId) {
        Map<Integer, Set<UUID>> bySpot = guardsAlive.get(copyId);
        return bySpot == null ? 0 : bySpot.values().stream().mapToInt(Set::size).sum();
    }

    /** Forgets a copy. Returns whether it was known. */
    public boolean remove(int id) {
        DungeonCopy copy = copies.remove(id);
        if (copy == null) return false;
        if (!copy.rooms().isEmpty() || !copy.parts().vaults().isEmpty()) roomsVersion++;
        marks.remove(id);
        seals.remove(id);
        keys.values().removeIf(v -> v == id);
        guards.remove(id);
        guardsWaiting.remove(id);
        guardsAlive.remove(id);
        if (pits.remove(id) != null) pitPlates.values().removeIf(p -> !pitKnown(p));
        trapReturns.remove(id);
        roomStates.keySet().removeIf(k -> copyOfKey(k) == id);
        if (!copy.parts().isEmpty()) rebuildGuarded();
        forEachCell(copy.box(), key -> {
            List<DungeonCopy> list = cells.get(key);
            if (list != null) {
                list.remove(copy);
                if (list.isEmpty()) cells.remove(key);
            }
        });
        setDirty();
        return true;
    }

    @Nullable
    public DungeonCopy byId(int id) {
        return copies.get(id);
    }

    public Collection<DungeonCopy> all() {
        return Collections.unmodifiableCollection(copies.values());
    }

    /** The copies whose bounds hold {@code pos} (copies do not overlap, but an arena copy is never ruled out). */
    public List<DungeonCopy> copiesAt(BlockPos pos) {
        List<DungeonCopy> list = cells.get(cellKey(pos.getX(), pos.getZ()));
        if (list == null) return List.of();
        List<DungeonCopy> found = new ArrayList<>(1);
        for (DungeonCopy copy : list) {
            if (copy.contains(pos)) found.add(copy);
        }
        return found;
    }

    /**
     * Whether a trap a player sets down at {@code pos} is armed: inside a copy's bounds it is (D115), outside every
     * copy it is not, and inside an arena copy it never is, even where another copy's bounds also reach (D129).
     */
    public boolean armsPlayerPlacedTrap(BlockPos pos) {
        List<DungeonCopy> found = copiesAt(pos);
        if (found.isEmpty()) return false;
        for (DungeonCopy copy : found) {
            if (copy.arena()) return false;
        }
        return true;
    }

    /** Forgets every copy (the GameTest server's start, so copies left by an earlier test run never count). */
    public void clearAll() {
        copies.clear();
        cells.clear();
        marks.clear();
        roomStates.clear();
        seals.clear();
        guarded.clear();
        keys.clear();
        guards.clear();
        guardsWaiting.clear();
        guardsAlive.clear();
        pits.clear();
        pitPlates.clear();
        trapReturns.clear();
        roomsVersion++;
        setDirty();
    }

    // ---- Memory Stone marks ---------------------------------------------------------------------------------------

    /** Gives {@code player} a mark in copy {@code copyId}, replacing any older one there. Ignored for a copy not known. */
    public void mark(int copyId, UUID player, MemoryMark mark) {
        if (!copies.containsKey(copyId)) return;
        marks.computeIfAbsent(copyId, k -> new HashMap<>()).put(player, mark);
        setDirty();
    }

    /** The player's mark in the copy, or null when they have none or it is older than {@link #MARK_LASTS_TICKS} (then it is forgotten). */
    @Nullable
    public MemoryMark markOf(int copyId, UUID player, long now) {
        Map<UUID, MemoryMark> inCopy = marks.get(copyId);
        MemoryMark mark = inCopy == null ? null : inCopy.get(player);
        if (mark == null) return null;
        if (expired(mark, now)) {
            forget(copyId, player);
            return null;
        }
        return mark;
    }

    private static boolean expired(MemoryMark mark, long now) {
        return now - mark.time() >= MARK_LASTS_TICKS;
    }

    /** Forgets one player's mark in one copy. */
    public void forget(int copyId, UUID player) {
        Map<UUID, MemoryMark> inCopy = marks.get(copyId);
        if (inCopy != null && inCopy.remove(player) != null) {
            if (inCopy.isEmpty()) marks.remove(copyId);
            setDirty();
        }
    }

    /** How many players hold a mark in the copy (expired ones included until they are swept). */
    public int markCount(int copyId) {
        Map<UUID, MemoryMark> inCopy = marks.get(copyId);
        return inCopy == null ? 0 : inCopy.size();
    }

    public boolean hasMarks() {
        return !marks.isEmpty();
    }

    /**
     * <b>The boss return hook.</b> When a copy's boss returns, everything the copy remembers of the last visit is reset:
     * every Memory Stone mark in it is forgotten, and its seal closes with a new seed (D47): the puzzle is unsolved again
     * and its answer rolls anew; every trap spot of the copy waits for its trap to come back (D116, {@link #trapReturns});
     * every guard spot whose guards are all gone waits for a player to come near again (D401); a spot whose guard still
     * lives, wherever it is, does not.
     * The boss tasks call this through {@link CopySeals#bossReturned}, which also resets the puzzle's rule and puts back
     * the traps whose land is loaded ({@code TrapReturns}); the rest come back when their chunk loads.
     */
    public void bossReturned(int copyId) {
        if (marks.remove(copyId) != null) setDirty();
        DungeonCopy copy = copies.get(copyId);
        if (copy != null && !copy.spots().isEmpty()) {
            LongLinkedOpenHashSet waiting = trapReturns.computeIfAbsent(copyId, k -> new LongLinkedOpenHashSet());
            for (TrapSpot spot : copy.spots()) waiting.add(spot.pos().asLong());
            setDirty();
        }
        int spots = guardSpots(copyId).size();
        if (copy != null && !copy.arena() && spots > 0) {
            Map<Integer, Set<UUID>> bySpot = guardsAlive.getOrDefault(copyId, Map.of());
            BitSet waiting = guardsWaiting.computeIfAbsent(copyId, k -> new BitSet(spots));
            for (int i = 0; i < spots; i++) if (bySpot.getOrDefault(i, Set.of()).isEmpty()) waiting.set(i);
            if (waiting.isEmpty()) guardsWaiting.remove(copyId);
            setDirty();
        }
        CopySeal seal = seals.get(copyId);
        if (seal != null) {
            seals.put(copyId, seal.returned(newSeed(seal.seed())));
            setDirty();
        }
    }

    // ---- traps coming back with the boss (D116) ----------------------------------------------------------------

    /** The positions of the copy's trap spots still waiting for the boss's return to reach them, in the spots' order (a copy of the set). */
    public List<BlockPos> trapReturns(int copyId) {
        LongLinkedOpenHashSet waiting = trapReturns.get(copyId);
        if (waiting == null) return List.of();
        List<BlockPos> out = new ArrayList<>(waiting.size());
        for (long l : waiting) out.add(BlockPos.of(l));
        return out;
    }

    /** The spot at {@code pos} of the copy no longer waits: its trap came back, or it was left alone. */
    public void trapReturned(int copyId, BlockPos pos) {
        LongLinkedOpenHashSet waiting = trapReturns.get(copyId);
        if (waiting == null || !waiting.remove(pos.asLong())) return;
        if (waiting.isEmpty()) trapReturns.remove(copyId);
        setDirty();
    }

    /** Whether any copy of the level has trap spots waiting. */
    public boolean hasTrapReturns() {
        return !trapReturns.isEmpty();
    }

    /** The copies with trap spots waiting whose bounds reach into chunk {@code chunk}. Memory only. */
    public List<DungeonCopy> trapReturnsIn(ChunkPos chunk) {
        if (trapReturns.isEmpty()) return List.of();
        List<DungeonCopy> list = cells.get(cellKey(chunk.getMinBlockX(), chunk.getMinBlockZ()));
        if (list == null) return List.of();
        List<DungeonCopy> found = new ArrayList<>(1);
        for (DungeonCopy copy : list) {
            BoundingBox b = copy.box();
            if (trapReturns.containsKey(copy.id()) && b.maxX() >= chunk.getMinBlockX() && b.minX() <= chunk.getMaxBlockX() && b.maxZ() >= chunk.getMinBlockZ() && b.minZ() <= chunk.getMaxBlockZ()) {
                found.add(copy);
            }
        }
        return found;
    }

    // ---- the seal ------------------------------------------------------------------------------------------------

    /** The copy's seal, or null for a copy not known. */
    @Nullable
    public CopySeal seal(int copyId) {
        return seals.get(copyId);
    }

    /**
     * Whether the copy's seal holds: its boss lives and its puzzle is unsolved. An arena copy is never sealed (D217), and
     * neither is a copy not known (nothing to keep shut).
     */
    public boolean isSealed(int copyId) {
        DungeonCopy copy = copies.get(copyId);
        CopySeal seal = seals.get(copyId);
        return copy != null && !copy.arena() && seal != null && seal.sealed();
    }

    /** The copy's boss is slain: the seal opens until the boss returns, with no return time. Returns whether anything changed. */
    public boolean bossSlain(int copyId) {
        return bossSlain(copyId, CopySeal.NO_TIME, CopySeal.NO_TIME);
    }

    /**
     * The copy's boss is slain at game time {@code now}, due back at {@code returnAt} ({@link CopySeal#NO_TIME} for not
     * known): the seal opens until the boss returns. A boss already slain keeps its times. Returns whether anything changed.
     */
    public boolean bossSlain(int copyId, long now, long returnAt) {
        return changeSeal(copyId, seals.get(copyId) == null ? null : seals.get(copyId).slain(now, returnAt));
    }

    /** The copy's puzzle is solved: the seal opens while the boss lives, until it returns (D46). Returns whether anything changed. */
    public boolean puzzleSolved(int copyId) {
        return changeSeal(copyId, seals.get(copyId) == null ? null : seals.get(copyId).solved());
    }

    private boolean changeSeal(int copyId, @Nullable CopySeal next) {
        if (next == null || next.equals(seals.get(copyId))) return false;
        seals.put(copyId, next);
        setDirty();
        return true;
    }

    /** A seed that is not {@code old} (so a return always rolls a different answer source). */
    private static long newSeed(long old) {
        long seed;
        do seed = ThreadLocalRandom.current().nextLong(); while (seed == old || seed == 0L);
        return seed;
    }

    // ---- protected spots -------------------------------------------------------------------------------------------

    /** The copy whose protected spot {@code pos} is, or null. Memory only: no block or chunk is read. */
    @Nullable
    public DungeonCopy protectedCopy(BlockPos pos) {
        int id = guarded.get(pos.asLong());
        return id == 0 ? null : copies.get(id);
    }

    public boolean isProtected(BlockPos pos) {
        return guarded.get(pos.asLong()) != 0;
    }

    /**
     * Whether any protected spot lies in the box from {@code a} to {@code b} (corners in any order, both inside). A
     * small box is walked block by block, a large one by the spots themselves. Memory only.
     */
    public boolean anyProtectedIn(BlockPos a, BlockPos b) {
        if (guarded.isEmpty()) return false;
        int x0 = Math.min(a.getX(), b.getX()), x1 = Math.max(a.getX(), b.getX());
        int y0 = Math.min(a.getY(), b.getY()), y1 = Math.max(a.getY(), b.getY());
        int z0 = Math.min(a.getZ(), b.getZ()), z1 = Math.max(a.getZ(), b.getZ());
        long volume = (long) (x1 - x0 + 1) * (y1 - y0 + 1) * (z1 - z0 + 1);
        if (volume <= Math.max(64, guarded.size())) {
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int x = x0; x <= x1; x++) {
                for (int y = y0; y <= y1; y++) {
                    for (int z = z0; z <= z1; z++) {
                        if (guarded.containsKey(p.set(x, y, z).asLong())) return true;
                    }
                }
            }
            return false;
        }
        for (long key : guarded.keySet()) {
            int x = BlockPos.getX(key), y = BlockPos.getY(key), z = BlockPos.getZ(key);
            if (x >= x0 && x <= x1 && y >= y0 && y <= y1 && z >= z0 && z <= z1) return true;
        }
        return false;
    }

    /** How many protected spots the level holds. */
    public int protectedCount() {
        return guarded.size();
    }

    /** The copy whose Legendary chest stands at {@code pos}, or null. */
    @Nullable
    public DungeonCopy legendaryChestAt(BlockPos pos) {
        DungeonCopy copy = protectedCopy(pos);
        return copy != null && pos.equals(copy.parts().legendaryChest()) ? copy : null;
    }

    private void guard(DungeonCopy copy) {
        for (BlockPos p : copy.parts().protectedSpots()) guarded.putIfAbsent(p.asLong(), copy.id());
    }

    private void rebuildGuarded() {
        guarded.clear();
        for (DungeonCopy copy : copies.values()) guard(copy);
    }

    /**
     * Forgets the marks that no longer hold: those older than {@link #MARK_LASTS_TICKS}, and those of a player
     * {@code online} knows who is now in another level or outside the copy's bounds. A player who is not online keeps
     * their mark until it runs out. Reads no block and no chunk. Returns how many marks were forgotten.
     *
     * @param online the player with this UUID on this server, or null
     */
    public int sweepMarks(ServerLevel level, long now, Function<UUID, ? extends Player> online) {
        int forgotten = 0;
        for (Iterator<Map.Entry<Integer, Map<UUID, MemoryMark>>> copiesIt = marks.entrySet().iterator(); copiesIt.hasNext(); ) {
            Map.Entry<Integer, Map<UUID, MemoryMark>> e = copiesIt.next();
            DungeonCopy copy = copies.get(e.getKey());
            for (Iterator<Map.Entry<UUID, MemoryMark>> it = e.getValue().entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<UUID, MemoryMark> m = it.next();
                boolean keep = copy != null && !expired(m.getValue(), now);
                if (keep) {
                    Player player = online.apply(m.getKey());
                    if (player != null && (player.level() != level || !copy.contains(player.blockPosition()))) keep = false;
                }
                if (!keep) {
                    it.remove();
                    forgotten++;
                }
            }
            if (e.getValue().isEmpty()) copiesIt.remove();
        }
        if (forgotten > 0) setDirty();
        return forgotten;
    }

    // ---- Sealing Room states ---------------------------------------------------------------------------------------

    public static long roomKey(int copyId, int room) {
        return ((long) copyId << 32) | (room & 0xFFFFFFFFL);
    }

    public static int copyOfKey(long key) {
        return (int) (key >> 32);
    }

    public static int roomOfKey(long key) {
        return (int) key;
    }

    /** The room's state, or null while it waits for its plate. */
    @Nullable
    public RoomState roomState(int copyId, int room) {
        return roomStates.get(roomKey(copyId, room));
    }

    /** Sets the room's state (null: it waits for its plate again). Ignored for a copy or room not known. */
    public void setRoomState(int copyId, int room, @Nullable RoomState state) {
        DungeonCopy copy = copies.get(copyId);
        if (copy == null || room < 0 || room >= copy.rooms().size()) return;
        long key = roomKey(copyId, room);
        if (state == null ? roomStates.remove(key) != null : !state.equals(roomStates.put(key, state))) setDirty();
    }

    /** Goes up whenever the level's Sealing Rooms change (a copy with rooms added or removed). */
    public int roomsVersion() {
        return roomsVersion;
    }

    public boolean hasRoomStates() {
        return !roomStates.isEmpty();
    }

    /** The rooms that are not waiting, as {@link #roomKey} to state: a copy, for walking over while states change. */
    public Map<Long, RoomState> roomStates() {
        return new LinkedHashMap<>(roomStates);
    }

    private void add(DungeonCopy copy) {
        copies.put(copy.id(), copy);
        if (!copy.parts().isEmpty()) guard(copy);
        forEachCell(copy.box(), key -> cells.computeIfAbsent(key, k -> new ArrayList<>(1)).add(copy));
    }

    private static void forEachCell(BoundingBox box, java.util.function.LongConsumer action) {
        for (int cx = box.minX() >> CELL_SHIFT; cx <= box.maxX() >> CELL_SHIFT; cx++) {
            for (int cz = box.minZ() >> CELL_SHIFT; cz <= box.maxZ() >> CELL_SHIFT; cz++) {
                action.accept(ChunkPos.asLong(cx, cz));
            }
        }
    }

    private static long cellKey(int x, int z) {
        return ChunkPos.asLong(x >> CELL_SHIFT, z >> CELL_SHIFT);
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt("next_id", nextId);
        ListTag list = new ListTag();
        for (DungeonCopy copy : copies.values()) list.add(copy.save());
        tag.put("copies", list);
        ListTag markList = new ListTag();
        for (Map.Entry<Integer, Map<UUID, MemoryMark>> e : marks.entrySet()) {
            for (Map.Entry<UUID, MemoryMark> m : e.getValue().entrySet()) {
                CompoundTag t = new CompoundTag();
                t.putInt("copy", e.getKey());
                t.putUUID("player", m.getKey());
                t.putLong("stone", m.getValue().stone().asLong());
                t.putLong("arrival", m.getValue().arrival().asLong());
                t.putLong("time", m.getValue().time());
                markList.add(t);
            }
        }
        if (!markList.isEmpty()) tag.put("marks", markList);
        ListTag roomList = new ListTag();
        for (Map.Entry<Long, RoomState> e : roomStates.entrySet()) {
            CompoundTag t = new CompoundTag();
            t.putInt("copy", copyOfKey(e.getKey()));
            t.putInt("room", roomOfKey(e.getKey()));
            t.putLong("pressed", e.getValue().pressed());
            t.putLong("opened", e.getValue().opened());
            roomList.add(t);
        }
        if (!roomList.isEmpty()) tag.put("sealing_rooms", roomList);
        ListTag sealList = new ListTag();
        for (Map.Entry<Integer, CopySeal> e : seals.entrySet()) sealList.add(e.getValue().save(e.getKey()));
        if (!sealList.isEmpty()) tag.put("seals", sealList);
        ListTag keyList = new ListTag();
        for (Map.Entry<String, Integer> e : keys.entrySet()) {
            CompoundTag t = new CompoundTag();
            t.putString("key", e.getKey());
            t.putInt("copy", e.getValue());
            List<BlockPos> g = guards.get(e.getValue());
            if (g != null) {
                t.putLongArray("guards", g.stream().mapToLong(BlockPos::asLong).toArray());
                // saved for every copy with guard spots, empty too: a copy saved without it is from before guards spawned
                t.putIntArray("guards_waiting", waitingGuardSpots(e.getValue()).stream().mapToInt(Integer::intValue).toArray());
                ListTag alive = new ListTag();
                for (Map.Entry<Integer, Set<UUID>> a : guardsAlive.getOrDefault(e.getValue(), Map.of()).entrySet()) {
                    CompoundTag at = new CompoundTag();
                    at.putInt("spot", a.getKey());
                    ListTag ids = new ListTag();
                    for (UUID u : a.getValue()) ids.add(net.minecraft.nbt.NbtUtils.createUUID(u));
                    at.put("guards", ids);
                    alive.add(at);
                }
                if (!alive.isEmpty()) t.put("guards_alive", alive);
            }
            List<PitLid> p = pits.get(e.getValue());
            if (p != null) {
                ListTag pitList = new ListTag();
                for (PitLid pit : p) pitList.add(pit.save());
                t.put("pits", pitList);
            }
            keyList.add(t);
        }
        if (!keyList.isEmpty()) tag.put("keys", keyList);
        ListTag returnList = new ListTag();
        for (Map.Entry<Integer, LongLinkedOpenHashSet> e : trapReturns.entrySet()) {
            CompoundTag t = new CompoundTag();
            t.putInt("copy", e.getKey());
            t.putLongArray("spots", e.getValue().toLongArray());
            returnList.add(t);
        }
        if (!returnList.isEmpty()) tag.put("trap_returns", returnList);
        return tag;
    }

    public static CopyIndex load(CompoundTag tag) {
        CopyIndex index = new CopyIndex();
        ListTag list = tag.getList("copies", Tag.TAG_COMPOUND);
        int highest = 0;
        for (int i = 0; i < list.size(); i++) {
            DungeonCopy copy = DungeonCopy.load(list.getCompound(i));
            if (copy == null || index.copies.containsKey(copy.id())) {
                BspDungeonsBossesLoot.LOGGER.warn("BSP-Dungeons-Bosses-Loot: a saved dungeon copy could not be read and is left out: {}", list.getCompound(i));
                continue;
            }
            index.add(copy);
            highest = Math.max(highest, copy.id());
        }
        index.nextId = Math.max(tag.getInt("next_id"), highest + 1);
        // saved before copies kept marks: none
        ListTag markList = tag.getList("marks", Tag.TAG_COMPOUND);
        for (int i = 0; i < markList.size(); i++) {
            CompoundTag t = markList.getCompound(i);
            int copy = t.getInt("copy");
            if (!index.copies.containsKey(copy) || !t.hasUUID("player") || !t.contains("stone", Tag.TAG_LONG) || !t.contains("arrival", Tag.TAG_LONG)) continue;
            index.marks.computeIfAbsent(copy, k -> new HashMap<>()).put(t.getUUID("player"),
                    new MemoryMark(BlockPos.of(t.getLong("stone")), BlockPos.of(t.getLong("arrival")), t.getLong("time")));
        }
        // saved before copies had Sealing Rooms: every room waits
        ListTag roomList = tag.getList("sealing_rooms", Tag.TAG_COMPOUND);
        for (int i = 0; i < roomList.size(); i++) {
            CompoundTag t = roomList.getCompound(i);
            DungeonCopy copy = index.copies.get(t.getInt("copy"));
            int room = t.getInt("room");
            if (copy == null || room < 0 || room >= copy.rooms().size() || !t.contains("pressed", Tag.TAG_LONG) || !t.contains("opened", Tag.TAG_LONG)) continue;
            index.roomStates.put(roomKey(copy.id(), room), new RoomState(t.getLong("pressed"), t.getLong("opened")));
        }
        ListTag sealList = tag.getList("seals", Tag.TAG_COMPOUND);
        for (int i = 0; i < sealList.size(); i++) {
            CompoundTag t = sealList.getCompound(i);
            int copy = t.getInt("copy");
            if (!index.copies.containsKey(copy) || !t.contains("seed", Tag.TAG_LONG)) continue;
            index.seals.put(copy, CopySeal.load(t));
        }
        // saved before structures made copies: none keyed
        ListTag keyList = tag.getList("keys", Tag.TAG_COMPOUND);
        for (int i = 0; i < keyList.size(); i++) {
            CompoundTag t = keyList.getCompound(i);
            DungeonCopy copy = index.copies.get(t.getInt("copy"));
            String key = t.getString("key");
            if (copy == null || key.isEmpty() || index.keys.containsValue(copy.id())) continue;
            index.keys.put(key, copy.id());
            // saved before pits opened by their plates (D479): none. A pit outside the bounds, or on a plate already known, is left out.
            List<PitLid> p = new ArrayList<>();
            ListTag pitList = t.getList("pits", Tag.TAG_COMPOUND);
            for (int k = 0; k < pitList.size(); k++) {
                PitLid pit = PitLid.load(pitList.getCompound(k));
                if (pit != null && pit.within(copy.box()) && index.pitAt(pit.plate()) == null && p.stream().noneMatch(o -> o.plate().equals(pit.plate()))) p.add(pit);
            }
            if (!p.isEmpty()) index.addPits(copy.id(), List.copyOf(p));
            List<BlockPos> g = new ArrayList<>();
            for (long l : t.getLongArray("guards")) if (copy.box().isInside(BlockPos.of(l))) g.add(BlockPos.of(l));
            if (g.isEmpty()) continue;
            index.guards.put(copy.id(), List.copyOf(g));
            if (copy.arena()) continue;
            // saved before guards spawned: every spot waits
            BitSet waiting = t.contains("guards_waiting", Tag.TAG_INT_ARRAY) ? new BitSet(g.size()) : allSpots(g.size());
            for (int w : t.getIntArray("guards_waiting")) if (w >= 0 && w < g.size()) waiting.set(w);
            if (!waiting.isEmpty()) index.guardsWaiting.put(copy.id(), waiting);
            ListTag alive = t.getList("guards_alive", Tag.TAG_COMPOUND);
            for (int a = 0; a < alive.size(); a++) {
                CompoundTag at = alive.getCompound(a);
                int spot = at.getInt("spot");
                if (spot < 0 || spot >= g.size()) continue;
                Set<UUID> ids = new java.util.LinkedHashSet<>();
                for (Tag id : at.getList("guards", Tag.TAG_INT_ARRAY)) ids.add(net.minecraft.nbt.NbtUtils.loadUUID(id));
                if (!ids.isEmpty()) index.guardsAlive.computeIfAbsent(copy.id(), k -> new HashMap<>()).put(spot, ids);
            }
        }
        // saved before traps came back with the boss: none waiting. Only the copy's own spots wait.
        ListTag returnList = tag.getList("trap_returns", Tag.TAG_COMPOUND);
        for (int i = 0; i < returnList.size(); i++) {
            CompoundTag t = returnList.getCompound(i);
            DungeonCopy copy = index.copies.get(t.getInt("copy"));
            if (copy == null) continue;
            LongLinkedOpenHashSet waiting = new LongLinkedOpenHashSet();
            for (long l : t.getLongArray("spots")) {
                BlockPos p = BlockPos.of(l);
                for (TrapSpot spot : copy.spots()) if (spot.pos().equals(p)) waiting.add(l);
            }
            if (!waiting.isEmpty()) index.trapReturns.put(copy.id(), waiting);
        }
        // saved before copies had seals, or a seal that could not be read: sealed, with a new seed
        boolean added = false;
        for (DungeonCopy copy : index.copies.values()) {
            if (index.seals.putIfAbsent(copy.id(), CopySeal.fresh(newSeed(0L))) == null) added = true;
        }
        if (added) index.setDirty();
        return index;
    }
}
