# BSP-Dungeons-Bosses-Loot api

Other mods reach BSP-Dungeons-Bosses-Loot only through the package `com.mrgregles.bsp_dungeons_bosses_loot.api`. Nothing outside it is promised to stay the same.

## Version
`BspDungeons.VERSION` rises with every change to the api. Version 1 is the empty package of the first build.

Read it at run time, not by compiling against the constant: Java copies a constant into the caller's own class, so a caller built against one version would keep that number whatever version is installed.

```java
int version = Class.forName("com.mrgregles.bsp_dungeons_bosses_loot.api.BspDungeons").getField("VERSION").getInt(null);
```

Check that the mod is loaded first (`ModList.get().isLoaded("bsp_dungeons_bosses_loot")`), keep every call in one adapter class, and catch `LinkageError`, so an older or missing copy costs a feature and never a crash.

## Planned
- Placing a dungeon onto a world, for staff and the staff panel: a site report with warnings, start, progress, cancel, and an event when it is done.
- The dungeons placed on a server, their bosses, and the rewards waiting for players.
