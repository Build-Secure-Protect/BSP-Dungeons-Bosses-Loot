package com.mrgregles.bsp_dungeons_bosses_loot.network;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.RoomShells;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * The mod's network channel. Bump {@link #PROTOCOL} whenever a packet's shape changes or one is added: every player then
 * needs the new client.
 */
public final class DungeonsNetwork {
    /** 1: {@link RoomShellsPacket} (DBL-2e6). */
    public static final String PROTOCOL = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(new ResourceLocation(BspDungeonsBossesLoot.MODID, "main"),
            () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private DungeonsNetwork() {
    }

    public static void register() {
        CHANNEL.messageBuilder(RoomShellsPacket.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RoomShellsPacket::encode).decoder(RoomShellsPacket::decode).consumerMainThread(RoomShellsPacket::handle).add();
    }

    /** Tells {@code player} the room shells of the level they are in. */
    public static void sendShells(ServerPlayer player, boolean reset) {
        ServerLevel level = player.serverLevel();
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new RoomShellsPacket(level.dimension(), RoomShells.shellsOf(level), reset));
    }

    /** Tells every player in {@code level} its room shells. */
    public static void sendShells(ServerLevel level) {
        CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), new RoomShellsPacket(level.dimension(), RoomShells.shellsOf(level), false));
    }
}
