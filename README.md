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

## What works now

New in 0.6.23:
- The stadium's glass-cased lava pillars now run on up past the leaf roof into the rock overhead, 3 blocks into it
  under a concrete cap, so you never see where the lava starts; the casing turns to concrete where it meets the rock.
  Anything that burns within 3 blocks of them is still swapped out (concrete, copper), as for the rest of the stadium.
- The stadium's leaf roof is three leaves thick (two more layers on top of the leaves that were there).

New in 0.6.22:
- The red crystal under the world tree is bigger (70 tall, 32 across) and has a molten core: a smaller diamond of lava
  of its own shape inside red glass, 4 blocks of glass at the points and 6 round the middle where the roots hold it.
  Nothing but glass or lava is within 3 blocks of the lava, so it can't leak or set the roots alight.
- The glass is Create: Framed's red stained framed glass when that mod is installed, red stained glass otherwise.
- 72 invisible light blocks round the crystal's middle (3 rings, 6 on each face) light the roots that hold it, and
  breathe slowly: a minute a cycle, 10 seconds at full, fading one level at a time to 3 over 20 seconds, 10 seconds
  dim, and back up over 20 seconds (only with a player within 128 blocks). The redstone lamps are gone; crystalPulse
  false keeps the lights at full.

New in 0.6.21:
- The world tree's root ball is wrapped by four outer roots, 50 blocks out: a pair from north and south turning one way
  and a pair from east and west turning the other, at the same pace, so they cross on the four diagonals all the way
  down and the ball looks the same from every side. They come in to the crystal from the sides in a steady slope (about
  one more turn) and meet it at north, south, east and west, one on each face.
- The two inner roots come out of the island beside the east and west outer roots and turn the other way (an
  upside-down V), drop steeply across the stadium's opening (as open as before), then coil tightly round the ball and end
  in a small point under it.
- The red crystal is turned 45 degrees (a face to each point of the compass) and hangs 50 blocks under the ball, so the
  roots' slope in shows; about 130 pulsing lamps.

New in 0.6.20:
- A big glowing red crystal hangs under the world tree's root ball where the coiling roots meet: an elongated four-sided
  diamond (about 60 tall, the lower point longer), red stained glass over shroomlights and a few redstone blocks. The four
  coiling roots draw in and wrap its middle half (about 1.65 turns each, with gaps), leaving its top and bottom bare.
- The two roots of each pair (close and shield) now coil in opposite directions from opposite sides, so they cross.
- The crystal pulses slowly: the mod (not redstone) switches its redstone lamps in two groups on offset timing, one full
  pulse every 20 seconds, only while a player is within 128 blocks. crystalPulse false in the config leaves it lit.
- New config settings: townDepartmentStores and townVillages (the root hall town's pieces, each only from installed mods);
  satellitesMin/Max (small islands orbiting a structure island, 0 to 50); continentRings (1 to 4);
  continentRingIslands (islands per ring, 0 = as many as fit, at most that plus 4, 6, 8, 10); continentSmallPerIsland
  (0 to 4, beside each island of the outermost ring); and a note on the age limits (0 to 500, values past them set to the
  limit). Anything out of range is set to the nearest limit with a warning in the log.

New in 0.6.19:
- The opening into the world tree's stadium runs all the way round, from just under the top deck up past the leaf
  roof; a railing runs all round the deck's edge. The close coiling roots begin below it (none cross it); the braided
  roots and the shield roots cross it steeply and slanting (no straight pillars), so it is open but for a few roots.
- No lava on the floating continent but the stadium's (its light): any other the continent would have becomes magma,
  and a last pass when each of its chunks is decorated turns lava from the game's springs and lakes into magma (a
  source) or air (a flow), so no lava can run onto the tree's wood.
- The spiral stairs in the four ways down to the stadium are half steps all the way (slab, plank, slab...): no
  jumping.

New in 0.6.18:
- The opening in the world tree's root ball is at the stadium's top deck: from just under the deck to past the leaf
  roof, about a sixth of the way round, so the sky shows from the lower stands too. A railing runs along the deck's
  edge there. The close roots bend round it.

New in 0.6.17:
- Under the world tree: the big roots that swing far out round the root ball and tighten back in are back. Four more
  roots coil round it from the island's underside: two close (turn on turn, covering it; they bend up or down round
  the stadium's opening instead of being cut, ( o )), and two loosely 50 blocks out as a shield, open between their
  turns. Past the root ball's flat end all four draw in together, coiling round one another, to one long point 70
  blocks below (shorter where the ground is near). No root pushes into the hollow inside (the stadium).
