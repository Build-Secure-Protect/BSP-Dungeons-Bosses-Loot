package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.DungeonBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlock.Kind;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlock.Socket;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapNearby;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.FittingStones;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.FittingStones.Roll;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * The fitting stones (DBL-2f6; D419 to D427): every roll of the page's socket is cut into stones of 3 to 6 cells that
 * fill it, and can be solved from its start (2,000 seeds, three stones and four); a stone's cells as one faces a wall
 * turn as the page's; a hand lifts a stone, turns it in the hand (its ten seconds starting again), and a sneaking hand
 * sets it down; a hand on a socket tile sets the stone over it where it fits, standing against the wall, else the tile
 * glows red and pale again; a hand on a set stone or a tile it fills takes it out; every open cell filled after a hand
 * solves, once, and a socket filled with no hand since the roll does not; the return sends every stone home with new
 * cells and turns; a stone is never an item; a room not all loaded, a room the rule cannot read and an arena copy stand
 * still; the dev room is built and solved by hand.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class FittingStonesGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final String WORDS = "message.bsp_dungeons_bosses_loot.fitting.";
    private static final String PIECE = "message.bsp_dungeons_bosses_loot.piece.";
    private static final int REST = PuzzlePieceBlock.MOVE_TICKS + 2;
    private static final Direction WALL = Direction.SOUTH;

    /**
     * The fitting stones in the test box: four cut stones on a sill at z 6 (a gap between each) and a free sill spot; the
     * socket's sixteen wall tiles in a wall at z 12, facing north, row by row from the top left as one faces them (x 10 down
     * to 7, height 5 down to 2), and the spot in front of each. Registered: sill, tiles, socket spots.
     */
    static final class Fit {
        final GameTestHelper h;
        final TurningPlinthGameTests.Room r;
        final BlockPos[] sill = {new BlockPos(4, 2, 6), new BlockPos(6, 2, 6), new BlockPos(14, 2, 6), new BlockPos(16, 2, 6), new BlockPos(10, 2, 6)};
        final BlockPos[] tiles = new BlockPos[16], fronts = new BlockPos[16];
        final List<ServerPlayer> players = new ArrayList<>();
        final int stones;

        Fit(GameTestHelper h, boolean arena, int stones, int tileCount, BoundingBox box, BlockPos... absolute) {
            this.h = h;
            this.stones = stones;
            for (int i = 0; i < 16; i++) {
                tiles[i] = new BlockPos(10 - i % 4, 5 - i / 4, 12);
                fronts[i] = tiles[i].north();
            }
            List<BlockPos> spots = new ArrayList<>(List.of(sill));
            for (int i = 0; i < tileCount; i++) spots.add(tiles[i]);
            spots.addAll(List.of(fronts));
            r = new TurningPlinthGameTests.Room(h, FittingStones.ID, arena, box, spots, absolute);
            for (int i = 0; i < tileCount; i++) h.setBlock(tiles[i], DungeonBlocks.MARKED_TILE.get().defaultBlockState().setValue(MarkedTileBlock.FACING, Direction.NORTH));
            for (int k = 0; k < sill.length; k++) h.setBlock(sill[k], k < stones ? PuzzlePieceGameTests.piece(DungeonBlocks.PUZZLE_PIECE.get(), Kind.CUT) : Blocks.AIR.defaultBlockState());
            for (BlockPos p : fronts) h.setBlock(p, Blocks.AIR);
        }

        Fit(GameTestHelper h) {
            this(h, false, 4, 16, CopySealGameTests.wholeBox(h));
        }

        BossAltarGameTests.Listening player(GameType mode) {
            BossAltarGameTests.Listening p = new BossAltarGameTests.Listening(h, mode);
            stand(p, 10.5, 8.5);
            players.add(p);
            return p;
        }

        void stand(ServerPlayer p, double x, double z) {
            BlockPos o = r.abs(BlockPos.ZERO);
            p.moveTo(o.getX() + x, o.getY() + 2, o.getZ() + z, 0, 0);
        }

        Roll roll() {
            return FittingStones.roll(r.seed(), stones);
        }

        FittingStones.Room room() {
            FittingStones.Room room = FittingStones.Room.read(r.level, r.copy);
            check(room != null && room.valid(), "the rule cannot read the room");
            return room;
        }

        boolean stone(BlockPos rel) {
            return h.getBlockState(rel).getBlock() instanceof PuzzlePieceBlock;
        }

        boolean lifted(BlockPos rel) {
            return stone(rel) && h.getBlockState(rel).getValue(PuzzlePieceBlock.LIFTED);
        }

        int turn(BlockPos rel) {
            return h.getBlockState(rel).getValue(PuzzlePieceBlock.TURN);
        }

        Socket socket(BlockPos rel) {
            return h.getBlockState(rel).getValue(PuzzlePieceBlock.SOCKET);
        }

        PuzzlePieceBlockEntity be(BlockPos rel) {
            return (PuzzlePieceBlockEntity) r.level.getBlockEntity(r.abs(rel));
        }

        MarkedTileBlock.Light tile(int cell) {
            return h.getBlockState(tiles[cell]).getValue(MarkedTileBlock.LIGHT);
        }

        /** The cells the stone at {@code rel} shows as one faces the socket ({row, column}, reading order). */
        List<int[]> shows(BlockPos rel) {
            return rc(PuzzlePieceBlock.socketCells(be(rel).cells(), turn(rel), WALL));
        }

        /** A hand from {@code p} on the top of the block at {@code rel}, as the game takes a right-click (the events first). */
        InteractionResult hand(ServerPlayer p, BlockPos rel) {
            BlockPos a = r.abs(rel);
            return p.gameMode.useItemOn(p, r.level, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(a).add(0, 0.5, 0), Direction.UP, a, false));
        }

        /** A hand from {@code p} on the face of socket cell {@code cell}'s tile. */
        InteractionResult tileHand(ServerPlayer p, int cell) {
            BlockPos a = r.abs(tiles[cell]);
            return p.gameMode.useItemOn(p, r.level, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(a).add(0, 0, -0.5), Direction.NORTH, a, false));
        }

        /** Every stone in the test box, by position. */
        List<BlockPos> everyStone() {
            List<BlockPos> out = new ArrayList<>();
            for (int x = 0; x < 24; x++) for (int y = 0; y < 10; y++) for (int z = 0; z < 24; z++) {
                BlockPos p = new BlockPos(x, y, z);
                if (stone(p)) out.add(p);
            }
            return out;
        }

        /** The duplication check: {@code count} stones in the box, no piece's item fell since the test began, no player holds one. */
        void intact(int count, String when) {
            List<BlockPos> all = everyStone();
            check(all.size() == count, when + ": the box holds " + all.size() + " stones, not " + count);
            check(r.newItems().stream().noneMatch(e -> PuzzlePieceGameTests.isPieceItem(e.getItem())), when + ": a piece's item lies in the box");
            for (ServerPlayer p : players) {
                check(!p.getInventory().hasAnyMatching(PuzzlePieceGameTests::isPieceItem), when + ": " + p.getName().getString() + " holds a piece's item");
                check(!PuzzlePieceGameTests.isPieceItem(p.containerMenu.getCarried()), when + ": a player carries a piece's item");
            }
        }

        /** The socket cell the stone at {@code rel} stands on (its first cell), or -1. */
        int at(BlockPos rel) {
            for (int i = 0; i < 16; i++) if (fronts[i].equals(rel)) return i;
            return -1;
        }

        /** Each socket cell's stone (its spot), from the rule's own count. */
        int[] cover() {
            return room().cover(r.level);
        }

        /**
         * Solves the socket by hand: each stone on the sill lifted, turned to its answer's turn and set with its first cell on
         * its answer's tile (stones of the same shape take either answer).
         */
        void solve(ServerPlayer p) {
            boolean[] used = new boolean[stones];
            for (BlockPos s : sill) if (stone(s)) place(p, s, used);
        }

        /** The stone at {@code s} lifted, turned and set at its answer by {@code p}'s hands; {@code used}: the answers taken. */
        void place(ServerPlayer p, BlockPos s, boolean[] used) {
            Roll roll = roll();
            {
                List<int[]> base = rc(PuzzlePieceBlock.socketCells(be(s).cells(), 0, WALL));
                int j = -1;
                for (int k = 0; k < used.length && j < 0; k++) if (!used[k] && same(base, roll.shapes().get(k))) j = k;
                check(j >= 0, "the stone at " + s + " has no answer's shape: " + text(base));
                used[j] = true;
                hand(p, s);
                check(lifted(s), "a hand did not lift the stone at " + s);
                for (int t = (4 - turn(s)) & 3; t > 0; t--) hand(p, s);
                check(turn(s) == 0 && lifted(s), "the stone at " + s + " was not turned to its answer while held");
                tileHand(p, roll.at()[j]);
                check(stone(fronts[roll.at()[j]]) && socket(fronts[roll.at()[j]]) == Socket.SOUTH, "the stone from " + s + " was not set on cell " + roll.at()[j]);
            }
        }

        void finish() {
            for (ServerPlayer p : players) TrapNearby.removePlayerForTests(p);
            r.finish();
        }
    }

    /** {row, column} only. */
    static List<int[]> rc(List<int[]> cells) {
        List<int[]> out = new ArrayList<>();
        for (int[] c : cells) out.add(new int[]{c[0], c[1]});
        return out;
    }

    static boolean same(List<int[]> a, List<int[]> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (a.get(i)[0] != b.get(i)[0] || a.get(i)[1] != b.get(i)[1]) return false;
        return true;
    }

    static String text(List<int[]> cells) {
        StringBuilder s = new StringBuilder();
        for (int[] c : cells) s.append('(').append(c[0]).append(',').append(c[1]).append(')');
        return s.toString();
    }

    static String key(BossAltarGameTests.Listening p) {
        return p.lastKey();
    }

    /** The cells {@code shape} fills with its first cell on {@code at} (row * 4 + column), or null when it leaves the socket. */
    /** The first stone on the sill as the roll gives it, as one faces the socket: its shape at its turn (the return's own setting). */
    static List<int[]> firstShows(Roll roll) {
        return rc(PuzzlePieceBlock.socketCells(PuzzlePieceBlock.bitsFor(roll.shapes().get(0), WALL), roll.turns()[0], WALL));
    }

    /**
     * Where the socket test sets the first stone in an empty socket with {@code rock}: {the cell its hand is on, the cell its
     * first cell takes}. A cell where its first cell does not fit but another of its cells does, else any cell it fits by its
     * first cell; null where it fits nowhere.
     */
    static int[] firstSet(List<int[]> shape, int rock) {
        int[] none = new int[16];
        Arrays.fill(none, -1);
        for (int i = 0; i < 16; i++) {
            int p = FittingStones.placeOn(shape, i, rock, none, -1);
            if (p >= 0 && p != i) return new int[]{i, p};
        }
        for (int i = 0; i < 16; i++) if (FittingStones.placeOn(shape, i, rock, none, -1) == i) return new int[]{i, i};
        return null;
    }

    /**
     * D502: whether {@code roll} has rock and, with its first stone set where the socket test sets it, an open cell in a row
     * that rock or that stone takes, where a bar of four across fits no way.
     */
    static boolean barRefusable(Roll roll) {
        if (roll.rock() == 0) return false;
        List<int[]> first = firstShows(roll);
        int[] set = firstSet(first, roll.rock());
        if (set == null) return false;
        int[] cover = new int[16];
        Arrays.fill(cover, -1);
        int[] cells = filled(first, set[1]);
        if (cells == null) return false;
        for (int c : cells) cover[c] = 0;
        List<int[]> bar = List.of(new int[]{0, 0}, new int[]{0, 1}, new int[]{0, 2}, new int[]{0, 3});
        for (int i = 0; i < 16; i++) {
            boolean rowTaken = false;
            for (int c = 0; c < 4; c++) rowTaken |= roll.isRock(i / 4 * 4 + c) || cover[i / 4 * 4 + c] >= 0;
            if (!roll.isRock(i) && cover[i] < 0 && rowTaken && FittingStones.placeOn(bar, i, roll.rock(), cover, -1) < 0) return true;
        }
        return false;
    }

    static int[] filled(List<int[]> shape, int at) {
        int[] f = shape.get(0), out = new int[shape.size()];
        for (int k = 0; k < shape.size(); k++) {
            int r = at / 4 + shape.get(k)[0] - f[0], c = at % 4 + shape.get(k)[1] - f[1];
            if (r < 0 || r > 3 || c < 0 || c > 3) return null;
            out[k] = r * 4 + c;
        }
        return out;
    }

    /** An exact cover of the open cells by every stone, each at any of its four turns: whether one exists (the dry run's proof). */
    static boolean solvable(Roll roll) {
        List<List<List<int[]>>> turns = new ArrayList<>();
        for (List<int[]> s : roll.shapes()) {
            List<List<int[]>> t = new ArrayList<>();
            List<int[]> x = s;
            for (int q = 0; q < 4; q++) {
                List<int[]> y = x;
                if (t.stream().noneMatch(o -> same(o, y))) t.add(x);
                x = FittingStones.turned(x);
            }
            turns.add(t);
        }
        return cover(roll, turns, new boolean[turns.size()], roll.rock());
    }

    private static boolean cover(Roll roll, List<List<List<int[]>>> turns, boolean[] used, int full) {
        int first = -1;
        for (int i = 0; i < 16 && first < 0; i++) if ((full >> i & 1) == 0) first = i;
        if (first < 0) {
            for (boolean u : used) if (!u) return false;
            return true;
        }
        for (int j = 0; j < turns.size(); j++) {
            if (used[j]) continue;
            for (List<int[]> s : turns.get(j)) {
                // every cell before the first empty one is full, so the stone's first cell must go on it
                int[] cells = filled(s, first);
                if (cells == null) continue;
                int mask = 0;
                boolean ok = true;
                for (int c : cells) {
                    ok &= (full >> c & 1) == 0;
                    mask |= 1 << c;
                }
                if (!ok) continue;
                used[j] = true;
                if (cover(roll, turns, used, full | mask)) return true;
                used[j] = false;
            }
        }
        return false;
    }

    // ---- the roll ----------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void every_roll_cuts_the_socket_into_three_to_six_cell_stones_that_fill_it_and_can_be_solved_in_two_thousand_seeds(GameTestHelper h) {
        check(FittingStones.SIZE == 4 && FittingStones.MOST_ROCK == 3 && FittingStones.FEWEST_CELLS == 3 && FittingStones.MOST_CELLS == 6
                        && FittingStones.FEWEST_STONES == 3 && FittingStones.MOST_STONES == 4 && FittingStones.ROLL_TRIES == 400,
                "the roll's numbers are not the page's (D425: a 4 by 4 socket, 0 to 3 rock, stones of 3 to 6 cells, 3 or 4 stones, 400 tries)");
        check(FittingStones.roll(1L, 2) == null && FittingStones.roll(1L, 5) == null, "a room of two or five stones has a roll");
        Map<Integer, Integer> fixed = new HashMap<>();
        int[] rocks = new int[4];
        for (int stones = 3; stones <= 4; stones++) {
            for (int i = 0; i < 2000; i++) {
                long seed = i * 0x9E3779B97F4A7C15L + 31;
                Roll roll = FittingStones.roll(seed, stones);
                String at = stones + " stones, seed " + seed + ": ";
                check(roll != null && roll.shapes().size() == stones && roll.at().length == stones && roll.turns().length == stones, at + "the roll has the wrong count");
                int rock = Integer.bitCount(roll.rock());
                check(rock <= 3, at + rock + " cells of rock");
                rocks[rock]++;
                if (roll.fixed()) fixed.merge(stones, 1, Integer::sum);
                // the stones' answers partition the open cells, each in one piece of 3 to 6 cells, its first cell on its answer's tile
                int full = roll.rock();
                boolean anyTurned = false;
                for (int j = 0; j < stones; j++) {
                    List<int[]> s = roll.shapes().get(j);
                    check(s.size() >= 3 && s.size() <= 6, at + "stone " + j + " has " + s.size() + " cells");
                    check(same(s, FittingStones.normal(s)), at + "stone " + j + "'s shape is not in reading order from 0");
                    int[] cells = filled(s, roll.at()[j]);
                    check(cells != null && cells[0] == roll.at()[j], at + "stone " + j + " leaves the socket at its answer");
                    int mask = 0;
                    for (int c : cells) {
                        check((full >> c & 1) == 0, at + "stone " + j + " overlaps rock or a stone at cell " + c);
                        mask |= 1 << c;
                    }
                    // in one piece: every cell reached from the first through cells of the stone
                    int seen = 1 << cells[0], grow = seen;
                    while (grow != 0) {
                        int next = 0;
                        for (int c = 0; c < 16; c++) {
                            if ((grow >> c & 1) == 0) continue;
                            for (int n : new int[]{c - 4, c + 4, c % 4 != 0 ? c - 1 : -1, c % 4 != 3 ? c + 1 : -1}) {
                                if (n >= 0 && n < 16 && (mask >> n & 1) != 0 && (seen >> n & 1) == 0) next |= 1 << n;
                            }
                        }
                        seen |= next;
                        grow = next;
                    }
                    check(seen == mask, at + "stone " + j + " is in more than one piece");
                    full |= mask;
                    check(roll.turns()[j] >= 0 && roll.turns()[j] < 4, at + "stone " + j + " lies " + roll.turns()[j] + " quarters turned");
                    anyTurned |= roll.turns()[j] != 0;
                }
                check(full == 0xFFFF, at + "the stones leave cells open: " + Integer.toBinaryString(full));
                check(anyTurned, at + "every stone lies at its answer's turn");
                // the proof: from the start, an exact cover by every stone at some turn
                check(solvable(roll), at + "no way fills the socket");
                Roll again = FittingStones.roll(seed, stones);
                check(again.rock() == roll.rock() && Arrays.equals(again.at(), roll.at()) && Arrays.equals(again.turns(), roll.turns()), at + "the roll is not the same twice");
            }
        }
        for (int k = 0; k < 4; k++) check(rocks[k] > 0, "in 4,000 rolls no socket had " + k + " cells of rock: " + Arrays.toString(rocks));
        check(fixed.getOrDefault(4, 0) < 20 && fixed.getOrDefault(3, 0) < 200, "the fixed cut was taken too often: " + fixed);
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public void a_stones_cells_as_one_faces_a_wall_turn_as_the_pages_and_its_bits_round_trip_for_every_wall(GameTestHelper h) {
        SplittableRandom rng = new SplittableRandom(7);
        for (Direction wall : Direction.Plane.HORIZONTAL) {
            for (int n = 0; n < 300; n++) {
                int bits = rng.nextInt(1, 1 << 16);
                for (int t = 0; t < 4; t++) {
                    List<int[]> now = rc(PuzzlePieceBlock.socketCells(bits, t, wall)), next = rc(PuzzlePieceBlock.socketCells(bits, t + 1, wall));
                    check(same(next, FittingStones.turned(now)), wall + ", bits " + bits + ", turn " + t + ": a quarter turn shows " + text(next) + ", not " + text(FittingStones.turned(now)));
                    check(same(now, FittingStones.normal(now)) && now.size() == Integer.bitCount(bits), wall + ": the cells are not in reading order from 0");
                }
                // the bits for what it shows give back what it shows
                List<int[]> shows = rc(PuzzlePieceBlock.socketCells(bits, 0, wall));
                check(same(rc(PuzzlePieceBlock.socketCells(PuzzlePieceBlock.bitsFor(shows, wall), 0, wall)), shows), wall + ", bits " + bits + ": the round trip fails");
            }
        }
        // a hand-checked case: an L lying with its long arm along the north edge (bits 0, 1, 2 and 4), the player facing the
        // wall to the north sees it as it lies; facing the wall to the south, turned half round
        int l = 0b10111;
        check(same(rc(PuzzlePieceBlock.socketCells(l, 0, Direction.NORTH)), List.of(new int[]{0, 0}, new int[]{0, 1}, new int[]{0, 2}, new int[]{1, 0})),
                "the L facing north shows " + text(rc(PuzzlePieceBlock.socketCells(l, 0, Direction.NORTH))));
        check(same(rc(PuzzlePieceBlock.socketCells(l, 0, Direction.SOUTH)), List.of(new int[]{0, 2}, new int[]{1, 0}, new int[]{1, 1}, new int[]{1, 2})),
                "the L facing south shows " + text(rc(PuzzlePieceBlock.socketCells(l, 0, Direction.SOUTH))));
        // its first cell: the corner of the long arm facing north; facing south, the short arm's end (bit 4), now top right
        check(PuzzlePieceBlock.socketCells(l, 0, Direction.NORTH).get(0)[2] == 0 && PuzzlePieceBlock.socketCells(l, 0, Direction.SOUTH).get(0)[2] == 4,
                "the L's first cell is bit " + PuzzlePieceBlock.socketCells(l, 0, Direction.NORTH).get(0)[2] + " facing north and "
                        + PuzzlePieceBlock.socketCells(l, 0, Direction.SOUTH).get(0)[2] + " facing south, not 0 and 4");
        // the page's rule for a hand on a cell: the first cell there if it fits, else the next
        int[] none = new int[16];
        Arrays.fill(none, -1);
        List<int[]> bar = List.of(new int[]{0, 0}, new int[]{0, 1}, new int[]{0, 2});
        check(FittingStones.placeOn(bar, 0, 0, none, -1) == 0, "a bar on cell 0 does not sit with its first cell there");
        check(FittingStones.placeOn(bar, 3, 0, none, -1) == 1, "a bar on cell 3 does not sit with its last cell there");
        check(FittingStones.placeOn(bar, 2, 1 << 1, none, -1) == -1, "a bar sits over rock");
        int[] taken = none.clone();
        taken[5] = 0;
        check(FittingStones.placeOn(bar, 6, 0, taken, 1) == -1 && FittingStones.placeOn(bar, 4, 0, taken, 1) == -1, "a bar sits over another stone");
        check(FittingStones.placeOn(bar, 2, 0, taken, 1) == 1, "a bar on cell 2 beside another stone's row does not sit by its middle cell");
        check(FittingStones.placeOn(bar, 4, 0, taken, 0) == 4, "a stone's own cells keep it out");
        h.succeed();
    }

    // ---- hands -------------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 500)
    public void a_hand_lifts_a_stone_turns_it_in_the_hand_starting_its_ten_seconds_again_and_a_sneaking_hand_sets_it_down(GameTestHelper h) {
        Fit f = new Fit(h);
        BossAltarGameTests.Listening a = f.player(GameType.SURVIVAL), b = f.player(GameType.SURVIVAL);
        ServerPlayer creative = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        f.players.add(creative);
        f.stand(creative, 10.5, 8.5);
        check(PuzzlePieceBlock.LIFT_FOR_TICKS == 200, "a lift lasts " + PuzzlePieceBlock.LIFT_FOR_TICKS + " ticks, not 10 s (D278)");
        BlockPos s0 = f.sill[0], s1 = f.sill[1];
        int[] t0 = new int[1];
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    // the room's first look: every stone cut for the roll, lying, cut for the socket's wall
                    Roll roll = f.roll();
                    for (int k = 0; k < 4; k++) {
                        BlockPos s = f.sill[k];
                        check(f.be(s).roll() == TurningPlinthBlockEntity.rollOf(f.r.seed()) && f.socket(s) == Socket.NONE && f.be(s).wall() == WALL,
                                "the stone at " + s + " was not set for the roll");
                        check(f.be(s).cells() == PuzzlePieceBlock.bitsFor(roll.shapes().get(k), WALL) && f.turn(s) == roll.turns()[k],
                                "the stone at " + s + " has cells " + f.be(s).cells() + " at turn " + f.turn(s) + ", not stone " + k + "'s");
                    }
                    // a creative player's hand passes by (they build against it)
                    f.hand(creative, s0);
                    check(!f.lifted(s0), "a creative player lifted a stone");
                    // a hand lifts it; a second hand on it turns it a quarter and keeps it lifted
                    f.hand(a, s0);
                    check(f.lifted(s0) && PuzzlePieceBlock.held(f.r.level, a) != null, "a hand did not lift the stone");
                    t0[0] = f.turn(s0);
                    f.hand(a, s0);
                    check(f.turn(s0) == ((t0[0] + 1) & 3) && f.lifted(s0), "a hand on the held stone turned it to " + f.turn(s0) + " from " + t0[0]);
                    // another player's hand: someone else holds it; the holder's hand on another stone: they hold one already
                    f.hand(b, s0);
                    check(key(b).equals(PIECE + "other") && f.turn(s0) == ((t0[0] + 1) & 3), "another player's hand on a held stone heard " + key(b));
                    f.hand(a, s1);
                    check(key(a).equals(WORDS + "holding") && !f.lifted(s1), "a hand on a second stone heard " + key(a));
                })
                .thenExecuteAfter(150, () -> {
                    // a turn 150 ticks in starts the ten seconds again
                    check(f.lifted(s0), "the lift ended before ten seconds");
                    f.hand(a, s0);
                    check(f.turn(s0) == ((t0[0] + 2) & 3), "the second turn did not turn it");
                })
                .thenExecuteAfter(80, () -> check(f.lifted(s0), "the lift ended ten seconds after the lift, though a turn started them again"))
                .thenExecuteAfter(PuzzlePieceBlock.LIFT_FOR_TICKS - 80 + 2, () -> {
                    check(!f.lifted(s0), "the lift did not end ten seconds after the last turn");
                    // a sneaking hand holding a block sets a held stone down where it lies, and places no block
                    f.hand(a, s1);
                    check(f.lifted(s1), "a hand did not lift the second stone");
                    int turn = f.turn(s1);
                    a.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COBBLESTONE, 4));
                    a.setShiftKeyDown(true);
                    f.hand(a, s1);
                    a.setShiftKeyDown(false);
                    check(!f.lifted(s1) && f.turn(s1) == turn && f.stone(s1), "a sneaking hand did not set the stone down where it lies");
                    // (the test world's land may drop gravel into the box: only cobblestone, the hand's block, counts)
                    check(a.getMainHandItem().getCount() == 4 && !h.getBlockState(s1.above()).is(Blocks.COBBLESTONE), "a sneaking hand placed its block");
                    f.intact(4, "at the end");
                    f.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_hand_on_a_socket_tile_sets_the_stone_where_it_fits_against_the_wall_and_a_refusal_glows_red_then_pale(GameTestHelper h) {
        Fit f = new Fit(h);
        BossAltarGameTests.Listening a = f.player(GameType.SURVIVAL);
        int[] state = new int[4]; // the cell clicked, the cell taken, the refused cell, the rock cell
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    // a socket with rock, from returns until one has some, and where, with the first stone set as this test
                    // sets it, an open cell lies in a row rock or that stone takes, so a bar of four across fits there no way
                    // (D502; at most 64)
                    for (int n = 0; n < 64 && !barRefusable(f.roll()); n++) CopySeals.bossReturned(f.r.level, f.r.copy.id());
                    check(barRefusable(f.roll()), "64 returns rolled no socket with rock and a cell that refuses a bar of four");
                })
                .thenExecuteAfter(REST, () -> {
                    Roll roll = f.roll();
                    for (int i = 0; i < 16; i++) {
                        MarkedTileBlock.Light want = roll.isRock(i) ? MarkedTileBlock.Light.DIM : MarkedTileBlock.Light.HALF;
                        check(f.tile(i) == want, "at the start cell " + i + " is " + f.tile(i) + ", not " + want);
                    }
                    // a hand on an open tile with nothing held
                    int open = 0;
                    while (roll.isRock(open)) open++;
                    f.tileHand(a, open);
                    check(key(a).equals(WORDS + "lift"), "a hand on the socket with nothing held heard " + key(a));
                    // rock refuses, red
                    int rock = Integer.numberOfTrailingZeros(roll.rock());
                    f.hand(a, f.sill[0]);
                    f.tileHand(a, rock);
                    check(key(a).equals(WORDS + "rock") && f.tile(rock) == MarkedTileBlock.Light.WRONG && f.lifted(f.sill[0]), "a hand on rock heard " + key(a) + ", the tile " + f.tile(rock));
                    state[3] = rock;
                    // a cell where the stone's first cell does not fit but another of its cells does: it sits over that cell
                    List<int[]> shape = f.shows(f.sill[0]);
                    check(text(shape).equals(text(firstShows(roll))), "the first stone shows " + text(shape) + ", not the roll's " + text(firstShows(roll)));
                    int[] set = firstSet(shape, roll.rock());
                    check(set != null, "the stone fits nowhere in an empty socket: " + text(shape));
                    int cell = set[0], at = set[1];
                    state[0] = cell;
                    state[1] = at;
                    // its spot filled by a block: "That spot is blocked.", still held
                    f.r.level.setBlock(f.r.abs(f.fronts[at]), Blocks.COBBLESTONE.defaultBlockState(), 2);
                    f.tileHand(a, cell);
                    check(key(a).equals(PIECE + "blocked") && f.lifted(f.sill[0]), "a hand where the stone's spot is blocked heard " + key(a));
                    f.r.level.setBlock(f.r.abs(f.fronts[at]), Blocks.AIR.defaultBlockState(), 2);
                    f.tileHand(a, cell);
                    check(f.stone(f.fronts[at]) && !f.stone(f.sill[0]) && f.socket(f.fronts[at]) == Socket.SOUTH && !f.lifted(f.fronts[at]),
                            "the stone was not set with its first cell on cell " + at + " for a hand on cell " + cell);
                    // standing against the wall: its shape a slab against the tile
                    AABB box = h.getBlockState(f.fronts[at]).getShape(f.r.level, f.r.abs(f.fronts[at])).bounds();
                    check(box.minZ > 0.7 && box.maxZ == 1.0 && box.maxY == 1.0 && box.minX == 0.0, "the set stone's shape is " + box);
                    int[] filled = filled(shape, at);
                    int[] cover = f.cover();
                    for (int i = 0; i < 16; i++) {
                        int cellNo = i;
                        boolean mine = Arrays.stream(filled).anyMatch(c -> c == cellNo);
                        check((cover[i] >= 0) == mine, "cell " + i + " is covered " + (cover[i] >= 0) + ", not " + mine);
                    }
                    // while it flies the tiles stay pale
                    for (int c : filled) check(f.tile(c) == MarkedTileBlock.Light.HALF, "cell " + c + " lit before the stone landed");
                })
                .thenExecuteAfter(REST, () -> {
                    int[] filled = filled(f.shows(f.fronts[state[1]]), state[1]);
                    for (int c : filled) check(f.tile(c) == MarkedTileBlock.Light.LIT, "cell " + c + " under the landed stone is " + f.tile(c));
                    // the refused cell: the next stone cut (by the test) as a bar of four across, clicked on an open cell of a
                    // row holding rock or the first stone, where no way fits
                    Roll roll = f.roll();
                    f.hand(a, f.sill[1]);
                    PuzzlePieceBlock.setData(f.r.level, f.r.abs(f.sill[1]), 1, 0, PuzzlePieceBlock.bitsFor(List.of(new int[]{0, 0}, new int[]{0, 1}, new int[]{0, 2}, new int[]{0, 3}), WALL));
                    PuzzlePieceBlock.turnTo(f.r.level, f.r.abs(f.sill[1]), 0);
                    List<int[]> shape = f.shows(f.sill[1]);
                    check(shape.size() == 4 && shape.get(3)[0] == 0, "the bar does not lie across: " + text(shape));
                    int[] cover = f.cover();
                    int refused = -1;
                    for (int i = 0; i < 16 && refused < 0; i++) {
                        boolean rowTaken = false;
                        for (int c = 0; c < 4; c++) rowTaken |= roll.isRock(i / 4 * 4 + c) || cover[i / 4 * 4 + c] >= 0;
                        if (!roll.isRock(i) && cover[i] < 0 && rowTaken) refused = i;
                    }
                    check(refused >= 0 && FittingStones.placeOn(shape, refused, roll.rock(), cover, -1) < 0, "no cell refuses the bar");
                    state[2] = refused;
                    f.tileHand(a, refused);
                    check(key(a).equals(WORDS + "wont") && f.tile(refused) == MarkedTileBlock.Light.WRONG && f.lifted(f.sill[1]),
                            "a hand where the stone fits no way heard " + key(a) + ", the tile " + f.tile(refused));
                    // a hand on a tile the first stone fills takes it out, home to the sill, lying
                    f.tileHand(a, filled[filled.length - 1]);
                    check(f.stone(f.sill[0]) && !f.stone(f.fronts[state[1]]) && f.socket(f.sill[0]) == Socket.NONE && !f.lifted(f.sill[0]),
                            "a hand on a filled tile did not take the stone out home");
                    check(f.lifted(f.sill[1]), "taking a stone out dropped the stone held");
                    check(f.tile(state[2]) == MarkedTileBlock.Light.WRONG, "a look ended the refused tile's red early");
                })
                .thenExecuteAfter(MarkedTileBlock.WRONG_TICKS + 4, () -> {
                    // the red has gone: the refused and rock tiles are pale and dim again, and the stone's cells pale
                    Roll roll = f.roll();
                    check(f.tile(state[2]) == MarkedTileBlock.Light.HALF, "the refused tile is " + f.tile(state[2]) + " after its second");
                    check(f.tile(state[3]) == MarkedTileBlock.Light.DIM, "the rock tile is " + f.tile(state[3]) + " after its second");
                    for (int i = 0; i < 16; i++) if (!roll.isRock(i)) check(f.tile(i) == MarkedTileBlock.Light.HALF, "cell " + i + " is " + f.tile(i) + " with the socket empty");
                    // set it again and take it out by a hand on the stone itself
                    PuzzlePieceBlock.setDown(f.r.level, f.r.abs(f.sill[1]));
                    f.hand(a, f.sill[0]);
                    f.tileHand(a, state[0]);
                    check(f.stone(f.fronts[state[1]]), "the stone was not set again");
                })
                .thenExecuteAfter(REST, () -> {
                    f.hand(a, f.fronts[state[1]]);
                    check(f.stone(f.sill[0]) && !f.stone(f.fronts[state[1]]), "a hand on the set stone did not take it out");
                    check(f.r.index.isSealed(f.r.copy.id()), "the puzzle was solved");
                    f.intact(4, "at the end");
                    f.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void every_open_cell_filled_after_a_hand_solves_once_and_then_every_hand_hears_it_and_nothing_moves(GameTestHelper h) {
        Fit f = new Fit(h);
        BossAltarGameTests.Listening a = f.player(GameType.SURVIVAL);
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    f.solve(a);
                    check(f.r.index.isSealed(f.r.copy.id()), "the socket solved before its stones landed");
                })
                .thenExecuteAfter(REST, () -> {
                    Roll roll = f.roll();
                    check(!f.r.index.isSealed(f.r.copy.id()) && f.r.index.seal(f.r.copy.id()).puzzleSolved(), "a full socket did not solve");
                    for (int i = 0; i < 16; i++) {
                        MarkedTileBlock.Light want = roll.isRock(i) ? MarkedTileBlock.Light.DIM : MarkedTileBlock.Light.SOLVED;
                        check(f.tile(i) == want, "solved, cell " + i + " is " + f.tile(i));
                    }
                    // every hand hears it is full, and nothing moves: a set stone, a filled tile
                    BlockPos set = f.fronts[roll.at()[0]];
                    f.hand(a, set);
                    check(key(a).equals(WORDS + "held") && f.stone(set) && f.socket(set) == Socket.SOUTH, "a hand on a set stone after the solve heard " + key(a));
                    a.said.clear();
                    f.tileHand(a, roll.at()[1]);
                    check(key(a).equals(WORDS + "held") && f.stone(f.fronts[roll.at()[1]]), "a hand on a filled tile after the solve heard " + key(a));
                    for (BlockPos s : f.sill) check(!f.stone(s), "a stone is left on the sill");
                    f.intact(4, "solved");
                    f.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_socket_filled_with_no_hand_since_the_roll_never_solves_until_a_hand_sets_a_stone(GameTestHelper h) {
        Fit f = new Fit(h);
        BossAltarGameTests.Listening a = f.player(GameType.SURVIVAL);
        int[] first = new int[1];
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    // the rule's own moves fill the socket at the answer (as a structure or staff could), with no hand
                    Roll roll = f.roll();
                    for (int k = 0; k < 4; k++) {
                        PuzzlePieceBlock.turnTo(f.r.level, f.r.abs(f.sill[k]), 0);
                        check(PuzzlePieceBlock.move(f.r.level, f.r.abs(f.sill[k]), f.r.abs(f.fronts[roll.at()[k]]), Socket.SOUTH), "the rule's move refused stone " + k);
                    }
                    first[0] = roll.at()[1];
                })
                .thenExecuteAfter(REST, () -> {
                    check(f.r.index.isSealed(f.r.copy.id()), "a socket filled with no hand since the roll solved");
                    int open = 0;
                    while (f.roll().isRock(open)) open++;
                    check(f.tile(open) == MarkedTileBlock.Light.LIT, "the filled socket's first open tile is " + f.tile(open));
                    // a hand takes the second stone out, home to its own spot (the first sill spot is free too), and sets it back
                    f.tileHand(a, first[0]);
                    check(f.stone(f.sill[1]) && !f.stone(f.sill[0]), "the stone did not come out to its home");
                })
                .thenExecuteAfter(REST, () -> {
                    f.hand(a, f.sill[1]);
                    f.tileHand(a, first[0]);
                })
                .thenExecuteAfter(REST, () -> {
                    check(!f.r.index.isSealed(f.r.copy.id()), "the socket filled by a hand did not solve");
                    f.intact(4, "at the end");
                    f.finish();
                })
                .thenSucceed();
    }

    // ---- the return --------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void the_return_sends_every_stone_home_lying_at_once_with_new_cells_and_turns_and_a_new_socket(GameTestHelper h) {
        Fit f = new Fit(h);
        int[] gravel = {-1};
        BossAltarGameTests.Listening a = f.player(GameType.SURVIVAL);
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    // two stones set in the socket, one moved to the free sill spot, one held
                    boolean[] used = new boolean[4];
                    f.place(a, f.sill[0], used);
                    f.place(a, f.sill[1], used);
                    f.hand(a, f.sill[3]);
                    f.hand(a, f.sill[4].below());
                    check(f.stone(f.sill[4]) && !f.stone(f.sill[3]), "the stone was not set on the free sill spot");
                })
                .thenExecuteAfter(REST, () -> {
                    f.hand(a, f.sill[2]);
                    check(f.lifted(f.sill[2]), "the stone was not lifted");
                    // gravel fallen into a free bottom-row socket spot (D428: the return clears it, nothing dropped)
                    for (int i = 12; i < 16; i++) {
                        if (!f.stone(f.fronts[i])) {
                            gravel[0] = i;
                            break;
                        }
                    }
                    check(gravel[0] >= 0, "every bottom-row socket spot holds a stone");
                    f.r.level.setBlock(f.r.abs(f.fronts[gravel[0]]), Blocks.GRAVEL.defaultBlockState(), 2);
                    CopySeals.bossReturned(f.r.level, f.r.copy.id());
                    Roll roll = f.roll();
                    for (int k = 0; k < 4; k++) {
                        BlockPos s = f.sill[k];
                        check(f.stone(s) && f.socket(s) == Socket.NONE && !f.lifted(s), "the return left the stone of " + s + " away from home or standing");
                        check(f.be(s).cells() == PuzzlePieceBlock.bitsFor(roll.shapes().get(k), WALL) && f.turn(s) == roll.turns()[k]
                                        && f.be(s).roll() == TurningPlinthBlockEntity.rollOf(f.r.seed()),
                                "the stone at " + s + " was not cut for the new roll");
                    }
                    for (BlockPos p : f.fronts) check(!f.stone(p), "the return left a stone in the socket");
                    check(h.getBlockState(f.fronts[gravel[0]]).isAir(), "the return left gravel in a socket spot: " + h.getBlockState(f.fronts[gravel[0]]));
                    check(f.r.newItems().stream().noneMatch(e -> e.getItem().is(Items.GRAVEL) || e.getItem().is(Items.FLINT)), "the cleared gravel dropped an item");
                    for (int i = 0; i < 16; i++) {
                        MarkedTileBlock.Light want = roll.isRock(i) ? MarkedTileBlock.Light.DIM : MarkedTileBlock.Light.HALF;
                        check(f.tile(i) == want, "after the return cell " + i + " is " + f.tile(i) + ", not " + want);
                    }
                    check(f.r.index.isSealed(f.r.copy.id()), "the copy is not sealed after the return");
                    f.intact(4, "after the return");
                })
                .thenExecuteAfter(REST, () -> {
                    f.intact(4, "after the return's arcs");
                    f.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_stone_is_never_an_item_and_the_room_keeps_its_four_stones_through_every_path(GameTestHelper h) {
        Fit f = new Fit(h);
        BossAltarGameTests.Listening a = f.player(GameType.SURVIVAL), b = f.player(GameType.SURVIVAL);
        ServerPlayer staff = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        f.players.add(staff);
        f.stand(staff, 10.5, 8.5);
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    f.intact(4, "at the start");
                    // a held button: twenty hands in one tick (a lift, then nineteen turns)
                    for (int i = 0; i < 20; i++) f.hand(a, f.sill[0]);
                    check(f.lifted(f.sill[0]), "twenty hands left the stone down");
                    f.intact(4, "after twenty hands");
                    // two players set their stones over one cell in the same tick: one goes, the other stays held
                    f.hand(b, f.sill[1]);
                    Roll roll = f.roll();
                    int cell = -1;
                    int[] none = new int[16];
                    Arrays.fill(none, -1);
                    for (int i = 0; i < 16 && cell < 0; i++) {
                        if (FittingStones.placeOn(f.shows(f.sill[0]), i, roll.rock(), none, -1) >= 0 && FittingStones.placeOn(f.shows(f.sill[1]), i, roll.rock(), none, -1) >= 0) cell = i;
                    }
                    check(cell >= 0, "no cell takes both stones");
                    f.tileHand(a, cell);
                    f.tileHand(b, cell);
                    check(!f.stone(f.sill[0]) && f.lifted(f.sill[1]), "the race for one cell went wrong");
                    f.intact(4, "after the race");
                    // the return mid-arc, with a stone lifted
                    CopySeals.bossReturned(f.r.level, f.r.copy.id());
                    f.intact(4, "the return mid-arc");
                    for (int k = 0; k < 4; k++) check(f.stone(f.sill[k]) && !f.lifted(f.sill[k]), "the return left stone " + k + " away or lifted");
                    check(PuzzlePieceBlock.held(f.r.level, b) == null, "the return left a stone held");
                })
                .thenExecuteAfter(REST, () -> {
                    f.intact(4, "after the return's arcs");
                    // the catch-up: every stone behind the roll, all set in the socket
                    f.solve(a);
                })
                .thenExecuteAfter(REST, () -> {
                    CompoundTag behind = new CompoundTag();
                    behind.putInt("roll", 7);
                    for (BlockPos p : f.everyStone()) f.be(p).load(behind);
                })
                .thenExecuteAfter(PuzzlePieceBlockEntity.CATCH_UP_TICKS + 2, () -> {
                    f.intact(4, "after the catch-up");
                    for (int k = 0; k < 4; k++) check(f.stone(f.sill[k]) && f.socket(f.sill[k]) == Socket.NONE, "the catch-up did not bring stone " + k + " home");
                    // staff break a stone in creative: it is gone, and no inventory or floor gains it
                    check(staff.gameMode.destroyBlock(f.r.abs(f.sill[2])), "a creative player could not break a stone");
                    f.intact(3, "after the creative break");
                    f.finish();
                })
                .thenSucceed();
    }

    // ---- rooms that stand still --------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200, batch = "dbl_fitting_far")
    public void a_room_not_all_loaded_is_left_alone_and_nothing_loads_its_chunks(GameTestHelper h) {
        // a sill spot far to the west, in land that is not loaded (its own batch: nothing runs beside it)
        BlockPos far = h.absolutePos(new BlockPos(5, 2, 5)).offset(-480, 0, 0);
        int fx = far.getX() >> 4, fz = far.getZ() >> 4;
        check(!h.getLevel().hasChunk(fx, fz), "the far chunk was already loaded; the test proves nothing");
        BlockPos top = h.absolutePos(new BlockPos(23, 9, 23));
        BoundingBox wide = new BoundingBox(far.getX() - 1, h.absolutePos(BlockPos.ZERO).getY(), h.absolutePos(BlockPos.ZERO).getZ(), top.getX(), top.getY(), top.getZ());
        Fit f = new Fit(h, false, 4, 16, wide, far);
        BossAltarGameTests.Listening a = f.player(GameType.SURVIVAL);
        h.startSequence()
                .thenExecuteAfter(PuzzlePieceBlockEntity.CATCH_UP_TICKS + 2, () -> {
                    check(FittingStones.Room.read(f.r.level, f.r.copy) == null, "the rule read a room not all loaded");
                    for (int i = 0; i < 16; i++) check(f.tile(i) == MarkedTileBlock.Light.DIM, "a tile of a room not all loaded was lit");
                    for (int k = 0; k < 4; k++) check(f.be(f.sill[k]).roll() == 0 && f.be(f.sill[k]).cells() == 0, "a stone of a room not all loaded was cut");
                    f.hand(a, f.sill[0]);
                    check(!f.lifted(f.sill[0]), "a stone of a room not all loaded was lifted");
                    CopySeals.bossReturned(f.r.level, f.r.copy.id());
                    check(!f.r.level.hasChunk(fx, fz), "the return loaded the far chunk");
                })
                .thenExecuteAfter(PuzzlePieceBlockEntity.CATCH_UP_TICKS * 2, () -> {
                    for (int k = 0; k < 4; k++) check(f.be(f.sill[k]).roll() == 0, "a stone of a room not all loaded caught up");
                    check(!f.r.level.hasChunk(fx, fz), "the far chunk was loaded");
                    f.intact(4, "at the end");
                    f.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public void an_arena_copy_and_a_room_the_rule_cannot_read_stand_still(GameTestHelper h) {
        Fit arena = new Fit(h, true, 4, 16, CopySealGameTests.wholeBox(h));
        BossAltarGameTests.Listening a = arena.player(GameType.SURVIVAL);
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    arena.hand(a, arena.sill[0]);
                    arena.tileHand(a, 0);
                    CopySeals.bossReturned(arena.r.level, arena.r.copy.id());
                    check(!arena.lifted(arena.sill[0]) && arena.be(arena.sill[0]).cells() == 0 && arena.be(arena.sill[0]).roll() == 0, "an arena copy's stone moved or was cut");
                    for (int i = 0; i < 16; i++) check(arena.tile(i) == MarkedTileBlock.Light.DIM, "an arena copy's tile was lit");
                    arena.finish();
                })
                .thenExecuteAfter(1, () -> {
                    // fifteen tiles: the rule cannot read the socket
                    Fit short15 = new Fit(h, false, 4, 15, CopySealGameTests.wholeBox(h));
                    check(!FittingStones.Room.read(short15.r.level, short15.r.copy).valid(), "a socket of fifteen tiles was read");
                    short15.hand(a, short15.sill[0]);
                    check(!short15.lifted(short15.sill[0]), "a stone of a socket of fifteen tiles was lifted");
                    short15.finish();
                })
                .thenExecuteAfter(1, () -> {
                    // two stones: no roll
                    Fit two = new Fit(h, false, 2, 16, CopySealGameTests.wholeBox(h));
                    check(!FittingStones.Room.read(two.r.level, two.r.copy).valid(), "a room of two stones was read");
                    two.hand(a, two.sill[0]);
                    check(!two.lifted(two.sill[0]), "a stone of a room of two stones was lifted");
                    two.finish();
                })
                .thenExecuteAfter(1, () -> {
                    // a socket whose tiles do not stand as one faces them (the first two swapped)
                    Fit swapped = new Fit(h, false, 4, 16, CopySealGameTests.wholeBox(h));
                    BlockPos t0 = swapped.tiles[0];
                    swapped.tiles[0] = swapped.tiles[1];
                    swapped.tiles[1] = t0;
                    swapped.r.index.remove(swapped.r.copy.id());
                    List<BlockPos> spots = new ArrayList<>(List.of(swapped.sill));
                    spots.addAll(List.of(swapped.tiles));
                    spots.addAll(List.of(swapped.fronts));
                    TurningPlinthGameTests.Room r2 = new TurningPlinthGameTests.Room(h, FittingStones.ID, false, CopySealGameTests.wholeBox(h), spots);
                    check(!FittingStones.Room.read(r2.level, r2.copy).valid(), "a socket whose tiles are out of order was read");
                    r2.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public void a_set_stone_stands_against_its_wall_turns_with_a_structure_and_keeps_its_wall_when_saved(GameTestHelper h) {
        BlockState cut = PuzzlePieceGameTests.piece(DungeonBlocks.PUZZLE_PIECE.get(), Kind.CUT);
        check(cut.getValue(PuzzlePieceBlock.SOCKET) == Socket.NONE, "a cut stone stands in a socket by default");
        BlockState set = cut.setValue(PuzzlePieceBlock.SOCKET, Socket.NORTH);
        check(set.rotate(Rotation.CLOCKWISE_90).getValue(PuzzlePieceBlock.SOCKET) == Socket.EAST && set.rotate(Rotation.CLOCKWISE_180).getValue(PuzzlePieceBlock.SOCKET) == Socket.SOUTH
                        && cut.rotate(Rotation.CLOCKWISE_90).getValue(PuzzlePieceBlock.SOCKET) == Socket.NONE,
                "a turned structure does not turn a set stone's wall");
        for (Socket s : Socket.values()) {
            if (s == Socket.NONE) continue;
            AABB box = cut.setValue(PuzzlePieceBlock.SOCKET, s).getShape(h.getLevel(), BlockPos.ZERO).bounds();
            Direction w = s.wall();
            double depth = w.getAxis() == Direction.Axis.X ? box.getXsize() : box.getZsize();
            boolean against = switch (w) {
                case NORTH -> box.minZ == 0;
                case SOUTH -> box.maxZ == 1;
                case WEST -> box.minX == 0;
                default -> box.maxX == 1;
            };
            check(against && Math.abs(depth - PuzzlePieceBlock.SOCKET_DEPTH / 16) < 1e-6 && box.getYsize() == 1, s + ": the shape is " + box);
            check(Socket.of(w) == s, "Socket.of(" + w + ") is not " + s);
        }
        check(Socket.of(Direction.UP) == Socket.NONE && Socket.of(null) == Socket.NONE, "a socket against the floor");
        // the wall it is cut for is saved with it and sent to the clients
        for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        BlockPos p = new BlockPos(5, 2, 5);
        h.setBlock(p, cut);
        BlockPos a = h.absolutePos(p);
        check(PuzzlePieceBlock.setWall(h.getLevel(), a, Direction.WEST) && PuzzlePieceBlock.setData(h.getLevel(), a, 1, 0, 0b10111), "the stone took no wall or cells");
        PuzzlePieceBlockEntity be = (PuzzlePieceBlockEntity) h.getLevel().getBlockEntity(a);
        CompoundTag saved = be.saveWithoutMetadata(), sent = be.getUpdateTag();
        PuzzlePieceBlockEntity copy = new PuzzlePieceBlockEntity(a, cut);
        copy.load(saved);
        PuzzlePieceBlockEntity client = new PuzzlePieceBlockEntity(a, cut);
        client.load(sent);
        check(copy.wall() == Direction.WEST && copy.cells() == 0b10111 && client.wall() == Direction.WEST, "the wall was not kept: " + copy.wall() + ", " + client.wall());
        PuzzlePieceBlock.setWall(h.getLevel(), a, Direction.UP);
        check(be.wall() == null, "a stone was cut for the floor");
        h.setBlock(p, Blocks.AIR);
        h.succeed();
    }

    // ---- the dev room ------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void the_fitting_stones_room_registers_its_stones_and_socket_and_is_solved_by_hand(GameTestHelper h) {
        PuzzleTestRoomGameTests.Built b = new PuzzleTestRoomGameTests.Built(h, new BlockPos(12, 2, 22), Direction.NORTH, "dbl_dev puzzle fitting_stones");
        b.registered(FittingStones.ID, 37);
        List<BlockPos> s = b.spots();
        for (int i = 0; i < 4; i++) {
            BlockState st = b.at(s.get(i));
            check(st.getBlock() instanceof PuzzlePieceBlock && st.getValue(PuzzlePieceBlock.KIND) == Kind.CUT, "spot " + i + " is no cut stone: " + st);
        }
        check(b.at(s.get(4)).isAir(), "spot 4 is not the free sill spot");
        for (int i = 5; i < 21; i++) {
            BlockState t = b.at(s.get(i));
            check(t.getBlock() instanceof MarkedTileBlock && t.getValue(MarkedTileBlock.FACING) == Direction.SOUTH, "spot " + i + " is no socket tile facing the caller: " + t);
            check(s.get(i + 16).equals(s.get(i).south()) && b.at(s.get(i + 16)).isAir(), "spot " + (i + 16) + " is not the space in front of tile " + (i - 5));
        }
        FittingStones.Room room = FittingStones.Room.read(b.level, b.copy);
        check(room != null && room.valid() && room.stones().size() == 4 && room.sill().size() == 5 && room.wall() == Direction.NORTH, "the rule cannot read the room");
        // the first tile on the caller's top left (west, looking north), the fourth on the right
        check(room.tiles().get(0).getX() < room.tiles().get(3).getX() && room.tiles().get(0).getY() > room.tiles().get(12).getY(), "the socket does not read from the top left");
        ServerPlayer p = b.playerBy(s.get(4));
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    Roll roll = FittingStones.roll(b.seal().seed(), 4);
                    boolean[] used = new boolean[4];
                    for (int i = 0; i < 4; i++) {
                        BlockPos st = s.get(i);
                        PuzzlePieceBlockEntity be = (PuzzlePieceBlockEntity) b.level.getBlockEntity(st);
                        List<int[]> base = rc(PuzzlePieceBlock.socketCells(be.cells(), 0, Direction.NORTH));
                        int j = -1;
                        for (int k = 0; k < 4 && j < 0; k++) if (!used[k] && same(base, roll.shapes().get(k))) j = k;
                        check(j >= 0, "the room's stone " + i + " has no answer's shape");
                        used[j] = true;
                        b.hand(p, st);
                        for (int t = (4 - b.at(st).getValue(PuzzlePieceBlock.TURN)) & 3; t > 0; t--) b.hand(p, st);
                        b.hand(p, s.get(5 + roll.at()[j]));
                        check(b.at(s.get(21 + roll.at()[j])).getBlock() instanceof PuzzlePieceBlock, "the room's stone " + i + " was not set");
                    }
                })
                .thenExecuteAfter(REST, () -> {
                    check(b.seal().puzzleSolved() && !b.index.isSealed(b.copy.id()), "the room's full socket did not solve");
                    b.clearAndCheck(Map.of());
                    b.finish();
                })
                .thenSucceed();
    }
}
