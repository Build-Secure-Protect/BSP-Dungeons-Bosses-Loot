package com.mrgregles.bsp_dungeons_bosses_loot.puzzle;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlockEntity;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The counterweights (carPB on the Carvers' Deep pages; Puzzle Set brief, piece 3; D270, D278, D279), the Puzzle Piece's
 * rule: stones of known weights lie on a sill; a crane's pan of floor Marked Tiles must hold exactly the weight cut in the
 * vault's gate. Hands lift the stones and set them on the pan or back on the sill; the pan holding the gate's weight
 * solves the puzzle ({@link CopySeals#puzzleSolved}).
 *
 * <p><b>The room</b> is what stands at the copy's puzzle spots, read only when every spot is loaded (never loaded for
 * this): the floor Marked Tiles are the pan; the spot over each is a pan spot; the wall Marked Tiles, in the spots'
 * order, are the gate; every other spot that holds a Puzzle Piece or nothing (air, a fluid, something replaceable) is a
 * spot a stone may stand on (the sill). Each stone's weight is its piece's (1 to 8, D279).
 *
 * <p><b>The gate's weight</b> rolls from the seal's seed and the stones' weights: a set of at most as many stones as the
 * pan has spots, weighing from {@link #MIN_TARGET} to {@link #MAX_TARGET} (the Carvers' Deep page: stones of 1, 2, 3, 5
 * and 8, gate weights 6 to 17), so it always has a way. The gate shows it as a tally: its first that-many tiles glow pale.
 *
 * <p><b>A hand</b> on a stone lifts it (D278); on the stone it holds, sets it back down; on another stone while it holds
 * one, "That spot is taken."; on a stone someone else holds, "Someone else holds that piece."; on a free spot of the room
 * while it holds one, sets it there in a 0.6 s arc; on a spot something fills, "That spot is blocked." When the stones are
 * at rest the pan's tiles under them light teal, red for a second when the pan holds more than the gate's weight; the pan
 * holding exactly the gate's weight after a hand has set a stone since the roll solves the puzzle: the pan and the gate
 * gold, and every later hand hears that the pan holds the weight, with nothing moved, until the boss returns.
 *
 * <p><b>The return</b> ({@link #reset}) sends every stone home (where it stood when the room was first read: the sill),
 * all at once, ending every lift, once the whole room is loaded; a room not all loaded at the return is sent home as
 * soon as it is, by the first stone whose roll is behind ({@link #catchUp}). A start already holding the new weight on
 * the pan never solves before a hand (as D290). Each stone keeps its roll; the copy's last roll and whether a hand has
 * set a stone since are kept in this rule's saved data.
 */
public final class Counterweights implements PuzzleRule {

    @Override
    public void forget(ServerLevel level, int copyId) {
        Starts.get(level).forget(copyId);
    }

    @Override
    public boolean keeps(ServerLevel level, int copyId) {
        return Starts.get(level).has(copyId);
    }
    /** The puzzle's id in a copy's parts. */
    public static final String ID = "counterweights";
    public static final Counterweights RULE = new Counterweights();
    /** D279: the gate's weight is from 6 to 17. */
    public static final int MIN_TARGET = 6, MAX_TARGET = 17;
    /** How many rolls the gate's weight takes at most before the first set that fits is taken. */
    private static final int TARGET_TRIES = 500;
    static final String HELD = "message.bsp_dungeons_bosses_loot.piece.held";
    static final String OTHER = "message.bsp_dungeons_bosses_loot.piece.other";
    static final String TAKEN = "message.bsp_dungeons_bosses_loot.piece.taken";
    static final String BLOCKED = "message.bsp_dungeons_bosses_loot.piece.blocked";

    private Counterweights() {
    }

    public static void register() {
        PuzzleRules.register(ID, RULE);
    }

    // ---- a hand ------------------------------------------------------------------------------------------------------

    @Override
    public void acted(PuzzleAct act) {
        ServerLevel level = act.level();
        Room room = Room.read(level, act.copy());
        if (room == null || homeIfBehind(level, act.copy(), room, act.seed())) return;
        Player player = act.player();
        BlockPos spot = act.spot();
        if (act.solved()) {
            say(player, Component.translatable("message.bsp_dungeons_bosses_loot.piece.held"));
            return;
        }
        BlockState state = level.getBlockState(spot);
        if (state.getBlock() instanceof PuzzlePieceBlock) {
            Player holder = PuzzlePieceBlock.holder(level, spot);
            if (holder == player) PuzzlePieceBlock.setDown(level, spot);
            else if (holder != null) say(player, Component.translatable("message.bsp_dungeons_bosses_loot.piece.other"));
            else if (!PuzzlePieceBlock.lift(level, spot, player)) say(player, Component.translatable("message.bsp_dungeons_bosses_loot.piece.taken"));
            return;
        }
        BlockPos held = PuzzlePieceBlock.held(level, player);
        if (held == null || !room.pieces.contains(held)) return;
        if (!PuzzlePieceBlock.free(level, spot)) {
            say(player, Component.translatable("message.bsp_dungeons_bosses_loot.piece.blocked"));
            return;
        }
        if (PuzzlePieceBlock.move(level, held, spot)) {
            Starts.get(level).moved(act.copy().id(), act.seed());
            show(level, act.copy());
        }
    }

    private static void say(Player player, Component line) {
        player.displayClientMessage(line, true);
    }

    @Override
    public void look(ServerLevel level, DungeonCopy copy, BlockPos spot) {
        show(level, copy);
    }

    // ---- the return and the catch-up ---------------------------------------------------------------------------------

    @Override
    public void reset(ServerLevel level, DungeonCopy copy, long seed) {
        if (copy.arena()) return; // the pieces stand still in an arena copy (D286)
        Room room = Room.read(level, copy);
        if (room != null) sendHome(level, copy, room, seed);
    }

    @Override
    public void catchUp(ServerLevel level, DungeonCopy copy, BlockPos spot, long seed) {
        Room room = Room.read(level, copy);
        if (room != null && !homeIfBehind(level, copy, room, seed)) show(level, copy);
    }

    /** With the whole room read: if any stone was not set for the roll {@code seed}, sends them all home for it. */
    private boolean homeIfBehind(ServerLevel level, DungeonCopy copy, Room room, long seed) {
        int r = TurningPlinthBlockEntity.rollOf(seed);
        for (BlockPos p : room.pieces) {
            if (piece(level, p).roll() != r) {
                sendHome(level, copy, room, seed);
                return true;
            }
        }
        return false;
    }

    private static PuzzlePieceBlockEntity piece(ServerLevel level, BlockPos p) {
        return (PuzzlePieceBlockEntity) level.getBlockEntity(p);
    }

    /**
     * Sends every stone of the room home for the roll {@code seed}, all at once: every lift ends; a stone with no home
     * takes the spot it stands on; each stone not at home is taken up and set at its home (whatever fills the home but a
     * stone or a block with a block entity is cleared, nothing dropped), so stones on each other's homes swap. A stone
     * whose home is not a spot of the copy, is claimed by another stone or is held by one that stays, stays where it is.
     * The number of stones never changes. Then every stone keeps the roll, the copy's roll is kept with no hand since,
     * and the room is shown.
     */
    private void sendHome(ServerLevel level, DungeonCopy copy, Room room, long seed) {
        Map<BlockPos, BlockPos> homes = new LinkedHashMap<>();
        for (BlockPos p : room.pieces) {
            PuzzlePieceBlock.setDown(level, p);
            PuzzlePieceBlockEntity be = piece(level, p);
            if (be.home() == null) be.setHome(p);
            homes.put(p, be.home());
        }
        Set<BlockPos> claimed = new HashSet<>();
        for (Map.Entry<BlockPos, BlockPos> e : homes.entrySet()) if (e.getKey().equals(e.getValue())) claimed.add(e.getKey());
        Map<BlockPos, BlockPos> going = new LinkedHashMap<>();
        for (Map.Entry<BlockPos, BlockPos> e : homes.entrySet()) {
            BlockPos h = e.getValue();
            if (!e.getKey().equals(h) && copy.parts().isPuzzleSpot(h) && level.isLoaded(h) && claimed.add(h)) going.put(e.getKey(), h);
        }
        // a home held by a stone that stays, or by a block with a block entity, cannot be taken: its stone stays too
        boolean changed = true;
        while (changed) {
            changed = false;
            for (var it = going.entrySet().iterator(); it.hasNext(); ) {
                BlockPos h = it.next().getValue();
                BlockState at = level.getBlockState(h);
                boolean stoneStays = at.getBlock() instanceof PuzzlePieceBlock && !going.containsKey(h);
                if (stoneStays || (!(at.getBlock() instanceof PuzzlePieceBlock) && at.hasBlockEntity())) {
                    it.remove();
                    changed = true;
                }
            }
        }
        Map<BlockPos, PuzzlePieceBlock.Carried> carried = new LinkedHashMap<>();
        for (BlockPos from : going.keySet()) carried.put(from, PuzzlePieceBlock.carry(level, from));
        for (Map.Entry<BlockPos, BlockPos> e : going.entrySet()) PuzzlePieceBlock.set(level, e.getValue(), carried.get(e.getKey()), e.getKey());
        List<BlockPos> now = new ArrayList<>();
        for (BlockPos p : room.pieces) if (!going.containsKey(p)) now.add(p);
        now.addAll(going.values());
        for (BlockPos p : now) piece(level, p).setRoll(seed);
        Starts.get(level).put(copy.id(), seed, false);
        show(level, copy);
    }

    // ---- the gate's weight -------------------------------------------------------------------------------------------

    /**
     * The gate's weight for the roll {@code seed}, the stones' {@code weights} (in any order) and a pan of {@code pan}
     * spots: the weight of a set of at most {@code pan} stones from {@link #MIN_TARGET} to {@link #MAX_TARGET}, chosen by
     * the seed (each stone in or out, up to 500 rolls; then the first such set in order). 0 when no set fits.
     */
    public static int target(long seed, int[] weights, int pan) {
        int[] w = weights.clone();
        Arrays.sort(w);
        int n = Math.min(w.length, 16);
        if (n == 0 || pan <= 0) return 0;
        for (int attempt = 0; attempt < TARGET_TRIES; attempt++) {
            int mask = 0;
            for (int i = 0; i < n; i++) if ((mix(seed, attempt + 1, i) & 1) != 0) mask |= 1 << i;
            int sum = fits(w, mask, pan);
            if (sum > 0) return sum;
        }
        for (int mask = 1; mask < 1 << n; mask++) {
            int sum = fits(w, mask, pan);
            if (sum > 0) return sum;
        }
        return 0;
    }

    /** The weight of the stones in {@code mask} if they fit the pan and the gate's range; else 0. */
    private static int fits(int[] w, int mask, int pan) {
        if (mask == 0 || Integer.bitCount(mask) > pan) return 0;
        int sum = 0;
        for (int i = 0; i < 16 && i < w.length; i++) if ((mask >> i & 1) != 0) sum += w[i];
        return sum >= MIN_TARGET && sum <= MAX_TARGET ? sum : 0;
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
     * With the whole room loaded (and every stone set for the seal's roll): lights the pan's tiles under the stones at
     * rest (teal; red for a second while the pan is too heavy with every stone at rest) and the gate's tally pale; and
     * solves the puzzle the first time the pan holds exactly the gate's weight, every stone at rest, after a hand has set
     * a stone since the roll (the pan's and the gate's lit tiles then gold).
     */
    void show(ServerLevel level, DungeonCopy copy) {
        if (copy.arena()) return;
        Room room = Room.read(level, copy);
        CopySeal seal = CopyIndex.get(level).seal(copy.id());
        if (room == null || seal == null || homeIfBehind(level, copy, room, seal.seed())) return;
        boolean solved = seal.puzzleSolved();
        int target = target(seal.seed(), room.weights(level), room.pan.size());
        boolean moving = false;
        for (BlockPos p : room.pieces) moving |= PuzzlePieceBlock.isMoving(level, p);
        int sum = room.onPan(level);
        if (!moving && target > 0 && sum == target && !solved && Starts.get(level).wasMoved(copy.id(), seal.seed())) {
            CopySeals.puzzleSolved(level, copy.id());
            solved = true;
            BlockPos at = room.gate.isEmpty() ? room.panTiles.get(0) : room.gate.get(0);
            level.playSound(null, at, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.2F, 1.2F);
            level.playSound(null, at, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.0F, 1.2F);
        }
        boolean over = !moving && sum > target;
        for (int k = 0; k < room.pan.size(); k++) {
            BlockPos p = room.pan.get(k);
            boolean stone = level.getBlockState(p).getBlock() instanceof PuzzlePieceBlock && !PuzzlePieceBlock.isMoving(level, p);
            MarkedTileBlock.Light l = !stone ? MarkedTileBlock.Light.DIM : solved ? MarkedTileBlock.Light.SOLVED : over ? MarkedTileBlock.Light.WRONG : MarkedTileBlock.Light.LIT;
            MarkedTileBlock.setLight(level, room.panTiles.get(k), l);
        }
        for (int k = 0; k < room.gate.size(); k++) {
            MarkedTileBlock.setLight(level, room.gate.get(k), k >= target ? MarkedTileBlock.Light.DIM : solved ? MarkedTileBlock.Light.SOLVED : MarkedTileBlock.Light.HALF);
        }
    }

    /**
     * The room as the rule reads it, in the spots' order: the spots a stone may stand on, the stones, the pan spots with
     * their tiles below them, and the gate (wall Marked Tiles). Public for the structure tests, as the other rules' rooms.
     */
    public record Room(List<BlockPos> spots, List<BlockPos> pieces, List<BlockPos> pan, List<BlockPos> panTiles, List<BlockPos> gate) {
        /** The copy's room, or null while any of its spots is not loaded. Nothing is loaded for this. */
        @Nullable
        public static Room read(ServerLevel level, DungeonCopy copy) {
            Set<BlockPos> floor = new HashSet<>();
            List<BlockPos> gate = new ArrayList<>();
            for (BlockPos p : copy.parts().puzzleSpots()) {
                if (!level.isLoaded(p)) return null;
                BlockState s = level.getBlockState(p);
                if (s.getBlock() instanceof MarkedTileBlock) {
                    Direction f = s.getValue(MarkedTileBlock.FACING);
                    if (f == Direction.UP) floor.add(p);
                    else if (f.getAxis().isHorizontal()) gate.add(p);
                }
            }
            List<BlockPos> spots = new ArrayList<>(), pieces = new ArrayList<>(), pan = new ArrayList<>(), panTiles = new ArrayList<>();
            for (BlockPos p : copy.parts().puzzleSpots()) {
                BlockState s = level.getBlockState(p);
                if (s.getBlock() instanceof MarkedTileBlock) continue;
                boolean stone = s.getBlock() instanceof PuzzlePieceBlock, onPan = floor.contains(p.below());
                if (stone || onPan || PuzzlePieceBlock.free(level, p)) spots.add(p);
                if (stone && level.getBlockEntity(p) instanceof PuzzlePieceBlockEntity) pieces.add(p);
                if (onPan) {
                    pan.add(p);
                    panTiles.add(p.below());
                }
            }
            return new Room(spots, pieces, pan, panTiles, gate);
        }

        /** The stones' weights, in the room's order. */
        public int[] weights(ServerLevel level) {
            int[] w = new int[pieces.size()];
            for (int i = 0; i < w.length; i++) w[i] = PuzzlePieceBlock.weight(level, pieces.get(i));
            return w;
        }

        /** What the pan holds: the weights of the stones on its spots (a lifted stone still lies there). */
        int onPan(ServerLevel level) {
            int sum = 0;
            for (BlockPos p : pan) if (level.getBlockState(p).getBlock() instanceof PuzzlePieceBlock) sum += PuzzlePieceBlock.weight(level, p);
            return sum;
        }
    }

    // ---- each copy's roll --------------------------------------------------------------------------------------------

    /**
     * Per copy, the roll (a check value of the seal's seed) the stones were last sent home for, and whether a hand has set
     * a stone since. Saved with the level; an entry for a copy that is gone, or for an old roll, is never read.
     */
    static final class Starts extends SavedData {
        static final String NAME = BspDungeonsBossesLoot.MODID + "_counterweights";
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

        void put(int copyId, long seed, boolean moved) {
            int[] v = {TurningPlinthBlockEntity.rollOf(seed), moved ? 1 : 0};
            int[] old = byCopy.put(copyId, v);
            if (old == null || !Arrays.equals(old, v)) setDirty();
        }

        /** A hand set a stone of copy {@code copyId} during roll {@code seed}. */
        void moved(int copyId, long seed) {
            put(copyId, seed, true);
        }

        /** Whether a hand has set a stone of copy {@code copyId} since roll {@code seed} was rolled. */
        boolean wasMoved(int copyId, long seed) {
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
                t.putBoolean("moved", e.getValue()[1] != 0);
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
                s.byCopy.put(t.getInt("copy"), new int[]{t.getInt("roll"), t.getBoolean("moved") ? 1 : 0});
            }
            return s;
        }
    }
}
