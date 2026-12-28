package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock.Light;
import com.mrgregles.bsp_dungeons_bosses_loot.place.PlaceCommands;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.guard.GuardKinds;
import com.mrgregles.bsp_dungeons_bosses_loot.guard.Guards;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.BellPeal;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.FoundersStars;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.GlyphMurals;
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
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * The First Reliquary placed (DBL-8b3b; D567, D571, D588, D589): whole copies of its four forms, each turned its own way, each
 * registered once with every part as recorded (one Legendary chest on the altar's step, chests, trap spots, guard spots,
 * vault doors, every puzzle spot showing its rule's first look, the rolled ore and no other, the seal line naming the
 * puzzle, turn and palette) and its guards the Reliquary's own zombies and skeletons; the arena form registered as an arena
 * copy; and each puzzle of the pool solved in a version of its own by a survival player's steps and hands.
 *
 * <ul>
 * <li>Versions 1, 2 and 3 and the arena form placed whole, turned none, a quarter clockwise, half round and a quarter
 * anticlockwise, each with its own puzzle and palette (far slots 400 to 403); the arena form registered as an arena copy
 * (slot 404).</li>
 * <li>D589: version 1's glyph murals, version 2's bell peal and version 3's founders' stars solved by hand, each copy turned
 * otherwise than above (slots 405 to 407).</li>
 * </ul>
 *
 * <p>All in one batch, {@link #BATCH}, whose name puts it after every other batch: the test server runs its batches in the
 * order of a hash map of their names and lays every test out in one grid in that order, so tests added in an earlier batch
 * move every later test, and with it the far land some of them read (two looked for unloaded land beside the spawn's, one
 * placed under lava over a kept world's leftover water). A batch added later must check where its name falls.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class FirstReliquaryCopyGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    /** The batch: in the last of the test server's 64 hash buckets, after every other batch's name (see above). */
    static final String BATCH = "dbl_reliquary_copy_far";
    /** D588: the Reliquary's own placeholder guards. */
    static final Set<EntityType<?>> GUARDS = Set.of(EntityType.ZOMBIE, EntityType.SKELETON);

    /** The form's name as the copy tests read it ({@code first_reliquary/2}). */
    static String form(String name) {
        return "first_reliquary/" + name;
    }

    // ---- the four forms placed whole -----------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = BATCH)
    public void version_1_placed_whole_registers_once_with_every_part_and_its_ore_as_recorded(GameTestHelper h) {
        whole(h, 0, 400);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = BATCH)
    public void version_2_turned_a_quarter_clockwise_placed_whole_registers_once_with_every_part_and_its_ore_as_recorded(GameTestHelper h) {
        whole(h, 1, 401);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = BATCH)
    public void version_3_turned_half_round_placed_whole_registers_once_with_every_part_and_its_ore_as_recorded(GameTestHelper h) {
        whole(h, 2, 402);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = BATCH)
    public void the_arena_form_turned_a_quarter_anticlockwise_placed_whole_registers_once_with_every_part_and_no_ore(GameTestHelper h) {
        whole(h, 3, 403);
    }

    /**
     * D571: form {@code k} of {@link FirstReliquaryFileGameTests#FORMS} turned {@code k} quarters clockwise, rolling puzzle
     * {@code k} of the pool (the arena form the first again) and palette {@code k} (the arena form the second), so every
     * puzzle, palette and turn is placed; checked as {@link CarversDeepCopyGameTests#whole} checks a copy, every cell against
     * the page turned ({@link CopyTurnGameTests#againstThePage}); its guards the Reliquary's own kinds (D588).
     */
    private static void whole(GameTestHelper h, int k, int slot) {
        String form = form(FirstReliquaryFileGameTests.FORMS.get(k));
        int puzzle = k % 3, palette = (k + k / 3) % 3;
        CarversDeepCopyGameTests.whole(h, form, () -> new CarversDeepCopyGameTests.Placed(h, form, r -> r.puzzle() == puzzle && r.palette() == palette, slot, 0, k),
                CarversDeepCopyGameTests.Placed::placeAll, p -> {
                    check(p.piece.rolls().puzzle() == puzzle && p.piece.rolls().palette() == palette && p.piece.rolls().turn() == k, form + " rolled " + p.piece.rolls());
                    List<EntityType<?>> kinds = GuardKinds.of(p.level, p.key());
                    check(kinds.size() == 2 && Set.copyOf(kinds).equals(GUARDS), form + "'s guards are " + kinds + ", not a zombie and a skeleton");
                });
    }

    /** D567: {@code /dbl place first_reliquary} offers the four forms by their names. */
    @GameTest(template = EMPTY, batch = BATCH)
    public void the_place_command_offers_the_reliquarys_three_versions_and_its_arena_form(GameTestHelper h) {
        Map<String, ResourceLocation> forms = PlaceCommands.formNames(h.getLevel(), "first_reliquary");
        check(forms.keySet().equals(Set.copyOf(FirstReliquaryFileGameTests.FORMS)), "the place command offers " + forms.keySet());
        for (Map.Entry<String, ResourceLocation> e : forms.entrySet()) {
            check(e.getValue().equals(new ResourceLocation(BspDungeonsBossesLoot.MODID, "first_reliquary_" + e.getKey())), e.getKey() + " places " + e.getValue());
        }
        h.succeed();
    }

    /**
     * D567, D433: the arena form registered as an arena copy (as BSP-Region Guard's placement will register one, DBL-6) is
     * never sealed and not registered again by the registrar; no guard spot waits and a survival player at each wakes none;
     * its Legendary chest opens to a survival hand; its bells are vanilla's (a hand rings one and counts nothing, and the rule
     * keeps nothing for it) and every puzzle spot stands as the copy wrote it.
     */
    @GameTest(template = EMPTY, timeoutTicks = 900, batch = BATCH)
    public void the_arena_form_registered_as_an_arena_opens_wakes_no_guard_and_its_bells_count_nothing(GameTestHelper h) {
        CarversDeepCopyGameTests.Placed[] c = new CarversDeepCopyGameTests.Placed[1];
        DungeonCopy[] arena = new DungeonCopy[1];
        String form = form("arena");
        h.startSequence()
                .thenExecute(() -> {
                    c[0] = null;
                    CarversDeepCopyGameTests.Placed p = new CarversDeepCopyGameTests.Placed(h, form, r -> r.puzzle() == 1, 404, 0);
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
                        check(BellPeal.ID.equals(copy.parts().puzzle()), "the arena copy rolled " + copy.parts().puzzle());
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
                        // the Legendary chest opens to a survival hand
                        BlockPos chest = copy.parts().legendaryChest();
                        ServerPlayer opener = p.player(chest.relative(p.file.parts.altar().facing()));
                        CarversDeepCopyGameTests.hand(p.level, opener, chest, Direction.UP);
                        check(opener.containerMenu != opener.inventoryMenu, "the arena's Legendary chest did not open to a survival hand");
                        opener.closeContainer();
                        // a hand rings a bell as vanilla's: it swings, and no note counts
                        List<BlockPos> spots = copy.parts().puzzleSpots();
                        BlockPos bell = spots.get(BellPeal.BELLS_AT);
                        ServerPlayer ringer = p.player(bell.relative(p.level.getBlockState(bell).getValue(BellBlock.FACING)));
                        ring(p.level, ringer, bell, true);
                        check(BellPeal.notesRung(p.level, copy.id(), index.seal(copy.id()).seed()) == 0, "a bell in the arena counted a note");
                        check(!BellPeal.RULE.keeps(p.level, copy.id()), "the bell peal keeps saved progress for an arena copy");
                        // every puzzle spot as the copy wrote it: no roll shown
                        Map<BlockPos, Integer> cells = p.piece.cells();
                        for (BlockPos s : spots) {
                            BlockState wrote = p.file.state(p.piece.rolls().palette(), cells.get(s)), here = p.level.getBlockState(s);
                            check(here.getBlock() instanceof BellBlock ? here.getBlock() == wrote.getBlock() : here.equals(wrote), "the arena's puzzle spot " + s + " is " + here + ", the copy wrote " + wrote);
                        }
                    } finally {
                        p.finish();
                    }
                })
                .thenSucceed();
    }

    /** The rule reads the copy's room and shows the first roll ({@code seed}, the seal's) as its reset left it. */
    static void firstLook(ServerLevel level, DungeonCopy copy, String form, long seed) {
        List<BlockPos> s = copy.parts().puzzleSpots();
        switch (copy.parts().puzzle()) {
            case GlyphMurals.ID -> {
                check(s.size() == 29, form + "'s glyph murals have " + s.size() + " spots");
                GlyphMurals.Roll r = GlyphMurals.roll(seed);
                for (int m = 0; m < 4; m++) {
                    tile(level, s.get(m * 5), r.order()[m], Light.LIT, form + ": mural " + (m + 1) + "'s glyph");
                    for (int t = 0; t < 4; t++) light(level, s.get(m * 5 + 1 + t), t > m ? Light.DIM : Light.HALF, form + ": mural " + (m + 1) + "'s tally tile " + t);
                }
                for (int i = 0; i < 9; i++) {
                    check(MarkedTileBlock.isFloor(level.getBlockState(s.get(20 + i))), form + ": floor spot " + i + " is no floor tile");
                    tile(level, s.get(20 + i), r.floor()[i], Light.DIM, form + ": floor tile " + i);
                }
            }
            case BellPeal.ID -> {
                check(s.size() == 35, form + "'s bell peal has " + s.size() + " spots");
                BellPeal.Roll r = BellPeal.roll(seed);
                for (int row = 0; row < 5; row++) {
                    for (int col = 0; col < 5; col++) tile(level, s.get(row * 5 + col), r.glyphs()[row], r.hymn()[col] == row ? Light.HALF : Light.DIM, form + ": the board's row " + row + ", column " + col);
                }
                for (int i = 0; i < 5; i++) {
                    check(level.getBlockState(s.get(BellPeal.BELLS_AT + i)).getBlock() instanceof BellBlock, form + ": spot " + (BellPeal.BELLS_AT + i) + " is no bell");
                    tile(level, s.get(BellPeal.BELL_TILES_AT + i), r.glyphs()[r.bells()[i]], Light.DIM, form + ": bell " + i + "'s tile");
                }
                check(s.get(0).getY() > s.get(20).getY(), form + ": the board's first row is not its top row");
            }
            case FoundersStars.ID -> {
                check(s.size() == 50, form + "'s founders' stars have " + s.size() + " spots");
                long stars = FoundersStars.stars(seed, 25);
                for (int i = 0; i < 25; i++) {
                    BlockPos ceiling = s.get(i), lantern = s.get(25 + i);
                    check(lantern.getX() == ceiling.getX() && lantern.getZ() == ceiling.getZ() && lantern.getY() < ceiling.getY(), form + ": lantern " + i + " is not under its ceiling tile");
                    tile(level, ceiling, FoundersStars.STAR_GLYPH, (stars >> i & 1) != 0 ? Light.HALF : Light.DIM, form + ": ceiling tile " + i);
                    tile(level, lantern, FoundersStars.LANTERN_GLYPH, Light.DIM, form + ": lantern " + i);
                }
            }
            default -> throw new GameTestAssertException(form + " rolled the puzzle '" + copy.parts().puzzle() + "'");
        }
    }

    private static void tile(ServerLevel level, BlockPos p, int glyph, Light light, String what) {
        BlockState st = level.getBlockState(p);
        check(st.getBlock() instanceof MarkedTileBlock && st.getValue(MarkedTileBlock.GLYPH) == glyph, what + " at " + p + " is " + st + ", not glyph " + glyph);
        light(level, p, light, what);
    }

    private static void light(ServerLevel level, BlockPos p, Light light, String what) {
        BlockState st = level.getBlockState(p);
        check(st.getBlock() instanceof MarkedTileBlock && st.getValue(MarkedTileBlock.LIGHT) == light, what + " at " + p + " is " + st + ", not " + light);
    }

    // ---- each puzzle solved by hand in a version of its own (D589) ---------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = BATCH)
    public void version_1_turned_a_quarter_clockwise_glyph_murals_are_solved_by_a_survival_players_steps(GameTestHelper h) {
        drive(h, 0, 405, 1);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = BATCH)
    public void version_2_turned_half_round_bell_peal_is_solved_by_a_survival_players_hands(GameTestHelper h) {
        drive(h, 1, 406, 2);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = BATCH)
    public void version_3_turned_a_quarter_anticlockwise_founders_stars_are_solved_by_a_survival_players_steps(GameTestHelper h) {
        drive(h, 2, 407, 3);
    }

    /**
     * D571, D589: version {@code k + 1} rolling puzzle {@code k} of the pool and turned {@code turn} quarters clockwise, placed
     * whole and registered (its land loaded, not ticking: nothing here waits on a tick), then solved by a survival player as the game hears them (steps the
     * player's own tick reports, a bell's use as a click reaches the server); unsolved until the last step or ring, and the
     * copy open after it (its boss alive, its puzzle solved).
     */
    private static void drive(GameTestHelper h, int k, int slot, int turn) {
        String form = form(FirstReliquaryFileGameTests.FORMS.get(k));
        CarversDeepCopyGameTests.Placed[] c = new CarversDeepCopyGameTests.Placed[1];
        GameTestSequence seq = h.startSequence()
                .thenExecute(() -> {
                    c[0] = null;
                    CarversDeepCopyGameTests.Placed p = new CarversDeepCopyGameTests.Placed(h, form, r -> r.puzzle() == k, slot, 0, turn);
                    c[0] = p;
                    p.placeAll();
                })
                .thenWaitUntil(() -> {
                    check(c[0] != null, form + "'s copy was not placed");
                    check(FirstReliquaryFileGameTests.RULES.get(k).equals(c[0].registered().parts().puzzle()), form + "'s copy rolled " + c[0].registered().parts().puzzle());
                });
        seq = switch (k) {
            case 0 -> glyphMurals(seq, c);
            case 1 -> bellPeal(seq, c);
            default -> foundersStars(seq, c);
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

    /** {@code player} stands on the floor tile at {@code abs}, as a move leaves them, then has their tick (a real step). */
    private static void stand(ServerPlayer player, BlockPos abs) {
        player.moveTo(abs.getX() + 0.5, abs.getY() + 1.0, abs.getZ() + 0.5, 0f, 0f);
        player.move(MoverType.SELF, new Vec3(0, -0.1, 0));
        check(player.onGround() && player.getOnPos().equals(abs), "the test player does not stand on " + abs + ": on " + player.getOnPos());
        MinecraftForge.EVENT_BUS.post(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
    }

    private static boolean solved(CarversDeepCopyGameTests.Placed p) {
        return CopyIndex.get(p.level).seal(p.registered().id()).puzzleSolved();
    }

    /**
     * The glyph murals: a step on a decoy (the floor goes red and the order starts again), then, once the red has gone, the
     * four glyphs' tiles stepped in the murals' order; the fourth step solves.
     */
    private static GameTestSequence glyphMurals(GameTestSequence seq, CarversDeepCopyGameTests.Placed[] c) {
        ServerPlayer[] player = new ServerPlayer[1];
        return seq.thenExecute(() -> {
                    CarversDeepCopyGameTests.Placed p = c[0];
                    DungeonCopy copy = p.registered();
                    long seed = CopyIndex.get(p.level).seal(copy.id()).seed();
                    GlyphMurals.Roll r = GlyphMurals.roll(seed);
                    List<BlockPos> floor = copy.parts().puzzleSpots().subList(20, 29);
                    int decoy = -1;
                    for (int i = 0; i < 9 && decoy < 0; i++) {
                        boolean inOrder = false;
                        for (int g : r.order()) inOrder |= g == r.floor()[i];
                        if (!inOrder) decoy = i;
                    }
                    check(decoy >= 0, p.form + ": no decoy on the floor");
                    player[0] = p.player(floor.get(decoy).above());
                    stand(player[0], floor.get(decoy));
                    check(GlyphMurals.stepsTaken(p.level, copy.id(), seed) == 0 && !solved(p), p.form + ": the decoy's step counted");
                    for (BlockPos f : floor) light(p.level, f, Light.WRONG, p.form + ": a floor tile after the decoy's step");
                })
                .thenIdle(MarkedTileBlock.WRONG_TICKS + 5)
                .thenExecute(() -> {
                    CarversDeepCopyGameTests.Placed p = c[0];
                    DungeonCopy copy = p.registered();
                    long seed = CopyIndex.get(p.level).seal(copy.id()).seed();
                    GlyphMurals.Roll r = GlyphMurals.roll(seed);
                    List<BlockPos> floor = copy.parts().puzzleSpots().subList(20, 29);
                    int stepped = 0;
                    for (int s = 0; s < 4; s++) {
                        check(!solved(p), p.form + ": solved after only " + s + " steps");
                        int k = -1;
                        for (int i = 0; i < 9 && k < 0; i++) if (r.floor()[i] == r.order()[s] && (stepped >> i & 1) == 0) k = i;
                        stand(player[0], floor.get(k));
                        stepped |= 1 << k;
                        check(s < 3 ? GlyphMurals.stepsTaken(p.level, copy.id(), seed) == s + 1 : solved(p), p.form + ": step " + (s + 1) + " was not taken");
                    }
                    check(solved(p), p.form + ": the murals' order did not solve the puzzle");
                    for (BlockPos f : floor) light(p.level, f, Light.SOLVED, p.form + ": a floor tile once solved");
                });
    }

    /** A hand on the bell at {@code pos}, on the side that rings it, as a client's click reaches the server; it must swing or not. */
    private static void ring(ServerLevel level, ServerPlayer p, BlockPos pos, boolean swings) {
        check(level.getBlockEntity(pos) instanceof BellBlockEntity, "no bell at " + pos);
        BellBlockEntity be = (BellBlockEntity) level.getBlockEntity(pos);
        be.shaking = false;
        CarversDeepCopyGameTests.hand(level, p, pos, level.getBlockState(pos).getValue(BellBlock.FACING));
        check(be.shaking == swings, "the bell at " + pos + (swings ? " did not swing" : " swung") + " at the hand");
    }

    /** The bell peal: the hymn's five notes, each bell rung by hand once the half second (D565) since the last ring is past. */
    private static GameTestSequence bellPeal(GameTestSequence seq, CarversDeepCopyGameTests.Placed[] c) {
        ServerPlayer[] player = new ServerPlayer[1];
        for (int n = 0; n < 5; n++) {
            int note = n;
            seq = seq.thenExecute(() -> {
                CarversDeepCopyGameTests.Placed p = c[0];
                DungeonCopy copy = p.registered();
                long seed = CopyIndex.get(p.level).seal(copy.id()).seed();
                BellPeal.Roll r = BellPeal.roll(seed);
                int bell = -1;
                for (int i = 0; i < 5; i++) if (r.bells()[i] == r.hymn()[note]) bell = i;
                BlockPos pos = copy.parts().puzzleSpots().get(BellPeal.BELLS_AT + bell);
                if (player[0] == null) player[0] = p.player(pos.relative(p.level.getBlockState(pos).getValue(BellBlock.FACING)));
                check(!solved(p), p.form + ": solved after only " + note + " notes");
                ring(p.level, player[0], pos, true);
                check(note == 4 ? solved(p) : BellPeal.notesRung(p.level, copy.id(), seed) == note + 1, p.form + ": note " + (note + 1) + " was not rung");
            }).thenIdle(BellPeal.QUIET_TICKS + 1);
        }
        return seq.thenExecute(() -> check(solved(c[0]), c[0].form + ": the hymn did not solve the puzzle"));
    }

    /**
     * The founders' stars: a lantern under no star lit, then every star's lantern; not solved while the extra one burns;
     * stepped on again (from another tile) it goes out, and that solves.
     */
    private static GameTestSequence foundersStars(GameTestSequence seq, CarversDeepCopyGameTests.Placed[] c) {
        return seq.thenExecute(() -> {
            CarversDeepCopyGameTests.Placed p = c[0];
            DungeonCopy copy = p.registered();
            long seed = CopyIndex.get(p.level).seal(copy.id()).seed();
            long stars = FoundersStars.stars(seed, 25);
            List<BlockPos> s = copy.parts().puzzleSpots();
            int off = Long.numberOfTrailingZeros(~stars);
            ServerPlayer player = p.player(s.get(25 + off).above());
            stand(player, s.get(25 + off));
            check(FoundersStars.litOf(p.level, copy.id(), seed) == 1L << off, p.form + ": the lantern under no star did not light");
            for (int i = 0; i < 25; i++) if ((stars >> i & 1) != 0) stand(player, s.get(25 + i));
            check(!solved(p) && FoundersStars.litOf(p.level, copy.id(), seed) == (stars | 1L << off), p.form + ": the stars and one more lantern solved, or did not light");
            stand(player, s.get(25 + off));
            check(solved(p), p.form + ": the stars' lanterns did not solve the puzzle");
            for (int i = 0; i < 25; i++) if ((stars >> i & 1) != 0) light(p.level, s.get(25 + i), Light.SOLVED, p.form + ": a star's lantern once solved");
        });
    }
}
