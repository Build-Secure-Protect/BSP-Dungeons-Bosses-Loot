package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * A Sealing Room door's block entity: only the client's clock for client/SealingDoorRenderer. The server sends block
 * events as the slab starts to fall ({@link #EVENT_CLOSING}) and as it rises ({@link #EVENT_OPENING}); the renderer draws
 * the slab moving for {@link #MOVE_TICKS} after one, and turns the seal. Nothing is saved.
 *
 * <p>It also works out, on the client, where this block sits in its doorway (how many doors are left, right, below and
 * above it), so the doorway's middle block draws the round seal and every block knows how far its slab falls.
 */
public class SealingDoorBlockEntity extends BlockEntity {
    public static final int EVENT_CLOSING = 1;
    public static final int EVENT_OPENING = 2;
    /** How long the slab takes to fall or rise, in ticks: the plate's 0.25 s. */
    public static final int MOVE_TICKS = SealingRooms.SHUT_TICKS;
    /** The farthest a doorway is counted each way. */
    private static final int MAX_SCAN = 8;

    private long moveStart = Long.MIN_VALUE / 2;
    private boolean closing;
    private long layoutTime = Long.MIN_VALUE / 2;
    private int left, right, below, above;

    public SealingDoorBlockEntity(BlockPos pos, BlockState state) {
        super(TrapBlocks.SEALING_DOOR_BLOCK_ENTITY.get(), pos, state);
    }

    @Override
    public boolean triggerEvent(int id, int param) {
        if (id != EVENT_CLOSING && id != EVENT_OPENING) return super.triggerEvent(id, param);
        if (level != null) {
            moveStart = level.getGameTime();
            closing = id == EVENT_CLOSING;
        }
        return true;
    }

    /** How far down the slab is at {@code time} (0 drawn up, 1 shut), easing in as it falls. */
    public float shutAmount(float time) {
        boolean shut = getBlockState().getBlock() instanceof SealingDoorBlock && getBlockState().getValue(SealingDoorBlock.SHUT);
        float t = (time - moveStart) / MOVE_TICKS;
        if (t < 0 || t >= 1) return shut ? 1 : 0;
        return closing ? t * t : 1 - t * t;
    }

    /** Whether the slab is falling or rising at {@code time}. */
    public boolean moving(float time) {
        float t = (time - moveStart) / MOVE_TICKS;
        return t >= 0 && t < 1;
    }

    /** Counts the doors of the same way round this one (client, every two seconds at most; the chunk is loaded to draw). */
    private void layout() {
        if (level == null || level.getGameTime() - layoutTime < 40) return;
        layoutTime = level.getGameTime();
        Direction.Axis axis = getBlockState().getBlock() instanceof SealingDoorBlock ? getBlockState().getValue(SealingDoorBlock.AXIS) : Direction.Axis.Z;
        Direction side = axis == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
        left = count(side.getOpposite(), axis);
        right = count(side, axis);
        below = count(Direction.DOWN, axis);
        above = count(Direction.UP, axis);
    }

    private int count(Direction dir, Direction.Axis axis) {
        int n = 0;
        BlockPos.MutableBlockPos p = worldPosition.mutable();
        while (n < MAX_SCAN) {
            p.move(dir);
            if (level == null || !level.isLoaded(p)) break;
            BlockState s = level.getBlockState(p);
            if (!(s.getBlock() instanceof SealingDoorBlock) || s.getValue(SealingDoorBlock.AXIS) != axis) break;
            n++;
        }
        return n;
    }

    /** How many door blocks rise above this one, plus one: how far up its slab is drawn when open. */
    public int riseBlocks() {
        layout();
        return above + 1;
    }

    /**
     * Where this block draws the doorway's round seal, from its own corner along the slab's width and up, in blocks;
     * or null if another block of the doorway draws it. The seal sits in the doorway's middle: in the middle block, or on
     * the line between the two middle blocks, drawn by the one left of or below it.
     */
    public float[] sealAt() {
        layout();
        int w = left + right + 1, h = below + above + 1;
        if (left != (w - 1) / 2 || below != (h - 1) / 2) return null;
        return new float[]{w % 2 == 1 ? 0.5F : 1.0F, h % 2 == 1 ? 0.5F : 1.0F};
    }

    /** The slab falls from up to {@link #MAX_SCAN} blocks above, and the seal spans the block round. */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(1).expandTowards(0, MAX_SCAN + 1, 0);
    }
}
