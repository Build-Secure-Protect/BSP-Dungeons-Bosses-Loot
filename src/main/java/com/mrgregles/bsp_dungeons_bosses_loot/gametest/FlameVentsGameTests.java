package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.FlameVentBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapNearby;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Flame Vents (DBL-2e2; Trap Blocks brief, section 7 and its GameTests list): the groups burn on the world's clock; a
 * creature in a burst takes fire damage and is set alight; fire resistance protects; no block is lit or placed; an
 * unarmed vent, a vent under a block and a vent with no player near do nothing.
 *
 * <p>The vents stand on a stone floor at y 1 (the vents at y 2), each with a pig shut in a cell over it. The test
 * players are not in the level's player list, so a test marks its own box as watched ({@link TrapNearby#watchForTests})
 * to stand for a player nearby.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class FlameVentsGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final int VENT_Y = 2;

    static BlockState vent(boolean armed) {
        return TrapBlocks.FLAME_VENTS.get().defaultBlockState().setValue(TrapBlock.ARMED, armed);
    }

    private static void floor(GameTestHelper h) {
        for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
    }

    /** A vent at {@code rel} with walls of {@code wall} round the two blocks over it, a roof, and a pig inside. */
    private static Pig ventWithPig(GameTestHelper h, BlockPos rel, boolean armed, Block wall, Block roof) {
        h.setBlock(rel, vent(armed));
        for (int dy = 1; dy <= 2; dy++) {
            for (BlockPos side : new BlockPos[]{rel.north(), rel.south(), rel.east(), rel.west()}) h.setBlock(side.above(dy), wall);
        }
        h.setBlock(rel.above(3), roof);
        return h.spawn(EntityType.PIG, rel.above());
    }

    private static BlockPos abs(GameTestHelper h, BlockPos rel) {
        return h.absolutePos(rel);
    }

    private static int phase(GameTestHelper h, BlockPos rel) {
        return FlameVentBlock.phase(h.getLevel().getGameTime(), abs(h, rel));
    }

    private static void expectUntouched(Pig pig, String what) {
        if (pig.getHealth() < pig.getMaxHealth()) throw new GameTestAssertException(what + " was hurt: " + pig.getHealth() + " of " + pig.getMaxHealth());
        if (pig.getRemainingFireTicks() > 0) throw new GameTestAssertException(what + " was set alight");
    }

    @GameTest(template = EMPTY)
    public void the_beat_follows_the_worlds_clock_in_three_groups(GameTestHelper h) {
        // the rule itself, over three beats and on both sides of zero
        BlockPos[] places = {new BlockPos(0, 64, 0), new BlockPos(1, 64, 0), new BlockPos(1, 64, 1), new BlockPos(-1, 64, 0), new BlockPos(-7, 64, 3)};
        for (BlockPos p : places) {
            int group = Math.floorMod(p.getX() + p.getZ(), 3);
            if (FlameVentBlock.group(p) != group) throw new GameTestAssertException("the group of " + p + " is " + FlameVentBlock.group(p));
        }
        for (long t = 1_000_000L; t < 1_000_180L; t++) {
            int burning = 0;
            for (int g = 0; g < 3; g++) {
                BlockPos p = new BlockPos(g, 64, 0);
                boolean expected = Math.floorMod(t - 20L * g, 60L) < 20;
                if (FlameVentBlock.isBurning(t, p) != expected) throw new GameTestAssertException("group " + g + " at time " + t + ": burning " + !expected);
                if (expected) burning++;
                boolean warn = Math.floorMod(t - 20L * g, 60L) >= 50;
                if (FlameVentBlock.isWarning(t, p) != warn) throw new GameTestAssertException("group " + g + " at time " + t + ": warning " + !warn);
            }
            if (burning != 1) throw new GameTestAssertException(burning + " groups burn at time " + t + ", not one");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void each_group_burns_only_in_its_own_second(GameTestHelper h) {
        floor(h);
        AABB box = CrumblingTilesGameTests.box(h);
        TrapNearby.watchForTests(box);
        // three vents four apart: three different groups
        BlockPos[] vents = {new BlockPos(4, VENT_Y, 6), new BlockPos(8, VENT_Y, 6), new BlockPos(12, VENT_Y, 6)};
        Pig[] pigs = new Pig[3];
        int[] lastFire = new int[3];
        int[] lit = new int[3];
        java.util.Set<Integer> groups = new java.util.HashSet<>();
        for (int i = 0; i < 3; i++) {
            pigs[i] = ventWithPig(h, vents[i], true, Blocks.GLASS, Blocks.GLASS);
            groups.add(FlameVentBlock.group(abs(h, vents[i])));
        }
        if (groups.size() != 3) throw new GameTestAssertException("the three vents share a group");
        h.onEachTick(() -> {
            for (int i = 0; i < 3; i++) {
                int fire = pigs[i].getRemainingFireTicks();
                if (fire > lastFire[i]) {
                    // set alight this tick: its vent must be burning (or have stopped this very tick)
                    int p = phase(h, vents[i]);
                    if (p > FlameVentBlock.BURN_TICKS) throw new GameTestAssertException("pig " + i + " was set alight at phase " + p + " of its vent");
                    lit[i]++;
                }
                lastFire[i] = fire;
            }
        });
        h.runAtTickTime(70, () -> {
            TrapNearby.unwatchForTests(box);
            for (int i = 0; i < 3; i++) if (lit[i] == 0) throw new GameTestAssertException("pig " + i + " was never set alight in a whole beat");
            h.killAllEntities();
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_creature_in_a_burst_takes_fire_damage_and_is_set_alight(GameTestHelper h) {
        floor(h);
        AABB box = CrumblingTilesGameTests.box(h);
        TrapNearby.watchForTests(box);
        BlockPos rel = new BlockPos(6, VENT_Y, 6);
        Pig pig = ventWithPig(h, rel, true, Blocks.GLASS, Blocks.GLASS);
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!pig.isOnFire()) throw new GameTestAssertException("not alight yet");
                })
                .thenExecute(() -> {
                    int p = phase(h, rel);
                    if (p >= FlameVentBlock.BURN_TICKS) throw new GameTestAssertException("set alight outside a burst, at phase " + p);
                    DamageSource last = pig.getLastDamageSource();
                    if (last == null || !last.is(DamageTypes.IN_FIRE)) throw new GameTestAssertException("the pig's damage is " + last + ", not vanilla's in-fire");
                    if (pig.getHealth() >= pig.getMaxHealth()) throw new GameTestAssertException("the pig was not hurt");
                    if (pig.getRemainingFireTicks() > FlameVentBlock.ALIGHT_SECONDS * 20) throw new GameTestAssertException("alight for " + pig.getRemainingFireTicks() + " ticks");
                })
                // the burst over, it still burns for a while, as a fire leaves it
                .thenWaitUntil(() -> {
                    if (phase(h, rel) < FlameVentBlock.BURN_TICKS + 5) throw new GameTestAssertException("the burst is not over yet");
                })
                .thenExecute(() -> {
                    if (!pig.isOnFire()) throw new GameTestAssertException("the pig stopped burning as the burst ended");
                    TrapNearby.unwatchForTests(box);
                    h.killAllEntities();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void fire_resistance_protects_from_the_flames(GameTestHelper h) {
        floor(h);
        AABB box = CrumblingTilesGameTests.box(h);
        TrapNearby.watchForTests(box);
        // two vents three apart: the same group, so they burn together
        BlockPos protectedVent = new BlockPos(5, VENT_Y, 6), controlVent = new BlockPos(8, VENT_Y, 6);
        Pig protectedPig = ventWithPig(h, protectedVent, true, Blocks.GLASS, Blocks.GLASS);
        Pig control = ventWithPig(h, controlVent, true, Blocks.GLASS, Blocks.GLASS);
        protectedPig.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 1200));
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (control.getHealth() >= control.getMaxHealth()) throw new GameTestAssertException("the control pig is not hurt yet");
                })
                .thenWaitUntil(() -> {
                    if (phase(h, controlVent) < FlameVentBlock.BURN_TICKS + 2) throw new GameTestAssertException("the burst is not over yet");
                })
                .thenExecute(() -> {
                    if (protectedPig.getHealth() < protectedPig.getMaxHealth()) {
                        throw new GameTestAssertException("the pig with fire resistance was hurt: " + protectedPig.getHealth());
                    }
                    TrapNearby.unwatchForTests(box);
                    h.killAllEntities();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void the_flames_never_light_or_place_a_block(GameTestHelper h) {
        floor(h);
        AABB box = CrumblingTilesGameTests.box(h);
        TrapNearby.watchForTests(box);
        BlockPos rel = new BlockPos(8, VENT_Y, 8);
        // a cell of wool under a roof of leaves, wool round the vent itself, an unlit candle on the wall and an unlit campfire beside it
        Pig pig = ventWithPig(h, rel, true, Blocks.WHITE_WOOL, Blocks.OAK_LEAVES);
        for (BlockPos side : new BlockPos[]{rel.north(), rel.south(), rel.west()}) h.setBlock(side, Blocks.WHITE_WOOL);
        BlockPos campfire = rel.east(), candle = rel.north().above(3);
        h.setBlock(campfire, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false));
        h.setBlock(candle, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.LIT, false));
        boolean[] lit = {false};
        h.onEachTick(() -> {
            if (pig.isOnFire()) lit[0] = true;
        });
        h.runAtTickTime(130, () -> { // two whole beats
            TrapNearby.unwatchForTests(box);
            if (!lit[0]) throw new GameTestAssertException("the pig was never set alight: the vent did not burn");
            for (int x = 0; x < 24; x++) for (int y = 0; y < 10; y++) for (int z = 0; z < 24; z++) {
                BlockState s = h.getBlockState(new BlockPos(x, y, z));
                if (s.is(BlockTags.FIRE)) throw new GameTestAssertException("fire at " + new BlockPos(x, y, z));
            }
            for (int dy = 1; dy <= 2; dy++) {
                for (BlockPos side : new BlockPos[]{rel.north(), rel.south(), rel.east(), rel.west()}) h.assertBlockPresent(Blocks.WHITE_WOOL, side.above(dy));
            }
            for (BlockPos side : new BlockPos[]{rel.north(), rel.south(), rel.west()}) h.assertBlockPresent(Blocks.WHITE_WOOL, side);
            h.assertBlockPresent(Blocks.OAK_LEAVES, rel.above(3));
            h.assertBlockProperty(campfire, CampfireBlock.LIT, false);
            h.assertBlockProperty(candle, CandleBlock.LIT, false);
            h.assertBlockState(rel, s -> s == vent(true), () -> "the vent changed");
            h.killAllEntities();
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void an_unarmed_vent_and_a_vent_under_a_block_do_nothing(GameTestHelper h) {
        floor(h);
        AABB box = CrumblingTilesGameTests.box(h);
        TrapNearby.watchForTests(box);
        // three vents of one group (three apart): unarmed, armed under a glass block, and an armed control
        BlockPos unarmedVent = new BlockPos(5, VENT_Y, 6), coveredVent = new BlockPos(8, VENT_Y, 6), controlVent = new BlockPos(11, VENT_Y, 6);
        Pig unarmedPig = ventWithPig(h, unarmedVent, false, Blocks.GLASS, Blocks.GLASS);
        // the covered vent: glass on the grate, the pig standing on the glass
        h.setBlock(coveredVent, vent(true));
        h.setBlock(coveredVent.above(), Blocks.GLASS);
        for (int dy = 2; dy <= 3; dy++) {
            for (BlockPos side : new BlockPos[]{coveredVent.north(), coveredVent.south(), coveredVent.east(), coveredVent.west()}) h.setBlock(side.above(dy), Blocks.GLASS);
        }
        h.setBlock(coveredVent.above(4), Blocks.GLASS);
        Pig coveredPig = h.spawn(EntityType.PIG, coveredVent.above(2));
        Pig control = ventWithPig(h, controlVent, true, Blocks.GLASS, Blocks.GLASS);
        h.runAtTickTime(70, () -> { // a whole beat
            TrapNearby.unwatchForTests(box);
            if (control.getRemainingFireTicks() <= 0 && control.getHealth() >= control.getMaxHealth()) {
                throw new GameTestAssertException("the control pig was never burnt: the group did not burn");
            }
            expectUntouched(unarmedPig, "the pig over the unarmed vent");
            expectUntouched(coveredPig, "the pig on the glass over the vent");
            if (FlameVentBlock.flameHeight(h.getLevel(), abs(h, coveredVent)) != 0) throw new GameTestAssertException("a flame stands under the glass");
            h.killAllEntities();
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_vent_with_no_player_near_does_nothing(GameTestHelper h) {
        floor(h);
        // this test's box is not watched: no player is near
        BlockPos rel = new BlockPos(6, VENT_Y, 6);
        Pig pig = ventWithPig(h, rel, true, Blocks.GLASS, Blocks.GLASS);
        if (TrapNearby.playerNear(h.getLevel(), abs(h, rel), FlameVentBlock.PLAYER_NEAR)) throw new GameTestAssertException("a player is near the test");
        h.runAtTickTime(70, () -> {
            expectUntouched(pig, "the pig over a vent with no player near");
            h.killAllEntities();
            h.succeed();
        });
    }
}
