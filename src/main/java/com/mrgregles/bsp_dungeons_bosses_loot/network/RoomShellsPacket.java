package com.mrgregles.bsp_dungeons_bosses_loot.network;

import com.mrgregles.bsp_dungeons_bosses_loot.trap.RoomShells;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Server to client: the Sealing Room shells of one level ({@link RoomShells}), so the client mines them at the same slow
 * speed as the server. Sent on login (with {@code reset}, forgetting what an earlier server sent), on a change of level,
 * on a respawn, and to every player in a level when its rooms change. At most {@link RoomShells#MAX_SENT} boxes, 24
 * bytes each; the decoder refuses more.
 */
public record RoomShellsPacket(ResourceKey<Level> dimension, List<BoundingBox> shells, boolean reset) {
    public RoomShellsPacket {
        shells = List.copyOf(shells.size() > RoomShells.MAX_SENT ? shells.subList(0, RoomShells.MAX_SENT) : shells);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeResourceKey(dimension);
        buf.writeBoolean(reset);
        buf.writeVarInt(shells.size());
        for (BoundingBox b : shells) {
            buf.writeInt(b.minX());
            buf.writeInt(b.minY());
            buf.writeInt(b.minZ());
            buf.writeInt(b.maxX());
            buf.writeInt(b.maxY());
            buf.writeInt(b.maxZ());
        }
    }

    public static RoomShellsPacket decode(FriendlyByteBuf buf) {
        ResourceKey<Level> dimension = buf.readResourceKey(Registries.DIMENSION);
        boolean reset = buf.readBoolean();
        int n = buf.readVarInt();
        if (n < 0 || n > RoomShells.MAX_SENT) throw new IllegalArgumentException("too many Sealing Room shells: " + n);
        List<BoundingBox> shells = new ArrayList<>(n);
        for (int i = 0; i < n; i++) shells.add(new BoundingBox(buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt()));
        return new RoomShellsPacket(dimension, shells, reset);
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        RoomShells.setClient(dimension, shells, reset);
        context.get().setPacketHandled(true);
    }
}
