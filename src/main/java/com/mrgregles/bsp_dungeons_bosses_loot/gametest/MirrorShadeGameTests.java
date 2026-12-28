package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.MirrorShadeBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.MirrorShadeBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.Shade;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapNearby;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageScaling;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeableLeatherItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/**
 * The Mirror Shade (DBL-2e7; Trap Blocks brief, section 5 and its GameTests list): only a held look wakes it; its shade
 * copies the look of the waker's armour and weapon and hits as the weapon would; killing a shade by any means drops no
 * item and no experience; it is gone after its time and after its chunk unloads, and never saved; one shade per mirror,
 * then the rest; an unarmed mirror does nothing; creative and spectator players are left alone; nothing loads a chunk;
 * the two-high mirror gives one item to silk touch.
 *
 * <p>The test players are not in the level's player list and are never ticked: each test hands its players to the traps
 * in its own box ({@link TrapNearby#addPlayerForTests}), and a player's look is set once and held. A new test player
 * refuses all harm for its first 3 s and is never ticked, so a shade's hits on the players looking do nothing unless a
 * test makes a player that can be hurt.
 *
 * <p>Mirrors hang on the template's west side, facing east, with a wall behind them; players stand a few blocks east.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class MirrorShadeGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final int FLOOR_Y = 1, STAND_Y = 2;

    // ---- helpers ------------------------------------------------------------------------------------------------

    private static void floor(GameTestHelper h) {
        for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, FLOOR_Y, z), Blocks.STONE);
    }

    static BlockState mirrorState(Direction facing, DoubleBlockHalf half, boolean armed) {
        return TrapBlocks.MIRROR_SHADE.get().defaultBlockState().setValue(MirrorShadeBlock.FACING, facing)
                .setValue(MirrorShadeBlock.HALF, half).setValue(TrapBlock.ARMED, armed);
    }

    /** Both halves of a mirror, its lower half at {@code rel}, with a stone wall behind it. */
    static MirrorShadeBlockEntity mirror(GameTestHelper h, BlockPos rel, Direction facing, boolean armed) {
        BlockPos wall = rel.relative(facing.getOpposite());
        h.setBlock(wall, Blocks.STONE);
        h.setBlock(wall.above(), Blocks.STONE);
        h.setBlock(rel, mirrorState(facing, DoubleBlockHalf.LOWER, armed));
        h.setBlock(rel.above(), mirrorState(facing, DoubleBlockHalf.UPPER, armed));
        if (!(h.getLevel().getBlockEntity(h.absolutePos(rel)) instanceof MirrorShadeBlockEntity be)) {
            throw new GameTestAssertException("no block entity in the mirror's lower half");
        }
        return be;
    }

    private static Vec3 glass(GameTestHelper h, BlockPos rel, Direction facing) {
        return MirrorShadeBlock.glassCentre(h.absolutePos(rel), facing);
    }

    private static Vec3 abs(GameTestHelper h, double x, double y, double z) {
        BlockPos o = h.absolutePos(BlockPos.ZERO);
        return new Vec3(o.getX() + x, o.getY() + y, o.getZ() + z);
    }

    @javax.annotation.Nullable
    private static Shade shadeOf(GameTestHelper h, MirrorShadeBlockEntity mirror) {
        return mirror.shadeId() != null && h.getLevel().getEntity(mirror.shadeId()) instanceof Shade s ? s : null;
    }

    private static List<Shade> shadesNear(GameTestHelper h, BlockPos rel, double reach) {
        return h.getLevel().getEntitiesOfClass(Shade.class, new AABB(h.absolutePos(rel)).inflate(reach));
    }

    /** The test's players and copies, handed back at the end whether its checks pass or not. */
    private static final class Scene {
        final GameTestHelper h;
        final AABB box;
        final List<ServerPlayer> players = new ArrayList<>();
        final List<DungeonCopy> copies = new ArrayList<>();

        Scene(GameTestHelper h) {
            this.h = h;
            this.box = CrumblingTilesGameTests.box(h);
        }

        /** A player whose feet stand at (x, 2, z) in the template, in {@code mode}. */
        ServerPlayer player(GameType mode, double x, double z) {
            ServerPlayer p = MockPlayers.serverPlayer(h, mode);
            Vec3 at = abs(h, x, STAND_Y, z);
            p.moveTo(at.x, at.y, at.z, 0, 0);
            players.add(p);
            TrapNearby.addPlayerForTests(p, box);
            return p;
        }

        /** A survival player at (x, 2, z) looking straight into the glass of the mirror at {@code mirror}. */
        ServerPlayer looking(double x, double z, BlockPos mirror, Direction facing) {
            ServerPlayer p = player(GameType.SURVIVAL, x, z);
            p.lookAt(EntityAnchorArgument.Anchor.EYES, glass(h, mirror, facing));
            return p;
        }

        DungeonCopy copy(BlockPos relMin, BlockPos relMax) {
            DungeonCopy c = CopyIndex.get(h.getLevel()).register(TrapBaseGameTests.absoluteBox(h, relMin, relMax), false, List.of());
            copies.add(c);
            return c;
        }

        void end() {
            for (ServerPlayer p : players) TrapNearby.removePlayerForTests(p);
            for (DungeonCopy c : copies) CopyIndex.get(h.getLevel()).remove(c.id());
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

    // ---- waking ---------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_held_look_of_three_quarters_of_a_second_wakes_the_mirror(GameTestHelper h) {
        floor(h);
        Scene s = new Scene(h);
        BlockPos at = new BlockPos(1, STAND_Y, 12);
        MirrorShadeBlockEntity mirror = mirror(h, at, Direction.EAST, true);
        ServerPlayer player = s.looking(5.5, 12.5, at, Direction.EAST);
        long[] firstCount = {-1}, woke = {-1};
        h.onEachTick(() -> {
            if (firstCount[0] < 0 && mirror.lookTicks(player.getUUID()) > 0) firstCount[0] = h.getTick();
            if (woke[0] < 0 && mirror.shadeId() != null) woke[0] = h.getTick();
        });
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (woke[0] < 0) throw new GameTestAssertException("the mirror has not woken");
                })
                .thenExecute(() -> s.finish(() -> {
                    long held = woke[0] - firstCount[0] + 1;
                    if (held < MirrorShadeBlock.WAKE_TICKS - 1 || held > MirrorShadeBlock.WAKE_TICKS + 1) {
                        throw new GameTestAssertException("it woke after a look of " + held + " ticks, not " + MirrorShadeBlock.WAKE_TICKS);
                    }
                    Shade shade = shadeOf(h, mirror);
                    if (shade == null) throw new GameTestAssertException("no shade came out");
                    BlockPos front = h.absolutePos(at.east());
                    if (!shade.blockPosition().equals(front)) throw new GameTestAssertException("the shade stands at " + shade.blockPosition() + ", not in front of the mirror at " + front);
                    if (!player.getUUID().equals(shade.waker())) throw new GameTestAssertException("the shade does not know who woke it");
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_glance_a_far_look_a_look_aside_a_look_through_stone_or_from_behind_wakes_nothing(GameTestHelper h) {
        floor(h);
        Scene s = new Scene(h);
        // the control: a held look
        BlockPos control = new BlockPos(1, STAND_Y, 1);
        MirrorShadeBlockEntity controlMirror = mirror(h, control, Direction.EAST, true);
        s.looking(5.5, 1.5, control, Direction.EAST);
        // glances: 10 ticks looking, 5 looking away, over and over
        BlockPos glance = new BlockPos(1, STAND_Y, 5);
        MirrorShadeBlockEntity glanceMirror = mirror(h, glance, Direction.EAST, true);
        ServerPlayer glancer = s.looking(5.5, 5.5, glance, Direction.EAST);
        Vec3 away = abs(h, 12, 3.6, 5.5);
        h.onEachTick(() -> {
            if ((h.getTick() % 15) < 10) glancer.lookAt(EntityAnchorArgument.Anchor.EYES, glass(h, glance, Direction.EAST));
            else glancer.lookAt(EntityAnchorArgument.Anchor.EYES, away);
        });
        // too far: eyes 6.5 blocks from the glass
        BlockPos far = new BlockPos(1, STAND_Y, 9);
        MirrorShadeBlockEntity farMirror = mirror(h, far, Direction.EAST, true);
        ServerPlayer farPlayer = s.looking(7.6, 9.5, far, Direction.EAST);
        double farDist = farPlayer.getEyePosition().distanceTo(glass(h, far, Direction.EAST));
        // a look 25 degrees aside, and walking past along the wall (looking along it)
        BlockPos aside = new BlockPos(1, STAND_Y, 13);
        MirrorShadeBlockEntity asideMirror = mirror(h, aside, Direction.EAST, true);
        ServerPlayer asidePlayer = s.player(GameType.SURVIVAL, 5.5, 13.5);
        Vec3 g = glass(h, aside, Direction.EAST), eye = asidePlayer.getEyePosition();
        double d = eye.distanceTo(g);
        asidePlayer.lookAt(EntityAnchorArgument.Anchor.EYES, g.add(0, 0, d * Math.tan(Math.toRadians(25))));
        BlockPos past = new BlockPos(1, STAND_Y, 17);
        MirrorShadeBlockEntity pastMirror = mirror(h, past, Direction.EAST, true);
        ServerPlayer passer = s.player(GameType.SURVIVAL, 3.5, 17.5);
        passer.lookAt(EntityAnchorArgument.Anchor.EYES, abs(h, 3.5, 3.6, 23.5));
        // stone between
        BlockPos walled = new BlockPos(1, STAND_Y, 21);
        MirrorShadeBlockEntity walledMirror = mirror(h, walled, Direction.EAST, true);
        s.looking(5.5, 21.5, walled, Direction.EAST);
        h.setBlock(new BlockPos(3, STAND_Y, 21), Blocks.STONE);
        h.setBlock(new BlockPos(3, STAND_Y + 1, 21), Blocks.STONE);
        // from behind: a mirror facing west in the middle, a player east of it looking at its back
        BlockPos behind = new BlockPos(14, STAND_Y, 5);
        h.setBlock(behind, mirrorState(Direction.WEST, DoubleBlockHalf.LOWER, true));
        h.setBlock(behind.above(), mirrorState(Direction.WEST, DoubleBlockHalf.UPPER, true));
        MirrorShadeBlockEntity behindMirror = (MirrorShadeBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(behind));
        ServerPlayer behindPlayer = s.player(GameType.SURVIVAL, 18.5, 5.5);
        behindPlayer.lookAt(EntityAnchorArgument.Anchor.EYES, glass(h, behind, Direction.WEST));
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (controlMirror.shadeId() == null) throw new GameTestAssertException("the control mirror has not woken");
                })
                .thenIdle(60)
                .thenExecute(() -> s.finish(() -> {
                    if (farDist <= MirrorShadeBlock.LOOK_REACH) throw new GameTestAssertException("the far player is only " + farDist + " from the glass");
                    record Case(MirrorShadeBlockEntity m, String what) {
                    }
                    for (Case c : List.of(new Case(glanceMirror, "glances of half a second"), new Case(farMirror, "a look from 6.5 blocks"),
                            new Case(asideMirror, "a look 25 degrees aside"), new Case(pastMirror, "walking past along the wall"),
                            new Case(walledMirror, "a look through stone"), new Case(behindMirror, "a look at its back"))) {
                        if (c.m().shadeId() != null || c.m().shadesMade() != 0) throw new GameTestAssertException(c.what() + " woke a mirror");
                    }
                    if (!shadesNear(h, glance, 2).isEmpty() || !shadesNear(h, behind, 2).isEmpty()) throw new GameTestAssertException("a shade stands by a mirror that never woke");
                }))
                .thenSucceed();
    }

    // ---- the copy -------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void the_shade_copies_the_look_of_armour_and_weapon_and_hits_as_the_weapon_would(GameTestHelper h) {
        floor(h);
        Scene s = new Scene(h);
        // a player in mixed armour with an enchanted diamond sword; one bare-handed; one with a netherite axe; one with a stick
        BlockPos[] at = {new BlockPos(1, STAND_Y, 2), new BlockPos(1, STAND_Y, 8), new BlockPos(1, STAND_Y, 14), new BlockPos(1, STAND_Y, 20)};
        MirrorShadeBlockEntity[] mirrors = new MirrorShadeBlockEntity[4];
        ServerPlayer[] players = new ServerPlayer[4];
        for (int i = 0; i < 4; i++) {
            mirrors[i] = mirror(h, at[i], Direction.EAST, true);
            players[i] = s.looking(5.5, at[i].getZ() + 0.5, at[i], Direction.EAST);
        }
        ItemStack leggings = new ItemStack(Items.LEATHER_LEGGINGS);
        ((DyeableLeatherItem) Items.LEATHER_LEGGINGS).setColor(leggings, 0x335577);
        ItemStack chest = TrapBaseGameTests.tool(Items.DIAMOND_CHESTPLATE, Enchantments.ALL_DAMAGE_PROTECTION, 4);
        ItemStack sword = TrapBaseGameTests.tool(Items.DIAMOND_SWORD, Enchantments.SHARPNESS, 5);
        players[0].setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        players[0].setItemSlot(EquipmentSlot.CHEST, chest);
        players[0].setItemSlot(EquipmentSlot.LEGS, leggings);
        players[0].setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.GOLDEN_BOOTS));
        players[0].setItemInHand(InteractionHand.MAIN_HAND, sword);
        players[0].setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        players[2].setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_AXE));
        players[3].setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK, 5));
        double[] expected = {7.0, Shade.BARE_HANDED, 10.0, Shade.BARE_HANDED};
        h.startSequence()
                .thenWaitUntil(() -> {
                    for (MirrorShadeBlockEntity m : mirrors) if (shadeOf(h, m) == null) throw new GameTestAssertException("a mirror has not woken");
                })
                .thenExecute(() -> s.finish(() -> {
                    Shade[] shades = new Shade[4];
                    for (int i = 0; i < 4; i++) {
                        shades[i] = shadeOf(h, mirrors[i]);
                        shades[i].setNoAi(true);
                    }
                    // the look: single copies of each piece, the same item and data, not the player's own stacks
                    Shade first = shades[0];
                    for (EquipmentSlot slot : Shade.SHOWN) {
                        ItemStack own = players[0].getItemBySlot(slot), copy = first.shown(slot);
                        if (!ItemStack.isSameItemSameTags(own, copy) || copy.getCount() != 1) throw new GameTestAssertException("the shade shows " + copy + " for " + own + " in " + slot);
                        if (copy == own) throw new GameTestAssertException("the shade shows the player's own stack in " + slot);
                    }
                    if (!first.shown(EquipmentSlot.OFFHAND).isEmpty()) throw new GameTestAssertException("the off hand is shown");
                    if (!first.shown(EquipmentSlot.CHEST).isEnchanted() || first.shown(EquipmentSlot.LEGS).getTag() == null) throw new GameTestAssertException("the enchantment or the dye was not copied");
                    for (EquipmentSlot slot : Shade.SHOWN) if (!shades[1].shown(slot).isEmpty()) throw new GameTestAssertException("the bare player's shade shows " + shades[1].shown(slot));
                    if (shades[3].shown(EquipmentSlot.MAINHAND).getCount() != 1) throw new GameTestAssertException("the stick was copied as " + shades[3].shown(EquipmentSlot.MAINHAND));
                    // the copies are never its equipment: on the server every slot is empty, and nothing can be put there
                    for (Shade shade : shades) {
                        for (EquipmentSlot slot : EquipmentSlot.values()) {
                            if (!shade.getItemBySlot(slot).isEmpty()) throw new GameTestAssertException("the shade holds " + shade.getItemBySlot(slot) + " in " + slot);
                        }
                    }
                    first.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
                    if (!first.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) throw new GameTestAssertException("an item was put in the shade's equipment");
                    // the players keep their own gear
                    if (!players[0].getMainHandItem().is(Items.DIAMOND_SWORD) || players[3].getMainHandItem().getCount() != 5) throw new GameTestAssertException("a player's gear was taken");
                    // health, armour, and the hit
                    for (int i = 0; i < 4; i++) {
                        Shade shade = shades[i];
                        if (shade.getMaxHealth() != Shade.HEALTH || shade.getHealth() != Shade.HEALTH) throw new GameTestAssertException("a shade has " + shade.getHealth() + "/" + shade.getMaxHealth() + " health");
                        if (shade.getArmorValue() != 0) throw new GameTestAssertException("a shade has armour " + shade.getArmorValue());
                        double dmg = shade.getAttributeValue(Attributes.ATTACK_DAMAGE);
                        if (Math.abs(dmg - expected[i]) > 1.0E-6) throw new GameTestAssertException("shade " + i + " hits for " + dmg + ", not " + expected[i]);
                        Pig pig = EntityType.PIG.create(h.getLevel());
                        pig.setNoAi(true);
                        Vec3 p = abs(h, 10.5, STAND_Y, at[i].getZ() + 0.5);
                        pig.moveTo(p.x, p.y, p.z, 0, 0);
                        pig.getAttribute(Attributes.MAX_HEALTH).setBaseValue(40);
                        pig.setHealth(40);
                        h.getLevel().addFreshEntity(pig);
                        if (!shade.doHurtTarget(pig)) throw new GameTestAssertException("shade " + i + "'s hit did not take");
                        if (Math.abs((40 - pig.getHealth()) - expected[i]) > 1.0E-4) throw new GameTestAssertException("shade " + i + " took " + (40 - pig.getHealth()) + " from a pig, not " + expected[i]);
                        if (!pig.getLastDamageSource().is(Shade.DAMAGE_TYPE) || pig.getLastDamageSource().getEntity() != shade) throw new GameTestAssertException("the hit was not the shade's own");
                    }
                    // on a player who can be hurt: the sword's 7, Sharpness adding nothing, no difficulty scaling
                    ServerPlayer target = PendulumBladeGameTests.vulnerablePlayer(h);
                    Vec3 t = abs(h, 3.5, STAND_Y, 2.5);
                    target.setPos(t.x, t.y, t.z);
                    if (!first.doHurtTarget(target)) throw new GameTestAssertException("the shade's hit on a player did not take");
                    if (Math.abs(target.getHealth() - (20 - 7)) > 1.0E-4) throw new GameTestAssertException("the player has " + target.getHealth() + " health after the hit, not 13");
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY)
    public void the_shades_damage_type_counts_armour_and_shields_and_has_its_death_message(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Shade shade = TrapBlocks.SHADE.get().create(level);
        Vec3 at = abs(h, 5.5, STAND_Y, 5.5);
        shade.moveTo(at.x, at.y, at.z, 0, 0);
        DamageSource source = shade.damageSource();
        DamageType type = source.type();
        if (!source.is(Shade.DAMAGE_TYPE)) throw new GameTestAssertException("the shade's damage is " + source.typeHolder());
        if (!type.msgId().equals(BspDungeonsBossesLoot.MODID + ".shade")) throw new GameTestAssertException("its message id is " + type.msgId());
        if (type.scaling() != DamageScaling.NEVER) throw new GameTestAssertException("its damage scales with difficulty: " + type.scaling());
        if (source.getEntity() != shade || source.getDirectEntity() != shade || source.getSourcePosition() == null) throw new GameTestAssertException("it does not come from the shade");
        if (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR) || source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_SHIELD)) throw new GameTestAssertException("it bypasses armour or shields");
        String key = "death.attack." + BspDungeonsBossesLoot.MODID + ".shade";
        String lang = "/assets/" + BspDungeonsBossesLoot.MODID + "/lang/en_us.json";
        try (InputStream in = MirrorShadeGameTests.class.getResourceAsStream(lang)) {
            if (in == null) throw new GameTestAssertException("no language file at " + lang);
            JsonObject words = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!words.has(key) || !words.has(key + ".player")) throw new GameTestAssertException("no death message for the shade");
            if (!words.has("entity." + BspDungeonsBossesLoot.MODID + ".shade")) throw new GameTestAssertException("the shade has no name");
        } catch (java.io.IOException e) {
            throw new GameTestAssertException("could not read the language file: " + e);
        }
        h.succeed();
    }

    // ---- it drops nothing at all ----------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void killing_a_shade_by_any_means_drops_no_item_and_no_experience(GameTestHelper h) {
        floor(h);
        Scene s = new Scene(h);
        ServerLevel level = h.getLevel();
        // the richest look: full enchanted netherite and an enchanted sword
        ServerPlayer rich = s.player(GameType.SURVIVAL, 20.5, 20.5);
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack piece = new ItemStack(switch (slot) {
                case HEAD -> Items.NETHERITE_HELMET;
                case CHEST -> Items.NETHERITE_CHESTPLATE;
                case LEGS -> Items.NETHERITE_LEGGINGS;
                default -> Items.NETHERITE_BOOTS;
            });
            piece.enchant(Enchantments.ALL_DAMAGE_PROTECTION, 4);
            rich.setItemSlot(slot, piece);
        }
        rich.setItemInHand(InteractionHand.MAIN_HAND, TrapBaseGameTests.tool(Items.NETHERITE_SWORD, Enchantments.MOB_LOOTING, 3));
        ServerPlayer killer = s.player(GameType.SURVIVAL, 20.5, 2.5);
        killer.setItemInHand(InteractionHand.MAIN_HAND, TrapBaseGameTests.tool(Items.NETHERITE_SWORD, Enchantments.MOB_LOOTING, 3));
        LivingEntity wither = EntityType.WITHER.create(level);
        LivingEntity zombie = EntityType.ZOMBIE.create(level);
        record Kill(String how, java.util.function.Function<Shade, DamageSource> source) {
        }
        List<Kill> kills = List.of(
                new Kill("a player's sword", sh -> level.damageSources().playerAttack(killer)),
                new Kill("a fake player (a machine)", sh -> level.damageSources().playerAttack(FakePlayerFactory.getMinecraft(level))),
                new Kill("lava", sh -> level.damageSources().lava()),
                new Kill("fire", sh -> level.damageSources().inFire()),
                new Kill("a fall", sh -> level.damageSources().fall()),
                new Kill("a wither", sh -> level.damageSources().mobAttack(wither)),
                new Kill("a zombie", sh -> level.damageSources().mobAttack(zombie)),
                new Kill("/kill", null));
        List<Shade> shades = new ArrayList<>();
        List<BlockPos> spots = new ArrayList<>();
        for (int i = 0; i < kills.size(); i++) {
            BlockPos spot = new BlockPos(3 + (i % 4) * 4, STAND_Y, 4 + (i / 4) * 8);
            Shade shade = Shade.fromMirror(level, h.absolutePos(spot.west()), Direction.EAST, rich, Vec3.atBottomCenterOf(h.absolutePos(spot)));
            if (shade == null || !level.addFreshEntity(shade)) throw new GameTestAssertException("a shade could not be made");
            shade.setNoAi(true);
            shades.add(shade);
            spots.add(spot);
        }
        // a live shade by a dropped diamond never picks it up
        BlockPos itemSpot = new BlockPos(20, STAND_Y, 20);
        Shade picker = Shade.fromMirror(level, h.absolutePos(itemSpot.west()), Direction.EAST, rich, Vec3.atBottomCenterOf(h.absolutePos(itemSpot)));
        level.addFreshEntity(picker);
        ItemEntity diamond = new ItemEntity(level, picker.getX(), picker.getY(), picker.getZ(), new ItemStack(Items.DIAMOND_SWORD));
        level.addFreshEntity(diamond);
        h.startSequence()
                .thenExecute(() -> {
                    for (int i = 0; i < kills.size(); i++) {
                        Shade shade = shades.get(i);
                        Kill k = kills.get(i);
                        if (k.source() == null) shade.kill();
                        else shade.hurt(k.source().apply(shade), 1000);
                        if (shade.isAlive()) throw new GameTestAssertException(k.how() + " did not kill the shade");
                    }
                })
                .thenIdle(40)
                .thenExecute(() -> s.finish(() -> {
                    for (int i = 0; i < kills.size(); i++) {
                        AABB near = new AABB(h.absolutePos(spots.get(i))).inflate(2.5);
                        // a pig burnt in a neighbouring test (the flame vents) can drop its pork here; a shade never could
                        List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, near,
                                e -> !e.getItem().is(Items.PORKCHOP) && !e.getItem().is(Items.COOKED_PORKCHOP));
                        if (!items.isEmpty()) throw new GameTestAssertException("a shade killed by " + kills.get(i).how() + " dropped " + items.get(0).getItem());
                        if (!level.getEntitiesOfClass(ExperienceOrb.class, near).isEmpty()) throw new GameTestAssertException("a shade killed by " + kills.get(i).how() + " dropped experience");
                        for (BlockPos p : BlockPos.betweenClosed(spots.get(i).offset(-1, -1, -1), spots.get(i).offset(1, 1, 1))) {
                            if (h.getBlockState(p).is(Blocks.WITHER_ROSE)) throw new GameTestAssertException("a shade killed by " + kills.get(i).how() + " left a wither rose");
                        }
                        if (!shades.get(i).isRemoved()) throw new GameTestAssertException("a dead shade is still in the level");
                    }
                    // the diamond sword lies where it fell, and the shade holds nothing
                    if (!diamond.isAlive() || diamond.getItem().getCount() != 1) throw new GameTestAssertException("the shade picked the sword up");
                    for (EquipmentSlot slot : EquipmentSlot.values()) if (!picker.getItemBySlot(slot).isEmpty()) throw new GameTestAssertException("the shade holds " + picker.getItemBySlot(slot));
                    if (picker.canPickUpLoot()) throw new GameTestAssertException("the shade can pick items up");
                    // no loot table; and if anything fires the drop and experience events for a shade, they give nothing
                    if (!picker.getLootTable().equals(BuiltInLootTables.EMPTY)) throw new GameTestAssertException("the shade has a loot table: " + picker.getLootTable());
                    List<ItemEntity> drops = new ArrayList<>(List.of(new ItemEntity(level, picker.getX(), picker.getY(), picker.getZ(), new ItemStack(Items.NETHERITE_HELMET))));
                    if (!ForgeHooks.onLivingDrops(picker, level.damageSources().playerAttack(killer), drops, 3, true) || !drops.isEmpty()) throw new GameTestAssertException("a drop event for a shade went through");
                    int xp = ForgeEventFactory.getExperienceDrop(picker, killer, 10);
                    if (xp != 0) throw new GameTestAssertException("an experience event for a shade gave " + xp);
                    if (picker.getExperienceReward() != 0) throw new GameTestAssertException("the shade is worth experience");
                }))
                .thenSucceed();
    }

    // ---- it fades, and is never kept ------------------------------------------------------------------------------

    /** The fade test's run, in ticks: its own ticket lapses a little after it, should the run time out. */
    private static final int FADE_RUN_TICKS = 1400;

    /**
     * The fade test's own ticket (D447): it keeps the mirror's chunk and the shade's chunk loaded and their creatures
     * ticking for the run, whatever the batch round them does, so the shade's chunk never stops being tracked mid-run
     * (which would mark the shade lost and fade it early). Never saved; dropped at the end of the run, pass or fail, and
     * lapses by itself if the run times out.
     */
    private static final TicketType<ChunkPos> FADE_HOLD = TicketType.create(BspDungeonsBossesLoot.MODID + "_test_fade_hold", java.util.Comparator.comparingLong(ChunkPos::toLong), FADE_RUN_TICKS + 100);

    /** Holds {@code pos} with the fade test's ticket (radius 2: the chunk's creatures tick), once. */
    private static void fadeHold(ServerLevel level, java.util.Set<ChunkPos> held, ChunkPos pos) {
        if (!held.add(pos)) return;
        level.getChunkSource().addRegionTicket(FADE_HOLD, pos, 2, pos);
    }

    private static void fadeRelease(ServerLevel level, java.util.Set<ChunkPos> held) {
        for (ChunkPos pos : held) level.getChunkSource().removeRegionTicket(FADE_HOLD, pos, 2, pos);
        held.clear();
    }

    @GameTest(template = EMPTY, timeoutTicks = FADE_RUN_TICKS)
    public void a_shade_fades_after_a_minute_and_the_mirror_rests(GameTestHelper h) {
        floor(h);
        Scene s = new Scene(h);
        BlockPos at = new BlockPos(1, STAND_Y, 12);
        MirrorShadeBlockEntity mirror = mirror(h, at, Direction.EAST, true);
        // the test's own chunks are held for its run, so its place in the batch does not matter (D447)
        java.util.Set<ChunkPos> held = new java.util.HashSet<>();
        fadeHold(level(h), held, new ChunkPos(h.absolutePos(at)));
        s.looking(5.5, 12.5, at, Direction.EAST);
        Shade[] shade = new Shade[1];
        long[] born = new long[1], gone = {-1};
        h.onEachTick(() -> {
            if (shade[0] == null && shadeOf(h, mirror) != null) {
                shade[0] = shadeOf(h, mirror);
                shade[0].setNoAi(true);
                born[0] = h.getTick();
                fadeHold(level(h), held, shade[0].chunkPosition());
            }
            if (shade[0] != null && gone[0] < 0 && shade[0].isRemoved()) gone[0] = h.getTick();
        });
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (shade[0] == null) throw new GameTestAssertException("no shade yet");
                })
                .thenWaitUntil(() -> {
                    if (gone[0] < 0) throw new GameTestAssertException("the shade is still here");
                })
                .thenIdle(2)
                .thenExecute(() -> s.finish(() -> {
                    fadeRelease(level(h), held);
                    long lived = gone[0] - born[0];
                    if (Math.abs(lived - Shade.LIFE_TICKS) > 2) throw new GameTestAssertException("the shade lived " + lived + " ticks, not " + Shade.LIFE_TICKS);
                    if (!level(h).getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(at)).inflate(3)).isEmpty()) throw new GameTestAssertException("the faded shade left an item");
                    if (mirror.shadeId() != null) throw new GameTestAssertException("the mirror still counts its shade");
                    long restEnds = mirror.restUntil() - level(h).getGameTime();
                    if (restEnds < MirrorShadeBlock.REST_TICKS - 5 || restEnds > MirrorShadeBlock.REST_TICKS) throw new GameTestAssertException("the rest ends in " + restEnds + " ticks, not about " + MirrorShadeBlock.REST_TICKS);
                }))
                .thenSucceed();
    }

    private static ServerLevel level(GameTestHelper h) {
        return h.getLevel();
    }

    /**
     * A ticket of the test's own that keeps a chunk loaded and ticking while held, and is never saved. (A forced chunk is
     * saved with the level, and the test server does not ticket forced chunks it loads at its next start, so a run that
     * left the forced list changed would leave the next run's test areas loaded but never ticking.)
     */
    private static final TicketType<ChunkPos> HOLD = TicketType.create(BspDungeonsBossesLoot.MODID + "_test_hold", java.util.Comparator.comparingLong(ChunkPos::toLong));

    private static void holdChunk(ServerLevel level, ChunkPos pos, boolean hold) {
        if (hold) {
            level.getChunkSource().addRegionTicket(HOLD, pos, 2, pos);
            level.getChunk(pos.x, pos.z); // the test loads (and if need be makes) it now, as a forced chunk would be
        } else level.getChunkSource().removeRegionTicket(HOLD, pos, 2, pos);
    }

    // D590: a long timeout, since the far chunk's creatures load off the server thread: a server catching up after a heavy
    // batch runs its ticks back to back and would spend a short one before they come
    @GameTest(template = EMPTY, batch = "dbl_shade_unload", timeoutTicks = 4800)
    public void a_shade_is_never_saved_and_is_gone_for_good_when_its_chunk_unloads(GameTestHelper h) {
        floor(h);
        Scene s = new Scene(h);
        ServerLevel level = h.getLevel();
        BlockPos at = new BlockPos(1, STAND_Y, 12);
        MirrorShadeBlockEntity mirror = mirror(h, at, Direction.EAST, true);
        s.looking(5.5, 12.5, at, Direction.EAST);
        // a chunk far to the west (its own batch: nothing runs beside it), loaded by this test alone: clear of the spawn's land
        // and the test grid's wherever the grid puts the test (D590, DungeonStructureGameTests.westOfTheTests)
        BlockPos farPos = DungeonStructureGameTests.westOfTheTests(h, new BlockPos(5, 60, 5), 560);
        ChunkPos far = new ChunkPos(farPos);
        if (level.hasChunk(far.x, far.z)) throw new GameTestAssertException("the far chunk was already loaded; the test proves nothing");
        Shade[] shade = new Shade[1];
        java.util.UUID[] id = new java.util.UUID[1];
        h.startSequence()
                .thenWaitUntil(() -> {
                    shade[0] = shadeOf(h, mirror);
                    if (shade[0] == null) throw new GameTestAssertException("no shade yet");
                })
                .thenExecute(() -> {
                    Shade sh = shade[0];
                    id[0] = sh.getUUID();
                    if (sh.shouldBeSaved()) throw new GameTestAssertException("the shade would be saved");
                    if (sh.save(new CompoundTag()) || sh.saveAsPassenger(new CompoundTag())) throw new GameTestAssertException("the shade wrote itself to a tag");
                    if (sh.getType().canSerialize()) throw new GameTestAssertException("the shade's type can be saved");
                    // a shade that a mirror did not make (a mob-catching item, a spawner, a command, saved data) never joins
                    Shade stray = TrapBlocks.SHADE.get().create(level);
                    Vec3 p = abs(h, 12.5, STAND_Y, 12.5);
                    stray.moveTo(p.x, p.y, p.z, 0, 0);
                    if (level.addFreshEntity(stray) || !shadesNear(h, new BlockPos(12, STAND_Y, 12), 2).isEmpty()) throw new GameTestAssertException("a shade no mirror made joined the level");
                    // load the far chunk for a moment
                    holdChunk(level, far, true);
                })
                .thenWaitUntil(() -> {
                    if (!level.areEntitiesLoaded(far.toLong())) throw new GameTestAssertException("the far chunk is not loaded yet");
                })
                .thenExecute(() -> {
                    // carry the shade there, then let that chunk go
                    Shade sh = shade[0];
                    sh.setNoAi(true);
                    sh.setNoGravity(true);
                    sh.teleportTo(farPos.getX() + 0.5, farPos.getY(), farPos.getZ() + 0.5);
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    if (level.getEntity(id[0]) == null) throw new GameTestAssertException("the shade is gone before its chunk unloads");
                    holdChunk(level, far, false);
                })
                .thenWaitUntil(() -> {
                    if (level.getEntity(id[0]) != null || level.hasChunk(far.x, far.z)) throw new GameTestAssertException("the far chunk has not unloaded yet");
                })
                .thenWaitUntil(() -> {
                    if (mirror.shadeId() != null) throw new GameTestAssertException("the mirror still counts its shade");
                })
                .thenExecute(() -> {
                    if (mirror.restUntil() <= level.getGameTime()) throw new GameTestAssertException("the mirror is not resting after its shade unloaded");
                    // load the chunk again: no shade comes back
                    holdChunk(level, far, true);
                })
                .thenWaitUntil(() -> {
                    if (!level.areEntitiesLoaded(far.toLong())) throw new GameTestAssertException("the far chunk's entities are not loaded yet");
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    try {
                        s.finish(() -> {
                            if (level.getEntity(id[0]) != null) throw new GameTestAssertException("the shade came back with its chunk");
                            AABB chunkBox = new AABB(far.getMinBlockX(), level.getMinBuildHeight(), far.getMinBlockZ(), far.getMaxBlockX() + 1, level.getMaxBuildHeight(), far.getMaxBlockZ() + 1);
                            if (!level.getEntitiesOfClass(Shade.class, chunkBox).isEmpty()) throw new GameTestAssertException("a shade is in the reloaded chunk");
                            if (!level.getEntitiesOfClass(ItemEntity.class, chunkBox).isEmpty()) throw new GameTestAssertException("an item is in the reloaded chunk");
                        });
                    } finally {
                        holdChunk(level, far, false);
                    }
                })
                .thenSucceed();
    }

    // ---- one shade per mirror, then the rest -----------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void one_shade_per_mirror_then_it_rests_before_it_wakes_again(GameTestHelper h) {
        floor(h);
        Scene s = new Scene(h);
        BlockPos at = new BlockPos(1, STAND_Y, 12);
        MirrorShadeBlockEntity mirror = mirror(h, at, Direction.EAST, true);
        s.looking(5.5, 12.5, at, Direction.EAST);
        long[] killedAt = {-1};
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (shadeOf(h, mirror) == null) throw new GameTestAssertException("no shade yet");
                })
                .thenExecute(() -> shadeOf(h, mirror).setNoAi(true))
                .thenIdle(3 * MirrorShadeBlock.WAKE_TICKS)
                .thenExecute(() -> {
                    // the look held all along: still one shade
                    if (mirror.shadesMade() != 1 || shadesNear(h, at, 4).size() != 1) throw new GameTestAssertException("a held look let out " + mirror.shadesMade() + " shades");
                    CompoundTag sent = mirror.getUpdateTag();
                    if (!sent.getBoolean("shade_lives") || sent.hasUUID("shade")) throw new GameTestAssertException("the clients are told " + sent);
                    shadeOf(h, mirror).kill();
                    killedAt[0] = level(h).getGameTime();
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    if (mirror.shadeId() != null) throw new GameTestAssertException("the mirror still counts its dead shade");
                    long rest = mirror.restUntil() - killedAt[0];
                    if (rest < MirrorShadeBlock.REST_TICKS || rest > MirrorShadeBlock.REST_TICKS + 2) throw new GameTestAssertException("the rest ends " + rest + " ticks after the death, not " + MirrorShadeBlock.REST_TICKS);
                    if (mirror.getUpdateTag().getBoolean("shade_lives") || mirror.getUpdateTag().getLong("rest_until") != mirror.restUntil()) throw new GameTestAssertException("the clients are not told of the rest");
                })
                .thenIdle(3 * MirrorShadeBlock.WAKE_TICKS)
                .thenExecute(() -> {
                    // looking all through the rest wakes nothing
                    if (mirror.shadesMade() != 1 || !shadesNear(h, at, 4).isEmpty()) throw new GameTestAssertException("the mirror woke while resting");
                    // the rest ends: the held look wakes it again
                    mirror.restUntilForTests(level(h).getGameTime() + 5);
                })
                .thenWaitUntil(() -> {
                    if (mirror.shadesMade() != 2) throw new GameTestAssertException("the mirror has not woken again after its rest");
                })
                .thenExecute(() -> s.finish(() -> {
                    if (shadesNear(h, at, 4).size() != 1) throw new GameTestAssertException("not one shade after the second wake");
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void an_unarmed_mirror_does_nothing(GameTestHelper h) {
        floor(h);
        Scene s = new Scene(h);
        BlockPos armed = new BlockPos(1, STAND_Y, 4), unarmed = new BlockPos(1, STAND_Y, 16);
        MirrorShadeBlockEntity control = mirror(h, armed, Direction.EAST, true);
        MirrorShadeBlockEntity inert = mirror(h, unarmed, Direction.EAST, false);
        s.looking(5.5, 4.5, armed, Direction.EAST);
        ServerPlayer looker = s.looking(5.5, 16.5, unarmed, Direction.EAST);
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (control.shadeId() == null) throw new GameTestAssertException("the armed control has not woken");
                })
                .thenIdle(40)
                .thenExecute(() -> s.finish(() -> {
                    if (inert.shadesMade() != 0 || inert.shadeId() != null || !shadesNear(h, unarmed, 3).isEmpty()) throw new GameTestAssertException("an unarmed mirror let out a shade");
                    if (inert.lookTicks(looker.getUUID()) != 0) throw new GameTestAssertException("an unarmed mirror counts looks");
                }))
                .thenSucceed();
    }

    // ---- who it leaves alone, and whom it hunts -------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void creative_and_spectator_players_never_wake_it_and_are_never_hunted(GameTestHelper h) {
        floor(h);
        Scene s = new Scene(h);
        BlockPos control = new BlockPos(1, STAND_Y, 2), creativeAt = new BlockPos(1, STAND_Y, 8), spectatorAt = new BlockPos(1, STAND_Y, 14);
        MirrorShadeBlockEntity controlMirror = mirror(h, control, Direction.EAST, true);
        MirrorShadeBlockEntity creativeMirror = mirror(h, creativeAt, Direction.EAST, true);
        MirrorShadeBlockEntity spectatorMirror = mirror(h, spectatorAt, Direction.EAST, true);
        s.looking(5.5, 2.5, control, Direction.EAST);
        ServerPlayer creative = s.player(GameType.CREATIVE, 5.5, 8.5);
        creative.lookAt(EntityAnchorArgument.Anchor.EYES, glass(h, creativeAt, Direction.EAST));
        ServerPlayer spectator = s.player(GameType.SPECTATOR, 5.5, 14.5);
        spectator.lookAt(EntityAnchorArgument.Anchor.EYES, glass(h, spectatorAt, Direction.EAST));
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (shadeOf(h, controlMirror) == null) throw new GameTestAssertException("the control has not woken");
                })
                .thenIdle(40)
                .thenExecute(() -> s.finish(() -> {
                    if (creativeMirror.shadesMade() != 0) throw new GameTestAssertException("a creative player woke a mirror");
                    if (spectatorMirror.shadesMade() != 0) throw new GameTestAssertException("a spectator woke a mirror");
                    Shade shade = shadeOf(h, controlMirror);
                    shade.setTarget(creative);
                    if (shade.getTarget() != null) throw new GameTestAssertException("the shade took a creative player as its target");
                    shade.setTarget(spectator);
                    if (shade.getTarget() != null) throw new GameTestAssertException("the shade took a spectator as its target");
                    if (shade.canAttack(creative) || shade.canAttack(spectator)) throw new GameTestAssertException("the shade can attack a creative player or a spectator");
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void the_shade_hunts_its_waker_then_the_nearest_player_in_the_copy(GameTestHelper h) {
        floor(h);
        Scene s = new Scene(h);
        ServerLevel level = h.getLevel();
        // the copy is the west half of the template; the mirror hangs in it
        s.copy(new BlockPos(0, 0, 0), new BlockPos(11, 9, 23));
        BlockPos mirrorAt = new BlockPos(1, STAND_Y, 12);
        ServerPlayer waker = s.player(GameType.SURVIVAL, 9.5, 20.5);
        ServerPlayer other = s.player(GameType.SURVIVAL, 6.5, 12.5);
        ServerPlayer creative = s.player(GameType.CREATIVE, 3.5, 12.5);
        ServerPlayer spectator = s.player(GameType.SPECTATOR, 3.5, 13.5);
        ServerPlayer outsider = s.player(GameType.SURVIVAL, 13.5, 12.5);
        Shade shade = Shade.fromMirror(level, h.absolutePos(mirrorAt), Direction.EAST, waker, Vec3.atBottomCenterOf(h.absolutePos(mirrorAt.east())));
        if (shade == null || !level.addFreshEntity(shade)) throw new GameTestAssertException("no shade");
        shade.setNoAi(true);
        h.startSequence()
                .thenIdle(Shade.HUNT_TICKS + 2)
                .thenExecute(() -> {
                    if (shade.getTarget() != waker) throw new GameTestAssertException("the shade hunts " + shade.getTarget() + ", not its waker");
                    // the waker leaves the copy: the nearest player in it, never the creative player, the spectator or the outsider
                    Vec3 out = abs(h, 16.5, STAND_Y, 20.5);
                    waker.moveTo(out.x, out.y, out.z);
                    if (shade.chooseTarget() != other) throw new GameTestAssertException("with its waker gone it hunts " + shade.chooseTarget() + ", not the nearest player in the copy");
                })
                .thenIdle(Shade.HUNT_TICKS + 2)
                .thenExecute(() -> {
                    if (shade.getTarget() != other) throw new GameTestAssertException("the shade did not turn to the nearest player");
                    // the waker comes back: it hunts them again
                    Vec3 back = abs(h, 9.5, STAND_Y, 20.5);
                    waker.moveTo(back.x, back.y, back.z);
                    if (shade.chooseTarget() != waker) throw new GameTestAssertException("the shade did not go back to its waker");
                    // nobody left but the creative player, the spectator and the outsider: it hunts nobody
                    Vec3 out = abs(h, 16.5, STAND_Y, 20.5);
                    waker.moveTo(out.x, out.y, out.z);
                    other.setHealth(0);
                    if (shade.chooseTarget() != null) throw new GameTestAssertException("the shade hunts " + shade.chooseTarget() + " with nobody it may hunt in the copy");
                })
                .thenExecute(s::end)
                .thenSucceed();
    }

    // ---- no chunk is loaded ----------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, batch = "dbl_shade_far")
    public void the_look_the_shades_spot_and_the_hunt_load_no_chunk(GameTestHelper h) {
        Scene s = new Scene(h);
        ServerLevel level = h.getLevel();
        // a mirror's place far to the west (its own batch: nothing runs beside it), in land that is not loaded (D590)
        BlockPos far = DungeonStructureGameTests.westOfTheTests(h, new BlockPos(5, STAND_Y, 5), 470);
        int cx = far.getX() >> 4, cz = far.getZ() >> 4;
        IntFunction<Boolean> loaded = dx -> level.hasChunk(cx + dx, cz);
        if (loaded.apply(0) || loaded.apply(1)) throw new GameTestAssertException("the far chunk was already loaded; the test proves nothing");
        ServerPlayer player = s.player(GameType.SURVIVAL, 5.5, 5.5);
        Vec3 stand = Vec3.atBottomCenterOf(far.east(4));
        player.moveTo(stand.x, stand.y, stand.z, 0, 0);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, MirrorShadeBlock.glassCentre(far, Direction.EAST));
        if (MirrorShadeBlock.looksInto(level, far, Direction.EAST, player)) throw new GameTestAssertException("a look into unloaded land counts");
        if (MirrorShadeBlock.shadeSpot(level, far, Direction.EAST) != null) throw new GameTestAssertException("a shade could stand in unloaded land");
        // a shade there: its hunt reads only the players
        Shade shade = Shade.fromMirror(level, far, Direction.EAST, player, Vec3.atBottomCenterOf(far.east()));
        if (shade == null || shade.chooseTarget() != null) throw new GameTestAssertException("a shade in unloaded land found someone to hunt");
        s.finish(() -> {
            if (loaded.apply(0) || loaded.apply(1)) throw new GameTestAssertException("the far chunk was loaded");
        });
        h.succeed();
    }

    // ---- the block --------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public void it_hangs_on_the_wall_it_is_set_on_two_blocks_high_and_is_armed_inside_a_copy(GameTestHelper h) {
        Scene s = new Scene(h);
        s.copy(new BlockPos(0, 0, 0), new BlockPos(11, 9, 23));
        try {
            ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
            player.setYRot(0); // looking south
            Block block = TrapBlocks.MIRROR_SHADE.get();
            // set down on a floor: the glass faces the player
            BlockPos inside = new BlockPos(4, STAND_Y, 4), outside = new BlockPos(18, STAND_Y, 4);
            BlockState lowerIn = TrapBaseGameTests.setDown(h, player, new ItemStack(block), inside);
            BlockState upperIn = h.getBlockState(inside.above());
            BlockState lowerOut = TrapBaseGameTests.setDown(h, player, new ItemStack(block), outside);
            BlockState upperOut = h.getBlockState(outside.above());
            for (BlockState[] pair : new BlockState[][]{{lowerIn, upperIn}, {lowerOut, upperOut}}) {
                if (!pair[0].is(block) || pair[0].getValue(MirrorShadeBlock.HALF) != DoubleBlockHalf.LOWER) throw new GameTestAssertException("the lower half is " + pair[0]);
                if (!pair[1].is(block) || pair[1].getValue(MirrorShadeBlock.HALF) != DoubleBlockHalf.UPPER) throw new GameTestAssertException("the upper half is " + pair[1]);
                for (BlockState st : pair) if (st.getValue(MirrorShadeBlock.FACING) != Direction.NORTH) throw new GameTestAssertException("a half faces " + st.getValue(MirrorShadeBlock.FACING) + ", not the player");
            }
            if (!lowerIn.getValue(TrapBlock.ARMED) || !upperIn.getValue(TrapBlock.ARMED)) throw new GameTestAssertException("a mirror set down inside the copy is not armed");
            if (lowerOut.getValue(TrapBlock.ARMED) || upperOut.getValue(TrapBlock.ARMED)) throw new GameTestAssertException("a mirror set down outside every copy is armed");
            if (!(h.getLevel().getBlockEntity(h.absolutePos(inside)) instanceof MirrorShadeBlockEntity)) throw new GameTestAssertException("no block entity in the lower half");
            if (h.getLevel().getBlockEntity(h.absolutePos(inside.above())) != null) throw new GameTestAssertException("a block entity in the upper half");

            // hung on a wall: clicking the east face of a stone block hangs it facing east, its back to the wall
            BlockPos wall = new BlockPos(6, STAND_Y, 12);
            h.setBlock(wall, Blocks.STONE);
            h.setBlock(wall.below(), Blocks.STONE);
            h.setBlock(wall.east().below(), Blocks.STONE);
            BlockPos wallAbs = h.absolutePos(wall);
            ItemStack stack = new ItemStack(block);
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            InteractionResult hung = stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(wallAbs).add(0.5, 0, 0), Direction.EAST, wallAbs, false)));
            BlockState onWall = h.getBlockState(wall.east());
            if (!hung.consumesAction() || !onWall.is(block) || onWall.getValue(MirrorShadeBlock.FACING) != Direction.EAST) throw new GameTestAssertException("hung on a wall it is " + onWall);
            if (!onWall.getShape(h.getLevel(), h.absolutePos(wall.east())).bounds().equals(new AABB(0, 0, 0, 5 / 16.0, 1, 1))) {
                throw new GameTestAssertException("its shape is " + onWall.getShape(h.getLevel(), h.absolutePos(wall.east())).bounds() + ", not against the wall");
            }

            // no room: a block over the spot refuses it
            BlockPos blocked = new BlockPos(18, STAND_Y, 14);
            h.setBlock(blocked.below(), Blocks.STONE);
            h.setBlock(blocked.above(), Blocks.STONE);
            BlockPos under = h.absolutePos(blocked.below());
            ItemStack another = new ItemStack(block);
            player.setItemInHand(InteractionHand.MAIN_HAND, another);
            InteractionResult result = another.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(under).add(0, 0.5, 0), Direction.UP, under, false)));
            if (result.consumesAction() || h.getBlockState(blocked).is(block)) throw new GameTestAssertException("a mirror was set down under a block");
        } finally {
            s.end();
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void breaking_either_half_gives_one_item_to_silk_touch_and_none_without(GameTestHelper h) {
        Block block = TrapBlocks.MIRROR_SHADE.get();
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
            mirror(h, c.at(), Direction.EAST, true);
            BlockPos hit = h.absolutePos(c.upper() ? c.at().above() : c.at());
            player.setItemInHand(InteractionHand.MAIN_HAND, c.tool().copy());
            if (!player.gameMode.destroyBlock(hit)) throw new GameTestAssertException("the player could not break the mirror at " + c.at());
            h.assertBlockNotPresent(block, c.at());
            h.assertBlockNotPresent(block, c.at().above());
            List<ItemEntity> items = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(c.at())).inflate(3), e -> e.getItem().is(block.asItem()));
            int count = items.stream().mapToInt(e -> e.getItem().getCount()).sum();
            String which = (c.upper() ? "the upper half" : "the lower half") + " with " + c.tool().getHoverName().getString();
            if (count != c.expected()) throw new GameTestAssertException("breaking " + which + " gave " + count + " mirror item(s), not " + c.expected());
            for (ItemEntity e : items) {
                if (e.getItem().hasTag()) throw new GameTestAssertException("the mirror item carries data: " + e.getItem().getTag());
                e.discard();
            }
        }
        ServerPlayer creative = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        BlockPos at = new BlockPos(20, STAND_Y, 10);
        mirror(h, at, Direction.EAST, true);
        creative.setItemInHand(InteractionHand.MAIN_HAND, TrapBaseGameTests.silkPickaxe());
        creative.gameMode.destroyBlock(h.absolutePos(at.above()));
        h.assertBlockNotPresent(block, at);
        if (!h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(at)).inflate(3), e -> e.getItem().is(block.asItem())).isEmpty()) {
            throw new GameTestAssertException("a creative player's break dropped a mirror");
        }
        h.succeed();
    }
}
