package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The shade's guards on the game's own events (Trap Blocks brief, "Shade gear duplication"). The shade itself drops
 * nothing (its drop methods do nothing, so these events never fire for it); these hold if anything fires them anyway:
 * <ul>
 *   <li>a drop event for a shade is emptied and cancelled, last of all, after every mod has added to it;</li>
 *   <li>an experience event for a shade gives nothing and is cancelled, last of all;</li>
 *   <li>a shade joins a level only when a mirror made it: one loaded from anywhere (a mob-catching item, a structure, a
 *   spawner, saved data) is refused, so a shade never comes back after its chunk unloads.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public final class ShadeEvents {
    private ShadeEvents() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof Shade)) return;
        event.getDrops().clear();
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onExperience(LivingExperienceDropEvent event) {
        if (!(event.getEntity() instanceof Shade)) return;
        event.setDroppedExperience(0);
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Shade shade)) return;
        if (event.loadedFromDisk() || !shade.fromMirror()) event.setCanceled(true);
    }
}
