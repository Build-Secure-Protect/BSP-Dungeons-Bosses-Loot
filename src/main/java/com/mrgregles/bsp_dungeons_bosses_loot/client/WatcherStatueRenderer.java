package com.mrgregles.bsp_dungeons_bosses_loot.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.WatcherStatueBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.WatcherStatueBlockEntity;
import net.minecraft.client.Camera;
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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The Watcher Statue's moving parts (the owl sentinel, D108). The perch, body and wings are the baked block model; this
 * draws the rest from the block entity's client state, with no packet of its own:
 * <ul>
 *   <li>the head (brows, ear tufts, beak, the lens in its bronze rim), swivelled toward whom the statue follows and
 *   tilted to and fro while it watches;</li>
 *   <li>the iris ring, turning about the lens's axis, faster while it watches;</li>
 *   <li>the red pupil, and its glow laid over it with additive light, flaring while it watches;</li>
 *   <li>the red line of sight from the lens to the watched player's eyes.</li>
 * </ul>
 * The models are tools/gen_trap_assets.py's, registered as extra models (ClientSetup).
 */
public class WatcherStatueRenderer implements BlockEntityRenderer<WatcherStatueBlockEntity> {
    public static final ResourceLocation HEAD = model("watcher_statue_head");
    public static final ResourceLocation IRIS = model("watcher_statue_iris");
    public static final ResourceLocation PUPIL = model("watcher_statue_pupil");
    public static final ResourceLocation FLARE = model("watcher_statue_flare");

    /** The neck the head turns about and the lens's middle, in blocks (tools/gen_trap_assets.py: OWL_NECK_Y, OWL_LENS). */
    private static final float NECK_Y = 21.5F / 16, LENS_Y = 25F / 16, LENS_Z = 3F / 16;
    private static final float BEAM_HALF_WIDTH = 0.025F;

    private final ModelBlockRenderer models;

    public WatcherStatueRenderer(BlockEntityRendererProvider.Context context) {
        this.models = context.getBlockRenderDispatcher().getModelRenderer();
    }

    private static ResourceLocation model(String name) {
        return new ResourceLocation(BspDungeonsBossesLoot.MODID, "block/" + name);
    }

    /** The yaw that turns a model whose front faces north to face {@code facing}. */
    static float facingYaw(Direction facing) {
        return (float) WatcherStatueBlockEntity.yawOf(facing.getStepX(), facing.getStepZ());
    }

