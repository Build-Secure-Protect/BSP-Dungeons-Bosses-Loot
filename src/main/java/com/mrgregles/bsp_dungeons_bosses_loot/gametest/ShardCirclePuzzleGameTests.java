package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.DungeonBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock.Light;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Notch;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Ways;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyParts;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRule;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.ShadowClock;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.TileCatchUp;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.TurningRings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * DBL-2f3: the turning rings (relPF) and the shadow clock (relPG), the Shard Circle's two new puzzles (D86, D592 to
 * D595). Every roll over 2,000 seeds is checked against the page's roll and proved solvable by a search of its own; each
 * puzzle is driven in its {@code /dbl_dev puzzle} room by a survival player's hands: the rings turned by their pull
 * levers (a ring dragging the next one in), the solve once, a solved room that stays solved, the return rolling anew; the
 * shard laid on the shadow stones in order, a wrong stone starting the hours again, the solve once, and the shard sent
 * home at the return and by its catch-up. Tiles away at the roll are shown when their chunk loads, an arena copy and a
 * room laid otherwise stand still, and a removed copy is forgotten.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class ShardCirclePuzzleGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final int SEEDS = 2000;
    /** A pull lever is busy for its throw, its hold and its swing back (6 + 12 + 6 ticks); a few ticks' margin. */
    private static final int PULL_GAP = 28;
    /** A piece's move takes 12 ticks and a wrong stone shows red for 20; a few ticks' margin. */
    private static final int MOVE_GAP = 24;

    // ---- the rolls -------------------------------------------------------------------------------------------------

    /** The pulls per lever (outer first, 0 to 7 each) that bring every ring's key under the gate, found by trying them all. */
    static int[] solve(TurningRings.Roll r, int[] turns) {
        int[] found = null;
        int ways = 0;
        for (int a = 0; a < 8; a++) for (int m = 0; m < 8; m++) for (int c = 0; c < 8; c++) {
            // the outer drags the middle and the middle the inner, each one step a pull, never further in
            int[] t = {turns[0] + a, turns[1] + m + (r.drag()[0] ? a : 0), turns[2] + c + (r.drag()[1] ? m : 0)};
            boolean ok = true;
            for (int i = 0; i < 3; i++) ok &= r.rings()[i][Math.floorMod(t[i], 8)] == r.key()[i];
            if (ok) {
                ways++;
                found = new int[]{a, m, c};
            }
        }
        check(ways == 1, "the rings have " + ways + " answers under eight pulls a lever");
        return found;
    }

    @GameTest(template = EMPTY)
    public void every_turning_rings_roll_has_each_key_once_a_ring_never_solved_at_the_start_and_one_answer(GameTestHelper h) {
        int[] drags = new int[4];
        int drag = 0;
        Set<Integer> used = new HashSet<>();
        for (long seed = 0; seed < SEEDS; seed++) {
            long s = seed * 0x9E3779B97F4A7C15L + 11;
            TurningRings.Roll r = TurningRings.roll(s);
            Set<Integer> glyphs = new HashSet<>();
            for (int i = 0; i < 3; i++) {
                check(r.rings()[i].length == 8, "seed " + seed + ": ring " + i + " has " + r.rings()[i].length + " tiles");
                int keys = 0;
                for (int g : r.rings()[i]) {
                    check(g >= 0 && g < 16, "seed " + seed + ": glyph " + g);
                    if (g == r.key()[i]) keys++;
                    glyphs.add(g);
                }
                check(keys == 1, "seed " + seed + ": ring " + i + " shows its key " + keys + " times");
                check(r.start()[i] >= 0 && r.start()[i] < 8, "seed " + seed + ": ring " + i + " starts at " + r.start()[i]);
                glyphs.add(r.key()[i]);
            }
            // six glyphs at most a copy (the page's six), drawn from all sixteen
            check(glyphs.size() <= 6, "seed " + seed + ": the rings show " + glyphs.size() + " glyphs");
            used.addAll(glyphs);
            boolean solvedAtStart = true;
            for (int i = 0; i < 3; i++) solvedAtStart &= r.rings()[i][r.start()[i]] == r.key()[i];
            check(!solvedAtStart, "seed " + seed + ": the rings start solved");
            int[] c = solve(r, r.start());
            check(Arrays.equals(c, r.plan(r.start())), "seed " + seed + ": the rule's plan " + Arrays.toString(r.plan(r.start())) + " is not the answer " + Arrays.toString(c));
            drags[(r.drag()[0] ? 2 : 0) + (r.drag()[1] ? 1 : 0)]++;
            for (boolean d : r.drag()) if (d) drag++;
            TurningRings.Roll again = TurningRings.roll(s);
            check(Arrays.equals(again.key(), r.key()) && Arrays.deepEquals(again.rings(), r.rings()) && Arrays.equals(again.start(), r.start())
                    && Arrays.equals(again.drag(), r.drag()), "seed " + seed + ": the roll is not the same twice");
        }
        // D86: all four patterns of drag occur; a ring drags 65 times in 100
        for (int k = 0; k < 4; k++) check(drags[k] > SEEDS / 20, "the drag pattern " + k + " came " + drags[k] + " times in " + SEEDS);
        check(Math.abs(drag / (2.0 * SEEDS) - 0.65) < 0.03, "a ring dragged " + drag + " times in " + 2 * SEEDS);
        check(used.size() == 16, "only " + used.size() + " glyphs ever came on the rings");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void every_shadow_clock_roll_gives_the_stones_twelve_glyphs_and_the_sun_three_stones(GameTestHelper h) {
        int[] suns = new int[12];
        Set<Integer> used = new HashSet<>();
        for (long seed = 0; seed < SEEDS; seed++) {
            long s = seed * 0xC2B2AE3D27D4EB4FL + 5;
            ShadowClock.Roll r = ShadowClock.roll(s);
            check(r.glyphs().length == 12 && r.suns().length == 3, "seed " + seed + ": " + r.glyphs().length + " stones, " + r.suns().length + " hours");
            Set<Integer> g = new HashSet<>();
            for (int x : r.glyphs()) {
                check(x >= 0 && x < 16, "seed " + seed + ": glyph " + x);
                g.add(x);
            }
            check(g.size() == 12, "seed " + seed + ": the stones share a glyph");
            used.addAll(g);
            Set<Integer> hours = new HashSet<>();
            for (int k = 0; k < 3; k++) {
                int sun = r.suns()[k];
                check(sun >= 0 && sun < 12, "seed " + seed + ": the sun on stone " + sun);
                hours.add(sun);
                suns[sun]++;
                // the shadow falls opposite the sun: six stones on
                check(r.shadow(k) == (sun + 6) % 12, "seed " + seed + ": hour " + k + "'s shadow on stone " + r.shadow(k) + ", the sun on " + sun);
            }
            check(hours.size() == 3, "seed " + seed + ": the sun stands twice on one stone");
            ShadowClock.Roll again = ShadowClock.roll(s);
            check(Arrays.equals(again.glyphs(), r.glyphs()) && Arrays.equals(again.suns(), r.suns()), "seed " + seed + ": the roll is not the same twice");
        }
        for (int k = 0; k < 12; k++) check(suns[k] > SEEDS * 3 / 12 / 2, "the sun stood on stone " + k + " only " + suns[k] + " times");
        check(used.size() == 16, "only " + used.size() + " glyphs ever came on the stones");
        h.succeed();
    }

    // ---- helpers ---------------------------------------------------------------------------------------------------

    private static BlockState at(ServerLevel level, BlockPos p) {
        return level.getBlockState(p);
    }

    private static Light light(ServerLevel level, BlockPos p) {
        return at(level, p).getValue(MarkedTileBlock.LIGHT);
    }

    private static int glyph(ServerLevel level, BlockPos p) {
        return at(level, p).getValue(MarkedTileBlock.GLYPH);
    }

    /** Runs {@code steps} one after another, {@code gap} ticks apart, then {@code end}; the room is cleared on a failure. */
    private static void chain(GameTestHelper h, PuzzleTestRoomGameTests.Built b, int gap, List<Runnable> steps, Runnable end) {
        h.runAfterDelay(gap, () -> {
            try {
                if (steps.isEmpty()) end.run();
                else {
                    steps.get(0).run();
                    chain(h, b, gap, steps.subList(1, steps.size()), end);
                }
            } catch (RuntimeException e) {
                b.finish();
                throw e;
            }
        });
    }

    // ---- the turning rings, driven ---------------------------------------------------------------------------------

    /** The rings show roll {@code r} turned {@code turns}: each ring tile its glyph, the gate pale, the rest dim; the keystone and levers; all gold once solved. */
    private static void showsRings(PuzzleTestRoomGameTests.Built b, TurningRings.Roll r, int[] turns, boolean solved, String when) {
        List<BlockPos> s = b.spots();
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 8; j++) {
                BlockPos t = s.get(i * 8 + j);
                // a turn moves every glyph one tile clockwise: tile j shows the glyph the gate showed j turns ago
                int want = r.rings()[i][Math.floorMod(turns[i] - j, 8)];
                check(glyph(b.level, t) == want, when + ": ring " + i + " tile " + j + " shows " + glyph(b.level, t) + ", not " + want);
                Light l = solved ? Light.SOLVED : j == 0 ? Light.HALF : Light.DIM;
                check(light(b.level, t) == l, when + ": ring " + i + " tile " + j + " is " + light(b.level, t) + ", not " + l);
            }
            BlockPos lever = s.get(24 + i), key = s.get(27 + i);
            PuzzleLeverBlock.Light ll = solved ? PuzzleLeverBlock.Light.SOLVED : PuzzleLeverBlock.Light.LIT;
            check(at(b.level, lever).getValue(PuzzleLeverBlock.LIGHT) == ll, when + ": lever " + i + " is " + at(b.level, lever).getValue(PuzzleLeverBlock.LIGHT));
            check(glyph(b.level, key) == r.key()[i] && light(b.level, key) == (solved ? Light.SOLVED : Light.LIT), when + ": the keystone's tile " + i + " is " + at(b.level, key));
        }
    }

    @GameTest(template = EMPTY, timeoutTicks = 600)
    public void the_turning_rings_room_turns_its_rings_by_their_pulls_and_solves_once_with_the_keystone_under_the_gate(GameTestHelper h) {
        PuzzleTestRoomGameTests.Built b = new PuzzleTestRoomGameTests.Built(h, new BlockPos(12, 2, 1), Direction.SOUTH, "dbl_dev puzzle turning_rings");
        try {
            b.registered(TurningRings.ID, 30);
            List<BlockPos> s = b.spots();
            for (int i = 0; i < 24; i++) check(MarkedTileBlock.isFloor(at(b.level, s.get(i))), "spot " + i + " is no floor tile");
            for (int i = 24; i < 27; i++) check(at(b.level, s.get(i)).getBlock() instanceof PuzzleLeverBlock && at(b.level, s.get(i)).getValue(PuzzleLeverBlock.WAYS) == Ways.PULL, "spot " + i + " is no pull");
            for (int i = 27; i < 30; i++) check(at(b.level, s.get(i)).getValue(MarkedTileBlock.FACING) == Direction.NORTH, "spot " + i + " is no keystone tile");
            // the first roll, shown; then a roll whose outer ring drags and whose answer takes a few pulls, the outer first
            showsRings(b, TurningRings.roll(b.seal().seed()), TurningRings.roll(b.seal().seed()).start(), false, "the first roll");
            for (int n = 0; n < 400; n++) {
                TurningRings.Roll r = TurningRings.roll(b.seal().seed());
                int[] c = solve(r, r.start());
                if (r.drag()[0] && c[0] >= 1 && c[0] + c[1] + c[2] >= 2 && c[0] + c[1] + c[2] <= 5) break;
                CopySeals.bossReturned(b.level, b.copy.id());
            }
            long seed = b.seal().seed();
            TurningRings.Roll r = TurningRings.roll(seed);
            int[] plan = solve(r, r.start());
            check(r.drag()[0] && plan[0] >= 1 && plan[0] + plan[1] + plan[2] >= 2 && plan[0] + plan[1] + plan[2] <= 5, "no roll in 400 returns drags with an answer of two to five pulls");
            showsRings(b, r, r.start(), false, "the roll driven");
            ServerPlayer p = b.playerBy(s.get(25));
            // a step on a ring tile and a hand on the keystone change nothing
            check(PuzzleRules.report(b.level, p, s.get(0)) == PuzzleRules.Heard.HEARD && PuzzleRules.report(b.level, p, s.get(27)) == PuzzleRules.Heard.HEARD, "a step was not heard");
            check(Arrays.equals(TurningRings.turnsOf(b.level, b.copy.id(), seed), r.start()), "a step or the keystone turned a ring");
            // the outer ring's pull, by hand: the outer one step, the middle dragged one step, the inner still
            b.hand(p, s.get(24));
            int[] t = r.start().clone();
            t[0] = (t[0] + 1) % 8;
            t[1] = (t[1] + 1) % 8;
            check(Arrays.equals(TurningRings.turnsOf(b.level, b.copy.id(), seed), t), "the outer pull turned the rings to " + Arrays.toString(TurningRings.turnsOf(b.level, b.copy.id(), seed)) + ", not " + Arrays.toString(t));
            check(at(b.level, s.get(24)).getValue(PuzzleLeverBlock.NOTCH) == Notch.RIGHT, "the outer lever was not pulled");
            showsRings(b, r, t, false, "after the outer pull");
            // a second hand while the lever is out does nothing
            b.hand(p, s.get(24));
            check(Arrays.equals(TurningRings.turnsOf(b.level, b.copy.id(), seed), t), "a hand on a pulled lever turned the rings");
            List<Integer> pulls = new ArrayList<>();
            for (int i = 0; i < plan[0] - 1; i++) pulls.add(0);
            for (int i = 0; i < plan[1]; i++) pulls.add(1);
            for (int i = 0; i < plan[2]; i++) pulls.add(2);
            List<Runnable> steps = new ArrayList<>();
            int[] turns = t.clone();
            for (int k = 0; k < pulls.size(); k++) {
                int ring = pulls.get(k);
                boolean last = k == pulls.size() - 1;
                steps.add(() -> {
                    check(at(b.level, s.get(24 + ring)).getValue(PuzzleLeverBlock.NOTCH) == Notch.LEFT, "lever " + ring + " did not spring back");
                    check(!b.seal().puzzleSolved(), "solved before the last pull");
                    b.hand(p, s.get(24 + ring));
                    turns[ring] = (turns[ring] + 1) % 8;
                    if (ring < 2 && r.drag()[ring]) turns[ring + 1] = (turns[ring + 1] + 1) % 8;
                    check(Arrays.equals(TurningRings.turnsOf(b.level, b.copy.id(), seed), turns), "pull of lever " + ring + ": the rings stand at " + Arrays.toString(TurningRings.turnsOf(b.level, b.copy.id(), seed)) + ", not " + Arrays.toString(turns));
                    showsRings(b, r, turns, last, "after a pull of lever " + ring);
                });
            }
            chain(h, b, PULL_GAP, steps, () -> {
                check(b.seal().puzzleSolved(), "the answer did not solve the rings");
                // a solved room stays solved: a pull turns nothing and throws no lever
                b.hand(p, s.get(26));
                check(Arrays.equals(TurningRings.turnsOf(b.level, b.copy.id(), seed), turns) && at(b.level, s.get(26)).getValue(PuzzleLeverBlock.NOTCH) == Notch.LEFT, "a pull after the solve turned a ring");
                showsRings(b, r, turns, true, "a pull after the solve");
                // the return rolls anew: the rings at their new start, the levers at rest, unsolved
                CopySeals.bossReturned(b.level, b.copy.id());
                long seed2 = b.seal().seed();
                TurningRings.Roll r2 = TurningRings.roll(seed2);
                check(seed2 != seed && !b.seal().puzzleSolved(), "the return kept the roll or the solve");
                check(Arrays.equals(TurningRings.turnsOf(b.level, b.copy.id(), seed2), r2.start()), "the return kept the turns");
                showsRings(b, r2, r2.start(), false, "after the return");
                // a lever loaded after the roll is put back at rest by its catch-up
                PuzzleLeverBlock.setNotch(b.level, s.get(25), Notch.RIGHT, seed);
                check(PuzzleRules.catchUp(b.level, s.get(25), seed2) && at(b.level, s.get(25)).getValue(PuzzleLeverBlock.NOTCH) == Notch.LEFT, "the lever's catch-up did not put it back");
                // a removed copy is forgotten
                check(TurningRings.RULE.keeps(b.level, b.copy.id()), "the rule keeps nothing for the room's copy");
                PuzzleRules.forget(b.level, b.copy.id());
                check(!TurningRings.RULE.keeps(b.level, b.copy.id()), "the rule still keeps the removed copy");
                b.finish();
                h.succeed();
            });
        } catch (RuntimeException e) {
            b.finish();
            throw e;
        }
    }

    // ---- the shadow clock, driven ----------------------------------------------------------------------------------

    /** The stone the tablet's tile for hour {@code hour} names (the stone showing its glyph), and the one opposite it. */
    private static int shadowStone(PuzzleTestRoomGameTests.Built b, int hour) {
        int g = glyph(b.level, b.spots().get(12 + hour));
        int sun = -1;
        for (int i = 0; i < 12; i++) if (glyph(b.level, b.spots().get(i)) == g) sun = i;
        check(sun >= 0, "no stone shows the tablet's glyph for hour " + hour);
        return (sun + 6) % 12;
    }

    /** The stones lit for the hours kept ({@code kept}, a bit each), gold once solved; the tablet teal, gold once solved. */
    private static void showsClock(PuzzleTestRoomGameTests.Built b, int kept, boolean solved, String when) {
        for (int i = 0; i < 12; i++) {
            Light want = (kept >> i & 1) == 0 ? Light.DIM : solved ? Light.SOLVED : Light.LIT;
            check(light(b.level, b.spots().get(i)) == want, when + ": stone " + i + " is " + light(b.level, b.spots().get(i)) + ", not " + want);
        }
        for (int k = 0; k < 3; k++) check(light(b.level, b.spots().get(12 + k)) == (solved ? Light.SOLVED : Light.LIT), when + ": the tablet's tile " + k + " is " + light(b.level, b.spots().get(12 + k)));
    }

    private static boolean shardAt(PuzzleTestRoomGameTests.Built b, BlockPos p) {
        BlockState s = at(b.level, p);
        return s.getBlock() instanceof PuzzlePieceBlock && s.getValue(PuzzlePieceBlock.KIND) == PuzzlePieceBlock.Kind.SHARD;
    }

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void the_shadow_clock_room_takes_the_shard_on_the_shadows_in_order_starts_again_on_a_wrong_stone_and_solves_once(GameTestHelper h) {
        PuzzleTestRoomGameTests.Built b = new PuzzleTestRoomGameTests.Built(h, new BlockPos(12, 2, 1), Direction.SOUTH, "dbl_dev puzzle shadow_clock");
        try {
            b.registered(ShadowClock.ID, 28);
            List<BlockPos> s = b.spots();
            for (int i = 0; i < 12; i++) {
                check(MarkedTileBlock.isFloor(at(b.level, s.get(i))), "spot " + i + " is no floor stone");
                check(s.get(15 + i).equals(s.get(i).above()), "spot " + (15 + i) + " is not over its stone");
            }
            for (int k = 0; k < 3; k++) check(at(b.level, s.get(12 + k)).getValue(MarkedTileBlock.FACING) == Direction.NORTH, "spot " + (12 + k) + " is no tablet tile");
            BlockPos cradle = s.get(27);
            check(shardAt(b, cradle), "the shard is not in its cradle");
            long seed = b.seal().seed();
            ShadowClock.Roll r = ShadowClock.roll(seed);
            Set<Integer> shown = new HashSet<>();
            for (int i = 0; i < 12; i++) shown.add(glyph(b.level, s.get(i)));
            check(shown.size() == 12, "the stones show " + shown.size() + " glyphs");
            showsClock(b, 0, false, "the first roll");
            int[] answer = {shadowStone(b, 0), shadowStone(b, 1), shadowStone(b, 2)};
            for (int k = 0; k < 3; k++) check(answer[k] == r.shadow(k), "hour " + k + ": the tablet names stone " + answer[k] + ", the roll " + r.shadow(k));
            // a stone that is no hour's shadow
            int wrong = 0;
            while (wrong == answer[0] || wrong == answer[1] || wrong == answer[2]) wrong++;
            int bad = wrong;
            // a survival player halfway between the gnomon and the east stone: within reach of the cradle and every stone
            ServerPlayer p = b.playerBy(s.get(6));
            BlockPos n = s.get(0), south = s.get(6), east = s.get(3);
            double cx = (n.getX() + south.getX()) / 2.0, cz = (n.getZ() + south.getZ()) / 2.0;
            p.moveTo((cx + east.getX()) / 2.0 + 0.5, n.getY() + 1, (cz + east.getZ()) / 2.0 + 0.5, 0, 0);
            List<Runnable> steps = new ArrayList<>();
            // hour I: lift the shard in its cradle by hand, lay it on the first shadow
            steps.add(() -> {
                b.hand(p, cradle);
                check(PuzzlePieceBlock.holder(b.level, cradle) == p, "the hand did not lift the shard");
                check(PuzzleRules.report(b.level, p, s.get(15 + answer[0])) == PuzzleRules.Heard.HEARD, "the lay was not heard");
                check(shardAt(b, s.get(15 + answer[0])) && ShadowClock.hoursOf(b.level, b.copy.id(), seed) == 1, "the first shadow did not keep hour I");
                showsClock(b, 1 << answer[0], false, "hour I");
            });
            // a wrong stone: the hours start again, every stone red, the shard stays there
            steps.add(() -> {
                b.hand(p, s.get(15 + answer[0]));
                check(PuzzleRules.report(b.level, p, s.get(15 + bad)) == PuzzleRules.Heard.HEARD, "the wrong lay was not heard");
                check(ShadowClock.hoursOf(b.level, b.copy.id(), seed) == 0 && shardAt(b, s.get(15 + bad)), "the wrong stone kept the hours or moved the shard away");
                for (int i = 0; i < 12; i++) check(light(b.level, s.get(i)) == Light.WRONG, "stone " + i + " is " + light(b.level, s.get(i)) + " after the wrong stone");
                check(!b.seal().puzzleSolved(), "the wrong stone solved");
            });
            // hour I again, then the cradle (nothing lost), then a lay on hour I's stone at hour II: wrong, never hour I
            steps.add(() -> {
                showsClock(b, 0, false, "a second after the wrong stone");
                b.hand(p, s.get(15 + bad));
                PuzzleRules.report(b.level, p, s.get(15 + answer[0]));
                check(ShadowClock.hoursOf(b.level, b.copy.id(), seed) == 1, "hour I again was not kept");
            });
            steps.add(() -> {
                b.hand(p, s.get(15 + answer[0]));
                PuzzleRules.report(b.level, p, cradle);
                check(shardAt(b, cradle) && ShadowClock.hoursOf(b.level, b.copy.id(), seed) == 1, "the cradle lost the hour");
            });
            steps.add(() -> {
                b.hand(p, cradle);
                PuzzleRules.report(b.level, p, s.get(15 + answer[0]));
                check(ShadowClock.hoursOf(b.level, b.copy.id(), seed) == 0, "hour I's stone at hour II counted");
            });
            // the three hours in order from the cradle: the third solves
            steps.add(() -> {
                b.hand(p, s.get(15 + answer[0]));
                PuzzleRules.report(b.level, p, cradle);
                check(shardAt(b, cradle) && !b.seal().puzzleSolved(), "the shard did not go back to its cradle");
            });
            steps.add(() -> {
                b.hand(p, cradle);
                PuzzleRules.report(b.level, p, s.get(15 + answer[0]));
                check(ShadowClock.hoursOf(b.level, b.copy.id(), seed) == 1, "hour I was not kept");
            });
            steps.add(() -> {
                b.hand(p, s.get(15 + answer[0]));
                PuzzleRules.report(b.level, p, s.get(15 + answer[1]));
                check(ShadowClock.hoursOf(b.level, b.copy.id(), seed) == 2 && !b.seal().puzzleSolved(), "hour II was not kept, or it solved");
                showsClock(b, 1 << answer[0] | 1 << answer[1], false, "hour II");
            });
            steps.add(() -> {
                b.hand(p, s.get(15 + answer[1]));
                PuzzleRules.report(b.level, p, s.get(15 + answer[2]));
                check(b.seal().puzzleSolved(), "the third shadow did not solve the clock");
                showsClock(b, 1 << answer[0] | 1 << answer[1] | 1 << answer[2], true, "solved");
                // a solved room stays solved: a hand on the shard lifts nothing
                b.hand(p, s.get(15 + answer[2]));
                check(PuzzlePieceBlock.holder(b.level, s.get(15 + answer[2])) == null, "the shard was lifted after the solve");
            });
            chain(h, b, MOVE_GAP, steps, () -> {
                // the return: the shard back in its cradle, the hours cleared, a new roll shown
                CopySeals.bossReturned(b.level, b.copy.id());
                long seed2 = b.seal().seed();
                check(seed2 != seed && !b.seal().puzzleSolved(), "the return kept the roll or the solve");
                check(shardAt(b, cradle) && !shardAt(b, s.get(15 + answer[2])), "the return did not send the shard home");
                check(ShadowClock.hoursOf(b.level, b.copy.id(), seed2) == 0, "the return kept the hours");
                showsClock(b, 0, false, "after the return");
                // a shard behind its roll (loaded after the return) is sent home by its catch-up: once it is home (its
                // move over), it is laid on stone 0 and given the old roll
                h.runAfterDelay(MOVE_GAP, () -> {
                    try {
                        b.hand(p, cradle);
                        PuzzleRules.report(b.level, p, s.get(15));
                    } catch (RuntimeException e) {
                        b.finish();
                        throw e;
                    }
                });
                h.runAfterDelay(2 * MOVE_GAP, () -> {
                    try {
                        check(shardAt(b, s.get(15)), "the shard was not laid on stone 0");
                        ((PuzzlePieceBlockEntity) b.level.getBlockEntity(s.get(15))).setRoll(seed);
                        check(PuzzleRules.catchUp(b.level, s.get(15), seed2) && shardAt(b, cradle), "the shard's catch-up did not send it home");
                        check(ShadowClock.RULE.keeps(b.level, b.copy.id()), "the rule keeps nothing for the room's copy");
                        PuzzleRules.forget(b.level, b.copy.id());
                        check(!ShadowClock.RULE.keeps(b.level, b.copy.id()), "the rule still keeps the removed copy");
                        b.finish();
                        h.succeed();
                    } catch (RuntimeException e) {
                        b.finish();
                        throw e;
                    }
                });
            });
        } catch (RuntimeException e) {
            b.finish();
            throw e;
        }
    }

    // ---- tiles away, arena copies and rooms laid otherwise ---------------------------------------------------------

    private static BlockState tile(Direction facing) {
        return DungeonBlocks.MARKED_TILE.get().defaultBlockState().setValue(MarkedTileBlock.FACING, facing);
    }

    private static void loadChunks(ServerLevel level, List<BlockPos> abs) {
        Set<Long> chunks = new HashSet<>();
        for (BlockPos a : abs) chunks.add(new ChunkPos(a).toLong());
        for (long ch : chunks) MinecraftForge.EVENT_BUS.post(new ChunkEvent.Load(level.getChunk(ChunkPos.getX(ch), ChunkPos.getZ(ch)), false));
        TileCatchUp.drain(level.getServer());
    }

    /** The rings' 30 spots and the clock's 28 at test positions: the tiles and the levers or the over-stone spots and cradle. */
    private static List<BlockPos> ringSpots() {
        List<BlockPos> l = new ArrayList<>();
        for (int i = 0; i < 24; i++) l.add(new BlockPos(1 + i % 12, 1, 4 + 2 * (i / 12)));
        for (int i = 0; i < 3; i++) l.add(new BlockPos(2 + 2 * i, 2, 9));
        for (int i = 0; i < 3; i++) l.add(new BlockPos(2 + i, 3, 12));
        return l;
    }

    private static List<BlockPos> clockSpots() {
        List<BlockPos> l = new ArrayList<>();
        for (int i = 0; i < 12; i++) l.add(new BlockPos(1 + i, 1, 15));
        for (int i = 0; i < 3; i++) l.add(new BlockPos(2 + i, 3, 20));
        for (int i = 0; i < 12; i++) l.add(new BlockPos(1 + i, 2, 15));
        l.add(new BlockPos(1, 2, 18));
        return l;
    }

    /** Sets the tiles of {@code abs} (floor or wall as their rule reads them), glyph 0 and dim. */
    private static void lay(ServerLevel level, List<BlockPos> abs, boolean rings) {
        for (int i = 0; i < abs.size(); i++) {
            boolean wall = rings ? i >= 27 : i >= 12 && i < 15, floor = rings ? i < 24 : i < 12;
            if (wall || floor) level.setBlock(abs.get(i), tile(wall ? Direction.NORTH : Direction.UP), 2);
        }
    }

    @GameTest(template = EMPTY, timeoutTicks = 60)
    public void tiles_away_at_the_roll_are_shown_when_their_chunk_loads_and_an_arena_copy_or_a_room_laid_otherwise_stands_still(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (String c : List.of("rings", "clock", "rings arena", "clock arena", "rings short", "clock misplaced")) {
            boolean rings = c.startsWith("rings"), arena = c.endsWith("arena"), shown = !c.contains(" ");
            String id = rings ? TurningRings.ID : ShadowClock.ID;
            List<BlockPos> rel = new ArrayList<>(rings ? ringSpots() : clockSpots());
            if (c.equals("rings short")) rel.remove(rel.size() - 1);
            if (c.equals("clock misplaced")) rel.set(15, rel.get(15).east());
            TurningPlinthGameTests.Room room = new TurningPlinthGameTests.Room(h, id, arena, CopySealGameTests.wholeBox(h), List.of());
            try {
                room.index.remove(room.copy.id());
                List<BlockPos> abs = new ArrayList<>();
                for (BlockPos p : rel) abs.add(h.absolutePos(p));
                DungeonCopy copy = room.index.register(CopySealGameTests.wholeBox(h), arena, List.of(), null, List.of(), new CopyParts(List.of(), null, null, List.of(), id, abs));
                lay(level, abs, rings);
                long seed = room.index.seal(copy.id()).seed();
                // the tiles were away at the roll: the reset finds them later, as their chunk loads
                loadChunks(level, abs);
                ServerPlayer p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
                for (BlockPos a : abs) PuzzleRules.report(level, p, a);
                int tiles = rings ? 24 : 12;
                for (int i = 0; i < tiles; i++) {
                    BlockPos a = abs.get(i);
                    if (!shown) {
                        check(glyph(level, a) == 0 && light(level, a) == Light.DIM, c + ": the tile at " + a + " was set: " + at(level, a));
                        continue;
                    }
                    int want = rings ? TurningRings.roll(seed).glyph(i / 8, TurningRings.roll(seed).start()[i / 8], i % 8) : ShadowClock.roll(seed).glyphs()[i];
                    check(glyph(level, a) == want, c + ": tile " + i + " shows " + glyph(level, a) + " after its chunk loaded, not " + want);
                }
                BlockPos last = abs.get(rings ? 27 : 12);
                if (shown) check(light(level, last) == Light.LIT, c + ": the " + (rings ? "keystone" : "tablet") + " was not shown: " + at(level, last));
                check(!room.index.seal(copy.id()).puzzleSolved(), c + ": solved");
                room.index.remove(copy.id());
                PuzzleRules.forget(level, copy.id());
            } finally {
                room.finish();
            }
        }
        h.succeed();
    }

    /** The rules are registered under their ids (what the structures name in the Shard Circle's pool). */
    @GameTest(template = EMPTY)
    public void the_rules_are_registered_under_the_pool_s_names(GameTestHelper h) {
        PuzzleRule rings = PuzzleRules.rule("turning_rings"), clock = PuzzleRules.rule("shadow_clock");
        check(rings == TurningRings.RULE && clock == ShadowClock.RULE, "the rules are not registered as turning_rings and shadow_clock");
        check(TurningRings.SPOTS == 30 && ShadowClock.SPOTS == 28, "the rooms take " + TurningRings.SPOTS + " and " + ShadowClock.SPOTS + " spots");
        h.succeed();
    }
}