- The town's buildings spread over all the space inside the big roots, at random spots (biggest first), not in rings
  packed round the trunk.

New in 0.6.16:
- Town buildings no longer sit a block too low behind their doorsteps (most of all Repurposed Structures' houses).
  The cause: when a building's template was read, every block with "air" in its name was skipped, and that took out
  every stair, so the step in front of a door was never seen; and the doorstep left by a jigsaw block was not read
  at all. Now stairs count, a jigsaw counts as the block it leaves, and any doorstep (stairs, slab, bricks, planks,
  stone...) just out from the front door with nothing under it stands on the floor. Checked against all 1,355
  Repurposed Structures village templates: 180 houses now stand one block higher, none lower; Cobblemon Additions and
  Oh The Biomes We've Gone buildings stay as they were (but for two).
- Both department stores are built: the other "department store" template BCA has (2 by 2, nearly empty) is no longer
  used.
- Under the world tree: the outermost root coils down round the whole root ball, turn on turn so it is covered all
  over, leaving one opening by the stadium's upper rows (light gets in, and the sky shows from the seats); past the
  root ball's flat end it draws in and spirals down to a point 35 blocks below.

New in 0.6.15:
- /fislands tp <island kind> finds a built island: the nearest planned sites of that kind are checked (skipping the
  ones the floating continent crowds out) for an island really floating there, and you land on its top near the
  middle; up to ten are tried, and it says so if none is built.
- Undo takes away the furniture from mods that the keeps' rooms get (and anything such a piece set beside it, and any
  seat it brought).
- Keep: no furniture out on the bridges; the top room of each of the four towers (under the roof, not the loft in
  it) is a bedroom with two beds.
- Research tower: the spiral stair comes out on the lookout deck with clear headroom under the dome. A sterile way in
  on the surface, out from the tower's door: a glass tunnel with a glass door (Create's framed glass door, or an iron
  door), a small glass dome with basins to wash in, a glass tunnel, a larger glass dome, a glass tunnel to the tower;
  an iron door with a button each side at every joint. The biome greenhouses are joined by glass passages under the
  ground, like the world tree's roots: a stair down from the tower's ground floor, a main passage with branches, and
  a stair up into each greenhouse.

New in 0.6.14:
- No more rubble floating over the root hall: fallen-stone rubble is only put on top of a block (it was left hanging
  where the island's top is carved out over the hall).
- A fuller town: after the two forest villages, while the town has fewer than 20 buildings another village is called,
  each time a style not used yet, for more variety. The department stores go in first, then the biggest buildings.
- The game log lists each town building and department store with its coordinates as it is placed.

New in 0.6.13:
- Floating blocks with vines on them are removed: vines, glow lichen, cave vines, hanging roots, moss carpet and
  cobwebs no longer count as holding a block up, and the plants growing on a removed block go with it (a strand that
  hangs from something else stays).
- The root tunnels' sign is now a simple arrow laid into the floor, one block deep and flush with it: four green
  blocks (tip, two barbs and the middle) and a brown tail, pointing the shortest way to the World Tree. It is put
  where the tunnel floor is flat, nearest the entrance.

New in 0.6.12:
- The town's buildings are placed again: the layout no longer throws buildings away while it tries spots too near the
  trunk, so every building from the two forest villages waits for a spot inside the roots. The game log now says how
  many were placed, and lists the root hall's whole make-up (and anything it could not place) when the continent
  generates.
- Snowy forests (wintry, winter, frost, tundra and the like, or any cold enough to snow) are no longer picked for the
  town's villages.
- A building's floor is patched with planks only where there is solid floor under the hole: basements and the stairs
  down into them stay open.
- The big roots round the town are the hall's old big roots again (8 to 12 blocks round, humping high out of the
  floor and diving back in), with gaps where each stair comes down and on the four diagonals.
- The battle courts stand north, south, east and west outside the roots, each with its long side across the line to
  the trunk; they are laid again at the end of the build so nothing cuts into them.
- The Pokemon Center and Poke Mart pairs stand outside the roots on two of the diagonals, side by side along the
  roots, both doors towards the trunk.
- Small roots only inside the big ones, fewer of them, between the buildings.
- Small groups of blocks left floating in the air (up to 400 blocks, touching nothing bigger) are removed round the
  town's buildings, also when the continent generates with the world. Lights, chains, torches, lanterns, the Poke Ball
  marks, glass and chests are never touched.
