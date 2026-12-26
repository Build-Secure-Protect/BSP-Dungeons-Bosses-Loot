package com.mrgregles.bsp_dungeons_bosses_loot.api;

/**
 * BSP-Dungeons-Bosses-Loot's public api: the only part of this mod other mods may call (docs/API.md). It grows with the
 * features: placing dungeons onto a world (for the staff panel too), the dungeons placed, bosses and rewards.
 *
 * <p>{@link #VERSION} rises with every change to this package. A caller should read it at run time by reflection
 * ({@code Class.forName(...).getField("VERSION").getInt(null)}), not compile against the constant, because the compiler
 * copies a constant into the caller's own class.
 */
public final class BspDungeons {
    /** The api's version: 1 is the empty package of the first build; 2 adds placing dungeons ({@link #placements()}); 3 places them under water and lava (report codes UNDER, LAVA and AIRLOCK, job phase AIRLOCK). */
    public static final int VERSION = 3;

    private BspDungeons() {
    }

    /** Placing dungeon copies onto a world and removing them (version 2). */
    public static DungeonPlacements placements() {
        return com.mrgregles.bsp_dungeons_bosses_loot.place.PlacementApi.INSTANCE;
    }
}
