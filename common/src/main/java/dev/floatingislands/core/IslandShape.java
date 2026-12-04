package dev.floatingislands.core;

/**
 * The outline and underside of an island: for every column, how many blocks deep the rock goes below the flat top.
 * Subclasses only say how deep a column would be before wear; the outline, wear, scaling and the heaviest point
 * are shared here.
 */
public abstract class IslandShape {
    public final int sizeX, sizeZ, maxDepth;
    public final int reachX, reachZ;
    private final int[][] depth;
    private final double[] waveAmp = new double[4], wavePhase = new double[4];
    private final double wobble, power;
    private double waveSum;
    private int tipX, tipZ;

    protected IslandShape(Rng rng, int sizeX, int sizeZ, int maxDepth, double wobble, double power) {
        this.sizeX = sizeX;
        this.sizeZ = sizeZ;
        this.maxDepth = maxDepth;
        this.wobble = wobble;
        this.power = power;
        this.reachX = sizeX / 2 + 2;
        this.reachZ = sizeZ / 2 + 2;
        this.depth = new int[2 * reachX + 1][2 * reachZ + 1];
        for (int i = 0; i < 4; i++) {
            waveAmp[i] = rng.uniform(0.4, 1.0);
            wavePhase[i] = rng.uniform(0, 2 * Math.PI);
            waveSum += waveAmp[i];
        }
    }

    /** Depth of a column before wear and scaling, for a column at normalised distance u (0 centre, 1 edge). */
    protected abstract double rawDepth(int dx, int dz, double u);

    /** The shallowest a column inside the outline may be. */
    protected abstract int rimDepth();

    /**
     * Fills in the columns. wear is 0 for a pristine island and 1 for an ancient one: the rim is bitten away and
     * the underside thins. Call once, from the subclass constructor, after its own fields are set.
     */
    protected final void fill(Noise2D bite, double wear) {
        double[][] raw = new double[2 * reachX + 1][2 * reachZ + 1];
        double peak = 0;
        for (int dx = -reachX; dx <= reachX; dx++) {
            for (int dz = -reachZ; dz <= reachZ; dz++) {
                double u = norm(dx, dz, 0);
                double edge = 1 - 0.30 * wear * (0.6 + 0.4 * bite.at(dx, dz));
                if (u <= Math.min(1, edge)) {
                    double d = Math.max(0.01, rawDepth(dx, dz, u));
                    raw[dx + reachX][dz + reachZ] = d;
                    peak = Math.max(peak, d);
                }
            }
        }
        double scale = maxDepth * (1 - 0.30 * wear) / Math.max(peak, 1e-6);
        int best = 0;
        for (int dx = -reachX; dx <= reachX; dx++) {
            for (int dz = -reachZ; dz <= reachZ; dz++) {
                double d = raw[dx + reachX][dz + reachZ];
                if (d > 0) {
                    int v = Math.max(rimDepth(), (int) Math.round(d * scale));
                    depth[dx + reachX][dz + reachZ] = v;
                    int closeness = -Math.abs(dx) - Math.abs(dz);
                    if (v > best || (v == best && closeness > -Math.abs(tipX) - Math.abs(tipZ))) {
                        best = v;
                        tipX = dx;
                        tipZ = dz;
                    }
                }
            }
        }
    }

    /**
     * Makes the middle of the island at least this deep, blending out to the normal underside: a keep needs room
     * under it for its hollow and the stair down into it.
     */
    public final void deepen(int radius, int blend, int least) {
        for (int dx = -reachX; dx <= reachX; dx++) {
            for (int dz = -reachZ; dz <= reachZ; dz++) {
                int d = depth[dx + reachX][dz + reachZ];
                double r = Math.hypot(dx, dz);
                if (d > 0 && r < radius + blend) {
                    double t = r <= radius ? 1 : 1 - (r - radius) / blend;
                    depth[dx + reachX][dz + reachZ] = Math.max(d, (int) Math.round(d + (least - d) * t * t * (3 - 2 * t)));
                }
            }
        }
    }

    /** Normalised distance from the middle: 1 on the outline, smaller inside. extra widens the outline by that many blocks. */
    public final double norm(double dx, double dz, double extra) {
        double rx = sizeX / 2.0 + extra, rz = sizeZ / 2.0 + extra;
        double th = Math.atan2(dz / rz, dx / rx), wave = 0;
        for (int i = 0; i < 4; i++) {
            wave += waveAmp[i] * Math.sin((i + 2) * th + wavePhase[i]);
        }
        double outline = (1 + wobble * wave / waveSum) / (1 + wobble);
        double r = Math.pow(Math.pow(Math.abs(dx) / rx, power) + Math.pow(Math.abs(dz) / rz, power), 1 / power);
        return r / outline;
    }

    /** Blocks of rock below the top at this column, 0 outside the island. */
    public final int depthAt(int dx, int dz) {
        return Math.abs(dx) > reachX || Math.abs(dz) > reachZ ? 0 : depth[dx + reachX][dz + reachZ];
    }

    public final int tipX() {
        return tipX;
    }

    public final int tipZ() {
        return tipZ;
    }

    public final int tipDepth() {
        return depthAt(tipX, tipZ);
    }

    /** The shallowest neighbour of a column, used to tell which rock faces the open air. */
    public final int shallowestNeighbour(int dx, int dz) {
        return Math.min(Math.min(depthAt(dx + 1, dz), depthAt(dx - 1, dz)), Math.min(depthAt(dx, dz + 1), depthAt(dx, dz - 1)));
    }

    public static IslandShape of(IslandPlan plan, Rng rng, double wear) {
        return plan.islandClass() == IslandClass.LARGE
                ? new LargeShape(rng, plan.sizeX(), plan.sizeZ(), plan.depth(), wear)
                : new SmallShape(rng, plan.sizeX(), plan.sizeZ(), plan.depth(), wear);
    }
}
