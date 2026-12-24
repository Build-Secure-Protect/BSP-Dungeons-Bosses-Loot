package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.RoomState;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.TrapSpot;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.SandSpoutBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.SealingDoorBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.SealingLeverBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.SealingPlateBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.SealingRooms;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapNearby;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapSandBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The Sealing Room (DBL-2e6): the plate seals both doors, which cannot be broken while shut; the sand never passes two
 * blocks and never fills a player's head space; the lever above it opens the room, from inside only; the timer; the sand
 * drops nothing; nothing seals from outside, from a room a player built (D127), from an unarmed part, or for players in
 * creative or spectator mode; the streams; the doors push whoever is in a doorway out (D156); the reset; the walls take a
 * minute a block to mine (D164); nothing loads a chunk; and a room left mid-cycle puts itself back.
 * Each test builds its own room in its own box: a corridor along x, 7 long, 3 wide and 4 high inside, doors at both
 * ends, the plate in the middle of its floor, three spouts in its ceiling and the lever in its north wall, two blocks up.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class SealingRoomGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final BlockPos INNER_MIN = new BlockPos(6, 2, 9), INNER_MAX = new BlockPos(12, 5, 11);
    private static final BlockPos PLATE = new BlockPos(9, 1, 10);
    private static final BlockPos LEVER = new BlockPos(10, 4, 8);
    private static final BlockPos[] SPOUTS = {new BlockPos(7, 6, 10), new BlockPos(9, 6, 10), new BlockPos(11, 6, 10)};
    private static final int[] DOOR_X = {5, 13};
    /** Where a player stands on the plate, and inside the room away from every stream. */
    private static final BlockPos ON_PLATE = PLATE.above(), QUIET_CORNER = new BlockPos(6, 2, 9);
    /** In the corridor past the west door: outside the room. */
    private static final BlockPos OUTSIDE = new BlockPos(3, 2, 10);
    private static final long FULL_SAND = SealingRooms.SHUT_TICKS + SealingRooms.SAND_DELAY_TICKS + SealingRooms.POUR_TICKS;

    // ---- the room --------------------------------------------------------------------------------------------------

    static BlockState door(boolean armed, boolean top) {
        return TrapBlocks.SEALING_DOOR.get().defaultBlockState().setValue(SealingDoorBlock.AXIS, Direction.Axis.X).setValue(SealingDoorBlock.TOP, top)
                .setValue(TrapBlock.ARMED, armed);
    }

    static BlockState plate(boolean armed) {
        return TrapBlocks.SEALING_PLATE.get().defaultBlockState().setValue(TrapBlock.ARMED, armed);
    }

    static BlockState spout(boolean armed) {
        return TrapBlocks.SAND_SPOUT.get().defaultBlockState().setValue(TrapBlock.ARMED, armed);
    }

    static BlockState lever(boolean armed) {
        return TrapBlocks.SEALING_LEVER.get().defaultBlockState().setValue(SealingLeverBlock.FACING, Direction.SOUTH).setValue(TrapBlock.ARMED, armed);
    }

    static List<BlockPos> doors() {
        List<BlockPos> out = new ArrayList<>();
        for (int x : DOOR_X) for (int y = 2; y <= 5; y++) for (int z = 9; z <= 11; z++) out.add(new BlockPos(x, y, z));
        return out;
    }

    /** The rooms of the tests now running, whose shells {@link #watchItems} watches for new items. */
    private static final List<Room> ROOMS = new ArrayList<>();
    private static boolean watching;

    /**
     * Starts recording, for {@code room} until it ends, every item that comes into being inside its shell (D518): an item
     * joining the level for the first time (not one loaded from a saved chunk) at a place in the shell.
     */
    static void watchItems(Room room) {
        ROOMS.add(room);
        if (watching) return;
        watching = true;
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.entity.EntityJoinLevelEvent e) -> {
            if (ROOMS.isEmpty() || e.loadedFromDisk() || !(e.getEntity() instanceof ItemEntity item) || !(e.getLevel() instanceof ServerLevel level)) return;
            for (Room r : ROOMS) {
                if (r.level == level && AABB.of(r.shell()).inflate(0.5).contains(item.position())) r.bornInside.add(item.getUUID());
            }
        });
    }

    /** One test's room in its box, the copy over the whole box, and the test's players; {@link #finish} cleans up. */
    static final class Room {
        final GameTestHelper h;
        final ServerLevel level;
        final CopyIndex index;
        final AABB box;
        final List<DungeonCopy> copies = new ArrayList<>();
        final List<ServerPlayer> players = new ArrayList<>();
        /**
         * The items that came into being inside the room or its shell while the room stood (D516, D518), the only ones
         * {@link #expectNoItems} counts: one already lying there when the test began, or born in the world outside the
         * shell (the test world's own ground: rails, plants, drops its water carries in) and drifted in, is left out.
         */
        final Set<UUID> bornInside = new HashSet<>();
        DungeonCopy copy;

        /** Builds the room: stone shell, armed parts, and (if {@code own}) registers it as the copy's own room. */
        Room(GameTestHelper h, boolean own) {
            this.h = h;
            this.level = h.getLevel();
            this.index = CopyIndex.get(level);
            this.box = CrumblingTilesGameTests.box(h);
            watchItems(this);
            for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            for (int x = 5; x <= 13; x++) {
                for (int y = 2; y <= 5; y++) {
                    h.setBlock(new BlockPos(x, y, 8), Blocks.STONE);
                    h.setBlock(new BlockPos(x, y, 12), Blocks.STONE);
                }
                for (int z = 8; z <= 12; z++) h.setBlock(new BlockPos(x, 6, z), Blocks.STONE);
            }
            for (BlockPos d : doors()) h.setBlock(d, door(true, d.getY() == 5));
            h.setBlock(PLATE, plate(true));
            for (BlockPos s : SPOUTS) h.setBlock(s, spout(true));
            h.setBlock(LEVER, lever(true));
            if (own) copy = register(spots(), List.of(inner()));
        }

        BoundingBox inner() {
            return TrapBaseGameTests.absoluteBox(h, INNER_MIN, INNER_MAX);
        }

        List<TrapSpot> spots() {
            List<TrapSpot> spots = new ArrayList<>();
            for (BlockPos d : doors()) spots.add(new TrapSpot(h.absolutePos(d), SealingRooms.DOOR_ID, Direction.EAST, ""));
            spots.add(new TrapSpot(h.absolutePos(PLATE), SealingRooms.PLATE_ID, Direction.NORTH, ""));
            for (BlockPos s : SPOUTS) spots.add(new TrapSpot(h.absolutePos(s), SealingRooms.SPOUT_ID, Direction.NORTH, ""));
            spots.add(new TrapSpot(h.absolutePos(LEVER), SealingRooms.LEVER_ID, Direction.SOUTH, ""));
            return spots;
        }

        DungeonCopy register(List<TrapSpot> spots, List<BoundingBox> rooms) {
            DungeonCopy c = index.register(TrapBaseGameTests.absoluteBox(h, BlockPos.ZERO, new BlockPos(23, 9, 23)), false, spots, null, rooms);
            copies.add(c);
            return c;
        }

        ServerPlayer player(GameType mode, BlockPos feet) {
            ServerPlayer p = mode == GameType.SURVIVAL ? PendulumBladeGameTests.vulnerablePlayer(h) : MockPlayers.serverPlayer(h, mode);
            Vec3 at = Vec3.atBottomCenterOf(h.absolutePos(feet));
            p.moveTo(at.x, at.y, at.z, 0, 0);
            players.add(p);
            TrapNearby.addPlayerForTests(p, box);
            return p;
        }

        RoomState state() {
            return index.roomState(copy.id(), 0);
        }

        RoomState needState() {
            RoomState s = state();
            if (s == null) throw new GameTestAssertException("the room is not in a cycle");
            return s;
        }

        SealingRooms.Phase phase() {
            return SealingRooms.phase(state(), level.getGameTime());
        }

        void step(ServerPlayer p) {
            CrumblingTilesGameTests.standOn(h, p, PLATE);
        }

        BlockState at(BlockPos rel) {
            return h.getBlockState(rel);
        }

        void expectDoors(boolean shut, String when) {
            for (BlockPos d : doors()) {
                BlockState s = at(d);
                if (!(s.getBlock() instanceof SealingDoorBlock)) throw new GameTestAssertException(when + ": the door at " + d + " is gone: " + s);
                if (s.getValue(SealingDoorBlock.SHUT) != shut) throw new GameTestAssertException(when + ": the door at " + d + " is " + (shut ? "open" : "shut"));
            }
        }

        boolean allDoors(boolean shut) {
            for (BlockPos d : doors()) if (SealingDoorBlock.isShut(at(d)) != shut) return false;
            return true;
        }

        /** The trap sand's layers at {@code rel}, 0 for none. */
        int sand(BlockPos rel) {
            BlockState s = at(rel);
            return s.is(TrapBlocks.TRAP_SAND.get()) ? s.getValue(TrapSandBlock.LAYERS) : 0;
        }

        /** Throws if any block of the test's box holds trap sand where the rules forbid it: above two blocks, or anywhere at all if {@code none}. */
        void expectSandWithin(boolean none, String when) {
            for (int x = 0; x < 24; x++) for (int y = 0; y < 10; y++) for (int z = 0; z < 24; z++) {
                BlockPos p = new BlockPos(x, y, z);
                if (sand(p) == 0) continue;
                boolean inRoom = x >= INNER_MIN.getX() && x <= INNER_MAX.getX() && z >= INNER_MIN.getZ() && z <= INNER_MAX.getZ()
                        && y >= INNER_MIN.getY() && y < INNER_MIN.getY() + SealingRooms.SAND_LAYERS;
                if (none || !inRoom) throw new GameTestAssertException(when + ": trap sand at " + p);
            }
        }

        /** The room's shell, in the level: the inner space and its walls, floor and roof. */
        BoundingBox shell() {
            return TrapBaseGameTests.absoluteBox(h, INNER_MIN.offset(-1, -1, -1), INNER_MAX.offset(1, 1, 1));
        }

        /**
         * No item that came into being inside the room or its shell while the room stood lies in or round it (D516, D518),
         * whatever it is; items from before the test, or from the world outside the shell, are left out ({@link #bornInside}).
         */
        void expectNoItems(String when) {
            List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, AABB.of(shell()).inflate(1), e -> bornInside.contains(e.getUUID()));
            if (!items.isEmpty()) throw new GameTestAssertException(when + ": items lie in the box: " + items);
        }

        /** The player pulls the lever on {@code face}; returns the result. */
        InteractionResult pull(ServerPlayer p, Direction face) {
            BlockPos abs = h.absolutePos(LEVER);
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(abs).relative(face, 0.5), face, abs, false);
            return at(LEVER).use(level, p, InteractionHand.MAIN_HAND, hit);
        }

        void end() {
            ROOMS.remove(this);
            for (ServerPlayer p : players) TrapNearby.removePlayerForTests(p);
            for (DungeonCopy c : copies) index.remove(c.id());
        }

        void finish(Runnable check) {
            try {
                check.run();
            } finally {
                end();
                h.killAllEntities();
            }
        }
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new GameTestAssertException(what);
    }

    // ---- sealing ---------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void the_plate_shuts_both_doors_which_cannot_be_broken_while_shut(GameTestHelper h) {
        Room r = new Room(h, true);
        ServerPlayer player = r.player(GameType.SURVIVAL, ON_PLATE);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_PICKAXE));
        BlockPos west = new BlockPos(5, 2, 10), absWest = h.absolutePos(west);
        long[] pressed = new long[1];
        h.startSequence()
                .thenExecute(() -> {
                    BlockState open = r.at(west);
                    check(open.getDestroyProgress(player, r.level, absWest) > 0, "an open door cannot be mined");
                    check(open.getExplosionResistance(r.level, absWest, null) == SealingDoorBlock.OPEN_RESISTANCE, "an open door resists explosions as more than stone");
                    r.step(player);
                    RoomState s = r.needState();
                    pressed[0] = s.pressed();
                    check(r.at(PLATE).getValue(SealingPlateBlock.PRESSED), "the plate did not sink");
                })
                .thenWaitUntil(() -> check(r.allDoors(true), "the doors are not shut yet"))
                .thenExecute(() -> r.finish(() -> {
                    long took = r.level.getGameTime() - pressed[0];
                    check(took >= SealingRooms.SHUT_TICKS && took <= SealingRooms.SHUT_TICKS + 1, "the doors shut " + took + " ticks after the plate, not " + SealingRooms.SHUT_TICKS);
                    r.expectDoors(true, "shut");
                    for (BlockPos d : doors()) {
                        BlockPos abs = h.absolutePos(d);
                        BlockState s = r.at(d);
                        check(s.getDestroyProgress(player, r.level, abs) == 0, "a shut door at " + d + " can be mined");
                        check(s.getExplosionResistance(r.level, abs, null) >= SealingDoorBlock.SHUT_RESISTANCE, "a shut door gives way to explosions");
                        check(!s.getCollisionShape(r.level, abs).isEmpty(), "a shut door at " + d + " can be walked through");
                    }
                    BlockState shut = r.at(west);
                    check(shut.getDestroySpeed(r.level, absWest) < 0, "the door's hardness is not -1 for other mods");
                    // a player hits it as the game does, start and stop
                    player.gameMode.handleBlockBreakAction(absWest, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, Direction.EAST, r.level.getMaxBuildHeight(), 0);
                    player.gameMode.handleBlockBreakAction(absWest, ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, Direction.EAST, r.level.getMaxBuildHeight(), 0);
                    check(SealingDoorBlock.isShut(r.at(west)), "a player broke a shut door");
                    // a blast in the corridor outside the west door
                    Vec3 blast = Vec3.atCenterOf(h.absolutePos(new BlockPos(4, 3, 10)));
                    r.level.explode(null, blast.x, blast.y, blast.z, 2.0F, Level.ExplosionInteraction.BLOCK);
                    for (int x : DOOR_X) for (int y = 2; y <= 5; y++) for (int z = 9; z <= 11; z++) {
                        check(SealingDoorBlock.isShut(r.at(new BlockPos(x, y, z))), "the blast broke a shut door at " + new BlockPos(x, y, z));
                    }
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void the_sand_stops_at_two_blocks_lifts_players_and_never_fills_their_head_space(GameTestHelper h) {
        Room r = new Room(h, true);
        ServerPlayer onPlate = r.player(GameType.SURVIVAL, ON_PLATE);
        ServerPlayer corner = r.player(GameType.SURVIVAL, QUIET_CORNER);
        int floorY = h.absolutePos(INNER_MIN).getY();
        int[] deepest = new int[1];
        h.onEachTick(() -> {
            if (r.copy == null || r.state() == null) return;
            r.expectSandWithin(false, "while pouring");
            for (ServerPlayer p : List.of(onPlate, corner)) {
                if (!r.level.noCollision(p, p.getBoundingBox().deflate(1.0E-4))) throw new GameTestAssertException("a player is inside a block at " + p.position());
                BlockPos head = BlockPos.containing(p.getEyePosition());
                if (!r.level.getBlockState(head).isAir()) throw new GameTestAssertException("a player's head is in " + r.level.getBlockState(head));
            }
            int steps = SealingRooms.sandSteps(r.state(), r.level.getGameTime());
            deepest[0] = Math.max(deepest[0], steps);
        });
        h.startSequence()
                .thenExecute(() -> r.step(onPlate))
                .thenWaitUntil(() -> check(r.level.getGameTime() >= r.needState().pressed() + FULL_SAND + 20, "the sand is still pouring"))
                .thenExecute(() -> r.finish(() -> {
                    check(deepest[0] == SealingRooms.SAND_STEPS, "the sand went " + deepest[0] + " eighths deep, not " + SealingRooms.SAND_STEPS);
                    for (int x = INNER_MIN.getX(); x <= INNER_MAX.getX(); x++) for (int z = INNER_MIN.getZ(); z <= INNER_MAX.getZ(); z++) {
                        check(r.sand(new BlockPos(x, 2, z)) == 8 && r.sand(new BlockPos(x, 3, z)) == 8, "the sand at " + x + ", " + z + " is not two blocks deep");
                        check(r.at(new BlockPos(x, 4, z)).isAir() && r.at(new BlockPos(x, 5, z)).isAir(), "the two blocks over the sand at " + x + ", " + z + " are not air");
                    }
                    for (ServerPlayer p : List.of(onPlate, corner)) {
                        check(Math.abs(p.getY() - (floorY + SealingRooms.SAND_LAYERS)) < 1.0E-6, "a player was not lifted onto the sand: at " + p.getY());
                    }
                    for (BlockPos s : SPOUTS) check(!r.at(s).getValue(SandSpoutBlock.POURING), "a spout still pours after the sand stopped");
                    check(r.phase() == SealingRooms.Phase.SHUT, "the room is not still shut");
                    r.expectNoItems("the full room");
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void the_lever_sits_above_the_sand_and_opens_the_room_from_inside_only(GameTestHelper h) {
        Room r = new Room(h, true);
        ServerPlayer inside = r.player(GameType.SURVIVAL, ON_PLATE);
        ServerPlayer outside = r.player(GameType.SURVIVAL, OUTSIDE);
        h.startSequence()
                .thenExecute(() -> r.step(inside))
                .thenWaitUntil(() -> check(r.level.getGameTime() >= r.needState().pressed() + FULL_SAND, "the sand is still pouring"))
                .thenExecute(() -> r.finish(() -> {
                    int floorY = h.absolutePos(INNER_MIN).getY();
                    check(h.absolutePos(LEVER).getY() >= floorY + SealingRooms.SAND_LAYERS, "the lever is below the highest sand");
                    check(r.at(LEVER.south()).isAir(), "the lever's front is covered: " + r.at(LEVER.south()));
                    // from outside the room, and on its back from inside: nothing
                    r.pull(outside, Direction.SOUTH);
                    check(r.phase() == SealingRooms.Phase.SHUT && r.allDoors(true), "a player outside opened the room");
                    r.pull(inside, Direction.NORTH);
                    check(r.phase() == SealingRooms.Phase.SHUT && r.allDoors(true), "the lever's back opened the room");
                    check(inside.distanceToSqr(Vec3.atCenterOf(h.absolutePos(LEVER))) < 4.5 * 4.5, "the lever is out of a standing player's reach");
                    InteractionResult result = r.pull(inside, Direction.SOUTH);
                    check(result.consumesAction(), "pulling the lever did nothing: " + result);
                    check(r.phase() == SealingRooms.Phase.OPEN, "the room is not open after the lever");
                    r.expectDoors(false, "after the lever");
                    r.expectSandWithin(true, "after the lever");
                    check(r.at(LEVER).getValue(SealingLeverBlock.LIT), "the lever's shard did not light");
                    r.expectNoItems("after the lever");
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = SealingRooms.SHUT_TICKS + SealingRooms.OPEN_AFTER_TICKS + 200)
    public void the_timer_opens_the_room_two_minutes_after_the_doors_shut(GameTestHelper h) {
        Room r = new Room(h, true);
        ServerPlayer player = r.player(GameType.SURVIVAL, ON_PLATE);
        h.startSequence()
                .thenExecute(() -> r.step(player))
                .thenWaitUntil(() -> check(r.needState().isOpen(), "the room has not opened yet"))
                .thenExecute(() -> r.finish(() -> {
                    RoomState s = r.needState();
                    check(s.opened() == SealingRooms.timerOpensAt(s), "the room opened at " + (s.opened() - s.pressed()) + " ticks, not "
                            + (SealingRooms.SHUT_TICKS + SealingRooms.OPEN_AFTER_TICKS));
                    r.expectDoors(false, "after the timer");
                    r.expectSandWithin(true, "after the timer");
                    r.expectNoItems("after the timer");
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void the_room_resets_thirty_seconds_after_it_opens_and_seals_again(GameTestHelper h) {
        Room r = new Room(h, true);
        ServerPlayer player = r.player(GameType.SURVIVAL, ON_PLATE);
        long[] opened = new long[1];
        h.startSequence()
                .thenExecute(() -> r.step(player))
                .thenWaitUntil(() -> check(r.allDoors(true), "the doors are not shut yet"))
                .thenExecute(() -> {
                    check(r.pull(player, Direction.SOUTH).consumesAction(), "the lever did not open the room");
                    // backdated: 30 s less 10 ticks ago
                    RoomState s = r.needState();
                    opened[0] = r.level.getGameTime() - SealingRooms.RESET_TICKS + 10;
                    r.index.setRoomState(r.copy.id(), 0, new RoomState(s.pressed(), opened[0]));
                    r.step(player);
                    check(r.needState().opened() == opened[0], "stepping on the plate while the room was open started it again");
                })
                .thenWaitUntil(() -> check(r.state() == null, "the room has not reset yet"))
                .thenExecute(() -> {
                    long took = r.level.getGameTime() - opened[0];
                    check(took >= SealingRooms.RESET_TICKS && took <= SealingRooms.RESET_TICKS + 1, "the room reset " + took + " ticks after it opened");
                    check(!r.at(PLATE).getValue(SealingPlateBlock.PRESSED), "the plate did not rise");
                    check(!r.at(LEVER).getValue(SealingLeverBlock.LIT), "the lever did not go dull");
                    r.expectDoors(false, "reset");
                    r.step(player);
                    check(r.phase() == SealingRooms.Phase.SEALING, "the reset room did not seal again");
                })
                .thenWaitUntil(() -> check(r.allDoors(true), "the doors did not shut the second time"))
                .thenExecute(() -> r.finish(() -> {
                }))
                .thenSucceed();
    }

    // ---- nothing created for keeps ---------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void the_sand_drops_nothing_and_never_stays_outside_its_room(GameTestHelper h) {
        Room r = new Room(h, true);
        ServerPlayer player = r.player(GameType.SURVIVAL, ON_PLATE);
        BlockPos stray = new BlockPos(18, 2, 18);
        BlockPos dug = new BlockPos(12, 3, 11);
        h.startSequence()
                .thenExecute(() -> {
                    check(TrapBlocks.TRAP_SAND.get().asItem() == Items.AIR, "trap sand has an item");
                    h.setBlock(stray, TrapBlocks.TRAP_SAND.get().defaultBlockState().setValue(TrapSandBlock.LAYERS, 8));
                    r.step(player);
                })
                .thenWaitUntil(() -> check(r.level.getGameTime() >= r.needState().pressed() + FULL_SAND, "the sand is still pouring"))
                .thenExecute(() -> {
                    // water from the test world's own ground may flow into the cell once the sand has gone (D518)
                    check(!r.at(stray).is(TrapBlocks.TRAP_SAND.get()), "trap sand outside every room is still there: " + r.at(stray));
                    BlockState sand = r.at(dug);
                    BlockPos abs = h.absolutePos(dug);
                    check(sand.getPistonPushReaction() == PushReaction.BLOCK, "a piston can push trap sand");
                    check(Block.getDrops(sand, r.level, abs, null, player, TrapBaseGameTests.tool(Items.DIAMOND_SHOVEL, Enchantments.SILK_TOUCH, 1)).isEmpty(),
                            "trap sand drops to a silk-touch shovel");
                    check(Block.getDrops(sand, r.level, abs, null, player, new ItemStack(Items.DIAMOND_SHOVEL)).isEmpty(), "trap sand drops to a shovel");
                    player.setItemInHand(InteractionHand.MAIN_HAND, TrapBaseGameTests.tool(Items.DIAMOND_SHOVEL, Enchantments.SILK_TOUCH, 1));
                    check(player.gameMode.destroyBlock(abs), "the player could not dig the sand");
                    check(r.at(LEVER).is(TrapBlocks.SEALING_LEVER.get()), "the lever is gone");
                    check(r.pull(player, Direction.SOUTH).consumesAction(), "the lever did not open the room");
                })
                .thenIdle(SealingRooms.HEAL_TICKS + 5)
                .thenExecute(() -> r.finish(() -> {
                    r.expectSandWithin(true, "after the room opened");
                    r.expectNoItems("after the sand crumbled");
                }))
                .thenSucceed();
    }

    // ---- who and what it answers to --------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_plate_pressed_from_outside_or_by_anything_but_a_player_does_nothing(GameTestHelper h) {
        Room r = new Room(h, true);
        BlockPos abs = h.absolutePos(PLATE);
        Zombie zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE, Vec3.atBottomCenterOf(ON_PLATE));
        ItemEntity item = new ItemEntity(r.level, abs.getX() + 0.5, abs.getY() + 1.0, abs.getZ() + 0.5, new ItemStack(Items.STONE));
        item.setNeverPickUp();
        r.level.addFreshEntity(item);
        Arrow arrow = new Arrow(r.level, abs.getX() + 0.5, abs.getY() + 1.0, abs.getZ() + 0.5);
        r.level.addFreshEntity(arrow);
        ServerPlayer outside = r.player(GameType.SURVIVAL, OUTSIDE);
        h.startSequence()
                .thenExecute(() -> {
                    BlockState plate = r.at(PLATE);
                    for (Entity e : new Entity[]{zombie, item, arrow}) plate.getBlock().stepOn(r.level, abs, plate, e);
                    // redstone power beside it, under the floor
                    h.setBlock(PLATE.below(), Blocks.REDSTONE_BLOCK);
                    // a player standing in the corridor outside: the room's own plate is not under them
                    check(!SealingRooms.press(r.level, abs, plate, outside), "a player outside the room sealed it");
                })
                .thenIdle(SealingRooms.SHUT_TICKS + 10)
                .thenExecute(() -> r.finish(() -> {
                    check(r.state() == null, "the room sealed with nobody inside on its plate");
                    r.expectDoors(false, "after mobs, items, arrows and redstone");
                    check(!r.at(PLATE).getValue(SealingPlateBlock.PRESSED), "the plate sank");
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_room_a_player_builds_never_seals_but_its_own_plate_set_back_does(GameTestHelper h) {
        Room r = new Room(h, false);
        // the land is a dungeon copy, so the parts a player sets down are armed (D115), but it has no Sealing Room
        DungeonCopy plain = r.register(List.of(), List.of());
        ServerPlayer builder = r.player(GameType.SURVIVAL, new BlockPos(18, 2, 18));
        ServerPlayer walker = r.player(GameType.SURVIVAL, ON_PLATE);
        BlockPos other = new BlockPos(7, 1, 10);
        h.startSequence()
                .thenExecute(() -> {
                    h.setBlock(PLATE, Blocks.AIR);
                    BlockState set = TrapBaseGameTests.setDown(h, builder, new ItemStack(TrapBlocks.SEALING_PLATE_ITEM.get()), PLATE);
                    check(TrapBlock.isArmed(set), "a plate set down inside a copy is not armed");
                    r.step(walker);
                    check(r.index.roomState(plain.id(), 0) == null, "a room with no record sealed");
                })
                .thenIdle(SealingRooms.SHUT_TICKS + 5)
                .thenExecute(() -> {
                    r.expectDoors(false, "a player-built room");
                    // now the room is the copy's own, but the player sets a second plate where the dungeon put none
                    r.index.remove(plain.id());
                    r.copy = r.register(r.spots(), List.of(r.inner()));
                    h.setBlock(other, Blocks.AIR);
                    TrapBaseGameTests.setDown(h, builder, new ItemStack(TrapBlocks.SEALING_PLATE_ITEM.get()), other);
                    CrumblingTilesGameTests.standOn(h, walker, other);
                    check(r.state() == null, "a plate a player set down in the room sealed it");
                    // the dungeon's own spot, its plate set back by hand: the spot list says it is the room's own
                    r.step(walker);
                    check(r.state() != null, "the room's own plate, set back on its spot, did not seal it");
                })
                .thenWaitUntil(() -> check(r.allDoors(true), "the doors did not shut"))
                .thenExecute(() -> r.finish(() -> {
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void an_unarmed_part_does_nothing(GameTestHelper h) {
        Room r = new Room(h, true);
        ServerPlayer player = r.player(GameType.SURVIVAL, ON_PLATE);
        BlockPos unarmedDoor = new BlockPos(13, 3, 10);
        h.startSequence()
                .thenExecute(() -> {
                    h.setBlock(PLATE, plate(false));
                    r.step(player);
                    check(r.state() == null, "an unarmed plate sealed the room");
                    h.setBlock(PLATE, plate(true));
                    h.setBlock(LEVER, lever(false));
                    r.step(player);
                    check(r.state() == null, "the room sealed with only an unarmed lever, which cannot open it");
                    h.setBlock(LEVER, Blocks.STONE);
                    r.step(player);
                    check(r.state() == null, "the room sealed with no lever");
                    h.setBlock(LEVER, lever(true));
                    h.setBlock(LEVER.south(), Blocks.STONE);
                    r.step(player);
                    check(r.state() == null, "the room sealed with its lever's front blocked");
                    h.setBlock(LEVER.south(), Blocks.AIR);
                    h.setBlock(unarmedDoor, door(false, false));
                    r.step(player);
                    check(r.state() != null, "the armed room did not seal");
                })
                .thenWaitUntil(() -> check(SealingDoorBlock.isShut(r.at(new BlockPos(13, 2, 10))), "the armed doors are not shut yet"))
                .thenExecute(() -> r.finish(() -> {
                    check(!SealingDoorBlock.isShut(r.at(unarmedDoor)), "an unarmed door shut");
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void players_in_creative_or_spectator_mode_are_left_alone(GameTestHelper h) {
        Room r = new Room(h, true);
        ServerPlayer creative = r.player(GameType.CREATIVE, ON_PLATE);
        ServerPlayer spectator = r.player(GameType.SPECTATOR, ON_PLATE);
        ServerPlayer survivor = r.player(GameType.SURVIVAL, ON_PLATE);
        float[] health = new float[1];
        int floorY = h.absolutePos(INNER_MIN).getY();
        h.startSequence()
                .thenExecute(() -> {
                    r.step(creative);
                    check(r.state() == null, "a creative player sealed the room");
                    BlockPos abs = h.absolutePos(PLATE);
                    check(!SealingRooms.press(r.level, abs, r.at(PLATE), spectator), "a spectator sealed the room");
                    check(r.state() == null, "a spectator sealed the room");
                    r.step(survivor);
                    check(r.state() != null, "a survival player did not seal the room");
                    // the creative player stands under the first spout; the spectator stays on the floor by the plate
                    Vec3 under = Vec3.atBottomCenterOf(h.absolutePos(SPOUTS[0].atY(2)));
                    creative.moveTo(under.x, under.y, under.z);
                    Vec3 floor = Vec3.atBottomCenterOf(h.absolutePos(ON_PLATE));
                    spectator.moveTo(floor.x, floor.y, floor.z);
                    health[0] = creative.getHealth();
                })
                .thenWaitUntil(() -> check(r.level.getGameTime() >= r.needState().pressed() + FULL_SAND, "the sand is still pouring"))
                .thenExecute(() -> r.finish(() -> {
                    check(creative.getHealth() == health[0] && creative.getLastDamageSource() == null, "a stream hurt a creative player");
                    check(Math.abs(spectator.getY() - floorY) < 1.0E-6, "a spectator was moved by the sand");
                    check(Math.abs(creative.getY() - (floorY + SealingRooms.SAND_LAYERS)) < 1.0E-6, "a creative player was left inside the sand");
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void a_stream_hurts_whoever_stands_under_it_one_a_second(GameTestHelper h) {
        Room r = new Room(h, true);
        ServerPlayer presser = r.player(GameType.SURVIVAL, QUIET_CORNER);
        ServerPlayer under = r.player(GameType.SURVIVAL, SPOUTS[0].atY(2));
        ServerPlayer beside = r.player(GameType.SURVIVAL, QUIET_CORNER.east(2));
        // full diamond armour: the streams' damage is not lessened by it
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack piece = new ItemStack(slot == EquipmentSlot.HEAD ? Items.DIAMOND_HELMET : slot == EquipmentSlot.CHEST ? Items.DIAMOND_CHESTPLATE
                    : slot == EquipmentSlot.LEGS ? Items.DIAMOND_LEGGINGS : Items.DIAMOND_BOOTS);
            under.setItemSlot(slot, piece);
            under.getAttributes().addTransientAttributeModifiers(piece.getAttributeModifiers(slot));
        }
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, Vec3.atBottomCenterOf(SPOUTS[2].atY(2)));
        long[] firstHit = new long[1];
        h.startSequence()
                .thenExecute(() -> {
                    check(under.getArmorValue() >= 20, "the armour was not put on: " + under.getArmorValue());
                    CrumblingTilesGameTests.standOn(h, presser, PLATE);
                    Vec3 back = Vec3.atBottomCenterOf(h.absolutePos(QUIET_CORNER));
                    presser.moveTo(back.x, back.y, back.z); // stepped on the plate, then off to the corner, away from the streams
                })
                .thenWaitUntil(() -> check(under.getHealth() < under.getMaxHealth(), "the stream has not hurt anyone yet"))
                .thenExecute(() -> {
                    RoomState s = r.needState();
                    firstHit[0] = r.level.getGameTime();
                    check(firstHit[0] - SealingRooms.sandStart(s) <= 1, "the first hit came " + (firstHit[0] - SealingRooms.sandStart(s)) + " ticks after the pour began");
                    check(under.getMaxHealth() - under.getHealth() == SealingRooms.STREAM_DAMAGE, "the stream hurt a player in diamond armour for " + (under.getMaxHealth() - under.getHealth()));
                    check(under.getLastDamageSource() != null && under.getLastDamageSource().is(SealingRooms.DAMAGE_TYPE), "the hurt was not the stream's own");
                    check(under.getLastDamageSource().is(DamageTypeTags.BYPASSES_ARMOR), "the stream's damage is not marked to pass armour");
                    under.invulnerableTime = 0; // a test player is never ticked: its hurt cooldown would never run down
                })
                .thenWaitUntil(() -> check(under.getHealth() <= under.getMaxHealth() - 2 * SealingRooms.STREAM_DAMAGE, "no second hit yet"))
                .thenExecute(() -> r.finish(() -> {
                    long gap = r.level.getGameTime() - firstHit[0];
                    check(gap >= SealingRooms.STREAM_EVERY - 1 && gap <= SealingRooms.STREAM_EVERY + 1, "the second hit came " + gap + " ticks after the first");
                    check(beside.getHealth() == beside.getMaxHealth(), "a player beside the streams was hurt");
                    check(presser.getHealth() == presser.getMaxHealth(), "the player in the quiet corner was hurt");
                    check(pig.getHealth() < pig.getMaxHealth(), "a pig under a stream was not hurt");
                    check(r.at(LEVER).getValue(SealingLeverBlock.LIT) == false, "the lever lit while shut");
                }))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void the_doors_push_whoever_stands_in_a_doorway_out_into_the_corridor_else_into_the_room(GameTestHelper h) {
        Room r = new Room(h, true);
        ServerPlayer presser = r.player(GameType.SURVIVAL, ON_PLATE);
        // west doorway: a pig and a player, the corridor free behind them; they go out
        BlockPos westPig = new BlockPos(5, 2, 10), westPlayer = new BlockPos(5, 2, 11);
        Pig out = h.spawnWithNoFreeWill(EntityType.PIG, Vec3.atBottomCenterOf(westPig));
        ServerPlayer standing = r.player(GameType.SURVIVAL, westPlayer);
        // east doorway: the corridor behind is walled up; the pig goes into the room
        BlockPos eastPig = new BlockPos(13, 2, 10);
        h.setBlock(eastPig.east(), Blocks.STONE);
        h.setBlock(eastPig.east().above(), Blocks.STONE);
        Pig in = h.spawnWithNoFreeWill(EntityType.PIG, Vec3.atBottomCenterOf(eastPig));
        // west doorway, north row: walled on both sides; that block waits open until the corridor is cleared
        BlockPos stuck = new BlockPos(5, 2, 9);
        h.setBlock(stuck.west(), Blocks.STONE);
        h.setBlock(stuck.east(), Blocks.STONE);
        Pig held = h.spawnWithNoFreeWill(EntityType.PIG, Vec3.atBottomCenterOf(stuck));
        double westFace = h.absolutePos(westPig).getX() + 3 / 16.0, eastFace = h.absolutePos(eastPig).getX() + 3 / 16.0;
        h.startSequence()
                .thenExecute(() -> r.step(presser))
                .thenWaitUntil(() -> check(SealingDoorBlock.isShut(r.at(westPig)) && SealingDoorBlock.isShut(r.at(eastPig)), "the doors are not shut yet"))
                .thenExecute(() -> {
                    check(out.getBoundingBox().maxX < westFace, "the pig was not pushed out into the corridor: " + out.getBoundingBox());
                    check(standing.getBoundingBox().maxX < westFace && SealingDoorBlock.isShut(r.at(westPlayer)), "the player was not pushed out: " + standing.position());
                    check(in.getBoundingBox().maxX < eastFace && r.inner().isInside(in.blockPosition()), "the pig was not pushed into the room: " + in.position());
                    check(!SealingDoorBlock.isShut(r.at(stuck)), "the door shut on a pig with nowhere to go");
                    check(r.level.noCollision(held), "the held pig is inside a block");
                    for (Pig pig : List.of(out, in)) check(r.level.noCollision(pig), "a pushed pig is inside a block");
                    h.setBlock(stuck.west(), Blocks.AIR);
                })
                .thenWaitUntil(() -> check(SealingDoorBlock.isShut(r.at(stuck)), "the door did not shut once the corridor was clear"))
                .thenExecute(() -> r.finish(() -> {
                    check(held.getBoundingBox().maxX < westFace, "the held pig was not pushed out once it could be");
                    r.expectDoors(true, "all shut");
                }))
                .thenSucceed();
    }

    // ---- the walls -------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public void every_block_round_the_room_takes_a_minute_to_mine_and_no_blast_or_wither_breaks_it(GameTestHelper h) {
        Room r = new Room(h, true);
        ServerPlayer miner = r.player(GameType.SURVIVAL, ON_PLATE);
        ItemStack pick = TrapBaseGameTests.tool(Items.NETHERITE_PICKAXE, Enchantments.BLOCK_EFFICIENCY, 5);
        miner.setItemInHand(InteractionHand.MAIN_HAND, pick);
        miner.setOnGround(true); // a test player is never moved onto the ground: in the air a player mines a fifth as fast
        miner.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DIG_SPEED, 6000, 1));
        BlockPos outside = new BlockPos(18, 2, 18);
        h.setBlock(outside, Blocks.STONE);
        r.finish(() -> {
            float free = r.at(outside).getDestroyProgress(miner, r.level, h.absolutePos(outside));
            check(free >= 1.0F, "the best pickaxe does not break plain stone outside at once: " + free);
            // walls, floor, ceiling, corners, the lever, a spout, the plate, an open door
            BlockPos[] shell = {new BlockPos(8, 3, 8), new BlockPos(8, 3, 12), new BlockPos(7, 1, 9), new BlockPos(7, 6, 11), new BlockPos(5, 1, 8),
                    new BlockPos(13, 6, 12), LEVER, SPOUTS[1], PLATE, new BlockPos(13, 5, 10)};
            for (BlockPos p : shell) {
                float progress = r.at(p).getDestroyProgress(miner, r.level, h.absolutePos(p));
                check(progress > 0 && progress <= 1.0F / SealingRooms.SHELL_BREAK_TICKS + 1.0E-7F, "the shell block " + p + " (" + r.at(p) + ") mines at " + progress + " a tick");
            }
            // just past the shell: plain again
            BlockPos past = new BlockPos(4, 3, 7);
            h.setBlock(past, Blocks.STONE);
            check(r.at(past).getDestroyProgress(miner, r.level, h.absolutePos(past)) >= 1.0F, "a block past the shell mines slowly");
            // a blast in the middle of the room, and a wither at the wall
            int before = countSolid(h);
            Vec3 mid = Vec3.atCenterOf(h.absolutePos(new BlockPos(9, 3, 10)));
            r.level.explode(null, mid.x, mid.y, mid.z, 4.0F, Level.ExplosionInteraction.BLOCK);
            check(countSolid(h) == before, "the blast broke the room's shell");
            BlockPos wall = h.absolutePos(new BlockPos(8, 3, 8));
            Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, Vec3.atBottomCenterOf(new BlockPos(18, 2, 16)));
            check(net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingDestroyBlockEvent(pig, wall, r.level.getBlockState(wall))),
                    "a creature may break the room's wall");
            check(!net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingDestroyBlockEvent(pig, h.absolutePos(outside), Blocks.STONE.defaultBlockState())),
                    "a creature may not break a block outside the room");
            // what a client is told: the room's shell, through the packet
            List<BoundingBox> shells = com.mrgregles.bsp_dungeons_bosses_loot.trap.RoomShells.shellsOf(r.level);
            BoundingBox own = TrapBaseGameTests.absoluteBox(h, INNER_MIN.offset(-1, -1, -1), INNER_MAX.offset(1, 1, 1));
            check(shells.contains(own), "the room's shell is not among those sent: " + shells);
            io.netty.buffer.ByteBuf raw = io.netty.buffer.Unpooled.buffer();
            net.minecraft.network.FriendlyByteBuf buf = new net.minecraft.network.FriendlyByteBuf(raw);
            new com.mrgregles.bsp_dungeons_bosses_loot.network.RoomShellsPacket(r.level.dimension(), shells, true).encode(buf);
            var back = com.mrgregles.bsp_dungeons_bosses_loot.network.RoomShellsPacket.decode(buf);
            check(back.shells().equals(shells) && back.reset() && back.dimension() == r.level.dimension(), "the packet came back as " + back);
        });
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public void a_piston_cannot_move_a_wall_of_the_room(GameTestHelper h) {
        Room r = new Room(h, true);
        BlockState piston = Blocks.PISTON.defaultBlockState().setValue(net.minecraft.world.level.block.piston.PistonBaseBlock.FACING, Direction.NORTH);
        // inside the room against its north wall, and outside against a plain block (the control)
        BlockPos inside = new BlockPos(7, 2, 9), wall = new BlockPos(7, 2, 8);
        BlockPos control = new BlockPos(18, 2, 18), plain = new BlockPos(18, 2, 17);
        h.setBlock(control.north(), Blocks.STONE);
        h.setBlock(inside, piston);
        h.setBlock(control, piston);
        h.startSequence()
                .thenExecute(() -> {
                    h.setBlock(inside.above(), Blocks.REDSTONE_BLOCK);
                    h.setBlock(control.above(), Blocks.REDSTONE_BLOCK);
                })
                .thenWaitUntil(() -> check(h.getBlockState(plain.north()).is(Blocks.STONE), "the control piston has not pushed yet"))
                .thenExecute(() -> r.finish(() -> {
                    check(h.getBlockState(wall).is(Blocks.STONE), "the piston moved the room's wall: " + h.getBlockState(wall));
                    check(h.getBlockState(wall.north()).isAir(), "the piston pushed the wall outward");
                }))
                .thenSucceed();
    }

    /** The solid blocks of the room's shell. */
    private static int countSolid(GameTestHelper h) {
        int n = 0;
        for (int x = 5; x <= 13; x++) for (int y = 1; y <= 6; y++) for (int z = 8; z <= 12; z++) {
            if (!h.getBlockState(new BlockPos(x, y, z)).isAir()) n++;
        }
        return n;
    }

    // ---- set down by hand ------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public void parts_set_down_by_hand_rest_whatever_their_item_says(GameTestHelper h) {
        Room r = new Room(h, false);
        r.register(List.of(), List.of());
        ServerPlayer player = r.player(GameType.SURVIVAL, new BlockPos(18, 2, 18));
        r.finish(() -> {
            BlockState door = TrapBaseGameTests.setDown(h, player, tagged(TrapBlocks.SEALING_DOOR_ITEM.get(), "shut", "true"), new BlockPos(18, 2, 15));
            check(door.is(TrapBlocks.SEALING_DOOR.get()) && !door.getValue(SealingDoorBlock.SHUT), "a door was set down shut: " + door);
            check(door.getValue(SealingDoorBlock.AXIS) == player.getDirection().getAxis(), "a door set down does not face across the player's way");
            BlockState plate = TrapBaseGameTests.setDown(h, player, tagged(TrapBlocks.SEALING_PLATE_ITEM.get(), "pressed", "true"), new BlockPos(16, 2, 15));
            check(!plate.getValue(SealingPlateBlock.PRESSED), "a plate was set down pressed");
            BlockState lever = TrapBaseGameTests.setDown(h, player, tagged(TrapBlocks.SEALING_LEVER_ITEM.get(), "lit", "true"), new BlockPos(14, 2, 15));
            check(!lever.getValue(SealingLeverBlock.LIT), "a lever was set down lit");
            BlockState spout = TrapBaseGameTests.setDown(h, player, tagged(TrapBlocks.SAND_SPOUT_ITEM.get(), "pouring", "true"), new BlockPos(20, 2, 15));
            check(!spout.getValue(SandSpoutBlock.POURING), "a spout was set down pouring");
            for (BlockState s : new BlockState[]{door, plate, lever, spout}) check(TrapBlock.isArmed(s), "a part set down in the copy is not armed: " + s);
        });
        h.succeed();
    }

    private static ItemStack tagged(net.minecraft.world.item.Item item, String key, String value) {
        ItemStack stack = new ItemStack(item);
        CompoundTag states = new CompoundTag();
        states.putString(key, value);
        states.putString("armed", "true");
        stack.getOrCreateTag().put("BlockStateTag", states);
        return stack;
    }

    // ---- never a chunk, and parts left behind ----------------------------------------------------------------------

    @GameTest(template = EMPTY, batch = "dbl_seal_far", timeoutTicks = 200)
    public void a_room_in_unloaded_land_goes_through_its_cycle_by_the_clock_and_loads_nothing(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        CopyIndex index = CopyIndex.get(level);
        // a copy reaching far to the west (its own batch: nothing runs beside it), its room 470 blocks away. West, not north:
        // the test server lays tests out in rows going east from x 0 and keeps every test's chunks loaded, and the rows
        // reach further south with every test added, so only the west is sure to be unloaded land
        BlockPos near = h.absolutePos(new BlockPos(23, 9, 23));
        BlockPos far = h.absolutePos(new BlockPos(6, 2, 5)).offset(-470, 0, 0);
        BoundingBox inner = new BoundingBox(far.getX(), far.getY(), far.getZ(), far.getX() + 6, far.getY() + 3, far.getZ() + 2);
        List<long[]> chunks = new ArrayList<>();
        for (int cx = (inner.minX() - 1) >> 4; cx <= (inner.maxX() + 1) >> 4; cx++) {
            for (int cz = (inner.minZ() - 1) >> 4; cz <= (inner.maxZ() + 1) >> 4; cz++) {
                if (level.hasChunk(cx, cz)) throw new GameTestAssertException("the far chunk was already loaded; the test proves nothing");
                chunks.add(new long[]{cx, cz});
            }
        }
        List<TrapSpot> spots = new ArrayList<>();
        for (int z = inner.minZ(); z <= inner.maxZ(); z++) for (int y = inner.minY(); y <= inner.maxY(); y++) {
            spots.add(new TrapSpot(new BlockPos(inner.minX() - 1, y, z), SealingRooms.DOOR_ID, Direction.EAST, ""));
            spots.add(new TrapSpot(new BlockPos(inner.maxX() + 1, y, z), SealingRooms.DOOR_ID, Direction.EAST, ""));
        }
        spots.add(new TrapSpot(new BlockPos(inner.minX() + 3, inner.minY() - 1, inner.minZ() + 1), SealingRooms.PLATE_ID, Direction.NORTH, ""));
        spots.add(new TrapSpot(new BlockPos(inner.minX() + 3, inner.maxY() + 1, inner.minZ() + 1), SealingRooms.SPOUT_ID, Direction.NORTH, ""));
        spots.add(new TrapSpot(new BlockPos(inner.minX() + 4, inner.minY() + 2, inner.minZ() - 1), SealingRooms.LEVER_ID, Direction.SOUTH, ""));
        BoundingBox box = new BoundingBox(far.getX() - 4, h.absolutePos(BlockPos.ZERO).getY(), h.absolutePos(BlockPos.ZERO).getZ(), near.getX(), near.getY(), near.getZ());
        DungeonCopy copy = index.register(box, false, spots, null, List.of(inner));
        // left in the middle of pouring, with the timer 10 ticks from opening it
        long now = level.getGameTime();
        index.setRoomState(copy.id(), 0, new RoomState(now - SealingRooms.SHUT_TICKS - SealingRooms.OPEN_AFTER_TICKS + 10, RoomState.SHUT));
        Predicate<Void> unloaded = v -> {
            for (long[] c : chunks) if (level.hasChunk((int) c[0], (int) c[1])) return false;
            return true;
        };
        long[] opened = new long[1];
        h.onEachTick(() -> {
            if (!unloaded.test(null)) throw new GameTestAssertException("a chunk of the far room was loaded");
        });
        h.startSequence()
                .thenWaitUntil(() -> check(index.roomState(copy.id(), 0) != null && index.roomState(copy.id(), 0).isOpen(), "the far room has not opened"))
                .thenExecute(() -> {
                    RoomState s = index.roomState(copy.id(), 0);
                    opened[0] = s.opened();
                    check(s.opened() == SealingRooms.timerOpensAt(s), "the far room opened off its timer");
                    check(SealingRooms.roomOfPart(level, spots.get(0).pos(), SealingRooms.DOOR_ID) != null, "the far door's room is not found");
                    check(SealingRooms.roomAround(level, inner.getCenter()) != null, "the far room is not found round its middle");
                    // on to the reset
                    index.setRoomState(copy.id(), 0, new RoomState(s.pressed(), level.getGameTime() - SealingRooms.RESET_TICKS + 5));
                })
                .thenWaitUntil(() -> check(index.roomState(copy.id(), 0) == null, "the far room has not reset"))
                .thenExecute(() -> {
                    try {
                        check(unloaded.test(null), "a chunk of the far room was loaded");
                    } finally {
                        index.remove(copy.id());
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void parts_left_mid_cycle_put_themselves_back_when_their_room_has_moved_on(GameTestHelper h) {
        Room r = new Room(h, true);
        // as a chunk unloaded mid-cycle comes back after its room went on to wait again: every part left at work, no state
        BlockPos strayDoor = new BlockPos(18, 2, 18);
        h.startSequence()
                .thenExecute(() -> {
                    for (BlockPos d : doors()) h.setBlock(d, r.at(d).setValue(SealingDoorBlock.SHUT, true));
                    h.setBlock(PLATE, r.at(PLATE).setValue(SealingPlateBlock.PRESSED, true));
                    for (BlockPos s : SPOUTS) h.setBlock(s, r.at(s).setValue(SandSpoutBlock.POURING, true));
                    h.setBlock(LEVER, r.at(LEVER).setValue(SealingLeverBlock.LIT, true));
                    for (int x = INNER_MIN.getX(); x <= INNER_MAX.getX(); x++) for (int z = INNER_MIN.getZ(); z <= INNER_MAX.getZ(); z++) {
                        h.setBlock(new BlockPos(x, 2, z), TrapBlocks.TRAP_SAND.get().defaultBlockState().setValue(TrapSandBlock.LAYERS, 8));
                        h.setBlock(new BlockPos(x, 3, z), TrapBlocks.TRAP_SAND.get().defaultBlockState().setValue(TrapSandBlock.LAYERS, 3));
                    }
                    // and a shut door no room owns (a command's)
                    h.setBlock(strayDoor, door(true, true).setValue(SealingDoorBlock.SHUT, true));
                    check(r.state() == null, "the room is in a cycle");
                })
                .thenWaitUntil(() -> check(r.allDoors(false) && !SealingDoorBlock.isShut(r.at(strayDoor)), "the doors are still shut"))
                .thenWaitUntil(() -> {
                    check(!r.at(PLATE).getValue(SealingPlateBlock.PRESSED), "the plate is still pressed");
                    check(!r.at(LEVER).getValue(SealingLeverBlock.LIT), "the lever is still lit");
                    for (BlockPos s : SPOUTS) check(!r.at(s).getValue(SandSpoutBlock.POURING), "a spout still pours");
                    r.expectSandWithin(true, "left behind");
                })
                .thenExecute(() -> r.finish(() -> r.expectNoItems("after the parts went back")))
                .thenSucceed();
    }
}
