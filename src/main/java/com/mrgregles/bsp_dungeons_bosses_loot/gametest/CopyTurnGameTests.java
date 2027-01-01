package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyParts;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.PitLid;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.TrapSpot;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyPiece;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRecord;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRolls;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonFile;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepCopyGameTests.seedOf;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepFormGameTests.FORMS;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepFormGameTests.file;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepFormGameTests.structure;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepFormGameTests.structureId;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.chunkBox;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.chunksOf;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.generateAsRolled;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.piece;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.seedForTurn;

/**
 * Copies turn (DBL-4b1; D372, D496, D503 to D506): a copy rolls one of four quarter turns from its seed, after every other
 * roll, saved with its piece, and is written, recorded and footprinted in it.
 *
 * <p>Every expected position here comes from the game's own turn of a position about the page's origin
 * ({@link BlockPos#rotate}), never from the mod's turning code, and every facing part is checked by what it points at.
 *
 * <ul>
 * <li>Default batch (no world but the test's own chunk): the turn's share and today's rolls kept; a turn saved with its
 * piece, and a piece saved before turns loading unturned; every cell, position, box and facing of the record in every form
 * and turn; the footprint checked where a turned copy lies, in a real overworld of the test's own; the seal line's turn.</li>
 * <li>{@code dbl_carvers_copies_far} (with the unturned ones, D506): each form placed whole in each turn but none (far slots
 * 150 to 176).</li>
 * </ul>
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class CopyTurnGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    /** What {@code /dbl_dev seal} says of each turn (D504). */
    static final List<String> WORDS = List.of(", not turned", ", turned a quarter clockwise", ", turned half round", ", turned a quarter anticlockwise");
    /**
     * Each form's rolls over 2,000 seeds (traps, puzzle, rooms, palette, ore), taken from the code before turns rolled, in a
     * scratch run of {@link #digest} on 2026-12-23: the turn, drawn last, leaves every earlier roll as it was (D496).
     */
    static final Map<String, Long> BEFORE_TURNS = Map.of("1s", 0xda82a0bc1c1fba19L, "1m", 0x3e505e0fac436149L, "1l", 0x74d33491f26f185eL,
            "2s", 0xa3a349a4dbc5fc6fL, "2m", 0xdd0d0defa4fa4108L, "2l", 0x8a274da8c383aedeL,
            "3s", 0x827100de425bc97eL, "3m", 0x477f2cc8b74f895bL, "3l", 0xa08af155b5e9bc6bL);

    /** A digest of the rolls of 2,000 seeds of {@code f}, the turn left out. */
    static long digest(DungeonFile f) {
        long h = 0xCBF29CE484222325L;
        for (int s = 0; s < 2000; s++) {
            CopyRolls r = CopyRolls.roll(f, seedOf(s));
            for (int v : r.traps()) h = (h ^ v) * 0x100000001B3L;
            h = (h ^ r.puzzle()) * 0x100000001B3L;
            for (int v : r.rooms()) h = (h ^ v) * 0x100000001B3L;
            h = (h ^ r.palette()) * 0x100000001B3L;
            for (int v : r.ores()) h = (h ^ v) * 0x100000001B3L;
            for (int v : r.veins()) h = (h ^ v) * 0x100000001B3L;
        }
        return h;
    }

    // ---- the page in the world, by the game's own turn ---------------------------------------------------------------

    /** Where the page's cell {@code p} (from the page's lowest corner) stands for a copy whose page origin stands at {@code origin}, turned {@code rot} about it. */
    static BlockPos map(DungeonFile f, BlockPos origin, Rotation rot, BlockPos p) {
        return origin.offset(new BlockPos(p.getX() - f.originX, p.getY() - f.originY, p.getZ() - f.originZ).rotate(rot));
    }

    static BlockPos map(DungeonFile f, BlockPos origin, Rotation rot, int packed) {
        return map(f, origin, rot, new BlockPos(DungeonFile.x(packed), DungeonFile.y(packed), DungeonFile.z(packed)));
    }

    /** The page's box {@code b} (from the page's lowest corner) in the world, as above. */
    static BoundingBox map(DungeonFile f, BlockPos origin, Rotation rot, BoundingBox b) {
        return BoundingBox.fromCorners(map(f, origin, rot, new BlockPos(b.minX(), b.minY(), b.minZ())), map(f, origin, rot, new BlockPos(b.maxX(), b.maxY(), b.maxZ())));
    }

    /** The lowest corner of the copy whose page origin stands at {@code origin}, turned {@code rot}. */
    static BlockPos cornerOf(DungeonFile f, BlockPos origin, Rotation rot) {
        BoundingBox b = map(f, origin, rot, new BoundingBox(0, 0, 0, f.sizeX - 1, f.sizeY - 1, f.sizeZ - 1));
        return new BlockPos(b.minX(), b.minY(), b.minZ());
    }

    /** The page as one copy draws it: its cells from the page's lowest corner, as palette indexes (an unturned piece at 0, 0, 0). */
    static Map<BlockPos, Integer> page(DungeonFile f, long seed, CopyRolls rolls) {
        return new CopyPiece(f, BlockPos.ZERO, seed, rolls.withTurn(0)).cells();
    }

    // ---- the roll ----------------------------------------------------------------------------------------------------

    /**
     * D496: over 20,000 seeds of each form, each quarter turn comes up a quarter of the time (within two points), one seed
     * always rolls one turn, and the traps, puzzle, rooms, palette and ore of 2,000 seeds are exactly those rolled before
     * turns rolled ({@link #BEFORE_TURNS}).
     */
    @GameTest(template = EMPTY, timeoutTicks = 600)
    public void the_turn_is_the_last_roll_a_quarter_each_and_every_earlier_roll_stays_as_it_was(GameTestHelper h) {
        for (String form : FORMS) {
            DungeonFile f = file(form);
            int[] n = new int[4];
            int seeds = 20000;
            for (int s = 0; s < seeds; s++) n[CopyRolls.roll(f, seedOf(s) ^ 0x5DEECE66DL).turn()]++;
            for (int t = 0; t < 4; t++) check(Math.abs(n[t] / (double) seeds - 0.25) < 0.02, form + ": turn " + t + " came up " + n[t] + " times in " + seeds);
            for (int s = 0; s < 200; s++) check(CopyRolls.roll(f, seedOf(s)).turn() == CopyRolls.roll(f, seedOf(s)).turn(), form + ": one seed rolled two turns");
            long d = digest(f);
            check(d == BEFORE_TURNS.get(form), form + "'s rolls changed: digest " + Long.toHexString(d) + ", before turns " + Long.toHexString(BEFORE_TURNS.get(form)));
        }
        h.succeed();
    }

    /**
     * D496, D503: a piece saves its turn and reads it back (box, rolls, key the same), and answers it when asked which way it
     * faces; a piece saved before turns rolled (no turn in its rolls) reads unturned; a turn outside 0 to 3 does not fit,
     * and a piece read with one writes nothing; rolls differing only in their turn are different copies.
     */
    @GameTest(template = EMPTY)
    public void a_turn_is_saved_with_its_piece_and_a_piece_saved_before_turns_loads_unturned(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        StructurePieceSerializationContext ctx = StructurePieceSerializationContext.fromLevel(level);
        DungeonFile f = file("3s");
        CopyRolls r = CopyRolls.roll(f, seedOf(5));
        BlockPos origin = new BlockPos(4000, 20, -3000);
        for (int t = 0; t < 4; t++) {
            Rotation rot = Rotation.values()[t];
            CopyPiece p = new CopyPiece(f, cornerOf(f, origin, rot), seedOf(5), r.withTurn(t));
            check(p.getRotation() == rot, "a piece turned " + t + " answers " + p.getRotation());
            CompoundTag tag = p.createTag(ctx);
            check(tag.getCompound("rolls").getInt("turn") == t, "the piece saved its turn as " + tag.getCompound("rolls"));
            CopyPiece back = new CopyPiece(ctx, tag);
            check(back.rolls().equals(p.rolls()) && back.rolls().turn() == t && back.getBoundingBox().equals(p.getBoundingBox()) && back.getRotation() == rot
                    && back.record("x").key(level.dimension()).equals(p.record("x").key(level.dimension())), "the piece turned " + t + " read back is another copy");
            for (int u = 0; u < 4; u++) if (u != t) check(!r.withTurn(u).equals(r.withTurn(t)) && r.withTurn(t).fits(f), "rolls turned " + u + " and " + t + " count as one");
        }
        // saved before DBL-4b1: no turn in its rolls
        CopyPiece unturned = new CopyPiece(f, origin.offset(-f.originX, -f.originY, -f.originZ), seedOf(5), r.withTurn(0));
        CompoundTag old = new CopyPiece(f, cornerOf(f, origin, Rotation.CLOCKWISE_180), seedOf(5), r.withTurn(2)).createTag(ctx);
        old.getCompound("rolls").remove("turn");
        old.put("BB", unturned.createTag(ctx).get("BB"));
        old.putInt("cx", unturned.corner().getX());
        old.putInt("cy", unturned.corner().getY());
        old.putInt("cz", unturned.corner().getZ());
        CopyPiece older = new CopyPiece(ctx, old);
        check(older.rolls().turn() == 0 && older.rolls().fits(f) && older.getRotation() == Rotation.NONE && older.cells().equals(unturned.cells())
                && older.record("x").equals(unturned.record("x")), "a piece saved before turns reads " + older.rolls() + ", not the unturned copy");
        // a turn the game never rolls
        for (int bad : new int[]{-1, 4, 7}) check(!r.withTurn(bad).fits(f), "the turn " + bad + " fits");
        CompoundTag wrong = unturned.createTag(ctx);
        wrong.getCompound("rolls").putInt("turn", 7);
        CopyPiece odd = new CopyPiece(ctx, wrong);
        check(odd.cells().isEmpty() && odd.record("x") == null && odd.getRotation() == Rotation.NONE, "a piece read with the turn 7 writes " + odd.cells().size() + " cells");
        h.succeed();
    }

    // ---- the writer and the record -----------------------------------------------------------------------------------

    /**
     * D372: in all nine forms, three seeds each, the copy turned each way about its page origin: its box is the page's box
     * turned (width and depth swapped on a quarter turn), every cell of the page (base, traps, puzzle, rooms, ore) lands where
     * the game turns its place, in the same palette entry, and nothing else is written; each chunk's own pass writes what the
     * copy writes there; every position, box and facing of the record is the unturned record's turned (origin, box, entrance,
     * trap spots with their facings and written states, Sealing Rooms, pits, guard spots, boss, vault doors, altar, Legendary
     * chest, chests and tables, puzzle spots in the rule's order, stone weights, vaults); a turned piece moved (as BSP-Region
     * Guard moves one) moves every position.
     */
    @GameTest(template = EMPTY, timeoutTicks = 1200)
    public void every_cell_and_every_recorded_position_box_and_facing_turns_about_the_copys_middle_in_all_nine_forms(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos origin = new BlockPos(-7000, 30, 9000);
        int records = 0, entries = 0;
        for (String form : FORMS) {
            DungeonFile f = file(form);
            // every palette entry, in every palette and turn: its plain properties kept, and everything it points at turned as
            // the game turns a direction (a block whose own turn forgets its facing, as the game's decorated pot, turned too)
            for (int pal = 0; pal < f.paletteCount(); pal++) {
                for (int i = 0; i < f.states.length; i++) {
                    BlockState page = f.state(pal, i);
                    for (int t = 0; t < 4; t++) {
                        Rotation rot = Rotation.values()[t];
                        BlockState turned = f.state(pal, i, t);
                        check(samePlain(page, turned), form + ": the entry " + page + " turned " + t + " is " + turned);
                        Map<String, List<Direction>> want = new TreeMap<>(), got = new TreeMap<>(pointers(turned));
                        pointers(page).forEach((k, v) -> want.put(k, v.stream().map(rot::rotate).sorted().toList()));
                        got.replaceAll((k, v) -> v.stream().sorted().toList());
                        check(want.equals(got), form + ": the entry " + page + " turned " + t + " points " + got + ", not " + want);
                        // this mod's own blocks turn by their own turn, as anything else that turns them asks; the writer's
                        // help is only for blocks from elsewhere
                        if (BspDungeonsBossesLoot.MODID.equals(net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(page.getBlock()).getNamespace())) {
                            BlockState own = page.rotate(rot);
                            check(own.equals(turned), form + ": this mod's " + page + " turned " + t + " by its own turn is " + own + ", not " + turned);
                        }
                        entries++;
                    }
                }
            }
            for (int s = 0; s < 3; s++) {
                long seed = seedOf(100 + s);
                CopyRolls rolls = CopyRolls.roll(f, seed);
                CopyPiece u = new CopyPiece(f, origin.offset(-f.originX, -f.originY, -f.originZ), seed, rolls.withTurn(0));
                CopyRecord ru = u.record(form);
                Map<BlockPos, Integer> pageCells = page(f, seed, rolls);
                for (int t = 0; t < 4; t++) {
                    Rotation rot = Rotation.values()[t];
                    String what = form + " seed " + s + " turned " + t;
                    CopyPiece p = new CopyPiece(f, cornerOf(f, origin, rot), seed, rolls.withTurn(t));
                    BoundingBox box = map(f, origin, rot, new BoundingBox(0, 0, 0, f.sizeX - 1, f.sizeY - 1, f.sizeZ - 1));
                    check(p.getBoundingBox().equals(box), what + ": the box is " + p.getBoundingBox() + ", not " + box);
                    check(box.getXSpan() == (t % 2 == 0 ? f.sizeX : f.sizeZ) && box.getZSpan() == (t % 2 == 0 ? f.sizeZ : f.sizeX), what + ": the box's spans are not the page's turned");
                    // every cell where the game turns its place
                    Map<BlockPos, Integer> cells = p.cells();
                    check(cells.size() == pageCells.size(), what + " writes " + cells.size() + " cells, the page " + pageCells.size());
                    for (Map.Entry<BlockPos, Integer> e : pageCells.entrySet()) {
                        BlockPos w = map(f, origin, rot, e.getKey());
                        Integer at = cells.get(w);
                        if (at == null || !at.equals(e.getValue())) throw new GameTestAssertException(what + ": the page's cell " + e.getKey() + " (" + e.getValue() + ") is " + at + " at " + w);
                    }
                    // each chunk's own pass writes the copy's cells there, no more
                    Map<ChunkPos, Integer> byChunk = p.writesByChunk();
                    int sum = 0;
                    for (ChunkPos c : chunksOf(box)) {
                        int n = p.cellsIn(chunkBox(level, c));
                        check(n == byChunk.getOrDefault(c, 0), what + ": chunk " + c + "'s pass writes " + n + ", the copy " + byChunk.getOrDefault(c, 0));
                        sum += n;
                    }
                    check(sum == byChunk.values().stream().mapToInt(Integer::intValue).sum(), what + ": the chunks' passes write " + sum);
                    // the record, the unturned one's turned
                    record(f, origin, rot, ru, p.record(form), what);
                    // moved as BSP-Region Guard moves a piece: every position with it
                    CopyRecord before = p.record(form);
                    p.move(17, -3, 40);
                    CopyRecord after = p.record(form);
                    check(after.origin().equals(before.origin().offset(17, -3, 40)) && after.box().equals(before.box().moved(17, -3, 40))
                            && after.parts().legendaryChest().equals(before.parts().legendaryChest().offset(17, -3, 40))
                            && after.parts().puzzleSpots().get(0).equals(before.parts().puzzleSpots().get(0).offset(17, -3, 40))
                            && after.guards().get(0).equals(before.guards().get(0).offset(17, -3, 40))
                            && after.spots().get(0).pos().equals(before.spots().get(0).pos().offset(17, -3, 40)) && after.spots().get(0).facing() == before.spots().get(0).facing(),
                            what + ": a position did not move with the piece");
                    records++;
                }
            }
        }
        BspDungeonsBossesLoot.LOGGER.info("DBL-4b1: {} turned copies' cells and records checked against their pages; {} palette entries in four turns", records, entries / 4);
        h.succeed();
    }

    /** {@code turned} is {@code unturned} (whose page origin stands at {@code origin}) turned {@code rot} about that origin. */
    static void record(DungeonFile f, BlockPos origin, Rotation rot, CopyRecord unturned, CopyRecord turned, String what) {
        Function<BlockPos, BlockPos> m = q -> origin.offset(q.subtract(origin).rotate(rot));
        Function<BoundingBox, BoundingBox> mb = b -> BoundingBox.fromCorners(m.apply(new BlockPos(b.minX(), b.minY(), b.minZ())), m.apply(new BlockPos(b.maxX(), b.maxY(), b.maxZ())));
        check(turned.origin().equals(origin) && unturned.origin().equals(origin), what + ": the origin moved to " + turned.origin());
        check(turned.salt() == unturned.salt() && turned.structure().equals(unturned.structure()), what + ": another copy's record");
        check(turned.box().equals(mb.apply(unturned.box())), what + ": the record's box " + turned.box());
        check(java.util.Objects.equals(turned.entrance(), unturned.entrance() == null ? null : m.apply(unturned.entrance())), what + ": the entrance " + turned.entrance());
        check(turned.spots().size() == unturned.spots().size(), what + ": " + turned.spots().size() + " trap spots");
        for (int i = 0; i < turned.spots().size(); i++) {
            TrapSpot a = unturned.spots().get(i), b = turned.spots().get(i);
            check(b.pos().equals(m.apply(a.pos())) && b.facing() == rot.rotate(a.facing()) && b.block().equals(a.block()) && b.look().equals(a.look())
                            && java.util.Objects.equals(b.state(), a.state() == null ? null : a.state().rotate(rot)),
                    what + ": the trap spot " + b + " is not " + a + " turned");
        }
        check(turned.rooms().equals(unturned.rooms().stream().map(mb).toList()), what + ": the Sealing Rooms " + turned.rooms());
        check(turned.pits().size() == unturned.pits().size(), what + ": the pits");
        for (int i = 0; i < turned.pits().size(); i++) {
            PitLid a = unturned.pits().get(i), b = turned.pits().get(i);
            check(b.plate().equals(m.apply(a.plate())) && b.lid().equals(a.lid().stream().map(m).toList()), what + ": the pit " + b);
        }
        check(turned.guards().equals(unturned.guards().stream().map(m).toList()), what + ": the guard spots");
        check(turned.boss().equals(unturned.boss().stream().map(m).toList()), what + ": the boss");
        Map<BlockPos, String> tables = new HashMap<>();
        unturned.tables().forEach((k, v) -> tables.put(m.apply(k), v));
        check(turned.tables().equals(tables), what + ": the chests' tables");
        Map<BlockPos, Integer> weights = new HashMap<>();
        unturned.weights().forEach((k, v) -> weights.put(m.apply(k), v));
        check(turned.weights().equals(weights), what + ": the stones' weights");
        CopyParts a = unturned.parts(), b = turned.parts();
        check(b.vaultDoors().equals(a.vaultDoors().stream().map(mb).toList()) && java.util.Objects.equals(b.altar(), a.altar() == null ? null : mb.apply(a.altar()))
                        && java.util.Objects.equals(b.legendaryChest(), a.legendaryChest() == null ? null : m.apply(a.legendaryChest()))
                        && b.chests().equals(a.chests().stream().map(m).toList()) && b.puzzle().equals(a.puzzle())
                        && b.puzzleSpots().equals(a.puzzleSpots().stream().map(m).toList()) && b.vaults().equals(a.vaults().stream().map(mb).toList()),
                what + ": the parts " + b + " are not " + a + " turned");
    }

    // ---- where a copy may stand --------------------------------------------------------------------------------------

    /**
     * D492, D496: in a real overworld of the test's own, for the two forms whose page is least square at the small size (1S
     * 38 by 44, 3S 37 by 45), chunks whose start rolls a quarter turn and where the turned footprint and the page's own
     * footprint disagree: the start stands where the turned footprint's corners are on land and never where they are not,
     * whatever the page's own corners would say. Every start made stands its page origin at the chunk's middle, its box the
     * page's box turned about it.
     */
    @GameTest(template = EMPTY, timeoutTicks = 1200)
    public void a_turned_copys_footprint_is_checked_where_it_lies_and_its_middle_stays_at_the_chunks_middle(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        NaturalGenerationGameTests.World w = NaturalGenerationGameTests.World.of(level);
        for (String name : List.of("1s", "3s")) {
            DungeonStructure s = structure(level, name);
            DungeonFile f = file(name);
            List<ChunkPos> turnedLand = new ArrayList<>(), turnedWet = new ArrayList<>();
            int tried = 0;
            for (int i = 0; i < 20000 && (turnedLand.size() < 2 || turnedWet.size() < 2); i++) {
                ChunkPos c = new ChunkPos((i % 141 - 70) * 5, (i / 141 - 70) * 5);
                int t = NaturalGenerationGameTests.turnAt(w, f, c);
                if (t % 2 == 0) continue;
                tried++;
                NaturalGenerationGameTests.Ground turned = NaturalGenerationGameTests.ground(w, f, c, Rotation.values()[t]);
                NaturalGenerationGameTests.Ground page = NaturalGenerationGameTests.ground(w, f, c, Rotation.NONE);
                if (turned == NaturalGenerationGameTests.Ground.LAND && page == NaturalGenerationGameTests.Ground.CORNER_IN_WATER && turnedLand.size() < 2) turnedLand.add(c);
                if (turned == NaturalGenerationGameTests.Ground.CORNER_IN_WATER && page == NaturalGenerationGameTests.Ground.LAND && turnedWet.size() < 2) turnedWet.add(c);
            }
            BspDungeonsBossesLoot.LOGGER.info("DBL-4b1: {} turned a quarter, {} chunks tried: turned footprint on land, page's not {}; the other way {}", name, tried, turnedLand, turnedWet);
            check(turnedLand.size() == 2 && turnedWet.size() == 2, name + ": the test overworld shows too few chunks where the footprints disagree: " + turnedLand + " " + turnedWet);
            for (ChunkPos c : turnedWet) {
                check(s.ownPoint(w.context(level, c, s.biomes()::contains)).isEmpty(), name + " at " + c + ": a start was made with a turned corner in water");
            }
            for (ChunkPos c : turnedLand) {
                Optional<Structure.GenerationStub> stub = s.ownPoint(w.context(level, c, s.biomes()::contains));
                check(stub.isPresent(), name + " at " + c + ": no start where the turned footprint stands on land");
                // the start the form's own rules make there (the pick may name another form at this chunk, D528; the piece is the same)
                StructureStart start = s.generate(w.access(), w.generator(), w.biomes(), w.random(), level.getStructureManager(), NaturalGenerationGameTests.SEED, c, 0, w.heights(),
                        b -> true);
                CopyPiece p = piece(start);
                Rotation rot = Rotation.values()[NaturalGenerationGameTests.turnAt(w, f, c)];
                BlockPos origin = p.record(name).origin();
                check(origin.getX() == c.getMiddleBlockX() && origin.getZ() == c.getMiddleBlockZ() && stub.get().position().equals(origin),
                        name + "'s turned start stands at " + origin + ", not the chunk's middle");
                check(p.getRotation() == rot && p.getBoundingBox().equals(map(f, origin, rot, new BoundingBox(0, 0, 0, f.sizeX - 1, f.sizeY - 1, f.sizeZ - 1))),
                        name + "'s turned start's box is " + p.getBoundingBox());
            }
        }
        h.succeed();
    }

    // ---- the seal line -----------------------------------------------------------------------------------------------

    /**
     * D504: a copy's turn is read from its start in its middle chunk while that chunk is loaded, for each turn; with no such
     * start, or its chunk not loaded (and not loaded for it), "unknown"; a key naming no copy, none; a copy with no key says
     * nothing of a turn.
     */
    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void the_seal_line_reads_a_copys_turn_from_its_start_while_its_middle_chunk_is_loaded(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        DungeonStructure s = structure(level, "1s");
        ChunkPos here = new ChunkPos(h.absolutePos(new BlockPos(1, 1, 1)));
        LevelChunk chunk = level.getChunk(here.x, here.z);
        Map<Structure, StructureStart> before = new HashMap<>(chunk.getAllStarts());
        try {
            for (int t = 0; t < 4; t++) {
                StructureStart start = generateAsRolled(level, s, seedForTurn(level, s, here, r -> true, t), here);
                CopyRecord r = piece(start).record(structureId("1s").toString());
                check(new ChunkPos(r.origin()).equals(here), "the copy's middle is not its start's chunk");
                String key = r.key(level.dimension());
                check(Integer.valueOf(DungeonStructure.TURN_UNKNOWN).equals(DungeonStructure.turnOf(level, key)), "a copy whose start is not kept reads turned " + DungeonStructure.turnOf(level, key));
                chunk.setStartForStructure(s, start);
                check(Integer.valueOf(t).equals(DungeonStructure.turnOf(level, key)), "a copy turned " + t + " reads " + DungeonStructure.turnOf(level, key));
                // another seed at the same place: not this copy
                String other = level.dimension().location() + "|" + structureId("1s") + "|" + r.origin().getX() + "," + r.origin().getY() + "," + r.origin().getZ() + "|" + Long.toHexString(r.salt() + 1);
                check(Integer.valueOf(DungeonStructure.TURN_UNKNOWN).equals(DungeonStructure.turnOf(level, other)), "another seed's copy reads a turn");
                chunk.setAllStarts(before);
            }
        } finally {
            chunk.setAllStarts(before);
        }
        // a middle chunk not loaded: unknown, and still not loaded
        ChunkPos far = new ChunkPos(DungeonStructureGameTests.far(h, 177, 0));
        check(!level.hasChunk(far.x, far.z), "the far chunk is loaded before the test");
        String away = level.dimension().location() + "|" + structureId("1s") + "|" + far.getMiddleBlockX() + ",70," + far.getMiddleBlockZ() + "|1f";
        check(Integer.valueOf(DungeonStructure.TURN_UNKNOWN).equals(DungeonStructure.turnOf(level, away)) && !level.hasChunk(far.x, far.z), "a copy in a chunk not loaded reads a turn, or its chunk was loaded");
        for (String bad : new String[]{null, "", "a|b|c", "minecraft:overworld|" + structureId("1s") + "|1,2|ff", "minecraft:overworld|" + structureId("1s") + "|1,2,3|zz"}) {
            check(DungeonStructure.turnOf(level, bad) == null, "the key " + bad + " names a turn");
        }
        CopyIndex index = CopyIndex.get(level);
        BlockPos at = h.absolutePos(new BlockPos(1, 1, 1));
        DungeonCopy keyless = index.register(new BoundingBox(at).inflatedBy(1), false, List.of());
        try {
            check(DevCommands.turn(level, index, keyless).isEmpty(), "a copy with no key names a turn: " + DevCommands.turn(level, index, keyless));
        } finally {
            index.remove(keyless.id());
        }
        h.succeed();
    }

    // ---- whole copies placed in far land, each turn but none (D506) ---------------------------------------------------

    /**
     * A placed turned copy against its page (D372): every cell the page draws holds, in the world, the page's block with its
     * plain properties, at the place the game turns its place to; and every facing part (its facing, a double chest's other
     * half, an axis, a rail's ends and slope, a wire's, wall's, fence's, bar's or tripwire's sides) points where the page's
     * points, turned, and at the same block the page's points at. The puzzle's spots too (DBL-4b2, D511), but for what its
     * rule sets: a tile's or lever's light, a lever's notch, a stone's turn, lift and socket, a switch's shape, a plinth's step and light.
     */
    static void againstThePage(CarversDeepCopyGameTests.Placed p, CopyRecord r) {
        ServerLevel level = p.level;
        DungeonFile f = p.file;
        CopyRolls rolls = p.piece.rolls();
        Rotation rot = Rotation.values()[rolls.turn()];
        BlockPos origin = r.origin();
        Map<BlockPos, Integer> pageCells = page(f, p.piece.seed(), rolls);
        Set<BlockPos> spots = new HashSet<>(r.parts().puzzleSpots());
        // the rail yard's switches: their shape is the rule's (each set for the seal's roll), so only their block is the page's
        Set<BlockPos> switches = new HashSet<>();
        DungeonCopy copy = p.registered();
        if (com.mrgregles.bsp_dungeons_bosses_loot.puzzle.RailYard.ID.equals(copy.parts().puzzle())) {
            com.mrgregles.bsp_dungeons_bosses_loot.puzzle.RailYard.Room yard = com.mrgregles.bsp_dungeons_bosses_loot.puzzle.RailYard.Room.read(level, copy);
            check(yard != null, p.form + "'s rail yard does not read");
            switches.addAll(yard.switches());
        }
        Map<BlockPos, BlockPos> world = new HashMap<>();
        for (BlockPos q : pageCells.keySet()) world.put(q, map(f, origin, rot, q));
        Set<BlockPos> copyCells = new HashSet<>(world.values());
        check(p.piece.getBoundingBox().equals(map(f, origin, rot, new BoundingBox(0, 0, 0, f.sizeX - 1, f.sizeY - 1, f.sizeZ - 1))), p.form + "'s box is not its page's turned");
        int cells = 0, pointers = 0, spotCells = 0;
        Map<String, Integer> kinds = new TreeMap<>();
        List<String> wrong = new ArrayList<>();
        for (Map.Entry<BlockPos, Integer> e : pageCells.entrySet()) {
            BlockPos q = e.getKey(), w = world.get(q);
            boolean spot = spots.contains(w);
            BlockState page = f.state(rolls.palette(), e.getValue()), here = level.getBlockState(w);
            cells++;
            if (spot) spotCells++;
            if (!(spot ? samePuzzle(page, here) : samePlain(page, here))) {
                if (wrong.size() < 8) wrong.add(q + " -> " + w + (spot ? " (a puzzle spot)" : "") + ": " + here + ", the page's " + page);
                continue;
            }
            Map<String, List<Direction>> a = pointers(page), b = pointers(here);
            if (spot) {
                // what the rule sets points nowhere the page says
                a.remove("stone turn");
                b.remove("stone turn");
                if (switches.contains(w)) {
                    for (String k : List.of("ends", "up")) {
                        a.remove(k);
                        b.remove(k);
                    }
                }
            }
            check(a.keySet().equals(b.keySet()), p.form + ": the cell at " + w + " points by " + b.keySet() + ", the page's by " + a.keySet());
            for (Map.Entry<String, List<Direction>> k : a.entrySet()) {
                List<String> want = new ArrayList<>(), got = new ArrayList<>(), wantAt = new ArrayList<>(), gotAt = new ArrayList<>();
                for (Direction d : k.getValue()) {
                    BlockPos to = map(f, origin, rot, q.relative(d));
                    Direction turned = Direction.fromDelta(to.getX() - w.getX(), to.getY() - w.getY(), to.getZ() - w.getZ());
                    want.add(String.valueOf(turned));
                    Integer n = pageCells.get(q.relative(d));
                    wantAt.add(n == null ? "land" : spots.contains(to) ? "spot" : BuiltInRegistries.BLOCK.getKey(f.state(rolls.palette(), n).getBlock()).toString());
                }
                for (Direction d : b.get(k.getKey())) {
                    got.add(String.valueOf(d));
                    BlockPos to = w.relative(d);
                    gotAt.add(!copyCells.contains(to) ? "land" : spots.contains(to) ? "spot" : BuiltInRegistries.BLOCK.getKey(level.getBlockState(to).getBlock()).toString());
                }
                java.util.Collections.sort(want);
                java.util.Collections.sort(got);
                java.util.Collections.sort(wantAt);
                java.util.Collections.sort(gotAt);
                if (!want.equals(got) || !wantAt.equals(gotAt)) {
                    throw new GameTestAssertException(p.form + " turned " + rolls.turn() + ": " + here + " at " + w + " points " + k.getKey() + " " + got + " at " + gotAt
                            + "; the page's " + page + " at " + q + " points " + want + " at " + wantAt);
                }
                pointers += got.size();
                kinds.merge(BuiltInRegistries.BLOCK.getKey(here.getBlock()).getPath() + "." + k.getKey(), 1, Integer::sum);
            }
        }
        check(wrong.isEmpty(), p.form + " turned " + rolls.turn() + ": cells not the page's turned: " + wrong);
        // a floor, so the check never passes by checking nothing (the Shard Circle's arena form has 33, the fewest)
        check(pointers > 30, p.form + " turned " + rolls.turn() + ": only " + pointers + " facing parts checked");
        check(spotCells == spots.size(), p.form + " turned " + rolls.turn() + ": " + spotCells + " of the puzzle's " + spots.size() + " spots checked against the page");
        BspDungeonsBossesLoot.LOGGER.info("DBL-4b1: {} turned {}: {} cells ({} of them the puzzle's {} spots) and {} facing parts against the page ({})", p.form, rolls.turn(), cells,
                spotCells, copy.parts().puzzle(), pointers, kinds);
    }

    /** The same block, and every property the same but those {@link #pointers} reads (facings, axes, rail shapes, sides). */
    static boolean samePlain(BlockState page, BlockState here) {
        return samePlain(page, here, Set.of());
    }

    /**
     * At a puzzle's spot (D511): as {@link #samePlain}, but for what the puzzle's rule sets: a Marked Tile's light and glyph
     * (the glyph by the First Reliquary's rules, D555 to D565), a Puzzle Lever's light, a lever's notch, a stone's lift and
     * socket (its turn is never compared).
     */
    static boolean samePuzzle(BlockState page, BlockState here) {
        return samePlain(page, here, Set.of(com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock.LIGHT, com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock.GLYPH,
                com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.LIGHT,
                com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.NOTCH, com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlock.LIFTED,
                com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlock.SOCKET,
                // the light of the shard's plinths (D608): a mirror's step is rolled, every plinth's light the rule's; the shard's step turns with the copy
                com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlock.TURN, com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlock.LIGHT));
    }

    private static boolean samePlain(BlockState page, BlockState here, Set<Property<?>> ruled) {
        if (page.getBlock() != here.getBlock()) return false;
        for (Property<?> prop : page.getProperties()) {
            if (ruled.contains(prop)) continue;
            Object v = page.getValue(prop);
            if (v instanceof Direction || v instanceof Direction.Axis || v instanceof RailShape || v instanceof ChestType) continue;
            if (List.of("north", "east", "south", "west").contains(prop.getName())) continue;
            if (prop == com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlock.TURN) continue;
            if (prop == net.minecraft.world.level.block.state.properties.BlockStateProperties.ROTATION_16) continue;
            if (!v.equals(here.getValue(prop))) return false;
        }
        return true;
    }

    /**
     * What a block state points at, by kind: its facing (one direction), a double chest's other half, a horizontal axis (both
     * ways), a rail's two ends and the way it slopes up, each side a wire, wall, fence, bar or tripwire reaches to, by
     * the side's value, a puzzle stone's quarter turns, and a sixteenth turn's quarter.
     */
    static Map<String, List<Direction>> pointers(BlockState s) {
        Map<String, List<Direction>> out = new LinkedHashMap<>();
        for (Property<?> prop : s.getProperties()) {
            String name = prop.getName();
            Object v = s.getValue(prop);
            if (prop instanceof DirectionProperty && v instanceof Direction d) {
                out.put(name, List.of(d));
            } else if (v instanceof Direction.Axis axis && axis.isHorizontal()) {
                Direction pos = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
                out.put(name, List.of(pos, pos.getOpposite()));
            } else if (v instanceof RailShape shape && s.getBlock() instanceof BaseRailBlock) {
                out.put("ends", ends(shape));
                if (shape.isAscending()) out.put("up", List.of(up(shape)));
            } else if (List.of("north", "east", "south", "west").contains(name) && !"false".equals(String.valueOf(v)) && !"none".equals(String.valueOf(v))) {
                out.computeIfAbsent("side " + v, k -> new ArrayList<>()).add(Direction.byName(name));
            }
        }
        // a puzzle stone's quarter turns, read as the way its first side faces (north at none, a quarter clockwise each)
        if (s.hasProperty(com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlock.TURN)) {
            Direction d = Direction.NORTH;
            for (int i = 0; i < s.getValue(com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlock.TURN); i++) d = d.getClockWise();
            out.put("stone turn", List.of(d));
        }
        // a sixteenth turn (a skull, a standing banner or sign): its quarter as the way it faces (south at none, a quarter
        // clockwise each four, as the game turns it), the sixteenths past the quarter in its name
        if (s.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.ROTATION_16)) {
            int r = s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.ROTATION_16);
            out.put("rotation " + r % 4, List.of(new Direction[]{Direction.SOUTH, Direction.WEST, Direction.NORTH, Direction.EAST}[r / 4]));
        }
        if (s.getBlock() instanceof ChestBlock && s.hasProperty(ChestBlock.TYPE) && s.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            out.put("other half", List.of(ChestBlock.getConnectedDirection(s)));
        }
        return out;
    }

    static List<Direction> ends(RailShape shape) {
        return switch (shape) {
            case NORTH_SOUTH, ASCENDING_NORTH, ASCENDING_SOUTH -> List.of(Direction.NORTH, Direction.SOUTH);
            case EAST_WEST, ASCENDING_EAST, ASCENDING_WEST -> List.of(Direction.EAST, Direction.WEST);
            case SOUTH_EAST -> List.of(Direction.SOUTH, Direction.EAST);
            case SOUTH_WEST -> List.of(Direction.SOUTH, Direction.WEST);
            case NORTH_WEST -> List.of(Direction.NORTH, Direction.WEST);
            case NORTH_EAST -> List.of(Direction.NORTH, Direction.EAST);
        };
    }

    static Direction up(RailShape shape) {
        return switch (shape) {
            case ASCENDING_NORTH -> Direction.NORTH;
            case ASCENDING_SOUTH -> Direction.SOUTH;
            case ASCENDING_EAST -> Direction.EAST;
            default -> Direction.WEST;
        };
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_open_pit_small_turned_a_quarter_clockwise_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "1s", 150, 1);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_open_pit_small_turned_half_round_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "1s", 151, 2);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_open_pit_small_turned_a_quarter_anticlockwise_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "1s", 152, 3);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_open_pit_middle_turned_a_quarter_clockwise_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "1m", 153, 1);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_open_pit_middle_turned_half_round_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "1m", 154, 2);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_open_pit_middle_turned_a_quarter_anticlockwise_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "1m", 155, 3);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_open_pit_large_turned_a_quarter_clockwise_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "1l", 156, 1);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_open_pit_large_turned_half_round_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "1l", 157, 2);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_open_pit_large_turned_a_quarter_anticlockwise_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "1l", 158, 3);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_slanted_mine_small_turned_a_quarter_clockwise_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "2s", 159, 1);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_slanted_mine_small_turned_half_round_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "2s", 160, 2);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_slanted_mine_small_turned_a_quarter_anticlockwise_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "2s", 161, 3);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_slanted_mine_middle_turned_a_quarter_clockwise_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "2m", 162, 1);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_slanted_mine_middle_turned_half_round_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "2m", 163, 2);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_slanted_mine_middle_turned_a_quarter_anticlockwise_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "2m", 164, 3);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_slanted_mine_large_turned_a_quarter_clockwise_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "2l", 165, 1);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_slanted_mine_large_turned_half_round_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "2l", 166, 2);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_slanted_mine_large_turned_a_quarter_anticlockwise_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "2l", 167, 3);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_workshop_terraces_small_turned_a_quarter_clockwise_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "3s", 168, 1);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_workshop_terraces_small_turned_half_round_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "3s", 169, 2);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_workshop_terraces_small_turned_a_quarter_anticlockwise_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "3s", 170, 3);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_workshop_terraces_middle_turned_a_quarter_clockwise_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "3m", 171, 1);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_workshop_terraces_middle_turned_half_round_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "3m", 172, 2);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_workshop_terraces_middle_turned_a_quarter_anticlockwise_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "3m", 173, 3);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_workshop_terraces_large_turned_a_quarter_clockwise_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "3l", 174, 1);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_workshop_terraces_large_turned_half_round_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "3l", 175, 2);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_workshop_terraces_large_turned_a_quarter_anticlockwise_placed_whole_registers_once_with_every_part_as_recorded_and_as_its_page_draws(GameTestHelper h) {
        CarversDeepCopyGameTests.whole(h, "3l", 176, 3);
    }
}
