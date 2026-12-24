package com.mrgregles.bsp_dungeons_bosses_loot.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.RecallRuneBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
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
 * The Recall Rune's moving parts (the glyph circle, D107). The flagstone, the bronze ring and the inlaid glyphs are the
 * baked block model; this draws:
 * <ul>
 *   <li>the inner ring of violet light, turned about the disc's middle by the block entity's spin: slowly while the
 *   rune waits, spinning up through a charge;</li>
 *   <li>the gem floating over the disc, turning the other way, rising a little through a charge;</li>
 *   <li>the glyphs' glow, laid over them with additive light: faint while it waits, bright through a charge and a send;</li>
 *   <li>the violet column of a send, three blocks high, fading over {@link RecallRuneBlockEntity#FLASH_TICKS}.</li>
 * </ul>
 * An unarmed rune's ring and gem stand still and its glyphs do not glow.
 */
public class RecallRuneRenderer implements BlockEntityRenderer<RecallRuneBlockEntity> {
    public static final ResourceLocation RING = model("recall_rune_ring");
    public static final ResourceLocation GEM = model("recall_rune_gem");
    public static final ResourceLocation GLYPH_GLOW = model("recall_rune_glyph_glow");

    /** The gem's middle in its model, in blocks (tools/gen_trap_assets.py: rune_gem). */
    private static final float GEM_Y = 17.7F / 16;
    private static final float COLUMN_R = 0.42F, COLUMN_FROM = 1.0F, COLUMN_TO = 4.2F;

    private final ModelBlockRenderer models;

    public RecallRuneRenderer(BlockEntityRendererProvider.Context context) {
        this.models = context.getBlockRenderDispatcher().getModelRenderer();
    }

    private static ResourceLocation model(String name) {
        return new ResourceLocation(BspDungeonsBossesLoot.MODID, "block/" + name);
    }

    @Override
    public void render(RecallRuneBlockEntity rune, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = rune.getLevel();
        if (level == null) return;
        BlockState state = rune.getBlockState();
        boolean armed = TrapBlock.isArmed(state);
        float time = level.getGameTime() + partialTick;
        float charge = armed ? rune.charge(time) : 0, flash = armed ? rune.flash(time) : 0;
        float spin = armed ? Mth.lerp(partialTick, rune.spinO, rune.spin) : 0;
        int above = LevelRenderer.getLightColor(level, rune.getBlockPos().above());
        VertexConsumer solid = buffers.getBuffer(RenderType.cutout());

        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotation(spin));
        pose.translate(-0.5F, 0, -0.5F);
        draw(pose, solid, RING, 1, 1, 1, above);
        pose.popPose();

        pose.pushPose();
        float bob = armed ? 0.02F * Mth.sin(time * 0.15F) + 0.08F * charge : 0;
        pose.translate(0.5F, GEM_Y + bob, 0.5F);
        pose.mulPose(Axis.YP.rotation(-1.5F * spin));
        pose.translate(-0.5F, -GEM_Y, -0.5F);
        draw(pose, solid, GEM, 1, 1, 1, above);
        pose.popPose();

        if (armed) {
            float glow = Mth.clamp(0.25F + 0.1F * Mth.sin(time * 0.11F) + 0.75F * charge + flash, 0, 1);
            draw(pose, buffers.getBuffer(RenderType.eyes(InventoryMenu.BLOCK_ATLAS)), GLYPH_GLOW, glow, glow, glow, LightTexture.FULL_BRIGHT);
        }
        if (flash > 0.01F) column(pose, buffers, flash);
    }

    /** The violet column: eight faces of a prism round the disc, seen from both sides, narrowing as it fades. */
    private static void column(PoseStack pose, MultiBufferSource buffers, float flash) {
        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
        Matrix4f m = pose.last().pose();
        float r = COLUMN_R * (1 - 0.3F * (1 - flash));
        int alpha = (int) (140 * flash);
        for (int k = 0; k < 8; k++) {
            float a0 = k * Mth.TWO_PI / 8, a1 = (k + 1) * Mth.TWO_PI / 8;
            float x0 = 0.5F + r * Mth.cos(a0), z0 = 0.5F + r * Mth.sin(a0), x1 = 0.5F + r * Mth.cos(a1), z1 = 0.5F + r * Mth.sin(a1);
            float[][] q = {{x0, COLUMN_FROM, z0}, {x1, COLUMN_FROM, z1}, {x1, COLUMN_TO, z1}, {x0, COLUMN_TO, z0}};
            for (int i = 0; i < 4; i++) vc.vertex(m, q[i][0], q[i][1], q[i][2]).color(163, 123, 255, alpha).endVertex();
            for (int i = 3; i >= 0; i--) vc.vertex(m, q[i][0], q[i][1], q[i][2]).color(163, 123, 255, alpha).endVertex();
        }
    }

    private void draw(PoseStack pose, VertexConsumer consumer, ResourceLocation name, float r, float g, float b, int light) {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(name);
        models.renderModel(pose.last(), consumer, null, model, r, g, b, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
    }

    @Override
    public int getViewDistance() {
        return 64;
    }
}
