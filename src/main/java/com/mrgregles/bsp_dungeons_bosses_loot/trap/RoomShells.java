package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Where the Sealing Rooms' shells are: each room's inner space and the block round it (walls, floor, ceiling, doorways
 * and corners). Every block there takes at least {@link SealingRooms#SHELL_BREAK_TICKS} to mine (D164). A copy's vaults
 * have the same shell round them (D207: their inner spaces are {@code CopyParts.vaults}), so the Sealed Vault Door
 * cannot be passed by mining round it.
 *
 * <p>The server answers from the copy index. A client is sent its level's shells ({@code network/RoomShellsPacket}) so it
 * mines at the same slow speed the server allows, instead of seeing a block break and come back: the client's answer is
 * that list, held here per level. Both answer from memory only.
 */
public final class RoomShells {
    /** The most shells sent to a client for one level. */
    public static final int MAX_SENT = 4096;

    private static final Map<ResourceKey<Level>, List<BoundingBox>> CLIENT = new HashMap<>();

    private RoomShells() {
    }

    /** Whether {@code pos} lies in a Sealing Room's shell in {@code level}. */
    public static boolean inShell(Level level, BlockPos pos) {
        if (level instanceof ServerLevel server) {
            for (DungeonCopy copy : CopyIndex.get(server).copiesAt(pos)) {
                for (BoundingBox inner : copy.rooms()) {
                    if (SealingRooms.grow(inner, 1).isInside(pos)) return true;
                }
                for (BoundingBox inner : copy.parts().vaults()) {
                    if (SealingRooms.grow(inner, 1).isInside(pos)) return true;
                }
            }
            return false;
        }
        if (!level.isClientSide) return false;
        List<BoundingBox> shells = CLIENT.get(level.dimension());
        if (shells == null) return false;
        for (BoundingBox b : shells) {
            if (b.isInside(pos)) return true;
        }
        return false;
    }

    /** Every room shell of the server's {@code level}, at most {@link #MAX_SENT}. */
    public static List<BoundingBox> shellsOf(ServerLevel level) {
        List<BoundingBox> out = new ArrayList<>();
        for (DungeonCopy copy : CopyIndex.get(level).all()) {
            for (BoundingBox inner : copy.rooms()) {
                if (out.size() >= MAX_SENT) return out;
                out.add(SealingRooms.grow(inner, 1));
            }
            for (BoundingBox inner : copy.parts().vaults()) {
                if (out.size() >= MAX_SENT) return out;
                out.add(SealingRooms.grow(inner, 1));
            }
        }
        return out;
    }

    /** The client is told its level's shells (from the packet, on the client's main thread). {@code reset} forgets every level first. */
    public static void setClient(ResourceKey<Level> dimension, List<BoundingBox> shells, boolean reset) {
        if (reset) CLIENT.clear();
        CLIENT.put(dimension, List.copyOf(shells));
    }
}
