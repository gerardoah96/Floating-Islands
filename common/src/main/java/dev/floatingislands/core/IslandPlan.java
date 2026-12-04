package dev.floatingislands.core;

/** Everything needed to build one island, already clamped to the limits. The same plan always builds the same island. */
public record IslandPlan(IslandClass islandClass, IslandType type, int age, int sizeX, int sizeZ, int depth,
                         double variance, int topAboveGround, long seed, Realm realm) {

    /** An overworld island. */
    public IslandPlan(IslandClass islandClass, IslandType type, int age, int sizeX, int sizeZ, int depth, double variance, int topAboveGround,
                      long seed) {
        this(islandClass, type, age, sizeX, sizeZ, depth, variance, topAboveGround, seed, Realm.OVERWORLD);
    }

    public IslandPlan inRealm(Realm r) {
        return new IslandPlan(islandClass, type, age, sizeX, sizeZ, depth, variance, topAboveGround, seed, r);
    }

    /** Depth at the heaviest point: bigger islands are deeper, with a small roll either way. */
    public static int rollDepth(IslandClass cls, int sizeX, int sizeZ, Rng rng) {
        int side = Math.max(sizeX, sizeZ);
        if (cls == IslandClass.LARGE) {
            double t = (side - Limits.LARGE_SIDE_MIN) / (double) (Limits.LARGE_SIDE_MAX - Limits.LARGE_SIDE_MIN);
            int span = Limits.LARGE_DEPTH_MAX - Limits.LARGE_DEPTH_MIN;
            return Limits.clampDepth(cls, (int) Math.round(Limits.LARGE_DEPTH_MIN + t * span + rng.uniform(-4, 4)));
        }
        double mean = (sizeX + sizeZ) / 4.0;                       // about the island's radius
        return Limits.clampDepth(cls, (int) Math.round(mean * rng.uniform(0.6, 1.5)));
    }

    public int minTop() {
        return Limits.minTop(islandClass, depth);
    }

    /** 0 at age 0, 1 at age 500. */
    public double wear() {
        return age / (double) Limits.AGE_MAX;
    }

    public IslandPlan withTop(int top) {
        return new IslandPlan(islandClass, type, age, sizeX, sizeZ, depth, variance, top, seed, realm);
    }

    public IslandPlan withType(IslandType newType) {
        return new IslandPlan(islandClass, newType, age, sizeX, sizeZ, depth, variance, topAboveGround, seed, realm);
    }
}
