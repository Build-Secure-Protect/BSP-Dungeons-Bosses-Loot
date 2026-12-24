package com.mrgregles.bsp_dungeons_bosses_loot.copy;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/**
 * A copy's seal (New Blocks brief, rule 6; D34, D46, D47, D206, D208): one per copy, saved with the copy index, never in
 * player data. The vault doors, the Boss Altar and the Legendary chest read it.
 *
 * <ul>
 *   <li>A new copy is sealed: its boss lives and its puzzle is unsolved.</li>
 *   <li>The boss slain opens it ({@link #slain}); the puzzle solved opens it while the boss lives ({@link #solved()}).</li>
 *   <li>The boss's return closes it and rolls a new seed ({@link #returned(long)}), from which the puzzle's answer is rolled.</li>
 * </ul>
 * An arena copy is never sealed whatever its seal says (D217): {@link CopyIndex#isSealed} asks the copy too.
 *
 * <p>When the boss is slain the seal also keeps when it fell and, if the bosses line said so, when it is due back (both
 * by the level's game time, {@link #NO_TIME} when not known): the Boss Altar counts toward the return with them (D209).
 * The seal never brings the boss back itself; the bosses line does, through {@link CopySeals#bossReturned}.
 *
 * @param seed     the puzzle's roll for this boss's life (D47): a new one at every return
 * @param slainAt  the game time the boss fell, or {@link #NO_TIME} (alive, or slain before the seal kept the time)
 * @param returnAt the game time the boss is due back, or {@link #NO_TIME} when no return time was given
 */
public record CopySeal(boolean bossAlive, boolean puzzleSolved, long seed, long slainAt, long returnAt) {
    /** A time not known. */
    public static final long NO_TIME = -1L;

    public CopySeal {
        if (bossAlive || slainAt < 0) slainAt = NO_TIME;
        if (slainAt == NO_TIME || returnAt < slainAt) returnAt = NO_TIME;
    }

    /** A seal with no times (the form before the Boss Altar). */
    public CopySeal(boolean bossAlive, boolean puzzleSolved, long seed) {
        this(bossAlive, puzzleSolved, seed, NO_TIME, NO_TIME);
    }

    /** A new copy's seal: boss alive, puzzle unsolved. */
    public static CopySeal fresh(long seed) {
        return new CopySeal(true, false, seed);
    }

    /** Whether the seal holds: the boss lives and nobody has solved the puzzle. */
    public boolean sealed() {
        return bossAlive && !puzzleSolved;
    }

    /**
     * The boss slain at {@code now}, due back at {@code returnAt} ({@link #NO_TIME} for not known). A boss already slain
     * stays as it fell: its times are not moved.
     */
    public CopySeal slain(long now, long returnAt) {
        if (!bossAlive) return this;
        return new CopySeal(false, puzzleSolved, seed, now, returnAt);
    }

    public CopySeal solved() {
        return new CopySeal(bossAlive, true, seed, slainAt, returnAt);
    }

    /** The boss back: sealed again, the puzzle unsolved, {@code newSeed} rolled, no times. */
    public CopySeal returned(long newSeed) {
        return new CopySeal(true, false, newSeed);
    }

    CompoundTag save(int copyId) {
        CompoundTag t = new CompoundTag();
        t.putInt("copy", copyId);
        t.putBoolean("boss_alive", bossAlive);
        t.putBoolean("puzzle_solved", puzzleSolved);
        t.putLong("seed", seed);
        if (slainAt != NO_TIME) t.putLong("slain_at", slainAt);
        if (returnAt != NO_TIME) t.putLong("return_at", returnAt);
        return t;
    }

    /** The seal a saved tag holds (a tag saved before the seal kept times loads with none). */
    static CopySeal load(CompoundTag t) {
        return new CopySeal(t.getBoolean("boss_alive"), t.getBoolean("puzzle_solved"), t.getLong("seed"),
                t.contains("slain_at", Tag.TAG_LONG) ? t.getLong("slain_at") : NO_TIME,
                t.contains("return_at", Tag.TAG_LONG) ? t.getLong("return_at") : NO_TIME);
    }
}