    @Override
    public void render(WatcherStatueBlockEntity statue, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = statue.getLevel();
        BlockState state = statue.getBlockState();
        if (level == null || !(state.getBlock() instanceof WatcherStatueBlock) || !WatcherStatueBlock.isLower(state)) return;
        boolean armed = TrapBlock.isArmed(state);
        Direction facing = state.getValue(WatcherStatueBlock.FACING);
        BlockPos pos = statue.getBlockPos();
        int headLight = LevelRenderer.getLightColor(level, pos.above());
        float time = level.getGameTime() + partialTick;
        float yaw = Mth.lerp(partialTick, statue.headYawO, statue.headYaw);
        float pitch = Mth.lerp(partialTick, statue.headPitchO, statue.headPitch);
        float watch = Mth.lerp(partialTick, statue.watchO, statue.watch);
        float iris = Mth.lerp(partialTick, statue.irisO, statue.iris);
        float roll = 0.2F * watch * Mth.sin(time * 0.065F);

        // the head's place: about the neck, after the statue's own facing
        Matrix4f head = new Matrix4f().translate(0.5F, 0, 0.5F).rotateY(facingYaw(facing))
                .translate(0, NECK_Y, 0).rotateY(yaw).rotateX(pitch).rotateZ(roll).translate(-0.5F, -NECK_Y, -0.5F);

        pose.pushPose();
        pose.mulPoseMatrix(head);
        VertexConsumer solid = buffers.getBuffer(RenderType.cutout());
        draw(pose, solid, HEAD, 1, 1, 1, headLight, overlay);
        pose.pushPose();
        pose.translate(0.5F, LENS_Y, 0);
        pose.mulPose(Axis.ZP.rotation(iris));
        pose.translate(-0.5F, -LENS_Y, 0);
        draw(pose, solid, IRIS, 1, 1, 1, headLight, overlay);
        pose.popPose();
        float pupil = armed ? 0.75F + 0.25F * watch : 0.45F;
        draw(pose, solid, PUPIL, pupil, pupil, pupil, LightTexture.FULL_BRIGHT, overlay);
        float glow = armed ? 0.25F + 0.75F * watch * (0.85F + 0.15F * Mth.sin(time * 0.9F)) : 0.08F;
        draw(pose, buffers.getBuffer(RenderType.eyes(InventoryMenu.BLOCK_ATLAS)), FLARE, glow, glow, glow, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        pose.popPose();

        if (armed && watch > 0.02F) beam(statue, level, pos, head, partialTick, watch, time, pose, buffers);
    }

    private void draw(PoseStack pose, VertexConsumer consumer, ResourceLocation name, float r, float g, float b, int light, int overlay) {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(name);
        models.renderModel(pose.last(), consumer, null, model, r, g, b, light, overlay, ModelData.EMPTY, null);
    }

    /** The red line of sight, from the lens to the watched player's eyes (to their chest when it is the camera's own player). */
    private static void beam(WatcherStatueBlockEntity statue, Level level, BlockPos pos, Matrix4f head, float partialTick, float watch, float time,
                             PoseStack pose, MultiBufferSource buffers) {
        int id = statue.shownWatchedEntityId();
        Entity watched = id >= 0 ? level.getEntity(id) : null;
        if (watched == null) return;
        Vector3f from = head.transformPosition(new Vector3f(0.5F, LENS_Y, LENS_Z - 0.04F));
        Vec3 eye = watched.getEyePosition(partialTick);
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        if (camera.getEntity() == watched && !camera.isDetached()) eye = eye.subtract(0, 0.6, 0);
        Vector3f to = new Vector3f((float) (eye.x - pos.getX()), (float) (eye.y - pos.getY()), (float) (eye.z - pos.getZ()));
        Vector3f along = new Vector3f(to).sub(from);
        if (along.lengthSquared() < 1.0E-4F) return;
        Vector3f side = new Vector3f(along).cross(0, 1, 0);
        if (side.lengthSquared() < 1.0E-6F) side.set(1, 0, 0);
        side.normalize(BEAM_HALF_WIDTH);
        Vector3f up = new Vector3f(along).cross(side).normalize(BEAM_HALF_WIDTH);
        int alpha = Mth.clamp((int) (150 * watch * (0.8F + 0.2F * Mth.sin(time * 0.5F))), 0, 255);
        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
        Matrix4f m = pose.last().pose();
        quad(vc, m, from, to, side, alpha);
        quad(vc, m, from, to, up, alpha);
    }

    /** A flat strip from {@code a} to {@code b}, {@code w} wide each way, drawn on both sides. */
    private static void quad(VertexConsumer vc, Matrix4f m, Vector3f a, Vector3f b, Vector3f w, int alpha) {
        float[][] corners = {
                {a.x - w.x, a.y - w.y, a.z - w.z}, {a.x + w.x, a.y + w.y, a.z + w.z},
                {b.x + w.x, b.y + w.y, b.z + w.z}, {b.x - w.x, b.y - w.y, b.z - w.z}};
        for (int i = 0; i < 4; i++) vc.vertex(m, corners[i][0], corners[i][1], corners[i][2]).color(255, 40, 30, alpha).endVertex();
        for (int i = 3; i >= 0; i--) vc.vertex(m, corners[i][0], corners[i][1], corners[i][2]).color(255, 40, 30, alpha).endVertex();
    }

    @Override
    public boolean shouldRenderOffScreen(WatcherStatueBlockEntity statue) {
        return true;
    }

    /** Far enough that the head is not seen missing from the statue across a hall. */
    @Override
    public int getViewDistance() {
        return 96;
    }
}
