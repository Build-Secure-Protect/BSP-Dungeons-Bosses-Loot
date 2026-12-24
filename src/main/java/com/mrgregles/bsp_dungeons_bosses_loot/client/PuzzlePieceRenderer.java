package com.mrgregles.bsp_dungeons_bosses_loot.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlock.Kind;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlockEntity;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Locale;

/**
 * The Puzzle Piece, drawn whole (look A, carved stone, D270, D280): the block's own model gives only its particles.
 * <ul>
 *   <li><b>the body</b> by kind and stone: a weight (its height and bronze pips by its weight, a lifting ring on top), the
 *   shard in its carved cradle (the crystals full bright), the dark tablet of a cut stone, the bronze ingot of a cast
 *   piece, the stone plate of a mould plate in its bronze frame;</li>
 *   <li><b>the marks</b> that roll per copy, from the block entity: a cut stone's raised cells (4 by 4), a mould plate's
 *   holes (5 by 5), a cast piece's cut glyph;</li>
 *   <li><b>the lift</b>: raised 0.3 of a block in 0.2 s over a teal halo on its spot, and set down the same way;</li>
 *   <li><b>the move</b>: an arc of 0.6 s from the spot it left, rising 0.6 of a block, glowing as it flies;</li>
 *   <li><b>the turn</b> (a quarter, eased over 0.3 s) and <b>the turn-over</b> (half a turn about its long middle line);</li>
 *   <li><b>a cut stone's first cell</b> (D421), a shade lighter, as one faces the wall of the socket it is cut for;</li>
 *   <li><b>a cut stone set in a socket</b> (D419, look A): once its arc ends, drawn at full size against its wall, a carved
 *   block face over each tile it fills from its first cell (its own block), with a thin line of the tiles' light round
 *   its outline (gold when the tile behind it is solved).</li>
 * </ul>
 */
public class PuzzlePieceRenderer implements BlockEntityRenderer<PuzzlePieceBlockEntity> {
    /** How high the arc rises over the straight line between the two spots, in blocks. */
    public static final float ARC = 0.6F;
    /** A cut stone's cell pitch and a mould plate's hole pitch, in blocks (tools/gen_new_block_assets.py, PIECE_CELL and PIECE_HOLE). */
    private static final float CELL = 0.17F, HOLE = 0.13F;
    /** The middle height a mould plate turns over about, in blocks (half its frame's height). */
    private static final float MOULD_MIDDLE = 0.04F;
    private static final String[] STONES = {"temple", "blackstone", "basalt", "end_stone"};

    private final ModelBlockRenderer models;

    public PuzzlePieceRenderer(BlockEntityRendererProvider.Context context) {
        this.models = context.getBlockRenderDispatcher().getModelRenderer();
    }

    private static ResourceLocation model(String name) {
        return new ResourceLocation(BspDungeonsBossesLoot.MODID, "block/puzzle_piece/" + name);
    }

    public static ResourceLocation weight(String stone, int weight) {
        return model(stone + "_weight_" + weight);
    }

    public static ResourceLocation body(String stone, Kind kind) {
        return switch (kind) {
            case SHARD -> model(stone + "_shard");
            case CUT -> model(stone + "_cut");
            case CAST -> model("cast");
            case MOULD -> model(stone + "_mould");
            case WEIGHT -> weight(stone, 1);
        };
    }

    public static ResourceLocation cell(String stone) {
        return model(stone + "_cell");
    }

    public static ResourceLocation firstCell(String stone) {
        return model(stone + "_cell_first");
    }

    /** One cell of a stone set in a socket with outline edges {@code edges} (1 left, 2 right, 4 up, 8 down). */
    public static ResourceLocation socketCell(String stone, int edges) {
        return model(stone + "_socket_cell_" + edges);
    }

    private static final String[] SIDES = {"left", "right", "up", "down"};

    public static ResourceLocation seam(boolean solved, int side) {
        return model("socket_seam_" + (solved ? "solved" : "lit") + "_" + SIDES[side]);
    }

    public static ResourceLocation glyph(int g) {
        return model("cast_glyph_" + g);
    }

