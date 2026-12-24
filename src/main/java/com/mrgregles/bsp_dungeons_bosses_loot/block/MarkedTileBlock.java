package com.mrgregles.bsp_dungeons_bosses_loot.block;

import com.mrgregles.bsp_dungeons_bosses_loot.copy.ProtectedSpots;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.util.FakePlayer;

/**
 * The Marked Tile (New Blocks brief, block 3; D204, D210, D212, D213, D218, D219), look A, the carved flagstone: a stone
 * block with a glyph cut deep into one face, the cut filling with light by its state. It faces up (a floor tile),
 * sideways (a wall tile) or down (a ceiling tile), and comes in four stones (D212), each its own block.
 *
 * <p><b>It knows nothing of any answer.</b> A floor tile tells its copy's puzzle rule that a player stepped on it
 * ({@link MarkedTileSteps}); a wall tile tells it that a player's hand touched it ({@link #use}). Both go through
 * {@link PuzzleRules#report}, which counts only at a spot the copy registered for its puzzle (rule 3): anywhere else the
 * tile is decoration. The rule sets the tiles' glyphs and lights through {@link #setGlyph} and {@link #setLight}.
 * Ceiling tiles answer nothing.
 *
 * <p><b>Who counts (D218):</b> a living player in survival or adventure, never a creative player, a spectator or a
 * block breaker's fake player; mobs, items, arrows and redstone never reach a rule (the tile has no redstone side).
 *
 * <p><b>Never an item in survival (D213):</b> hardness -1, the highest blast resistance, an empty loot table (no drop
 * even with silk touch), {@code PushReaction.BLOCK}, in {@code create:non_movable} and {@code create:non_breakable}. No
 * recipe and no creative tab (D238); creative pick-block gives the item, and only a creative player sets one down.
 */
public class MarkedTileBlock extends Block {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    /** How many glyphs a tile may carry (the brief: 16). */
    public static final int GLYPHS = 16;
    public static final IntegerProperty GLYPH = IntegerProperty.create("glyph", 0, GLYPHS - 1);
    public static final EnumProperty<Light> LIGHT = EnumProperty.create("light", Light.class);
    /** How long {@link Light#WRONG} shows before the tile goes dim again (D219: 1 s). */
    public static final int WRONG_TICKS = 20;

    /** The light in the cut (the brief's five states, D219's light levels). */
    public enum Light implements StringRepresentable {
        /** Unlit. */
        DIM("dim", 0),
        /** Teal: stepped, set or right. */
        LIT("lit", 4),
        /** Pale: the right glyph in the wrong place. */
        HALF("half", 4),
        /** Red, for {@link #WRONG_TICKS}, then dim. */
        WRONG("wrong", 4),
        /** Gold: the whole puzzle solved, until the boss returns. */
        SOLVED("solved", 7);

        private final String name;
        public final int light;

        Light(String name, int light) {
            this.name = name;
            this.light = light;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    /** The four stones (D212), as the dungeons use them. */
    public enum Stone {
        TEMPLE, BLACKSTONE, BASALT, END_STONE
    }

    private final Stone stone;

    public MarkedTileBlock(Stone stone, Properties properties) {
        super(properties);
        this.stone = stone;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(GLYPH, 0).setValue(LIGHT, Light.DIM));
    }

    public Stone stone() {
        return stone;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, GLYPH, LIGHT);
    }

    /**
     * Set by staff: the glyph faces the face clicked, so on a floor it faces up. Only a creative player sets a tile down
     * (never a survival player or a block placer's fake player), so a tile that reached a survival hand can never stand
     * in a base as a block no one can break.
     */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (!ProtectedSpots.mayBreak(context.getPlayer())) return null;
        return defaultBlockState().setValue(FACING, context.getClickedFace());
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    /** Whether {@code player} counts on a tile (D218): alive, in survival or adventure, and not a fake player. */
    public static boolean counts(Player player) {
        return player != null && !(player instanceof FakePlayer) && player.isAlive() && !player.isCreative() && !player.isSpectator();
    }

    /** Whether {@code state} is a floor tile: the one a step counts on. */
    public static boolean isFloor(BlockState state) {
        return state.getBlock() instanceof MarkedTileBlock && state.getValue(FACING) == Direction.UP;
    }

    /**
     * A hand on a wall tile: reported to the copy's puzzle rule, once per click (a rule decides what a click means). A
     * floor or ceiling tile, and a player who does not count, are passed by, so the click goes on as on any stone.
     */
    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!state.getValue(FACING).getAxis().isHorizontal() || !counts(player)) return InteractionResult.PASS;
        if (level instanceof ServerLevel server) PuzzleRules.report(server, player, pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** {@link Light#WRONG} has shown its second: the tile goes dim, unless the rule has set it since. */
    @Override
    @SuppressWarnings("deprecation")
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(LIGHT) == Light.WRONG) level.setBlock(pos, state.setValue(LIGHT, Light.DIM), Block.UPDATE_CLIENTS);
    }

    /**
     * Sets the light of the tile at {@code pos} (for the puzzle rules). {@link Light#WRONG} goes back to dim by itself
     * after {@link #WRONG_TICKS}. Nothing happens, and false is returned, when the block is not loaded (never loaded for
     * this) or is no Marked Tile.
     */
    public static boolean setLight(ServerLevel level, BlockPos pos, Light light) {
        if (!level.isLoaded(pos)) return false;
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof MarkedTileBlock tile)) return false;
        if (state.getValue(LIGHT) != light) level.setBlock(pos, state.setValue(LIGHT, light), Block.UPDATE_CLIENTS);
        if (light == Light.WRONG) level.scheduleTick(pos, tile, WRONG_TICKS);
        return true;
    }

    /** Sets the glyph (0 to 15) of the tile at {@code pos} (for the puzzle rules); as {@link #setLight}, only when loaded. */
    public static boolean setGlyph(ServerLevel level, BlockPos pos, int glyph) {
        if (glyph < 0 || glyph >= GLYPHS) throw new IllegalArgumentException("no glyph " + glyph);
        if (!level.isLoaded(pos)) return false;
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof MarkedTileBlock)) return false;
        if (state.getValue(GLYPH) != glyph) level.setBlock(pos, state.setValue(GLYPH, glyph), Block.UPDATE_CLIENTS);
        return true;
    }
}
