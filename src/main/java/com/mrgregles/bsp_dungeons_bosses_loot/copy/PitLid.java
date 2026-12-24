package com.mrgregles.bsp_dungeons_bosses_loot.copy;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * A pit trap a copy rolled (D479): the pressure plate before it and the trapdoors of its lid. No wiring could open the
 * middle of a lid three wide (a trapdoor opens only from a powered block beside, above or below it, and the lid's
 * middle touches only trapdoors, the corridor's air and the pit), so the server opens the whole lid while the plate is
 * pressed ({@link com.mrgregles.bsp_dungeons_bosses_loot.trap.PitLids}).
 *
 * @param plate the plate's block
 * @param lid   every trapdoor of the lid, in the generator's order
 */
public record PitLid(BlockPos plate, List<BlockPos> lid) {
    /** The most trapdoors one lid may hold (a lid three by three is nine). */
    public static final int MAX_LID = 64;

    public PitLid {
        plate = plate.immutable();
        lid = lid.stream().map(BlockPos::immutable).toList();
    }

    /** Whether the plate and every trapdoor lie inside {@code box}, and the lid holds 1 to {@link #MAX_LID} trapdoors. */
    public boolean within(BoundingBox box) {
        if (!box.isInside(plate) || lid.isEmpty() || lid.size() > MAX_LID) return false;
        for (BlockPos p : lid) if (!box.isInside(p)) return false;
        return true;
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("plate", plate.asLong());
        tag.putLongArray("lid", lid.stream().mapToLong(BlockPos::asLong).toArray());
        return tag;
    }

    /** The pit a saved tag holds, or null when the tag is not one. */
    @Nullable
    static PitLid load(CompoundTag tag) {
        if (!tag.contains("plate")) return null;
        List<BlockPos> lid = new ArrayList<>();
        for (long l : tag.getLongArray("lid")) lid.add(BlockPos.of(l));
        if (lid.isEmpty()) return null;
        return new PitLid(BlockPos.of(tag.getLong("plate")), lid);
    }
}
