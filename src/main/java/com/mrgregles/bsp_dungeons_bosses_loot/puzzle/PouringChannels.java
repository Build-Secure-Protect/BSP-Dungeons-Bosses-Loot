package com.mrgregles.bsp_dungeons_bosses_loot.puzzle;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Notch;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Ways;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The pouring channels (kilPA on the Kiln of Binding pages; Puzzle Set brief, piece 2; D269, D275 to D277), the Puzzle
 * Lever's rule: molten gold from the crucible runs down a tree of channels; at each fork a sluice (a three-way Puzzle
 * Lever) sends it left, right or both ways, and the channels end in moulds (floor Marked Tiles). The gate wants exactly the
 * moulds cut in it filled, and no others; the gold filling them solves the puzzle ({@link PuzzleAct#solve()}).
 *
 * <p><b>The pieces</b> are what stands at the copy's puzzle spots, in the spots' order (the structure's layout): the
 * three-way levers are the sluices, the first the top fork, and sluice i sends the gold left to channel 2i + 1 and right
 * to channel 2i + 2; a channel past the last sluice ends in a mould, the first such channel in the first mould (so seven
 * sluices in three rows feed eight moulds; any count works, n sluices feeding n + 1 moulds). The floor Marked Tiles are the
 * moulds in that order, and the wall Marked Tiles the gate, one per mould in the same order: a wanted mould's gate tile is
 * pale. Other blocks at the spots are not read. The rule reads the room only when every one of its spots is loaded
 * (never loaded for this).
 *
 * <p><b>The answer</b> is rolled from the seal's seed: a notch for each sluice, kept only if its gold fills from two to
 * half the moulds (at least two), so the gate always has a way; the gate wants the moulds that answer fills. Only the
 * wanted set is ever used: any setting that fills exactly those moulds solves it (the forks the gold never reaches do not
 * matter).
 *
 * <p><b>A hand</b> on a sluice throws it one notch (left, both, right and back the way it came, D277); while any sluice
 * is moving the moulds are dark, and when every one is at rest the gold runs ({@link #show}): the filled moulds light
 * teal, and the gold filling exactly the wanted moulds solves the puzzle, the moulds, the gate and the levers gold. Once
 * solved every hand hears that the moulds are full, until the boss returns.
 *
 * <p><b>The return</b> ({@link #reset}) throws every loaded sluice to a new rolled start, tried again (at most
 * {@link #TRIES} times) while the start's gold would already fill the gate's moulds (checked only with the whole room
 * loaded); the rest catch up when loaded ({@link #catchUp}). The try is kept per copy in this rule's saved data, with
 * whether a hand has thrown a sluice since; a start that fills the gate before any hand never solves (the sluices are
 * thrown to the next try instead), as the light of the shard's lens (D290).
 */
public final class PouringChannels implements PuzzleRule {

    @Override
    public void forget(ServerLevel level, int copyId) {
        Starts.get(level).forget(copyId);
    }

    @Override
    public boolean keeps(ServerLevel level, int copyId) {
        return Starts.get(level).has(copyId);
    }
    /** The puzzle's id in a copy's parts. */
    public static final String ID = "pouring_channels";
    public static final PouringChannels RULE = new PouringChannels();
    /** How many rolls the return tries for a start that does not already fill the gate's moulds. */
    public static final int TRIES = 16;
    /** The gate wants at least this many moulds (kilPA: two to four of eight). */
    public static final int MIN_WANTED = 2;
    /** How many tries the answer's roll takes at most (kilPA's 500). */
    private static final int ANSWER_TRIES = 500;

    private PouringChannels() {
    }

    public static void register() {
        PuzzleRules.register(ID, RULE);
    }

    // ---- a hand ------------------------------------------------------------------------------------------------------

    @Override
    public void acted(PuzzleAct act) {
        ServerLevel level = act.level();
        BlockState state = level.getBlockState(act.spot());
        if (!(state.getBlock() instanceof PuzzleLeverBlock)) return;
        if (act.solved()) {
            act.player().displayClientMessage(Component.translatable("message.bsp_dungeons_bosses_loot.lever.held"), true);
            return;
        }
        if (state.getValue(PuzzleLeverBlock.WAYS) != Ways.THREE) return;
        if (PuzzleLeverBlock.throwOnce(level, act.spot()) == null) return;
        Starts.get(level).thrown(act.copy().id(), act.seed());
        show(level, act.copy());
    }

    @Override
    public void look(ServerLevel level, DungeonCopy copy, BlockPos spot) {
        show(level, copy);
    }

    // ---- the return and the catch-up ---------------------------------------------------------------------------------

    @Override
    public void reset(ServerLevel level, DungeonCopy copy, long seed) {
        if (copy.arena()) return; // the pieces stand still in an arena copy (D286)
        roll(level, copy, seed, 0);
    }

    /**
     * Throws the loaded sluices to the first start from try {@code firstTry} on whose gold does not fill the gate's moulds
     * (checked with the whole room loaded; otherwise {@code firstTry} is taken), keeps the try for the catch-up, lights the
     * levers teal and the moulds dark, and shows the room (never rolling again).
     */
    private void roll(ServerLevel level, DungeonCopy copy, long seed, int firstTry) {
        Room room = Room.read(level, copy);
        int chosen = firstTry;
        if (room != null && !room.sluices.isEmpty()) {
            long target = target(seed, room.sluices.size());
            for (int tryNo = firstTry; tryNo < firstTry + TRIES; tryNo++) {
                Notch[] start = new Notch[room.sluices.size()];
                for (int i = 0; i < start.length; i++) start[i] = startNotch(seed, tryNo, room.sluices.get(i));
                chosen = tryNo;
                if (flow(start) != target) break;
            }
        }
        Starts.get(level).put(copy.id(), seed, chosen, false);
        for (BlockPos p : copy.parts().puzzleSpots()) {
            if (!level.isLoaded(p)) continue;
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof PuzzleLeverBlock) {
                if (s.getValue(PuzzleLeverBlock.WAYS) == Ways.THREE) PuzzleLeverBlock.setNotch(level, p, startNotch(seed, chosen, p), seed);
                PuzzleLeverBlock.setLight(level, p, PuzzleLeverBlock.Light.LIT);
            } else if (MarkedTileBlock.isFloor(s)) {
                MarkedTileBlock.setLight(level, p, MarkedTileBlock.Light.DIM);
            }
        }
        show(level, copy, false);
    }

    @Override
    public void catchUp(ServerLevel level, DungeonCopy copy, BlockPos spot, long seed) {
        BlockState s = level.getBlockState(spot);
        if (s.getBlock() instanceof PuzzleLeverBlock && s.getValue(PuzzleLeverBlock.WAYS) == Ways.THREE) {
            PuzzleLeverBlock.setNotch(level, spot, startNotch(seed, Starts.get(level).tryFor(copy.id(), seed), spot), seed);
        }
        show(level, copy);
    }

    // ---- the gold's way ----------------------------------------------------------------------------------------------

    /**
     * The moulds the gold fills with the sluices at {@code notches} (sluice i in the tree's order), as a mask: bit k for
     * mould k. A sluice at left sends it on to channel 2i + 1, at right to 2i + 2, at both to both; a channel past the last
     * sluice ends in mould (channel - sluices).
     */
    public static long flow(Notch[] notches) {
        return flow(notches, 0);
    }

    private static long flow(Notch[] g, int i) {
        int n = g.length;
        if (i >= n) return i - n < 64 ? 1L << (i - n) : 0;
        long m = 0;
        if (g[i] != Notch.RIGHT) m |= flow(g, 2 * i + 1);
        if (g[i] != Notch.LEFT) m |= flow(g, 2 * i + 2);
        return m;
    }

    /**
     * The answer for {@code sluices} sluices in the roll {@code seed}: a notch for each, the first roll whose gold fills
     * from {@link #MIN_WANTED} to half the moulds (at least {@link #MIN_WANTED}).
     */
    public static Notch[] answer(long seed, int sluices) {
        int most = Math.max(MIN_WANTED, (sluices + 1) / 2);
        Notch[] g = new Notch[sluices];
        for (int attempt = 0; attempt < ANSWER_TRIES; attempt++) {
            for (int i = 0; i < sluices; i++) g[i] = Notch.values()[(int) (mix(seed, 0x5DEECE66DL * (attempt + 1), i) % 3)];
            int k = Long.bitCount(flow(g));
            if (k >= MIN_WANTED && k <= most) return g;
        }
        return g;
    }

    /** The moulds the gate wants in the roll {@code seed}, for {@code sluices} sluices: those the answer fills. */
    public static long target(long seed, int sluices) {
        return sluices <= 0 ? 0 : flow(answer(seed, sluices));
    }

    /** The start notch of the sluice at {@code pos} for the roll {@code seed}, try {@code tryNo}. */
    public static Notch startNotch(long seed, int tryNo, BlockPos pos) {
        return Notch.values()[(int) (mix(seed, 0xC2B2AE3D27D4EB4FL * (tryNo + 1), pos.asLong()) % 3)];
    }

    /** A well-mixed non-negative value from three numbers. */
    private static long mix(long a, long b, long c) {
        long h = a ^ (b * 0x9E3779B97F4A7C15L) ^ (c * 0xBF58476D1CE4E5B9L);
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return h & Long.MAX_VALUE;
    }

    // ---- what the copy shows -----------------------------------------------------------------------------------------

    void show(ServerLevel level, DungeonCopy copy) {
        show(level, copy, true);
    }

    /**
     * With the whole room loaded: when every sluice is at rest, runs the gold and lights the moulds it fills; lights the
     * gate's wanted moulds pale and the levers teal; and solves the puzzle the first time the gold fills exactly the
     * gate's moulds after a hand has thrown a sluice since the roll (everything then gold). Gold that fills them before
     * any hand is the start doing it: then, if {@code mayRoll}, the sluices are thrown to the next try instead, and the
     * puzzle stays unsolved.
     */
    private void show(ServerLevel level, DungeonCopy copy, boolean mayRoll) {
        if (copy.arena()) return;
        Room room = Room.read(level, copy);
        CopySeal seal = CopyIndex.get(level).seal(copy.id());
        if (room == null || seal == null) return;
        boolean solved = seal.puzzleSolved();
        int n = room.sluices.size();
        long target = target(seal.seed(), n);
        boolean moving = false;
        Notch[] at = new Notch[n];
        for (int i = 0; i < n; i++) {
            BlockPos p = room.sluices.get(i);
            moving |= PuzzleLeverBlock.isMoving(level, p);
            at[i] = level.getBlockState(p).getValue(PuzzleLeverBlock.NOTCH);
        }
        long filled = moving || n == 0 ? 0 : flow(at);
        if (!moving && n > 0 && filled == target && !solved) {
            Starts starts = Starts.get(level);
            if (mayRoll && !starts.wasThrown(copy.id(), seal.seed())) {
                roll(level, copy, seal.seed(), starts.tryFor(copy.id(), seal.seed()) + 1);
                return;
            }
            CopySeals.puzzleSolved(level, copy.id()); // as PuzzleAct.solve(), with or without a hand
            solved = true;
            BlockPos at0 = chimeAt(room, target);
            level.playSound(null, at0, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.2F, 1.2F);
            level.playSound(null, at0, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.0F, 1.2F);
        }
        PuzzleLeverBlock.Light levers = solved ? PuzzleLeverBlock.Light.SOLVED : PuzzleLeverBlock.Light.LIT;
        for (BlockPos p : room.levers) PuzzleLeverBlock.setLight(level, p, levers);
        for (int k = 0; k < room.moulds.size(); k++) {
            boolean full = k < 64 && (filled >> k & 1) != 0;
            MarkedTileBlock.setLight(level, room.moulds.get(k), !full ? MarkedTileBlock.Light.DIM : solved ? MarkedTileBlock.Light.SOLVED : MarkedTileBlock.Light.LIT);
        }
        for (int k = 0; k < room.gate.size(); k++) {
            boolean wanted = k < 64 && (target >> k & 1) != 0;
            MarkedTileBlock.setLight(level, room.gate.get(k), !wanted ? MarkedTileBlock.Light.DIM : solved ? MarkedTileBlock.Light.SOLVED : MarkedTileBlock.Light.HALF);
        }
    }

    /** Where the solve's chime sounds: the gate's first wanted tile, else the first wanted mould, else the top sluice. */
    private static BlockPos chimeAt(Room room, long target) {
        int k = Long.numberOfTrailingZeros(target);
        if (k < room.gate.size()) return room.gate.get(k);
        if (k < room.moulds.size()) return room.moulds.get(k);
        return room.sluices.get(0);
    }

    /**
     * The room as the rule reads it, in the spots' order: the sluices (three-way levers), every lever (the lights), the
     * moulds (floor Marked Tiles) and the gate (wall Marked Tiles).
     */
    record Room(List<BlockPos> sluices, List<BlockPos> levers, List<BlockPos> moulds, List<BlockPos> gate) {
        /** The copy's room, or null while any of its spots is not loaded. Nothing is loaded for this. */
        @Nullable
        static Room read(ServerLevel level, DungeonCopy copy) {
            List<BlockPos> sluices = new ArrayList<>(), levers = new ArrayList<>(), moulds = new ArrayList<>(), gate = new ArrayList<>();
            for (BlockPos p : copy.parts().puzzleSpots()) {
                if (!level.isLoaded(p)) return null;
                BlockState s = level.getBlockState(p);
                if (s.getBlock() instanceof PuzzleLeverBlock) {
                    levers.add(p);
                    if (s.getValue(PuzzleLeverBlock.WAYS) == Ways.THREE) sluices.add(p);
                } else if (s.getBlock() instanceof MarkedTileBlock) {
                    Direction f = s.getValue(MarkedTileBlock.FACING);
                    if (f == Direction.UP) moulds.add(p);
                    else if (f.getAxis().isHorizontal()) gate.add(p);
                }
            }
            return new Room(sluices, levers, moulds, gate);
        }
    }

    // ---- which try each copy's start took ----------------------------------------------------------------------------

    /**
     * Per copy, the roll (a check value of the seal's seed), the try its start took ({@link #roll}), so a sluice loaded
     * later catches up to the same start, and whether a hand has thrown a sluice since. Saved with the level; an entry for
     * a copy that is gone, or for an old roll, is never read.
     */
    static final class Starts extends SavedData {
        static final String NAME = BspDungeonsBossesLoot.MODID + "_pouring_channels";
        private final Map<Integer, long[]> byCopy = new HashMap<>();

        static Starts get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(Starts::load, Starts::new, NAME);
        }

        /** Drops the copy's entry (D349): its copy was removed. */
        void forget(int copyId) {
            if (byCopy.remove(copyId) != null) setDirty();
        }

        boolean has(int copyId) {
            return byCopy.containsKey(copyId);
        }

        void put(int copyId, long seed, int tryNo, boolean thrown) {
            long[] v = {TurningPlinthBlockEntity.rollOf(seed), tryNo, thrown ? 1 : 0};
            long[] old = byCopy.put(copyId, v);
            if (old == null || !Arrays.equals(old, v)) setDirty();
        }

        /** A hand threw a sluice of copy {@code copyId} during roll {@code seed}. */
        void thrown(int copyId, long seed) {
            put(copyId, seed, tryFor(copyId, seed), true);
        }

        /** Whether a hand has thrown a sluice of copy {@code copyId} since roll {@code seed} was rolled. */
        boolean wasThrown(int copyId, long seed) {
            long[] v = byCopy.get(copyId);
            return v != null && v[0] == TurningPlinthBlockEntity.rollOf(seed) && v[2] != 0;
        }

        /** The try the start of roll {@code seed} took in copy {@code copyId}; 0 when the rule never rolled it (a new copy). */
        int tryFor(int copyId, long seed) {
            long[] v = byCopy.get(copyId);
            return v != null && v[0] == TurningPlinthBlockEntity.rollOf(seed) ? (int) v[1] : 0;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            ListTag list = new ListTag();
            for (Map.Entry<Integer, long[]> e : byCopy.entrySet()) {
                CompoundTag t = new CompoundTag();
                t.putInt("copy", e.getKey());
                t.putInt("roll", (int) e.getValue()[0]);
                t.putInt("try", (int) e.getValue()[1]);
                t.putBoolean("thrown", e.getValue()[2] != 0);
                list.add(t);
            }
            tag.put("starts", list);
            return tag;
        }

        static Starts load(CompoundTag tag) {
            Starts s = new Starts();
            ListTag list = tag.getList("starts", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag t = list.getCompound(i);
                s.byCopy.put(t.getInt("copy"), new long[]{t.getInt("roll"), t.getInt("try"), t.getBoolean("thrown") ? 1 : 0});
            }
            return s;
        }
    }
}
