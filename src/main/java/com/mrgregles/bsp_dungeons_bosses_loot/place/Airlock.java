package com.mrgregles.bsp_dungeons_bosses_loot.place;

import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyPiece;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRolls;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonFile;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluid;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The airlock of a copy placed under water or lava (DBL-5a3, D547 to D551): look B of the mock-ups, the moon pool.
 *
 * <p>A small house stands outside the copy's entrance, its door (a crimson door, which no fire burns) opening onto the
 * entrance through the copy's own open cells. Its room is dry and has no other opening: a pool in its floor under a
 * crimson trapdoor is the top of a flooded way that runs under the floor and out to a well beside the house, which opens
 * upward into the water or lava. The game's fluids never flow upward, so the room over the pool stays dry with no rule
 * moving any fluid, and a stop or an unloaded chunk can never leave it half drained. A sea lantern in the room's roof
 * lights it.
 *
 * <p>Where it stands (D549): the nearest place from the copy's entrance, walking on the entrance's level through the
 * copy's own open cells (at most {@link #WALK_MOST} steps, each two cells high), where the house's door can stand on the
 * land beside the last cell and nothing of the airlock meets the copy: no cell of its room or its flooded way is one the
 * copy writes, and no cell of its flooded way touches one of the copy's open cells. The house faces away from the copy
 * along that step; it may stand one cell to either side of its door. Where no such place is found the site is refused.
 *
 * <p>All of this is read from the copy's page, so a job knows the land it must hold before it reads any; only the
 * well's height (it rises through the bed until it meets the fluid, at most {@link #WELL_MOST} cells) is read from the land.
 *
 * <p>Local places are given as steps {@code fw} away from the copy along the facing, {@code w} to the facing's right
 * and {@code dy} up, from the door's lower cell.
 */
public final class Airlock {
    /** The most steps from the entrance to the cell beside the house's door. */
    public static final int WALK_MOST = 8;
    /** The most cells the well rises above the floor's layer to meet the fluid. */
    public static final int WELL_MOST = 6;
    /** A well that meets no fluid. */
    public static final int NO_WELL = Integer.MIN_VALUE;

    private static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final int[] SHIFTS = {0, -1, 1};

    private Airlock() {
    }

    /** Where an airlock stands: its door's lower cell, the way the house faces (away from the copy), and its room's shift to the side. */
    public record Spot(BlockPos door, Direction facing, int shift) {
        public int[] save() {
            return new int[]{door.getX(), door.getY(), door.getZ(), facing.get2DDataValue(), shift};
        }

        @Nullable
        public static Spot load(int[] a) {
            if (a.length != 5 || a[4] < -1 || a[4] > 1) return null;
            return new Spot(new BlockPos(a[0], a[1], a[2]), Direction.from2DDataValue(a[3]), a[4]);
        }
    }

    /** The cells a copy writes, which of them are open (anything but a whole block), which are air and which burn, in world places. */
    public record Copy(LongSet cells, LongSet open, LongSet air, LongSet burns, @Nullable BlockPos entrance) {
        public boolean has(BlockPos p) {
            return cells.contains(p.asLong());
        }

        public boolean isOpen(BlockPos p) {
            return open.contains(p.asLong());
        }
    }

    /** The copy's cells as {@code piece} writes them (its rolled overlays included; a later write at a place wins). */
    public static Copy copyOf(CopyPiece piece, DungeonFile f) {
        LongSet cells = new LongOpenHashSet(), open = new LongOpenHashSet(), air = new LongOpenHashSet(), burns = new LongOpenHashSet();
        for (Map.Entry<BlockPos, Integer> e : piece.cells().entrySet()) {
            long p = e.getKey().asLong();
            cells.add(p);
            BlockState state = f.state(piece.rolls().palette(), e.getValue(), piece.rolls().turn());
            if (f.open[e.getValue()]) open.add(p);
            else open.remove(p);
            if (state.isAir()) air.add(p);
            else air.remove(p);
            if (state.getFlammability(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP) > 0) burns.add(p);
            else burns.remove(p);
        }
        return new Copy(cells, open, air, burns, f.parts.entrance() < 0 ? null : piece.at(f.parts.entrance()));
    }

    // ---- the plan ----------------------------------------------------------------------------------------------------

    /** The place {@code fw} along the facing, {@code w} to its right (the room's shift added) and {@code dy} up from the door. */
    public static BlockPos at(Spot s, int fw, int w, int dy) {
        return s.door.relative(s.facing, fw).relative(s.facing.getClockWise(), w + s.shift).offset(0, dy, 0);
    }

