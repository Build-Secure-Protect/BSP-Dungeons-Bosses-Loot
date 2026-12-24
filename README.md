# BSP-Dungeons-Bosses-Loot

A Forge mod for Minecraft 1.20.1, made for the [Build Secure Protect](https://www.curseforge.com/minecraft/modpacks/build-secure-protect) (BSP) modpack by Mrgregles. Short name: BSP-DBL.

It adds:
1. **Dungeons and structures** that generate in new land in the overworld, the nether and the end, and that staff can place into worlds that are already generated, with a command or a placement screen.
2. **Bosses** that guard the dungeons, each with its own attacks, phases, boss bar and boss room.
3. **Loot** in four tiers found in the dungeons' chests: Basic, Mid, Epic and Legendary.
4. **Champion loot**, won only in BSP-Region Guard's PvP arenas.

The dungeons can also be used by BSP-Region Guard's arenas.

Status: in development. Nothing is released yet.

## Requirements
- Minecraft 1.20.1, Forge 47.4.10 or newer (47.x).
- BSP-Core 1.31.0 or newer.
- GeckoLib 4.7.3 or newer.
- Optional: BSP-Region Guard 0.10.0 or newer (arenas), BSP-RankUp, BSP-InventorySync.

The mod is needed on both the client and the server.

## Building
```
./gradlew build
```
The jar is written to `build/libs/`. BSP-Core and the optional BSP mods are compiled against the jars in their sibling repos' `build/libs/` (see `gradle.properties`), so build those first.

The server-side rules are tested with Forge GameTests:
```
./gradlew runGameTestServer
```
Dev runs also register a test-only trap block for the GameTests, with its data in `src/gametest/resources`; neither is ever in the jar. They also load Lootr, the pack's own jar from the pack instance beside the repos (`lootr_libs` in `gradle.properties`), so the Legendary chest's GameTests open a real Lootr chest; this mod never compiles against Lootr or ships it. In the same way they load Create 6.0.8 and Chisels & Bits 20.1.20 from the pack's jars (`pack_mods`), unpacking the libraries those jars carry into `build/pack-dev-mods`, so the adapters' GameTests use the real mods; this mod reaches both by reflection and never compiles against or ships either.

## For other mods
Other mods call this one only through `com.mrgregles.bsp_dungeons_bosses_loot.api`; see [docs/API.md](docs/API.md).

## Licence
MIT, see [LICENSE](LICENSE).
