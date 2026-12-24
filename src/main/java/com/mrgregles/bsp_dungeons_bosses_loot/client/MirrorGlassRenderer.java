package com.mrgregles.bsp_dungeons_bosses_loot.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.MirrorShadeBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.MirrorShadeBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlock;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * The Mirror Shade's glass (the silvered oval, D111). The frame, rosettes, rim, keystone, gem and silver glass are the
 * baked block model; this draws over the glass, a hair in front of it:
 * <ul>
 *   <li>the clouding: a dark, slowly turning swirl over the whole oval, full while the shade lives and half through the
 *   mirror's rest ({@link MirrorShadeBlockEntity#cloud});</li>
 *   <li>the ripples: three rings spreading out from the middle of the glass as it wakes, and faintly while the local
 *   player holds a look ({@link MirrorShadeBlockEntity#ripple}).</li>
 * </ul>
 * An unarmed mirror shows neither. Drawn about the lower half's block, the model's front to the north as the blockstate
 * turns it.
 */
public class MirrorGlassRenderer implements BlockEntityRenderer<MirrorShadeBlockEntity> {
    public static final ResourceLocation CLOUD = new ResourceLocation(BspDungeonsBossesLoot.MODID, "textures/block/mirror_shade_cloud.png");
    private static final int SEGMENTS = 40;
    /** A hair in front of the glass's face, in blocks from the block's north side. */
    private static final float FACE_Z = (float) (MirrorShadeBlock.GLASS_Z - 0.06) / 16F;
    private static final float RX = (float) MirrorShadeBlock.GLASS_RX / 16F, RY = (float) MirrorShadeBlock.GLASS_RY / 16F;

    public MirrorGlassRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(MirrorShadeBlockEntity mirror, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = mirror.getLevel();
        BlockState state = mirror.getBlockState();
        if (level == null || !(state.getBlock() instanceof MirrorShadeBlock) || !TrapBlock.isArmed(state)) return;
        float cloud = Mth.lerp(partialTick, mirror.cloudO, mirror.cloud);
        float ripple = Mth.lerp(partialTick, mirror.rippleO, mirror.ripple);
        if (cloud < 0.005F && ripple < 0.005F) return;
        float time = level.getGameTime() + partialTick;

        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(180 - state.getValue(MirrorShadeBlock.FACING).toYRot()));
        pose.translate(-0.5F, 0, -0.5F);
        if (cloud > 0.005F) cloud(pose, buffers, light, cloud, Mth.lerp(partialTick, mirror.swirlO, mirror.swirl));
        if (ripple > 0.005F) ripples(pose, buffers, ripple, time);
        pose.popPose();
    }

    /** A fan over the oval, its texture turned about the middle so the cloud seems to swirl. */
    private static void cloud(PoseStack pose, MultiBufferSource buffers, int light, float amount, float swirl) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(CLOUD));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        int alpha = (int) (235 * Mth.clamp(amount, 0, 1));
        float cx = 0.5F, cy = 1.0F, z = FACE_Z - 0.002F;
        float cos = Mth.cos(swirl), sin = Mth.sin(swirl);
        for (int k = 0; k < SEGMENTS; k++) {
            float a0 = k * Mth.TWO_PI / SEGMENTS, a1 = (k + 1) * Mth.TWO_PI / SEGMENTS;
            float x0 = Mth.cos(a0), y0 = Mth.sin(a0), x1 = Mth.cos(a1), y1 = Mth.sin(a1);
            // centre, then the edge at a1, then a0, then the centre again: facing north (toward -z)
            vertex(vc, m, n, cx, cy, z, 0, 0, cos, sin, alpha, light);
            vertex(vc, m, n, cx + RX * x1, cy + RY * y1, z, x1, y1, cos, sin, alpha, light);
            vertex(vc, m, n, cx + RX * x0, cy + RY * y0, z, x0, y0, cos, sin, alpha, light);
            vertex(vc, m, n, cx, cy, z, 0, 0, cos, sin, alpha, light);
        }
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Matrix3f n, float x, float y, float z, float ex, float ey, float cos, float sin, int alpha, int light) {
        // the texture's middle disc, turned by the swirl: always inside the texture
        float u = 0.5F + 0.42F * (ex * cos - ey * sin), v = 0.5F + 0.42F * (ex * sin + ey * cos);
        vc.vertex(m, x, y, z).color(255, 255, 255, alpha).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, -1).endVertex();
    }

    /** Three rings of pale light spreading from the middle of the glass to its rim and fading. */
    private static void ripples(PoseStack pose, MultiBufferSource buffers, float strength, float time) {
        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
        Matrix4f m = pose.last().pose();
        float z = FACE_Z - 0.004F;
        for (int ring = 0; ring < 3; ring++) {
            float u = ((time * 0.04F) + ring / 3F) % 1F;
            int alpha = (int) (200 * strength * (1 - u));
            if (alpha <= 2) continue;
            float w = 0.035F;
            for (int k = 0; k < SEGMENTS; k++) {
                float a0 = k * Mth.TWO_PI / SEGMENTS, a1 = (k + 1) * Mth.TWO_PI / SEGMENTS;
                float rIn = Math.max(0, u - w), rOut = Math.min(1, u + w);
                float[][] q = {
                        {0.5F + RX * rIn * Mth.cos(a0), 1 + RY * rIn * Mth.sin(a0)}, {0.5F + RX * rOut * Mth.cos(a0), 1 + RY * rOut * Mth.sin(a0)},
                        {0.5F + RX * rOut * Mth.cos(a1), 1 + RY * rOut * Mth.sin(a1)}, {0.5F + RX * rIn * Mth.cos(a1), 1 + RY * rIn * Mth.sin(a1)}};
                for (int i = 0; i < 4; i++) vc.vertex(m, q[i][0], q[i][1], z).color(207, 233, 255, alpha).endVertex();
                for (int i = 3; i >= 0; i--) vc.vertex(m, q[i][0], q[i][1], z).color(207, 233, 255, alpha).endVertex();
            }
        }
    }

    /** The glass reaches up into the upper half. */
    @Override
    public boolean shouldRenderOffScreen(MirrorShadeBlockEntity mirror) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 64;
    }
}
