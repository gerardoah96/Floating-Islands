package dev.floatingislands.core;

/** A small rock island: round-ish outline and a single heavy tip. The exponent is rolled: spire, funnel or flat bowl. */
public final class SmallShape extends IslandShape {
    private final double exponent;
    private final Noise2D rough;

    public SmallShape(Rng rng, int sizeX, int sizeZ, int maxDepth, double wear) {
        super(rng, sizeX, sizeZ, maxDepth, 0.22, 2.0);
        this.exponent = rng.uniform(0.7, 2.4);
        this.rough = new Noise2D(rng, 4, 6.0);
        fill(new Noise2D(rng, 4, 5.0), wear);
    }

    @Override
    protected double rawDepth(int dx, int dz, double u) {
        return maxDepth * (1 - Math.pow(u, exponent)) + 1.6 * rough.at(dx, dz) + 3 * Math.exp(-Math.pow(Math.hypot(dx, dz) / 2.2, 2));
    }

    @Override
    protected int rimDepth() {
        return 2;
    }
}
