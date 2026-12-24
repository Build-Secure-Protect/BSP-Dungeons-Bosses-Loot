package com.mrgregles.bsp_dungeons_bosses_loot.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.SealingDoorBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.SealingDoorBlockEntity;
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
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;

/**
 * A Sealing Room door's moving parts (the shard-sealed doors, D112). At rest the baked model draws the slab (shut, with
 * violet seams) or its foot under the ceiling (open, teal); this draws:
 * <ul>
 *   <li>the slab falling from the ceiling or rising into it over {@link SealingDoorBlockEntity#MOVE_TICKS}, its seams
 *   turning from teal to violet as it falls (the ceiling hides the part still above it);</li>
 *   <li>on the doorway's middle block, the round seal of glyphs on both faces, turned a quarter as the slab falls, its
 *   glyphs glowing violet while shut. An unarmed door's seal stays dim.</li>
 * </ul>
 */
public class SealingDoorRenderer implements BlockEntityRenderer<SealingDoorBlockEntity> {
    public static final ResourceLocation BODY = model("sealing_door_body");
    public static final ResourceLocation SEAMS = model("sealing_door_seams");
    public static final ResourceLocation SEAL = model("sealing_door_seal");
    public static final ResourceLocation SEAL_GLOW = model("sealing_door_seal_glow");

    private static final float[] TEAL = {0x19 / 255F, 0xD3 / 255F, 0xB0 / 255F};
    private static final float[] VIOLET = {0xB5 / 255F, 0x8C / 255F, 0xFF / 255F};

    private final ModelBlockRenderer models;

    public SealingDoorRenderer(BlockEntityRendererProvider.Context context) {
        this.models = context.getBlockRenderDispatcher().getModelRenderer();
    }

    private static ResourceLocation model(String name) {
        return new ResourceLocation(BspDungeonsBossesLoot.MODID, "block/" + name);
    }

    @Override
    public void render(SealingDoorBlockEntity door, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = door.getLevel();
        BlockState state = door.getBlockState();
        if (level == null || !(state.getBlock() instanceof SealingDoorBlock)) return;
        float time = level.getGameTime() + partialTick;
        float shut = door.shutAmount(time);
        if (shut <= 0.001F) return; // drawn up in the ceiling: the baked foot is all that shows
        boolean moving = door.moving(time);
        Direction.Axis axis = state.getValue(SealingDoorBlock.AXIS);
        float up = (1 - shut) * door.riseBlocks();
        int here = LevelRenderer.getLightColor(level, door.getBlockPos());
        float[] seam = mix(TEAL, VIOLET, shut);

        pose.pushPose();
        pose.translate(0, up, 0);
        if (moving) {
            pose.pushPose();
            turn(pose, axis);
            draw(pose, buffers.getBuffer(RenderType.cutout()), BODY, 1, 1, 1, here);
            draw(pose, buffers.getBuffer(RenderType.eyes(InventoryMenu.BLOCK_ATLAS)), SEAMS, seam[0], seam[1], seam[2], LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
        float[] at = door.sealAt();
        if (at != null) {
            pose.pushPose();
            if (axis == Direction.Axis.X) pose.translate(0.5F, at[1], at[0]);
            else pose.translate(at[0], at[1], 0.5F);
            if (axis == Direction.Axis.X) pose.mulPose(Axis.YP.rotationDegrees(90));
            pose.mulPose(Axis.XP.rotationDegrees(90)); // the seal is drawn flat: stand it up in the slab
            pose.mulPose(Axis.YP.rotationDegrees(90 * shut)); // a quarter turn as the slab falls
            pose.translate(-0.5F, -0.5F, -0.5F);
            draw(pose, buffers.getBuffer(RenderType.cutout()), SEAL, 1, 1, 1, here);
            if (TrapBlock.isArmed(state)) {
                float glow = Mth.clamp(shut * (0.75F + 0.25F * Mth.sin(time * 0.08F)), 0, 1);
                draw(pose, buffers.getBuffer(RenderType.eyes(InventoryMenu.BLOCK_ATLAS)), SEAL_GLOW, glow, glow, glow, LightTexture.FULL_BRIGHT);
            }
            pose.popPose();
        }
        pose.popPose();
    }

    /** The slab's models are drawn for axis z: turned a quarter about the block's middle for axis x. */
    private static void turn(PoseStack pose, Direction.Axis axis) {
        if (axis != Direction.Axis.X) return;
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-90));
        pose.translate(-0.5F, 0, -0.5F);
    }

    private static float[] mix(float[] a, float[] b, float k) {
        return new float[]{Mth.lerp(k, a[0], b[0]), Mth.lerp(k, a[1], b[1]), Mth.lerp(k, a[2], b[2])};
    }

    private void draw(PoseStack pose, VertexConsumer consumer, ResourceLocation name, float r, float g, float b, int light) {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(name);
        models.renderModel(pose.last(), consumer, null, model, r, g, b, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
    }

    @Override
    public boolean shouldRenderOffScreen(SealingDoorBlockEntity door) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 64;
    }
}
