package dev.floatingislands.core;

import java.util.EnumMap;
import java.util.Map;

/**
 * The world-generation settings from the config file, already checked and clamped. Built by the game side from the
 * JSON file; kept here so the planner can be tested without the game.
 */
public final class SpawnSettings {
    public enum Mode {
        RANDOM, CHOSEN
    }

    /** How many large-island regions one "area" is on each side, for chosen quantities: 4 by 4 regions. */
    public static final int AREA = 4;

    public boolean enabled = true;
    public int largeSpacingChunks = 80, smallSpacingChunks = 20;      // 80 chunks: the same grid as woodland mansions
    public double largeChance = 0.35, smallChance = 0.3;
    public int ageMin = Limits.AGE_MIN, ageMax = Limits.AGE_MAX;
    public int largeSizeMin = Limits.LARGE_SIDE_MIN, largeSizeMax = Limits.LARGE_SIDE_MAX;
    public int smallSizeMin = Limits.SMALL_SIDE_MIN, smallSizeMax = Limits.SMALL_SIDE_MAX;
    public boolean skipOverOcean = true;
    /** Islands in the Nether and the End, each switched on or off in the config. */
    public boolean nether = true, end = true;
    public int maxGroundRelief = 24;
    public Mode mode = Mode.RANDOM;
    public final Map<IslandType, Integer> largeWeights = new EnumMap<>(IslandType.class);
    public final Map<IslandType, Integer> chosen = new EnumMap<>(IslandType.class);
    /** How often each kind of standalone small island is rolled. */
    public final Map<IslandType, Integer> smallWeights = new EnumMap<>(IslandType.class);
    /** Every island type and structure of this mod can be switched off; a switched-off type is never built. */
    public final Map<IslandType, Boolean> enabledTypes = new EnumMap<>(IslandType.class);

    /** Off: world generation adds no islands, and /fislands pregen builds them into an already generated world instead. */
    public boolean exploreMode = true;
    /** Structures from the game and other mods in the island pools; each half can be switched off. */
    public boolean modStructures = true, vanillaStructures = true;
    /** Structure ids (like "minecraft:igloo" or "somemod:*") that are never put on an island. */
    public final java.util.List<String> structureBlacklist = new java.util.ArrayList<>();
    /**
     * Islands from another dimension, per large island: one from another world (plain, or carrying one of its usual
     * types), a Nether island with Nether structures, and an End island with a whole End city (outside the End).
     */
    public double foreignIslandChance = 1 / 300.0, foreignNetherStructureChance = 1 / 600.0, foreignEndCityChance = 1 / 2000.0;
    /** How often a large island carries a piece of an underground structure (a stronghold, a mineshaft) inside its rock. */
    public double embeddedStructureChance = 0.04;
    /** Villages and game structures may grow an island past the large limit, up to this side. */
    public int grownSizeMax = 320;
    /** How often a floating village is built in a style that does not match its island's biome. */
    public double villageForeignStyleChance = 0.08;
    /** How often a small island round a large one (other than a biome island) is a random biome of its own, not the ground's. */
    public double smallIslandBiomeChance = 0.45;
    /** Villages may stand on steeper land than other islands: the ground relief allowed under them. */
    public int villageMaxGroundRelief = 48;
    /** How often a waterfall's pond on a medium island spills off its edge too. */
    public double pondSpillChance = 0.5;
    /**
     * Land dug out for an island that holds only a little water or lava (less than this share of its columns), away from
     * oceans, rivers and beaches, is left dry instead of filling back up.
     */
    public double smallFluidShare = 0.15;

