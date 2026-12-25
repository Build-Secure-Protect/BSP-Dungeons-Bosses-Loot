package com.mrgregles.bsp_dungeons_bosses_loot.puzzle;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.LibationBasinBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.LibationBasinBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Ways;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * The libation basins (relPI on the Tomb of the Shardwrights pages; Puzzle Set brief, piece 4; D271, D281, D282), the
 * Libation Basin's rule: three stone basins of rolled sizes, the largest full of the keepers' water. A hand chooses a
 * basin and pours it into another (until the first is empty or the second full); the basin named on the wall holding
 * exactly the measure solves the puzzle ({@link CopySeals#puzzleSolved}). A spill lever (a Puzzle Lever that springs back,
 * D281) sets the basins back to the start, since a pour cannot be undone.
 *
 * <p><b>The room</b> is what stands at the copy's puzzle spots, read only when every spot is loaded (never loaded for
 * this), in the spots' order: the Libation Basins are basins I, II and III (the puzzle has exactly three; with any other
 * count the rule shows nothing); the pull levers are spill levers (other levers are lit and never thrown); the wall Marked
 * Tiles are the wall: the first three name the basin, one over each basin in the basins' order (the named basin's tile
 * pale), and the rest are the measure's tally (its first that-many tiles pale), as the counterweights' gate (D310).
 *
 * <p><b>The roll</b>, from the seal's seed: the sizes are one of relPI's eight sets (the first, the largest, full at the
 * start), and the named basin and measure one that the pours reach in from {@link #MIN_POURS} to {@link #MAX_POURS} pours
 * and never in fewer (relPI: "only measures that take four or more pours are rolled"), so the puzzle always has a way.
 *
 * <p><b>A hand</b> on a basin chooses it (an empty one cannot be chosen: "That basin is empty."); a hand on the chosen
 * basin sets it down; a hand on another basin while one is chosen pours the chosen one into it (a full one refuses: "That
 * basin is full."); a hand on a basin someone else has chosen: "Someone else has chosen that basin." When the pour has
 * ended with the named basin holding the measure, after a hand has poured since the roll, the puzzle is solved: the
 * basins, the levers and the wall gold, and every later hand hears that the basin holds the measure, until the boss
 * returns. A hand on a spill lever pulls it and sets the basins back to the start. Hands while a basin pours are ignored.
 *
 * <p><b>The return</b> ({@link #reset}) sets the new roll's start (the sizes, the first full, the others empty, every
 * choice ended) once the whole room is loaded; a room not all loaded at the return is set as soon as it is, by the first
 * basin or lever whose roll is behind ({@link #catchUp}). A start already holding the measure never solves before a hand
 * (as D290): the basins are set back to the start instead. Each basin keeps its roll; the copy's last roll and whether a
 * hand has poured since are kept in this rule's saved data.
 */
public final class LibationBasins implements PuzzleRule {

    @Override
    public void forget(ServerLevel level, int copyId) {
        Starts.get(level).forget(copyId);
    }

    @Override
    public boolean keeps(ServerLevel level, int copyId) {
        return Starts.get(level).has(copyId);
    }
    /** The puzzle's id in a copy's parts. */
    public static final String ID = "libation_basins";
    public static final LibationBasins RULE = new LibationBasins();
    /** The basins' sizes (relPI's eight sets), the first the largest, full at the start. */
    public static final int[][] SIZES = {{8, 5, 3}, {10, 7, 3}, {12, 7, 5}, {9, 7, 4}, {11, 6, 5}, {10, 6, 4}, {12, 8, 5}, {9, 5, 4}};
    /** The measure takes at least this many pours, and at most this many (relPI). */
    public static final int MIN_POURS = 4, MAX_POURS = 9;
    /** How many rolls the sizes and measure take at most before the page's own (8, 5, 3; basin II holds 4). */
    private static final int ROLL_TRIES = 80;
    /** How many basins the puzzle has. */
    public static final int BASINS = 3;

    private LibationBasins() {
    }

    public static void register() {
        PuzzleRules.register(ID, RULE);
    }

    /** One roll: the basins' sizes, which basin is named (0 to 2) and the measure it must hold. */
    public record Roll(int[] sizes, int basin, int measure) {
        /** The start: the first basin full, the others empty. */
        public int[] start() {
            return new int[]{sizes[0], 0, 0};
        }
    }

    // ---- a hand ------------------------------------------------------------------------------------------------------

    @Override
    public void acted(PuzzleAct act) {
        ServerLevel level = act.level();
        Room room = Room.read(level, act.copy());
        if (room == null || startIfBehind(level, act.copy(), room, act.seed())) return;
        if (room.basins.size() != BASINS) return;
        Player player = act.player();
        BlockPos spot = act.spot();
        BlockState state = level.getBlockState(spot);
        boolean lever = state.getBlock() instanceof PuzzleLeverBlock, basin = state.getBlock() instanceof LibationBasinBlock;
        if (!lever && !basin) return;
        if (act.solved()) {
            say(player, Component.translatable("message.bsp_dungeons_bosses_loot.basin.held"));
            return;
        }
        if (lever) {
            if (state.getValue(PuzzleLeverBlock.WAYS) != Ways.PULL || room.pouring(level)) return;
            if (PuzzleLeverBlock.throwOnce(level, spot) == null) return;
            spill(level, act.copy(), room, act.seed());
            return;
        }
        Player chooser = LibationBasinBlock.chooser(level, spot);
        if (chooser == player) {
            LibationBasinBlock.setDown(level, spot);
            return;
        }
        if (chooser != null) {
            say(player, Component.translatable("message.bsp_dungeons_bosses_loot.basin.other"));
            return;
        }
        BlockPos held = LibationBasinBlock.chosen(level, player);
        if (held != null && room.basins.contains(held)) {
            if (LibationBasinBlock.pour(level, held, spot) > 0) {
                Starts.get(level).poured(act.copy().id(), act.seed());
                show(level, act.copy());
            } else if (LibationBasinBlock.level(level, held) == 0) {
                LibationBasinBlock.setDown(level, held);
                say(player, Component.translatable("message.bsp_dungeons_bosses_loot.basin.empty"));
            } else {
                say(player, Component.translatable("message.bsp_dungeons_bosses_loot.basin.full"));
            }
            return;
        }
        if (held != null) LibationBasinBlock.setDown(level, held); // a basin of another room: one choice per player
        if (LibationBasinBlock.level(level, spot) == 0) {
            say(player, Component.translatable("message.bsp_dungeons_bosses_loot.basin.empty"));
            return;
        }
        LibationBasinBlock.choose(level, spot, player);
    }

    private static void say(Player player, Component line) {
        player.displayClientMessage(line, true);
    }

    @Override
    public void look(ServerLevel level, DungeonCopy copy, BlockPos spot) {
        show(level, copy);
    }

    // ---- the return, the spill lever and the catch-up ----------------------------------------------------------------

    @Override
    public void reset(ServerLevel level, DungeonCopy copy, long seed) {
        if (copy.arena()) return; // the pieces stand still in an arena copy (D286)
        Room room = Room.read(level, copy);
        if (room != null) setStart(level, copy, room, seed);
    }

    @Override
    public void catchUp(ServerLevel level, DungeonCopy copy, BlockPos spot, long seed) {
        Room room = Room.read(level, copy);
        if (room != null && !startIfBehind(level, copy, room, seed)) show(level, copy);
    }

    /** With the whole room read: if any basin was not set for the roll {@code seed}, sets the room's start for it. */
    private boolean startIfBehind(ServerLevel level, DungeonCopy copy, Room room, long seed) {
        int r = TurningPlinthBlockEntity.rollOf(seed);
        for (BlockPos p : room.basins) {
            if (((LibationBasinBlockEntity) level.getBlockEntity(p)).roll() != r) {
                setStart(level, copy, room, seed);
                return true;
            }
        }
        return false;
    }

    /**
     * Sets the room to the start of the roll {@code seed}: the three basins to the roll's sizes, the first full and the
     * others empty, every choice ended, each keeping the roll; the copy's roll kept with no pour since; then shows it.
     * With other than three basins, only the rolls are kept.
     */
    private void setStart(ServerLevel level, DungeonCopy copy, Room room, long seed) {
        if (room.basins.size() == BASINS) {
            Roll roll = roll(seed);
            int[] start = roll.start();
            for (int i = 0; i < BASINS; i++) LibationBasinBlock.setStart(level, room.basins.get(i), roll.sizes()[i], start[i], seed);
        } else {
            for (BlockPos p : room.basins) ((LibationBasinBlockEntity) level.getBlockEntity(p)).setRoll(seed);
        }
        Starts.get(level).put(copy.id(), seed, false);
        show(level, copy);
    }

    /** The spill lever was pulled: the basins go back to the start (the sizes stay), every choice ended, with a splash. */
    private void spill(ServerLevel level, DungeonCopy copy, Room room, long seed) {
        level.playSound(null, room.basins.get(0), SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.8F, 0.8F);
        level.playSound(null, room.basins.get(0), SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 0.5F, 1.0F);
        setStart(level, copy, room, seed);
    }

    // ---- the roll ------------------------------------------------------------------------------------------------------

    /**
     * The roll for the seal's {@code seed}: one of the eight sets of sizes and a named basin and measure that the pours
     * reach in from {@link #MIN_POURS} to {@link #MAX_POURS} pours and never in fewer, chosen by the seed (up to 80 tries;
     * then the page's own: 8, 5 and 3, basin II holds 4).
     */
    public static Roll roll(long seed) {
        for (int attempt = 0; attempt < ROLL_TRIES; attempt++) {
            int[] sizes = SIZES[(int) (mix(seed, attempt + 1, 0) % SIZES.length)];
            List<int[]> goals = goals(sizes);
            if (goals.isEmpty()) continue;
            int[] g = goals.get((int) (mix(seed, attempt + 1, 1) % goals.size()));
            return new Roll(sizes.clone(), g[0], g[1]);
        }
        return new Roll(SIZES[0].clone(), 1, 4);
    }

    /** The measures basins of {@code sizes} can be brought to: {basin, measure} reached first in 4 to 9 pours, in order. */
    public static List<int[]> goals(int[] sizes) {
        Map<Integer, Integer> depth = depths(sizes);
        int[] fewest = new int[BASINS * (LibationBasinBlock.MAX_SIZE + 1)];
        Arrays.fill(fewest, Integer.MAX_VALUE);
        for (Map.Entry<Integer, Integer> e : depth.entrySet()) {
            int[] s = unpack(e.getKey());
            for (int b = 0; b < BASINS; b++) {
                int k = b * (LibationBasinBlock.MAX_SIZE + 1) + s[b];
                fewest[k] = Math.min(fewest[k], e.getValue());
            }
        }
        TreeSet<Integer> out = new TreeSet<>();
        for (int b = 0; b < BASINS; b++) {
            for (int n = 1; n <= sizes[b]; n++) {
                int d = fewest[b * (LibationBasinBlock.MAX_SIZE + 1) + n];
                if (d >= MIN_POURS && d <= MAX_POURS) out.add(b * 100 + n);
            }
        }
        List<int[]> list = new ArrayList<>();
        for (int g : out) list.add(new int[]{g / 100, g % 100});
        return list;
    }

    /** The fewest pours that bring basin {@code basin} of {@code sizes} to hold {@code measure} from the start; -1 if none do. */
    public static int fewestPours(int[] sizes, int basin, int measure) {
        int best = -1;
        for (Map.Entry<Integer, Integer> e : depths(sizes).entrySet()) {
            if (unpack(e.getKey())[basin] == measure && (best < 0 || e.getValue() < best)) best = e.getValue();
        }
        return best;
    }

    /** Every state the basins of {@code sizes} reach from the start, with the fewest pours that reach it. */
    private static Map<Integer, Integer> depths(int[] sizes) {
        Map<Integer, Integer> depth = new HashMap<>();
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        int[] start = {sizes[0], 0, 0};
        depth.put(pack(start), 0);
        queue.add(start);
        while (!queue.isEmpty()) {
            int[] s = queue.poll();
            int d = depth.get(pack(s));
            for (int i = 0; i < BASINS; i++) {
                for (int j = 0; j < BASINS; j++) {
                    if (i == j || s[i] == 0 || s[j] == sizes[j]) continue;
                    int[] n = pour(s, sizes, i, j);
                    if (depth.putIfAbsent(pack(n), d + 1) == null) queue.add(n);
                }
            }
        }
        return depth;
    }

    /** The basins {@code s} after pouring basin {@code i} into basin {@code j}: min(s[i], room in j) measures. */
    public static int[] pour(int[] s, int[] sizes, int i, int j) {
        int[] n = s.clone();
        int m = Math.min(n[i], sizes[j] - n[j]);
        n[i] -= m;
        n[j] += m;
        return n;
    }

    private static int pack(int[] s) {
        return s[0] * 256 + s[1] * 16 + s[2];
    }

    private static int[] unpack(int k) {
        return new int[]{k / 256, k / 16 % 16, k % 16};
    }

    /** A well-mixed non-negative value from three numbers (as the pouring channels'). */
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

    /**
     * With the whole room loaded (and every basin set for the seal's roll): lights the basins' gems and the levers teal,
     * the named basin's wall tile and the measure's tally pale; and, with no basin pouring, solves the puzzle the first time
     * the named basin holds the measure after a hand has poured since the roll (everything lit then gold). A start that
     * holds the measure before any pour is set back to the start instead.
     */
    void show(ServerLevel level, DungeonCopy copy) {
        if (copy.arena()) return;
        Room room = Room.read(level, copy);
        CopySeal seal = CopyIndex.get(level).seal(copy.id());
        if (room == null || seal == null || startIfBehind(level, copy, room, seal.seed())) return;
        if (room.basins.size() != BASINS) return;
        boolean solved = seal.puzzleSolved();
        Roll roll = roll(seal.seed());
        BlockPos named = room.basins.get(roll.basin());
        if (!solved && !room.pouring(level) && LibationBasinBlock.level(level, named) == roll.measure()) {
            if (!Starts.get(level).wasPoured(copy.id(), seal.seed())) {
                setStart(level, copy, room, seal.seed());
                return;
            }
            CopySeals.puzzleSolved(level, copy.id());
            solved = true;
            BlockPos at = room.wall.size() > roll.basin() ? room.wall.get(roll.basin()) : named;
            level.playSound(null, at, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.2F, 1.2F);
            level.playSound(null, at, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.0F, 1.2F);
        }
        LibationBasinBlock.Light gems = solved ? LibationBasinBlock.Light.SOLVED : LibationBasinBlock.Light.LIT;
        for (BlockPos p : room.basins) LibationBasinBlock.setLight(level, p, gems);
        PuzzleLeverBlock.Light levers = solved ? PuzzleLeverBlock.Light.SOLVED : PuzzleLeverBlock.Light.LIT;
        for (BlockPos p : room.levers) PuzzleLeverBlock.setLight(level, p, levers);
        MarkedTileBlock.Light on = solved ? MarkedTileBlock.Light.SOLVED : MarkedTileBlock.Light.HALF;
        for (int k = 0; k < room.wall.size(); k++) {
            boolean lit = k < BASINS ? k == roll.basin() : k - BASINS < roll.measure();
            MarkedTileBlock.setLight(level, room.wall.get(k), lit ? on : MarkedTileBlock.Light.DIM);
        }
    }

    /** The room as the rule reads it, in the spots' order: the basins, every lever (the pulls spill) and the wall's tiles. */
    record Room(List<BlockPos> basins, List<BlockPos> levers, List<BlockPos> wall) {
        /** The copy's room, or null while any of its spots is not loaded. Nothing is loaded for this. */
        @Nullable
        static Room read(ServerLevel level, DungeonCopy copy) {
            List<BlockPos> basins = new ArrayList<>(), levers = new ArrayList<>(), wall = new ArrayList<>();
            for (BlockPos p : copy.parts().puzzleSpots()) {
                if (!level.isLoaded(p)) return null;
                BlockState s = level.getBlockState(p);
                if (s.getBlock() instanceof LibationBasinBlock && level.getBlockEntity(p) instanceof LibationBasinBlockEntity) basins.add(p);
                else if (s.getBlock() instanceof PuzzleLeverBlock) levers.add(p);
                else if (s.getBlock() instanceof MarkedTileBlock && s.getValue(MarkedTileBlock.FACING).getAxis().isHorizontal()) wall.add(p);
            }
            return new Room(basins, levers, wall);
        }

        /** Whether any basin is pouring (or filling or draining to a start). */
        boolean pouring(ServerLevel level) {
            for (BlockPos p : basins) if (LibationBasinBlock.isPouring(level, p)) return true;
            return false;
        }
    }

    // ---- each copy's roll --------------------------------------------------------------------------------------------

    /**
     * Per copy, the roll (a check value of the seal's seed) the basins were last set to the start for, and whether a hand
     * has poured since. Saved with the level; an entry for a copy that is gone, or for an old roll, is never read.
     */
    static final class Starts extends SavedData {
        static final String NAME = BspDungeonsBossesLoot.MODID + "_libation_basins";
        private final Map<Integer, int[]> byCopy = new HashMap<>();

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

        void put(int copyId, long seed, boolean poured) {
            int[] v = {TurningPlinthBlockEntity.rollOf(seed), poured ? 1 : 0};
            int[] old = byCopy.put(copyId, v);
            if (old == null || !Arrays.equals(old, v)) setDirty();
        }

        /** A hand poured a basin of copy {@code copyId} during roll {@code seed}. */
        void poured(int copyId, long seed) {
            put(copyId, seed, true);
        }

        /** Whether a hand has poured a basin of copy {@code copyId} since roll {@code seed} was rolled (or since the last spill). */
        boolean wasPoured(int copyId, long seed) {
            int[] v = byCopy.get(copyId);
            return v != null && v[0] == TurningPlinthBlockEntity.rollOf(seed) && v[1] != 0;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            ListTag list = new ListTag();
            for (Map.Entry<Integer, int[]> e : byCopy.entrySet()) {
                CompoundTag t = new CompoundTag();
                t.putInt("copy", e.getKey());
                t.putInt("roll", e.getValue()[0]);
                t.putBoolean("poured", e.getValue()[1] != 0);
                list.add(t);
            }
            tag.put("rolls", list);
            return tag;
        }

        static Starts load(CompoundTag tag) {
            Starts s = new Starts();
            ListTag list = tag.getList("rolls", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag t = list.getCompound(i);
                s.byCopy.put(t.getInt("copy"), new int[]{t.getInt("roll"), t.getBoolean("poured") ? 1 : 0});
            }
            return s;
        }
    }
}
