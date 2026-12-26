# BSP-Dungeons-Bosses-Loot api

Other mods reach BSP-Dungeons-Bosses-Loot only through the package `com.mrgregles.bsp_dungeons_bosses_loot.api`. Nothing outside it is promised to stay the same.

## Version
`BspDungeons.VERSION` rises with every change to the api.

| Version | What it adds |
|---|---|
| 1 | The empty package of the first build. |
| 2 | Placing dungeon copies onto a world and removing them: `BspDungeons.placements()` and `api.event.DungeonPlacementEvent`. |
| 3 | Placing under water and lava: the report codes `UNDER`, `LAVA` and `AIRLOCK`, and the job phase `AIRLOCK`. No call changed. |

Read it at run time, not by compiling against the constant: Java copies a constant into the caller's own class, so a caller built against one version would keep that number whatever version is installed.

```java
int version = Class.forName("com.mrgregles.bsp_dungeons_bosses_loot.api.BspDungeons").getField("VERSION").getInt(null);
```

Check that the mod is loaded first (`ModList.get().isLoaded("bsp_dungeons_bosses_loot")`), keep every call in one adapter class, and catch `LinkageError`, so an older or missing copy costs a feature and never a crash.

## Placing dungeons (version 2, under water and lava from version 3)
`BspDungeons.placements()` gives a `DungeonPlacements`: what the staff commands `/dbl place`, `/dbl remove`, `/dbl cancel` and `/dbl placed` do, as calls, for a staff panel.

- **Server thread only.** From any other thread every action is refused and every list is empty.
- **Who may act is the caller's choice.** The api checks no permission; pass the name of whoever acted as `actor`. The server log and `/dbl placed` show it.
- **Every answer carries the game's own sentence**, in English, ready to show.

| Call | What it does |
|---|---|
| `dungeons(level)` | Every dungeon that can be placed, with its forms (name such as `2m`, structure id, size `s`, `m` or `l`). |
| `report(level, dungeon, form, x, z)` | The site report for a copy with its middle at the column given, standing on the ground there. `form` may be null: the size is then rolled first, a third each, then the design. The report names the form, its turn (quarter turns clockwise), the middle, the box, and each refusal and warning with a fixed `code` and its sentence. A site nothing refuses gets an `id`. Land that is not loaded is held loaded for a minute and the report says `NOT_LOADED`: ask again a few seconds later. |
| `start(level, id, actor)` | Queues exactly the reported site, if the report is less than 60 seconds old. Each report starts once. |
| `jobs(server)` | The queue, the running job first: number, placing or removing, form, box, actor, phase (`WAIT`, `SAVE`, `WRITE`, `AIRLOCK` from version 3, `REGISTER`, `FORGET`, `RESTORE`), part n of m, and the player a placement waits for while they stand inside it. |
| `placed(server)` | The copies placed by command or through the api, in every dimension, with when each was finished. |
| `remove(level, copyId, actor)` | Queues the removal of a copy placed this way; refused for any other copy, while a removal of it waits, or while a player stands inside it. |
| `cancel(server, job, actor)` | Drops a job that still waits (for its land or the jobs ahead). Once it has saved or written anything it runs to its end; remove a finished copy instead. |

**Report codes.** Refusals: `NOT_LOADED`, `HEIGHT`, `BORDER`, `OVERLAP`, `FLUID` (water or lava on only part of the footprint, or both on it), `PLAYER`, `AIRLOCK` (version 3: under water or lava, no airlock fits at the entrance, or its well finds no fluid). Warnings, which never stop a placement: `TOTEM`, `NO_TOTEM_SERVER`, `REGION`, `REGION_UNKNOWN`, `SLOPE`, `UNDER` (version 3: water or lava lies on the whole footprint, so the copy stands on the bed under it with an airlock at its entrance; the sentence names the door), `LAVA` (version 3: under lava, reaching the airlock needs fire resistance). A report that could not be made: `UNKNOWN` (no such dungeon or form), `THREAD`.

**One job at a time.** A server runs one placement or removal at a time, a part a tick, and only once all its land is loaded; it never loads land itself. While a placement is written, it pauses whenever a player stands inside it. A restart resumes a job where it stopped; reports not yet started are forgotten.

### Events
Posted on Forge's main bus (`MinecraftForge.EVENT_BUS`), on the server thread; none can be cancelled. Each `DungeonPlacementEvent` names the job, whether it removes, its dimension, its form (such as `carvers_deep_2m`) and its actor.

| Event | When |
|---|---|
| `Queued` | A job joined the queue. |
| `Writing` | A placement saved its land and starts writing the copy. |
| `Paused` | A placement stopped writing for `player()`, who stands inside it; it goes on by itself. |
| `Done` | A placement is done: `copyId()` and the middle's `x()`, `surface()`, `z()`. |
| `Refused` | A job ended without doing its work, refused when its land was checked or failed: `message()`. |
| `Removed` | A removal is done: `copyId()` is gone and its land put back. |
| `Cancelled` | A waiting job was cancelled by `by()`. |

Progress between events is read from `jobs()`.

### An adapter

```java
public final class DungeonsAdapter {
    static boolean usable() {
        if (!ModList.get().isLoaded("bsp_dungeons_bosses_loot")) return false;
        try {
            return Class.forName("com.mrgregles.bsp_dungeons_bosses_loot.api.BspDungeons").getField("VERSION").getInt(null) >= 2;
        } catch (ReflectiveOperationException | LinkageError e) {
            return false;
        }
    }

    /** On the server thread. */
    static String place(ServerLevel level, int x, int z, String staff) {
        if (!usable()) return "Dungeons cannot be placed on this server.";
        try {
            var api = com.mrgregles.bsp_dungeons_bosses_loot.api.BspDungeons.placements();
            var report = api.report(level, "carvers_deep", null, x, z);
            if (report.refused()) return report.lines().get(0).text();
            return api.start(level, report.id(), staff).message();
        } catch (LinkageError e) {
            return "Dungeons cannot be placed on this server.";
        }
    }
}
```

## Planned
- The dungeons' bosses, and the rewards waiting for players.
