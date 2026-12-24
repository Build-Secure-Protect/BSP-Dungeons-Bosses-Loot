package com.mrgregles.bsp_dungeons_bosses_loot.copy;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * One dungeon copy in a level, as the copy index holds it: its id in that level, its bounds, whether it is a copy
 * BSP-Region Guard placed in an arena, the trap spots its generator placed, its entrance, its Sealing Rooms, and the parts
 * its seal and puzzle work through.
 *
 * @param entrance the block a player stands in when a Recall Rune sends them to the entrance (D117), inside the bounds;
 *                 null for a copy saved before copies had one, where a rune with no mark to go to fizzles
 * @param rooms    each Sealing Room's inner space (the air between its floor, ceiling, walls and doors), in the order the
 *                 generator gave them: a room is known by its place in this list. Its parts are the copy's trap spots
 *                 in the space and the shell round it ({@link com.mrgregles.bsp_dungeons_bosses_loot.trap.SealingRooms}).
 *                 Empty for a copy saved before copies had rooms.
 * @param parts    its vault doors, Boss Altar, chests and puzzle ({@link CopyParts}); {@link CopyParts#NONE} for a copy saved
 *                 before copies had them
 */
public record DungeonCopy(int id, BoundingBox box, boolean arena, List<TrapSpot> spots, @Nullable BlockPos entrance, List<BoundingBox> rooms,
                          CopyParts parts) {
    public DungeonCopy {
        spots = List.copyOf(spots);
        entrance = entrance == null ? null : entrance.immutable();
        rooms = List.copyOf(rooms);
        parts = parts == null ? CopyParts.NONE : parts;
    }

    public DungeonCopy(int id, BoundingBox box, boolean arena, List<TrapSpot> spots, @Nullable BlockPos entrance, List<BoundingBox> rooms) {
        this(id, box, arena, spots, entrance, rooms, CopyParts.NONE);
    }

    public DungeonCopy(int id, BoundingBox box, boolean arena, List<TrapSpot> spots, @Nullable BlockPos entrance) {
        this(id, box, arena, spots, entrance, List.of(), CopyParts.NONE);
    }

    public boolean contains(BlockPos pos) {
        return box.isInside(pos);
    }

    /** Whether the generator placed a {@code block} at {@code pos} in this copy (its spot list says so). */
    public boolean hasSpot(BlockPos pos, ResourceLocation block) {
        for (TrapSpot spot : spots) {
            if (spot.pos().equals(pos) && spot.block().equals(block)) return true;
        }
        return false;
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("id", id);
        tag.put("box", new IntArrayTag(new int[]{box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()}));
        tag.putBoolean("arena", arena);
        ListTag list = new ListTag();
        for (TrapSpot spot : spots) list.add(spot.save());
        tag.put("spots", list);
        if (entrance != null) tag.putLong("entrance", entrance.asLong());
        if (!rooms.isEmpty()) {
            ListTag roomList = new ListTag();
            for (BoundingBox r : rooms) roomList.add(new IntArrayTag(new int[]{r.minX(), r.minY(), r.minZ(), r.maxX(), r.maxY(), r.maxZ()}));
            tag.put("rooms", roomList);
        }
        if (!parts.isEmpty()) tag.put("parts", parts.save());
        return tag;
    }

    /**
     * The copy a saved tag holds, or null when the tag is not one. Spots that cannot be read are left out. A tag saved
     * before copies had an entrance, rooms or parts loads with none. A part outside the bounds is left out. A room that does not lie inside the bounds is left out, and
     * so is every room after it, so the rooms keep their places in the list.
     */
    @Nullable
    static DungeonCopy load(CompoundTag tag) {
        int[] b = tag.getIntArray("box");
        if (b.length != 6 || !tag.contains("id", Tag.TAG_INT)) return null;
        BoundingBox box = new BoundingBox(b[0], b[1], b[2], b[3], b[4], b[5]);
        List<TrapSpot> spots = new ArrayList<>();
        ListTag list = tag.getList("spots", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            TrapSpot spot = TrapSpot.load(list.getCompound(i));
            if (spot != null) spots.add(spot);
        }
        BlockPos entrance = tag.contains("entrance", Tag.TAG_LONG) ? BlockPos.of(tag.getLong("entrance")) : null;
        if (entrance != null && !box.isInside(entrance)) entrance = null; // never a way out of the copy
        List<BoundingBox> rooms = new ArrayList<>();
        ListTag roomList = tag.getList("rooms", Tag.TAG_INT_ARRAY);
        for (int i = 0; i < roomList.size(); i++) {
            int[] r = roomList.getIntArray(i);
            if (r.length != 6) break;
            BoundingBox room = new BoundingBox(r[0], r[1], r[2], r[3], r[4], r[5]);
            if (!box.isInside(room.minX(), room.minY(), room.minZ()) || !box.isInside(room.maxX(), room.maxY(), room.maxZ())) break;
            rooms.add(room);
        }
        CopyParts parts = CopyParts.load(tag.getCompound("parts")).within(box);
        return new DungeonCopy(tag.getInt("id"), box, tag.getBoolean("arena"), spots, entrance, rooms, parts);
    }
}
