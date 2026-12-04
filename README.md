# Floating Islands mod

## Requirements to build it

Everything below is what the Gradle build in this repo expects (taken from `gradle.properties`, `build.gradle` and
the Gradle wrapper settings). You do **not** need to install Gradle or Minecraft yourself.

| What | Version | Notes |
|---|---|---|
| Java (JDK) | **21** | Required. Gradle compiles with a Java 21 toolchain. On Windows, [Eclipse Adoptium Temurin 21](https://adoptium.net/) works. |
| Gradle | 8.14.3 | Downloaded automatically by the included wrapper (`gradlew` / `gradlew.bat`). |
| Internet connection | | The first build downloads Minecraft, NeoForge, Fabric and their tools, so it takes several minutes. |
| Free memory | about 4 GB | The Gradle daemon is set to use up to 3 GB (`org.gradle.jvmargs=-Xmx3G`). |

Versions the build uses:

| Part | Version |
|---|---|
| Minecraft | 1.21.1 |
| NeoForge | 21.1.227 (mod needs this or newer) |
| Fabric Loader | 0.16.14 (mod needs 0.16.0 or newer) |
| Fabric API | 0.115.6+1.21.1 |
| Fabric Loom (Gradle plugin) | 1.10-SNAPSHOT |
| NeoForged ModDevGradle (Gradle plugin) | 2.0.148 |

Quick build on Windows (PowerShell, in the folder that contains `gradlew.bat`):

    $env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.1+2"   # change to match your installed JDK 21 folder
    .\gradlew.bat build

On macOS or Linux: `JAVA_HOME=/path/to/jdk-21 ./gradlew build`. Check the version with `java -version` (it must say 21).
The finished jars appear in `neoforge/build/libs/` and `fabric/build/libs/`. More detail is in the "Build it" section
below and in `BUILD-COMMANDS.txt`.

(Called Floating Castle up to version 0.4: the mod id is now `floatingislands`, the command `/fislands`, the config
`config/floatingislands.json` and the world's data `data/floatingislands`. Remove the old jar and config; a world that
already has the continent picks a new spot for it.)

A mod for **Minecraft 1.21.1** (the version Cobblemon runs on), for **NeoForge and Fabric**. It builds floating islands
torn out of the ground and chained down.

Status: **stage 5.** Islands generate on their own in new chunks of the overworld, the Nether and the End (or are built
into an already generated map with `/fislands pregen`), and can be built with a command and undone. Every structure in
the design is in: the castle and keep, world tree, white forest, waterfall lake, tiered village, research tower,
floating villages, the large lake, structures from the game and other mods, and eighteen kinds of small island.

Nothing from another mod is required: on plain Minecraft it runs on its own. When other mods are installed it uses
what they add: their biomes, trees, villages and structures, and their woods where a recipe asks for one (a "pale
wood" falls back to birch). FTB Chunks claims are respected and chests work with Lootr.

## Build it

You need Java 21 and an internet connection for the first build (it downloads Minecraft, NeoForge and Fabric's tools,
so the first build takes several minutes). On Windows, the exact commands are in `BUILD-COMMANDS.txt` next to
`gradlew.bat`.

    ./gradlew build          (Windows: .\gradlew.bat build)

One build makes both jars:

- NeoForge: `neoforge/build/libs/floating-islands-neoforge-1.21.1-<version>.jar` (NeoForge 21.1.227 or newer; this is the
  one for the Cobblemon mod pack).
- Fabric: `fabric/build/libs/floating-islands-fabric-1.21.1-<version>.jar` (with Fabric API, Fabric Loader 0.16 or newer).

Put the jar in the `mods` folder of the server and of the players' pack (the same jar on both). Do not put both jars
in one game.

To check the generator without starting the game: `./gradlew :common:coreCheck`.

## Use it

You need operator permission (cheats on in single-player).

- `/fislands build` asks the questions, one at a time, with clickable answers:
  position (here, or typed coordinates: the centre of the build at ground level), island class, age (0 to 500), size,
  material variance, island type, then how many blocks above the minimum height.
- `/fislands undo` removes your most recent creation and fills the holes it made. It warns first and asks you to
  confirm. It only covers the most recent creation, and only until the server restarts.
- `/fislands cancel` drops a build you are part-way through answering.
- Builds and undos wait in a queue if another is running, and are spread over many ticks: each tick they get a slice
  of time that shrinks when the server is falling behind, so a busy server keeps its pace.
- On land claimed with FTB Chunks by another team, build and undo refuse (the claims are checked only if FTB Chunks
  is installed).
- `/fislands pregen start | pause | resume | stop | status | undo` (also from the server console): for a map that is
  generated in advance. With `exploreMode` set to false, world generation adds no islands; once the map is generated
  (with Chunky, for example), `/fislands pregen start` scans the area and builds every island the world would have had,
  one at a time, a little each tick. It carries on after a restart. The area is `pregenRadius` blocks round 0, 0, or the
  world border if that is 0 (a world border must be set). Claimed land is skipped. Islands it builds cannot be undone
  unless `pregenUndo` is true (then each one's copy is saved to disk, and `/fislands pregen undo` removes the last).

## World generation

Islands spawn by themselves in **newly generated** overworld chunks (chunks that already exist are not changed, so
explore new land or make a new world). The settings are in `config/floatingislands.json`, created on first start:

- `worldGeneration`: true or false.
- `largeIslandSpacingChunks` and `largeIslandChance`: large islands use the same 80-chunk grid as woodland mansions,
  with a 35% chance per grid square. Bigger spacing or a lower chance makes them rarer.
- `smallIslandSpacingChunks` and `smallIslandChance`: standalone small islands, more common. They never spawn near a
  large island, which brings its own 5 to 50.
- `ageMin`/`ageMax` (0 to 500), `largeSizeMin`/`largeSizeMax` (110 to 220), `smallSizeMin`/`smallSizeMax` (8 to 55).
  Bad values are pulled into range and reported in the log.
- `largeTypeWeights`: how often each large type is rolled. Types not built yet are skipped.
- `spawnMode`: `random`, or `chosen` with `chosen` listing how many of each large type every area of 4 by 4 grid
  squares gets (the rest is rolled at random).
- `skipOverOcean`: no islands torn out of the sea floor. `maxGroundRelief`: no islands where the ground is steeper than
  this across the footprint, so no craters cut into mountainsides (`villageMaxGroundRelief` for villages, which may
  stand on hills and cliffs).
- `exploreMode`: true (islands as land first generates) or false (only through `/fislands pregen`).
- `enabledTypes`: every island type and structure of this mod, true or false. A switched-off type never generates and
  is greyed out in the build command.
- `vanillaStructures`, `modStructures`: put the game's own structures / other mods' structures on islands.
  `structureBlacklist`: ids never to use, like `"minecraft:igloo"` or `"somemod:*"`.
- `foreignIslandChance` (1 in 300), `foreignNetherStructureChance` (1 in 600), `foreignEndCityChance` (1 in 2000): per
  large island, how often it is torn from another dimension. 0 switches each off.
- `embeddedStructureChance`: how often a large island carries a piece of a stronghold, mineshaft or similar in its rock.
- `grownSizeMax` (220 to 400, default 320): how big a village or game structure may grow its island.
- `villageForeignStyleChance`: how often a floating village is in a style that does not match its island's biome.
- `pondSpillChance`: how often a medium island's pond (under a waterfall) spills on over its edge.
- `lootTables`: chests and barrels get loot tables, so Lootr gives every player their own loot.
- `smallFluidShare` (default 0.15): when the land a build digs out holds less than this share of water or lava, and
  the spot is not an ocean, river or beach, the water and lava are removed instead of filling the crater back up.
- `villageBlacklist`: village styles never used for a floating village, like `"somemod:*"`. Ruined and abandoned
  villages that mods put on the village list are never used anyway.
- `pregenRadius`, `pregenUndo`: see `/fislands pregen` above.
- `floatingContinent` and the `continent...` settings: see the floating continent below.

When the mod is updated, delete `config/floatingislands.json` once so the new settings are written with their defaults
(old files are also filled in automatically, but deleting is the clean way).

Everything heavy happens only when land is generated for the first time: there are no searches of the map and nothing
runs on chunks that already exist. The game's structure list is read once when the server starts.

Trees and plants grow on generated islands and in their craters by themselves, matching the biome. The first time a
large island is reached, its chunks may take a few seconds while it is planned; the log says how long each took
("planned in ... ms").

## Layout

- `common/src/main/java/dev/floatingislands/core`: the generator. Plain Java, no Minecraft code, so it can be tested alone.
- `common/src/main/java/dev/floatingislands/mc`: the game side, shared by both loaders: command, chat questions, world
  generation, placing blocks over ticks, undo, pregen, structures from the game and other mods.
  `FloatingIslandsMod` is the shared base class; each loader only says where its config folder is and hooks its events.
- `fabric/` and `neoforge/`: the loader entry points (and, for NeoForge, the biome modifiers that add the island
  feature to every overworld, Nether and End biome).
- `common/src/test/java/dev/floatingislands/core/CoreCheck.java`: the generator checks.
