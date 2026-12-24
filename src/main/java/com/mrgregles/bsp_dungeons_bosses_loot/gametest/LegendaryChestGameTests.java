package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyParts;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * The Legendary chest's seal (D34, D46, D208, D217; New Blocks brief rule 8), on a real Lootr chest (the dev runs load the
 * pack's Lootr, build.gradle): while the copy's seal holds the chest refuses every player outside creative mode and makes
 * their loot for nobody, while a creative player opens it (D223); once
 * open (boss slain, puzzle solved, or an arena copy) Lootr gives each player their own loot once, never again on a second
 * open; the boss's return seals it again; a sneaking survival player cannot break it, which Lootr alone would allow.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class LegendaryChestGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    static final ResourceLocation LOOTR_CHEST = new ResourceLocation("lootr", "lootr_chest");
    private static final BlockPos CHEST = new BlockPos(10, 1, 5);
    private static final BlockPos LOOSE_CHEST = new BlockPos(18, 1, 18);

    /** A Lootr chest with the simple dungeon's loot (never empty) at {@code rel}. */
    static void lootrChest(GameTestHelper h, BlockPos rel) {
        if (!ModList.get().isLoaded("lootr")) throw new GameTestAssertException("Lootr is not loaded in this run (build.gradle loads it from lootr_libs)");
        Block block = ForgeRegistries.BLOCKS.getValue(LOOTR_CHEST);
        check(block != null && ForgeRegistries.BLOCKS.getKey(block).equals(LOOTR_CHEST), "Lootr has no " + LOOTR_CHEST);
        h.setBlock(rel, block);
        if (!(h.getLevel().getBlockEntity(h.absolutePos(rel)) instanceof RandomizableContainerBlockEntity chest)) {
            throw new GameTestAssertException("the Lootr chest has no loot container: " + h.getLevel().getBlockEntity(h.absolutePos(rel)));
        }
        chest.setLootTable(BuiltInLootTables.SIMPLE_DUNGEON, h.getLevel().getRandom().nextLong());
    }

    private static DungeonCopy copyWithChest(GameTestHelper h, boolean arena) {
        lootrChest(h, CHEST);
        return CopyIndex.get(h.getLevel()).register(CopySealGameTests.wholeBox(h), arena, List.of(), null, List.of(),
                new CopyParts(List.of(), null, h.absolutePos(CHEST), List.of(), "", List.of()));
    }

    /** The player right-clicks the chest with an empty hand, as a click from a client reaches the server. */
    static void use(GameTestHelper h, ServerPlayer player, BlockPos rel) {
        BlockPos abs = h.absolutePos(rel);
        player.gameMode.useItemOn(player, h.getLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false));
    }

    /** The items in the chest's screen the player has open, or -1 when no chest screen opened. */
    static int itemsShown(ServerPlayer player) {
        if (player.containerMenu == player.inventoryMenu) return -1;
        int n = 0;
        for (Slot slot : player.containerMenu.slots) if (!(slot.container instanceof Inventory)) n += slot.getItem().getCount();
        return n;
    }

    /** Takes every item out of the open chest screen (into nothing: the test only counts) and closes it. Returns how many. */
    private static int takeAllAndClose(ServerPlayer player) {
        int n = 0;
        for (Slot slot : player.containerMenu.slots) {
            if (slot.container instanceof Inventory) continue;
            n += slot.getItem().getCount();
            slot.set(ItemStack.EMPTY);
        }
        player.closeContainer();
        return n;
    }

    private static void refused(GameTestHelper h, ServerPlayer player, String who) {
        use(h, player, CHEST);
        check(itemsShown(player) == -1, "the sealed Legendary chest opened for " + who);
    }

    @GameTest(template = EMPTY)
    public void a_sealed_legendary_chest_refuses_all_but_creative_players_and_opens_once_for_each_when_the_boss_dies(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        CopyIndex index = CopyIndex.get(level);
        DungeonCopy copy = copyWithChest(h, false);
        try {
            ServerPlayer a = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
            ServerPlayer b = MockPlayers.serverPlayer(h, GameType.ADVENTURE);
            ServerPlayer creative = MockPlayers.serverPlayer(h, GameType.CREATIVE);
            ServerPlayer sneaking = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
            sneaking.setShiftKeyDown(true);
            check(index.isSealed(copy.id()), "the new copy is not sealed");
            for (int i = 0; i < 3; i++) {
                refused(h, a, "a survival player");
                refused(h, b, "an adventure player");
                refused(h, sneaking, "a sneaking player");
            }

            use(h, creative, CHEST);
            check(itemsShown(creative) > 0, "a creative player could not open the sealed chest (D223): " + itemsShown(creative));
            creative.closeContainer();
            check(index.isSealed(copy.id()), "a creative player's open unsealed the chest");
            refused(h, a, "a survival player after a creative player opened it");

            CopySeals.bossSlain(level, copy.id());
            use(h, a, CHEST);
            int first = itemsShown(a);
            check(first > 0, "the unsealed chest gave the first player nothing (" + first + "): the sealed clicks took their loot");
            check(takeAllAndClose(a) == first, "the items taken differ from the items shown");
            use(h, a, CHEST);
            check(itemsShown(a) == 0, "a second open gave the same player loot again: " + itemsShown(a));
            a.closeContainer();
            use(h, b, CHEST);
            int second = itemsShown(b);
            check(second > 0, "the second player got no loot of their own after the first emptied theirs");
            b.closeContainer();

            CopySeals.bossReturned(level, copy.id());
            refused(h, a, "a player after the boss's return");
            refused(h, b, "the second player after the boss's return");

            CopySeals.puzzleSolved(level, copy.id());
            use(h, b, CHEST);
            check(itemsShown(b) == second, "after the puzzle was solved the second player found " + itemsShown(b) + " items, not their own " + second);
            b.closeContainer();
            use(h, a, CHEST);
            check(itemsShown(a) == 0, "the boss's return gave the first player new loot: " + itemsShown(a));
            a.closeContainer();
        } finally {
            index.remove(copy.id());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void an_arena_copys_legendary_chest_is_never_sealed(GameTestHelper h) {
        CopyIndex index = CopyIndex.get(h.getLevel());
        DungeonCopy arena = copyWithChest(h, true);
        try {
            check(index.seal(arena.id()).bossAlive(), "the arena copy's boss is not alive");
            ServerPlayer player = MockPlayers.serverPlayer(h, GameType.ADVENTURE);
            use(h, player, CHEST);
            check(itemsShown(player) > 0, "an arena copy's Legendary chest did not open with its boss alive");
            player.closeContainer();
        } finally {
            index.remove(arena.id());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void sneak_breaking_the_legendary_chest_is_refused_while_a_creative_player_may(GameTestHelper h) {
        CopyIndex index = CopyIndex.get(h.getLevel());
        DungeonCopy copy = copyWithChest(h, false);
        lootrChest(h, LOOSE_CHEST); // a Lootr chest of no copy: the control
        try {
            ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
            player.setShiftKeyDown(true);
            player.gameMode.destroyBlock(h.absolutePos(CHEST));
            check(h.getBlockState(CHEST).getBlock() == ForgeRegistries.BLOCKS.getValue(LOOTR_CHEST), "a sneaking survival player broke the Legendary chest");
            CopySeals.bossSlain(h.getLevel(), copy.id());
            player.gameMode.destroyBlock(h.absolutePos(CHEST));
            check(!h.getBlockState(CHEST).isAir(), "a sneaking survival player broke the unsealed Legendary chest");
            player.gameMode.destroyBlock(h.absolutePos(LOOSE_CHEST));
            check(h.getBlockState(LOOSE_CHEST).isAir(), "Lootr kept the control chest from a sneaking player (the test proves nothing)");
            ServerPlayer creative = MockPlayers.serverPlayer(h, GameType.CREATIVE);
            creative.setShiftKeyDown(true);
            creative.gameMode.destroyBlock(h.absolutePos(CHEST));
            check(h.getBlockState(CHEST).isAir(), "a creative player could not break the Legendary chest");
        } finally {
            index.remove(copy.id());
        }
        h.succeed();
    }
}