    /** The floating continent: exactly one per world, always made (in the overworld), unless this is false. */
    public boolean floatingContinent = true;
    /** How far from spawn it goes: the nearest ocean in this range (flat land if there is no ocean). */
    public int continentMinDistance = 2000, continentMaxDistance = 5000;
    /** The gap between neighbouring islands (and between the rings), at random between these. */
    public int continentGapMin = 40, continentGapMax = 80;
    /** How far a ring island's top may sit below the centre's (and half this above it), at random. */
    public int continentHeightSpread = 35;
    /** Neighbours in a ring closer than this (edge to edge) get a root tunnel between them. */
    public int continentNeighbourGap = 90;
    /** How often a small island is under glass, and how often a ring island has a lake. */
    public double continentGlassChance = 0.5, continentLakeChance = 0.4;
    /** How many small islands orbit a structure island: a min and max (hard limits 0 to 50); the size still leans the roll. */
    public int satellitesMin = Limits.SATELLITES_MIN, satellitesMax = Limits.SATELLITES_MAX;
    /** The floating continent's rings of large islands round the central tree: 1 to 4. */
    public int continentRings = 2;
    /** Large islands in each ring (rings 1 to 4); 0: as many as fit round it at their own size (about 12, 21, 30, 38).
     *  At most that many plus 4, 6, 8 and 10 (a ring given more gets smaller islands, then moves out). */
    public final int[] continentRingIslands = new int[4];
    /** Small islands beside each island of the outermost ring: 0 (none) to 4. */
    public int continentSmallPerIsland = 2;
    /** The root hall's town: its two department stores, and the buildings from forest villages (each only from installed mods). */
    public boolean townDepartmentStores = true, townVillages = true;
    /** The glow round the red crystal under the world tree slowly breathes (its light blocks set by the mod while a player is near). */
    public boolean crystalPulse = true;
    /** Extra islands a ring may be given over the number that fits at their own size, rings 1 to 4. */
    public static final int[] RING_EXTRA = {4, 6, 8, 10};
    /** Village styles never used for floating villages (ids, or "somemod:*"); ruins and abandoned villages are always left out. */
    public final java.util.List<String> villageBlacklist = new java.util.ArrayList<>();
    /** Chests get loot tables (rolled when opened), so mods like Lootr give each player their own loot. */
    public boolean lootTables = true;
    /** /fislands pregen: the area it works in (0 = inside the world border) and whether it keeps undo copies on disk. */
    public int pregenRadius = 0;
    public boolean pregenUndo = false;

    public boolean enabled(IslandType t) {
        return t.implemented && enabledTypes.getOrDefault(t, true);
    }

    public SpawnSettings() {
        smallWeights.put(IslandType.BLANK, 4);
        smallWeights.put(IslandType.BIOME, 3);
        smallWeights.put(IslandType.HALL, 2);
        smallWeights.put(IslandType.COTTAGE, 3);
        smallWeights.put(IslandType.GARDEN, 3);
        smallWeights.put(IslandType.SHRINE, 1);
        smallWeights.put(IslandType.WORKSHOP, 2);
        smallWeights.put(IslandType.RUIN, 3);
        smallWeights.put(IslandType.OBSERVATORY, 1);
        smallWeights.put(IslandType.LIGHTHOUSE, 1);
        smallWeights.put(IslandType.FARM, 2);
        smallWeights.put(IslandType.SHIPWRECK, 1);
        smallWeights.put(IslandType.MINE, 1);
        smallWeights.put(IslandType.BRIDGE_RUIN, 1);
        smallWeights.put(IslandType.LIBRARY_RUIN, 1);
        smallWeights.put(IslandType.HERMIT_TOWER, 1);
        smallWeights.put(IslandType.STRUCTURE, 3);
        smallWeights.put(IslandType.SHOP, 1);
        for (IslandType t : IslandType.forClass(IslandClass.LARGE)) {
            largeWeights.put(t, t == IslandType.VILLAGE ? 0                // the tiered village: by command only, unless switched on here
                    : t == IslandType.KEEP ? 4 : t == IslandType.BLANK || t == IslandType.STRUCTURE ? 3 : 2);
        }
        for (IslandType t : IslandType.values()) {
            enabledTypes.put(t, true);
        }
    }

