package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.DungeonBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.block.LibationBasinBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock.Stone;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Notch;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Ways;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlock.Top;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyParts;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.Counterweights;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.FittingStones;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.BellPeal;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.FoundersStars;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.GlyphMurals;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.LibationBasins;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.LightOfTheShard;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PouringChannels;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRule;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.RailYard;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.ShadowClock;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.TurningRings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Puzzle test rooms for the dev runs (DBL-2d9): {@code /dbl_dev puzzle <id> [stone]} ({@link DevCommands}) builds a small
 * walled room in front of the caller with a built puzzle rule's pieces at its spots, in the order the rule reads them,
 * registers it as a dungeon copy with that puzzle, and rolls the puzzle's first start (the rule's {@code reset}, as a
 * structure's copy will when it is first registered); {@code /dbl_dev puzzle clear} forgets the copy and puts back the
 * blocks the room replaced. So every puzzle can be tried in a client before any dungeon exists, and {@code /dbl_dev seal}
 * works in the room. Each later puzzle rule adds its room here ({@link #PLANS}) in its own task.
 *
 * <p>Dev runs only: reached only through {@link DevCommands}, which registers nothing outside them. A room is drawn in
 * its own frame, the caller looking south (+z) from the origin, with x to the east, and turned to the way the caller
 * faces (each block's state turned with it). The room never replaces a block entity (its contents would be lost), never
 * overlaps a copy, stays inside the world's height and border, and is built and cleared only while every chunk it
 * touches is loaded (nothing is loaded for it). The replaced blocks are kept in this level's saved data, so a clear
 * after a restart still puts them back.
 */
public final class PuzzleTestRooms {
    /** The saved data's name in each level's data folder. */
    public static final String NAME = BspDungeonsBossesLoot.MODID + "_puzzle_test_rooms";
    /** The nearest a caller standing outside every room may be to a room for {@code clear} to take it. */
    public static final int CLEAR_REACH = 32;
    /** The room's walls rise this high above its floor (the floor is one below the caller's feet). */
    public static final int WALL_HEIGHT = 5;
    /** The room's near wall stands this far in front of the caller. */
    public static final int NEAR = 2;

    /** One puzzle's room: its half-width and depth inside the walls, its home dungeon's stone, and its pieces. */
    record Plan(String id, Stone home, int halfWidth, int depth, Consumer<Builder> pieces) {
    }

    /** The rooms by puzzle id, in the order they are listed. */
    static final Map<String, Plan> PLANS = new LinkedHashMap<>();

    static {
        // relPB (the First Reliquary, the Shard Circle): the shard's plinth throws its light west along the first row; three
        // mirrors lead it to the lens in the back wall (south, west, south), two more stand off the way. Steps are the
        // plinth's (6 east, 2 west); the mirrors' starts are rolled by the rule.
        plan(new Plan(LightOfTheShard.ID, Stone.TEMPLE, 5, 11, b -> {
            b.plinth(4, 0, 5, Top.SHARD, 2);
            b.plinth(1, 0, 5, Top.MIRROR, 1);
            b.plinth(1, 0, 10, Top.MIRROR, 1);
            b.plinth(-3, 0, 10, Top.MIRROR, 1);
            b.plinth(4, 0, 10, Top.MIRROR, 1);
            b.plinth(-3, 0, 7, Top.MIRROR, 1);
            b.tile(-3, 0, b.back(), Direction.NORTH);
        }));
        // kilPA (the Kiln of Binding): seven sluices in a tree on the back wall (the top fork first, then each row from the
        // caller's left), eight moulds on the floor below them, and the gate's eight tiles along the wall's top course,
        // each over its mould. The caller's left is east (+x) in the room's frame.
        plan(new Plan(PouringChannels.ID, Stone.BLACKSTONE, 8, 7, b -> {
            int z = b.back() - 1;
            int[][] sluices = {{0, 3}, {4, 2}, {-4, 2}, {6, 1}, {2, 1}, {-2, 1}, {-6, 1}};
            for (int[] s : sluices) b.lever(s[0], s[1], z, AttachFace.WALL, Ways.THREE);
            for (int k = 0; k < 8; k++) b.tile(7 - 2 * k, -1, b.back() - 3, Direction.UP);
            for (int k = 0; k < 8; k++) b.tile(7 - 2 * k, 4, b.back(), Direction.NORTH);
        }));
        // carPB (the Carvers' Deep): the sill of six spots on the caller's left with the stones of 1, 2, 3, 5 and 8, the
        // pan of four floor tiles on the right, and the gate's seventeen tiles across the back wall.
        plan(new Plan(Counterweights.ID, Stone.TEMPLE, 8, 7, b -> {
            int[] weights = {1, 2, 3, 5, 8};
            for (int i = 0; i < 6; i++) {
                if (i < weights.length) b.weight(7 - i, 0, 5, weights[i]);
                else b.spot(7 - i, 0, 5);
            }
            int[][] pan = {{-3, 6}, {-4, 6}, {-3, 7}, {-4, 7}};
            for (int[] p : pan) b.spot(p[0], 0, p[1]);
            for (int[] p : pan) b.tile(p[0], -1, p[1], Direction.UP);
            for (int k = 0; k < 17; k++) b.tile(8 - k, 2, b.back(), Direction.NORTH);
        }));
        // relPI (the Tomb of the Shardwrights): basins I, II and III against the back wall from the caller's left, the
        // spill lever (a pull) beside them, a naming tile over each basin and the twelve tally tiles above.
        plan(new Plan(LibationBasins.ID, Stone.TEMPLE, 7, 7, b -> {
            int z = b.back() - 1;
            for (int x : new int[]{3, 0, -3}) b.basin(x, 0, z);
            b.lever(6, 0, z, AttachFace.FLOOR, Ways.PULL);
            for (int x : new int[]{3, 0, -3}) b.tile(x, 2, b.back(), Direction.NORTH);
            for (int k = 0; k < 12; k++) b.tile(6 - k, 3, b.back(), Direction.NORTH);
        }));
        // carPD (the Carvers' Deep): the yard of seven switches and eight bays on the floor ({@link RailYards}), its start
        // just inside the doorway; each switch on a floor tile; the floor under every other rail a spot, so it is never dug
        // out; levers 1 to 4 on the floor on the caller's left; the gate's eight tiles on the back wall, each over its bay.
        plan(new Plan(RailYard.ID, Stone.TEMPLE, 8, 10, b -> {
            List<RailYards.Rail> yard = RailYards.seven();
            for (RailYards.Rail r : yard) b.rail(r.x(), 0, r.z(), r.shape());
            for (RailYards.Rail r : yard) if (r.isSwitch()) b.tile(r.x(), -1, r.z(), Direction.UP);
            for (RailYards.Rail r : yard) if (!r.isSwitch()) b.spot(r.x(), -1, r.z());
            for (int k = 0; k < 4; k++) b.lever(6 - k, 0, 4, AttachFace.FLOOR, Ways.TWO);
            for (int x : RailYards.BAYS_X) b.tile(x, 1, b.back(), Direction.NORTH);
        }));
        // carPE (the Carvers' Deep): four cut stones on the floor, two on each side with a gap between (so a hand on a
        // stone's side never names the spot beside it), and a free sill spot in the middle; the socket's sixteen tiles in
        // the back wall, row by row from the caller's top left (the caller's left is east), and the spot in front of each.
        // The rule cuts the stones and the rock from the seal's seed.
        plan(new Plan(FittingStones.ID, Stone.TEMPLE, 6, 6, b -> {
            for (int x : new int[]{6, 4, -4, -6}) b.cut(x, 0, 5);
            b.spot(0, 0, 5);
            for (int i = 0; i < FittingStones.CELLS; i++) b.tile(1 - i % 4, 3 - i / 4, b.back(), Direction.NORTH);
            for (int i = 0; i < FittingStones.CELLS; i++) b.spot(1 - i % 4, 3 - i / 4, b.back() - 1);
        }));
        // relPA (the First Reliquary): the four murals on the back wall, I and II on the upper row, III and IV below, each
        // its glyph tile then its four tally tiles from the caller's left (east); the floor's nine tiles two apart in the
        // middle of the room, row by row from the doorway, plain floor between (D559).
        plan(new Plan(GlyphMurals.ID, Stone.TEMPLE, 5, 9, b -> {
            int[][] murals = {{5, 3}, {-1, 3}, {5, 1}, {-1, 1}};
            for (int[] m : murals) for (int t = 0; t < GlyphMurals.MURAL_TILES; t++) b.tile(m[0] - t, m[1], b.back(), Direction.NORTH);
            for (int z = 5; z <= 9; z += 2) for (int x = 2; x >= -2; x -= 2) b.tile(x, -1, z, Direction.UP);
        }));
        // relPE (the First Reliquary): the 5 by 5 of ceiling tiles facing down, then the floor lanterns under them, each two
        // apart with plain floor between (D559), row by row from the doorway.
        plan(new Plan(FoundersStars.ID, Stone.TEMPLE, 4, 10, b -> {
            for (int z = 4; z <= 12; z += 2) for (int x = 4; x >= -4; x -= 2) b.tile(x, WALL_HEIGHT - 1, z, Direction.DOWN);
            for (int z = 4; z <= 12; z += 2) for (int x = 4; x >= -4; x -= 2) b.tile(x, -1, z, Direction.UP);
        }));
        // relPD (the First Reliquary): the hymn's 5 by 5 on the back wall, row by row from the top (the top row the highest
        // note), each from the caller's left (east); the five bells standing on the floor across the room, rung from the
        // caller's side; each bell's tile on the floor in front of it.
        plan(new Plan(BellPeal.ID, Stone.TEMPLE, 5, 7, b -> {
            for (int row = 0; row < BellPeal.NOTES; row++) for (int col = 0; col < BellPeal.HYMN; col++) b.tile(2 - col, 4 - row, b.back(), Direction.NORTH);
            for (int i = 0; i < BellPeal.NOTES; i++) b.piece(4 - 2 * i, 0, 6, Blocks.BELL.defaultBlockState()
                    .setValue(BellBlock.ATTACHMENT, BellAttachType.FLOOR).setValue(BellBlock.FACING, Direction.NORTH));
            for (int i = 0; i < BellPeal.NOTES; i++) b.tile(4 - 2 * i, -1, 5, Direction.UP);
        }));
        // relPF (the Shard Circle): three rings of eight floor tiles round the room's middle, two, four and six out, the gate
        // on the back wall's side; the tiles outer ring first, each from its gate tile clockwise seen from above (south,
        // south-west, west, ... in the room's frame); the three pulls on the back wall, outer to inner from the caller's
        // left (east), the keystone's three tiles above them (D592).
        plan(new Plan(TurningRings.ID, Stone.TEMPLE, 7, 15, b -> {
            int[][] around = {{0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}, {1, 0}, {1, 1}};
            for (int r : new int[]{6, 4, 2}) for (int[] a : around) b.tile(a[0] * r, -1, 10 + a[1] * r, Direction.UP);
            for (int i = 0; i < TurningRings.RINGS; i++) b.lever(2 - 2 * i, 1, b.back() - 1, AttachFace.WALL, Ways.PULL);
            for (int i = 0; i < TurningRings.RINGS; i++) b.tile(2 - 2 * i, 3, b.back(), Direction.NORTH);
        }));
        // relPG (the Shard Circle): twelve floor stones four out round a gnomon (a stone brick wall two high) in the room's
        // middle, clockwise seen from above from the north stone (the doorway's side); the tablet's three tiles on the back
        // wall, hours I to III from the caller's left (east); the spot over each stone; the shard's cradle by the doorway.
        plan(new Plan(ShadowClock.ID, Stone.TEMPLE, 5, 11, b -> {
            int[][] hours = {{0, -4}, {2, -3}, {3, -2}, {4, 0}, {3, 2}, {2, 3}, {0, 4}, {-2, 3}, {-3, 2}, {-4, 0}, {-3, -2}, {-2, -3}};
            for (int[] h : hours) b.tile(h[0], -1, 8 + h[1], Direction.UP);
            for (int h = 0; h < ShadowClock.HOURS; h++) b.tile(1 - h, 2, b.back(), Direction.NORTH);
            for (int[] h : hours) b.spot(h[0], 0, 8 + h[1]);
            b.shard(5, 0, 3);
            for (int y = 0; y < 2; y++) b.put(0, y, 8, Blocks.STONE_BRICK_WALL.defaultBlockState());
        }));
    }

    private PuzzleTestRooms() {
    }

    private static void plan(Plan p) {
        PLANS.put(p.id(), p);
    }

    /** The puzzle ids that have a room, in order. */
    public static Set<String> ids() {
        return Collections.unmodifiableSet(PLANS.keySet());
    }

    /** The stone's name in the command ({@code temple}, {@code blackstone}, {@code basalt}, {@code end_stone}). */
    public static String name(Stone stone) {
        return stone.name().toLowerCase(Locale.ROOT);
    }

    /** The turn that takes a room drawn looking south to one looking {@code facing}. */
    static Rotation rotation(Direction facing) {
        return switch (facing) {
            case WEST -> Rotation.CLOCKWISE_90;
            case NORTH -> Rotation.CLOCKWISE_180;
            case EAST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    // ---- building --------------------------------------------------------------------------------------------------

    /** What a build or a clear did: the room, or why nothing was done. */
    public record Result(@Nullable Room room, String message) {
        public boolean ok() {
            return room != null;
        }

        static Result refused(String message) {
            return new Result(null, message);
        }
    }

    /**
     * Plans a room's blocks: the shell (floor, walls with a doorway toward the caller, the air inside, a lantern on each
     * corner), then the puzzle's pieces and their spots in the rule's order. Positions are given in the room's frame.
     */
    static final class Builder {
        final BlockPos origin;
        final Rotation rotation;
        final Stone stone;
        final int halfWidth, depth;
        final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        final List<BlockPos> spots = new ArrayList<>();
        final Map<BlockPos, Integer> weights = new LinkedHashMap<>();

        Builder(BlockPos origin, Direction facing, Stone stone, int halfWidth, int depth) {
            this.origin = origin.immutable();
            this.rotation = rotation(facing);
            this.stone = stone;
            this.halfWidth = halfWidth;
            this.depth = depth;
        }

        /** The back wall's z in the room's frame. */
        int back() {
            return NEAR + 1 + depth;
        }

        /** The block at (x, y, z) in the room's frame. */
        BlockPos at(int x, int y, int z) {
            return origin.offset(new BlockPos(x, y, z).rotate(rotation));
        }

        void put(int x, int y, int z, BlockState state) {
            blocks.put(at(x, y, z), state.rotate(rotation));
        }

        /** Every block of the room: the box from the floor to one above the walls. */
        BoundingBox box() {
            BlockPos a = at(-halfWidth - 1, -1, NEAR), b = at(halfWidth + 1, WALL_HEIGHT, back());
            return BoundingBox.fromCorners(a, b);
        }

        void shell() {
            BlockState wall = wall(stone), floor = floor(stone), air = Blocks.AIR.defaultBlockState();
            int w = halfWidth + 1;
            for (int x = -w; x <= w; x++) {
                for (int z = NEAR; z <= back(); z++) {
                    boolean edge = x == -w || x == w || z == NEAR || z == back();
                    put(x, -1, z, floor);
                    for (int y = 0; y < WALL_HEIGHT; y++) {
                        boolean door = z == NEAR && Math.abs(x) <= 1 && y <= 2;
                        put(x, y, z, edge && !door ? wall : air);
                    }
                    boolean corner = (x == -w || x == w) && (z == NEAR || z == back());
                    put(x, WALL_HEIGHT, z, corner ? Blocks.LANTERN.defaultBlockState() : air);
                }
            }
        }

        void spot(int x, int y, int z) {
            spots.add(at(x, y, z));
        }

        void piece(int x, int y, int z, BlockState state) {
            put(x, y, z, state);
            spot(x, y, z);
        }

        void plinth(int x, int y, int z, Top top, int turn) {
            piece(x, y, z, DungeonBlocks.turningPlinths().get(stone.ordinal()).defaultBlockState()
                    .setValue(TurningPlinthBlock.TOP, top).setValue(TurningPlinthBlock.TURN, turn));
        }

        /** A Marked Tile whose glyph faces {@code facing} in the room's frame (up for a floor tile). */
        void tile(int x, int y, int z, Direction facing) {
            piece(x, y, z, DungeonBlocks.markedTiles().get(stone.ordinal()).defaultBlockState().setValue(MarkedTileBlock.FACING, facing));
        }

        /** A Puzzle Lever facing the caller (north in the room's frame), on the back wall or the floor. */
        void lever(int x, int y, int z, AttachFace face, Ways ways) {
            piece(x, y, z, DungeonBlocks.puzzleLevers().get(stone.ordinal()).defaultBlockState()
                    .setValue(PuzzleLeverBlock.FACE, face).setValue(PuzzleLeverBlock.FACING, Direction.NORTH)
                    .setValue(PuzzleLeverBlock.WAYS, ways).setValue(PuzzleLeverBlock.NOTCH, Notch.LEFT));
        }

        void weight(int x, int y, int z, int weight) {
            piece(x, y, z, DungeonBlocks.puzzlePieces().get(stone.ordinal()).defaultBlockState().setValue(PuzzlePieceBlock.KIND, PuzzlePieceBlock.Kind.WEIGHT));
            weights.put(at(x, y, z), weight);
        }

        /** A cut stone (a Puzzle Piece of kind cut); the rule gives it its cells and turn. */
        void cut(int x, int y, int z) {
            piece(x, y, z, DungeonBlocks.puzzlePieces().get(stone.ordinal()).defaultBlockState().setValue(PuzzlePieceBlock.KIND, PuzzlePieceBlock.Kind.CUT));
        }

        /** A vanilla rail of shape {@code shape} in the room's frame (set again after the room, so its neighbours never reshape it). */
        void rail(int x, int y, int z, RailShape shape) {
            piece(x, y, z, Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, shape));
        }

        /** The shard (a Puzzle Piece of kind shard). */
        void shard(int x, int y, int z) {
            piece(x, y, z, DungeonBlocks.puzzlePieces().get(stone.ordinal()).defaultBlockState().setValue(PuzzlePieceBlock.KIND, PuzzlePieceBlock.Kind.SHARD));
        }

        /** A Libation Basin facing the caller; the rule gives it its size and water. */
        void basin(int x, int y, int z) {
            piece(x, y, z, DungeonBlocks.libationBasins().get(stone.ordinal()).defaultBlockState().setValue(LibationBasinBlock.FACING, Direction.NORTH));
        }
    }

    /** The room's walls in each stone. */
    static BlockState wall(Stone stone) {
        return switch (stone) {
            case BLACKSTONE -> Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
            case BASALT -> Blocks.POLISHED_BASALT.defaultBlockState();
            case END_STONE -> Blocks.END_STONE_BRICKS.defaultBlockState();
            default -> Blocks.STONE_BRICKS.defaultBlockState();
        };
    }

    /** The room's floor in each stone. */
    static BlockState floor(Stone stone) {
        return switch (stone) {
            case BLACKSTONE -> Blocks.POLISHED_BLACKSTONE.defaultBlockState();
            case BASALT -> Blocks.SMOOTH_BASALT.defaultBlockState();
            case END_STONE -> Blocks.END_STONE.defaultBlockState();
            default -> Blocks.SMOOTH_STONE.defaultBlockState();
        };
    }

    /** The plan of the room for puzzle {@code id} at {@code origin}, the caller looking {@code facing}, or null for an id with no room. */
    @Nullable
    static Builder plan(String id, BlockPos origin, Direction facing, @Nullable Stone stone) {
        Plan p = PLANS.get(id);
        if (p == null) return null;
        Builder b = new Builder(origin, facing.getAxis().isHorizontal() ? facing : Direction.SOUTH, stone == null ? p.home() : stone, p.halfWidth(), p.depth());
        b.shell();
        p.pieces().accept(b);
        return b;
    }

    /**
     * Builds the room for puzzle {@code id} in front of {@code origin} (the caller's feet), looking {@code facing}, in
     * {@code stone} (null: the puzzle's home stone), registers its copy and rolls its first start. Refused, with nothing
     * changed, for an id with no room or no rule, and where the room would leave the world, overlap a copy, replace a
     * block entity or touch a chunk that is not loaded.
     */
    public static Result build(ServerLevel level, BlockPos origin, Direction facing, String id, @Nullable Stone stone) {
        Builder b = plan(id, origin, facing, stone);
        if (b == null) return Result.refused("No test room for the puzzle " + id + ". Rooms: " + String.join(", ", ids()) + ".");
        PuzzleRule rule = PuzzleRules.rule(id);
        if (rule == null) return Result.refused("The puzzle " + id + " has no rule registered.");
        BoundingBox box = b.box();
        if (box.minY() < level.getMinBuildHeight() || box.maxY() >= level.getMaxBuildHeight()) {
            return Result.refused("The room would leave the world's height here (" + box.minY() + " to " + box.maxY() + ").");
        }
        if (!level.getWorldBorder().isWithinBounds(box.minX(), box.minZ()) || !level.getWorldBorder().isWithinBounds(box.maxX(), box.maxZ())) {
            return Result.refused("The room would cross the world border here.");
        }
        if (!loaded(level, box)) return Result.refused("Part of the room's land is not loaded here.");
        CopyIndex index = CopyIndex.get(level);
        for (DungeonCopy c : index.all()) {
            if (c.box().intersects(box)) return Result.refused("The room would overlap dungeon copy " + c.id() + ".");
        }
        for (Room r : Saved.get(level).rooms()) {
            if (r.box().intersects(box)) return Result.refused("The room would overlap the " + r.puzzle() + " test room.");
        }
        for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            if (level.getBlockEntity(p) != null) return Result.refused("A block entity stands at " + p.toShortString() + " (a chest, a sign, a spawner...): build somewhere else.");
        }
        List<BlockState> old = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) old.add(level.getBlockState(p));
        // the copy first: it is refused (nothing built) if its parts do not fit; its blocks are set with no event, as a structure's
        DungeonCopy copy = index.register(box, false, List.of(), b.at(0, 0, NEAR + 1), List.of(),
                new CopyParts(List.of(), null, null, List.of(), id, b.spots));
        for (Map.Entry<BlockPos, BlockState> e : b.blocks.entrySet()) level.setBlock(e.getKey(), e.getValue(), Block.UPDATE_CLIENTS);
        // a rail set beside another reshapes it as it is placed: every rail is set once more, the same block in its own
        // shape, which runs no placing logic and tells no neighbour (as a structure writes them, D373)
        for (Map.Entry<BlockPos, BlockState> e : b.blocks.entrySet()) {
            if (e.getValue().getBlock() instanceof BaseRailBlock) level.setBlock(e.getKey(), e.getValue(), Block.UPDATE_CLIENTS);
        }
        for (Map.Entry<BlockPos, Integer> e : b.weights.entrySet()) PuzzlePieceBlock.setData(level, e.getKey(), e.getValue(), 0, 0);
        Room room = new Room(copy.id(), id, b.stone, facing, box, List.copyOf(b.spots), old);
        Saved.get(level).add(room);
        CopySeal seal = index.seal(copy.id());
        if (seal != null) {
            try {
                rule.reset(level, copy, seal.seed());
            } catch (RuntimeException e) {
                BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: the puzzle rule {} failed to roll the test room's start in copy {}", id, copy.id(), e);
            }
        }
        return new Result(room, "Built the " + id + " test room in " + name(b.stone) + " (copy " + copy.id() + ", " + box.getXSpan() + " by " + box.getZSpan()
                + "). Stand in it: /dbl_dev seal shows and moves its seal; /dbl_dev puzzle clear takes it away.");
    }

    // ---- clearing --------------------------------------------------------------------------------------------------

    /** The test room {@code at} stands in, else the nearest within {@link #CLEAR_REACH} blocks of it, or null. */
    @Nullable
    public static Room find(ServerLevel level, BlockPos at) {
        Room best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Room r : Saved.get(level).rooms()) {
            if (r.box().isInside(at)) return r;
            double d = distance(r.box(), at);
            if (d <= CLEAR_REACH && d < bestDistance) {
                best = r;
                bestDistance = d;
            }
        }
        return best;
    }

    private static double distance(BoundingBox b, BlockPos p) {
        double dx = Math.max(0, Math.max(b.minX() - p.getX(), p.getX() - b.maxX()));
        double dy = Math.max(0, Math.max(b.minY() - p.getY(), p.getY() - b.maxY()));
        double dz = Math.max(0, Math.max(b.minZ() - p.getZ(), p.getZ() - b.maxZ()));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Clears the test room {@code at} stands in or is nearest to ({@link #find}). */
    public static Result clear(ServerLevel level, BlockPos at) {
        Room r = find(level, at);
        if (r == null) return Result.refused("No puzzle test room here: stand in one, or within " + CLEAR_REACH + " blocks of one, to clear it.");
        return clear(level, r);
    }

    /**
     * Forgets the room's copy and puts back every block the room replaced, then forgets the room. Refused, with nothing
     * changed, while any chunk the room touches is not loaded (nothing is loaded for it).
     */
    public static Result clear(ServerLevel level, Room r) {
        if (!loaded(level, r.box())) return Result.refused("Part of the " + r.puzzle() + " test room's land is not loaded: come nearer to clear it.");
        DungeonCopy copy = CopyIndex.get(level).byId(r.copyId());
        if (copy != null && copy.box().equals(r.box()) && copy.parts().puzzle().equals(r.puzzle())) CopyIndex.get(level).remove(r.copyId());
        BoundingBox b = r.box();
        RailYard.removeCarts(level, AABB.of(b).inflate(1)); // the rail yard's cart goes with its room
        int i = 0;
        for (BlockPos p : BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) {
            BlockState s = i < r.old().size() ? r.old().get(i) : Blocks.AIR.defaultBlockState();
            level.setBlock(p, s, Block.UPDATE_CLIENTS);
            i++;
        }
        Saved.get(level).remove(r);
        return new Result(r, "Cleared the " + r.puzzle() + " test room (copy " + r.copyId() + ") and put back the land it replaced.");
    }

    /** Whether every chunk the box touches is loaded. Nothing is loaded for this. */
    static boolean loaded(ServerLevel level, BoundingBox box) {
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
                if (!level.isLoaded(new BlockPos(cx << 4, box.minY(), cz << 4))) return false;
            }
        }
        return true;
    }

    // ---- the saved rooms -------------------------------------------------------------------------------------------

    /**
     * A built room: its copy, puzzle, stone, the way it faces, its box, its spots in the rule's order, and the blocks it
     * replaced, in the box's order ({@link BlockPos#betweenClosed}).
     */
    public record Room(int copyId, String puzzle, Stone stone, Direction facing, BoundingBox box, List<BlockPos> spots, List<BlockState> old) {
    }

    /** The level's test rooms. Saved with the level so a clear after a restart still puts the land back. */
    static final class Saved extends SavedData {
        private final List<Room> rooms = new ArrayList<>();

        static Saved get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(tag -> load(level, tag), Saved::new, NAME);
        }

        List<Room> rooms() {
            return List.copyOf(rooms);
        }

        void add(Room r) {
            rooms.add(r);
            setDirty();
        }

        void remove(Room r) {
            rooms.remove(r);
            setDirty();
        }

        /** Forgets every room without touching the world (the GameTest server's start: its world is rebuilt per test). */
        void forgetAll() {
            if (rooms.isEmpty()) return;
            rooms.clear();
            setDirty();
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            ListTag list = new ListTag();
            for (Room r : rooms) {
                CompoundTag t = new CompoundTag();
                t.putInt("copy", r.copyId());
                t.putString("puzzle", r.puzzle());
                t.putString("stone", name(r.stone()));
                t.putString("facing", r.facing().getName());
                BoundingBox b = r.box();
                t.put("box", new IntArrayTag(new int[]{b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ()}));
                long[] spots = new long[r.spots().size()];
                for (int i = 0; i < spots.length; i++) spots[i] = r.spots().get(i).asLong();
                t.putLongArray("spots", spots);
                Map<BlockState, Integer> palette = new HashMap<>();
                ListTag states = new ListTag();
                int[] blocks = new int[r.old().size()];
                for (int i = 0; i < blocks.length; i++) {
                    BlockState s = r.old().get(i);
                    Integer k = palette.get(s);
                    if (k == null) {
                        k = palette.size();
                        palette.put(s, k);
                        states.add(NbtUtils.writeBlockState(s));
                    }
                    blocks[i] = k;
                }
                t.put("palette", states);
                t.putIntArray("blocks", blocks);
                list.add(t);
            }
            tag.put("rooms", list);
            return tag;
        }

        static Saved load(ServerLevel level, CompoundTag tag) {
            Saved s = new Saved();
            ListTag list = tag.getList("rooms", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag t = list.getCompound(i);
                int[] b = t.getIntArray("box");
                if (b.length != 6) continue;
                Stone stone = Stone.TEMPLE;
                for (Stone st : Stone.values()) if (name(st).equals(t.getString("stone"))) stone = st;
                Direction facing = Direction.byName(t.getString("facing"));
                ListTag states = t.getList("palette", Tag.TAG_COMPOUND);
                List<BlockState> palette = new ArrayList<>();
                for (int k = 0; k < states.size(); k++) palette.add(NbtUtils.readBlockState(level.holderLookup(Registries.BLOCK), states.getCompound(k)));
                List<BlockState> old = new ArrayList<>();
                for (int k : t.getIntArray("blocks")) old.add(k >= 0 && k < palette.size() ? palette.get(k) : Blocks.AIR.defaultBlockState());
                List<BlockPos> spots = new ArrayList<>();
                for (long l : t.getLongArray("spots")) spots.add(BlockPos.of(l));
                s.rooms.add(new Room(t.getInt("copy"), t.getString("puzzle"), stone, facing == null ? Direction.SOUTH : facing,
                        new BoundingBox(b[0], b[1], b[2], b[3], b[4], b[5]), spots, old));
            }
            return s;
        }
    }
}
