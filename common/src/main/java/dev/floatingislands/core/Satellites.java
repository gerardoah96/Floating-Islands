package dev.floatingislands.core;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Plans the small islands around a large one: how many, where, how big, how old and what kind. The kind is rolled
 * from weights that depend on what the large island carries, and age is pulled toward the large island's age.
 */
public final class Satellites {
    /** One planned small island: its plan, where its centre is, and what it is meant to carry once that is built. */
    public record Site(IslandPlan plan, int x, int z, IslandType wanted, long token) {
    }

    private static final IslandType[] KINDS = {IslandType.BLANK, IslandType.HALL, IslandType.COTTAGE, IslandType.GARDEN, IslandType.SHRINE,
            IslandType.WINDMILL, IslandType.WORKSHOP, IslandType.RUIN, IslandType.OBSERVATORY, IslandType.BIOME, IslandType.LIGHTHOUSE, IslandType.FARM,
            IslandType.SHIPWRECK, IslandType.MINE, IslandType.BRIDGE_RUIN, IslandType.LIBRARY_RUIN, IslandType.HERMIT_TOWER, IslandType.STRUCTURE,
            IslandType.SHOP, IslandType.ORE};
    /** At most this many of one building (or one game structure) round a large island, for variety. */
    private static final int MOST_OF_A_KIND = 2;
    /** How much a game structure may grow a small island past the small limit ("a bit"). */
    private static final double GROW = 1.4;
    private static final Map<IslandType, int[]> WEIGHTS = new EnumMap<>(IslandType.class);

    static {                                     // blank hall cott gard shri wind work ruin obsv biome lght farm ship mine brdg libr hrmt game shop ore
        WEIGHTS.put(IslandType.KEEP, new int[]{3, 5, 2, 2, 5, 5, 2, 2, 1, 3, 1, 2, 1, 1, 2, 1, 2, 2, 1, 0});
        WEIGHTS.put(IslandType.WORLD_TREE, new int[]{4, 1, 2, 7, 3, 1, 1, 2, 1, 6, 1, 3, 1, 1, 1, 2, 2, 2, 1, 0});
        WEIGHTS.put(IslandType.WHITE_FOREST, new int[]{4, 1, 2, 7, 3, 1, 1, 1, 1, 6, 1, 3, 1, 1, 1, 1, 1, 2, 1, 0});
        WEIGHTS.put(IslandType.VILLAGE, new int[]{1, 0, 0, 0, 0, 0, 3, 0, 0, 0, 0, 0, 0, 3, 0, 0, 0, 4, 0, 30});   // ore islands and industry
        WEIGHTS.put(IslandType.FLOATING_VILLAGE, new int[]{3, 2, 5, 4, 1, 4, 3, 2, 1, 2, 1, 4, 1, 2, 1, 1, 1, 2, 4, 0});
        WEIGHTS.put(IslandType.RESEARCH_TOWER, new int[]{4, 1, 1, 1, 1, 2, 5, 2, 6, 2, 2, 1, 1, 2, 1, 3, 2, 2, 1, 0});
        WEIGHTS.put(IslandType.LAKE, new int[]{5, 1, 3, 5, 2, 3, 1, 2, 1, 4, 3, 2, 3, 1, 1, 1, 1, 2, 1, 0});
        WEIGHTS.put(IslandType.WATERFALL_LAKE, new int[]{5, 1, 3, 5, 2, 3, 1, 2, 1, 4, 3, 3, 2, 1, 1, 1, 1, 2, 2, 0});
        WEIGHTS.put(IslandType.STRUCTURE, new int[]{6, 1, 1, 2, 2, 1, 1, 3, 1, 3, 1, 1, 2, 2, 2, 2, 1, 4, 1, 0});
        WEIGHTS.put(IslandType.END_CITY, new int[]{8, 0, 0, 0, 2, 0, 0, 3, 1, 0, 0, 0, 0, 0, 2, 0, 2, 4, 0, 0});
        WEIGHTS.put(IslandType.BLANK, new int[]{6, 2, 2, 2, 2, 2, 2, 2, 2, 3, 2, 2, 2, 2, 2, 2, 2, 3, 1, 0});
    }

