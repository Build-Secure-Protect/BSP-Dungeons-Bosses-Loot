package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mojang.authlib.GameProfile;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.DungeonBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock.Light;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileSteps;
import com.mrgregles.bsp_dungeons_bosses_loot.compat.Create;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyParts;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleAct;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRule;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * The Marked Tile (DBL-2d3; D204, D210, D212, D213, D218, D219): a step on a registered floor tile is reported once
 * until the player steps off, by survival and adventure players only; a wall tile answers a hand; the rule sets the
 * light and the glyph, and wrong goes dim after a second; it drops nothing, no survival player or blast breaks it, no
 * piston, contraption or drill moves or breaks it, and it has no recipe; only a creative player sets one down; nothing
 * is set on a registered tile or into an empty puzzle spot; nothing happens at a tile the copy did not register.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class MarkedTileGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final AtomicInteger RULES = new AtomicInteger();

    /** A test puzzle: its rule's id, what the rule heard, and the copy over the whole test box. */
    private record Puzzle(String id, List<PuzzleAct> heard, DungeonCopy copy) {
        void close(GameTestHelper h) {
            PuzzleRules.unregister(id);
            CopyIndex.get(h.getLevel()).remove(copy.id());
        }
    }

    /** Registers a copy over the whole test box whose puzzle spots are {@code spots} (relative), and a rule that records each act and then runs {@code also}. */
    private static Puzzle puzzle(GameTestHelper h, PuzzleRule also, BlockPos... spots) {
        return puzzle(h, CopySealGameTests.wholeBox(h), also, spots);
    }

    private static Puzzle puzzle(GameTestHelper h, net.minecraft.world.level.levelgen.structure.BoundingBox box, PuzzleRule also, BlockPos... spots) {
        String id = "dbl_test_tiles_" + RULES.incrementAndGet() + "_" + UUID.randomUUID();
        List<PuzzleAct> heard = new ArrayList<>();
        PuzzleRules.register(id, act -> {
            heard.add(act);
            if (also != null) also.acted(act);
        });
        List<BlockPos> abs = Arrays.stream(spots).map(h::absolutePos).toList();
        DungeonCopy copy = CopyIndex.get(h.getLevel()).register(box, false, List.of(), null, List.of(),
                new CopyParts(List.of(), null, null, List.of(), id, abs));
        return new Puzzle(id, heard, copy);
    }

    private static BlockState tile(Block block, Direction facing) {
        return block.defaultBlockState().setValue(MarkedTileBlock.FACING, facing);
    }

    private static MarkedTileBlock temple() {
        return DungeonBlocks.MARKED_TILE.get();
    }

    private static void tick(ServerPlayer player) {
        MinecraftForge.EVENT_BUS.post(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
    }

    /** {@code player} stands on the block at {@code rel} (dropped a little onto it, as a move does), then has their tick. */
    private static void stand(GameTestHelper h, ServerPlayer player, BlockPos rel, double dx, double dz) {
        BlockPos abs = h.absolutePos(rel);
        player.moveTo(abs.getX() + 0.5 + dx, abs.getY() + 1.0, abs.getZ() + 0.5 + dz, 0f, 0f);
        player.move(MoverType.SELF, new Vec3(0, -0.1, 0));
        check(player.onGround() && player.getOnPos().equals(abs), "the test player does not stand on " + rel + ": on " + player.getOnPos() + ", on ground " + player.onGround());
        tick(player);
    }

    private static void stand(GameTestHelper h, ServerPlayer player, BlockPos rel) {
        stand(h, player, rel, 0, 0);
    }

    private static List<BlockPos> spots(Puzzle p) {
        return p.heard().stream().map(PuzzleAct::spot).toList();
    }

    @GameTest(template = EMPTY)
    public void a_step_on_a_registered_floor_tile_counts_once_until_the_player_steps_off(GameTestHelper h) {
        for (int x = 0; x < 24; x++) for (int z = 0; z < 6; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        BlockPos a = new BlockPos(2, 1, 2), b = new BlockPos(3, 1, 2), stone = new BlockPos(5, 1, 2), unregistered = new BlockPos(7, 1, 2);
        BlockPos wall = new BlockPos(9, 1, 2), ceiling = new BlockPos(11, 1, 2), other = new BlockPos(13, 1, 2);
        for (BlockPos p : List.of(a, b, unregistered)) h.setBlock(p, tile(temple(), Direction.UP));
        h.setBlock(wall, tile(temple(), Direction.NORTH));
        h.setBlock(ceiling, tile(temple(), Direction.DOWN));
        h.setBlock(other, tile(DungeonBlocks.END_STONE_MARKED_TILE.get(), Direction.UP));
        // the copy covers x 0 to 15 of the box: a tile at x 20 is outside every copy
        BlockPos outside = new BlockPos(20, 1, 2);
        h.setBlock(outside, tile(temple(), Direction.UP));
        Puzzle p = puzzle(h, TrapBaseGameTests.absoluteBox(h, BlockPos.ZERO, new BlockPos(15, 9, 23)), null, a, b, wall, ceiling, other);
        ServerLevel level = h.getLevel();
        try {
            ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
            stand(h, player, a);
            check(spots(p).equals(List.of(h.absolutePos(a))) && p.heard().get(0).player() == player, "a step on the tile was heard as " + p.heard());
            for (int k = 0; k < 3; k++) tick(player);
            stand(h, player, a, 0.3, -0.2);
            check(p.heard().size() == 1, "standing on the tile was heard " + p.heard().size() + " times");
            // a jump is not a step off
            player.moveTo(player.getX(), player.getY() + 1.25, player.getZ());
            player.setOnGround(false);
            tick(player);
            check(MarkedTileSteps.isStanding(player), "a jump counted as stepping off");
            stand(h, player, a);
            check(p.heard().size() == 1, "landing again from a jump was heard as a new step");
            // off onto stone, then back on: a new step
            stand(h, player, stone);
            check(!MarkedTileSteps.isStanding(player), "the player standing on stone is still held on the tile");
            stand(h, player, a);
            check(p.heard().size() == 2, "stepping back on after stepping off was not heard: " + p.heard().size());
            // straight onto the next tile: that tile's step
            stand(h, player, b);
            check(spots(p).equals(List.of(h.absolutePos(a), h.absolutePos(a), h.absolutePos(b))), "stepping onto the next tile was heard as " + spots(p));
            // a second stone counts as its own tile
            stand(h, player, other);
            check(p.heard().size() == 4 && p.heard().get(3).spot().equals(h.absolutePos(other)), "the end stone tile was not heard");
            // no step: an unregistered tile, the top of a wall tile and of a ceiling tile, a tile outside every copy
            stand(h, player, unregistered);
            stand(h, player, wall);
            stand(h, player, ceiling);
            stand(h, player, outside);
            check(CopyIndex.get(level).copiesAt(h.absolutePos(outside)).isEmpty(), "the tile outside lies in a copy");
            check(p.heard().size() == 4, "a step was heard on a tile that is no registered floor tile: " + spots(p));

            // an adventure player counts
            ServerPlayer adventurer = MockPlayers.serverPlayer(h, GameType.ADVENTURE);
            stand(h, adventurer, a);
            check(p.heard().size() == 5 && p.heard().get(4).player() == adventurer, "an adventure player's step was not heard");
            // creative and spectator players and a block breaker's fake player never count
            ServerPlayer creative = MockPlayers.serverPlayer(h, GameType.CREATIVE), spectator = MockPlayers.serverPlayer(h, GameType.SPECTATOR);
            FakePlayer fake = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "dbl_test_stepper"));
            fake.setGameMode(GameType.SURVIVAL);
            for (ServerPlayer who : List.of(creative, spectator, fake)) {
                stand(h, who, b);
                stand(h, who, a);
            }
            check(p.heard().size() == 5, "a creative, spectator or fake player's step was heard: " + p.heard().stream().map(x -> x.player().getGameProfile().getName()).toList());
            // a player who turns creative on the tile is no longer held; back in survival on it, a new step
            stand(h, adventurer, a);
            adventurer.setGameMode(GameType.CREATIVE);
            tick(adventurer);
            check(!MarkedTileSteps.isStanding(adventurer), "a player turned creative is still held on the tile");
            check(p.heard().size() == 5, "a player turned creative was heard");
        } finally {
            p.close(h);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void mobs_items_arrows_and_redstone_never_count_on_a_tile(GameTestHelper h) {
        for (int x = 0; x < 12; x++) for (int z = 0; z < 12; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        BlockPos mobTile = new BlockPos(3, 1, 3), itemTile = new BlockPos(6, 1, 3), arrowTile = new BlockPos(9, 1, 3), powered = new BlockPos(3, 1, 8);
        for (BlockPos t : List.of(mobTile, itemTile, arrowTile, powered)) h.setBlock(t, tile(temple(), Direction.UP));
        // walls round each, so the creature and the item stay on their tiles
        for (BlockPos t : List.of(mobTile, itemTile, arrowTile)) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                h.setBlock(t.above().relative(d), Blocks.GLASS);
                h.setBlock(t.above(2).relative(d), Blocks.GLASS);
            }
        }
        Puzzle p = puzzle(h, null, mobTile, itemTile, arrowTile, powered);
        // the control: a survival player's step on the creature's tile is heard, then they step off
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        stand(h, player, powered);
        stand(h, player, powered.east());
        check(p.heard().size() == 1, "the control step was not heard");

        Pig pig = h.spawn(EntityType.PIG, mobTile.above());
        ItemEntity item = new ItemEntity(h.getLevel(), h.absolutePos(itemTile).getX() + 0.5, h.absolutePos(itemTile).getY() + 1.5, h.absolutePos(itemTile).getZ() + 0.5,
                new ItemStack(Items.COBBLESTONE));
        h.getLevel().addFreshEntity(item);
        Arrow arrow = new Arrow(h.getLevel(), h.absolutePos(arrowTile).getX() + 0.5, h.absolutePos(arrowTile).getY() + 2.5, h.absolutePos(arrowTile).getZ() + 0.5);
        arrow.setDeltaMovement(0, -1.5, 0);
        h.getLevel().addFreshEntity(arrow);
        // redstone beside the tile: a block of redstone, and a lever switched on and off
        h.setBlock(powered.east(), Blocks.REDSTONE_BLOCK);
        h.setBlock(powered.west(), Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACING, Direction.WEST));
        h.pullLever(powered.west());
        h.runAfterDelay(5, () -> h.pullLever(powered.west()));
        long start = h.getTick();
        h.succeedWhen(() -> {
            check(h.getTick() - start >= 60, "waiting");
            check(pig.onGround() && pig.getOnPos().equals(h.absolutePos(mobTile)), "the pig is not standing on its tile yet");
            check(item.onGround() && item.getOnPos().equals(h.absolutePos(itemTile)), "the item has not come to rest on its tile yet");
            check(arrow.position().y < h.absolutePos(arrowTile).getY() + 1.6, "the arrow has not come down to its tile yet");
            check(p.heard().size() == 1, "something that is no player was heard: " + spots(p));
            for (BlockPos t : List.of(mobTile, itemTile, arrowTile, powered)) {
                check(h.getBlockState(t).getValue(MarkedTileBlock.LIGHT) == Light.DIM, "the tile at " + t + " changed by itself");
            }
            pig.discard();
            item.discard();
            arrow.discard();
            p.close(h);
        });
    }

    private static InteractionResult hand(GameTestHelper h, ServerPlayer player, BlockPos rel, Direction face, ItemStack held) {
        BlockPos abs = h.absolutePos(rel);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        Vec3 hit = Vec3.atCenterOf(abs).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
        return player.gameMode.useItemOn(player, h.getLevel(), held, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, abs, false));
    }

    @GameTest(template = EMPTY)
    public void a_wall_tile_answers_a_hand_and_floor_and_ceiling_tiles_do_not(GameTestHelper h) {
        BlockPos wall = new BlockPos(4, 2, 4), floor = new BlockPos(6, 1, 4), ceiling = new BlockPos(8, 3, 4), unregistered = new BlockPos(10, 2, 4);
        h.setBlock(wall, tile(DungeonBlocks.BLACKSTONE_MARKED_TILE.get(), Direction.EAST));
        h.setBlock(floor, tile(temple(), Direction.UP));
        h.setBlock(ceiling, tile(temple(), Direction.DOWN));
        h.setBlock(unregistered, tile(temple(), Direction.EAST));
        Puzzle p = puzzle(h, null, wall, floor, ceiling);
        try {
            ServerPlayer survivor = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
            check(hand(h, survivor, wall, Direction.EAST, ItemStack.EMPTY).consumesAction(), "a hand on the wall tile was passed by");
            check(spots(p).equals(List.of(h.absolutePos(wall))) && p.heard().get(0).player() == survivor, "the hand was heard as " + p.heard());
            hand(h, survivor, wall, Direction.EAST, ItemStack.EMPTY);
            check(p.heard().size() == 2, "a second hand was not heard: each click counts");
            // a block held in the hand: the tile still answers, and no block is set before it
            ItemStack stone = new ItemStack(Items.STONE, 3);
            check(hand(h, survivor, wall, Direction.EAST, stone).consumesAction() && p.heard().size() == 3, "a hand holding stone was not heard");
            check(stone.getCount() == 3 && h.getBlockState(wall.east()).isAir(), "a hand on the tile set a block before it");
            ServerPlayer adventurer = MockPlayers.serverPlayer(h, GameType.ADVENTURE);
            hand(h, adventurer, wall, Direction.EAST, ItemStack.EMPTY);
            check(p.heard().size() == 4 && p.heard().get(3).player() == adventurer, "an adventure player's hand was not heard");
            // not heard: a creative player's hand, a floor tile, a ceiling tile, a wall tile the copy did not register
            ServerPlayer creative = MockPlayers.serverPlayer(h, GameType.CREATIVE);
            check(!hand(h, creative, wall, Direction.EAST, ItemStack.EMPTY).consumesAction(), "a creative player's hand was taken by the tile");
            check(!hand(h, survivor, floor, Direction.UP, ItemStack.EMPTY).consumesAction(), "a hand on a floor tile was taken");
            check(!hand(h, survivor, ceiling, Direction.DOWN, ItemStack.EMPTY).consumesAction(), "a hand on a ceiling tile was taken");
            hand(h, survivor, unregistered, Direction.EAST, ItemStack.EMPTY);
            check(p.heard().size() == 4, "a hand that should not count was heard: " + spots(p));
            check(h.getBlockState(wall).getValue(MarkedTileBlock.LIGHT) == Light.DIM, "the tile lit itself: only the rule sets it");
        } finally {
            p.close(h);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void the_rule_sets_a_tiles_light_and_glyph_and_wrong_goes_dim_after_a_second(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x < 12; x++) for (int z = 0; z < 6; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        BlockPos floor = new BlockPos(2, 1, 2), wrong = new BlockPos(4, 1, 2), relit = new BlockPos(6, 1, 2), plain = new BlockPos(8, 1, 2);
        for (BlockPos t : List.of(floor, wrong, relit)) h.setBlock(t, tile(DungeonBlocks.BASALT_MARKED_TILE.get(), Direction.UP));
        // the rule lights the tile stepped on and gives it glyph 9
        Puzzle p = puzzle(h, act -> {
            MarkedTileBlock.setLight(act.level(), act.spot(), Light.LIT);
            MarkedTileBlock.setGlyph(act.level(), act.spot(), 9);
        }, floor, wrong, relit);
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        stand(h, player, floor);
        BlockState lit = h.getBlockState(floor);
        check(lit.getValue(MarkedTileBlock.LIGHT) == Light.LIT && lit.getValue(MarkedTileBlock.GLYPH) == 9, "the rule's step left the tile as " + lit);
        // the setters refuse what is no tile, a glyph out of range, and an unloaded block (never loading it)
        check(!MarkedTileBlock.setLight(level, h.absolutePos(plain), Light.SOLVED) && h.getBlockState(plain).is(Blocks.STONE), "a stone took a tile's light");
        for (int g : new int[]{-1, MarkedTileBlock.GLYPHS}) {
            try {
                MarkedTileBlock.setGlyph(level, h.absolutePos(floor), g);
                throw new IllegalStateException("glyph " + g + " was taken");
            } catch (IllegalArgumentException expected) {
                // as it should
            }
        }
        BlockPos far = h.absolutePos(floor).offset(200_000, 0, 200_000);
        check(!level.hasChunk(far.getX() >> 4, far.getZ() >> 4), "the far chunk is loaded before the test");
        check(!MarkedTileBlock.setLight(level, far, Light.LIT) && !MarkedTileBlock.setGlyph(level, far, 3), "an unloaded block was set");
        check(!level.hasChunk(far.getX() >> 4, far.getZ() >> 4), "setting an unloaded tile loaded its chunk");
        // wrong shows for a second, then dim; a tile the rule sets again meanwhile keeps what it was set to
        check(MarkedTileBlock.setLight(level, h.absolutePos(wrong), Light.WRONG) && MarkedTileBlock.setLight(level, h.absolutePos(relit), Light.WRONG), "wrong was refused");
        long start = h.getTick();
        h.runAfterDelay(5, () -> MarkedTileBlock.setLight(level, h.absolutePos(relit), Light.HALF));
        h.runAfterDelay(MarkedTileBlock.WRONG_TICKS - 3, () -> check(h.getBlockState(wrong).getValue(MarkedTileBlock.LIGHT) == Light.WRONG, "wrong went before its second was out"));
        h.succeedWhen(() -> {
            check(h.getTick() - start > MarkedTileBlock.WRONG_TICKS + 5, "waiting");
            check(h.getBlockState(wrong).getValue(MarkedTileBlock.LIGHT) == Light.DIM, "wrong did not go dim: " + h.getBlockState(wrong));
            check(h.getBlockState(relit).getValue(MarkedTileBlock.LIGHT) == Light.HALF, "a tile set again after wrong was dimmed: " + h.getBlockState(relit));
            check(MarkedTileBlock.WRONG_TICKS == 20, "wrong shows for " + MarkedTileBlock.WRONG_TICKS + " ticks, not a second (D219)");
            p.close(h);
        });
    }

    @GameTest(template = EMPTY, batch = "dbl_marked_tile_light")
    public void a_marked_tile_has_sixteen_glyphs_five_lights_six_facings_and_lights_by_its_state(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int[] expected = {0, 4, 4, 4, 7};
        check(Light.values().length == 5 && MarkedTileBlock.GLYPHS == 16, "the tile has " + Light.values().length + " lights and " + MarkedTileBlock.GLYPHS + " glyphs");
        for (MarkedTileBlock block : DungeonBlocks.markedTiles()) {
            List<BlockState> states = block.getStateDefinition().getPossibleStates();
            check(states.size() == 6 * 16 * 5, block + " has " + states.size() + " states");
            for (BlockState s : states) {
                int light = s.getLightEmission(level, h.absolutePos(BlockPos.ZERO));
                check(light == expected[s.getValue(MarkedTileBlock.LIGHT).ordinal()], s + " gives light " + light);
            }
        }
        check(DungeonBlocks.markedTiles().stream().map(MarkedTileBlock::stone).distinct().count() == 4, "the four tiles are not four stones");
        // in the world: the air over a solved tile is lit one less than it
        BlockPos at = new BlockPos(4, 1, 4);
        h.setBlock(at, tile(temple(), Direction.UP).setValue(MarkedTileBlock.LIGHT, Light.SOLVED));
        h.succeedWhen(() -> {
            int got = level.getBrightness(LightLayer.BLOCK, h.absolutePos(at.above()));
            check(got == 6, "the air over a solved tile has block light " + got);
        });
    }

    @GameTest(template = EMPTY)
    public void a_marked_tile_drops_nothing_and_no_survival_player_or_blast_breaks_it(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos origin = h.absolutePos(BlockPos.ZERO);
        ItemStack[] tools = {ItemStack.EMPTY, new ItemStack(Items.NETHERITE_PICKAXE), TrapBaseGameTests.tool(Items.NETHERITE_PICKAXE, Enchantments.SILK_TOUCH, 1),
                TrapBaseGameTests.tool(Items.DIAMOND_PICKAXE, Enchantments.BLOCK_FORTUNE, 3), TrapBaseGameTests.tool(Items.NETHERITE_SHOVEL, Enchantments.SILK_TOUCH, 1)};
        for (MarkedTileBlock block : DungeonBlocks.markedTiles()) {
            check(block.getExplosionResistance() >= 3600000.0F, block + " resists blasts as " + block.getExplosionResistance());
            for (BlockState s : block.getStateDefinition().getPossibleStates()) {
                check(s.getDestroySpeed(level, origin) == -1.0F, s + " has hardness " + s.getDestroySpeed(level, origin));
                for (ItemStack tool : tools) {
                    LootParams.Builder params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(origin)).withParameter(LootContextParams.TOOL, tool);
                    List<ItemStack> drops = s.getDrops(params);
                    check(drops.isEmpty(), s + " drops " + drops + " to " + tool);
                }
                LootParams.Builder blast = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(origin))
                        .withParameter(LootContextParams.TOOL, ItemStack.EMPTY).withParameter(LootContextParams.EXPLOSION_RADIUS, 4.0F);
                check(s.getDrops(blast).isEmpty(), s + " drops something to a blast");
            }
        }
        // a survival player with the best pickaxe makes no headway; a creative player breaks it and gets nothing
        BlockPos mined = new BlockPos(2, 1, 2), creativeTile = new BlockPos(4, 1, 2);
        h.setBlock(mined, tile(temple(), Direction.UP));
        h.setBlock(creativeTile, tile(DungeonBlocks.END_STONE_MARKED_TILE.get(), Direction.UP));
        ServerPlayer miner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        miner.setItemInHand(InteractionHand.MAIN_HAND, TrapBaseGameTests.tool(Items.NETHERITE_PICKAXE, Enchantments.BLOCK_EFFICIENCY, 5));
        float progress = h.getBlockState(mined).getDestroyProgress(miner, level, h.absolutePos(mined));
        check(progress == 0.0F, "a survival player's pickaxe makes progress " + progress + " on a tile");
        ServerPlayer creative = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        check(creative.gameMode.destroyBlock(h.absolutePos(creativeTile)), "a creative player could not break an unregistered tile");
        h.assertBlockNotPresent(DungeonBlocks.END_STONE_MARKED_TILE.get(), creativeTile);
        // creative pick-block gives the tile's own item
        for (MarkedTileBlock block : DungeonBlocks.markedTiles()) {
            ItemStack picked = block.getCloneItemStack(level, origin, block.defaultBlockState());
            check(picked.is(block.asItem()) && block.asItem() != Items.AIR, block + " picks as " + picked);
        }
        // a blast beside a tile at no copy's spot: the tile stays, a stone as near the blast goes (not behind the tile,
        // which shields what is behind it)
        BlockPos blastTile = new BlockPos(10, 2, 10), beside = blastTile.west().north();
        h.setBlock(blastTile, tile(DungeonBlocks.BLACKSTONE_MARKED_TILE.get(), Direction.NORTH));
        h.setBlock(beside, Blocks.STONE);
        BlockPos abs = h.absolutePos(blastTile.west());
        level.explode(null, abs.getX() + 0.5, abs.getY() + 0.5, abs.getZ() + 0.5, 4.0F, Level.ExplosionInteraction.TNT);
        h.assertBlockPresent(DungeonBlocks.BLACKSTONE_MARKED_TILE.get(), blastTile);
        h.assertBlockNotPresent(Blocks.STONE, beside);
        AABB box = new AABB(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(24, 10, 24)));
        for (MarkedTileBlock block : DungeonBlocks.markedTiles()) {
            Item item = block.asItem();
            check(level.getEntitiesOfClass(ItemEntity.class, box, e -> e.getItem().is(item)).isEmpty(), "a tile's item lies in the test box");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_marked_tile_is_never_moved_by_a_piston_nor_moved_or_drilled_by_create(GameTestHelper h) throws ReflectiveOperationException {
        ServerLevel level = h.getLevel();
        for (MarkedTileBlock block : DungeonBlocks.markedTiles()) {
            for (BlockState s : block.getStateDefinition().getPossibleStates()) {
                check(s.getPistonPushReaction() == PushReaction.BLOCK, s + " does not block pistons");
                check(s.is(TrapBlocks.CREATE_NON_MOVABLE), s + " is not in create:non_movable");
                check(s.is(DungeonBlocks.CREATE_NON_BREAKABLE), s + " is not in create:non_breakable");
                check(!s.is(BlockTags.MINEABLE_WITH_PICKAXE) && !s.is(BlockTags.MINEABLE_WITH_AXE) && !s.is(BlockTags.MINEABLE_WITH_SHOVEL) && !s.is(BlockTags.MINEABLE_WITH_HOE),
                        s + " is in a mineable tag");
                check(!s.is(TrapBlocks.TAG), s + " is in the trap tag");
            }
        }
        // a piston in front of a tile at no copy's spot does not move it; a control piston pushes stone
        BlockState piston = Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST);
        BlockPos pushed = new BlockPos(2, 2, 2), control = new BlockPos(2, 2, 6);
        h.setBlock(pushed, piston);
        h.setBlock(pushed.east(), tile(temple(), Direction.UP));
        h.setBlock(control, piston);
        h.setBlock(control.east(), Blocks.STONE);
        h.setBlock(pushed.west(), Blocks.REDSTONE_BLOCK);
        h.setBlock(control.west(), Blocks.REDSTONE_BLOCK);
        // Create's own answers: no contraption takes a tile, no drill or saw breaks one (the hardness passed is a plain
        // stone's, so only the tag can refuse); stone is the control
        BlockPos createTile = new BlockPos(8, 2, 8), createStone = new BlockPos(10, 2, 8);
        h.setBlock(createTile, tile(DungeonBlocks.BASALT_MARKED_TILE.get(), Direction.UP));
        h.setBlock(createStone, Blocks.STONE);
        check(!Create.createSaysMovementAllowed(level, h.absolutePos(createTile)), "Create may move a Marked Tile");
        check(Create.createSaysMovementAllowed(level, h.absolutePos(createStone)), "the control: Create may not move stone");
        Method breakable = Class.forName("com.simibubi.create.content.kinetics.base.BlockBreakingKineticBlockEntity").getMethod("isBreakable", BlockState.class, float.class);
        for (MarkedTileBlock block : DungeonBlocks.markedTiles()) {
            check(!(Boolean) breakable.invoke(null, block.defaultBlockState(), 1.5F), "Create's drills may break " + block);
        }
        check((Boolean) breakable.invoke(null, Blocks.STONE.defaultBlockState(), 1.5F), "the control: Create's drills may not break stone");
        h.succeedWhen(() -> {
            h.assertBlockPresent(Blocks.STONE, control.east(2));
            h.assertBlockPresent(temple(), pushed.east());
            check(!h.getBlockState(pushed).getValue(PistonBaseBlock.EXTENDED), "the piston in front of the tile extended");
        });
    }

    @GameTest(template = EMPTY)
    public void a_marked_tile_has_no_recipe(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int checked = 0;
        for (Recipe<?> recipe : level.getRecipeManager().getRecipes()) {
            checked++;
            ItemStack out = recipe.getResultItem(level.registryAccess());
            for (MarkedTileBlock b : DungeonBlocks.markedTiles()) check(!out.is(b.asItem()), recipe.getId() + " makes " + out);
        }
        check(checked > 100, "only " + checked + " recipes were found: the recipe list was not read");
        h.succeed();
    }

    /** A sneaking {@code player} (so a tile's own use never takes the click) uses {@code stack} on face {@code face} of the block at {@code rel}. */
    private static InteractionResult place(GameTestHelper h, ServerPlayer player, ItemStack stack, BlockPos rel, Direction face) {
        BlockPos abs = h.absolutePos(rel);
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        Vec3 hit = Vec3.atCenterOf(abs).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
        BlockHitResult result = new BlockHitResult(hit, face, abs, false);
        check(result.getType() == HitResult.Type.BLOCK, "the test's click is no block click");
        return player.gameMode.useItemOn(player, h.getLevel(), stack, InteractionHand.MAIN_HAND, result);
    }

    @GameTest(template = EMPTY)
    public void nothing_is_set_on_a_registered_tile_or_into_an_empty_puzzle_spot(GameTestHelper h) {
        for (int x = 0; x < 24; x++) for (int z = 0; z < 14; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        BlockPos floor = new BlockPos(2, 1, 2), turned = new BlockPos(4, 1, 2), plainSpot = new BlockPos(6, 1, 2), unregistered = new BlockPos(8, 1, 2);
        BlockPos wall = new BlockPos(10, 2, 2), ceiling = new BlockPos(12, 4, 2), empty = new BlockPos(14, 1, 2), creativeFloor = new BlockPos(16, 1, 2);
        h.setBlock(floor, tile(temple(), Direction.UP));
        h.setBlock(turned, tile(temple(), Direction.NORTH));   // a tile whose glyph faces north: the air over it is not its front
        h.setBlock(plainSpot, Blocks.STONE);                    // a puzzle spot that is no tile
        h.setBlock(unregistered, tile(temple(), Direction.UP));
        h.setBlock(wall.below(), Blocks.STONE);
        h.setBlock(wall, tile(temple(), Direction.EAST));
        h.setBlock(ceiling, tile(temple(), Direction.DOWN));
        h.setBlock(ceiling.below(2), Blocks.STONE);
        h.setBlock(creativeFloor, tile(temple(), Direction.UP));
        // pistons: one pushing stone over a registered floor tile, one whose head would come over it, a control over an unregistered tile
        BlockState piston = Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST);
        BlockPos pushTile = new BlockPos(4, 1, 8), headTile = new BlockPos(4, 1, 11), controlTile = new BlockPos(10, 1, 8);
        for (BlockPos t : List.of(pushTile, headTile, controlTile)) h.setBlock(t, tile(temple(), Direction.UP));
        Puzzle p = puzzle(h, null, floor, turned, plainSpot, wall, ceiling, empty, creativeFloor, pushTile, headTile);
        try {
            ServerPlayer survivor = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
            record Try(Item item, BlockPos click, Direction face, BlockPos lands, boolean refused, String what) {
            }
            List<Try> tries = List.of(
                    new Try(Items.STONE_SLAB, floor, Direction.UP, floor.above(), true, "a slab on a floor tile"),
                    new Try(Items.WHITE_CARPET, floor, Direction.UP, floor.above(), true, "a carpet on a floor tile"),
                    new Try(Items.TORCH, floor, Direction.UP, floor.above(), true, "a torch on a floor tile"),
                    new Try(Items.STONE, wall, Direction.EAST, wall.east(), true, "a stone before a wall tile"),
                    new Try(Items.STONE, ceiling.below(2), Direction.UP, ceiling.below(), true, "a stone under a ceiling tile"),
                    new Try(Items.STONE, empty.below(), Direction.UP, empty, true, "a stone into an empty puzzle spot"),
                    new Try(Items.STONE, turned.north().below(), Direction.UP, turned.north(), true, "a stone before a tile facing north"),
                    new Try(Items.STONE, turned, Direction.UP, turned.above(), false, "a stone on a tile facing north (the control)"),
                    new Try(Items.STONE, plainSpot, Direction.UP, plainSpot.above(), false, "a stone on a puzzle spot that is no tile (the control)"),
                    new Try(Items.STONE, unregistered, Direction.UP, unregistered.above(), false, "a stone on an unregistered tile (the control)"));
            for (Try t : tries) {
                ItemStack stack = new ItemStack(t.item(), 2);
                place(h, survivor, stack, t.click(), t.face());
                boolean set = !h.getBlockState(t.lands()).isAir();
                if (t.refused()) {
                    check(!set && stack.getCount() == 2, t.what() + " was let through: " + h.getBlockState(t.lands()) + ", " + stack.getCount() + " left");
                } else {
                    check(set && stack.getCount() == 1, t.what() + " was refused");
                }
            }
            // a tile itself: a survival player and a fake player cannot set one down (it would be a block no one can
            // break); a creative player sets it facing the face clicked
            ItemStack tiles = new ItemStack(DungeonBlocks.MARKED_TILE_ITEM.get(), 2);
            check(!place(h, survivor, tiles, new BlockPos(20, 0, 8), Direction.UP).consumesAction() && tiles.getCount() == 2
                    && h.getBlockState(new BlockPos(20, 1, 8)).isAir(), "a survival player set a Marked Tile down");
            FakePlayer tileFake = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "dbl_test_tile_setter"));
            tileFake.setGameMode(GameType.SURVIVAL);
            place(h, tileFake, tiles, new BlockPos(20, 0, 8), Direction.UP);
            check(h.getBlockState(new BlockPos(20, 1, 8)).isAir() && tiles.getCount() == 2, "a fake player set a Marked Tile down");
            ServerPlayer staff = MockPlayers.serverPlayer(h, GameType.CREATIVE);
            place(h, staff, new ItemStack(DungeonBlocks.MARKED_TILE_ITEM.get()), new BlockPos(20, 0, 8), Direction.UP);
            place(h, staff, new ItemStack(DungeonBlocks.MARKED_TILE_ITEM.get()), new BlockPos(20, 1, 8), Direction.EAST);
            check(h.getBlockState(new BlockPos(20, 1, 8)).is(temple()) && h.getBlockState(new BlockPos(20, 1, 8)).getValue(MarkedTileBlock.FACING) == Direction.UP
                    && h.getBlockState(new BlockPos(21, 1, 8)).getValue(MarkedTileBlock.FACING) == Direction.EAST, "a creative player's tiles do not face the faces clicked");

            // a fake player may not; a creative player may
            FakePlayer fake = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "dbl_test_tile_placer"));
            fake.setGameMode(GameType.SURVIVAL);
            place(h, fake, new ItemStack(Items.STONE, 2), creativeFloor, Direction.UP);
            check(h.getBlockState(creativeFloor.above()).isAir(), "a fake player set a stone on a registered tile");
            ServerPlayer creative = MockPlayers.serverPlayer(h, GameType.CREATIVE);
            place(h, creative, new ItemStack(Items.STONE, 2), creativeFloor, Direction.UP);
            check(h.getBlockState(creativeFloor.above()).is(Blocks.STONE), "a creative player could not set a stone on a registered tile");
        } catch (RuntimeException e) {
            p.close(h);
            throw e;
        }
        // at the tiles' height + 1: stone pushed east over the registered tile, a bare head over the other, stone over the
        // unregistered tile (the control)
        h.setBlock(pushTile.west(2).above(), piston);
        h.setBlock(pushTile.west().above(), Blocks.STONE);
        h.setBlock(headTile.west().above(), piston);
        h.setBlock(controlTile.west(2).above(), piston);
        h.setBlock(controlTile.west().above(), Blocks.STONE);
        for (BlockPos pp : List.of(pushTile.west(2).above(), headTile.west().above(), controlTile.west(2).above())) h.setBlock(pp.west(), Blocks.REDSTONE_BLOCK);
        h.succeedWhen(() -> {
            h.assertBlockPresent(Blocks.STONE, controlTile.above());
            h.assertBlockPresent(Blocks.STONE, pushTile.west().above());
            check(h.getBlockState(pushTile.above()).isAir(), "a piston pushed a block over a registered tile");
            check(h.getBlockState(headTile.above()).isAir() && !h.getBlockState(headTile.west().above()).getValue(PistonBaseBlock.EXTENDED),
                    "a piston's head came over a registered tile");
            p.close(h);
        });
    }
}
