package com.mrgregles.bsp_dungeons_bosses_loot.puzzle;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock.Light;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * The bell peal (relPD on the First Reliquary's page; D561 to D565): a hymn board shows five notes; five vanilla bells,
 * each a pitch of its own in a rolled order, must be rung in the hymn's order.
 *
 * <p><b>The room</b> is the copy's puzzle spots in this order (what the structures set): the hymn's 25 wall tiles, row by
 * row from the top (the top row the highest note), each row from the board's left; then the five bells; then one Marked
 * Tile for each bell, in the bells' order. A copy with any other number of spots shows nothing and answers nothing. The
 * board may stand far from the bells (the bell tower): each tile is set when it is loaded, and a ring counts while the
 * five bells and their tiles are loaded. Nothing is loaded for this.
 *
 * <p><b>The roll</b> ({@link #roll}, the page's roll): the bells' notes are the five notes shuffled; the hymn is five notes,
 * at least three of them different, never one note twice in a row. Note 0 is the highest. Five of the tile's sixteen
 * glyphs are rolled too (D561): each row of the board carries its note's glyph, and each bell's tile its bell's.
 *
 * <p><b>What shows:</b> in each column of the board, the tile of that note glows pale, teal once rung; the bells' tiles
 * are dim. A bell sounds its note (vanilla's bell sound at five pitches, D562). All gold once solved.
 *
 * <p><b>A ring</b> by a player's hand is the only one that reaches a puzzle bell (the bell mixin, D563): redstone, arrows
 * and tridents are silenced there. A bell ignores rings for {@link #QUIET_TICKS} after one (D565). A creative player's
 * ring sounds and swings and counts nothing (D218). The bell of the next note is a step on; the fifth solves the puzzle
 * ({@link CopySeals#puzzleSolved}) with a full peal. Any other bell is wrong (D564): every bell's tile red for a second, the
 * rung notes pale again, the peal starts over; the wrong bell is never the first note.
 *
 * <p><b>The return</b> ({@link #reset}) rolls anew and shows the loaded tiles; the rest are shown as their chunks load
 * ({@link TileCatchUp}, D560). The notes rung are kept per copy in saved data. In an arena copy the bells are vanilla bells
 * and the tiles stand still (D286).
 */
public final class BellPeal implements PuzzleRule {
    public static final String ID = "bell_peal";
    public static final BellPeal RULE = new BellPeal();
    /** The notes (and bells), the hymn's length, the board's tiles, and every spot. */
    public static final int NOTES = 5, HYMN = 5, BOARD = NOTES * HYMN, SPOTS = BOARD + 2 * NOTES;
    /** The first bell's spot, and the first bell tile's. */
    public static final int BELLS_AT = BOARD, BELL_TILES_AT = BOARD + NOTES;
    /** How long a bell ignores rings after one (D565: half a second). */
    public static final int QUIET_TICKS = 10;
    /** Each note's pitch, note 0 the highest (D562: pentatonic steps on the bell sound). */
    private static final float[] PITCH = {1.18F, 1.05F, 0.88F, 0.79F, 0.7F};
    public static final String DATA = BspDungeonsBossesLoot.MODID + "_bell_peal";
    private static final long SALT = 0x6265_6C6C_5065_616CL;

    /** When each bell last rang, by level and spot (memory only; a bell rung more than {@link #QUIET_TICKS} ago is dropped). */
    private static final Map<ResourceKey<Level>, Map<Long, Long>> RUNG = new HashMap<>();

    private BellPeal() {
    }

    public static void register() {
        PuzzleRules.register(ID, RULE);
        TileCatchUp.register(ID, RULE::show);
    }

    /** A roll: each bell's note, the hymn's notes, and each note's glyph. */
    public record Roll(int[] bells, int[] hymn, int[] glyphs) {
    }

    /** The roll of seed {@code seed}, as the page rolls it, with five of the sixteen glyphs (D561). */
    public static Roll roll(long seed) {
        Random r = new Random(seed ^ SALT);
        List<Integer> notes = new ArrayList<>(List.of(0, 1, 2, 3, 4));
        Collections.shuffle(notes, r);
        int[] bells = new int[NOTES];
        for (int i = 0; i < NOTES; i++) bells[i] = notes.get(i);
        int[] hymn = new int[HYMN];
        while (true) {
            for (int i = 0; i < HYMN; i++) hymn[i] = r.nextInt(NOTES);
            Set<Integer> distinct = new HashSet<>();
            boolean repeats = false;
            for (int i = 0; i < HYMN; i++) {
                distinct.add(hymn[i]);
                if (i > 0 && hymn[i] == hymn[i - 1]) repeats = true;
            }
            if (distinct.size() >= 3 && !repeats) break;
        }
        List<Integer> all = new ArrayList<>();
        for (int g = 0; g < MarkedTileBlock.GLYPHS; g++) all.add(g);
        Collections.shuffle(all, r);
        int[] glyphs = new int[NOTES];
        for (int i = 0; i < NOTES; i++) glyphs[i] = all.get(i);
        return new Roll(bells, hymn, glyphs);
    }

    /** The pitch note {@code note} sounds at. */
    public static float pitch(int note) {
        return PITCH[note];
    }

    /** The copy's notes rung in roll {@code seed} (the GameTests). */
    public static int notesRung(ServerLevel level, int copyId, long seed) {
        return (int) TileProgress.get(level, DATA).of(copyId, seed);
    }

    // ---- a bell ----------------------------------------------------------------------------------------------------

    /**
     * The working copy whose bell stands at {@code pos}: a copy that is no arena copy, of this puzzle, laid as this rule
     * reads it, with a bell at that spot; else null. Memory only.
     */
    @Nullable
    private static DungeonCopy bellCopy(ServerLevel level, BlockPos pos) {
        DungeonCopy copy = CopyIndex.get(level).protectedCopy(pos);
        if (copy == null || copy.arena() || !ID.equals(copy.parts().puzzle())) return null;
        List<BlockPos> spots = copy.parts().puzzleSpots();
        if (spots.size() != SPOTS) return null;
        int i = spots.indexOf(pos);
        return i >= BELLS_AT && i < BELLS_AT + NOTES ? copy : null;
    }

    /** Whether the bell at {@code pos} is a working puzzle bell, where only a hand rings it (the bell mixin). */
    public static boolean isPuzzleBell(ServerLevel level, BlockPos pos) {
        return bellCopy(level, pos) != null;
    }

    /**
     * {@code player}'s hand rings the puzzle bell at {@code pos} from {@code side} (the bell mixin, after the game's own
     * check that the hit may ring it). A bell rung less than {@link #QUIET_TICKS} ago ignores it (D565). Otherwise the bell
     * swings and sounds its note, as vanilla's ring does at its own pitch, and a player who counts (D218) is reported to the
     * copy's rule. Returns whether it rang.
     */
    public static boolean ring(ServerLevel level, BlockPos pos, Player player, @Nullable Direction side) {
        DungeonCopy copy = bellCopy(level, pos);
        CopySeal seal = copy == null ? null : CopyIndex.get(level).seal(copy.id());
        if (seal == null) return false;
        long now = level.getGameTime();
        Map<Long, Long> rung = RUNG.computeIfAbsent(level.dimension(), k -> new HashMap<>());
        Long last = rung.get(pos.asLong());
        if (last != null && now - last >= 0 && now - last < QUIET_TICKS) return false;
        rung.values().removeIf(t -> now - t >= QUIET_TICKS || now < t);
        rung.put(pos.asLong(), now);
        int bell = copy.parts().puzzleSpots().indexOf(pos) - BELLS_AT;
        int note = roll(seal.seed()).bells()[bell];
        if (level.getBlockEntity(pos) instanceof BellBlockEntity be) {
            be.onHit(side == null ? level.getBlockState(pos).getValue(net.minecraft.world.level.block.BellBlock.FACING) : side);
        }
        level.playSound(null, pos, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2.0F, pitch(note));
        level.gameEvent(player, GameEvent.BLOCK_CHANGE, pos);
        player.awardStat(Stats.BELL_RING);
        if (MarkedTileBlock.counts(player)) PuzzleRules.report(level, player, pos);
        return true;
    }

    /** Forgets when the bell at {@code pos} last rang (the GameTests, so a test's ring is not ignored as the one before). */
    public static void quiet(ServerLevel level, BlockPos pos) {
        Map<Long, Long> rung = RUNG.get(level.dimension());
        if (rung != null) rung.remove(pos.asLong());
    }

    // ---- a note ----------------------------------------------------------------------------------------------------

    @Override
    public void acted(PuzzleAct act) {
        ServerLevel level = act.level();
        DungeonCopy copy = act.copy();
        List<BlockPos> spots = copy.parts().puzzleSpots();
        if (copy.arena() || spots.size() != SPOTS) return;
        int bell = spots.indexOf(act.spot()) - BELLS_AT;
        if (bell < 0 || bell >= NOTES || !bellsLoaded(level, spots)) return; // a hand on a tile, or the bells not all loaded
        show(level, copy);
        if (act.solved()) return;
        Roll roll = roll(act.seed());
        TileProgress data = TileProgress.get(level, DATA);
        int rung = (int) data.of(copy.id(), act.seed());
        if (rung >= HYMN) return;
        if (roll.bells()[bell] == roll.hymn()[rung]) {
            rung++;
            data.put(copy.id(), act.seed(), rung);
            if (rung == HYMN) {
                CopySeals.puzzleSolved(level, copy.id());
                for (int n = 0; n < NOTES; n++) {
                    level.playSound(null, spots.get(BELLS_AT + n), SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 1.5F, pitch(roll.bells()[n]));
                }
                level.playSound(null, act.spot(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.2F, 1.2F);
            }
            show(level, copy);
        } else {
            data.put(copy.id(), act.seed(), 0L);
            show(level, copy);
            for (int i = 0; i < NOTES; i++) MarkedTileBlock.setLight(level, spots.get(BELL_TILES_AT + i), Light.WRONG);
            level.playSound(null, act.spot(), SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.BLOCKS, 0.8F, 0.6F);
        }
    }

    private static boolean bellsLoaded(ServerLevel level, List<BlockPos> spots) {
        for (int i = BELLS_AT; i < SPOTS; i++) if (!level.isLoaded(spots.get(i))) return false;
        return true;
    }

    // ---- the return ------------------------------------------------------------------------------------------------

    @Override
    public void reset(ServerLevel level, DungeonCopy copy, long seed) {
        if (copy.arena()) return; // the tiles stand still in an arena copy (D286)
        TileProgress.get(level, DATA).put(copy.id(), seed, 0L);
        show(level, copy);
    }

    @Override
    public void forget(ServerLevel level, int copyId) {
        TileProgress.get(level, DATA).forget(copyId);
    }

    @Override
    public boolean keeps(ServerLevel level, int copyId) {
        return TileProgress.get(level, DATA).has(copyId);
    }

    // ---- what the copy shows ---------------------------------------------------------------------------------------

    /**
     * Sets every loaded tile of the copy for the seal's roll and the notes rung: each board row's glyph, each column's note
     * pale (teal once rung), the bells' tiles their bells' glyphs, dim (a tile still red from a wrong bell is left to go dim
     * by itself); all the notes and the bells' tiles gold once solved. Idempotent; nothing is loaded.
     */
    void show(ServerLevel level, DungeonCopy copy) {
        List<BlockPos> spots = copy.parts().puzzleSpots();
        CopySeal seal = CopyIndex.get(level).seal(copy.id());
        if (copy.arena() || seal == null || spots.size() != SPOTS) return;
        boolean solved = seal.puzzleSolved();
        Roll roll = roll(seal.seed());
        int rung = (int) TileProgress.get(level, DATA).of(copy.id(), seal.seed());
        for (int row = 0; row < NOTES; row++) {
            for (int col = 0; col < HYMN; col++) {
                BlockPos tile = spots.get(row * HYMN + col);
                MarkedTileBlock.setGlyph(level, tile, roll.glyphs()[row]);
                Light want = roll.hymn()[col] != row ? Light.DIM : solved ? Light.SOLVED : col < rung ? Light.LIT : Light.HALF;
                MarkedTileBlock.setLight(level, tile, want);
            }
        }
        for (int i = 0; i < NOTES; i++) {
            BlockPos tile = spots.get(BELL_TILES_AT + i);
            MarkedTileBlock.setGlyph(level, tile, roll.glyphs()[roll.bells()[i]]);
            Light want = solved ? Light.SOLVED : Light.DIM;
            if (want == Light.DIM && level.isLoaded(tile) && isWrong(level.getBlockState(tile))) continue;
            MarkedTileBlock.setLight(level, tile, want);
        }
    }

    private static boolean isWrong(BlockState s) {
        return s.getBlock() instanceof MarkedTileBlock && s.getValue(MarkedTileBlock.LIGHT) == Light.WRONG;
    }
}
