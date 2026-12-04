package dev.floatingislands.mc;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import dev.floatingislands.core.IslandClass;
import dev.floatingislands.core.IslandType;
import dev.floatingislands.core.SpawnSettings;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Reads and writes config/floatingislands.json. A missing file is created with the defaults. Values out of range are
 * pulled to the nearest allowed value, unknown names are skipped, and each fix is logged as a warning.
 */
final class SpawnConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** The file's layout. Field names are what players see in the file. */
    @SuppressWarnings("unused")
    private static final class File {
        String _readme = "Floating Islands world generation. Spacing is in chunks (bigger = rarer). Chance is 0 to 1. Age 0 to 500. "
                + "spawnMode is 'random' or 'chosen'. In chosen mode, 'chosen' lists how many of each large type every area of "
                + "4 by 4 large regions gets; the rest of the area is rolled at random. Types not built into the mod yet are skipped. "
                + "netherIslands and endIslands switch islands in those dimensions on or off (true or false). floating_village in "
                + "largeTypeWeights is our own village, laid out on the real land and carried up with it (vanilla villages are left alone). smallTypeWeights: how often each "
                + "kind of standalone small island is rolled (biome = a piece of another biome; structure = one from the game or another mod; "
                + "shop = a Pokemon Center or shop building from a mod's village). enabledTypes switches every island type and structure of "
                + "this mod on or off. exploreMode true: islands appear as the world first generates. exploreMode false: world generation "
                + "adds none, and an operator runs /fislands pregen on an already generated world to build them inside pregenRadius blocks "
                + "of the world's centre (0 = inside the world border). modStructures and vanillaStructures: put structures from other "
                + "mods / from the game itself on islands; structureBlacklist lists ids never to use ('somemod:*' for a whole mod). "
                + "foreign...Chance: per large island, how often it comes from another dimension (very rare). grownSizeMax: how large "
                + "a village or game structure may grow its island (220 to 400). lootTables: chests get loot tables, so Lootr gives "
                + "each player their own loot. smallFluidShare: dug-out land with less than this share of water or lava (away from oceans, "
                + "rivers and beaches) is left dry. villageBlacklist: village styles never used for floating villages (ruins and "
                + "abandoned villages are always left out). floatingContinent: one floating continent per world (overworld), always made, "
                + "on the nearest ocean (or flat land) continentMinDistance to continentMaxDistance blocks from spawn; /fislands continent "
                + "where tells you where it is. continentGapMin/Max: the gap between its islands; continentHeightSpread: how far its ring "
                + "islands' tops vary; continentNeighbourGap: neighbours closer than this get a root tunnel; "
                + "continentLakeChance: how often a ring island has a lake (its small islands are always under glass). "
                + "smallIslandBiomeChance: how often a small island round a large one is a random biome of its own, not the ground's. "
                + "satellitesMin/Max: how many small islands orbit a structure island (0 to 50; the island's size still leans the roll). "
                + "continentRings: rings of large islands round the continent's tree (1 to 4). continentRingIslands: islands in rings 1 to 4, "
                + "0 = as many as fit at their own size (about 12, 21, 30, 38); at most that plus 4, 6, 8 and 10 (more makes the islands "
                + "smaller, then moves the ring out). continentSmallPerIsland: small islands beside each island of the outermost ring (0 to 4). "
                + "townDepartmentStores / townVillages: the department stores and the village buildings in the tree's root hall (each only "
                + "when a mod that has them is installed). crystalPulse: the glow round the red crystal under the tree slowly breathes, a minute a cycle (false: always at full). "
                + "Any number outside its limits is set to the nearest limit, with a warning in the log.";
        boolean exploreMode = true;
        boolean worldGeneration = true;
        int largeIslandSpacingChunks = 80;
        double largeIslandChance = 0.35;
        int smallIslandSpacingChunks = 20;
        double smallIslandChance = 0.3;
        String _ageLimits = "ageMin and ageMax: hard limits 0 to 500; a value past them is set to the limit (and a reversed pair is swapped).";
        int ageMin = 0, ageMax = 500;
        int largeSizeMin = 110, largeSizeMax = 220;
        int smallSizeMin = 8, smallSizeMax = 55;
        boolean netherIslands = true;
        boolean endIslands = true;
        boolean skipOverOcean = true;
        int maxGroundRelief = 24;
        String spawnMode = "random";
        Map<String, Integer> largeTypeWeights = new LinkedHashMap<>();
        Map<String, Integer> chosen = new LinkedHashMap<>();
        Map<String, Integer> smallTypeWeights = new LinkedHashMap<>();
        Map<String, Boolean> enabledTypes = new LinkedHashMap<>();
        boolean modStructures = true;
        boolean vanillaStructures = true;
        java.util.List<String> structureBlacklist = new java.util.ArrayList<>();
        double foreignIslandChance = 1 / 300.0;
        double foreignNetherStructureChance = 1 / 600.0;
        double foreignEndCityChance = 1 / 2000.0;
        double embeddedStructureChance = 0.04;
        int grownSizeMax = 320;
        double villageForeignStyleChance = 0.08;
        double smallIslandBiomeChance = 0.45;
        int villageMaxGroundRelief = 48;
        double pondSpillChance = 0.5;
        boolean lootTables = true;
        double smallFluidShare = 0.15;
        java.util.List<String> villageBlacklist = new java.util.ArrayList<>();
        boolean floatingContinent = true;
        int continentMinDistance = 2000;
        int continentMaxDistance = 5000;
        int continentGapMin = 40;
        int continentGapMax = 80;
        int continentHeightSpread = 35;
        int continentNeighbourGap = 90;
        double continentGlassChance = 0.5;
        double continentLakeChance = 0.4;
        int continentRings = 2;
        int[] continentRingIslands = {0, 0, 0, 0};
        int continentSmallPerIsland = 2;
        int satellitesMin = 5, satellitesMax = 50;
        boolean townDepartmentStores = true;
        boolean townVillages = true;
        boolean crystalPulse = true;
        int pregenRadius = 0;
        boolean pregenUndo = false;
    }

    private SpawnConfig() {
    }

    static SpawnSettings load(Path configDir) {
        Path path = configDir.resolve("floatingislands.json");
        File file = new File();
        SpawnSettings defaults = new SpawnSettings();
        defaults.largeWeights.forEach((t, w) -> file.largeTypeWeights.put(t.name().toLowerCase(Locale.ROOT), w));
        defaults.smallWeights.forEach((t, w) -> file.smallTypeWeights.put(t.name().toLowerCase(Locale.ROOT), w));
        defaults.enabledTypes.forEach((t, on) -> file.enabledTypes.put(t.name().toLowerCase(Locale.ROOT), on));
        if (Files.exists(path)) {
            try (Reader reader = Files.newBufferedReader(path)) {
                JsonObject json = GSON.fromJson(reader, JsonObject.class);
                File read = GSON.fromJson(json, File.class);
                if (read != null) {
                    if (read.largeTypeWeights == null || read.largeTypeWeights.isEmpty()) {
                        read.largeTypeWeights = file.largeTypeWeights;
                    }
                    if (read.smallTypeWeights == null || read.smallTypeWeights.isEmpty()) {
                        read.smallTypeWeights = file.smallTypeWeights;
                    }
                    if (read.chosen == null) {
                        read.chosen = new LinkedHashMap<>();
                    }
                    Map<String, Boolean> switches = new LinkedHashMap<>(file.enabledTypes);    // new types keep their default
                    if (read.enabledTypes != null) {
                        switches.putAll(read.enabledTypes);
                    }
                    read.enabledTypes = switches;
                    for (var e : file.largeTypeWeights.entrySet()) {                         // so do new types' weights
                        read.largeTypeWeights.putIfAbsent(e.getKey(), e.getValue());
                    }
                    for (var e : file.smallTypeWeights.entrySet()) {
                        read.smallTypeWeights.putIfAbsent(e.getKey(), e.getValue());
                    }
                    if (read.structureBlacklist == null) {
                        read.structureBlacklist = new java.util.ArrayList<>();
                    }
                    copy(read, file);
                }
            } catch (IOException | RuntimeException e) {
                FloatingIslandsMod.LOG.warn("Could not read {}, using the defaults: {}", path, e.getMessage());
            }
        }
        SpawnSettings s = toSettings(file);
        write(path, file);
        return s;
    }

    private static void copy(File from, File to) {
        to.worldGeneration = from.worldGeneration;
        to.largeIslandSpacingChunks = from.largeIslandSpacingChunks;
        to.largeIslandChance = from.largeIslandChance;
        to.smallIslandSpacingChunks = from.smallIslandSpacingChunks;
        to.smallIslandChance = from.smallIslandChance;
        to.ageMin = from.ageMin;
        to.ageMax = from.ageMax;
        to.largeSizeMin = from.largeSizeMin;
        to.largeSizeMax = from.largeSizeMax;
        to.smallSizeMin = from.smallSizeMin;
        to.smallSizeMax = from.smallSizeMax;
        to.skipOverOcean = from.skipOverOcean;
        to.netherIslands = from.netherIslands;
        to.endIslands = from.endIslands;
        to.maxGroundRelief = from.maxGroundRelief;
        to.spawnMode = from.spawnMode == null ? "random" : from.spawnMode;
        to.largeTypeWeights = from.largeTypeWeights;
        to.chosen = from.chosen;
        to.smallTypeWeights = from.smallTypeWeights;
        to.exploreMode = from.exploreMode;
        to.enabledTypes = from.enabledTypes;
        to.modStructures = from.modStructures;
        to.vanillaStructures = from.vanillaStructures;
        to.structureBlacklist = from.structureBlacklist;
        to.foreignIslandChance = from.foreignIslandChance;
        to.foreignNetherStructureChance = from.foreignNetherStructureChance;
        to.foreignEndCityChance = from.foreignEndCityChance;
        to.embeddedStructureChance = from.embeddedStructureChance;
        to.grownSizeMax = from.grownSizeMax;
        to.villageForeignStyleChance = from.villageForeignStyleChance;
        to.smallIslandBiomeChance = from.smallIslandBiomeChance;
        to.villageMaxGroundRelief = from.villageMaxGroundRelief;
        to.pondSpillChance = from.pondSpillChance;
        to.lootTables = from.lootTables;
        to.smallFluidShare = from.smallFluidShare;
        to.villageBlacklist = from.villageBlacklist == null ? new java.util.ArrayList<>() : from.villageBlacklist;
        to.floatingContinent = from.floatingContinent;
        to.continentMinDistance = from.continentMinDistance;
        to.continentMaxDistance = from.continentMaxDistance;
        to.continentGapMin = from.continentGapMin;
        to.continentGapMax = from.continentGapMax;
        to.continentHeightSpread = from.continentHeightSpread;
        to.continentNeighbourGap = from.continentNeighbourGap;
        to.continentGlassChance = from.continentGlassChance;
        to.continentLakeChance = from.continentLakeChance;
        to.continentRings = from.continentRings;
        to.continentRingIslands = from.continentRingIslands == null ? new int[4] : java.util.Arrays.copyOf(from.continentRingIslands, 4);
        to.continentSmallPerIsland = from.continentSmallPerIsland;
        to.satellitesMin = from.satellitesMin;
        to.satellitesMax = from.satellitesMax;
        to.townDepartmentStores = from.townDepartmentStores;
        to.townVillages = from.townVillages;
        to.crystalPulse = from.crystalPulse;
        to.pregenRadius = from.pregenRadius;
        to.pregenUndo = from.pregenUndo;
    }

    private static SpawnSettings toSettings(File f) {
        SpawnSettings s = new SpawnSettings();
        s.enabled = f.worldGeneration;
        s.largeSpacingChunks = f.largeIslandSpacingChunks;
        s.largeChance = f.largeIslandChance;
        s.smallSpacingChunks = f.smallIslandSpacingChunks;
        s.smallChance = f.smallIslandChance;
        s.ageMin = f.ageMin;
        s.ageMax = f.ageMax;
        s.largeSizeMin = f.largeSizeMin;
        s.largeSizeMax = f.largeSizeMax;
        s.smallSizeMin = f.smallSizeMin;
        s.smallSizeMax = f.smallSizeMax;
        s.skipOverOcean = f.skipOverOcean;
        s.nether = f.netherIslands;
        s.end = f.endIslands;
        s.maxGroundRelief = f.maxGroundRelief;
        s.exploreMode = f.exploreMode;
        s.modStructures = f.modStructures;
        s.vanillaStructures = f.vanillaStructures;
        s.structureBlacklist.clear();
        s.structureBlacklist.addAll(f.structureBlacklist);
        s.foreignIslandChance = f.foreignIslandChance;
        s.foreignNetherStructureChance = f.foreignNetherStructureChance;
        s.foreignEndCityChance = f.foreignEndCityChance;
        s.embeddedStructureChance = f.embeddedStructureChance;
        s.grownSizeMax = f.grownSizeMax;
        s.villageForeignStyleChance = f.villageForeignStyleChance;
        s.smallIslandBiomeChance = f.smallIslandBiomeChance;
        s.villageMaxGroundRelief = f.villageMaxGroundRelief;
        s.pondSpillChance = f.pondSpillChance;
        s.lootTables = f.lootTables;
        s.smallFluidShare = f.smallFluidShare;
        s.villageBlacklist.clear();
        s.villageBlacklist.addAll(f.villageBlacklist);
        s.floatingContinent = f.floatingContinent;
        s.continentMinDistance = f.continentMinDistance;
        s.continentMaxDistance = f.continentMaxDistance;
        s.continentGapMin = f.continentGapMin;
        s.continentGapMax = f.continentGapMax;
        s.continentHeightSpread = f.continentHeightSpread;
        s.continentNeighbourGap = f.continentNeighbourGap;
        s.continentGlassChance = f.continentGlassChance;
        s.continentLakeChance = f.continentLakeChance;
        s.continentRings = f.continentRings;
        if (f.continentRingIslands != null) {
            for (int k = 0; k < Math.min(4, f.continentRingIslands.length); k++) {
                s.continentRingIslands[k] = f.continentRingIslands[k];
            }
        }
        s.continentSmallPerIsland = f.continentSmallPerIsland;
        s.satellitesMin = f.satellitesMin;
        s.satellitesMax = f.satellitesMax;
        s.townDepartmentStores = f.townDepartmentStores;
        s.townVillages = f.townVillages;
        s.crystalPulse = f.crystalPulse;
        s.pregenRadius = f.pregenRadius;
        s.pregenUndo = f.pregenUndo;
        f.enabledTypes.forEach((name, on) -> {
            IslandType t = IslandType.byName(name);
            if (t == null) {
                FloatingIslandsMod.LOG.warn("Unknown island type '{}' in enabledTypes, skipped", name);
            } else {
                s.enabledTypes.put(t, on == null || on);
            }
        });
        if (f.spawnMode.equalsIgnoreCase("chosen")) {
            s.mode = SpawnSettings.Mode.CHOSEN;
        } else if (!f.spawnMode.equalsIgnoreCase("random")) {
            FloatingIslandsMod.LOG.warn("spawnMode '{}' is not 'random' or 'chosen', using random", f.spawnMode);
        }
        s.largeWeights.clear();
        f.largeTypeWeights.forEach((name, w) -> largeType(name).ifPresent(t -> s.largeWeights.put(t, w == null ? 0 : w)));
        f.chosen.forEach((name, n) -> largeType(name).ifPresent(t -> s.chosen.put(t, n == null ? 0 : n)));
        s.smallWeights.clear();
        f.smallTypeWeights.forEach((name, w) -> {
            IslandType t = IslandType.byName(name);
            if (t == null || !t.fits(IslandClass.SMALL) || t.islandClass == null && t != IslandType.BLANK && t != IslandType.STRUCTURE) {
                FloatingIslandsMod.LOG.warn("Unknown small island type '{}' in the config, skipped", name);
            } else {
                s.smallWeights.put(t, w == null ? 0 : w);
            }
        });
        SpawnSettings clamped = s.clamp();
        if (clamped.ageMin != f.ageMin || clamped.ageMax != f.ageMax) {
            FloatingIslandsMod.LOG.warn("Age range {} to {} is outside 0 to 500 or reversed, using {} to {}", f.ageMin, f.ageMax, clamped.ageMin, clamped.ageMax);
        }
        if (clamped.satellitesMin != f.satellitesMin || clamped.satellitesMax != f.satellitesMax) {
            FloatingIslandsMod.LOG.warn("satellitesMin/Max {} to {} is outside 0 to 50 or reversed, using {} to {}", f.satellitesMin, f.satellitesMax, clamped.satellitesMin, clamped.satellitesMax);
        }
        if (clamped.continentRings != f.continentRings) {
            FloatingIslandsMod.LOG.warn("continentRings {} is outside 1 to 4, using {}", f.continentRings, clamped.continentRings);
        }
        if (clamped.continentSmallPerIsland != f.continentSmallPerIsland) {
            FloatingIslandsMod.LOG.warn("continentSmallPerIsland {} is outside 0 to 4, using {}", f.continentSmallPerIsland, clamped.continentSmallPerIsland);
        }
        if (f.continentRingIslands != null) {
            for (int k = 0; k < Math.min(4, f.continentRingIslands.length); k++) {
                if (f.continentRingIslands[k] < 0) {
                    FloatingIslandsMod.LOG.warn("continentRingIslands ring {} is {}, using 0 (as many as fit)", k + 1, f.continentRingIslands[k]);
                }
            }
        }
        return clamped;
    }

    private static java.util.Optional<IslandType> largeType(String name) {
        IslandType t = IslandType.byName(name);
        if (t == null || !t.fits(IslandClass.LARGE)) {
            FloatingIslandsMod.LOG.warn("Unknown large island type '{}' in the config, skipped", name);
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(t);
    }

    private static void write(Path path, File file) {
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(path)) {
                GSON.toJson(file, writer);
            }
        } catch (IOException e) {
            FloatingIslandsMod.LOG.warn("Could not write {}: {}", path, e.getMessage());
        }
    }
}