    private Satellites() {
    }

    public static List<Site> plan(IslandPlan host, Rng rng, LargeChains chains, Terrain terrain, int highestTop) {
        return plan(host, rng, chains, terrain, highestTop, new BuildOptions());
    }

    public static List<Site> plan(IslandPlan host, Rng rng, LargeChains chains, Terrain terrain, int highestTop, BuildOptions options) {
        SpawnSettings ss = options.settings == null ? new SpawnSettings() : options.settings;
        int count = Limits.satelliteCount(rng, host.sizeX(), host.sizeZ(), ss.satellitesMin, ss.satellitesMax);
        double inner = Math.max(host.sizeX(), host.sizeZ()) / 2.0 + 40;
        if (host.type() == IslandType.KEEP) {
            inner = Math.max(inner, Keep.DOME_REACH + 25);                 // stay clear of the keep's four domes
        }
        if (host.type() == IslandType.WATERFALL_LAKE) {
            inner += Limits.MEDIUM_SIDE_MAX + 10;                          // stay clear of the medium islands under the waterfalls
        }
        double outer = inner + 85 + count * 2.2;
        List<Site> sites = new ArrayList<>();
        Map<IslandType, Integer> used = new EnumMap<>(IslandType.class);
        Map<String, Integer> gameUsed = new java.util.HashMap<>();
        for (int tries = 0; tries < 20000 && sites.size() < count; tries++) {
            int side = Limits.clamp((int) Math.round(8 + 34 * Math.pow(rng.next(), 2.4)), Limits.SMALL_SIDE_MIN, Limits.SMALL_SIDE_MAX);
            int[] size = Limits.clampSize(IslandClass.SMALL, side, (int) Math.round(side * rng.uniform(0.7, 1.35)));
            double angle = rng.uniform(0, 2 * Math.PI), r = rng.uniform(inner, outer);
            int x = (int) Math.round(r * Math.cos(angle)), z = (int) Math.round(r * Math.sin(angle));
            double radius = Math.max(size[0], size[1]) / 2.0;
            if (chains.blocks(x, z, radius + 10) || sites.stream().anyMatch(s ->
                    Math.hypot(s.x() - x, s.z() - z) < radius + Math.max(s.plan().sizeX(), s.plan().sizeZ()) / 2.0 + 14)) {
                continue;
            }
            int age = Limits.clampAge((int) Math.round(0.65 * host.age() + 0.35 * rng.uniform(0, Limits.AGE_MAX) + 25 * rng.gaussian()));
            int depth = IslandPlan.rollDepth(IslandClass.SMALL, size[0], size[1], rng);
            int lowest = Limits.minTop(IslandClass.SMALL, depth) + terrain.water(x, z);   // over water, from its surface
            IslandType wanted = roll(host.type(), rng, options.settings, used);
            int room = highestTop - terrain.height(x, z);
            long seed = host.seed() + 7919L * (sites.size() + 1), token = 0;
            IslandType type = wanted;
            int need = type.height;
            GameStructures.Kind game = gameKind(host.type(), wanted, options.settings);
            GameStructures.Footprint f = null;
            if (game != null) {                                             // a structure from the game or a mod first, grown to fit
                for (int k = 0; k < 3 && f == null; k++) {
                    GameStructures.Footprint g = options.structures.plan(game, host.realm(), x, z, (int) (Limits.SMALL_SIDE_MAX * GROW) - 6,
                            Math.max(8, room - lowest - 4), seed + 31L * k);
                    if (g != null && gameUsed.getOrDefault(g.id(), 0) < MOST_OF_A_KIND) {
                        f = g;
                    }
                }
            }
            if (f != null) {
                double grown = Math.max(f.sizeX(), f.sizeZ()) / 2.0 + 3;
                int[] sized = {Math.max(size[0], f.sizeX() + 6), Math.max(size[1], f.sizeZ() + 6)};
                boolean clear = !chains.blocks(x, z, grown + 10) && sites.stream().noneMatch(s ->
                        Math.hypot(s.x() - x, s.z() - z) < grown + Math.max(s.plan().sizeX(), s.plan().sizeZ()) / 2.0 + 14);
                if (clear) {
                    type = wanted == IslandType.SHOP ? IslandType.SHOP : IslandType.STRUCTURE;
                    token = f.token();
                    need = f.height();
                    size = sized;
                    depth = Math.max(depth, IslandPlan.rollDepth(IslandClass.SMALL, size[0], size[1], rng));
                    lowest = Limits.minTop(IslandClass.SMALL, depth) + terrain.water(x, z);
                } else {
                    f = null;
                }
            }
            if (f == null) {                                                // none fits: one of this mod's own buildings instead
                if (wanted == IslandType.STRUCTURE || wanted == IslandType.SHOP) {
                    type = rollOwn(host.type(), rng, options.settings, used);
                }
                if (!buildable(type, size)) {
                    type = IslandType.BLANK;
                }
                need = type.height;
            }
            if (room - need < lowest) {
                type = IslandType.BLANK;                                   // no room for the building under the height limit
                token = 0;
                need = 0;
                f = null;
            }
            int top = Math.min(room - need, rng.range(lowest, Math.max(lowest, 112)));
            if (top < lowest) {
                continue;                                                  // no room for the island at all
            }
            if (f != null) {
                gameUsed.merge(f.id(), 1, Integer::sum);
            } else {
                used.merge(type, 1, Integer::sum);
            }
            sites.add(new Site(new IslandPlan(IslandClass.SMALL, type, age, size[0], size[1], depth, host.variance(), top,
                    seed, host.realm()), x, z, wanted, token));
        }
        return sites;
    }

