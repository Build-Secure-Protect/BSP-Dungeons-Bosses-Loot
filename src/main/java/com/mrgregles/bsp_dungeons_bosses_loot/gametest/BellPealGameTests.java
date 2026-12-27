package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.DungeonBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock.Light;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyParts;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.BellPeal;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.TileCatchUp;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.TileProgress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * DBL-2f2: the bell peal (relPD, D561 to D565). Every roll over 2,000 seeds is checked as the page rolls it. The puzzle is
 * driven in its {@code /dbl_dev puzzle} room by a survival player's hand on the bells, as the game calls a bell's use: the
 * board and the bells' tiles, a ring that swings the bell, the half second a bell ignores rings (on the game's clock), a
 * wrong bell, the hymn solving once, a solved room that stays solved, and the return rolling anew. Rings that are not a
 * hand (redstone, an arrow, a trident, a direct call) are silenced at a puzzle bell, and a creative player's ring counts
 * nothing; tiles away at the return are set when their chunk loads (D560); an arena copy's bells are vanilla's and its
 * tiles stand still (D286), as in a room laid otherwise; a removed copy is forgotten.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class BellPealGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final int SEEDS = 2000;

    // ---- the roll --------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public void every_bell_peal_roll_gives_each_bell_a_note_and_a_hymn_of_three_notes_or_more_never_one_twice_in_a_row(GameTestHelper h) {
        Set<String> hymns = new HashSet<>();
        Set<Integer> glyphs = new HashSet<>();
        int[] distinctCounts = new int[6];
        for (long seed = 0; seed < SEEDS; seed++) {
            long s = seed * 0x9E3779B97F4A7C15L + 11;
            BellPeal.Roll r = BellPeal.roll(s);
            int[] sorted = r.bells().clone();
            Arrays.sort(sorted);
            check(Arrays.equals(sorted, new int[]{0, 1, 2, 3, 4}), "seed " + seed + ": the bells' notes are " + Arrays.toString(r.bells()));
            check(r.hymn().length == 5, "seed " + seed + ": the hymn has " + r.hymn().length + " notes");
            Set<Integer> distinct = new HashSet<>();
            for (int i = 0; i < 5; i++) {
                check(r.hymn()[i] >= 0 && r.hymn()[i] < 5, "seed " + seed + ": note " + r.hymn()[i]);
                check(i == 0 || r.hymn()[i] != r.hymn()[i - 1], "seed " + seed + ": the hymn " + Arrays.toString(r.hymn()) + " has a note twice in a row");
                distinct.add(r.hymn()[i]);
            }
            check(distinct.size() >= 3, "seed " + seed + ": the hymn " + Arrays.toString(r.hymn()) + " has " + distinct.size() + " notes");
            distinctCounts[distinct.size()]++;
            Set<Integer> g = new HashSet<>();
            for (int x : r.glyphs()) {
                check(x >= 0 && x < MarkedTileBlock.GLYPHS, "seed " + seed + ": glyph " + x);
                g.add(x);
            }
            check(g.size() == 5, "seed " + seed + ": the notes' glyphs repeat: " + Arrays.toString(r.glyphs()));
            glyphs.addAll(g);
            BellPeal.Roll again = BellPeal.roll(s);
            check(Arrays.equals(again.bells(), r.bells()) && Arrays.equals(again.hymn(), r.hymn()) && Arrays.equals(again.glyphs(), r.glyphs()), "seed " + seed + ": the roll is not the same twice");
            hymns.add(Arrays.toString(r.hymn()) + Arrays.toString(r.bells()));
        }
        check(glyphs.size() == MarkedTileBlock.GLYPHS, "only " + glyphs.size() + " glyphs ever came");
        check(hymns.size() > SEEDS * 9 / 10, "only " + hymns.size() + " hymns and bells in " + SEEDS + " seeds");
        for (int k = 3; k <= 5; k++) check(distinctCounts[k] > SEEDS / 20, k + " notes came " + distinctCounts[k] + " times");
        // the highest note first, each lower than the one before
        for (int n = 1; n < 5; n++) check(BellPeal.pitch(n) < BellPeal.pitch(n - 1), "note " + n + " is not lower than note " + (n - 1));
        h.succeed();
    }

    // ---- the room, driven ------------------------------------------------------------------------------------------

    private static BlockState at(ServerLevel level, BlockPos p) {
        return level.getBlockState(p);
    }

    private static Light light(ServerLevel level, BlockPos p) {
        return at(level, p).getValue(MarkedTileBlock.LIGHT);
    }

    private static int glyph(ServerLevel level, BlockPos p) {
        return at(level, p).getValue(MarkedTileBlock.GLYPH);
    }

    /** The board and the bells' tiles show roll {@code r} with {@code rung} notes rung; gold once solved; the bells' tiles {@code bells} when not solved. */
    private static void shows(ServerLevel level, List<BlockPos> s, BellPeal.Roll r, int rung, boolean solved, Light bells, String when) {
        for (int row = 0; row < 5; row++) {
            for (int col = 0; col < 5; col++) {
                BlockPos t = s.get(row * 5 + col);
                check(glyph(level, t) == r.glyphs()[row], when + ": the board's row " + row + " shows glyph " + glyph(level, t) + ", not " + r.glyphs()[row]);
                Light want = r.hymn()[col] != row ? Light.DIM : solved ? Light.SOLVED : col < rung ? Light.LIT : Light.HALF;
                check(light(level, t) == want, when + ": the board's tile at row " + row + ", column " + col + " is " + light(level, t) + ", not " + want);
            }
        }
        for (int i = 0; i < 5; i++) {
            BlockPos t = s.get(BellPeal.BELL_TILES_AT + i);
            check(glyph(level, t) == r.glyphs()[r.bells()[i]], when + ": bell " + i + "'s tile shows " + glyph(level, t) + ", not its note's glyph");
            Light want = solved ? Light.SOLVED : bells;
            check(light(level, t) == want, when + ": bell " + i + "'s tile is " + light(level, t) + ", not " + want);
        }
    }

    private static BellBlockEntity bell(ServerLevel level, BlockPos p) {
        check(level.getBlockEntity(p) instanceof BellBlockEntity, "no bell at " + p);
        return (BellBlockEntity) level.getBlockEntity(p);
    }

    /** The bell that sounds note {@code note} in roll {@code r}. */
    private static int bellOf(BellPeal.Roll r, int note) {
        for (int i = 0; i < 5; i++) if (r.bells()[i] == note) return i;
        throw new IllegalStateException("no bell sounds note " + note);
    }

    /** A hand on bell {@code i}, as the game calls the bell's use, on the side that rings it; the bell must swing or not. */
    private static void ring(PuzzleTestRoomGameTests.Built b, ServerPlayer p, int i, boolean swings) {
        ring(b, p, i, swings, true);
    }

    /** As above; {@code quietFirst} forgets the bell's last ring first, else the half second (D565) applies on the game's clock. */
    private static void ring(PuzzleTestRoomGameTests.Built b, ServerPlayer p, int i, boolean swings, boolean quietFirst) {
        BlockPos pos = b.spots().get(BellPeal.BELLS_AT + i);
        if (quietFirst) BellPeal.quiet(b.level, pos);
        BellBlockEntity be = bell(b.level, pos);
        be.shaking = false;
        Direction side = at(b.level, pos).getValue(BellBlock.FACING);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).relative(side, 0.5), side, pos, false);
        InteractionResult res = at(b.level, pos).use(b.level, p, InteractionHand.MAIN_HAND, hit);
        check(res.consumesAction(), "the hand on bell " + i + " was not taken: " + res);
        check(be.shaking == swings, "bell " + i + (swings ? " did not swing" : " swung") + " at the hand");
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void the_bell_peal_room_rings_its_hymn_a_wrong_bell_starts_again_and_the_hymn_solves_once(GameTestHelper h) {
        PuzzleTestRoomGameTests.Built b = new PuzzleTestRoomGameTests.Built(h, new BlockPos(12, 2, 1), Direction.SOUTH, "dbl_dev puzzle bell_peal");
        try {
            b.registered(BellPeal.ID, BellPeal.SPOTS);
            List<BlockPos> s = b.spots();
            for (int i = 0; i < 25; i++) check(at(b.level, s.get(i)).getValue(MarkedTileBlock.FACING) == Direction.NORTH, "spot " + i + " is no board tile facing the caller");
            for (int i = 0; i < 5; i++) {
                check(at(b.level, s.get(BellPeal.BELLS_AT + i)).getBlock() instanceof BellBlock, "spot " + (BellPeal.BELLS_AT + i) + " is no bell");
                check(MarkedTileBlock.isFloor(at(b.level, s.get(BellPeal.BELL_TILES_AT + i))), "bell " + i + "'s tile is no floor tile");
            }
            // the board's top row is the highest: row 0 lies over row 4
            check(s.get(0).getY() > s.get(20).getY(), "the board's first row is not its top row");
            long seed = b.seal().seed();
            BellPeal.Roll r = BellPeal.roll(seed);
            shows(b.level, s, r, 0, false, Light.DIM, "the first roll");
            ServerPlayer p = b.playerBy(b.ahead(3));
            // the first note: its bell swings and the note goes teal
            int first = bellOf(r, r.hymn()[0]);
            ring(b, p, first, true);
            check(BellPeal.notesRung(b.level, b.copy.id(), seed) == 1, "the first note was not rung");
            shows(b.level, s, r, 1, false, Light.DIM, "after the first note");
            // the same bell at once: ignored (D565), so the peal goes on; it does not swing again
            ring(b, p, first, false, false);
            check(BellPeal.notesRung(b.level, b.copy.id(), seed) == 1, "a second ring at once counted (the hymn never repeats a note, so it was wrong)");
            // a hand on a tile of the board answers nothing
            check(PuzzleRules.report(b.level, p, s.get(0)) == PuzzleRules.Heard.HEARD, "the hand on the board was not heard");
            shows(b.level, s, r, 1, false, Light.DIM, "after a hand on the board");
            h.runAfterDelay(BellPeal.QUIET_TICKS + 1, () -> {
                try {
                    // past the half second the same bell rings again: now wrong (D564), and never the first note again
                    ring(b, p, first, true, false);
                    check(BellPeal.notesRung(b.level, b.copy.id(), seed) == 0, "the wrong bell kept the peal going (or counted as the first note)");
                    shows(b.level, s, r, 0, false, Light.WRONG, "after the wrong bell");
                    check(!b.index.seal(b.copy.id()).puzzleSolved(), "the wrong bell solved the puzzle");
                    h.runAfterDelay(MarkedTileBlock.WRONG_TICKS + 5, () -> {
                        try {
                            shows(b.level, s, r, 0, false, Light.DIM, "a second after the wrong bell");
                            // the whole hymn: the fifth note solves
                            for (int n = 0; n < 5; n++) {
                                check(!b.index.seal(b.copy.id()).puzzleSolved(), "solved after only " + n + " notes");
                                ring(b, p, bellOf(r, r.hymn()[n]), true);
                                if (n < 4) shows(b.level, s, r, n + 1, false, Light.DIM, "after note " + (n + 1));
                            }
                            check(b.index.seal(b.copy.id()).puzzleSolved(), "the hymn did not solve the puzzle");
                            shows(b.level, s, r, 5, true, Light.DIM, "solved");
                            // a solved room stays solved: every bell rings and changes nothing
                            for (int i = 0; i < 5; i++) {
                                ring(b, p, i, true);
                            }
                            shows(b.level, s, r, 5, true, Light.DIM, "bells after the solve");
                            // the return rolls anew: unsolved, no notes
                            CopySeals.bossReturned(b.level, b.copy.id());
                            long seed2 = b.seal().seed();
                            check(seed2 != seed && !b.index.seal(b.copy.id()).puzzleSolved(), "the return kept the roll or the solve");
                            shows(b.level, s, BellPeal.roll(seed2), 0, false, Light.DIM, "after the return");
                            check(BellPeal.notesRung(b.level, b.copy.id(), seed2) == 0, "the return kept the notes");
                            // a removed copy is forgotten
                            check(BellPeal.RULE.keeps(b.level, b.copy.id()), "the rule keeps nothing for the room's copy");
                            PuzzleRules.forget(b.level, b.copy.id());
                            check(!BellPeal.RULE.keeps(b.level, b.copy.id()), "the rule still keeps the removed copy");
                            b.finish();
                            h.succeed();
                        } catch (RuntimeException e) {
                            b.finish();
                            throw e;
                        }
                    });
                } catch (RuntimeException e) {
                    b.finish();
                    throw e;
                }
            });
        } catch (RuntimeException e) {
            b.finish();
            throw e;
        }
    }

    @GameTest(template = EMPTY, timeoutTicks = 120)
    public void at_a_puzzle_bell_redstone_arrows_tridents_and_creative_hands_count_nothing_and_only_a_hand_rings(GameTestHelper h) {
        PuzzleTestRoomGameTests.Built b = new PuzzleTestRoomGameTests.Built(h, new BlockPos(1, 2, 12), Direction.EAST, "dbl_dev puzzle bell_peal");
        try {
            b.registered(BellPeal.ID, BellPeal.SPOTS);
            long seed = b.seal().seed();
            BellPeal.Roll r = BellPeal.roll(seed);
            ServerPlayer p = b.playerBy(b.ahead(3));
            int first = bellOf(r, r.hymn()[0]);
            BlockPos pos = b.spots().get(BellPeal.BELLS_AT + first);
            BellBlock block = (BellBlock) at(b.level, pos).getBlock();
            BellBlockEntity be = bell(b.level, pos);
            Direction side = at(b.level, pos).getValue(BellBlock.FACING);
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).relative(side, 0.5), side, pos, false);
            // a direct call: refused, no swing
            be.shaking = false;
            check(!block.attemptToRing(b.level, pos, side) && !block.attemptToRing(p, b.level, pos, side), "a direct ring of the puzzle bell rang");
            check(!be.shaking, "a direct ring swung the puzzle bell");
            // an arrow and a trident, each the player's: silenced
            Arrow arrow = new Arrow(b.level, p);
            ThrownTrident trident = new ThrownTrident(EntityType.TRIDENT, b.level);
            trident.setOwner(p);
            block.onProjectileHit(b.level, at(b.level, pos), hit, arrow);
            block.onProjectileHit(b.level, at(b.level, pos), hit, trident);
            check(!be.shaking, "an arrow or a trident swung the puzzle bell");
            // redstone: a block of redstone set beside the bell
            BlockPos beside = pos.relative(side.getClockWise());
            b.level.setBlock(beside, Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            check(!be.shaking, "redstone swung the puzzle bell");
            b.level.setBlock(beside, Blocks.AIR.defaultBlockState(), 3);
            check(BellPeal.notesRung(b.level, b.copy.id(), seed) == 0, "a ring that was no hand counted");
            // a creative player's hand: it swings, and counts nothing (D218)
            ServerPlayer creative = MockPlayers.serverPlayer(h, GameType.CREATIVE);
            b.spawned.add(creative);
            InteractionResult res = at(b.level, pos).use(b.level, creative, InteractionHand.MAIN_HAND, hit);
            check(res.consumesAction() && be.shaking, "the creative hand did not ring the bell");
            check(BellPeal.notesRung(b.level, b.copy.id(), seed) == 0, "the creative hand counted");
            // a hand on a side that does not ring a floor bell rings nothing
            BellPeal.quiet(b.level, pos);
            be.shaking = false;
            Direction wrongSide = side.getClockWise();
            InteractionResult off = at(b.level, pos).use(b.level, p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos).relative(wrongSide, 0.5), wrongSide, pos, false));
            check(!off.consumesAction() && !be.shaking && BellPeal.notesRung(b.level, b.copy.id(), seed) == 0, "a hand on the bell's side rang it");
            // a survival hand counts
            ring(b, p, first, true);
            check(BellPeal.notesRung(b.level, b.copy.id(), seed) == 1, "the survival hand did not count");
            // a bell outside every copy is vanilla's: redstone rings it
            BlockPos free = h.absolutePos(new BlockPos(20, 2, 20));
            b.level.setBlock(free, Blocks.BELL.defaultBlockState().setValue(BellBlock.ATTACHMENT, BellAttachType.FLOOR), 3);
            BellBlockEntity freeBe = bell(b.level, free);
            freeBe.shaking = false;
            b.level.setBlock(free.east(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            check(freeBe.shaking, "redstone did not ring a bell outside every copy");
            b.level.setBlock(free.east(), Blocks.AIR.defaultBlockState(), 3);
            b.level.setBlock(free, Blocks.AIR.defaultBlockState(), 3);
            b.finish();
            h.succeed();
        } catch (RuntimeException e) {
            b.finish();
            throw e;
        }
    }

    /** Sets every tile of the room to glyph 0 and dim, as tiles away at the return would stand. */
    private static void stale(ServerLevel level, List<BlockPos> spots) {
        for (BlockPos p : spots) {
            BlockState s = at(level, p);
            if (s.getBlock() instanceof MarkedTileBlock) level.setBlock(p, s.setValue(MarkedTileBlock.GLYPH, 0).setValue(MarkedTileBlock.LIGHT, Light.DIM), 2);
        }
    }

    @GameTest(template = EMPTY, timeoutTicks = 120)
    public void bell_peal_tiles_away_at_the_return_are_shown_when_their_chunk_loads_with_the_notes_kept(GameTestHelper h) {
        PuzzleTestRoomGameTests.Built b = new PuzzleTestRoomGameTests.Built(h, new BlockPos(12, 2, 1), Direction.SOUTH, "dbl_dev puzzle bell_peal");
        try {
            b.registered(BellPeal.ID, BellPeal.SPOTS);
            long seed = b.seal().seed();
            BellPeal.Roll r = BellPeal.roll(seed);
            ServerPlayer p = b.playerBy(b.ahead(3));
            ring(b, p, bellOf(r, r.hymn()[0]), true);
            ring(b, p, bellOf(r, r.hymn()[1]), true);
            stale(b.level, b.spots());
            TileProgress data = TileProgress.get(b.level, BellPeal.DATA);
            TileProgress read = TileProgress.load(data.save(new CompoundTag()));
            check(read.of(b.copy.id(), seed) == 2 && data.of(b.copy.id(), seed) == 2, "the notes did not survive a save");
            Set<Long> done = new HashSet<>();
            for (BlockPos q : b.spots()) {
                ChunkPos c = new ChunkPos(q);
                if (done.add(c.toLong())) MinecraftForge.EVENT_BUS.post(new ChunkEvent.Load(b.level.getChunk(c.x, c.z), false));
            }
            h.runAfterDelay(2, () -> {
                try {
                    shows(b.level, b.spots(), r, 2, false, Light.DIM, "after the chunks loaded");
                    ring(b, p, bellOf(r, r.hymn()[2]), true);
                    check(BellPeal.notesRung(b.level, b.copy.id(), seed) == 3, "the peal did not go on after the catch-up");
                    b.finish();
                    h.succeed();
                } catch (RuntimeException e) {
                    b.finish();
                    throw e;
                }
            });
        } catch (RuntimeException e) {
            b.finish();
            throw e;
        }
    }

    @GameTest(template = EMPTY, timeoutTicks = 60)
    public void in_an_arena_copy_or_a_room_laid_otherwise_the_bells_are_vanilla_and_the_tiles_stand_still(GameTestHelper h) {
        // the board on a wall, the five bells on the floor, their tiles in front
        List<BlockPos> rel = new ArrayList<>();
        for (int i = 0; i < 25; i++) rel.add(new BlockPos(1 + i % 5, 6 - i / 5, 2));
        for (int i = 0; i < 5; i++) rel.add(new BlockPos(2 + 2 * i, 2, 8));
        for (int i = 0; i < 5; i++) rel.add(new BlockPos(2 + 2 * i, 1, 7));
        for (String c : List.of("arena", "short")) {
            boolean arena = c.equals("arena");
            List<BlockPos> spots = new ArrayList<>(rel);
            if (!arena) spots.remove(spots.size() - 1);
            TurningPlinthGameTests.Room room = new TurningPlinthGameTests.Room(h, BellPeal.ID, arena, CopySealGameTests.wholeBox(h), List.of());
            ServerLevel level = h.getLevel();
            try {
                room.index.remove(room.copy.id());
                List<BlockPos> abs = new ArrayList<>();
                for (BlockPos q : spots) abs.add(h.absolutePos(q));
                DungeonCopy copy = room.index.register(CopySealGameTests.wholeBox(h), arena, List.of(), null, List.of(),
                        new CopyParts(List.of(), null, null, List.of(), BellPeal.ID, abs));
                for (int i = 0; i < abs.size(); i++) {
                    BlockState st = i < 25 ? DungeonBlocks.MARKED_TILE.get().defaultBlockState().setValue(MarkedTileBlock.FACING, Direction.NORTH)
                            : i < 30 ? Blocks.BELL.defaultBlockState().setValue(BellBlock.ATTACHMENT, BellAttachType.FLOOR).setValue(BellBlock.FACING, Direction.NORTH)
                            : DungeonBlocks.MARKED_TILE.get().defaultBlockState().setValue(MarkedTileBlock.FACING, Direction.UP);
                    level.setBlock(abs.get(i), st, 2);
                }
                long seed = room.index.seal(copy.id()).seed();
                BellPeal.RULE.reset(level, copy, seed);
                ServerPlayer p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
                    for (int i = 0; i < 5; i++) {
                    BlockPos pos = abs.get(25 + i);
                    BellBlockEntity be = bell(level, pos);
                    be.shaking = false;
                    // redstone rings it as vanilla's, and a hand rings it as vanilla's
                    level.setBlock(pos.east(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
                    check(be.shaking, c + ": redstone did not ring bell " + i + " as vanilla's");
                    level.setBlock(pos.east(), Blocks.AIR.defaultBlockState(), 3);
                    PuzzleRules.report(level, p, pos);
                }
                Set<Long> chunks = new HashSet<>();
                for (BlockPos a : abs) chunks.add(new ChunkPos(a).toLong());
                for (long ch : chunks) MinecraftForge.EVENT_BUS.post(new ChunkEvent.Load(level.getChunk(ChunkPos.getX(ch), ChunkPos.getZ(ch)), false));
                TileCatchUp.drain(level.getServer());
                for (int i = 0; i < abs.size(); i++) {
                    if (i >= 25 && i < 30) continue;
                    BlockPos a = abs.get(i);
                    check(glyph(level, a) == 0 && light(level, a) == Light.DIM, c + ": the tile at " + a + " was set: " + at(level, a));
                }
                check(!room.index.seal(copy.id()).puzzleSolved(), c + ": solved");
                for (int i = 25; i < Math.min(30, abs.size()); i++) level.setBlock(abs.get(i), Blocks.AIR.defaultBlockState(), 2);
                room.index.remove(copy.id());
            } finally {
                room.finish();
            }
        }
        h.succeed();
    }
}
