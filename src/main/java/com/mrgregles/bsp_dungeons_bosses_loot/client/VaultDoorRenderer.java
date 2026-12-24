package com.mrgregles.bsp_dungeons_bosses_loot.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.VaultDoorBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.VaultDoorBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.block.VaultDoorBlockEntity.Phase;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Sealed Vault Door's moving parts (look A, the ringed seal, D202), drawn from the doorway's middle block; the nine
 * blocks' own models draw only the frame. By the world's clock and the phase the server sent:
 * <ul>
 *   <li><b>opening</b> (3 s): the three glyph rings turn into line one after another as their marks go from violet to
 *   teal (gold when the puzzle opened it; violet still when a hand opened it from inside), the seal draws back into the
 *   stone and is gone, then the two leaves swing in;</li>
 *   <li><b>open</b>: the leaves stand swung into the vault;</li>
 *   <li><b>shutting</b> (2 s): the leaves swing home, the seal comes forward and the rings turn out of line;</li>
 *   <li>a refused hand flashes the marks red for a second.</li>
 * </ul>
 * The lintel's three glyphs glow with the seal's colour. The models are drawn for a door facing north and turned.
 */
public class VaultDoorRenderer implements BlockEntityRenderer<VaultDoorBlockEntity> {
    /** The rings' turn out of line while sealed (the mock-up's OFF), outer to inner, in radians. */
    private static final float[] RING_OFF = {2.1F, -1.4F, 0.9F};
    /** The seal's middle in the master block, in blocks: tools/gen_new_block_assets.py, SEAL_MIDDLE. */
    private static final float SEAL_X = 0.5F, SEAL_Y = 0.55F, SEAL_Z = 0.76F;
    /** How far the seal draws back into the stone. */
    private static final float SEAL_BACK = 0.42F;
    /** The leaves' hinges, from the master's middle across the doorway: tools/gen_new_block_assets.py, DOOR_HINGE. */
    private static final float HINGE = 1.36F;
    /** How far the leaves swing in, in radians (about 83 degrees). */
    private static final float SWING = 1.45F;
    /** How the shutting is drawn: the leaves home in the first 28 ticks, the rings out of line from tick 24. */
    private static final float LEAVES_HOME = 28, RINGS_FROM = 24;

    private static final float[] VIOLET = rgb(0xB58CFF), TEAL = rgb(0x19D3B0), GOLD = rgb(0xFFD23A), RED = rgb(0xFF6B5C);

    public static final ResourceLocation LINTEL_GLYPHS = model("vault_door/lintel_glyphs");

    private final ModelBlockRenderer models;

    public VaultDoorRenderer(BlockEntityRendererProvider.Context context) {
        this.models = context.getBlockRenderDispatcher().getModelRenderer();
    }

    private static ResourceLocation model(String name) {
        return new ResourceLocation(BspDungeonsBossesLoot.MODID, "block/" + name);
    }

    private static String stoneName(MarkedTileBlock.Stone stone) {
        return stone.name().toLowerCase(Locale.ROOT);
    }

    public static ResourceLocation leaf(MarkedTileBlock.Stone stone, boolean left) {
        return model("vault_door/" + stoneName(stone) + "_leaf_" + (left ? "left" : "right"));
    }

    public static ResourceLocation disc(MarkedTileBlock.Stone stone) {
        return model("vault_door/" + stoneName(stone) + "_seal_disc");
    }

    public static ResourceLocation ring(int i) {
        return model("vault_door/ring_" + i);
    }

    public static ResourceLocation marks(int i) {
        return model("vault_door/ring_" + i + "_marks");
    }

    /** Every model this draws, for ClientSetup to load. */
    public static List<ResourceLocation> extraModels() {
        List<ResourceLocation> out = new ArrayList<>();
        for (MarkedTileBlock.Stone stone : MarkedTileBlock.Stone.values()) {
            out.add(leaf(stone, true));
            out.add(leaf(stone, false));
            out.add(disc(stone));
        }
        for (int i = 0; i < RING_OFF.length; i++) {
            out.add(ring(i));
            out.add(marks(i));
        }
        out.add(LINTEL_GLYPHS);
        return out;
    }