    /** The door's two cells. */
    static Set<BlockPos> door(Spot s) {
        return Set.of(s.door, s.door.above());
    }

    /** The dry room: the door's cells and the room inside the house (three by three, three high). */
    public static Set<BlockPos> room(Spot s) {
        Set<BlockPos> out = new LinkedHashSet<>(door(s));
        for (int fw = 1; fw <= 3; fw++) for (int w = -1; w <= 1; w++) for (int dy = 0; dy <= 2; dy++) out.add(at(s, fw, w, dy));
        return out;
    }

    public static BlockPos hatch(Spot s) {
        return at(s, 2, 0, 0);
    }

    public static BlockPos pool(Spot s) {
        return at(s, 2, 0, -1);
    }

    public static BlockPos lantern(Spot s) {
        return at(s, 2, 0, 3);
    }

    /** The well's opening into the water or lava, over its top cell {@code wellTop} (a height from the door, -2 for no well cell). */
    public static BlockPos opening(Spot s, int wellTop) {
        return at(s, 6, 0, wellTop + 1);
    }

    /** The flooded way: the pool, the way under the floor (two high) and the well up to {@code wellTop}. */
    public static Set<BlockPos> flooded(Spot s, int wellTop) {
        Set<BlockPos> out = new LinkedHashSet<>();
        out.add(pool(s));
        for (int fw = 2; fw <= 6; fw++) for (int dy = -3; dy <= -2; dy++) out.add(at(s, fw, 0, dy));
        for (int dy = -1; dy <= wellTop; dy++) out.add(at(s, 6, 0, dy));
        return out;
    }

    /** Every cell the airlock may write wherever its well ends, as a box: the land a job holds, saves and puts back for it. */
    public static BoundingBox reach(Spot s) {
        int wLo = Math.min(-1 - s.shift, -2), wHi = Math.max(1 - s.shift, 2);
        BlockPos a = at(s, 0, wLo, -4), b = at(s, 7, wHi, WELL_MOST + 1);
        return BoundingBox.fromCorners(a, b);
    }

