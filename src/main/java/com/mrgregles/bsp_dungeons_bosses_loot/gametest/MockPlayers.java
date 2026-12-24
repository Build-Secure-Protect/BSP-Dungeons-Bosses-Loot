package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.GameType;

import java.util.UUID;

/**
 * Server players for tests, as the other BSP mods make them: the vanilla mock server player gets no channel and Forge's
 * packet listener touches the channel in its constructor, so the player is built on an in-memory netty channel instead.
 * Packets sent to the player go nowhere. The player is not in the server's player list. The test world keeps its saved
 * data between runs, so every player gets a name and UUID new to this run.
 */
public final class MockPlayers {
    private static final String RUN = Long.toString(System.currentTimeMillis() % 1_000_000L, 36);
    private static int counter;

    private MockPlayers() {
    }

    public static ServerPlayer serverPlayer(GameTestHelper h, GameType mode) {
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection); // registers and activates the handler, which gives the connection its channel
        String name = "dbl_" + RUN + "_" + (++counter);
        ServerPlayer player = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), new GameProfile(UUID.randomUUID(), name));
        player.connection = new ServerGamePacketListenerImpl(h.getLevel().getServer(), connection, player);
        player.setGameMode(mode);
        return player;
    }

    /** The entity a respawn would make for {@code dead}: a fresh player with the same profile (and so the same UUID), alive, empty, with the persisted data. */
    public static ServerPlayer respawned(GameTestHelper h, ServerPlayer dead) {
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        ServerPlayer player = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), dead.getGameProfile());
        player.connection = new ServerGamePacketListenerImpl(h.getLevel().getServer(), connection, player);
        player.setGameMode(dead.gameMode.getGameModeForPlayer());
        // as Forge does on a respawn: the persisted part of the player's data passes to the new entity
        player.getPersistentData().put(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG,
                dead.getPersistentData().getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG).copy());
        return player;
    }
}
