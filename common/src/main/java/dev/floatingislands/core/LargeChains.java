package dev.floatingislands.core;

import java.util.ArrayList;
import java.util.List;

/** The four great chains of a large island, each from under the rim down to a huge bolt in the ground. */
public final class LargeChains extends ChainRig {
    public static final int COUNT = 4;
    private final List<double[]> lanes = new ArrayList<>();               // angle and reach of each chain, for keeping clear

    public LargeChains(BlockBuffer buffer, Ground ground, Rng rng, double wear) {
        super(buffer, ground, rng, wear, LinkSpec.BIG);
    }

    /** Hangs the chains and returns how many snapped. Age gives a chance that one or two are broken. */
    public int build(IslandShape shape, int top) {
        int snapped = !rng.chance(Limits.clamp(1.5 * wear, 0, 0.9)) ? 0 : rng.chance(0.20 + 0.40 * wear) ? 2 : 1;
        int first = rng.range(0, COUNT - 1), second = (first + rng.range(1, COUNT - 1)) % COUNT;
        double base = rng.uniform(0, 2 * Math.PI);
        for (int k = 0; k < COUNT; k++) {
            double angle = base + k * 2 * Math.PI / COUNT + rng.uniform(-0.25, 0.25);
            double cos = Math.cos(angle), sin = Math.sin(angle);
            int edge = 0;
            while (shape.depthAt((int) Math.round(cos * (edge + 1)), (int) Math.round(sin * (edge + 1))) > 0) {
                edge++;
            }
            int ax = (int) Math.round(cos * (edge - 7)), az = (int) Math.round(sin * (edge - 7));
            int under = top - shape.depthAt(ax, az);                       // the first air block below the rock
            buffer.box(ax - 1, under - 1, az - 1, ax + 1, under + 1, az + 1, ChainPainter.METAL);
            double reach = edge + 14 + Math.max(24, 0.55 * under) + rng.uniform(0, 8);
            double bx = cos * reach, bz = sin * reach;
            double[] a = {ax, under - 2, az}, b = {bx, ground.surface((int) Math.round(bx), (int) Math.round(bz)) + restHeight(), bz};
            boolean broken = snapped >= 1 && k == first || snapped == 2 && k == second;
            hang(Polyline.sagging(a, b, 0.07 * Polyline.dist(a, b)), broken);
            lanes.add(new double[]{angle, reach});
        }
        return snapped;
    }

    /** True if a spot on the ground is too close to one of the chains or its bolt. */
    public boolean blocks(double x, double z, double margin) {
        double r = Math.hypot(x, z), angle = Math.atan2(z, x);
        for (double[] lane : lanes) {
            double turn = Math.abs(Math.atan2(Math.sin(angle - lane[0]), Math.cos(angle - lane[0])));
            if (r < lane[1] + margin && turn * r < margin + 6) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected double restHeight() {
        return 2.0;
    }

    /** A huge bolt driven through the last link and deep into the ground: shank, washer plate and a hex head. */
    @Override
    protected void bolt(double[] at) {
        int x0 = (int) Math.floor(at[0] - 0.5), z0 = (int) Math.floor(at[2] - 0.5), g = (int) Math.round(at[1] - restHeight());
        for (int y = -9; y < 4; y++) {
            buffer.box(x0, g + y, z0, x0 + 1, g + y, z0 + 1, y > -3 ? "polished_blackstone" : "deepslate_bricks");
        }
        for (int dx = -2; dx < 4; dx++) {
            for (int dz = -2; dz < 4; dz++) {
                double corner = Math.abs(dx - 0.5) + Math.abs(dz - 0.5);
                if (corner <= 4.0) {
                    buffer.set(x0 + dx, g + 4, z0 + dz, "polished_blackstone_bricks");
                }
                if (corner <= 2.0) {
                    buffer.set(x0 + dx, g + 5, z0 + dz, "iron_block");
                    buffer.set(x0 + dx, g + 6, z0 + dz, corner <= 1.0 ? "iron_block" : "polished_blackstone");
                }
            }
        }
        buffer.box(x0, g + 7, z0, x0 + 1, g + 7, z0 + 1, "chiseled_polished_blackstone");
        buffer.set(x0, g + 8, z0, "lightning_rod");
    }
}
