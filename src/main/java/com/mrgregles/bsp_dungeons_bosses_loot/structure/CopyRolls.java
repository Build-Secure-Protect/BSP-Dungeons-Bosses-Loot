package com.mrgregles.bsp_dungeons_bosses_loot.structure;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * What one copy rolled, from its seed alone when its structure start is made (D352): no block is read. Each trap spot's
 * band (D64, D78: mild 50 %, mid 35 %, deadly 15 % on levels 1 and 2; 35 %, 40 %, 25 % on levels 3 and 4 and in the boss
 * corridor, D79), then a kind of that band, then a pit's depth, among the variants the export kept; its puzzle, only among
 * the pool's puzzles that have a rule (D342); each dressed room's kind (D353); last, its palette, at even odds among the
 * file's (D440, D443), drawn after the rest so a seed rolls the same traps, puzzle and rooms as before palettes rolled;
 * after that, in a form with ore, its ore veins ({@link #veins}, D434), so a seed still rolls the same copy as before;
 * last of all, its turn (D372, D496): one of four quarter turns, a quarter each, never mirrored.
 *
 * @param traps  each trap spot's variant (its index in the spot's list), or -1 when the spot keeps no variant
 * @param puzzle the rolled puzzle's index in the file's pool, or -1 when the pool has no puzzle with a rule
 * @param rooms  each dressed room's variant, or -1 when it has none
 * @param palette the palette the copy is written in (0, the first, for a file with one, and for a copy saved before)
 * @param ores   the ore candidates that are ore (indexes into the file's {@link DungeonFile.Ores}), vein by vein
 * @param veins  how many of {@code ores} each vein holds, in order
 * @param kinds  each vein's kind of ore, in order: an index into the file's {@link DungeonFile.Ores} kinds (0 for a copy
 *               saved before kinds rolled, and for every Carvers' Deep copy)
 * @param turn   quarter turns clockwise the copy is written in ({@link Turn}), 0 to 3; 0 for a copy saved before turns rolled
 */
public record CopyRolls(int[] traps, int puzzle, int[] rooms, int palette, int[] ores, int[] veins, int[] kinds, int turn) {
    /** Rolls whose every vein is of the first kind of ore. */
    public CopyRolls(int[] traps, int puzzle, int[] rooms, int palette, int[] ores, int[] veins, int turn) {
        this(traps, puzzle, rooms, palette, ores, veins, new int[veins.length], turn);
    }

    /** Rolls in the first palette. */
    public CopyRolls(int[] traps, int puzzle, int[] rooms) {
        this(traps, puzzle, rooms, 0);
    }

    /** Rolls with no ore. */
    public CopyRolls(int[] traps, int puzzle, int[] rooms, int palette) {
        this(traps, puzzle, rooms, palette, new int[0], new int[0]);
    }

    /** Rolls unturned. */
    public CopyRolls(int[] traps, int puzzle, int[] rooms, int palette, int[] ores, int[] veins) {
        this(traps, puzzle, rooms, palette, ores, veins, 0);
    }

    /** These rolls written in {@code quarters} quarter turns clockwise instead. */
    public CopyRolls withTurn(int quarters) {
        return new CopyRolls(traps, puzzle, rooms, palette, ores, veins, kinds, quarters);
    }

    /** D434: a middle form (three levels) has 20 to 28 ore blocks, a large one (four) 28 to 40. */
    public static final int MIDDLE_FEWEST = 20, MIDDLE_MOST = 28, LARGE_FEWEST = 28, LARGE_MOST = 40;
    /** D570: a First Reliquary copy (the page's {@code ores} kit) has 20 to 40 ore blocks. */
    public static final int RELIQUARY_FEWEST = 20, RELIQUARY_MOST = 40;
    /** D570: of every five veins in a row of a First Reliquary copy, the second and the fourth are Illyrium (two in five). */
    static final int KIND_CYCLE = 5;
    /** The page's {@code ores} kit's level shares: a tenth on level 1, 0.15 on 2, 0.35 on 4, level 3 what is left. */
    static final double[] SHARE_RELIQUARY = {0.10, 0.15, 0.0, 0.35};
    static final int RELIQUARY_REST = 2;

    /** How many kinds of ore the page's kit {@code kit} rolls: Magnatite one (D434), Tetrium and Illyrium two (D570); 0 for a kit no copy rolls. */
    public static int kindsOf(String kit) {
        return switch (kit) {
            case "magnatite" -> 1;
            case "ores" -> 2;
            default -> 0;
        };
    }

    /** A vein is 3 to 6 blocks (fewer only where its level's share runs out, as the page's kit does). */
    public static final int VEIN_FEWEST = 3, VEIN_MOST = 6;
    /** The page's level shares: of four levels a little on 1 and most on 3 and 4; of three, most on 2 and 3. */
    static final double[] SHARE_FOUR = {0.10, 0.15, 0.40, 0.35}, SHARE_THREE = {0.12, 0.38, 0.50};
    /** As the page's kit: at most this many vein starts tried a level, and this many tries to grow each vein. */
    static final int VEIN_TRIES = 300, GROW_TRIES = 40;
    private static final int[][] SIDES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    /** Levels 1 and 2: mild 50 %, mid 35 %, deadly 15 % (D64). */
    static final double[] UPPER = {0.50, 0.35, 0.15};
    /** Levels 3 and 4 and the boss corridor: mild 35 %, mid 40 %, deadly 25 % (D79). */
    static final double[] LOWER = {0.35, 0.40, 0.25};
    static final List<String> BANDS = List.of("mild", "mid", "deadly");

    /** The rolls of a copy of {@code file} with {@code seed}: the same seed always rolls the same copy. */
    public static CopyRolls roll(DungeonFile file, long seed) {
        RandomSource r = RandomSource.create(seed ^ 0x2C0B1E5D3A7F9E1L);
        int[] traps = new int[file.traps.size()];
        for (int i = 0; i < traps.length; i++) traps[i] = trap(file.traps.get(i), r);
        List<DungeonFile.Puzzle> ruled = file.ruledPuzzles();
        int puzzle = -1;
        if (!ruled.isEmpty()) puzzle = file.puzzles.indexOf(ruled.get(r.nextInt(ruled.size())));
        int[] rooms = new int[file.rooms.size()];
        for (int i = 0; i < rooms.length; i++) {
            int n = file.rooms.get(i).variants().size();
            rooms[i] = n == 0 ? -1 : r.nextInt(n);
        }
        int palette = file.paletteCount() > 1 ? r.nextInt(file.paletteCount()) : 0;
        List<Integer> kindsRolled = new ArrayList<>();
        List<int[]> veins = veins(file, traps, puzzle, rooms, r, kindsRolled);
        int[] sizes = new int[veins.size()];
        int n = 0;
        for (int i = 0; i < sizes.length; i++) n += sizes[i] = veins.get(i).length;
        int[] ores = new int[n];
        n = 0;
        for (int[] v : veins) for (int c : v) ores[n++] = c;
        // last of all, so every roll before it stays as it was (D496)
        int turn = r.nextInt(Turn.TURNS);
        return new CopyRolls(traps, puzzle, rooms, palette, ores, sizes, kindsRolled.stream().mapToInt(Integer::intValue).toArray(), turn);
    }

    /**
     * A copy's ore veins (D82, D434), as the page's Magnatite kit grows them, from the file's candidates: 20 to 28 blocks
     * in a form of three levels, 28 to 40 in one of four (none where the file has no candidates: the small forms); spread
     * by the page's level shares, each level's share rounded and the last level taking what is left; on each level, veins
     * started at a random candidate (one already ore is a try spent) and grown to 3 to 6 blocks (no more than the level
     * still wants) by touching candidates of the same level, a random block of the vein and a random side each try.
     * Never in a cell the copy's rolled trap variants, puzzle or room dressings write. Each vein's candidate indexes.
     * <p>The First Reliquary's {@code ores} kit (D570) differs only where its page's does: 20 to 40 blocks, its own level
     * shares (level 3 taking what is left), and each vein's kind, Tetrium or Illyrium, from a cycle of five started at a
     * random place (the second and fourth of every five Illyrium). Those draws are made only for that kit, so every
     * Carvers' Deep seed rolls the same veins as before.
     */
    public static List<int[]> veins(DungeonFile file, int[] traps, int puzzle, int[] rooms, RandomSource r) {
        return veins(file, traps, puzzle, rooms, r, new ArrayList<>());
    }

    /** {@link #veins(DungeonFile, int[], int, int[], RandomSource)}, each vein's kind added to {@code kinds} in order. */
    static List<int[]> veins(DungeonFile file, int[] traps, int puzzle, int[] rooms, RandomSource r, List<Integer> kinds) {
        DungeonFile.Ores o = file.ores;
        List<int[]> out = new ArrayList<>();
        if (o == null || o.pos().length == 0) return out;
        boolean reliquary = "ores".equals(o.kit()) && o.levels() >= 4;
        int n = reliquary ? RELIQUARY_FEWEST + r.nextInt(RELIQUARY_MOST - RELIQUARY_FEWEST + 1)
                : o.levels() >= 4 ? LARGE_FEWEST + r.nextInt(LARGE_MOST - LARGE_FEWEST + 1) : MIDDLE_FEWEST + r.nextInt(MIDDLE_MOST - MIDDLE_FEWEST + 1);
        int cycle = reliquary ? r.nextInt(KIND_CYCLE) : 0, started = 0;
        IntOpenHashSet written = new IntOpenHashSet();
        for (int i = 0; i < traps.length; i++) if (traps[i] >= 0) for (int p : file.traps.get(i).variants().get(traps[i]).cells().pos()) written.add(p);
        if (puzzle >= 0) for (int p : file.puzzles.get(puzzle).cells().pos()) written.add(p);
        for (int i = 0; i < rooms.length; i++) if (rooms[i] >= 0) for (int p : file.rooms.get(i).variants().get(rooms[i]).cells().pos()) written.add(p);
        Int2IntOpenHashMap at = new Int2IntOpenHashMap();
        at.defaultReturnValue(-1);
        double[] share = reliquary ? SHARE_RELIQUARY : o.levels() >= 4 ? SHARE_FOUR : SHARE_THREE;
        int rest = reliquary ? RELIQUARY_REST : share.length - 1;
        List<List<Integer>> pools = new ArrayList<>();
        for (int l = 0; l < share.length; l++) pools.add(new ArrayList<>());
        for (int i = 0; i < o.pos().length; i++) {
            if (written.contains(o.pos()[i])) continue;
            at.put(o.pos()[i], i);
            if (o.level()[i] <= share.length) pools.get(o.level()[i] - 1).add(i);
        }
        int[] quota = new int[share.length];
        int given = 0;
        for (int l = 0; l < share.length; l++) if (l != rest) given += quota[l] = (int) Math.round(n * share[l]);
        quota[rest] = n - given;
        boolean[] ore = new boolean[o.pos().length];
        for (int l = 0; l < share.length; l++) {
            List<Integer> pool = pools.get(l);
            int by = 0, tries = 0;
            while (by < quota[l] && !pool.isEmpty() && tries++ < VEIN_TRIES) {
                int start = pool.get(r.nextInt(pool.size()));
                if (ore[start]) continue;
                int size = Math.min(quota[l] - by, VEIN_FEWEST + r.nextInt(VEIN_MOST - VEIN_FEWEST + 1));
                List<Integer> vein = new ArrayList<>();
                vein.add(start);
                ore[start] = true;
                for (int k = 0; vein.size() < size && k < GROW_TRIES; k++) {
                    int c = o.pos()[vein.get(r.nextInt(vein.size()))];
                    int[] d = SIDES[r.nextInt(SIDES.length)];
                    int x = DungeonFile.x(c) + d[0], y = DungeonFile.y(c) + d[1], z = DungeonFile.z(c) + d[2];
                    if (x < 0 || y < 0 || z < 0 || x > 255 || y > 255 || z > 255) continue;
                    int e = at.get(x | z << 8 | y << 16);
                    if (e < 0 || ore[e] || o.level()[e] != l + 1) continue;
                    vein.add(e);
                    ore[e] = true;
                }
                by += vein.size();
                out.add(vein.stream().mapToInt(Integer::intValue).toArray());
                int place = (cycle + started++) % KIND_CYCLE;
                kinds.add(reliquary && (place == 1 || place == 3) ? 1 : 0);
            }
        }
        return out;
    }

    /** A trap spot's roll: its band by its level, then a kind of that band, then one of that kind's depths. */
    static int trap(DungeonFile.TrapSpotData spot, RandomSource r) {
        if (spot.variants().isEmpty()) return -1;
        double[] weights = spot.level() >= 3 ? LOWER : UPPER;
        double roll = r.nextDouble();
        int band = roll < weights[0] ? 0 : roll < weights[0] + weights[1] ? 1 : 2;
        // a band the export left empty (never: its checks keep one of each) falls back to the nearest milder band, then any
        List<String> kinds = List.of();
        for (int b = band; b >= 0 && kinds.isEmpty(); b--) kinds = kindsOf(spot, BANDS.get(b));
        if (kinds.isEmpty()) kinds = spot.variants().stream().map(DungeonFile.TrapVariant::kind).distinct().toList();
        String kind = kinds.get(r.nextInt(kinds.size()));
        List<Integer> depths = new ArrayList<>();
        for (int v = 0; v < spot.variants().size(); v++) if (spot.variants().get(v).kind().equals(kind)) depths.add(v);
        return depths.get(r.nextInt(depths.size()));
    }

    private static List<String> kindsOf(DungeonFile.TrapSpotData spot, String band) {
        return spot.variants().stream().filter(v -> v.band().equals(band)).map(DungeonFile.TrapVariant::kind).distinct().toList();
    }

    /** These rolls, if each fits {@code file} (a file changed since the copy was made is not trusted further). */
    public boolean fits(DungeonFile file) {
        if (traps.length != file.traps.size() || rooms.length != file.rooms.size()) return false;
        for (int i = 0; i < traps.length; i++) if (traps[i] < -1 || traps[i] >= file.traps.get(i).variants().size()) return false;
        for (int i = 0; i < rooms.length; i++) if (rooms[i] < -1 || rooms[i] >= file.rooms.get(i).variants().size()) return false;
        if (palette < 0 || palette >= file.paletteCount()) return false;
        if (turn < 0 || turn >= Turn.TURNS) return false;
        if (!oresFit(file)) return false;
        return puzzle == -1 || puzzle >= 0 && puzzle < file.puzzles.size() && !file.puzzles.get(puzzle).rule().isEmpty();
    }

    /** The ores and veins agree, each is a candidate of the file, ore once (none where the file has none), and each vein of a kind the file names. */
    private boolean oresFit(DungeonFile file) {
        int n = file.ores == null ? 0 : file.ores.pos().length, sum = 0, kindsNamed = file.ores == null ? 0 : file.ores.kinds();
        if (kinds.length != veins.length) return false;
        for (int k : kinds) if (k < 0 || k >= kindsNamed) return false;
        for (int v : veins) {
            if (v < 1 || v > VEIN_MOST) return false;
            sum += v;
        }
        if (sum != ores.length) return false;
        IntOpenHashSet seen = new IntOpenHashSet();
        for (int c : ores) if (c < 0 || c >= n || !seen.add(c)) return false;
        return true;
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putIntArray("traps", traps);
        tag.putInt("puzzle", puzzle);
        tag.putIntArray("rooms", rooms);
        tag.putInt("palette", palette);
        tag.putIntArray("ores", ores);
        tag.putIntArray("veins", veins);
        tag.putIntArray("kinds", kinds);
        tag.putInt("turn", turn);
        return tag;
    }

    static CopyRolls load(CompoundTag tag) {
        int[] veins = tag.getIntArray("veins");
        // no kinds saved before DBL-8b3a: every vein the first kind (every Carvers' Deep copy's only kind)
        int[] kinds = tag.contains("kinds", Tag.TAG_INT_ARRAY) ? tag.getIntArray("kinds") : new int[veins.length];
        return new CopyRolls(tag.getIntArray("traps"), tag.contains("puzzle") ? tag.getInt("puzzle") : -1, tag.getIntArray("rooms"), tag.getInt("palette"),
                tag.getIntArray("ores"), veins, kinds, tag.getInt("turn")); // none saved before DBL-4b1: unturned (D496)
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof CopyRolls c && Arrays.equals(traps, c.traps) && puzzle == c.puzzle && Arrays.equals(rooms, c.rooms) && palette == c.palette
                && Arrays.equals(ores, c.ores) && Arrays.equals(veins, c.veins) && Arrays.equals(kinds, c.kinds) && turn == c.turn;
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(traps) * 31 + puzzle * 7 + Arrays.hashCode(rooms) * 3 + palette + Arrays.hashCode(ores) * 17 + Arrays.hashCode(veins) * 13 + Arrays.hashCode(kinds) * 19 + turn * 101;
    }

    @Override
    public String toString() {
        return "CopyRolls[traps=" + Arrays.toString(traps) + ", puzzle=" + puzzle + ", rooms=" + Arrays.toString(rooms) + ", palette=" + palette + ", ores=" + ores.length + " in " + veins.length + " veins (kinds " + Arrays.toString(kinds) + "), turn=" + turn + "]";
    }
}
