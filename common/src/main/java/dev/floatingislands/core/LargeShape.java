package dev.floatingislands.core;

/** A large island: rounded-square outline, a tilted irregular underside, hanging spikes and a thick rim. */
public final class LargeShape extends IslandShape {
    private static final int RIM = 8, SPIKES = 7;
    private final Noise2D broad, fine;
    private final double tiltX, tiltZ;
    private final double[][] spikes = new double[SPIKES][4];

    public LargeShape(Rng rng, int sizeX, int sizeZ, int maxDepth, double wear) {
        super(rng, sizeX, sizeZ, maxDepth, 0.05, 5.0);
        this.broad = new Noise2D(rng, 5, 20.0);
        this.fine = new Noise2D(rng, 4, 8.0);
        double angle = rng.uniform(0, 2 * Math.PI);
        this.tiltX = Math.cos(angle);
        this.tiltZ = Math.sin(angle);
        for (double[] s : spikes) {
            double a = rng.uniform(0, 2 * Math.PI), r = rng.uniform(0.2, 0.75);
            s[0] = r * Math.cos(a) * sizeX / 2.0;
            s[1] = r * Math.sin(a) * sizeZ / 2.0;
            s[2] = rng.uniform(5, 10) / maxDepth;                // height, as a share of the full depth
            s[3] = rng.uniform(2, 4) * Math.max(sizeX, sizeZ) / 110.0;
        }
        fill(new Noise2D(rng, 5, 14.0), wear);
    }

    @Override
    protected double rawDepth(int dx, int dz, double u) {
        double inward = Math.pow(Math.max(0, 1 - u), 0.65);
        double tilt = 0.30 * (dx * tiltX / (sizeX / 2.0) + dz * tiltZ / (sizeZ / 2.0));
        double d = inward * (1 + tilt) + 0.30 * inward * broad.at(dx, dz) + 0.08 * fine.at(dx, dz);
        for (double[] s : spikes) {
            d += s[2] * Math.exp(-(Math.pow(dx - s[0], 2) + Math.pow(dz - s[1], 2)) / (2 * s[3] * s[3]));
        }
        return RIM / (double) maxDepth + Math.max(0, d);
    }

    @Override
    protected int rimDepth() {
        return RIM;
    }
}
