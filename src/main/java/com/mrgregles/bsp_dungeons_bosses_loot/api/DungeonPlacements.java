package com.mrgregles.bsp_dungeons_bosses_loot.api;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Placing dungeon copies onto a world and taking them away again, for the staff panel (api version 2; D21, D531, D542 to
 * D546): what {@code /dbl place}, {@code /dbl remove}, {@code /dbl cancel} and {@code /dbl placed} do, as calls. Reach it
 * with {@link BspDungeons#placements()}.
 *
 * <p><b>Call it on the server thread</b>: from any other thread every action is refused and every list is empty. The api
 * checks nothing about who may act (D545): the calling mod decides, and names the {@code actor}, which the server log and
 * {@code /dbl placed} show. Each answer carries the sentence the game would show, in English. Changes are announced with
 * the events in {@link com.mrgregles.bsp_dungeons_bosses_loot.api.event.DungeonPlacementEvent}; progress is read from
 * {@link #jobs}.
 */
public interface DungeonPlacements {
    /** A box of blocks, both corners inside. */
    record Box(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
    }

    /** A dungeon that can be placed, and its forms. */
    record Dungeon(String id, List<Form> forms) {
    }

    /**
     * One form of a dungeon.
     *
     * @param name      its name in commands, as {@code 2m}
     * @param structure its structure's id, as {@code bsp_dungeons_bosses_loot:carvers_deep_2m}
     * @param size      {@code s}, {@code m} or {@code l}
     */
    record Form(String name, String structure, char size) {
    }

    /**
     * One line of a site report.
     *
     * @param code    what it is, never changing: refusals {@code NOT_LOADED}, {@code HEIGHT}, {@code BORDER}, {@code OVERLAP},
     *                {@code FLUID}, {@code PLAYER}; warnings {@code TOTEM}, {@code NO_TOTEM_SERVER}, {@code REGION},
     *                {@code REGION_UNKNOWN}, {@code SLOPE}; and {@code THREAD}, {@code UNKNOWN} for a report that could not be made
     * @param refuses whether it refuses the site
     * @param text    the sentence the game shows
     */
    record Line(String code, boolean refuses, String text) {
    }

    /**
     * A site report (D533), as {@code /dbl place} gives it.
     *
     * @param id      names exactly this site (its form, seed and surface) for {@link #start}, within 60 seconds (D542); empty
     *                when the site is refused
     * @param dungeon the dungeon, and {@code form} the form rolled or named; {@code turn} its quarter turns clockwise (0 to 3)
     * @param box     the copy's box, or null when its land is not loaded
     * @param lines   the refusals and warnings, refusals first
     */
    record SiteReport(String id, boolean refused, String dungeon, String form, int turn, int x, int surface, int z, @Nullable Box box, List<Line> lines) {
    }

    /** The answer to an action: whether it was done, the game's sentence, and the job it queued (or -1). */
    record Result(boolean ok, String message, int job) {
    }

    /**
     * A job in the queue (one runs at a time on a server, a step a tick).
     *
     * @param phase     {@code WAIT} (for its land, or the jobs ahead), {@code SAVE}, {@code WRITE}, {@code REGISTER} for a
     *                  placement; {@code WAIT}, {@code FORGET}, {@code RESTORE} for a removal
     * @param part      the part it is on, from 0, of {@code parts} (each phase that goes part by part counts from 0 again)
     * @param pausedFor the player a placement waits for while they stand inside it (D541), or null
     * @param position  its place in the queue, 0 for the job running
     */
    record Job(int number, boolean removal, String dimension, String form, Box box, String actor, String phase, int part, int parts,
               @Nullable String pausedFor, int position) {
    }

    /** A copy placed by command or through this api, until it is removed. {@code placedAt} is the time it was finished, in milliseconds since 1970. */
    record Placed(int number, String dimension, int copyId, String form, int turn, int x, int surface, int z, Box box, String actor, long placedAt) {
    }

    /** Every dungeon that can be placed, with its forms. */
    List<Dungeon> dungeons(ServerLevel level);

    /**
     * The site report for {@code dungeon}'s {@code form} (null: the size rolled first, a third each, then the design, D535)
     * with its middle at ({@code x}, {@code z}). Land that is not loaded is held loaded for a minute and the report says so
     * ({@code NOT_LOADED}); ask again a few seconds later.
     */
    SiteReport report(ServerLevel level, String dungeon, @Nullable String form, int x, int z);

    /** Queues the placement of the site {@code reportId} names, given within the last 60 seconds and not refused. */
    Result start(ServerLevel level, String reportId, String actor);

    /** The jobs in the queue, the running one first. */
    List<Job> jobs(MinecraftServer server);

    /** The copies placed by command or through this api, in every dimension. */
    List<Placed> placed(MinecraftServer server);

    /** Queues the removal of the copy {@code copyId} of {@code level}, if it was placed this way and no player stands inside it (D536, D539). */
    Result remove(ServerLevel level, int copyId, String actor);

    /** Cancels job {@code job} while it still waits, before it has saved or written anything (D543). */
    Result cancel(MinecraftServer server, int job, String actor);
}
