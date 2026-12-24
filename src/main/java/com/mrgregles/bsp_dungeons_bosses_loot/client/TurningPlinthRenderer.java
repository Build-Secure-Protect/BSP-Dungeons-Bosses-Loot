package com.mrgregles.bsp_dungeons_bosses_loot.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlock.Light;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlock.Top;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlockEntity;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Turning Plinth's turning parts (look A, the drum plinth, D268, D273, D274); the block's own model draws the foot,
 * the drum, its bands and flutes and the bronze index tooth. By the world's clock and what the server sent:
 * <ul>
 *   <li><b>the disc</b> in its bronze rim and <b>what stands on it</b> (the mirror in its yoke, the keeper statue, the
 *   socket, or the socket with the shard's crystals, drawn full bright), turned to the block's step and turning through
 *   the last turn in half a second, eased in and out;</li>
 *   <li><b>the eight step glyphs</b> round the disc's edge: carved dark, the one at the index lit teal while the puzzle
 *   works, gold once solved, violet on the shard's plinth, fading as it turns away (at half strength while turning);</li>
 *   <li><b>the beam</b> from the shard's plinth along the path the rule sent: a bright core in a faint halo, teal, gold
 *   once solved, drawn through everything and giving no light (D274).</li>
 * </ul>
 * A plinth no working puzzle uses (dim) shows its glyphs dark and no beam. The models are drawn at rest (step 0, the
 * front to the south) and turned here.
 */
public class TurningPlinthRenderer implements BlockEntityRenderer<TurningPlinthBlockEntity> {
    /** The beam's height over the plinth's floor: the mirror's middle, as the rule traces it. */
    public static final float BEAM_Y = (float) TurningPlinthBlock.BEAM_Y;

    private static final float[] TEAL = rgb(0x19D3B0), GOLD = rgb(0xFFD23A), VIOLET = rgb(0xB58CFF), CARVED = rgb(0x4A4450),
            CORE_TEAL = rgb(0x7FF0D8), CORE_GOLD = rgb(0xFFE9A0);

    public static final ResourceLocation MIRROR = model("turning_plinth/mirror");
    public static final ResourceLocation SHARD_CRYSTAL = model("turning_plinth/shard_crystal");
    public static final ResourceLocation BEAM_CORE = model("turning_plinth/beam_core");
    public static final ResourceLocation BEAM_HALO = model("turning_plinth/beam_halo");
    private static final String[] STONES = {"temple", "blackstone", "basalt", "end_stone"};

    private final ModelBlockRenderer models;

    public TurningPlinthRenderer(BlockEntityRendererProvider.Context context) {
        this.models = context.getBlockRenderDispatcher().getModelRenderer();
    }

    private static ResourceLocation model(String name) {
        return new ResourceLocation(BspDungeonsBossesLoot.MODID, "block/" + name);
    }

    private static String stone(MarkedTileBlock.Stone s) {
        return s.name().toLowerCase(Locale.ROOT);
    }

    public static ResourceLocation disc(String stone) {
        return model("turning_plinth/" + stone + "_disc");
    }

    public static ResourceLocation statue(String stone) {
        return model("turning_plinth/" + stone + "_statue");
    }

    public static ResourceLocation socket(String stone) {
        return model("turning_plinth/" + stone + "_socket");
    }

    public static ResourceLocation stepGlyph(int k) {
        return model("turning_plinth/step_glyph_" + k);
    }

    /** Every model this draws, for ClientSetup to load. */
    public static List<ResourceLocation> extraModels() {
        List<ResourceLocation> out = new ArrayList<>();
        for (String s : STONES) {
            out.add(disc(s));
            out.add(statue(s));
            out.add(socket(s));
        }
        for (int k = 0; k < TurningPlinthBlock.STEPS; k++) out.add(stepGlyph(k));
        out.add(MIRROR);
        out.add(SHARD_CRYSTAL);
        out.add(BEAM_CORE);
        out.add(BEAM_HALO);
        return out;
    }

    @Override
    public void render(TurningPlinthBlockEntity plinth, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = plinth.getLevel();
        BlockState state = plinth.getBlockState();
        if (level == null || !(state.getBlock() instanceof TurningPlinthBlock block)) return;
        float time = level.getGameTime() + partialTick;
        float angle = plinth.angleAt(time);
        boolean moving = plinth.turning(level.getGameTime());
        String stone = stone(block.stone());
        Top top = state.getValue(TurningPlinthBlock.TOP);
        Light shows = state.getValue(TurningPlinthBlock.LIGHT);
        VertexConsumer solid = buffers.getBuffer(RenderType.cutout());
        VertexConsumer glow = buffers.getBuffer(RenderType.eyes(InventoryMenu.BLOCK_ATLAS));

        pose.pushPose();
        turnAboutMiddle(pose, angle * 45F);
        draw(pose, solid, disc(stone), 1, 1, 1, light);
        switch (top) {
            case MIRROR -> draw(pose, solid, MIRROR, 1, 1, 1, light);
            case STATUE -> draw(pose, solid, statue(stone), 1, 1, 1, light);
            case SOCKET -> draw(pose, solid, socket(stone), 1, 1, 1, light);
            case SHARD -> {
                draw(pose, solid, socket(stone), 1, 1, 1, light);
                draw(pose, solid, SHARD_CRYSTAL, 1, 1, 1, LightTexture.FULL_BRIGHT);
            }
        }
        // the step glyphs: glyph k stands k eighths clockwise from the front; the one at the index (the front) lights
        float[] colour = shows == Light.DIM ? null : top == Top.SHARD ? VIOLET : shows == Light.SOLVED ? GOLD : TEAL;
        for (int k = 0; k < TurningPlinthBlock.STEPS; k++) {
            pose.pushPose();
            turnAboutMiddle(pose, k * 45F);
            float at = Mth.cos((k + angle) * Mth.PI / 4F);
            float lit = colour == null ? 0 : Mth.clamp((at - 0.9F) / 0.1F, 0, 1) * (moving ? 0.45F : 1F);
            if (lit > 0.02F) {
                float k2 = 0.85F + 0.15F * Mth.sin(time * 0.12F);
                draw(pose, glow, stepGlyph(k), colour[0] * lit * k2, colour[1] * lit * k2, colour[2] * lit * k2, LightTexture.FULL_BRIGHT);
            } else {
                draw(pose, solid, stepGlyph(k), CARVED[0], CARVED[1], CARVED[2], light);
            }
            pose.popPose();
        }
        pose.popPose();

        int[] beam = plinth.beam();
        if (top == Top.SHARD && beam.length >= 4) {
            boolean gold = shows == Light.SOLVED;
            float[] core = gold ? CORE_GOLD : CORE_TEAL, halo = gold ? GOLD : TEAL;
            float pulse = 0.85F + 0.15F * Mth.sin(time * 0.25F);
            for (int i = 0; i + 3 < beam.length; i += 2) {
                float x0 = 0.5F + beam[i] / 2F, z0 = 0.5F + beam[i + 1] / 2F, x1 = 0.5F + beam[i + 2] / 2F, z1 = 0.5F + beam[i + 3] / 2F;
                float dx = x1 - x0, dz = z1 - z0, len = Mth.sqrt(dx * dx + dz * dz);
                if (len < 0.01F) continue;
                pose.pushPose();
                pose.translate(x0, BEAM_Y, z0);
                pose.mulPose(Axis.YP.rotation((float) Math.atan2(dx, dz)));
                pose.scale(1, 1, len);
                pose.translate(-0.5F, -0.5F, 0);
                draw(pose, glow, BEAM_CORE, core[0] * pulse, core[1] * pulse, core[2] * pulse, LightTexture.FULL_BRIGHT);
                draw(pose, glow, BEAM_HALO, halo[0] * 0.35F, halo[1] * 0.35F, halo[2] * 0.35F, LightTexture.FULL_BRIGHT);
                pose.popPose();
            }
        }
    }

    /** Turns the pose {@code degrees} clockwise seen from above, about the block's middle. */
    private static void turnAboutMiddle(PoseStack pose, float degrees) {
        if (degrees == 0) return;
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-degrees));
        pose.translate(-0.5F, 0, -0.5F);
    }

    private static float[] rgb(int c) {
        return new float[]{(c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F};
    }

    private void draw(PoseStack pose, VertexConsumer consumer, ResourceLocation name, float r, float g, float b, int light) {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(name);
        models.renderModel(pose.last(), consumer, null, model, r, g, b, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
    }

    /** The beam runs past the plinth's own block. */
    @Override
    public boolean shouldRenderOffScreen(TurningPlinthBlockEntity plinth) {
        return plinth.getBlockState().getBlock() instanceof TurningPlinthBlock && plinth.getBlockState().getValue(TurningPlinthBlock.TOP) == Top.SHARD;
    }

    @Override
    public int getViewDistance() {
        return 64;
    }
}
