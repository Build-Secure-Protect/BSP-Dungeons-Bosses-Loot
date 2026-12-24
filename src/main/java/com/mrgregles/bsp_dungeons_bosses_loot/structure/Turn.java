package com.mrgregles.bsp_dungeons_bosses_loot.structure;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * How a copy's page turns into the world (D372, D496): {@code quarters} quarter turns clockwise (0 to 3, the game's
 * {@link Rotation} order: none, a quarter clockwise, half round, a quarter anticlockwise), never mirrored. The page's
 * cell (x, z), from its lowest corner, lands inside the turned box from the copy's lowest corner, so the box keeps its
 * lowest corner and only swaps width and depth on a quarter turn. Heights never change.
 *
 * <p>Clockwise seen from above, as the game turns a block: north becomes east, so the page's cell (x, z) lands at
 * (depth - 1 - z, x); half round at (width - 1 - x, depth - 1 - z); anticlockwise at (z, width - 1 - x).
 *
 * @param quarters quarter turns clockwise, 0 to 3
 * @param sizeX    the page's width (x)
 * @param sizeZ    the page's depth (z)
 */
public record Turn(int quarters, int sizeX, int sizeZ) {
    public static final int TURNS = 4;
    private static final Rotation[] ROTATIONS = Rotation.values();

    public Turn {
        if (quarters < 0 || quarters >= TURNS) throw new IllegalArgumentException("a turn of " + quarters + " quarters");
    }

    public static Turn of(DungeonFile file, int quarters) {
        return new Turn(quarters, file.sizeX, file.sizeZ);
    }

    /** The game's rotation for {@code quarters} quarter turns clockwise. */
    public static Rotation rotation(int quarters) {
        return ROTATIONS[quarters];
    }

    public Rotation rotation() {
        return ROTATIONS[quarters];
    }

    private boolean quarter() {
        return (quarters & 1) == 1;
    }

    /** The turned box's width (x). */
    public int width() {
        return quarter() ? sizeZ : sizeX;
    }

    /** The turned box's depth (z). */
    public int depth() {
        return quarter() ? sizeX : sizeZ;
    }

    /** Where the page's cell (x, z) lands, across (x), from the copy's lowest corner. */
    public int x(int x, int z) {
        return switch (quarters) {
            case 1 -> sizeZ - 1 - z;
            case 2 -> sizeX - 1 - x;
            case 3 -> z;
            default -> x;
        };
    }

    /** Where the page's cell (x, z) lands, along (z), from the copy's lowest corner. */
    public int z(int x, int z) {
        return switch (quarters) {
            case 1 -> x;
            case 2 -> sizeZ - 1 - z;
            case 3 -> sizeX - 1 - x;
            default -> z;
        };
    }

    /** The page's packed position {@code p} in the world, for a copy whose lowest corner is {@code corner}. */
    public BlockPos at(BlockPos corner, int p) {
        return at(corner, DungeonFile.x(p), DungeonFile.y(p), DungeonFile.z(p));
    }

    /** The page's cell (x, y, z) in the world, for a copy whose lowest corner is {@code corner}. */
    public BlockPos at(BlockPos corner, int x, int y, int z) {
        return corner.offset(x(x, z), y, z(x, z));
    }

    /** Sets {@code out} to the page's packed position {@code p} in the world, and returns it. */
    public BlockPos.MutableBlockPos set(BlockPos.MutableBlockPos out, BlockPos corner, int p) {
        int x = DungeonFile.x(p), z = DungeonFile.z(p);
        return out.set(corner.getX() + x(x, z), corner.getY() + DungeonFile.y(p), corner.getZ() + z(x, z));
    }

    /** The page's box {@code b} in the world, for a copy whose lowest corner is {@code corner}. */
    public BoundingBox box(BlockPos corner, BoundingBox b) {
        return box(corner, b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ());
    }

    /** The page's box from (x0, y0, z0) to (x1, y1, z1) in the world, for a copy whose lowest corner is {@code corner}. */
    public BoundingBox box(BlockPos corner, int x0, int y0, int z0, int x1, int y1, int z1) {
        int ax = x(x0, z0), az = z(x0, z0), bx = x(x1, z1), bz = z(x1, z1);
        return new BoundingBox(corner.getX() + Math.min(ax, bx), corner.getY() + y0, corner.getZ() + Math.min(az, bz),
                corner.getX() + Math.max(ax, bx), corner.getY() + y1, corner.getZ() + Math.max(az, bz));
    }

    /** The copy's whole turned box, for a copy whose lowest corner is {@code corner} and height {@code sizeY}. */
    public BoundingBox whole(BlockPos corner, int sizeY) {
        return new BoundingBox(corner.getX(), corner.getY(), corner.getZ(), corner.getX() + width() - 1, corner.getY() + sizeY - 1, corner.getZ() + depth() - 1);
    }

    /** The page's direction {@code d} in the world. */
    public Direction facing(Direction d) {
        return rotation().rotate(d);
    }
}
