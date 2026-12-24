package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyParts;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.MemoryMark;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;

/**
 * One copy's saved entry (DBL-3c5, D459). The index saves some of its lists in the order of hash maps, and a map that
 * has held many copies keeps a larger table than a freshly loaded one, so a save, load and save of the whole index can
 * come back in another order with nothing lost. A test that saves a copy compares that copy's own entry: its compound
 * in {@code copies} and its lines in every other list, each list sorted. {@link #differences} names what differs.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class SavedCopyEntryGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    /** The index's lists whose lines name their copy under {@code copy}. */
    static final List<String> LISTS = List.of("marks", "sealing_rooms", "seals", "keys", "trap_returns");

    private static void check(boolean ok, String failure) {
        if (!ok) throw new GameTestAssertException(failure);
    }

    /** The saved entry of copy {@code id} in a saved index: its compound under {@code copies}, and its lines in every other list, sorted. */
    static CompoundTag ownEntry(CompoundTag saved, int id) {
        CompoundTag out = new CompoundTag();
        ListTag mine = new ListTag();
        for (Tag t : saved.getList("copies", Tag.TAG_COMPOUND)) if (((CompoundTag) t).getInt("id") == id) mine.add(t.copy());
        out.put("copies", mine);
        for (String list : LISTS) {
            List<Tag> lines = new ArrayList<>();
            for (Tag t : saved.getList(list, Tag.TAG_COMPOUND)) if (((CompoundTag) t).getInt("copy") == id) lines.add(t.copy());
            lines.sort(Comparator.comparing(Tag::toString));
            ListTag sorted = new ListTag();
            sorted.addAll(lines);
            out.put(list, sorted);
        }
        return out;
    }

    /**
     * What differs in copy {@code id}'s entry between two saves of the index, list by list, each as "first / second";
     * empty when nothing does. A copy missing from the first save is a difference too.
     */
    static String differences(CompoundTag first, CompoundTag second, int id) {
        CompoundTag a = ownEntry(first, id), b = ownEntry(second, id);
        StringBuilder out = new StringBuilder();
        if (a.getList("copies", Tag.TAG_COMPOUND).size() != 1) out.append("copy ").append(id).append(" is not saved once in the first save; ");
        for (String list : new TreeSet<>(a.getAllKeys())) {
            if (!a.get(list).equals(b.get(list))) out.append(list).append(": ").append(a.get(list)).append(" / ").append(b.get(list)).append("; ");
        }
        return out.toString();
    }

    /** The copy's lines in {@code marks}, in the order they were saved. */
    private static List<Tag> marksInOrder(CompoundTag saved, int id) {
        List<Tag> out = new ArrayList<>();
        for (Tag t : saved.getList("marks", Tag.TAG_COMPOUND)) if (((CompoundTag) t).getInt("copy") == id) out.add(t);
        return out;
    }

    private static CompoundTag line(CompoundTag saved, String list, int id) {
        for (Tag t : saved.getList(list, Tag.TAG_COMPOUND)) if (((CompoundTag) t).getInt("copy") == id) return (CompoundTag) t;
        throw new GameTestAssertException("copy " + id + " has no line in " + list + ": " + saved);
    }

    private static CompoundTag copyTag(CompoundTag saved, int id) {
        for (Tag t : saved.getList("copies", Tag.TAG_COMPOUND)) if (((CompoundTag) t).getInt("id") == id) return (CompoundTag) t;
        throw new GameTestAssertException("copy " + id + " is not in the saved index: " + saved);
    }

    @GameTest(template = EMPTY)
    public void a_copys_saved_entry_survives_a_load_when_the_index_saves_in_another_order(GameTestHelper h) {
        CopyIndex index = new CopyIndex(); // a free-standing index: nothing of the level's is touched
        // many copies registered and most of them removed: the maps keep the larger tables they grew
        List<DungeonCopy> stir = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            BoundingBox box = new BoundingBox(i * 100, 0, 0, i * 100 + 20, 20, 20);
            stir.add(index.register("dbl_3c5/stir_" + i, box, false, List.of(), null, List.of(), CopyParts.NONE, List.of(new BlockPos(i * 100 + 2, 2, 2))));
        }
        BoundingBox bounds = new BoundingBox(10_000, 0, 0, 10_030, 20, 30);
        BoundingBox vault = new BoundingBox(10_010, 2, 10, 10_012, 4, 12);
        DungeonCopy own = index.register("dbl_3c5/own", bounds, false, List.of(), new BlockPos(10_001, 2, 1), List.of(),
                new CopyParts(List.of(), null, null, List.of(), "", List.of(), List.of(vault)), List.of(new BlockPos(10_020, 2, 20), new BlockPos(10_021, 2, 20)));
        // the copy's own marks are stirred too: thirty players marked, all but six of the marks forgotten as they run out
        for (int i = 0; i < 30; i++) {
            index.mark(own.id(), new UUID(i + 1, 7), new MemoryMark(new BlockPos(10_005, 2, 5), new BlockPos(10_005, 2, 6), i % 5 == 0 ? 4_242L + i : 0L));
        }
        for (int i = 0; i < 30; i++) if (i % 5 != 0) check(index.markOf(own.id(), new UUID(i + 1, 7), CopyIndex.MARK_LASTS_TICKS) == null, "a mark that ran out was kept");
        List<DungeonCopy> kept = new ArrayList<>();
        for (int i = 0; i < stir.size(); i++) {
            if (i % 7 == 0) kept.add(stir.get(i));
            else index.remove(stir.get(i).id());
        }

        CompoundTag saved = index.save(new CompoundTag());
        CopyIndex loaded = CopyIndex.load(saved.copy());
        CompoundTag again = loaded.save(new CompoundTag());
        // the stir worked: the whole index saves in another order, as the level's did when the vault test failed (KE5)
        check(!again.equals(saved), "the index saves in the same order after its stir: this test no longer shows KE5's flake");
        check(!marksInOrder(saved, own.id()).equals(marksInOrder(again, own.id())), "the copy's marks save in the same order after their stir: the sort in ownEntry is not shown");
        // the vault test's own save check passes on it
        check(VaultDoorGameTests.savedAndLoaded(index, own).equals(saved), "a second save of the index differs from the first");
        // nothing lost: every copy's own entry, the kept and this test's, is the same in both saves
        kept.add(own);
        for (DungeonCopy c : kept) {
            String diff = differences(saved, again, c.id());
            check(diff.isEmpty(), "copy " + c.id() + "'s saved entry differs after a load: " + diff);
        }
        check(loaded.byKey("dbl_3c5/own") != null && loaded.byKey("dbl_3c5/own").parts().vaults().equals(List.of(vault)), "the copy's key or vault did not survive a load");
        check(ownEntry(saved, own.id()).getList("keys", Tag.TAG_COMPOUND).size() == 1 && ownEntry(saved, own.id()).getList("marks", Tag.TAG_COMPOUND).size() == 6
                && ownEntry(saved, own.id()).getList("seals", Tag.TAG_COMPOUND).size() == 1, "the copy's own entry is not read whole: " + ownEntry(saved, own.id()));

        // what does differ is named: the copy's vault, a mark, its seal, its key, and the copy missing
        CompoundTag edited = again.copy();
        copyTag(edited, own.id()).getCompound("parts").put("vaults", new ListTag());
        check(differences(saved, edited, own.id()).startsWith("copies: "), "a lost vault was not named: " + differences(saved, edited, own.id()));
        edited = again.copy();
        for (Tag t : edited.getList("marks", Tag.TAG_COMPOUND)) if (((CompoundTag) t).getInt("copy") == own.id() && ((CompoundTag) t).getLong("time") == 4_247L) ((CompoundTag) t).putLong("time", 4_248L);
        check(differences(saved, edited, own.id()).startsWith("marks: "), "a changed mark was not named: " + differences(saved, edited, own.id()));
        edited = again.copy();
        line(edited, "seals", own.id()).putLong("seed", line(edited, "seals", own.id()).getLong("seed") + 1);
        check(differences(saved, edited, own.id()).startsWith("seals: "), "a changed seal was not named: " + differences(saved, edited, own.id()));
        edited = again.copy();
        line(edited, "keys", own.id()).putString("key", "dbl_3c5/other");
        check(differences(saved, edited, own.id()).startsWith("keys: "), "a changed key was not named: " + differences(saved, edited, own.id()));
        edited = again.copy();
        line(edited, "keys", own.id()).put("guards_waiting", new IntArrayTag(new int[]{1}));
        check(differences(saved, edited, own.id()).startsWith("keys: "), "a changed guard spot was not named: " + differences(saved, edited, own.id()));
        check(!differences(edited, saved, kept.get(0).id() + 1_000).isEmpty(), "a copy missing from the save was not named");
        // only its own: another copy's changed key says nothing of this copy's entry
        edited = again.copy();
        line(edited, "keys", kept.get(1).id()).putString("key", "dbl_3c5/other");
        check(differences(saved, edited, own.id()).isEmpty(), "another copy's key was counted as this copy's: " + differences(saved, edited, own.id()));
        check(!differences(saved, edited, kept.get(1).id()).isEmpty(), "the other copy's changed key was not named for it");
        h.succeed();
    }
}
