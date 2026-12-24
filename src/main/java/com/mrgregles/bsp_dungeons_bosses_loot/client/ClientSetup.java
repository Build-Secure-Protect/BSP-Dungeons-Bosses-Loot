package com.mrgregles.bsp_dungeons_bosses_loot.client;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlocks;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The client's renderers and the extra models they draw. Loaded on the client only. */
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(TrapBlocks.FLAME_VENTS_BLOCK_ENTITY.get(), FlameVentRenderer::new);
        event.registerBlockEntityRenderer(TrapBlocks.WATCHER_STATUE_BLOCK_ENTITY.get(), WatcherStatueRenderer::new);
        event.registerBlockEntityRenderer(TrapBlocks.PENDULUM_BLADE_BLOCK_ENTITY.get(), PendulumBladeRenderer::new);
        event.registerBlockEntityRenderer(TrapBlocks.RECALL_RUNE_BLOCK_ENTITY.get(), RecallRuneRenderer::new);
        event.registerBlockEntityRenderer(TrapBlocks.MEMORY_STONE_BLOCK_ENTITY.get(), MemoryStoneRenderer::new);
        event.registerBlockEntityRenderer(TrapBlocks.SEALING_DOOR_BLOCK_ENTITY.get(), SealingDoorRenderer::new);
        event.registerBlockEntityRenderer(TrapBlocks.SAND_SPOUT_BLOCK_ENTITY.get(), SandSpoutRenderer::new);
        event.registerBlockEntityRenderer(TrapBlocks.MIRROR_SHADE_BLOCK_ENTITY.get(), MirrorGlassRenderer::new);
        event.registerEntityRenderer(TrapBlocks.SHADE.get(), ShadeRenderer::new);
        event.registerBlockEntityRenderer(com.mrgregles.bsp_dungeons_bosses_loot.block.DungeonBlocks.VAULT_DOOR_BLOCK_ENTITY.get(), VaultDoorRenderer::new);
        event.registerBlockEntityRenderer(com.mrgregles.bsp_dungeons_bosses_loot.block.DungeonBlocks.BOSS_ALTAR_BLOCK_ENTITY.get(), BossAltarRenderer::new);
        event.registerBlockEntityRenderer(com.mrgregles.bsp_dungeons_bosses_loot.block.DungeonBlocks.TURNING_PLINTH_BLOCK_ENTITY.get(), TurningPlinthRenderer::new);
        event.registerBlockEntityRenderer(com.mrgregles.bsp_dungeons_bosses_loot.block.DungeonBlocks.PUZZLE_LEVER_BLOCK_ENTITY.get(), PuzzleLeverRenderer::new);
        event.registerBlockEntityRenderer(com.mrgregles.bsp_dungeons_bosses_loot.block.DungeonBlocks.PUZZLE_PIECE_BLOCK_ENTITY.get(), PuzzlePieceRenderer::new);
        event.registerBlockEntityRenderer(com.mrgregles.bsp_dungeons_bosses_loot.block.DungeonBlocks.LIBATION_BASIN_BLOCK_ENTITY.get(), LibationBasinRenderer::new);
    }

    /**
     * Models no blockstate names, which a renderer draws: the Watcher Statue's head, iris ring, pupil and glow; the
     * Pendulum Blade's arm, collars and head; the Recall Rune's inner ring, gem and glyph glow; the Memory Stone's crystal
     * glow; the Sealing Room door's moving slab, its seams and its seal; the sand spout's tile; the Sealed Vault Door's
     * leaves, seal disc, rings, ring marks and lintel glyphs; the Boss Altar's frieze glyphs, coals' glow and seal band; the
     * Turning Plinth's disc, step glyphs, tops, shard crystal and beam; the Puzzle Lever's haft; the Puzzle Piece's
     * bodies, cells, holes, glyphs and halo; the Libation Basin's water and its chosen rim's glow.
     */
    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        event.register(WatcherStatueRenderer.HEAD);
        event.register(WatcherStatueRenderer.IRIS);
        event.register(WatcherStatueRenderer.PUPIL);
        event.register(WatcherStatueRenderer.FLARE);
        event.register(PendulumBladeRenderer.ROD);
        event.register(PendulumBladeRenderer.COLLAR);
        event.register(PendulumBladeRenderer.HEAD);
        event.register(RecallRuneRenderer.RING);
        event.register(RecallRuneRenderer.GEM);
        event.register(RecallRuneRenderer.GLYPH_GLOW);
        event.register(MemoryStoneRenderer.FLARE);
        event.register(SealingDoorRenderer.BODY);
        event.register(SealingDoorRenderer.SEAMS);
        event.register(SealingDoorRenderer.SEAL);
        event.register(SealingDoorRenderer.SEAL_GLOW);
        event.register(SandSpoutRenderer.TILE);
        for (net.minecraft.resources.ResourceLocation m : VaultDoorRenderer.extraModels()) event.register(m);
        for (net.minecraft.resources.ResourceLocation m : BossAltarRenderer.extraModels()) event.register(m);
        for (net.minecraft.resources.ResourceLocation m : TurningPlinthRenderer.extraModels()) event.register(m);
        for (net.minecraft.resources.ResourceLocation m : PuzzleLeverRenderer.extraModels()) event.register(m);
        for (net.minecraft.resources.ResourceLocation m : PuzzlePieceRenderer.extraModels()) event.register(m);
        for (net.minecraft.resources.ResourceLocation m : LibationBasinRenderer.extraModels()) event.register(m);
    }
}
