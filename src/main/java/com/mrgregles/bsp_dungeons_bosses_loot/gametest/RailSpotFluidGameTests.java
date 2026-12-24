package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mojang.authlib.GameProfile;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyParts;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.RailSpots;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * A registered rail spot kept from fluids (DBL-2f5b; D416, D473 to D477): flowing water and lava stop at it, two water
 * sources beside it never make it a source (vanilla would waterlog the rail), and a bucket's pour into it is refused to a
 * survival player, a block breaker's fake player and a dispenser, but not to a creative player. The ordinary cases are
 * left alone: a rail at no protected spot is waterlogged and taken by lava as in vanilla, a spot whose rail is gone
 * fills, plain land floods, and water is taken back out of a waterlogged rail.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class RailSpotFluidGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    /** Long enough for water (5 ticks a step) and lava (30 ticks a step) to settle in their short troughs. */
    private static final int FLOW_TICKS = 160;

    // ---- fluid spread ----------------------------------------------------------------------------------------------

    // Every trough runs along x at y 1 in solid stone (floor, walls and roof), one per z; the rail or spot is at x 4.
    private static final int SOURCES_GUARDED = 2, SOURCES_POWERED = 4, SOURCES_PLAIN = 6, SOURCES_EMPTY_SPOT = 8;
    private static final int FLOW_WATER = 10, FLOW_LAVA = 12, FLOW_PLAIN = 14, FROM_ABOVE = 16, OPEN_LAND = 18, SOURCES_LAVA = 20;

    @GameTest(template = EMPTY, timeoutTicks = FLOW_TICKS + 100)
    public void flowing_water_and_lava_stop_at_a_registered_rail_and_two_sources_never_waterlog_it(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        fill(h, 0, 0, 0, 23, 3, 23, Blocks.STONE);
        List<BlockPos> spots = new ArrayList<>();
        // two water sources beside the rail: vanilla makes a source in the rail's spot (waterlogs it)
        for (int z : new int[]{SOURCES_GUARDED, SOURCES_POWERED, SOURCES_PLAIN, SOURCES_EMPTY_SPOT, SOURCES_LAVA}) carve(h, 3, z, 5);
        // a source at x 2, an open cell at x 3 for the flow, the rail at x 4, and open cells x 5 to 7 beyond it
        for (int z : new int[]{FLOW_WATER, FLOW_LAVA, FLOW_PLAIN, OPEN_LAND}) carve(h, 2, z, 7);
        carve(h, 4, FROM_ABOVE, 6);
        h.setBlock(new BlockPos(4, 2, FROM_ABOVE), Blocks.AIR);
        h.setBlock(new BlockPos(4, 3, FROM_ABOVE), Blocks.AIR);

        rail(h, SOURCES_GUARDED, Blocks.RAIL, spots);
        rail(h, SOURCES_POWERED, Blocks.POWERED_RAIL, spots);
        rail(h, SOURCES_PLAIN, Blocks.RAIL, null);
        spots.add(h.absolutePos(new BlockPos(4, 1, SOURCES_EMPTY_SPOT))); // a spot whose rail is gone: air
        rail(h, SOURCES_LAVA, Blocks.RAIL, spots);
        rail(h, FLOW_WATER, Blocks.RAIL, spots);
        rail(h, FLOW_LAVA, Blocks.DETECTOR_RAIL, spots);
        rail(h, FLOW_PLAIN, Blocks.RAIL, null);
        rail(h, FROM_ABOVE, Blocks.RAIL, spots);

        CopyIndex index = CopyIndex.get(level);
        DungeonCopy copy = index.register(CopySealGameTests.wholeBox(h), false, List.of(), null, List.of(),
                new CopyParts(List.of(), null, null, List.of(), "dbl_test_none", spots));
        try {
            for (BlockPos p : spots) check(index.isProtected(p), p + " is not a protected spot");
            check(RailSpots.isRegisteredRail(level, h.absolutePos(new BlockPos(4, 1, SOURCES_POWERED)), h.getBlockState(new BlockPos(4, 1, SOURCES_POWERED))),
                    "a powered rail at a protected spot is not a registered rail spot");
            check(!RailSpots.isRegisteredRail(level, h.absolutePos(new BlockPos(4, 1, SOURCES_EMPTY_SPOT)), Blocks.AIR.defaultBlockState()),
                    "a protected spot whose rail is gone counts as a rail spot");
            check(!RailSpots.isRegisteredRail(level, h.absolutePos(new BlockPos(4, 1, SOURCES_PLAIN)), h.getBlockState(new BlockPos(4, 1, SOURCES_PLAIN))),
                    "a rail at no protected spot counts as a registered rail spot");
        } catch (RuntimeException e) {
            index.remove(copy.id());
            throw e;
        }

        for (int z : new int[]{SOURCES_GUARDED, SOURCES_POWERED, SOURCES_PLAIN, SOURCES_EMPTY_SPOT}) {
            h.setBlock(new BlockPos(3, 1, z), Blocks.WATER);
            h.setBlock(new BlockPos(5, 1, z), Blocks.WATER);
        }
        h.setBlock(new BlockPos(3, 1, SOURCES_LAVA), Blocks.LAVA);
        h.setBlock(new BlockPos(5, 1, SOURCES_LAVA), Blocks.LAVA);
        h.setBlock(new BlockPos(2, 1, FLOW_WATER), Blocks.WATER);
        h.setBlock(new BlockPos(2, 1, FLOW_LAVA), Blocks.LAVA);
        h.setBlock(new BlockPos(2, 1, FLOW_PLAIN), Blocks.WATER);
        h.setBlock(new BlockPos(2, 1, OPEN_LAND), Blocks.WATER);
        h.setBlock(new BlockPos(4, 3, FROM_ABOVE), Blocks.WATER);

        h.runAfterDelay(FLOW_TICKS, () -> {
            // read everything, let the copy go, then judge, so a failed check leaves no copy in the test world
            BlockState guarded = h.getBlockState(new BlockPos(4, 1, SOURCES_GUARDED));
            BlockState powered = h.getBlockState(new BlockPos(4, 1, SOURCES_POWERED));
            BlockState plain = h.getBlockState(new BlockPos(4, 1, SOURCES_PLAIN));
            FluidState emptySpot = h.getBlockState(new BlockPos(4, 1, SOURCES_EMPTY_SPOT)).getFluidState();
            BlockState besideLava = h.getBlockState(new BlockPos(4, 1, SOURCES_LAVA));
            BlockState flowWater = h.getBlockState(new BlockPos(4, 1, FLOW_WATER));
            BlockState flowLava = h.getBlockState(new BlockPos(4, 1, FLOW_LAVA));
            BlockState flowPlain = h.getBlockState(new BlockPos(4, 1, FLOW_PLAIN));
            BlockState fromAbove = h.getBlockState(new BlockPos(4, 1, FROM_ABOVE));
            FluidState waterBefore = h.getBlockState(new BlockPos(3, 1, FLOW_WATER)).getFluidState();
            FluidState lavaBefore = h.getBlockState(new BlockPos(3, 1, FLOW_LAVA)).getFluidState();
            FluidState fallen = h.getBlockState(new BlockPos(4, 2, FROM_ABOVE)).getFluidState();
            FluidState openLand = h.getBlockState(new BlockPos(5, 1, OPEN_LAND)).getFluidState();
            List<String> wet = new ArrayList<>();
            for (int z : new int[]{FLOW_WATER, FLOW_LAVA, FLOW_PLAIN}) {
                for (int x = 5; x <= 7; x++) if (!h.getBlockState(new BlockPos(x, 1, z)).getFluidState().isEmpty()) wet.add(x + ", 1, " + z);
            }
            index.remove(copy.id());

            checkDryRail(guarded, Blocks.RAIL, "the registered rail between two water sources");
            checkDryRail(powered, Blocks.POWERED_RAIL, "the registered powered rail between two water sources");
            check(plain.is(Blocks.RAIL) && plain.getValue(BlockStateProperties.WATERLOGGED),
                    "the rail at no protected spot between two water sources was not waterlogged (vanilla's own source, so the test proves nothing): " + plain);
            check(emptySpot.is(Fluids.WATER) && emptySpot.isSource(), "the spot whose rail is gone did not fill with water between two sources: " + emptySpot);
            checkDryRail(besideLava, Blocks.RAIL, "the registered rail between two lava sources");
            check(waterBefore.is(Fluids.FLOWING_WATER), "the water never flowed up to the registered rail (the test proves nothing): " + waterBefore);
            check(lavaBefore.is(Fluids.FLOWING_LAVA), "the lava never flowed up to the registered rail (the test proves nothing): " + lavaBefore);
            checkDryRail(flowWater, Blocks.RAIL, "the registered rail in flowing water's way");
            checkDryRail(flowLava, Blocks.DETECTOR_RAIL, "the registered detector rail in flowing lava's way");
            checkDryRail(flowPlain, Blocks.RAIL, "the rail at no protected spot in flowing water's way (vanilla's own wall)");
            check(wet.isEmpty(), "a fluid passed a rail: " + wet);
            check(fallen.is(Fluids.WATER) || fallen.is(Fluids.FLOWING_WATER), "the water above the registered rail never fell onto it (the test proves nothing): " + fallen);
            checkDryRail(fromAbove, Blocks.RAIL, "the registered rail under falling water");
            check(openLand.is(Fluids.FLOWING_WATER), "water did not flow over plain land beyond x 4: " + openLand);
            h.succeed();
        });
    }

    private static void checkDryRail(BlockState state, Block rail, String what) {
        check(state.is(rail), what + " is gone: " + state);
        check(!state.getValue(BlockStateProperties.WATERLOGGED), what + " was waterlogged");
        check(state.getFluidState().isEmpty(), what + " holds " + state.getFluidState());
    }

    // ---- a bucket's pour ------------------------------------------------------------------------------------------

    // Every lane runs along x at y 1 to 3 in solid stone, one per z: the player stands at x 1.5, the rail (or spot) is at
    // x 4 and a stone (or the dispenser) at x 5, whose west face the player clicks so the pour goes into the spot.
    private static final int LANE_SURVIVAL_LAVA = 2, LANE_SURVIVAL_WATER = 5, LANE_FAKE = 8, LANE_DISPENSER = 11, LANE_CREATIVE = 14,
            LANE_PLAIN = 17, LANE_EMPTY_SPOT = 20, LANE_FILL = 22;

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public void a_buckets_pour_into_a_registered_rail_is_refused_but_a_creative_players_and_ordinary_pours_are_not(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        fill(h, 0, 0, 0, 23, 4, 23, Blocks.STONE);
        List<BlockPos> spots = new ArrayList<>();
        for (int z : new int[]{LANE_SURVIVAL_LAVA, LANE_SURVIVAL_WATER, LANE_FAKE, LANE_DISPENSER, LANE_CREATIVE, LANE_PLAIN, LANE_EMPTY_SPOT, LANE_FILL}) {
            fill(h, 1, 1, z, 4, 3, z, Blocks.AIR);
        }
        for (int z : new int[]{LANE_SURVIVAL_LAVA, LANE_SURVIVAL_WATER, LANE_FAKE, LANE_DISPENSER, LANE_CREATIVE}) rail(h, z, Blocks.RAIL, spots);
        rail(h, LANE_PLAIN, Blocks.RAIL, null);
        spots.add(h.absolutePos(new BlockPos(4, 1, LANE_EMPTY_SPOT)));
        rail(h, LANE_FILL, Blocks.RAIL, spots);
        h.setBlock(new BlockPos(4, 1, LANE_FILL), Blocks.RAIL.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
        BlockPos dispenser = new BlockPos(5, 1, LANE_DISPENSER);
        h.setBlock(dispenser, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.WEST));
        if (h.getBlockEntity(dispenser) instanceof DispenserBlockEntity be) be.setItem(0, new ItemStack(Items.LAVA_BUCKET));

        CopyIndex index = CopyIndex.get(level);
        DungeonCopy copy = index.register(CopySealGameTests.wholeBox(h), false, List.of(), null, List.of(),
                new CopyParts(List.of(), null, null, List.of(), "dbl_test_none", spots));
        try {
            // a survival player pours lava at the stone beside the rail: the pour goes into the rail's spot and is refused
            ServerPlayer survivor = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
            survivor.initMenu(survivor.containerMenu); // as a login does: the menu's synchronizer, without which nothing of the inventory is sent
            ItemStack held = pour(h, survivor, LANE_SURVIVAL_LAVA, Items.LAVA_BUCKET, wallFace(LANE_SURVIVAL_LAVA));
            List<Packet<?>> sent = sent(survivor);
            checkDryRail(h.getBlockState(new BlockPos(4, 1, LANE_SURVIVAL_LAVA)), Blocks.RAIL, "the registered rail a survival player poured lava into");
            check(h.getBlockState(new BlockPos(3, 1, LANE_SURVIVAL_LAVA)).getFluidState().isEmpty(), "the refused lava was poured somewhere else");
            check(held.is(Items.LAVA_BUCKET), "the survival player's lava bucket became " + held);
            check(sent.stream().anyMatch(p -> p instanceof ClientboundSystemChatPacket chat && chat.overlay() && chat.content().getContents() instanceof TranslatableContents t
                    && t.getKey().equals("message.bsp_dungeons_bosses_loot.protected.held")), "the survival player was not told the pour is held: " + sent);
            check(sent.stream().anyMatch(p -> p instanceof ClientboundBlockUpdatePacket u && u.getPos().equals(h.absolutePos(new BlockPos(4, 1, LANE_SURVIVAL_LAVA)))
                    && u.getBlockState().is(Blocks.RAIL)), "the survival player was not sent the rail back: " + sent);
            check(sent.stream().anyMatch(p -> p instanceof ClientboundContainerSetContentPacket), "the survival player was not sent their inventory back: " + sent);

            // a survival player pours water straight onto the rail (which would waterlog it): refused
            ItemStack water = pour(h, MockPlayers.serverPlayer(h, GameType.SURVIVAL), LANE_SURVIVAL_WATER, Items.WATER_BUCKET, new Vec3(4.5, 1.05, LANE_SURVIVAL_WATER + 0.5));
            checkDryRail(h.getBlockState(new BlockPos(4, 1, LANE_SURVIVAL_WATER)), Blocks.RAIL, "the registered rail a survival player poured water onto");
            check(water.is(Items.WATER_BUCKET), "the survival player's water bucket became " + water);

            // a block breaker's fake player empties a lava bucket straight into the spot: refused
            FakePlayer breaker = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "dbl_test_pourer"));
            breaker.setGameMode(GameType.SURVIVAL);
            boolean poured = ((BucketItem) Items.LAVA_BUCKET).emptyContents(breaker, level, h.absolutePos(new BlockPos(4, 1, LANE_FAKE)), null, new ItemStack(Items.LAVA_BUCKET));
            check(!poured, "a block breaker's fake player poured lava into a registered rail spot");
            checkDryRail(h.getBlockState(new BlockPos(4, 1, LANE_FAKE)), Blocks.RAIL, "the registered rail a fake player poured lava into");

            // a creative player pours lava into a registered rail spot: as vanilla, the rail is taken
            ItemStack creativeHeld = pour(h, MockPlayers.serverPlayer(h, GameType.CREATIVE), LANE_CREATIVE, Items.LAVA_BUCKET, wallFace(LANE_CREATIVE));
            check(h.getBlockState(new BlockPos(4, 1, LANE_CREATIVE)).getFluidState().is(Fluids.LAVA), "a creative player's lava was refused: "
                    + h.getBlockState(new BlockPos(4, 1, LANE_CREATIVE)) + ", holding " + creativeHeld);

            // a survival player pours lava into a rail at no protected spot: vanilla takes the rail and drops it
            pour(h, MockPlayers.serverPlayer(h, GameType.SURVIVAL), LANE_PLAIN, Items.LAVA_BUCKET, wallFace(LANE_PLAIN));
            check(h.getBlockState(new BlockPos(4, 1, LANE_PLAIN)).getFluidState().is(Fluids.LAVA),
                    "lava poured into a rail at no protected spot did not take it (the test proves nothing): " + h.getBlockState(new BlockPos(4, 1, LANE_PLAIN)));

            // a survival player pours lava into a protected spot whose rail is gone: not a rail spot, so it fills
            pour(h, MockPlayers.serverPlayer(h, GameType.SURVIVAL), LANE_EMPTY_SPOT, Items.LAVA_BUCKET, wallFace(LANE_EMPTY_SPOT));
            check(h.getBlockState(new BlockPos(4, 1, LANE_EMPTY_SPOT)).getFluidState().is(Fluids.LAVA), "lava poured into a spot whose rail is gone was refused");

            // a survival player fills an empty bucket from a waterlogged registered rail: allowed, the rail dries (D476)
            ItemStack filled = pour(h, MockPlayers.serverPlayer(h, GameType.SURVIVAL), LANE_FILL, Items.BUCKET, new Vec3(4.5, 1.05, LANE_FILL + 0.5));
            check(filled.is(Items.WATER_BUCKET), "no water was taken from the waterlogged registered rail: holding " + filled);
            checkDryRail(h.getBlockState(new BlockPos(4, 1, LANE_FILL)), Blocks.RAIL, "the waterlogged registered rail emptied by a bucket");
        } catch (RuntimeException e) {
            index.remove(copy.id());
            throw e;
        }

        // a dispenser facing the rail pours its lava bucket: refused, and it spits the bucket out
        h.setBlock(new BlockPos(6, 1, LANE_DISPENSER), Blocks.REDSTONE_BLOCK);
        h.runAfterDelay(10, () -> {
            BlockState spot = h.getBlockState(new BlockPos(4, 1, LANE_DISPENSER));
            boolean emptied = h.getBlockEntity(dispenser) instanceof DispenserBlockEntity be && be.isEmpty();
            List<ItemEntity> thrown = level.getEntitiesOfClass(ItemEntity.class, new AABB(h.absoluteVec(new Vec3(0, 1, LANE_DISPENSER - 0.5)), h.absoluteVec(new Vec3(6, 4, LANE_DISPENSER + 1.5))),
                    e -> e.getItem().is(Items.LAVA_BUCKET));
            thrown.forEach(e -> e.discard());
            index.remove(copy.id());
            checkDryRail(spot, Blocks.RAIL, "the registered rail a dispenser poured lava into");
            check(emptied, "the dispenser kept its lava bucket (it never fired, so the test proves nothing)");
            check(thrown.size() == 1, "the dispenser did not spit its lava bucket out once: " + thrown.size());
            h.succeed();
        });
    }

    /** The middle of the west face of the stone at x 5 in lane {@code z}: a pour aimed there goes into x 4. */
    private static Vec3 wallFace(int z) {
        return new Vec3(5.0, 1.6, z + 0.5);
    }

    /** {@code player}, at x 1.5 of lane {@code z} looking at {@code target} (relative), uses a fresh {@code bucket} in the main hand; returns what they then hold. */
    private static ItemStack pour(GameTestHelper h, ServerPlayer player, int z, net.minecraft.world.item.Item bucket, Vec3 target) {
        Vec3 feet = h.absoluteVec(new Vec3(1.5, 1.0, z + 0.5));
        player.moveTo(feet.x, feet.y, feet.z, 0, 0);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, h.absoluteVec(target));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(bucket));
        sent(player); // forget what was sent before
        player.gameMode.useItem(player, h.getLevel(), player.getItemInHand(InteractionHand.MAIN_HAND), InteractionHand.MAIN_HAND);
        return player.getItemInHand(InteractionHand.MAIN_HAND);
    }

    /** The packets sent to a mock player since the last call (its in-memory channel keeps them). */
    private static List<Packet<?>> sent(ServerPlayer player) {
        List<Packet<?>> out = new ArrayList<>();
        if (!(player.connection.connection.channel() instanceof EmbeddedChannel channel)) return out;
        Object o;
        while ((o = channel.readOutbound()) != null) if (o instanceof Packet<?> p) out.add(p);
        return out;
    }

    // ---- building -------------------------------------------------------------------------------------------------

    private static void fill(GameTestHelper h, int x0, int y0, int z0, int x1, int y1, int z1, Block block) {
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) h.setBlock(new BlockPos(x, y, z), block);
    }

    /** Open cells x {@code x0} to {@code x1} at y 1 of trough {@code z}. */
    private static void carve(GameTestHelper h, int x0, int z, int x1) {
        for (int x = x0; x <= x1; x++) h.setBlock(new BlockPos(x, 1, z), Blocks.AIR);
    }

    /** A straight east-west {@code rail} at x 4 of row {@code z}; its spot added to {@code spots} unless null. */
    private static void rail(GameTestHelper h, int z, Block rail, List<BlockPos> spots) {
        BlockPos p = new BlockPos(4, 1, z);
        h.setBlock(p, rail.defaultBlockState().setValue(((BaseRailBlock) rail).getShapeProperty(), net.minecraft.world.level.block.state.properties.RailShape.EAST_WEST));
        if (spots != null) spots.add(h.absolutePos(p));
    }
}
