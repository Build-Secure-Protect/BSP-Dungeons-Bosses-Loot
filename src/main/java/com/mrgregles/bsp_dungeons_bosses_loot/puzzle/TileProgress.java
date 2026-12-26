package com.mrgregles.bsp_dungeons_bosses_loot.puzzle;

import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;

/**
 * A tile-only puzzle's progress per copy (D560), saved with the level: the roll it belongs to (a check value of the seal's
 * seed) and the rule's own progress as one number (the glyph murals: the steps taken and which tiles; the founders' stars:
 * which lanterns are lit). Progress kept for an older roll reads as none, so a copy whose tiles were away at the return
 * starts the new roll from nothing.
 */
public final class TileProgress extends SavedData {
    private final Map<Integer, long[]> byCopy = new HashMap<>();

    public static TileProgress get(ServerLevel level, String name) {
        return level.getDataStorage().computeIfAbsent(TileProgress::load, TileProgress::new, name);
    }

    /** The copy's progress in roll {@code seed}; 0 when none was kept for that roll. */
    public long of(int copyId, long seed) {
        long[] v = byCopy.get(copyId);
        return v != null && v[0] == TurningPlinthBlockEntity.rollOf(seed) ? v[1] : 0L;
    }

    public void put(int copyId, long seed, long progress) {
        long[] v = {TurningPlinthBlockEntity.rollOf(seed), progress};
        long[] old = byCopy.put(copyId, v);
        if (old == null || old[0] != v[0] || old[1] != v[1]) setDirty();
    }

    void forget(int copyId) {
        if (byCopy.remove(copyId) != null) setDirty();
    }

    boolean has(int copyId) {
        return byCopy.containsKey(copyId);
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Map.Entry<Integer, long[]> e : byCopy.entrySet()) {
            CompoundTag t = new CompoundTag();
            t.putInt("copy", e.getKey());
            t.putInt("roll", (int) e.getValue()[0]);
            t.putLong("progress", e.getValue()[1]);
            list.add(t);
        }
        tag.put("copies", list);
        return tag;
    }

    public static TileProgress load(CompoundTag tag) {
        TileProgress p = new TileProgress();
        ListTag list = tag.getList("copies", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            p.byCopy.put(t.getInt("copy"), new long[]{t.getInt("roll"), t.getLong("progress")});
        }
        return p;
    }
}
