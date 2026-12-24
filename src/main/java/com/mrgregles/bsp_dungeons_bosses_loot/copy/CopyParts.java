package com.mrgregles.bsp_dungeons_bosses_loot.copy;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The parts of a copy that its seal and its puzzle work through (New Blocks brief, rules 3 and 5): where the generator put
 * its vault doors, its Boss Altar, its Legendary chest and its other chests, and which puzzle it rolled with that
 * puzzle's spots. Every one of these blocks is a <b>protected spot</b> (D211): a survival player, an explosion, a piston
 * or a creature cannot break or move it while the copy stands.
 *
 * @param vaultDoors     each vault door's doorway, every block of it (a 3 by 3 door is nine blocks)
 * @param altar          the Boss Altar's blocks, or null when the copy has none
 * @param legendaryChest the Legendary chest, sealed while the boss lives (D34), or null when the copy has none
 * @param chests         the copy's other chests (the Legendary chest need not be listed again)
 * @param puzzle         the id of the puzzle the copy rolled (its rule in {@link com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules}), empty for none
 * @param puzzleSpots    every block the puzzle uses, ours or vanilla: a tile or piece at one of them reports to the rule
 * @param vaults         each vault's inner space (DBL-2d4, D207): the one block round it, its walls, floor, ceiling and
 *                       the wall its door stands in, takes a minute a block to mine and no blast or piston breaks it, as
 *                       a Sealing Room's shell ({@code trap/RoomShells}); the walls are not protected spots
 */
