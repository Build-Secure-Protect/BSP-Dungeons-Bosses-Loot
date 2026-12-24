package com.mrgregles.bsp_dungeons_bosses_loot.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.BossAltarBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.BossAltarBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.block.BossAltarBlockEntity.Shows;
import net.minecraft.client.Minecraft;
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

/**
 * The Boss Altar's moving and glowing parts (look A, the keepers' table, D203), drawn from the front middle block; the
 * six blocks' own models draw the stone, the bronze and the coals. By the world's clock and what the server sent:
 * <ul>
 *   <li><b>the seal</b>, only when the copy's Legendary chest stands on the step (D208): three bands of violet glyphs
 *   turning round the chest, each tilted its own way and turning its own speed. When the seal opens (2 s) they widen and
 *   fade, toward gold for a solved puzzle and teal for a slain boss; at the boss's return they come back (1.5 s). A
 *   refused hand on the chest flashes them red for a second;</li>
 *   <li><b>the frieze's eight glyphs</b>: dark carvings while the keeper is awake; lit one by one in the ember's orange
 *   toward the boss's return while it is slain (the count the server sends); all gold while the puzzle stands
 *   solved, lighting from the left as the seal opens;</li>
 *   <li><b>the coals' glow</b> while the ember burns (the block state {@code lit}), flickering; the flames and smoke are
 *   the block's own particles.</li>
 * </ul>
 * An altar of an arena copy or of no copy shows none of it. The models are drawn for an altar facing north and turned.
 */
public class BossAltarRenderer implements BlockEntityRenderer<BossAltarBlockEntity> {
    /** The three bands: height over the floor, tilt (radians about the altar's width) and turn speed (radians a second), as the mock-up. */
    private static final float[] BAND_Y = {0.40F, 0.62F, 0.84F};
    private static final float[] BAND_TILT = {0.25F, -0.2F, 0.3F};
    private static final float[] BAND_SPEED = {0.6F, -0.85F, 1.1F};

    private static final float[] VIOLET = rgb(0xB58CFF), TEAL = rgb(0x19D3B0), GOLD = rgb(0xFFD23A), RED = rgb(0xFF6B5C),
            EMBER = rgb(0xFF6A3A), CARVED = rgb(0x4A4450);

    public static final ResourceLocation COALS_GLOW = model("boss_altar/coals_glow");
    public static final ResourceLocation SEAL_BAND = model("boss_altar/seal_band");

    private final ModelBlockRenderer models;

    public BossAltarRenderer(BlockEntityRendererProvider.Context context) {
        this.models = context.getBlockRenderDispatcher().getModelRenderer();
    }

    private static ResourceLocation model(String name) {
        return new ResourceLocation(BspDungeonsBossesLoot.MODID, "block/" + name);
    }

    public static ResourceLocation frieze(int i) {
        return model("boss_altar/frieze_" + i);
    }

    /** Every model this draws, for ClientSetup to load. */
    public static List<ResourceLocation> extraModels() {
        List<ResourceLocation> out = new ArrayList<>();
        for (int i = 0; i < BossAltarBlockEntity.GLYPHS; i++) out.add(frieze(i));
        out.add(COALS_GLOW);
        out.add(SEAL_BAND);
        return out;
    }

