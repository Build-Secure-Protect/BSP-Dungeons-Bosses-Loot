package com.mrgregles.bsp_dungeons_bosses_loot.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.Shade;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * The shade (D120): drawn in the player's own shape (the player model, wide arms), its body a dark, smoky, half-seen
 * skin of its own with two red eyes that glow in the dark, wearing the look of the copied armour (the vanilla armour
 * layer, trims and dyes and the enchantment glint included) and holding the copied weapon (the vanilla held-item layer).
 * It fades in over its first second and out over its last, and the body is see-through ({@link #BODY_ALPHA}). The
 * copies are shown only once it has half faded in and until it starts to fade out ({@link Shade#getItemBySlot}), so
 * they never hang in the air alone.
 *
 * <p>The copies come from its synced data, never its equipment: see {@link Shade#getItemBySlot}.
 */
public class ShadeRenderer extends HumanoidMobRenderer<Shade, ShadeRenderer.ShadeModel> {
    public static final ResourceLocation SKIN = new ResourceLocation(BspDungeonsBossesLoot.MODID, "textures/entity/shade.png");
    public static final ResourceLocation EYES = new ResourceLocation(BspDungeonsBossesLoot.MODID, "textures/entity/shade_eyes.png");
    /** The body's own see-through, on top of the skin's. */
    public static final float BODY_ALPHA = 0.85F;
    private static final int FADE_TICKS = 20;

    public ShadeRenderer(EntityRendererProvider.Context context) {
        super(context, new ShadeModel(context.bakeLayer(ModelLayers.PLAYER)), 0.35F);
        addLayer(new HumanoidArmorLayer<>(this, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), context.getModelManager()));
        addLayer(new ShadeEyes(this));
    }

    /** How far it has faded in: 0 to 1 over its first second and back to 0 over its last, as this client has seen it live. */
    public static float fade(Shade shade, float partialTick) {
        float age = shade.tickCount + partialTick;
        float in = Mth.clamp(age / FADE_TICKS, 0, 1);
        float out = Mth.clamp((Shade.LIFE_TICKS - age) / FADE_TICKS, 0, 1);
        float dying = shade.deathTime > 0 ? Mth.clamp(1 - (shade.deathTime + partialTick) / 20F, 0, 1) : 1;
        return Math.min(in, out) * dying;
    }

    @Override
    public void render(Shade shade, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        model.alpha = BODY_ALPHA * fade(shade, partialTick);
        model.rightArmPose = shade.shown(net.minecraft.world.entity.EquipmentSlot.MAINHAND).isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
        super.render(shade, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(Shade shade) {
        return SKIN;
    }

    /** See-through, so it can fade. */
    @Override
    protected RenderType getRenderType(Shade shade, boolean bodyVisible, boolean translucent, boolean glowing) {
        return RenderType.entityTranslucent(SKIN);
    }

    @Override
    protected boolean shouldShowName(Shade shade) {
        return false;
    }

    /** The player model, drawn with the fade's alpha. */
    public static class ShadeModel extends PlayerModel<Shade> {
        float alpha = 1.0F;

        ShadeModel(net.minecraft.client.model.geom.ModelPart root) {
            super(root, false);
        }

        @Override
        public void renderToBuffer(PoseStack pose, VertexConsumer vc, int light, int overlay, float r, float g, float b, float a) {
            super.renderToBuffer(pose, vc, light, overlay, r, g, b, a * alpha);
        }
    }

    /** Two red eyes, full bright. */
    static class ShadeEyes extends EyesLayer<Shade, ShadeModel> {
        private static final RenderType TYPE = RenderType.eyes(EYES);

        ShadeEyes(RenderLayerParent<Shade, ShadeModel> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, Shade shade, float limbSwing, float limbSwingAmount, float partialTick,
                           float ageInTicks, float netHeadYaw, float headPitch) {
            float k = fade(shade, partialTick);
            if (k <= 0.02F) return;
            VertexConsumer vc = buffers.getBuffer(renderType());
            getParentModel().renderToBuffer(pose, vc, 15728640, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, k, k, k, 1.0F);
        }

        @Override
        public RenderType renderType() {
            return TYPE;
        }
    }
}
