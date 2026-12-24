package com.mrgregles.bsp_dungeons_bosses_loot.structure;

import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyParts;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.PitLid;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.TrapSpot;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

/**
 * A copy's record (D357), in world positions, as its piece holds it where it stands now (moved with it): what the copy
 * index needs to register it, and a key that names it.
 *
 * @param structure the structure's id (its registry name; the dungeon file's id where it has none)
 * @param origin    where the page's origin lies (the footprint's middle, standing level on the surface)
 * @param salt      the copy's seed, drawn from its start's: two copies made at one place are still two copies
 * @param entrance  where a Recall Rune sends a player with no mark, or null
 * @param spots     the rolled traps' blocks (the copy's trap spots, Sealing Room parts and Memory Stones among them)
 * @param rooms     the rolled Sealing Rooms' inner spaces
 * @param parts     vault doors, altar, Legendary chest, other chests, the rolled puzzle and its spots in the rule's order, vaults
 * @param guards    the guard spots, where the guards appear (guard/Guards)
 * @param boss      where the boss stands
 * @param tables    every chest (the Legendary one too) and its table
 * @param weights   each stone of the rolled puzzle and its weight
 * @param pits      the rolled pits' plates and lids (D479)
 */
public record CopyRecord(String structure, BlockPos origin, long salt, BoundingBox box, @Nullable BlockPos entrance, List<TrapSpot> spots,
                         List<BoundingBox> rooms, CopyParts parts, List<BlockPos> guards, List<BlockPos> boss, Map<BlockPos, String> tables,
                         Map<BlockPos, Integer> weights, List<PitLid> pits) {
    public CopyRecord {
        pits = pits == null ? List.of() : List.copyOf(pits);
    }

    /** The copy's key in {@code dimension}: the dimension, the structure, the origin and the salt (D357). */
    public String key(ResourceKey<Level> dimension) {
        return dimension.location() + "|" + structure + "|" + origin.getX() + "," + origin.getY() + "," + origin.getZ() + "|" + Long.toHexString(salt);
    }

    /** The chunk the copy's middle stands in: where its structure start is kept (the backup's chunk). */
    public ChunkPos middle() {
        return new ChunkPos(origin);
    }
}