    public static final ResourceLocation HOLE_MODEL = model("hole");
    public static final ResourceLocation HALO = model("halo");
    public static final ResourceLocation CRYSTAL = model("shard_crystal");

    /** Every model this draws, for ClientSetup to load. */
    public static List<ResourceLocation> extraModels() {
        List<ResourceLocation> out = new ArrayList<>();
        for (String s : STONES) {
            for (int w = PuzzlePieceBlock.MIN_WEIGHT; w <= PuzzlePieceBlock.MAX_WEIGHT; w++) out.add(weight(s, w));
            out.add(body(s, Kind.SHARD));
            out.add(body(s, Kind.CUT));
            out.add(body(s, Kind.MOULD));
            out.add(cell(s));
            out.add(firstCell(s));
            for (int e = 0; e < 16; e++) out.add(socketCell(s, e));
        }
        for (int side = 0; side < 4; side++) {
            out.add(seam(false, side));
            out.add(seam(true, side));
        }
        out.add(body("temple", Kind.CAST));
        for (int g = 0; g < 16; g++) out.add(glyph(g));
        out.add(HOLE_MODEL);
        out.add(HALO);
        out.add(CRYSTAL);
        return out;
    }

    @Override
    public void render(PuzzlePieceBlockEntity piece, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = piece.getLevel();
        BlockState state = piece.getBlockState();
        if (level == null || !(state.getBlock() instanceof PuzzlePieceBlock block)) return;
        float time = level.getGameTime() + partialTick;
        String stone = block.stone().name().toLowerCase(Locale.ROOT);
        Kind kind = state.getValue(PuzzlePieceBlock.KIND);
        VertexConsumer solid = buffers.getBuffer(RenderType.cutout());
        VertexConsumer glow = buffers.getBuffer(RenderType.eyes(InventoryMenu.BLOCK_ATLAS));

        float u = piece.arcAt(time), lift = piece.liftAt(time);
        Direction setIn = state.getValue(PuzzlePieceBlock.SOCKET).wall();
        if (kind == Kind.CUT && setIn != null && u >= 1) {
            socket(piece, stone, setIn, pose, solid, glow, light);
            return;
        }
        float x = 0, y = 0, z = 0;
        if (u < 1) {
            float e = u * u * (3 - 2 * u), back = 1 - e;
            x = piece.fromX() * back;
            y = piece.fromY() * back + ARC * Mth.sin(Mth.PI * u);
            z = piece.fromZ() * back;
            lift = Math.max(lift, Mth.sin(Mth.PI * u));
        }
        float raised = (float) PuzzlePieceBlock.LIFT_HEIGHT * lift;

        // the teal halo on the spot under a lifted piece (D278), at the piece's floor as it flies
        if (lift > 0.02F) {
            pose.pushPose();
            pose.translate(x, y, z);
            draw(pose, glow, HALO, 0.7F * lift, 0.7F * lift, 0.7F * lift, LightTexture.FULL_BRIGHT);
            pose.popPose();
        }

        pose.pushPose();
        pose.translate(x, y + raised, z);
        // the quarter turn, clockwise seen from above, about the block's middle
        float turn = piece.turnAt(time);
        if (turn != 0) {
            pose.translate(0.5F, 0, 0.5F);
            pose.mulPose(Axis.YP.rotationDegrees(-90F * turn));
            pose.translate(-0.5F, 0, -0.5F);
        }
        // the turn-over: half a turn about the plate's long middle line (west to east)
        float flip = kind == Kind.MOULD ? piece.flipAt(time) : 0;
        if (flip != 0) {
            pose.translate(0.5F, MOULD_MIDDLE, 0.5F);
            pose.mulPose(Axis.XP.rotationDegrees(180F * flip));
            pose.translate(-0.5F, -MOULD_MIDDLE, -0.5F);
        }
        // a lifted piece is lit by its own glow (light 4) at least, whatever the light where it hangs
        int bodyLight = lift > 0.02F ? LightTexture.pack(Math.max(LightTexture.block(light), PuzzlePieceBlock.LIFTED_LIGHT), LightTexture.sky(light)) : light;
        switch (kind) {
            case WEIGHT -> draw(pose, solid, weight(stone, piece.weight()), 1, 1, 1, bodyLight);
            case SHARD -> {
                draw(pose, solid, body(stone, kind), 1, 1, 1, bodyLight);
                draw(pose, solid, CRYSTAL, 1, 1, 1, LightTexture.FULL_BRIGHT);
            }
            case CUT -> {
                draw(pose, solid, body(stone, kind), 1, 1, 1, bodyLight);
                Direction wall = setIn != null ? setIn : piece.wall();
                int first = -1;
                if (wall != null) {
                    List<int[]> shown = PuzzlePieceBlock.socketCells(piece.cells(), state.getValue(PuzzlePieceBlock.TURN), wall);
                    if (!shown.isEmpty()) first = shown.get(0)[2];
                }
                cells(pose, solid, cell(stone), piece.cells() & ~(first < 0 ? 0 : 1 << first), 4, CELL, bodyLight);
                if (first >= 0) cells(pose, solid, firstCell(stone), 1 << first, 4, CELL, bodyLight);
            }
            case CAST -> {
                draw(pose, solid, body(stone, kind), 1, 1, 1, bodyLight);
                draw(pose, solid, glyph(piece.glyph()), 1, 1, 1, bodyLight);
            }
            case MOULD -> {
                draw(pose, solid, body(stone, kind), 1, 1, 1, bodyLight);
                cells(pose, solid, HOLE_MODEL, piece.cells(), 5, HOLE, bodyLight);
            }
        }
        pose.popPose();
    }

