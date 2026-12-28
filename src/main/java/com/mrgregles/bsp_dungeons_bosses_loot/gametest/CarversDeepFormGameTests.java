package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.Counterweights;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.FittingStones;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.RailYard;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyPiece;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRecord;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonFile;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.chunksOf;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.clear;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.far;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.fillLand;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.generate;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.hold;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.piece;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.place;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.release;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.seedFor;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.within;

/**
 * The Carvers' Deep's nine forms as exported (DBL-8a2; D361, D413, D427, D432 to D438, D450 to D454): the Open Pit, the
 * Slanted Mine and the Workshop Terraces, each small, middle and large. Every file reads with its parts and its whole pool
 * (the counterweights, the rail yard and the fitting stones, each with its rule); every block of every palette exists; and
 * in each form each puzzle of the pool, rolled by a seed search and laid by the copy piece in far land (only the chunks of
 * its room), is what its own rule reads: the counterweights' five stones, pan and seventeen gate tiles, the rail yard's
 * seven switches and eight bays with a gate tile beyond each, the fitting stones' valid socket with three stones in a small
 * form and four in the others and one free sill spot more. The per-form placed-copy tests (D439) are DBL-8a3's.
 *
 * <p>The tests with no world stand in their own batch ({@code dbl_carvers_forms}); the far-land ones in another
 * ({@code dbl_carvers_forms_far}), each form in a strip of its own (slots 30 to 38 of {@link DungeonStructureGameTests#far}).
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class CarversDeepFormGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    /** The nine forms, design then size. */
    static final List<String> FORMS = List.of("1s", "1m", "1l", "2s", "2m", "2l", "3s", "3m", "3l");
    /** The pool in the page's order, and each puzzle's rule. */
    static final List<String> CODES = List.of("carPB", "carPD", "carPE");
    static final List<String> RULES = List.of(Counterweights.ID, RailYard.ID, FittingStones.ID);

    /** A packed position of a file, from its lowest corner, as x,y,z. */
    static String cell(int p) {
        return DungeonFile.x(p) + "," + DungeonFile.y(p) + "," + DungeonFile.z(p);
    }

    /** A form's file: a Carvers' Deep form by its name ({@code 2m}), another dungeon's by its file's ({@code first_reliquary/2}). */
    static ResourceLocation fileId(String form) {
        return new ResourceLocation(BspDungeonsBossesLoot.MODID, form.contains("/") ? form : "carvers_deep/" + form);
    }

    /** A form's structure, named as {@link #fileId} names its file ({@code first_reliquary/2} is {@code first_reliquary_2}). */
    static ResourceLocation structureId(String form) {
        return new ResourceLocation(BspDungeonsBossesLoot.MODID, form.contains("/") ? form.replace('/', '_') : "carvers_deep_" + form);
    }

    static DungeonFile file(String form) {
        DungeonFile f = DungeonFile.get(fileId(form));
        check(f != null, "the form " + form + "'s file does not read");
        return f;
    }

    static DungeonStructure structure(ServerLevel level, String form) {
        Structure s = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(structureId(form));
        if (!(s instanceof DungeonStructure d)) throw new GameTestAssertException("the structure " + structureId(form) + " is not a dungeon structure: " + s);
        return d;
    }

    // ---- the files ---------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, batch = "dbl_carvers_forms")
    public void every_carvers_deep_form_reads_with_its_parts_and_its_whole_pool(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (String form : FORMS) {
            DungeonFile f = file(form);
            structure(level, form);
            check("carvers_deep".equals(f.dungeon), form + " is not a Carvers' Deep file: " + f.dungeon);
            check(f.sizeX <= 255 && f.sizeY <= 255 && f.sizeZ <= 255, form + " is wider than a packed position holds");
            check(f.paletteCount() == 3 && f.paletteNames.equals(List.of("A", "B", "C")), form + " does not carry the three palettes: " + f.paletteNames);
            // the whole pool, each puzzle with its rule (D342: the dungeon ships with its whole pool)
            check(f.puzzles.size() == 3 && f.ruledPuzzles().size() == 3, form + " has " + f.puzzles.size() + " puzzles, " + f.ruledPuzzles().size() + " with a rule");
            for (int i = 0; i < 3; i++) {
                DungeonFile.Puzzle p = f.puzzles.get(i);
                check(CODES.get(i).equals(p.code()) && RULES.get(i).equals(p.rule()), form + "'s puzzle " + i + " is " + p.code() + " (" + p.rule() + ")");
            }
            int stones = form.endsWith("s") ? 3 : 4;
            check(f.puzzles.get(0).spots().length == 31 && f.puzzles.get(0).weights().size() == 5, form + "'s counterweights hold " + f.puzzles.get(0).spots().length + " spots");
            check(f.puzzles.get(1).spots().length == 122, form + "'s rail yard holds " + f.puzzles.get(1).spots().length + " spots, not 122 (55 rails, 7 switch tiles, 48 floors, 4 levers, 8 gate tiles)");
            check(f.puzzles.get(2).spots().length == stones + 1 + 32, form + "'s fitting stones hold " + f.puzzles.get(2).spots().length + " spots, not " + (stones + 33));
            // one Legendary chest, on the altar's step; a vault behind its door; the entrance; guards and one boss
            DungeonFile.Parts parts = f.parts;
            long legendary = parts.chests().stream().filter(c -> "L".equals(c.tier())).count();
            check(legendary == 1 && parts.altar() != null, form + " has " + legendary + " Legendary chests and " + (parts.altar() == null ? "no" : "an") + " altar");
            check(parts.chests().stream().filter(c -> "L".equals(c.tier())).allMatch(c -> c.pos() == parts.altar().step()), form + "'s Legendary chest is not on the altar's step");
            check(!parts.vaultDoors().isEmpty() && parts.vaultDoors().size() == parts.vaults().size(), form + " has " + parts.vaultDoors().size() + " vault doors and " + parts.vaults().size() + " vaults");
            check(parts.chests().stream().filter(c -> "E".equals(c.tier())).count() >= 2, form + " has fewer than two Epic chests");
            check(parts.entrance() >= 0, form + " has no entrance");
            check(parts.guards().length > 0 && parts.boss().length == 1, form + " has " + parts.guards().length + " guard spots and " + parts.boss().length + " bosses");
            // every trap spot keeps a trap in each band
            for (DungeonFile.TrapSpotData spot : f.traps) {
                for (String band : List.of("mild", "mid", "deadly")) {
                    check(spot.variants().stream().anyMatch(v -> band.equals(v.band())), form + "'s trap spot at " + cell(spot.pos()) + " keeps no " + band + " trap");
                }
            }
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "dbl_carvers_forms")
    public void every_block_of_every_palette_of_every_form_exists(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        boolean lootr = ModList.get().isLoaded("lootr");
        int entries = 0;
        for (String form : FORMS) {
            CompoundTag root;
            try (InputStream in = level.getServer().getResourceManager().getResource(new ResourceLocation(BspDungeonsBossesLoot.MODID, "dungeons/carvers_deep/" + form + ".nbt")).orElseThrow().open()) {
                root = NbtIo.readCompressed(in);
            } catch (Exception e) {
                throw new GameTestAssertException("the form " + form + " does not read: " + e);
            }
            List<ListTag> palettes = new ArrayList<>();
            palettes.add(root.getList("palette", Tag.TAG_COMPOUND));
            ListTag more = root.getList("palettes", Tag.TAG_LIST);
            for (int i = 0; i < more.size(); i++) palettes.add(more.getList(i));
            check(palettes.size() == 3, form + " carries " + palettes.size() + " palettes");
            for (ListTag pal : palettes) {
                check(pal.size() == palettes.get(0).size(), form + "'s palettes differ in length");
                for (int i = 0; i < pal.size(); i++) {
                    CompoundTag e = pal.getCompound(i);
                    ResourceLocation name = new ResourceLocation(e.getString("Name"));
                    if (!lootr && "lootr".equals(name.getNamespace())) continue;
                    check(BuiltInRegistries.BLOCK.containsKey(name), form + " names the block " + name + ", which does not exist");
                    Block block = BuiltInRegistries.BLOCK.get(name);
                    CompoundTag props = e.getCompound("Properties");
                    for (String key : props.getAllKeys()) {
                        Property<?> p = block.getStateDefinition().getProperty(key);
                        check(p != null && p.getValue(props.getString(key)).isPresent(), form + " gives " + name + " the state " + key + "=" + props.getString(key) + ", which it has not");
                    }
                    entries++;
                }
            }
            check(DungeonFile.get(fileId(form)) != null, form + " is refused by the reader");
        }
        check(entries > 9 * 3 * 100, "only " + entries + " palette entries read");
        h.succeed();
    }

    /**
     * D376, D438, D446: in every form and palette, no gravel or sand of the base rests on anything but a whole block (the
     * writer sets its palette's block that does not fall there), and every ladder of the base has a whole block written
     * behind it (a stone of the palette where its back was the land).
     */
    @GameTest(template = EMPTY, batch = "dbl_carvers_forms")
    public void no_loose_fill_hangs_and_every_ladder_has_a_wall_in_every_form_and_palette(GameTestHelper h) {
        int fills = 0, ladders = 0;
        for (String form : FORMS) {
            DungeonFile f = file(form);
            java.util.Map<Integer, Integer> base = new java.util.HashMap<>();
            for (DungeonFile.Column c : f.columns) for (int i = 0; i < c.pos().length; i++) base.put(c.pos()[i], c.state()[i]);
            for (int pal = 0; pal < f.paletteCount(); pal++) {
                for (java.util.Map.Entry<Integer, Integer> e : base.entrySet()) {
                    int p = e.getKey();
                    net.minecraft.world.level.block.state.BlockState st = f.state(pal, e.getValue());
                    if (st.getBlock() instanceof net.minecraft.world.level.block.FallingBlock) {
                        fills++;
                        Integer under = DungeonFile.y(p) > 0 ? base.get(p - (1 << 16)) : null;
                        boolean land = under == null && DungeonFile.y(p) - 1 < f.originY;   // the ground the copy leaves as it was
                        check(land || under != null && !f.open[under], form + " (palette " + f.paletteNames.get(pal) + ") lays " + st + " over " + (under == null ? "nothing" : f.state(pal, under)) + " at " + cell(p));
                    }
                    if (st.getBlock() instanceof net.minecraft.world.level.block.LadderBlock) {
                        ladders++;
                        Direction back = st.getValue(net.minecraft.world.level.block.LadderBlock.FACING).getOpposite();
                        int x = DungeonFile.x(p) + back.getStepX(), z = DungeonFile.z(p) + back.getStepZ();
                        Integer behind = x < 0 || z < 0 || x > 255 || z > 255 ? null : base.get(x | z << 8 | DungeonFile.y(p) << 16);
                        check(behind != null && !f.open[behind], form + " (palette " + f.paletteNames.get(pal) + ") leaves the ladder at " + cell(p) + " with " + (behind == null ? "the land" : f.state(pal, behind)) + " behind it");
                    }
                }
            }
        }
        check(fills > 0 && ladders > 0, "no loose fill (" + fills + ") or ladders (" + ladders + ") were looked at");
        h.succeed();
    }

    // ---- each form's puzzles, laid by the copy piece and read by their rules --------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_forms_far")
    public void the_open_pit_small_lays_each_puzzle_as_its_rule_reads_it(GameTestHelper h) {
        puzzles(h, "1s", 30);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_forms_far")
    public void the_open_pit_middle_lays_each_puzzle_as_its_rule_reads_it(GameTestHelper h) {
        puzzles(h, "1m", 31);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_forms_far")
    public void the_open_pit_large_lays_each_puzzle_as_its_rule_reads_it(GameTestHelper h) {
        puzzles(h, "1l", 32);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_forms_far")
    public void the_slanted_mine_small_lays_each_puzzle_as_its_rule_reads_it(GameTestHelper h) {
        puzzles(h, "2s", 33);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_forms_far")
    public void the_slanted_mine_middle_lays_each_puzzle_as_its_rule_reads_it(GameTestHelper h) {
        puzzles(h, "2m", 34);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_forms_far")
    public void the_slanted_mine_large_lays_each_puzzle_as_its_rule_reads_it(GameTestHelper h) {
        puzzles(h, "2l", 35);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_forms_far")
    public void the_workshop_terraces_small_lay_each_puzzle_as_its_rule_reads_it(GameTestHelper h) {
        puzzles(h, "3s", 36);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_forms_far")
    public void the_workshop_terraces_middle_lay_each_puzzle_as_its_rule_reads_it(GameTestHelper h) {
        puzzles(h, "3m", 37);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_forms_far")
    public void the_workshop_terraces_large_lay_each_puzzle_as_its_rule_reads_it(GameTestHelper h) {
        puzzles(h, "3l", 38);
    }

    /** One puzzle room laid: the start, its piece moved to the far place, the chunks of the room held and written. */
    record Laid(String form, int puzzle, StructureStart start, CopyPiece piece, List<ChunkPos> chunks, String key) {
    }

    /** Each puzzle of the form's pool in turn: a seed that rolls it, its room laid, its registered copy read by its rule. */
    private static void puzzles(GameTestHelper h, String form, int slot) {
        GameTestSequence seq = h.startSequence();
        Laid[] now = new Laid[1];
        for (int k = 0; k < 3; k++) {
            int puzzle = k;
            // a step that fails leaves now[0] empty: every later step fails as a test failure, never with a null
            seq.thenExecute(() -> {
                        now[0] = null;
                        now[0] = lay(h, form, puzzle, slot);
                    })
                    .thenWaitUntil(() -> check(now[0] != null && CopyIndex.get(h.getLevel()).byKey(now[0].key()) != null, "the copy rolling " + RULES.get(puzzle) + " is not laid or not registered yet"))
                    .thenExecute(() -> {
                        check(now[0] != null, "the copy rolling " + RULES.get(puzzle) + " was not laid");
                        try {
                            read(h.getLevel(), now[0]);
                        } finally {
                            lift(h.getLevel(), now[0]);
                        }
                    });
        }
        seq.thenSucceed();
    }

    /** Lays the room of puzzle {@code k} of the form's pool: a seed rolling it, its piece at the far place, the room's chunks written. */
    static Laid lay(GameTestHelper h, String form, int k, int slot) {
        ServerLevel level = h.getLevel();
        DungeonFile f = file(form);
        DungeonStructure structure = structure(level, form);
        BlockPos origin = far(h, slot, 0);
        ChunkPos chunk = new ChunkPos(origin);
        int index = -1;
        for (int i = 0; i < f.puzzles.size(); i++) if (RULES.get(k).equals(f.puzzles.get(i).rule())) index = i;
        check(index >= 0, form + " has no " + RULES.get(k));
        int want = index;
        long seed = seedFor(level, structure, chunk, r -> r.puzzle() == want);
        StructureStart start = generate(level, structure, seed, chunk);
        CopyPiece piece = piece(start);
        BlockPos at = piece.corner().offset(f.originX, f.originY, f.originZ);
        for (StructurePiece p : start.getPieces()) p.move(origin.getX() - at.getX(), origin.getY() - at.getY(), origin.getZ() - at.getZ());
        // the room: every spot of the puzzle, and three blocks round them, inside the copy
        BoundingBox room = null;
        for (int s : f.puzzles.get(index).spots()) {
            BlockPos p = DungeonFile.at(piece.corner(), s);
            room = room == null ? new BoundingBox(p) : room.encapsulate(p);
        }
        check(room != null, form + "'s " + RULES.get(k) + " has no spots");
        List<ChunkPos> chunks = chunksOf(room.inflatedBy(3));
        BoundingBox box = piece.getBoundingBox();
        for (ChunkPos c : chunks) hold(level, c, 0);
        for (ChunkPos c : chunks) {
            BoundingBox part = within(box, c);
            clear(level, part);
            fillLand(level, part, origin.getY());
        }
        for (ChunkPos c : chunks) place(level, start, c);
        CopyRecord record = piece.record(structureId(form).toString());
        check(record != null, form + "'s copy has no record");
        return new Laid(form, k, start, piece, chunks, record.key(level.dimension()));
    }

    /** The registered copy's puzzle read by its own rule (D413, D427, D436, D452, D453). */
    static void read(ServerLevel level, Laid laid) {
        DungeonCopy copy = CopyIndex.get(level).byKey(laid.key());
        check(copy != null, laid.form() + "'s copy is not registered");
        String form = laid.form(), rule = RULES.get(laid.puzzle());
        check(rule.equals(copy.parts().puzzle()), form + "'s copy registered the puzzle " + copy.parts().puzzle() + ", not " + rule);
        switch (rule) {
            case Counterweights.ID -> {
                Counterweights.Room r = Counterweights.Room.read(level, copy);
                check(r != null, form + ": the counterweights' room does not read");
                int[] w = r.weights(level);
                Arrays.sort(w);
                check(Arrays.equals(w, new int[]{1, 2, 3, 5, 8}), form + ": the counterweights' stones weigh " + Arrays.toString(w));
                check(r.pan().size() == 4 && r.panTiles().size() == 4 && r.gate().size() == 17, form + ": the counterweights' pan holds " + r.pan().size()
                        + " spots over " + r.panTiles().size() + " tiles and its gate " + r.gate().size() + " tiles");
                check(r.spots().size() == 10, form + ": the counterweights have " + r.spots().size() + " spots a stone may stand on, not 10 (six sill, four pan)");
            }
            case RailYard.ID -> {
                RailYard.Room r = RailYard.Room.read(level, copy);
                check(r != null, form + ": the rail yard does not read");
                RailYard.Yard y = r.yard();
                check(y.switches() == 7 && y.bays() == 8 && y.root() >= 0, form + ": the rail yard reads " + y.switches() + " switches and " + y.bays() + " bays, root " + y.root());
                for (int[] c : y.child()) for (int n : c) check(n != RailYard.LOST, form + ": a switch's way leads nowhere");
                check(r.levers().size() == 4 && r.gate().size() == 8 && r.switchTiles().size() == 7, form + ": the rail yard has " + r.levers().size() + " levers, "
                        + r.gate().size() + " gate tiles and " + r.switchTiles().size() + " switch tiles");
                for (int i = 0; i < 8; i++) {
                    BlockPos bay = r.bays().get(i), tile = r.gate().get(i);
                    check(tile.getY() == bay.getY() + 1 && bay.distManhattan(tile.below()) == 1, form + ": gate tile " + (i + 1) + " at " + tile + " is not in the wall beyond bay " + (i + 1) + " at " + bay);
                }
            }
            case FittingStones.ID -> {
                FittingStones.Room r = FittingStones.Room.read(level, copy);
                check(r != null && r.valid(), form + ": the fitting stones' room is not valid");
                int stones = form.endsWith("s") ? 3 : 4;
                check(r.tiles().size() == 16 && r.stones().size() == stones && r.sill().size() == stones + 1, form + ": the fitting stones read " + r.tiles().size()
                        + " tiles, " + r.stones().size() + " stones and " + r.sill().size() + " sill spots");
                check(r.wall().getAxis() != Direction.Axis.Y, form + ": the socket's wall is not upright");
            }
            default -> throw new GameTestAssertException("no reading for " + rule);
        }
    }

    /** Takes the laid room away: the cart, the blocks (the copy forgotten with them), the held chunks. */
    static void lift(ServerLevel level, Laid laid) {
        BoundingBox box = laid.piece().getBoundingBox();
        RailYard.removeCarts(level, AABB.of(box).inflate(2));
        for (ChunkPos c : laid.chunks()) clear(level, within(box, c));
        DungeonCopy copy = CopyIndex.get(level).byKey(laid.key());
        if (copy != null) CopyIndex.get(level).remove(copy.id());
        for (ChunkPos c : laid.chunks()) release(level, c, 0);
    }
}