public record CopyParts(List<BoundingBox> vaultDoors, @Nullable BoundingBox altar, @Nullable BlockPos legendaryChest,
                        List<BlockPos> chests, String puzzle, List<BlockPos> puzzleSpots, List<BoundingBox> vaults) {
    /** A copy with none of these parts (every copy registered before DBL-2d1, and arena copies with no vault). */
    public static final CopyParts NONE = new CopyParts(List.of(), null, null, List.of(), "", List.of(), List.of());
    /** The most blocks one door or altar may take: a 3 by 3 door is 9, the 3 by 2 altar at most 12. */
    public static final int MAX_PART_BLOCKS = 64;
    /** The most protected spots one copy may hold. */
    public static final int MAX_SPOTS = 4096;
    /** The most vaults one copy may hold, and the widest a vault's inner space may be each way. */
    public static final int MAX_VAULTS = 16, MAX_VAULT_SPAN = 64;

    public CopyParts {
        vaultDoors = List.copyOf(vaultDoors);
        vaults = vaults == null ? List.of() : List.copyOf(vaults);
        legendaryChest = legendaryChest == null ? null : legendaryChest.immutable();
        chests = chests.stream().map(BlockPos::immutable).toList();
        puzzle = puzzle == null ? "" : puzzle;
        puzzleSpots = puzzleSpots.stream().map(BlockPos::immutable).toList();
    }

    /** Parts with no vault walls (the form before DBL-2d4). */
    public CopyParts(List<BoundingBox> vaultDoors, @Nullable BoundingBox altar, @Nullable BlockPos legendaryChest,
                     List<BlockPos> chests, String puzzle, List<BlockPos> puzzleSpots) {
        this(vaultDoors, altar, legendaryChest, chests, puzzle, puzzleSpots, List.of());
    }

    public boolean isEmpty() {
        return vaultDoors.isEmpty() && altar == null && legendaryChest == null && chests.isEmpty() && puzzle.isEmpty() && puzzleSpots.isEmpty() && vaults.isEmpty();
    }

    /** Whether {@code pos} is one of the puzzle's spots. */
    public boolean isPuzzleSpot(BlockPos pos) {
        return puzzleSpots.contains(pos);
    }

    /** Every protected block of the copy, each once: the vault doors, the altar, the Legendary chest, the chests and the puzzle's spots. */
    public Set<BlockPos> protectedSpots() {
        Set<BlockPos> out = new LinkedHashSet<>();
        for (BoundingBox door : vaultDoors) addBox(out, door);
        if (altar != null) addBox(out, altar);
        if (legendaryChest != null) out.add(legendaryChest);
        out.addAll(chests);
        out.addAll(puzzleSpots);
        return out;
    }

    private static void addBox(Set<BlockPos> out, BoundingBox box) {
        BlockPos.betweenClosedStream(box).forEach(p -> out.add(p.immutable()));
    }

    /**
     * Refuses parts that do not fit the copy: every part inside its bounds, no door or altar larger than
     * {@link #MAX_PART_BLOCKS}, at most {@link #MAX_SPOTS} protected spots, at most {@link #MAX_VAULTS} vaults, each no
     * wider than {@link #MAX_VAULT_SPAN} and with its walls (one block round it) inside the bounds.
     *
     * @throws IllegalArgumentException naming the first part that does not fit
     */
    void check(BoundingBox bounds) {
        for (BoundingBox door : vaultDoors) checkBox(bounds, door, "vault door");
        if (altar != null) checkBox(bounds, altar, "altar");
        if (legendaryChest != null && !bounds.isInside(legendaryChest)) throw new IllegalArgumentException("the Legendary chest " + legendaryChest + " lies outside " + bounds);
        for (BlockPos p : chests) if (!bounds.isInside(p)) throw new IllegalArgumentException("chest " + p + " lies outside " + bounds);
        for (BlockPos p : puzzleSpots) if (!bounds.isInside(p)) throw new IllegalArgumentException("puzzle spot " + p + " lies outside " + bounds);
        if (puzzle.isEmpty() && !puzzleSpots.isEmpty()) throw new IllegalArgumentException("puzzle spots with no puzzle");
        int n = protectedSpots().size();
        if (n > MAX_SPOTS) throw new IllegalArgumentException(n + " protected spots, more than " + MAX_SPOTS);
        if (vaults.size() > MAX_VAULTS) throw new IllegalArgumentException(vaults.size() + " vaults, more than " + MAX_VAULTS);
        for (BoundingBox v : vaults) {
            if (!vaultFits(bounds, v)) throw new IllegalArgumentException("the vault " + v + " is wider than " + MAX_VAULT_SPAN + " or its walls lie outside " + bounds);
        }
    }

    /** Whether a vault's inner space is no wider than {@link #MAX_VAULT_SPAN} each way and its walls lie inside {@code bounds}. */
    private static boolean vaultFits(BoundingBox bounds, BoundingBox v) {
        if (v.getXSpan() > MAX_VAULT_SPAN || v.getYSpan() > MAX_VAULT_SPAN || v.getZSpan() > MAX_VAULT_SPAN) return false;
        return bounds.isInside(v.minX() - 1, v.minY() - 1, v.minZ() - 1) && bounds.isInside(v.maxX() + 1, v.maxY() + 1, v.maxZ() + 1);
    }

    /** These parts with every part that does not fit inside {@code bounds} left out (a saved copy is never trusted further than its bounds). */
    CopyParts within(BoundingBox bounds) {
        List<BoundingBox> doors = vaultDoors.stream().filter(d -> fits(bounds, d)).toList();
        BoundingBox a = altar != null && fits(bounds, altar) ? altar : null;
        BlockPos legendary = legendaryChest != null && bounds.isInside(legendaryChest) ? legendaryChest : null;
        List<BlockPos> spots = puzzle.isEmpty() ? List.of() : puzzleSpots.stream().filter(bounds::isInside).toList();
        List<BoundingBox> v = vaults.stream().filter(b -> vaultFits(bounds, b)).limit(MAX_VAULTS).toList();
        return new CopyParts(doors, a, legendary, chests.stream().filter(bounds::isInside).toList(), puzzle, spots, v);
    }

    private static boolean fits(BoundingBox bounds, BoundingBox part) {
        return bounds.isInside(part.minX(), part.minY(), part.minZ()) && bounds.isInside(part.maxX(), part.maxY(), part.maxZ())
                && (long) part.getXSpan() * part.getYSpan() * part.getZSpan() <= MAX_PART_BLOCKS;
    }

    private static void checkBox(BoundingBox bounds, BoundingBox part, String what) {
        if (!bounds.isInside(part.minX(), part.minY(), part.minZ()) || !bounds.isInside(part.maxX(), part.maxY(), part.maxZ())) {
            throw new IllegalArgumentException("the " + what + " " + part + " lies outside " + bounds);
        }
        long blocks = (long) part.getXSpan() * part.getYSpan() * part.getZSpan();
        if (blocks > MAX_PART_BLOCKS) throw new IllegalArgumentException("the " + what + " " + part + " is " + blocks + " blocks, more than " + MAX_PART_BLOCKS);
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        if (!vaultDoors.isEmpty()) {
            ListTag doors = new ListTag();
            for (BoundingBox d : vaultDoors) doors.add(boxTag(d));
            tag.put("vault_doors", doors);
        }
        if (altar != null) tag.put("altar", boxTag(altar));
        if (legendaryChest != null) tag.putLong("legendary_chest", legendaryChest.asLong());
        if (!chests.isEmpty()) tag.put("chests", posTag(chests));
        if (!puzzle.isEmpty()) tag.putString("puzzle", puzzle);
        if (!puzzleSpots.isEmpty()) tag.put("puzzle_spots", posTag(puzzleSpots));
        if (!vaults.isEmpty()) {
            ListTag list = new ListTag();
            for (BoundingBox v : vaults) list.add(boxTag(v));
            tag.put("vaults", list);
        }
        return tag;
    }

    /** The parts a saved tag holds. Parts that cannot be read are left out; a missing tag gives {@link #NONE}. */
    static CopyParts load(CompoundTag tag) {
        List<BoundingBox> doors = new ArrayList<>();
        ListTag doorList = tag.getList("vault_doors", Tag.TAG_INT_ARRAY);
        for (int i = 0; i < doorList.size(); i++) {
            BoundingBox d = box(doorList.getIntArray(i));
            if (d != null) doors.add(d);
        }
        BoundingBox altar = tag.contains("altar", Tag.TAG_INT_ARRAY) ? box(tag.getIntArray("altar")) : null;
        BlockPos legendary = tag.contains("legendary_chest", Tag.TAG_LONG) ? BlockPos.of(tag.getLong("legendary_chest")) : null;
        List<BoundingBox> vaults = new ArrayList<>();
        ListTag vaultList = tag.getList("vaults", Tag.TAG_INT_ARRAY);
        for (int i = 0; i < vaultList.size(); i++) {
            BoundingBox v = box(vaultList.getIntArray(i));
            if (v != null) vaults.add(v);
        }
        return new CopyParts(doors, altar, legendary, positions(tag, "chests"), tag.getString("puzzle"), positions(tag, "puzzle_spots"), vaults);
    }

    private static IntArrayTag boxTag(BoundingBox b) {
        return new IntArrayTag(new int[]{b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ()});
    }

    @Nullable
    private static BoundingBox box(int[] b) {
        return b.length == 6 ? new BoundingBox(b[0], b[1], b[2], b[3], b[4], b[5]) : null;
    }

    private static LongArrayTag posTag(List<BlockPos> list) {
        long[] out = new long[list.size()];
        for (int i = 0; i < out.length; i++) out[i] = list.get(i).asLong();
        return new LongArrayTag(out);
    }

    private static List<BlockPos> positions(CompoundTag tag, String key) {
        if (!tag.contains(key, Tag.TAG_LONG_ARRAY)) return List.of();
        List<BlockPos> out = new ArrayList<>();
        for (long l : tag.getLongArray(key)) out.add(BlockPos.of(l));
        return out;
    }
}
