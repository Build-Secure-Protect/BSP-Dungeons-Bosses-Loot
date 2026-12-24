package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.Counterweights;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.FittingStones;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.RailYard;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonFile;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelWriter;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepFormGameTests.structure;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.chunkBox;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.chunksOf;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.far;

/**
 * The puzzles in turned copies (DBL-4b2 and DBL-4b2c; D372, D510 to D513, D515): each small form's three puzzles driven to a solve by a
 * survival player's hands in each turn but none (the unturned ones are {@link CarversDeepCopyGameTests}'s drives), the
 * room each rule reads checked to be the page's in every turn, and a turned copy made, moved and written as BSP-Region
 * Guard makes, moves and writes a structure in an arena.
 *
 * <ul>
 * <li>{@code dbl_carvers_drives_far} (with the unturned drives, D510): each small form's three puzzles in each of the
 * three turns, far slots 178 to 204.</li>
 * <li>{@code dbl_carvers_copies_far} (D512): a small copy of each design in a different turn placed as Region Guard
 * places it, far slots 205 to 207.</li>
 * <li>{@code dbl_carvers_forms} (with the forms' page tests, D515): every form's rail-yard start leads onto the yard one
 * way only, read from the page.</li>
 * </ul>
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class TurnedPuzzleGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    /**
     * D511: each small form's room, as each rule reads it in an unturned copy, taken back to the page's frame about its
     * origin ({@link #pagesRoom}), as a digest: frozen from the unturned drives of 2026-12-23 before any turned one ran.
     * A page that changes a puzzle's room changes its digest here.
     */
    static final Map<String, Long> ROOMS = Map.of(
            "1s counterweights", 0x3dc4e75aecf222adL, "1s rail_yard", 0x5bdef828de93d598L, "1s fitting_stones", 0x0595151c01b7fb3aL,
            "2s counterweights", 0x0608ba04bb8e77bdL, "2s rail_yard", 0x8e7cefe77b29abdeL, "2s fitting_stones", 0x07049c880b6064b3L,
            "3s counterweights", 0xed334ed1ba2ebd3aL, "3s rail_yard", 0xe657b4d96a9dec08L, "3s fitting_stones", 0x295f4e179fc39230L);

    // ---- the room each rule reads, the page's in every turn (D511) ---------------------------------------------------

    /**
     * The room the copy's rule reads, before any hand: each list's places, the socket's wall, the rail yard's switches'
     * ways, its links and its paths, all taken back to the page's frame (about the copy's origin, turned back by the copy's
     * turn), so the same room reads the same in every turn. What a roll sets (stones' shapes and turns, the gate's weight,
     * the switches' shapes) is left out.
     */
    static String pagesRoom(CarversDeepCopyGameTests.Placed p) {
        ServerLevel level = p.level;
        DungeonCopy copy = p.registered();
        int turn = p.piece.rolls().turn();
        Rotation back = Rotation.values()[(4 - turn) & 3];
        BlockPos origin = p.origin();
        StringBuilder b = new StringBuilder(copy.parts().puzzle());
        switch (copy.parts().puzzle()) {
            case Counterweights.ID -> {
                Counterweights.Room room = Counterweights.Room.read(level, copy);
                check(room != null, p.form + ": the counterweights do not read");
                list(b, "spots", room.spots(), origin, back);
                list(b, "stones", room.pieces(), origin, back);
                list(b, "pan", room.pan(), origin, back);
                list(b, "pan tiles", room.panTiles(), origin, back);
                list(b, "gate", room.gate(), origin, back);
                b.append(" weights ").append(java.util.Arrays.toString(room.weights(level)));
            }
            case FittingStones.ID -> {
                FittingStones.Room room = FittingStones.Room.read(level, copy);
                check(room != null, p.form + ": the fitting stones do not read");
                b.append(" valid ").append(room.valid()).append(" wall ").append(back.rotate(room.wall()));
                list(b, "tiles", room.tiles(), origin, back);
                list(b, "fronts", room.fronts(), origin, back);
                list(b, "stones", room.stones(), origin, back);
                list(b, "sill", room.sill(), origin, back);
            }
            case RailYard.ID -> {
                RailYard.Room room = RailYard.Room.read(level, copy);
                check(room != null, p.form + ": the rail yard does not read");
                b.append(" start ").append(at(room.start(), origin, back));
                list(b, "switches", room.switches(), origin, back);
                list(b, "switch tiles", room.switchTiles(), origin, back);
                b.append(" ways");
                for (RailShape[] ways : room.shapes()) for (RailShape s : ways) b.append(' ').append(s == null ? "none" : rail(s, back));
                list(b, "bays", room.bays(), origin, back);
                list(b, "levers", room.levers(), origin, back);
                list(b, "gate", room.gate(), origin, back);
                RailYard.Yard yard = room.yard();
                b.append(" yard ").append(yard.switches()).append(' ').append(yard.bays()).append(' ').append(yard.root());
                for (int[] c : yard.child()) b.append(' ').append(java.util.Arrays.toString(c));
                list(b, "root path", room.rootPath(), origin, back);
                for (List<BlockPos>[] ways : room.paths()) for (List<BlockPos> way : ways) list(b, "path", way, origin, back);
            }
            default -> throw new GameTestAssertException(p.form + " rolled the puzzle '" + copy.parts().puzzle() + "'");
        }
        return b.toString();
    }

    private static void list(StringBuilder b, String name, Collection<BlockPos> places, BlockPos origin, Rotation back) {
        b.append(' ').append(name).append(" [");
        for (BlockPos q : places) b.append(at(q, origin, back)).append(';');
        b.append(']');
    }

    /** A place in the world, taken back to the page's frame: from the origin, turned back. */
    private static String at(BlockPos q, BlockPos origin, Rotation back) {
        BlockPos r = q.subtract(origin).rotate(back);
        return r.getX() + "," + r.getY() + "," + r.getZ();
    }

    /** A rail's shape, turned back as the game turns a rail. */
    private static RailShape rail(RailShape s, Rotation back) {
        return Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, s).rotate(back).getValue(RailBlock.SHAPE);
    }

    /** FNV-1a, 64 bits, over the text's characters. */
    static long digest(String s) {
        long h = 0xcbf29ce484222325L;
        for (int i = 0; i < s.length(); i++) {
            h ^= s.charAt(i);
            h *= 0x100000001b3L;
        }
        return h;
    }

    /** D511: the room the placed copy's rule reads is the page's room, as frozen in {@link #ROOMS}, whatever the turn. */
    static void samePagesRoom(CarversDeepCopyGameTests.Placed p) {
        String room = pagesRoom(p);
        String key = p.form + " " + p.registered().parts().puzzle();
        long d = digest(room);
        Long want = ROOMS.get(key);
        if (want == null || want != d) {
            BspDungeonsBossesLoot.LOGGER.info("DBL-4b2: {} turned {} reads the room {} (digest {})", p.form, p.piece.rolls().turn(), room, String.format("0x%016xL", d));
            throw new GameTestAssertException(key + " turned " + p.piece.rolls().turn() + " reads a room of digest " + String.format("0x%016xL", d) + ", not the page's "
                    + (want == null ? "(none frozen)" : String.format("0x%016xL", want)));
        }
        BspDungeonsBossesLoot.LOGGER.info("DBL-4b2: {} turned {} reads the page's room", key, p.piece.rolls().turn());
    }

    // ---- each small form's three puzzles in each turn (D510) ---------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_open_pit_small_counterweights_are_solved_turned_a_quarter_clockwise_by_a_survival_players_hands(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "1s", 0, 178, 1);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_open_pit_small_counterweights_are_solved_turned_half_round_by_a_survival_players_hands(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "1s", 0, 179, 2);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_open_pit_small_counterweights_are_solved_turned_a_quarter_anticlockwise_by_a_survival_players_hands(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "1s", 0, 180, 3);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_open_pit_small_rail_yard_is_solved_turned_a_quarter_clockwise_by_a_survival_players_hands_with_their_own_minecart_in_the_gates_bay(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "1s", 1, 181, 1);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_open_pit_small_rail_yard_is_solved_turned_half_round_by_a_survival_players_hands_with_their_own_minecart_in_the_gates_bay(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "1s", 1, 182, 2);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_open_pit_small_rail_yard_is_solved_turned_a_quarter_anticlockwise_by_a_survival_players_hands_with_their_own_minecart_in_the_gates_bay(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "1s", 1, 183, 3);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_open_pit_small_fitting_stones_are_solved_turned_a_quarter_clockwise_by_a_survival_players_hands(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "1s", 2, 184, 1);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_open_pit_small_fitting_stones_are_solved_turned_half_round_by_a_survival_players_hands(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "1s", 2, 185, 2);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_open_pit_small_fitting_stones_are_solved_turned_a_quarter_anticlockwise_by_a_survival_players_hands(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "1s", 2, 186, 3);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_slanted_mine_small_counterweights_are_solved_turned_a_quarter_clockwise_by_a_survival_players_hands(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "2s", 0, 187, 1);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_slanted_mine_small_counterweights_are_solved_turned_half_round_by_a_survival_players_hands(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "2s", 0, 188, 2);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_slanted_mine_small_counterweights_are_solved_turned_a_quarter_anticlockwise_by_a_survival_players_hands(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "2s", 0, 189, 3);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_slanted_mine_small_rail_yard_is_solved_turned_a_quarter_clockwise_by_a_survival_players_hands_with_their_own_minecart_in_the_gates_bay(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "2s", 1, 190, 1);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_slanted_mine_small_rail_yard_is_solved_turned_half_round_by_a_survival_players_hands_with_their_own_minecart_in_the_gates_bay(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "2s", 1, 191, 2);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_slanted_mine_small_rail_yard_is_solved_turned_a_quarter_anticlockwise_by_a_survival_players_hands_with_their_own_minecart_in_the_gates_bay(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "2s", 1, 192, 3);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_slanted_mine_small_fitting_stones_are_solved_turned_a_quarter_clockwise_by_a_survival_players_hands(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "2s", 2, 193, 1);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_slanted_mine_small_fitting_stones_are_solved_turned_half_round_by_a_survival_players_hands(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "2s", 2, 194, 2);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_slanted_mine_small_fitting_stones_are_solved_turned_a_quarter_anticlockwise_by_a_survival_players_hands(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "2s", 2, 195, 3);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_workshop_terraces_small_counterweights_are_solved_turned_a_quarter_clockwise_by_a_survival_players_hands(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "3s", 0, 196, 1);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_workshop_terraces_small_counterweights_are_solved_turned_half_round_by_a_survival_players_hands(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "3s", 0, 197, 2);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_workshop_terraces_small_counterweights_are_solved_turned_a_quarter_anticlockwise_by_a_survival_players_hands(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "3s", 0, 198, 3);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_workshop_terraces_small_rail_yard_is_solved_turned_a_quarter_clockwise_by_a_survival_players_hands_with_their_own_minecart_in_the_gates_bay(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "3s", 1, 199, 1);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_workshop_terraces_small_rail_yard_is_solved_turned_half_round_by_a_survival_players_hands_with_their_own_minecart_in_the_gates_bay(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "3s", 1, 200, 2);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_workshop_terraces_small_rail_yard_is_solved_turned_a_quarter_anticlockwise_by_a_survival_players_hands_with_their_own_minecart_in_the_gates_bay(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "3s", 1, 201, 3);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_workshop_terraces_small_fitting_stones_are_solved_turned_a_quarter_clockwise_by_a_survival_players_hands(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "3s", 2, 202, 1);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_workshop_terraces_small_fitting_stones_are_solved_turned_half_round_by_a_survival_players_hands(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "3s", 2, 203, 2);
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_carvers_drives_far")
    public void the_workshop_terraces_small_fitting_stones_are_solved_turned_a_quarter_anticlockwise_by_a_survival_players_hands(GameTestHelper h) {
        CarversDeepCopyGameTests.drive(h, "3s", 2, 204, 3);
    }
    // ---- a turned copy as BSP-Region Guard places it (D512) ----------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_open_pit_small_turned_a_quarter_clockwise_made_moved_and_written_as_region_guard_does_stands_where_it_was_moved_as_its_page_draws(GameTestHelper h) {
        asRegionGuardPlacesIt(h, "1s", 205, 1);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_slanted_mine_small_turned_half_round_made_moved_and_written_as_region_guard_does_stands_where_it_was_moved_as_its_page_draws(GameTestHelper h) {
        asRegionGuardPlacesIt(h, "2s", 206, 2);
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "dbl_carvers_copies_far")
    public void the_workshop_terraces_small_turned_a_quarter_anticlockwise_made_moved_and_written_as_region_guard_does_stands_where_it_was_moved_as_its_page_draws(GameTestHelper h) {
        asRegionGuardPlacesIt(h, "3s", 207, 3);
    }
    /** Region Guard's tries per seed for a turn it asks for (its {@code ArenaStructures.generate}). */
    static final int TRIES = 24;
    /** Region Guard's step between the seeds it tries. */
    static final long STEP = 0x9E3779B97F4A7C15L;
    /** Region Guard's roof over a structure that lies wholly underground. */
    static final int ROOF = 3;

    /**
     * D512: a small copy of the form made, moved and written as BSP-Region Guard's arenas make, move and write a pinned
     * structure turned {@code turn} quarters (its own code read, not called: the mod only reaches Region Guard through
     * its api): the structure generated at the chunk of the place it is pinned to, every biome accepted, from a seed and
     * the next ones a step apart until its first piece answers the turn asked (24 at most; here a few first seeds are
     * tried, as an arena whose first seed found none would try again with its next); every piece moved so the box's middle
     * stands on the place and the generator's surface there on the arena's ground; then written chunk by chunk through a
     * world that refuses every write outside the arena (here exactly the copy's box). Then every check of a whole copy
     * ({@link CarversDeepCopyGameTests#whole}, against its page too), no write refused and every write through that world,
     * and the box's middle on the place.
     */
    static void asRegionGuardPlacesIt(GameTestHelper h, String form, int slot, int turn) {
        int[] writes = new int[2]; // let through, refused
        BlockPos[] pinned = new BlockPos[1];
        CarversDeepCopyGameTests.whole(h, form, () -> {
            ServerLevel level = h.getLevel();
            DungeonStructure structure = structure(level, form);
            BlockPos place = far(h, slot, 0);
            pinned[0] = place;
            ChunkGenerator gen = level.getChunkSource().getGenerator();
            RandomState rs = level.getChunkSource().randomState();
            StructureStart start = null;
            int tried = 0;
            for (long first = 1; first <= 8 && start == null; first++) {
                long seed = first * 0x51ED27L;
                for (int t = 0; t < TRIES; t++) {
                    tried++;
                    StructureStart s = structure.generate(level.registryAccess(), gen, gen.getBiomeSource(), rs, level.getStructureManager(), seed + t * STEP,
                            new ChunkPos(place.getX() >> 4, place.getZ() >> 4), 0, level, b -> true);
                    if (!s.isValid() || s.getPieces().isEmpty()) continue;
                    if (s.getPieces().get(0).getRotation() != Rotation.values()[turn]) continue;
                    start = s;
                    break;
                }
            }
            check(start != null, form + ": no seed in " + tried + " made a start turned " + turn);
            BoundingBox box = boxOf(start);
            int cx = (box.minX() + box.maxX()) / 2, cz = (box.minZ() + box.maxZ()) / 2;
            int genGround = gen.getBaseHeight(cx, cz, Heightmap.Types.WORLD_SURFACE_WG, level, rs);
            int ground = place.getY(); // the arena's ground: one above its surface
            int dy = box.maxY() < genGround - 2 ? ground - ROOF - 1 - box.maxY() : ground - genGround;
            for (StructurePiece p : start.getPieces()) p.move(place.getX() - cx, dy, place.getZ() - cz);
            BspDungeonsBossesLoot.LOGGER.info("DBL-4b2: {} turned {} found in {} tries, moved by {} {} {}", form, turn, tried, place.getX() - cx, dy, place.getZ() - cz);
            return new CarversDeepCopyGameTests.Placed(h, form, start, null, 0, turn);
        }, p -> {
            WorldGenLevel arena = clipped(p.level, p.box, writes);
            RandomSource random = RandomSource.create(p.piece.seed());
            ChunkGenerator gen = p.level.getChunkSource().getGenerator();
            for (ChunkPos c : chunksOf(p.box)) p.start.placeInChunk(arena, p.level.structureManager(), gen, random, chunkBox(p.level, c), c);
        }, p -> {
            check(writes[1] == 0, form + ": " + writes[1] + " writes fell outside the copy's box");
            check(writes[0] > 1000, form + ": only " + writes[0] + " writes went through the arena's world");
            BoundingBox box = p.piece.getBoundingBox();
            check((box.minX() + box.maxX()) / 2 == pinned[0].getX() && (box.minZ() + box.maxZ()) / 2 == pinned[0].getZ(), form + "'s box " + box + " has its middle off " + pinned[0]);
            check(p.piece.getRotation() == Rotation.values()[turn], form + "'s piece answers " + p.piece.getRotation());
            BspDungeonsBossesLoot.LOGGER.info("DBL-4b2: {} turned {} written through the arena's world: {} writes, none refused", form, turn, writes[0]);
        });
    }

    // ---- the rail yard's start leads one way (D515) ------------------------------------------------------------------

    /**
     * D515: in every form, palette and turn, the rail yard's start (its first rail spot, as the rule reads it) has one way
     * only onto the yard's rails, so the rule's fixed order of the four ways never picks which way a turned copy's cart
     * starts. Read from the page with no world, the rails turned as a copy turns them about the page's origin; any yard rail
     * one block that way, level, above or below, counts as a way (looser than the rule, so one way here is one way to it).
     */
    @GameTest(template = EMPTY, batch = "dbl_carvers_forms")
    public void every_forms_rail_yard_start_leads_onto_the_yard_one_way_only_in_every_turn(GameTestHelper h) {
        for (String form : CarversDeepFormGameTests.FORMS) {
            DungeonFile f = CarversDeepFormGameTests.file(form);
            DungeonFile.Puzzle yard = f.puzzles.stream().filter(p -> RailYard.ID.equals(p.rule())).findFirst().orElse(null);
            check(yard != null, form + " has no rail yard");
            Map<Integer, Integer> stateAt = new HashMap<>();
            for (int c = 0; c < yard.cells().pos().length; c++) stateAt.put(yard.cells().pos()[c], yard.cells().state()[c]);
            for (int palette = 0; palette < f.paletteCount(); palette++) {
                for (int turn = 0; turn < 4; turn++) {
                    Rotation rotation = Rotation.values()[turn];
                    Map<BlockPos, RailShape> rails = new LinkedHashMap<>();
                    for (int spot : yard.spots()) {
                        Integer s = stateAt.get(spot);
                        if (s == null) continue;
                        BlockState state = f.state(palette, s, turn);
                        if (!(state.getBlock() instanceof BaseRailBlock rail)) continue;
                        BlockPos at = new BlockPos(DungeonFile.x(spot), DungeonFile.y(spot), DungeonFile.z(spot)).rotate(rotation);
                        rails.putIfAbsent(at, state.getValue(rail.getShapeProperty()));
                    }
                    String where = form + " (palette " + palette + ", turned " + turn + ")";
                    check(rails.size() == 55, where + "'s rail yard reads " + rails.size() + " rails from its spots, not 55");
                    BlockPos start = rails.keySet().iterator().next();
                    List<Direction> ways = new ArrayList<>();
                    for (Direction d : Direction.Plane.HORIZONTAL) {
                        if (!leaves(rails.get(start), d)) continue;
                        BlockPos next = start.relative(d);
                        if (rails.containsKey(next) || rails.containsKey(next.above()) || rails.containsKey(next.below())) ways.add(d);
                    }
                    check(ways.size() == 1, where + "'s yard start at " + start + " (" + rails.get(start) + ") leads onto the yard " + ways.size() + " ways: " + ways);
                }
            }
            BspDungeonsBossesLoot.LOGGER.info("DBL-4b2c: {}'s yard start leads one way in {} palettes and four turns", form, f.paletteCount());
        }
        h.succeed();
    }

    /** Whether a rail of shape {@code s} leaves toward {@code d}. */
    static boolean leaves(RailShape s, Direction d) {
        return switch (s) {
            case NORTH_SOUTH, ASCENDING_NORTH, ASCENDING_SOUTH -> d.getAxis() == Direction.Axis.Z;
            case EAST_WEST, ASCENDING_EAST, ASCENDING_WEST -> d.getAxis() == Direction.Axis.X;
            case SOUTH_EAST -> d == Direction.SOUTH || d == Direction.EAST;
            case SOUTH_WEST -> d == Direction.SOUTH || d == Direction.WEST;
            case NORTH_WEST -> d == Direction.NORTH || d == Direction.WEST;
            case NORTH_EAST -> d == Direction.NORTH || d == Direction.EAST;
        };
    }

    /** The box of a start, from its pieces (as Region Guard reads it: the start's own box is cached, and stale once moved). */
    static BoundingBox boxOf(StructureStart s) {
        BoundingBox out = null;
        for (StructurePiece p : s.getPieces()) {
            BoundingBox b = p.getBoundingBox();
            out = out == null ? new BoundingBox(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ()) : out.encapsulate(b);
        }
        return out;
    }

    /**
     * A stand-in for Region Guard's arena world: the level, but every block write outside {@code arena} refused (counted in
     * {@code writes[1]}; those let through in {@code writes[0]}), and no tick scheduled outside it.
     */
    static WorldGenLevel clipped(ServerLevel level, BoundingBox arena, int[] writes) {
        return (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(), new Class<?>[]{WorldGenLevel.class}, (proxy, method, args) -> {
            Class<?> declared = method.getDeclaringClass();
            if (declared == Object.class) {
                return switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> "an arena's world over " + level;
                };
            }
            if (args != null && args.length > 0 && args[0] instanceof BlockPos at && method.getName().equals("scheduleTick") && !arena.isInside(at)) return null;
            if (args != null && args.length > 0 && args[0] instanceof BlockPos pos && method.getReturnType() == boolean.class
                    && (declared == LevelWriter.class || declared == WorldGenLevel.class)) {
                boolean write = !method.getName().equals("ensureCanWrite");
                if (!arena.isInside(pos)) {
                    if (write) writes[1]++;
                    return false;
                }
                if (write) writes[0]++;
            }
            try {
                return method.invoke(level, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        });
    }
}
