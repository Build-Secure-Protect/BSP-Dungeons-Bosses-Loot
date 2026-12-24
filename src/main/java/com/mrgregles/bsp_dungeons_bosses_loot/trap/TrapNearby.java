package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Whether a player is near a trap, and which (Trap Blocks brief, rule 5: a trap's block entity does its work only with a
 * player near). It reads the level's player list and nothing else, so it loads nothing.
 *
 * <p>The GameTests' players are not in the level's player list, so a test either marks its own box as watched
 * ({@link #watchForTests}) to stand for a player nearby, or hands its players in with its box ({@link #addPlayerForTests})
 * for traps that look at the players themselves. A test's player counts only for traps inside that test's box, so tests
 * running side by side never see each other's players. A box or player no test hands in behaves as in a game.
 */
public final class TrapNearby {
    private static final List<AABB> WATCHED_FOR_TESTS = new CopyOnWriteArrayList<>();
    private static final List<TestPlayer> PLAYERS_FOR_TESTS = new CopyOnWriteArrayList<>();

    private record TestPlayer(Player player, AABB box) {
        boolean countsFor(Level level, Vec3 trap) {
            return player.level() == level && player.isAlive() && !player.isSpectator() && box.contains(trap);
        }
    }

    private TrapNearby() {
    }

    /** Whether a living, non-spectator player is within {@code reach} blocks of the middle of {@code pos}. */
    public static boolean playerNear(Level level, BlockPos pos, double reach) {
        Vec3 middle = Vec3.atCenterOf(pos);
        if (level.hasNearbyAlivePlayer(middle.x, middle.y, middle.z, reach)) return true;
        if (WATCHED_FOR_TESTS.isEmpty() && PLAYERS_FOR_TESTS.isEmpty()) return false;
        for (AABB box : WATCHED_FOR_TESTS) {
            if (box.contains(middle)) return true;
        }
        for (TestPlayer t : PLAYERS_FOR_TESTS) {
            if (t.countsFor(level, middle) && t.player().distanceToSqr(middle) <= reach * reach) return true;
        }
        return false;
    }

    /** The living, non-spectator players whose feet are within {@code reach} blocks of {@code centre}. */
    public static List<Player> players(Level level, Vec3 centre, double reach) {
        List<Player> out = new ArrayList<>();
        double r2 = reach * reach;
        for (Player player : level.players()) {
            if (player.isAlive() && !player.isSpectator() && player.distanceToSqr(centre) <= r2) out.add(player);
        }
        for (TestPlayer t : PLAYERS_FOR_TESTS) {
            if (t.countsFor(level, centre) && t.player().distanceToSqr(centre) <= r2 && !out.contains(t.player())) out.add(t.player());
        }
        return out;
    }

    /**
     * The GameTests' own players (none in a game) whose bodies cross {@code area}, for traps that look for entities by an
     * area search: these players are not in the level's entity lists, so such a search never finds them. Only the
     * players handed in for the test box the trap at {@code trap} stands in count.
     */
    public static List<Player> testPlayersTouching(Level level, Vec3 trap, AABB area) {
        if (PLAYERS_FOR_TESTS.isEmpty()) return List.of();
        List<Player> out = new ArrayList<>();
        for (TestPlayer t : PLAYERS_FOR_TESTS) {
            if (t.countsFor(level, trap) && t.player().getBoundingBox().intersects(area)) out.add(t.player());
        }
        return out;
    }

    /**
     * The GameTests' own players in {@code level} (none in a game), each with the test box it counts for: for rules that
     * walk the players themselves (the guards, DBL-3e). A player counts only for what stands inside its box.
     */
    public static void forEachTestPlayer(Level level, java.util.function.BiConsumer<Player, AABB> action) {
        for (TestPlayer t : PLAYERS_FOR_TESTS) if (t.player().level() == level) action.accept(t.player(), t.box());
    }

    /** Test hook: traps inside {@code box} act as if a player were near, until {@link #unwatchForTests}. */
    public static void watchForTests(AABB box) {
        WATCHED_FOR_TESTS.add(box);
    }

    public static void unwatchForTests(AABB box) {
        WATCHED_FOR_TESTS.remove(box);
    }

    /** Test hook: {@code player} counts as one of its level's players for the traps inside {@code box}, until {@link #removePlayerForTests}. */
    public static void addPlayerForTests(Player player, AABB box) {
        PLAYERS_FOR_TESTS.add(new TestPlayer(player, box));
    }

    public static void removePlayerForTests(Player player) {
        PLAYERS_FOR_TESTS.removeIf(t -> t.player() == player);
    }
}
