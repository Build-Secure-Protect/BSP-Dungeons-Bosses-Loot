package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyParts;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.MemoryMark;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleAct;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRule;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The copy's seal and parts (DBL-2d1): a new copy is sealed with its boss alive; the boss slain or the puzzle solved
 * opens it; the boss's return closes it and rolls a new seed; an arena copy is never sealed (D217); the seal and the
 * parts survive a save and load, and data saved before them loads sealed; parts that do not fit are refused; a puzzle's
 * block reaches only its own copy's rule.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class CopySealGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final AtomicInteger RULES = new AtomicInteger();

    static void check(boolean ok, String failure) {
        if (!ok) throw new GameTestAssertException(failure);
    }

    /** Parts for a copy in the test box: a 3 by 3 door, a 3 by 2 altar, the Legendary chest, two chests and three puzzle spots. */
    static CopyParts parts(GameTestHelper h, String puzzle) {
        return new CopyParts(
                List.of(TrapBaseGameTests.absoluteBox(h, new BlockPos(2, 1, 10), new BlockPos(4, 3, 10))),
                TrapBaseGameTests.absoluteBox(h, new BlockPos(9, 1, 2), new BlockPos(11, 1, 3)),
                h.absolutePos(new BlockPos(10, 1, 5)),
                List.of(h.absolutePos(new BlockPos(14, 1, 14)), h.absolutePos(new BlockPos(16, 1, 14))),
                puzzle,
                puzzle.isEmpty() ? List.of() : List.of(h.absolutePos(new BlockPos(6, 1, 18)), h.absolutePos(new BlockPos(7, 1, 18)), h.absolutePos(new BlockPos(8, 2, 20))));
    }

    static BoundingBox wholeBox(GameTestHelper h) {
        return TrapBaseGameTests.absoluteBox(h, BlockPos.ZERO, new BlockPos(23, 9, 23));
    }

    @GameTest(template = EMPTY)
    public void a_new_copy_is_sealed_and_the_boss_slain_the_puzzle_solved_and_the_return_move_its_seal(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        CopyIndex index = CopyIndex.get(level);
        DungeonCopy copy = index.register(wholeBox(h), false, List.of(), null, List.of(), parts(h, ""));
        try {
            int id = copy.id();
            CopySeal first = index.seal(id);
            check(first != null && first.bossAlive() && !first.puzzleSolved() && first.seed() != 0L, "a new copy's seal is " + first);
            check(index.isSealed(id), "a new copy is not sealed");

            index.setDirty(false);
            check(CopySeals.bossSlain(level, id), "slaying the boss changed nothing");
            check(index.isDirty(), "the boss slain did not mark the saved data to be written");
            check(!index.isSealed(id) && !index.seal(id).bossAlive(), "the boss slain did not open the seal: " + index.seal(id));
            check(index.seal(id).seed() == first.seed(), "slaying the boss rolled a new seed");
            check(!CopySeals.bossSlain(level, id), "slaying a slain boss changed something");

            CopySeals.bossReturned(level, id);
            CopySeal back = index.seal(id);
            check(index.isSealed(id) && back.bossAlive() && !back.puzzleSolved(), "the boss's return did not close the seal: " + back);
            check(back.seed() != first.seed(), "the boss's return kept the old seed");

            check(CopySeals.puzzleSolved(level, id), "solving the puzzle changed nothing");
            check(!index.isSealed(id) && index.seal(id).bossAlive() && index.seal(id).puzzleSolved(), "the puzzle solved did not open the seal while the boss lives: " + index.seal(id));

            UUID player = UUID.randomUUID();
            index.mark(id, player, new MemoryMark(h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(1, 1, 2)), level.getGameTime()));
            index.setDirty(false);
            CopySeals.bossReturned(level, id);
            CopySeal again = index.seal(id);
            check(index.isDirty(), "the boss's return did not mark the saved data to be written");
            check(index.isSealed(id) && !again.puzzleSolved() && again.seed() != back.seed(), "the second return did not close the seal and roll anew: " + again);
            check(index.markCount(id) == 0, "the boss's return kept a Memory Stone mark");

            check(index.seal(987_654) == null && !index.isSealed(987_654) && !index.bossSlain(987_654) && !index.puzzleSolved(987_654), "a copy not known has a seal");
        } finally {
            index.remove(copy.id());
        }
        check(index.seal(copy.id()) == null, "a removed copy kept its seal");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void an_arena_copy_is_never_sealed(GameTestHelper h) {
        CopyIndex index = CopyIndex.get(h.getLevel());
        DungeonCopy arena = index.register(wholeBox(h), true, List.of(), null, List.of(), parts(h, ""));
        try {
            check(index.seal(arena.id()) != null && index.seal(arena.id()).bossAlive(), "the arena copy has no seal");
            check(!index.isSealed(arena.id()), "an arena copy is sealed with its boss alive");
            CopySeals.bossReturned(h.getLevel(), arena.id());
            check(!index.isSealed(arena.id()), "an arena copy is sealed after a return");
        } finally {
            index.remove(arena.id());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void the_seal_and_the_parts_survive_a_save_and_load(GameTestHelper h) {
        CopyIndex index = new CopyIndex(); // a free-standing index: nothing of the level's is touched
        CopyParts parts = new CopyParts(List.of(new BoundingBox(10, 5, 10, 12, 7, 10), new BoundingBox(20, 5, 30, 20, 7, 32)),
                new BoundingBox(40, 5, 40, 42, 6, 41), new BlockPos(41, 5, 43), List.of(new BlockPos(1, 5, 1), new BlockPos(2, 5, 1)),
                "rel_pa", List.of(new BlockPos(30, 5, 30), new BlockPos(30, 6, 30)));
        DungeonCopy slain = index.register(new BoundingBox(0, 0, 0, 60, 30, 60), false, List.of(), new BlockPos(5, 5, 5), List.of(), parts);
        DungeonCopy solved = index.register(new BoundingBox(1000, 0, 1000, 1030, 30, 1030), false, List.of(), null, List.of(),
                new CopyParts(List.of(), null, new BlockPos(1010, 5, 1010), List.of(), "", List.of()));
        DungeonCopy bare = index.register(new BoundingBox(3000, 0, 3000, 3010, 10, 3010), true, List.of());
        index.bossSlain(slain.id());
        index.puzzleSolved(solved.id());

        CompoundTag saved = index.save(new CompoundTag());
        CopyIndex loaded = CopyIndex.load(saved.copy());
        check(loaded.save(new CompoundTag()).equals(saved), "the loaded index saves differently: " + saved + " / " + loaded.save(new CompoundTag()));
        check(!loaded.isDirty(), "a load of data with seals marked itself to be written");
        for (DungeonCopy c : List.of(slain, solved, bare)) {
            check(index.seal(c.id()).equals(loaded.seal(c.id())), "copy " + c.id() + "'s seal came back as " + loaded.seal(c.id()));
            check(loaded.byId(c.id()).parts().equals(c.parts()), "copy " + c.id() + "'s parts came back as " + loaded.byId(c.id()).parts());
        }
        check(!loaded.isSealed(slain.id()) && !loaded.isSealed(solved.id()), "a copy opened before the save is sealed after it");
        check(loaded.protectedCount() == index.protectedCount() && index.protectedCount() == 9 + 9 + 12 + 1 + 2 + 2 + 1,
                "the protected spots came back as " + loaded.protectedCount() + " of " + index.protectedCount());
        for (BlockPos p : List.of(new BlockPos(11, 6, 10), new BlockPos(20, 7, 32), new BlockPos(42, 6, 41), new BlockPos(41, 5, 43),
                new BlockPos(2, 5, 1), new BlockPos(30, 6, 30), new BlockPos(1010, 5, 1010))) {
            check(loaded.isProtected(p), p + " is not protected after loading");
        }
        check(loaded.legendaryChestAt(new BlockPos(41, 5, 43)) != null && loaded.legendaryChestAt(new BlockPos(41, 5, 43)).id() == slain.id(), "the Legendary chest is not found after loading");
        check(loaded.legendaryChestAt(new BlockPos(2, 5, 1)) == null, "a plain chest was taken for the Legendary chest");
        check(!loaded.isProtected(new BlockPos(13, 6, 10)) && !loaded.isProtected(new BlockPos(5, 5, 5)), "a block beside the parts is protected");

        loaded.bossReturned(slain.id());
        check(loaded.isSealed(slain.id()) && loaded.seal(slain.id()).seed() != index.seal(slain.id()).seed(), "a return after loading did not close and roll");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void data_saved_before_seals_and_parts_loads_sealed_and_a_part_outside_the_bounds_is_left_out(GameTestHelper h) {
        CopyIndex index = new CopyIndex();
        DungeonCopy copy = index.register(new BoundingBox(0, 0, 0, 40, 20, 40), false, List.of());
        CompoundTag saved = index.save(new CompoundTag());
        saved.remove("seals");
        check(!saved.getList("copies", Tag.TAG_COMPOUND).getCompound(0).contains("parts"), "a copy with no parts saved some");
        CopyIndex old = CopyIndex.load(saved.copy());
        check(old.isSealed(copy.id()) && old.seal(copy.id()).seed() != 0L, "a copy saved before seals loads unsealed: " + old.seal(copy.id()));
        check(old.isDirty(), "the seals given on loading would not be written");
        check(old.byId(copy.id()).parts().equals(CopyParts.NONE) && old.protectedCount() == 0, "a copy saved before parts loads with some");

        // a hand-edited save: one chest inside the bounds and one outside, a door outside
        CompoundTag edited = saved.copy();
        CompoundTag c = edited.getList("copies", Tag.TAG_COMPOUND).getCompound(0);
        CompoundTag parts = new CompoundTag();
        parts.putLongArray("chests", new long[]{new BlockPos(5, 5, 5).asLong(), new BlockPos(50, 5, 5).asLong()});
        ListTag doors = new ListTag();
        doors.add(new net.minecraft.nbt.IntArrayTag(new int[]{38, 5, 5, 42, 7, 5}));
        parts.put("vault_doors", doors);
        c.put("parts", parts);
        CopyIndex trimmed = CopyIndex.load(edited);
        check(trimmed.isProtected(new BlockPos(5, 5, 5)) && !trimmed.isProtected(new BlockPos(50, 5, 5)) && !trimmed.isProtected(new BlockPos(39, 6, 5)),
                "a saved part outside the bounds was kept, or one inside was lost");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void parts_that_do_not_fit_are_refused_and_a_copy_with_none_still_registers(GameTestHelper h) {
        CopyIndex index = new CopyIndex();
        BoundingBox box = new BoundingBox(0, 0, 0, 40, 20, 40);
        BoundingBox door = new BoundingBox(5, 1, 5, 7, 3, 5);
        refused(() -> index.register(box, false, List.of(), null, List.of(), new CopyParts(List.of(new BoundingBox(39, 1, 5, 41, 3, 5)), null, null, List.of(), "", List.of())), "a door across the bounds");
        refused(() -> index.register(box, false, List.of(), null, List.of(), new CopyParts(List.of(new BoundingBox(0, 0, 0, 4, 4, 4)), null, null, List.of(), "", List.of())), "a door of 125 blocks");
        refused(() -> index.register(box, false, List.of(), null, List.of(), new CopyParts(List.of(), new BoundingBox(38, 1, 38, 41, 2, 39), null, List.of(), "", List.of())), "an altar outside");
        refused(() -> index.register(box, false, List.of(), null, List.of(), new CopyParts(List.of(), null, new BlockPos(41, 1, 1), List.of(), "", List.of())), "a Legendary chest outside");
        refused(() -> index.register(box, false, List.of(), null, List.of(), new CopyParts(List.of(), null, null, List.of(new BlockPos(1, 21, 1)), "", List.of())), "a chest outside");
        refused(() -> index.register(box, false, List.of(), null, List.of(), new CopyParts(List.of(), null, null, List.of(), "p", List.of(new BlockPos(-1, 1, 1)))), "a puzzle spot outside");
        refused(() -> index.register(box, false, List.of(), null, List.of(), new CopyParts(List.of(), null, null, List.of(), "", List.of(new BlockPos(1, 1, 1)))), "puzzle spots with no puzzle");
        List<BlockPos> many = new ArrayList<>();
        for (int x = 0; x <= 40; x++) for (int z = 0; z <= 40; z++) for (int y = 0; y < 3; y++) many.add(new BlockPos(x, y, z));
        refused(() -> index.register(box, false, List.of(), null, List.of(), new CopyParts(List.of(), null, null, List.of(), "p", many)), "more than " + CopyParts.MAX_SPOTS + " protected spots");
        check(index.all().isEmpty() && index.protectedCount() == 0, "a refused copy was kept, or its spots");

        // the older ways to register still work, with no parts and a seal
        DungeonCopy three = index.register(box, false, List.of());
        DungeonCopy four = index.register(new BoundingBox(100, 0, 0, 140, 20, 40), false, List.of(), new BlockPos(101, 1, 1));
        DungeonCopy five = index.register(new BoundingBox(200, 0, 0, 240, 20, 40), false, List.of(), null, List.of());
        for (DungeonCopy c : List.of(three, four, five)) check(c.parts().isEmpty() && index.isSealed(c.id()), "an older register gave " + c.parts() + " / " + index.seal(c.id()));
        check(index.protectedCount() == 0, "a copy with no parts protects something");
        DungeonCopy full = index.register(new BoundingBox(300, 0, 0, 340, 20, 40), false, List.of(), null, List.of(),
                new CopyParts(List.of(door.moved(300, 0, 0)), null, null, List.of(), "", List.of()));
        check(index.protectedCount() == 9 && index.isProtected(new BlockPos(306, 2, 5)), "a fitting door is not protected");
        index.remove(full.id());
        check(index.protectedCount() == 0, "a removed copy's door is still protected");
        h.succeed();
    }

    private static void refused(Runnable register, String what) {
        try {
            register.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new GameTestAssertException(what + " was accepted");
    }

    @GameTest(template = EMPTY)
    public void a_puzzle_report_reaches_only_its_copys_rule_and_the_return_resets_it(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        CopyIndex index = CopyIndex.get(level);
        String id = "dbl_test_puzzle_" + RULES.incrementAndGet() + "_" + UUID.randomUUID();
        String throwing = id + "_throws";
        List<PuzzleAct> heard = new ArrayList<>();
        List<Long> resets = new ArrayList<>();
        PuzzleRules.register(id, new PuzzleRule() {
            @Override
            public void acted(PuzzleAct act) {
                heard.add(act);
                if (heard.size() == 2) act.solve();
            }

            @Override
            public void reset(ServerLevel l, DungeonCopy copy, long seed) {
                resets.add(seed);
            }
        });
        PuzzleRules.register(throwing, act -> {
            throw new IllegalStateException("a faulty rule, on purpose");
        });
        DungeonCopy copy = index.register(TrapBaseGameTests.absoluteBox(h, BlockPos.ZERO, new BlockPos(23, 9, 11)), false, List.of(), null, List.of(),
                new CopyParts(List.of(), null, null, List.of(), id, List.of(h.absolutePos(new BlockPos(6, 1, 4)), h.absolutePos(new BlockPos(7, 1, 4)))));
        DungeonCopy noRule = index.register(TrapBaseGameTests.absoluteBox(h, new BlockPos(0, 0, 12), new BlockPos(11, 9, 23)), false, List.of(), null, List.of(),
                new CopyParts(List.of(), null, null, List.of(), id + "_none", List.of(h.absolutePos(new BlockPos(3, 1, 15)))));
        DungeonCopy faulty = index.register(TrapBaseGameTests.absoluteBox(h, new BlockPos(12, 0, 12), new BlockPos(23, 9, 23)), false, List.of(), null, List.of(),
                new CopyParts(List.of(), null, null, List.of(), throwing, List.of(h.absolutePos(new BlockPos(15, 1, 15)))));
        try {
            ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
            ServerPlayer spectator = MockPlayers.serverPlayer(h, GameType.SPECTATOR);
            long seed = index.seal(copy.id()).seed();
            check(PuzzleRules.report(level, player, h.absolutePos(new BlockPos(6, 1, 4))) == PuzzleRules.Heard.HEARD, "a report at the copy's spot was not heard");
            check(heard.size() == 1 && heard.get(0).copy().id() == copy.id() && heard.get(0).player() == player
                    && heard.get(0).spot().equals(h.absolutePos(new BlockPos(6, 1, 4))) && heard.get(0).seed() == seed && !heard.get(0).solved(), "the rule heard " + heard);
            check(index.isSealed(copy.id()), "one report opened the seal");
            check(PuzzleRules.report(level, player, h.absolutePos(new BlockPos(8, 1, 4))) == PuzzleRules.Heard.NOT_A_SPOT, "a block the copy did not register was heard");
            check(PuzzleRules.report(level, player, h.absolutePos(new BlockPos(6, 1, 4)).offset(0, 0, 40)) == PuzzleRules.Heard.NOT_A_SPOT, "a block outside every copy was heard");
            check(PuzzleRules.report(level, spectator, h.absolutePos(new BlockPos(6, 1, 4))) == PuzzleRules.Heard.NOT_A_PLAYER, "a spectator was heard");
            check(PuzzleRules.report(level, player, h.absolutePos(new BlockPos(3, 1, 15))) == PuzzleRules.Heard.NO_RULE, "a copy whose puzzle has no rule heard a report");
            check(PuzzleRules.report(level, player, h.absolutePos(new BlockPos(15, 1, 15))) == PuzzleRules.Heard.FAILED && index.isSealed(faulty.id()),
                    "a rule that throws was not caught, or opened its copy");
            check(heard.size() == 1, "the rule heard reports that were not its copy's: " + heard);

            check(PuzzleRules.report(level, player, h.absolutePos(new BlockPos(7, 1, 4))) == PuzzleRules.Heard.HEARD, "the second report was not heard");
            check(!index.isSealed(copy.id()) && index.seal(copy.id()).bossAlive(), "the rule's solve did not open the seal while the boss lives");
            check(PuzzleRules.report(level, player, h.absolutePos(new BlockPos(7, 1, 4))) == PuzzleRules.Heard.HEARD && heard.get(2).solved(), "a report after the solve does not say it is solved");

            CopySeals.bossReturned(level, copy.id());
            check(resets.size() == 1 && resets.get(0) == index.seal(copy.id()).seed() && resets.get(0) != seed, "the return reset the rule with " + resets);
            check(index.isSealed(copy.id()), "the return did not close the seal");
            CopySeals.bossReturned(level, faulty.id()); // a rule's failure never stops the return
            check(index.isSealed(faulty.id()), "the faulty copy is not sealed after its return");
        } finally {
            PuzzleRules.unregister(id);
            PuzzleRules.unregister(throwing);
            index.remove(copy.id());
            index.remove(noRule.id());
            index.remove(faulty.id());
        }
        h.succeed();
    }
}
