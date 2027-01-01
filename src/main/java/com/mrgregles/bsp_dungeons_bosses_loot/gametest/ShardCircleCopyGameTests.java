package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock.Light;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.guard.GuardKinds;
import com.mrgregles.bsp_dungeons_bosses_loot.guard.Guards;
import com.mrgregles.bsp_dungeons_bosses_loot.place.PlaceCommands;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.LightOfTheShard;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.ShadowClock;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.TurningRings;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRecord;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapNearby;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * The Shard Circle placed (DBL-8c3a; D599, D603, D604): whole copies of its four forms, each turned its own way, each
 * registered once with every part as recorded (one Legendary chest on the altar's step, chests, trap spots, guard spots,
 * vault doors, every puzzle spot showing its rule's first look, the rolled ore and no other, the seal line naming the
 * puzzle, turn and palette) and its guards the Shard Circle's own zombies and skeletons; the arena form registered as an
 * arena copy; and each puzzle of the pool solved in a version of its own by a survival player's hands.
 *
 * <ul>
 * <li>Versions 1, 2 and 3 and the arena form placed whole, turned none, a quarter clockwise, half round and a quarter
 * anticlockwise, each with its own puzzle and palette (far slots 410 to 413); the arena form registered as an arena copy
 * (slot 414).</li>
 * <li>D604: version 1's light of the shard, version 2's turning rings and version 3's shadow clock solved by hand, each copy
 * turned otherwise than above (slots 415 to 417).</li>
 * </ul>
 * Since DBL-T1 (D590) no far-land test depends on where the test server lays it out, so the batch takes any name.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class ShardCircleCopyGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    static final String BATCH = "dbl_shard_circle_copies";
    /** D603: the Shard Circle's own placeholder guards. */
    static final Set<EntityType<?>> GUARDS = Set.of(EntityType.ZOMBIE, EntityType.SKELETON);
    /** A pull lever is busy for its throw, its hold and its swing back (6 + 12 + 6 ticks); a few ticks' margin. */
    private static final int PULL_GAP = 28;
    /** A piece's move takes 12 ticks; a few ticks' margin. */
    private static final int MOVE_GAP = 24;

    static String form(String name) {
        return "shard_circle/" + name;
    }

    // ---- the four forms placed whole -----------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = BATCH)
    public void version_1_placed_whole_registers_once_with_every_part_and_its_ore_as_recorded(GameTestHelper h) {
        whole(h, 0, 410);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = BATCH)
    public void version_2_turned_a_quarter_clockwise_placed_whole_registers_once_with_every_part_and_its_ore_as_recorded(GameTestHelper h) {
        whole(h, 1, 411);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = BATCH)
    public void version_3_turned_half_round_placed_whole_registers_once_with_every_part_and_its_ore_as_recorded(GameTestHelper h) {
        whole(h, 2, 412);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = BATCH)
    public void the_arena_form_turned_a_quarter_anticlockwise_placed_whole_registers_once_with_every_part_and_no_ore(GameTestHelper h) {
        whole(h, 3, 413);
    }

    /**
     * Form {@code k} of {@link ShardCircleFileGameTests#FORMS} turned {@code k} quarters clockwise, rolling puzzle {@code k}
     * of the pool (the arena form the first again) and palette {@code k} (the arena form the second), so every puzzle,
     * palette and turn is placed; checked as {@link CarversDeepCopyGameTests#whole} checks a copy, every cell against the page
     * turned; its guards the Shard Circle's own kinds (D603).
     */
    private static void whole(GameTestHelper h, int k, int slot) {
        String form = form(ShardCircleFileGameTests.FORMS.get(k));
        int puzzle = k % 3, palette = (k + k / 3) % 3;
        CarversDeepCopyGameTests.whole(h, form, () -> new CarversDeepCopyGameTests.Placed(h, form, r -> r.puzzle() == puzzle && r.palette() == palette, slot, 0, k),
                CarversDeepCopyGameTests.Placed::placeAll, p -> {
                    check(p.piece.rolls().puzzle() == puzzle && p.piece.rolls().palette() == palette && p.piece.rolls().turn() == k, form + " rolled " + p.piece.rolls());
                    List<EntityType<?>> kinds = GuardKinds.of(p.level, p.key());
                    check(kinds.size() == 2 && Set.copyOf(kinds).equals(GUARDS), form + "'s guards are " + kinds + ", not a zombie and a skeleton");
                });
    }

    /** D599: {@code /dbl place shard_circle} offers the four forms by their names. */
    @GameTest(template = EMPTY, batch = BATCH)
    public void the_place_command_offers_the_shard_circles_three_versions_and_its_arena_form(GameTestHelper h) {
        Map<String, ResourceLocation> forms = PlaceCommands.formNames(h.getLevel(), "shard_circle");
        check(forms.keySet().equals(Set.copyOf(ShardCircleFileGameTests.FORMS)), "the place command offers " + forms.keySet());
        for (Map.Entry<String, ResourceLocation> e : forms.entrySet()) {
            check(e.getValue().equals(new ResourceLocation(BspDungeonsBossesLoot.MODID, "shard_circle_" + e.getKey())), e.getKey() + " places " + e.getValue());
        }
        h.succeed();
    }

    /**
     * D599, D433: the arena form registered as an arena copy (as BSP-Region Guard's placement will register one, DBL-6) is
     * never sealed and not registered again by the registrar; no guard spot waits and a survival player at each wakes none;
     * its Legendary chest opens to a survival hand; a hand on a mirror turns nothing and the rule keeps nothing (D286), and
     * every puzzle spot stands as the copy wrote it.
     */
    @GameTest(template = EMPTY, timeoutTicks = 900, batch = BATCH)
    public void the_arena_form_registered_as_an_arena_opens_wakes_no_guard_and_its_mirrors_stand_still(GameTestHelper h) {
        CarversDeepCopyGameTests.Placed[] c = new CarversDeepCopyGameTests.Placed[1];
        DungeonCopy[] arena = new DungeonCopy[1];
        String form = form("arena");
        h.startSequence()
                .thenExecute(() -> {
                    c[0] = null;
                    CarversDeepCopyGameTests.Placed p = new CarversDeepCopyGameTests.Placed(h, form, r -> r.puzzle() == 0, 414, 0);
                    c[0] = p;
                    p.placeAll(); // offers the record to the registrar's queue, drained at the end of the next tick
                    CopyRecord r = p.record();
                    arena[0] = CopyIndex.get(p.level).register(p.key(), r.box(), true, r.spots(), r.entrance(), r.rooms(), r.parts(), r.guards());
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    check(c[0] != null && arena[0] != null, "the arena copy was not placed");
                    CarversDeepCopyGameTests.Placed p = c[0];
                    try {
                        CopyIndex index = CopyIndex.get(p.level);
                        DungeonCopy copy = p.registered();
                        check(copy.id() == arena[0].id() && copy.arena(), "the registrar registered the arena's record again as " + copy);
                        check(index.all().stream().filter(o -> o.box().intersects(p.box)).count() == 1, "two copies stand in the arena's box");
                        check(!index.isSealed(copy.id()), "the arena copy is sealed");
                        check(LightOfTheShard.ID.equals(copy.parts().puzzle()), "the arena copy rolled " + copy.parts().puzzle());
                        check(!index.guardSpots(copy.id()).isEmpty() && index.guardSpots(copy.id()).size() == p.file.parts.guards().length && index.waitingGuardSpots(copy.id()).isEmpty(),
                                "the arena copy's guard spots wait");
                        for (BlockPos spot : index.guardSpots(copy.id())) {
                            ServerPlayer near = p.player(spot);
                            TrapNearby.addPlayerForTests(near, AABB.of(p.box));
                            try {
                                check(Guards.wake(p.level) == 0, "a player at " + spot + " woke an arena copy's guards");
                            } finally {
                                TrapNearby.removePlayerForTests(near);
                            }
                        }
                        check(p.level.getEntitiesOfClass(Mob.class, AABB.of(p.box), m -> Guards.markOf(m) != null).isEmpty(), "the arena copy has guards");
                        BlockPos chest = copy.parts().legendaryChest();
                        ServerPlayer opener = p.player(chest.relative(p.file.parts.altar().facing()));
                        CarversDeepCopyGameTests.hand(p.level, opener, chest, Direction.UP);
                        check(opener.containerMenu != opener.inventoryMenu, "the arena's Legendary chest did not open to a survival hand");
                        opener.closeContainer();
                        // a hand on a mirror turns nothing, and the rule keeps nothing for the arena
                        List<BlockPos> spots = copy.parts().puzzleSpots();
                        BlockPos mirror = spots.get(1);
                        BlockState before = p.level.getBlockState(mirror);
                        check(before.getBlock() instanceof TurningPlinthBlock && before.getValue(TurningPlinthBlock.TOP) == TurningPlinthBlock.Top.MIRROR, "the arena's spot 1 is no mirror: " + before);
                        CarversDeepCopyGameTests.hand(p.level, p.player(mirror.north()), mirror, Direction.UP);
                        check(p.level.getBlockState(mirror).equals(before), "a hand turned an arena copy's mirror to " + p.level.getBlockState(mirror));
                        check(!LightOfTheShard.RULE.keeps(p.level, copy.id()), "the light of the shard keeps saved progress for an arena copy");
                        // every puzzle spot as the copy wrote it: no roll shown
                        Map<BlockPos, Integer> cells = p.piece.cells();
                        for (BlockPos s : spots) {
                            BlockState wrote = p.file.state(p.piece.rolls().palette(), cells.get(s)), here = p.level.getBlockState(s);
                            check(here.getBlock() == wrote.getBlock() && here.getValues().equals(wrote.getValues()), "the arena's puzzle spot " + s + " is " + here + ", the copy wrote " + wrote);
                        }
                    } finally {
                        p.finish();
                    }
                })
                .thenSucceed();
    }

    // ---- the first look of each puzzle ---------------------------------------------------------------------------------

    /** The rule reads the copy's room and shows the first roll ({@code seed}, the seal's) as its reset left it. */
    static void firstLook(ServerLevel level, DungeonCopy copy, String form, long seed) {
        List<BlockPos> s = copy.parts().puzzleSpots();
        switch (copy.parts().puzzle()) {
            case LightOfTheShard.ID -> {
                BlockState src = level.getBlockState(s.get(0)), lens = level.getBlockState(s.get(s.size() - 1));
                check(src.getBlock() instanceof TurningPlinthBlock && src.getValue(TurningPlinthBlock.TOP) == TurningPlinthBlock.Top.SHARD, form + ": the first spot is no shard plinth: " + src);
                for (BlockPos m : s.subList(1, s.size() - 1)) {
                    BlockState st = level.getBlockState(m);
                    check(st.getBlock() instanceof TurningPlinthBlock && st.getValue(TurningPlinthBlock.TOP) == TurningPlinthBlock.Top.MIRROR, form + ": the spot " + m + " is no mirror: " + st);
                    check(st.getValue(TurningPlinthBlock.TURN) % 2 == 1 && st.getValue(TurningPlinthBlock.LIGHT) == TurningPlinthBlock.Light.LIT, form + ": the mirror at " + m + " is not at a diagonal start, lit: " + st);
                }
                check(lens.getBlock() instanceof MarkedTileBlock && lens.getValue(MarkedTileBlock.LIGHT) == Light.DIM, form + ": the lens is " + lens);
                check(!LightOfTheShard.trace(level, copy, s.get(0), level::getBlockState, p -> false).hit(), form + ": the light reaches the lens at the start");
            }
            case TurningRings.ID -> {
                check(s.size() == TurningRings.SPOTS, form + "'s rings have " + s.size() + " spots");
                TurningRings.Roll r = TurningRings.roll(seed);
                check(Arrays.equals(TurningRings.turnsOf(level, copy.id(), seed), r.start()), form + ": the rings do not stand at the start");
                showsRings(level, s, r, r.start(), false, form + ": the first roll");
                for (int i = 0; i < 3; i++) check(level.getBlockState(s.get(24 + i)).getValue(PuzzleLeverBlock.NOTCH) == PuzzleLeverBlock.Notch.LEFT, form + ": lever " + i + " is not at rest");
            }
            case ShadowClock.ID -> {
                check(s.size() == ShadowClock.SPOTS, form + "'s clock has " + s.size() + " spots");
                ShadowClock.Roll r = ShadowClock.roll(seed);
                Set<Integer> shown = new HashSet<>();
                for (int i = 0; i < 12; i++) {
                    shown.add(glyph(level, s.get(i)));
                    check(MarkedTileBlock.isFloor(level.getBlockState(s.get(i))) && light(level, s.get(i)) == Light.DIM, form + ": stone " + i + " is " + level.getBlockState(s.get(i)));
                    check(s.get(15 + i).equals(s.get(i).above()), form + ": the spot over stone " + i + " is not over it");
                }
                check(shown.size() == 12, form + "'s stones show " + shown.size() + " glyphs");
                for (int k = 0; k < 3; k++) {
                    check(light(level, s.get(12 + k)) == Light.LIT, form + ": the tablet's tile " + k + " is " + level.getBlockState(s.get(12 + k)));
                    check(shadowStone(level, s, k) == r.shadow(k), form + ": hour " + k + "'s tablet tile does not name the roll's shadow");
                }
                check(shardAt(level, s.get(27)) && ShadowClock.hoursOf(level, copy.id(), seed) == 0, form + ": the shard is not in its cradle, or an hour is kept");
            }
            default -> throw new GameTestAssertException(form + " rolled the puzzle '" + copy.parts().puzzle() + "'");
        }
    }

    private static int glyph(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).getValue(MarkedTileBlock.GLYPH);
    }

    private static Light light(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).getValue(MarkedTileBlock.LIGHT);
    }

    /** The rings show roll {@code r} turned {@code turns}: each tile its glyph, the gate pale, the rest dim; the keystone and levers; all gold once solved. */
    private static void showsRings(ServerLevel level, List<BlockPos> s, TurningRings.Roll r, int[] turns, boolean solved, String when) {
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 8; j++) {
                BlockPos t = s.get(i * 8 + j);
                int want = r.rings()[i][Math.floorMod(turns[i] - j, 8)];
                check(glyph(level, t) == want, when + ": ring " + i + " tile " + j + " shows " + glyph(level, t) + ", not " + want);
                Light l = solved ? Light.SOLVED : j == 0 ? Light.HALF : Light.DIM;
                check(light(level, t) == l, when + ": ring " + i + " tile " + j + " is " + light(level, t) + ", not " + l);
            }
            BlockState lever = level.getBlockState(s.get(24 + i));
            check(lever.getValue(PuzzleLeverBlock.LIGHT) == (solved ? PuzzleLeverBlock.Light.SOLVED : PuzzleLeverBlock.Light.LIT), when + ": lever " + i + " is " + lever);
            BlockPos key = s.get(27 + i);
            check(glyph(level, key) == r.key()[i] && light(level, key) == (solved ? Light.SOLVED : Light.LIT), when + ": the keystone's tile " + i + " is " + level.getBlockState(key));
        }
    }

    /** The stone the tablet's tile for hour {@code hour} names (the stone showing its glyph), and the one opposite it. */
    private static int shadowStone(ServerLevel level, List<BlockPos> s, int hour) {
        int g = glyph(level, s.get(12 + hour)), sun = -1;
        for (int i = 0; i < 12; i++) if (glyph(level, s.get(i)) == g) sun = i;
        check(sun >= 0, "no stone shows the tablet's glyph for hour " + hour);
        return (sun + 6) % 12;
    }

    private static boolean shardAt(ServerLevel level, BlockPos p) {
        BlockState st = level.getBlockState(p);
        return st.getBlock() instanceof PuzzlePieceBlock && st.getValue(PuzzlePieceBlock.KIND) == PuzzlePieceBlock.Kind.SHARD;
    }

    // ---- each puzzle solved by hand in a version of its own (D604) ---------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = BATCH)
    public void version_1_turned_half_round_light_of_the_shard_is_solved_by_a_survival_players_hands(GameTestHelper h) {
        drive(h, 0, 415, 2);
    }

    @GameTest(template = EMPTY, timeoutTicks = 1500, batch = BATCH)
    public void version_2_turned_a_quarter_anticlockwise_turning_rings_are_solved_by_a_survival_players_pulls(GameTestHelper h) {
        drive(h, 1, 416, 3);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = BATCH)
    public void version_3_unturned_shadow_clock_is_solved_by_a_survival_players_hands(GameTestHelper h) {
        drive(h, 2, 417, 0);
    }

    /**
     * D604: version {@code k + 1} rolling puzzle {@code k} of the pool and turned {@code turn} quarters clockwise, placed whole
     * and registered, its land ticking (as the Carvers' Deep's driven copies: a pulled lever springs back on its block's tick,
     * a piece moves on its own), then solved by a survival player as the game hears them (a hand's click as it reaches the server, a
     * shard laid as the hands report it); unsolved until the last, and the copy open after it (its boss alive, its puzzle
     * solved).
     */
    private static void drive(GameTestHelper h, int k, int slot, int turn) {
        String form = form(ShardCircleFileGameTests.FORMS.get(k));
        CarversDeepCopyGameTests.Placed[] c = new CarversDeepCopyGameTests.Placed[1];
        GameTestSequence seq = h.startSequence()
                .thenExecute(() -> {
                    c[0] = null;
                    CarversDeepCopyGameTests.Placed p = new CarversDeepCopyGameTests.Placed(h, form, r -> r.puzzle() == k, slot, 2, turn);   // its land ticking: a lever springs back, a piece moves
                    c[0] = p;
                    p.placeAll();
                })
                .thenWaitUntil(() -> {
                    check(c[0] != null, form + "'s copy was not placed");
                    check(ShardCircleFileGameTests.RULES.get(k).equals(c[0].registered().parts().puzzle()), form + "'s copy rolled " + c[0].registered().parts().puzzle());
                });
        seq = switch (k) {
            case 0 -> light(seq, c);
            case 1 -> rings(seq, c);
            default -> clock(seq, c);
        };
        seq.thenExecute(() -> {
                    check(c[0] != null, form + "'s copy was not placed");
                    CarversDeepCopyGameTests.Placed p = c[0];
                    try {
                        DungeonCopy copy = p.registered();
                        CopySeal seal = CopyIndex.get(p.level).seal(copy.id());
                        check(seal.puzzleSolved() && seal.bossAlive() && !CopyIndex.get(p.level).isSealed(copy.id()), form + "'s solved copy is still sealed");
                    } finally {
                        p.finish();
                    }
                })
                .thenSucceed();
    }

    private static boolean solved(CarversDeepCopyGameTests.Placed p) {
        return CopyIndex.get(p.level).seal(p.registered().id()).puzzleSolved();
    }

    /** Runs {@code step} on the placed copy, finishing it (its land released) when a check fails. */
    private static void on(CarversDeepCopyGameTests.Placed[] c, java.util.function.Consumer<CarversDeepCopyGameTests.Placed> step) {
        check(c[0] != null, "the copy was not placed");
        try {
            step.accept(c[0]);
        } catch (RuntimeException e) {
            c[0].finish();
            throw e;
        }
    }

    /**
     * The light of the shard: the mirrors whose quarter turn the light needs (found by tracing every turning of the mirrors
     * as the rule traces it, from where the start left them), each turned by one hand; once their turns have ended, the
     * shard's plinth looks again (as it does every half second with a player near) and the light at the lens solves.
     */
    private static GameTestSequence light(GameTestSequence seq, CarversDeepCopyGameTests.Placed[] c) {
        List<BlockPos> turnNeeded = new ArrayList<>();
        // the start's turns (made as the copy registered) end before any hand
        return seq.thenIdle(TurningPlinthBlock.TURN_TICKS + 2).thenExecute(() -> on(c, p -> {
                    DungeonCopy copy = p.registered();
                    List<BlockPos> s = copy.parts().puzzleSpots();
                    BlockPos source = s.get(0), lens = s.get(s.size() - 1);
                    List<BlockPos> mirrors = s.subList(1, s.size() - 1);
                    int n = mirrors.size(), found = -1;
                    for (int bits = 0; bits < 1 << n && found < 0; bits++) {
                        Map<BlockPos, BlockState> tried = new HashMap<>();
                        for (int i = 0; i < n; i++) {
                            BlockState st = p.level.getBlockState(mirrors.get(i));
                            tried.put(mirrors.get(i), (bits >> i & 1) == 0 ? st : st.setValue(TurningPlinthBlock.TURN, (st.getValue(TurningPlinthBlock.TURN) + LightOfTheShard.QUARTER) % TurningPlinthBlock.STEPS));
                        }
                        LightOfTheShard.Trace t = LightOfTheShard.trace(p.level, copy, source, q -> tried.getOrDefault(q, p.level.getBlockState(q)), q -> false);
                        if (t.hit() && lens.equals(t.lens())) found = bits;
                    }
                    check(found > 0, p.form + ": no turning of the mirrors leads the light to the lens (" + found + ")");
                    for (int i = 0; i < n; i++) if ((found >> i & 1) != 0) turnNeeded.add(mirrors.get(i));
                    for (int i = 0; i < turnNeeded.size(); i++) {
                        check(!solved(p), p.form + ": solved before the last mirror turned");
                        BlockPos m = turnNeeded.get(i);
                        int before = p.level.getBlockState(m).getValue(TurningPlinthBlock.TURN);
                        CarversDeepCopyGameTests.hand(p.level, p.player(m.north().above()), m, Direction.UP);
                        check(p.level.getBlockState(m).getValue(TurningPlinthBlock.TURN) == (before + LightOfTheShard.QUARTER) % TurningPlinthBlock.STEPS, p.form + ": a hand did not turn the mirror at " + m);
                    }
                }))
                .thenIdle(TurningPlinthBlock.TURN_TICKS + 4)
                .thenExecute(() -> on(c, p -> {
                    DungeonCopy copy = p.registered();
                    List<BlockPos> s = copy.parts().puzzleSpots();
                    PuzzleRules.look(p.level, s.get(0));
                    check(solved(p), p.form + ": the light at the lens did not solve the puzzle after " + turnNeeded.size() + " turns");
                    check(light(p.level, s.get(s.size() - 1)) == Light.SOLVED, p.form + ": the lens is not gold");
                }));
    }

    /**
     * The turning rings: the pulls that bring the keystone's glyphs under the gate (found by trying every pull, as the
     * rings' own test does), each by a survival player's hand on its lever once the last has sprung back; the last solves.
     */
    private static GameTestSequence rings(GameTestSequence seq, CarversDeepCopyGameTests.Placed[] c) {
        List<Integer> pulls = new ArrayList<>();
        ServerPlayer[] player = new ServerPlayer[1];
        seq = seq.thenExecute(() -> on(c, p -> {
            DungeonCopy copy = p.registered();
            long seed = CopyIndex.get(p.level).seal(copy.id()).seed();
            TurningRings.Roll r = TurningRings.roll(seed);
            int[] plan = ShardCirclePuzzleGameTests.solve(r, r.start());
            for (int ring = 0; ring < 3; ring++) for (int i = 0; i < plan[ring]; i++) pulls.add(ring);
            check(!pulls.isEmpty(), p.form + ": the rings are solved at the start");
            BlockPos lever = copy.parts().puzzleSpots().get(25);
            player[0] = p.player(lever.relative(p.level.getBlockState(lever).getValue(PuzzleLeverBlock.FACING), 2));
        }));
        for (int n = 0; n < 24; n++) {
            final int k = n;
            seq = seq.thenExecute(() -> on(c, p -> {
                if (k >= pulls.size()) return;
                DungeonCopy copy = p.registered();
                long seed = CopyIndex.get(p.level).seal(copy.id()).seed();
                BlockPos lever = copy.parts().puzzleSpots().get(24 + pulls.get(k));
                check(!solved(p), p.form + ": solved before the last pull");
                check(p.level.getBlockState(lever).getValue(PuzzleLeverBlock.NOTCH) == PuzzleLeverBlock.Notch.LEFT, p.form + ": the lever did not spring back");
                int[] before = TurningRings.turnsOf(p.level, copy.id(), seed);
                CarversDeepCopyGameTests.hand(p.level, player[0], lever, p.level.getBlockState(lever).getValue(PuzzleLeverBlock.FACING));
                check(!Arrays.equals(TurningRings.turnsOf(p.level, copy.id(), seed), before), p.form + ": pull " + (k + 1) + " turned no ring");
            })).thenIdle(PULL_GAP);
        }
        return seq.thenExecute(() -> on(c, p -> {
            check(pulls.size() <= 24, p.form + ": the answer takes " + pulls.size() + " pulls");
            DungeonCopy copy = p.registered();
            long seed = CopyIndex.get(p.level).seal(copy.id()).seed();
            check(solved(p), p.form + ": the keystone's glyphs under the gate did not solve the rings");
            showsRings(p.level, copy.parts().puzzleSpots(), TurningRings.roll(seed), TurningRings.turnsOf(p.level, copy.id(), seed), true, p.form + ": solved");
        }));
    }

    /**
     * The shadow clock: the shard lifted from its cradle by hand and laid on the stone opposite the sun's for each hour, in
     * order, as the tablet names them; the player steps up to each place first; the third solves.
     */
    private static GameTestSequence clock(GameTestSequence seq, CarversDeepCopyGameTests.Placed[] c) {
        int[] answer = new int[3];
        ServerPlayer[] player = new ServerPlayer[1];
        seq = seq.thenExecute(() -> on(c, p -> {
            List<BlockPos> s = p.registered().parts().puzzleSpots();
            for (int k = 0; k < 3; k++) answer[k] = shadowStone(p.level, s, k);
            player[0] = p.player(s.get(27).north());
        }));
        for (int hour = 0; hour < 3; hour++) {
            final int k = hour;
            seq = seq.thenExecute(() -> on(c, p -> {
                DungeonCopy copy = p.registered();
                long seed = CopyIndex.get(p.level).seal(copy.id()).seed();
                List<BlockPos> s = copy.parts().puzzleSpots();
                BlockPos from = k == 0 ? s.get(27) : s.get(15 + answer[k - 1]), to = s.get(15 + answer[k]);
                check(!solved(p) && ShadowClock.hoursOf(p.level, copy.id(), seed) == k, p.form + ": before hour " + (k + 1) + " the clock keeps " + ShadowClock.hoursOf(p.level, copy.id(), seed));
                player[0].moveTo(from.getX() + 0.5, from.getY(), from.getZ() - 0.5, 0, 0);
                CarversDeepCopyGameTests.hand(p.level, player[0], from, Direction.UP);
                check(PuzzlePieceBlock.holder(p.level, from) == player[0], p.form + ": the hand did not lift the shard at " + from);
                player[0].moveTo(to.getX() + 0.5, to.getY(), to.getZ() - 0.5, 0, 0);
                check(PuzzleRules.report(p.level, player[0], to) == PuzzleRules.Heard.HEARD, p.form + ": the lay on " + to + " was not heard");
                check(shardAt(p.level, to), p.form + ": the shard was not laid on hour " + (k + 1) + "'s stone");
                check(k < 2 ? ShadowClock.hoursOf(p.level, copy.id(), seed) == k + 1 && !solved(p) : solved(p), p.form + ": hour " + (k + 1) + " was not kept");
            })).thenIdle(MOVE_GAP);
        }
        return seq.thenExecute(() -> on(c, p -> {
            List<BlockPos> s = p.registered().parts().puzzleSpots();
            check(solved(p), p.form + ": the three hours did not solve the clock");
            for (int k = 0; k < 3; k++) check(light(p.level, s.get(answer[k])) == Light.SOLVED && light(p.level, s.get(12 + k)) == Light.SOLVED, p.form + ": hour " + (k + 1) + "'s stone or tablet tile is not gold");
        }));
    }
}
