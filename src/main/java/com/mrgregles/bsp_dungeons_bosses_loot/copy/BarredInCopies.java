package com.mrgregles.bsp_dungeons_bosses_loot.copy;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Blocks that may not be set down inside a dungeon copy (D220): the block tag
 * {@code bsp_dungeons_bosses_loot:barred_in_copies} ({@code tools/gen_copy_tags.py}), which holds Create's Mechanical
 * Drill and Mechanical Saw as optional entries. Those break blocks with no break event at all, so the protected spots
 * cannot stop them one by one; instead they never stand inside a copy's bounds. A placement is refused (the block put
 * back, the item kept) unless a creative player made it (never a fake player such as Create's deployer); the player is
 * told on the action bar. A placement with no placer is refused too. Arena copies count as copies.
 *
 * <p>Only what fires Forge's placement event is stopped: a player's hand, a deployer, any item used on a block. What
 * Create sets down with no event (a schematicannon printing, a contraption putting its blocks down) is not: the brief's
 * hazards. Memory only: the copy index is read, no chunk.
 */
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public final class BarredInCopies {
    public static final TagKey<Block> TAG = TagKey.create(Registries.BLOCK,
            new ResourceLocation(BspDungeonsBossesLoot.MODID, "barred_in_copies"));

    private BarredInCopies() {
    }

    /** Whether {@code state} may not stand at {@code pos} when {@code placer} sets it down. */
    public static boolean refused(ServerLevel level, BlockPos pos, BlockState state, Entity placer) {
        if (!state.is(TAG)) return false;
        if (placer instanceof Player player && ProtectedSpots.mayBreak(player)) return false;
        return !CopyIndex.get(level).copiesAt(pos).isEmpty();
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        boolean refused;
        if (event instanceof BlockEvent.EntityMultiPlaceEvent multi) {
            refused = false;
            for (BlockSnapshot snap : multi.getReplacedBlockSnapshots()) {
                if (refused(level, snap.getPos(), snap.getCurrentBlock(), event.getEntity())) {
                    refused = true;
                    break;
                }
            }
        } else {
            refused = refused(level, event.getPos(), event.getPlacedBlock(), event.getEntity());
        }
        if (!refused) return;
        event.setCanceled(true);
        if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
            player.displayClientMessage(Component.translatable("message.bsp_dungeons_bosses_loot.protected.barred"), true);
        }
    }
}
