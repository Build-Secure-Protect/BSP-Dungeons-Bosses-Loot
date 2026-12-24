package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mojang.authlib.GameProfile;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.compat.ChiselsAndBits;
import com.mrgregles.bsp_dungeons_bosses_loot.compat.Create;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.BarredInCopies;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyParts;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * The block breakers that skip the break event (DBL-2d1b, D220, D221), against the real mods the dev runs load from the
 * pack: Create's contraptions never pick up a protected spot, Create's drills and saws are never set down inside a copy
 * by anyone but a creative player, and Chisels & Bits never chisels a protected spot. Each adapter, absent or failing,
 * costs only its check. The mods are reached by reflection here too: this mod is never compiled against them.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class BlockBreakerModsGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final String BARRED = "message.bsp_dungeons_bosses_loot.protected.barred";

    private static Block block(String id) {
        Block b = BuiltInRegistries.BLOCK.get(new ResourceLocation(id));
        check(b != Blocks.AIR, id + " is not registered: is the mod loaded in the dev run?");
        return b;
    }

    private static Item item(String id) {
        Item i = BuiltInRegistries.ITEM.get(new ResourceLocation(id));
        check(i != Items.AIR, id + " is not registered: is the mod loaded in the dev run?");
        return i;
    }

    /** A copy over the whole test box whose only parts are chests at {@code chests} (relative). */
    private static DungeonCopy chestCopy(GameTestHelper h, BlockPos... chests) {
        List<BlockPos> abs = java.util.Arrays.stream(chests).map(h::absolutePos).toList();
        return CopyIndex.get(h.getLevel()).register(CopySealGameTests.wholeBox(h), false, List.of(), null, List.of(),
                new CopyParts(List.of(), null, null, abs, "", List.of()));
    }

    private static Object call(Object on, String name, Class<?>[] types, Object... args) throws ReflectiveOperationException {
        Method m = (on instanceof Class<?> c ? c : on.getClass()).getMethod(name, types);
        try {
            return m.invoke(on instanceof Class<?> ? null : on, args);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof Exception ex && !(ex instanceof RuntimeException)) throw new ReflectiveOperationException(ex);
            if (e.getCause() instanceof RuntimeException r) throw r;
            throw e;
        }
    }

    /**
     * Create assembles a bearing contraption from the block in front of a real Mechanical Bearing at {@code bearing}
     * (relative), facing east. True when it assembled, false when Create refused (an unmovable block, or nothing to move).
     * Assembling only reads the world: the blocks stay where they are.
     */
    private static boolean assembles(GameTestHelper h, BlockPos bearing) throws ReflectiveOperationException {
        h.setBlock(bearing, block("create:mechanical_bearing").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST));
        Class<?> type = Class.forName("com.simibubi.create.content.contraptions.bearing.BearingContraption");
        Object contraption = type.getConstructor(boolean.class, Direction.class).newInstance(false, Direction.EAST);
        try {
            Method assemble = type.getMethod("assemble", net.minecraft.world.level.Level.class, BlockPos.class);
            return (Boolean) assemble.invoke(contraption, h.getLevel(), h.absolutePos(bearing));
        } catch (InvocationTargetException e) {
            if (e.getCause() != null && e.getCause().getClass().getName().endsWith(".AssemblyException")) return false;
            throw e;
        }
    }

    @GameTest(template = EMPTY)
    public void create_contraptions_never_pick_up_a_protected_spot(GameTestHelper h) throws ReflectiveOperationException {
        ServerLevel level = h.getLevel();
        check(ModList.get().isLoaded(Create.MODID), "Create is not loaded in the dev run");
        check(Create.isActive(), "the contraption check was not registered with Create");
        BlockPos chest = new BlockPos(16, 1, 14), plain = new BlockPos(16, 1, 18), beside = new BlockPos(16, 2, 14);
        h.setBlock(chest, Blocks.CHEST);
        h.setBlock(plain, Blocks.CHEST);
        h.setBlock(beside, Blocks.STONE);
        DungeonCopy copy = chestCopy(h, chest);
        try {
            // Create's own answer, through its api, with every registered check asked
            check(!Create.createSaysMovementAllowed(level, h.absolutePos(chest)), "Create says a protected chest may be moved");
            check(Create.createSaysMovementAllowed(level, h.absolutePos(plain)), "Create says a plain chest may not be moved");
            check(Create.createSaysMovementAllowed(level, h.absolutePos(beside)), "Create says the stone beside a protected chest may not be moved");
            // a real contraption: the bearing in front of the protected chest will not assemble, the one in front of the plain chest will
            check(!assembles(h, new BlockPos(15, 1, 14)), "a bearing contraption picked up a protected chest");
            check(assembles(h, new BlockPos(15, 1, 18)), "a bearing contraption could not pick up a plain chest");
            check(h.getBlockState(chest).is(Blocks.CHEST) && h.getBlockState(plain).is(Blocks.CHEST), "assembling moved a chest");
            // the check reads only the server level's index: another level (Create's schematic worlds) passes
            check(Create.movementAllowed(null, h.absolutePos(chest)) == null, "the check refused a level that is not a server level");
        } finally {
            CopyIndex.get(level).remove(copy.id());
        }
        // once the copy is gone, the chest is an ordinary chest again
        check(Create.createSaysMovementAllowed(level, h.absolutePos(chest)), "a removed copy's chest still may not be moved");
        h.succeed();
    }

    /** {@code player} sets the item in their hand down on top of {@code under} (relative). */
    private static void place(GameTestHelper h, ServerPlayer player, ItemStack stack, BlockPos under) {
        BlockPos abs = h.absolutePos(under);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.moveTo(abs.getX() + 0.5, abs.getY() + 1, abs.getZ() - 1.5, 0f, 30f);
        player.gameMode.useItemOn(player, h.getLevel(), stack, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(abs).add(0, 0.5, 0), Direction.UP, abs, false));
    }

    @GameTest(template = EMPTY)
    public void a_create_drill_or_saw_is_never_set_down_inside_a_copy_but_by_a_creative_player(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Block drill = block("create:mechanical_drill"), saw = block("create:mechanical_saw");
        check(drill.defaultBlockState().is(BarredInCopies.TAG) && saw.defaultBlockState().is(BarredInCopies.TAG), "the drill and saw are not in the tag");
        check(!Blocks.STONE.defaultBlockState().is(BarredInCopies.TAG), "stone is in the tag");
        for (int x = 0; x < 24; x++) for (int z = 0; z < 8; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        // a copy over the west half of the box only
        DungeonCopy copy = CopyIndex.get(level).register(TrapBaseGameTests.absoluteBox(h, BlockPos.ZERO, new BlockPos(11, 9, 23)), false, List.of(), null, List.of(), CopyParts.NONE);
        try {
            ServerPlayer survivor = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
            int x = 1;
            for (Block machine : new Block[]{drill, saw}) {
                ItemStack stack = new ItemStack(machine.asItem(), 4);
                place(h, survivor, stack, new BlockPos(x, 0, 2));
                check(h.getBlockState(new BlockPos(x, 1, 2)).isAir(), "a survival player set a " + machine + " down inside a copy");
                check(stack.getCount() == 4, "the refused " + machine + " took an item: " + stack.getCount() + " left");
                x += 2;
            }
            // outside the copy the same player may
            ItemStack outside = new ItemStack(drill.asItem(), 4);
            place(h, survivor, outside, new BlockPos(18, 0, 2));
            check(h.getBlockState(new BlockPos(18, 1, 2)).is(drill), "a survival player could not set a drill down outside every copy");
            check(outside.getCount() == 3, "a drill set down outside took " + (4 - outside.getCount()) + " items");
            // inside, other blocks are set down as ever
            ItemStack stone = new ItemStack(Items.STONE, 2);
            place(h, survivor, stone, new BlockPos(1, 0, 5));
            check(h.getBlockState(new BlockPos(1, 1, 5)).is(Blocks.STONE), "a survival player could not set stone down inside a copy");
            // adventure players and a block placer's fake player (Create's deployer is one) are refused
            ServerPlayer adventurer = MockPlayers.serverPlayer(h, GameType.ADVENTURE);
            adventurer.getAbilities().mayBuild = true;
            place(h, adventurer, new ItemStack(saw.asItem()), new BlockPos(5, 0, 5));
            check(h.getBlockState(new BlockPos(5, 1, 5)).isAir(), "an adventure player able to build set a saw down inside a copy");
            FakePlayer deployer = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "dbl_test_deployer"));
            deployer.setGameMode(GameType.SURVIVAL);
            place(h, deployer, new ItemStack(drill.asItem()), new BlockPos(7, 0, 5));
            check(h.getBlockState(new BlockPos(7, 1, 5)).isAir(), "a fake player set a drill down inside a copy");
            FakePlayer creativeFake = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "dbl_test_creative_fake"));
            creativeFake.setGameMode(GameType.CREATIVE);
            place(h, creativeFake, new ItemStack(drill.asItem()), new BlockPos(9, 0, 5));
            check(h.getBlockState(new BlockPos(9, 1, 5)).isAir(), "a creative fake player set a drill down inside a copy");
            // a creative player may
            ServerPlayer creative = MockPlayers.serverPlayer(h, GameType.CREATIVE);
            place(h, creative, new ItemStack(drill.asItem()), new BlockPos(3, 0, 6));
            check(h.getBlockState(new BlockPos(3, 1, 6)).is(drill), "a creative player could not set a drill down inside a copy");
            // the rule itself: no placer counts as refused, an arena copy counts as a copy
            check(BarredInCopies.refused(level, h.absolutePos(new BlockPos(2, 1, 2)), drill.defaultBlockState(), null), "a drill with no placer was let into a copy");
            check(!BarredInCopies.refused(level, h.absolutePos(new BlockPos(20, 1, 2)), drill.defaultBlockState(), null), "a drill with no placer was refused outside every copy");
        } finally {
            CopyIndex.get(level).remove(copy.id());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void chisels_and_bits_never_chisels_a_protected_spot(GameTestHelper h) throws ReflectiveOperationException {
        ServerLevel level = h.getLevel();
        check(ModList.get().isLoaded(ChiselsAndBits.MODID), "Chisels & Bits is not loaded in the dev run");
        check(ChiselsAndBits.isActive(), "the chiselling check was not registered with Chisels & Bits");
        // stone at a puzzle spot is what a chisel could reach (chests are never chiselled)
        BlockPos spot = new BlockPos(6, 1, 18), beside = new BlockPos(4, 1, 18), far = new BlockPos(6, 1, 6);
        for (BlockPos p : List.of(spot, beside, far)) h.setBlock(p, Blocks.STONE);
        DungeonCopy copy = CopyIndex.get(level).register(CopySealGameTests.wholeBox(h), false, List.of(), null, List.of(),
                new CopyParts(List.of(), null, null, List.of(), "dbl_test_chisel", List.of(h.absolutePos(spot))));
        try {
            ServerPlayer survivor = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
            ServerPlayer creative = MockPlayers.serverPlayer(h, GameType.CREATIVE);
            FakePlayer fake = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "dbl_test_chiseller"));
            // Chisels & Bits' own answer, through its api, with every registered check asked
            check(!ChiselsAndBits.chiselsAndBitsSaysAllowed(survivor, level, h.absolutePos(spot), h.absolutePos(spot)), "Chisels & Bits lets a survival player chisel a protected spot");
            check(!ChiselsAndBits.chiselsAndBitsSaysAllowed(fake, level, h.absolutePos(spot), h.absolutePos(spot)), "Chisels & Bits lets a fake player chisel a protected spot");
            check(ChiselsAndBits.chiselsAndBitsSaysAllowed(creative, level, h.absolutePos(spot), h.absolutePos(spot)), "Chisels & Bits refuses a creative player at a protected spot");
            check(ChiselsAndBits.chiselsAndBitsSaysAllowed(survivor, level, h.absolutePos(beside), h.absolutePos(beside)), "Chisels & Bits refuses a plain block beside a protected spot");
            // an area that only reaches over the spot is refused whole
            check(!ChiselsAndBits.chiselsAndBitsSaysAllowed(survivor, level, h.absolutePos(beside), h.absolutePos(spot.east(1))), "an area over a protected spot was allowed");
            // a real chisel in a survival player's hand: the protected stone stays whole, the far stone is chiselled
            check(!chisel(h, survivor, spot), "a chisel changed a protected spot");
            check(h.getBlockState(spot).is(Blocks.STONE), "the protected stone is no longer stone: " + h.getBlockState(spot));
            check(chisel(h, survivor, far), "a chisel did not change a plain stone (the test's own control)");
            // the check reads only the server level's index: a client's own guess is allowed
            check(ChiselsAndBits.allowed(survivor, null, h.absolutePos(spot), h.absolutePos(spot)), "a level that is not a server level was refused");
        } finally {
            CopyIndex.get(level).remove(copy.id());
        }
        h.succeed();
    }

    /**
     * {@code player} stands on {@code rel} (relative), looks straight down at it and left-clicks it with an iron chisel,
     * as Chisels & Bits' own chisel does: a chiselling context for the chisel's mode, then the mode's left click. True
     * when the block there changed.
     */
    private static boolean chisel(GameTestHelper h, ServerPlayer player, BlockPos rel) throws ReflectiveOperationException {
        BlockPos abs = h.absolutePos(rel);
        BlockState before = h.getLevel().getBlockState(abs);
        ItemStack chisel = new ItemStack(item("chiselsandbits:chisel_iron"));
        player.setItemInHand(InteractionHand.MAIN_HAND, chisel);
        player.moveTo(abs.getX() + 0.5, abs.getY() + 1, abs.getZ() + 0.5, 0f, 90f);
        String api = "mod.chiselsandbits.api.";
        Class<?> modeType = Class.forName(api + "chiseling.mode.IChiselMode");
        Class<?> managerType = Class.forName(api + "chiseling.IChiselingManager");
        Class<?> contextType = Class.forName(api + "chiseling.IChiselingContext");
        Class<?> operationType = Class.forName(api + "chiseling.ChiselingOperation");
        Object mode = call(modeType, "getDefaultMode", new Class<?>[0]);
        Object manager = call(managerType, "getInstance", new Class<?>[0]);
        @SuppressWarnings({"unchecked", "rawtypes"})
        Object chiseling = Enum.valueOf((Class<Enum>) operationType, "CHISELING");
        Object context = managerType.getMethod("create", net.minecraft.world.entity.player.Player.class, modeType, operationType, boolean.class, ItemStack.class)
                .invoke(manager, player, mode, chiseling, false, chisel);
        modeType.getMethod("onLeftClickBy", net.minecraft.world.entity.player.Player.class, contextType).invoke(mode, player, context);
        return !h.getLevel().getBlockState(abs).equals(before);
    }

    // ---- the adapters when the mod is absent or fails (shared state: a batch of its own, put back in a finally) -------

    @GameTest(template = EMPTY, batch = "dbl_compat_block_breakers")
    public void the_create_and_chisels_and_bits_adapters_cost_only_their_check_when_absent_or_failing(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos spot = new BlockPos(16, 1, 14);
        DungeonCopy copy = chestCopy(h, spot);
        ServerPlayer survivor = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        ServerPlayer creative = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        try {
            Create.resetForTests();
            ChiselsAndBits.resetForTests();
            // absent: nothing is asked of the mod, nothing is thrown
            Create.setAbsentForTests(true);
            ChiselsAndBits.setAbsentForTests(true);
            check(!Create.isPresent() && !ChiselsAndBits.isPresent(), "an absent mod counts as present");
            Create.init();
            ChiselsAndBits.init();
            Create.setAbsentForTests(false);
            ChiselsAndBits.setAbsentForTests(false);

            // an api this build does not know, or a mod that throws: the registration fails quietly, the game goes on
            Throwable[] failures = {new NoSuchMethodError("registerMovementAllowedCheck"), new NoClassDefFoundError("com/simibubi/create/api/contraption/BlockMovementChecks"),
                    new ClassNotFoundException("mod.chiselsandbits.api.permissions.IPermissionHandler"), new IllegalStateException("stand-in failure")};
            for (Throwable failure : failures) {
                Create.Registrar throwing = () -> {
                    if (failure instanceof ReflectiveOperationException r) throw r;
                    if (failure instanceof RuntimeException r) throw r;
                    throw (Error) failure;
                };
                check(!Create.registerForTests(throwing), "Create's registration claimed success after " + failure);
                check(!ChiselsAndBits.registerForTests(throwing), "Chisels & Bits' registration claimed success after " + failure);
            }
            // the real checks registered at setup still stand
            check(Create.isActive() && ChiselsAndBits.isActive(), "a failed registration undid the real one");

            // Chisels & Bits' area cannot be read: a survival player inside a copy is refused, outside allowed, a creative player allowed
            IllegalStateException unreadable = new IllegalStateException("stand-in: the area cannot be read");
            survivor.moveTo(Vec3.atCenterOf(h.absolutePos(new BlockPos(5, 1, 5))));
            check(!ChiselsAndBits.answerForTests(survivor, level, null, null, unreadable), "an unreadable area let a survival player inside a copy chisel");
            creative.moveTo(Vec3.atCenterOf(h.absolutePos(new BlockPos(5, 1, 5))));
            check(ChiselsAndBits.answerForTests(creative, level, null, null, unreadable), "an unreadable area refused a creative player");
            survivor.moveTo(Vec3.atCenterOf(h.absolutePos(new BlockPos(5, 1, 5)).above(120)));
            check(ChiselsAndBits.answerForTests(survivor, level, null, null, unreadable), "an unreadable area refused a player outside every copy");
            // read, the area decides, not where the player stands
            BlockPos abs = h.absolutePos(spot);
            check(!ChiselsAndBits.answerForTests(survivor, level, abs, abs, null), "a protected spot was allowed to a player standing outside the copy");
        } finally {
            Create.resetForTests();
            ChiselsAndBits.resetForTests();
            CopyIndex.get(level).remove(copy.id());
        }
        h.succeed();
    }
}
