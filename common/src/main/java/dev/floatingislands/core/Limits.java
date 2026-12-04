package dev.floatingislands.core;

/** Every hard limit from the design README, in one place. Out-of-range values are pulled to the nearest allowed one. */
public final class Limits {
    public static final int AGE_MIN = 0, AGE_MAX = 500;
    public static final int LARGE_SIDE_MIN = 110, LARGE_SIDE_MAX = 220;
    public static final int LARGE_DEPTH_MIN = 52, LARGE_DEPTH_MAX = 75;
    public static final int SMALL_SIDE_MIN = 8, SMALL_SIDE_MAX = 55;
    public static final int SMALL_DEPTH_MIN = 3, SMALL_DEPTH_MAX = 30;
    public static final double SIDE_RATIO = 0.20;                  // shorter side is never under 20% of the longer one
    public static final int SATELLITES_MIN = 5, SATELLITES_MAX = 50;
    /** The count a minimum-size large island lands on most often; counts further from it, fewer or more, get rarer. */
    public static final int SATELLITES_PEAK = 15;
    /** Medium islands (under a waterfall lake island): between the small and large sizes. */
    public static final int MEDIUM_SIDE_MIN = 60, MEDIUM_SIDE_MAX = 90;
    /** The most a village or a game structure may grow an island to, whatever the config says. */
    public static final int GROWN_SIDE_HARD_MAX = 400;
    public static final int SATELLITES_ALWAYS_MAX_SIDE = 200;      // a side of 200 or more always gets the maximum
    public static final int LARGE_TOP_MIN = 65, SMALL_TOP_MIN = 34;  // island top above the ground, today's values
    public static final int LARGE_CLEARANCE = 13, SMALL_CLEARANCE = 10;

    private Limits() {
    }

    public static int clampAge(int age) {
        return clamp(age, AGE_MIN, AGE_MAX);
    }

    public static int sideMin(IslandClass cls) {
        return cls == IslandClass.LARGE ? LARGE_SIDE_MIN : SMALL_SIDE_MIN;
    }

    public static int sideMax(IslandClass cls) {
        return cls == IslandClass.LARGE ? LARGE_SIDE_MAX : SMALL_SIDE_MAX;
    }

    /** Both sides pulled into the class range, then the shorter side raised to 20% of the longer one if needed. */
    public static int[] clampSize(IslandClass cls, int sizeX, int sizeZ) {
        int x = clamp(sizeX, sideMin(cls), sideMax(cls)), z = clamp(sizeZ, sideMin(cls), sideMax(cls));
        int least = (int) Math.ceil(Math.max(x, z) * SIDE_RATIO);
        return new int[]{Math.max(x, least), Math.max(z, least)};
    }

    public static int clampDepth(IslandClass cls, int depth) {
        return cls == IslandClass.LARGE ? clamp(depth, LARGE_DEPTH_MIN, LARGE_DEPTH_MAX) : clamp(depth, SMALL_DEPTH_MIN, SMALL_DEPTH_MAX);
    }

    /** Lowest allowed height of the island top above the ground: today's value, or more if the island is deeper. */
    public static int minTop(IslandClass cls, int depth) {
        return cls == IslandClass.LARGE ? Math.max(LARGE_TOP_MIN, depth + LARGE_CLEARANCE) : Math.max(SMALL_TOP_MIN, depth + SMALL_CLEARANCE);
    }

    /**
     * Small islands around a large one: 5 to 50. A weighted roll: a minimum-size island most likely gets about 15, bigger
     * islands lean toward more, and counts far from the peak (fewer or more) are rare. A side of 200 or more always gets 50.
     */
    public static int satelliteCount(Rng rng, int sizeX, int sizeZ) {
        return satelliteCount(rng, sizeX, sizeZ, SATELLITES_MIN, SATELLITES_MAX);
    }

    /** The same roll, kept within a configured min and max (hard limits 0 to 50). */
    public static int satelliteCount(Rng rng, int sizeX, int sizeZ, int lo, int hi) {
        lo = clamp(lo, 0, SATELLITES_MAX);
        hi = clamp(Math.max(lo, hi), 0, SATELLITES_MAX);
        if (hi == 0) {
            return 0;
        }
        return clamp(satelliteRoll(rng, sizeX, sizeZ), lo, hi);
    }

    private static int satelliteRoll(Rng rng, int sizeX, int sizeZ) {
        int side = Math.max(sizeX, sizeZ);
        if (side >= SATELLITES_ALWAYS_MAX_SIDE) {
            return SATELLITES_MAX;
        }
        double t = clamp((side - LARGE_SIDE_MIN) / (double) (SATELLITES_ALWAYS_MAX_SIDE - LARGE_SIDE_MIN), 0, 1);
        double centre = SATELLITES_PEAK + t * (SATELLITES_MAX - SATELLITES_PEAK);
        for (int tries = 0; tries < 20; tries++) {                    // a roll past either end is rolled again, so the ends stay rare
            int n = (int) Math.round(centre + rng.gaussian() * 5);
            if (n >= SATELLITES_MIN && n <= SATELLITES_MAX) {
                return n;
            }
        }
        return clamp((int) Math.round(centre), SATELLITES_MIN, SATELLITES_MAX);
    }

    public static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    public static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