- The department stores are always placed when they fit in the hall at all.

New in 0.6.11:
- Town villages come from forest biomes only: the game (and mods) are asked which biomes are forests or woods, two are
  picked at random and a village is generated in each (a mod or data-pack style there first, the game's own if none);
  their buildings are taken as before. Ice, snow, badlands, crimson, warped, ocean and forgotten styles stay out.
- Each building's space is cleared to air before it is placed: no floor planks left floating in a basement; any
  cobwebs it brings are taken out after.
- Buildings of mud are skipped; the step search outside the front door looks up to three blocks out, so entrance
  steps no longer end a block too low.
- The Pokemon Center faces the same way as the Poke Mart.
- Single stone-type blocks (stone, cobblestone, gravel and the like) left hanging in the air with nothing on any side
  are removed after the build. Lights, chains and the Poke Ball marks are never touched.
- The root hall: big roots now ring the town on the hall floor, rising out of it and diving back in, wavering, with
  gaps to walk through (where each stair comes down, east and west, and one more); they bulge out round the two
  department stores, which are always placed first, with room made. Small root humps are scattered inside. The braid
  round the central root starts under the floor, so no humps rise by the ways down. The battle courts, the Pokemon
  Centers and the Poke Marts stand outside the roots; the town fills the inside.
- Inside each way down's railing, five blocks up from the floor, everything but the way down's own parts is cleared.
- The department stores lie long east-west, along the roots round them.

New in 0.6.10:
- The root hall's town is laid out by us: two villages of a Cobblemon (BCA) style are generated (never the game's own,
  never ice), their buildings taken with their staff, and more houses from the allowed village houses fill in; every
  building is set round the hall in rings where it fits, facing outward toward the walls.
- Left out of the town: Repurposed Structures' crimson, warped, badlands and ocean villages, Oh The Biomes We've Gone's
  forgotten village, BCA's ice style and its small decorations (benches, carts, lamp posts, wells, stalls, berry
  bushes), the game's own village pieces, anything with cobwebs, Nether wood, mostly terracotta/sandstone, lone walls
  and anything over 40 across.
- The Pokemon Center and the Poke Mart face each other across a small square.
- Steps up to a building's front door stand on the floor (the building one up where needed).

New in 0.6.9:
- Stadium fire safety: nothing that burns within three blocks of any lava, every way. The ring's lava sits under three
  blocks of glass (the strip right by the platform solid quartz); three layers of concrete under all the lava (ring,
  channels, the court's lines, the pillars); a last pass turns anything that burns within three blocks into a
  fireproof stand-in: seats to waxed cut copper stairs (the block under a seat copper too), slabs to copper slabs,
  other wood to brown concrete, wooden fences to nether brick, leaves away. Seats further off stay wood.
- The lava channels' sides are filled solid under the copper seats down to the channel's bottom: no empty space shows
  through the glass.
- The four blank screens over the stadium are gone.
- Town: pieces with cobwebs are skipped; soil boxed in (a planter, a flower bed) is no longer taken as the ground, so
  planters stand on the floor.

New in 0.6.8:
- Stadium lava against fire: the seats beside each lava channel are waxed cut copper (two each side, stairs and the
  block under them), with two layers of concrete under them and under the whole channel, glass sides included.
- The channels' and the ring's lava is one block lower, under two blocks of glass; the top glass stays level with the
  seats and the floor.

New in 0.6.7:
- Town buildings read their ground right: the top wide layer of grass, dirt or a pond's water (not a pond's bed), so a
  garden sits flush and its pond stays in it. A basement goes at most six below the floor.
- The arena's ways down are kept clear of the town: no building, and no wood round a basement, reaches a spiral stair.
  Roots may grow round the stairs; the stair space is always cut open.

New in 0.6.6:
- Vines hang down the tree: on the outside of the trunk, on the inside face of its wall (never over the ramps), round
  the central trunk and down the sides of the branches, tinted by each floor's biome.
- Town buildings sit with their own ground layer (their grass or dirt) in place of the floor's top, as in the games;
  nothing is lifted. The grounding fill under structures is gone (it put planks where ponds should be).
- The root hall's floor: planks over three layers of the tree's wood; under a building's own dirt the two layers below
  it are dirt.
- The Poke Ball marks over the ways down are plain again, with torches on their three other sides.
- /fislands tp arena, /fislands tp continent (the root hall), /fislands tp <island kind> (world_tree, keep, cottage...:
  the nearest one this world plans, within 10,000 blocks; it is built as you arrive).

