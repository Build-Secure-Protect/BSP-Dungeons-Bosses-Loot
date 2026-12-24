package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import net.minecraft.world.level.block.state.properties.RailShape;

import java.util.ArrayList;
import java.util.List;

/**
 * The rail yard's test layout (DBL-2f5), shared by the {@code /dbl_dev puzzle rail_yard} room and the GameTests: the page's
 * yard of seven switches in three rows and eight bays (carPD), laid flat on a floor, drawn in a frame looking south (+z)
 * with x to the east, so the cart's left is east. The start stands at (0, 4) and runs south two rails to the first switch
 * at (0, 6); each switch's ways run east and west (east first, the cart's left), turn south and run to the next row two
 * blocks on; the last row's ways end in the bays at z 12, from x 7 (bay 1) to x -7 (bay 8). Rails come start first, then
 * each switch followed by its left way and all beyond it, then its right way (so the bays come in order).
 */
final class RailYards {
    /** A rail of the yard: where it stands, its shape (a switch's is any of its curves: the rule sets it), and whether it is a switch. */
    record Rail(int x, int z, RailShape shape, boolean isSwitch) {
    }

    /** The bays' x, bay 1 first, all at z {@link #BAY_Z}. */
    static final int[] BAYS_X = {7, 5, 3, 1, -1, -3, -5, -7};
    static final int BAY_Z = 12;
    /** The switches' places in the yard's tree: switch i of the page leads to 2i + 1 and 2i + 2 (the first row first). */
    static final int[][] SWITCHES = {{0, 6}, {4, 8}, {-4, 8}, {6, 10}, {2, 10}, {-2, 10}, {-6, 10}};

    private RailYards() {
    }

    /** The seven-switch yard, start first. */
    static List<Rail> seven() {
        List<Rail> out = new ArrayList<>();
        out.add(new Rail(0, 4, RailShape.NORTH_SOUTH, false));
        out.add(new Rail(0, 5, RailShape.NORTH_SOUTH, false));
        tree(out, 0, 6, 3, 4);
        return out;
    }

    private static void tree(List<Rail> out, int sx, int sz, int depth, int half) {
        out.add(new Rail(sx, sz, RailShape.NORTH_EAST, true));
        for (int side : new int[]{1, -1}) {
            int cx = sx + side * (depth > 1 ? half : 1), cz = sz + 2;
            for (int x = sx + side; x != cx; x += side) out.add(new Rail(x, sz, RailShape.EAST_WEST, false));
            out.add(new Rail(cx, sz, side > 0 ? RailShape.SOUTH_WEST : RailShape.SOUTH_EAST, false));
            for (int z = sz + 1; z < cz; z++) out.add(new Rail(cx, z, RailShape.NORTH_SOUTH, false));
            if (depth > 1) tree(out, cx, cz, depth - 1, half / 2);
            else out.add(new Rail(cx, cz, RailShape.NORTH_SOUTH, false)); // a bay
        }
    }
}
