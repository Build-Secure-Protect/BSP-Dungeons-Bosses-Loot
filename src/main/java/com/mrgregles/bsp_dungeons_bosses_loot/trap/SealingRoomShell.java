package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.network.DungeonsNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDestroyBlockEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/**
 * The Sealing Room's walls (D164): every block of a room's shell (walls, floor, ceiling, doorways and corners) takes at
 * least {@link SealingRooms#SHELL_BREAK_TICKS} to mine, whatever the tool, its enchantments or the player's effects, so
 * a player sealed in looks for the lever instead of digging out. It holds at all times, not only while the room is
 * sealed, so the walls cannot be dug through beforehand. Explosions, block-breaking creatures (withers, the dragon) and
 * pistons leave the shell whole. A shut door stays unbreakable; creative players break anything at once, as ever.
 * The walls round a copy's vaults are the same shell (D207, {@link RoomShells}).
 *
 * <p>The mining speed is cut on the server and on the client alike (the client is sent the shells, {@link RoomShells}),
 * so a client never sees a block break that the server keeps. The lookups read memory only.
 */
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public final class SealingRoomShell {
    /** The rooms version each level last sent its players. */
    private static final Map<ResourceKey<Level>, Integer> SENT = new HashMap<>();

    private SealingRoomShell() {
    }

    /** Last, so no other mod's speed-up runs after the cap. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player player = event.getEntity();
        if (event.getPosition().isEmpty() || player.isCreative()) return;
        BlockPos pos = event.getPosition().get();
        if (!RoomShells.inShell(player.level(), pos)) return;
        event.setNewSpeed(cappedSpeed(player, event.getState(), pos, event.getNewSpeed()));
    }

    /**
     * The fastest a player may mine a shell block: the speed at which it takes {@link SealingRooms#SHELL_BREAK_TICKS}
     * (mining progress is speed / hardness / 30 with the right tool, / 100 without). A block with no hardness to speak of
     * is left as it is.
     */
    public static float cappedSpeed(Player player, BlockState state, BlockPos pos, float speed) {
        float hardness = state.getBlock() instanceof SealingDoorBlock ? SealingDoorBlock.OPEN_HARDNESS : state.getDestroySpeed(player.level(), pos);
        if (hardness <= 0) return speed;
        float scale = ForgeHooks.isCorrectToolForDrops(state, player) ? 30 : 100;
        return Math.min(speed, hardness * scale / SealingRooms.SHELL_BREAK_TICKS);
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (event.getLevel() instanceof ServerLevel level) event.getAffectedBlocks().removeIf(pos -> RoomShells.inShell(level, pos));
    }

    /** A piston never pushes, pulls or breaks a block of a shell (one carried into a sealed room would open a wall). */
    @SubscribeEvent
    public static void onPiston(net.minecraftforge.event.level.PistonEvent.Pre event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        net.minecraft.world.level.block.piston.PistonStructureResolver moves = event.getStructureHelper();
        if (moves == null || !moves.resolve()) return;
        for (BlockPos p : moves.getToPush()) {
            if (RoomShells.inShell(level, p)) {
                event.setCanceled(true);
                return;
            }
        }
        for (BlockPos p : moves.getToDestroy()) {
            if (RoomShells.inShell(level, p)) {
                event.setCanceled(true);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onCreatureBreaks(LivingDestroyBlockEvent event) {
        if (event.getEntity().level() instanceof ServerLevel level && RoomShells.inShell(level, event.getPos())) event.setCanceled(true);
    }

    // ---- telling the clients ---------------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) DungeonsNetwork.sendShells(player, true);
    }

    @SubscribeEvent
    public static void onChangeLevel(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) DungeonsNetwork.sendShells(player, false);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) DungeonsNetwork.sendShells(player, false);
    }

    /** Once a second per level: if its rooms changed since it last told its players, tell them again. */
    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level.getGameTime() % 20 != 0) return;
        int version = CopyIndex.get(level).roomsVersion();
        Integer sent = SENT.get(level.dimension());
        if (sent != null && sent == version) return;
        SENT.put(level.dimension(), version);
        if (sent != null && !level.players().isEmpty()) DungeonsNetwork.sendShells(level);
    }
}
