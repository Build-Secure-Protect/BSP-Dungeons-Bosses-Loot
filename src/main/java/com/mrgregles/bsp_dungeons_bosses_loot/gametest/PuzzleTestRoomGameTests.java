package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.LibationBasinBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock.Stone;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Notch;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Ways;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlock.Top;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyParts;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.Counterweights;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.LibationBasins;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.LightOfTheShard;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PouringChannels;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * DBL-2d9: the puzzle test rooms of {@code /dbl_dev puzzle} ({@link PuzzleTestRooms}), driven through the real command.
 * Each room registers its copy with its puzzle and the pieces at the spots in the order the rule reads them, faces the
 * way the caller looks, and its rule shows it at once (the first roll); a hand works there; {@code /dbl_dev seal} works
 * there; {@code clear} forgets the copy and puts back the land; nothing is built over a block entity, a copy, another
 * room or land that is not loaded (never loading it); and nothing at all is registered outside a dev run.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class PuzzleTestRoomGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    /** A command caller that keeps what it is told. */
    static final class Heard implements CommandSource {
        final List<String> lines = new ArrayList<>();

        @Override
        public void sendSystemMessage(Component message) {
            lines.add(message.getString());
        }

        @Override
        public boolean acceptsSuccess() {
            return true;
        }

        @Override
        public boolean acceptsFailure() {
            return true;
        }

        @Override
        public boolean shouldInformAdmins() {
            return false;
        }

        String last() {
            return lines.isEmpty() ? "" : lines.get(lines.size() - 1);
        }
    }

    /** A caller standing at {@code feet} (absolute), looking {@code facing}, as an operator. */
    static CommandSourceStack caller(ServerLevel level, BlockPos feet, Direction facing, Heard heard) {
        return new CommandSourceStack(heard, Vec3.atBottomCenterOf(feet), new Vec2(0.0F, facing.toYRot()), level, 4, "dbl_test_rooms",
                Component.literal("dbl_test_rooms"), level.getServer(), null);
    }

    static int run(ServerLevel level, CommandSourceStack caller, String command) {
        return level.getServer().getCommands().performPrefixedCommand(caller, command);
    }

    /** A room built through the command by a caller at {@code rel} (relative to the test), looking {@code facing}. */
    static final class Built {
        final GameTestHelper h;
        final ServerLevel level;
        final CopyIndex index;
        final Heard heard = new Heard();
        final BlockPos feet;
        final Direction facing;
        final CommandSourceStack caller;
        final List<Entity> spawned = new ArrayList<>();
        PuzzleTestRooms.Room room;
        DungeonCopy copy;

        Built(GameTestHelper h, BlockPos rel, Direction facing, String command) {
            this(h, rel, facing, command, Map.of());
        }

        /** As above, with {@code land} (absolute positions) set over the test's floor of stone before the room is built. */
        Built(GameTestHelper h, BlockPos rel, Direction facing, String command, Map<BlockPos, BlockState> land) {
            this.h = h;
            this.level = h.getLevel();
            this.index = CopyIndex.get(level);
            this.feet = h.absolutePos(rel);
            this.facing = facing;
            this.caller = caller(level, feet, facing, heard);
            for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            for (Map.Entry<BlockPos, BlockState> e : land.entrySet()) level.setBlock(e.getKey(), e.getValue(), 2);
            int copies = index.all().size();
            check(run(level, caller, command) == 1, "'" + command + "' failed: " + heard.last());
            room = PuzzleTestRooms.find(level, ahead(3));
            check(room != null && room.box().isInside(ahead(3)), "no test room stands in front of the caller after '" + command + "'");
            copy = index.byId(room.copyId());
            check(copy != null && index.all().size() == copies + 1, "the room registered no copy (or more than one)");
        }

        /** The block {@code n} ahead of the caller's feet. */
        BlockPos ahead(int n) {
            return feet.relative(facing, n);
        }

        BlockState at(BlockPos abs) {
            return level.getBlockState(abs);
        }

        List<BlockPos> spots() {
            return copy.parts().puzzleSpots();
        }

        CopySeal seal() {
            return index.seal(copy.id());
        }

        /** A survival player next to {@code abs}, on the room's floor. */
        ServerPlayer playerBy(BlockPos abs) {
            ServerPlayer p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
            BlockPos stand = abs.relative(facing.getOpposite());
            p.moveTo(stand.getX() + 0.5, feet.getY(), stand.getZ() + 0.5, facing.toYRot(), 0);
            spawned.add(p);
            return p;
        }

        /** A hand on the block at {@code abs}, as the game calls the block's use. */
        void hand(Player p, BlockPos abs) {
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(abs), facing.getOpposite(), abs, false);
            at(abs).use(level, p, InteractionHand.MAIN_HAND, hit);
        }

        /** The common checks: the copy is the room's, not an arena, sealed, its spots the room's, the room in front of the caller with its doorway open. */
        void registered(String puzzle, int spots) {
            check(copy.parts().puzzle().equals(puzzle), "the copy's puzzle is '" + copy.parts().puzzle() + "', not " + puzzle);
            check(!copy.arena() && index.isSealed(copy.id()), "the room's copy is an arena copy or not sealed");
            check(copy.box().equals(room.box()), "the copy's bounds " + copy.box() + " are not the room's " + room.box());
            check(spots().equals(room.spots()) && spots().size() == spots, "the copy has " + spots().size() + " spots, not " + spots);
            for (BlockPos s : spots()) check(copy.parts().isPuzzleSpot(s) && room.box().isInside(s), "the spot " + s + " is not the copy's");
            check(!room.box().isInside(feet), "the room was built over the caller");
            for (int n = 2; n <= 4; n++) check(room.box().isInside(ahead(n)), "the room does not stand in front of the caller (" + n + " ahead)");
            // the doorway in the near wall: the caller walks straight in
            for (int y = 0; y < 3; y++) check(at(ahead(2).above(y)).isAir(), "the doorway is shut " + y + " above the floor");
            check(!at(ahead(2).below()).isAir() && !at(ahead(2).relative(facing.getClockWise(), 2)).isAir(), "the room has no floor or near wall");
            // the seal's command works there
            Heard seal = new Heard();
            check(run(level, caller(level, ahead(4), facing, seal), "dbl_dev seal") == 1 && seal.last().startsWith("Copy " + copy.id()),
                    "/dbl_dev seal in the room said " + seal.last());
        }

        /** Clears the room through the command from inside it: the copy is forgotten, the room is gone, the land is back as it was. */
        void clearAndCheck(Map<BlockPos, BlockState> land) {
            clearAndCheck(land, ahead(4));
        }

        /** As {@link #clearAndCheck(Map)}, the caller at {@code from}. */
        void clearAndCheck(Map<BlockPos, BlockState> land, BlockPos from) {
            BoundingBox box = room.box();
            int copies = index.all().size();
            check(run(level, caller(level, from, facing, heard), "dbl_dev puzzle clear") == 1, "clear failed: " + heard.last());
            check(index.byId(copy.id()) == null && index.all().size() == copies - 1 && index.copiesAt(ahead(4)).isEmpty(), "clear left the room's copy");
            for (BlockPos s : room.spots()) check(!index.isProtected(s), "the spot " + s + " is still protected after the clear");
            check(PuzzleTestRooms.Saved.get(level).rooms().stream().noneMatch(r -> r.copyId() == room.copyId() || r.box().intersects(box)), "clear left the room's record");
            for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
                BlockState want = land.getOrDefault(p, null);
                if (want == null) want = p.getY() == h.absolutePos(BlockPos.ZERO).getY() + 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState();
                check(at(p) == want, "after the clear " + p + " holds " + at(p) + ", not " + want);
                check(level.getBlockEntity(p) == null, "a block entity is left at " + p);
            }
        }

        void finish() {
            for (Entity e : spawned) e.discard();
            PuzzleTestRooms.Room r = PuzzleTestRooms.find(level, ahead(4));
            if (r != null && r.box().isInside(ahead(4))) PuzzleTestRooms.clear(level, r);
        }
    }

    // ---- the light of the shard, in all four directions -------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 120)
    public void the_light_room_looking_south_registers_shows_its_light_and_is_solved_by_hand(GameTestHelper h) {
        lightRoom(h, new BlockPos(12, 2, 1), Direction.SOUTH);
    }

    @GameTest(template = EMPTY, timeoutTicks = 120)
    public void the_light_room_looking_north_registers_shows_its_light_and_is_solved_by_hand(GameTestHelper h) {
        lightRoom(h, new BlockPos(12, 2, 22), Direction.NORTH);
    }

    @GameTest(template = EMPTY, timeoutTicks = 120)
    public void the_light_room_looking_east_registers_shows_its_light_and_is_solved_by_hand(GameTestHelper h) {
        lightRoom(h, new BlockPos(1, 2, 12), Direction.EAST);
    }

    @GameTest(template = EMPTY, timeoutTicks = 120)
    public void the_light_room_looking_west_registers_shows_its_light_and_is_solved_by_hand(GameTestHelper h) {
        lightRoom(h, new BlockPos(22, 2, 12), Direction.WEST);
    }

    /**
     * The light of the shard's room: the shard's plinth first, five mirrors, the lens last (a wall tile facing back toward
     * the caller); the plinths lit, the light drawn from the shard and short of the lens; some setting of the mirrors
     * leads it to the lens, and hands on the mirrors that differ from it solve the puzzle. In each of the four directions,
     * so the room and its blocks turn together.
     */
    private static void lightRoom(GameTestHelper h, BlockPos rel, Direction facing) {
        Built b = new Built(h, rel, facing, "dbl_dev puzzle light_of_the_shard");
        b.registered(LightOfTheShard.ID, 7);
        List<BlockPos> s = b.spots();
        BlockState shard = b.at(s.get(0));
        check(shard.getBlock() instanceof TurningPlinthBlock t && t.stone() == Stone.TEMPLE && shard.getValue(TurningPlinthBlock.TOP) == Top.SHARD,
                "the first spot is not the shard's temple-stone plinth: " + shard);
        for (int i = 1; i <= 5; i++) {
            BlockState m = b.at(s.get(i));
            check(m.getBlock() instanceof TurningPlinthBlock && m.getValue(TurningPlinthBlock.TOP) == Top.MIRROR, "spot " + i + " is no mirror: " + m);
            check(m.getValue(TurningPlinthBlock.TURN) % 2 == 1, "the mirror at spot " + i + " stands on step " + m.getValue(TurningPlinthBlock.TURN) + ", not a diagonal");
        }
        BlockState lens = b.at(s.get(6));
        check(lens.getBlock() instanceof MarkedTileBlock && lens.getValue(MarkedTileBlock.FACING) == facing.getOpposite(),
                "the last spot is no lens facing the caller: " + lens);
        // the shard's light leaves toward the first mirror, along the room's first row
        int[] front = TurningPlinthBlock.front(shard.getValue(TurningPlinthBlock.TURN));
        BlockPos first = s.get(1);
        int dx = Integer.signum(first.getX() - s.get(0).getX()), dz = Integer.signum(first.getZ() - s.get(0).getZ());
        check(front[0] == dx && front[1] == dz && (first.getX() == s.get(0).getX() || first.getZ() == s.get(0).getZ()),
                "the shard's plinth does not face the first mirror: front " + front[0] + "," + front[1]);
        // the rule shows it: lit plinths, the light drawn and short of the lens, sealed
        for (int i = 0; i <= 5; i++) check(b.at(s.get(i)).getValue(TurningPlinthBlock.LIGHT) == TurningPlinthBlock.Light.LIT, "plinth " + i + " is not lit");
        check(lens.getValue(MarkedTileBlock.LIGHT) == MarkedTileBlock.Light.DIM, "the lens is lit at the start");
        int[] beam = ((TurningPlinthBlockEntity) b.level.getBlockEntity(s.get(0))).beam();
        check(beam.length >= 4, "no light is drawn from the shard");
        LightOfTheShard.Trace start = LightOfTheShard.trace(b.level, b.copy, s.get(0), b::at, p -> false);
        check(!start.hit() && !b.seal().puzzleSolved(), "the start's light reaches the lens");
        // some setting of the five mirrors (each one of its two planes) leads the light to the lens
        int[] answer = null;
        for (int mask = 0; mask < 32 && answer == null; mask++) {
            int[] steps = new int[6];
            for (int i = 1; i <= 5; i++) steps[i] = (mask >> (i - 1) & 1) == 0 ? 1 : 3;
            Map<BlockPos, Integer> by = new java.util.HashMap<>();
            for (int i = 1; i <= 5; i++) by.put(s.get(i), steps[i]);
            LightOfTheShard.Trace t = LightOfTheShard.trace(b.level, b.copy, s.get(0),
                    p -> by.containsKey(p) ? b.at(p).setValue(TurningPlinthBlock.TURN, by.get(p)) : b.at(p), p -> false);
            if (t.hit() && s.get(6).equals(t.lens())) answer = steps;
        }
        check(answer != null, "no setting of the mirrors leads the light to the lens");
        int[] want = answer;
        h.startSequence()
                .thenExecuteAfter(TurningPlinthBlock.TURN_TICKS + 2, () -> {
                    // the start's turns have ended: hands on the mirrors whose plane differs from the answer's (a quarter turn changes the plane)
                    for (int i = 1; i <= 5; i++) {
                        check(!TurningPlinthBlock.isTurning(b.level, s.get(i)), "mirror " + i + " still turns");
                        int turn = b.at(s.get(i)).getValue(TurningPlinthBlock.TURN);
                        if ((turn / 2) % 2 != (want[i] / 2) % 2) b.hand(b.playerBy(s.get(i)), s.get(i));
                    }
                })
                .thenExecuteAfter(TurningPlinthBlock.TURN_TICKS + 4, () -> {
                    check(b.seal().puzzleSolved() && !b.index.isSealed(b.copy.id()), "hands on the mirrors did not solve the room's puzzle: " + b.seal());
                    check(b.at(s.get(6)).getValue(MarkedTileBlock.LIGHT) == MarkedTileBlock.Light.SOLVED, "the lens is not gold");
                    b.clearAndCheck(Map.of());
                    b.finish();
                })
                .thenSucceed();
    }

    // ---- the pouring channels, the counterweights, the libation basins -------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 120)
    public void the_pouring_channels_room_registers_its_sluices_moulds_and_gate_in_order_in_the_stone_asked(GameTestHelper h) {
        Built b = new Built(h, new BlockPos(1, 2, 12), Direction.EAST, "dbl_dev puzzle pouring_channels end_stone");
        b.registered(PouringChannels.ID, 23);
        List<BlockPos> s = b.spots();
        for (int i = 0; i < 7; i++) {
            BlockState l = b.at(s.get(i));
            check(l.getBlock() instanceof PuzzleLeverBlock lever && lever.stone() == Stone.END_STONE && l.getValue(PuzzleLeverBlock.WAYS) == Ways.THREE
                    && l.getValue(PuzzleLeverBlock.FACING) == Direction.WEST, "spot " + i + " is no end-stone three-way sluice facing the caller: " + l);
        }
        // the top fork above the rest, each row below the one before
        check(s.get(0).getY() > s.get(1).getY() && s.get(1).getY() == s.get(2).getY() && s.get(2).getY() > s.get(3).getY(), "the sluices are not a tree, top fork first");
        for (int k = 0; k < 8; k++) {
            BlockState m = b.at(s.get(7 + k)), g = b.at(s.get(15 + k));
            check(m.getBlock() instanceof MarkedTileBlock t && t.stone() == Stone.END_STONE && m.getValue(MarkedTileBlock.FACING) == Direction.UP, "mould " + k + " is no floor tile: " + m);
            check(g.getBlock() instanceof MarkedTileBlock && g.getValue(MarkedTileBlock.FACING) == Direction.WEST, "gate tile " + k + " is no wall tile facing the caller: " + g);
        }
        check(b.at(s.get(0).relative(Direction.EAST)).is(Blocks.END_STONE_BRICKS), "the walls are not end stone bricks");
        ServerPlayer p = b.playerBy(s.get(4));
        h.startSequence()
                .thenExecuteAfter(PuzzleLeverBlock.THROW_TICKS + 4, () -> {
                    // the rule shows the start: the sluices lit, the gate's moulds pale, the start's gold short of the gate
                    long target = PouringChannels.target(b.seal().seed(), 7);
                    Notch[] notches = new Notch[7];
                    for (int i = 0; i < 7; i++) {
                        check(b.at(s.get(i)).getValue(PuzzleLeverBlock.LIGHT) == PuzzleLeverBlock.Light.LIT, "sluice " + i + " is not lit");
                        notches[i] = b.at(s.get(i)).getValue(PuzzleLeverBlock.NOTCH);
                    }
                    long flow = PouringChannels.flow(notches);
                    check(flow != target && !b.seal().puzzleSolved(), "the start's gold fills the gate");
                    for (int k = 0; k < 8; k++) {
                        MarkedTileBlock.Light gate = b.at(s.get(15 + k)).getValue(MarkedTileBlock.LIGHT), mould = b.at(s.get(7 + k)).getValue(MarkedTileBlock.LIGHT);
                        check(gate == ((target >> k & 1) != 0 ? MarkedTileBlock.Light.HALF : MarkedTileBlock.Light.DIM), "gate tile " + k + " is " + gate);
                        check(mould == ((flow >> k & 1) != 0 ? MarkedTileBlock.Light.LIT : MarkedTileBlock.Light.DIM), "mould " + k + " is " + mould);
                    }
                    // a hand throws a sluice
                    Notch before = b.at(s.get(4)).getValue(PuzzleLeverBlock.NOTCH);
                    b.hand(p, s.get(4));
                    check(b.at(s.get(4)).getValue(PuzzleLeverBlock.NOTCH) != before, "a hand did not throw a sluice in the room");
                })
                .thenExecuteAfter(PuzzleLeverBlock.THROW_TICKS + 4, () -> {
                    b.clearAndCheck(Map.of());
                    b.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 160)
    public void the_counterweights_room_registers_its_sill_pan_and_gate_and_the_seal_command_works_there(GameTestHelper h) {
        Built b = new Built(h, new BlockPos(22, 2, 12), Direction.WEST, "dbl_dev puzzle counterweights");
        b.registered(Counterweights.ID, 31);
        List<BlockPos> s = b.spots();
        int[] weights = {1, 2, 3, 5, 8};
        for (int i = 0; i < 5; i++) {
            BlockState w = b.at(s.get(i));
            check(w.getBlock() instanceof PuzzlePieceBlock piece && piece.stone() == Stone.TEMPLE && w.getValue(PuzzlePieceBlock.KIND) == PuzzlePieceBlock.Kind.WEIGHT,
                    "sill spot " + i + " holds no temple-stone weight: " + w);
            check(PuzzlePieceBlock.weight(b.level, s.get(i)) == weights[i], "the stone at sill spot " + i + " weighs " + PuzzlePieceBlock.weight(b.level, s.get(i)) + ", not " + weights[i]);
        }
        check(b.at(s.get(5)).isAir(), "the sill's free spot is not free");
        for (int k = 0; k < 4; k++) {
            check(b.at(s.get(6 + k)).isAir() && s.get(6 + k).below().equals(s.get(10 + k)), "pan spot " + k + " is not free over its tile");
            check(b.at(s.get(10 + k)).getBlock() instanceof MarkedTileBlock && b.at(s.get(10 + k)).getValue(MarkedTileBlock.FACING) == Direction.UP, "pan tile " + k + " is no floor tile");
        }
        for (int k = 0; k < 17; k++) {
            BlockState g = b.at(s.get(14 + k));
            check(g.getBlock() instanceof MarkedTileBlock && g.getValue(MarkedTileBlock.FACING) == Direction.EAST, "gate tile " + k + " is no wall tile facing the caller: " + g);
        }
        // the rule shows the gate's weight as a tally
        int target = Counterweights.target(b.seal().seed(), weights, 4);
        check(target >= 6 && target <= 17, "the gate's weight is " + target);
        for (int k = 0; k < 17; k++) {
            MarkedTileBlock.Light l = b.at(s.get(14 + k)).getValue(MarkedTileBlock.LIGHT);
            check(l == (k < target ? MarkedTileBlock.Light.HALF : MarkedTileBlock.Light.DIM), "gate tile " + k + " is " + l + " for a weight of " + target);
        }
        // a hand lifts a stone; the seal's commands work in the room
        ServerPlayer p = b.playerBy(s.get(4));
        b.hand(p, s.get(4));
        check(b.at(s.get(4)).getValue(PuzzlePieceBlock.LIFTED), "a hand did not lift the stone of 8");
        Heard heard = new Heard();
        CommandSourceStack inside = caller(b.level, b.ahead(4), b.facing, heard);
        h.startSequence()
                .thenExecuteAfter(PuzzlePieceBlock.LIFT_TICKS + 2, () -> {
                    check(run(b.level, inside, "dbl_dev seal return") == 1, "/dbl_dev seal return failed: " + heard.last());
                    check(!b.at(s.get(4)).getValue(PuzzlePieceBlock.LIFTED) && PuzzlePieceBlock.weight(b.level, s.get(4)) == 8, "the return left the stone lifted or moved");
                    int now = Counterweights.target(b.seal().seed(), weights, 4);
                    for (int k = 0; k < 17; k++) {
                        check(b.at(s.get(14 + k)).getValue(MarkedTileBlock.LIGHT) == (k < now ? MarkedTileBlock.Light.HALF : MarkedTileBlock.Light.DIM), "after the return gate tile " + k + " is wrong");
                    }
                    check(run(b.level, inside, "dbl_dev seal solve") == 1 && b.seal().puzzleSolved() && !b.index.isSealed(b.copy.id()), "/dbl_dev seal solve did not open the room's copy");
                    b.clearAndCheck(Map.of());
                    b.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 120)
    public void the_libation_basins_room_registers_its_basins_spill_lever_and_wall_and_rolls_their_sizes(GameTestHelper h) {
        Built b = new Built(h, new BlockPos(12, 2, 22), Direction.NORTH, "dbl_dev puzzle libation_basins basalt");
        b.registered(LibationBasins.ID, 19);
        List<BlockPos> s = b.spots();
        LibationBasins.Roll roll = LibationBasins.roll(b.seal().seed());
        int[] start = roll.start();
        for (int i = 0; i < 3; i++) {
            BlockState basin = b.at(s.get(i));
            check(basin.getBlock() instanceof LibationBasinBlock l && l.stone() == Stone.BASALT && basin.getValue(LibationBasinBlock.FACING) == Direction.SOUTH,
                    "spot " + i + " is no basalt basin facing the caller: " + basin);
            check(LibationBasinBlock.size(b.level, s.get(i)) == roll.sizes()[i] && LibationBasinBlock.level(b.level, s.get(i)) == start[i],
                    "basin " + i + " holds " + LibationBasinBlock.level(b.level, s.get(i)) + " of " + LibationBasinBlock.size(b.level, s.get(i)) + ", not the roll's start");
        }
        BlockState spill = b.at(s.get(3));
        check(spill.getBlock() instanceof PuzzleLeverBlock && spill.getValue(PuzzleLeverBlock.WAYS) == Ways.PULL, "spot 3 is no spill lever: " + spill);
        for (int k = 0; k < 15; k++) {
            BlockState t = b.at(s.get(4 + k));
            check(t.getBlock() instanceof MarkedTileBlock && t.getValue(MarkedTileBlock.FACING) == Direction.SOUTH, "wall tile " + k + " is no wall tile facing the caller: " + t);
            boolean lit = k < 3 ? k == roll.basin() : k - 3 < roll.measure();
            check(t.getValue(MarkedTileBlock.LIGHT) == (lit ? MarkedTileBlock.Light.HALF : MarkedTileBlock.Light.DIM), "wall tile " + k + " is " + t.getValue(MarkedTileBlock.LIGHT));
        }
        check(b.at(s.get(0).relative(Direction.NORTH)).is(Blocks.POLISHED_BASALT), "the walls are not polished basalt");
        ServerPlayer p = b.playerBy(s.get(0));
        h.startSequence()
                .thenExecuteAfter(LibationBasinBlock.POUR_TICKS + 2, () -> {
                    // the start has settled: a hand chooses the full basin
                    b.hand(p, s.get(0));
                    check(b.at(s.get(0)).getValue(LibationBasinBlock.CHOSEN), "a hand did not choose the full basin");
                })
                .thenExecuteAfter(2, () -> {
                    b.clearAndCheck(Map.of());
                    b.finish();
                })
                .thenSucceed();
    }

    // ---- clearing, refusals, the jar --------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 120)
    public void clear_puts_back_the_land_and_forgets_only_the_room_nearest_within_its_reach(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        CopyIndex index = CopyIndex.get(level);
        // land inside the room-to-be: dirt, a slab, a lantern, water: all of it comes back
        Map<BlockPos, BlockState> land = Map.of(
                h.absolutePos(new BlockPos(12, 2, 6)), Blocks.DIRT.defaultBlockState(),
                h.absolutePos(new BlockPos(10, 3, 8)), Blocks.OAK_SLAB.defaultBlockState(),
                h.absolutePos(new BlockPos(14, 2, 9)), Blocks.LANTERN.defaultBlockState(),
                h.absolutePos(new BlockPos(9, 2, 4)), Blocks.WATER.defaultBlockState(),
                h.absolutePos(new BlockPos(12, 1, 7)), Blocks.GRASS_BLOCK.defaultBlockState());
        Built b = new Built(h, new BlockPos(12, 2, 1), Direction.SOUTH, "dbl_dev puzzle pouring_channels", land);
        // no stone asked: the Kiln's own blackstone
        check(b.at(b.spots().get(0)).getBlock() instanceof PuzzleLeverBlock l && l.stone() == Stone.BLACKSTONE, "the pouring channels' room is not blackstone by default");
        for (BlockPos p : land.keySet()) check(b.at(p) != land.get(p), "the room left the land at " + p);
        // the record outlives a restart: saved and read back whole (the land it replaced included)
        PuzzleTestRooms.Saved back = PuzzleTestRooms.Saved.load(level, PuzzleTestRooms.Saved.get(level).save(new net.minecraft.nbt.CompoundTag()));
        check(back.rooms().contains(b.room), "the room's record did not come back whole from its saved data");
        int kept = 0;
        for (BlockState old : b.room.old()) if (old == Blocks.GRASS_BLOCK.defaultBlockState() || old == Blocks.WATER.defaultBlockState()) kept++;
        check(kept == 2, "the record kept " + kept + " of the grass and the water it replaced");
        // a caller more than 32 blocks from every room (40 below: every test's rooms stand at the same height) clears nothing
        Heard far = new Heard();
        check(PuzzleTestRooms.CLEAR_REACH == 32, "the reach of a clear is " + PuzzleTestRooms.CLEAR_REACH + ", not 32");
        check(run(level, caller(level, b.feet.below(40), Direction.SOUTH, far), "dbl_dev puzzle clear") == 0 && index.byId(b.copy.id()) != null,
                "a clear 40 blocks away was not refused: " + far.last());
        // a caller outside the room, 20 below it and nearer to it than to any other test's room, clears it
        b.clearAndCheck(land, b.feet.below(20));
        for (BlockPos p : land.keySet()) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        b.finish();
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 120)
    public void a_room_is_never_built_over_a_block_entity_a_copy_or_another_room_and_an_unknown_id_builds_nothing(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        CopyIndex index = CopyIndex.get(level);
        for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        BlockPos feet = h.absolutePos(new BlockPos(12, 2, 1));
        Heard heard = new Heard();
        CommandSourceStack c = caller(level, feet, Direction.SOUTH, heard);
        int copies = index.all().size();
        // a chest where the room would stand: refused, the chest and its contents as they were, nothing built
        BlockPos chest = h.absolutePos(new BlockPos(12, 3, 8));
        level.setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
        ((net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(chest)).setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 3));
        BlockPos wall = feet.relative(Direction.SOUTH, 2).relative(Direction.EAST, 3);
        check(run(level, c, "dbl_dev puzzle libation_basins") == 0 && index.all().size() == copies, "a room was built over a chest: " + heard.last());
        check(level.getBlockState(wall).isAir() && level.getBlockState(chest).is(Blocks.CHEST)
                        && ((net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(chest)).getItem(0).getCount() == 3,
                "a refused room changed the land or the chest");
        level.setBlock(chest, Blocks.AIR.defaultBlockState(), 3);
        // a copy where the room would stand: refused
        DungeonCopy other = index.register(TrapBaseGameTests.absoluteBox(h, new BlockPos(2, 1, 10), new BlockPos(4, 3, 12)), false, List.of(), null, List.of(), CopyParts.NONE);
        check(run(level, c, "dbl_dev puzzle libation_basins") == 0 && index.all().size() == copies + 1 && level.getBlockState(wall).isAir(), "a room was built over a copy");
        index.remove(other.id());
        // too near the top of the world: refused, nothing set
        BlockPos high = new BlockPos(feet.getX(), level.getMaxBuildHeight() - 3, feet.getZ());
        level.setBlock(high.relative(Direction.SOUTH, 4).below(), Blocks.AIR.defaultBlockState(), 2);
        check(run(level, caller(level, high, Direction.SOUTH, heard), "dbl_dev puzzle libation_basins") == 0 && index.all().size() == copies
                && level.getBlockState(high.relative(Direction.SOUTH, 4).below()).isAir(), "a room was built past the top of the world: " + heard.last());
        // an unknown id or stone: nothing
        check(run(level, c, "dbl_dev puzzle no_such_puzzle") == 0 && run(level, c, "dbl_dev puzzle counterweights granite") == 0 && index.all().size() == copies,
                "an unknown puzzle or stone built something");
        // a room, its copy forgotten but its record kept, then another whose box reaches over the first's back wall (no block
        // entity there): refused by the room alone, nothing built
        BlockPos otherFeet = h.absolutePos(new BlockPos(12, 2, 22));
        check(run(level, caller(level, otherFeet, Direction.NORTH, heard), "dbl_dev puzzle light_of_the_shard") == 1, "the room was not built on clear land: " + heard.last());
        PuzzleTestRooms.Room first = PuzzleTestRooms.find(level, otherFeet.relative(Direction.NORTH, 4));
        check(first != null && first.box().isInside(otherFeet.relative(Direction.NORTH, 4)), "the room was not recorded");
        index.remove(first.copyId());
        check(run(level, c, "dbl_dev puzzle libation_basins") == 0 && index.all().size() == copies && level.getBlockState(wall).isAir(),
                "a room was built over another room: " + heard.last());
        // the listing names every room
        check(run(level, c, "dbl_dev puzzle") == 1 && PuzzleTestRooms.ids().stream().allMatch(id -> heard.last().contains(id)), "the listing said " + heard.last());
        check(PuzzleTestRooms.clear(level, first).ok(), "the room could not be cleared without its copy");
        check(level.getBlockState(wall).isAir(), "the clear left the wall");
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "dbl_puzzle_rooms_far")
    public void a_room_in_land_not_loaded_is_neither_built_nor_cleared_and_the_land_is_never_loaded(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        CopyIndex index = CopyIndex.get(level);
        // the far land 480 west, or north or south where the tests round it already hold the west (where this test stands
        // among the others moves as tests are added)
        BlockPos near = h.absolutePos(new BlockPos(12, 2, 1));
        BlockPos far = null;
        BoundingBox box = null;
        for (BlockPos to : List.of(new BlockPos(-480, 0, 0), new BlockPos(0, 0, -480), new BlockPos(0, 0, 480))) {
            far = near.offset(to);
            box = new BoundingBox(far.getX() - 6, far.getY() - 1, far.getZ() + 2, far.getX() + 6, far.getY() + 5, far.getZ() + 14);
            if (!anyLoaded(level, box)) break;
        }
        check(!anyLoaded(level, box), "the far land was already loaded; the test proves nothing");
        Heard heard = new Heard();
        int copies = index.all().size();
        check(run(level, caller(level, far, Direction.SOUTH, heard), "dbl_dev puzzle light_of_the_shard") == 0 && index.all().size() == copies,
                "a room was built in land not loaded: " + heard.last());
        check(!anyLoaded(level, box), "the build loaded the far land");
        // a room recorded there (as one left when its land unloaded): a clear is refused and loads nothing
        DungeonCopy copy = index.register(box, false, List.of(), null, List.of(), new CopyParts(List.of(), null, null, List.of(), LightOfTheShard.ID, List.of(far.offset(0, 0, 5))));
        PuzzleTestRooms.Room room = new PuzzleTestRooms.Room(copy.id(), LightOfTheShard.ID, Stone.TEMPLE, Direction.SOUTH, box, List.of(far.offset(0, 0, 5)), List.of());
        PuzzleTestRooms.Saved.get(level).add(room);
        try {
            check(run(level, caller(level, far.offset(0, 0, 4), Direction.SOUTH, heard), "dbl_dev puzzle clear") == 0, "a room in land not loaded was cleared");
            check(index.byId(copy.id()) != null && PuzzleTestRooms.find(level, far.offset(0, 0, 4)) != null, "a refused clear forgot the room or its copy");
            check(!anyLoaded(level, box), "the clear loaded the far land");
        } finally {
            PuzzleTestRooms.Saved.get(level).remove(room);
            index.remove(copy.id());
        }
        h.succeed();
    }

    /** Whether any chunk the box touches is loaded. */
    private static boolean anyLoaded(ServerLevel level, BoundingBox box) {
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) if (level.hasChunk(cx, cz)) return true;
        }
        return false;
    }

    @GameTest(template = EMPTY)
    public void the_dev_commands_and_their_rooms_exist_only_in_a_dev_run(GameTestHelper h) {
        // a jar build: the switch is off and nothing is registered
        CommandDispatcher<CommandSourceStack> jar = new CommandDispatcher<>();
        DevCommands.register(jar, false);
        check(jar.getRoot().getChildren().isEmpty(), "a jar build registers " + jar.getRoot().getChildren().size() + " commands");
        // a dev run: /dbl_dev with seal and puzzle, a room per built rule, each in every stone, and clear
        CommandDispatcher<CommandSourceStack> dev = new CommandDispatcher<>();
        DevCommands.register(dev, true);
        CommandNode<CommandSourceStack> puzzle = dev.getRoot().getChild("dbl_dev") == null ? null : dev.getRoot().getChild("dbl_dev").getChild("puzzle");
        check(puzzle != null && dev.getRoot().getChild("dbl_dev").getChild("seal") != null, "a dev run has no /dbl_dev seal or puzzle");
        check(puzzle.getChild("clear") != null, "no /dbl_dev puzzle clear");
        for (String id : List.of(LightOfTheShard.ID, PouringChannels.ID, Counterweights.ID, LibationBasins.ID, com.mrgregles.bsp_dungeons_bosses_loot.puzzle.RailYard.ID,
                com.mrgregles.bsp_dungeons_bosses_loot.puzzle.FittingStones.ID, com.mrgregles.bsp_dungeons_bosses_loot.puzzle.GlyphMurals.ID,
                com.mrgregles.bsp_dungeons_bosses_loot.puzzle.FoundersStars.ID, com.mrgregles.bsp_dungeons_bosses_loot.puzzle.BellPeal.ID,
                com.mrgregles.bsp_dungeons_bosses_loot.puzzle.TurningRings.ID, com.mrgregles.bsp_dungeons_bosses_loot.puzzle.ShadowClock.ID)) {
            check(PuzzleRules.rule(id) != null && PuzzleTestRooms.ids().contains(id) && puzzle.getChild(id) != null, "the built rule " + id + " has no room");
            for (Stone stone : Stone.values()) check(puzzle.getChild(id).getChild(PuzzleTestRooms.name(stone)) != null, "the " + id + " room has no " + stone + " form");
        }
        for (String id : PuzzleTestRooms.ids()) check(PuzzleRules.rule(id) != null, "the room " + id + " has no rule");
        // this run is a dev run: the switch is on and the server has the command
        check(TestBlocks.ENABLED && h.getLevel().getServer().getCommands().getDispatcher().getRoot().getChild("dbl_dev").getChild("puzzle") != null,
                "the dev run's server has no /dbl_dev puzzle");
        // only operators
        Heard heard = new Heard();
        CommandSourceStack player = new CommandSourceStack(heard, Vec3.ZERO, Vec2.ZERO, h.getLevel(), 0, "dbl_test_rooms", Component.literal("dbl_test_rooms"), h.getLevel().getServer(), null);
        check(!h.getLevel().getServer().getCommands().getDispatcher().getRoot().getChild("dbl_dev").canUse(player), "a player who is no operator can use /dbl_dev");
        h.succeed();
    }
}