    /**
     * Whether the airlock at {@code s} fits beside the copy: none of its room or flooded way is the copy's, and its flooded
     * way touches none of the copy's open cells. Under lava ({@code fire}), no cell of its flooded way may light a fire
     * that reaches the copy either (D554, {@link #lights}).
     */
    static boolean fits(Spot s, Copy c, boolean fire) {
        Set<BlockPos> room = room(s), flooded = flooded(s, WELL_MOST - 1);
        for (BlockPos p : room) if (c.has(p)) return false;
        for (BlockPos p : flooded) {
            if (c.has(p)) return false;
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (!room.contains(n) && !flooded.contains(n) && c.isOpen(n)) return false;
            }
            if (fire && lights(p, c, room)) return false;
        }
        return true;
    }

    /**
     * Whether the airlock's lava at {@code lava} could light a fire that reaches the copy (D554): lava sets fire, on a
     * random tick, only in air one or two cells up and up to as many across, with something burnable beside it. Here
     * that air is the copy's own, or the airlock's room beside a copy block that burns; every other cell round the
     * airlock is its stone or the land (which the copy's seal under a fluid already keeps from lighting the copy).
     */
    public static boolean lights(BlockPos lava, Copy c, Set<BlockPos> room) {
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        for (int dy = 1; dy <= 2; dy++) {
            for (int dx = -dy; dx <= dy; dx++) {
                for (int dz = -dy; dz <= dy; dz++) {
                    q.set(lava.getX() + dx, lava.getY() + dy, lava.getZ() + dz);
                    if (c.air.contains(q.asLong())) return true;
                    if (!room.contains(q)) continue;
                    for (Direction d : Direction.values()) if (c.burns.contains(BlockPos.offset(q.asLong(), d))) return true;
                }
            }
        }
        return false;
    }

    /** Whether a player walks through {@code p}: it and the cell above are open cells of the copy. */
    public static boolean walkable(Copy c, BlockPos p) {
        return c.isOpen(p) && c.isOpen(p.above());
    }

    /**
     * The nearest place from the copy's entrance where its airlock fits (D549), or null: the walk goes out from the
     * entrance on its level through the copy's open cells, a side at a time in a fixed order (north, east, south, west).
     * Under lava ({@code fire}) a place whose lava could light the copy does not fit (D554).
     */
    @Nullable
    public static Spot find(Copy c, boolean fire) {
        BlockPos e = c.entrance();
        if (e == null || !walkable(c, e)) return null;
        Map<BlockPos, Integer> steps = new HashMap<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        steps.put(e, 0);
        todo.add(e);
        while (!todo.isEmpty()) {
            BlockPos p = todo.poll();
            int n = steps.get(p);
            for (Direction d : SIDES) {
                BlockPos q = p.relative(d);
                if (steps.containsKey(q)) continue;
                if (c.has(q)) {
                    if (n < WALK_MOST && walkable(c, q)) {
                        steps.put(q, n + 1);
                        todo.add(q);
                    }
                    continue;
                }
                for (int shift : SHIFTS) {
                    Spot s = new Spot(q, d, shift);
                    if (fits(s, c, fire)) return s;
                }
            }
        }
        return null;
    }

    /**
     * How high the well at {@code s} rises (its top cell's height from the door, -2 when the way under the floor meets
     * {@code fluid} itself), or {@link #NO_WELL} when it meets none within {@link #WELL_MOST} cells or the copy is in its way.
     */
    public static int wellTop(BlockGetter land, Spot s, Fluid fluid, Copy c) {
        for (int dy = -1; dy <= WELL_MOST; dy++) {
            BlockPos p = at(s, 6, 0, dy);
            if (c.has(p)) return NO_WELL;
            if (land.getFluidState(p).getType().isSame(fluid)) return dy - 1;
        }
        return NO_WELL;
    }

    /**
     * Every cell the airlock writes, in order: the house's walls, floor and roof and the stone round the flooded way (the
     * copy's own stone; none where the copy writes, and none at the well's opening), the sea lantern, the flooded way
     * ({@code fluid}'s source blocks), the room's air, the door and the trapdoor over the pool.
     */
    public static Map<BlockPos, BlockState> cells(Spot s, int wellTop, Fluid fluid, BlockState stone, Copy c) {
        Set<BlockPos> room = room(s), flooded = flooded(s, wellTop);
        BlockPos opening = opening(s, wellTop);
        Map<BlockPos, BlockState> out = new LinkedHashMap<>();
        for (BlockPos p : room) {
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (!room.contains(n) && !flooded.contains(n) && !c.has(n)) out.put(n, stone);
            }
        }
        for (BlockPos p : flooded) {
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (!room.contains(n) && !flooded.contains(n) && !c.has(n) && !n.equals(opening)) out.put(n, stone);
            }
        }
        if (out.containsKey(lantern(s))) out.put(lantern(s), Blocks.SEA_LANTERN.defaultBlockState());
        BlockState source = fluid.defaultFluidState().createLegacyBlock();
        for (BlockPos p : flooded) out.put(p, source);
        for (BlockPos p : room) out.put(p, Blocks.AIR.defaultBlockState());
        BlockState door = Blocks.CRIMSON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, s.facing).setValue(DoorBlock.HINGE, DoorHingeSide.LEFT)
                .setValue(DoorBlock.OPEN, false);
        out.put(s.door, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        out.put(s.door.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        out.put(hatch(s), Blocks.CRIMSON_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, s.facing).setValue(TrapDoorBlock.HALF, Half.BOTTOM)
                .setValue(TrapDoorBlock.OPEN, false));
        return out;
    }

    // ---- the copy's own stone ----------------------------------------------------------------------------------------

    private static final Map<String, BlockState> STONE = new ConcurrentHashMap<>();

    /**
     * The copy's own stone (D548): the whole block its base writes most often in its rolled palette (on a tie, the one
     * reached first), as the block's plain state. The airlock's house and the roofs and walls over a copy under water or
     * lava are of it.
     */
    public static BlockState stone(DungeonFile f, CopyRolls rolls) {
        return STONE.computeIfAbsent(f.id + "/" + rolls.palette(), k -> {
            Map<Block, Integer> count = new LinkedHashMap<>();
            for (DungeonFile.Column column : f.columns) {
                for (int i : column.state()) {
                    if (f.open[i]) continue;
                    count.merge(f.state(rolls.palette(), i, 0).getBlock(), 1, Integer::sum);
                }
            }
            Block best = Blocks.STONE;
            int most = 0;
            for (Map.Entry<Block, Integer> e : count.entrySet()) {
                if (e.getValue() > most) {
                    most = e.getValue();
                    best = e.getKey();
                }
            }
            return best.defaultBlockState();
        });
    }
}