    /** Pulls every value into its allowed range: age 0 to 500, sizes within the class limits, min not above max. */
    public SpawnSettings clamp() {
        largeSpacingChunks = Limits.clamp(largeSpacingChunks, 40, 400);
        smallSpacingChunks = Limits.clamp(smallSpacingChunks, 8, 200);
        largeChance = Limits.clamp(largeChance, 0, 1);
        smallChance = Limits.clamp(smallChance, 0, 1);
        int[] age = ordered(Limits.clampAge(ageMin), Limits.clampAge(ageMax));
        ageMin = age[0];
        ageMax = age[1];
        int[] large = ordered(Limits.clamp(largeSizeMin, Limits.LARGE_SIDE_MIN, Limits.LARGE_SIDE_MAX),
                Limits.clamp(largeSizeMax, Limits.LARGE_SIDE_MIN, Limits.LARGE_SIDE_MAX));
        largeSizeMin = large[0];
        largeSizeMax = large[1];
        int[] small = ordered(Limits.clamp(smallSizeMin, Limits.SMALL_SIDE_MIN, Limits.SMALL_SIDE_MAX),
                Limits.clamp(smallSizeMax, Limits.SMALL_SIDE_MIN, Limits.SMALL_SIDE_MAX));
        smallSizeMin = small[0];
        smallSizeMax = small[1];
        maxGroundRelief = Limits.clamp(maxGroundRelief, 4, 200);
        largeWeights.replaceAll((t, w) -> Math.max(0, w));
        smallWeights.replaceAll((t, w) -> Math.max(0, w));
        chosen.replaceAll((t, n) -> Limits.clamp(n, 0, AREA * AREA));
        foreignIslandChance = Limits.clamp(foreignIslandChance, 0, 1);
        foreignNetherStructureChance = Limits.clamp(foreignNetherStructureChance, 0, 1);
        foreignEndCityChance = Limits.clamp(foreignEndCityChance, 0, 1);
        embeddedStructureChance = Limits.clamp(embeddedStructureChance, 0, 1);
        villageForeignStyleChance = Limits.clamp(villageForeignStyleChance, 0, 1);
        smallIslandBiomeChance = Limits.clamp(smallIslandBiomeChance, 0, 1);
        pondSpillChance = Limits.clamp(pondSpillChance, 0, 1);
        smallFluidShare = Limits.clamp(smallFluidShare, 0, 1);
        int[] reach = ordered(Limits.clamp(continentMinDistance, 0, 100_000), Limits.clamp(continentMaxDistance, 0, 100_000));
        continentMinDistance = reach[0];
        continentMaxDistance = Math.max(reach[1], reach[0] + 256);
        int[] gaps = ordered(Limits.clamp(continentGapMin, 12, 300), Limits.clamp(continentGapMax, 12, 300));
        continentGapMin = gaps[0];
        continentGapMax = gaps[1];
        continentHeightSpread = Limits.clamp(continentHeightSpread, 0, 120);
        continentNeighbourGap = Limits.clamp(continentNeighbourGap, 0, 400);
        continentGlassChance = Limits.clamp(continentGlassChance, 0, 1);
        continentLakeChance = Limits.clamp(continentLakeChance, 0, 1);
        grownSizeMax = Limits.clamp(grownSizeMax, Limits.LARGE_SIDE_MAX, Limits.GROWN_SIDE_HARD_MAX);
        villageMaxGroundRelief = Limits.clamp(villageMaxGroundRelief, 4, 200);
        int[] sat = ordered(Limits.clamp(satellitesMin, 0, Limits.SATELLITES_MAX), Limits.clamp(satellitesMax, 0, Limits.SATELLITES_MAX));
        satellitesMin = sat[0];
        satellitesMax = sat[1];
        continentRings = Limits.clamp(continentRings, 1, 4);
        for (int k = 0; k < 4; k++) {
            continentRingIslands[k] = Math.max(0, continentRingIslands[k]);   // (the cap over the fitted number is applied when the ring is laid)
        }
        continentSmallPerIsland = Limits.clamp(continentSmallPerIsland, 0, 4);
        pregenRadius = Math.max(0, pregenRadius);
        return this;
    }

    private static int[] ordered(int a, int b) {
        return a <= b ? new int[]{a, b} : new int[]{b, a};
    }
}
