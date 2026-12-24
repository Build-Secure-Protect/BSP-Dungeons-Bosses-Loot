package com.mrgregles.bsp_dungeons_bosses_loot.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.LibationBasinBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.LibationBasinBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;

import java.util.List;

/**
 * The Libation Basin's water and its chosen rim (look A, the carved font, D271). The block's own model draws the font, the
 * bowl as deep as its size, the measure lines, the face's notches and the gems lit to the level.
 * <ul>
 *   <li><b>the water</b>: its surface (vanilla's still water, tinted the keepers' blue, gold once solved) at the level,
 *   a measure a pixel up from the bowl's floor, falling and rising over the 0.9 s of a pour, eased;</li>
 *   <li><b>the chosen rim</b>: a teal glow round the rim, full bright, brightening over 0.2 s while a player has chosen it.</li>
 * </ul>
 * The pour's drops and splash are particles from the block entity's client tick.
 */
public class LibationBasinRenderer implements BlockEntityRenderer<LibationBasinBlockEntity> {
    /** The water's colours: vanilla's water and the solved gold (the concepts page's). */
    private static final float[] WATER = {0x3F / 255F, 0x76 / 255F, 0xE4 / 255F}, GOLD = {0xE0 / 255F, 0xB8 / 255F, 0x3A / 255F};
    public static final ResourceLocation SURFACE = new ResourceLocation(BspDungeonsBossesLoot.MODID, "block/libation_basin/water");
    public static final ResourceLocation RIM_GLOW = new ResourceLocation(BspDungeonsBossesLoot.MODID, "block/libation_basin/rim_glow");

    private final ModelBlockRenderer models;

    public LibationBasinRenderer(BlockEntityRendererProvider.Context context) {
        this.models = context.getBlockRenderDispatcher().getModelRenderer();
    }

    /** Every model this draws, for ClientSetup to load. */
    public static List<ResourceLocation> extraModels() {
        return List.of(SURFACE, RIM_GLOW);
    }

    @Override
    public void render(LibationBasinBlockEntity basin, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = basin.getLevel();
        BlockState state = basin.getBlockState();
        if (level == null || !(state.getBlock() instanceof LibationBasinBlock)) return;
        float time = level.getGameTime() + partialTick;
        int size = state.getValue(LibationBasinBlock.SIZE);
        float water = Math.min(size, basin.waterAt(time));
        if (water > 0.02F) {
            float[] c = state.getValue(LibationBasinBlock.LIGHT) == LibationBasinBlock.Light.SOLVED ? GOLD : WATER;
            pose.pushPose();
            pose.translate(0, (LibationBasinBlock.RIM - size + water) / 16.0 - 0.001, 0);
            draw(pose, buffers.getBuffer(Sheets.translucentCullBlockSheet()), SURFACE, c[0], c[1], c[2], light);
            pose.popPose();
        }
        float glow = basin.glowAt(time);
        if (glow > 0) draw(pose, buffers.getBuffer(RenderType.eyes(InventoryMenu.BLOCK_ATLAS)), RIM_GLOW, 0.8F * glow, 0.8F * glow, 0.8F * glow, LightTexture.FULL_BRIGHT);
    }

    private void draw(PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer consumer, ResourceLocation name, float r, float g, float b, int light) {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(name);
        models.renderModel(pose.last(), consumer, null, model, r, g, b, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
    }

    @Override
    public int getViewDistance() {
        return 64;
    }
}
