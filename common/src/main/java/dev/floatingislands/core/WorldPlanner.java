package dev.floatingislands.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Decides where islands spawn in a world, from the world seed and the settings alone, so every chunk that asks gets
 * the same answer. The world is split into a grid of regions; each region may hold one island somewhere inside it.
 * Large islands use big regions (rare), standalone small islands use small regions and never spawn near a large one.
 *
 * Bigger is rarer: sizes are rolled leaning toward the minimum, and a large island's type comes from weights in the
 * settings. In chosen mode, the listed quantities are placed first in each area of 4 by 4 large regions, and the rest
 * of the area is filled by the random roll.
 */
public final class WorldPlanner {
    /** One island the world will hold: its centre, how far its blocks can reach, and everything to plan it but its height. */
    public record Site(long id, IslandClass islandClass, IslandType type, int x, int z, int reach, int age, int sizeX, int sizeZ,
                       double variance, long seed, Realm home) {
        /** True for an island torn from another dimension than the one it floats in. */
        public boolean foreign(Realm here) {
            return home != here;
        }
    }

    private static final long LARGE_SALT = 0x5DEECE66DL, SMALL_SALT = 0x2545F4914F6CDD1DL;
    private final long worldSeed;
    private final SpawnSettings settings;

    public WorldPlanner(long worldSeed, SpawnSettings settings) {
        this(worldSeed, settings, Realm.OVERWORLD);
    }

    /** Each realm gets its own layout, so the Nether and the End do not mirror the overworld. */
    public WorldPlanner(long worldSeed, SpawnSettings settings, Realm realm) {
        this.worldSeed = worldSeed ^ (realm.ordinal() * 0x632BE59BD9B4E019L);
        this.settings = settings;
        this.realm = realm;
    }

    private final Realm realm;

    public Realm realm() {
        return realm;
    }

    public SpawnSettings settings() {
        return settings;
    }

    /** Every island whose blocks might reach into the given square of the world (block coordinates, inclusive). */
    public List<Site> sitesNear(int minX, int minZ, int maxX, int maxZ) {
        List<Site> out = new ArrayList<>();
        if (!settings.enabled || realm == Realm.NETHER && !settings.nether || realm == Realm.END && !settings.end) {
            return out;
        }
        int big = settings.largeSpacingChunks * 16, small = settings.smallSpacingChunks * 16;
        collect(out, big, true, minX, minZ, maxX, maxZ);
        collect(out, small, false, minX, minZ, maxX, maxZ);
        return out;
    }

    private void collect(List<Site> out, int spacing, boolean large, int minX, int minZ, int maxX, int maxZ) {
        int reach = large ? maxReach(true) : maxReach(false);
        for (int rx = Math.floorDiv(minX - reach, spacing); rx <= Math.floorDiv(maxX + reach, spacing); rx++) {
            for (int rz = Math.floorDiv(minZ - reach, spacing); rz <= Math.floorDiv(maxZ + reach, spacing); rz++) {
                Site s = large ? large(rx, rz) : small(rx, rz);
                if (s != null && s.x() + s.reach() >= minX && s.x() - s.reach() <= maxX && s.z() + s.reach() >= minZ && s.z() - s.reach() <= maxZ) {
                    out.add(s);
                }
            }
        }
    }

