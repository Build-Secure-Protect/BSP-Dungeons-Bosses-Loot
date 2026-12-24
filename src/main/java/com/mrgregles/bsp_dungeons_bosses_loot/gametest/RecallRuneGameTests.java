package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.compat.BspCore;
import com.mrgregles.bsp_dungeons_bosses_loot.compat.BspInventorySync;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.MemoryMark;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.TrapSpot;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.MemoryStoneBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.MemoryStoneBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.RecallRuneBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.RecallRuneBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapNearby;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The Recall Rune and the Memory Stone (DBL-2e5): the send to the newest mark or the entrance, every movement rule, the
 * rest, who it answers to, and the stones' marks (D126, forgetting). Tests that set a compat adapter's shared test hook,
 * or that reach far outside their own box, have a batch of their own; every other test keeps to its own box.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class RecallRuneGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    /** The rune is set in the floor (y 1); a player on it stands at y 2. */
    private static final BlockPos RUNE = new BlockPos(4, 1, 4);
    private static final BlockPos ENTRANCE = new BlockPos(18, 2, 18);
    private static final BlockPos STONE_A = new BlockPos(12, 2, 6);
    private static final BlockPos STONE_B = new BlockPos(16, 2, 12);
    private static final int AFTER_CHARGE = RecallRuneBlock.CHARGE_TICKS + 2;
    private static final String BLOCKED = "message.bsp_dungeons_bosses_loot.recall_rune.blocked";
    private static final String UNLOADED = "message.bsp_dungeons_bosses_loot.recall_rune.unloaded";
    private static final String NO_WAY_BACK = "message.bsp_dungeons_bosses_loot.recall_rune.no_way_back";
    private static final String WARD_UNKNOWN = "message.bsp_dungeons_bosses_loot.trap.ward_unknown";

    static BlockState rune(boolean armed) {
        return TrapBlocks.RECALL_RUNE.get().defaultBlockState().setValue(TrapBlock.ARMED, armed);
    }

    static BlockState stone(Direction facing, boolean armed) {
        return TrapBlocks.MEMORY_STONE.get().defaultBlockState().setValue(MemoryStoneBlock.FACING, facing).setValue(TrapBlock.ARMED, armed);
    }

    private static void floor(GameTestHelper h) {
        for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
    }

    private static String key(@Nullable Component c) {
        return c != null && c.getContents() instanceof TranslatableContents t ? t.getKey() : String.valueOf(c);
    }

    /** Where a player sent to the block {@code rel} (template coordinates) stands. */
    private static Vec3 standingIn(GameTestHelper h, BlockPos rel) {
        return Vec3.atBottomCenterOf(h.absolutePos(rel));
    }

    private static void expectAt(Entity e, Vec3 where, String what) {
        if (e.position().distanceTo(where) > 1.0E-6) throw new GameTestAssertException(what + " is at " + e.position() + ", not " + where);
    }

    /**
     * One test's dungeon copy over its whole box (or the part given), with an armed rune at {@link #RUNE}, and the test's
     * players. {@link #finish} removes the copy and the players' test hooks whether the checks pass or not.
     */
    private static final class Scene {
        final GameTestHelper h;
        final ServerLevel level;
        final CopyIndex index;
        final AABB box;
        final List<DungeonCopy> copies = new ArrayList<>();
        final List<ServerPlayer> players = new ArrayList<>();

        Scene(GameTestHelper h) {
            this.h = h;
            this.level = h.getLevel();
            this.index = CopyIndex.get(level);
            this.box = CrumblingTilesGameTests.box(h);
            floor(h);
            h.setBlock(RUNE, RecallRuneGameTests.rune(true));
        }

        /** The copy over the whole box, with the entrance (or none) and a generator Memory Stone at each of {@code stones}, facing south. */
        DungeonCopy copy(@Nullable BlockPos entrance, BlockPos... stones) {
            return part(new BlockPos(0, 0, 0), new BlockPos(23, 9, 23), entrance, stones);
        }

        /** A copy over part of the box. */
        DungeonCopy part(BlockPos min, BlockPos max, @Nullable BlockPos entrance, BlockPos... stones) {
            List<TrapSpot> spots = new ArrayList<>();
            for (BlockPos s : stones) {
                h.setBlock(s, stone(Direction.SOUTH, true));
                spots.add(new TrapSpot(h.absolutePos(s), MemoryStoneBlock.ID, Direction.SOUTH, ""));
            }
            DungeonCopy copy = index.register(TrapBaseGameTests.absoluteBox(h, min, max), false, spots, entrance == null ? null : h.absolutePos(entrance));
            copies.add(copy);
            return copy;
        }

        ServerPlayer player(GameType mode, BlockPos feet) {
            ServerPlayer p = MockPlayers.serverPlayer(h, mode);
            Vec3 at = standingIn(h, feet);
            p.moveTo(at.x, at.y, at.z, 0, 0);
            players.add(p);
            TrapNearby.addPlayerForTests(p, box);
            return p;
        }

        RecallRuneBlockEntity rune() {
            if (!(h.getBlockEntity(RUNE) instanceof RecallRuneBlockEntity rune)) throw new GameTestAssertException("the rune has no block entity");
            return rune;
        }

        /** The player steps onto the rune (the game calls its stepOn). */
        void step(ServerPlayer p) {
            CrumblingTilesGameTests.standOn(h, p, RUNE);
        }

        RecallRuneBlock.Result result(ServerPlayer p, RecallRuneBlock.Outcome expected) {
            RecallRuneBlock.Result r = rune().lastResult(p.getUUID());
            if (r == null || r.outcome() != expected) throw new GameTestAssertException("expected " + expected + " for " + p.getGameProfile().getName() + ", got " + r);
            return r;
        }

        void end() {
            for (ServerPlayer p : players) TrapNearby.removePlayerForTests(p);
            for (DungeonCopy c : copies) index.remove(c.id());
        }

        void finish(Runnable check) {
            try {
                check.run();
            } finally {
                end();
                h.killAllEntities();
            }
        }
    }

    // ---- where it sends --------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void it_sends_a_player_to_the_newest_stone_of_this_copy_from_wherever_they_stand(GameTestHelper h) {
        Scene s = new Scene(h);
        DungeonCopy copy = s.copy(ENTRANCE, STONE_A, STONE_B);
        BlockPos absA = h.absolutePos(STONE_A), absB = h.absolutePos(STONE_B);
        BlockPos arrivalB = STONE_B.south();
        ServerPlayer player = s.player(GameType.SURVIVAL, STONE_A.south()); // by the first stone
        Supplier<MemoryMark> mark = () -> s.index.markOf(copy.id(), player.getUUID(), s.level.getGameTime());
        h.startSequence()
                .thenWaitUntil(() -> {
                    MemoryMark m = mark.get();
                    if (m == null || !m.stone().equals(absA)) throw new GameTestAssertException("not marked by the first stone yet");
                })
                .thenExecute(() -> {
                    Vec3 at = standingIn(h, arrivalB);
                    player.moveTo(at.x, at.y, at.z); // on to the second stone
                })
                .thenWaitUntil(() -> {
                    MemoryMark m = mark.get();
                    if (m == null || !m.stone().equals(absB)) throw new GameTestAssertException("not marked by the second stone yet");
                })
                .thenExecute(() -> {
                    if (s.index.markCount(copy.id()) != 1) throw new GameTestAssertException("a player holds more than one mark in the copy");
                    player.fallDistance = 5.0F;
                    s.step(player);
                    if (!s.rune().isCharging(player.getUUID())) throw new GameTestAssertException("stepping on the rune did not start a charge");
                })
                .thenExecuteAfter(2, () -> {
                    Vec3 at = standingIn(h, new BlockPos(7, 2, 4));
                    player.moveTo(at.x, at.y, at.z); // off the rune again: sent from here
                    player.fallDistance = 5.0F;
                })
                .thenExecuteAfter(RecallRuneBlock.CHARGE_TICKS - 5, () -> expectAt(player, standingIn(h, new BlockPos(7, 2, 4)), "the player, before the charge ends"))
                .thenExecuteAfter(5, () -> s.finish(() -> {
                    s.result(player, RecallRuneBlock.Outcome.SENT);
                    expectAt(player, standingIn(h, arrivalB), "the player sent back");
                    if (player.fallDistance != 0) throw new GameTestAssertException("the fall distance was not reset: " + player.fallDistance);
                    if (s.rune().lastResult(player.getUUID()).target() == null || !s.rune().lastResult(player.getUUID()).target().equals(MemoryStoneBlock.arrival(absB, Direction.SOUTH))) {
                        throw new GameTestAssertException("the target was not the front of the newest stone");
                    }
                    if (!(h.getBlockEntity(STONE_B) instanceof MemoryStoneBlockEntity b) || b.marksMade() < 1) throw new GameTestAssertException("the stone did not count its mark");
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY)
    public void with_no_stone_passed_it_sends_to_the_entrance(GameTestHelper h) {
        Scene s = new Scene(h);
        s.copy(ENTRANCE);
        ServerPlayer player = s.player(GameType.SURVIVAL, RUNE.above());
        h.startSequence()
                .thenExecute(() -> s.step(player))
                .thenExecuteAfter(AFTER_CHARGE, () -> s.finish(() -> {
                    s.result(player, RecallRuneBlock.Outcome.SENT);
                    expectAt(player, standingIn(h, ENTRANCE), "the player");
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY)
    public void with_no_mark_and_no_entrance_it_fizzles(GameTestHelper h) {
        Scene s = new Scene(h);
        s.copy(null);
        ServerPlayer player = s.player(GameType.SURVIVAL, RUNE.above());
        h.startSequence()
                .thenExecute(() -> s.step(player))
                .thenExecuteAfter(AFTER_CHARGE, () -> s.finish(() -> {
                    RecallRuneBlock.Result r = s.result(player, RecallRuneBlock.Outcome.NO_WAY_BACK);
                    if (!NO_WAY_BACK.equals(key(r.message()))) throw new GameTestAssertException("the fizzle said " + r.message());
                    expectAt(player, standingIn(h, RUNE.above()), "the player");
                }))
                .thenSucceed();
    }

    // ---- the movement rules ----------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, batch = "dbl_rune_ward", timeoutTicks = 200)
    public void the_warp_ward_is_asked_first_and_its_words_stop_the_send(GameTestHelper h) {
        Scene s = new Scene(h);
        s.copy(ENTRANCE);
        ServerPlayer kept = s.player(GameType.SURVIVAL, RUNE.above());
        ServerPlayer unasked = s.player(GameType.SURVIVAL, RUNE.above());
        BlockPos target = h.absolutePos(ENTRANCE);
        Component words = Component.literal("A Warp Ward keeps you out (stand-in)");
        // a stand-in BSP-Core: the ward stops the first player going to the entrance; for the second it cannot be asked
        BspCore.setWardCheckForTests((p, l, to) -> {
            if (p == unasked) throw new IllegalStateException("stand-in failure");
            return p == kept && l == s.level && to.equals(target) ? words : null;
        });
        h.startSequence()
                .thenExecute(() -> {
                    s.step(kept);
                    s.step(unasked);
                })
                .thenExecuteAfter(AFTER_CHARGE, () -> {
                    try {
                        RecallRuneBlock.Result r = s.result(kept, RecallRuneBlock.Outcome.WARD);
                        if (r.message() != words) throw new GameTestAssertException("BSP-Core's own words were not shown: " + r.message());
                        expectAt(kept, standingIn(h, RUNE.above()), "the player the ward keeps out");
                        RecallRuneBlock.Result u = s.result(unasked, RecallRuneBlock.Outcome.WARD);
                        if (!WARD_UNKNOWN.equals(key(u.message()))) throw new GameTestAssertException("a ward that could not be asked said " + u.message());
                        expectAt(unasked, standingIn(h, RUNE.above()), "the player whose ward could not be asked");
                    } catch (RuntimeException e) {
                        BspCore.resetForTests();
                        s.end();
                        throw e;
                    }
                    BspCore.resetForTests(); // the real BSP-Core: no projector here, no ward
                })
                .thenExecuteAfter(RecallRuneBlock.REST_TICKS, () -> s.step(kept))
                .thenExecuteAfter(AFTER_CHARGE, () -> s.finish(() -> {
                    s.result(kept, RecallRuneBlock.Outcome.SENT);
                    expectAt(kept, standingIn(h, ENTRANCE), "the player, with no ward");
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = "dbl_rune_sync")
    public void nothing_happens_while_a_players_items_are_still_arriving(GameTestHelper h) {
        Scene s = new Scene(h);
        s.copy(ENTRANCE);
        ServerPlayer syncing = s.player(GameType.SURVIVAL, RUNE.above());
        ServerPlayer late = s.player(GameType.SURVIVAL, RUNE.above());
        java.util.Set<java.util.UUID> arriving = new java.util.HashSet<>();
        arriving.add(syncing.getUUID());
        BspInventorySync.setCheckForTests(arriving::contains); // a stand-in BSP-InventorySync
        h.startSequence()
                .thenExecute(() -> {
                    s.step(syncing);
                    if (s.rune().isCharging(syncing.getUUID())) throw new GameTestAssertException("a syncing player started a charge");
                    s.step(late);
                    if (!s.rune().isCharging(late.getUUID())) throw new GameTestAssertException("the other player did not start a charge");
                })
                .thenExecuteAfter(3, () -> arriving.add(late.getUUID())) // their items start arriving during the charge
                .thenExecuteAfter(AFTER_CHARGE, () -> {
                    try {
                        s.finish(() -> {
                            if (s.rune().lastResult(syncing.getUUID()) != null) throw new GameTestAssertException("the syncing player has a result");
                            expectAt(syncing, standingIn(h, RUNE.above()), "the syncing player");
                            s.result(late, RecallRuneBlock.Outcome.SYNCING);
                            expectAt(late, standingIn(h, RUNE.above()), "the player whose items started arriving");
                        });
                    } finally {
                        BspInventorySync.resetForTests();
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void it_fizzles_when_the_two_blocks_at_the_target_are_not_free(GameTestHelper h) {
        Scene s = new Scene(h);
        s.copy(ENTRANCE);
        ServerPlayer head = s.player(GameType.SURVIVAL, RUNE.above());
        ServerPlayer feet = s.player(GameType.SURVIVAL, RUNE.above());
        ServerPlayer lava = s.player(GameType.SURVIVAL, RUNE.above());
        ServerPlayer clear = s.player(GameType.SURVIVAL, RUNE.above());
        h.startSequence()
                .thenExecute(() -> {
                    h.setBlock(ENTRANCE.above(), Blocks.STONE); // a block where the head would be
                    s.step(head);
                })
                .thenExecuteAfter(AFTER_CHARGE, () -> {
                    RecallRuneBlock.Result r = s.result(head, RecallRuneBlock.Outcome.BLOCKED);
                    if (!BLOCKED.equals(key(r.message()))) throw new GameTestAssertException("the fizzle said " + r.message());
                    expectAt(head, standingIn(h, RUNE.above()), "the player sent at a block");
                    h.setBlock(ENTRANCE.above(), Blocks.AIR);
                    h.setBlock(ENTRANCE, Blocks.SAND); // sand where the feet would be
                    s.step(feet);
                })
                .thenExecuteAfter(AFTER_CHARGE, () -> {
                    s.result(feet, RecallRuneBlock.Outcome.BLOCKED);
                    expectAt(feet, standingIn(h, RUNE.above()), "the player sent at sand");
                    h.setBlock(ENTRANCE, Blocks.LAVA);
                    s.step(lava);
                })
                .thenExecuteAfter(AFTER_CHARGE, () -> {
                    s.result(lava, RecallRuneBlock.Outcome.BLOCKED);
                    expectAt(lava, standingIn(h, RUNE.above()), "the player sent at lava");
                    h.setBlock(ENTRANCE, Blocks.AIR);
                    s.step(clear);
                })
                .thenExecuteAfter(AFTER_CHARGE, () -> s.finish(() -> {
                    s.result(clear, RecallRuneBlock.Outcome.SENT);
                    expectAt(clear, standingIn(h, ENTRANCE), "the player sent once it is clear");
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, batch = "dbl_rune_far")
    public void it_fizzles_when_the_targets_chunk_is_not_loaded_and_loads_no_chunk(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Scene s = new Scene(h);
        // a copy reaching far to the north (its own batch: nothing else runs beside it), its entrance there
        BlockPos near = h.absolutePos(new BlockPos(23, 9, 23));
        BlockPos far = h.absolutePos(new BlockPos(5, 2, 5)).offset(0, 0, -470);
        int cx = far.getX() >> 4, cz = far.getZ() >> 4;
        if (level.hasChunk(cx, cz)) throw new GameTestAssertException("the far chunk was already loaded; the test proves nothing");
        BoundingBox box = new BoundingBox(h.absolutePos(BlockPos.ZERO).getX(), h.absolutePos(BlockPos.ZERO).getY(), far.getZ() - 2, near.getX(), near.getY(), near.getZ());
        DungeonCopy copy = s.index.register(box, false, List.of(new TrapSpot(far.east(3), MemoryStoneBlock.ID, Direction.SOUTH, "")), far);
        s.copies.add(copy);
        ServerPlayer player = s.player(GameType.SURVIVAL, RUNE.above());
        ServerPlayer marked = s.player(GameType.SURVIVAL, RUNE.above());
        s.index.mark(copy.id(), marked.getUUID(), new MemoryMark(far.east(3), far.east(3).south(), level.getGameTime()));
        h.startSequence()
                .thenExecute(() -> {
                    s.step(player);
                    s.step(marked);
                })
                .thenExecuteAfter(AFTER_CHARGE, () -> s.finish(() -> {
                    RecallRuneBlock.Result r = s.result(player, RecallRuneBlock.Outcome.UNLOADED);
                    if (!UNLOADED.equals(key(r.message()))) throw new GameTestAssertException("the fizzle said " + r.message());
                    expectAt(player, standingIn(h, RUNE.above()), "the player sent toward an unloaded entrance");
                    s.result(marked, RecallRuneBlock.Outcome.UNLOADED);
                    expectAt(marked, standingIn(h, RUNE.above()), "the player sent toward an unloaded stone");
                    // the stone's copy lookup, the target lookup and the sweep read memory only
                    if (MemoryStoneBlock.ownCopy(level, far.east(3)) != copy) throw new GameTestAssertException("the far stone's copy is not found");
                    s.index.sweepMarks(level, level.getGameTime(), id -> null);
                    if (level.hasChunk(cx, cz) || level.hasChunk((far.getX() + 3) >> 4, cz)) throw new GameTestAssertException("the far chunk was loaded");
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY)
    public void it_never_crosses_copies_or_levels(GameTestHelper h) {
        ServerLevel nether = h.getLevel().getServer().getLevel(Level.NETHER);
        if (nether == null) throw new GameTestAssertException("the test server has no nether");
        Scene s = new Scene(h);
        // the rune's copy is the west half; another copy, the east half, holds a mark of the player's
        DungeonCopy mine = s.part(new BlockPos(0, 0, 0), new BlockPos(11, 9, 23), new BlockPos(6, 2, 18));
        DungeonCopy other = s.part(new BlockPos(12, 0, 0), new BlockPos(23, 9, 23), ENTRANCE);
        ServerPlayer player = s.player(GameType.SURVIVAL, RUNE.above());
        ServerPlayer leaves = s.player(GameType.SURVIVAL, RUNE.above());
        s.index.mark(other.id(), player.getUUID(), new MemoryMark(h.absolutePos(STONE_B), h.absolutePos(STONE_B.south()), s.level.getGameTime()));
        // the nether's own index: a copy over the same blocks, with the same id if it is the nether's first, and a mark
        CopyIndex netherIndex = CopyIndex.get(nether);
        DungeonCopy netherCopy = netherIndex.register(mine.box(), false, List.of(), null);
        netherIndex.mark(netherCopy.id(), player.getUUID(), new MemoryMark(h.absolutePos(new BlockPos(8, 2, 8)), h.absolutePos(new BlockPos(8, 2, 9)), s.level.getGameTime()));
        h.startSequence()
                .thenExecute(() -> {
                    s.step(player);
                    s.step(leaves);
                    leaves.setServerLevel(nether); // in another level when the charge ends
                })
                .thenExecuteAfter(AFTER_CHARGE, () -> {
                    try {
                        s.finish(() -> {
                            s.result(player, RecallRuneBlock.Outcome.SENT);
                            expectAt(player, standingIn(h, new BlockPos(6, 2, 18)), "the player, sent within their own copy");
                            if (player.level() != s.level) throw new GameTestAssertException("the player changed level");
                            s.result(leaves, RecallRuneBlock.Outcome.LEFT_ALONE);
                            if (leaves.level() != nether || !leaves.position().equals(standingIn(h, RUNE.above()))) throw new GameTestAssertException("the player in another level was moved");
                        });
                    } finally {
                        netherIndex.remove(netherCopy.id());
                    }
                })
                .thenSucceed();
    }

    // ---- the rest, and who it answers to ---------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void it_rests_three_seconds_for_the_player_it_sent_and_not_for_others(GameTestHelper h) {
        Scene s = new Scene(h);
        s.copy(ENTRANCE);
        ServerPlayer sent = s.player(GameType.SURVIVAL, RUNE.above());
        ServerPlayer other = s.player(GameType.SURVIVAL, RUNE.above());
        long[] sentAt = new long[1];
        h.startSequence()
                .thenExecute(() -> s.step(sent))
                .thenWaitUntil(() -> {
                    if (s.rune().lastResult(sent.getUUID()) == null) throw new GameTestAssertException("not sent yet");
                })
                .thenExecute(() -> {
                    s.result(sent, RecallRuneBlock.Outcome.SENT);
                    sentAt[0] = s.level.getGameTime();
                    s.step(sent); // straight back onto the rune
                    if (s.rune().isCharging(sent.getUUID())) throw new GameTestAssertException("the rune charged again for the player it just sent");
                    s.step(other);
                    if (!s.rune().isCharging(other.getUUID())) throw new GameTestAssertException("the rune's rest held back another player");
                })
                .thenExecuteAfter(RecallRuneBlock.REST_TICKS - 6, () -> {
                    s.step(sent);
                    if (s.rune().isCharging(sent.getUUID())) throw new GameTestAssertException("the rune charged again before its rest was over");
                })
                .thenWaitUntil(() -> {
                    if (s.level.getGameTime() < sentAt[0] + RecallRuneBlock.REST_TICKS + 1) throw new GameTestAssertException("the rest is not over yet");
                })
                .thenExecute(() -> s.finish(() -> {
                    s.step(sent);
                    if (!s.rune().isCharging(sent.getUUID())) throw new GameTestAssertException("the rune did not charge again after its rest");
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY)
    public void mobs_items_and_arrows_do_nothing(GameTestHelper h) {
        Scene s = new Scene(h);
        s.copy(ENTRANCE);
        ServerLevel level = h.getLevel();
        BlockPos abs = h.absolutePos(RUNE);
        Vec3 on = standingIn(h, RUNE.above());
        Vec3 onRel = new Vec3(RUNE.getX() + 0.5, RUNE.getY() + 1, RUNE.getZ() + 0.5);
        Zombie zombie = h.spawn(EntityType.ZOMBIE, onRel);
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, onRel);
        ItemEntity item = new ItemEntity(level, on.x, on.y, on.z, new ItemStack(Items.ENDER_PEARL));
        item.setDeltaMovement(Vec3.ZERO);
        level.addFreshEntity(item);
        Arrow arrow = new Arrow(level, on.x, on.y + 0.05, on.z);
        level.addFreshEntity(arrow);
        BlockState state = h.getBlockState(RUNE);
        h.startSequence()
                .thenExecute(() -> {
                    for (Entity e : new Entity[]{zombie, pig, item, arrow}) state.getBlock().stepOn(level, abs, state, e);
                    if (s.rune().charges() != 0) throw new GameTestAssertException("a mob, item or arrow started a charge");
                })
                .thenIdle(AFTER_CHARGE + 8) // the zombie and the item stand on it as the game ticks them
                .thenExecute(() -> s.finish(() -> {
                    if (s.rune().charges() != 0) throw new GameTestAssertException("something on the rune started a charge");
                    for (Entity e : new Entity[]{zombie, pig, item, arrow}) {
                        if (e.position().distanceTo(on) > 2.5) throw new GameTestAssertException(e + " was moved away from the rune");
                    }
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY)
    public void a_rider_is_dismounted_and_only_the_player_is_sent(GameTestHelper h) {
        Scene s = new Scene(h);
        s.copy(ENTRANCE);
        ServerLevel level = h.getLevel();
        Vec3 on = standingIn(h, RUNE.above());
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(RUNE.getX() + 0.5, RUNE.getY() + 1, RUNE.getZ() + 0.5));
        ServerPlayer rider = s.player(GameType.SURVIVAL, RUNE.above());
        h.startSequence()
                .thenExecute(() -> {
                    if (!rider.startRiding(pig, true)) throw new GameTestAssertException("the player could not mount the pig");
                    BlockState state = h.getBlockState(RUNE);
                    state.getBlock().stepOn(level, h.absolutePos(RUNE), state, pig); // the pig steps; its rider is the one charged
                    if (!s.rune().isCharging(rider.getUUID())) throw new GameTestAssertException("a player riding over the rune was not charged");
                })
                .thenExecuteAfter(AFTER_CHARGE, () -> s.finish(() -> {
                    s.result(rider, RecallRuneBlock.Outcome.SENT);
                    if (rider.isPassenger() || !pig.getPassengers().isEmpty()) throw new GameTestAssertException("the rider was not dismounted");
                    expectAt(rider, standingIn(h, ENTRANCE), "the rider");
                    expectAt(pig, on, "the pig");
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY)
    public void creative_spectator_dead_and_sleeping_players_are_left_alone(GameTestHelper h) {
        Scene s = new Scene(h);
        s.copy(ENTRANCE);
        ServerLevel level = h.getLevel();
        BlockPos abs = h.absolutePos(RUNE);
        ServerPlayer creative = s.player(GameType.CREATIVE, RUNE.above());
        ServerPlayer spectator = s.player(GameType.SPECTATOR, RUNE.above());
        ServerPlayer asleep = s.player(GameType.SURVIVAL, RUNE.above());
        ServerPlayer fallsAsleep = s.player(GameType.SURVIVAL, RUNE.above());
        ServerPlayer dies = s.player(GameType.SURVIVAL, RUNE.above());
        h.startSequence()
                .thenExecute(() -> {
                    s.step(creative);
                    BlockState state = h.getBlockState(RUNE);
                    state.getBlock().stepOn(level, abs, state, spectator);
                    asleep.setSleepingPos(abs.above());
                    state.getBlock().stepOn(level, abs, state, asleep);
                    for (ServerPlayer p : List.of(creative, spectator, asleep)) {
                        if (s.rune().isCharging(p.getUUID())) throw new GameTestAssertException(p.gameMode.getGameModeForPlayer() + " player started a charge (asleep: " + p.isSleeping() + ")");
                    }
                    s.step(fallsAsleep);
                    s.step(dies);
                    if (!s.rune().isCharging(fallsAsleep.getUUID()) || !s.rune().isCharging(dies.getUUID())) throw new GameTestAssertException("a survival player did not start a charge");
                })
                .thenExecuteAfter(3, () -> {
                    fallsAsleep.setSleepingPos(abs.above());
                    dies.setHealth(0);
                })
                .thenExecuteAfter(AFTER_CHARGE, () -> s.finish(() -> {
                    for (ServerPlayer p : List.of(creative, spectator, asleep, fallsAsleep, dies)) expectAt(p, standingIn(h, RUNE.above()), p.getGameProfile().getName());
                    s.result(fallsAsleep, RecallRuneBlock.Outcome.LEFT_ALONE);
                    s.result(dies, RecallRuneBlock.Outcome.LEFT_ALONE);
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY)
    public void an_unarmed_rune_does_nothing(GameTestHelper h) {
        Scene s = new Scene(h);
        s.copy(ENTRANCE);
        h.setBlock(RUNE, rune(false));
        ServerPlayer player = s.player(GameType.SURVIVAL, RUNE.above());
        h.startSequence()
                .thenExecute(() -> {
                    s.step(player);
                    if (s.rune().charges() != 0) throw new GameTestAssertException("an unarmed rune started a charge");
                })
                .thenExecuteAfter(AFTER_CHARGE, () -> s.finish(() -> {
                    expectAt(player, standingIn(h, RUNE.above()), "the player on an unarmed rune");
                    if (s.rune().lastResult(player.getUUID()) != null) throw new GameTestAssertException("an unarmed rune has a result");
                }))
                .thenSucceed();
    }

    // ---- the Memory Stone ------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_memory_stone_a_player_sets_down_never_marks_and_creative_players_are_not_marked(GameTestHelper h) {
        Scene s = new Scene(h);
        DungeonCopy copy = s.copy(ENTRANCE, STONE_A); // the generator's stone, on the copy's spot list
        ServerPlayer builder = s.player(GameType.SURVIVAL, new BlockPos(20, 2, 4));
        builder.setYRot(0); // facing south
        BlockPos placed = new BlockPos(20, 2, 8);
        BlockState set = TrapBaseGameTests.setDown(h, builder, new ItemStack(TrapBlocks.MEMORY_STONE_ITEM.get()), placed);
        if (!set.is(TrapBlocks.MEMORY_STONE.get()) || !set.getValue(TrapBlock.ARMED)) throw new GameTestAssertException("a stone set down inside the copy is not armed: " + set);
        if (set.getValue(MemoryStoneBlock.FACING) != Direction.NORTH) throw new GameTestAssertException("a stone set down does not face the player: " + set);
        Vec3 by = standingIn(h, placed.south());
        builder.moveTo(by.x, by.y, by.z); // stands by the stone they set down
        ServerPlayer control = s.player(GameType.SURVIVAL, STONE_A.south());
        ServerPlayer creative = s.player(GameType.CREATIVE, STONE_A.east());
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (s.index.markOf(copy.id(), control.getUUID(), s.level.getGameTime()) == null) throw new GameTestAssertException("the generator's stone has not marked the control player yet");
                })
                .thenIdle(3 * MemoryStoneBlock.LOOK_TICKS)
                .thenExecute(() -> s.finish(() -> {
                    if (s.index.markOf(copy.id(), builder.getUUID(), s.level.getGameTime()) != null) throw new GameTestAssertException("a stone a player set down marked them");
                    if (!(h.getBlockEntity(placed) instanceof MemoryStoneBlockEntity p) || p.marksMade() != 0) throw new GameTestAssertException("the stone a player set down counted a mark");
                    if (s.index.markOf(copy.id(), creative.getUUID(), s.level.getGameTime()) != null) throw new GameTestAssertException("a creative player was marked");
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_mark_is_forgotten_outside_the_bounds_after_thirty_minutes_and_when_the_boss_returns(GameTestHelper h) {
        ServerLevel nether = h.getLevel().getServer().getLevel(Level.NETHER);
        if (nether == null) throw new GameTestAssertException("the test server has no nether");
        Scene s = new Scene(h);
        DungeonCopy copy = s.copy(ENTRANCE, STONE_A);
        ServerPlayer stays = s.player(GameType.SURVIVAL, new BlockPos(10, 2, 10));
        ServerPlayer leaves = s.player(GameType.SURVIVAL, new BlockPos(10, 2, 10));
        ServerPlayer away = s.player(GameType.SURVIVAL, new BlockPos(10, 2, 10));
        ServerPlayer offline = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        ServerPlayer old = s.player(GameType.SURVIVAL, RUNE.above());
        long now = s.level.getGameTime();
        MemoryMark a = new MemoryMark(h.absolutePos(STONE_A), h.absolutePos(STONE_A.south()), now);
        for (ServerPlayer p : List.of(stays, leaves, away, offline)) s.index.mark(copy.id(), p.getUUID(), a);
        // a mark 30 minutes old to the tick is gone; a tick younger it holds
        s.index.mark(copy.id(), old.getUUID(), new MemoryMark(a.stone(), a.arrival(), now - CopyIndex.MARK_LASTS_TICKS));
        if (s.index.markOf(copy.id(), old.getUUID(), now - 1) == null) throw new GameTestAssertException("a mark a tick short of 30 minutes was forgotten");
        Vec3 outside = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(10, 2, 10))).add(0, 0, 30);
        leaves.moveTo(outside.x, outside.y, outside.z);
        away.setServerLevel(nether);
        Function<java.util.UUID, ServerPlayer> online = id -> {
            for (ServerPlayer p : List.of(stays, leaves, away, old)) if (p.getUUID().equals(id)) return p;
            return null; // the offline player
        };
        int forgotten = s.index.sweepMarks(s.level, now, online);
        if (forgotten != 3) throw new GameTestAssertException("expected 3 marks forgotten (outside, other level, 30 minutes), got " + forgotten);
        if (s.index.markOf(copy.id(), stays.getUUID(), now) == null) throw new GameTestAssertException("the mark of a player still inside was forgotten");
        if (s.index.markOf(copy.id(), offline.getUUID(), now) == null) throw new GameTestAssertException("the mark of a player not online was forgotten before its time");
        if (s.index.markOf(copy.id(), leaves.getUUID(), now) != null) throw new GameTestAssertException("the mark of a player outside the bounds was kept");
        if (s.index.markOf(copy.id(), away.getUUID(), now) != null) throw new GameTestAssertException("the mark of a player in another level was kept");
        // the old mark is gone, so the rune sends that player to the entrance
        s.index.mark(copy.id(), old.getUUID(), new MemoryMark(a.stone(), a.arrival(), now - CopyIndex.MARK_LASTS_TICKS));
        ServerPlayer bossLater = s.player(GameType.SURVIVAL, RUNE.above());
        s.index.mark(copy.id(), bossLater.getUUID(), new MemoryMark(a.stone(), a.arrival(), now));
        h.startSequence()
                .thenExecute(() -> s.step(old))
                .thenExecuteAfter(AFTER_CHARGE, () -> {
                    s.result(old, RecallRuneBlock.Outcome.SENT);
                    expectAt(old, standingIn(h, ENTRANCE), "the player whose mark ran out");
                    s.index.bossReturned(copy.id());
                    if (s.index.markCount(copy.id()) != 0) throw new GameTestAssertException("marks were kept when the boss returned");
                    s.step(bossLater);
                })
                .thenExecuteAfter(AFTER_CHARGE, () -> s.finish(() -> {
                    s.result(bossLater, RecallRuneBlock.Outcome.SENT);
                    expectAt(bossLater, standingIn(h, ENTRANCE), "the player marked before the boss returned");
                }))
                .thenSucceed();
    }
}
