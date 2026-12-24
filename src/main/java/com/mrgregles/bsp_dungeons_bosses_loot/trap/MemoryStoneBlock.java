package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * The Memory Stone (Trap Blocks brief, section 1; the rough standing stone of the glyph circle look, D107): a stone one
 * block high with a carved spiral and a teal crystal in a bronze ring on its front.
 * <ul>
 *   <li>It marks every player who comes within {@link #REACH} blocks of it, inside its dungeon copy: a
 *   {@link com.mrgregles.bsp_dungeons_bosses_loot.copy.MemoryMark} in the copy's saved data, which a Recall Rune in the
 *   same copy sends them back to. The newest mark in a copy wins; a player still by the stone that marked them is not
 *   taken over by another stone within reach.</li>
 *   <li><b>Only the copy's own stones mark (D126).</b> A stone marks only where the copy's spot list (the trap spots its
 *   generator placed) holds a Memory Stone at its position. A stone a player sets down is decoration, inside a copy or
 *   out, armed or not.</li>
 *   <li>Players in creative or spectator mode, and dead players, are not marked.</li>
 *   <li>A player arrives in the block in front of the stone ({@link #arrival}), on the side its crystal faces.</li>
 * </ul>
 * Its block entity looks every {@link #LOOK_TICKS} ticks, only with a player near; it reads the copy index and the
 * level's player list, never a block or a chunk.
 */
public class MemoryStoneBlock extends TrapBlock implements EntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    /** The block's id, as the copy's spot list names it. */
    public static final ResourceLocation ID = new ResourceLocation(BspDungeonsBossesLoot.MODID, "memory_stone");

    /** It marks players within 3 blocks (D114), measured from the middle of its block to their feet. */
    public static final double REACH = 3.0;
    /** It looks every 4 ticks: a sprinting player crossing its reach is seen several times. */
    public static final int LOOK_TICKS = 4;
    /** How often a player still by the stone has their mark's time brought up to date. */
    public static final int REFRESH_TICKS = 20;

    private static final VoxelShape SHAPE = Block.box(4, 0, 4, 12, 15, 12);

    public MemoryStoneBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FACING);
    }

    /** Set down facing the player who places it. */
    @Override
    protected BlockState placementState(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** Where a Recall Rune sends a player this stone marked: the block in front of it. */
    public static BlockPos arrival(BlockPos stone, Direction facing) {
        return stone.relative(facing.getAxis().isHorizontal() ? facing : Direction.NORTH);
    }

    /** Whether the stone marks {@code player}: alive, not in creative or spectator mode. */
    public static boolean marks(Player player) {
        return player.isAlive() && !player.isSpectator() && !player.isCreative();
    }

    /**
     * The copy this stone at {@code pos} is one of the own stones of (its spot list holds a Memory Stone there), or null
     * for a stone a player set down (D126) or one outside every copy. Read from memory only.
     */
    @Nullable
    public static DungeonCopy ownCopy(ServerLevel level, BlockPos pos) {
        for (DungeonCopy copy : CopyIndex.get(level).copiesAt(pos)) {
            if (copy.hasSpot(pos, ID)) return copy;
        }
        return null;
    }

    // ---- the block entity ------------------------------------------------------------------------------------------

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MemoryStoneBlockEntity(pos, state);
    }

    @Override
    @Nullable
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != TrapBlocks.MEMORY_STONE_BLOCK_ENTITY.get()) return null;
        return (BlockEntityTicker<T>) (BlockEntityTicker<MemoryStoneBlockEntity>) (l, pos, s, stone) -> stone.serverTick(l, pos, s);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        BlockEntity be = level.getBlockEntity(pos);
        return be != null && be.triggerEvent(id, param);
    }
}
