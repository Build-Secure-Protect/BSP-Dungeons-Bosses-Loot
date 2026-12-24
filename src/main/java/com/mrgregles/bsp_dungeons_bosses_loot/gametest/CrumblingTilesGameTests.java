package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.CrumblingTilesBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * Crumbling Tiles (DBL-2e2; Trap Blocks brief, section 3 and its GameTests list): a player standing on a tile cracks it
 * after the delay and the touching tiles follow; the rubble leaves no block and no item; a tile reforms after the wait,
 * only once its space is clear; mobs, items and creative players set nothing off; an unarmed tile does nothing.
 *
 * <p>Each test builds a pit: a stone floor at y 1 and the tiles at y 5, so a player on a tile drops 4 blocks.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class CrumblingTilesGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final int TILE_Y = 5;

    static BlockState tile(boolean armed) {
        return TrapBlocks.CRUMBLING_TILES.get().defaultBlockState().setValue(TrapBlock.ARMED, armed);
    }

    private static void floor(GameTestHelper h) {
        for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
    }

    /** The player is put on top of the tile at {@code rel} and settles onto it, as a step does: the game calls the tile's stepOn. */
    static void standOn(GameTestHelper h, ServerPlayer player, BlockPos rel) {
        BlockPos abs = h.absolutePos(rel);
        player.setPos(abs.getX() + 0.5, abs.getY() + 1.0, abs.getZ() + 0.5);
        player.move(MoverType.SELF, new Vec3(0, -0.05, 0));
        if (!player.onGround()) throw new GameTestAssertException("the player did not land on the tile at " + rel);
    }

    private static BlockState at(GameTestHelper h, BlockPos rel) {
        return h.getBlockState(rel);
    }

    private static void expectIntact(GameTestHelper h, BlockPos rel, String what) {
        BlockState s = at(h, rel);
        if (!s.is(TrapBlocks.CRUMBLING_TILES.get()) || CrumblingTilesBlock.isBroken(s) || s.getValue(CrumblingTilesBlock.CRACKS) != 0) {
            throw new GameTestAssertException(what + " should be whole and uncracked, but is " + s);
        }
    }

    private static void expectCracking(GameTestHelper h, BlockPos rel, int atLeast, String what) {
        BlockState s = at(h, rel);
        if (!s.is(TrapBlocks.CRUMBLING_TILES.get()) || CrumblingTilesBlock.isBroken(s) || s.getValue(CrumblingTilesBlock.CRACKS) < atLeast) {
            throw new GameTestAssertException(what + " should be cracking (stage " + atLeast + " or more) and not yet broken, but is " + s);
        }
    }

    private static void expectBroken(GameTestHelper h, BlockPos rel, String what) {
        BlockState s = at(h, rel);
        if (!s.is(TrapBlocks.CRUMBLING_TILES.get()) || !CrumblingTilesBlock.isBroken(s)) throw new GameTestAssertException(what + " should be broken, but is " + s);
        if (!s.getCollisionShape(h.getLevel(), h.absolutePos(rel)).isEmpty()) throw new GameTestAssertException(what + " is broken but still has a shape");
    }

    static AABB box(GameTestHelper h) {
        BlockPos a = h.absolutePos(BlockPos.ZERO), b = h.absolutePos(new BlockPos(23, 9, 23));
        return new AABB(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()),
                Math.max(a.getX(), b.getX()) + 1, Math.max(a.getY(), b.getY()) + 1, Math.max(a.getZ(), b.getZ()) + 1);
    }

    @GameTest(template = EMPTY)
    public void a_tile_a_player_stands_on_cracks_and_breaks_after_a_second_and_the_touching_tiles_follow(GameTestHelper h) {
        floor(h);
        // a row of three touching tiles, an unarmed tile touching the first, and a tile of another patch two blocks away
        BlockPos first = new BlockPos(4, TILE_Y, 6), second = first.east(), third = first.east(2), unarmed = first.north(), apart = first.south(2);
        for (BlockPos p : new BlockPos[]{first, second, third, apart}) h.setBlock(p, tile(true));
        h.setBlock(unarmed, tile(false));
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        player.setShiftKeyDown(true); // sneaking does not stop it
        h.startSequence()
                .thenExecute(() -> standOn(h, player, first))
                // the first starts at once; the second 5 ticks later; the third 5 after that; each breaks 20 ticks after it starts
                .thenExecuteAfter(2, () -> {
                    expectCracking(h, first, 1, "the tile stood on");
                    expectIntact(h, second, "the touching tile, before the spread");
                })
                .thenExecuteAfter(6, () -> {
                    expectCracking(h, second, 1, "the touching tile, after the spread");
                    expectIntact(h, third, "the tile two along, before its spread");
                })
                .thenExecuteAfter(9, () -> {
                    expectCracking(h, first, 3, "the tile stood on, just before the second is up");
                    expectCracking(h, third, 1, "the tile two along");
                })
                .thenExecuteAfter(6, () -> {
                    expectBroken(h, first, "the tile stood on, after a second");
                    expectCracking(h, second, 1, "the touching tile, a quarter second behind");
                })
                .thenExecuteAfter(17, () -> {
                    expectBroken(h, second, "the touching tile");
                    expectBroken(h, third, "the tile two along");
                    expectIntact(h, apart, "the tile of another patch");
                    expectIntact(h, unarmed, "the unarmed tile touching the patch");
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void the_rubble_breaks_to_nothing_where_it_lands(GameTestHelper h) {
        floor(h);
        // one tile over bare floor, one over a snow layer (a block a falling block may land in), one over a torch
        BlockPos overFloor = new BlockPos(4, TILE_Y, 4), overSnow = new BlockPos(9, TILE_Y, 4), overTorch = new BlockPos(14, TILE_Y, 4);
        for (BlockPos p : new BlockPos[]{overFloor, overSnow, overTorch}) h.setBlock(p, tile(true));
        BlockPos snow = new BlockPos(9, 2, 4), torch = new BlockPos(14, 2, 4);
        h.setBlock(snow, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 1));
        h.setBlock(torch, Blocks.TORCH);
        // the rubble block itself, set by a command, does not stay either
        BlockPos commanded = new BlockPos(20, 2, 20);
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        h.startSequence()
                .thenExecute(() -> {
                    standOn(h, player, overFloor);
                    standOn(h, player, overSnow);
                    standOn(h, player, overTorch);
                    h.setBlock(commanded, TrapBlocks.CRUMBLING_TILES_RUBBLE.get());
                })
                .thenExecuteAfter(21, () -> {
                    List<FallingBlockEntity> falling = h.getLevel().getEntitiesOfClass(FallingBlockEntity.class, box(h),
                            e -> e.getBlockState().is(TrapBlocks.CRUMBLING_TILES_RUBBLE.get()));
                    if (falling.size() != 3) throw new GameTestAssertException("expected 3 pieces of falling rubble, saw " + falling.size());
                })
                .thenWaitUntil(() -> {
                    if (!h.getLevel().getEntitiesOfClass(FallingBlockEntity.class, box(h)).isEmpty()) throw new GameTestAssertException("rubble still falling");
                })
                .thenExecuteAfter(5, () -> {
                    for (BlockPos p : new BlockPos[]{overFloor, overSnow, overTorch}) expectBroken(h, p, "the tile at " + p);
                    for (int x = 0; x < 24; x++) for (int y = 0; y < 10; y++) for (int z = 0; z < 24; z++) {
                        BlockPos p = new BlockPos(x, y, z);
                        if (at(h, p).is(TrapBlocks.CRUMBLING_TILES_RUBBLE.get())) throw new GameTestAssertException("a rubble block stands at " + p);
                    }
                    h.assertBlockState(snow, s -> s.is(Blocks.SNOW) && s.getValue(SnowLayerBlock.LAYERS) == 1, () -> "the snow layer under a tile changed");
                    h.assertBlockPresent(Blocks.TORCH, torch);
                    // only items no older than the test: the test world keeps its entities between runs, and an item left
                    // by an earlier run can load into the box after the test's space was cleared
                    List<ItemEntity> items = h.getLevel().getEntitiesOfClass(ItemEntity.class, box(h), e -> e.getAge() <= h.getTick() + 1);
                    if (!items.isEmpty()) throw new GameTestAssertException("the rubble dropped " + items.size() + " item(s): " + items.get(0).getItem());
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 1400)
    public void a_broken_tile_reforms_after_a_minute_only_once_its_space_is_clear(GameTestHelper h) {
        floor(h);
        BlockPos clear = new BlockPos(4, TILE_Y, 4), taken = new BlockPos(10, TILE_Y, 4);
        h.setBlock(clear, tile(true));
        h.setBlock(taken, tile(true));
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        ArmorStand[] stand = new ArmorStand[1];
        h.startSequence()
                .thenExecute(() -> {
                    standOn(h, player, clear);
                    standOn(h, player, taken);
                })
                .thenExecuteAfter(30, () -> {
                    expectBroken(h, clear, "the first tile");
                    expectBroken(h, taken, "the second tile");
                    // something now stands in the second tile's space
                    stand[0] = h.spawn(EntityType.ARMOR_STAND, new Vec3(10.5, TILE_Y, 4.5));
                    stand[0].setNoGravity(true);
                })
                .thenExecuteAfter(1160, () -> { // 10 ticks before the reform is due
                    expectBroken(h, clear, "the first tile, before the minute is up");
                    expectBroken(h, taken, "the second tile, before the minute is up");
                })
                .thenExecuteAfter(45, () -> { // 15 ticks after it was due
                    expectIntact(h, clear, "the tile whose space is clear, after a minute");
                    if (!TrapBlock.isArmed(at(h, clear))) throw new GameTestAssertException("the reformed tile is no longer armed");
                    expectBroken(h, taken, "the tile with an armor stand in its space");
                    stand[0].discard();
                })
                // it looks again every second: 20 ticks after the first try
                .thenExecuteAfter(25, () -> expectIntact(h, taken, "the second tile, once its space is clear"))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 120)
    public void mobs_items_and_creative_players_do_not_crack_a_tile(GameTestHelper h) {
        floor(h);
        BlockPos mobTile = new BlockPos(4, TILE_Y, 4), itemTile = new BlockPos(10, TILE_Y, 4), creativeTile = new BlockPos(16, TILE_Y, 4);
        for (BlockPos p : new BlockPos[]{mobTile, itemTile, creativeTile}) h.setBlock(p, tile(true));
        // a glass cell keeps the zombie on its tile
        for (int y = TILE_Y + 1; y <= TILE_Y + 2; y++) {
            for (BlockPos side : new BlockPos[]{mobTile.north(), mobTile.south(), mobTile.east(), mobTile.west()}) h.setBlock(side.atY(y), Blocks.GLASS);
        }
        h.setBlock(mobTile.above(3), Blocks.GLASS);
        Zombie zombie = h.spawn(EntityType.ZOMBIE, mobTile.above());
        ItemEntity item = new ItemEntity(h.getLevel(), h.absolutePos(itemTile).getX() + 0.5, h.absolutePos(itemTile).getY() + 1.2,
                h.absolutePos(itemTile).getZ() + 0.5, new ItemStack(Items.COBBLESTONE));
        item.setPickUpDelay(32767);
        h.getLevel().addFreshEntity(item);
        ServerPlayer creative = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        h.onEachTick(() -> standOn(h, creative, creativeTile));
        h.runAtTickTime(60, () -> {
            if (!zombie.isAlive() || !zombie.onGround() || !zombie.blockPosition().equals(h.absolutePos(mobTile.above()))) {
                throw new GameTestAssertException("the zombie is not standing on its tile");
            }
            if (!item.isAlive() || !item.onGround()) throw new GameTestAssertException("the item is not lying on its tile");
            expectIntact(h, mobTile, "the tile under a zombie");
            expectIntact(h, itemTile, "the tile under a dropped item");
            expectIntact(h, creativeTile, "the tile under a creative player");
            for (BlockPos p : new BlockPos[]{mobTile, itemTile, creativeTile}) {
                if (h.getLevel().getBlockTicks().hasScheduledTick(h.absolutePos(p), TrapBlocks.CRUMBLING_TILES.get())) {
                    throw new GameTestAssertException("the tile at " + p + " has a tick waiting");
                }
            }
            zombie.discard();
            item.discard();
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 120)
    public void an_unarmed_tile_does_nothing(GameTestHelper h) {
        floor(h);
        BlockPos rel = new BlockPos(6, TILE_Y, 6);
        h.setBlock(rel, tile(false));
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        h.onEachTick(() -> standOn(h, player, rel));
        h.runAtTickTime(60, () -> {
            expectIntact(h, rel, "an unarmed tile stood on for three seconds");
            if (TrapBlock.isArmed(at(h, rel))) throw new GameTestAssertException("the unarmed tile became armed");
            h.succeed();
        });
    }
}
