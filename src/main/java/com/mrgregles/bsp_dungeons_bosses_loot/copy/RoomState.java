package com.mrgregles.bsp_dungeons_bosses_loot.copy;

/**
 * Where one Sealing Room is in its cycle, in the level's game time: when its plate was pressed and, once it has opened,
 * when it opened. A room with no state is waiting for its plate. Kept in the copy's saved data, so the cycle goes on by
 * the game's clock whether the room's land is loaded or not
 * ({@link com.mrgregles.bsp_dungeons_bosses_loot.trap.SealingRooms}).
 *
 * @param opened the game time it opened, or {@link #SHUT} while it is still shut
 */
public record RoomState(long pressed, long opened) {
    public static final long SHUT = -1L;

    public boolean isOpen() {
        return opened != SHUT;
    }

    public RoomState openAt(long time) {
        return new RoomState(pressed, time);
    }
}
