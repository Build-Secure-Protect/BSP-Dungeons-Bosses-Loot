package com.mrgregles.bsp_dungeons_bosses_loot.puzzle;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlock.Socket;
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
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;

/**
 * The fitting stones (carPE on the Carvers' Deep pages; DBL-2f6, D419 to D427): a socket four by four is cut in the
 * vault's gate, a few cells left as rock; three or four cut stones lie on a sill, each turned some way. Hands lift the
 * stones, turn them and set them in the socket; every open cell filled solves the puzzle ({@link CopySeals#puzzleSolved}).
 *
 * <p><b>The room</b> is what stands at the copy's puzzle spots, read only when every spot is loaded (never loaded for
 * this). The wall Marked Tiles, in the spots' order, are the socket: sixteen, row by row from the top left as one faces
 * them, in one flat wall four by four, all facing the room ({@link Room#read} checks it). The spot in front of each tile
 * is its socket spot, where a stone whose first cell lies on that tile stands; all sixteen must be spots. The cut Puzzle
 * Pieces are the stones (three or four, D425); every other spot holding a stone or nothing is the sill. A room that is
 * not so shows nothing and answers no hand.
 *
 * <p><b>The roll</b> ({@link #roll}, the page's) from the seal's seed: 0 to 3 cells of rock; the open cells cut into as
 * many stones as the room has, each of 3 to 6 cells in one piece; each stone a turn from its answer, never all at it. At
 * the roll each stone (in the order of the spots they stand on, at home) takes its shape's cells and its turn.
 *
 * <p><b>A hand</b> (D420 to D422) on a stone on the sill lifts it; on the stone the player holds turns it a quarter and
 * starts its ten seconds again, or, sneaking, sets it down; on a socket tile (or its socket spot) while holding one, sets
 * the stone over that tile where it fits (its first cell there, else its next, ...), the stone standing in the wall
 * ({@link PuzzlePieceBlock#SOCKET}); no way fits, or rock: the tile red for a second and a line. A hand on a stone in the
 * socket, or a tile it fills, sends it back to the sill. A free sill spot takes the stone the player holds.
 *
 * <p><b>What it shows</b> (D423): rock tiles dim, open tiles pale, filled tiles teal; every open cell filled, every stone
 * at rest, after a hand has set a stone since the roll, solves it (D424): the filled tiles gold, the amethyst chime and
 * resonance; then every hand hears that the socket is full, with nothing moved, until the boss returns.
 *
 * <p><b>The return</b> ({@link #reset}, D426) sends every stone home to the sill at once and gives it its new cells and
 * turn, once the whole room is loaded; a room not all loaded at the return is sent home as soon as it is, by the first
 * stone whose roll is behind ({@link #catchUp}). The copy's last roll and whether a hand has set a stone since are kept in
 * this rule's saved data.
 */
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public final class FittingStones implements PuzzleRule {

    @Override
    public void forget(ServerLevel level, int copyId) {
        Starts.get(level).forget(copyId);
        Map<Integer, Long> due = AGAIN.get(level.dimension());
        if (due != null) due.remove(copyId);
    }

    @Override
    public boolean keeps(ServerLevel level, int copyId) {
        return Starts.get(level).has(copyId);
    }
    /** The puzzle's id in a copy's parts. */
    public static final String ID = "fitting_stones";
    public static final FittingStones RULE = new FittingStones();
    /** The socket is SIZE by SIZE cells. */
    public static final int SIZE = 4, CELLS = SIZE * SIZE;
    /** D425: 0 to 3 cells of rock; stones of 3 to 6 cells; 3 or 4 stones. */
    public static final int MOST_ROCK = 3, FEWEST_CELLS = 3, MOST_CELLS = 6, FEWEST_STONES = 3, MOST_STONES = 4;
    /** How many cuts the page tries before the fixed one; how many growing steps a cut takes at most. */
    public static final int ROLL_TRIES = 400, GROW_STEPS = 200;
    static final String HELD = "message.bsp_dungeons_bosses_loot.fitting.held";
    static final String WONT = "message.bsp_dungeons_bosses_loot.fitting.wont";
    static final String ROCK = "message.bsp_dungeons_bosses_loot.fitting.rock";
    static final String LIFT_FIRST = "message.bsp_dungeons_bosses_loot.fitting.lift";
    static final String HOLDING = "message.bsp_dungeons_bosses_loot.fitting.holding";
    static final String OTHER = "message.bsp_dungeons_bosses_loot.piece.other";
    static final String BLOCKED = "message.bsp_dungeons_bosses_loot.piece.blocked";
    private static final long SALT = 0xF177_1A65_70E5L;

    /** The rooms to show again once a refused tile's red has gone: by level, copy and game time. Memory only. */
    private static final Map<ResourceKey<Level>, Map<Integer, Long>> AGAIN = new HashMap<>();

    private FittingStones() {
    }

    public static void register() {
        PuzzleRules.register(ID, RULE);
    }

    // ---- the roll ----------------------------------------------------------------------------------------------------

    /**
     * A roll: the rock (bit i: cell i is rock), and for each stone its answer shape ({row, column} in reading order, the
     * least row and column 0), the socket cell its first cell takes in the answer, and the quarter turns (clockwise) it lies
     * from its answer at the start. {@code fixed}: the cut every try missed, so the fixed one was taken.
     */
    public record Roll(int rock, List<List<int[]>> shapes, int[] at, int[] turns, boolean fixed) {
        public boolean isRock(int cell) {
            return (rock >> cell & 1) != 0;
        }

        /** How many cells are open. */
        public int open() {
            return CELLS - Integer.bitCount(rock);
        }
    }

    /**
     * The page's roll for {@code stones} stones from {@code seed} (D425): up to {@link #ROLL_TRIES} times, 0 to
     * {@link #MOST_ROCK} cells of rock, then as many seeds as stones among the open cells, each growing a cell at a time
     * into open cells next to it, in turn, until every open cell is taken; kept when each stone has
     * {@link #FEWEST_CELLS} to {@link #MOST_CELLS} cells. Then each stone a turn of 0 to 3 quarters, not all 0. Every
     * try missed: a fixed cut of a socket with no rock. Null for any other number of stones.
     */
    @Nullable
    public static Roll roll(long seed, int stones) {
        if (stones < FEWEST_STONES || stones > MOST_STONES) return null;
        SplittableRandom rng = new SplittableRandom(mix(seed, SALT, stones));
        for (int attempt = 0; attempt < ROLL_TRIES; attempt++) {
            int rock = 0, rocks = rng.nextInt(MOST_ROCK + 1);
            for (int k = 0; k < rocks; k++) rock |= 1 << rng.nextInt(CELLS);
            List<Integer> open = new ArrayList<>();
            for (int i = 0; i < CELLS; i++) if ((rock >> i & 1) == 0) open.add(i);
            int[] own = new int[CELLS];
            Arrays.fill(own, -1);
            List<Integer> shuffled = new ArrayList<>(open);
            for (int i = shuffled.size() - 1; i > 0; i--) {
                int j = rng.nextInt(i + 1);
                Integer t = shuffled.get(i);
                shuffled.set(i, shuffled.get(j));
                shuffled.set(j, t);
            }
            for (int j = 0; j < stones; j++) own[shuffled.get(j)] = j;
            boolean all = false;
            for (int g = 0; g < GROW_STEPS && !all; g++) {
                int j = g % stones;
                List<Integer> cand = new ArrayList<>();
                for (int i : open) {
                    if (own[i] != j) continue;
                    for (int n : neighbours(i)) if ((rock >> n & 1) == 0 && own[n] < 0) cand.add(n);
                }
                if (!cand.isEmpty()) own[cand.get(rng.nextInt(cand.size()))] = j;
                all = true;
                for (int i : open) all &= own[i] >= 0;
            }
            if (!all) continue;
            int[] sizes = new int[stones];
            for (int i : open) sizes[own[i]]++;
            boolean sized = true;
            for (int n : sizes) sized &= n >= FEWEST_CELLS && n <= MOST_CELLS;
            if (!sized) continue;
            int[] turns = new int[stones];
            boolean any = false;
            for (int j = 0; j < stones; j++) any |= (turns[j] = rng.nextInt(4)) != 0;
            if (!any) turns[0] = 1;
            return cut(rock, own, stones, turns, false);
        }
        int[] own = new int[CELLS];
        int[] turns;
        if (stones == 4) {
            for (int i = 0; i < CELLS; i++) own[i] = i / SIZE; // four rows of four
            turns = new int[]{1, 1, 1, 1};
        } else {
            for (int i = 0; i < CELLS; i++) own[i] = i < 6 ? 0 : i < 12 ? 1 : 2; // a row and two, two and a row, a row
            turns = new int[]{1, 2, 3};
        }
        return cut(0, own, stones, turns, true);
    }

    /** The roll from a cut: each stone's cells as its answer shape and the cell its first cell takes. */
    private static Roll cut(int rock, int[] own, int stones, int[] turns, boolean fixed) {
        List<List<int[]>> shapes = new ArrayList<>();
        int[] at = new int[stones];
        for (int j = 0; j < stones; j++) {
            List<int[]> cells = new ArrayList<>();
            int first = -1;
            for (int i = 0; i < CELLS; i++) {
                if (own[i] != j) continue;
                if (first < 0) first = i;
                cells.add(new int[]{i / SIZE, i % SIZE});
            }
            at[j] = first;
            shapes.add(normal(cells));
        }
        return new Roll(rock, shapes, at, turns, fixed);
    }

    /** The cells next to cell {@code i} in the socket (up, down, left, right). */
    static int[] neighbours(int i) {
        List<Integer> n = new ArrayList<>(4);
        if (i >= SIZE) n.add(i - SIZE);
        if (i < CELLS - SIZE) n.add(i + SIZE);
        if (i % SIZE != 0) n.add(i - 1);
        if (i % SIZE != SIZE - 1) n.add(i + 1);
        return n.stream().mapToInt(Integer::intValue).toArray();
    }

    /** {@code cells} shifted so the least row and column are 0, in reading order. */
    public static List<int[]> normal(List<int[]> cells) {
        int r0 = Integer.MAX_VALUE, c0 = Integer.MAX_VALUE;
        for (int[] c : cells) {
            r0 = Math.min(r0, c[0]);
            c0 = Math.min(c0, c[1]);
        }
        List<int[]> out = new ArrayList<>();
        for (int[] c : cells) out.add(new int[]{c[0] - r0, c[1] - c0});
        out.sort(Comparator.<int[]>comparingInt(c -> c[0]).thenComparingInt(c -> c[1]));
        return out;
    }

    /** {@code cells} turned a quarter clockwise as one faces them (the page's turn), shifted and in reading order. */
    public static List<int[]> turned(List<int[]> cells) {
        List<int[]> out = new ArrayList<>();
        for (int[] c : cells) out.add(new int[]{c[1], -c[0]});
        return normal(out);
    }

    /** A well-mixed non-negative value from three numbers (as the other rules'). */
    private static long mix(long a, long b, long c) {
        long h = a ^ (b * 0x9E3779B97F4A7C15L) ^ (c * 0xBF58476D1CE4E5B9L);
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return h & Long.MAX_VALUE;
    }

    /**
     * The socket cell the first cell of a stone showing {@code shape} goes on for a hand on cell {@code cell} (D421): its
     * first cell on that cell if the stone fits there, else its second, and so on; -1 when no way fits. A stone fits where
     * all its cells lie in the socket, on no rock and on no cell {@code cover} gives another stone (cover[i]: the stone on
     * cell i, or -1; {@code self} is the stone itself).
     */
    public static int placeOn(List<int[]> shape, int cell, int rock, int[] cover, int self) {
        if (shape.isEmpty()) return -1;
        int[] f = shape.get(0);
        for (int[] c : shape) {
            int ar = cell / SIZE - (c[0] - f[0]), ac = cell % SIZE - (c[1] - f[1]);
            if (fits(shape, ar, ac, rock, cover, self)) return ar * SIZE + ac;
        }
        return -1;
    }

    /** Whether a stone showing {@code shape} fits with its first cell on row {@code ar}, column {@code ac}. */
    static boolean fits(List<int[]> shape, int ar, int ac, int rock, int[] cover, int self) {
        int[] f = shape.get(0);
        for (int[] c : shape) {
            int r = ar + c[0] - f[0], col = ac + c[1] - f[1];
            if (r < 0 || r >= SIZE || col < 0 || col >= SIZE) return false;
            int i = r * SIZE + col;
            if ((rock >> i & 1) != 0 || (cover[i] >= 0 && cover[i] != self)) return false;
        }
        return true;
    }

    // ---- a hand ------------------------------------------------------------------------------------------------------

    @Override
    public void acted(PuzzleAct act) {
        ServerLevel level = act.level();
        DungeonCopy copy = act.copy();
        if (copy.arena()) return; // the pieces stand still in an arena copy, and a socket tile's hand moves nothing (D286)
        Room room = Room.read(level, copy);
        if (room == null || !room.valid() || homeIfBehind(level, copy, room, act.seed())) return;
        Player player = act.player();
        if (act.solved()) {
            say(player, Component.translatable(HELD));
            return;
        }
        BlockPos spot = act.spot();
        if (room.stones().contains(spot)) {
            stone(level, copy, room, player, spot);
            return;
        }
        int cell = room.cell(spot);
        if (cell >= 0) {
            socket(level, copy, room, player, cell, act.seed());
            return;
        }
        if (room.sill().contains(spot)) {
            BlockPos held = PuzzlePieceBlock.held(level, player);
            if (held == null || !room.stones().contains(held)) return;
            if (!PuzzlePieceBlock.free(level, spot)) {
                say(player, Component.translatable(BLOCKED));
                return;
            }
            if (PuzzlePieceBlock.move(level, held, spot, Socket.NONE)) {
                Starts.get(level).moved(copy.id(), act.seed());
                show(level, copy);
            }
        }
    }

    /** A hand on a stone: out of the socket; or turned or set down in the hand; or lifted. */
    private void stone(ServerLevel level, DungeonCopy copy, Room room, Player player, BlockPos spot) {
        if (room.inSocket(level, spot)) {
            if (takeOut(level, room, spot)) show(level, copy);
            else say(player, Component.translatable(BLOCKED));
            return;
        }
        Player holder = PuzzlePieceBlock.holder(level, spot);
        if (holder == player) {
            if (player.isSecondaryUseActive()) {
                PuzzlePieceBlock.setDown(level, spot);
            } else if (PuzzlePieceBlock.turn(level, spot)) {
                PuzzlePieceBlock.keepLifted(level, spot);
                level.playSound(null, spot, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.25F, 2.0F);
                level.playSound(null, spot, SoundEvents.STONE_HIT, SoundSource.BLOCKS, 0.6F, 1.1F);
            }
            return;
        }
        if (holder != null) {
            say(player, Component.translatable(OTHER));
            return;
        }
        if (!PuzzlePieceBlock.lift(level, spot, player)) say(player, Component.translatable(HOLDING));
    }

    /** A hand on socket cell {@code cell} (its tile or its spot): a stone there comes out; else the held stone goes in. */
    private void socket(ServerLevel level, DungeonCopy copy, Room room, Player player, int cell, long seed) {
        Roll roll = roll(seed, room.stones().size());
        if (roll == null) return;
        int[] cover = room.cover(level);
        if (cover[cell] >= 0) {
            if (takeOut(level, room, room.stones().get(cover[cell]))) show(level, copy);
            else say(player, Component.translatable(BLOCKED));
            return;
        }
        if (roll.isRock(cell)) {
            wrong(level, copy, room, cell);
            say(player, Component.translatable(ROCK));
            return;
        }
        BlockPos held = PuzzlePieceBlock.held(level, player);
        if (held == null || !room.stones().contains(held)) {
            say(player, Component.translatable(LIFT_FIRST));
            return;
        }
        int at = placeOn(room.shows(level, held), cell, roll.rock(), cover, room.stones().indexOf(held));
        if (at < 0) {
            wrong(level, copy, room, cell);
            say(player, Component.translatable(WONT));
            return;
        }
        BlockPos to = room.fronts().get(at);
        if (!PuzzlePieceBlock.free(level, to)) {
            say(player, Component.translatable(BLOCKED));
            return;
        }
        if (PuzzlePieceBlock.move(level, held, to, Socket.of(room.wall()))) {
            Starts.get(level).moved(copy.id(), seed);
            show(level, copy);
        }
    }

    /**
     * D422: the stone at {@code at} in the socket goes back to the sill in one arc, lying: to its home, or the first free
     * sill spot. False when no sill spot is free.
     */
    private static boolean takeOut(ServerLevel level, Room room, BlockPos at) {
        if (PuzzlePieceBlock.isMoving(level, at)) return true;
        BlockPos home = PuzzlePieceBlock.home(level, at);
        BlockPos to = home != null && room.sill().contains(home) && PuzzlePieceBlock.free(level, home) ? home : null;
        for (int k = 0; to == null && k < room.sill().size(); k++) if (PuzzlePieceBlock.free(level, room.sill().get(k))) to = room.sill().get(k);
        if (to == null) return false;
        PuzzlePieceBlock.setDown(level, at);
        return PuzzlePieceBlock.move(level, at, to, Socket.NONE);
    }

    /** D421, D423: the tile of cell {@code cell} red for a second; the room is shown again once it has gone. */
    private static void wrong(ServerLevel level, DungeonCopy copy, Room room, int cell) {
        MarkedTileBlock.setLight(level, room.tiles().get(cell), MarkedTileBlock.Light.WRONG);
        AGAIN.computeIfAbsent(level.dimension(), k -> new HashMap<>()).put(copy.id(), level.getGameTime() + MarkedTileBlock.WRONG_TICKS + 1);
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        Map<Integer, Long> due = AGAIN.get(level.dimension());
        if (due == null || due.isEmpty()) return;
        long now = level.getGameTime();
        List<Integer> ready = new ArrayList<>();
        for (Iterator<Map.Entry<Integer, Long>> it = due.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Long> e = it.next();
            if (e.getValue() <= now) {
                ready.add(e.getKey());
                it.remove();
            }
        }
        for (int id : ready) {
            DungeonCopy copy = CopyIndex.get(level).byId(id);
            if (copy == null || !ID.equals(copy.parts().puzzle())) continue;
            try {
                RULE.show(level, copy);
            } catch (RuntimeException e) {
                BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: the fitting stones failed to show copy {}", id, e);
            }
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
        if (room != null && room.valid()) sendHome(level, copy, room, seed);
    }

    @Override
    public void catchUp(ServerLevel level, DungeonCopy copy, BlockPos spot, long seed) {
        Room room = Room.read(level, copy);
        if (room != null && room.valid() && !homeIfBehind(level, copy, room, seed)) show(level, copy);
    }

    /** With the whole room read: if any stone was not set for the roll {@code seed}, sends them all home for it. */
    private boolean homeIfBehind(ServerLevel level, DungeonCopy copy, Room room, long seed) {
        int r = TurningPlinthBlockEntity.rollOf(seed);
        for (BlockPos p : room.stones()) {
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
     * D426: sends every stone home for the roll {@code seed}, all at once, as the counterweights do (every lift ends; a
     * stone with no home on the sill takes its spot as home; stones on each other's homes swap; a home held by a stone that
     * stays, or by another block entity, keeps its stone where it is; whatever else fills a home is cleared, nothing
     * dropped); a stone that cannot reach its home and stands off the sill takes the first free sill spot; every stone that
     * moves lies again. Every socket spot is cleared of a block without a block entity (D428), nothing dropped. Then each stone, in the order of the spots they stand on, takes its shape's cells and its turn; the
     * copy's roll is kept with no hand since, and the room is shown. The number of stones never changes.
     */
    private void sendHome(ServerLevel level, DungeonCopy copy, Room room, long seed) {
        Map<BlockPos, BlockPos> homes = new LinkedHashMap<>();
        for (BlockPos p : room.stones()) {
            PuzzlePieceBlock.setDown(level, p);
            PuzzlePieceBlockEntity be = piece(level, p);
            if (be.home() == null && room.sill().contains(p)) be.setHome(p);
            homes.put(p, be.home());
        }
        Set<BlockPos> claimed = new HashSet<>();
        for (Map.Entry<BlockPos, BlockPos> e : homes.entrySet()) if (e.getKey().equals(e.getValue())) claimed.add(e.getKey());
        Map<BlockPos, BlockPos> going = new LinkedHashMap<>();
        for (Map.Entry<BlockPos, BlockPos> e : homes.entrySet()) {
            BlockPos h = e.getValue();
            if (h != null && !e.getKey().equals(h) && room.sill().contains(h) && claimed.add(h)) going.put(e.getKey(), h);
        }
        // a home held by a stone that stays, or by a block with a block entity, cannot be taken: its stone stays too
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Iterator<Map.Entry<BlockPos, BlockPos>> it = going.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<BlockPos, BlockPos> e = it.next();
                BlockState at = level.getBlockState(e.getValue());
                boolean stoneStays = at.getBlock() instanceof PuzzlePieceBlock && !going.containsKey(e.getValue());
                if (stoneStays || (!(at.getBlock() instanceof PuzzlePieceBlock) && at.hasBlockEntity())) {
                    claimed.remove(e.getValue());
                    it.remove();
                    changed = true;
                }
            }
        }
        // a stone left off the sill (in the socket) takes the first free sill spot no stone is going to
        for (BlockPos p : room.stones()) {
            if (going.containsKey(p) || room.sill().contains(p)) continue;
            for (BlockPos s : room.sill()) {
                if (!claimed.contains(s) && PuzzlePieceBlock.free(level, s)) {
                    claimed.add(s);
                    going.put(p, s);
                    break;
                }
            }
        }
        Map<BlockPos, PuzzlePieceBlock.Carried> carried = new LinkedHashMap<>();
        for (BlockPos from : going.keySet()) carried.put(from, PuzzlePieceBlock.carry(level, from));
        for (Map.Entry<BlockPos, BlockPos> e : going.entrySet()) {
            PuzzlePieceBlock.Carried c = carried.get(e.getKey());
            PuzzlePieceBlock.set(level, e.getValue(), new PuzzlePieceBlock.Carried(c.state().setValue(PuzzlePieceBlock.SOCKET, Socket.NONE), c.tag()), e.getKey());
        }
        // D428: whatever fell or was set in a socket spot (sand, gravel; no stone, no block entity) is cleared, nothing dropped
        for (BlockPos f : room.fronts()) {
            BlockState at = level.getBlockState(f);
            if (!(at.getBlock() instanceof PuzzlePieceBlock) && !at.hasBlockEntity() && !PuzzlePieceBlock.free(level, f)) level.setBlock(f, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        List<BlockPos> now = new ArrayList<>();
        for (BlockPos p : room.stones()) now.add(going.getOrDefault(p, p));
        List<BlockPos> order = copy.parts().puzzleSpots();
        now.sort(Comparator.comparingInt(order::indexOf));
        Roll roll = roll(seed, now.size());
        for (int j = 0; j < now.size(); j++) {
            BlockPos p = now.get(j);
            if (piece(level, p).home() == null) piece(level, p).setHome(p);
            if (roll != null) {
                PuzzlePieceBlock.setData(level, p, PuzzlePieceBlock.weight(level, p), 0, PuzzlePieceBlock.bitsFor(roll.shapes().get(j), room.wall()));
                PuzzlePieceBlock.turnTo(level, p, roll.turns()[j]);
            }
            piece(level, p).setRoll(seed);
        }
        Starts.get(level).put(copy.id(), seed, false);
        show(level, copy);
    }

    // ---- what the copy shows -----------------------------------------------------------------------------------------

    /**
     * With the whole room loaded (and every stone set for the seal's roll): lights the socket's tiles, rock dim, open
     * pale, filled teal (a stone at rest over it), keeping a refused tile's red for its second; and solves the puzzle the
     * first time every open cell is filled, every stone at rest, after a hand has set a stone since the roll (the filled
     * tiles then gold).
     */
    void show(ServerLevel level, DungeonCopy copy) {
        if (copy.arena()) return;
        Room room = Room.read(level, copy);
        CopySeal seal = CopyIndex.get(level).seal(copy.id());
        if (room == null || !room.valid() || seal == null || homeIfBehind(level, copy, room, seal.seed())) return;
        Roll roll = roll(seal.seed(), room.stones().size());
        if (roll == null) return;
        boolean solved = seal.puzzleSolved();
        int[] cover = room.cover(level);
        boolean moving = false, full = true;
        for (BlockPos p : room.stones()) moving |= PuzzlePieceBlock.isMoving(level, p);
        int firstOpen = -1;
        for (int i = 0; i < CELLS; i++) {
            if (roll.isRock(i)) continue;
            if (firstOpen < 0) firstOpen = i;
            full &= cover[i] >= 0;
        }
        if (!moving && full && !solved && Starts.get(level).wasMoved(copy.id(), seal.seed())) {
            CopySeals.puzzleSolved(level, copy.id());
            solved = true;
            BlockPos at = room.tiles().get(Math.max(firstOpen, 0));
            level.playSound(null, at, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.2F, 1.2F);
            level.playSound(null, at, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.0F, 1.2F);
        }
        for (int i = 0; i < CELLS; i++) {
            BlockPos tile = room.tiles().get(i);
            MarkedTileBlock.Light l;
            if (roll.isRock(i)) l = MarkedTileBlock.Light.DIM;
            else if (cover[i] >= 0 && !PuzzlePieceBlock.isMoving(level, room.stones().get(cover[i]))) l = solved ? MarkedTileBlock.Light.SOLVED : MarkedTileBlock.Light.LIT;
            else l = MarkedTileBlock.Light.HALF;
            if (l != MarkedTileBlock.Light.SOLVED && level.getBlockState(tile).getValue(MarkedTileBlock.LIGHT) == MarkedTileBlock.Light.WRONG) continue; // its second of red runs out by itself
            MarkedTileBlock.setLight(level, tile, l);
        }
        // the wall each stone is cut for (its first cell drawn lighter as one faces it); kept up here, since a structure
        // turned turns the block's states but not what its block entity keeps
        for (BlockPos p : room.stones()) PuzzlePieceBlock.setWall(level, p, room.wall());
    }

    /**
     * The room as the rule reads it, in the spots' order: the socket's sixteen tiles (row by row from the top left as one
     * faces them) and the spot in front of each, the wall they stand in (the direction from the room to it), the stones
     * and the sill. {@code valid}: the tiles make one flat socket facing the room, every socket spot is a spot of the copy,
     * and there are three or four stones; otherwise the room shows nothing.
     */
    public record Room(List<BlockPos> tiles, List<BlockPos> fronts, Direction wall, List<BlockPos> stones, List<BlockPos> sill, boolean valid) {
        /** The copy's room, or null while any of its spots is not loaded. Nothing is loaded for this. */
        @Nullable
        public static Room read(ServerLevel level, DungeonCopy copy) {
            List<BlockPos> spots = copy.parts().puzzleSpots();
            List<BlockPos> tiles = new ArrayList<>();
            for (BlockPos p : spots) {
                if (!level.isLoaded(p)) return null;
                BlockState s = level.getBlockState(p);
                if (s.getBlock() instanceof MarkedTileBlock && s.getValue(MarkedTileBlock.FACING).getAxis().isHorizontal()) tiles.add(p);
            }
            boolean valid = tiles.size() == CELLS;
            Direction facing = tiles.isEmpty() ? Direction.SOUTH : level.getBlockState(tiles.get(0)).getValue(MarkedTileBlock.FACING);
            Direction wall = facing.getOpposite(), right = wall.getClockWise();
            List<BlockPos> fronts = new ArrayList<>();
            for (int i = 0; valid && i < CELLS; i++) {
                BlockPos t = tiles.get(i);
                valid = level.getBlockState(t).getValue(MarkedTileBlock.FACING) == facing
                        && t.equals(tiles.get(0).relative(right, i % SIZE).below(i / SIZE)) && copy.parts().isPuzzleSpot(t.relative(facing));
                fronts.add(t.relative(facing));
            }
            Set<BlockPos> tileSet = new HashSet<>(tiles), frontSet = new HashSet<>(fronts);
            List<BlockPos> stones = new ArrayList<>(), sill = new ArrayList<>();
            for (BlockPos p : spots) {
                if (tileSet.contains(p)) continue;
                BlockState s = level.getBlockState(p);
                boolean stone = s.getBlock() instanceof PuzzlePieceBlock && s.getValue(PuzzlePieceBlock.KIND) == PuzzlePieceBlock.Kind.CUT
                        && level.getBlockEntity(p) instanceof PuzzlePieceBlockEntity;
                if (stone) stones.add(p);
                if (!frontSet.contains(p) && (stone || PuzzlePieceBlock.free(level, p))) sill.add(p);
            }
            valid &= stones.size() >= FEWEST_STONES && stones.size() <= MOST_STONES;
            return new Room(tiles, fronts, wall, stones, sill, valid);
        }

        /** The socket cell of {@code spot} (its tile or its socket spot), or -1. */
        public int cell(BlockPos spot) {
            int i = tiles.indexOf(spot);
            return i >= 0 ? i : fronts.indexOf(spot);
        }

        /** Whether the stone at {@code p} stands set in the socket. */
        public boolean inSocket(ServerLevel level, BlockPos p) {
            return fronts.contains(p) && level.getBlockState(p).getValue(PuzzlePieceBlock.SOCKET) != Socket.NONE;
        }

        /** The cells the stone at {@code p} shows as one faces the socket ({row, column, bit}, reading order). */
        public List<int[]> shows(ServerLevel level, BlockPos p) {
            PuzzlePieceBlockEntity be = (PuzzlePieceBlockEntity) level.getBlockEntity(p);
            return PuzzlePieceBlock.socketCells(be.cells(), level.getBlockState(p).getValue(PuzzlePieceBlock.TURN), wall);
        }

        /** For each socket cell, the stone (its index in {@link #stones}) set over it, or -1. */
        public int[] cover(ServerLevel level) {
            int[] g = new int[CELLS];
            Arrays.fill(g, -1);
            for (int k = 0; k < stones.size(); k++) {
                BlockPos p = stones.get(k);
                if (!inSocket(level, p)) continue;
                int at = fronts.indexOf(p);
                List<int[]> shape = shows(level, p);
                if (shape.isEmpty()) continue;
                int[] f = shape.get(0);
                for (int[] c : shape) {
                    int r = at / SIZE + c[0] - f[0], col = at % SIZE + c[1] - f[1];
                    if (r >= 0 && r < SIZE && col >= 0 && col < SIZE) g[r * SIZE + col] = k;
                }
            }
            return g;
        }
    }

    // ---- each copy's roll --------------------------------------------------------------------------------------------

    /**
     * Per copy, the roll (a check value of the seal's seed) the stones were last sent home for, and whether a hand has set
     * a stone since. Saved with the level; an entry for a copy that is gone, or for an old roll, is never read.
     */
    static final class Starts extends SavedData {
        static final String NAME = BspDungeonsBossesLoot.MODID + "_fitting_stones";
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