    @Override
    public void render(VaultDoorBlockEntity door, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = door.getLevel();
        BlockState state = door.getBlockState();
        if (level == null || !(state.getBlock() instanceof VaultDoorBlock block)) return;
        float time = level.getGameTime() + partialTick;
        Phase phase = door.told() ? door.phase() : state.getValue(VaultDoorBlock.OPEN) ? Phase.OPEN : Phase.SHUT;
        float t = time - door.phaseStart();
        // u: how far the seal has opened (rings in line, glyphs lit); o: how far the leaves have swung
        float u, o;
        switch (phase) {
            case OPENING -> {
                u = clamp(t / VaultDoorBlockEntity.SEAL_TICKS);
                o = clamp((t - VaultDoorBlockEntity.SEAL_TICKS) / (VaultDoorBlockEntity.OPEN_TICKS - VaultDoorBlockEntity.SEAL_TICKS));
            }
            case OPEN -> {
                u = 1;
                o = 1;
            }
            case CLOSING -> {
                o = 1 - clamp(t / LEAVES_HOME);
                u = 1 - clamp((t - RINGS_FROM) / (VaultDoorBlockEntity.SHUT_TICKS - RINGS_FROM));
            }
            default -> {
                u = 0;
                o = 0;
            }
        }
        float[] colour = glyphColour(door, phase, u, time);
        int here = LevelRenderer.getLightColor(level, door.getBlockPos());
        MarkedTileBlock.Stone stone = block.stone();
        VertexConsumer solid = buffers.getBuffer(RenderType.cutout());
        VertexConsumer glow = buffers.getBuffer(RenderType.eyes(InventoryMenu.BLOCK_ATLAS));

        pose.pushPose();
        turn(pose, state.getValue(VaultDoorBlock.FACING));
        // the leaves, each about its hinge: the left (west) leaf's free edge swings north, into the vault
        float swing = SWING * smooth(o, 0.3F, 1);
        for (int s : new int[]{1, -1}) {
            float hingeX = 0.5F - s * HINGE;
            pose.pushPose();
            pose.translate(hingeX, 0, 0.5F);
            pose.mulPose(Axis.YP.rotation(s * swing));
            pose.translate(-hingeX, 0, -0.5F);
            draw(pose, solid, leaf(stone, s > 0), 1, 1, 1, here);
            pose.popPose();
        }
        // the seal, until it has drawn back into the stone
        float back = smooth(o, 0, 0.35F);
        if (back < 0.98F) {
            pose.pushPose();
            pose.translate(SEAL_X, SEAL_Y, SEAL_Z - SEAL_BACK * back);
            pose.pushPose();
            pose.translate(-0.5F, -0.5F, -0.5F);
            draw(pose, solid, disc(stone), 1, 1, 1, here);
            pose.popPose();
            for (int i = 0; i < RING_OFF.length; i++) {
                pose.pushPose();
                pose.mulPose(Axis.ZP.rotation(RING_OFF[i] * (1 - smooth(u, i * 0.15F, 0.7F + i * 0.1F))));
                pose.translate(-0.5F, -0.5F, -0.5F);
                draw(pose, solid, ring(i), 1, 1, 1, here);
                draw(pose, glow, marks(i), colour[0], colour[1], colour[2], LightTexture.FULL_BRIGHT);
                pose.popPose();
            }
            pose.popPose();
        }
        // the lintel's glyphs, two blocks up
        pose.pushPose();
        pose.translate(0, 2, 0);
        draw(pose, glow, LINTEL_GLYPHS, colour[0] * 0.8F, colour[1] * 0.8F, colour[2] * 0.8F, LightTexture.FULL_BRIGHT);
        pose.popPose();
        pose.popPose();
    }

    /** Violet while sealed, toward teal or gold as the seal opens (violet still if a hand opened it), red for a refused hand. */
    private static float[] glyphColour(VaultDoorBlockEntity door, Phase phase, float u, float time) {
        int c = door.told() ? door.colour() : (phase == Phase.OPEN ? VaultDoorBlockEntity.TEAL : VaultDoorBlockEntity.VIOLET);
        float[] open = c == VaultDoorBlockEntity.GOLD ? GOLD : c == VaultDoorBlockEntity.TEAL ? TEAL : VIOLET;
        float[] out = mix(VIOLET, open, u);
        float since = time - door.refusedAt();
        if (since >= 0 && since < VaultDoorBlockEntity.REFUSE_TICKS) out = mix(out, RED, 1 - since / VaultDoorBlockEntity.REFUSE_TICKS);
        return out;
    }

    /** The models face north: turned about the block's middle as the blockstate turns the frame. */
    private static void turn(PoseStack pose, Direction facing) {
        int y = ((facing.get2DDataValue() + 2) & 3) * 90;
        if (y == 0) return;
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-y));
        pose.translate(-0.5F, 0, -0.5F);
    }

    private static float clamp(float v) {
        return Mth.clamp(v, 0, 1);
    }

    private static float smooth(float v, float a, float b) {
        float k = clamp((v - a) / (b - a));
        return k * k * (3 - 2 * k);
    }

    private static float[] rgb(int c) {
        return new float[]{(c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F};
    }

    private static float[] mix(float[] a, float[] b, float k) {
        return new float[]{Mth.lerp(k, a[0], b[0]), Mth.lerp(k, a[1], b[1]), Mth.lerp(k, a[2], b[2])};
    }

    private void draw(PoseStack pose, VertexConsumer consumer, ResourceLocation name, float r, float g, float b, int light) {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(name);
        models.renderModel(pose.last(), consumer, null, model, r, g, b, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
    }

    @Override
    public boolean shouldRenderOffScreen(VaultDoorBlockEntity door) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
