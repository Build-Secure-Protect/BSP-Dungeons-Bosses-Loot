package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.PendulumBladeBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.PendulumBladeBlockEntity;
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
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageScaling;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The Pendulum Blade (DBL-2e4; Trap Blocks brief, section 4 and its GameTests list): the server's angle is the formula;
 * a creature in the arc is cut once a pass for 8 before armour, mobs and players alike (D119), with a light knockback
 * along the swing; nothing outside the arc is cut; an unarmed blade and a blade with no player near cut nothing; the
 * damage type and death message are the mod's own and bypass nothing; the hit query loads no chunk; set down from its
 * item it swings across the player's way.
 *
 * <p>The blades hang in the ceiling at y 6 over a stone floor at y 1, so the corridor between is 4 high, as the
 * structures' are. The mobs stand on the floor without AI, so they stay where they are put. The test players are not in
 * the level's lists, so a test hands them in with its box ({@link TrapNearby#addPlayerForTests}), or marks its box as
 * watched to stand for a player nearby.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class PendulumBladeGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final int BLADE_Y = 6, FLOOR_TOP = 2;

    static BlockState blade(boolean armed, Direction.Axis axis) {
        return TrapBlocks.PENDULUM_BLADE.get().defaultBlockState().setValue(TrapBlock.ARMED, armed).setValue(PendulumBladeBlock.AXIS, axis);
    }

    private static void floor(GameTestHelper h) {
        for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
    }

    private static PendulumBladeBlockEntity entityOf(GameTestHelper h, BlockPos rel) {
        if (!(h.getBlockEntity(rel) instanceof PendulumBladeBlockEntity be)) throw new GameTestAssertException("no blade block entity at " + rel);
        return be;
    }

    /** A place on the floor under the blade at {@code rel}: {@code across} blocks along the swing, {@code along} along the bearing. */
    private static Vec3 under(GameTestHelper h, BlockPos rel, Direction.Axis axis, double across, double along) {
        BlockPos abs = h.absolutePos(rel);
        Vec3 a = PendulumBladeBlock.across(axis), b = axis == Direction.Axis.Z ? new Vec3(0, 0, 1) : new Vec3(1, 0, 0);
        Vec3 base = new Vec3(abs.getX() + 0.5, h.absolutePos(new BlockPos(0, FLOOR_TOP, 0)).getY(), abs.getZ() + 0.5);
        return base.add(a.scale(across)).add(b.scale(along));
    }

    /** A mob standing still (no AI) at {@code at}, with {@code health} to spare. */
    private static <T extends Mob> T still(GameTestHelper h, EntityType<T> type, Vec3 at, float health) {
        T mob = type.create(h.getLevel());
        if (mob == null) throw new GameTestAssertException("could not make a " + type);
        mob.setNoAi(true);
        mob.setPersistenceRequired();
        mob.moveTo(at.x, at.y, at.z, 0, 0);
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        mob.setHealth(health);
        h.getLevel().addFreshEntity(mob);
        return mob;
    }

    /** A test player who can be hurt at once (a new player is spared for 3 s, and a test player is never ticked). */
    static ServerPlayer vulnerablePlayer(GameTestHelper h) {
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        try {
            Field f = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            f.setAccessible(true);
            f.setInt(player, 0);
        } catch (ReflectiveOperationException e) {
            throw new GameTestAssertException("could not end the test player's spawn protection: " + e);
        }
        return player;
    }

    private static double angleNow(GameTestHelper h, BlockPos rel) {
        return PendulumBladeBlock.angle(h.getLevel().getGameTime(), h.absolutePos(rel));
    }

    private static long passNow(GameTestHelper h, BlockPos rel) {
        return PendulumBladeBlock.pass(h.getLevel().getGameTime(), h.absolutePos(rel));
    }

    private static void expectUntouched(LivingEntity e, String what) {
        if (e.getHealth() < e.getMaxHealth()) throw new GameTestAssertException(what + " was cut: " + e.getHealth() + " of " + e.getMaxHealth());
    }

    /** Notes each health drop of {@code e}: how much and in which pass of the blade at {@code rel}. */
    private static final class Cuts {
        final LivingEntity e;
        final String what;
        final BlockPos rel;
        final List<Float> amounts = new ArrayList<>();
        final List<Long> passes = new ArrayList<>();
        final List<Double> angles = new ArrayList<>();
        float last;

        Cuts(LivingEntity e, String what, BlockPos rel) {
            this.e = e;
            this.what = what;
            this.rel = rel;
            this.last = e.getHealth();
        }

        void tick(GameTestHelper h) {
            float now = e.getHealth();
            if (now < last - 1.0E-4F) {
                amounts.add(last - now);
                passes.add(passNow(h, rel));
                angles.add(angleNow(h, rel));
            }
            last = now;
        }

        /** Exactly one cut of {@code amount} in each pass from the first to the last, and at least {@code atLeast} of them. */
        void expectOnePerPass(float amount, int atLeast) {
            if (amounts.size() < atLeast) throw new GameTestAssertException(what + " was cut " + amounts.size() + " times, not at least " + atLeast);
            for (int i = 0; i < amounts.size(); i++) {
                if (Math.abs(amounts.get(i) - amount) > 1.0E-3F) throw new GameTestAssertException(what + "'s cut " + (i + 1) + " took " + amounts.get(i) + ", not " + amount);
                if (i > 0 && passes.get(i) != passes.get(i - 1) + 1) {
                    throw new GameTestAssertException(what + " was cut in passes " + passes + ": not once in each pass");
                }
            }
        }
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void the_server_angle_follows_the_worlds_clock(GameTestHelper h) {
        // the formula itself, at many places and times, both sides of zero
        BlockPos[] places = {new BlockPos(0, 64, 0), new BlockPos(1, 64, 0), new BlockPos(0, 64, 1), new BlockPos(-5, 30, 7), new BlockPos(1234, -20, -987)};
        Set<Integer> offsets = new HashSet<>();
        for (BlockPos p : places) {
            int offset = PendulumBladeBlock.offset(p);
            if (offset < 0 || offset >= PendulumBladeBlock.PERIOD_TICKS) throw new GameTestAssertException("offset " + offset + " at " + p);
            offsets.add(offset);
            double max = 0;
            for (long t = 5_000_000L; t < 5_000_000L + 120; t++) {
                double expected = 0.75 * Math.sin(2 * Math.PI * (t + offset) / 60.0);
                double a = PendulumBladeBlock.angle(t, p);
                if (Math.abs(a - expected) > 1.0E-9) throw new GameTestAssertException("the angle at " + p + ", time " + t + " is " + a + ", not " + expected);
                if (Math.abs(PendulumBladeBlock.angle(t + 60, p) - a) > 1.0E-9) throw new GameTestAssertException("the swing does not repeat every 60 ticks");
                max = Math.max(max, Math.abs(a));
                // the pass changes only at a turn, and the blade moves one way through a pass
                long pass = PendulumBladeBlock.pass(t, p);
                double step = PendulumBladeBlock.angle(t + 0.5, p) - PendulumBladeBlock.angle(t - 0.5, p);
                if (Math.abs(step) > 1.0E-6 && Math.signum(step) != PendulumBladeBlock.heading(t, p)) throw new GameTestAssertException("the heading at time " + t + " is wrong");
                if (PendulumBladeBlock.pass(t + 1, p) != pass && Math.abs(Math.abs(PendulumBladeBlock.angle(t + 1, p)) - 0.75) > 0.01) {
                    throw new GameTestAssertException("the pass changed away from a turn, at angle " + PendulumBladeBlock.angle(t + 1, p));
                }
            }
            if (max < 0.749 || max > 0.75) throw new GameTestAssertException("the swing reaches " + max + " rad, not 0.75");
        }
        if (offsets.size() < 3) throw new GameTestAssertException("blades at different places swing in step: offsets " + offsets);

        // a real blade: the server's angle each tick is the formula at that game time
        floor(h);
        AABB box = CrumblingTilesGameTests.box(h);
        TrapNearby.watchForTests(box);
        BlockPos rel = new BlockPos(6, BLADE_Y, 6);
        h.setBlock(rel, blade(true, Direction.Axis.Z));
        int[] checked = {0};
        h.onEachTick(() -> {
            PendulumBladeBlockEntity be = entityOf(h, rel);
            long now = h.getLevel().getGameTime();
            if (be.serverAngleTime() != now) return;
            double expected = 0.75 * Math.sin(2 * Math.PI * (now + PendulumBladeBlock.offset(h.absolutePos(rel))) / 60.0);
            if (Math.abs(be.serverAngle() - expected) > 1.0E-9) throw new GameTestAssertException("the server's angle at " + now + " is " + be.serverAngle() + ", not " + expected);
            checked[0]++;
        });
        h.runAtTickTime(80, () -> {
            TrapNearby.unwatchForTests(box);
            if (checked[0] < 60) throw new GameTestAssertException("the server worked the angle out on only " + checked[0] + " ticks");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void a_creature_in_the_arc_is_cut_once_a_pass_for_eight_mobs_too(GameTestHelper h) {
        floor(h);
        AABB box = CrumblingTilesGameTests.box(h);
        TrapNearby.watchForTests(box);
        // a pig under the middle and one halfway out (cut on the way out and on the way back, never at the turn, where the
        // blade swings up over it); a zombie, a hostile mob with a little armour, under a second blade along the corridor
        BlockPos rel = new BlockPos(8, BLADE_Y, 6), second = new BlockPos(8, BLADE_Y, 13);
        h.setBlock(rel, blade(true, Direction.Axis.Z));
        h.setBlock(second, blade(true, Direction.Axis.Z));
        Pig middle = still(h, EntityType.PIG, under(h, rel, Direction.Axis.Z, 0, 0), 200);
        Pig side = still(h, EntityType.PIG, under(h, rel, Direction.Axis.Z, 1.5, 0), 200);
        Zombie zombie = still(h, EntityType.ZOMBIE, under(h, second, Direction.Axis.Z, 0, 0), 200);
        Cuts[] cuts = {new Cuts(middle, "the pig under the middle", rel), new Cuts(side, "the pig to one side", rel), new Cuts(zombie, "the zombie", second)};
        h.onEachTick(() -> {
            for (Cuts c : cuts) c.tick(h);
        });
        h.runAtTickTime(200, () -> {
            TrapNearby.unwatchForTests(box);
            // over 200 ticks (more than six passes) each is cut in every pass, once, for 8 before armour
            cuts[0].expectOnePerPass(PendulumBladeBlock.DAMAGE, 6);
            cuts[1].expectOnePerPass(PendulumBladeBlock.DAMAGE, 6);
            float zombieCut = CombatRules.getDamageAfterAbsorb(PendulumBladeBlock.DAMAGE, zombie.getArmorValue(), (float) zombie.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
            if (zombie.getArmorValue() <= 0 || zombieCut >= PendulumBladeBlock.DAMAGE) throw new GameTestAssertException("the zombie has no armour to count");
            cuts[2].expectOnePerPass(zombieCut, 6);
            // the pig under the middle is cut as the blade sweeps through it, not at a turn
            for (double a : cuts[0].angles) if (Math.abs(a) > 0.55) throw new GameTestAssertException("the middle pig was cut with the blade at " + a + " rad");
            for (LivingEntity e : new LivingEntity[]{middle, side, zombie}) {
                DamageSource last = e.getLastDamageSource();
                if (last == null || !last.is(PendulumBladeBlock.DAMAGE_TYPE)) throw new GameTestAssertException(e + " was last hurt by " + last);
            }
            h.killAllEntities();
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void armour_counts_and_a_player_is_cut_again_only_in_the_next_pass_with_a_light_knockback(GameTestHelper h) {
        floor(h);
        AABB box = CrumblingTilesGameTests.box(h);
        BlockPos rel = new BlockPos(8, BLADE_Y, 6);
        h.setBlock(rel, blade(true, Direction.Axis.Z));
        ServerPlayer bare = vulnerablePlayer(h), armoured = vulnerablePlayer(h);
        armoured.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
        armoured.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        armoured.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
        armoured.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
        // a worn piece adds its armour on the wearer's next tick, and a test player is never ticked: add it as the tick would
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            armoured.getAttributes().addTransientAttributeModifiers(armoured.getItemBySlot(slot).getAttributeModifiers(slot));
        }
        for (ServerPlayer p : new ServerPlayer[]{bare, armoured}) {
            Vec3 at = under(h, rel, Direction.Axis.Z, 0, 0);
            p.setPos(at.x, at.y, at.z);
            p.setDeltaMovement(Vec3.ZERO);
            TrapNearby.addPlayerForTests(p, box);
        }
        float armour = armoured.getArmorValue(), toughness = (float) armoured.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
        float expectedArmoured = CombatRules.getDamageAfterAbsorb(PendulumBladeBlock.DAMAGE, armour, toughness);
        long[] firstPass = {Long.MIN_VALUE};
        int[] heading = {0};
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (bare.getHealth() >= bare.getMaxHealth()) throw new GameTestAssertException("not cut yet");
                })
                .thenExecute(() -> {
                    firstPass[0] = passNow(h, rel);
                    heading[0] = PendulumBladeBlock.heading(h.getLevel().getGameTime(), h.absolutePos(rel));
                    if (Math.abs(bare.getHealth() - (20 - PendulumBladeBlock.DAMAGE)) > 1.0E-3F) throw new GameTestAssertException("the bare player has " + bare.getHealth() + " health after a cut, not 12");
                    if (armour < 20 || expectedArmoured >= PendulumBladeBlock.DAMAGE) throw new GameTestAssertException("the armour was not put on: " + armour);
                    if (Math.abs(armoured.getHealth() - (20 - expectedArmoured)) > 1.0E-3F) {
                        throw new GameTestAssertException("the armoured player has " + armoured.getHealth() + " health, not " + (20 - expectedArmoured));
                    }
                    if (armoured.getItemBySlot(EquipmentSlot.CHEST).getDamageValue() == 0) throw new GameTestAssertException("the armour took no wear");
                    DamageSource last = bare.getLastDamageSource();
                    if (last == null || !last.is(PendulumBladeBlock.DAMAGE_TYPE)) throw new GameTestAssertException("the player was last hurt by " + last);
                    // a light knockback along the swing, the way the blade was going
                    Vec3 push = bare.getDeltaMovement();
                    if (Math.abs(push.z) > 1.0E-6 || Math.signum(push.x) != heading[0] || Math.abs(Math.abs(push.x) - PendulumBladeBlock.KNOCKBACK) > 1.0E-6) {
                        throw new GameTestAssertException("the knockback is " + push + ", not " + PendulumBladeBlock.KNOCKBACK + " along x toward " + heading[0]);
                    }
                    // as if the players had been ticked: vanilla's hurt cooldown is over, so only the blade's own rule holds the next cut back
                    for (ServerPlayer p : new ServerPlayer[]{bare, armoured}) {
                        p.invulnerableTime = 0;
                        p.setDeltaMovement(Vec3.ZERO);
                    }
                })
                .thenExecuteFor(10, () -> {
                    // still the same pass: no second cut however long they stand in the blade
                    if (passNow(h, rel) == firstPass[0] && bare.getHealth() < 20 - PendulumBladeBlock.DAMAGE - 1.0E-3F) throw new GameTestAssertException("cut twice in one pass");
                    bare.invulnerableTime = 0;
                })
                .thenWaitUntil(() -> {
                    bare.invulnerableTime = 0;
                    if (bare.getHealth() > 20 - 2 * PendulumBladeBlock.DAMAGE + 1.0E-3F) throw new GameTestAssertException("not cut again yet");
                })
                .thenExecute(() -> {
                    long pass = passNow(h, rel);
                    if (pass != firstPass[0] + 1) throw new GameTestAssertException("the second cut came in pass " + pass + ", the first in " + firstPass[0]);
                    if (Math.abs(bare.getHealth() - (20 - 2 * PendulumBladeBlock.DAMAGE)) > 1.0E-3F) throw new GameTestAssertException("the second cut left " + bare.getHealth());
                    TrapNearby.removePlayerForTests(bare);
                    TrapNearby.removePlayerForTests(armoured);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void nothing_outside_the_arc_is_cut(GameTestHelper h) {
        floor(h);
        AABB box = CrumblingTilesGameTests.box(h);
        TrapNearby.watchForTests(box);
        BlockPos rel = new BlockPos(8, BLADE_Y, 8);
        Direction.Axis axis = Direction.Axis.X; // the other way round from the other tests
        h.setBlock(rel, blade(true, axis));
        Pig control = still(h, EntityType.PIG, under(h, rel, axis, 0, 0), 200);
        Pig beyond = still(h, EntityType.PIG, under(h, rel, axis, 3.4, 0), 200);
        Pig beyondOther = still(h, EntityType.PIG, under(h, rel, axis, -3.4, 0), 200);
        Pig beside = still(h, EntityType.PIG, under(h, rel, axis, 0, 1.0), 200);
        ServerPlayer player = vulnerablePlayer(h);
        Vec3 at = under(h, rel, axis, 0, -0.45);
        player.setPos(at.x, at.y, at.z);
        TrapNearby.addPlayerForTests(player, box);

        // the blade's reach, over a whole swing: about 2.7 blocks either side, its lowest point 3 and 11/16 below the pivot
        BlockPos abs = h.absolutePos(rel);
        double reach = 0, lowest = Double.MAX_VALUE;
        Vec3 pivot = PendulumBladeBlock.pivot(abs);
        for (int i = 0; i <= 60; i++) {
            for (Vec3 p : PendulumBladeBlock.bladeAt(abs, axis, PendulumBladeBlock.AMPLITUDE * Math.sin(2 * Math.PI * i / 60))) {
                reach = Math.max(reach, Math.abs(p.z - pivot.z));
                lowest = Math.min(lowest, p.y - pivot.y);
                if (Math.abs(p.x - pivot.x) > 1.0E-9) throw new GameTestAssertException("a point of the blade leaves its swing plane: " + p);
            }
        }
        if (reach > 2.75 || reach < 2.5) throw new GameTestAssertException("the blade reaches " + reach + " either side");
        if (lowest > -3.65 || lowest < -3.6875 - 1.0E-6) throw new GameTestAssertException("the blade's lowest point is " + -lowest + " below the pivot, not about 3 and 11/16");

        Cuts controlCuts = new Cuts(control, "the control pig", rel);
        h.onEachTick(() -> {
            controlCuts.tick(h);
            player.invulnerableTime = 0;
        });
        h.runAtTickTime(130, () -> {
            TrapNearby.unwatchForTests(box);
            TrapNearby.removePlayerForTests(player);
            controlCuts.expectOnePerPass(PendulumBladeBlock.DAMAGE, 4);
            expectUntouched(beyond, "a pig past the end of the arc");
            expectUntouched(beyondOther, "a pig past the other end of the arc");
            expectUntouched(beside, "a pig beside the swing, along the bearing");
            // the player stands just clear of the blade: 0.45 off its plane, half a body 0.3 wide
            if (player.getHealth() < player.getMaxHealth()) throw new GameTestAssertException("the player beside the blade was cut");
            h.killAllEntities();
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void an_unarmed_blade_hangs_still_and_cuts_nothing(GameTestHelper h) {
        floor(h);
        AABB box = CrumblingTilesGameTests.box(h);
        TrapNearby.watchForTests(box);
        BlockPos unarmed = new BlockPos(8, BLADE_Y, 4), armed = new BlockPos(8, BLADE_Y, 12);
        h.setBlock(unarmed, blade(false, Direction.Axis.Z));
        h.setBlock(armed, blade(true, Direction.Axis.Z));
        Pig underUnarmed = still(h, EntityType.PIG, under(h, unarmed, Direction.Axis.Z, 0, 0), 200);
        Pig underArmed = still(h, EntityType.PIG, under(h, armed, Direction.Axis.Z, 0, 0), 200);
        h.runAtTickTime(70, () -> {
            TrapNearby.unwatchForTests(box);
            expectUntouched(underUnarmed, "the pig under the unarmed blade");
            if (underArmed.getHealth() >= underArmed.getMaxHealth()) throw new GameTestAssertException("the armed control blade cut nothing");
            PendulumBladeBlockEntity be = entityOf(h, unarmed);
            if (be.serverAngleTime() != -1 || be.cutsMade() != 0 || be.remembered() != 0) throw new GameTestAssertException("the unarmed blade did work");
            h.killAllEntities();
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void with_no_player_within_eight_blocks_it_cuts_nothing(GameTestHelper h) {
        floor(h);
        AABB box = CrumblingTilesGameTests.box(h);
        BlockPos rel = new BlockPos(4, BLADE_Y, 6);
        h.setBlock(rel, blade(true, Direction.Axis.Z));
        Pig pig = still(h, EntityType.PIG, under(h, rel, Direction.Axis.Z, 0, 0), 200);
        // a player 7 along the corridor and 4.5 below the block's middle: 8.3 blocks away, not near
        ServerPlayer player = vulnerablePlayer(h);
        Vec3 far = under(h, rel, Direction.Axis.Z, 0, 7.0);
        player.setPos(far.x, far.y, far.z);
        TrapNearby.addPlayerForTests(player, box);
        h.startSequence()
                .thenExecuteFor(70, () -> {
                    expectUntouched(pig, "the pig with nobody near");
                    if (entityOf(h, rel).serverAngleTime() != -1) throw new GameTestAssertException("the blade worked with nobody near");
                })
                .thenExecute(() -> {
                    // the player steps a block closer, 7.5 blocks away: now the blade cuts
                    Vec3 near = under(h, rel, Direction.Axis.Z, 0, 6.0);
                    player.setPos(near.x, near.y, near.z);
                })
                .thenWaitUntil(() -> {
                    if (pig.getHealth() >= pig.getMaxHealth()) throw new GameTestAssertException("not cut yet");
                })
                .thenExecute(() -> {
                    TrapNearby.removePlayerForTests(player);
                    if (player.getHealth() < player.getMaxHealth()) throw new GameTestAssertException("the player 7.5 blocks away was cut");
                    h.killAllEntities();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY)
    public void its_damage_type_and_death_message_are_its_own_and_bypass_nothing(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        DamageSource source = PendulumBladeBlock.damageSource(level);
        if (!source.is(PendulumBladeBlock.DAMAGE_TYPE)) throw new GameTestAssertException("the blade's damage is " + source.typeHolder());
        DamageType type = source.type();
        if (!type.msgId().equals(BspDungeonsBossesLoot.MODID + ".pendulum_blade")) throw new GameTestAssertException("its message id is " + type.msgId());
        if (type.scaling() != DamageScaling.NEVER) throw new GameTestAssertException("its damage scales with difficulty: " + type.scaling());
        if (source.getEntity() != null || source.getDirectEntity() != null || source.getSourcePosition() != null) throw new GameTestAssertException("it has an attacker or a place");
        List<TagKey<DamageType>> bypass = List.of(DamageTypeTags.BYPASSES_ARMOR, DamageTypeTags.BYPASSES_SHIELD, DamageTypeTags.BYPASSES_INVULNERABILITY,
                DamageTypeTags.BYPASSES_COOLDOWN, DamageTypeTags.BYPASSES_EFFECTS, DamageTypeTags.BYPASSES_RESISTANCE, DamageTypeTags.BYPASSES_ENCHANTMENTS,
                DamageTypeTags.NO_IMPACT, DamageTypeTags.IS_FIRE, DamageTypeTags.IS_PROJECTILE, DamageTypeTags.IS_EXPLOSION, DamageTypeTags.IS_FALL);
        for (TagKey<DamageType> tag : bypass) if (source.is(tag)) throw new GameTestAssertException("its damage is in " + tag.location());

        // a player cut by it: the death message names the blade
        ServerPlayer player = vulnerablePlayer(h);
        Vec3 at = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(5, 2, 5)));
        player.setPos(at.x, at.y, at.z);
        if (!PendulumBladeBlock.cut(level, player, Direction.Axis.Z, 1)) throw new GameTestAssertException("the cut did not take");
        Component message = player.getCombatTracker().getDeathMessage();
        String key = "death.attack." + BspDungeonsBossesLoot.MODID + ".pendulum_blade";
        if (!(message.getContents() instanceof TranslatableContents t) || !t.getKey().equals(key)) throw new GameTestAssertException("the death message is " + message);
        // and the words, from the mod's own language file
        String lang = "/assets/" + BspDungeonsBossesLoot.MODID + "/lang/en_us.json";
        try (InputStream in = PendulumBladeGameTests.class.getResourceAsStream(lang)) {
            if (in == null) throw new GameTestAssertException("no language file at " + lang);
            JsonObject words = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!words.has(key) || !words.get(key).getAsString().equals("%1$s was cut by a Pendulum Blade")) throw new GameTestAssertException("the death message reads " + words.get(key));
            if (!words.has(key + ".player")) throw new GameTestAssertException("no death message for a death while fighting");
        } catch (java.io.IOException e) {
            throw new GameTestAssertException("could not read the language file: " + e);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void the_hit_query_loads_no_chunk(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos far = h.absolutePos(new BlockPos(200_000, BLADE_Y, 0));
        List<ChunkPos> chunks = new ArrayList<>();
        AABB area = PendulumBladeBlock.bounds(PendulumBladeBlock.bladeAt(far, Direction.Axis.Z, 0)).inflate(3, 0, 3);
        for (int cx = Mth.floor(area.minX) >> 4; cx <= Mth.floor(area.maxX) >> 4; cx++) {
            for (int cz = Mth.floor(area.minZ) >> 4; cz <= Mth.floor(area.maxZ) >> 4; cz++) chunks.add(new ChunkPos(cx, cz));
        }
        for (ChunkPos c : chunks) if (level.getChunkSource().hasChunk(c.x, c.z)) throw new GameTestAssertException("chunk " + c + " is loaded before the test");
        for (Direction.Axis axis : new Direction.Axis[]{Direction.Axis.X, Direction.Axis.Z}) {
            for (int i = 0; i < 60; i += 3) {
                double angle = PendulumBladeBlock.AMPLITUDE * Math.sin(2 * Math.PI * i / 60);
                if (!PendulumBladeBlock.touching(level, far, axis, angle).isEmpty()) throw new GameTestAssertException("something was found in unloaded land");
            }
        }
        for (ChunkPos c : chunks) if (level.getChunkSource().hasChunk(c.x, c.z)) throw new GameTestAssertException("the hit query loaded chunk " + c);
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void set_down_from_its_item_it_swings_across_the_players_way(GameTestHelper h) {
        CopyIndex index = CopyIndex.get(h.getLevel());
        DungeonCopy copy = index.register(TrapBaseGameTests.absoluteBox(h, new BlockPos(0, 0, 0), new BlockPos(11, 9, 23)), false, List.of());
        try {
            ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
            player.setYRot(0); // facing south: the corridor runs north and south
            BlockState south = TrapBaseGameTests.setDown(h, player, new ItemStack(TrapBlocks.PENDULUM_BLADE_ITEM.get()), new BlockPos(4, 3, 4));
            player.setYRot(-90); // facing east
            BlockState east = TrapBaseGameTests.setDown(h, player, new ItemStack(TrapBlocks.PENDULUM_BLADE_ITEM.get()), new BlockPos(4, 3, 10));
            BlockState outside = TrapBaseGameTests.setDown(h, player, new ItemStack(TrapBlocks.PENDULUM_BLADE_ITEM.get()), new BlockPos(18, 3, 10));
            if (!south.is(TrapBlocks.PENDULUM_BLADE.get()) || south.getValue(PendulumBladeBlock.AXIS) != Direction.Axis.Z) throw new GameTestAssertException("set down facing south: " + south);
            if (east.getValue(PendulumBladeBlock.AXIS) != Direction.Axis.X) throw new GameTestAssertException("set down facing east: " + east);
            if (!south.getValue(TrapBlock.ARMED) || !east.getValue(TrapBlock.ARMED)) throw new GameTestAssertException("a blade set down inside the copy is unarmed");
            if (outside.getValue(TrapBlock.ARMED)) throw new GameTestAssertException("a blade set down outside every copy is armed");
            if (!(h.getBlockEntity(new BlockPos(4, 3, 4)) instanceof PendulumBladeBlockEntity)) throw new GameTestAssertException("no block entity");
            if (!PendulumBladeBlock.across(Direction.Axis.Z).equals(new Vec3(1, 0, 0))) throw new GameTestAssertException("a blade along z does not swing along x");
        } finally {
            index.remove(copy.id());
        }
        h.succeed();
    }
}
