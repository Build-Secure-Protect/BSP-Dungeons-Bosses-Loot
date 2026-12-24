package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.DungeonBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Light;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Notch;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Ways;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.RailYard;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.RailYard.Roll;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.RailYard.Yard;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * The rail yard (DBL-2f5; D409 to D415): every roll of the page's yard has a way (2,000 seeds) and needs two levers or
 * more; the rule reads the yard from its rails (switches over floor tiles, bays where the rails end, the cart's left way
 * first) and sets each switch's shape from the levers at rest; a hand on the cart sends it down the switches, it waits in
 * its bay and is taken back; only the gate's bay solves, another lights its gate tile red and tells the sender; hands
 * while it runs hear so, and every hand once solved; the cart takes no rider and no blow, is kept one and at the start;
 * arena yards stand still with no cart; the return ends a run, throws the levers left and rolls anew; a yard not all
 * loaded shows nothing and makes no cart, and a lever loaded later catches up; the dev room is built and solved by hand.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class RailYardGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final String WORDS = "message.bsp_dungeons_bosses_loot.rail.";

    /** The page's bay for the switches at {@code s} (carPD's {@code bay}). */
    static int pageBay(int s) {
        int i = 0;
        while (i < 7) i = 2 * i + 1 + ((s >> i) & 1);
        return i - 7;
    }

    /** The page's yard ({@link RailYards}) laid in the test's box, levers on the floor, the gate in the air behind the bays. */
    static final class TestYard {
        final GameTestHelper h;
        final TurningPlinthGameTests.Room r;
        final List<RailYards.Rail> layout = RailYards.seven();
        final List<BlockPos> rails = new ArrayList<>();
        final BlockPos start;
        final BlockPos[] switches = new BlockPos[7], bays = new BlockPos[8], levers = new BlockPos[4], gate = new BlockPos[8];

        static BlockPos rel(int x, int y, int z) {
            return new BlockPos(x + 8, y, z - 1);
        }

        TestYard(GameTestHelper h, boolean arena, BoundingBox box, BlockPos... absolute) {
            this.h = h;
            List<BlockPos> spots = new ArrayList<>();
            for (RailYards.Rail rail : layout) rails.add(rel(rail.x(), 2, rail.z()));
            spots.addAll(rails);
            for (RailYards.Rail rail : layout) if (rail.isSwitch()) spots.add(rel(rail.x(), 1, rail.z()));
            for (RailYards.Rail rail : layout) if (!rail.isSwitch()) spots.add(rel(rail.x(), 1, rail.z()));
            for (int k = 0; k < 4; k++) spots.add(levers[k] = rel(6 - k, 2, 4));
            for (int b = 0; b < 8; b++) spots.add(gate[b] = rel(RailYards.BAYS_X[b], 3, RailYards.BAY_Z + 1));
            for (int i = 0; i < 7; i++) switches[i] = rel(RailYards.SWITCHES[i][0], 2, RailYards.SWITCHES[i][1]);
            for (int b = 0; b < 8; b++) bays[b] = rel(RailYards.BAYS_X[b], 2, RailYards.BAY_Z);
            start = rails.get(0);
            r = new TurningPlinthGameTests.Room(h, RailYard.ID, arena, box, spots, absolute);
            for (RailYards.Rail rail : layout) if (rail.isSwitch()) h.setBlock(rel(rail.x(), 1, rail.z()), floorTile());
            // set twice, as the dev room does: the second time, in its own shape, nothing reshapes it
            for (int i = 0; i < layout.size(); i++) h.setBlock(rails.get(i), rail(layout.get(i).shape()));
            for (int i = 0; i < layout.size(); i++) r.level.setBlock(r.abs(rails.get(i)), rail(layout.get(i).shape()), 2);
            for (BlockPos l : levers) h.setBlock(l, PuzzleLeverGameTests.floorLever(Ways.TWO, Notch.LEFT));
            for (BlockPos g : gate) h.setBlock(g, DungeonBlocks.MARKED_TILE.get().defaultBlockState().setValue(MarkedTileBlock.FACING, Direction.NORTH));
        }

        TestYard(GameTestHelper h, boolean arena) {
            this(h, arena, CopySealGameTests.wholeBox(h));
        }

        static BlockState floorTile() {
            return DungeonBlocks.MARKED_TILE.get().defaultBlockState().setValue(MarkedTileBlock.FACING, Direction.UP);
        }

        static BlockState rail(RailShape shape) {
            return Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, shape);
        }

        RailYard.Room room() {
            RailYard.Room room = RailYard.Room.read(r.level, r.copy);
            check(room != null, "the rule cannot read the yard");
            return room;
        }

        Roll roll() {
            return RailYard.roll(r.seed(), room().yard(), 4);
        }

        /** The yard's carts (the rule's, of this copy) in the test's box. */
        List<Minecart> carts() {
            return r.level.getEntitiesOfClass(Minecart.class, r.box, e -> RailYard.copyOf(e) == r.copy.id() && e.isAlive());
        }

        Minecart cart() {
            List<Minecart> c = carts();
            check(c.size() == 1, "the yard has " + c.size() + " carts, not one");
            return c.get(0);
        }

        Vec3 seat(BlockPos rel) {
            return RailYard.seat(r.level, r.abs(rel));
        }

        boolean cartAt(BlockPos rel) {
            List<Minecart> c = carts();
            return c.size() == 1 && c.get(0).position().distanceTo(seat(rel)) < 0.05;
        }

        boolean running() {
            return RailYard.running(r.level, r.copy.id());
        }

        /** The levers at the right, bit k for lever k. */
        int on() {
            int on = 0;
            for (int k = 0; k < 4; k++) if (r.h.getBlockState(levers[k]).getValue(PuzzleLeverBlock.NOTCH) == Notch.RIGHT) on |= 1 << k;
            return on;
        }

        Light lever(int k) {
            return h.getBlockState(levers[k]).getValue(PuzzleLeverBlock.LIGHT);
        }

        MarkedTileBlock.Light tile(BlockPos rel) {
            return h.getBlockState(rel).getValue(MarkedTileBlock.LIGHT);
        }

        RailShape shape(BlockPos rel) {
            return h.getBlockState(rel).getValue(RailBlock.SHAPE);
        }

        /** Hands on the levers that differ between {@code from} and {@code to}. */
        void throwLevers(Player p, int from, int to) {
            for (int k = 0; k < 4; k++) if (((from ^ to) >> k & 1) != 0) r.hand(p, levers[k]);
        }

        /** The switches stand at {@code bits}, the switch tiles on that route lit ({@code tile}) and the rest dim. */
        void shows(int bits, MarkedTileBlock.Light tile, String when) {
            RailYard.Room room = room();
            Set<Integer> route = new HashSet<>(room.yard().route(bits));
            for (int k = 0; k < room.switches().size(); k++) {
                BlockState s = r.level.getBlockState(room.switches().get(k));
                RailShape want = room.shapes()[k][(bits >> k) & 1];
                check(s.getValue(RailBlock.SHAPE) == want, when + ": switch " + k + " stands " + s.getValue(RailBlock.SHAPE) + ", not " + want);
                MarkedTileBlock.Light l = r.level.getBlockState(room.switchTiles().get(k)).getValue(MarkedTileBlock.LIGHT);
                MarkedTileBlock.Light wantL = route.contains(k) ? tile : MarkedTileBlock.Light.DIM;
                check(l == wantL, when + ": switch " + k + "'s tile is " + l + ", not " + wantL);
            }
        }

        /** The gate pale at its bay (gold once solved), the levers teal (gold once solved). */
        void gateShows(int target, boolean solved, String when) {
            for (int b = 0; b < 8; b++) {
                MarkedTileBlock.Light want = b != target ? MarkedTileBlock.Light.DIM : solved ? MarkedTileBlock.Light.SOLVED : MarkedTileBlock.Light.HALF;
                check(tile(gate[b]) == want, when + ": gate tile " + b + " is " + tile(gate[b]) + ", not " + want);
            }
            for (int k = 0; k < 4; k++) check(lever(k) == (solved ? Light.SOLVED : Light.LIT), when + ": lever " + k + " is " + lever(k));
        }
    }

    /**
     * Items newer than the test that the yard could drop (a minecart or a rail); the test world's own land (gravel falling
     * onto a rail from above the box) drops other things.
     */
    static List<net.minecraft.world.entity.item.ItemEntity> yardDrops(TestYard t) {
        return t.r.newItems().stream().filter(i -> i.getItem().is(net.minecraft.world.item.Items.MINECART) || i.getItem().is(net.minecraft.world.item.Items.RAIL)).toList();
    }

    static String key(BossAltarGameTests.Listening p) {
        return p.lastKey();
    }

    static Object[] args(BossAltarGameTests.Listening p) {
        return p.said.isEmpty() || !(p.said.get(p.said.size() - 1).getContents() instanceof TranslatableContents t) ? new Object[0] : t.getArgs();
    }

    // ---- the roll ----------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void every_roll_of_the_pages_yard_has_a_way_that_needs_two_levers_in_two_thousand_seeds(GameTestHelper h) {
        check(RailYard.SPEED == 0.25 && RailYard.WAIT_TICKS == 40 && RailYard.ROLL_TRIES == 200 && RailYard.MOST_THROWN == 3,
                "the cart runs " + RailYard.SPEED + " a tick and waits " + RailYard.WAIT_TICKS + " (D410: 5 blocks a second, 2 s); the roll tries "
                        + RailYard.ROLL_TRIES + ", a lever throws up to " + RailYard.MOST_THROWN + " (carPD: 200, 1 to 3)");
        Yard tree = Yard.tree(3);
        check(tree.switches() == 7 && tree.bays() == 8 && tree.root() == 0, "the page's yard is not seven switches and eight bays");
        for (int s = 0; s < 128; s++) check(tree.bay(s) == pageBay(s), "switches " + s + " send the cart to bay " + tree.bay(s) + ", not the page's " + pageBay(s));
        check(tree.route(0).equals(List.of(0, 1, 3)) && tree.route(127).equals(List.of(0, 2, 6)), "the routes run " + tree.route(0) + " and " + tree.route(127));
        int[] targets = new int[8];
        for (int i = 0; i < 2000; i++) {
            long seed = i * 0x9E3779B97F4A7C15L + 17;
            Roll roll = RailYard.roll(seed, tree, 4);
            String at = "seed " + seed + ": ";
            check(roll.target() >= 0 && roll.target() < 8, at + "the gate wants no bay");
            check(roll.start() >= 0 && roll.start() < 128 && roll.masks().length == 4, at + "start " + roll.start() + ", " + roll.masks().length + " levers");
            for (int m : roll.masks()) check(m > 0 && m < 128 && Integer.bitCount(m) <= 3, at + "a lever throws " + Integer.toBinaryString(m));
            check(Arrays.stream(roll.masks()).distinct().count() == 4, at + "two levers throw the same switches: " + Arrays.toString(roll.masks()));
            int fewest = Integer.MAX_VALUE;
            for (int on = 0; on < 16; on++) if (tree.bay(roll.switches(on)) == roll.target()) fewest = Math.min(fewest, Integer.bitCount(on));
            check(fewest >= 2 && fewest <= 4, at + "the gate's bay needs " + fewest + " levers");
            int answer = roll.answer(tree);
            check(answer >= 0 && tree.bay(roll.switches(answer)) == roll.target() && Integer.bitCount(answer) == fewest, at + "the answer " + answer + " does not reach the bay");
            check(tree.bay(roll.start()) != roll.target() && roll.switches(0) == roll.start(), at + "the start reaches the gate's bay");
            Roll again = RailYard.roll(seed, tree, 4);
            check(again.start() == roll.start() && Arrays.equals(again.masks(), roll.masks()) && again.target() == roll.target(), at + "the roll is not the same twice");
            targets[roll.target()]++;
        }
        for (int b = 0; b < 8; b++) check(targets[b] > 0, "in 2,000 rolls the gate never wants bay " + (b + 1) + ": " + Arrays.toString(targets));
        // other yards: whenever a roll is kept its answer reaches the bay with two levers or more (one, with one lever)
        for (int depth = 1; depth <= 4; depth++) {
            Yard y = Yard.tree(depth);
            for (int levers = 1; levers <= 4; levers++) {
                for (int i = 0; i < 200; i++) {
                    Roll roll = RailYard.roll(i * 31L + depth * 7L + levers, y, levers);
                    if (roll.target() < 0) continue;
                    int answer = roll.answer(y);
                    check(answer >= 0 && y.bay(roll.switches(answer)) == roll.target() && Integer.bitCount(answer) >= Math.min(2, levers),
                            depth + " rows, " + levers + " levers, roll " + i + ": the answer " + answer + " fails");
                }
            }
        }
        // a yard with no switch or no lever has no bay for the gate: it cannot be solved
        check(RailYard.roll(5L, new Yard(0, 1, -1, new int[0][2]), 4).target() == -1 && RailYard.roll(5L, tree, 0).target() == -1, "a yard with no switch or lever has a bay");
        h.succeed();
    }

    // ---- the yard read from its rails --------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public void the_rule_reads_the_yard_by_its_rails_and_sets_each_switch_from_the_levers_at_rest(GameTestHelper h) {
        TestYard t = new TestYard(h, false);
        RailYard.Room room = t.room();
        check(room.start().equals(t.r.abs(t.start)) && room.switches().size() == 7 && room.bays().size() == 8 && room.levers().size() == 4 && room.gate().size() == 8,
                "the rule read " + room.switches().size() + " switches, " + room.bays().size() + " bays, " + room.levers().size() + " levers, " + room.gate().size() + " gate tiles");
        int[] no = new int[7];
        for (int i = 0; i < 7; i++) {
            no[i] = room.switches().indexOf(t.r.abs(t.switches[i]));
            check(no[i] >= 0, "the page's switch " + i + " is no switch of the rule's");
            check(room.switchTiles().get(no[i]).equals(t.r.abs(t.switches[i]).below()), "switch " + i + "'s tile is not under it");
            // the cart comes in from the north: its left way is east
            check(room.shapes()[no[i]][0] == RailShape.NORTH_EAST && room.shapes()[no[i]][1] == RailShape.NORTH_WEST,
                    "switch " + i + "'s ways are " + Arrays.toString(room.shapes()[no[i]]));
        }
        for (int b = 0; b < 8; b++) check(room.bays().get(b).equals(t.r.abs(t.bays[b])), "bay " + (b + 1) + " is at " + room.bays().get(b) + ", not " + t.r.abs(t.bays[b]));
        Yard y = room.yard();
        check(y.root() == no[0], "the start leads to switch " + y.root());
        for (int i = 0; i < 7; i++) {
            for (int w = 0; w < 2; w++) {
                int c = 2 * i + 1 + w, want = c < 7 ? no[c] : -(c - 7 + 1);
                check(y.child()[no[i]][w] == want, "switch " + i + "'s way " + w + " leads to " + y.child()[no[i]][w] + ", not " + want);
            }
        }
        // the page's 128 settings, through the rule's numbering
        for (int s = 0; s < 128; s++) {
            int bits = 0;
            for (int i = 0; i < 7; i++) if ((s >> i & 1) != 0) bits |= 1 << no[i];
            check(y.bay(bits) == pageBay(s), "the page's switches " + s + " send the rule's cart to bay " + y.bay(bits));
        }
        // the path: from the start's seat, a rail a block, to the bay's seat
        List<Vec3> path = RailYard.path(t.r.level, room, 0);
        check(path.size() == 16 && path.get(0).equals(t.seat(t.start)) && path.get(path.size() - 1).equals(t.seat(t.bays[0])), "the path to bay 1 runs " + path);
        for (int i = 1; i < path.size(); i++) check(Math.abs(path.get(i).distanceTo(path.get(i - 1)) - 1) < 1e-6, "the path jumps at " + i);
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        int[] want = new int[1];
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    // the levers' first tick: the room shown, every lever at the left, the switches at the roll's start
                    Roll roll = t.roll();
                    t.shows(roll.start(), MarkedTileBlock.Light.LIT, "at the start");
                    t.gateShows(roll.target(), false, "at the start");
                })
                // the cart is made once every chunk round the yard has its creatures loaded (the test world may still be loading them)
                .thenWaitUntil(() -> check(t.cartAt(t.start), "no cart stands at the start"))
                .thenExecuteAfter(1, () -> {
                    Roll roll = t.roll();
                    // a switch set by hand is put right at the next look
                    t.r.level.setBlock(room.switches().get(0), TestYard.rail(room.shapes()[0][1 - (roll.start() & 1)]), 2);
                    RailYard.RULE.look(t.r.level, t.r.copy, room.start());
                    t.shows(roll.start(), MarkedTileBlock.Light.LIT, "after a switch was set by hand");
                    // a lever thrown: nothing changes while it moves
                    t.r.hand(player, t.levers[0]);
                    check(t.on() == 1 && PuzzleLeverBlock.isMoving(t.r.level, t.r.abs(t.levers[0])), "a hand did not throw lever 1");
                    t.shows(roll.start(), MarkedTileBlock.Light.LIT, "while lever 1 moves");
                    want[0] = roll.switches(1);
                })
                .thenExecuteAfter(PuzzleLeverBlock.THROW_TICKS + 2, () -> {
                    t.shows(want[0], MarkedTileBlock.Light.LIT, "with lever 1 at the right");
                    check(t.r.index.isSealed(t.r.copy.id()), "throwing a lever solved the puzzle");
                    t.r.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public void the_rule_follows_the_rails_up_and_down_slopes(GameTestHelper h) {
        // the start runs south up a slope to a switch a block higher; its left way (east) runs down a slope to a bay, its
        // right way (west) stays high to a bay
        BlockPos start = new BlockPos(2, 2, 2), up = new BlockPos(2, 2, 3), high = new BlockPos(2, 3, 4), sw = new BlockPos(2, 3, 5);
        BlockPos e1 = new BlockPos(3, 3, 5), down = new BlockPos(4, 2, 5), eastBay = new BlockPos(5, 2, 5), w1 = new BlockPos(1, 3, 5), westBay = new BlockPos(0, 3, 5);
        List<BlockPos> rails = List.of(start, up, high, sw, e1, down, eastBay, w1, westBay);
        List<BlockPos> spots = new ArrayList<>(rails);
        spots.add(sw.below());
        TurningPlinthGameTests.Room r = new TurningPlinthGameTests.Room(h, RailYard.ID, false, CopySealGameTests.wholeBox(h), spots);
        for (BlockPos p : List.of(high.below(), e1.below(), w1.below(), westBay.below())) h.setBlock(p, Blocks.STONE);
        h.setBlock(sw.below(), TestYard.floorTile());
        RailShape[] shapes = {RailShape.NORTH_SOUTH, RailShape.ASCENDING_SOUTH, RailShape.NORTH_SOUTH, RailShape.NORTH_EAST, RailShape.EAST_WEST,
                RailShape.ASCENDING_WEST, RailShape.EAST_WEST, RailShape.EAST_WEST, RailShape.EAST_WEST};
        for (int i = 0; i < rails.size(); i++) h.setBlock(rails.get(i), TestYard.rail(shapes[i]));
        for (int i = 0; i < rails.size(); i++) r.level.setBlock(r.abs(rails.get(i)), TestYard.rail(shapes[i]), 2);
        RailYard.Room room = RailYard.Room.read(r.level, r.copy);
        check(room != null && room.switches().equals(List.of(r.abs(sw))) && room.bays().equals(List.of(r.abs(eastBay), r.abs(westBay))),
                "the rule read switches " + (room == null ? null : room.switches()) + " and bays " + (room == null ? null : room.bays()));
        check(room.yard().root() == 0 && room.yard().child()[0][0] == -1 && room.yard().child()[0][1] == -2, "the switch's ways lead to " + Arrays.toString(room.yard().child()[0]));
        check(room.shapes()[0][0] == RailShape.NORTH_EAST && room.shapes()[0][1] == RailShape.NORTH_WEST, "the switch's ways are " + Arrays.toString(room.shapes()[0]));
        List<Vec3> east = RailYard.path(r.level, room, 0), west = RailYard.path(r.level, room, 1);
        check(east.size() == 7 && east.get(1).y == r.abs(up).getY() + 0.5625 && east.get(2).y == r.abs(high).getY() + 0.0625 && east.get(6).equals(RailYard.seat(r.level, r.abs(eastBay))),
                "the way east runs " + east);
        check(west.size() == 6 && west.get(5).equals(RailYard.seat(r.level, r.abs(westBay))), "the way west runs " + west);
        r.finish();
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public void a_way_that_runs_back_into_its_switch_leads_nowhere(GameTestHelper h) {
        // the start runs south to a switch; its left way runs east and round a loop that comes back into the switch from
        // the west, and its right way the same loop the other way round: neither way reaches a bay
        BlockPos sw = new BlockPos(4, 2, 4);
        int[][] at = {{4, 2}, {4, 3}, {5, 4}, {6, 4}, {6, 5}, {6, 6}, {5, 6}, {4, 6}, {3, 6}, {2, 6}, {2, 5}, {2, 4}, {3, 4}};
        RailShape[] shapes = {RailShape.NORTH_SOUTH, RailShape.NORTH_SOUTH, RailShape.EAST_WEST, RailShape.SOUTH_WEST, RailShape.NORTH_SOUTH,
                RailShape.NORTH_WEST, RailShape.EAST_WEST, RailShape.EAST_WEST, RailShape.EAST_WEST, RailShape.NORTH_EAST, RailShape.NORTH_SOUTH,
                RailShape.SOUTH_EAST, RailShape.EAST_WEST};
        List<BlockPos> rails = new ArrayList<>();
        for (int[] a : at) rails.add(new BlockPos(a[0], 2, a[1]));
        rails.add(2, sw);
        List<BlockPos> spots = new ArrayList<>(rails);
        spots.add(sw.below());
        TurningPlinthGameTests.Room r = new TurningPlinthGameTests.Room(h, RailYard.ID, false, CopySealGameTests.wholeBox(h), spots);
        h.setBlock(sw.below(), TestYard.floorTile());
        List<RailShape> all = new ArrayList<>(List.of(shapes));
        all.add(2, RailShape.NORTH_EAST);
        for (int i = 0; i < rails.size(); i++) h.setBlock(rails.get(i), TestYard.rail(all.get(i)));
        for (int i = 0; i < rails.size(); i++) r.level.setBlock(r.abs(rails.get(i)), TestYard.rail(all.get(i)), 2);
        RailYard.Room room = RailYard.Room.read(r.level, r.copy);
        check(room != null && room.switches().equals(List.of(r.abs(sw))) && room.bays().isEmpty(), "the rule read switches "
                + (room == null ? null : room.switches()) + " and bays " + (room == null ? null : room.bays()));
        check(room.yard().child()[0][0] == RailYard.LOST && room.yard().child()[0][1] == RailYard.LOST && room.yard().bay(0) == -1 && room.yard().bay(1) == -1,
                "a way back into the switch leads to " + Arrays.toString(room.yard().child()[0]));
        check(RailYard.roll(7L, room.yard(), 4).target() == -1, "a yard with no bay has a bay for the gate");
        r.finish();
        h.succeed();
    }

    // ---- a run and the solve -----------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 900)
    public void a_sent_cart_runs_the_switches_and_only_the_gates_bay_solves(GameTestHelper h) {
        TestYard t = new TestYard(h, false);
        BossAltarGameTests.Listening player = new BossAltarGameTests.Listening(h, GameType.SURVIVAL);
        BossAltarGameTests.Listening adventurer = new BossAltarGameTests.Listening(h, GameType.ADVENTURE);
        ServerPlayer creative = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        Roll[] roll = new Roll[1];
        int[] wrong = new int[1], bay = new int[1];
        GameTestSequence seq = h.startSequence().thenWaitUntil(() -> check(t.cartAt(t.start), "no cart stands at the start")).thenExecuteAfter(1, () -> {
            roll[0] = t.roll();
            Yard y = t.room().yard();
            // a setting of one lever that sends the cart to another bay (the gate's needs two)
            wrong[0] = -1;
            for (int k = 0; k < 4 && wrong[0] < 0; k++) if (y.bay(roll[0].switches(1 << k)) >= 0 && y.bay(roll[0].switches(1 << k)) != roll[0].target()) wrong[0] = 1 << k;
            check(wrong[0] > 0, "no single lever sends the cart to another bay");
            bay[0] = y.bay(roll[0].switches(wrong[0]));
            t.throwLevers(player, 0, wrong[0]);
            // a send while a lever swings does nothing
            player.interactOn(t.cart(), InteractionHand.MAIN_HAND);
            check(!t.running(), "a send while a lever swings ran the cart");
        });
        seq.thenExecuteAfter(PuzzleLeverBlock.THROW_TICKS + 2, () -> {
                    t.shows(roll[0].switches(wrong[0]), MarkedTileBlock.Light.LIT, "with one lever thrown");
                    // a creative hand on the cart does nothing; a survival hand sends it, and no one rides it
                    creative.interactOn(t.cart(), InteractionHand.MAIN_HAND);
                    check(!t.running() && creative.getVehicle() == null, "a creative hand sent the cart or rode it");
                    // the off hand, and a hand on a gate tile or a rail, send nothing
                    player.interactOn(t.cart(), InteractionHand.OFF_HAND);
                    t.r.hand(player, t.gate[0]);
                    t.r.hand(player, t.start);
                    check(!t.running() && player.getVehicle() == null, "an off hand, a gate tile or the start rail sent the cart");
                    player.interactOn(t.cart(), InteractionHand.MAIN_HAND);
                    check(t.running() && player.getVehicle() == null && t.cart().getPassengers().isEmpty(), "a hand did not send the cart, or rode it");
                })
                .thenExecuteAfter(4, () -> {
                    // under way: off the start, a hand on a lever or the cart hears that it runs and moves nothing
                    double gone = t.carts().size() == 1 ? t.cart().position().distanceTo(t.seat(t.start)) : -1;
                    check(gone > 0.5 && gone < 1.5, "four ticks after the send the cart is " + gone + " from the start, not about one block (D410: a quarter block a tick)");
                    t.r.hand(adventurer, t.levers[3]);
                    check(key(adventurer).equals(WORDS + "running") && t.on() == wrong[0], "a hand on a lever while the cart runs heard " + key(adventurer));
                    adventurer.interactOn(t.cart(), InteractionHand.MAIN_HAND);
                    check(key(adventurer).equals(WORDS + "running"), "a hand on the running cart heard " + key(adventurer));
                })
                .thenWaitUntil(() -> check(t.cartAt(t.bays[bay[0]]), "the cart has not reached bay " + (bay[0] + 1)))
                .thenExecuteAfter(1, () -> {
                    // the wrong bay: its gate tile red, the sender told, the puzzle unsolved
                    check(t.r.index.isSealed(t.r.copy.id()), "the cart in bay " + (bay[0] + 1) + " solved the puzzle; the gate wants " + (roll[0].target() + 1));
                    check(key(player).equals(WORDS + "wrong") && Arrays.equals(args(player), new Object[]{bay[0] + 1, roll[0].target() + 1}),
                            "the sender heard " + key(player) + " " + Arrays.toString(args(player)));
                    check(t.tile(t.gate[bay[0]]) == MarkedTileBlock.Light.WRONG, "bay " + (bay[0] + 1) + "'s gate tile is " + t.tile(t.gate[bay[0]]));
                    RailYard.RULE.look(t.r.level, t.r.copy, t.r.abs(t.start));
                    check(t.tile(t.gate[bay[0]]) == MarkedTileBlock.Light.WRONG, "a look cut bay " + (bay[0] + 1) + "'s second of red short");
                    check(t.running(), "the cart did not wait in its bay");
                })
                .thenExecuteAfter(RailYard.WAIT_TICKS + 2, () -> {
                    check(!t.running() && t.cartAt(t.start), "the cart was not taken back to the start after two seconds");
                    t.throwLevers(player, wrong[0], roll[0].answer(t.room().yard()));
                })
                .thenExecuteAfter(PuzzleLeverBlock.THROW_TICKS + 2, () -> {
                    int answer = roll[0].answer(t.room().yard());
                    check(t.on() == answer, "the levers stand at " + t.on() + ", not the answer " + answer);
                    t.shows(roll[0].switches(answer), MarkedTileBlock.Light.LIT, "at the answer");
                    check(t.r.index.isSealed(t.r.copy.id()), "the levers at the answer solved the puzzle before a send");
                    player.interactOn(t.cart(), InteractionHand.MAIN_HAND);
                    check(t.running(), "the cart was not sent");
                })
                .thenWaitUntil(() -> check(t.cartAt(t.bays[roll[0].target()]), "the cart has not reached the gate's bay"))
                .thenExecuteAfter(1, () -> {
                    CopySeal seal = t.r.index.seal(t.r.copy.id());
                    check(seal.puzzleSolved() && seal.bossAlive() && !t.r.index.isSealed(t.r.copy.id()), "the cart in the gate's bay did not solve the puzzle: " + seal);
                    t.gateShows(roll[0].target(), true, "solved");
                    t.shows(roll[0].switches(roll[0].answer(t.room().yard())), MarkedTileBlock.Light.SOLVED, "solved");
                })
                .thenExecuteAfter(RailYard.WAIT_TICKS + 2, () -> {
                    check(!t.running() && t.cartAt(t.start), "the cart was not taken back after the solve");
                    // solved: every hand hears so, and nothing moves or runs
                    int was = t.on();
                    t.r.hand(player, t.levers[0]);
                    check(key(player).equals(WORDS + "held") && t.on() == was, "a hand on a lever after the solve heard " + key(player));
                    player.interactOn(t.cart(), InteractionHand.MAIN_HAND);
                    check(key(player).equals(WORDS + "held") && !t.running(), "a hand on the cart after the solve heard " + key(player));
                    check(yardDrops(t).isEmpty(), "the yard dropped " + yardDrops(t));
                    t.r.finish();
                })
                .thenSucceed();
    }

    // ---- the cart ----------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public void the_cart_takes_no_rider_and_no_blow_and_is_kept_one_at_the_start(GameTestHelper h) {
        TestYard t = new TestYard(h, false);
        ServerPlayer survival = MockPlayers.serverPlayer(h, GameType.SURVIVAL), creative = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        h.startSequence()
                .thenWaitUntil(() -> check(t.cartAt(t.start), "no cart stands at the start"))
                .thenExecuteAfter(1, () -> {
                    Minecart cart = t.cart();
                    check(t.cartAt(t.start) && cart.isInvulnerable() && RailYard.isCart(cart) && RailYard.copyOf(cart) == t.r.copy.id(),
                            "the cart is not the copy's, at the start, taking no damage");
                    // no blow but a creative player's: a survival player's, an explosion's
                    check(!cart.hurt(t.r.level.damageSources().playerAttack(survival), 50F) && cart.isAlive(), "a survival player's blow hurt the cart");
                    check(!cart.hurt(t.r.level.damageSources().explosion(null, null), 50F) && cart.isAlive(), "an explosion hurt the cart");
                    // no rider: a creature or a player
                    Zombie zombie = EntityType.ZOMBIE.create(t.r.level);
                    zombie.moveTo(cart.getX(), cart.getY(), cart.getZ() + 1);
                    t.r.level.addFreshEntity(zombie);
                    check(!zombie.startRiding(cart) && !survival.startRiding(cart) && cart.getPassengers().isEmpty(), "something rode the cart");
                    // a cart no copy's rule keeps is vanilla (the dungeons' carts on their rails, D102)
                    Minecart plain = new Minecart(t.r.level, cart.getX() + 3, cart.getY(), cart.getZ());
                    t.r.level.addFreshEntity(plain);
                    check(zombie.startRiding(plain), "a creature could not ride a plain minecart");
                    zombie.stopRiding();
                    zombie.discard();
                    plain.discard();
                    // pushed away and a second one made: the next look keeps the nearer one and puts it back at the start
                    cart.setPos(cart.getX(), cart.getY(), cart.getZ() + 1.5);
                    Vec3 far = t.seat(t.bays[4]);
                    Minecart extra = new Minecart(t.r.level, far.x, far.y, far.z);
                    extra.getPersistentData().putInt(RailYard.CART, t.r.copy.id());
                    t.r.level.addFreshEntity(extra);
                    RailYard.RULE.look(t.r.level, t.r.copy, t.r.abs(t.start));
                    check(t.carts().size() == 1 && t.cart().getUUID().equals(cart.getUUID()) && t.cartAt(t.start), "the look did not keep the one cart at the start");
                    // a creative player's blow takes it away, dropping nothing; the next look makes another
                    check(cart.hurt(t.r.level.damageSources().playerAttack(creative), 1F) && cart.isRemoved(), "a creative player's blow did not take the cart");
                    check(t.carts().isEmpty(), "a cart is left after the blow");
                    RailYard.RULE.look(t.r.level, t.r.copy, t.r.abs(t.start));
                    check(t.carts().size() == 1 && !t.cart().getUUID().equals(cart.getUUID()) && t.cartAt(t.start), "the look made no new cart at the start");
                })
                .thenExecuteAfter(2, () -> {
                    check(yardDrops(t).isEmpty(), "the yard dropped " + yardDrops(t));
                    t.r.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public void an_arena_yard_stands_still_and_dark_with_no_cart(GameTestHelper h) {
        TestYard t = new TestYard(h, true);
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    check(t.carts().isEmpty(), "an arena yard has a cart");
                    for (int k = 0; k < 4; k++) check(t.lever(k) == Light.DIM, "an arena lever is lit");
                    for (BlockPos s : t.switches) check(t.shape(s) == RailShape.NORTH_EAST, "an arena switch was set");
                    for (BlockPos g : t.gate) check(t.tile(g) == MarkedTileBlock.Light.DIM, "an arena gate tile is lit");
                    t.r.hand(player, t.levers[0]);
                    check(t.on() == 0, "a hand threw an arena lever");
                    RailYard.RULE.reset(t.r.level, t.r.copy, 99L);
                    check(t.carts().isEmpty() && t.lever(0) == Light.DIM, "the return woke the arena yard");
                    t.r.finish();
                })
                .thenSucceed();
    }

    // ---- the return --------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 900)
    public void the_return_ends_a_run_throws_the_levers_left_and_rolls_anew(GameTestHelper h) {
        TestYard t = new TestYard(h, false);
        BossAltarGameTests.Listening player = new BossAltarGameTests.Listening(h, GameType.SURVIVAL);
        Roll[] roll = new Roll[1];
        int[] answer = new int[1];
        h.startSequence()
                .thenWaitUntil(() -> check(t.cartAt(t.start), "no cart stands at the start"))
                .thenExecuteAfter(1, () -> {
                    roll[0] = t.roll();
                    answer[0] = roll[0].answer(t.room().yard());
                    t.throwLevers(player, 0, answer[0]);
                })
                .thenExecuteAfter(PuzzleLeverBlock.THROW_TICKS + 2, () -> player.interactOn(t.cart(), InteractionHand.MAIN_HAND))
                .thenWaitUntil(() -> check(t.r.index.seal(t.r.copy.id()).puzzleSolved(), "the answer's cart has not solved the puzzle"))
                .thenExecuteAfter(RailYard.WAIT_TICKS + 2, () -> {
                    check(t.cartAt(t.start), "the cart was not taken back after the solve");
                    // the return: unsolved and sealed, the levers thrown back to the left and teal, a new gate
                    long before = t.r.seed();
                    CopySeals.bossReturned(t.r.level, t.r.copy.id());
                    check(t.r.seed() != before && !t.r.index.seal(t.r.copy.id()).puzzleSolved() && t.r.index.isSealed(t.r.copy.id()), "the return left the puzzle solved");
                    check(t.on() == 0, "the return left levers at the right: " + t.on());
                    for (int k = 0; k < 4; k++) {
                        check(t.lever(k) == Light.LIT, "lever " + k + " is " + t.lever(k) + " after the return");
                        check(((PuzzleLeverBlockEntity) t.r.level.getBlockEntity(t.r.abs(t.levers[k]))).roll() == TurningPlinthBlockEntity.rollOf(t.r.seed()),
                                "lever " + k + " does not know the new roll");
                    }
                })
                .thenExecuteAfter(PuzzleLeverBlock.THROW_TICKS + 2, () -> {
                    Roll now = t.roll();
                    t.shows(now.start(), MarkedTileBlock.Light.LIT, "after the return");
                    t.gateShows(now.target(), false, "after the return");
                    // sent with every lever at the left, then the boss returns while it runs: the run ends, the cart goes back
                    player.interactOn(t.cart(), InteractionHand.MAIN_HAND);
                    check(t.running(), "the cart was not sent after the return");
                })
                .thenExecuteAfter(8, () -> {
                    check(!t.cartAt(t.start), "the cart has not left the start");
                    player.said.clear();
                    CopySeals.bossReturned(t.r.level, t.r.copy.id());
                    check(!t.running() && t.cartAt(t.start), "the return did not end the run and take the cart back");
                })
                .thenExecuteAfter(80, () -> {
                    check(!t.running() && t.cartAt(t.start) && player.said.isEmpty(), "the ended run went on: " + key(player));
                    check(t.r.index.isSealed(t.r.copy.id()), "the ended run solved the puzzle");
                    t.shows(t.roll().start(), MarkedTileBlock.Light.LIT, "after the second return");
                    // sent again (every lever left: a wrong bay), then the seal is broken another way while it runs
                    player.interactOn(t.cart(), InteractionHand.MAIN_HAND);
                    check(t.running(), "the cart was not sent after the second return");
                    CopySeals.puzzleSolved(t.r.level, t.r.copy.id());
                })
                .thenWaitUntil(() -> check(!t.running() && t.cartAt(t.start), "the run has not ended"))
                .thenExecuteAfter(1, () -> {
                    // the cart reached its bay with the puzzle already solved: no red, no line
                    check(player.said.isEmpty(), "a run arriving after the solve was told " + key(player));
                    for (BlockPos g : t.gate) check(t.tile(g) != MarkedTileBlock.Light.WRONG, "a run arriving after the solve lit a gate tile red");
                    t.r.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 300, batch = "dbl_rail_far")
    public void a_yard_not_all_loaded_shows_nothing_makes_no_cart_and_a_lever_loaded_later_catches_up(GameTestHelper h) {
        // a spot of the yard far to the west, in land that is not loaded (its own batch: nothing runs beside it)
        BlockPos far = h.absolutePos(new BlockPos(5, 2, 5)).offset(-480, 0, 0);
        int fx = far.getX() >> 4, fz = far.getZ() >> 4;
        check(!h.getLevel().hasChunk(fx, fz), "the far chunk was already loaded; the test proves nothing");
        BlockPos top = h.absolutePos(new BlockPos(23, 9, 23));
        BoundingBox wide = new BoundingBox(far.getX() - 1, h.absolutePos(BlockPos.ZERO).getY(), h.absolutePos(BlockPos.ZERO).getZ(), top.getX(), top.getY(), top.getZ());
        TestYard t = new TestYard(h, false, wide, far);
        long[] seed = new long[1];
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    check(RailYard.Room.read(t.r.level, t.r.copy) == null, "the rule read a yard not all loaded");
                    check(t.carts().isEmpty(), "a yard not all loaded has a cart");
                    for (BlockPos s : t.switches) check(t.shape(s) == RailShape.NORTH_EAST, "a switch of a yard not all loaded was set");
                    for (BlockPos g : t.gate) check(t.tile(g) == MarkedTileBlock.Light.DIM, "the gate of a yard not all loaded was lit");
                    // a lever thrown to the right (no event, as an old save) and the return: the loaded levers go left
                    t.r.level.setBlock(t.r.abs(t.levers[1]), PuzzleLeverGameTests.floorLever(Ways.TWO, Notch.RIGHT), 2);
                })
                .thenExecuteAfter(1, () -> {
                    CopySeals.bossReturned(t.r.level, t.r.copy.id());
                    seed[0] = t.r.seed();
                    check(t.on() == 0, "the return left a loaded lever at the right");
                    check(!t.r.level.hasChunk(fx, fz), "the return loaded the far chunk");
                })
                .thenExecuteAfter(PuzzleLeverBlock.THROW_TICKS + 2, () -> {
                    // a lever loaded after the return (a fresh block entity, never set for this roll) at the right
                    h.setBlock(t.levers[2], Blocks.AIR);
                    h.setBlock(t.levers[2], PuzzleLeverGameTests.floorLever(Ways.TWO, Notch.RIGHT));
                    check(((PuzzleLeverBlockEntity) t.r.level.getBlockEntity(t.r.abs(t.levers[2]))).roll() == 0, "a fresh lever knows a roll");
                })
                .thenExecuteAfter(2, () -> {
                    check(t.on() == 0, "the lever loaded later stands at the right");
                    check(((PuzzleLeverBlockEntity) t.r.level.getBlockEntity(t.r.abs(t.levers[2]))).roll() == TurningPlinthBlockEntity.rollOf(seed[0]),
                            "the lever loaded later does not know its roll");
                    check(t.carts().isEmpty(), "a yard not all loaded has a cart");
                    for (BlockPos s : t.switches) check(t.shape(s) == RailShape.NORTH_EAST, "a switch of a yard not all loaded was set");
                    check(!t.r.level.hasChunk(fx, fz), "the far chunk was loaded");
                    t.r.finish();
                })
                .thenSucceed();
    }

    // ---- the dev room ------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 600)
    public void the_rail_yard_room_registers_its_yard_levers_and_gate_and_is_solved_by_hand(GameTestHelper h) {
        PuzzleTestRoomGameTests.Built b = new PuzzleTestRoomGameTests.Built(h, new BlockPos(12, 2, 22), Direction.NORTH, "dbl_dev puzzle rail_yard");
        b.registered(RailYard.ID, 122);
        List<BlockPos> s = b.spots();
        for (int i = 0; i < 55; i++) check(b.at(s.get(i)).is(Blocks.RAIL), "spot " + i + " is no rail: " + b.at(s.get(i)));
        for (int i = 55; i < 62; i++) check(MarkedTileBlock.isFloor(b.at(s.get(i))) && b.at(s.get(i).above()).is(Blocks.RAIL), "spot " + i + " is no floor tile under a switch");
        for (int i = 62; i < 110; i++) check(b.at(s.get(i)).is(Blocks.SMOOTH_STONE) && b.at(s.get(i).above()).is(Blocks.RAIL), "spot " + i + " is no floor under a rail");
        for (int i = 110; i < 114; i++) {
            BlockState l = b.at(s.get(i));
            check(l.getBlock() instanceof PuzzleLeverBlock && l.getValue(PuzzleLeverBlock.WAYS) == Ways.TWO && l.getValue(PuzzleLeverBlock.FACE) == AttachFace.FLOOR
                    && l.getValue(PuzzleLeverBlock.FACING) == Direction.SOUTH, "spot " + i + " is no floor two-way lever facing the caller: " + l);
        }
        for (int i = 114; i < 122; i++) {
            BlockState g = b.at(s.get(i));
            check(g.getBlock() instanceof MarkedTileBlock && g.getValue(MarkedTileBlock.FACING) == Direction.SOUTH, "spot " + i + " is no gate tile facing the caller: " + g);
        }
        RailYard.Room room = RailYard.Room.read(b.level, b.copy);
        check(room != null && room.switches().size() == 7 && room.bays().size() == 8 && room.yard().root() >= 0, "the rule cannot read the room's yard");
        // bay 1 on the caller's left (west, looking north), each bay under its gate tile
        check(room.bays().get(0).getX() < room.bays().get(7).getX(), "bay 1 is not on the caller's left");
        for (int k = 0; k < 8; k++) check(room.gate().get(k).getX() == room.bays().get(k).getX(), "gate tile " + k + " is not over its bay");
        ServerPlayer p = b.playerBy(s.get(110));
        Roll[] roll = new Roll[1];
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    roll[0] = RailYard.roll(b.seal().seed(), room.yard(), 4);
                    int answer = roll[0].answer(room.yard());
                    for (int k = 0; k < 4; k++) if ((answer >> k & 1) != 0) b.hand(p, s.get(110 + k));
                })
                .thenExecuteAfter(PuzzleLeverBlock.THROW_TICKS + 2, () -> {
                })
                .thenWaitUntil(() -> check(b.level.getEntitiesOfClass(Minecart.class, net.minecraft.world.phys.AABB.of(b.room.box()), RailYard::isCart).size() == 1, "the room has no cart"))
                .thenExecuteAfter(1, () -> {
                    List<Minecart> carts = b.level.getEntitiesOfClass(Minecart.class, net.minecraft.world.phys.AABB.of(b.room.box()), RailYard::isCart);
                    check(carts.size() == 1, "the room has " + carts.size() + " carts");
                    p.interactOn(carts.get(0), InteractionHand.MAIN_HAND);
                    check(RailYard.running(b.level, b.copy.id()), "a hand did not send the room's cart");
                })
                .thenWaitUntil(() -> check(b.seal().puzzleSolved(), "the room's cart has not solved the puzzle"))
                .thenExecuteAfter(RailYard.WAIT_TICKS + 2, () -> {
                    check(!b.index.isSealed(b.copy.id()), "the solved room is sealed");
                    b.clearAndCheck(Map.of());
                    check(b.level.getEntitiesOfClass(Minecart.class, net.minecraft.world.phys.AABB.of(b.room.box()).inflate(2), RailYard::isCart).isEmpty(),
                            "the clear left the room's cart");
                    b.finish();
                })
                .thenSucceed();
    }
}
