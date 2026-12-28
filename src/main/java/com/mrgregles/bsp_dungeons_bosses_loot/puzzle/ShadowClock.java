package com.mrgregles.bsp_dungeons_bosses_loot.puzzle;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock.Light;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * The shadow clock (relPG on the Shard Circle's page; D594, D595): twelve floor Marked Tiles, the stones, stand in a
 * ring round a gnomon (a vanilla block the structure sets, no spot); a tablet of three wall tiles, hidden away in the
 * dungeon, shows where the sun stands at three hours. The shard (a Puzzle Piece) laid on the stone where the gnomon's
 * shadow falls at each hour, opposite the sun, in order, solves the puzzle.
 *
 * <p><b>The room</b> is the copy's puzzle spots in this order (what the structures set): the twelve stones, clockwise
 * (seen from above) from the copy's north stone; the tablet's three wall tiles, hours I, II and III; the twelve spots
 * over the stones, in the stones' order, each directly above its stone; and the cradle, where the shard rests at the
 * roll. The shard is the one Puzzle Piece on those thirteen spots. A copy with any other number of spots, or a spot over
 * a stone not above it, shows nothing and answers nothing. A hand counts only while the stones, their spots and the
 * cradle are loaded; the tablet may stand far away and is set when it is loaded. Nothing is loaded for this.
 *
 * <p><b>The roll</b> ({@link #roll}) gives each stone its own glyph (twelve of the sixteen, shuffled, D594) and the sun
 * three different stones, one per hour (the page's roll). The tablet's tile for each hour shows the glyph of the stone
 * under the sun then, teal; the shadow falls on the stone opposite, six on.
 *
 * <p><b>A hand</b> on the shard lifts it, on the lifted shard sets it back down where it lies, and while it is held on a
 * free spot of the room sets it there in a 0.6 s arc (as the Puzzle Piece's other rules). Set on the next hour's shadow
 * stone, the hour is kept and the stone glows teal; the third solves ({@link CopySeals#puzzleSolved}): the three stones
 * and the tablet gold until the boss returns, and later hands only hear that it holds. Set on any other stone, the hours
 * start again (D595): every stone red for a second, and the shard stays where it was laid; a wrong stone never counts as
 * the first hour. Set in the cradle, nothing is kept or lost.
 *
 * <p><b>The return</b> ({@link #reset}) rolls anew, sends the shard to its cradle (ending its lift) and clears the hours,
 * once the room is loaded; a room not all loaded then is sent back as soon as it is, by the shard's own catch-up. The
 * hours are kept per copy in saved data. In an arena copy the pieces stand still (D286).
 */
public final class ShadowClock implements PuzzleRule {
    public static final String ID = "shadow_clock";
    public static final ShadowClock RULE = new ShadowClock();
    /** The stones, the hours, and every spot. */
    public static final int STONES = 12, HOURS = 3, SPOTS = STONES + HOURS + STONES + 1;
    /** Where each part of the room starts in the spots' order. */
    public static final int TABLET = STONES, OVER = STONES + HOURS, CRADLE = OVER + STONES;
    public static final String DATA = BspDungeonsBossesLoot.MODID + "_shadow_clock";
    private static final long SALT = 0x5368_6164_436C_6F6BL;
    static final String HELD = "message.bsp_dungeons_bosses_loot.clock.held";

    private ShadowClock() {
    }

    public static void register() {
        PuzzleRules.register(ID, RULE);
        TileCatchUp.register(ID, RULE::show);
    }

    /** A roll: each stone's glyph (in the stones' order) and the sun's stone at each hour. */
    public record Roll(int[] glyphs, int[] suns) {
        /** The stone the shadow falls on at hour {@code hour} (0 to 2): opposite the sun. */
        public int shadow(int hour) {
            return (suns[hour] + STONES / 2) % STONES;
        }
    }

    /** The roll of seed {@code seed}: twelve of the sixteen glyphs on the stones, and three different stones for the sun. */
    public static Roll roll(long seed) {
        Random r = new Random(seed ^ SALT);
        List<Integer> all = new ArrayList<>();
        for (int g = 0; g < MarkedTileBlock.GLYPHS; g++) all.add(g);
        Collections.shuffle(all, r);
        int[] glyphs = new int[STONES];
        for (int i = 0; i < STONES; i++) glyphs[i] = all.get(i);
        List<Integer> stones = new ArrayList<>();
        for (int i = 0; i < STONES; i++) stones.add(i);
        Collections.shuffle(stones, r);
        return new Roll(glyphs, new int[]{stones.get(0), stones.get(1), stones.get(2)});
    }

    /** The copy's hours kept in roll {@code seed} (the GameTests). */
    public static int hoursOf(ServerLevel level, int copyId, long seed) {
        return (int) TileProgress.get(level, DATA).of(copyId, seed);
    }

    // ---- a hand ----------------------------------------------------------------------------------------------------

    @Override
    public void acted(PuzzleAct act) {
        ServerLevel level = act.level();
        DungeonCopy copy = act.copy();
        Room room = Room.read(level, copy);
        if (room == null || homeIfBehind(level, copy, room, act.seed())) return;
        int k = room.spots.indexOf(act.spot());
        if (k < OVER) return; // a step on a stone, a hand on the tablet
        Player player = act.player();
        if (act.solved()) {
            say(player, HELD);
            return;
        }
        BlockPos spot = act.spot();
        if (spot.equals(room.shard)) {
            Player holder = PuzzlePieceBlock.holder(level, spot);
            if (holder == player) PuzzlePieceBlock.setDown(level, spot);
            else if (holder != null) say(player, Counterweights.OTHER);
            else if (!PuzzlePieceBlock.lift(level, spot, player)) say(player, Counterweights.TAKEN);
            return;
        }
        if (room.shard == null || !room.shard.equals(PuzzlePieceBlock.held(level, player))) return;
        if (!PuzzlePieceBlock.free(level, spot)) {
            say(player, Counterweights.BLOCKED);
            return;
        }
        if (!PuzzlePieceBlock.move(level, room.shard, spot) || k == CRADLE) return;
        int stone = k - OVER;
        Roll roll = roll(act.seed());
        TileProgress data = TileProgress.get(level, DATA);
        int hours = (int) data.of(copy.id(), act.seed());
        BlockPos tile = room.spots.get(stone);
        if (hours < HOURS && stone == roll.shadow(hours)) {
            hours++;
            data.put(copy.id(), act.seed(), hours);
            if (hours == HOURS) {
                CopySeals.puzzleSolved(level, copy.id());
                level.playSound(null, tile, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.2F, 1.2F);
                level.playSound(null, tile, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.0F, 1.2F);
            } else {
                level.playSound(null, tile, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.6F, 0.8F + 0.15F * hours);
            }
            show(level, copy);
        } else {
            data.put(copy.id(), act.seed(), 0L);
            for (int i = 0; i < STONES; i++) MarkedTileBlock.setLight(level, room.spots.get(i), Light.WRONG);
            level.playSound(null, tile, SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.BLOCKS, 0.8F, 0.6F);
        }
    }

    private static void say(Player player, String key) {
        player.displayClientMessage(Component.translatable(key), true);
    }

    @Override
    public void look(ServerLevel level, DungeonCopy copy, BlockPos spot) {
        show(level, copy);
    }

    // ---- the return and the catch-up -------------------------------------------------------------------------------

    @Override
    public void reset(ServerLevel level, DungeonCopy copy, long seed) {
        if (copy.arena()) return; // the pieces stand still in an arena copy (D286)
        TileProgress.get(level, DATA).put(copy.id(), seed, 0L);
        Room room = Room.read(level, copy);
        if (room != null) sendHome(level, copy, room, seed);
        else show(level, copy);
    }

    @Override
    public void catchUp(ServerLevel level, DungeonCopy copy, BlockPos spot, long seed) {
        Room room = Room.read(level, copy);
        if (room != null && !homeIfBehind(level, copy, room, seed)) show(level, copy);
    }

    /** With the room read: if the shard was not sent home for the roll {@code seed}, sends it home for it. */
    private boolean homeIfBehind(ServerLevel level, DungeonCopy copy, Room room, long seed) {
        if (room.shard == null || piece(level, room.shard).roll() == TurningPlinthBlockEntity.rollOf(seed)) return false;
        sendHome(level, copy, room, seed);
        return true;
    }

    private static PuzzlePieceBlockEntity piece(ServerLevel level, BlockPos p) {
        return (PuzzlePieceBlockEntity) level.getBlockEntity(p);
    }

    /**
     * Sends the shard to the cradle for the roll {@code seed}: its lift ends, and it is taken up and set in the cradle
     * unless it lies there already or the cradle holds a block with a block entity (then it stays where it is). It keeps
     * the roll; the hours are cleared and the room shown.
     */
    private void sendHome(ServerLevel level, DungeonCopy copy, Room room, long seed) {
        BlockPos at = room.shard;
        if (at != null) {
            PuzzlePieceBlock.setDown(level, at);
            BlockPos cradle = room.spots.get(CRADLE);
            if (!at.equals(cradle) && !level.getBlockState(cradle).hasBlockEntity()) {
                PuzzlePieceBlock.Carried c = PuzzlePieceBlock.carry(level, at);
                PuzzlePieceBlock.set(level, cradle, c, at);
                at = cradle;
            }
            PuzzlePieceBlockEntity be = piece(level, at);
            be.setHome(cradle);
            be.setRoll(seed);
        }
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
     * Sets every loaded tile of the copy for the seal's roll and the kept hours: each stone its glyph, the kept hours'
     * shadow stones teal and the rest dim (a stone still red from a wrong stone is left to go dim by itself); the tablet
     * the sun's glyphs, teal; the three shadow stones and the tablet gold once solved. Idempotent; nothing is loaded.
     */
    void show(ServerLevel level, DungeonCopy copy) {
        List<BlockPos> spots = copy.parts().puzzleSpots();
        CopySeal seal = CopyIndex.get(level).seal(copy.id());
        if (copy.arena() || seal == null || !laid(spots)) return;
        boolean solved = seal.puzzleSolved();
        Roll roll = roll(seal.seed());
        int hours = solved ? HOURS : (int) TileProgress.get(level, DATA).of(copy.id(), seal.seed());
        for (int i = 0; i < STONES; i++) {
            BlockPos tile = spots.get(i);
            MarkedTileBlock.setGlyph(level, tile, roll.glyphs()[i]);
            boolean kept = false;
            for (int h = 0; h < hours; h++) kept |= roll.shadow(h) == i;
            Light want = !kept ? Light.DIM : solved ? Light.SOLVED : Light.LIT;
            if (want == Light.DIM && level.isLoaded(tile) && isWrong(level.getBlockState(tile))) continue;
            MarkedTileBlock.setLight(level, tile, want);
        }
        for (int h = 0; h < HOURS; h++) {
            BlockPos tile = spots.get(TABLET + h);
            MarkedTileBlock.setGlyph(level, tile, roll.glyphs()[roll.suns()[h]]);
            MarkedTileBlock.setLight(level, tile, solved ? Light.SOLVED : Light.LIT);
        }
    }

    /** Whether {@code spots} are laid as this rule reads them: its count, and each spot over a stone directly above it. */
    static boolean laid(List<BlockPos> spots) {
        if (spots.size() != SPOTS) return false;
        for (int i = 0; i < STONES; i++) if (!spots.get(OVER + i).equals(spots.get(i).above())) return false;
        return true;
    }

    private static boolean isWrong(BlockState s) {
        return s.getBlock() instanceof MarkedTileBlock && s.getValue(MarkedTileBlock.LIGHT) == Light.WRONG;
    }

    /**
     * The room as the rule reads it: the copy's spots, and the shard (the one Puzzle Piece on the spots over the stones
     * and the cradle; null when there is none). Null while a stone, a spot over one or the cradle is not loaded, when the
     * spots are not this rule's count, or a spot over a stone is not directly above it. Public for the structure tests.
     */
    public record Room(List<BlockPos> spots, @Nullable BlockPos shard) {
        @Nullable
        public static Room read(ServerLevel level, DungeonCopy copy) {
            List<BlockPos> spots = copy.parts().puzzleSpots();
            if (copy.arena() || !laid(spots)) return null;
            for (int i = 0; i < SPOTS; i++) if ((i < TABLET || i >= OVER) && !level.isLoaded(spots.get(i))) return null;
            BlockPos shard = null;
            for (int i = OVER; i < SPOTS; i++) {
                BlockPos p = spots.get(i);
                if (level.getBlockState(p).getBlock() instanceof PuzzlePieceBlock && level.getBlockEntity(p) instanceof PuzzlePieceBlockEntity) {
                    shard = p;
                    break;
                }
            }
            return new Room(spots, shard);
        }
    }
}