    /** True if the type is built into the mod and fits on an island of this size. */
    static boolean buildable(IslandType t, int[] size) {
        return t.implemented && Math.min(size[0], size[1]) >= t.minSide;
    }

    /** Kinds there may be any number of: plain islands, biome islands and ore islands. */
    private static boolean unlimited(IslandType t) {
        return t == IslandType.BLANK || t == IslandType.BIOME || t == IslandType.ORE;
    }

    /**
     * What to look for among the game's and mods' structures first: for any building spot, a structure that suits the
     * land (an industrial one round a tiered village); a shop spot looks for a shop. Plain, biome and ore islands do not.
     */
    private static GameStructures.Kind gameKind(IslandType host, IslandType wanted, SpawnSettings settings) {
        if (wanted == IslandType.SHOP) {
            return GameStructures.Kind.SHOP;
        }
        if (unlimited(wanted) || !settings.enabled(IslandType.STRUCTURE)) {
            return null;
        }
        return host == IslandType.VILLAGE ? GameStructures.Kind.INDUSTRIAL : GameStructures.Kind.SURFACE;
    }

    /** One of this mod's own buildings (no game structure, no shop), for when no game structure fits. */
    private static IslandType rollOwn(IslandType host, Rng rng, SpawnSettings settings, Map<IslandType, Integer> used) {
        for (int k = 0; k < 20; k++) {
            IslandType t = roll(host, rng, settings, used);
            if (t != IslandType.STRUCTURE && t != IslandType.SHOP) {
                return t;
            }
        }
        return IslandType.BLANK;
    }

    private static IslandType roll(IslandType host, Rng rng, SpawnSettings settings, Map<IslandType, Integer> used) {
        int[] weights = WEIGHTS.getOrDefault(host, WEIGHTS.get(IslandType.BLANK)).clone();
        int total = 0;
        for (int i = 0; i < weights.length; i++) {
            IslandType kind = KINDS[i];
            boolean usedUp = !unlimited(kind) && kind != IslandType.STRUCTURE && used.getOrDefault(kind, 0) >= MOST_OF_A_KIND;
            boolean off = !settings.enabled(kind) || kind == IslandType.BRIDGE_RUIN || kind == IslandType.WINDMILL;   // no bridges at random; windmills scrapped
            weights[i] = off || usedUp ? 0 : weights[i];
            total += weights[i];
        }
        if (total <= 0) {
            return IslandType.BLANK;
        }
        int pick = rng.range(1, total);
        for (int i = 0; i < weights.length; i++) {
            pick -= weights[i];
            if (pick <= 0) {
                return KINDS[i];
            }
        }
        return IslandType.BLANK;
    }
}
