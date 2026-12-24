package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.DungeonBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.block.GreatTotemShardBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TotemShardBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.compat.Create;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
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
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * The Totem Shard (DBL-2d2; D201, D205, D214 to D216, D219): drops only to a silk-touch pickaxe and once per shard
 * (the great shard's two halves give one item between them), nothing to explosions, pistons or a lost support; light
 * by shape; set on the face clicked, the great shard only with room for its tip; never moved by pistons or Create's
 * contraptions; no recipe.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class TotemShardGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static void check(boolean ok, String message) {
        if (!ok) throw new GameTestAssertException(message);
    }

    private static GreatTotemShardBlock great() {
        return DungeonBlocks.GREAT_TOTEM_SHARD.get();
    }

    private static BlockState facing(Block block, Direction facing) {
        return block.defaultBlockState().setValue(TotemShardBlock.FACING, facing);
    }

    private static BlockState tipOf(BlockState base) {
        return base.setValue(GreatTotemShardBlock.PART, GreatTotemShardBlock.Part.TIP);
    }

    /** Sets a stone support and a shard growing out of it toward {@code facing}; for the great shard, its tip too. */
    private static void grow(GameTestHelper h, Block block, BlockPos rel, Direction facing) {
        h.setBlock(rel.relative(facing.getOpposite()), Blocks.STONE);
        BlockState state = facing(block, facing);
        h.setBlock(rel, state);
        if (block instanceof GreatTotemShardBlock) h.setBlock(rel.relative(facing), tipOf(state));
    }

    /** Counts, then removes, the {@code item} entities within {@code reach} of the block at {@code rel}. */
    private static int takeItems(GameTestHelper h, BlockPos rel, double reach, Item item) {
        List<ItemEntity> found = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(rel)).inflate(reach), e -> e.getItem().is(item));
        int count = found.stream().mapToInt(e -> e.getItem().getCount()).sum();
        for (ItemEntity e : found) {
            if (e.getItem().hasTag()) throw new GameTestAssertException("a dropped shard carries data: " + e.getItem().getTag());
            e.discard();
        }
        return count;
    }

    private static int shardItemsNear(GameTestHelper h, BlockPos rel, double reach) {
        int n = 0;
        for (TotemShardBlock b : DungeonBlocks.totemShards()) n += takeItems(h, rel, reach, b.asItem());
        return n;
    }

    private static ItemStack silk(Item item) {
        return TrapBaseGameTests.tool(item, Enchantments.SILK_TOUCH, 1);
    }

    private static int count(List<ItemStack> drops, Item item) {
        int n = 0;
        for (ItemStack s : drops) {
            if (!s.is(item) || s.hasTag()) throw new GameTestAssertException("an unexpected drop: " + s + " " + s.getTag());
            n += s.getCount();
        }
        return n;
    }

    /** A survival (or other) player holding {@code tool} breaks the block at {@code rel}. */
    private static void breakWith(GameTestHelper h, GameType mode, ItemStack tool, BlockPos rel) {
        ServerPlayer player = MockPlayers.serverPlayer(h, mode);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        check(player.gameMode.destroyBlock(h.absolutePos(rel)), "the player could not break the block at " + rel);
    }

    @GameTest(template = EMPTY)
    public void a_totem_shard_drops_itself_only_to_a_silk_touch_pickaxe(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        BlockPos abs = h.absolutePos(new BlockPos(2, 2, 2));
        ItemStack[] nothing = {
                ItemStack.EMPTY, new ItemStack(Items.IRON_PICKAXE), TrapBaseGameTests.tool(Items.DIAMOND_PICKAXE, Enchantments.BLOCK_FORTUNE, 3),
                TrapBaseGameTests.tool(Items.NETHERITE_PICKAXE, Enchantments.BLOCK_EFFICIENCY, 5), silk(Items.DIAMOND_SHOVEL), silk(Items.DIAMOND_AXE),
                silk(Items.DIAMOND_HOE), silk(Items.SHEARS), silk(Items.DIAMOND_SWORD), silk(Items.BOOK),
        };
        ItemStack[] silkPickaxes = {silk(Items.WOODEN_PICKAXE), silk(Items.IRON_PICKAXE), silk(Items.DIAMOND_PICKAXE), silk(Items.NETHERITE_PICKAXE)};
        for (TotemShardBlock block : DungeonBlocks.totemShards()) {
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                for (ItemStack t : nothing) {
                    List<ItemStack> drops = Block.getDrops(state, level, abs, null, player, t);
                    check(drops.isEmpty(), state + " with " + t + " dropped " + drops);
                }
                // the great shard's tip has no loot of its own: a player breaking it is given the base's (next test)
                int expected = block instanceof GreatTotemShardBlock && GreatTotemShardBlock.isTip(state) ? 0 : 1;
                for (ItemStack t : silkPickaxes) {
                    List<ItemStack> drops = Block.getDrops(state, level, abs, null, player, t);
                    check(count(drops, block.asItem()) == expected, state + " with " + t + " dropped " + drops + ", expected " + expected);
                }
            }
        }
        // players breaking the cluster and the spike: a silk-touch pickaxe gets one, a plain pickaxe and a silk-touch shovel none
        int x = 2;
        for (Block block : new Block[]{DungeonBlocks.TOTEM_SHARD_CLUSTER.get(), DungeonBlocks.TOTEM_SHARD_SPIKE.get()}) {
            ItemStack[] tools = {silk(Items.IRON_PICKAXE), new ItemStack(Items.DIAMOND_PICKAXE), silk(Items.DIAMOND_SHOVEL), ItemStack.EMPTY};
            int[] expected = {1, 0, 0, 0};
            for (int k = 0; k < tools.length; k++) {
                BlockPos rel = new BlockPos(x, 3, 4 + 5 * k);
                grow(h, block, rel, Direction.UP);
                breakWith(h, GameType.SURVIVAL, tools[k], rel);
                h.assertBlockNotPresent(block, rel);
                int got = takeItems(h, rel, 2, block.asItem());
                check(got == expected[k], block + " broken with " + tools[k] + " dropped " + got + " item(s), expected " + expected[k]);
            }
            x += 6;
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_great_totem_shard_gives_one_item_whichever_half_is_broken(GameTestHelper h) {
        GreatTotemShardBlock great = great();
        Item item = great.asItem();
        ServerLevel level = h.getLevel();
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        BlockState base = facing(great, Direction.UP);
        // the loot of both halves, asked straight: one item between them
        int both = count(Block.getDrops(base, level, h.absolutePos(new BlockPos(1, 1, 1)), null, player, TrapBaseGameTests.silkPickaxe()), item)
                + count(Block.getDrops(tipOf(base), level, h.absolutePos(new BlockPos(1, 2, 1)), null, player, TrapBaseGameTests.silkPickaxe()), item);
        check(both == 1, "the two halves' loot together gave " + both + " items");

        record Case(Direction facing, boolean breakTip, ItemStack tool, GameType mode, int expected, String what) {
        }
        List<Case> cases = List.of(
                new Case(Direction.UP, false, silk(Items.IRON_PICKAXE), GameType.SURVIVAL, 1, "the base on a floor, silk touch"),
                new Case(Direction.UP, true, silk(Items.IRON_PICKAXE), GameType.SURVIVAL, 1, "the tip on a floor, silk touch"),
                new Case(Direction.DOWN, true, silk(Items.DIAMOND_PICKAXE), GameType.SURVIVAL, 1, "the tip from a ceiling, silk touch"),
                new Case(Direction.DOWN, false, silk(Items.DIAMOND_PICKAXE), GameType.SURVIVAL, 1, "the base on a ceiling, silk touch"),
                new Case(Direction.EAST, true, silk(Items.DIAMOND_PICKAXE), GameType.SURVIVAL, 1, "the tip from a wall, silk touch"),
                new Case(Direction.NORTH, false, silk(Items.DIAMOND_PICKAXE), GameType.SURVIVAL, 1, "the base on a wall, silk touch"),
                new Case(Direction.UP, true, new ItemStack(Items.DIAMOND_PICKAXE), GameType.SURVIVAL, 0, "the tip, a plain pickaxe"),
                new Case(Direction.UP, false, new ItemStack(Items.DIAMOND_PICKAXE), GameType.SURVIVAL, 0, "the base, a plain pickaxe"),
                new Case(Direction.UP, true, silk(Items.DIAMOND_SHOVEL), GameType.SURVIVAL, 0, "the tip, a silk-touch shovel"),
                new Case(Direction.UP, true, silk(Items.DIAMOND_PICKAXE), GameType.CREATIVE, 0, "the tip, a creative player"),
                new Case(Direction.UP, false, silk(Items.DIAMOND_PICKAXE), GameType.CREATIVE, 0, "the base, a creative player"));
        for (int k = 0; k < cases.size(); k++) {
            Case c = cases.get(k);
            BlockPos rel = new BlockPos(3 + 5 * (k % 4), 4, 3 + 6 * (k / 4));
            grow(h, great, rel, c.facing());
            BlockPos tip = rel.relative(c.facing());
            breakWith(h, c.mode(), c.tool(), c.breakTip() ? tip : rel);
            h.assertBlockNotPresent(great, rel);
            h.assertBlockNotPresent(great, tip);
            int got = takeItems(h, rel, 3, item);
            check(got == c.expected(), c.what() + ": " + got + " item(s), expected " + c.expected());
        }
        // a tip left without its base (set with no updates, as a machine skipping the game's updates might leave it) gives
        // nothing: not the loot of the stone under it, nor that of a great shard's base facing another way
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        BlockPos overStone = new BlockPos(20, 6, 20), overOtherBase = new BlockPos(16, 6, 20);
        level.setBlock(h.absolutePos(overStone.below()), Blocks.STONE.defaultBlockState(), flags);
        level.setBlock(h.absolutePos(overOtherBase.below()), facing(great, Direction.NORTH), flags);
        for (BlockPos lone : new BlockPos[]{overStone, overOtherBase}) {
            level.setBlock(h.absolutePos(lone), tipOf(base), flags);
            check(h.getBlockState(lone).is(great), "the lone tip was not set");
            breakWith(h, GameType.SURVIVAL, silk(Items.DIAMOND_PICKAXE), lone);
            List<ItemEntity> any = level.getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(lone)).inflate(1.5));
            check(any.isEmpty(), "a lone tip at " + lone + " gave " + any.stream().map(e -> e.getItem().toString()).toList());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void explosions_pistons_and_a_lost_support_break_a_totem_shard_to_nothing(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        // an explosion's loot: its tool is empty
        for (TotemShardBlock block : DungeonBlocks.totemShards()) {
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                LootParams.Builder params = new LootParams.Builder(level)
                        .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(h.absolutePos(BlockPos.ZERO)))
                        .withParameter(LootContextParams.TOOL, ItemStack.EMPTY)
                        .withParameter(LootContextParams.EXPLOSION_RADIUS, 4.0F);
                List<ItemStack> drops = state.getDrops(params);
                check(drops.isEmpty(), "an explosion's loot of " + state + " gave " + drops);
            }
        }
        // a blast among the three shapes
        BlockPos blast = new BlockPos(5, 3, 5);
        grow(h, DungeonBlocks.TOTEM_SHARD_CLUSTER.get(), blast.east(), Direction.UP);
        grow(h, DungeonBlocks.TOTEM_SHARD_SPIKE.get(), blast.west(), Direction.DOWN);
        grow(h, great(), blast.north(), Direction.UP);
        BlockPos abs = h.absolutePos(blast);
        level.explode(null, abs.getX() + 0.5, abs.getY() + 0.5, abs.getZ() + 0.5, 4.0F, Level.ExplosionInteraction.TNT);
        for (TotemShardBlock block : DungeonBlocks.totemShards()) {
            h.assertBlockNotPresent(block, blast.east());
            h.assertBlockNotPresent(block, blast.west());
            h.assertBlockNotPresent(block, blast.north());
            h.assertBlockNotPresent(block, blast.north().above());
        }
        check(shardItemsNear(h, blast, 8) == 0, "the blast dropped a shard");

        // a lost support: the stone under a cluster and above a great shard (on a ceiling) taken away
        BlockPos cluster = new BlockPos(16, 2, 4), hanging = new BlockPos(20, 7, 4);
        grow(h, DungeonBlocks.TOTEM_SHARD_CLUSTER.get(), cluster, Direction.UP);
        grow(h, great(), hanging, Direction.DOWN);
        h.setBlock(cluster.below(), Blocks.AIR);
        h.setBlock(hanging.above(), Blocks.AIR);
        h.assertBlockNotPresent(DungeonBlocks.TOTEM_SHARD_CLUSTER.get(), cluster);
        h.assertBlockNotPresent(great(), hanging);
        h.assertBlockNotPresent(great(), hanging.below());
        check(shardItemsNear(h, cluster, 3) + shardItemsNear(h, hanging, 3) == 0, "a shard whose support went dropped an item");

        // pistons: each shape in front of a piston, a spike on a stone a piston pushes away, and a control piston pushing stone
        BlockState piston = Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST);
        Block[] shapes = {DungeonBlocks.TOTEM_SHARD_CLUSTER.get(), DungeonBlocks.TOTEM_SHARD_SPIKE.get(), great()};
        for (int k = 0; k < shapes.length; k++) {
            BlockPos p = new BlockPos(2, 2, 12 + 3 * k);
            h.setBlock(p, piston);
            grow(h, shapes[k], p.east(), Direction.UP);
        }
        BlockPos carried = new BlockPos(12, 2, 12);
        h.setBlock(carried, piston);
        h.setBlock(carried.east(), Blocks.STONE);
        h.setBlock(carried.east().above(), facing(DungeonBlocks.TOTEM_SHARD_SPIKE.get(), Direction.UP));
        BlockPos control = new BlockPos(12, 2, 20);
        h.setBlock(control, piston);
        h.setBlock(control.east(), Blocks.STONE);
        for (int k = 0; k < shapes.length; k++) h.setBlock(new BlockPos(2, 2, 12 + 3 * k).west(), Blocks.REDSTONE_BLOCK);
        h.setBlock(carried.west(), Blocks.REDSTONE_BLOCK);
        h.setBlock(control.west(), Blocks.REDSTONE_BLOCK);
        h.succeedWhen(() -> {
            h.assertBlockPresent(Blocks.STONE, control.east(2));
            h.assertBlockPresent(Blocks.STONE, carried.east(2));
            for (int k = 0; k < shapes.length; k++) {
                BlockPos front = new BlockPos(2, 2, 12 + 3 * k).east();
                for (TotemShardBlock b : DungeonBlocks.totemShards()) {
                    h.assertBlockNotPresent(b, front);
                    h.assertBlockNotPresent(b, front.east());
                    h.assertBlockNotPresent(b, front.above());
                    h.assertBlockNotPresent(b, front.east().above());
                }
            }
            h.assertBlockNotPresent(DungeonBlocks.TOTEM_SHARD_SPIKE.get(), carried.east().above());
            h.assertBlockNotPresent(DungeonBlocks.TOTEM_SHARD_SPIKE.get(), carried.east(2).above());
            check(shardItemsNear(h, new BlockPos(4, 2, 15), 6) + shardItemsNear(h, carried.east(), 3) == 0, "a piston's break dropped a shard");
        });
    }

    @GameTest(template = EMPTY, batch = "dbl_totem_shard_light")
    public void a_totem_shard_gives_light_by_its_shape(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int[] light = {DungeonBlocks.CLUSTER_LIGHT, DungeonBlocks.SPIKE_LIGHT, DungeonBlocks.GREAT_LIGHT};
        check(light[0] == 7 && light[1] == 10 && light[2] == 13, "the light by shape is not 7, 10 and 13 (D219)");
        List<TotemShardBlock> blocks = DungeonBlocks.totemShards();
        for (int k = 0; k < 3; k++) {
            for (BlockState s : blocks.get(k).getStateDefinition().getPossibleStates()) {
                check(s.getLightEmission(level, h.absolutePos(BlockPos.ZERO)) == light[k], s + " gives light " + s.getLightEmission(level, h.absolutePos(BlockPos.ZERO)));
            }
        }
        // in the world, spaced so none reaches another's block above its own level: the light at each is its own
        BlockPos[] at = {new BlockPos(1, 3, 2), new BlockPos(11, 3, 2), new BlockPos(22, 3, 2)};
        for (int k = 0; k < 3; k++) grow(h, blocks.get(k), at[k], Direction.UP);
        h.succeedWhen(() -> {
            for (int k = 0; k < 3; k++) {
                int got = level.getBrightness(LightLayer.BLOCK, h.absolutePos(at[k]));
                check(got == light[k], blocks.get(k) + " lights its block to " + got + ", expected " + light[k]);
            }
            int tip = level.getBrightness(LightLayer.BLOCK, h.absolutePos(at[2].above()));
            check(tip == light[2], "the great shard's tip lights its block to " + tip);
        });
    }

    @GameTest(template = EMPTY)
    public void a_totem_shard_is_set_on_the_face_clicked_and_the_great_shard_needs_room(GameTestHelper h) {
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        TotemShardBlock cluster = DungeonBlocks.TOTEM_SHARD_CLUSTER.get(), spike = DungeonBlocks.TOTEM_SHARD_SPIKE.get();
        GreatTotemShardBlock great = great();

        // the cluster on a floor, the spike on a wall, the great shard hanging from a ceiling and out from a wall
        record Set(Block block, BlockPos support, Direction face) {
        }
        List<Set> sets = List.of(new Set(cluster, new BlockPos(2, 2, 2), Direction.UP), new Set(spike, new BlockPos(6, 3, 2), Direction.NORTH),
                new Set(spike, new BlockPos(10, 6, 2), Direction.DOWN), new Set(great, new BlockPos(14, 7, 2), Direction.DOWN),
                new Set(great, new BlockPos(18, 3, 4), Direction.EAST), new Set(great, new BlockPos(2, 2, 8), Direction.UP));
        for (Set s : sets) {
            BlockPos at = s.support().relative(s.face());
            ItemStack stack = new ItemStack(s.block(), 2);
            InteractionResult result = use(h, player, stack, s.support(), s.face(), Blocks.STONE);
            check(result.consumesAction(), s.block() + " on face " + s.face() + " was refused: " + result);
            check(stack.getCount() == 1, "placing used " + (2 - stack.getCount()) + " items");
            BlockState placed = h.getBlockState(at);
            check(placed.is(s.block()) && placed.getValue(TotemShardBlock.FACING) == s.face(), "on face " + s.face() + " the block is " + placed);
            if (s.block() == great) {
                check(!GreatTotemShardBlock.isTip(placed), "the clicked block is not the base: " + placed);
                BlockState tip = h.getBlockState(at.relative(s.face()));
                check(tip.is(great) && GreatTotemShardBlock.isTip(tip) && tip.getValue(TotemShardBlock.FACING) == s.face(), "the great shard's tip is " + tip);
            }
        }

        // no room for the tip: refused, nothing set, the item kept, the block in the way untouched
        BlockPos support = new BlockPos(6, 2, 8);
        h.setBlock(support.above(2), Blocks.GLASS);
        ItemStack stack = new ItemStack(great, 1);
        check(!use(h, player, stack, support, Direction.UP, Blocks.STONE).consumesAction(), "a great shard was set with glass where its tip goes");
        check(stack.getCount() == 1, "the refused great shard used its item");
        h.assertBlockNotPresent(great, support.above());
        h.assertBlockPresent(Blocks.GLASS, support.above(2));
        // the top of the world: no room for a tip above the last block
        ServerLevel level = h.getLevel();
        BlockPos top = h.absolutePos(new BlockPos(10, 0, 8)).atY(level.getMaxBuildHeight() - 2);
        level.setBlock(top, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        try {
            ItemStack high = new ItemStack(great, 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, high);
            InteractionResult r = high.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(top).add(0, 0.5, 0), Direction.UP, top, false)));
            check(!r.consumesAction() && high.getCount() == 1, "a great shard was set at the top of the world: " + r);
            check(!level.getBlockState(top.above()).is(great), "a great shard stands at the top of the world");
            // the control: a cluster there needs no room above and is set
            ItemStack small = new ItemStack(cluster, 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, small);
            check(small.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(top).add(0, 0.5, 0), Direction.UP, top, false))).consumesAction(),
                    "the control cluster at the top of the world was refused");
        } finally {
            level.setBlock(top.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(top, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }

        // a support with no sturdy face: the top of a fence post
        BlockPos fence = new BlockPos(14, 2, 8);
        ItemStack onFence = new ItemStack(spike, 1);
        check(!use(h, player, onFence, fence, Direction.UP, Blocks.OAK_FENCE).consumesAction(), "a spike was set on a fence post");
        check(onFence.getCount() == 1, "the refused spike used its item");
        h.assertBlockNotPresent(spike, fence.above());

        // in water, it holds the water
        BlockPos wet = new BlockPos(18, 2, 12);
        h.setBlock(wet.above(), Blocks.WATER);
        check(use(h, player, new ItemStack(cluster, 1), wet, Direction.UP, Blocks.STONE).consumesAction(), "a cluster could not be set in water");
        check(h.getBlockState(wet.above()).getValue(TotemShardBlock.WATERLOGGED), "a cluster set in water is not waterlogged");
        h.succeed();
    }

    /** A player uses {@code stack} on face {@code face} of a {@code supportBlock} set at {@code support}. */
    private static InteractionResult use(GameTestHelper h, ServerPlayer player, ItemStack stack, BlockPos support, Direction face, Block supportBlock) {
        h.setBlock(support, supportBlock);
        BlockPos abs = h.absolutePos(support);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        Vec3 hit = Vec3.atCenterOf(abs).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
        return stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, abs, false)));
    }

    @GameTest(template = EMPTY)
    public void a_totem_shard_is_mined_as_amethyst_and_never_moved(GameTestHelper h) throws ReflectiveOperationException {
        ServerLevel level = h.getLevel();
        BlockPos abs = h.absolutePos(new BlockPos(1, 1, 1));
        for (TotemShardBlock block : DungeonBlocks.totemShards()) {
            check(block.getExplosionResistance() == 1.5F, block + " resists blasts as " + block.getExplosionResistance());
            for (BlockState s : block.getStateDefinition().getPossibleStates()) {
                check(s.getPistonPushReaction() == PushReaction.DESTROY, s + " is not broken by pistons");
                check(s.is(TrapBlocks.CREATE_NON_MOVABLE), s + " is not in create:non_movable");
                check(s.is(BlockTags.MINEABLE_WITH_PICKAXE), s + " is not mined with a pickaxe");
                check(!s.is(TrapBlocks.TAG), s + " is in the trap tag");
                check(s.requiresCorrectToolForDrops(), s + " does not need its tool");
                check(s.getDestroySpeed(level, abs) == 1.5F, s + " has hardness " + s.getDestroySpeed(level, abs));
            }
        }
        // Create's own answer: no contraption picks up a shard; an amethyst cluster (the control) may be moved
        BlockPos shard = new BlockPos(4, 2, 4), amethyst = new BlockPos(8, 2, 4), greatAt = new BlockPos(12, 2, 4);
        grow(h, DungeonBlocks.TOTEM_SHARD_SPIKE.get(), shard, Direction.UP);
        grow(h, great(), greatAt, Direction.UP);
        h.setBlock(amethyst.below(), Blocks.STONE);
        h.setBlock(amethyst, Blocks.AMETHYST_CLUSTER);
        check(!Create.createSaysMovementAllowed(level, h.absolutePos(shard)), "Create may move a Totem Shard");
        check(!Create.createSaysMovementAllowed(level, h.absolutePos(greatAt)), "Create may move a great shard's base");
        check(!Create.createSaysMovementAllowed(level, h.absolutePos(greatAt.above())), "Create may move a great shard's tip");
        check(Create.createSaysMovementAllowed(level, h.absolutePos(amethyst)), "the control: Create may not move an amethyst cluster");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_totem_shard_has_no_recipe(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int checked = 0;
        for (Recipe<?> recipe : level.getRecipeManager().getRecipes()) {
            checked++;
            ItemStack out = recipe.getResultItem(level.registryAccess());
            for (TotemShardBlock b : DungeonBlocks.totemShards()) {
                check(!out.is(b.asItem()), recipe.getId() + " makes " + out);
            }
        }
        check(checked > 100, "only " + checked + " recipes were found: the recipe list was not read");
        h.succeed();
    }
}
