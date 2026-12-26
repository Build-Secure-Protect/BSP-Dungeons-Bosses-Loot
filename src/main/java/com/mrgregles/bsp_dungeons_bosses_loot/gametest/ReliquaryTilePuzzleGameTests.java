package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.DungeonBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock.Light;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.FoundersStars;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.GlyphMurals;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.TileProgress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * DBL-2f1: the glyph murals (relPA) and the founders' stars (relPE), the two puzzles of Marked Tiles only (D555 to D560).
 * Every roll over 2,000 seeds is checked as the page rolls it; each puzzle is driven in its {@code /dbl_dev puzzle} room by
 * a survival player's steps (reported as {@code MarkedTileSteps} reports them, and once through a real step): the right
 * order, a wrong step, lanterns lit and put out, the solve once, a solved room that stays solved, and the return rolling
 * anew. Tiles that were away at the return are set when their chunk loads (D560), the progress is kept in saved data, an
 * arena copy's tiles stand still (D286), a room laid otherwise shows nothing, and a removed copy is forgotten.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class ReliquaryTilePuzzleGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final int SEEDS = 2000;

    // ---- the rolls -------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public void every_glyph_murals_roll_has_four_glyphs_in_order_two_more_and_every_step_on_the_floor(GameTestHelper h) {
        Set<String> orders = new HashSet<>();
        Set<Integer> used = new HashSet<>();
        for (long seed = 0; seed < SEEDS; seed++) {
            GlyphMurals.Roll r = GlyphMurals.roll(seed * 0x9E3779B97F4A7C15L + 7);
            check(r.order().length == 4 && r.floor().length == 9, "seed " + seed + ": the roll has " + r.order().length + " and " + r.floor().length);
            int[] count = new int[MarkedTileBlock.GLYPHS];
            for (int g : r.floor()) {
                check(g >= 0 && g < MarkedTileBlock.GLYPHS, "seed " + seed + ": glyph " + g);
                count[g]++;
            }
            Set<Integer> distinct = new HashSet<>();
            for (int i = 0; i < 4; i++) {
                distinct.add(r.order()[i]);
                // the first three twice, the fourth once: every step of the order has its tile (the page's roll)
                check(count[r.order()[i]] == (i < 3 ? 2 : 1), "seed " + seed + ": the order's glyph " + i + " lies on " + count[r.order()[i]] + " tiles");
            }
            check(distinct.size() == 4, "seed " + seed + ": the order repeats a glyph");
            int others = 0, kinds = 0;
            for (int g = 0; g < MarkedTileBlock.GLYPHS; g++) {
                if (count[g] > 0) kinds++;
                if (count[g] > 0 && !distinct.contains(g)) {
                    check(count[g] == 1, "seed " + seed + ": the decoy " + g + " lies on " + count[g] + " tiles");
                    others++;
                }
            }
            check(others == 2 && kinds == 6, "seed " + seed + ": the floor shows " + kinds + " glyphs, " + others + " decoys");
            orders.add(r.order()[0] + "," + r.order()[1] + "," + r.order()[2] + "," + r.order()[3]);
            for (int g : r.order()) used.add(g);
            GlyphMurals.Roll again = GlyphMurals.roll(seed * 0x9E3779B97F4A7C15L + 7);
            check(java.util.Arrays.equals(again.order(), r.order()) && java.util.Arrays.equals(again.floor(), r.floor()), "seed " + seed + ": the roll is not the same twice");
        }
        // six of all sixteen (D556), not the page's fixed six
        check(used.size() == MarkedTileBlock.GLYPHS, "only " + used.size() + " glyphs ever came in an order");
        check(orders.size() > SEEDS * 9 / 10, "only " + orders.size() + " orders in " + SEEDS + " seeds");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void every_founders_stars_roll_picks_four_to_six_of_the_ceiling_tiles(GameTestHelper h) {
        int[] sizes = new int[7];
        for (int pairs : new int[]{FoundersStars.MIN_PAIRS, 25, FoundersStars.MAX_PAIRS}) {
            Set<Long> patterns = new HashSet<>();
            for (long seed = 0; seed < SEEDS; seed++) {
                long s = FoundersStars.stars(seed * 0xC2B2AE3D27D4EB4FL + 3, pairs);
                int k = Long.bitCount(s);
                check(k >= 4 && k <= 6, pairs + " pairs, seed " + seed + ": " + k + " stars");
                check(pairs == 64 || s >>> pairs == 0, pairs + " pairs, seed " + seed + ": a star past the last tile");
                check(s == FoundersStars.stars(seed * 0xC2B2AE3D27D4EB4FL + 3, pairs), "the stars are not the same twice");
                if (pairs == 25) sizes[k]++;
                patterns.add(s);
            }
            // every pattern there is, where there are fewer than the seeds (336 for nine pairs)
            long possible = choose(pairs, 4) + choose(pairs, 5) + choose(pairs, 6);
            check(possible < SEEDS ? patterns.size() == possible : patterns.size() > SEEDS * 9 / 10, pairs + " pairs: only " + patterns.size() + " patterns of " + possible);
        }
        for (int k = 4; k <= 6; k++) check(sizes[k] > SEEDS / 5, k + " stars came " + sizes[k] + " times in " + SEEDS);
        h.succeed();
    }

    private static long choose(int n, int k) {
        long c = 1;
        for (int i = 0; i < k; i++) c = c * (n - i) / (i + 1);
        return c;
    }

    // ---- the glyph murals, driven ----------------------------------------------------------------------------------

    private static BlockState at(ServerLevel level, BlockPos p) {
        return level.getBlockState(p);
    }

    private static Light light(ServerLevel level, BlockPos p) {
        return at(level, p).getValue(MarkedTileBlock.LIGHT);
    }

    private static int glyph(ServerLevel level, BlockPos p) {
        return at(level, p).getValue(MarkedTileBlock.GLYPH);
    }

    private static List<BlockPos> floor(PuzzleTestRoomGameTests.Built b) {
        return b.spots().subList(20, 29);
    }

    /** The murals and the floor show roll {@code r}, the stepped tiles (a bit each) teal, all gold once solved. */
    private static void showsMurals(PuzzleTestRoomGameTests.Built b, GlyphMurals.Roll r, int stepped, boolean solved, String when) {
        List<BlockPos> s = b.spots();
        for (int m = 0; m < 4; m++) {
            BlockPos g = s.get(m * 5);
            check(glyph(b.level, g) == r.order()[m], when + ": mural " + (m + 1) + " shows glyph " + glyph(b.level, g) + ", not " + r.order()[m]);
            check(light(b.level, g) == (solved ? Light.SOLVED : Light.LIT), when + ": mural " + (m + 1) + "'s glyph is " + light(b.level, g));
            for (int t = 0; t < 4; t++) {
                Light want = t > m ? Light.DIM : solved ? Light.SOLVED : Light.HALF;
                check(light(b.level, s.get(m * 5 + 1 + t)) == want, when + ": mural " + (m + 1) + "'s tally tile " + t + " is " + light(b.level, s.get(m * 5 + 1 + t)) + ", not " + want);
            }
        }
        List<BlockPos> f = floor(b);
        for (int i = 0; i < 9; i++) {
            check(glyph(b.level, f.get(i)) == r.floor()[i], when + ": floor tile " + i + " shows " + glyph(b.level, f.get(i)) + ", not " + r.floor()[i]);
            Light want = solved ? Light.SOLVED : (stepped >> i & 1) != 0 ? Light.LIT : Light.DIM;
            check(light(b.level, f.get(i)) == want, when + ": floor tile " + i + " is " + light(b.level, f.get(i)) + ", not " + want);
        }
    }

    /** A floor tile showing {@code glyph}, not one of {@code skip} (a bit each); -1 when none. */
    private static int tileOf(GlyphMurals.Roll r, int glyph, int skip) {
        for (int i = 0; i < 9; i++) if (r.floor()[i] == glyph && (skip >> i & 1) == 0) return i;
        return -1;
    }

    private static void step(PuzzleTestRoomGameTests.Built b, ServerPlayer p, BlockPos tile) {
        check(PuzzleRules.report(b.level, p, tile) == PuzzleRules.Heard.HEARD, "the step on " + tile + " was not heard");
    }

    /** {@code player} stands on the floor tile at {@code abs}, as a move leaves them, then has their tick (a real step). */
    private static void stand(ServerPlayer player, BlockPos abs) {
        player.moveTo(abs.getX() + 0.5, abs.getY() + 1.0, abs.getZ() + 0.5, 0f, 0f);
        player.move(MoverType.SELF, new Vec3(0, -0.1, 0));
        check(player.onGround() && player.getOnPos().equals(abs), "the test player does not stand on " + abs + ": on " + player.getOnPos());
        MinecraftForge.EVENT_BUS.post(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void the_glyph_murals_room_shows_its_order_a_wrong_step_starts_again_and_the_order_solves_once(GameTestHelper h) {
        PuzzleTestRoomGameTests.Built b = new PuzzleTestRoomGameTests.Built(h, new BlockPos(12, 2, 1), Direction.SOUTH, "dbl_dev puzzle glyph_murals");
        try {
            b.registered(GlyphMurals.ID, GlyphMurals.SPOTS);
            for (int i = 0; i < 20; i++) check(at(b.level, b.spots().get(i)).getValue(MarkedTileBlock.FACING) == Direction.NORTH, "spot " + i + " is no mural tile facing the caller");
            for (BlockPos f : floor(b)) check(MarkedTileBlock.isFloor(at(b.level, f)), "a floor spot is no floor tile");
            long seed = b.seal().seed();
            GlyphMurals.Roll r = GlyphMurals.roll(seed);
            showsMurals(b, r, 0, false, "the first roll");
            ServerPlayer p = b.playerBy(b.ahead(3));
            // the first step, a real one: the player stands on the tile of the order's first glyph
            int first = tileOf(r, r.order()[0], 0);
            stand(p, floor(b).get(first));
            check(GlyphMurals.stepsTaken(b.level, b.copy.id(), seed) == 1, "the real step on the first glyph was not taken");
            showsMurals(b, r, 1 << first, false, "after the first step");
            // a hand on a mural answers nothing
            check(PuzzleRules.report(b.level, p, b.spots().get(0)) == PuzzleRules.Heard.HEARD, "the hand on a mural was not heard");
            showsMurals(b, r, 1 << first, false, "after a hand on a mural");
            // the other tile of the first glyph is wrong now (D557): every floor tile red, and the order starts again
            int again = tileOf(r, r.order()[0], 1 << first);
            step(b, p, floor(b).get(again));
            check(GlyphMurals.stepsTaken(b.level, b.copy.id(), seed) == 0, "the wrong step kept the order going (or counted as the first step)");
            for (BlockPos f : floor(b)) check(light(b.level, f) == Light.WRONG, "a floor tile is " + light(b.level, f) + " after the wrong step, not red");
            check(!b.index.seal(b.copy.id()).puzzleSolved(), "the wrong step solved the puzzle");
            h.runAfterDelay(MarkedTileBlock.WRONG_TICKS + 5, () -> {
                try {
                    showsMurals(b, r, 0, false, "a second after the wrong step");
                    // the whole order: the fourth step solves
                    int stepped = 0;
                    for (int s = 0; s < 4; s++) {
                        check(!b.index.seal(b.copy.id()).puzzleSolved(), "solved after only " + s + " steps");
                        int k = tileOf(r, r.order()[s], stepped);
                        step(b, p, floor(b).get(k));
                        stepped |= 1 << k;
                        if (s < 3) showsMurals(b, r, stepped, false, "after step " + (s + 1));
                    }
                    check(b.index.seal(b.copy.id()).puzzleSolved(), "the order did not solve the puzzle");
                    showsMurals(b, r, stepped, true, "solved");
                    // a solved room stays solved: a later step changes nothing
                    for (int i = 0; i < 9; i++) step(b, p, floor(b).get(i));
                    showsMurals(b, r, stepped, true, "steps after the solve");
                    // the return rolls anew: new glyphs, the floor dim, unsolved, no steps
                    CopySeals.bossReturned(b.level, b.copy.id());
                    long seed2 = b.seal().seed();
                    check(seed2 != seed && !b.index.seal(b.copy.id()).puzzleSolved(), "the return kept the roll or the solve");
                    showsMurals(b, GlyphMurals.roll(seed2), 0, false, "after the return");
                    check(GlyphMurals.stepsTaken(b.level, b.copy.id(), seed2) == 0, "the return kept the steps");
                    // a removed copy is forgotten
                    check(GlyphMurals.RULE.keeps(b.level, b.copy.id()), "the rule keeps nothing for the room's copy");
                    PuzzleRules.forget(b.level, b.copy.id());
                    check(!GlyphMurals.RULE.keeps(b.level, b.copy.id()), "the rule still keeps the removed copy");
                    b.finish();
                    h.succeed();
                } catch (RuntimeException e) {
                    b.finish();
                    throw e;
                }
            });
        } catch (RuntimeException e) {
            b.finish();
            throw e;
        }
    }

    /** Sets every spot's tile to glyph 0 and dim, as tiles that were away at the return would stand. */
    private static void stale(ServerLevel level, List<BlockPos> spots) {
        for (BlockPos p : spots) {
            BlockState s = at(level, p);
            level.setBlock(p, s.setValue(MarkedTileBlock.GLYPH, 0).setValue(MarkedTileBlock.LIGHT, Light.DIM), 2);
        }
    }

    /** Posts a chunk load for every chunk the room touches, as the game does when they load. */
    private static void loadChunks(PuzzleTestRoomGameTests.Built b) {
        Set<Long> done = new HashSet<>();
        for (BlockPos p : b.spots()) {
            ChunkPos c = new ChunkPos(p);
            if (done.add(c.toLong())) MinecraftForge.EVENT_BUS.post(new ChunkEvent.Load(b.level.getChunk(c.x, c.z), false));
        }
    }

    @GameTest(template = EMPTY, timeoutTicks = 120)
    public void glyph_mural_tiles_away_at_the_return_are_shown_when_their_chunk_loads_with_the_steps_kept(GameTestHelper h) {
        PuzzleTestRoomGameTests.Built b = new PuzzleTestRoomGameTests.Built(h, new BlockPos(1, 2, 12), Direction.EAST, "dbl_dev puzzle glyph_murals");
        try {
            b.registered(GlyphMurals.ID, GlyphMurals.SPOTS);
            long seed = b.seal().seed();
            GlyphMurals.Roll r = GlyphMurals.roll(seed);
            ServerPlayer p = b.playerBy(b.ahead(3));
            int a = tileOf(r, r.order()[0], 0), c = tileOf(r, r.order()[1], 1 << a);
            step(b, p, floor(b).get(a));
            step(b, p, floor(b).get(c));
            stale(b.level, b.spots());
            // the progress is saved: written out and read back, it is the same
            TileProgress data = TileProgress.get(b.level, GlyphMurals.DATA);
            TileProgress read = TileProgress.load(data.save(new CompoundTag()));
            check(read.of(b.copy.id(), seed) == data.of(b.copy.id(), seed) && data.of(b.copy.id(), seed) != 0, "the steps did not survive a save");
            loadChunks(b);
            h.runAfterDelay(2, () -> {
                try {
                    showsMurals(b, r, 1 << a | 1 << c, false, "after the chunks loaded");
                    // the next step goes on from the kept steps
                    step(b, p, floor(b).get(tileOf(r, r.order()[2], 1 << a | 1 << c)));
                    check(GlyphMurals.stepsTaken(b.level, b.copy.id(), seed) == 3, "the order did not go on after the catch-up");
                    b.finish();
                    h.succeed();
                } catch (RuntimeException e) {
                    b.finish();
                    throw e;
                }
            });
        } catch (RuntimeException e) {
            b.finish();
            throw e;
        }
    }

    // ---- the founders' stars, driven -------------------------------------------------------------------------------

    /** The ceiling shows {@code stars}, the floor {@code lit}; gold once solved. */
    private static void showsStars(PuzzleTestRoomGameTests.Built b, long stars, long lit, boolean solved, String when) {
        List<BlockPos> s = b.spots();
        for (int i = 0; i < 25; i++) {
            BlockPos c = s.get(i), f = s.get(25 + i);
            check(glyph(b.level, c) == FoundersStars.STAR_GLYPH && glyph(b.level, f) == FoundersStars.LANTERN_GLYPH, when + ": pair " + i + " shows the wrong glyphs");
            Light wc = (stars >> i & 1) == 0 ? Light.DIM : solved ? Light.SOLVED : Light.HALF;
            Light wf = (lit >> i & 1) == 0 ? Light.DIM : solved ? Light.SOLVED : Light.LIT;
            check(light(b.level, c) == wc, when + ": ceiling tile " + i + " is " + light(b.level, c) + ", not " + wc);
            check(light(b.level, f) == wf, when + ": lantern " + i + " is " + light(b.level, f) + ", not " + wf);
        }
    }

    @GameTest(template = EMPTY, timeoutTicks = 120)
    public void the_founders_stars_room_lights_and_puts_out_lanterns_and_only_the_stars_solve(GameTestHelper h) {
        PuzzleTestRoomGameTests.Built b = new PuzzleTestRoomGameTests.Built(h, new BlockPos(1, 2, 12), Direction.EAST, "dbl_dev puzzle founders_stars");
        try {
            b.registered(FoundersStars.ID, 50);
            List<BlockPos> s = b.spots();
            for (int i = 0; i < 25; i++) {
                check(at(b.level, s.get(i)).getValue(MarkedTileBlock.FACING) == Direction.DOWN, "spot " + i + " is no ceiling tile");
                // each lantern directly under its star (D558), the room turned east
                BlockPos c = s.get(i), f = s.get(25 + i);
                check(MarkedTileBlock.isFloor(at(b.level, f)) && f.getX() == c.getX() && f.getZ() == c.getZ() && f.getY() < c.getY(), "lantern " + i + " is not under its ceiling tile");
            }
            long seed = b.seal().seed(), stars = FoundersStars.stars(seed, 25);
            showsStars(b, stars, 0, false, "the first roll");
            ServerPlayer p = b.playerBy(b.ahead(3));
            int off = Long.numberOfTrailingZeros(~stars);
            // a lantern not under a star lights, and goes out again
            step(b, p, s.get(25 + off));
            showsStars(b, stars, 1L << off, false, "one lantern lit");
            // a ceiling tile answers nothing
            step(b, p, s.get(0));
            showsStars(b, stars, 1L << off, false, "after a step reported on the ceiling");
            // every star's lantern while the wrong one is lit: not solved
            for (int i = 0; i < 25; i++) if ((stars >> i & 1) != 0) step(b, p, s.get(25 + i));
            check(!b.index.seal(b.copy.id()).puzzleSolved(), "the stars and one more lantern solved the puzzle");
            showsStars(b, stars, stars | 1L << off, false, "the stars and one more");
            // putting it out solves
            step(b, p, s.get(25 + off));
            check(b.index.seal(b.copy.id()).puzzleSolved(), "the stars' lanterns did not solve the puzzle");
            showsStars(b, stars, stars, true, "solved");
            for (int i = 0; i < 25; i++) step(b, p, s.get(25 + i));
            showsStars(b, stars, stars, true, "steps after the solve");
            // the return: new stars, every lantern out
            CopySeals.bossReturned(b.level, b.copy.id());
            long seed2 = b.seal().seed();
            check(seed2 != seed && !b.index.seal(b.copy.id()).puzzleSolved(), "the return kept the roll or the solve");
            showsStars(b, FoundersStars.stars(seed2, 25), 0, false, "after the return");
            // the catch-up: tiles away at the return are shown when their chunks load, the lit lantern kept
            step(b, p, s.get(25 + off));
            long lit = FoundersStars.litOf(b.level, b.copy.id(), seed2);
            stale(b.level, s);
            loadChunks(b);
            h.runAfterDelay(2, () -> {
                try {
                    showsStars(b, FoundersStars.stars(seed2, 25), lit, false, "after the chunks loaded");
                    check(lit == 1L << off, "the lit lanterns are " + Long.toBinaryString(lit));
                    PuzzleRules.forget(b.level, b.copy.id());
                    check(!FoundersStars.RULE.keeps(b.level, b.copy.id()), "the rule still keeps the removed copy");
                    b.finish();
                    h.succeed();
                } catch (RuntimeException e) {
                    b.finish();
                    throw e;
                }
            });
        } catch (RuntimeException e) {
            b.finish();
            throw e;
        }
    }

    // ---- arena copies and rooms laid otherwise ----------------------------------------------------------------------

    private static BlockState tile(Direction facing) {
        return DungeonBlocks.MARKED_TILE.get().defaultBlockState().setValue(MarkedTileBlock.FACING, facing);
    }

    @GameTest(template = EMPTY, timeoutTicks = 60)
    public void in_an_arena_copy_or_a_room_laid_otherwise_the_tiles_stand_still(GameTestHelper h) {
        // the murals: twenty wall tiles and nine floor tiles; the stars: a 3 by 3 under a 3 by 3 ceiling
        List<BlockPos> murals = new ArrayList<>(), stars = new ArrayList<>();
        for (int i = 0; i < 20; i++) murals.add(new BlockPos(1 + i, 3, 2));
        for (int i = 0; i < 9; i++) murals.add(new BlockPos(2 + 2 * (i % 3), 1, 5 + 2 * (i / 3)));
        for (int i = 0; i < 9; i++) stars.add(new BlockPos(2 + 2 * (i % 3), 6, 14 + 2 * (i / 3)));
        for (int i = 0; i < 9; i++) stars.add(new BlockPos(2 + 2 * (i % 3), 1, 14 + 2 * (i / 3)));
        List<String> cases = List.of("murals arena", "stars arena", "murals short", "stars misplaced");
        for (String c : cases) {
            boolean arena = c.endsWith("arena");
            boolean m = c.startsWith("murals");
            List<BlockPos> spots = new ArrayList<>(m ? murals : stars);
            if (c.equals("murals short")) spots.remove(spots.size() - 1);
            if (c.equals("stars misplaced")) spots.set(17, spots.get(17).east());
            TurningPlinthGameTests.Room room = new TurningPlinthGameTests.Room(h, m ? GlyphMurals.ID : FoundersStars.ID, arena, CopySealGameTests.wholeBox(h), List.of());
            ServerLevel level = h.getLevel();
            try {
                // a copy with these spots only: re-register it with them
                room.index.remove(room.copy.id());
                List<BlockPos> abs = new ArrayList<>();
                for (BlockPos p : spots) abs.add(h.absolutePos(p));
                var copy = room.index.register(CopySealGameTests.wholeBox(h), arena, List.of(), null, List.of(),
                        new com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyParts(List.of(), null, null, List.of(), m ? GlyphMurals.ID : FoundersStars.ID, abs));
                for (int i = 0; i < abs.size(); i++) {
                    boolean wall = m && i < 20, ceiling = !m && i < abs.size() / 2;
                    level.setBlock(abs.get(i), tile(wall ? Direction.NORTH : ceiling ? Direction.DOWN : Direction.UP), 2);
                }
                long seed = room.index.seal(copy.id()).seed();
                (m ? (com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRule) GlyphMurals.RULE : FoundersStars.RULE).reset(level, copy, seed);
                ServerPlayer p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
                for (BlockPos a : abs) PuzzleRules.report(level, p, a);
                Set<Long> chunks = new HashSet<>();
                for (BlockPos a : abs) chunks.add(new ChunkPos(a).toLong());
                for (long ch : chunks) MinecraftForge.EVENT_BUS.post(new ChunkEvent.Load(level.getChunk(ChunkPos.getX(ch), ChunkPos.getZ(ch)), false));
                com.mrgregles.bsp_dungeons_bosses_loot.puzzle.TileCatchUp.drain(level.getServer());
                for (BlockPos a : abs) {
                    check(glyph(level, a) == 0 && light(level, a) == Light.DIM, c + ": the tile at " + a + " was set: " + at(level, a));
                }
                check(!room.index.seal(copy.id()).puzzleSolved(), c + ": solved");
                room.index.remove(copy.id());
            } finally {
                room.finish();
            }
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 60)
    public void a_room_in_a_later_chunk_of_its_copy_is_shown_when_that_chunk_loads(GameTestHelper h) {
        // the copy's bounds start in the test's first chunk column; its stars lie sixteen blocks or more further east, so
        // their chunk is never the bounds' first one
        List<BlockPos> rel = new ArrayList<>();
        for (int i = 0; i < 9; i++) rel.add(new BlockPos(17 + 2 * (i % 3), 6, 14 + 2 * (i / 3)));
        for (int i = 0; i < 9; i++) rel.add(new BlockPos(17 + 2 * (i % 3), 1, 14 + 2 * (i / 3)));
        TurningPlinthGameTests.Room room = new TurningPlinthGameTests.Room(h, FoundersStars.ID, false, CopySealGameTests.wholeBox(h), rel);
        ServerLevel level = h.getLevel();
        try {
            List<BlockPos> abs = room.copy.parts().puzzleSpots();
            for (int i = 0; i < abs.size(); i++) level.setBlock(abs.get(i), tile(i < 9 ? Direction.DOWN : Direction.UP), 2);
            ChunkPos first = new ChunkPos(room.copy.box().minX() >> 4, room.copy.box().minZ() >> 4);
            Set<Long> chunks = new HashSet<>();
            for (BlockPos a : abs) chunks.add(new ChunkPos(a).toLong());
            check(!chunks.contains(first.toLong()), "the room lies in its copy's first chunk");
            for (long ch : chunks) MinecraftForge.EVENT_BUS.post(new ChunkEvent.Load(level.getChunk(ChunkPos.getX(ch), ChunkPos.getZ(ch)), false));
            com.mrgregles.bsp_dungeons_bosses_loot.puzzle.TileCatchUp.drain(level.getServer());
            long stars = FoundersStars.stars(room.seed(), 9);
            for (int i = 0; i < 9; i++) {
                Light want = (stars >> i & 1) != 0 ? Light.HALF : Light.DIM;
                check(glyph(level, abs.get(i)) == FoundersStars.STAR_GLYPH && light(level, abs.get(i)) == want, "ceiling tile " + i + " was not shown: " + at(level, abs.get(i)));
            }
            h.succeed();
        } finally {
            room.finish();
        }
    }
}
