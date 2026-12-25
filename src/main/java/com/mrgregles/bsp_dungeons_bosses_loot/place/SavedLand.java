package com.mrgregles.bsp_dungeons_bosses_loot.place;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The land a placed copy replaced (D43, D382), in a saved-data file of its own per placement (the largest copy's land is
 * hundreds of thousands of cells): every cell of the box with its one-block ring, part by part as the job saved them
 * ({@link Placements#parts}), with each block entity's full data; and the trees and plants of the footprint above the
 * box that the job cleared (D534), each with its block entity's data if it had one (a bee nest). One shared palette of
 * states. Removal puts all of it back.
 */
public final class SavedLand extends SavedData {
    /** A saved part of the ring: its cells' palette indexes in {@link BlockPos#betweenClosed} order, and the block entities' data by index. */
    record Part(BoundingBox box, int[] states, Map<Integer, CompoundTag> entities) {
    }

    /** A cleared plant above the box: its place, palette index and block entity's data (or null). */
    record Plant(BlockPos pos, int state, @Nullable CompoundTag entity) {
    }

    private final List<BlockState> palette = new ArrayList<>();
    private final Map<BlockState, Integer> index = new HashMap<>();
    private final Map<Integer, Part> parts = new TreeMap<>();
    private final List<Plant> above = new ArrayList<>();
    /** The places the job clears (plants in the box, and those above it), by chunk; saved with the land, so a restart clears the same. */
    private final Map<Long, List<BlockPos>> clears = new LinkedHashMap<>();

    public static String name(int number) {
        return BspDungeonsBossesLoot.MODID + "_placed_land_" + number;
    }

    public static SavedLand get(ServerLevel storage, int number) {
        return storage.getDataStorage().computeIfAbsent(tag -> load(storage, tag), SavedLand::new, name(number));
    }

    private int indexOf(BlockState s) {
        Integer k = index.get(s);
        if (k == null) {
            k = palette.size();
            palette.add(s);
            index.put(s, k);
        }
        return k;
    }

    BlockState state(int k) {
        return k >= 0 && k < palette.size() ? palette.get(k) : Blocks.AIR.defaultBlockState();
    }

    /** Saves the cells of {@code box}, part {@code number} (read from loaded land only), replacing any earlier save of it. */
    void savePart(ServerLevel level, int number, BoundingBox box) {
        int[] states = new int[box.getXSpan() * box.getYSpan() * box.getZSpan()];
        Map<Integer, CompoundTag> entities = new LinkedHashMap<>();
        int i = 0;
        for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            BlockState s = level.getBlockState(p);
            states[i] = indexOf(s);
            if (s.hasBlockEntity()) {
                BlockEntity be = level.getBlockEntity(p);
                if (be != null) entities.put(i, be.saveWithFullMetadata());
            }
            i++;
        }
        parts.put(number, new Part(box, states, entities));
        setDirty();
    }

    /** Saves a plant above the box that the job will clear. */
    void saveAbove(ServerLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        BlockEntity be = s.hasBlockEntity() ? level.getBlockEntity(pos) : null;
        above.add(new Plant(pos.immutable(), indexOf(s), be == null ? null : be.saveWithFullMetadata()));
        setDirty();
    }

    void addClear(long chunk, BlockPos pos) {
        clears.computeIfAbsent(chunk, k -> new ArrayList<>()).add(pos.immutable());
        setDirty();
    }

    List<BlockPos> clears(long chunk) {
        return clears.getOrDefault(chunk, List.of());
    }

    @Nullable
    Part part(int number) {
        return parts.get(number);
    }

    List<Plant> above() {
        return List.copyOf(above);
    }

    /** How many parts are saved, and how many plants above the box (the GameTests). */
    public int partCount() {
        return parts.size();
    }

    public int aboveCount() {
        return above.size();
    }

    /** Forgets everything (the copy was removed and its land put back): the file stays, empty. */
    void clear() {
        palette.clear();
        index.clear();
        parts.clear();
        above.clear();
        clears.clear();
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag states = new ListTag();
        for (BlockState s : palette) states.add(NbtUtils.writeBlockState(s));
        tag.put("palette", states);
        ListTag list = new ListTag();
        for (Map.Entry<Integer, Part> e : parts.entrySet()) {
            Part p = e.getValue();
            CompoundTag t = new CompoundTag();
            t.putInt("n", e.getKey());
            BoundingBox b = p.box();
            t.put("box", new IntArrayTag(new int[]{b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ()}));
            t.putIntArray("states", p.states());
            ListTag bes = new ListTag();
            for (Map.Entry<Integer, CompoundTag> be : p.entities().entrySet()) {
                CompoundTag bt = new CompoundTag();
                bt.putInt("i", be.getKey());
                bt.put("data", be.getValue());
                bes.add(bt);
            }
            t.put("entities", bes);
            list.add(t);
        }
        tag.put("parts", list);
        ListTag plants = new ListTag();
        for (Plant p : above) {
            CompoundTag t = new CompoundTag();
            t.putLong("pos", p.pos().asLong());
            t.putInt("state", p.state());
            if (p.entity() != null) t.put("data", p.entity());
            plants.add(t);
        }
        tag.put("above", plants);
        ListTag cl = new ListTag();
        for (Map.Entry<Long, List<BlockPos>> e : clears.entrySet()) {
            CompoundTag t = new CompoundTag();
            t.putLong("chunk", e.getKey());
            t.putLongArray("pos", e.getValue().stream().mapToLong(BlockPos::asLong).toArray());
            cl.add(t);
        }
        tag.put("clears", cl);
        return tag;
    }

    public static SavedLand load(ServerLevel level, CompoundTag tag) {
        SavedLand land = new SavedLand();
        ListTag states = tag.getList("palette", Tag.TAG_COMPOUND);
        // each saved index keeps pointing where it did, even where two states read back as one (a block gone from the game)
        for (int k = 0; k < states.size(); k++) {
            BlockState s = NbtUtils.readBlockState(level.holderLookup(Registries.BLOCK), states.getCompound(k));
            land.palette.add(s);
            land.index.putIfAbsent(s, k);
        }
        ListTag list = tag.getList("parts", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            int[] b = t.getIntArray("box");
            if (b.length != 6) continue;
            Map<Integer, CompoundTag> bes = new LinkedHashMap<>();
            ListTag bl = t.getList("entities", Tag.TAG_COMPOUND);
            for (int k = 0; k < bl.size(); k++) bes.put(bl.getCompound(k).getInt("i"), bl.getCompound(k).getCompound("data"));
            land.parts.put(t.getInt("n"), new Part(new BoundingBox(b[0], b[1], b[2], b[3], b[4], b[5]), t.getIntArray("states"), bes));
        }
        ListTag plants = tag.getList("above", Tag.TAG_COMPOUND);
        for (int i = 0; i < plants.size(); i++) {
            CompoundTag t = plants.getCompound(i);
            land.above.add(new Plant(BlockPos.of(t.getLong("pos")), t.getInt("state"), t.contains("data", Tag.TAG_COMPOUND) ? t.getCompound("data") : null));
        }
        ListTag cl = tag.getList("clears", Tag.TAG_COMPOUND);
        for (int i = 0; i < cl.size(); i++) {
            List<BlockPos> ps = new ArrayList<>();
            for (long l : cl.getCompound(i).getLongArray("pos")) ps.add(BlockPos.of(l));
            land.clears.put(cl.getCompound(i).getLong("chunk"), ps);
        }
        return land;
    }
}
