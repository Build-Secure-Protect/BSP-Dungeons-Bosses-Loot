package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.TrapSpot;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRolls;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonFile;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.CrumblingTilesBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.MemoryStoneBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.MirrorShadeBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.PendulumBladeBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.SandSpoutBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.SealingDoorBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.SealingLeverBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.SealingPlateBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapReturns;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.WatcherStatueBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.wholeBox;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.Copy;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.chunksOf;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.far;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.hold;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.release;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.seedFor;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.structure;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.LandFluidSealGameTests.set;

/**
 * Traps come back with the boss (DBL-3d; D116, D125, D128): at the boss's return every trap spot of the copy whose block
 * is gone (or empty, or the dungeon's own leftovers) gets its trap back as the copy wrote it, armed and marked restored,
 * so it drops nothing even to silk touch; a spot still holding its trap is left as it is; a spot holding any other block
 * (a player's) is left alone; a two-block trap comes back whole or not at all; a trap a creature stands in waits until
 * it moves; land not loaded is never loaded, and its traps come back when its chunk loads.
 *
 * <p>The tests in the test box register keyless copies with every trap kind; the two with a real copy stand in far land
 * as in {@link DungeonStructureGameTests} (slots 17 and 18 of its strips), in its batch.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public class TrapReturnGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    // ---- watching chunks load and unload (the return may load none) -------------------------------------------------

    private static final Set<Long> WATCHED = ConcurrentHashMap.newKeySet();
    private static final Set<Long> LOADED = ConcurrentHashMap.newKeySet();
    private static final Set<Long> UNLOADED = ConcurrentHashMap.newKeySet();

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel && event.getChunk() instanceof LevelChunk c && WATCHED.contains(c.getPos().toLong()) && LOADED.add(c.getPos().toLong())) {
            BspDungeonsBossesLoot.LOGGER.info("DBL-3d test: the watched chunk {} loaded", c.getPos(), new Throwable("loaded here"));
        }
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel && event.getChunk() instanceof LevelChunk c && WATCHED.contains(c.getPos().toLong())) UNLOADED.add(c.getPos().toLong());
    }

    // ---- traps as a copy writes them -------------------------------------------------------------------------------

    /** One trap block as a copy writes it, at a place in the test box. */
    record Trap(BlockPos rel, BlockState state) {
    }

    static BlockState armed(Block b) {
        return b.defaultBlockState().setValue(TrapBlock.ARMED, true);
    }

    /** One of every trap kind, every block of it, as the export writes them (armed, at rest). */
    static List<Trap> everyKind() {
        List<Trap> t = new ArrayList<>();
        t.add(new Trap(new BlockPos(2, 1, 2), armed(TrapBlocks.CRUMBLING_TILES.get()).setValue(CrumblingTilesBlock.CRACKS, 0).setValue(CrumblingTilesBlock.BROKEN, false)));
        t.add(new Trap(new BlockPos(4, 1, 2), armed(TrapBlocks.FLAME_VENTS.get())));
        BlockState owl = armed(TrapBlocks.WATCHER_STATUE.get()).setValue(WatcherStatueBlock.FACING, Direction.SOUTH);
        t.add(new Trap(new BlockPos(6, 2, 2), owl.setValue(WatcherStatueBlock.HALF, DoubleBlockHalf.LOWER)));
        t.add(new Trap(new BlockPos(6, 3, 2), owl.setValue(WatcherStatueBlock.HALF, DoubleBlockHalf.UPPER)));
        t.add(new Trap(new BlockPos(9, 6, 2), armed(TrapBlocks.PENDULUM_BLADE.get()).setValue(PendulumBladeBlock.AXIS, Direction.Axis.X)));
        t.add(new Trap(new BlockPos(12, 1, 2), armed(TrapBlocks.RECALL_RUNE.get())));
        t.add(new Trap(new BlockPos(14, 2, 2), armed(TrapBlocks.MEMORY_STONE.get()).setValue(MemoryStoneBlock.FACING, Direction.SOUTH)));
        BlockState mirror = armed(TrapBlocks.MIRROR_SHADE.get()).setValue(MirrorShadeBlock.FACING, Direction.SOUTH);
        t.add(new Trap(new BlockPos(17, 2, 2), mirror.setValue(MirrorShadeBlock.HALF, DoubleBlockHalf.LOWER)));
        t.add(new Trap(new BlockPos(17, 3, 2), mirror.setValue(MirrorShadeBlock.HALF, DoubleBlockHalf.UPPER)));
        BlockState door = armed(TrapBlocks.SEALING_DOOR.get()).setValue(SealingDoorBlock.AXIS, Direction.Axis.X).setValue(SealingDoorBlock.SHUT, false);
        t.add(new Trap(new BlockPos(2, 2, 8), door.setValue(SealingDoorBlock.TOP, false)));
        t.add(new Trap(new BlockPos(2, 3, 8), door.setValue(SealingDoorBlock.TOP, true)));
        t.add(new Trap(new BlockPos(5, 1, 8), armed(TrapBlocks.SEALING_PLATE.get()).setValue(SealingPlateBlock.PRESSED, false)));
        t.add(new Trap(new BlockPos(7, 5, 8), armed(TrapBlocks.SAND_SPOUT.get()).setValue(SandSpoutBlock.POURING, false)));
        t.add(new Trap(new BlockPos(9, 3, 8), armed(TrapBlocks.SEALING_LEVER.get()).setValue(SealingLeverBlock.FACING, Direction.SOUTH).setValue(SealingLeverBlock.LIT, false)));
        return t;
    }

    static Direction facingOf(BlockState s) {
        if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return s.getValue(BlockStateProperties.HORIZONTAL_FACING);
        if (s.hasProperty(BlockStateProperties.HORIZONTAL_AXIS)) return s.getValue(BlockStateProperties.HORIZONTAL_AXIS) == Direction.Axis.X ? Direction.EAST : Direction.SOUTH;
        return Direction.NORTH;
    }

    /** The spot of a trap, keeping the state it was written in. */
    static TrapSpot spot(GameTestHelper h, Trap t) {
        return new TrapSpot(h.absolutePos(t.rel()), BuiltInRegistries.BLOCK.getKey(t.state().getBlock()), facingOf(t.state()), "", t.state());
    }

    static List<TrapSpot> spots(GameTestHelper h, List<Trap> traps) {
        return traps.stream().map(t -> spot(h, t)).toList();
    }

    static BlockState restored(BlockState s) {
        return s.setValue(TrapBlock.ARMED, true).setValue(TrapBlock.RESTORED, true);
    }

    /** Sets every trap as the copy wrote it, with no placing logic. */
    static void write(GameTestHelper h, List<Trap> traps) {
        for (Trap t : traps) set(h.getLevel(), h.absolutePos(t.rel()), t.state());
    }

    /** Clears the test box to air with no drops or updates, and forgets the copy. */
    static void tidy(GameTestHelper h, DungeonCopy copy) {
        CopyIndex.get(h.getLevel()).remove(copy.id());
        BoundingBox b = wholeBox(h);
        for (BlockPos p : BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) {
            if (!h.getLevel().getBlockState(p).isAir()) set(h.getLevel(), p, Blocks.AIR.defaultBlockState());
        }
    }

    static List<ItemStack> silkDrops(GameTestHelper h, BlockState s, BlockPos abs) {
        return Block.getDrops(s, h.getLevel(), abs, null, null, TrapBaseGameTests.silkPickaxe());
    }

    /** The item entities of {@code item} near {@code abs} that are not in {@code before} (items older than the step are ignored). */
    static int newItems(GameTestHelper h, BlockPos abs, Item item, Set<UUID> before) {
        int n = 0;
        for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(abs).inflate(4), e -> e.getItem().is(item))) {
            if (before.contains(e.getUUID())) continue;
            n += e.getItem().getCount();
            e.discard();
        }
        return n;
    }

    static Set<UUID> itemsNow(GameTestHelper h, BlockPos abs) {
        Set<UUID> out = new HashSet<>();
        for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(abs).inflate(4))) out.add(e.getUUID());
        return out;
    }

    // ---- the tests ---------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public void every_trap_kind_comes_back_with_the_boss_as_the_copy_wrote_it_armed_and_dropping_nothing(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        CopyIndex index = CopyIndex.get(level);
        List<Trap> traps = everyKind();
        // two spots that kept no state (copies saved before spots kept one, the dev rooms): made from block and facing
        // (the blade facing east lies along x, not its default z)
        BlockPos stoneRel = new BlockPos(12, 2, 12), bladeRel = new BlockPos(15, 6, 12);
        List<TrapSpot> all = new ArrayList<>(spots(h, traps));
        all.add(new TrapSpot(h.absolutePos(stoneRel), BuiltInRegistries.BLOCK.getKey(TrapBlocks.MEMORY_STONE.get()), Direction.WEST, ""));
        all.add(new TrapSpot(h.absolutePos(bladeRel), BuiltInRegistries.BLOCK.getKey(TrapBlocks.PENDULUM_BLADE.get()), Direction.EAST, ""));
        DungeonCopy copy = index.register(wholeBox(h), false, all, null);
        try {
            write(h, traps);
            // every trap still standing as the copy wrote it: left as it is, so each still drops its item once; the two
            // spots that kept no state were never written, so their traps come back from block and facing
            CopySeals.bossReturned(level, copy.id());
            for (Trap t : traps) check(h.getBlockState(t.rel()) == t.state(), "the return changed the standing trap at " + t.rel() + " to " + h.getBlockState(t.rel()));
            for (Trap t : traps) check(silkDrops(h, t.state(), h.absolutePos(t.rel())).size() == 1, "the copy's own trap " + t.state() + " does not drop to silk touch");
            BlockState stone = h.getBlockState(stoneRel), blade = h.getBlockState(bladeRel);
            check(stone == restored(TrapBlocks.MEMORY_STONE.get().defaultBlockState().setValue(MemoryStoneBlock.FACING, Direction.WEST)), "the stone with no state came back as " + stone);
            check(blade == restored(TrapBlocks.PENDULUM_BLADE.get().defaultBlockState().setValue(PendulumBladeBlock.AXIS, Direction.Axis.X)), "the blade with no state came back as " + blade);
            check(index.trapReturns(copy.id()).isEmpty(), "the spots looked at still wait: " + index.trapReturns(copy.id()));
            // every trap gone; some spots hold water, trap sand, grass, fire or rubble: all come back
            for (Trap t : traps) set(level, h.absolutePos(t.rel()), Blocks.AIR.defaultBlockState());
            set(level, h.absolutePos(traps.get(0).rel()), Blocks.WATER.defaultBlockState());
            set(level, h.absolutePos(traps.get(1).rel()), TrapBlocks.TRAP_SAND.get().defaultBlockState());
            set(level, h.absolutePos(traps.get(5).rel()), Blocks.GRASS.defaultBlockState());
            set(level, h.absolutePos(traps.get(11).rel()), Blocks.FIRE.defaultBlockState());
            set(level, h.absolutePos(traps.get(6).rel()), TrapBlocks.CRUMBLING_TILES_RUBBLE.get().defaultBlockState());
            CopySeals.bossReturned(level, copy.id());
            for (Trap t : traps) {
                BlockState got = h.getBlockState(t.rel());
                check(got == restored(t.state()), "at " + t.rel() + " stands " + got + ", not the trap the copy wrote, restored");
                check(silkDrops(h, got, h.absolutePos(t.rel())).isEmpty(), "the restored " + got + " drops to silk touch");
                check(Block.getDrops(got, level, h.absolutePos(t.rel()), null, null, new ItemStack(Items.DIAMOND_PICKAXE)).isEmpty(), "the restored " + got + " drops without silk touch");
            }
            check(h.getBlockState(stoneRel) == stone && h.getBlockState(bladeRel) == blade, "the restored traps with no state changed at the next return");
            check(index.trapReturns(copy.id()).isEmpty(), "spots still wait after the return: " + index.trapReturns(copy.id()));
            // each trap with a block entity has a fresh one
            for (Trap t : traps) {
                if (t.state().getBlock() instanceof net.minecraft.world.level.block.EntityBlock eb && eb.newBlockEntity(h.absolutePos(t.rel()), t.state()) != null) {
                    check(h.getBlockEntity(t.rel()) != null, "the restored " + t.state() + " has no block entity");
                }
            }
        } finally {
            tidy(h, copy);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void each_trap_spot_gives_its_item_once_to_silk_touch_and_a_players_own_trap_set_back_drops_again(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        CopyIndex index = CopyIndex.get(level);
        BlockPos stoneRel = new BlockPos(5, 2, 5);
        BlockState stone = armed(TrapBlocks.MEMORY_STONE.get()).setValue(MemoryStoneBlock.FACING, Direction.NORTH);
        BlockState owl = armed(TrapBlocks.WATCHER_STATUE.get()).setValue(WatcherStatueBlock.FACING, Direction.NORTH);
        BlockPos owlRel = new BlockPos(9, 2, 5);
        List<Trap> traps = List.of(new Trap(stoneRel, stone), new Trap(owlRel, owl.setValue(WatcherStatueBlock.HALF, DoubleBlockHalf.LOWER)),
                new Trap(owlRel.above(), owl.setValue(WatcherStatueBlock.HALF, DoubleBlockHalf.UPPER)));
        DungeonCopy copy = index.register(wholeBox(h), false, spots(h, traps), null);
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        BlockPos stoneAbs = h.absolutePos(stoneRel), owlAbs = h.absolutePos(owlRel);
        player.moveTo(stoneAbs.getX() + 0.5, stoneAbs.getY(), stoneAbs.getZ() + 2.5, 180, 0);
        player.setItemInHand(InteractionHand.MAIN_HAND, TrapBaseGameTests.silkPickaxe());
        Item stoneItem = TrapBlocks.MEMORY_STONE_ITEM.get(), owlItem = TrapBlocks.WATCHER_STATUE_ITEM.get();
        try {
            for (int x = 0; x <= 12; x++) for (int z = 2; z <= 8; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            write(h, traps);
            // the copy's own stone: one item to silk touch
            Set<UUID> before = itemsNow(h, stoneAbs);
            check(player.gameMode.destroyBlock(stoneAbs), "the player could not break the copy's stone");
            check(newItems(h, stoneAbs, stoneItem, before) == 1, "the copy's own stone did not give one item to silk touch");
            // the boss returns: the stone comes back, and gives nothing, return after return
            for (int round = 0; round < 2; round++) {
                CopySeals.bossReturned(level, copy.id());
                check(h.getBlockState(stoneRel) == restored(stone), "round " + round + ": the stone came back as " + h.getBlockState(stoneRel));
                before = itemsNow(h, stoneAbs);
                check(player.gameMode.destroyBlock(stoneAbs), "the player could not break the restored stone");
                check(h.getBlockState(stoneRel).isAir(), "the restored stone was not broken");
                check(newItems(h, stoneAbs, stoneItem, before) == 0, "round " + round + ": the restored stone gave an item to silk touch");
            }
            // the statue: the copy's own gives one; the restored one nothing, whichever half is broken
            before = itemsNow(h, owlAbs);
            check(player.gameMode.destroyBlock(owlAbs), "the player could not break the copy's statue");
            check(h.getBlockState(owlRel).isAir() && h.getBlockState(owlRel.above()).isAir(), "the statue's halves were not both broken");
            check(newItems(h, owlAbs, owlItem, before) == 1, "the copy's own statue did not give one item to silk touch");
            CopySeals.bossReturned(level, copy.id());
            check(TrapBlock.isRestored(h.getBlockState(owlRel)) && TrapBlock.isRestored(h.getBlockState(owlRel.above())), "the statue did not come back restored, both halves");
            before = itemsNow(h, owlAbs);
            check(player.gameMode.destroyBlock(owlAbs.above()), "the player could not break the restored statue's top");
            check(h.getBlockState(owlRel).isAir() && h.getBlockState(owlRel.above()).isAir(), "the restored statue's halves were not both broken");
            check(newItems(h, owlAbs, owlItem, before) == 0, "the restored statue gave an item to silk touch");
            // that return put the stone back too: still nothing to silk touch
            check(h.getBlockState(stoneRel) == restored(stone), "the stone did not come back with the statue's return: " + h.getBlockState(stoneRel));
            before = itemsNow(h, stoneAbs);
            check(player.gameMode.destroyBlock(stoneAbs), "the player could not break the restored stone");
            check(newItems(h, stoneAbs, stoneItem, before) == 0, "the restored stone gave an item to silk touch");
            // the player's own stone set back on its spot is armed (inside the copy), never restored; the return leaves it;
            // silk touch gives the player's item back
            BlockState put = TrapBaseGameTests.setDown(h, player, new ItemStack(stoneItem), stoneRel);
            check(put.is(TrapBlocks.MEMORY_STONE.get()) && put.getValue(TrapBlock.ARMED) && !put.getValue(TrapBlock.RESTORED), "the player's stone was set down as " + put);
            CopySeals.bossReturned(level, copy.id());
            check(h.getBlockState(stoneRel) == put, "the return changed the player's stone on its spot to " + h.getBlockState(stoneRel));
            player.setItemInHand(InteractionHand.MAIN_HAND, TrapBaseGameTests.silkPickaxe());
            before = itemsNow(h, stoneAbs);
            check(player.gameMode.destroyBlock(stoneAbs), "the player could not break their own stone");
            check(newItems(h, stoneAbs, stoneItem, before) == 1, "the player's own stone did not give its item back");
            // an item carrying "restored" in its block state tag sets down a trap that is not restored
            ItemStack tagged = new ItemStack(stoneItem);
            tagged.getOrCreateTagElement("BlockStateTag").putString("restored", "true");
            BlockState fromTag = TrapBaseGameTests.setDown(h, player, tagged, stoneRel);
            check(!fromTag.getValue(TrapBlock.RESTORED), "an item's block state tag set down a restored trap: " + fromTag);
        } finally {
            player.discard();
            tidy(h, copy);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_players_block_on_a_spot_is_left_alone_and_a_two_block_trap_comes_back_whole_or_not_at_all(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        CopyIndex index = CopyIndex.get(level);
        List<Trap> traps = everyKind();
        DungeonCopy copy = index.register(wholeBox(h), false, spots(h, traps), null);
        Map<BlockPos, BlockState> players = new LinkedHashMap<>();
        players.put(traps.get(0).rel(), Blocks.COBBLESTONE.defaultBlockState());                       // a tile spot built over
        players.put(traps.get(1).rel(), armed(TrapBlocks.CRUMBLING_TILES.get()));                      // another trap on a vent spot
        players.put(traps.get(6).rel(), Blocks.TORCH.defaultBlockState());                             // a torch on the stone's spot
        players.put(traps.get(3).rel(), Blocks.OAK_PLANKS.defaultBlockState());                        // the statue's top built over
        players.put(traps.get(9).rel(), Blocks.GLASS.defaultBlockState());                             // a door's bottom block
        try {
            write(h, traps);
            // every trap gone but the mirror's lower half (its own block, left standing alone): the mirror comes back whole
            for (Trap t : traps) if (t != traps.get(7)) set(level, h.absolutePos(t.rel()), Blocks.AIR.defaultBlockState());
            for (Map.Entry<BlockPos, BlockState> e : players.entrySet()) set(level, h.absolutePos(e.getKey()), e.getValue());
            CopySeals.bossReturned(level, copy.id());
            for (Map.Entry<BlockPos, BlockState> e : players.entrySet()) {
                check(h.getBlockState(e.getKey()) == e.getValue(), "the player's block at " + e.getKey() + " became " + h.getBlockState(e.getKey()));
            }
            check(h.getBlockState(traps.get(2).rel()).isAir(), "half a statue came back under the player's block: " + h.getBlockState(traps.get(2).rel()));
            for (int i : new int[]{4, 5, 7, 8, 10, 11, 12, 13}) {
                check(h.getBlockState(traps.get(i).rel()) == restored(traps.get(i).state()), "the empty spot " + traps.get(i).rel() + " holds " + h.getBlockState(traps.get(i).rel()));
            }
            check(index.trapReturns(copy.id()).isEmpty(), "spots left alone still wait: " + index.trapReturns(copy.id()));
        } catch (RuntimeException e) {
            tidy(h, copy);
            throw e;
        }
        BlockPos tile = traps.get(0).rel();
        h.startSequence()
                .thenExecute(() -> set(level, h.absolutePos(tile), Blocks.AIR.defaultBlockState()))
                .thenExecuteAfter(3, () -> {
                    // the player's block taken away: the spot stays empty until the next return
                    check(h.getBlockState(tile).isAir(), "the tile came back without a return: " + h.getBlockState(tile));
                    for (BlockPos p : List.of(traps.get(3).rel(), traps.get(9).rel())) set(level, h.absolutePos(p), Blocks.AIR.defaultBlockState());
                    CopySeals.bossReturned(level, copy.id());
                    check(h.getBlockState(tile) == restored(traps.get(0).state()), "the tile did not come back at the next return: " + h.getBlockState(tile));
                    for (int i : new int[]{2, 3, 9}) {
                        check(h.getBlockState(traps.get(i).rel()) == restored(traps.get(i).state()), "at the next return " + traps.get(i).rel() + " holds " + h.getBlockState(traps.get(i).rel()));
                    }
                    check(h.getBlockState(traps.get(1).rel()) == players.get(traps.get(1).rel()), "the other trap on the vent's spot was replaced");
                })
                .thenExecute(() -> tidy(h, copy))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_trap_a_creature_stands_in_waits_until_it_has_moved(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        CopyIndex index = CopyIndex.get(level);
        BlockPos owlRel = new BlockPos(6, 2, 6), tileRel = new BlockPos(9, 1, 6);
        BlockState owl = armed(TrapBlocks.WATCHER_STATUE.get()).setValue(WatcherStatueBlock.FACING, Direction.EAST);
        List<Trap> traps = List.of(new Trap(owlRel, owl.setValue(WatcherStatueBlock.HALF, DoubleBlockHalf.LOWER)),
                new Trap(owlRel.above(), owl.setValue(WatcherStatueBlock.HALF, DoubleBlockHalf.UPPER)),
                new Trap(tileRel, armed(TrapBlocks.CRUMBLING_TILES.get())));
        DungeonCopy copy = index.register(wholeBox(h), false, spots(h, traps), null);
        for (int x = 0; x <= 12; x++) for (int z = 3; z <= 9; z++) if (x != tileRel.getX() || z != tileRel.getZ()) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        ArmorStand stand = h.spawn(EntityType.ARMOR_STAND, owlRel);
        ArmorStand onTile = h.spawn(EntityType.ARMOR_STAND, tileRel.above());
        onTile.setNoGravity(true);
        stand.setNoGravity(true);
        h.startSequence()
                .thenExecute(() -> {
                    CopySeals.bossReturned(level, copy.id());
                    check(h.getBlockState(owlRel).isAir() && h.getBlockState(owlRel.above()).isAir(), "the statue came back in the creature standing there");
                    // a trap below a creature's feet holds nothing of it: back at once
                    check(h.getBlockState(tileRel) == restored(traps.get(2).state()), "the tile under the creature's feet stands as " + h.getBlockState(tileRel));
                    check(index.trapReturns(copy.id()).size() == 2, "the statue's spots do not wait: " + index.trapReturns(copy.id()));
                })
                .thenExecuteAfter(TrapReturns.RETRY_TICKS + 5, () -> {
                    check(h.getBlockState(owlRel).isAir(), "the statue came back while the creature still stood there");
                    BlockPos away = h.absolutePos(new BlockPos(2, 2, 6));
                    stand.teleportTo(away.getX() + 0.5, away.getY(), away.getZ() + 0.5);
                })
                .thenWaitUntil(() -> check(h.getBlockState(owlRel) == restored(traps.get(0).state()) && h.getBlockState(owlRel.above()) == restored(traps.get(1).state()),
                        "the statue has not come back since the creature moved"))
                .thenExecute(() -> {
                    check(index.trapReturns(copy.id()).isEmpty(), "the statue's spots still wait");
                    stand.discard();
                    onTile.discard();
                    tidy(h, copy);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY)
    public void the_spots_states_and_the_waiting_spots_are_saved_with_the_level(GameTestHelper h) {
        CopyIndex index = new CopyIndex();
        List<Trap> traps = everyKind();
        List<TrapSpot> all = new ArrayList<>(spots(h, traps));
        all.add(new TrapSpot(h.absolutePos(new BlockPos(12, 2, 12)), BuiltInRegistries.BLOCK.getKey(TrapBlocks.MEMORY_STONE.get()), Direction.WEST, ""));
        DungeonCopy copy = index.register(wholeBox(h), false, all, null);
        DungeonCopy other = index.register(TrapBaseGameTests.absoluteBox(h, new BlockPos(0, 20, 0), new BlockPos(5, 25, 5)), false, List.of(), null);
        check(index.trapReturns(copy.id()).isEmpty() && !index.hasTrapReturns(), "spots wait before any return");
        index.bossReturned(copy.id());
        index.bossReturned(other.id());
        check(index.trapReturns(copy.id()).equals(all.stream().map(TrapSpot::pos).toList()), "the return does not make every spot wait, in order: " + index.trapReturns(copy.id()));
        check(index.trapReturns(other.id()).isEmpty(), "a copy with no spots has spots waiting");
        index.trapReturned(copy.id(), all.get(0).pos());
        CompoundTag tag = index.save(new CompoundTag());
        // a waiting position that is no spot of the copy, and one of a copy not known, are left out when read
        ListTag returns = tag.getList("trap_returns", Tag.TAG_COMPOUND);
        check(returns.size() == 1, "the saved waiting spots are " + returns);
        long[] saved = returns.getCompound(0).getLongArray("spots");
        long[] more = java.util.Arrays.copyOf(saved, saved.length + 1);
        more[saved.length] = h.absolutePos(new BlockPos(20, 5, 20)).asLong();
        returns.getCompound(0).putLongArray("spots", more);
        CompoundTag ghost = new CompoundTag();
        ghost.putInt("copy", 999);
        ghost.putLongArray("spots", new long[]{all.get(1).pos().asLong()});
        returns.add(ghost);
        CopyIndex loaded = CopyIndex.load(tag);
        DungeonCopy back = loaded.byId(copy.id());
        check(back != null && back.spots().equals(copy.spots()), "the spots did not survive a save: " + (back == null ? null : back.spots()));
        for (int i = 0; i < traps.size(); i++) check(back.spots().get(i).state() == traps.get(i).state(), "the spot's state did not survive a save: " + back.spots().get(i));
        check(back.spots().get(traps.size()).state() == null, "a spot with no state read back with one");
        check(loaded.trapReturns(copy.id()).equals(all.subList(1, all.size()).stream().map(TrapSpot::pos).toList()), "the waiting spots read back are " + loaded.trapReturns(copy.id()));
        check(loaded.trapReturns(999).isEmpty(), "a copy not known has spots waiting");
        // a spot saved before spots kept a state reads back with none; a state of another block is never kept
        TrapSpot wrong = new TrapSpot(BlockPos.ZERO, BuiltInRegistries.BLOCK.getKey(TrapBlocks.MEMORY_STONE.get()), Direction.NORTH, "", armed(TrapBlocks.FLAME_VENTS.get()));
        check(wrong.state() == null, "a spot kept another block's state");
        // a copy forgotten no longer waits
        loaded.remove(copy.id());
        check(!loaded.hasTrapReturns(), "a removed copy's spots still wait");
        h.succeed();
    }

    // ---- a real copy, in far land ----------------------------------------------------------------------------------

    /** The kinds the rolls lay. */
    static Set<String> kinds(DungeonFile f, CopyRolls rolls) {
        Set<String> out = new HashSet<>();
        for (int i = 0; i < rolls.traps().length; i++) if (rolls.traps()[i] >= 0) out.add(f.traps.get(i).variants().get(rolls.traps()[i]).kind());
        return out;
    }

    @GameTest(template = EMPTY, timeoutTicks = 300, batch = "dbl_copy_far")
    public void a_placed_copys_traps_come_back_as_its_file_wrote_them(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos origin = far(h, 17, 0);
        DungeonFile f = DungeonStructureGameTests.file();
        long seed = seedFor(level, structure(level), new ChunkPos(origin), r -> {
            Set<String> k = kinds(f, r);
            return k.contains("sealing room") && (k.contains("watcher statue") || k.contains("mirror shade")) && k.contains("recall rune");
        });
        Copy c = new Copy(h, seed, origin, 0);
        c.placeAll();
        h.startSequence().thenExecuteAfter(2, () -> {
            try {
                DungeonCopy copy = c.registered();
                CopyIndex index = CopyIndex.get(level);
                check(copy.spots().size() >= 10, "the copy has only " + copy.spots().size() + " trap spots");
                Set<String> blocks = new HashSet<>();
                for (TrapSpot s : copy.spots()) {
                    check(s.state() != null, "the copy's spot " + s + " kept no state");
                    check(level.getBlockState(s.pos()) == s.state(), "the copy wrote " + level.getBlockState(s.pos()) + " at its spot " + s);
                    check(s.state().getValue(TrapBlock.ARMED) && !s.state().getValue(TrapBlock.RESTORED), "the copy wrote its trap as " + s.state());
                    blocks.add(s.block().getPath());
                }
                check(blocks.containsAll(List.of("sealing_door", "sealing_plate", "sand_spout", "sealing_lever", "recall_rune", "memory_stone")), "the copy's traps are " + blocks);
                // every trap gone; one spot built over by a player, one holding trap sand
                TrapSpot built = copy.spots().stream().filter(s -> s.block().getPath().equals("recall_rune")).findFirst().orElseThrow();
                TrapSpot sand = copy.spots().stream().filter(s -> s.block().getPath().equals("sealing_plate")).findFirst().orElseThrow();
                for (TrapSpot s : copy.spots()) set(level, s.pos(), Blocks.AIR.defaultBlockState());
                set(level, built.pos(), Blocks.COBBLESTONE.defaultBlockState());
                set(level, sand.pos(), TrapBlocks.TRAP_SAND.get().defaultBlockState());
                CopySeals.bossReturned(level, copy.id());
                for (TrapSpot s : copy.spots()) {
                    BlockState got = level.getBlockState(s.pos());
                    if (s == built) check(got.is(Blocks.COBBLESTONE), "the player's block on the rune's spot became " + got);
                    else check(got == restored(s.state()), "at the spot " + s + " stands " + got + ", not the copy's trap restored");
                }
                check(index.trapReturns(copy.id()).isEmpty(), "spots still wait: " + index.trapReturns(copy.id()));
            } finally {
                c.finish();
            }
        }).thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 1600, batch = "dbl_copy_far")
    public void traps_in_land_not_loaded_come_back_when_their_chunk_loads_and_the_return_loads_no_chunk(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos origin = far(h, 18, 0);
        DungeonFile f = DungeonStructureGameTests.file();
        long seed = seedFor(level, structure(level), new ChunkPos(origin), r -> {
            Set<String> k = kinds(f, r);
            k.retainAll(Set.of("crumbling tiles", "flame vents", "watcher statue", "recall rune", "mirror shade", "pendulum blade", "sealing room"));
            return k.size() >= 3;
        });
        Copy c = new Copy(h, seed, origin, 0);
        c.placeAll();
        List<ChunkPos> ring = chunksOf(c.box.inflatedBy(32));
        int[] id = {0};
        ChunkPos[] first = {null};
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    DungeonCopy copy = c.registered();
                    id[0] = copy.id();
                    check(!copy.spots().isEmpty(), "the copy has no trap spots");
                    for (TrapSpot s : copy.spots()) set(level, s.pos(), Blocks.AIR.defaultBlockState());
                    first[0] = new ChunkPos(copy.spots().get(0).pos());
                    check(copy.spots().stream().anyMatch(s -> !new ChunkPos(s.pos()).equals(first[0])), "every trap spot lies in one chunk");
                    for (ChunkPos o : ring) {
                        WATCHED.add(o.toLong());
                        LOADED.remove(o.toLong());
                        UNLOADED.remove(o.toLong());
                    }
                    for (ChunkPos o : c.chunks) release(level, o, 0);
                })
                .thenWaitUntil(() -> {
                    for (ChunkPos o : c.chunks) if (!UNLOADED.contains(o.toLong())) throw new GameTestAssertException("the copy's chunk " + o + " has not unloaded yet");
                })
                .thenExecuteAfter(2, () -> {
                    CopyIndex index = CopyIndex.get(level);
                    DungeonCopy copy = index.byId(id[0]);
                    for (ChunkPos o : ring) check(!level.getChunkSource().hasChunk(o.x, o.z), "the chunk " + o + " is loaded before the return");
                    LOADED.clear();
                    CopySeals.bossReturned(level, copy.id());
                    check(index.trapReturns(copy.id()).size() == copy.spots().stream().map(TrapSpot::pos).distinct().count(), "not every spot waits for its land: " + index.trapReturns(copy.id()));
                    check(LOADED.isEmpty(), "the return loaded " + LOADED.stream().map(ChunkPos::new).toList());
                    for (ChunkPos o : ring) check(!level.getChunkSource().hasChunk(o.x, o.z), "the return loaded the chunk " + o);
                    hold(level, first[0], 0); // the land of the first spot loads, as a player walking in loads it
                })
                .thenWaitUntil(() -> {
                    DungeonCopy copy = CopyIndex.get(level).byId(id[0]);
                    for (BlockPos p : CopyIndex.get(level).trapReturns(id[0])) if (new ChunkPos(p).equals(first[0])) throw new GameTestAssertException("a spot in the loaded chunk still waits");
                    check(copy != null, "the copy is gone");
                })
                .thenExecute(() -> {
                    CopyIndex index = CopyIndex.get(level);
                    DungeonCopy copy = index.byId(id[0]);
                    for (TrapSpot s : copy.spots()) {
                        boolean here = new ChunkPos(s.pos()).equals(first[0]);
                        if (here) check(level.getBlockState(s.pos()) == restored(s.state()), "in the chunk that loaded, the spot " + s + " holds " + level.getBlockState(s.pos()));
                        else check(index.trapReturns(id[0]).contains(s.pos()), "the spot " + s + " in land not loaded no longer waits");
                    }
                    check(LOADED.equals(Set.of(first[0].toLong())), "loading one chunk loaded " + LOADED.stream().map(ChunkPos::new).toList());
                    for (ChunkPos o : ring) if (!o.equals(first[0])) check(!level.getChunkSource().hasChunk(o.x, o.z), "the chunk " + o + " was loaded");
                    for (ChunkPos o : c.chunks) if (!o.equals(first[0])) hold(level, o, 0);
                })
                .thenWaitUntil(() -> check(CopyIndex.get(level).trapReturns(id[0]).isEmpty(), "spots still wait with all the copy's land loaded"))
                .thenExecute(() -> {
                    try {
                        DungeonCopy copy = CopyIndex.get(level).byId(id[0]);
                        for (TrapSpot s : copy.spots()) check(level.getBlockState(s.pos()) == restored(s.state()), "the spot " + s + " holds " + level.getBlockState(s.pos()));
                    } finally {
                        for (ChunkPos o : ring) WATCHED.remove(o.toLong());
                        c.finish();
                    }
                })
                .thenSucceed();
    }
}