New in 0.6.5:
- Pokemon Center and Poke Mart set right: each stands on its own widest layer of grass and dirt (the Center's basement
  goes below the floor, wrapped in the tree's wood; the Mart sits flush), facing the trunk by its front door.
- Village buildings stand on the floor (one higher than 0.6.4); their own ground round them (dirt, grass, paths,
  decking, ponds, with plants on it) is laid level with the floor.
- The root hall's floor is four deep: planks (dirt only where a building brings dirt), dirt (or a building's water),
  dirt, wood.
- Arena court: the quarter lines are lava under white glass too.
- The Poke Balls over the ways down glow: glass in the button's middle, glowstone behind it.
- Tree signs: a pine tree in concrete, only in the one tunnel that is each island's shortest way to the world tree,
  at the entrance you go in by, pointing the way.
- Stairs are laid before the roots, and anything that grows over a step or the room above it is taken off again.
- The small islands round the continent's edge are half as big again (27 to 66 across).
- Four ways into the continent tree at its foot (three new ones), lit like the first.

New in 0.6.4:
- Every staircase going up is planks and bottom slabs, half a block at a time (the tree's ramps, the stairs down to
  the root hall, the ring islands' stairs, the arena platform's steps).
- Stadium lava channels: a lava source on every step, two deep, so the lava runs unbroken from top to bottom; both
  glass sides step at the same height.
- Arena: the platform is 2 high (three fewer rows of quartz); the outer lines and the halfway line through the Poke
  Ball are lava under white glass (the 3 x 3 centre stays).
- Upper courts: only the Poke Ball's centre block is white glass over a shroomlight; the rest of its white half stays white.
- Shroomlights frame the doorway where each spiral root comes out into the arena, and both sides of every doorway on
  the tree's floors.
- Root hall town: laid out last, after the tree, roots and stairs, and kept clear of anything standing on the floor.
  Every village piece is set by its ground layer (the one its door stands on), so nothing sinks into the floor; the
  floor under each building becomes its ground (dirt, stone...) and any hole is filled. The Pokemon Center sits on
  its dirt layer with its basement below the floor, wrapped in the tree's wood; the Poke Mart stands beside it, both
  facing the trunk.
- Floor biomes alternate magical ones with forests, so the trunk's vines change colour floor by floor.

New in 0.6.3:
- Stadium lava: the seams' channels are flush with the seats (Create framed glass on top, or plain glass without
  Create), two deep with a source on every other step so the lava runs down step to step; brown concrete instead of
  obsidian wherever a seal is needed; the seats beside a channel are mud brick (looks like wood, never burns).
- A lava ring four wide round the platform, flush with the floor, no obsidian showing.
- The arena court's outer lines and its Poke Ball centre are lava under white stained (framed) glass; the arena sits
  three blocks lower.
- The small courts' Poke Ball centres are white glass with a shroomlight under them.
- Four large blank boards hang over the stadium's corners (for a screen mod), instead of the Poke Ball board.
- The Poke Balls over the ways down: raised higher, clear of the floor's roots, the button on a flat face.
- Spiral roots and root tunnels step with slabs and planks: no jumping. Tree symbols (concrete) on the floor at the
  root tunnels' ends that lead to the tree.
- Root hall town: two of BCA's game-style Pokemon Centers (red and white) and two Poke Marts (blue), side by side in
  the gaps east and west between the courts; no lone walls, terracotta/sandstone huts or Nether-wood buildings (stone
  buildings are back); pieces on a dirt or grass base sit flush with the floor.

New in 0.6.2:
- Stadium: brighter (11-high floodlights with nine-froglight heads, froglights hanging under the roof ring, glowstone on
  chains from the ceiling, a lit chandelier heart, many more shroomlights in the root's wall, a light blue court with a
  lit edge); the platform raised to five; glass over lava round its foot; eight lava pillars (2 x 2 lava in glass two
  thick) feeding glass-covered lava channels down the stands' seams into that ring. All lava is sealed in glass and
  obsidian, never beside wood or air, so nothing catches fire, and it never flows.
- Root hall: the two department stores north and south (tried harder; the build summary says if one cannot fit), a
  Pokemon Center and a mart beside each of the four courts, the village only inside the courts' circle, no terracotta or
  sandstone buildings, no small stone huts, nothing underwater, abandoned or ruined; the unused hollow under the floor
  carpeted with moss so nothing spawns there.
- Shroomlights through the inside of the tree: the wall's inner face, the central trunk, spans, branches and floors;
  every doorway framed in light on the inside too (an exit), the regular tree as well.
