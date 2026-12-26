package com.mrgregles.bsp_dungeons_bosses_loot.api.event;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraftforge.eventbus.api.Event;

/**
 * A placement or removal job's news (D544), posted on Forge's main event bus on the server thread. None can be cancelled.
 * Each names the job, whether it removes, its dimension, its form ({@code carvers_deep_2m}) and the actor who queued it.
 * Progress between these is read from {@code DungeonPlacements.jobs}.
 */
public abstract class DungeonPlacementEvent extends Event {
    private final ResourceKey<Level> dimension;
    private final int job;
    private final boolean removal;
    private final String form;
    private final String actor;

    protected DungeonPlacementEvent(ResourceKey<Level> dimension, int job, boolean removal, String form, String actor) {
        this.dimension = dimension;
        this.job = job;
        this.removal = removal;
        this.form = form;
        this.actor = actor;
    }

    public ResourceKey<Level> dimension() {
        return dimension;
    }

    public int job() {
        return job;
    }

    public boolean removal() {
        return removal;
    }

    public String form() {
        return form;
    }

    public String actor() {
        return actor;
    }

    /** A job joined the queue. */
    public static class Queued extends DungeonPlacementEvent {
        public Queued(ResourceKey<Level> dimension, int job, boolean removal, String form, String actor) {
            super(dimension, job, removal, form, actor);
        }
    }

    /** A placement has saved its land and starts writing the copy. */
    public static class Writing extends DungeonPlacementEvent {
        public Writing(ResourceKey<Level> dimension, int job, String form, String actor) {
            super(dimension, job, false, form, actor);
        }
    }

    /** A placement stopped writing because {@link #player()} stands inside it (D541); it goes on by itself. */
    public static class Paused extends DungeonPlacementEvent {
        private final String player;

        public Paused(ResourceKey<Level> dimension, int job, String form, String actor, String player) {
            super(dimension, job, false, form, actor);
            this.player = player;
        }

        public String player() {
            return player;
        }
    }

    /** A placement is done: the copy {@link #copyId()} (-1 if it could not be registered) stands with its middle at x, surface, z. */
    public static class Done extends DungeonPlacementEvent {
        private final int copyId, x, surface, z;

        public Done(ResourceKey<Level> dimension, int job, String form, String actor, int copyId, int x, int surface, int z) {
            super(dimension, job, false, form, actor);
            this.copyId = copyId;
            this.x = x;
            this.surface = surface;
            this.z = z;
        }

        public int copyId() {
            return copyId;
        }

        public int x() {
            return x;
        }

        public int surface() {
            return surface;
        }

        public int z() {
            return z;
        }
    }

    /** A job ended without doing its work: refused when its land was checked, or failed; {@link #message()} says why. */
    public static class Refused extends DungeonPlacementEvent {
        private final String message;

        public Refused(ResourceKey<Level> dimension, int job, boolean removal, String form, String actor, String message) {
            super(dimension, job, removal, form, actor);
            this.message = message;
        }

        public String message() {
            return message;
        }
    }

    /** A removal is done: the copy {@link #copyId()} is gone and its land put back. */
    public static class Removed extends DungeonPlacementEvent {
        private final int copyId;

        public Removed(ResourceKey<Level> dimension, int job, String form, String actor, int copyId) {
            super(dimension, job, true, form, actor);
            this.copyId = copyId;
        }

        public int copyId() {
            return copyId;
        }
    }

    /** A waiting job was cancelled by {@link #by()}. */
    public static class Cancelled extends DungeonPlacementEvent {
        private final String by;

        public Cancelled(ResourceKey<Level> dimension, int job, boolean removal, String form, String actor, String by) {
            super(dimension, job, removal, form, actor);
            this.by = by;
        }

        public String by() {
            return by;
        }
    }
}
