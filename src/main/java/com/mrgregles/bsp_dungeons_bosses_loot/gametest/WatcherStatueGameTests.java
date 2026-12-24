package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapNearby;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapSight;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.WatcherStatueBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.WatcherStatueBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The Watcher Statue (DBL-2e3; Trap Blocks brief, section 2 and its GameTests list): it slows and weakens a moving player in
 * sight, renewed while it watches, and sees through glass, leaves and iron bars (D138); it leaves alone one standing
 * still, behind a stone wall, out of reach, invisible, behind it or outside its field of view, in creative or spectator
 * mode, and every mob; sneaking still counts (D118); an
 * unarmed statue does nothing; it never harms; its ray never loads a chunk; it stands two blocks high and gives one item.
 *
 * <p>The test players are not in the level's player list, so each test hands its players to the traps inside its own
 * box ({@link TrapNearby#addPlayerForTests}) and takes them back at the end. They are not ticked either: their effects never
 * wear off by themselves, so "renewed" is tested by shortening an effect and seeing it set back. Every player walks in a
 * small circle, which moves them the same distance between any two looks.
 *
 * <p>The statues face east from the template's west side, in the middle of it, so no statue reaches into a neighbouring
 * test, and a test's players count only for its own statues.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class WatcherStatueGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final int FLOOR_Y = 1, STAND_Y = 2;

    // ---- helpers ------------------------------------------------------------------------------------------------

    private static void floor(GameTestHelper h) {
        for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, FLOOR_Y, z), Blocks.STONE);
    }

    static BlockState statueState(Direction facing, DoubleBlockHalf half, boolean armed) {
        return TrapBlocks.WATCHER_STATUE.get().defaultBlockState().setValue(WatcherStatueBlock.FACING, facing)
                .setValue(WatcherStatueBlock.HALF, half).setValue(TrapBlock.ARMED, armed);
    }

    /** Both halves of a statue, its lower half at {@code rel}. */
    static WatcherStatueBlockEntity statue(GameTestHelper h, BlockPos rel, Direction facing, boolean armed) {
        h.setBlock(rel, statueState(facing, DoubleBlockHalf.LOWER, armed));
        h.setBlock(rel.above(), statueState(facing, DoubleBlockHalf.UPPER, armed));
        if (!(h.getLevel().getBlockEntity(h.absolutePos(rel)) instanceof WatcherStatueBlockEntity be)) {
            throw new GameTestAssertException("no block entity in the statue's lower half");
        }
        return be;
    }

    private static Vec3 abs(GameTestHelper h, double x, double y, double z) {
        BlockPos o = h.absolutePos(BlockPos.ZERO);
        return new Vec3(o.getX() + x, o.getY() + y, o.getZ() + z);
    }

    /** A walker: an entity going round a circle of {@code radius} at {@code turn} radians a tick about a point (template coordinates). */
    private record Walker(Entity entity, Vec3 centre, double radius, double turn) {
        void step(int tick) {
            double a = tick * turn;
            entity.moveTo(centre.x + radius * Math.cos(a), centre.y, centre.z + radius * Math.sin(a), entity.getYRot(), entity.getXRot());
        }
    }

    private static final class Scene {
        final GameTestHelper h;
        final List<ServerPlayer> players = new ArrayList<>();
        final List<Walker> walkers = new ArrayList<>();
        final AABB box;
        int tick;

        Scene(GameTestHelper h) {
            this.h = h;
            this.box = CrumblingTilesGameTests.box(h);
            h.onEachTick(() -> {
                tick++;
                for (Walker w : walkers) w.step(tick);
            });
        }

        /** A survival player whose feet stand at (x, 2, z) in the template; it walks if {@code radius} > 0. */
        ServerPlayer player(GameType mode, double x, double z, double radius, double turn) {
            ServerPlayer p = MockPlayers.serverPlayer(h, mode);
            Vec3 c = abs(h, x, STAND_Y, z);
            p.moveTo(c.x + radius, c.y, c.z, 0, 0);
            players.add(p);
            TrapNearby.addPlayerForTests(p, box);
            if (radius > 0) walkers.add(new Walker(p, c, radius, turn));
            return p;
        }

        ServerPlayer walking(double x, double z) {
            return player(GameType.SURVIVAL, x, z, 0.8, 0.1);
        }

        ServerPlayer still(double x, double z) {
            return player(GameType.SURVIVAL, x, z, 0, 0);
        }

        void walk(Entity e, double x, double z, double radius, double turn) {
            walkers.add(new Walker(e, abs(h, x, STAND_Y, z), radius, turn));
        }

        void stop(Entity e) {
            walkers.removeIf(w -> w.entity() == e);
        }

        void end() {
            for (ServerPlayer p : players) TrapNearby.removePlayerForTests(p);
            walkers.clear();
        }

        /** Runs {@code check} and then ends the scene, whether the check passes or not. */
        void finish(Runnable check) {
            try {
                check.run();
            } finally {
                end();
                h.killAllEntities();
            }
        }
    }

    private static boolean hindered(LivingEntity e) {
        return e.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) || e.hasEffect(MobEffects.WEAKNESS);
    }

    private static void expectHindered(LivingEntity e, String who) {
        MobEffectInstance slow = e.getEffect(MobEffects.MOVEMENT_SLOWDOWN), weak = e.getEffect(MobEffects.WEAKNESS);
        if (slow == null || weak == null) throw new GameTestAssertException(who + " is not slowed and weakened");
        if (slow.getAmplifier() != WatcherStatueBlock.SLOWNESS_AMPLIFIER) throw new GameTestAssertException(who + " has Slowness " + (slow.getAmplifier() + 1) + ", not II");
        if (weak.getAmplifier() != WatcherStatueBlock.WEAKNESS_AMPLIFIER) throw new GameTestAssertException(who + " has Weakness " + (weak.getAmplifier() + 1) + ", not I");
        if (slow.getDuration() > WatcherStatueBlock.EFFECT_TICKS || weak.getDuration() > WatcherStatueBlock.EFFECT_TICKS) {
            throw new GameTestAssertException(who + "'s effects last " + slow.getDuration() + " and " + weak.getDuration() + " ticks, over 3 s");
        }
    }

    private static void expectLeftAlone(LivingEntity e, String who) {
        if (hindered(e)) throw new GameTestAssertException(who + " was slowed or weakened");
    }

    /** Waits until {@code control} is hindered, then two more looks, then runs {@code check}, then succeeds. */
    private static void afterControl(GameTestHelper h, Scene scene, LivingEntity control, Runnable check) {
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!hindered(control)) throw new GameTestAssertException("the control player is not slowed yet");
                })
                .thenIdle(2 * WatcherStatueBlock.LOOK_TICKS + 2)
                .thenExecute(() -> scene.finish(() -> {
                    expectHindered(control, "the control player");
                    check.run();
                }))
                .thenSucceed();
    }

    private static final BlockPos STATUE = new BlockPos(2, STAND_Y, 12);

    // ---- the rules ----------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void a_moving_player_in_sight_is_slowed_and_weakened_renewed_while_watched(GameTestHelper h) {
        floor(h);
        WatcherStatueBlockEntity statue = statue(h, STATUE, Direction.EAST, true);
        Scene scene = new Scene(h);
        ServerPlayer player = scene.walking(12, 12);
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!hindered(player)) throw new GameTestAssertException("the walking player is not slowed yet");
                })
                .thenExecute(() -> {
                    expectHindered(player, "the walking player");
                    if (statue.watchedEntityId() != player.getId()) throw new GameTestAssertException("the statue watches entity " + statue.watchedEntityId() + ", not the player");
                    // shorten both: the next looks set them back to 3 s
                    shorten(player);
                })
                .thenWaitUntil(() -> {
                    if (remaining(player, MobEffects.MOVEMENT_SLOWDOWN) <= 5 || remaining(player, MobEffects.WEAKNESS) <= 5) {
                        throw new GameTestAssertException("the effects are not renewed yet");
                    }
                })
                .thenExecute(() -> {
                    expectHindered(player, "the walking player");
                    if (statue.shownWatchedEntityId() != player.getId()) throw new GameTestAssertException("the block event did not carry the watched player");
                    // now they stand still; the next look still sees the steps since the one before
                    scene.stop(player);
                })
                .thenIdle(WatcherStatueBlock.LOOK_TICKS + 1)
                // from then on the effects are not renewed, and the statue stops watching
                .thenExecute(() -> shorten(player))
                .thenIdle(3 * WatcherStatueBlock.LOOK_TICKS)
                .thenExecute(() -> scene.finish(() -> {
                    if (remaining(player, MobEffects.MOVEMENT_SLOWDOWN) > 5) throw new GameTestAssertException("the effects were renewed for a player standing still");
                    if (statue.watchedEntityId() != -1) throw new GameTestAssertException("the statue still watches a player standing still");
                    if (statue.shownWatchedEntityId() != -1) throw new GameTestAssertException("the clients were not told it stopped watching");
                }))
                .thenSucceed();
    }

    private static void shorten(LivingEntity e) {
        e.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        e.removeEffect(MobEffects.WEAKNESS);
        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 5, WatcherStatueBlock.SLOWNESS_AMPLIFIER));
        e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 5, WatcherStatueBlock.WEAKNESS_AMPLIFIER));
    }

    private static int remaining(LivingEntity e, MobEffect effect) {
        MobEffectInstance i = e.getEffect(effect);
        return i == null ? 0 : i.getDuration();
    }

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void a_player_standing_still_is_not_slowed(GameTestHelper h) {
        floor(h);
        statue(h, STATUE, Direction.EAST, true);
        Scene scene = new Scene(h);
        ServerPlayer control = scene.walking(11, 8);
        ServerPlayer still = scene.still(11, 16);
        afterControl(h, scene, control, () -> expectLeftAlone(still, "the player standing still"));
    }

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void a_wall_hides_a_moving_player(GameTestHelper h) {
        floor(h);
        statue(h, STATUE, Direction.EAST, true);
        for (int z = 13; z <= 19; z++) for (int y = STAND_Y; y <= 5; y++) h.setBlock(new BlockPos(7, y, z), Blocks.STONE_BRICKS);
        Scene scene = new Scene(h);
        ServerPlayer control = scene.walking(10, 9);
        ServerPlayer hidden = scene.walking(11, 16.5);
        afterControl(h, scene, control, () -> expectLeftAlone(hidden, "the player behind the wall"));
    }

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void it_sees_through_glass_leaves_and_bars_but_not_stone(GameTestHelper h) {
        floor(h);
        statue(h, STATUE, Direction.EAST, true);
        // three screens across the statue's sight, each with a walking player behind it (D138)
        BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int y = STAND_Y; y <= 5; y++) {
            for (int z = 10; z <= 15; z++) h.setBlock(new BlockPos(6, y, z), Blocks.GLASS);
            for (int z = 2; z <= 9; z++) for (int x = 6; x <= 7; x++) h.setBlock(new BlockPos(x, y, z), leaves);
            for (int z = 16; z <= 22; z++) for (int x = 6; x <= 7; x++) h.setBlock(new BlockPos(x, y, z), Blocks.IRON_BARS);
        }
        Scene scene = new Scene(h);
        ServerPlayer behindGlass = scene.player(GameType.SURVIVAL, 9.5, 12.5, 0.5, 0.1);
        ServerPlayer behindLeaves = scene.player(GameType.SURVIVAL, 9, 5, 0.5, 0.1);
        ServerPlayer behindBars = scene.player(GameType.SURVIVAL, 9, 20, 0.5, 0.1);
        Vec3 eye = WatcherStatueBlock.eye(h.absolutePos(STATUE), Direction.EAST);
        Set<BlockPos> own = Set.of(h.absolutePos(STATUE), h.absolutePos(STATUE.above()));
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!hindered(behindGlass)) throw new GameTestAssertException("the player behind glass is not slowed yet");
                    if (!hindered(behindLeaves)) throw new GameTestAssertException("the player behind leaves is not slowed yet");
                    if (!hindered(behindBars)) throw new GameTestAssertException("the player behind iron bars is not slowed yet");
                })
                .thenExecute(() -> scene.finish(() -> {
                    // the screens really stand in the way: without the statue's tag, each hides its player
                    for (ServerPlayer p : new ServerPlayer[]{behindGlass, behindLeaves, behindBars}) {
                        if (TrapSight.clear(h.getLevel(), eye, p.getEyePosition(), own, null)) throw new GameTestAssertException("a screen does not cross the line to " + p.getEyePosition());
                    }
                    if (!h.getBlockState(new BlockPos(6, 3, 5)).is(WatcherStatueBlock.SEES_THROUGH)) throw new GameTestAssertException("leaves are not in the see-through tag");
                    if (h.getBlockState(new BlockPos(6, 3, 5)).getBlock() != Blocks.OAK_LEAVES) throw new GameTestAssertException("the leaves decayed");
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void a_moving_player_out_of_reach_is_not_slowed(GameTestHelper h) {
        floor(h);
        WatcherStatueBlockEntity statue = statue(h, STATUE, Direction.EAST, true);
        Vec3 eye = WatcherStatueBlock.eye(h.absolutePos(STATUE), Direction.EAST);
        Scene scene = new Scene(h);
        // the control's eyes about 10.2 blocks from the statue's; the other's at least 12.1
        ServerPlayer control = scene.player(GameType.SURVIVAL, 13, 12.5, 0.5, 0.1);
        ServerPlayer far = scene.player(GameType.SURVIVAL, 15.4, 12.5, 0.5, 0.1);
        afterControl(h, scene, control, () -> {
            double d = far.getEyePosition().distanceTo(eye);
            if (d <= WatcherStatueBlock.REACH) throw new GameTestAssertException("the far player's eyes are only " + d + " away");
            expectLeftAlone(far, "the player out of reach");
            if (statue.remembered() != 2) throw new GameTestAssertException("the statue remembers " + statue.remembered() + " players, not the two near it");
            if (!statue.remembers(far.getUUID())) throw new GameTestAssertException("the statue does not remember where the far player stood");
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_statue_with_nobody_near_does_no_work(GameTestHelper h) {
        floor(h);
        WatcherStatueBlockEntity statue = statue(h, STATUE, Direction.EAST, true);
        Scene scene = new Scene(h);
        ServerPlayer far = scene.player(GameType.SURVIVAL, 21, 12.5, 0.8, 0.1);
        h.runAtTickTime(6 * WatcherStatueBlock.LOOK_TICKS, () -> scene.finish(() -> {
            if (TrapNearby.playerNear(h.getLevel(), h.absolutePos(STATUE), WatcherStatueBlock.REACH + 2)) throw new GameTestAssertException("the player counts as near");
            expectLeftAlone(far, "the player far away");
            if (statue.remembered() != 0) throw new GameTestAssertException("the statue remembers " + statue.remembered() + " players with nobody near");
            h.succeed();
        }));
    }

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void an_invisible_player_is_not_seen(GameTestHelper h) {
        floor(h);
        statue(h, STATUE, Direction.EAST, true);
        Scene scene = new Scene(h);
        ServerPlayer control = scene.walking(11, 8);
        ServerPlayer invisible = scene.walking(11, 16);
        invisible.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 1200));
        invisible.setInvisible(true); // what the effect does on the player's own tick, which a test player never has
        afterControl(h, scene, control, () -> expectLeftAlone(invisible, "the invisible player"));
    }

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void a_player_behind_it_or_outside_its_field_of_view_is_not_seen(GameTestHelper h) {
        floor(h);
        BlockPos statueAt = new BlockPos(6, STAND_Y, 12);
        statue(h, statueAt, Direction.EAST, true);
        Vec3 eye = WatcherStatueBlock.eye(h.absolutePos(statueAt), Direction.EAST);
        Vec3 origin = abs(h, 0, 0, 0);
        double ex = eye.x - origin.x, ez = eye.z - origin.z;
        Scene scene = new Scene(h);
        // 50 degrees off its facing: inside the 120-degree cone, and the control
        ServerPlayer inside = scene.player(GameType.SURVIVAL, ex + 6, ez + 7.15, 0.4, 0.1);
        // 70 degrees off: outside it
        ServerPlayer side = scene.player(GameType.SURVIVAL, ex + 3, ez - 8.2, 0.4, 0.1);
        // straight behind it
        ServerPlayer behind = scene.player(GameType.SURVIVAL, ex - 4.5, ez, 0.4, 0.1);
        afterControl(h, scene, inside, () -> {
            expectLeftAlone(side, "the player 70 degrees off its facing");
            expectLeftAlone(behind, "the player behind it");
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void sneaking_still_counts_as_moving(GameTestHelper h) {
        floor(h);
        statue(h, STATUE, Direction.EAST, true);
        Scene scene = new Scene(h);
        // a slow sneak: 0.12 blocks between looks
        ServerPlayer sneaking = scene.player(GameType.SURVIVAL, 11, 8, 0.3, 0.0402);
        sneaking.setShiftKeyDown(true);
        sneaking.setPose(Pose.CROUCHING);
        // and the line it draws: 0.04 blocks between looks, under the 0.05 that counts as moving
        ServerPlayer barely = scene.player(GameType.SURVIVAL, 11, 16, 0.1, 0.0402);
        afterControl(h, scene, sneaking, () -> {
            if (!sneaking.isCrouching()) throw new GameTestAssertException("the sneaking player is not crouching");
            expectLeftAlone(barely, "the player moving 0.04 blocks a look");
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void creative_and_spectator_players_and_mobs_are_left_alone(GameTestHelper h) {
        floor(h);
        statue(h, STATUE, Direction.EAST, true);
        Scene scene = new Scene(h);
        ServerPlayer control = scene.walking(11, 12);
        ServerPlayer creative = scene.player(GameType.CREATIVE, 11, 7, 0.8, 0.1);
        ServerPlayer spectator = scene.player(GameType.SPECTATOR, 11, 17, 0.8, 0.1);
        Pig pig = h.spawn(EntityType.PIG, new BlockPos(9, STAND_Y, 15));
        pig.setNoAi(true);
        scene.walk(pig, 9, 15, 0.8, 0.1);
        afterControl(h, scene, control, () -> {
            expectLeftAlone(creative, "the creative player");
            expectLeftAlone(spectator, "the spectator");
            expectLeftAlone(pig, "the pig");
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void an_unarmed_statue_does_nothing(GameTestHelper h) {
        floor(h);
        // two statues, a wall between them: the armed one sees the control, the unarmed one its own player
        for (int x = 0; x < 24; x++) for (int y = STAND_Y; y <= 7; y++) for (int z = 11; z <= 12; z++) h.setBlock(new BlockPos(x, y, z), Blocks.STONE_BRICKS);
        statue(h, new BlockPos(2, STAND_Y, 5), Direction.EAST, true);
        WatcherStatueBlockEntity unarmed = statue(h, new BlockPos(2, STAND_Y, 18), Direction.EAST, false);
        Scene scene = new Scene(h);
        ServerPlayer control = scene.walking(10, 5.5);
        ServerPlayer watchedByUnarmed = scene.walking(10, 18.5);
        afterControl(h, scene, control, () -> {
            expectLeftAlone(watchedByUnarmed, "the player before the unarmed statue");
            if (unarmed.remembered() != 0 || unarmed.watchedEntityId() != -1) throw new GameTestAssertException("the unarmed statue did some work");
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void it_never_harms(GameTestHelper h) {
        floor(h);
        statue(h, STATUE, Direction.EAST, true);
        Scene scene = new Scene(h);
        ServerPlayer player = scene.walking(12, 12);
        float health = player.getHealth();
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!hindered(player)) throw new GameTestAssertException("not slowed yet");
                })
                .thenIdle(6 * WatcherStatueBlock.LOOK_TICKS)
                .thenExecute(() -> scene.finish(() -> {
                    expectHindered(player, "the walking player");
                    if (player.getHealth() != health) throw new GameTestAssertException("the player's health went from " + health + " to " + player.getHealth());
                    if (player.getLastDamageSource() != null || player.hurtTime > 0) throw new GameTestAssertException("the player was hurt: " + player.getLastDamageSource());
                    if (player.getActiveEffects().size() != 2) throw new GameTestAssertException("the player has " + player.getActiveEffectsMap().keySet() + ", not only the two");
                    if (player.isOnFire() || player.getTicksFrozen() > 0) throw new GameTestAssertException("the player was set alight or frozen");
                }))
                .thenSucceed();
    }

    // ---- the ray --------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public void the_ray_is_stopped_by_blocks_and_by_an_unloaded_chunk_and_loads_none(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        // in the test's own loaded chunks: clear through air, stopped by stone, and the trap's own blocks passed over
        Vec3 a = abs(h, 2.5, 3.5, 12.5), b = abs(h, 14.5, 3.5, 12.5);
        if (!TrapSight.clear(level, a, b, Set.of(), null)) throw new GameTestAssertException("a ray through air is not clear");
        h.setBlock(new BlockPos(8, 3, 12), Blocks.STONE);
        if (TrapSight.clear(level, a, b, Set.of(), null)) throw new GameTestAssertException("a ray through stone is clear");
        if (!TrapSight.clear(level, a, b, Set.of(h.absolutePos(new BlockPos(8, 3, 12))), null)) throw new GameTestAssertException("the trap's own block hid the far end");
        // glass hides from a trap that names no see-through tag, and not from the statue's
        h.setBlock(new BlockPos(8, 3, 12), Blocks.GLASS);
        if (TrapSight.clear(level, a, b, Set.of(), null)) throw new GameTestAssertException("glass does not hide from a plain ray");
        if (!TrapSight.clear(level, a, b, Set.of(), WatcherStatueBlock.SEES_THROUGH)) throw new GameTestAssertException("the statue's ray does not see through glass");
        h.setBlock(new BlockPos(8, 3, 12), Blocks.STONE);
        if (TrapSight.clear(level, a, b, Set.of(), WatcherStatueBlock.SEES_THROUGH)) throw new GameTestAssertException("the statue's ray sees through stone");
        h.setBlock(new BlockPos(8, 3, 12), Blocks.AIR);

        // a long ray east until it meets a chunk that is not loaded
        ChunkPos start = new ChunkPos(BlockPos.containing(a));
        ChunkPos firstUnloaded = null;
        for (int cx = start.x; cx < start.x + 200; cx++) {
            if (!level.getChunkSource().hasChunk(cx, start.z)) {
                firstUnloaded = new ChunkPos(cx, start.z);
                break;
            }
        }
        if (firstUnloaded == null) throw new GameTestAssertException("no unloaded chunk within 3200 blocks east of the test");
        if (!level.getChunkSource().hasChunk(firstUnloaded.x - 1, start.z)) throw new GameTestAssertException("the ray's start is not loaded");
        Vec3 far = new Vec3(firstUnloaded.getMinBlockX() + 40.5, a.y, a.z);
        ChunkPos farChunk = new ChunkPos(BlockPos.containing(far));
        boolean farLoaded = level.getChunkSource().hasChunk(farChunk.x, farChunk.z);
        if (TrapSight.clear(level, a, far, Set.of(), null)) throw new GameTestAssertException("a ray into an unloaded chunk counts as clear");
        if (level.getChunkSource().hasChunk(firstUnloaded.x, firstUnloaded.z)) throw new GameTestAssertException("the ray loaded chunk " + firstUnloaded);
        if (!farLoaded && level.getChunkSource().hasChunk(farChunk.x, farChunk.z)) throw new GameTestAssertException("the ray loaded chunk " + farChunk);
        h.succeed();
    }

    // ---- the block --------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public void it_is_set_down_two_blocks_high_facing_the_player_and_armed_inside_a_copy(GameTestHelper h) {
        CopyIndex index = CopyIndex.get(h.getLevel());
        DungeonCopy copy = index.register(TrapBaseGameTests.absoluteBox(h, new BlockPos(0, 0, 0), new BlockPos(11, 9, 23)), false, List.of());
        try {
            ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
            player.setYRot(0); // looking south: the statue faces north, toward the player
            Block block = TrapBlocks.WATCHER_STATUE.get();
            BlockPos inside = new BlockPos(4, STAND_Y, 4), outside = new BlockPos(18, STAND_Y, 4);
            BlockState lowerIn = TrapBaseGameTests.setDown(h, player, new ItemStack(block), inside);
            BlockState upperIn = h.getBlockState(inside.above());
            BlockState lowerOut = TrapBaseGameTests.setDown(h, player, new ItemStack(block), outside);
            BlockState upperOut = h.getBlockState(outside.above());
            for (BlockState[] pair : new BlockState[][]{{lowerIn, upperIn}, {lowerOut, upperOut}}) {
                if (!pair[0].is(block) || pair[0].getValue(WatcherStatueBlock.HALF) != DoubleBlockHalf.LOWER) throw new GameTestAssertException("the lower half is " + pair[0]);
                if (!pair[1].is(block) || pair[1].getValue(WatcherStatueBlock.HALF) != DoubleBlockHalf.UPPER) throw new GameTestAssertException("the upper half is " + pair[1]);
                for (BlockState s : pair) {
                    if (s.getValue(WatcherStatueBlock.FACING) != Direction.NORTH) throw new GameTestAssertException("a half faces " + s.getValue(WatcherStatueBlock.FACING) + ", not the player");
                }
            }
            if (!lowerIn.getValue(TrapBlock.ARMED) || !upperIn.getValue(TrapBlock.ARMED)) throw new GameTestAssertException("a statue set down inside the copy is not armed: " + lowerIn + " / " + upperIn);
            if (lowerOut.getValue(TrapBlock.ARMED) || upperOut.getValue(TrapBlock.ARMED)) throw new GameTestAssertException("a statue set down outside every copy is armed");
            if (!(h.getLevel().getBlockEntity(h.absolutePos(inside)) instanceof WatcherStatueBlockEntity)) throw new GameTestAssertException("no block entity in the lower half");
            if (h.getLevel().getBlockEntity(h.absolutePos(inside.above())) != null) throw new GameTestAssertException("a block entity in the upper half");

            // no room: a block over the spot refuses it
            BlockPos blocked = new BlockPos(18, STAND_Y, 14);
            h.setBlock(blocked.below(), Blocks.STONE);
            h.setBlock(blocked.above(), Blocks.STONE);
            BlockPos under = h.absolutePos(blocked.below());
            ItemStack stack = new ItemStack(block);
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            InteractionResult result = stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(under).add(0, 0.5, 0), Direction.UP, under, false)));
            if (result.consumesAction() || h.getBlockState(blocked).is(block)) throw new GameTestAssertException("a statue was set down under a block");
        } finally {
            index.remove(copy.id());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void breaking_either_half_gives_one_item_to_silk_touch_and_none_without(GameTestHelper h) {
        Block block = TrapBlocks.WATCHER_STATUE.get();
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        record Case(BlockPos at, boolean upper, ItemStack tool, int expected) {
        }
        Case[] cases = {
                new Case(new BlockPos(4, STAND_Y, 4), false, TrapBaseGameTests.silkPickaxe(), 1),
                new Case(new BlockPos(12, STAND_Y, 4), true, TrapBaseGameTests.silkPickaxe(), 1),
                new Case(new BlockPos(4, STAND_Y, 14), false, new ItemStack(Items.DIAMOND_PICKAXE), 0),
                new Case(new BlockPos(12, STAND_Y, 14), true, new ItemStack(Items.DIAMOND_PICKAXE), 0),
        };
        for (Case c : cases) {
            statue(h, c.at(), Direction.EAST, true);
            BlockPos hit = h.absolutePos(c.upper() ? c.at().above() : c.at());
            player.setItemInHand(InteractionHand.MAIN_HAND, c.tool().copy());
            if (!player.gameMode.destroyBlock(hit)) throw new GameTestAssertException("the player could not break the statue at " + c.at());
            h.assertBlockNotPresent(block, c.at());
            h.assertBlockNotPresent(block, c.at().above());
            List<ItemEntity> items = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(c.at())).inflate(3), e -> e.getItem().is(block.asItem()));
            int count = items.stream().mapToInt(e -> e.getItem().getCount()).sum();
            String which = (c.upper() ? "the upper half" : "the lower half") + " with " + c.tool().getHoverName().getString();
            if (count != c.expected()) throw new GameTestAssertException("breaking " + which + " gave " + count + " statue item(s), not " + c.expected());
            for (ItemEntity e : items) {
                if (e.getItem().hasTag()) throw new GameTestAssertException("the statue item carries data: " + e.getItem().getTag());
                e.discard();
            }
        }
        // a creative player gets nothing either way
        ServerPlayer creative = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        BlockPos at = new BlockPos(20, STAND_Y, 10);
        statue(h, at, Direction.EAST, true);
        creative.setItemInHand(InteractionHand.MAIN_HAND, TrapBaseGameTests.silkPickaxe());
        creative.gameMode.destroyBlock(h.absolutePos(at.above()));
        h.assertBlockNotPresent(block, at);
        if (!h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(at)).inflate(3), e -> e.getItem().is(block.asItem())).isEmpty()) {
            throw new GameTestAssertException("a creative player's break dropped a statue");
        }
        h.succeed();
    }
}
