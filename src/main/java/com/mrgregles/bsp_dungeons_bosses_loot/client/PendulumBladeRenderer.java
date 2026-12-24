package com.mrgregles.bsp_dungeons_bosses_loot.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.PendulumBladeBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.PendulumBladeBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.model.data.ModelData;

/**
 * The Pendulum Blade's swinging part (the crescent axe, D110). The stone lip, the bronze bearing and the cheek plates are
 * the baked block model; this draws the iron arm in three lengths, its three bronze collars, and the head (the bronze hub,
 * the tang and the steel crescent with its honed edge), all turned about the bearing's pivot by
 * {@link PendulumBladeBlock#angle} at the frame's own time, game ticks plus the part tick: the same swing the server cuts
 * with, and no packet. An unarmed blade hangs straight down.
 *
 * <p>The models are tools/gen_trap_assets.py's, registered as extra models (ClientSetup). They are drawn with the light of
 * the air each part hangs in, not the ceiling block's own.
 */
public class PendulumBladeRenderer implements BlockEntityRenderer<PendulumBladeBlockEntity> {
    public static final ResourceLocation ROD = model("pendulum_blade_rod");
    public static final ResourceLocation COLLAR = model("pendulum_blade_collar");
    public static final ResourceLocation HEAD = model("pendulum_blade_head");

    /** Where the collars sit down the arm, in blocks below the pivot (tools/gen_trap_assets.py: PEND_COLLARS). */
    private static final float[] COLLARS = {0.55F, 1.55F, 2.55F};
    /** The head model's hub middle, in its own blocks (tools/gen_trap_assets.py: PEND_HUB_Y). */
    private static final float HUB_Y = 24F / 16;
    /** The collar model's middle. */
    private static final float COLLAR_Y = 8F / 16;

    private final ModelBlockRenderer models;

    public PendulumBladeRenderer(BlockEntityRendererProvider.Context context) {
        this.models = context.getBlockRenderDispatcher().getModelRenderer();
    }

    private static ResourceLocation model(String name) {
        return new ResourceLocation(BspDungeonsBossesLoot.MODID, "block/" + name);
    }

    @Override
    public void render(PendulumBladeBlockEntity blade, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = blade.getLevel();
        BlockState state = blade.getBlockState();
        if (level == null || !(state.getBlock() instanceof PendulumBladeBlock)) return;
        BlockPos pos = blade.getBlockPos();
        Direction.Axis axis = state.getValue(PendulumBladeBlock.AXIS);
        float angle = TrapBlock.isArmed(state) ? (float) PendulumBladeBlock.angle(level.getGameTime() + (double) partialTick, pos) : 0.0F;
        Vec3 across = PendulumBladeBlock.across(axis);
        VertexConsumer solid = buffers.getBuffer(RenderType.cutout());

        pose.pushPose();
        pose.translate(0.5F, (float) PendulumBladeBlock.PIVOT_Y, 0.5F);
        // the same turn as PendulumBladeBlock.bladeAt: positive swings the foot of the arm toward +across
        if (axis == Direction.Axis.Z) {
            pose.mulPose(Axis.ZP.rotation(angle));
        } else {
            pose.mulPose(Axis.XN.rotation(angle));
            pose.mulPose(Axis.YP.rotationDegrees(-90)); // the models swing along x: turn x to z
        }
        // the arm, a block at a time from the pivot down
        for (int i = 0; i < (int) PendulumBladeBlock.ARM; i++) {
            pose.pushPose();
            pose.translate(-0.5F, -1.0F - i, -0.5F);
            draw(pose, solid, ROD, lightAt(level, pos, across, angle, i + 0.5));
            pose.popPose();
        }
        for (float c : COLLARS) {
            pose.pushPose();
            pose.translate(-0.5F, -c - COLLAR_Y, -0.5F);
            draw(pose, solid, COLLAR, lightAt(level, pos, across, angle, c));
            pose.popPose();
        }
        pose.pushPose();
        pose.translate(-0.5F, (float) -PendulumBladeBlock.ARM - HUB_Y, -0.5F);
        draw(pose, solid, HEAD, lightAt(level, pos, across, angle, PendulumBladeBlock.ARM + 0.2));
        pose.popPose();
        pose.popPose();
    }

    /** The light of the air {@code down} blocks along the arm, where that part hangs this frame. */
    private static int lightAt(Level level, BlockPos pos, Vec3 across, float angle, double down) {
        Vec3 p = PendulumBladeBlock.pivot(pos).add(across.scale(down * Math.sin(angle))).add(0, -down * Math.cos(angle), 0);
        return LevelRenderer.getLightColor(level, BlockPos.containing(p));
    }

    private void draw(PoseStack pose, VertexConsumer consumer, ResourceLocation name, int light) {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(name);
        models.renderModel(pose.last(), consumer, null, model, 1, 1, 1, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
    }

    /** The blade swings well outside its own block. */
    @Override
    public boolean shouldRenderOffScreen(PendulumBladeBlockEntity blade) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