    /** The large island in a region, or null if the region has none. */
    public Site large(int rx, int rz) {
        Rng rng = regionRng(rx, rz, LARGE_SALT);
        IslandType type = chosenType(rx, rz);
        if (type == null && !rng.chance(settings.largeChance)) {
            return null;
        }
        Realm home = realm;
        Rng foreign = rng.fork("foreign");
        double roll = foreign.next();
        if (type == null) {                                                 // very rarely, an island from another world
            double endCity = realm == Realm.END ? 0 : settings.foreignEndCityChance;
            double netherStructure = realm == Realm.NETHER ? 0 : settings.foreignNetherStructureChance;
            if (roll < endCity && settings.enabled(IslandType.END_CITY)) {
                home = Realm.END;
                type = IslandType.END_CITY;
            } else if (roll < endCity + netherStructure && settings.enabled(IslandType.STRUCTURE)) {
                home = Realm.NETHER;
                type = IslandType.STRUCTURE;
            } else if (roll < endCity + netherStructure + settings.foreignIslandChance) {
                Realm[] others = realm == Realm.OVERWORLD ? new Realm[]{Realm.NETHER, Realm.END}
                        : realm == Realm.NETHER ? new Realm[]{Realm.OVERWORLD, Realm.END} : new Realm[]{Realm.OVERWORLD, Realm.NETHER};
                home = others[foreign.range(0, 1)];
                type = weighted(rng, home);
                if (type == IslandType.END_CITY || type == IslandType.STRUCTURE && home == Realm.NETHER) {
                    type = IslandType.BLANK;                               // those two have their own, rarer rolls above
                }
            }
        }
        if (type == null) {
            type = weighted(rng, realm);
            if (type == null) {
                return null;
            }
        }
        int spacing = settings.largeSpacingChunks * 16;
        int side = roll(rng, settings.largeSizeMin, settings.largeSizeMax);
        int[] size = Limits.clampSize(IslandClass.LARGE, side, (int) Math.round(side * rng.uniform(0.8, 1.2)));
        int margin = spacing / 4;
        int x = rx * spacing + rng.range(margin, spacing - margin), z = rz * spacing + rng.range(margin, spacing - margin);
        int[] reachSize = type.fromGame() ? new int[]{settings.grownSizeMax, settings.grownSizeMax} : size;   // villages and structures may grow it
        return new Site(regionId(rx, rz, 1), IslandClass.LARGE, type, x, z, reach(IslandClass.LARGE, reachSize), age(rng), size[0], size[1],
                rng.uniform(0.2, 0.7), ((long) rng.range(0, Integer.MAX_VALUE - 1) << 20) ^ worldSeed, home);
    }

    /** The standalone small island in a small region, or null. It is skipped if it would land near a large island. */
    public Site small(int rx, int rz) {
        Rng rng = regionRng(rx, rz, SMALL_SALT);
        if (!rng.chance(settings.smallChance)) {
            return null;
        }
        int spacing = settings.smallSpacingChunks * 16;
        int side = roll(rng, settings.smallSizeMin, settings.smallSizeMax);
        int[] size = Limits.clampSize(IslandClass.SMALL, side, (int) Math.round(side * rng.uniform(0.7, 1.35)));
        int x = rx * spacing + rng.range(spacing / 6, spacing - spacing / 6), z = rz * spacing + rng.range(spacing / 6, spacing - spacing / 6);
        int reach = reach(IslandClass.SMALL, size);
        int big = settings.largeSpacingChunks * 16, near = maxReach(true) + reach;
        for (int lx = Math.floorDiv(x - near, big); lx <= Math.floorDiv(x + near, big); lx++) {
            for (int lz = Math.floorDiv(z - near, big); lz <= Math.floorDiv(z + near, big); lz++) {
                Site l = large(lx, lz);
                if (l != null && Math.hypot(l.x() - x, l.z() - z) < l.reach() + reach) {
                    return null;
                }
            }
        }
        IslandType type = smallType(rng);
        if (!Satellites.buildable(type, size) && !type.fromGame()) {
            type = IslandType.BLANK;
        }
        return new Site(regionId(rx, rz, 2), IslandClass.SMALL, type, x, z, reach + (type.fromGame() ? Limits.SMALL_SIDE_MAX / 2 : 0), age(rng),
                size[0], size[1], rng.uniform(0.2, 0.7), ((long) rng.range(0, Integer.MAX_VALUE - 1) << 20) ^ worldSeed, realm);
    }

