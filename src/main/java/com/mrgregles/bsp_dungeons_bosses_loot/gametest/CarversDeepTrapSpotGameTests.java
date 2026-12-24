package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.TrapSpot;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyPiece;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRecord;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRolls;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonFile;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.SealingRooms;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepCopyGameTests.seedOf;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepFormGameTests.FORMS;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepFormGameTests.cell;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepFormGameTests.file;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * Every trap spot of every Carvers' Deep form rolls every trap (D455, DBL-8a2b): the Slanted Mine's and the Workshop Terraces'
 * spots that could never hold a Sealing Room were moved or their corridors lengthened, as D454 did for the small Open Pit. For
 * each of the nine forms: each spot keeps all fourteen kinds of the page's list in their bands, the pits at their depths, and
 * one Sealing Room; with every spot rolling its Sealing Room at once, the copy's rooms pass {@link SealingRooms#check} as the
 * server reads them on registration, each room's walls, floor and ceiling written whole by the copy and its inner space open;
 * and the copy's own rolls reach every kept variant of every spot. Nothing stands on a floor trap (D465, DBL-8a2c): the cell over
 * each crumbling tile, flame vent, recall rune and pit lid is air as the copy writes it.
 *
 * <p>No world: the tests stand in a batch of their own ({@code dbl_carvers_traps}).
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class CarversDeepTrapSpotGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    /** The page's traps (tools/preview/carvers_deep_versions.html, TRAPS): each kind and its band. */
    static final Map<String, String> KINDS = new LinkedHashMap<>();
    static {
        for (String k : List.of("shallow pit", "arrows", "crumbling tiles", "watcher statue")) KINDS.put(k, "mild");
        for (String k : List.of("deep pit", "slowing arrows", "flame vents", "recall rune", "mirror shade")) KINDS.put(k, "mid");
        for (String k : List.of("lava pit", "poison arrows", "spike pit", "pendulum blade", "sealing room")) KINDS.put(k, "deadly");
    }
    /** The forms' trap spots: the Open Pit 3, 5, 7; the Slanted Mine 3, 5, 8; the Workshop Terraces 3, 4, 6. */
    static final int SPOTS = 44;
    /** Seeds rolled per form: the rarest variant (a deep pit's depth on an upper level, 1.4 %) comes up about 40 times. */
    static final int ROLLS = 3000;

    /** The index of the spot's one Sealing Room variant. */
    static int sealingRoom(DungeonFile.TrapSpotData spot) {
        for (int v = 0; v < spot.variants().size(); v++) if ("sealing room".equals(spot.variants().get(v).kind())) return v;
        return -1;
    }

    @GameTest(template = EMPTY, batch = "dbl_carvers_traps")
    public void every_trap_spot_of_every_form_keeps_every_trap_and_its_sealing_room(GameTestHelper h) {
        int spots = 0;
        for (String form : FORMS) {
            DungeonFile f = file(form);
            for (DungeonFile.TrapSpotData spot : f.traps) {
                spots++;
                String at = form + "'s trap spot at " + cell(spot.pos()) + " (level " + spot.level() + ")";
                Set<String> kept = new HashSet<>();
                for (DungeonFile.TrapVariant v : spot.variants()) {
                    check(KINDS.containsKey(v.kind()) && KINDS.get(v.kind()).equals(v.band()), at + " keeps " + v.kind() + " in the band " + v.band());
                    check(kept.add(v.kind() + " " + v.depth()), at + " keeps " + v.kind() + " " + v.depth() + " twice");
                    if ("shallow pit".equals(v.kind())) check(v.depth() >= 1 && v.depth() <= 5, at + " keeps a shallow pit " + v.depth() + " deep");
                    if ("deep pit".equals(v.kind())) check(v.depth() >= 1 && v.depth() <= 12, at + " keeps a deep pit " + v.depth() + " deep");
                    check("sealing room".equals(v.kind()) == !v.rooms().isEmpty(), at + "'s " + v.kind() + " records " + v.rooms().size() + " Sealing Rooms");
                }
                for (String kind : KINDS.keySet()) {
                    check(spot.variants().stream().anyMatch(v -> v.kind().equals(kind)), at + " keeps no " + kind + " (D455: every spot rolls every trap)");
                }
                // its Sealing Room: one room, with a plate, spouts, doors and a lever recorded as the copy's trap blocks
                int s = sealingRoom(spot);
                DungeonFile.TrapVariant room = spot.variants().get(s);
                check(spot.variants().stream().filter(v -> "sealing room".equals(v.kind())).count() == 1 && room.rooms().size() == 1, at + " keeps more than one Sealing Room");
                for (ResourceLocation part : List.of(SealingRooms.PLATE_ID, SealingRooms.SPOUT_ID, SealingRooms.DOOR_ID, SealingRooms.LEVER_ID)) {
                    check(room.traps().stream().anyMatch(t -> t.block().equals(part)), at + "'s Sealing Room records no " + part);
                }
            }
        }
        check(spots == SPOTS, spots + " trap spots in the nine forms, not " + SPOTS);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "dbl_carvers_traps")
    public void every_sealing_room_of_every_form_closes_and_stands_apart_as_the_server_reads_it(GameTestHelper h) {
        BlockPos corner = new BlockPos(2000, 10, 2000);
        int rooms = 0;
        for (String form : FORMS) {
            DungeonFile f = file(form);
            // every spot rolls its Sealing Room at once, so the rooms are checked whole and apart from one another
            int[] traps = new int[f.traps.size()];
            for (int i = 0; i < traps.length; i++) traps[i] = sealingRoom(f.traps.get(i));
            int[] dressed = new int[f.rooms.size()];
            java.util.Arrays.fill(dressed, -1);
            for (int pal = 0; pal < f.paletteCount(); pal++) {
                CopyRolls rolls = new CopyRolls(traps, -1, dressed, pal);
                check(rolls.fits(f), form + ": the rolls with every Sealing Room do not fit the file");
                CopyPiece piece = new CopyPiece(f, corner, seedOf(pal), rolls);
                CopyRecord record = piece.record("test");
                check(record != null && record.rooms().size() == f.traps.size(), form + " records " + (record == null ? "nothing" : record.rooms().size() + " Sealing Rooms") + ", not " + f.traps.size());
                try {
                    SealingRooms.check(record.box(), record.spots(), record.rooms());
                } catch (IllegalArgumentException e) {
                    throw new net.minecraft.gametest.framework.GameTestAssertException(form + " (palette " + f.paletteNames.get(pal) + "): SealingRooms.check refuses its rooms: " + e.getMessage());
                }
                Map<BlockPos, Integer> cells = piece.cells();
                Set<BlockPos> own = new HashSet<>();
                for (TrapSpot t : record.spots()) own.add(t.pos());
                for (BoundingBox inner : record.rooms()) {
                    String at = form + " (palette " + f.paletteNames.get(pal) + ")'s Sealing Room " + inner;
                    for (int x = inner.minX() - 1; x <= inner.maxX() + 1; x++) for (int y = inner.minY() - 1; y <= inner.maxY() + 1; y++) for (int z = inner.minZ() - 1; z <= inner.maxZ() + 1; z++) {
                        BlockPos p = new BlockPos(x, y, z);
                        Integer st = cells.get(p);
                        if (inner.isInside(p)) {
                            check(st != null && f.open[st], at + " is walled inside at " + p + ": " + (st == null ? "the land" : f.state(pal, st)));
                        } else if (!own.contains(p)) {
                            check(st != null && !f.open[st], at + " is open in its walls at " + p + ": " + (st == null ? "the land" : f.state(pal, st)));
                        } else {
                            check(st != null && BuiltInRegistries.BLOCK.getKey(f.state(pal, st).getBlock()).getNamespace().equals(BspDungeonsBossesLoot.MODID),
                                    at + "'s part at " + p + " is " + (st == null ? "the land" : f.state(pal, st)));
                        }
                    }
                    rooms++;
                }
            }
        }
        check(rooms == SPOTS * 3, rooms + " Sealing Rooms checked, not " + SPOTS * 3);
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 400, batch = "dbl_carvers_traps")
    public void the_rolls_reach_every_trap_of_every_spot_in_every_form(GameTestHelper h) {
        for (String form : FORMS) {
            DungeonFile f = file(form);
            List<int[]> seen = new ArrayList<>();
            for (DungeonFile.TrapSpotData spot : f.traps) seen.add(new int[spot.variants().size()]);
            for (int s = 0; s < ROLLS; s++) {
                CopyRolls r = CopyRolls.roll(f, seedOf(s));
                for (int i = 0; i < r.traps().length; i++) seen.get(i)[r.traps()[i]]++;
            }
            for (int i = 0; i < f.traps.size(); i++) {
                DungeonFile.TrapSpotData spot = f.traps.get(i);
                int room = seen.get(i)[sealingRoom(spot)];
                check(room > 0, form + "'s trap spot at " + cell(spot.pos()) + " rolled no Sealing Room in " + ROLLS + " seeds");
                for (int v = 0; v < spot.variants().size(); v++) {
                    DungeonFile.TrapVariant tv = spot.variants().get(v);
                    check(seen.get(i)[v] > 0, form + "'s trap spot at " + cell(spot.pos()) + " never rolled its " + tv.kind() + " " + tv.depth() + " in " + ROLLS + " seeds");
                }
            }
        }
        h.succeed();
    }
    /** The floor traps (D465): their cells lie in the corridor's floor, and nothing may stand on them. */
    static final Set<String> FLOOR = Set.of("crumbling tiles", "flame vents", "recall rune", "shallow pit", "deep pit", "spike pit", "lava pit");

    @GameTest(template = EMPTY, batch = "dbl_carvers_traps")
    public void no_floor_trap_of_any_form_has_a_block_over_it(GameTestHelper h) {
        BlockPos corner = new BlockPos(2000, 10, 2000);
        Map<String, Integer> checked = new LinkedHashMap<>();
        for (String form : FORMS) {
            DungeonFile f = file(form);
            // each spot's floor variants, rolled in rounds: in round r every spot rolls its r-th floor variant (or none)
            List<List<Integer>> floor = new ArrayList<>();
            int rounds = 0;
            for (DungeonFile.TrapSpotData spot : f.traps) {
                List<Integer> list = new ArrayList<>();
                for (int v = 0; v < spot.variants().size(); v++) if (FLOOR.contains(spot.variants().get(v).kind())) list.add(v);
                floor.add(list);
                rounds = Math.max(rounds, list.size());
            }
            int[] dressed = new int[f.rooms.size()];
            java.util.Arrays.fill(dressed, -1);
            for (int r = 0; r < rounds; r++) {
                int[] traps = new int[f.traps.size()];
                for (int i = 0; i < traps.length; i++) traps[i] = r < floor.get(i).size() ? floor.get(i).get(r) : -1;
                CopyRolls rolls = new CopyRolls(traps, -1, dressed, 0);
                check(rolls.fits(f), form + ": the floor-trap rolls of round " + r + " do not fit the file");
                Map<BlockPos, Integer> cells = new CopyPiece(f, corner, seedOf(0), rolls).cells();
                for (int i = 0; i < traps.length; i++) {
                    if (traps[i] < 0) continue;
                    DungeonFile.TrapSpotData spot = f.traps.get(i);
                    DungeonFile.TrapVariant v = spot.variants().get(traps[i]);
                    int floorY = DungeonFile.y(spot.pos());
                    // its floor cells: the trap blocks in the floor (tiles, vents, the rune), or a pit's lid (its trapdoors)
                    List<Integer> at = new ArrayList<>();
                    for (DungeonFile.TrapRow row : v.traps()) if (DungeonFile.y(row.pos()) == floorY) at.add(row.pos());
                    if (v.kind().endsWith("pit")) for (int c = 0; c < v.cells().pos().length; c++) {
                        int p = v.cells().pos()[c];
                        if (DungeonFile.y(p) == floorY && f.state(0, v.cells().state()[c]).getBlock() instanceof net.minecraft.world.level.block.TrapDoorBlock) at.add(p);
                    }
                    String what = form + "'s trap spot at " + cell(spot.pos()) + ": its " + v.kind() + (v.kind().endsWith("pit") ? " " + v.depth() : "");
                    check(!at.isEmpty(), what + " has no floor cells");
                    for (int p : at) {
                        BlockPos pos = corner.offset(DungeonFile.x(p), DungeonFile.y(p), DungeonFile.z(p));
                        Integer over = cells.get(pos.above());
                        check(over != null && f.state(0, over).isAir(), what + " has " + (over == null ? "the land" : f.state(0, over)) + " over its cell at " + cell(p) + " (D465)");
                    }
                    checked.merge(v.kind().endsWith("pit") ? "pit" : v.kind(), 1, Integer::sum);
                }
            }
        }
        // every spot's tiles, vents and rune, and at least one pit each
        for (String kind : List.of("crumbling tiles", "flame vents", "recall rune")) check(checked.getOrDefault(kind, 0) == SPOTS, checked.getOrDefault(kind, 0) + " " + kind + " checked, not " + SPOTS);
        check(checked.getOrDefault("pit", 0) >= SPOTS * 3, checked.getOrDefault("pit", 0) + " pits checked, fewer than " + SPOTS * 3);
        h.succeed();
    }
}
