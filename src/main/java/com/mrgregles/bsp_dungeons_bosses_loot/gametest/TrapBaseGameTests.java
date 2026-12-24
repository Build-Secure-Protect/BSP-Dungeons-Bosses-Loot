package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

/**
 * The shared trap base (DBL-2e1), tested on the dev-run test trap (gametest/TestBlocks), which is the base and nothing
 * more: silk-touch-only drops, unarmed items, nothing from explosions, arming by the copy index when a player sets one
 * down (D115, D129), and no piston moves one. The last test holds every block in the trap tag to the same rules, so each
 * of the seven traps is checked as it arrives.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class TrapBaseGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    static TrapBlock testTrap() {
        if (TestBlocks.TEST_TRAP == null) throw new GameTestAssertException("the test blocks are not registered: run with -D" + TestBlocks.PROPERTY + "=true (build.gradle's dev runs do)");
        return TestBlocks.TEST_TRAP.get();
    }

    static ItemStack tool(net.minecraft.world.item.Item item, net.minecraft.world.item.enchantment.Enchantment enchantment, int level) {
        ItemStack stack = new ItemStack(item);
        if (enchantment != null) stack.enchant(enchantment, level);
        return stack;
    }

    static ItemStack silkPickaxe() {
        return tool(Items.DIAMOND_PICKAXE, Enchantments.SILK_TOUCH, 1);
    }

    private static List<ItemEntity> trapItemsNear(GameTestHelper h, BlockPos abs, double reach, net.minecraft.world.item.Item item) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(abs).inflate(reach), e -> e.getItem().is(item));
    }

    /** A player sets {@code stack} down on a stone block put under {@code rel}; returns the state placed. */
    static BlockState setDown(GameTestHelper h, ServerPlayer player, ItemStack stack, BlockPos rel) {
        h.setBlock(rel.below(), Blocks.STONE);
        BlockPos below = h.absolutePos(rel.below());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(below).add(0, 0.5, 0), Direction.UP, below, false);
        InteractionResult result = stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        if (!result.consumesAction()) throw new GameTestAssertException("the trap could not be set down at " + rel + ": " + result);
        return h.getBlockState(rel);
    }

    static BoundingBox absoluteBox(GameTestHelper h, BlockPos relMin, BlockPos relMax) {
        return BoundingBox.fromCorners(h.absolutePos(relMin), h.absolutePos(relMax));
    }

    @GameTest(template = EMPTY)
    public void without_silk_touch_a_trap_drops_nothing(GameTestHelper h) {
        TrapBlock trap = testTrap();
        ServerLevel level = h.getLevel();
        BlockPos rel = new BlockPos(5, 2, 5);
        BlockPos abs = h.absolutePos(rel);
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        ItemStack[] tools = {
                ItemStack.EMPTY,
                new ItemStack(Items.IRON_PICKAXE),
                tool(Items.DIAMOND_PICKAXE, Enchantments.BLOCK_FORTUNE, 3),
                tool(Items.NETHERITE_PICKAXE, Enchantments.BLOCK_EFFICIENCY, 5),
        };
        for (boolean armed : new boolean[]{false, true}) {
            BlockState state = trap.defaultBlockState().setValue(TrapBlock.ARMED, armed);
            for (ItemStack t : tools) {
                List<ItemStack> drops = Block.getDrops(state, level, abs, null, player, t);
                if (!drops.isEmpty()) throw new GameTestAssertException("armed=" + armed + " with " + t + " dropped " + drops);
            }
        }
        // a player breaking it with a plain diamond pickaxe
        h.setBlock(rel, trap.defaultBlockState().setValue(TrapBlock.ARMED, true));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        if (!player.gameMode.destroyBlock(abs)) throw new GameTestAssertException("the player could not break the trap");
        h.assertBlockNotPresent(trap, rel);
        List<ItemEntity> dropped = trapItemsNear(h, abs, 3, trap.asItem());
        if (!dropped.isEmpty()) throw new GameTestAssertException("breaking it without silk touch dropped " + dropped.size() + " item(s)");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void with_silk_touch_a_trap_drops_itself_once_and_unarmed(GameTestHelper h) {
        TrapBlock trap = testTrap();
        BlockPos rel = new BlockPos(5, 2, 5);
        BlockPos abs = h.absolutePos(rel);
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        BlockState armed = trap.defaultBlockState().setValue(TrapBlock.ARMED, true);

        List<ItemStack> drops = Block.getDrops(armed, h.getLevel(), abs, null, player, silkPickaxe());
        if (drops.size() != 1 || drops.get(0).getCount() != 1 || !drops.get(0).is(trap.asItem()) || drops.get(0).hasTag()) {
            throw new GameTestAssertException("silk touch should give exactly one plain trap item, got " + drops);
        }
        ItemStack picked = trap.getCloneItemStack(h.getLevel(), abs, armed);
        if (!picked.is(trap.asItem()) || picked.hasTag()) throw new GameTestAssertException("pick block gave " + picked + " " + picked.getTag());

        h.setBlock(rel, armed);
        player.setItemInHand(InteractionHand.MAIN_HAND, silkPickaxe());
        if (!player.gameMode.destroyBlock(abs)) throw new GameTestAssertException("the player could not break the trap");
        h.assertBlockNotPresent(trap, rel);
        List<ItemEntity> dropped = trapItemsNear(h, abs, 3, trap.asItem());
        int count = dropped.stream().mapToInt(e -> e.getItem().getCount()).sum();
        if (count != 1) throw new GameTestAssertException("expected exactly one trap item, got " + count);
        ItemStack item = dropped.get(0).getItem().copy();
        dropped.forEach(ItemEntity::discard);
        if (item.hasTag()) throw new GameTestAssertException("the dropped trap carries data: " + item.getTag());

        // no copy reaches this test's box (TestCopies empties the index; no other test registers here): set down, it is unarmed
        BlockState placed = setDown(h, player, item, new BlockPos(12, 2, 12));
        if (!placed.is(trap) || placed.getValue(TrapBlock.ARMED)) throw new GameTestAssertException("the silk-touched trap set down outside every copy is " + placed);
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void an_explosion_breaks_a_trap_but_drops_nothing(GameTestHelper h) {
        TrapBlock trap = testTrap();
        ServerLevel level = h.getLevel();
        BlockPos rel = new BlockPos(12, 4, 12);
        BlockPos abs = h.absolutePos(rel);
        BlockState armed = trap.defaultBlockState().setValue(TrapBlock.ARMED, true);

        // the loot table alone: an explosion's tool is empty
        LootParams.Builder params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(abs))
                .withParameter(LootContextParams.TOOL, ItemStack.EMPTY)
                .withParameter(LootContextParams.EXPLOSION_RADIUS, 4.0F);
        List<ItemStack> drops = armed.getDrops(params);
        if (!drops.isEmpty()) throw new GameTestAssertException("an explosion's loot gave " + drops);

        h.setBlock(rel, armed);
        level.explode(null, abs.getX() + 0.5, abs.getY() + 0.5, abs.getZ() + 0.5, 4.0F, Level.ExplosionInteraction.TNT);
        h.assertBlockNotPresent(trap, rel);
        List<ItemEntity> dropped = trapItemsNear(h, abs, 8, trap.asItem());
        if (!dropped.isEmpty()) throw new GameTestAssertException("the explosion dropped " + dropped.size() + " trap item(s)");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_trap_set_down_inside_a_copy_is_armed_and_outside_it_unarmed(GameTestHelper h) {
        TrapBlock trap = testTrap();
        CopyIndex index = CopyIndex.get(h.getLevel());
        DungeonCopy copy = index.register(absoluteBox(h, new BlockPos(0, 0, 0), new BlockPos(11, 9, 23)), false, List.of());
        try {
            ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
            BlockState inside = setDown(h, player, new ItemStack(trap), new BlockPos(4, 2, 4));
            BlockState edge = setDown(h, player, new ItemStack(trap), new BlockPos(11, 2, 8));
            BlockState outside = setDown(h, player, new ItemStack(trap), new BlockPos(18, 2, 4));
            if (!inside.getValue(TrapBlock.ARMED)) throw new GameTestAssertException("a trap set down inside the copy is unarmed");
            if (!edge.getValue(TrapBlock.ARMED)) throw new GameTestAssertException("a trap set down on the copy's last row is unarmed");
            if (outside.getValue(TrapBlock.ARMED)) throw new GameTestAssertException("a trap set down outside every copy is armed");
        } finally {
            index.remove(copy.id());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_trap_set_down_in_an_arena_copy_is_unarmed(GameTestHelper h) {
        TrapBlock trap = testTrap();
        CopyIndex index = CopyIndex.get(h.getLevel());
        // an arena copy, and a dungeon copy whose bounds overlap it on z 8 to 11
        DungeonCopy arena = index.register(absoluteBox(h, new BlockPos(0, 0, 0), new BlockPos(23, 9, 11)), true, List.of());
        DungeonCopy dungeon = index.register(absoluteBox(h, new BlockPos(0, 0, 8), new BlockPos(23, 9, 23)), false, List.of());
        try {
            ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
            BlockState inArena = setDown(h, player, new ItemStack(trap), new BlockPos(4, 2, 4));
            BlockState inBoth = setDown(h, player, new ItemStack(trap), new BlockPos(4, 2, 10));
            BlockState inDungeon = setDown(h, player, new ItemStack(trap), new BlockPos(4, 2, 18));
            if (inArena.getValue(TrapBlock.ARMED)) throw new GameTestAssertException("a trap set down in an arena copy is armed");
            if (inBoth.getValue(TrapBlock.ARMED)) throw new GameTestAssertException("a trap set down where an arena copy and a dungeon copy meet is armed");
            if (!inDungeon.getValue(TrapBlock.ARMED)) throw new GameTestAssertException("the control: a trap set down in the dungeon copy alone is unarmed");
        } finally {
            index.remove(arena.id());
            index.remove(dungeon.id());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void an_item_saying_armed_is_still_armed_only_by_where_it_is_set_down(GameTestHelper h) {
        TrapBlock trap = testTrap();
        CopyIndex index = CopyIndex.get(h.getLevel());
        DungeonCopy copy = index.register(absoluteBox(h, new BlockPos(0, 0, 0), new BlockPos(11, 9, 23)), false, List.of());
        try {
            ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
            BlockState outside = setDown(h, player, withState(trap, "true"), new BlockPos(18, 2, 4));
            BlockState inside = setDown(h, player, withState(trap, "false"), new BlockPos(4, 2, 4));
            if (outside.getValue(TrapBlock.ARMED)) throw new GameTestAssertException("an item tagged armed set down outside every copy is armed");
            if (!inside.getValue(TrapBlock.ARMED)) throw new GameTestAssertException("an item tagged unarmed set down inside a copy is unarmed");
        } finally {
            index.remove(copy.id());
        }
        h.succeed();
    }

    private static ItemStack withState(TrapBlock trap, String armed) {
        ItemStack stack = new ItemStack(trap);
        CompoundTag state = new CompoundTag();
        state.putString(TrapBlock.ARMED.getName(), armed);
        stack.getOrCreateTag().put("BlockStateTag", state);
        return stack;
    }

    @GameTest(template = EMPTY)
    public void a_piston_cannot_push_a_trap(GameTestHelper h) {
        TrapBlock trap = testTrap();
        BlockState armed = trap.defaultBlockState().setValue(TrapBlock.ARMED, true);
        for (BlockState s : new BlockState[]{armed, trap.defaultBlockState()}) {
            if (s.getPistonPushReaction() != PushReaction.BLOCK) throw new GameTestAssertException(s + " is not refused by pistons");
        }
        BlockState piston = Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST);
        BlockPos trapPiston = new BlockPos(3, 2, 6);
        BlockPos controlPiston = new BlockPos(3, 2, 14);
        h.setBlock(trapPiston, piston);
        h.setBlock(controlPiston, piston);
        h.setBlock(trapPiston.east(), armed);
        h.setBlock(controlPiston.east(), Blocks.STONE);
        h.setBlock(trapPiston.west(), Blocks.REDSTONE_BLOCK);
        h.setBlock(controlPiston.west(), Blocks.REDSTONE_BLOCK);
        h.succeedWhen(() -> {
            // the control piston has pushed its stone: the trap's piston has been powered just as long
            h.assertBlockPresent(Blocks.STONE, controlPiston.east(2));
            h.assertBlockState(trapPiston.east(), s -> s == armed, () -> "the trap moved or changed");
            h.assertBlockNotPresent(trap, trapPiston.east(2));
            h.assertBlockProperty(trapPiston, PistonBaseBlock.EXTENDED, false);
        });
    }

    @GameTest(template = EMPTY)
    public void every_trap_block_is_immovable_and_drops_only_to_silk_touch(GameTestHelper h) {
        testTrap();
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        BlockPos abs = h.absolutePos(new BlockPos(5, 2, 5));
        int checked = 0;
        for (Block block : ForgeRegistries.BLOCKS.getValues()) {
            boolean tagged = block.defaultBlockState().is(TrapBlocks.TAG);
            if (block instanceof TrapBlock != tagged) throw new GameTestAssertException(ForgeRegistries.BLOCKS.getKey(block) + ": the trap tag and the trap base disagree");
            if (!tagged) continue;
            checked++;
            String id = String.valueOf(ForgeRegistries.BLOCKS.getKey(block));
            BlockState def = block.defaultBlockState();
            if (def.getValue(TrapBlock.ARMED)) throw new GameTestAssertException(id + " is armed by default");
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                if (state.getPistonPushReaction() != PushReaction.BLOCK) throw new GameTestAssertException(id + " " + state + " can be pushed");
                if (!state.is(TrapBlocks.CREATE_NON_MOVABLE)) throw new GameTestAssertException(id + " is not in create:non_movable");
                if (!Block.getDrops(state, h.getLevel(), abs, null, player, new ItemStack(Items.DIAMOND_PICKAXE)).isEmpty()) {
                    throw new GameTestAssertException(id + " " + state + " drops without silk touch");
                }
                List<ItemStack> silk = Block.getDrops(state, h.getLevel(), abs, null, player, silkPickaxe());
                if (state.getValue(TrapBlock.RESTORED)) {
                    // a trap its copy put back when the boss returned drops nothing, even to silk touch (D125)
                    if (!silk.isEmpty()) throw new GameTestAssertException(id + " " + state + " was put back by its copy and dropped " + silk);
                    continue;
                }
                if (def.getValue(TrapBlock.RESTORED)) throw new GameTestAssertException(id + " is restored by default");
                if (silk.size() != 1 || silk.get(0).getCount() != 1 || !silk.get(0).is(block.asItem()) || silk.get(0).hasTag()) {
                    throw new GameTestAssertException(id + " " + state + " with silk touch dropped " + silk);
                }
            }
        }
        if (checked == 0) throw new GameTestAssertException("no trap block found in the trap tag");
        h.succeed();
    }
}