    /**
     * A cut stone set in a socket against the wall in {@code wall}: each cell it shows as one faces that wall, from its
     * first cell (this block) to the right and down, a carved face over its tile; the light's line along each outline edge.
     */
    private void socket(PuzzlePieceBlockEntity piece, String stone, Direction wall, PoseStack pose, VertexConsumer solid, VertexConsumer glow, int light) {
        BlockState state = piece.getBlockState();
        List<int[]> shown = PuzzlePieceBlock.socketCells(piece.cells(), state.getValue(PuzzlePieceBlock.TURN), wall);
        if (shown.isEmpty()) return;
        Set<Integer> on = new HashSet<>();
        for (int[] c : shown) on.add(c[0] * 8 + c[1]);
        Level level = piece.getLevel();
        BlockState behind = level == null ? null : level.getBlockState(piece.getBlockPos().relative(wall));
        boolean solved = behind != null && behind.getBlock() instanceof MarkedTileBlock && behind.getValue(MarkedTileBlock.LIGHT) == MarkedTileBlock.Light.SOLVED;
        int r0 = shown.get(0)[0], c0 = shown.get(0)[1];
        pose.pushPose();
        // the models stand against a wall to the north: turned clockwise (seen from above) a quarter per step to the wall
        int steps = (wall.get2DDataValue() + 2) & 3; // north 0, east 1, south 2, west 3
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-90F * steps));
        pose.translate(-0.5F, 0, -0.5F);
        for (int[] c : shown) {
            int r = c[0], col = c[1];
            int edges = (on.contains(r * 8 + col - 1) ? 0 : 1) | (on.contains(r * 8 + col + 1) ? 0 : 2)
                    | (on.contains((r - 1) * 8 + col) ? 0 : 4) | (on.contains((r + 1) * 8 + col) ? 0 : 8);
            pose.pushPose();
            pose.translate(col - c0, -(r - r0), 0);
            draw(pose, solid, socketCell(stone, edges), 1, 1, 1, light);
            for (int side = 0; side < 4; side++) if ((edges >> side & 1) != 0) draw(pose, glow, seam(solved, side), 0.8F, 0.8F, 0.8F, LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
        pose.popPose();
    }

    /** Draws {@code model} (made at the block's middle) at each set cell of an n by n grid, row by row from the north-west. */
    private void cells(PoseStack pose, VertexConsumer consumer, ResourceLocation model, int bits, int n, float pitch, int light) {
        for (int i = 0; i < n * n; i++) {
            if ((bits >> i & 1) == 0) continue;
            int col = i % n, row = i / n;
            pose.pushPose();
            pose.translate((col - (n - 1) / 2F) * pitch, 0, (row - (n - 1) / 2F) * pitch);
            draw(pose, consumer, model, 1, 1, 1, light);
            pose.popPose();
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
