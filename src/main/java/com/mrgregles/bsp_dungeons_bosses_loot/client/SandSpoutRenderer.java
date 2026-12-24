package com.mrgregles.bsp_dungeons_bosses_loot.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.SandSpoutBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.SandSpoutBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * A sand spout's moving parts (the shard-sealed doors, D112): the four ceiling tiles that close its well, each hinged at
 * its outer corner and hanging open while it pours, and the stream of sand from the well to where it lands, its grains
 * falling (crossed strips of the trap sand's texture, in pieces that slide down with time).
 */
public class SandSpoutRenderer implements BlockEntityRenderer<SandSpoutBlockEntity> {
    public static final ResourceLocation TILE = new ResourceLocation(BspDungeonsBossesLoot.MODID, "block/sand_spout_tile");
    private static final ResourceLocation SAND = new ResourceLocation(BspDungeonsBossesLoot.MODID, "block/trap_sand");
    /** The tiles hang at most this far open (radians). */
    private static final float OPEN_ANGLE = 1.15F;
    /** The well's corner in the tile model, in blocks (tools/gen_trap_assets.py: SPOUT_WELL). */
    private static final float CORNER = 3 / 16F;
    private static final float STREAM_HALF = 0.07F, GRAIN = 0.5F, SPEED = 0.12F;

    private final ModelBlockRenderer models;

    public SandSpoutRenderer(BlockEntityRendererProvider.Context context) {
        this.models = context.getBlockRenderDispatcher().getModelRenderer();
    }

    @Override
    public void render(SandSpoutBlockEntity spout, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = spout.getLevel();
        if (level == null) return;
        BlockState state = spout.getBlockState();
        float open = Mth.lerp(partialTick, spout.openO, spout.open);
        int below = LevelRenderer.getLightColor(level, spout.getBlockPos().below());
        VertexConsumer cutout = buffers.getBuffer(RenderType.cutout());
        BakedModel tile = Minecraft.getInstance().getModelManager().getModel(TILE);
        float angle = OPEN_ANGLE * open * open;
        float inv = (float) (1 / Math.sqrt(2));
        for (int k = 0; k < 4; k++) {
            pose.pushPose();
            pose.translate(0.5F, 0, 0.5F);
            pose.mulPose(Axis.YP.rotationDegrees(90 * k));
            pose.translate(-0.5F, 0, -0.5F);
            // hinged at the well's outer corner, on the tile's top: the inner corner swings down
            pose.translate(CORNER, 1 / 16F, CORNER);
            pose.mulPose(new Quaternionf().rotateAxis(angle, inv, 0, -inv));
            pose.translate(-CORNER, -1 / 16F, -CORNER);
            models.renderModel(pose.last(), cutout, null, tile, 1, 1, 1, below, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            pose.popPose();
        }
        if (TrapBlock.isArmed(state) && state.getValue(SandSpoutBlock.POURING) && open > 0.4F) {
            stream(pose, cutout, level.getGameTime() + partialTick, spout.fall(), below, open);
        }
    }

    /** Crossed strips from the well down {@code fall} blocks, cut into grains that slide down with time. */
    private static void stream(PoseStack pose, VertexConsumer vc, float time, float fall, int light, float open) {
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(SAND);
        Matrix4f m = pose.last().pose();
        float half = STREAM_HALF * Math.min(1, (open - 0.4F) / 0.6F);
        float shift = (time * SPEED) % GRAIN;
        for (float top = 0.2F + shift - GRAIN; top > -fall; top -= GRAIN) {
            float y0 = Math.min(0.2F, top), y1 = Math.max(-fall, top - GRAIN * 0.8F);
            if (y0 <= y1) continue;
            float v0 = sprite.getV(0), v1 = sprite.getV(16 * (y0 - y1));
            for (int plane = 0; plane < 2; plane++) {
                float ax = plane == 0 ? half : 0, az = plane == 0 ? 0 : half;
                quad(vc, m, sprite, 0.5F - ax, 0.5F - az, 0.5F + ax, 0.5F + az, y0, y1, v0, v1, light);
            }
        }
    }

    private static void quad(VertexConsumer vc, Matrix4f m, TextureAtlasSprite s, float x0, float z0, float x1, float z1, float y0, float y1, float v0, float v1, int light) {
        float u0 = s.getU(6), u1 = s.getU(10);
        // both sides, so the strip shows from every way round
        vc.vertex(m, x0, y0, z0).color(255, 255, 255, 255).uv(u0, v0).uv2(light).normal(0, 0, 1).endVertex();
        vc.vertex(m, x0, y1, z0).color(255, 255, 255, 255).uv(u0, v1).uv2(light).normal(0, 0, 1).endVertex();
        vc.vertex(m, x1, y1, z1).color(255, 255, 255, 255).uv(u1, v1).uv2(light).normal(0, 0, 1).endVertex();
        vc.vertex(m, x1, y0, z1).color(255, 255, 255, 255).uv(u1, v0).uv2(light).normal(0, 0, 1).endVertex();
        vc.vertex(m, x1, y0, z1).color(255, 255, 255, 255).uv(u1, v0).uv2(light).normal(0, 0, -1).endVertex();
        vc.vertex(m, x1, y1, z1).color(255, 255, 255, 255).uv(u1, v1).uv2(light).normal(0, 0, -1).endVertex();
        vc.vertex(m, x0, y1, z0).color(255, 255, 255, 255).uv(u0, v1).uv2(light).normal(0, 0, -1).endVertex();
        vc.vertex(m, x0, y0, z0).color(255, 255, 255, 255).uv(u0, v0).uv2(light).normal(0, 0, -1).endVertex();
    }

    @Override
    public boolean shouldRenderOffScreen(SandSpoutBlockEntity spout) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 64;
    }
}
