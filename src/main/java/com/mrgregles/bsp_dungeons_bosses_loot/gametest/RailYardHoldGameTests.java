package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.DungeonBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Notch;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Ways;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.RailYard;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * The rail yard's hold (DBL-2f5c, D461): a hand on the cart while a chunk the yard's rails touch has its blocks but not
 * yet its creatures (fresh land, a few ticks after its blocks) is answered that the cart is held, and nothing is sent;
 * once that land has loaded its creatures (by itself: the rule loads nothing) the same hand sends the cart, which runs
 * into that land and solves the puzzle.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class RailYardHoldGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final String WORDS = "message.bsp_dungeons_bosses_loot.rail.";

    /**
     * A ticket of the test's own at the edge of full loading (a chunk's blocks and creatures, no ticking, and nothing
     * loaded round it), never saved.
     */
    private static final TicketType<ChunkPos> HOLD = TicketType.create(BspDungeonsBossesLoot.MODID + "_test_rail_hold", Comparator.comparingLong(ChunkPos::toLong));

    private static void hold(ServerLevel level, ChunkPos pos, boolean hold) {
        if (hold) {
            level.getChunkSource().addRegionTicket(HOLD, pos, 0, pos);
            level.getChunk(pos.x, pos.z); // the test loads it now; its creatures follow a few ticks later
        } else level.getChunkSource().removeRegionTicket(HOLD, pos, 0, pos);
    }

    /**
     * A small yard in far land, across a chunk's edge: in chunk {@code a}'s last three rows the start, the lever and two
     * rails on to one switch, whose ways run a rail east or west and turn south; in the chunk south of it only the rest
     * of those ways, ending in a bay each (bay 1 east, bay 2 west) under its gate tile. At height {@code y}; yard x and z
     * are blocks from {@code origin}.
     */
    static final class FarYard {
        final ServerLevel level;
        final BlockPos origin;
        final List<BlockPos> rails = new ArrayList<>(), spots = new ArrayList<>();
        final BlockPos start, lever, switchAt;
        final BlockPos[] bays = new BlockPos[2];
        final BoundingBox box;

        FarYard(ServerLevel level, ChunkPos a, int y) {
            this.level = level;
            this.origin = new BlockPos(a.getMinBlockX() + 8, y, a.getMaxBlockZ() - 6);
            start = at(0, 4);
            switchAt = at(0, 6);
            lever = at(3, 4);
            bays[0] = at(1, 8);
            bays[1] = at(-1, 8);
            box = new BoundingBox(origin.getX() - 3, y - 2, origin.getZ() + 2, origin.getX() + 5, y + 3, origin.getZ() + 11);
        }

        BlockPos at(int x, int z) {
            return at(x, 0, z);
        }

        BlockPos at(int x, int y, int z) {
            return origin.offset(x, y, z);
        }

        /** Lays the yard (both chunks loaded): the ground cleared, a floor, the rails twice (the second time nothing reshapes them). */
        void build() {
            for (int x = -2; x <= 4; x++) {
                for (int z = 3; z <= 10; z++) {
                    level.setBlock(at(x, -1, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                    for (int y = 0; y <= 2; y++) level.setBlock(at(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
            record Rail(BlockPos pos, RailShape shape) {
            }
            List<Rail> layout = List.of(
                    new Rail(start, RailShape.NORTH_SOUTH), new Rail(at(0, 5), RailShape.NORTH_SOUTH), new Rail(switchAt, RailShape.NORTH_EAST),
                    new Rail(at(1, 6), RailShape.SOUTH_WEST), new Rail(at(1, 7), RailShape.NORTH_SOUTH), new Rail(bays[0], RailShape.NORTH_SOUTH),
                    new Rail(at(-1, 6), RailShape.SOUTH_EAST), new Rail(at(-1, 7), RailShape.NORTH_SOUTH), new Rail(bays[1], RailShape.NORTH_SOUTH));
            level.setBlock(switchAt.below(), DungeonBlocks.MARKED_TILE.get().defaultBlockState().setValue(MarkedTileBlock.FACING, Direction.UP), Block.UPDATE_CLIENTS);
            for (Rail r : layout) level.setBlock(r.pos(), rail(r.shape()), Block.UPDATE_ALL);
            for (Rail r : layout) level.setBlock(r.pos(), rail(r.shape()), Block.UPDATE_CLIENTS);
            level.setBlock(lever, PuzzleLeverGameTests.floorLever(Ways.TWO, Notch.LEFT), Block.UPDATE_ALL);
            BlockPos[] gate = {at(1, 1, 9), at(-1, 1, 9)};
            for (BlockPos g : gate) level.setBlock(g, DungeonBlocks.MARKED_TILE.get().defaultBlockState().setValue(MarkedTileBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
            for (Rail r : layout) {
                rails.add(r.pos());
                spots.add(r.pos());
            }
            spots.add(switchAt.below());
            spots.add(lever);
            spots.addAll(List.of(gate));
        }

        /** Takes the yard away again (both chunks loaded). */
        void clear() {
            for (int x = -2; x <= 4; x++) for (int z = 3; z <= 10; z++) for (int y = -1; y <= 2; y++) level.setBlock(at(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }

        static BlockState rail(RailShape shape) {
            return Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, shape);
        }

        AABB area() {
            return AABB.of(box).inflate(2);
        }
    }

    @GameTest(template = EMPTY, timeoutTicks = 400, batch = "dbl_rail_hold")
    public void a_cart_is_held_while_the_yards_land_has_not_loaded_its_creatures_and_sent_once_it_has(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        // the chunks the rails touch: the start's, the rails from it to the first switch, and both ways of every switch
        // (a yard made up for it, each part in a chunk of its own)
        @SuppressWarnings("unchecked") List<BlockPos>[][] ways = (List<BlockPos>[][]) new List[1][2];
        ways[0][0] = List.of(new BlockPos(40, 0, 0));
        ways[0][1] = List.of(new BlockPos(0, 0, 40), new BlockPos(0, 0, 56));
        RailYard.Room parts = new RailYard.Room(BlockPos.ZERO, List.of(new BlockPos(20, 0, 0)), List.of(), new RailShape[1][2], List.of(), List.of(), List.of(),
                new RailYard.Yard(1, 2, 0, new int[][]{{-1, -2}}), List.of(new BlockPos(20, 0, 0)), ways, new AABB(BlockPos.ZERO));
        Set<Long> want = Set.of(ChunkPos.asLong(0, 0), ChunkPos.asLong(1, 0), ChunkPos.asLong(2, 0), ChunkPos.asLong(0, 2), ChunkPos.asLong(0, 3));
        check(parts.railChunks().equals(want), "the made-up yard's rails touch " + parts.railChunks() + ", not " + want);
        // far to the west (its own batch: nothing runs beside it), two chunks loaded by this test alone: the start's (a),
        // and the one south of it (b), where only the switch's ways run on to the bays
        BlockPos far = DungeonStructureGameTests.westOfTheTests(h, new BlockPos(5, 2, 5), 720);
        ChunkPos a = new ChunkPos(far), b = new ChunkPos(a.x, a.z + 1);
        check(!level.hasChunk(a.x, a.z) && !level.hasChunk(b.x, b.z), "the far land was already loaded; the test proves nothing");
        FarYard yard = new FarYard(level, a, far.getY());
        check(new ChunkPos(yard.start).equals(a) && new ChunkPos(yard.lever).equals(a) && new ChunkPos(yard.switchAt).equals(a)
                && new ChunkPos(yard.at(1, 6)).equals(a) && new ChunkPos(yard.at(1, 7)).equals(b) && new ChunkPos(yard.bays[0]).equals(b) && new ChunkPos(yard.bays[1]).equals(b), "the yard does not lie across the two chunks");
        BossAltarGameTests.Listening player = new BossAltarGameTests.Listening(h, GameType.SURVIVAL);
        TurningPlinthGameTests.Room[] room = new TurningPlinthGameTests.Room[1];
        int[] heard = new int[1];
        hold(level, a, true);
        h.startSequence()
                .thenWaitUntil(() -> check(level.areEntitiesLoaded(a.toLong()), "the start's chunk has not loaded its creatures yet"))
                .thenExecute(() -> {
                    check(!level.hasChunk(b.x, b.z), "the chunk south of the start was loaded with it; the test proves nothing");
                    // a yard's cart an earlier run left in this land
                    for (Minecart m : level.getEntitiesOfClass(Minecart.class, yard.area(), RailYard::isCart)) m.discard();
                    // the second chunk's blocks now; its creatures come a few ticks later
                    hold(level, b, true);
                    check(!level.areEntitiesLoaded(b.toLong()), "the second chunk loaded its creatures with its blocks; the test proves nothing");
                    yard.build();
                    room[0] = new TurningPlinthGameTests.Room(h, RailYard.ID, false, yard.box, List.of(), yard.spots.toArray(BlockPos[]::new));
                    PuzzleRules.look(level, yard.start);
                    RailYard.Room read = RailYard.Room.read(level, room[0].copy);
                    check(read != null && read.switches().size() == 1 && read.bays().size() == 2 && read.levers().size() == 1 && read.gate().size() == 2,
                            "the rule cannot read the far yard");
                    check(read.railChunks().equals(Set.of(a.toLong(), b.toLong())), "the yard's rails touch " + read.railChunks() + ", not the two chunks");
                    check(!RailYard.landReady(level, read), "the yard's land counts as ready before the second chunk's creatures");
                    // the cart is made at the start, whose chunk has its creatures
                    Minecart cart = cart(level, yard, room[0]);
                    // a hand on it: held, nothing sent, the cart where it stood
                    player.interactOn(cart, InteractionHand.MAIN_HAND);
                    check(player.lastKey().equals(WORDS + "waiting"), "a hand on the cart while the land loads heard " + player.lastKey());
                    check(!RailYard.running(level, room[0].copy.id()), "the cart was sent into land whose creatures are not loaded");
                    check(cart.position().distanceTo(RailYard.seat(level, yard.start)) < 0.05, "the held cart left the start");
                    check(!level.areEntitiesLoaded(b.toLong()), "the second chunk's creatures loaded within the hand; the test proves nothing");
                    // the hold loads nothing: the land round the yard stays unloaded
                    check(!level.hasChunk(a.x, a.z - 1) && !level.hasChunk(a.x - 1, a.z) && !level.hasChunk(a.x + 1, a.z) && !level.hasChunk(b.x, b.z + 1),
                            "land round the yard was loaded");
                    // the lever thrown to the gate's answer (the rule's roll of one switch and one lever)
                    BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(yard.lever).add(0, 0.5, 0), Direction.UP, yard.lever, false);
                    level.getBlockState(yard.lever).use(level, player, InteractionHand.MAIN_HAND, hit);
                    check(level.getBlockState(yard.lever).getValue(PuzzleLeverBlock.NOTCH) == Notch.RIGHT, "a hand did not throw the lever");
                    RailYard.Roll roll = RailYard.roll(room[0].seed(), read.yard(), 1);
                    check(roll.target() >= 0 && roll.answer(read.yard()) == 1, "the far yard's roll is not solved by its lever: " + roll.target());
                })
                .thenExecuteAfter(PuzzleLeverBlock.THROW_TICKS + 2, () -> {
                })
                // the land loads its creatures by itself
                .thenWaitUntil(() -> check(level.areEntitiesLoaded(b.toLong()), "the second chunk has not loaded its creatures yet"))
                .thenExecute(() -> {
                    TurningPlinthGameTests.Room r = room[0];
                    // a yard's cart an earlier run left in the second chunk
                    for (Minecart m : level.getEntitiesOfClass(Minecart.class, yard.area(), m -> RailYard.isCart(m) && RailYard.copyOf(m) != r.copy.id())) m.discard();
                    RailYard.Room read = RailYard.Room.read(level, r.copy);
                    check(read != null && RailYard.landReady(level, read), "the yard's land is not ready once both chunks have their creatures");
                    Minecart cart = cart(level, yard, r);
                    heard[0] = player.said.size();
                    player.interactOn(cart, InteractionHand.MAIN_HAND);
                    check(RailYard.running(level, r.copy.id()), "a hand did not send the cart once the land was ready");
                    check(player.said.size() == heard[0], "the hand that sent the cart heard " + player.lastKey());
                })
                .thenWaitUntil(() -> {
                    CopySeal seal = room[0].index.seal(room[0].copy.id());
                    check(seal != null && seal.puzzleSolved(), "the cart run into the second chunk has not solved the puzzle");
                })
                .thenWaitUntil(() -> check(!RailYard.running(level, room[0].copy.id()), "the cart is still in its bay"))
                .thenExecuteAfter(1, () -> {
                    try {
                        Minecart cart = cart(level, yard, room[0]);
                        check(cart.position().distanceTo(RailYard.seat(level, yard.start)) < 0.05, "the cart did not come back to the start");
                        check(player.said.size() == heard[0], "the sender heard " + player.lastKey() + " after the solve");
                    } finally {
                        RailYard.removeCarts(level, yard.area());
                        yard.clear();
                        if (room[0] != null) room[0].finish();
                        hold(level, b, false);
                        hold(level, a, false);
                    }
                })
                .thenSucceed();
    }

    /** The one cart of the yard's copy. */
    private static Minecart cart(ServerLevel level, FarYard yard, TurningPlinthGameTests.Room r) {
        List<Minecart> carts = level.getEntitiesOfClass(Minecart.class, yard.area(), m -> RailYard.copyOf(m) == r.copy.id() && m.isAlive());
        check(carts.size() == 1, "the far yard has " + carts.size() + " carts, not one");
        return carts.get(0);
    }
}
