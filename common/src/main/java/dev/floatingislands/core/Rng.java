package dev.floatingislands.core;

import java.util.SplittableRandom;

/** Seeded random numbers. The same seed always gives the same island. */
public final class Rng {
    private final long seed;
    private final SplittableRandom random;

    public Rng(long seed) {
        this.seed = seed;
        this.random = new SplittableRandom(seed);
    }

    /** A separate stream for one part of the build, so adding a roll in one part never shifts another part. */
    public Rng fork(String label) {
        long h = seed ^ (label.hashCode() * 0x9E3779B97F4A7C15L);
        h = (h ^ (h >>> 31)) * 0xBF58476D1CE4E5B9L;
        return new Rng(h ^ (h >>> 29));
    }

    public long nextLong() {
        return random.nextLong();
    }

    public double next() {
        return random.nextDouble();
    }

    public double uniform(double lo, double hi) {
        return lo + (hi - lo) * random.nextDouble();
    }

    /** Whole number from lo to hi, both included. */
    public int range(int lo, int hi) {
        return hi <= lo ? lo : lo + random.nextInt(hi - lo + 1);
    }

    public boolean chance(double p) {
        return random.nextDouble() < p;
    }

    public double gaussian() {
        double u = Math.max(1e-12, random.nextDouble());
        return Math.sqrt(-2 * Math.log(u)) * Math.cos(2 * Math.PI * random.nextDouble());
    }

    public <T> T pick(T[] items) {
        return items[random.nextInt(items.length)];
    }
}
