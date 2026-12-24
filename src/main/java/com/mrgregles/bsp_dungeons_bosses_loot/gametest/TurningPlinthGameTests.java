package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mojang.authlib.GameProfile;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.DungeonBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlock.Light;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlock.Top;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.compat.Create;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyParts;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.LightOfTheShard;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleAct;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapNearby;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.living.LivingDestroyBlockEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * The Turning Plinth and the light of the shard (DBL-2d7a; D268, D272 to D274, D282 to D286): a hand turns a plinth by
 * the rule's amount once per turn (a hand while it turns does nothing); the shard's plinth is fixed; the light is traced
 * plinth to plinth, stopped by solid blocks and turning mirrors, at most 24 blocks and 8 mirrors, and solves the puzzle
 * only when it reaches the lens; the shard's plinth looks again every half second while a player is near; the return
 * turns the mirrors to a start that does not already reach the lens, only where loaded, and a plinth loaded later
 * catches up; arena plinths stand still; it drops nothing, no survival player, blast, creature, piston, contraption or
 * drill breaks or moves it, only a creative player sets one down, and it has no recipe.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class TurningPlinthGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    /** A copy over a box with plinths and tiles at its puzzle spots, the test's floor of stone at y 1. */
    static final class Room {
        final GameTestHelper h;
        final ServerLevel level;
        final CopyIndex index;
        final AABB box;
        final DungeonCopy copy;
        final String puzzle;
        final List<Player> players = new ArrayList<>();
        final long started;
        boolean watched;

        /** spots: relative to the test; absolute: puzzle spots given whole (far land). */
        Room(GameTestHelper h, String puzzle, boolean arena, BoundingBox copyBox, List<BlockPos> spots, BlockPos... absolute) {
            this.h = h;
            this.level = h.getLevel();
            this.index = CopyIndex.get(level);
            this.box = CrumblingTilesGameTests.box(h);
            this.puzzle = puzzle;
            this.started = level.getGameTime();
            clearLeftovers();
            for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            List<BlockPos> abs = new ArrayList<>();
            for (BlockPos p : spots) abs.add(h.absolutePos(p));
            abs.addAll(List.of(absolute));
            this.copy = index.register(copyBox, arena, List.of(), null, List.of(), new CopyParts(List.of(), null, null, List.of(), puzzle, abs));
        }

        Room(GameTestHelper h, String puzzle, boolean arena, BlockPos... spots) {
            this(h, puzzle, arena, CopySealGameTests.wholeBox(h), List.of(spots));
        }

        BlockPos abs(BlockPos rel) {
            return h.absolutePos(rel);
        }

        long seed() {
            return index.seal(copy.id()).seed();
        }

        /** Sets a temple-stone plinth (no event, as a structure would) with its top at {@code turn}. */
        void plinth(BlockPos rel, Top top, int turn) {
            plinth(rel, DungeonBlocks.TURNING_PLINTH.get(), top, turn);
        }

        void plinth(BlockPos rel, TurningPlinthBlock block, Top top, int turn) {
            h.setBlock(rel, block.defaultBlockState().setValue(TurningPlinthBlock.TOP, top).setValue(TurningPlinthBlock.TURN, turn));
        }

        /** A wall Marked Tile whose glyph faces {@code facing}. */
        void tile(BlockPos rel, Direction facing) {
            h.setBlock(rel, DungeonBlocks.MARKED_TILE.get().defaultBlockState().setValue(MarkedTileBlock.FACING, facing));
        }

        /** Marks the plinths at {@code rels} as set for the seal's present roll, where they stand (so no catch-up turns them). */
        void settle(BlockPos... rels) {
            for (BlockPos r : rels) check(TurningPlinthBlock.turnTo(level, abs(r), turn(r), seed()), "the plinth at " + r + " could not be settled");
        }

        int turn(BlockPos rel) {
            return h.getBlockState(rel).getValue(TurningPlinthBlock.TURN);
        }

        Light light(BlockPos rel) {
            return h.getBlockState(rel).getValue(TurningPlinthBlock.LIGHT);
        }

        TurningPlinthBlockEntity be(BlockPos rel) {
            return (TurningPlinthBlockEntity) level.getBlockEntity(abs(rel));
        }

        int[] beam(BlockPos rel) {
            return be(rel).beam();
        }

        /** A hand on the block at {@code rel} from {@code p}, on its top, as the game calls the block's use. */
        InteractionResult hand(Player p, BlockPos rel) {
            BlockPos a = abs(rel);
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(a).add(0, 0.5, 0), Direction.UP, a, false);
            return level.getBlockState(a).use(level, p, InteractionHand.MAIN_HAND, hit);
        }

        void watch() {
            TrapNearby.watchForTests(box);
            watched = true;
        }

        /** Removes every creature, cart and item in the test's box (the test world keeps its entities between runs). */
        void clearLeftovers() {
            for (Entity e : level.getEntitiesOfClass(Entity.class, box, e -> !(e instanceof Player))) e.discard();
        }

        /** Items in the test's box that fell since the test began (older ones are the test world's leftovers). */
        List<ItemEntity> newItems() {
            long age = level.getGameTime() - started + 1;
            return level.getEntitiesOfClass(ItemEntity.class, box, e -> e.getAge() <= age);
        }

        void finish() {
            clearLeftovers();
            if (watched) TrapNearby.unwatchForTests(box);
            for (Player p : players) TrapNearby.removePlayerForTests(p);
            index.remove(copy.id());
        }
    }

    private static String key(BossAltarGameTests.Listening p) {
        return p.lastKey();
    }

    // ---- the light of the shard ------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_hand_turns_a_mirror_a_quarter_once_per_turn_and_the_light_solves_only_at_the_lens(GameTestHelper h) {
        // the shard faces east (step 6) at x 2; a mirror at x 6 sends it north out of the room at step 3, south at 5; a
        // second mirror 6 blocks south sends it west at 3, east at 5, onto the lens (a wall tile facing west) at x 12
        BlockPos shard = new BlockPos(2, 2, 4), m1 = new BlockPos(6, 2, 4), m2 = new BlockPos(6, 2, 10), lens = new BlockPos(12, 2, 10);
        Room r = new Room(h, LightOfTheShard.ID, false, shard, m1, m2, lens);
        r.plinth(shard, Top.SHARD, 6);
        r.plinth(m1, Top.MIRROR, 3);
        r.plinth(m2, Top.MIRROR, 3);
        r.tile(lens, Direction.WEST);
        r.settle(shard, m1, m2);
        check(TurningPlinthBlock.TURN_TICKS == 10 && LightOfTheShard.QUARTER == 2 && TurningPlinthBlock.STEPS == 8,
                "a turn takes " + TurningPlinthBlock.TURN_TICKS + " ticks, a hand " + LightOfTheShard.QUARTER + " of " + TurningPlinthBlock.STEPS + " steps (D272, D282: 0.5 s, a quarter of 8)");
        BossAltarGameTests.Listening player = new BossAltarGameTests.Listening(h, GameType.SURVIVAL);
        BossAltarGameTests.Listening adventurer = new BossAltarGameTests.Listening(h, GameType.ADVENTURE);
        ServerPlayer creative = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        FakePlayer fake = FakePlayerFactory.get(r.level, new GameProfile(UUID.randomUUID(), "dbl_test_plinth_hand"));
        fake.setGameMode(GameType.SURVIVAL);

        PuzzleRules.look(r.level, r.abs(shard));
        check(Arrays.equals(r.beam(shard), new int[]{0, 0, 8, 0, 8, -8}), "the light at the start runs " + Arrays.toString(r.beam(shard)));
        check(r.light(m1) == Light.LIT && r.light(shard) == Light.LIT, "the working plinths are not lit");
        check(r.index.isSealed(r.copy.id()), "the copy is not sealed at the start");
        // the shard's plinth is fixed
        r.hand(player, shard);
        check(key(player).equals("message.bsp_dungeons_bosses_loot.plinth.fixed") && r.turn(shard) == 6 && !r.be(shard).turning(r.level.getGameTime()),
                "a hand on the shard's plinth was not refused: " + key(player) + ", turn " + r.turn(shard));
        // not counted: a creative player builds against it, a block placer's fake player is passed by
        check(r.hand(creative, m1) == InteractionResult.PASS && r.hand(fake, m1) == InteractionResult.PASS && r.turn(m1) == 3,
                "a creative or fake player's hand was taken: turn " + r.turn(m1));
        // a hand turns the mirror a quarter; a second hand while it turns does nothing; the turning mirror stops the light
        check(r.hand(player, m1).consumesAction(), "a hand on a mirror was passed by");
        check(r.turn(m1) == 5 && r.be(m1).turning(r.level.getGameTime()), "a hand turned the mirror to " + r.turn(m1));
        r.hand(player, m1);
        check(r.turn(m1) == 5, "a second hand while the mirror turns turned it to " + r.turn(m1));
        check(Arrays.equals(r.beam(shard), new int[]{0, 0, 8, 0}), "the light passed a turning mirror: " + Arrays.toString(r.beam(shard)));
        h.startSequence()
                .thenExecuteAfter(TurningPlinthBlock.TURN_TICKS - 2, () -> {
                    r.hand(adventurer, m1);
                    check(r.turn(m1) == 5, "a hand just before the turn ended turned the mirror to " + r.turn(m1));
                })
                .thenExecuteAfter(4, () -> {
                    // the turn has ended: the light runs south to the second mirror, which sends it west out of the room
                    check(!r.be(m1).turning(r.level.getGameTime()), "the turn has not ended after half a second");
                    check(Arrays.equals(r.beam(shard), new int[]{0, 0, 8, 0, 8, 12, -4, 12}), "the light after the first turn runs " + Arrays.toString(r.beam(shard)));
                    check(r.index.isSealed(r.copy.id()), "the puzzle was solved with the light lost");
                    check(r.hand(adventurer, m2).consumesAction() && r.turn(m2) == 5, "an adventure player's hand did not turn the second mirror");
                })
                .thenExecuteAfter(TurningPlinthBlock.TURN_TICKS + 2, () -> {
                    // the light reaches the lens: solved, the lens and the plinths gold
                    check(Arrays.equals(r.beam(shard), new int[]{0, 0, 8, 0, 8, 12, 19, 12}), "the light after the second turn runs " + Arrays.toString(r.beam(shard)));
                    CopySeal seal = r.index.seal(r.copy.id());
                    check(seal.puzzleSolved() && seal.bossAlive() && !r.index.isSealed(r.copy.id()), "the light at the lens did not solve the puzzle: " + seal);
                    check(h.getBlockState(lens).getValue(MarkedTileBlock.LIGHT) == MarkedTileBlock.Light.SOLVED, "the lens is not gold");
                    for (BlockPos p : List.of(shard, m1, m2)) check(r.light(p) == Light.SOLVED, "the plinth at " + p + " is not gold");
                    // solved: every hand hears that the lens holds the light, and nothing turns
                    r.hand(player, m1);
                    check(key(player).equals("message.bsp_dungeons_bosses_loot.plinth.held") && r.turn(m1) == 5, "a hand after the solve was " + key(player) + ", turn " + r.turn(m1));
                })
                .thenExecuteAfter(1, () -> {
                    r.hand(player, shard);
                    check(key(player).equals("message.bsp_dungeons_bosses_loot.plinth.held"), "a hand on the shard after the solve heard " + key(player));
                    r.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void the_rule_says_how_far_a_hand_turns_and_a_plinth_no_puzzle_registered_does_nothing(GameTestHelper h) {
        String id = "dbl_test_plinth_" + UUID.randomUUID();
        List<PuzzleAct> heard = new ArrayList<>();
        PuzzleRules.register(id, act -> {
            heard.add(act);
            TurningPlinthBlock.turn(act.level(), act.spot(), 3); // this test's rule turns three eighths
        });
        BlockPos registered = new BlockPos(4, 2, 4), loose = new BlockPos(8, 2, 4), outside = new BlockPos(20, 2, 4);
        Room r = new Room(h, id, false, TrapBaseGameTests.absoluteBox(h, BlockPos.ZERO, new BlockPos(15, 9, 23)), List.of(registered));
        r.plinth(registered, DungeonBlocks.BASALT_TURNING_PLINTH.get(), Top.STATUE, 0);
        r.plinth(loose, Top.MIRROR, 0);
        r.plinth(outside, Top.MIRROR, 0);
        r.settle(registered);
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL), spectator = MockPlayers.serverPlayer(h, GameType.SPECTATOR);
        check(r.hand(player, registered).consumesAction() && heard.size() == 1 && heard.get(0).player() == player, "the hand was heard as " + heard);
        check(r.turn(registered) == 3, "the rule's three eighths turned the plinth to " + r.turn(registered));
        r.hand(player, registered);
        check(heard.size() == 1 && r.turn(registered) == 3, "a hand while it turned reached the rule");
        check(r.hand(spectator, registered) == InteractionResult.PASS && heard.size() == 1, "a spectator's hand was taken");
        // decoration: a plinth the copy did not register and one outside every copy take the click and do nothing
        check(r.hand(player, loose).consumesAction() && r.hand(player, outside).consumesAction(), "a hand on a loose plinth was passed by");
        check(r.turn(loose) == 0 && r.turn(outside) == 0 && heard.size() == 1, "a loose plinth turned or was heard");
        check(r.index.copiesAt(r.abs(outside)).isEmpty(), "the plinth outside lies in a copy");
        h.startSequence()
                .thenExecuteAfter(TurningPlinthBlock.TURN_TICKS + 1, () -> {
                    check(r.hand(player, registered).consumesAction() && heard.size() == 2 && r.turn(registered) == 6, "the next turn reached " + r.turn(registered));
                    // the setters: nothing for what is no plinth or a block not loaded, which is never loaded for this
                    BlockPos stone = r.abs(new BlockPos(2, 1, 2));
                    check(!TurningPlinthBlock.turn(r.level, stone, 2) && !TurningPlinthBlock.setLight(r.level, stone, Light.LIT)
                            && !TurningPlinthBlock.setBeam(r.level, stone, new int[]{0, 0, 2, 0}), "a stone took a plinth's turn, light or beam");
                    BlockPos far = r.abs(registered).offset(-200_000, 0, 0);
                    check(!r.level.hasChunk(far.getX() >> 4, far.getZ() >> 4), "the far chunk is loaded before the test");
                    check(!TurningPlinthBlock.turn(r.level, far, 2) && !TurningPlinthBlock.turnTo(r.level, far, 3, 1L) && !TurningPlinthBlock.setLight(r.level, far, Light.LIT)
                            && !TurningPlinthBlock.setBeam(r.level, far, new int[0]) && !TurningPlinthBlock.isTurning(r.level, far), "an unloaded plinth was set");
                    check(!r.level.hasChunk(far.getX() >> 4, far.getZ() >> 4), "setting an unloaded plinth loaded its chunk");
                    PuzzleRules.unregister(id);
                    r.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public void the_light_passes_glass_creatures_and_low_blocks_stops_at_solid_blocks_and_turning_mirrors_and_goes_24_blocks_and_8_mirrors(GameTestHelper h) {
        BlockPos s7 = new BlockPos(1, 2, 4);
        BlockPos s1 = new BlockPos(1, 2, 2), s2 = new BlockPos(1, 2, 6), s3 = new BlockPos(1, 2, 12), s4 = new BlockPos(1, 2, 18), s5 = new BlockPos(1, 2, 20), s6 = new BlockPos(1, 2, 22);
        BlockPos corner = new BlockPos(21, 2, 6);
        BlockPos[] stair = {new BlockPos(3, 2, 12), new BlockPos(3, 2, 13), new BlockPos(4, 2, 13), new BlockPos(4, 2, 14), new BlockPos(5, 2, 14),
                new BlockPos(5, 2, 15), new BlockPos(6, 2, 15), new BlockPos(6, 2, 16), new BlockPos(7, 2, 16)};
        BlockPos lens = new BlockPos(6, 2, 18), sideways = new BlockPos(6, 2, 20), unregistered = new BlockPos(6, 2, 22);
        List<BlockPos> spots = new ArrayList<>(List.of(s1, s2, s3, s4, s5, s6, s7, corner, lens, sideways));
        spots.addAll(List.of(stair));
        Room r = new Room(h, LightOfTheShard.ID, false, CopySealGameTests.wholeBox(h), spots);
        for (BlockPos s : List.of(s1, s2, s3, s4, s5, s6, s7)) r.plinth(s, Top.SHARD, 6);
        r.plinth(corner, Top.MIRROR, 1);
        for (BlockPos m : stair) r.plinth(m, Top.MIRROR, 1);
        r.settle(s1, s2, s3, s4, s5, s6, s7, corner);
        r.settle(stair);
        r.tile(lens, Direction.WEST);
        r.tile(sideways, Direction.NORTH);
        r.tile(unregistered, Direction.WEST);
        // row 1: glass, a pig, a carpet, a player and a bottom slab (all under or through the light), then stone
        h.setBlock(new BlockPos(3, 2, 2), Blocks.GLASS);
        h.setBlock(new BlockPos(5, 2, 2), Blocks.WHITE_CARPET);
        h.setBlock(new BlockPos(7, 2, 2), Blocks.STONE_SLAB);
        h.setBlock(new BlockPos(8, 2, 2), Blocks.STONE);
        // row 7: a top slab reaches the light's height
        h.setBlock(new BlockPos(4, 2, 4), Blocks.STONE_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.SlabBlock.TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP));
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(4.5, 2, 2.5));
        ServerPlayer standing = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        standing.moveTo(r.abs(new BlockPos(6, 2, 2)).getX() + 0.5, r.abs(BlockPos.ZERO).getY() + 2, r.abs(new BlockPos(6, 2, 2)).getZ() + 0.5);
        check(LightOfTheShard.MAX_BLOCKS == 24 && LightOfTheShard.MAX_MIRRORS == 8, "the beam goes " + LightOfTheShard.MAX_BLOCKS + " blocks and "
                + LightOfTheShard.MAX_MIRRORS + " mirrors (D282: 24 and 8)");
        check(Arrays.equals(TurningPlinthBlock.front(0), new int[]{0, 1}) && Arrays.equals(TurningPlinthBlock.front(2), new int[]{-1, 0})
                && Arrays.equals(TurningPlinthBlock.front(4), new int[]{0, -1}) && Arrays.equals(TurningPlinthBlock.front(6), new int[]{1, 0}),
                "a top's front is not south at 0, then clockwise");
        try {
            LightOfTheShard.Trace t = trace(r, s1);
            check(Arrays.equals(t.path(), new int[]{0, 0, 13, 0}) && !t.hit() && t.blocks() == 7, "row 1's light: " + Arrays.toString(t.path()) + " after " + t.blocks());
            t = trace(r, s7);
            check(Arrays.equals(t.path(), new int[]{0, 0, 5, 0}), "a top slab did not stop the light: " + Arrays.toString(t.path()));
            // row 2: 20 blocks east to the mirror, south, and out of light after 24 blocks
            t = trace(r, s2);
            check(Arrays.equals(t.path(), new int[]{0, 0, 40, 0, 40, 8}) && t.blocks() == 24 && t.mirrors() == 1, "row 2's light: " + Arrays.toString(t.path()) + " after " + t.blocks());
            // the stair of nine mirrors: the light stops at the ninth
            t = trace(r, s3);
            check(t.mirrors() == 8 && Arrays.equals(t.path(), new int[]{0, 0, 4, 0, 4, 2, 6, 2, 6, 4, 8, 4, 8, 6, 10, 6, 10, 8, 12, 8}), "the stair's light: "
                    + Arrays.toString(t.path()) + " after " + t.mirrors() + " mirrors");
            // a registered tile facing the light is the lens; one facing elsewhere, or no puzzle's spot, stops it
            t = trace(r, s4);
            check(t.hit() && r.abs(lens).equals(t.lens()) && Arrays.equals(t.path(), new int[]{0, 0, 9, 0}), "the lens was not reached: " + Arrays.toString(t.path()));
            t = trace(r, s5);
            check(!t.hit() && Arrays.equals(t.path(), new int[]{0, 0, 9, 0}), "a tile facing north was a lens or no wall: " + Arrays.toString(t.path()));
            t = trace(r, s6);
            check(!t.hit() && Arrays.equals(t.path(), new int[]{0, 0, 9, 0}), "an unregistered tile was a lens or no wall: " + Arrays.toString(t.path()));
            // a turning mirror stops the light at its middle
            check(TurningPlinthBlock.turn(r.level, r.abs(corner), 2), "the corner mirror would not turn");
            t = trace(r, s2);
            check(Arrays.equals(t.path(), new int[]{0, 0, 40, 0}) && t.mirrors() == 0, "the light passed a turning mirror: " + Arrays.toString(t.path()));
        } finally {
            pig.discard();
            r.finish();
        }
        h.succeed();
    }

    private static LightOfTheShard.Trace trace(Room r, BlockPos source) {
        return LightOfTheShard.trace(r.level, r.copy, r.abs(source), p -> r.level.isLoaded(p) ? r.level.getBlockState(p) : null,
                p -> TurningPlinthBlock.isTurning(r.level, p));
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void the_shards_plinth_looks_again_every_half_second_only_with_a_player_near(GameTestHelper h) {
        BlockPos shard = new BlockPos(2, 2, 4), wall = new BlockPos(5, 2, 4);
        Room r = new Room(h, LightOfTheShard.ID, false, shard);
        r.plinth(shard, Top.SHARD, 6);
        r.settle(shard);
        h.setBlock(wall, Blocks.STONE);
        check(TurningPlinthBlockEntity.LOOK_TICKS == 10 && TurningPlinthBlockEntity.NEAR == 32, "the shard looks every " + TurningPlinthBlockEntity.LOOK_TICKS
                + " ticks within " + TurningPlinthBlockEntity.NEAR + " blocks (0.5 s, 32)");
        h.startSequence()
                .thenExecuteAfter(TurningPlinthBlockEntity.LOOK_TICKS + 2, () -> {
                    check(r.beam(shard).length == 0, "the shard looked with no player near: " + Arrays.toString(r.beam(shard)));
                    r.watch();
                })
                .thenExecuteAfter(TurningPlinthBlockEntity.LOOK_TICKS + 1, () -> {
                    check(Arrays.equals(r.beam(shard), new int[]{0, 0, 5, 0}), "the light does not stop at the stone: " + Arrays.toString(r.beam(shard)));
                    h.setBlock(wall, Blocks.AIR);
                })
                .thenExecuteAfter(TurningPlinthBlockEntity.LOOK_TICKS + 1, () -> {
                    // nothing in the way: east to the copy's edge, 21 blocks
                    check(Arrays.equals(r.beam(shard), new int[]{0, 0, 42, 0}), "the light did not run on once the stone went: " + Arrays.toString(r.beam(shard)));
                    check(r.index.isSealed(r.copy.id()), "a lost light solved the puzzle");
                    r.finish();
                })
                .thenSucceed();
    }

    // ---- the return --------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 300, batch = "dbl_plinth_far")
    public void the_return_turns_the_mirrors_to_a_start_short_of_the_lens_only_where_loaded_and_a_plinth_loaded_later_catches_up(GameTestHelper h) {
        // the shard faces east onto a mirror that sends the light south onto the lens at steps 1 and 5, north at 3 and 7
        BlockPos shard = new BlockPos(2, 2, 4), mirror = new BlockPos(6, 2, 4), lens = new BlockPos(6, 2, 9);
        // a mirror's spot far to the west, or else far to the north, in land that is not loaded (its own batch: nothing runs
        // beside it). Which way is free depends on where the test server lays this test out: the spawn's chunks and other
        // tests' far land stay loaded, and every test added moves the layout (DBL-3b2's four moved this one onto loaded land).
        BlockPos near = h.absolutePos(new BlockPos(5, 2, 5));
        BlockPos far = near.offset(-470, 0, 0);
        if (h.getLevel().hasChunk(far.getX() >> 4, far.getZ() >> 4)) far = near.offset(0, 0, -470);
        int fx = far.getX() >> 4, fz = far.getZ() >> 4;
        check(!h.getLevel().hasChunk(fx, fz), "the far chunk was already loaded; the test proves nothing");
        BlockPos lo = h.absolutePos(BlockPos.ZERO), hi = h.absolutePos(new BlockPos(23, 9, 23));
        BoundingBox wide = new BoundingBox(Math.min(far.getX() - 1, lo.getX()), lo.getY(), Math.min(far.getZ() - 1, lo.getZ()), hi.getX(), hi.getY(), hi.getZ());
        Room r = new Room(h, LightOfTheShard.ID, false, wide, List.of(shard, mirror, lens), far);
        r.plinth(shard, Top.SHARD, 6);
        r.plinth(mirror, Top.MIRROR, 5);
        r.tile(lens, Direction.NORTH);
        r.settle(shard, mirror);
        // a start whose light already reaches the lens (one never checked) is no solve: the mirror turns to the next try
        PuzzleRules.look(r.level, r.abs(shard));
        check(r.index.isSealed(r.copy.id()), "light reaching the lens before any hand solved the puzzle");
        check((r.turn(mirror) == 3 || r.turn(mirror) == 7) && r.be(mirror).turning(r.level.getGameTime()), "the start reaching the lens was not turned away: " + r.turn(mirror));
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        int[] expected = new int[1];
        h.startSequence()
                .thenExecuteAfter(TurningPlinthBlock.TURN_TICKS + 2, () -> {
                    check(r.index.isSealed(r.copy.id()), "the next try's start solved the puzzle");
                    check(r.hand(player, mirror).consumesAction() && (r.turn(mirror) == 5 || r.turn(mirror) == 1), "a hand did not turn the mirror onto the lens");
                })
                .thenExecuteAfter(TurningPlinthBlock.TURN_TICKS + 2, () -> {
                    check(r.index.seal(r.copy.id()).puzzleSolved(), "the light on the lens after a hand did not solve the puzzle");
                    expected[0] = returns(h, r, shard, mirror, lens, fx, fz);
                })
                .thenExecuteAfter(TurningPlinthBlock.TURN_TICKS + 2, () -> {
                    check(r.index.isSealed(r.copy.id()), "the start reached the lens");
                    // a mirror loaded after the return (a fresh block entity: never set for this roll) catches up on its first tick
                    h.setBlock(mirror, Blocks.AIR);
                    r.plinth(mirror, Top.MIRROR, 0);
                    check(r.be(mirror).roll() == 0, "a fresh plinth knows a roll");
                })
                .thenExecuteAfter(2, () -> {
                    check(r.turn(mirror) == expected[0], "the mirror loaded later stands at " + r.turn(mirror) + ", not the start " + expected[0]);
                    check(r.be(mirror).roll() == TurningPlinthBlockEntity.rollOf(r.seed()), "the mirror loaded later does not know its roll");
                })
                .thenExecuteAfter(TurningPlinthBlock.TURN_TICKS + 1, () -> {
                    check(r.index.isSealed(r.copy.id()), "the caught-up start reached the lens");
                    check(!r.level.hasChunk(fx, fz), "the far chunk was loaded");
                    r.finish();
                })
                .thenSucceed();
    }

    /** Twelve returns: each turns the mirror to the first start short of the lens, the lens dark, the plinths teal. Returns the last start. */
    private static int returns(GameTestHelper h, Room r, BlockPos shard, BlockPos mirror, BlockPos lens, int fx, int fz) {
        int last = -1;
        for (int k = 0; k < 12; k++) {
            CopySeals.bossReturned(r.level, r.copy.id());
            long seed = r.seed();
            int want = -1;
            for (int t = 0; t < LightOfTheShard.TRIES && want < 0; t++) {
                int s = LightOfTheShard.startStep(seed, t, r.abs(mirror));
                if (s == 3 || s == 7) want = s;
            }
            check(r.turn(mirror) == want, "after return " + k + " the mirror stands at " + r.turn(mirror) + ", not the first start short of the lens, " + want);
            if (k == 0) check(r.be(mirror).turning(r.level.getGameTime()), "the mirror did not turn from the solved step to its start");
            check(r.be(mirror).roll() == TurningPlinthBlockEntity.rollOf(seed), "the mirror does not know it was set for this roll");
            check(!r.index.seal(r.copy.id()).puzzleSolved() && r.index.isSealed(r.copy.id()), "the return left the puzzle solved");
            check(r.light(mirror) == Light.LIT && r.light(shard) == Light.LIT, "the plinths are not lit teal after the return");
            check(h.getBlockState(lens).getValue(MarkedTileBlock.LIGHT) == MarkedTileBlock.Light.DIM, "the lens is still lit after the return");
            last = want;
        }
        check(!r.level.hasChunk(fx, fz), "the return loaded the far chunk");
        return last;
    }

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public void an_arena_copys_plinths_stand_still_and_dim(GameTestHelper h) {
        BlockPos shard = new BlockPos(2, 2, 4), mirror = new BlockPos(6, 2, 4), lens = new BlockPos(6, 2, 9);
        Room r = new Room(h, LightOfTheShard.ID, true, shard, mirror, lens);
        h.setBlock(shard, DungeonBlocks.END_STONE_TURNING_PLINTH.get().defaultBlockState().setValue(TurningPlinthBlock.TOP, Top.SHARD)
                .setValue(TurningPlinthBlock.TURN, 6).setValue(TurningPlinthBlock.LIGHT, Light.LIT));
        h.setBlock(mirror, DungeonBlocks.END_STONE_TURNING_PLINTH.get().defaultBlockState().setValue(TurningPlinthBlock.TURN, 3).setValue(TurningPlinthBlock.LIGHT, Light.LIT));
        r.tile(lens, Direction.NORTH);
        r.watch();
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        h.startSequence()
                .thenExecuteAfter(TurningPlinthBlockEntity.LOOK_TICKS + 2, () -> {
                    check(r.light(shard) == Light.DIM && r.light(mirror) == Light.DIM, "an arena plinth stays lit");
                    check(r.beam(shard).length == 0, "an arena shard shines: " + Arrays.toString(r.beam(shard)));
                    check(r.hand(player, mirror).consumesAction() && r.turn(mirror) == 3 && !r.be(mirror).turning(r.level.getGameTime()), "a hand turned an arena mirror");
                    CopySeals.bossReturned(r.level, r.copy.id());
                    check(r.turn(mirror) == 3 && !r.be(mirror).turning(r.level.getGameTime()) && r.light(mirror) == Light.DIM, "the return moved an arena mirror");
                    check(r.be(mirror).roll() == 0, "an arena mirror took a roll");
                    r.finish();
                })
                .thenSucceed();
    }

    // ---- never an item, never broken or moved -------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_plinth_drops_nothing_and_no_survival_player_blast_creature_piston_or_create_breaks_or_moves_it(GameTestHelper h) throws ReflectiveOperationException {
        BlockPos registered = new BlockPos(6, 2, 6), loose = new BlockPos(16, 2, 16), broken = new BlockPos(12, 2, 2);
        Room r = new Room(h, LightOfTheShard.ID, false, registered);
        r.plinth(registered, Top.MIRROR, 0);
        r.settle(registered);
        r.plinth(loose, DungeonBlocks.BLACKSTONE_TURNING_PLINTH.get(), Top.STATUE, 0);
        r.plinth(broken, DungeonBlocks.BASALT_TURNING_PLINTH.get(), Top.SOCKET, 0);
        ServerLevel level = r.level;
        BlockPos origin = r.abs(BlockPos.ZERO);
        ItemStack[] tools = {ItemStack.EMPTY, new ItemStack(Items.NETHERITE_PICKAXE), TrapBaseGameTests.tool(Items.NETHERITE_PICKAXE, Enchantments.SILK_TOUCH, 1),
                TrapBaseGameTests.tool(Items.DIAMOND_PICKAXE, Enchantments.BLOCK_FORTUNE, 3), TrapBaseGameTests.tool(Items.NETHERITE_AXE, Enchantments.SILK_TOUCH, 1)};
        Method breakable = Class.forName("com.simibubi.create.content.kinetics.base.BlockBreakingKineticBlockEntity").getMethod("isBreakable", BlockState.class, float.class);
        check(DungeonBlocks.turningPlinths().size() == 4 && DungeonBlocks.turningPlinths().stream().map(TurningPlinthBlock::stone).distinct().count() == 4, "not four plinths in four stones");
        int[] lights = {0, 4, 7};
        for (TurningPlinthBlock block : DungeonBlocks.turningPlinths()) {
            check(block.getExplosionResistance() >= 3600000.0F, block + " resists blasts as " + block.getExplosionResistance());
            check(!(Boolean) breakable.invoke(null, block.defaultBlockState(), 1.5F), "Create's drills may break " + block);
            List<BlockState> states = block.getStateDefinition().getPossibleStates();
            check(states.size() == 4 * 8 * 3, block + " has " + states.size() + " states");
            for (BlockState s : states) {
                check(s.getDestroySpeed(level, origin) == -1.0F, s + " has hardness " + s.getDestroySpeed(level, origin));
                check(s.getPistonPushReaction() == PushReaction.BLOCK, s + " does not block pistons");
                check(s.is(TrapBlocks.CREATE_NON_MOVABLE) && s.is(DungeonBlocks.CREATE_NON_BREAKABLE), s + " is not in Create's two tags");
                check(!s.is(BlockTags.MINEABLE_WITH_PICKAXE) && !s.is(BlockTags.MINEABLE_WITH_AXE) && !s.is(BlockTags.MINEABLE_WITH_SHOVEL) && !s.is(BlockTags.MINEABLE_WITH_HOE)
                        && !s.is(TrapBlocks.TAG), s + " is in a mineable tag or the trap tag");
                int light = s.getLightEmission(level, origin);
                int want = s.getValue(TurningPlinthBlock.TOP) == Top.SHARD ? 7 : lights[s.getValue(TurningPlinthBlock.LIGHT).ordinal()];
                check(light == want, s + " gives light " + light + ", not " + want);
                for (ItemStack tool : tools) {
                    LootParams.Builder params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(origin)).withParameter(LootContextParams.TOOL, tool);
                    check(s.getDrops(params).isEmpty(), s + " drops something to " + tool);
                }
                LootParams.Builder blast = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(origin))
                        .withParameter(LootContextParams.TOOL, ItemStack.EMPTY).withParameter(LootContextParams.EXPLOSION_RADIUS, 4.0F);
                check(s.getDrops(blast).isEmpty(), s + " drops something to a blast");
            }
            ItemStack picked = block.getCloneItemStack(level, origin, block.defaultBlockState());
            check(picked.is(block.asItem()) && block.asItem() != Items.AIR, block + " picks as " + picked);
        }
        // a survival player's best pickaxe makes no headway; a break asked for straight is refused at the registered spot
        ServerPlayer miner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        miner.setItemInHand(InteractionHand.MAIN_HAND, TrapBaseGameTests.tool(Items.NETHERITE_PICKAXE, Enchantments.BLOCK_EFFICIENCY, 5));
        miner.setOnGround(true);
        miner.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 6000, 1));
        for (BlockPos p : List.of(registered, loose)) {
            float progress = h.getBlockState(p).getDestroyProgress(miner, level, r.abs(p));
            check(progress == 0.0F, "a survival player's pickaxe makes progress " + progress + " on " + p);
        }
        miner.gameMode.destroyBlock(r.abs(registered));
        h.assertBlockPresent(DungeonBlocks.TURNING_PLINTH.get(), registered);
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(10.5, 2, 10.5));
        check(!h.getBlockState(loose).canEntityDestroy(level, r.abs(loose), pig), "a creature may destroy a plinth");
        check(MinecraftForge.EVENT_BUS.post(new LivingDestroyBlockEvent(pig, r.abs(registered), h.getBlockState(registered))), "a creature's break of the registered plinth was not cancelled");
        pig.discard();
        // a blast on each: both stand, a stone as near goes
        BlockPos stone = new BlockPos(4, 2, 18);
        h.setBlock(stone, Blocks.STONE);
        for (BlockPos p : List.of(registered, loose, stone)) {
            BlockPos at = r.abs(p.above());
            level.explode(null, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 2.0F, Level.ExplosionInteraction.TNT);
        }
        h.assertBlockPresent(DungeonBlocks.TURNING_PLINTH.get(), registered);
        h.assertBlockPresent(DungeonBlocks.BLACKSTONE_TURNING_PLINTH.get(), loose);
        h.assertBlockNotPresent(Blocks.STONE, stone);
        // a piston against the loose plinth does not move it; a control piston pushes stone
        BlockState piston = Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.WEST);
        BlockPos pushes = new BlockPos(17, 2, 16), control = new BlockPos(21, 2, 20);
        h.setBlock(pushes, piston);
        h.setBlock(control, piston);
        h.setBlock(control.west(), Blocks.STONE);
        h.setBlock(pushes.above(), Blocks.REDSTONE_BLOCK);
        h.setBlock(control.above(), Blocks.REDSTONE_BLOCK);
        BlockPos createStone = new BlockPos(2, 2, 20);
        h.setBlock(createStone, Blocks.STONE);
        check(!Create.createSaysMovementAllowed(level, r.abs(loose)), "Create may move a plinth");
        check(Create.createSaysMovementAllowed(level, r.abs(createStone)), "the control: Create may not move stone");
        // a creative player breaks a loose plinth: it goes, and nothing drops
        ServerPlayer staff = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        check(staff.gameMode.destroyBlock(r.abs(broken)), "a creative player could not break a plinth");
        h.assertBlockNotPresent(DungeonBlocks.BASALT_TURNING_PLINTH.get(), broken);
        h.succeedWhen(() -> {
            h.assertBlockPresent(Blocks.STONE, control.west(2));
            h.assertBlockPresent(DungeonBlocks.BLACKSTONE_TURNING_PLINTH.get(), loose);
            check(!h.getBlockState(pushes).getValue(PistonBaseBlock.EXTENDED), "the piston against the plinth extended");
            for (TurningPlinthBlock block : DungeonBlocks.turningPlinths()) {
                Item item = block.asItem();
                check(r.newItems().stream().noneMatch(e -> e.getItem().is(item)), "a plinth's item lies in the test box");
            }
            r.finish();
        });
    }

    @GameTest(template = EMPTY)
    public void only_a_creative_player_sets_a_plinth_down_its_front_toward_them_and_it_has_no_recipe(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        BlockPos floor = new BlockPos(6, 1, 6);
        ServerPlayer survivor = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        ItemStack plinths = new ItemStack(DungeonBlocks.TURNING_PLINTH_ITEM.get(), 2);
        place(h, survivor, plinths, floor, 0);
        check(plinths.getCount() == 2 && h.getBlockState(floor.above()).isAir(), "a survival player set a plinth down");
        FakePlayer fake = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "dbl_test_plinth_setter"));
        fake.setGameMode(GameType.SURVIVAL);
        place(h, fake, plinths, floor, 0);
        check(plinths.getCount() == 2 && h.getBlockState(floor.above()).isAir(), "a fake player set a plinth down");
        // a creative player: the front toward them, to the nearest eighth (yaw 0 looks south, 90 west)
        ServerPlayer staff = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        float[] yaws = {0, 90, 180, 270, 45, -45};
        int[] fronts = {4, 6, 0, 2, 5, 3};
        for (int i = 0; i < yaws.length; i++) {
            BlockPos at = new BlockPos(2 + 3 * i, 1, 12);
            place(h, staff, new ItemStack(DungeonBlocks.END_STONE_TURNING_PLINTH_ITEM.get()), at, yaws[i]);
            BlockState s = h.getBlockState(at.above());
            check(s.is(DungeonBlocks.END_STONE_TURNING_PLINTH.get()) && s.getValue(TurningPlinthBlock.TURN) == fronts[i] && s.getValue(TurningPlinthBlock.TOP) == Top.MIRROR
                    && s.getValue(TurningPlinthBlock.LIGHT) == Light.DIM, "a plinth set by a player looking along " + yaws[i] + " is " + s);
            check(level.getBlockEntity(h.absolutePos(at.above())) instanceof TurningPlinthBlockEntity, "the set plinth has no block entity");
        }
        // a structure turned or mirrored turns the top with it
        BlockState two = DungeonBlocks.TURNING_PLINTH.get().defaultBlockState().setValue(TurningPlinthBlock.TURN, 2);
        check(two.rotate(Rotation.CLOCKWISE_90).getValue(TurningPlinthBlock.TURN) == 4 && two.rotate(Rotation.COUNTERCLOCKWISE_90).getValue(TurningPlinthBlock.TURN) == 0
                && two.mirror(Mirror.LEFT_RIGHT).getValue(TurningPlinthBlock.TURN) == 2 && two.mirror(Mirror.FRONT_BACK).getValue(TurningPlinthBlock.TURN) == 6,
                "a turned or mirrored plinth faces the wrong way");
        int checked = 0;
        for (Recipe<?> recipe : level.getRecipeManager().getRecipes()) {
            checked++;
            ItemStack out = recipe.getResultItem(level.registryAccess());
            for (TurningPlinthBlock b : DungeonBlocks.turningPlinths()) check(!out.is(b.asItem()), recipe.getId() + " makes " + out);
        }
        check(checked > 100, "only " + checked + " recipes were found: the recipe list was not read");
        h.succeed();
    }

    /** {@code player}, looking along {@code yaw}, uses {@code stack} on the top of the block at {@code rel}. */
    private static InteractionResult place(GameTestHelper h, ServerPlayer player, ItemStack stack, BlockPos rel, float yaw) {
        BlockPos abs = h.absolutePos(rel);
        player.moveTo(abs.getX() + 0.5, abs.getY() + 1, abs.getZ() + 0.5, yaw, 0);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        Vec3 hit = Vec3.atCenterOf(abs).add(0, 0.5, 0);
        return player.gameMode.useItemOn(player, h.getLevel(), stack, InteractionHand.MAIN_HAND, new BlockHitResult(hit, Direction.UP, abs, false));
    }
}
