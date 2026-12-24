package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.MemoryMark;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.RoomState;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.TrapSpot;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.MemoryStoneBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.SealingRooms;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * The copy index (DBL-2e1): each dungeon copy's bounds, its arena flag and its generator's trap spots, saved with the
 * level, held in memory, and answered without reading a chunk. Since DBL-2e5 also each copy's entrance and its Memory
 * Stone marks, and older saved data without them still loads. Since DBL-2e6 each copy's Sealing Rooms and their states,
 * and the rooms a copy may not hold.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class CopyIndexGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final ResourceLocation SOME_TRAP = new ResourceLocation(BspDungeonsBossesLoot.MODID, "test_trap");

    @GameTest(template = EMPTY)
    public void the_copy_index_is_held_in_memory_and_finds_copies_by_their_bounds(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        CopyIndex index = CopyIndex.get(level);
        if (CopyIndex.get(level) != index) throw new GameTestAssertException("the level's copy index is not one object held in memory");
        BoundingBox box = TrapBaseGameTests.absoluteBox(h, new BlockPos(2, 0, 2), new BlockPos(9, 9, 9));
        DungeonCopy copy = index.register(box, false, List.of());
        try {
            if (!index.isDirty()) throw new GameTestAssertException("registering a copy did not mark the saved data to be written");
            if (index.byId(copy.id()) != copy) throw new GameTestAssertException("the copy is not found by its id");
            if (!index.copiesAt(h.absolutePos(new BlockPos(2, 0, 2))).contains(copy)) throw new GameTestAssertException("a corner of the bounds is not in the copy");
            if (!index.copiesAt(h.absolutePos(new BlockPos(9, 9, 9))).contains(copy)) throw new GameTestAssertException("the far corner of the bounds is not in the copy");
            if (!index.copiesAt(h.absolutePos(new BlockPos(10, 5, 5))).isEmpty()) throw new GameTestAssertException("a block past the bounds is in a copy");
            if (!index.copiesAt(h.absolutePos(new BlockPos(5, 5, 1))).isEmpty()) throw new GameTestAssertException("a block before the bounds is in a copy");
            if (!index.armsPlayerPlacedTrap(h.absolutePos(new BlockPos(5, 5, 5)))) throw new GameTestAssertException("a trap set down inside would not be armed");
        } finally {
            if (!index.remove(copy.id())) throw new GameTestAssertException("the copy could not be removed");
        }
        if (index.byId(copy.id()) != null || !index.copiesAt(h.absolutePos(new BlockPos(5, 5, 5))).isEmpty()) {
            throw new GameTestAssertException("a removed copy is still found");
        }
        if (index.armsPlayerPlacedTrap(h.absolutePos(new BlockPos(5, 5, 5)))) throw new GameTestAssertException("a removed copy still arms traps");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_lookup_far_away_loads_no_chunk(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        CopyIndex index = CopyIndex.get(level);
        BlockPos far = h.absolutePos(new BlockPos(5, 2, 5)).offset(200_000, 0, 200_000);
        int cx = far.getX() >> 4;
        int cz = far.getZ() >> 4;
        if (level.hasChunk(cx, cz)) throw new GameTestAssertException("the far chunk was already loaded; the test proves nothing");
        BoundingBox box = new BoundingBox(far.getX() - 20, far.getY() - 5, far.getZ() - 20, far.getX() + 20, far.getY() + 30, far.getZ() + 20);
        DungeonCopy copy = index.register(box, false, List.of(new TrapSpot(far, SOME_TRAP, Direction.NORTH, "")));
        try {
            if (!index.armsPlayerPlacedTrap(far)) throw new GameTestAssertException("the far copy does not arm traps");
            if (index.copiesAt(far).size() != 1) throw new GameTestAssertException("the far copy is not found");
            if (index.armsPlayerPlacedTrap(far.offset(21, 0, 0))) throw new GameTestAssertException("a block past the far copy arms traps");
            if (level.hasChunk(cx, cz)) throw new GameTestAssertException("a lookup loaded the far chunk");
        } finally {
            index.remove(copy.id());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void the_copy_index_saves_and_loads_its_copies_and_trap_spots(GameTestHelper h) {
        CopyIndex index = new CopyIndex(); // a free-standing index: nothing of the level's is touched
        DungeonCopy first = index.register(new BoundingBox(-100, -60, -100, 59, 20, 59), false, List.of(
                new TrapSpot(new BlockPos(0, -11, 4), SOME_TRAP, Direction.EAST, "a"),
                new TrapSpot(new BlockPos(-30, -41, 12), new ResourceLocation(BspDungeonsBossesLoot.MODID, "other_trap"), Direction.UP, "")));
        DungeonCopy gone = index.register(new BoundingBox(1000, 0, 1000, 1010, 10, 1010), false, List.of());
        DungeonCopy arena = index.register(new BoundingBox(5000, 40, 5000, 5048, 80, 5054), true, List.of(
                new TrapSpot(new BlockPos(5010, 50, 5010), SOME_TRAP, Direction.SOUTH, "c")));
        index.remove(gone.id());

        CompoundTag saved = index.save(new CompoundTag());
        CopyIndex loaded = CopyIndex.load(saved.copy());
        if (!loaded.save(new CompoundTag()).equals(saved)) throw new GameTestAssertException("the loaded index saves differently: " + saved + " / " + loaded.save(new CompoundTag()));
        if (loaded.all().size() != 2) throw new GameTestAssertException("expected 2 copies after loading, got " + loaded.all().size());
        DungeonCopy back = loaded.byId(first.id());
        if (back == null || back.arena() || !back.spots().equals(first.spots())) throw new GameTestAssertException("the first copy came back as " + back);
        DungeonCopy backArena = loaded.byId(arena.id());
        if (backArena == null || !backArena.arena() || !backArena.spots().equals(arena.spots())) throw new GameTestAssertException("the arena copy came back as " + backArena);
        if (!loaded.copiesAt(new BlockPos(5020, 60, 5020)).contains(backArena) || loaded.armsPlayerPlacedTrap(new BlockPos(5020, 60, 5020))) {
            throw new GameTestAssertException("the loaded arena copy is not found, or arms traps");
        }
        if (!loaded.armsPlayerPlacedTrap(new BlockPos(0, -11, 4))) throw new GameTestAssertException("the loaded copy does not arm traps");
        DungeonCopy next = loaded.register(new BoundingBox(0, 0, 3000, 10, 10, 3010), false, List.of());
        if (next.id() <= arena.id()) throw new GameTestAssertException("a copy registered after loading reused id " + next.id());
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_copy_too_wide_or_with_a_spot_outside_its_bounds_is_refused(GameTestHelper h) {
        CopyIndex index = new CopyIndex();
        BoundingBox box = new BoundingBox(0, 0, 0, 40, 20, 40);
        expectRefused(() -> index.register(box, false, List.of(new TrapSpot(new BlockPos(41, 5, 5), SOME_TRAP, Direction.NORTH, ""))), "a spot outside the bounds");
        expectRefused(() -> index.register(new BoundingBox(0, 0, 0, CopyIndex.MAX_WIDTH, 10, 10), false, List.of()), "bounds wider than " + CopyIndex.MAX_WIDTH);
        if (!index.all().isEmpty()) throw new GameTestAssertException("a refused copy was kept");
        index.register(box, false, List.of(new TrapSpot(new BlockPos(40, 20, 40), SOME_TRAP, Direction.NORTH, "")));
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_copys_entrance_and_marks_survive_a_save_and_load(GameTestHelper h) {
        CopyIndex index = new CopyIndex();
        BlockPos entrance = new BlockPos(0, 2, 58);
        DungeonCopy copy = index.register(new BoundingBox(-100, -60, -100, 59, 20, 59), false, List.of(
                new TrapSpot(new BlockPos(4, 2, 6), MemoryStoneBlock.ID, Direction.SOUTH, "")), entrance);
        DungeonCopy bare = index.register(new BoundingBox(1000, 0, 1000, 1010, 10, 1010), true, List.of());
        UUID player = UUID.randomUUID(), other = UUID.randomUUID();
        MemoryMark mark = new MemoryMark(new BlockPos(4, 2, 6), new BlockPos(4, 2, 7), 123_456L);
        index.mark(copy.id(), player, mark);
        index.mark(copy.id(), other, new MemoryMark(new BlockPos(4, 2, 6), new BlockPos(4, 2, 7), 99L));
        index.mark(9999, player, mark); // a copy not known: ignored

        CompoundTag saved = index.save(new CompoundTag());
        CopyIndex loaded = CopyIndex.load(saved.copy());
        if (!loaded.save(new CompoundTag()).equals(saved)) throw new GameTestAssertException("the loaded index saves differently: " + saved + " / " + loaded.save(new CompoundTag()));
        DungeonCopy back = loaded.byId(copy.id());
        if (back == null || !entrance.equals(back.entrance())) throw new GameTestAssertException("the entrance came back as " + (back == null ? null : back.entrance()));
        if (!back.hasSpot(new BlockPos(4, 2, 6), MemoryStoneBlock.ID)) throw new GameTestAssertException("the stone's spot was lost");
        if (loaded.byId(bare.id()).entrance() != null) throw new GameTestAssertException("a copy with no entrance came back with one");
        if (!mark.equals(loaded.markOf(copy.id(), player, 123_456L))) throw new GameTestAssertException("the mark came back as " + loaded.markOf(copy.id(), player, 123_456L));
        if (loaded.markCount(copy.id()) != 2 || loaded.markCount(9999) != 0) throw new GameTestAssertException("the marks came back wrong");
        expectRefused(() -> index.register(new BoundingBox(0, 0, 2000, 10, 10, 2010), false, List.of(), new BlockPos(0, 0, 2011)), "an entrance outside the bounds");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void saved_data_from_before_entrances_and_marks_still_loads(GameTestHelper h) {
        // as DBL-2e1 to 2e4 saved it: copies with no entrance, no marks list
        CompoundTag copyTag = new CompoundTag();
        copyTag.putInt("id", 3);
        copyTag.put("box", new IntArrayTag(new int[]{0, 0, 0, 40, 20, 40}));
        copyTag.putBoolean("arena", false);
        ListTag spots = new ListTag();
        CompoundTag spot = new CompoundTag();
        spot.putLong("pos", new BlockPos(5, 5, 5).asLong());
        spot.putString("block", SOME_TRAP.toString());
        spot.putString("facing", "north");
        spots.add(spot);
        copyTag.put("spots", spots);
        // and one saved by a later build whose entrance lies outside its bounds: never a way out, so it is dropped
        CompoundTag odd = copyTag.copy();
        odd.putInt("id", 4);
        odd.put("box", new IntArrayTag(new int[]{100, 0, 100, 140, 20, 140}));
        odd.remove("spots");
        odd.putLong("entrance", new BlockPos(0, 0, 0).asLong());
        CompoundTag old = new CompoundTag();
        old.putInt("next_id", 5);
        ListTag list = new ListTag();
        list.add(copyTag);
        list.add(odd);
        old.put("copies", list);

        CopyIndex loaded = CopyIndex.load(old);
        DungeonCopy copy = loaded.byId(3);
        if (copy == null || copy.entrance() != null || copy.spots().size() != 1) throw new GameTestAssertException("the older copy came back as " + copy);
        if (loaded.byId(4) == null || loaded.byId(4).entrance() != null) throw new GameTestAssertException("an entrance outside the bounds was kept");
        if (loaded.hasMarks()) throw new GameTestAssertException("marks appeared from nowhere");
        if (!loaded.armsPlayerPlacedTrap(new BlockPos(5, 5, 5))) throw new GameTestAssertException("the older copy does not arm traps");
        CompoundTag again = loaded.save(new CompoundTag());
        if (again.getList("copies", Tag.TAG_COMPOUND).getCompound(0).contains("entrance") || again.contains("marks")) throw new GameTestAssertException("saving wrote an entrance or marks it does not have");
        if (loaded.register(new BoundingBox(0, 0, 500, 10, 10, 510), false, List.of()).id() != 5) throw new GameTestAssertException("the next id was not kept");
        h.succeed();
    }

    /** A whole and safe Sealing Room at {@code o}: inner 7 x 4 x 3 along x, doors at both ends, plate, spout and lever. */
    private static List<TrapSpot> roomSpots(BlockPos o, int leverUp, Direction leverFacing) {
        return roomSpots(o, 4, leverUp, leverFacing);
    }

    private static List<TrapSpot> roomSpots(BlockPos o, int high, int leverUp, Direction leverFacing) {
        List<TrapSpot> spots = new java.util.ArrayList<>();
        for (int y = 0; y < high; y++) for (int z = 0; z < 3; z++) {
            spots.add(new TrapSpot(o.offset(-1, y, z), SealingRooms.DOOR_ID, Direction.EAST, ""));
            spots.add(new TrapSpot(o.offset(7, y, z), SealingRooms.DOOR_ID, Direction.EAST, ""));
        }
        spots.add(new TrapSpot(o.offset(3, -1, 1), SealingRooms.PLATE_ID, Direction.NORTH, ""));
        spots.add(new TrapSpot(o.offset(3, high, 1), SealingRooms.SPOUT_ID, Direction.NORTH, ""));
        spots.add(new TrapSpot(o.offset(4, leverUp, -1), SealingRooms.LEVER_ID, leverFacing, ""));
        return spots;
    }

    private static BoundingBox roomAt(BlockPos o, int high) {
        return new BoundingBox(o.getX(), o.getY(), o.getZ(), o.getX() + 6, o.getY() + high - 1, o.getZ() + 2);
    }

    @GameTest(template = EMPTY)
    public void sealing_rooms_and_their_states_are_saved_and_unsafe_rooms_are_refused(GameTestHelper h) {
        CopyIndex index = new CopyIndex();
        BoundingBox box = new BoundingBox(0, 0, 0, 40, 20, 40);
        BlockPos o = new BlockPos(10, 5, 10), o2 = new BlockPos(10, 5, 20);
        List<TrapSpot> spots = new java.util.ArrayList<>(roomSpots(o, 2, Direction.SOUTH));
        spots.addAll(roomSpots(o2, 5, 3, Direction.SOUTH));
        DungeonCopy copy = index.register(box, false, spots, null, List.of(roomAt(o, 4), roomAt(o2, 5)));
        index.setRoomState(copy.id(), 1, new RoomState(1000L, 1500L));
        index.setRoomState(copy.id(), 0, new RoomState(2000L, RoomState.SHUT));
        index.setRoomState(copy.id(), 7, new RoomState(1L, 2L)); // no such room: ignored
        CopyIndex loaded = CopyIndex.load(index.save(new CompoundTag()));
        DungeonCopy back = loaded.byId(copy.id());
        if (back == null || !back.rooms().equals(copy.rooms())) throw new GameTestAssertException("the rooms came back as " + (back == null ? null : back.rooms()));
        if (!new RoomState(2000L, RoomState.SHUT).equals(loaded.roomState(copy.id(), 0)) || !new RoomState(1000L, 1500L).equals(loaded.roomState(copy.id(), 1))) {
            throw new GameTestAssertException("the room states came back as " + loaded.roomStates());
        }
        if (loaded.roomStates().size() != 2) throw new GameTestAssertException("a state for a room that does not exist was kept");
        loaded.setRoomState(copy.id(), 0, null);
        if (loaded.roomState(copy.id(), 0) != null) throw new GameTestAssertException("a room's state could not be cleared");
        loaded.remove(copy.id());
        if (loaded.hasRoomStates()) throw new GameTestAssertException("a removed copy's room states were kept");

        expectRefused(() -> index.register(box, false, roomSpots(o, 2, Direction.SOUTH), null, List.of(roomAt(o, 3))), "a room 3 high");
        expectRefused(() -> index.register(box, false, roomSpots(o, 1, Direction.SOUTH), null, List.of(roomAt(o, 4))), "a lever the sand would reach");
        expectRefused(() -> index.register(box, false, roomSpots(o, 5, 4, Direction.SOUTH), null, List.of(roomAt(o, 5))), "a lever out of reach");
        expectRefused(() -> index.register(box, false, roomSpots(o, 2, Direction.NORTH), null, List.of(roomAt(o, 4))), "a lever facing away from the room");
        List<TrapSpot> noPlate = new java.util.ArrayList<>(roomSpots(o, 2, Direction.SOUTH));
        noPlate.removeIf(t -> t.block().equals(SealingRooms.PLATE_ID));
        expectRefused(() -> index.register(box, false, noPlate, null, List.of(roomAt(o, 4))), "a room with no plate");
        List<TrapSpot> noLever = new java.util.ArrayList<>(roomSpots(o, 2, Direction.SOUTH));
        noLever.removeIf(t -> t.block().equals(SealingRooms.LEVER_ID));
        expectRefused(() -> index.register(box, false, noLever, null, List.of(roomAt(o, 4))), "a room with no lever");
        List<TrapSpot> plateInWall = new java.util.ArrayList<>(roomSpots(o, 2, Direction.SOUTH));
        plateInWall.add(new TrapSpot(o.offset(2, 1, -1), SealingRooms.PLATE_ID, Direction.NORTH, ""));
        expectRefused(() -> index.register(box, false, plateInWall, null, List.of(roomAt(o, 4))), "a plate in a wall");
        List<TrapSpot> doorInside = new java.util.ArrayList<>(roomSpots(o, 2, Direction.SOUTH));
        doorInside.add(new TrapSpot(o.offset(3, 0, 1), SealingRooms.DOOR_ID, Direction.EAST, ""));
        expectRefused(() -> index.register(box, false, doorInside, null, List.of(roomAt(o, 4))), "a door inside the room");
        expectRefused(() -> index.register(box, false, roomSpots(o, 2, Direction.SOUTH), null, List.of(roomAt(o, 4), roomAt(o.offset(0, 0, 4), 4))), "two rooms touching");
        expectRefused(() -> index.register(new BoundingBox(10, 4, 9, 40, 20, 40), false, List.of(), null, List.of(roomAt(o, 4))), "a room whose walls lie outside the bounds");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void saved_data_from_before_sealing_rooms_still_loads(GameTestHelper h) {
        CompoundTag copyTag = new CompoundTag();
        copyTag.putInt("id", 2);
        copyTag.put("box", new IntArrayTag(new int[]{0, 0, 0, 40, 20, 40}));
        copyTag.putBoolean("arena", false);
        copyTag.putLong("entrance", new BlockPos(5, 5, 5).asLong());
        CompoundTag old = new CompoundTag();
        old.putInt("next_id", 3);
        ListTag list = new ListTag();
        list.add(copyTag);
        old.put("copies", list);
        CopyIndex loaded = CopyIndex.load(old);
        DungeonCopy copy = loaded.byId(2);
        if (copy == null || !copy.rooms().isEmpty() || loaded.hasRoomStates()) throw new GameTestAssertException("the older copy came back as " + copy);
        CompoundTag again = loaded.save(new CompoundTag());
        if (again.getList("copies", Tag.TAG_COMPOUND).getCompound(0).contains("rooms") || again.contains("sealing_rooms")) {
            throw new GameTestAssertException("saving wrote rooms it does not have");
        }
        // a room saved partly outside its copy's bounds is left out, with every room after it
        ListTag rooms = new ListTag();
        rooms.add(new IntArrayTag(new int[]{10, 5, 10, 16, 8, 12}));
        rooms.add(new IntArrayTag(new int[]{38, 5, 10, 44, 8, 12}));
        rooms.add(new IntArrayTag(new int[]{10, 5, 20, 16, 8, 22}));
        copyTag.put("rooms", rooms);
        CopyIndex odd = CopyIndex.load(old);
        if (odd.byId(2).rooms().size() != 1) throw new GameTestAssertException("rooms outside the bounds were kept: " + odd.byId(2).rooms());
        h.succeed();
    }

    private static void expectRefused(Runnable r, String what) {
        try {
            r.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new GameTestAssertException(what + " was accepted");
    }
}