    @Override
    public void render(BossAltarBlockEntity altar, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = altar.getLevel();
        BlockState state = altar.getBlockState();
        if (level == null || !(state.getBlock() instanceof BossAltarBlock)) return;
        float time = level.getGameTime() + partialTick;
        Shows shows = altar.shows();
        float since = time - altar.changedAt();
        VertexConsumer solid = buffers.getBuffer(RenderType.cutout());
        VertexConsumer glow = buffers.getBuffer(RenderType.eyes(InventoryMenu.BLOCK_ATLAS));

        pose.pushPose();
        turn(pose, state.getValue(BossAltarBlock.FACING));

        // the frieze: how many glyphs stand lit, and in what colour
        int lit;
        float[] litColour;
        switch (shows) {
            case SLAIN -> {
                lit = altar.glyphs();
                litColour = EMBER;
            }
            case SOLVED -> {
                lit = since >= BossAltarBlockEntity.OPEN_TICKS ? BossAltarBlockEntity.GLYPHS
                        : Mth.clamp((int) (since / BossAltarBlockEntity.OPEN_TICKS * BossAltarBlockEntity.GLYPHS), 0, BossAltarBlockEntity.GLYPHS);
                litColour = GOLD;
            }
            default -> {
                lit = 0;
                litColour = EMBER;
            }
        }
        for (int i = 0; i < BossAltarBlockEntity.GLYPHS; i++) {
            if (i < lit) {
                float k = 0.85F + 0.15F * Mth.sin(time * 0.15F + i);
                draw(pose, glow, frieze(i), litColour[0] * k, litColour[1] * k, litColour[2] * k, LightTexture.FULL_BRIGHT);
            } else {
                draw(pose, solid, frieze(i), CARVED[0], CARVED[1], CARVED[2], light);
            }
        }

        // the coals while the ember burns
        if (state.getValue(BossAltarBlock.LIT)) {
            float k = 0.75F + 0.25F * Mth.sin(time * 0.6F) * Mth.sin(time * 0.23F + 1.0F);
            draw(pose, glow, COALS_GLOW, EMBER[0] * k, EMBER[1] * k, EMBER[2] * k, LightTexture.FULL_BRIGHT);
        }

        // the seal round the chest on the step
        float strength = sealStrength(shows, since);
        if (altar.chestOnStep() && strength > 0.01F) {
            float[] colour = sealColour(shows, strength);
            float refused = time - altar.refusedAt();
            if (refused >= 0 && refused < BossAltarBlockEntity.REFUSE_TICKS) colour = mix(colour, RED, 1 - refused / BossAltarBlockEntity.REFUSE_TICKS);
            float scale = 0.7F + 0.3F * strength;
            for (int i = 0; i < BAND_Y.length; i++) {
                pose.pushPose();
                pose.translate(0.5F, BAND_Y[i], -0.5F);
                pose.mulPose(Axis.XP.rotation(BAND_TILT[i]));
                pose.mulPose(Axis.YP.rotation(time / 20F * BAND_SPEED[i]));
                pose.scale(scale, scale, scale);
                pose.translate(-0.5F, -0.5F, -0.5F);
                draw(pose, glow, SEAL_BAND, colour[0] * strength, colour[1] * strength, colour[2] * strength, LightTexture.FULL_BRIGHT);
                pose.popPose();
            }
        }
        pose.popPose();
    }

    /** How strongly the seal shows: whole while it holds, fading as it opens (2 s), growing back as it closes (1.5 s). */
    private static float sealStrength(Shows shows, float since) {
        return switch (shows) {
            case AWAKE -> Mth.clamp(since / BossAltarBlockEntity.CLOSE_TICKS, 0, 1);
            case SOLVED, SLAIN -> 1 - Mth.clamp(since / BossAltarBlockEntity.OPEN_TICKS, 0, 1);
            default -> 0;
        };
    }

    /** Violet while it holds, toward gold (puzzle) or teal (boss slain) as it opens. */
    private static float[] sealColour(Shows shows, float strength) {
        return switch (shows) {
            case SOLVED -> mix(VIOLET, GOLD, Mth.clamp((1 - strength) * 2, 0, 1));
            case SLAIN -> mix(VIOLET, TEAL, Mth.clamp((1 - strength) * 2, 0, 1));
            default -> VIOLET;
        };
    }

    /** The models face north: turned about the block's middle as the blockstate turns the altar. */
    private static void turn(PoseStack pose, Direction facing) {
        int y = ((facing.get2DDataValue() + 2) & 3) * 90;
        if (y == 0) return;
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-y));
        pose.translate(-0.5F, 0, -0.5F);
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
    public boolean shouldRenderOffScreen(BossAltarBlockEntity altar) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
