package com.mrgregles.bsp_dungeons_bosses_loot.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.MemoryStoneBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.MemoryStoneBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Matrix4f;

/**
 * The Memory Stone's light (the rough standing stone, D107). The stone, its spiral, bronze ring and crystal are the baked
 * block model; this lays a glow over the crystal (faint while it waits, bright for {@link #GLOW_TICKS} after it marks a
 * player) and spreads a ring of teal light over the floor out to its reach as it marks. An unarmed stone does neither.
 */
public class MemoryStoneRenderer implements BlockEntityRenderer<MemoryStoneBlockEntity> {
    public static final ResourceLocation FLARE = new ResourceLocation(BspDungeonsBossesLoot.MODID, "block/memory_stone_flare");
    /** How long the crystal stays lit after a mark. */
    public static final int GLOW_TICKS = 60;
    /** How long the ring of light takes to reach the stone's reach. */
    public static final int RING_TICKS = 25;

    private final ModelBlockRenderer models;

    public MemoryStoneRenderer(BlockEntityRendererProvider.Context context) {
        this.models = context.getBlockRenderDispatcher().getModelRenderer();
    }

    @Override
    public void render(MemoryStoneBlockEntity stone, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = stone.getLevel();
        BlockState state = stone.getBlockState();
        if (level == null || !(state.getBlock() instanceof MemoryStoneBlock) || !TrapBlock.isArmed(state)) return;
        float time = level.getGameTime() + partialTick;
        float age = time - stone.lastMarkTime();
        float lit = age >= 0 && age < GLOW_TICKS ? 1 - age / GLOW_TICKS : 0;
        float glow = Mth.clamp(0.15F + 0.05F * Mth.sin(time * 0.1F) + 0.85F * lit * lit * (0.9F + 0.1F * Mth.sin(time * 0.6F)), 0, 1);

        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(180 - state.getValue(MemoryStoneBlock.FACING).toYRot()));
        pose.translate(-0.5F, 0, -0.5F);
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(FLARE);
        models.renderModel(pose.last(), buffers.getBuffer(RenderType.eyes(InventoryMenu.BLOCK_ATLAS)), null, model, glow, glow, glow,
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
        pose.popPose();

        if (age >= 0 && age < RING_TICKS) ring(pose, buffers, age / RING_TICKS);
    }

    /** A flat ring of light on the floor round the stone, growing to its reach and fading as it goes. */
    private static void ring(PoseStack pose, MultiBufferSource buffers, float u) {
        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
        Matrix4f m = pose.last().pose();
        float r = 0.3F + ((float) MemoryStoneBlock.REACH - 0.3F) * u, w = 0.12F, y = 0.03F;
        int alpha = (int) (180 * (1 - u));
        int n = 40;
        for (int k = 0; k < n; k++) {
            float a0 = k * Mth.TWO_PI / n, a1 = (k + 1) * Mth.TWO_PI / n;
            float[][] q = {
                    {0.5F + (r - w) * Mth.cos(a0), y, 0.5F + (r - w) * Mth.sin(a0)}, {0.5F + (r + w) * Mth.cos(a0), y, 0.5F + (r + w) * Mth.sin(a0)},
                    {0.5F + (r + w) * Mth.cos(a1), y, 0.5F + (r + w) * Mth.sin(a1)}, {0.5F + (r - w) * Mth.cos(a1), y, 0.5F + (r - w) * Mth.sin(a1)}};
            for (int i = 0; i < 4; i++) vc.vertex(m, q[i][0], q[i][1], q[i][2]).color(90, 209, 255, alpha).endVertex();
            for (int i = 3; i >= 0; i--) vc.vertex(m, q[i][0], q[i][1], q[i][2]).color(90, 209, 255, alpha).endVertex();
        }
    }

    /** The ring spreads past the stone's own block. */
    @Override
    public boolean shouldRenderOffScreen(MemoryStoneBlockEntity stone) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 64;
    }
}