- Regular world tree: a second spiral ramp.
- Far fewer Cobblemon berry plants on a tree (their block entities tick every tick): 300 at most on the continent, 120 on
  a regular tree; the rest are mints.
- No structures that build down into the ground (crypts, bunkers, cellars...), none from under water or ruins.
- No islands worn down to a float stone under a skin of dirt.
- Floating villages: the large layouts first, laid out on the real land's hills (also when the island is repainted to
  suit a Cobblemon style), and the island as big as the village needs.
- The tiered village is no longer made by world generation (its weight is 0); the command still builds it. An existing
  config keeps its own weights: set "village" to 0 there or delete the file.

New in 0.6.1:
- The arena is now a stadium inside the big root: the court on a raised platform with steps and a pale edge, a lower
  and an upper deck of seats with a lit walkway ring between, a leaf roof ring on branch ribs (open in the middle, light
  coming through), a Poke Ball board, floodlights, and a great iron chandelier of soul lanterns over the court. The
  root's wall opens wider round it.
- The four spiral roots down to it are wider and gentler: never more than a block up or down a step, carved last so
  nothing blocks them, lit, with a floor at their foot and a doorway out onto the stands. A Poke Ball sphere (with
  Cobblemon) on a post over each one's opening, with lamp posts beside it.
- The root hall: department stores north and south of the trunk, the Pokemon Center and the store east and west; no
  roads and no stone huts; more houses, barns, stables and pens; lamp posts across the floor; buildings set down on the
  floor (any gap under them filled).
- Every world tree floor is its own biome from Oh The Biomes We've Gone (magical, forest and jungle), never repeated;
  the top floor, the trunk, the island, the root hall and the stadium share one magical biome. Lamp posts among the
  farms on every floor.
- Islands may also take Oh The Biomes We've Gone's and Terralith's Skylands biomes.
- Small courts' Poke Ball: a single white button with black round it. No floating torches. Ruined keeps have no doors.
  Windmills are gone.

New in 0.6.0:
- The continent's root hall is a Cobblemon village: a Pokemon Center, a store and two department stores round the
  trunk with their own Nurse Joy and shopkeepers (the CobbleTowns pack's CobbleDollar ones when it is installed), four
  battle courts with the Poke Ball, and a whole Cobblemon village laid out flat round them. Four spiral roots round the
  trunk, each marked with a Poke Ball, go down to an arena with a 30 by 50 court and stands, inside the big braided root
  well under the island, its wall open in tall gaps to the sky. Without Cobblemon: a plain village and a plain arena.
- Floating villages are always Cobblemon villages when a Cobblemon village style is installed.
- The central trunk is thicker, with many more branches out to the wall; every layer's underside glows (glow berries,
  glow lichen, shroomlights); doorways are framed in light with a lit line across the deck to them; no farm plot where a
  branch or root comes up; trees never grow into the floor above or the central tree's leaves.