    /** In chosen mode, the type this region must hold, or null to roll it. Each area places its list in shuffled regions. */
    private IslandType chosenType(int rx, int rz) {
        if (settings.mode != SpawnSettings.Mode.CHOSEN || settings.chosen.isEmpty()) {
            return null;
        }
        int ax = Math.floorDiv(rx, SpawnSettings.AREA), az = Math.floorDiv(rz, SpawnSettings.AREA);
        int slot = Math.floorMod(rx, SpawnSettings.AREA) * SpawnSettings.AREA + Math.floorMod(rz, SpawnSettings.AREA);
        int[] order = new int[SpawnSettings.AREA * SpawnSettings.AREA];
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
        }
        Rng rng = regionRng(ax, az, LARGE_SALT ^ 0xA5A5A5A5L);
        for (int i = order.length - 1; i > 0; i--) {                       // shuffle, so chosen islands are not in a pattern
            int j = rng.range(0, i), t = order[i];
            order[i] = order[j];
            order[j] = t;
        }
        int position = 0;
        while (order[position] != slot) {
            position++;
        }
        int seen = 0;
        for (var e : settings.chosen.entrySet()) {
            if (!usable(e.getKey(), realm) || !e.getKey().fits(IslandClass.LARGE)) {
                continue;
            }
            seen += e.getValue();
            if (position < seen) {
                return e.getKey();
            }
        }
        return null;
    }

    /** A large island's type from the weights, among the types an island from that world can be. */
    private IslandType weighted(Rng rng, Realm from) {
        int total = 0;
        for (var e : settings.largeWeights.entrySet()) {
            total += usable(e.getKey(), from) ? e.getValue() : 0;
        }
        if (total <= 0) {
            return null;
        }
        int pick = rng.range(1, total);
        for (var e : settings.largeWeights.entrySet()) {
            if (usable(e.getKey(), from) && (pick -= e.getValue()) <= 0) {
                return e.getKey();
            }
        }
        return null;
    }

    /** A standalone small island's kind, from the weights in the settings. */
    private IslandType smallType(Rng rng) {
        int total = 0;
        for (var e : settings.smallWeights.entrySet()) {
            total += settings.enabled(e.getKey()) ? e.getValue() : 0;
        }
        if (total <= 0) {
            return IslandType.BLANK;
        }
        int pick = rng.range(1, total);
        for (var e : settings.smallWeights.entrySet()) {
            if (settings.enabled(e.getKey()) && (pick -= e.getValue()) <= 0) {
                return e.getKey();
            }
        }
        return IslandType.BLANK;
    }

    /**
     * Types an island from this world can carry: lakes, villages, the white forest and the waterfall lake only come from
     * the overworld, and End cities only from the End. Switched-off types never come up.
     */
    private boolean usable(IslandType t, Realm from) {
        if (!settings.enabled(t)) {
            return false;
        }
        return switch (t) {
            case LAKE, FLOATING_VILLAGE, WHITE_FOREST, WATERFALL_LAKE -> from == Realm.OVERWORLD;
            case END_CITY -> from == Realm.END;
            default -> true;
        };
    }

    /** A side length from lo to hi, leaning toward lo: a bigger island is a rarer roll. */
    private static int roll(Rng rng, int lo, int hi) {
        return lo + (int) Math.round((hi - lo) * Math.pow(rng.next(), 2.2));
    }

    private int age(Rng rng) {
        return rng.range(settings.ageMin, settings.ageMax);
    }

    /** How far from its centre a creation's blocks can reach: the island, its small islands and every chain on the ground. */
    public static int reach(IslandClass cls, int[] size) {
        int half = Math.max(size[0], size[1]) / 2;
        return cls == IslandClass.LARGE ? half + 40 + 85 + Limits.SATELLITES_MAX * 3 + Limits.SMALL_SIDE_MAX / 2 + 150 : half + 150;
    }

    private int maxReach(boolean large) {
        int grown = Math.max(settings.largeSizeMax, settings.grownSizeMax);
        return large ? reach(IslandClass.LARGE, new int[]{grown, grown})
                : reach(IslandClass.SMALL, new int[]{settings.smallSizeMax, settings.smallSizeMax});
    }

    private Rng regionRng(int rx, int rz, long salt) {
        return new Rng(worldSeed ^ salt ^ (rx * 341873128712L) ^ (rz * 132897987541L));
    }

    private static long regionId(int rx, int rz, int kind) {
        return ((long) kind << 60) ^ ((long) (rx & 0x3FFFFFFF) << 30) ^ (rz & 0x3FFFFFFF);
    }
}
