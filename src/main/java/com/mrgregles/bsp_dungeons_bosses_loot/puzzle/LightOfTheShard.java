package com.mrgregles.bsp_dungeons_bosses_loot.puzzle;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlock.Top;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * The light of the shard (relPB on the Reliquary pages; Puzzle Set brief, piece 1; D274), the Turning Plinth's rule: a
 * Totem Shard on a fixed plinth throws its light across a floor of mirror plinths; turned right, the mirrors lead it to
 * the lens, a wall Marked Tile, and the light reaching the lens solves the puzzle ({@link PuzzleAct#solve()}).
 *
 * <p><b>The pieces</b> are what stands at the copy's puzzle spots, read only where loaded: the shard's plinth (a Turning
 * Plinth whose top is the shard; the first one in the spots' order is the source), mirror plinths, and the lens (any
 * Marked Tile at a spot, met face on). The layout is the structure's; only the mirrors' start is rolled.
 *
 * <p><b>A hand</b> on a mirror turns it a quarter, two of its eight steps (D272); a hand on the shard's plinth is refused
 * ("fixed"), and once the puzzle is solved every hand hears that the lens holds the light, until the boss returns.
 *
 * <p><b>The trace</b> ({@link #trace}): the light leaves the shard's plinth the way its top faces
 * ({@link TurningPlinthBlock#front}) and runs block by block across the floor, at the plinths' height, at most
 * {@link #MAX_BLOCKS} blocks and {@link #MAX_MIRRORS} mirrors (D282). A mirror at step s reflects it in the plane at
 * s times 45 degrees; one still turning stops it. It ends at the lens; at any other block whose shape reaches the
 * light's height and is not see-through (the Watcher Statue's list: glass, panes, leaves, iron bars); at the copy's
 * edge; or where a chunk is not loaded (never loaded for this). Players and creatures never stop it. The path goes to the shard plinth's renderer
 * (teal, gold once solved) and gives no light.
 *
 * <p><b>The return</b> ({@link #reset}) rolls a new start from the seal's seed: each mirror to one of its diagonal steps
 * (1, 3, 5 or 7, so a quarter turn always changes the light's way), tried again (at most {@link #TRIES} times) while the
 * light would reach the lens from the start; only loaded plinths turn, the rest catch up when loaded
 * ({@link #catchUp}). Which try was taken is kept per copy in this rule's saved data, never the answer (the answer is
 * the structure's layout). Light that reaches the lens before any hand has turned a mirror since the roll never solves:
 * the mirrors turn to the next try (a start that could not be checked, its room not loaded at the return).
 */
public final class LightOfTheShard implements PuzzleRule {

    @Override
    public void forget(ServerLevel level, int copyId) {
        Starts.get(level).forget(copyId);
    }

    @Override
    public boolean keeps(ServerLevel level, int copyId) {
        return Starts.get(level).has(copyId);
    }
    /** The puzzle's id in a copy's parts. */
    public static final String ID = "light_of_the_shard";
    public static final LightOfTheShard RULE = new LightOfTheShard();
    /** D282: the beam goes at most 24 blocks and 8 mirrors. */
    public static final int MAX_BLOCKS = 24, MAX_MIRRORS = 8;
    /** D272: a hand turns a mirror a quarter, two of its eight steps. */
    public static final int QUARTER = 2;
    /** How many rolls the return tries for a start that does not already reach the lens. */
    public static final int TRIES = 16;
    /** What the light passes as it passes glass: the Watcher Statue's list (D138). */
    public static final TagKey<Block> SEES_THROUGH = BlockTags.create(new ResourceLocation(BspDungeonsBossesLoot.MODID, "watcher_sees_through"));

    private static final double[] COS = {1, Math.sqrt(0.5), 0, -Math.sqrt(0.5), -1, -Math.sqrt(0.5), 0, Math.sqrt(0.5)};
    private static final double[] SIN = {0, Math.sqrt(0.5), 1, Math.sqrt(0.5), 0, -Math.sqrt(0.5), -1, -Math.sqrt(0.5)};

    private LightOfTheShard() {
    }

    public static void register() {
        PuzzleRules.register(ID, RULE);
    }

    // ---- a hand ------------------------------------------------------------------------------------------------------

    @Override
    public void acted(PuzzleAct act) {
        ServerLevel level = act.level();
        BlockState state = level.getBlockState(act.spot());
        if (!(state.getBlock() instanceof TurningPlinthBlock)) return;
        if (act.solved()) {
            act.player().displayClientMessage(Component.translatable("message.bsp_dungeons_bosses_loot.plinth.held"), true);
            return;
        }
        Top top = state.getValue(TurningPlinthBlock.TOP);
        if (top == Top.SHARD) {
            act.player().displayClientMessage(Component.translatable("message.bsp_dungeons_bosses_loot.plinth.fixed"), true);
            level.playSound(null, act.spot(), SoundEvents.STONE_BUTTON_CLICK_OFF, SoundSource.BLOCKS, 0.5F, 0.4F);
            return;
        }
        if (top != Top.MIRROR) return;
        if (!TurningPlinthBlock.turn(level, act.spot(), QUARTER)) return;
        Starts.get(level).turned(act.copy().id(), act.seed());
        show(level, act.copy());
    }

    @Override
    public void look(ServerLevel level, DungeonCopy copy, BlockPos spot) {
        show(level, copy);
    }

    // ---- the return and the catch-up ---------------------------------------------------------------------------------

    @Override
    public void reset(ServerLevel level, DungeonCopy copy, long seed) {
        if (copy.arena()) return; // the pieces stand still in an arena copy (D286)
        roll(level, copy, seed, 0);
    }

    /**
     * Turns the loaded mirrors to the first start from try {@code firstTry} on whose light does not reach the lens (with
     * the loaded plinths: when the shard's plinth is not loaded no try is checked and {@code firstTry} is taken), keeps
     * the try for the catch-up, lights the plinths teal and the lens dark, and shows the light (never rolling again).
     */
    private void roll(ServerLevel level, DungeonCopy copy, long seed, int firstTry) {
        Map<BlockPos, BlockState> loaded = loadedSpots(level, copy);
        BlockPos source = source(copy, loaded);
        int chosen = firstTry;
        if (source != null) {
            for (int tryNo = firstTry; tryNo < firstTry + TRIES; tryNo++) {
                final int t = tryNo;
                Trace start = trace(level, copy, source, p -> {
                    BlockState s = loaded.get(p);
                    if (s != null && s.getBlock() instanceof TurningPlinthBlock && s.getValue(TurningPlinthBlock.TOP) == Top.MIRROR) {
                        return s.setValue(TurningPlinthBlock.TURN, startStep(seed, t, p));
                    }
                    return s;
                }, p -> false);
                chosen = tryNo;
                if (!start.hit()) break;
            }
        }
        Starts.get(level).put(copy.id(), seed, chosen, false);
        for (Map.Entry<BlockPos, BlockState> e : loaded.entrySet()) {
            BlockState s = e.getValue();
            if (s.getBlock() instanceof TurningPlinthBlock) {
                if (s.getValue(TurningPlinthBlock.TOP) == Top.MIRROR) TurningPlinthBlock.turnTo(level, e.getKey(), startStep(seed, chosen, e.getKey()), seed);
                else TurningPlinthBlock.turnTo(level, e.getKey(), s.getValue(TurningPlinthBlock.TURN), seed);
                TurningPlinthBlock.setLight(level, e.getKey(), TurningPlinthBlock.Light.LIT);
            } else if (s.getBlock() instanceof MarkedTileBlock) {
                MarkedTileBlock.setLight(level, e.getKey(), MarkedTileBlock.Light.DIM);
            }
        }
        show(level, copy, false);
    }

    @Override
    public void catchUp(ServerLevel level, DungeonCopy copy, BlockPos spot, long seed) {
        BlockState s = level.getBlockState(spot);
        if (s.getBlock() instanceof TurningPlinthBlock && s.getValue(TurningPlinthBlock.TOP) == Top.MIRROR) {
            TurningPlinthBlock.turnTo(level, spot, startStep(seed, Starts.get(level).tryFor(copy.id(), seed), spot), seed);
        }
        show(level, copy);
    }

    /**
     * The start step of the mirror at {@code pos} for the roll {@code seed}, try {@code tryNo}: one of the diagonal steps
     * 1, 3, 5 and 7, so a quarter turn always changes which way the mirror sends the light.
     */
    public static int startStep(long seed, int tryNo, BlockPos pos) {
        long h = seed ^ (pos.asLong() * 0x9E3779B97F4A7C15L) ^ ((long) tryNo * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        return 1 + 2 * (int) (h & 3);
    }

    // ---- what the copy shows -----------------------------------------------------------------------------------------

    void show(ServerLevel level, DungeonCopy copy) {
        show(level, copy, true);
    }

    /**
     * Traces the light from the copy's loaded shard plinth, sends its path to that plinth, sets the plinths' and the
     * lens's lights, and solves the puzzle the first time the light reaches the lens after a hand has turned a mirror
     * since the roll. Light that reaches the lens before any hand is the start doing it (a start that could not be
     * checked when it was rolled, its room not loaded, or a new copy's first start): then, if {@code mayRoll}, the
     * mirrors turn to the next try instead, and the puzzle stays unsolved.
     */
    private void show(ServerLevel level, DungeonCopy copy, boolean mayRoll) {
        if (copy.arena()) return;
        Map<BlockPos, BlockState> loaded = loadedSpots(level, copy);
        BlockPos source = source(copy, loaded);
        CopySeal seal = CopyIndex.get(level).seal(copy.id());
        boolean solved = seal != null && seal.puzzleSolved();
        Trace t = null;
        if (source != null) {
            t = trace(level, copy, source, loaded::get, p -> TurningPlinthBlock.isTurning(level, p));
            if (t.hit() && !solved && seal != null) {
                Starts starts = Starts.get(level);
                if (mayRoll && !starts.wasTurned(copy.id(), seal.seed())) {
                    roll(level, copy, seal.seed(), starts.tryFor(copy.id(), seal.seed()) + 1);
                    return;
                }
                CopySeals.puzzleSolved(level, copy.id()); // as PuzzleAct.solve(), with or without a hand
                solved = true;
                BlockPos lens = t.lens();
                level.playSound(null, lens, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.2F, 1.2F);
                level.playSound(null, lens, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.0F, 1.2F);
            }
            TurningPlinthBlock.setBeam(level, source, t.path());
        }
        TurningPlinthBlock.Light plinths = solved ? TurningPlinthBlock.Light.SOLVED : TurningPlinthBlock.Light.LIT;
        for (Map.Entry<BlockPos, BlockState> e : loaded.entrySet()) {
            if (e.getValue().getBlock() instanceof TurningPlinthBlock) TurningPlinthBlock.setLight(level, e.getKey(), plinths);
        }
        if (t != null && t.hit() && solved) MarkedTileBlock.setLight(level, t.lens(), MarkedTileBlock.Light.SOLVED);
    }

    /** The copy's puzzle spots whose blocks are loaded, with their blocks, in the spots' order. Nothing is loaded for this. */
    private static Map<BlockPos, BlockState> loadedSpots(ServerLevel level, DungeonCopy copy) {
        Map<BlockPos, BlockState> out = new LinkedHashMap<>();
        for (BlockPos p : copy.parts().puzzleSpots()) {
            if (level.isLoaded(p)) out.put(p, level.getBlockState(p));
        }
        return out;
    }

    /** The first shard plinth among the loaded spots, or null. */
    @Nullable
    private static BlockPos source(DungeonCopy copy, Map<BlockPos, BlockState> loaded) {
        for (Map.Entry<BlockPos, BlockState> e : loaded.entrySet()) {
            BlockState s = e.getValue();
            if (s.getBlock() instanceof TurningPlinthBlock && s.getValue(TurningPlinthBlock.TOP) == Top.SHARD) return e.getKey();
        }
        return null;
    }

    // ---- the trace ---------------------------------------------------------------------------------------------------

    /**
     * Where the light went: its points as {x, z} pairs in half blocks from the source's middle (the source, each mirror,
     * the end), whether it reached a lens, and which.
     */
    public record Trace(int[] path, boolean hit, @Nullable BlockPos lens, int mirrors, int blocks) {
    }

    /**
     * Traces the light from {@code source}. {@code spot} gives the block at a puzzle spot as the rule sees it (null where
     * not loaded or no spot's block is known); other blocks are read from the level only where loaded. {@code turning}
     * says whether the plinth at a spot is still turning (its light stops there).
     */
    public static Trace trace(ServerLevel level, DungeonCopy copy, BlockPos source, Function<BlockPos, BlockState> spot,
                              Predicate<BlockPos> turning) {
        List<Integer> pts = new ArrayList<>();
        pts.add(0);
        pts.add(0);
        BlockState src = spot.apply(source);
        if (src == null || !(src.getBlock() instanceof TurningPlinthBlock)) return new Trace(new int[0], false, null, 0, 0);
        int[] d = TurningPlinthBlock.front(src.getValue(TurningPlinthBlock.TURN));
        int dx = d[0], dz = d[1];
        BlockPos at = source;
        int mirrors = 0, blocks = 0;
        while (true) {
            if (blocks >= MAX_BLOCKS) return end(pts, source, at, 0, 0, false, null, mirrors, blocks);
            BlockPos next = at.offset(dx, 0, dz);
            if (!copy.box().isInside(next) || !level.isLoaded(next)) return end(pts, source, at, 0, 0, false, null, mirrors, blocks);
            blocks++;
            at = next;
            boolean isSpot = copy.parts().isPuzzleSpot(at);
            BlockState s = isSpot ? spot.apply(at) : level.getBlockState(at);
            if (s == null) return end(pts, source, at, -dx, -dz, false, null, mirrors, blocks);
            if (isSpot && s.getBlock() instanceof TurningPlinthBlock && s.getValue(TurningPlinthBlock.TOP) == Top.MIRROR) {
                if (mirrors >= MAX_MIRRORS || turning.test(at)) return end(pts, source, at, 0, 0, false, null, mirrors, blocks);
                mirrors++;
                addPoint(pts, source, at, 0, 0);
                int step = s.getValue(TurningPlinthBlock.TURN);
                double c = COS[step], sn = SIN[step], dot = dx * c + dz * sn;
                int nx = (int) Math.round(2 * dot * c - dx), nz = (int) Math.round(2 * dot * sn - dz);
                dx = nx;
                dz = nz;
                continue;
            }
            if (isSpot && s.getBlock() instanceof MarkedTileBlock && facesLight(s, dx, dz)) {
                return end(pts, source, at, -dx, -dz, true, at, mirrors, blocks);
            }
            if (blocks(level, at, s)) return end(pts, source, at, -dx, -dz, false, null, mirrors, blocks);
        }
    }

    /** Whether a Marked Tile in {@code s} faces the light coming along (dx, dz): its glyph turned toward where it comes from. */
    private static boolean facesLight(BlockState s, int dx, int dz) {
        Direction f = s.getValue(MarkedTileBlock.FACING);
        return f.getAxis().isHorizontal() && f.getStepX() == -dx && f.getStepZ() == -dz;
    }

    /**
     * Whether the block {@code s} at {@code pos} stops the light: it is not see-through and its shape reaches the light's
     * height ({@link TurningPlinthBlock#BEAM_Y}), so a carpet or a bottom slab under the light lets it pass.
     */
    private static boolean blocks(ServerLevel level, BlockPos pos, BlockState s) {
        if (s.isAir() || s.is(SEES_THROUGH)) return false;
        VoxelShape shape = s.getCollisionShape(level, pos);
        if (shape.isEmpty()) return false;
        return shape.min(Direction.Axis.Y) <= TurningPlinthBlock.BEAM_Y && shape.max(Direction.Axis.Y) >= TurningPlinthBlock.BEAM_Y;
    }

    private static void addPoint(List<Integer> pts, BlockPos source, BlockPos at, int hx, int hz) {
        pts.add(2 * (at.getX() - source.getX()) + hx);
        pts.add(2 * (at.getZ() - source.getZ()) + hz);
    }

    /** The trace's end at {@code at}, moved half a block by (hx, hz) (to the face the light met). */
    private static Trace end(List<Integer> pts, BlockPos source, BlockPos at, int hx, int hz, boolean hit, @Nullable BlockPos lens, int mirrors, int blocks) {
        if (!at.equals(source) || hx != 0 || hz != 0) addPoint(pts, source, at, hx, hz);
        int[] out = new int[pts.size()];
        for (int i = 0; i < out.length; i++) out[i] = pts.get(i);
        return new Trace(out, hit, lens, mirrors, blocks);
    }

    // ---- which try each copy's start took ----------------------------------------------------------------------------

    /**
     * Per copy, the roll (a check value of the seal's seed), the try its start took ({@link #roll}), so a mirror loaded
     * later catches up to the same start, and whether a hand has turned a mirror since. Saved with the level; an entry
     * for a copy that is gone, or for an old roll, is never read.
     */
    static final class Starts extends SavedData {
        static final String NAME = BspDungeonsBossesLoot.MODID + "_light_of_the_shard";
        private final Map<Integer, long[]> byCopy = new HashMap<>();

        static Starts get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(Starts::load, Starts::new, NAME);
        }

        /** Drops the copy's entry (D349): its copy was removed. */
        void forget(int copyId) {
            if (byCopy.remove(copyId) != null) setDirty();
        }

        boolean has(int copyId) {
            return byCopy.containsKey(copyId);
        }

        void put(int copyId, long seed, int tryNo, boolean turned) {
            long[] v = {TurningPlinthBlockEntity.rollOf(seed), tryNo, turned ? 1 : 0};
            long[] old = byCopy.put(copyId, v);
            if (old == null || !java.util.Arrays.equals(old, v)) setDirty();
        }

        /** A hand turned a mirror of copy {@code copyId} during roll {@code seed}. */
        void turned(int copyId, long seed) {
            put(copyId, seed, tryFor(copyId, seed), true);
        }

        /** Whether a hand has turned a mirror of copy {@code copyId} since roll {@code seed} was rolled. */
        boolean wasTurned(int copyId, long seed) {
            long[] v = byCopy.get(copyId);
            return v != null && v[0] == TurningPlinthBlockEntity.rollOf(seed) && v[2] != 0;
        }

        /** The try the start of roll {@code seed} took in copy {@code copyId}; 0 when the rule never rolled it (a new copy). */
        int tryFor(int copyId, long seed) {
            long[] v = byCopy.get(copyId);
            return v != null && v[0] == TurningPlinthBlockEntity.rollOf(seed) ? (int) v[1] : 0;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            ListTag list = new ListTag();
            for (Map.Entry<Integer, long[]> e : byCopy.entrySet()) {
                CompoundTag t = new CompoundTag();
                t.putInt("copy", e.getKey());
                t.putInt("roll", (int) e.getValue()[0]);
                t.putInt("try", (int) e.getValue()[1]);
                t.putBoolean("turned", e.getValue()[2] != 0);
                list.add(t);
            }
            tag.put("starts", list);
            return tag;
        }

        static Starts load(CompoundTag tag) {
            Starts s = new Starts();
            ListTag list = tag.getList("starts", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag t = list.getCompound(i);
                s.byCopy.put(t.getInt("copy"), new long[]{t.getInt("roll"), t.getInt("try"), t.getBoolean("turned") ? 1 : 0});
            }
            return s;
        }
    }
}