- A tree laid into the floor of every root tunnel points the way back to the central tree.
- No ruined portals or Legendary Monuments on islands; nothing a structure sends down hangs below its island; islands
  over water count their height from the surface; small islands are more often a biome of their own; our windmill is
  gone (a mod's windmill is used when there is one); keep doors are walled in, no pressure plates float on carpets, and
  the keep's rooms get furniture from installed furniture mods.
- `/fislands structures` lists the Pokemon buildings, houses, windmills and village styles it found.

- Small and large islands with a flat top, a matching crater (the island's own shape, inverted), and wear by age.
- Types: blank island (both classes); large: lake, **castle and keep**, **world tree**, **tiered village**, **research
  tower**, **floating village**; small: **hall, cottage, garden, shrine, windmill (a mod's, when one is installed), workshop, ruin, biome island,
  observatory, lighthouse, small farm, shipwreck, mine entrance, bridge ruin, ruined library, hermit tower**.
- World tree: the whole island is one tree. Its trunk covers almost all of the island, its bark made of very thick coils
  with only a slight twist, and roots run over the island, past its edges and down its sides. Inside, the trunk is
  hollow: a thick central trunk rises up the middle, and a spiral ramp climbs round the inside of the wall with a wide
  gap between them, lit by torches and glow berries. Groups of branches carry flat layers of leaves with cone-shaped
  skirts, stacked like a pagoda and smaller toward the top; the ramp opens onto each layer through a door, and comes
  out through an opening onto the flat top. Every layer has a farm, rarer higher up: wheat, carrots, potatoes, oak and
  birch at the bottom; beetroot, melons, pumpkins and berries; sugar cane and jungle trees with cocoa; cherry, azalea,
  moss and spore blossoms; and at the top torchflowers, or Cobblemon berries and apricorn trees when Cobblemon is
  installed. Dark oak and azalea in the overworld, crimson in the Nether, warped in the End.
  As of 0.3.0: every floor is farmed from the trunk out to the leaves, in 9 by 9 plots with a tree after each plot
  (a random tree from any installed mod or vanilla, the huge ones left out). From the top down: rare berries, apricorn
  trees and mints; apricorns, berries and mints; two floors of Cobblemon medicine plants (medicinal leek, vivichoke,
  big root, energy root, revival herb, pep-up flower); common crops below (vanilla stand-ins without Cobblemon). The
  roots are twice as thick and weave down the island's sides, longer with age: from age 180 a third reach the ground,
  from 200 they go into the crater. The island's biome is Mystic Grove (Biomes O' Plenty), or flower forest.
- White forest: three to six tall white trees on a meadow, each trunk two or three strands twisted like a rope, splitting
  near the top into branches with round, puffy crowns. The wood is a modded pale wood when installed (aspen, silver
  birch), otherwise birch. The island becomes a birch forest (or a matching modded biome). The whole island is
  covered: many smaller and medium white trees fill in between the big ones, so their crowns form one canopy.
- Waterfall lake: an island much higher than the others, with a ring lake round a central islet. The centre and the
  wide rim are left open for a town. Four channels spill off its four sides as waterfalls, each onto its own medium
  island below (60 to 90 across), which hangs from two chains to the ground and one up to the lake island. The four
  medium islands are four different biomes (never desert or badlands) with room for a house and a farm, and a pond
  that catches the waterfall; a roll decides whether that pond spills on over the edge too.
- Structures from the game and other mods: every structure the world would generate (exactly what each dimension's
  structure sets hold, so a YUNG's temple comes instead of the vanilla one it replaces) can stand on an island, but only
  where it belongs (its own biomes) and where it fits. The island grows to hold it (`grownSizeMax`). Underground
  structures can appear as pieces set inside an island's rock, and structures that only appear in water are left out.
  Pokémon Centers and shops (from Cobblemon or other mods' village buildings) can be a small island on their own.
- Islands from other dimensions: very rarely an island is torn from another world: a Nether island of netherrack with
  a Nether biome and Nether structures (fortress or bastion pieces) in the overworld, an End island with a whole End city
  (rarest of all outside the End; in the End, End cities are a regular island type), or an overworld island in the
  Nether or the End.
- Tiered village: dystopian streets of houses covering the whole island top, up to three decks on pillars above with
  more houses, and up to three storeys built into the island itself: lit streets and rooms inside the rock that run out
  to the island's sides, with barred openings there. A stair tower in the middle links every level. Every house has a
  light, a bed and a job block; villagers live in about a third of them (at most 40). The bottom storey is the jail:
  its iron doors open with a button outside; other rooms have pressure plates inside and out. No gravel. Most of its
  small islands are ore islands (vanilla ores, Cobblemon evolution-stone ores and any installed mod's ores); the rest
  are industrial structures.
- Research tower: wider (radius 11), built from deepslate bricks and tiles with polished blackstone trim. A lab on
  every floor, a spiral stair that runs all the way up through the observatory dome to a railed lookout at the very top,
  a telescope, a tesla spire and a generator shed. Glass greenhouse domes of mixed sizes cover the rest of the island,
  each a different biome from any dimension (Nether and End ones too); the real biome inside each matches, so its mobs
  spawn there. Trees stay clear of the glass.
- In the build command every type of the chosen class is listed; the ones that cannot be built at that spot are greyed
  out, with the reason when you hover.
- Small-island buildings: ported from the datapack, scaled to the island, pristine at age 0 and crumbling with age like
  the castle. A shrine sometimes holds a working beacon. They appear around large islands (weighted by what the large
  island is: gardens and biome islands round a world tree, halls and shrines round a keep, and so on), as standalone
  small islands in the world (config `smallTypeWeights`), and in the build command (Small, then the type; types too
  big for the island's size are listed and left out).
- Biome islands: a small island that is a piece of another biome, picked at random from every biome the world can make
  (modded ones too). Its real biome is changed and its ground, plants and trees suit that biome. It leaves no crater
  under itself, only its chain. Undo gives the ground its own biome back, for biome islands and the keep's domes.
- Floating villages (0.3.0): the style is picked at random among those that suit the biome; ruins and abandoned
  villages are never used. If the real land refuses the village, it is laid out on flat land instead and the island
  gets a flat top. The build command says which style it used.
- Floating villages: our own villages, never Minecraft's (those are left alone). A village is laid out on the real land
  at the spot, in a style that suits the biome (picked among all that do, modded ones like Repurposed Structures'
  included, with Cobblemon's Pokémon Centers in them when installed), now and then in a style that does not. The island
  grows as large as the whole village needs, up to `grownSizeMax`, and carries the land up with the village standing on
  it, villagers and all, hills and cliffs included. They are rolled like any other large island (`floating_village` in
  `largeTypeWeights`, overworld only) and come with their small islands. The build command makes one too.
- Biome domes: each of the keep's four domes gets a random biome from every biome the world can make at that moment,
  including biomes added by other mods. The real biome inside the dome is changed (colours, weather, mobs), and the
  ground, plants and trees are chosen to suit it from its tags and climate.
- Nether and End: islands spawn there too (config `netherIslands` and `endIslands`, true or false), made of netherrack,
  blackstone and basalt, or end stone. Nether islands float in the open caverns under the roof, and holes in the lava
  sea fill back with lava. End islands stay off the void and away from the dragon's island. The keep and the lake are
  overworld only (the keep is too tall for the other two).
- Castle and keep: the castle from the datapack build (keep, side towers, curtain walls, bridges, furniture, the four
  glass domes and the stair down into the hollow under the island), plus an outer wall with turrets built along the
  island's own rim. The outer wall is hollow: a lit corridor runs inside it all the way round (arrow slits out, doors
  to the courtyard), a walkway with battlements runs on top, and the turrets have ladders between the two. Where the height limit leaves less than its 191 blocks, one or two 14-block floors are cut out (the
  stairs still line up); if even that is not enough, another type is built instead. Age 0 is pristine; with age it
  gets mossy and cracked, glass breaks, lights go out, holes open, and past middle age the top collapses, leaving
  rubble on the island. The stairs stay walkable until very old. The keep's hall levels are enclosed rooms (bedrooms,
  library, kitchen and so on) with doors off a corridor round the stair, closed right out to the outer wall (on the first
  hall floor the stair is walled in with four doors and the floor is four quarter rooms); every
  floor has furniture, carpet, lanterns on chains and torches on the walls, and lamp posts light the courtyard. The
  storey just below the halls has open arches high up under its ceiling. The bridges to the four
  domes match the ones inside (three planks, stone sides, a railing with lanterns) and the four domes always hold four
  different biomes. A stone cistern full of water is sunk into the courtyard against the outer wall; from age 300 the
  wall in front of it has fallen, and its water runs out through the breach and off the island as a waterfall.
- Chains: four great chains on a large island, one on a small island. Snapped chains keep their length: one piece
  hangs from the island, the other lies on the ground and digs a furrow that grows with the height of the snap.
- Floating continent: one per world (overworld), always made, on the nearest ocean (or the flattest land) 2,000 to
  5,000 blocks from spawn; `/fislands continent where` says where. In the middle a world tree island about 660 across,
  its tree three times as wide as the largest world tree and reaching the world's height limit (its top floor stays 10
  under it so its trees can grow; a datapack that raises the limit lets it go higher). Four spiral stairs climb inside
  its trunk, a quarter turn apart (each 1 block up for every 11 walked), each reaching every floor through its own
  doorway, and down into the island to a round root hall. On the root hall floor stands a little Cobblemon town: a
  Pokémon Center, a store, two department stores and two houses (from whatever Cobblemon and its add-ons provide),
  with villagers who keep the center and the stores. Under the island a twice-as-thick central root goes straight down
  into the air, ending well above the ground, so the continent looks free to drift; six roots braid round it, in and
  out of it, now and then looping out and back like a pretzel, and a few more big roots poke out of the underside.
  Lanterns hang under the root hall floor, shroomlights glow in the roots, and glow lichen covers the undersides.
  Round it two rings of large flat islands, each a different biome where the pack has enough (some with a lake), each
  hollow inside with a smaller tree in its middle: a spiral stair from a chamber at the bottom of the hollow, up
  through the rock, out through a doorway just above the island top, and on to a leaf deck with a railing. Outside the
  second ring, two small biome islands per island, all under glass domes. No chains: the tree's roots hold it all
  together as walkable tunnels (floor, stairs where they climb, lanterns): from the root hall to every first-ring
  island, between close neighbours in a ring, from every second-ring island to the nearest first-ring one, and out to
  each small island, coming up into its dome. Where a tunnel crosses a ring island's hollow it opens onto a landing
  there. The continent's islands carry about 70% of the usual trees. Island heights and gaps vary at random
  (settings `continentGapMin/Max`, `continentHeightSpread`, `continentNeighbourGap`, `continentLakeChance`,
  `continentMinDistance/MaxDistance`, `floatingContinent`). Typically about 33 large and 42 small islands, about
  1,800 blocks across and over 20 million blocks. In explore mode it appears as that land is explored; with pregen it
  is built first. `/fislands continent` (or the [Floating continent] button in the build questions) builds one where
  you stand; every block a piece will change is saved to disk before it is placed, so undo always covers it all
  (`/fislands continent undo`, even after a restart), and if the game or server closes part way the build carries on
  from the piece it was on when the server starts again.
- World trees (every one): branch-like spans from the central trunk out to the inside of the wall, never across the
  ramp; floors that reach right up to the bark and never into the hollow; the top floor grows wild berry bushes (only
  the ones found in the wild, no mutation berries), mints and apricorn trees of every colour, not in plots; glow lichen
  under the island, the roots and the lowest leaves.
- Every island has ore veins in its rock from the depth that rock comes from (coal, copper and iron in stone; gold,
  redstone and lapis deeper; their deepslate forms, with now and then diamond, in deepslate; quartz, Nether gold and
  rarely ancient debris in the Nether), now and then a Cobblemon evolution-stone ore or any mod's ore; about one island
  in five is torn from deep ground and made of deepslate and tuff. The rock also varies more (diorite, granite,
  calcite, dripstone, basalt).
- Small islands round a large island try a structure from the game and installed mods first, then this mod's own
  buildings; each kind appears at most twice round one large island (blank, biome and ore islands are not limited).
  Nothing with "bridge" in its name is used. The hall tower has a chest or two on every floor.
- A large island gets 5 to 50 small islands around it. A minimum-size island most often gets about 15; fewer or more get
  rarer the further they are from that; bigger islands lean toward more, and a side of 200 or more always gets 50.
  Their age is pulled toward the large island's age.
- Chests and barrels have loot tables (rolled when first opened), so with Lootr each player gets their own loot. The
  keep's loot depends on its age: bastion chests (never the treasure room) and village armourer, weaponsmith and
  toolsmith chests when new, village house and dungeon chests when ruined, a mix in between.
- Undo leaves no gravel or sand in the sky: builds never put loose blocks over air, and undo clears any left behind.
- Real terrain: fallen chains, their furrows and the ground bolts follow the land they lie on. A blank island keeps
  the surface of the land it was torn from (its shape, top blocks and plants); small islands stand above their own
  local ground.
- Steep land safety net: a blank island on a cliff or steep hillside gets a flat top instead of carrying the land.
- Carried land keeps what is in its chests and other containers.
- Trees are moved or left whole, never cut: a tree whose trunk is on the island goes up with it, others stay
  standing. Water over a taken chunk stays, and the hole fills with water, so anchors sit submerged.
- All limits from the design: age 0 to 500, size ranges, the 20% side rule, depth 52 to 75.
- Types that will not fit under the height limit are named and removed from the choices.

## Not done yet

- The crystals under the keep's island from the datapack are not brought over yet.
- Upside-down, sideways-falling and crashed small islands.
- Structures placed on islands are not registered as structures with the game: `/locate` does not find them and
  structure-only mob spawns (like wither skeletons in a fortress's bounds) do not apply; their spawners do work.
- A hanging (unbroken) chain runs straight to its bolt and does not go round a hill that stands in its way.
- Undo does not bring carried animals back down (villagers the mod added are removed).
- A biome island's matching hole in the nearest biome of its kind is not cut yet.

## Layout

- `common/src/main/java/dev/floatingislands/core`: the generator. Plain Java, no Minecraft code, so it can be tested alone.
- `common/src/main/java/dev/floatingislands/mc`: the game side, shared by both loaders: command, chat questions, world
  generation, placing blocks over ticks, undo, pregen, structures from the game and other mods.
  `FloatingIslandsMod` is the shared base class; each loader only says where its config folder is and hooks its events.
- `fabric/` and `neoforge/`: the loader entry points (and, for NeoForge, the biome modifiers that add the island
  feature to every overworld, Nether and End biome).
- `common/src/test/java/dev/floatingislands/core/CoreCheck.java`: the generator checks.
