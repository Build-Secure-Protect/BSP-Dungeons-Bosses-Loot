package com.mrgregles.bsp_dungeons_bosses_loot.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Puzzle Lever's handle (look A, the socket lever, D269, D275): the bronze haft with its two collars and the carved
 * stone knob, leaning to its notch (left, upright for both, right) and swung through each throw in 0.3 s, eased in and
 * out. The block's own model draws the plate, the slot, the rails, the pip cups and the lit pip. The haft is drawn as a
 * floor lever facing south and turned as the blockstate turns the plate (about x for the wall or ceiling, then about y).
 */
public class PuzzleLeverRenderer implements BlockEntityRenderer<PuzzleLeverBlockEntity> {
    /** How far the handle leans at left or right, in radians (the mock-up's 0.6). */
    public static final float LEAN = 0.6F;
    /** The haft's pivot in the slot, in blocks, as a floor lever facing south (tools/gen_new_block_assets.py, LEVER_PIVOT). */
    private static final float PIVOT_Y = 0.06F, PIVOT_Z = 0.46F;
    private static final String[] STONES = {"temple", "blackstone", "basalt", "end_stone"};

    private final ModelBlockRenderer models;

    public PuzzleLeverRenderer(BlockEntityRendererProvider.Context context) {
        this.models = context.getBlockRenderDispatcher().getModelRenderer();
    }

    public static ResourceLocation haft(String stone) {
        return new ResourceLocation(BspDungeonsBossesLoot.MODID, "block/puzzle_lever/" + stone + "_haft");
    }

    /** Every model this draws, for ClientSetup to load. */
    public static List<ResourceLocation> extraModels() {
        List<ResourceLocation> out = new ArrayList<>();
        for (String s : STONES) out.add(haft(s));
        return out;
    }

    @Override
    public void render(PuzzleLeverBlockEntity lever, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = lever.getLevel();
        BlockState state = lever.getBlockState();
        if (level == null || !(state.getBlock() instanceof PuzzleLeverBlock block)) return;
        float lean = lever.leanAt(level.getGameTime() + partialTick);
        String stone = block.stone().name().toLowerCase(Locale.ROOT);
        pose.pushPose();
        pose.translate(0.5F, 0.5F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-PuzzleLeverBlock.yTurn(state.getValue(PuzzleLeverBlock.FACE), state.getValue(PuzzleLeverBlock.FACING))));
        pose.mulPose(Axis.XP.rotationDegrees(-PuzzleLeverBlock.xTurn(state.getValue(PuzzleLeverBlock.FACE))));
        pose.translate(-0.5F, -0.5F, -0.5F);
        // the lean: left (-1) tips the knob toward the plate's left (west, seen from the front), right toward the east
        pose.translate(0.5F, PIVOT_Y, PIVOT_Z);
        pose.mulPose(Axis.ZP.rotation(-lean * LEAN));
        pose.translate(-0.5F, -PIVOT_Y, -PIVOT_Z);
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(haft(stone));
        models.renderModel(pose.last(), buffers.getBuffer(RenderType.cutout()), null, model, 1, 1, 1, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
        pose.popPose();
    }

    @Override
    public int getViewDistance() {
        return 64;
    }
}
