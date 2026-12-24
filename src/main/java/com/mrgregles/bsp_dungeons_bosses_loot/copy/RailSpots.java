package com.mrgregles.bsp_dungeons_bosses_loot.copy;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.util.FakePlayer;

import javax.annotation.Nullable;

/**
 * A registered rail spot kept from fluids (D416, D473 to D476): a protected spot of a registered copy whose block is a
 * vanilla rail of any kind ({@link BaseRailBlock}), which is what the rail yard reads as its track. A spot whose rail is
 * gone holds no rail and is not guarded.
 *
 * <p><b>Fluid spread</b> ({@code mixin/FlowingFluidMixin}): such a spot holds no fluid, source water included, so a fluid
 * treats it as a wall and never waterlogs it. Vanilla already stops flowing water and every lava at a rail (a rail takes
 * only source water); this also refuses the source water that two sources beside a rail would make in it.
 *
 * <p><b>A bucket's pour</b> ({@code mixin/BucketItemMixin}): a pour into such a spot is refused to everyone but a creative
 * player: survival and adventure players, block breakers' fake players and dispensers (no player). The bucket stays full;
 * a player hears the protected spot's line and is sent the spot's block and their own inventory again, since their
 * client has already shown the pour. A dispenser spits the bucket out, as vanilla does with any pour that fails. Filling
 * a bucket from a waterlogged rail is not a pour and is left alone (D476).
 *
 * <p>Both read the copy index in memory, and only for a block that is a rail: no chunk is loaded, and a client level
 * (which has no index) is never guarded.
 */
public final class RailSpots {
    private RailSpots() {
    }

    /** Whether {@code pos}, holding {@code state}, is a registered rail spot. The rail is checked first, so a fluid's tick reads the index only beside rails. */
    public static boolean isRegisteredRail(BlockGetter level, BlockPos pos, BlockState state) {
        return state.getBlock() instanceof BaseRailBlock && level instanceof ServerLevel server && CopyIndex.get(server).isProtected(pos);
    }

    /** Whether a bucket's pour at {@code pos} by {@code player} (null for a dispenser) is refused. */
    public static boolean pourRefused(Level level, BlockPos pos, @Nullable Player player) {
        if (!(level instanceof ServerLevel server) || ProtectedSpots.mayBreak(player)) return false;
        return isRegisteredRail(server, pos, server.getBlockState(pos));
    }

    /** A refused pour: the player is told, and sent the spot's block and their inventory as the server has them. */
    public static void refused(Level level, BlockPos pos, @Nullable Player player) {
        if (!(player instanceof ServerPlayer serverPlayer) || player instanceof FakePlayer) return;
        serverPlayer.displayClientMessage(Component.translatable("message.bsp_dungeons_bosses_loot.protected.held"), true);
        serverPlayer.connection.send(new ClientboundBlockUpdatePacket(level, pos));
        serverPlayer.containerMenu.sendAllDataToRemote();
    }
}
