package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mojang.authlib.GameProfile;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.compat.ChiselsAndBits;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyParts;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.ProtectedSpots;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * No item changes a protected spot that holds a block (DBL-2d1c, D228): an axe, a shovel or a hoe is refused before it
 * acts (Forge's tool modification event), any other change an item makes is put back (Forge's placement event, block by
 * block), and Chisels & Bits' patterns are stopped before they act, so they hand out no bits. Creative players may; fake
 * players may not. An empty protected spot takes no placed block either (DBL-2d3; MarkedTileGameTests covers the space in
 * front of a registered tile).
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class PlacementGuardGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    /** A copy over the whole test box whose puzzle spots are {@code spots} (relative) and whose one chest is {@code chest} (relative, may be null). */
    private static DungeonCopy spotCopy(GameTestHelper h, BlockPos chest, BlockPos... spots) {
        List<BlockPos> abs = java.util.Arrays.stream(spots).map(h::absolutePos).toList();
        return CopyIndex.get(h.getLevel()).register(CopySealGameTests.wholeBox(h), false, List.of(), null, List.of(),
                new CopyParts(List.of(), null, null, chest == null ? List.of() : List.of(h.absolutePos(chest)), "dbl_test_place", abs));
    }

    private static BlockHitResult top(GameTestHelper h, BlockPos rel) {
        BlockPos abs = h.absolutePos(rel);
        return new BlockHitResult(Vec3.atCenterOf(abs).add(0, 0.5, 0), Direction.UP, abs, false);
    }

    /** {@code player} uses {@code stack} on the top of the block at {@code rel} (relative), standing to the north of it facing south. */
    private static void use(GameTestHelper h, ServerPlayer player, ItemStack stack, BlockPos rel) {
        BlockPos abs = h.absolutePos(rel);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.moveTo(abs.getX() + 0.5, abs.getY() + 1, abs.getZ() - 1.5, 0f, 30f);
        player.gameMode.useItemOn(player, h.getLevel(), stack, InteractionHand.MAIN_HAND, top(h, rel));
    }

    private static List<ItemEntity> dropped(GameTestHelper h, Item item) {
        AABB box = new AABB(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(24, 10, 24)));
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, box, e -> e.getItem().is(item));
    }

    private static FakePlayer fake(GameTestHelper h, String name, GameType mode) {
        FakePlayer p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), name));
        p.setGameMode(mode);
        return p;
    }

    @GameTest(template = EMPTY)
    public void an_axe_shovel_or_hoe_never_changes_a_protected_spot_but_in_a_creative_hand(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        // protected spots in column x = 2, their plain twins in column x = 4
        BlockPos log = new BlockPos(2, 1, 2), grass = new BlockPos(2, 1, 5), dirt = new BlockPos(2, 1, 8);
        BlockPos creativeLog = new BlockPos(2, 1, 14), fakeLog = new BlockPos(6, 1, 14), creativeFakeLog = new BlockPos(8, 1, 14);
        BlockPos plainLog = new BlockPos(4, 1, 2), plainGrass = new BlockPos(4, 1, 5), plainDirt = new BlockPos(4, 1, 8);
        for (BlockPos p : List.of(log, plainLog, creativeLog, fakeLog, creativeFakeLog)) h.setBlock(p, Blocks.OAK_LOG);
        for (BlockPos p : List.of(grass, plainGrass)) h.setBlock(p, Blocks.GRASS_BLOCK);
        for (BlockPos p : List.of(dirt, plainDirt)) h.setBlock(p, Blocks.DIRT);
        DungeonCopy copy = spotCopy(h, null, log, grass, dirt, creativeLog, fakeLog, creativeFakeLog);
        try {
            ServerPlayer survivor = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
            ItemStack axe = new ItemStack(Items.IRON_AXE);
            use(h, survivor, axe, log);
            check(h.getBlockState(log).is(Blocks.OAK_LOG), "an axe stripped a protected log: " + h.getBlockState(log));
            check(axe.getDamageValue() == 0 && axe.getCount() == 1, "the refused axe was worn: damage " + axe.getDamageValue());
            use(h, survivor, axe, plainLog);
            check(h.getBlockState(plainLog).is(Blocks.STRIPPED_OAK_LOG), "an axe did not strip the log beside (the test's own control): " + h.getBlockState(plainLog));
            check(axe.getDamageValue() == 1, "the axe was not worn by stripping the log beside: damage " + axe.getDamageValue());

            ItemStack shovel = new ItemStack(Items.IRON_SHOVEL);
            use(h, survivor, shovel, grass);
            check(h.getBlockState(grass).is(Blocks.GRASS_BLOCK), "a shovel made a path of a protected grass block");
            use(h, survivor, shovel, plainGrass);
            check(h.getBlockState(plainGrass).is(Blocks.DIRT_PATH), "a shovel made no path of the grass beside (control)");

            ItemStack hoe = new ItemStack(Items.IRON_HOE);
            use(h, survivor, hoe, dirt);
            check(h.getBlockState(dirt).is(Blocks.DIRT), "a hoe tilled a protected dirt block");
            use(h, survivor, hoe, plainDirt);
            check(h.getBlockState(plainDirt).is(Blocks.FARMLAND), "a hoe did not till the dirt beside (control)");
            check(hoe.getDamageValue() == 1, "the hoe was worn by a refused use: damage " + hoe.getDamageValue());

            // a block breaker's fake player is refused, in survival or creative
            use(h, fake(h, "dbl_test_stripper", GameType.SURVIVAL), new ItemStack(Items.IRON_AXE), fakeLog);
            check(h.getBlockState(fakeLog).is(Blocks.OAK_LOG), "a fake player stripped a protected log");
            use(h, fake(h, "dbl_test_creative_stripper", GameType.CREATIVE), new ItemStack(Items.IRON_AXE), creativeFakeLog);
            check(h.getBlockState(creativeFakeLog).is(Blocks.OAK_LOG), "a creative fake player stripped a protected log");
            // a creative player may
            use(h, MockPlayers.serverPlayer(h, GameType.CREATIVE), new ItemStack(Items.IRON_AXE), creativeLog);
            check(h.getBlockState(creativeLog).is(Blocks.STRIPPED_OAK_LOG), "a creative player could not strip a protected log");
        } finally {
            CopyIndex.get(level).remove(copy.id());
        }
        // the copy gone, the log is an ordinary log
        use(h, MockPlayers.serverPlayer(h, GameType.SURVIVAL), new ItemStack(Items.IRON_AXE), log);
        check(h.getBlockState(log).is(Blocks.STRIPPED_OAK_LOG), "a removed copy's log could not be stripped");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void forges_tool_event_itself_refuses_a_protected_spot(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos log = new BlockPos(3, 1, 3), plain = new BlockPos(5, 1, 3);
        h.setBlock(log, Blocks.OAK_LOG);
        h.setBlock(plain, Blocks.OAK_LOG);
        DungeonCopy copy = spotCopy(h, null, log);
        try {
            ServerPlayer survivor = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
            ServerPlayer creative = MockPlayers.serverPlayer(h, GameType.CREATIVE);
            survivor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
            creative.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
            BlockState state = h.getBlockState(log);
            // asked straight, as any mod may ask, real or simulated
            check(state.getToolModifiedState(new UseOnContext(survivor, InteractionHand.MAIN_HAND, top(h, log)), ToolActions.AXE_STRIP, false) == null,
                    "the tool event let a survival player strip a protected log");
            check(state.getToolModifiedState(new UseOnContext(survivor, InteractionHand.MAIN_HAND, top(h, log)), ToolActions.AXE_STRIP, true) == null,
                    "the simulated tool event let a survival player strip a protected log");
            check(state.getToolModifiedState(new UseOnContext(survivor, InteractionHand.MAIN_HAND, top(h, plain)), ToolActions.AXE_STRIP, false) != null,
                    "the tool event refused a plain log");
            check(state.getToolModifiedState(new UseOnContext(creative, InteractionHand.MAIN_HAND, top(h, log)), ToolActions.AXE_STRIP, false) != null,
                    "the tool event refused a creative player");
            // a use with no player (a dispenser-like machine) is refused at the spot, allowed beside it
            UseOnContext nobody = new UseOnContext(level, null, InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE), top(h, log)) {
            };
            UseOnContext nobodyBeside = new UseOnContext(level, null, InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE), top(h, plain)) {
            };
            check(state.getToolModifiedState(nobody, ToolActions.AXE_STRIP, false) == null, "a use with no player stripped a protected log");
            check(state.getToolModifiedState(nobodyBeside, ToolActions.AXE_STRIP, false) != null, "a use with no player was refused at a plain log");
            check(h.getBlockState(log).is(Blocks.OAK_LOG) && h.getBlockState(plain).is(Blocks.OAK_LOG), "asking the event changed a block");
        } finally {
            CopyIndex.get(level).remove(copy.id());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_placement_never_replaces_a_protected_block_nor_fills_an_empty_spot(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x < 24; x++) for (int z = 0; z < 12; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK);
        // short grass is replaced by a placed block: a protected tuft, a plain tuft, an empty (air) spot
        BlockPos tuft = new BlockPos(2, 1, 2), plainTuft = new BlockPos(4, 1, 2), empty = new BlockPos(6, 1, 2);
        BlockPos creativeTuft = new BlockPos(8, 1, 2), fakeTuft = new BlockPos(10, 1, 2);
        // a bed's head half would land on a protected tuft (two blocks placed at once)
        BlockPos bedFoot = new BlockPos(2, 1, 6), bedHead = new BlockPos(2, 1, 7), plainBedFoot = new BlockPos(6, 1, 6), plainBedHead = new BlockPos(6, 1, 7);
        // a chest with loot at a protected spot
        BlockPos chest = new BlockPos(12, 1, 9);
        for (BlockPos p : List.of(tuft, plainTuft, creativeTuft, fakeTuft, bedHead, plainBedHead)) h.setBlock(p, Blocks.GRASS);
        h.setBlock(chest, Blocks.CHEST);
        ((ChestBlockEntity) h.getBlockEntity(chest)).setItem(0, new ItemStack(Items.DIAMOND, 3));
        DungeonCopy copy = spotCopy(h, chest, tuft, empty, creativeTuft, fakeTuft, bedHead);
        try {
            ServerPlayer survivor = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
            ItemStack stone = new ItemStack(Items.STONE, 4);
            use(h, survivor, stone, tuft.below());
            check(h.getBlockState(tuft).is(Blocks.GRASS), "a placed stone replaced a protected tuft: " + h.getBlockState(tuft));
            check(stone.getCount() == 4, "the refused stone took an item: " + stone.getCount() + " left");
            use(h, survivor, stone, plainTuft.below());
            check(h.getBlockState(plainTuft).is(Blocks.STONE) && stone.getCount() == 3, "a stone could not replace a plain tuft (control)");
            // an empty spot takes no block either (DBL-2d3)
            use(h, survivor, stone, empty.below());
            check(h.getBlockState(empty).isAir() && stone.getCount() == 3, "an empty protected spot took a placed stone: " + h.getBlockState(empty));

            // a bed: both halves refused when one lands on a protected block, both placed when none does
            ItemStack bed = new ItemStack(Items.RED_BED);
            use(h, survivor, bed, bedFoot.below());
            check(h.getBlockState(bedFoot).isAir() && h.getBlockState(bedHead).is(Blocks.GRASS), "a bed was placed over a protected tuft: "
                    + h.getBlockState(bedFoot) + " / " + h.getBlockState(bedHead));
            check(bed.getCount() == 1, "the refused bed took the item");
            ItemStack plainBed = new ItemStack(Items.RED_BED);
            use(h, survivor, plainBed, plainBedFoot.below());
            check(h.getBlockState(plainBedFoot).is(Blocks.RED_BED) && h.getBlockState(plainBedHead).is(Blocks.RED_BED) && plainBed.isEmpty(),
                    "a bed could not be placed over plain tufts (control)");

            // a creative player may; a fake player may not, even in creative
            use(h, MockPlayers.serverPlayer(h, GameType.CREATIVE), new ItemStack(Items.STONE), creativeTuft.below());
            check(h.getBlockState(creativeTuft).is(Blocks.STONE), "a creative player could not replace a protected tuft");
            use(h, fake(h, "dbl_test_placer", GameType.CREATIVE), new ItemStack(Items.STONE), fakeTuft.below());
            check(h.getBlockState(fakeTuft).is(Blocks.GRASS), "a creative fake player replaced a protected tuft");

            // the rules: no placer, or a creature, is refused at a protected block; an empty spot is no change of a block
            // (an axe, shovel or hoe never acts on air) but takes no placed block
            BlockPos absTuft = h.absolutePos(tuft);
            check(ProtectedSpots.changeRefused(level, absTuft, Blocks.GRASS.defaultBlockState(), null), "a change with no placer was let through");
            check(ProtectedSpots.changeRefused(level, absTuft, Blocks.GRASS.defaultBlockState(), EntityType.ENDERMAN.create(level)), "an enderman's change was let through");
            check(!ProtectedSpots.changeRefused(level, h.absolutePos(empty), Blocks.AIR.defaultBlockState(), null), "an empty spot refused a change with no placer");
            check(ProtectedSpots.placeRefused(level, h.absolutePos(empty), null) && ProtectedSpots.placeRefused(level, h.absolutePos(empty), survivor),
                    "an empty spot let a block be placed");
            check(!ProtectedSpots.placeRefused(level, h.absolutePos(empty), MockPlayers.serverPlayer(h, GameType.CREATIVE)), "an empty spot refused a creative player");
            check(!ProtectedSpots.placeRefused(level, h.absolutePos(plainTuft), survivor), "a plain block refused a placement");
            check(!ProtectedSpots.changeRefused(level, h.absolutePos(plainTuft), Blocks.GRASS.defaultBlockState(), null), "a plain block refused a change with no placer");

            // the protected chest's loot is untouched by tools tried on it, and nothing anywhere was dropped
            for (Item tool : new Item[]{Items.IRON_AXE, Items.IRON_HOE, Items.IRON_SHOVEL}) use(h, survivor, new ItemStack(tool), chest);
            ChestBlockEntity box = (ChestBlockEntity) h.getBlockEntity(chest);
            check(box.getItem(0).is(Items.DIAMOND) && box.getItem(0).getCount() == 3, "the protected chest's loot changed: " + box.getItem(0));
            for (Item item : new Item[]{Items.STONE, Items.RED_BED, Items.DIAMOND, Items.GRASS, Items.CHEST}) {
                check(dropped(h, item).isEmpty(), "a refused placement dropped " + item);
            }
        } finally {
            CopyIndex.get(level).remove(copy.id());
        }
        h.succeed();
    }

    // ---- Chisels & Bits' patterns, the real items from the pack ------------------------------------------------------

    private static Item cnb(String id) {
        Item i = BuiltInRegistries.ITEM.get(new ResourceLocation(ChiselsAndBits.MODID, id));
        check(i != Items.AIR, ChiselsAndBits.MODID + ":" + id + " is not registered: is Chisels & Bits loaded in the dev run?");
        return i;
    }

    /** A copy of every stack in {@code player}'s inventory, to compare after. */
    private static List<ItemStack> inventory(Player player) {
        List<ItemStack> all = new ArrayList<>();
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) all.add(player.getInventory().getItem(i).copy());
        return all;
    }

    /** Whether every stack is as it was, compared whole as saved (a bit bag keeps its bits in a capability, which the plain comparison skips). */
    private static boolean sameInventory(Player player, List<ItemStack> before) {
        for (int i = 0; i < before.size(); i++) {
            if (!saved(before.get(i)).equals(saved(player.getInventory().getItem(i)))) return false;
        }
        return true;
    }

    private static net.minecraft.nbt.CompoundTag saved(ItemStack stack) {
        return stack.save(new net.minecraft.nbt.CompoundTag());
    }

    /** A player with two empty bit bags, room for a whole block's bits. */
    private static ServerPlayer bitPlayer(GameTestHelper h, GameType mode) {
        ServerPlayer p = MockPlayers.serverPlayer(h, mode);
        p.getInventory().setItem(9, new ItemStack(cnb("bit_bag")));
        p.getInventory().setItem(10, new ItemStack(cnb("bit_bag")));
        return p;
    }

    /**
     * A removal pattern of a whole stone block: a creative, sneaking player takes the pattern from {@code source}
     * (relative), as Chisels & Bits lets them, and the pattern is set to remove what it holds.
     */
    private static ItemStack removalPattern(GameTestHelper h, BlockPos source) {
        h.setBlock(source, Blocks.STONE);
        ServerPlayer taker = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        taker.setShiftKeyDown(true);
        ItemStack pattern = new ItemStack(cnb("pattern_multi_use"));
        use(h, taker, pattern, source);
        check(pattern.hasTag() && !pattern.getTag().isEmpty(), "the pattern did not take the stone: " + pattern.getTag());
        check(h.getBlockState(source).is(Blocks.STONE), "taking a pattern changed the block");
        pattern.getOrCreateTag().putString("mode", ChiselsAndBits.MODID + ":removal");
        return pattern;
    }

    @GameTest(template = EMPTY)
    public void a_chisels_and_bits_pattern_never_changes_a_protected_spot_nor_hands_out_its_bits(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        check(ModList.get().isLoaded(ChiselsAndBits.MODID), "Chisels & Bits is not loaded in the dev run");
        check(ChiselsAndBits.patternGuardActive(), "the pattern guard was not registered");
        BlockPos spot = new BlockPos(6, 1, 12), beside = new BlockPos(7, 1, 12), far = new BlockPos(16, 1, 4);
        BlockPos creativeSpot = new BlockPos(6, 1, 18), fakeSpot = new BlockPos(14, 1, 18), direct = new BlockPos(18, 1, 12);
        for (BlockPos p : List.of(spot, beside, far, creativeSpot, fakeSpot, direct)) h.setBlock(p, Blocks.STONE);
        ItemStack pattern = removalPattern(h, new BlockPos(20, 1, 20));
        check(ChiselsAndBits.isPattern(pattern) && !ChiselsAndBits.isPattern(new ItemStack(Items.STONE)), "a pattern is not known as one");
        DungeonCopy copy = spotCopy(h, null, spot, creativeSpot, fakeSpot, direct);
        try {
            // a survival player: refused at the spot and next to it, nothing given or taken
            ServerPlayer survivor = bitPlayer(h, GameType.SURVIVAL);
            for (BlockPos target : List.of(spot, beside)) {
                ItemStack mine = pattern.copy();
                List<ItemStack> before = inventory(survivor);
                use(h, survivor, mine, target);
                check(h.getBlockState(target).is(Blocks.STONE), "a removal pattern changed the stone at " + target + ": " + h.getBlockState(target));
                survivor.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                before.set(survivor.getInventory().selected, ItemStack.EMPTY);
                check(sameInventory(survivor, before), "a refused pattern gave or took items at " + target);
                check(ItemStack.matches(mine, pattern), "a refused pattern changed itself");
            }
            // the control: far from every spot the same pattern removes the stone
            use(h, survivor, pattern.copy(), far);
            check(!h.getBlockState(far).is(Blocks.STONE), "a removal pattern did not change a plain stone (the test's own control)");

            // a block breaker's fake player is refused; a creative player may
            use(h, fake(h, "dbl_test_patterner", GameType.CREATIVE), pattern.copy(), fakeSpot);
            check(h.getBlockState(fakeSpot).is(Blocks.STONE), "a fake player's pattern changed a protected stone");
            use(h, bitPlayer(h, GameType.CREATIVE), pattern.copy(), creativeSpot);
            check(!h.getBlockState(creativeSpot).is(Blocks.STONE), "a creative player's pattern could not change a protected stone");

            // used with no right-click event at all (straight through the item), the placement guard still puts the stone back
            ServerPlayer straight = bitPlayer(h, GameType.SURVIVAL);
            ItemStack mine = pattern.copy();
            straight.setItemInHand(InteractionHand.MAIN_HAND, mine);
            straight.moveTo(Vec3.atCenterOf(h.absolutePos(direct)).add(0, 1, -1.5));
            mine.useOn(new UseOnContext(straight, InteractionHand.MAIN_HAND, top(h, direct)));
            check(h.getBlockState(direct).is(Blocks.STONE), "a pattern used straight through the item changed a protected stone: " + h.getBlockState(direct));
            check(ItemStack.matches(mine, pattern), "a pattern refused by the placement guard changed itself");
            check(dropped(h, cnb("block_bit")).isEmpty(), "a refused pattern dropped bits");
        } finally {
            CopyIndex.get(level).remove(copy.id());
        }
        h.succeed();
    }

    // ---- the pattern guard when Chisels & Bits' api is not the one this build knows (own batch: shared state) --------

    @GameTest(template = EMPTY, batch = "dbl_compat_patterns")
    public void the_pattern_guard_costs_only_itself_when_chisels_and_bits_fails(GameTestHelper h) {
        try {
            ChiselsAndBits.resetForTests();
            Throwable[] failures = {new ClassNotFoundException("mod.chiselsandbits.api.item.pattern.IPatternItem"),
                    new NoClassDefFoundError("mod/chiselsandbits/api/item/pattern/IPatternItem"), new IllegalStateException("stand-in failure")};
            for (Throwable failure : failures) {
                ChiselsAndBits.PatternLookup throwing = () -> {
                    if (failure instanceof ReflectiveOperationException r) throw r;
                    if (failure instanceof RuntimeException r) throw r;
                    throw (Error) failure;
                };
                check(!ChiselsAndBits.registerPatternsForTests(throwing), "the pattern lookup claimed success after " + failure);
            }
            check(!ChiselsAndBits.registerPatternsForTests(() -> null), "a pattern lookup that found nothing claimed success");
            check(ChiselsAndBits.patternGuardActive(), "a failed lookup undid the real pattern guard");
        } finally {
            ChiselsAndBits.resetForTests();
        }
        h.succeed();
    }
}
