package com.mrgregles.bsp_dungeons_bosses_loot.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.FlameVentBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.FlameVentBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlock;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * The Flame Vent's coals brightening (the iron grate look, D113): an ember glow laid over the coals with additive
 * light, rising through the half second before a burst, full while it burns, fading after. Worked out from the game
 * time alone, as the server's beat is. An unarmed vent shows no glow beyond the model's own coals.
 */
public class FlameVentRenderer implements BlockEntityRenderer<FlameVentBlockEntity> {
    private static final ResourceLocation EMBERS = new ResourceLocation(BspDungeonsBossesLoot.MODID, "textures/block/flame_vents_embers.png");
    /** The well's mouth and the height of the glow, in blocks: just over the coals (tools/gen_trap_assets.py). */
    private static final float LO = 3 / 16F, HI = 13 / 16F, Y = 12.6F / 16F;

    public FlameVentRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(FlameVentBlockEntity vent, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = vent.getLevel();
        if (level == null || !TrapBlock.isArmed(vent.getBlockState())) return;
        float glow = FlameVentBlock.glow(level.getGameTime(), partialTick, vent.getBlockPos());
        if (glow <= 0.01F) return;
        // a little flicker while it burns
        float flicker = 0.88F + 0.12F * (float) Math.sin((level.getGameTime() + partialTick) * 1.7F + vent.getBlockPos().asLong());
        int c = Math.min(255, (int) (255 * glow * flicker));
        VertexConsumer vc = buffers.getBuffer(RenderType.eyes(EMBERS));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        vertex(vc, m, n, LO, Y, LO, LO, LO, c);
        vertex(vc, m, n, LO, Y, HI, LO, HI, c);
        vertex(vc, m, n, HI, Y, HI, HI, HI, c);
        vertex(vc, m, n, HI, Y, LO, HI, LO, c);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Matrix3f n, float x, float y, float z, float u, float v, int c) {
        vc.vertex(m, x, y, z).color(c, c, c, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(n, 0, 1, 0).endVertex();
    }
}
